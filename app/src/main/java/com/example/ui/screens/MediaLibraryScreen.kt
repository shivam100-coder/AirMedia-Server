package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.PermMedia
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import android.net.Uri
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.MediaCategory
import com.example.model.MediaItem
import com.example.model.PermissionState
import com.example.ui.AirMediaUiState
import com.example.ui.FormatUtils
import com.example.ui.components.MetricTile
import com.example.ui.components.SectionHeader
import com.example.ui.theme.CyanBright
import com.example.ui.theme.CyanDeep
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.OnCyan

@Composable
fun MediaLibraryScreen(
    uiState: AirMediaUiState,
    onSelectCategory: (MediaCategory?) -> Unit,
    onRefresh: () -> Unit,
    onRequestPermissions: () -> Unit,
    onAddDocumentFolder: () -> Unit,
    onRemoveDocumentFolder: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 620.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                SectionHeader(
                    title = "Media Library",
                    subtitle = "Indexed directly from Android MediaStore",
                    trailing = {
                        IconButton(
                            onClick = onRefresh,
                            modifier = Modifier.testTag("refresh_media_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = "Refresh media library",
                                tint = CyanPrimary
                            )
                        }
                    }
                )
            }

            item {
                DocumentFoldersCard(
                    folderUris = uiState.config.documentFolderUris,
                    docCount = uiState.mediaStats.documentCount,
                    onAddFolder = onAddDocumentFolder,
                    onRemoveFolder = onRemoveDocumentFolder
                )
            }

            if (uiState.permissionState == PermissionState.DENIED && uiState.config.documentFolderUris.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = ObsidianSurface,
                        border = BorderStroke(1.dp, ObsidianBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PermMedia,
                                contentDescription = null,
                                tint = CyanPrimary,
                                modifier = Modifier.size(44.dp)
                            )
                            Text(
                                text = "Allow Media Access",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Grant Photos, Videos, and Audio permission to preview your library counts, or add a Documents folder above to share PDFs and files.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = onRequestPermissions,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CyanPrimary,
                                    contentColor = OnCyan
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("media_tab_grant_button")
                            ) {
                                Text("Grant Access")
                            }
                        }
                    }
                }
            } else {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            MetricTile(
                                label = "Videos",
                                value = uiState.mediaStats.videoCount.toString(),
                                icon = Icons.Outlined.Movie,
                                modifier = Modifier.weight(1f)
                            )
                            MetricTile(
                                label = "Photos",
                                value = uiState.mediaStats.imageCount.toString(),
                                icon = Icons.Outlined.Image,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            MetricTile(
                                label = "Music",
                                value = uiState.mediaStats.audioCount.toString(),
                                icon = Icons.Outlined.AudioFile,
                                modifier = Modifier.weight(1f)
                            )
                            MetricTile(
                                label = "Docs",
                                value = uiState.mediaStats.documentCount.toString(),
                                icon = Icons.Outlined.Description,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                item {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(vertical = 2.dp)
                    ) {
                        item {
                            CategoryChip(
                                label = "All (${uiState.mediaStats.totalCount})",
                                selected = uiState.selectedMediaCategory == null,
                                onClick = { onSelectCategory(null) },
                                tag = "filter_all"
                            )
                        }
                        item {
                            CategoryChip(
                                label = "Videos",
                                selected = uiState.selectedMediaCategory == MediaCategory.VIDEO,
                                onClick = { onSelectCategory(MediaCategory.VIDEO) },
                                tag = "filter_video"
                            )
                        }
                        item {
                            CategoryChip(
                                label = "Photos",
                                selected = uiState.selectedMediaCategory == MediaCategory.IMAGE,
                                onClick = { onSelectCategory(MediaCategory.IMAGE) },
                                tag = "filter_image"
                            )
                        }
                        item {
                            CategoryChip(
                                label = "Music",
                                selected = uiState.selectedMediaCategory == MediaCategory.AUDIO,
                                onClick = { onSelectCategory(MediaCategory.AUDIO) },
                                tag = "filter_audio"
                            )
                        }
                        item {
                            CategoryChip(
                                label = "Docs (${uiState.mediaStats.documentCount})",
                                selected = uiState.selectedMediaCategory == MediaCategory.DOCUMENT,
                                onClick = { onSelectCategory(MediaCategory.DOCUMENT) },
                                tag = "filter_document"
                            )
                        }
                    }
                }

                if (uiState.isLoadingMedia) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 36.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = CyanPrimary)
                        }
                    }
                } else if (uiState.mediaPreviewItems.isEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = ObsidianSurface,
                            border = BorderStroke(1.dp, ObsidianBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.FolderOpen,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(36.dp)
                                )
                                Text(
                                    text = "No matching media found",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Add videos, photos, or music to your phone and tap refresh.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    item {
                        Text(
                            text = "Showing latest ${uiState.mediaPreviewItems.size} item(s). Open the laptop web player for full browsing, search, and streaming.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    items(uiState.mediaPreviewItems, key = { "${it.category}_${it.id}" }) { item ->
                        MediaPreviewRow(item = item)
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun CategoryChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, maxLines = 1, softWrap = false) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = CyanDeep,
            selectedLabelColor = CyanBright,
            containerColor = ObsidianSurface,
            labelColor = MaterialTheme.colorScheme.onSurfaceVariant
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = ObsidianBorder,
            selectedBorderColor = CyanPrimary.copy(alpha = 0.6f)
        ),
        modifier = Modifier
            .height(48.dp)
            .testTag(tag)
    )
}

@Composable
private fun DocumentFoldersCard(
    folderUris: Set<String>,
    docCount: Int,
    onAddFolder: () -> Unit,
    onRemoveFolder: (String) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.dp, ObsidianBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Documents & PDFs",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (folderUris.isEmpty()) {
                            "Pick Download or Documents folder to share PDFs, DOCX, XLSX, TXT, ZIP & more"
                        } else {
                            "${folderUris.size} folder(s) selected • $docCount file(s) indexed"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            OutlinedButton(
                onClick = onAddFolder,
                border = BorderStroke(1.dp, CyanPrimary.copy(alpha = 0.55f)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("add_document_folder_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.CreateNewFolder,
                    contentDescription = null,
                    tint = CyanPrimary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.size(8.dp))
                Text(
                    text = if (folderUris.isEmpty()) "Select Documents Folder" else "Add Another Folder",
                    color = CyanBright
                )
            }

            if (folderUris.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    folderUris.sorted().forEach { uriStr ->
                        val label = friendlyFolderLabel(uriStr)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = ObsidianSurfaceHigh,
                            border = BorderStroke(1.dp, ObsidianBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.FolderOpen,
                                    contentDescription = null,
                                    tint = CyanPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { onRemoveFolder(uriStr) },
                                    modifier = Modifier.testTag("remove_doc_folder_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = "Remove $label",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun friendlyFolderLabel(uriStr: String): String {
    return try {
        val decoded = Uri.decode(uriStr)
        val afterTree = decoded.substringAfter("/tree/", decoded)
        afterTree.substringAfterLast(':').ifBlank { afterTree }.trimEnd('/')
    } catch (_: Exception) {
        "Selected Folder"
    }
}

@Composable
private fun MediaPreviewRow(item: MediaItem) {
    val icon = when (item.category) {
        MediaCategory.VIDEO -> Icons.Outlined.Movie
        MediaCategory.IMAGE -> Icons.Outlined.Image
        MediaCategory.AUDIO -> Icons.Outlined.AudioFile
        MediaCategory.DOCUMENT -> Icons.Outlined.Description
    }
    val metaLine = buildString {
        if (item.category == MediaCategory.DOCUMENT) {
            append(item.extension?.uppercase() ?: "DOC")
        } else {
            append(item.category.apiValue.uppercase())
        }
        append(" • ")
        append(FormatUtils.formatBytes(item.sizeBytes))
        if (item.durationMs > 0L) {
            append(" • ")
            append(FormatUtils.formatDuration(item.durationMs))
        } else if (item.width > 0 && item.height > 0) {
            append(" • ${item.width}×${item.height}")
        }
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.dp, ObsidianBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(ObsidianSurfaceHigh),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = CyanPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = metaLine,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
