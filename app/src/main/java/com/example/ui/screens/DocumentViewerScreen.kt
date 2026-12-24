package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.example.data.material.MaterialFileValidator
import com.example.model.Document
import com.example.model.DocumentChunk
import com.example.ui.components.ConfirmationDialog
import com.example.ui.components.LearnovaButton
import com.example.ui.components.LearnovaCard
import com.example.ui.components.LearnovaEmptyState
import java.io.File

@Composable
fun DocumentViewerScreen(
    slideNumber: Int = 1,
    documents: List<Document> = emptyList(),
    onGetDocumentChunks: suspend (String) -> List<DocumentChunk> = { emptyList() },
    onBack: () -> Unit,
    onExplainWithAI: (Document) -> Unit = {},
    onCreateQuiz: () -> Unit = {},
    onImportDocumentUri: (Uri) -> Unit = {},
    onImportDocumentUris: (List<Uri>) -> Unit = { uris -> uris.forEach(onImportDocumentUri) },
    onImportDocumentUrisWithChapter: (List<Uri>, Int) -> Unit = { uris, _ -> onImportDocumentUris(uris) },
    onDeleteDocument: (String) -> Unit = {},
    onGenerateSummary: (Document) -> Unit = {},
    onToggleBookmark: (String, Boolean) -> Unit = { _, _ -> },
    isImporting: Boolean = false,
    importProgressText: String? = null
) {
    val context = LocalContext.current
    var selectedDocToPreview by remember { mutableStateOf<Document?>(null) }
    var docToDelete by remember { mutableStateOf<Document?>(null) }
    var showBookmarkedOnly by remember { mutableStateOf(false) }

    var showUploadChapterDialog by remember { mutableStateOf(false) }
    var targetChapterInput by remember { mutableStateOf("${documents.size + 1}") }

    var previewChunks by remember { mutableStateOf<List<DocumentChunk>>(emptyList()) }
    var isLoadingChunks by remember { mutableStateOf(false) }
    var selectedPageIndex by remember { mutableIntStateOf(0) }
    var chunkError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(selectedDocToPreview) {
        val doc = selectedDocToPreview
        if (doc != null) {
            isLoadingChunks = true
            chunkError = null
            previewChunks = emptyList()
            selectedPageIndex = 0
            val chunks = onGetDocumentChunks(doc.id)
            isLoadingChunks = false
            if (chunks.isEmpty()) {
                chunkError = "No extracted text found for '${doc.fileName}'. Tap Retry to re-index."
            } else {
                previewChunks = chunks
            }
        }
    }

    val multiFilePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            uris.forEach { uri ->
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }
            }
            val chapterNum = targetChapterInput.toIntOrNull() ?: 1
            onImportDocumentUrisWithChapter(uris, chapterNum)
            Toast.makeText(context, "Processing ${uris.size} learning material(s) for Chapter $chapterNum...", Toast.LENGTH_SHORT).show()
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
        ) {
            // Top Header Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to Courses",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Column {
                        Text(
                            text = "COURSE MATERIALS",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            letterSpacing = 0.5.sp
                        )
                        Text(
                            text = "Chapter Files & AI Index",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }

                LearnovaButton(
                    text = "Upload Materials",
                    onClick = {
                        targetChapterInput = "${documents.size + 1}"
                        showUploadChapterDialog = true
                    },
                    icon = Icons.Default.UploadFile,
                    modifier = Modifier.height(40.dp)
                )
            }

            if (isImporting || !importProgressText.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = importProgressText ?: "Importing course materials...",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (documents.isEmpty()) {
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    LearnovaEmptyState(
                        title = "No Learning Materials Yet",
                        description = "Upload your chapter files (PDF, DOCX, PPTX, TXT, Excel, Images, ZIP). Select one or multiple files at once.",
                        actionText = "+ Upload Materials",
                        onAction = {
                            targetChapterInput = "1"
                            showUploadChapterDialog = true
                        }
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = !showBookmarkedOnly,
                        onClick = { showBookmarkedOnly = false },
                        label = { Text("All (${documents.size})") }
                    )
                    FilterChip(
                        selected = showBookmarkedOnly,
                        onClick = { showBookmarkedOnly = true },
                        label = { Text("Bookmarked (${documents.count { it.isBookmarked }})") }
                    )
                }

                val displayedDocuments = if (showBookmarkedOnly) documents.filter { it.isBookmarked } else documents

                if (displayedDocuments.isEmpty() && showBookmarkedOnly) {
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        LearnovaEmptyState(
                            title = "No Bookmarked Documents",
                            description = "Click the bookmark icon on any chapter material to add it to your saved bookmarks.",
                            actionText = "Show All Documents",
                            onAction = { showBookmarkedOnly = false }
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(displayedDocuments, key = { it.id }) { doc ->
                            val fileIcon = getFileIcon(doc.fileType)
                            LearnovaCard(
                                modifier = Modifier.fillMaxWidth(),
                                onClick = { selectedDocToPreview = doc }
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                            Box(
                                                modifier = Modifier
                                                    .size(40.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = fileIcon,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Column {
                                                Text(
                                                    text = doc.title,
                                                    fontSize = 15.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                Spacer(modifier = Modifier.height(2.dp))
                                                Text(
                                                    text = "Chapter ${doc.chapterNumber} • ${doc.fileName} • ${doc.fileType} • ${doc.fileSizeFormatted}",
                                                    fontSize = 11.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }

                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            IconButton(
                                                onClick = { onToggleBookmark(doc.id, !doc.isBookmarked) },
                                                modifier = Modifier.size(36.dp)
                                            ) {
                                                Icon(
                                                    imageVector = if (doc.isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                                    contentDescription = if (doc.isBookmarked) "Remove Bookmark" else "Bookmark Material",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                            IconButton(
                                                onClick = { docToDelete = doc },
                                                modifier = Modifier.size(36.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Delete,
                                                    contentDescription = "Delete Material",
                                                    tint = MaterialTheme.colorScheme.error,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }

                                Spacer(modifier = Modifier.height(10.dp))

                                Text(
                                    text = doc.excerpt.ifBlank { "Indexed course material ready for AI RAG retrieval." },
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2
                                )

                                Spacer(modifier = Modifier.height(12.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (doc.localFilePath.isNotBlank() && File(doc.localFilePath).exists()) {
                                        OutlinedButton(
                                            onClick = { openOriginalFile(context, doc) },
                                            modifier = Modifier.height(34.dp),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Open File", fontSize = 11.sp)
                                        }
                                        Spacer(modifier = Modifier.width(6.dp))
                                    }
                                    LearnovaButton(
                                        text = "Summary",
                                        onClick = { onGenerateSummary(doc) },
                                        isSecondary = true,
                                        modifier = Modifier.height(34.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    LearnovaButton(
                                        text = "Quiz",
                                        onClick = onCreateQuiz,
                                        isSecondary = true,
                                        modifier = Modifier.height(34.dp),
                                        icon = Icons.Default.Quiz
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    LearnovaButton(
                                        text = "Ask AI",
                                        onClick = { onExplainWithAI(doc) },
                                        modifier = Modifier.height(34.dp),
                                        icon = Icons.Default.AutoAwesome
                                    )
                                }
                            }
                        }
                    }
                }
            }

    // Upload Chapter Dialog
    if (showUploadChapterDialog) {
        AlertDialog(
            onDismissRequest = { showUploadChapterDialog = false },
            title = { Text("Upload Chapter Materials", fontSize = 18.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = "Specify the chapter number for these uploaded files (e.g. 1, 2, 3...):",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = targetChapterInput,
                        onValueChange = { targetChapterInput = it },
                        label = { Text("Chapter Number") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showUploadChapterDialog = false
                        multiFilePickerLauncher.launch(arrayOf("*/*"))
                    }
                ) {
                    Text("Select Files")
                }
            },
            dismissButton = {
                TextButton(onClick = { showUploadChapterDialog = false }) { Text("Cancel") }
            }
        )
    }

    // Integrated LEARNOVA Document Reader Dialog
    selectedDocToPreview?.let { doc ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { selectedDocToPreview = null },
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(imageVector = getFileIcon(doc.fileType), contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(text = doc.title, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            Text(
                                text = "Chapter ${doc.chapterNumber} • ${doc.fileType} • ${doc.fileName} • ${doc.fileSizeFormatted}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(onClick = { selectedDocToPreview = null }) {
                        Icon(Icons.Default.Close, contentDescription = "Close Reader")
                    }
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(380.dp)
                ) {
                    if (isLoadingChunks) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator()
                                Spacer(modifier = Modifier.height(8.dp))
                                Text("Loading document content...", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    } else if (chunkError != null || previewChunks.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = chunkError ?: "Document content unavailable.",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "Excerpt: ${doc.excerpt}",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            OutlinedButton(
                                onClick = {
                                    selectedDocToPreview = doc.copy()
                                }
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Retry Reading Document")
                            }
                        }
                    } else {
                        val totalPages = previewChunks.size
                        val safeIndex = selectedPageIndex.coerceIn(0, totalPages - 1)
                        val currentChunk = previewChunks[safeIndex]

                        // Page / Slide Navigation Bar
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { if (selectedPageIndex > 0) selectedPageIndex-- },
                                enabled = selectedPageIndex > 0
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Previous Page")
                            }

                            Text(
                                text = if (doc.fileType in listOf("PPT", "PPTX", "ODP")) "Slide ${safeIndex + 1} of $totalPages" else "Page ${safeIndex + 1} of $totalPages",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )

                            IconButton(
                                onClick = { if (selectedPageIndex < totalPages - 1) selectedPageIndex++ },
                                enabled = selectedPageIndex < totalPages - 1
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Next Page")
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // Scrollable Content Viewport
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                                .padding(12.dp)
                                .verticalScroll(rememberScrollState())
                        ) {
                            Column {
                                if (currentChunk.heading.isNotBlank()) {
                                    Text(
                                        text = currentChunk.heading,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                }
                                Text(
                                    text = currentChunk.text,
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row {
                        if (doc.localFilePath.isNotBlank() && File(doc.localFilePath).exists()) {
                            TextButton(onClick = { openOriginalFile(context, doc) }) {
                                Text("Open File")
                            }
                        }
                        TextButton(onClick = {
                            onExplainWithAI(doc)
                            selectedDocToPreview = null
                        }) {
                            Text("Ask AI")
                        }
                    }
                    TextButton(onClick = { selectedDocToPreview = null }) {
                        Text("Close Reader")
                    }
                }
            }
        )
    }

    // Delete Confirmation Dialog
    docToDelete?.let { doc ->
        ConfirmationDialog(
            title = "Delete Course Material?",
            text = "Are you sure you want to delete '${doc.title}'? This will remove the file and its AI vector index.",
            confirmText = "Delete",
            onConfirm = {
                onDeleteDocument(doc.id)
                docToDelete = null
            },
            onDismiss = { docToDelete = null }
        )
    }
}
}
}
}

private fun openOriginalFile(context: Context, doc: Document) {
    if (doc.localFilePath.isNotBlank()) {
        val file = File(doc.localFilePath)
        if (file.exists()) {
            try {
                val mime = MaterialFileValidator.mimeType(doc.fileName) ?: "application/octet-stream"
                val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
                val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                context.startActivity(intent)
                return
            } catch (e: Exception) {
                Toast.makeText(context, "Could not open external viewer: ${e.message}", Toast.LENGTH_SHORT).show()
                return
            }
        }
    }
    Toast.makeText(context, "Local file is not available on this device.", Toast.LENGTH_SHORT).show()
}

private fun getFileIcon(fileType: String): ImageVector {
    return when (fileType.uppercase()) {
        "PDF" -> Icons.Default.PictureAsPdf
        "PPT", "PPTX", "ODP" -> Icons.Default.Slideshow
        "DOC", "DOCX", "RTF", "ODT", "TXT", "MD" -> Icons.Default.Description
        "XLS", "XLSX", "CSV", "ODS" -> Icons.Default.TableChart
        "JPG", "JPEG", "PNG", "WEBP" -> Icons.Default.Image
        else -> Icons.Default.Folder
    }
}
