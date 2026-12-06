package com.example.io

import android.content.Context
import android.os.StatFs
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.example.engine.*
import com.example.model3d.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

import com.example.rigging.Armature
import com.example.rigging.Bone
import com.example.rigging.BoneLayer
import com.example.grading.ColorGradingEngine
import com.example.stickers.StickerLayer
import com.example.textstudio.TextLayer

data class SavedProjectSummary(
  val fileName: String,
  val projectName: String,
  val objectCount: Int,
  val totalFaces: Int,
  val modifiedAt: Long,
  val thumbnailPath: String? = null
)

data class LoadedProjectData(
  val projectName: String,
  val objects: List<SceneObject>,
  val selectedObjectId: String?,
  val worldSettings: WorldSettings,
  val cameraDistance: Float,
  val cameraAzimuth: Float,
  val cameraElevation: Float,
  val cameraTarget: Vec3,
  val cameraOrtho: Boolean,
  val armature: Armature? = null,
  val sceneCameras: List<SceneCameraItem> = emptyList(),
  val activeCameraId: String? = null,
  val textLayers: List<TextLayer> = emptyList(),
  val stickerLayers: List<StickerLayer> = emptyList(),
  val videoEditorJson: String? = null,
  val timelineJson: String? = null,
  val motionPathsJson: String? = null,
  val behaviorsJson: String? = null,
  val compositorJson: String? = null
)

data class StorageStats(
  val projectsUsedMb: Float,
  val assetCacheUsedMb: Float,
  val deviceAvailableGb: Float,
  val deviceTotalGb: Float,
  val projectCount: Int
)

/**
 * Persists, autosaves, and restores complete IN3D ULTIMATE projects + reports real disk usage.
 */
object ProjectRepository {

  private const val AUTOSAVE_FILE = "_autosave_recovery.in3d.json"

  private fun getProjectsDir(context: Context): File {
    val dir = File(context.filesDir, "projects")
    if (!dir.exists()) dir.mkdirs()
    return dir
  }

  fun getProjectSlug(projectName: String): String {
    val clean = projectName.trim().ifBlank { "Untitled_Scene" }
      .replace("[^a-zA-Z0-9_\\- ]".toRegex(), "_")
      .replace(' ', '_')
    return clean.ifBlank { "Untitled_Scene" }
  }

  fun getProjectFolder(context: Context, projectName: String): File {
    val dir = File(getProjectsDir(context), getProjectSlug(projectName))
    if (!dir.exists()) dir.mkdirs()
    return dir
  }

  fun getProjectAssetsDir(context: Context, projectName: String): File {
    val dir = File(getProjectFolder(context, projectName), "assets")
    if (!dir.exists()) dir.mkdirs()
    return dir
  }

  fun getProjectRecordingsDir(context: Context, projectName: String): File {
    val dir = File(getProjectFolder(context, projectName), "recordings")
    if (!dir.exists()) dir.mkdirs()
    return dir
  }

  fun saveVideoProjectJson(context: Context, projectName: String, json: String): Boolean {
    return try {
      val folder = getProjectFolder(context, projectName)
      val tmp = File(folder, "video_project.json.tmp")
      val dst = File(folder, "video_project.json")
      tmp.writeText(json)
      if (dst.exists()) dst.delete()
      tmp.renameTo(dst)
      true
    } catch (_: Throwable) {
      false
    }
  }

  fun loadVideoProjectJson(context: Context, projectName: String): String? {
    val f = File(getProjectFolder(context, projectName), "video_project.json")
    return if (f.exists() && f.length() > 2L) runCatching { f.readText() }.getOrNull() else null
  }

  fun hasAutosave(context: Context): Boolean {
    val f = File(getProjectsDir(context), AUTOSAVE_FILE)
    return f.exists() && f.length() > 64L
  }

  suspend fun clearAutosave(context: Context) = withContext(Dispatchers.IO) {
    val f = File(getProjectsDir(context), AUTOSAVE_FILE)
    if (f.exists()) f.delete()
  }

  fun saveAutosaveSync(
    context: Context,
    objects: List<SceneObject>,
    selectedObjectId: String?,
    worldSettings: WorldSettings,
    camera: Camera3D,
    armature: Armature? = null,
    sceneCameras: List<SceneCameraItem> = emptyList(),
    activeCameraId: String? = null,
    textLayers: List<TextLayer> = emptyList(),
    stickerLayers: List<StickerLayer> = emptyList(),
    videoEditorJson: String? = null,
    timelineJson: String? = null,
    motionPathsJson: String? = null,
    behaviorsJson: String? = null,
    compositorJson: String? = null
  ): Boolean {
    return try {
      val dir = getProjectsDir(context)
      val tmp = File(dir, "$AUTOSAVE_FILE.tmp")
      val dst = File(dir, AUTOSAVE_FILE)
      val snapshotObjs = objects.map { it.copy(mesh = it.mesh?.clone()) }
      val texIds = TextureManager.collectReferencedTextureIds(snapshotObjs, worldSettings)
      val autosaveAssetsDir = File(dir, "_autosave_assets")
      val savedTexManifest = TextureManager.persistProjectTextures(autosaveAssetsDir, texIds)
      val json = serializeScene(
        "Autosave Recovery", snapshotObjs, selectedObjectId, worldSettings, camera,
        armature, sceneCameras, activeCameraId, textLayers, stickerLayers, videoEditorJson,
        assetTextures = savedTexManifest,
        timelineJson = timelineJson,
        motionPathsJson = motionPathsJson,
        behaviorsJson = behaviorsJson,
        compositorJson = compositorJson
      )
      tmp.writeText(json.toString())
      if (dst.exists()) dst.delete()
      tmp.renameTo(dst)
      true
    } catch (_: Throwable) {
      false
    }
  }

  suspend fun saveAutosave(
    context: Context,
    objects: List<SceneObject>,
    selectedObjectId: String?,
    worldSettings: WorldSettings,
    camera: Camera3D,
    armature: Armature? = null,
    sceneCameras: List<SceneCameraItem> = emptyList(),
    activeCameraId: String? = null,
    textLayers: List<TextLayer> = emptyList(),
    stickerLayers: List<StickerLayer> = emptyList(),
    videoEditorJson: String? = null,
    timelineJson: String? = null,
    motionPathsJson: String? = null,
    behaviorsJson: String? = null,
    compositorJson: String? = null
  ): Boolean = withContext(Dispatchers.IO) {
    saveAutosaveSync(
      context, objects, selectedObjectId, worldSettings, camera,
      armature, sceneCameras, activeCameraId, textLayers, stickerLayers, videoEditorJson,
      timelineJson, motionPathsJson, behaviorsJson, compositorJson
    )
  }

  suspend fun loadAutosave(context: Context): Result<LoadedProjectData> =
    loadProject(context, AUTOSAVE_FILE)

  suspend fun getStorageStats(context: Context): StorageStats = withContext(Dispatchers.IO) {
    val projDir = getProjectsDir(context)
    val flatFiles = projDir.listFiles { f -> f.isFile && f.name.endsWith(".in3d.json") }.orEmpty()
    val folderProjects = projDir.listFiles { f -> f.isDirectory && File(f, "scene.in3d.json").exists() }.orEmpty()
    val projBytes = flatFiles.sumOf { it.length() } +
      folderProjects.sumOf { dir -> dir.walkTopDown().filter { it.isFile }.sumOf { it.length() } }

    val assetDir = File(context.filesDir, "in3d_asset_packs")
    val assetBytes = if (assetDir.exists()) assetDir.walkTopDown().filter { it.isFile }.sumOf { it.length() } else 0L

    val stat = StatFs(context.filesDir.absolutePath)
    val availGb = stat.availableBytes / (1024f * 1024f * 1024f)
    val totalGb = stat.totalBytes / (1024f * 1024f * 1024f)

    StorageStats(
      projectsUsedMb = projBytes / (1024f * 1024f),
      assetCacheUsedMb = assetBytes / (1024f * 1024f),
      deviceAvailableGb = availGb,
      deviceTotalGb = totalGb,
      projectCount = flatFiles.count { it.name != AUTOSAVE_FILE } + folderProjects.size
    )
  }

  suspend fun listProjects(context: Context): List<SavedProjectSummary> = withContext(Dispatchers.IO) {
    val dir = getProjectsDir(context)
    val results = mutableListOf<SavedProjectSummary>()

    // 1. Per-project folder format (projects/<slug>/scene.in3d.json)
    val subDirs = dir.listFiles { f -> f.isDirectory } ?: emptyArray()
    for (folder in subDirs) {
      val sceneFile = File(folder, "scene.in3d.json")
      if (!sceneFile.exists()) continue
      try {
        val root = JSONObject(sceneFile.readText())
        val objArray = root.optJSONArray("objects") ?: JSONArray()
        var totalFaces = 0
        for (i in 0 until objArray.length()) {
          val meshJson = objArray.getJSONObject(i).optJSONObject("mesh")
          totalFaces += meshJson?.optJSONArray("faces")?.length() ?: 0
        }
        val thumbFile = File(folder, "thumb.png")
        results.add(
          SavedProjectSummary(
            fileName = "${folder.name}/scene.in3d.json",
            projectName = root.optString("projectName", folder.name),
            objectCount = objArray.length(),
            totalFaces = totalFaces,
            modifiedAt = sceneFile.lastModified(),
            thumbnailPath = if (thumbFile.exists() && thumbFile.length() > 0L) thumbFile.absolutePath else null
          )
        )
      } catch (_: Exception) {
      }
    }

    // 2. Legacy flat files (projects/<name>.in3d.json)
    val files = dir.listFiles { f -> f.isFile && f.name.endsWith(".in3d.json") && f.name != AUTOSAVE_FILE }
      ?: emptyArray()
    for (file in files) {
      try {
        val root = JSONObject(file.readText())
        val objArray = root.optJSONArray("objects") ?: JSONArray()
        var totalFaces = 0
        for (i in 0 until objArray.length()) {
          val meshJson = objArray.getJSONObject(i).optJSONObject("mesh")
          totalFaces += meshJson?.optJSONArray("faces")?.length() ?: 0
        }
        val baseName = file.name.removeSuffix(".in3d.json")
        val thumbFile = File(dir, "$baseName.thumb.png")
        results.add(
          SavedProjectSummary(
            fileName = file.name,
            projectName = root.optString("projectName", baseName),
            objectCount = objArray.length(),
            totalFaces = totalFaces,
            modifiedAt = file.lastModified(),
            thumbnailPath = if (thumbFile.exists() && thumbFile.length() > 0L) thumbFile.absolutePath else null
          )
        )
      } catch (_: Exception) {
      }
    }

    results.sortedByDescending { it.modifiedAt }
  }

  suspend fun saveProject(
    context: Context,
    projectName: String,
    objects: List<SceneObject>,
    selectedObjectId: String?,
    worldSettings: WorldSettings,
    camera: Camera3D,
    armature: Armature? = null,
    sceneCameras: List<SceneCameraItem> = emptyList(),
    activeCameraId: String? = null,
    textLayers: List<TextLayer> = emptyList(),
    stickerLayers: List<StickerLayer> = emptyList(),
    videoEditorJson: String? = null,
    timelineJson: String? = null,
    motionPathsJson: String? = null,
    behaviorsJson: String? = null,
    compositorJson: String? = null
  ): Result<String> = withContext(Dispatchers.IO) {
    try {
      val safeName = projectName.trim().ifBlank { "Untitled_Scene" }
        .replace("[^a-zA-Z0-9_\\- ]".toRegex(), "_")
      val slug = getProjectSlug(safeName)
      val folder = getProjectFolder(context, safeName)
      val assetsDir = File(folder, "assets").apply { mkdirs() }
      File(folder, "recordings").mkdirs()

      val tempFile = File(folder, "scene.in3d.json.tmp")
      val targetFile = File(folder, "scene.in3d.json")

      val texIds = TextureManager.collectReferencedTextureIds(objects, worldSettings)
      val savedTexManifest = TextureManager.persistProjectTextures(assetsDir, texIds)

      val root = serializeScene(
        safeName, objects, selectedObjectId, worldSettings, camera,
        armature, sceneCameras, activeCameraId, textLayers, stickerLayers, videoEditorJson,
        assetTextures = savedTexManifest,
        timelineJson = timelineJson,
        motionPathsJson = motionPathsJson,
        behaviorsJson = behaviorsJson,
        compositorJson = compositorJson
      )
      tempFile.writeText(root.toString())
      if (targetFile.exists()) targetFile.delete()
      tempFile.renameTo(targetFile)

      // Clean up legacy flat file of the exact same slug if migrated to folder structure
      val legacyFlat = File(getProjectsDir(context), "$slug.in3d.json")
      if (legacyFlat.exists()) legacyFlat.delete()
      val legacyThumb = File(getProjectsDir(context), "$slug.thumb.png")
      if (legacyThumb.exists()) legacyThumb.delete()

      // Capture a lightweight 192x192 3D thumbnail PNG inside the project folder
      try {
        val thumbFile = File(folder, "thumb.png")
        val thumbObjects = objects.map { it.copy(mesh = it.mesh?.clone()) }
        val bmp = FileExportHelper.renderSceneToBitmap(thumbObjects, camera, worldSettings, 192, 192)
        if (bmp != null) {
          try {
            thumbFile.outputStream().use { out ->
              bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 90, out)
            }
          } finally {
            if (!bmp.isRecycled) bmp.recycle()
          }
        }
      } catch (_: Throwable) {
        // Thumbnail capture is best-effort and must not block project saving
      }

      Result.success(safeName)
    } catch (e: Throwable) {
      Result.failure(e)
    }
  }

  fun serializeSceneToJsonString(
    projectName: String,
    objects: List<SceneObject>,
    selectedObjectId: String?,
    worldSettings: WorldSettings,
    camera: Camera3D,
    armature: Armature? = null,
    sceneCameras: List<SceneCameraItem> = emptyList(),
    activeCameraId: String? = null,
    textLayers: List<TextLayer> = emptyList(),
    stickerLayers: List<StickerLayer> = emptyList(),
    videoEditorJson: String? = null,
    timelineJson: String? = null,
    motionPathsJson: String? = null,
    behaviorsJson: String? = null,
    compositorJson: String? = null
  ): String = serializeScene(
    projectName = projectName,
    objects = objects,
    selectedObjectId = selectedObjectId,
    worldSettings = worldSettings,
    camera = camera,
    armature = armature,
    sceneCameras = sceneCameras,
    activeCameraId = activeCameraId,
    textLayers = textLayers,
    stickerLayers = stickerLayers,
    videoEditorJson = videoEditorJson,
    assetTextures = emptyMap(),
    timelineJson = timelineJson,
    motionPathsJson = motionPathsJson,
    behaviorsJson = behaviorsJson,
    compositorJson = compositorJson
  ).toString()

  private fun serializeScene(
    projectName: String,
    objects: List<SceneObject>,
    selectedObjectId: String?,
    worldSettings: WorldSettings,
    camera: Camera3D,
    armature: Armature? = null,
    sceneCameras: List<SceneCameraItem> = emptyList(),
    activeCameraId: String? = null,
    textLayers: List<TextLayer> = emptyList(),
    stickerLayers: List<StickerLayer> = emptyList(),
    videoEditorJson: String? = null,
    assetTextures: Map<String, String> = emptyMap(),
    timelineJson: String? = null,
    motionPathsJson: String? = null,
    behaviorsJson: String? = null,
    compositorJson: String? = null
  ): JSONObject = JSONObject().apply {
    put("version", 5)
    put("projectName", projectName)
    put("selectedObjectId", selectedObjectId ?: "")
    if (!timelineJson.isNullOrBlank()) put("timelineJson", timelineJson)
    if (!motionPathsJson.isNullOrBlank()) put("motionPathsJson", motionPathsJson)
    if (!behaviorsJson.isNullOrBlank()) put("behaviorsJson", behaviorsJson)
    if (!compositorJson.isNullOrBlank()) put("compositorJson", compositorJson)
    if (assetTextures.isNotEmpty()) {
      put("assetTextures", JSONObject().apply {
        for ((texId, relFile) in assetTextures) put(texId, relFile)
      })
    }
    put("camera", JSONObject().apply {
      put("distance", camera.distance.toDouble())
      put("azimuth", camera.azimuth.toDouble())
      put("elevation", camera.elevation.toDouble())
      put("target", vec3ToJson(camera.target))
      put("isOrtho", camera.isOrthographic)
    })
    put("world", JSONObject().apply {
      put("bgColor", worldSettings.backgroundColor.toArgb())
      put("ambient", worldSettings.ambientIntensity.toDouble())
      put("shadows", worldSettings.shadowsEnabled)
      put("showGrid", worldSettings.showGrid)
      put("qualityMode", worldSettings.qualityMode.name)
      put("hdriPreset", worldSettings.hdriPreset.name)
      put("aoEnabled", worldSettings.aoEnabled)
      put("dofEnabled", worldSettings.dofEnabled)
      put("dofFocusDistance", worldSettings.dofFocusDistance.toDouble())
      put("motionBlurEnabled", worldSettings.motionBlurEnabled)
      put("lowMemoryMode", worldSettings.lowMemoryMode)
      put("vfxQualityTier", worldSettings.vfxQualityTier.name)
      put("timeOfDayHours", worldSettings.timeOfDayHours.toDouble())
      put("skyMode", worldSettings.skyMode.name)
      put("customSkyTextureId", worldSettings.customSkyTextureId ?: "")
      put("cloudDensity", worldSettings.cloudDensity.toDouble())
      put("moonPhase", worldSettings.moonPhase.toDouble())
      put("weatherPreset", worldSettings.weatherPreset.name)
      put("windStrength", worldSettings.windStrength.toDouble())
      put("viewportQualityPreset", worldSettings.viewportQualityPreset.name)
      put("antiAliasingEnabled", worldSettings.antiAliasingEnabled)
      put("lodBias", worldSettings.lodBias.toDouble())
      put("defaultSphereRings", worldSettings.defaultSphereRings)
      put("defaultPrimitiveSegments", worldSettings.defaultPrimitiveSegments)
      put("antiAliasingMode", worldSettings.antiAliasingMode.name)
      put("shadowQualityLevel", worldSettings.shadowQualityLevel)
      put("textureQualityLevel", worldSettings.textureQualityLevel)
      put("reflectionQualityLevel", worldSettings.reflectionQualityLevel)
      put("aoQualityLevel", worldSettings.aoQualityLevel)
      put("renderResolutionPreset", worldSettings.renderResolutionPreset.name)
      put("geometryDetailLevel", worldSettings.geometryDetailLevel)
      put("defaultSubdivisionLevel", worldSettings.defaultSubdivisionLevel)
      put("lightingQualityLevel", worldSettings.lightingQualityLevel)
      put("previewQualityLevel", worldSettings.previewQualityLevel)
      put("finalRenderQualityTier", worldSettings.finalRenderQualityTier.name)
      put("sunAzimuthDeg", worldSettings.sunAzimuthDeg.toDouble())
      put("sunElevationDeg", worldSettings.sunElevationDeg.toDouble())
      put("sunIntensity", worldSettings.sunIntensity.toDouble())
      put("sunColor", worldSettings.sunColor.toArgb())
      put("moonVisible", worldSettings.moonVisible)
      put("moonBrightness", worldSettings.moonBrightness.toDouble())
      put("skyTopColor", worldSettings.skyTopColor.toArgb())
      put("skyHorizonColor", worldSettings.skyHorizonColor.toArgb())
      put("customSkyGradientEnabled", worldSettings.customSkyGradientEnabled)
      put("cloudSpeed", worldSettings.cloudSpeed.toDouble())
      put("fogDensityOverride", worldSettings.fogDensityOverride.toDouble())
      put("fogColor", worldSettings.fogColor.toArgb())
      put("atmosphereStrength", worldSettings.atmosphereStrength.toDouble())
      put("worldBrightness", worldSettings.worldBrightness.toDouble())
      put("ambientColor", worldSettings.ambientColor.toArgb())
      put("starBrightness", worldSettings.starBrightness.toDouble())
      put("colorGrading", ColorGradingEngine.toJson(worldSettings.colorGrading))
      put("useGpuGlesRenderer", worldSettings.useGpuGlesRenderer)
      put("cameraExposureEv", worldSettings.cameraExposureEv.toDouble())
      put("appThemeMode", worldSettings.appThemeMode.name)
      put("gridUnitSize", worldSettings.gridUnitSize.toDouble())
      put("gridSubdivisions", worldSettings.gridSubdivisions)
      put("gridOpacity", worldSettings.gridOpacity.toDouble())
      put("gridMajorColor", worldSettings.gridMajorColor.toArgb())
      put("gridMinorColor", worldSettings.gridMinorColor.toArgb())
      put("gridShowAxes", worldSettings.gridShowAxes)
      put("gridShowOrtho", worldSettings.gridShowOrtho)
      put("gridSnappingEnabled", worldSettings.gridSnappingEnabled)
      put("gridSnapStep", worldSettings.gridSnapStep.toDouble())
      put("showGroundPlane", worldSettings.showGroundPlane)
      put("gridStyle", worldSettings.gridStyle.name)
      put("customFloorTextureId", worldSettings.customFloorTextureId ?: "")
      put("floorTextureScale", worldSettings.floorTextureScale.toDouble())
      put("floorTextureOpacity", worldSettings.floorTextureOpacity.toDouble())
      put("overlays", JSONObject().apply {
        val o = worldSettings.overlays
        put("showArmature", o.showArmature)
        put("showBones", o.showBones)
        put("showJointPoints", o.showJointPoints)
        put("showRigControls", o.showRigControls)
        put("showSelectionOutline", o.showSelectionOutline)
        put("showTransformGizmo", o.showTransformGizmo)
        put("showCameraGuides", o.showCameraGuides)
        put("showCameraObjects", o.showCameraObjects)
        put("showPhysicsHelpers", o.showPhysicsHelpers)
        put("showDebugObjects", o.showDebugObjects)
      })
    })
    if (textLayers.isNotEmpty()) {
      put("textLayers", JSONArray().apply { textLayers.forEach { put(it.toJson()) } })
    }
    if (stickerLayers.isNotEmpty()) {
      put("stickerLayers", JSONArray().apply { stickerLayers.forEach { put(it.toJson()) } })
    }
    if (!videoEditorJson.isNullOrBlank()) {
      put("videoEditorJson", videoEditorJson)
    }

    if (armature != null) {
      put("armature", JSONObject().apply {
        put("id", armature.id)
        put("name", armature.name)
        put("isVisible", armature.isVisible)
        put("isLocked", armature.isLocked)
        put("targetObjectId", armature.targetObjectId ?: "")
        put("targetObjectIds", JSONArray().apply { armature.allTargetObjectIds().forEach { put(it) } })
        put("rootOffset", vec3ToJson(armature.rootOffset))
        val bArr = JSONArray()
        for (b in armature.bones) {
          bArr.put(JSONObject().apply {
            put("id", b.id)
            put("name", b.name)
            put("parentId", b.parentId ?: "")
            put("head", vec3ToJson(b.head))
            put("tail", vec3ToJson(b.tail))
            put("rot", vec3ToJson(b.rotation))
            put("localOffset", vec3ToJson(b.localOffset))
            put("layer", b.layer.name)
          })
        }
        put("bones", bArr)
      })
    }

    if (sceneCameras.isNotEmpty()) {
      put("activeCameraId", activeCameraId ?: "")
      val cArr = JSONArray()
      for (c in sceneCameras) {
        cArr.put(JSONObject().apply {
          put("id", c.id)
          put("name", c.name)
          put("type", c.cameraType.name)
          put("pos", vec3ToJson(c.transform.position))
          put("rot", vec3ToJson(c.transform.rotation))
          put("targetPos", vec3ToJson(c.targetPosition))
          put("targetObjectId", c.targetObjectId ?: "")
          put("focalLength", c.focalLengthMm.toDouble())
          put("sensorWidth", c.sensorWidthMm.toDouble())
          put("nearClip", c.nearClip.toDouble())
          put("farClip", c.farClip.toDouble())
          put("ortho", c.isOrthographic)
          put("orthoSize", c.orthoSize.toDouble())
          put("lensShiftX", c.lensShiftX.toDouble())
          put("lensShiftY", c.lensShiftY.toDouble())
          put("aspectRatio", c.aspectRatio.name)
          put("isVisible", c.isVisible)
          put("isActive", c.isActive)
          put("isLocked", c.isLocked)
          put("rollDeg", c.rollDeg.toDouble())
          put("distance", c.distance.toDouble())
        })
      }
      put("sceneCameras", cArr)
    }

    val objArr = JSONArray()
    for (obj in objects) {
      objArr.put(sceneObjectToJson(obj))
    }
    put("objects", objArr)
  }

  suspend fun loadProject(context: Context, fileName: String): Result<LoadedProjectData> = withContext(Dispatchers.IO) {
    try {
      val file = File(getProjectsDir(context), fileName)
      if (!file.exists()) return@withContext Result.failure(IllegalArgumentException("Project file not found"))
      val assetsDirHint = when {
        fileName == AUTOSAVE_FILE -> File(getProjectsDir(context), "_autosave_assets")
        file.parentFile?.name != "projects" -> File(file.parentFile, "assets")
        else -> null
      }
      deserializeSceneFromJsonString(context, file.readText(), assetsDirHint)
    } catch (e: Throwable) {
      Result.failure(e)
    }
  }

  fun deserializeSceneFromJsonString(
    context: Context?,
    rawJson: String,
    assetsDirHint: File? = null
  ): Result<LoadedProjectData> {
    return try {
      val root = JSONObject(rawJson)
      val projectName = root.optString("projectName", "Loaded Scene")
      val selectedId = root.optString("selectedObjectId").ifBlank { null }

      val camJson = root.optJSONObject("camera")
      val camDist = camJson?.optDouble("distance", 7.0)?.toFloat() ?: 7f
      val camAz = camJson?.optDouble("azimuth", 0.785)?.toFloat() ?: 0.785f
      val camEl = camJson?.optDouble("elevation", 0.523)?.toFloat() ?: 0.523f
      val camTarget = camJson?.optJSONArray("target")?.let { jsonToVec3(it) } ?: Vec3(0f, 0.5f, 0f)
      val camOrtho = camJson?.optBoolean("isOrtho", false) ?: false

      val worldJson = root.optJSONObject("world")
      val world = if (worldJson != null) {
        val ovJson = worldJson.optJSONObject("overlays")
        val overlays = if (ovJson != null) {
          ViewportOverlaySettings(
            showArmature = ovJson.optBoolean("showArmature", true),
            showBones = ovJson.optBoolean("showBones", true),
            showJointPoints = ovJson.optBoolean("showJointPoints", true),
            showRigControls = ovJson.optBoolean("showRigControls", true),
            showSelectionOutline = ovJson.optBoolean("showSelectionOutline", true),
            showTransformGizmo = ovJson.optBoolean("showTransformGizmo", true),
            showCameraGuides = ovJson.optBoolean("showCameraGuides", true),
            showCameraObjects = ovJson.optBoolean("showCameraObjects", true),
            showPhysicsHelpers = ovJson.optBoolean("showPhysicsHelpers", true),
            showDebugObjects = ovJson.optBoolean("showDebugObjects", false)
          )
        } else ViewportOverlaySettings()
        WorldSettings(
          backgroundColor = Color(worldJson.optInt("bgColor", 0xFF141416.toInt())),
          ambientIntensity = worldJson.optDouble("ambient", 0.25).toFloat(),
          shadowsEnabled = worldJson.optBoolean("shadows", true),
          showGrid = worldJson.optBoolean("showGrid", true),
          qualityMode = runCatching {
            QualityMode.valueOf(worldJson.optString("qualityMode", QualityMode.AUTO.name))
          }.getOrDefault(QualityMode.AUTO),
          hdriPreset = runCatching {
            HdriPreset.valueOf(worldJson.optString("hdriPreset", HdriPreset.STUDIO_NEUTRAL.name))
          }.getOrDefault(HdriPreset.STUDIO_NEUTRAL),
          aoEnabled = worldJson.optBoolean("aoEnabled", true),
          dofEnabled = worldJson.optBoolean("dofEnabled", false),
          dofFocusDistance = worldJson.optDouble("dofFocusDistance", 6.5).toFloat(),
          motionBlurEnabled = worldJson.optBoolean("motionBlurEnabled", false),
          lowMemoryMode = worldJson.optBoolean("lowMemoryMode", false),
          vfxQualityTier = runCatching {
            VfxQualityTier.valueOf(worldJson.optString("vfxQualityTier", VfxQualityTier.HIGH.name))
          }.getOrDefault(VfxQualityTier.HIGH),
          vfxRenderConfig = VfxRenderConfig.forTier(
            runCatching {
              VfxQualityTier.valueOf(worldJson.optString("vfxQualityTier", VfxQualityTier.HIGH.name))
            }.getOrDefault(VfxQualityTier.HIGH),
            worldJson.optBoolean("lowMemoryMode", false)
          ),
          overlays = overlays,
          timeOfDayHours = worldJson.optDouble("timeOfDayHours", 13.5).toFloat(),
          skyMode = runCatching {
            SkyMode.valueOf(worldJson.optString("skyMode", SkyMode.AUTO_TIME.name))
          }.getOrDefault(SkyMode.AUTO_TIME),
          customSkyTextureId = worldJson.optString("customSkyTextureId").ifBlank { null },
          cloudDensity = worldJson.optDouble("cloudDensity", 0.45).toFloat(),
          moonPhase = worldJson.optDouble("moonPhase", 0.72).toFloat(),
          weatherPreset = runCatching {
            WeatherPreset.valueOf(worldJson.optString("weatherPreset", WeatherPreset.CLEAR.name))
          }.getOrDefault(WeatherPreset.CLEAR),
          windStrength = worldJson.optDouble("windStrength", 0.30).toFloat(),
          viewportQualityPreset = runCatching {
            ViewportQualityPreset.valueOf(worldJson.optString("viewportQualityPreset", ViewportQualityPreset.HIGH.name))
          }.getOrDefault(ViewportQualityPreset.HIGH),
          antiAliasingEnabled = worldJson.optBoolean("antiAliasingEnabled", true),
          lodBias = worldJson.optDouble("lodBias", 0.0).toFloat().coerceIn(-1f, 2f),
          defaultSphereRings = worldJson.optInt("defaultSphereRings", 32).coerceIn(8, 128),
          defaultPrimitiveSegments = worldJson.optInt("defaultPrimitiveSegments", 64).coerceIn(12, 256),
          antiAliasingMode = runCatching {
            AntiAliasingMode.valueOf(worldJson.optString("antiAliasingMode", AntiAliasingMode.MSAA_2X.name))
          }.getOrDefault(AntiAliasingMode.MSAA_2X),
          shadowQualityLevel = worldJson.optInt("shadowQualityLevel", 2).coerceIn(0, 4),
          textureQualityLevel = worldJson.optInt("textureQualityLevel", 2).coerceIn(0, 3),
          reflectionQualityLevel = worldJson.optInt("reflectionQualityLevel", 2).coerceIn(0, 2),
          aoQualityLevel = worldJson.optInt("aoQualityLevel", 2).coerceIn(0, 2),
          renderResolutionPreset = runCatching {
            RenderResolutionPreset.valueOf(worldJson.optString("renderResolutionPreset", RenderResolutionPreset.FHD_1080.name))
          }.getOrDefault(RenderResolutionPreset.FHD_1080),
          geometryDetailLevel = worldJson.optInt("geometryDetailLevel", 2).coerceIn(0, 3),
          defaultSubdivisionLevel = worldJson.optInt("defaultSubdivisionLevel", 1).coerceIn(0, 3),
          lightingQualityLevel = worldJson.optInt("lightingQualityLevel", 2).coerceIn(0, 3),
          previewQualityLevel = worldJson.optInt("previewQualityLevel", 2).coerceIn(0, 2),
          finalRenderQualityTier = runCatching {
            VfxQualityTier.valueOf(worldJson.optString("finalRenderQualityTier", VfxQualityTier.PHOTOREALISTIC_FINAL.name))
          }.getOrDefault(VfxQualityTier.PHOTOREALISTIC_FINAL),
          sunAzimuthDeg = worldJson.optDouble("sunAzimuthDeg", 42.0).toFloat(),
          sunElevationDeg = worldJson.optDouble("sunElevationDeg", 48.0).toFloat(),
          sunIntensity = worldJson.optDouble("sunIntensity", 1.15).toFloat(),
          sunColor = Color(worldJson.optInt("sunColor", 0xFFFFF4DE.toInt())),
          moonVisible = worldJson.optBoolean("moonVisible", true),
          moonBrightness = worldJson.optDouble("moonBrightness", 0.65).toFloat(),
          skyTopColor = Color(worldJson.optInt("skyTopColor", 0xFF1A529E.toInt())),
          skyHorizonColor = Color(worldJson.optInt("skyHorizonColor", 0xFF8CC5EE.toInt())),
          customSkyGradientEnabled = worldJson.optBoolean("customSkyGradientEnabled", false),
          cloudSpeed = worldJson.optDouble("cloudSpeed", 0.35).toFloat(),
          fogDensityOverride = worldJson.optDouble("fogDensityOverride", 0.0).toFloat(),
          fogColor = Color(worldJson.optInt("fogColor", 0xFF90A4AE.toInt())),
          atmosphereStrength = worldJson.optDouble("atmosphereStrength", 1.0).toFloat(),
          worldBrightness = worldJson.optDouble("worldBrightness", 1.0).toFloat(),
          ambientColor = Color(worldJson.optInt("ambientColor", 0xFFDCE8FA.toInt())),
          starBrightness = worldJson.optDouble("starBrightness", 0.85).toFloat(),
          colorGrading = ColorGradingEngine.fromJson(worldJson.optJSONObject("colorGrading")),
          useGpuGlesRenderer = worldJson.optBoolean("useGpuGlesRenderer", false),
          cameraExposureEv = worldJson.optDouble("cameraExposureEv", 0.0).toFloat(),
          appThemeMode = runCatching {
            AppThemeMode.valueOf(worldJson.optString("appThemeMode", AppThemeMode.MONOCHROME.name))
          }.getOrDefault(AppThemeMode.MONOCHROME),
          gridUnitSize = worldJson.optDouble("gridUnitSize", 1.0).toFloat().coerceIn(0.1f, 10f),
          gridSubdivisions = worldJson.optInt("gridSubdivisions", 10).coerceIn(2, 20),
          gridOpacity = worldJson.optDouble("gridOpacity", 0.72).toFloat().coerceIn(0.05f, 1f),
          gridMajorColor = Color(worldJson.optInt("gridMajorColor", 0xFF565E70.toInt())),
          gridMinorColor = Color(worldJson.optInt("gridMinorColor", 0xFF2D313B.toInt())),
          gridShowAxes = worldJson.optBoolean("gridShowAxes", true),
          gridShowOrtho = worldJson.optBoolean("gridShowOrtho", true),
          gridSnappingEnabled = worldJson.optBoolean("gridSnappingEnabled", false),
          gridSnapStep = worldJson.optDouble("gridSnapStep", 0.5).toFloat().coerceIn(0.05f, 5f),
          showGroundPlane = worldJson.optBoolean("showGroundPlane", true),
          gridStyle = runCatching {
            GridStyle.valueOf(worldJson.optString("gridStyle", GridStyle.STANDARD.name))
          }.getOrDefault(GridStyle.STANDARD),
          customFloorTextureId = worldJson.optString("customFloorTextureId").ifBlank { null },
          floorTextureScale = worldJson.optDouble("floorTextureScale", 1.0).toFloat().coerceIn(0.1f, 16f),
          floorTextureOpacity = worldJson.optDouble("floorTextureOpacity", 0.85).toFloat().coerceIn(0.1f, 1f)
        )
      } else {
        WorldSettings()
      }

      val objArr = root.optJSONArray("objects") ?: JSONArray()
      val loadedObjects = ArrayList<SceneObject>(objArr.length())
      for (i in 0 until objArr.length()) {
        loadedObjects.add(jsonToSceneObject(objArr.getJSONObject(i)))
      }

      val texManifest = mutableMapOf<String, String>()
      val texObj = root.optJSONObject("assetTextures")
      if (texObj != null) {
        val keys = texObj.keys()
        while (keys.hasNext()) {
          val k = keys.next()
          val v = texObj.optString(k)
          if (k.isNotBlank() && v.isNotBlank()) texManifest[k] = v
        }
      }
      if (context != null) {
        val assetsDir = assetsDirHint ?: getProjectAssetsDir(context, projectName)
        val expectedIds = TextureManager.collectReferencedTextureIds(loadedObjects, world)
        TextureManager.restoreProjectTextures(assetsDir, texManifest, expectedIds)
      }

      val armJson = root.optJSONObject("armature")
      val loadedArmature = if (armJson != null) {
        val bArr = armJson.optJSONArray("bones") ?: JSONArray()
        val bones = mutableListOf<Bone>()
        for (i in 0 until bArr.length()) {
          val bj = bArr.getJSONObject(i)
          bones.add(
            Bone(
              id = bj.getString("id"),
              name = bj.optString("name", "Bone"),
              parentId = bj.optString("parentId").ifBlank { null },
              head = bj.optJSONArray("head")?.let { jsonToVec3(it) } ?: Vec3.ZERO,
              tail = bj.optJSONArray("tail")?.let { jsonToVec3(it) } ?: Vec3(0f, 0.25f, 0f),
              rotation = bj.optJSONArray("rot")?.let { jsonToVec3(it) } ?: Vec3.ZERO,
              localOffset = bj.optJSONArray("localOffset")?.let { jsonToVec3(it) } ?: Vec3.ZERO,
              layer = runCatching { BoneLayer.valueOf(bj.optString("layer", "MAIN")) }.getOrDefault(BoneLayer.MAIN)
            )
          )
        }
        val legacyTarget = armJson.optString("targetObjectId").ifBlank { null }
        val targetSet = mutableSetOf<String>()
        legacyTarget?.let { targetSet.add(it) }
        armJson.optJSONArray("targetObjectIds")?.let { arr ->
          for (idx in 0 until arr.length()) {
            arr.optString(idx).takeIf { it.isNotBlank() }?.let { targetSet.add(it) }
          }
        }
        Armature(
          bones = bones,
          name = armJson.optString("name", "Armature"),
          rootOffset = armJson.optJSONArray("rootOffset")?.let { jsonToVec3(it) } ?: Vec3.ZERO,
          id = armJson.optString("id", "armature_main"),
          isVisible = armJson.optBoolean("isVisible", true),
          isLocked = armJson.optBoolean("isLocked", false),
          targetObjectId = legacyTarget ?: targetSet.firstOrNull(),
          targetObjectIds = targetSet
        )
      } else null

      val loadedCameras = mutableListOf<SceneCameraItem>()
      val camsArr = root.optJSONArray("sceneCameras")
      if (camsArr != null) {
        for (i in 0 until camsArr.length()) {
          val cj = camsArr.getJSONObject(i)
          loadedCameras.add(
            SceneCameraItem(
              id = cj.getString("id"),
              name = cj.optString("name", "Camera"),
              cameraType = runCatching { CameraType.valueOf(cj.optString("type", "PERSPECTIVE")) }.getOrDefault(CameraType.PERSPECTIVE),
              transform = Transform3D(
                position = cj.optJSONArray("pos")?.let { jsonToVec3(it) } ?: Vec3(0f, 2.5f, 7f),
                rotation = cj.optJSONArray("rot")?.let { jsonToVec3(it) } ?: Vec3.ZERO
              ),
              focalLengthMm = cj.optDouble("focalLength", 50.0).toFloat(),
              sensorWidthMm = cj.optDouble("sensorWidth", 36.0).toFloat(),
              nearClip = cj.optDouble("nearClip", 0.1).toFloat(),
              farClip = cj.optDouble("farClip", 250.0).toFloat(),
              lensShiftX = cj.optDouble("lensShiftX", 0.0).toFloat(),
              lensShiftY = cj.optDouble("lensShiftY", 0.0).toFloat(),
              targetObjectId = cj.optString("targetObjectId").ifBlank { null },
              targetPosition = cj.optJSONArray("targetPos")?.let { jsonToVec3(it) } ?: Vec3(0f, 0.5f, 0f),
              distance = cj.optDouble("distance", 7.0).toFloat(),
              isOrthographic = cj.optBoolean("ortho", false),
              orthoSize = cj.optDouble("orthoSize", 5.0).toFloat(),
              aspectRatio = runCatching { CameraAspectRatio.valueOf(cj.optString("aspectRatio", "RATIO_16_9")) }.getOrDefault(CameraAspectRatio.RATIO_16_9),
              rollDeg = cj.optDouble("rollDeg", 0.0).toFloat(),
              isVisible = cj.optBoolean("isVisible", true),
              isActive = cj.optBoolean("isActive", i == 0),
              isLocked = cj.optBoolean("isLocked", false)
            )
          )
        }
      }

      val loadedTextLayers = mutableListOf<TextLayer>()
      val tlArr = root.optJSONArray("textLayers")
      if (tlArr != null) {
        for (i in 0 until tlArr.length()) loadedTextLayers.add(TextLayer.fromJson(tlArr.getJSONObject(i)))
      }
      val loadedStickerLayers = mutableListOf<StickerLayer>()
      val slArr = root.optJSONArray("stickerLayers")
      if (slArr != null) {
        for (i in 0 until slArr.length()) loadedStickerLayers.add(StickerLayer.fromJson(slArr.getJSONObject(i)))
      }
      val videoJson = root.optString("videoEditorJson").ifBlank { null }
      val timelineJson = root.optString("timelineJson").ifBlank { null }
      val motionPathsJson = root.optString("motionPathsJson").ifBlank { null }
      val behaviorsJson = root.optString("behaviorsJson").ifBlank { null }
      val compositorJson = root.optString("compositorJson").ifBlank { null }

      Result.success(
        LoadedProjectData(
          projectName = projectName,
          objects = loadedObjects,
          selectedObjectId = selectedId,
          worldSettings = world,
          cameraDistance = camDist,
          cameraAzimuth = camAz,
          cameraElevation = camEl,
          cameraTarget = camTarget,
          cameraOrtho = camOrtho,
          armature = loadedArmature,
          sceneCameras = loadedCameras,
          activeCameraId = root.optString("activeCameraId").ifBlank { null },
          textLayers = loadedTextLayers,
          stickerLayers = loadedStickerLayers,
          videoEditorJson = videoJson,
          timelineJson = timelineJson,
          motionPathsJson = motionPathsJson,
          behaviorsJson = behaviorsJson,
          compositorJson = compositorJson
        )
      )
    } catch (e: Throwable) {
      Result.failure(e)
    }
  }

  suspend fun deleteProject(context: Context, fileName: String): Boolean = withContext(Dispatchers.IO) {
    val dir = getProjectsDir(context)
    val target = File(dir, fileName)
    if (fileName.contains("/")) {
      val folder = target.parentFile
      if (folder != null && folder.exists() && folder.parentFile?.absolutePath == dir.absolutePath) {
        return@withContext folder.deleteRecursively()
      }
    }
    val thumbFile = File(dir, "${fileName.removeSuffix(".in3d.json")}.thumb.png")
    if (thumbFile.exists()) thumbFile.delete()
    target.delete()
  }

  private fun vec3ToJson(v: Vec3): JSONArray = JSONArray().apply {
    put(v.x.toDouble()); put(v.y.toDouble()); put(v.z.toDouble())
  }

  private fun jsonToVec3(arr: JSONArray): Vec3 = Vec3(
    arr.optDouble(0, 0.0).toFloat(),
    arr.optDouble(1, 0.0).toFloat(),
    arr.optDouble(2, 0.0).toFloat()
  )

  private fun sceneObjectToJson(obj: SceneObject): JSONObject = JSONObject().apply {
    put("id", obj.id)
    put("name", obj.name)
    put("type", obj.type.name)
    put("isVisible", obj.isVisible)
    put("isLocked", obj.isLocked)
    put("parentId", obj.parentId ?: "")
    put("transform", JSONObject().apply {
      put("pos", vec3ToJson(obj.transform.position))
      put("rot", vec3ToJson(obj.transform.rotation))
      put("scale", vec3ToJson(obj.transform.scale))
    })
    put("material", JSONObject().apply {
      put("name", obj.material.name)
      put("baseColor", obj.material.baseColor.toArgb())
      put("metallic", obj.material.metallic.toDouble())
      put("roughness", obj.material.roughness.toDouble())
      put("specular", obj.material.specular.toDouble())
      put("emissionColor", obj.material.emissionColor.toArgb())
      put("emissionStrength", obj.material.emissionStrength.toDouble())
      put("alpha", obj.material.alpha.toDouble())
      put("matcap", obj.material.matcap.name)
      put("textureType", obj.material.textureType.name)
      put("textureScale", obj.material.textureScale.toDouble())
      put("customTextureId", obj.material.customTextureId ?: "")
      put("shaderType", obj.material.shaderType.name)
      put("ior", obj.material.ior.toDouble())
      put("transmission", obj.material.transmission.toDouble())
      put("bumpStrength", obj.material.bumpStrength.toDouble())
      put("normalStrength", obj.material.normalStrength.toDouble())
      put("normalMapId", obj.material.normalMapId ?: "")
      put("subsurface", obj.material.subsurface.toDouble())
      put("anisotropy", obj.material.anisotropy.toDouble())
      put("displacementStrength", obj.material.displacementStrength.toDouble())
      put("fresnelStrength", obj.material.fresnelStrength.toDouble())
      put("volumeDensity", obj.material.volumeDensity.toDouble())
      put("emissionTempKelvin", obj.material.emissionTempKelvin.toDouble())
      put("causticsStrength", obj.material.causticsStrength.toDouble())
      put("doubleSided", obj.material.doubleSided)
      put("uvScaleX", obj.material.uvScaleX.toDouble())
      put("uvScaleY", obj.material.uvScaleY.toDouble())
      put("uvOffsetX", obj.material.uvOffsetX.toDouble())
      put("uvOffsetY", obj.material.uvOffsetY.toDouble())
      put("uvRotationDeg", obj.material.uvRotationDeg.toDouble())
      put("smoothShading", obj.material.smoothShading)
      put("autoSmoothAngleDeg", obj.material.autoSmoothAngleDeg.toDouble())
      put("roughnessMapId", obj.material.roughnessMapId ?: "")
      put("metallicMapId", obj.material.metallicMapId ?: "")
      put("displacementMapId", obj.material.displacementMapId ?: "")
      put("bumpMapId", obj.material.bumpMapId ?: "")
      put("opacityMapId", obj.material.opacityMapId ?: "")
      put("emissionMapId", obj.material.emissionMapId ?: "")
      put("aoMapId", obj.material.aoMapId ?: "")
      put("clearcoat", obj.material.clearcoat.toDouble())
      put("clearcoatRoughness", obj.material.clearcoatRoughness.toDouble())
      put("metallicEnabled", obj.material.metallicEnabled)
      put("roughnessEnabled", obj.material.roughnessEnabled)
      put("emissiveEnabled", obj.material.emissiveEnabled)
    })
    obj.light?.let { l ->
      put("light", JSONObject().apply {
        put("type", l.type.name)
        put("color", l.color.toArgb())
        put("intensity", l.intensity.toDouble())
        put("spotAngle", l.spotAngle.toDouble())
        put("castShadows", l.castShadows)
        put("range", l.range.toDouble())
        put("shadowSoftness", l.shadowSoftness.toDouble())
        put("areaSize", l.areaSize.toDouble())
      })
    }
    val modArr = JSONArray()
    for (mod in obj.modifiers) {
      modArr.put(JSONObject().apply {
        when (mod) {
          is ModifierSpec.Mirror -> { put("kind", "Mirror"); put("axis", mod.axis.name) }
          is ModifierSpec.Array -> { put("kind", "Array"); put("count", mod.count); put("offset", vec3ToJson(mod.offset)) }
          is ModifierSpec.Solidify -> { put("kind", "Solidify"); put("thickness", mod.thickness.toDouble()) }
          is ModifierSpec.Subdivide -> {
            put("kind", "Subdivide")
            put("levels", mod.levels)
            put("smooth", mod.smooth)
          }
          is ModifierSpec.Decimate -> { put("kind", "Decimate"); put("ratio", mod.ratio.toDouble()) }
          is ModifierSpec.Bevel -> { put("kind", "Bevel"); put("width", mod.width.toDouble()) }
          is ModifierSpec.Wireframe -> { put("kind", "Wireframe"); put("inset", mod.inset.toDouble()) }
          is ModifierSpec.Twist -> { put("kind", "Twist"); put("angle", mod.angleDeg.toDouble()) }
          is ModifierSpec.ShrinkwrapFloor -> { put("kind", "ShrinkwrapFloor"); put("groundY", mod.groundY.toDouble()) }
        }
      })
    }
    put("modifiers", modArr)

    if (obj.shapeKeys.isNotEmpty()) {
      val skArr = JSONArray()
      for (sk in obj.shapeKeys) {
        skArr.put(JSONObject().apply {
          put("id", sk.id)
          put("name", sk.name)
          put("weight", sk.weight.toDouble())
          val offObj = JSONObject()
          for ((vid, vec) in sk.vertexOffsets) {
            offObj.put(vid.toString(), vec3ToJson(vec))
          }
          put("offsets", offObj)
        })
      }
      put("shapeKeys", skArr)
    }

    obj.mesh?.let { m ->
      put("mesh", JSONObject().apply {
        val vArr = JSONArray()
        for (v in m.vertices) {
          vArr.put(JSONArray().apply {
            put(v.id)
            put(v.position.x.toDouble()); put(v.position.y.toDouble()); put(v.position.z.toDouble())
            put(v.uv.x.toDouble()); put(v.uv.y.toDouble())
            put(v.mask.toDouble())
          })
        }
        put("vertices", vArr)
        val fArr = JSONArray()
        for (f in m.faces) {
          fArr.put(JSONObject().apply {
            put("id", f.id)
            put("matIdx", f.materialIndex)
            put("idx", JSONArray(f.vertexIndices))
          })
        }
        put("faces", fArr)
      })
    }
  }

  private fun jsonToSceneObject(json: JSONObject): SceneObject {
    val tJson = json.optJSONObject("transform")
    val transform = if (tJson != null) {
      Transform3D(
        position = tJson.optJSONArray("pos")?.let { jsonToVec3(it) } ?: Vec3.ZERO,
        rotation = tJson.optJSONArray("rot")?.let { jsonToVec3(it) } ?: Vec3.ZERO,
        scale = tJson.optJSONArray("scale")?.let { jsonToVec3(it) } ?: Vec3.ONE
      )
    } else Transform3D()

    val mJson = json.optJSONObject("material")
    val material = if (mJson != null) {
      PbrMaterial(
        name = mJson.optString("name", "Principled BSDF"),
        baseColor = Color(mJson.optInt("baseColor", 0xFFC0C0C8.toInt())),
        metallic = mJson.optDouble("metallic", 0.1).toFloat(),
        roughness = mJson.optDouble("roughness", 0.4).toFloat(),
        specular = mJson.optDouble("specular", 0.5).toFloat(),
        emissionColor = Color(mJson.optInt("emissionColor", 0xFF000000.toInt())),
        emissionStrength = mJson.optDouble("emissionStrength", 0.0).toFloat(),
        alpha = mJson.optDouble("alpha", 1.0).toFloat(),
        matcap = runCatching { MatCapPreset.valueOf(mJson.optString("matcap", "STUDIO_GRAY")) }.getOrDefault(MatCapPreset.STUDIO_GRAY),
        textureType = runCatching { TextureType.valueOf(mJson.optString("textureType", "NONE")) }.getOrDefault(TextureType.NONE),
        textureScale = mJson.optDouble("textureScale", 4.0).toFloat(),
        customTextureId = mJson.optString("customTextureId").ifBlank { null },
        shaderType = runCatching { ShaderType.valueOf(mJson.optString("shaderType", "PRINCIPLED")) }.getOrDefault(ShaderType.PRINCIPLED),
        ior = mJson.optDouble("ior", 1.45).toFloat(),
        transmission = mJson.optDouble("transmission", 0.0).toFloat(),
        bumpStrength = mJson.optDouble("bumpStrength", 0.0).toFloat(),
        normalStrength = mJson.optDouble("normalStrength", 0.0).toFloat(),
        normalMapId = mJson.optString("normalMapId").ifBlank { null },
        subsurface = mJson.optDouble("subsurface", 0.0).toFloat(),
        anisotropy = mJson.optDouble("anisotropy", 0.0).toFloat(),
        displacementStrength = mJson.optDouble("displacementStrength", 0.0).toFloat(),
        fresnelStrength = mJson.optDouble("fresnelStrength", 0.85).toFloat(),
        volumeDensity = mJson.optDouble("volumeDensity", 0.65).toFloat(),
        emissionTempKelvin = mJson.optDouble("emissionTempKelvin", 2400.0).toFloat(),
        causticsStrength = mJson.optDouble("causticsStrength", 0.6).toFloat(),
        doubleSided = mJson.optBoolean("doubleSided", false),
        uvScaleX = mJson.optDouble("uvScaleX", 1.0).toFloat(),
        uvScaleY = mJson.optDouble("uvScaleY", 1.0).toFloat(),
        uvOffsetX = mJson.optDouble("uvOffsetX", 0.0).toFloat(),
        uvOffsetY = mJson.optDouble("uvOffsetY", 0.0).toFloat(),
        uvRotationDeg = mJson.optDouble("uvRotationDeg", 0.0).toFloat(),
        smoothShading = mJson.optBoolean("smoothShading", true),
        autoSmoothAngleDeg = mJson.optDouble("autoSmoothAngleDeg", 45.0).toFloat(),
        roughnessMapId = mJson.optString("roughnessMapId").ifBlank { null },
        metallicMapId = mJson.optString("metallicMapId").ifBlank { null },
        displacementMapId = mJson.optString("displacementMapId").ifBlank { null },
        bumpMapId = mJson.optString("bumpMapId").ifBlank { null },
        opacityMapId = mJson.optString("opacityMapId").ifBlank { null },
        emissionMapId = mJson.optString("emissionMapId").ifBlank { null },
        aoMapId = mJson.optString("aoMapId").ifBlank { null },
        clearcoat = mJson.optDouble("clearcoat", 0.0).toFloat(),
        clearcoatRoughness = mJson.optDouble("clearcoatRoughness", 0.1).toFloat(),
        metallicEnabled = mJson.optBoolean("metallicEnabled", true),
        roughnessEnabled = mJson.optBoolean("roughnessEnabled", true),
        emissiveEnabled = mJson.optBoolean("emissiveEnabled", true)
      )
    } else PbrMaterial()

    val lJson = json.optJSONObject("light")
    val light = if (lJson != null) {
      Light3D(
        type = runCatching { LightType.valueOf(lJson.optString("type", "POINT")) }.getOrDefault(LightType.POINT),
        color = Color(lJson.optInt("color", 0xFFFFFFFF.toInt())),
        intensity = lJson.optDouble("intensity", 1.2).toFloat(),
        spotAngle = lJson.optDouble("spotAngle", 45.0).toFloat(),
        castShadows = lJson.optBoolean("castShadows", true),
        range = lJson.optDouble("range", 24.0).toFloat(),
        shadowSoftness = lJson.optDouble("shadowSoftness", 0.5).toFloat(),
        areaSize = lJson.optDouble("areaSize", 2.0).toFloat()
      )
    } else null

    val mods = mutableListOf<ModifierSpec>()
    val modArr = json.optJSONArray("modifiers")
    if (modArr != null) {
      for (i in 0 until modArr.length()) {
        val mj = modArr.getJSONObject(i)
        when (mj.optString("kind")) {
          "Mirror" -> mods.add(ModifierSpec.Mirror(runCatching { Axis.valueOf(mj.optString("axis", "X")) }.getOrDefault(Axis.X)))
          "Array" -> mods.add(ModifierSpec.Array(mj.optInt("count", 3), mj.optJSONArray("offset")?.let { jsonToVec3(it) } ?: Vec3(2.5f, 0f, 0f)))
          "Solidify" -> mods.add(ModifierSpec.Solidify(mj.optDouble("thickness", 0.15).toFloat()))
          "Subdivide" -> mods.add(ModifierSpec.Subdivide(mj.optInt("levels", 1), mj.optBoolean("smooth", true)))
          "Decimate" -> mods.add(ModifierSpec.Decimate(mj.optDouble("ratio", 0.5).toFloat()))
          "Bevel" -> mods.add(ModifierSpec.Bevel(mj.optDouble("width", 0.16).toFloat()))
          "Wireframe" -> mods.add(ModifierSpec.Wireframe(mj.optDouble("inset", 0.25).toFloat()))
          "Twist" -> mods.add(ModifierSpec.Twist(mj.optDouble("angle", 45.0).toFloat()))
          "ShrinkwrapFloor" -> mods.add(ModifierSpec.ShrinkwrapFloor(mj.optDouble("groundY", 0.0).toFloat()))
        }
      }
    }

    val shapeKeys = mutableListOf<ShapeKey>()
    val skArr = json.optJSONArray("shapeKeys")
    if (skArr != null) {
      for (i in 0 until skArr.length()) {
        val skj = skArr.getJSONObject(i)
        val offObj = skj.optJSONObject("offsets")
        val offMap = mutableMapOf<Int, Vec3>()
        if (offObj != null) {
          val keys = offObj.keys()
          while (keys.hasNext()) {
            val k = keys.next()
            val vid = k.toIntOrNull() ?: continue
            offObj.optJSONArray(k)?.let { arr -> offMap[vid] = jsonToVec3(arr) }
          }
        }
        shapeKeys.add(ShapeKey(skj.getString("id"), skj.optString("name", "Key"), skj.optDouble("weight", 0.0).toFloat(), offMap))
      }
    }

    val meshJson = json.optJSONObject("mesh")
    val mesh = if (meshJson != null) {
      val vArr = meshJson.optJSONArray("vertices") ?: JSONArray()
      val verts = ArrayList<Vertex>(vArr.length())
      for (i in 0 until vArr.length()) {
        val va = vArr.getJSONArray(i)
        verts.add(
          Vertex(
            id = va.getInt(0),
            position = Vec3(va.getDouble(1).toFloat(), va.getDouble(2).toFloat(), va.getDouble(3).toFloat()),
            uv = Vec2(va.optDouble(4, 0.0).toFloat(), va.optDouble(5, 0.0).toFloat()),
            mask = va.optDouble(6, 0.0).toFloat()
          )
        )
      }
      val fArr = meshJson.optJSONArray("faces") ?: JSONArray()
      val faces = ArrayList<Face>(fArr.length())
      for (i in 0 until fArr.length()) {
        val fj = fArr.getJSONObject(i)
        val idxArr = fj.getJSONArray("idx")
        val indices = ArrayList<Int>(idxArr.length())
        for (j in 0 until idxArr.length()) indices.add(idxArr.getInt(j))
        faces.add(Face(id = fj.optInt("id", i), vertexIndices = indices, materialIndex = fj.optInt("matIdx", 0)))
      }
      Mesh3D(verts, mutableListOf(), faces)
    } else null

    return SceneObject(
      id = json.getString("id"),
      name = json.optString("name", "Object"),
      type = runCatching { ObjectType.valueOf(json.optString("type", "MESH")) }.getOrDefault(ObjectType.MESH),
      transform = transform,
      mesh = mesh,
      material = material,
      light = light,
      isVisible = json.optBoolean("isVisible", true),
      isLocked = json.optBoolean("isLocked", false),
      modifiers = mods,
      shapeKeys = shapeKeys,
      parentId = json.optString("parentId").ifBlank { null }
    )
  }
}
