package com.mangareminder.data

// --- Scan de plusieurs tomes à la suite, sans dépendance Android (testé en unitaire). ---

/** Plafond d'entrées du récapitulatif : un scan en série n'a pas à grossir sans limite. */
const val MAX_BATCH_ENTRIES = 500

/** Ce qui est arrivé à un code-barres scanné pendant un scan en série. */
sealed interface BatchEntry {
    /** Tome ajouté à la collection. */
    data class Added(val seriesId: Long, val title: String, val volume: Int) : BatchEntry

    /** Tome déjà possédé : rien n'a changé. */
    data class AlreadyOwned(val title: String, val volume: Int) : BatchEntry

    /** Livre pas rattaché à une série de la collection, code invalide ou introuvable : rien n'a changé. */
    data class Unrecognized(val label: String) : BatchEntry
}

/** Récapitulatif d'un scan en série. [pending] : recherches pas encore revenues. */
data class ScanBatch(val entries: List<BatchEntry> = emptyList(), val pending: Int = 0, val scanning: Boolean = true) {
    val added: List<BatchEntry.Added> get() = entries.filterIsInstance<BatchEntry.Added>()
    val alreadyOwned: List<BatchEntry.AlreadyOwned> get() = entries.filterIsInstance<BatchEntry.AlreadyOwned>()
    val unrecognized: List<BatchEntry.Unrecognized> get() = entries.filterIsInstance<BatchEntry.Unrecognized>()

    fun withEntry(entry: BatchEntry): ScanBatch = copy(entries = (entries + entry).takeLast(MAX_BATCH_ENTRIES))
}

/** Entrée du récapitulatif pour un livre rapproché de la collection ; un tome absent est à ajouter. */
fun batchEntryFor(match: ScanMatch, isbn: String): BatchEntry = when (match) {
    is ScanMatch.InCollection ->
        if (match.owned) {
            BatchEntry.AlreadyOwned(match.series.title, match.volume)
        } else {
            BatchEntry.Added(match.series.id, match.series.title, match.volume)
        }

    // Pas de création de série en rafale : le titre deviné serait rarement le bon.
    is ScanMatch.NewSeries -> BatchEntry.Unrecognized(match.bookTitle.ifBlank { isbn })

    is ScanMatch.OtherBook -> BatchEntry.Unrecognized(match.bookTitle.ifBlank { isbn })
}

/** Tomes à retirer pour annuler l'ensemble, par série. */
fun volumesToUndo(batch: ScanBatch): Map<Long, Set<Int>> =
    batch.added.groupBy({ it.seriesId }, { it.volume }).mapValues { it.value.toSet() }
