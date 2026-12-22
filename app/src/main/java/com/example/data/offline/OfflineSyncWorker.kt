package com.example.data.offline

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.data.db.LearnovaDatabase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

internal object OfflineSyncPolicy {
    fun shouldApplyLocal(localUpdatedAt: Long, serverUpdatedAt: Long): Boolean = localUpdatedAt >= serverUpdatedAt
}

class OfflineSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    private val db = LearnovaDatabase.getDatabase(context)
    private val firestore = FirebaseFirestore.getInstance()

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val uid = inputData.getString(KEY_UID) ?: return@withContext Result.failure()
        if (FirebaseAuth.getInstance().currentUser?.uid != uid) return@withContext Result.failure()
        val pendingDao = db.pendingMaterialSyncDao()
        try {
            for (pending in pendingDao.getPending(uid)) {
                val ref = firestore.collection("students").document(uid)
                    .collection("offlineState").document(pending.materialId)
                val mayWrite = firestore.runTransaction { transaction ->
                    val remote = transaction.get(ref)
                    val serverTime = remote.getTimestamp("updatedAt")?.toDate()?.time ?: 0L
                    if (!OfflineSyncPolicy.shouldApplyLocal(pending.updatedAt, serverTime)) {
                        false
                    } else {
                        transaction.set(
                            ref,
                            mapOf(
                                "isFavorite" to pending.isFavorite,
                                "lastPage" to pending.lastPage,
                                "readingProgress" to pending.readingProgress.toDouble(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        true
                    }
                }.await()

                if (mayWrite) {
                    val server = ref.get().await()
                    val serverTime = server.getTimestamp("updatedAt")?.toDate()?.time ?: pending.updatedAt
                    val current = db.studentMaterialStateDao().get(uid, pending.materialId)
                    if (current?.localUpdatedAt == pending.updatedAt) {
                        db.studentMaterialStateDao().upsert(current.copy(serverUpdatedAt = serverTime))
                    }
                } else {
                    val remote = ref.get().await()
                    val current = db.studentMaterialStateDao().get(uid, pending.materialId)
                    if (current?.localUpdatedAt == pending.updatedAt && remote.exists()) {
                        db.studentMaterialStateDao().upsert(
                            current.copy(
                                isFavorite = remote.getBoolean("isFavorite") ?: current.isFavorite,
                                lastPage = (remote.getLong("lastPage") ?: current.lastPage.toLong()).toInt(),
                                readingProgress = (remote.getDouble("readingProgress") ?: current.readingProgress.toDouble()).toFloat(),
                                serverUpdatedAt = remote.getTimestamp("updatedAt")?.toDate()?.time ?: current.serverUpdatedAt
                            )
                        )
                    }
                }
                pendingDao.deleteIfUnchanged(uid, pending.materialId, pending.updatedAt)
            }
            Result.success()
        } catch (e: Exception) {
            pendingDao.getPending(uid).forEach { pendingDao.incrementRetry(uid, it.materialId) }
            Result.retry()
        }
    }

    companion object {
        const val KEY_UID = "owner_uid"
    }
}
