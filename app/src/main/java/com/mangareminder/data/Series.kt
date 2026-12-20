package com.mangareminder.data

import java.text.Collator
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/** Où en est la parution de la série (choix de l'utilisateur). */
enum class PublicationStatus(val key: String) {
    ONGOING("ongoing"),
    FINISHED("finished"),
    PAUSED("paused"),
    ;

    companion object {
        /** Relit la valeur enregistrée ; en cours si elle manque (ancienne sauvegarde) ou est inconnue. */
        fun fromKey(key: String?): PublicationStatus = entries.firstOrNull { it.key == key } ?: ONGOING
    }
}

data class Series(
    val id: Long,
    val title: String,
    /** Nombre de tomes parus, ou null si la série est en cours / inconnue. */
    val totalVolumes: Int? = null,
    val ownedVolumes: Set<Int> = emptySet(),
    /** Surveillance des sorties : l'app cherche régulièrement les nouveaux tomes. */
    val watched: Boolean = false,
    /** Couverture choisie (miniature Google Books) ; null : couverture automatique, s'il y en a une. */
    val cover: String? = null,
    /** Tomes lus, parmi les tomes possédés. */
    val readVolumes: Set<Int> = emptySet(),
    /** Tomes prêtés, parmi les tomes possédés : à qui et depuis quand. */
    val loans: Map<Int, Loan> = emptyMap(),
    val status: PublicationStatus = PublicationStatus.ONGOING,
    /** Note personnelle de 1 à 5, ou null : pas notée. */
    val rating: Int? = null,
    /** Commentaire libre (au plus [MAX_COMMENT_LENGTH] caractères). */
    val comment: String? = null,
    /** Où la série est rangée (« étagère du salon »), au plus [MAX_LOCATION_LENGTH] caractères. */
    val location: String? = null,
    /** Envie : série qu'on veut commencer sans en posséder aucun tome ; hors des statistiques et des achats. */
    val wish: Boolean = false,
    /** Prix d'un tome, en centimes, ou null : inconnu. */
    val price: Int? = null,
    /** Prix propres à certains tomes (édition spéciale, promotion), en centimes ; ils l'emportent sur [price]. */
    val volumePrices: Map<Int, Int> = emptyMap(),
    /** Mois d'achat (« 2026-12 ») des tomes cochés dans l'app, parmi les tomes possédés. */
    val bought: Map<Int, String> = emptyMap(),
) {
    val details: SeriesDetails
        get() = SeriesDetails(
            status,
            rating,
            comment,
            location,
            wish,
            canWish = ownedVolumes.isEmpty(),
            price = price,
        )

    /** Prix du tome : le sien s'il en a un, sinon celui de la série ; null si aucun n'est connu. */
    fun priceOf(volume: Int): Int? = volumePrices[volume] ?: price

    fun withDetails(details: SeriesDetails): Series = copy(
        status = details.status,
        rating = details.rating,
        comment = details.comment,
        location = details.location,
        // Une série dont on possède un tome n'est plus une envie.
        wish = details.wish && ownedVolumes.isEmpty(),
        price = details.price,
    )

    /** Un tome de plus possédé : l'envie devient une série de la collection. */
    fun withOwned(volumes: Collection<Int>, month: String? = null): Series = copy(
        ownedVolumes = ownedVolumes + volumes,
        wish = wish && volumes.isEmpty(),
        // Le mois d'achat n'est noté que pour les tomes qui entrent dans la collection.
        bought = if (month == null) bought else bought + volumes.filter { it !in ownedVolumes }.associateWith { month },
    )

    /** Prix propre à un tome ; null : il reprend celui de la série. */
    fun withVolumePrice(volume: Int, cents: Int?): Series = when {
        volume !in 1..MAX_VOLUME -> this
        cents == null -> copy(volumePrices = volumePrices - volume)
        cents in 0..MAX_PRICE_CENTS -> copy(volumePrices = volumePrices + (volume to cents))
        else -> this
    }

    val ownedCount: Int get() = ownedVolumes.size

    /** Terminée et complète : plus rien ne peut sortir, la recherche de sorties (quota Google Books) l'ignore. */
    val skipsReleaseCheck: Boolean get() = status == PublicationStatus.FINISHED && isComplete

    /** Retire un tome de la collection, avec son statut de lecture et son prêt. */
    fun withoutVolume(volume: Int): Series = copy(
        ownedVolumes = ownedVolumes - volume,
        readVolumes = readVolumes - volume,
        loans = loans - volume,
        bought = bought - volume,
    )

    /** Lu / pas lu ; sans effet sur un tome non possédé. */
    fun withRead(volume: Int, read: Boolean): Series = when {
        volume !in ownedVolumes -> this
        read -> copy(readVolumes = readVolumes + volume)
        else -> copy(readVolumes = readVolumes - volume)
    }

    /** Prête un tome possédé ; un nom vide ou trop long est refusé (pas de changement). */
    fun withLoan(volume: Int, to: String, date: String?): Series {
        val name = to.trim()
        if (volume !in ownedVolumes || name.isEmpty() || name.length > MAX_BORROWER_LENGTH) return this
        return copy(loans = loans + (volume to Loan(name, date)))
    }

    fun withoutLoan(volume: Int): Series = copy(loans = loans - volume)

    val lastOwned: Int get() = ownedVolumes.maxOrNull() ?: 0

    /** Dernier tome connu de l'utilisateur : possédé ou compté dans le total. */
    val lastKnownVolume: Int get() = maxOf(lastOwned, totalVolumes ?: 0)

    val isComplete: Boolean
        get() = totalVolumes != null && (1..totalVolumes).all { it in ownedVolumes }

    /** Jusqu'au total si on le connaît, sinon les trous avant le dernier tome possédé. */
    val missingVolumes: List<Int>
        get() = (1..(totalVolumes ?: lastOwned)).filterNot { it in ownedVolumes }
}

/** Ce que l'utilisateur renseigne en modifiant une série, en plus du titre et du nombre de tomes. */
data class SeriesDetails(
    val status: PublicationStatus = PublicationStatus.ONGOING,
    val rating: Int? = null,
    val comment: String? = null,
    val location: String? = null,
    val wish: Boolean = false,
    /** Faux dès qu'un tome est possédé : l'envie n'a plus de sens (voir [Series.withDetails]). */
    val canWish: Boolean = true,
    val price: Int? = null,
) {
    /** Valeurs bornées : note hors de 1 à 5 ignorée, textes nettoyés et coupés, texte vide : aucun. */
    fun normalized(): SeriesDetails = copy(
        rating = rating?.takeIf { it in 1..MAX_RATING },
        comment = comment.cleaned(MAX_COMMENT_LENGTH),
        location = location.cleaned(MAX_LOCATION_LENGTH),
        price = price?.takeIf { it in 0..MAX_PRICE_CENTS },
    )
}

/** Texte nettoyé et coupé à [max] caractères ; null s'il est vide. */
fun String?.cleaned(max: Int): String? = this?.trim()?.take(max)?.trim()?.ifEmpty { null }

const val MAX_RATING = 5
const val MAX_COMMENT_LENGTH = 500
const val MAX_LOCATION_LENGTH = 60

/** Formate une liste de tomes en plages compactes : [1, 2, 3, 5, 7, 8] -> "1-3, 5, 7-8". */
fun formatVolumes(volumes: Collection<Int>): String {
    val sorted = volumes.sorted()
    if (sorted.isEmpty()) return ""
    val ranges = mutableListOf<String>()
    var start = sorted.first()
    var end = start
    for (v in sorted.drop(1)) {
        if (v == end + 1) {
            end = v
        } else {
            ranges += if (start == end) "$start" else "$start-$end"
            start = v
            end = v
        }
    }
    ranges += if (start == end) "$start" else "$start-$end"
    return ranges.joinToString(", ")
}

/** Lit une saisie du type "1-12, 15 17" ; renvoie null si elle est invalide. */
fun parseVolumes(input: String): Set<Int>? {
    val parts = input
        .replace(Regex("\\s*-\\s*"), "-")
        .split(',', ';', ' ')
        .filter { it.isNotBlank() }
    if (parts.isEmpty()) return null

    val result = mutableSetOf<Int>()
    for (part in parts) {
        val bounds = part.split('-')
        when (bounds.size) {
            1 -> result += bounds[0].toIntOrNull()?.takeIf { it in 1..MAX_VOLUME } ?: return null

            2 -> {
                val from = bounds[0].toIntOrNull() ?: return null
                val to = bounds[1].toIntOrNull() ?: return null
                if (from < 1 || to < from || to > MAX_VOLUME) return null
                result += from..to
            }

            else -> return null
        }
    }
    return result
}

const val MAX_VOLUME = 999

/**
 * Id libre pour une nouvelle série : [wanted] (l'heure), sinon juste après le plus grand déjà pris.
 * Ne déborde pas, même avec un id énorme venu d'une ancienne sauvegarde.
 */
fun freeSeriesId(used: Set<Long>, wanted: Long): Long {
    val max = used.maxOrNull() ?: 0
    var id = if (max < SeriesRepository.MAX_ID) maxOf(wanted, max + 1) else wanted
    while (id in used) id++
    return id
}

const val MAX_BORROWER_LENGTH = 50

/**
 * Remet une série supprimée dans la collection. Si une série du même id est revenue entre-temps
 * (import…), on ne crée pas de doublon : les id doivent rester uniques.
 */
fun restoreSeries(current: List<Series>, deleted: Series): List<Series> =
    if (current.any { it.id == deleted.id }) current else current + deleted

/** Prêt d'un tome : à qui (nom libre) et depuis quand (« 2026-11-22 », facultatif). */
data class Loan(val to: String, val date: String? = null)

private val LOAN_DATE = Regex("\\d{4}-\\d{2}-\\d{2}")

/** Date de prêt au format attendu, sinon null. */
fun loanDate(raw: String?): String? = raw?.takeIf { it.matches(LOAN_DATE) }

/**
 * Clé de recherche et de tri d'un titre : minuscules, sans accents, ponctuation (dont l'apostrophe
 * typographique ’) remplacée par une espace. Les lettres de tous les alphabets sont gardées.
 * "L’Attaque des Titans" -> "l attaque des titans", "Dédé" -> "dede".
 */
fun searchKey(text: String): String {
    searchKeys[text]?.let { return it }
    // Borne large : les titres d'une collection pleine et quelques saisies de recherche.
    if (searchKeys.size >= MAX_CACHED_KEYS) searchKeys.clear()
    return computeSearchKey(text).also { searchKeys[text] = it }
}

/** Clés déjà calculées : le tri et la recherche les redemandent à chaque comparaison et à chaque frappe. */
private val searchKeys = ConcurrentHashMap<String, String>()

private const val MAX_CACHED_KEYS = 20_000

/** Comme [searchKey], sans cache : pour un texte lu une seule fois (description d'un livre). */
internal fun computeSearchKey(text: String): String = Normalizer.normalize(
    Normalizer.normalize(text, Normalizer.Form.NFD).replace(DIACRITICS, ""),
    Normalizer.Form.NFC,
)
    .lowercase(Locale.ROOT)
    .replace(NOT_LETTER_OR_DIGIT, " ")
    .trim()

/** Vrai si le titre contient la recherche, sans tenir compte des accents, de la casse ni de la ponctuation. */
fun matchesSearch(title: String, query: String): Boolean = searchKey(title).contains(searchKey(query))

/**
 * Ordre alphabétique français : « Été » entre « E » et « F », pas après « Z ».
 * Nouveau comparateur à chaque appel : un Collator ne doit pas être partagé entre threads.
 */
fun seriesOrder(): Comparator<Series> {
    val collator = Collator.getInstance(Locale.FRENCH)
    return compareBy<Series, String>(collator) { searchKey(it.title) }
        .thenBy(collator) { it.title }
        .thenBy { it.id }
}

// Accents latins seulement (é, è, ç…) : les marques des autres écritures (ex. le maru de ピ)
// font partie de la lettre et sont recomposées par NFC.
private val DIACRITICS = Regex("[\\u0300-\\u036f]+")
private val NOT_LETTER_OR_DIGIT = Regex("[^\\p{L}\\p{N}]+")
