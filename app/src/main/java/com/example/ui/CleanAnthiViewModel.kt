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
import kotlinx.coroutines.yield

class CleanAnthiViewModel(application: Application) : AndroidViewModel(application) {

  private val repository = StorageRepository(application.applicationContext)

  private val _uiState = MutableStateFlow(CleanAnthiUiState())
  val uiState: StateFlow<CleanAnthiUiState> = _uiState.asStateFlow()

  private var pendingMediaDeleteQueue: List<CleanableFile> = emptyList()
  private var currentMediaBatchFiles: List<CleanableFile> = emptyList()
  private var deleteTotalCount: Int = 0
  private var deleteProcessedCount: Int = 0
  private var deleteAccumulatedCount: Int = 0
  private var deleteAccumulatedBytes: Long = 0L
  private var deleteAccumulatedFailed: Int = 0
  private var deleteErrorMessages: MutableList<String> = mutableListOf()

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
    pendingMediaDeleteQueue = emptyList()
    currentMediaBatchFiles = emptyList()
    deleteTotalCount = targetFiles.size.coerceAtLeast(1)
    deleteProcessedCount = 0
    deleteAccumulatedCount = 0
    deleteAccumulatedBytes = 0L
    deleteAccumulatedFailed = 0
    deleteErrorMessages = mutableListOf()

    val (groupedMediaTargets, directTargets) =
      targetFiles.partition { repository.isMediaStoreBatchCapableUri(it.contentUri) }

    viewModelScope.launch {
      _uiState.update {
        it.copy(
          pendingDeleteIds = emptySet(),
          isDeleting = true,
          deleteProgress = 0.02f,
          deleteProcessedCount = 0,
          deleteTotalCount = deleteTotalCount,
        )
      }

      val extraMediaQueue = mutableListOf<CleanableFile>()
      var preRFallbackSender: android.content.IntentSender? = null

      // 1. Delete SAF/File/MediaStore.Files items in fast parallel batches (chunks of 30)
      if (directTargets.isNotEmpty()) {
        for (chunk in directTargets.chunked(30)) {
          val outcome = repository.deleteDirectBatch(chunk)
          deleteProcessedCount += (chunk.size - outcome.fallbackMediaItems.size).coerceAtLeast(0)
          deleteAccumulatedCount += outcome.deletedIds.size
          deleteAccumulatedBytes += outcome.deletedBytes
          deleteAccumulatedFailed += outcome.failedCount
          if (outcome.fallbackMediaItems.isNotEmpty()) {
            extraMediaQueue.addAll(outcome.fallbackMediaItems)
            if (preRFallbackSender == null) {
              preRFallbackSender = outcome.firstRecoverableSender
            }
          }
          outcome.errorMessage?.let { deleteErrorMessages.add(it) }

          val progressNow =
            (deleteProcessedCount.toFloat() / deleteTotalCount.toFloat()).coerceIn(0.02f, 0.94f)
          _uiState.update { current ->
            val remaining =
              if (outcome.deletedIds.isNotEmpty()) {
                current.allFiles.filterNot { it.id in outcome.deletedIds }
              } else {
                current.allFiles
              }
            current.copy(
              allFiles = remaining,
              breakdown =
                if (outcome.deletedIds.isNotEmpty()) {
                  repository.recalculateBreakdown(remaining, useCachedCapacity = true)
                } else {
                  current.breakdown
                },
              selectedFileIds = current.selectedFileIds - outcome.deletedIds,
              deleteProgress = progressNow,
              deleteProcessedCount = deleteProcessedCount,
            )
          }
          yield()
        }
      }

      // 2. Enqueue MediaStore URIs for grouped native Android deletion (no 1-by-1 IPC exception loops)
      pendingMediaDeleteQueue = groupedMediaTargets + extraMediaQueue
      if (pendingMediaDeleteQueue.isNotEmpty()) {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.R && preRFallbackSender != null) {
          currentMediaBatchFiles = listOf(pendingMediaDeleteQueue.first())
          pendingMediaDeleteQueue = emptyList()
          _uiState.update { it.copy(pendingMediaDeleteSender = preRFallbackSender) }
        } else {
          launchNextMediaBatchOrFinish()
        }
      } else {
        finishDeleteAndRescan()
      }
    }
  }

  private suspend fun launchNextMediaBatchOrFinish() {
    while (pendingMediaDeleteQueue.isNotEmpty()) {
      val grouped = repository.createGroupedMediaDeleteRequest(pendingMediaDeleteQueue)
      pendingMediaDeleteQueue = grouped.remainingFiles
      if (grouped.intentSender != null && grouped.batchFiles.isNotEmpty()) {
        currentMediaBatchFiles = grouped.batchFiles
        _uiState.update { it.copy(pendingMediaDeleteSender = grouped.intentSender) }
        return
      } else {
        val skipped = grouped.batchFiles.size.coerceAtLeast(1)
        deleteProcessedCount = (deleteProcessedCount + skipped).coerceAtMost(deleteTotalCount)
        deleteAccumulatedFailed += skipped
        grouped.errorMessage?.let { deleteErrorMessages.add(it) }
      }
    }
    finishDeleteAndRescan()
  }

  fun onMediaDeleteConfirmed(approved: Boolean) {
    val batch = currentMediaBatchFiles
    currentMediaBatchFiles = emptyList()
    val batchIds = batch.map { it.id }.toSet()

    viewModelScope.launch {
      deleteProcessedCount = (deleteProcessedCount + batch.size).coerceAtMost(deleteTotalCount)
      if (approved) {
        deleteAccumulatedCount += batch.size
        deleteAccumulatedBytes += batch.sumOf { it.sizeBytes }
      } else {
        deleteAccumulatedFailed += batch.size
        pendingMediaDeleteQueue = emptyList()
      }

      val progressNow =
        (deleteProcessedCount.toFloat() / deleteTotalCount.toFloat()).coerceIn(0.05f, 0.95f)
      _uiState.update { current ->
        val remaining =
          if (approved && batchIds.isNotEmpty()) {
            current.allFiles.filterNot { it.id in batchIds }
          } else {
            current.allFiles
          }
        current.copy(
          allFiles = remaining,
          breakdown =
            if (approved && batchIds.isNotEmpty()) {
              repository.recalculateBreakdown(remaining, useCachedCapacity = true)
            } else {
              current.breakdown
            },
          selectedFileIds =
            if (approved) current.selectedFileIds - batchIds else current.selectedFileIds,
          pendingMediaDeleteSender = null,
          isDeleting = true,
          deleteProgress = progressNow,
          deleteProcessedCount = deleteProcessedCount,
        )
      }

      if (approved && pendingMediaDeleteQueue.isNotEmpty()) {
        launchNextMediaBatchOrFinish()
      } else {
        finishDeleteAndRescan(wasCancelled = !approved && deleteAccumulatedCount == 0)
      }
    }
  }

  private suspend fun finishDeleteAndRescan(wasCancelled: Boolean = false) {
    _uiState.update {
      it.copy(
        pendingMediaDeleteSender = null,
        isDeleting = true,
        deleteProgress = 0.96f,
        deleteProcessedCount = deleteTotalCount,
      )
    }

    if (!wasCancelled) {
      delay(450L)
    }
    val scanResult = repository.scanRealStorage()
    val timeLabel = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())

    _uiState.update {
      it.copy(
        deleteProgress = 1f,
        deleteProcessedCount = deleteTotalCount,
      )
    }
    delay(220L)

    val freedLabel = StorageRepository.formatBytes(deleteAccumulatedBytes)
    val errorJoined = deleteErrorMessages.distinct().joinToString(" | ").ifBlank { null }
    val msg =
      when {
        wasCancelled -> "Eliminación cancelada por el usuario."
        deleteAccumulatedFailed == 0 ->
          "Se liberaron $freedLabel ($deleteAccumulatedCount archivos eliminados)."
        else ->
          errorJoined
            ?: "Se liberaron $freedLabel ($deleteAccumulatedCount eliminados, $deleteAccumulatedFailed no pudieron eliminarse)."
      }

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
        lastErrorMessage = errorJoined ?: scanResult.warningOrError,
        statusMessage = msg,
      )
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
