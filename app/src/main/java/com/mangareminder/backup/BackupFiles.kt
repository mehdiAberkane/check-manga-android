package com.mangareminder.backup

import com.mangareminder.data.Series
import com.mangareminder.data.SeriesRepository
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.time.LocalDate

// --- Noms des fichiers de sauvegarde automatique, sans dépendance Android (testé en unitaire). ---

/** Nombre de versions datées gardées dans le dossier de sauvegarde. */
const val KEPT_BACKUPS = 7

// « .new » : écriture en cours, ou interrompue avant son renommage.
private val BACKUP_NAME = Regex("manga-reminder-(\\d{4}-\\d{2}-\\d{2})(\\.new)?\\.json")

private data class BackupName(val name: String, val day: LocalDate, val temporary: Boolean)

private fun parseBackupName(name: String): BackupName? {
    val match = BACKUP_NAME.matchEntire(name) ?: return null
    val day = runCatching { LocalDate.parse(match.groupValues[1]) }.getOrNull() ?: return null
    return BackupName(name, day, temporary = match.groupValues[2].isNotEmpty())
}

/** Un jour d'avance au plus (changement de fuseau) : au-delà, la date du nom est fausse. */
private fun BackupName.isFromTheFuture(today: LocalDate) = day > today.plusDays(1)

/** Un fichier par jour, réécrit à chaque sauvegarde de la journée : manga-reminder-2026-11-22.json. */
fun backupFileName(day: LocalDate): String = "manga-reminder-$day.json"

/** Fichier écrit et relu avant de prendre le nom [name]. */
fun temporaryBackupName(name: String): String = "${name.removeSuffix(".json")}.new.json"

/**
 * Fichiers à supprimer pour ne garder que les [keep] sauvegardes les plus récentes, et les restes
 * d'écritures interrompues. À appeler après une écriture réussie.
 * Seuls les fichiers nommés exactement comme une sauvegarde automatique sont concernés :
 * le reste du dossier (autres fichiers, exports manuels) n'est jamais touché, pas plus qu'un fichier
 * daté du futur.
 */
fun backupsToDelete(names: Collection<String>, today: LocalDate, keep: Int = KEPT_BACKUPS): List<String> {
    val (temporary, complete) = names.distinct().mapNotNull(::parseBackupName)
        .filterNot { it.isFromTheFuture(today) }
        .partition { it.temporary }
    return (complete.sortedByDescending { it.day }.drop(keep) + temporary).map { it.name }
}

/** Sauvegardes à essayer pour une restauration, de la plus récente à la plus ancienne. */
fun restoreCandidates(names: Collection<String>, today: LocalDate): List<String> = names.mapNotNull(::parseBackupName)
    .filterNot { it.isFromTheFuture(today) }
    .sortedWith(compareByDescending<BackupName> { it.day }.thenBy { it.temporary })
    .map { it.name }

/** Le dossier de sauvegarde, tel que l'écriture et la restauration s'en servent. */
interface BackupFolder {
    fun names(): Set<String>

    /** null : absent, illisible ou trop gros. */
    fun read(name: String): ByteArray?

    /** Crée ou remplace. @throws IOException */
    fun write(name: String, bytes: ByteArray)

    /** @return false si le fichier est toujours là. */
    fun delete(name: String): Boolean

    /** @return false si le fournisseur ne sait pas renommer. */
    fun rename(from: String, to: String): Boolean
}

/**
 * Écrit [bytes] sous [name] sans jamais tronquer la version précédente avant qu'une copie complète
 * existe : fichier temporaire, relu, puis renommé (ou recopié si le dossier ne sait pas renommer).
 * @throws IOException si la sauvegarde n'a pas pu être écrite et relue.
 */
fun writeBackup(folder: BackupFolder, name: String, bytes: ByteArray) {
    val temporary = temporaryBackupName(name)
    folder.writeChecked(temporary, bytes)
    val removed = name !in folder.names() || folder.delete(name)
    if (removed && folder.rename(temporary, name)) return
    folder.writeChecked(name, bytes)
    folder.delete(temporary)
}

private fun BackupFolder.writeChecked(name: String, bytes: ByteArray) {
    write(name, bytes)
    if (!read(name).contentEquals(bytes)) throw IOException("Sauvegarde mal écrite")
}

/** La sauvegarde la plus récente qui se relit entièrement : (nom du fichier, collection). */
fun latestValidBackup(folder: BackupFolder, today: LocalDate): Pair<String, List<Series>>? =
    restoreCandidates(folder.names(), today).firstNotNullOfOrNull { name ->
        val bytes = folder.read(name) ?: return@firstNotNullOfOrNull null
        val series = runCatching { SeriesRepository.fromJson(bytes.toString(Charsets.UTF_8)) }.getOrNull()
        series?.takeIf { it.isNotEmpty() }?.let { name to it }
    }

/** Lit au plus [limit] octets : évite de charger en mémoire un gros fichier choisi par erreur. */
fun InputStream.readAtMost(limit: Int): ByteArray {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(8 * 1024)
    while (true) {
        val n = read(buffer)
        if (n == -1) break
        out.write(buffer, 0, n)
        if (out.size() > limit) throw IOException("Fichier trop volumineux")
    }
    return out.toByteArray()
}
