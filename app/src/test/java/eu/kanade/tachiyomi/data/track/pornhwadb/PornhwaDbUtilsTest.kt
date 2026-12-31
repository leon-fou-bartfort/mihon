package eu.kanade.tachiyomi.data.track.pornhwadb

import eu.kanade.tachiyomi.data.database.models.Track
import eu.kanade.tachiyomi.data.track.pornhwadb.dto.PornhwaDbChapterScene
import eu.kanade.tachiyomi.data.track.pornhwadb.dto.PornhwaDbCharacter
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.logging.HttpLoggingInterceptor
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class PornhwaDbUtilsTest {

    private val json = Json { ignoreUnknownKeys = true }

    private fun char(id: Long, name: String, role: String? = null) =
        PornhwaDbCharacter(id = id, name = name, role = role)

    private fun scene(
        id: Long,
        start: Int,
        end: Int? = null,
        tags: List<String> = emptyList(),
        characters: List<PornhwaDbCharacter> = emptyList(),
    ) = PornhwaDbChapterScene(
        id = id,
        chapterStart = start,
        chapterEnd = end,
        tags = tags,
        characters = characters,
    )

    @Test
    fun `unrecognized and non-finite chapter numbers never match scenes`() {
        val scenes = listOf(scene(1, start = 0, end = 5))
        matchScenesForChapter(-1.0, scenes).shouldBeEmpty()
        matchScenesForChapter(Double.NaN, scenes).shouldBeEmpty()
        matchScenesForChapter(Double.POSITIVE_INFINITY, scenes).shouldBeEmpty()
        matchScenesForChapter(Double.NEGATIVE_INFINITY, scenes).shouldBeEmpty()
    }

    @Test
    fun `matches single, range, fractional, and overlapping scenes in stable order`() {
        val scenes = listOf(
            scene(id = 30, start = 10, end = 12),
            scene(id = 20, start = 11, end = null),
            scene(id = 10, start = 10, end = 12),
            scene(id = 40, start = 13, end = 14),
        )

        matchScenesForChapter(9.9, scenes).shouldBeEmpty()
        matchScenesForChapter(10.0, scenes).map { it.id }.shouldContainExactly(10L, 30L)
        matchScenesForChapter(11.5, scenes).map { it.id }.shouldContainExactly(10L, 30L, 20L)
        matchScenesForChapter(12.0, scenes).map { it.id }.shouldContainExactly(10L, 30L)
        matchScenesForChapter(13.0, scenes).map { it.id }.shouldContainExactly(40L)
    }

    @Test
    fun `uniqueCharactersInScenes deduplicates by id preserving order`() {
        val alice = char(1, "Alice")
        val bob = char(2, "Bob")
        val scenes = listOf(
            scene(1, 1, characters = listOf(alice, bob)),
            scene(2, 1, characters = listOf(bob, char(3, "Carol"))),
        )
        uniqueCharactersInScenes(scenes).map { it.id }.shouldContainExactly(1L, 2L, 3L)
    }

    @Test
    fun `buildSeriesWebUrl uses canonical id and slug format`() {
        buildSeriesWebUrl(191L, "secret-class") shouldBe "https://pornhwadb.com/pornhwa/191/secret-class"
        buildSeriesWebUrl(78L, "") shouldBe "https://pornhwadb.com/pornhwa/78"
        buildSeriesWebUrl(78L, null) shouldBe "https://pornhwadb.com/pornhwa/78"
    }

    @Test
    fun `formatPornhwaDbScore formats integers, halves, and unset values`() {
        formatPornhwaDbScore(0.0) shouldBe "-"
        formatPornhwaDbScore(4.0) shouldBe "4"
        formatPornhwaDbScore(4.5) shouldBe "4.5"
    }

    @Test
    fun `parseRetryAfterSeconds prefers valid header over body`() {
        parseRetryAfterSeconds("12", 5) shouldBe 12L
        parseRetryAfterSeconds(null, 5) shouldBe 5L
        parseRetryAfterSeconds("invalid", 7) shouldBe 7L
        parseRetryAfterSeconds(null, null) shouldBe null
    }

    @Test
    fun `buildCharacterFilterOptions counts distinct chapters and orders by role`() {
        val mainA = char(1, "Alice", role = "Main")
        val mainB = char(2, "Bianca", role = "Main")
        val support = char(3, "Clara", role = "Supporting")
        val unused = char(4, "Dana", role = "Main")

        val sceneIndex = mapOf(
            1.0 to listOf(
                scene(1, 1, characters = listOf(support, mainA)),
                scene(2, 1, characters = listOf(mainA)),
            ),
            2.0 to listOf(
                scene(3, 2, characters = listOf(mainB, support)),
            ),
            3.0 to listOf(
                scene(4, 3, characters = listOf(mainB, mainA, support)),
            ),
        )

        val options = buildCharacterFilterOptions(sceneIndex, listOf(unused, support, mainA, mainB))
        options.map { it.character.id to it.chapterCount }
            .shouldContainExactly(1L to 2, 2L to 2, 3L to 3)
    }

    @Test
    fun `buildTagFilterOptions deduplicates case-insensitively and counts distinct chapters`() {
        val sceneIndex = mapOf(
            1.0 to listOf(
                scene(1, 1, tags = listOf("Romance", "  ", "Drama")),
                scene(2, 1, tags = listOf("romance")),
            ),
            2.0 to listOf(
                scene(3, 2, tags = listOf("ROMANCE", "Action")),
            ),
        )

        val tags = buildTagFilterOptions(sceneIndex)
        tags.map { it.tag to it.chapterCount }
            .shouldContainExactly("Romance" to 2, "Action" to 1, "Drama" to 1)
    }

    @Test
    fun `chapterMatchesPornhwaDbFilters applies AND intersection across characters and tags`() {
        val alice = char(1, "Alice")
        val bob = char(2, "Bob")
        val chapterScenes = listOf(
            scene(1, 5, tags = listOf("Romance"), characters = listOf(alice)),
            scene(2, 5, tags = listOf("Drama"), characters = listOf(bob)),
        )

        chapterMatchesPornhwaDbFilters(chapterScenes, emptySet(), emptySet()) shouldBe true
        chapterMatchesPornhwaDbFilters(emptyList(), setOf(1L), emptySet()) shouldBe false
        chapterMatchesPornhwaDbFilters(chapterScenes, setOf(1L), emptySet()) shouldBe true
        chapterMatchesPornhwaDbFilters(chapterScenes, setOf(1L, 2L), setOf("romance", "drama")) shouldBe true
        chapterMatchesPornhwaDbFilters(chapterScenes, setOf(1L, 3L), emptySet()) shouldBe false
        chapterMatchesPornhwaDbFilters(chapterScenes, setOf(1L), setOf("comedy")) shouldBe false
    }

    @Test
    fun `verifyApiKey falls back to CatalogueOnly on 403 INSUFFICIENT_SCOPE`() = runTest {
        val client = fakeClient { request ->
            when (request.url.encodedPath) {
                "/api/v1/me" -> jsonResponse(
                    request = request,
                    code = 403,
                    body = """
                        {"error":"Missing scope","code":"INSUFFICIENT_SCOPE",
                        "requestId":"req-1","details":{"requiredScope":"library:read"}}
                    """.trimIndent(),
                )
                "/api/v1/pornhwa" -> jsonResponse(
                    request = request,
                    code = 200,
                    body = """
                        {"data":[{"id":1,"title":"Test"}],
                        "pagination":{"page":1,"limit":1,"total":1,"totalPages":1,"hasMore":false},
                        "requestId":"req-2"}
                    """.trimIndent(),
                )
                else -> error("Unexpected path: ${request.url}")
            }
        }
        val api = PornhwaDbApi(
            trackerId = PornhwaDb.TRACKER_ID,
            baseClient = client,
            interceptor = PornhwaDbInterceptor { "" },
            json = json,
        )

        api.verifyApiKey("pwdb_" + "x".repeat(40)).shouldBeInstanceOf<AuthCheckResult.CatalogueOnly>()
    }

    @Test
    fun `verifyApiKey triggers onAuthFailure on 401`() = runTest {
        var authFailed = false
        val client = fakeClient { request ->
            jsonResponse(
                request = request,
                code = 401,
                body = """{"error":"Revoked","code":"REVOKED_API_KEY","requestId":"req-3"}""",
            )
        }
        val api = PornhwaDbApi(
            trackerId = PornhwaDb.TRACKER_ID,
            baseClient = client,
            interceptor = PornhwaDbInterceptor { "" },
            json = json,
            onAuthFailure = { authFailed = true },
        )

        val err = assertThrows<PornhwaDbApiException> {
            val _ = api.verifyApiKey("pwdb_" + "x".repeat(40))
        }
        err.isAuthFailure shouldBe true
        authFailed shouldBe true
    }

    @Test
    fun `upsertTrackingEntry retries once with refreshed ETag on 412`() = runTest {
        val seenIfMatch = mutableListOf<String?>()
        var putCount = 0
        val client = fakeClient { request ->
            when (request.method) {
                "GET" -> jsonResponse(
                    request = request,
                    code = 200,
                    etag = "\"etag-fresh\"",
                    body = """
                        {"data":{"id":99,"pornhwa":{"id":191,"title":"Secret Class",
                        "slug":"secret-class","listing":"public","coverImage":null,
                        "status":"On Going","totalChapters":250,"genreTags":[]},
                        "status":"reading","currentChapter":10,"startedAt":null,"finishedAt":null,
                        "notes":null,"timesCompleted":0,"priority":null,"isPrivate":true,
                        "hasReview":false},"requestId":"r1"}
                    """.trimIndent(),
                )
                "PUT" -> {
                    putCount++
                    seenIfMatch += request.header("If-Match")
                    if (putCount == 1) {
                        jsonResponse(
                            request = request,
                            code = 412,
                            body = """{"error":"Stale","code":"PRECONDITION_FAILED","requestId":"r2"}""",
                        )
                    } else {
                        jsonResponse(
                            request = request,
                            code = 200,
                            etag = "\"etag-new\"",
                            body = """
                                {"data":{"id":99,"pornhwa":{"id":191,"title":"Secret Class",
                                "slug":"secret-class","listing":"public","coverImage":null,
                                "status":"On Going","totalChapters":250,"genreTags":[]},
                                "status":"reading","currentChapter":12,"startedAt":null,
                                "finishedAt":null,"notes":null,"timesCompleted":0,"priority":null,
                                "isPrivate":true,"hasReview":false},"requestId":"r3"}
                            """.trimIndent(),
                        )
                    }
                }
                else -> error("Unexpected method: ${request.method}")
            }
        }
        val api = PornhwaDbApi(
            trackerId = PornhwaDb.TRACKER_ID,
            baseClient = client,
            interceptor = PornhwaDbInterceptor { "pwdb_" + "a".repeat(40) },
            json = json,
        )
        val track = Track.create(PornhwaDb.TRACKER_ID).apply {
            remote_id = 191L
            status = PornhwaDb.READING
            last_chapter_read = 12.0
            private = true
        }

        // Seed cache with initial ETag
        val _ = api.getTrackingEntry(191L)
        val result = api.upsertTrackingEntry(track = track, defaultPrivate = true, isCreate = false)

        result.currentChapter shouldBe 12
        putCount shouldBe 2
        seenIfMatch.shouldContainExactly("\"etag-fresh\"", "\"etag-fresh\"")
    }

    @Test
    fun `fetchChaptersConditional drops etag when paginated results are truncated`() = runTest {
        val client = fakeClient { request ->
            val page = request.url.queryParameter("page")?.toInt() ?: 1
            jsonResponse(
                request = request,
                code = 200,
                etag = "W/\"page-$page\"",
                body = """
                    {"data":[{"id":$page,"chapterStart":$page,"chapterEnd":null,
                    "description":null,"tags":[],"characters":[]}],
                    "pagination":{"page":$page,"limit":100,"total":1500,"totalPages":15,"hasMore":true},
                    "requestId":"r-$page"}
                """.trimIndent(),
            )
        }
        val api = PornhwaDbApi(
            trackerId = PornhwaDb.TRACKER_ID,
            baseClient = client,
            interceptor = PornhwaDbInterceptor { "pwdb_" + "b".repeat(40) },
            json = json,
        )

        val result = api.fetchChaptersConditional(remoteId = 42L, ifNoneMatch = null)
        result.data?.size shouldBe 10
        result.etag shouldBe null
    }

    @Test
    fun `characters 404 does not wipe valid chapters or mark series readerOnly`() = runTest {
        val tempDir = Files.createTempDirectory("pwdb-cache-test").toFile()
        try {
            val client = fakeClient { request ->
                when (request.url.encodedPath) {
                    "/api/v1/pornhwa/55/chapters" -> jsonResponse(
                        request = request,
                        code = 200,
                        etag = "W/\"ch\"",
                        body = """
                            {"data":[{"id":1,"chapterStart":1,"chapterEnd":null,
                            "description":"Scene","tags":["Drama"],"characters":[]}],
                            "pagination":{"page":1,"limit":100,"total":1,"totalPages":1,"hasMore":false},
                            "requestId":"r1"}
                        """.trimIndent(),
                    )
                    "/api/v1/pornhwa/55/characters" -> jsonResponse(
                        request = request,
                        code = 404,
                        body = """{"error":"Not found","code":"NOT_FOUND","requestId":"r2"}""",
                    )
                    else -> error("Unexpected path: ${request.url}")
                }
            }
            val apiKey = "pwdb_" + "c".repeat(40)
            val api = PornhwaDbApi(
                trackerId = PornhwaDb.TRACKER_ID,
                baseClient = client,
                interceptor = PornhwaDbInterceptor { apiKey },
                json = json,
            )
            val cache = PornhwaDbMetadataCache(tempDir, json) { apiKey }

            val result = cache.getOrFetch(55L, apiKey, api)
            result?.readerOnly shouldBe false
            result?.scenes?.size shouldBe 1
            result?.characters?.shouldBeEmpty()
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `cache clear prevents in-flight fetch from writing stale data back to disk`() = runTest {
        val tempDir = Files.createTempDirectory("pwdb-clear-test").toFile()
        val requestStarted = CountDownLatch(1)
        val allowResponse = CountDownLatch(1)
        try {
            val client = fakeClient { request ->
                if (request.url.encodedPath == "/api/v1/pornhwa/77/chapters") {
                    requestStarted.countDown()
                    allowResponse.await(5, TimeUnit.SECONDS)
                    jsonResponse(
                        request = request,
                        code = 200,
                        body = """
                            {"data":[{"id":1,"chapterStart":1,"chapterEnd":null,
                            "description":"Secret","tags":[],"characters":[]}],
                            "pagination":{"page":1,"limit":100,"total":1,"totalPages":1,"hasMore":false},
                            "requestId":"r1"}
                        """.trimIndent(),
                    )
                } else {
                    jsonResponse(
                        request = request,
                        code = 200,
                        body = """{"data":[],"requestId":"r2"}""",
                    )
                }
            }
            val apiKey = "pwdb_" + "d".repeat(40)
            val api = PornhwaDbApi(
                trackerId = PornhwaDb.TRACKER_ID,
                baseClient = client,
                interceptor = PornhwaDbInterceptor { apiKey },
                json = json,
            )
            val cache = PornhwaDbMetadataCache(tempDir, json) { apiKey }

            val fetchJob = async(Dispatchers.IO) { cache.getOrFetch(77L, apiKey, api) }
            requestStarted.await(5, TimeUnit.SECONDS) shouldBe true
            cache.clear()
            allowResponse.countDown()
            val _ = fetchJob.await()

            tempDir.resolve("77.json").exists() shouldBe false
        } finally {
            allowResponse.countDown()
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `PornhwaDbApi strips HttpLoggingInterceptor so X-API-Key is never logged`() = runTest {
        var loggerCalled = false
        val loggingInterceptor = HttpLoggingInterceptor { loggerCalled = true }.apply {
            level = HttpLoggingInterceptor.Level.HEADERS
        }
        val client = OkHttpClient.Builder()
            .addNetworkInterceptor(loggingInterceptor)
            .addInterceptor { chain ->
                jsonResponse(
                    request = chain.request(),
                    code = 200,
                    body = """
                        {"data":[],
                        "pagination":{"page":1,"limit":20,"total":0,"totalPages":1,"hasMore":false},
                        "requestId":"r1"}
                    """.trimIndent(),
                )
            }
            .build()
        val api = PornhwaDbApi(
            trackerId = PornhwaDb.TRACKER_ID,
            baseClient = client,
            interceptor = PornhwaDbInterceptor { "pwdb_" + "z".repeat(40) },
            json = json,
        )

        api.search("test").shouldBeEmpty()
        loggerCalled shouldBe false
    }

    @Test
    fun `joinCsvWithinLimit deduplicates and never slices tags mid-word`() {
        joinCsvWithinLimit(listOf("Blowjob", "blowjob", "  ", "Creampie", "Office"), 16) shouldBe "Blowjob,Creampie"
        joinCsvWithinLimit(listOf("Blowjob", "Creampie"), 10) shouldBe "Blowjob"
        joinCsvWithinLimit(listOf("LongTagName"), 4) shouldBe ""
    }

    @Test
    fun `case-insensitive tag set helpers match and toggle cleanly`() {
        val tags = setOf("Blowjob", "Office")
        tags.containsIgnoreCase("blowjob") shouldBe true
        tags.toggleIgnoreCase("BLOWJOB") shouldBe setOf("Office")
        tags.toggleIgnoreCase("Drama") shouldBe setOf("Blowjob", "Office", "Drama")
    }

    private fun fakeClient(handler: (Request) -> Response): OkHttpClient {
        return OkHttpClient.Builder()
            .addInterceptor { chain -> handler(chain.request()) }
            .build()
    }

    private fun jsonResponse(
        request: Request,
        code: Int,
        body: String,
        etag: String? = null,
    ): Response {
        val builder = Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message("HTTP $code")
            .body(body.toResponseBody("application/json".toMediaType()))
        if (etag != null) {
            builder.header("ETag", etag)
        }
        return builder.build()
    }
}
