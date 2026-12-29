package com.mangareminder.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.view.View
import android.widget.RemoteViews
import com.mangareminder.MainActivity
import com.mangareminder.R
import com.mangareminder.data.LoadResult
import com.mangareminder.data.Series
import com.mangareminder.data.SeriesRepository
import com.mangareminder.releases.MAX_COVER_BYTES
import com.mangareminder.releases.SeriesReleases
import com.mangareminder.releases.coverCacheName
import com.mangareminder.releases.formatReleaseDate
import com.mangareminder.releases.isSafeCover
import com.mangareminder.ui.PhotoCovers
import java.io.File
import kotlin.concurrent.thread

/** Second widget : la prochaine sortie attendue (couverture, titre, tome, jours restants). */
class NextReleaseWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, widgetIds: IntArray) {
        val pending = goAsync()
        thread {
            try {
                NextReleaseWidgetUpdater.updateFromFiles(context.applicationContext)
            } finally {
                pending.finish()
            }
        }
    }
}

object NextReleaseWidgetUpdater {
    private const val COVER_SIDE = 240

    private val gate = Gate()

    /** Redessine seulement si la sortie affichée a changé (les appuis sur un tome ne la changent presque jamais). */
    fun update(context: Context, series: List<Series>, releases: Map<Long, SeriesReleases>) {
        val next = nextRelease(series, releases)
        if (gate.shouldRedraw(next)) draw(context, next)
    }

    /** Appel d'Android (ajout du widget, une fois par jour) : relecture des fichiers, en lecture seule. */
    fun updateFromFiles(context: Context) {
        val series = when (val result = SeriesRepository(context).load(setAside = false)) {
            is LoadResult.Ok -> result.series

            LoadResult.Missing -> emptyList()

            // Collection illisible : le widget garde son contenu.
            LoadResult.Unreadable -> return
        }
        val next = nextRelease(series, MangaWidgetUpdater.readReleases(context))
        gate.shouldRedraw(next)
        draw(context, next)
    }

    private fun draw(context: Context, next: NextRelease?) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, NextReleaseWidget::class.java))
        if (ids.isEmpty()) return
        manager.updateAppWidget(ids, views(context, next))
    }

    private fun views(context: Context, next: NextRelease?): RemoteViews {
        val res = context.resources
        return RemoteViews(context.packageName, R.layout.widget_next_release).apply {
            if (next == null) {
                setTextViewText(R.id.next_title, res.getString(R.string.widget_next_none))
                setViewVisibility(R.id.next_volume, View.GONE)
                setViewVisibility(R.id.next_when, View.GONE)
                setViewVisibility(R.id.next_cover, View.GONE)
            } else {
                setTextViewText(R.id.next_title, next.title)
                setViewVisibility(R.id.next_volume, View.VISIBLE)
                setTextViewText(R.id.next_volume, res.getString(R.string.release_volume, next.volume))
                setViewVisibility(R.id.next_when, View.VISIBLE)
                setTextViewText(
                    R.id.next_when,
                    next.daysLeft?.let { res.getQuantityString(R.plurals.widget_next_in_days, it, it) }
                        ?: formatReleaseDate(next.date).orEmpty(),
                )
                val cover = next.cover?.let { cachedCover(context, it) }
                if (cover != null) {
                    setImageViewBitmap(R.id.next_cover, cover)
                    setViewVisibility(R.id.next_cover, View.VISIBLE)
                } else {
                    setViewVisibility(R.id.next_cover, View.GONE)
                }
            }
            val open = PendingIntent.getActivity(
                context,
                1,
                // Ouvre l'écran « Prochaines sorties ».
                Intent(context, MainActivity::class.java)
                    .putExtra(MainActivity.EXTRA_UPCOMING, true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            setOnClickPendingIntent(R.id.next_root, open)
        }
    }

    /** Couverture déjà téléchargée par l'app : le widget ne fait aucune requête réseau. */
    private fun cachedCover(context: Context, url: String): Bitmap? = runCatching {
        if (!isSafeCover(url)) return null
        val file = PhotoCovers.file(context, url) ?: File(File(context.cacheDir, "covers"), coverCacheName(url))
        if (file.length() !in 1..MAX_COVER_BYTES.toLong()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth !in 1..MAX_SIDE || bounds.outHeight !in 1..MAX_SIDE) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= COVER_SIDE) sample *= 2
        BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
    }.getOrNull()

    private const val MAX_SIDE = 2_000

    private class Gate {
        private var last: Any? = Unset

        @Synchronized
        fun shouldRedraw(next: NextRelease?): Boolean {
            if (next == last) return false
            last = next
            return true
        }

        private object Unset
    }
}
