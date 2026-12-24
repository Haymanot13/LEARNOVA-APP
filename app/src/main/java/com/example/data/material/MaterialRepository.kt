package com.example.data.material

import android.content.Context
import com.example.data.db.LearnovaDatabase
import com.example.data.offline.ConnectivityObserver
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class MaterialRepository(context: Context) {
    private val appContext = context.applicationContext
    private val auth = runCatching { FirebaseAuth.getInstance() }.getOrNull()
    private val firestore = runCatching { FirebaseFirestore.getInstance() }.getOrNull()
    private val db = LearnovaDatabase.getDatabase(appContext)

    fun observeCachedPublishedMaterials() =
        db.cachedMaterialDao().observePublished().map { rows -> rows.map(LearningMaterial::fromCache) }

    suspend fun refreshPublishedMaterials(): List<LearningMaterial> {
        val currentAuth = auth ?: throw IllegalStateException("Firebase Authentication is not configured (missing google-services.json).")
        val currentFirestore = firestore ?: throw IllegalStateException("Firebase Firestore is not configured (missing google-services.json).")
        requireNotNull(currentAuth.currentUser) { "Sign in to browse learning materials." }
        val snapshots = currentFirestore.collection("materials")
            .whereEqualTo("isPublished", true)
            .get()
            .await()
        val now = System.currentTimeMillis()
        val materials = snapshots.documents.mapNotNull(LearningMaterial::from)
            .filter { it.isPublished && MaterialFileValidator.safeStoragePath(it.id, it.storagePath) }
        db.cachedMaterialDao().upsertAll(materials.map { it.toCache(now) })
        return materials
    }

    suspend fun fetchMaterial(materialId: String): LearningMaterial? {
        val cached = db.cachedMaterialDao().get(materialId)
        if (cached != null && !ConnectivityObserver(appContext).isOnline) {
            return LearningMaterial.fromCache(cached).takeIf { it.isPublished }
        }
        val currentAuth = auth ?: throw IllegalStateException("Firebase Authentication is not configured (missing google-services.json).")
        val currentFirestore = firestore ?: throw IllegalStateException("Firebase Firestore is not configured (missing google-services.json).")
        requireNotNull(currentAuth.currentUser) { "Sign in to access learning materials." }
        val snapshot = currentFirestore.collection("materials").document(materialId).get().await()
        val material = LearningMaterial.from(snapshot)?.takeIf { it.isPublished } ?: return null
        if (!MaterialFileValidator.safeStoragePath(material.id, material.storagePath)) return null
        db.cachedMaterialDao().upsert(material.toCache())
        return material
    }

}
