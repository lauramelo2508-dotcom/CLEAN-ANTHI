package com.example.data

import android.content.Context
import android.content.IntentSender
import android.os.Build
import com.example.model.CleanableFile
import com.example.service.CleanupForegroundService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield
import kotlin.math.roundToInt

data class CleanupSnapshot(
  val isDeleting: Boolean = false,
  val progress: Float = 0f,
  val processedCount: Int = 0,
  val totalCount: Int = 0,
  val deletedIds: Set<String> = emptySet(),
  val deletedCount: Int = 0,
  val deletedBytes: Long = 0L,
  val failedCount: Int = 0,
  val pendingMediaDeleteSender: IntentSender? = null,
  val needsFinalRescan: Boolean = false,
  val completedMessage: String? = null,
  val errorMessage: String? = null,
)

class CleanupEngine private constructor(private val appContext: Context) {

  private val repository = StorageRepository(appContext)
  private val store = CleanupStateStore(appContext)
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  private val _snapshot = MutableStateFlow(CleanupSnapshot())
  val snapshot: StateFlow<CleanupSnapshot> = _snapshot.asStateFlow()

  private var activeJob: Job? = null
  private var pendingMediaQueue: List<CleanableFile> = emptyList()
  private var currentMediaBatch: List<CleanableFile> = emptyList()
  private val accumulatedDeletedIds = linkedSetOf<String>()
  private var totalCount: Int = 0
  private var processedCount: Int = 0
  private var deletedCount: Int = 0
  private var deletedBytes: Long = 0L
  private var failedCount: Int = 0
  private val errorMessages = linkedSetOf<String>()

  init {
    restoreFromDiskIfNeeded()
  }

  @Synchronized
  fun restoreFromDiskIfNeeded() {
    if (activeJob?.isActive == true || _snapshot.value.isDeleting) return
    val persisted = store.load()
    if (!persisted.isActive && !persisted.needsFinalRescan && persisted.pendingFiles.isEmpty()) {
      return
    }

    accumulatedDeletedIds.clear()
    accumulatedDeletedIds.addAll(persisted.deletedIds)
    totalCount = persisted.totalCount
    processedCount = persisted.processedCount
    deletedCount = persisted.deletedCount
    deletedBytes = persisted.deletedBytes
    failedCount = persisted.failedCount
    errorMessages.clear()
    persisted.errorMessage?.let { errorMessages.add(it) }

    if (persisted.isActive && persisted.pendingFiles.isNotEmpty()) {
      val safePending =
        persisted.pendingFiles.filterNot { repository.isProtectedWhatsAppItem(it.name, it.folderPath) }
      if (safePending.isNotEmpty()) {
        resumePendingQueue(safePending)
        return
      }
    }

    _snapshot.value =
      CleanupSnapshot(
        isDeleting = false,
        progress = if (persisted.needsFinalRescan) 1f else 0f,
        processedCount = persisted.processedCount,
        totalCount = persisted.totalCount,
        deletedIds = persisted.deletedIds,
        deletedCount = persisted.deletedCount,
        deletedBytes = persisted.deletedBytes,
        failedCount = persisted.failedCount,
        pendingMediaDeleteSender = null,
        needsFinalRescan = persisted.needsFinalRescan,
        completedMessage = persisted.completedMessage,
        errorMessage = persisted.errorMessage,
      )
  }

  fun startCleanup(filesToDelete: List<CleanableFile>) {
    if (activeJob?.isActive == true || _snapshot.value.isDeleting) return
    val safeFiles =
      filesToDelete.filterNot { repository.isProtectedWhatsAppItem(it.name, it.folderPath) }
    if (safeFiles.isEmpty()) return

    accumulatedDeletedIds.clear()
    pendingMediaQueue = emptyList()
    currentMediaBatch = emptyList()
    totalCount = safeFiles.size
    processedCount = 0
    deletedCount = 0
    deletedBytes = 0L
    failedCount = 0
    errorMessages.clear()

    resumePendingQueue(safeFiles)
  }

  private fun resumePendingQueue(queue: List<CleanableFile>) {
    val (groupedMediaTargets, directTargets) =
      queue.partition { repository.isMediaStoreBatchCapableUri(it.contentUri) }

    activeJob?.cancel()
    activeJob =
      scope.launch {
        val initialProgress =
          if (totalCount > 0 && processedCount > 0) {
            (processedCount.toFloat() / totalCount.toFloat()).coerceIn(0.02f, 0.95f)
          } else {
            0.02f
          }
        persistAndPublish(
          isActive = true,
          remainingPending = queue,
          progress = initialProgress,
          pendingSender = null,
          needsRescan = false,
          completedMsg = null,
        )
        updateForegroundNotification(initialProgress)

        val extraMediaQueue = mutableListOf<CleanableFile>()
        var preRFallbackSender: IntentSender? = null

        // Process direct/SAF/MediaStore.Files in wide 100-item asynchronous batches (progress updates per batch)
        if (directTargets.isNotEmpty()) {
          val remainingDirect = directTargets.toMutableList()
          for (chunk in directTargets.chunked(WIDE_BATCH_SIZE)) {
            val outcome = repository.deleteDirectBatch(chunk)
            val processedChunkIds = chunk.map { it.id }.toSet()
            remainingDirect.removeAll { it.id in processedChunkIds }

            processedCount =
              (processedCount + (chunk.size - outcome.fallbackMediaItems.size).coerceAtLeast(0))
                .coerceAtMost(totalCount)
            deletedCount += outcome.deletedIds.size
            deletedBytes += outcome.deletedBytes
            failedCount += outcome.failedCount
            accumulatedDeletedIds.addAll(outcome.deletedIds)
            if (outcome.fallbackMediaItems.isNotEmpty()) {
              extraMediaQueue.addAll(outcome.fallbackMediaItems)
              if (preRFallbackSender == null) {
                preRFallbackSender = outcome.firstRecoverableSender
              }
            }
            outcome.errorMessage?.let { errorMessages.add(it) }

            val batchProgress =
              (processedCount.toFloat() / totalCount.coerceAtLeast(1).toFloat())
                .coerceIn(0.03f, 0.95f)
            val remainingAll = remainingDirect + groupedMediaTargets + extraMediaQueue
            persistAndPublish(
              isActive = true,
              remainingPending = remainingAll,
              progress = batchProgress,
              pendingSender = null,
              needsRescan = false,
              completedMsg = null,
            )
            updateForegroundNotification(batchProgress)
            yield()
          }
        }

        pendingMediaQueue = groupedMediaTargets + extraMediaQueue
        if (pendingMediaQueue.isNotEmpty()) {
          if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R && preRFallbackSender != null) {
            currentMediaBatch = listOf(pendingMediaQueue.first())
            pendingMediaQueue = emptyList()
            val progressNow =
              (processedCount.toFloat() / totalCount.coerceAtLeast(1).toFloat())
                .coerceIn(0.03f, 0.95f)
            persistAndPublish(
              isActive = true,
              remainingPending = currentMediaBatch,
              progress = progressNow,
              pendingSender = preRFallbackSender,
              needsRescan = false,
              completedMsg = null,
            )
          } else {
            launchNextMediaBatchOrFinish()
          }
        } else {
          markReadyForFinalRescan(wasCancelled = false)
        }
      }
  }

  private fun launchNextMediaBatchOrFinish() {
    while (pendingMediaQueue.isNotEmpty()) {
      val grouped = repository.createGroupedMediaDeleteRequest(pendingMediaQueue)
      pendingMediaQueue = grouped.remainingFiles
      if (grouped.intentSender != null && grouped.batchFiles.isNotEmpty()) {
        currentMediaBatch = grouped.batchFiles
        val progressNow =
          (processedCount.toFloat() / totalCount.coerceAtLeast(1).toFloat())
            .coerceIn(0.03f, 0.95f)
        persistAndPublish(
          isActive = true,
          remainingPending = currentMediaBatch + pendingMediaQueue,
          progress = progressNow,
          pendingSender = grouped.intentSender,
          needsRescan = false,
          completedMsg = null,
        )
        return
      } else {
        val skipped = grouped.batchFiles.size.coerceAtLeast(1)
        processedCount = (processedCount + skipped).coerceAtMost(totalCount)
        failedCount += skipped
        grouped.errorMessage?.let { errorMessages.add(it) }
      }
    }
    markReadyForFinalRescan(wasCancelled = false)
  }

  fun onMediaBatchConfirmed(approved: Boolean) {
    val batch = currentMediaBatch
    currentMediaBatch = emptyList()
    if (batch.isEmpty() && pendingMediaQueue.isEmpty()) return

    scope.launch {
      processedCount = (processedCount + batch.size).coerceAtMost(totalCount)
      if (approved) {
        deletedCount += batch.size
        deletedBytes += batch.sumOf { it.sizeBytes }
        accumulatedDeletedIds.addAll(batch.map { it.id })
      } else {
        failedCount += batch.size
        pendingMediaQueue = emptyList()
      }

      val progressNow =
        (processedCount.toFloat() / totalCount.coerceAtLeast(1).toFloat())
          .coerceIn(0.05f, 0.96f)
      updateForegroundNotification(progressNow)

      if (approved && pendingMediaQueue.isNotEmpty()) {
        persistAndPublish(
          isActive = true,
          remainingPending = pendingMediaQueue,
          progress = progressNow,
          pendingSender = null,
          needsRescan = false,
          completedMsg = null,
        )
        launchNextMediaBatchOrFinish()
      } else {
        markReadyForFinalRescan(wasCancelled = !approved && deletedCount == 0)
      }
    }
  }

  private fun markReadyForFinalRescan(wasCancelled: Boolean) {
    val freedLabel = StorageRepository.formatBytes(deletedBytes)
    val errorJoined = errorMessages.distinct().joinToString(" | ").ifBlank { null }
    val msg =
      when {
        wasCancelled -> "Eliminación cancelada por el usuario."
        failedCount == 0 -> "Se liberaron $freedLabel ($deletedCount archivos eliminados)."
        else ->
          errorJoined
            ?: "Se liberaron $freedLabel ($deletedCount eliminados, $failedCount no pudieron eliminarse)."
      }

    processedCount = totalCount
    updateForegroundNotification(1f)
    persistAndPublish(
      isActive = false,
      remainingPending = emptyList(),
      progress = 1f,
      pendingSender = null,
      needsRescan = true,
      completedMsg = msg,
      errorMsg = errorJoined,
    )
    CleanupForegroundService.stop(appContext)
  }

  fun acknowledgeFinalRescanDone() {
    store.clearCompletedFlags()
    _snapshot.value = CleanupSnapshot()
  }

  private fun updateForegroundNotification(progress: Float) {
    val pct = (progress * 100f).roundToInt().coerceIn(0, 100)
    CleanupForegroundService.startOrUpdate(
      context = appContext,
      percent = pct,
      processed = processedCount,
      total = totalCount,
    )
  }

  private fun persistAndPublish(
    isActive: Boolean,
    remainingPending: List<CleanableFile>,
    progress: Float,
    pendingSender: IntentSender?,
    needsRescan: Boolean,
    completedMsg: String?,
    errorMsg: String? = errorMessages.distinct().joinToString(" | ").ifBlank { null },
  ) {
    val deletedCopy = accumulatedDeletedIds.toSet()
    store.save(
      CleanupStateStore.PersistedCleanupState(
        isActive = isActive,
        totalCount = totalCount,
        processedCount = processedCount,
        deletedCount = deletedCount,
        deletedBytes = deletedBytes,
        failedCount = failedCount,
        pendingFiles = remainingPending,
        deletedIds = deletedCopy,
        completedMessage = completedMsg,
        errorMessage = errorMsg,
        needsFinalRescan = needsRescan,
      )
    )
    _snapshot.value =
      CleanupSnapshot(
        isDeleting = isActive,
        progress = progress,
        processedCount = processedCount,
        totalCount = totalCount,
        deletedIds = deletedCopy,
        deletedCount = deletedCount,
        deletedBytes = deletedBytes,
        failedCount = failedCount,
        pendingMediaDeleteSender = pendingSender,
        needsFinalRescan = needsRescan,
        completedMessage = completedMsg,
        errorMessage = errorMsg,
      )
  }

  companion object {
    private const val WIDE_BATCH_SIZE = 100

    @Volatile
    private var instance: CleanupEngine? = null

    fun getInstance(context: Context): CleanupEngine {
      return instance
        ?: synchronized(this) {
          instance ?: CleanupEngine(context.applicationContext).also { instance = it }
        }
    }
  }
}
