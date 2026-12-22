# Current Architecture: Learnova

## 1. Overview
The current architecture of Learnova is a monolithic Android application structured primarily around Jetpack Compose UI components, an Activity-centric setup (`MainActivity`), direct repository instantiation, and Room database persistence.

```mermaid
graph TD
    UI[Jetpack Compose UI Screens] --> VM[ViewHolders / StateFlows]
    VM --> Repo[LearnovaRepository]
    Repo --> Room[Room Database / SQLite]
    Repo --> AI[Needle3Runtime & RAGEngine]
    AI --> Model[ModelManager]
```

## 2. Component Breakdown

### A. Presentation Layer
- **Framework:** Jetpack Compose with Material 3.
- **State Management:** `StateFlow` and `mutableStateOf` within ViewModels and screen Composables.
- **Navigation:** Jetpack Navigation Compose (`rememberNavController()`).

### B. Domain & Business Logic
- **Business Rules:** Contained in utility objects (`StudyAlgorithms`, `RAGEngine`, `TextPipeline`, `Bm25Retriever`).
- **Decoupling:** Lacks a strict Use Case (Interactors) layer; Composables and ViewModels interact directly with repositories and runtime objects.

### C. Data & Persistence
- **Local Database:** Room database (`LearnovaDatabase`) with entities for workspaces, documents, chunks, chat messages, and quizzes.
- **Repositories:** `LearnovaRepository` acts as the central data access point, managing both local database calls and seeded sample fixtures.

### D. AI & Infrastructure
- **RAG Engine:** Chunks text by document page/slide markers and performs keyword matching.
- **Inference Runtime:** `Needle3Runtime` handles device capability audits (ARM64, RAM) and provides text generation stubs.
- **Model Management:** `ModelManager` tracks model installation state through reactive flows.

## 3. Architectural Bottlenecks & Coupling
1. **Direct Instantiation:** Repositories and AI engines are frequently instantiated or referenced without Dependency Injection (such as Hilt).
2. **Seeded Data Dependency:** Screens rely heavily on seeded sample data when database tables are empty, making cold starts feel non-deterministic.
3. **Inference Coupling:** UI screens call static runtime methods (`Needle3Runtime.streamAcademicInference`) rather than going through a reactive AI repository boundary.
