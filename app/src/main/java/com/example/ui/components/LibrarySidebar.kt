package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FilterNone
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.PendingActions
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.model.CategoryNode
import com.example.ui.model.LibraryFilter
import com.example.ui.model.LibraryStats

@Composable
fun LibrarySidebar(
    stats: LibraryStats,
    selectedFilter: LibraryFilter,
    selectedCategory: String?,
    selectedSubcategory: String?,
    categoryTree: List<CategoryNode>,
    onSelectFilter: (LibraryFilter) -> Unit,
    onSelectCategory: (String?, String?) -> Unit,
    onImportClick: () -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val expandedCats = remember { mutableStateMapOf<String, Boolean>() }
    val colors = MaterialTheme.colorScheme

    Column(
        modifier = modifier
            .fillMaxHeight()
            .width(300.dp)
            .background(colors.surfaceContainer)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        // Brand Header
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.primary),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Brush,
                    contentDescription = null,
                    tint = colors.onPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.onSurface
                )
                Text(
                    text = stringResource(R.string.brand_tagline),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Quick Stats Strip
        Surface(
            color = colors.surfaceContainerLowest,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, colors.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp, horizontal = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                SidebarStatCell("Pages", stats.total.toString(), colors.onSurface)
                SidebarStatCell("Gallery", stats.galleryCopies.toString(), colors.primary)
                SidebarStatCell("Favs", stats.favorites.toString(), colors.primary)
                SidebarStatCell("Done", stats.completed.toString(), colors.secondary)
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Button(
            onClick = onImportClick,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("sidebar_import_button"),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
        ) {
            Icon(
                imageVector = Icons.Rounded.FileUpload,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = stringResource(R.string.action_import_pdf_images))
        }

        Spacer(modifier = Modifier.height(18.dp))
        SidebarSectionHeader(stringResource(R.string.section_library))

        SidebarFilterRow(
            label = LibraryFilter.ALL.label,
            count = stats.total,
            selected = selectedFilter == LibraryFilter.ALL && selectedCategory == null,
            icon = if (selectedFilter == LibraryFilter.ALL) Icons.Rounded.Collections else Icons.Outlined.Collections,
            onClick = {
                onSelectCategory(null, null)
                onSelectFilter(LibraryFilter.ALL)
            },
            tag = "filter_all"
        )
        SidebarFilterRow(
            label = LibraryFilter.USER_GALLERY.label,
            count = stats.galleryCopies,
            selected = selectedFilter == LibraryFilter.USER_GALLERY,
            icon = Icons.Rounded.PhotoLibrary,
            onClick = { onSelectFilter(LibraryFilter.USER_GALLERY) },
            tag = "filter_gallery"
        )
        SidebarFilterRow(
            label = LibraryFilter.ORIGINALS.label,
            count = stats.originals,
            selected = selectedFilter == LibraryFilter.ORIGINALS,
            icon = Icons.Outlined.FilterNone,
            onClick = { onSelectFilter(LibraryFilter.ORIGINALS) },
            tag = "filter_originals"
        )
        SidebarFilterRow(
            label = LibraryFilter.FAVORITES.label,
            count = stats.favorites,
            selected = selectedFilter == LibraryFilter.FAVORITES,
            icon = if (selectedFilter == LibraryFilter.FAVORITES) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
            onClick = { onSelectFilter(LibraryFilter.FAVORITES) },
            tag = "filter_favorites"
        )
        SidebarFilterRow(
            label = LibraryFilter.NOT_STARTED.label,
            count = stats.notStarted,
            selected = selectedFilter == LibraryFilter.NOT_STARTED,
            icon = Icons.Outlined.RadioButtonUnchecked,
            onClick = { onSelectFilter(LibraryFilter.NOT_STARTED) },
            tag = "filter_not_started"
        )
        SidebarFilterRow(
            label = LibraryFilter.IN_PROGRESS.label,
            count = stats.inProgress,
            selected = selectedFilter == LibraryFilter.IN_PROGRESS,
            icon = Icons.Outlined.PendingActions,
            onClick = { onSelectFilter(LibraryFilter.IN_PROGRESS) },
            tag = "filter_in_progress"
        )
        SidebarFilterRow(
            label = LibraryFilter.COMPLETED.label,
            count = stats.completed,
            selected = selectedFilter == LibraryFilter.COMPLETED,
            icon = if (selectedFilter == LibraryFilter.COMPLETED) Icons.Rounded.TaskAlt else Icons.Outlined.TaskAlt,
            onClick = { onSelectFilter(LibraryFilter.COMPLETED) },
            tag = "filter_completed"
        )

        Spacer(modifier = Modifier.height(14.dp))
        SidebarSectionHeader(stringResource(R.string.section_difficulty))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                LibraryFilter.EASY,
                LibraryFilter.MEDIUM,
                LibraryFilter.INTRICATE
            ).forEach { diffFilter ->
                val isSelected = selectedFilter == diffFilter
                Surface(
                    onClick = { onSelectFilter(diffFilter) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) colors.primaryContainer else colors.surfaceContainerLowest,
                    border = BorderStroke(1.dp, if (isSelected) colors.primary else colors.outlineVariant),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("filter_${diffFilter.name.lowercase()}")
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
                        Text(
                            text = diffFilter.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isSelected) colors.primary else colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        if (categoryTree.isNotEmpty()) {
            Spacer(modifier = Modifier.height(18.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SidebarSectionHeader(stringResource(R.string.section_categories))
                if (selectedCategory != null) {
                    Text(
                        text = "Clear",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onSelectCategory(null, null) }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }
            }

            categoryTree.forEach { node ->
                val isCatSelected = selectedCategory == node.name && selectedSubcategory == null
                val hasSubs = node.subcategories.isNotEmpty()
                val isExpanded = expandedCats[node.name] ?: (selectedCategory == node.name)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isCatSelected) colors.primaryContainer else Color.Transparent)
                        .clickable { onSelectCategory(node.name, null) }
                        .padding(start = 10.dp, end = if (hasSubs) 0.dp else 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (isCatSelected) Icons.Rounded.Folder else Icons.Outlined.FolderOpen,
                        contentDescription = null,
                        tint = if (isCatSelected) colors.primary else colors.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = node.name,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (isCatSelected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (isCatSelected) colors.primary else colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = node.count.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant
                    )
                    if (hasSubs) {
                        IconButton(
                            onClick = { expandedCats[node.name] = !isExpanded }
                        ) {
                            Icon(
                                imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = if (isExpanded) "Collapse ${node.name}" else "Expand ${node.name}",
                                tint = colors.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                AnimatedVisibility(visible = hasSubs && isExpanded) {
                    Column(modifier = Modifier.padding(start = 26.dp)) {
                        node.subcategories.forEach { sub ->
                            val isSubSelected = selectedCategory == node.name && selectedSubcategory == sub.name
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isSubSelected) colors.primaryContainer else Color.Transparent)
                                    .clickable { onSelectCategory(node.name, sub.name) }
                                    .padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(if (isSubSelected) colors.primary else colors.outlineVariant)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = sub.name,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = if (isSubSelected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (isSubSelected) colors.primary else colors.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = sub.count.toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        HorizontalDivider(color = colors.outlineVariant)
        Spacer(modifier = Modifier.height(10.dp))
        SidebarSectionHeader(stringResource(R.string.section_studio_tools))

        SidebarFilterRow(
            label = stringResource(R.string.action_settings),
            count = null,
            selected = false,
            icon = Icons.Outlined.Settings,
            onClick = onSettingsClick,
            tag = "sidebar_settings"
        )
    }
}

@Composable
private fun SidebarSectionHeader(title: String) {
    Text(
        text = title.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
    )
}

@Composable
private fun SidebarStatCell(label: String, value: String, valueColor: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = valueColor
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SidebarFilterRow(
    label: String,
    count: Int?,
    selected: Boolean,
    icon: ImageVector,
    onClick: () -> Unit,
    tag: String
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) colors.primaryContainer else Color.Transparent)
            .clickable(onClick = onClick)
            .testTag(tag)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) colors.primary else colors.onSurfaceVariant,
            modifier = Modifier.size(19.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) colors.primary else colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (count != null) {
            Surface(
                shape = RoundedCornerShape(50.dp),
                color = if (selected) colors.surfaceContainerLowest else Color.Transparent
            ) {
                Text(
                    text = count.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) colors.primary else colors.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                )
            }
        }
    }
}
