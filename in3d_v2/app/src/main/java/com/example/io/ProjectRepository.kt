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
  val cameraOrtho: Boolean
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

  fun hasAutosave(context: Context): Boolean {
    val f = File(getProjectsDir(context), AUTOSAVE_FILE)
    return f.exists() && f.length() > 64L
  }

  suspend fun clearAutosave(context: Context) = withContext(Dispatchers.IO) {
    val f = File(getProjectsDir(context), AUTOSAVE_FILE)
    if (f.exists()) f.delete()
  }

  suspend fun saveAutosave(
    context: Context,
    objects: List<SceneObject>,
    selectedObjectId: String?,
    worldSettings: WorldSettings,
    camera: Camera3D
  ): Boolean = withContext(Dispatchers.IO) {
    try {
      val dir = getProjectsDir(context)
      val tmp = File(dir, "$AUTOSAVE_FILE.tmp")
      val dst = File(dir, AUTOSAVE_FILE)
      val json = serializeScene("Autosave Recovery", objects, selectedObjectId, worldSettings, camera)
      tmp.writeText(json.toString())
      if (dst.exists()) dst.delete()
      tmp.renameTo(dst)
      true
    } catch (_: Throwable) {
      false
    }
  }

  suspend fun loadAutosave(context: Context): Result<LoadedProjectData> =
    loadProject(context, AUTOSAVE_FILE)

  suspend fun getStorageStats(context: Context): StorageStats = withContext(Dispatchers.IO) {
    val projDir = getProjectsDir(context)
    val projFiles = projDir.listFiles { f -> f.isFile && f.name.endsWith(".in3d.json") }.orEmpty()
    val projBytes = projFiles.sumOf { it.length() }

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
      projectCount = projFiles.count { it.name != AUTOSAVE_FILE }
    )
  }

  suspend fun listProjects(context: Context): List<SavedProjectSummary> = withContext(Dispatchers.IO) {
    val dir = getProjectsDir(context)
    val files = dir.listFiles { f -> f.isFile && f.name.endsWith(".in3d.json") && f.name != AUTOSAVE_FILE }
      ?: return@withContext emptyList()
    files.sortedByDescending { it.lastModified() }.mapNotNull { file ->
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
        SavedProjectSummary(
          fileName = file.name,
          projectName = root.optString("projectName", baseName),
          objectCount = objArray.length(),
          totalFaces = totalFaces,
          modifiedAt = file.lastModified(),
          thumbnailPath = if (thumbFile.exists() && thumbFile.length() > 0L) thumbFile.absolutePath else null
        )
      } catch (_: Exception) {
        null
      }
    }
  }

  suspend fun saveProject(
    context: Context,
    projectName: String,
    objects: List<SceneObject>,
    selectedObjectId: String?,
    worldSettings: WorldSettings,
    camera: Camera3D
  ): Result<String> = withContext(Dispatchers.IO) {
    try {
      val safeName = projectName.trim().ifBlank { "Untitled_Scene" }
        .replace("[^a-zA-Z0-9_\\- ]".toRegex(), "_")
      val fileName = "${safeName.replace(' ', '_')}.in3d.json"
      val dir = getProjectsDir(context)
      val tempFile = File(dir, "$fileName.tmp")
      val targetFile = File(dir, fileName)

      val root = serializeScene(safeName, objects, selectedObjectId, worldSettings, camera)
      tempFile.writeText(root.toString())
      if (targetFile.exists()) targetFile.delete()
      tempFile.renameTo(targetFile)

      // Capture a lightweight 192x192 3D thumbnail PNG alongside the saved project
      try {
        val thumbFile = File(dir, "${fileName.removeSuffix(".in3d.json")}.thumb.png")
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

  private fun serializeScene(
    projectName: String,
    objects: List<SceneObject>,
    selectedObjectId: String?,
    worldSettings: WorldSettings,
    camera: Camera3D
  ): JSONObject = JSONObject().apply {
    put("version", 2)
    put("projectName", projectName)
    put("selectedObjectId", selectedObjectId ?: "")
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
    })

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
      val root = JSONObject(file.readText())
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
          lowMemoryMode = worldJson.optBoolean("lowMemoryMode", false)
        )
      } else {
        WorldSettings()
      }

      val objArr = root.optJSONArray("objects") ?: JSONArray()
      val loadedObjects = ArrayList<SceneObject>(objArr.length())
      for (i in 0 until objArr.length()) {
        loadedObjects.add(jsonToSceneObject(objArr.getJSONObject(i)))
      }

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
          cameraOrtho = camOrtho
        )
      )
    } catch (e: Throwable) {
      Result.failure(e)
    }
  }

  suspend fun deleteProject(context: Context, fileName: String): Boolean = withContext(Dispatchers.IO) {
    val dir = getProjectsDir(context)
    val thumbFile = File(dir, "${fileName.removeSuffix(".in3d.json")}.thumb.png")
    if (thumbFile.exists()) thumbFile.delete()
    File(dir, fileName).delete()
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
      put("shaderType", obj.material.shaderType.name)
      put("ior", obj.material.ior.toDouble())
      put("transmission", obj.material.transmission.toDouble())
      put("bumpStrength", obj.material.bumpStrength.toDouble())
    })
    obj.light?.let { l ->
      put("light", JSONObject().apply {
        put("type", l.type.name)
        put("color", l.color.toArgb())
        put("intensity", l.intensity.toDouble())
        put("castShadows", l.castShadows)
      })
    }
    val modArr = JSONArray()
    for (mod in obj.modifiers) {
      modArr.put(JSONObject().apply {
        when (mod) {
          is ModifierSpec.Mirror -> { put("kind", "Mirror"); put("axis", mod.axis.name) }
          is ModifierSpec.Array -> { put("kind", "Array"); put("count", mod.count); put("offset", vec3ToJson(mod.offset)) }
          is ModifierSpec.Solidify -> { put("kind", "Solidify"); put("thickness", mod.thickness.toDouble()) }
          is ModifierSpec.Subdivide -> { put("kind", "Subdivide"); put("levels", mod.levels) }
          is ModifierSpec.Decimate -> { put("kind", "Decimate"); put("ratio", mod.ratio.toDouble()) }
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
        shaderType = runCatching { ShaderType.valueOf(mJson.optString("shaderType", "PRINCIPLED")) }.getOrDefault(ShaderType.PRINCIPLED),
        ior = mJson.optDouble("ior", 1.45).toFloat(),
        transmission = mJson.optDouble("transmission", 0.0).toFloat(),
        bumpStrength = mJson.optDouble("bumpStrength", 0.0).toFloat()
      )
    } else PbrMaterial()

    val lJson = json.optJSONObject("light")
    val light = if (lJson != null) {
      Light3D(
        type = runCatching { LightType.valueOf(lJson.optString("type", "POINT")) }.getOrDefault(LightType.POINT),
        color = Color(lJson.optInt("color", 0xFFFFFFFF.toInt())),
        intensity = lJson.optDouble("intensity", 1.2).toFloat(),
        castShadows = lJson.optBoolean("castShadows", true)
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
          "Subdivide" -> mods.add(ModifierSpec.Subdivide(mj.optInt("levels", 1)))
          "Decimate" -> mods.add(ModifierSpec.Decimate(mj.optDouble("ratio", 0.5).toFloat()))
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
      shapeKeys = shapeKeys
    )
  }
}
