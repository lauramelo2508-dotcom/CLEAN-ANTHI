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

  private var pendingSystemDeleteIds: Set<String> = emptySet()
  private var pendingSystemDeleteBytes: Long = 0L

  init {
    _uiState.update { it.copy(hasStoragePermission = repository.hasMediaPermissions()) }
    refreshStorage(animate = false)
  }

  fun requiredStoragePermissions(): Array<String> = repository.requiredStoragePermissions()

  fun hasMediaPermissions(): Boolean = repository.hasMediaPermissions()

  fun onPermissionsResult(results: Map<String, Boolean>, canShowRationale: Boolean) {
    val granted = results.values.any { it } || repository.hasMediaPermissions()
    val deniedNames =
      results.filterValues { !it }.keys.joinToString(", ") { it.substringAfterLast('.') }
    val permanentlyBlocked = !granted && results.isNotEmpty() && !canShowRationale
    val reasonMsg =
      when {
        granted -> null
        permanentlyBlocked ->
          "Permiso bloqueado por Android ($deniedNames). Toca 'Reintentar permiso' para solicitarlo de nuevo o conecta una carpeta abajo."
        else ->
          "Permiso denegado ($deniedNames): no se puede leer Videos, Imágenes ni Descargas. Toca 'Reintentar permiso'."
      }
    _uiState.update {
      it.copy(
        hasStoragePermission = granted,
        permissionDenied = !granted,
        permissionPermanentlyBlocked = permanentlyBlocked,
        lastErrorMessage = reasonMsg,
        statusMessage = reasonMsg,
      )
    }
    if (granted) {
      refreshStorage(animate = true)
    }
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

      try {
        val folders = repository.getConnectedFolders()
        val scanResult =
          if (_uiState.value.isDemoMode) {
            val (b, f) = repository.scanDemoStorage(resetDataset = false)
            StorageRepository.ScanResult(b, f, null)
          } else {
            repository.scanRealStorage()
          }

        if (animate) {
          _uiState.update { it.copy(scanProgress = 1f) }
          delay(180)
        }

        val timeLabel = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        val grantedNow = repository.hasMediaPermissions()
        _uiState.update { state ->
          val validIds = scanResult.files.map { it.id }.toSet()
          state.copy(
            breakdown = scanResult.breakdown,
            allFiles = scanResult.files,
            connectedFolders = folders,
            hasStoragePermission = grantedNow,
            permissionDenied = if (grantedNow) false else state.permissionDenied,
            permissionPermanentlyBlocked =
              if (grantedNow) false else state.permissionPermanentlyBlocked,
            lastErrorMessage =
              scanResult.warningOrError ?: if (grantedNow) null else state.lastErrorMessage,
            selectedFileIds = state.selectedFileIds.intersect(validIds),
            isScanning = false,
            scanProgress = 0f,
            lastScanTimeLabel = "Actualizado $timeLabel",
          )
        }
      } catch (t: Throwable) {
        val errorText = "Error al escanear almacenamiento: ${t.localizedMessage ?: t::class.java.simpleName}"
        _uiState.update {
          it.copy(
            isScanning = false,
            scanProgress = 0f,
            lastErrorMessage = errorText,
            statusMessage = errorText,
          )
        }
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
      val scanResult =
        if (enabled) {
          val (b, f) = repository.scanDemoStorage(resetDataset = true)
          StorageRepository.ScanResult(b, f, null)
        } else {
          repository.scanRealStorage()
        }
      val timeLabel = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
      _uiState.update {
        it.copy(
          breakdown = scanResult.breakdown,
          allFiles = scanResult.files,
          connectedFolders = repository.getConnectedFolders(),
          lastErrorMessage = if (enabled) null else scanResult.warningOrError,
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

      if (result.pendingIntentSender != null) {
        pendingSystemDeleteIds = result.pendingMediaIds
        pendingSystemDeleteBytes =
          targetFiles.filter { it.id in result.pendingMediaIds }.sumOf { it.sizeBytes }
        _uiState.update { current ->
          current.copy(
            selectedFileIds = current.selectedFileIds - result.deletedIds,
            pendingDeleteIds = emptySet(),
            pendingMediaDeleteSender = result.pendingIntentSender,
          )
        }
        return@launch
      }

      val scanResult =
        if (state.isDemoMode) {
          val (b, f) = repository.scanDemoStorage(resetDataset = false)
          StorageRepository.ScanResult(b, f, null)
        } else {
          repository.scanRealStorage()
        }

      val freedLabel = StorageRepository.formatBytes(result.deletedBytes)
      val msg =
        if (result.failedCount == 0) {
          "Se liberaron $freedLabel (${result.deletedIds.size} archivos eliminados)."
        } else {
          result.errorMessage
            ?: "Se liberaron $freedLabel (${result.deletedIds.size} eliminados, ${result.failedCount} protegidos por Android)."
        }

      _uiState.update { current ->
        current.copy(
          breakdown = scanResult.breakdown,
          allFiles = scanResult.files,
          selectedFileIds = current.selectedFileIds - result.deletedIds,
          pendingDeleteIds = emptySet(),
          isDeleting = false,
          lastErrorMessage = result.errorMessage ?: current.lastErrorMessage,
          statusMessage = msg,
        )
      }
    }
  }

  fun onMediaDeleteConfirmed(approved: Boolean) {
    val ids = pendingSystemDeleteIds
    val bytes = pendingSystemDeleteBytes
    pendingSystemDeleteIds = emptySet()
    pendingSystemDeleteBytes = 0L

    viewModelScope.launch {
      val scanResult = repository.scanRealStorage()
      val msg =
        if (approved) {
          "Se liberaron ${StorageRepository.formatBytes(bytes)} (${ids.size} archivos eliminados)."
        } else {
          "Eliminación cancelada por el usuario."
        }
      _uiState.update { current ->
        current.copy(
          breakdown = scanResult.breakdown,
          allFiles = scanResult.files,
          selectedFileIds = if (approved) current.selectedFileIds - ids else current.selectedFileIds,
          pendingMediaDeleteSender = null,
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
