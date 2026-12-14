package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PermMedia
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.StorageRepository
import com.example.model.CleanAnthiUiState
import com.example.model.ConnectedFolder
import com.example.model.SizeFilter
import com.example.model.StorageBreakdown
import com.example.model.TypeFilter
import com.example.ui.theme.AnthiAmber
import com.example.ui.theme.AnthiBackground
import com.example.ui.theme.AnthiBorder
import com.example.ui.theme.AnthiCyan
import com.example.ui.theme.AnthiCyanDim
import com.example.ui.theme.AnthiEmerald
import com.example.ui.theme.AnthiEmeraldDim
import com.example.ui.theme.AnthiRed
import com.example.ui.theme.AnthiRedDim
import com.example.ui.theme.AnthiSky
import com.example.ui.theme.AnthiSkyDeep
import com.example.ui.theme.AnthiSkyDim
import com.example.ui.theme.AnthiSkyLight
import com.example.ui.theme.AnthiSurface
import com.example.ui.theme.AnthiSurfaceElevated
import com.example.ui.theme.AnthiTextMuted
import com.example.ui.theme.AnthiTextPrimary
import com.example.ui.theme.AnthiTextSecondary
import com.example.ui.theme.AnthiViolet
import com.example.ui.theme.JetBrainsMono
import kotlin.math.roundToInt

@Composable
fun HomeScreen(
  uiState: CleanAnthiUiState,
  onScanClick: () -> Unit,
  onRequestPermissionsClick: () -> Unit,
  onConnectFolderClick: () -> Unit,
  onDisconnectFolder: (String) -> Unit,
  onOpenHeavyCategory: (TypeFilter, SizeFilter) -> Unit,
  onOpenWhatsAppClean: () -> Unit,
  onOpenQuickClean: () -> Unit,
  onOpenPrivacyPolicy: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val breakdown = uiState.breakdown
  val heavyFiles = uiState.allFiles.filter { it.sizeBytes >= SizeFilter.ALL_10MB.minBytes }

  LazyColumn(
    modifier = modifier.fillMaxSize().background(AnthiBackground),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      StorageThermometerCard(
        breakdown = breakdown,
        lastScanLabel = uiState.lastScanTimeLabel,
        isScanning = uiState.isScanning,
        scanProgress = uiState.scanProgress,
      )
    }

    item {
      Button(
        onClick = onScanClick,
        enabled = !uiState.isScanning,
        colors =
          ButtonDefaults.buttonColors(
            containerColor = AnthiSkyDeep,
            contentColor = Color.White,
            disabledContainerColor = AnthiSkyDim,
            disabledContentColor = AnthiSkyLight,
          ),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().height(54.dp).testTag("scan_storage_button"),
      ) {
        Icon(
          imageVector = Icons.Filled.Radar,
          contentDescription = null,
          modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
          text =
            if (uiState.isScanning) stringResource(R.string.action_scanning)
            else stringResource(R.string.action_scan_real),
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        )
      }
    }

    item {
      PermissionAndScanStatusCard(
        uiState = uiState,
        onRequestPermissionsClick = onRequestPermissionsClick,
      )
    }

    item {
      CategoryBreakdownCard(
        breakdown = breakdown,
        heavyCount = heavyFiles.size,
        heavyBytes = heavyFiles.sumOf { it.sizeBytes },
        onOpenVideos = { onOpenHeavyCategory(TypeFilter.VIDEOS, SizeFilter.ALL_ANY) },
        onOpenImages = { onOpenHeavyCategory(TypeFilter.IMAGES, SizeFilter.ALL_ANY) },
        onOpenDocs = { onOpenHeavyCategory(TypeFilter.DOCS_APK_ZIP, SizeFilter.ALL_ANY) },
        onOpenOther = { onOpenHeavyCategory(TypeFilter.ALL, SizeFilter.ALL_ANY) },
        onOpenHeavy = { onOpenHeavyCategory(TypeFilter.ALL, SizeFilter.ALL_10MB) },
        onOpenWhatsApp = onOpenWhatsAppClean,
        onOpenQuickClean = onOpenQuickClean,
      )
    }

    item {
      FolderConnectionCard(
        connectedFolders = uiState.connectedFolders,
        onConnectFolderClick = onConnectFolderClick,
        onDisconnectFolder = onDisconnectFolder,
      )
    }

    item {
      TransparencyCard(onOpenPrivacyPolicy = onOpenPrivacyPolicy)
    }

    item {
      Spacer(modifier = Modifier.height(12.dp))
    }
  }
}

@Composable
private fun StorageThermometerCard(
  breakdown: StorageBreakdown,
  lastScanLabel: String,
  isScanning: Boolean,
  scanProgress: Float,
) {
  val animatedFraction by
    animateFloatAsState(
      targetValue = breakdown.usedFraction,
      animationSpec = tween(durationMillis = 650),
      label = "storage_ring",
    )
  val usedPercent = (animatedFraction * 100f).roundToInt()
  val accentColor =
    when {
      usedPercent >= 88 -> AnthiRed
      usedPercent >= 72 -> AnthiAmber
      else -> AnthiEmerald
    }

  Surface(
    color = AnthiSurface,
    shape = RoundedCornerShape(22.dp),
    border = BorderStroke(1.dp, AnthiBorder),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.fillMaxWidth().padding(18.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Termómetro de Almacenamiento",
          style = MaterialTheme.typography.titleMedium,
          color = AnthiTextPrimary,
        )
        Text(
          text = lastScanLabel,
          style = MaterialTheme.typography.labelSmall,
          color = AnthiTextMuted,
        )
      }

      if (isScanning) {
        Spacer(modifier = Modifier.height(10.dp))
        LinearProgressIndicator(
          progress = { scanProgress.coerceIn(0.05f, 1f) },
          color = AnthiCyan,
          trackColor = AnthiSurfaceElevated,
          modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(999.dp)),
        )
      }

      Spacer(modifier = Modifier.height(18.dp))

      Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
      ) {
        Box(
          modifier = Modifier.size(176.dp),
          contentAlignment = Alignment.Center,
        ) {
          Canvas(modifier = Modifier.fillMaxSize().padding(8.dp)) {
            val strokePx = 16.dp.toPx()
            val arcSize = Size(size.width - strokePx, size.height - strokePx)
            val topLeft = Offset(strokePx / 2f, strokePx / 2f)

            drawArc(
              color = AnthiSurfaceElevated,
              startAngle = 135f,
              sweepAngle = 270f,
              useCenter = false,
              topLeft = topLeft,
              size = arcSize,
              style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )

            drawArc(
              brush =
                Brush.sweepGradient(
                  colors = listOf(AnthiSkyLight, AnthiSky, accentColor),
                ),
              startAngle = 135f,
              sweepAngle = 270f * animatedFraction,
              useCenter = false,
              topLeft = topLeft,
              size = arcSize,
              style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )
          }

          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
              text = "$usedPercent%",
              fontFamily = JetBrainsMono,
              fontWeight = FontWeight.Bold,
              fontSize = 30.sp,
              color = AnthiTextPrimary,
            )
            Text(
              text = "EN USO",
              style = MaterialTheme.typography.labelSmall,
              color = AnthiTextSecondary,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = "${StorageRepository.formatBytes(breakdown.freeBytes)} libres",
              style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
              color = AnthiSkyLight,
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(16.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        StorageMetricPill(
          label = "Espacio Total",
          value = StorageRepository.formatBytes(breakdown.totalBytes),
          valueColor = AnthiTextPrimary,
          modifier = Modifier.weight(1f),
        )
        StorageMetricPill(
          label = "Espacio Usado",
          value = StorageRepository.formatBytes(breakdown.usedBytes),
          valueColor = accentColor,
          modifier = Modifier.weight(1f),
        )
        StorageMetricPill(
          label = "Disponible Real",
          value = StorageRepository.formatBytes(breakdown.freeBytes),
          valueColor = AnthiEmerald,
          modifier = Modifier.weight(1f),
        )
      }
    }
  }
}

@Composable
private fun StorageMetricPill(
  label: String,
  value: String,
  valueColor: Color,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = AnthiSurfaceElevated,
    shape = RoundedCornerShape(14.dp),
    border = BorderStroke(1.dp, AnthiBorder.copy(alpha = 0.7f)),
    modifier = modifier,
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
        color = AnthiTextSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = value,
        fontFamily = JetBrainsMono,
        fontWeight = FontWeight.Bold,
        fontSize = 13.sp,
        color = valueColor,
        maxLines = 1,
      )
    }
  }
}

@Composable
private fun CategoryBreakdownCard(
  breakdown: StorageBreakdown,
  heavyCount: Int,
  heavyBytes: Long,
  onOpenVideos: () -> Unit,
  onOpenImages: () -> Unit,
  onOpenDocs: () -> Unit,
  onOpenOther: () -> Unit,
  onOpenHeavy: () -> Unit,
  onOpenWhatsApp: () -> Unit,
  onOpenQuickClean: () -> Unit,
) {
  val totalUsed = breakdown.usedBytes.coerceAtLeast(1L).toFloat()
  val vidRatio = (breakdown.videosBytes / totalUsed).coerceIn(0f, 1f)
  val imgRatio = (breakdown.imagesBytes / totalUsed).coerceIn(0f, 1f)
  val docRatio = (breakdown.documentsBytes / totalUsed).coerceIn(0f, 1f)
  val otherScannedRatio = (breakdown.otherBytes / totalUsed).coerceIn(0f, 1f)
  val systemRatio = (1f - vidRatio - imgRatio - docRatio - otherScannedRatio).coerceAtLeast(0.02f)

  Surface(
    color = AnthiSurface,
    shape = RoundedCornerShape(20.dp),
    border = BorderStroke(1.dp, AnthiBorder),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Desglose por Categorías",
          style = MaterialTheme.typography.titleMedium,
          color = AnthiTextPrimary,
        )
        Text(
          text = "${breakdown.scannedFilesCount} archivos analizados",
          style = MaterialTheme.typography.labelSmall,
          color = AnthiTextMuted,
        )
      }

      Spacer(modifier = Modifier.height(12.dp))

      // Segmented proportional bar
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .height(10.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(AnthiSurfaceElevated),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        if (vidRatio > 0.005f) {
          Box(modifier = Modifier.weight(vidRatio).height(10.dp).background(AnthiCyan))
        }
        if (imgRatio > 0.005f) {
          Box(modifier = Modifier.weight(imgRatio).height(10.dp).background(AnthiEmerald))
        }
        if (docRatio > 0.005f) {
          Box(modifier = Modifier.weight(docRatio).height(10.dp).background(AnthiAmber))
        }
        if (otherScannedRatio > 0.005f) {
          Box(modifier = Modifier.weight(otherScannedRatio).height(10.dp).background(AnthiViolet))
        }
        Box(modifier = Modifier.weight(systemRatio).height(10.dp).background(AnthiTextMuted.copy(alpha = 0.45f)))
      }

      Spacer(modifier = Modifier.height(10.dp))

      CategoryRow(
        icon = Icons.Filled.Videocam,
        label = "Videos (${breakdown.videosCount})",
        bytes = breakdown.videosBytes,
        color = AnthiCyan,
        onClick = onOpenVideos,
      )
      CategoryRow(
        icon = Icons.Filled.Image,
        label = "Imágenes / Capturas (${breakdown.imagesCount})",
        bytes = breakdown.imagesBytes,
        color = AnthiEmerald,
        onClick = onOpenImages,
      )
      CategoryRow(
        icon = Icons.Filled.Description,
        label = "Descargas / Docs / APKs (${breakdown.documentsCount})",
        bytes = breakdown.documentsBytes,
        color = AnthiAmber,
        onClick = onOpenDocs,
      )
      CategoryRow(
        icon = Icons.Filled.FolderOpen,
        label = "Otros archivos escaneados (${breakdown.otherCount})",
        bytes = breakdown.otherBytes,
        color = AnthiViolet,
        onClick = onOpenOther,
      )
      CategoryRow(
        icon = Icons.Filled.Storage,
        label = "Apps, sistema y área privada",
        bytes = breakdown.systemAndAppsBytes,
        color = AnthiTextMuted,
      )

      Spacer(modifier = Modifier.height(6.dp))
      HorizontalDivider(color = AnthiBorder.copy(alpha = 0.65f))
      Spacer(modifier = Modifier.height(6.dp))

      CategoryRow(
        icon = Icons.Filled.PermMedia,
        label = "WhatsApp Media (${breakdown.whatsAppCount} • sin chats)",
        bytes = breakdown.whatsAppBytes,
        color = AnthiEmerald,
        onClick = onOpenWhatsApp,
      )
      CategoryRow(
        icon = Icons.Filled.Storage,
        label = "Archivos Pesados >10 MB ($heavyCount)",
        bytes = heavyBytes,
        color = AnthiCyan,
        onClick = onOpenHeavy,
      )
      CategoryRow(
        icon = Icons.Filled.CleaningServices,
        label = "Limpieza Rápida guiada",
        bytes = breakdown.whatsAppBytes + breakdown.documentsBytes,
        color = AnthiAmber,
        showSize = false,
        actionText = "Revisar",
        onClick = onOpenQuickClean,
      )
    }
  }
}

@Composable
private fun CategoryRow(
  icon: ImageVector,
  label: String,
  bytes: Long,
  color: Color,
  showSize: Boolean = true,
  actionText: String? = null,
  onClick: (() -> Unit)? = null,
) {
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(10.dp))
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
        .padding(vertical = 6.dp, horizontal = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
      Box(
        modifier =
          Modifier.size(32.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(color.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = color,
          modifier = Modifier.size(18.dp),
        )
      }
      Spacer(modifier = Modifier.width(10.dp))
      Text(
        text = label,
        style = MaterialTheme.typography.bodyLarge,
        color = AnthiTextPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
      if (actionText != null) {
        Text(
          text = actionText,
          style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
          color = color,
        )
      } else if (showSize) {
        Text(
          text = StorageRepository.formatBytes(bytes),
          fontFamily = JetBrainsMono,
          fontWeight = FontWeight.SemiBold,
          fontSize = 13.sp,
          color = AnthiTextSecondary,
        )
      }
      if (onClick != null) {
        Spacer(modifier = Modifier.width(4.dp))
        Icon(
          imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
          contentDescription = null,
          tint = AnthiTextMuted,
          modifier = Modifier.size(18.dp),
        )
      }
    }
  }
}

@Composable
private fun PermissionAndScanStatusCard(
  uiState: CleanAnthiUiState,
  onRequestPermissionsClick: () -> Unit,
) {
  val isAlert = !uiState.hasStoragePermission || uiState.lastErrorMessage != null
  val borderColor =
    when {
      !uiState.hasStoragePermission || uiState.permissionDenied -> AnthiRed.copy(alpha = 0.65f)
      !uiState.hasAllStoragePermissions || uiState.lastErrorMessage != null -> AnthiAmber.copy(alpha = 0.65f)
      else -> AnthiEmerald.copy(alpha = 0.45f)
    }
  val containerColor =
    when {
      !uiState.hasStoragePermission || uiState.permissionDenied -> AnthiRedDim.copy(alpha = 0.28f)
      !uiState.hasAllStoragePermissions || uiState.lastErrorMessage != null -> AnthiSurfaceElevated
      else -> AnthiEmeraldDim.copy(alpha = 0.18f)
    }

  Surface(
    color = containerColor,
    shape = RoundedCornerShape(18.dp),
    border = BorderStroke(1.dp, borderColor),
    modifier = Modifier.fillMaxWidth().testTag("permission_status_card"),
  ) {
    Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
          Icon(
            imageVector = if (isAlert) Icons.Filled.WarningAmber else Icons.Filled.CheckCircle,
            contentDescription = null,
            tint = if (uiState.hasAllStoragePermissions) AnthiEmerald else if (uiState.hasStoragePermission) AnthiAmber else AnthiRed,
            modifier = Modifier.size(20.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = uiState.permissionStatusLabel,
            style = MaterialTheme.typography.titleMedium,
            color = AnthiTextPrimary,
          )
        }
      }

      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text =
          "Archivos reales encontrados: ${uiState.breakdown.scannedFilesCount} (${StorageRepository.formatBytes(uiState.breakdown.scannedFilesBytes)})",
        fontFamily = JetBrainsMono,
        fontSize = 12.sp,
        color = AnthiCyan,
      )
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = uiState.imagesQueryStatus,
        fontFamily = JetBrainsMono,
        fontSize = 11.sp,
        color = AnthiEmerald,
        modifier = Modifier.testTag("images_query_status_text"),
      )
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = uiState.docsQueryStatus,
        fontFamily = JetBrainsMono,
        fontSize = 11.sp,
        color = AnthiAmber,
        modifier = Modifier.testTag("docs_query_status_text"),
      )

      if (!uiState.lastErrorMessage.isNullOrBlank()) {
        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text = uiState.lastErrorMessage,
          style = MaterialTheme.typography.bodyMedium,
          color = Color(0xFFFECACA),
        )
      }

      if (!uiState.hasAllStoragePermissions || uiState.permissionDenied || uiState.lastErrorMessage != null) {
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedButton(
          onClick = onRequestPermissionsClick,
          border = BorderStroke(1.dp, AnthiCyan.copy(alpha = 0.7f)),
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.testTag("retry_permissions_button"),
        ) {
          Text(
            text = if (uiState.hasStoragePermission) "Completar / Reintentar permisos" else "Solicitar permisos",
            color = AnthiCyan,
          )
        }
      }
    }
  }
}

@Composable
private fun FolderConnectionCard(
  connectedFolders: List<ConnectedFolder>,
  onConnectFolderClick: () -> Unit,
  onDisconnectFolder: (String) -> Unit,
) {
  Surface(
    color = AnthiSurface,
    shape = RoundedCornerShape(20.dp),
    border = BorderStroke(1.dp, AnthiBorder),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
          imageVector = Icons.Filled.FolderOpen,
          contentDescription = null,
          tint = AnthiCyan,
          modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = "Carpetas adicionales (opcional)",
          style = MaterialTheme.typography.titleMedium,
          color = AnthiTextPrimary,
        )
      }
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text =
          "Si Android restringe APKs, ZIPs o subcarpetas como WhatsApp/Media o Download, autoriza la carpeta aquí.",
        style = MaterialTheme.typography.bodyMedium,
        color = AnthiTextSecondary,
      )

      if (connectedFolders.isNotEmpty()) {
        Spacer(modifier = Modifier.height(10.dp))
        connectedFolders.forEach { folder ->
          Surface(
            color = AnthiSurfaceElevated,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, AnthiBorder.copy(alpha = 0.7f)),
            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = folder.displayName,
                style = MaterialTheme.typography.labelLarge,
                color = AnthiEmerald,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
              )
              IconButton(onClick = { onDisconnectFolder(folder.uriString) }) {
                Icon(
                  imageVector = Icons.Filled.Close,
                  contentDescription = "Desconectar ${folder.displayName}",
                  tint = AnthiTextMuted,
                  modifier = Modifier.size(18.dp),
                )
              }
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(12.dp))

      OutlinedButton(
        onClick = onConnectFolderClick,
        border = BorderStroke(1.dp, AnthiCyan.copy(alpha = 0.7f)),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().testTag("connect_folder_button"),
      ) {
        Icon(
          imageVector = Icons.Filled.CreateNewFolder,
          contentDescription = null,
          tint = AnthiCyan,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text = "Autorizar carpeta (Download / Documents)",
          color = AnthiCyan,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Composable
private fun TransparencyCard(
  onOpenPrivacyPolicy: () -> Unit,
) {
  Surface(
    color = AnthiSkyDim.copy(alpha = 0.25f),
    shape = RoundedCornerShape(18.dp),
    border = BorderStroke(1.dp, AnthiSky.copy(alpha = 0.5f)),
    modifier = Modifier.fillMaxWidth().testTag("transparency_card"),
  ) {
    Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
          modifier =
            Modifier.size(36.dp)
              .clip(CircleShape)
              .background(AnthiSky.copy(alpha = 0.18f)),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Filled.Shield,
            contentDescription = null,
            tint = AnthiSkyLight,
            modifier = Modifier.size(20.dp),
          )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(
          text = stringResource(R.string.transparency_title),
          style = MaterialTheme.typography.titleMedium,
          color = AnthiSkyLight,
        )
      }

      Spacer(modifier = Modifier.height(8.dp))

      Text(
        text = stringResource(R.string.transparency_body),
        style = MaterialTheme.typography.bodyMedium,
        color = AnthiTextPrimary.copy(alpha = 0.94f),
      )

      Spacer(modifier = Modifier.height(10.dp))

      TransparencyScopeRow(
        icon = Icons.Filled.CheckCircle,
        tint = AnthiSkyLight,
        title = "Qué sí limpia aquí:",
        detail =
          "Videos, Imágenes/Capturas, Multimedia de WhatsApp (chats y copias protegidos), Descargas, Documentos, APKs, duplicados y archivos pesados.",
      )

      Spacer(modifier = Modifier.height(8.dp))

      TransparencyScopeRow(
        icon = Icons.Filled.Lock,
        tint = AnthiAmber,
        title = "Qué restringe Android API 36:",
        detail =
          "Caché interno de otras apps (requiere usar el Gestor del Sistema), datos del sistema operativo y archivos remotos en Google Drive o la nube.",
      )

      Spacer(modifier = Modifier.height(12.dp))

      OutlinedButton(
        onClick = onOpenPrivacyPolicy,
        border = BorderStroke(1.dp, AnthiSky.copy(alpha = 0.7f)),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().testTag("open_privacy_policy_button"),
      ) {
        Icon(
          imageVector = Icons.Filled.Shield,
          contentDescription = null,
          tint = AnthiSkyLight,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = stringResource(R.string.action_view_privacy_policy),
          color = AnthiSkyLight,
          fontWeight = FontWeight.SemiBold,
        )
      }
    }
  }
}

@Composable
private fun TransparencyScopeRow(
  icon: ImageVector,
  tint: Color,
  title: String,
  detail: String,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.Top,
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = tint,
      modifier = Modifier.padding(top = 2.dp).size(16.dp),
    )
    Spacer(modifier = Modifier.width(8.dp))
    Column {
      Text(
        text = title,
        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
        color = tint,
      )
      Text(
        text = detail,
        style = MaterialTheme.typography.bodySmall,
        color = AnthiTextSecondary,
      )
    }
  }
}
