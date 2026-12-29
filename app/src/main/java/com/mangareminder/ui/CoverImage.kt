package com.mangareminder.ui

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import com.mangareminder.data.Series
import com.mangareminder.releases.COVER_DOWNLOAD_HOSTS
import com.mangareminder.releases.Http
import com.mangareminder.releases.MAX_COVER_BYTES
import com.mangareminder.releases.RecentFailures
import com.mangareminder.releases.SeriesReleases
import com.mangareminder.releases.coverCacheName
import com.mangareminder.releases.coverFilesToDelete
import com.mangareminder.releases.isSafeCoverUrl
import com.mangareminder.releases.usedCoverUrls
import java.io.File
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Miniatures de couvertures : en mémoire, puis dans le cache de l'app (vidé par Android si besoin,
 * hors sauvegarde), téléchargées sinon. Une image invalide n'est ni affichée ni gardée.
 */
object CoverCache {
    private const val MAX_SIDE = 2_000
    private const val TARGET_SIDE = 300

    /** En octets, pas en nombre d'images : un huitième de la mémoire de l'app, 32 Mo au plus. */
    private val memory = object : LruCache<String, ImageBitmap>(
        minOf(Runtime.getRuntime().maxMemory() / 8, 32L * 1024 * 1024).toInt(),
    ) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = value.asAndroidBitmap().allocationByteCount
    }

    /** Hors ligne, une carte qui revient à l'écran ne relance pas tout de suite la même requête. */
    private val failures = RecentFailures()

    fun cached(url: String): ImageBitmap? = memory.get(url)

    /**
     * Au plus une fois par jour : supprime du cache les couvertures qui ne servent plus (série
     * supprimée, autre couverture choisie, sortie oubliée). Android vide aussi ce cache s'il manque
     * de place ; ce nettoyage évite seulement qu'il grossisse sans fin.
     */
    fun cleanUpDaily(context: Context, series: List<Series>, releases: Map<Long, SeriesReleases>) {
        val prefs = context.getSharedPreferences("covers", Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (now - prefs.getLong("last_cleanup", 0) < CLEANUP_INTERVAL_MS) return
        val dir = File(context.cacheDir, "covers")
        val names = dir.list()?.toList().orEmpty()
        coverFilesToDelete(names, usedCoverUrls(series, releases)).forEach { File(dir, it).delete() }
        prefs.edit { putLong("last_cleanup", now) }
    }

    private const val CLEANUP_INTERVAL_MS = 24L * 60 * 60 * 1000

    suspend fun load(context: Context, url: String): ImageBitmap? = withContext(Dispatchers.IO) {
        memory.get(url)?.let { return@withContext it }
        PhotoCovers.file(context, url)?.let { photo ->
            val bytes = photo.takeIf { it.length() in 1..MAX_COVER_BYTES.toLong() }?.readBytes()
            return@withContext bytes?.let(::decode)?.also { memory.put(url, it) }
        }
        if (!isSafeCoverUrl(url)) return@withContext null
        if (failures.isRecent(url)) return@withContext null
        val dir = File(context.cacheDir, "covers").apply { mkdirs() }
        val file = File(dir, coverCacheName(url))
        val bytes = file.takeIf { it.length() in 1..MAX_COVER_BYTES.toLong() }?.readBytes()
            ?: runCatching {
                Http.getBytes(URL(url), MAX_COVER_BYTES, COVER_DOWNLOAD_HOSTS)
            }.getOrNull()?.also { downloaded ->
                runCatching {
                    val tmp = File(dir, "${file.name}.tmp")
                    tmp.writeBytes(downloaded)
                    tmp.renameTo(file)
                }
            }
        val bitmap = bytes?.let(::decode)
        if (bitmap == null) {
            file.delete()
            failures.add(url)
            return@withContext null
        }
        memory.put(url, bitmap)
        bitmap
    }

    /** Refuse les dimensions aberrantes et réduit l'image à une taille d'affichage. */
    private fun decode(bytes: ByteArray): ImageBitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val (w, h) = bounds.outWidth to bounds.outHeight
        if (w !in 1..MAX_SIDE || h !in 1..MAX_SIDE) return null
        var sample = 1
        while (maxOf(w, h) / (sample * 2) >= TARGET_SIDE) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()
    }
}

/** Couverture d'une série ou d'un tome ; un cadre neutre tant qu'elle charge ou si elle est introuvable. */
@Composable
fun CoverImage(url: String, contentDescription: String?, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val bitmap by produceState(CoverCache.cached(url), url) {
        if (value == null) value = CoverCache.load(context, url)
    }
    Box(
        modifier
            .clip(RoundedCornerShape(4.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        bitmap?.let {
            Image(it, contentDescription, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
    }
}
