package com.mangareminder.releases

import java.util.concurrent.ConcurrentHashMap

/** Adresses qui viennent d'échouer, à ne pas redemander avant [ttlMs]. Sans dépendance Android. */
class RecentFailures(
    private val ttlMs: Long = 5 * 60 * 1000L,
    private val maxEntries: Int = 500,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val failedAt = ConcurrentHashMap<String, Long>()

    fun add(url: String) {
        if (failedAt.size >= maxEntries) failedAt.clear()
        failedAt[url] = clock()
    }

    fun isRecent(url: String): Boolean {
        val time = failedAt[url] ?: return false
        if (clock() - time < ttlMs) return true
        failedAt.remove(url)
        return false
    }
}
