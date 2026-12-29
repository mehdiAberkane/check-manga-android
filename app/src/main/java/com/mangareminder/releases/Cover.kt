package com.mangareminder.releases

import com.mangareminder.data.Series
import java.net.URI
import java.security.MessageDigest

// --- Couvertures, sans dépendance Android (testé en unitaire). ---
// Les adresses viennent de Google Books et d'Open Library, puis de series.json / releases.json (qui peuvent
// venir d'un import) : elles sont revalidées partout où on les lit.

/** Serveurs d'images de Google Books et d'Open Library : seules adresses de couverture acceptées. */
val COVER_HOSTS = setOf("books.google.com", "books.googleusercontent.com", "covers.openlibrary.org")

/**
 * Hôtes contactés pour télécharger une couverture : Open Library redirige une partie des siennes vers
 * les serveurs d'archive.org (ia903200.us.archive.org…).
 */
val COVER_DOWNLOAD_HOSTS = COVER_HOSTS + setOf("archive.org", ".us.archive.org")

private const val MAX_COVER_URL_LENGTH = 1_000

/** Une miniature Google Books fait une dizaine de Ko. */
const val MAX_COVER_BYTES = 500_000

/**
 * Adresse de miniature Google Books utilisable, ou null.
 * Google Books la donne souvent en http:// et avec un effet « page cornée » (edge=curl) :
 * on passe en https et on retire l'effet.
 */
fun normalizeCoverUrl(raw: String?): String? {
    if (raw.isNullOrBlank()) return null
    val url = raw.trim()
        .replaceFirst(Regex("^http://"), "https://")
        .replace("&edge=curl", "")
    return url.takeIf { isSafeCoverUrl(it) }
}

/** HTTPS, hôte de [COVER_HOSTS], sans identifiants ni port exotique, longueur raisonnable. */
fun isSafeCoverUrl(url: String): Boolean {
    if (url.length > MAX_COVER_URL_LENGTH || url.any { it.isWhitespace() }) return false
    return runCatching {
        val uri = URI(url)
        uri.scheme == "https" && uri.host in COVER_HOSTS && uri.userInfo == null && uri.port in setOf(-1, 443)
    }.getOrDefault(false)
}

private val PHOTO_COVER = Regex("photo:[0-9]{1,19}")

/** Référence, dans `series.json`, d'une photo gardée sur ce téléphone (l'image n'est pas dans le fichier). */
fun photoCover(id: Long): String = "photo:$id"

/** Nom du fichier de la photo désignée par [cover], ou null si ce n'est pas une photo. */
fun photoFileName(cover: String): String? =
    cover.takeIf { it.matches(PHOTO_COVER) }?.let { "${it.substringAfter(':')}.jpg" }

/** Couverture qu'une série peut avoir : adresse autorisée, ou photo prise par l'utilisateur. */
fun isSafeCover(cover: String): Boolean = isSafeCoverUrl(cover) || photoFileName(cover) != null

/** Une photo que plus aucune série n'utilise est gardée ce temps-là : une sauvegarde restaurée la retrouve. */
const val UNUSED_PHOTO_KEPT_MS = 30L * 24 * 60 * 60 * 1000

/**
 * Photos à supprimer : celles qu'aucune série n'utilise depuis [UNUSED_PHOTO_KEPT_MS].
 * @param lastUsed dernière date d'utilisation connue, par nom de fichier.
 */
fun photosToDelete(lastUsed: Map<String, Long>, series: List<Series>, now: Long): List<String> {
    val used = series.mapNotNull { it.cover }.mapNotNull(::photoFileName).toSet()
    return lastUsed.filter { (name, at) -> name !in used && now - at > UNUSED_PHOTO_KEPT_MS }.keys.toList()
}

/** Nom du fichier de cache d'une couverture : empreinte de l'adresse, jamais l'adresse elle-même. */
fun coverCacheName(url: String): String =
    MessageDigest.getInstance("SHA-256").digest(url.toByteArray()).joinToString("") { "%02x".format(it) }

/** Couverture automatique d'une série : celle du plus petit tome trouvé qui en a une (idéalement le tome 1). */
fun SeriesReleases?.autoCover(): String? = this?.releases?.filter { it.cover != null }?.minByOrNull { it.volume }?.cover

/** Une couverture proposée : [volume] est null si le titre du livre ne donne pas de numéro. */
data class CoverChoice(val url: String, val source: String, val title: String, val volume: Int? = null)

/** Couvertures des sorties, une par image, dans l'ordre des tomes. */
fun coverChoices(releases: List<Release>): List<CoverChoice> = mergeChoices(
    releases.mapNotNull { r -> r.cover?.let { CoverChoice(it, r.source, r.title, r.volume) } },
)

/** Sans doublon, dans l'ordre des tomes ; les livres sans numéro à la fin. */
fun mergeChoices(choices: List<CoverChoice>): List<CoverChoice> =
    choices.distinctBy { it.url }.sortedBy { it.volume ?: Int.MAX_VALUE }

/**
 * Fichiers du cache des couvertures à supprimer : ceux qui ne correspondent à aucune couverture
 * encore utile (série ou sortie connue), et les fichiers temporaires laissés par un téléchargement
 * interrompu.
 */
fun coverFilesToDelete(fileNames: Collection<String>, usedUrls: Collection<String>): List<String> {
    val keep = usedUrls.map { coverCacheName(it) }.toSet()
    return fileNames.filter { it !in keep }
}

/** Adresses des couvertures encore utilisées : choisies pour une série, ou trouvées par la surveillance. */
fun usedCoverUrls(series: List<Series>, releases: Map<Long, SeriesReleases>): Set<String> =
    series.mapNotNull { it.cover }.toSet() + releases.values.flatMap { sr -> sr.releases.mapNotNull { it.cover } }
