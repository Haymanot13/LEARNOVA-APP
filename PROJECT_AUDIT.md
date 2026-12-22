# LEARNOVA project audit

Audit date: 2026-11-26. Scope: the opened Android Studio project at the repository root. This file records the baseline before the functional rebuild and is updated with what that rebuild changed.

## What the project was

LEARNOVA was a Jetpack Compose prototype branded as an academic assistant. Package `com.example`. Application id `com.aistudio.learnova.academic`. One module, `:app`. AGP 9.5.3, Kotlin 2.2.10, compileSdk 36, minSdk 24. Room, DataStore, Navigation Compose, Firebase AI (unused at runtime), Retrofit, OkHttp, and Moshi were declared. There was no Hilt graph. `MainActivity` constructed `LearnovaRepository` and `ModelManager` directly.

The interface had five bottom destinations, but the labels and behavior did not match the product:

| Tab | Label in the prototype | What it actually opened |
| --- | --- | --- |
| Home | Home | A dashboard of hardcoded CS-301 / Research Methods cards |
| Courses | Workspaces | Workspace cards. Import showed a toast and did not open a file picker |
| AI Tutor | Chat | Replies from `Needle3Runtime.buildAcademicAnswer`, always about AVL trees |
| Study | Study | Static study cards and a quiz of two predefined AVL questions |
| Library | Library | The model manager, not a document library |

Onboarding existed but the app opened on the main screen. Settings could store a cloud key in memory only.

## Baseline build and tests

Command: `:app:assembleDebug :app:testDebugUnitTest`.

- Unit tests: 6 passed, 0 failed (`ExampleUnitTest`, `ExampleRobolectricTest`, `LearnovaUnitTest`).
- `assembleDebug` failed: `debug.keystore` was missing for the required `debugConfig` signing config (`storePassword` `android`, alias `androiddebugkey`). `./gradlew` was also missing; only `gradle/wrapper/gradle-wrapper.properties` (Gradle 9.6.0) was present. Android Studio's Gradle runner was used for the baseline.
- `google-services.json` is not in the project. The Google Services plugin is set to warn and continue.
- `brand_assets/du_logo.png` was not supplied. `app/src/main/res/drawable/du_logo.png` is already in the project and is the logo the onboarding screen loads. `brand_assets/app_icon_source.png` is present.

A debug keystore matching the existing signing config was generated locally. It is gitignored.

## Working pieces worth keeping

- Compose Material 3 shell, edge-to-edge `MainActivity`, light and dark color schemes.
- Room database `learnova_academic_vault.db` with workspaces, documents, chunks, chat messages, and quizzes.
- `RAGEngine.chunkDocumentText` really split text and detected `Slide N` / `Page N` markers. Workspace isolation in retrieval was real.
- `DocumentExporter` could write a PDF and a DOCX through Android APIs, but the body text was the AVL demo.
- Dilla University strings in `values/strings.xml`, including Amharic `ዲላ ዩኒቨርሲቲ`.
- Bottom bar already had five slots and Amharic labels.

## Fake or misleading behavior (removed or replaced)

These were searched for and were present:

- `professorQuote` and "Prof. Vance" lecture quotes that were not in any imported file.
- `Needle3Runtime.buildAcademicAnswer` returned one AVL-tree essay for every question. `|| true` forced the arm64 check to pass.
- Confidence `98.4` was a constant, not a measurement.
- `ModelManager` animated a download with `delay` and then set `INSTALLED_READY` without a file.
- `defaultCatalog()` marked Needle3 and BGE-Micro installed.
- `LearnovaRepository.seedInitialDataIfEmpty()` inserted CS-301, RM-502, CS-304, and CS-308 plus slide excerpts and a sample chat.
- Quiz generation ignored the requested count and returned two fixed questions. Scores were not stored in Room.
- Home, document viewer, export center, and study screens rendered those fixtures even when the database was empty.
- `LearnovaDatabase` used `fallbackToDestructiveMigration(true)`.

## Incomplete relative to the product promise

No Storage Access Framework import. No PDF, DOCX, TXT, or Markdown extractor. No page table. No BM25 index. No "This isn't in your notes." refusal. No LiteRT-LM (or any) inference. No verified model file. Cloud Firebase AI was a dependency only. No SM-2 flashcards, mistake bank, study sessions, streak, or real progress. No reminder worker. No per-document cloud consent. No English/Amharic string split for the screens (navigation labels were the exception). Chat history lived in a `StateFlow` and was replaced by the sample transcript.

## Security notes

- No API key was hardcoded in Kotlin. The secrets plugin expects a gitignored `.env`.
- Release signing reads `STORE_PASSWORD` and `KEY_PASSWORD` from the environment and is not suitable to commit.
- Internet permission was declared even though the prototype never called a model API.
- Demo citations could have been mistaken for the student's documents. That is a product-integrity failure, not just a UI issue.

## Duplicate and unused dependencies

Camera, Accompanist permissions, and Play Services Location are commented out. Retrofit, Moshi, Firebase AI, and App Check were unused by Kotlin sources. They stay available for the cloud and JSON work. Coil is unused by screens. No second copy of the repository or the RAG engine existed.

## Implementation direction after this audit

Keep the module, application id, Compose shell, and Room file. Replace fabricated answers, seeded courses, and simulated installs. Add real import, BM25 grounding, notes-only answers, an honest LiteRT-LM catalog, Gemini only with a user-supplied key and consent, SM-2, quizzes from imported text, and recorded study stats.
