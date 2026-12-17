package com.mangareminder.data

// --- Fusion d'une sauvegarde avec la collection, sans dépendance Android (testé en unitaire). ---

data class MergeResult(
    val series: List<Series>,
    /** Séries absentes de la collection, ajoutées. */
    val added: Int,
    /** Séries déjà présentes qui ont gagné quelque chose. */
    val completed: Int,
    /** Tomes possédés en plus, toutes séries confondues. */
    val volumesAdded: Int,
    /** Séries laissées de côté : la collection est pleine. */
    val skipped: Int,
) {
    val changesNothing: Boolean get() = added == 0 && completed == 0
}

/**
 * Ajoute la sauvegarde [imported] à la collection [current], sans jamais rien retirer. Les séries
 * sont rapprochées par leur titre, sans accents ni casse. Une série ajoutée reçoit un id libre.
 */
fun mergeCollections(
    current: List<Series>,
    imported: List<Series>,
    maxSeries: Int = SeriesRepository.MAX_SERIES,
): MergeResult {
    val result = current.toMutableList()
    val positions = HashMap<String, Int>()
    result.forEachIndexed { i, s -> positions.putIfAbsent(mergeKey(s.title), i) }
    val used = current.mapTo(HashSet()) { it.id }
    var skipped = 0
    imported.forEach { other ->
        val key = mergeKey(other.title)
        val position = positions[key]
        when {
            position != null -> result[position] = result[position].completedWith(other)

            result.size >= maxSeries -> skipped++

            else -> {
                positions[key] = result.size
                result += other.copy(id = freeSeriesId(used, 1).also { used += it })
            }
        }
    }
    val before = current.indices.map { current[it] to result[it] }
    return MergeResult(
        series = result,
        added = result.size - current.size,
        completed = before.count { (old, new) -> old != new },
        volumesAdded = result.sumOf { it.ownedCount } - current.sumOf { it.ownedCount },
        skipped = skipped,
    )
}

// Un titre fait seulement de ponctuation n'a pas de clé : on le compare tel quel.
private fun mergeKey(title: String): String = searchKey(title).ifEmpty { title }

/**
 * La série de la collection complétée par celle de la sauvegarde. La surveillance, la couverture et
 * les prêts actuels sont gardés ; un prêt de la sauvegarde n'est repris que pour un tome ajouté (sur
 * un tome déjà possédé, il a pu être rendu depuis).
 */
private fun Series.completedWith(other: Series): Series {
    val newVolumes = other.ownedVolumes - ownedVolumes
    val owned = ownedVolumes + newVolumes
    return copy(
        totalVolumes = listOfNotNull(totalVolumes, other.totalVolumes).maxOrNull(),
        ownedVolumes = owned,
        cover = cover ?: other.cover,
        rating = rating ?: other.rating,
        comment = comment ?: other.comment,
        location = location ?: other.location,
        price = price ?: other.price,
        volumePrices = other.volumePrices + volumePrices,
        bought = bought + other.bought.filterKeys { it in newVolumes },
        readVolumes = readVolumes + other.readVolumes.filter { it in owned },
        loans = loans + other.loans.filterKeys { it in newVolumes },
    )
}
