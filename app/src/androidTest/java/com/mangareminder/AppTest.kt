package com.mangareminder

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.mangareminder.data.LoadResult
import com.mangareminder.data.Series
import com.mangareminder.data.SeriesRepository
import java.io.File
import org.junit.After
import org.junit.Rule

/**
 * Base des tests sur émulateur : l'application est lancée par le test, après avoir préparé ses fichiers.
 * Le lanceur (orchestrateur) efface les données entre deux tests : la collection, un singleton par
 * processus, repart donc toujours de zéro.
 */
abstract class AppTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private var scenario: ActivityScenario<MainActivity>? = null

    /** L'application testée (identifiant com.mangareminder.debug), jamais celle du téléphone. */
    protected val context: Context get() = InstrumentationRegistry.getInstrumentation().targetContext

    protected fun str(@StringRes id: Int, vararg args: Any): String = context.getString(id, *args)

    /** series.json tel que l'écrit l'application, avant le lancement. */
    protected fun seed(vararg series: Series) = SeriesRepository(context).save(series.toList())

    /** series.json avec un contenu quelconque (fichier abîmé). */
    protected fun seedRaw(text: String) = File(context.filesDir, "series.json").writeText(text)

    protected fun launch() {
        scenario = ActivityScenario.launch(MainActivity::class.java)
    }

    /** Bouton retour du système, envoyé à l'activité lancée par [launch]. */
    protected fun pressBack() {
        scenario?.onActivity { it.onBackPressedDispatcher.onBackPressed() }
    }

    /** Attend qu'un texte soit affiché (lecture de la collection, enregistrement, fenêtres). */
    protected fun awaitText(text: String) {
        compose.waitUntil(TIMEOUT_MS) {
            compose.onAllNodes(hasText(text), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    /** Ouvre l'onglet « Options » (l'ancien menu ⋮) et touche l'entrée [item], en la faisant défiler au besoin. */
    protected fun openOption(item: String) {
        click(str(R.string.tab_options))
        awaitText(str(R.string.options_volumes))
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(item))
        click(item)
    }

    /** Touche le texte (arbre non fusionné : le texte d'un bouton flottant n'est pas trouvé autrement). */
    protected fun click(text: String) {
        awaitText(text)
        compose.onAllNodes(hasText(text), useUnmergedTree = true).onFirst().performClick()
    }

    /** Attend la fin de l'enregistrement : series.json relu doit contenir ce qu'on attend. */
    protected fun awaitSaved(condition: (List<Series>) -> Boolean) {
        compose.waitUntil(TIMEOUT_MS) {
            val result = SeriesRepository(context).load(setAside = false)
            result is LoadResult.Ok && condition(result.series)
        }
    }

    /** Titres dans series.json tel qu'il est sur le disque en ce moment. */
    protected fun savedTitles(): List<String> =
        (SeriesRepository(context).load(setAside = false) as LoadResult.Ok).series.map { it.title }

    @After
    fun closeApp() {
        scenario?.close()
    }

    companion object {
        const val TIMEOUT_MS = 10_000L
    }
}
