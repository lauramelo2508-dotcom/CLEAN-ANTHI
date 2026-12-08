package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.FilterListOff
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.StorageRepository
import com.example.model.CleanableFile
import com.example.model.SizeFilter
import com.example.model.TypeFilter
import com.example.ui.components.FileItemRow
import com.example.ui.components.FloatingSelectionDeleteBar
import com.example.ui.theme.AnthiAmber
import com.example.ui.theme.AnthiBackground
import com.example.ui.theme.AnthiBorder
import com.example.ui.theme.AnthiCyan
import com.example.ui.theme.AnthiCyanDim
import com.example.ui.theme.AnthiEmerald
import com.example.ui.theme.AnthiEmeraldDim
import com.example.ui.theme.AnthiSurface
import com.example.ui.theme.AnthiTextMuted
import com.example.ui.theme.AnthiTextPrimary
import com.example.ui.theme.AnthiTextSecondary

@Composable
fun HeavyFilesScreen(
  filteredFiles: List<CleanableFile>,
  totalScannedCount: Int,
  selectedFileIds: Set<String>,
  sizeFilter: SizeFilter,
  typeFilter: TypeFilter,
  onSelectSizeFilter: (SizeFilter) -> Unit,
  onSelectTypeFilter: (TypeFilter) -> Unit,
  onToggleFile: (String) -> Unit,
  onToggleSelectAll: (List<CleanableFile>) -> Unit,
  onClearSelection: () -> Unit,
  onRequestDelete: () -> Unit,
  onConnectFolderClick: () -> Unit,
  onEnableDemoMode: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val selectedFiles = filteredFiles.filter { it.id in selectedFileIds }
  val selectedBytes = selectedFiles.sumOf { it.sizeBytes }
  val allVisibleSelected =
    filteredFiles.isNotEmpty() && filteredFiles.all { it.id in selectedFileIds }

  Box(modifier = modifier.fillMaxSize().background(AnthiBackground)) {
    Column(modifier = Modifier.fillMaxSize()) {
      // Filters header
      Surface(
        color = AnthiSurface.copy(alpha = 0.75f),
        border = BorderStroke(1.dp, AnthiBorder.copy(alpha = 0.5f)),
      ) {
        Column(modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 10.dp)) {
          LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            items(SizeFilter.entries) { filter ->
              val selected = filter == sizeFilter
              FilterChip(
                selected = selected,
                onClick = { onSelectSizeFilter(filter) },
                label = { Text(text = filter.label) },
                colors =
                  FilterChipDefaults.filterChipColors(
                    selectedContainerColor = AnthiCyanDim,
                    selectedLabelColor = AnthiCyan,
                    containerColor = AnthiSurface,
                    labelColor = AnthiTextSecondary,
                  ),
                border =
                  FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = selected,
                    borderColor = AnthiBorder,
                    selectedBorderColor = AnthiCyan.copy(alpha = 0.7f),
                  ),
                modifier = Modifier.testTag("size_filter_${filter.name}"),
              )
            }
          }

          LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            items(TypeFilter.entries) { filter ->
              val selected = filter == typeFilter
              FilterChip(
                selected = selected,
                onClick = { onSelectTypeFilter(filter) },
                label = { Text(text = filter.label) },
                colors =
                  FilterChipDefaults.filterChipColors(
                    selectedContainerColor = AnthiEmeraldDim,
                    selectedLabelColor = AnthiEmerald,
                    containerColor = AnthiSurface,
                    labelColor = AnthiTextSecondary,
                  ),
                border =
                  FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = selected,
                    borderColor = AnthiBorder,
                    selectedBorderColor = AnthiEmerald.copy(alpha = 0.7f),
                  ),
                modifier = Modifier.testTag("type_filter_${filter.name}"),
              )
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            val totalFilteredBytes = filteredFiles.sumOf { it.sizeBytes }
            Text(
              text =
                "${filteredFiles.size} archivo(s) • ${StorageRepository.formatBytes(totalFilteredBytes)}",
              style = MaterialTheme.typography.labelMedium,
              color = AnthiTextSecondary,
            )

            if (filteredFiles.isNotEmpty()) {
              TextButton(
                onClick = { onToggleSelectAll(filteredFiles) },
                modifier = Modifier.testTag("select_all_heavy_button"),
              ) {
                Icon(
                  imageVector = Icons.Filled.CheckBox,
                  contentDescription = null,
                  tint = AnthiEmerald,
                  modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                  text =
                    if (allVisibleSelected) stringResource(R.string.action_deselect_all)
                    else stringResource(R.string.action_select_all),
                  color = AnthiEmerald,
                  fontWeight = FontWeight.SemiBold,
                )
              }
            }
          }
        }
      }

      if (filteredFiles.isEmpty()) {
        HeavyFilesEmptyState(
          hasAnyScannedFiles = totalScannedCount > 0,
          onResetFilters = {
            onSelectSizeFilter(SizeFilter.ALL_10MB)
            onSelectTypeFilter(TypeFilter.ALL)
          },
          onConnectFolderClick = onConnectFolderClick,
          onEnableDemoMode = onEnableDemoMode,
        )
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
          items(filteredFiles, key = { it.id }) { file ->
            FileItemRow(
              file = file,
              isSelected = file.id in selectedFileIds,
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

@Composable
private fun HeavyFilesEmptyState(
  hasAnyScannedFiles: Boolean,
  onResetFilters: () -> Unit,
  onConnectFolderClick: () -> Unit,
  onEnableDemoMode: () -> Unit,
) {
  Column(
    modifier = Modifier.fillMaxSize().padding(32.dp),
    verticalArrangement = Arrangement.Center,
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Icon(
      imageVector = if (hasAnyScannedFiles) Icons.Filled.FilterListOff else Icons.Filled.Storage,
      contentDescription = null,
      tint = AnthiTextMuted,
      modifier = Modifier.size(52.dp),
    )
    Spacer(modifier = Modifier.height(14.dp))
    Text(
      text =
        if (hasAnyScannedFiles) "Sin archivos con este filtro"
        else "Aún no hay carpetas conectadas",
      style = MaterialTheme.typography.titleLarge,
      color = AnthiTextPrimary,
      textAlign = TextAlign.Center,
    )
    Spacer(modifier = Modifier.height(8.dp))
    Text(
      text =
        if (hasAnyScannedFiles) {
          "Prueba reduciendo el límite de tamaño o seleccionando todos los tipos de archivo."
        } else {
          "Conecta Download, DCIM o Movies para analizar archivos reales de tu dispositivo, o prueba los filtros con datos de ejemplo."
        },
      style = MaterialTheme.typography.bodyMedium,
      color = AnthiTextSecondary,
      textAlign = TextAlign.Center,
    )
    Spacer(modifier = Modifier.height(20.dp))

    if (hasAnyScannedFiles) {
      Button(
        onClick = onResetFilters,
        colors = ButtonDefaults.buttonColors(containerColor = AnthiCyan, contentColor = Color(0xFF042630)),
        shape = RoundedCornerShape(12.dp),
      ) {
        Text(text = "Restablecer filtros")
      }
    } else {
      Button(
        onClick = onConnectFolderClick,
        colors = ButtonDefaults.buttonColors(containerColor = AnthiCyan, contentColor = Color(0xFF042630)),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Icon(imageVector = Icons.Filled.CreateNewFolder, contentDescription = null)
        Spacer(modifier = Modifier.width(8.dp))
        Text(text = stringResource(R.string.action_connect_folder))
      }
      Spacer(modifier = Modifier.height(10.dp))
      OutlinedButton(
        onClick = onEnableDemoMode,
        border = BorderStroke(1.dp, AnthiAmber.copy(alpha = 0.65f)),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Icon(imageVector = Icons.Filled.Science, contentDescription = null, tint = AnthiAmber)
        Spacer(modifier = Modifier.width(8.dp))
        Text(text = stringResource(R.string.action_load_demo), color = AnthiAmber)
      }
    }
  }
}
