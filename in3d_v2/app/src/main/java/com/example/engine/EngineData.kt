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
  var normalMapId: String? = null
) {
  fun clone(): PbrMaterial = copy()
}

enum class LightType {
  POINT,
  SUN,
  SPOT,
  AREA
}

data class Light3D(
  var type: LightType = LightType.POINT,
  var color: Color = Color.White,
  var intensity: Float = 1.2f,
  var spotAngle: Float = 45f,
  var castShadows: Boolean = true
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
  data class Subdivide(val levels: Int = 1) : ModifierSpec("Subdivision Surface")
  data class Decimate(val ratio: Float = 0.5f) : ModifierSpec("Decimate")
}

data class WorldSettings(
  val backgroundColor: Color = Color(0xFF141416),
  val ambientIntensity: Float = 0.25f,
  val shadowsEnabled: Boolean = true,
  val showGrid: Boolean = true,
  val qualityMode: QualityMode = QualityMode.AUTO,
  val hdriPreset: HdriPreset = HdriPreset.STUDIO_NEUTRAL,
  val aoEnabled: Boolean = true,
  val dofEnabled: Boolean = false,
  val dofFocusDistance: Float = 6.5f,
  val motionBlurEnabled: Boolean = false,
  val lowMemoryMode: Boolean = false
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
  val shapeKeys: MutableList<ShapeKey> = mutableListOf()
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
        is ModifierSpec.Subdivide -> current.subdivide(mod.levels)
        is ModifierSpec.Decimate -> current.applyDecimate(mod.ratio)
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
   * Returns an appropriate LOD mesh (0 = full, 1 = medium ~55%, 2 = low-poly ~28%).
   */
  fun getMeshForLod(lodLevel: Int): Mesh3D? {
    val active = getActiveMesh() ?: return null
    if (lodLevel <= 0 || active.faces.size <= 24) return active
    val activeRev = active.geometryRevision
    if (cachedLodRevision != activeRev) {
      cachedLod1Mesh = null
      cachedLod2Mesh = null
      cachedLodRevision = activeRev
    }
    if (lodLevel == 1) {
      return cachedLod1Mesh ?: active.createLodVariant(0.55f).also { cachedLod1Mesh = it }
    }
    return cachedLod2Mesh ?: active.createLodVariant(0.28f).also { cachedLod2Mesh = it }
  }
}
