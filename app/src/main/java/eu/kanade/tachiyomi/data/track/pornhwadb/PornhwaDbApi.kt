package eu.kanade.tachiyomi.data.track.pornhwadb

import eu.kanade.tachiyomi.data.database.models.Track
import eu.kanade.tachiyomi.data.track.model.TrackSearch
import eu.kanade.tachiyomi.data.track.pornhwadb.dto.PornhwaDbChapterScene
import eu.kanade.tachiyomi.data.track.pornhwadb.dto.PornhwaDbChapterTag
import eu.kanade.tachiyomi.data.track.pornhwadb.dto.PornhwaDbCharacter
import eu.kanade.tachiyomi.data.track.pornhwadb.dto.PornhwaDbCharacterSearchItem
import eu.kanade.tachiyomi.data.track.pornhwadb.dto.PornhwaDbDiscoverFeed
import eu.kanade.tachiyomi.data.track.pornhwadb.dto.PornhwaDbEnvelope
import eu.kanade.tachiyomi.data.track.pornhwadb.dto.PornhwaDbErrorResponse
import eu.kanade.tachiyomi.data.track.pornhwadb.dto.PornhwaDbFavoriteState
import eu.kanade.tachiyomi.data.track.pornhwadb.dto.PornhwaDbMe
import eu.kanade.tachiyomi.data.track.pornhwadb.dto.PornhwaDbPaginatedEnvelope
import eu.kanade.tachiyomi.data.track.pornhwadb.dto.PornhwaDbRatingState
import eu.kanade.tachiyomi.data.track.pornhwadb.dto.PornhwaDbRatingWriteResult
import eu.kanade.tachiyomi.data.track.pornhwadb.dto.PornhwaDbSceneFilter
import eu.kanade.tachiyomi.data.track.pornhwadb.dto.PornhwaDbSceneSearchItem
import eu.kanade.tachiyomi.data.track.pornhwadb.dto.PornhwaDbSeries
import eu.kanade.tachiyomi.data.track.pornhwadb.dto.PornhwaDbSeriesFilter
import eu.kanade.tachiyomi.data.track.pornhwadb.dto.PornhwaDbTagGroups
import eu.kanade.tachiyomi.data.track.pornhwadb.dto.PornhwaDbTagOption
import eu.kanade.tachiyomi.data.track.pornhwadb.dto.PornhwaDbTrackingEntry
import eu.kanade.tachiyomi.network.DELETE
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.POST
import eu.kanade.tachiyomi.network.PUT
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZoneContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import logcat.LogPriority
import okhttp3.CookieJar
import okhttp3.Headers
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.logging.HttpLoggingInterceptor
import tachiyomi.core.common.util.system.logcat
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import tachiyomi.domain.track.model.Track as DomainTrack

data class ConditionalResult<T>(
    val notModified: Boolean,
    val data: T?,
    val etag: String?,
)

sealed interface AuthCheckResult {
    data class Full(val me: PornhwaDbMe) : AuthCheckResult
    data object CatalogueOnly : AuthCheckResult
}

data class RatingWriteOutcome(
    val accepted: Boolean,
    val pendingModeration: Boolean,
    val rating: Double?,
)

class PornhwaDbApi(
    private val trackerId: Long,
    baseClient: OkHttpClient,
    interceptor: PornhwaDbInterceptor,
    private val json: Json,
    private val onAuthFailure: () -> Unit = {},
) {

    // Dedicated privacy-safe client: no cookies, no shared disk cache, no verbose HTTP logging of API keys/queries
    private val authClient: OkHttpClient = baseClient.newBuilder()
        .cookieJar(CookieJar.NO_COOKIES)
        .cache(null)
        .apply {
            networkInterceptors().removeAll { it is HttpLoggingInterceptor }
        }
        .addInterceptor(interceptor)
        .build()

    // Strong ETags from /me/tracking/{id} used solely for If-Match optimistic locking (never for HTTP caching)
    private val trackingEtags = ConcurrentHashMap<Long, String>()

    fun clearEtags() {
        trackingEtags.clear()
    }

    suspend fun verifyApiKey(apiKey: String): AuthCheckResult = withContext(Dispatchers.IO) {
        val override = ApiKeyOverride(apiKey)
        try {
            val request = GET("$API_BASE_URL/me").newBuilder()
                .tag(ApiKeyOverride::class.java, override)
                .build()
            val body = executeWithRetry<PornhwaDbEnvelope<PornhwaDbMe>>(request)
            AuthCheckResult.Full(body.data)
        } catch (e: PornhwaDbApiException) {
            if (e.isInsufficientScope) {
                // Default PornhwaDB keys only carry catalogue:read; verify against a minimal catalogue probe
                val probeUrl = "$API_BASE_URL/pornhwa".toHttpUrl().newBuilder()
                    .addQueryParameter("limit", "1")
                    .addQueryParameter("fields", "id")
                    .build()
                    .toString()
                val probeRequest = GET(probeUrl).newBuilder()
                    .tag(ApiKeyOverride::class.java, override)
                    .build()
                val _ = executeWithRetry<PornhwaDbPaginatedEnvelope<PornhwaDbSeries>>(probeRequest)
                AuthCheckResult.CatalogueOnly
            } else {
                throw e
            }
        }
    }

    suspend fun search(query: String): List<TrackSearch> = withContext(Dispatchers.IO) {
        browseSeries(query = query, page = 1, limit = 20)
            .data
            .map(::toTrackSearch)
    }

    suspend fun browseSeries(
        query: String? = null,
        filter: PornhwaDbSeriesFilter = PornhwaDbSeriesFilter(),
        page: Int = 1,
        limit: Int = 20,
    ): PornhwaDbPaginatedEnvelope<PornhwaDbSeries> = withContext(Dispatchers.IO) {
        val builder = "$API_BASE_URL/pornhwa".toHttpUrl().newBuilder()
            .addQueryParameter("page", page.coerceAtLeast(1).toString())
            .addQueryParameter("limit", limit.coerceIn(1, 50).toString())
            .addQueryParameter("fields", SEARCH_FIELDS)
            .addQueryParameter("sort", filter.sort)
            .addQueryParameter("order", filter.order)

        val trimmed = query?.trim().orEmpty()
        if (trimmed.isNotEmpty()) {
            builder.addQueryParameter("search", trimmed.take(200))
        }
        if (filter.statuses.isNotEmpty()) {
            val csv = joinCsvWithinLimit(filter.statuses, MAX_STATUS_CSV_LENGTH)
            if (csv.isNotEmpty()) builder.addQueryParameter("status", csv)
        }
        filter.orientation?.takeIf { it.isNotBlank() }?.let {
            builder.addQueryParameter("orientation", it)
        }
        if (filter.includedTags.isNotEmpty()) {
            val csv = joinCsvWithinLimit(filter.includedTags, MAX_SERIES_TAG_CSV_LENGTH)
            if (csv.isNotEmpty()) {
                builder.addQueryParameter("tags", csv)
                builder.addQueryParameter("tagMode", filter.tagMode)
            }
        }
        if (filter.excludedTags.isNotEmpty()) {
            val csv = joinCsvWithinLimit(filter.excludedTags, MAX_SERIES_TAG_CSV_LENGTH)
            if (csv.isNotEmpty()) builder.addQueryParameter("excludedTags", csv)
        }
        if (filter.characterTags.isNotEmpty()) {
            val csv = joinCsvWithinLimit(filter.characterTags, MAX_SERIES_TAG_CSV_LENGTH)
            if (csv.isNotEmpty()) {
                builder.addQueryParameter("characterTags", csv)
                builder.addQueryParameter("characterTagMode", filter.characterTagMode)
            }
        }
        filter.minRating?.let {
            builder.addQueryParameter("minRating", it.toString())
        }
        filter.minChapters?.let {
            builder.addQueryParameter("totalChapters[gte]", it.toString())
        }
        filter.yearFrom?.let {
            builder.addQueryParameter("releaseYear[gte]", it.toString())
        }
        filter.yearTo?.let {
            builder.addQueryParameter("releaseYear[lte]", it.toString())
        }

        executeWithRetry(GET(builder.build().toString()))
    }

    suspend fun fetchDiscoverFeed(
        feed: PornhwaDbDiscoverFeed,
        page: Int = 1,
        limit: Int = 20,
    ): PornhwaDbPaginatedEnvelope<PornhwaDbSeries> = withContext(Dispatchers.IO) {
        val path = feed.path ?: return@withContext browseSeries(page = page, limit = limit)
        val builder = "$API_BASE_URL$path".toHttpUrl().newBuilder()
        if (feed == PornhwaDbDiscoverFeed.RANDOM) {
            // /discover/random uses `count` (1..10), not `limit` or `page`
            builder.addQueryParameter("count", limit.coerceIn(1, 10).toString())
        } else {
            builder.addQueryParameter("page", page.coerceAtLeast(1).toString())
            builder.addQueryParameter("limit", limit.coerceIn(1, 50).toString())
        }
        executeWithRetry(GET(builder.build().toString()))
    }

    suspend fun getSimilarSeries(
        remoteId: Long,
        limit: Int = 12,
    ): List<PornhwaDbSeries> = withContext(Dispatchers.IO) {
        try {
            val url = "$API_BASE_URL/pornhwa/$remoteId/similar".toHttpUrl().newBuilder()
                .addQueryParameter("limit", limit.coerceIn(1, 50).toString())
                .build()
                .toString()
            executeWithRetry<PornhwaDbPaginatedEnvelope<PornhwaDbSeries>>(GET(url)).data
        } catch (e: PornhwaDbApiException) {
            if (e.isNotFound) emptyList() else throw e
        }
    }

    suspend fun searchScenes(
        filter: PornhwaDbSceneFilter,
        page: Int = 1,
        limit: Int = 20,
    ): PornhwaDbPaginatedEnvelope<PornhwaDbSceneSearchItem> = withContext(Dispatchers.IO) {
        val builder = "$API_BASE_URL/chapters/search".toHttpUrl().newBuilder()
            .addQueryParameter("page", page.coerceAtLeast(1).toString())
            .addQueryParameter("limit", limit.coerceIn(1, 50).toString())

        if (filter.tags.isNotEmpty()) {
            val csv = joinCsvWithinLimit(filter.tags, MAX_SCENE_TAG_CSV_LENGTH)
            if (csv.isNotEmpty()) {
                builder.addQueryParameter("tags", csv)
                builder.addQueryParameter("tagMode", filter.tagMode)
            }
        }
        if (filter.characterTags.isNotEmpty()) {
            val csv = joinCsvWithinLimit(filter.characterTags, MAX_SCENE_TAG_CSV_LENGTH)
            if (csv.isNotEmpty()) builder.addQueryParameter("characterTags", csv)
        }
        if (filter.statuses.isNotEmpty()) {
            val csv = joinCsvWithinLimit(filter.statuses, MAX_STATUS_CSV_LENGTH)
            if (csv.isNotEmpty()) builder.addQueryParameter("status", csv)
        }
        filter.minRating?.let {
            builder.addQueryParameter("minRating", it.toString())
        }
        if (filter.sort != "default") {
            builder.addQueryParameter("sort", filter.sort)
        }

        executeWithRetry(GET(builder.build().toString()))
    }

    suspend fun searchCharacters(
        name: String? = null,
        tags: Set<String> = emptySet(),
        page: Int = 1,
        limit: Int = 20,
    ): PornhwaDbPaginatedEnvelope<PornhwaDbCharacterSearchItem> = withContext(Dispatchers.IO) {
        val builder = "$API_BASE_URL/characters".toHttpUrl().newBuilder()
            .addQueryParameter("page", page.coerceAtLeast(1).toString())
            .addQueryParameter("limit", limit.coerceIn(1, 50).toString())

        val trimmed = name?.trim().orEmpty()
        if (trimmed.isNotEmpty()) {
            builder.addQueryParameter("name", trimmed.take(200))
        }
        if (tags.isNotEmpty()) {
            val csv = joinCsvWithinLimit(tags, MAX_SERIES_TAG_CSV_LENGTH)
            if (csv.isNotEmpty()) builder.addQueryParameter("tags", csv)
        }
        executeWithRetry(GET(builder.build().toString()))
    }

    suspend fun fetchTagGroups(): PornhwaDbTagGroups = withContext(Dispatchers.IO) {
        executeWithRetry<PornhwaDbEnvelope<PornhwaDbTagGroups>>(GET("$API_BASE_URL/tags")).data
    }

    suspend fun fetchChapterTags(): List<PornhwaDbTagOption> = withContext(Dispatchers.IO) {
        executeWithRetry<PornhwaDbEnvelope<List<PornhwaDbChapterTag>>>(GET("$API_BASE_URL/chapters/tags"))
            .data
            .map { PornhwaDbTagOption(name = it.name.trim(), count = it.count) }
            .filter { it.name.isNotEmpty() }
            .distinctBy { it.name.lowercase() }
            .sortedWith(
                compareByDescending<PornhwaDbTagOption> { it.count ?: -1 }
                    .thenBy { it.name.lowercase() },
            )
    }

    suspend fun getSeriesDetails(remoteId: Long): PornhwaDbSeries? = withContext(Dispatchers.IO) {
        try {
            val url = "$API_BASE_URL/pornhwa/$remoteId".toHttpUrl().newBuilder()
                .addQueryParameter("fields", DETAIL_FIELDS)
                .build()
                .toString()
            executeWithRetry<PornhwaDbEnvelope<PornhwaDbSeries>>(GET(url)).data
        } catch (e: PornhwaDbApiException) {
            if (e.isNotFound) null else throw e
        }
    }

    suspend fun getSeriesAsTrackSearch(remoteId: Long): TrackSearch? {
        return getSeriesDetails(remoteId)?.let(::toTrackSearch)
    }

    suspend fun fetchChaptersConditional(
        remoteId: Long,
        ifNoneMatch: String?,
    ): ConditionalResult<List<PornhwaDbChapterScene>> = withContext(Dispatchers.IO) {
        // Paginate with limit=100; safety cap prevents unbounded memory/quota usage on huge series
        val allScenes = mutableListOf<PornhwaDbChapterScene>()
        var page = 1
        var firstEtag: String? = null
        var truncated = false

        while (page <= MAX_SCENE_PAGES) {
            val url = "$API_BASE_URL/pornhwa/$remoteId/chapters".toHttpUrl().newBuilder()
                .addQueryParameter("page", page.toString())
                .addQueryParameter("limit", "100")
                .build()
                .toString()

            val headers = if (page == 1 && !ifNoneMatch.isNullOrBlank()) {
                Headers.Builder().add("If-None-Match", ifNoneMatch).build()
            } else {
                Headers.Builder().build()
            }

            val response = executeConditional<PornhwaDbPaginatedEnvelope<PornhwaDbChapterScene>>(
                request = GET(url, headers = headers),
            )
            if (page == 1 && response.notModified) {
                return@withContext ConditionalResult(
                    notModified = true,
                    data = null,
                    etag =
                    response.etag ?: ifNoneMatch,
                )
            }
            if (page == 1) {
                firstEtag = response.etag
            }
            val payload = response.data ?: break
            allScenes += payload.data
            if (payload.pagination?.hasMore != true) break
            if (page == MAX_SCENE_PAGES) {
                truncated = true
                break
            }
            page++
        }

        // Only store the ETag when all pages were fetched so a truncated list is never treated as current
        ConditionalResult(
            notModified = false,
            data = allScenes,
            etag = if (truncated) null else firstEtag,
        )
    }

    suspend fun fetchCharactersConditional(
        remoteId: Long,
        ifNoneMatch: String?,
    ): ConditionalResult<List<PornhwaDbCharacter>> = withContext(Dispatchers.IO) {
        val url = "$API_BASE_URL/pornhwa/$remoteId/characters"
        val headers = if (!ifNoneMatch.isNullOrBlank()) {
            Headers.Builder().add("If-None-Match", ifNoneMatch).build()
        } else {
            Headers.Builder().build()
        }
        val response = executeConditional<PornhwaDbEnvelope<List<PornhwaDbCharacter>>>(
            request = GET(url, headers = headers),
        )
        ConditionalResult(
            notModified = response.notModified,
            data = response.data?.data,
            etag = response.etag ?: ifNoneMatch,
        )
    }

    suspend fun getTrackingEntry(remoteId: Long): PornhwaDbTrackingEntry? = withContext(Dispatchers.IO) {
        try {
            val url = "$API_BASE_URL/me/tracking/$remoteId"
            val (envelope, etag) = executeWithEtag<PornhwaDbEnvelope<PornhwaDbTrackingEntry>>(GET(url))
            if (!etag.isNullOrBlank()) {
                trackingEtags[remoteId] = etag
            }
            envelope.data
        } catch (e: PornhwaDbApiException) {
            if (e.isNotFound) {
                trackingEtags.remove(remoteId)
                null
            } else {
                throw e
            }
        }
    }

    suspend fun getRating(remoteId: Long): PornhwaDbRatingState? = withContext(Dispatchers.IO) {
        try {
            executeWithRetry<PornhwaDbEnvelope<PornhwaDbRatingState>>(
                GET("$API_BASE_URL/me/tracking/$remoteId/rating"),
            ).data
        } catch (e: PornhwaDbApiException) {
            if (e.isNotFound) null else throw e
        }
    }

    suspend fun upsertTrackingEntry(
        track: Track,
        defaultPrivate: Boolean,
        isCreate: Boolean,
        retryOnPreconditionFailed: Boolean = true,
        preserveTrackPrivate: Boolean = false,
    ): PornhwaDbTrackingEntry = withContext(Dispatchers.IO) {
        val remoteId = track.remote_id
        val timeZone = TimeZoneContext.System.currentTimeZone()
        val bodyJson = buildJsonObject {
            put("status", track.toPornhwaDbApiStatus())
            val chapter = track.last_chapter_read.toInt().coerceIn(0, 10_000)
            put("currentChapter", chapter)
            val startedAt = track.started_reading_date?.toLocalDate(timeZone)?.toString()
            if (startedAt != null) {
                put("startedAt", startedAt)
            } else if (!isCreate) {
                put("startedAt", null as String?)
            }
            val finishedAt = track.finished_reading_date?.toLocalDate(timeZone)?.toString()
            if (finishedAt != null) {
                put("finishedAt", finishedAt)
            } else if (!isCreate) {
                put("finishedAt", null as String?)
            }
            put("isPrivate", if (isCreate && !preserveTrackPrivate) defaultPrivate else track.private)
            // Omit notes, priority, and timesCompleted so existing server values are preserved
        }

        val headersBuilder = Headers.Builder()
            .add("Content-Type", APP_JSON)
        val cachedEtag = trackingEtags[remoteId]
        if (!isCreate && !cachedEtag.isNullOrBlank()) {
            headersBuilder.add("If-Match", cachedEtag)
        }

        val request = PUT(
            url = "$API_BASE_URL/me/tracking/$remoteId",
            headers = headersBuilder.build(),
            body = bodyJson.toString().toRequestBody(JSON_MEDIA_TYPE),
        )

        try {
            val (envelope, newEtag) = executeWithEtag<PornhwaDbEnvelope<PornhwaDbTrackingEntry>>(request)
            if (!newEtag.isNullOrBlank()) {
                trackingEtags[remoteId] = newEtag
            }
            envelope.data
        } catch (e: PornhwaDbApiException) {
            if (e.isPreconditionFailed && retryOnPreconditionFailed) {
                // Re-read the latest ETag and retry once while keeping explicit per-entry privacy
                val fresh = getTrackingEntry(remoteId)
                return@withContext upsertTrackingEntry(
                    track = track,
                    defaultPrivate = defaultPrivate,
                    isCreate = fresh == null,
                    retryOnPreconditionFailed = false,
                    preserveTrackPrivate = true,
                )
            }
            throw e
        }
    }

    suspend fun deleteTrackingEntry(track: DomainTrack) = withContext(Dispatchers.IO) {
        val remoteId = track.remoteId
        val headersBuilder = Headers.Builder()
        trackingEtags[remoteId]?.let { headersBuilder.add("If-Match", it) }
        val request = DELETE(
            url = "$API_BASE_URL/me/tracking/$remoteId",
            headers = headersBuilder.build(),
        )
        try {
            executeEmpty(request)
            trackingEtags.remove(remoteId)
        } catch (e: PornhwaDbApiException) {
            if (e.isPreconditionFailed) {
                val fresh = getTrackingEntry(remoteId)
                if (fresh == null) {
                    trackingEtags.remove(remoteId)
                    return@withContext
                }
                val retryHeaders = Headers.Builder().apply {
                    trackingEtags[remoteId]?.let { add("If-Match", it) }
                }.build()
                executeEmpty(DELETE("$API_BASE_URL/me/tracking/$remoteId", headers = retryHeaders))
                trackingEtags.remove(remoteId)
            } else {
                throw e
            }
        }
    }

    suspend fun markCompleted(remoteId: Long): PornhwaDbTrackingEntry = withContext(Dispatchers.IO) {
        try {
            doMarkCompleted(remoteId)
        } catch (e: PornhwaDbApiException) {
            if (e.isPreconditionFailed) {
                val _ = getTrackingEntry(remoteId)
                doMarkCompleted(remoteId)
            } else {
                throw e
            }
        }
    }

    private suspend fun doMarkCompleted(remoteId: Long): PornhwaDbTrackingEntry {
        val headersBuilder = Headers.Builder()
            .add("Idempotency-Key", UUID.randomUUID().toString())
        trackingEtags[remoteId]?.let { headersBuilder.add("If-Match", it) }
        val request = POST(
            url = "$API_BASE_URL/me/tracking/$remoteId/actions/mark-completed",
            headers = headersBuilder.build(),
            body = "{}".toRequestBody(JSON_MEDIA_TYPE),
        )
        val (envelope, newEtag) = executeWithEtag<PornhwaDbEnvelope<PornhwaDbTrackingEntry>>(request)
        if (!newEtag.isNullOrBlank()) {
            trackingEtags[remoteId] = newEtag
        }
        return envelope.data
    }

    suspend fun getFavorite(remoteId: Long): Boolean = withContext(Dispatchers.IO) {
        executeWithRetry<PornhwaDbEnvelope<PornhwaDbFavoriteState>>(
            GET("$API_BASE_URL/me/tracking/$remoteId/favorite"),
        ).data.favorited
    }

    suspend fun setFavorite(remoteId: Long, favorited: Boolean) = withContext(Dispatchers.IO) {
        if (favorited) {
            executeEmpty(
                PUT(
                    url = "$API_BASE_URL/me/tracking/$remoteId/favorite",
                    headers = Headers.Builder().add("Content-Type", APP_JSON).build(),
                    body = "{}".toRequestBody(JSON_MEDIA_TYPE),
                ),
            )
        } else {
            executeEmpty(DELETE("$API_BASE_URL/me/tracking/$remoteId/favorite"))
        }
    }

    suspend fun updateTrackingExtras(
        remoteId: Long,
        status: String,
        notes: String?,
        priority: Int?,
        retryOnPreconditionFailed: Boolean = true,
    ): PornhwaDbTrackingEntry = withContext(Dispatchers.IO) {
        val bodyJson = buildJsonObject {
            put("status", status)
            put("notes", notes?.trim()?.take(2000)?.ifEmpty { null })
            put("priority", priority?.coerceIn(1, 5))
        }
        val headersBuilder = Headers.Builder().add("Content-Type", APP_JSON)
        trackingEtags[remoteId]?.let { headersBuilder.add("If-Match", it) }

        val request = PUT(
            url = "$API_BASE_URL/me/tracking/$remoteId",
            headers = headersBuilder.build(),
            body = bodyJson.toString().toRequestBody(JSON_MEDIA_TYPE),
        )
        try {
            val (envelope, newEtag) = executeWithEtag<PornhwaDbEnvelope<PornhwaDbTrackingEntry>>(request)
            if (!newEtag.isNullOrBlank()) {
                trackingEtags[remoteId] = newEtag
            }
            envelope.data
        } catch (e: PornhwaDbApiException) {
            if (e.isPreconditionFailed && retryOnPreconditionFailed) {
                val fresh = getTrackingEntry(remoteId) ?: throw e
                return@withContext updateTrackingExtras(
                    remoteId = remoteId,
                    status = fresh.status,
                    notes = notes,
                    priority = priority,
                    retryOnPreconditionFailed = false,
                )
            }
            throw e
        }
    }

    suspend fun setRating(remoteId: Long, score: Double): RatingWriteOutcome = withContext(Dispatchers.IO) {
        if (score <= 0.0) {
            executeEmpty(DELETE("$API_BASE_URL/me/tracking/$remoteId/rating"))
            return@withContext RatingWriteOutcome(accepted = true, pendingModeration = false, rating = null)
        }

        val body = buildJsonObject {
            put("rating", score.coerceIn(0.5, 5.0))
        }.toString().toRequestBody(JSON_MEDIA_TYPE)

        val request = Request.Builder()
            .url("$API_BASE_URL/me/tracking/$remoteId/rating")
            .patch(body)
            .header("Content-Type", APP_JSON)
            .build()

        executeRaw(request) { response ->
            val rawBody = response.body.string()
            val pending = response.code == 202
            if (!pending && !response.isSuccessful) {
                throw parseApiError(response, rawBody)
            }
            val parsed = runCatching {
                json.decodeFromString<PornhwaDbEnvelope<PornhwaDbRatingWriteResult>>(rawBody)
            }.getOrNull()
            RatingWriteOutcome(
                accepted = true,
                pendingModeration = pending,
                rating = parsed?.data?.rating ?: score,
            )
        }
    }

    private fun toTrackSearch(item: PornhwaDbSeries): TrackSearch {
        return TrackSearch.create(trackerId).apply {
            remote_id = item.id
            title = item.title
            summary = item.description?.trim().orEmpty()
            score = item.averageRating ?: -1.0
            cover_url = item.coverImage.orEmpty()
            tracking_url = buildSeriesWebUrl(item.id, item.slug)
            publishing_status = item.status.orEmpty()
            start_date = when {
                item.releaseYear != null && item.releaseMonth != null ->
                    "%04d-%02d".format(item.releaseYear, item.releaseMonth)
                item.releaseYear != null -> item.releaseYear.toString()
                else -> ""
            }
            authors = item.authors
            artists = item.artists
            total_chapters = item.totalChapters?.toLong() ?: 0L
        }
    }

    private suspend inline fun <reified T> executeWithRetry(request: Request): T {
        return executeWithEtag<T>(request).first
    }

    private suspend inline fun <reified T> executeWithEtag(request: Request): Pair<T, String?> {
        return executeRaw(request) { response ->
            val rawBody = response.body.string()
            if (!response.isSuccessful) throw parseApiError(response, rawBody)
            json.decodeFromString<T>(rawBody) to response.header("ETag")
        }
    }

    private suspend inline fun <reified T> executeConditional(request: Request): ConditionalResult<T> {
        return executeRaw(request) { response ->
            if (response.code == 304) {
                ConditionalResult(
                    notModified = true,
                    data = null,
                    etag = response.header("ETag"),
                )
            } else {
                val rawBody = response.body.string()
                if (!response.isSuccessful) throw parseApiError(response, rawBody)
                ConditionalResult(
                    notModified = false,
                    data = json.decodeFromString<T>(rawBody),
                    etag = response.header("ETag"),
                )
            }
        }
    }

    private suspend fun executeEmpty(request: Request) {
        executeRaw(request) { response ->
            if (!response.isSuccessful && response.code != 204) {
                throw parseApiError(response, response.body.string())
            }
        }
    }

    private suspend fun <R> executeRaw(request: Request, handle: (Response) -> R): R {
        var attempt = 0
        while (true) {
            attempt++
            try {
                return authClient.newCall(request).execute().use(handle)
            } catch (e: PornhwaDbApiException) {
                if (e.isRateLimited && attempt < MAX_RATE_LIMIT_ATTEMPTS) {
                    val waitSeconds = e.retryAfterSeconds ?: 2L
                    if (waitSeconds <= MAX_INLINE_RETRY_SECONDS) {
                        delay(waitSeconds * 1000L)
                        continue
                    }
                }
                throw e
            }
        }
    }

    private fun parseApiError(response: Response, rawBody: String): PornhwaDbApiException {
        val parsed = runCatching {
            json.decodeFromString<PornhwaDbErrorResponse>(rawBody)
        }.getOrNull()
        val code = parsed?.code.orEmpty().ifEmpty { "HTTP_${response.code}" }
        val requestId = parsed?.requestId ?: response.header("X-Request-ID")
        val requiredScope = (parsed?.details as? JsonObject)
            ?.get("requiredScope")
            ?.jsonPrimitive
            ?.content
        val retryAfter = parseRetryAfterSeconds(
            headerValue = response.header("Retry-After"),
            bodyRetryAfter = parsed?.retryAfter,
        )
        val message = parsed?.error.orEmpty().ifEmpty {
            "PornhwaDB request failed (HTTP ${response.code})"
        }
        val exception = PornhwaDbApiException(
            statusCode = response.code,
            code = code,
            message = message,
            requestId = requestId,
            requiredScope = requiredScope,
            retryAfterSeconds = retryAfter,
        )
        // Log only non-identifying metadata (status, code, requestId) — never keys, titles, or bodies
        logcat(LogPriority.WARN) {
            "PornhwaDB API error status=${response.code} code=$code requestId=$requestId"
        }
        if (exception.isAuthFailure) {
            onAuthFailure()
        }
        return exception
    }

    companion object {
        const val WEB_BASE_URL = "https://pornhwadb.com"
        const val API_BASE_URL = "$WEB_BASE_URL/api/v1"

        private const val APP_JSON = "application/json"
        private val JSON_MEDIA_TYPE = APP_JSON.toMediaType()

        private const val SEARCH_FIELDS =
            "id,title,slug,coverImage,status,description,artists,authors,releaseYear,releaseMonth,genreTags,averageRating,totalChapters"
        private const val DETAIL_FIELDS = SEARCH_FIELDS

        private const val MAX_SCENE_PAGES = 10
        private const val MAX_RATE_LIMIT_ATTEMPTS = 2
        private const val MAX_INLINE_RETRY_SECONDS = 15L
        private const val MAX_STATUS_CSV_LENGTH = 128
        private const val MAX_SCENE_TAG_CSV_LENGTH = 500
        private const val MAX_SERIES_TAG_CSV_LENGTH = 2000
    }
}
