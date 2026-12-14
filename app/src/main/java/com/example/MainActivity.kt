package com.example

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.core.app.ActivityCompat
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import android.content.ContextWrapper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.StorageRepository
import com.example.model.AppTab
import com.example.model.QuickCleanBucket
import com.example.model.SizeFilter
import com.example.ui.CleanAnthiViewModel
import com.example.ui.components.CleanAnthiBottomBar
import com.example.ui.components.CleanAnthiHeader
import com.example.ui.components.CleaningSweepOverlay
import com.example.ui.components.ConfirmPermanentDeleteDialog
import com.example.ui.components.LocalPrivacyPolicyDialog
import com.example.ui.screens.HeavyFilesScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.QuickCleanScreen
import com.example.ui.theme.AnthiBackground
import com.example.ui.theme.AnthiSkyLight
import com.example.ui.theme.AnthiSurfaceElevated
import com.example.ui.theme.AnthiTextPrimary
import com.example.ui.theme.CleanAnthiTheme

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
    )
    setContent {
      CleanAnthiTheme {
        CleanAnthiApp()
      }
    }
  }
}

@Composable
fun CleanAnthiApp(viewModel: CleanAnthiViewModel = viewModel()) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val snackbarHostState = remember { SnackbarHostState() }

  val folderPickerLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.OpenDocumentTree(),
      onResult = { uri -> viewModel.onFolderTreeGranted(uri) },
    )

  val activity = remember(context) { context.findActivity() }
  val lifecycleOwner = LocalLifecycleOwner.current
  var askedPermissionsOnLaunch by rememberSaveable { mutableStateOf(false) }
  var showPrivacyDialog by rememberSaveable { mutableStateOf(false) }

  val permissionsLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.RequestMultiplePermissions(),
      onResult = { results ->
        val canShowRationale =
          activity != null &&
            viewModel.requiredStoragePermissions().any { perm ->
              ActivityCompat.shouldShowRequestPermissionRationale(activity, perm)
            }
        viewModel.onPermissionsResult(results, canShowRationale)
      },
    )

  val mediaDeleteLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.StartIntentSenderForResult(),
      onResult = { activityResult ->
        viewModel.onMediaDeleteConfirmed(activityResult.resultCode == Activity.RESULT_OK)
      },
    )

  LaunchedEffect(lifecycleOwner) {
    lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
      viewModel.onAppResumed()
      if (!askedPermissionsOnLaunch && !viewModel.hasAllMediaPermissions()) {
        askedPermissionsOnLaunch = true
        permissionsLauncher.launch(viewModel.permissionsToRequestOnScan())
      }
    }
  }

  LaunchedEffect(uiState.pendingMediaDeleteSender) {
    val sender = uiState.pendingMediaDeleteSender ?: return@LaunchedEffect
    mediaDeleteLauncher.launch(IntentSenderRequest.Builder(sender).build())
  }

  LaunchedEffect(uiState.statusMessage) {
    val msg = uiState.statusMessage
    if (!msg.isNullOrBlank()) {
      snackbarHostState.showSnackbar(msg)
      viewModel.dismissStatusMessage()
    }
  }

  val heavyFiles = remember(uiState.allFiles, uiState.sizeFilter, uiState.typeFilter) {
    viewModel.filteredHeavyFiles(uiState)
  }

  val heavyBadgeCount = remember(uiState.allFiles) {
    uiState.allFiles.count { it.sizeBytes >= SizeFilter.ALL_10MB.minBytes }
  }

  val quickBadgeCount = remember(uiState.allFiles) {
    val screenshots =
      StorageRepository.filterQuickCleanBucket(uiState.allFiles, QuickCleanBucket.OLD_SCREENSHOTS)
    val downloads =
      StorageRepository.filterQuickCleanBucket(uiState.allFiles, QuickCleanBucket.DOWNLOADS_CLUTTER)
    val whatsapp =
      StorageRepository.filterQuickCleanBucket(uiState.allFiles, QuickCleanBucket.WHATSAPP_MEDIA)
    val duplicates =
      StorageRepository.filterQuickCleanBucket(uiState.allFiles, QuickCleanBucket.POSSIBLE_DUPLICATES)
    (screenshots + downloads + whatsapp + duplicates).distinctBy { it.id }.size
  }

  Scaffold(
    modifier = Modifier.fillMaxSize().background(AnthiBackground),
    containerColor = AnthiBackground,
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    topBar = {
      CleanAnthiHeader(
        onOpenPrivacyPolicy = { showPrivacyDialog = true },
      )
    },
    bottomBar = {
      CleanAnthiBottomBar(
        currentTab = uiState.currentTab,
        heavyBadgeCount = heavyBadgeCount,
        quickBadgeCount = quickBadgeCount,
        onSelectTab = viewModel::setTab,
      )
    },
    snackbarHost = {
      SnackbarHost(hostState = snackbarHostState) { data ->
        Snackbar(
          snackbarData = data,
          containerColor = AnthiSurfaceElevated,
          contentColor = AnthiTextPrimary,
          actionColor = AnthiSkyLight,
        )
      }
    },
  ) { innerPadding ->
    Box(
      modifier = Modifier.fillMaxSize().padding(innerPadding).background(AnthiBackground),
      contentAlignment = Alignment.TopCenter,
    ) {
      Box(modifier = Modifier.fillMaxSize().widthIn(max = 720.dp)) {
        Crossfade(targetState = uiState.currentTab, label = "tab_crossfade") { tab ->
          when (tab) {
            AppTab.HOME ->
              HomeScreen(
                uiState = uiState,
                onScanClick = {
                  if (!viewModel.hasAllMediaPermissions()) {
                    permissionsLauncher.launch(viewModel.permissionsToRequestOnScan())
                  } else {
                    viewModel.refreshStorage(animate = true)
                  }
                },
                onRequestPermissionsClick = {
                  permissionsLauncher.launch(viewModel.permissionsToRequestOnScan())
                },
                onConnectFolderClick = { folderPickerLauncher.launch(null) },
                onDisconnectFolder = viewModel::disconnectFolder,
                onOpenHeavyCategory = viewModel::openCategoryInHeavy,
                onOpenWhatsAppClean = viewModel::openWhatsAppQuickClean,
                onOpenQuickClean = { viewModel.setTab(AppTab.QUICK_CLEAN) },
                onOpenPrivacyPolicy = { showPrivacyDialog = true },
              )
            AppTab.HEAVY_FILES ->
              HeavyFilesScreen(
                filteredFiles = heavyFiles,
                totalScannedCount = uiState.allFiles.size,
                selectedFileIds = uiState.selectedFileIds,
                sizeFilter = uiState.sizeFilter,
                typeFilter = uiState.typeFilter,
                onSelectSizeFilter = viewModel::setSizeFilter,
                onSelectTypeFilter = viewModel::setTypeFilter,
                onToggleFile = viewModel::toggleFileSelection,
                onToggleSelectAll = viewModel::toggleSelectAll,
                onClearSelection = viewModel::clearSelection,
                onRequestDelete = {
                  if (!viewModel.hasMediaPermissions()) {
                    permissionsLauncher.launch(viewModel.permissionsToRequestOnScan())
                  } else {
                    viewModel.requestDeleteSelected()
                  }
                },
                onScanRealClick = {
                  if (!viewModel.hasAllMediaPermissions()) {
                    permissionsLauncher.launch(viewModel.permissionsToRequestOnScan())
                  } else {
                    viewModel.refreshStorage(animate = true)
                  }
                },
              )
            AppTab.QUICK_CLEAN ->
              QuickCleanScreen(
                allFiles = uiState.allFiles,
                activeBucket = uiState.activeQuickCleanBucket,
                selectedFileIds = uiState.selectedFileIds,
                onOpenBucket = viewModel::openQuickCleanBucket,
                onCloseBucket = viewModel::closeQuickCleanBucket,
                onToggleFile = viewModel::toggleFileSelection,
                onToggleSelectAll = viewModel::toggleSelectAll,
                onSelectSuggestedCopies = viewModel::selectSuggestedCopies,
                onClearSelection = viewModel::clearSelection,
                onRequestDelete = {
                  if (!viewModel.hasMediaPermissions()) {
                    permissionsLauncher.launch(viewModel.requiredStoragePermissions())
                  } else {
                    viewModel.requestDeleteSelected()
                  }
                },
                onOpenSystemAppManager = { openSystemStorageSettings(context) },
              )
          }
        }
      }
    }
  }

  if (uiState.pendingDeleteIds.isNotEmpty()) {
    val pendingFiles = uiState.allFiles.filter { it.id in uiState.pendingDeleteIds }
    ConfirmPermanentDeleteDialog(
      count = pendingFiles.size,
      totalBytes = pendingFiles.sumOf { it.sizeBytes },
      isDeleting = uiState.isDeleting,
      onConfirm = viewModel::confirmDelete,
      onDismiss = viewModel::cancelDelete,
    )
  }

  CleaningSweepOverlay(
    visible = uiState.isDeleting && uiState.pendingMediaDeleteSender == null,
    progress = uiState.deleteProgress,
    processedCount = uiState.deleteProcessedCount,
    totalCount = uiState.deleteTotalCount,
  )

  if (showPrivacyDialog) {
    LocalPrivacyPolicyDialog(
      onDismiss = { showPrivacyDialog = false },
    )
  }
}

private tailrec fun Context.findActivity(): Activity? =
  when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
  }

private fun openSystemStorageSettings(context: Context) {
  val candidates =
    buildList {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        add(Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS))
      }
      add(Intent(Settings.ACTION_MANAGE_ALL_APPLICATIONS_SETTINGS))
      add(Intent(Settings.ACTION_APPLICATION_SETTINGS))
      add(Intent(Settings.ACTION_SETTINGS))
    }

  for (intent in candidates) {
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (intent.resolveActivity(context.packageManager) != null) {
      context.startActivity(intent)
      return
    }
  }
}

