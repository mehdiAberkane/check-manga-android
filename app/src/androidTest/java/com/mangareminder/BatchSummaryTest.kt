package com.mangareminder

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import com.mangareminder.data.BatchEntry
import com.mangareminder.data.ScanBatch
import com.mangareminder.ui.BatchSummaryDialog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Récapitulatif du scan en série. Le scanner de Google n'est pas pilotable : on affiche la fenêtre
 * directement, avec un scan déjà fait, et on vérifie ses boutons.
 */
class BatchSummaryTest : AppTest() {
    private val batch = ScanBatch(scanning = false)
        .withEntry(BatchEntry.Added(1, "Naruto", 3))
        .withEntry(BatchEntry.Added(1, "Naruto", 4))
        .withEntry(BatchEntry.AlreadyOwned("Naruto", 1))
        .withEntry(BatchEntry.Unrecognized("Livre inconnu"))

    private fun show(batch: ScanBatch, onUndo: () -> Unit = {}, onDone: () -> Unit = {}) {
        val scenario = ActivityScenario.launch(ComponentActivity::class.java)
        scenario.onActivity { activity ->
            activity.setContent { MaterialTheme { BatchSummaryDialog(batch, onUndo, onDone) } }
        }
    }

    @Test
    fun summary_listsEachKindAndOffersToUndoEverything() {
        var undone = false
        show(batch, onUndo = { undone = true })
        awaitText(str(R.string.batch_title))
        awaitText(context.resources.getQuantityString(R.plurals.batch_added, 2, 2))
        awaitText(context.resources.getQuantityString(R.plurals.batch_owned, 1, 1))
        awaitText(context.resources.getQuantityString(R.plurals.batch_unrecognized, 1, 1))
        awaitText("Naruto, 3")
        awaitText("Livre inconnu")

        click(str(R.string.batch_undo))
        compose.waitUntil(TIMEOUT_MS) { undone }
        assertTrue(undone)
    }

    @Test
    fun summary_withNothingAdded_hasNothingToUndo() {
        var done = 0
        show(ScanBatch(scanning = false), onDone = { done++ })
        awaitText(str(R.string.batch_empty))
        assertTrue(compose.onAllNodes(hasText(str(R.string.batch_undo))).fetchSemanticsNodes().isEmpty())

        click(str(R.string.action_ok))
        compose.waitUntil(TIMEOUT_MS) { done == 1 }
        assertEquals(1, done)
    }

    @Test
    fun menu_offersTheBatchScan() {
        launch()
        awaitText(str(R.string.app_name))
        compose.onNodeWithContentDescription(str(R.string.more_options)).performClick()
        awaitText(str(R.string.menu_scan_batch))
    }
}
