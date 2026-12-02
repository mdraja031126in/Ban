package com.example.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.*
import com.example.animation.AnimProp
import com.example.animation.TimelineController
import com.example.ecosystem.*
import com.example.engine.*
import com.example.io.ModelIO
import com.example.io.ProjectRepository
import com.example.io.SavedProjectSummary
import com.example.io.StorageStats
import com.example.model3d.*
import com.example.nodes.NodeGraph
import com.example.physics.ClothSimulator
import com.example.physics.Particle
import com.example.physics.ParticlePreset
import com.example.physics.ParticleSimulator
import com.example.physics.RigidBodySimulator
import com.example.rigging.Armature
import com.example.ui.components.GizmoMode
import com.example.ui.components.WorkspaceTab
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicInteger

class StudioViewModel : ViewModel() {
  private val _objects = MutableStateFlow<List<SceneObject>>(emptyList())
  val objects: StateFlow<List<SceneObject>> = _objects.asStateFlow()

  private val _selectedObjectId = MutableStateFlow<String?>("cube_0")
  val selectedObjectId: StateFlow<String?> = _selectedObjectId.asStateFlow()

  val selectedObject: SceneObject?
    get() = _objects.value.firstOrNull { it.id == _selectedObjectId.value }

  val camera = Camera3D()
  val sculptEngine = SculptEngine()
  val nodeGraph = NodeGraph()
  val timeline = TimelineController()
  val particleSimulator = ParticleSimulator()
  val rigidBodySimulator = RigidBodySimulator()
  val clothSimulator = ClothSimulator()
  private var activeClothObjectId: String? = null

  private val idCounter = AtomicInteger(1)

  private val _armature = MutableStateFlow<Armature?>(null)
  val armature: StateFlow<Armature?> = _armature.asStateFlow()

  private val _workspace = MutableStateFlow(WorkspaceTab.LAYOUT)
  val workspace: StateFlow<WorkspaceTab> = _workspace.asStateFlow()

  private val _objectMode = MutableStateFlow(ObjectMode.OBJECT)
  val objectMode: StateFlow<ObjectMode> = _objectMode.asStateFlow()

  private val _selectionMode = MutableStateFlow(SelectionMode.FACE)
  val selectionMode: StateFlow<SelectionMode> = _selectionMode.asStateFlow()

  private val _shadingMode = MutableStateFlow(ShadingMode.SOLID)
  val shadingMode: StateFlow<ShadingMode> = _shadingMode.asStateFlow()

  private val _gizmoMode = MutableStateFlow(GizmoMode.TRANSLATE)
  val gizmoMode: StateFlow<GizmoMode> = _gizmoMode.asStateFlow()

  private val _isPropertiesOpen = MutableStateFlow(false)
  val isPropertiesOpen: StateFlow<Boolean> = _isPropertiesOpen.asStateFlow()

  private val _isKnifeToolActive = MutableStateFlow(false)
  val isKnifeToolActive: StateFlow<Boolean> = _isKnifeToolActive.asStateFlow()

  private val _proportionalEnabled = MutableStateFlow(false)
  val proportionalEnabled: StateFlow<Boolean> = _proportionalEnabled.asStateFlow()

  private val _proportionalRadius = MutableStateFlow(1.2f)
  val proportionalRadius: StateFlow<Float> = _proportionalRadius.asStateFlow()

  private val _motionPathPoints = MutableStateFlow<List<Vec3>>(emptyList())
  val motionPathPoints: StateFlow<List<Vec3>> = _motionPathPoints.asStateFlow()

  private val _statusMessage = MutableStateFlow<String?>(null)
  val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

  private val _worldSettings = MutableStateFlow(WorldSettings())
  val worldSettings: StateFlow<WorldSettings> = _worldSettings.asStateFlow()

  private val _performanceStats = MutableStateFlow(PerformanceStats())
  val performanceStats: StateFlow<PerformanceStats> = _performanceStats.asStateFlow()

  private val _viewportRevision = MutableStateFlow(0)
  val viewportRevision: StateFlow<Int> = _viewportRevision.asStateFlow()

  private val _particlesSnapshot = MutableStateFlow<List<Particle>>(emptyList())
  val particlesSnapshot: StateFlow<List<Particle>> = _particlesSnapshot.asStateFlow()

  // Project Persistence, Autosave Recovery & Storage Telemetry
  private val _currentProjectName = MutableStateFlow("Scene_01")
  val currentProjectName: StateFlow<String> = _currentProjectName.asStateFlow()

  private val _savedProjects = MutableStateFlow<List<SavedProjectSummary>>(emptyList())
  val savedProjects: StateFlow<List<SavedProjectSummary>> = _savedProjects.asStateFlow()

  private val _storageStats = MutableStateFlow<StorageStats?>(null)
  val storageStats: StateFlow<StorageStats?> = _storageStats.asStateFlow()

  private val _hasPendingRecovery = MutableStateFlow(false)
  val hasPendingRecovery: StateFlow<Boolean> = _hasPendingRecovery.asStateFlow()

  private val _isBusy = MutableStateFlow(false)
  val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

  // AI Studio & Hub State
  private val _aiSettings = MutableStateFlow(AiSettings())
  val aiSettings: StateFlow<AiSettings> = _aiSettings.asStateFlow()

  private val _isAiGenerating = MutableStateFlow(false)
  val isAiGenerating: StateFlow<Boolean> = _isAiGenerating.asStateFlow()

  private val _aiError = MutableStateFlow<String?>(null)
  val aiError: StateFlow<String?> = _aiError.asStateFlow()

  private val _aiConnectionResult = MutableStateFlow<ApiConnectionTestResult?>(null)
  val aiConnectionResult: StateFlow<ApiConnectionTestResult?> = _aiConnectionResult.asStateFlow()

  private val _aiAssistantAnswer = MutableStateFlow("")
  val aiAssistantAnswer: StateFlow<String> = _aiAssistantAnswer.asStateFlow()

  private val _aiMeshReport = MutableStateFlow<AiMeshReport?>(null)
  val aiMeshReport: StateFlow<AiMeshReport?> = _aiMeshReport.asStateFlow()

  private var lastAiRetryAction: (() -> Unit)? = null

  // Ecosystem Catalog & Plugins State
  private val _ecosystemAssets = MutableStateFlow<List<EcosystemAssetItem>>(emptyList())
  val ecosystemAssets: StateFlow<List<EcosystemAssetItem>> = _ecosystemAssets.asStateFlow()

  private val _assetDownloadProgress = MutableStateFlow<Map<String, Float>>(emptyMap())
  val assetDownloadProgress: StateFlow<Map<String, Float>> = _assetDownloadProgress.asStateFlow()

  private val _assetCdnUrl = MutableStateFlow("")
  val assetCdnUrl: StateFlow<String> = _assetCdnUrl.asStateFlow()

  private val _plugins = MutableStateFlow<List<StudioPlugin>>(emptyList())
  val plugins: StateFlow<List<StudioPlugin>> = _plugins.asStateFlow()

  private val undoStack = mutableListOf<List<SceneObject>>()
  private val redoStack = mutableListOf<List<SceneObject>>()

  private val _canUndo = MutableStateFlow(false)
  val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()

  private val _canRedo = MutableStateFlow(false)
  val canRedo: StateFlow<Boolean> = _canRedo.asStateFlow()

  private val poseRestMeshes = mutableMapOf<String, Mesh3D>()
  private var simulationJob: Job? = null
  private var statusClearJob: Job? = null
  private var autosaveJob: Job? = null
  private var aiStreamJob: Job? = null
  private var lastStatsUpdateMs = 0L

  init {
    loadDefaultScene()
  }

  private fun nextUniqueId(prefix: String): String = "${prefix}_${idCounter.getAndIncrement()}"

  private fun bumpViewport() {
    _viewportRevision.value = _viewportRevision.value + 1
  }

  fun initializeAppSession(context: Context) {
    _aiSettings.value = AiSettingsStore.load(context)
    _ecosystemAssets.value = AssetEcosystemManager.getCatalog(context)
    _assetCdnUrl.value = AssetEcosystemManager.getCdnBaseUrl(context)
    _plugins.value = PluginManager.loadAllPlugins(context)
    if (ProjectRepository.hasAutosave(context)) {
      _hasPendingRecovery.value = true
    }
    refreshStorageStats(context)
  }

  fun refreshStorageStats(context: Context) {
    viewModelScope.launch {
      _storageStats.value = ProjectRepository.getStorageStats(context)
    }
  }

  fun scheduleAutosave(context: Context) {
    autosaveJob?.cancel()
    autosaveJob = viewModelScope.launch {
      delay(3500L)
      val ok = ProjectRepository.saveAutosave(
        context = context,
        objects = _objects.value,
        selectedObjectId = _selectedObjectId.value,
        worldSettings = _worldSettings.value,
        camera = camera
      )
      if (ok) {
        _performanceStats.value = _performanceStats.value.copy(autosaveStatus = "Autosaved")
      }
    }
  }

  fun recoverAutosave(context: Context) {
    viewModelScope.launch {
      _isBusy.value = true
      val res = ProjectRepository.loadAutosave(context)
      res.onSuccess { loaded ->
        pushUndoSnapshot()
        _objects.value = loaded.objects
        _selectedObjectId.value = loaded.selectedObjectId ?: loaded.objects.firstOrNull()?.id
        loaded.objects.forEach { it.isSelected = (it.id == _selectedObjectId.value) }
        _worldSettings.value = loaded.worldSettings
        camera.distance = loaded.cameraDistance
        camera.azimuth = loaded.cameraAzimuth
        camera.elevation = loaded.cameraElevation
        camera.target = loaded.cameraTarget
        camera.isOrthographic = loaded.cameraOrtho
        poseRestMeshes.clear()
        _hasPendingRecovery.value = false
        bumpViewport()
        showStatus("Recovered previous autosave session")
      }.onFailure {
        _hasPendingRecovery.value = false
        showStatus("Autosave file could not be restored")
      }
      _isBusy.value = false
    }
  }

  fun dismissAutosave(context: Context) {
    _hasPendingRecovery.value = false
    viewModelScope.launch { ProjectRepository.clearAutosave(context) }
  }

  private fun loadDefaultScene() {
    val defaultCube = SceneObject(
      id = "cube_0",
      name = "Cube",
      type = ObjectType.MESH,
      transform = Transform3D(position = Vec3(0f, 1f, 0f)),
      mesh = Primitives.createCube(2f),
      material = PbrMaterial(
        name = "Material.001",
        baseColor = Color(0xFFC75D4D),
        matcap = MatCapPreset.STUDIO_GRAY
      )
    )
    val defaultLight = SceneObject(
      id = "light_0",
      name = "Light",
      type = ObjectType.LIGHT,
      transform = Transform3D(position = Vec3(4f, 5f, 3f)),
      light = Light3D(type = LightType.POINT, intensity = 1.6f)
    )
    _objects.value = listOf(defaultCube, defaultLight)
    _selectedObjectId.value = "cube_0"
    defaultCube.isSelected = true
    poseRestMeshes.clear()
    updateHistoryButtons()
    bumpViewport()
  }

  private fun syncSimulationLoop() {
    val needsLoop = timeline.isPlaying ||
      (_workspace.value == WorkspaceTab.PHYSICS && (rigidBodySimulator.isRunning || particleSimulator.isEmitting || clothSimulator.isRunning))
    if (!needsLoop) {
      simulationJob?.cancel()
      simulationJob = null
      return
    }
    if (simulationJob?.isActive == true) return

    simulationJob = viewModelScope.launch {
      var lastTime = System.currentTimeMillis()
      while (isActive) {
        val stillActive = timeline.isPlaying ||
          (_workspace.value == WorkspaceTab.PHYSICS && (rigidBodySimulator.isRunning || particleSimulator.isEmitting || clothSimulator.isRunning))
        if (!stillActive) break

        val now = System.currentTimeMillis()
        val dt = ((now - lastTime).toFloat() / 1000f).coerceIn(0.001f, 0.05f)
        lastTime = now

        if (timeline.isPlaying) {
          timeline.stepForward()
          timeline.applyToScene(_objects.value, camera)
          selectedObject?.let { obj ->
            if (obj.shapeKeys.isNotEmpty()) obj.invalidateMeshCache()
          }
          bumpViewport()
        }

        if (_workspace.value == WorkspaceTab.PHYSICS) {
          val maxP = if (_worldSettings.value.qualityMode == QualityMode.LOW_POLY) 40 else 90
          particleSimulator.maxParticles = maxP
          particleSimulator.update(dt)
          rigidBodySimulator.step(dt)
          selectedObject?.let {
            if (rigidBodySimulator.isRunning && it.id != activeClothObjectId) {
              it.transform.position = rigidBodySimulator.position
            }
          }
          if (clothSimulator.isRunning && activeClothObjectId != null) {
            val clothObj = _objects.value.firstOrNull { it.id == activeClothObjectId }
            val clothMesh = clothObj?.mesh
            if (clothObj != null && clothMesh != null) {
              clothSimulator.stepIntoMesh(clothMesh, dt)
              clothObj.invalidateMeshCache()
            }
          }
          _particlesSnapshot.value = particleSimulator.particles.toList()
          bumpViewport()
        }
        delay(33)
      }
      simulationJob = null
    }
  }

  private fun maxUndoDepthForScene(): Int {
    val totalFaces = _objects.value.sumOf { it.mesh?.faces?.size ?: 0 }
    return when {
      totalFaces > 8000 -> 6
      totalFaces > 2500 -> 10
      else -> 16
    }
  }

  private fun cloneSceneSnapshot(): List<SceneObject> {
    return _objects.value.map { obj ->
      obj.copy(
        transform = obj.transform.clone(),
        mesh = obj.mesh?.clone(),
        material = obj.material.clone(),
        light = obj.light?.copy(),
        modifiers = obj.modifiers.toMutableList(),
        shapeKeys = obj.shapeKeys.map { it.clone() }.toMutableList()
      )
    }
  }

  private fun pushUndoSnapshot() {
    val snapshot = cloneSceneSnapshot()
    undoStack.add(snapshot)
    val maxDepth = maxUndoDepthForScene()
    while (undoStack.size > maxDepth) undoStack.removeAt(0)
    redoStack.clear()
    updateHistoryButtons()
  }

  private fun updateHistoryButtons() {
    _canUndo.value = undoStack.isNotEmpty()
    _canRedo.value = redoStack.isNotEmpty()
  }

  fun undo() {
    if (undoStack.isNotEmpty()) {
      redoStack.add(cloneSceneSnapshot())
      val previous = undoStack.removeAt(undoStack.size - 1)
      _objects.value = previous
      if (previous.none { it.id == _selectedObjectId.value }) {
        _selectedObjectId.value = previous.firstOrNull()?.id
      }
      updateHistoryButtons()
      refreshMotionPath()
      bumpViewport()
      showStatus("Undo")
    }
  }

  fun redo() {
    if (redoStack.isNotEmpty()) {
      undoStack.add(cloneSceneSnapshot())
      val next = redoStack.removeAt(redoStack.size - 1)
      _objects.value = next
      if (next.none { it.id == _selectedObjectId.value }) {
        _selectedObjectId.value = next.firstOrNull()?.id
      }
      updateHistoryButtons()
      refreshMotionPath()
      bumpViewport()
      showStatus("Redo")
    }
  }

  fun setWorkspace(ws: WorkspaceTab) {
    _workspace.value = ws
    if (ws != WorkspaceTab.MODELING) _isKnifeToolActive.value = false
    when (ws) {
      WorkspaceTab.MODELING -> setObjectMode(ObjectMode.EDIT)
      WorkspaceTab.SCULPTING -> setObjectMode(ObjectMode.SCULPT)
      WorkspaceTab.SHADING -> {
        selectedObject?.material?.let { nodeGraph.syncFromMaterial(it) }
        _shadingMode.value = ShadingMode.MATERIAL_PREVIEW
      }
      WorkspaceTab.RENDER -> _shadingMode.value = ShadingMode.RENDERED
      WorkspaceTab.ANIMATION -> {
        refreshMotionPath()
      }
      WorkspaceTab.RIGGING -> {
        if (_armature.value == null) {
          _armature.value = Armature.createHumanoidRig()
        }
        setObjectMode(ObjectMode.POSE)
      }
      WorkspaceTab.PHYSICS -> {
        particleSimulator.reset()
        _particlesSnapshot.value = emptyList()
      }
      else -> {
        if (_objectMode.value == ObjectMode.SCULPT || _objectMode.value == ObjectMode.POSE) {
          _objectMode.value = ObjectMode.OBJECT
        }
      }
    }
    syncSimulationLoop()
    bumpViewport()
  }

  fun setObjectMode(mode: ObjectMode) {
    _objectMode.value = mode
    if (mode != ObjectMode.EDIT) _isKnifeToolActive.value = false
    if (mode == ObjectMode.EDIT) {
      val mesh = selectedObject?.mesh
      if (mesh != null && mesh.faces.none { it.isSelected } && mesh.vertices.none { it.isSelected }) {
        mesh.faces.firstOrNull()?.isSelected = true
      }
    } else if (mode == ObjectMode.POSE) {
      selectedObject?.let { obj ->
        val m = obj.mesh
        if (m != null && !poseRestMeshes.containsKey(obj.id)) {
          poseRestMeshes[obj.id] = m.clone()
        }
      }
    }
    bumpViewport()
  }

  fun setSelectionMode(sm: SelectionMode) {
    _selectionMode.value = sm
    bumpViewport()
  }

  fun setShadingMode(sm: ShadingMode) {
    _shadingMode.value = sm
    bumpViewport()
  }

  fun setGizmoMode(gm: GizmoMode) {
    _gizmoMode.value = gm
    _isKnifeToolActive.value = false
    bumpViewport()
  }

  fun toggleKnifeTool() {
    _isKnifeToolActive.value = !_isKnifeToolActive.value
    showStatus(if (_isKnifeToolActive.value) "Knife Tool Active: drag across mesh to slice" else "Knife Tool Off")
  }

  fun toggleProportionalEditing() {
    _proportionalEnabled.value = !_proportionalEnabled.value
    showStatus(if (_proportionalEnabled.value) "Proportional Editing ON (Radius ${"%.1f".format(_proportionalRadius.value)})" else "Proportional Editing OFF")
  }

  fun setProportionalRadius(r: Float) {
    _proportionalRadius.value = r.coerceIn(0.2f, 4.0f)
  }

  fun toggleProperties() {
    _isPropertiesOpen.value = !_isPropertiesOpen.value
  }

  fun updateWorldSettings(settings: WorldSettings) {
    _worldSettings.value = settings
    bumpViewport()
    syncSimulationLoop()
  }

  fun reportFrameStats(frameMs: Float, activeFaces: Int, lodLabel: String) {
    val now = System.currentTimeMillis()
    if (now - lastStatsUpdateMs < 400L) return
    lastStatsUpdateMs = now
    val runtime = Runtime.getRuntime()
    val usedMb = ((runtime.totalMemory() - runtime.freeMemory()) / (1024 * 1024)).toInt()
    val maxMb = (runtime.maxMemory() / (1024 * 1024)).toInt()
    _performanceStats.value = _performanceStats.value.copy(
      frameTimeMs = frameMs,
      activeFaces = activeFaces,
      activeLodLabel = lodLabel,
      usedHeapMb = usedMb,
      maxHeapMb = maxMb
    )
  }

  fun selectObject(obj: SceneObject) {
    _selectedObjectId.value = obj.id
    _objects.value.forEach { it.isSelected = (it.id == obj.id) }
    nodeGraph.syncFromMaterial(obj.material)
    refreshMotionPath()
    bumpViewport()
  }

  fun focusSelectedObject() {
    val obj = selectedObject ?: return
    val mesh = obj.getActiveMesh()
    val radius = if (mesh != null && mesh.vertices.isNotEmpty()) {
      val (minB, maxB) = mesh.getBounds()
      ((maxB - minB).length() * 0.5f * maxOf(obj.transform.scale.x, obj.transform.scale.y, obj.transform.scale.z)).coerceAtLeast(1f)
    } else 2f
    camera.focusOn(obj.transform.position, radius)
    bumpViewport()
  }

  fun toggleVisibility(obj: SceneObject) {
    obj.isVisible = !obj.isVisible
    _objects.value = _objects.value.toList()
    bumpViewport()
  }

  fun deleteObject(obj: SceneObject) {
    pushUndoSnapshot()
    poseRestMeshes.remove(obj.id)
    if (activeClothObjectId == obj.id) activeClothObjectId = null
    val updated = _objects.value.filter { it.id != obj.id }
    _objects.value = updated
    if (_selectedObjectId.value == obj.id) {
      val next = updated.firstOrNull()
      _selectedObjectId.value = next?.id
      next?.isSelected = true
    }
    refreshMotionPath()
    bumpViewport()
    showStatus("Deleted ${obj.name}")
  }

  fun duplicateSelectedObject() {
    val obj = selectedObject ?: return
    pushUndoSnapshot()
    val copyObj = obj.copy(
      id = nextUniqueId("dup"),
      name = "${obj.name}.Copy",
      transform = obj.transform.clone().apply { position += Vec3(1.6f, 0f, 0.4f) },
      mesh = obj.mesh?.clone(),
      material = obj.material.clone(),
      light = obj.light?.copy(),
      modifiers = obj.modifiers.toMutableList(),
      shapeKeys = obj.shapeKeys.map { it.clone() }.toMutableList()
    )
    _objects.value = _objects.value + copyObj
    selectObject(copyObj)
    showStatus("Duplicated ${obj.name}")
  }

  fun joinSelectedWithNext() {
    val sel = selectedObject ?: return
    val selMesh = sel.mesh ?: return
    val other = _objects.value.firstOrNull { it.id != sel.id && it.type == ObjectType.MESH && it.mesh != null }
    if (other == null || other.mesh == null) {
      showStatus("Need a second mesh object in scene to Join")
      return
    }
    if (selMesh.faces.size + other.mesh!!.faces.size > Mesh3D.MAX_SAFE_FACES) {
      showStatus("Combined polygon count exceeds safe device limit")
      return
    }
    pushUndoSnapshot()
    val thisInv = sel.transform.toMatrix().inverseOrIdentity()
    val rel = thisInv * other.transform.toMatrix()
    val idMap = HashMap<Int, Int>()
    for (v in other.mesh!!.vertices) {
      val nid = selMesh.generateVertexId()
      idMap[v.id] = nid
      selMesh.vertices.add(Vertex(nid, rel.transformPoint(v.position), uv = v.uv))
    }
    for (f in other.mesh!!.faces) {
      val nIdx = f.vertexIndices.mapNotNull { idMap[it] }
      if (nIdx.size >= 3) selMesh.faces.add(Face(selMesh.generateFaceId(), nIdx, materialIndex = f.materialIndex))
    }
    selMesh.rebuildEdges()
    selMesh.recalculateNormals()
    selMesh.markDirty()
    sel.invalidateMeshCache()
    _objects.value = _objects.value.filter { it.id != other.id }
    bumpViewport()
    showStatus("Joined ${other.name} into ${sel.name}")
  }

  fun separateSelectedFaces() {
    val sel = selectedObject ?: return
    val mesh = sel.mesh ?: return
    val selectedFaces = mesh.faces.filter { it.isSelected }
    if (selectedFaces.isEmpty() || selectedFaces.size >= mesh.faces.size) {
      showStatus("Select a subset of faces in Edit Mode to Separate")
      return
    }
    pushUndoSnapshot()
    val vMap = mesh.vertices.associateBy { it.id }
    val newVerts = mutableListOf<Vertex>()
    val newFaces = mutableListOf<Face>()
    val remap = HashMap<Int, Int>()
    var vid = 0
    var fid = 0
    for (f in selectedFaces) {
      val idx = f.vertexIndices.mapNotNull { oldId ->
        remap.getOrPut(oldId) {
          val src = vMap[oldId] ?: return@getOrPut -1
          val id = vid++
          newVerts.add(src.copyVertex(id).apply { isSelected = false })
          id
        }.takeIf { it >= 0 }
      }
      if (idx.size >= 3) newFaces.add(Face(fid++, idx, materialIndex = f.materialIndex))
    }
    val separatedMesh = Mesh3D(newVerts, mutableListOf(), newFaces)
    mesh.faces.removeAll(selectedFaces)
    val usedIds = mesh.faces.flatMap { it.vertexIndices }.toSet()
    mesh.vertices.removeAll { it.id !in usedIds }
    mesh.rebuildEdges()
    mesh.recalculateNormals()
    mesh.markDirty()
    sel.invalidateMeshCache()

    val newObj = SceneObject(
      id = nextUniqueId("sep"),
      name = "${sel.name}_Part",
      type = ObjectType.MESH,
      transform = sel.transform.clone(),
      mesh = separatedMesh,
      material = sel.material.clone()
    )
    _objects.value = _objects.value + newObj
    selectObject(newObj)
    showStatus("Separated ${newFaces.size} faces into ${newObj.name}")
  }

  fun beginTransformGesture() {
    pushUndoSnapshot()
  }

  fun updateTransformLive(pos: Vec3, rot: Vec3, scale: Vec3) {
    val obj = selectedObject ?: return
    obj.transform.position = pos
    obj.transform.rotation = rot
    obj.transform.scale = Vec3(
      scale.x.coerceIn(0.05f, 50f),
      scale.y.coerceIn(0.05f, 50f),
      scale.z.coerceIn(0.05f, 50f)
    )
    bumpViewport()
  }

  fun commitTransformGesture() {
    _objects.value = _objects.value.toList()
  }

  fun transformSelectedGeometryLive(
    deltaPos: Vec3? = null,
    rotAxis: Axis? = null,
    rotDeg: Float = 0f,
    scaleFactor: Vec3? = null
  ): Boolean {
    val obj = selectedObject ?: return false
    val mesh = obj.mesh ?: return false
    val mode = _selectionMode.value
    if (mesh.getSelectedVertexIds(mode).isEmpty()) return false
    val propOn = _proportionalEnabled.value
    val propRad = _proportionalRadius.value

    if (deltaPos != null) mesh.translateSelected(mode, deltaPos, propOn, propRad)
    if (rotAxis != null && rotDeg != 0f) mesh.rotateSelected(mode, rotAxis, rotDeg, propOn, propRad)
    if (scaleFactor != null) mesh.scaleSelected(mode, scaleFactor, propOn, propRad)
    obj.invalidateMeshCache()
    bumpViewport()
    return true
  }

  fun toggleVertexSelection(vertexId: Int) {
    val mesh = selectedObject?.mesh ?: return
    val v = mesh.vertices.firstOrNull { it.id == vertexId } ?: return
    v.isSelected = !v.isSelected
    bumpViewport()
  }

  fun toggleEdgeSelection(v1: Int, v2: Int) {
    val mesh = selectedObject?.mesh ?: return
    val e = mesh.edges.firstOrNull { it.matches(v1, v2) } ?: return
    e.isSelected = !e.isSelected
    bumpViewport()
  }

  fun toggleFaceSelection(faceId: Int) {
    val mesh = selectedObject?.mesh ?: return
    val f = mesh.faces.firstOrNull { it.id == faceId } ?: return
    f.isSelected = !f.isSelected
    bumpViewport()
  }

  fun selectAllGeometry(select: Boolean) {
    val mesh = selectedObject?.mesh ?: return
    mesh.selectAll(select)
    bumpViewport()
    showStatus(if (select) "Selected all geometry" else "Cleared selection")
  }

  fun updateMaterial(mat: PbrMaterial, recordUndo: Boolean = false) {
    val obj = selectedObject ?: return
    if (recordUndo) pushUndoSnapshot()
    obj.material = mat
    nodeGraph.syncFromMaterial(mat)
    _objects.value = _objects.value.toList()
    bumpViewport()
  }

  fun applyCustomTextureFromUri(context: Context, uri: Uri) {
    val obj = selectedObject ?: return
    viewModelScope.launch {
      val maxDim = if (_worldSettings.value.qualityMode == QualityMode.LOW_POLY) 64 else 128
      val res = TextureManager.loadCompressedTexture(context, uri, maxDimension = maxDim)
      res.onSuccess { texId ->
        pushUndoSnapshot()
        obj.material = obj.material.copy(
          textureType = TextureType.CUSTOM_IMAGE,
          customTextureId = texId
        )
        _objects.value = _objects.value.toList()
        if (_shadingMode.value == ShadingMode.SOLID || _shadingMode.value == ShadingMode.WIREFRAME) {
          _shadingMode.value = ShadingMode.MATERIAL_PREVIEW
        }
        bumpViewport()
        showStatus("Applied compressed texture (${maxDim}px RGB565)")
      }.onFailure { err ->
        showStatus("Texture error: ${err.message ?: "Unable to load image"}")
      }
    }
  }

  fun addPrimitive(type: String) {
    pushUndoSnapshot()
    val nextId = nextUniqueId("obj")
    val isLowPoly = _worldSettings.value.qualityMode == QualityMode.LOW_POLY
    val newObj = when (type) {
      "cube" -> SceneObject(nextId, "Cube", ObjectType.MESH, mesh = Primitives.createCube(2f))
      "sphere" -> SceneObject(
        nextId, "UV Sphere", ObjectType.MESH,
        mesh = Primitives.createUvSphere(1.2f, rings = if (isLowPoly) 8 else 12, segments = if (isLowPoly) 12 else 18)
      )
      "cylinder" -> SceneObject(
        nextId, "Cylinder", ObjectType.MESH,
        mesh = Primitives.createCylinder(1f, 2.2f, segments = if (isLowPoly) 10 else 16)
      )
      "cone" -> SceneObject(
        nextId, "Cone", ObjectType.MESH,
        mesh = Primitives.createCone(1.2f, 2.2f, segments = if (isLowPoly) 10 else 16)
      )
      "torus" -> SceneObject(
        nextId, "Torus", ObjectType.MESH,
        mesh = Primitives.createTorus(1.3f, 0.4f, majorSegments = if (isLowPoly) 12 else 16, minorSegments = if (isLowPoly) 8 else 10)
      )
      "suzanne" -> SceneObject(
        nextId, "Suzanne", ObjectType.MESH,
        mesh = Primitives.createSuzanne(),
        material = PbrMaterial(baseColor = Color(0xFFC75D4D))
      )
      "robot" -> SceneObject(nextId, "Robot", ObjectType.MESH, mesh = Primitives.createRobot())
      "plane" -> SceneObject(nextId, "Plane", ObjectType.MESH, mesh = Primitives.createPlane(4f))
      "cloth" -> {
        clothSimulator.reset()
        val clothObj = SceneObject(
          nextId, "Cloth_Banner", ObjectType.MESH,
          mesh = clothSimulator.buildClothMesh(),
          material = PbrMaterial("Woven Silk", Color(0xFF42A5F5), metallic = 0.05f, roughness = 0.72f)
        )
        activeClothObjectId = clothObj.id
        _objects.value = _objects.value + clothObj
        selectObject(clothObj)
        showStatus("Added 7x7 Mass-Spring Cloth Banner")
        return
      }
      "light_point" -> SceneObject(
        nextId, "Point Light", ObjectType.LIGHT,
        transform = Transform3D(position = Vec3(2f, 4f, 2f)),
        light = Light3D()
      )
      "armature" -> {
        _armature.value = Armature.createHumanoidRig()
        showStatus("Added Humanoid Armature")
        bumpViewport()
        return
      }
      else -> return
    }
    _objects.value = _objects.value + newObj
    selectObject(newObj)
    showStatus("Added ${newObj.name}")
  }

  // === CHARACTER STUDIO & SHAPE KEYS ===

  fun createCharacter(
    bodyType: CharacterBodyType,
    heightScale: Float,
    shoulderWidth: Float,
    limbThickness: Float,
    materialPreset: String,
    withExpressionKeys: Boolean,
    withHumanoidRig: Boolean,
    withWalkCycle: Boolean
  ) {
    pushUndoSnapshot()
    val mesh = CharacterStudio.buildProceduralCharacter(bodyType, heightScale, shoulderWidth, limbThickness)
    val obj = SceneObject(
      id = nextUniqueId("char"),
      name = bodyType.label,
      type = ObjectType.MESH,
      mesh = mesh,
      material = CharacterStudio.skinPresetMaterial(materialPreset)
    )
    if (withExpressionKeys) {
      obj.shapeKeys.add(CharacterStudio.createExpressionShapeKey(mesh, "Hero Smile", 1.0f))
      obj.shapeKeys.add(CharacterStudio.createExpressionShapeKey(mesh, "Brow Fierce", -0.8f))
    }
    _objects.value = _objects.value + obj
    selectObject(obj)
    if (withHumanoidRig) {
      _armature.value = Armature.createHumanoidRig()
    }
    if (withWalkCycle) {
      CharacterStudio.generateWalkCycleKeyframes(obj, timeline)
      refreshMotionPath()
    }
    _shadingMode.value = ShadingMode.MATERIAL_PREVIEW
    showStatus("Created ${bodyType.label} (${mesh.faces.size} faces)")
  }

  fun addShapeKeyToSelected(name: String, smileLift: Float = 0.9f) {
    val obj = selectedObject ?: return
    val mesh = obj.mesh ?: return
    pushUndoSnapshot()
    obj.shapeKeys.add(CharacterStudio.createExpressionShapeKey(mesh, name.ifBlank { "Key ${obj.shapeKeys.size + 1}" }, smileLift))
    obj.invalidateMeshCache()
    _objects.value = _objects.value.toList()
    bumpViewport()
    showStatus("Added Shape Key")
  }

  fun updateShapeKeyWeight(shapeKeyId: String, weight: Float) {
    val obj = selectedObject ?: return
    val sk = obj.shapeKeys.firstOrNull { it.id == shapeKeyId } ?: return
    sk.weight = weight.coerceIn(0f, 1f)
    obj.invalidateMeshCache()
    _objects.value = _objects.value.toList()
    bumpViewport()
  }

  // === REAL AI STUDIO FEATURES ===

  fun updateAiSettings(context: Context, settings: AiSettings) {
    _aiSettings.value = settings
    AiSettingsStore.save(context, settings)
    showStatus("Saved AI settings (${settings.modelTier.label})")
  }

  fun testAiConnection() {
    viewModelScope.launch {
      _isAiGenerating.value = true
      _aiError.value = null
      val res = Ai3DGenerator.testApiConnection(_aiSettings.value)
      _aiConnectionResult.value = res
      _isAiGenerating.value = false
    }
  }

  fun retryLastAiAction() {
    lastAiRetryAction?.invoke()
  }

  fun generateWithAi(
    prompt: String,
    category: AiGenCategory = AiGenCategory.GENERAL,
    onSuccess: () -> Unit = {}
  ) {
    lastAiRetryAction = { generateWithAi(prompt, category, onSuccess) }
    viewModelScope.launch {
      _isAiGenerating.value = true
      _aiError.value = null
      val result = Ai3DGenerator.generate3DStructure(prompt, category, _aiSettings.value)
      _isAiGenerating.value = false
      result.onSuccess { asset ->
        pushUndoSnapshot()
        val newObj = SceneObject(
          id = nextUniqueId("ai"),
          name = asset.name,
          type = ObjectType.MESH,
          mesh = asset.mesh,
          material = asset.material
        )
        _objects.value = _objects.value + newObj
        selectObject(newObj)
        _shadingMode.value = ShadingMode.MATERIAL_PREVIEW
        showStatus("AI Generated (${category.label}): ${asset.name}")
        onSuccess()
      }.onFailure { err ->
        _aiError.value = err.message ?: "Failed to generate 3D model"
      }
    }
  }

  fun generateAiFromImageUri(context: Context, uri: Uri, hint: String, onSuccess: () -> Unit = {}) {
    lastAiRetryAction = { generateAiFromImageUri(context, uri, hint, onSuccess) }
    viewModelScope.launch {
      _isAiGenerating.value = true
      _aiError.value = null
      val bmp: Bitmap? = withContext(Dispatchers.IO) {
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
      }
      if (bmp == null) {
        _isAiGenerating.value = false
        _aiError.value = "Could not decode selected reference image."
        return@launch
      }
      val res = Ai3DGenerator.generateFromImage(bmp, hint, _aiSettings.value)
      if (!bmp.isRecycled) bmp.recycle()
      _isAiGenerating.value = false
      res.onSuccess { asset ->
        pushUndoSnapshot()
        val newObj = SceneObject(
          id = nextUniqueId("img3d"),
          name = asset.name,
          type = ObjectType.MESH,
          mesh = asset.mesh,
          material = asset.material
        )
        _objects.value = _objects.value + newObj
        selectObject(newObj)
        _shadingMode.value = ShadingMode.MATERIAL_PREVIEW
        showStatus("Photo reconstructed to 3D: ${asset.name}")
        onSuccess()
      }.onFailure { err ->
        _aiError.value = err.message ?: "Image-to-3D failed"
      }
    }
  }

  fun generateAiTexture(prompt: String) {
    val obj = selectedObject
    if (obj == null) {
      _aiError.value = "Select a 3D object first before generating a texture."
      return
    }
    lastAiRetryAction = { generateAiTexture(prompt) }
    viewModelScope.launch {
      _isAiGenerating.value = true
      _aiError.value = null
      val maxDim = if (_worldSettings.value.qualityMode == QualityMode.LOW_POLY) 64 else 128
      val res = Ai3DGenerator.generateTextureBitmap(prompt, _aiSettings.value)
      _isAiGenerating.value = false
      res.onSuccess { bmp ->
        pushUndoSnapshot()
        val texId = TextureManager.registerBitmapTexture(bmp, "ai_tex", maxDim)
        if (!bmp.isRecycled) bmp.recycle()
        obj.material = obj.material.copy(
          textureType = TextureType.CUSTOM_IMAGE,
          customTextureId = texId
        )
        _objects.value = _objects.value.toList()
        _shadingMode.value = ShadingMode.MATERIAL_PREVIEW
        bumpViewport()
        showStatus("Applied AI Texture to ${obj.name}")
      }.onFailure { err ->
        _aiError.value = err.message ?: "AI texture generation failed"
      }
    }
  }

  fun generateAiMaterial(prompt: String) {
    val obj = selectedObject
    if (obj == null) {
      _aiError.value = "Select a 3D object first."
      return
    }
    lastAiRetryAction = { generateAiMaterial(prompt) }
    viewModelScope.launch {
      _isAiGenerating.value = true
      _aiError.value = null
      val res = Ai3DGenerator.generatePbrMaterial(prompt, _aiSettings.value)
      _isAiGenerating.value = false
      res.onSuccess { mat ->
        pushUndoSnapshot()
        obj.material = mat
        nodeGraph.syncFromMaterial(mat)
        _objects.value = _objects.value.toList()
        _shadingMode.value = ShadingMode.MATERIAL_PREVIEW
        bumpViewport()
        showStatus("Applied AI Shader: ${mat.name}")
      }.onFailure { err ->
        _aiError.value = err.message ?: "AI material generation failed"
      }
    }
  }

  fun analyzeAndRunAiMeshAction(isRepairMode: Boolean) {
    val obj = selectedObject
    val mesh = obj?.mesh
    if (obj == null || mesh == null) {
      _aiError.value = "Select a mesh object first."
      return
    }
    lastAiRetryAction = { analyzeAndRunAiMeshAction(isRepairMode) }
    viewModelScope.launch {
      _isAiGenerating.value = true
      _aiError.value = null
      val res = Ai3DGenerator.analyzeMeshForAction(mesh, obj.name, isRepairMode, _aiSettings.value)
      _isAiGenerating.value = false
      res.onSuccess { report ->
        _aiMeshReport.value = report
        pushUndoSnapshot()
        if (isRepairMode) {
          val fixed = mesh.repairMesh()
          if (report.needsSolidify && mesh.faces.size * 2 < Mesh3D.MAX_SAFE_FACES) {
            mesh.applySolidify(0.08f)
          }
          obj.invalidateMeshCache()
          bumpViewport()
          showStatus("AI Repaired ${obj.name} ($fixed fixes)")
        } else {
          mesh.applyDecimate(report.suggestedDecimateRatio)
          obj.invalidateMeshCache()
          bumpViewport()
          showStatus("AI Optimized ${obj.name} (${mesh.faces.size} faces)")
        }
      }.onFailure { err ->
        _aiError.value = err.message ?: "Mesh analysis failed"
      }
    }
  }

  fun askAiModelingAssistant(question: String) {
    aiStreamJob?.cancel()
    _aiError.value = null
    _aiAssistantAnswer.value = ""
    val selDesc = selectedObject?.let { o ->
      "Selected='${o.name}', Verts=${o.mesh?.vertices?.size ?: 0}, Faces=${o.mesh?.faces?.size ?: 0}, Shader=${o.material.shaderType.label}"
    } ?: "No object selected"
    val contextSummary = "Objects=${_objects.value.size}, Mode=${_objectMode.value}, $selDesc"
    aiStreamJob = viewModelScope.launch {
      _isAiGenerating.value = true
      try {
        Ai3DGenerator.askModelingAssistantStream(question, contextSummary, _aiSettings.value)
          .collect { partial ->
            _aiAssistantAnswer.value = partial
          }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        _aiError.value = Ai3DGenerator.formatReadableError(e)
      } finally {
        _isAiGenerating.value = false
      }
    }
  }

  suspend fun enhancePromptWithAi(shortIdea: String, category: AiGenCategory): Result<String> {
    return Ai3DGenerator.enhancePrompt(shortIdea, category, _aiSettings.value)
  }

  // === RIGGING FK / IK ===

  fun applyArmaturePoseToSelected() {
    val rig = _armature.value ?: return
    val obj = selectedObject ?: return
    val baseMesh = poseRestMeshes.getOrPut(obj.id) {
      obj.mesh?.clone() ?: return
    }
    obj.mesh = rig.deformMesh(baseMesh)
    obj.invalidateMeshCache()
    _objects.value = _objects.value.toList()
    bumpViewport()
  }

  fun solveArmatureIk(upperBoneId: String, lowerBoneId: String, targetWorld: Vec3) {
    val rig = _armature.value ?: return
    if (rig.solveTwoBoneIk(upperBoneId, lowerBoneId, targetWorld)) {
      applyArmaturePoseToSelected()
      showStatus("2-Bone IK Solved -> (${"%.1f".format(targetWorld.x)}, ${"%.1f".format(targetWorld.y)})")
    }
  }

  fun resetArmaturePose() {
    val rig = _armature.value ?: return
    rig.bones.forEach { it.rotation = Vec3.ZERO }
    val obj = selectedObject
    if (obj != null && poseRestMeshes.containsKey(obj.id)) {
      obj.mesh = poseRestMeshes[obj.id]?.clone()
      obj.invalidateMeshCache()
    }
    bumpViewport()
    showStatus("Armature Pose Reset")
  }

  // === ADVANCED MODELING OPERATORS ===

  fun extrude() {
    val obj = selectedObject ?: return
    val mesh = obj.mesh ?: return
    if (mesh.faces.size >= Mesh3D.MAX_SAFE_FACES) {
      showStatus("Polygon limit reached for device stability")
      return
    }
    pushUndoSnapshot()
    mesh.extrudeSelectedFaces(0.5f, _selectionMode.value)
    obj.invalidateMeshCache()
    _objects.value = _objects.value.toList()
    bumpViewport()
    showStatus("Extruded selection")
  }

  fun inset() {
    val obj = selectedObject ?: return
    val mesh = obj.mesh ?: return
    if (mesh.faces.size >= Mesh3D.MAX_SAFE_FACES) {
      showStatus("Polygon limit reached for device stability")
      return
    }
    pushUndoSnapshot()
    mesh.insetSelectedFaces(0.25f, _selectionMode.value)
    obj.invalidateMeshCache()
    _objects.value = _objects.value.toList()
    bumpViewport()
    showStatus("Inset selection")
  }

  fun bevel() {
    val obj = selectedObject ?: return
    val mesh = obj.mesh ?: return
    if (mesh.faces.size >= Mesh3D.MAX_SAFE_FACES) {
      showStatus("Polygon limit reached for device stability")
      return
    }
    pushUndoSnapshot()
    mesh.bevelSelected(0.2f, _selectionMode.value)
    obj.invalidateMeshCache()
    _objects.value = _objects.value.toList()
    bumpViewport()
    showStatus("Beveled selection")
  }

  fun loopCutAndSlide(slideFactor: Float = 0f) {
    val obj = selectedObject ?: return
    val mesh = obj.mesh ?: return
    pushUndoSnapshot()
    if (mesh.loopCutAndSlide(slideFactor)) {
      obj.invalidateMeshCache()
      _objects.value = _objects.value.toList()
      bumpViewport()
      showStatus("Loop Cut added (${mesh.faces.size} faces)")
    } else {
      undoStack.removeAt(undoStack.lastIndex)
      updateHistoryButtons()
      showStatus("Select an edge or quad mesh to Loop Cut")
    }
  }

  fun bisectSelected(clearOuter: Boolean = true) {
    val obj = selectedObject ?: return
    val mesh = obj.mesh ?: return
    pushUndoSnapshot()
    val origin = mesh.getCentroid()
    if (mesh.bisectMesh(origin, Vec3.RIGHT, clearOuter)) {
      obj.invalidateMeshCache()
      _objects.value = _objects.value.toList()
      bumpViewport()
      showStatus(if (clearOuter) "Bisected & capped mesh" else "Sliced mesh along plane")
    } else {
      undoStack.removeAt(undoStack.lastIndex)
      updateHistoryButtons()
      showStatus("Bisect plane did not intersect mesh")
    }
  }

  fun performKnifeCut(startScreen: Offset, endScreen: Offset, w: Float, h: Float) {
    val obj = selectedObject ?: return
    val mesh = obj.mesh ?: return
    if ((endScreen - startScreen).getDistance() < 12f || w <= 1f || h <= 1f) return
    val aspect = w / h
    val modelMat = obj.transform.toMatrix()
    val mvp = camera.getProjectionMatrix(aspect) * camera.getViewMatrix() * modelMat
    val invMvp = mvp.inverseOrIdentity()
    val invModel = modelMat.inverseOrIdentity()

    val viewDirLocal = (invModel.transformPoint(camera.target) - invModel.transformPoint(camera.getEyePosition())).normalize()
    val meshCenter = mesh.getCentroid()

    fun unprojectToMeshPlane(pt: Offset): Vec3 {
      val nx = (2f * pt.x / w) - 1f
      val ny = 1f - (2f * pt.y / h)
      val pNear = invMvp.transformPoint(Vec3(nx, ny, -1f))
      val pFar = invMvp.transformPoint(Vec3(nx, ny, 1f))
      val rayDir = (pFar - pNear).normalize()
      val denom = rayDir.dot(viewDirLocal)
      return if (kotlin.math.abs(denom) > 1e-4f) {
        val t = (meshCenter - pNear).dot(viewDirLocal) / denom
        pNear + rayDir * t
      } else {
        meshCenter
      }
    }

    val sLocal = unprojectToMeshPlane(startScreen)
    val eLocal = unprojectToMeshPlane(endScreen)
    pushUndoSnapshot()
    if (mesh.knifeCutScreenLine(sLocal, eLocal, viewDirLocal)) {
      obj.invalidateMeshCache()
      _objects.value = _objects.value.toList()
      bumpViewport()
      showStatus("Knife Cut applied (${mesh.faces.size} faces)")
    } else {
      undoStack.removeAt(undoStack.lastIndex)
      updateHistoryButtons()
      showStatus("Knife line missed mesh geometry")
    }
  }

  fun bridgeEdgeLoops() {
    val obj = selectedObject ?: return
    val mesh = obj.mesh ?: return
    pushUndoSnapshot()
    if (mesh.bridgeSelectedEdges()) {
      obj.invalidateMeshCache()
      _objects.value = _objects.value.toList()
      bumpViewport()
      showStatus("Bridged selected edges")
    } else {
      undoStack.removeAt(undoStack.lastIndex)
      updateHistoryButtons()
      showStatus("Select at least 2 disconnected edges to Bridge")
    }
  }

  fun booleanWithNextObject(op: BooleanOp) {
    if (_isBusy.value) return
    val sel = selectedObject ?: return
    val selMesh = sel.mesh ?: return
    val other = _objects.value.firstOrNull { it.id != sel.id && it.type == ObjectType.MESH && it.mesh != null }
    val otherMesh = other?.mesh
    if (other == null || otherMesh == null) {
      showStatus("Add a second overlapping mesh to run Boolean ${op.label}")
      return
    }
    pushUndoSnapshot()
    val workingMesh = selMesh.clone()
    val otherCopy = otherMesh.clone()
    val selMat = sel.transform.toMatrix()
    val otherMat = other.transform.toMatrix()
    viewModelScope.launch {
      _isBusy.value = true
      try {
        val ok = withContext(Dispatchers.Default) {
          workingMesh.booleanOperation(otherCopy, selMat, otherMat, op)
        }
        if (ok) {
          sel.mesh = workingMesh
          sel.invalidateMeshCache()
          _objects.value = _objects.value.toList()
          bumpViewport()
          showStatus("Boolean ${op.label} applied (${workingMesh.faces.size} faces)")
        } else {
          if (undoStack.isNotEmpty()) undoStack.removeAt(undoStack.lastIndex)
          updateHistoryButtons()
          showStatus("Boolean ${op.label} produced empty intersection")
        }
      } finally {
        _isBusy.value = false
      }
    }
  }

  fun retopologizeSelected() {
    if (_isBusy.value) return
    val obj = selectedObject ?: return
    val mesh = obj.mesh ?: return
    pushUndoSnapshot()
    val workingMesh = mesh.clone()
    viewModelScope.launch {
      _isBusy.value = true
      try {
        val ok = withContext(Dispatchers.Default) { workingMesh.retopologize(resolution = 14) }
        if (ok) {
          obj.mesh = workingMesh
          obj.invalidateMeshCache()
          _objects.value = _objects.value.toList()
          bumpViewport()
          showStatus("Quad Retopology complete (${workingMesh.faces.size} quads)")
        } else {
          if (undoStack.isNotEmpty()) undoStack.removeAt(undoStack.lastIndex)
          updateHistoryButtons()
          showStatus("Retopology requires a closed manifold mesh")
        }
      } finally {
        _isBusy.value = false
      }
    }
  }

  fun unwrapSelectedUvs(method: UvUnwrapMethod = UvUnwrapMethod.BOX) {
    val obj = selectedObject ?: return
    val mesh = obj.mesh ?: return
    pushUndoSnapshot()
    mesh.unwrapUvs(method)
    obj.invalidateMeshCache()
    _objects.value = _objects.value.toList()
    bumpViewport()
    showStatus("UV Unwrapped (${method.label})")
  }

  private fun transformSelectedUvs(label: String, transform: (Float, Float) -> Pair<Float, Float>) {
    val obj = selectedObject ?: return
    val mesh = obj.mesh ?: return
    if (mesh.vertices.isEmpty()) return
    pushUndoSnapshot()
    mesh.vertices.forEach { vertex ->
      val next = transform(vertex.uv.x, vertex.uv.y)
      vertex.uv = com.example.model3d.Vec2(next.first, next.second)
    }
    mesh.markDirty()
    obj.invalidateMeshCache()
    _objects.value = _objects.value.toList()
    bumpViewport()
    showStatus(label)
  }

  fun flipSelectedUvU() = transformSelectedUvs("UV flipped horizontally") { u, v -> 1f - u to v }
  fun flipSelectedUvV() = transformSelectedUvs("UV flipped vertically") { u, v -> u to 1f - v }
  fun rotateSelectedUvs90() = transformSelectedUvs("UV rotated 90°") { u, v -> v to (1f - u) }

  fun fitSelectedUvsToTile() {
    val mesh = selectedObject?.mesh ?: return
    if (mesh.vertices.isEmpty()) return
    val minU = mesh.vertices.minOf { it.uv.x }
    val maxU = mesh.vertices.maxOf { it.uv.x }
    val minV = mesh.vertices.minOf { it.uv.y }
    val maxV = mesh.vertices.maxOf { it.uv.y }
    val rangeU = (maxU - minU).coerceAtLeast(1e-6f)
    val rangeV = (maxV - minV).coerceAtLeast(1e-6f)
    transformSelectedUvs("UVs fitted into 0–1 tile") { u, v ->
      (0.05f + (u - minU) / rangeU * 0.9f) to (0.05f + (v - minV) / rangeV * 0.9f)
    }
  }

  fun repairSelectedMesh() {
    val obj = selectedObject ?: return
    val mesh = obj.mesh ?: return
    pushUndoSnapshot()
    val fixed = mesh.repairMesh()
    obj.invalidateMeshCache()
    _objects.value = _objects.value.toList()
    bumpViewport()
    showStatus("Repaired mesh ($fixed geometry fixes)")
  }

  fun subdivide() {
    if (_isBusy.value) return
    val obj = selectedObject ?: return
    val mesh = obj.mesh ?: return
    if (mesh.faces.size * 4 > Mesh3D.MAX_SAFE_FACES) {
      showStatus("Mesh too dense to subdivide further (${mesh.faces.size} faces)")
      return
    }
    pushUndoSnapshot()
    val workingMesh = mesh.clone()
    viewModelScope.launch {
      _isBusy.value = true
      try {
        withContext(Dispatchers.Default) {
          workingMesh.subdivide(1)
        }
        obj.mesh = workingMesh
        obj.invalidateMeshCache()
        _objects.value = _objects.value.toList()
        bumpViewport()
        showStatus("Subdivided (${workingMesh.faces.size} faces)")
      } finally {
        _isBusy.value = false
      }
    }
  }

  fun merge() {
    val obj = selectedObject ?: return
    val mesh = obj.mesh ?: return
    pushUndoSnapshot()
    mesh.mergeSelectedVertices(atCenter = true)
    obj.invalidateMeshCache()
    _objects.value = _objects.value.toList()
    bumpViewport()
    showStatus("Merged vertices at center")
  }

  fun deleteGeometry() {
    val obj = selectedObject ?: return
    val mesh = obj.mesh ?: return
    pushUndoSnapshot()
    mesh.deleteSelected(_selectionMode.value)
    obj.invalidateMeshCache()
    _objects.value = _objects.value.toList()
    bumpViewport()
    showStatus("Deleted selected geometry")
  }

  fun addModifier(mod: ModifierSpec) {
    val obj = selectedObject ?: return
    pushUndoSnapshot()
    obj.modifiers.add(mod)
    obj.invalidateMeshCache()
    _objects.value = _objects.value.toList()
    bumpViewport()
    showStatus("Added ${mod.name} modifier")
  }

  fun applyModifier(mod: ModifierSpec) {
    if (_isBusy.value) return
    val obj = selectedObject ?: return
    val mesh = obj.mesh ?: return
    pushUndoSnapshot()
    val workingMesh = mesh.clone()
    viewModelScope.launch {
      _isBusy.value = true
      try {
        withContext(Dispatchers.Default) {
          when (mod) {
            is ModifierSpec.Mirror -> workingMesh.applyMirror(mod.axis)
            is ModifierSpec.Array -> workingMesh.applyArray(mod.count, mod.offset)
            is ModifierSpec.Solidify -> workingMesh.applySolidify(mod.thickness)
            is ModifierSpec.Subdivide -> workingMesh.subdivide(mod.levels)
            is ModifierSpec.Decimate -> workingMesh.applyDecimate(mod.ratio)
          }
        }
        obj.mesh = workingMesh
        obj.modifiers.remove(mod)
        obj.invalidateMeshCache()
        _objects.value = _objects.value.toList()
        bumpViewport()
        showStatus("Applied ${mod.name} modifier")
      } finally {
        _isBusy.value = false
      }
    }
  }

  fun removeModifier(mod: ModifierSpec) {
    val obj = selectedObject ?: return
    pushUndoSnapshot()
    obj.modifiers.remove(mod)
    obj.invalidateMeshCache()
    _objects.value = _objects.value.toList()
    bumpViewport()
    showStatus("Removed modifier")
  }

  // === SCULPTING ===

  fun beginSculptStroke() {
    pushUndoSnapshot()
  }

  fun onSculptStroke(hitPoint: Vec3, normal: Vec3, drag: Vec3, pressure: Float = 1f) {
    val obj = selectedObject ?: return
    val mesh = obj.mesh ?: return
    if (sculptEngine.applyStroke(mesh, hitPoint, normal, drag, pressure)) {
      obj.invalidateMeshCache()
      bumpViewport()
    }
  }

  fun clearSculptMask() {
    val obj = selectedObject ?: return
    val mesh = obj.mesh ?: return
    if (sculptEngine.clearMask(mesh)) {
      obj.invalidateMeshCache()
      bumpViewport()
      showStatus("Cleared Sculpt Mask")
    }
  }

  fun invertSculptMask() {
    val obj = selectedObject ?: return
    val mesh = obj.mesh ?: return
    if (sculptEngine.invertMask(mesh)) {
      obj.invalidateMeshCache()
      bumpViewport()
      showStatus("Inverted Sculpt Mask")
    }
  }

  fun sculptVoxelRemesh() {
    if (_isBusy.value) return
    val obj = selectedObject ?: return
    val mesh = obj.mesh ?: return
    pushUndoSnapshot()
    val workingMesh = mesh.clone()
    viewModelScope.launch {
      _isBusy.value = true
      try {
        val ok = withContext(Dispatchers.Default) { sculptEngine.voxelRemesh(workingMesh, 16) }
        if (ok) {
          obj.mesh = workingMesh
          obj.invalidateMeshCache()
          _objects.value = _objects.value.toList()
          bumpViewport()
          showStatus("Voxel Remesh complete (${workingMesh.faces.size} quads)")
        } else {
          if (undoStack.isNotEmpty()) undoStack.removeAt(undoStack.lastIndex)
          updateHistoryButtons()
          showStatus("Voxel Remesh requires a valid sculpted mesh")
        }
      } finally {
        _isBusy.value = false
      }
    }
  }

  fun sculptApplyMultires() {
    val obj = selectedObject ?: return
    val mesh = obj.mesh ?: return
    if (mesh.faces.size * 4 > Mesh3D.MAX_SAFE_FACES) {
      showStatus("Multiresolution limit reached (${mesh.faces.size} faces)")
      return
    }
    pushUndoSnapshot()
    mesh.applyMultiresolution(1)
    obj.invalidateMeshCache()
    _objects.value = _objects.value.toList()
    bumpViewport()
    showStatus("Applied Multiresolution (${mesh.faces.size} faces)")
  }

  // === ANIMATION ===

  fun insertKeyframe() {
    val obj = selectedObject ?: return
    timeline.insertTransformKeyframes(obj)
    refreshMotionPath()
    showStatus("Keyframe added at frame ${timeline.currentFrame}")
  }

  fun insertCameraKeyframe() {
    timeline.insertCameraKeyframes(camera)
    showStatus("Camera keyframe added at frame ${timeline.currentFrame}")
  }

  fun deleteKeyframesAtCurrentFrame() {
    val obj = selectedObject ?: return
    AnimProp.entries.forEach { prop ->
      timeline.deleteKeyframe(obj.id, prop, timeline.currentFrame)
    }
    refreshMotionPath()
    showStatus("Removed keyframes at frame ${timeline.currentFrame}")
  }

  fun cycleInterpolationAtCurrentFrame() {
    val obj = selectedObject ?: return
    timeline.cycleInterpolation(obj.id, AnimProp.LOC_X, timeline.currentFrame)
    timeline.cycleInterpolation(obj.id, AnimProp.LOC_Y, timeline.currentFrame)
    timeline.cycleInterpolation(obj.id, AnimProp.LOC_Z, timeline.currentFrame)
    timeline.cycleInterpolation(obj.id, AnimProp.ROT_Y, timeline.currentFrame)
    showStatus("Cycled keyframe interpolation (Bezier / Linear / Step)")
  }

  fun refreshMotionPath() {
    val obj = selectedObject
    _motionPathPoints.value = if (obj != null) timeline.computeMotionPath(obj, stepFrames = 3) else emptyList()
  }

  fun exportAnimationJson(): String = timeline.exportAnimationJson(_objects.value)

  fun togglePlay() {
    timeline.isPlaying = !timeline.isPlaying
    syncSimulationLoop()
  }

  fun setFrame(frame: Int) {
    timeline.currentFrame = frame.coerceIn(timeline.startFrame, timeline.endFrame)
    timeline.applyToScene(_objects.value, camera)
    selectedObject?.let { if (it.shapeKeys.isNotEmpty()) it.invalidateMeshCache() }
    bumpViewport()
  }

  // === PHYSICS ===

  fun toggleRigidBody() {
    rigidBodySimulator.isRunning = !rigidBodySimulator.isRunning
    syncSimulationLoop()
  }

  fun toggleClothSimulation() {
    if (activeClothObjectId == null || _objects.value.none { it.id == activeClothObjectId }) {
      addPrimitive("cloth")
    }
    clothSimulator.isRunning = !clothSimulator.isRunning
    syncSimulationLoop()
    showStatus(if (clothSimulator.isRunning) "Cloth Simulation Running" else "Cloth Simulation Paused")
  }

  fun setParticlePreset(preset: ParticlePreset) {
    particleSimulator.preset = preset
    particleSimulator.reset()
    showStatus("Particles: ${preset.label}")
  }

  fun setWindStrength(windX: Float) {
    particleSimulator.windX = windX
    rigidBodySimulator.windX = windX * 0.5f
    clothSimulator.windForceX = windX
  }

  fun resetPhysics() {
    rigidBodySimulator.reset()
    particleSimulator.reset()
    clothSimulator.isRunning = false
    clothSimulator.reset()
    activeClothObjectId?.let { id ->
      val obj = _objects.value.firstOrNull { it.id == id }
      if (obj != null) {
        obj.mesh = clothSimulator.buildClothMesh()
        obj.invalidateMeshCache()
      }
    }
    _particlesSnapshot.value = emptyList()
    syncSimulationLoop()
    bumpViewport()
  }

  // === MODEL IMPORT & EXPORT ===

  suspend fun exportObjAsync(): String = withContext(Dispatchers.Default) {
    val obj = selectedObject
    val mesh = obj?.getActiveMesh() ?: return@withContext "# Empty mesh"
    ModelIO.exportToObj(mesh, obj.name)
  }

  suspend fun exportStlAsync(): String = withContext(Dispatchers.Default) {
    val obj = selectedObject
    val mesh = obj?.getActiveMesh() ?: return@withContext "solid empty\nendsolid empty\n"
    ModelIO.exportToStl(mesh, obj.name)
  }

  suspend fun exportPlyAsync(): String = withContext(Dispatchers.Default) {
    val obj = selectedObject
    val mesh = obj?.getActiveMesh() ?: return@withContext "ply\n"
    ModelIO.exportToPly(mesh)
  }

  suspend fun exportGltfJsonAsync(): String = withContext(Dispatchers.Default) {
    val obj = selectedObject ?: SceneObject("empty", "Empty", mesh = Primitives.createCube(1f))
    ModelIO.exportToGltfJson(obj, timeline)
  }

  suspend fun exportGlbBytesAsync(): ByteArray = withContext(Dispatchers.Default) {
    val obj = selectedObject ?: SceneObject("empty", "Empty", mesh = Primitives.createCube(1f))
    ModelIO.exportToGlbBytes(obj, timeline)
  }

  fun importModelFromUri(context: Context, uri: Uri) {
    viewModelScope.launch {
      _isBusy.value = true
      try {
        val displayName = resolveFileName(context, uri) ?: "Imported_Model"
        val lower = displayName.lowercase()
        var importedMat: PbrMaterial? = null
        val mesh = withContext(Dispatchers.IO) {
          context.contentResolver.openInputStream(uri)?.use { input ->
            when {
              lower.endsWith(".stl") -> ModelIO.importFromStlBytes(input.readBytes())
              lower.endsWith(".glb") || lower.endsWith(".gltf") -> {
                val res = ModelIO.importFromGlbOrGltf(input.readBytes())
                importedMat = res.material
                res.mesh
              }
              lower.endsWith(".ply") -> ModelIO.importFromPly(input.readBytes().toString(Charsets.UTF_8))
              lower.endsWith(".svg") -> ModelIO.importFromSvg(input.readBytes().toString(Charsets.UTF_8))
              else -> ModelIO.importFromObjStream(input)
            }
          } ?: throw IllegalStateException("Cannot open selected file")
        }

        if (mesh.vertices.isEmpty() || mesh.faces.isEmpty()) {
          showStatus("No valid 3D geometry found in $displayName")
          return@launch
        }

        pushUndoSnapshot()
        val cleanName = displayName.substringBeforeLast('.').ifBlank { "Imported_Mesh" }
        val newObj = SceneObject(
          id = nextUniqueId("imp"),
          name = cleanName,
          type = ObjectType.MESH,
          mesh = mesh,
          material = importedMat ?: PbrMaterial(name = "${cleanName}_Mat", baseColor = Color(0xFFB0BEC5))
        )
        _objects.value = _objects.value + newObj
        selectObject(newObj)
        focusSelectedObject()
        showStatus("Imported $cleanName (${mesh.faces.size} faces)")
      } catch (e: Throwable) {
        showStatus("Import failed: ${e.message ?: "Unsupported file"}")
      } finally {
        _isBusy.value = false
      }
    }
  }

  fun importObjContent(objText: String, name: String = "Imported_OBJ"): Boolean {
    return try {
      val mesh = ModelIO.importFromObj(objText)
      if (mesh.vertices.isEmpty() || mesh.faces.isEmpty()) return false
      pushUndoSnapshot()
      val obj = SceneObject(nextUniqueId("imp"), name, ObjectType.MESH, mesh = mesh)
      _objects.value = _objects.value + obj
      selectObject(obj)
      showStatus("Imported $name (${mesh.faces.size} faces)")
      true
    } catch (_: Throwable) {
      false
    }
  }

  private fun resolveFileName(context: Context, uri: Uri): String? {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
      if (cursor.moveToFirst()) {
        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (idx >= 0) return cursor.getString(idx)
      }
    }
    return uri.lastPathSegment
  }

  // === ECOSYSTEM ASSET STORE & MODULAR PACKS ===

  fun setAssetCdnBaseUrl(context: Context, url: String) {
    AssetEcosystemManager.setCdnBaseUrl(context, url)
    _assetCdnUrl.value = AssetEcosystemManager.getCdnBaseUrl(context)
    showStatus("Updated Asset CDN URL")
  }

  fun downloadAndInsertEcosystemAsset(context: Context, item: EcosystemAssetItem) {
    viewModelScope.launch {
      _assetDownloadProgress.value = _assetDownloadProgress.value + (item.id to 0.05f)
      val res = AssetEcosystemManager.downloadOrInstallAsset(context, item) { p ->
        _assetDownloadProgress.value = _assetDownloadProgress.value + (item.id to p)
      }
      _assetDownloadProgress.value = _assetDownloadProgress.value - item.id
      res.onSuccess {
        _ecosystemAssets.value = AssetEcosystemManager.getCatalog(context)
        insertEcosystemAssetIntoScene(context, item)
        refreshStorageStats(context)
      }.onFailure { err ->
        showStatus("Asset install failed: ${err.message ?: "Network error"}")
      }
    }
  }

  fun insertEcosystemAssetIntoScene(context: Context, item: EcosystemAssetItem) {
    when (item.category) {
      AssetCategory.HDRI -> {
        val preset = if (item.id.contains("sunset")) HdriPreset.SUNSET_GOLDEN else HdriPreset.STUDIO_NEUTRAL
        updateWorldSettings(_worldSettings.value.copy(hdriPreset = preset))
        _shadingMode.value = ShadingMode.RENDERED
        showStatus("Applied ${item.title}")
      }
      AssetCategory.MATERIALS -> {
        val presetObj = AssetEcosystemManager.buildAssetSceneObject(item)
        selectedObject?.let { sel ->
          pushUndoSnapshot()
          sel.material = presetObj.material
          _objects.value = _objects.value.toList()
          _shadingMode.value = ShadingMode.MATERIAL_PREVIEW
          bumpViewport()
          showStatus("Applied ${item.title} to ${sel.name}")
        } ?: showStatus("Select an object to apply ${item.title}")
      }
      else -> {
        pushUndoSnapshot()
        val templateObj = AssetEcosystemManager.buildAssetSceneObject(item)
        val cachedMesh = AssetEcosystemManager.loadCachedMeshOrBuild(context, item)
        val sceneObj = templateObj.copy(
          id = nextUniqueId("eco"),
          mesh = cachedMesh
        )
        _objects.value = _objects.value + sceneObj
        selectObject(sceneObj)
        focusSelectedObject()
        showStatus("Inserted ${item.title}")
      }
    }
  }

  fun deleteCachedAssetPack(context: Context, itemId: String) {
    AssetEcosystemManager.deleteCachedAsset(context, itemId)
    _ecosystemAssets.value = AssetEcosystemManager.getCatalog(context)
    refreshStorageStats(context)
    showStatus("Removed cached asset pack from storage")
  }

  // === SANDBOXED PLUGINS & EXTENSIONS ===

  fun togglePluginEnabled(context: Context, pluginId: String, enabled: Boolean) {
    PluginManager.setPluginEnabled(context, pluginId, enabled)
    _plugins.value = PluginManager.loadAllPlugins(context)
  }

  fun installCustomPlugin(context: Context, name: String, scriptLines: String) {
    PluginManager.installCustomMacroPlugin(context, name, scriptLines)
    _plugins.value = PluginManager.loadAllPlugins(context)
    showStatus("Installed macro plugin: $name")
  }

  fun uninstallCustomPlugin(context: Context, pluginId: String) {
    PluginManager.uninstallCustomPlugin(context, pluginId)
    _plugins.value = PluginManager.loadAllPlugins(context)
    showStatus("Uninstalled plugin")
  }

  fun executePlugin(plugin: StudioPlugin) {
    if (!plugin.isEnabled) {
      showStatus("Enable '${plugin.name}' first")
      return
    }
    pushUndoSnapshot()
    var applied = 0
    for (raw in plugin.scriptCommands) {
      val parts = raw.split(":")
      when (parts.firstOrNull()?.uppercase()) {
        "SET_HDRI" -> {
          val h = runCatching { HdriPreset.valueOf(parts.getOrNull(1).orEmpty()) }.getOrNull()
          if (h != null) { updateWorldSettings(_worldSettings.value.copy(hdriPreset = h)); applied++ }
        }
        "ENABLE_AO" -> { updateWorldSettings(_worldSettings.value.copy(aoEnabled = parts.getOrNull(1) == "true")); applied++ }
        "ENABLE_SHADOWS" -> { updateWorldSettings(_worldSettings.value.copy(shadowsEnabled = parts.getOrNull(1) == "true")); applied++ }
        "ADD_LIGHT" -> {
          val lName = parts.getOrNull(1) ?: "Plugin Light"
          val coords = parts.getOrNull(2)?.split(",")?.mapNotNull { it.trim().toFloatOrNull() }
          val pos = if (coords != null && coords.size == 3) Vec3(coords[0], coords[1], coords[2]) else Vec3(3f, 5f, 3f)
          val lObj = SceneObject(nextUniqueId("plgL"), lName, ObjectType.LIGHT, Transform3D(position = pos), light = Light3D(intensity = 1.4f))
          _objects.value = _objects.value + lObj
          applied++
        }
        "KEY_ROT_Y" -> {
          val frame = parts.getOrNull(1)?.toIntOrNull()
          val deg = parts.getOrNull(2)?.toFloatOrNull()
          val obj = selectedObject
          if (frame != null && deg != null && obj != null) {
            timeline.getOrCreateTrack(obj.id, AnimProp.ROT_Y).insert(frame, deg)
            timeline.keyframeRevision++
            applied++
          }
        }
        "REPAIR_MESH" -> { selectedObject?.mesh?.repairMesh(); selectedObject?.invalidateMeshCache(); applied++ }
        "UNWRAP_BOX" -> { selectedObject?.mesh?.unwrapUvs(UvUnwrapMethod.BOX); selectedObject?.invalidateMeshCache(); applied++ }
        "DECIMATE" -> {
          val r = parts.getOrNull(1)?.toFloatOrNull() ?: 0.6f
          selectedObject?.mesh?.applyDecimate(r)
          selectedObject?.invalidateMeshCache()
          applied++
        }
      }
    }
    bumpViewport()
    showStatus("Executed ${plugin.name} ($applied steps)")
  }

  // === PROJECTS ===

  fun refreshSavedProjects(context: Context) {
    viewModelScope.launch {
      _savedProjects.value = ProjectRepository.listProjects(context)
      refreshStorageStats(context)
    }
  }

  fun saveProject(context: Context, projectName: String = _currentProjectName.value) {
    viewModelScope.launch {
      _isBusy.value = true
      val res = ProjectRepository.saveProject(
        context = context,
        projectName = projectName,
        objects = _objects.value,
        selectedObjectId = _selectedObjectId.value,
        worldSettings = _worldSettings.value,
        camera = camera
      )
      res.onSuccess { savedName ->
        _currentProjectName.value = savedName
        _savedProjects.value = ProjectRepository.listProjects(context)
        ProjectRepository.clearAutosave(context)
        refreshStorageStats(context)
        showStatus("Saved project: $savedName")
      }.onFailure { err ->
        showStatus("Save failed: ${err.message ?: "Unknown error"}")
      }
      _isBusy.value = false
    }
  }

  fun loadProject(context: Context, fileName: String, onLoaded: () -> Unit = {}) {
    viewModelScope.launch {
      _isBusy.value = true
      val res = ProjectRepository.loadProject(context, fileName)
      res.onSuccess { loaded ->
        pushUndoSnapshot()
        _currentProjectName.value = loaded.projectName
        _objects.value = loaded.objects
        _selectedObjectId.value = loaded.selectedObjectId ?: loaded.objects.firstOrNull()?.id
        loaded.objects.forEach { it.isSelected = (it.id == _selectedObjectId.value) }
        _worldSettings.value = loaded.worldSettings
        camera.distance = loaded.cameraDistance
        camera.azimuth = loaded.cameraAzimuth
        camera.elevation = loaded.cameraElevation
        camera.target = loaded.cameraTarget
        camera.isOrthographic = loaded.cameraOrtho
        poseRestMeshes.clear()
        refreshMotionPath()
        bumpViewport()
        showStatus("Loaded project: ${loaded.projectName}")
        onLoaded()
      }.onFailure { err ->
        showStatus("Load failed: ${err.message ?: "Corrupted project"}")
      }
      _isBusy.value = false
    }
  }

  fun deleteSavedProject(context: Context, fileName: String) {
    viewModelScope.launch {
      ProjectRepository.deleteProject(context, fileName)
      _savedProjects.value = ProjectRepository.listProjects(context)
      refreshStorageStats(context)
      showStatus("Deleted saved project")
    }
  }

  fun resetScene() {
    pushUndoSnapshot()
    timeline.clearAll()
    particleSimulator.reset()
    rigidBodySimulator.reset()
    clothSimulator.reset()
    clothSimulator.isRunning = false
    activeClothObjectId = null
    _particlesSnapshot.value = emptyList()
    _motionPathPoints.value = emptyList()
    _currentProjectName.value = "Scene_01"
    loadDefaultScene()
    syncSimulationLoop()
    showStatus("New Scene created")
  }

  fun trimMemory() {
    TextureManager.clearCache()
    while (undoStack.size > 5) undoStack.removeAt(0)
    while (redoStack.size > 3) redoStack.removeAt(0)
    _objects.value.forEach { it.invalidateMeshCache() }
    updateHistoryButtons()
  }

  fun showStatus(msg: String) {
    _statusMessage.value = msg
    statusClearJob?.cancel()
    statusClearJob = viewModelScope.launch {
      delay(2800)
      if (_statusMessage.value == msg) {
        _statusMessage.value = null
      }
    }
  }

  override fun onCleared() {
    super.onCleared()
    simulationJob?.cancel()
    autosaveJob?.cancel()
    aiStreamJob?.cancel()
    TextureManager.clearCache()
  }
}
