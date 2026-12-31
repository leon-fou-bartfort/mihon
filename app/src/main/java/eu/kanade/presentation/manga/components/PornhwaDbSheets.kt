package eu.kanade.presentation.manga.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import eu.kanade.presentation.components.AdaptiveSheet
import eu.kanade.tachiyomi.data.track.pornhwadb.CharacterFilterOption
import eu.kanade.tachiyomi.data.track.pornhwadb.PornhwaDbApi
import eu.kanade.tachiyomi.data.track.pornhwadb.TagFilterOption
import eu.kanade.tachiyomi.data.track.pornhwadb.dto.PornhwaDbChapterScene
import eu.kanade.tachiyomi.data.track.pornhwadb.dto.PornhwaDbCharacter
import eu.kanade.tachiyomi.data.track.pornhwadb.formatChapterRange
import eu.kanade.tachiyomi.util.system.openInBrowser
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.automirroredrounded.OpenInNew
import mihon.icons.materialsymbols.rounded.Check
import mihon.icons.materialsymbols.rounded.Close
import mihon.icons.materialsymbols.rounded.Group
import mihon.icons.materialsymbols.rounded.KeyboardArrowDown
import mihon.icons.materialsymbols.rounded.KeyboardArrowUp
import mihon.icons.materialsymbols.rounded.Refresh
import mihon.icons.materialsymbols.roundedfilled.CheckCircle
import mihon.icons.materialsymbols.roundedfilled.Visibility
import mihon.icons.materialsymbols.roundedfilled.VisibilityOff
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource

private const val MAX_INLINE_AVATARS = 3
private const val COLLAPSED_TAG_PREVIEW_LIMIT = 14

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PornhwaDbFilterPanel(
    characters: List<CharacterFilterOption>,
    tags: List<TagFilterOption>,
    selectedCharacterIds: Set<Long>,
    selectedTagsNormalized: Set<String>,
    expandAll: Boolean,
    showCharacterImages: Boolean,
    isLoading: Boolean,
    isReaderOnly: Boolean,
    errorMessage: String?,
    filteredChapterCount: Int,
    totalChapterCount: Int,
    onToggleCharacter: (Long) -> Unit,
    onToggleTag: (String) -> Unit,
    onClearFilters: () -> Unit,
    onToggleExpandAll: () -> Unit,
    onToggleAvatars: () -> Unit,
    onOpenCastSheet: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val hasActiveFilter = selectedCharacterIds.isNotEmpty() || selectedTagsNormalized.isNotEmpty()
    val hasSceneData = characters.isNotEmpty() || tags.isNotEmpty()
    var showAllTags by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(top = 8.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Header row: attribution + compact actions + primary Expand all toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier
                    .clip(MaterialTheme.shapes.extraSmall)
                    .clickable { context.openInBrowser(PornhwaDbApi.WEB_BASE_URL) }
                    .padding(vertical = 4.dp, horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "PornhwaDB",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Icon(
                    imageVector = MaterialSymbols.AutoMirroredRounded.OpenInNew,
                    contentDescription = stringResource(MR.strings.pornhwadb_attribution),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(13.dp),
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            IconButton(
                onClick = onOpenCastSheet,
                modifier = Modifier.size(36.dp),
            ) {
                Icon(
                    imageVector = MaterialSymbols.Rounded.Group,
                    contentDescription = stringResource(MR.strings.pornhwadb_cast),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }

            IconButton(
                onClick = onToggleAvatars,
                modifier = Modifier.size(36.dp),
            ) {
                Icon(
                    imageVector = if (showCharacterImages) {
                        MaterialSymbols.RoundedFilled.Visibility
                    } else {
                        MaterialSymbols.RoundedFilled.VisibilityOff
                    },
                    contentDescription = stringResource(MR.strings.pornhwadb_toggle_avatars),
                    tint = if (showCharacterImages) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(20.dp),
                )
            }

            if (isLoading) {
                Box(
                    modifier = Modifier.size(36.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                    )
                }
            } else {
                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        imageVector = MaterialSymbols.Rounded.Refresh,
                        contentDescription = stringResource(MR.strings.action_update_library),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            if (hasSceneData) {
                Spacer(modifier = Modifier.width(2.dp))
                FilledTonalButton(
                    onClick = onToggleExpandAll,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier.height(32.dp),
                ) {
                    Icon(
                        imageVector = if (expandAll) {
                            MaterialSymbols.Rounded.KeyboardArrowUp
                        } else {
                            MaterialSymbols.Rounded.KeyboardArrowDown
                        },
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(
                            if (expandAll) MR.strings.pornhwadb_collapse_all else MR.strings.pornhwadb_expand_all,
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                    )
                }
            }
        }

        // Non-happy-path status rows
        when {
            isReaderOnly -> {
                Text(
                    text = stringResource(MR.strings.pornhwadb_reader_only),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            errorMessage != null && !hasSceneData -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    TextButton(onClick = onRefresh) {
                        Text(text = stringResource(MR.strings.pornhwadb_retry))
                    }
                }
            }
            isLoading && !hasSceneData -> {
                Text(
                    text = stringResource(MR.strings.loading),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        }

        // Characters filter strip (photo/initials + name + chapter count)
        if (characters.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(characters, key = { "char-filter-${it.character.id}" }) { option ->
                    val isSelected = option.character.id in selectedCharacterIds
                    CharacterFilterTile(
                        character = option.character,
                        chapterCount = option.chapterCount,
                        selected = isSelected,
                        showImage = showCharacterImages,
                        onClick = { onToggleCharacter(option.character.id) },
                    )
                }
            }
        }

        // Scene tags filter strip (single scrollable row by default; expands to wrap on tap)
        if (tags.isNotEmpty()) {
            val overflowCount = (tags.size - COLLAPSED_TAG_PREVIEW_LIMIT).coerceAtLeast(0)
            if (!showAllTags) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(
                        items = tags.take(COLLAPSED_TAG_PREVIEW_LIMIT),
                        key = { "tag-filter-${it.normalized}" },
                    ) { option ->
                        SceneFilterTagChip(
                            label = option.tag,
                            count = option.chapterCount,
                            selected = option.normalized in selectedTagsNormalized,
                            onClick = { onToggleTag(option.normalized) },
                        )
                    }
                    if (overflowCount > 0) {
                        item(key = "tag-filter-more") {
                            Surface(
                                modifier = Modifier
                                    .clip(MaterialTheme.shapes.small)
                                    .clickable { showAllTags = true },
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                contentColor = MaterialTheme.colorScheme.primary,
                            ) {
                                Text(
                                    text = stringResource(MR.strings.pornhwadb_more_tags, overflowCount),
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }
            } else {
                FlowRow(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    tags.forEach { option ->
                        SceneFilterTagChip(
                            label = option.tag,
                            count = option.chapterCount,
                            selected = option.normalized in selectedTagsNormalized,
                            onClick = { onToggleTag(option.normalized) },
                        )
                    }
                    Surface(
                        modifier = Modifier
                            .clip(MaterialTheme.shapes.small)
                            .clickable { showAllTags = false },
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        contentColor = MaterialTheme.colorScheme.primary,
                    ) {
                        Text(
                            text = stringResource(MR.strings.pornhwadb_show_less),
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }

        // Active filter status line
        if (hasActiveFilter) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(
                        MR.strings.pornhwadb_filtered_chapters,
                        filteredChapterCount,
                        totalChapterCount,
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium,
                )
                TextButton(
                    onClick = onClearFilters,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier.height(28.dp),
                ) {
                    Icon(
                        imageVector = MaterialSymbols.Rounded.Close,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(MR.strings.pornhwadb_clear_filters),
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    }
}

@Composable
private fun CharacterFilterTile(
    character: PornhwaDbCharacter,
    chapterCount: Int,
    selected: Boolean,
    showImage: Boolean,
    onClick: () -> Unit,
) {
    val ringColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    Column(
        modifier = Modifier
            .width(62.dp)
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            CharacterAvatar(
                character = character,
                showImage = showImage,
                sizeDp = 46,
                modifier = Modifier
                    .border(
                        width = if (selected) 2.dp else 1.dp,
                        color = ringColor,
                        shape = CircleShape,
                    ),
            )
            if (selected) {
                Icon(
                    imageVector = MaterialSymbols.RoundedFilled.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .size(16.dp)
                        .align(Alignment.BottomEnd)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerLow),
                )
            }
        }
        Text(
            text = character.name,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = "$chapterCount",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
private fun SceneFilterTagChip(
    label: String,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val bgColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val contentColor = if (selected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        modifier = Modifier
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.small,
        color = bgColor,
        contentColor = contentColor,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (selected) {
                Icon(
                    imageVector = MaterialSymbols.Rounded.Check,
                    contentDescription = null,
                    modifier = Modifier.size(13.dp),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
            )
            Text(
                text = "$count",
                style = MaterialTheme.typography.labelSmall,
                color = contentColor.copy(alpha = 0.72f),
                maxLines = 1,
            )
        }
    }
}

/**
 * Compact overlapping circular character avatars shown on a chapter row,
 * paired with a subtle chevron to toggle inline scene details + tags.
 */
@Composable
fun PornhwaDbChapterAvatarStack(
    characters: List<PornhwaDbCharacter>,
    expanded: Boolean,
    showCharacterImages: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val visible = characters.take(MAX_INLINE_AVATARS)
    val overflow = (characters.size - MAX_INLINE_AVATARS).coerceAtLeast(0)
    val overlapStep = 14.dp
    val stackWidth = if (visible.isEmpty()) {
        0.dp
    } else {
        22.dp + overlapStep * (visible.size - 1)
    }

    Row(
        modifier = modifier
            .heightIn(min = 34.dp)
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        if (visible.isNotEmpty()) {
            Box(modifier = Modifier.width(stackWidth).height(22.dp)) {
                visible.forEachIndexed { index, character ->
                    CharacterAvatar(
                        character = character,
                        showImage = showCharacterImages,
                        sizeDp = 22,
                        compactInitials = true,
                        modifier = Modifier
                            .offset(x = overlapStep * index)
                            .border(
                                width = 1.5.dp,
                                color = MaterialTheme.colorScheme.surface,
                                shape = CircleShape,
                            ),
                    )
                }
            }
        }
        if (overflow > 0) {
            Text(
                text = "+$overflow",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        Icon(
            imageVector = if (expanded) {
                MaterialSymbols.Rounded.KeyboardArrowUp
            } else {
                MaterialSymbols.Rounded.KeyboardArrowDown
            },
            contentDescription = null,
            tint = if (expanded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
    }
}

/**
 * Inline scene breakdown shown directly beneath a chapter row when expanded
 * (either individually or via Expand all). Anti-spoiler: unread chapters hide
 * both description and tags until explicitly revealed.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PornhwaDbInlineSceneDetails(
    chapterId: Long,
    expanded: Boolean,
    scenes: List<PornhwaDbChapterScene>,
    isUnread: Boolean,
    blurUnread: Boolean,
    showCharacterImages: Boolean,
    selectedCharacterIds: Set<Long>,
    selectedTagsNormalized: Set<String>,
    onToggleCharacter: (Long) -> Unit,
    onToggleTag: (String) -> Unit,
) {
    AnimatedVisibility(
        visible = expanded && scenes.isNotEmpty(),
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
    ) {
        var revealed by remember(chapterId, isUnread, blurUnread) {
            mutableStateOf(!(isUnread && blurUnread))
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 10.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(2.dp)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!revealed) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.small)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .clickable { revealed = true }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = MaterialSymbols.RoundedFilled.Visibility,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = stringResource(MR.strings.pornhwadb_tap_to_reveal),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }

                scenes.forEach { scene ->
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        if (scenes.size > 1 || scene.chapterEnd != null) {
                            Text(
                                text = formatChapterRange(scene),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }

                        if (revealed) {
                            if (!scene.description.isNullOrBlank()) {
                                Text(
                                    text = scene.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }

                            if (scene.tags.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    scene.tags.forEach { tag ->
                                        val norm = tag.trim().lowercase()
                                        val isSelected = norm in selectedTagsNormalized
                                        Surface(
                                            modifier = Modifier
                                                .clip(MaterialTheme.shapes.extraSmall)
                                                .clickable { onToggleTag(norm) },
                                            shape = MaterialTheme.shapes.extraSmall,
                                            color = if (isSelected) {
                                                MaterialTheme.colorScheme.primaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.surfaceContainerHigh
                                            },
                                        ) {
                                            Text(
                                                text = tag,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (isSelected) {
                                                    MaterialTheme.colorScheme.onPrimaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (scene.characters.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                scene.characters.forEach { character ->
                                    val isSelected = character.id in selectedCharacterIds
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .clip(MaterialTheme.shapes.small)
                                            .background(
                                                if (isSelected) {
                                                    MaterialTheme.colorScheme.primaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.surfaceContainer
                                                },
                                            )
                                            .clickable { onToggleCharacter(character.id) }
                                            .padding(horizontal = 6.dp, vertical = 3.dp),
                                    ) {
                                        CharacterAvatar(
                                            character = character,
                                            showImage = showCharacterImages,
                                            sizeDp = 18,
                                            compactInitials = true,
                                        )
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text(
                                            text = character.name,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isSelected) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PornhwaDbEmptyFilteredChapters(
    onClearFilters: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(MR.strings.pornhwadb_no_matching_chapters),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        FilledTonalButton(onClick = onClearFilters) {
            Text(text = stringResource(MR.strings.pornhwadb_clear_filters))
        }
    }
}

@Composable
fun PornhwaDbCharactersSheet(
    seriesTitle: String,
    characters: List<PornhwaDbCharacter>,
    selectedCharacterIds: Set<Long>,
    showCharacterImages: Boolean,
    isLoading: Boolean,
    isReaderOnly: Boolean,
    isCatalogueOnly: Boolean,
    errorMessage: String?,
    onSelectCharacter: (Long) -> Unit,
    onRefresh: () -> Unit,
    onDismissRequest: () -> Unit,
) {
    AdaptiveSheet(onDismissRequest = onDismissRequest) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 580.dp)
                .windowInsetsPadding(WindowInsets.systemBars)
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${stringResource(MR.strings.pornhwadb_characters)} · $seriesTitle",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .padding(horizontal = 12.dp)
                            .size(18.dp),
                        strokeWidth = 2.dp,
                    )
                } else {
                    IconButton(onClick = onRefresh) {
                        Icon(
                            imageVector = MaterialSymbols.Rounded.Refresh,
                            contentDescription = stringResource(MR.strings.action_update_library),
                        )
                    }
                }
            }

            if (isCatalogueOnly) {
                Text(
                    text = stringResource(MR.strings.pornhwadb_catalogue_only_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            when {
                isReaderOnly -> EmptyInfo(stringResource(MR.strings.pornhwadb_reader_only))
                errorMessage != null && characters.isEmpty() -> EmptyInfo(errorMessage)
                isLoading && characters.isEmpty() -> LoadingBox()
                characters.isEmpty() -> EmptyInfo(stringResource(MR.strings.pornhwadb_no_characters))
                else -> {
                    val mainChars =
                        remember(characters) { characters.filter { it.role.equals("Main", ignoreCase = true) } }
                    val supportingChars = remember(characters) {
                        characters.filter { it.role.equals("Supporting", ignoreCase = true) }
                    }
                    val otherChars = remember(characters) {
                        characters.filter {
                            !it.role.equals("Main", ignoreCase = true) &&
                                !it.role.equals("Supporting", ignoreCase = true)
                        }
                    }

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false),
                        contentPadding = PaddingValues(vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (mainChars.isNotEmpty()) {
                            item(key = "header-main") {
                                RoleHeader(stringResource(MR.strings.pornhwadb_cast_role_main))
                            }
                            items(mainChars, key = { "char-${it.id}" }) { character ->
                                CharacterRow(
                                    character = character,
                                    selected = character.id in selectedCharacterIds,
                                    showImage = showCharacterImages,
                                    onClick = {
                                        onSelectCharacter(character.id)
                                        onDismissRequest()
                                    },
                                )
                            }
                        }
                        if (supportingChars.isNotEmpty()) {
                            item(key = "header-supporting") {
                                RoleHeader(stringResource(MR.strings.pornhwadb_cast_role_supporting))
                            }
                            items(supportingChars, key = { "char-${it.id}" }) { character ->
                                CharacterRow(
                                    character = character,
                                    selected = character.id in selectedCharacterIds,
                                    showImage = showCharacterImages,
                                    onClick = {
                                        onSelectCharacter(character.id)
                                        onDismissRequest()
                                    },
                                )
                            }
                        }
                        if (otherChars.isNotEmpty()) {
                            item(key = "header-other") {
                                RoleHeader(stringResource(MR.strings.pornhwadb_cast_role_other))
                            }
                            items(otherChars, key = { "char-${it.id}" }) { character ->
                                CharacterRow(
                                    character = character,
                                    selected = character.id in selectedCharacterIds,
                                    showImage = showCharacterImages,
                                    onClick = {
                                        onSelectCharacter(character.id)
                                        onDismissRequest()
                                    },
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider()
            AttributionFooter()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CharacterRow(
    character: PornhwaDbCharacter,
    selected: Boolean,
    showImage: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .background(
                if (selected) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                },
            )
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CharacterAvatar(
            character = character,
            showImage = showImage,
            sizeDp = 44,
        )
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
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (selected) {
                    Icon(
                        imageVector = MaterialSymbols.RoundedFilled.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            if (character.alternativeNames.isNotEmpty()) {
                Text(
                    text = character.alternativeNames.joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (!character.description.isNullOrBlank()) {
                Text(
                    text = character.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            if (character.tags.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    character.tags.forEach { tag ->
                        Surface(
                            shape = MaterialTheme.shapes.extraSmall,
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        ) {
                            Text(
                                text = tag,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
private fun CharacterAvatar(
    character: PornhwaDbCharacter,
    showImage: Boolean,
    sizeDp: Int,
    modifier: Modifier = Modifier,
    compactInitials: Boolean = false,
) {
    val containerColor = when {
        character.role.equals("Main", ignoreCase = true) -> MaterialTheme.colorScheme.primaryContainer
        character.role.equals("Supporting", ignoreCase = true) -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val contentColor = when {
        character.role.equals("Main", ignoreCase = true) -> MaterialTheme.colorScheme.onPrimaryContainer
        character.role.equals("Supporting", ignoreCase = true) -> MaterialTheme.colorScheme.onSecondaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val avatarModifier = modifier
        .size(sizeDp.dp)
        .clip(CircleShape)
        .background(containerColor)

    if (showImage && !character.image.isNullOrBlank()) {
        AsyncImage(
            model = character.image,
            contentDescription = character.name,
            contentScale = ContentScale.Crop,
            modifier = avatarModifier,
        )
    } else {
        val initials = character.name.trim()
            .split(Regex("\\s+"))
            .take(if (compactInitials) 1 else 2)
            .mapNotNull { it.firstOrNull()?.uppercaseChar() }
            .joinToString("")
            .ifEmpty { "?" }
        Box(
            modifier = avatarModifier,
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = initials,
                style = if (sizeDp <= 24) {
                    MaterialTheme.typography.labelSmall
                } else {
                    MaterialTheme.typography.titleSmall
                },
                color = contentColor,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun RoleHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
    )
}

@Composable
private fun LoadingBox() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 32.dp),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator()
    }
}

@Composable
private fun EmptyInfo(message: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 28.dp, horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun PornhwaDbReaderSceneSheet(
    chapterId: Long,
    chapterTitle: String,
    scenes: List<PornhwaDbChapterScene>,
    showCharacterImages: Boolean,
    isLoading: Boolean,
    isReaderOnly: Boolean,
    errorMessage: String?,
    onRefresh: () -> Unit,
    onDismissRequest: () -> Unit,
) {
    AdaptiveSheet(onDismissRequest = onDismissRequest) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .windowInsetsPadding(WindowInsets.systemBars)
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${stringResource(MR.strings.pornhwadb_scene_info)} · $chapterTitle",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .padding(horizontal = 12.dp)
                            .size(18.dp),
                        strokeWidth = 2.dp,
                    )
                } else {
                    IconButton(onClick = onRefresh) {
                        Icon(
                            imageVector = MaterialSymbols.Rounded.Refresh,
                            contentDescription = stringResource(MR.strings.action_update_library),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            when {
                isReaderOnly -> EmptyInfo(stringResource(MR.strings.pornhwadb_reader_only))
                errorMessage != null && scenes.isEmpty() -> EmptyInfo(errorMessage)
                isLoading && scenes.isEmpty() -> LoadingBox()
                scenes.isEmpty() -> EmptyInfo(stringResource(MR.strings.pornhwadb_no_scenes))
                else -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false),
                    ) {
                        item(key = "reader-scene-details") {
                            PornhwaDbInlineSceneDetails(
                                chapterId = chapterId,
                                expanded = true,
                                scenes = scenes,
                                isUnread = false,
                                blurUnread = false,
                                showCharacterImages = showCharacterImages,
                                selectedCharacterIds = emptySet(),
                                selectedTagsNormalized = emptySet(),
                                onToggleCharacter = {},
                                onToggleTag = {},
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider()
            AttributionFooter()
        }
    }
}

@Composable
internal fun AttributionFooter() {
    val context = LocalContext.current
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        TextButton(onClick = { context.openInBrowser(PornhwaDbApi.WEB_BASE_URL) }) {
            Text(
                text = stringResource(MR.strings.pornhwadb_attribution),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
