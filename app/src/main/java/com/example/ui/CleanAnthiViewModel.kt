package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.StorageRepository
import com.example.model.AppTab
import com.example.model.CleanAnthiUiState
import com.example.model.CleanableFile
import com.example.model.FileCategory
import com.example.model.QuickCleanBucket
import com.example.model.SizeFilter
import com.example.model.TypeFilter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class CleanAnthiViewModel(application: Application) : AndroidViewModel(application) {

  private val repository = StorageRepository(application.applicationContext)

  private val _uiState = MutableStateFlow(CleanAnthiUiState())
  val uiState: StateFlow<CleanAnthiUiState> = _uiState.asStateFlow()

  init {
    refreshStorage(animate = false)
  }

  fun setTab(tab: AppTab) {
    _uiState.update {
      it.copy(
        currentTab = tab,
        activeQuickCleanBucket = if (tab == AppTab.QUICK_CLEAN) it.activeQuickCleanBucket else null,
        selectedFileIds = emptySet(),
      )
    }
  }

  fun refreshStorage(animate: Boolean = true) {
    if (_uiState.value.isScanning) return
    viewModelScope.launch {
      _uiState.update { it.copy(isScanning = true, scanProgress = if (animate) 0.15f else 1f) }
      if (animate) {
        delay(220)
        _uiState.update { it.copy(scanProgress = 0.45f) }
        delay(260)
        _uiState.update { it.copy(scanProgress = 0.78f) }
        delay(240)
      }

      val folders = repository.getConnectedFolders()
      val (breakdown, files) =
        if (_uiState.value.isDemoMode) {
          repository.scanDemoStorage(resetDataset = false)
        } else {
          repository.scanRealStorage()
        }

      if (animate) {
        _uiState.update { it.copy(scanProgress = 1f) }
        delay(180)
      }

      val timeLabel = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
      _uiState.update { state ->
        val validIds = files.map { it.id }.toSet()
        state.copy(
          breakdown = breakdown,
          allFiles = files,
          connectedFolders = folders,
          selectedFileIds = state.selectedFileIds.intersect(validIds),
          isScanning = false,
          scanProgress = 0f,
          lastScanTimeLabel = "Actualizado $timeLabel",
        )
      }
    }
  }

  fun onFolderTreeGranted(uri: Uri?) {
    if (uri == null) return
    val folder = repository.persistFolderPermission(uri)
    if (folder != null) {
      _uiState.update {
        it.copy(
          isDemoMode = false,
          statusMessage = "Carpeta conectada: ${folder.displayName}",
        )
      }
      refreshStorage(animate = true)
    } else {
      _uiState.update {
        it.copy(statusMessage = "No se pudo obtener permiso persistente para esta carpeta.")
      }
    }
  }

  fun disconnectFolder(uriString: String) {
    repository.releaseFolderPermission(uriString)
    _uiState.update { it.copy(statusMessage = "Carpeta desconectada del análisis.") }
    refreshStorage(animate = false)
  }

  fun setDemoMode(enabled: Boolean) {
    viewModelScope.launch {
      _uiState.update {
        it.copy(
          isDemoMode = enabled,
          selectedFileIds = emptySet(),
          activeQuickCleanBucket = null,
          isScanning = true,
          scanProgress = 0.4f,
        )
      }
      delay(300)
      val (breakdown, files) =
        if (enabled) {
          repository.scanDemoStorage(resetDataset = true)
        } else {
          repository.scanRealStorage()
        }
      val timeLabel = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
      _uiState.update {
        it.copy(
          breakdown = breakdown,
          allFiles = files,
          connectedFolders = repository.getConnectedFolders(),
          isScanning = false,
          scanProgress = 0f,
          lastScanTimeLabel = "Actualizado $timeLabel",
          statusMessage =
            if (enabled) {
              "Modo demo activado con archivos de ejemplo locales."
            } else {
              "Modo real restaurado."
            },
        )
      }
    }
  }

  fun setSizeFilter(filter: SizeFilter) {
    _uiState.update { it.copy(sizeFilter = filter) }
  }

  fun setTypeFilter(filter: TypeFilter) {
    _uiState.update { it.copy(typeFilter = filter) }
  }

  fun toggleFileSelection(fileId: String) {
    _uiState.update { state ->
      val updated = state.selectedFileIds.toMutableSet()
      if (!updated.add(fileId)) {
        updated.remove(fileId)
      }
      state.copy(selectedFileIds = updated)
    }
  }

  fun toggleSelectAll(visibleFiles: List<CleanableFile>) {
    val visibleIds = visibleFiles.map { it.id }.toSet()
    _uiState.update { state ->
      val allVisibleSelected = visibleIds.isNotEmpty() && visibleIds.all { it in state.selectedFileIds }
      val updated =
        if (allVisibleSelected) {
          state.selectedFileIds - visibleIds
        } else {
          state.selectedFileIds + visibleIds
        }
      state.copy(selectedFileIds = updated)
    }
  }

  fun clearSelection() {
    _uiState.update { it.copy(selectedFileIds = emptySet()) }
  }

  fun selectSuggestedCopies(bucketFiles: List<CleanableFile>) {
    val copyIds = bucketFiles.filter { it.isSuggestedCopy }.map { it.id }.toSet()
    _uiState.update { it.copy(selectedFileIds = copyIds) }
  }

  fun openQuickCleanBucket(bucket: QuickCleanBucket) {
    _uiState.update {
      it.copy(
        activeQuickCleanBucket = bucket,
        selectedFileIds = emptySet(),
      )
    }
  }

  fun closeQuickCleanBucket() {
    _uiState.update {
      it.copy(
        activeQuickCleanBucket = null,
        selectedFileIds = emptySet(),
      )
    }
  }

  fun requestDeleteSelected() {
    val selected = _uiState.value.selectedFileIds
    if (selected.isEmpty()) return
    _uiState.update { it.copy(pendingDeleteIds = selected) }
  }

  fun cancelDelete() {
    _uiState.update { it.copy(pendingDeleteIds = emptySet()) }
  }

  fun confirmDelete() {
    val state = _uiState.value
    val idsToDelete = state.pendingDeleteIds
    if (idsToDelete.isEmpty() || state.isDeleting) return

    val targetFiles = state.allFiles.filter { it.id in idsToDelete }
    viewModelScope.launch {
      _uiState.update { it.copy(isDeleting = true) }
      val result = repository.deleteFiles(targetFiles, isDemoMode = state.isDemoMode)

      val (newBreakdown, newFiles) =
        if (state.isDemoMode) {
          repository.scanDemoStorage(resetDataset = false)
        } else {
          repository.scanRealStorage()
        }

      val freedLabel = StorageRepository.formatBytes(result.deletedBytes)
      val msg =
        if (result.failedCount == 0) {
          "Se liberaron $freedLabel (${result.deletedIds.size} archivos eliminados)."
        } else {
          "Se liberaron $freedLabel (${result.deletedIds.size} eliminados, ${result.failedCount} protegidos por Android)."
        }

      _uiState.update { current ->
        current.copy(
          breakdown = newBreakdown,
          allFiles = newFiles,
          selectedFileIds = current.selectedFileIds - result.deletedIds,
          pendingDeleteIds = emptySet(),
          isDeleting = false,
          statusMessage = msg,
        )
      }
    }
  }

  fun dismissStatusMessage() {
    _uiState.update { it.copy(statusMessage = null) }
  }

  fun filteredHeavyFiles(state: CleanAnthiUiState): List<CleanableFile> {
    return state.allFiles
      .filter { file ->
        val passesSize = file.sizeBytes >= state.sizeFilter.minBytes
        val passesType =
          when (state.typeFilter) {
            TypeFilter.ALL -> true
            TypeFilter.VIDEOS -> file.category == FileCategory.VIDEO
            TypeFilter.IMAGES -> file.category == FileCategory.IMAGE
            TypeFilter.DOCS_APK_ZIP -> file.category == FileCategory.DOCUMENT_ARCHIVE
          }
        passesSize && passesType
      }
      .sortedByDescending { it.sizeBytes }
  }
}
