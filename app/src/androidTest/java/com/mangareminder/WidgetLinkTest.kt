package com.mangareminder

import android.content.Intent
import androidx.test.core.app.ActivityScenario
import com.mangareminder.data.Series
import org.junit.Test

/** L'appui sur le widget « Prochaine sortie » ouvre l'écran « Prochaines sorties ». */
class WidgetLinkTest : AppTest() {
    @Test
    fun upcomingExtra_opensTheUpcomingReleasesScreen() {
        seed(Series(id = 1, title = "Naruto", totalVolumes = 5, ownedVolumes = setOf(1), watched = true))
        val intent = Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_UPCOMING, true)
        ActivityScenario.launch<MainActivity>(intent).use {
            awaitText(str(R.string.upcoming_title))
            awaitText(str(R.string.upcoming_empty))
        }
    }
}
