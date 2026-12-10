package com.mangareminder.releases

import com.mangareminder.data.suggestSeriesTitle
import java.time.LocalDate
import org.json.JSONObject

// --- Séries proposées à l'ajout, sans dépendance Android (testé en unitaire). ---

/** Un livre trouvé par la recherche libre, avant regroupement par série. */
data class FoundBook(val title: String, val displayNumber: String?, val date: String?, val cover: String?)

/** Une série proposée à l'ajout. */
data class SeriesSuggestion(
    val title: String,
    /** Plus haut tome déjà paru parmi les résultats, ou null s'ils sont tous à venir. */
    val lastVolume: Int?,
    /** Couverture du plus petit tome qui en a une. */
    val cover: String?,
)

const val MAX_SUGGESTIONS = 8

/** Livres en français d'une réponse Google Books (données non fiables, bornées au regroupement). */
fun parseFoundBooks(json: String): List<FoundBook> {
    val items = JSONObject(json).optJSONArray("items") ?: return emptyList()
    return (0 until items.length()).mapNotNull { i ->
        val info = items.optJSONObject(i)?.optJSONObject("volumeInfo") ?: return@mapNotNull null
        if (info.optString("language") !in setOf("", "fr")) return@mapNotNull null
        val title = listOf(info.optString("title"), info.optString("subtitle"))
            .filter { it.isNotBlank() }
            .joinToString(" - ")
        FoundBook(
            title = title,
            displayNumber = info.optJSONObject("seriesInfo")?.optString("bookDisplayNumber"),
            date = info.optString("publishedDate").substringBefore('T').takeIf { it.matches(RELEASE_DATE) },
            cover = normalizeCoverUrl(info.optJSONObject("imageLinks")?.optString("thumbnail")),
        )
    }
}

// « - Édition originale » : même numérotation que la série, retirée du titre proposé.
private val PLAIN_EDITION = Regex("(?i)[\\s\\-–—,.:(]+[ÉéEe]dition (originale|fran[çÇc]aise)\\)?$")

/**
 * Regroupe les livres par série. Seuls ceux qui ont un numéro de tome reconnu comptent (un essai
 * ou un album sans numéro n'est pas une série). Les séries qui ont le plus de tomes viennent d'abord.
 */
fun groupSeries(books: List<FoundBook>, today: LocalDate = LocalDate.now()): List<SeriesSuggestion> {
    val volumes = books.mapNotNull { book ->
        val title = suggestSeriesTitle(book.title).replace(PLAIN_EDITION, "").trim()
        val volume = extractVolume(book.title, title, book.displayNumber) ?: return@mapNotNull null
        Triple(title, volume, book)
    }
    return volumes.groupBy { normalizeTitle(it.first) }
        .values
        .sortedByDescending { group -> group.map { it.second }.distinct().size }
        .take(MAX_SUGGESTIONS)
        .map { group ->
            SeriesSuggestion(
                // L'écriture la plus fréquente du titre.
                title = group.groupingBy { it.first }.eachCount().maxBy { it.value }.key,
                lastVolume = group
                    .filter { (_, _, book) -> !isUpcomingDate(book.date, today) }
                    .maxOfOrNull { it.second },
                cover = group.filter { it.third.cover != null }.minByOrNull { it.second }?.third?.cover,
            )
        }
}

private fun isUpcomingDate(date: String?, today: LocalDate): Boolean =
    date != null && date.length == 10 && date > today.toString()
