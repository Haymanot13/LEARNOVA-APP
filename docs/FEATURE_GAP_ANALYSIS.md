# Feature Gap Analysis: Learnova

| Module / Feature | Current Implementation Status | Gaps & Deficiencies | Target Requirement |
| --- | --- | --- | --- |
| **1. Academic Workspace** | Partial (Room tables + UI screens) | Seeded fixtures dominate; workspace CRUD needs refinement. | Full offline workspace management with custom tagging. |
| **2. Document Intelligence** | Partial (`AttachmentTextReader` & `RAGEngine`) | Basic text extraction; lacks robust PDF parsing and OCR fallback. | Full PDF/DOCX/TXT import with page-table indexing. |
| **3. AI Learning Tutor** | Simulated (`Needle3Runtime` returns static AVL text) | Hardcoded answers; no real LLM token generation. | Real on-device model token streaming with context grounding. |
| **4. Local AI Engine** | Simulated (`ModelManager` download progress with delay) | Catalog displays mock states; no actual model file downloader or verifier. | Real model weight downloads, checksum verification, and LiteRT-LM runtime. |
| **5. RAG Engine** | Partially Implemented (`RAGEngine` keyword scoring) | Keyword matching only; lacks dense vector embeddings and semantic search. | Hybrid BM25 + Vector Embedding retrieval with source citation validation. |
| **6. Hybrid AI Router** | Missing | No cloud AI routing toggle or explicit consent dialog. | User-controlled toggle between Local-First and Optional Cloud (Gemini API). |
| **7. Learning Tools** | Partial (`StudyAlgorithms` SM-2 stub) | Quizzes use hardcoded questions; flashcards lack full spaced repetition integration. | Dynamic quiz generation from notes and active recall flashcards. |
| **8. Learning Analytics** | Missing | Analytics screens display mock stats. | Real tracking of study sessions, quiz accuracy, and weak-topic identification. |
| **9. Privacy Center** | Partial (Settings screen toggles) | Toggles do not persist or enforce data boundaries. | Full privacy dashboard with local data purge and cloud export controls. |
| **10. Optional Cloud Sync** | Structure present, unconfigured | Firebase services are declared in build.gradle but unused. | Optional encrypted cloud backup and Firebase Auth synchronization. |
