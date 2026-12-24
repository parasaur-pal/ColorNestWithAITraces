package com.example.data

import android.content.Context
import android.net.Uri
import android.util.Base64
import com.example.cloud.GoogleDriveOriginalRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.nio.charset.StandardCharsets

data class BackupRestoreSummary(
    val restoredCount: Int,
    val skippedCount: Int
)

class BackupManager(
    private val context: Context,
    private val dao: ColoringPageDao,
    private val pageStorage: PageStorage,
    private val driveRepo: GoogleDriveOriginalRepository
) {
    suspend fun exportFullLibraryJson(): ByteArray = withContext(Dispatchers.IO) {
        val pages = dao.getAll()
        val root = JSONObject().apply {
            put("app", "ColorNest")
            put("schemaVersion", 2)
            put("exportedAt", System.currentTimeMillis())
        }
        val array = JSONArray()
        for (page in pages) {
            val localBytes = pageStorage.readBytes(page.imageFileName)
            val pngBytes = when {
                localBytes != null && localBytes.isNotEmpty() -> localBytes
                page.cloudPageId.isNotBlank() && driveRepo.isSignedIn() ->
                    driveRepo.downloadOriginalPng(page.cloudPageId).getOrNull()
                else -> pageStorage.displayFileFor(page).takeIf { it.exists() }?.readBytes()
            }
            val base64 = pngBytes?.let { Base64.encodeToString(it, Base64.NO_WRAP) }.orEmpty()
            val obj = JSONObject()
                .put("id", page.id)
                .put("title", page.title)
                .put("category", page.category)
                .put("subcategory", page.subcategory)
                .put("topic", page.topic)
                .put("difficulty", page.difficulty)
                .put("theme", page.theme)
                .put("notes", page.notes)
                .put("isTransparentPng", page.isTransparentPng)
                .put("isFavorite", page.isFavorite)
                .put("isCompleted", page.effectiveStatus == PageStatus.COMPLETED)
                .put("status", page.effectiveStatus.storageKey)
                .put("sourceType", page.sourceType)
                .put("isUserGalleryCopy", page.isUserGalleryCopy)
                .put("parentOriginalId", page.parentOriginalId ?: JSONObject.NULL)
                .put("shareCount", page.shareCount)
                .put("lastSharedAt", page.lastSharedAt ?: JSONObject.NULL)
                .put("visualHash", page.visualHash)
                .put("createdAt", page.createdAt)
                .put("updatedAt", page.updatedAt)
                .put("imageBase64", base64)
            array.put(obj)
        }
        root.put("pages", array)
        root.toString().toByteArray(StandardCharsets.UTF_8)
    }

    suspend fun restoreFromUri(uri: Uri): BackupRestoreSummary = withContext(Dispatchers.IO) {
        val raw = context.contentResolver.openInputStream(uri)?.use { stream ->
            stream.readBytes().toString(StandardCharsets.UTF_8)
        } ?: error("Could not read backup file.")

        val root = JSONObject(raw)
        val pagesArray = root.optJSONArray("pages")
            ?: error("Backup file is missing a 'pages' array.")

        val idMap = mutableMapOf<Long, Long>()
        var restored = 0
        var skipped = 0

        val parsed = (0 until pagesArray.length()).mapNotNull { pagesArray.optJSONObject(it) }
            .sortedBy { if (it.optBoolean("isUserGalleryCopy", false)) 1 else 0 }

        for (obj in parsed) {
            val base64 = obj.optString("imageBase64", "")
            if (base64.isBlank()) {
                skipped++
                continue
            }
            val pngBytes = runCatching { Base64.decode(base64, Base64.DEFAULT) }.getOrNull()
            if (pngBytes == null || pngBytes.isEmpty()) {
                skipped++
                continue
            }
            val asset = pageStorage.writeRawPngBytes(pngBytes)
            val oldId = obj.optLong("id", -1L)
            val oldParent = if (obj.isNull("parentOriginalId")) null else obj.optLong("parentOriginalId")
            val mappedParent = oldParent?.let { idMap[it] }

            val entity = ColoringPage(
                title = obj.optString("title", "Restored Page"),
                category = obj.optString("category", "Uncategorized"),
                subcategory = obj.optString("subcategory", ""),
                topic = obj.optString("topic", ""),
                difficulty = obj.optString("difficulty", "Medium"),
                theme = obj.optString("theme", ""),
                notes = obj.optString("notes", ""),
                imageFileName = asset.fileName,
                previewFileName = asset.previewFileName,
                isTransparentPng = obj.optBoolean("isTransparentPng", asset.isTransparentPng),
                originalByteSize = asset.originalByteSize,
                isFavorite = obj.optBoolean("isFavorite", false),
                isCompleted = PageStatus.fromStorage(
                    obj.optString("status", ""),
                    obj.optBoolean("isCompleted", false)
                ) == PageStatus.COMPLETED,
                status = PageStatus.fromStorage(
                    obj.optString("status", ""),
                    obj.optBoolean("isCompleted", false)
                ).storageKey,
                sourceType = PageSourceType.fromStorage(obj.optString("sourceType", "")).storageKey,
                isUserGalleryCopy = obj.optBoolean("isUserGalleryCopy", false),
                parentOriginalId = mappedParent,
                shareCount = obj.optInt("shareCount", 0),
                lastSharedAt = if (obj.isNull("lastSharedAt")) null else obj.optLong("lastSharedAt"),
                visualHash = obj.optString("visualHash").ifBlank { asset.visualHash },
                createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                updatedAt = System.currentTimeMillis()
            )
            val newId = dao.insert(entity)
            if (oldId >= 0) idMap[oldId] = newId
            restored++
        }
        BackupRestoreSummary(restoredCount = restored, skippedCount = skipped)
    }
}
