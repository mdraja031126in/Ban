package com.example.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.*
import com.example.animation.*
import com.example.auth.AuthManager
import com.example.behavior.*
import com.example.database.DatabaseModule
import com.example.database.LocalStorageRepository
import com.example.database.ProjectMetadataEntity
import com.example.diagnostics.DiagnosticLogger
import com.example.diagnostics.LogCategory
import com.example.ecosystem.*
import com.example.engine.*
import com.example.engine.geometry.Mesh
import com.example.engine.geometry.MeshStorage
import com.example.expansion.MassiveExpansionStudio
import com.example.grading.*
import com.example.io.*
import com.example.model3d.*
import com.example.nodes.CompositorGraph
import com.example.nodes.CompositorNodeType
import com.example.nodes.NodeGraph
import com.example.physics.*
import com.example.rigging.*
import com.example.stickers.*
import com.example.textstudio.*
import com.example.update.*
import com.example.vehicle.*
import com.example.videoeditor.*
import com.example.world.*
import com.example.BuildConfig
import com.example.ui.components.GizmoMode
import com.example.ui.components.WorkspaceTab
import com.example.ui.customization.ShortcutBinding
import com.example.ui.customization.UiCustomizationRepository
import com.example.ui.customization.UiCustomizationState
import com.example.ui.customization.UiElementConfig
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.max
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
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

class StudioViewModel : ViewModel(), LiveVoiceStudioDelegate {
  private val _objects = MutableStateFlow<List<SceneObject>>(emptyList())
  val objects: StateFlow<List<SceneObject>> = _objects.asStateFlow()

  private val _selectedObjectId = MutableStateFlow<String?>("cube_0")
  val selectedObjectId: StateFlow<String?> = _selectedObjectId.asStateFlow()

  val selectedObject: SceneObject?
    get() = _objects.value.firstOrNull { it.id == _selectedObjectId.value }

  val camera = Camera3D()
  val sculptEngine = SculptEngine()
  val nodeGraph = NodeGraph()
  val compositorGraph = CompositorGraph()
  val timeline = TimelineController()
  val particleSimulator = ParticleSimulator()
  val rigidBodySimulator = RigidBodySimulator()
  val clothSimulator = ClothSimulator()
  val multiRigidBodyWorld = MultiRigidBodyWorld()
  val ragdollSolver = RagdollSolver()
  val softBodySolver = SoftBodyMeshSolver()
  val hairRopeSim = HairRopeVerletSim()
  val fluidOceanSolver = FluidOceanWaveSolver()
  val fluidWaterSimulator = FluidWaterSimulator()
  val volumetricFireSmoke = VolumetricFireSmokeSolver()
  val advancedParticles = AdvancedParticleSystem()
  val weatherSimulator = WeatherVfxSimulator()
  val characterController = CharacterController()
  val facialAnimator = FacialAnimator()
  private var activeClothObjectId: String? = null
  private val _hasActiveCloth = MutableStateFlow(false)
  val hasActiveCloth: StateFlow<Boolean> = _hasActiveCloth.asStateFlow()
  private var activeOceanObjectId: String? = null
  private var vfxSimClockSec = 0f

  private val idCounter = AtomicInteger(1)

  private val _armature = MutableStateFlow<Armature?>(null)
  val armature: StateFlow<Armature?> = _armature.asStateFlow()

  private val _selectedBoneId = MutableStateFlow<String?>(null)
  val selectedBoneId: StateFlow<String?> = _selectedBoneId.asStateFlow()

  private val _weightPaintMode = MutableStateFlow(false)
  val weightPaintMode: StateFlow<Boolean> = _weightPaintMode.asStateFlow()

  private val _weightPaintSubtract = MutableStateFlow(false)
  val weightPaintSubtract: StateFlow<Boolean> = _weightPaintSubtract.asStateFlow()

  private val _weightPaintBrushRadius = MutableStateFlow(0.45f)
  val weightPaintBrushRadius: StateFlow<Float> = _weightPaintBrushRadius.asStateFlow()

  private val _walkCycleConfig = MutableStateFlow(WalkCycleConfig())
  val walkCycleConfig: StateFlow<WalkCycleConfig> = _walkCycleConfig.asStateFlow()

  private val _activeBvhClip = MutableStateFlow<BvhClip?>(null)
  val activeBvhClip: StateFlow<BvhClip?> = _activeBvhClip.asStateFlow()

  private val _physicsWorldSettings = MutableStateFlow(PhysicsWorldSettings())
  val physicsWorldSettings: StateFlow<PhysicsWorldSettings> = _physicsWorldSettings.asStateFlow()

  private val _hairPointsSnapshot = MutableStateFlow<List<Vec3>>(emptyList())
  val hairPointsSnapshot: StateFlow<List<Vec3>> = _hairPointsSnapshot.asStateFlow()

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

  private val _isPropertiesOpen = MutableStateFlow(true)
  val isPropertiesOpen: StateFlow<Boolean> = _isPropertiesOpen.asStateFlow()

  private val _isKnifeToolActive = MutableStateFlow(false)
  val isKnifeToolActive: StateFlow<Boolean> = _isKnifeToolActive.asStateFlow()

  private val _proportionalEnabled = MutableStateFlow(false)
  val proportionalEnabled: StateFlow<Boolean> = _proportionalEnabled.asStateFlow()

  private val _proportionalRadius = MutableStateFlow(1.2f)
  val proportionalRadius: StateFlow<Float> = _proportionalRadius.asStateFlow()

  private val _motionPathPoints = MutableStateFlow<List<Vec3>>(emptyList())
  val motionPathPoints: StateFlow<List<Vec3>> = _motionPathPoints.asStateFlow()

  private val _motionPaths = MutableStateFlow<List<MotionPath3D>>(emptyList())
  val motionPaths: StateFlow<List<MotionPath3D>> = _motionPaths.asStateFlow()

  private val _behaviorConfigs = MutableStateFlow<List<SceneBehaviorConfig>>(emptyList())
  val behaviorConfigs: StateFlow<List<SceneBehaviorConfig>> = _behaviorConfigs.asStateFlow()

  private val _isBehaviorLivePlaying = MutableStateFlow(false)
  val isBehaviorLivePlaying: StateFlow<Boolean> = _isBehaviorLivePlaying.asStateFlow()

  // Vehicle manual driving/flying state & assembly registry
  private val vehicleAssemblies = mutableMapOf<String, VehicleAssembly>()
  private val vehiclePartToRoot = mutableMapOf<String, String>()
  private val vehicleSpecs = mutableMapOf<String, VehicleBuildSpec>()
  private val vehicleControlStates = mutableMapOf<String, VehicleControlState>()
  private val _selectedVehicleState = MutableStateFlow<VehicleControlState?>(null)
  val selectedVehicleState: StateFlow<VehicleControlState?> = _selectedVehicleState.asStateFlow()

  private val _compositorRevision = MutableStateFlow(0)
  val compositorRevision: StateFlow<Int> = _compositorRevision.asStateFlow()

  private var behaviorClockSec = 0f

  private val _statusMessage = MutableStateFlow<String?>(null)
  val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

  private val _worldSettings = MutableStateFlow(WorldSettings())
  val worldSettings: StateFlow<WorldSettings> = _worldSettings.asStateFlow()

  private val _uiCustomization = MutableStateFlow(UiCustomizationState())
  val uiCustomization: StateFlow<UiCustomizationState> = _uiCustomization.asStateFlow()

  private val _performanceStats = MutableStateFlow(PerformanceStats())
  val performanceStats: StateFlow<PerformanceStats> = _performanceStats.asStateFlow()

  private val _viewportRevision = MutableStateFlow(0)
  val viewportRevision: StateFlow<Int> = _viewportRevision.asStateFlow()

  private val _particlesSnapshot = MutableStateFlow<List<Particle>>(emptyList())
  val particlesSnapshot: StateFlow<List<Particle>> = _particlesSnapshot.asStateFlow()

  private val _vfxSnapshot = MutableStateFlow(VfxSceneSnapshot())
  val vfxSnapshot: StateFlow<VfxSceneSnapshot> = _vfxSnapshot.asStateFlow()

  private val _vfxCacheSummary = MutableStateFlow(VfxCacheSummary())
  val vfxCacheSummary: StateFlow<VfxCacheSummary> = _vfxCacheSummary.asStateFlow()

  private val _renderQueue = MutableStateFlow<List<RenderQueueItem>>(emptyList())
  val renderQueue: StateFlow<List<RenderQueueItem>> = _renderQueue.asStateFlow()

  // Project Persistence, Autosave Recovery & Storage Telemetry
  private val _currentProjectName = MutableStateFlow("New Project")
  val currentProjectName: StateFlow<String> = _currentProjectName.asStateFlow()

  private val sessionCreatedProjectNames = mutableSetOf("New Project")

  private val _savedProjects = MutableStateFlow<List<SavedProjectSummary>>(emptyList())
  val savedProjects: StateFlow<List<SavedProjectSummary>> = _savedProjects.asStateFlow()

  private val _roomProjects = MutableStateFlow<List<ProjectMetadataEntity>>(emptyList())
  val roomProjects: StateFlow<List<ProjectMetadataEntity>> = _roomProjects.asStateFlow()

  private val _cloudProjects = MutableStateFlow<List<CloudProjectRecord>>(emptyList())
  val cloudProjects: StateFlow<List<CloudProjectRecord>> = _cloudProjects.asStateFlow()

  private val _isCloudSyncing = MutableStateFlow(false)
  val isCloudSyncing: StateFlow<Boolean> = _isCloudSyncing.asStateFlow()

  private val _cloudSyncError = MutableStateFlow<String?>(null)
  val cloudSyncError: StateFlow<String?> = _cloudSyncError.asStateFlow()

  private val _storageStats = MutableStateFlow<StorageStats?>(null)
  val storageStats: StateFlow<StorageStats?> = _storageStats.asStateFlow()

  private val _hasPendingRecovery = MutableStateFlow(false)
  val hasPendingRecovery: StateFlow<Boolean> = _hasPendingRecovery.asStateFlow()

  private val _isBusy = MutableStateFlow(false)
  val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

  private val _isInitializing = MutableStateFlow(true)
  val isInitializing: StateFlow<Boolean> = _isInitializing.asStateFlow()

  // Local Room Storage & Cloud Sync Repositories + Viewport Recorder
  private var localStorageRepository: LocalStorageRepository? = null
  private var roomObserverJob: Job? = null
  private var cloudObserverJob: Job? = null
  val viewportRecorder = ViewportRecorder()

  private val _recordingSessionState = MutableStateFlow(RecordingSessionState())
  val recordingSessionState: StateFlow<RecordingSessionState> = _recordingSessionState.asStateFlow()

  private val _recordingConfig = MutableStateFlow(RecordingConfig())
  val recordingConfig: StateFlow<RecordingConfig> = _recordingConfig.asStateFlow()

  private val _savedRecordings = MutableStateFlow<List<RecordedItem>>(emptyList())
  val savedRecordings: StateFlow<List<RecordedItem>> = _savedRecordings.asStateFlow()

  // In-App Auto-Update System
  val availableUpdate: StateFlow<AppUpdateInfo?> = AutoUpdateManager.availableUpdate
  val downloadState: StateFlow<UpdateDownloadState> = AutoUpdateManager.downloadState
  val updateCheckState: StateFlow<UpdateCheckState> = AutoUpdateManager.checkState
  val autoCheckEnabled: StateFlow<Boolean> = AutoUpdateManager.autoCheckEnabled
  val wifiOnlyDownload: StateFlow<Boolean> = AutoUpdateManager.wifiOnlyDownload
  private val _showUpdateCenter = MutableStateFlow(false)
  val showUpdateCenter: StateFlow<Boolean> = _showUpdateCenter.asStateFlow()
  private var isSessionInitialized = false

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

  private val _aiSceneCommandSummary = MutableStateFlow("")
  val aiSceneCommandSummary: StateFlow<String> = _aiSceneCommandSummary.asStateFlow()

  private var lastAiRetryAction: (() -> Unit)? = null

  // Gemini Live Voice & Function Calling Engine
  val liveVoiceManager = GeminiLiveVoiceManager()
  val liveVoiceStatus: StateFlow<LiveVoiceStatus> = liveVoiceManager.status
  val liveVoiceError: StateFlow<String?> = liveVoiceManager.errorMessage
  val liveVoiceTranscripts: StateFlow<List<LiveTranscriptItem>> = liveVoiceManager.transcripts
  val liveVoiceToolLogs: StateFlow<List<LiveToolExecutionLog>> = liveVoiceManager.toolLogs
  val liveVoiceActiveModel: StateFlow<String> = liveVoiceManager.activeModelId

  private val _activeVoiceTool = MutableStateFlow<String?>(null)
  val activeVoiceTool: StateFlow<String?> = _activeVoiceTool.asStateFlow()

  private val _isLiveVoicePanelVisible = MutableStateFlow(false)
  val isLiveVoicePanelVisible: StateFlow<Boolean> = _isLiveVoicePanelVisible.asStateFlow()

  private val registeredUiActions = linkedMapOf<String, RegisteredUiAction>()

  // Ecosystem Catalog & Plugins State
  private val _ecosystemAssets = MutableStateFlow<List<EcosystemAssetItem>>(emptyList())
  val ecosystemAssets: StateFlow<List<EcosystemAssetItem>> = _ecosystemAssets.asStateFlow()

  private val _assetDownloadProgress = MutableStateFlow<Map<String, Float>>(emptyMap())
  val assetDownloadProgress: StateFlow<Map<String, Float>> = _assetDownloadProgress.asStateFlow()

  private val _assetCdnUrl = MutableStateFlow("")
  val assetCdnUrl: StateFlow<String> = _assetCdnUrl.asStateFlow()

  private val _plugins = MutableStateFlow<List<StudioPlugin>>(emptyList())
  val plugins: StateFlow<List<StudioPlugin>> = _plugins.asStateFlow()

  val historyManager = SceneHistoryManager(maxDepth = 32)
  private var pendingTransformObjectId: String? = null
  private var pendingTransformBefore: Transform3D? = null

  private val _canUndo = MutableStateFlow(false)
  val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()

  private val _canRedo = MutableStateFlow(false)
  val canRedo: StateFlow<Boolean> = _canRedo.asStateFlow()

  private val _undoHistoryLabels = MutableStateFlow<List<String>>(emptyList())
  val undoHistoryLabels: StateFlow<List<String>> = _undoHistoryLabels.asStateFlow()

  private val _redoHistoryLabels = MutableStateFlow<List<String>>(emptyList())
  val redoHistoryLabels: StateFlow<List<String>> = _redoHistoryLabels.asStateFlow()

  private val _checkpoints = MutableStateFlow<List<CheckpointEntry>>(emptyList())
  val checkpoints: StateFlow<List<CheckpointEntry>> = _checkpoints.asStateFlow()

  private val poseRestMeshes = mutableMapOf<String, Mesh3D>()
  private var pendingBoneTransformChanged = false
  private var simulationJob: Job? = null
  private var statusClearJob: Job? = null
  private var autosaveJob: Job? = null
  private var aiStreamJob: Job? = null
  private var lastStatsUpdateMs = 0L

  // Multi-Selection State
  private val _selectedObjectIds = MutableStateFlow<Set<String>>(setOf("cube_0"))
  val selectedObjectIds: StateFlow<Set<String>> = _selectedObjectIds.asStateFlow()

  // Professional Multi-Camera System
  private val _sceneCameras = MutableStateFlow<List<SceneCameraItem>>(
    listOf(SceneCameraItem("cam_main", "Main Camera", isActive = true))
  )
  val sceneCameras: StateFlow<List<SceneCameraItem>> = _sceneCameras.asStateFlow()

  private val _activeCameraId = MutableStateFlow("cam_main")
  val activeCameraId: StateFlow<String> = _activeCameraId.asStateFlow()

  private val _lastGlbImportReport = MutableStateFlow<GlbImportReport?>(null)
  val lastGlbImportReport: StateFlow<GlbImportReport?> = _lastGlbImportReport.asStateFlow()

  fun dismissGlbImportReport() {
    _lastGlbImportReport.value = null
  }

  // Fur, Hair, Fiber & Fabric Engine
  val furEngine = FurHairEngine()
  private val _furConfig = MutableStateFlow(furEngine.config)
  val furConfig: StateFlow<FurConfig> = _furConfig.asStateFlow()

  private val _isFurGroomingActive = MutableStateFlow(false)
  val isFurGroomingActive: StateFlow<Boolean> = _isFurGroomingActive.asStateFlow()

  private val _activeGroomTool = MutableStateFlow(GroomTool.COMB)
  val activeGroomTool: StateFlow<GroomTool> = _activeGroomTool.asStateFlow()

  private val _groomBrushRadius = MutableStateFlow(0.6f)
  val groomBrushRadius: StateFlow<Float> = _groomBrushRadius.asStateFlow()

  // Core Parametric Geometry Engine Storage
  val geometryStorage = MeshStorage()

  // Unified Video Editor, Text Studio, and Sticker Studio State
  val videoEditorEngine = VideoEditorEngine()

  private val _textLayers = MutableStateFlow(
    listOf(TextLayer(name = "Main Title", text = "IN3D ULTIMATE"))
  )
  val textLayers: StateFlow<List<TextLayer>> = _textLayers.asStateFlow()

  private val _stickerLayers = MutableStateFlow<List<StickerLayer>>(emptyList())
  val stickerLayers: StateFlow<List<StickerLayer>> = _stickerLayers.asStateFlow()

  init {
    loadDefaultScene()
    registerDefaultUiActions()
  }

  private var appContext: Context? = null

  private fun nextUniqueId(prefix: String): String = "${prefix}_${idCounter.getAndIncrement()}"

  private fun bumpViewport() {
    _viewportRevision.value = _viewportRevision.value + 1
    appContext?.let { ctx ->
      scheduleAutosave(ctx)
    }
  }

  fun getNextUniqueProjectNameSync(excludeCurrentName: Boolean = false): String {
    val existing = buildSet {
      addAll(_roomProjects.value.map { it.projectName.trim() })
      addAll(_savedProjects.value.map { it.projectName.trim() })
      addAll(_cloudProjects.value.map { it.projectName.trim() })
      addAll(sessionCreatedProjectNames)
      if (excludeCurrentName) {
        add(_currentProjectName.value.trim())
      }
    }
    if (!existing.contains("New Project")) return "New Project"
    var i = 1
    while (existing.contains("New Project $i")) {
      i++
    }
    return "New Project $i"
  }

  private fun ensureRoomObserver(appContext: Context): LocalStorageRepository {
    val repo = DatabaseModule.provideLocalStorageRepository(appContext)
    if (localStorageRepository !== repo || roomObserverJob == null || roomObserverJob?.isActive != true) {
      localStorageRepository = repo
      roomObserverJob?.cancel()
      roomObserverJob = viewModelScope.launch {
        repo.allProjects.collect { entities ->
          _roomProjects.value = entities
          _savedProjects.value = entities.map { it.toSummary() }
        }
      }
    }
    return repo
  }

  fun initializeAppSession(context: Context) {
    if (isSessionInitialized) return
    isSessionInitialized = true
    appContext = context.applicationContext
    _isInitializing.value = true
    viewModelScope.launch {
      runCatching {
        val appContext = context.applicationContext
        AutoUpdateManager.loadPreferences(appContext)
        val localRepo = ensureRoomObserver(appContext)

        val (settings, assets, cdnUrl, pluginsList, hasAutosave, dbWorldSettings, savedList) = withContext(Dispatchers.IO) {
          val loadedSettings = runCatching { AiSettingsStore.load(appContext) }.getOrNull()
          val loadedAssets = runCatching { AssetEcosystemManager.getCatalog(appContext) }.getOrDefault(emptyList())
          val loadedCdn = runCatching { AssetEcosystemManager.getCdnBaseUrl(appContext) }.getOrDefault("")
          val loadedPlugins = runCatching { PluginManager.loadAllPlugins(appContext) }.getOrDefault(emptyList())
          val autosave = runCatching { ProjectRepository.hasAutosave(appContext) }.getOrDefault(false)
          val storedWorld = runCatching { localRepo.getSavedSettings() }.getOrNull()
          val projectsList = runCatching { ProjectRepository.listProjects(appContext) }.getOrDefault(emptyList())
          if (projectsList.isNotEmpty()) {
            runCatching { localRepo.syncProjectSummaries(projectsList) }
          }
          SessionInitBundle(loadedSettings, loadedAssets, loadedCdn, loadedPlugins, autosave, storedWorld, projectsList)
        }
        if (settings != null) _aiSettings.value = settings
        val prefs = appContext.getSharedPreferences("in3d_user_prefs", Context.MODE_PRIVATE)
        val savedTheme = prefs.getString("app_theme_mode", null)?.let { name ->
          runCatching { AppThemeMode.valueOf(name) }.getOrNull()
        }
        val savedExportFmt = prefs.getString("default_export_format", null)
        val savedAutosave = if (prefs.contains("autosave_enabled")) prefs.getBoolean("autosave_enabled", true) else null
        if (dbWorldSettings != null) {
          _worldSettings.value = dbWorldSettings.copy(
            fullscreenMode = false,
            appThemeMode = savedTheme ?: dbWorldSettings.appThemeMode,
            defaultExportFormat = savedExportFmt ?: dbWorldSettings.defaultExportFormat,
            autosaveEnabled = savedAutosave ?: dbWorldSettings.autosaveEnabled
          )
          fluidWaterSimulator.setResolution(dbWorldSettings.vfxRenderConfig.simulationResolution)
        } else if (savedTheme != null || savedExportFmt != null || savedAutosave != null) {
          val cur = _worldSettings.value
          _worldSettings.value = cur.copy(
            appThemeMode = savedTheme ?: cur.appThemeMode,
            defaultExportFormat = savedExportFmt ?: cur.defaultExportFormat,
            autosaveEnabled = savedAutosave ?: cur.autosaveEnabled
          )
        }
        if (_roomProjects.value.isEmpty() && savedList.isNotEmpty()) {
          _savedProjects.value = savedList
        }
        _uiCustomization.value = withContext(Dispatchers.IO) {
          UiCustomizationRepository.load(appContext)
        }
        _ecosystemAssets.value = assets
        if (cdnUrl.isNotEmpty()) _assetCdnUrl.value = cdnUrl
        _plugins.value = pluginsList
        if (hasAutosave) {
          _hasPendingRecovery.value = true
        }
        _savedRecordings.value = viewportRecorder.getSavedRecordings(appContext)
        refreshStorageStats(appContext)
        if (AutoUpdateManager.autoCheckEnabled.value) {
          launch {
            runCatching { AutoUpdateManager.checkForUpdates(appContext, forceShow = false) }
          }
        }
        DiagnosticLogger.info(LogCategory.DATABASE, "StudioViewModel", "Room DB initialized (${savedList.size} project metadata records synced)")
      }.onFailure {
        isSessionInitialized = false
      }.also {
        _isInitializing.value = false
      }
    }
  }

  private data class SessionInitBundle(
    val settings: AiSettings?,
    val assets: List<EcosystemAssetItem>,
    val cdnUrl: String,
    val plugins: List<StudioPlugin>,
    val hasAutosave: Boolean,
    val worldSettings: WorldSettings?,
    val savedProjects: List<SavedProjectSummary>
  )

  fun refreshStorageStats(context: Context) {
    viewModelScope.launch {
      runCatching {
        val appContext = context.applicationContext
        val stats = withContext(Dispatchers.IO) {
          ProjectRepository.getStorageStats(appContext)
        }
        _storageStats.value = stats
      }
    }
  }

  fun scheduleAutosave(context: Context) {
    if (!_worldSettings.value.autosaveEnabled) return
    autosaveJob?.cancel()
    autosaveJob = viewModelScope.launch {
      delay(3500L)
      val ok = ProjectRepository.saveAutosave(
        context = context,
        objects = _objects.value,
        selectedObjectId = _selectedObjectId.value,
        worldSettings = _worldSettings.value,
        camera = camera,
        armature = _armature.value,
        sceneCameras = _sceneCameras.value,
        activeCameraId = _activeCameraId.value,
        textLayers = _textLayers.value,
        stickerLayers = _stickerLayers.value,
        videoEditorJson = videoEditorEngine.toJsonString(),
        timelineJson = timeline.toJsonObject().toString(),
        motionPathsJson = serializeMotionPathsJson(),
        behaviorsJson = serializeBehaviorsJson(),
        compositorJson = compositorGraph.toJsonObject().toString()
      )
      if (ok) {
        _performanceStats.value = _performanceStats.value.copy(autosaveStatus = "Autosaved")
      }
    }
  }

  fun saveAutosaveNow(context: Context) {
    ProjectRepository.saveAutosaveSync(
      context = context,
      objects = _objects.value,
      selectedObjectId = _selectedObjectId.value,
      worldSettings = _worldSettings.value,
      camera = camera,
      armature = _armature.value,
      sceneCameras = _sceneCameras.value,
      activeCameraId = _activeCameraId.value,
      textLayers = _textLayers.value,
      stickerLayers = _stickerLayers.value,
      videoEditorJson = videoEditorEngine.toJsonString(),
      timelineJson = timeline.toJsonObject().toString(),
      motionPathsJson = serializeMotionPathsJson(),
      behaviorsJson = serializeBehaviorsJson(),
      compositorJson = compositorGraph.toJsonObject().toString()
    )
  }

  fun recoverAutosave(context: Context) {
    viewModelScope.launch {
      _isBusy.value = true
      val res = ProjectRepository.loadAutosave(context)
      res.onSuccess { loaded ->
        pushUndoSnapshot("Recover Autosave")
        _objects.value = loaded.objects
        _selectedObjectId.value = loaded.selectedObjectId ?: loaded.objects.firstOrNull()?.id
        loaded.objects.forEach { it.isSelected = (it.id == _selectedObjectId.value) }
        _worldSettings.value = loaded.worldSettings
        _armature.value = loaded.armature
        _selectedBoneId.value = loaded.armature?.bones?.firstOrNull { it.isSelected }?.id
        if (loaded.sceneCameras.isNotEmpty()) {
          _sceneCameras.value = loaded.sceneCameras
          _activeCameraId.value = loaded.activeCameraId ?: loaded.sceneCameras.first().id
        }
        if (loaded.textLayers.isNotEmpty()) {
          _textLayers.value = loaded.textLayers
        }
        if (loaded.stickerLayers.isNotEmpty()) {
          _stickerLayers.value = loaded.stickerLayers
        }
        loaded.timelineJson?.let { runCatching { timeline.loadFromJsonObject(JSONObject(it)) } }
        restoreMotionPathsJson(loaded.motionPathsJson)
        restoreBehaviorsJson(loaded.behaviorsJson)
        loaded.compositorJson?.let {
          runCatching { compositorGraph.fromJsonObject(JSONObject(it)) }
          _compositorRevision.value++
        }
        loaded.videoEditorJson?.let { videoEditorEngine.loadFromJsonString(it) }
        camera.isCameraViewActive = false
        camera.distance = loaded.cameraDistance
        camera.azimuth = loaded.cameraAzimuth
        camera.elevation = loaded.cameraElevation
        camera.target = loaded.cameraTarget
        camera.isOrthographic = loaded.cameraOrtho
        poseRestMeshes.clear()
        refreshMotionPath()
        _hasPendingRecovery.value = false
        bumpViewport()
        syncSimulationLoop()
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
        name = "Matte Clay Material",
        baseColor = Color(0xFFF2F2F2),
        metallic = 0f,
        roughness = 0.72f,
        specular = 0.25f,
        smoothShading = false,
        matcap = MatCapPreset.STUDIO_GRAY
      )
    )
    val defaultLight = SceneObject(
      id = "light_0",
      name = "Key Light",
      type = ObjectType.LIGHT,
      transform = Transform3D(position = Vec3(4f, 6f, 5f)),
      light = Light3D(type = LightType.POINT, intensity = 1.8f, color = Color(0xFFFFFDF8), range = 32f)
    )
    _objects.value = listOf(defaultCube, defaultLight)
    _selectedObjectId.value = "cube_0"
    _selectedObjectIds.value = setOf("cube_0")
    defaultCube.isSelected = true
    _armature.value = null
    _selectedBoneId.value = null
    _weightPaintMode.value = false
    camera.isCameraViewActive = false
    if (_sceneCameras.value.isEmpty()) {
      _sceneCameras.value = listOf(SceneCameraItem("cam_main", "Main Camera", isActive = true))
      _activeCameraId.value = "cam_main"
    }
    particleSimulator.clearAll()
    _particlesSnapshot.value = emptyList()
    poseRestMeshes.clear()
    vehicleAssemblies.clear()
    vehiclePartToRoot.clear()
    vehicleSpecs.clear()
    vehicleControlStates.clear()
    _selectedVehicleState.value = null
    updateHistoryButtons()
    bumpViewport()
  }

  private fun hasAnyLiveSimulation(): Boolean {
    val phyActive = rigidBodySimulator.isRunning ||
      particleSimulator.isEmitting ||
      clothSimulator.isRunning ||
      multiRigidBodyWorld.isRunning ||
      softBodySolver.isRunning ||
      hairRopeSim.isRunning ||
      fluidOceanSolver.isRunning
    val vfxActive = fluidWaterSimulator.isRunning ||
      volumetricFireSmoke.isRunning ||
      advancedParticles.isRunning ||
      weatherSimulator.isRunning
    val facialActive = facialAnimator.lipSyncActive ||
      (_armature.value != null && facialAnimator.autoBlinkEnabled && _workspace.value == WorkspaceTab.ANIMATION)
    val behaviorActive = _isBehaviorLivePlaying.value && _behaviorConfigs.value.any { it.isEnabled && it.role != BehaviorRole.NONE }
    return timeline.isPlaying ||
      behaviorActive ||
      characterController.isActive ||
      ragdollSolver.mode != RagdollMode.OFF ||
      recordingSessionState.value.isRecording ||
      phyActive ||
      vfxActive ||
      facialActive
  }

  private fun syncSimulationLoop() {
    val needsLoop = hasAnyLiveSimulation()
    if (!needsLoop) {
      simulationJob?.cancel()
      simulationJob = null
      return
    }
    if (simulationJob?.isActive == true) return

    simulationJob = viewModelScope.launch {
      var lastTime = System.currentTimeMillis()
      while (isActive) {
        if (!hasAnyLiveSimulation()) break

        val now = System.currentTimeMillis()
        val dt = ((now - lastTime).toFloat() / 1000f).coerceIn(0.001f, 0.05f)
        lastTime = now
        var dirty = false

        if (timeline.isPlaying) {
          timeline.advanceByDelta(dt)
          timeline.applyToScene(_objects.value, camera, _armature.value)
          evaluateBehaviorsForCurrentTimelineOrClock(dt, fromTimeline = true)
          selectedObject?.let { obj ->
            if (obj.shapeKeys.isNotEmpty()) obj.invalidateMeshCache()
          }
          if (_armature.value != null && (timeline.boneTracks.isNotEmpty() || timeline.animationLayers.isNotEmpty())) {
            applyArmaturePoseToSelected(autoKeyIfEnabled = false)
          }
          dirty = true
        } else if (_isBehaviorLivePlaying.value) {
          evaluateBehaviorsForCurrentTimelineOrClock(dt, fromTimeline = false)
          dirty = true
        }

        if (characterController.isActive) {
          characterController.step(dt, _walkCycleConfig.value, _armature.value, selectedObject, _objects.value)
          if (_armature.value != null) {
            applyArmaturePoseToSelected(autoKeyIfEnabled = false)
          }
          dirty = true
        }

        if (ragdollSolver.mode != RagdollMode.OFF && _armature.value != null) {
          ragdollSolver.step(_armature.value!!, _physicsWorldSettings.value, dt)
          applyArmaturePoseToSelected(autoKeyIfEnabled = false)
          dirty = true
        }

        if (facialAnimator.lipSyncActive || (_armature.value != null && facialAnimator.autoBlinkEnabled && _workspace.value == WorkspaceTab.ANIMATION)) {
          facialAnimator.step(dt, _armature.value, selectedObject)
          selectedObject?.let { if (it.shapeKeys.isNotEmpty()) it.invalidateMeshCache() }
          dirty = true
        }

        val worldCfg = _physicsWorldSettings.value
        val anyPhy = rigidBodySimulator.isRunning ||
          particleSimulator.isEmitting ||
          clothSimulator.isRunning ||
          multiRigidBodyWorld.isRunning ||
          softBodySolver.isRunning ||
          hairRopeSim.isRunning ||
          fluidOceanSolver.isRunning
        val anyVfx = fluidWaterSimulator.isRunning ||
          volumetricFireSmoke.isRunning ||
          advancedParticles.isRunning ||
          weatherSimulator.isRunning

        if (anyPhy || anyVfx) {
          vfxSimClockSec += dt
          val lowMem = _worldSettings.value.lowMemoryMode || _worldSettings.value.qualityMode == QualityMode.LOW_POLY
          val vfxCfg = _worldSettings.value.vfxRenderConfig

          if (particleSimulator.isEmitting) {
            val emitterId = particleSimulator.assignedObjectId
            if (emitterId != null) {
              val owner = _objects.value.firstOrNull { it.id == emitterId }
              if (owner != null) {
                particleSimulator.emitterPosition = owner.transform.position
              } else {
                particleSimulator.clearAll()
                _particlesSnapshot.value = emptyList()
              }
            }
            if (particleSimulator.isEmitting) {
              val maxP = if (lowMem) 40 else 90
              particleSimulator.maxParticles = maxP
              particleSimulator.gravity = worldCfg.gravityY
              particleSimulator.windX = worldCfg.windForce.x
              particleSimulator.windZ = worldCfg.windForce.z
              particleSimulator.turbulence = worldCfg.turbulenceStrength
              particleSimulator.update(dt)
              _particlesSnapshot.value = particleSimulator.particles.toList()
            }
          } else if (_particlesSnapshot.value.isNotEmpty()) {
            _particlesSnapshot.value = emptyList()
          }

          if (multiRigidBodyWorld.isRunning) {
            multiRigidBodyWorld.step(_objects.value, worldCfg, dt)
          } else if (rigidBodySimulator.isRunning) {
            rigidBodySimulator.gravity = worldCfg.gravityY
            rigidBodySimulator.windX = worldCfg.windForce.x
            rigidBodySimulator.step(dt)
            selectedObject?.let {
              if (it.id != activeClothObjectId && it.id != activeOceanObjectId && it.id != fluidWaterSimulator.targetObjectId) {
                it.transform.position = rigidBodySimulator.position
                it.transform.rotation = rigidBodySimulator.rotationDeg
              }
            }
          }

          if (clothSimulator.isRunning && activeClothObjectId != null) {
            val clothObj = _objects.value.firstOrNull { it.id == activeClothObjectId }
            val clothMesh = clothObj?.mesh
            if (clothObj != null && clothMesh != null) {
              val colliders = _objects.value.filter {
                it.id != activeClothObjectId && it.isVisible && it.type == ObjectType.MESH
              }
              clothSimulator.stepIntoMesh(clothMesh, dt, colliders, clothObj.transform.position)
              clothObj.invalidateMeshCache()
            }
          }

          if (softBodySolver.isRunning) {
            _objects.value.firstOrNull { it.id == softBodySolver.targetObjectId }?.let { sbObj ->
              softBodySolver.stepIntoMesh(sbObj, worldCfg, dt)
              sbObj.invalidateMeshCache()
            }
          }

          if (fluidOceanSolver.isRunning) {
            val oceanObj = _objects.value.firstOrNull { it.id == fluidOceanSolver.targetObjectId }
            if (oceanObj != null) {
              val splash = selectedObject?.takeIf { it.id != oceanObj.id }?.transform?.position
              fluidOceanSolver.stepIntoMesh(oceanObj, splash, dt)
              oceanObj.invalidateMeshCache()
            }
          }

          if (fluidWaterSimulator.isRunning) {
            fluidWaterSimulator.setResolution(if (lowMem) minOf(14, vfxCfg.simulationResolution) else vfxCfg.simulationResolution)
            val waterObj = _objects.value.firstOrNull { it.id == fluidWaterSimulator.targetObjectId }
            fluidWaterSimulator.step(
              objects = _objects.value,
              waterObj = waterObj,
              dt = dt,
              substeps = if (lowMem) 1 else vfxCfg.simulationAccuracy.coerceIn(1, 4)
            )
          }

          if (volumetricFireSmoke.isRunning) {
            val fireOwnerId = volumetricFireSmoke.assignedObjectId
            if (fireOwnerId != null) {
              val owner = _objects.value.firstOrNull { it.id == fireOwnerId }
              if (owner != null) {
                volumetricFireSmoke.emitterPosition = owner.transform.position.copy(
                  y = (owner.transform.position.y - 0.1f).coerceAtLeast(0.15f)
                )
              } else {
                volumetricFireSmoke.reset()
              }
            }
            if (volumetricFireSmoke.isRunning) {
              volumetricFireSmoke.maxVolumeCells = if (lowMem) 48 else (vfxCfg.volumeResolution * 2 + 24).coerceIn(36, 128)
              volumetricFireSmoke.step(_objects.value, dt)
            }
          }

          if (advancedParticles.isRunning) {
            val advOwnerId = advancedParticles.assignedObjectId
            if (advOwnerId != null) {
              val owner = _objects.value.firstOrNull { it.id == advOwnerId }
              if (owner != null) {
                advancedParticles.emitterPosition = owner.transform.position + Vec3(0f, 0.4f, 0f)
              } else {
                advancedParticles.reset()
              }
            }
            if (advancedParticles.isRunning) {
              val cap = if (lowMem) 90 else (180 * vfxCfg.particleResolution).toInt().coerceIn(70, 320)
              if (advancedParticles.maxParticles > cap) advancedParticles.maxParticles = cap
              advancedParticles.step(_objects.value, if (fluidWaterSimulator.isRunning) fluidWaterSimulator else null, dt)
            }
          }

          if (weatherSimulator.isRunning) {
            val weatherCap = if (lowMem) 80 else (150 * vfxCfg.particleResolution).toInt().coerceIn(60, 240)
            weatherSimulator.step(dt, maxWeatherParticles = weatherCap)
          }

          if (hairRopeSim.isRunning) {
            val headAnchor = _armature.value?.getPosedSegments()?.get("head")?.tailWorld
              ?: selectedObject?.transform?.position?.plus(Vec3(0f, 1.4f, 0f))
              ?: hairRopeSim.anchorPos
            hairRopeSim.anchorPos = headAnchor
            hairRopeSim.step(worldCfg, dt)
            _hairPointsSnapshot.value = hairRopeSim.points.toList()
          }

          publishVfxSnapshot()
          dirty = true
        }

        if (_recordingSessionState.value.isRecording) {
          viewportRecorder.updateTick()
          _recordingSessionState.value = viewportRecorder.getSessionState()
        }

        if (dirty) bumpViewport()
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

  private fun serializeMotionPathsJson(): String {
    val arr = JSONArray()
    _motionPaths.value.forEach { arr.put(it.toJson()) }
    return arr.toString()
  }

  private fun restoreMotionPathsJson(raw: String?) {
    if (raw.isNullOrBlank()) {
      _motionPaths.value = emptyList()
      return
    }
    runCatching {
      val arr = JSONArray(raw)
      val list = mutableListOf<MotionPath3D>()
      for (i in 0 until arr.length()) {
        list.add(MotionPath3D.fromJson(arr.getJSONObject(i)))
      }
      _motionPaths.value = list
    }
  }

  private fun serializeBehaviorsJson(): String {
    val arr = JSONArray()
    _behaviorConfigs.value.forEach { arr.put(it.toJson()) }
    return arr.toString()
  }

  private fun restoreBehaviorsJson(raw: String?) {
    if (raw.isNullOrBlank()) {
      _behaviorConfigs.value = emptyList()
      return
    }
    runCatching {
      val arr = JSONArray(raw)
      val list = mutableListOf<SceneBehaviorConfig>()
      for (i in 0 until arr.length()) {
        list.add(SceneBehaviorConfig.fromJson(arr.getJSONObject(i)))
      }
      _behaviorConfigs.value = list
    }
  }

  private fun evaluateBehaviorsForCurrentTimelineOrClock(dt: Float, fromTimeline: Boolean) {
    val behaviors = _behaviorConfigs.value
    if (behaviors.isEmpty()) return
    val span = (timeline.endFrame - timeline.startFrame).coerceAtLeast(1).toFloat()
    val uNorm = if (fromTimeline) {
      ((timeline.currentFrame - timeline.startFrame).toFloat() / span).coerceIn(0f, 1f)
    } else {
      behaviorClockSec += dt
      ((behaviorClockSec / 8.0f) % 1f)
    }
    val timeSec = if (fromTimeline) {
      (timeline.currentFrame - timeline.startFrame).toFloat() / timeline.fps.coerceAtLeast(1).toFloat()
    } else {
      behaviorClockSec
    }
    val pathMap = _motionPaths.value.associateBy { it.id }
    val list = _objects.value
    for (cfg in behaviors) {
      if (cfg.isEnabled && cfg.role != BehaviorRole.NONE) {
        RealWorldBehaviorEngine.evaluateBehaviorAt(
          config = cfg,
          path = cfg.pathId?.let { pathMap[it] },
          uNorm = uNorm,
          timeSec = timeSec,
          objects = list,
          worldSettings = _worldSettings.value,
          camera = if (cfg.cameraFollow) camera else null
        )
      }
    }
  }

  private fun captureScenePayload(): SceneSnapshotPayload = SceneSnapshotPayload(
    objects = _objects.value,
    selectedObjectId = _selectedObjectId.value,
    selectedObjectIds = _selectedObjectIds.value,
    timelineJson = runCatching { timeline.toJsonObject().toString() }.getOrNull(),
    motionPathsJson = runCatching { serializeMotionPathsJson() }.getOrNull(),
    behaviorsJson = runCatching { serializeBehaviorsJson() }.getOrNull(),
    compositorJson = runCatching { compositorGraph.toJsonObject().toString() }.getOrNull(),
    videoEditorJson = runCatching { videoEditorEngine.toJsonString() }.getOrNull()
  ).deepCopy()

  private fun applyScenePayload(payload: SceneSnapshotPayload) {
    val restored = payload.deepCopy()
    _objects.value = restored.objects
    val validIds = restored.objects.map { it.id }.toSet()
    val nextSelectedIds = restored.selectedObjectIds.intersect(validIds)
    val nextPrimaryId = restored.selectedObjectId?.takeIf { it in validIds }
      ?: nextSelectedIds.firstOrNull()
      ?: restored.objects.firstOrNull()?.id
    val resolvedSet = if (nextSelectedIds.isNotEmpty()) nextSelectedIds else listOfNotNull(nextPrimaryId).toSet()
    _selectedObjectId.value = nextPrimaryId
    _selectedObjectIds.value = resolvedSet
    restored.objects.forEach { it.isSelected = (it.id in resolvedSet) }
    restored.timelineJson?.let { runCatching { timeline.loadFromJsonObject(JSONObject(it)) } }
    if (restored.motionPathsJson != null) restoreMotionPathsJson(restored.motionPathsJson)
    if (restored.behaviorsJson != null) restoreBehaviorsJson(restored.behaviorsJson)
    restored.compositorJson?.let {
      runCatching { compositorGraph.fromJsonObject(JSONObject(it)) }
      _compositorRevision.value++
    }
    restored.videoEditorJson?.let { videoEditorEngine.loadFromJsonString(it) }
    selectedObject?.material?.let { nodeGraph.syncFromMaterial(it) }
    refreshMotionPath()
    bumpViewport()
    syncSimulationLoop()
  }

  fun recordUnifiedUndo(label: String = "Studio Edit") {
    pushUndoSnapshot(label)
  }

  private fun pushUndoSnapshot(label: String = "Scene Edit") {
    val before = captureScenePayload()
    val cmd = SceneSnapshotCommand(
      label = label,
      before = before,
      after = null,
      captureCurrent = ::captureScenePayload,
      applyPayload = ::applyScenePayload
    )
    historyManager.pushAlreadyAppliedCommand(cmd)
    val maxDepth = maxUndoDepthForScene()
    if (historyManager.undoHistoryLabels.size > maxDepth) {
      historyManager.trim(maxUndo = maxDepth, maxRedo = 16)
    }
    updateHistoryButtons()
  }

  private fun discardLastUndoSnapshot() {
    historyManager.discardLastUndo()
    updateHistoryButtons()
  }

  private fun updateHistoryButtons() {
    _canUndo.value = historyManager.canUndo
    _canRedo.value = historyManager.canRedo
    _undoHistoryLabels.value = historyManager.undoHistoryLabels
    _redoHistoryLabels.value = historyManager.redoHistoryLabels
    _checkpoints.value = historyManager.checkpoints
  }

  fun undo() {
    val lbl = historyManager.undo()
    if (lbl != null) {
      updateHistoryButtons()
      showStatus("Undo: $lbl")
    }
  }

  fun redo() {
    val lbl = historyManager.redo()
    if (lbl != null) {
      updateHistoryButtons()
      showStatus("Redo: $lbl")
    }
  }

  fun createCheckpoint(name: String = "") {
    val entry = historyManager.addCheckpoint(name, captureScenePayload())
    updateHistoryButtons()
    showStatus("Saved Checkpoint: ${entry.name}")
  }

  fun restoreCheckpoint(checkpointId: String) {
    val cp = historyManager.findCheckpoint(checkpointId) ?: return
    pushUndoSnapshot("Restore Checkpoint (${cp.name})")
    applyScenePayload(cp.snapshot)
    updateHistoryButtons()
    showStatus("Restored Checkpoint: ${cp.name}")
  }

  fun deleteCheckpoint(checkpointId: String) {
    if (historyManager.deleteCheckpoint(checkpointId)) {
      updateHistoryButtons()
      showStatus("Deleted Checkpoint")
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
        setObjectMode(ObjectMode.POSE)
        if (_armature.value == null) {
          showStatus("No rig yet — create one in Rig Studio or Outliner if needed")
        }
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
      val rig = _armature.value
      val targets = if (rig != null && rig.allTargetObjectIds().isNotEmpty()) {
        val ids = rig.allTargetObjectIds()
        _objects.value.filter { it.id in ids }
      } else {
        listOfNotNull(selectedObject)
      }
      for (obj in targets) {
        val m = obj.mesh
        if (m != null && !poseRestMeshes.containsKey(obj.id)) {
          poseRestMeshes[obj.id] = m.clone()
        }
      }
      if (rig != null && _selectedBoneId.value == null) {
        val firstBone = rig.bones.firstOrNull()
        if (firstBone != null) {
          firstBone.isSelected = true
          _selectedBoneId.value = firstBone.id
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
    val clamped = if (settings.lowMemoryMode) {
      settings.copy(vfxRenderConfig = VfxRenderConfig.forTier(settings.vfxQualityTier, lowMemory = true))
    } else settings
    _worldSettings.value = clamped
    fluidWaterSimulator.setResolution(clamped.vfxRenderConfig.simulationResolution)
    volumetricFireSmoke.maxVolumeCells = if (clamped.lowMemoryMode) 48 else (clamped.vfxRenderConfig.volumeResolution * 2 + 24).coerceIn(36, 128)
    localStorageRepository?.let { repo ->
      viewModelScope.launch(Dispatchers.IO) {
        runCatching { repo.saveSettings(clamped) }
      }
    }
    bumpViewport()
    syncSimulationLoop()
  }

  fun setGridStyle(style: GridStyle) {
    updateWorldSettings(_worldSettings.value.copy(gridStyle = style, showGrid = true))
    showStatus("Grid Style: ${style.label}")
  }

  fun applyQuickEnvironmentPreset(presetName: String) {
    val cur = _worldSettings.value
    val next = when (presetName.lowercase()) {
      "night" -> cur.copy(
        timeOfDayHours = 23.0f,
        skyMode = SkyMode.NIGHT_SKY,
        sunAzimuthDeg = 210f,
        sunElevationDeg = -18f,
        sunIntensity = 0.14f,
        sunColor = Color(0xFF7FA6E8),
        moonVisible = true,
        moonBrightness = 0.85f,
        starBrightness = 1.0f,
        fogDensityOverride = 0.12f,
        fogColor = Color(0xFF0E172A),
        worldBrightness = 0.60f,
        ambientIntensity = 0.16f,
        ambientColor = Color(0xFF47608E),
        hdriPreset = HdriPreset.NIGHT_NEON,
        customSkyGradientEnabled = true,
        skyTopColor = Color(0xFF040814),
        skyHorizonColor = Color(0xFF152544)
      )
      "sunset" -> cur.copy(
        timeOfDayHours = 18.4f,
        skyMode = SkyMode.AUTO_TIME,
        sunAzimuthDeg = 275f,
        sunElevationDeg = 10f,
        sunIntensity = 1.15f,
        sunColor = Color(0xFFFF884D),
        moonVisible = true,
        moonBrightness = 0.38f,
        starBrightness = 0.25f,
        fogDensityOverride = 0.16f,
        fogColor = Color(0xFFCC725E),
        worldBrightness = 0.94f,
        ambientIntensity = 0.26f,
        ambientColor = Color(0xFFE8A496),
        hdriPreset = HdriPreset.SUNSET_GOLDEN,
        customSkyGradientEnabled = true,
        skyTopColor = Color(0xFF281E4D),
        skyHorizonColor = Color(0xFFE86A42)
      )
      "starry" -> cur.copy(
        timeOfDayHours = 1.0f,
        skyMode = SkyMode.NIGHT_SKY,
        sunElevationDeg = -32f,
        sunIntensity = 0.10f,
        moonVisible = true,
        moonBrightness = 0.95f,
        cloudDensity = 0.05f,
        starBrightness = 1.5f,
        fogDensityOverride = 0.05f,
        worldBrightness = 0.64f,
        ambientIntensity = 0.18f,
        ambientColor = Color(0xFF5272AC),
        hdriPreset = HdriPreset.NIGHT_NEON,
        customSkyGradientEnabled = true,
        skyTopColor = Color(0xFF02040D),
        skyHorizonColor = Color(0xFF0F1D3A)
      )
      else -> cur.copy(
        timeOfDayHours = 13.5f,
        skyMode = SkyMode.DAY_SKY,
        sunAzimuthDeg = 42f,
        sunElevationDeg = 55f,
        sunIntensity = 1.25f,
        sunColor = Color(0xFFFFF6E5),
        moonVisible = false,
        moonBrightness = 0.2f,
        starBrightness = 0f,
        fogDensityOverride = 0f,
        worldBrightness = 1.05f,
        ambientIntensity = 0.34f,
        ambientColor = Color(0xFFDCE8FA),
        weatherPreset = com.example.model3d.WeatherPreset.CLEAR,
        hdriPreset = HdriPreset.OVERCAST_OUTDOOR,
        customSkyGradientEnabled = false
      )
    }
    updateWorldSettings(next)
    showStatus("Environment: $presetName")
  }

  fun toggleFullscreen() {
    updateWorldSettings(_worldSettings.value.copy(fullscreenMode = !_worldSettings.value.fullscreenMode))
  }

  fun setShowParticlePreviews(show: Boolean) {
    updateWorldSettings(_worldSettings.value.copy(showParticlePreviews = show))
  }

  fun setInputControlMode(mode: InputControlMode) {
    updateWorldSettings(_worldSettings.value.copy(inputControlMode = mode))
    showStatus("Input mode: ${mode.name}")
  }

  fun setAppThemeMode(mode: AppThemeMode, context: Context? = null) {
    updateWorldSettings(_worldSettings.value.copy(appThemeMode = mode))
    context?.applicationContext?.getSharedPreferences("in3d_user_prefs", Context.MODE_PRIVATE)
      ?.edit()?.putString("app_theme_mode", mode.name)?.apply()
    showStatus("Theme: ${mode.label}")
  }

  fun setDefaultExportFormat(format: String, context: Context? = null) {
    updateWorldSettings(_worldSettings.value.copy(defaultExportFormat = format))
    context?.applicationContext?.getSharedPreferences("in3d_user_prefs", Context.MODE_PRIVATE)
      ?.edit()?.putString("default_export_format", format)?.apply()
    showStatus("Default Export Format: $format")
  }

  fun setAutosaveEnabled(enabled: Boolean, context: Context? = null) {
    updateWorldSettings(_worldSettings.value.copy(autosaveEnabled = enabled))
    context?.applicationContext?.getSharedPreferences("in3d_user_prefs", Context.MODE_PRIVATE)
      ?.edit()?.putBoolean("autosave_enabled", enabled)?.apply()
    showStatus(if (enabled) "Autosave ON" else "Autosave OFF")
  }

  fun updateRecordingConfig(config: RecordingConfig) {
    _recordingConfig.value = config
    showStatus("Export Video Config: ${config.resolution.label} @ ${config.fps}fps")
  }

  fun updateUiElementConfig(context: Context, updated: UiElementConfig) {
    val cur = _uiCustomization.value
    val next = cur.copy(elements = cur.elements.map { if (it.id == updated.id) updated else it })
    _uiCustomization.value = next
    viewModelScope.launch(Dispatchers.IO) { UiCustomizationRepository.save(context, next) }
  }

  fun updateShortcutBinding(context: Context, updated: ShortcutBinding) {
    val cur = _uiCustomization.value
    val (nextList, swapped) = UiCustomizationRepository.updateShortcut(cur.shortcuts, updated, swapOnConflict = true)
    val next = cur.copy(shortcuts = nextList)
    _uiCustomization.value = next
    viewModelScope.launch(Dispatchers.IO) { UiCustomizationRepository.save(context, next) }
    if (swapped != null) {
      showStatus("Shortcut reassigned & swapped with ${swapped.label}")
    } else {
      showStatus("Shortcut saved: ${updated.label} -> ${updated.displayCombo}")
    }
  }

  fun resetUiCustomization(context: Context) {
    val reset = UiCustomizationState()
    _uiCustomization.value = reset
    viewModelScope.launch(Dispatchers.IO) { UiCustomizationRepository.save(context, reset) }
    showStatus("Interface & shortcuts reset to defaults")
  }

  fun applyViewportQualityPreset(preset: ViewportQualityPreset) {
    val cur = _worldSettings.value
    val updated = when (preset) {
      ViewportQualityPreset.LOW -> cur.copy(
        viewportQualityPreset = preset,
        qualityMode = QualityMode.LOW_POLY,
        antiAliasingEnabled = false,
        antiAliasingMode = AntiAliasingMode.OFF,
        shadowQualityLevel = 0,
        textureQualityLevel = 0,
        reflectionQualityLevel = 0,
        aoQualityLevel = 0,
        geometryDetailLevel = 0,
        defaultSubdivisionLevel = 0,
        lightingQualityLevel = 0,
        previewQualityLevel = 0,
        lodBias = 1.0f,
        defaultSphereRings = 16,
        defaultPrimitiveSegments = 24
      )
      ViewportQualityPreset.MEDIUM -> cur.copy(
        viewportQualityPreset = preset,
        qualityMode = QualityMode.BALANCED,
        antiAliasingEnabled = true,
        antiAliasingMode = AntiAliasingMode.FXAA_SMOOTH,
        shadowQualityLevel = 1,
        textureQualityLevel = 1,
        reflectionQualityLevel = 1,
        aoQualityLevel = 1,
        geometryDetailLevel = 1,
        defaultSubdivisionLevel = 0,
        lightingQualityLevel = 1,
        previewQualityLevel = 1,
        lodBias = 0.25f,
        defaultSphereRings = 24,
        defaultPrimitiveSegments = 48
      )
      ViewportQualityPreset.HIGH -> cur.copy(
        viewportQualityPreset = preset,
        qualityMode = QualityMode.AUTO,
        antiAliasingEnabled = true,
        antiAliasingMode = AntiAliasingMode.MSAA_2X,
        shadowQualityLevel = 2,
        textureQualityLevel = 2,
        reflectionQualityLevel = 2,
        aoQualityLevel = 2,
        geometryDetailLevel = 2,
        defaultSubdivisionLevel = 1,
        lightingQualityLevel = 2,
        previewQualityLevel = 2,
        lodBias = 0.0f,
        defaultSphereRings = 32,
        defaultPrimitiveSegments = 64
      )
      ViewportQualityPreset.ULTRA -> cur.copy(
        viewportQualityPreset = preset,
        qualityMode = QualityMode.HIGH,
        antiAliasingEnabled = true,
        antiAliasingMode = AntiAliasingMode.SSAA_4X,
        shadowQualityLevel = 4,
        textureQualityLevel = 3,
        reflectionQualityLevel = 2,
        aoQualityLevel = 2,
        geometryDetailLevel = 3,
        defaultSubdivisionLevel = 2,
        lightingQualityLevel = 3,
        previewQualityLevel = 2,
        lodBias = -1.0f,
        defaultSphereRings = 64,
        defaultPrimitiveSegments = 128
      )
    }
    updateWorldSettings(updated)
    showStatus("Viewport Quality: ${preset.label}")
  }

  // ---- Color Grading Studio Helpers ----
  fun updateColorGrading(grading: ColorGradingSettings) {
    updateWorldSettings(_worldSettings.value.copy(colorGrading = grading))
  }

  // ---- Text Studio & 3D/Video Bridge Helpers ----
  fun setTextLayers(layers: List<TextLayer>) {
    _textLayers.value = layers
  }

  fun upsertTextLayer(layer: TextLayer) {
    val cur = _textLayers.value
    _textLayers.value = if (cur.any { it.id == layer.id }) {
      cur.map { if (it.id == layer.id) layer else it }
    } else {
      cur + layer
    }
  }

  fun removeTextLayer(layerId: String) {
    _textLayers.value = _textLayers.value.filterNot { it.id == layerId }
  }

  fun spawnTextLayerIn3dScene(context: Context, layer: TextLayer) {
    pushUndoSnapshot()
    val obj = TextStudioEngine.build3dTextSceneObject(context, layer)
    val next = _objects.value.map { it.apply { isSelected = false } } + obj.apply { isSelected = true }
    _objects.value = next
    _selectedObjectId.value = obj.id
    _selectedObjectIds.value = setOf(obj.id)
    bumpViewport()
    showStatus("Added 3D Text '${layer.text.take(14)}' to Scene")
  }

  fun sendTextLayerToVideoEditor(layer: TextLayer) {
    videoEditorEngine.addTextLayerClip(layer)
    showStatus("Added Text Layer '${layer.name}' to Video Timeline")
  }

  // ---- Sticker Studio & 3D/Video Bridge Helpers ----
  fun setStickerLayers(layers: List<StickerLayer>) {
    _stickerLayers.value = layers
  }

  fun upsertStickerLayer(layer: StickerLayer) {
    val cur = _stickerLayers.value
    _stickerLayers.value = if (cur.any { it.id == layer.id }) {
      cur.map { if (it.id == layer.id) layer else it }
    } else {
      cur + layer
    }
  }

  fun removeStickerLayer(layerId: String) {
    _stickerLayers.value = _stickerLayers.value.filterNot { it.id == layerId }
  }

  fun spawnStickerLayerIn3dScene(layer: StickerLayer) {
    pushUndoSnapshot()
    val obj = StickerRepository.build3dStickerSceneObject(layer)
    val next = _objects.value.map { it.apply { isSelected = false } } + obj.apply { isSelected = true }
    _objects.value = next
    _selectedObjectId.value = obj.id
    _selectedObjectIds.value = setOf(obj.id)
    bumpViewport()
    showStatus("Placed 3D Sticker '${layer.name}' in Scene")
  }

  fun sendStickerLayerToVideoEditor(layer: StickerLayer) {
    videoEditorEngine.addStickerLayerClip(layer)
    showStatus("Added Sticker '${layer.name}' to Video Timeline")
  }

  // ---- Scene Lights Manager Helpers ----
  fun addSceneLight(lightType: LightType, name: String? = null) {
    pushUndoSnapshot()
    val count = _objects.value.count { it.type == ObjectType.LIGHT } + 1
    val label = name ?: "${lightType.name.lowercase().replaceFirstChar { it.uppercase() }} Light $count"
    val defaultPos = when (lightType) {
      LightType.SUN -> Vec3(6f, 10f, 5f)
      LightType.SPOT -> Vec3(-3f, 5f, 3f)
      LightType.AREA -> Vec3(0f, 4.5f, 3.5f)
      LightType.AMBIENT -> Vec3(0f, 6f, 0f)
      LightType.POINT -> Vec3(3.5f, 4.5f, 2.5f)
    }
    val lightObj = SceneObject(
      id = nextUniqueId("light"),
      name = label,
      type = ObjectType.LIGHT,
      transform = Transform3D(position = defaultPos),
      light = Light3D(
        type = lightType,
        color = if (lightType == LightType.SUN) Color(0xFFFFF3DC) else Color.White,
        intensity = when (lightType) {
          LightType.AMBIENT -> 0.55f
          LightType.SUN -> 1.35f
          else -> 1.5f
        },
        castShadows = lightType != LightType.AMBIENT
      )
    )
    _objects.value = _objects.value + lightObj
    _selectedObjectId.value = lightObj.id
    bumpViewport()
    showStatus("Added $label")
  }

  fun generateWorldMap(spec: WorldBuildSpec) {
    pushUndoSnapshot("Generate ${spec.biome.label} World")
    val existingNonWorld = _objects.value.filter { !it.id.startsWith("world_") }
    val built = WorldBuilderEngine.buildWorldObjects(spec) { prefix -> nextUniqueId(prefix) }
    _objects.value = existingNonWorld.map { it.copy(isSelected = false) } + built.mapIndexed { idx, obj ->
      obj.copy(isSelected = idx == 0)
    }
    built.firstOrNull()?.let { first ->
      _selectedObjectId.value = first.id
      _selectedObjectIds.value = setOf(first.id)
    }
    _shadingMode.value = ShadingMode.MATERIAL_PREVIEW
    bumpViewport()
    showStatus("Generated ${spec.biome.label} World (${built.size} layers)")
  }

  fun sculptActiveTerrain(mode: TerrainBrushMode, centerX: Float = 0f, centerZ: Float = 0f, radius: Float = 4.0f, strength: Float = 0.85f) {
    val target = _objects.value.firstOrNull { it.id.startsWith("world_terrain") || it.id == _selectedObjectId.value } ?: return
    val mesh = target.mesh ?: return
    pushUndoSnapshot("Sculpt Terrain: ${mode.label}")
    WorldBuilderEngine.applyTerrainBrush(mesh, mode, centerX, centerZ, radius, strength)
    target.invalidateMeshCache()
    _objects.value = _objects.value.toList()
    bumpViewport()
    showStatus("Applied ${mode.label} brush to ${target.name}")
  }

  fun addWorldFeature(kind: String, spec: WorldBuildSpec) {
    pushUndoSnapshot("Add $kind")
    val obj = when (kind) {
      "road" -> SceneObject(
        id = nextUniqueId("world_road"),
        name = spec.roadStyle.label,
        mesh = WorldBuilderEngine.buildRoadRibbon(spec.roadStyle, length = spec.terrainSize * 0.9f),
        material = PbrMaterial("Asphalt Road", Color(0xFF37474F), 0.05f, 0.72f, textureType = TextureType.NOISE, textureScale = 8f, doubleSided = true)
      )
      "water" -> SceneObject(
        id = nextUniqueId("world_water"),
        name = "Water Plane",
        mesh = WorldBuilderEngine.buildWaterBodyMesh(spec.terrainSize, spec.waterLevelY),
        material = PbrMaterial("Ocean Water", Color(0xFF1976D2), 0.08f, 0.06f, alpha = 0.52f, shaderType = ShaderType.WATER, ior = 1.333f, transmission = 0.86f, doubleSided = true)
      )
      "building" -> SceneObject(
        id = nextUniqueId("world_bld"),
        name = spec.buildingStyle.label,
        mesh = WorldBuilderEngine.buildBuildingMesh(spec.buildingStyle),
        transform = Transform3D(position = Vec3(0f, 0f, 0f)),
        material = PbrMaterial("Architectural Facade", Color(0xFF90A4AE), 0.45f, 0.25f)
      )
      else -> SceneObject(
        id = nextUniqueId("world_tree"),
        name = "Tree Cluster",
        mesh = WorldBuilderEngine.buildTreeMesh(isConifer = true, scale = 1.15f),
        material = PbrMaterial("Pine Foliage", Color(0xFF2E7D32), 0f, 0.85f)
      )
    }
    _objects.value = _objects.value + obj
    selectObject(obj)
    bumpViewport()
    showStatus("Added ${obj.name}")
  }

  fun applyStudioLightingPreset(preset: StudioLightingPreset) {
    pushUndoSnapshot()
    val nonLights = _objects.value.filter { it.type != ObjectType.LIGHT }
    val newLights = when (preset) {
      StudioLightingPreset.THREE_POINT -> listOf(
        SceneObject(
          id = nextUniqueId("light"), name = "Key Light (Main)", type = ObjectType.LIGHT,
          transform = Transform3D(position = Vec3(4f, 6f, 5f)),
          light = Light3D(type = LightType.POINT, color = Color(0xFFFFF7E6), intensity = 1.6f, castShadows = true)
        ),
        SceneObject(
          id = nextUniqueId("light"), name = "Fill Light", type = ObjectType.LIGHT,
          transform = Transform3D(position = Vec3(-4f, 4f, 3f)),
          light = Light3D(type = LightType.POINT, color = Color(0xFFD6E4FF), intensity = 0.8f, castShadows = false)
        ),
        SceneObject(
          id = nextUniqueId("light"), name = "Rim / Back Light", type = ObjectType.LIGHT,
          transform = Transform3D(position = Vec3(0f, 7f, -5f)),
          light = Light3D(type = LightType.POINT, color = Color(0xFFFFE0B2), intensity = 1.8f, castShadows = true)
        )
      )
      StudioLightingPreset.REMBRANDT -> listOf(
        SceneObject(
          id = nextUniqueId("light"), name = "Rembrandt Key", type = ObjectType.LIGHT,
          transform = Transform3D(position = Vec3(3.5f, 5.5f, 4.5f)),
          light = Light3D(type = LightType.SPOT, color = Color(0xFFFFFAED), intensity = 2.2f, spotAngle = 50f, castShadows = true)
        ),
        SceneObject(
          id = nextUniqueId("light"), name = "Reflector Fill", type = ObjectType.LIGHT,
          transform = Transform3D(position = Vec3(-4f, 3f, 3f)),
          light = Light3D(type = LightType.POINT, color = Color(0xFFE0F2FE), intensity = 0.4f, castShadows = false)
        )
      )
      StudioLightingPreset.NEON_RIM -> listOf(
        SceneObject(
          id = nextUniqueId("light"), name = "Cyan Rim", type = ObjectType.LIGHT,
          transform = Transform3D(position = Vec3(-4f, 5f, -5f)),
          light = Light3D(type = LightType.POINT, color = Color(0xFF38BDF8), intensity = 2.5f, castShadows = true)
        ),
        SceneObject(
          id = nextUniqueId("light"), name = "Magenta Rim", type = ObjectType.LIGHT,
          transform = Transform3D(position = Vec3(4f, 5f, -5f)),
          light = Light3D(type = LightType.POINT, color = Color(0xFFEC4899), intensity = 2.5f, castShadows = true)
        )
      )
      StudioLightingPreset.GOLDEN_SUNSET -> listOf(
        SceneObject(
          id = nextUniqueId("light"), name = "Golden Sun", type = ObjectType.LIGHT,
          transform = Transform3D(position = Vec3(6f, 8f, 5f)),
          light = Light3D(type = LightType.SUN, color = Color(0xFFFFB074), intensity = 2.0f, castShadows = true)
        ),
        SceneObject(
          id = nextUniqueId("light"), name = "Warm Bounce", type = ObjectType.LIGHT,
          transform = Transform3D(position = Vec3(-3f, 2f, 3f)),
          light = Light3D(type = LightType.POINT, color = Color(0xFFFFEDD5), intensity = 0.6f, castShadows = false)
        )
      )
      StudioLightingPreset.PRODUCT_CYC -> listOf(
        SceneObject(
          id = nextUniqueId("light"), name = "Softbox Left", type = ObjectType.LIGHT,
          transform = Transform3D(position = Vec3(-5f, 6f, 3f)),
          light = Light3D(type = LightType.AREA, color = Color.White, intensity = 1.6f, areaSize = 4f, castShadows = true)
        ),
        SceneObject(
          id = nextUniqueId("light"), name = "Softbox Right", type = ObjectType.LIGHT,
          transform = Transform3D(position = Vec3(5f, 6f, 3f)),
          light = Light3D(type = LightType.AREA, color = Color.White, intensity = 1.6f, areaSize = 4f, castShadows = true)
        ),
        SceneObject(
          id = nextUniqueId("light"), name = "Overhead Diffuser", type = ObjectType.LIGHT,
          transform = Transform3D(position = Vec3(0f, 9f, 0f)),
          light = Light3D(type = LightType.AREA, color = Color(0xFFF8FAFC), intensity = 1.2f, areaSize = 5f, castShadows = true)
        )
      )
      StudioLightingPreset.DRAMATIC_NOIR -> listOf(
        SceneObject(
          id = nextUniqueId("light"), name = "Noir Spotlight", type = ObjectType.LIGHT,
          transform = Transform3D(position = Vec3(-2f, 8f, 3f)),
          light = Light3D(type = LightType.SPOT, color = Color(0xFFFFFBEB), intensity = 3.2f, spotAngle = 28f, castShadows = true, shadowSoftness = 0.1f)
        )
      )
    }

    _objects.value = nonLights + newLights
    val ws = _worldSettings.value
    val updatedWs = when (preset) {
      StudioLightingPreset.THREE_POINT -> ws.copy(hdriPreset = HdriPreset.STUDIO_NEUTRAL, ambientIntensity = 0.35f, worldBrightness = 1.1f)
      StudioLightingPreset.REMBRANDT -> ws.copy(hdriPreset = HdriPreset.STUDIO_NEUTRAL, ambientIntensity = 0.25f, worldBrightness = 1.0f)
      StudioLightingPreset.NEON_RIM -> ws.copy(hdriPreset = HdriPreset.NIGHT_NEON, ambientIntensity = 0.15f, worldBrightness = 0.85f)
      StudioLightingPreset.GOLDEN_SUNSET -> ws.copy(hdriPreset = HdriPreset.SUNSET_GOLDEN, ambientIntensity = 0.3f, worldBrightness = 1.15f)
      StudioLightingPreset.PRODUCT_CYC -> ws.copy(hdriPreset = HdriPreset.STUDIO_NEUTRAL, ambientIntensity = 0.45f, worldBrightness = 1.2f)
      StudioLightingPreset.DRAMATIC_NOIR -> ws.copy(hdriPreset = HdriPreset.NONE, ambientIntensity = 0.05f, worldBrightness = 0.65f)
    }
    _worldSettings.value = updatedWs
    bumpViewport()
    showStatus("Applied Studio Lighting: ${preset.label}")
  }

  fun updateSceneLight(objectId: String, updater: (SceneObject, Light3D) -> SceneObject) {
    val next = _objects.value.map { obj ->
      val l = obj.light
      if (obj.id == objectId && l != null) updater(obj, l) else obj
    }
    _objects.value = next
    bumpViewport()
  }

  fun toggleSceneLightVisibility(objectId: String) {
    val next = _objects.value.map { obj ->
      if (obj.id == objectId) obj.copy(isVisible = !obj.isVisible) else obj
    }
    _objects.value = next
    bumpViewport()
  }

  fun deleteSceneLight(objectId: String) {
    pushUndoSnapshot()
    _objects.value = _objects.value.filterNot { it.id == objectId }
    if (_selectedObjectId.value == objectId) {
      _selectedObjectId.value = _objects.value.firstOrNull()?.id
    }
    bumpViewport()
    showStatus("Removed light")
  }

  fun toggleSelectedSmoothShading() {
    val obj = selectedObject ?: return
    pushUndoSnapshot()
    val updatedMat = obj.material.copy(smoothShading = !obj.material.smoothShading)
    obj.material = updatedMat
    _objects.value = _objects.value.toList()
    bumpViewport()
    showStatus(if (updatedMat.smoothShading) "Smooth Shading ON" else "Flat Shading ON")
  }

  fun recalculateSelectedSmoothNormals() {
    val obj = selectedObject ?: return
    val mesh = obj.mesh ?: return
    pushUndoSnapshot()
    mesh.recalculateNormals()
    obj.material = obj.material.copy(smoothShading = true)
    obj.invalidateMeshCache()
    _objects.value = _objects.value.toList()
    bumpViewport()
    showStatus("Recalculated Smooth Vertex Normals")
  }

  fun rebuildSelectedPrimitiveResolution(rings: Int, segments: Int) {
    val obj = selectedObject ?: return
    val clampedSegs = segments.coerceIn(8, 256)
    val clampedRings = rings.coerceIn(6, 128)
    val nameLower = obj.name.lowercase()
    val newMesh = when {
      "uv sphere" in nameLower || "sphere" == nameLower ->
        Primitives.createUvSphere(1.2f, rings = clampedRings, segments = clampedSegs)
      "cylinder" in nameLower ->
        Primitives.createCylinder(1f, 2.2f, segments = clampedSegs)
      "cone" in nameLower ->
        Primitives.createCone(1.2f, 2.2f, segments = clampedSegs)
      "torus knot" in nameLower ->
        Primitives.createTorusKnot(p = 2, q = 3, segments = clampedSegs.coerceAtLeast(32), tubeSegments = (clampedRings / 2).coerceIn(8, 32))
      "torus" in nameLower ->
        Primitives.createTorus(1.3f, 0.4f, majorSegments = clampedSegs, minorSegments = (clampedSegs / 2).coerceIn(12, 64))
      "capsule" in nameLower ->
        Primitives.createCapsule(0.75f, 1.4f, segments = clampedSegs, rings = (clampedRings / 2).coerceIn(8, 48))
      "hemisphere" in nameLower ->
        Primitives.createHemisphere(1.2f, rings = (clampedRings * 2 / 3).coerceIn(8, 64), segments = clampedSegs)
      "ellipsoid" in nameLower ->
        Primitives.createEllipsoid(1.0f, 1.5f, 1.0f, rings = clampedRings, segments = clampedSegs)
      "circle" in nameLower ->
        Primitives.createCircle(1.5f, segments = clampedSegs)
      "ring" in nameLower ->
        Primitives.createRing(1.4f, 0.7f, segments = clampedSegs)
      "pipe" in nameLower ->
        Primitives.createPipe(1.0f, 0.72f, 2.2f, segments = clampedSegs)
      "icosphere" in nameLower -> {
        val subs = when {
          clampedSegs >= 96 -> 3
          clampedSegs >= 32 -> 2
          else -> 1
        }
        Primitives.createIcosphere(1.2f, subdivisions = subs)
      }
      else -> null
    }
    if (newMesh == null) {
      showStatus("Resolution rebuild applies to curved primitives (Sphere/Cylinder/Cone/Torus/etc.)")
      return
    }
    pushUndoSnapshot()
    obj.mesh = newMesh
    obj.material = obj.material.copy(smoothShading = true)
    obj.invalidateMeshCache()
    _objects.value = _objects.value.toList()
    bumpViewport()
    showStatus("Updated ${obj.name} (${newMesh.vertices.size} verts, ${newMesh.faces.size} faces)")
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

  fun selectObject(obj: SceneObject, multiSelect: Boolean = false) {
    if (multiSelect) {
      val cur = _selectedObjectIds.value.toMutableSet()
      if (cur.contains(obj.id)) {
        cur.remove(obj.id)
        obj.isSelected = false
      } else {
        cur.add(obj.id)
        obj.isSelected = true
      }
      _selectedObjectIds.value = cur
      _selectedObjectId.value = cur.lastOrNull() ?: obj.id
    } else {
      _selectedObjectId.value = obj.id
      _selectedObjectIds.value = setOf(obj.id)
      _objects.value.forEach { it.isSelected = (it.id == obj.id) }
    }
    nodeGraph.syncFromMaterial(obj.material)
    refreshSelectedVehicleState()
    refreshMotionPath()
    bumpViewport()
  }

  fun selectAllObjects() {
    val allIds = _objects.value.map { it.id }.toSet()
    _selectedObjectIds.value = allIds
    _objects.value.forEach { it.isSelected = true }
    bumpViewport()
    showStatus("Selected all objects (${allIds.size})")
  }

  fun deselectAllObjects() {
    _selectedObjectIds.value = emptySet()
    _selectedObjectId.value = null
    _selectedVehicleState.value = null
    _objects.value.forEach { it.isSelected = false }
    bumpViewport()
  }

  fun selectObjectByRay(ray: Ray3D, multiSelect: Boolean = false) {
    var closestDist = Float.MAX_VALUE
    var hitObj: SceneObject? = null

    for (obj in _objects.value) {
      if (!obj.isVisible) continue
      val mesh = obj.getActiveMesh()
      if (mesh != null && mesh.vertices.isNotEmpty() && mesh.faces.isNotEmpty()) {
        val modelMat = obj.transform.toMatrix()
        val invModel = modelMat.inverse()

        val localOrigin = invModel.transformPoint(ray.origin)
        val localFar = invModel.transformPoint(ray.origin + ray.direction * 1000f)
        val localDir = (localFar - localOrigin).normalize()
        val localRay = Ray3D(localOrigin, localDir)

        val (minB, maxB) = mesh.getBounds()
        val pad = Vec3(0.12f, 0.12f, 0.12f)
        val aabbHit = localRay.intersectAabb(minB - pad, maxB + pad)
        if (aabbHit == null) continue

        val vMap = mesh.vertices.associateBy { it.id }
        for (f in mesh.faces) {
          if (f.vertexIndices.size < 3) continue
          val v0 = vMap[f.vertexIndices[0]]?.position ?: continue
          for (i in 1 until f.vertexIndices.size - 1) {
            val v1 = vMap[f.vertexIndices[i]]?.position ?: continue
            val v2 = vMap[f.vertexIndices[i + 1]]?.position ?: continue

            val tLocal = localRay.intersectTriangle(v0, v1, v2)
            if (tLocal != null && tLocal > 0.001f) {
              val worldHit = modelMat.transformPoint(localRay.pointAt(tLocal))
              val worldDist = (worldHit - ray.origin).length()
              if (worldDist < closestDist) {
                closestDist = worldDist
                hitObj = obj
              }
            }
          }
        }
      } else {
        val toCenter = obj.transform.position - ray.origin
        val proj = toCenter.dot(ray.direction)
        if (proj > 0f) {
          val perp = (toCenter - ray.direction * proj).length()
          if (perp < 0.65f && proj < closestDist) {
            closestDist = proj
            hitObj = obj
          }
        }
      }
    }

    if (hitObj != null) {
      selectObject(hitObj, multiSelect)
    }
  }

  fun focusSelectedObject() {
    val obj = selectedObject ?: return
    val mesh = obj.getActiveMesh()
    val (worldCenter, radius) = if (mesh != null && mesh.vertices.isNotEmpty()) {
      val (minB, maxB) = mesh.getBounds()
      val localCenter = (minB + maxB) * 0.5f
      val center = obj.transform.toMatrix().transformPoint(localCenter)
      val maxScale = maxOf(kotlin.math.abs(obj.transform.scale.x), kotlin.math.abs(obj.transform.scale.y), kotlin.math.abs(obj.transform.scale.z))
      val rad = ((maxB - minB).length() * 0.5f * maxScale).coerceAtLeast(1f)
      center to rad
    } else {
      obj.transform.position to 2f
    }
    camera.focusOn(worldCenter, radius)
    syncActiveSceneCameraFromViewport()
    bumpViewport()
  }

  fun toggleVisibility(obj: SceneObject) {
    obj.isVisible = !obj.isVisible
    _objects.value = _objects.value.toList()
    bumpViewport()
  }

  fun deleteObject(obj: SceneObject) {
    pushUndoSnapshot("Delete ${obj.name}")
    poseRestMeshes.remove(obj.id)
    val vehRootId = vehiclePartToRoot.remove(obj.id) ?: obj.id
    if (vehRootId == obj.id) {
      vehicleAssemblies.remove(obj.id)
      vehicleSpecs.remove(obj.id)
      vehicleControlStates.remove(obj.id)?.spotLightId?.let { spotId ->
        // also drop attached headlight spot if root deleted
        val withoutSpot = _objects.value.filter { it.id != spotId && it.id != obj.id }
        _objects.value = withoutSpot
      }
    }
    if (activeClothObjectId == obj.id) {
      activeClothObjectId = null
      _hasActiveCloth.value = false
      clothSimulator.clearCloth()
    }
    if (softBodySolver.targetObjectId == obj.id) {
      softBodySolver.isRunning = false
      softBodySolver.targetObjectId = null
    }
    if (activeOceanObjectId == obj.id || fluidOceanSolver.targetObjectId == obj.id) {
      activeOceanObjectId = null
      fluidOceanSolver.reset()
    }
    if (fluidWaterSimulator.targetObjectId == obj.id) {
      fluidWaterSimulator.targetObjectId = null
      fluidWaterSimulator.reset()
    }
    if (particleSimulator.assignedObjectId == obj.id) {
      particleSimulator.clearAll()
      _particlesSnapshot.value = emptyList()
    }
    if (volumetricFireSmoke.assignedObjectId == obj.id) {
      volumetricFireSmoke.reset()
    }
    if (advancedParticles.assignedObjectId == obj.id) {
      advancedParticles.reset()
    }
    val updated = _objects.value.filter { it.id != obj.id }
    _objects.value = updated
    val nextSet = _selectedObjectIds.value.toMutableSet().apply { remove(obj.id) }
    if (_selectedObjectId.value == obj.id) {
      val next = updated.firstOrNull { it.id in nextSet } ?: updated.firstOrNull()
      _selectedObjectId.value = next?.id
      if (next != null) {
        nextSet.add(next.id)
      }
    }
    _selectedObjectIds.value = nextSet
    updated.forEach { it.isSelected = (it.id in nextSet) }
    refreshSelectedVehicleState()
    publishVfxSnapshot()
    syncSimulationLoop()
    refreshMotionPath()
    bumpViewport()
    showStatus("Deleted ${obj.name}")
  }

  fun duplicateSelectedObject() {
    val obj = selectedObject ?: return
    duplicateObject(obj)
  }

  fun duplicateObject(obj: SceneObject) {
    pushUndoSnapshot("Duplicate ${obj.name}")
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

  fun toggleObjectLock(obj: SceneObject) {
    pushUndoSnapshot(if (obj.isLocked) "Unlock ${obj.name}" else "Lock ${obj.name}")
    obj.isLocked = !obj.isLocked
    _objects.value = _objects.value.toList()
    bumpViewport()
    showStatus("${obj.name} ${if (obj.isLocked) "locked" else "unlocked"}")
  }

  fun renameObject(obj: SceneObject, newName: String) {
    val clean = newName.trim()
    if (clean.isEmpty() || clean == obj.name) return
    pushUndoSnapshot("Rename ${obj.name}")
    obj.name = clean
    _objects.value = _objects.value.toList()
    bumpViewport()
    showStatus("Renamed layer to $clean")
  }

  fun reorderObject(obj: SceneObject, delta: Int) {
    val list = _objects.value.toMutableList()
    val idx = list.indexOfFirst { it.id == obj.id }
    if (idx < 0) return
    val targetIdx = (idx + delta).coerceIn(0, list.lastIndex)
    if (targetIdx == idx) return
    pushUndoSnapshot("Reorder ${obj.name}")
    val item = list.removeAt(idx)
    list.add(targetIdx, item)
    _objects.value = list
    bumpViewport()
  }

  fun groupObjectUnderSelected(obj: SceneObject) {
    val parent = _objects.value.firstOrNull { it.id == _selectedObjectId.value }
    if (parent != null && parent.id != obj.id && parent.parentId != obj.id) {
      pushUndoSnapshot("Group ${obj.name} under ${parent.name}")
      obj.parentId = parent.id
      _objects.value = _objects.value.toList()
      bumpViewport()
      showStatus("Grouped ${obj.name} under ${parent.name}")
      return
    }
    // Fallback: group current object under the first distinct mesh/object in scene
    val fallbackParent = _objects.value.firstOrNull { it.id != obj.id && it.parentId != obj.id } ?: return
    pushUndoSnapshot("Group ${obj.name} under ${fallbackParent.name}")
    obj.parentId = fallbackParent.id
    _objects.value = _objects.value.toList()
    bumpViewport()
    showStatus("Grouped ${obj.name} under ${fallbackParent.name}")
  }

  fun ungroupObject(obj: SceneObject) {
    val hasChildren = _objects.value.any { it.parentId == obj.id }
    if (obj.parentId == null && !hasChildren) return
    pushUndoSnapshot("Ungroup ${obj.name}")
    if (obj.parentId != null) {
      obj.parentId = null
    } else {
      for (child in _objects.value) {
        if (child.parentId == obj.id) child.parentId = null
      }
    }
    _objects.value = _objects.value.toList()
    bumpViewport()
    showStatus("Ungrouped ${obj.name}")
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
    val obj = selectedObject
    if (obj != null) {
      pendingTransformObjectId = obj.id
      pendingTransformBefore = obj.transform.clone()
    } else {
      pendingTransformObjectId = null
      pendingTransformBefore = null
    }
  }

  fun updateTransformLive(pos: Vec3, rot: Vec3, scale: Vec3) {
    val obj = selectedObject ?: return
    if (obj.isLocked) {
      showStatus("${obj.name} is locked")
      return
    }
    val clampedScale = Vec3(
      scale.x.coerceIn(0.05f, 50f),
      scale.y.coerceIn(0.05f, 50f),
      scale.z.coerceIn(0.05f, 50f)
    )
    val deltaPos = Vec3(
      pos.x - obj.transform.position.x,
      pos.y - obj.transform.position.y,
      pos.z - obj.transform.position.z
    )
    val deltaRot = Vec3(
      rot.x - obj.transform.rotation.x,
      rot.y - obj.transform.rotation.y,
      rot.z - obj.transform.rotation.z
    )
    val mulScaleX = if (obj.transform.scale.x != 0f) clampedScale.x / obj.transform.scale.x else 1f
    val mulScaleY = if (obj.transform.scale.y != 0f) clampedScale.y / obj.transform.scale.y else 1f
    val mulScaleZ = if (obj.transform.scale.z != 0f) clampedScale.z / obj.transform.scale.z else 1f

    obj.transform.position = pos
    obj.transform.rotation = rot
    obj.transform.scale = clampedScale

    for (child in _objects.value) {
      if (child.parentId == obj.id) {
        child.transform.position = Vec3(
          child.transform.position.x + deltaPos.x,
          child.transform.position.y + deltaPos.y,
          child.transform.position.z + deltaPos.z
        )
        child.transform.rotation = Vec3(
          child.transform.rotation.x + deltaRot.x,
          child.transform.rotation.y + deltaRot.y,
          child.transform.rotation.z + deltaRot.z
        )
        child.transform.scale = Vec3(
          (child.transform.scale.x * mulScaleX).coerceIn(0.05f, 50f),
          (child.transform.scale.y * mulScaleY).coerceIn(0.05f, 50f),
          (child.transform.scale.z * mulScaleZ).coerceIn(0.05f, 50f)
        )
      }
    }
    bumpViewport()
  }

  fun commitTransformGesture() {
    val objId = pendingTransformObjectId
    val before = pendingTransformBefore
    pendingTransformObjectId = null
    pendingTransformBefore = null
    if (objId != null && before != null) {
      val obj = _objects.value.firstOrNull { it.id == objId }
      if (obj != null && (before.position != obj.transform.position || before.rotation != obj.transform.rotation || before.scale != obj.transform.scale)) {
        val after = obj.transform.clone()
        val cmd = TransformCommand(
          label = "Transform ${obj.name}",
          objectId = objId,
          before = before,
          after = after
        ) { targetId, targetTransform ->
          _objects.value.firstOrNull { it.id == targetId }?.let { target ->
            target.transform = targetTransform.clone()
            _objects.value = _objects.value.toList()
            refreshMotionPath()
            bumpViewport()
          }
        }
        historyManager.pushAlreadyAppliedCommand(cmd)
        updateHistoryButtons()
      }
    }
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
    if (recordUndo) {
      val before = obj.material.clone()
      val after = mat.clone()
      val cmd = MaterialCommand(
        label = "Edit Material (${obj.name})",
        objectId = obj.id,
        before = before,
        after = after
      ) { targetId, targetMat ->
        _objects.value.firstOrNull { it.id == targetId }?.let { target ->
          target.material = targetMat.clone()
          nodeGraph.syncFromMaterial(target.material)
          _objects.value = _objects.value.toList()
          bumpViewport()
        }
      }
      historyManager.pushAlreadyAppliedCommand(cmd)
      updateHistoryButtons()
    }
    obj.material = mat
    nodeGraph.syncFromMaterial(mat)
    _objects.value = _objects.value.toList()
    bumpViewport()
  }

  fun duplicateSelectedMaterial() {
    val obj = selectedObject ?: return
    pushUndoSnapshot()
    obj.material = obj.material.copy(name = "${obj.material.name}_Copy")
    _objects.value = _objects.value.toList()
    bumpViewport()
    showStatus("Duplicated Material: ${obj.material.name}")
  }

  fun resetSelectedMaterial() {
    val obj = selectedObject ?: return
    pushUndoSnapshot()
    obj.material = PbrMaterial(name = "Material.001", baseColor = Color(0xFFC75D4D))
    _objects.value = _objects.value.toList()
    bumpViewport()
    showStatus("Reset Material to Default")
  }

  fun applyCustomTextureFromUri(context: Context, uri: Uri) {
    val obj = selectedObject ?: return
    viewModelScope.launch {
      val maxDim = if (_worldSettings.value.qualityMode == QualityMode.LOW_POLY) 256 else 512
      val res = TextureManager.loadCompressedTexture(context, uri, maxDimension = maxDim)
      res.onSuccess { texId ->
        val assetsDir = ProjectRepository.getProjectAssetsDir(context, _currentProjectName.value)
        withContext(Dispatchers.IO) {
          TextureManager.persistProjectTextures(assetsDir, listOf(texId))
        }
        pushUndoSnapshot("Apply Image Texture")
        val mesh = obj.mesh
        if (mesh != null) {
          if (!mesh.ensureValidUvs(UvUnwrapMethod.BOX)) {
            val (minB, maxB) = mesh.getBounds()
            val size = maxB - minB
            val rangeX = max(size.x, 0.001f)
            val rangeZ = max(size.z, 0.001f)
            for (v in mesh.vertices) {
              if (!v.uv.x.isFinite() || !v.uv.y.isFinite()) {
                val u = ((v.position.x - minB.x) / rangeX).coerceIn(0f, 1f)
                val w = ((v.position.z - minB.z) / rangeZ).coerceIn(0f, 1f)
                v.uv = Vec2(u, w)
              }
            }
            mesh.markDirty()
          }
        }
        obj.material = obj.material.copy(
          textureType = TextureType.CUSTOM_IMAGE,
          customTextureId = texId
        )
        _objects.value = _objects.value.toList()
        _shadingMode.value = ShadingMode.MATERIAL_PREVIEW
        bumpViewport()
        showStatus("Applied Image Texture to ${obj.name}")
      }.onFailure { err ->
        showStatus("Texture error: ${err.message ?: "Unable to load image"}")
      }
    }
  }

  fun applyFloorTextureFromUri(context: Context, uri: Uri) {
    viewModelScope.launch {
      val maxDim = if (_worldSettings.value.qualityMode == QualityMode.LOW_POLY) 512 else 1024
      val res = TextureManager.loadCompressedTexture(context, uri, maxDimension = maxDim)
      res.onSuccess { texId ->
        val assetsDir = ProjectRepository.getProjectAssetsDir(context, _currentProjectName.value)
        withContext(Dispatchers.IO) {
          TextureManager.persistProjectTextures(assetsDir, listOf(texId))
        }
        updateWorldSettings(
          _worldSettings.value.copy(
            showGrid = true,
            gridStyle = GridStyle.CUSTOM_TEXTURE,
            customFloorTextureId = texId
          )
        )
        showStatus("Applied Custom Floor Grid Texture")
      }.onFailure { err ->
        showStatus("Floor texture error: ${err.message ?: "Unable to load image"}")
      }
    }
  }

  fun add3dText(
    text: String,
    depth: Float = 0.35f,
    bevel: Float = 0.04f,
    style: String = "Gold"
  ) {
    pushUndoSnapshot()
    val cleanText = text.ifBlank { "IN3D" }
    val id = nextUniqueId("txt")
    val mesh = Text3dBuilder.create3dText(cleanText, depth = depth, bevel = bevel)
    val mat = when (style) {
      "Gold" -> PbrMaterial("Gold Text", Color(0xFFFFD54F), metallic = 0.95f, roughness = 0.18f, specular = 0.95f)
      "Chrome" -> PbrMaterial("Chrome Text", Color(0xFFECEFF1), metallic = 0.98f, roughness = 0.08f, specular = 0.98f)
      "Neon" -> PbrMaterial("Neon Text", Color(0xFFFF4081), emissionColor = Color(0xFFFF4081), emissionStrength = 2.5f)
      "Glass" -> PbrMaterial("Glass Text", Color(0xFFE0F7FA), alpha = 0.45f, shaderType = ShaderType.GLASS, ior = 1.52f, transmission = 0.85f)
      "Metallic" -> PbrMaterial("Metallic Text", Color(0xFF90A4AE), metallic = 0.85f, roughness = 0.3f)
      else -> PbrMaterial("Text Material", Color(0xFFFF9800), metallic = 0.2f, roughness = 0.4f)
    }
    val newObj = SceneObject(
      id = id,
      name = "Text ($cleanText)",
      type = ObjectType.MESH,
      transform = Transform3D(position = Vec3(0f, 1f, 0f)),
      mesh = mesh,
      material = mat
    )
    _objects.value = _objects.value + newObj
    selectObject(newObj)
    bumpViewport()
    showStatus("Created 3D Text: '$cleanText'")
  }

  fun addCamera(type: CameraType = CameraType.PERSPECTIVE) {
    val id = nextUniqueId("cam")
    val num = _sceneCameras.value.size + 1
    val newCam = SceneCameraItem(
      id = id,
      name = "Camera.$num",
      cameraType = type,
      transform = Transform3D(
        position = camera.getEyePosition(),
        rotation = Vec3(camera.elevationDeg, camera.azimuthDeg, camera.rollDeg)
      ),
      focalLengthMm = camera.focalLengthMm,
      sensorWidthMm = camera.sensorWidthMm,
      fStop = camera.fStop,
      focusDistance = camera.focusDistance,
      nearClip = camera.near,
      farClip = camera.far,
      lensShiftX = camera.lensShiftX,
      lensShiftY = camera.lensShiftY,
      targetPosition = camera.target,
      distance = camera.distance,
      isOrthographic = (type == CameraType.ORTHOGRAPHIC || camera.isOrthographic),
      orthoSize = camera.orthoSize,
      aspectRatio = camera.cameraAspectRatio
    )
    _sceneCameras.value = _sceneCameras.value + newCam
    setActiveCamera(newCam.id)
    showStatus("Added ${newCam.name}")
  }

  fun deleteCamera(id: String) {
    if (_sceneCameras.value.size <= 1) {
      showStatus("Cannot delete the only camera")
      return
    }
    _sceneCameras.value = _sceneCameras.value.filter { it.id != id }
    if (_activeCameraId.value == id) {
      setActiveCamera(_sceneCameras.value.first().id)
    }
    bumpViewport()
  }

  fun duplicateCamera(id: String) {
    val cam = _sceneCameras.value.firstOrNull { it.id == id } ?: return
    val newId = nextUniqueId("cam")
    val copy = cam.clone(newId).copy(isActive = false)
    _sceneCameras.value = _sceneCameras.value + copy
    bumpViewport()
    showStatus("Duplicated ${cam.name}")
  }

  fun renameCamera(id: String, newName: String) {
    val clean = newName.trim()
    if (clean.isEmpty()) return
    _sceneCameras.value = _sceneCameras.value.map {
      if (it.id == id) it.copy(name = clean) else it
    }
    if (camera.activeCameraId == id) {
      camera.activeCameraName = clean
    }
    bumpViewport()
  }

  fun updateSceneCamera(updated: SceneCameraItem) {
    _sceneCameras.value = _sceneCameras.value.map {
      if (it.id == updated.id) updated else it
    }
    if (updated.id == _activeCameraId.value) {
      camera.syncWithSceneCamera(updated, _objects.value)
    }
    bumpViewport()
  }

  fun syncActiveSceneCameraFromViewport() {
    if (!camera.isCameraViewActive && !camera.compositionGuides.lockCameraToView) return
    val curId = _activeCameraId.value
    val active = _sceneCameras.value.firstOrNull { it.id == curId } ?: return
    val updated = active.copy(transform = active.transform.clone())
    camera.updateSceneCameraFromView(updated)
    _sceneCameras.value = _sceneCameras.value.map { if (it.id == curId) updated else it }
  }

  fun getRenderCameraSnapshot(useActiveSceneCamera: Boolean = true): Camera3D {
    if (!useActiveSceneCamera || camera.isCameraViewActive) {
      return camera.cloneCamera()
    }
    val activeCam = _sceneCameras.value.firstOrNull { it.id == _activeCameraId.value }
      ?: return camera.cloneCamera()
    return Camera3D.snapshotFrom(activeCam, _objects.value)
  }

  fun setActiveCamera(id: String) {
    val cam = _sceneCameras.value.firstOrNull { it.id == id } ?: return
    _sceneCameras.value = _sceneCameras.value.map { it.copy(isActive = (it.id == id)) }
    _activeCameraId.value = id
    camera.syncWithSceneCamera(cam, _objects.value)
    bumpViewport()
    showStatus("Active Camera: ${cam.name}")
  }

  fun toggleCameraView() {
    camera.isCameraViewActive = !camera.isCameraViewActive
    val cam = _sceneCameras.value.firstOrNull { it.id == _activeCameraId.value }
    if (cam != null && camera.isCameraViewActive) {
      camera.syncWithSceneCamera(cam, _objects.value)
    }
    bumpViewport()
    showStatus(if (camera.isCameraViewActive) "Camera View Active [0]" else "Free View")
  }

  fun applyCameraShotPreset(preset: CameraShotPreset) {
    val targetPt = selectedObject?.transform?.position ?: camera.target
    camera.applyShotPreset(preset, targetPt)
    val cam = _sceneCameras.value.firstOrNull { it.id == _activeCameraId.value }
    if (cam != null) {
      val updated = cam.copy(transform = cam.transform.clone())
      camera.updateSceneCameraFromView(updated)
      _sceneCameras.value = _sceneCameras.value.map { if (it.id == updated.id) updated else it }
    }
    bumpViewport()
    showStatus("Applied Shot: ${preset.label}")
  }

  fun setCameraLensPreset(lens: LensPreset) {
    camera.applyLensPreset(lens)
    val cam = _sceneCameras.value.firstOrNull { it.id == _activeCameraId.value }
    if (cam != null) {
      _sceneCameras.value = _sceneCameras.value.map {
        if (it.id == cam.id) it.copy(focalLengthMm = lens.focalLengthMm, aspectRatio = camera.cameraAspectRatio) else it
      }
    }
    bumpViewport()
    showStatus("Lens: ${lens.label}")
  }

  fun setCameraAspectRatio(ratio: CameraAspectRatio) {
    camera.cameraAspectRatio = ratio
    val cam = _sceneCameras.value.firstOrNull { it.id == _activeCameraId.value }
    if (cam != null) {
      _sceneCameras.value = _sceneCameras.value.map { if (it.id == cam.id) it.copy(aspectRatio = ratio) else it }
    }
    bumpViewport()
  }

  fun setCameraLockToView(locked: Boolean) {
    val updated = camera.compositionGuides.copy(lockCameraToView = locked)
    camera.compositionGuides = updated
    val cam = _sceneCameras.value.firstOrNull { it.id == _activeCameraId.value }
    if (cam != null) {
      _sceneCameras.value = _sceneCameras.value.map { if (it.id == cam.id) it.copy(compositionGuides = updated) else it }
    }
    bumpViewport()
    showStatus(if (locked) "Camera Locked to View: ON" else "Camera Locked to View: OFF")
  }

  fun setCompositionGuides(guides: CompositionGuides) {
    camera.compositionGuides = guides
    val cam = _sceneCameras.value.firstOrNull { it.id == _activeCameraId.value }
    if (cam != null) {
      _sceneCameras.value = _sceneCameras.value.map { if (it.id == cam.id) it.copy(compositionGuides = guides) else it }
    }
    bumpViewport()
  }

  fun toggleCameraShake(enabled: Boolean) {
    camera.cameraShakeEnabled = enabled
    val cam = _sceneCameras.value.firstOrNull { it.id == _activeCameraId.value }
    if (cam != null) {
      _sceneCameras.value = _sceneCameras.value.map { if (it.id == cam.id) it.copy(cameraShakeEnabled = enabled) else it }
    }
    bumpViewport()
    showStatus(if (enabled) "Handheld Camera Shake: ON" else "Camera Shake: OFF")
  }

  fun toggleFurOnSelected(enabled: Boolean) {
    val obj = selectedObject ?: return
    val mesh = obj.getActiveMesh() ?: return
    furEngine.config.enabled = enabled
    _furConfig.value = furEngine.config.copy(enabled = enabled)
    if (enabled) {
      furEngine.generateFromMesh(mesh)
      showStatus("Generated Fur (${furEngine.strands.size} fibers) on ${obj.name}")
    } else {
      furEngine.strands.clear()
      showStatus("Removed Fur from ${obj.name}")
    }
    bumpViewport()
  }

  fun applyFurPreset(preset: FurPreset) {
    val obj = selectedObject
    val mesh = obj?.getActiveMesh()
    furEngine.applyPreset(preset)
    furEngine.config.enabled = true
    _furConfig.value = furEngine.config.copy(enabled = true, preset = preset)
    if (mesh != null) {
      furEngine.generateFromMesh(mesh)
    }
    bumpViewport()
    showStatus("Applied Fur Preset: ${preset.label}")
  }

  fun groomFurAt(pos: Vec3) {
    if (!_isFurGroomingActive.value) return
    furEngine.groomAt(pos, _activeGroomTool.value, _groomBrushRadius.value)
    bumpViewport()
  }

  fun setGroomTool(tool: GroomTool) {
    _activeGroomTool.value = tool
    _isFurGroomingActive.value = true
  }

  fun addPrimitive(type: String) {
    pushUndoSnapshot()
    val nextId = nextUniqueId("obj")
    val ws = _worldSettings.value
    val isLowPoly = ws.qualityMode == QualityMode.LOW_POLY
    val segs = if (isLowPoly) 12 else ws.defaultPrimitiveSegments.coerceIn(16, 256)
    val rings = if (isLowPoly) 8 else ws.defaultSphereRings.coerceIn(12, 128)
    val newObj = when (type) {
      "cube" -> SceneObject(
        nextId,
        "Cube",
        ObjectType.MESH,
        mesh = Primitives.createCube(2f),
        material = PbrMaterial(
          name = "Matte Clay Material",
          baseColor = Color(0xFFF2F2F2),
          metallic = 0f,
          roughness = 0.72f,
          specular = 0.25f,
          smoothShading = false,
          matcap = MatCapPreset.STUDIO_GRAY
        )
      )
      "sphere" -> SceneObject(
        nextId, "UV Sphere", ObjectType.MESH,
        mesh = Primitives.createUvSphere(1.2f, rings = rings, segments = segs)
      )
      "cylinder" -> SceneObject(
        nextId, "Cylinder", ObjectType.MESH,
        mesh = Primitives.createCylinder(1f, 2.2f, segments = segs)
      )
      "cone" -> SceneObject(
        nextId, "Cone", ObjectType.MESH,
        mesh = Primitives.createCone(1.2f, 2.2f, segments = segs)
      )
      "torus" -> SceneObject(
        nextId, "Torus", ObjectType.MESH,
        mesh = Primitives.createTorus(1.3f, 0.4f, majorSegments = segs, minorSegments = (segs / 2).coerceIn(12, 48))
      )
      "suzanne" -> SceneObject(
        nextId, "Suzanne", ObjectType.MESH,
        mesh = Primitives.createSuzanne(),
        material = PbrMaterial(baseColor = Color(0xFFC75D4D))
      )
      "robot" -> SceneObject(nextId, "Robot", ObjectType.MESH, mesh = Primitives.createRobot())
      "plane" -> SceneObject(
        nextId, "Plane", ObjectType.MESH,
        mesh = Primitives.createPlane(4f),
        material = PbrMaterial(doubleSided = true)
      )
      "circle" -> SceneObject(
        nextId, "Circle", ObjectType.MESH,
        mesh = Primitives.createCircle(1.5f, segments = segs),
        material = PbrMaterial(doubleSided = true)
      )
      "icosphere" -> SceneObject(nextId, "Icosphere", ObjectType.MESH, mesh = Primitives.createIcosphere(1.2f, subdivisions = if (isLowPoly) 1 else 2))
      "capsule" -> SceneObject(nextId, "Capsule", ObjectType.MESH, mesh = Primitives.createCapsule(0.75f, 1.4f, segments = segs, rings = (rings / 2).coerceIn(8, 32)))
      "hemisphere" -> SceneObject(nextId, "Hemisphere", ObjectType.MESH, mesh = Primitives.createHemisphere(1.2f, rings = (rings * 2 / 3).coerceIn(8, 48), segments = segs))
      "ellipsoid" -> SceneObject(nextId, "Ellipsoid", ObjectType.MESH, mesh = Primitives.createEllipsoid(1.0f, 1.5f, 1.0f, rings = rings, segments = segs))
      "torus_knot" -> SceneObject(nextId, "Torus Knot", ObjectType.MESH, mesh = Primitives.createTorusKnot(segments = segs.coerceAtLeast(64), tubeSegments = 16))
      "pyramid" -> SceneObject(nextId, "Pyramid", ObjectType.MESH, mesh = Primitives.createPyramid(2.0f, 2.0f))
      "tetrahedron" -> SceneObject(nextId, "Tetrahedron", ObjectType.MESH, mesh = Primitives.createTetrahedron(1.8f))
      "octahedron" -> SceneObject(nextId, "Octahedron", ObjectType.MESH, mesh = Primitives.createOctahedron(1.8f))
      "dodecahedron" -> SceneObject(nextId, "Dodecahedron", ObjectType.MESH, mesh = Primitives.createDodecahedron(1.3f))
      "icosahedron" -> SceneObject(nextId, "Icosahedron", ObjectType.MESH, mesh = Primitives.createIcosahedron(1.3f))
      "prism_tri" -> SceneObject(nextId, "Triangular Prism", ObjectType.MESH, mesh = Primitives.createPrism(3, 1.1f, 2.0f))
      "prism_hex" -> SceneObject(nextId, "Hexagonal Prism", ObjectType.MESH, mesh = Primitives.createPrism(6, 1.1f, 2.0f))
      "prism_oct" -> SceneObject(nextId, "Octagonal Prism", ObjectType.MESH, mesh = Primitives.createPrism(8, 1.1f, 2.0f))
      "wedge" -> SceneObject(nextId, "Wedge", ObjectType.MESH, mesh = Primitives.createWedge())
      "ring" -> SceneObject(
        nextId, "Ring", ObjectType.MESH,
        mesh = Primitives.createRing(segments = segs),
        material = PbrMaterial(doubleSided = true)
      )
      "pipe" -> SceneObject(
        nextId, "Hollow Pipe", ObjectType.MESH,
        mesh = Primitives.createPipe(segments = segs),
        material = PbrMaterial(doubleSided = true)
      )
      "diamond" -> SceneObject(nextId, "Diamond Crystal", ObjectType.MESH, mesh = Primitives.createDiamond())
      "gear" -> SceneObject(nextId, "Mechanical Gear", ObjectType.MESH, mesh = Primitives.createGear())
      "spring" -> SceneObject(nextId, "Spring Coil", ObjectType.MESH, mesh = Primitives.createSpring(segments = segs.coerceAtLeast(64)))
      "spiral" -> SceneObject(nextId, "Helix Spiral", ObjectType.MESH, mesh = Primitives.createSpiral(segments = segs.coerceAtLeast(64)))
      "mobius" -> SceneObject(
        nextId, "Mobius Strip", ObjectType.MESH,
        mesh = Primitives.createMobiusStrip(),
        material = PbrMaterial(doubleSided = true)
      )
      "teapot" -> SceneObject(nextId, "Utah Teapot", ObjectType.MESH, mesh = Primitives.createUtahTeapot())
      "rounded_cube" -> SceneObject(nextId, "Rounded Cube", ObjectType.MESH, mesh = Primitives.createRoundedCube())
      "wall" -> SceneObject(nextId, "Wall", ObjectType.MESH, mesh = Primitives.createWall())
      "door" -> SceneObject(nextId, "Door Frame", ObjectType.MESH, mesh = Primitives.createDoorFrame())
      "window" -> SceneObject(nextId, "Window Frame", ObjectType.MESH, mesh = Primitives.createWindowFrame())
      "arch" -> SceneObject(nextId, "Arch", ObjectType.MESH, mesh = Primitives.createArch())
      "column" -> SceneObject(nextId, "Column", ObjectType.MESH, mesh = Primitives.createColumn())
      "stairs" -> SceneObject(nextId, "Stairs", ObjectType.MESH, mesh = Primitives.createStairs())
      "spiral_stairs" -> SceneObject(nextId, "Spiral Stairs", ObjectType.MESH, mesh = Primitives.createSpiralStairs())
      "bolt" -> SceneObject(nextId, "Bolt", ObjectType.MESH, mesh = Primitives.createBolt())
      "nut" -> SceneObject(nextId, "Nut", ObjectType.MESH, mesh = Primitives.createNut())
      "piston" -> SceneObject(nextId, "Piston", ObjectType.MESH, mesh = Primitives.createPiston())
      "bearing" -> SceneObject(nextId, "Bearing", ObjectType.MESH, mesh = Primitives.createBearing())
      "turbine" -> SceneObject(nextId, "Turbine Blade", ObjectType.MESH, mesh = Primitives.createTurbineBlade())
      "pipe_elbow" -> SceneObject(
        nextId, "Pipe Elbow", ObjectType.MESH,
        mesh = Primitives.createPipeElbow(),
        material = PbrMaterial(doubleSided = true)
      )
      "dome" -> SceneObject(nextId, "Geodesic Dome", ObjectType.MESH, mesh = Primitives.createGeodesicDome())
      "superellipsoid" -> SceneObject(nextId, "Superellipsoid", ObjectType.MESH, mesh = Primitives.createSuperellipsoid())
      "vase" -> SceneObject(
        nextId, "Vase", ObjectType.MESH,
        mesh = Primitives.createVase(),
        material = PbrMaterial(doubleSided = true)
      )
      "bottle" -> SceneObject(nextId, "Bottle", ObjectType.MESH, mesh = Primitives.createBottle())
      "barrel" -> SceneObject(nextId, "Barrel", ObjectType.MESH, mesh = Primitives.createBarrel())
      "crystal" -> SceneObject(nextId, "Rock Crystal", ObjectType.MESH, mesh = Primitives.createRockCrystal())
      "cloth" -> {
        clothSimulator.reset()
        val clothObj = SceneObject(
          nextId, "Cloth_Banner", ObjectType.MESH,
          mesh = clothSimulator.buildClothMesh(),
          material = PbrMaterial("Woven Silk", Color(0xFF42A5F5), metallic = 0.05f, roughness = 0.72f, doubleSided = true)
        )
        activeClothObjectId = clothObj.id
        _hasActiveCloth.value = true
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
      "camera" -> {
        val camMesh = Primitives.createCone(0.8f, 1.4f, 4)
        SceneObject(
          nextId, "Scene Camera", ObjectType.CAMERA,
          mesh = camMesh,
          transform = Transform3D(position = Vec3(0f, 2.5f, 5.0f), rotation = Vec3(-15f, 0f, 0f))
        )
      }
      "character" -> {
        createCharacter(
          bodyType = CharacterBodyType.DEFAULT_HUMAN,
          heightScale = 1.0f,
          shoulderWidth = 1.0f,
          limbThickness = 1.0f,
          materialPreset = "Skin Warm",
          withExpressionKeys = true,
          withHumanoidRig = false,
          withWalkCycle = false
        )
        return
      }
      else -> return
    }
    _objects.value = _objects.value + newObj
    selectObject(newObj)
    showStatus("Added ${newObj.name}")
  }

  fun spawnCoreMesh(coreMesh: Mesh) {
    pushUndoSnapshot()
    geometryStorage.store(coreMesh)
    val obj = SceneObject(
      id = nextUniqueId("geo"),
      name = coreMesh.name,
      type = ObjectType.MESH,
      transform = coreMesh.transform.clone(),
      mesh = coreMesh.toMesh3D()
    )
    _objects.value = _objects.value + obj
    selectObject(obj)
    bumpViewport()
    showStatus("Spawned ${coreMesh.name} (${coreMesh.vertexCount} verts, ${coreMesh.triangleCount} tris)")
  }

  fun updateBodyPhysics(objectId: String, mass: Float, friction: Float, restitution: Float) {
    val body = multiRigidBodyWorld.bodies[objectId]
    if (body != null) {
      body.mass = mass.coerceIn(0.1f, 200f)
      body.friction = friction.coerceIn(0.0f, 1.0f)
      body.restitution = restitution.coerceIn(0.0f, 1.0f)
      showStatus("Updated physics for $objectId (Mass: ${"%.1f".format(body.mass)}kg)")
      bumpViewport()
    }
  }

  fun spawnCharacterFromPreset(
    preset: CharacterPresetInfo,
    heightScale: Float = 1.0f,
    shoulderWidth: Float = 1.0f,
    limbThickness: Float = 1.0f,
    materialPreset: String = preset.materialPreset,
    withRig: Boolean = false,
    withShapeKeys: Boolean = true,
    withWalkCycle: Boolean = false,
    clothingStyle: ClothingStyle = ClothingStyle.CASUAL_TUNIC,
    hairStyle: HairStylePreset = HairStylePreset.SHORT,
    initialExpression: FacialExpression = FacialExpression.NEUTRAL,
    proportions: CharacterProportionParams = CharacterProportionParams()
  ) {
    createCharacter(
      bodyType = preset.bodyType,
      heightScale = heightScale,
      shoulderWidth = shoulderWidth,
      limbThickness = limbThickness,
      materialPreset = materialPreset,
      withExpressionKeys = withShapeKeys,
      withHumanoidRig = withRig,
      withWalkCycle = withWalkCycle,
      clothingStyle = clothingStyle,
      hairStyle = hairStyle,
      initialExpression = initialExpression,
      proportions = proportions
    )
  }

  // === CHARACTER STUDIO, CLOTHING, HAIR & REALISTIC OBJECTS ===

  fun createCharacter(
    bodyType: CharacterBodyType,
    heightScale: Float,
    shoulderWidth: Float,
    limbThickness: Float,
    materialPreset: String,
    withExpressionKeys: Boolean,
    withHumanoidRig: Boolean,
    withWalkCycle: Boolean,
    clothingStyle: ClothingStyle = ClothingStyle.CASUAL_TUNIC,
    hairStyle: HairStylePreset = HairStylePreset.SHORT,
    initialExpression: FacialExpression = FacialExpression.NEUTRAL,
    proportions: CharacterProportionParams = CharacterProportionParams()
  ) {
    pushUndoSnapshot("Create ${bodyType.label}")
    val mesh = CharacterStudio.buildProceduralCharacter(
      bodyType = bodyType,
      heightScale = heightScale,
      shoulderWidth = shoulderWidth,
      limbThickness = limbThickness,
      clothingStyle = clothingStyle,
      hairStyle = hairStyle,
      proportions = proportions
    )
    val obj = SceneObject(
      id = nextUniqueId("char"),
      name = if (materialPreset == "White Clay") "${bodyType.label} (White Clay)" else bodyType.label,
      type = ObjectType.MESH,
      mesh = mesh,
      material = CharacterStudio.skinPresetMaterial(materialPreset)
    )
    if (withExpressionKeys) {
      obj.shapeKeys.addAll(CharacterStudio.createStandardFacialShapeKeys(mesh))
      if (initialExpression != FacialExpression.NEUTRAL) {
        facialAnimator.activeExpression = initialExpression
        val exprKey = initialExpression.name.lowercase()
        obj.shapeKeys.firstOrNull { it.name.lowercase().contains(exprKey.take(4)) }?.weight = 0.85f
      }
    }
    _objects.value = _objects.value + obj
    selectObject(obj)
    if (withHumanoidRig) {
      val preset = when (bodyType) {
        CharacterBodyType.QUADRUPED -> RigPreset.QUADRUPED
        CharacterBodyType.CREATURE -> RigPreset.CREATURE
        else -> RigPreset.FULL_HUMANOID
      }
      val rig = Armature.createByPreset(preset)
      rig.fitToMesh(mesh)
      rig.computeAutomaticWeights(mesh)
      rig.setTargetObjects(listOf(obj.id))
      poseRestMeshes[obj.id] = mesh.clone()
      _armature.value = rig
      _selectedBoneId.value = rig.bones.firstOrNull()?.id
    }
    if (withWalkCycle && _armature.value != null) {
      CharacterMotionLibrary.bakeActionToTimeline(
        action = CharacterAction.WALK,
        obj = obj,
        armature = _armature.value!!,
        timeline = timeline,
        walkCfg = _walkCycleConfig.value,
        moveRootForward = true
      )
      refreshMotionPath()
    } else if (withWalkCycle) {
      CharacterStudio.generateWalkCycleKeyframes(obj, timeline)
      refreshMotionPath()
    }
    _shadingMode.value = ShadingMode.MATERIAL_PREVIEW
    bumpViewport()
    showStatus("Created ${obj.name} (${mesh.faces.size} faces)")
  }

  fun spawnClothingItem(
    spec: ClothingAssetSpec,
    customColor: Color? = null,
    fabric: FabricMaterialPreset = spec.defaultFabric,
    attachToSelected: Boolean = true
  ) {
    val targetChar = if (attachToSelected) selectedObject else null
    pushUndoSnapshot("Add Clothing ${spec.name}")
    val garmentObj = ClothingLibrary.buildClothingObject(
      spec = spec,
      customColor = customColor,
      fabric = fabric,
      targetCharacter = targetChar,
      idGen = { prefix -> nextUniqueId(prefix) }
    )
    val aligned = if (targetChar != null) {
      garmentObj.copy(
        transform = targetChar.transform.clone()
      )
    } else garmentObj
    val rig = _armature.value
    if (rig != null && targetChar != null && aligned.mesh != null) {
      val srcMesh = poseRestMeshes[targetChar.id] ?: targetChar.mesh
      if (srcMesh != null) {
        rig.transferWeights(srcMesh, aligned.mesh!!)
      } else {
        rig.computeAutomaticWeights(aligned.mesh!!)
      }
      poseRestMeshes[aligned.id] = aligned.mesh!!.clone()
      rig.addTargetObjectId(aligned.id)
    }
    _objects.value = _objects.value + aligned
    selectObject(aligned)
    _shadingMode.value = ShadingMode.MATERIAL_PREVIEW
    bumpViewport()
    showStatus(
      if (targetChar != null) "Fitted & attached ${spec.name} to ${targetChar.name}"
      else "Added ${spec.name} to viewport"
    )
  }

  fun spawnHairItem(
    spec: HairAssetSpec,
    hairColor: Color? = null,
    roughness: Float = 0.44f,
    attachToSelected: Boolean = true
  ) {
    val targetChar = if (attachToSelected) selectedObject else null
    pushUndoSnapshot("Add Hair ${spec.name}")
    val hairObj = HairLibrary.buildHairObject(
      spec = spec,
      hairColor = hairColor,
      roughness = roughness,
      targetCharacter = targetChar,
      idGen = { prefix -> nextUniqueId(prefix) }
    )
    val aligned = if (targetChar != null) {
      hairObj.copy(
        transform = targetChar.transform.clone()
      )
    } else hairObj
    val rig = _armature.value
    if (rig != null && targetChar != null && aligned.mesh != null) {
      val srcMesh = poseRestMeshes[targetChar.id] ?: targetChar.mesh
      if (srcMesh != null) {
        rig.transferWeights(srcMesh, aligned.mesh!!)
      } else {
        rig.computeAutomaticWeights(aligned.mesh!!)
      }
      poseRestMeshes[aligned.id] = aligned.mesh!!.clone()
      rig.addTargetObjectId(aligned.id)
    }
    _objects.value = _objects.value + aligned
    selectObject(aligned)
    _shadingMode.value = ShadingMode.MATERIAL_PREVIEW
    bumpViewport()
    showStatus(
      if (targetChar != null) "Fitted ${spec.name} onto ${targetChar.name}"
      else "Added ${spec.name} to viewport"
    )
  }

  fun spawnRealisticObject(spec: RealisticObjectSpec) {
    pushUndoSnapshot("Add ${spec.name}")
    val assembly = RealisticObjectLibrary.spawnRealisticObjectAssembly(spec) { prefix -> nextUniqueId(prefix) }
    val updated = _objects.value.map { it.copy(isSelected = false) } + assembly.allObjects.map { obj ->
      obj.copy(isSelected = true)
    }
    _objects.value = updated
    _selectedObjectIds.value = assembly.allObjects.map { it.id }.toSet()
    _selectedObjectId.value = assembly.rootObj.id
    assembly.defaultPath?.let { path ->
      if (_motionPaths.value.none { it.id == path.id }) _motionPaths.value = _motionPaths.value + path
    }
    assembly.behaviorConfig?.let { cfg ->
      _behaviorConfigs.value = _behaviorConfigs.value + cfg
    }
    _isBehaviorLivePlaying.value = false
    assembly.armature?.let { rig ->
      rig.setTargetObjects(assembly.allObjects.map { it.id })
      assembly.allObjects.forEach { part ->
        part.mesh?.let { poseRestMeshes[part.id] = it.clone() }
      }
      _armature.value = rig
      _selectedBoneId.value = rig.bones.firstOrNull()?.id
    }
    refreshMotionPath()
    syncSimulationLoop()
    _shadingMode.value = ShadingMode.MATERIAL_PREVIEW
    bumpViewport()
    showStatus("Added ${spec.name} (${assembly.allObjects.size} part${if (assembly.allObjects.size == 1) "" else "s"})")
  }

  fun spawnVehicle(spec: VehicleBuildSpec) {
    pushUndoSnapshot("Add ${spec.type.label}")
    val assembly = VehicleStudioEngine.buildVehicleAssembly(spec) { prefix -> nextUniqueId(prefix) }
    val spotId = if (spec.headlightsOn) nextUniqueId("veh_spot") else null
    val initialSpotLight = if (spec.headlightsOn && spotId != null) {
      createVehicleHeadlightSpot(spotId, assembly.rootObj, spec)
    } else null

    val spawnedObjs = assembly.allObjects.map { it.copy(isSelected = true) } + listOfNotNull(initialSpotLight)
    val updated = _objects.value.map { it.copy(isSelected = false) } + spawnedObjs
    _objects.value = updated

    val liveRoot = updated.first { it.id == assembly.rootObj.id }
    val liveAssembly = VehicleAssembly(
      rootObj = liveRoot,
      wheelRefs = assembly.wheelRefs.map { w -> w.copy(obj = updated.first { it.id == w.obj.id }) },
      rotorRefs = assembly.rotorRefs.map { r -> r.copy(obj = updated.first { it.id == r.obj.id }) },
      attachableSubObjects = assembly.attachableSubObjects.map { p -> updated.first { it.id == p.id } },
      allObjects = assembly.allObjects.map { a -> updated.first { it.id == a.id } }
    )
    vehicleAssemblies[liveRoot.id] = liveAssembly
    liveAssembly.allObjects.forEach { vehiclePartToRoot[it.id] = liveRoot.id }
    spotId?.let { vehiclePartToRoot[it] = liveRoot.id }
    vehicleSpecs[liveRoot.id] = spec
    vehicleControlStates[liveRoot.id] = VehicleControlState(
      rootObjectId = liveRoot.id,
      label = spec.type.label,
      type = spec.type,
      altitude = liveRoot.transform.position.y,
      headlightsOn = spec.headlightsOn,
      spotLightId = spotId,
      hasBakedPath = spec.animatePath
    )

    val ids = assembly.allObjects.map { it.id }.toSet()
    _selectedObjectIds.value = ids
    _selectedObjectId.value = liveRoot.id
    if (spec.animatePath) {
      VehicleStudioEngine.bakeVehicleAnimation(liveAssembly, spec, timeline, startFrame = 1, endFrame = timeline.endFrame.coerceAtLeast(120))
      timeline.currentFrame = 1
      timeline.applyToScene(_objects.value, camera, _armature.value)
      refreshMotionPath()
    }
    // Never auto-drive or auto-fly on spawn — wait for explicit user Play or manual controls
    timeline.isPlaying = false
    _isBehaviorLivePlaying.value = false
    refreshSelectedVehicleState()
    syncSimulationLoop()
    _shadingMode.value = ShadingMode.MATERIAL_PREVIEW
    bumpViewport()
    showStatus("${spec.type.label} parked & ready (${assembly.allObjects.size} parts)")
  }

  private fun createVehicleHeadlightSpot(spotId: String, chassis: SceneObject, spec: VehicleBuildSpec): SceneObject {
    val rotMat = Transform3D(rotation = chassis.transform.rotation).toMatrix()
    val noseOffset = Vec3(0f, 0.58f * spec.scale, -1.65f * spec.scale)
    val worldPos = chassis.transform.position + rotMat.transformVector(noseOffset)
    val spotRot = Vec3(10f, chassis.transform.rotation.y + 180f, 0f)
    return SceneObject(
      id = spotId,
      name = "${spec.type.label} Headlight Beam",
      type = ObjectType.LIGHT,
      transform = Transform3D(position = worldPos, rotation = spotRot),
      light = Light3D(
        type = LightType.SPOT,
        color = Color(0xFFFFF8E1),
        intensity = 3.8f,
        range = 34f,
        spotAngle = 54f,
        castShadows = false
      ),
      isVisible = spec.headlightsOn
    )
  }

  private fun resolveSelectedVehicleRootId(): String? {
    val selId = _selectedObjectId.value ?: return null
    return vehiclePartToRoot[selId] ?: if (vehicleAssemblies.containsKey(selId)) selId else null
  }

  private fun refreshSelectedVehicleState() {
    val rootId = resolveSelectedVehicleRootId()
    _selectedVehicleState.value = rootId?.let { vehicleControlStates[it] }
  }

  fun driveSelectedVehicle(
    throttleInput: Float,
    steerInput: Float,
    liftInput: Float = 0f,
    brake: Boolean = false,
    stuntJump: Boolean = false,
    dt: Float = 0.05f
  ) {
    val rootId = resolveSelectedVehicleRootId() ?: return
    val asm = vehicleAssemblies[rootId] ?: return
    val spec = vehicleSpecs[rootId] ?: VehicleBuildSpec(type = VehicleType.SPORTS_CAR)
    val prev = vehicleControlStates[rootId] ?: VehicleControlState(rootId, spec.type.label, spec.type)
    val safeDt = dt.coerceIn(0.01f, 0.2f)

    val maxSpeed = when (spec.type) {
      VehicleType.SPORTS_CAR -> 18f
      VehicleType.MOTORCYCLE -> 16f
      VehicleType.AIRPLANE -> 22f
      VehicleType.HELICOPTER -> 14f
      VehicleType.TRUCK, VehicleType.BUS -> 10f
      else -> 13f
    }

    var nextSpeed = if (brake) {
      0f
    } else if (kotlin.math.abs(throttleInput) > 0.05f) {
      (prev.speedMps + throttleInput.coerceIn(-1f, 1f) * maxSpeed * 0.45f).coerceIn(-maxSpeed * 0.55f, maxSpeed)
    } else {
      prev.speedMps * 0.85f
    }

    val targetSteer = steerInput.coerceIn(-1f, 1f) * 28f
    val dist = nextSpeed * safeDt
    val root = _objects.value.firstOrNull { it.id == rootId } ?: asm.rootObj

    // Update heading yaw cleanly based on steering & forward/reverse velocity (or direct hover turn for Helicopter)
    val yawStep = if (spec.type == VehicleType.HELICOPTER) {
      -steerInput * 4.5f
    } else if (kotlin.math.abs(nextSpeed) > 0.05f) {
      -steerInput * (nextSpeed / maxSpeed.coerceAtLeast(1f)) * 5.2f
    } else {
      -steerInput * 2.2f
    }
    val nextYaw = (root.transform.rotation.y + yawStep) % 360f
    val yawRad = (nextYaw * kotlin.math.PI / 180.0).toFloat()
    val fwdX = -kotlin.math.sin(yawRad)
    val fwdZ = -kotlin.math.cos(yawRad)

    var nextY = root.transform.position.y
    if (spec.type == VehicleType.HELICOPTER || spec.type == VehicleType.AIRPLANE) {
      nextY = (nextY + liftInput * 0.45f).coerceIn(0f, 18f)
    }
    if (stuntJump) {
      nextY = (nextY + 0.85f).coerceAtMost(12f)
      nextSpeed = (nextSpeed + 4.5f).coerceAtMost(maxSpeed * 1.25f)
    } else if (spec.type !in setOf(VehicleType.HELICOPTER, VehicleType.AIRPLANE) && nextY > 0.01f) {
      nextY = (nextY - 0.35f).coerceAtLeast(0f)
    }

    val rollBank = if (spec.type in setOf(VehicleType.MOTORCYCLE, VehicleType.AIRPLANE, VehicleType.HELICOPTER)) {
      (-steerInput * 12f).coerceIn(-25f, 25f)
    } else 0f
    val stuntPitch = if (stuntJump) 14f else if (spec.type == VehicleType.HELICOPTER && kotlin.math.abs(throttleInput) > 0.1f) -throttleInput * 8f else 0f

    val nextPos = Vec3(
      root.transform.position.x + fwdX * dist,
      nextY,
      root.transform.position.z + fwdZ * dist
    )
    val nextRot = Vec3(stuntPitch, nextYaw, rollBank)
    root.transform.position = nextPos
    root.transform.rotation = nextRot

    val rotMat = root.transform.toMatrix()
    val wheelSpinDelta = -(dist / 0.35f) * (180f / kotlin.math.PI.toFloat())
    val nextWheelSpin = (prev.wheelSpinDeg + wheelSpinDelta) % 3600f
    val rotorDelta = if (asm.rotorRefs.isNotEmpty()) 54f + kotlin.math.abs(nextSpeed) * 4f + kotlin.math.abs(liftInput) * 35f else 0f
    val nextRotorSpin = (prev.rotorSpinDeg + rotorDelta) % 3600f

    // Transform all vehicle parts relative to root chassis
    for (part in asm.attachableSubObjects) {
      val livePart = _objects.value.firstOrNull { it.id == part.id } ?: continue
      val isDoor = part.name.contains("Door", ignoreCase = true)
      val baseOff = if (isDoor) part.transform.position else Vec3.ZERO
      livePart.transform.position = if (isDoor) root.transform.position + Transform3D(rotation = nextRot).toMatrix().transformVector(baseOff) else nextPos
      livePart.transform.rotation = nextRot
    }
    for (w in asm.wheelRefs) {
      val liveW = _objects.value.firstOrNull { it.id == w.obj.id } ?: continue
      liveW.transform.position = nextPos + Transform3D(rotation = nextRot).toMatrix().transformVector(w.localOffset)
      val localSteer = if (w.isFrontSteerable) targetSteer else 0f
      liveW.transform.rotation = Vec3(nextWheelSpin, nextYaw + localSteer, rollBank)
    }
    for (r in asm.rotorRefs) {
      val liveR = _objects.value.firstOrNull { it.id == r.obj.id } ?: continue
      liveR.transform.position = nextPos + Transform3D(rotation = nextRot).toMatrix().transformVector(r.localOffset)
      liveR.transform.rotation = when (r.axis) {
        "Y" -> Vec3(nextRot.x, nextYaw + nextRotorSpin, nextRot.z)
        "Z" -> Vec3(nextRot.x, nextYaw, nextRot.z + nextRotorSpin)
        else -> Vec3(nextRot.x + nextRotorSpin, nextYaw + 90f, nextRot.z)
      }
    }

    prev.spotLightId?.let { sId ->
      val spotObj = _objects.value.firstOrNull { it.id == sId }
      if (spotObj != null) {
        val noseOff = Transform3D(rotation = nextRot).toMatrix().transformVector(Vec3(0f, 0.58f * spec.scale, -1.65f * spec.scale))
        spotObj.transform.position = nextPos + noseOff
        spotObj.transform.rotation = Vec3(10f, nextYaw + 180f, 0f)
      }
    }

    val updatedState = prev.copy(
      speedMps = nextSpeed,
      steerAngleDeg = targetSteer,
      wheelSpinDeg = nextWheelSpin,
      rotorSpinDeg = nextRotorSpin,
      altitude = nextY
    )
    vehicleControlStates[rootId] = updatedState
    _selectedVehicleState.value = updatedState
    _objects.value = _objects.value.toList()
    bumpViewport()
  }

  fun toggleSelectedVehicleHeadlights(enabled: Boolean? = null) {
    val rootId = resolveSelectedVehicleRootId() ?: return
    val asm = vehicleAssemblies[rootId] ?: return
    val spec = vehicleSpecs[rootId] ?: VehicleBuildSpec(type = VehicleType.SPORTS_CAR)
    val prev = vehicleControlStates[rootId] ?: VehicleControlState(rootId, spec.type.label, spec.type)
    val nextOn = enabled ?: !prev.headlightsOn

    // Update emissive cluster material
    for (part in asm.attachableSubObjects) {
      if (part.name.contains("Headlight", ignoreCase = true)) {
        val live = _objects.value.firstOrNull { it.id == part.id } ?: continue
        live.material = live.material.copy(emissionStrength = if (nextOn) 3.2f else 0.0f)
      }
    }

    var spotId = prev.spotLightId
    val currentObjs = _objects.value.toMutableList()
    if (nextOn) {
      val rootObj = currentObjs.firstOrNull { it.id == rootId } ?: asm.rootObj
      val existingSpot = spotId?.let { id -> currentObjs.firstOrNull { it.id == id } }
      if (existingSpot != null) {
        existingSpot.isVisible = true
        existingSpot.light = existingSpot.light?.copy(intensity = 3.8f)
      } else {
        val newSpotId = nextUniqueId("veh_spot")
        spotId = newSpotId
        vehiclePartToRoot[newSpotId] = rootId
        currentObjs.add(createVehicleHeadlightSpot(newSpotId, rootObj, spec))
      }
    } else {
      spotId?.let { id ->
        currentObjs.firstOrNull { it.id == id }?.let { sObj ->
          sObj.isVisible = false
          sObj.light = sObj.light?.copy(intensity = 0f)
        }
      }
    }

    _objects.value = currentObjs.toList()
    val updatedState = prev.copy(headlightsOn = nextOn, spotLightId = spotId)
    vehicleControlStates[rootId] = updatedState
    _selectedVehicleState.value = updatedState
    bumpViewport()
    showStatus("${spec.type.label} Headlights ${if (nextOn) "ON" else "OFF"}")
  }

  fun spawnExpansionAsset(assetId: String, assetName: String) {
    pushUndoSnapshot("Add $assetName")
    val assembly = MassiveExpansionStudio.spawnExpansionAssembly(assetId) { prefix -> nextUniqueId(prefix) }
    val updated = _objects.value.map { it.copy(isSelected = false) } + assembly.allObjects.map { obj ->
      obj.copy(isSelected = true)
    }
    _objects.value = updated
    val ids = assembly.allObjects.map { it.id }.toSet()
    _selectedObjectIds.value = ids
    _selectedObjectId.value = assembly.rootObj.id
    assembly.defaultPath?.let { path ->
      if (_motionPaths.value.none { it.id == path.id }) {
        _motionPaths.value = _motionPaths.value + path
      }
    }
    assembly.behaviorConfig?.let { cfg ->
      _behaviorConfigs.value = _behaviorConfigs.value + cfg
    }
    // Keep newly spawned assets/vehicles stationary until user explicitly clicks Play
    _isBehaviorLivePlaying.value = false
    assembly.armature?.let { rig ->
      rig.setTargetObjects(assembly.allObjects.map { it.id })
      assembly.allObjects.forEach { part ->
        part.mesh?.let { poseRestMeshes[part.id] = it.clone() }
      }
      _armature.value = rig
      _selectedBoneId.value = rig.bones.firstOrNull()?.id
    }
    refreshMotionPath()
    syncSimulationLoop()
    _shadingMode.value = ShadingMode.MATERIAL_PREVIEW
    bumpViewport()
    val partSuffix = if (assembly.allObjects.size > 1) " (${assembly.allObjects.size} parts)" else ""
    showStatus("Spawned $assetName$partSuffix (Ready)")
  }

  fun toggleBehaviorPlay() {
    _isBehaviorLivePlaying.value = !_isBehaviorLivePlaying.value
    syncSimulationLoop()
    showStatus(if (_isBehaviorLivePlaying.value) "Live Object Behaviors Playing" else "Object Behaviors Paused")
  }

  fun attachBehaviorToSelected(role: BehaviorRole, createPathPreset: Boolean = true) {
    val sel = selectedObject ?: return
    pushUndoSnapshot("Attach Behavior ${role.label}")
    var pathId: String? = _motionPaths.value.firstOrNull()?.id
    if (createPathPreset || pathId == null) {
      val path = when (role) {
        BehaviorRole.AIRCRAFT_FLIGHT, BehaviorRole.BIRD_FLIGHT -> MotionPath3D.createFlightRunwayAndSky(nextUniqueId("path"))
        BehaviorRole.TRAIN_RAIL -> MotionPath3D.createRailCircuit(nextUniqueId("path"))
        BehaviorRole.CAR_DRIVE -> MotionPath3D.createOvalRoad(nextUniqueId("path"))
        BehaviorRole.BOAT_WATER, BehaviorRole.FISH_SWIM -> MotionPath3D.createOvalRoad(nextUniqueId("path"), y = 0f)
        else -> null
      }
      if (path != null) {
        _motionPaths.value = _motionPaths.value + path
        pathId = path.id
      }
    }
    val existing = _behaviorConfigs.value.filterNot { it.rootObjectId == sel.id }
    val newCfg = SceneBehaviorConfig(
      id = nextUniqueId("beh"),
      name = "${sel.name} (${role.label})",
      rootObjectId = sel.id,
      role = role,
      pathId = pathId,
      isEnabled = role != BehaviorRole.NONE
    )
    _behaviorConfigs.value = if (role == BehaviorRole.NONE) existing else existing + newCfg
    if (role != BehaviorRole.NONE) _isBehaviorLivePlaying.value = true
    refreshMotionPath()
    syncSimulationLoop()
    bumpViewport()
    showStatus("Behavior for ${sel.name}: ${role.label}")
  }

  fun updateBehaviorConfig(updated: SceneBehaviorConfig) {
    pushUndoSnapshot("Update Behavior ${updated.name}")
    _behaviorConfigs.value = _behaviorConfigs.value.map { if (it.id == updated.id) updated else it }
    refreshMotionPath()
    syncSimulationLoop()
    bumpViewport()
  }

  fun addOrUpdateMotionPath(path: MotionPath3D) {
    pushUndoSnapshot("Update Motion Path ${path.name}")
    val cur = _motionPaths.value
    _motionPaths.value = if (cur.any { it.id == path.id }) {
      cur.map { if (it.id == path.id) path else it }
    } else {
      cur + path
    }
    refreshMotionPath()
    bumpViewport()
  }

  fun bakeAllBehaviorsToTimeline() {
    val active = _behaviorConfigs.value.filter { it.isEnabled && it.role != BehaviorRole.NONE }
    if (active.isEmpty()) {
      showStatus("No active object behaviors to bake")
      return
    }
    pushUndoSnapshot("Bake Behaviors to Timeline")
    val pathMap = _motionPaths.value.associateBy { it.id }
    RealWorldBehaviorEngine.bakeBehaviorsToTimeline(
      behaviors = active,
      paths = pathMap,
      objects = _objects.value,
      worldSettings = _worldSettings.value,
      timeline = timeline,
      startFrame = timeline.startFrame,
      endFrame = timeline.endFrame.coerceAtLeast(120)
    )
    _isBehaviorLivePlaying.value = false
    timeline.currentFrame = timeline.startFrame
    timeline.applyToScene(_objects.value, camera, _armature.value)
    refreshMotionPath()
    syncSimulationLoop()
    bumpViewport()
    showStatus("Baked ${active.size} real-world behaviors to keyframes!")
  }

  fun addCompositorNode(type: CompositorNodeType) {
    pushUndoSnapshot("Add Compositor ${type.label}")
    compositorGraph.addNode(type)
    _compositorRevision.value++
    showStatus("Added Compositor Node: ${type.label}")
  }

  fun removeCompositorNode(nodeId: String) {
    pushUndoSnapshot("Remove Compositor Node")
    if (compositorGraph.removeNode(nodeId)) {
      _compositorRevision.value++
    }
  }

  fun resetCompositorGraph() {
    pushUndoSnapshot("Reset Compositor Graph")
    compositorGraph.resetDefault()
    _compositorRevision.value++
    showStatus("Compositor graph reset")
  }

  fun bumpCompositorRevision(recordUndo: Boolean = false, label: String = "Compositor Edit") {
    if (recordUndo) pushUndoSnapshot(label)
    compositorGraph.revision++
    _compositorRevision.value++
  }

  fun addSceneShotToVideoTimeline() {
    pushUndoSnapshot("Add 3D Scene Shot to Video")
    videoEditorEngine.addSceneCaptureClip(name = "${_currentProjectName.value} 3D Shot", durationSec = 5f)
    showStatus("Inserted 3D Scene Shot into Video Timeline")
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

  fun executeAiSceneCommand(command: String) {
    if (command.isBlank()) return
    lastAiRetryAction = { executeAiSceneCommand(command) }
    val selDesc = selectedObject?.let { "Selected='${it.name}'" } ?: "None"
    val sceneSummary = "Objects=${_objects.value.size}, $selDesc, BiomeOptions=${TerrainBiomePreset.entries.joinToString { it.name }}"
    viewModelScope.launch {
      _isAiGenerating.value = true
      _aiError.value = null
      val res = Ai3DGenerator.planSceneCommands(command, sceneSummary, _aiSettings.value)
      _isAiGenerating.value = false
      res.onSuccess { plan ->
        applySceneCommandPlan(plan)
      }.onFailure { err ->
        _aiError.value = err.message ?: "AI scene command failed"
      }
    }
  }

  private fun applySceneCommandPlan(plan: AiSceneCommandPlan) {
    val actions = mutableListOf<String>()

    plan.world?.takeIf { it.enabled }?.let { w ->
      val biome = runCatching { TerrainBiomePreset.valueOf(w.biomeName) }.getOrDefault(TerrainBiomePreset.ALPINE_MOUNTAINS)
      val road = runCatching { RoadStyle.valueOf(w.roadStyleName) }.getOrDefault(RoadStyle.CURVED_HIGHWAY)
      generateWorldMap(
        WorldBuildSpec(
          biome = biome,
          includeWater = w.includeWater,
          includeRoad = w.includeRoad,
          roadStyle = road,
          buildingCount = w.buildingCount,
          treeCount = w.treeCount
        )
      )
      actions.add("World: ${biome.label}")
    }

    plan.vehicles.forEach { v ->
      val type = runCatching { VehicleType.valueOf(v.typeName) }.getOrDefault(VehicleType.SPORTS_CAR)
      val path = runCatching { VehicleDrivePath.valueOf(v.drivePathName) }.getOrDefault(VehicleDrivePath.OVAL_TRACK)
      val paint = runCatching { Color(android.graphics.Color.parseColor(if (v.hexColor.startsWith("#")) v.hexColor else "#${v.hexColor}")) }
        .getOrDefault(Color(0xFFD32F2F))
      spawnVehicle(
        VehicleBuildSpec(
          type = type,
          bodyColor = paint,
          headlightsOn = v.headlightsOn,
          animatePath = v.animatePath,
          drivePath = path,
          cameraFollow = v.cameraFollow,
          scale = v.scale
        )
      )
      actions.add("Vehicle: ${type.label}")
    }

    plan.characters.forEach { c ->
      val body = runCatching { CharacterBodyType.valueOf(c.bodyTypeName) }.getOrDefault(CharacterBodyType.DEFAULT_HUMAN)
      val cloth = runCatching { ClothingStyle.valueOf(c.clothingStyleName) }.getOrDefault(ClothingStyle.CASUAL_TUNIC)
      val hair = runCatching { HairStylePreset.valueOf(c.hairStyleName) }.getOrDefault(HairStylePreset.SHORT)
      createCharacter(
        bodyType = body,
        heightScale = 1.0f,
        shoulderWidth = 1.0f,
        limbThickness = 1.0f,
        materialPreset = c.materialPreset,
        withExpressionKeys = true,
        withHumanoidRig = c.withRig,
        withWalkCycle = c.withWalkCycle,
        clothingStyle = cloth,
        hairStyle = hair
      )
      actions.add("Character: ${body.label}")
    }

    if (plan.lightingPresetName != "KEEP") {
      runCatching { StudioLightingPreset.valueOf(plan.lightingPresetName) }.getOrNull()?.let { preset ->
        applyStudioLightingPreset(preset)
        actions.add("Lighting: ${preset.label}")
      }
    }

    plan.selectedMaterial?.takeIf { it.apply }?.let { m ->
      val obj = selectedObject
      if (obj != null) {
        pushUndoSnapshot("AI Material: ${m.name}")
        val col = runCatching { Color(android.graphics.Color.parseColor(if (m.hexColor.startsWith("#")) m.hexColor else "#${m.hexColor}")) }
          .getOrDefault(obj.material.baseColor)
        val shader = runCatching { ShaderType.valueOf(m.shaderTypeName) }.getOrDefault(ShaderType.PRINCIPLED)
        val mat = obj.material.copy(
          name = m.name,
          baseColor = col,
          metallic = m.metallic,
          roughness = m.roughness,
          shaderType = shader,
          transmission = if (shader == ShaderType.GLASS) 0.78f else obj.material.transmission,
          alpha = if (shader == ShaderType.GLASS) 0.45f else if (shader == ShaderType.TRANSPARENT) 0.5f else 1f
        )
        obj.material = mat
        nodeGraph.syncFromMaterial(mat)
        _objects.value = _objects.value.toList()
        actions.add("Material: ${m.name}")
      }
    }

    plan.cameraAction?.takeIf { it.apply }?.let { cam ->
      camera.azimuthDeg = cam.azimuthDeg
      camera.elevationDeg = cam.elevationDeg
      camera.distance = cam.distance
      if (cam.orbitAnimation) {
        val endF = timeline.endFrame.coerceAtLeast(120)
        timeline.cameraTracks.getOrPut(AnimProp.CAM_AZIMUTH) { AnimationTrack(AnimProp.CAM_AZIMUTH) }
          .apply {
            keyframes.clear()
            insert(1, cam.azimuthDeg, InterpolationMode.LINEAR)
            insert(endF, cam.azimuthDeg + 360f, InterpolationMode.LINEAR)
          }
        timeline.cameraTracks.getOrPut(AnimProp.CAM_ELEVATION) { AnimationTrack(AnimProp.CAM_ELEVATION) }
          .apply {
            keyframes.clear()
            insert(1, cam.elevationDeg, InterpolationMode.LINEAR)
            insert(endF, cam.elevationDeg, InterpolationMode.LINEAR)
          }
        timeline.cameraTracks.getOrPut(AnimProp.CAM_DISTANCE) { AnimationTrack(AnimProp.CAM_DISTANCE) }
          .apply {
            keyframes.clear()
            insert(1, cam.distance, InterpolationMode.LINEAR)
            insert(endF, cam.distance, InterpolationMode.LINEAR)
          }
        timeline.keyframeRevision++
        timeline.isPlaying = true
        syncSimulationLoop()
      }
      actions.add("Camera" + if (cam.orbitAnimation) " Orbit" else "")
    }

    plan.expansionAssets.forEach { exp ->
      val catalogEntry = MassiveExpansionStudio.getCatalogAssets().firstOrNull { it.id == exp.assetId }
      val resolvedName = catalogEntry?.name ?: exp.assetId
      spawnExpansionAsset(exp.assetId, resolvedName)
      if (exp.offsetX != 0f || exp.offsetZ != 0f) {
        val selIds = _selectedObjectIds.value
        val delta = Vec3(exp.offsetX, 0f, exp.offsetZ)
        _objects.value = _objects.value.map { obj ->
          if (obj.id in selIds) {
            obj.copy(transform = obj.transform.copy(position = obj.transform.position + delta))
          } else {
            obj
          }
        }
        val pathId = _behaviorConfigs.value.lastOrNull()?.pathId
        if (pathId != null) {
          _motionPaths.value = _motionPaths.value.map { mp ->
            if (mp.id == pathId) {
              mp.copy(waypoints = mp.waypoints.map { it + delta }.toMutableList())
            } else {
              mp
            }
          }
        }
      }
      if (!exp.playBehavior) {
        _isBehaviorLivePlaying.value = false
        syncSimulationLoop()
      }
      actions.add("Asset: $resolvedName")
    }

    _shadingMode.value = ShadingMode.MATERIAL_PREVIEW
    bumpViewport()
    val summaryText = buildString {
      append(plan.summary)
      if (actions.isNotEmpty()) {
        append("\nExecuted: ")
        append(actions.joinToString(" • "))
      }
    }
    _aiSceneCommandSummary.value = summaryText
    showStatus(plan.summary)
  }

  // === RIGGING FK / IK / SKIN WEIGHTS / CONSTRAINTS ===

  fun applyArmaturePoseToSelected(autoKeyIfEnabled: Boolean = true) {
    val rig = _armature.value ?: return
    rig.evaluateConstraints()
    val targetIds = rig.allTargetObjectIds()
    val targets = if (targetIds.isNotEmpty()) {
      _objects.value.filter { it.id in targetIds }
    } else {
      listOfNotNull(selectedObject)
    }
    var deformedCount = 0
    for (obj in targets) {
      val currentMesh = obj.mesh ?: continue
      val baseMesh = poseRestMeshes.getOrPut(obj.id) { currentMesh.clone() }
      obj.mesh = rig.deformMesh(baseMesh)
      obj.invalidateMeshCache()
      deformedCount++
    }
    if (deformedCount > 0) {
      if (autoKeyIfEnabled && timeline.autoKeying && !timeline.isPlaying &&
        ragdollSolver.mode == RagdollMode.OFF && !characterController.isActive
      ) {
        timeline.insertAllBoneKeyframes(rig, timeline.currentFrame)
      }
      _objects.value = _objects.value.toList()
    }
    bumpViewport()
  }

  fun beginBoneTransformGesture() {
    pendingBoneTransformChanged = false
    pushUndoSnapshot("Pose Bone")
  }

  fun updateBoneTransformLive(
    boneId: String,
    rotationDeg: Vec3? = null,
    localOffset: Vec3? = null,
    rootOffset: Vec3? = null
  ) {
    val rig = _armature.value ?: return
    if (rig.isLocked) return
    val bone = rig.bones.firstOrNull { it.id == boneId } ?: return
    var changed = false
    if (rotationDeg != null) {
      val clamped = if (bone.limits.enabled) bone.limits.clamp(rotationDeg) else rotationDeg
      if (clamped != bone.rotation) {
        bone.rotation = clamped
        changed = true
      }
    }
    if (localOffset != null && localOffset != bone.localOffset) {
      bone.localOffset = localOffset
      changed = true
    }
    if (rootOffset != null && rootOffset != rig.rootOffset) {
      rig.rootOffset = rootOffset
      changed = true
    }
    if (changed) {
      pendingBoneTransformChanged = true
      applyArmaturePoseToSelected(autoKeyIfEnabled = false)
    }
  }

  fun commitBoneTransformGesture() {
    if (!pendingBoneTransformChanged) {
      discardLastUndoSnapshot()
    } else {
      applyArmaturePoseToSelected(autoKeyIfEnabled = true)
    }
    pendingBoneTransformChanged = false
  }

  fun toggleBonesOverlay() {
    val cur = _worldSettings.value.overlays
    val next = !cur.showBones
    updateOverlaySettings(cur.copy(showArmature = if (next) true else cur.showArmature, showBones = next))
    showStatus(if (next) "Bones Visible" else "Bones Hidden")
  }

  fun toggleJointsOverlay() {
    val cur = _worldSettings.value.overlays
    val next = !cur.showJointPoints
    updateOverlaySettings(cur.copy(showArmature = if (next) true else cur.showArmature, showJointPoints = next))
    showStatus(if (next) "Joints Visible" else "Joints Hidden")
  }

  fun generateRigPreset(preset: RigPreset) {
    val rig = Armature.createByPreset(preset)
    selectedObject?.let { sel ->
      rig.setTargetObjects(listOf(sel.id))
      sel.mesh?.let { mesh ->
        rig.fitToMesh(mesh)
        rig.computeAutomaticWeights(mesh)
        poseRestMeshes[sel.id] = mesh.clone()
      }
    }
    _armature.value = rig
    _selectedBoneId.value = rig.bones.firstOrNull()?.id
    bumpViewport()
    showStatus("Generated ${preset.label} (${rig.bones.size} bones)")
  }

  fun createDefaultArmature(preset: RigPreset = RigPreset.FULL_HUMANOID) {
    generateRigPreset(preset)
  }

  fun toggleArmatureVisibility() {
    val rig = _armature.value ?: return
    val nextVis = !rig.isVisible
    val updated = Armature(
      bones = rig.bones,
      name = rig.name,
      id = rig.id,
      isVisible = nextVis,
      isLocked = rig.isLocked,
      targetObjectId = rig.targetObjectId,
      targetObjectIds = rig.allTargetObjectIds().toMutableSet(),
      rootOffset = rig.rootOffset
    )
    _armature.value = updated
    bumpViewport()
    showStatus(if (nextVis) "Armature Visible" else "Armature Hidden")
  }

  fun toggleArmatureLock() {
    val rig = _armature.value ?: return
    val nextLock = !rig.isLocked
    val updated = Armature(
      bones = rig.bones,
      name = rig.name,
      id = rig.id,
      isVisible = rig.isVisible,
      isLocked = nextLock,
      targetObjectId = rig.targetObjectId,
      targetObjectIds = rig.allTargetObjectIds().toMutableSet(),
      rootOffset = rig.rootOffset
    )
    _armature.value = updated
    bumpViewport()
    showStatus(if (nextLock) "Armature Locked" else "Armature Unlocked")
  }

  fun renameArmature(newName: String) {
    val rig = _armature.value ?: return
    val clean = newName.trim()
    if (clean.isEmpty()) return
    _armature.value = Armature(
      bones = rig.bones,
      name = clean,
      id = rig.id,
      isVisible = rig.isVisible,
      isLocked = rig.isLocked,
      targetObjectId = rig.targetObjectId,
      targetObjectIds = rig.allTargetObjectIds().toMutableSet(),
      rootOffset = rig.rootOffset
    )
    bumpViewport()
  }

  fun clearRigSelection() {
    val rig = _armature.value ?: return
    rig.clearSelection()
    _selectedBoneId.value = null
    bumpViewport()
  }

  fun deleteArmature(restoreBaseMesh: Boolean = true) {
    if (_armature.value == null) return
    pushUndoSnapshot()
    if (restoreBaseMesh && poseRestMeshes.isNotEmpty()) {
      for (obj in _objects.value) {
        val rest = poseRestMeshes[obj.id]
        if (rest != null) {
          obj.mesh = rest.clone()
          obj.invalidateMeshCache()
        }
      }
    }
    poseRestMeshes.clear()
    timeline.boneTracks.clear()
    ragdollSolver.mode = RagdollMode.OFF
    characterController.isActive = false
    _weightPaintMode.value = false
    _selectedBoneId.value = null
    _armature.value = null
    if (_objectMode.value == ObjectMode.POSE) {
      _objectMode.value = ObjectMode.OBJECT
    }
    _objects.value = _objects.value.toList()
    syncSimulationLoop()
    bumpViewport()
    showStatus("Deleted Armature (meshes kept intact)")
  }

  fun updateOverlaySettings(overlays: ViewportOverlaySettings) {
    updateWorldSettings(_worldSettings.value.copy(overlays = overlays))
  }

  fun selectBoneById(boneId: String) {
    val rig = _armature.value ?: return
    rig.bones.forEach { it.isSelected = (it.id == boneId) }
    _selectedBoneId.value = boneId
    bumpViewport()
  }

  fun addCustomBone(name: String, parentId: String?, length: Float = 0.35f) {
    val rig = _armature.value ?: return
    val pBone = parentId?.let { pid -> rig.bones.firstOrNull { it.id == pid } }
      ?: rig.bones.firstOrNull { it.isSelected }
    val head = pBone?.tail ?: Vec3(0f, 1.4f, 0f)
    val tail = head + Vec3(0f, length.coerceIn(0.1f, 1.2f), 0f)
    val added = rig.addCustomBone(name, pBone?.id, head, tail)
    _selectedBoneId.value = added.id
    bumpViewport()
    showStatus("Added bone ${added.name}")
  }

  fun deleteSelectedBone() {
    val rig = _armature.value ?: return
    val selId = _selectedBoneId.value ?: rig.bones.firstOrNull { it.isSelected }?.id ?: return
    if (rig.deleteBone(selId)) {
      _selectedBoneId.value = rig.bones.firstOrNull { it.isSelected }?.id
      applyArmaturePoseToSelected(autoKeyIfEnabled = false)
      showStatus("Deleted bone $selId")
    } else {
      showStatus("Cannot delete root/last bone")
    }
  }

  fun reparentSelectedBone(newParentId: String?) {
    val rig = _armature.value ?: return
    val selId = _selectedBoneId.value ?: rig.bones.firstOrNull { it.isSelected }?.id ?: return
    if (rig.reparentBone(selId, newParentId)) {
      applyArmaturePoseToSelected(autoKeyIfEnabled = false)
      showStatus("Reparented bone")
    }
  }

  fun mirrorSelectedBone() {
    val rig = _armature.value ?: return
    val selId = _selectedBoneId.value ?: rig.bones.firstOrNull { it.isSelected }?.id ?: return
    val mirrored = rig.mirrorBone(selId)
    if (mirrored != null) {
      _selectedBoneId.value = mirrored.id
      bumpViewport()
      showStatus("Mirrored bone -> ${mirrored.name}")
    }
  }

  fun mirrorArmaturePose() {
    val rig = _armature.value ?: return
    rig.mirrorPoseLeftToRight()
    applyArmaturePoseToSelected()
    showStatus("Mirrored Left -> Right pose")
  }

  fun updateSelectedBoneLimits(enabled: Boolean) {
    val rig = _armature.value ?: return
    val bone = rig.bones.firstOrNull { it.isSelected } ?: return
    bone.limits = bone.limits.copy(enabled = enabled)
    applyArmaturePoseToSelected(autoKeyIfEnabled = false)
    showStatus("${bone.name} limits ${if (enabled) "ON" else "OFF"}")
  }

  fun computeAutoSkinWeights() {
    val rig = _armature.value ?: return
    val obj = selectedObject ?: return
    val base = poseRestMeshes.getOrPut(obj.id) { obj.mesh?.clone() ?: return }
    rig.computeAutomaticWeights(base)
    obj.mesh = rig.deformMesh(base)
    obj.invalidateMeshCache()
    bumpViewport()
    showStatus("Auto Skin Weights computed (${base.vertices.size} vertices)")
  }

  fun toggleWeightPaintMode() {
    if (_armature.value == null && !_weightPaintMode.value) {
      showStatus("Create an Armature in Rig Studio before weight painting")
      return
    }
    _weightPaintMode.value = !_weightPaintMode.value
    if (_weightPaintMode.value && _selectedBoneId.value == null) {
      _selectedBoneId.value = _armature.value?.bones?.firstOrNull()?.id
    }
    bumpViewport()
    showStatus(if (_weightPaintMode.value) "Weight Paint ON (drag over mesh)" else "Weight Paint OFF")
  }

  fun setWeightPaintSubtract(subtract: Boolean) {
    _weightPaintSubtract.value = subtract
  }

  fun setWeightPaintBrushRadius(radius: Float) {
    _weightPaintBrushRadius.value = radius.coerceIn(0.15f, 1.2f)
  }

  fun paintSkinWeightStroke(hitPointLocal: Vec3) {
    val rig = _armature.value ?: return
    val boneId = _selectedBoneId.value ?: rig.bones.firstOrNull { it.isSelected }?.id ?: return
    val obj = selectedObject ?: return
    val base = poseRestMeshes.getOrPut(obj.id) { obj.mesh?.clone() ?: return }
    val count = rig.paintWeight(
      mesh = base,
      hitPoint = hitPointLocal,
      radius = _weightPaintBrushRadius.value,
      boneId = boneId,
      strength = 0.25f,
      subtract = _weightPaintSubtract.value
    )
    if (count > 0) {
      obj.mesh = rig.deformMesh(base)
      obj.invalidateMeshCache()
      bumpViewport()
    }
  }

  fun smoothSkinWeights() {
    val rig = _armature.value ?: return
    val boneId = _selectedBoneId.value ?: rig.bones.firstOrNull { it.isSelected }?.id ?: return
    val obj = selectedObject ?: return
    val base = poseRestMeshes.getOrPut(obj.id) { obj.mesh?.clone() ?: return }
    rig.smoothWeights(base, boneId)
    obj.mesh = rig.deformMesh(base)
    obj.invalidateMeshCache()
    bumpViewport()
    showStatus("Smoothed skin weights for $boneId")
  }

  fun mirrorSkinWeights() {
    val rig = _armature.value ?: return
    val obj = selectedObject ?: return
    val base = poseRestMeshes.getOrPut(obj.id) { obj.mesh?.clone() ?: return }
    val count = rig.mirrorWeightsLeftToRight(base)
    obj.mesh = rig.deformMesh(base)
    obj.invalidateMeshCache()
    bumpViewport()
    showStatus("Mirrored weights across $count vertices")
  }

  fun transferSkinWeightsToSelected() {
    val rig = _armature.value ?: return
    val dst = selectedObject ?: return
    val src = _objects.value.firstOrNull { it.id != dst.id && it.mesh?.vertices?.any { v -> v.boneWeights.isNotEmpty() } == true }
    if (src?.mesh == null || dst.mesh == null) {
      showStatus("Need another weighted mesh to transfer weights from")
      return
    }
    val dstBase = poseRestMeshes.getOrPut(dst.id) { dst.mesh!!.clone() }
    val cnt = rig.transferWeights(poseRestMeshes[src.id] ?: src.mesh!!, dstBase)
    dst.mesh = rig.deformMesh(dstBase)
    dst.invalidateMeshCache()
    bumpViewport()
    showStatus("Transferred weights to $cnt vertices")
  }

  fun solveArmatureIk(upperBoneId: String, lowerBoneId: String, targetWorld: Vec3) {
    val rig = _armature.value ?: return
    if (rig.solveTwoBoneIk(upperBoneId, lowerBoneId, targetWorld)) {
      applyArmaturePoseToSelected()
      showStatus("2-Bone IK Solved -> (${"%.1f".format(targetWorld.x)}, ${"%.1f".format(targetWorld.y)})")
    }
  }

  fun solveFabrikIk(chainIds: List<String>, targetWorld: Vec3) {
    val rig = _armature.value ?: return
    if (rig.solveFabrikChain(chainIds, targetWorld)) {
      applyArmaturePoseToSelected()
      showStatus("FABRIK Full-Body Chain IK Solved")
    }
  }

  fun solveFootGroundAlign() {
    val rig = _armature.value ?: return
    rig.solveFootIkAndGroundAlign(groundY = 0f)
    applyArmaturePoseToSelected()
    showStatus("Aligned Foot IK to Floor")
  }

  fun solveHeadLookAtCamera() {
    val rig = _armature.value ?: return
    if (rig.solveLookAtBone("head", camera.getEyePosition())) {
      applyArmaturePoseToSelected()
      showStatus("Head Look-At Camera solved")
    }
  }

  fun resetArmaturePose() {
    val rig = _armature.value ?: return
    rig.bones.forEach {
      it.rotation = Vec3.ZERO
      it.localOffset = Vec3.ZERO
      it.ikFkBlend = 0f
    }
    rig.rootOffset = Vec3.ZERO
    val targetIds = rig.allTargetObjectIds()
    val targets = if (targetIds.isNotEmpty()) {
      _objects.value.filter { it.id in targetIds }
    } else {
      listOfNotNull(selectedObject)
    }
    for (obj in targets) {
      if (poseRestMeshes.containsKey(obj.id)) {
        obj.mesh = poseRestMeshes[obj.id]?.clone()
        obj.invalidateMeshCache()
      }
    }
    _objects.value = _objects.value.toList()
    bumpViewport()
    showStatus("Armature Pose Reset")
  }

  // === CHARACTER MOTION, BVH MOCAP, CONTROLLER & FACIAL ANIMATOR ===

  fun updateWalkCycleConfig(cfg: WalkCycleConfig) {
    _walkCycleConfig.value = cfg
  }

  fun previewCharacterAction(action: CharacterAction, phase01: Float = 0.25f) {
    val rig = _armature.value ?: Armature.createHumanoidRig().also { _armature.value = it }
    val eval = CharacterMotionLibrary.evaluateActionPose(action, phase01, _walkCycleConfig.value)
    for (b in rig.bones) {
      b.rotation = eval.boneRotations[b.id] ?: Vec3.ZERO
    }
    rig.rootOffset = eval.rootOffset
    if (_walkCycleConfig.value.groundAlign) rig.solveFootIkAndGroundAlign(0f)
    applyArmaturePoseToSelected(autoKeyIfEnabled = false)
    showStatus("Pose Preview: ${action.label}")
  }

  fun bakeCharacterAction(action: CharacterAction, moveRootForward: Boolean = true, cycles: Int = 2) {
    val rig = _armature.value ?: Armature.createHumanoidRig().also { _armature.value = it }
    val obj = selectedObject ?: return
    CharacterMotionLibrary.bakeActionToTimeline(
      action = action,
      obj = obj,
      armature = rig,
      timeline = timeline,
      walkCfg = _walkCycleConfig.value,
      moveRootForward = moveRootForward,
      cycles = cycles
    )
    refreshMotionPath()
    if (!timeline.isPlaying) {
      timeline.isPlaying = true
      syncSimulationLoop()
    }
    bumpViewport()
    showStatus("Baked ${action.label} (${action.durationFrames}f) & Playing")
  }

  fun toggleCharacterController() {
    val next = !characterController.isActive
    if (next) {
      if (_armature.value == null) generateRigPreset(RigPreset.FULL_HUMANOID)
      selectedObject?.let {
        characterController.position = it.transform.position
        characterController.yawDeg = it.transform.rotation.y
      }
      ragdollSolver.mode = RagdollMode.OFF
    }
    characterController.isActive = next
    syncSimulationLoop()
    showStatus(if (next) "Interactive Character Controller Active" else "Character Controller Stopped")
  }

  fun setControllerMoveInput(x: Float, z: Float) {
    characterController.moveInputX = x.coerceIn(-1f, 1f)
    characterController.moveInputZ = z.coerceIn(-1f, 1f)
  }

  fun triggerControllerJump() {
    if (!characterController.isActive) toggleCharacterController()
    characterController.triggerJump()
  }

  fun toggleControllerCrouch() {
    if (!characterController.isActive) toggleCharacterController()
    characterController.toggleCrouch()
  }

  fun toggleControllerSprint() {
    characterController.isSprinting = !characterController.isSprinting
  }

  fun triggerControllerEmote(action: CharacterAction) {
    if (!characterController.isActive) toggleCharacterController()
    characterController.triggerOneShotAction(action)
  }

  fun loadSampleBvhClip() {
    val clip = MotionCaptureSystem.createBuiltInSampleBvh()
    _activeBvhClip.value = clip
    showStatus("Loaded Sample Mocap BVH (${clip.joints.size} joints, ${clip.frameCount} frames)")
  }

  fun importBvhFromUri(context: Context, uri: Uri) {
    viewModelScope.launch {
      _isBusy.value = true
      try {
        val name = resolveFileName(context, uri)?.substringBeforeLast('.') ?: "Mocap_Clip"
        val text = withContext(Dispatchers.IO) {
          context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            ?: throw IllegalStateException("Cannot read BVH file")
        }
        val clip = MotionCaptureSystem.parseBvh(text, name)
        _activeBvhClip.value = clip
        showStatus("Parsed BVH: ${clip.joints.size} joints, ${clip.frameCount} frames")
      } catch (e: Throwable) {
        showStatus("BVH Error: ${e.message ?: "Invalid file"}")
      } finally {
        _isBusy.value = false
      }
    }
  }

  fun retargetActiveBvh(extractRoot: Boolean = true, smoothWindow: Int = 3) {
    val clip = _activeBvhClip.value ?: MotionCaptureSystem.createBuiltInSampleBvh().also { _activeBvhClip.value = it }
    val rig = _armature.value ?: Armature.createHumanoidRig().also { _armature.value = it }
    val matched = MotionCaptureSystem.retargetBvhToArmature(
      clip = clip,
      armature = rig,
      timeline = timeline,
      targetObject = selectedObject,
      extractRootMotion = extractRoot,
      smoothWindow = smoothWindow
    )
    refreshMotionPath()
    if (matched > 0) {
      timeline.isPlaying = true
      syncSimulationLoop()
    }
    showStatus("Retargeted $matched BVH joints onto ${rig.name}")
  }

  fun exportBvhString(): String {
    val rig = _armature.value ?: Armature.createHumanoidRig()
    return MotionCaptureSystem.exportArmatureToBvh(rig, timeline)
  }

  fun setFacialExpression(expr: FacialExpression) {
    facialAnimator.activeExpression = expr
    facialAnimator.step(0.016f, _armature.value, selectedObject)
    selectedObject?.invalidateMeshCache()
    applyArmaturePoseToSelected(autoKeyIfEnabled = false)
    showStatus("Facial Expression: ${expr.label}")
  }

  fun setJawOpen(v: Float) {
    facialAnimator.jawOpen = v.coerceIn(0f, 1f)
    facialAnimator.step(0.016f, _armature.value, selectedObject)
    selectedObject?.invalidateMeshCache()
    applyArmaturePoseToSelected(autoKeyIfEnabled = false)
  }

  fun toggleAutoBlink() {
    facialAnimator.autoBlinkEnabled = !facialAnimator.autoBlinkEnabled
    syncSimulationLoop()
  }

  fun toggleLipSync() {
    facialAnimator.lipSyncActive = !facialAnimator.lipSyncActive
    syncSimulationLoop()
    showStatus(if (facialAnimator.lipSyncActive) "Auto Lip-Sync Driving Jaw" else "Lip-Sync Paused")
  }

  fun setEyelidOpen(left: Float, right: Float) {
    facialAnimator.eyelidOpenL = left.coerceIn(0f, 1f)
    facialAnimator.eyelidOpenR = right.coerceIn(0f, 1f)
    facialAnimator.step(0.016f, _armature.value, selectedObject)
    selectedObject?.invalidateMeshCache()
    applyArmaturePoseToSelected(autoKeyIfEnabled = false)
  }

  fun setEyebrowState(leftHeight: Float, rightHeight: Float, tiltDeg: Float) {
    facialAnimator.eyebrowHeightL = leftHeight.coerceIn(-1f, 1f)
    facialAnimator.eyebrowHeightR = rightHeight.coerceIn(-1f, 1f)
    facialAnimator.eyebrowTiltDeg = tiltDeg.coerceIn(-35f, 35f)
    facialAnimator.step(0.016f, _armature.value, selectedObject)
    selectedObject?.invalidateMeshCache()
    applyArmaturePoseToSelected(autoKeyIfEnabled = false)
  }

  fun triggerManualBlink() {
    facialAnimator.triggerBlink()
    facialAnimator.step(0.016f, _armature.value, selectedObject)
    selectedObject?.invalidateMeshCache()
    applyArmaturePoseToSelected(autoKeyIfEnabled = false)
    showStatus("Eye Blink triggered")
  }

  fun setFingerCurl(isRight: Boolean, fingerPrefix: String, curl01: Float) {
    val rig = _armature.value ?: return
    rig.setFingerCurl(isRight, fingerPrefix, curl01)
    applyArmaturePoseToSelected(autoKeyIfEnabled = timeline.autoKeying)
  }

  fun applyHandGesture(isRight: Boolean, gesture: HandGesturePreset) {
    val rig = _armature.value ?: return
    rig.applyHandGesture(isRight, gesture)
    applyArmaturePoseToSelected(autoKeyIfEnabled = timeline.autoKeying)
    showStatus("${if (isRight) "Right" else "Left"} Hand -> ${gesture.label}")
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
      discardLastUndoSnapshot()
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
      discardLastUndoSnapshot()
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
      discardLastUndoSnapshot()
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
      discardLastUndoSnapshot()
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
          discardLastUndoSnapshot()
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
          discardLastUndoSnapshot()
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

  fun flipSelectedUvsU() {
    val obj = selectedObject ?: return
    val mesh = obj.mesh ?: return
    pushUndoSnapshot()
    mesh.flipUvsU()
    obj.invalidateMeshCache()
    _objects.value = _objects.value.toList()
    bumpViewport()
    showStatus("Flipped UVs horizontally (U)")
  }

  fun flipSelectedUvsV() {
    val obj = selectedObject ?: return
    val mesh = obj.mesh ?: return
    pushUndoSnapshot()
    mesh.flipUvsV()
    obj.invalidateMeshCache()
    _objects.value = _objects.value.toList()
    bumpViewport()
    showStatus("Flipped UVs vertically (V)")
  }

  fun rotateSelectedUvs90() {
    val obj = selectedObject ?: return
    val mesh = obj.mesh ?: return
    pushUndoSnapshot()
    mesh.rotateUvs90()
    obj.invalidateMeshCache()
    _objects.value = _objects.value.toList()
    bumpViewport()
    showStatus("Rotated UVs 90°")
  }

  fun fitSelectedUvs() {
    val obj = selectedObject ?: return
    val mesh = obj.mesh ?: return
    pushUndoSnapshot()
    mesh.fitUvs01()
    obj.invalidateMeshCache()
    _objects.value = _objects.value.toList()
    bumpViewport()
    showStatus("Fit UVs to 0..1 bounds")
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

  fun subdivide(smooth: Boolean = true) {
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
          workingMesh.subdivide(1, smooth = smooth)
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
            is ModifierSpec.Bevel -> {
              workingMesh.selectAll(true)
              workingMesh.bevelSelected(mod.width, SelectionMode.FACE)
              workingMesh.selectAll(false)
            }
            is ModifierSpec.Wireframe -> workingMesh.applyWireframeStruts(mod.inset)
            is ModifierSpec.Twist -> workingMesh.applyTwistDeform(mod.angleDeg)
            is ModifierSpec.ShrinkwrapFloor -> workingMesh.applyShrinkwrapFloor(mod.groundY)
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
          discardLastUndoSnapshot()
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
    pushUndoSnapshot("Insert Keyframe F${timeline.currentFrame}")
    timeline.insertTransformKeyframes(obj)
    refreshMotionPath()
    showStatus("Keyframe added at frame ${timeline.currentFrame}")
  }

  fun insertMaterialKeyframe() {
    val obj = selectedObject ?: return
    pushUndoSnapshot("Insert Material Keyframe F${timeline.currentFrame}")
    timeline.insertMaterialKeyframes(obj)
    showStatus("Material keyframe added at frame ${timeline.currentFrame}")
  }

  fun copyTimelineKeyframes() {
    val obj = selectedObject ?: return
    val copied = timeline.copyKeyframesAtFrame(timeline.currentFrame, obj.id)
    showStatus(if (copied > 0) "Copied $copied keyframes at frame ${timeline.currentFrame}" else "No keyframes at frame ${timeline.currentFrame}")
  }

  fun pasteTimelineKeyframes() {
    val obj = selectedObject ?: return
    if (!timeline.hasCopiedKeyframes) {
      showStatus("Keyframe clipboard is empty")
      return
    }
    pushUndoSnapshot("Paste Keyframes F${timeline.currentFrame}")
    val pasted = timeline.pasteKeyframesAtFrame(timeline.currentFrame, obj.id)
    timeline.applyToScene(_objects.value, camera, _armature.value)
    refreshMotionPath()
    bumpViewport()
    showStatus("Pasted $pasted keyframes at frame ${timeline.currentFrame}")
  }

  fun insertCameraKeyframe() {
    pushUndoSnapshot("Insert Camera Keyframe F${timeline.currentFrame}")
    timeline.insertCameraKeyframes(camera)
    showStatus("Camera keyframe added at frame ${timeline.currentFrame}")
  }

  fun deleteKeyframesAtCurrentFrame() {
    val obj = selectedObject ?: return
    pushUndoSnapshot("Delete Keyframes F${timeline.currentFrame}")
    AnimProp.entries.forEach { prop ->
      timeline.deleteKeyframe(obj.id, prop, timeline.currentFrame)
    }
    refreshMotionPath()
    showStatus("Removed keyframes at frame ${timeline.currentFrame}")
  }

  fun cycleInterpolationAtCurrentFrame() {
    val obj = selectedObject ?: return
    pushUndoSnapshot("Cycle Keyframe Interpolation")
    timeline.cycleInterpolation(obj.id, AnimProp.LOC_X, timeline.currentFrame)
    timeline.cycleInterpolation(obj.id, AnimProp.LOC_Y, timeline.currentFrame)
    timeline.cycleInterpolation(obj.id, AnimProp.LOC_Z, timeline.currentFrame)
    timeline.cycleInterpolation(obj.id, AnimProp.ROT_Y, timeline.currentFrame)
    showStatus("Cycled keyframe interpolation (Bezier / Linear / Step)")
  }

  fun refreshMotionPath() {
    val obj = selectedObject
    val keyPoints = if (obj != null) timeline.computeMotionPath(obj, stepFrames = 3) else emptyList()
    if (keyPoints.size >= 2) {
      _motionPathPoints.value = keyPoints
    } else if (obj != null) {
      val b = _behaviorConfigs.value.firstOrNull { it.rootObjectId == obj.id && it.pathId != null }
      val mp = b?.pathId?.let { pid -> _motionPaths.value.firstOrNull { it.id == pid } }
      _motionPathPoints.value = if (mp != null) {
        (0..24).map { i -> mp.samplePointAndTangent(i / 24f).first }
      } else emptyList()
    } else {
      _motionPathPoints.value = emptyList()
    }
  }

  fun exportAnimationJson(): String = timeline.exportAnimationJson(_objects.value)

  fun importAnimationJson(rawJson: String): Boolean {
    pushUndoSnapshot("Import Animation JSON")
    val ok = timeline.importAnimationJson(rawJson)
    if (ok) {
      timeline.applyToScene(_objects.value, camera, _armature.value)
      refreshMotionPath()
      bumpViewport()
      showStatus("Imported Animation Timeline JSON")
    } else {
      discardLastUndoSnapshot()
      showStatus("Invalid Animation JSON")
    }
    return ok
  }

  fun toggleTimelineLoop() {
    timeline.isLooping = !timeline.isLooping
    bumpViewport()
    showStatus(if (timeline.isLooping) "Timeline Loop ON" else "Timeline Loop OFF")
  }

  fun toggleTimelineReverse() {
    timeline.isReversed = !timeline.isReversed
    bumpViewport()
    showStatus(if (timeline.isReversed) "Playback Direction: REVERSE" else "Playback Direction: FORWARD")
  }

  fun setTimelineBlendFactor(factor: Float) {
    timeline.blendFactor = factor.coerceIn(0f, 1f)
    timeline.applyToScene(_objects.value, camera, _armature.value)
    if (_armature.value != null) {
      applyArmaturePoseToSelected(autoKeyIfEnabled = false)
    } else {
      bumpViewport()
    }
  }

  fun togglePlay() {
    timeline.isPlaying = !timeline.isPlaying
    syncSimulationLoop()
  }

  fun setFrame(frame: Int) {
    timeline.currentFrame = frame.coerceIn(timeline.startFrame, timeline.endFrame)
    timeline.applyToScene(_objects.value, camera, _armature.value)
    evaluateBehaviorsForCurrentTimelineOrClock(0f, fromTimeline = true)
    selectedObject?.let { if (it.shapeKeys.isNotEmpty()) it.invalidateMeshCache() }
    if (_armature.value != null && (timeline.boneTracks.isNotEmpty() || timeline.animationLayers.isNotEmpty())) {
      applyArmaturePoseToSelected(autoKeyIfEnabled = false)
    } else {
      bumpViewport()
    }
  }

  // === PHYSICS & ADVANCED SOLVERS ===

  fun toggleRigidBody() {
    rigidBodySimulator.isRunning = !rigidBodySimulator.isRunning
    if (rigidBodySimulator.isRunning) multiRigidBodyWorld.isRunning = false
    syncSimulationLoop()
  }

  fun toggleMultiRigidBodyWorld() {
    multiRigidBodyWorld.isRunning = !multiRigidBodyWorld.isRunning
    if (multiRigidBodyWorld.isRunning) {
      rigidBodySimulator.isRunning = false
      _objects.value.forEach { if (it.type == ObjectType.MESH) multiRigidBodyWorld.ensureBody(it) }
    }
    syncSimulationLoop()
    showStatus(if (multiRigidBodyWorld.isRunning) "Multi-RigidBody World Running" else "Multi-RigidBody Paused")
  }

  fun setSelectedBodyRole(role: BodyMotionRole) {
    val obj = selectedObject ?: return
    multiRigidBodyWorld.ensureBody(obj)
    multiRigidBodyWorld.setRole(obj.id, role)
    showStatus("${obj.name} physics -> ${role.label}")
  }

  fun applyPhysicsImpulseToSelected(impulse: Vec3 = Vec3(3.2f, 5.5f, 1.5f)) {
    val obj = selectedObject ?: return
    if (multiRigidBodyWorld.isRunning) {
      multiRigidBodyWorld.ensureBody(obj)
      multiRigidBodyWorld.applyImpulse(obj.id, impulse)
    } else {
      if (!rigidBodySimulator.isRunning) rigidBodySimulator.isRunning = true
      rigidBodySimulator.position = obj.transform.position
      rigidBodySimulator.applyImpulse(impulse)
      syncSimulationLoop()
    }
    showStatus("Applied impulse to ${obj.name}")
  }

  fun setRagdollMode(mode: RagdollMode) {
    if (mode != RagdollMode.OFF && _armature.value == null) {
      generateRigPreset(RigPreset.FULL_HUMANOID)
    }
    ragdollSolver.mode = mode
    if (mode != RagdollMode.OFF && _armature.value != null) {
      ragdollSolver.initializeFromArmature(_armature.value!!)
      characterController.isActive = false
    }
    syncSimulationLoop()
    showStatus("Ragdoll: ${mode.label}")
  }

  fun setRagdollBlend(blend: Float) {
    ragdollSolver.blendFactor = blend.coerceIn(0f, 1f)
  }

  fun triggerRagdollImpulse(impulse: Vec3 = Vec3(0f, 3.5f, -5.0f)) {
    if (ragdollSolver.mode == RagdollMode.OFF) setRagdollMode(RagdollMode.FULL_BODY)
    ragdollSolver.applyBlastImpulse(impulse)
    showStatus("Applied Ragdoll Impact Impulse")
  }

  fun triggerRagdollGetUpRecovery() {
    ragdollSolver.mode = RagdollMode.OFF
    val rig = _armature.value
    if (rig != null && selectedObject != null) {
      CharacterMotionLibrary.bakeActionToTimeline(
        action = CharacterAction.GET_UP,
        obj = selectedObject!!,
        armature = rig,
        timeline = timeline,
        moveRootForward = false,
        cycles = 1
      )
      timeline.isPlaying = true
    }
    syncSimulationLoop()
    showStatus("Ragdoll Recovery -> Get-Up Animation")
  }

  fun toggleSoftBodySelected() {
    val obj = selectedObject ?: return
    val mesh = obj.mesh ?: return
    if (softBodySolver.isRunning && softBodySolver.targetObjectId == obj.id) {
      softBodySolver.isRunning = false
    } else {
      softBodySolver.bindMesh(obj.id, mesh)
      softBodySolver.isRunning = true
    }
    syncSimulationLoop()
    showStatus(if (softBodySolver.isRunning) "Soft Body Active on ${obj.name}" else "Soft Body Paused")
  }

  fun toggleHairRopeSimulation() {
    if (!hairRopeSim.isRunning) {
      hairRopeSim.reset()
      hairRopeSim.isRunning = true
      _hairPointsSnapshot.value = hairRopeSim.points.toList()
    } else {
      hairRopeSim.isRunning = false
    }
    syncSimulationLoop()
    bumpViewport()
    showStatus(if (hairRopeSim.isRunning) "Verlet Hair/Rope Sim Active" else "Hair/Rope Paused")
  }

  fun spawnAndToggleOceanWaves() {
    val existing = _objects.value.firstOrNull { it.id == activeOceanObjectId }
    if (existing == null) {
      pushUndoSnapshot()
      val oceanMesh = Primitives.createPlane(6f).apply { subdivide(3) }
      val oceanObj = SceneObject(
        id = nextUniqueId("ocean"),
        name = "Fluid_Ocean",
        type = ObjectType.MESH,
        transform = Transform3D(position = Vec3(0f, 0.1f, 0f)),
        mesh = oceanMesh,
        material = PbrMaterial(
          name = "Ocean Water",
          baseColor = Color(0xFF0288D1),
          roughness = 0.12f,
          shaderType = ShaderType.GLASS,
          alpha = 0.72f,
          ior = 1.333f
        )
      )
      activeOceanObjectId = oceanObj.id
      _objects.value = _objects.value + oceanObj
      fluidOceanSolver.targetObjectId = oceanObj.id
      fluidOceanSolver.isRunning = true
      _shadingMode.value = ShadingMode.MATERIAL_PREVIEW
    } else {
      fluidOceanSolver.targetObjectId = existing.id
      fluidOceanSolver.isRunning = !fluidOceanSolver.isRunning
    }
    syncSimulationLoop()
    showStatus(if (fluidOceanSolver.isRunning) "Fluid / Ocean Wave Solver Active" else "Ocean Waves Paused")
  }

  fun updatePhysicsWorldSettings(cfg: PhysicsWorldSettings) {
    _physicsWorldSettings.value = cfg
    particleSimulator.gravity = cfg.gravityY
    particleSimulator.windX = cfg.windForce.x
    particleSimulator.windZ = cfg.windForce.z
    particleSimulator.turbulence = cfg.turbulenceStrength
    rigidBodySimulator.windX = cfg.windForce.x * 0.5f
    clothSimulator.windForceX = cfg.windForce.x
  }

  fun bakePhysicsToTimeline() {
    val baked = PhysicsBakeCache.bakeRigidWorldToTimeline(
      objects = _objects.value,
      world = multiRigidBodyWorld,
      settings = _physicsWorldSettings.value,
      timeline = timeline,
      frameCount = 72
    )
    refreshMotionPath()
    showStatus("Baked $baked frames of Rigid Physics to Timeline")
  }

  fun bakeRagdollToTimeline() {
    val rig = _armature.value ?: return
    val baked = PhysicsBakeCache.bakeRagdollToTimeline(
      armature = rig,
      ragdoll = ragdollSolver,
      settings = _physicsWorldSettings.value,
      timeline = timeline,
      frameCount = 60
    )
    showStatus("Baked $baked frames of Ragdoll Simulation to Timeline")
  }

  fun toggleClothSimulation() {
    if (activeClothObjectId == null || _objects.value.none { it.id == activeClothObjectId }) {
      addPrimitive("cloth")
    } else {
      _hasActiveCloth.value = true
    }
    clothSimulator.isRunning = !clothSimulator.isRunning
    syncSimulationLoop()
    showStatus(if (clothSimulator.isRunning) "Cloth Simulation Running" else "Cloth Simulation Paused")
  }

  fun resetClothSimulation() {
    clothSimulator.isRunning = false
    clothSimulator.reset()
    val clothId = activeClothObjectId
    if (clothId != null) {
      val obj = _objects.value.firstOrNull { it.id == clothId }
      if (obj != null) {
        obj.mesh = clothSimulator.buildClothMesh()
        obj.invalidateMeshCache()
      } else {
        activeClothObjectId = null
        _hasActiveCloth.value = false
      }
    }
    _objects.value = _objects.value.toList()
    syncSimulationLoop()
    bumpViewport()
    showStatus("Cloth Reset to Initial Pose")
  }

  fun removeClothSimulation() {
    clothSimulator.clearCloth()
    val clothId = activeClothObjectId
    activeClothObjectId = null
    _hasActiveCloth.value = false
    if (clothId != null) {
      val remaining = _objects.value.filterNot { it.id == clothId }
      if (remaining.size != _objects.value.size) {
        _objects.value = remaining
        if (_selectedObjectId.value == clothId) {
          _selectedObjectId.value = remaining.firstOrNull { it.type == ObjectType.MESH }?.id ?: remaining.firstOrNull()?.id
        }
        _selectedObjectIds.value = _selectedObjectIds.value - clothId
      }
    }
    syncSimulationLoop()
    bumpViewport()
    showStatus("Cloth Simulation Removed")
  }

  fun toggleLegacyParticles() {
    val nextState = !particleSimulator.isEmitting
    if (nextState) {
      val owner = selectedObject
      particleSimulator.assignedObjectId = owner?.id
      particleSimulator.emitterPosition = owner?.transform?.position ?: Vec3(0f, 1.5f, 0f)
      particleSimulator.isEmitting = true
    } else {
      particleSimulator.clearAll()
      _particlesSnapshot.value = emptyList()
    }
    syncSimulationLoop()
    bumpViewport()
    showStatus(if (particleSimulator.isEmitting) "Particles Emitting (${particleSimulator.preset.label})" else "Particles Stopped")
  }

  fun setParticlePreset(preset: ParticlePreset) {
    particleSimulator.preset = preset
    particleSimulator.reset()
    _particlesSnapshot.value = emptyList()
    syncSimulationLoop()
    bumpViewport()
    showStatus("Particles: ${preset.label}")
  }

  fun setWindStrength(windX: Float) {
    updatePhysicsWorldSettings(_physicsWorldSettings.value.copy(windForce = _physicsWorldSettings.value.windForce.copy(x = windX)))
  }

  fun resetPhysics() {
    rigidBodySimulator.reset()
    rigidBodySimulator.isRunning = false
    multiRigidBodyWorld.isRunning = false
    multiRigidBodyWorld.reset(_objects.value)
    ragdollSolver.reset()
    softBodySolver.reset(_objects.value.firstOrNull { it.id == softBodySolver.targetObjectId }?.mesh)
    hairRopeSim.isRunning = false
    hairRopeSim.reset()
    _hairPointsSnapshot.value = emptyList()
    fluidOceanSolver.reset()
    val vfxWaterObj = _objects.value.firstOrNull { it.id == fluidWaterSimulator.targetObjectId }
    fluidWaterSimulator.reset(vfxWaterObj)
    volumetricFireSmoke.reset()
    advancedParticles.reset()
    weatherSimulator.reset()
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
    publishVfxSnapshot()
    refreshVfxCacheSummary()
    syncSimulationLoop()
    bumpViewport()
  }

  // === PHOTOREALISTIC VFX ENGINE & RENDER QUEUE ===

  private fun publishVfxSnapshot() {
    _vfxSnapshot.value = VfxSceneSnapshot(
      fluidWater = fluidWaterSimulator,
      fireSmoke = volumetricFireSmoke,
      advancedParticles = advancedParticles.particles.toList(),
      legacyParticles = _particlesSnapshot.value,
      weather = weatherSimulator,
      renderTimeSec = vfxSimClockSec
    )
  }

  private fun refreshVfxCacheSummary() {
    _vfxCacheSummary.value = VfxCacheSummary(
      fluidBakedFrames = fluidWaterSimulator.bakedFrameCount,
      fireSmokeBakedFrames = volumetricFireSmoke.bakedFrameCount,
      particleBakedFrames = advancedParticles.bakedFrameCount,
      estimatedRamMb = fluidWaterSimulator.estimatedCacheMb() +
        volumetricFireSmoke.estimatedCacheMb() +
        advancedParticles.estimatedCacheMb()
    )
  }

  fun spawnOrToggleVfxWater(mode: WaterFlowMode) {
    val existing = _objects.value.firstOrNull { it.id == fluidWaterSimulator.targetObjectId }
    val modeChanged = fluidWaterSimulator.mode != mode
    fluidWaterSimulator.mode = mode

    if (existing == null) {
      pushUndoSnapshot()
      fluidWaterSimulator.setResolution(_worldSettings.value.vfxRenderConfig.simulationResolution)
      val waterObj = SceneObject(
        id = nextUniqueId("water"),
        name = "VFX Fluid Water",
        type = ObjectType.MESH,
        transform = Transform3D(position = Vec3(0f, fluidWaterSimulator.baseHeightY, 0f)),
        mesh = fluidWaterSimulator.buildWaterMesh(),
        material = PbrMaterial(
          name = "Photoreal Water BSDF",
          baseColor = Color(0xFF0E7490),
          metallic = 0.04f,
          roughness = 0.05f,
          specular = 0.92f,
          alpha = 0.72f,
          shaderType = ShaderType.WATER,
          ior = 1.333f,
          transmission = 0.92f,
          fresnelStrength = 0.92f,
          causticsStrength = 0.85f
        )
      )
      fluidWaterSimulator.targetObjectId = waterObj.id
      fluidWaterSimulator.isRunning = true
      _objects.value = _objects.value + waterObj
      if (_shadingMode.value == ShadingMode.SOLID || _shadingMode.value == ShadingMode.WIREFRAME) {
        _shadingMode.value = ShadingMode.MATERIAL_PREVIEW
      }
      fluidWaterSimulator.injectSplash(waterObj.transform.position, 0.55f, waterObj.transform.position)
      showStatus("Spawned ${mode.label} Simulation")
    } else {
      fluidWaterSimulator.isRunning = if (modeChanged) true else !fluidWaterSimulator.isRunning
      showStatus(if (fluidWaterSimulator.isRunning) "Fluid Water: ${mode.label}" else "Fluid Water Paused")
    }
    publishVfxSnapshot()
    syncSimulationLoop()
    bumpViewport()
  }

  fun triggerWaterSplashImpulse() {
    if (_objects.value.none { it.id == fluidWaterSimulator.targetObjectId }) {
      spawnOrToggleVfxWater(fluidWaterSimulator.mode)
    }
    val waterObj = _objects.value.firstOrNull { it.id == fluidWaterSimulator.targetObjectId }
    val waterPos = waterObj?.transform?.position ?: Vec3(0f, fluidWaterSimulator.baseHeightY, 0f)
    val splashPos = selectedObject?.takeIf { it.id != fluidWaterSimulator.targetObjectId }?.transform?.position ?: waterPos
    fluidWaterSimulator.isRunning = true
    fluidWaterSimulator.injectSplash(splashPos, 0.85f, waterPos)
    publishVfxSnapshot()
    syncSimulationLoop()
    bumpViewport()
    showStatus("Water Splash Impulse Triggered")
  }

  fun toggleFireSmoke(fireOn: Boolean, smokeOn: Boolean) {
    val owner = selectedObject?.takeIf { it.id != fluidWaterSimulator.targetObjectId }
    if (owner != null) {
      volumetricFireSmoke.assignedObjectId = owner.id
      volumetricFireSmoke.emitterPosition = owner.transform.position.copy(y = (owner.transform.position.y - 0.1f).coerceAtLeast(0.15f))
    } else if (!fireOn && !smokeOn) {
      volumetricFireSmoke.assignedObjectId = null
    }
    volumetricFireSmoke.fireEnabled = fireOn
    volumetricFireSmoke.smokeEnabled = smokeOn
    volumetricFireSmoke.isRunning = fireOn || smokeOn
    if (_shadingMode.value == ShadingMode.SOLID) {
      _shadingMode.value = ShadingMode.MATERIAL_PREVIEW
    }
    publishVfxSnapshot()
    syncSimulationLoop()
    bumpViewport()
    showStatus(
      when {
        fireOn && smokeOn -> "Volumetric Fire & Smoke Active"
        fireOn -> "Volumetric Fire Active"
        smokeOn -> "Volumetric Smoke Plume Active"
        else -> "Fire & Smoke Paused"
      }
    )
  }

  fun toggleAdvancedParticles(type: VfxParticleType) {
    val owner = selectedObject?.takeIf { it.id != fluidWaterSimulator.targetObjectId }
    if (owner != null) {
      advancedParticles.assignedObjectId = owner.id
      advancedParticles.emitterPosition = owner.transform.position + Vec3(0f, 0.4f, 0f)
    }
    if (advancedParticles.activeType != type) {
      advancedParticles.activeType = type
      advancedParticles.isRunning = true
    } else {
      advancedParticles.isRunning = !advancedParticles.isRunning
      if (!advancedParticles.isRunning) {
        advancedParticles.assignedObjectId = null
      }
    }
    publishVfxSnapshot()
    syncSimulationLoop()
    bumpViewport()
    showStatus(if (advancedParticles.isRunning) "Particles Active: ${type.label}" else "Particles Paused")
  }

  fun selectWeatherPreset(preset: com.example.physics.WeatherPreset) {
    weatherSimulator.applyPreset(preset)
    if (preset != com.example.physics.WeatherPreset.CLEAR && _shadingMode.value == ShadingMode.SOLID) {
      _shadingMode.value = ShadingMode.MATERIAL_PREVIEW
    }
    publishVfxSnapshot()
    syncSimulationLoop()
    bumpViewport()
    showStatus("Weather: ${preset.label}")
  }

  fun bakeAllVfxSimulations() {
    viewModelScope.launch {
      _isBusy.value = true
      withContext(Dispatchers.Default) {
        val waterObj = _objects.value.firstOrNull { it.id == fluidWaterSimulator.targetObjectId }
        if (waterObj != null || fluidWaterSimulator.isRunning) {
          fluidWaterSimulator.bakeSimulation(_objects.value, waterObj, frameCount = 60)
        }
        if (volumetricFireSmoke.isRunning || volumetricFireSmoke.cells.isNotEmpty() || _workspace.value == WorkspaceTab.VFX) {
          volumetricFireSmoke.bakeFrames(_objects.value, frameCount = 60)
        }
        if (advancedParticles.isRunning || advancedParticles.particles.isNotEmpty() || _workspace.value == WorkspaceTab.VFX) {
          advancedParticles.bakeFrames(_objects.value, fluidWaterSimulator, frameCount = 60)
        }
      }
      refreshVfxCacheSummary()
      publishVfxSnapshot()
      bumpViewport()
      _isBusy.value = false
      showStatus("Baked 60 frames of VFX simulation cache")
    }
  }

  fun scrubVfxCachedFrame(frameIndex: Int) {
    val waterObj = _objects.value.firstOrNull { it.id == fluidWaterSimulator.targetObjectId }
    fluidWaterSimulator.scrubCachedFrame(frameIndex, waterObj)
    volumetricFireSmoke.scrubCachedFrame(frameIndex)
    advancedParticles.scrubCachedFrame(frameIndex)
    vfxSimClockSec = frameIndex / 30f
    publishVfxSnapshot()
    bumpViewport()
  }

  fun clearAllVfxCaches() {
    fluidWaterSimulator.clearCache()
    volumetricFireSmoke.clearCache()
    advancedParticles.clearCache()
    refreshVfxCacheSummary()
    showStatus("Cleared VFX bake cache")
  }

  fun resetAllVfx() {
    val waterObj = _objects.value.firstOrNull { it.id == fluidWaterSimulator.targetObjectId }
    fluidWaterSimulator.reset(waterObj)
    volumetricFireSmoke.reset()
    advancedParticles.reset()
    weatherSimulator.reset()
    clearAllVfxCaches()
    publishVfxSnapshot()
    syncSimulationLoop()
    bumpViewport()
    showStatus("Reset all VFX simulations")
  }

  fun enqueueRenderJob(fileName: String, width: Int, height: Int) {
    val job = RenderQueueItem(
      id = nextUniqueId("rq"),
      fileName = fileName,
      width = width,
      height = height,
      qualityTier = _worldSettings.value.vfxQualityTier,
      status = RenderJobStatus.QUEUED
    )
    _renderQueue.value = _renderQueue.value + job
    showStatus("Queued $fileName (${job.qualityTier.badge})")
  }

  fun processRenderQueue(context: Context) {
    val pending = _renderQueue.value.filter { it.status == RenderJobStatus.QUEUED }
    if (pending.isEmpty()) return
    viewModelScope.launch {
      _isBusy.value = true
      var doneCount = 0
      for (job in pending) {
        _renderQueue.value = _renderQueue.value.map {
          if (it.id == job.id) it.copy(status = RenderJobStatus.RENDERING) else it
        }
        val tierCfg = VfxRenderConfig.forTier(job.qualityTier, _worldSettings.value.lowMemoryMode)
        val renderCam = getRenderCameraSnapshot(useActiveSceneCamera = true)
        val ok = FileExportHelper.renderSceneToPng(
          context = context,
          objects = _objects.value,
          camera = renderCam,
          worldSettings = _worldSettings.value.copy(vfxQualityTier = job.qualityTier, vfxRenderConfig = tierCfg),
          width = job.width,
          height = job.height,
          fileName = job.fileName,
          vfx = _vfxSnapshot.value
        )
        if (ok) doneCount++
        _renderQueue.value = _renderQueue.value.map {
          if (it.id == job.id) it.copy(status = if (ok) RenderJobStatus.COMPLETED else RenderJobStatus.FAILED) else it
        }
      }
      _isBusy.value = false
      showStatus("Processed render queue ($doneCount/${pending.size} saved)")
    }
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
    val sel = selectedObject
    if (sel != null) {
      val children = _objects.value.filter { it.parentId == sel.id }
      if (children.isNotEmpty()) {
        return@withContext ModelIO.exportSceneToGlbBytes(listOf(sel) + children, timeline)
      }
    }
    val obj = sel ?: SceneObject("empty", "Empty", mesh = Primitives.createCube(1f))
    ModelIO.exportToGlbBytes(obj, timeline)
  }

  fun importModelFromUri(context: Context, uri: Uri) {
    viewModelScope.launch {
      _isBusy.value = true
      try {
        val displayName = resolveFileName(context, uri) ?: "Imported_Model"
        val lower = displayName.lowercase()
        val rawBytes = withContext(Dispatchers.IO) {
          context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("Cannot open selected file")
        }

        if (lower.endsWith(".glb") || lower.endsWith(".gltf")) {
          val bundle = withContext(Dispatchers.Default) {
            ModelIO.importGlbScene(rawBytes, displayName)
          }
          if (!bundle.report.isSuccess || bundle.objects.isEmpty()) {
            _lastGlbImportReport.value = bundle.report
            showStatus(bundle.report.error ?: "No valid 3D geometry found in $displayName")
            return@launch
          }
          pushUndoSnapshot()
          val mappedObjects = bundle.objects.map { src ->
            src.copy(
              id = nextUniqueId("imp"),
              material = src.material
            )
          }
          _objects.value = _objects.value + mappedObjects
          var activeRig: Armature? = null
          if (bundle.armature != null) {
            val origIdToMappedId = bundle.objects.indices.associate { idx ->
              bundle.objects[idx].id to mappedObjects[idx].id
            }
            val mappedTargets = bundle.armature.allTargetObjectIds()
              .mapNotNull { origIdToMappedId[it] }
              .ifEmpty { mappedObjects.map { it.id } }
            val rigged = bundle.armature.apply { setTargetObjects(mappedTargets) }
            mappedObjects.forEach { mo ->
              mo.mesh?.let { poseRestMeshes[mo.id] = it.clone() }
            }
            _armature.value = rigged
            _selectedBoneId.value = rigged.bones.firstOrNull()?.id
            activeRig = rigged
          }
          // Apply imported glTF keyframe animations onto IN3D Timeline tracks (including per-bone tracks)
          if (bundle.animationChannels.isNotEmpty()) {
            var maxFrame = timeline.endFrame
            val rootBoneId = activeRig?.bones?.firstOrNull { it.parentId == null }?.id
            for (ch in bundle.animationChannels) {
              val bId = ch.targetBoneId
              if (bId != null && activeRig != null) {
                for (kf in ch.keyframes) {
                  if (kf.prop == AnimProp.ROT_X || kf.prop == AnimProp.ROT_Y || kf.prop == AnimProp.ROT_Z) {
                    timeline.getOrCreateBoneTrack(bId, kf.prop).insert(kf.frame, kf.value)
                  } else if (bId == rootBoneId && (kf.prop == AnimProp.LOC_X || kf.prop == AnimProp.LOC_Y || kf.prop == AnimProp.LOC_Z)) {
                    timeline.boneRootOffsetTracks.getOrPut(kf.prop) { AnimationTrack(kf.prop) }.insert(kf.frame, kf.value)
                  }
                  if (kf.frame > maxFrame) maxFrame = kf.frame
                }
              } else {
                val targetObj = mappedObjects.getOrNull(ch.targetObjectIndex) ?: mappedObjects.first()
                for (kf in ch.keyframes) {
                  timeline.getOrCreateTrack(targetObj.id, kf.prop).insert(kf.frame, kf.value)
                  if (kf.frame > maxFrame) maxFrame = kf.frame
                }
              }
            }
            timeline.endFrame = maxFrame
            timeline.keyframeRevision++
          }
          val skinnedCount = mappedObjects.count { mo -> mo.mesh?.vertices?.any { v -> v.boneWeights.isNotEmpty() } == true }
          val rigMsg = "Loaded '$displayName': ${mappedObjects.size} parts ($skinnedCount skinned), ${activeRig?.bones?.size ?: 0} bones, ${bundle.animationChannels.size} anim channels"
          Log.i("StudioViewModel", rigMsg)
          DiagnosticLogger.info(LogCategory.IO, "StudioViewModel", rigMsg)
          _lastGlbImportReport.value = bundle.report
          selectObject(mappedObjects.first())
          focusSelectedObject()
          _shadingMode.value = ShadingMode.MATERIAL_PREVIEW
          val animNote = if (bundle.animationChannels.isNotEmpty()) " + ${bundle.animationChannels.size} anim tracks" else ""
          val boneNote = if (activeRig != null) " + ${activeRig.bones.size} bones" else ""
          showStatus("Imported ${mappedObjects.size} part(s) (${bundle.report.triangleCount} tris$boneNote$animNote)")
        } else {
          val mesh = withContext(Dispatchers.Default) {
            when {
              lower.endsWith(".stl") -> ModelIO.importFromStlBytes(rawBytes)
              lower.endsWith(".ply") -> ModelIO.importFromPly(rawBytes.toString(Charsets.UTF_8))
              lower.endsWith(".svg") -> ModelIO.importFromSvg(rawBytes.toString(Charsets.UTF_8))
              else -> ModelIO.importFromObj(rawBytes.toString(Charsets.UTF_8))
            }
          }
          if (mesh.vertices.isEmpty() || mesh.faces.isEmpty()) {
            showStatus("No valid 3D geometry found in $displayName")
            return@launch
          }
          pushUndoSnapshot()
          val cleanName = displayName.substringBeforeLast('.').ifBlank { "Imported_Mesh" }
          val isOpenSurface = ModelIO.hasOpenBoundaryEdges(mesh)
          val newObj = SceneObject(
            id = nextUniqueId("imp"),
            name = cleanName,
            type = ObjectType.MESH,
            mesh = mesh,
            material = PbrMaterial(name = "${cleanName}_Mat", baseColor = Color(0xFFB0BEC5), doubleSided = isOpenSurface)
          )
          _objects.value = _objects.value + newObj
          selectObject(newObj)
          focusSelectedObject()
          showStatus("Imported $cleanName (${mesh.faces.size} faces)")
        }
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
      com.example.ecosystem.AssetCategory.HDRI -> {
        val preset = if (item.id.contains("sunset")) HdriPreset.SUNSET_GOLDEN else HdriPreset.STUDIO_NEUTRAL
        updateWorldSettings(_worldSettings.value.copy(hdriPreset = preset))
        _shadingMode.value = ShadingMode.RENDERED
        showStatus("Applied ${item.title}")
      }
      com.example.ecosystem.AssetCategory.MATERIALS -> {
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
      runCatching {
        val appContext = context.applicationContext
        val repo = ensureRoomObserver(appContext)
        val diskList = withContext(Dispatchers.IO) {
          ProjectRepository.listProjects(appContext)
        }
        if (diskList.isNotEmpty()) {
          withContext(Dispatchers.IO) {
            runCatching { repo.syncProjectSummaries(diskList) }
          }
        }
        refreshStorageStats(appContext)
      }
    }
  }

  fun saveProject(context: Context, projectName: String = _currentProjectName.value) {
    viewModelScope.launch {
      _isBusy.value = true
      val appContext = context.applicationContext
      val repo = ensureRoomObserver(appContext)
      val res = ProjectRepository.saveProject(
        context = appContext,
        projectName = projectName,
        objects = _objects.value,
        selectedObjectId = _selectedObjectId.value,
        worldSettings = _worldSettings.value,
        camera = camera,
        armature = _armature.value,
        sceneCameras = _sceneCameras.value,
        activeCameraId = _activeCameraId.value,
        textLayers = _textLayers.value,
        stickerLayers = _stickerLayers.value,
        videoEditorJson = videoEditorEngine.toJsonString(),
        timelineJson = timeline.toJsonObject().toString(),
        motionPathsJson = serializeMotionPathsJson(),
        behaviorsJson = serializeBehaviorsJson(),
        compositorJson = compositorGraph.toJsonObject().toString()
      )
      res.onSuccess { savedName ->
        _currentProjectName.value = savedName
        sessionCreatedProjectNames.add(savedName)
        val summaries = ProjectRepository.listProjects(appContext)
        withContext(Dispatchers.IO) {
          if (summaries.isNotEmpty()) {
            runCatching { repo.syncProjectSummaries(summaries) }
          }
          summaries.firstOrNull { it.projectName == savedName }?.let { summary ->
            runCatching { repo.saveProjectMetadata(summary, _worldSettings.value.vfxQualityTier.name) }
          }
        }
        ProjectRepository.clearAutosave(appContext)
        refreshStorageStats(appContext)
        val uid = AuthManager.currentUser?.uid
        if (uid != null) {
          val cloudRes = syncProjectSnapshotToCloud(appContext, uid, savedName)
          cloudRes.onSuccess {
            showStatus("Saved locally & synced to cloud: $savedName")
          }.onFailure {
            showStatus("Saved locally ($savedName); cloud sync deferred")
          }
        } else {
          showStatus("Saved project: $savedName")
        }
      }.onFailure { err ->
        showStatus("Save failed: ${err.message ?: "Unknown error"}")
      }
      _isBusy.value = false
    }
  }

  fun startCloudProjectObserver(context: Context, uid: String) {
    val appCtx = context.applicationContext
    cloudObserverJob?.cancel()
    _cloudSyncError.value = null
    cloudObserverJob = viewModelScope.launch {
      try {
        CloudProjectRepository.observeUserProjects(appCtx, uid).collect { list ->
          _cloudProjects.value = list
          _cloudSyncError.value = null
        }
      } catch (e: CancellationException) {
        throw e
      } catch (t: Throwable) {
        _cloudSyncError.value = t.message ?: "Cloud sync offline"
      }
    }
  }

  fun stopCloudProjectObserver() {
    cloudObserverJob?.cancel()
    cloudObserverJob = null
    _cloudProjects.value = emptyList()
    _cloudSyncError.value = null
  }

  fun signOutAccount(context: Context) {
    AuthManager.signOut(context.applicationContext) {
      stopCloudProjectObserver()
    }
    showStatus("Signed out of cloud account")
  }

  private suspend fun syncProjectSnapshotToCloud(
    appContext: Context,
    uid: String,
    projectName: String
  ): Result<CloudProjectRecord> {
    val objs = _objects.value
    val totalFaces = objs.sumOf { it.getActiveMesh()?.faces?.size ?: 0 }
    val rawJson = ProjectRepository.serializeSceneToJsonString(
      projectName = projectName,
      objects = objs,
      selectedObjectId = _selectedObjectId.value,
      worldSettings = _worldSettings.value,
      camera = camera,
      armature = _armature.value,
      sceneCameras = _sceneCameras.value,
      activeCameraId = _activeCameraId.value,
      textLayers = _textLayers.value,
      stickerLayers = _stickerLayers.value,
      videoEditorJson = videoEditorEngine.toJsonString(),
      timelineJson = timeline.toJsonObject().toString(),
      motionPathsJson = serializeMotionPathsJson(),
      behaviorsJson = serializeBehaviorsJson(),
      compositorJson = compositorGraph.toJsonObject().toString()
    )
    return CloudProjectRepository.saveCloudProject(
      context = appContext,
      uid = uid,
      projectName = projectName,
      objectCount = objs.size,
      totalFaces = totalFaces,
      rawSceneJson = rawJson
    )
  }

  fun saveCurrentProjectToCloud(context: Context, projectName: String = _currentProjectName.value) {
    val uid = AuthManager.currentUser?.uid
    if (uid == null) {
      showStatus("Sign in with Google to save projects to Cloud Sync")
      return
    }
    viewModelScope.launch {
      _isCloudSyncing.value = true
      _cloudSyncError.value = null
      val res = syncProjectSnapshotToCloud(context.applicationContext, uid, projectName)
      res.onSuccess { record ->
        showStatus("Synced '${record.projectName}' to Google Cloud")
      }.onFailure { err ->
        _cloudSyncError.value = err.message
        showStatus("Cloud sync failed: ${err.message ?: "Unknown error"}")
      }
      _isCloudSyncing.value = false
    }
  }

  fun loadCloudProject(context: Context, record: CloudProjectRecord, onLoaded: () -> Unit = {}) {
    viewModelScope.launch {
      _isBusy.value = true
      val decoded = runCatching { CloudProjectRepository.decodeScenePayloadFromCloud(record.sceneJson) }
        .getOrElse {
          showStatus("Failed to decode cloud project: ${it.message}")
          _isBusy.value = false
          return@launch
        }
      val res = ProjectRepository.deserializeSceneFromJsonString(context.applicationContext, decoded)
      res.onSuccess { loaded ->
        applyLoadedProjectData(loaded)
        showStatus("Loaded from Cloud: ${loaded.projectName}")
        onLoaded()
      }.onFailure { err ->
        showStatus("Cloud load failed: ${err.message ?: "Invalid project payload"}")
      }
      _isBusy.value = false
    }
  }

  fun deleteCloudProject(context: Context, record: CloudProjectRecord) {
    val uid = AuthManager.currentUser?.uid ?: return
    viewModelScope.launch {
      val res = CloudProjectRepository.deleteCloudProject(context.applicationContext, uid, record.id)
      res.onSuccess {
        showStatus("Deleted '${record.projectName}' from cloud")
      }.onFailure { err ->
        showStatus("Cloud delete failed: ${err.message ?: "Error"}")
      }
    }
  }

  private fun applyLoadedProjectData(loaded: LoadedProjectData) {
    pushUndoSnapshot("Load ${loaded.projectName}")
    _currentProjectName.value = loaded.projectName
    sessionCreatedProjectNames.add(loaded.projectName)
    _objects.value = loaded.objects
    val loadedPrimaryId = loaded.selectedObjectId ?: loaded.objects.firstOrNull()?.id
    _selectedObjectId.value = loadedPrimaryId
    _selectedObjectIds.value = listOfNotNull(loadedPrimaryId).toSet()
    loaded.objects.forEach { it.isSelected = (it.id == loadedPrimaryId) }
    _worldSettings.value = loaded.worldSettings
    _armature.value = loaded.armature
    _selectedBoneId.value = loaded.armature?.bones?.firstOrNull { it.isSelected }?.id
    if (loaded.sceneCameras.isNotEmpty()) {
      _sceneCameras.value = loaded.sceneCameras
      _activeCameraId.value = loaded.activeCameraId ?: loaded.sceneCameras.first().id
    }
    if (loaded.textLayers.isNotEmpty()) {
      _textLayers.value = loaded.textLayers
    }
    _stickerLayers.value = loaded.stickerLayers
    loaded.timelineJson?.let { runCatching { timeline.loadFromJsonObject(JSONObject(it)) } }
    restoreMotionPathsJson(loaded.motionPathsJson)
    restoreBehaviorsJson(loaded.behaviorsJson)
    loaded.compositorJson?.let {
      runCatching { compositorGraph.fromJsonObject(JSONObject(it)) }
      _compositorRevision.value++
    }
    loaded.videoEditorJson?.let { videoEditorEngine.loadFromJsonString(it) }
    camera.isCameraViewActive = false
    camera.distance = loaded.cameraDistance
    camera.azimuth = loaded.cameraAzimuth
    camera.elevation = loaded.cameraElevation
    camera.target = loaded.cameraTarget
    camera.isOrthographic = loaded.cameraOrtho
    poseRestMeshes.clear()
    refreshMotionPath()
    bumpViewport()
    syncSimulationLoop()
  }

  fun loadProject(context: Context, fileName: String, onLoaded: () -> Unit = {}) {
    viewModelScope.launch {
      _isBusy.value = true
      val res = ProjectRepository.loadProject(context, fileName)
      res.onSuccess { loaded ->
        applyLoadedProjectData(loaded)
        showStatus("Loaded project: ${loaded.projectName}")
        onLoaded()
      }.onFailure { err ->
        showStatus("Load failed: ${err.message ?: "Corrupted project"}")
      }
      _isBusy.value = false
    }
  }

  fun toggleProjectPinned(context: Context, fileName: String, pinned: Boolean) {
    viewModelScope.launch {
      val appContext = context.applicationContext
      val repo = ensureRoomObserver(appContext)
      withContext(Dispatchers.IO) {
        runCatching { repo.toggleProjectPinned(fileName, pinned) }
      }
      showStatus(if (pinned) "Pinned project" else "Unpinned project")
    }
  }

  fun deleteSavedProject(context: Context, fileName: String) {
    viewModelScope.launch {
      val appContext = context.applicationContext
      val repo = ensureRoomObserver(appContext)
      withContext(Dispatchers.IO) {
        runCatching { ProjectRepository.deleteProject(appContext, fileName) }
        runCatching { repo.deleteProjectMetadata(fileName) }
      }
      refreshStorageStats(appContext)
      showStatus("Deleted saved project")
    }
  }

  // === DESTRUCTION PHYSICS ===

  fun fractureSelectedObject(
    preset: DestructionPreset,
    fragCount: Int,
    impactPoint: Vec3,
    impactForce: Float
  ) {
    val target = selectedObject ?: return
    pushUndoSnapshot()
    val cfg = FractureConfig(
      fragmentCount = fragCount,
      impactPoint = impactPoint,
      impactForce = Vec3(0f, impactForce * 0.2f, impactForce * 0.4f),
      fragmentSpread = preset.debrisSpeed,
      massPerFrag = preset.massPerFragment,
      bounciness = preset.bounciness,
      friction = preset.friction
    )
    val updated = DestructionPhysicsEngine.executeFracture(
      sourceObject = target,
      config = cfg,
      world = multiRigidBodyWorld,
      currentObjects = _objects.value
    )
    _objects.value = updated
    _selectedObjectId.value = updated.firstOrNull()?.id
    syncSimulationLoop()
    bumpViewport()
    showStatus("Fractured ${target.name} (${preset.label})")
  }

  fun triggerCharacterDestructionImpact(
    charObj: SceneObject,
    targetObj: SceneObject,
    preset: DestructionPreset,
    isKick: Boolean
  ) {
    pushUndoSnapshot()
    val updated = DestructionPhysicsEngine.triggerCharacterImpact(
      character = charObj,
      target = targetObj,
      preset = preset,
      world = multiRigidBodyWorld,
      currentObjects = _objects.value
    )
    _objects.value = updated
    syncSimulationLoop()
    bumpViewport()
    showStatus("${charObj.name} ${if (isKick) "kicked" else "punched"} ${targetObj.name}!")
  }

  // === VIEWPORT RECORDING & CAPTURES ===

  fun startRecording(context: Context, config: RecordingConfig) {
    _recordingConfig.value = config
    viewModelScope.launch {
      val renderW = minOf(config.resolution.width, 960)
      val renderH = minOf(config.resolution.height, 540)
      val started = viewportRecorder.startRecording(
        context = context,
        config = config,
        baseName = _currentProjectName.value,
        frameProvider = {
          val renderCam = getRenderCameraSnapshot(useActiveSceneCamera = config.useActiveCamera)
          VfxRenderEngine.renderSceneToBitmap(
            objects = _objects.value,
            camera = renderCam,
            worldSettings = _worldSettings.value,
            requestedWidth = renderW,
            requestedHeight = renderH,
            vfx = _vfxSnapshot.value
          )
        }
      )
      _recordingSessionState.value = viewportRecorder.getSessionState()
      if (started) {
        syncSimulationLoop()
        showStatus("Recording started (${config.resolution.label} @ ${config.fps}fps)")
      } else {
        showStatus(_recordingSessionState.value.lastError ?: "Failed to start recording")
      }
    }
  }

  fun pauseRecording() {
    viewportRecorder.pauseRecording()
    _recordingSessionState.value = viewportRecorder.getSessionState()
  }

  fun resumeRecording() {
    viewportRecorder.resumeRecording()
    _recordingSessionState.value = viewportRecorder.getSessionState()
  }

  fun cancelRecording() {
    viewModelScope.launch {
      viewportRecorder.cancelRecording()
      _recordingSessionState.value = viewportRecorder.getSessionState()
      syncSimulationLoop()
      showStatus("Recording discarded")
    }
  }

  fun stopRecording(context: Context) {
    viewModelScope.launch {
      _recordingSessionState.value = _recordingSessionState.value.copy(isFinalizing = true)
      val saved = viewportRecorder.stopRecording(context)
      _recordingSessionState.value = viewportRecorder.getSessionState()
      _savedRecordings.value = viewportRecorder.getSavedRecordings(context)
      syncSimulationLoop()
      if (saved != null && !saved.isPendingRetry) {
        showStatus("Saved MP4 to ${saved.storageLocation}/${saved.fileName}")
      } else {
        showStatus(_recordingSessionState.value.lastError ?: "Recording failed to finalize")
      }
    }
  }

  fun retrySavePendingRecording(context: Context) {
    viewModelScope.launch {
      val saved = viewportRecorder.retrySavePending(context)
      _recordingSessionState.value = viewportRecorder.getSessionState()
      _savedRecordings.value = viewportRecorder.getSavedRecordings(context)
      if (saved != null && !saved.isPendingRetry) {
        showStatus("Saved MP4 to ${saved.storageLocation}/${saved.fileName}")
      } else {
        showStatus("Retry failed — check available storage")
      }
    }
  }

  fun takeHighResScreenshot(context: Context) {
    viewModelScope.launch {
      _isBusy.value = true
      val renderCam = getRenderCameraSnapshot(useActiveSceneCamera = true)
      val item = viewportRecorder.takeHighResScreenshot(
        context = context,
        objects = _objects.value,
        camera = renderCam,
        worldSettings = _worldSettings.value,
        baseName = _currentProjectName.value
      )
      _savedRecordings.value = viewportRecorder.getSavedRecordings(context)
      _isBusy.value = false
      if (item != null) {
        showStatus("Screenshot captured: ${item.fileName}")
      } else {
        showStatus("Screenshot capture failed")
      }
    }
  }

  fun refreshRecordings(context: Context) {
    _savedRecordings.value = viewportRecorder.getSavedRecordings(context)
  }

  fun deleteRecording(context: Context, item: RecordedItem) {
    if (viewportRecorder.deleteRecording(context, item)) {
      _savedRecordings.value = viewportRecorder.getSavedRecordings(context)
      showStatus("Deleted ${item.fileName}")
    }
  }

  fun renameRecording(context: Context, item: RecordedItem, newName: String) {
    if (viewportRecorder.renameRecording(context, item, newName)) {
      _savedRecordings.value = viewportRecorder.getSavedRecordings(context)
      showStatus("Renamed capture")
    }
  }

  fun openUpdateCenter(context: Context) {
    AutoUpdateManager.loadPreferences(context)
    _showUpdateCenter.value = true
  }

  fun closeUpdateCenter() {
    _showUpdateCenter.value = false
  }

  fun checkForUpdates(context: Context, force: Boolean = false, customUrl: String? = null) {
    viewModelScope.launch {
      AutoUpdateManager.loadPreferences(context)
      if (!customUrl.isNullOrBlank()) {
        AutoUpdateManager.setUpdateServerUrl(context, customUrl)
      }
      if (force) {
        _showUpdateCenter.value = true
      }
      val info = AutoUpdateManager.checkForUpdates(context, customUrl = customUrl, forceShow = force)
      if (info != null) {
        if (force) {
          _showUpdateCenter.value = false
          showStatus("New update v${info.versionName} available!")
        }
      } else if (force) {
        val state = AutoUpdateManager.checkState.value
        val msg = state.errorMessage ?: state.statusMessage
        if (!msg.isNullOrBlank()) showStatus(msg)
      }
    }
  }

  fun resetUpdateServerUrl(context: Context) {
    AutoUpdateManager.resetUpdateServerUrl(context)
    showStatus("Reset update server URL to default")
  }

  fun startUpdateDownload(context: Context, info: AppUpdateInfo) {
    AutoUpdateManager.startDownloadingUpdate(context, info)
  }

  fun triggerInstall(context: Context, apkFile: File) {
    val result = AutoUpdateManager.triggerInstall(context, apkFile)
    when (result) {
      InstallTriggerResult.LAUNCHED -> showStatus("Android package installer launched")
      InstallTriggerResult.NEEDS_PERMISSION -> showStatus("Allow install permission for IN3D Ultimate in Settings")
      InstallTriggerResult.FAILED -> showStatus("Could not launch installer for ${apkFile.name}")
    }
  }

  fun installLocalApk(context: Context, uri: Uri) {
    AutoUpdateManager.installLocalApkUri(context, uri)
    showStatus("Staging selected APK update...")
  }

  fun cancelUpdateDownload() {
    AutoUpdateManager.cancelDownload()
  }

  fun deferUpdate(context: Context) {
    AutoUpdateManager.deferUpdate(context)
  }

  fun dismissUpdate() {
    AutoUpdateManager.dismissUpdate()
  }

  fun setAutoUpdateCheck(context: Context, enabled: Boolean) {
    AutoUpdateManager.setAutoCheck(context, enabled)
  }

  fun setWifiOnlyDownload(context: Context, wifiOnly: Boolean) {
    AutoUpdateManager.setWifiOnly(context, wifiOnly)
  }

  fun resetScene() {
    pushUndoSnapshot("New Scene")
    timeline.clearAll()
    _motionPaths.value = emptyList()
    _behaviorConfigs.value = emptyList()
    _isBehaviorLivePlaying.value = false
    compositorGraph.resetDefault()
    _compositorRevision.value++
    behaviorClockSec = 0f
    characterController.isActive = false
    _weightPaintMode.value = false
    _armature.value = null
    _selectedBoneId.value = null
    poseRestMeshes.clear()
    _sceneCameras.value = listOf(SceneCameraItem("cam_main", "Main Camera", isActive = true))
    _activeCameraId.value = "cam_main"
    camera.isCameraViewActive = false
    ragdollSolver.reset()
    multiRigidBodyWorld.isRunning = false
    multiRigidBodyWorld.bodies.clear()
    softBodySolver.isRunning = false
    hairRopeSim.isRunning = false
    _hairPointsSnapshot.value = emptyList()
    fluidOceanSolver.reset()
    activeOceanObjectId = null
    fluidWaterSimulator.reset()
    fluidWaterSimulator.clearCache()
    fluidWaterSimulator.targetObjectId = null
    volumetricFireSmoke.reset()
    volumetricFireSmoke.clearCache()
    advancedParticles.reset()
    advancedParticles.clearCache()
    weatherSimulator.reset()
    _renderQueue.value = emptyList()
    vfxSimClockSec = 0f
    particleSimulator.reset()
    rigidBodySimulator.reset()
    clothSimulator.clearCloth()
    activeClothObjectId = null
    _hasActiveCloth.value = false
    _particlesSnapshot.value = emptyList()
    publishVfxSnapshot()
    refreshVfxCacheSummary()
    _motionPathPoints.value = emptyList()
    val nextName = getNextUniqueProjectNameSync(excludeCurrentName = true)
    sessionCreatedProjectNames.add(nextName)
    _currentProjectName.value = nextName
    loadDefaultScene()
    syncSimulationLoop()
    showStatus("Created fresh project: $nextName")
  }

  fun createProjectFromTemplate(projectName: String, template: String) {
    resetScene()
    val cleanName = projectName.trim().ifEmpty { "Scene_01" }
    _currentProjectName.value = cleanName

    val keyLight = SceneObject(
      id = nextUniqueId("light"),
      name = "Key Light",
      type = ObjectType.LIGHT,
      transform = Transform3D(position = Vec3(4f, 6f, 4f)),
      light = Light3D(type = LightType.POINT, intensity = 1.8f)
    )

    when (template) {
      "Empty Scene" -> {
        _objects.value = listOf(keyLight)
        _selectedObjectId.value = null
        _selectedObjectIds.value = emptySet()
      }
      "Cube & Sphere" -> {
        val cube = SceneObject(
          id = nextUniqueId("obj"),
          name = "Studio Cube",
          type = ObjectType.MESH,
          transform = Transform3D(position = Vec3(-1.35f, 1.0f, 0f)),
          mesh = Primitives.createCube(2.0f),
          material = PbrMaterial("Terracotta", Color(0xFFC75D4D), roughness = 0.45f)
        )
        val sphere = SceneObject(
          id = nextUniqueId("obj"),
          name = "Chrome Sphere",
          type = ObjectType.MESH,
          transform = Transform3D(position = Vec3(1.35f, 1.1f, 0f)),
          mesh = Primitives.createUvSphere(1.1f),
          material = PbrMaterial("Polished Metal", Color(0xFF8AB4F8), metallic = 0.85f, roughness = 0.18f)
        )
        val floor = SceneObject(
          id = nextUniqueId("obj"),
          name = "Floor Plane",
          type = ObjectType.MESH,
          transform = Transform3D(position = Vec3(0f, 0f, 0f)),
          mesh = Primitives.createPlane(8f),
          material = PbrMaterial("Studio Floor", Color(0xFF3A3F4B), roughness = 0.7f, textureType = TextureType.GRID, doubleSided = true)
        )
        _objects.value = listOf(cube, sphere, floor, keyLight)
        selectObject(cube)
      }
      "Character Rig" -> {
        _objects.value = listOf(keyLight)
        _selectedObjectId.value = null
        _selectedObjectIds.value = emptySet()
        createCharacter(
          bodyType = CharacterBodyType.DEFAULT_HUMAN,
          heightScale = 1.0f,
          shoulderWidth = 1.0f,
          limbThickness = 1.0f,
          materialPreset = "Warm Skin",
          withExpressionKeys = true,
          withHumanoidRig = true,
          withWalkCycle = true
        )
      }
      "Low Poly Island" -> {
        val sea = SceneObject(
          id = nextUniqueId("obj"),
          name = "Ocean Plane",
          type = ObjectType.MESH,
          transform = Transform3D(position = Vec3(0f, -0.3f, 0f)),
          mesh = Primitives.createPlane(10f),
          material = PbrMaterial("Ocean Water", Color(0xFF1E88E5), shaderType = ShaderType.WATER, roughness = 0.12f, alpha = 0.82f, doubleSided = true)
        )
        val island = SceneObject(
          id = nextUniqueId("obj"),
          name = "Island Mound",
          type = ObjectType.MESH,
          transform = Transform3D(position = Vec3(0f, -0.25f, 0f), scale = Vec3(2.4f, 0.75f, 2.2f)),
          mesh = Primitives.createGeodesicDome(1.4f),
          material = PbrMaterial("Sand & Moss", Color(0xFF66BB6A), textureType = TextureType.NOISE, roughness = 0.85f)
        )
        val rock = SceneObject(
          id = nextUniqueId("obj"),
          name = "Crystal Peak",
          type = ObjectType.MESH,
          transform = Transform3D(position = Vec3(-0.9f, 0.9f, -0.4f)),
          mesh = Primitives.createRockCrystal(0.55f, 1.4f, 6),
          material = PbrMaterial("Cliff Rock", Color(0xFF78909C), textureType = TextureType.STONE, roughness = 0.8f)
        )
        val treeTop = SceneObject(
          id = nextUniqueId("obj"),
          name = "Pine Tree",
          type = ObjectType.MESH,
          transform = Transform3D(position = Vec3(0.85f, 1.25f, 0.35f)),
          mesh = Primitives.createCone(0.7f, 1.8f, 7),
          material = PbrMaterial("Pine Foliage", Color(0xFF2E7D32), roughness = 0.75f)
        )
        _objects.value = listOf(sea, island, rock, treeTop, keyLight)
        selectObject(island)
      }
      "CAD Machine Part" -> {
        val gear = SceneObject(
          id = nextUniqueId("obj"),
          name = "Drive Gear",
          type = ObjectType.MESH,
          transform = Transform3D(position = Vec3(0f, 0.25f, 0f)),
          mesh = Primitives.createGear(teeth = 14, innerRadius = 0.85f, outerRadius = 1.55f, height = 0.4f),
          material = PbrMaterial("Brushed Steel", Color(0xFFB0BEC5), metallic = 0.9f, roughness = 0.28f)
        )
        val bearing = SceneObject(
          id = nextUniqueId("obj"),
          name = "Roller Bearing",
          type = ObjectType.MESH,
          transform = Transform3D(position = Vec3(0f, 0.95f, 0f)),
          mesh = Primitives.createBearing(0.95f, 0.48f, 0.42f, 8),
          material = PbrMaterial("Chrome Alloy", Color(0xFFCFD8DC), metallic = 0.95f, roughness = 0.14f)
        )
        val bolt = SceneObject(
          id = nextUniqueId("obj"),
          name = "Hex Bolt",
          type = ObjectType.MESH,
          transform = Transform3D(position = Vec3(2.1f, 0.8f, 0f)),
          mesh = Primitives.createBolt(0.45f, 0.3f, 0.22f, 1.1f),
          material = PbrMaterial("Anodized Gold", Color(0xFFFFB300), metallic = 0.88f, roughness = 0.25f)
        )
        val nut = SceneObject(
          id = nextUniqueId("obj"),
          name = "Hex Nut",
          type = ObjectType.MESH,
          transform = Transform3D(position = Vec3(-2.0f, 0.25f, 0f)),
          mesh = Primitives.createNut(0.6f, 0.28f, 0.4f),
          material = PbrMaterial("Dark Titanium", Color(0xFF607D8B), metallic = 0.85f, roughness = 0.32f)
        )
        _objects.value = listOf(gear, bearing, bolt, nut, keyLight)
        selectObject(gear)
      }
      else -> {
        // Fallback default scene
      }
    }
    bumpViewport()
    showStatus("Created \"$cleanName\" ($template)")
  }

  fun renderTurntableVideo(context: Context, fps: Int, durationSec: Int) {
    viewModelScope.launch {
      _isBusy.value = true
      val totalFrames = (fps * durationSec).coerceIn(12, 360)
      val turntableCam = getRenderCameraSnapshot(useActiveSceneCamera = true)
      val startAzimuth = turntableCam.azimuth
      val stepAngle = (2f * kotlin.math.PI.toFloat()) / totalFrames.toFloat()
      val cfg = RecordingConfig(resolution = VideoResolution.HD_720P, fps = fps.coerceIn(15, 60), useActiveCamera = true)
      val started = viewportRecorder.startRecording(context, cfg, "${_currentProjectName.value}_Turntable")
      if (!started) {
        _isBusy.value = false
        showStatus("Turntable video encoder unavailable")
        return@launch
      }
      for (i in 0 until totalFrames) {
        turntableCam.azimuth = startAzimuth + i * stepAngle
        val bmp = VfxRenderEngine.renderSceneToBitmap(
          objects = _objects.value,
          camera = turntableCam,
          worldSettings = _worldSettings.value,
          requestedWidth = 720,
          requestedHeight = 720,
          vfx = _vfxSnapshot.value
        )
        if (bmp != null) {
          viewportRecorder.submitFrame(bmp)
          if (!bmp.isRecycled) bmp.recycle()
        }
      }
      val saved = viewportRecorder.stopRecording(context)
      _recordingSessionState.value = viewportRecorder.getSessionState()
      _savedRecordings.value = viewportRecorder.getSavedRecordings(context)
      bumpViewport()
      _isBusy.value = false
      if (saved != null && !saved.isPendingRetry) {
        showStatus("Saved turntable MP4 (${fps}fps, ${durationSec}s): ${saved.fileName}")
      } else {
        showStatus("Turntable MP4 saved with pending retry")
      }
    }
  }

  fun trimMemory() {
    TextureManager.clearCache()
    historyManager.trim(maxUndo = 5, maxRedo = 3)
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

  // === GEMINI LIVE VOICE & FUNCTION CALLING ===

  private fun registerDefaultUiActions() {
    val defaults = listOf(
      RegisteredUiAction("tool_select", "Select Tool", "Activate Select tool") {
        if (_objectMode.value == ObjectMode.SCULPT) setObjectMode(ObjectMode.OBJECT)
        setGizmoMode(GizmoMode.SELECT)
        _activeVoiceTool.value = "select"
      },
      RegisteredUiAction("tool_move", "Move Tool", "Activate Move/Translate gizmo") {
        setGizmoMode(GizmoMode.TRANSLATE)
        _activeVoiceTool.value = "move"
      },
      RegisteredUiAction("tool_rotate", "Rotate Tool", "Activate Rotate gizmo") {
        setGizmoMode(GizmoMode.ROTATE)
        _activeVoiceTool.value = "rotate"
      },
      RegisteredUiAction("tool_scale", "Scale Tool", "Activate Scale gizmo") {
        setGizmoMode(GizmoMode.SCALE)
        _activeVoiceTool.value = "scale"
      },
      RegisteredUiAction("tool_duplicate", "Duplicate Object", "Duplicate selected 3D object") {
        duplicateSelectedObject()
      },
      RegisteredUiAction("tool_join", "Join Meshes", "Join selected object with next mesh") {
        joinSelectedWithNext()
      },
      RegisteredUiAction("tool_knife", "Knife Tool", "Toggle Knife slice tool") {
        if (_objectMode.value != ObjectMode.EDIT) setObjectMode(ObjectMode.EDIT)
        toggleKnifeTool()
        _activeVoiceTool.value = if (_isKnifeToolActive.value) "knife" else null
      },
      RegisteredUiAction("tool_proportional", "Proportional Edit", "Toggle proportional editing") {
        toggleProportionalEditing()
      },
      RegisteredUiAction("tool_extrude", "Extrude", "Extrude selected faces") {
        if (_objectMode.value != ObjectMode.EDIT) setObjectMode(ObjectMode.EDIT)
        extrude()
      },
      RegisteredUiAction("tool_inset", "Inset", "Inset selected faces") {
        if (_objectMode.value != ObjectMode.EDIT) setObjectMode(ObjectMode.EDIT)
        inset()
      },
      RegisteredUiAction("tool_bevel", "Bevel", "Bevel selected edges or faces") {
        if (_objectMode.value != ObjectMode.EDIT) setObjectMode(ObjectMode.EDIT)
        bevel()
      },
      RegisteredUiAction("tool_subdivide", "Subdivide", "Subdivide selected mesh") {
        if (_objectMode.value != ObjectMode.EDIT) setObjectMode(ObjectMode.EDIT)
        subdivide()
      },
      RegisteredUiAction("tool_delete", "Delete", "Delete selected object or geometry") {
        if (_objectMode.value == ObjectMode.EDIT) deleteGeometry()
        else selectedObject?.let { deleteObject(it) }
      },
      RegisteredUiAction("tool_select_all", "Select All", "Select all geometry or objects") {
        if (_objectMode.value == ObjectMode.EDIT) selectAllGeometry(true) else selectAllObjects()
      },
      RegisteredUiAction("tool_deselect", "Clear Selection", "Clear active selection") {
        if (_objectMode.value == ObjectMode.EDIT) selectAllGeometry(false) else deselectAllObjects()
      },
      RegisteredUiAction("btn_undo", "Undo", "Undo last action") { undo() },
      RegisteredUiAction("btn_redo", "Redo", "Redo last undone action") { redo() },
      RegisteredUiAction("btn_toggle_properties", "Toggle Properties", "Show or hide Properties inspector") {
        toggleProperties()
      },
      RegisteredUiAction("btn_toggle_camera_view", "Camera View", "Toggle active camera viewport preview") {
        toggleCameraView()
      },
      RegisteredUiAction("btn_toggle_fullscreen", "Fullscreen", "Toggle fullscreen viewport mode") {
        toggleFullscreen()
      },
      RegisteredUiAction("btn_play_pause", "Play / Pause", "Toggle timeline playback") {
        togglePlay()
      },
      RegisteredUiAction("btn_insert_keyframe", "Insert Keyframe", "Insert transform keyframe on current frame") {
        insertKeyframe()
      },
      RegisteredUiAction("btn_focus_selected", "Focus Selected", "Frame camera on selected object") {
        focusSelectedObject()
      },
      RegisteredUiAction("shading_wireframe", "Wireframe Shading", "Switch viewport to wireframe shading") {
        setShadingMode(ShadingMode.WIREFRAME)
      },
      RegisteredUiAction("shading_solid", "Solid Shading", "Switch viewport to solid shading") {
        setShadingMode(ShadingMode.SOLID)
      },
      RegisteredUiAction("shading_material", "Material Shading", "Switch viewport to material preview") {
        setShadingMode(ShadingMode.MATERIAL_PREVIEW)
      },
      RegisteredUiAction("shading_rendered", "Rendered Shading", "Switch viewport to rendered shading") {
        setShadingMode(ShadingMode.RENDERED)
      },
      RegisteredUiAction("menu_mode_object", "Object Mode", "Switch to Object Mode") {
        setObjectMode(ObjectMode.OBJECT)
      },
      RegisteredUiAction("menu_mode_edit", "Edit Mode", "Switch to Edit Mode") {
        setObjectMode(ObjectMode.EDIT)
      },
      RegisteredUiAction("menu_mode_sculpt", "Sculpt Mode", "Switch to Sculpt Mode") {
        setObjectMode(ObjectMode.SCULPT)
      },
      RegisteredUiAction("menu_mode_pose", "Pose Mode", "Switch to Pose Mode") {
        setObjectMode(ObjectMode.POSE)
      },
      RegisteredUiAction("sculpt_brush_draw", "Pencil / Draw Brush", "Activate Sculpt Draw (Pencil) brush") {
        setObjectMode(ObjectMode.SCULPT)
        sculptEngine.currentBrush = SculptBrush.DRAW
        _activeVoiceTool.value = "pencil"
        bumpViewport()
      },
      RegisteredUiAction("sculpt_brush_clay", "Clay Brush", "Activate Sculpt Clay brush") {
        setObjectMode(ObjectMode.SCULPT)
        sculptEngine.currentBrush = SculptBrush.CLAY
        _activeVoiceTool.value = "clay"
        bumpViewport()
      },
      RegisteredUiAction("sculpt_brush_smooth", "Eraser / Smooth Brush", "Activate Sculpt Smooth / Eraser brush") {
        setObjectMode(ObjectMode.SCULPT)
        sculptEngine.currentBrush = SculptBrush.SMOOTH
        _activeVoiceTool.value = "eraser"
        bumpViewport()
      },
      RegisteredUiAction("sculpt_brush_grab", "Grab Brush", "Activate Sculpt Grab brush") {
        setObjectMode(ObjectMode.SCULPT)
        sculptEngine.currentBrush = SculptBrush.GRAB
        _activeVoiceTool.value = "grab"
        bumpViewport()
      },
      RegisteredUiAction("sculpt_brush_inflate", "Inflate Brush", "Activate Sculpt Inflate brush") {
        setObjectMode(ObjectMode.SCULPT)
        sculptEngine.currentBrush = SculptBrush.INFLATE
        _activeVoiceTool.value = "inflate"
        bumpViewport()
      },
      RegisteredUiAction("sculpt_brush_flatten", "Flatten Brush", "Activate Sculpt Flatten brush") {
        setObjectMode(ObjectMode.SCULPT)
        sculptEngine.currentBrush = SculptBrush.FLATTEN
        _activeVoiceTool.value = "flatten"
        bumpViewport()
      },
      RegisteredUiAction("sculpt_brush_pinch", "Pinch Brush", "Activate Sculpt Pinch brush") {
        setObjectMode(ObjectMode.SCULPT)
        sculptEngine.currentBrush = SculptBrush.PINCH
        _activeVoiceTool.value = "pinch"
        bumpViewport()
      },
      RegisteredUiAction("sculpt_brush_crease", "Crease Brush", "Activate Sculpt Crease brush") {
        setObjectMode(ObjectMode.SCULPT)
        sculptEngine.currentBrush = SculptBrush.CREASE
        _activeVoiceTool.value = "crease"
        bumpViewport()
      },
      RegisteredUiAction("sculpt_brush_mask", "Mask Brush", "Activate Sculpt Mask brush") {
        setObjectMode(ObjectMode.SCULPT)
        sculptEngine.currentBrush = SculptBrush.MASK
        _activeVoiceTool.value = "mask"
        bumpViewport()
      }
    )
    defaults.forEach { registeredUiActions[it.id] = it }
  }

  fun registerUiActions(actions: List<RegisteredUiAction>) {
    actions.forEach { registeredUiActions[it.id] = it }
  }

  fun unregisterUiActions(ids: List<String>) {
    ids.forEach { registeredUiActions.remove(it) }
  }

  override fun getRegisteredUiElementIds(): List<String> = registeredUiActions.keys.toList()

  override fun selectVoiceTool(toolName: String): Pair<Boolean, String> {
    val key = toolName.trim().lowercase(Locale.US)
      .replace("-", "_")
      .replace(" ", "_")

    return when (key) {
      "pencil", "pen", "draw", "freehand", "brush", "sculpt_draw" -> {
        setObjectMode(ObjectMode.SCULPT)
        sculptEngine.currentBrush = SculptBrush.DRAW
        _isKnifeToolActive.value = false
        _activeVoiceTool.value = "pencil"
        bumpViewport()
        showStatus("Selected Pencil (Draw) tool")
        true to "Activated Pencil (Draw) tool in Sculpt mode."
      }
      "eraser", "erase", "smooth", "sculpt_smooth" -> {
        setObjectMode(ObjectMode.SCULPT)
        sculptEngine.currentBrush = SculptBrush.SMOOTH
        _isKnifeToolActive.value = false
        _activeVoiceTool.value = if (key == "smooth" || key == "sculpt_smooth") "smooth" else "eraser"
        bumpViewport()
        showStatus("Selected ${if (key == "smooth") "Smooth" else "Eraser"} tool")
        true to "Activated ${if (key == "smooth") "Smooth" else "Eraser"} tool."
      }
      "select", "pointer", "cursor", "pick" -> {
        if (_objectMode.value == ObjectMode.SCULPT) setObjectMode(ObjectMode.OBJECT)
        setGizmoMode(GizmoMode.SELECT)
        _activeVoiceTool.value = "select"
        showStatus("Selected Select tool")
        true to "Activated Select tool."
      }
      "move", "translate" -> {
        if (_objectMode.value == ObjectMode.SCULPT) setObjectMode(ObjectMode.OBJECT)
        setGizmoMode(GizmoMode.TRANSLATE)
        _activeVoiceTool.value = "move"
        showStatus("Selected Move tool")
        true to "Activated Move (Translate) tool."
      }
      "grab" -> {
        if (_objectMode.value == ObjectMode.SCULPT) {
          sculptEngine.currentBrush = SculptBrush.GRAB
          _activeVoiceTool.value = "grab"
          bumpViewport()
          showStatus("Selected Grab brush")
          true to "Activated Sculpt Grab brush."
        } else {
          setGizmoMode(GizmoMode.TRANSLATE)
          _activeVoiceTool.value = "move"
          showStatus("Selected Move tool")
          true to "Activated Move (Grab) tool."
        }
      }
      "rotate", "turn" -> {
        if (_objectMode.value == ObjectMode.SCULPT) setObjectMode(ObjectMode.OBJECT)
        setGizmoMode(GizmoMode.ROTATE)
        _activeVoiceTool.value = "rotate"
        showStatus("Selected Rotate tool")
        true to "Activated Rotate tool."
      }
      "scale", "resize" -> {
        if (_objectMode.value == ObjectMode.SCULPT) setObjectMode(ObjectMode.OBJECT)
        setGizmoMode(GizmoMode.SCALE)
        _activeVoiceTool.value = "scale"
        showStatus("Selected Scale tool")
        true to "Activated Scale tool."
      }
      "knife", "cut", "slice" -> {
        setObjectMode(ObjectMode.EDIT)
        _isKnifeToolActive.value = true
        _activeVoiceTool.value = "knife"
        bumpViewport()
        showStatus("Knife tool active")
        true to "Activated Knife tool in Edit mode."
      }
      "proportional", "proportional_edit" -> {
        if (!_proportionalEnabled.value) toggleProportionalEditing()
        _activeVoiceTool.value = "proportional"
        true to "Activated Proportional Editing."
      }
      "clay", "inflate", "flatten", "pinch", "crease", "mask" -> {
        val brush = SculptBrush.entries.first { it.name.equals(key, ignoreCase = true) }
        setObjectMode(ObjectMode.SCULPT)
        sculptEngine.currentBrush = brush
        _activeVoiceTool.value = brush.name.lowercase(Locale.US)
        bumpViewport()
        showStatus("Selected ${brush.label} brush")
        true to "Activated ${brush.label} sculpt brush."
      }
      "extrude" -> {
        setObjectMode(ObjectMode.EDIT)
        extrude()
        _activeVoiceTool.value = "extrude"
        true to "Executed Extrude tool."
      }
      "inset" -> {
        setObjectMode(ObjectMode.EDIT)
        inset()
        _activeVoiceTool.value = "inset"
        true to "Executed Inset tool."
      }
      "bevel" -> {
        setObjectMode(ObjectMode.EDIT)
        bevel()
        _activeVoiceTool.value = "bevel"
        true to "Executed Bevel tool."
      }
      "subdivide" -> {
        setObjectMode(ObjectMode.EDIT)
        subdivide()
        _activeVoiceTool.value = "subdivide"
        true to "Executed Subdivide tool."
      }
      "delete" -> {
        if (_objectMode.value == ObjectMode.EDIT) deleteGeometry()
        else selectedObject?.let { deleteObject(it) }
        _activeVoiceTool.value = "delete"
        true to "Executed Delete action."
      }
      else -> false to "Unknown tool '$toolName'. Supported: pencil, eraser, select, move, rotate, scale, knife, clay, smooth, extrude, inset, bevel, subdivide."
    }
  }

  override fun createVoiceShape(
    shapeType: String,
    color: String?,
    position: List<Float>?
  ): Pair<Boolean, String> {
    val normalizedType = LiveVoiceToolExecutor.normalizeShapeType(shapeType)
    val beforeIds = _objects.value.map { it.id }.toSet()
    addPrimitive(normalizedType)
    val created = _objects.value.lastOrNull { it.id !in beforeIds }
      ?: return false to "Unsupported shape type '$shapeType'."

    val resolvedColor = if (!color.isNullOrBlank()) {
      LiveVoiceToolExecutor.resolveVoiceColor(color)
        ?: return false to "Created ${created.name}, but unrecognized color '$color'."
    } else null

    if (resolvedColor != null) {
      created.material = created.material.copy(baseColor = resolvedColor.first)
      nodeGraph.syncFromMaterial(created.material)
    }

    if (position != null && position.size >= 3) {
      created.transform.position = Vec3(position[0], position[1], position[2])
    }

    _objects.value = _objects.value.toList()
    selectObject(created)
    bumpViewport()

    val colorInfo = resolvedColor?.let { " with color ${it.second}" } ?: ""
    val posInfo = if (position != null && position.size >= 3) {
      " at [${position[0]}, ${position[1]}, ${position[2]}]"
    } else ""
    showStatus("Created ${created.name}$colorInfo")
    return true to "Created ${created.name} (id=${created.id})$colorInfo$posInfo."
  }

  override fun setObjectColorByTargetOrLatest(targetIdOrLatest: String, color: String): Pair<Boolean, String> {
    val resolved = LiveVoiceToolExecutor.resolveVoiceColor(color)
      ?: return false to "Unrecognized color '$color'. Use a hex code like #FFFFFF or a color name like white, black, red, blue."

    val targetKey = targetIdOrLatest.trim()
    val all = _objects.value
    val targetObj = when (targetKey.lowercase(Locale.US)) {
      "", "latest", "last", "newest", "it", "this" ->
        all.lastOrNull { it.type != ObjectType.CAMERA } ?: all.lastOrNull()
      "selected", "current" ->
        selectedObject ?: all.lastOrNull { it.type != ObjectType.CAMERA } ?: all.lastOrNull()
      else ->
        all.firstOrNull { it.id.equals(targetKey, ignoreCase = true) }
          ?: all.lastOrNull { it.name.equals(targetKey, ignoreCase = true) }
          ?: all.lastOrNull { it.name.contains(targetKey, ignoreCase = true) }
          ?: selectedObject
          ?: all.lastOrNull()
    } ?: return false to "No 3D object in the scene to color."

    if (_selectedObjectId.value != targetObj.id) {
      selectObject(targetObj)
    }
    val updatedMat = targetObj.material.copy(baseColor = resolved.first)
    updateMaterial(updatedMat, recordUndo = true)
    showStatus("Set ${targetObj.name} color to ${resolved.second}")
    return true to "Updated ${targetObj.name} (id=${targetObj.id}) color to ${resolved.second}."
  }

  override fun clickUiElementById(elementId: String): Pair<Boolean, String> {
    val normalized = elementId.trim().lowercase(Locale.US)
      .replace("-", "_")
      .replace(" ", "_")

    val aliasResolved = when (normalized) {
      "undo" -> "btn_undo"
      "redo" -> "btn_redo"
      "properties", "inspector", "toggle_properties" -> "btn_toggle_properties"
      "duplicate", "copy" -> "tool_duplicate"
      "delete", "remove" -> "tool_delete"
      "extrude" -> "tool_extrude"
      "inset" -> "tool_inset"
      "bevel" -> "tool_bevel"
      "subdivide" -> "tool_subdivide"
      "knife" -> "tool_knife"
      "select" -> "tool_select"
      "move", "translate" -> "tool_move"
      "rotate" -> "tool_rotate"
      "scale" -> "tool_scale"
      "play", "pause", "play_pause" -> "btn_play_pause"
      "keyframe", "insert_keyframe" -> "btn_insert_keyframe"
      "geometry", "add_geometry", "shapes" -> "btn_quick_add_geometry"
      "asset_library", "character_library", "figures" -> "btn_quick_add_figure"
      "ai_studio", "ai_build", "ai_hub" -> "btn_ai_build"
      "home", "back_home" -> "btn_home_in3d"
      "camera_view" -> "btn_toggle_camera_view"
      "fullscreen" -> "btn_toggle_fullscreen"
      "rendered", "shading_render" -> "shading_rendered"
      "solid" -> "shading_solid"
      "wireframe" -> "shading_wireframe"
      "material_preview" -> "shading_material"
      "object_mode" -> "menu_mode_object"
      "edit_mode" -> "menu_mode_edit"
      "sculpt_mode" -> "menu_mode_sculpt"
      "pose_mode" -> "menu_mode_pose"
      "pencil" -> "sculpt_brush_draw"
      "eraser" -> "sculpt_brush_smooth"
      else -> normalized
    }

    val action = registeredUiActions[aliasResolved]
      ?: registeredUiActions.values.firstOrNull { it.id.equals(elementId.trim(), ignoreCase = true) }
      ?: registeredUiActions.values.firstOrNull { it.label.equals(elementId.trim(), ignoreCase = true) }
      ?: return false to "No registered UI element matching '$elementId'."

    action.onClick()
    showStatus("Clicked ${action.label}")
    return true to "Triggered UI element '${action.label}' (id=${action.id})."
  }

  fun startLiveVoice(context: Context) {
    _isLiveVoicePanelVisible.value = true
    liveVoiceManager.startConversation(
      context = context,
      scope = viewModelScope,
      delegate = this,
      onStatusBanner = { msg -> showStatus(msg) }
    )
  }

  fun stopLiveVoice() {
    liveVoiceManager.stopConversation(scope = viewModelScope) {
      showStatus("Live Voice stopped")
    }
  }

  fun toggleLiveVoice(context: Context) {
    val st = liveVoiceStatus.value
    if (st == LiveVoiceStatus.CONNECTING ||
      st == LiveVoiceStatus.LISTENING ||
      st == LiveVoiceStatus.SPEAKING ||
      st == LiveVoiceStatus.EXECUTING_TOOL
    ) {
      stopLiveVoice()
    } else {
      startLiveVoice(context)
    }
  }

  fun sendLiveVoiceText(text: String) {
    liveVoiceManager.sendTextCommand(viewModelScope, text)
  }

  fun setLiveVoicePanelVisible(visible: Boolean) {
    _isLiveVoicePanelVisible.value = visible
  }

  fun clearLiveVoiceLogs() {
    liveVoiceManager.clearLogs()
  }

  fun reportLiveVoicePermissionDenied() {
    _isLiveVoicePanelVisible.value = true
    showStatus("Microphone permission denied for Live Voice")
    DiagnosticLogger.warn(LogCategory.APP, "StudioViewModel", "RECORD_AUDIO permission denied for Live Voice")
  }

  override fun onCleared() {
    super.onCleared()
    liveVoiceManager.stopConversation(scope = null)
    simulationJob?.cancel()
    autosaveJob?.cancel()
    aiStreamJob?.cancel()
    TextureManager.clearCache()
  }
}
