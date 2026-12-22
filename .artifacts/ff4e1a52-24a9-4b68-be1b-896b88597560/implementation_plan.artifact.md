# Course & Chapter Material Organization Implementation Plan (Updated)

Organize course materials by course and chapter with dynamic course management, file upload course/chapter selection, semester grouping, Uncategorized handling, and AI Tutor chapter filtering.

## User Review Required

> [!IMPORTANT]
> - **Room Migration (4 -> 5)**: Adds `chapterNumber INTEGER NOT NULL DEFAULT 1` and semester/year fields to workspaces/documents safely without dropping tables.
> - **Uncategorized Group**: Handles existing files and deleted course files by moving/grouping them under an "Uncategorized" course.
> - **Semester Grouping**: Organizes courses by current semester first, with older semesters under "Previous semesters".
> - **UI Polish**: Removes fixed horizontal filters, fixes cut-off "+" button, language toggle wrapping, and adapts tabs.

## Proposed Changes

### Database & Models
#### [MODIFY] [Entities.kt](file:///C:/Users/user/AndroidStudioProjects/LEARNOVA/app/src/main/java/com/example/data/db/Entities.kt)
- Add `chapterNumber: Int = 1` to `DocumentEntity`.
- Add `academicYear: String = "2026"` and `semester: String = "Semester II"` to `WorkspaceEntity`.

#### [MODIFY] [LearnovaDatabase.kt](file:///C:/Users/user/AndroidStudioProjects/LEARNOVA/app/src/main/java/com/example/data/db/LearnovaDatabase.kt)
- Increment database version to `5`.
- Add `MIGRATION_4_5` executing `ALTER TABLE documents ADD COLUMN chapterNumber INTEGER NOT NULL DEFAULT 1` and workspace columns.

### UI & Workspaces / Materials Screen
#### [MODIFY] [WorkspacesScreen.kt](file:///C:/Users/user/AndroidStudioProjects/LEARNOVA/app/src/main/java/com/example/ui/screens/WorkspacesScreen.kt)
- Remove fixed horizontal filter chips (All Courses, Core Modules, etc.).
- Display custom-named courses in a vertical list with chapter/file counts.
- Add course dialog with editable year and semester.
- Group courses: current semester first, older semesters under "Previous semesters".
- Course menu: Rename (keeps chapters) and Delete (confirmation dialog, moves files to "Uncategorized").
- Fix top "+" button cut-off and language toggle wrapping.

#### [MODIFY] [DocumentViewerScreen.kt](file:///C:/Users/user/AndroidStudioProjects/LEARNOVA/app/src/main/java/com/example/ui/screens/DocumentViewerScreen.kt)
- "Upload chapter" button on course page allowing chapter number selection and file upload.
- List documents sorted by chapter number (1, 2, ...).

#### [MODIFY] [ChatScreen.kt](file:///C:/Users/user/AndroidStudioProjects/LEARNOVA/app/src/main/java/com/example/ui/screens/ChatScreen.kt)
- Allow picking a course and specific chapters to ask about in AI Tutor.

## Verification Plan

### Automated Tests
- Run Gradle unit tests (`./gradlew :app:testDebugUnitTest`).

### Manual Verification
- Test course add, rename (keeping chapters), and delete (moving files to Uncategorized with confirmation).
- Test semester grouping (current vs previous).
- Test document upload with chapter number selection.
- Test AI Tutor course & chapter filtering.
