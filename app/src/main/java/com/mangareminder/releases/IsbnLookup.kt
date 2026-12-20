package com.mangareminder.releases

import com.mangareminder.data.SOURCE_GOOGLE_BOOKS
import com.mangareminder.data.ScannedBook
import com.mangareminder.data.parseBnfBook
import com.mangareminder.data.parseIsbnBook
import java.io.IOException
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/** Seul hôte du catalogue de la BnF (recherche par ISBN, sans clé ni quota). */
val BNF_HOSTS = setOf("catalogue.bnf.fr")

/** Notice de la BnF pour un ISBN déjà vérifié par `normalizeIsbn` (chiffres et X seulement). */
fun bnfIsbnUrl(isbn: String): URL {
    require(isbn.all { it.isDigit() || it == 'X' }) { "ISBN non normalisé" }
    return URL(
        "https://catalogue.bnf.fr/api/SRU?version=1.2&operation=searchRetrieve" +
            "&query=bib.isbn%20adj%20%22$isbn%22&recordSchema=dublincore&maximumRecords=1",
    )
}

/**
 * Le livre d'un ISBN selon chaque référentiel, interrogés en même temps : Google Books (couverture, numéro
 * donné à part) et la BnF (titre « Série. 11 », fiable pour les éditions françaises, sans quota).
 * Un référentiel en panne est ignoré.
 * @throws IOException si aucun référentiel n'a répondu.
 */
suspend fun lookupIsbnBooks(isbn: String): List<ScannedBook> = coroutineScope {
    val google = async(Dispatchers.IO) {
        runCatching {
            parseIsbnBook(
                Http.get(googleBooksUrl("isbn:$isbn"), GOOGLE_BOOKS_HOSTS),
            )?.copy(source = SOURCE_GOOGLE_BOOKS)
        }
    }
    val bnf = async(Dispatchers.IO) { runCatching { parseBnfBook(Http.get(bnfIsbnUrl(isbn), BNF_HOSTS)) } }
    val results = listOf(google.await(), bnf.await())
    if (results.all {
            it.isFailure
        }
    ) {
        throw IOException("Aucun référentiel n'a répondu", results.first().exceptionOrNull())
    }
    results.mapNotNull { it.getOrNull() }
}
