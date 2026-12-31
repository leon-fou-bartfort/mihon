package eu.kanade.tachiyomi.ui.browse.pornhwadb

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactory
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactoryKey
import eu.kanade.domain.track.service.TrackPreferences
import eu.kanade.tachiyomi.data.track.pornhwadb.CharacterFilterOption
import eu.kanade.tachiyomi.data.track.pornhwadb.PornhwaDb
import eu.kanade.tachiyomi.data.track.pornhwadb.TagFilterOption
import eu.kanade.tachiyomi.data.track.pornhwadb.buildCharacterFilterOptions
import eu.kanade.tachiyomi.data.track.pornhwadb.buildTagFilterOptions
import eu.kanade.tachiyomi.data.track.pornhwadb.chapterMatchesPornhwaDbFilters
import eu.kanade.tachiyomi.data.track.pornhwadb.dto.PornhwaDbChapterScene
import eu.kanade.tachiyomi.data.track.pornhwadb.dto.PornhwaDbCharacter
import eu.kanade.tachiyomi.data.track.pornhwadb.dto.PornhwaDbSeries
import eu.kanade.tachiyomi.data.track.pornhwadb.uniqueCharactersInScenes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat

@AssistedInject
class PornhwaDbSeriesViewModel(
    @Assisted private val remoteId: Long,
    @Assisted initialTitle: String,
    @Assisted initialSlug: String,
    private val pornhwaDb: PornhwaDb,
    private val trackPreferences: TrackPreferences,
) : ViewModel() {

    @AssistedFactory
    @ManualViewModelAssistedFactoryKey
    @ContributesIntoMap(AppScope::class)
    interface Factory : ManualViewModelAssistedFactory {
        fun create(
            remoteId: Long,
            initialTitle: String,
            initialSlug: String,
        ): PornhwaDbSeriesViewModel
    }

    private val _state = MutableStateFlow(
        State(
            remoteId = remoteId,
            fallbackTitle = initialTitle,
            fallbackSlug = initialSlug,
            showCharacterImages = trackPreferences.pornhwaDbShowCharacterImages.get(),
            blurUnreadScenes = trackPreferences.pornhwaDbBlurUnreadScenes.get(),
        ),
    )
    val state: StateFlow<State> = _state.asStateFlow()

    init {
        load(forceRefresh = false)
    }

    fun refresh() {
        load(forceRefresh = true)
    }

    fun toggleCover() {
        _state.update { it.copy(showCover = !it.showCover) }
    }

    fun toggleAvatars() {
        val next = !_state.value.showCharacterImages
        trackPreferences.pornhwaDbShowCharacterImages.set(next)
        _state.update { it.copy(showCharacterImages = next) }
    }

    fun toggleCharacterFilter(characterId: Long) {
        _state.update { current ->
            val updated = if (characterId in current.selectedCharacterIds) {
                current.selectedCharacterIds - characterId
            } else {
                current.selectedCharacterIds + characterId
            }
            current.copy(selectedCharacterIds = updated).recomputeFiltered()
        }
    }

    fun selectCharacterFromCastSheet(characterId: Long) {
        _state.update { current ->
            val updated = if (characterId in current.selectedCharacterIds) {
                current.selectedCharacterIds - characterId
            } else {
                current.selectedCharacterIds + characterId
            }
            current.copy(selectedCharacterIds = updated, showCastSheet = false).recomputeFiltered()
        }
    }

    fun toggleTagFilter(normalizedTag: String) {
        _state.update { current ->
            val updated = if (normalizedTag in current.selectedTagsNormalized) {
                current.selectedTagsNormalized - normalizedTag
            } else {
                current.selectedTagsNormalized + normalizedTag
            }
            current.copy(selectedTagsNormalized = updated).recomputeFiltered()
        }
    }

    fun clearFilters() {
        _state.update {
            it.copy(
                selectedCharacterIds = emptySet(),
                selectedTagsNormalized = emptySet(),
            ).recomputeFiltered()
        }
    }

    fun toggleExpandAll() {
        _state.update { current ->
            val next = !current.expandAll
            current.copy(expandAll = next, expandedRowIds = emptySet())
        }
    }

    fun toggleRowExpanded(rowId: Long) {
        _state.update { current ->
            val updated = if (rowId in current.expandedRowIds) {
                current.expandedRowIds - rowId
            } else {
                current.expandedRowIds + rowId
            }
            current.copy(expandedRowIds = updated)
        }
    }

    fun setShowCastSheet(show: Boolean) {
        _state.update { it.copy(showCastSheet = show) }
    }

    private fun load(forceRefresh: Boolean) {
        viewModelScope.launch {
            _state.update {
                it.copy(
                    isLoadingSeries = it.series == null || forceRefresh,
                    isLoadingMetadata = true,
                    errorMessage = null,
                )
            }

            supervisorScope {
                val seriesDeferred = async {
                    if (_state.value.series == null || forceRefresh) {
                        pornhwaDb.api.getSeriesDetails(remoteId)
                    } else {
                        _state.value.series
                    }
                }
                val metadataDeferred = async {
                    pornhwaDb.fetchMetadata(remoteId, forceRefresh = forceRefresh)
                }
                val similarDeferred = async {
                    if (_state.value.similarSeries.isEmpty() || forceRefresh) {
                        pornhwaDb.api.getSimilarSeries(remoteId, limit = 12)
                    } else {
                        _state.value.similarSeries
                    }
                }

                val series = runCatching { seriesDeferred.await() }
                    .onFailure { e ->
                        if (e is CancellationException) throw e
                        logcat(LogPriority.WARN) { "getSeriesDetails failed: ${e::class.simpleName}" }
                    }
                    .getOrNull()
                val similar = runCatching { similarDeferred.await() }
                    .onFailure { e ->
                        if (e is CancellationException) throw e
                        logcat(LogPriority.WARN) { "getSimilarSeries failed: ${e::class.simpleName}" }
                    }
                    .getOrDefault(_state.value.similarSeries)

                val metadataOutcome = runCatching { metadataDeferred.await() }
                val metadataFailure = metadataOutcome.exceptionOrNull()
                if (metadataFailure is CancellationException) throw metadataFailure
                if (metadataFailure != null) {
                    logcat(LogPriority.WARN) { "fetchMetadata failed: ${metadataFailure::class.simpleName}" }
                }
                val metadata = metadataOutcome.getOrNull()

                val allScenes = metadata?.scenes ?: _state.value.allRows.flatMap { it.scenes }
                val allCharacters = metadata?.characters ?: _state.value.allCharacters
                val rows = buildChapterRows(allScenes)
                val sceneIndex = rows.associate { it.chapterStart.toDouble() to it.scenes }

                _state.update { current ->
                    current.copy(
                        series = series ?: current.series,
                        similarSeries = similar,
                        allCharacters = allCharacters,
                        allRows = rows,
                        characterFilters = buildCharacterFilterOptions(sceneIndex, allCharacters),
                        tagFilters = buildTagFilterOptions(sceneIndex),
                        isReaderOnly = metadata?.readerOnly ?: current.isReaderOnly,
                        isLoadingSeries = false,
                        isLoadingMetadata = false,
                        errorMessage = metadataFailure?.let { it.message ?: "Failed to load series metadata" },
                    ).recomputeFiltered()
                }
            }
        }
    }

    private fun buildChapterRows(scenes: List<PornhwaDbChapterScene>): List<ChapterSceneRow> {
        if (scenes.isEmpty()) return emptyList()
        return scenes
            .groupBy { it.chapterStart }
            .entries
            .sortedBy { it.key }
            .map { (chapterStart, chapterScenes) ->
                val sortedScenes = chapterScenes.sortedBy { it.id }
                val maxEnd = sortedScenes.mapNotNull { it.chapterEnd }.maxOrNull()
                val label = if (maxEnd == null || maxEnd <= chapterStart) {
                    "Ch. $chapterStart"
                } else {
                    "Ch. $chapterStart–$maxEnd"
                }
                ChapterSceneRow(
                    chapterStart = chapterStart,
                    label = label,
                    scenes = sortedScenes,
                    characters = uniqueCharactersInScenes(sortedScenes),
                )
            }
    }

    private fun State.recomputeFiltered(): State {
        val filtered = allRows.filter { row ->
            chapterMatchesPornhwaDbFilters(
                scenes = row.scenes,
                selectedCharacterIds = selectedCharacterIds,
                selectedTagsNormalized = selectedTagsNormalized,
            )
        }
        return copy(filteredRows = filtered)
    }

    @Immutable
    data class ChapterSceneRow(
        val chapterStart: Int,
        val label: String,
        val scenes: List<PornhwaDbChapterScene>,
        val characters: List<PornhwaDbCharacter>,
    )

    @Immutable
    data class State(
        val remoteId: Long,
        val fallbackTitle: String,
        val fallbackSlug: String,
        val series: PornhwaDbSeries? = null,
        val similarSeries: List<PornhwaDbSeries> = emptyList(),
        val allCharacters: List<PornhwaDbCharacter> = emptyList(),
        val allRows: List<ChapterSceneRow> = emptyList(),
        val filteredRows: List<ChapterSceneRow> = emptyList(),
        val characterFilters: List<CharacterFilterOption> = emptyList(),
        val tagFilters: List<TagFilterOption> = emptyList(),
        val selectedCharacterIds: Set<Long> = emptySet(),
        val selectedTagsNormalized: Set<String> = emptySet(),
        val expandAll: Boolean = false,
        val expandedRowIds: Set<Long> = emptySet(),
        val showCover: Boolean = false,
        val showCharacterImages: Boolean = false,
        val blurUnreadScenes: Boolean = true,
        val showCastSheet: Boolean = false,
        val isReaderOnly: Boolean = false,
        val isLoadingSeries: Boolean = true,
        val isLoadingMetadata: Boolean = true,
        val errorMessage: String? = null,
    ) {
        val displayTitle: String
            get() = series?.title?.takeIf { it.isNotBlank() } ?: fallbackTitle.ifBlank { "PornhwaDB #$remoteId" }

        val displaySlug: String
            get() = series?.slug?.takeIf { it.isNotBlank() } ?: fallbackSlug
    }
}
