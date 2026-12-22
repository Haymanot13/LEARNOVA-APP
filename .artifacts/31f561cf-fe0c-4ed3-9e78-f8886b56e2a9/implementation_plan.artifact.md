# Implementation Plan - Online AI Mode & Slide Search Fix

Add an optional "Online AI" mode using the Gemini API via Firebase AI Logic, and fix slide search so "time parameters" retrieves slide 20.

## User Review Required

- **API Key & Backend**: Uses Firebase AI Logic (`Firebase.ai` with Gemini Developer API backend) which securely connects to Gemini without storing any API keys in the APK or Git.
- **Model Name**: Defaults to `gemini-3.8-flash` and is fully configurable in settings.
- **Student Permission**: Requires student permission confirmation before the first online request.
- **Privacy & Badges**: In Online AI mode, "Zero-Cloud Execution" and "No data leaves your phone" callouts are removed, replaced by "Online AI" indicators.

## Proposed Changes

### 1. Slide Search Fix (`RAGEngine.kt`, `LearnovaUnitTest.kt`)
- **[MODIFY] [RAGEngine.kt](file:///C:/Users/user/AndroidStudioProjects/LEARNOVA/app/src/main/java/com/example/ai/RAGEngine.kt)**: Update `chunkDocumentText` so that slide header lines (e.g. `Slide 20: Time parameters`) retain text following the slide number rather than discarding it with `continue`.
- **[MODIFY] [LearnovaUnitTest.kt](file:///C:/Users/user/AndroidStudioProjects/LEARNOVA/app/src/test/java/com/example/LearnovaUnitTest.kt)**: Add unit test verifying that searching for `"time parameters"` successfully retrieves Slide 20.

### 2. App Check & Firebase AI Logic Integration (`MainActivity.kt`, `LearnovaRepository.kt`, `AcademicModels.kt`)
- **[MODIFY] [AcademicModels.kt](file:///C:/Users/user/AndroidStudioProjects/LEARNOVA/app/src/main/java/com/example/model/AcademicModels.kt)**: Update `CloudProviderConfig` default model name to `gemini-3.8-flash`.
- **[MODIFY] [MainActivity.kt](file:///C:/Users/user/AndroidStudioProjects/LEARNOVA/app/src/main/java/com/example/MainActivity.kt)**: Initialize Firebase App Check with `DebugAppCheckProviderFactory` for Firebase AI Logic security.
- **[MODIFY] [LearnovaRepository.kt](file:///C:/Users/user/AndroidStudioProjects/LEARNOVA/app/src/main/java/com/example/data/repository/LearnovaRepository.kt)**:
  - Add state/flow for online permission tracking (`hasOnlinePermission`).
  - Implement cloud inference in `sendMessage()` using `Firebase.ai(GenerativeBackend.googleAI()).generativeModel(cloudConfig.providerName)`.
  - Send only user question and retrieved slides with slide numbers.
  - Instruct the model to answer strictly from the slides, in simple English, and abstain if missing.
  - Check `ConnectivityObserver` for offline status and catch API errors gracefully.

### 3. UI & Permission Prompts (`ChatScreen.kt`, `LearnovaApp.kt`)
- **[MODIFY] [ChatScreen.kt](file:///C:/Users/user/AndroidStudioProjects/LEARNOVA/app/src/main/java/com/example/ui/screens/ChatScreen.kt)**:
  - Add online permission confirmation dialog before sending the first online request.
  - Display "Online AI" or "On-device" on each answer message.
  - Remove "Zero-Cloud" and "No data leaves your phone" labels when in online mode.
  - Show clear error/offline banners if offline or over quota.

## Verification Plan

### Automated Tests
- Run unit tests: `gradle_build("app:testDebugUnit")`

### Manual Verification
- Test on connected Android device in both online and offline modes.
- Verify slide retrieval for "time parameters" returning slide 20.
- Verify online permission prompt and badge toggles.
