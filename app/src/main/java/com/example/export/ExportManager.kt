package com.example.export

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.data.ColoringPage
import com.example.data.PageStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream

sealed interface SaveExportResult {
    data class SavedToDownloads(val displayPath: String) : SaveExportResult
    data class NeedsSafCreateDocument(
        val suggestedFileName: String,
        val mimeType: String,
        val exportKind: SafExportKind,
        val pageId: Long? = null
    ) : SaveExportResult
    data class Failed(val message: String) : SaveExportResult
}

enum class SafExportKind {
    PNG, PSD, BACKUP_JSON
}

class ExportManager(
    private val context: Context,
    private val pageStorage: PageStorage
) {
    private val shareDir: File
        get() = File(context.cacheDir, "shared_exports").apply { if (!exists()) mkdirs() }

    private val authority: String
        get() = "${context.packageName}.fileprovider"

    fun sanitizeFileName(rawTitle: String, extension: String): String {
        val cleaned = rawTitle
            .replace(Regex("[^A-Za-z0-9._-]+"), "_")
            .replace(Regex("_+"), "_")
            .trim('_', '.', '-')
            .take(64)
            .ifBlank { "ColorNest_Page" }
        val ext = extension.trimStart('.').lowercase()
        return "$cleaned.$ext"
    }

    private fun writeFileAtomically(fileName: String, writer: (OutputStream) -> Unit): File {
        val dest = File(shareDir, fileName)
        val tmp = File(shareDir, "$fileName.tmp")
        try {
            FileOutputStream(tmp).use { fos ->
                BufferedOutputStream(fos).use { bos ->
                    writer(bos)
                    bos.flush()
                    fos.fd.sync()
                }
            }
            if (dest.exists()) dest.delete()
            if (!tmp.renameTo(dest)) {
                tmp.copyTo(dest, overwrite = true)
                tmp.delete()
            }
            return dest
        } catch (e: Exception) {
            if (tmp.exists()) tmp.delete()
            throw e
        }
    }

    private fun writePsdToStream(page: ColoringPage, stream: OutputStream, bitmap: android.graphics.Bitmap) {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val topLayerName = if (page.isUserGalleryCopy) "Colored Artwork" else "Lines"
        PsdWriter.writeLayeredPsd(
            width = w,
            height = h,
            artworkArgbPixels = pixels,
            topLayerName = topLayerName,
            outputStream = stream
        )
    }

    suspend fun preparePngShareIntent(page: ColoringPage, sourceFile: File): Intent? = withContext(Dispatchers.IO) {
        if (!sourceFile.exists()) return@withContext null
        val fileName = sanitizeFileName(page.title, "png")
        val exported = writeFileAtomically(fileName) { out ->
            sourceFile.inputStream().use { it.copyTo(out) }
        }
        val uri = FileProvider.getUriForFile(context, authority, exported)
        buildSendIntentWithClipData(uri, "image/png", "Share PNG — ${page.title}")
    }

    suspend fun preparePsdShareIntent(page: ColoringPage, sourceFile: File): Intent? = withContext(Dispatchers.IO) {
        val bitmap = pageStorage.decodeFileBitmap(sourceFile) ?: return@withContext null
        try {
            val fileName = sanitizeFileName(page.title, "psd")
            val exported = writeFileAtomically(fileName) { out ->
                writePsdToStream(page, out, bitmap)
            }
            val uri = FileProvider.getUriForFile(context, authority, exported)
            buildSendIntentWithClipData(uri, "*/*", "Share PSD — ${page.title}")
        } finally {
            if (!bitmap.isRecycled) bitmap.recycle()
        }
    }

    suspend fun preparePsdOpenIntent(page: ColoringPage, sourceFile: File): Intent? = withContext(Dispatchers.IO) {
        val bitmap = pageStorage.decodeFileBitmap(sourceFile) ?: return@withContext null
        try {
            val fileName = sanitizeFileName(page.title, "psd")
            val exported = writeFileAtomically(fileName) { out ->
                writePsdToStream(page, out, bitmap)
            }
            val uri = FileProvider.getUriForFile(context, authority, exported)
            val clip = ClipData.newRawUri(fileName, uri)
            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/octet-stream")
                clipData = clip
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            Intent.createChooser(viewIntent, "Open PSD — ${page.title}").apply {
                clipData = clip
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } finally {
            if (!bitmap.isRecycled) bitmap.recycle()
        }
    }

    suspend fun prepareBackupShareIntent(jsonBytes: ByteArray): Intent = withContext(Dispatchers.IO) {
        val fileName = sanitizeFileName("ColorNest_Backup_${System.currentTimeMillis() / 1000}", "json")
        val exported = writeFileAtomically(fileName) { out ->
            out.write(jsonBytes)
        }
        val uri = FileProvider.getUriForFile(context, authority, exported)
        buildSendIntentWithClipData(uri, "application/json", "Share ColorNest Backup")
    }

    private fun buildSendIntentWithClipData(
        uri: Uri,
        mimeType: String,
        chooserTitle: String
    ): Intent {
        val clip = ClipData.newRawUri(uri.lastPathSegment ?: "export", uri)
        val inner = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = clip
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(inner, chooserTitle).apply {
            clipData = clip
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    suspend fun savePngToDownloads(page: ColoringPage, sourceFile: File): SaveExportResult = withContext(Dispatchers.IO) {
        val fileName = sanitizeFileName(page.title, "png")
        if (!sourceFile.exists()) return@withContext SaveExportResult.Failed("Source image file missing.")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveViaMediaStore(fileName, "image/png") { out ->
                sourceFile.inputStream().use { it.copyTo(out) }
            }
        } else {
            SaveExportResult.NeedsSafCreateDocument(fileName, "image/png", SafExportKind.PNG, page.id)
        }
    }

    suspend fun savePsdToDownloads(page: ColoringPage, sourceFile: File): SaveExportResult = withContext(Dispatchers.IO) {
        val fileName = sanitizeFileName(page.title, "psd")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val bitmap = pageStorage.decodeFileBitmap(sourceFile)
                ?: return@withContext SaveExportResult.Failed("Could not decode coloring page.")
            try {
                saveViaMediaStore(fileName, "application/octet-stream") { out ->
                    writePsdToStream(page, out, bitmap)
                }
            } finally {
                if (!bitmap.isRecycled) bitmap.recycle()
            }
        } else {
            SaveExportResult.NeedsSafCreateDocument(fileName, "application/octet-stream", SafExportKind.PSD, page.id)
        }
    }

    suspend fun saveBackupToDownloads(jsonBytes: ByteArray): SaveExportResult = withContext(Dispatchers.IO) {
        val fileName = sanitizeFileName("ColorNest_Backup_${System.currentTimeMillis() / 1000}", "json")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveViaMediaStore(fileName, "application/json") { out ->
                out.write(jsonBytes)
            }
        } else {
            SaveExportResult.NeedsSafCreateDocument(fileName, "application/json", SafExportKind.BACKUP_JSON)
        }
    }

    suspend fun writePngToUri(sourceFile: File, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        if (!sourceFile.exists()) return@withContext false
        context.contentResolver.openOutputStream(uri)?.use { out ->
            sourceFile.inputStream().use { it.copyTo(out) }
            out.flush()
            true
        } ?: false
    }

    suspend fun writePsdToUri(page: ColoringPage, sourceFile: File, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        val bitmap = pageStorage.decodeFileBitmap(sourceFile) ?: return@withContext false
        try {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                BufferedOutputStream(out).use { bos ->
                    writePsdToStream(page, bos, bitmap)
                    bos.flush()
                }
                true
            } ?: false
        } finally {
            if (!bitmap.isRecycled) bitmap.recycle()
        }
    }

    suspend fun writeBytesToUri(bytes: ByteArray, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        context.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(bytes)
            out.flush()
            true
        } ?: false
    }

    private fun saveViaMediaStore(
        fileName: String,
        mimeType: String,
        writer: (OutputStream) -> Unit
    ): SaveExportResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return SaveExportResult.Failed("MediaStore.Downloads requires Android 10+.")
        }
        val resolver = context.contentResolver
        val relativePath = "${Environment.DIRECTORY_DOWNLOADS}/ColorNest"
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: return SaveExportResult.Failed("Could not create entry in Downloads/ColorNest.")
        return try {
            resolver.openOutputStream(uri)?.use { out ->
                BufferedOutputStream(out).use { bos ->
                    writer(bos)
                    bos.flush()
                }
            } ?: throw IllegalStateException("Failed to open Downloads output stream.")
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            SaveExportResult.SavedToDownloads("Downloads/ColorNest/$fileName")
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            SaveExportResult.Failed(e.localizedMessage ?: "Failed to save file.")
        }
    }
}
