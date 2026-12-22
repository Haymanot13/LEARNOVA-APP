package com.example.data.material

import com.example.data.db.CachedMaterialEntity
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot

data class LearningMaterial(
    val id: String,
    val title: String,
    val description: String,
    val departmentId: String,
    val courseId: String,
    val academicYear: String,
    val semester: String,
    val fileName: String,
    val fileType: String,
    val fileSize: Long,
    val storagePath: String,
    val uploadedBy: String,
    val createdAt: Long,
    val updatedAt: Long,
    val isPublished: Boolean,
    val departmentName: String = departmentId,
    val courseName: String = courseId
) {
    fun toCache(cachedAt: Long = System.currentTimeMillis()) = CachedMaterialEntity(
        materialId = id,
        title = title,
        description = description,
        departmentId = departmentId,
        departmentName = departmentName,
        courseId = courseId,
        courseName = courseName,
        academicYear = academicYear,
        semester = semester,
        fileName = fileName,
        fileType = fileType,
        fileSize = fileSize,
        storagePath = storagePath,
        uploadedBy = uploadedBy,
        createdAt = createdAt,
        updatedAt = updatedAt,
        isPublished = isPublished,
        cachedAt = cachedAt
    )

    companion object {
        fun from(snapshot: DocumentSnapshot): LearningMaterial? {
            val title = snapshot.getString("title")?.takeIf(String::isNotBlank) ?: return null
            val name = snapshot.getString("fileName")?.takeIf(String::isNotBlank) ?: return null
            val path = snapshot.getString("storagePath")?.takeIf(String::isNotBlank) ?: return null
            val created = snapshot.getTimestamp("createdAt")?.toEpochMillis() ?: 0L
            val updated = snapshot.getTimestamp("updatedAt")?.toEpochMillis() ?: created
            val departmentId = snapshot.getString("departmentId").orEmpty()
            val courseId = snapshot.getString("courseId").orEmpty()
            return LearningMaterial(
                id = snapshot.id,
                title = title,
                description = snapshot.getString("description").orEmpty(),
                departmentId = departmentId,
                courseId = courseId,
                academicYear = snapshot.getString("academicYear").orEmpty(),
                semester = snapshot.getString("semester").orEmpty(),
                fileName = name,
                fileType = snapshot.getString("fileType").orEmpty().ifBlank { name.substringAfterLast('.', "") }.uppercase(),
                fileSize = snapshot.getLong("fileSize") ?: 0L,
                storagePath = path,
                uploadedBy = snapshot.getString("uploadedBy").orEmpty(),
                createdAt = created,
                updatedAt = updated,
                isPublished = snapshot.getBoolean("isPublished") == true,
                departmentName = snapshot.getString("departmentName")?.takeIf(String::isNotBlank) ?: departmentId,
                courseName = snapshot.getString("courseName")?.takeIf(String::isNotBlank) ?: courseId
            )
        }

        fun fromCache(entity: CachedMaterialEntity) = LearningMaterial(
            id = entity.materialId,
            title = entity.title,
            description = entity.description,
            departmentId = entity.departmentId,
            departmentName = entity.departmentName,
            courseId = entity.courseId,
            courseName = entity.courseName,
            academicYear = entity.academicYear,
            semester = entity.semester,
            fileName = entity.fileName,
            fileType = entity.fileType,
            fileSize = entity.fileSize,
            storagePath = entity.storagePath,
            uploadedBy = entity.uploadedBy,
            createdAt = entity.createdAt,
            updatedAt = entity.updatedAt,
            isPublished = entity.isPublished
        )
    }
}

private fun Timestamp.toEpochMillis(): Long = toDate().time

object MaterialFileValidator {
    const val MAX_FILE_BYTES = 250L * 1024L * 1024L

    private val mimeByExtension = mapOf(
        "pdf" to "application/pdf",
        "ppt" to "application/vnd.ms-powerpoint",
        "pptx" to "application/vnd.openxmlformats-officedocument.presentationml.presentation",
        "doc" to "application/msword",
        "docx" to "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
    )

    fun mimeType(fileName: String): String? = mimeByExtension[fileName.substringAfterLast('.', "").lowercase()]

    fun validate(fileName: String, mimeType: String?, sizeBytes: Long): String? {
        val expectedMime = mimeType(fileName) ?: return "This file type is not supported."
        if (mimeType != null && mimeType != "application/octet-stream" && mimeType != expectedMime) {
            return "The file type does not match its file name."
        }
        if (sizeBytes <= 0L) return "The file is empty or unavailable."
        if (sizeBytes > MAX_FILE_BYTES) return "Files must be 250 MB or smaller."
        return null
    }

    fun safeStoragePath(materialId: String, path: String): Boolean {
        val parts = path.split('/')
        return parts.size == 3 &&
            parts[0] == "materials" &&
            parts[1] == materialId &&
            parts.none { it.isBlank() || it == "." || it == ".." }
    }
}

data class MaterialFilter(
    val departmentId: String? = null,
    val academicYear: String? = null,
    val semester: String? = null,
    val courseId: String? = null,
    val favoritesOnly: Boolean = false
)

enum class DownloadStatus {
    QUEUED, DOWNLOADING, COMPLETE, FAILED, CANCELED
}
