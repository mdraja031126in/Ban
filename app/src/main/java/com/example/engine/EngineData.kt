package com.example.engine

import androidx.compose.ui.graphics.Color
import com.example.model3d.*
import kotlin.math.PI

data class Transform3D(
  var position: Vec3 = Vec3.ZERO,
  var rotation: Vec3 = Vec3.ZERO, // Euler angles in degrees
  var scale: Vec3 = Vec3.ONE
) {
  fun toMatrix(): Mat4 {
    val t = Mat4.translation(position.x, position.y, position.z)
    val rx = Mat4.rotationX((rotation.x * PI / 180f).toFloat())
    val ry = Mat4.rotationY((rotation.y * PI / 180f).toFloat())
    val rz = Mat4.rotationZ((rotation.z * PI / 180f).toFloat())
    val s = Mat4.scale(scale.x, scale.y, scale.z)
    return t * (rz * ry * rx) * s
  }

  fun clone(): Transform3D = Transform3D(position, rotation, scale)
}

data class PbrMaterial(
  var name: String = "Principled BSDF",
  var baseColor: Color = Color(0xFFC0C0C8),
  var metallic: Float = 0.1f,
  var roughness: Float = 0.4f,
  var specular: Float = 0.5f,
  var emissionColor: Color = Color.Black,
  var emissionStrength: Float = 0f,
  var alpha: Float = 1.0f,
  var matcap: MatCapPreset = MatCapPreset.STUDIO_GRAY,
  var textureType: TextureType = TextureType.NONE,
  var textureScale: Float = 4.0f,
  var customTextureId: String? = null,
  var shaderType: ShaderType = ShaderType.PRINCIPLED,
  var ior: Float = 1.45f,
  var transmission: Float = 0f,
  var bumpStrength: Float = 0f,
  var normalStrength: Float = 0f,
  var normalMapId: String? = null,
  var subsurface: Float = 0f,
  var anisotropy: Float = 0f,
  var displacementStrength: Float = 0f,
  var fresnelStrength: Float = 0.85f,
  var volumeDensity: Float = 0.65f,
  var emissionTempKelvin: Float = 2400f,
  var causticsStrength: Float = 0.6f,
  var doubleSided: Boolean = false,
  var uvScaleX: Float = 1.0f,
  var uvScaleY: Float = 1.0f,
  var uvOffsetX: Float = 0.0f,
  var uvOffsetY: Float = 0.0f,
  var uvRotationDeg: Float = 0.0f,
  var smoothShading: Boolean = true,
  var autoSmoothAngleDeg: Float = 45f,
  var roughnessMapId: String? = null,
  var metallicMapId: String? = null,
  var displacementMapId: String? = null,
  var bumpMapId: String? = null,
  var opacityMapId: String? = null,
  var emissionMapId: String? = null,
  var aoMapId: String? = null,
  var clearcoat: Float = 0f,
  var clearcoatRoughness: Float = 0.1f,
  var metallicEnabled: Boolean = true,
  var roughnessEnabled: Boolean = true,
  var emissiveEnabled: Boolean = true
) {
  val effectiveMetallic: Float
    get() = if (metallicEnabled) metallic.coerceIn(0f, 1f) else 0f

  val effectiveRoughness: Float
    get() = if (roughnessEnabled) roughness.coerceIn(0.01f, 1f) else 0.85f

  val effectiveEmissionStrength: Float
    get() = if (emissiveEnabled) emissionStrength.coerceIn(0f, 10f) else 0f

  fun mapIdForSlot(slot: TextureMapSlot): String? = when (slot) {
    TextureMapSlot.ALBEDO -> customTextureId
    TextureMapSlot.NORMAL -> normalMapId
    TextureMapSlot.ROUGHNESS -> roughnessMapId
    TextureMapSlot.METALLIC -> metallicMapId
    TextureMapSlot.DISPLACEMENT -> displacementMapId
    TextureMapSlot.BUMP -> bumpMapId
    TextureMapSlot.OPACITY -> opacityMapId
    TextureMapSlot.EMISSION -> emissionMapId
    TextureMapSlot.AMBIENT_OCCLUSION -> aoMapId
  }

  fun withMapSlot(slot: TextureMapSlot, textureId: String?): PbrMaterial = when (slot) {
    TextureMapSlot.ALBEDO -> copy(
      customTextureId = textureId,
      textureType = if (textureId != null) TextureType.CUSTOM_IMAGE else if (textureType == TextureType.CUSTOM_IMAGE) TextureType.NONE else textureType
    )
    TextureMapSlot.NORMAL -> copy(
      normalMapId = textureId,
      normalStrength = if (textureId != null && normalStrength < 0.05f) 0.85f else if (textureId == null) 0f else normalStrength
    )
    TextureMapSlot.ROUGHNESS -> copy(roughnessMapId = textureId)
    TextureMapSlot.METALLIC -> copy(metallicMapId = textureId)
    TextureMapSlot.DISPLACEMENT -> copy(
      displacementMapId = textureId,
      displacementStrength = if (textureId != null && displacementStrength < 0.02f) 0.15f else if (textureId == null) 0f else displacementStrength
    )
    TextureMapSlot.BUMP -> copy(
      bumpMapId = textureId,
      bumpStrength = if (textureId != null && bumpStrength < 0.05f) 0.55f else if (textureId == null) 0f else bumpStrength
    )
    TextureMapSlot.OPACITY -> copy(opacityMapId = textureId)
    TextureMapSlot.EMISSION -> copy(
      emissionMapId = textureId,
      emissiveEnabled = if (textureId != null) true else emissiveEnabled,
      emissionStrength = if (textureId != null && emissionStrength < 0.1f) 1.5f else emissionStrength
    )
    TextureMapSlot.AMBIENT_OCCLUSION -> copy(aoMapId = textureId)
  }

  fun clone(): PbrMaterial = copy()
}

enum class TextureMapSlot(val label: String) {
  ALBEDO("Albedo"),
  NORMAL("Normal"),
  ROUGHNESS("Roughness"),
  METALLIC("Metallic"),
  DISPLACEMENT("Displacement"),
  BUMP("Bump"),
  OPACITY("Opacity"),
  EMISSION("Emission"),
  AMBIENT_OCCLUSION("Ambient Occlusion")
}

enum class StudioLightingPreset(val label: String) {
  THREE_POINT("3-Point Studio"),
  REMBRANDT("Rembrandt Portrait"),
  NEON_RIM("Cyber Neon Rim"),
  GOLDEN_SUNSET("Golden Sunset"),
  PRODUCT_CYC("Product Cyclorama"),
  DRAMATIC_NOIR("Dramatic Noir")
}

enum class EnvironmentScenePreset(val label: String) {
  MOUNTAIN_LANDSCAPE("Mountain Terrain"),
  FOREST_CLEARING("Forest Clearing"),
  CITY_ROAD("City Street"),
  INDOOR_GALLERY("Indoor Gallery"),
  OCEAN_SHORE("Ocean Coast"),
  COURTYARD("Stone Courtyard")
}

enum class ViewportQualityPreset(val label: String) {
  LOW("Low"),
  MEDIUM("Medium"),
  HIGH("High"),
  ULTRA("Ultra")
}

enum class GridStyle(val label: String) {
  STANDARD("Standard"),
  TECHNICAL_DRAFTING("Drafting"),
  BLUEPRINT("Blueprint"),
  RADIAL("Radial"),
  CUSTOM_TEXTURE("Custom Image")
}

enum class AppThemeMode(val label: String) {
  BLENDER_DARK("Blender Dark"),
  MIDNIGHT_BLUE("Midnight Slate"),
  STUDIO_LIGHT("High Contrast Studio"),
  MONOCHROME("Black Theme (B&W)"),
  MONOCHROME_WHITE("White Theme (B&W)")
}

enum class VfxQualityTier(val label: String, val badge: String) {
  DRAFT("Draft (Fast Preview)", "Draft"),
  LOW("Low (2xAA / Fast Sim)", "Low"),
  MEDIUM("Medium (Balanced)", "Med"),
  HIGH("High (Caustics + Soft Shadow)", "High"),
  ULTRA("Ultra (Multi-Pass + Bloom)", "Ultra"),
  CINEMATIC("Cinematic (GI + Volumetrics + ACES)", "Cine"),
  PHOTOREALISTIC_FINAL("Photorealistic Final Render", "Photo"),
  PRODUCTION("Production Render (Ray + SSR + 16xAA)", "Prod")
}

data class VfxRenderConfig(
  val qualityTier: VfxQualityTier = VfxQualityTier.HIGH,
  val simulationResolution: Int = 18,
  val particleResolution: Float = 1.0f,
  val volumeResolution: Int = 28,
  val shadowQuality: Int = 2, // 0=Off, 1=Hard, 2=Soft PCF, 3=Contact+Area
  val reflectionQuality: Int = 2, // 0=Off, 1=HDRI, 2=Fresnel+SSR
  val refractionQuality: Int = 2, // 0=Off, 1=Simple, 2=IOR+Caustics
  val textureQuality: Int = 2, // 0=Low, 1=Med, 2=Full
  val aaSamples: Int = 4,
  val renderSamples: Int = 64,
  val denoisingEnabled: Boolean = true,
  val taaEnabled: Boolean = true,
  val volumetricLighting: Boolean = true,
  val giBounces: Int = 2,
  val causticsEnabled: Boolean = true,
  val bloomIntensity: Float = 0.45f,
  val acesToneMapping: Boolean = true,
  val colorGradingExposure: Float = 1.05f,
  val simulationAccuracy: Int = 3, // substeps
  val ssrEnabled: Boolean = true,
  val contactShadowsEnabled: Boolean = true,
  val rayTracingEnabled: Boolean = false
) {
  companion object {
    fun forTier(tier: VfxQualityTier, lowMemory: Boolean = false): VfxRenderConfig {
      val base = when (tier) {
        VfxQualityTier.DRAFT -> VfxRenderConfig(
          qualityTier = tier, simulationResolution = 10, particleResolution = 0.4f, volumeResolution = 12,
          shadowQuality = 0, reflectionQuality = 0, refractionQuality = 0, textureQuality = 0,
          aaSamples = 1, renderSamples = 8, denoisingEnabled = false, taaEnabled = false,
          volumetricLighting = false, giBounces = 0, causticsEnabled = false, bloomIntensity = 0f,
          acesToneMapping = false, colorGradingExposure = 1.0f, simulationAccuracy = 1,
          ssrEnabled = false, contactShadowsEnabled = false, rayTracingEnabled = false
        )
        VfxQualityTier.LOW -> VfxRenderConfig(
          qualityTier = tier, simulationResolution = 12, particleResolution = 0.6f, volumeResolution = 16,
          shadowQuality = 1, reflectionQuality = 1, refractionQuality = 1, textureQuality = 1,
          aaSamples = 2, renderSamples = 16, denoisingEnabled = false, taaEnabled = false,
          volumetricLighting = false, giBounces = 1, causticsEnabled = false, bloomIntensity = 0.15f,
          acesToneMapping = true, colorGradingExposure = 1.0f, simulationAccuracy = 2,
          ssrEnabled = false, contactShadowsEnabled = false, rayTracingEnabled = false
        )
        VfxQualityTier.MEDIUM -> VfxRenderConfig(
          qualityTier = tier, simulationResolution = 15, particleResolution = 0.8f, volumeResolution = 22,
          shadowQuality = 2, reflectionQuality = 1, refractionQuality = 1, textureQuality = 1,
          aaSamples = 2, renderSamples = 32, denoisingEnabled = true, taaEnabled = true,
          volumetricLighting = true, giBounces = 1, causticsEnabled = true, bloomIntensity = 0.3f,
          acesToneMapping = true, colorGradingExposure = 1.02f, simulationAccuracy = 2,
          ssrEnabled = false, contactShadowsEnabled = true, rayTracingEnabled = false
        )
        VfxQualityTier.HIGH -> VfxRenderConfig(
          qualityTier = tier, simulationResolution = 18, particleResolution = 1.0f, volumeResolution = 28,
          shadowQuality = 2, reflectionQuality = 2, refractionQuality = 2, textureQuality = 2,
          aaSamples = 4, renderSamples = 64, denoisingEnabled = true, taaEnabled = true,
          volumetricLighting = true, giBounces = 2, causticsEnabled = true, bloomIntensity = 0.45f,
          acesToneMapping = true, colorGradingExposure = 1.05f, simulationAccuracy = 3,
          ssrEnabled = true, contactShadowsEnabled = true, rayTracingEnabled = false
        )
        VfxQualityTier.ULTRA -> VfxRenderConfig(
          qualityTier = tier, simulationResolution = 20, particleResolution = 1.25f, volumeResolution = 36,
          shadowQuality = 3, reflectionQuality = 2, refractionQuality = 2, textureQuality = 2,
          aaSamples = 6, renderSamples = 96, denoisingEnabled = true, taaEnabled = true,
          volumetricLighting = true, giBounces = 3, causticsEnabled = true, bloomIntensity = 0.58f,
          acesToneMapping = true, colorGradingExposure = 1.08f, simulationAccuracy = 4,
          ssrEnabled = true, contactShadowsEnabled = true, rayTracingEnabled = true
        )
        VfxQualityTier.CINEMATIC -> VfxRenderConfig(
          qualityTier = tier, simulationResolution = 22, particleResolution = 1.4f, volumeResolution = 44,
          shadowQuality = 3, reflectionQuality = 2, refractionQuality = 2, textureQuality = 2,
          aaSamples = 8, renderSamples = 128, denoisingEnabled = true, taaEnabled = true,
          volumetricLighting = true, giBounces = 4, causticsEnabled = true, bloomIntensity = 0.68f,
          acesToneMapping = true, colorGradingExposure = 1.12f, simulationAccuracy = 5,
          ssrEnabled = true, contactShadowsEnabled = true, rayTracingEnabled = true
        )
        VfxQualityTier.PHOTOREALISTIC_FINAL -> VfxRenderConfig(
          qualityTier = tier, simulationResolution = 24, particleResolution = 1.6f, volumeResolution = 54,
          shadowQuality = 3, reflectionQuality = 2, refractionQuality = 2, textureQuality = 2,
          aaSamples = 12, renderSamples = 256, denoisingEnabled = true, taaEnabled = true,
          volumetricLighting = true, giBounces = 5, causticsEnabled = true, bloomIntensity = 0.72f,
          acesToneMapping = true, colorGradingExposure = 1.15f, simulationAccuracy = 6,
          ssrEnabled = true, contactShadowsEnabled = true, rayTracingEnabled = true
        )
        VfxQualityTier.PRODUCTION -> VfxRenderConfig(
          qualityTier = tier, simulationResolution = 26, particleResolution = 1.8f, volumeResolution = 60,
          shadowQuality = 3, reflectionQuality = 2, refractionQuality = 2, textureQuality = 2,
          aaSamples = 16, renderSamples = 256, denoisingEnabled = true, taaEnabled = true,
          volumetricLighting = true, giBounces = 5, causticsEnabled = true, bloomIntensity = 0.78f,
          acesToneMapping = true, colorGradingExposure = 1.18f, simulationAccuracy = 6,
          ssrEnabled = true, contactShadowsEnabled = true, rayTracingEnabled = true
        )
      }
      return if (lowMemory) {
        base.copy(
          simulationResolution = base.simulationResolution.coerceAtMost(14),
          particleResolution = base.particleResolution.coerceAtMost(0.65f),
          volumeResolution = base.volumeResolution.coerceAtMost(20),
          aaSamples = base.aaSamples.coerceAtMost(2),
          renderSamples = base.renderSamples.coerceAtMost(48)
        )
      } else base
    }
  }
}

enum class AntiAliasingMode(val label: String, val samples: Int) {
  OFF("Off", 1),
  FXAA_SMOOTH("Smooth Edge AA", 1),
  MSAA_2X("2x MSAA", 2),
  SSAA_4X("4x Super-Sample", 4)
}

enum class RenderResolutionPreset(val label: String, val width: Int, val height: Int) {
  HD_720("720p HD", 1280, 720),
  FHD_1080("1080p Full HD", 1920, 1080),
  QHD_1440("1440p QHD", 2560, 1440),
  UHD_4K("4K UHD", 3840, 2160)
}

enum class LightType {
  POINT,
  SUN,
  SPOT,
  AREA,
  AMBIENT
}


data class Light3D(
  var type: LightType = LightType.POINT,
  var color: Color = Color.White,
  var intensity: Float = 1.2f,
  var spotAngle: Float = 45f,
  var castShadows: Boolean = true,
  var range: Float = 24f,
  var shadowSoftness: Float = 0.5f,
  var areaSize: Float = 2.0f
)

enum class ObjectType {
  MESH,
  LIGHT,
  CAMERA,
  ARMATURE
}

sealed class ModifierSpec(val name: String) {
  data class Mirror(val axis: Axis = Axis.X) : ModifierSpec("Mirror")
  data class Array(val count: Int = 3, val offset: Vec3 = Vec3(2.5f, 0f, 0f)) : ModifierSpec("Array")
  data class Solidify(val thickness: Float = 0.15f) : ModifierSpec("Solidify")
  data class Subdivide(val levels: Int = 1, val smooth: Boolean = true) : ModifierSpec("Subdivision Surface")
  data class Decimate(val ratio: Float = 0.5f) : ModifierSpec("Decimate")
  data class Bevel(val width: Float = 0.16f) : ModifierSpec("Bevel")
  data class Wireframe(val inset: Float = 0.25f) : ModifierSpec("Wireframe")
  data class Twist(val angleDeg: Float = 45f) : ModifierSpec("Simple Deform (Twist)")
  data class ShrinkwrapFloor(val groundY: Float = 0f) : ModifierSpec("Shrinkwrap Floor")
}

data class ViewportOverlaySettings(
  val showArmature: Boolean = true,
  val showBones: Boolean = true,
  val showJointPoints: Boolean = true,
  val showRigControls: Boolean = true,
  val showSelectionOutline: Boolean = true,
  val showTransformGizmo: Boolean = true,
  val showCameraGuides: Boolean = true,
  val showCameraObjects: Boolean = true,
  val showPhysicsHelpers: Boolean = true,
  val showDebugObjects: Boolean = false
)

data class WorldSettings(
  val backgroundColor: Color = Color(0xFF141416),
  val ambientIntensity: Float = 0.36f,
  val shadowsEnabled: Boolean = true,
  val showGrid: Boolean = true,
  val qualityMode: QualityMode = QualityMode.AUTO,
  val hdriPreset: HdriPreset = HdriPreset.STUDIO_NEUTRAL,
  val aoEnabled: Boolean = true,
  val dofEnabled: Boolean = false,
  val dofFocusDistance: Float = 6.5f,
  val motionBlurEnabled: Boolean = false,
  val lowMemoryMode: Boolean = false,
  val vfxQualityTier: VfxQualityTier = VfxQualityTier.HIGH,
  val vfxRenderConfig: VfxRenderConfig = VfxRenderConfig.forTier(VfxQualityTier.HIGH),
  val showParticlePreviews: Boolean = true,
  val fullscreenMode: Boolean = false,
  val inputControlMode: InputControlMode = InputControlMode.HYBRID,
  val overlays: ViewportOverlaySettings = ViewportOverlaySettings(),
  val timeOfDayHours: Float = 13.5f,
  val skyMode: SkyMode = SkyMode.AUTO_TIME,
  val customSkyTextureId: String? = null,
  val cloudDensity: Float = 0.45f,
  val moonPhase: Float = 0.72f,
  val weatherPreset: WeatherPreset = WeatherPreset.CLEAR,
  val windStrength: Float = 0.30f,
  val viewportQualityPreset: ViewportQualityPreset = ViewportQualityPreset.HIGH,
  val antiAliasingEnabled: Boolean = true,
  val lodBias: Float = 0f,
  val defaultSphereRings: Int = 32,
  val defaultPrimitiveSegments: Int = 64,
  val appThemeMode: AppThemeMode = AppThemeMode.MONOCHROME,
  val defaultExportFormat: String = "GLB",
  val autosaveEnabled: Boolean = true,
  // Dedicated Graphics Quality Settings
  val antiAliasingMode: AntiAliasingMode = AntiAliasingMode.MSAA_2X,
  val shadowQualityLevel: Int = 2,          // 0=Off, 1=Low, 2=Med, 3=High, 4=Ultra Soft
  val textureQualityLevel: Int = 2,         // 0=256px, 1=512px, 2=1024px, 3=2048px
  val reflectionQualityLevel: Int = 2,      // 0=Off, 1=Env, 2=Full Fresnel+SSR
  val aoQualityLevel: Int = 2,              // 0=Off, 1=Fast, 2=High
  val renderResolutionPreset: RenderResolutionPreset = RenderResolutionPreset.FHD_1080,
  val geometryDetailLevel: Int = 2,         // 0=Standard, 1=High, 2=Studio, 3=Ultra
  val defaultSubdivisionLevel: Int = 1,     // 0..3
  val lightingQualityLevel: Int = 2,        // 0=Fast, 1=Standard, 2=Full PBR, 3=Cinematic
  val previewQualityLevel: Int = 2,         // 0=Fast, 1=Balanced, 2=Per-Pixel High
  val finalRenderQualityTier: VfxQualityTier = VfxQualityTier.PHOTOREALISTIC_FINAL,
  // Dedicated Environment Studio Controls
  val sunAzimuthDeg: Float = 42f,
  val sunElevationDeg: Float = 48f,
  val sunIntensity: Float = 1.15f,
  val sunColor: Color = Color(0xFFFFF4DE),
  val moonVisible: Boolean = true,
  val moonBrightness: Float = 0.65f,
  val skyTopColor: Color = Color(0xFF1A529E),
  val skyHorizonColor: Color = Color(0xFF8CC5EE),
  val customSkyGradientEnabled: Boolean = false,
  val cloudSpeed: Float = 0.35f,
  val fogDensityOverride: Float = 0f,
  val fogColor: Color = Color(0xFF90A4AE),
  val atmosphereStrength: Float = 1.0f,
  val worldBrightness: Float = 1.0f,
  val ambientColor: Color = Color(0xFFDCE8FA),
  val starBrightness: Float = 0.85f,
  // Color Grading Studio
  val colorGrading: com.example.grading.ColorGradingSettings = com.example.grading.ColorGradingSettings(),
  val useGpuGlesRenderer: Boolean = false,
  val cameraExposureEv: Float = 0.0f,
  // Infinite Procedural Floor Grid & Snapping
  val gridUnitSize: Float = 1.0f,
  val gridSubdivisions: Int = 10,
  val gridOpacity: Float = 0.72f,
  val gridMajorColor: Color = Color(0xFF565E70),
  val gridMinorColor: Color = Color(0xFF2D313B),
  val gridShowAxes: Boolean = true,
  val gridShowOrtho: Boolean = true,
  val gridSnappingEnabled: Boolean = false,
  val gridSnapStep: Float = 0.5f,
  val showGroundPlane: Boolean = true,
  val gridStyle: GridStyle = GridStyle.STANDARD,
  val customFloorTextureId: String? = null,
  val floorTextureScale: Float = 1.0f,
  val floorTextureOpacity: Float = 0.85f
)

data class PerformanceStats(
  val frameTimeMs: Float = 0f,
  val activeFaces: Int = 0,
  val activeLodLabel: String = "LOD0",
  val usedHeapMb: Int = 0,
  val maxHeapMb: Int = 256,
  val autosaveStatus: String = "Ready"
)

data class SceneObject(
  val id: String,
  var name: String,
  val type: ObjectType = ObjectType.MESH,
  var transform: Transform3D = Transform3D(),
  var mesh: Mesh3D? = null,
  var material: PbrMaterial = PbrMaterial(),
  var light: Light3D? = null,
  var isVisible: Boolean = true,
  var isLocked: Boolean = false,
  var isSelected: Boolean = false,
  val modifiers: MutableList<ModifierSpec> = mutableListOf(),
  val shapeKeys: MutableList<ShapeKey> = mutableListOf(),
  var parentId: String? = null
) {
  @Transient private var cachedBaseRevision: Long = -1L
  @Transient private var cachedModifierSignature: Int = 0
  @Transient private var cachedShapeKeySignature: Int = 0
  @Transient private var cachedModifiedMesh: Mesh3D? = null
  @Transient private var cachedLodRevision: Long = -1L
  @Transient private var cachedLod1Mesh: Mesh3D? = null
  @Transient private var cachedLod2Mesh: Mesh3D? = null

  fun invalidateMeshCache() {
    cachedBaseRevision = -1L
    cachedLodRevision = -1L
    cachedModifiedMesh = null
    cachedLod1Mesh = null
    cachedLod2Mesh = null
  }

  fun getActiveMesh(): Mesh3D? {
    val base = mesh ?: return null
    val hasActiveShapeKeys = shapeKeys.any { it.weight > 0.001f && it.vertexOffsets.isNotEmpty() }
    if (modifiers.isEmpty() && !hasActiveShapeKeys) {
      cachedModifiedMesh = null
      return base
    }

    val rev = base.geometryRevision
    val modSig = modifiers.hashCode()
    val skSig = shapeKeys.fold(0) { acc, sk -> 31 * acc + sk.id.hashCode() + sk.weight.toBits() }
    val existing = cachedModifiedMesh
    if (existing != null &&
      cachedBaseRevision == rev &&
      cachedModifierSignature == modSig &&
      cachedShapeKeySignature == skSig
    ) {
      return existing
    }

    val current = base.clone()
    if (hasActiveShapeKeys) {
      for (sk in shapeKeys) {
        if (sk.weight <= 0.001f) continue
        for (v in current.vertices) {
          val offset = sk.vertexOffsets[v.id] ?: continue
          v.position += offset * sk.weight
        }
      }
      current.recalculateNormals()
    }
    for (mod in modifiers) {
      when (mod) {
        is ModifierSpec.Mirror -> current.applyMirror(mod.axis)
        is ModifierSpec.Array -> current.applyArray(mod.count, mod.offset)
        is ModifierSpec.Solidify -> current.applySolidify(mod.thickness)
        is ModifierSpec.Subdivide -> current.subdivide(mod.levels, smooth = mod.smooth)
        is ModifierSpec.Decimate -> current.applyDecimate(mod.ratio)
        is ModifierSpec.Bevel -> {
          current.selectAll(true)
          current.bevelSelected(mod.width, SelectionMode.FACE)
          current.selectAll(false)
        }
        is ModifierSpec.Wireframe -> current.applyWireframeStruts(mod.inset)
        is ModifierSpec.Twist -> current.applyTwistDeform(mod.angleDeg)
        is ModifierSpec.ShrinkwrapFloor -> current.applyShrinkwrapFloor(mod.groundY)
      }
    }
    cachedBaseRevision = rev
    cachedModifierSignature = modSig
    cachedShapeKeySignature = skSig
    cachedModifiedMesh = current
    cachedLodRevision = -1L
    cachedLod1Mesh = null
    cachedLod2Mesh = null
    return current
  }

  /**
   * Returns an appropriate LOD mesh (0 = full, 1 = high-detail ~85%, 2 = medium ~65%).
   * Avoids aggressive simplification on meshes below 2,500 faces so spheres/cylinders remain completely round.
   */
  fun getMeshForLod(lodLevel: Int): Mesh3D? {
    val active = getActiveMesh() ?: return null
    if (lodLevel <= 0 || active.faces.size <= 2500) return active
    val activeRev = active.geometryRevision
    if (cachedLodRevision != activeRev) {
      cachedLod1Mesh = null
      cachedLod2Mesh = null
      cachedLodRevision = activeRev
    }
    if (lodLevel == 1) {
      return cachedLod1Mesh ?: active.createLodVariant(0.85f).also { cachedLod1Mesh = it }
    }
    return cachedLod2Mesh ?: active.createLodVariant(0.65f).also { cachedLod2Mesh = it }
  }
}
