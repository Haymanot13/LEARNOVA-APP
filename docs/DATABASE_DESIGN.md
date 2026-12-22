# Database Design & Migration Strategy: Learnova

## 1. Room Database Architecture (`LearnovaDatabase`)
Learnova uses Room (SQLite) as the local persistence layer for offline-first operation.

```mermaid
classDiagram
    class WorkspaceEntity {
        +String workspaceId
        +String title
        +String description
        +Long createdAt
    }
    class DocumentEntity {
        +String documentId
        +String workspaceId
        +String title
        +String filePath
        +Int pageCount
    }
    class DocumentChunkEntity {
        +String chunkId
        +String documentId
        +String workspaceId
        +Int pageNumber
        +String text
    }
    class ChatMessageEntity {
        +String messageId
        +String workspaceId
        +String sender
        +String text
        +Long timestamp
    }
    class QuizEntity {
        +String quizId
        +String workspaceId
        +String title
        +String questionsJson
    }

    WorkspaceEntity --> DocumentEntity : contains
    DocumentEntity --> DocumentChunkEntity : chunks
    WorkspaceEntity --> ChatMessageEntity : messages
    WorkspaceEntity --> QuizEntity : quizzes
```

## 2. Entity Summary
- **WorkspaceEntity:** Groups academic subjects and materials.
- **DocumentEntity:** Represents imported PDFs, DOCX, or text notes.
- **DocumentChunkEntity:** Individual text segments indexed for RAG retrieval.
- **ChatMessageEntity:** Persistent conversation history with AI tutor.
- **QuizEntity & QuizAttemptEntity:** Generated quizzes and student performance records.
- **CachedMaterialEntity & MaterialDownloadEntity:** Offline sync and download management.
- **StudentMaterialStateEntity:** Reading progress and bookmarks.

## 3. Migration Strategy
- **Migration 1 -> 2:** Added `cached_materials`, `material_downloads`, `student_material_state`, and `pending_material_sync` tables.
- **Future Migrations:** Must be written as explicit `Migration(n, n+1)` objects without relying on destructive fallback (`fallbackToDestructiveMigration`), protecting user academic data.
