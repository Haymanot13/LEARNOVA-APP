package com.example.ui.screens

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.data.db.MaterialDownloadEntity
import com.example.data.material.DownloadStatus
import com.example.data.material.LearningMaterial
import com.example.data.material.MaterialFileValidator
import com.example.ui.viewmodel.MaterialsViewModel
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MaterialLibraryScreen(viewModel: MaterialsViewModel, onOpenModelManager: () -> Unit) {
    val materials by viewModel.materials.collectAsState()
    val downloads by viewModel.downloads.collectAsState()
    val states by viewModel.studentState.collectAsState()
    val libraryState by viewModel.libraryState.collectAsState()
    val message by viewModel.message.collectAsState()
    var selectedTab by remember { mutableIntStateOf(0) }
    var search by remember { mutableStateOf("") }
    var selectedDepartment by remember { mutableStateOf<String?>(null) }
    var selectedYear by remember { mutableStateOf<String?>(null) }
    var selectedSemester by remember { mutableStateOf<String?>(null) }
    var selectedCourse by remember { mutableStateOf<String?>(null) }
    var selectedMaterial by remember { mutableStateOf<LearningMaterial?>(null) }
    val context = LocalContext.current
    val downloadById = remember(downloads) { downloads.associateBy { it.materialId } }
    val stateById = remember(states) { states.associateBy { it.materialId } }

    Scaffold { insets ->
        Column(Modifier.fillMaxSize().padding(insets).padding(horizontal = 16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Learning Library", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text("Published university materials", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton(onClick = onOpenModelManager) { Text("AI models") }
                IconButton(onClick = viewModel::refresh) { Icon(Icons.Default.Refresh, contentDescription = "Refresh material library") }
            }
            if (!libraryState.isOnline) {
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.WifiOff, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                    Text(" Offline mode • cached materials and downloads remain available", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
                }
            } else if (libraryState.pendingSyncCount > 0) {
                Text("Sync pending changes…", modifier = Modifier.padding(vertical = 6.dp), style = MaterialTheme.typography.labelMedium)
            }
            TabRow(selectedTabIndex = selectedTab) {
                listOf("Browse", "My Downloads", "Favorites").forEachIndexed { index, label ->
                    Tab(selected = selectedTab == index, onClick = { selectedTab = index }, text = { Text(label) })
                }
            }
            Spacer(Modifier.height(10.dp))

            when (selectedTab) {
                1 -> MyDownloadsScreen(
                    materials = materials,
                    downloads = downloads,
                    storageBytes = downloads.filter { it.status == DownloadStatus.COMPLETE.name }.sumOf { it.bytesDownloaded },
                    onOpen = { material -> openDownloadedFile(context, material, downloadById[material.id], viewModel::showMessage) },
                    onCancel = viewModel::cancel,
                    onRetry = viewModel::retry,
                    onDelete = viewModel::deleteDownload,
                    search = search,
                    onSearch = { search = it }
                )
                else -> {
                    if (selectedTab == 2) {
                        Text("Your saved favorites", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(vertical = 6.dp))
                    }
                    OutlinedTextField(
                        value = search, onValueChange = { search = it },
                        modifier = Modifier.fillMaxWidth(), singleLine = true,
                        label = { Text("Search title, course or subject") }
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterDropdown("Department", selectedDepartment, materials.map { it.departmentName }.distinct().filter(String::isNotBlank)) { selectedDepartment = it }
                        FilterDropdown("Year", selectedYear, materials.map { it.academicYear }.distinct().filter(String::isNotBlank)) { selectedYear = it }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterDropdown("Semester", selectedSemester, materials.map { it.semester }.distinct().filter(String::isNotBlank)) { selectedSemester = it }
                        FilterDropdown("Course", selectedCourse, materials.map { it.courseName }.distinct().filter(String::isNotBlank)) { selectedCourse = it }
                    }
                    val filtered = materials.filter { material ->
                        val matchesQuery = search.isBlank() ||
                            material.title.contains(search, true) ||
                            material.courseName.contains(search, true) ||
                            material.courseId.contains(search, true) ||
                            material.departmentName.contains(search, true) ||
                            material.description.contains(search, true)
                        matchesQuery &&
                            (selectedDepartment == null || material.departmentName == selectedDepartment) &&
                            (selectedYear == null || material.academicYear == selectedYear) &&
                            (selectedSemester == null || material.semester == selectedSemester) &&
                            (selectedCourse == null || material.courseName == selectedCourse) &&
                            (selectedTab != 2 || stateById[material.id]?.isFavorite == true)
                    }
                    when {
                        libraryState.isLoading && materials.isEmpty() -> Column(
                            Modifier.fillMaxWidth().weight(1f).padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) { CircularProgressIndicator() }
                        filtered.isEmpty() && message != null -> EmptyLibraryState(message ?: "Material library is unavailable.", viewModel::refresh, Modifier.weight(1f))
                        filtered.isEmpty() -> EmptyLibraryState(
                            when {
                                !libraryState.isOnline && materials.isEmpty() -> "No cached material catalog is available offline. Connect once to load published materials."
                                selectedTab == 2 -> "You have no saved favorites yet."
                                else -> "No materials match these filters."
                            },
                            viewModel::refresh,
                            Modifier.weight(1f)
                        )
                        else -> LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f).fillMaxWidth()
                        ) {
                            items(filtered, key = { it.id }) { material ->
                                MaterialCard(
                                    material = material,
                                    download = downloadById[material.id],
                                    favorite = stateById[material.id]?.isFavorite == true,
                                    onClick = { selectedMaterial = material },
                                    onDownload = { viewModel.download(material) },
                                    onFavorite = { viewModel.setFavorite(material.id, stateById[material.id]?.isFavorite != true) }
                                )
                            }
                        }
                    }
                }
            }
            if (message != null) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val isStatusMessage = message?.contains("queued", ignoreCase = true) == true ||
                        message?.contains("removed from this device", ignoreCase = true) == true
                    Text(
                        message.orEmpty(),
                        modifier = Modifier.weight(1f),
                        color = if (isStatusMessage) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                    TextButton(onClick = viewModel::clearMessage) { Text("Dismiss") }
                }
            }
        }
    }

    selectedMaterial?.let { material ->
        val download = downloadById[material.id]
        val local = download?.takeIf { it.status == DownloadStatus.COMPLETE.name }?.localFilePath?.let(::File)?.takeIf(File::isFile)
        AlertDialog(
            onDismissRequest = { selectedMaterial = null },
            title = { Text(material.title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(material.description.ifBlank { "No description provided." })
                    Text("Course: " + material.courseName)
                    Text("Department: " + material.departmentName)
                    Text("Year: " + material.academicYear.ifBlank { "—" } + " • Semester: " + material.semester.ifBlank { "—" })
                    Text("File: " + material.fileName + " (" + material.fileType + ")")
                    Text("Size: " + formatBytes(material.fileSize) + " • Uploaded: " + formatDate(material.createdAt))
                    if (download?.status == DownloadStatus.DOWNLOADING.name) {
                        Text("Downloading " + (download.bytesDownloaded * 100 / download.totalBytes.coerceAtLeast(1)) + "%")
                    } else if (local != null) Text("Available offline on this device")
                }
            },
            confirmButton = {
                if (local != null) TextButton(onClick = { openDownloadedFile(context, material, download, viewModel::showMessage) }) {
                    Text("Open")
                } else TextButton(onClick = { viewModel.download(material) }) {
                    Text(if (download?.status == DownloadStatus.FAILED.name) "Retry download" else "Download")
                }
            },
            dismissButton = { TextButton(onClick = { selectedMaterial = null }) { Text("Close") } }
        )
    }
}

@Composable
private fun FilterDropdown(label: String, selected: String?, choices: List<String>, onSelect: (String?) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    androidx.compose.foundation.layout.Box {
        FilterChip(selected = selected != null, onClick = { expanded = true }, label = { Text(selected ?: label, maxLines = 1) })
        androidx.compose.material3.DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            androidx.compose.material3.DropdownMenuItem(text = { Text("All " + label) }, onClick = { onSelect(null); expanded = false })
            choices.forEach { value ->
                androidx.compose.material3.DropdownMenuItem(text = { Text(value) }, onClick = { onSelect(value); expanded = false })
            }
        }
    }
}

@Composable
private fun MaterialCard(
    material: LearningMaterial,
    download: MaterialDownloadEntity?,
    favorite: Boolean,
    onClick: () -> Unit,
    onDownload: () -> Unit,
    onFavorite: () -> Unit
) {
    Card(
        onClick = onClick, modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(material.title, modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold, maxLines = 2)
                IconButton(onClick = onFavorite) {
                    Icon(if (favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder, contentDescription = if (favorite) "Remove favorite" else "Add favorite", tint = MaterialTheme.colorScheme.primary)
                }
            }
            Text(material.courseName + " • " + material.departmentName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(material.fileType + " • " + formatBytes(material.fileSize) + " • " + formatDate(material.createdAt), style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                val status = download?.status
                Text(
                    when (status) {
                        DownloadStatus.COMPLETE.name -> "Available offline"
                        DownloadStatus.DOWNLOADING.name -> "Downloading " + (download.bytesDownloaded * 100 / download.totalBytes.coerceAtLeast(1)) + "%"
                        DownloadStatus.QUEUED.name -> "Waiting for network"
                        DownloadStatus.FAILED.name -> download.errorMessage ?: "Download failed"
                        DownloadStatus.CANCELED.name -> "Download canceled"
                        else -> "Online"
                    },
                    modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelMedium,
                    color = if (status == DownloadStatus.FAILED.name) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (status != DownloadStatus.COMPLETE.name && status != DownloadStatus.DOWNLOADING.name && status != DownloadStatus.QUEUED.name) {
                    TextButton(onClick = onDownload) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text(if (status == DownloadStatus.FAILED.name) " Retry" else " Download")
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyLibraryState(message: String, onRefresh: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth().padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextButton(onClick = onRefresh) { Text("Refresh") }
    }
}

private fun openDownloadedFile(
    context: Context,
    material: LearningMaterial,
    record: MaterialDownloadEntity?,
    onError: (String) -> Unit
) {
    val file = record?.localFilePath?.let(::File)
    if (record?.status != DownloadStatus.COMPLETE.name || file?.isFile != true) {
        onError("This material is not available on this device.")
        return
    }
    val mime = MaterialFileValidator.mimeType(material.fileName) ?: "application/octet-stream"
    try {
        val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        onError("No compatible document viewer is installed for this file type.")
    } catch (_: Exception) {
        onError("Could not open the downloaded file.")
    }
}

internal fun formatBytes(bytes: Long): String = when {
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> String.format(Locale.getDefault(), "%.1f KB", bytes / 1024.0)
    bytes < 1024L * 1024L * 1024L -> String.format(Locale.getDefault(), "%.1f MB", bytes / (1024.0 * 1024.0))
    else -> String.format(Locale.getDefault(), "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
}

internal fun formatDate(epochMillis: Long): String =
    if (epochMillis <= 0L) "Date unavailable"
    else SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(epochMillis))
