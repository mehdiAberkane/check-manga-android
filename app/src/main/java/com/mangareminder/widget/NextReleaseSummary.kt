package com.mangareminder.widget

import com.mangareminder.data.Series
import com.mangareminder.releases.Release
import com.mangareminder.releases.SeriesReleases
import com.mangareminder.releases.autoCover
import com.mangareminder.releases.releaseCalendar
import java.time.LocalDate
import java.time.temporal.ChronoUnit

// --- Contenu du widget « Prochaine sortie », sans dépendance Android (testé en unitaire). ---

/** La prochaine sortie attendue parmi les séries surveillées. */
data class NextRelease(
    val seriesId: Long,
    val title: String,
    val volume: Int,
    /** Date telle que la source la donne (« 2026-12-05 », « 2027-01 »…). */
    val date: String?,
    /** Jours restants, seulement pour une date complète ; null si la date est approximative. */
    val daysLeft: Int?,
    /** Couverture à afficher si elle est déjà dans le cache de l'app. */
    val cover: String?,
)

/**
 * Même choix que l'écran « Prochaines sorties » (la plus proche des sorties à paraître), lu dans le
 * cache : aucune requête. Null s'il n'y a aucune sortie annoncée.
 */
fun nextRelease(
    series: List<Series>,
    releases: Map<Long, SeriesReleases>,
    today: LocalDate = LocalDate.now(),
): NextRelease? {
    val entry = releaseCalendar(series, releases, today).upcoming.firstOrNull() ?: return null
    return NextRelease(
        seriesId = entry.series.id,
        title = entry.series.title,
        volume = entry.release.volume,
        date = entry.release.date,
        daysLeft = entry.release.daysUntil(today),
        cover = entry.series.cover ?: entry.release.cover ?: releases[entry.series.id].autoCover(),
    )
}

/** Jours jusqu'à la sortie, pour une date complète seulement ; jamais négatif. */
internal fun Release.daysUntil(today: LocalDate): Int? {
    val day = date?.takeIf { it.length == 10 }?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return null
    return ChronoUnit.DAYS.between(today, day).toInt().coerceAtLeast(0)
}
