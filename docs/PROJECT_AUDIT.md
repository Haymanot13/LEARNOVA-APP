# Project Audit: Learnova

## 1. Executive Summary
Learnova is an offline-first AI learning companion designed for Android (with future desktop compatibility in mind). This audit inspects the existing codebase to distinguish fully realized functionality from simulated prototypes, placeholder classes, and hardcoded demonstration fixtures.

## 2. Project Identity & Build Configuration
- **Project Name:** Learnova
- **Application ID:** `com.aistudio.learnova.academic`
- **Package Namespace:** `com.example`
- **AGP Version:** 9.5.3
- **Kotlin Version:** 2.2.10
- **Compile SDK:** 36 (minorApiLevel 1)
- **Min SDK:** 24
- **Target SDK:** 36
- **Build System:** Gradle with Kotlin DSL (`build.gradle.kts`), KSP for Room.

## 3. Codebase Inventory by Layer

### Presentation & UI Layer (`com.example.ui`)
- **Main Entry:** [MainActivity.kt](file:///C:/Users/user/AndroidStudioProjects/LEARNOVA/app/src/main/java/com/example/MainActivity.kt)
- **Navigation & Shell:** [LearnovaApp.kt](file:///C:/Users/user/AndroidStudioProjects/LEARNOVA/app/src/main/java/com/example/ui/LearnovaApp.kt) (5 main bottom destinations: Home, Workspaces/Courses, Chat/AI Tutor, Study, Library/Model Manager).
- **Screens:** HomeScreen, WorkspacesScreen, ChatScreen, StudyModeScreen, ModelManagerScreen, MaterialLibraryScreen, DocumentViewerScreen, QuizCreationScreen, QuizAttemptScreen, QuizResultScreen, ProfileScreen, SettingsScreen, OnboardingScreen, ExportCenterScreen.
- **Design System:** Jetpack Compose Material 3 with custom color palette ([Color.kt](file:///C:/Users/user/AndroidStudioProjects/LEARNOVA/app/src/main/java/com/example/ui/theme/Color.kt), [Theme.kt](file:///C:/Users/user/AndroidStudioProjects/LEARNOVA/app/src/main/java/com/example/ui/theme/Theme.kt), [Type.kt](file:///C:/Users/user/AndroidStudioProjects/LEARNOVA/app/src/main/java/com/example/ui/theme/Type.kt)).

### Domain & Core Logic Layer (`com.example.core`, `com.example.model`)
- [AcademicModels.kt](file:///C:/Users/user/AndroidStudioProjects/LEARNOVA/app/src/main/java/com/example/model/AcademicModels.kt): Data models for courses, workspaces, documents, chunks, quiz questions, flashcards, and citations.
- [TextPipeline.kt](file:///C:/Users/user/AndroidStudioProjects/LEARNOVA/app/src/main/java/com/example/core/TextPipeline.kt): Document text preprocessing and normalization.
- [Bm25Retriever.kt](file:///C:/Users/user/AndroidStudioProjects/LEARNOVA/app/src/main/java/com/example/core/Bm25Retriever.kt): Keyword-based BM25 relevance ranking.
- [StudyAlgorithms.kt](file:///C:/Users/user/AndroidStudioProjects/LEARNOVA/app/src/main/java/com/example/core/StudyAlgorithms.kt): Spaced repetition (SM-2) calculations and quiz scoring.

### AI & RAG Layer (`com.example.ai`)
- [ModelManager.kt](file:///C:/Users/user/AndroidStudioProjects/LEARNOVA/app/src/main/java/com/example/ai/ModelManager.kt): Manages local model catalog (Needle3, Needle3-Mini, BGE-Micro, Needle3-Vision). *Note: Download is currently simulated with coroutine delays.*
- [Needle3Runtime.kt](file:///C:/Users/user/AndroidStudioProjects/LEARNOVA/app/src/main/java/com/example/ai/Needle3Runtime.kt): Device audit (ARM64, RAM, NPU check) and inference stub. *Note: Answers are hardcoded to AVL tree explanations regardless of prompt.*
- [RAGEngine.kt](file:///C:/Users/user/AndroidStudioProjects/LEARNOVA/app/src/main/java/com/example/ai/RAGEngine.kt): Document chunking by page/slide markers and keyword retrieval.

### Data & Persistence Layer (`com.example.data`, `com.example.data.db`)
- [LearnovaDatabase.kt](file:///C:/Users/user/AndroidStudioProjects/LEARNOVA/app/src/main/java/com/example/data/db/LearnovaDatabase.kt): Room database (`learnova_academic_vault.db`) version 2 with migrations.
- [Entities.kt](file:///C:/Users/user/AndroidStudioProjects/LEARNOVA/app/src/main/java/com/example/data/db/Entities.kt) & [Daos.kt](file:///C:/Users/user/AndroidStudioProjects/LEARNOVA/app/src/main/java/com/example/data/db/Daos.kt): Tables for workspaces, documents, chunks, chat messages, quizzes, cached materials, downloads, and student sync state.
- [LearnovaRepository.kt](file:///C:/Users/user/AndroidStudioProjects/LEARNOVA/app/src/main/java/com/example/data/repository/LearnovaRepository.kt): Repository coordinating database access and seeded sample data.
- [AttachmentTextReader.kt](file:///C:/Users/user/AndroidStudioProjects/LEARNOVA/app/src/main/java/com/example/data/repository/AttachmentTextReader.kt): Document reading utilities for PDF, DOCX, TXT.

### Export Layer (`com.example.export`)
- [DocumentExporter.kt](file:///C:/Users/user/AndroidStudioProjects/LEARNOVA/app/src/main/java/com/example/export/DocumentExporter.kt): Generates PDF and DOCX exports for notes and study guides.

## 4. Implementation Status Classification
1. **Fully Implemented:**
   - Room database schema, DAOs, and migration v1 -> v2.
   - Compose Material 3 navigation shell, dark/light themes, and screen layouts.
   - Document chunking logic (`RAGEngine`) and BM25 retriever stub.
   - Spaced repetition interval calculations (`StudyAlgorithms`).
   - Document export infrastructure (`DocumentExporter`).
2. **Partially Implemented:**
   - Attachment text reader (basic parsing, needs robust SAF integration).
   - Repository data flow (seeded fixtures present, needs full reactive binding).
3. **Simulated / Placeholder:**
   - Model downloads in `ModelManager` (uses coroutine `delay` and increments progress without actual file I/O).
   - LLM inference in `Needle3Runtime` (returns static AVL tree essay regardless of prompt).
4. **Missing:**
   - Real LiteRT-LM model execution engine and weight loading.
   - Actual vector embedding generation via ONNX/LiteRT embedding models.
   - Full offline sync queue processing in WorkManager.

## 5. Baseline Build & Test Results
- **Build Status:** PASSED (`:app:assembleDebug` completed successfully).
- **Unit Tests:** PASSED (6 passed, 0 failed).
