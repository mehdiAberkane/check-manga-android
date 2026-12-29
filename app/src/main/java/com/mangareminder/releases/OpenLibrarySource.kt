package com.mangareminder.releases

import java.net.URL
import java.net.URLEncoder
import org.json.JSONObject

/**
 * Couvertures d'Open Library (Internet Archive), sans clé, à la demande seulement. Le service autorise
 * l'affichage de ses couvertures et demande d'être cité : la source est écrite sous chaque image.
 * AniList (interdit aux apps de suivi de mangas), Kitsu (API sous conditions) et MangaDex (images refusées
 * hors de son site) ne sont pas utilisés.
 */
object OpenLibrarySource {
    const val NAME = "Open Library"
    val HOSTS = setOf("openlibrary.org")

    private const val MAX_RESULTS = 40

    fun searchUrl(title: String): URL = URL(
        "https://openlibrary.org/search.json?title=${URLEncoder.encode(title, "UTF-8")}" +
            "&lang=fr&limit=$MAX_RESULTS&fields=title,cover_i",
    )

    /** @throws java.io.IOException si Open Library ne répond pas. */
    fun covers(title: String): List<CoverChoice> = parse(Http.get(searchUrl(title), HOSTS), title)

    /** Livres de la série seulement : titre exact, ou suivi d'un numéro de tome (sans réseau : testé en unitaire). */
    fun parse(json: String, seriesTitle: String): List<CoverChoice> {
        val docs = JSONObject(json).optJSONArray("docs") ?: return emptyList()
        return (0 until minOf(docs.length(), MAX_RESULTS)).mapNotNull { i ->
            val doc = docs.optJSONObject(i) ?: return@mapNotNull null
            val id = doc.optLong("cover_i", 0).takeIf { it > 0 } ?: return@mapNotNull null
            val title = doc.optString("title").take(MAX_TITLE)
            val volume = extractVolume(title, seriesTitle)
            if (volume == null && normalizeTitle(title) != normalizeTitle(seriesTitle)) return@mapNotNull null
            CoverChoice("https://covers.openlibrary.org/b/id/$id-M.jpg", NAME, title, volume)
        }
    }

    private const val MAX_TITLE = 200
}
