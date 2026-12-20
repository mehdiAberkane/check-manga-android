package com.mangareminder

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ActivityScenario
import com.mangareminder.ui.UpdateDialog
import com.mangareminder.update.ReleaseAsset
import com.mangareminder.update.UpdateInfo
import com.mangareminder.update.UpdateState
import org.junit.Assert.assertEquals
import org.junit.Test

/** Fenêtre de mise à jour : installation dans l'app, autorisation d'Android, secours dans le navigateur. */
class UpdateDialogTest : AppTest() {
    private val sha = "a".repeat(64)
    private val info = UpdateInfo(
        versionCode = 999,
        versionName = "9.9",
        tag = "v9.9",
        notes = "Notes de test",
        apk = ReleaseAsset("manga-reminder.apk", "https://github.com/x/y/releases/download/v9.9/a.apk", 10, sha),
        sha256 = sha,
    )
    private val state = mutableStateOf<UpdateState>(UpdateState.Available(info))
    private var call: String? = null

    private fun show(initial: UpdateState) {
        state.value = initial
        ActivityScenario.launch(ComponentActivity::class.java).onActivity { activity ->
            activity.setContent {
                val current by state
                MaterialTheme {
                    UpdateDialog(
                        state = current,
                        onInstall = { call = "install" },
                        onOpenPermission = { call = "permission" },
                        onOpenInBrowser = { call = "browser" },
                        onDismiss = { call = "dismiss" },
                    )
                }
            }
        }
    }

    @Test
    fun available_installsInTheApp_andShowsTheChecksum() {
        show(UpdateState.Available(info))
        awaitText(str(R.string.update_how_to))
        compose.onNodeWithText(sha).assertIsDisplayed()
        click(str(R.string.action_update))
        compose.waitUntil(TIMEOUT_MS) { call != null }
        assertEquals("install", call)
    }

    @Test
    fun withoutPermission_opensAndroidSettings() {
        show(UpdateState.NeedsPermission(info))
        awaitText(str(R.string.update_permission, "9.9"))
        click(str(R.string.action_open_settings))
        compose.waitUntil(TIMEOUT_MS) { call != null }
        assertEquals("permission", call)
    }

    @Test
    fun steps_thenFailure_offerTheBrowser() {
        show(UpdateState.Downloading(info, 0.5f))
        awaitText(str(R.string.update_downloading, "9.9"))
        state.value = UpdateState.Installing(info)
        awaitText(str(R.string.update_installing))
        state.value = UpdateState.Failed(UiMessage(R.string.update_err_wrong_signature), info)
        awaitText(str(R.string.update_err_wrong_signature))
        awaitText(str(R.string.update_browser_hint))
        click(str(R.string.action_download))
        compose.waitUntil(TIMEOUT_MS) { call != null }
        assertEquals("browser", call)
    }
}
