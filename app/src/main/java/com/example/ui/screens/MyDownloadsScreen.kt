package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.db.MaterialDownloadEntity
import com.example.data.material.DownloadStatus
import com.example.data.material.LearningMaterial

@Composable
fun MyDownloadsScreen(
    materials: List<LearningMaterial>,
    downloads: List<MaterialDownloadEntity>,
    storageBytes: Long,
    onOpen: (LearningMaterial) -> Unit,
    onCancel: (String) -> Unit,
    onRetry: (String) -> Unit,
    onDelete: (String) -> Unit,
    search: String,
    onSearch: (String) -> Unit
) {
    var deleting by remember { mutableStateOf<MaterialDownloadEntity?>(null) }
    val materialById = remember(materials) { materials.associateBy { it.id } }
    val visible = downloads.filter { row ->
        val material = materialById[row.materialId]
        search.isBlank() || material?.title?.contains(search, true) == true || material?.fileName?.contains(search, true) == true
    }

    Column {
        Text("Storage used: " + formatBytes(storageBytes), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        OutlinedTextField(
            value = search, onValueChange = onSearch,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            singleLine = true, label = { Text("Search downloads") }
        )
        Spacer(Modifier.height(8.dp))
        if (visible.isEmpty()) {
            Text(
                if (downloads.isEmpty()) "No materials downloaded yet." else "No downloaded materials match your search.",
                modifier = Modifier.fillMaxWidth().padding(28.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(visible, key = { it.ownerUid + ":" + it.materialId }) { row ->
                    val material = materialById[row.materialId]
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                    ) {
                        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(material?.title ?: material?.fileName ?: row.materialId, fontWeight = FontWeight.SemiBold)
                                Text(material?.fileName ?: "File name unavailable", style = MaterialTheme.typography.bodySmall)
                                Text((material?.fileType ?: "File") + " • " + formatBytes(row.bytesDownloaded), style = MaterialTheme.typography.labelSmall)
                                Text(
                                    when (row.status) {
                                        DownloadStatus.COMPLETE.name -> "Saved offline • " + (row.downloadedAt?.let(::formatDate) ?: "date unavailable")
                                        DownloadStatus.QUEUED.name -> "Waiting for a network connection"
                                        DownloadStatus.DOWNLOADING.name -> "Downloading " + (row.bytesDownloaded * 100 / row.totalBytes.coerceAtLeast(1)) + "%"
                                        DownloadStatus.CANCELED.name -> "Canceled • Retry available"
                                        else -> row.errorMessage ?: "Download failed • Retry available"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (row.status == DownloadStatus.FAILED.name) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (row.status == DownloadStatus.DOWNLOADING.name) {
                                    LinearProgressIndicator(
                                        progress = { row.bytesDownloaded.toFloat() / row.totalBytes.coerceAtLeast(1).toFloat() },
                                        modifier = Modifier.fillMaxWidth().padding(top = 5.dp)
                                    )
                                }
                            }
                            when (row.status) {
                                DownloadStatus.COMPLETE.name -> IconButton(onClick = { material?.let(onOpen) }) {
                                    Icon(Icons.Default.Download, contentDescription = "Open downloaded material")
                                }
                                DownloadStatus.DOWNLOADING.name, DownloadStatus.QUEUED.name -> IconButton(onClick = { onCancel(row.materialId) }) {
                                    Icon(Icons.Default.Stop, contentDescription = "Cancel download")
                                }
                                else -> IconButton(onClick = { onRetry(row.materialId) }) {
                                    Icon(Icons.Default.Refresh, contentDescription = "Retry download")
                                }
                            }
                            if (row.status == DownloadStatus.COMPLETE.name || row.status == DownloadStatus.FAILED.name || row.status == DownloadStatus.CANCELED.name) {
                                IconButton(onClick = { deleting = row }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete local copy")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    deleting?.let { row ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete downloaded copy?") },
            text = { Text("This removes the local file from this device only. The published cloud material will remain available.") },
            confirmButton = {
                TextButton(onClick = {
                    onDelete(row.materialId)
                    deleting = null
                }) { Text("Delete copy", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } }
        )
    }
}
