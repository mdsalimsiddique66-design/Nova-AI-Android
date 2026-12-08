package com.example.util

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.example.data.model.PresentationDeck
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

data class PickedDocumentInfo(
    val uri: Uri,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val bytes: ByteArray,
    val pageCount: Int? = null,
)

object MediaAndExportUtils {
    private const val MAX_IMAGE_EDGE_PX = 1440
    const val MAX_INLINE_FILE_BYTES: Long = 18L * 1024L * 1024L

    /**
     * Adaptive, memory-safe downsampled Bitmap loader.
     * Tunes max resolution and pixel config (RGB_565 on low-RAM devices) from [AdaptivePerformanceRuntime],
     * reuses a bounded LRU cache, and automatically retries once at half resolution on OutOfMemoryError.
     */
    suspend fun loadDownsampledBitmap(
        context: Context,
        uri: Uri,
        maxEdgePx: Int = MAX_IMAGE_EDGE_PX,
    ): Result<Bitmap> = withContext(Dispatchers.IO) {
        val perf = AdaptivePerformanceRuntime.currentConfig()
        val effectiveMaxEdge = minOf(maxEdgePx, perf.maxImageEdgePx).coerceAtLeast(320)
        val cacheKey = "${uri}|${effectiveMaxEdge}|${if (perf.preferRgb565) "565" else "8888"}"
        AdaptivePerformanceRuntime.getCachedBitmap(cacheKey)?.let { cached ->
            return@withContext Result.success(cached)
        }

        try {
            val resolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            } ?: return@withContext Result.failure(IllegalStateException("Could not read selected image."))

            val srcW = bounds.outWidth
            val srcH = bounds.outHeight
            if (srcW <= 0 || srcH <= 0) {
                return@withContext Result.failure(IllegalArgumentException("Unsupported or corrupted image file."))
            }

            var sampleSize = 1
            while (srcW / sampleSize > effectiveMaxEdge * 2 || srcH / sampleSize > effectiveMaxEdge * 2) {
                sampleSize *= 2
            }

            val preferredConfig = if (perf.preferRgb565) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888
            val decoded = decodeWithOomFallback(
                context = context,
                uri = uri,
                initialSampleSize = sampleSize,
                preferredConfig = preferredConfig,
            ) ?: return@withContext Result.failure(IllegalStateException("Failed to decode selected image."))

            val maxDim = maxOf(decoded.width, decoded.height)
            val resultBitmap = if (maxDim > effectiveMaxEdge) {
                val scale = effectiveMaxEdge.toFloat() / maxDim.toFloat()
                val targetW = (decoded.width * scale).toInt().coerceAtLeast(1)
                val targetH = (decoded.height * scale).toInt().coerceAtLeast(1)
                val scaled = Bitmap.createScaledBitmap(decoded, targetW, targetH, true)
                if (scaled != decoded) decoded.recycle()
                scaled
            } else {
                decoded
            }
            AdaptivePerformanceRuntime.putCachedBitmap(cacheKey, resultBitmap)
            Result.success(resultBitmap)
        } catch (_: OutOfMemoryError) {
            AdaptivePerformanceRuntime.clearBitmapCache()
            Result.failure(IllegalStateException("Image is too large for available memory. Try a smaller photo or switch to Low performance mode."))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun decodeWithOomFallback(
        context: Context,
        uri: Uri,
        initialSampleSize: Int,
        preferredConfig: Bitmap.Config,
    ): Bitmap? {
        val resolver = context.contentResolver
        val opts = BitmapFactory.Options().apply {
            inSampleSize = initialSampleSize.coerceAtLeast(1)
            inPreferredConfig = preferredConfig
        }
        return try {
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            }
        } catch (_: OutOfMemoryError) {
            // Evict cached previews and retry once at half dimensions using 16-bit RGB_565 (50% less RAM).
            AdaptivePerformanceRuntime.clearBitmapCache()
            val retryOpts = BitmapFactory.Options().apply {
                inSampleSize = (initialSampleSize * 2).coerceAtLeast(2)
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, retryOpts)
            }
        }
    }

    /**
     * Compresses a bitmap to JPEG bytes respecting the active performance tier's quality budget.
     */
    fun compressBitmapToJpegBytes(bitmap: Bitmap, qualityOverride: Int? = null): ByteArray {
        val quality = (qualityOverride ?: AdaptivePerformanceRuntime.currentConfig().jpegUploadQuality)
            .coerceIn(50, 96)
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
        return out.toByteArray()
    }

    /**
     * Reads a document/audio URI into memory with a dynamic ceiling scaled to the device's
     * performance tier (8 MB Low / 14 MB Balanced / 18 MB High) so low-RAM devices stay safe
     * and Firebase AI Logic inline payloads stay well below the 20 MB cap.
     */
    suspend fun readBoundedFile(
        context: Context,
        uri: Uri,
        fallbackMimeType: String,
        countPdfPages: Boolean = false,
    ): Result<PickedDocumentInfo> = withContext(Dispatchers.IO) {
        val maxBytes = minOf(
            MAX_INLINE_FILE_BYTES,
            AdaptivePerformanceRuntime.currentConfig().maxInlineFileBytes,
        )
        val maxMb = (maxBytes / (1024L * 1024L)).toInt()
        try {
            val resolver = context.contentResolver
            var name = "Selected file"
            var reportedSize = -1L

            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                            name = cursor.getString(nameIdx)
                        }
                        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                            reportedSize = cursor.getLong(sizeIdx)
                        }
                    }
                }

            if (reportedSize > maxBytes) {
                val mb = String.format("%.1f", reportedSize / (1024.0 * 1024.0))
                return@withContext Result.failure(
                    IllegalArgumentException("File is $mb MB, exceeding the $maxMb MB limit for the active performance mode."),
                )
            }

            val output = ByteArrayOutputStream()
            val buf = ByteArray(16 * 1024)
            var total = 0L
            resolver.openInputStream(uri)?.use { input ->
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    total += read
                    if (total > maxBytes) {
                        return@withContext Result.failure(
                            IllegalArgumentException("File exceeds the $maxMb MB limit for the active performance mode. Please select a smaller file."),
                        )
                    }
                    output.write(buf, 0, read)
                }
            } ?: return@withContext Result.failure(IllegalStateException("Could not open selected file."))

            val bytes = output.toByteArray()
            if (bytes.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("The selected file is empty."))
            }

            val pageCount = if (countPdfPages) {
                try {
                    resolver.openFileDescriptor(uri, "r")?.use { pfd ->
                        PdfRenderer(pfd).use { renderer -> renderer.pageCount }
                    }
                } catch (_: Exception) {
                    null
                }
            } else {
                null
            }

            val mime = resolver.getType(uri)?.takeIf { it.isNotBlank() } ?: fallbackMimeType
            Result.success(
                PickedDocumentInfo(
                    uri = uri,
                    displayName = name,
                    mimeType = mime,
                    sizeBytes = bytes.size.toLong(),
                    bytes = bytes,
                    pageCount = pageCount,
                ),
            )
        } catch (_: OutOfMemoryError) {
            AdaptivePerformanceRuntime.clearBitmapCache()
            Result.failure(IllegalStateException("File is too large for available device memory."))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun formatFileSize(bytes: Long): String = when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> "${bytes / 1024L} KB"
        else -> String.format("%.1f MB", bytes / (1024.0 * 1024.0))
    }

    /**
     * Zero-permission gallery save via MediaStore scoped storage (Android 10–14+).
     * On older API 24–28 devices, writes to app cache and opens the system Share sheet.
     */
    suspend fun saveBitmapToGallery(
        context: Context,
        bitmap: Bitmap,
        fileNamePrefix: String = "NovaAI",
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val fileName = "${fileNamePrefix}_${System.currentTimeMillis()}.png"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Nova AI")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                val itemUri = resolver.insert(collection, values)
                    ?: return@withContext Result.failure(IllegalStateException("Unable to create gallery entry."))

                resolver.openOutputStream(itemUri)?.use { out ->
                    if (!bitmap.compress(Bitmap.CompressFormat.PNG, 96, out)) {
                        throw IllegalStateException("Failed to write PNG bytes.")
                    }
                } ?: throw IllegalStateException("Unable to open gallery output stream.")

                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(itemUri, values, null, null)
                Result.success("Saved to Pictures/Nova AI/$fileName")
            } else {
                val cacheFile = writeBitmapToShareCache(context, bitmap, fileName)
                Result.success("Prepared in cache: ${cacheFile.name} (use Share to save)")
            }
        } catch (_: OutOfMemoryError) {
            AdaptivePerformanceRuntime.clearBitmapCache()
            Result.failure(IllegalStateException("Not enough free memory to save this image."))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun ensureSharedCacheDir(context: Context): File =
        File(context.cacheDir, "shared").apply { if (!exists()) mkdirs() }

    private fun writeBitmapToShareCache(context: Context, bitmap: Bitmap, fileName: String): File {
        val file = File(ensureSharedCacheDir(context), fileName)
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
        }
        return file
    }

    suspend fun shareBitmap(
        context: Context,
        bitmap: Bitmap,
        caption: String = "Created with Nova AI",
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val file = writeBitmapToShareCache(context, bitmap, "nova_ai_${System.currentTimeMillis()}.png")
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            withContext(Dispatchers.Main) {
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_TEXT, caption)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(intent, "Share image"))
            }
            Result.success(Unit)
        } catch (_: OutOfMemoryError) {
            AdaptivePerformanceRuntime.clearBitmapCache()
            Result.failure(IllegalStateException("Not enough free memory to prepare share image."))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun shareText(context: Context, text: String, subject: String = "Nova AI") {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, "Share with"))
    }

    fun shareCacheFile(context: Context, file: File, mimeType: String, chooserTitle: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, chooserTitle))
    }

    fun openSafeWebUrl(context: Context, rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (!trimmed.startsWith("https://") && !trimmed.startsWith("http://")) return false
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(trimmed))
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Generates a sleek widescreen 16:9 dark-navy, electric-blue, and purple PDF slide deck
     * using Android's native PdfDocument API (zero third-party library bloat).
     */
    suspend fun exportPresentationToPdf(
        context: Context,
        deck: PresentationDeck,
    ): Result<File> = withContext(Dispatchers.IO) {
        val pdfDoc = PdfDocument()
        try {
            val pageW = 960
            val pageH = 540

            val bgPaint = Paint().apply {
                shader = LinearGradient(
                    0f,
                    0f,
                    pageW.toFloat(),
                    pageH.toFloat(),
                    intArrayOf(
                        AndroidColor.parseColor("#04091D"),
                        AndroidColor.parseColor("#0B1438"),
                        AndroidColor.parseColor("#130E35"),
                    ),
                    null,
                    Shader.TileMode.CLAMP,
                )
            }
            val accentBarPaint = Paint().apply {
                shader = LinearGradient(
                    0f,
                    0f,
                    pageW.toFloat(),
                    0f,
                    AndroidColor.parseColor("#2563EB"),
                    AndroidColor.parseColor("#A855F7"),
                    Shader.TileMode.CLAMP,
                )
            }
            val cardPaint = Paint().apply {
                color = AndroidColor.parseColor("#141F4A")
                isAntiAlias = true
            }
            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AndroidColor.parseColor("#F3F6FF")
                textSize = 36f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val subtitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AndroidColor.parseColor("#38BDF8")
                textSize = 20f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            }
            val slideTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AndroidColor.parseColor("#F3F6FF")
                textSize = 26f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val bulletPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AndroidColor.parseColor("#DCE4FF")
                textSize = 17f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            }
            val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AndroidColor.parseColor("#8B9BC7")
                textSize = 12f
            }

            // Cover page
            val coverInfo = PdfDocument.PageInfo.Builder(pageW, pageH, 1).create()
            val coverPage = pdfDoc.startPage(coverInfo)
            val coverCanvas = coverPage.canvas
            coverCanvas.drawRect(0f, 0f, pageW.toFloat(), pageH.toFloat(), bgPaint)
            coverCanvas.drawRect(0f, 0f, pageW.toFloat(), 10f, accentBarPaint)
            drawWrappedText(coverCanvas, deck.title, titlePaint, 64f, 185f, pageW - 128)
            if (deck.subtitle.isNotBlank()) {
                drawWrappedText(coverCanvas, deck.subtitle, subtitlePaint, 64f, 295f, pageW - 128)
            }
            coverCanvas.drawText("Created with Nova AI · ${deck.slides.size} slides", 64f, pageH - 36f, footerPaint)
            pdfDoc.finishPage(coverPage)

            // Individual content slides
            deck.slides.forEachIndexed { idx, slide ->
                val pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, idx + 2).create()
                val page = pdfDoc.startPage(pageInfo)
                val canvas = page.canvas
                canvas.drawRect(0f, 0f, pageW.toFloat(), pageH.toFloat(), bgPaint)
                canvas.drawRect(0f, 0f, pageW.toFloat(), 8f, accentBarPaint)

                canvas.drawText(
                    "SLIDE ${slide.slideNumber} / ${deck.slides.size}",
                    56f,
                    54f,
                    footerPaint,
                )
                drawWrappedText(canvas, slide.title, slideTitlePaint, 56f, 70f, pageW - 112)

                val bodyRect = RectF(56f, 148f, pageW - 56f, pageH - 112f)
                canvas.drawRoundRect(bodyRect, 20f, 20f, cardPaint)

                var yCursor = 176f
                slide.bullets.forEach { bullet ->
                    if (yCursor < pageH - 135f) {
                        val height = drawWrappedText(
                            canvas,
                            "•  $bullet",
                            bulletPaint,
                            84f,
                            yCursor,
                            pageW - 168,
                        )
                        yCursor += height + 14f
                    }
                }

                if (slide.visualSuggestion.isNotBlank()) {
                    drawWrappedText(
                        canvas,
                        "Visual idea: ${slide.visualSuggestion}",
                        footerPaint,
                        56f,
                        pageH - 90f,
                        pageW - 112,
                    )
                }
                canvas.drawText("Nova AI · ${deck.title}", 56f, pageH - 28f, footerPaint)
                pdfDoc.finishPage(page)
            }

            val safeName = deck.title
                .replace(Regex("[^a-zA-Z0-9_\\- ]"), "")
                .trim()
                .replace(' ', '_')
                .take(32)
                .ifEmpty { "NovaAI_Slides" }
            val fileName = "${safeName}_${System.currentTimeMillis()}.pdf"
            val outFile = File(ensureSharedCacheDir(context), fileName)
            FileOutputStream(outFile).use { stream -> pdfDoc.writeTo(stream) }

            // Also save a copy to public Downloads on Android 10+ (zero permissions required)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                try {
                    val values = ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                        put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
                        put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/Nova AI")
                    }
                    val dlUri = context.contentResolver.insert(
                        MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
                        values,
                    )
                    if (dlUri != null) {
                        context.contentResolver.openOutputStream(dlUri)?.use { dlOut ->
                            outFile.inputStream().use { src -> src.copyTo(dlOut) }
                        }
                    }
                } catch (_: Exception) {
                    // Cache copy still succeeds for immediate FileProvider sharing
                }
            }

            Result.success(outFile)
        } catch (_: OutOfMemoryError) {
            AdaptivePerformanceRuntime.clearBitmapCache()
            Result.failure(IllegalStateException("Not enough free memory to export PDF right now."))
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            pdfDoc.close()
        }
    }

    private fun drawWrappedText(
        canvas: Canvas,
        text: String,
        paint: TextPaint,
        x: Float,
        y: Float,
        maxWidth: Int,
    ): Float {
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, maxWidth.coerceAtLeast(100))
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(4f, 1.12f)
            .build()
        canvas.save()
        canvas.translate(x, y)
        layout.draw(canvas)
        canvas.restore()
        return layout.height.toFloat()
    }

    fun formatPresentationAsMarkdown(deck: PresentationDeck): String = buildString {
        appendLine("# ${deck.title}")
        if (deck.subtitle.isNotBlank()) appendLine("_${deck.subtitle}_")
        appendLine()
        deck.slides.forEach { slide ->
            appendLine("## Slide ${slide.slideNumber}: ${slide.title}")
            slide.bullets.forEach { appendLine("- $it") }
            if (slide.speakerNotes.isNotBlank()) {
                appendLine()
                appendLine("**Speaker Notes:** ${slide.speakerNotes}")
            }
            if (slide.visualSuggestion.isNotBlank()) {
                appendLine("**Visual Idea:** ${slide.visualSuggestion}")
            }
            appendLine()
        }
    }.trim()
}
