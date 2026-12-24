package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.PendingActions
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.ColoringPage
import com.example.data.PageStatus
import com.example.ui.theme.CheckerDarkDark
import com.example.ui.theme.CheckerDarkLight
import com.example.ui.theme.CheckerLightDark
import com.example.ui.theme.CheckerLightLight
import com.example.ui.theme.DarkModeLineArtFilter
import com.example.ui.theme.LocalIsDarkMode
import java.io.File

@Composable
fun PageCard(
    page: ColoringPage,
    imageFile: File,
    selectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val isDarkMode = LocalIsDarkMode.current
    // Invert white-background line-art previews to dark bg + warm white lines in Dark Mode.
    // Colored User Gallery copies keep their true original colors.
    val applyDarkInvert = isDarkMode && !page.isUserGalleryCopy

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("page_card_${page.id}"),
        shape = RoundedCornerShape(18.dp),
        color = colors.surfaceContainerLowest,
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) colors.primary else colors.outlineVariant
        ),
        shadowElevation = if (isSelected) 2.dp else 0.dp
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.86f)
                    .padding(10.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (applyDarkInvert) colors.background else Color.White)
            ) {
                AsyncImage(
                    model = imageFile,
                    contentDescription = stringResource(R.string.cd_page_preview) + ": ${page.title}",
                    contentScale = ContentScale.Fit,
                    colorFilter = if (applyDarkInvert) DarkModeLineArtFilter else null,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(6.dp)
                )

                // Top-left status badges
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (page.isUserGalleryCopy) {
                        MiniBadge(text = "Copy", bg = colors.primaryContainer, fg = colors.primary)
                    }
                    if (page.isTransparentPng) {
                        MiniBadge(text = "PNG", bg = colors.secondaryContainer, fg = colors.secondary)
                    }
                }

                // Bottom-right subtle cloud badge when original is offloaded
                if (page.isOriginalOffloaded) {
                    Surface(
                        color = colors.surfaceContainer.copy(alpha = 0.92f),
                        shape = RoundedCornerShape(50.dp),
                        border = BorderStroke(1.dp, colors.outlineVariant),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CloudDone,
                                contentDescription = "Original stored in Google Drive",
                                tint = colors.primary,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = "Drive",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onSurfaceVariant
                            )
                        }
                    }
                }

                // Top-right selection checkbox or favorite toggle (full 48dp touch target)
                if (selectionMode) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp)
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(colors.surfaceContainerLowest.copy(alpha = 0.92f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                            contentDescription = if (isSelected) "Selected" else "Not selected",
                            tint = if (isSelected) colors.primary else colors.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                } else {
                    IconButton(
                        onClick = onToggleFavorite,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .testTag("fav_button_${page.id}")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(colors.surfaceContainerLowest.copy(alpha = 0.92f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (page.isFavorite) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                                contentDescription = if (page.isFavorite) {
                                    stringResource(R.string.action_unfavorite)
                                } else {
                                    stringResource(R.string.action_favorite)
                                },
                                tint = if (page.isFavorite) colors.primary else colors.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                when (page.effectiveStatus) {
                    PageStatus.NOT_STARTED -> Unit
                    PageStatus.IN_PROGRESS -> {
                        Surface(
                            color = colors.tertiaryContainer,
                            shape = RoundedCornerShape(50.dp),
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PendingActions,
                                    contentDescription = null,
                                    tint = colors.tertiary,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = "In Progress",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.tertiary
                                )
                            }
                        }
                    }
                    PageStatus.COMPLETED -> {
                        Surface(
                            color = colors.secondary,
                            shape = RoundedCornerShape(50.dp),
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.TaskAlt,
                                    contentDescription = null,
                                    tint = colors.onSecondary,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = "Done",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.onSecondary
                                )
                            }
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
            ) {
                Text(
                    text = page.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = buildString {
                            append(page.category.ifBlank { "Uncategorized" })
                            if (page.subcategory.isNotBlank()) append(" · ${page.subcategory}")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    val (diffBg, diffFg) = when {
                        page.difficulty.equals("Easy", true) -> colors.secondaryContainer to colors.secondary
                        page.difficulty.equals("Intricate", true) -> colors.primaryContainer to colors.primary
                        else -> colors.tertiaryContainer to colors.tertiary
                    }
                    MiniBadge(text = page.difficulty, bg = diffBg, fg = diffFg)
                }

            }
        }
    }
}

@Composable
fun MiniBadge(text: String, bg: Color, fg: Color) {
    Surface(color = bg, shape = RoundedCornerShape(6.dp)) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            maxLines = 1
        )
    }
}

@Composable
fun TransparencyCheckerboard(
    modifier: Modifier = Modifier,
    cellSize: Dp = 12.dp
) {
    val isDark = LocalIsDarkMode.current
    val lightCell = if (isDark) CheckerLightDark else CheckerLightLight
    val darkCell = if (isDark) CheckerDarkDark else CheckerDarkLight
    Canvas(modifier = modifier) {
        val cellPx = cellSize.toPx()
        val cols = (size.width / cellPx).toInt() + 1
        val rows = (size.height / cellPx).toInt() + 1
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                drawRect(
                    color = if ((r + c) % 2 == 0) lightCell else darkCell,
                    topLeft = Offset(c * cellPx, r * cellPx),
                    size = Size(cellPx, cellPx)
                )
            }
        }
    }
}

fun parseHexColor(hex: String): Color {
    return runCatching {
        Color(android.graphics.Color.parseColor(hex))
    }.getOrDefault(Color(0xFFC45B44))
}
