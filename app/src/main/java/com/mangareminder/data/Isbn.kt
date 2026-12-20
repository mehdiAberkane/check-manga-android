package com.mangareminder.data

import com.mangareminder.releases.extractVolume
import com.mangareminder.releases.normalizeCoverUrl
import org.json.JSONException
import org.json.JSONObject

// --- Tome scanné (ISBN), sans dépendance Android (testé en unitaire). ---

/**
 * ISBN-13 (978 / 979) ou ISBN-10 valide, sans tirets ni espaces ; null sinon.
 * La clé de contrôle évite de chercher un code mal lu ou mal tapé.
 */
fun normalizeIsbn(raw: String): String? {
    val code = raw.filter { it.isLetterOrDigit() }.uppercase()
    return when {
        code.length == 13 && code.all { it.isDigit() } && (code.startsWith("978") || code.startsWith("979")) -> {
            val sum = code.take(12).mapIndexed { i, c -> (c - '0') * if (i % 2 == 0) 1 else 3 }.sum()
            code.takeIf { (10 - sum % 10) % 10 == code[12] - '0' }
        }

        code.length == 10 && code.take(9).all { it.isDigit() } && (code[9].isDigit() || code[9] == 'X') -> {
            val sum = code.mapIndexed { i, c -> (10 - i) * if (c == 'X') 10 else c - '0' }.sum()
            code.takeIf { sum % 11 == 0 }
        }

        else -> null
    }
}

/** Longueur de description gardée : de quoi y trouver le nom de la série, pas plus. */
const val MAX_BOOK_CONTEXT = 1000

/**
 * Livre trouvé par son ISBN : titre complet, miniature de la couverture (HTTPS, Google Books) s'il y en a
 * une, numéro du tome donné à part par Google Books (`seriesInfo.bookDisplayNumber`) et début de la
 * description. Certains tomes n'ont pour titre que le leur (« L'insectomonstre », tome 11 de One-Punch
 * Man) : la série se cherche alors dans la description, ou dans un autre référentiel ([source]).
 */
data class ScannedBook(
    val title: String,
    val cover: String? = null,
    val volume: Int? = null,
    val context: String = "",
    val source: String = SOURCE_GOOGLE_BOOKS,
)

const val SOURCE_GOOGLE_BOOKS = "Google Books"
const val SOURCE_BNF = "BnF"

/**
 * Livre d'une réponse du catalogue de la BnF (SRU, Dublin Core) ; null si aucune notice.
 * Le titre y suit la forme « Série. 11 / auteurs », « Série. Vol. 6 / … » ou « Série. 114 (Nouvelle éd.) » :
 * il devient « Série - Tome 11 », que le rapprochement sait lire. Lu sans analyseur XML (aucune entité
 * externe ni DTD interprétée) : seul le premier `dc:title` compte.
 */
fun parseBnfBook(xml: String): ScannedBook? {
    val raw = BNF_TITLE.find(xml)?.groupValues?.get(1) ?: return null
    val title = unescapeXml(raw).substringBefore(" / ").replace(Regex("\\s+"), " ").trim()
    if (title.isEmpty()) return null
    val numbered = BNF_NUMBERED.matchEntire(title)
    val volume = numbered?.groupValues?.get(2)?.toIntOrNull()?.takeIf { it in 1..MAX_VOLUME }
    return if (numbered != null && volume != null) {
        val series = numbered.groupValues[1].trim()
        // « , L'insectomonstre » ou « (Nouvelle éd.) » après le numéro : gardé pour le rapprochement.
        val rest = numbered.groupValues[3].trim().trimStart(',', ' ').trim()
        ScannedBook(
            title = "$series - Tome $volume".take(SeriesRepository.MAX_TITLE_LENGTH),
            volume = volume,
            context = rest.take(MAX_BOOK_CONTEXT),
            source = SOURCE_BNF,
        )
    } else {
        ScannedBook(title = title.take(SeriesRepository.MAX_TITLE_LENGTH), source = SOURCE_BNF)
    }
}

private val BNF_TITLE = Regex("<dc:title>([^<]{1,2000})</dc:title>")
private val BNF_NUMBERED = Regex("(?i)^(.+?)\\.\\s+(?:(?:vol|tome|t)\\.?\\s*)?(\\d{1,3})\\b(.*)$")

/** Entités XML prédéfinies et numériques ; tout le reste est laissé tel quel. */
internal fun unescapeXml(text: String): String = Regex("&(#x[0-9a-fA-F]{1,6}|#[0-9]{1,7}|amp|lt|gt|quot|apos);")
    .replace(text) { m ->
        when (val e = m.groupValues[1]) {
            "amp" -> "&"

            "lt" -> "<"

            "gt" -> ">"

            "quot" -> "\""

            "apos" -> "'"

            else -> {
                val code = if (e.startsWith("#x")) e.drop(2).toIntOrNull(16) else e.drop(1).toIntOrNull()
                code?.takeIf { Character.isValidCodePoint(it) && it >= 0x20 }?.let { String(Character.toChars(it)) }
                    ?: ""
            }
        }
    }

/** Livre d'une réponse Google Books `isbn:…` ; null si aucun livre. Couverture non sûre ignorée. */
fun parseIsbnBook(json: String): ScannedBook? = try {
    val info = JSONObject(json).optJSONArray("items")?.optJSONObject(0)?.optJSONObject("volumeInfo")
    info?.let {
        listOf(it.optString("title"), it.optString("subtitle"))
            .filter { part -> part.isNotBlank() }
            .joinToString(" - ")
            .take(SeriesRepository.MAX_TITLE_LENGTH)
            .ifBlank { null }
            ?.let { title ->
                ScannedBook(
                    title = title,
                    cover = normalizeCoverUrl(it.optJSONObject("imageLinks")?.optString("thumbnail")),
                    volume = it.optJSONObject("seriesInfo")?.optString("bookDisplayNumber")?.let(::displayVolume),
                    context = it.optString("description").take(MAX_BOOK_CONTEXT),
                )
            }
    }
} catch (e: JSONException) {
    null
}

/** Numéro de tome donné à part (« 11 ») ; null s'il n'est pas un entier de 1 à [MAX_VOLUME]. */
private fun displayVolume(raw: String): Int? =
    raw.trim().takeIf { it.length <= 3 && it.all(Char::isDigit) }?.toIntOrNull()?.takeIf { it in 1..MAX_VOLUME }

/** Vrai si le nom de la série apparaît, en mots entiers, dans le titre ou la description du livre. */
private fun mentions(book: ScannedBook, series: Series): Boolean {
    val name = searchKey(series.title).split(SPACES).filter { it.isNotEmpty() }
    if (name.isEmpty()) return false
    val text = computeSearchKey("${book.title} ${book.context}").split(SPACES).filter { it.isNotEmpty() }
    return text.windowed(name.size).any { it == name }
}

private val SPACES = Regex("\\s+")

/** Titre complet du livre dans une réponse Google Books `isbn:…` ; null si aucun livre. */
fun parseIsbnLookup(json: String): String? = parseIsbnBook(json)?.title

/** Résultat du scan rapproché de la collection. */
sealed interface ScanMatch {
    /** Le livre est un tome d'une série de la collection. */
    data class InCollection(val series: Series, val volume: Int) : ScanMatch {
        val owned: Boolean get() = volume in series.ownedVolumes
    }

    /**
     * Série inconnue : titre proposé pour la créer, et numéro du tome s'il a été reconnu.
     * [titleIsVolumeTitle] : le titre du livre n'a pas de numéro alors que Google Books en donne un,
     * c'est sans doute le titre du tome et pas celui de la série ; aucun nom de série n'est proposé.
     */
    data class NewSeries(
        val bookTitle: String,
        val suggestedTitle: String,
        val volume: Int?,
        val titleIsVolumeTitle: Boolean = false,
        /** Noms proposés par chaque référentiel, quand ils diffèrent : l'utilisateur choisit le bon. */
        val choices: List<SeriesChoice> = emptyList(),
    ) : ScanMatch

    /**
     * Scan lancé depuis la fiche de [series] : le titre du livre ne correspond pas à cette série.
     * [volume] : numéro lu dans le titre du livre, proposé seulement si l'utilisateur confirme.
     */
    data class OtherBook(val series: Series, val bookTitle: String, val volume: Int?) : ScanMatch
}

/** Rattache le titre du livre (« One Piece - Tome 45 ») à une série de la collection. */
fun matchScannedBook(series: List<Series>, bookTitle: String): ScanMatch =
    matchScannedBook(series, ScannedBook(bookTitle))

/**
 * Rattache le livre à une série de la collection : par son titre (« One Piece - Tome 45 »), sinon, quand
 * Google Books donne le numéro à part, par le nom de la série cité dans le titre ou la description.
 */
fun matchScannedBook(series: List<Series>, book: ScannedBook): ScanMatch {
    // Le titre de série le plus long d'abord : « Naruto Shippuden » avant « Naruto ».
    val longestFirst = series.sortedByDescending { searchKey(it.title).length }
    longestFirst.forEach { s ->
        extractVolume(book.title, s.title)?.let { return ScanMatch.InCollection(s, it) }
    }
    book.volume?.let { volume ->
        longestFirst.firstOrNull { mentions(book, it) }?.let { return ScanMatch.InCollection(it, volume) }
    }
    val suggested = suggestSeriesTitle(book.title)
    val volumeInTitle = extractVolume(book.title, suggested)
    val volumeTitle = volumeInTitle == null && book.volume != null
    return ScanMatch.NewSeries(
        bookTitle = book.title,
        suggestedTitle = if (volumeTitle) "" else suggested,
        volume = volumeInTitle ?: book.volume,
        titleIsVolumeTitle = volumeTitle,
    )
}

/** Scan depuis la fiche de [series] : le livre n'est rapproché que de cette série, jamais d'une autre. */
fun matchScannedBookFor(series: Series, bookTitle: String): ScanMatch =
    matchScannedBookFor(series, ScannedBook(bookTitle))

/** Comme [matchScannedBook], limité à [series] : un livre qui la cite avec un numéro à part en est un tome. */
fun matchScannedBookFor(series: Series, book: ScannedBook): ScanMatch {
    extractVolume(book.title, series.title)?.let { return ScanMatch.InCollection(series, it) }
    book.volume?.takeIf { mentions(book, series) }?.let { return ScanMatch.InCollection(series, it) }
    val volume = extractVolume(book.title, suggestSeriesTitle(book.title)) ?: book.volume
    return ScanMatch.OtherBook(series, book.title, volume)
}

/** Nom de série proposé par un référentiel, avec le numéro du tome qu'il y a lu. */
data class SeriesChoice(val title: String, val volume: Int?, val source: String)

/**
 * Rapproche le livre tel que le décrivent plusieurs référentiels (Google Books, BnF…) : le premier qui le
 * rattache à une série de la collection l'emporte. Sinon, la série est à créer, avec le nom le plus sûr
 * (un titre qui porte un numéro de tome) et les autres noms proposés en choix.
 */
fun matchScannedBooks(series: List<Series>, books: List<ScannedBook>): ScanMatch? {
    val matches = books.map { it to matchScannedBook(series, it) }
    matches.firstOrNull { it.second is ScanMatch.InCollection }?.let { return it.second }
    val created = matches.mapNotNull { (book, match) -> (match as? ScanMatch.NewSeries)?.let { book to it } }
    // Le plus sûr : un nom suivi d'un numéro de tome dans le titre du livre (« One-punch man - Tome 11 »).
    val best = created.map { it.second }.let { all ->
        all.firstOrNull { !it.titleIsVolumeTitle && extractVolume(it.bookTitle, it.suggestedTitle) != null }
            ?: all.firstOrNull { !it.titleIsVolumeTitle }
            ?: all.firstOrNull()
    } ?: return null
    val choices = created
        .filter { (_, m) -> m.suggestedTitle.isNotBlank() }
        .map { (book, m) -> SeriesChoice(m.suggestedTitle, m.volume, book.source) }
        .distinctBy { searchKey(it.title) }
    return best.copy(
        // Le numéro d'un autre référentiel complète celui qui n'en a pas.
        volume = best.volume ?: created.firstNotNullOfOrNull { it.second.volume },
        choices = choices.takeIf { it.size > 1 }.orEmpty(),
    )
}

/** Comme [matchScannedBooks], depuis la fiche de [series] : un seul référentiel qui l'y rattache suffit. */
fun matchScannedBooksFor(series: Series, books: List<ScannedBook>): ScanMatch? {
    val matches = books.map { matchScannedBookFor(series, it) }
    return matches.firstOrNull { it is ScanMatch.InCollection } ?: matches.firstOrNull()
}

/** Série de la collection qui porte déjà ce nom (casse, accents et ponctuation ignorés). */
fun seriesNamed(series: List<Series>, title: String): Series? =
    searchKey(title).takeIf { it.isNotBlank() }?.let { key -> series.firstOrNull { searchKey(it.title) == key } }

/**
 * Couverture du livre scanné à proposer pour [series] ; null s'il n'y en a pas ou si c'est déjà la sienne.
 * Elle n'est jamais appliquée sans l'accord de l'utilisateur (case cochée d'office seulement si la série
 * n'a pas de couverture choisie, voir [coverCheckedByDefault]).
 */
fun coverToOffer(series: Series, bookCover: String?): String? = bookCover?.takeIf { it != series.cover }

/** Une couverture choisie à la main n'est remplacée que si l'utilisateur coche la case. */
fun coverCheckedByDefault(series: Series): Boolean = series.cover == null

// « - Tome 45 », « T45 », « Vol. 3 », « 45 » en fin de titre, avec ce qui suit.
private val VOLUME_PART =
    Regex("(?i)[\\s\\-–—,.:]*\\b(tome|tomes|volume|vol|t|n°|n)\\.?\\s*\\d{1,3}\\b.*$|[\\s\\-–—,.:]+\\d{1,3}\\s*$")

/** Titre de série proposé à partir du titre du livre, sans la mention du tome. */
fun suggestSeriesTitle(bookTitle: String): String =
    bookTitle.replace(VOLUME_PART, "").trim().ifBlank { bookTitle.trim() }.take(SeriesRepository.MAX_TITLE_LENGTH)
