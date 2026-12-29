// Lint conseille la version androidx d'ExifInterface, faite pour les Android d'avant la version 8 (notre minimum).
@file:SuppressLint("ExifInterface")

package com.mangareminder.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.core.content.FileProvider
import com.mangareminder.data.Series
import com.mangareminder.releases.photoCover
import com.mangareminder.releases.photoFileName
import com.mangareminder.releases.photosToDelete
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Photos choisies comme couverture : copiées et réduites dans les fichiers de l'app (pas dans le cache,
 * qu'Android peut vider) et incluses dans la sauvegarde Android. L'export JSON n'en garde que la référence.
 */
object PhotoCovers {
    private const val MAX_SIDE = 800

    private fun dir(context: Context) = File(context.filesDir, "photos")

    /** Fichier de la photo désignée par [cover], ou null si ce n'est pas une photo. */
    fun file(context: Context, cover: String): File? = photoFileName(cover)?.let { File(dir(context), it) }

    /** Fichier où l'appareil photo écrit sa prise ; toujours le même, remplacé à chaque fois. */
    private fun captureFile(context: Context) = File(context.cacheDir, "camera/cover.jpg")

    /** Adresse donnée à l'appareil photo pour qu'il y écrive (lui seul y a accès). */
    fun captureUri(context: Context): Uri {
        val file = captureFile(context)
        file.parentFile?.mkdirs()
        return FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    }

    fun discardCapture(context: Context) {
        captureFile(context).delete()
    }

    /** @return la référence à enregistrer dans la série, ou null si l'image n'a pas pu être lue ou copiée. */
    suspend fun save(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val bitmap = decode(context, uri) ?: return@runCatching null
            val cover = photoCover(System.currentTimeMillis())
            val file = file(context, cover)!!
            file.parentFile?.mkdirs()
            val tmp = File(file.path + ".tmp")
            val written = tmp.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }
            cover.takeIf { written && tmp.renameTo(file) }
        }.getOrNull()
    }

    private fun decode(context: Context, uri: Uri): Bitmap? {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val longest = maxOf(bounds.outWidth, bounds.outHeight)
        if (longest <= 0) return null
        var sample = 1
        while (longest / (sample * 2) >= MAX_SIDE) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        val bitmap = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) } ?: return null
        val scale = minOf(1f, MAX_SIDE.toFloat() / maxOf(bitmap.width, bitmap.height))
        val matrix = Matrix().apply {
            postScale(scale, scale)
            postRotate(rotation(context, uri))
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    /** L'appareil photo enregistre souvent l'image couchée, avec l'angle à part. */
    private fun rotation(context: Context, uri: Uri): Float = runCatching {
        val exif = context.contentResolver.openInputStream(uri)?.use { ExifInterface(it) }
        when (exif?.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
    }.getOrDefault(0f)

    /**
     * Supprime les photos inutilisées depuis longtemps. La date d'un fichier est celle de sa dernière
     * utilisation constatée. À n'appeler qu'avec une collection bien lue : illisible, elle paraîtrait vide.
     */
    fun cleanUp(context: Context, series: List<Series>, now: Long = System.currentTimeMillis()) {
        val files = dir(context).listFiles().orEmpty()
        val used = series.mapNotNull { s -> s.cover?.let(::photoFileName) }.toSet()
        files.filter { it.name in used }.forEach { it.setLastModified(now) }
        val delete = photosToDelete(files.associate { it.name to it.lastModified() }, series, now).toSet()
        files.filter { it.name in delete }.forEach { it.delete() }
    }
}
