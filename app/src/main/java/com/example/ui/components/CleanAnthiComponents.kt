package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import com.example.R
import com.example.data.StorageRepository
import com.example.model.AppTab
import com.example.model.CleanableFile
import com.example.model.FileCategory
import com.example.ui.theme.AnthiAmber
import com.example.ui.theme.AnthiAmberDim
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
import java.util.Locale

@Composable
fun CleanAnthiHeader(
  onOpenPrivacyPolicy: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = AnthiBackground.copy(alpha = 0.96f),
    modifier = modifier.fillMaxWidth(),
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .windowInsetsPadding(WindowInsets.statusBars)
          .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.weight(1f),
        ) {
          Image(
            painter = painterResource(id = R.drawable.ic_launcher_logo),
            contentDescription = stringResource(R.string.app_name),
            contentScale = ContentScale.Crop,
            modifier =
              Modifier.size(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .border(1.dp, AnthiSky.copy(alpha = 0.6f), RoundedCornerShape(12.dp)),
          )
          Spacer(modifier = Modifier.width(12.dp))
          Column {
            Text(
              text = stringResource(R.string.app_name),
              style = MaterialTheme.typography.titleLarge,
              color = AnthiTextPrimary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = stringResource(R.string.app_subtitle),
              style = MaterialTheme.typography.labelMedium,
              color = AnthiSkyLight,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        Spacer(modifier = Modifier.width(8.dp))

        Surface(
          color = AnthiSkyDim.copy(alpha = 0.55f),
          shape = RoundedCornerShape(999.dp),
          border = BorderStroke(1.dp, AnthiSky.copy(alpha = 0.55f)),
          modifier =
            Modifier.clip(RoundedCornerShape(999.dp))
              .clickable(onClick = onOpenPrivacyPolicy)
              .testTag("header_privacy_badge"),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.PrivacyTip,
              contentDescription = stringResource(R.string.action_view_privacy_policy),
              tint = AnthiSkyLight,
              modifier = Modifier.size(14.dp),
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
              text = stringResource(R.string.app_version_badge),
              style = MaterialTheme.typography.labelSmall,
              color = AnthiSkyLight,
            )
          }
        }
      }
    }
  }
}

@Composable
fun CleanAnthiBottomBar(
  currentTab: AppTab,
  heavyBadgeCount: Int,
  quickBadgeCount: Int,
  onSelectTab: (AppTab) -> Unit,
  modifier: Modifier = Modifier,
) {
  NavigationBar(
    containerColor = AnthiSurface,
    contentColor = AnthiTextPrimary,
    tonalElevation = 0.dp,
    windowInsets = WindowInsets.navigationBars,
    modifier = modifier.border(width = 1.dp, color = AnthiBorder.copy(alpha = 0.7f)),
  ) {
    NavigationBarItem(
      selected = currentTab == AppTab.HOME,
      onClick = { onSelectTab(AppTab.HOME) },
      modifier = Modifier.testTag("nav_home_tab"),
      icon = {
        Icon(
          imageVector = if (currentTab == AppTab.HOME) Icons.Filled.Home else Icons.Outlined.Home,
          contentDescription = stringResource(R.string.nav_home),
        )
      },
      label = {
        Text(
          text = stringResource(R.string.nav_home),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      },
      colors =
        NavigationBarItemDefaults.colors(
          selectedIconColor = AnthiSkyLight,
          selectedTextColor = AnthiSkyLight,
          indicatorColor = AnthiSkyDim.copy(alpha = 0.7f),
          unselectedIconColor = AnthiTextSecondary,
          unselectedTextColor = AnthiTextSecondary,
        ),
    )

    NavigationBarItem(
      selected = currentTab == AppTab.HEAVY_FILES,
      onClick = { onSelectTab(AppTab.HEAVY_FILES) },
      modifier = Modifier.testTag("nav_heavy_tab"),
      icon = {
        Icon(
          imageVector =
            if (currentTab == AppTab.HEAVY_FILES) Icons.Filled.Storage else Icons.Outlined.Storage,
          contentDescription = stringResource(R.string.nav_heavy_files),
        )
      },
      label = {
        Text(
          text =
            if (heavyBadgeCount > 0) "Pesados ($heavyBadgeCount)" else stringResource(R.string.nav_heavy_files),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      },
      colors =
        NavigationBarItemDefaults.colors(
          selectedIconColor = AnthiSkyLight,
          selectedTextColor = AnthiSkyLight,
          indicatorColor = AnthiSkyDim.copy(alpha = 0.7f),
          unselectedIconColor = AnthiTextSecondary,
          unselectedTextColor = AnthiTextSecondary,
        ),
    )

    NavigationBarItem(
      selected = currentTab == AppTab.QUICK_CLEAN,
      onClick = { onSelectTab(AppTab.QUICK_CLEAN) },
      modifier = Modifier.testTag("nav_quick_clean_tab"),
      icon = {
        Icon(
          imageVector =
            if (currentTab == AppTab.QUICK_CLEAN) Icons.Filled.CleaningServices
            else Icons.Outlined.CleaningServices,
          contentDescription = stringResource(R.string.nav_quick_clean),
        )
      },
      label = {
        Text(
          text =
            if (quickBadgeCount > 0) "Rápida ($quickBadgeCount)" else stringResource(R.string.nav_quick_clean),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      },
      colors =
        NavigationBarItemDefaults.colors(
          selectedIconColor = AnthiSkyLight,
          selectedTextColor = AnthiSkyLight,
          indicatorColor = AnthiSkyDim.copy(alpha = 0.7f),
          unselectedIconColor = AnthiTextSecondary,
          unselectedTextColor = AnthiTextSecondary,
        ),
    )
  }
}

@Composable
fun FileItemRow(
  file: CleanableFile,
  isSelected: Boolean,
  showDuplicateBadge: Boolean = false,
  onToggle: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val thumbnail by
    produceState<ImageBitmap?>(initialValue = null, key1 = file.contentUri, key2 = file.mimeType) {
      value =
        if (
          file.contentUri != null &&
            (file.category == FileCategory.IMAGE || file.category == FileCategory.VIDEO)
        ) {
          StorageRepository.loadThumbnail(context, file.contentUri, file.mimeType)
        } else {
          null
        }
    }

  val isVeryHeavy = file.sizeBytes >= 250L * 1024L * 1024L
  val isMediumHeavy = file.sizeBytes >= 50L * 1024L * 1024L
  val sizeBadgeColor =
    when {
      isVeryHeavy -> AnthiRed
      isMediumHeavy -> AnthiAmber
      else -> AnthiCyan
    }

  Surface(
    color = if (isSelected) AnthiEmeraldDim.copy(alpha = 0.25f) else AnthiSurface,
    shape = RoundedCornerShape(16.dp),
    border =
      BorderStroke(
        width = 1.dp,
        color = if (isSelected) AnthiEmerald.copy(alpha = 0.7f) else AnthiBorder.copy(alpha = 0.7f),
      ),
    modifier =
      modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(16.dp))
        .clickable(onClick = onToggle)
        .testTag("file_row_${file.id}"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      FileThumbnailOrIcon(
        file = file,
        thumbnail = thumbnail,
      )

      Spacer(modifier = Modifier.width(12.dp))

      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = file.name,
          style = MaterialTheme.typography.titleMedium,
          color = AnthiTextPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
          text = "${file.folderPath} • ${StorageRepository.formatDate(file.lastModifiedEpochMs)}",
          style = MaterialTheme.typography.bodyMedium,
          color = AnthiTextSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        if (showDuplicateBadge && file.duplicateGroupKey != null) {
          Spacer(modifier = Modifier.height(5.dp))
          Surface(
            color =
              if (file.isSuggestedCopy) AnthiAmberDim.copy(alpha = 0.5f)
              else AnthiSurfaceElevated,
            shape = RoundedCornerShape(6.dp),
            border =
              BorderStroke(
                1.dp,
                if (file.isSuggestedCopy) AnthiAmber.copy(alpha = 0.5f) else AnthiBorder,
              ),
          ) {
            Text(
              text = if (file.isSuggestedCopy) "Posible copia" else "Original más antiguo",
              style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
              color = if (file.isSuggestedCopy) AnthiAmber else AnthiTextSecondary,
              modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            )
          }
        }
      }

      Spacer(modifier = Modifier.width(8.dp))

      Column(horizontalAlignment = Alignment.End) {
        Text(
          text = StorageRepository.formatBytes(file.sizeBytes),
          fontFamily = JetBrainsMono,
          fontWeight = FontWeight.Bold,
          fontSize = 13.sp,
          color = sizeBadgeColor,
        )
        Checkbox(
          checked = isSelected,
          onCheckedChange = { onToggle() },
          colors =
            CheckboxDefaults.colors(
              checkedColor = AnthiEmerald,
              uncheckedColor = AnthiTextMuted,
              checkmarkColor = Color(0xFF032319),
            ),
          modifier = Modifier.testTag("checkbox_${file.id}"),
        )
      }
    }
  }
}

@Composable
private fun FileThumbnailOrIcon(
  file: CleanableFile,
  thumbnail: ImageBitmap?,
) {
  val lower = file.name.lowercase(Locale.ROOT)
  val (icon, tint, bg) =
    when {
      file.category == FileCategory.VIDEO -> Triple(Icons.Filled.Videocam, AnthiCyan, AnthiCyanDim)
      file.category == FileCategory.IMAGE -> Triple(Icons.Filled.Image, AnthiEmerald, AnthiEmeraldDim)
      lower.endsWith(".apk") -> Triple(Icons.Filled.Android, AnthiEmerald, AnthiEmeraldDim)
      lower.endsWith(".zip") || lower.endsWith(".rar") || lower.endsWith(".7z") ->
        Triple(Icons.Filled.FolderZip, AnthiAmber, AnthiAmberDim)
      lower.endsWith(".pdf") -> Triple(Icons.Filled.PictureAsPdf, AnthiRed, AnthiRedDim)
      file.category == FileCategory.DOCUMENT_ARCHIVE ->
        Triple(Icons.Filled.Description, AnthiAmber, AnthiAmberDim)
      else -> Triple(Icons.Filled.InsertDriveFile, AnthiViolet, Color(0xFF2E1065))
    }

  Box(
    modifier =
      Modifier.size(48.dp)
        .clip(RoundedCornerShape(12.dp))
        .background(bg.copy(alpha = 0.55f))
        .border(1.dp, tint.copy(alpha = 0.35f), RoundedCornerShape(12.dp)),
    contentAlignment = Alignment.Center,
  ) {
    if (thumbnail != null) {
      Image(
        bitmap = thumbnail,
        contentDescription = file.name,
        contentScale = ContentScale.Crop,
        modifier = Modifier.matchParentSize(),
      )
    } else {
      Icon(
        imageVector = icon,
        contentDescription = file.category.label,
        tint = tint,
        modifier = Modifier.size(24.dp),
      )
    }
  }
}

@Composable
fun FloatingSelectionDeleteBar(
  selectedCount: Int,
  selectedBytes: Long,
  onClearSelection: () -> Unit,
  onRequestDelete: () -> Unit,
  modifier: Modifier = Modifier,
) {
  AnimatedVisibility(
    visible = selectedCount > 0,
    enter = slideInVertically { it } + fadeIn(),
    exit = slideOutVertically { it } + fadeOut(),
    modifier = modifier,
  ) {
    Surface(
      color = AnthiSurfaceElevated,
      shape = RoundedCornerShape(20.dp),
      border = BorderStroke(1.dp, AnthiEmerald.copy(alpha = 0.55f)),
      shadowElevation = 10.dp,
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Liberar ${StorageRepository.formatBytes(selectedBytes)}",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = AnthiEmerald,
          )
          Text(
            text = "$selectedCount archivo(s) seleccionado(s)",
            style = MaterialTheme.typography.labelMedium,
            color = AnthiTextSecondary,
          )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
          TextButton(
            onClick = onClearSelection,
            modifier = Modifier.testTag("clear_selection_button"),
          ) {
            Text(text = "Limpiar", color = AnthiTextSecondary)
          }
          Spacer(modifier = Modifier.width(4.dp))
          Button(
            onClick = onRequestDelete,
            colors =
              ButtonDefaults.buttonColors(
                containerColor = AnthiRed,
                contentColor = Color.White,
              ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.testTag("free_space_action_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.DeleteForever,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(text = "Eliminar")
          }
        }
      }
    }
  }
}

@Composable
fun ConfirmPermanentDeleteDialog(
  count: Int,
  totalBytes: Long,
  isDeleting: Boolean,
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
) {
  val sizeText = StorageRepository.formatBytes(totalBytes)
  AlertDialog(
    onDismissRequest = { if (!isDeleting) onDismiss() },
    containerColor = AnthiSurfaceElevated,
    titleContentColor = AnthiTextPrimary,
    textContentColor = AnthiTextSecondary,
    icon = {
      Box(
        modifier =
          Modifier.size(48.dp)
            .clip(CircleShape)
            .background(AnthiRedDim.copy(alpha = 0.5f)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Filled.WarningAmber,
          contentDescription = null,
          tint = AnthiRed,
          modifier = Modifier.size(26.dp),
        )
      }
    },
    title = {
      Text(
        text = "¿Eliminar permanentemente $count archivo(s)?",
        style = MaterialTheme.typography.titleLarge,
      )
    },
    text = {
      Text(
        text =
          "¿Eliminar permanentemente $count archivos para liberar $sizeText? Esta acción no se puede deshacer.",
        style = MaterialTheme.typography.bodyLarge,
        color = AnthiTextSecondary,
      )
    },
    confirmButton = {
      Button(
        onClick = onConfirm,
        enabled = !isDeleting,
        colors = ButtonDefaults.buttonColors(containerColor = AnthiRed, contentColor = Color.White),
        modifier = Modifier.testTag("confirm_delete_button"),
      ) {
        if (isDeleting) {
          CircularProgressIndicator(
            color = Color.White,
            strokeWidth = 2.dp,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
        }
        Text(text = stringResource(R.string.delete_confirm_action))
      }
    },
    dismissButton = {
      OutlinedButton(
        onClick = onDismiss,
        enabled = !isDeleting,
        border = BorderStroke(1.dp, AnthiBorder),
        modifier = Modifier.testTag("cancel_delete_button"),
      ) {
        Text(text = stringResource(R.string.delete_cancel), color = AnthiTextPrimary)
      }
    },
  )
}

@Composable
fun CleaningSweepOverlay(
  visible: Boolean,
  progress: Float,
  processedCount: Int,
  totalCount: Int,
  modifier: Modifier = Modifier,
) {
  AnimatedVisibility(
    visible = visible,
    enter = fadeIn(animationSpec = tween(180)),
    exit = fadeOut(animationSpec = tween(220)),
    modifier = modifier.fillMaxSize(),
  ) {
    val animatedProgress by
      animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
        label = "clean_progress_value",
      )
    val percent = (animatedProgress * 100f).roundToInt().coerceIn(0, 100)

    val transition = rememberInfiniteTransition(label = "emblem_sweep_transition")
    val sweepPhase by
      transition.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec =
          infiniteRepeatable(
            animation = tween(durationMillis = 680, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse,
          ),
        label = "emblem_sweep_phase",
      )
    val sheenOffset by
      transition.animateFloat(
        initialValue = -0.35f,
        targetValue = 1.35f,
        animationSpec =
          infiniteRepeatable(
            animation = tween(durationMillis = 1150, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
          ),
        label = "emblem_sheen_offset",
      )

    Box(
      modifier =
        Modifier.fillMaxSize()
          .background(AnthiBackground.copy(alpha = 0.86f))
          .clickable(enabled = false, onClick = {})
          .testTag("cleaning_sweep_overlay"),
      contentAlignment = Alignment.Center,
    ) {
      Surface(
        color = AnthiSurfaceElevated,
        shape = RoundedCornerShape(26.dp),
        border = BorderStroke(1.dp, AnthiSky.copy(alpha = 0.6f)),
        shadowElevation = 18.dp,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 28.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Box(
            modifier = Modifier.size(176.dp),
            contentAlignment = Alignment.Center,
          ) {
            // Vector circular progress ring wrapping the Clean ANTHI emblem in fresh celeste tones
            Canvas(modifier = Modifier.fillMaxSize()) {
              val strokePx = 11.dp.toPx()
              val arcDiameter = size.minDimension - strokePx
              val arcTopLeft = Offset(strokePx / 2f, strokePx / 2f)
              val arcSize = Size(arcDiameter, arcDiameter)

              drawArc(
                color = AnthiSurface,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
              )

              val sweepDeg = 360f * animatedProgress
              if (sweepDeg > 0.5f) {
                drawArc(
                  brush =
                    Brush.sweepGradient(
                      colors = listOf(AnthiSkyDeep, AnthiSky, AnthiSkyLight, AnthiSkyDeep),
                    ),
                  startAngle = -90f,
                  sweepAngle = sweepDeg,
                  useCenter = false,
                  topLeft = arcTopLeft,
                  size = arcSize,
                  style = Stroke(width = strokePx, cap = StrokeCap.Round),
                )

                val tipRad = (-90f + sweepDeg) * (PI / 180.0)
                val radius = arcDiameter / 2f
                val cx = size.width / 2f + (radius * cos(tipRad)).toFloat()
                val cy = size.height / 2f + (radius * sin(tipRad)).toFloat()
                drawCircle(
                  color = Color(0xFFE0F2FE),
                  radius = strokePx * 0.42f,
                  center = Offset(cx, cy),
                )
              }
            }

            // Clean ANTHI shield + broom emblem with natural sweeping motion
            Box(
              modifier =
                Modifier.size(140.dp)
                  .clip(CircleShape)
                  .background(Color(0xFF071629))
                  .border(1.5.dp, AnthiSkyLight.copy(alpha = 0.55f), CircleShape),
              contentAlignment = Alignment.Center,
            ) {
              Image(
                painter = painterResource(id = R.drawable.ic_launcher_logo),
                contentDescription = stringResource(R.string.app_name),
                contentScale = ContentScale.Crop,
                modifier =
                  Modifier.fillMaxSize()
                    .graphicsLayer {
                      transformOrigin = TransformOrigin(0.5f, 0.28f)
                      val lift = 1f - kotlin.math.abs(sweepPhase)
                      scaleX = 1.18f + lift * 0.025f
                      scaleY = 1.18f + lift * 0.025f
                      translationX = sweepPhase * 5.5.dp.toPx()
                      translationY = 6.dp.toPx() - lift * 2.dp.toPx()
                      rotationZ = sweepPhase * 6.5f
                    },
              )

              // Soft celeste luminous sweep gleam gliding across the shield broom
              Canvas(modifier = Modifier.fillMaxSize()) {
                val bandWidth = size.width * 0.38f
                val startX = sheenOffset * size.width - bandWidth
                drawRect(
                  brush =
                    Brush.linearGradient(
                      colors =
                        listOf(
                          Color.Transparent,
                          AnthiSkyLight.copy(alpha = 0.24f),
                          Color.Transparent,
                        ),
                      start = Offset(startX, 0f),
                      end = Offset(startX + bandWidth, size.height),
                    ),
                )
              }
            }
          }

          Spacer(modifier = Modifier.height(18.dp))

          Text(
            text = "$percent%",
            fontFamily = JetBrainsMono,
            fontWeight = FontWeight.Bold,
            fontSize = 34.sp,
            color = AnthiSkyLight,
            modifier = Modifier.testTag("cleaning_percent_text"),
          )

          Spacer(modifier = Modifier.height(4.dp))

          Text(
            text = "Barriendo y liberando espacio…",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = AnthiTextPrimary,
            textAlign = TextAlign.Center,
          )
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text =
              if (totalCount > 0) {
                "$processedCount de $totalCount archivo(s) • por lotes"
              } else {
                "Actualizando contadores reales del dispositivo…"
              },
            fontFamily = JetBrainsMono,
            fontSize = 12.sp,
            color = AnthiTextSecondary,
            textAlign = TextAlign.Center,
          )
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = "La limpieza continúa si cambias de app o apagas la pantalla",
            style = MaterialTheme.typography.labelSmall,
            color = AnthiSkyLight.copy(alpha = 0.85f),
            textAlign = TextAlign.Center,
          )
        }
      }
    }
  }
}

@Composable
fun LocalPrivacyPolicyDialog(
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = AnthiSurfaceElevated,
    titleContentColor = AnthiTextPrimary,
    textContentColor = AnthiTextSecondary,
    icon = {
      Box(
        modifier =
          Modifier.size(48.dp)
            .clip(CircleShape)
            .background(AnthiSkyDim.copy(alpha = 0.7f))
            .border(1.dp, AnthiSky.copy(alpha = 0.6f), CircleShape),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Filled.Shield,
          contentDescription = null,
          tint = AnthiSkyLight,
          modifier = Modifier.size(26.dp),
        )
      }
    },
    title = {
      Text(
        text = stringResource(R.string.privacy_policy_title),
        style = MaterialTheme.typography.titleLarge,
        textAlign = TextAlign.Center,
      )
    },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        PrivacyPolicyPoint(
          title = "1. Cero recolección de datos (0%)",
          body =
            "Clean ANTHI no recopila, almacena en servidores ni comparte nombres de archivos, fotos, videos, cuentas personales ni métricas de uso.",
        )
        PrivacyPolicyPoint(
          title = "2. Procesamiento 100% en tu dispositivo",
          body =
            "Todo el análisis, cálculo de duplicados y eliminación ocurre localmente en tu teléfono usando APIs oficiales de Android (MediaStore, StatFs, StorageStatsManager y SAF).",
        )
        PrivacyPolicyPoint(
          title = "3. Permisos granulares compatibles con Google Play",
          body =
            "No solicita acceso total invasivo (MANAGE_EXTERNAL_STORAGE). Solo pide acceso granular a medios y las carpetas que tú elijas manualmente.",
        )
        PrivacyPolicyPoint(
          title = "4. Protección estricta y servicio gratuito",
          body =
            "100% gratuita, sin suscripciones ni anuncios invasivos. Tus chats (Databases) y copias de seguridad (Backups) de WhatsApp quedan excluidos de todo escaneo o borrado.",
        )
      }
    },
    confirmButton = {
      Button(
        onClick = onDismiss,
        colors =
          ButtonDefaults.buttonColors(
            containerColor = AnthiSkyDeep,
            contentColor = Color.White,
          ),
        modifier = Modifier.testTag("close_privacy_policy_button"),
      ) {
        Text(text = stringResource(R.string.privacy_policy_close), fontWeight = FontWeight.SemiBold)
      }
    },
  )
}

@Composable
private fun PrivacyPolicyPoint(
  title: String,
  body: String,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.Top,
  ) {
    Icon(
      imageVector = Icons.Filled.CheckCircle,
      contentDescription = null,
      tint = AnthiSkyLight,
      modifier = Modifier.padding(top = 2.dp).size(16.dp),
    )
    Spacer(modifier = Modifier.width(8.dp))
    Column {
      Text(
        text = title,
        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
        color = AnthiSkyLight,
      )
      Text(
        text = body,
        style = MaterialTheme.typography.bodySmall,
        color = AnthiTextSecondary,
      )
    }
  }
}
