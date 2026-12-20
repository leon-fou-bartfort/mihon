package eu.kanade.tachiyomi.data.track.pornhwadb

import android.content.Context
import eu.kanade.tachiyomi.data.track.pornhwadb.dto.PornhwaDbCachedSeriesMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * Private, non-backed-up disk cache for PornhwaDB scenes and characters.
 *
 * Stored under [Context.getNoBackupFilesDir] to avoid SQLDelight migration conflicts
 * with upstream Kahon and keep NSFW metadata out of backups. Every cache entry is bound
 * to a SHA-256 hash prefix of the active API key and wiped on logout or key change.
 */
class PornhwaDbMetadataCache(
    private val cacheDir: File,
    private val json: Json,
    private val activeApiKeyProvider: () -> String,
) {

    constructor(
        context: Context,
        json: Json,
        activeApiKeyProvider: () -> String,
    ) : this(File(context.noBackupFilesDir, CACHE_DIR_NAME), json, activeApiKeyProvider)

    private val inMemory = ConcurrentHashMap<Long, MutableStateFlow<PornhwaDbCachedSeriesMetadata?>>()
    private val fetchMutexes = ConcurrentHashMap<Long, Mutex>()
    private val clearGeneration = AtomicLong(0L)

    fun observe(remoteId: Long): StateFlow<PornhwaDbCachedSeriesMetadata?> {
        val activeHash = hashApiKey(activeApiKeyProvider().trim())
        return inMemory.getOrPut(remoteId) {
            MutableStateFlow(readValidFromDisk(remoteId, activeHash))
        }.asStateFlow()
    }

    suspend fun getOrFetch(
        remoteId: Long,
        apiKey: String,
        api: PornhwaDbApi,
        forceRefresh: Boolean = false,
    ): PornhwaDbCachedSeriesMetadata? = withContext(Dispatchers.IO) {
        val keyHash = hashApiKey(apiKey.trim())
        if (keyHash.isEmpty()) return@withContext null

        val generationAtStart = clearGeneration.get()
        val mutex = fetchMutexes.getOrPut(remoteId) { Mutex() }
        mutex.withLock {
            if (clearGeneration.get() != generationAtStart) return@withContext null

            val existing = readValidFromDisk(remoteId, keyHash)
            val now = System.currentTimeMillis()
            val isFresh = existing != null &&
                (now - existing.chaptersFetchedAt) < SOFT_TTL_MILLIS &&
                (now - existing.charactersFetchedAt) < SOFT_TTL_MILLIS

            if (!forceRefresh && isFresh) {
                updateFlowIfCurrent(remoteId, existing, generationAtStart)
                return@withLock existing
            }

            // Don't repeatedly hit 404 for reader_only series unless explicitly refreshed
            if (!forceRefresh && existing?.readerOnly == true &&
                (now - existing.chaptersFetchedAt) < READER_ONLY_TTL_MILLIS
            ) {
                updateFlowIfCurrent(remoteId, existing, generationAtStart)
                return@withLock existing
            }

            val chaptersResult = try {
                api.fetchChaptersConditional(
                    remoteId = remoteId,
                    ifNoneMatch = existing?.chaptersEtag,
                )
            } catch (e: PornhwaDbApiException) {
                if (e.isNotFound) {
                    val marker = PornhwaDbCachedSeriesMetadata(
                        remoteId = remoteId,
                        apiKeyHash = keyHash,
                        chaptersFetchedAt = now,
                        charactersFetchedAt = now,
                        readerOnly = true,
                    )
                    persistIfCurrent(remoteId, marker, generationAtStart)
                    return@withLock marker
                }
                if (existing != null) {
                    updateFlowIfCurrent(remoteId, existing, generationAtStart)
                    return@withLock existing
                }
                throw e
            }

            // Fetch characters independently so a transient failure or 404 here never wipes valid scenes
            var charactersNotFound = false
            val charactersResult = try {
                api.fetchCharactersConditional(
                    remoteId = remoteId,
                    ifNoneMatch = existing?.charactersEtag,
                )
            } catch (e: PornhwaDbApiException) {
                charactersNotFound = e.isNotFound
                null
            }

            val updated = PornhwaDbCachedSeriesMetadata(
                remoteId = remoteId,
                apiKeyHash = keyHash,
                chaptersEtag = if (chaptersResult.notModified) {
                    chaptersResult.etag ?: existing?.chaptersEtag
                } else {
                    chaptersResult.etag
                },
                charactersEtag = when {
                    charactersResult == null -> existing?.charactersEtag
                    charactersResult.notModified -> charactersResult.etag ?: existing?.charactersEtag
                    else -> charactersResult.etag
                },
                chaptersFetchedAt = now,
                charactersFetchedAt = when {
                    charactersResult != null || charactersNotFound -> now
                    else -> existing?.charactersFetchedAt ?: 0L
                },
                readerOnly = false,
                scenes = if (chaptersResult.notModified) {
                    existing?.scenes.orEmpty()
                } else {
                    chaptersResult.data.orEmpty()
                },
                characters = when {
                    charactersResult == null || charactersResult.notModified -> existing?.characters.orEmpty()
                    else -> charactersResult.data.orEmpty()
                },
            )
            persistIfCurrent(remoteId, updated, generationAtStart)
            updated
        }
    }

    fun clear() {
        clearGeneration.incrementAndGet()
        inMemory.values.forEach { it.value = null }
        inMemory.clear()
        fetchMutexes.clear()
        if (cacheDir.exists()) {
            cacheDir.deleteRecursively()
        }
    }

    private fun persistIfCurrent(
        remoteId: Long,
        data: PornhwaDbCachedSeriesMetadata,
        generationAtStart: Long,
    ) {
        if (clearGeneration.get() != generationAtStart) return
        writeToDisk(remoteId, data)
        if (clearGeneration.get() == generationAtStart) {
            inMemory.getOrPut(remoteId) { MutableStateFlow(data) }.value = data
        }
    }

    private fun updateFlowIfCurrent(
        remoteId: Long,
        value: PornhwaDbCachedSeriesMetadata?,
        generationAtStart: Long,
    ) {
        if (clearGeneration.get() != generationAtStart) return
        inMemory.getOrPut(remoteId) { MutableStateFlow(value) }.value = value
    }

    private fun fileFor(remoteId: Long): File = File(cacheDir, "$remoteId.json")

    private fun readValidFromDisk(remoteId: Long, keyHash: String): PornhwaDbCachedSeriesMetadata? {
        if (keyHash.isEmpty()) return null
        val file = fileFor(remoteId)
        if (!file.exists()) return null
        return runCatching {
            json.decodeFromString<PornhwaDbCachedSeriesMetadata>(file.readText())
        }.getOrNull()?.takeIf {
            it.apiKeyHash == keyHash && it.schemaVersion == PornhwaDbCachedSeriesMetadata.CURRENT_SCHEMA_VERSION
        }
    }

    private fun writeToDisk(remoteId: Long, data: PornhwaDbCachedSeriesMetadata) {
        if (!cacheDir.exists()) {
            cacheDir.mkdirs()
        }
        val target = fileFor(remoteId)
        val tmp = File(cacheDir, "$remoteId.json.tmp")
        tmp.writeText(json.encodeToString(data))
        if (!tmp.renameTo(target)) {
            target.writeText(tmp.readText())
            tmp.delete()
        }
    }

    companion object {
        private const val CACHE_DIR_NAME = "pornhwadb_cache"
        private const val SOFT_TTL_MILLIS = 24L * 60L * 60L * 1000L // 24 hours
        private const val READER_ONLY_TTL_MILLIS = 7L * 24L * 60L * 60L * 1000L // 7 days
    }
}
