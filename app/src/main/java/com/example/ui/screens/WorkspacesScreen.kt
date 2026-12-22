package com.example.ui.screens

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.Workspace
import com.example.ui.components.ConfirmationDialog
import com.example.ui.components.LearnovaButton
import com.example.ui.components.LearnovaCard
import com.example.ui.components.LearnovaEmptyState

@Composable
fun WorkspacesScreen(
    workspaces: List<Workspace>,
    onOpenWorkspace: (String) -> Unit,
    onAskAI: (String) -> Unit,
    onCreateWorkspace: (title: String, courseCode: String, category: String, description: String, year: String, semester: String, uris: List<Uri>) -> Unit = { _, _, _, _, _, _, _ -> },
    onUpdateWorkspace: (id: String, title: String, courseCode: String, category: String, description: String, year: String, semester: String) -> Unit = { _, _, _, _, _, _, _ -> },
    onDeleteWorkspace: (id: String) -> Unit = {}
) {
    var searchQuery by remember { mutableStateOf("") }

    var showCreateWsDialog by remember { mutableStateOf(false) }
    var wsToDelete by remember { mutableStateOf<Workspace?>(null) }
    var wsToEdit by remember { mutableStateOf<Workspace?>(null) }

    var editWsTitle by remember { mutableStateOf("") }
    var editWsCode by remember { mutableStateOf("") }
    var editWsCategory by remember { mutableStateOf("Core") }
    var editWsDesc by remember { mutableStateOf("") }
    var editWsYear by remember { mutableStateOf("2026") }
    var editWsSem by remember { mutableStateOf("Semester II") }

    var newWsTitle by remember { mutableStateOf("") }
    var newWsCode by remember { mutableStateOf("") }
    var newWsCategory by remember { mutableStateOf("Core") }
    var newWsDesc by remember { mutableStateOf("") }
    var newWsYear by remember { mutableStateOf("2026") }
    var newWsSem by remember { mutableStateOf("Semester II") }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            // Header Row
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "ACADEMIC COURSES",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        letterSpacing = 0.5.sp
                    )
                    Text(
                        text = "My Courses",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    LearnovaButton(
                        text = "+ Course",
                        onClick = { showCreateWsDialog = true },
                        isSecondary = true,
                        modifier = Modifier.height(40.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Search Bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                textStyle = androidx.compose.ui.text.TextStyle(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 13.sp
                ),
                placeholder = {
                    Text(
                        text = "Search courses...",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = "Search",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("search_vaults_input"),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = MaterialTheme.colorScheme.onSurface,
                    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                ),
                singleLine = true
            )

            Spacer(modifier = Modifier.height(16.dp))

            val filteredWorkspaces = workspaces.filter { ws ->
                searchQuery.isBlank() || ws.title.contains(searchQuery, ignoreCase = true) || ws.courseCode.contains(searchQuery, ignoreCase = true)
            }

            if (workspaces.isEmpty()) {
                LearnovaEmptyState(
                    title = "No Courses Added",
                    description = "Your courses will appear here. Create your first course to get started.",
                    actionText = "Create Course",
                    onAction = { showCreateWsDialog = true }
                )
            } else if (filteredWorkspaces.isEmpty()) {
                LearnovaEmptyState(
                    title = "No Courses Match Search",
                    description = "No courses match your search filter.",
                    actionText = "Create Course",
                    onAction = { showCreateWsDialog = true }
                )
            } else {
                // 1. Horizontal course list (LazyRow)
                Text(
                    text = "ALL COURSES (SWIPE)",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    letterSpacing = 0.5.sp,
                    modifier = Modifier.padding(bottom = 8.dp)
                )

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(filteredWorkspaces, key = { it.id }) { ws ->
                        HorizontalCourseCard(
                            ws = ws,
                            onOpen = { onOpenWorkspace(ws.id) },
                            onAskAI = { onAskAI(ws.id) },
                            onEdit = {
                                wsToEdit = ws
                                editWsTitle = ws.title
                                editWsCode = ws.courseCode
                                editWsCategory = ws.category
                                editWsDesc = ws.description
                                editWsYear = ws.academicYear
                                editWsSem = ws.semester
                            },
                            onDelete = { wsToDelete = ws }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                // 2. Vertical list / Semester Sections
                val currentSemesterName = "Semester II"
                val currentYearName = "2026"
                val currentCourses = filteredWorkspaces.filter { ws ->
                    ws.semester.contains("Semester II", ignoreCase = true) || ws.academicYear.contains("2026", ignoreCase = true) || ws.id == "uncategorized"
                }
                val previousCourses = filteredWorkspaces.filter { ws -> ws !in currentCourses }

                if (currentCourses.isNotEmpty()) {
                    Text(
                        text = "Current Semester ($currentYearName • $currentSemesterName)",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                    currentCourses.forEach { ws ->
                        CourseCard(ws, onOpenWorkspace, onAskAI, { wsToDelete = ws }, {
                            wsToEdit = ws
                            editWsTitle = ws.title
                            editWsCode = ws.courseCode
                            editWsCategory = ws.category
                            editWsDesc = ws.description
                            editWsYear = ws.academicYear
                            editWsSem = ws.semester
                        })
                    }
                }

                if (previousCourses.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Previous Semesters",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                    previousCourses.forEach { ws ->
                        CourseCard(ws, onOpenWorkspace, onAskAI, { wsToDelete = ws }, {
                            wsToEdit = ws
                            editWsTitle = ws.title
                            editWsCode = ws.courseCode
                            editWsCategory = ws.category
                            editWsDesc = ws.description
                            editWsYear = ws.academicYear
                            editWsSem = ws.semester
                        })
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    // Delete Confirmation Dialog
    wsToDelete?.let { ws ->
        ConfirmationDialog(
            title = "Delete Course?",
            text = "Are you sure you want to delete '${ws.title}' (${ws.courseCode})? Its files will be moved to 'Uncategorized'; they will never be deleted.",
            confirmText = "Delete & Move Files",
            onConfirm = {
                onDeleteWorkspace(ws.id)
                wsToDelete = null
            },
            onDismiss = { wsToDelete = null }
        )
    }

    // Edit Workspace Dialog
    wsToEdit?.let { ws ->
        AlertDialog(
            onDismissRequest = { wsToEdit = null },
            title = { Text("Rename / Edit Course", fontSize = 18.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                ) {
                    OutlinedTextField(
                        value = editWsCode,
                        onValueChange = { editWsCode = it },
                        label = { Text("Course Code") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = editWsTitle,
                        onValueChange = { editWsTitle = it },
                        label = { Text("Course Name") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = editWsYear,
                        onValueChange = { editWsYear = it },
                        label = { Text("Academic Year") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = editWsSem,
                        onValueChange = { editWsSem = it },
                        label = { Text("Semester (e.g. Semester I, Semester II)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = editWsDesc,
                        onValueChange = { editWsDesc = it },
                        label = { Text("Description") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val title = if (editWsTitle.isBlank()) ws.title else editWsTitle
                        val code = if (editWsCode.isBlank()) ws.courseCode else editWsCode
                        onUpdateWorkspace(ws.id, title, code, editWsCategory, editWsDesc, editWsYear, editWsSem)
                        wsToEdit = null
                    }
                ) {
                    Text("Save Changes")
                }
            },
            dismissButton = {
                TextButton(onClick = { wsToEdit = null }) { Text("Cancel") }
            }
        )
    }

    // Create Workspace Dialog
    if (showCreateWsDialog) {
        AlertDialog(
            onDismissRequest = { showCreateWsDialog = false },
            title = { Text("Create New Course", fontSize = 18.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                ) {
                    OutlinedTextField(
                        value = newWsCode,
                        onValueChange = { newWsCode = it },
                        label = { Text("Course Code *") },
                        placeholder = { Text("e.g. SE-401") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = newWsTitle,
                        onValueChange = { newWsTitle = it },
                        label = { Text("Course Name *") },
                        placeholder = { Text("e.g. Software Engineering") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = newWsYear,
                        onValueChange = { newWsYear = it },
                        label = { Text("Academic Year") },
                        placeholder = { Text("2026") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = newWsSem,
                        onValueChange = { newWsSem = it },
                        label = { Text("Semester") },
                        placeholder = { Text("Semester II") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = newWsDesc,
                        onValueChange = { newWsDesc = it },
                        label = { Text("Description") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newWsTitle.isNotBlank() && newWsCode.isNotBlank()) {
                            onCreateWorkspace(newWsTitle, newWsCode, newWsCategory, newWsDesc, newWsYear, newWsSem, emptyList())
                            showCreateWsDialog = false
                            newWsTitle = ""
                            newWsCode = ""
                            newWsDesc = ""
                        }
                    }
                ) {
                    Text("Create Course")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateWsDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun HorizontalCourseCard(
    ws: Workspace,
    onOpen: () -> Unit,
    onAskAI: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    LearnovaCard(
        modifier = Modifier
            .width(240.dp)
            .height(150.dp),
        onClick = onOpen
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = ws.courseCode.ifBlank { "COURSE" },
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Row {
                    IconButton(onClick = onEdit, modifier = Modifier.size(26.dp)) {
                        Icon(Icons.Default.Edit, contentDescription = "Rename", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(15.dp))
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(26.dp)) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(15.dp))
                    }
                }
            }

            Column {
                Text(
                    text = ws.title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${ws.documentCount} chapters • ${ws.semester}",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                LearnovaButton(
                    text = "Open",
                    onClick = onOpen,
                    modifier = Modifier.height(30.dp)
                )
            }
        }
    }
}

@Composable
fun CourseCard(
    ws: Workspace,
    onOpenWorkspace: (String) -> Unit,
    onAskAI: (String) -> Unit,
    onDelete: () -> Unit,
    onEdit: () -> Unit
) {
    LearnovaCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp),
        onClick = { onOpenWorkspace(ws.id) }
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Folder,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "${ws.courseCode} • ${ws.semester} (${ws.academicYear})",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = ws.title,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Row {
                    IconButton(onClick = onEdit, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Rename Course",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Delete Course",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Description,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "${ws.documentCount} chapters / files",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row {
                    LearnovaButton(
                        text = "Ask AI",
                        onClick = { onAskAI(ws.id) },
                        isSecondary = true,
                        modifier = Modifier.height(32.dp),
                        icon = Icons.Default.AutoAwesome
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    LearnovaButton(
                        text = "Open",
                        onClick = { onOpenWorkspace(ws.id) },
                        modifier = Modifier.height(32.dp)
                    )
                }
            }
        }
    }
}
