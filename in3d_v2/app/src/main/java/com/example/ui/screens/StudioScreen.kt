package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.engine.PerformanceStats
import com.example.engine.ViewPreset
import com.example.io.FileExportHelper
import com.example.model3d.ObjectMode
import com.example.physics.ParticlePreset
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.viewmodel.StudioViewModel
import kotlinx.coroutines.launch

@Composable
fun StudioScreen(
  viewModel: StudioViewModel,
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  val objects by viewModel.objects.collectAsStateWithLifecycle()
  val selectedObjectId by viewModel.selectedObjectId.collectAsStateWithLifecycle()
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
  val statusMsg by viewModel.statusMessage.collectAsStateWithLifecycle()
  val worldSettings by viewModel.worldSettings.collectAsStateWithLifecycle()
  val performanceStats by viewModel.performanceStats.collectAsStateWithLifecycle()
  val storageStats by viewModel.storageStats.collectAsStateWithLifecycle()
  val viewportRevision by viewModel.viewportRevision.collectAsStateWithLifecycle()
  val particlesSnapshot by viewModel.particlesSnapshot.collectAsStateWithLifecycle()
  val currentProjectName by viewModel.currentProjectName.collectAsStateWithLifecycle()
  val savedProjects by viewModel.savedProjects.collectAsStateWithLifecycle()
  val hasPendingRecovery by viewModel.hasPendingRecovery.collectAsStateWithLifecycle()
  val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

  val aiSettings by viewModel.aiSettings.collectAsStateWithLifecycle()
  val isAiGenerating by viewModel.isAiGenerating.collectAsStateWithLifecycle()
  val aiError by viewModel.aiError.collectAsStateWithLifecycle()
  val aiConnectionResult by viewModel.aiConnectionResult.collectAsStateWithLifecycle()
  val aiAssistantAnswer by viewModel.aiAssistantAnswer.collectAsStateWithLifecycle()
  val aiMeshReport by viewModel.aiMeshReport.collectAsStateWithLifecycle()

  val ecosystemAssets by viewModel.ecosystemAssets.collectAsStateWithLifecycle()
  val assetDownloadProgress by viewModel.assetDownloadProgress.collectAsStateWithLifecycle()
  val assetCdnUrl by viewModel.assetCdnUrl.collectAsStateWithLifecycle()
  val plugins by viewModel.plugins.collectAsStateWithLifecycle()

  var showRenderDialog by remember { mutableStateOf(false) }
  var showExportDialog by remember { mutableStateOf(false) }
  var showAiDialog by remember { mutableStateOf(false) }
  var showSaveDialog by remember { mutableStateOf(false) }
  var showLoadDialog by remember { mutableStateOf(false) }
  var showAssetStoreDialog by remember { mutableStateOf(false) }
  var showCharacterStudioDialog by remember { mutableStateOf(false) }
  var showPluginDialog by remember { mutableStateOf(false) }
  var showMeshDiagnostics by remember { mutableStateOf(false) }
  var showMeshMeasure by remember { mutableStateOf(false) }
  var showUvEditor by remember { mutableStateOf(false) }
  var pendingImageHint by remember { mutableStateOf("") }
  var exportDialogTitle by remember { mutableStateOf("Export Wavefront OBJ") }
  var exportFormatName by remember { mutableStateOf("Wavefront (.OBJ)") }
  var exportFileContent by remember { mutableStateOf("") }

  LaunchedEffect(Unit) {
    viewModel.initializeAppSession(context)
  }

  LaunchedEffect(viewportRevision) {
    if (viewportRevision > 1) {
      viewModel.scheduleAutosave(context)
    }
  }

  BackHandler(enabled = isPropertiesOpen) {
    viewModel.toggleProperties()
  }

  val importModelLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument()
  ) { uri ->
    if (uri != null) {
      viewModel.importModelFromUri(context, uri)
    }
  }

  val pickTextureLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia()
  ) { uri ->
    if (uri != null) {
      viewModel.applyCustomTextureFromUri(context, uri)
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

  val selectedObj = remember(objects, selectedObjectId, viewportRevision) {
    objects.firstOrNull { it.id == selectedObjectId }
  }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    containerColor = BlenderDarkBase,
    contentWindowInsets = WindowInsets.safeDrawing
  ) { innerPadding ->
    BoxWithConstraints(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
    ) {
      val isWideScreen = maxWidth >= 680.dp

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
          onOpenCharacterStudio = { showCharacterStudioDialog = true },
          onOpenPlugins = { showPluginDialog = true },
          onOpenAiHub = { showAiDialog = true },
          onUndo = { viewModel.undo() },
          onRedo = { viewModel.redo() },
          canUndo = canUndo,
          canRedo = canRedo,
          onToggleProperties = { viewModel.toggleProperties() },
          isPropertiesOpen = isPropertiesOpen
        )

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
            onMultires = { viewModel.sculptApplyMultires() }
          )

          Box(
            modifier = Modifier
              .weight(1f)
              .fillMaxHeight()
          ) {
            ViewportCanvas(
              objects = objects,
              selectedObject = selectedObj,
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
              onBeginTransform = { viewModel.beginTransformGesture() },
              onTransformChange = { pos, rot, scale -> viewModel.updateTransformLive(pos, rot, scale) },
              onEndTransform = { viewModel.commitTransformGesture() },
              onEditGeometryTransform = { deltaPos, rotAxis, rotDeg, scaleFactor ->
                viewModel.transformSelectedGeometryLive(deltaPos, rotAxis, rotDeg, scaleFactor)
              },
              onKnifeCut = { s, e, w, h -> viewModel.performKnifeCut(s, e, w, h) },
              onBeginSculpt = { viewModel.beginSculptStroke() },
              onSculptStroke = { hit, norm, drag, pressure -> viewModel.onSculptStroke(hit, norm, drag, pressure) },
              onSelectVertex = { vertId, _ -> viewModel.toggleVertexSelection(vertId) },
              onSelectEdge = { v1, v2 -> viewModel.toggleEdgeSelection(v1, v2) },
              onSelectFace = { faceId -> viewModel.toggleFaceSelection(faceId) },
              onSelectObjectByTap = { viewModel.selectObject(it) },
              onReportFrameStats = { ms, faces, lod -> viewModel.reportFrameStats(ms, faces, lod) }
            )

            // Floating AI Hub & Quick Studio Pills (Top Left in Object Mode)
            if (objectMode == ObjectMode.OBJECT && workspace != WorkspaceTab.PHYSICS) {
              Row(
                modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
              ) {
                Button(
                  onClick = { showAiDialog = true },
                  colors = ButtonDefaults.buttonColors(containerColor = BlenderOrange),
                  contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                  modifier = Modifier.height(32.dp).testTag("btn_ai_build")
                ) {
                  Icon(Icons.Default.AutoAwesome, null, tint = Color.White, modifier = Modifier.size(15.dp))
                  Spacer(Modifier.width(4.dp))
                  Text("AI Studio", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                if (selectedObj?.mesh != null) {
                  Button(
                    onClick = { showMeshDiagnostics = true },
                    colors = ButtonDefaults.buttonColors(containerColor = BlenderHeader.copy(alpha = 0.9f)),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(32.dp).testTag("btn_mesh_diagnostics")
                  ) {
                    Icon(Icons.Default.FactCheck, null, tint = BlenderGreen, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Mesh Check", color = TextPrimary, fontSize = 11.sp)
                  }
                }
                if (selectedObj?.mesh != null) {
                  Button(
                    onClick = { showUvEditor = true },
                    colors = ButtonDefaults.buttonColors(containerColor = BlenderHeader.copy(alpha = 0.9f)),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(32.dp).testTag("btn_uv_editor")
                  ) {
                    Icon(Icons.Default.GridOn, null, tint = BlenderCyan, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("UV Editor", color = TextPrimary, fontSize = 11.sp)
                  }
                }
                if (selectedObj?.mesh != null) {
                  Button(
                    onClick = { showMeshMeasure = true },
                    colors = ButtonDefaults.buttonColors(containerColor = BlenderHeader.copy(alpha = 0.9f)),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(32.dp).testTag("btn_mesh_measure")
                  ) {
                    Icon(Icons.Default.Straighten, null, tint = BlenderCyan, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Measure", color = TextPrimary, fontSize = 11.sp)
                  }
                }
                if (isWideScreen) {
                  Button(
                    onClick = {
                      viewModel.refreshStorageStats(context)
                      showAssetStoreDialog = true
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BlenderHeader.copy(alpha = 0.9f)),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(32.dp)
                  ) {
                    Icon(Icons.Default.CloudDownload, null, tint = BlenderCyan, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Assets", color = TextPrimary, fontSize = 11.sp)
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

            if (objectMode == ObjectMode.SCULPT) {
              SculptBrushSettingsBar(
                engine = viewModel.sculptEngine,
                modifier = Modifier
                  .align(Alignment.TopStart)
                  .padding(8.dp)
              )
            }

            if (objectMode == ObjectMode.POSE && armature != null) {
              ArmaturePoseBar(
                armature = armature!!,
                onPoseChanged = { viewModel.applyArmaturePoseToSelected() },
                onSolveIk = { u, l, t -> viewModel.solveArmatureIk(u, l, t) },
                onResetPose = { viewModel.resetArmaturePose() },
                modifier = Modifier
                  .align(Alignment.TopStart)
                  .padding(8.dp)
              )
            }

            if (workspace == WorkspaceTab.PHYSICS) {
              PhysicsControlBar(
                rigidBody = viewModel.rigidBodySimulator,
                particles = viewModel.particleSimulator,
                cloth = viewModel.clothSimulator,
                onToggleRigidBody = { viewModel.toggleRigidBody() },
                onToggleCloth = { viewModel.toggleClothSimulation() },
                onSelectPreset = { viewModel.setParticlePreset(it) },
                onWindChange = { viewModel.setWindStrength(it) },
                onResetPhysics = { viewModel.resetPhysics() },
                modifier = Modifier
                  .align(Alignment.TopStart)
                  .padding(8.dp)
              )
            }

            if (workspace == WorkspaceTab.RENDER) {
              Button(
                onClick = { showRenderDialog = true },
                colors = ButtonDefaults.buttonColors(containerColor = BlenderOrange),
                modifier = Modifier
                  .align(Alignment.BottomCenter)
                  .padding(bottom = 12.dp)
                  .testTag("btn_trigger_render")
              ) {
                Icon(Icons.Default.AutoAwesome, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Render Image (PBR / HDRI)")
              }
            }

            if (isBusy) {
              Row(
                modifier = Modifier
                  .align(Alignment.TopCenter)
                  .padding(top = 10.dp)
                  .clip(RoundedCornerShape(8.dp))
                  .background(BlenderHeader.copy(alpha = 0.92f))
                  .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                CircularProgressIndicator(modifier = Modifier.size(14.dp), color = BlenderOrange, strokeWidth = 2.dp)
                Text("Processing...", color = TextPrimary, fontSize = 11.sp)
              }
            }

            if (statusMsg != null) {
              Box(
                modifier = Modifier
                  .align(Alignment.BottomStart)
                  .padding(8.dp)
                  .clip(RoundedCornerShape(6.dp))
                  .background(BlenderHeader.copy(alpha = 0.95f))
                  .padding(horizontal = 10.dp, vertical = 6.dp)
              ) {
                Text(statusMsg ?: "", color = BlenderOrange, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
              }
            }
          }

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
              onAddModifier = { viewModel.addModifier(it) },
              onApplyModifier = { viewModel.applyModifier(it) },
              onRemoveModifier = { viewModel.removeModifier(it) },
              onUpdateWorldSettings = { viewModel.updateWorldSettings(it) },
              onTrimMemory = {
                viewModel.trimMemory()
                viewModel.showStatus("Cleared texture & undo caches")
              },
              modifier = Modifier.width(if (isWideScreen) 280.dp else 248.dp)
            )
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
              selectedObjectId = selectedObjectId
            )
          }
          WorkspaceTab.SHADING -> {
            NodeEditorCanvas(
              nodeGraph = viewModel.nodeGraph,
              onGraphChanged = { newMat -> viewModel.updateMaterial(newMat, recordUndo = false) }
            )
          }
          else -> {
            BottomStatusBar(
              selectedObject = selectedObj,
              performanceStats = performanceStats,
              onQuickRender = { showRenderDialog = true }
            )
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
          colors = ButtonDefaults.buttonColors(containerColor = BlenderOrange)
        ) { Text("Recover Session") }
      },
      dismissButton = {
        TextButton(onClick = { viewModel.dismissAutosave(context) }) { Text("Start Clean", color = TextSecondary) }
      },
      title = { Text("Crash Recovery Found", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold) },
      text = { Text("An unsaved autosave snapshot from your previous session was detected. Restore it now?", color = TextSecondary, fontSize = 12.sp) },
      containerColor = BlenderPanelSurface
    )
  }

  if (showMeshDiagnostics) {
    MeshDiagnosticsDialog(
      objectName = selectedObj?.name ?: "No mesh selected",
      mesh = selectedObj?.mesh,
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

  if (showUvEditor) {
    UvEditorDialog(
      objectName = selectedObj?.name ?: "No mesh selected",
      mesh = selectedObj?.mesh,
      onUnwrap = { viewModel.unwrapSelectedUvs(it) },
      onFlipU = { viewModel.flipSelectedUvU() },
      onFlipV = { viewModel.flipSelectedUvV() },
      onRotate = { viewModel.rotateSelectedUvs90() },
      onFit = { viewModel.fitSelectedUvsToTile() },
      onDismiss = { showUvEditor = false }
    )
  }

  if (showAiDialog) {
    AiGeneratorDialog(
      isLoading = isAiGenerating,
      errorMessage = aiError,
      aiSettings = aiSettings,
      connectionResult = aiConnectionResult,
      assistantAnswer = aiAssistantAnswer,
      meshReport = aiMeshReport,
      hasSelectedObject = selectedObj != null,
      onGenerate3D = { prompt, cat ->
        viewModel.generateWithAi(prompt, cat) { showAiDialog = false }
      },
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
      onCreateCharacter = { type, h, sh, limb, matPreset, expr, rig, walk ->
        viewModel.createCharacter(type, h, sh, limb, matPreset, expr, rig, walk)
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

  if (showRenderDialog) {
    RenderDialog(
      objects = objects,
      camera = viewModel.camera,
      worldSettings = worldSettings,
      onUpdateWorldSettings = { viewModel.updateWorldSettings(it) },
      onDismiss = { showRenderDialog = false },
      onSaveImage = { fileName, width, height ->
        viewModel.showStatus("Rendering ${width}x${height} PNG...")
        scope.launch {
          val saved = FileExportHelper.renderSceneToPng(
            context = context,
            objects = objects,
            camera = viewModel.camera,
            worldSettings = worldSettings,
            width = width,
            height = height,
            fileName = fileName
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
      projects = savedProjects,
      onLoadProject = { summary ->
        viewModel.loadProject(context, summary.fileName) { showLoadDialog = false }
      },
      onDeleteProject = { summary -> viewModel.deleteSavedProject(context, summary.fileName) },
      onDismiss = { showLoadDialog = false }
    )
  }
}

@Composable
private fun SculptBrushSettingsBar(
  engine: com.example.engine.SculptEngine,
  modifier: Modifier = Modifier
) {
  var radius by remember { mutableFloatStateOf(engine.radius) }
  var strength by remember { mutableFloatStateOf(engine.strength) }
  var symX by remember { mutableStateOf(engine.symmetryX) }
  var symY by remember { mutableStateOf(engine.symmetryY) }
  var symZ by remember { mutableStateOf(engine.symmetryZ) }
  var dyntopo by remember { mutableStateOf(engine.dyntopoEnabled) }

  Card(
    modifier = modifier.width(226.dp),
    colors = CardDefaults.cardColors(containerColor = BlenderHeader.copy(alpha = 0.94f)),
    shape = RoundedCornerShape(8.dp)
  ) {
    Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text("Brush: ${engine.currentBrush.label}", color = BlenderOrange, fontSize = 11.sp, fontWeight = FontWeight.Bold)
      Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        SmallToggleChip("Sym X", symX) { symX = !symX; engine.symmetryX = symX }
        SmallToggleChip("Y", symY) { symY = !symY; engine.symmetryY = symY }
        SmallToggleChip("Z", symZ) { symZ = !symZ; engine.symmetryZ = symZ }
        SmallToggleChip("Dyntopo", dyntopo, BlenderCyan) { dyntopo = !dyntopo; engine.dyntopoEnabled = dyntopo }
      }
      Text("Radius: ${"%.2f".format(radius)}", color = TextSecondary, fontSize = 10.sp)
      Slider(
        value = radius,
        onValueChange = { radius = it; engine.radius = it },
        valueRange = 0.1f..1.5f,
        modifier = Modifier.height(22.dp),
        colors = SliderDefaults.colors(thumbColor = BlenderOrange, activeTrackColor = BlenderOrange)
      )
      Text("Strength: ${"%.2f".format(strength)}", color = TextSecondary, fontSize = 10.sp)
      Slider(
        value = strength,
        onValueChange = { strength = it; engine.strength = it },
        valueRange = 0.05f..1.0f,
        modifier = Modifier.height(22.dp),
        colors = SliderDefaults.colors(thumbColor = BlenderOrange, activeTrackColor = BlenderOrange)
      )
    }
  }
}

@Composable
private fun SmallToggleChip(
  label: String,
  selected: Boolean,
  activeColor: Color = BlenderOrange,
  onClick: () -> Unit
) {
  FilterChip(
    selected = selected,
    onClick = onClick,
    label = { Text(label, fontSize = 9.sp) },
    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = activeColor, selectedLabelColor = Color.White),
    modifier = Modifier.height(24.dp)
  )
}

@Composable
private fun PhysicsControlBar(
  rigidBody: com.example.physics.RigidBodySimulator,
  particles: com.example.physics.ParticleSimulator,
  cloth: com.example.physics.ClothSimulator,
  onToggleRigidBody: () -> Unit,
  onToggleCloth: () -> Unit,
  onSelectPreset: (ParticlePreset) -> Unit,
  onWindChange: (Float) -> Unit,
  onResetPhysics: () -> Unit,
  modifier: Modifier = Modifier
) {
  var isRunning by remember { mutableStateOf(rigidBody.isRunning) }
  var isEmitting by remember { mutableStateOf(particles.isEmitting) }
  var isCloth by remember { mutableStateOf(cloth.isRunning) }
  var windX by remember { mutableFloatStateOf(particles.windX) }
  var activePreset by remember { mutableStateOf(particles.preset) }

  Card(
    modifier = modifier.widthIn(max = 310.dp),
    colors = CardDefaults.cardColors(containerColor = BlenderHeader.copy(alpha = 0.94f)),
    shape = RoundedCornerShape(8.dp)
  ) {
    Column(modifier = Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Button(
          onClick = { onToggleRigidBody(); isRunning = rigidBody.isRunning },
          colors = ButtonDefaults.buttonColors(containerColor = if (isRunning) BlenderBlue else BlenderOrange),
          contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
          modifier = Modifier.height(26.dp).testTag("btn_toggle_physics")
        ) { Text(if (isRunning) "Pause Rigid" else "Rigid Drop", fontSize = 10.sp) }
        Button(
          onClick = { onToggleCloth(); isCloth = cloth.isRunning },
          colors = ButtonDefaults.buttonColors(containerColor = if (isCloth) BlenderCyan else BlenderCardBg),
          contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
          modifier = Modifier.height(26.dp)
        ) { Text(if (isCloth) "Cloth: ON" else "Cloth Sim", color = Color.White, fontSize = 10.sp) }
        Button(
          onClick = { isEmitting = !isEmitting; particles.isEmitting = isEmitting },
          colors = ButtonDefaults.buttonColors(containerColor = if (isEmitting) BlenderGreen else BlenderCardBg),
          contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
          modifier = Modifier.height(26.dp)
        ) { Text(if (isEmitting) "Particles" else "Off", color = Color.White, fontSize = 10.sp) }
        Button(
          onClick = {
            onResetPhysics()
            isRunning = rigidBody.isRunning
            isCloth = cloth.isRunning
          },
          colors = ButtonDefaults.buttonColors(containerColor = BlenderCardBg),
          contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
          modifier = Modifier.height(26.dp)
        ) { Text("Reset", color = TextPrimary, fontSize = 10.sp) }
      }
      Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        ParticlePreset.entries.forEach { preset ->
          SmallToggleChip(preset.label, activePreset == preset) {
            activePreset = preset
            onSelectPreset(preset)
          }
        }
      }
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Wind: ${"%.1f".format(windX)}", color = TextSecondary, fontSize = 9.sp, modifier = Modifier.width(56.dp))
        Slider(
          value = windX,
          onValueChange = { windX = it; onWindChange(it) },
          valueRange = -5f..5f,
          modifier = Modifier.weight(1f).height(20.dp)
        )
      }
    }
  }
}

@Composable
private fun BottomStatusBar(
  selectedObject: com.example.engine.SceneObject?,
  performanceStats: PerformanceStats,
  onQuickRender: () -> Unit
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .height(28.dp)
      .background(BlenderHeader)
      .padding(horizontal = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier.weight(1f)
    ) {
      Text(
        if (selectedObject != null) "Selected: ${selectedObject.name}" else "No Selection",
        color = TextPrimary,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1
      )
      val mesh = selectedObject?.mesh
      if (mesh != null) {
        Text(
          "V:${mesh.vertices.size} F:${mesh.faces.size} • ${performanceStats.activeLodLabel} • ${performanceStats.usedHeapMb}MB • ${performanceStats.autosaveStatus}",
          color = TextSecondary,
          fontSize = 10.sp,
          maxLines = 1
        )
      }
    }
    TextButton(
      onClick = onQuickRender,
      contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
      modifier = Modifier.height(24.dp)
    ) {
      Icon(Icons.Default.AutoAwesome, null, tint = BlenderOrange, modifier = Modifier.size(12.dp))
      Spacer(Modifier.width(4.dp))
      Text("Render", color = BlenderOrange, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
  }
}
