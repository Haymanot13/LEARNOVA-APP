package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.db.MaterialDownloadEntity
import com.example.data.db.StudentMaterialStateEntity
import com.example.data.material.LearningMaterial
import com.example.data.material.MaterialRepository
import com.example.data.offline.ConnectivityObserver
import com.example.data.offline.OfflineRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MaterialLibraryState(
    val isLoading: Boolean = true,
    val isOnline: Boolean = true,
    val pendingSyncCount: Int = 0
)

class MaterialsViewModel(application: Application, val ownerUid: String) : AndroidViewModel(application) {
    private val materialsRepository = MaterialRepository(application)
    private val offlineRepository = OfflineRepository(application)
    private val connectivity = ConnectivityObserver(application)
    private val online = connectivity.observe().distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, connectivity.isOnline)
    private val _refreshing = MutableStateFlow(true)

    val materials = materialsRepository.observeCachedPublishedMaterials()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val downloads: StateFlow<List<MaterialDownloadEntity>> = offlineRepository.observeDownloads(ownerUid)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val studentState: StateFlow<List<StudentMaterialStateEntity>> = offlineRepository.observeStudentState(ownerUid)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val storageBytes = offlineRepository.observeStorageBytes(ownerUid)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)
    val libraryState: StateFlow<MaterialLibraryState> = combine(
        online,
        offlineRepository.observePending(ownerUid),
        _refreshing
    ) { online, pending, loading ->
        MaterialLibraryState(loading, online, pending.size)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MaterialLibraryState())

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message

    init {
        viewModelScope.launch { offlineRepository.reconcileDownloads(ownerUid) }
        viewModelScope.launch {
            online.collect { available ->
                if (available) offlineRepository.enqueueSync(ownerUid)
                refresh()
            }
        }
    }

    fun refresh() {
        viewModelScope.launch {
            _refreshing.value = true
            try {
                if (!connectivity.isOnline) {
                    if (materials.value.isEmpty()) _message.value = "Connect to the internet to load the published material catalog."
                } else {
                    materialsRepository.refreshPublishedMaterials()
                    _message.value = null
                }
            } catch (_: Exception) {
                _message.value = if (materials.value.isEmpty()) {
                    "Could not load learning materials. Check your connection and try again."
                } else {
                    "Could not refresh. Showing saved material information."
                }
            } finally {
                _refreshing.value = false
            }
        }
    }

    fun download(material: LearningMaterial) {
        viewModelScope.launch {
            val error = offlineRepository.enqueueDownload(material, ownerUid)
            _message.value = error ?: "Download queued."
        }
    }

    fun retry(materialId: String) {
        val material = materials.value.firstOrNull { it.id == materialId }
        if (material == null) {
            _message.value = "Material details are unavailable. Refresh while online to retry."
            return
        }
        download(material)
    }

    fun cancel(materialId: String) {
        viewModelScope.launch { offlineRepository.cancelDownload(ownerUid, materialId) }
    }

    fun deleteDownload(materialId: String) {
        viewModelScope.launch {
            offlineRepository.deleteLocalCopy(ownerUid, materialId)
            _message.value = "Downloaded copy removed from this device."
        }
    }

    fun setFavorite(materialId: String, favorite: Boolean) {
        viewModelScope.launch { offlineRepository.updateFavorite(ownerUid, materialId, favorite) }
    }

    fun saveReadingProgress(materialId: String, lastPage: Int, progress: Float) {
        viewModelScope.launch { offlineRepository.updateReadingProgress(ownerUid, materialId, lastPage, progress) }
    }

    fun showMessage(message: String) { _message.value = message }
    fun clearMessage() { _message.value = null }
}

class MaterialsViewModelFactory(
    private val application: Application,
    private val ownerUid: String
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass.isAssignableFrom(MaterialsViewModel::class.java))
        return MaterialsViewModel(application, ownerUid) as T
    }
}
