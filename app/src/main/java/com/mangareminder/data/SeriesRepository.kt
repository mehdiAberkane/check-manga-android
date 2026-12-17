package com.mangareminder.data

import android.content.Context
import com.mangareminder.releases.isSafeCoverUrl
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * Stocke la collection dans un petit fichier JSON privé à l'application.
 * Il est inclus dans la sauvegarde automatique Android (allowBackup).
 */
class SeriesRepository(dir: File) {
    constructor(context: Context) : this(context.filesDir)

    private val file = File(dir, "series.json")

    /**
     * Lit la collection en distinguant « pas encore de fichier » et « fichier illisible ».
     * @param setAside met une copie datée d'un fichier illisible de côté (l'écran le fait ; la
     *   tâche de fond, qui ne fait que lire, non).
     */
    fun load(setAside: Boolean = true): LoadResult {
        if (!file.exists()) return LoadResult.Missing
        return try {
            LoadResult.Ok(fromStorage(file.readText()))
        } catch (e: JSONException) {
            if (setAside) setAsideCorrupt()
            LoadResult.Unreadable
        } catch (e: IOException) {
            if (setAside) setAsideCorrupt()
            LoadResult.Unreadable
        }
    }

    /** Contenu brut du fichier abîmé, pour l'exporter ; null s'il ne peut pas être lu du tout. */
    fun readDamaged(): ByteArray? = runCatching { file.readBytes() }.getOrNull()

    /**
     * Copie datée du fichier illisible (series.json.corrupt-AAAAMMJJ-HHMM), les plus récentes
     * gardées. Le fichier lui-même n'est pas touché : rien n'est écrit tant que l'utilisateur n'a
     * pas choisi quoi faire. Hors sauvegarde Android (seul series.json y est inclus).
     */
    private fun setAsideCorrupt() {
        runCatching {
            file.copyTo(corruptCopy(), overwrite = true)
        }
        pruneCorruptCopies()
    }

    private fun corruptCopy(): File {
        val stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmm"))
        return File(file.parentFile, "$CORRUPT_PREFIX$stamp")
    }

    private fun pruneCorruptCopies() {
        val names = file.parentFile?.list()?.toList().orEmpty()
        corruptCopiesToDelete(names).forEach { File(file.parentFile, it).delete() }
    }

    /**
     * Avant de remplacer un fichier illisible : on le renomme. Contrairement à la copie faite au
     * chargement, cela marche même si son contenu ne peut pas être lu.
     * @throws IOException si le fichier n'a pas pu être mis de côté ; il ne faut alors rien écrire.
     */
    fun moveAsideCorrupt() {
        if (!file.exists()) return
        Files.move(file.toPath(), corruptCopy().toPath(), StandardCopyOption.REPLACE_EXISTING)
        pruneCorruptCopies()
    }

    /** Contenu brut de series.json, ou null s'il n'existe pas. Ne met rien de côté (sauvegarde automatique). */
    fun readRaw(): String? = file.takeIf { it.exists() }?.readText()

    private val beforeImport = File(dir, "series.before-import.json")

    val hasBeforeImport: Boolean get() = beforeImport.exists()

    /** Copie de la collection qu'un import va remplacer (une seule : la dernière). */
    fun saveBeforeImport(series: List<Series>) = writeDurably(beforeImport, toJson(series))

    /** null s'il n'y en a pas ou si elle ne se relit pas. */
    fun readBeforeImport(): List<Series>? = runCatching { fromStorage(beforeImport.readText()) }.getOrNull()

    /** @throws IOException si la collection n'a pas pu être écrite. */
    fun save(series: List<Series>) = writeDurably(file, toJson(series))

    private fun writeDurably(target: File, text: String) {
        val tmp = File(target.parentFile, "${target.name}.tmp")
        FileOutputStream(tmp).use {
            it.write(text.toByteArray())
            it.flush()
            // Sur le disque avant le renommage : après une coupure, pas de fichier vide à la place.
            it.fd.sync()
        }
        // Remplacement atomique : le fichier est soit l'ancienne, soit la nouvelle version.
        // (File.renameTo ne remplace pas un fichier existant sur toutes les plateformes.)
        Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    }

    companion object {
        /** Même format pour le stockage interne et les fichiers exportés. */
        fun toJson(series: List<Series>): String {
            val array = JSONArray()
            series.forEach { s ->
                array.put(
                    JSONObject().apply {
                        put("id", s.id)
                        put("title", s.title)
                        s.totalVolumes?.let { put("total", it) }
                        put("owned", JSONArray(s.ownedVolumes.sorted()))
                        if (s.watched) put("watched", true)
                        s.cover?.let { put("cover", it) }
                        if (s.status != PublicationStatus.ONGOING) put("status", s.status.key)
                        s.rating?.let { put("rating", it) }
                        s.comment?.let { put("comment", it) }
                        s.location?.let { put("location", it) }
                        if (s.wish && s.ownedVolumes.isEmpty()) put("wish", true)
                        s.price?.let { put("price", it) }
                        if (s.volumePrices.isNotEmpty()) {
                            put(
                                "prices",
                                JSONArray().apply {
                                    s.volumePrices.toSortedMap().forEach { (volume, cents) ->
                                        put(JSONObject().put("volume", volume).put("price", cents))
                                    }
                                },
                            )
                        }
                        if (s.bought.isNotEmpty()) {
                            put(
                                "bought",
                                JSONArray().apply {
                                    s.bought.toSortedMap().forEach { (volume, month) ->
                                        put(JSONObject().put("volume", volume).put("month", month))
                                    }
                                },
                            )
                        }
                        if (s.readVolumes.isNotEmpty()) put("read", JSONArray(s.readVolumes.sorted()))
                        if (s.loans.isNotEmpty()) {
                            put(
                                "loans",
                                JSONArray().apply {
                                    s.loans.toSortedMap().forEach { (volume, loan) ->
                                        put(
                                            JSONObject().apply {
                                                put("volume", volume)
                                                put("to", loan.to)
                                                loan.date?.let { put("date", it) }
                                            },
                                        )
                                    }
                                },
                            )
                        }
                    },
                )
            }
            return array.toString()
        }

        /**
         * Lecture d'un fichier venu de l'extérieur (import, restauration) : tout est borné.
         * @throws JSONException si le contenu n'est pas une collection valide.
         */
        fun fromJson(text: String): List<Series> {
            val array = JSONArray(text)
            if (array.length() > MAX_SERIES) throw JSONException("Trop de séries")
            return parse(array).also { series ->
                if (series.any { it.id !in 0..MAX_ID }) throw JSONException("Identifiant invalide")
            }
        }

        /**
         * Lecture de series.json, écrit par l'application elle-même : le nombre de séries, la
         * longueur des titres et les id ne la font pas rejeter (la collection ne doit jamais devenir
         * illisible pour une borne ajoutée après coup).
         * @throws JSONException si le contenu n'est pas une collection.
         */
        fun fromStorage(text: String): List<Series> = parse(JSONArray(text), strictTitles = false)

        /**
         * Les valeurs sont bornées : un total ou un numéro de tome énorme ferait construire
         * une grille gigantesque, et des id en double feraient planter les listes Compose.
         */
        private fun parse(array: JSONArray, strictTitles: Boolean = true): List<Series> {
            val series = (0 until array.length()).map { i ->
                val o = array.getJSONObject(i)
                val title = o.getString("title").trim()
                if (title.isEmpty() || (strictTitles && title.length > MAX_TITLE_LENGTH)) {
                    throw JSONException("Titre invalide")
                }
                val total = if (o.has("total")) o.getInt("total") else null
                if (total != null && total !in 1..MAX_VOLUME) throw JSONException("Total invalide")
                val owned = o.getJSONArray("owned")
                val volumes = (0 until owned.length()).map { owned.getInt(it) }.toSet()
                if (volumes.any { it !in 1..MAX_VOLUME }) throw JSONException("Tome invalide")
                Series(
                    id = o.getLong("id"),
                    title = title,
                    totalVolumes = total,
                    ownedVolumes = volumes,
                    watched = o.optBoolean("watched", false),
                    // Champ facultatif : une adresse invalide est ignorée plutôt que de refuser la sauvegarde.
                    cover = o.optString("cover").takeIf { isSafeCoverUrl(it) },
                    // Champ facultatif : absent ou inconnu, la série est en cours de parution.
                    status = PublicationStatus.fromKey(o.optString("status")),
                    rating = rating(o, strict = strictTitles),
                    comment = text(o, "comment", MAX_COMMENT_LENGTH, strict = strictTitles),
                    location = text(o, "location", MAX_LOCATION_LENGTH, strict = strictTitles),
                    // Champ facultatif ; une envie qui possède déjà un tome n'en est plus une.
                    wish = o.optBoolean("wish", false) && volumes.isEmpty(),
                    price = price(o, "price", strict = strictTitles),
                    volumePrices = volumePrices(o, strict = strictTitles),
                    bought = bought(o, volumes, strict = strictTitles),
                    readVolumes = readVolumes(o, volumes),
                    loans = loans(o, volumes),
                )
            }
            if (series.distinctBy { it.id }.size != series.size) throw JSONException("Identifiants en double")
            return series
        }

        /**
         * Champ facultatif « rating » : un fichier importé (strict) hors de 1 à 5 est refusé ; la lecture de
         * series.json l'ignore plutôt que de rendre la collection illisible.
         */
        private fun rating(o: JSONObject, strict: Boolean): Int? {
            if (o.isNull("rating")) return null
            val value = o.getInt("rating")
            if (value in 1..MAX_RATING) return value
            if (strict) throw JSONException("Note invalide")
            return null
        }

        /** Prix facultatif en centimes : hors de 0 à [MAX_PRICE_CENTS], refusé à l'import, ignoré à la lecture de series.json. */
        private fun price(o: JSONObject, key: String, strict: Boolean): Int? {
            if (o.isNull(key)) return null
            val value = o.getInt(key)
            if (value in 0..MAX_PRICE_CENTS) return value
            if (strict) throw JSONException("Prix invalide")
            return null
        }

        /** Champ facultatif « prices » : un prix par tome (1 à [MAX_VOLUME]). */
        private fun volumePrices(o: JSONObject, strict: Boolean): Map<Int, Int> {
            val array = o.optJSONArray("prices") ?: return emptyMap()
            if (array.length() > MAX_VOLUME) throw JSONException("Trop de prix")
            val result = mutableMapOf<Int, Int>()
            for (i in 0 until array.length()) {
                val p = array.getJSONObject(i)
                val volume = p.getInt("volume")
                if (volume !in 1..MAX_VOLUME) throw JSONException("Tome de prix invalide")
                price(p, "price", strict)?.let { result[volume] = it }
            }
            return result
        }

        /** Champ facultatif « bought » : mois d'achat des tomes possédés ; un mois invalide est refusé à l'import, ignoré sinon. */
        private fun bought(o: JSONObject, owned: Set<Int>, strict: Boolean): Map<Int, String> {
            val array = o.optJSONArray("bought") ?: return emptyMap()
            if (array.length() > MAX_VOLUME) throw JSONException("Trop de dates d'achat")
            val result = mutableMapOf<Int, String>()
            for (i in 0 until array.length()) {
                val b = array.getJSONObject(i)
                val volume = b.getInt("volume")
                if (volume !in 1..MAX_VOLUME) throw JSONException("Tome acheté invalide")
                val month = b.getString("month")
                if (!isValidMonth(month)) {
                    if (strict) throw JSONException("Mois d'achat invalide")
                    continue
                }
                if (volume in owned) result[volume] = month
            }
            return result
        }

        /** Champ texte facultatif : trop long, refusé à l'import (strict), coupé à la lecture de series.json. */
        private fun text(o: JSONObject, key: String, max: Int, strict: Boolean): String? {
            if (o.isNull(key)) return null
            val value = o.getString(key).trim()
            if (strict && value.length > max) throw JSONException("Texte trop long : $key")
            return value.cleaned(max)
        }

        /** Champ facultatif « read » ; seuls les tomes possédés sont gardés. */
        private fun readVolumes(o: JSONObject, owned: Set<Int>): Set<Int> {
            val array = o.optJSONArray("read") ?: return emptySet()
            val read = (0 until array.length()).map { array.getInt(it) }.toSet()
            if (read.any { it !in 1..MAX_VOLUME }) throw JSONException("Tome lu invalide")
            return read intersect owned
        }

        /** Champ facultatif « loans » ; seuls les tomes possédés sont gardés. */
        private fun loans(o: JSONObject, owned: Set<Int>): Map<Int, Loan> {
            val array = o.optJSONArray("loans") ?: return emptyMap()
            if (array.length() > MAX_VOLUME) throw JSONException("Trop de prêts")
            val result = mutableMapOf<Int, Loan>()
            for (i in 0 until array.length()) {
                val l = array.getJSONObject(i)
                val volume = l.getInt("volume")
                if (volume !in 1..MAX_VOLUME) throw JSONException("Tome prêté invalide")
                val to = l.getString("to").trim()
                if (to.isEmpty() || to.length > MAX_BORROWER_LENGTH) throw JSONException("Nom de prêt invalide")
                if (volume in owned) result[volume] = Loan(to, loanDate(l.optString("date")))
            }
            return result
        }

        const val CORRUPT_PREFIX = "series.json.corrupt-"
        const val KEPT_CORRUPT_COPIES = 5

        /** Copies de côté à supprimer pour n'en garder que les plus récentes (le nom est trié par date). */
        fun corruptCopiesToDelete(names: Collection<String>, keep: Int = KEPT_CORRUPT_COPIES): List<String> =
            names.filter { it.matches(CORRUPT_NAME) }.sortedDescending().drop(keep)

        private val CORRUPT_NAME = Regex("series\\.json\\.corrupt-\\d{8}-\\d{4}")

        const val MAX_SERIES = 5_000
        const val MAX_TITLE_LENGTH = 200

        /** Plus grand id accepté à l'import : loin du débordement quand on en attribue un nouveau. */
        const val MAX_ID = Long.MAX_VALUE / 2

        /**
         * Une vraie sauvegarde fait quelques dizaines de Ko. Large exprès : l'export d'une collection
         * de [MAX_SERIES] séries (environ 1 à 2 Mo) doit pouvoir être réimporté.
         */
        const val MAX_BACKUP_BYTES = 5_000_000
    }
}

/** Résultat de la lecture de series.json. */
sealed interface LoadResult {
    /** Pas encore de fichier : première ouverture, collection vide. */
    data object Missing : LoadResult
    data class Ok(val series: List<Series>) : LoadResult

    /** JSON invalide ou lecture impossible : ne rien écrire tant que l'utilisateur n'a pas choisi. */
    data object Unreadable : LoadResult
}
