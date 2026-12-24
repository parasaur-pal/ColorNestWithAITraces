package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.FindInPage
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import coil.compose.AsyncImage
import com.example.R
import com.example.cloud.GoogleSignInButton
import com.example.cloud.signOutGoogle
import com.example.data.AppPreferences
import com.example.data.ColoringPage
import com.example.data.DuplicateCluster
import com.example.ui.LocalStorageSummary
import com.example.ui.theme.DarkModeLineArtFilter
import com.example.ui.theme.LocalIsDarkMode
import java.io.File

@Composable
fun SettingsScreen(
    preferences: AppPreferences,
    totalPages: Int,
    imagePageCount: Int = 0,
    pdfPageCount: Int = 0,
    currentUserEmail: String?,
    driveConnected: Boolean,
    drivePageCount: Int = 0,
    storageSummary: LocalStorageSummary,
    duplicateClusters: List<DuplicateCluster>,
    hasScannedDuplicates: Boolean,
    fileForPage: (ColoringPage) -> File,
    onClose: () -> Unit,
    onToggleDarkMode: (Boolean) -> Unit,
    onToggleStorePreviewsOnly: (Boolean) -> Unit,
    onOffloadAllToCloud: () -> Unit,
    onSyncDriveTagFolders: () -> Unit = {},
    onRequestDriveAccess: () -> Unit,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    onSignedOut: () -> Unit,
    onToggleAutoStrip: (Boolean) -> Unit,
    onScanDuplicates: () -> Unit,
    onDeleteDuplicate: (String, ColoringPage) -> Unit,
    onKeepNewestInCluster: (DuplicateCluster) -> Unit,
    onExportBackupJson: () -> Unit,
    onShareBackupJson: () -> Unit,
    onRestoreBackupJson: () -> Unit,
    onDeleteAllImages: () -> Unit = {}
) {
    BackHandler { onClose() }

    val colors = MaterialTheme.colorScheme
    val isDark = LocalIsDarkMode.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var showDeleteImagesConfirm by remember { mutableStateOf(false) }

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
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("settings_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.action_close),
                        tint = colors.onBackground
                    )
                }
                Text(
                    text = "Settings & Maintenance",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.onBackground
                )
            }
            HorizontalDivider(color = colors.outlineVariant)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Appearance & Dark Mode Line-Art Preview
                    SettingsCard(title = "Appearance & Line-Art Preview") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.DarkMode,
                                        contentDescription = null,
                                        tint = colors.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Dark Mode Preview",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = colors.onSurface
                                    )
                                }
                                Text(
                                    text = "Previews line art with a dark background and warm white lines while keeping your original images completely untouched.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = preferences.darkModeEnabled,
                                onCheckedChange = onToggleDarkMode,
                                colors = SwitchDefaults.colors(checkedTrackColor = colors.primary),
                                modifier = Modifier.testTag("settings_dark_mode_switch")
                            )
                        }
                    }

                    // Google Drive Originals & Local Previews Card
                    SettingsCard(title = "Google Drive & Phone Storage") {
                        if (currentUserEmail.isNullOrBlank()) {
                            Text(
                                text = "Connect your Google account to store full-resolution coloring pages in your own Google Drive (ColorNest Originals folder) and keep only lightweight white-background previews on your phone.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            GoogleSignInButton(
                                label = stringResource(R.string.action_sign_in_google),
                                onAuthSuccess = onAuthSuccess,
                                onAuthError = onAuthError,
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            Surface(
                                color = colors.surfaceContainer,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, colors.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.CloudDone,
                                            contentDescription = null,
                                            tint = if (driveConnected) colors.secondary else colors.tertiary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column {
                                            Text(
                                                text = if (driveConnected) "Google Drive Ready" else "Google Drive Permission Needed",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = colors.onSurface
                                            )
                                            Text(
                                                text = currentUserEmail,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    TextButton(
                                        onClick = { signOutGoogle(credentialManager, scope, onSignedOut) },
                                        modifier = Modifier.testTag("settings_sign_out_button")
                                    ) {
                                        Text(stringResource(R.string.action_sign_out), color = colors.error)
                                    }
                                }
                            }
                            if (!driveConnected) {
                                Spacer(modifier = Modifier.height(8.dp))
                                OutlinedButton(
                                    onClick = onRequestDriveAccess,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, colors.primary),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("settings_grant_drive_button")
                                ) {
                                    Icon(Icons.Rounded.CloudUpload, null, tint = colors.primary, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Authorize Google Drive Access", color = colors.primary)
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        HorizontalDivider(color = colors.outlineVariant)
                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(
                                    text = "Store only image previews on phone",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.onSurface
                                )
                                Text(
                                    text = "Keeps white-background previews locally and uploads full originals to your Google Drive. When you share or export, the original downloads automatically.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = preferences.storePreviewsOnlyLocally,
                                onCheckedChange = onToggleStorePreviewsOnly,
                                colors = SwitchDefaults.colors(checkedTrackColor = colors.primary),
                                modifier = Modifier.testTag("settings_previews_only_switch")
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        Surface(
                            color = colors.surfaceContainer,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, colors.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 10.dp, horizontal = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                StorageStatColumn("Previews (Phone)", formatBytesCompact(storageSummary.previewBytes))
                                StorageStatColumn("Originals (Phone)", formatBytesCompact(storageSummary.localOriginalBytes))
                                StorageStatColumn("In Drive", "${storageSummary.offloadedCount} pages")
                            }
                        }

                        if (storageSummary.localOriginalCount > 0) {
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = onOffloadAllToCloud,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, colors.primary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_offload_all_button")
                            ) {
                                Icon(Icons.Rounded.CloudUpload, null, tint = colors.primary, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Move ${storageSummary.localOriginalCount} Local Original(s) to Drive",
                                    color = colors.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = stringResource(R.string.drive_tag_folders_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = onSyncDriveTagFolders,
                            enabled = driveConnected && drivePageCount > 0,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(
                                1.dp,
                                if (driveConnected && drivePageCount > 0) colors.secondary else colors.outlineVariant
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("settings_sync_drive_tags_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FolderCopy,
                                contentDescription = null,
                                tint = if (driveConnected && drivePageCount > 0) colors.secondary else colors.onSurfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.action_sync_drive_tags),
                                color = if (driveConnected && drivePageCount > 0) colors.secondary else colors.onSurfaceVariant.copy(alpha = 0.5f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Import Preferences
                    SettingsCard(title = "Import & Line Art Processing") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(
                                    text = "Auto-strip white paper on import",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.onSurface
                                )
                                Text(
                                    text = "Creates transparent PNG originals for Clip Studio Paint while keeping crisp white-background previews for viewing.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = preferences.autoStripWhiteBackground,
                                onCheckedChange = onToggleAutoStrip,
                                colors = SwitchDefaults.colors(checkedTrackColor = colors.primary),
                                modifier = Modifier.testTag("settings_auto_strip_switch")
                            )
                        }
                    }

                    // Visual Duplicate Detection & Cleanup
                    SettingsCard(title = "Visual Duplicate Detection") {
                        Text(
                            text = "Compares 64-bit perceptual difference hashes across Original pages to catch re-imported coloring pages while preserving intentional User Gallery copies.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = onScanDuplicates,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("settings_scan_duplicates_button")
                        ) {
                            Icon(Icons.Rounded.FindInPage, null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.action_scan_duplicates))
                        }

                        if (hasScannedDuplicates && duplicateClusters.isEmpty()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Surface(color = colors.secondaryContainer, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = "Your library is tidy — no visual duplicates detected.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.secondary,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }

                        duplicateClusters.forEach { cluster ->
                            Spacer(modifier = Modifier.height(12.dp))
                            Surface(
                                color = colors.surfaceContainer,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, colors.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "${cluster.pages.size} matching pages",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = colors.onSurface
                                        )
                                        TextButton(onClick = { onKeepNewestInCluster(cluster) }) {
                                            Text("Keep Newest", color = colors.primary)
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    cluster.pages.forEach { dup ->
                                        val invertThumb = isDark && !dup.isUserGalleryCopy
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(52.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(if (invertThumb) colors.background else Color.White)
                                            ) {
                                                AsyncImage(
                                                    model = fileForPage(dup),
                                                    contentDescription = dup.title,
                                                    contentScale = ContentScale.Fit,
                                                    colorFilter = if (invertThumb) DarkModeLineArtFilter else null,
                                                    modifier = Modifier.fillMaxSize().padding(3.dp)
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = dup.title,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = colors.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = dup.category,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = colors.onSurfaceVariant
                                                )
                                            }
                                            IconButton(onClick = { onDeleteDuplicate(cluster.id, dup) }) {
                                                Icon(
                                                    imageVector = Icons.Outlined.DeleteOutline,
                                                    contentDescription = "Delete duplicate ${dup.title}",
                                                    tint = colors.error
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Full Library JSON Backup & Restore
                    SettingsCard(title = "Full Library Backup (JSON + PNG)") {
                        Text(
                            text = "Exports all $totalPages coloring page(s), tags, palettes, notes, User Gallery links, and embedded PNGs as base64 in a single portable JSON file (downloads Drive originals if connected).",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onExportBackupJson,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_export_backup_button")
                            ) {
                                Icon(Icons.Rounded.Backup, null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Export", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = onShareBackupJson,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, colors.outlineVariant),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_share_backup_button")
                            ) {
                                Icon(Icons.Rounded.Share, null, modifier = Modifier.size(18.dp), tint = colors.primary)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Share", color = colors.onSurface, maxLines = 1)
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = onRestoreBackupJson,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, colors.secondary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("settings_restore_backup_button")
                        ) {
                            Icon(Icons.Rounded.Restore, null, modifier = Modifier.size(18.dp), tint = colors.secondary)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.action_restore_backup), color = colors.secondary)
                        }
                    }

                    // Library Cleanup (Delete All Images, Keep PDFs)
                    SettingsCard(title = stringResource(R.string.section_library_cleanup)) {
                        Text(
                            text = stringResource(
                                R.string.delete_all_images_summary,
                                imagePageCount,
                                pdfPageCount
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = { showDeleteImagesConfirm = true },
                            enabled = imagePageCount > 0,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(
                                1.dp,
                                if (imagePageCount > 0) colors.error else colors.outlineVariant
                            ),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = colors.error,
                                disabledContentColor = colors.onSurfaceVariant.copy(alpha = 0.5f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("settings_delete_all_images_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.action_delete_all_images))
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }

    if (showDeleteImagesConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteImagesConfirm = false },
            containerColor = colors.surfaceContainerLowest,
            title = {
                Text(
                    text = stringResource(R.string.dialog_delete_images_title),
                    color = colors.onSurface
                )
            },
            text = {
                Text(
                    text = stringResource(
                        R.string.dialog_delete_images_body,
                        imagePageCount,
                        pdfPageCount
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteImagesConfirm = false
                        onDeleteAllImages()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.error,
                        contentColor = colors.onError
                    ),
                    modifier = Modifier.testTag("confirm_delete_all_images_button")
                ) {
                    Text(stringResource(R.string.action_delete_images_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteImagesConfirm = false }) {
                    Text(stringResource(R.string.action_cancel), color = colors.onSurface)
                }
            }
        )
    }
}

@Composable
private fun StorageStatColumn(label: String, value: String) {
    val colors = MaterialTheme.colorScheme
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            color = colors.onSurface
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = colors.onSurfaceVariant
        )
    }
}

@Composable
private fun SettingsCard(
    title: String,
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
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = colors.onSurface
            )
            Spacer(modifier = Modifier.height(10.dp))
            content()
        }
    }
}
