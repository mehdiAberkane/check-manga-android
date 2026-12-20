package com.mangareminder.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import androidx.core.content.IntentCompat
import androidx.core.content.edit
import com.mangareminder.R
import com.mangareminder.UiMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val info: UpdateInfo) : UpdateState
    data class NeedsPermission(val info: UpdateInfo) : UpdateState
    data class Downloading(val info: UpdateInfo, val progress: Float) : UpdateState
    data class Installing(val info: UpdateInfo) : UpdateState

    /** [info] : la version qui n'a pas pu être installée, proposée en secours dans le navigateur. */
    data class Failed(val message: UiMessage, val info: UpdateInfo? = null) : UpdateState
}

/** État partagé entre l'écran, l'activité et [UpdateInstallReceiver], qui reçoit le résultat d'Android. */
object UpdateStatus {
    private const val PREFS = "update_install"
    private const val KEY_SESSION = "session"

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private val _confirmation = MutableStateFlow<Intent?>(null)

    /**
     * Écran « Mettre à jour cette application ? » d'Android, à ouvrir par l'activité dès qu'elle est à l'écran :
     * Android refuse de l'ouvrir depuis le récepteur quand l'app est en arrière-plan.
     */
    val confirmation: StateFlow<Intent?> = _confirmation.asStateFlow()

    fun set(state: UpdateState) {
        _state.value = state
    }

    fun requestConfirmation(intent: Intent) {
        _confirmation.value = intent
    }

    fun confirmationShown() {
        _confirmation.value = null
    }

    /** Session d'installation en cours, gardée sur le disque : le résultat peut arriver après l'arrêt du processus. */
    fun rememberSession(context: Context, sessionId: Int) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putInt(KEY_SESSION, sessionId) }

    fun currentSession(context: Context): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_SESSION, NO_SESSION)

    fun forgetSession(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { remove(KEY_SESSION) }
}

/**
 * Résultat de la session d'installation. Non exporté : seul PackageInstaller, via le PendingIntent
 * créé par [Updater.install], peut l'appeler.
 */
class UpdateInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val session = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, NO_SESSION)
        val info = (UpdateStatus.state.value as? UpdateState.Installing)?.info
        when (installOutcome(status, session, UpdateStatus.currentSession(context))) {
            InstallOutcome.IGNORE -> Unit

            InstallOutcome.CONFIRM -> {
                val confirm = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
                if (confirm == null) {
                    UpdateStatus.forgetSession(context)
                    UpdateStatus.set(UpdateState.Failed(UiMessage(R.string.update_err_install_failed), info))
                } else {
                    UpdateStatus.requestConfirmation(confirm)
                }
            }

            // Succès : Android relance l'app dans sa nouvelle version. « Annuler » : pas une erreur.
            InstallOutcome.DONE, InstallOutcome.CANCELLED -> {
                UpdateStatus.forgetSession(context)
                UpdateStatus.confirmationShown()
                UpdateStatus.set(UpdateState.Idle)
            }

            InstallOutcome.FAILED -> {
                UpdateStatus.forgetSession(context)
                UpdateStatus.confirmationShown()
                val detail = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)?.take(200)
                val message = when (status) {
                    PackageInstaller.STATUS_FAILURE_STORAGE -> UiMessage(R.string.update_err_storage)

                    PackageInstaller.STATUS_FAILURE_CONFLICT,
                    PackageInstaller.STATUS_FAILURE_INCOMPATIBLE,
                    -> UiMessage(R.string.update_err_incompatible)

                    else -> detail?.let { UiMessage(R.string.update_err_install_failed_detail, it) }
                        ?: UiMessage(R.string.update_err_install_failed)
                }
                UpdateStatus.set(UpdateState.Failed(message, info))
            }
        }
    }
}
