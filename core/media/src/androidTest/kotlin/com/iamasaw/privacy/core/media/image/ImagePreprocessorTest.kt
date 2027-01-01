package com.iamasaw.privacy.core.media.image

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.exifinterface.media.ExifInterface
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.File
import java.io.IOException

/** Verifies orientation, resizing, and metadata removal with Android's real image codecs. */
@RunWith(AndroidJUnit4::class)
class ImagePreprocessorTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val preprocessor = ImagePreprocessor()

    /** Isolates every fixture and its output files within this test app's cache. */
    @get:Rule
    val folder = TemporaryFolder(context.cacheDir)

    /** Checks that both output JPEGs omit GPS and camera metadata from a rotated source. */
    @Test
    fun largePhotoIsRotatedResizedAndStripped() {
        val source = folder.newFile("source.jpg")
        writeFixture(source, 4_000, 2_400, Bitmap.CompressFormat.JPEG) {
            eraseColor(Color.RED)
        }
        ExifInterface(source).apply {
            setLatLong(55.7558, 37.6173)
            setAttribute(ExifInterface.TAG_MAKE, "Fixture camera maker")
            setAttribute(ExifInterface.TAG_MODEL, "Fixture camera model")
            setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, "2026:12:30 12:00:00")
            setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
            saveAttributes()
        }

        val originalExif = ExifInterface(source)
        assertNotNull(originalExif.latLong)
        assertEquals("Fixture camera maker", originalExif.getAttribute(ExifInterface.TAG_MAKE))
        assertEquals("Fixture camera model", originalExif.getAttribute(ExifInterface.TAG_MODEL))
        assertNotNull(originalExif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL))
        assertEquals(90, originalExif.rotationDegrees)

        val prepared = preprocessor.preprocess(source, folder.newFolder("output"))

        assertEquals(960, prepared.widthPx)
        assertEquals(1_600, prepared.heightPx)
        assertJpeg(prepared.imageFile, 960, 1_600)
        assertJpeg(prepared.thumbnailFile, 38, 64)
        assertExifStripped(prepared.imageFile)
        assertExifStripped(prepared.thumbnailFile)
    }

    /** Checks the actual pixel positions after applying a mirrored EXIF orientation. */
    @Test
    fun mirroredPhotoHasPixelsInTheRightOrder() {
        val source = folder.newFile("mirrored.jpg")
        writeFixture(source, 40, 20, Bitmap.CompressFormat.JPEG) {
            for (x in 0 until width) {
                val color = if (x < width / 2) Color.RED else Color.BLUE
                for (y in 0 until height) {
                    setPixel(x, y, color)
                }
            }
        }
        ExifInterface(source).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_FLIP_HORIZONTAL.toString())
            saveAttributes()
        }
        assertTrue(ExifInterface(source).isFlipped)

        val prepared = preprocessor.preprocess(source, folder.newFolder("output"))
        val result = checkNotNull(BitmapFactory.decodeFile(prepared.imageFile.path))
        try {
            val left = result.getPixel(5, 10)
            val right = result.getPixel(34, 10)
            assertTrue(Color.blue(left) > Color.red(left))
            assertTrue(Color.red(right) > Color.blue(right))
        } finally {
            result.recycle()
        }
    }

    /** Checks that a transparent PNG becomes a white-backed JPEG without being enlarged. */
    @Test
    fun smallPngStaysSmallAndLosesTransparency() {
        val source = folder.newFile("small.png")
        writeFixture(source, 32, 24, Bitmap.CompressFormat.PNG) {
            eraseColor(Color.TRANSPARENT)
        }

        val prepared = preprocessor.preprocess(source, folder.newFolder("output"))

        assertJpeg(prepared.imageFile, 32, 24)
        assertJpeg(prepared.thumbnailFile, 32, 24)
        val result = checkNotNull(BitmapFactory.decodeFile(prepared.imageFile.path))
        try {
            assertEquals(Color.WHITE, result.getPixel(0, 0))
        } finally {
            result.recycle()
        }
    }

    /** Verifies that unreadable input fails without creating prepared files. */
    @Test
    fun unreadableInputLeavesOutputDirectoryEmpty() {
        val source = folder.newFile("not-a-photo.jpg").apply { writeText("invalid image") }
        val output = folder.newFolder("output")

        assertThrows(IOException::class.java) {
            preprocessor.preprocess(source, output)
        }

        assertTrue(checkNotNull(output.listFiles()).isEmpty())
    }

    /** Encodes a bitmap fixture after applying [draw] to its pixels. */
    private fun writeFixture(
        file: File,
        width: Int,
        height: Int,
        format: Bitmap.CompressFormat,
        draw: Bitmap.() -> Unit,
    ) {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        try {
            bitmap.draw()
            file.outputStream().use { output ->
                assertTrue(bitmap.compress(format, 95, output))
            }
        } finally {
            bitmap.recycle()
        }
    }

    /** Reads output dimensions and MIME type from the file without decoding its pixels. */
    private fun assertJpeg(
        file: File,
        width: Int,
        height: Int,
    ) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        assertEquals("image/jpeg", bounds.outMimeType)
        assertEquals(width, bounds.outWidth)
        assertEquals(height, bounds.outHeight)
    }

    /** Reads the exported JPEG and checks that sensitive tags and orientation are absent or reset. */
    private fun assertExifStripped(file: File) {
        val exif = ExifInterface(file)
        assertNull(exif.latLong)
        assertNull(exif.getAttribute(ExifInterface.TAG_GPS_LATITUDE))
        assertNull(exif.getAttribute(ExifInterface.TAG_GPS_LONGITUDE))
        assertNull(exif.getAttribute(ExifInterface.TAG_MAKE))
        assertNull(exif.getAttribute(ExifInterface.TAG_MODEL))
        assertNull(exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL))
        assertEquals(0, exif.rotationDegrees)
        assertFalse(exif.isFlipped)
    }
}
