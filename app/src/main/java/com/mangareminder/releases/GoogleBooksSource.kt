package com.mangareminder.releases

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import org.json.JSONArray
import org.json.JSONObject

/** Une source de sorties de tomes. D'autres sources (manga-news…) pourront s'ajouter. */
interface ReleaseSource {
    val name: String

    /** @throws IOException si la source ne répond pas. */
    fun search(seriesTitle: String): List<Release>
}

/** Seul hôte de l'API Google Books (recherche des sorties, ISBN). */
val GOOGLE_BOOKS_HOSTS = setOf("www.googleapis.com")

private const val VOLUMES_URL = "https://www.googleapis.com/books/v1/volumes"

/**
 * Adresse d'une recherche Google Books, avec la clé d'API de l'utilisateur s'il en a saisi une.
 * Sans clé, le quota est partagé entre toutes les applis qui appellent l'API ainsi : une recherche
 * peut échouer (429) et sera retentée plus tard.
 * @param query requête déjà encodée (« isbn:… », « intitle:… »), suivie des autres paramètres.
 */
fun googleBooksUrl(query: String, key: String? = GoogleBooksKeyStore.key): URL =
    URL(withApiKey("$VOLUMES_URL?q=$query", key))

object GoogleBooksSource : ReleaseSource {
    override val name = "Google Books"

    override fun search(seriesTitle: String): List<Release> = searchQueries(seriesTitle).flatMap { query ->
        parse(Http.get(googleBooksUrl(query), GOOGLE_BOOKS_HOSTS), seriesTitle)
    }

    /**
     * Séries proposées à l'ajout pour un titre même partiel, lancé à la demande.
     * @throws IOException si la source ne répond pas.
     */
    fun suggest(query: String): List<SeriesSuggestion> =
        groupSeries(searchQueries(query).flatMap { parseFoundBooks(Http.get(googleBooksUrl(it), GOOGLE_BOOKS_HOSTS)) })

    /**
     * Deux recherches par série : par titre, puis libre, qui ramène des tomes que la première oublie.
     * Pas de `orderBy=newest` : avec ce tri, l'API ne renvoie souvent aucun résultat.
     */
    fun searchQueries(seriesTitle: String): List<String> {
        val byTitle = URLEncoder.encode("intitle:\"$seriesTitle\"", "UTF-8")
        val free = URLEncoder.encode(seriesTitle, "UTF-8")
        return listOf(
            "$byTitle&langRestrict=fr&printType=books&maxResults=40",
            "$free&printType=books&maxResults=40",
        )
    }

    /** Essaie une clé (pas forcément enregistrée) avec une petite requête. À appeler hors du fil principal. */
    fun testKey(key: String): KeyTestResult {
        val error = runCatching { Http.get(googleBooksUrl("isbn:9782723489775&maxResults=1", key), GOOGLE_BOOKS_HOSTS) }
            .exceptionOrNull()
        return keyTestResult(error)
    }

    /** Tomes de la série dans une réponse de l'API (sans réseau : testé en unitaire). */
    fun parse(json: String, seriesTitle: String): List<Release> {
        val items = JSONObject(json).optJSONArray("items") ?: return emptyList()
        return (0 until items.length()).mapNotNull { i ->
            val item = items.getJSONObject(i)
            val info = item.optJSONObject("volumeInfo") ?: return@mapNotNull null
            // `langRestrict` n'est pas strict : une édition japonaise aurait d'autres numéros.
            if (info.optString("language") !in setOf("", "fr")) return@mapNotNull null
            val title = listOf(info.optString("title"), info.optString("subtitle"))
                .filter { it.isNotBlank() }
                .joinToString(" - ")
            // seriesInfo.bookDisplayNumber : numéro donné à part, quand Google Books le connaît.
            val displayNumber = info.optJSONObject("seriesInfo")?.optString("bookDisplayNumber")
            val volume = extractVolume(title, seriesTitle, displayNumber) ?: return@mapNotNull null
            Release(
                volume = volume,
                title = title,
                // Parfois suivie d'une heure : « 2026-12-11T00:00:00+01:00 ».
                date = info.optString("publishedDate").substringBefore('T').takeIf { it.matches(RELEASE_DATE) },
                source = name,
                link = info.optString("infoLink").takeIf { isSafeLink(it) },
                cover = normalizeCoverUrl(info.optJSONObject("imageLinks")?.optString("thumbnail")),
                // L'ISBN d'un e-book mènerait les liens d'achat (rayon papier) sur la version numérique.
                isbn = if (isEbook(item)) null else parseIsbnIdentifier(info.optJSONArray("industryIdentifiers")),
            ).sanitized()
        }
    }
}

/** Édition numérique (`saleInfo.isEbook`) : son ISBN n'est pas celui du livre papier. */
fun isEbook(item: JSONObject): Boolean = item.optJSONObject("saleInfo")?.optBoolean("isEbook") == true

/**
 * ISBN d'un livre Google Books (`volumeInfo.industryIdentifiers`) : ISBN_13 d'abord, ISBN_10 sinon.
 * Un identifiant invalide (lettres, longueur, clé de contrôle) est ignoré.
 */
fun parseIsbnIdentifier(identifiers: JSONArray?): String? {
    if (identifiers == null) return null
    val entries = (0 until minOf(identifiers.length(), 10)).mapNotNull { identifiers.optJSONObject(it) }
    return listOf("ISBN_13", "ISBN_10").firstNotNullOfOrNull { type ->
        entries.filter { it.optString("type") == type }.firstNotNullOfOrNull { safeIsbn(it.optString("identifier")) }
    }
}

object Http {
    private const val MAX_BYTES = 2_000_000
    private const val MAX_REDIRECTS = 5

    /**
     * HTTPS uniquement, vers les [hosts] donnés : une adresse ou une redirection vers un autre
     * schéma ou un autre hôte est refusée (même règle que le module de mise à jour).
     * @throws IOException en cas d'erreur réseau, de réponse non 200 ou d'adresse refusée.
     */
    fun get(url: URL, hosts: Set<String>): String = getBytes(url, MAX_BYTES, hosts).toString(Charsets.UTF_8)

    /**
     * Comme [get], en octets, avec une taille maximale donnée (images).
     * @throws IOException en cas d'erreur réseau, de réponse non 200, de réponse trop grosse ou d'adresse refusée.
     */
    fun getBytes(url: URL, maxBytes: Int, hosts: Set<String>): ByteArray {
        var current = requireAllowed(url, hosts)
        repeat(MAX_REDIRECTS + 1) {
            val connection = current.openConnection() as HttpURLConnection
            try {
                // Redirections suivies à la main pour vérifier le schéma de chacune.
                connection.instanceFollowRedirects = false
                connection.connectTimeout = 15_000
                connection.readTimeout = 15_000
                connection.setRequestProperty("User-Agent", "MangaReminder (Android)")
                connection.setRequestProperty("Accept", "application/json, application/xml;q=0.9, image/*")
                when (val code = connection.responseCode) {
                    HttpURLConnection.HTTP_OK -> return connection.inputStream.use { input ->
                        val out = ByteArrayOutputStream()
                        val buffer = ByteArray(8 * 1024)
                        while (true) {
                            val n = input.read(buffer)
                            if (n == -1) break
                            out.write(buffer, 0, n)
                            if (out.size() > maxBytes) throw IOException("Réponse trop volumineuse")
                        }
                        out.toByteArray()
                    }

                    301, 302, 303, 307, 308 ->
                        current = redirectTarget(current, connection.getHeaderField("Location"), hosts)

                    else -> throw HttpStatusException(code)
                }
            } finally {
                connection.disconnect()
            }
        }
        throw IOException("Trop de redirections")
    }

    /** Adresse de la redirection, résolue par rapport à la page courante ; HTTPS et hôte autorisé obligatoires. */
    fun redirectTarget(current: URL, location: String?, hosts: Set<String>): URL {
        if (location.isNullOrBlank()) throw IOException("Redirection sans adresse")
        return requireAllowed(URL(current, location), hosts)
    }

    /** HTTPS, hôte de la liste (« .exemple.org » : ses sous-domaines), sans identifiants ni port exotique. */
    fun requireAllowed(url: URL, hosts: Set<String>): URL {
        requireHttps(url)
        val host = url.host.lowercase()
        val allowed = host in hosts || hosts.any { it.startsWith('.') && host.endsWith(it) }
        if (!allowed || url.userInfo != null || url.port !in setOf(-1, 443)) {
            throw IOException("Hôte non autorisé : ${url.host}")
        }
        return url
    }

    fun requireHttps(url: URL): URL {
        if (!url.protocol.equals(
                "https",
                ignoreCase = true,
            )
        ) {
            throw IOException("Adresse non HTTPS refusée : ${url.protocol}")
        }
        return url
    }
}
