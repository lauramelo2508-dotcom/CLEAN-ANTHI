package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.WarningAmber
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
import com.example.model.StorageBreakdown
import com.example.ui.theme.AnthiAmber
import com.example.ui.theme.AnthiBackground
import com.example.ui.theme.AnthiBorder
import com.example.ui.theme.AnthiCyan
import com.example.ui.theme.AnthiCyanDim
import com.example.ui.theme.AnthiEmerald
import com.example.ui.theme.AnthiEmeraldDim
import com.example.ui.theme.AnthiRed
import com.example.ui.theme.AnthiRedDim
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
  onOpenAppSettingsClick: () -> Unit,
  onConnectFolderClick: () -> Unit,
  onDisconnectFolder: (String) -> Unit,
  onToggleDemoMode: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  val breakdown = uiState.breakdown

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
            containerColor = AnthiCyan,
            contentColor = Color(0xFF042630),
            disabledContainerColor = AnthiCyanDim,
            disabledContentColor = AnthiCyan,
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

    if ((uiState.permissionDenied || uiState.lastErrorMessage != null) && !uiState.isDemoMode) {
      item {
        Surface(
          color = AnthiRedDim.copy(alpha = 0.35f),
          shape = RoundedCornerShape(16.dp),
          border = BorderStroke(1.dp, AnthiRed.copy(alpha = 0.6f)),
          modifier = Modifier.fillMaxWidth().testTag("permission_denied_banner"),
        ) {
          Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                imageVector = Icons.Filled.WarningAmber,
                contentDescription = null,
                tint = AnthiRed,
                modifier = Modifier.size(20.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text =
                  if (uiState.permissionDenied) "Permiso de medios/archivos requerido"
                  else "Aviso de almacenamiento",
                style = MaterialTheme.typography.titleMedium,
                color = AnthiTextPrimary,
              )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text =
                uiState.lastErrorMessage
                  ?: "Sin permiso de almacenamiento Android bloquea la lectura de Videos, Imágenes y Descargas.",
              style = MaterialTheme.typography.bodyMedium,
              color = AnthiTextSecondary,
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              if (uiState.permissionPermanentlyBlocked) {
                OutlinedButton(
                  onClick = onOpenAppSettingsClick,
                  border = BorderStroke(1.dp, AnthiRed.copy(alpha = 0.7f)),
                  shape = RoundedCornerShape(10.dp),
                  modifier = Modifier.testTag("open_app_settings_button"),
                ) {
                  Text(text = "Abrir Ajustes de la App", color = Color(0xFFFECACA))
                }
              } else {
                OutlinedButton(
                  onClick = onRequestPermissionsClick,
                  border = BorderStroke(1.dp, AnthiRed.copy(alpha = 0.7f)),
                  shape = RoundedCornerShape(10.dp),
                  modifier = Modifier.testTag("retry_permissions_button"),
                ) {
                  Text(text = "Reintentar permiso", color = Color(0xFFFECACA))
                }
              }
            }
          }
        }
      }
    }

    item {
      CategoryBreakdownCard(breakdown = breakdown)
    }

    item {
      FolderConnectionCard(
        connectedFolders = uiState.connectedFolders,
        isDemoMode = uiState.isDemoMode,
        onConnectFolderClick = onConnectFolderClick,
        onDisconnectFolder = onDisconnectFolder,
        onToggleDemoMode = onToggleDemoMode,
      )
    }

    item {
      TransparencyCard()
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
                  colors = listOf(AnthiEmerald, AnthiCyan, accentColor),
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
              color = AnthiEmerald,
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
private fun CategoryBreakdownCard(breakdown: StorageBreakdown) {
  val totalUsed = breakdown.usedBytes.coerceAtLeast(1L).toFloat()
  val vidRatio = (breakdown.videosBytes / totalUsed).coerceIn(0f, 1f)
  val imgRatio = (breakdown.imagesBytes / totalUsed).coerceIn(0f, 1f)
  val docRatio = (breakdown.documentsBytes / totalUsed).coerceIn(0f, 1f)
  val otherRatio = (1f - vidRatio - imgRatio - docRatio).coerceAtLeast(0.02f)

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
        Box(modifier = Modifier.weight(otherRatio).height(10.dp).background(AnthiViolet.copy(alpha = 0.75f)))
      }

      Spacer(modifier = Modifier.height(14.dp))

      CategoryRow(
        icon = Icons.Filled.Videocam,
        label = "Videos",
        bytes = breakdown.videosBytes,
        color = AnthiCyan,
      )
      Spacer(modifier = Modifier.height(10.dp))
      CategoryRow(
        icon = Icons.Filled.Image,
        label = "Imágenes / Capturas",
        bytes = breakdown.imagesBytes,
        color = AnthiEmerald,
      )
      Spacer(modifier = Modifier.height(10.dp))
      CategoryRow(
        icon = Icons.Filled.Description,
        label = "Descargas / Documentos",
        bytes = breakdown.documentsBytes,
        color = AnthiAmber,
      )
      Spacer(modifier = Modifier.height(10.dp))
      CategoryRow(
        icon = Icons.Filled.Storage,
        label = "Otros archivos, sistema y apps",
        bytes = breakdown.otherBytes,
        color = AnthiViolet,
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
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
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

    Text(
      text = StorageRepository.formatBytes(bytes),
      fontFamily = JetBrainsMono,
      fontWeight = FontWeight.SemiBold,
      fontSize = 13.sp,
      color = AnthiTextSecondary,
    )
  }
}

@Composable
private fun FolderConnectionCard(
  connectedFolders: List<ConnectedFolder>,
  isDemoMode: Boolean,
  onConnectFolderClick: () -> Unit,
  onDisconnectFolder: (String) -> Unit,
  onToggleDemoMode: (Boolean) -> Unit,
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
          text = "Carpetas del Dispositivo",
          style = MaterialTheme.typography.titleMedium,
          color = AnthiTextPrimary,
        )
      }
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text =
          "Conecta Download, DCIM o Pictures mediante el selector seguro de Android (sin permisos invasivos) para detectar archivos pesados y duplicados reales.",
        style = MaterialTheme.typography.bodyMedium,
        color = AnthiTextSecondary,
      )

      if (connectedFolders.isNotEmpty() && !isDemoMode) {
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

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedButton(
          onClick = onConnectFolderClick,
          border = BorderStroke(1.dp, AnthiCyan.copy(alpha = 0.7f)),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.weight(1f).testTag("connect_folder_button"),
        ) {
          Icon(
            imageVector = Icons.Filled.CreateNewFolder,
            contentDescription = null,
            tint = AnthiCyan,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = "Conectar Carpeta",
            color = AnthiCyan,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        OutlinedButton(
          onClick = { onToggleDemoMode(!isDemoMode) },
          border = BorderStroke(1.dp, AnthiAmber.copy(alpha = 0.6f)),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.weight(1f).testTag("toggle_demo_button"),
        ) {
          Icon(
            imageVector = Icons.Filled.Science,
            contentDescription = null,
            tint = AnthiAmber,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = if (isDemoMode) "Salir Demo" else "Modo Demo",
            color = AnthiAmber,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}

@Composable
private fun TransparencyCard() {
  Surface(
    color = AnthiEmeraldDim.copy(alpha = 0.25f),
    shape = RoundedCornerShape(18.dp),
    border = BorderStroke(1.dp, AnthiEmerald.copy(alpha = 0.45f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalAlignment = Alignment.Top,
    ) {
      Box(
        modifier =
          Modifier.size(36.dp)
            .clip(CircleShape)
            .background(AnthiEmerald.copy(alpha = 0.18f)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Filled.Shield,
          contentDescription = null,
          tint = AnthiEmerald,
          modifier = Modifier.size(20.dp),
        )
      }
      Spacer(modifier = Modifier.width(12.dp))
      Column {
        Text(
          text = stringResource(R.string.transparency_title),
          style = MaterialTheme.typography.titleMedium,
          color = AnthiEmerald,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = stringResource(R.string.transparency_body),
          style = MaterialTheme.typography.bodyMedium,
          color = AnthiTextPrimary.copy(alpha = 0.9f),
        )
      }
    }
  }
}
