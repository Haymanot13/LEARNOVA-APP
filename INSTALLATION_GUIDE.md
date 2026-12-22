# LEARNOVA — Installation & Deployment Guide

## System Requirements
- Android Studio Ladybug or newer
- Android SDK 34 (Compile & Target)
- Minimum Android Version: Android 8.0 (API level 26)
- Recommended: Android 14+ with NPU hardware acceleration

## Building from Source
1. Clone or open the project in Android Studio.
2. Synchronize Gradle project files.
3. Run unit tests:
   ```bash
   ./gradlew :app:testDebugUnitTest
   ```
4. Build debug APK:
   ```bash
   ./gradlew :app:assembleDebug
   ```
5. Install onto connected Android device or emulator:
   ```bash
   ./gradlew :app:installDebug
   ```
