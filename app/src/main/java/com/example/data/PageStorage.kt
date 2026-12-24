package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class ProcessedPageAsset(
    val fileName: String,
    val previewFileName: String,
    val isTransparentPng: Boolean,
    val visualHash: String,
    val originalByteSize: Long
)

class PageStorage(private val context: Context) {

    private val pagesDir: File
        get() = File(context.filesDir, "pages").apply { if (!exists()) mkdirs() }

    private val previewsDir: File
        get() = File(context.filesDir, "previews").apply { if (!exists()) mkdirs() }

    private val cloudTempDir: File
        get() = File(context.cacheDir, "cloud_temp").apply { if (!exists()) mkdirs() }

    fun fileFor(fileName: String): File = File(pagesDir, fileName)

    fun previewFileFor(previewFileName: String): File = File(previewsDir, previewFileName)

    fun displayFileFor(page: ColoringPage): File {
        if (page.previewFileName.isNotBlank()) {
            val prev = previewFileFor(page.previewFileName)
            if (prev.exists()) return prev
        }
        return fileFor(page.imageFileName)
    }

    fun hasLocalOriginal(page: ColoringPage): Boolean =
        page.imageFileName.isNotBlank() && fileFor(page.imageFileName).exists()

    fun exists(fileName: String): Boolean = fileFor(fileName).exists()

    fun deleteFile(fileName: String) {
        if (fileName.isBlank()) return
        runCatching {
            val file = fileFor(fileName)
            if (file.exists()) file.delete()
        }
    }

    fun deletePreviewFile(previewFileName: String) {
        if (previewFileName.isBlank()) return
        runCatching {
            val file = previewFileFor(previewFileName)
            if (file.exists()) file.delete()
        }
    }

    fun writeTempCloudFile(cloudPageId: String, bytes: ByteArray): File {
        val safeName = cloudPageId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { UUID.randomUUID().toString() }
        val file = File(cloudTempDir, "$safeName.png")
        val tmp = File(cloudTempDir, "$safeName.png.tmp")
        FileOutputStream(tmp).use { out ->
            out.write(bytes)
            out.flush()
            out.fd.sync()
        }
        if (file.exists()) file.delete()
        tmp.renameTo(file)
        return file
    }

    fun deleteTempCloudFile(file: File?) {
        if (file == null) return
        runCatching {
            if (file.exists() && file.parentFile == cloudTempDir) {
                file.delete()
            }
        }
    }

    fun queryDisplayName(uri: Uri): String {
        context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) {
                    val name = cursor.getString(idx)
                    if (!name.isNullOrBlank()) return name
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "Coloring Page"
    }

    fun stripExtension(name: String): String {
        val base = name.substringBeforeLast('.')
        return base.replace('_', ' ').replace('-', ' ').trim().ifBlank { "Coloring Page" }
    }

    suspend fun saveBitmapAsPng(
        bitmap: Bitmap,
        stripWhiteBackground: Boolean,
        targetFileName: String? = null
    ): ProcessedPageAsset = withContext(Dispatchers.IO) {
        val argb = ensureArgb8888(bitmap)
        val processed = if (stripWhiteBackground) {
            stripWhitePaperBackground(argb)
        } else {
            argb
        }
        val hash = computeDifferenceHash(processed)
        val fileName = targetFileName ?: "page_${UUID.randomUUID()}.png"
        val destFile = fileFor(fileName)
        writePngAtomically(destFile, processed)

        // Always generate a compact solid-white-background preview PNG locally
        val previewName = "prev_${UUID.randomUUID()}.png"
        val previewDest = previewFileFor(previewName)
        writeWhitePreviewAtomically(processed, previewDest, maxDim = PREVIEW_MAX_DIM)

        val isTransparent = stripWhiteBackground || hasTransparentPixels(processed)
        if (argb !== bitmap && !argb.isRecycled) argb.recycle()
        if (processed !== argb && processed !== bitmap && !processed.isRecycled) processed.recycle()
        ProcessedPageAsset(
            fileName = fileName,
            previewFileName = previewName,
            isTransparentPng = isTransparent,
            visualHash = hash,
            originalByteSize = destFile.length()
        )
    }

    suspend fun ensureWhitePreview(page: ColoringPage): String? = withContext(Dispatchers.IO) {
        if (page.previewFileName.isNotBlank() && previewFileFor(page.previewFileName).exists()) {
            return@withContext page.previewFileName
        }
        val bmp = decodeFileForPreview(fileFor(page.imageFileName), maxDim = PREVIEW_MAX_DIM)
            ?: return@withContext null
        try {
            val previewName = page.previewFileName.ifBlank { "prev_${UUID.randomUUID()}.png" }
            writeWhitePreviewAtomically(bmp, previewFileFor(previewName), maxDim = PREVIEW_MAX_DIM)
            previewName
        } finally {
            if (!bmp.isRecycled) bmp.recycle()
        }
    }

    suspend fun copyPageAsset(sourceFileName: String): ProcessedPageAsset = withContext(Dispatchers.IO) {
        val src = fileFor(sourceFileName)
        val newName = "copy_${UUID.randomUUID()}.png"
        val dest = fileFor(newName)
        val tmp = File(pagesDir, "$newName.tmp")
        src.inputStream().use { input ->
            FileOutputStream(tmp).use { output ->
                input.copyTo(output)
                output.flush()
                output.fd.sync()
            }
        }
        if (dest.exists()) dest.delete()
        tmp.renameTo(dest)

        buildMetadataAndPreviewFromOriginalFile(newName, dest)
    }

    suspend fun convertExistingToTransparent(fileName: String, existingPreviewName: String = ""): ProcessedPageAsset? =
        withContext(Dispatchers.IO) {
            val bitmap = decodeBitmap(fileName) ?: return@withContext null
            try {
                val stripped = stripWhitePaperBackground(bitmap)
                val dest = fileFor(fileName)
                writePngAtomically(dest, stripped)
                val previewName = existingPreviewName.ifBlank { "prev_${UUID.randomUUID()}.png" }
                writeWhitePreviewAtomically(stripped, previewFileFor(previewName), maxDim = PREVIEW_MAX_DIM)
                val hash = computeDifferenceHash(stripped)
                if (stripped !== bitmap) stripped.recycle()
                ProcessedPageAsset(
                    fileName = fileName,
                    previewFileName = previewName,
                    isTransparentPng = true,
                    visualHash = hash,
                    originalByteSize = dest.length()
                )
            } finally {
                if (!bitmap.isRecycled) bitmap.recycle()
            }
        }

    suspend fun importImageFromUri(
        uri: Uri,
        stripWhiteBackground: Boolean
    ): Pair<String, ProcessedPageAsset>? = withContext(Dispatchers.IO) {
        val rawTitle = stripExtension(queryDisplayName(uri))
        val fileName = "page_${UUID.randomUUID()}.png"
        val tempImport = File(pagesDir, "${fileName}.import.tmp")
        try {
            val copied = context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tempImport).use { output ->
                    val bytes = input.copyTo(output)
                    output.flush()
                    output.fd.sync()
                    bytes
                }
            } ?: return@withContext null
            if (copied <= 0L) return@withContext null

            // When keeping original background and source is already a PNG, store exact raw bytes
            // with zero re-encoding, compression, or downsizing.
            if (!stripWhiteBackground && isPngFile(tempImport)) {
                val destFile = fileFor(fileName)
                if (destFile.exists()) destFile.delete()
                if (!tempImport.renameTo(destFile)) {
                    tempImport.copyTo(destFile, overwrite = true)
                    tempImport.delete()
                }
                val asset = buildMetadataAndPreviewFromOriginalFile(fileName, destFile)
                return@withContext rawTitle to asset
            }

            // Decode at full original dimensions (no downsizing) and save losslessly as PNG.
            val fullBitmap = decodeFileFullSize(tempImport) ?: return@withContext null
            try {
                val asset = saveBitmapAsPng(fullBitmap, stripWhiteBackground, targetFileName = fileName)
                rawTitle to asset
            } finally {
                if (!fullBitmap.isRecycled) fullBitmap.recycle()
            }
        } finally {
            if (tempImport.exists()) tempImport.delete()
        }
    }

    suspend fun importPdfPages(
        uri: Uri,
        stripWhiteBackground: Boolean,
        onProgress: (currentPage: Int, totalPages: Int) -> Unit = { _, _ -> }
    ): List<Pair<String, ProcessedPageAsset>> = withContext(Dispatchers.IO) {
        val baseTitle = stripExtension(queryDisplayName(uri))
        val results = mutableListOf<Pair<String, ProcessedPageAsset>>()
        context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                val count = renderer.pageCount
                for (index in 0 until count) {
                    onProgress(index + 1, count)
                    renderer.openPage(index).use { page ->
                        // Render at crisp 300 DPI print resolution (72 pt/in -> 300 px/in)
                        val targetScale = 300f / 72f
                        val maxSideSafety = 6000f
                        val scale = min(
                            targetScale,
                            min(
                                maxSideSafety / max(1, page.width),
                                maxSideSafety / max(1, page.height)
                            )
                        ).coerceAtLeast(1f)
                        val targetW = (page.width * scale).roundToInt().coerceAtLeast(1)
                        val targetH = (page.height * scale).roundToInt().coerceAtLeast(1)
                        val bitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                        bitmap.eraseColor(Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                        try {
                            val title = if (count > 1) "$baseTitle - Page ${index + 1}" else baseTitle
                            val asset = saveBitmapAsPng(bitmap, stripWhiteBackground)
                            results.add(title to asset)
                        } finally {
                            bitmap.recycle()
                        }
                    }
                }
            }
        }
        results
    }

    suspend fun decodeBitmap(fileName: String): Bitmap? = withContext(Dispatchers.IO) {
        if (fileName.isBlank()) return@withContext null
        val file = fileFor(fileName)
        decodeFileBitmap(file)
    }

    suspend fun decodeFileBitmap(file: File): Bitmap? = withContext(Dispatchers.IO) {
        if (!file.exists()) return@withContext null
        val opts = BitmapFactory.Options().apply {
            inSampleSize = 1
            inScaled = false
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inPremultiplied = true
        }
        BitmapFactory.decodeFile(file.absolutePath, opts)
    }

    suspend fun decodeAiBitmap(file: File, maxDim: Int = 1024): Bitmap? =
        withContext(Dispatchers.IO) {
            val src = decodeFileForPreview(file, maxDim = maxDim) ?: return@withContext null
            val composite = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(composite)
            canvas.drawColor(Color.WHITE)
            canvas.drawBitmap(src, 0f, 0f, null)
            src.recycle()
            val scaled = constrainMaxDimension(composite, maxDim)
            if (scaled !== composite) composite.recycle()
            scaled
        }

    suspend fun readBytes(fileName: String): ByteArray? = withContext(Dispatchers.IO) {
        if (fileName.isBlank()) return@withContext null
        val file = fileFor(fileName)
        if (!file.exists()) return@withContext null
        file.readBytes()
    }

    suspend fun writeRawPngBytes(bytes: ByteArray, fileName: String? = null): ProcessedPageAsset =
        withContext(Dispatchers.IO) {
            val finalName = fileName ?: "restored_${UUID.randomUUID()}.png"
            val dest = fileFor(finalName)
            val tmp = File(pagesDir, "$finalName.tmp")
            FileOutputStream(tmp).use { out ->
                out.write(bytes)
                out.flush()
                out.fd.sync()
            }
            if (dest.exists()) dest.delete()
            tmp.renameTo(dest)

            buildMetadataAndPreviewFromOriginalFile(finalName, dest)
        }

    fun getOriginalStorageBytes(): Long = pagesDir.listFiles()?.sumOf { it.length() } ?: 0L

    fun getPreviewStorageBytes(): Long = previewsDir.listFiles()?.sumOf { it.length() } ?: 0L

    private fun buildMetadataAndPreviewFromOriginalFile(fileName: String, destFile: File): ProcessedPageAsset {
        val previewSrc = decodeFileForPreview(destFile, maxDim = PREVIEW_MAX_DIM)
        val hash = previewSrc?.let { computeDifferenceHash(it) }.orEmpty()
        val hasAlpha = previewSrc?.let { hasTransparentPixels(it) } ?: false
        val previewName = "prev_${UUID.randomUUID()}.png"
        if (previewSrc != null) {
            writeWhitePreviewAtomically(previewSrc, previewFileFor(previewName), maxDim = PREVIEW_MAX_DIM)
            previewSrc.recycle()
        }
        return ProcessedPageAsset(
            fileName = fileName,
            previewFileName = previewName,
            isTransparentPng = hasAlpha,
            visualHash = hash,
            originalByteSize = destFile.length()
        )
    }

    private fun isPngFile(file: File): Boolean {
        if (!file.exists() || file.length() < PNG_SIGNATURE.size) return false
        val header = ByteArray(PNG_SIGNATURE.size)
        val read = runCatching {
            FileInputStream(file).use { it.read(header) }
        }.getOrDefault(0)
        return read == PNG_SIGNATURE.size && header.contentEquals(PNG_SIGNATURE)
    }

    private fun decodeFileFullSize(file: File): Bitmap? {
        if (!file.exists()) return null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                val source = ImageDecoder.createSource(file)
                return ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    decoder.isMutableRequired = false
                }
            } catch (oom: OutOfMemoryError) {
                throw oom
            } catch (_: Throwable) {
                // Fall back to BitmapFactory
            }
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = 1
            inScaled = false
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inPremultiplied = true
        }
        return BitmapFactory.decodeFile(file.absolutePath, opts)
    }

    private fun decodeFileForPreview(file: File, maxDim: Int): Bitmap? {
        if (!file.exists()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / sample > maxDim * 2 || bounds.outHeight / sample > maxDim * 2) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inScaled = false
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inPremultiplied = true
        }
        return BitmapFactory.decodeFile(file.absolutePath, opts)
    }

    private fun constrainMaxDimension(src: Bitmap, maxDim: Int): Bitmap {
        val longest = max(src.width, src.height)
        if (longest <= maxDim) return src
        val ratio = maxDim.toFloat() / longest.toFloat()
        val w = (src.width * ratio).roundToInt().coerceAtLeast(1)
        val h = (src.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, w, h, true)
    }

    private fun ensureArgb8888(src: Bitmap): Bitmap {
        return if (src.config == Bitmap.Config.ARGB_8888) src
        else src.copy(Bitmap.Config.ARGB_8888, false)
    }

    private fun writePngAtomically(dest: File, bitmap: Bitmap) {
        val tmp = File(dest.parentFile, "${dest.name}.tmp")
        FileOutputStream(tmp).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            out.flush()
            out.fd.sync()
        }
        if (dest.exists()) dest.delete()
        tmp.renameTo(dest)
    }

    private fun writeWhitePreviewAtomically(source: Bitmap, dest: File, maxDim: Int) {
        val scaled = constrainMaxDimension(source, maxDim)
        val flattened = Bitmap.createBitmap(scaled.width, scaled.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(flattened)
        canvas.drawColor(Color.WHITE)
        canvas.drawBitmap(scaled, 0f, 0f, null)
        writePngAtomically(dest, flattened)
        flattened.recycle()
        if (scaled !== source && !scaled.isRecycled) scaled.recycle()
    }

    private fun hasTransparentPixels(bmp: Bitmap): Boolean {
        val w = bmp.width
        val h = bmp.height
        val row = IntArray(w)
        val step = max(1, h / 512)
        var y = 0
        while (y < h) {
            bmp.getPixels(row, 0, w, 0, y, w, 1)
            for (p in row) {
                if ((p ushr 24) < 250) return true
            }
            y += step
        }
        return false
    }

    fun stripWhitePaperBackground(source: Bitmap): Bitmap {
        val w = source.width
        val h = source.height
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val row = IntArray(w)

        for (y in 0 until h) {
            source.getPixels(row, 0, w, 0, y, w, 1)
            for (i in 0 until w) {
                val c = row[i]
                val a = (c ushr 24) and 0xFF
                if (a == 0) continue

                val r = (c ushr 16) and 0xFF
                val g = (c ushr 8) and 0xFF
                val b = c and 0xFF

                val maxC = max(r, max(g, b))
                val minC = min(r, min(g, b))
                val chroma = maxC - minC
                val lum = 0.299f * r + 0.587f * g + 0.114f * b

                if (chroma <= 32) {
                    val newAlpha = when {
                        lum >= 232f -> 0
                        lum <= 108f -> 255
                        else -> (((232f - lum) / (232f - 108f)) * 255f).roundToInt().coerceIn(0, 255)
                    }
                    val finalAlpha = (newAlpha * a) / 255
                    if (finalAlpha == 0) {
                        row[i] = 0
                    } else {
                        val darkenFactor = if (lum > 108f && lum < 232f) 0.72f else 1f
                        val outR = (r * darkenFactor).roundToInt().coerceIn(0, 255)
                        val outG = (g * darkenFactor).roundToInt().coerceIn(0, 255)
                        val outB = (b * darkenFactor).roundToInt().coerceIn(0, 255)
                        row[i] = (finalAlpha shl 24) or (outR shl 16) or (outG shl 8) or outB
                    }
                } else if (lum >= 244f && chroma <= 42) {
                    row[i] = 0
                }
            }
            out.setPixels(row, 0, w, 0, y, w, 1)
        }

        return out
    }

    fun computeDifferenceHash(bitmap: Bitmap): String {
        val sampleW = 9
        val sampleH = 8
        val flattened = Bitmap.createBitmap(sampleW, sampleH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(flattened)
        canvas.drawColor(Color.WHITE)
        val scaled = Bitmap.createScaledBitmap(bitmap, sampleW, sampleH, true)
        canvas.drawBitmap(scaled, 0f, 0f, null)
        if (scaled !== bitmap) scaled.recycle()

        var hash = 0L
        var bitIndex = 0
        for (y in 0 until sampleH) {
            for (x in 0 until sampleW - 1) {
                val left = flattened.getPixel(x, y)
                val right = flattened.getPixel(x + 1, y)
                val lumL = 0.299f * ((left ushr 16) and 0xFF) +
                    0.587f * ((left ushr 8) and 0xFF) +
                    0.114f * (left and 0xFF)
                val lumR = 0.299f * ((right ushr 16) and 0xFF) +
                    0.587f * ((right ushr 8) and 0xFF) +
                    0.114f * (right and 0xFF)
                if (lumL > lumR) {
                    hash = hash or (1L shl bitIndex)
                }
                bitIndex++
            }
        }
        flattened.recycle()
        return java.lang.Long.toUnsignedString(hash, 16).padStart(16, '0')
    }

    companion object {
        private const val PREVIEW_MAX_DIM = 640
        private val PNG_SIGNATURE = byteArrayOf(
            0x89.toByte(), 0x50, 0x4E, 0x47,
            0x0D, 0x0A, 0x1A, 0x0A
        )

        fun hammingDistance(hexA: String, hexB: String): Int {
            if (hexA.isBlank() || hexB.isBlank()) return 64
            return runCatching {
                val a = java.lang.Long.parseUnsignedLong(hexA, 16)
                val b = java.lang.Long.parseUnsignedLong(hexB, 16)
                java.lang.Long.bitCount(a xor b)
            }.getOrDefault(64)
        }
    }
}
