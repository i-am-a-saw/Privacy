package com.iamasaw.privacy.core.media.image

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.IOException
import java.nio.file.Files
import kotlin.math.roundToInt

private const val PHOTO_EDGE_PX = 1_600
private const val THUMBNAIL_EDGE_PX = 64
private const val PHOTO_QUALITY = 85
private const val THUMBNAIL_QUALITY = 70
private const val SAMPLE_STEP = 2

private val supportedPhotoTypes = setOf("image/jpeg", "image/png", "image/webp")

/**
 * Holds two newly encoded JPEGs and the full image dimensions in pixels.
 * The caller owns [imageFile], [thumbnailFile], and their shared temporary directory.
 */
data class PreparedImage(
    val imageFile: File,
    val thumbnailFile: File,
    val widthPx: Int,
    val heightPx: Int,
)

/**
 * Prepares a photo and a thumbnail in app-private storage using blocking file I/O.
 */
class ImagePreprocessor {
    /**
     * Normalizes the orientation of a JPEG, PNG, or WebP [source] and writes fresh JPEGs.
     * Each call creates a temporary subdirectory under [outputDirectory].
     * Call from an I/O dispatcher.
     * @throws IOException for unsupported or unreadable input and encoding failures.
     */
    fun preprocess(
        source: File,
        outputDirectory: File,
    ): PreparedImage {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(source.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0 || bounds.outMimeType !in supportedPhotoTypes) {
            throw IOException("Unsupported or unreadable photo")
        }

        val exif = ExifInterface(source)
        val options =
            BitmapFactory.Options().apply {
                inSampleSize = sampleSize(maxOf(bounds.outWidth, bounds.outHeight))
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
        val decoded = BitmapFactory.decodeFile(source.path, options) ?: throw IOException("Could not decode photo")

        val photo =
            try {
                renderUpright(decoded, exif)
            } finally {
                decoded.recycle()
            }

        return try {
            writeOutputs(photo, outputDirectory)
        } finally {
            photo.recycle()
        }
    }

    /**
     * Picks a power-of-two decode sample while keeping enough pixels for the final resize.
     */
    private fun sampleSize(longestEdge: Int): Int {
        var sample = 1
        while (longestEdge / sample >= PHOTO_EDGE_PX * SAMPLE_STEP) {
            sample *= SAMPLE_STEP
        }
        return sample
    }

    /**
     * Applies EXIF mirroring and rotation to [source], then fits its pixels onto an opaque canvas.
     */
    private fun renderUpright(
        source: Bitmap,
        exif: ExifInterface,
    ): Bitmap {
        val transform =
            Matrix().apply {
                if (exif.isFlipped) postScale(-1f, 1f)
                postRotate(exif.rotationDegrees.toFloat())
            }
        val bounds = RectF(0f, 0f, source.width.toFloat(), source.height.toFloat())
        transform.mapRect(bounds)

        val scale = fitScale(bounds.width(), bounds.height(), PHOTO_EDGE_PX)
        val width = (bounds.width() * scale).roundToInt().coerceAtLeast(1)
        val height = (bounds.height() * scale).roundToInt().coerceAtLeast(1)
        transform.postTranslate(-bounds.left, -bounds.top)
        transform.postScale(width / bounds.width(), height / bounds.height())

        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        Canvas(output).apply {
            drawColor(Color.WHITE)
            drawBitmap(source, transform, Paint(Paint.FILTER_BITMAP_FLAG))
        }

        return output
    }

    /**
     * Returns the scale that fits the given dimensions within [maxEdge] without enlarging them.
     */
    private fun fitScale(
        width: Float,
        height: Float,
        maxEdge: Int,
    ): Float = minOf(1f, maxEdge / maxOf(width, height))

    /**
     * Writes both JPEGs and removes the private staging directory if either write fails.
     */
    private fun writeOutputs(
        photo: Bitmap,
        outputDirectory: File,
    ): PreparedImage {
        val directory = Files.createTempDirectory(outputDirectory.toPath(), "image-").toFile()
        val imageFile = File(directory, "photo.jpg")
        val thumbnailFile = File(directory, "thumbnail.jpg")
        var complete = false
        try {
            writeJpeg(photo, imageFile, PHOTO_QUALITY)
            val scale = fitScale(photo.width.toFloat(), photo.height.toFloat(), THUMBNAIL_EDGE_PX)
            val width = (photo.width * scale).roundToInt().coerceAtLeast(1)
            val height = (photo.height * scale).roundToInt().coerceAtLeast(1)
            val thumbnail = Bitmap.createScaledBitmap(photo, width, height, true)
            try {
                writeJpeg(thumbnail, thumbnailFile, THUMBNAIL_QUALITY)
            } finally {
                if (thumbnail !== photo) thumbnail.recycle()
            }
            complete = true
            return PreparedImage(imageFile, thumbnailFile, photo.width, photo.height)
        } finally {
            if (!complete) directory.deleteRecursively()
        }
    }

    /**
     * Encodes [bitmap] as a new JPEG at [target] using the requested [quality]
     */
    private fun writeJpeg(
        bitmap: Bitmap,
        target: File,
        quality: Int,
    ) {
        target.outputStream().use { output ->
            if (!bitmap.compress(Bitmap.CompressFormat.JPEG, quality, output)) {
                throw IOException("Could not encode photo")
            }
        }
    }
}
