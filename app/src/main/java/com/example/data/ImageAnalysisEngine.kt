package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class PreparedDesignMedia(
    val sourceUri: Uri,
    val specs: ImageSpecs,
    val aiBitmap: Bitmap,
    val previewUriString: String
)

object ImageAnalysisEngine {

    fun createCaptureOutputUri(context: Context): Uri {
        val dir = File(context.cacheDir, "captured_designs").apply { mkdirs() }
        val file = File(dir, "design_${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
    }

    suspend fun inspectAndPrepare(
        context: Context,
        uri: Uri
    ): Result<PreparedDesignMedia> = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver

            // 1. Measure actual file size
            val fileSizeBytes = queryFileSizeBytes(context, uri)

            // 2. Persist a lightweight local copy so History previews survive temporary URI expiry
            val localCopyFile = copyToAppCache(context, uri)
            val workingUri = if (localCopyFile != null) Uri.fromFile(localCopyFile) else uri

            // 3. Read EXIF orientation (API 24+ InputStream overload)
            val rotationDegrees = try {
                resolver.openInputStream(uri)?.use { stream ->
                    val exif = ExifInterface(stream)
                    when (
                        exif.getAttributeInt(
                            ExifInterface.TAG_ORIENTATION,
                            ExifInterface.ORIENTATION_NORMAL
                        )
                    ) {
                        ExifInterface.ORIENTATION_ROTATE_90 -> 90
                        ExifInterface.ORIENTATION_ROTATE_180 -> 180
                        ExifInterface.ORIENTATION_ROTATE_270 -> 270
                        else -> 0
                    }
                } ?: 0
            } catch (_: Exception) {
                0
            }

            // 4. Decode exact original pixel bounds without loading full bitmap into RAM
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }
            val rawW = boundsOpts.outWidth
            val rawH = boundsOpts.outHeight
            if (rawW <= 0 || rawH <= 0) {
                return@withContext Result.failure(
                    IllegalArgumentException("تعذر قراءة أبعاد الصورة. تأكد من أن الملف صورة صالحة.")
                )
            }

            val origWidth = if (rotationDegrees == 90 || rotationDegrees == 270) rawH else rawW
            val origHeight = if (rotationDegrees == 90 || rotationDegrees == 270) rawW else rawH

            // 5. Decode crisp working bitmap capped at 1600px max dimension (well under 20MB AI limit)
            val maxEdge = 1600
            var sampleSize = 1
            while (max(rawW / sampleSize, rawH / sampleSize) > maxEdge * 2) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return@withContext Result.failure(
                IllegalStateException("تعذر فك ترميز الصورة المحددة.")
            )

            val rotated = if (rotationDegrees != 0) {
                val matrix = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
                val r = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
                if (r !== decoded) decoded.recycle()
                r
            } else {
                decoded
            }

            val aiBitmap = scaleDownIfNeeded(rotated, maxEdge)
            if (aiBitmap !== rotated) {
                rotated.recycle()
            }

            // 6. Compute real Laplacian-variance sharpness score (0..100)
            val sharpnessScore = computeSharpnessScore(aiBitmap)
            val megapixels = ((origWidth.toLong() * origHeight.toLong()) / 1_000_000.0)
                .let { (it * 100.0).roundToInt() / 100.0 }
            val clarityLabel = when {
                sharpnessScore >= 72 && min(origWidth, origHeight) >= 900 -> "واضح جداً وعالي الحدة"
                sharpnessScore >= 45 && min(origWidth, origHeight) >= 640 -> "وضوح جيد ومقبول"
                sharpnessScore >= 28 -> "وضوح متوسط — قد تظهر بهتة"
                else -> "منخفض الوضوح / ضبابي"
            }

            val aspectRatioLabel = computeAspectRatioLabel(origWidth, origHeight)
            val socialReady = min(origWidth, origHeight) >= 720 && sharpnessScore >= 32
            val minSide = min(origWidth, origHeight)
            val maxSide = max(origWidth, origHeight)
            val printA4Ready = minSide >= 2200 && maxSide >= 3000 && sharpnessScore >= 45

            val actualFileSize = when {
                fileSizeBytes > 0L -> fileSizeBytes
                localCopyFile != null && localCopyFile.exists() -> localCopyFile.length()
                else -> 0L
            }.coerceAtMost(200_000_000L)

            val specs = ImageSpecs(
                widthPx = origWidth.coerceIn(0, 50_000),
                heightPx = origHeight.coerceIn(0, 50_000),
                fileSizeBytes = actualFileSize,
                aspectRatioLabel = aspectRatioLabel,
                sharpnessScore = sharpnessScore.coerceIn(0, 100),
                clarityLabel = clarityLabel,
                megapixels = megapixels.coerceIn(0.0, 1000.0),
                socialReady = socialReady,
                printA4Ready = printA4Ready
            )

            Result.success(
                PreparedDesignMedia(
                    sourceUri = uri,
                    specs = specs,
                    aiBitmap = aiBitmap,
                    previewUriString = workingUri.toString().take(500)
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun queryFileSizeBytes(context: Context, uri: Uri): Long {
        if (uri.scheme == "file") {
            return uri.path?.let { File(it).length() } ?: 0L
        }
        return try {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (idx >= 0 && !cursor.isNull(idx)) cursor.getLong(idx) else 0L
                } else 0L
            } ?: 0L
        } catch (_: Exception) {
            0L
        }
    }

    private fun copyToAppCache(context: Context, uri: Uri): File? {
        return try {
            val dir = File(context.cacheDir, "captured_designs").apply { mkdirs() }
            val dest = File(dir, "review_${System.currentTimeMillis()}.jpg")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(dest).use { output ->
                    input.copyTo(output)
                }
            }
            if (dest.exists() && dest.length() > 0L) dest else null
        } catch (_: Exception) {
            null
        }
    }

    private fun scaleDownIfNeeded(src: Bitmap, maxEdge: Int): Bitmap {
        val currentMax = max(src.width, src.height)
        if (currentMax <= maxEdge) return src
        val ratio = maxEdge.toFloat() / currentMax.toFloat()
        val newW = (src.width * ratio).roundToInt().coerceAtLeast(1)
        val newH = (src.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, newW, newH, true)
    }

    /**
     * Estimates edge sharpness via normalized variance of the discrete 4-neighbor Laplacian
     * over a sampled grayscale grid (capped at 360px max side for fast mobile execution).
     */
    private fun computeSharpnessScore(bitmap: Bitmap): Int {
        val sample = scaleDownIfNeeded(bitmap, 360)
        val w = sample.width
        val h = sample.height
        if (w < 4 || h < 4) return 50

        val pixels = IntArray(w * h)
        sample.getPixels(pixels, 0, w, 0, 0, w, h)

        val luma = DoubleArray(w * h) { idx ->
            val p = pixels[idx]
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            0.299 * r + 0.587 * g + 0.114 * b
        }

        if (sample !== bitmap) {
            sample.recycle()
        }

        var sum = 0.0
        var sumSq = 0.0
        var count = 0
        for (y in 1 until h - 1) {
            val rowOffset = y * w
            for (x in 1 until w - 1) {
                val i = rowOffset + x
                val lap = 4.0 * luma[i] -
                    luma[i - 1] -
                    luma[i + 1] -
                    luma[i - w] -
                    luma[i + w]
                sum += lap
                sumSq += lap * lap
                count++
            }
        }
        if (count == 0) return 50

        val mean = sum / count
        val variance = (sumSq / count) - (mean * mean)
        // Map log-variance into intuitive 0..100 scale tuned for graphic design text & photos
        val score = ((ln(variance + 1.0) - 2.2) / 5.3 * 100.0).roundToInt()
        return score.coerceIn(5, 100)
    }

    private fun computeAspectRatioLabel(w: Int, h: Int): String {
        if (w <= 0 || h <= 0) return "—"
        val ratio = w.toDouble() / h.toDouble()
        val known = listOf(
            1.0 to "1:1",
            4.0 / 5.0 to "4:5",
            5.0 / 4.0 to "5:4",
            3.0 / 4.0 to "3:4",
            4.0 / 3.0 to "4:3",
            9.0 / 16.0 to "9:16",
            16.0 / 9.0 to "16:9",
            2.0 / 3.0 to "2:3",
            3.0 / 2.0 to "3:2",
            210.0 / 297.0 to "A4 عمودي",
            297.0 / 210.0 to "A4 أفقي"
        )
        val matched = known.firstOrNull { abs(ratio - it.first) / it.first < 0.04 }
        if (matched != null) return matched.second

        val g = gcd(w, h)
        val sw = w / g
        val sh = h / g
        return if (sw <= 32 && sh <= 32) "$sw:$sh" else String.format(java.util.Locale.US, "%.2f:1", ratio)
    }

    private fun gcd(a: Int, b: Int): Int {
        var x = a
        var y = b
        while (y != 0) {
            val t = y
            y = x % y
            x = t
        }
        return if (x == 0) 1 else x
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "غير معروف"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        return when {
            mb >= 1.0 -> String.format(java.util.Locale.US, "%.2f MB", mb)
            kb >= 1.0 -> String.format(java.util.Locale.US, "%.0f KB", kb)
            else -> "$bytes B"
        }
    }
}
