package com.mangareminder.releases

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecentFailuresTest {

    @Test
    fun `un échec est retenu puis oublié`() {
        var now = 0L
        val failures = RecentFailures(ttlMs = 100, clock = { now })
        assertFalse(failures.isRecent("a"))
        failures.add("a")
        now = 99
        assertTrue(failures.isRecent("a"))
        now = 100
        assertFalse(failures.isRecent("a"))
    }

    @Test
    fun `la mémoire reste bornée`() {
        val failures = RecentFailures(maxEntries = 2)
        listOf("a", "b", "c").forEach(failures::add)
        assertFalse(failures.isRecent("a"))
        assertTrue(failures.isRecent("c"))
    }
}
