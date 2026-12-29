package com.mangareminder

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mangareminder.ui.ApiKeyDialog
import com.mangareminder.ui.AppBackground
import com.mangareminder.ui.AppearanceScreen
import com.mangareminder.ui.AppearanceViewModel
import com.mangareminder.ui.BatchSummaryDialog
import com.mangareminder.ui.CollectionFullDialog
import com.mangareminder.ui.ImportDialog
import com.mangareminder.ui.MainTab
import com.mangareminder.ui.MainTabs
import com.mangareminder.ui.OptionsScreen
import com.mangareminder.ui.SaveErrorDialog
import com.mangareminder.ui.ScanDialog
import com.mangareminder.ui.SeriesDetailScreen
import com.mangareminder.ui.SeriesListScreen
import com.mangareminder.ui.SeriesViewModel
import com.mangareminder.ui.ShoppingListScreen
import com.mangareminder.ui.StatsScreen
import com.mangareminder.ui.UnreadableCollectionScreen
import com.mangareminder.ui.UpcomingReleasesScreen
import com.mangareminder.ui.UpdateDialog
import com.mangareminder.ui.UpdateViewModel
import com.mangareminder.ui.startBarcodeScan
import com.mangareminder.ui.theme.MangaReminderTheme
import com.mangareminder.update.UpdateState
import com.mangareminder.update.UpdateStatus
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    /** Demande d'ouverture de la liste « À acheter » (widget), consommée par l'écran. */
    private val openShopping = mutableStateOf(false)
    private val openUpcoming = mutableStateOf(false)

    /** Série à ouvrir (notification de sortie), consommée par l'écran ; id inconnu : rien. */
    private val openSeriesId = mutableStateOf<Long?>(null)

    /** Recherche de mise à jour demandée (notification de nouvelle version), consommée par l'écran. */
    private val checkUpdate = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            openShopping.value = intent.getBooleanExtra(EXTRA_SHOPPING, false)
            openUpcoming.value = intent.getBooleanExtra(EXTRA_UPCOMING, false)
            openSeriesId.value = seriesIdOf(intent)
            checkUpdate.value = intent.getBooleanExtra(EXTRA_CHECK_UPDATE, false)
        }
        // Confirmation de mise à jour demandée par Android : ouverte seulement quand l'app est à l'écran
        // (Android refuse de l'ouvrir depuis l'arrière-plan, et elle attend sinon le retour dans l'app).
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                UpdateStatus.confirmation.filterNotNull().collect { confirm ->
                    UpdateStatus.confirmationShown()
                    try {
                        startActivity(confirm)
                    } catch (e: ActivityNotFoundException) {
                        UpdateStatus.set(UpdateState.Failed(UiMessage(R.string.update_err_install_failed)))
                    }
                }
            }
        }
        setContent {
            val appearanceViewModel: AppearanceViewModel = viewModel()
            val appearance by appearanceViewModel.settings.collectAsStateWithLifecycle()
            MangaReminderTheme(appearance) {
                AppBackground(appearance, appearanceViewModel::loadBackground) {
                    MangaReminderApp(
                        openShopping = openShopping.value,
                        onShoppingOpened = { openShopping.value = false },
                        openUpcoming = openUpcoming.value,
                        onUpcomingOpened = { openUpcoming.value = false },
                        openSeriesId = openSeriesId.value,
                        onSeriesOpened = { openSeriesId.value = null },
                        checkUpdate = checkUpdate.value,
                        onUpdateChecked = { checkUpdate.value = false },
                        appearanceViewModel = appearanceViewModel,
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(EXTRA_SHOPPING, false)) openShopping.value = true
        if (intent.getBooleanExtra(EXTRA_UPCOMING, false)) openUpcoming.value = true
        seriesIdOf(intent)?.let { openSeriesId.value = it }
        if (intent.getBooleanExtra(EXTRA_CHECK_UPDATE, false)) checkUpdate.value = true
    }

    /** L'activité est exportée : l'extra peut venir de n'importe où, il est seulement lu comme un id. */
    private fun seriesIdOf(intent: Intent): Long? =
        intent.getLongExtra(EXTRA_SERIES_ID, Long.MIN_VALUE).takeIf { it != Long.MIN_VALUE }

    companion object {
        const val EXTRA_SHOPPING = "com.mangareminder.SHOPPING"
        const val EXTRA_UPCOMING = "com.mangareminder.UPCOMING"
        const val EXTRA_SERIES_ID = "com.mangareminder.SERIES_ID"
        const val EXTRA_CHECK_UPDATE = "com.mangareminder.CHECK_UPDATE"
    }
}

@Composable
private fun MangaReminderApp(
    openShopping: Boolean,
    onShoppingOpened: () -> Unit,
    openUpcoming: Boolean,
    onUpcomingOpened: () -> Unit,
    openSeriesId: Long?,
    onSeriesOpened: () -> Unit,
    checkUpdate: Boolean,
    onUpdateChecked: () -> Unit,
    appearanceViewModel: AppearanceViewModel,
    viewModel: SeriesViewModel = viewModel(),
    updateViewModel: UpdateViewModel = viewModel(),
) {
    val series by viewModel.series.collectAsStateWithLifecycle()
    val saveFailed by viewModel.saveFailed.collectAsStateWithLifecycle()
    val hasBeforeImport by viewModel.hasBeforeImport.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val collectionFull by viewModel.collectionFull.collectAsStateWithLifecycle()
    val releases by viewModel.releases.collectAsStateWithLifecycle()
    val checking by viewModel.checking.collectAsStateWithLifecycle()
    val checkError by viewModel.checkError.collectAsStateWithLifecycle()
    val updateState by updateViewModel.state.collectAsStateWithLifecycle()
    val autoCheck by updateViewModel.autoCheck.collectAsStateWithLifecycle()
    val pendingImport by viewModel.pendingImport.collectAsStateWithLifecycle()
    val coverSearch by viewModel.coverSearch.collectAsStateWithLifecycle()
    val backupStatus by viewModel.backupStatus.collectAsStateWithLifecycle()
    val listFilter by viewModel.listFilter.collectAsStateWithLifecycle()
    val listSort by viewModel.listSort.collectAsStateWithLifecycle()
    val undo by viewModel.undo.collectAsStateWithLifecycle()
    val scan by viewModel.scan.collectAsStateWithLifecycle()
    val unreadable by viewModel.collectionUnreadable.collectAsStateWithLifecycle()
    val loaded by viewModel.loaded.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // target : série dont la fiche lance le scan (le livre n'est rapproché que d'elle), null depuis la liste.
    val startScan = { target: Long? ->
        viewModel.scanFor(target)
        startBarcodeScan(context, onCode = viewModel::lookupIsbn, onUnavailable = viewModel::scanManually)
    }
    val batch by viewModel.batch.collectAsStateWithLifecycle()

    // Chaque code lu est traité en arrière-plan et le scanner se rouvre aussitôt ; il se ferme : récapitulatif.
    fun scanNext() {
        startBarcodeScan(
            context,
            onCode = {
                viewModel.batchCode(it)
                scanNext()
            },
            onUnavailable = viewModel::endBatchScan,
        )
    }
    var selectedId by rememberSaveable { mutableStateOf<Long?>(null) }
    var showShopping by rememberSaveable { mutableStateOf(false) }
    var showAppearance by rememberSaveable { mutableStateOf(false) }
    var tab by rememberSaveable { mutableStateOf(MainTab.HOME) }
    var showStats by rememberSaveable { mutableStateOf(false) }
    var showApiKey by rememberSaveable { mutableStateOf(false) }
    val apiKeyMask by viewModel.apiKeyMask.collectAsStateWithLifecycle()
    val appearance by appearanceViewModel.settings.collectAsStateWithLifecycle()
    val selected = series.find { it.id == selectedId }

    // Attend la lecture de la collection : avant, la série demandée ne serait pas trouvée.
    LaunchedEffect(openSeriesId, loaded) {
        if (openSeriesId != null && loaded) {
            // Id inconnu (série supprimée, intention forgée) : on reste sur la liste.
            if (series.any { it.id == openSeriesId }) {
                showShopping = false
                showStats = false
                selectedId = openSeriesId
            }
            onSeriesOpened()
        }
    }

    // Nouvelle lecture de la release : la notification peut dater de plusieurs jours.
    LaunchedEffect(checkUpdate) {
        if (checkUpdate) {
            updateViewModel.check()
            onUpdateChecked()
        }
    }

    LaunchedEffect(openShopping) {
        if (openShopping) {
            selectedId = null
            showStats = false
            showShopping = true
            onShoppingOpened()
        }
    }

    LaunchedEffect(openUpcoming) {
        if (openUpcoming) {
            selectedId = null
            showShopping = false
            showStats = false
            showAppearance = false
            tab = MainTab.UPCOMING
            onUpcomingOpened()
        }
    }

    // Lecture de la collection en cours (hors du fil principal) : quelques millisecondes en général.
    if (!loaded) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }

    // series.json illisible : rien d'autre n'est affiché tant que l'utilisateur n'a pas choisi.
    if (unreadable) {
        UnreadableCollectionScreen(
            hasAutoBackup = backupStatus.folder != null,
            pendingImport = pendingImport,
            onRestoreLatest = viewModel::loadLatestBackup,
            onReadBackup = viewModel::readBackup,
            onConfirmImport = viewModel::confirmImport,
            onCancelImport = viewModel::cancelImport,
            onExportDamaged = viewModel::exportDamaged,
            onStartEmpty = viewModel::startEmpty,
        )
        return
    }

    if (selected == null && showAppearance) {
        BackHandler { showAppearance = false }
        AppearanceScreen(
            settings = appearance,
            onBack = { showAppearance = false },
            onAppTheme = appearanceViewModel::setAppTheme,
            onThemeMode = appearanceViewModel::setThemeMode,
            onPureBlack = appearanceViewModel::setPureBlack,
            onDynamicColor = appearanceViewModel::setDynamicColor,
            onAccent = appearanceViewModel::setAccent,
            onGridSize = appearanceViewModel::setGridSize,
            onPickBackground = appearanceViewModel::setBackground,
            onRemoveBackground = appearanceViewModel::removeBackground,
            onBackgroundDim = appearanceViewModel::setBackgroundDim,
            onError = { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() },
        )
    } else if (selected == null && showShopping) {
        BackHandler { showShopping = false }
        ShoppingListScreen(
            series = series,
            releases = releases,
            onBack = { showShopping = false },
            onOpen = { selectedId = it },
        )
    } else if (selected == null && showStats) {
        BackHandler { showStats = false }
        StatsScreen(
            series = series,
            onBack = { showStats = false },
            onOpen = { selectedId = it },
        )
    } else if (selected == null) {
        // Onglets Sorties et Options : le retour arrière ramène à l'accueil.
        if (tab != MainTab.HOME) BackHandler { tab = MainTab.HOME }
        MainTabs(tab = tab, onTab = { tab = it }) {
            when (tab) {
                MainTab.HOME -> SeriesListScreen(
                    series = series,
                    onOpen = { selectedId = it },
                    onAdd = { title, total, cover, wish ->
                        selectedId = viewModel.addSeries(title, total, cover, wish)
                    },
                    onSearchSeries = viewModel::suggestSeries,
                    releases = releases,
                    onScan = { startScan(null) },
                    onMarkOwned = { id, volume -> viewModel.addVolumes(id, setOf(volume)) },
                    listFilter = listFilter,
                    listSort = listSort,
                    onListFilter = viewModel::setListFilter,
                    onListSort = viewModel::setListSort,
                    undo = undo,
                    onUndo = viewModel::undo,
                    onForgetUndo = viewModel::forgetUndo,
                )

                MainTab.UPCOMING -> UpcomingReleasesScreen(
                    series = series,
                    releases = releases,
                    onBack = null,
                    onOpen = { selectedId = it },
                )

                MainTab.OPTIONS -> OptionsScreen(
                    hasSeries = series.isNotEmpty(),
                    hasWatched = series.any { it.watched },
                    onScan = { startScan(null) },
                    onScanBatch = {
                        viewModel.startBatch()
                        scanNext()
                    },
                    onOpenShopping = { showShopping = true },
                    onOpenStats = { showStats = true },
                    onCheckReleases = viewModel::checkReleasesNow,
                    onExport = viewModel::exportTo,
                    onExportCsv = viewModel::exportCsvTo,
                    onReadBackup = viewModel::readBackup,
                    onRestoreBeforeImport = if (hasBeforeImport) {
                        {
                            tab = MainTab.HOME
                            scope.launch { viewModel.loadBeforeImport() }
                        }
                    } else {
                        null
                    },
                    backupStatus = backupStatus,
                    onEnableBackup = viewModel::enableBackup,
                    onDisableBackup = viewModel::disableBackup,
                    onBackupNow = viewModel::backupNow,
                    onOpenApiKey = { showApiKey = true },
                    onOpenAppearance = { showAppearance = true },
                    onCheckUpdate = updateViewModel::check,
                )
            }
        }
    } else {
        BackHandler { selectedId = null }
        SeriesDetailScreen(
            series = selected,
            onBack = { selectedId = null },
            onToggleVolume = { viewModel.toggleVolume(selected.id, it) },
            onAddVolumes = { viewModel.addVolumes(selected.id, it) },
            onEdit = { title, total, details -> viewModel.editSeries(selected.id, title, total, details) },
            onDelete = {
                viewModel.deleteSeries(selected.id)
                selectedId = null
            },
            releases = releases[selected.id],
            checking = checking,
            checkError = checkError,
            onToggleWatch = { viewModel.toggleWatch(selected.id) },
            onCheckNow = viewModel::checkReleasesNow,
            coverSearch = coverSearch,
            onSearchCovers = { viewModel.searchCovers(selected, it) },
            onChooseCover = { viewModel.chooseCover(selected.id, it) },
            onChoosePhoto = { viewModel.choosePhoto(selected.id, it) },
            onDismissCoverSearch = viewModel::dismissCoverSearch,
            onSetRead = { volume, read -> viewModel.setRead(selected.id, volume, read) },
            onLend = { volume, to -> viewModel.lend(selected.id, volume, to) },
            onReturnLoan = { volume -> viewModel.returnLoan(selected.id, volume) },
            onSetVolumePrice = { volume, cents -> viewModel.setVolumePrice(selected.id, volume, cents) },
            onScan = { startScan(selected.id) },
            gridMinSize = appearance.gridSize.minDp.dp,
            hasApiKey = apiKeyMask != null,
            onOpenApiKey = { showApiKey = true },
        )
    }

    // Import lu depuis les Options : la fenêtre s'affiche par-dessus l'écran, puis l'accueil montre le résultat
    // (et la snackbar « Annuler »).
    pendingImport?.let { imported ->
        ImportDialog(
            imported = imported,
            current = series,
            onDismiss = viewModel::cancelImport,
            onReplace = {
                tab = MainTab.HOME
                viewModel.confirmImport()
            },
            onMerge = {
                tab = MainTab.HOME
                viewModel.mergeImport()
            },
        )
    }

    if (showApiKey) {
        ApiKeyDialog(
            savedMask = apiKeyMask,
            onSave = viewModel::saveApiKey,
            onClear = viewModel::clearApiKey,
            onTest = viewModel::testApiKey,
            onDismiss = { showApiKey = false },
        )
    }

    if (updateState != UpdateState.Idle) {
        UpdateDialog(
            state = updateState,
            onInstall = updateViewModel::install,
            onOpenPermission = { context.startActivity(updateViewModel.permissionSettings(it)) },
            onOpenInBrowser = { updateViewModel.openInBrowser(context, it) },
            onDismiss = updateViewModel::dismiss,
            autoCheck = autoCheck,
            onAutoCheck = updateViewModel::setAutoCheck,
        )
    }

    scan?.let { state ->
        ScanDialog(
            state = state,
            onIsbn = viewModel::lookupIsbn,
            onScanAgain = {
                viewModel.dismissScan()
                startScan(viewModel.scanTarget)
            },
            onMarkOwned = viewModel::markScannedOwned,
            onApplyCover = viewModel::applyScannedCover,
            onAddOtherBook = viewModel::addScannedOtherBook,
            onCreateSeries = { selectedId = viewModel.createScannedSeries(it) },
            collection = series,
            onDismiss = viewModel::dismissScan,
        )
    }

    batch?.takeIf { !it.scanning }?.let { summary ->
        BatchSummaryDialog(summary, onUndo = viewModel::undoBatch, onDone = viewModel::dismissBatch)
    }

    if (saveFailed) {
        SaveErrorDialog(onDismiss = viewModel::dismissSaveError)
    }

    if (collectionFull) {
        CollectionFullDialog(onDismiss = viewModel::dismissCollectionFull)
    }
}
