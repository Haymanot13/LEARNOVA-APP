package com.example.data.offline

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.data.db.LearnovaDatabase
import com.example.data.db.MaterialDownloadEntity
import com.example.data.db.PendingMaterialSyncEntity
import com.example.data.db.StudentMaterialStateEntity
import com.example.data.material.LearningMaterial
import com.example.data.material.MaterialFileValidator
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.flow.map
import java.io.File
import java.util.concurrent.TimeUnit

class OfflineRepository(context: Context) {
    private val appContext = context.applicationContext
    private val db = LearnovaDatabase.getDatabase(appContext)
    private val workManager = WorkManager.getInstance(appContext)
    private val auth = FirebaseAuth.getInstance()

    fun observeDownloads(ownerUid: String) = db.materialDownloadDao().observeForUser(ownerUid)

    suspend fun reconcileDownloads(ownerUid: String) {
        val allowedRoot = File(appContext.filesDir, "offline_materials/$ownerUid").canonicalFile
        // The one-shot query keeps file checks off the UI and validates stored paths before use.
        val snapshot = db.materialDownloadDao().getCompletedForUser(ownerUid)
        snapshot.forEach { row ->
            val file = row.localFilePath?.let(::File)
            val validPath = file?.canonicalFile?.path?.startsWith(allowedRoot.path + File.separator) == true
            if (!validPath || file?.isFile != true || file.length() <= 0L || file.length() != row.bytesDownloaded) {
                if (validPath) file?.delete()
                db.materialDownloadDao().upsert(
                    row.copy(
                        status = "FAILED",
                        localFilePath = null,
                        bytesDownloaded = 0L,
                        updatedAt = System.currentTimeMillis(),
                        errorMessage = "The local file is missing or damaged. Retry the download while online."
                    )
                )
            }
        }
    }

    fun observeStudentState(ownerUid: String) = db.studentMaterialStateDao().observeForUser(ownerUid)

    fun observePending(ownerUid: String) = db.pendingMaterialSyncDao().observePending(ownerUid)

    fun observeStorageBytes(ownerUid: String) = observeDownloads(ownerUid).map { rows ->
        rows.filter { it.status == "COMPLETE" }.sumOf { it.bytesDownloaded }
    }

    suspend fun enqueueDownload(material: LearningMaterial, ownerUid: String): String? {
        if (auth.currentUser?.uid != ownerUid) return "Your session changed. Sign in again to download."
        if (!material.isPublished) return "This material is not currently published."
        if (!MaterialFileValidator.safeStoragePath(material.id, material.storagePath)) return "The material file path is invalid."
        MaterialFileValidator.validate(material.fileName, MaterialFileValidator.mimeType(material.fileName), material.fileSize)
            ?.let { return it }

        val old = db.materialDownloadDao().get(ownerUid, material.id)
        if (old?.status == "COMPLETE" && old.localFilePath?.let(::File)?.isFile == true) return null
        val now = System.currentTimeMillis()
        db.materialDownloadDao().upsert(
            MaterialDownloadEntity(ownerUid, material.id, "QUEUED", null, 0L, material.fileSize, null, now, null)
        )
        val input = Data.Builder()
            .putString(MaterialDownloadWorker.KEY_UID, ownerUid)
            .putString(MaterialDownloadWorker.KEY_MATERIAL_ID, material.id)
            .putString(MaterialDownloadWorker.KEY_TITLE, material.title)
            .putString(MaterialDownloadWorker.KEY_FILE_NAME, material.fileName)
            .putString(MaterialDownloadWorker.KEY_STORAGE_PATH, material.storagePath)
            .putLong(MaterialDownloadWorker.KEY_FILE_SIZE, material.fileSize)
            .build()
        val request = OneTimeWorkRequestBuilder<MaterialDownloadWorker>()
            .setInputData(input)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .addTag(downloadTag(ownerUid, material.id))
            .build()
        workManager.enqueueUniqueWork(downloadWorkName(ownerUid, material.id), ExistingWorkPolicy.KEEP, request)
        return null
    }

    suspend fun cancelDownload(ownerUid: String, materialId: String) {
        workManager.cancelUniqueWork(downloadWorkName(ownerUid, materialId))
        db.materialDownloadDao().get(ownerUid, materialId)?.let { old ->
            db.materialDownloadDao().upsert(old.copy(status = "CANCELED", updatedAt = System.currentTimeMillis(), errorMessage = null))
        }
    }

    suspend fun retryDownload(material: LearningMaterial, ownerUid: String): String? =
        enqueueDownload(material, ownerUid)

    suspend fun deleteLocalCopy(ownerUid: String, materialId: String) {
        cancelDownload(ownerUid, materialId)
        val row = db.materialDownloadDao().get(ownerUid, materialId)
        val path = row?.localFilePath?.let(::File)
        if (path != null) {
            val allowedRoot = File(appContext.filesDir, "offline_materials/$ownerUid").canonicalFile
            val actual = path.canonicalFile
            if (actual.path.startsWith(allowedRoot.path + File.separator)) actual.delete()
        }
        db.materialDownloadDao().delete(ownerUid, materialId)
    }

    suspend fun updateFavorite(ownerUid: String, materialId: String, favorite: Boolean) {
        saveState(ownerUid, materialId, favorite = favorite, lastPage = null, progress = null)
    }

    suspend fun updateReadingProgress(ownerUid: String, materialId: String, lastPage: Int, progress: Float) {
        saveState(ownerUid, materialId, favorite = null, lastPage = lastPage.coerceAtLeast(0), progress = progress.coerceIn(0f, 1f))
    }

    private suspend fun saveState(ownerUid: String, materialId: String, favorite: Boolean?, lastPage: Int?, progress: Float?) {
        if (auth.currentUser?.uid != ownerUid) return
        val dao = db.studentMaterialStateDao()
        val old = dao.get(ownerUid, materialId)
        val now = System.currentTimeMillis()
        val state = StudentMaterialStateEntity(
            ownerUid = ownerUid,
            materialId = materialId,
            isFavorite = favorite ?: old?.isFavorite ?: false,
            lastPage = lastPage ?: old?.lastPage ?: 0,
            readingProgress = progress ?: old?.readingProgress ?: 0f,
            localUpdatedAt = now,
            serverUpdatedAt = old?.serverUpdatedAt ?: 0L
        )
        dao.upsert(state)
        val pendingDao = db.pendingMaterialSyncDao()
        val pending = pendingDao.get(ownerUid, materialId)
        pendingDao.upsert(
            PendingMaterialSyncEntity(
                ownerUid = ownerUid,
                materialId = materialId,
                isFavorite = state.isFavorite,
                lastPage = state.lastPage,
                readingProgress = state.readingProgress,
                updatedAt = now,
                retryCount = pending?.retryCount ?: 0
            )
        )
        enqueueSync(ownerUid)
    }

    fun enqueueSync(ownerUid: String) {
        if (auth.currentUser?.uid != ownerUid) return
        val request = OneTimeWorkRequestBuilder<OfflineSyncWorker>()
            .setInputData(Data.Builder().putString(OfflineSyncWorker.KEY_UID, ownerUid).build())
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        workManager.enqueueUniqueWork(syncWorkName(ownerUid), ExistingWorkPolicy.KEEP, request)
    }

    companion object {
        fun downloadWorkName(uid: String, materialId: String) = "material-download-$uid-$materialId"
        fun downloadTag(uid: String, materialId: String) = "material-download:$uid:$materialId"
        fun syncWorkName(uid: String) = "offline-material-sync-$uid"
    }
}
