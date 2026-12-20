package eu.kanade.tachiyomi.data.track.pornhwadb.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
data class PornhwaDbEnvelope<T>(
    val data: T,
    val requestId: String? = null,
)

@Serializable
data class PornhwaDbPaginatedEnvelope<T>(
    val data: List<T>,
    val pagination: PornhwaDbPagination? = null,
    val requestId: String? = null,
)

@Serializable
data class PornhwaDbPagination(
    val page: Int = 1,
    val limit: Int = 20,
    val total: Int = 0,
    val totalPages: Int = 1,
    val hasMore: Boolean = false,
    val truncated: Boolean = false,
)

@Serializable
data class PornhwaDbSeries(
    val id: Long,
    val title: String,
    val slug: String = "",
    val coverImage: String? = null,
    val status: String? = null,
    val orientation: String? = null,
    val description: String? = null,
    val artists: List<String> = emptyList(),
    val authors: List<String> = emptyList(),
    val releaseYear: Int? = null,
    val releaseMonth: Int? = null,
    val genreTags: List<String> = emptyList(),
    val averageRating: Double? = null,
    val totalRatings: Int = 0,
    val chapterCount: Int = 0,
    val totalChapters: Int? = null,
)

@Serializable
data class PornhwaDbCharacter(
    val id: Long,
    val name: String,
    val image: String? = null,
    val role: String? = null,
    val tags: List<String> = emptyList(),
    val alternativeNames: List<String> = emptyList(),
    val description: String? = null,
)

@Serializable
data class PornhwaDbChapterScene(
    val id: Long,
    val chapterStart: Int,
    val chapterEnd: Int? = null,
    val description: String? = null,
    val tags: List<String> = emptyList(),
    val characters: List<PornhwaDbCharacter> = emptyList(),
)

@Serializable
data class PornhwaDbTrackingSeries(
    val id: Long,
    val title: String,
    val slug: String = "",
    val listing: String = "public",
    val coverImage: String? = null,
    val status: String? = null,
    val totalChapters: Int? = null,
    val genreTags: List<String> = emptyList(),
)

@Serializable
data class PornhwaDbTrackingEntry(
    val id: Long,
    val pornhwa: PornhwaDbTrackingSeries,
    val status: String,
    val currentChapter: Int? = null,
    val startedAt: String? = null,
    val finishedAt: String? = null,
    val notes: String? = null,
    val timesCompleted: Int = 0,
    val priority: Int? = null,
    val isPrivate: Boolean = false,
    val hasReview: Boolean = false,
)

@Serializable
data class PornhwaDbRatingState(
    val rating: Double? = null,
    val pendingRating: Double? = null,
)

@Serializable
data class PornhwaDbRatingWriteResult(
    val rating: Double? = null,
    val moderationStatus: String? = null,
)

@Serializable
data class PornhwaDbFavoriteState(
    val favorited: Boolean = false,
)

@Serializable
data class PornhwaDbMe(
    val uid: String,
    val username: String,
    val scopes: List<String> = emptyList(),
    val limits: PornhwaDbLimits? = null,
)

@Serializable
data class PornhwaDbLimits(
    val requestsPerMinute: Int = 100,
    val mutationsPerMinute: Int = 30,
    val mutationsPerHour: Int = 500,
)

@Serializable
data class PornhwaDbErrorResponse(
    val error: String = "",
    val code: String = "",
    val requestId: String? = null,
    val details: JsonElement? = null,
    val retryAfter: Int? = null,
)

@Serializable
data class PornhwaDbCachedSeriesMetadata(
    val remoteId: Long,
    val apiKeyHash: String,
    val chaptersEtag: String? = null,
    val charactersEtag: String? = null,
    val chaptersFetchedAt: Long = 0L,
    val charactersFetchedAt: Long = 0L,
    val readerOnly: Boolean = false,
    val scenes: List<PornhwaDbChapterScene> = emptyList(),
    val characters: List<PornhwaDbCharacter> = emptyList(),
) {
    @SerialName("version")
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION

    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}
