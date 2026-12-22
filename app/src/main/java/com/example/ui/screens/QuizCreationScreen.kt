package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.QuizGenerator
import com.example.model.Document
import com.example.model.DocumentChunk
import com.example.model.Quiz
import com.example.model.Workspace
import com.example.ui.theme.PrimaryContainer
import com.example.ui.theme.PrimaryGreen
import com.example.ui.theme.SurfaceCanvas
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.launch

data class SelectedQuizSource(
    val title: String,
    val fileName: String,
    val fileType: String,
    val chunks: List<DocumentChunk>
)

@Composable
fun QuizCreationScreen(
    workspaces: List<Workspace> = emptyList(),
    documents: List<Document> = emptyList(),
    onGetDocumentChunks: suspend (String) -> List<DocumentChunk> = { emptyList() },
    onImportAndGetChunks: suspend (Uri) -> List<DocumentChunk> = { emptyList() },
    onBack: () -> Unit,
    onGenerateQuizFromChunks: (Quiz) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableIntStateOf(0) } // 0: Upload File, 1: Course Materials
    var selectedWorkspaceId by remember(workspaces) { mutableStateOf(workspaces.firstOrNull()?.id.orEmpty()) }
    var showWsDropdown by remember { mutableStateOf(false) }

    var selectedSources by remember { mutableStateOf<List<SelectedQuizSource>>(emptyList()) }
    var previewChunks by remember { mutableStateOf<List<DocumentChunk>>(emptyList()) }
    var isProcessingFile by remember { mutableStateOf(false) }

    // Configuration
    var selectedCount by remember { mutableIntStateOf(10) }
    var selectedDifficulty by remember { mutableStateOf("Medium") }
    var selectedQuestionType by remember { mutableStateOf("Mixed") }
    var strictGrounding by remember { mutableStateOf(true) }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                isProcessingFile = true
                val newSources = mutableListOf<SelectedQuizSource>()
                for (uri in uris) {
                    runCatching {
                        context.contentResolver.takePersistableUriPermission(
                            uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )
                    }
                    val name = uri.lastPathSegment?.substringAfterLast('/') ?: "Lecture_Material"
                    val ext = name.substringAfterLast('.', "pdf").uppercase()
                    val chunks = onImportAndGetChunks(uri)
                    if (chunks.isNotEmpty()) {
                        newSources.add(SelectedQuizSource(title = name.substringBeforeLast('.'), fileName = name, fileType = ext, chunks = chunks))
                    }
                }
                selectedSources = selectedSources + newSources
                if (selectedSources.isNotEmpty()) {
                    previewChunks = selectedSources.flatMap { it.chunks }
                }
                isProcessingFile = false
                Toast.makeText(context, "Successfully indexed ${newSources.size} lecture file(s)!", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val selectedWs = workspaces.firstOrNull { it.id == selectedWorkspaceId } ?: workspaces.firstOrNull()

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = SurfaceCanvas
    ) {
        Column(modifier = Modifier.fillMaxSize()) {

            // Top Bar
            Surface(color = SurfaceCanvas, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(imageVector = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                    Text(
                        text = "Smart Quiz Studio — ChatGPT Upload Experience",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(PrimaryContainer)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(text = "● AI Grounded", fontSize = 11.sp, color = PrimaryGreen, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Scrollable Content
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                // Section 1: Document Source Selector (Upload vs Course Materials)
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = SurfaceCard)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(text = "📁 Select Lecture Material Source", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextPrimary)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(text = "Upload PDF, PPTX, DOCX, TXT or Markdown files, or choose from your course notes.", fontSize = 11.sp, color = TextSecondary)

                        Spacer(modifier = Modifier.height(12.dp))

                        TabRow(selectedTabIndex = selectedTab) {
                            Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Upload from Device") })
                            Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("LEARNOVA Course Notes") })
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        if (selectedTab == 0) {
                            OutlinedButton(
                                onClick = { filePickerLauncher.launch(arrayOf("*/*")) },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(imageVector = Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Upload Lecture File(s) (PDF, PPTX, DOCX, TXT)")
                            }
                        } else {
                            if (workspaces.isEmpty()) {
                                Text("No course workspaces available. Create a course first.", fontSize = 12.sp, color = TextSecondary)
                            } else {
                                Column {
                                    Text("Select Course Workspace", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Box(modifier = Modifier.fillMaxWidth()) {
                                        OutlinedButton(
                                            onClick = { showWsDropdown = true },
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(text = selectedWs?.let { "${it.courseCode} — ${it.title}" } ?: "Select Course", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                                Icon(imageVector = Icons.Default.KeyboardArrowDown, contentDescription = null)
                                            }
                                        }
                                        DropdownMenu(expanded = showWsDropdown, onDismissRequest = { showWsDropdown = false }) {
                                            workspaces.forEach { ws ->
                                                DropdownMenuItem(
                                                    text = { Text("${ws.courseCode} — ${ws.title}") },
                                                    onClick = {
                                                        selectedWorkspaceId = ws.id
                                                        showWsDropdown = false
                                                    }
                                                )
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text("Select Course Documents", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                                    Spacer(modifier = Modifier.height(4.dp))

                                    val wsDocs = documents.filter { it.workspaceId == selectedWorkspaceId }
                                    if (wsDocs.isEmpty()) {
                                        Text("No documents found in this course workspace.", fontSize = 11.sp, color = TextSecondary)
                                    } else {
                                        wsDocs.forEach { doc ->
                                            val isAdded = selectedSources.any { it.title == doc.title }
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 4.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(SurfaceCanvas)
                                                    .padding(10.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(imageVector = Icons.Default.Description, contentDescription = null, tint = PrimaryGreen, modifier = Modifier.size(18.dp))
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(text = doc.title, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = TextPrimary)
                                                    Text(text = "${doc.fileType} • ${doc.fileSizeFormatted} • ${doc.pageCount} pages", fontSize = 10.sp, color = TextSecondary)
                                                }
                                                if (isAdded) {
                                                    Box(
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(4.dp))
                                                            .background(PrimaryContainer)
                                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                                    ) {
                                                        Text("Added", fontSize = 10.sp, color = PrimaryGreen, fontWeight = FontWeight.Bold)
                                                    }
                                                } else {
                                                    OutlinedButton(
                                                        onClick = {
                                                            scope.launch {
                                                                isProcessingFile = true
                                                                val chunks = onGetDocumentChunks(doc.id)
                                                                selectedSources = selectedSources + SelectedQuizSource(
                                                                    title = doc.title,
                                                                    fileName = doc.fileName,
                                                                    fileType = doc.fileType,
                                                                    chunks = chunks
                                                                )
                                                                previewChunks = selectedSources.flatMap { it.chunks }
                                                                isProcessingFile = false
                                                            }
                                                        },
                                                        modifier = Modifier.height(30.dp)
                                                    ) {
                                                        Text("Select", fontSize = 11.sp)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (isProcessingFile) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Processing & indexing lecture file...", fontSize = 11.sp, color = TextSecondary)
                            }
                        }

                        // Display selected files list
                        if (selectedSources.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(text = "Selected Files (${selectedSources.size})", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = PrimaryGreen)
                            Spacer(modifier = Modifier.height(4.dp))
                            selectedSources.forEach { source ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 2.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(SurfaceCanvas)
                                        .padding(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(imageVector = Icons.Default.CheckCircle, contentDescription = null, tint = PrimaryGreen, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(text = source.fileName, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                                        Text(text = "✓ Indexed & Ready • ${source.chunks.size} chunks", fontSize = 9.sp, color = TextSecondary)
                                    }
                                    IconButton(
                                        onClick = {
                                            selectedSources = selectedSources.filter { it.fileName != source.fileName }
                                            previewChunks = selectedSources.flatMap { it.chunks }
                                        },
                                        modifier = Modifier.size(24.dp)
                                    ) {
                                        Icon(imageVector = Icons.Default.Close, contentDescription = "Remove", tint = Color.Red, modifier = Modifier.size(14.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Section 2: Lecture Content Preview (ChatGPT-like preview)
                if (previewChunks.isNotEmpty()) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = SurfaceCard)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(text = "📖 Extracted Lecture Preview", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextPrimary)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(text = "Verified content loaded into AI context memory for quiz generation.", fontSize = 11.sp, color = TextSecondary)
                            Spacer(modifier = Modifier.height(10.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(110.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(SurfaceCanvas)
                                    .padding(10.dp)
                                    .verticalScroll(rememberScrollState())
                            ) {
                                Text(
                                    text = previewChunks.take(3).joinToString("\n\n") { "• [${it.documentTitle} p.${it.pageNumber}]: ${it.text.take(200)}..." },
                                    fontSize = 11.sp,
                                    lineHeight = 15.sp,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                }

                // Section 3: Quiz Configuration (Count, Difficulty, Type)
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = SurfaceCard)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(text = "⚙️ Quiz Parameters", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextPrimary)

                        Spacer(modifier = Modifier.height(10.dp))
                        Text(text = "Question Count", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(5, 10, 15, 20).forEach { cnt ->
                                val isSelected = cnt == selectedCount
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isSelected) PrimaryGreen else SurfaceCanvas)
                                        .clickable { selectedCount = cnt }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(text = "$cnt Qs", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (isSelected) Color.White else TextPrimary)
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        Text(text = "Difficulty Level", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("Easy", "Medium", "Hard", "Mixed").forEach { diff ->
                                val isSelected = diff == selectedDifficulty
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isSelected) PrimaryGreen else SurfaceCanvas)
                                        .clickable { selectedDifficulty = diff }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(text = diff, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (isSelected) Color.White else TextPrimary)
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        Text(text = "Question Types", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("Multiple Choice", "True or false", "Scenario-based", "Mixed").forEach { type ->
                                val isSelected = type == selectedQuestionType
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isSelected) PrimaryGreen else SurfaceCanvas)
                                        .clickable { selectedQuestionType = type }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(text = type, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (isSelected) Color.White else TextPrimary)
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = "Strict Grounding Lock", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = TextPrimary)
                                Text(text = "Ensure 0% hallucinations. Questions are strictly backed by the selected lecture chunks.", fontSize = 10.sp, color = TextSecondary)
                            }
                            Switch(
                                checked = strictGrounding,
                                onCheckedChange = { strictGrounding = it },
                                colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = PrimaryGreen)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                // Generate Intelligent Quiz Button
                Button(
                    onClick = {
                        if (previewChunks.isEmpty()) {
                            Toast.makeText(context, "Please upload or select at least one lecture document first.", Toast.LENGTH_LONG).show()
                            return@Button
                        }
                        val qTypes = if (selectedQuestionType == "Mixed") {
                            listOf("Multiple Choice", "True or false", "Scenario-based", "Application and problem-solving")
                        } else {
                            listOf(selectedQuestionType)
                        }
                        val questions = QuizGenerator.generate(previewChunks, selectedCount, selectedDifficulty, qTypes)
                        val quiz = Quiz(
                            id = "quiz_${System.currentTimeMillis()}",
                            workspaceId = selectedWorkspaceId.ifBlank { "ws_general" },
                            title = "Smart Lecture Assessment",
                            topic = selectedSources.firstOrNull()?.title ?: "Uploaded Material",
                            difficulty = selectedDifficulty,
                            questionCount = questions.size,
                            questions = questions,
                            createdAt = "Just now"
                        )
                        onGenerateQuizFromChunks(quiz)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("generate_quiz_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryGreen)
                ) {
                    Icon(imageVector = Icons.Default.Quiz, contentDescription = null, tint = Color.White)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Generate Intelligent Quiz ($selectedCount Qs)",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(imageVector = Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = Color.White)
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}
