package com.example.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import android.app.Application
import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.firebase.auth.FirebaseAuth
import com.example.ai.ModelManager
import com.example.data.auth.AuthRepository
import com.example.data.repository.AttachmentReadResult
import com.example.data.repository.AttachmentTextReader
import com.example.data.repository.LearnovaRepository
import com.example.export.DocumentExporter
import com.example.model.ExportOptions
import com.example.model.InferenceMode
import com.example.ui.components.LearnovaBottomBar
import com.example.ui.components.LearnovaTopBar
import com.example.ui.components.NavDestination
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.DocumentViewerScreen
import com.example.ui.screens.ExportCenterScreen
import com.example.ui.screens.ExportPipelineScreen
import com.example.ui.screens.ExportSuccessScreen
import com.example.ui.screens.FocusModeScreen
import com.example.ui.screens.ForgotPasswordScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LoginScreen
import com.example.ui.screens.MaterialLibraryScreen
import com.example.ui.screens.ModelManagerScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.QuizAttemptScreen
import com.example.ui.screens.QuizCreationScreen
import com.example.ui.screens.QuizResultScreen
import com.example.ui.screens.RegisterScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StudyModeScreen
import com.example.ui.screens.WorkspacesScreen
import com.example.ui.viewmodel.FocusTimerViewModel
import com.example.ui.viewmodel.FocusTimerViewModelFactory
import com.example.ui.viewmodel.MaterialsViewModel
import com.example.ui.viewmodel.MaterialsViewModelFactory
import com.example.focus.intelligence.PostFocusActionType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

enum class ScreenState {
    ONBOARDING,
    LOGIN,
    REGISTER,
    FORGOT_PASSWORD,
    PROFILE,
    MAIN,
    DOCUMENT_VIEWER,
    QUIZ_CREATION,
    QUIZ_ATTEMPT,
    QUIZ_RESULT,
    MODEL_MANAGER,
    EXPORT_CENTER,
    EXPORT_PIPELINE,
    EXPORT_SUCCESS,
    SETTINGS,
    FOCUS_MODE
}

@Composable
fun LearnovaApp(
    repository: LearnovaRepository,
    authRepository: AuthRepository,
    modelManager: ModelManager
) {
    val context = LocalContext.current
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Timer persistence remains independent of permission result. */ }
    var screenState by remember {
        mutableStateOf(
            if (authRepository.hasAuthenticatedUser) ScreenState.MAIN else ScreenState.LOGIN
        )
    }
    var currentNavDestination by remember { mutableStateOf(NavDestination.HOME) }
    var isAmharic by remember { mutableStateOf(false) }

    val workspaces by repository.workspaces.collectAsState(initial = emptyList())
    val inferenceMode by repository.inferenceMode.collectAsState()
    val chatMessages by repository.chatMessages.collectAsState()
    val activeQuiz by repository.activeQuiz.collectAsState()
    val lastAttempt by repository.lastQuizAttempt.collectAsState()
    val cloudConfig by repository.cloudProviderConfig.collectAsState()
    val currentWorkspaceId by repository.currentWorkspaceId.collectAsState()
    val currentDocuments by repository.getDocuments(currentWorkspaceId).collectAsState(initial = emptyList())

    val models by modelManager.models.collectAsState()
    val downloadProgress by modelManager.activeDownloadProgress.collectAsState()
    val isAuthenticated by authRepository.isAuthenticated.collectAsState()
    val currentUser by authRepository.currentUser.collectAsState()
    val focusOwnerUid = if (isAuthenticated) {
        currentUser?.id ?: FirebaseAuth.getInstance().currentUser?.uid ?: "local_student"
    } else {
        ""
    }
    val application = context.applicationContext as Application
    val focusViewModel: FocusTimerViewModel = viewModel(
        factory = remember(application) {
            FocusTimerViewModelFactory(application, focusOwnerUid)
        }
    )
    val focusUiState by focusViewModel.uiState.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(focusOwnerUid) {
        focusViewModel.setOwnerUid(focusOwnerUid)
    }

    DisposableEffect(lifecycleOwner, focusViewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                focusViewModel.onAppResumed()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(isAuthenticated) {
        if (isAuthenticated && (screenState == ScreenState.LOGIN || screenState == ScreenState.REGISTER)) {
            screenState = ScreenState.MAIN
        } else if (!isAuthenticated && (screenState == ScreenState.MAIN || screenState == ScreenState.PROFILE || screenState == ScreenState.FOCUS_MODE)) {
            screenState = ScreenState.LOGIN
        }
    }

    var activeExportOptions by remember {
        mutableStateOf(ExportOptions(targetArtifactTitle = "Comprehensive Study Guide", format = "PDF"))
    }

    // Handle Android system back button
    if (screenState != ScreenState.MAIN && screenState != ScreenState.LOGIN && screenState != ScreenState.ONBOARDING) {
        BackHandler {
            screenState = ScreenState.MAIN
        }
    } else if (screenState == ScreenState.MAIN && currentNavDestination != NavDestination.HOME) {
        BackHandler {
            currentNavDestination = NavDestination.HOME
        }
    }

    when (screenState) {
        ScreenState.ONBOARDING -> {
            OnboardingScreen(
                onGetStarted = { screenState = ScreenState.REGISTER },
                onConfigureProviders = { screenState = ScreenState.SETTINGS }
            )
        }

        ScreenState.REGISTER -> {
            RegisterScreen(
                authRepository = authRepository,
                onNavigateToLogin = { screenState = ScreenState.LOGIN },
                onRegistrationSuccess = { screenState = ScreenState.MAIN }
            )
        }

        ScreenState.LOGIN -> {
            LoginScreen(
                authRepository = authRepository,
                onNavigateToRegister = { screenState = ScreenState.REGISTER },
                onNavigateToForgotPassword = { screenState = ScreenState.FORGOT_PASSWORD },
                onLoginSuccess = { screenState = ScreenState.MAIN }
            )
        }

        ScreenState.FORGOT_PASSWORD -> {
            ForgotPasswordScreen(
                authRepository = authRepository,
                onBackToLogin = { screenState = ScreenState.LOGIN }
            )
        }

        ScreenState.PROFILE -> {
            ProfileScreen(
                authRepository = authRepository,
                onBack = { screenState = ScreenState.MAIN },
                onLogout = { screenState = ScreenState.LOGIN },
                onOpenSettings = { screenState = ScreenState.SETTINGS }
            )
        }

        ScreenState.DOCUMENT_VIEWER -> {
            val docCoroutineScope = rememberCoroutineScope()
            DocumentViewerScreen(
                slideNumber = 1,
                documents = currentDocuments,
                onGetDocumentChunks = { docId ->
                    repository.getDocumentChunks(docId)
                },
                onBack = { screenState = ScreenState.MAIN },
                onExplainWithAI = { doc ->
                    repository.sendMessage("Explain learning material: ${doc.title} (${doc.fileName})")
                    currentNavDestination = NavDestination.AI_TUTOR
                    screenState = ScreenState.MAIN
                },
                onCreateQuiz = {
                    screenState = ScreenState.QUIZ_CREATION
                },
                onImportDocumentUri = { uri ->
                    docCoroutineScope.launch {
                        runCatching {
                            context.contentResolver.takePersistableUriPermission(
                                uri,
                                Intent.FLAG_GRANT_READ_URI_PERMISSION
                            )
                        }
                        val wsId = currentWorkspaceId.ifBlank { repository.currentWorkspaceId.value }
                        val result = com.example.data.repository.AttachmentTextReader.read(context, uri)
                        when (result) {
                            is com.example.data.repository.AttachmentReadResult.Success -> {
                                val tempId = "doc_${System.currentTimeMillis()}"
                                val savedFile = com.example.data.repository.AttachmentTextReader.copyUriToInternalStorage(
                                    context, uri, tempId, result.fileName
                                )
                                repository.importDocument(
                                    workspaceId = wsId,
                                    title = result.title,
                                    content = result.content,
                                    fileType = result.fileType,
                                    fileName = result.fileName,
                                    localFilePath = savedFile?.absolutePath.orEmpty(),
                                    fileSizeBytes = result.sizeBytes
                                )
                                Toast.makeText(context, "Successfully imported & indexed '${result.fileName}'!", Toast.LENGTH_LONG).show()
                            }
                            is com.example.data.repository.AttachmentReadResult.Error -> {
                                Toast.makeText(context, result.message, Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                },
                onImportDocumentUrisWithChapter = { uris, chapterNum ->
                    docCoroutineScope.launch {
                        var successCount = 0
                        val failedFiles = mutableListOf<String>()
                        val wsId = currentWorkspaceId.ifBlank { repository.currentWorkspaceId.value }
                        for (uri in uris) {
                            runCatching {
                                context.contentResolver.takePersistableUriPermission(
                                    uri,
                                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                                )
                            }
                            val result = com.example.data.repository.AttachmentTextReader.read(context, uri)
                            when (result) {
                                is com.example.data.repository.AttachmentReadResult.Success -> {
                                    val tempId = "doc_${System.currentTimeMillis()}"
                                    val savedFile = com.example.data.repository.AttachmentTextReader.copyUriToInternalStorage(
                                        context, uri, tempId, result.fileName
                                    )
                                    repository.importDocument(
                                        workspaceId = wsId,
                                        title = result.title,
                                        content = result.content,
                                        fileType = result.fileType,
                                        fileName = result.fileName,
                                        localFilePath = savedFile?.absolutePath.orEmpty(),
                                        fileSizeBytes = result.sizeBytes,
                                        chapterNumber = chapterNum
                                    )
                                    successCount++
                                }
                                is com.example.data.repository.AttachmentReadResult.Error -> {
                                    failedFiles.add("${result.fileName}: ${result.message}")
                                }
                            }
                        }
                        if (failedFiles.isEmpty()) {
                            Toast.makeText(context, "Successfully imported & indexed $successCount lecture material(s) for Chapter $chapterNum!", Toast.LENGTH_LONG).show()
                        } else {
                            Toast.makeText(context, "Import complete ($successCount imported).\nErrors:\n${failedFiles.joinToString("\n")}", Toast.LENGTH_LONG).show()
                        }
                    }
                },
                onDeleteDocument = { docId ->
                    docCoroutineScope.launch {
                        repository.deleteDocument(docId)
                        Toast.makeText(context, "Material deleted from course.", Toast.LENGTH_SHORT).show()
                    }
                },
                onToggleBookmark = { docId, isBookmarked ->
                    docCoroutineScope.launch {
                        repository.toggleDocumentBookmark(docId, isBookmarked)
                    }
                },
                onGenerateSummary = { doc ->
                    repository.sendMessage("Generate a concise study summary for course material: ${doc.title}. Excerpt: ${doc.excerpt}")
                    currentNavDestination = NavDestination.AI_TUTOR
                    screenState = ScreenState.MAIN
                }
            )
        }

        ScreenState.QUIZ_CREATION -> {
            QuizCreationScreen(
                workspaces = workspaces,
                documents = currentDocuments,
                onGetDocumentChunks = { docId -> repository.getDocumentChunks(docId) },
                onImportAndGetChunks = { uri ->
                    val readResult = com.example.data.repository.AttachmentTextReader.read(context, uri)
                    when (readResult) {
                        is com.example.data.repository.AttachmentReadResult.Success -> {
                            val importedDoc = repository.importDocument(
                                workspaceId = currentWorkspaceId.ifBlank { repository.currentWorkspaceId.value },
                                title = readResult.title,
                                content = readResult.content,
                                fileType = readResult.fileType,
                                fileName = readResult.fileName,
                                localFilePath = readResult.localFilePath,
                                fileSizeBytes = readResult.sizeBytes
                            )
                            repository.getDocumentChunks(importedDoc.id)
                        }
                        is com.example.data.repository.AttachmentReadResult.Error -> emptyList()
                    }
                },
                onBack = { screenState = ScreenState.MAIN },
                onGenerateQuizFromChunks = { quiz ->
                    repository.setActiveQuiz(quiz)
                    screenState = ScreenState.QUIZ_ATTEMPT
                }
            )
        }

        ScreenState.QUIZ_ATTEMPT -> {
            activeQuiz?.let { quiz ->
                QuizAttemptScreen(
                    quiz = quiz,
                    onBack = { screenState = ScreenState.MAIN },
                    onSubmitQuiz = { answers ->
                        repository.submitQuizAnswers(quiz.id, answers)
                        screenState = ScreenState.QUIZ_RESULT
                    }
                )
            } ?: run {
                screenState = ScreenState.MAIN
            }
        }

        ScreenState.QUIZ_RESULT -> {
            lastAttempt?.let { attempt ->
                QuizResultScreen(
                    attempt = attempt,
                    onBack = { screenState = ScreenState.MAIN },
                    onContinueStudy = {
                        currentNavDestination = NavDestination.STUDY_TOOLS
                        screenState = ScreenState.MAIN
                    },
                    onExportNotes = {
                        screenState = ScreenState.EXPORT_CENTER
                    }
                )
            } ?: run {
                screenState = ScreenState.MAIN
            }
        }

        ScreenState.MODEL_MANAGER -> {
            ModelManagerScreen(
                catalog = models,
                downloadProgress = downloadProgress,
                onBack = { screenState = ScreenState.MAIN },
                onDownloadModel = { id -> modelManager.startDownload(id) },
                onPurgeWeights = { id ->
                    modelManager.purgeModelWeights(id)
                    Toast.makeText(context, "Needle3 model weights purged from storage.", Toast.LENGTH_SHORT).show()
                }
            )
        }

        ScreenState.EXPORT_CENTER -> {
            ExportCenterScreen(
                onBack = { screenState = ScreenState.MAIN },
                onStartCompilation = { options ->
                    activeExportOptions = options
                    screenState = ScreenState.EXPORT_PIPELINE
                }
            )
        }

        ScreenState.EXPORT_PIPELINE -> {
            ExportPipelineScreen(
                options = activeExportOptions,
                onCancel = { screenState = ScreenState.EXPORT_CENTER },
                onCompilationComplete = {
                    val ws = workspaces.firstOrNull() ?: com.example.model.Workspace(
                        id = "ws-export",
                        title = "Department Course",
                        courseCode = "COURSE",
                        category = "General",
                        description = "Course study guide",
                        documentCount = 0,
                        flashcardCount = 0,
                        quizCount = 0,
                        lastStudied = "Today"
                    )
                    CoroutineScope(Dispatchers.IO).launch {
                        if (activeExportOptions.format == "PDF") {
                            DocumentExporter.generateAcademicPdf(context, activeExportOptions, ws)
                        } else {
                            DocumentExporter.generateAcademicDocx(context, activeExportOptions, ws)
                        }
                    }
                    screenState = ScreenState.EXPORT_SUCCESS
                }
            )
        }

        ScreenState.EXPORT_SUCCESS -> {
            ExportSuccessScreen(
                options = activeExportOptions,
                onOpenPdfViewer = { screenState = ScreenState.DOCUMENT_VIEWER },
                onBackToWorkspace = {
                    currentNavDestination = NavDestination.COURSES
                    screenState = ScreenState.MAIN
                }
            )
        }

        ScreenState.SETTINGS -> {
            val hasOnlinePerm by repository.hasGrantedOnlinePermission.collectAsState()
            SettingsScreen(
                currentMode = inferenceMode,
                onSelectMode = { repository.setInferenceMode(it) },
                cloudConfig = cloudConfig,
                onSaveCloudConfig = { repository.updateCloudConfig(it) },
                hasOnlinePermission = hasOnlinePerm,
                onToggleOnlinePermission = { repository.grantOnlinePermission(it) },
                onBack = { screenState = ScreenState.MAIN }
            )
        }

        ScreenState.FOCUS_MODE -> {
            FocusModeScreen(
                uiState = focusUiState,
                workspaces = workspaces,
                onBack = { screenState = ScreenState.MAIN },
                onStartOrResume = { focusViewModel.startOrResume() },
                onPause = { focusViewModel.pause() },
                onReset = { focusViewModel.reset() },
                onSkip = { focusViewModel.skipToNextPhase() },
                onSelectPhase = { focusViewModel.selectPhase(it) },
                onSelectWorkspace = { focusViewModel.selectWorkspace(it) },
                onUpdateTopicName = { focusViewModel.updateTopicName(it) },
                onFinishAndSave = { notes -> focusViewModel.finishAndSave(notes) },
                onUpdateSettings = { focusViewModel.updateSettings(it) },
                onDeleteSession = { focusViewModel.deleteSession(it) },
                onClearStatusMessage = { focusViewModel.clearStatusMessage() },
                onRecommendationAction = { action ->
                    when (action.type) {
                        PostFocusActionType.GENERATE_QUIZ,
                        PostFocusActionType.REVIEW_FLASHCARDS -> {
                            if (action.targetWorkspaceId.isNotBlank()) {
                                repository.setCurrentWorkspace(action.targetWorkspaceId)
                                focusViewModel.selectWorkspace(action.targetWorkspaceId)
                            }
                            screenState = ScreenState.QUIZ_CREATION
                        }
                        PostFocusActionType.READ_DOCUMENT -> {
                            if (action.targetWorkspaceId.isNotBlank()) {
                                repository.setCurrentWorkspace(action.targetWorkspaceId)
                                focusViewModel.selectWorkspace(action.targetWorkspaceId)
                                currentNavDestination = NavDestination.COURSES
                            }
                            screenState = ScreenState.MAIN
                        }
                        PostFocusActionType.TAKE_BREAK -> {
                            if (!focusUiState.isTimerActive) {
                                focusViewModel.selectPhase(com.example.model.FocusPhase.SHORT_BREAK)
                            }
                        }
                    }
                },
                onRequestNotificationPermission = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            )
        }

        ScreenState.MAIN -> {
            Scaffold(
                topBar = {
                    LearnovaTopBar(
                        isAmharic = isAmharic,
                        aiStatusText = inferenceMode.badge,
                        studentName = currentUser?.fullName ?: "Student",
                        onToggleLanguage = { isAmharic = !isAmharic },
                        onOpenSettings = { screenState = ScreenState.SETTINGS },
                        onOpenModelManager = { screenState = ScreenState.MODEL_MANAGER },
                        onOpenProfile = { screenState = ScreenState.PROFILE }
                    )
                },
                bottomBar = {
                    LearnovaBottomBar(
                        currentDestination = currentNavDestination,
                        isAmharic = isAmharic,
                        onNavigate = { dest -> currentNavDestination = dest }
                    )
                }
            ) { innerPadding ->
                Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                    when (currentNavDestination) {
                        NavDestination.HOME -> {
                            HomeScreen(
                                workspaces = workspaces,
                                inferenceMode = inferenceMode,
                                studentName = currentUser?.fullName.orEmpty(),
                                onSelectInferenceMode = { repository.setInferenceMode(it) },
                                onRunQuery = { text ->
                                    repository.sendMessage(text)
                                    currentNavDestination = NavDestination.AI_TUTOR
                                },
                                onOpenWorkspace = { wsId ->
                                    repository.setCurrentWorkspace(wsId)
                                    currentNavDestination = NavDestination.COURSES
                                },
                                onOpenCourses = {
                                    currentNavDestination = NavDestination.COURSES
                                },
                                onOpenModelManager = { screenState = ScreenState.MODEL_MANAGER },
                                onOpenQuizCreation = { screenState = ScreenState.QUIZ_CREATION },
                                onOpenChat = { currentNavDestination = NavDestination.AI_TUTOR },
                                onStartQuickQuiz = { wsId, count, difficulty ->
                                    repository.setCurrentWorkspace(wsId)
                                    repository.generateQuiz("Quick Quiz", count, difficulty)
                                    screenState = ScreenState.QUIZ_ATTEMPT
                                },
                                focusDailySummary = focusUiState.dailySummary,
                                activeFocusPhase = if (focusUiState.isTimerActive) focusUiState.phase else null,
                                activeFocusRemainingText = if (focusUiState.isTimerActive) focusUiState.formattedRemaining else null,
                                isFocusTimerRunning = focusUiState.status == com.example.model.TimerStatus.RUNNING,
                                onOpenFocusMode = {
                                    if (!focusUiState.isTimerActive && focusUiState.selectedWorkspaceId.isBlank() && currentWorkspaceId.isNotBlank()) {
                                        focusViewModel.selectWorkspace(currentWorkspaceId)
                                    }
                                    screenState = ScreenState.FOCUS_MODE
                                }
                            )
                        }

                        NavDestination.COURSES -> {
                            val wsCoroutineScope = rememberCoroutineScope()
                            WorkspacesScreen(
                                workspaces = workspaces,
                                onOpenWorkspace = { wsId ->
                                    repository.setCurrentWorkspace(wsId)
                                    screenState = ScreenState.DOCUMENT_VIEWER
                                },
                                onAskAI = { wsId ->
                                    repository.setCurrentWorkspace(wsId)
                                    currentNavDestination = NavDestination.AI_TUTOR
                                },
                                onCreateWorkspace = { title, code, category, desc, year, sem, uris ->
                                    wsCoroutineScope.launch {
                                        val ws = repository.createWorkspace(title, code, category, desc, year, sem)
                                        repository.setCurrentWorkspace(ws.id)
                                        if (uris.isNotEmpty()) {
                                            var successCount = 0
                                            val errors = mutableListOf<String>()
                                            for (uri in uris) {
                                                runCatching {
                                                    context.contentResolver.takePersistableUriPermission(
                                                        uri,
                                                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                                                    )
                                                }
                                                val readResult = AttachmentTextReader.read(context, uri)
                                                when (readResult) {
                                                    is AttachmentReadResult.Success -> {
                                                        val tempId = "doc_${System.currentTimeMillis()}"
                                                        val savedFile = AttachmentTextReader.copyUriToInternalStorage(
                                                            context, uri, tempId, readResult.fileName
                                                        )
                                                        repository.importDocument(
                                                            workspaceId = ws.id,
                                                            title = readResult.title,
                                                            content = readResult.content,
                                                            fileType = readResult.fileType,
                                                            fileName = readResult.fileName,
                                                            localFilePath = savedFile?.absolutePath.orEmpty(),
                                                            fileSizeBytes = readResult.sizeBytes
                                                        )
                                                        successCount++
                                                    }
                                                    is AttachmentReadResult.Error -> {
                                                        errors.add("${readResult.fileName}: ${readResult.message}")
                                                    }
                                                }
                                            }
                                            if (errors.isEmpty()) {
                                                Toast.makeText(context, "Course '${ws.title}' created with $successCount attached material(s)!", Toast.LENGTH_LONG).show()
                                            } else {
                                                Toast.makeText(context, "Course '${ws.title}' created ($successCount materials imported).\nErrors:\n${errors.joinToString("\n")}", Toast.LENGTH_LONG).show()
                                            }
                                        } else {
                                            Toast.makeText(context, "Course '${ws.title}' ($code) created!", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                                onUpdateWorkspace = { id, title, code, category, desc, year, sem ->
                                    wsCoroutineScope.launch {
                                        repository.updateWorkspace(id, title, code, category, desc, year, sem)
                                        Toast.makeText(context, "Course updated!", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                onDeleteWorkspace = { id ->
                                    wsCoroutineScope.launch {
                                        repository.deleteWorkspace(id)
                                        Toast.makeText(context, "Course deleted. Files moved to Uncategorized.", Toast.LENGTH_LONG).show()
                                    }
                                }
                            )
                        }

                        NavDestination.AI_TUTOR -> {
                             val activeWs = workspaces.firstOrNull { it.id == currentWorkspaceId }
                            val chatScope = rememberCoroutineScope()
                            val requiresOnlinePerm by repository.requiresOnlinePermission.collectAsState()
                            val isGenerating by repository.isGenerating.collectAsState()
                            ChatScreen(
                                messages = chatMessages,
                                availableDocuments = currentDocuments,
                                currentWorkspaceTitle = activeWs?.title ?: "AI Tutor",
                                inferenceMode = inferenceMode,
                                requiresOnlinePermission = requiresOnlinePerm,
                                isGenerating = isGenerating,
                                onGrantOnlinePermission = { repository.grantOnlinePermission(it) },
                                onSendMessage = { text -> repository.sendMessage(text, emptyList()) },
                                onSendMessageWithSelectedDocs = { text, docIds -> repository.sendMessage(text, docIds) },
                                onSendMessageWithAttachment = { text, attachment ->
                                    repository.sendMessageWithAttachment(text, attachment)
                                },
                                onJumpToSlide = { slide ->
                                    screenState = ScreenState.DOCUMENT_VIEWER
                                },
                                onDeleteCurrentChat = {
                                    chatScope.launch {
                                        repository.deleteCurrentChat(currentWorkspaceId)
                                        Toast.makeText(context, "Chat deleted.", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                onRenameChat = { newTitle ->
                                    chatScope.launch {
                                        repository.renameChat(currentWorkspaceId, newTitle)
                                        Toast.makeText(context, "Chat renamed!", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                onNewChat = {
                                    chatScope.launch {
                                        repository.createNewChat()
                                        Toast.makeText(context, "Started new chat.", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                onClearAllHistory = {
                                    chatScope.launch {
                                        repository.clearAllChatHistory()
                                        Toast.makeText(context, "All chat history cleared.", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            )
                        }

                        NavDestination.STUDY_TOOLS -> {
                            StudyModeScreen(
                                workspaces = workspaces,
                                onExplainTopic = { wsId, topic ->
                                    repository.setCurrentWorkspace(wsId)
                                    repository.explainTopic(wsId, topic)
                                },
                                onSummarizeNotes = { wsId ->
                                    repository.setCurrentWorkspace(wsId)
                                    repository.summarizeWorkspace(wsId)
                                },
                                onStartQuiz = { wsId, count, difficulty ->
                                    repository.setCurrentWorkspace(wsId)
                                    repository.generateQuiz("Study Quiz", count, difficulty)
                                    screenState = ScreenState.QUIZ_ATTEMPT
                                },
                                onOpenCourses = {
                                    currentNavDestination = NavDestination.COURSES
                                },
                                onOpenFocusMode = { wsId ->
                                    if (wsId.isNotBlank() && !focusUiState.isTimerActive) {
                                        focusViewModel.selectWorkspace(wsId)
                                    }
                                    screenState = ScreenState.FOCUS_MODE
                                }
                            )
                        }

                        NavDestination.PROFILE -> {
                            ProfileScreen(
                                authRepository = authRepository,
                                onBack = { currentNavDestination = NavDestination.HOME },
                                onLogout = { screenState = ScreenState.LOGIN },
                                onOpenSettings = { screenState = ScreenState.SETTINGS }
                            )
                        }
                    }
                }
            }
        }
    }
}
