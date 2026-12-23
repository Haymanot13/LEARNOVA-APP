package com.example.ui.screens

import android.widget.Toast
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.automirrored.filled.Chat
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.text.style.TextOverflow
import com.example.data.repository.AttachmentInfo
import com.example.data.repository.AttachmentReadResult
import com.example.data.repository.AttachmentTextReader
import com.example.model.ChatMessage
import com.example.model.Citation
import com.example.model.Document
import com.example.model.MessageSender
import com.example.ui.theme.PrimaryContainer
import com.example.ui.theme.PrimaryGreen
import com.example.ui.theme.SurfaceCanvas
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun ChatScreen(
    messages: List<ChatMessage>,
    availableDocuments: List<Document> = emptyList(),
    currentWorkspaceTitle: String = "AI Tutor",
    onDeleteCurrentChat: () -> Unit = {},
    onRenameChat: (String) -> Unit = {},
    onNewChat: () -> Unit = {},
    onClearAllHistory: () -> Unit = {},
    onSendMessage: (String) -> Unit,
    onSendMessageWithSelectedDocs: (String, List<String>) -> Unit = { text, _ -> onSendMessage(text) },
    onJumpToSlide: (Int) -> Unit,
    onSendMessageWithAttachment: (String, AttachmentReadResult.Success) -> Unit = { text, _ ->
        onSendMessage(text)
    },
    inferenceMode: com.example.model.InferenceMode = com.example.model.InferenceMode.ON_DEVICE,
    requiresOnlinePermission: Boolean = false,
    isGenerating: Boolean = false,
    onGrantOnlinePermission: (Boolean) -> Unit = {}
) {
    if (requiresOnlinePermission) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { onGrantOnlinePermission(false) },
            title = { Text("Permission Required for Online AI") },
            text = { Text("Do you give permission to send your question and relevant slide passages to Gemini Online AI? No personal account data is shared.") },
            confirmButton = {
                Button(onClick = { onGrantOnlinePermission(true) }) {
                    Text("Allow Online AI")
                }
            },
            dismissButton = {
                Button(onClick = { onGrantOnlinePermission(false) }) {
                    Text("Cancel")
                }
            }
        )
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var inputText by remember { mutableStateOf("") }
    var pendingAttachment by remember { mutableStateOf<AttachmentInfo?>(null) }
    var attachedExistingDocs by remember { mutableStateOf<List<Document>>(emptyList()) }
    var attachmentError by remember { mutableStateOf<String?>(null) }
    var isProcessingAttachment by remember { mutableStateOf(false) }

    var showAttachOptions by remember { mutableStateOf(false) }
    var showMyMaterialsDialog by remember { mutableStateOf(false) }
    var tempSelectedDocIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    var showMenu by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var renameInput by remember { mutableStateOf("") }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var showClearAllConfirmDialog by remember { mutableStateOf(false) }

    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            scope.launch {
                isProcessingAttachment = true
                attachmentError = null
                val info = AttachmentTextReader.inspect(context, uri)
                val validationError = AttachmentTextReader.validateMetadata(info)
                isProcessingAttachment = false
                if (validationError != null) {
                    pendingAttachment = null
                    attachmentError = validationError
                } else {
                    pendingAttachment = info
                    attachmentError = null
                }
            }
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = SurfaceCanvas
    ) {
        Column(modifier = Modifier.fillMaxSize()) {

            // AI Tutor Top Header Bar with 3-dot Menu
            Surface(
                color = SurfaceCard,
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "AI TUTOR CHAT",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = PrimaryGreen,
                            letterSpacing = 1.sp
                        )
                        Text(
                            text = currentWorkspaceTitle,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Box {
                        IconButton(onClick = { showMenu = true }) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = "Chat Options",
                                tint = TextPrimary
                            )
                        }

                        DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Rename Chat") },
                                onClick = {
                                    showMenu = false
                                    renameInput = currentWorkspaceTitle
                                    showRenameDialog = true
                                },
                                leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null, tint = PrimaryGreen) }
                            )
                            DropdownMenuItem(
                                text = { Text("Delete Chat") },
                                onClick = {
                                    showMenu = false
                                    showDeleteConfirmDialog = true
                                },
                                leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) }
                            )
                            DropdownMenuItem(
                                text = { Text("New Chat") },
                                onClick = {
                                    showMenu = false
                                    onNewChat()
                                },
                                leadingIcon = { Icon(Icons.Default.Add, contentDescription = null, tint = PrimaryGreen) }
                            )
                            DropdownMenuItem(
                                text = { Text("Clear All Chat History") },
                                onClick = {
                                    showMenu = false
                                    showClearAllConfirmDialog = true
                                },
                                leadingIcon = { Icon(Icons.Default.DeleteSweep, contentDescription = null, tint = MaterialTheme.colorScheme.error) }
                            )
                        }
                    }
                }
            }

            // Message List
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item { Spacer(modifier = Modifier.height(8.dp)) }

                if (messages.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 60.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Chat,
                                    contentDescription = null,
                                    tint = PrimaryGreen,
                                    modifier = Modifier.size(48.dp)
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = "No messages in this chat yet",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextPrimary
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Ask a question about your course materials or tap a quick prompt below.",
                                    fontSize = 13.sp,
                                    color = TextSecondary,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                )
                            }
                        }
                    }
                } else {
                    items(messages) { msg ->
                        if (msg.sender == MessageSender.USER) {
                            UserMessageBubble(msg)
                        } else {
                            AssistantMessageBubble(
                                msg = msg,
                                onJumpToSlide = onJumpToSlide
                            )
                        }
                    }
                }

                if (isGenerating) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Start
                        ) {
                            Surface(
                                color = SurfaceCard,
                                shape = RoundedCornerShape(16.dp),
                                tonalElevation = 2.dp
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = PrimaryGreen
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = "AI Tutor is thinking...",
                                        fontSize = 13.sp,
                                        color = TextSecondary
                                    )
                                }
                            }
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(8.dp)) }
            }

            // Quick Prompt Suggestions Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PromptChip("✨ Summarize Notes") {
                    onSendMessage("Summarize the key takeaways from my uploaded course notes.")
                }
                PromptChip("📝 Quiz Me") {
                    onSendMessage("Generate practice questions from my uploaded materials.")
                }
            }

            // Input Bar
            Surface(
                color = SurfaceCard,
                tonalElevation = 6.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    // Display attached existing materials chips
                    if (attachedExistingDocs.isNotEmpty()) {
                        Column(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                            attachedExistingDocs.forEach { doc ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 4.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(PrimaryContainer)
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Description,
                                        contentDescription = null,
                                        tint = PrimaryGreen,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = doc.title,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "Attached Material • ${doc.fileType} • ${doc.fileName}",
                                            fontSize = 10.sp,
                                            color = TextSecondary
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            attachedExistingDocs = attachedExistingDocs.filter { it.id != doc.id }
                                        },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Remove attachment",
                                            tint = TextSecondary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (pendingAttachment != null) {
                        val attachment = pendingAttachment!!
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(PrimaryContainer)
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .testTag("chat_attachment_chip"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Description,
                                contentDescription = null,
                                tint = PrimaryGreen,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = attachment.fileName,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val sizeLabel = formatAttachmentSize(attachment.sizeBytes)
                                Text(
                                    text = if (sizeLabel != null) "${attachment.fileType} • $sizeLabel" else attachment.fileType,
                                    fontSize = 10.sp,
                                    color = TextSecondary
                                )
                            }
                            if (isProcessingAttachment) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = PrimaryGreen
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            IconButton(
                                onClick = {
                                    pendingAttachment = null
                                    attachmentError = null
                                },
                                enabled = !isProcessingAttachment,
                                modifier = Modifier
                                    .size(28.dp)
                                    .testTag("remove_attachment_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Remove attachment",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }

                    if (attachmentError != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.errorContainer)
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .testTag("chat_attachment_error"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = attachmentError!!,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { attachmentError = null },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Dismiss error",
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(SurfaceCanvas)
                                    .clickable(enabled = !isProcessingAttachment) {
                                        showAttachOptions = true
                                    }
                                    .testTag("chat_attach_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = "Attach document",
                                    tint = TextSecondary
                                )
                            }

                            DropdownMenu(
                                expanded = showAttachOptions,
                                onDismissRequest = { showAttachOptions = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Choose from My Materials") },
                                    onClick = {
                                        showAttachOptions = false
                                        tempSelectedDocIds = attachedExistingDocs.map { it.id }.toSet()
                                        showMyMaterialsDialog = true
                                    },
                                    leadingIcon = { Icon(Icons.Default.Folder, contentDescription = null, tint = PrimaryGreen) }
                                )
                                DropdownMenuItem(
                                    text = { Text("Upload New File from Phone") },
                                    onClick = {
                                        showAttachOptions = false
                                        documentPickerLauncher.launch(
                                            arrayOf(
                                                "application/pdf",
                                                "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                                                "text/plain",
                                                "text/markdown",
                                                "application/octet-stream"
                                            )
                                        )
                                    },
                                    leadingIcon = { Icon(Icons.Default.UploadFile, contentDescription = null) }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        OutlinedTextField(
                            value = inputText,
                            onValueChange = { inputText = it },
                            textStyle = androidx.compose.ui.text.TextStyle(
                                color = TextPrimary,
                                fontSize = 13.sp
                            ),
                            placeholder = {
                                Text(
                                    text = "Ask a question about your notes...",
                                    fontSize = 13.sp,
                                    color = TextSecondary
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("chat_input_field"),
                            shape = RoundedCornerShape(25.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary,
                                focusedBorderColor = PrimaryGreen,
                                unfocusedBorderColor = Color.LightGray.copy(alpha = 0.5f),
                                focusedContainerColor = SurfaceCanvas,
                                unfocusedContainerColor = SurfaceCanvas
                            ),
                            singleLine = true
                        )

                        Spacer(modifier = Modifier.width(8.dp))

                        IconButton(onClick = {}) {
                            Icon(
                                imageVector = Icons.Default.Mic,
                                contentDescription = "Voice input",
                                tint = TextSecondary
                            )
                        }

                        IconButton(
                            enabled = !isProcessingAttachment,
                            onClick = {
                                val attachment = pendingAttachment
                                if (attachment != null) {
                                    val prompt = inputText.trim()
                                    scope.launch {
                                        isProcessingAttachment = true
                                        attachmentError = null
                                        val readResult = AttachmentTextReader.read(context, attachment.uri)
                                        isProcessingAttachment = false
                                        when (readResult) {
                                            is AttachmentReadResult.Success -> {
                                                onSendMessageWithAttachment(prompt, readResult)
                                                inputText = ""
                                                pendingAttachment = null
                                                attachmentError = null
                                            }
                                            is AttachmentReadResult.Error -> {
                                                pendingAttachment = null
                                                attachmentError = readResult.message
                                            }
                                        }
                                    }
                                } else if (attachedExistingDocs.isNotEmpty()) {
                                    val docTitles = attachedExistingDocs.joinToString(", ") { "${it.title} (${it.fileName})" }
                                    val userPrompt = if (inputText.isNotBlank()) {
                                        "Question regarding attached materials [$docTitles]: ${inputText.trim()}"
                                    } else {
                                        "Analyze and explain key takeaways from attached materials: $docTitles"
                                    }
                                    onSendMessageWithSelectedDocs(userPrompt, attachedExistingDocs.map { it.id })
                                    inputText = ""
                                    attachedExistingDocs = emptyList()
                                } else if (inputText.isNotBlank()) {
                                    onSendMessage(inputText)
                                    inputText = ""
                                }
                            },
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(PrimaryGreen)
                                .size(40.dp)
                                .testTag("send_message_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Send",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    // Privacy notice
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Security,
                            contentDescription = null,
                            tint = PrimaryGreen,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (inferenceMode == com.example.model.InferenceMode.CLOUD)
                                "Online AI active (Gemini API via Firebase AI Logic)"
                            else
                                "Running fully on-device. No data leaves your phone.",
                            fontSize = 10.sp,
                            color = TextSecondary
                        )
                    }
                }
            }
        }
    }

    if (showMyMaterialsDialog) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showMyMaterialsDialog = false },
            title = {
                Column {
                    Text(text = "Choose from My Materials", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Select imported course materials to attach to this AI conversation.",
                        fontSize = 11.sp,
                        color = TextSecondary
                    )
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(280.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    if (availableDocuments.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "No imported course materials found in this workspace. Upload a new file from your phone or create a course workspace first.",
                                fontSize = 12.sp,
                                color = TextSecondary
                            )
                        }
                    } else {
                        availableDocuments.forEach { doc ->
                            val isChecked = doc.id in tempSelectedDocIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        tempSelectedDocIds = if (isChecked) {
                                            tempSelectedDocIds - doc.id
                                        } else {
                                            tempSelectedDocIds + doc.id
                                        }
                                    }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = isChecked,
                                    onCheckedChange = { checked ->
                                        tempSelectedDocIds = if (checked) {
                                            tempSelectedDocIds + doc.id
                                        } else {
                                            tempSelectedDocIds - doc.id
                                        }
                                    }
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Icon(imageVector = Icons.Default.Description, contentDescription = null, tint = PrimaryGreen, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(text = doc.title, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TextPrimary, maxLines = 1)
                                    Text(text = "${doc.fileName} • ${doc.fileType} • ${doc.fileSizeFormatted}", fontSize = 10.sp, color = TextSecondary)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        attachedExistingDocs = availableDocuments.filter { it.id in tempSelectedDocIds }
                        showMyMaterialsDialog = false
                    },
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = PrimaryGreen)
                ) {
                    Text("Attach Selected (${tempSelectedDocIds.size})")
                }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { showMyMaterialsDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showRenameDialog) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("Rename Chat") },
            text = {
                OutlinedTextField(
                    value = renameInput,
                    onValueChange = { renameInput = it },
                    label = { Text("Chat Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (renameInput.isNotBlank()) {
                            onRenameChat(renameInput.trim())
                        }
                        showRenameDialog = false
                    },
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = PrimaryGreen)
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { showRenameDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showDeleteConfirmDialog) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showDeleteConfirmDialog = false },
            title = { Text("Delete Chat?") },
            text = { Text("Are you sure you want to delete this chat conversation? All messages in this conversation will be permanently deleted.") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteCurrentChat()
                        showDeleteConfirmDialog = false
                    },
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { showDeleteConfirmDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showClearAllConfirmDialog) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showClearAllConfirmDialog = false },
            title = { Text("Clear All Chat History?") },
            text = { Text("This will permanently delete all AI Tutor chat history across your courses. Courses, uploaded lecture materials, and quizzes will remain available.") },
            confirmButton = {
                Button(
                    onClick = {
                        onClearAllHistory()
                        showClearAllConfirmDialog = false
                    },
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Clear All")
                }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { showClearAllConfirmDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun UserMessageBubble(msg: ChatMessage) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.End
    ) {
        Text(
            text = "You • ${msg.timestamp}",
            fontSize = 11.sp,
            color = TextSecondary,
            modifier = Modifier.padding(bottom = 4.dp, end = 4.dp)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 4.dp, bottomStart = 16.dp, bottomEnd = 16.dp))
                .background(PrimaryGreen)
                .padding(14.dp)
        ) {
            Text(
                text = msg.content,
                color = Color.White,
                fontSize = 14.sp,
                lineHeight = 20.sp
            )
        }
    }
}

@Composable
private fun AssistantMessageBubble(
    msg: ChatMessage,
    onJumpToSlide: (Int) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.Start
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(PrimaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = "✦", fontSize = 12.sp, color = PrimaryGreen, fontWeight = FontWeight.Bold)
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = msg.modelName,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary
                )
            }

            if (msg.isZeroEgress) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(PrimaryContainer)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "🛡 Zero-Cloud Execution",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = PrimaryGreen
                    )
                }
            } else {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(PrimaryContainer)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "☁ Online AI Mode",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = PrimaryGreen
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = SurfaceCard)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = msg.content,
                    fontSize = 14.sp,
                    lineHeight = 22.sp,
                    color = TextPrimary
                )

                // Citations Block
                if (msg.citations.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = PrimaryGreen,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Document Source Citations",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                        }
                        Text(
                            text = "${msg.citations.size} local groundings",
                            fontSize = 11.sp,
                            color = TextSecondary
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    msg.citations.forEach { citation ->
                        CitationExpandableCard(
                            citation = citation,
                            onJumpToSlide = { onJumpToSlide(citation.slideNumber) }
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun CitationExpandableCard(
    citation: Citation,
    onJumpToSlide: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = PrimaryContainer.copy(alpha = 0.4f))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Description,
                        contentDescription = null,
                        tint = PrimaryGreen,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    val isDeleted = citation.documentTitle.isBlank() || citation.documentTitle.equals("Source deleted", ignoreCase = true)
                    val displayTitle = if (isDeleted) "Source deleted" else "${citation.documentTitle} • Page ${citation.pageNumber}"
                    Text(
                        text = displayTitle,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = PrimaryGreen
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = citation.excerpt,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                fontFamily = FontFamily.Serif,
                color = TextPrimary
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onJumpToSlide() },
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "↗ Jump to Page ${citation.pageNumber}",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = PrimaryGreen
                )
            }
        }
    }
}

@Composable
private fun PromptChip(text: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(SurfaceCard)
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(
            text = text,
            fontSize = 11.sp,
            color = TextPrimary
        )
    }
}

private fun formatAttachmentSize(bytes: Long): String? = when {
    bytes < 0L -> null
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    else -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
}
