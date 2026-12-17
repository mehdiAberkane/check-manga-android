package com.mangareminder.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.mangareminder.MainActivity
import com.mangareminder.R
import com.mangareminder.data.LoadResult
import com.mangareminder.data.Series
import com.mangareminder.data.SeriesRepository
import com.mangareminder.releases.MAX_RELEASE_CACHE_BYTES
import com.mangareminder.releases.SeriesReleases
import com.mangareminder.releases.releaseCacheFromJson
import java.io.File
import kotlin.concurrent.thread

/** Widget d'écran d'accueil : tomes à acheter et prochaines sorties des séries surveillées. */
class MangaWidget : AppWidgetProvider() {
    /** Demandé par Android (ajout du widget, une fois par jour) : relecture des fichiers, toujours redessiné. */
    override fun onUpdate(context: Context, manager: AppWidgetManager, widgetIds: IntArray) {
        // Lecture des fichiers hors du fil principal.
        val pending = goAsync()
        thread {
            try {
                MangaWidgetUpdater.updateFromFiles(context.applicationContext)
            } finally {
                pending.finish()
            }
        }
    }
}

object MangaWidgetUpdater {

    private val gate = WidgetRedrawGate()

    /**
     * Après une modification de la collection ou une vérification des sorties : à partir des données
     * déjà en mémoire, sans relire les fichiers, et seulement si le contenu du widget a changé.
     */
    fun update(context: Context, series: List<Series>, releases: Map<Long, SeriesReleases>) {
        val summary = widgetSummary(series, releases)
        if (gate.shouldRedraw(summary)) draw(context, summary)
        NextReleaseWidgetUpdater.update(context, series, releases)
    }

    /**
     * Relecture des fichiers (appel d'Android), en lecture seule. Collection illisible : le widget
     * garde son contenu, plutôt que d'annoncer à tort « rien à acheter ».
     */
    fun updateFromFiles(context: Context) {
        val series = when (val result = SeriesRepository(context).load(setAside = false)) {
            is LoadResult.Ok -> result.series
            LoadResult.Missing -> emptyList()
            LoadResult.Unreadable -> return
        }
        val releases = readReleases(context)
        val summary = widgetSummary(series, releases)
        gate.shouldRedraw(summary)
        draw(context, summary)
        // Mêmes fichiers : le second widget est mis à jour avec le premier.
        NextReleaseWidgetUpdater.update(context, series, releases)
    }

    private fun draw(context: Context, summary: WidgetSummary) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, MangaWidget::class.java))
        if (ids.isEmpty()) return
        manager.updateAppWidget(ids, views(context, summary))
    }

    private fun views(context: Context, summary: WidgetSummary): RemoteViews {
        val res = context.resources
        return RemoteViews(context.packageName, R.layout.widget).apply {
            setTextViewText(
                R.id.widget_to_buy,
                if (summary.toBuy == 0) {
                    res.getString(R.string.widget_nothing_to_buy)
                } else {
                    res.getQuantityString(R.plurals.widget_to_buy, summary.toBuy, summary.toBuy)
                },
            )
            setTextViewText(
                R.id.widget_releases,
                if (summary.nextReleases.isEmpty()) {
                    res.getString(R.string.widget_no_release)
                } else {
                    summary.nextReleases.joinToString("\n") { (title, release) ->
                        res.getString(R.string.widget_release_line, title, release.describe().text(context))
                    }
                },
            )
            val open = PendingIntent.getActivity(
                context,
                0,
                // Ouvre directement la liste « À acheter ».
                Intent(context, MainActivity::class.java)
                    .putExtra(MainActivity.EXTRA_SHOPPING, true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            setOnClickPendingIntent(R.id.widget_root, open)
        }
    }

    internal fun readReleases(context: Context): Map<Long, SeriesReleases> = runCatching {
        val file = File(context.filesDir, "releases.json")
        if (!file.exists() ||
            file.length() > MAX_RELEASE_CACHE_BYTES
        ) {
            emptyMap()
        } else {
            releaseCacheFromJson(file.readText())
        }
    }.getOrDefault(emptyMap())
}
