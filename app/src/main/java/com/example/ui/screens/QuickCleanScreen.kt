package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PermMedia
import androidx.compose.material.icons.filled.Screenshot
import androidx.compose.material.icons.filled.SettingsApplications
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.StorageRepository
import com.example.model.CleanableFile
import com.example.model.QuickCleanBucket
import com.example.ui.components.FileItemRow
import com.example.ui.components.FloatingSelectionDeleteBar
import com.example.ui.theme.AnthiAmber
import com.example.ui.theme.AnthiAmberDim
import com.example.ui.theme.AnthiBackground
import com.example.ui.theme.AnthiBorder
import com.example.ui.theme.AnthiCyan
import com.example.ui.theme.AnthiCyanDim
import com.example.ui.theme.AnthiEmerald
import com.example.ui.theme.AnthiEmeraldDim
import com.example.ui.theme.AnthiSurface
import com.example.ui.theme.AnthiSurfaceElevated
import com.example.ui.theme.AnthiTextMuted
import com.example.ui.theme.AnthiTextPrimary
import com.example.ui.theme.AnthiTextSecondary
import com.example.ui.theme.JetBrainsMono

@Composable
fun QuickCleanScreen(
  allFiles: List<CleanableFile>,
  activeBucket: QuickCleanBucket?,
  selectedFileIds: Set<String>,
  onOpenBucket: (QuickCleanBucket) -> Unit,
  onCloseBucket: () -> Unit,
  onToggleFile: (String) -> Unit,
  onToggleSelectAll: (List<CleanableFile>) -> Unit,
  onSelectSuggestedCopies: (List<CleanableFile>) -> Unit,
  onClearSelection: () -> Unit,
  onRequestDelete: () -> Unit,
  onOpenSystemAppManager: () -> Unit,
  modifier: Modifier = Modifier,
) {
  if (activeBucket != null) {
    BackHandler { onCloseBucket() }
    val bucketFiles = StorageRepository.filterQuickCleanBucket(allFiles, activeBucket)
    QuickCleanBucketDetailView(
      bucket = activeBucket,
      files = bucketFiles,
      selectedFileIds = selectedFileIds,
      onBack = onCloseBucket,
      onToggleFile = onToggleFile,
      onToggleSelectAll = { onToggleSelectAll(bucketFiles) },
      onSelectSuggestedCopies = { onSelectSuggestedCopies(bucketFiles) },
      onClearSelection = onClearSelection,
      onRequestDelete = onRequestDelete,
      modifier = modifier,
    )
    return
  }

  val screenshots = StorageRepository.filterQuickCleanBucket(allFiles, QuickCleanBucket.OLD_SCREENSHOTS)
  val downloads = StorageRepository.filterQuickCleanBucket(allFiles, QuickCleanBucket.DOWNLOADS_CLUTTER)
  val whatsappMedia = StorageRepository.filterQuickCleanBucket(allFiles, QuickCleanBucket.WHATSAPP_MEDIA)
  val duplicates = StorageRepository.filterQuickCleanBucket(allFiles, QuickCleanBucket.POSSIBLE_DUPLICATES)

  LazyColumn(
    modifier = modifier.fillMaxSize().background(AnthiBackground),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Column {
        Text(
          text = "Limpieza Rápida",
          style = MaterialTheme.typography.headlineMedium,
          color = AnthiTextPrimary,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = "Revisa categorías habituales antes de eliminar. Ningún archivo se borra sin tu confirmación.",
          style = MaterialTheme.typography.bodyMedium,
          color = AnthiTextSecondary,
        )
      }
    }

    item {
      QuickCleanBucketCard(
        bucket = QuickCleanBucket.WHATSAPP_MEDIA,
        icon = Icons.Filled.PermMedia,
        accentColor = AnthiEmerald,
        accentBg = AnthiEmeraldDim,
        filesCount = whatsappMedia.size,
        totalBytes = whatsappMedia.sumOf { it.sizeBytes },
        onClick = { onOpenBucket(QuickCleanBucket.WHATSAPP_MEDIA) },
      )
    }

    item {
      QuickCleanBucketCard(
        bucket = QuickCleanBucket.OLD_SCREENSHOTS,
        icon = Icons.Filled.Screenshot,
        accentColor = AnthiEmerald,
        accentBg = AnthiEmeraldDim,
        filesCount = screenshots.size,
        totalBytes = screenshots.sumOf { it.sizeBytes },
        onClick = { onOpenBucket(QuickCleanBucket.OLD_SCREENSHOTS) },
      )
    }

    item {
      QuickCleanBucketCard(
        bucket = QuickCleanBucket.DOWNLOADS_CLUTTER,
        icon = Icons.Filled.Download,
        accentColor = AnthiCyan,
        accentBg = AnthiCyanDim,
        filesCount = downloads.size,
        totalBytes = downloads.sumOf { it.sizeBytes },
        onClick = { onOpenBucket(QuickCleanBucket.DOWNLOADS_CLUTTER) },
      )
    }

    item {
      QuickCleanBucketCard(
        bucket = QuickCleanBucket.POSSIBLE_DUPLICATES,
        icon = Icons.Filled.ContentCopy,
        accentColor = AnthiAmber,
        accentBg = AnthiAmberDim,
        filesCount = duplicates.size,
        totalBytes = duplicates.sumOf { it.sizeBytes },
        onClick = { onOpenBucket(QuickCleanBucket.POSSIBLE_DUPLICATES) },
      )
    }

    item {
      Spacer(modifier = Modifier.height(4.dp))
      Surface(
        color = AnthiSurface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, AnthiBorder),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
          Text(
            text = "Caché individual de aplicaciones",
            style = MaterialTheme.typography.titleMedium,
            color = AnthiTextPrimary,
          )
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text =
              "Android protege los cachés privados de otras apps por seguridad. Puedes vaciarlos directamente desde los ajustes oficiales del sistema.",
            style = MaterialTheme.typography.bodyMedium,
            color = AnthiTextSecondary,
          )
          Spacer(modifier = Modifier.height(12.dp))
          OutlinedButton(
            onClick = onOpenSystemAppManager,
            border = BorderStroke(1.dp, AnthiCyan.copy(alpha = 0.7f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = AnthiCyan),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("open_system_apps_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.SettingsApplications,
              contentDescription = null,
              modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = stringResource(R.string.action_open_system_apps),
              fontWeight = FontWeight.SemiBold,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun QuickCleanBucketCard(
  bucket: QuickCleanBucket,
  icon: ImageVector,
  accentColor: Color,
  accentBg: Color,
  filesCount: Int,
  totalBytes: Long,
  onClick: () -> Unit,
) {
  Surface(
    color = AnthiSurface,
    shape = RoundedCornerShape(20.dp),
    border = BorderStroke(1.dp, AnthiBorder),
    modifier =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(20.dp))
        .clickable(onClick = onClick)
        .testTag("quick_card_${bucket.name}"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        modifier =
          Modifier.size(50.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(accentBg.copy(alpha = 0.55f)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = accentColor,
          modifier = Modifier.size(26.dp),
        )
      }

      Spacer(modifier = Modifier.width(14.dp))

      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = bucket.title,
          style = MaterialTheme.typography.titleMedium,
          color = AnthiTextPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
          text = bucket.subtitle,
          style = MaterialTheme.typography.bodyMedium,
          color = AnthiTextSecondary,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Surface(
            color = AnthiSurfaceElevated,
            shape = RoundedCornerShape(8.dp),
          ) {
            Text(
              text = "$filesCount archivo(s)",
              style = MaterialTheme.typography.labelSmall,
              color = AnthiTextPrimary,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
          }
          Text(
            text = StorageRepository.formatBytes(totalBytes),
            fontFamily = JetBrainsMono,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            color = accentColor,
          )
        }
      }

      Icon(
        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
        contentDescription = "Abrir ${bucket.title}",
        tint = AnthiTextMuted,
      )
    }
  }
}

@Composable
private fun QuickCleanBucketDetailView(
  bucket: QuickCleanBucket,
  files: List<CleanableFile>,
  selectedFileIds: Set<String>,
  onBack: () -> Unit,
  onToggleFile: (String) -> Unit,
  onToggleSelectAll: () -> Unit,
  onSelectSuggestedCopies: () -> Unit,
  onClearSelection: () -> Unit,
  onRequestDelete: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val selectedFiles = files.filter { it.id in selectedFileIds }
  val selectedBytes = selectedFiles.sumOf { it.sizeBytes }
  val allSelected = files.isNotEmpty() && files.all { it.id in selectedFileIds }

  Box(modifier = modifier.fillMaxSize().background(AnthiBackground)) {
    Column(modifier = Modifier.fillMaxSize()) {
      Surface(
        color = AnthiSurface,
        border = BorderStroke(1.dp, AnthiBorder.copy(alpha = 0.6f)),
      ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
              IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("quick_detail_back_button"),
              ) {
                Icon(
                  imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                  contentDescription = "Volver",
                  tint = AnthiTextPrimary,
                )
              }
              Column {
                Text(
                  text = bucket.title,
                  style = MaterialTheme.typography.titleMedium,
                  color = AnthiTextPrimary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text =
                    "${files.size} archivo(s) • ${StorageRepository.formatBytes(files.sumOf { it.sizeBytes })}",
                  style = MaterialTheme.typography.labelSmall,
                  color = AnthiTextSecondary,
                )
              }
            }

            if (files.isNotEmpty()) {
              TextButton(onClick = onToggleSelectAll) {
                Text(
                  text =
                    if (allSelected) stringResource(R.string.action_deselect_all)
                    else stringResource(R.string.action_select_all),
                  color = AnthiEmerald,
                )
              }
            }
          }

          if (bucket == QuickCleanBucket.WHATSAPP_MEDIA) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(
                imageVector = Icons.Filled.Shield,
                contentDescription = null,
                tint = AnthiEmerald,
                modifier = Modifier.size(16.dp),
              )
              Text(
                text = "Solo multimedia de WhatsApp • Chats (Databases) y copias (Backups) protegidos",
                style = MaterialTheme.typography.labelSmall,
                color = AnthiEmerald,
              )
            }
          }

          if (bucket == QuickCleanBucket.POSSIBLE_DUPLICATES && files.any { it.isSuggestedCopy }) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
              horizontalArrangement = Arrangement.End,
            ) {
              OutlinedButton(
                onClick = onSelectSuggestedCopies,
                border = BorderStroke(1.dp, AnthiAmber.copy(alpha = 0.7f)),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.testTag("select_suggested_copies_button"),
              ) {
                Text(
                  text = "Marcar solo copias sugeridas",
                  style = MaterialTheme.typography.labelMedium,
                  color = AnthiAmber,
                )
              }
            }
          }
        }
      }

      if (files.isEmpty()) {
        Column(
          modifier = Modifier.fillMaxSize().padding(32.dp),
          verticalArrangement = Arrangement.Center,
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Icon(
            imageVector = Icons.Filled.CheckCircle,
            contentDescription = null,
            tint = AnthiEmerald,
            modifier = Modifier.size(54.dp),
          )
          Spacer(modifier = Modifier.height(14.dp))
          Text(
            text = "¡Todo despejado!",
            style = MaterialTheme.typography.titleLarge,
            color = AnthiTextPrimary,
          )
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text = bucket.emptyMessage,
            style = MaterialTheme.typography.bodyMedium,
            color = AnthiTextSecondary,
            textAlign = TextAlign.Center,
          )
        }
      } else {
        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          contentPadding =
            PaddingValues(
              start = 16.dp,
              end = 16.dp,
              top = 12.dp,
              bottom = if (selectedFiles.isNotEmpty()) 96.dp else 16.dp,
            ),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          items(files, key = { it.id }) { file ->
            FileItemRow(
              file = file,
              isSelected = file.id in selectedFileIds,
              showDuplicateBadge = bucket == QuickCleanBucket.POSSIBLE_DUPLICATES,
              onToggle = { onToggleFile(file.id) },
            )
          }
        }
      }
    }

    FloatingSelectionDeleteBar(
      selectedCount = selectedFiles.size,
      selectedBytes = selectedBytes,
      onClearSelection = onClearSelection,
      onRequestDelete = onRequestDelete,
      modifier = Modifier.align(Alignment.BottomCenter),
    )
  }
}
