package com.example.cloud

import android.app.PendingIntent
import android.content.Context
import android.util.Log
import com.example.data.PreferencesRepository
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

private const val TAG = "GoogleDriveRepo"
private const val FOLDER_NAME = DriveTagFolders.MAIN_FOLDER_NAME
private const val DRIVE_FILES_API = "https://www.googleapis.com/drive/v3/files"
private const val DRIVE_UPLOAD_API = "https://www.googleapis.com/upload/drive/v3/files"

const val DRIVE_FILE_SCOPE = "https://www.googleapis.com/auth/drive.file"

data class UploadedDriveOriginal(
    val driveFileId: String,
    val totalBytes: Long
)

data class DriveShortcutTarget(
    val driveFileId: String,
    val title: String,
    val tags: List<String>
)

class DriveConsentRequiredException(val pendingIntent: PendingIntent) :
    IllegalStateException("DRIVE_CONSENT_REQUIRED")

class DriveSignInRequiredException :
    IllegalStateException("SIGN_IN_REQUIRED")

sealed interface DriveAuthStatus {
    data class Ready(val accessToken: String) : DriveAuthStatus
    data class NeedsConsent(val pendingIntent: PendingIntent) : DriveAuthStatus
    data class Error(val message: String) : DriveAuthStatus
}

/**
 * Stores and retrieves full-resolution coloring-page PNG originals in the user's
 * own Google Drive under a dedicated "ColorNest Originals" folder using least-privilege
 * per-file OAuth scope (https://www.googleapis.com/auth/drive.file).
 */
class GoogleDriveOriginalRepository(
    private val context: Context,
    private val preferences: PreferencesRepository
) {
    private val authClient = Identity.getAuthorizationClient(context)

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var cachedAccessToken: String? = null

    fun isSignedIn(): Boolean = Firebase.auth.currentUser != null

    fun setAccessTokenFromConsent(token: String?) {
        cachedAccessToken = token?.takeIf { it.isNotBlank() }
    }

    fun clearCachedTokenAsync() {
        val token = cachedAccessToken
        cachedAccessToken = null
        if (!token.isNullOrBlank()) {
            Thread {
                runCatching { GoogleAuthUtil.clearToken(context, token) }
            }.start()
        }
    }

    /**
     * Checks or requests an OAuth2 access token for Google Drive (drive.file scope).
     * Returns [DriveAuthStatus.NeedsConsent] with a PendingIntent when the user must
     * approve Drive access in Google's consent sheet.
     */
    suspend fun authorizeDrive(): DriveAuthStatus = withContext(Dispatchers.IO) {
        try {
            val request = AuthorizationRequest.builder()
                .setRequestedScopes(listOf(Scope(DRIVE_FILE_SCOPE)))
                .build()
            val result = authClient.authorize(request).await()
            if (result.hasResolution()) {
                val pending = result.pendingIntent
                    ?: return@withContext DriveAuthStatus.Error("Google Drive consent dialog unavailable.")
                DriveAuthStatus.NeedsConsent(pending)
            } else {
                val token = result.accessToken
                if (token.isNullOrBlank()) {
                    DriveAuthStatus.Error("Google Drive did not return an access token.")
                } else {
                    cachedAccessToken = token
                    DriveAuthStatus.Ready(token)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Drive authorization failed", e)
            DriveAuthStatus.Error(e.localizedMessage ?: "Google Drive authorization failed.")
        }
    }

    private suspend fun requireAccessToken(forceRefresh: Boolean = false): String {
        if (!forceRefresh) {
            cachedAccessToken?.takeIf { it.isNotBlank() }?.let { return it }
        } else {
            val old = cachedAccessToken
            cachedAccessToken = null
            if (!old.isNullOrBlank()) {
                runCatching { GoogleAuthUtil.clearToken(context, old) }
            }
        }
        return when (val status = authorizeDrive()) {
            is DriveAuthStatus.Ready -> status.accessToken
            is DriveAuthStatus.NeedsConsent -> throw DriveConsentRequiredException(status.pendingIntent)
            is DriveAuthStatus.Error -> throw IOException(status.message)
        }
    }

    private suspend fun <T> withDriveToken(block: suspend (token: String) -> T): T {
        val firstToken = requireAccessToken(forceRefresh = false)
        return try {
            block(firstToken)
        } catch (e: UnauthorizedDriveException) {
            Log.w(TAG, "Drive token expired/invalid, clearing token cache and retrying once")
            val refreshed = requireAccessToken(forceRefresh = true)
            block(refreshed)
        }
    }

    private class UnauthorizedDriveException : IOException("HTTP 401 from Google Drive API")

    suspend fun uploadOriginalPng(
        title: String,
        pngBytes: ByteArray,
        existingDriveFileId: String = "",
        tags: List<String> = emptyList(),
        onProgress: (String) -> Unit = {}
    ): Result<UploadedDriveOriginal> = withContext(Dispatchers.IO) {
        if (!isSignedIn()) {
            return@withContext Result.failure(DriveSignInRequiredException())
        }
        runCatching {
            withDriveToken { token ->
                val cleanName = sanitizeDriveFileName(title)
                onProgress("Preparing $FOLDER_NAME folder…")
                val mainFolderId = getOrCreateColorNestFolder(token)
                val uploaded = if (existingDriveFileId.isNotBlank()) {
                    onProgress("Updating \"$title\" in Google Drive…")
                    updateExistingFile(token, existingDriveFileId, pngBytes)
                        ?: run {
                            onProgress("Uploading \"$title\" to Google Drive…")
                            createMultipartPng(token, cleanName, mainFolderId, pngBytes)
                        }
                } else {
                    onProgress("Uploading \"$title\" to Google Drive…")
                    createMultipartPng(token, cleanName, mainFolderId, pngBytes)
                }

                // Place Drive shortcuts in per-tag subfolders inside the single main folder.
                // Never fail the completed PNG upload if shortcut sync hits a transient issue.
                if (tags.isNotEmpty() || existingDriveFileId.isNotBlank()) {
                    onProgress("Syncing tag folders for \"$title\"…")
                    val folderCache = mutableMapOf<String, String>()
                    runCatching {
                        syncShortcutsForFile(
                            token = token,
                            mainFolderId = mainFolderId,
                            driveFileId = uploaded.driveFileId,
                            title = title,
                            tags = tags,
                            folderCache = folderCache
                        )
                    }.onFailure { err ->
                        Log.w(TAG, "Shortcut sync deferred for ${uploaded.driveFileId}", err)
                    }
                }
                uploaded
            }
        }
    }

    /**
     * Reconciles Drive tag-folder shortcuts for a single already-uploaded original PNG.
     * Returns the number of active shortcuts pointing to [driveFileId].
     */
    suspend fun syncTagShortcuts(
        driveFileId: String,
        title: String,
        tags: List<String>
    ): Result<Int> = withContext(Dispatchers.IO) {
        if (driveFileId.isBlank() || !isSignedIn()) {
            return@withContext Result.success(0)
        }
        runCatching {
            withDriveToken { token ->
                val mainFolderId = getOrCreateColorNestFolder(token)
                val folderCache = mutableMapOf<String, String>()
                syncShortcutsForFile(
                    token = token,
                    mainFolderId = mainFolderId,
                    driveFileId = driveFileId,
                    title = title,
                    tags = tags,
                    folderCache = folderCache
                )
            }
        }
    }

    /**
     * Reconciles Drive tag-folder shortcuts across many uploaded originals using a shared
     * subfolder cache so existing tag folders are loaded in a single pass.
     * Returns the total number of active shortcuts created or kept.
     */
    suspend fun syncAllTagShortcuts(
        items: List<DriveShortcutTarget>,
        onProgress: (String) -> Unit = {}
    ): Result<Int> = withContext(Dispatchers.IO) {
        if (!isSignedIn()) {
            return@withContext Result.failure(DriveSignInRequiredException())
        }
        val targets = items.filter { it.driveFileId.isNotBlank() }
        if (targets.isEmpty()) return@withContext Result.success(0)
        runCatching {
            withDriveToken { token ->
                onProgress("Preparing $FOLDER_NAME folder…")
                val mainFolderId = getOrCreateColorNestFolder(token)
                val folderCache = loadExistingTagFolders(token, mainFolderId)
                var totalShortcuts = 0
                for ((index, item) in targets.withIndex()) {
                    onProgress("Organizing ${index + 1}/${targets.size}: ${item.title}")
                    val fileExists = ensureFileInMainFolder(token, item.driveFileId, mainFolderId)
                    if (!fileExists) {
                        Log.w(TAG, "Skipping missing/trashed Drive file ${item.driveFileId} during reorganization")
                        continue
                    }
                    totalShortcuts += syncShortcutsForFile(
                        token = token,
                        mainFolderId = mainFolderId,
                        driveFileId = item.driveFileId,
                        title = item.title,
                        tags = item.tags,
                        folderCache = folderCache
                    )
                }
                totalShortcuts
            }
        }
    }

    suspend fun downloadOriginalPng(
        driveFileId: String,
        onProgress: (String) -> Unit = {}
    ): Result<ByteArray> = withContext(Dispatchers.IO) {
        if (!isSignedIn()) {
            return@withContext Result.failure(DriveSignInRequiredException())
        }
        if (driveFileId.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Missing Google Drive file ID."))
        }
        runCatching {
            withDriveToken { token ->
                onProgress("Downloading full original from Google Drive…")
                val req = Request.Builder()
                    .url("$DRIVE_FILES_API/$driveFileId?alt=media")
                    .header("Authorization", "Bearer $token")
                    .get()
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (resp.code == 401) throw UnauthorizedDriveException()
                    if (resp.code == 404) {
                        throw IOException("File was not found in Google Drive. It may have been deleted or moved.")
                    }
                    if (!resp.isSuccessful) {
                        throw IOException("Google Drive download failed (HTTP ${resp.code}): ${resp.body?.string().orEmpty().take(180)}")
                    }
                    val bytes = resp.body?.bytes()
                        ?: throw IOException("Empty response from Google Drive.")
                    if (bytes.isEmpty()) throw IOException("Downloaded Google Drive file is empty.")
                    bytes
                }
            }
        }
    }

    suspend fun deleteDriveOriginal(driveFileId: String): Result<Unit> = withContext(Dispatchers.IO) {
        if (driveFileId.isBlank() || !isSignedIn()) return@withContext Result.success(Unit)
        runCatching {
            withDriveToken { token ->
                deleteShortcutsForFile(token, driveFileId)
                deleteDriveFileById(token, driveFileId)
            }
        }
    }

    private suspend fun getOrCreateColorNestFolder(token: String): String {
        val cachedId = preferences.getSnapshot().driveFolderId
        if (cachedId.isNotBlank() && verifyFolderExists(token, cachedId)) {
            return cachedId
        }
        val escapedMain = DriveTagFolders.escapeDriveQueryLiteral(FOLDER_NAME)
        val query = "mimeType='${DriveTagFolders.FOLDER_MIME_TYPE}' and name='$escapedMain' and trashed=false"
        val encodedQuery = URLEncoder.encode(query, "UTF-8")
        val searchReq = Request.Builder()
            .url("$DRIVE_FILES_API?q=$encodedQuery&fields=files(id,name)&pageSize=5")
            .header("Authorization", "Bearer $token")
            .get()
            .build()
        httpClient.newCall(searchReq).execute().use { resp ->
            if (resp.code == 401) throw UnauthorizedDriveException()
            if (resp.isSuccessful) {
                val json = JSONObject(resp.body?.string().orEmpty())
                val files = json.optJSONArray("files")
                if (files != null && files.length() > 0) {
                    val id = files.getJSONObject(0).optString("id")
                    if (id.isNotBlank()) {
                        preferences.setDriveFolderId(id)
                        return id
                    }
                }
            }
        }

        // Create "ColorNest Originals" folder
        val meta = JSONObject()
            .put("name", FOLDER_NAME)
            .put("mimeType", "application/vnd.google-apps.folder")
            .toString()
        val createReq = Request.Builder()
            .url("$DRIVE_FILES_API?fields=id")
            .header("Authorization", "Bearer $token")
            .post(meta.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        httpClient.newCall(createReq).execute().use { resp ->
            if (resp.code == 401) throw UnauthorizedDriveException()
            if (!resp.isSuccessful) {
                throw IOException("Failed to create ColorNest Originals folder in Drive (HTTP ${resp.code}): ${resp.body?.string().orEmpty().take(180)}")
            }
            val id = JSONObject(resp.body?.string().orEmpty()).getString("id")
            preferences.setDriveFolderId(id)
            return id
        }
    }

    private fun verifyFolderExists(token: String, folderId: String): Boolean {
        val req = Request.Builder()
            .url("$DRIVE_FILES_API/$folderId?fields=id,trashed")
            .header("Authorization", "Bearer $token")
            .get()
            .build()
        return httpClient.newCall(req).execute().use { resp ->
            if (resp.code == 401) throw UnauthorizedDriveException()
            if (!resp.isSuccessful) return@use false
            val json = runCatching { JSONObject(resp.body?.string().orEmpty()) }.getOrNull()
                ?: return@use false
            !json.optBoolean("trashed", false) && json.optString("id").isNotBlank()
        }
    }

    private fun createMultipartPng(
        token: String,
        fileName: String,
        folderId: String,
        pngBytes: ByteArray
    ): UploadedDriveOriginal {
        val metadata = JSONObject()
            .put("name", fileName)
            .put("parents", org.json.JSONArray().put(folderId))
            .toString()
        val body = MultipartBody.Builder()
            .setType("multipart/related".toMediaType())
            .addPart(metadata.toRequestBody("application/json; charset=UTF-8".toMediaType()))
            .addPart(pngBytes.toRequestBody("image/png".toMediaType()))
            .build()
        val req = Request.Builder()
            .url("$DRIVE_UPLOAD_API?uploadType=multipart&fields=id,size,name")
            .header("Authorization", "Bearer $token")
            .post(body)
            .build()
        return httpClient.newCall(req).execute().use { resp ->
            if (resp.code == 401) throw UnauthorizedDriveException()
            if (!resp.isSuccessful) {
                throw IOException("Google Drive upload failed (HTTP ${resp.code}): ${resp.body?.string().orEmpty().take(200)}")
            }
            val json = JSONObject(resp.body?.string().orEmpty())
            UploadedDriveOriginal(
                driveFileId = json.getString("id"),
                totalBytes = json.optString("size").toLongOrNull() ?: pngBytes.size.toLong()
            )
        }
    }

    private fun updateExistingFile(
        token: String,
        driveFileId: String,
        pngBytes: ByteArray
    ): UploadedDriveOriginal? {
        val req = Request.Builder()
            .url("$DRIVE_UPLOAD_API/$driveFileId?uploadType=media&fields=id,size,name")
            .header("Authorization", "Bearer $token")
            .patch(pngBytes.toRequestBody("image/png".toMediaType()))
            .build()
        return httpClient.newCall(req).execute().use { resp ->
            if (resp.code == 401) throw UnauthorizedDriveException()
            if (resp.code == 404) return@use null
            if (!resp.isSuccessful) {
                throw IOException("Google Drive update failed (HTTP ${resp.code}): ${resp.body?.string().orEmpty().take(200)}")
            }
            val json = JSONObject(resp.body?.string().orEmpty())
            UploadedDriveOriginal(
                driveFileId = json.getString("id"),
                totalBytes = json.optString("size").toLongOrNull() ?: pngBytes.size.toLong()
            )
        }
    }

    private data class ExistingDriveShortcut(
        val id: String,
        val name: String,
        val parents: List<String>,
        val tagKey: String
    )

    private fun deleteDriveFileById(token: String, fileId: String) {
        val req = Request.Builder()
            .url("$DRIVE_FILES_API/$fileId")
            .header("Authorization", "Bearer $token")
            .delete()
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (resp.code == 401) throw UnauthorizedDriveException()
            if (!resp.isSuccessful && resp.code != 404) {
                Log.w(TAG, "Drive delete returned HTTP ${resp.code} for $fileId")
            }
        }
    }

    /**
     * Ensures an existing original PNG lives directly inside the single main
     * "ColorNest Originals" folder. Returns false if the file is missing or trashed.
     */
    private fun ensureFileInMainFolder(
        token: String,
        fileId: String,
        mainFolderId: String
    ): Boolean {
        val getReq = Request.Builder()
            .url("$DRIVE_FILES_API/$fileId?fields=id,parents,trashed")
            .header("Authorization", "Bearer $token")
            .get()
            .build()
        val currentParents = httpClient.newCall(getReq).execute().use { resp ->
            if (resp.code == 401) throw UnauthorizedDriveException()
            if (resp.code == 404) return false
            if (!resp.isSuccessful) {
                Log.w(TAG, "Could not inspect parents for $fileId (HTTP ${resp.code})")
                return true
            }
            val json = JSONObject(resp.body?.string().orEmpty())
            if (json.optBoolean("trashed", false)) return false
            val parentsArray = json.optJSONArray("parents")
            buildList {
                if (parentsArray != null) {
                    for (i in 0 until parentsArray.length()) {
                        add(parentsArray.optString(i))
                    }
                }
            }
        }

        if (currentParents.size == 1 && currentParents[0] == mainFolderId) {
            return true
        }

        val toRemove = currentParents.filter { it.isNotBlank() && it != mainFolderId }
        val params = buildList {
            if (mainFolderId !in currentParents) {
                add("addParents=${URLEncoder.encode(mainFolderId, "UTF-8")}")
            }
            if (toRemove.isNotEmpty()) {
                add("removeParents=${URLEncoder.encode(toRemove.joinToString(","), "UTF-8")}")
            }
            add("fields=id,parents")
        }.joinToString("&")

        val patchReq = Request.Builder()
            .url("$DRIVE_FILES_API/$fileId?$params")
            .header("Authorization", "Bearer $token")
            .patch("{}".toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        httpClient.newCall(patchReq).execute().use { resp ->
            if (resp.code == 401) throw UnauthorizedDriveException()
            if (!resp.isSuccessful && resp.code != 404) {
                Log.w(TAG, "Failed moving $fileId into $FOLDER_NAME (HTTP ${resp.code})")
            }
        }
        return true
    }

    private fun deleteShortcutsForFile(token: String, targetDriveFileId: String) {
        val shortcuts = listShortcutsForTarget(token, targetDriveFileId)
        for (shortcut in shortcuts) {
            deleteDriveFileById(token, shortcut.id)
        }
    }

    private fun syncShortcutsForFile(
        token: String,
        mainFolderId: String,
        driveFileId: String,
        title: String,
        tags: List<String>,
        folderCache: MutableMap<String, String>
    ): Int {
        val cleanShortcutName = sanitizeDriveFileName(title)
        val desiredTags = linkedMapOf<String, String>()
        for (tag in DriveTagFolders.deduplicateTags(tags)) {
            val tagKey = DriveTagFolders.compactAppPropTagKey(tag)
            if (tagKey.isNotEmpty() && tagKey !in desiredTags) {
                desiredTags[tagKey] = tag
            }
        }

        val desiredFolderIds = mutableMapOf<String, String>()
        for ((tagKey, folderName) in desiredTags) {
            desiredFolderIds[tagKey] = getOrCreateTagFolder(
                token = token,
                mainFolderId = mainFolderId,
                tagKey = tagKey,
                folderName = folderName,
                folderCache = folderCache
            )
        }

        val existing = listShortcutsForTarget(token, driveFileId)
        val keptTagKeys = mutableSetOf<String>()
        for (shortcut in existing) {
            val expectedFolderId = desiredFolderIds[shortcut.tagKey]
            val matchesExpectedFolder = expectedFolderId != null && expectedFolderId in shortcut.parents
            if (matchesExpectedFolder && shortcut.tagKey !in keptTagKeys) {
                keptTagKeys.add(shortcut.tagKey)
                if (shortcut.name != cleanShortcutName) {
                    renameDriveFile(token, shortcut.id, cleanShortcutName)
                }
            } else {
                deleteDriveFileById(token, shortcut.id)
            }
        }

        var activeCount = keptTagKeys.size
        for ((tagKey, folderName) in desiredTags) {
            if (tagKey in keptTagKeys) continue
            val tagFolderId = desiredFolderIds[tagKey] ?: continue
            createShortcut(
                token = token,
                shortcutName = cleanShortcutName,
                tagFolderId = tagFolderId,
                targetDriveFileId = driveFileId,
                tagKey = tagKey
            )
            activeCount++
        }
        return activeCount
    }

    private fun loadExistingTagFolders(
        token: String,
        mainFolderId: String
    ): MutableMap<String, String> {
        val cache = mutableMapOf<String, String>()
        val escapedParent = DriveTagFolders.escapeDriveQueryLiteral(mainFolderId)
        val query = "mimeType='${DriveTagFolders.FOLDER_MIME_TYPE}' and '$escapedParent' in parents and trashed=false"
        var pageToken: String? = null
        do {
            val urlBuilder = StringBuilder(DRIVE_FILES_API)
                .append("?q=").append(URLEncoder.encode(query, "UTF-8"))
                .append("&fields=").append(URLEncoder.encode("nextPageToken,files(id,name,appProperties)", "UTF-8"))
                .append("&pageSize=100")
            if (!pageToken.isNullOrBlank()) {
                urlBuilder.append("&pageToken=").append(URLEncoder.encode(pageToken, "UTF-8"))
            }
            val req = Request.Builder()
                .url(urlBuilder.toString())
                .header("Authorization", "Bearer $token")
                .get()
                .build()
            pageToken = httpClient.newCall(req).execute().use { resp ->
                if (resp.code == 401) throw UnauthorizedDriveException()
                if (!resp.isSuccessful) return@use null
                val json = JSONObject(resp.body?.string().orEmpty())
                val files = json.optJSONArray("files")
                if (files != null) {
                    for (i in 0 until files.length()) {
                        val file = files.getJSONObject(i)
                        val id = file.optString("id")
                        if (id.isBlank()) continue
                        val appProps = file.optJSONObject("appProperties")
                        val propKey = appProps?.optString(DriveTagFolders.APP_PROP_TAG_KEY).orEmpty()
                        if (propKey.isNotBlank()) {
                            cache["$mainFolderId::$propKey"] = id
                        }
                        val name = file.optString("name")
                        if (name.isNotBlank()) {
                            val nameKey = DriveTagFolders.compactAppPropTagKey(name)
                            if (nameKey.isNotBlank()) {
                                cache.putIfAbsent("$mainFolderId::$nameKey", id)
                            }
                        }
                    }
                }
                json.optString("nextPageToken").takeIf { it.isNotBlank() }
            }
        } while (!pageToken.isNullOrBlank())
        return cache
    }

    private fun getOrCreateTagFolder(
        token: String,
        mainFolderId: String,
        tagKey: String,
        folderName: String,
        folderCache: MutableMap<String, String>
    ): String {
        val cacheKey = "$mainFolderId::$tagKey"
        folderCache[cacheKey]?.let { return it }

        val escapedParent = DriveTagFolders.escapeDriveQueryLiteral(mainFolderId)
        val escapedTagKey = DriveTagFolders.escapeDriveQueryLiteral(tagKey)
        val propQuery = "mimeType='${DriveTagFolders.FOLDER_MIME_TYPE}' " +
            "and '$escapedParent' in parents and trashed=false " +
            "and appProperties has { key='${DriveTagFolders.APP_PROP_TAG_KEY}' and value='$escapedTagKey' }"
        findFirstFileId(token, propQuery)?.let { foundId ->
            folderCache[cacheKey] = foundId
            return foundId
        }

        val escapedName = DriveTagFolders.escapeDriveQueryLiteral(folderName)
        val nameQuery = "mimeType='${DriveTagFolders.FOLDER_MIME_TYPE}' " +
            "and name='$escapedName' and '$escapedParent' in parents and trashed=false"
        findFirstFileId(token, nameQuery)?.let { foundId ->
            folderCache[cacheKey] = foundId
            return foundId
        }

        val meta = JSONObject()
            .put("name", folderName)
            .put("mimeType", DriveTagFolders.FOLDER_MIME_TYPE)
            .put("parents", org.json.JSONArray().put(mainFolderId))
            .put("appProperties", JSONObject().put(DriveTagFolders.APP_PROP_TAG_KEY, tagKey))
            .toString()
        val req = Request.Builder()
            .url("$DRIVE_FILES_API?fields=id")
            .header("Authorization", "Bearer $token")
            .post(meta.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        return httpClient.newCall(req).execute().use { resp ->
            if (resp.code == 401) throw UnauthorizedDriveException()
            if (!resp.isSuccessful) {
                throw IOException("Failed to create tag folder \"$folderName\" in Drive (HTTP ${resp.code}): ${resp.body?.string().orEmpty().take(180)}")
            }
            val id = JSONObject(resp.body?.string().orEmpty()).getString("id")
            folderCache[cacheKey] = id
            id
        }
    }

    private fun findFirstFileId(token: String, query: String): String? {
        val req = Request.Builder()
            .url("$DRIVE_FILES_API?q=${URLEncoder.encode(query, "UTF-8")}&fields=files(id)&pageSize=5")
            .header("Authorization", "Bearer $token")
            .get()
            .build()
        return httpClient.newCall(req).execute().use { resp ->
            if (resp.code == 401) throw UnauthorizedDriveException()
            if (!resp.isSuccessful) return@use null
            val files = JSONObject(resp.body?.string().orEmpty()).optJSONArray("files")
            if (files != null && files.length() > 0) {
                files.getJSONObject(0).optString("id").takeIf { it.isNotBlank() }
            } else {
                null
            }
        }
    }

    private fun listShortcutsForTarget(
        token: String,
        targetDriveFileId: String
    ): List<ExistingDriveShortcut> {
        val escapedTarget = DriveTagFolders.escapeDriveQueryLiteral(targetDriveFileId)
        val query = "mimeType='${DriveTagFolders.SHORTCUT_MIME_TYPE}' and trashed=false " +
            "and appProperties has { key='${DriveTagFolders.APP_PROP_TARGET_ID}' and value='$escapedTarget' }"
        val result = mutableListOf<ExistingDriveShortcut>()
        var pageToken: String? = null
        do {
            val urlBuilder = StringBuilder(DRIVE_FILES_API)
                .append("?q=").append(URLEncoder.encode(query, "UTF-8"))
                .append("&fields=").append(URLEncoder.encode("nextPageToken,files(id,name,parents,appProperties)", "UTF-8"))
                .append("&pageSize=100")
            if (!pageToken.isNullOrBlank()) {
                urlBuilder.append("&pageToken=").append(URLEncoder.encode(pageToken, "UTF-8"))
            }
            val req = Request.Builder()
                .url(urlBuilder.toString())
                .header("Authorization", "Bearer $token")
                .get()
                .build()
            pageToken = httpClient.newCall(req).execute().use { resp ->
                if (resp.code == 401) throw UnauthorizedDriveException()
                if (!resp.isSuccessful) {
                    throw IOException("Failed to list Drive shortcuts (HTTP ${resp.code}): ${resp.body?.string().orEmpty().take(180)}")
                }
                val json = JSONObject(resp.body?.string().orEmpty())
                val files = json.optJSONArray("files")
                if (files != null) {
                    for (i in 0 until files.length()) {
                        val file = files.getJSONObject(i)
                        val id = file.optString("id")
                        if (id.isBlank()) continue
                        val parentsJson = file.optJSONArray("parents")
                        val parents = buildList {
                            if (parentsJson != null) {
                                for (p in 0 until parentsJson.length()) {
                                    add(parentsJson.optString(p))
                                }
                            }
                        }
                        val tagKey = file.optJSONObject("appProperties")
                            ?.optString(DriveTagFolders.APP_PROP_TAG_KEY)
                            .orEmpty()
                        result.add(
                            ExistingDriveShortcut(
                                id = id,
                                name = file.optString("name"),
                                parents = parents,
                                tagKey = tagKey
                            )
                        )
                    }
                }
                json.optString("nextPageToken").takeIf { it.isNotBlank() }
            }
        } while (!pageToken.isNullOrBlank())
        return result
    }

    private fun createShortcut(
        token: String,
        shortcutName: String,
        tagFolderId: String,
        targetDriveFileId: String,
        tagKey: String
    ) {
        val meta = JSONObject()
            .put("name", shortcutName)
            .put("mimeType", DriveTagFolders.SHORTCUT_MIME_TYPE)
            .put("parents", org.json.JSONArray().put(tagFolderId))
            .put("shortcutDetails", JSONObject().put("targetId", targetDriveFileId))
            .put(
                "appProperties",
                JSONObject()
                    .put(DriveTagFolders.APP_PROP_TARGET_ID, targetDriveFileId)
                    .put(DriveTagFolders.APP_PROP_TAG_KEY, tagKey)
            )
            .toString()
        val req = Request.Builder()
            .url("$DRIVE_FILES_API?fields=id")
            .header("Authorization", "Bearer $token")
            .post(meta.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (resp.code == 401) throw UnauthorizedDriveException()
            if (!resp.isSuccessful) {
                throw IOException("Failed to create Drive shortcut \"$shortcutName\" (HTTP ${resp.code}): ${resp.body?.string().orEmpty().take(180)}")
            }
        }
    }

    private fun renameDriveFile(token: String, fileId: String, newName: String) {
        val body = JSONObject()
            .put("name", newName)
            .toString()
            .toRequestBody("application/json; charset=utf-8".toMediaType())
        val req = Request.Builder()
            .url("$DRIVE_FILES_API/$fileId?fields=id,name")
            .header("Authorization", "Bearer $token")
            .patch(body)
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (resp.code == 401) throw UnauthorizedDriveException()
            if (!resp.isSuccessful && resp.code != 404) {
                Log.w(TAG, "Drive rename returned HTTP ${resp.code} for $fileId")
            }
        }
    }

    private fun sanitizeDriveFileName(rawTitle: String): String {
        val cleaned = rawTitle
            .replace(Regex("[^A-Za-z0-9._\\- ]+"), "_")
            .replace(Regex("\\s+"), " ")
            .trim(' ', '.', '_', '-')
            .take(80)
            .ifBlank { "ColorNest_Page" }
        return "$cleaned.png"
    }
}
