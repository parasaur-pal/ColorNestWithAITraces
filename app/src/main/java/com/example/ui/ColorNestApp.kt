package com.example.ui

import android.app.Activity
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.PermanentDrawerSheet
import androidx.compose.material3.PermanentNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.cloud.GoogleSignInButton
import com.example.cloud.findActivity
import com.example.export.SafExportKind
import com.example.ui.components.BotanicalBanner
import com.example.ui.components.LibrarySidebar
import com.example.ui.components.PageCard
import com.example.ui.components.PageDetailScreen
import com.example.ui.components.SettingsScreen
import com.example.ui.model.LibraryFilter
import com.example.ui.model.SortOrder
import com.example.ui.theme.ColorNestTheme
import com.google.android.gms.auth.api.identity.Identity
import kotlinx.coroutines.launch

@Composable
fun ColorNestApp(
    viewModel: ColorNestViewModel = viewModel(),
    incomingSharedUris: List<Uri> = emptyList(),
    incomingSharedBatchId: Long? = null,
    onSharedUrisConsumed: () -> Unit = {}
) {
    val preferences by viewModel.appPreferences.collectAsStateWithLifecycle()
    val darkMode = preferences.darkModeEnabled
    val view = LocalView.current
    val context = LocalContext.current

    LaunchedEffect(incomingSharedBatchId) {
        if (incomingSharedUris.isNotEmpty()) {
            val uris = incomingSharedUris
            onSharedUrisConsumed()
            viewModel.importSharedDocuments(uris)
        }
    }

    SideEffect {
        val window = context.findActivity()?.window ?: return@SideEffect
        val controller = WindowCompat.getInsetsController(window, view)
        controller.isAppearanceLightStatusBars = !darkMode
        controller.isAppearanceLightNavigationBars = !darkMode
    }

    ColorNestTheme(darkTheme = darkMode) {
        ColorNestAppContent(viewModel = viewModel)
    }
}

@Composable
private fun ColorNestAppContent(
    viewModel: ColorNestViewModel
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme

    val allPages by viewModel.allPages.collectAsStateWithLifecycle()
    val filteredPages by viewModel.filteredPages.collectAsStateWithLifecycle()
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val categoryTree by viewModel.categoryTree.collectAsStateWithLifecycle()
    val preferences by viewModel.appPreferences.collectAsStateWithLifecycle()
    val currentUserEmail by viewModel.currentUserEmail.collectAsStateWithLifecycle()
    val driveConnected by viewModel.driveConnected.collectAsStateWithLifecycle()
    val storageSummary by viewModel.storageSummary.collectAsStateWithLifecycle()
    val showSignInPrompt by viewModel.showSignInPrompt.collectAsStateWithLifecycle()
    val showDriveReorgPrompt by viewModel.showDriveReorgPrompt.collectAsStateWithLifecycle()

    val selectedFilter by viewModel.selectedFilter.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val selectedSubcategory by viewModel.selectedSubcategory.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val sortOrder by viewModel.sortOrder.collectAsStateWithLifecycle()
    val showInProgressInAll by viewModel.showInProgressInAll.collectAsStateWithLifecycle()
    val showCompletedInAll by viewModel.showCompletedInAll.collectAsStateWithLifecycle()

    val selectionMode by viewModel.selectionMode.collectAsStateWithLifecycle()
    val selectedIds by viewModel.selectedIds.collectAsStateWithLifecycle()
    val activePage by viewModel.activePage.collectAsStateWithLifecycle()
    val activePageColoredCopies by viewModel.activePageColoredCopies.collectAsStateWithLifecycle()
    val activePageParentOriginal by viewModel.activePageParentOriginal.collectAsStateWithLifecycle()
    val importedSessionIds by viewModel.importedSessionIds.collectAsStateWithLifecycle()
    val importedSessionPages = remember(allPages, importedSessionIds) {
        if (importedSessionIds.isEmpty()) emptyList()
        else {
            val byId = allPages.associateBy { it.id }
            importedSessionIds.mapNotNull { byId[it] }
        }
    }
    val showSettings by viewModel.showSettings.collectAsStateWithLifecycle()
    val busyState by viewModel.busyState.collectAsStateWithLifecycle()
    val duplicateClusters by viewModel.duplicateClusters.collectAsStateWithLifecycle()
    val hasScannedDuplicates by viewModel.hasScannedDuplicates.collectAsStateWithLifecycle()

    var showBulkDeleteConfirm by remember { mutableStateOf(false) }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var pendingSafSave by remember { mutableStateOf<Triple<SafExportKind, Long?, String>?>(null) }

    // Zero-permission SAF launchers
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.importDocuments(uris)
    }

    val replaceCopyLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val page = activePage
        if (uri != null && page != null) {
            viewModel.replaceCopyImage(page, uri)
        }
    }

    val addColoredCopyLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val page = activePage
        if (uri != null && page != null) {
            viewModel.addColoredArtCopy(page, uri)
        }
    }

    val restoreBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.restoreBackup(uri)
    }

    val safSaveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val pending = pendingSafSave
        pendingSafSave = null
        if (uri != null && pending != null) {
            viewModel.completeSafSave(uri, pending.first, pending.second)
        }
    }

    val driveConsentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { activityResult ->
        if (activityResult.resultCode == Activity.RESULT_OK) {
            runCatching {
                val result = Identity.getAuthorizationClient(context)
                    .getAuthorizationResultFromIntent(activityResult.data)
                viewModel.onDriveConsentGranted(result.accessToken)
            }.onFailure { err ->
                viewModel.onDriveConsentCancelledOrFailed(err.localizedMessage)
            }
        } else {
            viewModel.onDriveConsentCancelledOrFailed()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is ColorNestEvent.Toast -> Toast.makeText(context, event.message, Toast.LENGTH_SHORT).show()
                is ColorNestEvent.LaunchIntent -> {
                    runCatching { context.startActivity(event.intent) }
                        .onFailure {
                            Toast.makeText(context, "No compatible app found to handle this file.", Toast.LENGTH_SHORT).show()
                        }
                }
                is ColorNestEvent.LaunchSafSave -> {
                    pendingSafSave = Triple(event.kind, event.pageId, event.mimeType)
                    safSaveLauncher.launch(event.suggestedName)
                }
                is ColorNestEvent.LaunchDriveConsent -> {
                    runCatching {
                        driveConsentLauncher.launch(
                            IntentSenderRequest.Builder(event.pendingIntent.intentSender).build()
                        )
                    }.onFailure { err ->
                        viewModel.onDriveConsentCancelledOrFailed(err.localizedMessage)
                    }
                }
            }
        }
    }

    val openImportPicker = {
        importLauncher.launch(arrayOf("application/pdf", "image/*"))
    }

    if (selectionMode && activePage == null && !showSettings) {
        BackHandler { viewModel.toggleSelectionMode(false) }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isWideScreen = maxWidth >= 840.dp
            val drawerState = rememberDrawerState(DrawerValue.Closed)

            val sidebarContent: @Composable () -> Unit = {
                LibrarySidebar(
                    stats = stats,
                    selectedFilter = selectedFilter,
                    selectedCategory = selectedCategory,
                    selectedSubcategory = selectedSubcategory,
                    categoryTree = categoryTree,
                    onSelectFilter = { filter ->
                        viewModel.setFilter(filter)
                        if (!isWideScreen) scope.launch { drawerState.close() }
                    },
                    onSelectCategory = { cat, sub ->
                        viewModel.selectCategory(cat, sub)
                        if (!isWideScreen) scope.launch { drawerState.close() }
                    },
                    onImportClick = {
                        if (!isWideScreen) scope.launch { drawerState.close() }
                        openImportPicker()
                    },
                    onSettingsClick = {
                        if (!isWideScreen) scope.launch { drawerState.close() }
                        viewModel.setShowSettings(true)
                    }
                )
            }

            val mainContent: @Composable () -> Unit = {
                Scaffold(
                    containerColor = colors.background,
                    contentWindowInsets = WindowInsets.statusBars,
                    floatingActionButton = {
                        if (!selectionMode) {
                            FloatingActionButton(
                                onClick = openImportPicker,
                                containerColor = colors.primary,
                                contentColor = colors.onPrimary,
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier
                                    .windowInsetsPadding(WindowInsets.navigationBars)
                                    .testTag("fab_import_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.FileUpload,
                                    contentDescription = stringResource(R.string.action_import_pdf_images)
                                )
                            }
                        }
                    },
                    bottomBar = {
                        AnimatedVisibility(visible = selectionMode) {
                            BulkActionBar(
                                selectedCount = selectedIds.size,
                                onSelectAll = { viewModel.selectAllVisible() },
                                onFavorite = { viewModel.bulkFavorite(true) },
                                onConvertTransparent = { viewModel.bulkConvertTransparent() },
                                onDelete = { showBulkDeleteConfirm = true },
                                onCancel = { viewModel.toggleSelectionMode(false) }
                            )
                        }
                    }
                ) { innerPadding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        // Top App Bar
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (!isWideScreen) {
                                IconButton(
                                    onClick = { scope.launch { drawerState.open() } },
                                    modifier = Modifier.testTag("menu_drawer_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Menu,
                                        contentDescription = stringResource(R.string.action_open_drawer),
                                        tint = colors.onBackground
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f).padding(start = if (isWideScreen) 8.dp else 4.dp)) {
                                Text(
                                    text = selectedCategory?.let { cat ->
                                        if (selectedSubcategory != null) "$cat / $selectedSubcategory" else cat
                                    } ?: selectedFilter.label,
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = colors.onBackground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val scopedTotal = if (selectedFilter == LibraryFilter.USER_GALLERY) {
                                    stats.galleryCopies
                                } else {
                                    stats.originals
                                }
                                val scopedUnit = if (selectedFilter == LibraryFilter.USER_GALLERY) "colored" else "pages"
                                Text(
                                    text = "${filteredPages.size} of $scopedTotal $scopedUnit • Sorted by ${sortOrder.label}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant
                                )
                            }

                            IconButton(
                                onClick = { viewModel.setDarkModeEnabled(!preferences.darkModeEnabled) },
                                modifier = Modifier.testTag("top_dark_mode_button")
                            ) {
                                Icon(
                                    imageVector = if (preferences.darkModeEnabled) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                    contentDescription = stringResource(R.string.cd_toggle_dark_mode),
                                    tint = if (preferences.darkModeEnabled) colors.primary else colors.onBackground
                                )
                            }

                            IconButton(
                                onClick = { viewModel.toggleSelectionMode() },
                                modifier = Modifier.testTag("toggle_selection_button")
                            ) {
                                Icon(
                                    imageVector = if (selectionMode) Icons.Rounded.Close else Icons.Outlined.CheckBox,
                                    contentDescription = if (selectionMode) "Exit selection" else stringResource(R.string.action_select),
                                    tint = if (selectionMode) colors.primary else colors.onBackground
                                )
                            }

                            Box {
                                IconButton(
                                    onClick = { sortMenuExpanded = true },
                                    modifier = Modifier.testTag("sort_menu_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Sort,
                                        contentDescription = stringResource(R.string.cd_sort_menu),
                                        tint = colors.onBackground
                                    )
                                }
                                DropdownMenu(
                                    expanded = sortMenuExpanded,
                                    onDismissRequest = { sortMenuExpanded = false },
                                    containerColor = colors.surfaceContainerLowest
                                ) {
                                    SortOrder.entries.forEach { order ->
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = order.label,
                                                    color = if (sortOrder == order) colors.primary else colors.onSurface
                                                )
                                            },
                                            onClick = {
                                                viewModel.setSortOrder(order)
                                                sortMenuExpanded = false
                                            }
                                        )
                                    }
                                }
                            }

                            IconButton(
                                onClick = { viewModel.setShowSettings(true) },
                                modifier = Modifier.testTag("top_settings_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Settings,
                                    contentDescription = stringResource(R.string.action_settings),
                                    tint = colors.onBackground
                                )
                            }
                        }

                        // Search Bar
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { viewModel.setSearchQuery(it) },
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.action_search_hint),
                                    color = colors.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            leadingIcon = {
                                Icon(Icons.Rounded.Search, contentDescription = null, tint = colors.onSurfaceVariant)
                            },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { viewModel.setSearchQuery("") }) {
                                        Icon(
                                            Icons.Rounded.Close,
                                            contentDescription = stringResource(R.string.cd_clear_search),
                                            tint = colors.onSurfaceVariant
                                        )
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = colors.primary,
                                unfocusedBorderColor = colors.outlineVariant,
                                focusedContainerColor = colors.surfaceContainerLowest,
                                unfocusedContainerColor = colors.surfaceContainerLowest
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .testTag("search_input")
                        )

                        if (selectedFilter == LibraryFilter.ALL) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .clickable { viewModel.setShowInProgressInAll(!showInProgressInAll) }
                                        .padding(end = 10.dp)
                                        .testTag("checkbox_show_in_progress")
                                ) {
                                    Checkbox(
                                        checked = showInProgressInAll,
                                        onCheckedChange = { viewModel.setShowInProgressInAll(it) },
                                        colors = CheckboxDefaults.colors(
                                            checkedColor = colors.tertiary,
                                            checkmarkColor = colors.onTertiary
                                        )
                                    )
                                    Text(
                                        text = "${stringResource(R.string.filter_show_in_progress)} (${stats.inProgress})",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = colors.onSurface
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .clickable { viewModel.setShowCompletedInAll(!showCompletedInAll) }
                                        .padding(end = 10.dp)
                                        .testTag("checkbox_show_completed")
                                ) {
                                    Checkbox(
                                        checked = showCompletedInAll,
                                        onCheckedChange = { viewModel.setShowCompletedInAll(it) },
                                        colors = CheckboxDefaults.colors(
                                            checkedColor = colors.secondary,
                                            checkmarkColor = colors.onSecondary
                                        )
                                    )
                                    Text(
                                        text = "${stringResource(R.string.filter_show_completed)} (${stats.completed})",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = colors.onSurface
                                    )
                                }
                            }
                        } else {
                            Spacer(modifier = Modifier.height(10.dp))
                        }

                        // Main Scrollable Grid
                        val gridMinWidth = if (isWideScreen) 210.dp else 160.dp
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = gridMinWidth),
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 6.dp,
                                bottom = 104.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                BotanicalBanner(
                                    stats = stats,
                                    onImportClick = openImportPicker,
                                   )
                            }

                            if (selectedFilter == LibraryFilter.USER_GALLERY && stats.galleryCopies == 0) {
                                item(span = { GridItemSpan(maxLineSpan) }) {
                                    EmptyLibraryCard(
                                        title = stringResource(R.string.empty_gallery_title),
                                        body = stringResource(R.string.empty_gallery_body),
                                        buttonLabel = "Browse All Pages",
                                        onAction = { viewModel.clearAllFilters() }
                                    )
                                }
                            } else if (stats.originals == 0 && selectedFilter != LibraryFilter.USER_GALLERY) {
                                item(span = { GridItemSpan(maxLineSpan) }) {
                                    EmptyLibraryCard(
                                        title = stringResource(R.string.empty_library_title),
                                        body = stringResource(R.string.empty_library_body),
                                        buttonLabel = stringResource(R.string.action_import_pdf_images),
                                        onAction = openImportPicker
                                    )
                                }
                            } else if (filteredPages.isEmpty()) {
                                val hiddenByStatusCheckboxes = selectedFilter == LibraryFilter.ALL &&
                                    searchQuery.isBlank() &&
                                    selectedCategory == null &&
                                    stats.originals > 0 &&
                                    ((!showInProgressInAll && stats.inProgress > 0) ||
                                        (!showCompletedInAll && stats.completed > 0))
                                item(span = { GridItemSpan(maxLineSpan) }) {
                                    if (hiddenByStatusCheckboxes) {
                                        EmptyLibraryCard(
                                            title = "All shown pages are tucked away",
                                            body = "In Progress and Completed pages are hidden in All Pages until you check their boxes above.",
                                            buttonLabel = "Show In Progress & Completed",
                                            onAction = {
                                                viewModel.setShowInProgressInAll(true)
                                                viewModel.setShowCompletedInAll(true)
                                            }
                                        )
                                    } else if (selectedFilter == LibraryFilter.NOT_STARTED && searchQuery.isBlank() && selectedCategory == null) {
                                        EmptyLibraryCard(
                                            title = stringResource(R.string.empty_not_started_title),
                                            body = stringResource(R.string.empty_not_started_body),
                                            buttonLabel = stringResource(R.string.action_import_pdf_images),
                                            onAction = openImportPicker
                                        )
                                    } else {
                                        EmptyLibraryCard(
                                            title = stringResource(R.string.empty_filter_title),
                                            body = stringResource(R.string.empty_filter_body),
                                            buttonLabel = stringResource(R.string.action_clear_filters),
                                            onAction = { viewModel.clearAllFilters() }
                                        )
                                    }
                                }
                            } else {
                                items(filteredPages, key = { it.id }) { page ->
                                    PageCard(
                                        page = page,
                                        imageFile = viewModel.fileForPage(page),
                                        selectionMode = selectionMode,
                                        isSelected = page.id in selectedIds,
                                        onClick = {
                                            if (selectionMode) {
                                                viewModel.toggleItemSelected(page.id)
                                            } else {
                                                viewModel.openPage(page.id)
                                            }
                                        },
                                        onToggleFavorite = { viewModel.toggleFavorite(page) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (isWideScreen) {
                PermanentNavigationDrawer(
                    drawerContent = {
                        PermanentDrawerSheet(
                            drawerContainerColor = colors.surfaceContainer,
                            modifier = Modifier.width(300.dp)
                        ) {
                            sidebarContent()
                        }
                    },
                    content = mainContent
                )
            } else {
                ModalNavigationDrawer(
                    drawerState = drawerState,
                    drawerContent = {
                        ModalDrawerSheet(
                            drawerContainerColor = colors.surfaceContainer,
                            modifier = Modifier.width(300.dp)
                        ) {
                            sidebarContent()
                        }
                    },
                    content = mainContent
                )
            }
        }

        // Full-Screen Detail Editor Overlay
        activePage?.let { page ->
            PageDetailScreen(
                page = page,
                previewFile = viewModel.fileForPage(page),
                localOriginalFile = viewModel.localOriginalFileForPage(page),
                coloredCopies = activePageColoredCopies,
                parentOriginal = activePageParentOriginal,
                importedSessionPages = importedSessionPages,
                fileForPage = { viewModel.fileForPage(it) },
                onClose = { viewModel.closePage() },
                onSelectImportedPage = { idx -> viewModel.openImportedPageAt(idx) },
                onPreviousImportedPage = { viewModel.openPreviousImportedPage() },
                onNextImportedPage = { viewModel.openNextImportedPage() },
                onDismissImportSession = { viewModel.dismissImportReviewSession() },
                onApplyTagsToAllImported = { tags -> viewModel.applyTagsToImportedSession(tags) },
                onToggleFavorite = { viewModel.toggleFavorite(page) },
                onToggleCompleted = { viewModel.toggleCompleted(page) },
                onChangeStatus = { status -> viewModel.setPageStatus(page, status) },
                onSaveMetadata = { title, cat, sub, topic, diff, theme, notes ->
                    viewModel.savePageMetadata(page, title, cat, sub, topic, diff, theme, notes)
                },
                onOpenPsd = { viewModel.openPsd(page) },
                onSharePsd = { viewModel.sharePsd(page) },
                onSavePsd = { viewModel.savePsd(page) },
                onSharePng = { viewModel.sharePng(page) },
                onSavePng = { viewModel.savePng(page) },
                onOffloadToCloud = { viewModel.offloadPageToCloud(page) },
                onDownloadToDevice = { viewModel.downloadOriginalToDevice(page) },
                onCreateCopy = { viewModel.createUserGalleryCopy(page) },
                onAddColoredCopy = { addColoredCopyLauncher.launch(arrayOf("image/*")) },
                onOpenColoredCopy = { copy -> viewModel.openChildCopy(copy.id) },
                onOpenParentOriginal = { original -> viewModel.openPage(original.id) },
                onReplaceCopyImage = { replaceCopyLauncher.launch(arrayOf("image/*")) },
                onConvertTransparent = { viewModel.convertSingleToTransparent(page) },
                onDelete = { viewModel.deleteSinglePage(page) },
                onNotify = { msg -> Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() }
            )
        }

        // Settings Screen Overlay
        if (showSettings) {
            val imagePageCount = remember(allPages) { allPages.count { !it.isFromPdf } }
            val pdfPageCount = remember(allPages) { allPages.count { it.isFromPdf } }
            val drivePageCount = remember(allPages) { allPages.count { it.cloudPageId.isNotBlank() } }
            SettingsScreen(
                preferences = preferences,
                totalPages = allPages.size,
                imagePageCount = imagePageCount,
                pdfPageCount = pdfPageCount,
                currentUserEmail = currentUserEmail,
                driveConnected = driveConnected,
                drivePageCount = drivePageCount,
                storageSummary = storageSummary,
                duplicateClusters = duplicateClusters,
                hasScannedDuplicates = hasScannedDuplicates,
                fileForPage = { viewModel.fileForPage(it) },
                onClose = { viewModel.setShowSettings(false) },
                onToggleDarkMode = { viewModel.setDarkModeEnabled(it) },
                onToggleStorePreviewsOnly = { viewModel.setStorePreviewsOnlyLocally(it) },
                onOffloadAllToCloud = { viewModel.offloadAllLocalOriginalsToCloud() },
                onSyncDriveTagFolders = { viewModel.syncAllDriveTagFolders() },
                onRequestDriveAccess = { viewModel.requestDriveAuthorization() },
                onAuthSuccess = { viewModel.notifyAuthSuccess() },
                onAuthError = { msg -> Toast.makeText(context, msg, Toast.LENGTH_LONG).show() },
                onSignedOut = { viewModel.onSignedOut() },
                onToggleAutoStrip = { viewModel.setAutoStripWhiteBackground(it) },
                onScanDuplicates = { viewModel.scanDuplicates() },
                onDeleteDuplicate = { clusterId, dup -> viewModel.deleteDuplicatePage(clusterId, dup) },
                onKeepNewestInCluster = { cluster -> viewModel.autoKeepNewestInCluster(cluster) },
                onExportBackupJson = { viewModel.exportBackupJson(shareInstead = false) },
                onShareBackupJson = { viewModel.exportBackupJson(shareInstead = true) },
                onRestoreBackupJson = { restoreBackupLauncher.launch(arrayOf("application/json", "*/*")) },
                onDeleteAllImages = { viewModel.deleteAllImagesExcludingPdfs() }
            )
        }

        // Busy Progress Overlay
        if (busyState.active) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.36f)),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    color = colors.surfaceContainerLowest,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, colors.outlineVariant),
                    shadowElevation = 6.dp,
                    modifier = Modifier.padding(24.dp).widthIn(min = 240.dp, max = 340.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            color = colors.primary,
                            modifier = Modifier.size(26.dp),
                            strokeWidth = 3.dp
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        Text(
                            text = busyState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurface
                        )
                    }
                }
            }
        }
    }

    if (showDriveReorgPrompt && !showSignInPrompt && !showSettings && !busyState.active) {
        val drivePageCount = remember(allPages) { allPages.count { it.cloudPageId.isNotBlank() } }
        AlertDialog(
            onDismissRequest = { viewModel.dismissDriveFolderReorgPrompt() },
            containerColor = colors.surfaceContainerLowest,
            title = {
                Text(
                    text = stringResource(R.string.dialog_drive_reorg_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.onSurface
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.dialog_drive_reorg_body, drivePageCount),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.confirmDriveFolderReorg() },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                    modifier = Modifier.testTag("confirm_drive_reorg_button")
                ) {
                    Text(stringResource(R.string.action_reorganize_drive))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { viewModel.dismissDriveFolderReorgPrompt() },
                    modifier = Modifier.testTag("dismiss_drive_reorg_button")
                ) {
                    Text(stringResource(R.string.action_not_now), color = colors.onSurfaceVariant)
                }
            }
        )
    }

    if (showSignInPrompt) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissSignInPrompt() },
            containerColor = colors.surfaceContainerLowest,
            title = {
                Text(
                    text = stringResource(R.string.cloud_sign_in_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.onSurface
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.cloud_sign_in_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant
                )
            },
            confirmButton = {
                GoogleSignInButton(
                    label = stringResource(R.string.action_sign_in_google),
                    onAuthSuccess = { viewModel.notifyAuthSuccess() },
                    onAuthError = { msg -> Toast.makeText(context, msg, Toast.LENGTH_LONG).show() }
                )
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissSignInPrompt() }) {
                    Text(stringResource(R.string.action_cancel), color = colors.onSurfaceVariant)
                }
            }
        )
    }

    if (showBulkDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showBulkDeleteConfirm = false },
            containerColor = colors.surfaceContainerLowest,
            title = { Text("Delete ${selectedIds.size} page(s)?", style = MaterialTheme.typography.headlineSmall) },
            text = { Text("The selected coloring pages, local previews, and any linked Google Drive originals will be permanently removed.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showBulkDeleteConfirm = false
                        viewModel.bulkDelete()
                    }
                ) {
                    Text(stringResource(R.string.action_delete), color = colors.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showBulkDeleteConfirm = false }) {
                    Text(stringResource(R.string.action_cancel), color = colors.onSurfaceVariant)
                }
            }
        )
    }
}

@Composable
private fun BulkActionBar(
    selectedCount: Int,
    onSelectAll: () -> Unit,
    onFavorite: () -> Unit,
    onConvertTransparent: () -> Unit,
    onDelete: () -> Unit,
    onCancel: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        color = colors.surfaceContainerLowest,
        border = BorderStroke(1.dp, colors.outlineVariant),
        shadowElevation = 6.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onCancel) {
                    Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.action_cancel), tint = colors.onSurface)
                }
                Text(
                    text = "$selectedCount selected",
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.onSurface
                )
                TextButton(onClick = onSelectAll) {
                    Text("All", color = colors.primary)
                }
            }
            Row {
                IconButton(
                    onClick = onFavorite,
                    enabled = selectedCount > 0,
                    modifier = Modifier.testTag("bulk_favorite_button")
                ) {
                    Icon(
                        imageVector = if (selectedCount > 0) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = "Favorite selected",
                        tint = if (selectedCount > 0) colors.primary else colors.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onConvertTransparent,
                    enabled = selectedCount > 0,
                    modifier = Modifier.testTag("bulk_transparent_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoFixHigh,
                        contentDescription = stringResource(R.string.action_batch_strip_bg),
                        tint = if (selectedCount > 0) colors.onSurface else colors.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onDelete,
                    enabled = selectedCount > 0,
                    modifier = Modifier.testTag("bulk_delete_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "Delete selected",
                        tint = if (selectedCount > 0) colors.error else colors.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyLibraryCard(
    title: String,
    body: String,
    buttonLabel: String,
    onAction: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        color = colors.surfaceContainerLowest,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, colors.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_empty_studio_1797711996552),
                contentDescription = stringResource(R.string.cd_empty_illustration),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .widthIn(max = 260.dp)
                    .height(185.dp)
                    .clip(RoundedCornerShape(18.dp))
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = colors.onSurface,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 420.dp)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = onAction,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("empty_state_action_button")
            ) {
                Text(buttonLabel)
            }
        }
    }
}
