package com.example.ui

import android.app.Application
import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.cloud.DriveAuthStatus
import com.example.cloud.DriveConsentRequiredException
import com.example.data.AppPreferences
import com.example.data.BookTagDefaults
import com.example.data.ColorNestRepository
import com.example.data.ColoringPage
import com.example.data.DuplicateCluster
import com.example.data.PageStatus
import com.example.export.ExportManager
import com.example.export.SafExportKind
import com.example.export.SaveExportResult
import com.example.ui.model.CategoryNode
import com.example.ui.model.LibraryFilter
import com.example.ui.model.LibraryStats
import com.example.ui.model.SortOrder
import com.example.ui.model.SubcategoryNode
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private const val TAG = "ColorNestViewModel"

sealed interface ColorNestEvent {
    data class Toast(val message: String) : ColorNestEvent
    data class LaunchIntent(val intent: Intent) : ColorNestEvent
    data class LaunchSafSave(
        val suggestedName: String,
        val mimeType: String,
        val kind: SafExportKind,
        val pageId: Long?
    ) : ColorNestEvent
    data class LaunchDriveConsent(val pendingIntent: PendingIntent) : ColorNestEvent
}

data class BusyState(
    val active: Boolean = false,
    val message: String = ""
)

data class LocalStorageSummary(
    val previewBytes: Long = 0L,
    val localOriginalBytes: Long = 0L,
    val offloadedCount: Int = 0,
    val localOriginalCount: Int = 0
)

class ColorNestViewModel(application: Application) : AndroidViewModel(application) {

    val repository = ColorNestRepository(application)
    private val exportManager = ExportManager(application, repository.pageStorage)

    val allPages: StateFlow<List<ColoringPage>> = repository.allPages
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val appPreferences: StateFlow<AppPreferences> = repository.appPreferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppPreferences())

    private val _selectedFilter = MutableStateFlow(LibraryFilter.ALL)
    val selectedFilter: StateFlow<LibraryFilter> = _selectedFilter.asStateFlow()

    private val _selectedCategory = MutableStateFlow<String?>(null)
    val selectedCategory: StateFlow<String?> = _selectedCategory.asStateFlow()

    private val _selectedSubcategory = MutableStateFlow<String?>(null)
    val selectedSubcategory: StateFlow<String?> = _selectedSubcategory.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _sortOrder = MutableStateFlow(SortOrder.NEWEST)
    val sortOrder: StateFlow<SortOrder> = _sortOrder.asStateFlow()

    private val _showInProgressInAll = MutableStateFlow(false)
    val showInProgressInAll: StateFlow<Boolean> = _showInProgressInAll.asStateFlow()

    private val _showCompletedInAll = MutableStateFlow(false)
    val showCompletedInAll: StateFlow<Boolean> = _showCompletedInAll.asStateFlow()

    private val _selectionMode = MutableStateFlow(false)
    val selectionMode: StateFlow<Boolean> = _selectionMode.asStateFlow()

    private val _selectedIds = MutableStateFlow<Set<Long>>(emptySet())
    val selectedIds: StateFlow<Set<Long>> = _selectedIds.asStateFlow()

    private val _activePageId = MutableStateFlow<Long?>(null)
    val activePageId: StateFlow<Long?> = _activePageId.asStateFlow()

    private val _pageBackStack = MutableStateFlow<List<Long>>(emptyList())

    private val _importedSessionIds = MutableStateFlow<List<Long>>(emptyList())
    val importedSessionIds: StateFlow<List<Long>> = _importedSessionIds.asStateFlow()

    private val _showSettings = MutableStateFlow(false)
    val showSettings: StateFlow<Boolean> = _showSettings.asStateFlow()

    private val _showSignInPrompt = MutableStateFlow(false)
    val showSignInPrompt: StateFlow<Boolean> = _showSignInPrompt.asStateFlow()

    private val _showDriveReorgPrompt = MutableStateFlow(false)
    val showDriveReorgPrompt: StateFlow<Boolean> = _showDriveReorgPrompt.asStateFlow()

    private val _currentUserEmail = MutableStateFlow<String?>(null)
    val currentUserEmail: StateFlow<String?> = _currentUserEmail.asStateFlow()

    private val _storageSummary = MutableStateFlow(LocalStorageSummary())
    val storageSummary: StateFlow<LocalStorageSummary> = _storageSummary.asStateFlow()

    private val _busyState = MutableStateFlow(BusyState())
    val busyState: StateFlow<BusyState> = _busyState.asStateFlow()


    private val _duplicateClusters = MutableStateFlow<List<DuplicateCluster>>(emptyList())
    val duplicateClusters: StateFlow<List<DuplicateCluster>> = _duplicateClusters.asStateFlow()

    private val _hasScannedDuplicates = MutableStateFlow(false)
    val hasScannedDuplicates: StateFlow<Boolean> = _hasScannedDuplicates.asStateFlow()

    private val _events = MutableSharedFlow<ColorNestEvent>(extraBufferCapacity = 16)
    val events = _events.asSharedFlow()

    private var pendingBackupBytes: ByteArray? = null
    private var pendingAfterDriveConsent: (() -> Unit)? = null

    private val _driveConnected = MutableStateFlow(false)
    val driveConnected: StateFlow<Boolean> = _driveConnected.asStateFlow()

    private val authListener = FirebaseAuth.AuthStateListener { auth ->
        _currentUserEmail.value = auth.currentUser?.email ?: auth.currentUser?.displayName
    }

    private data class ImportRequest(
        val uris: List<Uri>,
        val openInNotStarted: Boolean,
        val initialTags: BookTagDefaults? = null
    )

    private val importQueue = kotlinx.coroutines.channels.Channel<ImportRequest>(
        kotlinx.coroutines.channels.Channel.UNLIMITED
    )

    init {
        startImportQueue()
        runCatching {
            val auth = Firebase.auth
            val user = auth.currentUser
            _currentUserEmail.value = user?.email ?: user?.displayName
            auth.addAuthStateListener(authListener)
            if (user != null) {
                viewModelScope.launch {
                    val status = runCatching { repository.cloudRepo.authorizeDrive() }.getOrNull()
                    if (status is DriveAuthStatus.Ready) {
                        _driveConnected.value = true
                    }
                }
            }
        }
        viewModelScope.launch {
            runCatching { repository.ensureAllWhitePreviews() }
            refreshStorageSummary(allPages.value)
        }
        viewModelScope.launch {
            allPages.collect { pages ->
                refreshStorageSummary(pages)
            }
        }
        viewModelScope.launch {
            runCatching {
                val prefs = repository.preferences.getSnapshot()
                if (prefs.driveFolderReorgPromptHandled) return@launch
                val pages = repository.allPages.first()
                if (pages.any { it.cloudPageId.isNotBlank() }) {
                    _showDriveReorgPrompt.value = true
                } else {
                    repository.preferences.setDriveFolderReorgPromptHandled(true)
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        runCatching { Firebase.auth.removeAuthStateListener(authListener) }
    }

    fun refreshStorageSummary(pages: List<ColoringPage> = allPages.value) {
        viewModelScope.launch {
            val summary = withContext(Dispatchers.IO) {
                LocalStorageSummary(
                    previewBytes = repository.pageStorage.getPreviewStorageBytes(),
                    localOriginalBytes = repository.pageStorage.getOriginalStorageBytes(),
                    offloadedCount = pages.count { it.isOriginalOffloaded },
                    localOriginalCount = pages.count { !it.isOriginalOffloaded }
                )
            }
            _storageSummary.value = summary
        }
    }

    val stats: StateFlow<LibraryStats> = allPages.combine(_selectedFilter) { pages, _ ->
        val originals = pages.filter { !it.isUserGalleryCopy }
        val galleryCopies = pages.count { it.isUserGalleryCopy }
        LibraryStats(
            total = originals.size,
            originals = originals.size,
            galleryCopies = galleryCopies,
            favorites = originals.count { it.isFavorite },
            notStarted = originals.count { it.effectiveStatus == PageStatus.NOT_STARTED },
            completed = originals.count { it.effectiveStatus == PageStatus.COMPLETED },
            inProgress = originals.count { it.effectiveStatus == PageStatus.IN_PROGRESS },
            transparentCount = originals.count { it.isTransparentPng }
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), LibraryStats())

    val categoryTree: StateFlow<List<CategoryNode>> = allPages.combine(_selectedFilter) { pages, filter ->
        val scopedPages = if (filter == LibraryFilter.USER_GALLERY) {
            pages.filter { it.isUserGalleryCopy }
        } else {
            pages.filter { !it.isUserGalleryCopy }
        }
        scopedPages.groupBy { it.category.ifBlank { "Uncategorized" } }
            .entries
            .sortedBy { it.key.lowercase() }
            .map { (catName, catPages) ->
                val subs = catPages
                    .filter { it.subcategory.isNotBlank() }
                    .groupBy { it.subcategory }
                    .entries
                    .sortedBy { it.key.lowercase() }
                    .map { (subName, subPages) ->
                        SubcategoryNode(name = subName, count = subPages.size)
                    }
                CategoryNode(name = catName, count = catPages.size, subcategories = subs)
            }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filteredPages: StateFlow<List<ColoringPage>> = combine(
        allPages,
        _selectedFilter,
        _selectedCategory,
        _selectedSubcategory,
        _searchQuery,
        _sortOrder,
        _showInProgressInAll,
        _showCompletedInAll
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val pages = values[0] as List<ColoringPage>
        val filter = values[1] as LibraryFilter
        val category = values[2] as String?
        val subcategory = values[3] as String?
        val query = (values[4] as String).trim().lowercase()
        val sort = values[5] as SortOrder
        val includeInProgressInAll = values[6] as Boolean
        val includeCompletedInAll = values[7] as Boolean

        val filtered = pages.filter { page ->
            val status = page.effectiveStatus
            val matchesFilter = when (filter) {
                LibraryFilter.ALL -> !page.isUserGalleryCopy && when (status) {
                    PageStatus.NOT_STARTED -> true
                    PageStatus.IN_PROGRESS -> includeInProgressInAll
                    PageStatus.COMPLETED -> includeCompletedInAll
                }
                LibraryFilter.USER_GALLERY -> page.isUserGalleryCopy
                LibraryFilter.ORIGINALS -> !page.isUserGalleryCopy
                LibraryFilter.FAVORITES -> !page.isUserGalleryCopy && page.isFavorite
                LibraryFilter.NOT_STARTED -> !page.isUserGalleryCopy && status == PageStatus.NOT_STARTED
                LibraryFilter.IN_PROGRESS -> !page.isUserGalleryCopy && status == PageStatus.IN_PROGRESS
                LibraryFilter.COMPLETED -> !page.isUserGalleryCopy && status == PageStatus.COMPLETED
                LibraryFilter.EASY -> !page.isUserGalleryCopy && page.difficulty.equals("Easy", ignoreCase = true)
                LibraryFilter.MEDIUM -> !page.isUserGalleryCopy && page.difficulty.equals("Medium", ignoreCase = true)
                LibraryFilter.INTRICATE -> !page.isUserGalleryCopy && page.difficulty.equals("Intricate", ignoreCase = true)
            }
            val pageCat = page.category.ifBlank { "Uncategorized" }
            val matchesCategory = category == null || pageCat.equals(category, ignoreCase = true)
            val matchesSub = subcategory == null || page.subcategory.equals(subcategory, ignoreCase = true)
            val matchesQuery = query.isEmpty() || listOf(
                page.title,
                page.category,
                page.subcategory,
                page.topic,
                page.theme,
                page.difficulty,
                page.notes
            ).any { it.lowercase().contains(query) }
            matchesFilter && matchesCategory && matchesSub && matchesQuery
        }

        when (sort) {
            SortOrder.NEWEST -> filtered.sortedByDescending { it.createdAt }
            SortOrder.OLDEST -> filtered.sortedBy { it.createdAt }
            SortOrder.TITLE_ASC -> filtered.sortedBy { it.title.lowercase() }
            SortOrder.TITLE_DESC -> filtered.sortedByDescending { it.title.lowercase() }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activePage: StateFlow<ColoringPage?> = combine(allPages, _activePageId) { pages, id ->
        if (id == null) null else pages.firstOrNull { it.id == id }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val activePageColoredCopies: StateFlow<List<ColoringPage>> = combine(allPages, activePage) { pages, current ->
        if (current == null || current.isUserGalleryCopy) {
            emptyList()
        } else {
            pages.filter { it.isUserGalleryCopy && it.parentOriginalId == current.id }
                .sortedByDescending { it.createdAt }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activePageParentOriginal: StateFlow<ColoringPage?> = combine(allPages, activePage) { pages, current ->
        val parentId = current?.takeIf { it.isUserGalleryCopy }?.parentOriginalId ?: return@combine null
        pages.firstOrNull { it.id == parentId && !it.isUserGalleryCopy }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /** Returns the local solid-white-background preview file for display in cards and detail view. */
    fun fileForPage(page: ColoringPage): File = repository.pageStorage.displayFileFor(page)

    /** Returns the local full-resolution original file if it is currently stored on the device. */
    fun localOriginalFileForPage(page: ColoringPage): File? {
        if (page.isOriginalOffloaded) return null
        val file = repository.pageStorage.fileFor(page.imageFileName)
        return file.takeIf { it.exists() }
    }

    fun hasLocalOriginal(page: ColoringPage): Boolean =
        !page.isOriginalOffloaded && repository.pageStorage.hasLocalOriginal(page)

    fun setFilter(filter: LibraryFilter) {
        _selectedFilter.value = filter
    }

    fun selectCategory(category: String?, subcategory: String? = null) {
        _selectedCategory.value = category
        _selectedSubcategory.value = subcategory
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setSortOrder(order: SortOrder) {
        _sortOrder.value = order
    }

    fun setShowInProgressInAll(show: Boolean) {
        _showInProgressInAll.value = show
    }

    fun setShowCompletedInAll(show: Boolean) {
        _showCompletedInAll.value = show
    }

    fun clearAllFilters() {
        _selectedFilter.value = LibraryFilter.ALL
        _selectedCategory.value = null
        _selectedSubcategory.value = null
        _searchQuery.value = ""
    }

    fun openPage(pageId: Long) {
        _pageBackStack.value = emptyList()
        _importedSessionIds.value = emptyList()
        _activePageId.value = pageId
    }

    fun openChildCopy(copyId: Long) {
        val currentId = _activePageId.value
        if (currentId != null && currentId != copyId) {
            _pageBackStack.value = _pageBackStack.value + currentId
        }
        _activePageId.value = copyId
    }

    fun openImportedPageAt(index: Int) {
        val list = _importedSessionIds.value
        if (index !in list.indices) return
        _pageBackStack.value = emptyList()
        _activePageId.value = list[index]
    }

    fun openNextImportedPage() {
        val list = _importedSessionIds.value
        val currentId = _activePageId.value ?: return
        val currentIndex = list.indexOf(currentId)
        if (currentIndex >= 0 && currentIndex + 1 < list.size) {
            openImportedPageAt(currentIndex + 1)
        }
    }

    fun openPreviousImportedPage() {
        val list = _importedSessionIds.value
        val currentId = _activePageId.value ?: return
        val currentIndex = list.indexOf(currentId)
        if (currentIndex > 0) {
            openImportedPageAt(currentIndex - 1)
        }
    }

    fun dismissImportReviewSession() {
        _importedSessionIds.value = emptyList()
    }

    fun closePage() {
        val stack = _pageBackStack.value
        if (stack.isNotEmpty()) {
            val previousId = stack.last()
            _pageBackStack.value = stack.dropLast(1)
            _activePageId.value = previousId
        } else {
            _activePageId.value = null
            _importedSessionIds.value = emptyList()
        }
    }

    fun setShowSettings(show: Boolean) {
        _showSettings.value = show
    }

    fun dismissSignInPrompt() {
        _showSignInPrompt.value = false
    }

    fun dismissDriveFolderReorgPrompt() {
        _showDriveReorgPrompt.value = false
        viewModelScope.launch {
            repository.preferences.setDriveFolderReorgPromptHandled(true)
        }
    }

    fun confirmDriveFolderReorg() {
        _showDriveReorgPrompt.value = false
        viewModelScope.launch {
            repository.preferences.setDriveFolderReorgPromptHandled(true)
        }
        syncAllDriveTagFolders()
    }

    fun notifyAuthSuccess() {
        _showSignInPrompt.value = false
        val user = Firebase.auth.currentUser
        _currentUserEmail.value = user?.email ?: user?.displayName
        viewModelScope.launch {
            user?.email?.let { repository.preferences.setConnectedGoogleEmail(it) }
            when (val status = repository.cloudRepo.authorizeDrive()) {
                is DriveAuthStatus.Ready -> {
                    _driveConnected.value = true
                    emitToast("Google Drive connected!")
                    val pending = pendingAfterDriveConsent
                    pendingAfterDriveConsent = null
                    pending?.invoke()
                }
                is DriveAuthStatus.NeedsConsent -> {
                    _events.emit(ColorNestEvent.LaunchDriveConsent(status.pendingIntent))
                }
                is DriveAuthStatus.Error -> {
                    _driveConnected.value = false
                    emitToast("Signed in, but Drive permission failed: ${status.message}")
                }
            }
        }
    }

    fun requestDriveAuthorization(onReady: (() -> Unit)? = null) {
        if (!repository.cloudRepo.isSignedIn()) {
            pendingAfterDriveConsent = onReady
            _showSignInPrompt.value = true
            return
        }
        viewModelScope.launch {
            when (val status = repository.cloudRepo.authorizeDrive()) {
                is DriveAuthStatus.Ready -> {
                    _driveConnected.value = true
                    onReady?.invoke()
                }
                is DriveAuthStatus.NeedsConsent -> {
                    pendingAfterDriveConsent = onReady
                    _events.emit(ColorNestEvent.LaunchDriveConsent(status.pendingIntent))
                }
                is DriveAuthStatus.Error -> {
                    _driveConnected.value = false
                    emitToast(status.message)
                }
            }
        }
    }

    fun onDriveConsentGranted(accessToken: String?) {
        repository.cloudRepo.setAccessTokenFromConsent(accessToken)
        if (!accessToken.isNullOrBlank()) {
            _driveConnected.value = true
            emitToast("Google Drive access enabled.")
            val pending = pendingAfterDriveConsent
            pendingAfterDriveConsent = null
            pending?.invoke()
        } else {
            _driveConnected.value = false
            pendingAfterDriveConsent = null
            emitToast("Google Drive did not return an access token.")
        }
    }

    fun onDriveConsentCancelledOrFailed(message: String? = null) {
        pendingAfterDriveConsent = null
        emitToast(message ?: "Google Drive access was cancelled.")
    }

    fun onSignedOut() {
        repository.cloudRepo.clearCachedTokenAsync()
        _driveConnected.value = false
        _currentUserEmail.value = null
        pendingAfterDriveConsent = null
        viewModelScope.launch {
            repository.preferences.setConnectedGoogleEmail("")
            repository.preferences.setDriveFolderId("")
        }
        emitToast("Disconnected from Google Drive.")
    }

    fun toggleSelectionMode(enabled: Boolean? = null) {
        val next = enabled ?: !_selectionMode.value
        _selectionMode.value = next
        if (!next) _selectedIds.value = emptySet()
    }

    fun toggleItemSelected(id: Long) {
        val current = _selectedIds.value.toMutableSet()
        if (!current.add(id)) current.remove(id)
        _selectedIds.value = current
        if (!_selectionMode.value && current.isNotEmpty()) {
            _selectionMode.value = true
        }
    }

    fun selectAllVisible() {
        _selectionMode.value = true
        _selectedIds.value = filteredPages.value.map { it.id }.toSet()
    }

    // --- Imports, Preferences & Cloud Storage ---

    fun importSharedDocuments(uris: List<Uri>) {
        importDocuments(uris = uris, openInNotStarted = true)
    }

    fun importDocuments(
        uris: List<Uri>,
        openInNotStarted: Boolean = false,
        initialTags: BookTagDefaults? = null
    ) {
        if (uris.isNotEmpty()) {
            importQueue.trySend(ImportRequest(uris.toList(), openInNotStarted, initialTags))
        }
    }

    fun applyTagsToImportedSession(tags: BookTagDefaults) {
        val ids = _importedSessionIds.value
        if (ids.isEmpty()) return
        if (!tags.hasAnyValue) {
            emitToast("Enter at least one tag or choose a difficulty to apply.")
            return
        }
        viewModelScope.launch {
            val count = repository.applyBookTagsToIds(ids, tags)
            emitToast(
                "Applied tags to $count imported ${if (count == 1) "page" else "pages"}."
            )
            if (count > 0 && repository.cloudRepo.isSignedIn() && _driveConnected.value) {
                val updatedDrivePages = ids.mapNotNull { repository.getPageById(it) }
                    .filter { it.cloudPageId.isNotBlank() }
                if (updatedDrivePages.isNotEmpty()) {
                    runCatching { repository.syncAllDriveTagShortcuts(updatedDrivePages) }
                        .onFailure { Log.w(TAG, "Background Drive tag sync failed", it) }
                }
            }
        }
    }

    private fun startImportQueue() {
        viewModelScope.launch {
            for (request in importQueue) {
                importDocumentsSerially(request.uris, request.openInNotStarted, request.initialTags)
            }
        }
    }

    private suspend fun importDocumentsSerially(
        uris: List<Uri>,
        openInNotStarted: Boolean,
        initialTags: BookTagDefaults?
    ) {
        run {
            _busyState.value = BusyState(true, "Preparing import…")
            try {
                val prefs = repository.preferences.getSnapshot()
                val shouldOffload = prefs.storePreviewsOnlyLocally && repository.cloudRepo.isSignedIn()
                if (prefs.storePreviewsOnlyLocally && !repository.cloudRepo.isSignedIn()) {
                    emitToast("Connect Google Drive in Settings to store imported originals in Drive.")
                }
                val importedIds = repository.importUris(
                    uris = uris,
                    stripWhiteBackground = prefs.autoStripWhiteBackground,
                    offloadToCloud = shouldOffload,
                    defaultStatus = PageStatus.NOT_STARTED,
                    initialTags = initialTags,
                    mimeResolver = { uri -> getApplication<Application>().contentResolver.getType(uri) },
                    onProgress = { msg -> _busyState.value = BusyState(true, msg) }
                )
                val added = importedIds.size
                if (added > 0) {
                    if (openInNotStarted) {
                        _selectedFilter.value = LibraryFilter.NOT_STARTED
                        _selectedCategory.value = null
                        _selectedSubcategory.value = null
                        _searchQuery.value = ""
                        _showSettings.value = false
                        _selectionMode.value = false
                        _selectedIds.value = emptySet()
                    }
                    _importedSessionIds.value = importedIds
                    _pageBackStack.value = emptyList()
                                            _activePageId.value = importedIds.first()
                    val baseMessage = if (shouldOffload) {
                        "Imported $added page(s). Drive uploads are attempted when authorized; any remaining originals stay on this device."
                    } else {
                        "Imported $added coloring ${if (added == 1) "page" else "pages"}."
                    }
                    emitToast(
                        if (openInNotStarted) "$baseMessage Added to Not Started."
                        else baseMessage
                    )
                } else {
                    emitToast("No importable pages found in the selected files.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleCloudError("Import failed", e)
            } finally {
                _busyState.value = BusyState(false)
                refreshStorageSummary()
            }
        }
    }

    fun setAutoStripWhiteBackground(enabled: Boolean) {
        viewModelScope.launch {
            repository.preferences.setAutoStripWhiteBackground(enabled)
        }
    }

    fun setStorePreviewsOnlyLocally(enabled: Boolean) {
        if (enabled && (!repository.cloudRepo.isSignedIn() || !_driveConnected.value)) {
            requestDriveAuthorization {
                viewModelScope.launch {
                    repository.preferences.setStorePreviewsOnlyLocally(true)
                    emitToast("New imports will store only previews on your phone and originals in Google Drive.")
                }
            }
            return
        }
        viewModelScope.launch {
            repository.preferences.setStorePreviewsOnlyLocally(enabled)
            if (enabled) {
                emitToast("New imports will store only white-background previews on your phone.")
            } else {
                emitToast("New imports will keep full originals on your phone.")
            }
        }
    }

    fun setDarkModeEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.preferences.setDarkModeEnabled(enabled)
        }
    }

    fun offloadPageToCloud(page: ColoringPage) {
        if (!repository.cloudRepo.isSignedIn()) {
            pendingAfterDriveConsent = { offloadPageToCloud(page) }
            _showSignInPrompt.value = true
            return
        }
        viewModelScope.launch {
            _busyState.value = BusyState(true, "Moving \"${page.title}\" to Google Drive…")
            try {
                val result = repository.offloadPageToCloud(page) { msg ->
                    _busyState.value = BusyState(true, msg)
                }
                result.onSuccess {
                    _driveConnected.value = true
                    emitToast("Moved full original to Google Drive; white preview kept on phone.")
                }.onFailure { err ->
                    handleCloudError("Move to Drive failed", err) { offloadPageToCloud(page) }
                }
            } finally {
                _busyState.value = BusyState(false)
                refreshStorageSummary()
            }
        }
    }

    fun offloadAllLocalOriginalsToCloud() {
        if (!repository.cloudRepo.isSignedIn()) {
            pendingAfterDriveConsent = { offloadAllLocalOriginalsToCloud() }
            _showSignInPrompt.value = true
            return
        }
        val targets = allPages.value.filter { !it.isOriginalOffloaded }
        if (targets.isEmpty()) {
            emitToast("All originals are already stored in Google Drive.")
            return
        }
        viewModelScope.launch {
            var moved = 0
            var failed = 0
            try {
                for ((index, page) in targets.withIndex()) {
                    _busyState.value = BusyState(true, "Moving ${index + 1}/${targets.size}: ${page.title}")
                    val result = repository.offloadPageToCloud(page) { msg ->
                        _busyState.value = BusyState(true, "${index + 1}/${targets.size} • $msg")
                    }
                    if (result.isSuccess) {
                        _driveConnected.value = true
                        moved++
                    } else {
                        val err = result.exceptionOrNull()
                        if (err is DriveConsentRequiredException) {
                            pendingAfterDriveConsent = { offloadAllLocalOriginalsToCloud() }
                            _events.emit(ColorNestEvent.LaunchDriveConsent(err.pendingIntent))
                            return@launch
                        }
                        if (err?.message == "SIGN_IN_REQUIRED") {
                            pendingAfterDriveConsent = { offloadAllLocalOriginalsToCloud() }
                            _showSignInPrompt.value = true
                            return@launch
                        }
                        failed++
                        Log.e(TAG, "Failed offloading ${page.title}", err)
                    }
                }
                emitToast(
                    "Moved $moved original(s) to Google Drive" +
                        if (failed > 0) " ($failed failed)." else "; previews kept locally."
                )
            } finally {
                _busyState.value = BusyState(false)
                refreshStorageSummary()
            }
        }
    }

    fun syncAllDriveTagFolders() {
        viewModelScope.launch {
            repository.preferences.setDriveFolderReorgPromptHandled(true)
        }
        _showDriveReorgPrompt.value = false
        if (!repository.cloudRepo.isSignedIn()) {
            pendingAfterDriveConsent = { syncAllDriveTagFolders() }
            _showSignInPrompt.value = true
            return
        }
        val drivePages = allPages.value.filter { it.cloudPageId.isNotBlank() }
        if (drivePages.isEmpty()) {
            emitToast("No pages are stored in Google Drive yet.")
            return
        }
        viewModelScope.launch {
            _busyState.value = BusyState(true, "Syncing Drive tag folders…")
            try {
                val result = repository.syncAllDriveTagShortcuts(drivePages) { msg ->
                    _busyState.value = BusyState(true, msg)
                }
                result.onSuccess { shortcutCount ->
                    _driveConnected.value = true
                    emitToast(
                        "Synced tag folders for ${drivePages.size} Drive ${if (drivePages.size == 1) "page" else "pages"} ($shortcutCount ${if (shortcutCount == 1) "shortcut" else "shortcuts"})."
                    )
                }.onFailure { err ->
                    handleCloudError("Drive folder sync failed", err) { syncAllDriveTagFolders() }
                }
            } finally {
                _busyState.value = BusyState(false)
            }
        }
    }

    fun downloadOriginalToDevice(page: ColoringPage) {
        if (!repository.cloudRepo.isSignedIn()) {
            pendingAfterDriveConsent = { downloadOriginalToDevice(page) }
            _showSignInPrompt.value = true
            return
        }
        viewModelScope.launch {
            _busyState.value = BusyState(true, "Downloading original from Google Drive…")
            try {
                val result = repository.downloadPageBackToDevice(page) { msg ->
                    _busyState.value = BusyState(true, msg)
                }
                result.onSuccess {
                    _driveConnected.value = true
                    emitToast("Full-resolution original saved back to your phone.")
                }.onFailure { err ->
                    handleCloudError("Download failed", err) { downloadOriginalToDevice(page) }
                }
            } finally {
                _busyState.value = BusyState(false)
                refreshStorageSummary()
            }
        }
    }

    fun toggleFavorite(page: ColoringPage) {
        viewModelScope.launch {
            repository.setFavorite(page, !page.isFavorite)
        }
    }

    fun toggleCompleted(page: ColoringPage) {
        viewModelScope.launch {
            val next = if (page.effectiveStatus == PageStatus.COMPLETED) PageStatus.NOT_STARTED else PageStatus.COMPLETED
            repository.setStatus(page.id, next)
        }
    }

    fun setPageStatus(page: ColoringPage, status: PageStatus) {
        viewModelScope.launch {
            repository.setStatus(page.id, status)
        }
    }

    fun savePageMetadata(
        original: ColoringPage,
        title: String,
        category: String,
        subcategory: String,
        topic: String,
        difficulty: String,
        theme: String,
        notes: String
    ) {
        viewModelScope.launch {
            val cleanTitle = title.trim().ifBlank { original.title }
            val cleanCategory = category.trim().ifBlank { "Uncategorized" }
            val cleanSub = subcategory.trim()
            val cleanTopic = topic.trim()
            val cleanTheme = theme.trim()
            val updated = original.copy(
                title = cleanTitle,
                category = cleanCategory,
                subcategory = cleanSub,
                topic = cleanTopic,
                difficulty = difficulty,
                theme = cleanTheme,
                notes = notes.trim()
            )
            repository.updatePage(updated)
            emitToast("Saved page details.")
            if (updated.cloudPageId.isNotBlank() && repository.cloudRepo.isSignedIn() && _driveConnected.value) {
                runCatching { repository.syncPageDriveShortcuts(updated) }
                    .onFailure { Log.w(TAG, "Background Drive shortcut sync failed for ${updated.id}", it) }
            }
        }
    }

    fun createUserGalleryCopy(original: ColoringPage) {
        viewModelScope.launch {
            _busyState.value = BusyState(true, "Creating User Gallery copy…")
            try {
                val copy = repository.createUserGalleryCopy(original)
                openChildCopy(copy.id)
                emitToast("Created copy in User Gallery.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleCloudError("Could not create copy", e)
            } finally {
                _busyState.value = BusyState(false)
                refreshStorageSummary()
            }
        }
    }

    fun addColoredArtCopy(original: ColoringPage, uri: Uri) {
        viewModelScope.launch {
            _busyState.value = BusyState(true, "Adding colored artwork…")
            try {
                val copy = repository.addColoredCopyFromUri(original, uri)
                if (copy != null) {
                    emitToast("Added colored art to this page and User Gallery.")
                } else {
                    emitToast("Could not decode the selected image.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Add colored copy failed", e)
                emitToast("Failed to add colored art: ${e.localizedMessage}")
            } finally {
                _busyState.value = BusyState(false)
                refreshStorageSummary()
            }
        }
    }

    fun replaceCopyImage(copy: ColoringPage, uri: Uri) {
        viewModelScope.launch {
            _busyState.value = BusyState(true, "Replacing copy artwork…")
            try {
                val updated = repository.replaceCopyImage(copy, uri, stripWhiteBackground = false)
                if (updated != null) {
                    emitToast("Updated User Gallery copy image.")
                } else {
                    emitToast("Could not decode the selected image.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Replace copy image failed", e)
                emitToast("Failed to replace artwork: ${e.localizedMessage}")
            } finally {
                _busyState.value = BusyState(false)
                refreshStorageSummary()
            }
        }
    }

    fun convertSingleToTransparent(page: ColoringPage) {
        viewModelScope.launch {
            _busyState.value = BusyState(true, "Stripping white background…")
            try {
                val count = repository.convertToTransparent(listOf(page))
                if (count > 0) {
                    emitToast("Converted original to transparent PNG (preview stays white).")
                } else {
                    emitToast("Could not convert page. Check cloud sign-in if offloaded.")
                }
            } catch (e: Exception) {
                handleCloudError("Conversion failed", e)
            } finally {
                _busyState.value = BusyState(false)
                refreshStorageSummary()
            }
        }
    }

    fun deleteSinglePage(page: ColoringPage) {
        viewModelScope.launch {
            repository.deletePages(listOf(page))
            _pageBackStack.value = _pageBackStack.value.filterNot { it == page.id }
            val updatedSession = _importedSessionIds.value.filterNot { it == page.id }
            _importedSessionIds.value = updatedSession
            if (_activePageId.value == page.id) {
                if (updatedSession.isNotEmpty()) {
                    _activePageId.value = updatedSession.first()
                                        } else {
                    closePage()
                }
            }
            emitToast("Deleted \"${page.title}\".")
            refreshStorageSummary()
        }
    }

    fun deleteAllImagesExcludingPdfs() {
        val snapshot = allPages.value
        val targets = snapshot.filter { !it.isFromPdf }
        val keptPdfCount = snapshot.count { it.isFromPdf }
        if (targets.isEmpty()) {
            emitToast("No image pages to delete.")
            return
        }
        viewModelScope.launch {
            _busyState.value = BusyState(true, "Deleting ${targets.size} image page(s)…")
            try {
                val targetIds = targets.map { it.id }.toSet()
                repository.deletePages(targets)
                _selectedIds.value = _selectedIds.value - targetIds
                _pageBackStack.value = _pageBackStack.value.filterNot { it in targetIds }
                val updatedSession = _importedSessionIds.value.filterNot { it in targetIds }
                _importedSessionIds.value = updatedSession
                if (_activePageId.value in targetIds) {
                    if (updatedSession.isNotEmpty()) {
                        _activePageId.value = updatedSession.first()
                                                    } else {
                        closePage()
                    }
                }
                _duplicateClusters.value = _duplicateClusters.value.mapNotNull { cluster ->
                    val remaining = cluster.pages.filterNot { it.id in targetIds }
                    if (remaining.size > 1) cluster.copy(pages = remaining) else null
                }
                val deletedLabel = "${targets.size} image ${if (targets.size == 1) "page" else "pages"}"
                val message = if (keptPdfCount > 0) {
                    "Deleted $deletedLabel. Kept $keptPdfCount PDF ${if (keptPdfCount == 1) "page" else "pages"}."
                } else {
                    "Deleted $deletedLabel."
                }
                emitToast(message)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleCloudError("Delete failed", e)
            } finally {
                _busyState.value = BusyState(false)
                refreshStorageSummary()
            }
        }
    }

    // --- Bulk Actions ---

    fun bulkFavorite(favorite: Boolean) {
        val ids = _selectedIds.value
        if (ids.isEmpty()) return
        viewModelScope.launch {
            repository.setFavoriteBulk(ids, favorite)
            emitToast(
                if (favorite) "Favorited ${ids.size} pages."
                else "Removed ${ids.size} from favorites."
            )
            toggleSelectionMode(false)
        }
    }

    fun bulkConvertTransparent() {
        val ids = _selectedIds.value
        val targets = allPages.value.filter { it.id in ids }
        if (targets.isEmpty()) return
        viewModelScope.launch {
            _busyState.value = BusyState(true, "Converting ${targets.size} pages to transparent PNG…")
            try {
                val count = repository.convertToTransparent(targets)
                emitToast("Converted $count ${if (count == 1) "page" else "pages"} to transparent PNG.")
                toggleSelectionMode(false)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Bulk transparent conversion failed", e)
                emitToast("Batch conversion failed: ${e.localizedMessage}")
            } finally {
                _busyState.value = BusyState(false)
                refreshStorageSummary()
            }
        }
    }

    fun bulkDelete() {
        val ids = _selectedIds.value
        val targets = allPages.value.filter { it.id in ids }
        if (targets.isEmpty()) return
        viewModelScope.launch {
            repository.deletePages(targets)
            _pageBackStack.value = _pageBackStack.value.filterNot { it in ids }
            _importedSessionIds.value = _importedSessionIds.value.filterNot { it in ids }
            if (_activePageId.value in ids) closePage()
            emitToast("Deleted ${targets.size} ${if (targets.size == 1) "page" else "pages"}.")
            toggleSelectionMode(false)
            refreshStorageSummary()
        }
    }

    // --- Export, Share & Save (downloads full-resolution original from cloud on demand) ---

    fun sharePng(page: ColoringPage) {
        viewModelScope.launch {
            _busyState.value = BusyState(true, if (page.isOriginalOffloaded) "Downloading original from cloud…" else "Preparing PNG…")
            try {
                val resolved = repository.resolveOriginalForUse(page) { msg ->
                    _busyState.value = BusyState(true, msg)
                }.getOrThrow()
                try {
                    _busyState.value = BusyState(true, "Preparing PNG…")
                    val intent = exportManager.preparePngShareIntent(page, resolved.file)
                    if (intent != null) {
                        repository.recordShare(page.id)
                        _events.emit(ColorNestEvent.LaunchIntent(intent))
                    } else {
                        emitToast("Could not prepare PNG for sharing.")
                    }
                } finally {
                    if (resolved.isTempCloudDownload) repository.pageStorage.deleteTempCloudFile(resolved.file)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleCloudError("Share PNG failed", e)
            } finally {
                _busyState.value = BusyState(false)
            }
        }
    }

    fun sharePsd(page: ColoringPage) {
        viewModelScope.launch {
            _busyState.value = BusyState(true, if (page.isOriginalOffloaded) "Downloading original from cloud…" else "Building layered PSD…")
            try {
                val resolved = repository.resolveOriginalForUse(page) { msg ->
                    _busyState.value = BusyState(true, msg)
                }.getOrThrow()
                try {
                    _busyState.value = BusyState(true, "Building layered PSD…")
                    val intent = exportManager.preparePsdShareIntent(page, resolved.file)
                    if (intent != null) {
                        repository.recordShare(page.id)
                        _events.emit(ColorNestEvent.LaunchIntent(intent))
                    } else {
                        emitToast("Could not build PSD file.")
                    }
                } finally {
                    if (resolved.isTempCloudDownload) repository.pageStorage.deleteTempCloudFile(resolved.file)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleCloudError("Share PSD failed", e)
            } finally {
                _busyState.value = BusyState(false)
            }
        }
    }

    fun openPsd(page: ColoringPage) {
        viewModelScope.launch {
            _busyState.value = BusyState(true, if (page.isOriginalOffloaded) "Downloading original from cloud…" else "Preparing PSD for Clip Studio Paint…")
            try {
                val resolved = repository.resolveOriginalForUse(page) { msg ->
                    _busyState.value = BusyState(true, msg)
                }.getOrThrow()
                try {
                    _busyState.value = BusyState(true, "Preparing PSD for Clip Studio Paint…")
                    val intent = exportManager.preparePsdOpenIntent(page, resolved.file)
                    if (intent != null) {
                        repository.recordShare(page.id)
                        _events.emit(ColorNestEvent.LaunchIntent(intent))
                    } else {
                        emitToast("Could not build PSD file.")
                    }
                } finally {
                    if (resolved.isTempCloudDownload) repository.pageStorage.deleteTempCloudFile(resolved.file)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleCloudError("Open PSD failed", e)
            } finally {
                _busyState.value = BusyState(false)
            }
        }
    }

    fun savePng(page: ColoringPage) {
        viewModelScope.launch {
            _busyState.value = BusyState(true, if (page.isOriginalOffloaded) "Downloading original from cloud…" else "Saving PNG to Downloads/ColorNest…")
            try {
                val resolved = repository.resolveOriginalForUse(page) { msg ->
                    _busyState.value = BusyState(true, msg)
                }.getOrThrow()
                try {
                    _busyState.value = BusyState(true, "Saving PNG to Downloads/ColorNest…")
                    handleSaveResult(exportManager.savePngToDownloads(page, resolved.file))
                } finally {
                    if (resolved.isTempCloudDownload) repository.pageStorage.deleteTempCloudFile(resolved.file)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleCloudError("Save PNG failed", e)
            } finally {
                _busyState.value = BusyState(false)
            }
        }
    }

    fun savePsd(page: ColoringPage) {
        viewModelScope.launch {
            _busyState.value = BusyState(true, if (page.isOriginalOffloaded) "Downloading original from cloud…" else "Saving layered PSD to Downloads/ColorNest…")
            try {
                val resolved = repository.resolveOriginalForUse(page) { msg ->
                    _busyState.value = BusyState(true, msg)
                }.getOrThrow()
                try {
                    _busyState.value = BusyState(true, "Saving layered PSD to Downloads/ColorNest…")
                    handleSaveResult(exportManager.savePsdToDownloads(page, resolved.file))
                } finally {
                    if (resolved.isTempCloudDownload) repository.pageStorage.deleteTempCloudFile(resolved.file)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleCloudError("Save PSD failed", e)
            } finally {
                _busyState.value = BusyState(false)
            }
        }
    }

    fun exportBackupJson(shareInstead: Boolean) {
        viewModelScope.launch {
            _busyState.value = BusyState(true, "Exporting full library backup…")
            try {
                val jsonBytes = repository.backupManager.exportFullLibraryJson()
                if (shareInstead) {
                    val intent = exportManager.prepareBackupShareIntent(jsonBytes)
                    _events.emit(ColorNestEvent.LaunchIntent(intent))
                } else {
                    pendingBackupBytes = jsonBytes
                    handleSaveResult(exportManager.saveBackupToDownloads(jsonBytes))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleCloudError("Backup export failed", e)
            } finally {
                _busyState.value = BusyState(false)
            }
        }
    }

    fun completeSafSave(uri: Uri, kind: SafExportKind, pageId: Long?) {
        viewModelScope.launch {
            _busyState.value = BusyState(true, "Saving file…")
            try {
                val ok = when (kind) {
                    SafExportKind.PNG -> {
                        val page = pageId?.let { repository.getPageById(it) } ?: return@launch
                        val resolved = repository.resolveOriginalForUse(page).getOrThrow()
                        try {
                            exportManager.writePngToUri(resolved.file, uri)
                        } finally {
                            if (resolved.isTempCloudDownload) repository.pageStorage.deleteTempCloudFile(resolved.file)
                        }
                    }
                    SafExportKind.PSD -> {
                        val page = pageId?.let { repository.getPageById(it) } ?: return@launch
                        val resolved = repository.resolveOriginalForUse(page).getOrThrow()
                        try {
                            exportManager.writePsdToUri(page, resolved.file, uri)
                        } finally {
                            if (resolved.isTempCloudDownload) repository.pageStorage.deleteTempCloudFile(resolved.file)
                        }
                    }
                    SafExportKind.BACKUP_JSON -> {
                        val bytes = pendingBackupBytes ?: repository.backupManager.exportFullLibraryJson()
                        exportManager.writeBytesToUri(bytes, uri).also { pendingBackupBytes = null }
                    }
                }
                emitToast(if (ok) "File saved successfully." else "Failed to write file.")
            } catch (e: Exception) {
                handleCloudError("Save failed", e)
            } finally {
                _busyState.value = BusyState(false)
            }
        }
    }

    fun restoreBackup(uri: Uri) {
        viewModelScope.launch {
            _busyState.value = BusyState(true, "Restoring backup library…")
            try {
                val summary = repository.backupManager.restoreFromUri(uri)
                emitToast(
                    "Restored ${summary.restoredCount} pages" +
                        if (summary.skippedCount > 0) " (${summary.skippedCount} skipped)." else "."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Backup restore failed", e)
                emitToast("Restore failed: ${e.localizedMessage ?: "Invalid backup file"}")
            } finally {
                _busyState.value = BusyState(false)
                refreshStorageSummary()
            }
        }
    }

    // --- Visual Duplicate Detection ---

    fun scanDuplicates() {
        viewModelScope.launch {
            _busyState.value = BusyState(true, "Scanning visual hashes for duplicates…")
            try {
                val clusters = repository.findVisualDuplicates()
                _duplicateClusters.value = clusters
                _hasScannedDuplicates.value = true
                emitToast(
                    if (clusters.isEmpty()) "No duplicate pages found."
                    else "Found ${clusters.size} duplicate ${if (clusters.size == 1) "group" else "groups"}."
                )
            } finally {
                _busyState.value = BusyState(false)
            }
        }
    }

    fun deleteDuplicatePage(clusterId: String, page: ColoringPage) {
        viewModelScope.launch {
            repository.deletePages(listOf(page))
            _duplicateClusters.value = _duplicateClusters.value.mapNotNull { cluster ->
                if (cluster.id != clusterId) cluster
                else {
                    val remaining = cluster.pages.filterNot { it.id == page.id }
                    if (remaining.size > 1) cluster.copy(pages = remaining) else null
                }
            }
            emitToast("Removed duplicate \"${page.title}\".")
            refreshStorageSummary()
        }
    }

    fun autoKeepNewestInCluster(cluster: DuplicateCluster) {
        if (cluster.pages.size < 2) return
        val toKeep = cluster.pages.maxByOrNull { it.updatedAt } ?: return
        val toDelete = cluster.pages.filterNot { it.id == toKeep.id }
        viewModelScope.launch {
            repository.deletePages(toDelete)
            _duplicateClusters.value = _duplicateClusters.value.filterNot { it.id == cluster.id }
            emitToast("Kept \"${toKeep.title}\" and removed ${toDelete.size} duplicate(s).")
            refreshStorageSummary()
        }
    }

    private fun handleCloudError(
        prefix: String,
        error: Throwable,
        retryAction: (() -> Unit)? = null
    ) {
        when {
            error is DriveConsentRequiredException -> {
                pendingAfterDriveConsent = retryAction
                _events.tryEmit(ColorNestEvent.LaunchDriveConsent(error.pendingIntent))
            }
            error.message == "SIGN_IN_REQUIRED" -> {
                pendingAfterDriveConsent = retryAction
                _showSignInPrompt.value = true
                emitToast("Please connect Google Drive to access your full-resolution originals.")
            }
            else -> {
                Log.e(TAG, prefix, error)
                emitToast("$prefix: ${error.localizedMessage ?: "Unknown error"}")
            }
        }
    }

    private suspend fun handleSaveResult(result: SaveExportResult) {
        when (result) {
            is SaveExportResult.SavedToDownloads -> emitToast("Saved to ${result.displayPath}")
            is SaveExportResult.NeedsSafCreateDocument -> _events.emit(
                ColorNestEvent.LaunchSafSave(
                    suggestedName = result.suggestedFileName,
                    mimeType = result.mimeType,
                    kind = result.exportKind,
                    pageId = result.pageId
                )
            )
            is SaveExportResult.Failed -> emitToast("Save failed: ${result.message}")
        }
    }

    private fun emitToast(message: String) {
        _events.tryEmit(ColorNestEvent.Toast(message))
    }
}
