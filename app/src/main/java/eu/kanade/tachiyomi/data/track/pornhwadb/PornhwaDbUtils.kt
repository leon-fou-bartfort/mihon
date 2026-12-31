package eu.kanade.tachiyomi.data.track.pornhwadb

import eu.kanade.tachiyomi.data.database.models.Track
import eu.kanade.tachiyomi.data.track.pornhwadb.dto.PornhwaDbChapterScene
import eu.kanade.tachiyomi.data.track.pornhwadb.dto.PornhwaDbCharacter
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import java.security.MessageDigest
import kotlin.math.floor

internal fun Track.toPornhwaDbApiStatus(): String = status.toPornhwaDbApiStatus()

internal fun Long.toPornhwaDbApiStatus(): String = when (this) {
    PornhwaDb.READING -> "reading"
    PornhwaDb.COMPLETED -> "completed"
    PornhwaDb.ON_HOLD -> "on_hold"
    PornhwaDb.DROPPED -> "dropped"
    PornhwaDb.PLAN_TO_READ -> "plan_to_read"
    PornhwaDb.REREADING -> "re_reading"
    else -> "reading"
}

internal fun String.toPornhwaDbTrackStatus(): Long = when (this) {
    "reading" -> PornhwaDb.READING
    "completed" -> PornhwaDb.COMPLETED
    "on_hold" -> PornhwaDb.ON_HOLD
    "dropped" -> PornhwaDb.DROPPED
    "plan_to_read" -> PornhwaDb.PLAN_TO_READ
    "re_reading" -> PornhwaDb.REREADING
    else -> PornhwaDb.READING
}

internal fun parseIsoDateMillis(isoDate: String?): Long {
    if (isoDate.isNullOrBlank()) return 0L
    return runCatching {
        LocalDate.parse(isoDate.substringBefore("T"))
            .atStartOfDayIn(TimeZone.currentSystemDefault())
            .toEpochMilliseconds()
    }.getOrDefault(0L)
}

internal fun formatPornhwaDbScore(score: Double): String {
    if (score <= 0.0) return "-"
    return if (score % 1.0 == 0.0) {
        score.toInt().toString()
    } else {
        score.toString()
    }
}

internal fun buildSeriesWebUrl(id: Long, slug: String?): String {
    val cleanSlug = slug?.trim().orEmpty()
    return if (cleanSlug.isNotEmpty()) {
        "${PornhwaDbApi.WEB_BASE_URL}/pornhwa/$id/$cleanSlug"
    } else {
        "${PornhwaDbApi.WEB_BASE_URL}/pornhwa/$id"
    }
}

internal fun hashApiKey(apiKey: String): String {
    if (apiKey.isEmpty()) return ""
    val digest = MessageDigest.getInstance("SHA-256").digest(apiKey.toByteArray(Charsets.UTF_8))
    return digest.joinToString(separator = "") { "%02x".format(it) }.take(16)
}

/**
 * Matches a Kahon chapter number against PornhwaDB scene records.
 *
 * Unrecognized chapter numbers (< 0) never match. Fractional numbers (e.g. 12.5)
 * map to floor(chapterNumber) (12). Overlapping scene ranges are all returned.
 */
fun matchScenesForChapter(
    chapterNumber: Double,
    scenes: List<PornhwaDbChapterScene>,
): List<PornhwaDbChapterScene> {
    if (!chapterNumber.isFinite() || chapterNumber < 0.0 || scenes.isEmpty()) return emptyList()
    val num = floor(chapterNumber).toInt()
    return scenes
        .filter { scene ->
            val end = scene.chapterEnd ?: scene.chapterStart
            num in scene.chapterStart..end
        }
        .sortedWith(compareBy<PornhwaDbChapterScene> { it.chapterStart }.thenBy { it.id })
}

fun uniqueCharactersInScenes(scenes: List<PornhwaDbChapterScene>): List<PornhwaDbCharacter> {
    return scenes
        .asSequence()
        .flatMap { it.characters.asSequence() }
        .distinctBy { it.id }
        .toList()
}

internal fun buildSceneIndexByChapter(
    chapterNumbers: Collection<Double>,
    scenes: List<PornhwaDbChapterScene>,
): Map<Double, List<PornhwaDbChapterScene>> {
    if (scenes.isEmpty() || chapterNumbers.isEmpty()) return emptyMap()
    return buildMap {
        for (number in chapterNumbers) {
            if (!number.isFinite() || number < 0.0) continue
            val matched = matchScenesForChapter(number, scenes)
            if (matched.isNotEmpty()) {
                put(number, matched)
            }
        }
    }
}

internal fun parseRetryAfterSeconds(headerValue: String?, bodyRetryAfter: Int?): Long? {
    val fromHeader = headerValue?.trim()?.toLongOrNull()
    if (fromHeader != null && fromHeader >= 0L) return fromHeader
    if (bodyRetryAfter != null && bodyRetryAfter >= 0) return bodyRetryAfter.toLong()
    return null
}

internal fun formatChapterRange(scene: PornhwaDbChapterScene): String {
    val end = scene.chapterEnd
    return if (end == null || end == scene.chapterStart) {
        "Ch. ${scene.chapterStart}"
    } else {
        "Ch. ${scene.chapterStart}–$end"
    }
}

data class CharacterFilterOption(
    val character: PornhwaDbCharacter,
    val chapterCount: Int,
)

data class TagFilterOption(
    val tag: String,
    val normalized: String,
    val chapterCount: Int,
)

private fun characterRoleRank(role: String?): Int = when {
    role.equals("Main", ignoreCase = true) -> 0
    role.equals("Supporting", ignoreCase = true) -> 1
    else -> 2
}

/**
 * Computes filterable character options with the number of distinct manga chapters
 * they appear in. Characters with zero matching chapters are omitted from the strip.
 */
fun buildCharacterFilterOptions(
    sceneIndex: Map<Double, List<PornhwaDbChapterScene>>,
    allCharacters: List<PornhwaDbCharacter>,
): List<CharacterFilterOption> {
    if (sceneIndex.isEmpty()) return emptyList()

    val counts = mutableMapOf<Long, Int>()
    val byId = LinkedHashMap<Long, PornhwaDbCharacter>()
    allCharacters.forEach { byId[it.id] = it }

    for (chapterScenes in sceneIndex.values) {
        val seenInChapter = HashSet<Long>()
        for (scene in chapterScenes) {
            for (character in scene.characters) {
                byId.putIfAbsent(character.id, character)
                if (seenInChapter.add(character.id)) {
                    counts[character.id] = (counts[character.id] ?: 0) + 1
                }
            }
        }
    }

    return counts.entries
        .mapNotNull { (id, count) ->
            val character = byId[id] ?: return@mapNotNull null
            CharacterFilterOption(character = character, chapterCount = count)
        }
        .sortedWith(
            compareBy<CharacterFilterOption> { characterRoleRank(it.character.role) }
                .thenByDescending { it.chapterCount }
                .thenBy { it.character.name.lowercase() },
        )
}

/**
 * Computes scene tag filter options deduplicated case-insensitively while preserving
 * first-seen display casing, sorted by matching chapter count descending.
 */
fun buildTagFilterOptions(
    sceneIndex: Map<Double, List<PornhwaDbChapterScene>>,
): List<TagFilterOption> {
    if (sceneIndex.isEmpty()) return emptyList()

    val counts = mutableMapOf<String, Int>()
    val displayNames = mutableMapOf<String, String>()

    for (chapterScenes in sceneIndex.values) {
        val seenInChapter = HashSet<String>()
        for (scene in chapterScenes) {
            for (rawTag in scene.tags) {
                val trimmed = rawTag.trim()
                if (trimmed.isEmpty()) continue
                val key = trimmed.lowercase()
                displayNames.putIfAbsent(key, trimmed)
                if (seenInChapter.add(key)) {
                    counts[key] = (counts[key] ?: 0) + 1
                }
            }
        }
    }

    return counts.entries
        .map { (normalized, count) ->
            TagFilterOption(
                tag = displayNames.getValue(normalized),
                normalized = normalized,
                chapterCount = count,
            )
        }
        .sortedWith(
            compareByDescending<TagFilterOption> { it.chapterCount }
                .thenBy { it.normalized },
        )
}

/**
 * Returns true if a chapter's scenes satisfy all active character and tag filters (AND logic).
 */
fun chapterMatchesPornhwaDbFilters(
    scenes: List<PornhwaDbChapterScene>,
    selectedCharacterIds: Set<Long>,
    selectedTagsNormalized: Set<String>,
): Boolean {
    if (selectedCharacterIds.isEmpty() && selectedTagsNormalized.isEmpty()) return true
    if (scenes.isEmpty()) return false

    if (selectedCharacterIds.isNotEmpty()) {
        val presentCharacterIds = HashSet<Long>()
        for (scene in scenes) {
            for (character in scene.characters) {
                presentCharacterIds.add(character.id)
            }
        }
        if (!selectedCharacterIds.all { it in presentCharacterIds }) return false
    }

    if (selectedTagsNormalized.isNotEmpty()) {
        val presentTags = HashSet<String>()
        for (scene in scenes) {
            for (tag in scene.tags) {
                val trimmed = tag.trim()
                if (trimmed.isNotEmpty()) presentTags.add(trimmed.lowercase())
            }
        }
        if (!selectedTagsNormalized.all { it in presentTags }) return false
    }

    return true
}

/**
 * Joins trimmed, non-empty, case-insensitively deduplicated values with commas while
 * never exceeding [maxLength] and never slicing an item mid-word.
 */
fun joinCsvWithinLimit(items: Collection<String>, maxLength: Int): String {
    if (maxLength <= 0 || items.isEmpty()) return ""
    val seen = HashSet<String>()
    val result = StringBuilder()
    for (raw in items) {
        val clean = raw.trim()
        if (clean.isEmpty() || !seen.add(clean.lowercase())) continue
        val extra = if (result.isEmpty()) clean.length else clean.length + 1
        if (result.length + extra > maxLength) break
        if (result.isNotEmpty()) result.append(',')
        result.append(clean)
    }
    return result.toString()
}

fun Set<String>.containsIgnoreCase(tag: String): Boolean {
    val target = tag.trim()
    if (target.isEmpty()) return false
    return any { it.equals(target, ignoreCase = true) }
}

fun Set<String>.removeIgnoreCase(tag: String): Set<String> {
    val target = tag.trim()
    return filterNot { it.equals(target, ignoreCase = true) }.toSet()
}

fun Set<String>.toggleIgnoreCase(tag: String): Set<String> {
    val target = tag.trim()
    if (target.isEmpty()) return this
    return if (containsIgnoreCase(target)) {
        removeIgnoreCase(target)
    } else {
        this + target
    }
}
