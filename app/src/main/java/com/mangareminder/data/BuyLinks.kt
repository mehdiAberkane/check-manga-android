package com.mangareminder.data

import com.mangareminder.releases.SeriesReleases
import java.net.URLEncoder

// --- Liens « Acheter / Chercher chez… », sans dépendance Android (testé en unitaire). ---
// Liens de recherche neutres, sans affiliation ni traqueur (étude MR-70) : rien ne part avant le clic,
// et l'adresse ne contient que l'ISBN, ou le titre et le numéro du tome.

/** Où la recherche va dans l'adresse : paramètre de requête, ou segment du chemin (Cdiscount). */
enum class QueryStyle { PARAMETER, PATH }

/** Édition cherchée : livre papier (par défaut) ou e-book. */
enum class BuyFormat { PAPER, EBOOK }

/**
 * Revendeurs proposés, dans l'ordre du menu. Un gabarit cassé (le site change son format) se corrige
 * ici en une ligne. `{q}` est remplacé par la recherche encodée. [template] cherche le livre papier,
 * [ebookTemplate] l'e-book ; `null` : le revendeur ne vend pas ce format.
 */
enum class Retailer(
    val label: String,
    val template: String?,
    val ebookTemplate: String? = null,
    val style: QueryStyle = QueryStyle.PARAMETER,
) {
    AMAZON("Amazon.fr", "https://www.amazon.fr/s?k={q}&i=stripbooks", "https://www.amazon.fr/s?k={q}&i=digital-text"),
    FNAC("Fnac", "https://www.fnac.com/SearchResult/ResultList.aspx?Search={q}"),
    CDISCOUNT("Cdiscount", "https://www.cdiscount.com/search/10/{q}.html", style = QueryStyle.PATH),
    CULTURA("Cultura", "https://www.cultura.com/search/results?search_query={q}"),
    LESLIBRAIRES("Leslibraires.fr", "https://www.leslibraires.fr/recherche/?q={q}"),
    PLACE_DES_LIBRAIRES(
        "Place des Libraires",
        "https://www.placedeslibraires.fr/listeliv.php?base=allbooks&mots_recherche={q}",
    ),
    MOMOX("Momox (occasion)", "https://www.momox-shop.fr/angebote?searchparam={q}"),
    KOBO("Kobo (e-book)", null, "https://www.kobo.com/fr/fr/search?query={q}"),
    GOOGLE_PLAY("Google Play Livres (e-book)", null, "https://play.google.com/store/search?q={q}&c=books"),
    ;

    fun templateFor(format: BuyFormat): String? = if (format == BuyFormat.EBOOK) ebookTemplate else template

    fun sells(format: BuyFormat): Boolean = templateFor(format) != null
}

/** Un titre plus long ne change rien à la recherche et alourdirait l'adresse. */
const val MAX_BUY_QUERY_TITLE = 100

/** Au-delà, la fenêtre « Acheter » deviendrait une liste interminable. */
const val MAX_BUY_VOLUMES = 50

/**
 * Recherche d'un tome : son ISBN s'il est connu (résultat exact), sinon « <titre> tome <n> ». L'ISBN connu
 * est celui du livre papier : un e-book se cherche par titre.
 */
fun buyQuery(seriesTitle: String, volume: Int, isbn: String?, format: BuyFormat = BuyFormat.PAPER): String =
    isbn?.takeIf { format == BuyFormat.PAPER } ?: "${seriesTitle.trim().take(MAX_BUY_QUERY_TITLE).trim()} tome $volume"

/**
 * Adresse de recherche chez [retailer], toujours en HTTPS, recherche encodée en UTF-8 ; `null` si le
 * revendeur ne vend pas ce format.
 */
fun buyUrl(retailer: Retailer, query: String, format: BuyFormat = BuyFormat.PAPER): String? {
    val template = retailer.templateFor(format) ?: return null
    val encoded = when (retailer.style) {
        QueryStyle.PARAMETER -> URLEncoder.encode(query, "UTF-8")

        // Dans un chemin, « / », « # », « ? » ou « % » casseraient l'adresse : seuls restent lettres,
        // chiffres et espaces (« + », comme dans les adresses du site).
        QueryStyle.PATH -> URLEncoder.encode(
            query.map { if (it.isLetterOrDigit()) it else ' ' }.joinToString("").trim().replace(Regex(" +"), " "),
            "UTF-8",
        )
    }
    return template.replace("{q}", encoded)
}

/** Un tome à acheter, avec son ISBN s'il a été trouvé par la vérification des sorties (MR-71). */
data class BuyVolume(val volume: Int, val isbn: String? = null)

/**
 * Tomes à acheter d'une série, par numéro : les manquants, les nouveautés trouvées (séries surveillées)
 * et, pour une série en cours sans trou, le tome suivant. Rien pour une envie.
 */
fun buyVolumes(series: Series, releases: SeriesReleases?): List<BuyVolume> {
    if (series.wish) return emptyList()
    val found = releases?.releases.orEmpty()
    val newer = if (series.watched) {
        found.map { it.volume }.filter { it > series.lastKnownVolume && it !in series.ownedVolumes }
    } else {
        emptyList()
    }
    val next = (series.lastOwned + 1).takeIf {
        series.totalVolumes == null && series.missingVolumes.isEmpty() && newer.isEmpty() &&
            series.ownedCount > 0 && it <= MAX_VOLUME
    }
    val isbns = found.filter { it.isbn != null }.associate { it.volume to it.isbn }
    return (series.missingVolumes + newer + listOfNotNull(next))
        .distinct()
        .sorted()
        .take(MAX_BUY_VOLUMES)
        .map { BuyVolume(it, isbns[it]) }
}

/** Réglages des liens : revendeur du bouton « Acheter », revendeurs du menu « Chercher chez… », format. */
data class BuyLinkSettings(
    val default: Retailer = Retailer.AMAZON,
    val hidden: Set<Retailer> = emptySet(),
    val format: BuyFormat = BuyFormat.PAPER,
) {
    /** Revendeurs affichés, dans l'ordre ; jamais vide, le revendeur par défaut toujours inclus. */
    val shown: List<Retailer> get() = Retailer.entries.filter { it !in hidden || it == default }

    /**
     * Revendeurs du menu pour le format choisi. Jamais vide : si tous ceux qui vendent ce format sont
     * masqués, ils sont tous proposés.
     */
    val shownForFormat: List<Retailer>
        get() = shown.filter { it.sells(format) }.ifEmpty { Retailer.entries.filter { it.sells(format) } }

    /** Revendeur du bouton : celui par défaut s'il vend ce format, sinon le premier du menu. */
    val defaultForFormat: Retailer get() = default.takeIf { it.sells(format) } ?: shownForFormat.first()

    /** Affiche ou masque un revendeur. Le revendeur par défaut ne se masque pas. */
    fun toggle(retailer: Retailer): BuyLinkSettings = when {
        retailer in hidden -> copy(hidden = hidden - retailer)
        retailer == default -> this
        else -> copy(hidden = hidden + retailer)
    }

    /** Nouveau revendeur par défaut, affiché d'office. */
    fun withDefault(retailer: Retailer): BuyLinkSettings = copy(default = retailer, hidden = hidden - retailer)
}

/**
 * Relit les réglages enregistrés (préférences, hors `series.json`). Une valeur inconnue est ignorée :
 * un revendeur retiré dans une version suivante ne casse rien, un revendeur ajouté est affiché.
 */
fun buyLinkSettingsFrom(default: String?, hidden: String?, format: String? = null): BuyLinkSettings {
    fun parse(name: String) = Retailer.entries.firstOrNull { it.name == name.trim() }
    val d = default?.let { parse(it) } ?: Retailer.AMAZON
    val h = hidden.orEmpty().split(',').take(Retailer.entries.size * 2).mapNotNull { parse(it) }.toSet() - d
    val f = BuyFormat.entries.firstOrNull { it.name == format?.trim() } ?: BuyFormat.PAPER
    return BuyLinkSettings(d, h, f)
}

/** Valeur enregistrée de [BuyLinkSettings.hidden] : noms séparés par des virgules. */
fun BuyLinkSettings.hiddenValue(): String = hidden.sortedBy { it.ordinal }.joinToString(",") { it.name }
