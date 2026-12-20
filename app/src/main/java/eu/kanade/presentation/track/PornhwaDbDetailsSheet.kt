package eu.kanade.presentation.track

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.data.track.pornhwadb.PornhwaDbApi
import eu.kanade.tachiyomi.util.system.openInBrowser
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.automirroredrounded.ArrowBack
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PornhwaDbDetailsSheetContent(
    title: String,
    isLoading: Boolean,
    isSaving: Boolean,
    canWrite: Boolean,
    hasLibraryRead: Boolean,
    errorMessage: String?,
    favorited: Boolean,
    priority: Int?,
    notes: String,
    timesCompleted: Int,
    onBack: () -> Unit,
    onToggleFavorite: (Boolean) -> Unit,
    onPriorityChange: (Int?) -> Unit,
    onNotesChange: (String) -> Unit,
    onSaveExtras: () -> Unit,
    onMarkCompleted: () -> Unit,
    onRetry: () -> Unit,
) {
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .windowInsetsPadding(WindowInsets.systemBars)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = MaterialSymbols.AutoMirroredRounded.ArrowBack,
                    contentDescription = stringResource(MR.strings.action_bar_up_description),
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            if (isLoading || isSaving) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                )
            }
        }

        when {
            !hasLibraryRead -> {
                Text(
                    text = stringResource(MR.strings.pornhwadb_requires_library_scope),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            errorMessage != null && !isLoading -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onRetry) {
                        Text(stringResource(MR.strings.pornhwadb_retry))
                    }
                }
            }
            isLoading -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            }
            else -> {
                // Favorite toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(MR.strings.pornhwadb_favorite),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Switch(
                        checked = favorited,
                        onCheckedChange = onToggleFavorite,
                        enabled = canWrite && !isSaving,
                    )
                }

                // Times completed + Mark completed action
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(MR.strings.pornhwadb_times_completed, timesCompleted),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FilledTonalButton(
                        onClick = onMarkCompleted,
                        enabled = canWrite && !isSaving,
                    ) {
                        Text(stringResource(MR.strings.pornhwadb_mark_completed))
                    }
                }

                // Priority selector (None, 1..5)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(MR.strings.pornhwadb_priority),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        FilterChip(
                            selected = priority == null,
                            onClick = { onPriorityChange(null) },
                            enabled = canWrite && !isSaving,
                            label = { Text(stringResource(MR.strings.pornhwadb_priority_none)) },
                        )
                        (1..5).forEach { value ->
                            FilterChip(
                                selected = priority == value,
                                onClick = { onPriorityChange(value) },
                                enabled = canWrite && !isSaving,
                                label = { Text("$value") },
                            )
                        }
                    }
                }

                // Personal notes (max 2000 chars)
                OutlinedTextField(
                    value = notes,
                    onValueChange = { if (it.length <= 2000) onNotesChange(it) },
                    label = { Text(stringResource(MR.strings.pornhwadb_notes)) },
                    enabled = canWrite && !isSaving,
                    minLines = 3,
                    maxLines = 6,
                    supportingText = { Text("${notes.length}/2000") },
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = onBack,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(stringResource(MR.strings.action_cancel))
                    }
                    Button(
                        onClick = onSaveExtras,
                        enabled = canWrite && !isSaving,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(stringResource(MR.strings.action_save))
                    }
                }

                if (!canWrite) {
                    Text(
                        text = stringResource(MR.strings.pornhwadb_requires_library_scope),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))
        HorizontalDivider()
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
}
