# Implementation Roadmap: Learnova

## Phase 1: Foundation & Architecture Refactoring (Current Phase)
- Complete project code inventory and technical audit.
- Establish Clean Architecture documentation and design specifications.
- Verify build stability and test suite integrity.

## Phase 2: Document Intelligence & RAG Pipeline
- Implement robust PDF (`PdfRenderer`), DOCX, and TXT text extraction.
- Upgrade `RAGEngine` with BM25 + Vector embedding hybrid retrieval.
- Implement strict source citation validation and "not in your notes" refusal logic.

## Phase 3: Real On-Device AI Engine Integration
- Integrate LiteRT-LM runtime API for real offline model inference.
- Replace simulated `ModelManager` downloads with actual model weight file downloading, integrity checks, and storage management.
- Wire token streaming directly to UI Chat screens.

## Phase 4: Learning Tools & Dynamic Quizzes
- Implement dynamic quiz and flashcard generation from imported notes.
- Integrate spaced repetition (SM-2) scheduling algorithms into the Study module.

## Phase 5: Learning Analytics & Progress Tracking
- Implement real study session tracking, quiz scoring metrics, and weak-topic identification.

## Phase 6: Privacy Center & Hybrid Cloud Router
- Build comprehensive Privacy Center for data deletion and cloud consent management.
- Implement Hybrid AI Router ensuring local-first default with secure opt-in cloud fallback.

## Phase 7: Polish, Testing & Desktop Readiness
- Comprehensive unit, integration, and UI testing across Android devices.
- Finalize KMP-ready domain abstractions for future desktop support.
