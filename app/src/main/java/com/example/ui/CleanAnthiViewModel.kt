package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CleanupEngine
import com.example.data.CleanupSnapshot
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
  private val cleanupEngine = CleanupEngine.getInstance(application.applicationContext)

  private val _uiState = MutableStateFlow(CleanAnthiUiState())
  val uiState: StateFlow<CleanAnthiUiState> = _uiState.asStateFlow()

  private var isRunningFinalRescan: Boolean = false

  init {
    val permStatus = repository.readPermissionStatus()
    _uiState.update {
      it.copy(
        hasStoragePermission = permStatus.anyGranted,
        hasAllStoragePermissions = permStatus.allGranted,
        permissionStatusLabel = permStatus.summaryLabel,
      )
    }
    observeCleanupEngine()
    val currentSnap = cleanupEngine.snapshot.value
    if (!currentSnap.isDeleting && !currentSnap.needsFinalRescan) {
      refreshStorage(animate = false)
    }
  }

  fun onAppResumed() {
    cleanupEngine.restoreFromDiskIfNeeded()
    val permStatus = repository.readPermissionStatus()
    _uiState.update { state ->
      val deletedIds = cleanupEngine.snapshot.value.deletedIds
      val filtered =
        if (deletedIds.isNotEmpty()) {
          state.allFiles.filterNot { it.id in deletedIds }
        } else {
          state.allFiles
        }
      val breakdown =
        if (filtered.size != state.allFiles.size) {
          repository.recalculateBreakdown(filtered, useCachedCapacity = true)
        } else {
          state.breakdown
        }
      state.copy(
        allFiles = filtered,
        breakdown = breakdown,
        selectedFileIds = state.selectedFileIds - deletedIds,
        hasStoragePermission = permStatus.anyGranted,
        hasAllStoragePermissions = permStatus.allGranted,
        permissionStatusLabel = permStatus.summaryLabel,
      )
    }
  }

  private fun observeCleanupEngine() {
    viewModelScope.launch {
      cleanupEngine.snapshot.collect { snap ->
        applyCleanupSnapshot(snap)
      }
    }
  }

  private fun applyCleanupSnapshot(snap: CleanupSnapshot) {
    if (snap.needsFinalRescan) {
      _uiState.update { state ->
        val remaining =
          if (snap.deletedIds.isNotEmpty()) {
            state.allFiles.filterNot { it.id in snap.deletedIds }
          } else {
            state.allFiles
          }
        val breakdown =
          if (remaining.size != state.allFiles.size) {
            repository.recalculateBreakdown(remaining, useCachedCapacity = true)
          } else {
            state.breakdown
          }
        state.copy(
          allFiles = remaining,
          breakdown = breakdown,
          selectedFileIds = state.selectedFileIds - snap.deletedIds,
          pendingDeleteIds = emptySet(),
          pendingMediaDeleteSender = null,
          isDeleting = true,
          deleteProgress = 1f,
          deleteProcessedCount = snap.totalCount.coerceAtLeast(snap.processedCount),
          deleteTotalCount = snap.totalCount,
        )
      }
      if (!isRunningFinalRescan) {
        isRunningFinalRescan = true
        viewModelScope.launch {
          runSingleFinalRescan(snap)
        }
      }
      return
    }

    if (snap.isDeleting) {
      _uiState.update { state ->
        val remaining =
          if (snap.deletedIds.isNotEmpty()) {
            state.allFiles.filterNot { it.id in snap.deletedIds }
          } else {
            state.allFiles
          }
        val breakdown =
          if (remaining.size != state.allFiles.size) {
            repository.recalculateBreakdown(remaining, useCachedCapacity = true)
          } else {
            state.breakdown
          }
        state.copy(
          allFiles = remaining,
          breakdown = breakdown,
          selectedFileIds = state.selectedFileIds - snap.deletedIds,
          pendingDeleteIds = emptySet(),
          pendingMediaDeleteSender = snap.pendingMediaDeleteSender,
          isDeleting = true,
          deleteProgress = snap.progress,
          deleteProcessedCount = snap.processedCount,
          deleteTotalCount = snap.totalCount,
        )
      }
    } else if (!isRunningFinalRescan && _uiState.value.isDeleting) {
      _uiState.update {
        it.copy(
          isDeleting = false,
          deleteProgress = 0f,
          deleteProcessedCount = 0,
          deleteTotalCount = 0,
          pendingMediaDeleteSender = null,
        )
      }
    }
  }

  private suspend fun runSingleFinalRescan(snap: CleanupSnapshot) {
    try {
      delay(280L)
      val scanResult = repository.scanRealStorage()
      val timeLabel = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
      _uiState.update { current ->
        current.copy(
          breakdown = scanResult.breakdown,
          allFiles = scanResult.files,
          imagesQueryStatus = scanResult.imagesQueryStatus,
          docsQueryStatus = scanResult.docsQueryStatus,
          pendingDeleteIds = emptySet(),
          pendingMediaDeleteSender = null,
          isDeleting = false,
          deleteProgress = 0f,
          deleteProcessedCount = 0,
          deleteTotalCount = 0,
          lastScanTimeLabel = "Actualizado $timeLabel",
          lastErrorMessage = snap.errorMessage ?: scanResult.warningOrError,
          statusMessage = snap.completedMessage,
        )
      }
    } catch (t: Throwable) {
      _uiState.update { current ->
        current.copy(
          isDeleting = false,
          deleteProgress = 0f,
          deleteProcessedCount = 0,
          deleteTotalCount = 0,
          pendingMediaDeleteSender = null,
          lastErrorMessage = snap.errorMessage ?: t.localizedMessage,
          statusMessage = snap.completedMessage,
        )
      }
    } finally {
      isRunningFinalRescan = false
      cleanupEngine.acknowledgeFinalRescanDone()
    }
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

  fun openCategoryInHeavy(
    typeFilter: TypeFilter,
    sizeFilter: SizeFilter = SizeFilter.ALL_ANY,
  ) {
    _uiState.update {
      it.copy(
        currentTab = AppTab.HEAVY_FILES,
        typeFilter = typeFilter,
        sizeFilter = sizeFilter,
        activeQuickCleanBucket = null,
        selectedFileIds = emptySet(),
      )
    }
  }

  fun openWhatsAppQuickClean() {
    _uiState.update {
      it.copy(
        currentTab = AppTab.QUICK_CLEAN,
        activeQuickCleanBucket = QuickCleanBucket.WHATSAPP_MEDIA,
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
        val activeDeletedIds = cleanupEngine.snapshot.value.deletedIds
        val liveFiles =
          if (activeDeletedIds.isNotEmpty()) {
            scanResult.files.filterNot { it.id in activeDeletedIds }
          } else {
            scanResult.files
          }
        val liveBreakdown =
          if (liveFiles.size != scanResult.files.size) {
            repository.recalculateBreakdown(liveFiles, useCachedCapacity = true)
          } else {
            scanResult.breakdown
          }
        _uiState.update { state ->
          val validIds = liveFiles.map { it.id }.toSet()
          state.copy(
            breakdown = liveBreakdown,
            allFiles = liveFiles,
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
    if (idsToDelete.isEmpty() || state.isDeleting || cleanupEngine.snapshot.value.isDeleting) return

    val targetFiles =
      state.allFiles.filter {
        it.id in idsToDelete && !repository.isProtectedWhatsAppItem(it.name, it.folderPath)
      }
    _uiState.update { it.copy(pendingDeleteIds = emptySet()) }
    if (targetFiles.isEmpty()) return

    cleanupEngine.startCleanup(targetFiles)
  }

  fun onMediaDeleteConfirmed(approved: Boolean) {
    cleanupEngine.onMediaBatchConfirmed(approved)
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
