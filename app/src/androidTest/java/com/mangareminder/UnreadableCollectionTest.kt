package com.mangareminder

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** series.json abîmé : l'écran bloque tout, le fichier n'est pas touché, une copie est mise de côté. */
class UnreadableCollectionTest : AppTest() {
    private val damaged = "[{\"id\": 1, \"title\": \"Naruto\", "

    private fun file(name: String) = File(context.filesDir, name)

    @Test
    fun damagedFile_blocksTheListAndStaysUntouched() {
        seedRaw(damaged)
        launch()
        awaitText(str(R.string.unreadable_title))
        compose.onNodeWithText(str(R.string.unreadable_start_empty)).assertIsDisplayed()

        assertEquals(damaged, file("series.json").readText())
        val aside = context.filesDir.list().orEmpty().filter { it.startsWith("series.json.corrupt-") }
        assertTrue("copie mise de côté absente : ${context.filesDir.list()?.toList()}", aside.isNotEmpty())
        assertEquals(damaged, file(aside.first()).readText())
    }

    @Test
    fun startEmpty_asksForConfirmationThenOpensAnEmptyCollection() {
        seedRaw(damaged)
        launch()
        click(str(R.string.unreadable_start_empty))
        awaitText(str(R.string.unreadable_start_empty_text))
        click(str(R.string.unreadable_start_empty_confirm))

        awaitText(str(R.string.empty_collection))
    }

    @Test
    fun cancellingTheConfirmation_keepsTheDamagedFile() {
        seedRaw(damaged)
        launch()
        click(str(R.string.unreadable_start_empty))
        awaitText(str(R.string.unreadable_start_empty_text))
        click(str(R.string.action_cancel))

        awaitText(str(R.string.unreadable_title))
        assertEquals(damaged, file("series.json").readText())
    }
}
