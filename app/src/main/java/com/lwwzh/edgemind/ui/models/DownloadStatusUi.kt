package com.lwwzh.edgemind.ui.models

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.lwwzh.edgemind.R
import com.lwwzh.edgemind.core.models.DownloadState
import com.lwwzh.edgemind.ui.formatBytes

/**
 * The one Idle/Running/Failed download block shared by every card and by the
 * projector section (issue #8 — replaces the triplicated card blocks).
 * Idle renders nothing: callers show their primary Download button instead.
 * Cancel uses the default 48 dp [IconButton] target with a model-named
 * [cancelContentDescription].
 */
@Composable
fun DownloadStatusUi(
    state: DownloadState,
    retryLabel: String,
    cancelContentDescription: String,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (state) {
        is DownloadState.Running -> Column(modifier = modifier) {
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { state.fraction },
                modifier = Modifier.fillMaxWidth(),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(
                        R.string.models_download_progress,
                        formatBytes(state.downloadedBytes),
                        formatBytes(state.totalBytes),
                        (state.fraction * 100).toInt(),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onCancel) {
                    Icon(Icons.Filled.Stop, contentDescription = cancelContentDescription)
                }
            }
        }
        is DownloadState.Failed -> Column(modifier = modifier) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = state.message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onRetry) {
                Icon(Icons.Filled.CloudDownload, contentDescription = null)
                Spacer(Modifier.size(8.dp))
                Text(retryLabel)
            }
        }
        DownloadState.Idle -> Unit
    }
}

/**
 * Pinned summary of running/failed downloads shown above the list so work is
 * never lost by scrolling/filtering away. Tapping a row reveals its entry
 * (the caller clears filters and switches kind/segment as needed).
 */
@Composable
fun ActiveDownloadsBar(
    items: List<ActiveDownloadUi>,
    onCancel: (String) -> Unit,
    onReveal: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                stringResource(R.string.models_active_downloads_title),
                style = MaterialTheme.typography.titleSmall,
            )
            items.forEach { item ->
                val state = item.state
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onReveal(item.entryKey) }
                        .padding(vertical = 4.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (item.isProjector) {
                                stringResource(R.string.models_projector_section_title) + " · " + item.title
                            } else {
                                item.title
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                        )
                        when (state) {
                            is DownloadState.Running -> Text(
                                text = stringResource(
                                    R.string.models_download_progress,
                                    formatBytes(state.downloadedBytes),
                                    formatBytes(state.totalBytes),
                                    (state.fraction * 100).toInt(),
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            is DownloadState.Failed -> Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                maxLines = 1,
                            )
                            DownloadState.Idle -> Unit
                        }
                    }
                    if (state is DownloadState.Running) {
                        IconButton(onClick = { onCancel(item.cancelKey) }) {
                            Icon(
                                Icons.Filled.Stop,
                                contentDescription = stringResource(
                                    if (item.isProjector) R.string.models_cancel_projector_for_cd
                                    else R.string.models_cancel_download_for_cd,
                                    item.title,
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}
