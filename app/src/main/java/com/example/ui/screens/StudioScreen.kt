package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.LiveVoiceStatus
import com.example.ai.RegisteredUiAction
import com.example.animation.CharacterAction
import com.example.auth.AuthManager
import com.example.engine.GridStyle
import com.example.engine.PerformanceStats
import com.example.engine.ViewPreset
import com.example.io.FileExportHelper
import com.example.model3d.ObjectMode
import com.example.physics.ParticlePreset
import com.example.physics.WeatherPreset
import com.example.rigging.RigPreset
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.viewmodel.StudioViewModel
import kotlinx.coroutines.launch

@Composable
fun StudioScreen(
  viewModel: StudioViewModel,
  onBackToHome: () -> Unit = {},
  onOpenVideoEditor: () -> Unit = {},
  onOpenGameDev: () -> Unit = {},
  onOpenTextStudio: () -> Unit = {},
  onOpenStickerStudio: () -> Unit = {},
  onOpenColorGrading: () -> Unit = {},
  onOpenEnvironmentStudio: () -> Unit = {},
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val palette = LocalStudioPalette.current

  val objects by viewModel.objects.collectAsStateWithLifecycle()
  val selectedObjectId by viewModel.selectedObjectId.collectAsStateWithLifecycle()
  val selectedObjectIds by viewModel.selectedObjectIds.collectAsStateWithLifecycle()
  val workspace by viewModel.workspace.collectAsStateWithLifecycle()
  val objectMode by viewModel.objectMode.collectAsStateWithLifecycle()
  val selectionMode by viewModel.selectionMode.collectAsStateWithLifecycle()
  val shadingMode by viewModel.shadingMode.collectAsStateWithLifecycle()
  val gizmoMode by viewModel.gizmoMode.collectAsStateWithLifecycle()
  val isKnifeToolActive by viewModel.isKnifeToolActive.collectAsStateWithLifecycle()
  val proportionalEnabled by viewModel.proportionalEnabled.collectAsStateWithLifecycle()
  val motionPathPoints by viewModel.motionPathPoints.collectAsStateWithLifecycle()
  val isPropertiesOpen by viewModel.isPropertiesOpen.collectAsStateWithLifecycle()
  val armature by viewModel.armature.collectAsStateWithLifecycle()
  val canUndo by viewModel.canUndo.collectAsStateWithLifecycle()
  val canRedo by viewModel.canRedo.collectAsStateWithLifecycle()
  val undoHistoryLabels by viewModel.undoHistoryLabels.collectAsStateWithLifecycle()
  val redoHistoryLabels by viewModel.redoHistoryLabels.collectAsStateWithLifecycle()
  val checkpoints by viewModel.checkpoints.collectAsStateWithLifecycle()
  val statusMsg by viewModel.statusMessage.collectAsStateWithLifecycle()
  val worldSettings by viewModel.worldSettings.collectAsStateWithLifecycle()
  val performanceStats by viewModel.performanceStats.collectAsStateWithLifecycle()
  val storageStats by viewModel.storageStats.collectAsStateWithLifecycle()
  val viewportRevision by viewModel.viewportRevision.collectAsStateWithLifecycle()
  val particlesSnapshot by viewModel.particlesSnapshot.collectAsStateWithLifecycle()
  val currentProjectName by viewModel.currentProjectName.collectAsStateWithLifecycle()
  val savedProjects by viewModel.savedProjects.collectAsStateWithLifecycle()
  val roomProjects by viewModel.roomProjects.collectAsStateWithLifecycle()
  val cloudProjects by viewModel.cloudProjects.collectAsStateWithLifecycle()
  val isCloudSyncing by viewModel.isCloudSyncing.collectAsStateWithLifecycle()
  val cloudSyncError by viewModel.cloudSyncError.collectAsStateWithLifecycle()
  val authState by AuthManager.userState.collectAsStateWithLifecycle()
  val hasPendingRecovery by viewModel.hasPendingRecovery.collectAsStateWithLifecycle()
  val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
  val isInitializing by viewModel.isInitializing.collectAsStateWithLifecycle()

  val aiSettings by viewModel.aiSettings.collectAsStateWithLifecycle()
  val isAiGenerating by viewModel.isAiGenerating.collectAsStateWithLifecycle()
  val aiError by viewModel.aiError.collectAsStateWithLifecycle()
  val aiConnectionResult by viewModel.aiConnectionResult.collectAsStateWithLifecycle()
  val aiAssistantAnswer by viewModel.aiAssistantAnswer.collectAsStateWithLifecycle()
  val aiSceneCommandSummary by viewModel.aiSceneCommandSummary.collectAsStateWithLifecycle()
  val aiMeshReport by viewModel.aiMeshReport.collectAsStateWithLifecycle()

  val liveVoiceStatus by viewModel.liveVoiceStatus.collectAsStateWithLifecycle()
  val liveVoiceError by viewModel.liveVoiceError.collectAsStateWithLifecycle()
  val liveVoiceTranscripts by viewModel.liveVoiceTranscripts.collectAsStateWithLifecycle()
  val liveVoiceToolLogs by viewModel.liveVoiceToolLogs.collectAsStateWithLifecycle()
  val activeVoiceTool by viewModel.activeVoiceTool.collectAsStateWithLifecycle()
  val isLiveVoicePanelVisible by viewModel.isLiveVoicePanelVisible.collectAsStateWithLifecycle()

  val ecosystemAssets by viewModel.ecosystemAssets.collectAsStateWithLifecycle()
  val assetDownloadProgress by viewModel.assetDownloadProgress.collectAsStateWithLifecycle()
  val assetCdnUrl by viewModel.assetCdnUrl.collectAsStateWithLifecycle()
  val plugins by viewModel.plugins.collectAsStateWithLifecycle()

  val selectedBoneId by viewModel.selectedBoneId.collectAsStateWithLifecycle()
  val weightPaintMode by viewModel.weightPaintMode.collectAsStateWithLifecycle()
  val weightPaintSubtract by viewModel.weightPaintSubtract.collectAsStateWithLifecycle()
  val weightPaintBrushRadius by viewModel.weightPaintBrushRadius.collectAsStateWithLifecycle()
  val walkCycleConfig by viewModel.walkCycleConfig.collectAsStateWithLifecycle()
  val activeBvhClip by viewModel.activeBvhClip.collectAsStateWithLifecycle()
  val physicsWorldSettings by viewModel.physicsWorldSettings.collectAsStateWithLifecycle()
  val hairPointsSnapshot by viewModel.hairPointsSnapshot.collectAsStateWithLifecycle()
  val vfxSnapshot by viewModel.vfxSnapshot.collectAsStateWithLifecycle()
  val vfxCacheSummary by viewModel.vfxCacheSummary.collectAsStateWithLifecycle()
  val renderQueue by viewModel.renderQueue.collectAsStateWithLifecycle()
  val recordingSessionState by viewModel.recordingSessionState.collectAsStateWithLifecycle()
  val recordingConfig by viewModel.recordingConfig.collectAsStateWithLifecycle()
  val savedRecordings by viewModel.savedRecordings.collectAsStateWithLifecycle()
  val availableUpdate by viewModel.availableUpdate.collectAsStateWithLifecycle()
  val downloadState by viewModel.downloadState.collectAsStateWithLifecycle()
  val updateCheckState by viewModel.updateCheckState.collectAsStateWithLifecycle()
  val autoCheckEnabled by viewModel.autoCheckEnabled.collectAsStateWithLifecycle()
  val wifiOnlyDownload by viewModel.wifiOnlyDownload.collectAsStateWithLifecycle()
  val showUpdateCenter by viewModel.showUpdateCenter.collectAsStateWithLifecycle()
  val sceneCameras by viewModel.sceneCameras.collectAsStateWithLifecycle()
  val activeCameraId by viewModel.activeCameraId.collectAsStateWithLifecycle()
  val lastGlbImportReport by viewModel.lastGlbImportReport.collectAsStateWithLifecycle()
  val motionPaths by viewModel.motionPaths.collectAsStateWithLifecycle()
  val behaviorConfigs by viewModel.behaviorConfigs.collectAsStateWithLifecycle()
  val isBehaviorLivePlaying by viewModel.isBehaviorLivePlaying.collectAsStateWithLifecycle()
  val compositorRevision by viewModel.compositorRevision.collectAsStateWithLifecycle()
  val selectedVehicleState by viewModel.selectedVehicleState.collectAsStateWithLifecycle()
  val hasActiveCloth by viewModel.hasActiveCloth.collectAsStateWithLifecycle()

  var showRenderDialog by remember { mutableStateOf(false) }
  var showExportDialog by remember { mutableStateOf(false) }
  var showAiDialog by remember { mutableStateOf(false) }
  var showSaveDialog by remember { mutableStateOf(false) }
  var showLoadDialog by remember { mutableStateOf(false) }
  var showAssetStoreDialog by remember { mutableStateOf(false) }
  var showAssetLibraryDialog by remember { mutableStateOf(false) }
  var initialAssetLibraryTab by remember { mutableStateOf(AssetLibraryTab.HUMANS) }
  var showCharacterStudioDialog by remember { mutableStateOf(false) }
  var showCharacterLibraryDialog by remember { mutableStateOf(false) }
  var showVehicleStudioDialog by remember { mutableStateOf(false) }
  var showPluginDialog by remember { mutableStateOf(false) }
  var showMeshDiagnostics by remember { mutableStateOf(false) }
  var showMeshMeasure by remember { mutableStateOf(false) }
  var show3dTextDialog by remember { mutableStateOf(false) }
  var showVideoStudioDialog by remember { mutableStateOf(false) }
  var showPdfReaderDialog by remember { mutableStateOf(false) }
  var showRiggingStudioDialog by remember { mutableStateOf(false) }
  var showMotionStudioDialog by remember { mutableStateOf(false) }
  var showPhysicsStudioDialog by remember { mutableStateOf(false) }
  var showDestructionStudioDialog by remember { mutableStateOf(false) }
  var showDiagnosticsDialog by remember { mutableStateOf(false) }
  var showSettingsDialog by remember { mutableStateOf(false) }
  var showAuthDialog by remember { mutableStateOf(false) }
  var showRecordingLibraryDialog by remember { mutableStateOf(false) }
  var showShortcutsDialog by remember { mutableStateOf(false) }
  var showQuickGeometryBrowser by remember { mutableStateOf(false) }
  var showGeometryBrowserDialog by remember { mutableStateOf(false) }
  var showCameraStudioDialog by remember { mutableStateOf(false) }
  var showFurStudioDialog by remember { mutableStateOf(false) }
  var showUvEditorDialog by remember { mutableStateOf(false) }
  var showViewportContextMenu by remember { mutableStateOf(false) }
  var showDeleteArmatureConfirm by remember { mutableStateOf(false) }
  var showOverlaysMenu by remember { mutableStateOf(false) }
  var showHistoryDialog by remember { mutableStateOf(false) }
  var showMassiveExpansionDialog by remember { mutableStateOf(false) }
  var showUniversalSearchDialog by remember { mutableStateOf(false) }
  var showUserManualDialog by remember { mutableStateOf(false) }
  var showEnvQuickStrip by remember { mutableStateOf(true) }
  var showPinnedTimeline by remember { mutableStateOf(false) }
  var currentIsWideScreen by remember { mutableStateOf(false) }
  var pipPreviewBitmap by remember { mutableStateOf<Bitmap?>(null) }
  var pendingImageHint by remember { mutableStateOf("") }
  var exportDialogTitle by remember { mutableStateOf("Export Wavefront OBJ") }
  var exportFormatName by remember { mutableStateOf("Wavefront (.OBJ)") }
  var exportFileContent by remember { mutableStateOf("") }
  val focusRequester = remember { FocusRequester() }

  val showCameraPip = worldSettings.overlays.showCameraObjects &&
    !viewModel.camera.isCameraViewActive &&
    sceneCameras.isNotEmpty() &&
    !worldSettings.fullscreenMode

  DisposableEffect(Unit) {
    onDispose {
      pipPreviewBitmap?.let { if (!it.isRecycled) it.recycle() }
      pipPreviewBitmap = null
    }
  }

  LaunchedEffect(
    showCameraPip,
    activeCameraId,
    sceneCameras,
    objects,
    viewportRevision,
    worldSettings
  ) {
    if (!showCameraPip) return@LaunchedEffect
    val snap = viewModel.getRenderCameraSnapshot(useActiveSceneCamera = true)
    val bmp = FileExportHelper.renderSceneToBitmap(
      objects = objects,
      camera = snap,
      worldSettings = worldSettings,
      requestedWidth = 180,
      requestedHeight = 104,
      vfx = vfxSnapshot
    )
    pipPreviewBitmap?.let { if (!it.isRecycled) it.recycle() }
    pipPreviewBitmap = bmp
  }

  LaunchedEffect(Unit) {
    viewModel.initializeAppSession(context)
  }

  LaunchedEffect(viewportRevision) {
    if (viewportRevision > 1) {
      viewModel.scheduleAutosave(context)
    }
  }

  BackHandler {
    if (isPropertiesOpen && !currentIsWideScreen) {
      viewModel.toggleProperties()
    } else {
      scope.launch {
        viewModel.saveAutosaveNow(context)
        viewModel.saveProject(context, currentProjectName)
        onBackToHome()
      }
    }
  }

  val importModelLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument()
  ) { uri ->
    if (uri != null) {
      viewModel.importModelFromUri(context, uri)
    }
  }

  val bvhImportLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument()
  ) { uri ->
    if (uri != null) {
      viewModel.importBvhFromUri(context, uri)
    }
  }

  val animImportLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument()
  ) { uri ->
    if (uri != null) {
      val raw = runCatching {
        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
      }.getOrNull()
      if (raw != null) {
        viewModel.importAnimationJson(raw)
      } else {
        viewModel.showStatus("Unable to read animation JSON file")
      }
    }
  }

  val pickTextureLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia()
  ) { uri ->
    if (uri != null) {
      viewModel.applyCustomTextureFromUri(context, uri)
    }
  }

  val pickFloorTextureLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia()
  ) { uri ->
    if (uri != null) {
      viewModel.applyFloorTextureFromUri(context, uri)
    }
  }

  val pickImageFor3dLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia()
  ) { uri ->
    if (uri != null) {
      viewModel.generateAiFromImageUri(context, uri, pendingImageHint) {
        showAiDialog = false
      }
    }
  }

  val micPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission()
  ) { granted ->
    if (granted) {
      viewModel.startLiveVoice(context)
    } else {
      viewModel.reportLiveVoicePermissionDenied()
    }
  }

  val onToggleLiveVoiceAction: () -> Unit = {
    val isCurrentlyActive = liveVoiceStatus == LiveVoiceStatus.CONNECTING ||
      liveVoiceStatus == LiveVoiceStatus.LISTENING ||
      liveVoiceStatus == LiveVoiceStatus.SPEAKING ||
      liveVoiceStatus == LiveVoiceStatus.EXECUTING_TOOL
    if (isCurrentlyActive) {
      viewModel.stopLiveVoice()
    } else {
      val granted = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.RECORD_AUDIO
      ) == PackageManager.PERMISSION_GRANTED
      if (granted) {
        viewModel.startLiveVoice(context)
      } else {
        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
      }
    }
  }

  DisposableEffect(viewModel) {
    val screenUiActions = listOf(
      RegisteredUiAction("btn_quick_add_geometry", "Add Geometry Browser", "Toggle quick geometry primitive picker") {
        showQuickGeometryBrowser = !showQuickGeometryBrowser
      },
      RegisteredUiAction("btn_quick_add_figure", "Asset Library", "Open Realistic 3D Asset & Human Library") {
        initialAssetLibraryTab = AssetLibraryTab.HUMANS
        showAssetLibraryDialog = true
      },
      RegisteredUiAction("btn_ai_build", "AI Studio", "Open AI 3D Hub dialog") {
        showAiDialog = true
      },
      RegisteredUiAction("btn_home_in3d", "Home Dashboard", "Navigate back to Home screen") {
        onBackToHome()
      },
      RegisteredUiAction("btn_header_projects", "Projects", "Open Saved Projects browser") {
        viewModel.refreshSavedProjects(context)
        showLoadDialog = true
      },
      RegisteredUiAction("btn_mesh_diagnostics", "Mesh Check", "Open Mesh Diagnostics dialog") {
        showMeshDiagnostics = true
      },
      RegisteredUiAction("btn_mesh_measure", "Measure Mesh", "Open Mesh Measurement dialog") {
        showMeshMeasure = true
      },
      RegisteredUiAction("btn_1gb_expansion_hub", "Scene Packs", "Open Scene Expansion Packs dialog") {
        showMassiveExpansionDialog = true
      },
      RegisteredUiAction("menu_studio_environment", "Environment Studio", "Open Day/Night Environment Studio") {
        onOpenEnvironmentStudio()
      },
      RegisteredUiAction("btn_live_voice_toggle", "Live Voice Toggle", "Start or stop Gemini Live Voice") {
        onToggleLiveVoiceAction()
      },
      RegisteredUiAction("btn_live_voice_panel", "Live Voice Panel", "Toggle Live Voice transcript and log panel") {
        viewModel.setLiveVoicePanelVisible(!viewModel.isLiveVoicePanelVisible.value)
      }
    )
    viewModel.registerUiActions(screenUiActions)
    onDispose {
      viewModel.unregisterUiActions(screenUiActions.map { it.id })
    }
  }

  val selectedObj = remember(objects, selectedObjectId, viewportRevision) {
    objects.firstOrNull { it.id == selectedObjectId }
  }

  Scaffold(
    modifier = modifier
      .fillMaxSize()
      .focusRequester(focusRequester)
      .focusable()
      .onKeyEvent { event ->
        if (event.type == KeyEventType.KeyDown) {
          when {
            event.key == Key.G -> { viewModel.setGizmoMode(GizmoMode.TRANSLATE); true }
            event.key == Key.R -> { viewModel.setGizmoMode(GizmoMode.ROTATE); true }
            event.key == Key.S && !event.isCtrlPressed -> { viewModel.setGizmoMode(GizmoMode.SCALE); true }
            event.key == Key.Tab -> {
              viewModel.setObjectMode(if (objectMode == ObjectMode.EDIT) ObjectMode.OBJECT else ObjectMode.EDIT)
              true
            }
            event.key == Key.Z && event.isCtrlPressed && event.isShiftPressed -> { viewModel.redo(); true }
            event.key == Key.Z && event.isCtrlPressed -> { viewModel.undo(); true }
            event.key == Key.Delete || event.key == Key.X -> {
              if (objectMode == ObjectMode.EDIT) viewModel.deleteGeometry()
              else selectedObj?.let { viewModel.deleteObject(it) }
              true
            }
            event.key == Key.N -> { viewModel.toggleProperties(); true }
            event.key == Key.F11 -> { viewModel.toggleFullscreen(); true }
            event.key == Key.F12 -> { viewModel.takeHighResScreenshot(context); true }
            event.key == Key.NumPad1 -> { viewModel.camera.snapToPreset(ViewPreset.FRONT); true }
            event.key == Key.NumPad3 -> { viewModel.camera.snapToPreset(ViewPreset.RIGHT); true }
            event.key == Key.NumPad7 -> { viewModel.camera.snapToPreset(ViewPreset.TOP); true }
            event.key == Key.NumPad5 -> { viewModel.camera.isOrthographic = !viewModel.camera.isOrthographic; true }
            event.key == Key.NumPad0 -> { viewModel.focusSelectedObject(); true }
            else -> false
          }
        } else false
      },
    containerColor = palette.darkBase,
    contentWindowInsets = if (worldSettings.fullscreenMode) WindowInsets(0) else WindowInsets.safeDrawing
  ) { innerPadding ->
    BoxWithConstraints(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
    ) {
      val isWideScreen = maxWidth >= 680.dp
      SideEffect { currentIsWideScreen = isWideScreen }
      val isCompactHeight = maxHeight < 480.dp
      val effectiveShowCameraPip = showCameraPip &&
        !isCompactHeight &&
        !showQuickGeometryBrowser &&
        !(isPropertiesOpen && !isWideScreen)

      Column(modifier = Modifier.fillMaxSize()) {
        TopHeaderBar(
          currentWorkspace = workspace,
          onSelectWorkspace = { viewModel.setWorkspace(it) },
          currentMode = objectMode,
          onSelectMode = { viewModel.setObjectMode(it) },
          selectionMode = selectionMode,
          onSelectSelectionMode = { viewModel.setSelectionMode(it) },
          shadingMode = shadingMode,
          onSelectShadingMode = { viewModel.setShadingMode(it) },
          onFileMenuAction = { action ->
            val modelName = selectedObj?.name?.replace("\\s+".toRegex(), "_") ?: "IN3D_Model"
            when (action) {
              "new" -> viewModel.resetScene()
              "save" -> viewModel.saveProject(context)
              "save_as" -> showSaveDialog = true
              "load" -> {
                viewModel.refreshSavedProjects(context)
                showLoadDialog = true
              }
              "import_model" -> importModelLauncher.launch(arrayOf("*/*"))
              "export_glb" -> scope.launch {
                val bytes = viewModel.exportGlbBytesAsync()
                val saved = FileExportHelper.saveBinaryFileToDownloads(context, "$modelName.glb", "model/gltf-binary", bytes)
                viewModel.showStatus(
                  if (saved) "Exported $modelName.glb (${bytes.size / 1024}KB) to Downloads/IN3D_Studio" else "Failed to export GLB"
                )
              }
              "export_gltf" -> scope.launch {
                val content = viewModel.exportGltfJsonAsync()
                val saved = FileExportHelper.saveTextFileToDownloads(context, "$modelName.gltf", content)
                exportDialogTitle = "Export glTF 2.0 (.glTF)"
                exportFormatName = "Embedded glTF 2.0 (.glTF)"
                exportFileContent = content
                showExportDialog = true
                viewModel.showStatus(if (saved) "Saved $modelName.gltf to Downloads/IN3D_Studio" else "Ready to copy glTF")
              }
              "export_ply" -> scope.launch {
                val content = viewModel.exportPlyAsync()
                val saved = FileExportHelper.saveTextFileToDownloads(context, "$modelName.ply", content)
                exportDialogTitle = "Export Polygon File (.PLY)"
                exportFormatName = "ASCII PLY (.PLY)"
                exportFileContent = content
                showExportDialog = true
                viewModel.showStatus(if (saved) "Saved $modelName.ply to Downloads/IN3D_Studio" else "Ready to copy PLY")
              }
              "export_obj" -> scope.launch {
                val content = viewModel.exportObjAsync()
                val saved = FileExportHelper.saveTextFileToDownloads(context, "$modelName.obj", content)
                exportDialogTitle = "Export Wavefront OBJ"
                exportFormatName = "Wavefront (.OBJ)"
                exportFileContent = content
                showExportDialog = true
                viewModel.showStatus(if (saved) "Saved $modelName.obj to Downloads/IN3D_Studio" else "Ready to copy OBJ")
              }
              "export_stl" -> scope.launch {
                val content = viewModel.exportStlAsync()
                val saved = FileExportHelper.saveTextFileToDownloads(context, "$modelName.stl", content)
                exportDialogTitle = "Export STL File"
                exportFormatName = "Stereolithography (.STL)"
                exportFileContent = content
                showExportDialog = true
                viewModel.showStatus(if (saved) "Saved $modelName.stl to Downloads/IN3D_Studio" else "Ready to copy STL")
              }
            }
          },
          onAddPrimitive = { viewModel.addPrimitive(it) },
          onOpenAssetStore = {
            viewModel.refreshStorageStats(context)
            showAssetStoreDialog = true
          },
          onOpenAssetLibrary = { tab ->
            initialAssetLibraryTab = tab
            showAssetLibraryDialog = true
          },
          onImportAsset = {
            importModelLauncher.launch(arrayOf("*/*"))
          },
          onOpenCharacterStudio = { showCharacterStudioDialog = true },
          onOpenCharacterLibrary = {
            initialAssetLibraryTab = AssetLibraryTab.HUMANS
            showAssetLibraryDialog = true
          },
          onOpenVehicleStudio = { showVehicleStudioDialog = true },
          onOpenDiagnostics = { showDiagnosticsDialog = true },
          onOpenAuth = { showAuthDialog = true },
          onOpenPlugins = { showPluginDialog = true },
          onOpenAiHub = { showAiDialog = true },
          onUndo = { viewModel.undo() },
          onRedo = { viewModel.redo() },
          canUndo = canUndo,
          canRedo = canRedo,
          onOpenHistory = { showHistoryDialog = true },
          onToggleProperties = { viewModel.toggleProperties() },
          isPropertiesOpen = isPropertiesOpen,
          onBackToHome = onBackToHome,
          onOpen3dText = { show3dTextDialog = true },
          onOpenVideoStudio = { showVideoStudioDialog = true },
          onOpenPdfReader = { showPdfReaderDialog = true },
          onOpenRiggingStudio = { showRiggingStudioDialog = true },
          onOpenMotionStudio = { showMotionStudioDialog = true },
          onOpenPhysicsStudio = { showPhysicsStudioDialog = true },
          onOpenDestructionStudio = { showDestructionStudioDialog = true },
          onToggleFullscreen = { viewModel.toggleFullscreen() },
          onOpenShortcuts = { showShortcutsDialog = true },
          onCheckForUpdates = { viewModel.checkForUpdates(context, force = true) },
          onOpenCameras = { showCameraStudioDialog = true },
          onOpenGeometryBrowser = { showGeometryBrowserDialog = true },
          onOpenFurStudio = { showFurStudioDialog = true },
          onToggleCameraView = { viewModel.toggleCameraView() },
          onOpenSettings = { showSettingsDialog = true },
          onOpenFullVideoEditor = onOpenVideoEditor,
          onOpenTextStudio = onOpenTextStudio,
          onOpenStickerStudio = onOpenStickerStudio,
          onOpenColorGrading = onOpenColorGrading,
          onOpenEnvironmentStudio = onOpenEnvironmentStudio,
          onOpenProjects = {
            viewModel.refreshSavedProjects(context)
            showLoadDialog = true
          },
          liveVoiceStatus = liveVoiceStatus,
          onToggleLiveVoice = onToggleLiveVoiceAction,
          onOpenLiveVoicePanel = { viewModel.setLiveVoicePanelVisible(!isLiveVoicePanelVisible) },
          onOpenSearch = { showUniversalSearchDialog = true },
          onOpenUserManual = { showUserManualDialog = true },
          isCloudAuthenticated = authState.isAuthenticated,
          isCameraViewActive = viewModel.camera.isCameraViewActive,
          isFullscreen = worldSettings.fullscreenMode
        )

        if (!worldSettings.fullscreenMode) {
          WorkspaceSuitesAndEnvironmentBar(
            worldSettings = worldSettings,
            activeWeather = viewModel.weatherSimulator.preset,
            showEnvQuickStrip = showEnvQuickStrip,
            onToggleEnvQuickStrip = { showEnvQuickStrip = !showEnvQuickStrip },
            onOpenVideoEditor = onOpenVideoEditor,
            onOpenTextStudio = onOpenTextStudio,
            onOpenStickerStudio = onOpenStickerStudio,
            onOpenColorGrading = onOpenColorGrading,
            onOpenEnvironmentStudio = onOpenEnvironmentStudio,
            onOpenGameDev = onOpenGameDev,
            onApplySkyPreset = { viewModel.applyQuickEnvironmentPreset(it) },
            onCycleWeather = {
              val presets = WeatherPreset.entries
              val nextIdx = (presets.indexOf(viewModel.weatherSimulator.preset) + 1) % presets.size
              viewModel.selectWeatherPreset(presets[nextIdx])
            },
            onSelectGridStyle = { viewModel.setGridStyle(it) },
            onPickFloorTexture = {
              pickFloorTextureLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            onAmbientChange = { ambient ->
              viewModel.updateWorldSettings(worldSettings.copy(ambientIntensity = ambient))
            }
          )
        }

        Row(
          modifier = Modifier
            .fillMaxWidth()
            .weight(1f)
        ) {
          ToolShelf(
            objectMode = objectMode,
            gizmoMode = gizmoMode,
            isKnifeToolActive = isKnifeToolActive,
            proportionalEnabled = proportionalEnabled,
            onSelectGizmoMode = { viewModel.setGizmoMode(it) },
            onToggleKnife = { viewModel.toggleKnifeTool() },
            onToggleProportional = { viewModel.toggleProportionalEditing() },
            onDuplicateObject = { viewModel.duplicateSelectedObject() },
            onJoinObject = { viewModel.joinSelectedWithNext() },
            onSeparateFaces = { viewModel.separateSelectedFaces() },
            onExtrude = { viewModel.extrude() },
            onInset = { viewModel.inset() },
            onBevel = { viewModel.bevel() },
            onLoopCut = { viewModel.loopCutAndSlide(0f) },
            onBisect = { viewModel.bisectSelected(clearOuter = true) },
            onBridge = { viewModel.bridgeEdgeLoops() },
            onBoolean = { viewModel.booleanWithNextObject(it) },
            onRetopo = { viewModel.retopologizeSelected() },
            onUvUnwrap = { viewModel.unwrapSelectedUvs(it) },
            onOpenUvEditor = { showUvEditorDialog = true },
            onRepairMesh = { viewModel.repairSelectedMesh() },
            onSubdivide = { viewModel.subdivide() },
            onMerge = { viewModel.merge() },
            onDelete = { viewModel.deleteGeometry() },
            onSelectAll = { viewModel.selectAllGeometry(true) },
            onClearSelection = { viewModel.selectAllGeometry(false) },
            sculptEngine = viewModel.sculptEngine,
            onSelectSculptBrush = { viewModel.sculptEngine.currentBrush = it },
            onClearMask = { viewModel.clearSculptMask() },
            onInvertMask = { viewModel.invertSculptMask() },
            onVoxelRemesh = { viewModel.sculptVoxelRemesh() },
            onMultires = { viewModel.sculptApplyMultires() },
            onOpenGeometryBrowser = { showQuickGeometryBrowser = !showQuickGeometryBrowser },
            onOpenCharacterLibrary = {
              initialAssetLibraryTab = AssetLibraryTab.HUMANS
              showAssetLibraryDialog = true
            }
          )

          Box(
            modifier = Modifier
              .weight(1f)
              .fillMaxHeight()
          ) {
            ViewportCanvas(
              objects = objects,
              selectedObject = selectedObj,
              selectedObjectIds = selectedObjectIds,
              camera = viewModel.camera,
              shadingMode = shadingMode,
              objectMode = objectMode,
              selectionMode = selectionMode,
              gizmoMode = gizmoMode,
              sculptEngine = viewModel.sculptEngine,
              armature = armature,
              particles = particlesSnapshot,
              worldSettings = worldSettings,
              viewportRevision = viewportRevision,
              isKnifeToolActive = isKnifeToolActive,
              motionPathPoints = motionPathPoints,
              weightPaintBoneId = if (weightPaintMode) selectedBoneId else null,
              hairRopePoints = hairPointsSnapshot,
              vfxSnapshot = vfxSnapshot,
              sceneCameras = sceneCameras,
              activeCameraId = activeCameraId,
              onSelectCamera = { viewModel.setActiveCamera(it) },
              onBeginTransform = { viewModel.beginTransformGesture() },
              onTransformChange = { pos, rot, scale -> viewModel.updateTransformLive(pos, rot, scale) },
              onEndTransform = { viewModel.commitTransformGesture() },
              onEditGeometryTransform = { deltaPos, rotAxis, rotDeg, scaleFactor ->
                viewModel.transformSelectedGeometryLive(deltaPos, rotAxis, rotDeg, scaleFactor)
              },
              onKnifeCut = { s, e, w, h -> viewModel.performKnifeCut(s, e, w, h) },
              onBeginSculpt = { viewModel.beginSculptStroke() },
              onSculptStroke = { hit, norm, drag, pressure -> viewModel.onSculptStroke(hit, norm, drag, pressure) },
              onPaintWeight = { hit -> viewModel.paintSkinWeightStroke(hit) },
              onSelectBoneByTap = { boneId -> viewModel.selectBoneById(boneId) },
              selectedBoneId = selectedBoneId,
              onBeginBoneTransform = { viewModel.beginBoneTransformGesture() },
              onBoneTransformChange = { boneId, rotDeg, localOff, rootOff ->
                viewModel.updateBoneTransformLive(boneId, rotDeg, localOff, rootOff)
              },
              onEndBoneTransform = { viewModel.commitBoneTransformGesture() },
              furEngine = viewModel.furEngine,
              onSelectVertex = { vertId, _ -> viewModel.toggleVertexSelection(vertId) },
              onSelectEdge = { v1, v2 -> viewModel.toggleEdgeSelection(v1, v2) },
              onSelectFace = { faceId -> viewModel.toggleFaceSelection(faceId) },
              onSelectObjectByTap = { viewModel.selectObject(it) },
              onSelectObjectByRay = { ray, multi -> viewModel.selectObjectByRay(ray, multi) },
              onRightClick = { showViewportContextMenu = true },
              onReportFrameStats = { ms, faces, lod -> viewModel.reportFrameStats(ms, faces, lod) }
            )

            // Context menu for right-click mouse interaction
            Box(modifier = Modifier.align(Alignment.Center)) {
              DropdownMenu(
                expanded = showViewportContextMenu,
                onDismissRequest = { showViewportContextMenu = false },
                modifier = Modifier.background(palette.panelSurface)
              ) {
                DropdownMenuItem(
                  text = { Text("Duplicate Selected", color = palette.textPrimary, fontSize = 13.sp) },
                  onClick = { showViewportContextMenu = false; viewModel.duplicateSelectedObject() }
                )
                DropdownMenuItem(
                  text = { Text("Fracture / Destroy Object", color = palette.danger, fontSize = 13.sp) },
                  onClick = { showViewportContextMenu = false; showDestructionStudioDialog = true }
                )
                DropdownMenuItem(
                  text = { Text("Focus Selected (Num 0)", color = palette.textPrimary, fontSize = 13.sp) },
                  onClick = { showViewportContextMenu = false; viewModel.focusSelectedObject() }
                )
                DropdownMenuItem(
                  text = { Text("Delete Selected", color = palette.danger, fontSize = 13.sp) },
                  onClick = {
                    showViewportContextMenu = false
                    selectedObj?.let { viewModel.deleteObject(it) }
                  }
                )
              }
            }

            // Floating AI Hub & Quick Studio Pills (Top Left in Object Mode)
            if (objectMode == ObjectMode.OBJECT && workspace != WorkspaceTab.PHYSICS) {
              Row(
                modifier = Modifier
                  .align(Alignment.TopStart)
                  .padding(start = 8.dp, top = 8.dp, end = 108.dp)
                  .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
              ) {
                Button(
                  onClick = { showQuickGeometryBrowser = !showQuickGeometryBrowser },
                  colors = ButtonDefaults.buttonColors(
                    containerColor = if (showQuickGeometryBrowser) palette.accentLight else palette.accent
                  ),
                  border = BorderStroke(1.2.dp, palette.textOnAccent.copy(alpha = 0.8f)),
                  contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                  modifier = Modifier.height(36.dp).testTag("btn_quick_add_geometry")
                ) {
                  Icon(Icons.Default.AddBox, null, tint = palette.textOnAccent, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(4.dp))
                  Text("+ Geometry", color = palette.textOnAccent, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                }
                Button(
                  onClick = {
                    initialAssetLibraryTab = AssetLibraryTab.HUMANS
                    showAssetLibraryDialog = true
                  },
                  colors = ButtonDefaults.buttonColors(containerColor = palette.buttonSurface),
                  border = BorderStroke(1.2.dp, palette.borderBright),
                  contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                  modifier = Modifier.height(36.dp).testTag("btn_quick_add_figure")
                ) {
                  Icon(Icons.Default.AccessibilityNew, null, tint = palette.secondaryAccent, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(4.dp))
                  Text("Asset Library", color = palette.textPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                }
                Button(
                  onClick = { showAiDialog = true },
                  colors = ButtonDefaults.buttonColors(containerColor = palette.buttonSurface),
                  border = BorderStroke(1.2.dp, palette.borderBright),
                  contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                  modifier = Modifier.height(36.dp).testTag("btn_ai_build")
                ) {
                  Icon(Icons.Default.AutoAwesome, null, tint = palette.accent, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(4.dp))
                  Text("AI Studio", color = palette.textPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                }
                if (selectedObj?.mesh != null) {
                  Button(
                    onClick = { showMeshDiagnostics = true },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.buttonSurface),
                    border = BorderStroke(1.2.dp, palette.borderBright),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(36.dp).testTag("btn_mesh_diagnostics")
                  ) {
                    Icon(Icons.Default.FactCheck, null, tint = palette.positive, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Mesh Check", color = palette.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                  }
                }
                if (selectedObj?.mesh != null) {
                  Button(
                    onClick = { showMeshMeasure = true },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.buttonSurface),
                    border = BorderStroke(1.2.dp, palette.borderBright),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(36.dp).testTag("btn_mesh_measure")
                  ) {
                    Icon(Icons.Default.Straighten, null, tint = palette.secondaryAccent, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Measure", color = palette.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                  }
                }
                if (armature != null) {
                  val inPose = objectMode == ObjectMode.POSE
                  val ov = worldSettings.overlays
                  Button(
                    onClick = {
                      viewModel.setObjectMode(if (inPose) ObjectMode.OBJECT else ObjectMode.POSE)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = if (inPose) palette.accent else palette.buttonSurface),
                    border = BorderStroke(1.2.dp, if (inPose) palette.accentLight else palette.borderBright),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(36.dp).testTag("btn_toggle_pose_mode")
                  ) {
                    Icon(Icons.Default.Accessibility, null, tint = if (inPose) palette.textOnAccent else palette.secondaryAccent, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (inPose) "Pose: ON" else "Pose Bones", color = if (inPose) palette.textOnAccent else palette.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                  }
                  Button(
                    onClick = { viewModel.toggleBonesOverlay() },
                    colors = ButtonDefaults.buttonColors(containerColor = if (ov.showBones && ov.showArmature) palette.cardBg else palette.buttonSurface),
                    border = BorderStroke(1.2.dp, if (ov.showBones && ov.showArmature) palette.secondaryAccent else palette.borderBright),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(36.dp).testTag("btn_toggle_bones_overlay")
                  ) {
                    Text(if (ov.showBones && ov.showArmature) "Bones: ON" else "Bones: OFF", color = if (ov.showBones && ov.showArmature) palette.secondaryAccent else palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                  }
                  Button(
                    onClick = { viewModel.toggleJointsOverlay() },
                    colors = ButtonDefaults.buttonColors(containerColor = if (ov.showJointPoints && ov.showArmature) palette.cardBg else palette.buttonSurface),
                    border = BorderStroke(1.2.dp, if (ov.showJointPoints && ov.showArmature) palette.secondaryAccent else palette.borderBright),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(36.dp).testTag("btn_toggle_joints_overlay")
                  ) {
                    Text(if (ov.showJointPoints && ov.showArmature) "Joints: ON" else "Joints: OFF", color = if (ov.showJointPoints && ov.showArmature) palette.secondaryAccent else palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                  }
                }
                Button(
                  onClick = { showMassiveExpansionDialog = true },
                  colors = ButtonDefaults.buttonColors(containerColor = palette.cardBg),
                  border = BorderStroke(1.2.dp, palette.accent),
                  contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                  modifier = Modifier.height(36.dp).testTag("btn_1gb_expansion_hub")
                ) {
                  Icon(Icons.Default.Storage, null, tint = palette.accent, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(4.dp))
                  Text("Scene Packs", color = palette.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                Box {
                  Button(
                    onClick = { showOverlaysMenu = true },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.buttonSurface),
                    border = BorderStroke(1.2.dp, palette.borderBright),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(36.dp).testTag("btn_viewport_overlays")
                  ) {
                    Icon(Icons.Default.Layers, null, tint = palette.secondaryAccent, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Overlays", color = palette.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                  }
                  DropdownMenu(
                    expanded = showOverlaysMenu,
                    onDismissRequest = { showOverlaysMenu = false },
                    modifier = Modifier.background(palette.panelSurface)
                  ) {
                    val ov = worldSettings.overlays
                    DropdownMenuItem(
                      text = { Text("${if (ov.showArmature) "✓" else "○"} Show Armature", color = palette.textPrimary, fontSize = 12.sp) },
                      onClick = { viewModel.updateOverlaySettings(ov.copy(showArmature = !ov.showArmature)) }
                    )
                    DropdownMenuItem(
                      text = { Text("${if (ov.showBones) "✓" else "○"} Show Bones", color = palette.textPrimary, fontSize = 12.sp) },
                      onClick = { viewModel.updateOverlaySettings(ov.copy(showBones = !ov.showBones)) }
                    )
                    DropdownMenuItem(
                      text = { Text("${if (ov.showJointPoints) "✓" else "○"} Show Joints", color = palette.textPrimary, fontSize = 12.sp) },
                      onClick = { viewModel.updateOverlaySettings(ov.copy(showJointPoints = !ov.showJointPoints)) }
                    )
                    DropdownMenuItem(
                      text = { Text("${if (ov.showCameraObjects) "✓" else "○"} Camera Frustums & PiP", color = palette.textPrimary, fontSize = 12.sp) },
                      onClick = { viewModel.updateOverlaySettings(ov.copy(showCameraObjects = !ov.showCameraObjects)) }
                    )
                    DropdownMenuItem(
                      text = { Text("${if (ov.showTransformGizmo) "✓" else "○"} Transform Gizmo", color = palette.textPrimary, fontSize = 12.sp) },
                      onClick = { viewModel.updateOverlaySettings(ov.copy(showTransformGizmo = !ov.showTransformGizmo)) }
                    )
                    DropdownMenuItem(
                      text = { Text("${if (ov.showSelectionOutline) "✓" else "○"} Selection Outline", color = palette.textPrimary, fontSize = 12.sp) },
                      onClick = { viewModel.updateOverlaySettings(ov.copy(showSelectionOutline = !ov.showSelectionOutline)) }
                    )
                  }
                }
              }
            }

            ViewportNavGizmo(
              camera = viewModel.camera,
              onSnapView = { viewModel.camera.snapToPreset(it) },
              onToggleOrtho = { viewModel.camera.isOrthographic = !viewModel.camera.isOrthographic },
              onResetView = { viewModel.camera.snapToPreset(ViewPreset.USER) },
              onFocusSelected = { viewModel.focusSelectedObject() },
              modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp)
            )

            if (effectiveShowCameraPip) {
              val activeCamName = sceneCameras.firstOrNull { it.id == activeCameraId }?.name ?: "Main Camera"
              Box(
                modifier = Modifier
                  .align(Alignment.TopEnd)
                  .padding(top = 132.dp, end = 8.dp)
                  .width(148.dp)
                  .height(86.dp)
                  .clip(RoundedCornerShape(8.dp))
                  .background(palette.darkBase.copy(alpha = 0.92f))
                  .border(1.dp, palette.accent.copy(alpha = 0.8f), RoundedCornerShape(8.dp))
                  .clickable { viewModel.toggleCameraView() }
                  .testTag("camera_pip_preview")
              ) {
                val bmp = pipPreviewBitmap
                if (bmp != null && !bmp.isRecycled) {
                  Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "Live Camera Preview",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                  )
                }
                Surface(
                  color = Color.Black.copy(alpha = 0.65f),
                  shape = RoundedCornerShape(3.dp),
                  modifier = Modifier.align(Alignment.TopStart).padding(4.dp)
                ) {
                  Text(
                    activeCamName,
                    color = Color.White,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                  )
                }
                Surface(
                  color = palette.accent.copy(alpha = 0.9f),
                  shape = RoundedCornerShape(3.dp),
                  modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp)
                ) {
                  Text(
                    "View [0]",
                    color = palette.textOnAccent,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                  )
                }
              }
            }

            if (objectMode == ObjectMode.SCULPT) {
              SculptBrushSettingsBar(
                engine = viewModel.sculptEngine,
                onExit = { viewModel.setObjectMode(ObjectMode.OBJECT) },
                modifier = Modifier
                  .align(Alignment.TopStart)
                  .padding(start = 8.dp, top = 8.dp, end = 108.dp)
              )
            }

            if (objectMode == ObjectMode.POSE && armature != null) {
              Column(
                modifier = Modifier
                  .align(Alignment.TopStart)
                  .padding(start = 8.dp, top = 8.dp, end = 108.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
              ) {
                ArmaturePoseBar(
                  armature = armature!!,
                  onPoseChanged = { viewModel.applyArmaturePoseToSelected() },
                  onSolveIk = { u, l, t -> viewModel.solveArmatureIk(u, l, t) },
                  onResetPose = { viewModel.resetArmaturePose() },
                  selectedBoneId = selectedBoneId,
                  onSelectBone = { viewModel.selectBoneById(it) },
                  showBones = worldSettings.overlays.showBones && worldSettings.overlays.showArmature,
                  onToggleShowBones = { viewModel.toggleBonesOverlay() },
                  onUpdateBoneRotation = { bId, rot ->
                    viewModel.updateBoneTransformLive(bId, rotationDeg = rot)
                  },
                  onExit = { viewModel.setObjectMode(ObjectMode.OBJECT) }
                )
                Row(
                  modifier = Modifier.horizontalScroll(rememberScrollState()),
                  horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                  Button(
                    onClick = { showRiggingStudioDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                    border = BorderStroke(1.dp, palette.accentLight),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.height(30.dp).testTag("btn_open_rigging_studio")
                  ) { Text("Rig Studio", color = palette.textOnAccent, fontSize = 10.sp, fontWeight = FontWeight.Bold) }
                  Button(
                    onClick = { viewModel.toggleWeightPaintMode() },
                    colors = ButtonDefaults.buttonColors(containerColor = if (weightPaintMode) palette.positive else palette.cardBg),
                    border = BorderStroke(1.dp, palette.border),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.height(30.dp).testTag("btn_weight_paint_bar")
                  ) { Text(if (weightPaintMode) "Weight: ON" else "Weight Paint", color = if (weightPaintMode) palette.textOnAccent else palette.textPrimary, fontSize = 10.sp) }
                  Button(
                    onClick = { showMotionStudioDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.cardBg),
                    border = BorderStroke(1.dp, palette.secondaryAccent),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.height(30.dp).testTag("btn_open_motion_pose")
                  ) { Text("${CharacterAction.entries.size} Actions", color = palette.secondaryAccent, fontSize = 10.sp, fontWeight = FontWeight.Bold) }
                  Button(
                    onClick = { viewModel.toggleCharacterController() },
                    colors = ButtonDefaults.buttonColors(containerColor = if (viewModel.characterController.isActive) palette.danger else palette.cardBg),
                    border = BorderStroke(1.dp, palette.border),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.height(30.dp)
                  ) { Text(if (viewModel.characterController.isActive) "Stop Game" else "Play Game", color = if (viewModel.characterController.isActive) palette.textOnAccent else palette.textPrimary, fontSize = 10.sp) }
                }
              }
            }

            if (workspace == WorkspaceTab.PHYSICS) {
              EnhancedPhysicsControlBar(
                rigidBody = viewModel.rigidBodySimulator,
                multiRigidWorld = viewModel.multiRigidBodyWorld,
                ragdollSolver = viewModel.ragdollSolver,
                softBodySolver = viewModel.softBodySolver,
                hairRopeSim = viewModel.hairRopeSim,
                fluidOceanSolver = viewModel.fluidOceanSolver,
                particles = viewModel.particleSimulator,
                cloth = viewModel.clothSimulator,
                worldSettings = physicsWorldSettings,
                hasActiveCloth = hasActiveCloth,
                onToggleRigidBody = { viewModel.toggleRigidBody() },
                onToggleMultiRigid = { viewModel.toggleMultiRigidBodyWorld() },
                onApplyImpulse = { viewModel.applyPhysicsImpulseToSelected() },
                onToggleCloth = { viewModel.toggleClothSimulation() },
                onResetCloth = { viewModel.resetClothSimulation() },
                onRemoveCloth = { viewModel.removeClothSimulation() },
                onToggleSoftBody = { viewModel.toggleSoftBodySelected() },
                onToggleHairRope = { viewModel.toggleHairRopeSimulation() },
                onToggleOcean = { viewModel.spawnAndToggleOceanWaves() },
                onToggleParticles = { viewModel.toggleLegacyParticles() },
                onSetRagdollMode = { viewModel.setRagdollMode(it) },
                onSelectPreset = { viewModel.setParticlePreset(it) },
                onWindChange = { viewModel.setWindStrength(it) },
                onResetPhysics = { viewModel.resetPhysics() },
                onOpenSettings = { showPhysicsStudioDialog = true },
                onClose = { viewModel.setWorkspace(WorkspaceTab.LAYOUT) },
                modifier = Modifier
                  .align(Alignment.TopStart)
                  .padding(start = 8.dp, top = 8.dp, end = 108.dp)
              )
            }

            if (viewModel.characterController.isActive) {
              CharacterControllerOverlay(
                controller = viewModel.characterController,
                onMoveInput = { x, z -> viewModel.setControllerMoveInput(x, z) },
                onJump = { viewModel.triggerControllerJump() },
                onToggleCrouch = { viewModel.toggleControllerCrouch() },
                onToggleSprint = { viewModel.toggleControllerSprint() },
                onEmote = { viewModel.triggerControllerEmote(it) },
                onRagdollToggle = {
                  viewModel.setRagdollMode(com.example.physics.RagdollMode.FULL_BODY)
                },
                onExit = { viewModel.toggleCharacterController() },
                modifier = Modifier
                  .align(Alignment.BottomCenter)
                  .padding(bottom = 58.dp)
              )
            }

            val activeVehicle = selectedVehicleState
            if (activeVehicle != null &&
              !viewModel.characterController.isActive &&
              workspace != WorkspaceTab.RENDER &&
              !showQuickGeometryBrowser
            ) {
              VehicleControlOverlay(
                state = activeVehicle,
                onDrive = { throttle, steer, lift, brake, stunt ->
                  viewModel.driveSelectedVehicle(throttle, steer, lift, brake, stunt)
                },
                onToggleHeadlights = { viewModel.toggleSelectedVehicleHeadlights() },
                onPlayPath = { viewModel.togglePlay() },
                onExit = { viewModel.deselectAllObjects() },
                modifier = Modifier
                  .align(Alignment.BottomCenter)
                  .padding(bottom = 58.dp)
              )
            }

            if (workspace == WorkspaceTab.RENDER) {
              Button(
                onClick = { showRenderDialog = true },
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                border = BorderStroke(1.dp, palette.accentLight),
                modifier = Modifier
                  .align(Alignment.BottomCenter)
                  .padding(bottom = 60.dp)
                  .testTag("btn_trigger_render")
              ) {
                Icon(Icons.Default.AutoAwesome, null, tint = palette.textOnAccent, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Render Image (PBR / HDRI)", color = palette.textOnAccent, fontWeight = FontWeight.Bold)
              }
            }

            if (showQuickGeometryBrowser && !viewModel.characterController.isActive && workspace != WorkspaceTab.RENDER) {
              GeometryBrowser(
                onAddPrimitive = { primitiveId ->
                  viewModel.addPrimitive(primitiveId)
                },
                onOpenFullBrowser = {
                  showQuickGeometryBrowser = false
                  showGeometryBrowserDialog = true
                },
                onClose = { showQuickGeometryBrowser = false },
                modifier = Modifier
                  .align(Alignment.BottomCenter)
                  .fillMaxWidth()
                  .padding(start = 10.dp, end = 10.dp, bottom = 62.dp)
              )
            }

            if (isInitializing || isAiGenerating || isBusy) {
              Box(
                modifier = Modifier
                  .fillMaxSize()
                  .background(Color.Black.copy(alpha = 0.35f)),
                contentAlignment = Alignment.Center
              ) {
                Surface(
                  shape = RoundedCornerShape(12.dp),
                  color = palette.header,
                  border = BorderStroke(1.dp, palette.border),
                  shadowElevation = 8.dp
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                  ) {
                    CircularProgressIndicator(
                      modifier = Modifier.size(24.dp),
                      color = palette.accent,
                      strokeWidth = 2.5.dp
                    )
                    Text(
                      text = when {
                        isInitializing -> "Initializing Firebase AI & 3D Studio..."
                        isAiGenerating -> "Generating 3D Assets with AI..."
                        else -> "Processing 3D Render & Simulation..."
                      },
                      color = palette.textPrimary,
                      fontSize = 13.sp,
                      fontWeight = FontWeight.Medium
                    )
                  }
                }
              }
            }

            if (statusMsg != null) {
              Box(
                modifier = Modifier
                  .align(Alignment.BottomStart)
                  .padding(
                    start = 8.dp,
                    end = 8.dp,
                    bottom = if (showQuickGeometryBrowser) 166.dp else 62.dp
                  )
                  .clip(RoundedCornerShape(6.dp))
                  .background(palette.header.copy(alpha = 0.96f))
                  .border(1.dp, palette.border, RoundedCornerShape(6.dp))
                  .padding(horizontal = 10.dp, vertical = 6.dp)
              ) {
                Text(statusMsg ?: "", color = palette.accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
              }
            }

            if (isLiveVoicePanelVisible) {
              LiveVoiceOverlay(
                status = liveVoiceStatus,
                activeToolName = activeVoiceTool,
                errorMessage = liveVoiceError,
                transcripts = liveVoiceTranscripts,
                toolLogs = liveVoiceToolLogs,
                onToggleLiveVoice = onToggleLiveVoiceAction,
                onSendText = { viewModel.sendLiveVoiceText(it) },
                onClearLogs = { viewModel.clearLiveVoiceLogs() },
                onClosePanel = { viewModel.setLiveVoicePanelVisible(false) },
                modifier = Modifier
                  .align(Alignment.BottomEnd)
                  .padding(
                    end = 8.dp,
                    bottom = if (showQuickGeometryBrowser) 166.dp else 62.dp
                  )
              )
            }

            // Floating Recording Toolbar
            RecordingToolbar(
              sessionState = recordingSessionState,
              config = recordingConfig,
              onStartRecording = { cfg -> viewModel.startRecording(context, cfg) },
              onPauseRecording = { viewModel.pauseRecording() },
              onResumeRecording = { viewModel.resumeRecording() },
              onStopRecording = { viewModel.stopRecording(context) },
              onCancelRecording = { viewModel.cancelRecording() },
              onRetrySave = { viewModel.retrySavePendingRecording(context) },
              onTakeScreenshot = { viewModel.takeHighResScreenshot(context) },
              onOpenLibrary = {
                viewModel.refreshRecordings(context)
                showRecordingLibraryDialog = true
              },
              modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 4.dp)
            )

            // On portrait / compact screens, overlay PropertiesPanel as a slide-in drawer so the 3D viewport is never crushed
            if (!isWideScreen) {
              androidx.compose.animation.AnimatedVisibility(
                visible = isPropertiesOpen,
                enter = slideInHorizontally(initialOffsetX = { it }),
                exit = slideOutHorizontally(targetOffsetX = { it }),
                modifier = Modifier.align(Alignment.CenterEnd)
              ) {
                PropertiesPanel(
                  selectedObject = selectedObj,
                  allObjects = objects,
                  worldSettings = worldSettings,
                  performanceStats = performanceStats,
                  storageStats = storageStats,
                  viewportRevision = viewportRevision,
                  multiRigidWorld = viewModel.multiRigidBodyWorld,
                  onSelectObject = { viewModel.selectObject(it) },
                  onToggleVisibility = { viewModel.toggleVisibility(it) },
                  onDeleteObject = { viewModel.deleteObject(it) },
                  onBeginTransform = { viewModel.beginTransformGesture() },
                  onTransformChangeLive = { pos, rot, scale -> viewModel.updateTransformLive(pos, rot, scale) },
                  onCommitTransform = { viewModel.commitTransformGesture() },
                  onAddShapeKey = { viewModel.addShapeKeyToSelected(it) },
                  onShapeKeyWeightChange = { id, w -> viewModel.updateShapeKeyWeight(id, w) },
                  onMaterialChange = { mat, recordUndo -> viewModel.updateMaterial(mat, recordUndo) },
                  onPickImageTexture = {
                    pickTextureLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                  },
                  onOpenUvEditor = { showUvEditorDialog = true },
                  onAddModifier = { viewModel.addModifier(it) },
                  onApplyModifier = { viewModel.applyModifier(it) },
                  onRemoveModifier = { viewModel.removeModifier(it) },
                  onSetBodyRole = { obj, role ->
                    viewModel.selectObject(obj)
                    viewModel.setSelectedBodyRole(role)
                  },
                  onUpdateBodyPhysics = { id, mass, fric, rest -> viewModel.updateBodyPhysics(id, mass, fric, rest) },
                  onApplyImpulse = { obj, imp ->
                    viewModel.selectObject(obj)
                    viewModel.applyPhysicsImpulseToSelected(imp)
                  },
                  onOpenPhysicsStudio = { showPhysicsStudioDialog = true },
                  onUpdateWorldSettings = { viewModel.updateWorldSettings(it) },
                  onTrimMemory = {
                    viewModel.trimMemory()
                    viewModel.showStatus("Cleared texture & undo caches")
                  },
                  armature = armature,
                  selectedBoneId = selectedBoneId,
                  sceneCameras = sceneCameras,
                  activeCameraId = activeCameraId,
                  onToggleArmatureVisibility = { viewModel.toggleArmatureVisibility() },
                  onToggleArmatureLock = { viewModel.toggleArmatureLock() },
                  onRenameArmature = { viewModel.renameArmature(it) },
                  onRequestDeleteArmature = { showDeleteArmatureConfirm = true },
                  onCreateArmature = { viewModel.createDefaultArmature(RigPreset.FULL_HUMANOID) },
                  onSelectBone = { viewModel.selectBoneById(it) },
                  onClearRigSelection = { viewModel.clearRigSelection() },
                  onBeginBoneTransform = { viewModel.beginBoneTransformGesture() },
                  onBoneTransformChange = { bId, rot, localOff, rootOff ->
                    viewModel.updateBoneTransformLive(bId, rot, localOff, rootOff)
                  },
                  onEndBoneTransform = { viewModel.commitBoneTransformGesture() },
                  onResetArmaturePose = { viewModel.resetArmaturePose() },
                  onSelectCamera = { viewModel.setActiveCamera(it) },
                  onToggleCameraView = { viewModel.toggleCameraView() },
                  onAddCamera = { viewModel.addCamera() },
                  onDeleteCamera = { viewModel.deleteCamera(it) },
                  onOpenCameraStudio = { showCameraStudioDialog = true },
                  onClose = { viewModel.toggleProperties() },
                  onToggleSmoothShading = { viewModel.toggleSelectedSmoothShading() },
                  onRecalculateSmoothNormals = { viewModel.recalculateSelectedSmoothNormals() },
                  onRebuildPrimitiveResolution = { rings, segs -> viewModel.rebuildSelectedPrimitiveResolution(rings, segs) },
                  onApplyViewportQualityPreset = { viewModel.applyViewportQualityPreset(it) },
                  onSubdivideSmooth = { viewModel.subdivide(smooth = true) },
                  onUpdateLight = viewModel::updateSceneLight,
                  onOpenEnvironmentStudio = onOpenEnvironmentStudio,
                  onToggleObjectLock = { viewModel.toggleObjectLock(it) },
                  onRenameObject = { obj, name -> viewModel.renameObject(obj, name) },
                  onDuplicateObject = { viewModel.duplicateObject(it) },
                  onReorderObject = { obj, delta -> viewModel.reorderObject(obj, delta) },
                  onGroupObject = { viewModel.groupObjectUnderSelected(it) },
                  onUngroupObject = { viewModel.ungroupObject(it) },
                  isClothActive = hasActiveCloth,
                  onResetCloth = { viewModel.resetClothSimulation() },
                  onRemoveCloth = { viewModel.removeClothSimulation() },
                  onPickFloorTexture = {
                    pickFloorTextureLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                  },
                  modifier = Modifier
                    .width(264.dp)
                    .border(1.dp, palette.border)
                )
              }
            }
          }

          if (isWideScreen) {
            AnimatedVisibility(
              visible = isPropertiesOpen,
              enter = slideInHorizontally(initialOffsetX = { it }),
              exit = slideOutHorizontally(targetOffsetX = { it })
            ) {
              PropertiesPanel(
                selectedObject = selectedObj,
                allObjects = objects,
                worldSettings = worldSettings,
                performanceStats = performanceStats,
                storageStats = storageStats,
                viewportRevision = viewportRevision,
                multiRigidWorld = viewModel.multiRigidBodyWorld,
                onSelectObject = { viewModel.selectObject(it) },
                onToggleVisibility = { viewModel.toggleVisibility(it) },
                onDeleteObject = { viewModel.deleteObject(it) },
                onBeginTransform = { viewModel.beginTransformGesture() },
                onTransformChangeLive = { pos, rot, scale -> viewModel.updateTransformLive(pos, rot, scale) },
                onCommitTransform = { viewModel.commitTransformGesture() },
                onAddShapeKey = { viewModel.addShapeKeyToSelected(it) },
                onShapeKeyWeightChange = { id, w -> viewModel.updateShapeKeyWeight(id, w) },
                onMaterialChange = { mat, recordUndo -> viewModel.updateMaterial(mat, recordUndo) },
                onPickImageTexture = {
                  pickTextureLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                onOpenUvEditor = { showUvEditorDialog = true },
                onAddModifier = { viewModel.addModifier(it) },
                onApplyModifier = { viewModel.applyModifier(it) },
                onRemoveModifier = { viewModel.removeModifier(it) },
                onSetBodyRole = { obj, role ->
                  viewModel.selectObject(obj)
                  viewModel.setSelectedBodyRole(role)
                },
                onUpdateBodyPhysics = { id, mass, fric, rest -> viewModel.updateBodyPhysics(id, mass, fric, rest) },
                onApplyImpulse = { obj, imp ->
                  viewModel.selectObject(obj)
                  viewModel.applyPhysicsImpulseToSelected(imp)
                },
                onOpenPhysicsStudio = { showPhysicsStudioDialog = true },
                onUpdateWorldSettings = { viewModel.updateWorldSettings(it) },
                onTrimMemory = {
                  viewModel.trimMemory()
                  viewModel.showStatus("Cleared texture & undo caches")
                },
                armature = armature,
                selectedBoneId = selectedBoneId,
                sceneCameras = sceneCameras,
                activeCameraId = activeCameraId,
                onToggleArmatureVisibility = { viewModel.toggleArmatureVisibility() },
                onToggleArmatureLock = { viewModel.toggleArmatureLock() },
                onRenameArmature = { viewModel.renameArmature(it) },
                onRequestDeleteArmature = { showDeleteArmatureConfirm = true },
                onCreateArmature = { viewModel.createDefaultArmature(RigPreset.FULL_HUMANOID) },
                onSelectBone = { viewModel.selectBoneById(it) },
                onClearRigSelection = { viewModel.clearRigSelection() },
                onBeginBoneTransform = { viewModel.beginBoneTransformGesture() },
                onBoneTransformChange = { bId, rot, localOff, rootOff ->
                  viewModel.updateBoneTransformLive(bId, rot, localOff, rootOff)
                },
                onEndBoneTransform = { viewModel.commitBoneTransformGesture() },
                onResetArmaturePose = { viewModel.resetArmaturePose() },
                onSelectCamera = { viewModel.setActiveCamera(it) },
                onToggleCameraView = { viewModel.toggleCameraView() },
                onAddCamera = { viewModel.addCamera() },
                onDeleteCamera = { viewModel.deleteCamera(it) },
                onOpenCameraStudio = { showCameraStudioDialog = true },
                onClose = { viewModel.toggleProperties() },
                onToggleSmoothShading = { viewModel.toggleSelectedSmoothShading() },
                onRecalculateSmoothNormals = { viewModel.recalculateSelectedSmoothNormals() },
                onRebuildPrimitiveResolution = { rings, segs -> viewModel.rebuildSelectedPrimitiveResolution(rings, segs) },
                onApplyViewportQualityPreset = { viewModel.applyViewportQualityPreset(it) },
                onSubdivideSmooth = { viewModel.subdivide(smooth = true) },
                onUpdateLight = viewModel::updateSceneLight,
                onOpenEnvironmentStudio = onOpenEnvironmentStudio,
                onToggleObjectLock = { viewModel.toggleObjectLock(it) },
                onRenameObject = { obj, name -> viewModel.renameObject(obj, name) },
                onDuplicateObject = { viewModel.duplicateObject(it) },
                onReorderObject = { obj, delta -> viewModel.reorderObject(obj, delta) },
                onGroupObject = { viewModel.groupObjectUnderSelected(it) },
                onUngroupObject = { viewModel.ungroupObject(it) },
                isClothActive = hasActiveCloth,
                onResetCloth = { viewModel.resetClothSimulation() },
                onRemoveCloth = { viewModel.removeClothSimulation() },
                onPickFloorTexture = {
                  pickFloorTextureLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                modifier = Modifier.width(284.dp)
              )
            }
          }
        }

        when (workspace) {
          WorkspaceTab.ANIMATION -> {
            TimelineBar(
              timeline = viewModel.timeline,
              onPlayToggle = { viewModel.togglePlay() },
              onStepForward = {
                viewModel.timeline.stepForward()
                viewModel.setFrame(viewModel.timeline.currentFrame)
              },
              onStepBackward = {
                viewModel.timeline.stepBackward()
                viewModel.setFrame(viewModel.timeline.currentFrame)
              },
              onJumpStart = {
                viewModel.timeline.jumpStart()
                viewModel.setFrame(viewModel.timeline.currentFrame)
              },
              onJumpEnd = {
                viewModel.timeline.jumpEnd()
                viewModel.setFrame(viewModel.timeline.currentFrame)
              },
              onSetFrame = { viewModel.setFrame(it) },
              onInsertKeyframe = { viewModel.insertKeyframe() },
              onInsertCameraKeyframe = { viewModel.insertCameraKeyframe() },
              onInsertMaterialKeyframe = { viewModel.insertMaterialKeyframe() },
              onCopyKeyframes = { viewModel.copyTimelineKeyframes() },
              onPasteKeyframes = { viewModel.pasteTimelineKeyframes() },
              onDeleteKeyframe = { viewModel.deleteKeyframesAtCurrentFrame() },
              onCycleInterpolation = { viewModel.cycleInterpolationAtCurrentFrame() },
              onExportAnimation = {
                scope.launch {
                  val json = viewModel.exportAnimationJson()
                  val saved = FileExportHelper.saveTextFileToDownloads(context, "IN3D_Animation.json", json)
                  exportDialogTitle = "Export Animation Timeline"
                  exportFormatName = "Keyframes & Camera Tracks (.JSON)"
                  exportFileContent = json
                  showExportDialog = true
                  viewModel.showStatus(if (saved) "Saved IN3D_Animation.json to Downloads" else "Animation JSON ready")
                }
              },
              onImportAnimation = {
                animImportLauncher.launch(arrayOf("application/json", "text/*", "*/*"))
              },
              onToggleLoop = { viewModel.toggleTimelineLoop() },
              onToggleReverse = { viewModel.toggleTimelineReverse() },
              onBlendFactorChange = { viewModel.setTimelineBlendFactor(it) },
              onOpenMotionStudio = { showMotionStudioDialog = true },
              selectedObjectId = selectedObjectId,
              onClose = { viewModel.setWorkspace(WorkspaceTab.LAYOUT) },
              isCompactHeight = isCompactHeight
            )
          }
          WorkspaceTab.MOTION -> {
            BehaviorPathPanel(
              selectedObject = selectedObj,
              behaviors = behaviorConfigs,
              motionPaths = motionPaths,
              isLivePlaying = isBehaviorLivePlaying,
              onToggleLivePlay = { viewModel.toggleBehaviorPlay() },
              onAttachRole = { role, createPreset -> viewModel.attachBehaviorToSelected(role, createPreset) },
              onUpdateBehavior = { viewModel.updateBehaviorConfig(it) },
              onAddPathPreset = { viewModel.addOrUpdateMotionPath(it) },
              onBakeToTimeline = { viewModel.bakeAllBehaviorsToTimeline() },
              onClose = { viewModel.setWorkspace(WorkspaceTab.LAYOUT) },
              modifier = if (isCompactHeight) Modifier.height(175.dp) else Modifier
            )
          }
          WorkspaceTab.SHADING -> {
            NodeEditorCanvas(
              nodeGraph = viewModel.nodeGraph,
              onGraphChanged = { newMat -> viewModel.updateMaterial(newMat, recordUndo = false) },
              onClose = { viewModel.setWorkspace(WorkspaceTab.LAYOUT) },
              modifier = if (isCompactHeight) Modifier.height(170.dp) else Modifier.height(255.dp)
            )
          }
          WorkspaceTab.VFX -> {
            VfxWorkspacePanel(
              fluidWater = viewModel.fluidWaterSimulator,
              fireSmoke = viewModel.volumetricFireSmoke,
              particleSystem = viewModel.advancedParticles,
              weather = viewModel.weatherSimulator,
              worldSettings = worldSettings,
              cacheSummary = vfxCacheSummary,
              renderQueue = renderQueue,
              onSpawnOrToggleWater = { viewModel.spawnOrToggleVfxWater(it) },
              onWaterSplashImpulse = { viewModel.triggerWaterSplashImpulse() },
              onToggleFireSmoke = { fire, smoke -> viewModel.toggleFireSmoke(fire, smoke) },
              onToggleParticles = { viewModel.toggleAdvancedParticles(it) },
              onSelectWeather = { viewModel.selectWeatherPreset(it) },
              onUpdateWorldSettings = { viewModel.updateWorldSettings(it) },
              onBakeAllVfx = { viewModel.bakeAllVfxSimulations() },
              onScrubBakedFrame = { viewModel.scrubVfxCachedFrame(it) },
              onClearAllCaches = { viewModel.clearAllVfxCaches() },
              onResetAllVfx = { viewModel.resetAllVfx() },
              onProcessRenderQueue = { viewModel.processRenderQueue(context) },
              onOpenFullRenderDialog = { showRenderDialog = true },
              compositorGraph = viewModel.compositorGraph,
              compositorRevision = compositorRevision,
              onAddCompositorNode = { viewModel.addCompositorNode(it) },
              onRemoveCompositorNode = { viewModel.removeCompositorNode(it) },
              onResetCompositor = { viewModel.resetCompositorGraph() },
              onCompositorChanged = { recordUndo -> viewModel.bumpCompositorRevision(recordUndo) },
              onClose = { viewModel.setWorkspace(WorkspaceTab.LAYOUT) },
              modifier = if (isCompactHeight) Modifier.height(170.dp) else Modifier
            )
          }
          WorkspaceTab.VIDEO -> {
            IntegratedVideoPanel(
              viewModel = viewModel,
              onExpandFullVideoEditor = onOpenVideoEditor,
              onOpenTextStudio = onOpenTextStudio,
              onOpenStickerStudio = onOpenStickerStudio,
              onOpenColorGrading = onOpenColorGrading,
              onClose = { viewModel.setWorkspace(WorkspaceTab.LAYOUT) },
              modifier = if (isCompactHeight) Modifier.height(215.dp) else Modifier
            )
          }
          else -> {
            Column(modifier = Modifier.fillMaxWidth()) {
              if (showPinnedTimeline || objectMode == ObjectMode.POSE) {
                TimelineBar(
                  timeline = viewModel.timeline,
                  onPlayToggle = { viewModel.togglePlay() },
                  onStepForward = {
                    viewModel.timeline.stepForward()
                    viewModel.setFrame(viewModel.timeline.currentFrame)
                  },
                  onStepBackward = {
                    viewModel.timeline.stepBackward()
                    viewModel.setFrame(viewModel.timeline.currentFrame)
                  },
                  onJumpStart = {
                    viewModel.timeline.jumpStart()
                    viewModel.setFrame(viewModel.timeline.currentFrame)
                  },
                  onJumpEnd = {
                    viewModel.timeline.jumpEnd()
                    viewModel.setFrame(viewModel.timeline.currentFrame)
                  },
                  onSetFrame = { viewModel.setFrame(it) },
                  onInsertKeyframe = { viewModel.insertKeyframe() },
                  onInsertCameraKeyframe = { viewModel.insertCameraKeyframe() },
                  onInsertMaterialKeyframe = { viewModel.insertMaterialKeyframe() },
                  onCopyKeyframes = { viewModel.copyTimelineKeyframes() },
                  onPasteKeyframes = { viewModel.pasteTimelineKeyframes() },
                  onDeleteKeyframe = { viewModel.deleteKeyframesAtCurrentFrame() },
                  onCycleInterpolation = { viewModel.cycleInterpolationAtCurrentFrame() },
                  onExportAnimation = {
                    scope.launch {
                      val json = viewModel.exportAnimationJson()
                      val saved = FileExportHelper.saveTextFileToDownloads(context, "IN3D_Animation.json", json)
                      exportDialogTitle = "Export Animation Timeline"
                      exportFormatName = "Keyframes & Camera Tracks (.JSON)"
                      exportFileContent = json
                      showExportDialog = true
                      viewModel.showStatus(if (saved) "Saved IN3D_Animation.json to Downloads" else "Animation JSON ready")
                    }
                  },
                  onImportAnimation = {
                    animImportLauncher.launch(arrayOf("application/json", "text/*", "*/*"))
                  },
                  onToggleLoop = { viewModel.toggleTimelineLoop() },
                  onToggleReverse = { viewModel.toggleTimelineReverse() },
                  onBlendFactorChange = { viewModel.setTimelineBlendFactor(it) },
                  onOpenMotionStudio = { showMotionStudioDialog = true },
                  selectedObjectId = selectedObjectId,
                  onClose = {
                    showPinnedTimeline = false
                    if (objectMode == ObjectMode.POSE) {
                      viewModel.setObjectMode(ObjectMode.OBJECT)
                    }
                  },
                  isCompactHeight = true
                )
              }
              BottomStatusBar(
                selectedObject = selectedObj,
                performanceStats = performanceStats,
                isTimelinePinned = showPinnedTimeline,
                onToggleTimeline = { showPinnedTimeline = !showPinnedTimeline },
                onQuickRender = { showRenderDialog = true }
              )
            }
          }
        }
      }
    }
  }

  if (hasPendingRecovery) {
    AlertDialog(
      onDismissRequest = { viewModel.dismissAutosave(context) },
      confirmButton = {
        Button(
          onClick = { viewModel.recoverAutosave(context) },
          colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.textOnAccent)
        ) { Text("Recover Session") }
      },
      dismissButton = {
        TextButton(onClick = { viewModel.dismissAutosave(context) }) { Text("Start Clean", color = palette.textSecondary) }
      },
      title = { Text("Crash Recovery Found", color = palette.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold) },
      text = { Text("An unsaved autosave snapshot from your previous session was detected. Restore it now?", color = palette.textSecondary, fontSize = 12.sp) },
      containerColor = palette.panelSurface
    )
  }

  if (showMeshDiagnostics) {
    MeshDiagnosticsDialog(
      objectName = selectedObj?.name ?: "No mesh selected",
      mesh = selectedObj?.mesh,
      smoothShading = selectedObj?.material?.smoothShading ?: true,
      onRecalculateSmoothNormals = { viewModel.recalculateSelectedSmoothNormals() },
      onSubdivideSmooth = { viewModel.subdivide(smooth = true) },
      onRepairMesh = { viewModel.repairSelectedMesh() },
      onDismiss = { showMeshDiagnostics = false }
    )
  }

  if (showMeshMeasure) {
    MeshMeasureDialog(
      objectName = selectedObj?.name ?: "No mesh selected",
      mesh = selectedObj?.mesh,
      onDismiss = { showMeshMeasure = false }
    )
  }

  if (showAiDialog) {
    AiGeneratorDialog(
      isLoading = isAiGenerating,
      errorMessage = aiError,
      aiSettings = aiSettings,
      connectionResult = aiConnectionResult,
      assistantAnswer = aiAssistantAnswer,
      sceneCommandSummary = aiSceneCommandSummary,
      meshReport = aiMeshReport,
      hasSelectedObject = selectedObj != null,
      onGenerate3D = { prompt, cat ->
        viewModel.generateWithAi(prompt, cat) { showAiDialog = false }
      },
      onExecuteSceneCommand = { cmd -> viewModel.executeAiSceneCommand(cmd) },
      onPickImageFor3D = { hint ->
        pendingImageHint = hint
        pickImageFor3dLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
      },
      onEnhancePrompt = { idea, cat -> viewModel.enhancePromptWithAi(idea, cat) },
      onGenerateTexture = { viewModel.generateAiTexture(it) },
      onGenerateMaterial = { viewModel.generateAiMaterial(it) },
      onRunMeshAi = { repair -> viewModel.analyzeAndRunAiMeshAction(repair) },
      onAskAssistant = { viewModel.askAiModelingAssistant(it) },
      onSaveSettings = { viewModel.updateAiSettings(context, it) },
      onTestConnection = { viewModel.testAiConnection() },
      onRetryLast = { viewModel.retryLastAiAction() },
      onDismiss = { showAiDialog = false }
    )
  }

  if (showAssetStoreDialog) {
    AssetMarketplaceDialog(
      assets = ecosystemAssets,
      downloadProgress = assetDownloadProgress,
      storageStats = storageStats,
      cdnUrl = assetCdnUrl,
      onSaveCdnUrl = { viewModel.setAssetCdnBaseUrl(context, it) },
      onDownloadOrInstall = { viewModel.downloadAndInsertEcosystemAsset(context, it) },
      onInsertAsset = {
        viewModel.insertEcosystemAssetIntoScene(context, it)
        showAssetStoreDialog = false
      },
      onDeletePack = { viewModel.deleteCachedAssetPack(context, it) },
      onDismiss = { showAssetStoreDialog = false }
    )
  }

  if (showCharacterStudioDialog) {
    CharacterStudioDialog(
      onCreateCharacter = { type, h, sh, limb, matPreset, expr, rig, walk, clothing, hair ->
        viewModel.createCharacter(type, h, sh, limb, matPreset, expr, rig, walk, clothing, hair)
      },
      onDismiss = { showCharacterStudioDialog = false }
    )
  }

  if (showPluginDialog) {
    PluginManagerDialog(
      plugins = plugins,
      onTogglePlugin = { id, en -> viewModel.togglePluginEnabled(context, id, en) },
      onRunPlugin = { viewModel.executePlugin(it) },
      onInstallCustomMacro = { name, script -> viewModel.installCustomPlugin(context, name, script) },
      onUninstallPlugin = { viewModel.uninstallCustomPlugin(context, it) },
      onDismiss = { showPluginDialog = false }
    )
  }

  if (availableUpdate != null) {
    UpdateDialog(
      updateInfo = availableUpdate!!,
      downloadState = downloadState,
      onStartDownload = { viewModel.startUpdateDownload(context, availableUpdate!!) },
      onInstallDownloaded = { file -> viewModel.triggerInstall(context, file) },
      onCancelDownload = { viewModel.cancelUpdateDownload() },
      onRemindLater = { viewModel.deferUpdate(context) },
      onDismiss = { viewModel.dismissUpdate() }
    )
  }

  if (showUpdateCenter) {
    UpdateCenterDialog(
      checkState = updateCheckState,
      downloadState = downloadState,
      autoCheckEnabled = autoCheckEnabled,
      wifiOnlyDownload = wifiOnlyDownload,
      onCheckNow = { url -> viewModel.checkForUpdates(context, force = true, customUrl = url) },
      onResetDefaultUrl = { viewModel.resetUpdateServerUrl(context) },
      onToggleAutoCheck = { enabled -> viewModel.setAutoUpdateCheck(context, enabled) },
      onToggleWifiOnly = { wifiOnly -> viewModel.setWifiOnlyDownload(context, wifiOnly) },
      onInstallLocalApkUri = { uri -> viewModel.installLocalApk(context, uri) },
      onInstallDownloadedFile = { file -> viewModel.triggerInstall(context, file) },
      onDismiss = { viewModel.closeUpdateCenter() }
    )
  }

  if (showRenderDialog) {
    val renderCamSnapshot = viewModel.getRenderCameraSnapshot(useActiveSceneCamera = true)
    RenderDialog(
      objects = objects,
      camera = renderCamSnapshot,
      worldSettings = worldSettings,
      vfxSnapshot = vfxSnapshot,
      onUpdateWorldSettings = { viewModel.updateWorldSettings(it) },
      onEnqueueRender = { fileName, width, height -> viewModel.enqueueRenderJob(fileName, width, height) },
      onDismiss = { showRenderDialog = false },
      onSaveImage = { fileName, width, height ->
        viewModel.showStatus("Rendering ${width}x${height} PNG...")
        scope.launch {
          val saved = FileExportHelper.renderSceneToPng(
            context = context,
            objects = objects,
            camera = viewModel.getRenderCameraSnapshot(useActiveSceneCamera = true),
            worldSettings = worldSettings,
            width = width,
            height = height,
            fileName = fileName,
            vfx = vfxSnapshot
          )
          viewModel.showStatus(
            if (saved) "Saved $fileName to Pictures/IN3D_Studio" else "Failed to save render"
          )
        }
      }
    )
  }

  if (showExportDialog) {
    ExportDialog(
      title = exportDialogTitle,
      formatName = exportFormatName,
      fileContent = exportFileContent,
      onDismiss = { showExportDialog = false }
    )
  }

  if (showSaveDialog) {
    SaveProjectDialog(
      initialName = currentProjectName,
      onConfirmSave = { name ->
        showSaveDialog = false
        viewModel.saveProject(context, name)
      },
      onDismiss = { showSaveDialog = false }
    )
  }

  if (showLoadDialog) {
    LoadProjectDialog(
      projects = roomProjects,
      onLoadProject = { entity ->
        viewModel.loadProject(context, entity.fileName) { showLoadDialog = false }
      },
      onDeleteProject = { entity ->
        viewModel.deleteSavedProject(context, entity.fileName)
      },
      onTogglePin = { entity ->
        viewModel.toggleProjectPinned(context, entity.fileName, !entity.isPinned)
      },
      onRefresh = { viewModel.refreshSavedProjects(context) },
      selectedFileName = roomProjects.firstOrNull { it.projectName == currentProjectName }?.fileName,
      cloudProjects = cloudProjects,
      isCloudAuthenticated = authState.isAuthenticated,
      isCloudSyncing = isCloudSyncing,
      cloudSyncError = cloudSyncError,
      onLoadCloudProject = { record ->
        viewModel.loadCloudProject(context, record) { showLoadDialog = false }
      },
      onDeleteCloudProject = { record ->
        viewModel.deleteCloudProject(context, record)
      },
      onSyncCurrentToCloud = {
        viewModel.saveCurrentProjectToCloud(context, currentProjectName)
      },
      onOpenAuth = { showAuthDialog = true },
      onDismiss = { showLoadDialog = false }
    )
  }

  if (show3dTextDialog) {
    Text3dGeneratorDialog(
      onGenerate = { text, depth ->
        viewModel.add3dText(text, depth)
        show3dTextDialog = false
      },
      onDismiss = { show3dTextDialog = false }
    )
  }

  if (showVideoStudioDialog) {
    TurntableVideoStudioDialog(
      onRenderVideo = { fps, durationSec ->
        viewModel.renderTurntableVideo(context, fps, durationSec)
        showVideoStudioDialog = false
      },
      onDismiss = { showVideoStudioDialog = false }
    )
  }

  if (showPdfReaderDialog) {
    PdfReaderDialog(
      onDismiss = { showPdfReaderDialog = false }
    )
  }

  if (showRiggingStudioDialog) {
    RiggingStudioDialog(
      armature = armature,
      selectedBoneId = selectedBoneId,
      weightPaintMode = weightPaintMode,
      weightPaintSubtract = weightPaintSubtract,
      weightPaintRadius = weightPaintBrushRadius,
      facialAnimator = viewModel.facialAnimator,
      hasSelectedMesh = selectedObj?.mesh != null,
      onGeneratePreset = { viewModel.generateRigPreset(it) },
      onSelectBone = { viewModel.selectBoneById(it) },
      onAddCustomBone = { name, pid -> viewModel.addCustomBone(name, pid) },
      onDeleteBone = { viewModel.deleteSelectedBone() },
      onMirrorBone = { viewModel.mirrorSelectedBone() },
      onMirrorPose = { viewModel.mirrorArmaturePose() },
      onToggleBoneLimits = { viewModel.updateSelectedBoneLimits(it) },
      onPoseChanged = { viewModel.applyArmaturePoseToSelected() },
      onSolveTwoBoneIk = { u, l, t -> viewModel.solveArmatureIk(u, l, t) },
      onSolveFabrikIk = { ch, t -> viewModel.solveFabrikIk(ch, t) },
      onSolveFootGroundAlign = { viewModel.solveFootGroundAlign() },
      onSolveHeadLookAt = { viewModel.solveHeadLookAtCamera() },
      onResetPose = { viewModel.resetArmaturePose() },
      onComputeAutoWeights = { viewModel.computeAutoSkinWeights() },
      onToggleWeightPaint = { viewModel.toggleWeightPaintMode() },
      onSetWeightSubtract = { viewModel.setWeightPaintSubtract(it) },
      onSetWeightRadius = { viewModel.setWeightPaintBrushRadius(it) },
      onSmoothWeights = { viewModel.smoothSkinWeights() },
      onMirrorWeights = { viewModel.mirrorSkinWeights() },
      onTransferWeights = { viewModel.transferSkinWeightsToSelected() },
      onSetFacialExpression = { viewModel.setFacialExpression(it) },
      onSetJawOpen = { viewModel.setJawOpen(it) },
      onToggleAutoBlink = { viewModel.toggleAutoBlink() },
      onToggleLipSync = { viewModel.toggleLipSync() },
      onSetEyelidOpen = { left, right -> viewModel.setEyelidOpen(left, right) },
      onSetEyebrowState = { left, right, tilt -> viewModel.setEyebrowState(left, right, tilt) },
      onTriggerManualBlink = { viewModel.triggerManualBlink() },
      onSetFingerCurl = { isRight, finger, curl -> viewModel.setFingerCurl(isRight, finger, curl) },
      onApplyHandGesture = { isRight, gesture -> viewModel.applyHandGesture(isRight, gesture) },
      onDismiss = { showRiggingStudioDialog = false }
    )
  }

  if (showMotionStudioDialog) {
    MotionStudioDialog(
      walkCfg = walkCycleConfig,
      activeBvhClip = activeBvhClip,
      isControllerActive = viewModel.characterController.isActive,
      onUpdateWalkConfig = { viewModel.updateWalkCycleConfig(it) },
      onPreviewAction = { viewModel.previewCharacterAction(it) },
      onBakeAction = { act, moveRoot, cycles -> viewModel.bakeCharacterAction(act, moveRoot, cycles) },
      onToggleControllerMode = { viewModel.toggleCharacterController() },
      onLoadSampleBvh = { viewModel.loadSampleBvhClip() },
      onImportBvhFile = { bvhImportLauncher.launch(arrayOf("*/*")) },
      onRetargetBvh = { extractRoot, smooth -> viewModel.retargetActiveBvh(extractRoot, smooth) },
      onExportBvh = {
        scope.launch {
          val bvh = viewModel.exportBvhString()
          val saved = FileExportHelper.saveTextFileToDownloads(context, "IN3D_Motion.bvh", bvh)
          exportDialogTitle = "Export Biovision Motion (.BVH)"
          exportFormatName = "BVH Motion Capture (.BVH)"
          exportFileContent = bvh
          showMotionStudioDialog = false
          showExportDialog = true
          viewModel.showStatus(if (saved) "Saved IN3D_Motion.bvh to Downloads" else "BVH ready to copy")
        }
      },
      onDismiss = { showMotionStudioDialog = false }
    )
  }

  if (showPhysicsStudioDialog) {
    PhysicsSettingsDialog(
      worldSettings = physicsWorldSettings,
      ragdollSolver = viewModel.ragdollSolver,
      hasSelectedObject = selectedObj != null,
      hasArmature = armature != null,
      onUpdateWorld = { viewModel.updatePhysicsWorldSettings(it) },
      onSetBodyRole = { viewModel.setSelectedBodyRole(it) },
      onSetRagdollMode = { viewModel.setRagdollMode(it) },
      onSetRagdollBlend = { viewModel.setRagdollBlend(it) },
      onTriggerRagdollBlast = { viewModel.triggerRagdollImpulse() },
      onRagdollGetUp = { viewModel.triggerRagdollGetUpRecovery() },
      onBakePhysics = { viewModel.bakePhysicsToTimeline() },
      onBakeRagdoll = { viewModel.bakeRagdollToTimeline() },
      onResetAll = { viewModel.resetPhysics() },
      onDismiss = { showPhysicsStudioDialog = false }
    )
  }

  if (showCharacterLibraryDialog) {
    CharacterLibraryDialog(
      onSpawnCharacter = { preset, heightScale, shoulderWidth, limbThickness, matPreset, withRig, withKeys, withWalk, clothing, hair, expr ->
        viewModel.spawnCharacterFromPreset(
          preset = preset,
          heightScale = heightScale,
          shoulderWidth = shoulderWidth,
          limbThickness = limbThickness,
          materialPreset = matPreset,
          withRig = withRig,
          withShapeKeys = withKeys,
          withWalkCycle = withWalk,
          clothingStyle = clothing,
          hairStyle = hair,
          initialExpression = expr
        )
        showCharacterLibraryDialog = false
      },
      onDismiss = { showCharacterLibraryDialog = false }
    )
  }

  if (showVehicleStudioDialog) {
    VehicleStudioDialog(
      onSpawnVehicle = { spec ->
        viewModel.spawnVehicle(spec)
        showVehicleStudioDialog = false
      },
      onDismiss = { showVehicleStudioDialog = false }
    )
  }

  if (showDestructionStudioDialog) {
    DestructionStudioDialog(
      selectedObject = selectedObj,
      allObjects = objects,
      onDismiss = { showDestructionStudioDialog = false },
      onFractureObject = { preset, fragCount, impactPoint, impactForce ->
        viewModel.fractureSelectedObject(preset, fragCount, impactPoint, impactForce)
      },
      onCharacterImpact = { charObj, targetObj, preset, isKick ->
        viewModel.triggerCharacterDestructionImpact(charObj, targetObj, preset, isKick)
      }
    )
  }

  if (showDiagnosticsDialog) {
    DeveloperDiagnosticsDialog(
      onDismiss = { showDiagnosticsDialog = false }
    )
  }

  if (showAuthDialog) {
    AuthDialog(
      onDismiss = { showAuthDialog = false },
      onAuthSuccess = { email ->
        showAuthDialog = false
        viewModel.showStatus("Signed in: $email")
      },
      onSignOut = {
        viewModel.signOutAccount(context)
      }
    )
  }

  if (showRecordingLibraryDialog) {
    RecordingLibraryDialog(
      items = savedRecordings,
      onDismiss = { showRecordingLibraryDialog = false },
      onDelete = { viewModel.deleteRecording(context, it) },
      onRename = { item, name -> viewModel.renameRecording(context, item, name) },
      pendingRetryPath = recordingSessionState.pendingRetryFilePath,
      lastError = recordingSessionState.lastError,
      onRetrySave = { viewModel.retrySavePendingRecording(context) }
    )
  }

  if (showShortcutsDialog) {
    KeyboardShortcutsDialog(
      onDismiss = { showShortcutsDialog = false }
    )
  }

  if (showSettingsDialog) {
    SettingsDialog(
      viewModel = viewModel,
      onOpenAuth = { showAuthDialog = true },
      onOpenDiagnostics = { showDiagnosticsDialog = true },
      onDismiss = { showSettingsDialog = false }
    )
  }

  if (showGeometryBrowserDialog) {
    GeometryBrowserDialog(
      viewModel = viewModel,
      onOpenCharacterLibrary = {
        showGeometryBrowserDialog = false
        initialAssetLibraryTab = AssetLibraryTab.HUMANS
        showAssetLibraryDialog = true
      },
      onOpenCharacterStudio = {
        showGeometryBrowserDialog = false
        showCharacterStudioDialog = true
      },
      onDismiss = { showGeometryBrowserDialog = false }
    )
  }

  if (showCameraStudioDialog) {
    CameraStudioDialog(
      viewModel = viewModel,
      onDismiss = { showCameraStudioDialog = false }
    )
  }

  if (showFurStudioDialog) {
    FurStudioDialog(
      viewModel = viewModel,
      onDismiss = { showFurStudioDialog = false }
    )
  }

  if (showUvEditorDialog) {
    val uvRevision = viewportRevision // Force preview refresh after UV ops
    UvEditorDialog(
      objectName = selectedObj?.name ?: "No mesh selected",
      mesh = selectedObj?.mesh,
      onUnwrap = { viewModel.unwrapSelectedUvs(it) },
      onFlipU = { viewModel.flipSelectedUvsU() },
      onFlipV = { viewModel.flipSelectedUvsV() },
      onRotate = { viewModel.rotateSelectedUvs90() },
      onFit = { viewModel.fitSelectedUvs() },
      onDismiss = { showUvEditorDialog = false }
    )
  }

  if (showDeleteArmatureConfirm) {
    AlertDialog(
      onDismissRequest = { showDeleteArmatureConfirm = false },
      title = { Text("Delete Armature Rig?", color = palette.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold) },
      text = {
        Text(
          "This removes the skeleton armature and clears bone pose tracks while keeping your 3D meshes and scene objects intact.",
          color = palette.textSecondary,
          fontSize = 12.sp
        )
      },
      confirmButton = {
        Button(
          onClick = {
            viewModel.deleteArmature(restoreBaseMesh = true)
            showDeleteArmatureConfirm = false
          },
          colors = ButtonDefaults.buttonColors(containerColor = palette.danger, contentColor = palette.textOnAccent),
          modifier = Modifier.testTag("btn_confirm_delete_armature")
        ) { Text("Delete Rig") }
      },
      dismissButton = {
        TextButton(onClick = { showDeleteArmatureConfirm = false }) { Text("Cancel", color = palette.textSecondary) }
      },
      containerColor = palette.panelSurface
    )
  }

  lastGlbImportReport?.let { report ->
    AlertDialog(
      onDismissRequest = { viewModel.dismissGlbImportReport() },
      title = {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Icon(
            if (report.isSuccess) Icons.Default.CheckCircle else Icons.Default.Error,
            contentDescription = null,
            tint = if (report.isSuccess) palette.positive else palette.danger,
            modifier = Modifier.size(20.dp)
          )
          Text("${report.format} Import Summary", color = palette.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
      },
      text = {
        Column(
          modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
          Text(report.fileName, color = palette.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
          Text("Nodes: ${report.nodeCount} • Meshes: ${report.meshCount} • Primitives: ${report.primitiveCount}", color = palette.textPrimary, fontSize = 11.sp)
          Text("Vertices: ${report.vertexCount} • Triangles: ${report.triangleCount}", color = palette.textPrimary, fontSize = 11.sp)
          Text("Materials: ${report.materialCount} • Textures: ${report.textureCount} • Skins: ${report.skinCount}", color = palette.textSecondary, fontSize = 11.sp)
          Text("Normalization Scale: ${"%.3f".format(report.normalizationScale)}x", color = palette.secondaryAccent, fontSize = 11.sp)
          if (!report.error.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            Text("Error: ${report.error}", color = palette.danger, fontSize = 11.sp)
          }
          if (report.warnings.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text("Warnings:", color = palette.warning, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            report.warnings.forEach { w ->
              Text("• $w", color = palette.textSecondary, fontSize = 10.sp)
            }
          }
        }
      },
      confirmButton = {
        Button(
          onClick = { viewModel.dismissGlbImportReport() },
          colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.textOnAccent)
        ) { Text("OK") }
      },
      containerColor = palette.panelSurface
    )
  }

  if (showHistoryDialog) {
    var checkpointName by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { showHistoryDialog = false },
      modifier = Modifier.testTag("dialog_edit_history"),
      title = {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Icon(Icons.Default.History, contentDescription = null, tint = palette.accent, modifier = Modifier.size(20.dp))
          Text("Edit History & Checkpoints", color = palette.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
      },
      text = {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 400.dp)
            .verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            OutlinedTextField(
              value = checkpointName,
              onValueChange = { checkpointName = it },
              placeholder = { Text("Checkpoint name", fontSize = 11.sp, color = palette.textMuted) },
              singleLine = true,
              modifier = Modifier.weight(1f),
              colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = palette.textPrimary,
                unfocusedTextColor = palette.textPrimary,
                focusedBorderColor = palette.accent,
                unfocusedBorderColor = palette.border
              )
            )
            Button(
              onClick = {
                viewModel.createCheckpoint(checkpointName)
                checkpointName = ""
              },
              colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
              modifier = Modifier.height(48.dp).testTag("btn_create_checkpoint")
            ) {
              Text("Save", fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
          }

          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(
              onClick = { viewModel.undo() },
              enabled = canUndo,
              modifier = Modifier.weight(1f).height(40.dp).testTag("btn_history_undo")
            ) {
              Text("Undo (${undoHistoryLabels.size})", fontSize = 11.sp, color = if (canUndo) palette.textPrimary else palette.textMuted)
            }
            OutlinedButton(
              onClick = { viewModel.redo() },
              enabled = canRedo,
              modifier = Modifier.weight(1f).height(40.dp).testTag("btn_history_redo")
            ) {
              Text("Redo (${redoHistoryLabels.size})", fontSize = 11.sp, color = if (canRedo) palette.textPrimary else palette.textMuted)
            }
          }

          Text("Saved Checkpoints (${checkpoints.size})", color = palette.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
          if (checkpoints.isEmpty()) {
            Text("No checkpoints saved yet.", color = palette.textSecondary, fontSize = 11.sp)
          } else {
            checkpoints.forEach { cp ->
              Surface(
                color = palette.cardBg,
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(1.dp, palette.border),
                modifier = Modifier.fillMaxWidth()
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(cp.name, color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text("${cp.objectCount} objects", color = palette.textSecondary, fontSize = 10.sp)
                  }
                  Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                      onClick = {
                        viewModel.restoreCheckpoint(cp.id)
                        showHistoryDialog = false
                      },
                      modifier = Modifier.height(36.dp).testTag("btn_restore_checkpoint_${cp.id}")
                    ) {
                      Text("Restore", color = palette.secondaryAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    IconButton(
                      onClick = { viewModel.deleteCheckpoint(cp.id) },
                      modifier = Modifier.size(36.dp)
                    ) {
                      Icon(Icons.Default.Delete, contentDescription = "Delete checkpoint", tint = palette.danger, modifier = Modifier.size(16.dp))
                    }
                  }
                }
              }
            }
          }

          Text("Undo Stack (Latest First)", color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
          if (undoHistoryLabels.isEmpty()) {
            Text("No edit commands recorded.", color = palette.textMuted, fontSize = 11.sp)
          } else {
            undoHistoryLabels.take(12).forEachIndexed { idx, label ->
              Text("${idx + 1}. $label", color = palette.textPrimary, fontSize = 11.sp)
            }
          }
          if (redoHistoryLabels.isNotEmpty()) {
            Text("Redo Stack", color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            redoHistoryLabels.take(8).forEachIndexed { idx, label ->
              Text("${idx + 1}. $label", color = palette.textSecondary, fontSize = 11.sp)
            }
          }
        }
      },
      confirmButton = {
        Button(
          onClick = { showHistoryDialog = false },
          colors = ButtonDefaults.buttonColors(containerColor = palette.accent)
        ) { Text("Close") }
      },
      containerColor = palette.panelSurface
    )
  }

  if (showMassiveExpansionDialog) {
    MassiveExpansionDialog(
      onDismiss = { showMassiveExpansionDialog = false },
      onSpawnAsset = { assetId, assetName ->
        viewModel.spawnExpansionAsset(assetId, assetName)
      }
    )
  }

  if (showAssetLibraryDialog) {
    RealisticAssetLibraryDialog(
      initialTab = initialAssetLibraryTab,
      selectedSceneObject = selectedObj,
      onSpawnHuman = { preset, matPreset, props, clothing, hair, expr, rig, shapeKeys, walkCycle ->
        viewModel.spawnCharacterFromPreset(
          preset = preset,
          materialPreset = matPreset,
          withRig = rig,
          withShapeKeys = shapeKeys,
          withWalkCycle = walkCycle,
          clothingStyle = clothing,
          hairStyle = hair,
          initialExpression = expr,
          proportions = props
        )
        showAssetLibraryDialog = false
      },
      onSpawnClothing = { spec, customColor, fabric, attachToSelected ->
        viewModel.spawnClothingItem(
          spec = spec,
          customColor = customColor,
          fabric = fabric,
          attachToSelected = attachToSelected
        )
        showAssetLibraryDialog = false
      },
      onSpawnHair = { spec, hairColor, roughness, attachToSelected ->
        viewModel.spawnHairItem(
          spec = spec,
          hairColor = hairColor,
          roughness = roughness,
          attachToSelected = attachToSelected
        )
        showAssetLibraryDialog = false
      },
      onSpawnObject = { spec ->
        viewModel.spawnRealisticObject(spec)
        showAssetLibraryDialog = false
      },
      onImportCustomAsset = {
        showAssetLibraryDialog = false
        importModelLauncher.launch(arrayOf("*/*"))
      },
      onDismiss = { showAssetLibraryDialog = false }
    )
  }

  if (showUniversalSearchDialog) {
    val searchEntries = remember(selectedObj, authState.isAuthenticated, showPinnedTimeline) {
      listOf(
        UniversalSearchEntry("prim_cube", "Add Cube", "Geometry", "Spawn clay cube at origin", "box mesh primitive", Icons.Default.AddBox) { viewModel.addPrimitive("cube") },
        UniversalSearchEntry("prim_sphere", "Add Sphere", "Geometry", "Spawn smooth clay sphere", "ball globe mesh", Icons.Default.Circle) { viewModel.addPrimitive("sphere") },
        UniversalSearchEntry("prim_cylinder", "Add Cylinder", "Geometry", "Spawn cylinder primitive", "tube pillar mesh", Icons.Default.ViewInAr) { viewModel.addPrimitive("cylinder") },
        UniversalSearchEntry("prim_cloth", "Add Cloth Plane", "Physics", "Spawn interactive simulated cloth", "fabric drape cloth", Icons.Default.Layers) { viewModel.addPrimitive("cloth") },
        UniversalSearchEntry("prim_human", "Asset & Human Library", "Characters", "Realistic & Clay male/female rigged humans", "person character avatar", Icons.Default.AccessibilityNew) {
          initialAssetLibraryTab = AssetLibraryTab.HUMANS
          showAssetLibraryDialog = true
        },
        UniversalSearchEntry("char_studio", "Character Creator Studio", "Characters", "Customize face, body, hair & clothing", "morph proportions rig", Icons.Default.Person) { showCharacterStudioDialog = true },
        UniversalSearchEntry("rig_studio", "Rigging & Weight Paint Studio", "Rigging", "Bone hierarchy, IK/FK & auto weights", "skeleton skinning armature", Icons.Default.AccountTree) { showRiggingStudioDialog = true },
        UniversalSearchEntry("mode_sculpt", "Sculpt Mode", "Modes", "Organic clay sculpting brushes & dyntopo", "clay brush carve", Icons.Default.Brush) { viewModel.setObjectMode(ObjectMode.SCULPT) },
        UniversalSearchEntry("mode_edit", "Edit Mode", "Modes", "Vertex, edge & face modeling tools", "extrude bevel inset", Icons.Default.Edit) { viewModel.setObjectMode(ObjectMode.EDIT) },
        UniversalSearchEntry("mode_pose", "Pose Mode", "Modes", "Articulate rigged skeleton joints", "bones ik fk animation", Icons.Default.Accessibility) { viewModel.setObjectMode(ObjectMode.POSE) },
        UniversalSearchEntry("gizmo_scale", "Scale Gizmo (Uniform & Axis)", "Tools", "Scale along X/Y/Z or corner handles", "resize size transform", Icons.Default.AspectRatio) { viewModel.setGizmoMode(GizmoMode.SCALE) },
        UniversalSearchEntry("suite_video", "Video Editor Suite", "Suites", "Full multi-track timeline & clip editor", "video cut audio", Icons.Default.Movie) { onOpenVideoEditor() },
        UniversalSearchEntry("suite_text", "Text Studio", "Suites", "Typography & motion title overlays", "font title captions", Icons.Default.Title) { onOpenTextStudio() },
        UniversalSearchEntry("suite_stickers", "Sticker Studio", "Suites", "Stickers & graphic overlays", "emoji decal overlay", Icons.Default.EmojiEmotions) { onOpenStickerStudio() },
        UniversalSearchEntry("suite_grading", "Color Grading Suite", "Suites", "LUTs, exposure, contrast & tint", "lut tone color", Icons.Default.Palette) { onOpenColorGrading() },
        UniversalSearchEntry("suite_env", "Environment Studio", "Suites", "Procedural terrain, skies, lighting & grids", "sky world terrain", Icons.Default.Public) { onOpenEnvironmentStudio() },
        UniversalSearchEntry("suite_gamedev", "GameDev Blueprint & Logic", "Suites", "Visual scripting & playable logic", "game logic script", Icons.Default.SportsEsports) { onOpenGameDev() },
        UniversalSearchEntry("sky_day", "Day Sky Preset", "Environment", "Bright daylight sun & clear sky", "sun daylight morning", Icons.Default.WbSunny) { viewModel.applyQuickEnvironmentPreset("day") },
        UniversalSearchEntry("sky_night", "Night Sky Preset", "Environment", "Moonlight night sky & stars", "moon dark night", Icons.Default.DarkMode) { viewModel.applyQuickEnvironmentPreset("night") },
        UniversalSearchEntry("sky_sunset", "Sunset Sky Preset", "Environment", "Golden hour warm lighting", "dusk evening golden", Icons.Default.WbTwilight) { viewModel.applyQuickEnvironmentPreset("sunset") },
        UniversalSearchEntry("sky_starry", "Starry Sky Preset", "Environment", "Deep night sky with bright stars", "stars galaxy night", Icons.Default.NightsStay) { viewModel.applyQuickEnvironmentPreset("starry") },
        UniversalSearchEntry("grid_tech", "Technical Drafting Grid", "Grid", "Fine engineering grid with crosshairs", "cad drafting precision", Icons.Default.GridOn) { viewModel.setGridStyle(GridStyle.TECHNICAL_DRAFTING) },
        UniversalSearchEntry("grid_blueprint", "Blueprint Floor Grid", "Grid", "Deep blueprint cyan drafting floor", "blueprint architectural", Icons.Default.Grid4x4) { viewModel.setGridStyle(GridStyle.BLUEPRINT) },
        UniversalSearchEntry("grid_radial", "Radial Polar Grid", "Grid", "Concentric polar rings & spokes", "polar circle radial", Icons.Default.TrackChanges) { viewModel.setGridStyle(GridStyle.RADIAL) },
        UniversalSearchEntry("grid_custom_tex", "Import Custom Floor Texture", "Grid", "Pick gallery image for 3D floor grid", "road grass ground image", Icons.Default.Image) {
          pickFloorTextureLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        },
        UniversalSearchEntry("dock_timeline", "Toggle Pinned Timeline", "Animation", "Show or hide timeline across all tabs", "keyframes playback loop", Icons.Default.Animation) { showPinnedTimeline = !showPinnedTimeline },
        UniversalSearchEntry("physics_studio", "Physics & Cloth Studio", "Physics", "Rigid body, cloth drape & wind settings", "gravity collision ragdoll", Icons.Default.Bolt) { showPhysicsStudioDialog = true },
        UniversalSearchEntry("cloud_auth", "Cloud Account & Sync", "Cloud", "Sign in with Google to sync projects", "firestore backup save", Icons.Default.CloudDone) { showAuthDialog = true },
        UniversalSearchEntry("new_project", "New Project", "File", "Create a fresh uniquely named scene", "reset clear scene", Icons.Default.CreateNewFolder) { viewModel.resetScene() },
        UniversalSearchEntry("user_manual", "Open User Manual", "Help", "Searchable guide for all IN3D features", "docs help tutorial", Icons.Default.MenuBook) { showUserManualDialog = true },
        UniversalSearchEntry("quick_render", "Render Image (PBR / HDRI)", "Render", "Export high-res rendered PNG", "camera export render", Icons.Default.AutoAwesome) { showRenderDialog = true }
      )
    }
    UniversalSearchDialog(
      entries = searchEntries,
      onDismiss = { showUniversalSearchDialog = false }
    )
  }

  if (showUserManualDialog) {
    UserManualDialog(
      onDismiss = { showUserManualDialog = false }
    )
  }
}

@Composable
private fun WorkspaceSuitesAndEnvironmentBar(
  worldSettings: com.example.engine.WorldSettings,
  activeWeather: WeatherPreset,
  showEnvQuickStrip: Boolean,
  onToggleEnvQuickStrip: () -> Unit,
  onOpenVideoEditor: () -> Unit,
  onOpenTextStudio: () -> Unit,
  onOpenStickerStudio: () -> Unit,
  onOpenColorGrading: () -> Unit,
  onOpenEnvironmentStudio: () -> Unit,
  onOpenGameDev: () -> Unit,
  onApplySkyPreset: (String) -> Unit,
  onCycleWeather: () -> Unit,
  onSelectGridStyle: (GridStyle) -> Unit,
  onPickFloorTexture: () -> Unit,
  onAmbientChange: (Float) -> Unit
) {
  val palette = LocalStudioPalette.current
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .background(palette.panelBg)
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .height(34.dp)
        .horizontalScroll(rememberScrollState())
        .padding(horizontal = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
      Text("Suites:", color = palette.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
      val suites = listOf(
        Triple("Video Editor", "btn_suite_video_editor", onOpenVideoEditor),
        Triple("Text Studio", "btn_suite_text_studio", onOpenTextStudio),
        Triple("Stickers", "btn_suite_sticker_studio", onOpenStickerStudio),
        Triple("Color Grading", "btn_suite_color_grading", onOpenColorGrading),
        Triple("Environment", "btn_suite_environment", onOpenEnvironmentStudio),
        Triple("GameDev", "btn_suite_gamedev", onOpenGameDev)
      )
      suites.forEach { (label, tag, onClick) ->
        Surface(
          shape = RoundedCornerShape(6.dp),
          color = palette.cardBg,
          border = BorderStroke(1.dp, palette.border),
          modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .testTag(tag)
        ) {
          Text(
            label,
            color = palette.textPrimary,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
          )
        }
      }
      Surface(
        shape = RoundedCornerShape(6.dp),
        color = if (showEnvQuickStrip) palette.accent.copy(alpha = 0.22f) else palette.cardBg,
        border = BorderStroke(1.dp, if (showEnvQuickStrip) palette.accent else palette.border),
        modifier = Modifier
          .clip(RoundedCornerShape(6.dp))
          .clickable(onClick = onToggleEnvQuickStrip)
          .testTag("btn_toggle_env_quick_strip")
      ) {
        Text(
          if (showEnvQuickStrip) "Env & Grid ▲" else "Env & Grid ▼",
          color = if (showEnvQuickStrip) palette.accent else palette.textSecondary,
          fontSize = 10.sp,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
      }
    }
    if (showEnvQuickStrip) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .height(34.dp)
          .background(palette.header.copy(alpha = 0.72f))
          .horizontalScroll(rememberScrollState())
          .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
      ) {
        Text("Sky:", color = palette.secondaryAccent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        listOf("Day" to "day", "Night" to "night", "Sunset" to "sunset", "Starry" to "starry").forEach { (lbl, key) ->
          Surface(
            shape = RoundedCornerShape(5.dp),
            color = palette.cardBg,
            border = BorderStroke(1.dp, palette.border),
            modifier = Modifier
              .clip(RoundedCornerShape(5.dp))
              .clickable { onApplySkyPreset(key) }
              .testTag("btn_quick_sky_$key")
          ) {
            Text(lbl, color = palette.textPrimary, fontSize = 9.5.sp, modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp))
          }
        }
        Surface(
          shape = RoundedCornerShape(5.dp),
          color = palette.cardBg,
          border = BorderStroke(1.dp, palette.secondaryAccent.copy(alpha = 0.65f)),
          modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .clickable(onClick = onCycleWeather)
            .testTag("btn_quick_weather")
        ) {
          Text(
            "Weather: ${activeWeather.label.substringBefore(" ")}",
            color = palette.secondaryAccent,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
          )
        }
        Text("Grid:", color = palette.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        GridStyle.entries.forEach { gs ->
          val active = worldSettings.gridStyle == gs
          Surface(
            shape = RoundedCornerShape(5.dp),
            color = if (active) palette.accent else palette.cardBg,
            border = BorderStroke(1.dp, if (active) palette.accentLight else palette.border),
            modifier = Modifier
              .clip(RoundedCornerShape(5.dp))
              .clickable { onSelectGridStyle(gs) }
              .testTag("btn_quick_grid_${gs.name.lowercase()}")
          ) {
            Text(
              gs.label,
              color = if (active) palette.textOnAccent else palette.textPrimary,
              fontSize = 9.5.sp,
              fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
              modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
            )
          }
        }
        Surface(
          shape = RoundedCornerShape(5.dp),
          color = palette.cardBg,
          border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.8f)),
          modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .clickable(onClick = onPickFloorTexture)
            .testTag("btn_quick_floor_tex")
        ) {
          Text(
            "Floor Tex",
            color = palette.accent,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
          )
        }
        Text("Ambient:", color = palette.textSecondary, fontSize = 9.5.sp)
        Slider(
          value = worldSettings.ambientIntensity.coerceIn(0f, 1.5f),
          onValueChange = onAmbientChange,
          valueRange = 0f..1.5f,
          modifier = Modifier.width(88.dp).height(22.dp),
          colors = SliderDefaults.colors(thumbColor = palette.accent, activeTrackColor = palette.accent)
        )
      }
    }
    HorizontalDivider(color = palette.border, thickness = 0.8.dp)
  }
}

@Composable
private fun SculptBrushSettingsBar(
  engine: com.example.engine.SculptEngine,
  onExit: (() -> Unit)? = null,
  modifier: Modifier = Modifier
) {
  val palette = LocalStudioPalette.current
  var radius by remember { mutableFloatStateOf(engine.radius) }
  var strength by remember { mutableFloatStateOf(engine.strength) }
  var symX by remember { mutableStateOf(engine.symmetryX) }
  var symY by remember { mutableStateOf(engine.symmetryY) }
  var symZ by remember { mutableStateOf(engine.symmetryZ) }
  var dyntopo by remember { mutableStateOf(engine.dyntopoEnabled) }

  Card(
    modifier = modifier.width(236.dp),
    colors = CardDefaults.cardColors(containerColor = palette.header.copy(alpha = 0.94f)),
    shape = RoundedCornerShape(8.dp)
  ) {
    Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text("Brush: ${engine.currentBrush.label}", color = palette.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        if (onExit != null) {
          Surface(
            shape = RoundedCornerShape(5.dp),
            color = palette.danger.copy(alpha = 0.2f),
            border = BorderStroke(1.dp, palette.danger),
            modifier = Modifier
              .clip(RoundedCornerShape(5.dp))
              .clickable(onClick = onExit)
              .testTag("btn_exit_sculpt_mode")
          ) {
            Text(
              "Exit Sculpt",
              color = palette.danger,
              fontSize = 9.5.sp,
              fontWeight = FontWeight.Bold,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
          }
        }
      }
      Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        SmallToggleChip("Sym X", symX, palette.accent) { symX = !symX; engine.symmetryX = symX }
        SmallToggleChip("Y", symY, palette.accent) { symY = !symY; engine.symmetryY = symY }
        SmallToggleChip("Z", symZ, palette.accent) { symZ = !symZ; engine.symmetryZ = symZ }
        SmallToggleChip("Dyntopo", dyntopo, palette.secondaryAccent) { dyntopo = !dyntopo; engine.dyntopoEnabled = dyntopo }
      }
      Text("Radius: ${"%.2f".format(radius)}", color = palette.textSecondary, fontSize = 10.sp)
      Slider(
        value = radius,
        onValueChange = { radius = it; engine.radius = it },
        valueRange = 0.1f..1.5f,
        modifier = Modifier.height(22.dp),
        colors = SliderDefaults.colors(thumbColor = palette.accent, activeTrackColor = palette.accent)
      )
      Text("Strength: ${"%.2f".format(strength)}", color = palette.textSecondary, fontSize = 10.sp)
      Slider(
        value = strength,
        onValueChange = { strength = it; engine.strength = it },
        valueRange = 0.05f..1.0f,
        modifier = Modifier.height(22.dp),
        colors = SliderDefaults.colors(thumbColor = palette.accent, activeTrackColor = palette.accent)
      )
    }
  }
}

@Composable
private fun SmallToggleChip(
  label: String,
  selected: Boolean,
  activeColor: Color = LocalStudioPalette.current.accent,
  onClick: () -> Unit
) {
  val palette = LocalStudioPalette.current
  FilterChip(
    selected = selected,
    onClick = onClick,
    label = { Text(label, fontSize = 9.sp) },
    colors = FilterChipDefaults.filterChipColors(
      selectedContainerColor = activeColor,
      selectedLabelColor = Color.White,
      containerColor = palette.cardBg,
      labelColor = palette.textPrimary
    ),
    modifier = Modifier.height(26.dp)
  )
}

@Composable
private fun BottomStatusBar(
  selectedObject: com.example.engine.SceneObject?,
  performanceStats: PerformanceStats,
  isTimelinePinned: Boolean = false,
  onToggleTimeline: () -> Unit = {},
  onQuickRender: () -> Unit
) {
  val palette = LocalStudioPalette.current
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .height(34.dp)
      .background(palette.header)
      .padding(horizontal = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier
        .weight(1f)
        .horizontalScroll(rememberScrollState())
    ) {
      Text(
        if (selectedObject != null) "Selected: ${selectedObject.name}" else "No Selection",
        color = palette.textPrimary,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1
      )
      val mesh = selectedObject?.mesh
      if (mesh != null) {
        Text(
          "V:${mesh.vertices.size} F:${mesh.faces.size} • ${performanceStats.activeLodLabel} • ${performanceStats.usedHeapMb}MB • ${performanceStats.autosaveStatus}",
          color = palette.textSecondary,
          fontSize = 10.sp,
          maxLines = 1
        )
      }
    }
    Spacer(Modifier.width(6.dp))
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
      Surface(
        shape = RoundedCornerShape(6.dp),
        color = if (isTimelinePinned) palette.accent.copy(alpha = 0.22f) else palette.cardBg,
        border = BorderStroke(1.dp, if (isTimelinePinned) palette.accent else palette.border),
        modifier = Modifier
          .clip(RoundedCornerShape(6.dp))
          .clickable(onClick = onToggleTimeline)
          .testTag("btn_status_timeline")
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Icon(
            Icons.Default.Animation,
            null,
            tint = if (isTimelinePinned) palette.accent else palette.textPrimary,
            modifier = Modifier.size(13.dp)
          )
          Spacer(Modifier.width(4.dp))
          Text(
            "Timeline",
            color = if (isTimelinePinned) palette.accent else palette.textPrimary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
          )
        }
      }
      Surface(
        shape = RoundedCornerShape(6.dp),
        color = palette.cardBg,
        border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.7f)),
        modifier = Modifier
          .clip(RoundedCornerShape(6.dp))
          .clickable(onClick = onQuickRender)
          .testTag("btn_status_render")
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Icon(Icons.Default.AutoAwesome, null, tint = palette.accent, modifier = Modifier.size(13.dp))
          Spacer(Modifier.width(4.dp))
          Text("Render", color = palette.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
      }
    }
  }
}
