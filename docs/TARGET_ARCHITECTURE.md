# Target Architecture: Learnova

## 1. Vision & Goals
The target architecture for Learnova transitions the codebase from a prototype monolith to a robust **Clean Architecture + MVVM** design, optimized for offline-first AI processing, strict privacy boundaries, and future **Desktop support (Kotlin Multiplatform / Compose Multiplatform)**.

```mermaid
graph TD
    subgraph Presentation Layer
        UI[Jetpack Compose UI]
        VM[ViewModels & UI State]
    end

    subgraph Domain Layer
        UC[Use Cases / Interactors]
        Models[Domain Models]
    end

    subgraph Data & AI Layer
        Repo[Repository Implementations]
        LocalDB[(Room / SQLite)]
        AI[LiteRT-LM / RAG Engine]
        Cloud[Optional Cloud Router]
    end

    UI --> VM
    VM --> UC
    UC --> DomainModels
    UC --> Repo
    Repo --> LocalDB
    Repo --> AI
    Repo --> Cloud
```

## 2. Layer Definitions

### A. Presentation Layer (UI & ViewModels)
- Pure Jetpack Compose UI observing immutable UI State Flows from ViewModels.
- Zero direct database or raw AI runtime calls.

### B. Domain Layer (Use Cases & Business Rules)
- Plain Kotlin modules containing business use cases (e.g., `QueryAcademicWorkspaceUseCase`, `GenerateQuizUseCase`, `RunSpacedRepetitionUseCase`).
- Platform-agnostic domain models.

### C. Data & Infrastructure Layer (Repositories & Data Sources)
- Repository interfaces defined in Domain, implemented in Data.
- Room database data sources, local file system data sources, and AI runtime adapters.

## 3. Future Desktop Readliness
To prepare for potential future Desktop (macOS, Windows, Linux) deployment via Kotlin Multiplatform (KMP) and Compose Multiplatform:
1. **Strict separation:** Domain logic and Use Cases must remain 100% pure Kotlin with zero Android framework dependencies (`android.*`).
2. **Platform Abstractions:** File I/O, database drivers, and on-device AI runtime bindings must be exposed through expect/actual or interface injections.
3. **DI Foundation:** Introduce Hilt (or Kotlin-inject) to decouple platform-specific initializations.
