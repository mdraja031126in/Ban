package com.example.ai

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import androidx.compose.ui.graphics.Color
import com.example.engine.PbrMaterial
import com.example.model3d.*
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import android.util.Base64

private const val TAG = "Ai3DGenerator"

enum class AiProviderMode(val label: String) {
  FIREBASE_AI_LOGIC("Firebase AI Logic (App Check)"),
  CUSTOM_BACKEND_PROXY("Custom Backend Proxy (HTTPS)")
}

enum class AiModelTier(val modelId: String, val label: String) {
  FLASH_3_8("gemini-3.8-flash", "Gemini 3.8 Flash (Balanced)"),
  FLASH_LITE_3_5("gemini-3.5-flash-lite", "Gemini 3.5 Flash-Lite (Fast)")
}

enum class AiGenCategory(val label: String, val promptHint: String) {
  GENERAL("Text to 3D", "Detailed multi-part 3D model with accurate proportions."),
  CHARACTER("AI Character", "Stylized game character with head, torso, arms, legs, armor/accessories."),
  HUMAN("AI Human", "Anatomically proportioned human figure with head, neck, chest, pelvis, upper/lower limbs, hands, feet."),
  ANIMAL("AI Animal", "Realistic quadruped or creature with torso, head, snout, ears, 4 articulated legs, and tail."),
  VEHICLE("AI Vehicle", "Detailed vehicle with chassis, cabin, windshield, 4 symmetric wheels/axles, headlights, bumper."),
  BUILDING("AI Building", "Architectural building with foundation, walls, pitched/tiered roof, pillars, windows, entryway.")
}

data class AiSettings(
  val providerMode: AiProviderMode = AiProviderMode.FIREBASE_AI_LOGIC,
  val modelTier: AiModelTier = AiModelTier.FLASH_3_8,
  val customProxyUrl: String = "",
  val timeoutSeconds: Int = 60
)

data class ApiConnectionTestResult(
  val success: Boolean,
  val providerLabel: String,
  val modelId: String,
  val latencyMs: Long,
  val message: String
)

data class AiGeneratedAsset(
  val name: String,
  val mesh: Mesh3D,
  val material: PbrMaterial
)

data class AiMeshReport(
  val summary: String,
  val recommendedAction: String,
  val suggestedDecimateRatio: Float = 0.6f,
  val needsSolidify: Boolean = false
)

data class AiSceneVehicleCommand(
  val typeName: String,
  val hexColor: String = "#D32F2F",
  val animatePath: Boolean = false,
  val drivePathName: String = "OVAL_TRACK",
  val headlightsOn: Boolean = true,
  val cameraFollow: Boolean = false,
  val scale: Float = 1.0f
)

data class AiSceneCharacterCommand(
  val bodyTypeName: String,
  val clothingStyleName: String = "CASUAL_TUNIC",
  val hairStyleName: String = "SHORT",
  val materialPreset: String = "Skin Warm",
  val withRig: Boolean = true,
  val withWalkCycle: Boolean = false
)

data class AiSceneWorldCommand(
  val enabled: Boolean = false,
  val biomeName: String = "ALPINE_MOUNTAINS",
  val includeWater: Boolean = true,
  val includeRoad: Boolean = true,
  val roadStyleName: String = "CURVED_HIGHWAY",
  val buildingCount: Int = 2,
  val treeCount: Int = 6
)

data class AiSceneMaterialCommand(
  val apply: Boolean = false,
  val name: String = "AI Material",
  val hexColor: String = "#B0BEC5",
  val metallic: Float = 0.2f,
  val roughness: Float = 0.35f,
  val shaderTypeName: String = "PRINCIPLED"
)

data class AiSceneCameraCommand(
  val apply: Boolean = false,
  val azimuthDeg: Float = 38f,
  val elevationDeg: Float = 22f,
  val distance: Float = 12f,
  val orbitAnimation: Boolean = false
)

data class AiSceneExpansionCommand(
  val assetId: String,
  val offsetX: Float = 0f,
  val offsetZ: Float = 0f,
  val playBehavior: Boolean = true
)

data class AiSceneCommandPlan(
  val summary: String,
  val world: AiSceneWorldCommand? = null,
  val vehicles: List<AiSceneVehicleCommand> = emptyList(),
  val characters: List<AiSceneCharacterCommand> = emptyList(),
  val expansionAssets: List<AiSceneExpansionCommand> = emptyList(),
  val lightingPresetName: String = "KEEP",
  val selectedMaterial: AiSceneMaterialCommand? = null,
  val cameraAction: AiSceneCameraCommand? = null
)

object AiSettingsStore {
  private const val PREFS_NAME = "in3d_ai_settings"
  private const val KEY_PROVIDER = "provider"
  private const val KEY_MODEL = "model"
  private const val KEY_PROXY = "proxy_url"
  private const val KEY_TIMEOUT = "timeout_sec"

  fun load(context: Context): AiSettings {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val pName = prefs.getString(KEY_PROVIDER, AiProviderMode.FIREBASE_AI_LOGIC.name)
    val mName = prefs.getString(KEY_MODEL, AiModelTier.FLASH_3_8.name)
    val proxy = prefs.getString(KEY_PROXY, "") ?: ""
    val timeout = prefs.getInt(KEY_TIMEOUT, 60).coerceIn(30, 60)
    return AiSettings(
      providerMode = runCatching { AiProviderMode.valueOf(pName!!) }.getOrDefault(AiProviderMode.FIREBASE_AI_LOGIC),
      modelTier = runCatching { AiModelTier.valueOf(mName!!) }.getOrDefault(AiModelTier.FLASH_3_8),
      customProxyUrl = proxy,
      timeoutSeconds = timeout
    )
  }

  fun save(context: Context, settings: AiSettings) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
      .putString(KEY_PROVIDER, settings.providerMode.name)
      .putString(KEY_MODEL, settings.modelTier.name)
      .putString(KEY_PROXY, settings.customProxyUrl.trim())
      .putInt(KEY_TIMEOUT, settings.timeoutSeconds.coerceIn(30, 60))
      .apply()
  }
}

object Ai3DGenerator {

  private val httpClient by lazy {
    OkHttpClient.Builder()
      .connectTimeout(25, TimeUnit.SECONDS)
      .readTimeout(60, TimeUnit.SECONDS)
      .writeTimeout(30, TimeUnit.SECONDS)
      .build()
  }

  private val model3dSchema by lazy {
    Schema.obj(
      properties = mapOf(
        "objectName" to Schema.string("Short descriptive 3D asset title"),
        "material" to Schema.obj(
          properties = mapOf(
            "hexColor" to Schema.string("Primary color in #RRGGBB hex"),
            "metallic" to Schema.double("0.0 to 1.0"),
            "roughness" to Schema.double("0.05 to 1.0"),
            "textureType" to Schema.enumeration(listOf("NONE", "CHECKER", "NOISE", "VORONOI", "WOOD", "BRICK", "GRID"))
          )
        ),
        "parts" to Schema.array(
          items = Schema.obj(
            properties = mapOf(
              "shape" to Schema.enumeration(listOf("cube", "sphere", "cylinder", "cone", "torus")),
              "pos" to Schema.array(Schema.double(), "3-element [x, y, z]"),
              "rot" to Schema.array(Schema.double(), "3-element [rx, ry, rz] in degrees"),
              "scale" to Schema.array(Schema.double(), "3-element [sx, sy, sz]")
            )
          ),
          description = "8 to 24 well-proportioned primitive sub-parts"
        )
      )
    )
  }

  private val materialSchema by lazy {
    Schema.obj(
      properties = mapOf(
        "name" to Schema.string("Material name"),
        "hexColor" to Schema.string("#RRGGBB hex color"),
        "metallic" to Schema.double("0.0 to 1.0"),
        "roughness" to Schema.double("0.05 to 1.0"),
        "specular" to Schema.double("0.0 to 1.0"),
        "shaderType" to Schema.enumeration(listOf("PRINCIPLED", "GLASS", "EMISSION", "TRANSPARENT")),
        "ior" to Schema.double("1.0 to 2.5"),
        "transmission" to Schema.double("0.0 to 1.0"),
        "emissionHex" to Schema.string("#RRGGBB hex"),
        "emissionStrength" to Schema.double("0.0 to 3.0"),
        "textureType" to Schema.enumeration(listOf("NONE", "CHECKER", "NOISE", "VORONOI", "WOOD", "BRICK", "GRID")),
        "bumpStrength" to Schema.double("0.0 to 1.0")
      )
    )
  }

  private val meshReportSchema by lazy {
    Schema.obj(
      properties = mapOf(
        "summary" to Schema.string("Concise 1-2 sentence technical mesh diagnostic"),
        "recommendedAction" to Schema.string("Specific modeling action recommended"),
        "suggestedDecimateRatio" to Schema.double("0.2 to 0.9"),
        "needsSolidify" to Schema.boolean("True if thin open surface needs thickness")
      )
    )
  }

  private val flash38JsonModel by lazy {
    Firebase.ai.generativeModel(
      modelName = AiModelTier.FLASH_3_8.modelId,
      generationConfig = generationConfig {
        temperature = 0.4f
        responseMimeType = "application/json"
        responseSchema = model3dSchema
      }
    )
  }

  private val flashLite35JsonModel by lazy {
    Firebase.ai.generativeModel(
      modelName = AiModelTier.FLASH_LITE_3_5.modelId,
      generationConfig = generationConfig {
        temperature = 0.4f
        responseMimeType = "application/json"
        responseSchema = model3dSchema
      }
    )
  }

  private val flash38TextModel by lazy {
    Firebase.ai.generativeModel(modelName = AiModelTier.FLASH_3_8.modelId)
  }

  private val flashLite35TextModel by lazy {
    Firebase.ai.generativeModel(modelName = AiModelTier.FLASH_LITE_3_5.modelId)
  }

  private val flash38MaterialModel by lazy {
    Firebase.ai.generativeModel(
      modelName = AiModelTier.FLASH_3_8.modelId,
      generationConfig = generationConfig {
        temperature = 0.35f
        responseMimeType = "application/json"
        responseSchema = materialSchema
      }
    )
  }

  private val sceneCommandSchema by lazy {
    Schema.obj(
      properties = mapOf(
        "summary" to Schema.string("Short summary of the staged 3D scene commands"),
        "world" to Schema.obj(
          properties = mapOf(
            "enabled" to Schema.boolean("True to generate terrain/world"),
            "biome" to Schema.enumeration(listOf("ALPINE_MOUNTAINS", "ROLLING_MEADOW", "DESERT_DUNES", "VOLCANIC_CRATER", "COASTAL_VALLEY")),
            "includeWater" to Schema.boolean("Include water plane"),
            "includeRoad" to Schema.boolean("Include curved or straight road"),
            "roadStyle" to Schema.enumeration(listOf("CURVED_HIGHWAY", "STRAIGHT_AVENUE", "WINDING_TRAIL")),
            "buildingCount" to Schema.integer("0 to 6 buildings"),
            "treeCount" to Schema.integer("0 to 16 trees")
          )
        ),
        "vehicles" to Schema.array(
          items = Schema.obj(
            properties = mapOf(
              "type" to Schema.enumeration(listOf("SEDAN", "SUV", "SPORTS_CAR", "MOTORCYCLE", "TRUCK", "BUS", "AIRPLANE", "HELICOPTER", "BOAT")),
              "hexColor" to Schema.string("#RRGGBB paint color"),
              "animatePath" to Schema.boolean("True if vehicle should move/drive/fly"),
              "drivePath" to Schema.enumeration(listOf("STRAIGHT_CRUISE", "OVAL_TRACK", "FIGURE_EIGHT", "AIR_ORBIT")),
              "headlightsOn" to Schema.boolean("True to turn headlights on"),
              "cameraFollow" to Schema.boolean("True for chase camera"),
              "scale" to Schema.double("0.5 to 2.5")
            )
          ),
          description = "0 to 3 vehicles to spawn"
        ),
        "characters" to Schema.array(
          items = Schema.obj(
            properties = mapOf(
              "bodyType" to Schema.enumeration(listOf("DEFAULT_HUMAN", "MALE_HUMAN", "FEMALE_HUMAN", "CHILD_HUMAN", "ELDERLY_HUMAN", "ANATOMY_REFERENCE", "CYBER_ROBOT", "CREATURE", "QUADRUPED", "ATHLETIC", "STYLIZED", "HEAVY")),
              "clothingStyle" to Schema.enumeration(listOf("NONE", "CASUAL_TUNIC", "ARMOR_VEST", "LONG_COAT", "ATHLETIC_SUIT")),
              "hairStyle" to Schema.enumeration(listOf("SHORT", "LONG_WAVY", "PONYTAIL", "MOHAWK", "HELMET", "NONE")),
              "materialPreset" to Schema.string("Material finish e.g. Skin Warm, Cyber Metal, Armor Cloth"),
              "withRig" to Schema.boolean("Attach bone rig"),
              "withWalkCycle" to Schema.boolean("Bake walking animation")
            )
          ),
          description = "0 to 2 characters to spawn"
        ),
        "lightingPreset" to Schema.enumeration(listOf("KEEP", "THREE_POINT", "REMBRANDT", "NEON_RIM", "GOLDEN_SUNSET", "PRODUCT_CYC", "DRAMATIC_NOIR")),
        "selectedMaterial" to Schema.obj(
          properties = mapOf(
            "apply" to Schema.boolean("True only if user asks to re-material selected object"),
            "name" to Schema.string("Material name"),
            "hexColor" to Schema.string("#RRGGBB color"),
            "metallic" to Schema.double("0.0 to 1.0"),
            "roughness" to Schema.double("0.05 to 1.0"),
            "shaderType" to Schema.enumeration(listOf("PRINCIPLED", "GLASS", "EMISSION", "TRANSPARENT"))
          )
        ),
        "cameraAction" to Schema.obj(
          properties = mapOf(
            "apply" to Schema.boolean("True if camera angle or turntable orbit is requested"),
            "azimuthDeg" to Schema.double("0 to 360"),
            "elevationDeg" to Schema.double("5 to 80"),
            "distance" to Schema.double("4.0 to 36.0"),
            "orbitAnimation" to Schema.boolean("True to create 360 turntable camera orbit")
          )
        ),
        "expansionAssets" to Schema.array(
          items = Schema.obj(
            properties = mapOf(
              "assetId" to Schema.string("Catalog ID e.g. elec_smart_fridge, elec_washing_machine, elec_ceiling_fan, veh_bullet_train, mil_fighter_jet, mil_helicopter, arch_taj_mahal, arch_eiffel_tower, arch_burj_khalifa, arch_hinged_door, ind_robot_arm, bird_eagle, veh_hypercar"),
              "offsetX" to Schema.double("-20.0 to 20.0"),
              "offsetZ" to Schema.double("-20.0 to 20.0"),
              "playBehavior" to Schema.boolean("True to activate real-world mechanical or path motion")
            )
          ),
          description = "0 to 4 multi-part expansion library models to place and animate"
        )
      )
    )
  }

  private val flash38ReportModel by lazy {
    Firebase.ai.generativeModel(
      modelName = AiModelTier.FLASH_3_8.modelId,
      generationConfig = generationConfig {
        temperature = 0.2f
        responseMimeType = "application/json"
        responseSchema = meshReportSchema
      }
    )
  }

  private val flash38SceneCommandModel by lazy {
    Firebase.ai.generativeModel(
      modelName = AiModelTier.FLASH_3_8.modelId,
      generationConfig = generationConfig {
        temperature = 0.25f
        responseMimeType = "application/json"
        responseSchema = sceneCommandSchema
      }
    )
  }

  private val nanoBananaImageModel by lazy {
    Firebase.ai.generativeModel(
      modelName = "gemini-nano-banana-2.1",
      generationConfig = generationConfig {
        responseModalities = listOf(ResponseModality.IMAGE)
      }
    )
  }

  private fun textModel(settings: AiSettings): GenerativeModel =
    if (settings.modelTier == AiModelTier.FLASH_LITE_3_5) flashLite35TextModel else flash38TextModel

  private fun json3dModel(settings: AiSettings): GenerativeModel =
    if (settings.modelTier == AiModelTier.FLASH_LITE_3_5) flashLite35JsonModel else flash38JsonModel

  private fun timeoutMs(settings: AiSettings): Long =
    (settings.timeoutSeconds.coerceIn(30, 60) * 1000L)

  fun formatReadableError(e: Throwable): String {
    val raw = e.message.orEmpty()
    return when {
      e is TimeoutCancellationException || e is SocketTimeoutException ->
        "AI request timed out. Check your network speed or switch to Gemini 3.5 Flash-Lite in API Settings."
      e is QuotaExceededException || raw.contains("429") || raw.contains("quota", ignoreCase = true) ->
        "Gemini API rate limit or quota reached. Please wait a moment and tap Retry."
      e is UnknownHostException || e is ConnectException ->
        "Network unavailable. Please verify internet access or your custom backend URL."
      raw.contains("403") || raw.contains("App Check", ignoreCase = true) || raw.contains("PERMISSION_DENIED", ignoreCase = true) ->
        "Backend attestation failed (HTTP 403). Ensure Firebase App Check is provisioned and valid for this build."
      raw.contains("401") || raw.contains("API key", ignoreCase = true) ->
        "Authentication rejected (HTTP 401). Check your backend proxy or Firebase AI Logic configuration."
      else -> raw.ifBlank { "AI generation failed. Please tap Retry." }
    }
  }

  private fun callCustomProxy(
    proxyUrl: String,
    modelId: String,
    prompt: String,
    imageBase64: String? = null,
    expectJson: Boolean = false
  ): String {
    val cleanUrl = proxyUrl.trim()
    if (!cleanUrl.startsWith("https://") && !cleanUrl.startsWith("http://")) {
      throw IllegalArgumentException("Custom Backend Proxy URL must start with https://")
    }
    val payload = JSONObject().apply {
      put("model", modelId)
      put("prompt", prompt)
      put("expectJson", expectJson)
      if (imageBase64 != null) put("imageBase64", imageBase64)
    }
    val req = Request.Builder()
      .url(cleanUrl)
      .post(payload.toString().toRequestBody("application/json".toMediaType()))
      .build()
    val res = httpClient.newCall(req).execute()
    val body = res.body?.string().orEmpty()
    if (!res.isSuccessful) {
      throw IllegalStateException("Proxy HTTP ${res.code}: ${body.take(200)}")
    }
    val root = runCatching { JSONObject(body) }.getOrNull()
    return root?.optString("text")?.takeIf { it.isNotBlank() } ?: body
  }

  /**
   * Tests live AI backend connectivity & model availability and measures round-trip latency.
   */
  suspend fun testApiConnection(settings: AiSettings): ApiConnectionTestResult = withContext(Dispatchers.IO) {
    val start = System.currentTimeMillis()
    try {
      val reply = withTimeout(30_000L) {
        if (settings.providerMode == AiProviderMode.CUSTOM_BACKEND_PROXY) {
          callCustomProxy(
            proxyUrl = settings.customProxyUrl,
            modelId = settings.modelTier.modelId,
            prompt = "Reply with OK if IN3D Studio backend is reachable.",
            expectJson = false
          )
        } else {
          val resp = textModel(settings).generateContent("Reply with exactly: OK")
          resp.text.orEmpty()
        }
      }
      val latency = System.currentTimeMillis() - start
      if (reply.isBlank()) {
        ApiConnectionTestResult(false, settings.providerMode.label, settings.modelTier.modelId, latency, "Empty response from model.")
      } else {
        ApiConnectionTestResult(true, settings.providerMode.label, settings.modelTier.modelId, latency, "Connected (${latency}ms): ${reply.take(40)}")
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "API connection test failed", e)
      val latency = System.currentTimeMillis() - start
      ApiConnectionTestResult(false, settings.providerMode.label, settings.modelTier.modelId, latency, formatReadableError(e))
    }
  }

  /**
   * Generates a multi-part 3D structure from text for any of the 6 structural categories.
   */
  suspend fun generate3DStructure(
    prompt: String,
    category: AiGenCategory = AiGenCategory.GENERAL,
    settings: AiSettings = AiSettings()
  ): Result<AiGeneratedAsset> = withContext(Dispatchers.IO) {
    try {
      val fullPrompt = """
        You are an expert 3D CAD & Blender mesh architect.
        Category: ${category.label} (${category.promptHint})
        User Request: $prompt
        Construct a coherent, watertight-looking multi-part 3D assembly centered around X=0, Z=0 with base resting near Y=0.
        Use 8 to 22 well-proportioned primitive parts (cube, sphere, cylinder, cone, torus) with realistic positions, rotations, and scales.
      """.trimIndent()

      val jsonText = withTimeout(timeoutMs(settings)) {
        if (settings.providerMode == AiProviderMode.CUSTOM_BACKEND_PROXY) {
          callCustomProxy(settings.customProxyUrl, settings.modelTier.modelId, fullPrompt, expectJson = true)
        } else {
          val response = json3dModel(settings).generateContent(fullPrompt)
          response.text ?: throw IllegalStateException("Model returned an empty response.")
        }
      }
      Result.success(parse3DAssetJson(jsonText, prompt))
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "3D structure generation failed", e)
      Result.failure(Exception(formatReadableError(e)))
    }
  }

  /**
   * Feature 2: Image-to-3D reconstruction using multimodal vision input.
   */
  suspend fun generateFromImage(
    bitmap: Bitmap,
    promptHint: String,
    settings: AiSettings = AiSettings()
  ): Result<AiGeneratedAsset> = withContext(Dispatchers.IO) {
    try {
      val scaled = scaleBitmapSafely(bitmap, 768)
      val instruction = """
        Analyze the object in this reference image and reconstruct it as a multi-part 3D primitive model.
        Additional hint: ${promptHint.ifBlank { "Match exact silhouette, parts, and dominant colors from the photo." }}
        Return valid JSON matching the 3D object schema.
      """.trimIndent()

      val jsonText = withTimeout(timeoutMs(settings)) {
        if (settings.providerMode == AiProviderMode.CUSTOM_BACKEND_PROXY) {
          val baos = ByteArrayOutputStream()
          scaled.compress(Bitmap.CompressFormat.JPEG, 82, baos)
          val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
          callCustomProxy(settings.customProxyUrl, settings.modelTier.modelId, instruction, imageBase64 = b64, expectJson = true)
        } else {
          val response = json3dModel(settings).generateContent(
            content {
              image(scaled)
              text(instruction)
            }
          )
          response.text ?: throw IllegalStateException("Model returned an empty response.")
        }
      }
      if (scaled !== bitmap && !scaled.isRecycled) scaled.recycle()
      Result.success(parse3DAssetJson(jsonText, promptHint.ifBlank { "Photo_3D" }))
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Image-to-3D generation failed", e)
      Result.failure(Exception(formatReadableError(e)))
    }
  }

  /**
   * Feature 8: AI Texture Generator via gemini-nano-banana-2.1.
   */
  suspend fun generateTextureBitmap(
    prompt: String,
    settings: AiSettings = AiSettings()
  ): Result<Bitmap> = withContext(Dispatchers.IO) {
    try {
      val texPrompt = "Seamless tileable top-down PBR albedo surface texture of: $prompt. Clean flat lighting, no shadows, high detail."
      val bmp = withTimeout(timeoutMs(settings)) {
        val response = nanoBananaImageModel.generateContent(texPrompt)
        val imagePart = response.candidates.firstOrNull()
          ?.content?.parts?.filterIsInstance<ImagePart>()
          ?.firstOrNull()
        imagePart?.image ?: throw IllegalStateException("No texture image was returned by Gemini.")
      }
      Result.success(bmp)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "AI texture generation failed", e)
      Result.failure(Exception(formatReadableError(e)))
    }
  }

  /**
   * Feature 9: AI Material Generator producing full PBR shader settings.
   */
  suspend fun generatePbrMaterial(
    prompt: String,
    settings: AiSettings = AiSettings()
  ): Result<PbrMaterial> = withContext(Dispatchers.IO) {
    try {
      val matPrompt = "Design realistic Blender Principled BSDF / Glass / Emission PBR material values for: $prompt"
      val jsonText = withTimeout(timeoutMs(settings)) {
        if (settings.providerMode == AiProviderMode.CUSTOM_BACKEND_PROXY) {
          callCustomProxy(settings.customProxyUrl, settings.modelTier.modelId, matPrompt, expectJson = true)
        } else {
          flash38MaterialModel.generateContent(matPrompt).text
            ?: throw IllegalStateException("Empty material response.")
        }
      }
      val j = JSONObject(jsonText)
      val baseHex = j.optString("hexColor", "#B0BEC5")
      val emHex = j.optString("emissionHex", "#000000")
      val shaderStr = j.optString("shaderType", "PRINCIPLED")
      val texStr = j.optString("textureType", "NONE")
      val mat = PbrMaterial(
        name = j.optString("name", prompt.take(20)).ifBlank { "AI_Material" },
        baseColor = parseHexColor(baseHex, Color(0xFFB0BEC5)),
        metallic = j.optDouble("metallic", 0.1).toFloat().coerceIn(0f, 1f),
        roughness = j.optDouble("roughness", 0.35).toFloat().coerceIn(0.05f, 1f),
        specular = j.optDouble("specular", 0.5).toFloat().coerceIn(0f, 1f),
        shaderType = runCatching { ShaderType.valueOf(shaderStr) }.getOrDefault(ShaderType.PRINCIPLED),
        ior = j.optDouble("ior", 1.45).toFloat().coerceIn(1f, 2.5f),
        transmission = j.optDouble("transmission", 0.0).toFloat().coerceIn(0f, 1f),
        emissionColor = parseHexColor(emHex, Color.Black),
        emissionStrength = j.optDouble("emissionStrength", 0.0).toFloat().coerceIn(0f, 3f),
        textureType = runCatching { TextureType.valueOf(texStr) }.getOrDefault(TextureType.NONE),
        bumpStrength = j.optDouble("bumpStrength", 0.0).toFloat().coerceIn(0f, 1f)
      )
      if (mat.shaderType == ShaderType.GLASS) {
        mat.transmission = mat.transmission.coerceAtLeast(0.7f)
        mat.alpha = 0.45f
      } else if (mat.shaderType == ShaderType.TRANSPARENT) {
        mat.alpha = 0.5f
      }
      Result.success(mat)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "AI material generation failed", e)
      Result.failure(Exception(formatReadableError(e)))
    }
  }

  /**
   * Features 10 & 11: AI Model Repair & AI Mesh Optimization analysis.
   */
  suspend fun analyzeMeshForAction(
    mesh: Mesh3D,
    objectName: String,
    isRepairMode: Boolean,
    settings: AiSettings = AiSettings()
  ): Result<AiMeshReport> = withContext(Dispatchers.IO) {
    try {
      val verts = mesh.vertices.size
      val faces = mesh.faces.size
      val edges = mesh.edges.size
      val task = if (isRepairMode) {
        "Analyze mesh '$objectName' ($verts verts, $edges edges, $faces faces) for manifold repair, degenerate faces, and thin-wall solidification."
      } else {
        "Analyze mesh '$objectName' ($verts verts, $faces faces) to recommend optimal decimation ratio (0.2..0.9) for a 4GB RAM Android tablet."
      }
      val jsonText = withTimeout(timeoutMs(settings)) {
        if (settings.providerMode == AiProviderMode.CUSTOM_BACKEND_PROXY) {
          callCustomProxy(settings.customProxyUrl, settings.modelTier.modelId, task, expectJson = true)
        } else {
          flash38ReportModel.generateContent(task).text
            ?: throw IllegalStateException("Empty mesh report response.")
        }
      }
      val j = JSONObject(jsonText)
      Result.success(
        AiMeshReport(
          summary = j.optString("summary", "Mesh inspected cleanly."),
          recommendedAction = j.optString("recommendedAction", if (isRepairMode) "Repair & Recalculate Normals" else "Decimate Mesh"),
          suggestedDecimateRatio = j.optDouble("suggestedDecimateRatio", 0.55).toFloat().coerceIn(0.2f, 0.9f),
          needsSolidify = j.optBoolean("needsSolidify", false)
        )
      )
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "AI mesh analysis failed", e)
      Result.failure(Exception(formatReadableError(e)))
    }
  }

  /**
   * Feature 12: Streaming AI Modeling Assistant aware of current scene & selected mesh.
   */
  fun askModelingAssistantStream(
    question: String,
    sceneSummary: String,
    settings: AiSettings = AiSettings()
  ): Flow<String> = flow {
    val prompt = """
      You are an expert Blender & IN3D Studio 3D modeling assistant.
      Current Scene Context: $sceneSummary
      User Question: $question
      Give clear, actionable steps referencing Edit Mode tools (Extrude, Inset, Bevel, Loop Cut, Knife, Bridge, Boolean, UV Unwrap), Sculpt brushes, or PBR materials.
    """.trimIndent()

    if (settings.providerMode == AiProviderMode.CUSTOM_BACKEND_PROXY) {
      val full = withTimeout(timeoutMs(settings)) {
        callCustomProxy(settings.customProxyUrl, settings.modelTier.modelId, prompt, expectJson = false)
      }
      emit(full)
    } else {
      val acc = StringBuilder()
      withTimeout(timeoutMs(settings)) {
        textModel(settings).generateContentStream(prompt).collect { chunk ->
          val part = chunk.text.orEmpty()
          if (part.isNotEmpty()) {
            acc.append(part)
            emit(acc.toString())
          }
        }
      }
      if (acc.isEmpty()) throw IllegalStateException("Assistant returned an empty response.")
    }
  }.flowOn(Dispatchers.IO)

  /**
   * Feature 13: AI Prompt Assistant expanding simple ideas into detailed 3D prompts.
   */
  suspend fun enhancePrompt(
    shortIdea: String,
    category: AiGenCategory,
    settings: AiSettings = AiSettings()
  ): Result<String> = withContext(Dispatchers.IO) {
    try {
      val prompt = """
        Rewrite this brief 3D modeling idea into a single concise, richly descriptive 3D asset prompt (max 35 words) tailored for '${category.label}', specifying silhouette, key structural components, and surface materials:
        "$shortIdea"
      """.trimIndent()
      val enhanced = withTimeout(30_000L) {
        if (settings.providerMode == AiProviderMode.CUSTOM_BACKEND_PROXY) {
          callCustomProxy(settings.customProxyUrl, settings.modelTier.modelId, prompt, expectJson = false)
        } else {
          textModel(settings).generateContent(prompt).text.orEmpty()
        }
      }.trim().removeSurrounding("\"")
      if (enhanced.isBlank()) throw IllegalStateException("Prompt assistant returned empty text.")
      Result.success(enhanced)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Prompt assistant failed", e)
      Result.failure(Exception(formatReadableError(e)))
    }
  }

  /**
   * Feature 14: Structured AI Scene Command Assistant translating natural language prompts
   * into real multi-part 3D engine operations (worlds, vehicles, characters, lighting, materials, camera).
   */
  suspend fun planSceneCommands(
    instruction: String,
    sceneSummary: String,
    settings: AiSettings = AiSettings()
  ): Result<AiSceneCommandPlan> = withContext(Dispatchers.IO) {
    try {
      val prompt = """
        You are the IN3D Studio Scene Director. Translate the user's request into a structured JSON execution plan using ONLY the allowed schema enums.
        Current Scene: $sceneSummary
        User Command: "$instruction"
        Rules:
        - Set world.enabled=true only when terrain, city, mountain, desert, coastal, or map environment is requested.
        - Add vehicles or characters only if explicitly requested or clearly implied (e.g. chase scene).
        - Set lightingPreset to KEEP unless lighting/mood/time-of-day is mentioned.
        - Set selectedMaterial.apply=true only when changing the selected object's color/material/shader.
        - Set cameraAction.apply=true when framing, aerial view, or camera orbit animation is requested.
      """.trimIndent()

      val jsonText = withTimeout(timeoutMs(settings)) {
        if (settings.providerMode == AiProviderMode.CUSTOM_BACKEND_PROXY) {
          callCustomProxy(settings.customProxyUrl, settings.modelTier.modelId, prompt, expectJson = true)
        } else {
          flash38SceneCommandModel.generateContent(prompt).text
            ?: throw IllegalStateException("Empty scene command response.")
        }
      }
      Result.success(parseSceneCommandPlanJson(jsonText))
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "AI scene command planning failed", e)
      Result.failure(Exception(formatReadableError(e)))
    }
  }

  fun parseSceneCommandPlanJson(rawJson: String): AiSceneCommandPlan {
    val root = JSONObject(rawJson.trim())
    val worldObj = root.optJSONObject("world")
    val worldCmd = if (worldObj != null && worldObj.optBoolean("enabled", false)) {
      AiSceneWorldCommand(
        enabled = true,
        biomeName = worldObj.optString("biome", "ALPINE_MOUNTAINS"),
        includeWater = worldObj.optBoolean("includeWater", true),
        includeRoad = worldObj.optBoolean("includeRoad", true),
        roadStyleName = worldObj.optString("roadStyle", "CURVED_HIGHWAY"),
        buildingCount = worldObj.optInt("buildingCount", 2).coerceIn(0, 6),
        treeCount = worldObj.optInt("treeCount", 6).coerceIn(0, 16)
      )
    } else null

    val vehicles = mutableListOf<AiSceneVehicleCommand>()
    root.optJSONArray("vehicles")?.let { arr ->
      for (i in 0 until minOf(arr.length(), 3)) {
        val v = arr.optJSONObject(i) ?: continue
        vehicles.add(
          AiSceneVehicleCommand(
            typeName = v.optString("type", "SPORTS_CAR"),
            hexColor = v.optString("hexColor", "#D32F2F"),
            animatePath = v.optBoolean("animatePath", false),
            drivePathName = v.optString("drivePath", "OVAL_TRACK"),
            headlightsOn = v.optBoolean("headlightsOn", true),
            cameraFollow = v.optBoolean("cameraFollow", false),
            scale = v.optDouble("scale", 1.0).toFloat().coerceIn(0.5f, 2.5f)
          )
        )
      }
    }

    val characters = mutableListOf<AiSceneCharacterCommand>()
    root.optJSONArray("characters")?.let { arr ->
      for (i in 0 until minOf(arr.length(), 2)) {
        val c = arr.optJSONObject(i) ?: continue
        characters.add(
          AiSceneCharacterCommand(
            bodyTypeName = c.optString("bodyType", "DEFAULT_HUMAN"),
            clothingStyleName = c.optString("clothingStyle", "CASUAL_TUNIC"),
            hairStyleName = c.optString("hairStyle", "SHORT"),
            materialPreset = c.optString("materialPreset", "Skin Warm"),
            withRig = c.optBoolean("withRig", true),
            withWalkCycle = c.optBoolean("withWalkCycle", false)
          )
        )
      }
    }

    val matObj = root.optJSONObject("selectedMaterial")
    val matCmd = if (matObj != null && matObj.optBoolean("apply", false)) {
      AiSceneMaterialCommand(
        apply = true,
        name = matObj.optString("name", "AI Material"),
        hexColor = matObj.optString("hexColor", "#B0BEC5"),
        metallic = matObj.optDouble("metallic", 0.2).toFloat().coerceIn(0f, 1f),
        roughness = matObj.optDouble("roughness", 0.35).toFloat().coerceIn(0.05f, 1f),
        shaderTypeName = matObj.optString("shaderType", "PRINCIPLED")
      )
    } else null

    val camObj = root.optJSONObject("cameraAction")
    val camCmd = if (camObj != null && camObj.optBoolean("apply", false)) {
      AiSceneCameraCommand(
        apply = true,
        azimuthDeg = camObj.optDouble("azimuthDeg", 38.0).toFloat(),
        elevationDeg = camObj.optDouble("elevationDeg", 22.0).toFloat().coerceIn(5f, 80f),
        distance = camObj.optDouble("distance", 12.0).toFloat().coerceIn(4f, 36f),
        orbitAnimation = camObj.optBoolean("orbitAnimation", false)
      )
    } else null

    val expList = mutableListOf<AiSceneExpansionCommand>()
    root.optJSONArray("expansionAssets")?.let { arr ->
      for (i in 0 until minOf(arr.length(), 4)) {
        val e = arr.optJSONObject(i) ?: continue
        val aid = e.optString("assetId", "")
        if (aid.isNotBlank()) {
          expList.add(
            AiSceneExpansionCommand(
              assetId = aid,
              offsetX = e.optDouble("offsetX", 0.0).toFloat().coerceIn(-30f, 30f),
              offsetZ = e.optDouble("offsetZ", 0.0).toFloat().coerceIn(-30f, 30f),
              playBehavior = e.optBoolean("playBehavior", true)
            )
          )
        }
      }
    }

    return AiSceneCommandPlan(
      summary = root.optString("summary", "Executed AI scene directive."),
      world = worldCmd,
      vehicles = vehicles,
      characters = characters,
      expansionAssets = expList,
      lightingPresetName = root.optString("lightingPreset", "KEEP"),
      selectedMaterial = matCmd,
      cameraAction = camCmd
    )
  }

  private fun parse3DAssetJson(rawJson: String, fallbackName: String): AiGeneratedAsset {
    val clean = rawJson.trim()
      .removePrefix("```json")
      .removePrefix("```")
      .removeSuffix("```")
      .trim()
    val modelJson = JSONObject(clean)
    val objName = modelJson.optString("objectName", fallbackName.take(20)).ifBlank { "AI_Model" }

    val matJson = modelJson.optJSONObject("material")
    val hex = matJson?.optString("hexColor", "#E87D0D") ?: "#E87D0D"
    val texName = matJson?.optString("textureType", "NONE") ?: "NONE"
    val material = PbrMaterial(
      name = "AI_${objName}_Mat",
      baseColor = parseHexColor(hex, Color(0xFFE87D0D)),
      metallic = (matJson?.optDouble("metallic", 0.2)?.toFloat() ?: 0.2f).coerceIn(0f, 1f),
      roughness = (matJson?.optDouble("roughness", 0.4)?.toFloat() ?: 0.4f).coerceIn(0.05f, 1f),
      textureType = runCatching { TextureType.valueOf(texName) }.getOrDefault(TextureType.NONE)
    )

    val combinedVertices = mutableListOf<Vertex>()
    val combinedFaces = mutableListOf<Face>()
    var vOffset = 0
    var fOffset = 0

    val partsArray = modelJson.getJSONArray("parts")
    val maxParts = minOf(partsArray.length(), 25)
    if (maxParts == 0) throw IllegalStateException("AI returned 0 geometric parts.")

    for (i in 0 until maxParts) {
      val part = partsArray.getJSONObject(i)
      val shape = part.optString("shape", "cube")
      val posArr = part.optJSONArray("pos")
      val rotArr = part.optJSONArray("rot")
      val scaleArr = part.optJSONArray("scale")

      val px = posArr?.optDouble(0, 0.0)?.toFloat()?.takeIf { it.isFinite() } ?: 0f
      val py = posArr?.optDouble(1, 0.0)?.toFloat()?.takeIf { it.isFinite() } ?: 0f
      val pz = posArr?.optDouble(2, 0.0)?.toFloat()?.takeIf { it.isFinite() } ?: 0f

      val rx = rotArr?.optDouble(0, 0.0)?.toFloat()?.takeIf { it.isFinite() } ?: 0f
      val ry = rotArr?.optDouble(1, 0.0)?.toFloat()?.takeIf { it.isFinite() } ?: 0f
      val rz = rotArr?.optDouble(2, 0.0)?.toFloat()?.takeIf { it.isFinite() } ?: 0f

      val sx = (scaleArr?.optDouble(0, 1.0)?.toFloat()?.takeIf { it.isFinite() } ?: 1f).coerceIn(0.05f, 20f)
      val sy = (scaleArr?.optDouble(1, 1.0)?.toFloat()?.takeIf { it.isFinite() } ?: 1f).coerceIn(0.05f, 20f)
      val sz = (scaleArr?.optDouble(2, 1.0)?.toFloat()?.takeIf { it.isFinite() } ?: 1f).coerceIn(0.05f, 20f)

      val basePartMesh = when (shape.lowercase()) {
        "sphere" -> Primitives.createUvSphere(0.5f, 32, 64)
        "cylinder" -> Primitives.createCylinder(0.5f, 1.0f, 64)
        "cone" -> Primitives.createCone(0.5f, 1.0f, 64)
        "torus" -> Primitives.createTorus(0.5f, 0.18f, 64, 32)
        else -> Primitives.createCube(1.0f)
      }

      val transformMat = Mat4.translation(px, py, pz) *
        (Mat4.rotationZ((rz * Math.PI / 180.0).toFloat()) *
          Mat4.rotationY((ry * Math.PI / 180.0).toFloat()) *
          Mat4.rotationX((rx * Math.PI / 180.0).toFloat())) *
        Mat4.scale(sx, sy, sz)

      val idMap = HashMap<Int, Int>(basePartMesh.vertices.size * 2)
      for (v in basePartMesh.vertices) {
        val newId = vOffset++
        idMap[v.id] = newId
        combinedVertices.add(Vertex(newId, transformMat.transformPoint(v.position), uv = v.uv))
      }
      for (f in basePartMesh.faces) {
        val newIndices = f.vertexIndices.mapNotNull { idMap[it] }
        if (newIndices.size >= 3) {
          combinedFaces.add(Face(fOffset++, newIndices))
        }
      }
    }

    val finalMesh = Mesh3D(combinedVertices, mutableListOf(), combinedFaces)
    if (finalMesh.faces.size < 300) {
      finalMesh.subdivide(1, smooth = true)
    }
    return AiGeneratedAsset(objName, finalMesh, material)
  }

  private fun parseHexColor(hex: String, fallback: Color): Color {
    return try {
      val clean = if (hex.startsWith("#")) hex else "#$hex"
      Color(android.graphics.Color.parseColor(clean))
    } catch (_: Exception) {
      fallback
    }
  }

  private fun scaleBitmapSafely(src: Bitmap, maxDim: Int): Bitmap {
    if (src.width <= maxDim && src.height <= maxDim) return src
    val scale = maxDim.toFloat() / maxOf(src.width, src.height)
    val tw = (src.width * scale).toInt().coerceAtLeast(1)
    val th = (src.height * scale).toInt().coerceAtLeast(1)
    return Bitmap.createScaledBitmap(src, tw, th, true)
  }
}
