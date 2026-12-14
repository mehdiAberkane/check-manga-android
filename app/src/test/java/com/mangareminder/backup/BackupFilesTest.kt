package com.mangareminder.backup

import com.mangareminder.data.Series
import com.mangareminder.data.SeriesRepository
import java.io.IOException
import java.time.LocalDate
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class BackupFilesTest {

    private val today = LocalDate.of(2026, 11, 22)

    @Test
    fun `un fichier par jour`() {
        assertEquals("manga-reminder-2026-11-22.json", backupFileName(LocalDate.of(2026, 11, 22)))
    }

    @Test
    fun `seules les sauvegardes au-delà des plus récentes sont supprimées`() {
        val days = (1..10).map { backupFileName(LocalDate.of(2026, 11, it)) }
        assertEquals(
            listOf(
                "manga-reminder-2026-11-03.json",
                "manga-reminder-2026-11-02.json",
                "manga-reminder-2026-11-01.json",
            ),
            backupsToDelete(days.shuffled(), today),
        )
        assertEquals(emptyList<String>(), backupsToDelete(days.take(KEPT_BACKUPS), today))
        assertEquals(listOf("manga-reminder-2026-11-01.json"), backupsToDelete(days.take(3), today, keep = 2))
    }

    @Test
    fun `les autres fichiers du dossier ne sont jamais touchés`() {
        val others = listOf(
            "manga-reminder-sauvegarde.json",
            "manga-reminder-2026-11-22.json.bak",
            "manga-reminder-2026-13-40.json",
            "copie manga-reminder-2026-11-01.json",
            "manga-reminder-2026-11-01.JSON",
            "notes.txt",
        )
        assertEquals(emptyList<String>(), backupsToDelete(others, today, keep = 0))
        // Le seul fichier valide de la liste, avec keep = 0, est supprimé ; le reste non.
        assertEquals(
            listOf("manga-reminder-2026-11-02.json"),
            backupsToDelete(others + "manga-reminder-2026-11-02.json", today, keep = 0),
        )
    }

    @Test
    fun `sauvegardes essayées de la plus récente à la plus ancienne, sans les dates futures`() {
        val names = listOf(
            "manga-reminder-2026-11-20.json",
            "notes.txt",
            "manga-reminder-9999-12-31.json",
            "manga-reminder-2026-11-22.new.json",
            "manga-reminder-2026-11-22.json",
            "manga-reminder-2026-11-21.json",
        )
        assertEquals(
            listOf(
                "manga-reminder-2026-11-22.json",
                "manga-reminder-2026-11-22.new.json",
                "manga-reminder-2026-11-21.json",
                "manga-reminder-2026-11-20.json",
            ),
            restoreCandidates(names, today),
        )
        // Le fichier daté du futur n'est ni compté ni supprimé ; le reste d'écriture interrompue, si.
        assertEquals(listOf("manga-reminder-2026-11-22.new.json"), backupsToDelete(names, today, keep = 3))
    }

    @Test
    fun `restauration quand la dernière sauvegarde est tronquée`() {
        val folder = FakeFolder()
        folder.files["manga-reminder-2026-11-21.json"] = json
        folder.files["manga-reminder-2026-11-22.json"] = json.copyOf(json.size / 2)
        folder.files["manga-reminder-9999-12-31.json"] =
            SeriesRepository.toJson(listOf(Series(9, "Futur"))).toByteArray()
        val (name, series) = latestValidBackup(folder, today)!!
        assertEquals("manga-reminder-2026-11-21.json", name)
        assertEquals(listOf(Series(1, "Naruto")), series)
    }

    @Test
    fun `écriture par fichier temporaire, avec ou sans renommage`() {
        listOf(true, false).forEach { canRename ->
            val folder = FakeFolder(canRename)
            folder.files["manga-reminder-2026-11-22.json"] = ByteArray(1)
            writeBackup(folder, "manga-reminder-2026-11-22.json", json)
            assertEquals(setOf("manga-reminder-2026-11-22.json"), folder.names())
            assertArrayEquals(json, folder.read("manga-reminder-2026-11-22.json"))
        }
    }

    @Test
    fun `écriture interrompue, la version précédente reste intacte`() {
        val folder = FakeFolder(truncate = true)
        folder.files["manga-reminder-2026-11-22.json"] = json
        assertThrows(IOException::class.java) { writeBackup(folder, "manga-reminder-2026-11-22.json", ByteArray(10)) }
        assertArrayEquals(json, folder.read("manga-reminder-2026-11-22.json"))
    }

    private val json = SeriesRepository.toJson(listOf(Series(1, "Naruto"))).toByteArray()

    private class FakeFolder(private val canRename: Boolean = true, private val truncate: Boolean = false) :
        BackupFolder {
        val files = mutableMapOf<String, ByteArray>()
        override fun names(): Set<String> = files.keys.toSet()
        override fun read(name: String): ByteArray? = files[name]
        override fun write(name: String, bytes: ByteArray) {
            files[name] = if (truncate) bytes.copyOf(bytes.size / 2) else bytes
        }
        override fun delete(name: String): Boolean {
            files.remove(name)
            return true
        }
        override fun rename(from: String, to: String): Boolean {
            if (canRename) files[to] = files.remove(from)!!
            return canRename
        }
    }
}
