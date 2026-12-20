package com.mangareminder.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.mangareminder.BuildConfig
import com.mangareminder.R
import com.mangareminder.update.UpdateInfo
import com.mangareminder.update.UpdateState

/** Dialogue unique qui suit toutes les étapes de la mise à jour. */
@Composable
fun UpdateDialog(
    state: UpdateState,
    onInstall: (UpdateInfo) -> Unit,
    onOpenPermission: (UpdateInfo) -> Unit,
    onOpenInBrowser: (UpdateInfo) -> Unit,
    onDismiss: () -> Unit,
    autoCheck: Boolean = true,
    onAutoCheck: (Boolean) -> Unit = {},
) {
    val busy = state is UpdateState.Downloading || state is UpdateState.Installing
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        properties = DialogProperties(dismissOnClickOutside = !busy),
        title = {
            Text(
                stringResource(
                    when (state) {
                        is UpdateState.Available, is UpdateState.NeedsPermission -> R.string.update_available
                        is UpdateState.Failed -> R.string.update_failed_title
                        else -> R.string.update_title
                    },
                ),
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (state) {
                    UpdateState.Idle, UpdateState.Checking -> Column {
                        Text(stringResource(R.string.update_checking))
                        CircularProgressIndicator(Modifier.padding(top = 16.dp))
                    }

                    UpdateState.UpToDate -> Text(stringResource(R.string.update_up_to_date, BuildConfig.VERSION_NAME))

                    is UpdateState.Available -> ReleaseDetails(state.info)

                    is UpdateState.NeedsPermission -> Text(
                        stringResource(R.string.update_permission, state.info.versionName),
                    )

                    is UpdateState.Downloading -> Column {
                        Text(stringResource(R.string.update_downloading, state.info.versionName))
                        LinearProgressIndicator(
                            progress = { state.progress.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                        )
                    }

                    is UpdateState.Installing -> Busy(stringResource(R.string.update_installing))

                    is UpdateState.Failed -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(state.message.text())
                        if (state.info != null) Text(stringResource(R.string.update_browser_hint))
                    }
                }
                if (state == UpdateState.UpToDate || state is UpdateState.Available) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .toggleable(value = autoCheck, role = Role.Switch, onValueChange = onAutoCheck),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            stringResource(R.string.update_auto_check),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(checked = autoCheck, onCheckedChange = null)
                    }
                }
            }
        },
        confirmButton = {
            when (state) {
                is UpdateState.Available -> TextButton(onClick = {
                    onInstall(state.info)
                }) { Text(stringResource(R.string.action_update)) }

                is UpdateState.NeedsPermission ->
                    TextButton(onClick = {
                        onOpenPermission(state.info)
                    }) { Text(stringResource(R.string.action_open_settings)) }

                is UpdateState.Downloading -> TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.action_cancel))
                }

                is UpdateState.Installing -> {}

                is UpdateState.Failed if state.info != null ->
                    TextButton(onClick = {
                        onOpenInBrowser(state.info)
                    }) { Text(stringResource(R.string.action_download)) }

                else -> TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_ok)) }
            }
        },
        dismissButton = {
            when {
                state is UpdateState.Available || state is UpdateState.NeedsPermission ->
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_later)) }

                state is UpdateState.Failed && state.info != null ->
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) }
            }
        },
    )
}

@Composable
private fun ReleaseDetails(info: UpdateInfo) {
    Column(
        Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.update_versions, info.versionName, BuildConfig.VERSION_NAME))
        Text(stringResource(R.string.update_how_to))
        if (info.notes.isNotBlank()) {
            Text(
                info.notes,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        // Pour vérifier le fichier téléchargé (sélectionnable, pour le copier).
        Column {
            Text(stringResource(R.string.update_sha256), style = MaterialTheme.typography.labelMedium)
            SelectionContainer {
                Text(info.sha256, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
            }
        }
    }
}

@Composable
private fun Busy(message: String) {
    Column {
        Text(message)
        CircularProgressIndicator(Modifier.padding(top = 16.dp))
    }
}
