package com.example.model

import androidx.compose.runtime.Immutable

enum class AppTab {
  HOME,
  HEAVY_FILES,
  QUICK_CLEAN,
}

enum class FileCategory(val label: String) {
  VIDEO("Videos"),
  IMAGE("Imágenes / Capturas"),
  DOCUMENT_ARCHIVE("Descargas / Documentos"),
  OTHER("Otros archivos"),
}

enum class SizeFilter(val label: String, val minBytes: Long) {
  ALL_ANY("Todos", 0L),
  ALL_10MB(">10 MB", 10L * 1024L * 1024L),
  OVER_50MB(">50 MB", 50L * 1024L * 1024L),
  OVER_100MB(">100 MB", 100L * 1024L * 1024L),
  OVER_500MB(">500 MB", 500L * 1024L * 1024L),
}

enum class TypeFilter(val label: String) {
  ALL("Todos"),
  VIDEOS("Videos"),
  IMAGES("Imágenes"),
  DOCS_APK_ZIP("Documentos / APKs / ZIP"),
}

enum class QuickCleanBucket(
  val title: String,
  val subtitle: String,
  val emptyMessage: String,
) {
  OLD_SCREENSHOTS(
    title = "Capturas de Pantalla Antiguas",
    subtitle = "Capturas con más de 30 días de antigüedad",
    emptyMessage = "No se encontraron capturas mayores a 30 días.",
  ),
  DOWNLOADS_CLUTTER(
    title = "Descargas, Documentos y APKs",
    subtitle = "Archivos en Descargas, Documentos, carpetas autorizadas, APKs, ZIPs y PDFs",
    emptyMessage = "No se detectaron descargas, documentos ni instaladores pendientes.",
  ),
  POSSIBLE_DUPLICATES(
    title = "Posibles Duplicados",
    subtitle = "Archivos con idéntico peso y nombre similar",
    emptyMessage = "No se detectaron archivos duplicados en las carpetas analizadas.",
  ),
  WHATSAPP_MEDIA(
    title = "Multimedia de WhatsApp",
    subtitle = "Fotos, videos, notas y documentos de WhatsApp Media (sin chats ni copias)",
    emptyMessage = "No se detectó multimedia de WhatsApp en rutas accesibles o carpetas autorizadas.",
  ),
}

@Immutable
data class CleanableFile(
  val id: String,
  val name: String,
  val folderPath: String,
  val sizeBytes: Long,
  val lastModifiedEpochMs: Long,
  val category: FileCategory,
  val mimeType: String,
  val contentUri: String? = null,
  val isScreenshot: Boolean = false,
  val isWhatsAppMedia: Boolean = false,
  val duplicateGroupKey: String? = null,
  val isSuggestedCopy: Boolean = false,
)

@Immutable
data class StorageBreakdown(
  val totalBytes: Long = 0L,
  val usedBytes: Long = 0L,
  val freeBytes: Long = 0L,
  val videosBytes: Long = 0L,
  val imagesBytes: Long = 0L,
  val documentsBytes: Long = 0L,
  val otherBytes: Long = 0L,
  val systemAndAppsBytes: Long = 0L,
  val scannedFilesCount: Int = 0,
  val scannedFilesBytes: Long = 0L,
  val videosCount: Int = 0,
  val imagesCount: Int = 0,
  val documentsCount: Int = 0,
  val otherCount: Int = 0,
  val whatsAppBytes: Long = 0L,
  val whatsAppCount: Int = 0,
) {
  val usedFraction: Float
    get() = if (totalBytes > 0L) (usedBytes.toDouble() / totalBytes.toDouble()).toFloat().coerceIn(0f, 1f) else 0f
}

@Immutable
data class ConnectedFolder(
  val uriString: String,
  val displayName: String,
)

@Immutable
data class CleanAnthiUiState(
  val currentTab: AppTab = AppTab.HOME,
  val breakdown: StorageBreakdown = StorageBreakdown(),
  val allFiles: List<CleanableFile> = emptyList(),
  val connectedFolders: List<ConnectedFolder> = emptyList(),
  val selectedFileIds: Set<String> = emptySet(),
  val sizeFilter: SizeFilter = SizeFilter.ALL_10MB,
  val typeFilter: TypeFilter = TypeFilter.ALL,
  val activeQuickCleanBucket: QuickCleanBucket? = null,
  val isScanning: Boolean = false,
  val scanProgress: Float = 0f,
  val lastScanTimeLabel: String = "Sin escanear aún",
  val pendingDeleteIds: Set<String> = emptySet(),
  val isDeleting: Boolean = false,
  val deleteProgress: Float = 0f,
  val deleteProcessedCount: Int = 0,
  val deleteTotalCount: Int = 0,
  val hasStoragePermission: Boolean = false,
  val hasAllStoragePermissions: Boolean = false,
  val permissionStatusLabel: String = "Verificando permisos…",
  val imagesQueryStatus: String = "Sin consulta de imágenes aún",
  val docsQueryStatus: String = "Sin consulta de documentos/descargas aún",
  val permissionDenied: Boolean = false,
  val permissionPermanentlyBlocked: Boolean = false,
  val lastErrorMessage: String? = null,
  val pendingMediaDeleteSender: android.content.IntentSender? = null,
  val statusMessage: String? = null,
)
