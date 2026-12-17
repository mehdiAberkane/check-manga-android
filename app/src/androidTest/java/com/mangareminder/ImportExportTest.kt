package com.mangareminder

import android.app.Activity
import android.app.Instrumentation.ActivityResult
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.espresso.intent.Intents.intending
import androidx.test.espresso.intent.matcher.IntentMatchers.hasAction
import androidx.test.espresso.intent.rule.IntentsRule
import com.mangareminder.data.Series
import com.mangareminder.data.SeriesRepository
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/**
 * Export et import : le sélecteur de fichiers du système est remplacé par un fichier du dossier de
 * cache de l'application ; tout le reste (écriture, relecture, confirmation, annulation) est réel.
 */
class ImportExportTest : AppTest() {
    @get:Rule
    val intents = IntentsRule()

    private val naruto = Series(id = 1, title = "Naruto", totalVolumes = 5, ownedVolumes = setOf(1, 2))
    private val bleach = Series(id = 2, title = "Bleach", totalVolumes = 3, ownedVolumes = setOf(1))

    private fun cacheFile(name: String) = File(context.cacheDir, name)

    private fun pickFile(action: String, file: File) {
        val result = ActivityResult(Activity.RESULT_OK, Intent().setData(Uri.fromFile(file)))
        intending(hasAction(action)).respondWith(result)
    }

    private fun openMenu(item: String) {
        awaitText(str(R.string.app_name))
        compose.onNodeWithContentDescription(str(R.string.more_options)).performClick()
        click(item)
    }

    @Test
    fun export_writesTheWholeCollection() {
        seed(naruto, bleach)
        val target = cacheFile("export.json")
        pickFile(Intent.ACTION_CREATE_DOCUMENT, target)
        launch()
        openMenu(str(R.string.menu_export))

        awaitText(str(R.string.export_done))
        val exported = SeriesRepository.fromJson(target.readText())
        assertEquals(setOf("Naruto", "Bleach"), exported.map { it.title }.toSet())
        assertEquals(setOf(1, 2), exported.first { it.title == "Naruto" }.ownedVolumes)
    }

    @Test
    fun export_overALongerFile_leavesNothingBehind() {
        seed(naruto)
        // Un fichier plus long que la collection : sa fin ne doit pas rester après l'export.
        val target = cacheFile("export-long.json")
        target.writeText("x".repeat(5_000))
        pickFile(Intent.ACTION_CREATE_DOCUMENT, target)
        launch()
        openMenu(str(R.string.menu_export))

        awaitText(str(R.string.export_done))
        assertEquals(SeriesRepository.toJson(listOf(naruto)), target.readText())
    }

    @Test
    fun import_replace_thenGetTheOldCollectionBack() {
        seed(naruto)
        val backup = cacheFile("backup.json").apply { writeText(SeriesRepository.toJson(listOf(bleach))) }
        pickFile(Intent.ACTION_OPEN_DOCUMENT, backup)
        launch()
        openMenu(str(R.string.menu_import))

        awaitText(str(R.string.import_title))
        click(str(R.string.action_replace))
        awaitText("Bleach")
        compose.waitUntil(TIMEOUT_MS) { compose.onAllNodes(hasText("Naruto")).fetchSemanticsNodes().isEmpty() }
        awaitSaved { saved -> saved.map { it.title } == listOf("Bleach") }

        // L'ancienne collection est gardée de côté : le menu la repropose comme une sauvegarde.
        openMenu(str(R.string.menu_before_import))
        awaitText(str(R.string.import_title))
        click(str(R.string.action_replace))
        awaitText("Naruto")
        awaitSaved { saved -> saved.map { it.title } == listOf("Naruto") }
    }

    @Test
    fun import_merge_keepsEverythingAndAddsTheBackup() {
        seed(naruto)
        val backup = cacheFile("backup.json").apply { writeText(SeriesRepository.toJson(listOf(bleach))) }
        pickFile(Intent.ACTION_OPEN_DOCUMENT, backup)
        launch()
        openMenu(str(R.string.menu_import))

        awaitText(str(R.string.import_title))
        click(str(R.string.action_merge))
        awaitText("Bleach")
        compose.onNodeWithText("Naruto").assertIsDisplayed()
        awaitSaved { saved -> saved.map { it.title }.toSet() == setOf("Naruto", "Bleach") }
    }

    @Test
    fun import_cancel_changesNothing() {
        seed(naruto)
        val backup = cacheFile("backup.json").apply { writeText(SeriesRepository.toJson(listOf(bleach))) }
        pickFile(Intent.ACTION_OPEN_DOCUMENT, backup)
        launch()
        openMenu(str(R.string.menu_import))

        awaitText(str(R.string.import_title))
        click(str(R.string.action_cancel))
        compose.waitUntil(TIMEOUT_MS) {
            compose.onAllNodes(hasText(str(R.string.import_title))).fetchSemanticsNodes().isEmpty()
        }
        compose.onNodeWithText("Naruto").assertIsDisplayed()
        assertEquals(listOf("Naruto"), savedTitles())
    }

    @Test
    fun import_aFileThatIsNotABackup_isRefused() {
        seed(naruto)
        val notABackup = cacheFile("not-a-backup.json").apply { writeText("ceci n'est pas du json") }
        pickFile(Intent.ACTION_OPEN_DOCUMENT, notABackup)
        launch()
        openMenu(str(R.string.menu_import))

        awaitText(str(R.string.import_invalid))
        compose.onNodeWithText("Naruto").assertIsDisplayed()
    }

    @Test
    fun exportCsv_isReadableByASpreadsheetAndNeverAFormula() {
        seed(naruto, Series(id = 3, title = "=1+1", ownedVolumes = setOf(1)), Series(id = 4, title = "Été"))
        val target = cacheFile("collection.csv")
        pickFile(Intent.ACTION_CREATE_DOCUMENT, target)
        launch()
        openMenu(str(R.string.menu_export_csv))

        awaitText(str(R.string.export_done))
        val bytes = target.readBytes()
        // Marque UTF-8 pour que le tableur lise les accents.
        assertEquals(listOf(0xEF, 0xBB, 0xBF), bytes.take(3).map { it.toInt() and 0xFF })
        val lines = bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF").trimEnd().split("\r\n")
        assertEquals(str(R.string.csv_col_title), lines.first().substringBefore(";"))
        assertEquals(4, lines.size)
        assertEquals(true, lines.any { it.startsWith("Naruto;2;") })
        assertEquals(true, lines.any { it.startsWith("Été;") })
        // Un titre « =1+1 » est précédé d'une apostrophe : le tableur l'affiche sans le calculer.
        assertEquals(true, lines.any { it.startsWith("'=1+1;") })
    }
}
