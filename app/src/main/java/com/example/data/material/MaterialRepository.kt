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
    private val auth = FirebaseAuth.getInstance()
    private val firestore = FirebaseFirestore.getInstance()
    private val db = LearnovaDatabase.getDatabase(appContext)

    fun observeCachedPublishedMaterials() =
        db.cachedMaterialDao().observePublished().map { rows -> rows.map(LearningMaterial::fromCache) }

    suspend fun refreshPublishedMaterials(): List<LearningMaterial> {
        requireNotNull(auth.currentUser) { "Sign in to browse learning materials." }
        val snapshots = firestore.collection("materials")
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
        requireNotNull(auth.currentUser) { "Sign in to access learning materials." }
        val snapshot = firestore.collection("materials").document(materialId).get().await()
        val material = LearningMaterial.from(snapshot)?.takeIf { it.isPublished } ?: return null
        if (!MaterialFileValidator.safeStoragePath(material.id, material.storagePath)) return null
        db.cachedMaterialDao().upsert(material.toCache())
        return material
    }

}
