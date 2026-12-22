package com.example.data.offline

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.StatFs
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.aistudio.learnova.academic.R
import com.example.data.db.LearnovaDatabase
import com.example.data.material.MaterialFileValidator
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.FileDownloadTask
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicLong

class MaterialDownloadWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    private val db = LearnovaDatabase.getDatabase(appContext)
    private val callbackScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val uid = inputData.getString(KEY_UID) ?: return@withContext Result.failure()
        val materialId = inputData.getString(KEY_MATERIAL_ID) ?: return@withContext Result.failure()
        val title = inputData.getString(KEY_TITLE).orEmpty()
        val fileName = inputData.getString(KEY_FILE_NAME) ?: return@withContext Result.failure()
        val storagePath = inputData.getString(KEY_STORAGE_PATH) ?: return@withContext Result.failure()
        val expectedSize = inputData.getLong(KEY_FILE_SIZE, 0L)
        val downloadDao = db.materialDownloadDao()
        val now = System.currentTimeMillis()

        if (FirebaseAuth.getInstance().currentUser?.uid != uid) {
            setFailed(uid, materialId, "Sign in with the account that started this download.")
            return@withContext Result.failure()
        }
        if (!MaterialFileValidator.safeStoragePath(materialId, storagePath)) {
            setFailed(uid, materialId, "The cloud file path is invalid.")
            return@withContext Result.failure()
        }
        MaterialFileValidator.validate(fileName, MaterialFileValidator.mimeType(fileName), expectedSize)
            ?.let {
                setFailed(uid, materialId, it)
                return@withContext Result.failure()
            }

        val userDirectory = File(applicationContext.filesDir, "offline_materials/$uid")
        if (!userDirectory.exists() && !userDirectory.mkdirs()) {
            setFailed(uid, materialId, "Unable to create local download storage.")
            return@withContext Result.failure()
        }
        val safeName = fileName.replace(Regex("[^A-Za-z0-9._-]"), "_").take(120)
        val fileKey = MessageDigest.getInstance("SHA-256")
            .digest(materialId.toByteArray(Charsets.UTF_8))
            .joinToString("") { byte -> "%02x".format(byte) }
        val finalFile = File(userDirectory, "$fileKey-$safeName")
        val partFile = File(userDirectory, "$fileKey-$safeName.part")
        val available = StatFs(userDirectory.absolutePath).availableBytes
        if (expectedSize > 0 && available < expectedSize + 2L * 1024L * 1024L) {
            setFailed(uid, materialId, "Not enough storage space for this download.")
            return@withContext Result.failure()
        }

        setForeground(createForegroundInfo(title, 0))
        downloadDao.upsert(
            (downloadDao.get(uid, materialId) ?: com.example.data.db.MaterialDownloadEntity(
                uid, materialId, "DOWNLOADING", null, 0L, expectedSize, null, now, null
            )).copy(status = "DOWNLOADING", localFilePath = null, bytesDownloaded = 0L, totalBytes = expectedSize, updatedAt = now, errorMessage = null)
        )
        if (partFile.exists() && !partFile.delete()) {
            setFailed(uid, materialId, "Could not clear an interrupted partial download.")
            return@withContext Result.failure()
        }
        val storageReference = FirebaseStorage.getInstance().reference.child(storagePath)
        try {
            val metadata = storageReference.metadata.await()
            val expectedMime = MaterialFileValidator.mimeType(fileName)
            val remoteMime = metadata.getContentType()
            if (metadata.getSizeBytes() <= 0L || metadata.getSizeBytes() > MaterialFileValidator.MAX_FILE_BYTES) {
                setFailed(uid, materialId, "The cloud file has an invalid size.")
                return@withContext Result.failure()
            }
            if (expectedSize > 0L && metadata.getSizeBytes() != expectedSize) {
                setFailed(uid, materialId, "The cloud file size does not match its published metadata.")
                return@withContext Result.failure()
            }
            if (remoteMime != null && remoteMime != "application/octet-stream" && expectedMime != remoteMime) {
                setFailed(uid, materialId, "The cloud file type does not match its published file name.")
                return@withContext Result.failure()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val message = if (e is com.google.firebase.storage.StorageException && e.errorCode == com.google.firebase.storage.StorageException.ERROR_OBJECT_NOT_FOUND) {
                "The learning file is no longer available."
            } else {
                e.message ?: "Could not verify the cloud file."
            }
            setFailed(uid, materialId, message)
            val permanentStorageError = e is com.google.firebase.storage.StorageException &&
                e.errorCode in setOf(
                    com.google.firebase.storage.StorageException.ERROR_OBJECT_NOT_FOUND,
                    com.google.firebase.storage.StorageException.ERROR_NOT_AUTHORIZED,
                    com.google.firebase.storage.StorageException.ERROR_NOT_AUTHENTICATED
                )
            return@withContext if (!permanentStorageError && runAttemptCount < 4) Result.retry() else Result.failure()
        }
        val task = storageReference.getFile(partFile)
        val lastWrite = AtomicLong(0L)
        val progressListener = com.google.firebase.storage.OnProgressListener<FileDownloadTask.TaskSnapshot> { snapshot ->
            val transferred = snapshot.bytesTransferred
            val total = snapshot.totalByteCount.takeIf { it > 0L } ?: expectedSize
            setProgressAsync(workDataOf(KEY_BYTES_DOWNLOADED to transferred, KEY_TOTAL_BYTES to total))
            val time = System.currentTimeMillis()
            if (time - lastWrite.get() > 500L || transferred == total) {
                lastWrite.set(time)
                callbackScope.launch {
                    val old = downloadDao.get(uid, materialId)
                    if (old != null) {
                        downloadDao.upsert(old.copy(bytesDownloaded = transferred, totalBytes = total, updatedAt = time))
                    }
                }
                setForegroundAsync(createForegroundInfo(title, if (total > 0) (transferred * 100 / total).toInt() else 0))
            }
        }
        task.addOnProgressListener(progressListener)
        try {
            task.await()
            task.removeOnProgressListener(progressListener)
            if (!partFile.isFile || partFile.length() <= 0L) {
                throw IOException("The downloaded file is empty.")
            }
            if (partFile.length() > MaterialFileValidator.MAX_FILE_BYTES ||
                (expectedSize > 0L && partFile.length() != expectedSize)
            ) {
                throw IOException("Downloaded file size does not match the published material.")
            }
            if (finalFile.exists() && !finalFile.delete()) throw IOException("Could not replace the previous partial file.")
            if (!partFile.renameTo(finalFile)) throw IOException("Could not save the completed file.")
            val completeTime = System.currentTimeMillis()
            downloadDao.upsert(
                com.example.data.db.MaterialDownloadEntity(
                    uid, materialId, "COMPLETE", finalFile.absolutePath, finalFile.length(),
                    expectedSize.takeIf { it > 0L } ?: finalFile.length(), completeTime, completeTime, null
                )
            )
            Result.success(workDataOf(KEY_LOCAL_PATH to finalFile.absolutePath))
        } catch (e: CancellationException) {
            task.cancel()
            task.removeOnProgressListener(progressListener)
            partFile.delete()
            val old = downloadDao.get(uid, materialId)
            if (old != null) downloadDao.upsert(old.copy(status = "CANCELED", localFilePath = null, updatedAt = System.currentTimeMillis()))
            throw e
        } catch (e: Exception) {
            task.removeOnProgressListener(progressListener)
            partFile.delete()
            val old = downloadDao.get(uid, materialId)
            val message = when (e) {
                is com.google.firebase.storage.StorageException -> when (e.errorCode) {
                    com.google.firebase.storage.StorageException.ERROR_OBJECT_NOT_FOUND -> "The learning file is no longer available."
                    com.google.firebase.storage.StorageException.ERROR_NOT_AUTHORIZED -> "You are not authorized to access this learning file."
                    else -> e.message ?: "Download failed. Check your connection and retry."
                }
                else -> e.message ?: "Download failed. Check your connection and retry."
            }
            if (old != null) downloadDao.upsert(old.copy(status = "FAILED", localFilePath = null, updatedAt = System.currentTimeMillis(), errorMessage = message))
            val permanentStorageError = e is com.google.firebase.storage.StorageException &&
                e.errorCode in setOf(
                    com.google.firebase.storage.StorageException.ERROR_OBJECT_NOT_FOUND,
                    com.google.firebase.storage.StorageException.ERROR_NOT_AUTHORIZED,
                    com.google.firebase.storage.StorageException.ERROR_NOT_AUTHENTICATED
                )
            if (runAttemptCount < 4 && !permanentStorageError) {
                Result.retry()
            } else {
                Result.failure(workDataOf(KEY_ERROR to message))
            }
        }
    }

    private suspend fun setFailed(uid: String, materialId: String, message: String) {
        db.materialDownloadDao().get(uid, materialId)?.let {
            db.materialDownloadDao().upsert(it.copy(status = "FAILED", localFilePath = null, updatedAt = System.currentTimeMillis(), errorMessage = message))
        }
    }

    private fun createForegroundInfo(title: String, percent: Int): ForegroundInfo {
        val channelId = "material_downloads"
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            manager.getNotificationChannel(channelId) == null
        ) {
            manager.createNotificationChannel(
                NotificationChannel(channelId, "Learning material downloads", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val notification = NotificationCompat.Builder(applicationContext, channelId)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title.ifBlank { "Downloading learning material" })
            .setContentText(if (percent > 0) "$percent% downloaded" else "Preparing download")
            .setProgress(100, percent.coerceIn(0, 100), percent <= 0)
            .setOngoing(true)
            .build()
        val id = (inputData.getString(KEY_MATERIAL_ID).orEmpty().hashCode() and 0x7fffffff).coerceAtLeast(1)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(id, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(id, notification)
        }
    }

    companion object {
        const val KEY_UID = "owner_uid"
        const val KEY_MATERIAL_ID = "material_id"
        const val KEY_TITLE = "material_title"
        const val KEY_FILE_NAME = "file_name"
        const val KEY_STORAGE_PATH = "storage_path"
        const val KEY_FILE_SIZE = "file_size"
        const val KEY_BYTES_DOWNLOADED = "bytes_downloaded"
        const val KEY_TOTAL_BYTES = "total_bytes"
        const val KEY_LOCAL_PATH = "local_path"
        const val KEY_ERROR = "error"
    }
}
