package com.example.data

import android.Manifest
import android.app.RecoverableSecurityException
import android.app.usage.StorageStatsManager
import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.content.pm.PackageManager
import android.database.Cursor
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.storage.StorageManager
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.util.Size
import androidx.core.content.ContextCompat
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.example.model.CleanableFile
import com.example.model.ConnectedFolder
import com.example.model.FileCategory
import com.example.model.QuickCleanBucket
import com.example.model.StorageBreakdown
import java.io.File
import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

class StorageRepository(private val context: Context) {

  @Volatile
  private var lastKnownCapacity: DeviceCapacity? = null

  data class DeviceCapacity(
    val totalBytes: Long,
    val freeBytes: Long,
    val usedBytes: Long,
  )

  data class PermissionStatus(
    val anyGranted: Boolean,
    val allGranted: Boolean,
    val hasFullImages: Boolean,
    val hasPartialVisualOnly: Boolean,
    val summaryLabel: String,
    val missingLabels: List<String>,
  )

  fun requiredStoragePermissions(): Array<String> {
    return when {
      Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ->
        arrayOf(
          Manifest.permission.READ_MEDIA_IMAGES,
          Manifest.permission.READ_MEDIA_VIDEO,
          Manifest.permission.READ_MEDIA_AUDIO,
        )
      Build.VERSION.SDK_INT <= Build.VERSION_CODES.P ->
        arrayOf(
          Manifest.permission.READ_EXTERNAL_STORAGE,
          Manifest.permission.WRITE_EXTERNAL_STORAGE,
        )
      else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }
  }

  fun permissionsToRequestOnScan(): Array<String> {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      val missing =
        requiredStoragePermissions().filter { perm ->
          ContextCompat.checkSelfPermission(context, perm) != PackageManager.PERMISSION_GRANTED
        }
      if (missing.isNotEmpty()) {
        // Always include READ_MEDIA_VIDEO alongside READ_MEDIA_IMAGES on Android 14+ when visual access is partial/missing
        // so the system visual permission sheet lets the user switch to full photo/image access.
        val needsVisualPrompt =
          Manifest.permission.READ_MEDIA_IMAGES in missing ||
            Manifest.permission.READ_MEDIA_VIDEO in missing
        return if (needsVisualPrompt) {
          (missing + listOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO))
            .distinct()
            .toTypedArray()
        } else {
          missing.toTypedArray()
        }
      }
    }
    return requiredStoragePermissions()
  }

  fun readPermissionStatus(): PermissionStatus {
    val required = requiredStoragePermissions()
    val grantedMap =
      required.associateWith { perm ->
        ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
      }
    val visualSelectedGranted =
      Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
        ContextCompat.checkSelfPermission(
          context,
          Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
        ) == PackageManager.PERMISSION_GRANTED

    val hasFullImages =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        grantedMap[Manifest.permission.READ_MEDIA_IMAGES] == true
      } else {
        grantedMap[Manifest.permission.READ_EXTERNAL_STORAGE] == true
      }

    val hasPartialVisualOnly = visualSelectedGranted && !hasFullImages

    val anyGranted = grantedMap.values.any { it } || visualSelectedGranted
    val allGranted = grantedMap.values.all { it }

    fun shortName(perm: String): String =
      when (perm) {
        Manifest.permission.READ_MEDIA_IMAGES -> "Imágenes completas"
        Manifest.permission.READ_MEDIA_VIDEO -> "Videos"
        Manifest.permission.READ_MEDIA_AUDIO -> "Audio"
        Manifest.permission.READ_EXTERNAL_STORAGE -> "Lectura de almacenamiento"
        Manifest.permission.WRITE_EXTERNAL_STORAGE -> "Escritura de almacenamiento"
        else -> perm.substringAfterLast('.')
      }

    val missing =
      grantedMap
        .filter { (_, ok) -> !ok }
        .keys
        .map(::shortName)

    val label =
      when {
        allGranted ->
          "Permisos completos concedidos • Android API ${Build.VERSION.SDK_INT}"
        hasPartialVisualOnly ->
          "Acceso parcial (fotos/videos seleccionados; falta ${missing.joinToString(", ")}) • Android API ${Build.VERSION.SDK_INT}"
        anyGranted ->
          "Permisos parciales (faltan: ${missing.joinToString(", ")}) • Android API ${Build.VERSION.SDK_INT}"
        else ->
          "Sin permisos de medios/archivos • Android API ${Build.VERSION.SDK_INT}"
      }

    return PermissionStatus(
      anyGranted = anyGranted,
      allGranted = allGranted,
      hasFullImages = hasFullImages,
      hasPartialVisualOnly = hasPartialVisualOnly,
      summaryLabel = label,
      missingLabels = missing,
    )
  }

  fun hasMediaPermissions(): Boolean = readPermissionStatus().anyGranted

  fun hasAllMediaPermissions(): Boolean = readPermissionStatus().allGranted

  fun readRealDeviceCapacity(): DeviceCapacity {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      try {
        val statsManager =
          context.getSystemService(Context.STORAGE_STATS_SERVICE) as? StorageStatsManager
        if (statsManager != null) {
          val total = statsManager.getTotalBytes(StorageManager.UUID_DEFAULT)
          val free = statsManager.getFreeBytes(StorageManager.UUID_DEFAULT)
          if (total > 0L) {
            return DeviceCapacity(
              totalBytes = total,
              freeBytes = free.coerceIn(0L, total),
              usedBytes = (total - free).coerceAtLeast(0L),
            )
          }
        }
      } catch (_: Throwable) {
        // Fallback to StatFs when StorageStatsManager is restricted or unavailable
      }
    }

    val statFs = StatFs(Environment.getDataDirectory().path)
    val total = statFs.totalBytes
    val free = statFs.availableBytes
    return DeviceCapacity(
      totalBytes = total,
      freeBytes = free.coerceIn(0L, total),
      usedBytes = (total - free).coerceAtLeast(0L),
    ).also { lastKnownCapacity = it }
  }

  private fun cacheCapacity(cap: DeviceCapacity): DeviceCapacity {
    lastKnownCapacity = cap
    return cap
  }

  fun getConnectedFolders(): List<ConnectedFolder> {
    val persisted = context.contentResolver.persistedUriPermissions
    return persisted
      .filter { it.isReadPermission }
      .map { perm ->
        val name = extractFolderDisplayName(perm.uri)
        ConnectedFolder(uriString = perm.uri.toString(), displayName = name)
      }
      .distinctBy { it.uriString }
  }

  fun persistFolderPermission(treeUri: Uri): ConnectedFolder? {
    val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    try {
      context.contentResolver.takePersistableUriPermission(treeUri, flags)
    } catch (_: SecurityException) {
      try {
        context.contentResolver.takePersistableUriPermission(
          treeUri,
          Intent.FLAG_GRANT_READ_URI_PERMISSION,
        )
      } catch (_: SecurityException) {
        return null
      }
    }
    return ConnectedFolder(
      uriString = treeUri.toString(),
      displayName = extractFolderDisplayName(treeUri),
    )
  }

  fun releaseFolderPermission(uriString: String) {
    val uri = Uri.parse(uriString)
    val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    try {
      context.contentResolver.releasePersistableUriPermission(uri, flags)
    } catch (_: SecurityException) {
      // Permission already released or invalid
    }
  }

  private data class CollectionQueryStats(
    val cursorNull: Boolean = false,
    val rawRows: Int = 0,
    val addedCount: Int = 0,
    val error: String? = null,
  )

  data class ScanResult(
    val breakdown: StorageBreakdown,
    val files: List<CleanableFile>,
    val imagesQueryStatus: String,
    val docsQueryStatus: String,
    val warningOrError: String? = null,
  )

  suspend fun scanRealStorage(): ScanResult =
    withContext(Dispatchers.IO) {
      val capacity = cacheCapacity(readRealDeviceCapacity())
      val scannedFiles = mutableListOf<CleanableFile>()
      val scanErrors = mutableListOf<String>()

      // 1. Always attempt MediaStore queries with independent per-collection quotas so Videos never blocks Images/Docs
      scanMediaStoreCollection(
        uri = MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
        forcedCategory = FileCategory.VIDEO,
        defaultFolder = "Movies",
        sourceLabel = "Videos",
        maxItems = 3000,
        sink = scannedFiles,
        errors = scanErrors,
      )
      val imagesStats =
        scanMediaStoreCollection(
          uri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
          forcedCategory = FileCategory.IMAGE,
          defaultFolder = "Pictures",
          sourceLabel = "Imágenes",
          maxItems = 15000,
          sink = scannedFiles,
          errors = scanErrors,
        )
      scanMediaStoreCollection(
        uri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
        forcedCategory = null,
        defaultFolder = "Music",
        sourceLabel = "Audio",
        maxItems = 2000,
        sink = scannedFiles,
        errors = scanErrors,
      )
      val downloadsStats =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
          scanMediaStoreCollection(
            uri = MediaStore.Downloads.EXTERNAL_CONTENT_URI,
            forcedCategory = null,
            defaultFolder = "Download",
            sourceLabel = "Descargas",
            maxItems = 2500,
            sink = scannedFiles,
            errors = scanErrors,
          )
        } else {
          CollectionQueryStats()
        }
      val docsFilesStats = scanMediaStoreFilesDocs(scannedFiles, scanErrors)

      // 2. Scan public Download, Pictures, DCIM & Documents directories when directly readable
      scanPublicDirectory(Environment.DIRECTORY_DOWNLOADS, "Download", scannedFiles)
      scanPublicDirectory(Environment.DIRECTORY_DOCUMENTS, "Documents", scannedFiles)
      scanPublicDirectory(Environment.DIRECTORY_PICTURES, "Pictures", scannedFiles)
      scanPublicDirectory(Environment.DIRECTORY_DCIM, "DCIM", scannedFiles)

      // 3. Scan all SAF folders explicitly authorized by the user with an independent counter per tree
      val persistedTrees = context.contentResolver.persistedUriPermissions.filter { it.isReadPermission }
      var safAddedCount = 0
      for (permission in persistedTrees) {
        val rootDocId = DocumentsContract.getTreeDocumentId(permission.uri)
        val rootName = extractFolderDisplayName(permission.uri)
        val treeCounter = IntArray(1)
        traverseDocumentTree(
          contentResolver = context.contentResolver,
          treeUri = permission.uri,
          parentDocId = rootDocId,
          relativeFolder = rootName,
          depth = 0,
          treeAddedCounter = treeCounter,
          maxTreeItems = 3000,
          sink = scannedFiles,
        )
        safAddedCount += treeCounter[0]
      }

      // 4. Scan directly accessible WhatsApp Media directories (strictly excluding Databases/Backups/chats)
      scanWhatsAppMediaDirectories(scannedFiles)

      // 5. Also scan app-accessible external media/files directories if any exist
      scanAppAccessibleDirectories(scannedFiles)

      val deduplicated =
        scannedFiles.distinctBy { "${it.name.lowercase(Locale.ROOT)}::${it.sizeBytes}::${it.folderPath.lowercase(Locale.ROOT)}" }
      // 6. Reclassify by extension, MIME, and folder path before building category totals
      val reclassified =
        deduplicated
          .filterNot { isProtectedChatOrBackup(it.name, it.folderPath) }
          .map { file ->
            val resolved = classifyFile(file.name, file.mimeType, file.folderPath, existingCategory = file.category)
            val whatsAppFlag = file.isWhatsAppMedia || isWhatsAppMediaPath(file.name, file.folderPath)
            if (resolved != file.category || whatsAppFlag != file.isWhatsAppMedia) {
              file.copy(category = resolved, isWhatsAppMedia = whatsAppFlag)
            } else {
              file
            }
          }
      val annotatedFiles = annotateDuplicates(reclassified)
      val breakdown = buildBreakdown(capacity = capacity, files = annotatedFiles)
      val permStatus = readPermissionStatus()

      val imagesQueryStatus =
        when {
          imagesStats.error != null ->
            "Consulta MediaStore.Images falló: ${imagesStats.error}"
          imagesStats.cursorNull ->
            "MediaStore.Images devolvió cursor nulo (sin permiso de lectura)."
          permStatus.hasPartialVisualOnly ->
            "MediaStore.Images devolvió ${imagesStats.rawRows} fila(s) en modo selección parcial • Total imágenes/capturas: ${breakdown.imagesCount} (${formatBytes(breakdown.imagesBytes)})."
          !permStatus.hasFullImages ->
            "Sin permiso completo de Imágenes (MediaStore.Images devolvió ${imagesStats.rawRows} fila(s)) • Total: ${breakdown.imagesCount} (${formatBytes(breakdown.imagesBytes)})."
          else ->
            "MediaStore.Images devolvió ${imagesStats.rawRows} fila(s) • Total imágenes/capturas: ${breakdown.imagesCount} (${formatBytes(breakdown.imagesBytes)})."
        }

      val docsQueryStatus =
        "Downloads: ${downloadsStats.addedCount} • MediaStore.Files: ${docsFilesStats.addedCount} • Carpetas autorizadas: $safAddedCount • Total Docs/APKs: ${breakdown.documentsCount} (${formatBytes(breakdown.documentsBytes)})."

      val diagnostic =
        when {
          !permStatus.anyGranted && annotatedFiles.isEmpty() ->
            "Permisos de almacenamiento/medios no concedidos (${permStatus.missingLabels.joinToString(", ")}). Toca Reintentar permisos."
          scanErrors.isNotEmpty() -> scanErrors.joinToString(" | ")
          !permStatus.hasFullImages ->
            "Acceso a Imágenes incompleto (${permStatus.missingLabels.joinToString(", ")}). Toca 'Escanear Almacenamiento Real' o 'Completar permisos' para habilitar todas las fotos y capturas."
          permStatus.anyGranted && annotatedFiles.isEmpty() ->
            "Permisos activos (${permStatus.summaryLabel}), pero MediaStore devolvió 0 archivos reales en este dispositivo/emulador."
          else -> null
        }
      ScanResult(
        breakdown = breakdown,
        files = annotatedFiles.sortedByDescending { it.sizeBytes },
        imagesQueryStatus = imagesQueryStatus,
        docsQueryStatus = docsQueryStatus,
        warningOrError = diagnostic,
      )
    }

  data class BatchDeleteOutcome(
    val deletedIds: Set<String>,
    val deletedBytes: Long,
    val failedCount: Int,
    val fallbackMediaItems: List<CleanableFile> = emptyList(),
    val firstRecoverableSender: IntentSender? = null,
    val errorMessage: String? = null,
  )

  data class GroupedMediaDeleteRequest(
    val intentSender: IntentSender?,
    val batchFiles: List<CleanableFile>,
    val remainingFiles: List<CleanableFile>,
    val errorMessage: String? = null,
  )

  fun isProtectedWhatsAppItem(name: String, folderPath: String): Boolean =
    isProtectedChatOrBackup(name, folderPath)

  fun isMediaStoreBatchCapableUri(contentUri: String?): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || contentUri.isNullOrBlank()) return false
    val uri = Uri.parse(contentUri)
    if (DocumentsContract.isDocumentUri(context, uri)) return false
    val lower = contentUri.lowercase(Locale.ROOT)
    return uri.authority == MediaStore.AUTHORITY &&
      (lower.contains("/images/") || lower.contains("/video/") || lower.contains("/audio/"))
  }

  suspend fun deleteDirectBatch(filesBatch: List<CleanableFile>): BatchDeleteOutcome =
    withContext(Dispatchers.IO) {
      val safeBatch = filesBatch.filterNot { isProtectedChatOrBackup(it.name, it.folderPath) }
      val deletedIds = java.util.Collections.synchronizedSet(mutableSetOf<String>())
      val fallbackMedia = java.util.Collections.synchronizedList(mutableListOf<CleanableFile>())
      val deletedBytes = java.util.concurrent.atomic.AtomicLong(0L)
      val failedCount = java.util.concurrent.atomic.AtomicInteger(0)
      var firstRecoverableSender: IntentSender? = null
      val senderLock = Any()

      coroutineScope {
        safeBatch
          .chunked(16)
          .forEach { miniGroup ->
            miniGroup
              .map { item ->
                async {
                  if (item.contentUri != null) {
                    val uri = Uri.parse(item.contentUri)
                    if (DocumentsContract.isDocumentUri(context, uri)) {
                      val ok =
                        try {
                          DocumentsContract.deleteDocument(context.contentResolver, uri)
                        } catch (_: Throwable) {
                          false
                        }
                      if (ok) {
                        deletedIds.add(item.id)
                        deletedBytes.addAndGet(item.sizeBytes)
                      } else {
                        failedCount.incrementAndGet()
                      }
                    } else {
                      try {
                        val rows = context.contentResolver.delete(uri, null, null)
                        if (rows > 0) {
                          deletedIds.add(item.id)
                          deletedBytes.addAndGet(item.sizeBytes)
                        } else {
                          fallbackMedia.add(item)
                        }
                      } catch (sec: SecurityException) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && sec is RecoverableSecurityException) {
                          synchronized(senderLock) {
                            if (firstRecoverableSender == null) {
                              firstRecoverableSender = sec.userAction.actionIntent.intentSender
                            }
                          }
                          fallbackMedia.add(item)
                        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                          fallbackMedia.add(item)
                        } else {
                          failedCount.incrementAndGet()
                        }
                      } catch (_: Throwable) {
                        failedCount.incrementAndGet()
                      }
                    }
                  } else {
                    val ok =
                      try {
                        File(item.id).delete()
                      } catch (_: Throwable) {
                        false
                      }
                    if (ok) {
                      deletedIds.add(item.id)
                      deletedBytes.addAndGet(item.sizeBytes)
                    } else {
                      failedCount.incrementAndGet()
                    }
                  }
                }
              }
              .awaitAll()
          }
      }

      BatchDeleteOutcome(
        deletedIds = deletedIds.toSet(),
        deletedBytes = deletedBytes.get(),
        failedCount = failedCount.get(),
        fallbackMediaItems = fallbackMedia.toList(),
        firstRecoverableSender = firstRecoverableSender,
      )
    }

  fun createGroupedMediaDeleteRequest(files: List<CleanableFile>): GroupedMediaDeleteRequest {
    val safeFiles = files.filterNot { isProtectedChatOrBackup(it.name, it.folderPath) }
    if (safeFiles.isEmpty()) {
      return GroupedMediaDeleteRequest(null, emptyList(), emptyList())
    }
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
      return GroupedMediaDeleteRequest(
        intentSender = null,
        batchFiles = emptyList(),
        remainingFiles = emptyList(),
        errorMessage = "${safeFiles.size} archivo(s) protegidos por el sistema Android.",
      )
    }

    var chunkSize = safeFiles.size.coerceAtMost(500)
    while (chunkSize >= 1) {
      val batch = safeFiles.take(chunkSize)
      val uris = batch.mapNotNull { it.contentUri?.let(Uri::parse) }
      if (uris.isEmpty()) {
        return GroupedMediaDeleteRequest(null, emptyList(), safeFiles.drop(chunkSize))
      }
      try {
        val sender = MediaStore.createDeleteRequest(context.contentResolver, uris).intentSender
        return GroupedMediaDeleteRequest(
          intentSender = sender,
          batchFiles = batch,
          remainingFiles = safeFiles.drop(batch.size),
        )
      } catch (t: Throwable) {
        if (chunkSize == 1) {
          return GroupedMediaDeleteRequest(
            intentSender = null,
            batchFiles = emptyList(),
            remainingFiles = files.drop(1),
            errorMessage = "Android rechazó la solicitud agrupada: ${t.localizedMessage ?: t.javaClass.simpleName}",
          )
        }
        chunkSize = (chunkSize / 2).coerceAtLeast(1)
      }
    }
    return GroupedMediaDeleteRequest(null, emptyList(), emptyList())
  }

  data class DeleteResult(
    val deletedIds: Set<String>,
    val deletedBytes: Long,
    val failedCount: Int,
    val pendingIntentSender: IntentSender? = null,
    val pendingMediaIds: Set<String> = emptySet(),
    val errorMessage: String? = null,
  )

  suspend fun deleteFiles(filesToDelete: List<CleanableFile>): DeleteResult =
    withContext(Dispatchers.IO) {
      val outcome = deleteDirectBatch(filesToDelete)
      var pendingSender: IntentSender? = outcome.firstRecoverableSender
      var pendingIds: Set<String> = emptySet()
      var failedCount = outcome.failedCount
      if (outcome.fallbackMediaItems.isNotEmpty()) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
          val grouped = createGroupedMediaDeleteRequest(outcome.fallbackMediaItems)
          pendingSender = grouped.intentSender
          pendingIds = grouped.batchFiles.map { it.id }.toSet()
          if (pendingSender == null) {
            failedCount += outcome.fallbackMediaItems.size
          }
        } else if (pendingSender != null) {
          pendingIds = setOf(outcome.fallbackMediaItems.first().id)
        } else {
          failedCount += outcome.fallbackMediaItems.size
        }
      }

      DeleteResult(
        deletedIds = outcome.deletedIds,
        deletedBytes = outcome.deletedBytes,
        failedCount = failedCount,
        pendingIntentSender = pendingSender,
        pendingMediaIds = pendingIds,
        errorMessage =
          if (failedCount > 0 && pendingSender == null) {
            "$failedCount archivo(s) protegidos por el sistema Android no pudieron eliminarse."
          } else {
            null
          },
      )
    }

  private fun traverseDocumentTree(
    contentResolver: ContentResolver,
    treeUri: Uri,
    parentDocId: String,
    relativeFolder: String,
    depth: Int,
    treeAddedCounter: IntArray,
    maxTreeItems: Int,
    sink: MutableList<CleanableFile>,
  ) {
    if (depth > 6 || treeAddedCounter[0] >= maxTreeItems) return
    val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
    val projection =
      arrayOf(
        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        DocumentsContract.Document.COLUMN_MIME_TYPE,
        DocumentsContract.Document.COLUMN_SIZE,
        DocumentsContract.Document.COLUMN_LAST_MODIFIED,
      )

    var cursor: Cursor? = null
    try {
      cursor = contentResolver.query(childrenUri, projection, null, null, null)
      if (cursor == null) return
      val idCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
      val nameCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
      val mimeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
      val sizeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_SIZE)
      val modCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

      while (cursor.moveToNext() && treeAddedCounter[0] < maxTreeItems) {
        val docId = cursor.getString(idCol) ?: continue
        val name = cursor.getString(nameCol) ?: "Archivo"
        val rawMime = cursor.getString(mimeCol)
        val mime =
          if (rawMime.isNullOrBlank() || rawMime == "application/octet-stream") {
            guessMimeFromName(name)
          } else {
            rawMime
          }
        var size = if (!cursor.isNull(sizeCol)) cursor.getLong(sizeCol) else 0L
        val lastMod = if (!cursor.isNull(modCol)) cursor.getLong(modCol) else System.currentTimeMillis()

        if (rawMime == DocumentsContract.Document.MIME_TYPE_DIR) {
          val lowerDir = name.lowercase(Locale.ROOT)
          val isProtectedDir = lowerDir == "databases" || lowerDir == "backups"
          if (!name.startsWith(".") && !isProtectedDir) {
            traverseDocumentTree(
              contentResolver = contentResolver,
              treeUri = treeUri,
              parentDocId = docId,
              relativeFolder = "$relativeFolder/$name",
              depth = depth + 1,
              treeAddedCounter = treeAddedCounter,
              maxTreeItems = maxTreeItems,
              sink = sink,
            )
          }
        } else if (!isProtectedChatOrBackup(name, relativeFolder)) {
          val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
          if (size <= 0L) {
            size = queryUriLength(docUri)
          }
          if (size > 0L) {
            val category = classifyFile(name, mime, relativeFolder)
            val screenshot = isScreenshotFile(name, relativeFolder)
            sink.add(
              CleanableFile(
                id = docUri.toString(),
                name = name,
                folderPath = relativeFolder,
                sizeBytes = size,
                lastModifiedEpochMs = lastMod,
                category = category,
                mimeType = mime,
                contentUri = docUri.toString(),
                isScreenshot = screenshot,
                isWhatsAppMedia = isWhatsAppMediaPath(name, relativeFolder),
              )
            )
            treeAddedCounter[0]++
          }
        }
      }
    } catch (_: Throwable) {
      // Ignore inaccessible subfolders gracefully
    } finally {
      cursor?.close()
    }
  }

  private fun scanWhatsAppMediaDirectories(sink: MutableList<CleanableFile>) {
    try {
      @Suppress("DEPRECATION")
      val externalRoot = Environment.getExternalStorageDirectory() ?: return
      val candidates =
        listOf(
          File(externalRoot, "WhatsApp/Media") to "WhatsApp/Media",
          File(externalRoot, "Android/media/com.whatsapp/WhatsApp/Media") to "WhatsApp/Media",
          File(externalRoot, "WhatsApp Business/Media") to "WhatsApp Business/Media",
          File(externalRoot, "Android/media/com.whatsapp.w4b/WhatsApp Business/Media") to "WhatsApp Business/Media",
        )
      var collected = 0
      for ((mediaDir, baseLabel) in candidates) {
        if (!mediaDir.exists() || !mediaDir.isDirectory || !mediaDir.canRead()) continue
        mediaDir
          .walkTopDown()
          .onEnter { dir ->
            val lower = dir.name.lowercase(Locale.ROOT)
            lower != "databases" && lower != "backups" && !lower.startsWith(".trash")
          }
          .maxDepth(4)
          .filter { file ->
            file.isFile &&
              file.length() > 0L &&
              !file.name.equals(".nomedia", ignoreCase = true) &&
              !isProtectedChatOrBackup(file.name, file.parent ?: baseLabel)
          }
          .forEach { file ->
            if (collected >= 3000) return@forEach
            val rel =
              file.parentFile?.relativeToOrNull(mediaDir)?.path?.takeIf { it.isNotBlank() }?.let { "$baseLabel/$it" }
                ?: baseLabel
            val mime = guessMimeFromName(file.name)
            sink.add(
              CleanableFile(
                id = file.absolutePath,
                name = file.name,
                folderPath = rel,
                sizeBytes = file.length(),
                lastModifiedEpochMs = file.lastModified(),
                category = classifyFile(file.name, mime, rel),
                mimeType = mime,
                contentUri = null,
                isScreenshot = isScreenshotFile(file.name, rel),
                isWhatsAppMedia = true,
              )
            )
            collected++
          }
      }
    } catch (_: Throwable) {
      // Direct access to Android/media may require SAF on newer OS builds
    }
  }

  private fun scanAppAccessibleDirectories(sink: MutableList<CleanableFile>) {
    val roots = buildList {
      context.getExternalFilesDir(null)?.let { add(it to "App/Files") }
    }
    for ((dir, label) in roots) {
      if (!dir.exists() || !dir.isDirectory) continue
      dir.walkTopDown().maxDepth(4).filter { it.isFile && it.length() > 0L }.forEach { file ->
        val rel =
          file.parentFile?.relativeToOrNull(dir)?.path?.takeIf { it.isNotBlank() }?.let { "$label/$it" }
            ?: label
        val mime = guessMimeFromName(file.name)
        sink.add(
          CleanableFile(
            id = file.absolutePath,
            name = file.name,
            folderPath = rel,
            sizeBytes = file.length(),
            lastModifiedEpochMs = file.lastModified(),
            category = classifyFile(file.name, mime, rel),
            mimeType = mime,
            contentUri = null,
            isScreenshot = isScreenshotFile(file.name, rel),
          )
        )
      }
    }
  }

  private fun scanMediaStoreCollection(
    uri: Uri,
    forcedCategory: FileCategory?,
    defaultFolder: String,
    sourceLabel: String,
    maxItems: Int,
    sink: MutableList<CleanableFile>,
    errors: MutableList<String>,
  ): CollectionQueryStats {
    val relativeCol =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) MediaStore.MediaColumns.RELATIVE_PATH
      else MediaStore.MediaColumns.DATA

    val projection =
      buildList {
        add(MediaStore.MediaColumns._ID)
        add(MediaStore.MediaColumns.DISPLAY_NAME)
        add(MediaStore.MediaColumns.MIME_TYPE)
        add(MediaStore.MediaColumns.SIZE)
        add(MediaStore.MediaColumns.DATE_MODIFIED)
        add(relativeCol)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
          add(MediaStore.MediaColumns.IS_TRASHED)
        }
      }.toTypedArray()

    var cursor: Cursor? = null
    var rawRows = 0
    var addedCount = 0
    return try {
      cursor =
        context.contentResolver.query(
          uri,
          projection,
          null,
          null,
          "${MediaStore.MediaColumns.SIZE} DESC",
        )
      if (cursor == null) {
        return CollectionQueryStats(cursorNull = true)
      }
      val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
      val nameCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
      val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)
      val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
      val dateCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED)
      val relCol = cursor.getColumnIndex(relativeCol)
      val trashedCol =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
          cursor.getColumnIndex(MediaStore.MediaColumns.IS_TRASHED)
        } else {
          -1
        }

      while (cursor.moveToNext() && addedCount < maxItems) {
        if (trashedCol >= 0 && cursor.getInt(trashedCol) == 1) continue
        rawRows++
        val mediaId = cursor.getLong(idCol)
        val rawName = cursor.getString(nameCol)
        val itemUri = ContentUris.withAppendedId(uri, mediaId)
        val rawFolder = if (relCol >= 0) cursor.getString(relCol) else null
        val name =
          rawName?.takeIf { it.isNotBlank() }
            ?: rawFolder?.let { File(it).name }?.takeIf { it.isNotBlank() }
            ?: "archivo_$mediaId"
        val mime = cursor.getString(mimeCol) ?: guessMimeFromName(name)
        var size = if (!cursor.isNull(sizeCol)) cursor.getLong(sizeCol) else 0L
        if (size <= 0L) {
          size = queryUriLength(itemUri)
        }
        if (size <= 0L) continue
        val dateSec = cursor.getLong(dateCol)
        val modifiedMs = if (dateSec > 0L) dateSec * 1000L else System.currentTimeMillis()
        val folderPath =
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            rawFolder?.trimEnd('/')?.ifBlank { defaultFolder } ?: defaultFolder
          } else {
            rawFolder?.let { File(it).parentFile?.name } ?: defaultFolder
          }
        if (isProtectedChatOrBackup(name, folderPath)) continue
        val category = forcedCategory ?: classifyFile(name, mime, folderPath)
        sink.add(
          CleanableFile(
            id = itemUri.toString(),
            name = name,
            folderPath = folderPath,
            sizeBytes = size,
            lastModifiedEpochMs = modifiedMs,
            category = category,
            mimeType = mime,
            contentUri = itemUri.toString(),
            isScreenshot = isScreenshotFile(name, folderPath),
            isWhatsAppMedia = isWhatsAppMediaPath(name, folderPath),
          )
        )
        addedCount++
      }
      CollectionQueryStats(rawRows = rawRows, addedCount = addedCount)
    } catch (t: Throwable) {
      val errMsg = "${t.javaClass.simpleName}: ${t.localizedMessage ?: "error de lectura"}"
      errors.add("$sourceLabel: $errMsg")
      CollectionQueryStats(rawRows = rawRows, addedCount = addedCount, error = errMsg)
    } finally {
      cursor?.close()
    }
  }

  private fun queryUriLength(uri: Uri): Long {
    return try {
      context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
        afd.length.takeIf { it > 0L } ?: 0L
      } ?: 0L
    } catch (_: Throwable) {
      0L
    }
  }

  private fun scanMediaStoreFilesDocs(
    sink: MutableList<CleanableFile>,
    errors: MutableList<String>,
  ): CollectionQueryStats {
    val filesUri = MediaStore.Files.getContentUri("external")
    val relativeCol =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) MediaStore.MediaColumns.RELATIVE_PATH
      else MediaStore.MediaColumns.DATA

    val projection =
      arrayOf(
        MediaStore.MediaColumns._ID,
        MediaStore.MediaColumns.DISPLAY_NAME,
        MediaStore.MediaColumns.MIME_TYPE,
        MediaStore.MediaColumns.SIZE,
        MediaStore.MediaColumns.DATE_MODIFIED,
        relativeCol,
      )

    val selection =
      "${MediaStore.Files.FileColumns.MEDIA_TYPE} NOT IN (${MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE}, ${MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO})"

    var cursor: Cursor? = null
    var rawRows = 0
    var addedCount = 0
    return try {
      cursor =
        try {
          context.contentResolver.query(
            filesUri,
            projection,
            selection,
            null,
            "${MediaStore.MediaColumns.SIZE} DESC",
          )
        } catch (_: Throwable) {
          context.contentResolver.query(
            filesUri,
            projection,
            null,
            null,
            "${MediaStore.MediaColumns.SIZE} DESC",
          )
        }
      if (cursor == null) return CollectionQueryStats(cursorNull = true)
      val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
      val nameCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
      val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)
      val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
      val dateCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED)
      val relCol = cursor.getColumnIndex(relativeCol)

      while (cursor.moveToNext() && addedCount < 3000) {
        rawRows++
        val mediaId = cursor.getLong(idCol)
        val rawName = cursor.getString(nameCol)
        val itemUri = ContentUris.withAppendedId(filesUri, mediaId)
        val rawFolder = if (relCol >= 0) cursor.getString(relCol) else null
        val name =
          rawName?.takeIf { it.isNotBlank() }
            ?: rawFolder?.let { File(it).name }?.takeIf { it.isNotBlank() }
            ?: "archivo_$mediaId"
        val mime = cursor.getString(mimeCol) ?: guessMimeFromName(name)
        var size = if (!cursor.isNull(sizeCol)) cursor.getLong(sizeCol) else 0L
        if (size <= 0L) {
          size = queryUriLength(itemUri)
        }
        if (size <= 0L) continue
        val dateSec = cursor.getLong(dateCol)
        val modifiedMs = if (dateSec > 0L) dateSec * 1000L else System.currentTimeMillis()
        val folderPath =
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            rawFolder?.trimEnd('/')?.ifBlank { "Documents" } ?: "Documents"
          } else {
            rawFolder?.let { File(it).parentFile?.name } ?: "Documents"
          }
        if (isProtectedChatOrBackup(name, folderPath)) continue
        sink.add(
          CleanableFile(
            id = itemUri.toString(),
            name = name,
            folderPath = folderPath,
            sizeBytes = size,
            lastModifiedEpochMs = modifiedMs,
            category = classifyFile(name, mime, folderPath),
            mimeType = mime,
            contentUri = itemUri.toString(),
            isScreenshot = isScreenshotFile(name, folderPath),
            isWhatsAppMedia = isWhatsAppMediaPath(name, folderPath),
          )
        )
        addedCount++
      }
      CollectionQueryStats(rawRows = rawRows, addedCount = addedCount)
    } catch (t: Throwable) {
      val errMsg = "${t.javaClass.simpleName}: ${t.localizedMessage ?: "error de lectura"}"
      errors.add("Documentos: $errMsg")
      CollectionQueryStats(rawRows = rawRows, addedCount = addedCount, error = errMsg)
    } finally {
      cursor?.close()
    }
  }

  private fun scanPublicDirectory(
    publicDirType: String,
    label: String,
    sink: MutableList<CleanableFile>,
  ) {
    try {
      @Suppress("DEPRECATION")
      val dir = Environment.getExternalStoragePublicDirectory(publicDirType)
      if (dir == null || !dir.exists() || !dir.isDirectory || !dir.canRead()) return
      dir.walkTopDown().maxDepth(4).filter { it.isFile && it.length() > 0L }.take(600).forEach { file ->
        val rel =
          file.parentFile?.relativeToOrNull(dir)?.path?.takeIf { it.isNotBlank() }?.let { "$label/$it" }
            ?: label
        val mime = guessMimeFromName(file.name)
        sink.add(
          CleanableFile(
            id = file.absolutePath,
            name = file.name,
            folderPath = rel,
            sizeBytes = file.length(),
            lastModifiedEpochMs = file.lastModified(),
            category = classifyFile(file.name, mime, rel),
            mimeType = mime,
            contentUri = null,
            isScreenshot = isScreenshotFile(file.name, rel),
          )
        )
      }
    } catch (_: Throwable) {
      // Public directory read may be restricted on scoped storage
    }
  }

  fun recalculateBreakdown(files: List<CleanableFile>, useCachedCapacity: Boolean = true): StorageBreakdown {
    val capacity =
      if (useCachedCapacity) {
        lastKnownCapacity ?: cacheCapacity(readRealDeviceCapacity())
      } else {
        cacheCapacity(readRealDeviceCapacity())
      }
    return buildBreakdown(capacity, files)
  }

  private fun buildBreakdown(
    capacity: DeviceCapacity,
    files: List<CleanableFile>,
  ): StorageBreakdown {
    var videos = 0L
    var images = 0L
    var docs = 0L
    var scannedOther = 0L
    var totalScannedBytes = 0L
    var videosCount = 0
    var imagesCount = 0
    var documentsCount = 0
    var otherCount = 0
    var whatsAppBytes = 0L
    var whatsAppCount = 0

    for (file in files) {
      totalScannedBytes += file.sizeBytes
      if (file.isWhatsAppMedia) {
        whatsAppBytes += file.sizeBytes
        whatsAppCount++
      }
      when (file.category) {
        FileCategory.VIDEO -> {
          videos += file.sizeBytes
          videosCount++
        }
        FileCategory.IMAGE -> {
          images += file.sizeBytes
          imagesCount++
        }
        FileCategory.DOCUMENT_ARCHIVE -> {
          docs += file.sizeBytes
          documentsCount++
        }
        FileCategory.OTHER -> {
          scannedOther += file.sizeBytes
          otherCount++
        }
      }
    }

    val accountedScanned = videos + images + docs + scannedOther
    val systemAndApps = (capacity.usedBytes - accountedScanned).coerceAtLeast(0L)

    return StorageBreakdown(
      totalBytes = capacity.totalBytes,
      usedBytes = capacity.usedBytes,
      freeBytes = capacity.freeBytes,
      videosBytes = videos,
      imagesBytes = images,
      documentsBytes = docs,
      otherBytes = scannedOther,
      systemAndAppsBytes = systemAndApps,
      scannedFilesCount = files.size,
      scannedFilesBytes = totalScannedBytes,
      videosCount = videosCount,
      imagesCount = imagesCount,
      documentsCount = documentsCount,
      otherCount = otherCount,
      whatsAppBytes = whatsAppBytes,
      whatsAppCount = whatsAppCount,
    )
  }

  private fun annotateDuplicates(files: List<CleanableFile>): List<CleanableFile> {
    // Group by exact sizeBytes (>100KB) + normalized base filename + extension
    val groups =
      files
        .filter { it.sizeBytes > 100L * 1024L }
        .groupBy { file ->
          val ext = file.name.substringAfterLast('.', "").lowercase(Locale.ROOT)
          val stem = normalizeDuplicateStem(file.name.substringBeforeLast('.'))
          "${file.sizeBytes}::$ext::$stem"
        }
        .filterValues { it.size >= 2 }

    val duplicateMeta = mutableMapOf<String, Pair<String, Boolean>>()
    for ((key, groupFiles) in groups) {
      val sorted = groupFiles.sortedBy { it.lastModifiedEpochMs }
      sorted.forEachIndexed { index, cleanableFile ->
        // Oldest is likely the original; newer copies are marked as suggested copies
        duplicateMeta[cleanableFile.id] = key to (index > 0)
      }
    }

    return files.map { file ->
      val meta = duplicateMeta[file.id]
      if (meta != null) {
        file.copy(duplicateGroupKey = meta.first, isSuggestedCopy = meta.second)
      } else {
        file.copy(duplicateGroupKey = null, isSuggestedCopy = false)
      }
    }
  }

  private fun normalizeDuplicateStem(rawStem: String): String {
    return rawStem
      .lowercase(Locale.ROOT)
      .replace(Regex("""\s*\(\d+\)$"""), "")
      .replace(Regex("""[-_\s]*(copy|copia|duplicado|edited|\d{1})$"""), "")
      .trim()
  }

  private fun extractFolderDisplayName(uri: Uri): String {
    return try {
      val docId = DocumentsContract.getTreeDocumentId(uri)
      val afterColon = docId.substringAfter(':', docId)
      afterColon.ifBlank { "Carpeta" }
    } catch (_: Throwable) {
      uri.lastPathSegment?.substringAfter(':') ?: "Carpeta"
    }
  }

  private fun classifyFile(
    name: String,
    mime: String,
    folderPath: String,
    existingCategory: FileCategory? = null,
  ): FileCategory {
    val lower = name.lowercase(Locale.ROOT)
    val lowerMime = mime.lowercase(Locale.ROOT)
    val lowerFolder = folderPath.lowercase(Locale.ROOT)
    val isDocOrDownloadPath =
      lowerFolder.contains("download") ||
        lowerFolder.contains("descargas") ||
        lowerFolder.contains("document") ||
        lowerFolder.contains("documentos")

    return when {
      lowerMime.startsWith("video/") ||
        lower.endsWith(".mp4") ||
        lower.endsWith(".mkv") ||
        lower.endsWith(".mov") ||
        lower.endsWith(".avi") ||
        lower.endsWith(".webm") ||
        lower.endsWith(".3gp") ||
        lower.endsWith(".m4v") -> FileCategory.VIDEO
      lowerMime.startsWith("image/") ||
        lower.endsWith(".jpg") ||
        lower.endsWith(".jpeg") ||
        lower.endsWith(".png") ||
        lower.endsWith(".webp") ||
        lower.endsWith(".heic") ||
        lower.endsWith(".heif") ||
        lower.endsWith(".gif") -> FileCategory.IMAGE
      lower.endsWith(".apk") ||
        lower.endsWith(".xapk") ||
        lower.endsWith(".apkm") ||
        lower.endsWith(".aab") ||
        lower.endsWith(".zip") ||
        lower.endsWith(".rar") ||
        lower.endsWith(".7z") ||
        lower.endsWith(".tar") ||
        lower.endsWith(".gz") ||
        lower.endsWith(".pdf") ||
        lower.endsWith(".doc") ||
        lower.endsWith(".docx") ||
        lower.endsWith(".xls") ||
        lower.endsWith(".xlsx") ||
        lower.endsWith(".ppt") ||
        lower.endsWith(".pptx") ||
        lower.endsWith(".txt") ||
        lower.endsWith(".csv") ||
        lower.endsWith(".json") ||
        lower.endsWith(".epub") ||
        lower.endsWith(".iso") ||
        lower.endsWith(".bin") ||
        lowerMime.contains("pdf") ||
        lowerMime.contains("zip") ||
        lowerMime.contains("rar") ||
        lowerMime.contains("7z") ||
        lowerMime.contains("android.package-archive") ||
        lowerMime.contains("msword") ||
        lowerMime.contains("officedocument") ||
        lowerMime.startsWith("text/") ||
        isDocOrDownloadPath -> FileCategory.DOCUMENT_ARCHIVE
      existingCategory == FileCategory.VIDEO -> FileCategory.VIDEO
      existingCategory == FileCategory.IMAGE -> FileCategory.IMAGE
      else -> FileCategory.OTHER
    }
  }

  private fun isScreenshotFile(name: String, folderPath: String): Boolean {
    val n = name.lowercase(Locale.ROOT)
    val f = folderPath.lowercase(Locale.ROOT)
    return n.contains("screenshot") ||
      n.contains("captura") ||
      f.contains("screenshot") ||
      f.contains("capturas")
  }

  private fun isProtectedChatOrBackup(name: String, folderPath: String): Boolean {
    val n = name.lowercase(Locale.ROOT)
    val f = folderPath.lowercase(Locale.ROOT)
    val inChatBackupDir =
      f.contains("/databases") ||
        f.endsWith("databases") ||
        f.contains("/backups") ||
        f.endsWith("backups")
    val isBackupFile =
      n.contains("msgstore") ||
        n == "wa.db" ||
        n.contains("axolotl") ||
        n.contains("chatsettings") ||
        n.endsWith(".crypt") ||
        n.contains(".crypt1") ||
        n.endsWith(".db") ||
        n.endsWith(".db-wal") ||
        n.endsWith(".db-shm")
    return inChatBackupDir || isBackupFile
  }

  private fun isWhatsAppMediaPath(name: String, folderPath: String): Boolean {
    if (isProtectedChatOrBackup(name, folderPath)) return false
    val n = name.lowercase(Locale.ROOT)
    val f = folderPath.lowercase(Locale.ROOT)
    return f.contains("whatsapp") ||
      n.startsWith("img-") && n.contains("-wa") ||
      n.startsWith("vid-") && n.contains("-wa") ||
      n.startsWith("aud-") && n.contains("-wa") ||
      n.startsWith("ptt-") && n.contains("-wa") ||
      n.startsWith("doc-") && n.contains("-wa")
  }

  private fun guessMimeFromName(name: String): String {
    val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
    return when (ext) {
      "mp4", "mkv", "mov", "webm", "avi", "3gp" -> "video/$ext"
      "jpg", "jpeg" -> "image/jpeg"
      "png" -> "image/png"
      "webp" -> "image/webp"
      "heic", "heif" -> "image/$ext"
      "gif" -> "image/gif"
      "pdf" -> "application/pdf"
      "zip" -> "application/zip"
      "rar" -> "application/vnd.rar"
      "7z" -> "application/x-7z-compressed"
      "apk", "xapk", "apkm" -> "application/vnd.android.package-archive"
      "doc" -> "application/msword"
      "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
      "xls" -> "application/vnd.ms-excel"
      "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
      "ppt" -> "application/vnd.ms-powerpoint"
      "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
      "txt", "csv", "json" -> "text/plain"
      else -> "application/octet-stream"
    }
  }

  companion object {
    private const val KB = 1024L
    private const val MB = 1024L * 1024L
    private const val GB = 1024L * 1024L * 1024L

    fun formatBytes(bytes: Long): String {
      if (bytes <= 0L) return "0 MB"
      val df = DecimalFormat("#,##0.00")
      return when {
        bytes >= GB -> "${df.format(bytes.toDouble() / GB)} GB"
        bytes >= MB -> "${DecimalFormat("#,##0.0").format(bytes.toDouble() / MB)} MB"
        else -> "${(bytes / KB).coerceAtLeast(1)} KB"
      }
    }

    fun formatDate(epochMs: Long): String {
      return SimpleDateFormat("dd MMM yyyy", Locale("es", "ES")).format(Date(epochMs))
    }

    fun filterQuickCleanBucket(files: List<CleanableFile>, bucket: QuickCleanBucket): List<CleanableFile> {
      val now = System.currentTimeMillis()
      val thirtyDaysMs = 30L * 24L * 3600L * 1000L
      return when (bucket) {
        QuickCleanBucket.OLD_SCREENSHOTS ->
          files
            .filter { it.isScreenshot && (now - it.lastModifiedEpochMs) > thirtyDaysMs }
            .sortedByDescending { it.sizeBytes }
        QuickCleanBucket.DOWNLOADS_CLUTTER ->
          files
            .filter { file ->
              val lowerFolder = file.folderPath.lowercase(Locale.ROOT)
              val inDownloadsOrDocs =
                lowerFolder.contains("download") ||
                  lowerFolder.contains("descargas") ||
                  lowerFolder.contains("document") ||
                  lowerFolder.contains("documentos")
              file.category == FileCategory.DOCUMENT_ARCHIVE || inDownloadsOrDocs
            }
            .sortedByDescending { it.sizeBytes }
        QuickCleanBucket.POSSIBLE_DUPLICATES ->
          files
            .filter { it.duplicateGroupKey != null }
            .sortedWith(compareBy<CleanableFile> { it.duplicateGroupKey }.thenBy { it.lastModifiedEpochMs })
        QuickCleanBucket.WHATSAPP_MEDIA ->
          files
            .filter { it.isWhatsAppMedia }
            .sortedByDescending { it.sizeBytes }
      }
    }

    suspend fun loadThumbnail(context: Context, contentUri: String?, mimeType: String): ImageBitmap? =
      withContext(Dispatchers.IO) {
        if (contentUri.isNullOrBlank()) return@withContext null
        val uri = Uri.parse(contentUri)
        try {
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return@withContext context.contentResolver
              .loadThumbnail(uri, Size(144, 144), null)
              .asImageBitmap()
          }
          if (mimeType.startsWith("image/")) {
            context.contentResolver.openInputStream(uri)?.use { stream ->
              val options = BitmapFactory.Options().apply { inSampleSize = 4 }
              return@withContext BitmapFactory.decodeStream(stream, null, options)?.asImageBitmap()
            }
          }
          if (mimeType.startsWith("video/")) {
            val retriever = MediaMetadataRetriever()
            try {
              retriever.setDataSource(context, uri)
              return@withContext retriever.getFrameAtTime(0)?.asImageBitmap()
            } finally {
              retriever.release()
            }
          }
          null
        } catch (_: Throwable) {
          null
        }
      }
  }
}
