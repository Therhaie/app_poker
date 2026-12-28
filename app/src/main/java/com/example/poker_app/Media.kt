package com.example.poker_app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import androidx.exifinterface.media.ExifInterface
import java.io.Closeable
import java.io.File
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

data class Source(val file: File, val duration: Long) {
    val video get() = file.extension == "mp4"
    val id get() = file.nameWithoutExtension
}

fun Context.importTable(uri: Uri, video: Boolean): Source {
    val target = File(noBackupFilesDir, UUID.randomUUID().toString() + if (video) ".mp4" else ".jpg")
    try {
        requireNotNull(contentResolver.openInputStream(uri)).use { input ->
            target.outputStream().use { output -> input.copyTo(output) }
        }
        val duration = if (video) Frames(target).use { it.duration } else 0L
        return Source(target, duration)
    } catch (e: Exception) {
        target.delete()
        throw e
    }
}

private const val EDGE = 1920

class Frames(private val file: File) : Closeable {
    private val reader = if (file.extension == "mp4") MediaMetadataRetriever().apply {
        try {
            setDataSource(file.path)
        } catch (e: Exception) {
            release()
            throw e
        }
    } else null

    private fun metadata(key: Int) = reader?.extractMetadata(key)?.toLongOrNull() ?: 0L
    val duration get() = metadata(MediaMetadataRetriever.METADATA_KEY_DURATION).also { require(it > 0) }

    fun at(ms: Long): Bitmap {
        val video = reader ?: return photo()
        val time = ms.coerceIn(0, duration - 1) * 1000
        val option = MediaMetadataRetriever.OPTION_CLOSEST
        if (Build.VERSION.SDK_INT >= 27) {
            val w = metadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
            val h = metadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
            if (max(w, h) > EDGE && minOf(w, h) > 0L) {
                val scale = EDGE.toDouble() / max(w, h)
                video.getScaledFrameAtTime(time, option, (w * scale).roundToInt(),
                    (h * scale).roundToInt())?.let { return it }
            }
        }
        return requireNotNull(video.getFrameAtTime(time, option))
    }

    private fun photo(): Bitmap {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, options)
        require(options.outWidth > 0 && options.outHeight > 0) { "Unsupported image format." }
        options.inJustDecodeBounds = false
        options.inSampleSize = 1
        while (max(options.outWidth, options.outHeight) / options.inSampleSize > EDGE * 1.5)
            options.inSampleSize *= 2
        val image = requireNotNull(BitmapFactory.decodeFile(file.path, options))
        val exif = runCatching { ExifInterface(file.path) }.getOrNull()
        val matrix = Matrix().apply {
            if (exif?.isFlipped == true) postScale(-1f, 1f)
            postRotate(exif?.rotationDegrees?.toFloat() ?: 0f)
        }
        return Bitmap.createBitmap(image, 0, 0, image.width, image.height, matrix, true)
    }

    override fun close() { reader?.release() }
}

fun clock(ms: Long) = "%02d:%02d".format(ms / 60000, ms / 1000 % 60)
