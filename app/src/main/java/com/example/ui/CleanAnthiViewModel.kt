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
    val permStatus = repository.readPermissionStatus()
    _uiState.update {
      it.copy(
        hasStoragePermission = permStatus.anyGranted,
        hasAllStoragePermissions = permStatus.allGranted,
        permissionStatusLabel = permStatus.summaryLabel,
      )
    }
    refreshStorage(animate = false)
  }

  fun requiredStoragePermissions(): Array<String> = repository.requiredStoragePermissions()

  fun permissionsToRequestOnScan(): Array<String> = repository.permissionsToRequestOnScan()

  fun hasMediaPermissions(): Boolean = repository.hasMediaPermissions()

  fun hasAllMediaPermissions(): Boolean = repository.hasAllMediaPermissions()

  fun onPermissionsResult(results: Map<String, Boolean>, canShowRationale: Boolean) {
    val permStatus = repository.readPermissionStatus()
    val anyGranted = permStatus.anyGranted || results.values.any { it }
    val allGranted = permStatus.allGranted
    val deniedNames =
      if (permStatus.missingLabels.isNotEmpty()) {
        permStatus.missingLabels.joinToString(", ")
      } else {
        results.filterValues { !it }.keys.joinToString(", ") { it.substringAfterLast('.') }
      }
    val permanentlyBlocked = !anyGranted && results.isNotEmpty() && !canShowRationale
    val reasonMsg =
      when {
        allGranted -> null
        permStatus.hasPartialVisualOnly ->
          "Acceso parcial activo (solo elementos elegidos). Falta permiso completo de Imágenes para ver todas las fotos y capturas."
        anyGranted ->
          "Acceso parcial concedido. Faltan permisos: $deniedNames. Toca 'Completar / Reintentar permisos'."
        permanentlyBlocked ->
          "Android bloqueó el cuadro de permisos tras rechazos previos ($deniedNames). Toca 'Reintentar permiso' o autoriza una carpeta abajo."
        else ->
          "Permiso denegado ($deniedNames): Android impide leer Videos, Imágenes y Descargas. Toca 'Reintentar permiso'."
      }
    _uiState.update {
      it.copy(
        hasStoragePermission = anyGranted,
        hasAllStoragePermissions = allGranted,
        permissionStatusLabel = permStatus.summaryLabel,
        permissionDenied = !anyGranted,
        permissionPermanentlyBlocked = permanentlyBlocked,
        lastErrorMessage = reasonMsg,
        statusMessage = reasonMsg,
      )
    }
    refreshStorage(animate = anyGranted)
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
        val scanResult = repository.scanRealStorage()

        if (animate) {
          _uiState.update { it.copy(scanProgress = 1f) }
          delay(180)
        }

        val timeLabel = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        val permStatus = repository.readPermissionStatus()
        _uiState.update { state ->
          val validIds = scanResult.files.map { it.id }.toSet()
          state.copy(
            breakdown = scanResult.breakdown,
            allFiles = scanResult.files,
            connectedFolders = folders,
            hasStoragePermission = permStatus.anyGranted,
            hasAllStoragePermissions = permStatus.allGranted,
            permissionStatusLabel = permStatus.summaryLabel,
            imagesQueryStatus = scanResult.imagesQueryStatus,
            docsQueryStatus = scanResult.docsQueryStatus,
            permissionDenied = if (permStatus.anyGranted) false else state.permissionDenied,
            permissionPermanentlyBlocked =
              if (permStatus.anyGranted) false else state.permissionPermanentlyBlocked,
            lastErrorMessage =
              scanResult.warningOrError ?: if (permStatus.allGranted) null else state.lastErrorMessage,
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
        it.copy(statusMessage = "Carpeta conectada: ${folder.displayName}")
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
      _uiState.update {
        it.copy(
          pendingDeleteIds = emptySet(),
          isDeleting = true,
        )
      }
      val result = repository.deleteFiles(targetFiles)

      if (result.deletedIds.isNotEmpty()) {
        _uiState.update { current ->
          val remaining = current.allFiles.filterNot { it.id in result.deletedIds }
          current.copy(
            allFiles = remaining,
            breakdown = repository.recalculateBreakdown(remaining),
            selectedFileIds = current.selectedFileIds - result.deletedIds,
          )
        }
      }

      if (result.pendingIntentSender != null) {
        pendingSystemDeleteIds = result.pendingMediaIds
        pendingSystemDeleteBytes =
          targetFiles.filter { it.id in result.pendingMediaIds }.sumOf { it.sizeBytes }
        _uiState.update { current ->
          current.copy(
            selectedFileIds = current.selectedFileIds - result.deletedIds,
            pendingMediaDeleteSender = result.pendingIntentSender,
          )
        }
        return@launch
      }

      // Allow filesystem/MediaStore index to flush and broom sweep animation to display
      delay(700L)
      val scanResult = repository.scanRealStorage()
      val timeLabel = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())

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
          imagesQueryStatus = scanResult.imagesQueryStatus,
          docsQueryStatus = scanResult.docsQueryStatus,
          selectedFileIds = current.selectedFileIds - result.deletedIds,
          pendingDeleteIds = emptySet(),
          isDeleting = false,
          lastScanTimeLabel = "Actualizado $timeLabel",
          lastErrorMessage = result.errorMessage ?: scanResult.warningOrError ?: current.lastErrorMessage,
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
      _uiState.update { current ->
        val remaining =
          if (approved) current.allFiles.filterNot { it.id in ids } else current.allFiles
        current.copy(
          allFiles = remaining,
          breakdown =
            if (approved) repository.recalculateBreakdown(remaining) else current.breakdown,
          selectedFileIds =
            if (approved) current.selectedFileIds - ids else current.selectedFileIds,
          pendingMediaDeleteSender = null,
          isDeleting = approved,
        )
      }

      if (approved) {
        // Wait briefly for MediaStore unlink to settle while playing broom sweep animation
        delay(750L)
      }

      val scanResult = repository.scanRealStorage()
      val timeLabel = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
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
          imagesQueryStatus = scanResult.imagesQueryStatus,
          docsQueryStatus = scanResult.docsQueryStatus,
          selectedFileIds = if (approved) current.selectedFileIds - ids else current.selectedFileIds,
          pendingMediaDeleteSender = null,
          isDeleting = false,
          lastScanTimeLabel = "Actualizado $timeLabel",
          lastErrorMessage = scanResult.warningOrError,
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
