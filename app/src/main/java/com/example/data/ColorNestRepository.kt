package com.example.data

import android.content.Context
import android.net.Uri
import com.example.cloud.DriveShortcutTarget
import com.example.cloud.DriveSignInRequiredException
import com.example.cloud.DriveTagFolders
import com.example.cloud.GoogleDriveOriginalRepository
import kotlinx.coroutines.flow.Flow
import java.io.File

data class DuplicateCluster(
    val id: String,
    val pages: List<ColoringPage>
)

data class ResolvedOriginal(
    val file: File,
    val isTempCloudDownload: Boolean
)

class ColorNestRepository(context: Context) {
    private val db = ColorNestDatabase.getInstance(context)
    val dao: ColoringPageDao = db.coloringPageDao()
    val pageStorage = PageStorage(context)
    val preferences = PreferencesRepository(context)
    val cloudRepo = GoogleDriveOriginalRepository(context, preferences)
    val backupManager = BackupManager(context, dao, pageStorage, cloudRepo)

    val allPages: Flow<List<ColoringPage>> = dao.observeAll()
    val appPreferences: Flow<AppPreferences> = preferences.preferences

    suspend fun getPageById(id: Long): ColoringPage? = dao.getById(id)

    suspend fun ensureAllWhitePreviews() {
        val pages = dao.getAll()
        for (page in pages) {
            if (page.previewFileName.isBlank() || !pageStorage.previewFileFor(page.previewFileName).exists()) {
                val created = pageStorage.ensureWhitePreview(page)
                if (created != null) {
                    val size = if (page.originalByteSize > 0L) page.originalByteSize
                    else pageStorage.fileFor(page.imageFileName).takeIf { it.exists() }?.length() ?: 0L
                    dao.update(page.copy(previewFileName = created, originalByteSize = size))
                }
            }
        }
    }

    suspend fun updatePage(page: ColoringPage) {
        dao.update(page.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun applyBookTagsToIds(ids: List<Long>, tags: BookTagDefaults): Int {
        if (ids.isEmpty() || !tags.hasAnyValue) return 0
        val now = System.currentTimeMillis()
        val existing = dao.getByIds(ids)
        if (existing.isEmpty()) return 0
        val updated = existing.map { tags.applyTo(it, now = now) }
        dao.updateAll(updated)
        return updated.size
    }

    suspend fun setFavorite(page: ColoringPage, favorite: Boolean) {
        dao.update(page.copy(isFavorite = favorite, updatedAt = System.currentTimeMillis()))
    }

    suspend fun setFavoriteBulk(ids: Set<Long>, favorite: Boolean) {
        if (ids.isNotEmpty()) dao.setFavoriteForIds(ids.toList(), favorite)
    }

    suspend fun setCompleted(id: Long, completed: Boolean) {
        val status = if (completed) PageStatus.COMPLETED.storageKey else PageStatus.NOT_STARTED.storageKey
        dao.setStatus(id, status, completed)
    }

    suspend fun setStatus(id: Long, status: PageStatus) {
        dao.setStatus(id, status.storageKey, status == PageStatus.COMPLETED)
    }

    suspend fun recordShare(id: Long) {
        dao.recordShare(id)
    }

    suspend fun deletePages(pages: List<ColoringPage>) {
        if (pages.isEmpty()) return
        dao.deleteByIds(pages.map { it.id })
        pages.forEach { page ->
            pageStorage.deleteFile(page.imageFileName)
            pageStorage.deletePreviewFile(page.previewFileName)
            if (page.cloudPageId.isNotBlank() && cloudRepo.isSignedIn()) {
                cloudRepo.deleteDriveOriginal(page.cloudPageId)
            }
        }
    }

    /**
     * Resolves a usable full-resolution PNG file for sharing/exporting/PSD writing.
     * If the page is offloaded to the cloud, downloads it to a temporary cache file.
     */
    suspend fun resolveOriginalForUse(
        page: ColoringPage,
        onProgress: (String) -> Unit = {}
    ): Result<ResolvedOriginal> {
        val local = pageStorage.fileFor(page.imageFileName)
        if (!page.isOriginalOffloaded && page.imageFileName.isNotBlank() && local.exists()) {
            return Result.success(ResolvedOriginal(local, isTempCloudDownload = false))
        }
        if (page.cloudPageId.isBlank()) {
            return Result.failure(IllegalStateException("Full-resolution original is unavailable."))
        }
        if (!cloudRepo.isSignedIn()) {
            return Result.failure(DriveSignInRequiredException())
        }
        onProgress("Downloading original from Google Drive…")
        val bytesResult = cloudRepo.downloadOriginalPng(page.cloudPageId, onProgress)
        return bytesResult.map { bytes ->
            val tempFile = pageStorage.writeTempCloudFile(page.cloudPageId, bytes)
            ResolvedOriginal(tempFile, isTempCloudDownload = true)
        }
    }

    suspend fun offloadPageToCloud(
        page: ColoringPage,
        onProgress: (String) -> Unit = {}
    ): Result<ColoringPage> {
        if (page.isOriginalOffloaded && page.cloudPageId.isNotBlank()) {
            return Result.success(page)
        }
        if (!cloudRepo.isSignedIn()) {
            return Result.failure(DriveSignInRequiredException())
        }
        val bytes = pageStorage.readBytes(page.imageFileName)
            ?: return Result.failure(IllegalStateException("Local original file not found."))

        // Guarantee white-background preview exists locally BEFORE deleting full-res original!
        val previewName = pageStorage.ensureWhitePreview(page)
            ?: return Result.failure(IllegalStateException("Failed to create local white preview."))

        val uploadResult = cloudRepo.uploadOriginalPng(
            title = page.title,
            pngBytes = bytes,
            existingDriveFileId = page.cloudPageId,
            tags = DriveTagFolders.extractTags(page),
            onProgress = onProgress
        )
        return uploadResult.map { uploaded ->
            pageStorage.deleteFile(page.imageFileName)
            val updated = page.copy(
                previewFileName = previewName,
                isOriginalOffloaded = true,
                cloudPageId = uploaded.driveFileId,
                cloudChunkCount = 0,
                originalByteSize = uploaded.totalBytes,
                updatedAt = System.currentTimeMillis()
            )
            dao.update(updated)
            updated
        }
    }

    suspend fun syncPageDriveShortcuts(page: ColoringPage): Result<Int> {
        if (page.cloudPageId.isBlank() || !cloudRepo.isSignedIn()) {
            return Result.success(0)
        }
        return cloudRepo.syncTagShortcuts(
            driveFileId = page.cloudPageId,
            title = page.title,
            tags = DriveTagFolders.extractTags(page)
        )
    }

    suspend fun syncAllDriveTagShortcuts(
        pages: List<ColoringPage>,
        onProgress: (String) -> Unit = {}
    ): Result<Int> {
        val targets = pages
            .filter { it.cloudPageId.isNotBlank() }
            .map { page ->
                DriveShortcutTarget(
                    driveFileId = page.cloudPageId,
                    title = page.title,
                    tags = DriveTagFolders.extractTags(page)
                )
            }
        if (targets.isEmpty()) return Result.success(0)
        return cloudRepo.syncAllTagShortcuts(targets, onProgress)
    }

    suspend fun downloadPageBackToDevice(
        page: ColoringPage,
        onProgress: (String) -> Unit = {}
    ): Result<ColoringPage> {
        if (!page.isOriginalOffloaded && pageStorage.hasLocalOriginal(page)) {
            return Result.success(page)
        }
        if (page.cloudPageId.isBlank()) {
            return Result.failure(IllegalStateException("No Google Drive file linked to this page."))
        }
        if (!cloudRepo.isSignedIn()) {
            return Result.failure(DriveSignInRequiredException())
        }
        val bytesResult = cloudRepo.downloadOriginalPng(page.cloudPageId, onProgress)
        return bytesResult.map { bytes ->
            val asset = pageStorage.writeRawPngBytes(bytes, page.imageFileName.ifBlank { null })
            val updated = page.copy(
                imageFileName = asset.fileName,
                previewFileName = page.previewFileName.ifBlank { asset.previewFileName },
                isOriginalOffloaded = false,
                originalByteSize = asset.originalByteSize,
                updatedAt = System.currentTimeMillis()
            )
            dao.update(updated)
            updated
        }
    }

    suspend fun importUris(
        uris: List<Uri>,
        stripWhiteBackground: Boolean,
        offloadToCloud: Boolean,
        defaultStatus: PageStatus = PageStatus.NOT_STARTED,
        initialTags: BookTagDefaults? = null,
        mimeResolver: (Uri) -> String?,
        onProgress: (String) -> Unit
    ): List<Long> {
        val insertedIds = mutableListOf<Long>()
        for ((idx, uri) in uris.withIndex()) {
            val mime = mimeResolver(uri).orEmpty()
            val name = pageStorage.queryDisplayName(uri)
            val isPdf = mime.equals("application/pdf", ignoreCase = true) ||
                name.endsWith(".pdf", ignoreCase = true)
            if (isPdf) {
                onProgress("Rendering PDF ${idx + 1}/${uris.size}…")
                val rendered = pageStorage.importPdfPages(uri, stripWhiteBackground) { cur, tot ->
                    onProgress("Rendering $name ($cur/$tot)…")
                }
                for ((title, asset) in rendered) {
                    val basePage = ColoringPage(
                        title = title,
                        imageFileName = asset.fileName,
                        previewFileName = asset.previewFileName,
                        isTransparentPng = asset.isTransparentPng,
                        originalByteSize = asset.originalByteSize,
                        isCompleted = defaultStatus == PageStatus.COMPLETED,
                        status = defaultStatus.storageKey,
                        sourceType = PageSourceType.PDF.storageKey,
                        visualHash = asset.visualHash
                    )
                    val insertedId = dao.insert(initialTags?.applyTo(basePage) ?: basePage)
                    insertedIds.add(insertedId)
                }
            } else {
                onProgress("Importing $name (${idx + 1}/${uris.size})…")
                val imported = pageStorage.importImageFromUri(uri, stripWhiteBackground)
                if (imported != null) {
                    val (title, asset) = imported
                    val basePage = ColoringPage(
                        title = title,
                        imageFileName = asset.fileName,
                        previewFileName = asset.previewFileName,
                        isTransparentPng = asset.isTransparentPng,
                        originalByteSize = asset.originalByteSize,
                        isCompleted = defaultStatus == PageStatus.COMPLETED,
                        status = defaultStatus.storageKey,
                        sourceType = PageSourceType.IMAGE.storageKey,
                        visualHash = asset.visualHash
                    )
                    val insertedId = dao.insert(initialTags?.applyTo(basePage) ?: basePage)
                    insertedIds.add(insertedId)
                }
            }
        }
        // Finish importing the entire batch locally before attempting any cloud work.
        // Consent is never launched from inside an import. Failed uploads retain
        // their full local originals and can be retried from the storage settings.
        if (offloadToCloud && insertedIds.isNotEmpty()) {
            val auth = cloudRepo.authorizeDrive()
            if (auth is com.example.cloud.DriveAuthStatus.Ready) {
                for (id in insertedIds) {
                    val page = dao.getById(id) ?: continue
                    val result = offloadPageToCloud(page, onProgress)
                    if (result.isFailure) {
                        onProgress("Drive upload deferred; remaining originals are kept on this device.")
                        break
                    }
                }
            } else {
                onProgress("Drive authorization required; originals kept on this device.")
            }
        }
        return insertedIds
    }

    suspend fun createUserGalleryCopy(original: ColoringPage): ColoringPage {
        val resolved = resolveOriginalForUse(original).getOrThrow()
        try {
            val tempAsset = pageStorage.writeRawPngBytes(resolved.file.readBytes())
            val copy = original.copy(
                id = 0L,
                title = "${original.title} (Copy)",
                imageFileName = tempAsset.fileName,
                previewFileName = tempAsset.previewFileName,
                isTransparentPng = tempAsset.isTransparentPng,
                isOriginalOffloaded = false,
                cloudPageId = "",
                cloudChunkCount = 0,
                originalByteSize = tempAsset.originalByteSize,
                isCompleted = false,
                status = PageStatus.NOT_STARTED.storageKey,
                isUserGalleryCopy = true,
                parentOriginalId = if (original.isUserGalleryCopy) original.parentOriginalId else original.id,
                shareCount = 0,
                lastSharedAt = null,
                visualHash = tempAsset.visualHash,
                createdAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis()
            )
            val newId = dao.insert(copy)
            return copy.copy(id = newId)
        } finally {
            if (resolved.isTempCloudDownload) pageStorage.deleteTempCloudFile(resolved.file)
        }
    }

    suspend fun addColoredCopyFromUri(original: ColoringPage, uri: Uri): ColoringPage? {
        val imported = pageStorage.importImageFromUri(uri, stripWhiteBackground = false) ?: return null
        val (_, asset) = imported
        val parentId = if (original.isUserGalleryCopy) original.parentOriginalId else original.id
        val copy = ColoringPage(
            title = "${original.title} (Colored)",
            category = original.category,
            subcategory = original.subcategory,
            topic = original.topic,
            difficulty = original.difficulty,
            theme = original.theme,
            notes = original.notes,
            imageFileName = asset.fileName,
            previewFileName = asset.previewFileName,
            isTransparentPng = asset.isTransparentPng,
            isOriginalOffloaded = false,
            cloudPageId = "",
            cloudChunkCount = 0,
            originalByteSize = asset.originalByteSize,
            isFavorite = false,
            isCompleted = false,
            status = PageStatus.NOT_STARTED.storageKey,
            isUserGalleryCopy = true,
            parentOriginalId = parentId,
            shareCount = 0,
            lastSharedAt = null,
            visualHash = asset.visualHash,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )
        val newId = dao.insert(copy)
        return copy.copy(id = newId)
    }

    suspend fun replaceCopyImage(copy: ColoringPage, uri: Uri, stripWhiteBackground: Boolean): ColoringPage? {
        val imported = pageStorage.importImageFromUri(uri, stripWhiteBackground) ?: return null
        val (_, asset) = imported
        val oldFile = copy.imageFileName
        val oldPreview = copy.previewFileName
        val updated = copy.copy(
            imageFileName = asset.fileName,
            previewFileName = asset.previewFileName,
            isTransparentPng = asset.isTransparentPng,
            isOriginalOffloaded = false,
            cloudPageId = "",
            cloudChunkCount = 0,
            originalByteSize = asset.originalByteSize,
            visualHash = asset.visualHash,
            isUserGalleryCopy = true,
            updatedAt = System.currentTimeMillis()
        )
        dao.update(updated)
        if (oldFile != asset.fileName) pageStorage.deleteFile(oldFile)
        if (oldPreview != asset.previewFileName) pageStorage.deletePreviewFile(oldPreview)
        return updated
    }

    suspend fun convertToTransparent(pages: List<ColoringPage>): Int {
        var converted = 0
        for (page in pages) {
            if (page.isOriginalOffloaded) {
                val resolved = resolveOriginalForUse(page).getOrNull() ?: continue
                try {
                    val tempAsset = pageStorage.writeRawPngBytes(resolved.file.readBytes(), page.imageFileName.ifBlank { null })
                    val stripped = pageStorage.convertExistingToTransparent(tempAsset.fileName, page.previewFileName)
                    if (stripped != null) {
                        val updated = page.copy(
                            imageFileName = stripped.fileName,
                            previewFileName = stripped.previewFileName,
                            isTransparentPng = true,
                            isOriginalOffloaded = false,
                            originalByteSize = stripped.originalByteSize,
                            visualHash = stripped.visualHash,
                            updatedAt = System.currentTimeMillis()
                        )
                        dao.update(updated)
                        if (cloudRepo.isSignedIn()) {
                            offloadPageToCloud(updated)
                        }
                        converted++
                    }
                } finally {
                    if (resolved.isTempCloudDownload) pageStorage.deleteTempCloudFile(resolved.file)
                }
            } else {
                val asset = pageStorage.convertExistingToTransparent(page.imageFileName, page.previewFileName)
                if (asset != null) {
                    dao.update(
                        page.copy(
                            previewFileName = asset.previewFileName,
                            isTransparentPng = true,
                            originalByteSize = asset.originalByteSize,
                            visualHash = asset.visualHash,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                    converted++
                }
            }
        }
        return converted
    }

    suspend fun findVisualDuplicates(maxHammingDistance: Int = 6): List<DuplicateCluster> {
        val pages = dao.getAll()
        if (pages.size < 2) return emptyList()

        val candidates = pages.filter { !it.isUserGalleryCopy && it.visualHash.isNotBlank() }
        val visited = BooleanArray(candidates.size)
        val clusters = mutableListOf<DuplicateCluster>()

        for (i in candidates.indices) {
            if (visited[i]) continue
            val group = mutableListOf(candidates[i])
            visited[i] = true
            for (j in i + 1 until candidates.size) {
                if (visited[j]) continue
                val dist = PageStorage.hammingDistance(candidates[i].visualHash, candidates[j].visualHash)
                if (dist <= maxHammingDistance) {
                    group.add(candidates[j])
                    visited[j] = true
                }
            }
            if (group.size > 1) {
                clusters.add(
                    DuplicateCluster(
                        id = "dup_${candidates[i].id}",
                        pages = group.sortedBy { it.createdAt }
                    )
                )
            }
        }
        return clusters
    }
}
