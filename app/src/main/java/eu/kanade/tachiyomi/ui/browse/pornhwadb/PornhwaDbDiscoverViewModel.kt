package eu.kanade.tachiyomi.ui.browse.pornhwadb

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import eu.kanade.domain.track.service.TrackPreferences
import eu.kanade.tachiyomi.data.track.pornhwadb.PornhwaDb
import eu.kanade.tachiyomi.data.track.pornhwadb.containsIgnoreCase
import eu.kanade.tachiyomi.data.track.pornhwadb.dto.PornhwaDbCharacterSearchItem
import eu.kanade.tachiyomi.data.track.pornhwadb.dto.PornhwaDbDiscoverFeed
import eu.kanade.tachiyomi.data.track.pornhwadb.dto.PornhwaDbSceneFilter
import eu.kanade.tachiyomi.data.track.pornhwadb.dto.PornhwaDbSceneSearchItem
import eu.kanade.tachiyomi.data.track.pornhwadb.dto.PornhwaDbSeries
import eu.kanade.tachiyomi.data.track.pornhwadb.dto.PornhwaDbSeriesFilter
import eu.kanade.tachiyomi.data.track.pornhwadb.dto.PornhwaDbTagOption
import eu.kanade.tachiyomi.data.track.pornhwadb.removeIgnoreCase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class PornhwaDbDiscoverViewModel(
    private val pornhwaDb: PornhwaDb,
    private val trackPreferences: TrackPreferences,
) : ViewModel() {

    private val _state = MutableStateFlow(
        State(
            isLoggedIn = pornhwaDb.isLoggedIn,
            showCharacterImages = trackPreferences.pornhwaDbShowCharacterImages.get(),
            blurScenes = false,
        ),
    )
    val state: StateFlow<State> = _state.asStateFlow()

    private var fetchJob: Job? = null
    private var tagGroupsLoaded = false
    private var chapterTagsLoaded = false

    init {
        if (pornhwaDb.isLoggedIn) {
            loadSeries(page = 1, append = false)
        }
    }

    fun refreshLoginState() {
        val loggedIn = pornhwaDb.isLoggedIn
        val wasLoggedIn = _state.value.isLoggedIn
        _state.update {
            it.copy(
                isLoggedIn = loggedIn,
                showCharacterImages = trackPreferences.pornhwaDbShowCharacterImages.get(),
            )
        }
        if (loggedIn && !wasLoggedIn) {
            refresh()
        } else if (!loggedIn) {
            fetchJob?.cancel()
            tagGroupsLoaded = false
            chapterTagsLoaded = false
            _state.update {
                it.copy(
                    selectedFeed = PornhwaDbDiscoverFeed.ALL,
                    seriesFilter = PornhwaDbSeriesFilter(),
                    sceneFilter = PornhwaDbSceneFilter(),
                    quickSceneTags = emptySet(),
                    characterTags = emptySet(),
                    seriesSearchQuery = null,
                    sceneSearchQuery = null,
                    characterSearchQuery = null,
                    submittedQuery = "",
                    characterQuery = "",
                    seriesItems = emptyList(),
                    sceneItems = emptyList(),
                    characterItems = emptyList(),
                    availableSeriesTags = emptyList(),
                    availableCharacterTags = emptyList(),
                    availableSceneTags = emptyList(),
                    isLoadingSeriesTags = false,
                    isLoadingSceneTags = false,
                    seriesHasMore = false,
                    sceneHasMore = false,
                    characterHasMore = false,
                    isLoading = false,
                    isLoadingMore = false,
                    errorMessage = null,
                    loadMoreError = null,
                )
            }
        }
    }

    fun selectTab(tab: DiscoverTab) {
        if (_state.value.selectedTab == tab) return
        _state.update { it.copy(selectedTab = tab, errorMessage = null, loadMoreError = null) }
        if (!pornhwaDb.isLoggedIn) return
        when (tab) {
            DiscoverTab.SERIES -> if (_state.value.seriesItems.isEmpty()) loadSeries(page = 1, append = false)
            DiscoverTab.SCENES -> {
                ensureSceneTagsLoaded()
                if (_state.value.sceneItems.isEmpty()) loadScenes(page = 1, append = false)
            }
            DiscoverTab.CHARACTERS -> {
                ensureTagGroupsLoaded()
                if (_state.value.characterItems.isEmpty()) loadCharacters(page = 1, append = false)
            }
        }
    }

    fun selectFeed(feed: PornhwaDbDiscoverFeed) {
        _state.update {
            it.copy(
                selectedFeed = feed,
                seriesSearchQuery = null,
                submittedQuery = "",
                loadMoreError = null,
            )
        }
        if (!pornhwaDb.isLoggedIn) return
        loadSeries(page = 1, append = false)
    }

    fun updateSearchQuery(query: String?) {
        when (_state.value.selectedTab) {
            DiscoverTab.SERIES -> {
                _state.update { it.copy(seriesSearchQuery = query) }
                if (query == null && _state.value.submittedQuery.isNotEmpty()) {
                    _state.update { it.copy(submittedQuery = "") }
                    loadSeries(page = 1, append = false)
                }
            }
            DiscoverTab.SCENES -> {
                _state.update { it.copy(sceneSearchQuery = query) }
                if (query == null && _state.value.quickSceneTags.isNotEmpty()) {
                    _state.update { it.copy(quickSceneTags = emptySet()) }
                    loadScenes(page = 1, append = false)
                }
            }
            DiscoverTab.CHARACTERS -> {
                _state.update { it.copy(characterSearchQuery = query) }
                if (query == null && _state.value.characterQuery.isNotEmpty()) {
                    _state.update { it.copy(characterQuery = "") }
                    loadCharacters(page = 1, append = false)
                }
            }
        }
    }

    fun submitSearch(rawQuery: String) {
        val trimmed = rawQuery.trim()
        if (!pornhwaDb.isLoggedIn) return
        when (_state.value.selectedTab) {
            DiscoverTab.SERIES -> {
                _state.update {
                    it.copy(
                        seriesSearchQuery = rawQuery,
                        submittedQuery = trimmed,
                        selectedFeed = PornhwaDbDiscoverFeed.ALL,
                    )
                }
                loadSeries(page = 1, append = false)
            }
            DiscoverTab.CHARACTERS -> {
                _state.update { it.copy(characterSearchQuery = rawQuery, characterQuery = trimmed) }
                loadCharacters(page = 1, append = false)
            }
            DiscoverTab.SCENES -> {
                val quickTags = trimmed.split(",")
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .toSet()
                _state.update { it.copy(sceneSearchQuery = rawQuery, quickSceneTags = quickTags) }
                loadScenes(page = 1, append = false)
            }
        }
    }

    fun toggleCovers() {
        _state.update { it.copy(showCovers = !it.showCovers) }
    }

    fun toggleBlurScenes() {
        _state.update { it.copy(blurScenes = !it.blurScenes) }
    }

    fun toggleSceneTagQuick(tag: String) {
        val clean = tag.trim()
        if (clean.isEmpty()) return
        _state.update { current ->
            val inQuick = current.quickSceneTags.containsIgnoreCase(clean)
            val inFilter = current.sceneFilter.tags.containsIgnoreCase(clean)
            if (inQuick || inFilter) {
                val updatedQuick = current.quickSceneTags.removeIgnoreCase(clean)
                val updatedFilter = current.sceneFilter.tags.removeIgnoreCase(clean)
                val nextSearchQuery = if (inQuick && current.sceneSearchQuery != null) {
                    updatedQuick.joinToString(", ").ifEmpty { null }
                } else {
                    current.sceneSearchQuery
                }
                current.copy(
                    quickSceneTags = updatedQuick,
                    sceneSearchQuery = nextSearchQuery,
                    sceneFilter = current.sceneFilter.copy(tags = updatedFilter),
                )
            } else {
                current.copy(
                    sceneFilter = current.sceneFilter.copy(
                        tags = current.sceneFilter.tags + clean,
                    ),
                )
            }
        }
        loadScenes(page = 1, append = false)
    }

    fun clearActiveFilters() {
        when (_state.value.selectedTab) {
            DiscoverTab.SERIES -> {
                _state.update {
                    it.copy(
                        seriesFilter = PornhwaDbSeriesFilter(),
                        seriesSearchQuery = null,
                        submittedQuery = "",
                        selectedFeed = PornhwaDbDiscoverFeed.ALL,
                    )
                }
                loadSeries(page = 1, append = false)
            }
            DiscoverTab.SCENES -> {
                _state.update {
                    it.copy(
                        sceneFilter = PornhwaDbSceneFilter(),
                        sceneSearchQuery = null,
                        quickSceneTags = emptySet(),
                    )
                }
                loadScenes(page = 1, append = false)
            }
            DiscoverTab.CHARACTERS -> {
                _state.update {
                    it.copy(
                        characterTags = emptySet(),
                        characterSearchQuery = null,
                        characterQuery = "",
                    )
                }
                loadCharacters(page = 1, append = false)
            }
        }
    }

    fun openFilterSheet() {
        _state.update { it.copy(showFilterSheet = true) }
        when (_state.value.selectedTab) {
            DiscoverTab.SERIES -> ensureTagGroupsLoaded()
            DiscoverTab.SCENES -> {
                ensureTagGroupsLoaded()
                ensureSceneTagsLoaded()
            }
            DiscoverTab.CHARACTERS -> ensureTagGroupsLoaded()
        }
    }

    fun closeFilterSheet() {
        _state.update { it.copy(showFilterSheet = false) }
    }

    fun applySeriesFilter(filter: PornhwaDbSeriesFilter) {
        _state.update {
            it.copy(
                seriesFilter = filter,
                selectedFeed = PornhwaDbDiscoverFeed.ALL,
                showFilterSheet = false,
            )
        }
        loadSeries(page = 1, append = false)
    }

    fun applySceneFilter(filter: PornhwaDbSceneFilter) {
        _state.update {
            it.copy(
                sceneFilter = filter,
                quickSceneTags = emptySet(),
                sceneSearchQuery = null,
                showFilterSheet = false,
            )
        }
        loadScenes(page = 1, append = false)
    }

    fun applyCharacterTags(tags: Set<String>) {
        _state.update { it.copy(characterTags = tags, showFilterSheet = false) }
        loadCharacters(page = 1, append = false)
    }

    fun refresh() {
        if (!pornhwaDb.isLoggedIn) return
        when (_state.value.selectedTab) {
            DiscoverTab.SERIES -> loadSeries(page = 1, append = false)
            DiscoverTab.SCENES -> loadScenes(page = 1, append = false)
            DiscoverTab.CHARACTERS -> loadCharacters(page = 1, append = false)
        }
    }

    fun loadMore() {
        val current = _state.value
        if (!pornhwaDb.isLoggedIn || current.isLoading || current.isLoadingMore) return
        when (current.selectedTab) {
            DiscoverTab.SERIES -> {
                if (!current.seriesHasMore || current.selectedFeed == PornhwaDbDiscoverFeed.RANDOM) return
                if (current.selectedFeed == PornhwaDbDiscoverFeed.ALL &&
                    parseIdPrefix(current.submittedQuery) != null
                ) {
                    return
                }
                loadSeries(page = current.seriesPage + 1, append = true)
            }
            DiscoverTab.SCENES -> {
                if (!current.sceneHasMore) return
                loadScenes(page = current.scenePage + 1, append = true)
            }
            DiscoverTab.CHARACTERS -> {
                if (!current.characterHasMore) return
                loadCharacters(page = current.characterPage + 1, append = true)
            }
        }
    }

    private fun ensureTagGroupsLoaded() {
        val current = _state.value
        if (tagGroupsLoaded || current.isLoadingSeriesTags || !pornhwaDb.isLoggedIn) return
        viewModelScope.launch {
            _state.update { it.copy(isLoadingSeriesTags = true) }
            val groups = runCatching { pornhwaDb.getTagGroups() }
                .onFailure { e ->
                    logcat(LogPriority.WARN) { "getTagGroups failed: ${e::class.simpleName}" }
                }
                .getOrNull()
            if (groups != null) tagGroupsLoaded = true
            _state.update {
                it.copy(
                    availableSeriesTags = normalizeTagOptions(groups?.genre.orEmpty()),
                    availableCharacterTags = normalizeTagOptions(groups?.character.orEmpty()),
                    isLoadingSeriesTags = false,
                )
            }
        }
    }

    private fun ensureSceneTagsLoaded() {
        val current = _state.value
        if (chapterTagsLoaded || current.isLoadingSceneTags || !pornhwaDb.isLoggedIn) return
        viewModelScope.launch {
            _state.update { it.copy(isLoadingSceneTags = true) }
            val outcome = runCatching { pornhwaDb.getChapterTags() }
                .onFailure { e ->
                    logcat(LogPriority.WARN) { "getChapterTags failed: ${e::class.simpleName}" }
                }
            if (outcome.isSuccess) chapterTagsLoaded = true
            _state.update {
                it.copy(
                    availableSceneTags = outcome.getOrDefault(emptyList()),
                    isLoadingSceneTags = false,
                )
            }
        }
    }

    private fun normalizeTagOptions(raw: List<String>): List<PornhwaDbTagOption> {
        return raw
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
            .sortedBy { it.lowercase() }
            .map { PornhwaDbTagOption(name = it) }
    }

    private fun loadSeries(page: Int, append: Boolean) {
        fetchJob?.cancel()
        fetchJob = viewModelScope.launch {
            val current = _state.value
            val query = current.submittedQuery
            val feed = current.selectedFeed
            val filter = current.seriesFilter

            _state.update {
                if (append) {
                    it.copy(isLoadingMore = true, loadMoreError = null)
                } else {
                    it.copy(isLoading = true, isLoadingMore = false, errorMessage = null, loadMoreError = null)
                }
            }

            try {
                if (feed != PornhwaDbDiscoverFeed.ALL) {
                    val response = pornhwaDb.api.fetchDiscoverFeed(
                        feed = feed,
                        page = page,
                        limit = PAGE_SIZE,
                    )
                    val isRandom = feed == PornhwaDbDiscoverFeed.RANDOM
                    val pagination = response.pagination
                    val hasMore = !isRandom && (
                        pagination?.let { it.hasMore || it.page < it.totalPages }
                            ?: (response.data.size >= PAGE_SIZE)
                        )
                    _state.update { s ->
                        val merged = if (append) {
                            (s.seriesItems + response.data).distinctBy { it.id }
                        } else {
                            response.data
                        }
                        s.copy(
                            seriesItems = merged,
                            seriesPage = if (isRandom) 1 else page,
                            seriesHasMore = hasMore,
                            isLoading = false,
                            isLoadingMore = false,
                        )
                    }
                    return@launch
                }

                val idLookup = parseIdPrefix(query)
                if (idLookup != null) {
                    val series = pornhwaDb.api.getSeriesDetails(idLookup)
                    _state.update {
                        it.copy(
                            seriesItems = listOfNotNull(series),
                            seriesPage = 1,
                            seriesHasMore = false,
                            isLoading = false,
                            isLoadingMore = false,
                        )
                    }
                    return@launch
                }

                val response = pornhwaDb.api.browseSeries(
                    query = query.ifBlank { null },
                    filter = filter,
                    page = page,
                    limit = PAGE_SIZE,
                )
                val pagination = response.pagination
                val hasMore = pagination?.let { it.hasMore || it.page < it.totalPages }
                    ?: (response.data.size >= PAGE_SIZE)

                _state.update { s ->
                    val merged = if (append) {
                        (s.seriesItems + response.data).distinctBy { it.id }
                    } else {
                        response.data
                    }
                    s.copy(
                        seriesItems = merged,
                        seriesPage = page,
                        seriesHasMore = hasMore,
                        isLoading = false,
                        isLoadingMore = false,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logcat(LogPriority.WARN) { "loadSeries failed: ${e::class.simpleName}" }
                val message = e.message ?: "Failed to load catalogue"
                _state.update {
                    it.copy(
                        isLoading = false,
                        isLoadingMore = false,
                        errorMessage = if (append) it.errorMessage else message,
                        loadMoreError = if (append) message else null,
                    )
                }
            }
        }
    }

    private fun loadScenes(page: Int, append: Boolean) {
        fetchJob?.cancel()
        fetchJob = viewModelScope.launch {
            val current = _state.value
            val effectiveFilter = current.effectiveSceneFilter
            _state.update {
                if (append) {
                    it.copy(isLoadingMore = true, loadMoreError = null)
                } else {
                    it.copy(isLoading = true, isLoadingMore = false, errorMessage = null, loadMoreError = null)
                }
            }
            try {
                val response = pornhwaDb.api.searchScenes(filter = effectiveFilter, page = page, limit = PAGE_SIZE)
                val pagination = response.pagination
                val hasMore = pagination?.let { it.hasMore || it.page < it.totalPages }
                    ?: (response.data.size >= PAGE_SIZE)

                _state.update { s ->
                    val merged = if (append) {
                        (s.sceneItems + response.data).distinctBy { it.chapter.id }
                    } else {
                        response.data
                    }
                    s.copy(
                        sceneItems = merged,
                        scenePage = page,
                        sceneHasMore = hasMore,
                        isLoading = false,
                        isLoadingMore = false,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logcat(LogPriority.WARN) { "loadScenes failed: ${e::class.simpleName}" }
                val message = e.message ?: "Failed to search scenes"
                _state.update {
                    it.copy(
                        isLoading = false,
                        isLoadingMore = false,
                        errorMessage = if (append) it.errorMessage else message,
                        loadMoreError = if (append) message else null,
                    )
                }
            }
        }
    }

    private fun loadCharacters(page: Int, append: Boolean) {
        fetchJob?.cancel()
        fetchJob = viewModelScope.launch {
            val name = _state.value.characterQuery
            val tags = _state.value.characterTags
            _state.update {
                if (append) {
                    it.copy(isLoadingMore = true, loadMoreError = null)
                } else {
                    it.copy(isLoading = true, isLoadingMore = false, errorMessage = null, loadMoreError = null)
                }
            }
            try {
                val response = pornhwaDb.api.searchCharacters(
                    name = name.ifBlank { null },
                    tags = tags,
                    page = page,
                    limit = PAGE_SIZE,
                )
                val pagination = response.pagination
                val hasMore = pagination?.let { it.hasMore || it.page < it.totalPages }
                    ?: (response.data.size >= PAGE_SIZE)

                _state.update { s ->
                    val merged = if (append) {
                        (s.characterItems + response.data).distinctBy { it.id }
                    } else {
                        response.data
                    }
                    s.copy(
                        characterItems = merged,
                        characterPage = page,
                        characterHasMore = hasMore,
                        isLoading = false,
                        isLoadingMore = false,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logcat(LogPriority.WARN) { "loadCharacters failed: ${e::class.simpleName}" }
                val message = e.message ?: "Failed to search characters"
                _state.update {
                    it.copy(
                        isLoading = false,
                        isLoadingMore = false,
                        errorMessage = if (append) it.errorMessage else message,
                        loadMoreError = if (append) message else null,
                    )
                }
            }
        }
    }

    private fun parseIdPrefix(query: String): Long? {
        if (!query.startsWith("id:", ignoreCase = true)) return null
        return query.substringAfter(":").trim().toLongOrNull()
    }

    enum class DiscoverTab {
        SERIES,
        SCENES,
        CHARACTERS,
    }

    @Immutable
    data class State(
        val isLoggedIn: Boolean = false,
        val selectedTab: DiscoverTab = DiscoverTab.SERIES,
        val selectedFeed: PornhwaDbDiscoverFeed = PornhwaDbDiscoverFeed.ALL,
        val seriesSearchQuery: String? = null,
        val sceneSearchQuery: String? = null,
        val characterSearchQuery: String? = null,
        val submittedQuery: String = "",
        val seriesFilter: PornhwaDbSeriesFilter = PornhwaDbSeriesFilter(),
        val seriesItems: List<PornhwaDbSeries> = emptyList(),
        val seriesPage: Int = 1,
        val seriesHasMore: Boolean = false,
        val sceneFilter: PornhwaDbSceneFilter = PornhwaDbSceneFilter(),
        val quickSceneTags: Set<String> = emptySet(),
        val sceneItems: List<PornhwaDbSceneSearchItem> = emptyList(),
        val scenePage: Int = 1,
        val sceneHasMore: Boolean = false,
        val characterQuery: String = "",
        val characterTags: Set<String> = emptySet(),
        val characterItems: List<PornhwaDbCharacterSearchItem> = emptyList(),
        val characterPage: Int = 1,
        val characterHasMore: Boolean = false,
        val availableSeriesTags: List<PornhwaDbTagOption> = emptyList(),
        val availableCharacterTags: List<PornhwaDbTagOption> = emptyList(),
        val isLoadingSeriesTags: Boolean = false,
        val availableSceneTags: List<PornhwaDbTagOption> = emptyList(),
        val isLoadingSceneTags: Boolean = false,
        val showFilterSheet: Boolean = false,
        val showCovers: Boolean = false,
        val showCharacterImages: Boolean = false,
        val blurScenes: Boolean = false,
        val isLoading: Boolean = false,
        val isLoadingMore: Boolean = false,
        val errorMessage: String? = null,
        val loadMoreError: String? = null,
    ) {
        val activeSearchQuery: String?
            get() = when (selectedTab) {
                DiscoverTab.SERIES -> seriesSearchQuery
                DiscoverTab.SCENES -> sceneSearchQuery
                DiscoverTab.CHARACTERS -> characterSearchQuery
            }

        val effectiveSceneTags: Set<String>
            get() = (sceneFilter.tags + quickSceneTags)
                .distinctBy { it.lowercase() }
                .toSet()

        val effectiveSceneFilter: PornhwaDbSceneFilter
            get() = sceneFilter.copy(tags = effectiveSceneTags)

        val activeFilterCount: Int
            get() = when (selectedTab) {
                DiscoverTab.SERIES -> seriesFilter.activeFilterCount
                DiscoverTab.SCENES -> effectiveSceneFilter.activeFilterCount
                DiscoverTab.CHARACTERS -> if (characterTags.isNotEmpty()) 1 else 0
            }

        val hasAnyFilterOrQuery: Boolean
            get() = when (selectedTab) {
                DiscoverTab.SERIES -> seriesFilter.activeFilterCount > 0 || submittedQuery.isNotEmpty()
                DiscoverTab.SCENES -> effectiveSceneFilter.activeFilterCount > 0
                DiscoverTab.CHARACTERS -> characterTags.isNotEmpty() || characterQuery.isNotEmpty()
            }
    }

    companion object {
        private const val PAGE_SIZE = 20
    }
}
