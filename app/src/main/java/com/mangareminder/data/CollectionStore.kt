package com.mangareminder.data

import com.mangareminder.releases.isSafeCoverUrl
import java.io.IOException
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Dernière opération annulable quelques secondes (message « Annuler »). */
sealed interface UndoAction {
    data class Deleted(val series: Series) : UndoAction

    /** previous : la collection remplacée par l'import. */
    data class Imported(val previous: List<Series>, val count: Int) : UndoAction

    /** previous : la collection avant la fusion. */
    data class Merged(val previous: List<Series>) : UndoAction
}

/**
 * La collection en mémoire et son enregistrement, sans dépendance Android (testée en unitaire
 * sur un dossier temporaire). Le ViewModel n'y ajoute que les effets propres à Android.
 *
 * La collection est lue par [load], à appeler hors du fil principal. Avant la fin du chargement,
 * les modifications sont ignorées : elles écraseraient le fichier par une collection vide.
 *
 * @param saver un seul fil d'écriture : les enregistrements s'appliquent dans l'ordre des modifications.
 * @param afterSaved appelé après chaque enregistrement réussi, avec la collection enregistrée
 *   (sauvegarde automatique, widget).
 */
class CollectionStore(
    private val repository: SeriesRepository,
    private val saver: Executor,
    private val clock: () -> Long = System::currentTimeMillis,
    private val maxSeries: Int = SeriesRepository.MAX_SERIES,
    private val afterSaved: (List<Series>) -> Unit = {},
) {
    private val saveRequests = AtomicLong()

    private val _loaded = MutableStateFlow(false)

    /** Faux tant que series.json n'a pas été lu : l'écran affiche un chargement. */
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    private val _series = MutableStateFlow<List<Series>>(emptyList())
    val series: StateFlow<List<Series>> = _series.asStateFlow()

    private val _unreadable = MutableStateFlow(false)

    /**
     * series.json existe mais n'a pas pu être lu. Tant que l'utilisateur n'a pas choisi (restaurer,
     * importer, repartir de zéro), aucune modification n'est enregistrée : le fichier reste intact.
     */
    val unreadable: StateFlow<Boolean> = _unreadable.asStateFlow()

    private val _saveFailed = MutableStateFlow(false)

    /** Passe à true si une écriture échoue : les dernières modifications risquent d'être perdues. */
    val saveFailed: StateFlow<Boolean> = _saveFailed.asStateFlow()

    private val _collectionFull = MutableStateFlow(false)

    /** Passe à true si un ajout est refusé parce que la collection est au plafond. */
    val collectionFull: StateFlow<Boolean> = _collectionFull.asStateFlow()

    private val _hasBeforeImport = MutableStateFlow(false)

    /** Une collection remplacée par un import peut être reprise. */
    val hasBeforeImport: StateFlow<Boolean> = _hasBeforeImport.asStateFlow()

    private val _pendingImport = MutableStateFlow<List<Series>?>(null)

    /** Sauvegarde lue, en attente de confirmation (survit à une rotation : gardée hors de l'écran). */
    val pendingImport: StateFlow<List<Series>?> = _pendingImport.asStateFlow()

    private val _undo = MutableStateFlow<UndoAction?>(null)
    val undo: StateFlow<UndoAction?> = _undo.asStateFlow()

    val anyWatched: Boolean get() = _series.value.any { it.watched }

    /** Lit series.json (sans effet s'il a déjà été lu). À appeler hors du fil principal. */
    @Synchronized
    fun load() {
        if (_loaded.value) return
        val result = repository.load()
        _series.value = sorted((result as? LoadResult.Ok)?.series.orEmpty())
        _unreadable.value = result is LoadResult.Unreadable
        _hasBeforeImport.value = repository.hasBeforeImport
        _loaded.value = true
    }

    fun dismissSaveError() {
        _saveFailed.value = false
    }

    fun dismissCollectionFull() {
        _collectionFull.value = false
    }

    /** Après les écritures en attente (la tâche de fond relit series.json). */
    fun afterSave(action: () -> Unit) = saver.execute(action)

    /** @return l'id de la série ajoutée, ou null si rien n'a été ajouté (valeurs invalides, collection pleine). */
    @Synchronized
    fun addSeries(title: String, totalVolumes: Int?, cover: String? = null, wish: Boolean = false): Long? {
        val name = validTitle(title, totalVolumes) ?: return null
        if (!_loaded.value || _unreadable.value) return null
        if (_series.value.size >= maxSeries) {
            _collectionFull.value = true
            return null
        }
        // Deux ajouts dans la même milliseconde ne doivent pas partager un id.
        val id = freeSeriesId(_series.value.mapTo(HashSet()) { it.id }, clock())
        val safeCover = cover?.takeIf { isSafeCoverUrl(it) }
        update { it + Series(id = id, title = name, totalVolumes = totalVolumes, cover = safeCover, wish = wish) }
        return id
    }

    fun editSeries(id: Long, title: String, totalVolumes: Int?, details: SeriesDetails) {
        val name = validTitle(title, totalVolumes) ?: return
        updateSeries(id) { it.copy(title = name, totalVolumes = totalVolumes).withDetails(details.normalized()) }
    }

    /** Titre nettoyé, ou null si le titre ou le total ferait refuser le fichier à la relecture. */
    private fun validTitle(title: String, totalVolumes: Int?): String? = title.trim().takeIf {
        it.length in 1..SeriesRepository.MAX_TITLE_LENGTH && (totalVolumes == null || totalVolumes in 1..MAX_VOLUME)
    }

    /** @return true si la série est maintenant surveillée. */
    fun toggleWatch(id: Long): Boolean {
        updateSeries(id) { it.copy(watched = !it.watched) }
        return _series.value.find { it.id == id }?.watched == true
    }

    fun setCover(id: Long, url: String?) = updateSeries(id) { it.copy(cover = url) }

    fun deleteSeries(id: Long) {
        val deleted = _series.value.find { it.id == id } ?: return
        update { list -> list.filterNot { it.id == id } }
        _undo.value = UndoAction.Deleted(deleted)
    }

    /** @return false s'il n'y avait rien à annuler. */
    fun undo(): Boolean {
        when (val action = _undo.value) {
            is UndoAction.Deleted -> update { restoreSeries(it, action.series) }
            is UndoAction.Imported -> update { action.previous }
            is UndoAction.Merged -> update { action.previous }
            null -> return false
        }
        _undo.value = null
        return true
    }

    /** Le message a disparu sans « Annuler » : on oublie l'état précédent. */
    fun forgetUndo(action: UndoAction) {
        if (_undo.value == action) _undo.value = null
    }

    fun toggleVolume(id: Long, volume: Int) {
        // Hors bornes, la collection serait rejetée au prochain chargement.
        if (volume !in 1..MAX_VOLUME) return
        updateSeries(id) {
            // Un tome retiré perd aussi son statut de lecture et son prêt.
            if (volume in
                it.ownedVolumes
            ) {
                it.withoutVolume(volume)
            } else {
                it.withOwned(listOf(volume), month())
            }
        }
    }

    fun addVolumes(id: Long, volumes: Set<Int>) = updateSeries(id) {
        it.withOwned(volumes.filter { v -> v in 1..MAX_VOLUME }, month())
    }

    /** Prix propre à un tome (en centimes), ou null pour reprendre celui de la série. */
    fun setVolumePrice(id: Long, volume: Int, cents: Int?) = updateSeries(id) { it.withVolumePrice(volume, cents) }

    /** Mois courant (« 2026-12 »), noté sur les tomes qui entrent dans la collection. */
    private fun month(): String =
        YearMonth.from(Instant.ofEpochMilli(clock()).atZone(ZoneId.systemDefault())).toString()

    /** Retire des tomes (annulation d'un scan en série) ; ceux qui ne sont plus possédés sont ignorés. */
    fun removeVolumes(id: Long, volumes: Set<Int>) = updateSeries(id) {
        volumes.fold(it) { s, v -> if (v in s.ownedVolumes) s.withoutVolume(v) else s }
    }

    /**
     * Coche un tome venu de l'extérieur de l'app (bouton « Je l'ai » d'une notification) : les
     * valeurs ne sont pas fiables.
     * @return false si rien n'a été fait : collection pas lue ou illisible, série inconnue, tome hors bornes.
     */
    fun markOwned(id: Long, volume: Int): Boolean {
        if (!_loaded.value || _unreadable.value || volume !in 1..MAX_VOLUME) return false
        if (_series.value.none { it.id == id }) return false
        addVolumes(id, setOf(volume))
        return true
    }

    fun setRead(id: Long, volume: Int, read: Boolean) = updateSeries(id) { it.withRead(volume, read) }

    fun lend(id: Long, volume: Int, to: String, date: String) = updateSeries(id) { it.withLoan(volume, to, date) }

    fun returnLoan(id: Long, volume: Int) = updateSeries(id) { it.withoutLoan(volume) }

    fun setPendingImport(series: List<Series>) {
        _pendingImport.value = series
    }

    fun cancelImport() {
        _pendingImport.value = null
    }

    /** Remplace la collection par la sauvegarde en attente. */
    @Synchronized
    fun confirmImport() {
        val series = _pendingImport.value ?: return
        val recovering = _unreadable.value
        // Le fichier illisible n'a pas pu être mis de côté : on ne l'écrase pas, l'import reste proposé.
        if (recovering && !startEmpty()) return
        _pendingImport.value = null
        val previous = _series.value
        // Sur le fil d'écriture, donc avant que la nouvelle collection ne soit écrite.
        if (!recovering && previous.isNotEmpty()) keepBeforeImport(previous)
        update { series }
        // Depuis l'écran « collection illisible », il n'y a rien à quoi revenir.
        if (!recovering) _undo.value = UndoAction.Imported(previous, series.size)
    }

    private fun keepBeforeImport(previous: List<Series>) = saver.execute {
        try {
            repository.saveBeforeImport(previous)
            _hasBeforeImport.value = true
        } catch (e: IOException) {
            _saveFailed.value = true
        }
    }

    /** Propose (comme un import) la collection d'avant le dernier remplacement. */
    fun loadBeforeImport(): Boolean {
        val series = repository.readBeforeImport() ?: return false
        _pendingImport.value = series
        return true
    }

    /** Ajoute la sauvegarde en attente à la collection, sans rien retirer. */
    fun mergeImport() {
        val imported = _pendingImport.value ?: return
        // Collection illisible : il n'y a rien avec quoi fusionner, l'import reste proposé.
        if (!_loaded.value || _unreadable.value) return
        _pendingImport.value = null
        val previous = _series.value
        update { mergeCollections(it, imported, maxSeries).series }
        _undo.value = UndoAction.Merged(previous)
    }

    /**
     * Collection illisible : l'utilisateur choisit de repartir de zéro (ou d'importer). Le fichier
     * abîmé est d'abord renommé, pour qu'il en reste toujours une copie.
     * @return false s'il n'a pas pu l'être : rien ne change.
     */
    @Synchronized
    fun startEmpty(): Boolean {
        if (!_unreadable.value) return true
        try {
            repository.moveAsideCorrupt()
        } catch (e: IOException) {
            _saveFailed.value = true
            return false
        }
        _unreadable.value = false
        return true
    }

    fun readDamaged(): ByteArray? = repository.readDamaged()

    private fun updateSeries(id: Long, transform: (Series) -> Series) = update { list ->
        list.map { if (it.id == id) transform(it) else it }
    }

    // Synchronisé : l'écran et le bouton « Je l'ai » d'une notification modifient la même liste
    // depuis deux fils, et l'ordre des écritures doit suivre celui des modifications.
    @Synchronized
    private fun update(transform: (List<Series>) -> List<Series>) {
        if (!_loaded.value || _unreadable.value) return
        val current = _series.value
        val changed = transform(current)
        // Cocher un tome ne déplace aucune série : on ne retrie que si les titres ou la liste changent.
        val newList = if (sameOrder(current, changed)) changed else sorted(changed)
        _series.value = newList
        val version = saveRequests.incrementAndGet()
        saver.execute {
            // Une version plus récente attend déjà derrière : elle seule est écrite.
            if (version != saveRequests.get()) return@execute
            try {
                repository.save(newList)
            } catch (e: IOException) {
                _saveFailed.value = true
                return@execute
            }
            // La collection est écrite : un widget ou une sauvegarde qui échoue ne doit pas tuer l'app.
            runCatching { afterSaved(newList) }
        }
    }

    private fun sorted(list: List<Series>) = list.sortedWith(seriesOrder())

    private fun sameOrder(before: List<Series>, after: List<Series>) = before.size == after.size &&
        before.indices.all { before[it].id == after[it].id && before[it].title == after[it].title }
}
