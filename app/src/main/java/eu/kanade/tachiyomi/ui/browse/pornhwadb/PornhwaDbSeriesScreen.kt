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
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import dev.zacsweers.metrox.viewmodel.assistedMetroViewModel
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.manga.components.AttributionFooter
import eu.kanade.presentation.manga.components.PornhwaDbChapterAvatarStack
import eu.kanade.presentation.manga.components.PornhwaDbCharactersSheet
import eu.kanade.presentation.manga.components.PornhwaDbEmptyFilteredChapters
import eu.kanade.presentation.manga.components.PornhwaDbFilterPanel
import eu.kanade.presentation.manga.components.PornhwaDbInlineSceneDetails
import eu.kanade.tachiyomi.data.track.pornhwadb.buildSeriesWebUrl
import eu.kanade.tachiyomi.data.track.pornhwadb.dto.PornhwaDbSeries
import eu.kanade.tachiyomi.util.system.openInBrowser
import mihon.core.navigation.GlobalSearchRoute
import mihon.core.navigation.LocalNavigator
import mihon.core.navigation.PornhwaDbSeriesRoute
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.automirroredrounded.OpenInNew
import mihon.icons.materialsymbols.rounded.Refresh
import mihon.icons.materialsymbols.rounded.TravelExplore
import mihon.icons.materialsymbols.roundedfilled.Visibility
import mihon.icons.materialsymbols.roundedfilled.VisibilityOff
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource
import java.util.Locale

@Composable
fun PornhwaDbSeriesScreen(
    remoteId: Long,
    initialTitle: String,
    initialSlug: String,
) {
    val navigator = LocalNavigator.current
    val context = LocalContext.current
    val viewModel = assistedMetroViewModel<PornhwaDbSeriesViewModel, PornhwaDbSeriesViewModel.Factory> {
        create(remoteId = remoteId, initialTitle = initialTitle, initialSlug = initialSlug)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            AppBar(
                title = state.displayTitle,
                navigateUp = navigator::pop,
                actions = {
                    IconButton(onClick = viewModel::toggleCover) {
                        Icon(
                            imageVector = if (state.showCover) {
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
                },
            )
        },
    ) { contentPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = contentPadding,
        ) {
            item(key = "header") {
                SeriesHeaderCard(
                    title = state.displayTitle,
                    series = state.series,
                    showCover = state.showCover,
                    onSearchInSources = { navigator.push(GlobalSearchRoute(state.displayTitle)) },
                    onOpenOnWeb = {
                        context.openInBrowser(buildSeriesWebUrl(state.remoteId, state.displaySlug))
                    },
                )
            }

            item(key = "filter-panel") {
                PornhwaDbFilterPanel(
                    characters = state.characterFilters,
                    tags = state.tagFilters,
                    selectedCharacterIds = state.selectedCharacterIds,
                    selectedTagsNormalized = state.selectedTagsNormalized,
                    expandAll = state.expandAll,
                    showCharacterImages = state.showCharacterImages,
                    isLoading = state.isLoadingMetadata,
                    isReaderOnly = state.isReaderOnly,
                    errorMessage = state.errorMessage,
                    filteredChapterCount = state.filteredRows.size,
                    totalChapterCount = state.allRows.size,
                    onToggleCharacter = viewModel::toggleCharacterFilter,
                    onToggleTag = viewModel::toggleTagFilter,
                    onClearFilters = viewModel::clearFilters,
                    onToggleExpandAll = viewModel::toggleExpandAll,
                    onToggleAvatars = viewModel::toggleAvatars,
                    onOpenCastSheet = { viewModel.setShowCastSheet(true) },
                    onRefresh = viewModel::refresh,
                )
            }

            if (state.allRows.isNotEmpty() && state.filteredRows.isEmpty()) {
                item(key = "empty-filtered") {
                    PornhwaDbEmptyFilteredChapters(onClearFilters = viewModel::clearFilters)
                }
            } else if (!state.isLoadingMetadata &&
                !state.isReaderOnly &&
                state.errorMessage == null &&
                state.allRows.isEmpty()
            ) {
                item(key = "no-scenes") {
                    Text(
                        text = stringResource(MR.strings.pornhwadb_no_catalogue_scenes),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 20.dp),
                    )
                }
            } else {
                items(
                    items = state.filteredRows,
                    key = { it.chapterStart },
                ) { row ->
                    val rowId = row.chapterStart.toLong()
                    val isExpanded = state.expandAll || rowId in state.expandedRowIds
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.toggleRowExpanded(rowId) }
                                .padding(start = 16.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = row.label,
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                val countText = if (row.scenes.size == 1) {
                                    stringResource(MR.strings.pornhwadb_scene_count_single)
                                } else {
                                    stringResource(MR.strings.pornhwadb_scene_count_plural, row.scenes.size)
                                }
                                Text(
                                    text = countText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            PornhwaDbChapterAvatarStack(
                                characters = row.characters,
                                expanded = isExpanded,
                                showCharacterImages = state.showCharacterImages,
                                onClick = { viewModel.toggleRowExpanded(rowId) },
                            )
                        }
                        PornhwaDbInlineSceneDetails(
                            chapterId = rowId,
                            expanded = isExpanded,
                            scenes = row.scenes,
                            isUnread = true,
                            blurUnread = state.blurUnreadScenes && !state.expandAll,
                            showCharacterImages = state.showCharacterImages,
                            selectedCharacterIds = state.selectedCharacterIds,
                            selectedTagsNormalized = state.selectedTagsNormalized,
                            onToggleCharacter = viewModel::toggleCharacterFilter,
                            onToggleTag = viewModel::toggleTagFilter,
                        )
                        HorizontalDivider()
                    }
                }
            }

            if (state.similarSeries.isNotEmpty()) {
                item(key = "similar-series") {
                    SimilarSeriesShelf(
                        items = state.similarSeries,
                        showCover = state.showCover,
                        onClickSeries = { similar ->
                            navigator.push(
                                PornhwaDbSeriesRoute(
                                    remoteId = similar.id,
                                    title = similar.title,
                                    slug = similar.slug,
                                ),
                            )
                        },
                    )
                }
            }

            item(key = "attribution") {
                AttributionFooter()
            }
        }
    }

    if (state.showCastSheet) {
        PornhwaDbCharactersSheet(
            seriesTitle = state.displayTitle,
            characters = state.allCharacters,
            selectedCharacterIds = state.selectedCharacterIds,
            showCharacterImages = state.showCharacterImages,
            isLoading = state.isLoadingMetadata,
            isReaderOnly = state.isReaderOnly,
            isCatalogueOnly = false,
            errorMessage = state.errorMessage,
            onSelectCharacter = viewModel::selectCharacterFromCastSheet,
            onRefresh = viewModel::refresh,
            onDismissRequest = { viewModel.setShowCastSheet(false) },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SeriesHeaderCard(
    title: String,
    series: PornhwaDbSeries?,
    showCover: Boolean,
    onSearchInSources: () -> Unit,
    onOpenOnWeb: () -> Unit,
) {
    var expandDescription by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                modifier = Modifier
                    .width(92.dp)
                    .aspectRatio(2f / 3f)
                    .clip(MaterialTheme.shapes.small)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                if (showCover && !series?.coverImage.isNullOrBlank()) {
                    AsyncImage(
                        model = series.coverImage,
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Text(
                        text = title.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                )

                val metaParts = buildList {
                    series?.status?.takeIf { it.isNotBlank() }?.let { add(it) }
                    series?.releaseYear?.let { add(it.toString()) }
                    series?.totalChapters?.let { add("Ch. $it") }
                    series?.averageRating?.let {
                        add("★ ${String.format(Locale.US, "%.1f", it)}")
                    }
                }
                if (metaParts.isNotEmpty()) {
                    Text(
                        text = metaParts.joinToString(" · "),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                series?.authors?.takeIf { it.isNotEmpty() }?.let { authors ->
                    Text(
                        text = "${stringResource(MR.strings.pornhwadb_authors)}: ${authors.joinToString()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                series?.artists?.takeIf { it.isNotEmpty() }?.let { artists ->
                    Text(
                        text = "${stringResource(MR.strings.pornhwadb_artists)}: ${artists.joinToString()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = onSearchInSources,
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    imageVector = MaterialSymbols.Rounded.TravelExplore,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(MR.strings.pornhwadb_search_in_sources),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            OutlinedButton(onClick = onOpenOnWeb) {
                Icon(
                    imageVector = MaterialSymbols.AutoMirroredRounded.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(MR.strings.pornhwadb_open_in_browser),
                    maxLines = 1,
                )
            }
        }

        series?.description?.takeIf { it.isNotBlank() }?.let { desc ->
            Text(
                text = desc,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = if (expandDescription) Int.MAX_VALUE else 4,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable { expandDescription = !expandDescription },
            )
        }

        if (!series?.genreTags.isNullOrEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                series.genreTags.forEach { tag ->
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        Text(
                            text = tag,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(2.dp))
    }
}

@Composable
private fun SimilarSeriesShelf(
    items: List<PornhwaDbSeries>,
    showCover: Boolean,
    onClickSeries: (PornhwaDbSeries) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 14.dp, bottom = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(MR.strings.pornhwadb_similar_series),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(items = items, key = { it.id }) { series ->
                Column(
                    modifier = Modifier
                        .width(92.dp)
                        .clip(MaterialTheme.shapes.small)
                        .clickable { onClickSeries(series) },
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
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
                    Text(
                        text = series.title,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
