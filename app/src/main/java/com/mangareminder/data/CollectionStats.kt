package com.mangareminder.data

// --- Écran « Statistiques », sans dépendance Android (testé en unitaire). ---

/** Nombre de séries montrées dans chaque classement. */
const val STATS_TOP = 5

data class CollectionStats(
    val series: Int,
    val ownedVolumes: Int,
    val completeSeries: Int,
    val missingVolumes: Int,
    val watchedSeries: Int,
    /** Tomes lus, parmi les tomes possédés. */
    val readVolumes: Int,
    /** Tomes prêtés en ce moment. */
    val lentVolumes: Int,
    /** Séries où l'on a le plus de tomes. */
    val mostOwned: List<Series>,
    /** Séries où il manque le plus de tomes (trous, ou jusqu'au total connu). */
    val mostMissing: List<Series>,
    /** Valeur des tomes possédés dont le prix est connu, en centimes. */
    val collectionValue: Int = 0,
    /** Dépense des derniers mois (le plus récent d'abord), sur les tomes cochés dans l'app dont le prix est connu. */
    val monthlySpending: List<MonthlySpending> = emptyList(),
)

data class MonthlySpending(val month: String, val cents: Int)

/** Nombre de mois montrés dans la dépense mensuelle. */
const val STATS_MONTHS = 6

/** Dépense par mois d'achat, du plus récent au plus ancien ; les tomes sans prix connu comptent pour rien. */
fun monthlySpending(series: List<Series>): List<MonthlySpending> = series
    .flatMap { s ->
        s.bought.filterKeys { it in s.ownedVolumes }.mapNotNull { (v, month) ->
            s.priceOf(v)?.let {
                month to
                    it
            }
        }
    }
    .groupBy({ it.first }, { it.second })
    .map { (month, prices) -> MonthlySpending(month, prices.sum()) }
    .sortedByDescending { it.month }
    .take(STATS_MONTHS)

/** Calculé sur la collection en mémoire ; à égalité, les séries sont rangées par titre. */
fun collectionStats(all: List<Series>): CollectionStats {
    // Une envie n'est pas dans la collection.
    val series = all.filterNot { it.wish }
    val byTitle = seriesOrder()
    return CollectionStats(
        series = series.size,
        ownedVolumes = series.sumOf { it.ownedCount },
        completeSeries = series.count { it.isComplete },
        missingVolumes = series.sumOf { it.missingVolumes.size },
        watchedSeries = series.count { it.watched },
        readVolumes = series.sumOf { s -> s.readVolumes.count { it in s.ownedVolumes } },
        lentVolumes = series.sumOf { s -> s.loans.keys.count { it in s.ownedVolumes } },
        collectionValue = series.sumOf { s -> s.ownedVolumes.sumOf { s.priceOf(it) ?: 0 } },
        monthlySpending = monthlySpending(series),
        mostOwned = series.filter { it.ownedCount > 0 }
            .sortedWith(compareByDescending<Series> { it.ownedCount }.then(byTitle))
            .take(STATS_TOP),
        mostMissing = series.filter { it.missingVolumes.isNotEmpty() }
            .sortedWith(compareByDescending<Series> { it.missingVolumes.size }.then(byTitle))
            .take(STATS_TOP),
    )
}
