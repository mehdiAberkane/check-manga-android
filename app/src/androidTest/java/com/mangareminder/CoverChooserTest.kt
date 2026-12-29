package com.mangareminder

import android.graphics.Bitmap
import android.media.ExifInterface
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import com.mangareminder.releases.CoverChoice
import com.mangareminder.ui.CoverCache
import com.mangareminder.ui.CoverChooserDialog
import com.mangareminder.ui.CoverSearch
import com.mangareminder.ui.PhotoCovers
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Choix d'une couverture : fenêtre affichée directement (sans réseau), et copie d'une photo. */
class CoverChooserTest : AppTest() {
    private var search by mutableStateOf<CoverSearch>(CoverSearch.Results(emptyList(), listOf("Google Books")))
    private val calls = mutableListOf<String?>()

    private fun show() {
        ActivityScenario.launch(ComponentActivity::class.java).onActivity { activity ->
            activity.setContent {
                MaterialTheme {
                    CoverChooserDialog(
                        search = search,
                        seriesTitle = "Pline",
                        hasChosenCover = false,
                        onSearch = { calls += "search:$it" },
                        onChoose = { calls += it },
                        onTakePhoto = { calls += "camera" },
                        onPickImage = { calls += "gallery" },
                        onDismiss = {},
                    )
                }
            }
        }
    }

    @Test
    fun correctedTitle_isSearched_andAFoundCoverIsChosen() {
        show()
        awaitText(str(R.string.cover_source_failed, "Google Books"))
        awaitText(str(R.string.cover_none_found))
        compose.onNode(hasSetTextAction()).performTextReplacement("Plinivs")
        compose.onNodeWithContentDescription(str(R.string.cover_search_action)).performClick()
        compose.waitUntil(TIMEOUT_MS) { calls.isNotEmpty() }
        assertEquals("search:Plinivs", calls.single())

        val url = "https://covers.openlibrary.org/b/id/1-M.jpg"
        compose.runOnUiThread {
            search = CoverSearch.Results(listOf(CoverChoice(url, "Open Library", "Plinivs 2", 2)))
        }
        awaitText("Open Library")
        click(str(R.string.volume_n, 2))
        compose.waitUntil(TIMEOUT_MS) { calls.size == 2 }
        assertEquals(url, calls.last())
    }

    @Test
    fun photoAndGallery_areOffered_whenNothingIsFound() {
        show()
        click(str(R.string.cover_take_photo))
        click(str(R.string.cover_pick_image))
        compose.waitUntil(TIMEOUT_MS) { calls.size == 2 }
        assertEquals(listOf<String?>("camera", "gallery"), calls)
    }

    /** Photo couchée de 1600 × 1000 : réduite, redressée, et relue depuis les fichiers de l'app. */
    @Test
    fun photo_isReducedAndTurned_andKeptInAppFiles() = runBlocking {
        val source = File(context.cacheDir, "source.jpg")
        source.outputStream().use {
            Bitmap.createBitmap(1600, 1000, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 90, it)
        }
        ExifInterface(source.path).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
            saveAttributes()
        }
        val cover = PhotoCovers.save(context, Uri.fromFile(source))!!
        val file = PhotoCovers.file(context, cover)!!
        assertTrue(file.path.startsWith(context.filesDir.path))
        val image = CoverCache.load(context, cover)
        assertNotNull(image)
        assertTrue("image redressée", image!!.height > image.width)

        val notAnImage = File(context.cacheDir, "text.jpg").apply { writeText("abc") }
        assertNull(PhotoCovers.save(context, Uri.fromFile(notAnImage)))
    }
}
