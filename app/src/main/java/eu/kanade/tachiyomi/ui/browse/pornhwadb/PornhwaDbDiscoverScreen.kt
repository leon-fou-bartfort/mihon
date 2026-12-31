package eu.kanade.tachiyomi.ui.browse.pornhwadb

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import dev.zacsweers.metrox.viewmodel.metroViewModel
import eu.kanade.presentation.components.SearchToolbar
import eu.kanade.presentation.manga.components.AttributionFooter
import eu.kanade.presentation.more.settings.screen.SettingsTrackingScreen
import eu.kanade.tachiyomi.data.track.pornhwadb.containsIgnoreCase
import eu.kanade.tachiyomi.data.track.pornhwadb.dto.PornhwaDbCharacterSearchItem
import eu.kanade.tachiyomi.data.track.pornhwadb.dto.PornhwaDbDiscoverFeed
import eu.kanade.tachiyomi.data.track.pornhwadb.dto.PornhwaDbSceneSearchItem
import eu.kanade.tachiyomi.data.track.pornhwadb.dto.PornhwaDbSeries
import eu.kanade.tachiyomi.data.track.pornhwadb.dto.PornhwaDbTagOption
import eu.kanade.tachiyomi.ui.browse.pornhwadb.PornhwaDbDiscoverViewModel.DiscoverTab
import mihon.core.navigation.LocalNavigator
import mihon.core.navigation.PornhwaDbSeriesRoute
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.FilterList
import mihon.icons.materialsymbols.rounded.Refresh
import mihon.icons.materialsymbols.roundedfilled.Visibility
import mihon.icons.materialsymbols.roundedfilled.VisibilityOff
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource
import java.util.Locale

@Composable
fun PornhwaDbDiscoverScreen() {
    val navigator = LocalNavigator.current
    val viewModel = metroViewModel<PornhwaDbDiscoverViewModel>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshLoginState()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Scaffold(
        topBar = {
            Column {
                val placeholder = when (state.selectedTab) {
                    DiscoverTab.SERIES -> stringResource(MR.strings.pornhwadb_discover_search_hint)
                    DiscoverTab.SCENES -> stringResource(MR.strings.pornhwadb_scene_tags)
                    DiscoverTab.CHARACTERS -> stringResource(MR.strings.pornhwadb_discover_character_hint)
                }
                SearchToolbar(
                    titleContent = {
                        Text(
                            text = stringResource(MR.strings.pornhwadb_title),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    searchQuery = state.activeSearchQuery,
                    onChangeSearchQuery = viewModel::updateSearchQuery,
                    onSearch = viewModel::submitSearch,
                    placeholderText = placeholder,
                    navigateUp = navigator::pop,
                    searchEnabled = state.isLoggedIn,
                    actions = {
                        if (state.isLoggedIn) {
                            IconButton(onClick = viewModel::openFilterSheet) {
                                BadgedBox(
                                    badge = {
                                        if (state.activeFilterCount > 0) {
                                            Badge { Text("${state.activeFilterCount}") }
                                        }
                                    },
                                ) {
                                    Icon(
                                        imageVector = MaterialSymbols.Rounded.FilterList,
                                        contentDescription = stringResource(MR.strings.pornhwadb_filters),
                                    )
                                }
                            }
                            IconButton(onClick = viewModel::toggleCovers) {
                                Icon(
                                    imageVector = if (state.showCovers) {
                                        MaterialSymbols.RoundedFilled.Visibility
                                    } else {
                                        MaterialSymbols.RoundedFilled.VisibilityOff
                                    },
                                    contentDescription = stringResource(MR.strings.pornhwadb_hide_covers),
                                )
                            }
                            IconButton(onClick = viewModel::refresh) {
                                Icon(
                                    imageVector = MaterialSymbols.Rounded.Refresh,
                                    contentDescription = stringResource(MR.strings.action_update_library),
                                )
                            }
                        }
                    },
                )
                if (state.isLoggedIn) {
                    PrimaryTabRow(selectedTabIndex = state.selectedTab.ordinal) {
                        Tab(
                            selected = state.selectedTab == DiscoverTab.SERIES,
                            onClick = { viewModel.selectTab(DiscoverTab.SERIES) },
                            text = { Text(stringResource(MR.strings.pornhwadb_tab_series)) },
                        )
                        Tab(
                            selected = state.selectedTab == DiscoverTab.SCENES,
                            onClick = { viewModel.selectTab(DiscoverTab.SCENES) },
                            text = { Text(stringResource(MR.strings.pornhwadb_tab_scenes)) },
                        )
                        Tab(
                            selected = state.selectedTab == DiscoverTab.CHARACTERS,
                            onClick = { viewModel.selectTab(DiscoverTab.CHARACTERS) },
                            text = { Text(stringResource(MR.strings.pornhwadb_tab_characters)) },
                        )
                    }
                }
            }
        },
    ) { contentPadding ->
        if (!state.isLoggedIn) {
            LoginRequiredContent(
                contentPadding = contentPadding,
                onOpenTrackingSettings = { navigator.push(SettingsTrackingScreen) },
            )
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding),
        ) {
            if (state.selectedTab == DiscoverTab.SERIES) {
                FeedChipsRow(
                    selectedFeed = state.selectedFeed,
                    onSelectFeed = viewModel::selectFeed,
                )
            } else if (state.selectedTab == DiscoverTab.SCENES) {
                SceneQuickChipsRow(
                    selectedTags = state.effectiveSceneTags,
                    availableTags = state.availableSceneTags,
                    blurScenes = state.blurScenes,
                    onToggleBlur = viewModel::toggleBlurScenes,
                    onToggleTag = viewModel::toggleSceneTagQuick,
                )
            }

            when (state.selectedTab) {
                DiscoverTab.SERIES -> SeriesListContent(
                    state = state,
                    onClickSeries = { series ->
                        navigator.push(
                            PornhwaDbSeriesRoute(
                                remoteId = series.id,
                                title = series.title,
                                slug = series.slug,
                            ),
                        )
                    },
                    onLoadMore = viewModel::loadMore,
                    onRetry = viewModel::refresh,
                    onClearFilters = viewModel::clearActiveFilters,
                )
                DiscoverTab.SCENES -> ScenesListContent(
                    state = state,
                    onClickTag = viewModel::toggleSceneTagQuick,
                    onClickScene = { item ->
                        navigator.push(
                            PornhwaDbSeriesRoute(
                                remoteId = item.pornhwa.id,
                                title = item.pornhwa.title,
                                slug = item.pornhwa.slug,
                            ),
                        )
                    },
                    onLoadMore = viewModel::loadMore,
                    onRetry = viewModel::refresh,
                    onClearFilters = viewModel::clearActiveFilters,
                )
                DiscoverTab.CHARACTERS -> CharactersListContent(
                    state = state,
                    onClickCharacter = { char ->
                        val seriesId = char.resolvedSeriesId ?: return@CharactersListContent
                        navigator.push(
                            PornhwaDbSeriesRoute(
                                remoteId = seriesId,
                                title = char.resolvedSeriesTitle,
                                slug = char.resolvedSeriesSlug,
                            ),
                        )
                    },
                    onLoadMore = viewModel::loadMore,
                    onRetry = viewModel::refresh,
                    onClearFilters = viewModel::clearActiveFilters,
                )
            }
        }
    }

    if (state.showFilterSheet) {
        when (state.selectedTab) {
            DiscoverTab.SERIES -> PornhwaDbSeriesFilterSheet(
                initialFilter = state.seriesFilter,
                availableTags = state.availableSeriesTags,
                availableCharacterTags = state.availableCharacterTags,
                isLoadingTags = state.isLoadingSeriesTags,
                onApply = viewModel::applySeriesFilter,
                onDismiss = viewModel::closeFilterSheet,
            )
            DiscoverTab.SCENES -> PornhwaDbSceneFilterSheet(
                initialFilter = state.effectiveSceneFilter,
                availableTags = state.availableSceneTags,
                availableCharacterTags = state.availableCharacterTags,
                isLoadingTags = state.isLoadingSceneTags,
                isLoadingCharacterTags = state.isLoadingSeriesTags,
                onApply = viewModel::applySceneFilter,
                onDismiss = viewModel::closeFilterSheet,
            )
            DiscoverTab.CHARACTERS -> PornhwaDbCharacterTagsSheet(
                initialTags = state.characterTags,
                availableTags = state.availableCharacterTags,
                isLoadingTags = state.isLoadingSeriesTags,
                onApply = viewModel::applyCharacterTags,
                onDismiss = viewModel::closeFilterSheet,
            )
        }
    }
}

@Composable
private fun FeedChipsRow(
    selectedFeed: PornhwaDbDiscoverFeed,
    onSelectFeed: (PornhwaDbDiscoverFeed) -> Unit,
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(PornhwaDbDiscoverFeed.entries) { feed ->
            val label = when (feed) {
                PornhwaDbDiscoverFeed.ALL -> stringResource(MR.strings.pornhwadb_feed_all)
                PornhwaDbDiscoverFeed.TRENDING -> stringResource(MR.strings.pornhwadb_feed_trending)
                PornhwaDbDiscoverFeed.TOP_RATED -> stringResource(MR.strings.pornhwadb_feed_top_rated)
                PornhwaDbDiscoverFeed.RECENTLY_UPDATED -> stringResource(MR.strings.pornhwadb_feed_updated)
                PornhwaDbDiscoverFeed.NEW -> stringResource(MR.strings.pornhwadb_feed_new)
                PornhwaDbDiscoverFeed.RANDOM -> stringResource(MR.strings.pornhwadb_feed_random)
            }
            FilterChip(
                selected = selectedFeed == feed,
                onClick = { onSelectFeed(feed) },
                label = { Text(label) },
            )
        }
    }
}

@Composable
private fun SeriesListContent(
    state: PornhwaDbDiscoverViewModel.State,
    onClickSeries: (PornhwaDbSeries) -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    onClearFilters: () -> Unit,
) {
    when {
        state.isLoading && state.seriesItems.isEmpty() -> LoadingBox()
        state.errorMessage != null && state.seriesItems.isEmpty() -> ErrorContent(
            message = state.errorMessage,
            onRetry = onRetry,
            onClearFilters = if (state.hasAnyFilterOrQuery) onClearFilters else null,
        )
        state.seriesItems.isEmpty() -> EmptyMessage(
            message = stringResource(MR.strings.pornhwadb_discover_empty),
            onClearFilters = if (state.hasAnyFilterOrQuery) onClearFilters else null,
        )
        else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(items = state.seriesItems, key = { it.id }) { series ->
                PornhwaDbSeriesRow(
                    series = series,
                    showCover = state.showCovers,
                    onClick = { onClickSeries(series) },
                )
                HorizontalDivider()
            }
            if (state.seriesHasMore) {
                item(key = "load-more") {
                    LoadMoreFooter(
                        isLoadingMore = state.isLoadingMore,
                        errorMessage = state.loadMoreError,
                        onLoadMore = onLoadMore,
                    )
                }
            }
            item(key = "attribution") { AttributionFooter() }
        }
    }
}

@Composable
private fun SceneQuickChipsRow(
    selectedTags: Set<String>,
    availableTags: List<PornhwaDbTagOption>,
    blurScenes: Boolean,
    onToggleBlur: () -> Unit,
    onToggleTag: (String) -> Unit,
) {
    val chips = remember(selectedTags, availableTags) {
        val byLower = availableTags.associateBy { it.name.lowercase() }
        val selected = selectedTags.map { byLower[it.lowercase()] ?: PornhwaDbTagOption(name = it) }
        (selected + availableTags)
            .distinctBy { it.name.lowercase() }
            .take(18)
    }
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "blur-toggle") {
            FilterChip(
                selected = blurScenes,
                onClick = onToggleBlur,
                label = {
                    Text(
                        stringResource(
                            if (blurScenes) MR.strings.pornhwadb_blurred else MR.strings.pornhwadb_blur,
                        ),
                    )
                },
            )
        }
        items(items = chips, key = { it.name.lowercase() }) { option ->
            val selected = selectedTags.containsIgnoreCase(option.name)
            FilterChip(
                selected = selected,
                onClick = { onToggleTag(option.name) },
                label = { Text(option.name) },
            )
        }
    }
}

@Composable
private fun ScenesListContent(
    state: PornhwaDbDiscoverViewModel.State,
    onClickTag: (String) -> Unit,
    onClickScene: (PornhwaDbSceneSearchItem) -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    onClearFilters: () -> Unit,
) {
    when {
        state.isLoading && state.sceneItems.isEmpty() -> LoadingBox()
        state.errorMessage != null && state.sceneItems.isEmpty() -> ErrorContent(
            message = state.errorMessage,
            onRetry = onRetry,
            onClearFilters = if (state.hasAnyFilterOrQuery) onClearFilters else null,
        )
        state.sceneItems.isEmpty() -> EmptyMessage(
            message = stringResource(MR.strings.pornhwadb_no_scenes_found),
            onClearFilters = if (state.hasAnyFilterOrQuery) onClearFilters else null,
        )
        else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(items = state.sceneItems, key = { it.chapter.id }) { item ->
                SceneResultRow(
                    item = item,
                    selectedTags = state.effectiveSceneTags,
                    showCover = state.showCovers,
                    showCharacterImages = state.showCharacterImages,
                    blurDescription = state.blurScenes,
                    onClickTag = onClickTag,
                    onClick = { onClickScene(item) },
                )
                HorizontalDivider()
            }
            if (state.sceneHasMore) {
                item(key = "load-more") {
                    LoadMoreFooter(
                        isLoadingMore = state.isLoadingMore,
                        errorMessage = state.loadMoreError,
                        onLoadMore = onLoadMore,
                    )
                }
            }
            item(key = "attribution") { AttributionFooter() }
        }
    }
}

@Composable
private fun CharactersListContent(
    state: PornhwaDbDiscoverViewModel.State,
    onClickCharacter: (PornhwaDbCharacterSearchItem) -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    onClearFilters: () -> Unit,
) {
    when {
        state.isLoading && state.characterItems.isEmpty() -> LoadingBox()
        state.errorMessage != null && state.characterItems.isEmpty() -> ErrorContent(
            message = state.errorMessage,
            onRetry = onRetry,
            onClearFilters = if (state.hasAnyFilterOrQuery) onClearFilters else null,
        )
        state.characterItems.isEmpty() -> EmptyMessage(
            message = stringResource(MR.strings.pornhwadb_no_characters_found),
            onClearFilters = if (state.hasAnyFilterOrQuery) onClearFilters else null,
        )
        else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(items = state.characterItems, key = { it.id }) { character ->
                CharacterResultRow(
                    character = character,
                    showAvatar = state.showCharacterImages,
                    onClick = { onClickCharacter(character) },
                )
                HorizontalDivider()
            }
            if (state.characterHasMore) {
                item(key = "load-more") {
                    LoadMoreFooter(
                        isLoadingMore = state.isLoadingMore,
                        errorMessage = state.loadMoreError,
                        onLoadMore = onLoadMore,
                    )
                }
            }
            item(key = "attribution") { AttributionFooter() }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SceneResultRow(
    item: PornhwaDbSceneSearchItem,
    selectedTags: Set<String>,
    showCover: Boolean,
    showCharacterImages: Boolean,
    blurDescription: Boolean,
    onClickTag: (String) -> Unit,
    onClick: () -> Unit,
) {
    val scene = item.chapter
    val series = item.pornhwa
    var revealed by remember(scene.id, blurDescription) { mutableStateOf(!blurDescription) }
    val rangeLabel = if (scene.chapterEnd == null || scene.chapterEnd == scene.chapterStart) {
        "Ch. ${scene.chapterStart}"
    } else {
        "Ch. ${scene.chapterStart}–${scene.chapterEnd}"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .width(50.dp)
                .aspectRatio(2f / 3f)
                .clip(MaterialTheme.shapes.small)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            if (showCover && !series.coverImage.isNullOrBlank()) {
                AsyncImage(
                    model = series.coverImage,
                    contentDescription = series.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Text(
                    text = series.title.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "#",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = series.title.ifBlank { stringResource(MR.strings.pornhwadb_series_fallback, series.id) },
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = buildList {
                add(rangeLabel)
                series.status?.takeIf { it.isNotBlank() }?.let { add(it) }
                series.averageRating?.let { add("★ ${String.format(Locale.US, "%.1f", it)}") }
            }.joinToString(" · ")
            Text(
                text = meta,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            if (!revealed) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.clickable { revealed = true },
                ) {
                    Text(
                        text = stringResource(MR.strings.pornhwadb_tap_to_reveal_desc),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    )
                }
            } else {
                scene.description?.takeIf { it.isNotBlank() }?.let { desc ->
                    Text(
                        text = desc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (scene.tags.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    scene.tags.take(8).forEach { tag ->
                        val active = selectedTags.containsIgnoreCase(tag)
                        Surface(
                            shape = MaterialTheme.shapes.extraSmall,
                            color = if (active) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            modifier = Modifier
                                .clip(MaterialTheme.shapes.extraSmall)
                                .clickable { onClickTag(tag) },
                        ) {
                            Text(
                                text = tag,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (active) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
            }
            if (scene.characters.isNotEmpty()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    scene.characters.take(4).forEach { char ->
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (showCharacterImages && !char.image.isNullOrBlank()) {
                                AsyncImage(
                                    model = char.image,
                                    contentDescription = char.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Text(
                                    text = char.name.firstOrNull()?.uppercaseChar()?.toString() ?: "?",
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            }
                        }
                    }
                    Text(
                        text = scene.characters.take(3).joinToString { it.name },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CharacterResultRow(
    character: PornhwaDbCharacterSearchItem,
    showAvatar: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = character.resolvedSeriesId != null, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            if (showAvatar && !character.image.isNullOrBlank()) {
                AsyncImage(
                    model = character.image,
                    contentDescription = character.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Text(
                    text = character.name.firstOrNull()?.uppercaseChar()?.toString() ?: "?",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = character.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                character.role?.takeIf { it.isNotBlank() }?.let { role ->
                    Surface(
                        shape = MaterialTheme.shapes.extraSmall,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                    ) {
                        Text(
                            text = role,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                        )
                    }
                }
            }
            character.resolvedSeriesTitle.takeIf { it.isNotBlank() }?.let { seriesTitle ->
                Text(
                    text = seriesTitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            character.description?.takeIf { it.isNotBlank() }?.let { desc ->
                Text(
                    text = desc,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (character.tags.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    character.tags.take(5).forEach { tag ->
                        Surface(
                            shape = MaterialTheme.shapes.extraSmall,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            Text(
                                text = tag,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LoadMoreFooter(
    isLoadingMore: Boolean,
    errorMessage: String?,
    onLoadMore: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (errorMessage != null) {
            Text(
                text = errorMessage,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        if (isLoadingMore) {
            CircularProgressIndicator(modifier = Modifier.size(24.dp))
        } else {
            OutlinedButton(onClick = onLoadMore) {
                Text(
                    text = stringResource(
                        if (errorMessage != null) MR.strings.pornhwadb_retry else MR.strings.pornhwadb_load_more,
                    ),
                )
            }
        }
    }
}

@Composable
private fun LoadingBox() {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator()
    }
}

@Composable
private fun EmptyMessage(
    message: String,
    onClearFilters: (() -> Unit)? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (onClearFilters != null) {
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedButton(onClick = onClearFilters) {
                Text(text = stringResource(MR.strings.pornhwadb_clear_filters))
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        AttributionFooter()
    }
}

@Composable
private fun LoginRequiredContent(
    contentPadding: PaddingValues,
    onOpenTrackingSettings: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding)
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(MR.strings.pornhwadb_discover_login_required),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(16.dp))
        Button(onClick = onOpenTrackingSettings) {
            Text(text = stringResource(MR.strings.pref_category_tracking))
        }
        Spacer(modifier = Modifier.height(12.dp))
        AttributionFooter()
    }
}

@Composable
private fun ErrorContent(
    message: String,
    onRetry: () -> Unit,
    onClearFilters: (() -> Unit)? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
        )
        Spacer(modifier = Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onRetry) {
                Text(text = stringResource(MR.strings.pornhwadb_retry))
            }
            if (onClearFilters != null) {
                OutlinedButton(onClick = onClearFilters) {
                    Text(text = stringResource(MR.strings.pornhwadb_clear_filters))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PornhwaDbSeriesRow(
    series: PornhwaDbSeries,
    showCover: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .width(68.dp)
                .aspectRatio(2f / 3f)
                .clip(MaterialTheme.shapes.small)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            if (showCover && !series.coverImage.isNullOrBlank()) {
                AsyncImage(
                    model = series.coverImage,
                    contentDescription = series.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Text(
                    text = series.title.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = series.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            val metaParts = buildList {
                series.status?.takeIf { it.isNotBlank() }?.let { add(it) }
                series.releaseYear?.let { add(it.toString()) }
                series.totalChapters?.let { add("Ch. $it") }
                series.averageRating?.let {
                    add("★ ${String.format(Locale.US, "%.1f", it)}")
                }
            }
            if (metaParts.isNotEmpty()) {
                Text(
                    text = metaParts.joinToString(" · "),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            series.description?.takeIf { it.isNotBlank() }?.let { desc ->
                Text(
                    text = desc,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (series.genreTags.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    series.genreTags.take(4).forEach { tag ->
                        Surface(
                            shape = MaterialTheme.shapes.extraSmall,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            Text(
                                text = tag,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Normal,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
