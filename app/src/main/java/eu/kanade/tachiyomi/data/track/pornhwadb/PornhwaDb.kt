package eu.kanade.tachiyomi.data.track.pornhwadb

import dev.icerock.moko.resources.StringResource
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.domain.track.model.toDomainTrack
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.database.models.Track
import eu.kanade.tachiyomi.data.track.BaseTracker
import eu.kanade.tachiyomi.data.track.DeletableTracker
import eu.kanade.tachiyomi.data.track.TrackerDependencies
import eu.kanade.tachiyomi.data.track.model.TrackSearch
import eu.kanade.tachiyomi.data.track.pornhwadb.dto.PornhwaDbCachedSeriesMetadata
import eu.kanade.tachiyomi.data.track.pornhwadb.dto.PornhwaDbTagGroups
import eu.kanade.tachiyomi.data.track.pornhwadb.dto.PornhwaDbTagOption
import eu.kanade.tachiyomi.data.track.pornhwadb.dto.PornhwaDbTrackingEntry
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import tachiyomi.i18n.MR
import java.util.concurrent.atomic.AtomicLong
import tachiyomi.domain.track.model.Track as DomainTrack

@Inject
@SingleIn(AppScope::class)
class PornhwaDb(
    dependencies: TrackerDependencies,
    private val json: Json,
) : BaseTracker(TRACKER_ID, "PornhwaDB", dependencies),
    DeletableTracker {

    private val context = dependencies.context
    private val upsertTrack by dependencies.upsertTrack

    private val interceptor by lazy {
        PornhwaDbInterceptor(apiKeyProvider = ::getPassword)
    }

    internal val api by lazy {
        PornhwaDbApi(
            trackerId = id,
            baseClient = client,
            interceptor = interceptor,
            json = json,
            onAuthFailure = { trackPreferences.trackAuthExpired(this).set(true) },
        )
    }

    val metadataCache by lazy {
        PornhwaDbMetadataCache(
            context = context,
            json = json,
            activeApiKeyProvider = ::getPassword,
        )
    }

    private val tagCacheMutex = Mutex()
    private val tagCacheGeneration = AtomicLong(0L)

    @Volatile
    private var cachedTagGroups: PornhwaDbTagGroups? = null

    @Volatile
    private var cachedChapterTags: List<PornhwaDbTagOption>? = null

    override val supportsReadingDates: Boolean = true
    override val supportsPrivateTracking: Boolean = true

    val hasLibraryReadScope: Boolean
        get() = SCOPE_LIBRARY_READ in getScopes()

    val hasLibraryWriteScope: Boolean
        get() = SCOPE_LIBRARY_WRITE in getScopes() && hasLibraryReadScope

    val isCatalogueOnly: Boolean
        get() = !hasLibraryReadScope

    override fun getLogo(): Int = R.drawable.brand_pornhwadb

    override fun getStatusList(): List<Long> = listOf(
        READING,
        COMPLETED,
        ON_HOLD,
        DROPPED,
        PLAN_TO_READ,
        REREADING,
    )

    override fun getStatus(status: Long): StringResource? = when (status) {
        READING -> MR.strings.reading
        COMPLETED -> MR.strings.completed
        ON_HOLD -> MR.strings.on_hold
        DROPPED -> MR.strings.dropped
        PLAN_TO_READ -> MR.strings.plan_to_read
        REREADING -> MR.strings.repeating
        else -> null
    }

    override fun getReadingStatus(): Long = READING

    override fun getRereadingStatus(): Long = REREADING

    override fun getCompletionStatus(): Long = COMPLETED

    override fun getScoreList(): List<String> = SCORE_LIST

    override fun get10PointScore(track: DomainTrack): Double = track.score * 2.0

    override fun indexToScore(index: Int): Double = if (index <=
        0
    ) {
        0.0
    } else {
        SCORE_LIST.getOrNull(index)?.toDoubleOrNull() ?: 0.0
    }

    override fun displayScore(track: DomainTrack): String = formatPornhwaDbScore(track.score)

    override suspend fun update(track: Track, didReadChapter: Boolean): Track {
        if (track.status != COMPLETED && didReadChapter) {
            if (track.total_chapters > 0 && track.last_chapter_read.toLong() == track.total_chapters) {
                track.status = COMPLETED
                track.finished_reading_date = System.currentTimeMillis()
            } else if (track.status != REREADING) {
                track.status = READING
                if (track.last_chapter_read == 1.0 && track.started_reading_date == 0L) {
                    track.started_reading_date = System.currentTimeMillis()
                }
            }
        }

        if (!hasLibraryWriteScope) {
            return track
        }

        val entry = api.upsertTrackingEntry(
            track = track,
            defaultPrivate = trackPreferences.pornhwaDbPrivateByDefault.get(),
            isCreate = false,
        )
        applyTrackingEntry(track, entry)
        return track
    }

    override suspend fun setRemoteScore(track: Track, scoreString: String) {
        val newScore = indexToScore(getScoreList().indexOf(scoreString))
        track.score = newScore
        withContext(Dispatchers.IO) {
            try {
                if (!hasLibraryWriteScope) {
                    withContext(Dispatchers.Main) {
                        context.toast(MR.strings.pornhwadb_rating_scope_missing)
                    }
                    return@withContext
                }
                val outcome = api.setRating(track.remote_id, newScore)
                track.score = outcome.rating ?: newScore
                track.toDomainTrack(idRequired = false)?.let {
                    upsertTrack.await(it)
                }
                if (outcome.pendingModeration) {
                    withContext(Dispatchers.Main) {
                        context.toast(MR.strings.pornhwadb_rating_pending)
                    }
                }
            } catch (e: Exception) {
                logcat(LogPriority.ERROR, e) { "Failed to update PornhwaDB rating id=$id" }
                withContext(Dispatchers.Main) {
                    context.toast(e.message)
                }
            }
        }
    }

    override suspend fun bind(track: Track, hasReadChapters: Boolean): Track {
        val defaultPrivate = trackPreferences.pornhwaDbPrivateByDefault.get()
        track.private = defaultPrivate

        if (!hasLibraryReadScope) {
            // Catalogue-only mode: keep link locally for scene/character metadata without touching /me/tracking
            track.status = if (hasReadChapters) READING else PLAN_TO_READ
            val details = api.getSeriesDetails(track.remote_id)
            if (details != null) {
                track.title = details.title
                track.total_chapters = details.totalChapters?.toLong() ?: 0L
                track.tracking_url = buildSeriesWebUrl(details.id, details.slug)
            }
            return track
        }

        val remoteEntry = api.getTrackingEntry(track.remote_id)
        return if (remoteEntry != null) {
            applyTrackingEntry(track, remoteEntry)
            val rating = api.getRating(track.remote_id)
            track.score = rating?.pendingRating ?: rating?.rating ?: 0.0

            var shouldPushStatus = false
            if (track.status != COMPLETED && hasReadChapters && track.status != REREADING && track.status != READING) {
                track.status = READING
                shouldPushStatus = true
            }
            if (shouldPushStatus && hasLibraryWriteScope) {
                val updated = api.upsertTrackingEntry(
                    track = track,
                    defaultPrivate = defaultPrivate,
                    isCreate = false,
                )
                applyTrackingEntry(track, updated)
            }
            track
        } else {
            track.status = if (hasReadChapters) READING else PLAN_TO_READ
            track.score = 0.0
            if (hasLibraryWriteScope) {
                val created = api.upsertTrackingEntry(
                    track = track,
                    defaultPrivate = defaultPrivate,
                    isCreate = true,
                )
                applyTrackingEntry(track, created)
            }
            track
        }
    }

    override suspend fun search(query: String): List<TrackSearch> {
        val trimmed = query.trim()
        if (trimmed.startsWith(SEARCH_ID_PREFIX)) {
            val numericId = trimmed.substringAfter(SEARCH_ID_PREFIX).trim().toLongOrNull()
            if (numericId != null) {
                return api.getSeriesAsTrackSearch(numericId)?.let(::listOf).orEmpty()
            }
        }
        return api.search(trimmed)
    }

    override suspend fun refresh(track: Track): Track {
        if (!hasLibraryReadScope) {
            val details = api.getSeriesDetails(track.remote_id) ?: return track
            track.title = details.title
            track.total_chapters = details.totalChapters?.toLong() ?: 0L
            track.tracking_url = buildSeriesWebUrl(details.id, details.slug)
            return track
        }

        val entry =
            api.getTrackingEntry(track.remote_id) ?: throw Exception("Series not found in PornhwaDB tracking list")
        applyTrackingEntry(track, entry)
        val rating = api.getRating(track.remote_id)
        track.score = rating?.pendingRating ?: rating?.rating ?: 0.0

        // reader_only series return 404 on catalogue endpoints — skip gracefully
        if (entry.pornhwa.listing != LISTING_READER_ONLY) {
            api.getSeriesDetails(track.remote_id)?.let { details ->
                track.title = details.title
                track.total_chapters = details.totalChapters?.toLong() ?: track.total_chapters
                track.tracking_url = buildSeriesWebUrl(details.id, details.slug)
            }
        }
        return track
    }

    override suspend fun delete(track: DomainTrack) {
        if (!hasLibraryWriteScope) return
        api.deleteTrackingEntry(track)
    }

    override suspend fun login(username: String, password: String) {
        val apiKey = password.trim()
        if (apiKey.isEmpty()) {
            throw IllegalArgumentException("API key cannot be empty")
        }

        val oldKeyHash = hashApiKey(getPassword())
        val newKeyHash = hashApiKey(apiKey)
        val result = api.verifyApiKey(apiKey)

        if (oldKeyHash != newKeyHash) {
            api.clearEtags()
            metadataCache.clear()
            clearTagCache()
        }

        when (result) {
            is AuthCheckResult.Full -> {
                val me = result.me
                saveScopes(me.scopes)
                saveDisplayUsername(me.username)
                saveCredentials(me.username, apiKey)
            }
            is AuthCheckResult.CatalogueOnly -> {
                saveScopes(listOf(SCOPE_CATALOGUE_READ))
                saveDisplayUsername(CATALOGUE_ONLY_LABEL)
                saveCredentials(CATALOGUE_ONLY_LABEL, apiKey)
            }
        }
    }

    override suspend fun updateUserConfig() {
        val key = getPassword()
        if (key.isEmpty()) return
        when (val result = api.verifyApiKey(key)) {
            is AuthCheckResult.Full -> {
                saveScopes(result.me.scopes)
                saveDisplayUsername(result.me.username)
            }
            is AuthCheckResult.CatalogueOnly -> {
                saveScopes(listOf(SCOPE_CATALOGUE_READ))
                saveDisplayUsername(CATALOGUE_ONLY_LABEL)
            }
        }
    }

    override fun logout() {
        super.logout()
        trackPreferences.pornhwaDbScopes.delete()
        trackPreferences.trackDisplayUsername(this).delete()
        api.clearEtags()
        metadataCache.clear()
        clearTagCache()
    }

    suspend fun getTagGroups(forceRefresh: Boolean = false): PornhwaDbTagGroups = tagCacheMutex.withLock {
        if (!forceRefresh) {
            cachedTagGroups?.let { return it }
        }
        val gen = tagCacheGeneration.get()
        val fetched = api.fetchTagGroups()
        if (gen == tagCacheGeneration.get()) {
            cachedTagGroups = fetched
        }
        return fetched
    }

    suspend fun getChapterTags(forceRefresh: Boolean = false): List<PornhwaDbTagOption> = tagCacheMutex.withLock {
        if (!forceRefresh) {
            cachedChapterTags?.let { return it }
        }
        val gen = tagCacheGeneration.get()
        val fetched = api.fetchChapterTags()
        if (gen == tagCacheGeneration.get()) {
            cachedChapterTags = fetched
        }
        return fetched
    }

    private fun clearTagCache() {
        tagCacheGeneration.incrementAndGet()
        cachedTagGroups = null
        cachedChapterTags = null
    }

    fun observeMetadata(remoteId: Long): StateFlow<PornhwaDbCachedSeriesMetadata?> {
        return metadataCache.observe(remoteId)
    }

    suspend fun fetchMetadata(
        remoteId: Long,
        forceRefresh: Boolean = false,
    ): PornhwaDbCachedSeriesMetadata? {
        if (!isLoggedIn) return null
        return metadataCache.getOrFetch(
            remoteId = remoteId,
            apiKey = getPassword(),
            api = api,
            forceRefresh = forceRefresh,
        )
    }

    fun clearMetadataCache() {
        metadataCache.clear()
    }

    suspend fun getRemoteDetails(remoteId: Long): PornhwaDbRemoteDetails? {
        if (!isLoggedIn || !hasLibraryReadScope) return null
        val entry = api.getTrackingEntry(remoteId) ?: return null
        val favorited = api.getFavorite(remoteId)
        return PornhwaDbRemoteDetails(
            status = entry.status,
            favorited = favorited,
            notes = entry.notes.orEmpty(),
            priority = entry.priority,
            timesCompleted = entry.timesCompleted,
        )
    }

    suspend fun setFavorite(remoteId: Long, favorited: Boolean) {
        if (!hasLibraryWriteScope) return
        api.setFavorite(remoteId, favorited)
    }

    suspend fun updateNotesAndPriority(
        remoteId: Long,
        status: String,
        notes: String,
        priority: Int?,
    ): PornhwaDbTrackingEntry {
        return api.updateTrackingExtras(
            remoteId = remoteId,
            status = status,
            notes = notes,
            priority = priority,
        )
    }

    suspend fun markCompletedRemote(track: DomainTrack): PornhwaDbTrackingEntry? {
        if (!hasLibraryWriteScope) return null
        val entry = api.markCompleted(track.remoteId)
        val dbTrack = eu.kanade.tachiyomi.data.database.models.Track.create(id).apply {
            id = track.id
            manga_id = track.mangaId
            library_id = track.libraryId
            remote_id = track.remoteId
            score = track.score
            applyTrackingEntry(this, entry)
        }
        dbTrack.toDomainTrack(idRequired = true)?.let { upsertTrack.await(it) }
        return entry
    }

    private fun getScopes(): Set<String> {
        val raw = trackPreferences.pornhwaDbScopes.get()
        if (raw.isBlank()) return emptySet()
        return raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    }

    private fun saveScopes(scopes: List<String>) {
        trackPreferences.pornhwaDbScopes.set(scopes.joinToString(","))
    }

    private fun applyTrackingEntry(track: Track, entry: PornhwaDbTrackingEntry) {
        track.remote_id = entry.pornhwa.id
        track.title = entry.pornhwa.title
        track.status = entry.status.toPornhwaDbTrackStatus()
        track.last_chapter_read = entry.currentChapter?.toDouble() ?: 0.0
        track.total_chapters = entry.pornhwa.totalChapters?.toLong() ?: track.total_chapters
        track.started_reading_date = parseIsoDateMillis(entry.startedAt)
        track.finished_reading_date = parseIsoDateMillis(entry.finishedAt)
        track.private = entry.isPrivate
        track.tracking_url = buildSeriesWebUrl(entry.pornhwa.id, entry.pornhwa.slug)
    }

    companion object {
        // High ID avoids colliding with future upstream trackers (1L..12L currently used)
        const val TRACKER_ID = 100L

        const val READING = 1L
        const val COMPLETED = 2L
        const val ON_HOLD = 3L
        const val DROPPED = 4L
        const val PLAN_TO_READ = 5L
        const val REREADING = 6L

        const val SCOPE_CATALOGUE_READ = "catalogue:read"
        const val SCOPE_LIBRARY_READ = "library:read"
        const val SCOPE_LIBRARY_WRITE = "library:write"

        private const val LISTING_READER_ONLY = "reader_only"
        private const val CATALOGUE_ONLY_LABEL = "Catalogue-only"
        private const val SEARCH_ID_PREFIX = "id:"

        private val SCORE_LIST = listOf(
            "-",
            "0.5",
            "1.0",
            "1.5",
            "2.0",
            "2.5",
            "3.0",
            "3.5",
            "4.0",
            "4.5",
            "5.0",
        )
    }
}

data class PornhwaDbRemoteDetails(
    val status: String,
    val favorited: Boolean,
    val notes: String,
    val priority: Int?,
    val timesCompleted: Int,
)
