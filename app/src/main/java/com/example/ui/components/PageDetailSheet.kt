package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PendingActions
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.BookTagDefaults
import com.example.data.ColoringPage
import com.example.data.PageStatus
import com.example.ui.theme.DarkModeLineArtFilter
import com.example.ui.theme.LocalIsDarkMode
import kotlinx.coroutines.launch
import java.io.File
import java.text.DateFormat
import java.util.Date
import java.util.Locale

private enum class DetailPreviewMode(val label: String) {
    WHITE_PAPER("White Paper"),
    DARK_INVERTED("Dark Lines"),
    TRANSPARENT_GRID("Transparent Grid")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PageDetailScreen(
    page: ColoringPage,
    previewFile: File,
    localOriginalFile: File?,
    coloredCopies: List<ColoringPage>,
    parentOriginal: ColoringPage?,
    importedSessionPages: List<ColoringPage> = emptyList(),
    fileForPage: (ColoringPage) -> File,
    onClose: () -> Unit,
    onSelectImportedPage: (Int) -> Unit = {},
    onPreviousImportedPage: () -> Unit = {},
    onNextImportedPage: () -> Unit = {},
    onDismissImportSession: () -> Unit = {},
    onApplyTagsToAllImported: (BookTagDefaults) -> Unit = {},
    onToggleFavorite: () -> Unit,
    onToggleCompleted: () -> Unit,
    onChangeStatus: (PageStatus) -> Unit = {},
    onSaveMetadata: (title: String, category: String, subcategory: String, topic: String, difficulty: String, theme: String, notes: String) -> Unit,
    onOpenPsd: () -> Unit,
    onSharePsd: () -> Unit,
    onSavePsd: () -> Unit,
    onSharePng: () -> Unit,
    onSavePng: () -> Unit,
    onOffloadToCloud: () -> Unit,
    onDownloadToDevice: () -> Unit,
    onCreateCopy: () -> Unit,
    onAddColoredCopy: () -> Unit,
    onOpenColoredCopy: (ColoringPage) -> Unit,
    onOpenParentOriginal: (ColoringPage) -> Unit,
    onReplaceCopyImage: () -> Unit,
    onConvertTransparent: () -> Unit,
    onDelete: () -> Unit,
    onNotify: (String) -> Unit
) {
    BackHandler { onClose() }

    val colors = MaterialTheme.colorScheme
    val isDarkMode = LocalIsDarkMode.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()
    var detailsSectionY by remember { mutableIntStateOf(0) }

    val importedIndex = importedSessionPages.indexOfFirst { it.id == page.id }
    val isInImportReview = importedIndex >= 0

    LaunchedEffect(page.id) {
        scrollState.scrollTo(0)
    }

    val canShowTransparentGrid = localOriginalFile != null && page.isTransparentPng
    var previewMode by remember(page.id, isDarkMode) {
        mutableStateOf(
            if (isDarkMode && !page.isUserGalleryCopy) DetailPreviewMode.DARK_INVERTED
            else DetailPreviewMode.WHITE_PAPER
        )
    }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showBookTagsDialog by remember { mutableStateOf(false) }

    var title by remember(page.id, page.title) { mutableStateOf(page.title) }
    var category by remember(page.id, page.category) { mutableStateOf(page.category) }
    var subcategory by remember(page.id, page.subcategory) { mutableStateOf(page.subcategory) }
    var topic by remember(page.id, page.topic) { mutableStateOf(page.topic) }
    var difficulty by remember(page.id, page.difficulty) { mutableStateOf(page.difficulty) }
    var theme by remember(page.id, page.theme) { mutableStateOf(page.theme) }
    var notes by remember(page.id, page.notes) { mutableStateOf(page.notes) }


    val lastSharedLabel = remember(page.lastSharedAt) {
        page.lastSharedAt?.let {
            DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(it))
        } ?: "Never shared"
    }

    val activeImageModel = if (previewMode == DetailPreviewMode.TRANSPARENT_GRID && localOriginalFile != null) {
        localOriginalFile
    } else {
        previewFile
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .imePadding()
        ) {
            // Top bar
            Surface(
                color = colors.background,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("detail_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.action_close),
                            tint = colors.onBackground
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = page.title,
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (page.isUserGalleryCopy) "User Gallery Copy • Colored Artwork"
                            else "Original Page • Line Art",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (page.isUserGalleryCopy) colors.primary else colors.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onToggleCompleted,
                        modifier = Modifier.testTag("detail_complete_button")
                    ) {
                        val isCompleted = page.effectiveStatus == PageStatus.COMPLETED
                        Icon(
                            imageVector = if (isCompleted) Icons.Rounded.TaskAlt else Icons.Outlined.TaskAlt,
                            contentDescription = stringResource(R.string.action_mark_complete),
                            tint = if (isCompleted) colors.secondary else colors.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onToggleFavorite,
                        modifier = Modifier.testTag("detail_favorite_button")
                    ) {
                        Icon(
                            imageVector = if (page.isFavorite) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = stringResource(R.string.action_favorite),
                            tint = if (page.isFavorite) colors.primary else colors.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = { showDeleteConfirm = true },
                        modifier = Modifier.testTag("detail_delete_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = stringResource(R.string.action_delete),
                            tint = colors.error
                        )
                    }
                }
            }
            HorizontalDivider(color = colors.outlineVariant)

            // Scrollable editorial body
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 760.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Post-Import Tagging & Page Review Card
                    if (isInImportReview) {
                        Surface(
                            color = colors.surfaceContainerLowest,
                            shape = RoundedCornerShape(22.dp),
                            border = BorderStroke(1.5.dp, colors.primary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("import_review_card")
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Edit,
                                            contentDescription = null,
                                            tint = colors.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = if (importedSessionPages.size == 1) {
                                                stringResource(R.string.import_review_single_title)
                                            } else {
                                                stringResource(
                                                    R.string.import_review_multi_title,
                                                    importedIndex + 1,
                                                    importedSessionPages.size
                                                )
                                            },
                                            style = MaterialTheme.typography.headlineSmall,
                                            color = colors.onSurface
                                        )
                                    }
                                    TextButton(
                                        onClick = onDismissImportSession,
                                        modifier = Modifier.testTag("import_review_done_button")
                                    ) {
                                        Text(stringResource(R.string.action_done), color = colors.onSurfaceVariant)
                                    }
                                }
                                Text(
                                    text = stringResource(R.string.import_review_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (importedSessionPages.size > 1) {
                                        Button(
                                            onClick = { showBookTagsDialog = true },
                                            shape = RoundedCornerShape(14.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("import_review_tag_all_button")
                                        ) {
                                            Icon(Icons.Rounded.LocalOffer, null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(stringResource(R.string.action_tag_all_pages, importedSessionPages.size))
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            scope.launch {
                                                scrollState.animateScrollTo(detailsSectionY)
                                            }
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        border = BorderStroke(1.dp, colors.primary),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("import_review_manual_tag_button")
                                    ) {
                                        Icon(Icons.Rounded.Edit, null, tint = colors.primary, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(stringResource(R.string.action_tag_manually), color = colors.primary)
                                    }
                                }

                                if (importedSessionPages.size > 1) {
                                    Spacer(modifier = Modifier.height(12.dp))
                                    HorizontalDivider(color = colors.outlineVariant)
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        importedSessionPages.forEachIndexed { idx, item ->
                                            val isCurrent = item.id == page.id
                                            val invertThumb = isDarkMode && !item.isUserGalleryCopy
                                            Surface(
                                                onClick = { onSelectImportedPage(idx) },
                                                shape = RoundedCornerShape(12.dp),
                                                color = colors.surfaceContainer,
                                                border = BorderStroke(
                                                    width = if (isCurrent) 2.dp else 1.dp,
                                                    color = if (isCurrent) colors.primary else colors.outlineVariant
                                                ),
                                                modifier = Modifier
                                                    .size(width = 56.dp, height = 64.dp)
                                                    .testTag("import_review_thumb_$idx")
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .background(if (invertThumb) colors.background else Color.White)
                                                ) {
                                                    AsyncImage(
                                                        model = fileForPage(item),
                                                        contentDescription = item.title,
                                                        contentScale = ContentScale.Fit,
                                                        colorFilter = if (invertThumb) DarkModeLineArtFilter else null,
                                                        modifier = Modifier
                                                            .fillMaxSize()
                                                            .padding(4.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = onPreviousImportedPage,
                                            enabled = importedIndex > 0,
                                            shape = RoundedCornerShape(12.dp),
                                            border = BorderStroke(1.dp, colors.outlineVariant),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("import_review_prev_button")
                                        ) {
                                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(stringResource(R.string.action_prev_page))
                                        }
                                        OutlinedButton(
                                            onClick = onNextImportedPage,
                                            enabled = importedIndex + 1 < importedSessionPages.size,
                                            shape = RoundedCornerShape(12.dp),
                                            border = BorderStroke(1.dp, colors.outlineVariant),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("import_review_next_button")
                                        ) {
                                            Text(stringResource(R.string.action_next_page))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Artwork Viewer Card
                    Surface(
                        color = colors.surfaceContainerLowest,
                        shape = RoundedCornerShape(22.dp),
                        border = BorderStroke(1.dp, colors.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1.0f)
                                    .clip(RoundedCornerShape(14.dp))
                            ) {
                                when (previewMode) {
                                    DetailPreviewMode.TRANSPARENT_GRID -> {
                                        TransparencyCheckerboard(modifier = Modifier.fillMaxSize(), cellSize = 14.dp)
                                    }
                                    DetailPreviewMode.DARK_INVERTED -> {
                                        Box(modifier = Modifier.fillMaxSize().background(colors.background))
                                    }
                                    DetailPreviewMode.WHITE_PAPER -> {
                                        Box(modifier = Modifier.fillMaxSize().background(Color.White))
                                    }
                                }
                                AsyncImage(
                                    model = activeImageModel,
                                    contentDescription = stringResource(R.string.cd_page_preview) + ": ${page.title}",
                                    contentScale = ContentScale.Fit,
                                    colorFilter = if (previewMode == DetailPreviewMode.DARK_INVERTED) DarkModeLineArtFilter else null,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(10.dp)
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))
                            // Preview Mode Selector Chips (original file is never modified)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val modes = buildList {
                                    add(DetailPreviewMode.WHITE_PAPER)
                                    add(DetailPreviewMode.DARK_INVERTED)
                                    if (canShowTransparentGrid) add(DetailPreviewMode.TRANSPARENT_GRID)
                                }
                                modes.forEach { mode ->
                                    val selected = previewMode == mode
                                    val chipIcon = when (mode) {
                                        DetailPreviewMode.WHITE_PAPER -> Icons.Rounded.LightMode
                                        DetailPreviewMode.DARK_INVERTED -> Icons.Rounded.DarkMode
                                        DetailPreviewMode.TRANSPARENT_GRID -> Icons.Rounded.GridOn
                                    }
                                    FilterChip(
                                        selected = selected,
                                        onClick = { previewMode = mode },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = chipIcon,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        },
                                        label = { Text(mode.label, style = MaterialTheme.typography.labelMedium) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = colors.primaryContainer,
                                            selectedLabelColor = colors.primary,
                                            selectedLeadingIconColor = colors.primary
                                        ),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("preview_mode_${mode.name.lowercase()}")
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    MiniBadge(
                                        text = if (page.isTransparentPng) "Transparent PNG" else "Opaque Image",
                                        bg = if (page.isTransparentPng) colors.secondaryContainer else colors.surfaceContainer,
                                        fg = if (page.isTransparentPng) colors.secondary else colors.onSurfaceVariant
                                    )
                                    if (page.isOriginalOffloaded) {
                                        MiniBadge(
                                            text = "Preview Only • In Drive",
                                            bg = colors.primaryContainer,
                                            fg = colors.primary
                                        )
                                    }
                                }
                                Text(
                                    text = "Shared ${page.shareCount}×  •  $lastSharedLabel",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))
                            HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.6f))
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = stringResource(R.string.status_label),
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                PageStatus.entries.forEach { statusOption ->
                                    val selected = page.effectiveStatus == statusOption
                                    val labelRes = when (statusOption) {
                                        PageStatus.NOT_STARTED -> R.string.status_not_started
                                        PageStatus.IN_PROGRESS -> R.string.status_in_progress
                                        PageStatus.COMPLETED -> R.string.status_completed
                                    }
                                    val leadingIcon = when (statusOption) {
                                        PageStatus.NOT_STARTED -> null
                                        PageStatus.IN_PROGRESS -> Icons.Rounded.PendingActions
                                        PageStatus.COMPLETED -> Icons.Rounded.TaskAlt
                                    }
                                    val chipColors = when (statusOption) {
                                        PageStatus.IN_PROGRESS -> FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = colors.tertiaryContainer,
                                            selectedLabelColor = colors.tertiary,
                                            selectedLeadingIconColor = colors.tertiary
                                        )
                                        PageStatus.COMPLETED -> FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = colors.secondaryContainer,
                                            selectedLabelColor = colors.secondary,
                                            selectedLeadingIconColor = colors.secondary
                                        )
                                        PageStatus.NOT_STARTED -> FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = colors.surfaceContainerHigh,
                                            selectedLabelColor = colors.onSurface
                                        )
                                    }
                                    FilterChip(
                                        selected = selected,
                                        onClick = { onChangeStatus(statusOption) },
                                        leadingIcon = leadingIcon?.let { iconVec ->
                                            {
                                                Icon(
                                                    imageVector = iconVec,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        },
                                        label = {
                                            Text(
                                                text = stringResource(labelRes),
                                                style = MaterialTheme.typography.labelMedium
                                            )
                                        },
                                        colors = chipColors,
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("status_chip_${statusOption.storageKey}")
                                    )
                                }
                            }
                        }
                    }

                    // Colored Art Versions (shown right below the original image when open)
                    if (!page.isUserGalleryCopy) {
                        SectionCard(
                            title = if (coloredCopies.isEmpty()) "Colored Art" else "Colored Art (${coloredCopies.size})",
                            icon = Icons.Rounded.PhotoLibrary
                        ) {
                            if (coloredCopies.isNotEmpty()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    coloredCopies.forEach { copy ->
                                        Surface(
                                            onClick = { onOpenColoredCopy(copy) },
                                            shape = RoundedCornerShape(14.dp),
                                            color = colors.surfaceContainer,
                                            border = BorderStroke(1.dp, colors.outlineVariant),
                                            modifier = Modifier
                                                .width(136.dp)
                                                .testTag("colored_copy_card_${copy.id}")
                                        ) {
                                            Column(modifier = Modifier.padding(8.dp)) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .aspectRatio(0.9f)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(Color.White)
                                                ) {
                                                    AsyncImage(
                                                        model = fileForPage(copy),
                                                        contentDescription = stringResource(R.string.cd_page_preview) + ": ${copy.title}",
                                                        contentScale = ContentScale.Fit,
                                                        modifier = Modifier
                                                            .fillMaxSize()
                                                            .padding(4.dp)
                                                    )
                                                    when (copy.effectiveStatus) {
                                                        PageStatus.NOT_STARTED -> Unit
                                                        PageStatus.IN_PROGRESS -> {
                                                            Box(
                                                                modifier = Modifier
                                                                    .align(Alignment.BottomStart)
                                                                    .padding(4.dp)
                                                            ) {
                                                                MiniBadge(
                                                                    text = "In Progress",
                                                                    bg = colors.tertiaryContainer,
                                                                    fg = colors.tertiary
                                                                )
                                                            }
                                                        }
                                                        PageStatus.COMPLETED -> {
                                                            Box(
                                                                modifier = Modifier
                                                                    .align(Alignment.BottomStart)
                                                                    .padding(4.dp)
                                                            ) {
                                                                MiniBadge(
                                                                    text = "Done",
                                                                    bg = colors.secondary,
                                                                    fg = colors.onSecondary
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                                Spacer(modifier = Modifier.height(6.dp))
                                                Text(
                                                    text = copy.title,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = colors.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "Tap to open",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = colors.onSurfaceVariant,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(12.dp))
                            } else {
                                Text(
                                    text = "No colored versions yet. Add finished colored artwork or create a User Gallery copy — colored pieces stay in User Gallery and right here below the original.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = onAddColoredCopy,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("detail_add_colored_art_button")
                                ) {
                                    Icon(Icons.Rounded.Image, null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.action_add_colored_art))
                                }
                                OutlinedButton(
                                    onClick = onCreateCopy,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, colors.outlineVariant),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("detail_create_copy_button")
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(18.dp), tint = colors.primary)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.action_create_copy), color = colors.onSurface)
                                }
                            }
                        }
                    } else {
                        SectionCard(title = "User Gallery Copy", icon = Icons.Rounded.PhotoLibrary) {
                            Text(
                                text = "This colored artwork lives in User Gallery and below its original line-art page. Replace its image with finished colored artwork exported from Clip Studio Paint.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = onReplaceCopyImage,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("detail_replace_copy_button"),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.secondary)
                                ) {
                                    Icon(Icons.Rounded.Image, null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.action_replace_copy))
                                }
                                if (parentOriginal != null) {
                                    OutlinedButton(
                                        onClick = { onOpenParentOriginal(parentOriginal) },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("detail_view_original_button"),
                                        shape = RoundedCornerShape(14.dp),
                                        border = BorderStroke(1.dp, colors.outlineVariant)
                                    ) {
                                        Icon(Icons.Rounded.Layers, null, modifier = Modifier.size(18.dp), tint = colors.primary)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(stringResource(R.string.action_view_original), color = colors.onSurface)
                                    }
                                }
                            }
                        }
                    }

                    // Google Drive Original Storage Card
                    SectionCard(
                        title = "Google Drive Storage",
                        icon = if (page.isOriginalOffloaded) Icons.Rounded.CloudDone else Icons.Rounded.CloudUpload
                    ) {
                        val sizeText = formatBytesCompact(page.originalByteSize)
                        Text(
                            text = if (page.isOriginalOffloaded) {
                                "Only the lightweight white-background preview is saved on your phone. The full-resolution original ($sizeText) is stored in your Google Drive (ColorNest Originals folder) and downloads automatically whenever you share, open, or save."
                            } else {
                                "The full-resolution original ($sizeText) is currently stored on your phone along with a white-background preview. Move it to your Google Drive to free up device storage."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        if (page.isOriginalOffloaded) {
                            OutlinedButton(
                                onClick = onDownloadToDevice,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, colors.outlineVariant),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("detail_download_original_button")
                            ) {
                                Icon(Icons.Rounded.CloudDownload, null, tint = colors.primary, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.action_download_device), color = colors.onSurface)
                            }
                        } else {
                            OutlinedButton(
                                onClick = onOffloadToCloud,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, colors.primary),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("detail_offload_cloud_button")
                            ) {
                                Icon(Icons.Rounded.CloudUpload, null, tint = colors.primary, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.action_offload_cloud), color = colors.primary)
                            }
                        }
                    }

                    // Export & Clip Studio Paint Card
                    SectionCard(title = "Export & Clip Studio Paint", icon = Icons.Rounded.Layers) {
                        Text(
                            text = buildString {
                                append("Generates an 8-bit RGB layered PSD v1: White Base, Blank Transparent (pre-selected), and ")
                                append(if (page.isUserGalleryCopy) "Colored Artwork" else "Lines")
                                append(" (Multiply) with flattened preview.")
                                if (page.isOriginalOffloaded) {
                                    append(" Downloads the original from Google Drive automatically on export.")
                                }
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onOpenPsd,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("detail_open_psd_button"),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.action_open_psd))
                            }
                            OutlinedButton(
                                onClick = onSharePsd,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("detail_share_psd_button"),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, colors.outlineVariant)
                            ) {
                                Icon(Icons.Rounded.Share, null, modifier = Modifier.size(18.dp), tint = colors.primary)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (page.isUserGalleryCopy) stringResource(R.string.action_share_copy_psd)
                                    else stringResource(R.string.action_share_psd),
                                    color = colors.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ExportChipButton(
                                label = stringResource(R.string.action_save_psd),
                                icon = Icons.Rounded.Download,
                                tag = "detail_save_psd_button",
                                onClick = onSavePsd
                            )
                            ExportChipButton(
                                label = stringResource(R.string.action_share_png),
                                icon = Icons.Rounded.Share,
                                tag = "detail_share_png_button",
                                onClick = onSharePng
                            )
                            ExportChipButton(
                                label = stringResource(R.string.action_save_png),
                                icon = Icons.Rounded.Download,
                                tag = "detail_save_png_button",
                                onClick = onSavePng
                            )
                            if (!page.isTransparentPng) {
                                ExportChipButton(
                                    label = "Strip White BG",
                                    icon = Icons.Rounded.AutoFixHigh,
                                    tag = "detail_strip_bg_button",
                                    onClick = onConvertTransparent
                                )
                            }
                        }
                    }

                    // Editable Metadata Card
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .onGloballyPositioned { coords ->
                                detailsSectionY = coords.positionInParent().y.toInt()
                            }
                    ) {
                        SectionCard(title = "Library Details & Tags", icon = Icons.Rounded.Save) {
                            val fieldColors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = colors.primary,
                                unfocusedBorderColor = colors.outlineVariant,
                                focusedLabelColor = colors.primary,
                                focusedContainerColor = colors.surfaceContainerLowest,
                                unfocusedContainerColor = colors.surfaceContainerLowest
                            )
                            OutlinedTextField(
                                value = title,
                                onValueChange = { title = it },
                                label = { Text("Title") },
                                singleLine = true,
                                colors = fieldColors,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().testTag("detail_title_input")
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = category,
                                    onValueChange = { category = it },
                                    label = { Text("Category") },
                                    singleLine = true,
                                    colors = fieldColors,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = subcategory,
                                    onValueChange = { subcategory = it },
                                    label = { Text("Subcategory") },
                                    singleLine = true,
                                    colors = fieldColors,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = topic,
                                    onValueChange = { topic = it },
                                    label = { Text("Topic") },
                                    singleLine = true,
                                    colors = fieldColors,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = theme,
                                    onValueChange = { theme = it },
                                    label = { Text("Theme / Mood") },
                                    singleLine = true,
                                    colors = fieldColors,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "Difficulty",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("Easy", "Medium", "Intricate").forEach { level ->
                                    val selected = difficulty.equals(level, ignoreCase = true)
                                    FilterChip(
                                        selected = selected,
                                        onClick = { difficulty = level },
                                        label = { Text(level) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = colors.primaryContainer,
                                            selectedLabelColor = colors.primary
                                        ),
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedTextField(
                                value = notes,
                                onValueChange = { notes = it },
                                label = { Text("Coloring Notes") },
                                minLines = 2,
                                maxLines = 5,
                                colors = fieldColors,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            if (isInImportReview && importedIndex + 1 < importedSessionPages.size) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            onSaveMetadata(title, category, subcategory, topic, difficulty, theme, notes)
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        border = BorderStroke(1.dp, colors.primary),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("detail_save_metadata_button")
                                    ) {
                                        Icon(Icons.Rounded.Save, null, tint = colors.primary, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Save Details", color = colors.primary)
                                    }
                                    Button(
                                        onClick = {
                                            onSaveMetadata(title, category, subcategory, topic, difficulty, theme, notes)
                                            onNextImportedPage()
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("detail_save_next_button")
                                    ) {
                                        Text(stringResource(R.string.action_save_and_next))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, modifier = Modifier.size(18.dp))
                                    }
                                }
                            } else {
                                Button(
                                    onClick = {
                                        onSaveMetadata(title, category, subcategory, topic, difficulty, theme, notes)
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("detail_save_metadata_button")
                                ) {
                                    Icon(Icons.Rounded.Save, null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Save Details")
                                }
                            }
                            if (isInImportReview && importedSessionPages.size > 1) {
                                Spacer(modifier = Modifier.height(8.dp))
                                OutlinedButton(
                                    onClick = {
                                        val tags = BookTagDefaults(
                                            category = category,
                                            subcategory = subcategory,
                                            topic = topic,
                                            difficulty = difficulty,
                                            theme = theme,
                                            notes = notes
                                        )
                                        onSaveMetadata(title, category, subcategory, topic, difficulty, theme, notes)
                                        onApplyTagsToAllImported(tags)
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, colors.secondary),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("detail_apply_tags_all_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.LocalOffer,
                                        contentDescription = null,
                                        tint = colors.secondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.action_apply_tags_all, importedSessionPages.size),
                                        color = colors.secondary
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = colors.surfaceContainerLowest,
            title = { Text("Delete Coloring Page?", style = MaterialTheme.typography.headlineSmall) },
            text = {
                Text(
                    if (page.isOriginalOffloaded) {
                        "This permanently removes \"${page.title}\", its local preview, and its file in Google Drive."
                    } else {
                        "This permanently removes \"${page.title}\" and its stored PNG files from your device."
                    }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete()
                    }
                ) {
                    Text(stringResource(R.string.action_delete), color = colors.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(stringResource(R.string.action_cancel), color = colors.onSurfaceVariant)
                }
            }
        )
    }

    if (showBookTagsDialog && importedSessionPages.size > 1) {
        BookTagsDialog(
            pageCount = importedSessionPages.size,
            onDismiss = { showBookTagsDialog = false },
            onApply = { tags ->
                showBookTagsDialog = false
                onApplyTagsToAllImported(tags)
            }
        )
    }
}

@Composable
private fun BookTagsDialog(
    pageCount: Int,
    onDismiss: () -> Unit,
    onApply: (BookTagDefaults) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    var bookCategory by remember { mutableStateOf("") }
    var bookSubcategory by remember { mutableStateOf("") }
    var bookTopic by remember { mutableStateOf("") }
    var bookTheme by remember { mutableStateOf("") }
    var bookDifficulty by remember { mutableStateOf("") }
    var bookNotes by remember { mutableStateOf("") }

    val tags = BookTagDefaults(
        category = bookCategory,
        subcategory = bookSubcategory,
        topic = bookTopic,
        difficulty = bookDifficulty,
        theme = bookTheme,
        notes = bookNotes
    )

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = colors.primary,
        unfocusedBorderColor = colors.outlineVariant,
        focusedLabelColor = colors.primary,
        focusedContainerColor = colors.surfaceContainerLowest,
        unfocusedContainerColor = colors.surfaceContainerLowest
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceContainerLowest,
        title = {
            Text(
                text = stringResource(R.string.dialog_book_tags_title, pageCount),
                color = colors.onSurface
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.dialog_book_tags_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
                OutlinedTextField(
                    value = bookCategory,
                    onValueChange = { bookCategory = it },
                    label = { Text("Category") },
                    placeholder = { Text("e.g., Botanical, Animals") },
                    singleLine = true,
                    colors = fieldColors,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("book_tags_category_input")
                )
                OutlinedTextField(
                    value = bookSubcategory,
                    onValueChange = { bookSubcategory = it },
                    label = { Text("Subcategory") },
                    placeholder = { Text("Optional") },
                    singleLine = true,
                    colors = fieldColors,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("book_tags_subcategory_input")
                )
                OutlinedTextField(
                    value = bookTopic,
                    onValueChange = { bookTopic = it },
                    label = { Text("Topic") },
                    placeholder = { Text("Optional") },
                    singleLine = true,
                    colors = fieldColors,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("book_tags_topic_input")
                )
                OutlinedTextField(
                    value = bookTheme,
                    onValueChange = { bookTheme = it },
                    label = { Text("Theme / Mood") },
                    placeholder = { Text("Optional") },
                    singleLine = true,
                    colors = fieldColors,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("book_tags_theme_input")
                )
                Text(
                    text = "Difficulty",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("" to "Keep", "Easy" to "Easy", "Medium" to "Medium", "Intricate" to "Intricate").forEach { (value, label) ->
                        val selected = bookDifficulty.equals(value, ignoreCase = true)
                        FilterChip(
                            selected = selected,
                            onClick = { bookDifficulty = value },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.primaryContainer,
                                selectedLabelColor = colors.primary
                            ),
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
                OutlinedTextField(
                    value = bookNotes,
                    onValueChange = { bookNotes = it },
                    label = { Text("Coloring Notes") },
                    placeholder = { Text("Optional book-wide notes") },
                    minLines = 2,
                    maxLines = 4,
                    colors = fieldColors,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("book_tags_notes_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onApply(tags) },
                enabled = tags.hasAnyValue,
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("book_tags_apply_button")
            ) {
                Text(stringResource(R.string.action_apply_tags_confirm))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(stringResource(R.string.action_cancel), color = colors.onSurfaceVariant)
            }
        }
    )
}

@Composable
private fun SectionCard(
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        color = colors.surfaceContainerLowest,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, colors.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.onSurface
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun ExportChipButton(
    label: String,
    icon: ImageVector,
    tag: String,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = colors.surfaceContainer,
        border = BorderStroke(1.dp, colors.outlineVariant),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag(tag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp)
        ) {
            Icon(icon, null, tint = colors.onSurface, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = colors.onSurface)
        }
    }
}

fun formatBytesCompact(bytes: Long): String {
    if (bytes <= 0L) return "0 KB"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.0f KB", kb.coerceAtLeast(1.0))
    return String.format(Locale.US, "%.1f MB", kb / 1024.0)
}
