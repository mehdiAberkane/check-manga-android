package com.mangareminder.update

import android.content.pm.PackageInstaller
import org.junit.Assert.assertEquals
import org.junit.Test

class InstallOutcomeTest {
    @Test
    fun `résultat de la session lancée par l'app`() {
        assertEquals(InstallOutcome.CONFIRM, installOutcome(PackageInstaller.STATUS_PENDING_USER_ACTION, 7, 7))
        assertEquals(InstallOutcome.DONE, installOutcome(PackageInstaller.STATUS_SUCCESS, 7, 7))
        assertEquals(InstallOutcome.CANCELLED, installOutcome(PackageInstaller.STATUS_FAILURE_ABORTED, 7, 7))
        assertEquals(InstallOutcome.FAILED, installOutcome(PackageInstaller.STATUS_FAILURE_STORAGE, 7, 7))
        assertEquals(InstallOutcome.FAILED, installOutcome(PackageInstaller.STATUS_FAILURE, 7, 7))
    }

    @Test
    fun `résultat d'une autre session ou sans session ignoré`() {
        assertEquals(InstallOutcome.IGNORE, installOutcome(PackageInstaller.STATUS_SUCCESS, 3, 7))
        assertEquals(InstallOutcome.IGNORE, installOutcome(PackageInstaller.STATUS_PENDING_USER_ACTION, 7, NO_SESSION))
        assertEquals(InstallOutcome.IGNORE, installOutcome(PackageInstaller.STATUS_SUCCESS, NO_SESSION, NO_SESSION))
    }
}
