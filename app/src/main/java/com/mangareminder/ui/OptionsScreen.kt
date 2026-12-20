package com.mangareminder.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mangareminder.BuildConfig
import com.mangareminder.R
import com.mangareminder.backup.BackupStatus
import java.time.LocalDate
import kotlinx.coroutines.launch

/**
 * Onglet « Options » : toutes les actions qui étaient dans le menu ⋮ de la liste, groupées par usage.
 * Les prochaines sorties ont leur propre onglet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OptionsScreen(
    hasSeries: Boolean,
    hasWatched: Boolean,
    onScan: () -> Unit,
    onScanBatch: () -> Unit,
    onOpenShopping: () -> Unit,
    onOpenStats: () -> Unit,
    onCheckReleases: () -> Unit,
    onExport: suspend (Uri) -> Boolean,
    onExportCsv: suspend (Uri) -> Boolean,
    onReadBackup: suspend (Uri) -> Boolean,
    /** null : aucune collection d'avant import à reprendre. */
    onRestoreBeforeImport: (() -> Unit)?,
    backupStatus: BackupStatus,
    onEnableBackup: (Uri) -> Boolean,
    onDisableBackup: () -> Unit,
    onBackupNow: () -> Unit,
    onOpenApiKey: () -> Unit,
    onOpenAppearance: () -> Unit,
    onCheckUpdate: () -> Unit,
) {
    var showBackup by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    // Textes des snackbars, lus hors composition (dans les callbacks).
    val resources = LocalResources.current
    val snackbar = remember { SnackbarHostState() }
    val say = { text: Int -> scope.launch { snackbar.showSnackbar(resources.getString(text)) } }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) scope.launch { say(if (onExport(uri)) R.string.export_done else R.string.export_failed) }
    }
    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) scope.launch { say(if (onExportCsv(uri)) R.string.export_done else R.string.export_failed) }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch { if (!onReadBackup(uri)) say(R.string.import_invalid) }
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.tab_options)) }) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
            item { Section(R.string.options_volumes) }
            item { Option(R.string.menu_scan, onClick = onScan) }
            item { Option(R.string.menu_scan_batch, onClick = onScanBatch) }
            item { Option(R.string.menu_shopping, enabled = hasSeries, onClick = onOpenShopping) }
            item { Option(R.string.stats_title, enabled = hasSeries, onClick = onOpenStats) }
            item {
                Option(R.string.menu_check_releases, enabled = hasWatched) {
                    onCheckReleases()
                    say(R.string.checking_releases)
                }
            }

            item { Section(R.string.options_backup) }
            item {
                Option(R.string.menu_export, enabled = hasSeries) {
                    exportLauncher.launch("manga-reminder-${LocalDate.now()}.json")
                }
            }
            item {
                Option(R.string.menu_export_csv, enabled = hasSeries) {
                    csvLauncher.launch("manga-reminder-${LocalDate.now()}.csv")
                }
            }
            item {
                // Certains gestionnaires de fichiers ne typent pas les .json : on accepte tout et on valide à la lecture.
                Option(R.string.menu_import) { importLauncher.launch(arrayOf("*/*")) }
            }
            if (onRestoreBeforeImport != null) {
                item { Option(R.string.menu_before_import, onClick = onRestoreBeforeImport) }
            }
            item {
                Option(
                    R.string.menu_auto_backup,
                    supporting = when {
                        backupStatus.folder == null -> stringResource(R.string.backup_menu_off)
                        backupStatus.lastSuccess == 0L -> stringResource(R.string.backup_never)
                        else -> stringResource(R.string.backup_menu_last, formatDateTime(backupStatus.lastSuccess))
                    },
                    supportingIsError = backupStatus.lastError != null,
                    onClick = { showBackup = true },
                )
            }

            item { Section(R.string.options_settings) }
            item { Option(R.string.api_key_title, onClick = onOpenApiKey) }
            item { Option(R.string.appearance_title, onClick = onOpenAppearance) }
            item {
                // La version installée reste visible sans lancer de recherche de mise à jour.
                Option(
                    R.string.menu_check_update,
                    supporting = stringResource(R.string.options_version, BuildConfig.VERSION_NAME),
                    onClick = onCheckUpdate,
                )
            }
        }
    }

    if (showBackup) {
        AutoBackupDialog(
            status = backupStatus,
            onFolderChosen = { folder -> if (!onEnableBackup(folder)) say(R.string.backup_folder_refused) },
            onBackupNow = {
                onBackupNow()
                say(R.string.backup_started)
            },
            onDisable = onDisableBackup,
            onDismiss = { showBackup = false },
        )
    }
}

@Composable
private fun Section(title: Int) {
    HorizontalDivider()
    Text(
        stringResource(title),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
    )
}

@Composable
private fun Option(
    title: Int,
    enabled: Boolean = true,
    supporting: String? = null,
    supportingIsError: Boolean = false,
    onClick: () -> Unit,
) {
    val alpha = if (enabled) 1f else 0.38f
    ListItem(
        headlineContent = {
            Text(stringResource(title), color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha))
        },
        supportingContent = supporting?.let {
            {
                val colors = MaterialTheme.colorScheme
                Text(it, color = if (supportingIsError) colors.error else colors.onSurfaceVariant)
            }
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(enabled = enabled, onClick = onClick),
    )
}
