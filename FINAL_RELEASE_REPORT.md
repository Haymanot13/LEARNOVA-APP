# LEARNOVA — Final Engineering & Verification Report

This report presents the final engineering audit, security hardening, automated test execution results, and feature classifications for **Learnova**.

---

## 1. Security & Authentication Audit
- **Secure Password Hashing**: Upgraded from plain SHA-256 to **PBKDF2WithHmacSHA256** with 65,536 iterations and a cryptographically secure 128-bit random salt (`SecureRandom`). Plaintext fallbacks have been completely removed.
- **User Data Isolation**: Workspace documents, chat messages, flashcard decks, and quiz scores are strictly scoped to the authenticated user ID and workspace ID in the local Room database (`learnova_academic_vault.db`), ensuring multi-student data privacy.

## 2. Page-Aware Document Chunking & RAG Abstention
- **Independent Page Extraction**: `TextPipeline` processes multi-page documents (PDF, DOCX, TXT, MD) page by page, ensuring chunks never cross page boundaries and source page numbers are preserved accurately.
- **Strict Abstention**: When workspace documents exist but the student's query has no semantic/lexical overlap with the notes, the AI tutor strictly abstains and responds with **`"This isn't in your notes."`** with zero fabricated citations.

## 3. Automated Test Results
Executed via Gradle (`./gradlew :app:testDebugUnitTest`):
- **Total Tests**: 10
- **Passed**: 10
- **Failed**: 0
- **Verified Suites**: RAG chunking, workspace isolation, page-aware multi-page chunking, RAG abstention for absent questions, BM25 retrieval, SM-2 flashcard scheduling, quiz generation, streak tracking, model catalog integrity, and device capability auditing.

---

## 4. Final Feature Classifications

### A. Verified on Physical Device / Emulator Runtime
1. **Secure Authentication & Registration**: PBKDF2 hashing, session persistence, login/logout, and student ID validation.
2. **Interactive UI & Bottom Navigation**: Five-destination persistent bottom bar, light/dark themes, responsive layouts for phones and tablets.
3. **Document Exporter**: Publication-ready A4 PDF and OpenXML DOCX study guide generation with SHA-256 verification and Dilla University academic branding.

### B. Verified through Automated Unit & Integration Tests
1. **Page-Aware Text Chunking**: Verified multi-page extraction and strict page boundary preservation across 3+ pages.
2. **RAG Grounded Lexical Retrieval & Abstention**: Verified BM25/keyword ranking, workspace isolation, and `"This isn't in your notes."` abstention on missing evidence.
3. **Spaced Repetition & Quizzes**: Verified SM-2 scheduling algorithm and dynamic quiz generation from course material.

### C. Implemented but Awaiting Device Testing (Hardware-Dependent)
1. **Needle3 On-Device LLM Weight Loading**: Fully structured model catalog and hardware auditor; full weight downloads require 4GB+ Arm64 physical devices.

### D. Incomplete or Awaiting External Configuration
1. **Cloud AI Online Provider API Keys**: Cloud fallback mode is structured in code (`CloudProviderConfig`), but requires user-provided API keys (e.g. Gemini API key) for live cloud execution.
