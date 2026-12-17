package com.mangareminder.releases

import com.mangareminder.data.Series
import java.io.IOException
import org.json.JSONException

// --- Échecs de la vérification des sorties, sans dépendance Android (testé en unitaire). ---

/** Réponse HTTP autre que 200 (le code permet de distinguer un quota épuisé d'une panne). */
class HttpStatusException(val code: Int) : IOException("HTTP $code")

enum class CheckFailure {
    /** HTTP 429 : quota anonyme de Google Books épuisé. Ne se résout pas en quelques secondes. */
    QUOTA,

    /** Pas de réseau, délai dépassé, erreur serveur : un nouvel essai peut réussir. */
    NETWORK,

    /** Réponse illisible. */
    INVALID,
}

fun failureOf(error: Exception): CheckFailure = when {
    error is HttpStatusException && error.code == 429 -> CheckFailure.QUOTA
    error is IOException -> CheckFailure.NETWORK
    else -> CheckFailure.INVALID
}

/** Nouveaux essais au plus, pour une panne passagère ; ensuite, la vérification périodique prend le relais. */
const val MAX_CHECK_RETRIES = 2

/**
 * Faut-il demander un nouvel essai à WorkManager ?
 * Seulement si toutes les séries ont échoué pour une raison passagère (réseau), et pas plus de
 * [MAX_CHECK_RETRIES] fois. Jamais sur un quota épuisé : réessayer à quelques secondes d'écart
 * ne sert à rien et bloquait « Vérifier maintenant ».
 */
fun shouldRetry(failures: List<CheckFailure>, checked: Int, attempt: Int): Boolean = checked > 0 &&
    failures.size == checked &&
    failures.all { it == CheckFailure.NETWORK } &&
    attempt < MAX_CHECK_RETRIES

/**
 * Interroge les séries [watched] (sauf les séries terminées et complètes), celles vérifiées il y a le plus
 * longtemps d'abord : si le quota
 * s'épuise en route, ce sont les autres qui attendent. Au premier dépassement de quota, plus aucune
 * requête n'est envoyée ; les séries restantes sont comptées comme non vérifiées.
 *
 * @return un échec par série non vérifiée.
 */
fun checkSeries(
    watched: List<Series>,
    lastCheckedAt: (Series) -> Long,
    search: (Series) -> List<Release>,
    onFound: (Series, List<Release>) -> Unit,
): List<CheckFailure> {
    val failures = mutableListOf<CheckFailure>()
    val ordered = watched.filterNot { it.skipsReleaseCheck }.sortedBy(lastCheckedAt)
    for ((index, series) in ordered.withIndex()) {
        var failure: CheckFailure? = null
        var found = emptyList<Release>()
        try {
            found = search(series)
        } catch (e: IOException) {
            failure = failureOf(e)
        } catch (e: JSONException) {
            failure = failureOf(e)
        }
        when (failure) {
            null -> onFound(series, found)
            CheckFailure.QUOTA -> return failures + List(ordered.size - index) { CheckFailure.QUOTA }
            else -> failures += failure
        }
    }
    return failures
}

/** Dernier échec, gardé avec sa date pour être affiché même après un redémarrage. */
data class CheckError(val failure: CheckFailure, val failedSeries: Int, val at: Long)

/** Erreur à retenir après une vérification : la plus grave si plusieurs, aucune si tout a réussi. */
fun checkError(failures: List<CheckFailure>, now: Long): CheckError? {
    if (failures.isEmpty()) return null
    val main = when {
        CheckFailure.QUOTA in failures -> CheckFailure.QUOTA
        CheckFailure.NETWORK in failures -> CheckFailure.NETWORK
        else -> CheckFailure.INVALID
    }
    return CheckError(main, failures.size, now)
}
