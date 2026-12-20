package com.mangareminder.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.annotation.StringRes
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.mangareminder.AppCollection
import com.mangareminder.R
import com.mangareminder.backup.AutoBackup
import com.mangareminder.backup.BackupStatus
import com.mangareminder.backup.readAtMost
import com.mangareminder.data.BatchEntry
import com.mangareminder.data.CsvLabels
import com.mangareminder.data.ListFilter
import com.mangareminder.data.ListSort
import com.mangareminder.data.ScanBatch
import com.mangareminder.data.ScanMatch
import com.mangareminder.data.Series
import com.mangareminder.data.SeriesDetails
import com.mangareminder.data.SeriesRepository
import com.mangareminder.data.UndoAction
import com.mangareminder.data.batchEntryFor
import com.mangareminder.data.collectionCsv
import com.mangareminder.data.enumOrDefault
import com.mangareminder.data.matchScannedBook
import com.mangareminder.data.matchScannedBookFor
import com.mangareminder.data.normalizeIsbn
import com.mangareminder.data.parseIsbnBook
import com.mangareminder.data.seriesNamed
import com.mangareminder.data.volumesToUndo
import com.mangareminder.releases.CheckError
import com.mangareminder.releases.GOOGLE_BOOKS_HOSTS
import com.mangareminder.releases.GoogleBooksKeyStore
import com.mangareminder.releases.GoogleBooksSource
import com.mangareminder.releases.Http
import com.mangareminder.releases.KeyTestResult
import com.mangareminder.releases.Release
import com.mangareminder.releases.ReleaseScheduler
import com.mangareminder.releases.ReleaseStore
import com.mangareminder.releases.SeriesReleases
import com.mangareminder.releases.SeriesSuggestion
import com.mangareminder.releases.coverChoices
import com.mangareminder.releases.googleBooksUrl
import com.mangareminder.releases.maskApiKey
import com.mangareminder.releases.normalizeApiKey
import java.io.InputStream
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SeriesViewModel(app: Application) : AndroidViewModel(app) {
    /**
     * Collection et enregistrement (logique testée en unitaire), partagés avec les actions des
     * notifications ; ici, seulement les effets Android.
     */
    private val store = AppCollection.get(app)

    /** Faux tant que la collection n'est pas lue (lecture hors du fil principal). */
    val loaded: StateFlow<Boolean> = store.loaded

    val series: StateFlow<List<Series>> = store.series

    /** series.json illisible : rien n'est enregistré tant que l'utilisateur n'a pas choisi. */
    val collectionUnreadable: StateFlow<Boolean> = store.unreadable
    val saveFailed: StateFlow<Boolean> = store.saveFailed
    val pendingImport: StateFlow<List<Series>?> = store.pendingImport
    val undo: StateFlow<UndoAction?> = store.undo

    private val _apiKeyMask = MutableStateFlow<String?>(null)

    init {
        AutoBackup.init(app)
        // Lecture des fichiers hors du fil principal ; l'écran affiche un chargement d'ici là.
        viewModelScope.launch(Dispatchers.IO) {
            ReleaseStore.init(app)
            GoogleBooksKeyStore.init(app)
            _apiKeyMask.value = GoogleBooksKeyStore.key?.let(::maskApiKey)
            store.load()
            ReleaseScheduler.sync(app, store.anyWatched)
            CoverCache.cleanUpDaily(app, store.series.value, ReleaseStore.data.value)
        }
    }

    /** Fin de la clé d'API Google Books enregistrée (« …a1B2 »), ou null : requêtes anonymes. */
    val apiKeyMask: StateFlow<String?> = _apiKeyMask.asStateFlow()

    /** @return false si la clé n'a pas la bonne forme ou n'a pas pu être enregistrée. */
    suspend fun saveApiKey(raw: String): Boolean = withContext(Dispatchers.IO) {
        GoogleBooksKeyStore.save(getApplication(), raw).also { saved ->
            if (saved) _apiKeyMask.value = GoogleBooksKeyStore.key?.let(::maskApiKey)
        }
    }

    suspend fun clearApiKey() = withContext(Dispatchers.IO) {
        GoogleBooksKeyStore.clear(getApplication())
        _apiKeyMask.value = null
    }

    /** Teste la clé tapée, ou l'enregistrée si [raw] est vide ; null s'il n'y a aucune clé valable. */
    suspend fun testApiKey(raw: String): KeyTestResult? {
        val key = (if (raw.isBlank()) GoogleBooksKeyStore.key else normalizeApiKey(raw)) ?: return null
        return withContext(Dispatchers.IO) { GoogleBooksSource.testKey(key) }
    }

    /** Dernières sorties trouvées, par id de série. */
    val releases: StateFlow<Map<Long, SeriesReleases>> = ReleaseStore.data

    /**
     * Vérification en cours, ou demandée et pas encore lancée (attente du réseau). Une tâche en
     * attente d'un nouvel essai ne compte pas : le bouton « Vérifier maintenant » resterait grisé.
     */
    val checking: StateFlow<Boolean> = combine(
        ReleaseStore.checking,
        WorkManager.getInstance(app).getWorkInfosForUniqueWorkFlow(ReleaseScheduler.NOW_WORK),
    ) { running, infos ->
        running || infos.any {
            it.state == WorkInfo.State.RUNNING || (it.state == WorkInfo.State.ENQUEUED && it.runAttemptCount == 0)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)
    val checkError: StateFlow<CheckError?> = ReleaseStore.lastError

    /** Active ou coupe la surveillance ; une activation lance une vérification immédiate. */
    fun toggleWatch(id: Long) {
        val nowWatched = store.toggleWatch(id)
        store.afterSave {
            ReleaseScheduler.sync(getApplication<Application>(), store.anyWatched)
            if (nowWatched) ReleaseScheduler.checkNow(getApplication<Application>())
        }
    }

    fun checkReleasesNow() {
        store.afterSave { ReleaseScheduler.checkNow(getApplication<Application>()) }
    }

    private val _coverSearch = MutableStateFlow<CoverSearch?>(null)

    /** Recherche de couvertures en cours ou terminée, pour le choix de la couverture d'une série. */
    val coverSearch: StateFlow<CoverSearch?> = _coverSearch.asStateFlow()

    /**
     * Recherche Google Books lancée par l'utilisateur (le quota de l'API est limité).
     * Si elle échoue, on propose au moins les couvertures déjà trouvées par la surveillance.
     */
    fun searchCovers(series: Series) {
        if (_coverSearch.value == CoverSearch.Loading) return
        _coverSearch.value = CoverSearch.Loading
        viewModelScope.launch {
            val found = withContext(Dispatchers.IO) { runCatching { GoogleBooksSource.search(series.title) } }
            val cached = releases.value[series.id]?.releases.orEmpty()
            _coverSearch.value = found.fold(
                onSuccess = { CoverSearch.Results(coverChoices(it + cached)) },
                onFailure = {
                    if (coverChoices(cached).isEmpty()) {
                        CoverSearch.Failed
                    } else {
                        CoverSearch.Results(coverChoices(cached), partial = true)
                    }
                },
            )
        }
    }

    /** null : revenir à la couverture automatique. */
    fun chooseCover(id: Long, url: String?) {
        store.setCover(id, url)
        _coverSearch.value = null
    }

    fun dismissCoverSearch() {
        _coverSearch.value = null
    }

    val backupStatus: StateFlow<BackupStatus> = AutoBackup.status

    // Filtre et tri de la liste, mémorisés entre deux ouvertures de l'app (préférences privées).
    private val listPrefs = app.getSharedPreferences("list", Context.MODE_PRIVATE)
    private val _listFilter = MutableStateFlow(enumOrDefault(listPrefs.getString("filter", null), ListFilter.ALL))
    val listFilter: StateFlow<ListFilter> = _listFilter.asStateFlow()
    private val _listSort = MutableStateFlow(enumOrDefault(listPrefs.getString("sort", null), ListSort.TITLE))
    val listSort: StateFlow<ListSort> = _listSort.asStateFlow()

    fun setListFilter(filter: ListFilter) {
        _listFilter.value = filter
        listPrefs.edit { putString("filter", filter.name) }
    }

    fun setListSort(sort: ListSort) {
        _listSort.value = sort
        listPrefs.edit { putString("sort", sort.name) }
    }

    /** @return false si le dossier choisi ne peut pas être gardé (accès refusé par Android). */
    fun enableBackup(folder: Uri): Boolean = runCatching {
        AutoBackup.enable(getApplication<Application>(), folder)
    }.isSuccess

    fun disableBackup() = AutoBackup.disable(getApplication<Application>())

    /** Après les écritures en attente, pour sauvegarder la dernière version. */
    fun backupNow() = store.afterSave { AutoBackup.backupNow(getApplication<Application>()) }

    private val _scan = MutableStateFlow<ScanState?>(null)

    /** Tome scanné : recherche en cours, résultat, ou saisie manuelle de l'ISBN. */
    val scan: StateFlow<ScanState?> = _scan.asStateFlow()

    /** Série dont la fiche a lancé le scan (null : depuis la liste) ; le livre n'est rapproché que d'elle. */
    var scanTarget: Long? = null
        private set

    /** Avant d'ouvrir le scanner : depuis la fiche d'une série ([seriesId]) ou depuis la liste (null). */
    fun scanFor(seriesId: Long?) {
        scanTarget = seriesId
    }

    /** Scanner indisponible (pas de services Play…) : saisie de l'ISBN au clavier. */
    fun scanManually() {
        _scan.value = ScanState.Manual()
    }

    /** Code lu par le scanner ou tapé : vérifié, puis cherché sur Google Books. */
    fun lookupIsbn(raw: String) {
        val isbn = normalizeIsbn(raw)
        if (isbn == null) {
            _scan.value = ScanState.Manual(raw.take(20), R.string.scan_isbn_invalid)
            return
        }
        _scan.value = ScanState.Looking(isbn)
        viewModelScope.launch {
            val book = withContext(Dispatchers.IO) {
                runCatching {
                    parseIsbnBook(Http.get(googleBooksUrl("isbn:$isbn"), GOOGLE_BOOKS_HOSTS))
                }
            }
            // La recherche peut avoir été fermée entre-temps.
            if (_scan.value != ScanState.Looking(isbn)) return@launch
            _scan.value = book.fold(
                onSuccess = { found ->
                    if (found == null) {
                        ScanState.Manual(isbn, R.string.scan_not_found)
                    } else {
                        // Depuis une fiche : seulement cette série (si elle existe encore), sinon toute la collection.
                        val target = scanTarget?.let { id -> series.value.find { it.id == id } }
                        val match = target?.let { matchScannedBookFor(it, found) }
                            ?: matchScannedBook(series.value, found)
                        ScanState.Found(isbn, match, found.cover)
                    }
                },
                onFailure = { ScanState.Manual(isbn, R.string.scan_lookup_failed) },
            )
        }
    }

    /** Coche le tome scanné ; [cover] : couverture du livre, si l'utilisateur a choisi de l'utiliser. */
    fun markScannedOwned(match: ScanMatch.InCollection, cover: String? = null) {
        addVolumes(match.series.id, setOf(match.volume))
        cover?.let { store.setCover(match.series.id, it) }
        refreshScannedSeries(match)
    }

    /** Tome déjà possédé : seule la couverture du livre scanné est enregistrée. */
    fun applyScannedCover(match: ScanMatch.InCollection, cover: String) {
        store.setCover(match.series.id, cover)
        refreshScannedSeries(match)
    }

    private fun refreshScannedSeries(match: ScanMatch.InCollection) {
        val updated = series.value.find { it.id == match.series.id } ?: return
        (_scan.value as? ScanState.Found)?.let { _scan.value = it.copy(match = match.copy(series = updated)) }
    }

    /** Livre qui ne ressemble pas à la série de la fiche, ajouté quand même après confirmation. */
    fun addScannedOtherBook(match: ScanMatch.OtherBook) {
        val volume = match.volume ?: return
        addVolumes(match.series.id, setOf(volume))
        val updated = series.value.find { it.id == match.series.id } ?: return
        (_scan.value as? ScanState.Found)?.let {
            _scan.value = it.copy(match = ScanMatch.InCollection(updated, volume))
        }
    }

    /**
     * Crée la série au nom choisi (ou complète celle de la collection qui porte déjà ce nom), avec le tome
     * scanné s'il a été reconnu ; renvoie son id, null si refusée.
     */
    fun createScannedSeries(match: ScanMatch.NewSeries): Long? {
        val id = seriesNamed(series.value, match.suggestedTitle)?.id ?: addSeries(match.suggestedTitle, null)
        if (id != null) match.volume?.let { addVolumes(id, setOf(it)) }
        _scan.value = null
        return id
    }

    fun dismissScan() {
        _scan.value = null
    }

    private val _batch = MutableStateFlow<ScanBatch?>(null)

    /** Scan en série : tomes scannés à la suite ; le récapitulatif s'affiche quand le scanner se ferme. */
    val batch: StateFlow<ScanBatch?> = _batch.asStateFlow()

    fun startBatch() {
        _scan.value = null
        _batch.value = ScanBatch()
    }

    /** Scanner fermé (ou indisponible) : fin du scan, le récapitulatif apparaît. */
    fun endBatchScan() {
        _batch.update { it?.copy(scanning = false) }
    }

    /** Code lu pendant un scan en série : cherché en arrière-plan, le scanner se rouvre aussitôt. */
    fun batchCode(raw: String) {
        if (_batch.value == null) return
        val isbn = normalizeIsbn(raw)
        if (isbn == null) {
            _batch.update { it?.withEntry(BatchEntry.Unrecognized(raw.take(20))) }
            return
        }
        _batch.update { it?.copy(pending = it.pending + 1) }
        viewModelScope.launch {
            val book = withContext(Dispatchers.IO) {
                runCatching {
                    parseIsbnBook(Http.get(googleBooksUrl("isbn:$isbn"), GOOGLE_BOOKS_HOSTS))
                }
            }
            // Récapitulatif fermé entre-temps : rien n'est ajouté.
            if (_batch.value == null) return@launch
            val entry = book.getOrNull()?.let { found ->
                // Rapprochement et ajout au même instant : deux fois le même tome ne s'ajoute qu'une fois.
                batchEntryFor(matchScannedBook(series.value, found), isbn).also {
                    if (it is BatchEntry.Added) addVolumes(it.seriesId, setOf(it.volume))
                }
            } ?: BatchEntry.Unrecognized(isbn)
            _batch.update { it?.withEntry(entry)?.copy(pending = (it.pending - 1).coerceAtLeast(0)) }
        }
    }

    /** Retire les tomes ajoutés par le scan en série, puis ferme le récapitulatif. */
    fun undoBatch() {
        val batch = _batch.value ?: return
        volumesToUndo(batch).forEach { (id, volumes) -> store.removeVolumes(id, volumes) }
        _batch.value = null
    }

    fun dismissBatch() {
        _batch.value = null
    }

    fun dismissSaveError() = store.dismissSaveError()

    val collectionFull: StateFlow<Boolean> = store.collectionFull

    fun dismissCollectionFull() = store.dismissCollectionFull()

    fun addSeries(title: String, totalVolumes: Int?, cover: String? = null, wish: Boolean = false): Long? =
        store.addSeries(title, totalVolumes, cover, wish)

    /** Séries Google Books proposées pour ce titre. */
    suspend fun suggestSeries(query: String): Result<List<SeriesSuggestion>> =
        withContext(Dispatchers.IO) { runCatching { GoogleBooksSource.suggest(query) } }

    fun editSeries(id: Long, title: String, totalVolumes: Int?, details: SeriesDetails) =
        store.editSeries(id, title, totalVolumes, details)

    fun deleteSeries(id: Long) = store.deleteSeries(id)

    fun setVolumePrice(id: Long, volume: Int, cents: Int?) = store.setVolumePrice(id, volume, cents)

    fun undo() {
        if (store.undo()) syncScheduler()
    }

    fun forgetUndo(action: UndoAction) = store.forgetUndo(action)

    fun toggleVolume(id: Long, volume: Int) = store.toggleVolume(id, volume)

    fun setRead(id: Long, volume: Int, read: Boolean) = store.setRead(id, volume, read)

    fun lend(id: Long, volume: Int, to: String) = store.lend(id, volume, to, LocalDate.now().toString())

    fun returnLoan(id: Long, volume: Int) = store.returnLoan(id, volume)

    fun addVolumes(id: Long, volumes: Set<Int>) = store.addVolumes(id, volumes)

    /** Écrit la collection dans un fichier choisi par l'utilisateur. */
    suspend fun exportTo(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        writeDocument(uri, SeriesRepository.toJson(series.value).toByteArray())
    }

    /** Export lisible (tableur) : les en-têtes et la parution viennent de strings.xml. */
    suspend fun exportCsvTo(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        val app = getApplication<Application>()
        val labels = CsvLabels(
            columns = CSV_COLUMN_LABELS.map(app::getString),
            status = { app.getString(statusLabel(it)) },
        )
        writeDocument(uri, collectionCsv(series.value, labels).toByteArray(Charsets.UTF_8))
    }

    /**
     * « wt » : sans lui, certains fournisseurs gardent la fin d'un fichier plus long. Relu ensuite :
     * la réussite n'est annoncée que si le fichier contient exactement ce qui a été écrit.
     */
    private fun writeDocument(uri: Uri, bytes: ByteArray): Boolean = runCatching {
        val resolver = getApplication<Application>().contentResolver
        resolver.openOutputStream(uri, "wt")!!.use { it.write(bytes) }
        resolver.openInputStream(uri)!!.use { it.readAtMost(bytes.size) }.contentEquals(bytes)
    }.getOrDefault(false)

    /**
     * Lit un fichier exporté et le met en attente de confirmation, sans rien appliquer.
     * @return false si le fichier n'est pas une sauvegarde valide.
     */
    suspend fun readBackup(uri: Uri): Boolean {
        val series = parseBackup(uri) ?: return false
        store.setPendingImport(series)
        return true
    }

    fun confirmImport() {
        store.confirmImport()
        syncScheduler()
    }

    fun mergeImport() {
        store.mergeImport()
        syncScheduler()
    }

    fun cancelImport() = store.cancelImport()

    /** Collection illisible : propose la dernière sauvegarde automatique (via la confirmation d'import). */
    suspend fun loadLatestBackup(): Boolean {
        val (_, series) = AutoBackup.readLatest(getApplication<Application>()) ?: return false
        store.setPendingImport(series)
        return true
    }

    val hasBeforeImport: StateFlow<Boolean> = store.hasBeforeImport

    /** La collection remplacée par le dernier import, reproposée comme une sauvegarde. */
    suspend fun loadBeforeImport(): Boolean = withContext(Dispatchers.IO) { store.loadBeforeImport() }

    /** Collection illisible : copie du fichier abîmé dans un fichier choisi par l'utilisateur. */
    suspend fun exportDamaged(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        val bytes = store.readDamaged() ?: return@withContext false
        writeDocument(uri, bytes)
    }

    /** Collection illisible : repartir de zéro (choix confirmé par l'utilisateur). */
    fun startEmpty() = store.startEmpty()

    private suspend fun parseBackup(uri: Uri): List<Series>? = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = getApplication<Application>().contentResolver
            val bytes = resolver.openInputStream(uri)!!.use { it.readAtMost(SeriesRepository.MAX_BACKUP_BYTES) }
            SeriesRepository.fromJson(bytes.toString(Charsets.UTF_8))
        }.getOrNull()
    }

    /** La surveillance périodique suit la présence de séries surveillées, après les écritures en cours. */
    private fun syncScheduler() {
        store.afterSave { ReleaseScheduler.sync(getApplication<Application>(), store.anyWatched) }
    }
}

sealed interface CoverSearch {
    data object Loading : CoverSearch

    /** partial : Google Books n'a pas répondu, seules les couvertures déjà connues sont proposées. */
    data class Results(val choices: List<Release>, val partial: Boolean = false) : CoverSearch
    data object Failed : CoverSearch
}

sealed interface ScanState {
    data class Looking(val isbn: String) : ScanState

    /** [cover] : miniature de la couverture du livre trouvé, s'il y en a une. */
    data class Found(val isbn: String, val match: ScanMatch, val cover: String? = null) : ScanState

    /** Saisie au clavier, avec le code déjà lu et la raison (introuvable, réseau…) s'il y en a une. */
    data class Manual(val isbn: String? = null, @param:StringRes val message: Int? = null) : ScanState
}

/** En-têtes du CSV, dans l'ordre des colonnes de collectionCsv. */
private val CSV_COLUMN_LABELS = listOf(
    R.string.csv_col_title,
    R.string.csv_col_owned_count,
    R.string.csv_col_owned,
    R.string.csv_col_missing,
    R.string.csv_col_total,
    R.string.csv_col_status,
    R.string.csv_col_rating,
    R.string.csv_col_location,
    R.string.csv_col_comment,
)
