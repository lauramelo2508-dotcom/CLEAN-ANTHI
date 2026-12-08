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
import kotlinx.coroutines.withContext

class StorageRepository(private val context: Context) {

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
    )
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
    val warningOrError: String? = null,
  )

  suspend fun scanRealStorage(): ScanResult =
    withContext(Dispatchers.IO) {
      val capacity = readRealDeviceCapacity()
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
          maxItems = 5000,
          sink = scannedFiles,
          errors = scanErrors,
        )
      scanMediaStoreCollection(
        uri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
        forcedCategory = FileCategory.OTHER,
        defaultFolder = "Music",
        sourceLabel = "Audio",
        maxItems = 2000,
        sink = scannedFiles,
        errors = scanErrors,
      )
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        scanMediaStoreCollection(
          uri = MediaStore.Downloads.EXTERNAL_CONTENT_URI,
          forcedCategory = FileCategory.DOCUMENT_ARCHIVE,
          defaultFolder = "Download",
          sourceLabel = "Descargas",
          maxItems = 2000,
          sink = scannedFiles,
          errors = scanErrors,
        )
      }
      scanMediaStoreFilesDocs(scannedFiles, scanErrors)

      // 2. Scan public Download, Pictures & Documents directories when directly readable
      scanPublicDirectory(Environment.DIRECTORY_DOWNLOADS, "Download", scannedFiles)
      scanPublicDirectory(Environment.DIRECTORY_DOCUMENTS, "Documents", scannedFiles)
      scanPublicDirectory(Environment.DIRECTORY_PICTURES, "Pictures", scannedFiles)
      scanPublicDirectory(Environment.DIRECTORY_DCIM, "DCIM", scannedFiles)

      // 3. Scan all SAF folders explicitly authorized by the user
      val persistedTrees = context.contentResolver.persistedUriPermissions.filter { it.isReadPermission }
      for (permission in persistedTrees) {
        val rootDocId = DocumentsContract.getTreeDocumentId(permission.uri)
        val rootName = extractFolderDisplayName(permission.uri)
        traverseDocumentTree(
          contentResolver = context.contentResolver,
          treeUri = permission.uri,
          parentDocId = rootDocId,
          relativeFolder = rootName,
          depth = 0,
          sink = scannedFiles,
        )
      }

      // 4. Also scan app-accessible external media/files directories if any exist
      scanAppAccessibleDirectories(scannedFiles)

      val deduplicated =
        scannedFiles.distinctBy { "${it.name.lowercase(Locale.ROOT)}::${it.sizeBytes}::${it.folderPath.lowercase(Locale.ROOT)}" }
      val annotatedFiles = annotateDuplicates(deduplicated)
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
        warningOrError = diagnostic,
      )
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

      val deletedIds = mutableSetOf<String>()
      var deletedBytes = 0L
      var failedCount = 0
      val mediaUrisNeedingSystemConsent = mutableListOf<Pair<String, Uri>>()
      var firstRecoverableSender: IntentSender? = null

      for (item in filesToDelete) {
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
              deletedBytes += item.sizeBytes
            } else {
              failedCount++
            }
          } else {
            try {
              val rows = context.contentResolver.delete(uri, null, null)
              if (rows > 0) {
                deletedIds.add(item.id)
                deletedBytes += item.sizeBytes
              } else {
                mediaUrisNeedingSystemConsent.add(item.id to uri)
              }
            } catch (sec: SecurityException) {
              if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && sec is RecoverableSecurityException) {
                if (firstRecoverableSender == null) {
                  firstRecoverableSender = sec.userAction.actionIntent.intentSender
                }
                mediaUrisNeedingSystemConsent.add(item.id to uri)
              } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                mediaUrisNeedingSystemConsent.add(item.id to uri)
              } else {
                failedCount++
              }
            } catch (_: Throwable) {
              failedCount++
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
            deletedBytes += item.sizeBytes
          } else {
            failedCount++
          }
        }
      }

      var pendingSender: IntentSender? = firstRecoverableSender
      var pendingIds: Set<String> = emptySet()
      if (mediaUrisNeedingSystemConsent.isNotEmpty()) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
          try {
            val uris = mediaUrisNeedingSystemConsent.map { it.second }
            pendingSender = MediaStore.createDeleteRequest(context.contentResolver, uris).intentSender
            pendingIds = mediaUrisNeedingSystemConsent.map { it.first }.toSet()
          } catch (_: Throwable) {
            failedCount += mediaUrisNeedingSystemConsent.size
          }
        } else if (pendingSender != null) {
          pendingIds = setOf(mediaUrisNeedingSystemConsent.first().first)
        } else {
          failedCount += mediaUrisNeedingSystemConsent.size
        }
      }

      DeleteResult(
        deletedIds = deletedIds,
        deletedBytes = deletedBytes,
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
    sink: MutableList<CleanableFile>,
  ) {
    if (depth > 5 || sink.size >= 1500) return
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

      while (cursor.moveToNext() && sink.size < 1500) {
        val docId = cursor.getString(idCol) ?: continue
        val name = cursor.getString(nameCol) ?: "Archivo"
        val mime = cursor.getString(mimeCol) ?: "application/octet-stream"
        val size = if (!cursor.isNull(sizeCol)) cursor.getLong(sizeCol) else 0L
        val lastMod = if (!cursor.isNull(modCol)) cursor.getLong(modCol) else System.currentTimeMillis()

        if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
          if (!name.startsWith(".")) {
            traverseDocumentTree(
              contentResolver = contentResolver,
              treeUri = treeUri,
              parentDocId = docId,
              relativeFolder = "$relativeFolder/$name",
              depth = depth + 1,
              sink = sink,
            )
          }
        } else if (size > 0L) {
          val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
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
            )
          )
        }
      }
    } catch (_: Throwable) {
      // Ignore inaccessible subfolders gracefully
    } finally {
      cursor?.close()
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
      arrayOf(
        MediaStore.MediaColumns._ID,
        MediaStore.MediaColumns.DISPLAY_NAME,
        MediaStore.MediaColumns.MIME_TYPE,
        MediaStore.MediaColumns.SIZE,
        MediaStore.MediaColumns.DATE_MODIFIED,
        relativeCol,
      )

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

      while (cursor.moveToNext() && addedCount < maxItems) {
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
  ) {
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
      "${MediaStore.Files.FileColumns.MEDIA_TYPE} = ${MediaStore.Files.FileColumns.MEDIA_TYPE_NONE} OR ${MediaStore.Files.FileColumns.MEDIA_TYPE} = ${MediaStore.Files.FileColumns.MEDIA_TYPE_DOCUMENT}"

    var cursor: Cursor? = null
    var addedCount = 0
    try {
      cursor =
        context.contentResolver.query(
          filesUri,
          projection,
          selection,
          null,
          "${MediaStore.MediaColumns.SIZE} DESC",
        )
      if (cursor == null) return
      val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
      val nameCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
      val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)
      val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
      val dateCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED)
      val relCol = cursor.getColumnIndex(relativeCol)

      while (cursor.moveToNext() && addedCount < 2500) {
        val mediaId = cursor.getLong(idCol)
        val name = cursor.getString(nameCol) ?: continue
        val mime = cursor.getString(mimeCol) ?: guessMimeFromName(name)
        val itemUri = ContentUris.withAppendedId(filesUri, mediaId)
        var size = if (!cursor.isNull(sizeCol)) cursor.getLong(sizeCol) else 0L
        if (size <= 0L) {
          size = queryUriLength(itemUri)
        }
        if (size <= 0L) continue
        val dateSec = cursor.getLong(dateCol)
        val modifiedMs = if (dateSec > 0L) dateSec * 1000L else System.currentTimeMillis()
        val rawFolder = if (relCol >= 0) cursor.getString(relCol) else null
        val folderPath =
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            rawFolder?.trimEnd('/')?.ifBlank { "Documents" } ?: "Documents"
          } else {
            rawFolder?.let { File(it).parentFile?.name } ?: "Documents"
          }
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
          )
        )
        addedCount++
      }
    } catch (t: Throwable) {
      errors.add("Documentos: ${t.javaClass.simpleName}: ${t.localizedMessage ?: "error de lectura"}")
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

    for (file in files) {
      totalScannedBytes += file.sizeBytes
      when (file.category) {
        FileCategory.VIDEO -> {
          videos += file.sizeBytes
          videosCount++
        }
        FileCategory.IMAGE -> {
          images += file.sizeBytes
          imagesCount++
        }
        FileCategory.DOCUMENT_ARCHIVE -> docs += file.sizeBytes
        FileCategory.OTHER -> scannedOther += file.sizeBytes
      }
    }

    val accounted = videos + images + docs
    val remainderOther = (capacity.usedBytes - accounted).coerceAtLeast(scannedOther)

    return StorageBreakdown(
      totalBytes = capacity.totalBytes,
      usedBytes = capacity.usedBytes,
      freeBytes = capacity.freeBytes,
      videosBytes = videos,
      imagesBytes = images,
      documentsBytes = docs,
      otherBytes = remainderOther,
      scannedFilesCount = files.size,
      scannedFilesBytes = totalScannedBytes,
      videosCount = videosCount,
      imagesCount = imagesCount,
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

  private fun classifyFile(name: String, mime: String, folderPath: String): FileCategory {
    val lower = name.lowercase(Locale.ROOT)
    val lowerMime = mime.lowercase(Locale.ROOT)
    return when {
      lowerMime.startsWith("video/") ||
        lower.endsWith(".mp4") ||
        lower.endsWith(".mkv") ||
        lower.endsWith(".mov") ||
        lower.endsWith(".avi") ||
        lower.endsWith(".webm") -> FileCategory.VIDEO
      lowerMime.startsWith("image/") ||
        lower.endsWith(".jpg") ||
        lower.endsWith(".jpeg") ||
        lower.endsWith(".png") ||
        lower.endsWith(".webp") ||
        lower.endsWith(".heic") -> FileCategory.IMAGE
      lower.endsWith(".apk") ||
        lower.endsWith(".zip") ||
        lower.endsWith(".rar") ||
        lower.endsWith(".7z") ||
        lower.endsWith(".pdf") ||
        lower.endsWith(".docx") ||
        lower.endsWith(".xlsx") ||
        lower.endsWith(".pptx") ||
        lowerMime.contains("pdf") ||
        lowerMime.contains("zip") ||
        lowerMime.contains("android.package-archive") ||
        folderPath.contains("Download", ignoreCase = true) -> FileCategory.DOCUMENT_ARCHIVE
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

  private fun guessMimeFromName(name: String): String {
    val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
    return when (ext) {
      "mp4", "mkv", "mov" -> "video/$ext"
      "jpg", "jpeg" -> "image/jpeg"
      "png" -> "image/png"
      "webp" -> "image/webp"
      "pdf" -> "application/pdf"
      "zip" -> "application/zip"
      "apk" -> "application/vnd.android.package-archive"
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
      val fourteenDaysMs = 14L * 24L * 3600L * 1000L
      return when (bucket) {
        QuickCleanBucket.OLD_SCREENSHOTS ->
          files
            .filter { it.isScreenshot && (now - it.lastModifiedEpochMs) > thirtyDaysMs }
            .sortedByDescending { it.sizeBytes }
        QuickCleanBucket.DOWNLOADS_CLUTTER ->
          files
            .filter { file ->
              val inDownloads = file.folderPath.contains("Download", ignoreCase = true)
              val lower = file.name.lowercase(Locale.ROOT)
              val isClutterExt =
                lower.endsWith(".apk") ||
                  lower.endsWith(".zip") ||
                  lower.endsWith(".rar") ||
                  lower.endsWith(".7z") ||
                  (lower.endsWith(".pdf") && (now - file.lastModifiedEpochMs) > fourteenDaysMs)
              inDownloads && (isClutterExt || (now - file.lastModifiedEpochMs) > fourteenDaysMs)
            }
            .sortedByDescending { it.sizeBytes }
        QuickCleanBucket.POSSIBLE_DUPLICATES ->
          files
            .filter { it.duplicateGroupKey != null }
            .sortedWith(compareBy<CleanableFile> { it.duplicateGroupKey }.thenBy { it.lastModifiedEpochMs })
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
