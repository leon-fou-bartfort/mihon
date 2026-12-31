package eu.kanade.tachiyomi.ui.browse.pornhwadb

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.components.AdaptiveSheet
import eu.kanade.tachiyomi.data.track.pornhwadb.containsIgnoreCase
import eu.kanade.tachiyomi.data.track.pornhwadb.dto.PornhwaDbSceneFilter
import eu.kanade.tachiyomi.data.track.pornhwadb.dto.PornhwaDbSeriesFilter
import eu.kanade.tachiyomi.data.track.pornhwadb.dto.PornhwaDbTagOption
import eu.kanade.tachiyomi.data.track.pornhwadb.removeIgnoreCase
import eu.kanade.tachiyomi.data.track.pornhwadb.toggleIgnoreCase
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource

private val STATUS_OPTIONS = listOf("On Going", "Completed", "Hiatus")
private val MIN_RATING_OPTIONS = listOf(null, 2.0, 3.0, 3.5, 4.0, 4.5)
private val MIN_CHAPTERS_OPTIONS = listOf(null, 10, 25, 50, 100)
private const val MAX_VISIBLE_TAGS = 60

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PornhwaDbSeriesFilterSheet(
    initialFilter: PornhwaDbSeriesFilter,
    availableTags: List<PornhwaDbTagOption>,
    availableCharacterTags: List<PornhwaDbTagOption>,
    isLoadingTags: Boolean,
    onApply: (PornhwaDbSeriesFilter) -> Unit,
    onDismiss: () -> Unit,
) {
    var draft by remember(initialFilter) { mutableStateOf(initialFilter) }
    var tagSearch by remember { mutableStateOf("") }
    var charTagSearch by remember { mutableStateOf("") }
    var yearFromText by remember(initialFilter) {
        mutableStateOf(initialFilter.yearFrom?.toString().orEmpty())
    }
    var yearToText by remember(initialFilter) {
        mutableStateOf(initialFilter.yearTo?.toString().orEmpty())
    }

    val seriesSortOptions = listOf(
        "average_rating" to stringResource(MR.strings.pornhwadb_sort_rating),
        "total_ratings" to stringResource(MR.strings.pornhwadb_sort_most_rated),
        "chapter_count" to stringResource(MR.strings.pornhwadb_sort_chapters),
        "updated_at" to stringResource(MR.strings.pornhwadb_sort_updated),
        "created_at" to stringResource(MR.strings.pornhwadb_sort_newest_added),
        "release_year" to stringResource(MR.strings.pornhwadb_sort_release_year),
        "title" to stringResource(MR.strings.pornhwadb_sort_title),
    )
    val orientationOptions = listOf(
        null to stringResource(MR.strings.pornhwadb_any),
        "none" to stringResource(MR.strings.pornhwadb_standard),
        "yaoi" to stringResource(MR.strings.pornhwadb_yaoi),
        "yuri" to stringResource(MR.strings.pornhwadb_yuri),
    )
    val anyLabel = stringResource(MR.strings.pornhwadb_any)

    AdaptiveSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 640.dp)
                .windowInsetsPadding(WindowInsets.systemBars)
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            SheetHeader(
                title = stringResource(MR.strings.pornhwadb_filters),
                onReset = {
                    draft = PornhwaDbSeriesFilter()
                    yearFromText = ""
                    yearToText = ""
                    tagSearch = ""
                    charTagSearch = ""
                },
            )

            HorizontalDivider()

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                SectionTitle(stringResource(MR.strings.pornhwadb_sort_by))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    seriesSortOptions.forEach { (key, label) ->
                        FilterChip(
                            selected = draft.sort == key,
                            onClick = {
                                val nextOrder = if (draft.sort == key) {
                                    if (draft.order == "desc") "asc" else "desc"
                                } else if (key == "title") {
                                    "asc"
                                } else {
                                    "desc"
                                }
                                draft = draft.copy(sort = key, order = nextOrder)
                            },
                            label = {
                                val arrow = if (draft.sort == key) {
                                    if (draft.order == "asc") " ↑" else " ↓"
                                } else {
                                    ""
                                }
                                Text("$label$arrow")
                            },
                        )
                    }
                }

                SectionTitle(stringResource(MR.strings.pornhwadb_status))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    STATUS_OPTIONS.forEach { status ->
                        val selected = draft.statuses.containsIgnoreCase(status)
                        FilterChip(
                            selected = selected,
                            onClick = { draft = draft.copy(statuses = draft.statuses.toggleIgnoreCase(status)) },
                            label = { Text(status) },
                        )
                    }
                }

                SectionTitle(stringResource(MR.strings.pornhwadb_orientation))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    orientationOptions.forEach { (value, label) ->
                        FilterChip(
                            selected = draft.orientation == value,
                            onClick = { draft = draft.copy(orientation = value) },
                            label = { Text(label) },
                        )
                    }
                }

                SectionTitle(stringResource(MR.strings.pornhwadb_min_rating))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MIN_RATING_OPTIONS.forEach { rating ->
                        FilterChip(
                            selected = draft.minRating == rating,
                            onClick = { draft = draft.copy(minRating = rating) },
                            label = { Text(rating?.let { "★ $it+" } ?: anyLabel) },
                        )
                    }
                }

                SectionTitle(stringResource(MR.strings.pornhwadb_min_chapters))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MIN_CHAPTERS_OPTIONS.forEach { count ->
                        FilterChip(
                            selected = draft.minChapters == count,
                            onClick = { draft = draft.copy(minChapters = count) },
                            label = { Text(count?.let { "$it+" } ?: anyLabel) },
                        )
                    }
                }

                SectionTitle(stringResource(MR.strings.pornhwadb_release_year))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = yearFromText,
                        onValueChange = { yearFromText = it.filter(Char::isDigit).take(4) },
                        label = { Text(stringResource(MR.strings.pornhwadb_from)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = yearToText,
                        onValueChange = { yearToText = it.filter(Char::isDigit).take(4) },
                        label = { Text(stringResource(MR.strings.pornhwadb_to)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                }

                SectionTitle(stringResource(MR.strings.pornhwadb_character_tags))
                MatchModeRow(
                    mode = draft.characterTagMode,
                    onSelectMode = { draft = draft.copy(characterTagMode = it) },
                )
                SelectableTagPicker(
                    searchQuery = charTagSearch,
                    onSearchQueryChange = { charTagSearch = it },
                    availableTags = availableCharacterTags,
                    selectedTags = draft.characterTags,
                    isLoading = isLoadingTags,
                    onToggleTag = { tag ->
                        draft = draft.copy(characterTags = draft.characterTags.toggleIgnoreCase(tag))
                    },
                )

                SectionTitle(stringResource(MR.strings.pornhwadb_series_tags))
                MatchModeRow(
                    mode = draft.tagMode,
                    onSelectMode = { draft = draft.copy(tagMode = it) },
                )
                OutlinedTextField(
                    value = tagSearch,
                    onValueChange = { tagSearch = it },
                    placeholder = { Text(stringResource(MR.strings.pornhwadb_filter_tags_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                if (isLoadingTags && availableTags.isEmpty()) {
                    Text(
                        text = stringResource(MR.strings.pornhwadb_tags_loading),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    val rawQuery = tagSearch.trim()
                    val query = rawQuery.lowercase()
                    val (displayTags, totalMatching) = remember(
                        availableTags,
                        query,
                        draft.includedTags,
                        draft.excludedTags,
                    ) {
                        val merged = mergeTagOptionsWithSelected(
                            availableTags = availableTags,
                            selectedTags = draft.includedTags + draft.excludedTags,
                        )
                        val matching = merged.filter {
                            query.isEmpty() || it.name.lowercase().contains(query) ||
                                draft.includedTags.containsIgnoreCase(it.name) ||
                                draft.excludedTags.containsIgnoreCase(it.name)
                        }
                        matching.take(MAX_VISIBLE_TAGS) to matching.size
                    }
                    val hasExactMatch = rawQuery.isNotEmpty() && (
                        availableTags.any { it.name.equals(rawQuery, ignoreCase = true) } ||
                            draft.includedTags.containsIgnoreCase(rawQuery) ||
                            draft.excludedTags.containsIgnoreCase(rawQuery)
                        )
                    if (totalMatching > displayTags.size) {
                        Text(
                            text = stringResource(
                                MR.strings.pornhwadb_showing_tags_count,
                                displayTags.size,
                                totalMatching,
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (rawQuery.isNotEmpty() && !hasExactMatch) {
                            FilterChip(
                                selected = false,
                                onClick = {
                                    draft = draft.copy(
                                        includedTags = draft.includedTags.removeIgnoreCase(rawQuery) + rawQuery,
                                    )
                                    tagSearch = ""
                                },
                                label = { Text(stringResource(MR.strings.pornhwadb_add_custom_tag, rawQuery)) },
                            )
                        }
                        displayTags.forEach { option ->
                            val included = draft.includedTags.containsIgnoreCase(option.name)
                            val excluded = draft.excludedTags.containsIgnoreCase(option.name)
                            FilterChip(
                                selected = included || excluded,
                                onClick = {
                                    draft = when {
                                        included -> draft.copy(
                                            includedTags = draft.includedTags.removeIgnoreCase(option.name),
                                            excludedTags =
                                            draft.excludedTags.removeIgnoreCase(option.name) + option.name,
                                        )
                                        excluded -> draft.copy(
                                            excludedTags = draft.excludedTags.removeIgnoreCase(option.name),
                                        )
                                        else -> draft.copy(
                                            includedTags =
                                            draft.includedTags.removeIgnoreCase(option.name) + option.name,
                                        )
                                    }
                                },
                                colors = if (excluded) {
                                    FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.errorContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onErrorContainer,
                                    )
                                } else {
                                    FilterChipDefaults.filterChipColors()
                                },
                                label = {
                                    val prefix = when {
                                        included -> "+ "
                                        excluded -> "− "
                                        else -> ""
                                    }
                                    val countSuffix = option.count?.let { " ($it)" }.orEmpty()
                                    Text("$prefix${option.name}$countSuffix")
                                },
                            )
                        }
                    }
                }
            }

            HorizontalDivider()
            Spacer(modifier = Modifier.height(10.dp))
            SheetFooter(
                onDismiss = onDismiss,
                onApply = {
                    val rawFrom = yearFromText.toIntOrNull()?.takeIf { it in 1000..9999 }
                    val rawTo = yearToText.toIntOrNull()?.takeIf { it in 1000..9999 }
                    val (yearFrom, yearTo) = if (rawFrom != null && rawTo != null && rawFrom > rawTo) {
                        rawTo to rawFrom
                    } else {
                        rawFrom to rawTo
                    }
                    onApply(
                        draft.copy(
                            yearFrom = yearFrom,
                            yearTo = yearTo,
                        ),
                    )
                },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PornhwaDbSceneFilterSheet(
    initialFilter: PornhwaDbSceneFilter,
    availableTags: List<PornhwaDbTagOption>,
    availableCharacterTags: List<PornhwaDbTagOption>,
    isLoadingTags: Boolean,
    isLoadingCharacterTags: Boolean,
    onApply: (PornhwaDbSceneFilter) -> Unit,
    onDismiss: () -> Unit,
) {
    var draft by remember(initialFilter) { mutableStateOf(initialFilter) }
    var tagSearch by remember { mutableStateOf("") }
    var charTagSearch by remember { mutableStateOf("") }

    val sceneSortOptions = listOf(
        "default" to stringResource(MR.strings.pornhwadb_sort_default),
        "tag-matches" to stringResource(MR.strings.pornhwadb_sort_tag_matches),
        "release-newest" to stringResource(MR.strings.pornhwadb_sort_release_newest),
        "release-oldest" to stringResource(MR.strings.pornhwadb_sort_release_oldest),
        "added-newest" to stringResource(MR.strings.pornhwadb_sort_added_newest),
        "added-oldest" to stringResource(MR.strings.pornhwadb_sort_added_oldest),
    )
    val anyLabel = stringResource(MR.strings.pornhwadb_any)

    AdaptiveSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 640.dp)
                .windowInsetsPadding(WindowInsets.systemBars)
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            SheetHeader(
                title = stringResource(MR.strings.pornhwadb_filters),
                onReset = {
                    draft = PornhwaDbSceneFilter()
                    tagSearch = ""
                    charTagSearch = ""
                },
            )
            HorizontalDivider()

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                SectionTitle(stringResource(MR.strings.pornhwadb_sort_by))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    sceneSortOptions.forEach { (key, label) ->
                        FilterChip(
                            selected = draft.sort == key,
                            onClick = { draft = draft.copy(sort = key) },
                            label = { Text(label) },
                        )
                    }
                }

                SectionTitle(stringResource(MR.strings.pornhwadb_status))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    STATUS_OPTIONS.forEach { status ->
                        val selected = draft.statuses.containsIgnoreCase(status)
                        FilterChip(
                            selected = selected,
                            onClick = { draft = draft.copy(statuses = draft.statuses.toggleIgnoreCase(status)) },
                            label = { Text(status) },
                        )
                    }
                }

                SectionTitle(stringResource(MR.strings.pornhwadb_min_rating))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MIN_RATING_OPTIONS.forEach { rating ->
                        FilterChip(
                            selected = draft.minRating == rating,
                            onClick = { draft = draft.copy(minRating = rating) },
                            label = { Text(rating?.let { "★ $it+" } ?: anyLabel) },
                        )
                    }
                }

                SectionTitle(stringResource(MR.strings.pornhwadb_character_tags))
                SelectableTagPicker(
                    searchQuery = charTagSearch,
                    onSearchQueryChange = { charTagSearch = it },
                    availableTags = availableCharacterTags,
                    selectedTags = draft.characterTags,
                    isLoading = isLoadingCharacterTags,
                    onToggleTag = { tag ->
                        draft = draft.copy(characterTags = draft.characterTags.toggleIgnoreCase(tag))
                    },
                )

                SectionTitle(stringResource(MR.strings.pornhwadb_scene_tags))
                MatchModeRow(
                    mode = draft.tagMode,
                    onSelectMode = { draft = draft.copy(tagMode = it) },
                )
                SelectableTagPicker(
                    searchQuery = tagSearch,
                    onSearchQueryChange = { tagSearch = it },
                    availableTags = availableTags,
                    selectedTags = draft.tags,
                    isLoading = isLoadingTags,
                    onToggleTag = { tag ->
                        draft = draft.copy(tags = draft.tags.toggleIgnoreCase(tag))
                    },
                )
            }

            HorizontalDivider()
            Spacer(modifier = Modifier.height(10.dp))
            SheetFooter(
                onDismiss = onDismiss,
                onApply = { onApply(draft) },
            )
        }
    }
}

@Composable
fun PornhwaDbCharacterTagsSheet(
    initialTags: Set<String>,
    availableTags: List<PornhwaDbTagOption>,
    isLoadingTags: Boolean,
    onApply: (Set<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    var draft by remember(initialTags) { mutableStateOf(initialTags) }
    var search by remember { mutableStateOf("") }

    AdaptiveSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .windowInsetsPadding(WindowInsets.systemBars)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SheetHeader(
                title = stringResource(MR.strings.pornhwadb_character_tags),
                onReset = {
                    draft = emptySet()
                    search = ""
                },
            )
            HorizontalDivider()
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SelectableTagPicker(
                    searchQuery = search,
                    onSearchQueryChange = { search = it },
                    availableTags = availableTags,
                    selectedTags = draft,
                    isLoading = isLoadingTags,
                    onToggleTag = { tag -> draft = draft.toggleIgnoreCase(tag) },
                )
            }
            HorizontalDivider()
            SheetFooter(
                onDismiss = onDismiss,
                onApply = { onApply(draft) },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SelectableTagPicker(
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    availableTags: List<PornhwaDbTagOption>,
    selectedTags: Set<String>,
    isLoading: Boolean,
    onToggleTag: (String) -> Unit,
) {
    OutlinedTextField(
        value = searchQuery,
        onValueChange = onSearchQueryChange,
        placeholder = { Text(stringResource(MR.strings.pornhwadb_filter_tags_hint)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )

    if (isLoading && availableTags.isEmpty()) {
        Text(
            text = stringResource(MR.strings.pornhwadb_tags_loading),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }

    val query = searchQuery.trim()
    val queryLower = query.lowercase()
    val (displayTags, totalMatching) = remember(availableTags, queryLower, selectedTags) {
        val merged = mergeTagOptionsWithSelected(availableTags, selectedTags)
        val matching = merged.filter {
            queryLower.isEmpty() ||
                it.name.lowercase().contains(queryLower) ||
                selectedTags.containsIgnoreCase(it.name)
        }
        matching.take(MAX_VISIBLE_TAGS) to matching.size
    }

    val hasExactMatch = query.isNotEmpty() && (
        availableTags.any { it.name.equals(query, ignoreCase = true) } ||
            selectedTags.containsIgnoreCase(query)
        )

    if (totalMatching > displayTags.size) {
        Text(
            text = stringResource(
                MR.strings.pornhwadb_showing_tags_count,
                displayTags.size,
                totalMatching,
            ),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (query.isNotEmpty() && !hasExactMatch) {
            FilterChip(
                selected = false,
                onClick = {
                    onToggleTag(query)
                    onSearchQueryChange("")
                },
                label = { Text(stringResource(MR.strings.pornhwadb_add_custom_tag, query)) },
            )
        }
        displayTags.forEach { option ->
            val selected = selectedTags.containsIgnoreCase(option.name)
            FilterChip(
                selected = selected,
                onClick = { onToggleTag(option.name) },
                label = {
                    val countSuffix = option.count?.let { " ($it)" }.orEmpty()
                    Text("${option.name}$countSuffix")
                },
            )
        }
    }
}

/**
 * Merges canonical [availableTags] (preserving display casing and counts) with any
 * selected tags not present in [availableTags], putting selected tags first.
 */
private fun mergeTagOptionsWithSelected(
    availableTags: List<PornhwaDbTagOption>,
    selectedTags: Set<String>,
): List<PornhwaDbTagOption> {
    val byLower = LinkedHashMap<String, PornhwaDbTagOption>()
    availableTags.forEach { byLower[it.name.lowercase()] = it }

    val ordered = mutableListOf<PornhwaDbTagOption>()
    val seen = HashSet<String>()
    for (tag in selectedTags) {
        val key = tag.lowercase()
        if (seen.add(key)) {
            ordered.add(byLower[key] ?: PornhwaDbTagOption(name = tag))
        }
    }
    for (option in availableTags) {
        if (seen.add(option.name.lowercase())) {
            ordered.add(option)
        }
    }
    return ordered
}

@Composable
private fun SheetHeader(
    title: String,
    onReset: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onReset) {
            Text(stringResource(MR.strings.pornhwadb_reset))
        }
    }
}

@Composable
private fun SheetFooter(
    onDismiss: () -> Unit,
    onApply: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
    ) {
        OutlinedButton(onClick = onDismiss) {
            Text(stringResource(MR.strings.action_cancel))
        }
        Spacer(modifier = Modifier.width(8.dp))
        Button(onClick = onApply) {
            Text(stringResource(MR.strings.pornhwadb_apply))
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurface,
    )
}

@Composable
private fun MatchModeRow(
    mode: String,
    onSelectMode: (String) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        FilterChip(
            selected = mode == "all",
            onClick = { onSelectMode("all") },
            label = { Text(stringResource(MR.strings.pornhwadb_match_all)) },
        )
        FilterChip(
            selected = mode == "any",
            onClick = { onSelectMode("any") },
            label = { Text(stringResource(MR.strings.pornhwadb_match_any)) },
        )
    }
}
