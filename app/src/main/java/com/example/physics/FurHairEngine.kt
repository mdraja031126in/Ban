package com.example.physics

import androidx.compose.ui.graphics.Color
import com.example.model3d.Mesh3D
import com.example.model3d.Vec3
import kotlin.math.*

enum class FurPreset(val label: String, val category: String) {
  SOFT_TEDDY("Soft Teddy Fur", "Fur"),
  CAT_FUR("Realistic Cat Fur", "Animal"),
  DOG_FUR("Golden Dog Fur", "Animal"),
  RABBIT_FUR("Angora Rabbit Fur", "Animal"),
  VELVET("Velvet Fabric", "Fabric"),
  WOOL("Knitted Wool", "Fabric"),
  PLUSH_TOY("Plush Toy Fuzz", "Toy"),
  CARPET("Thick Shag Carpet", "Interior"),
  GRASS("Lush Field Grass", "Natural"),
  FLUFFY_PILLOW("Fluffy Pillow Feathers", "Interior"),
  FLEECE("Fleece Jacket", "Fabric"),
  SOFT_BLANKET("Soft Microfiber Blanket", "Fabric")
}

enum class GroomTool(val label: String, val iconName: String) {
  COMB("Comb Direction", "brush"),
  SMOOTH("Smooth Alignment", "blur_on"),
  LENGTHEN("Lengthen", "add"),
  SHORTEN("Shorten", "remove"),
  CUT("Cut / Trim", "content_cut"),
  PUFF("Puff / Volumize", "cloud"),
  CLUMP("Clump Strands", "grain"),
  ADD_FUR("Add Hair", "add_circle"),
  REMOVE_FUR("Remove Hair", "remove_circle")
}

data class FurStrand(
  val id: Int,
  val faceIndex: Int,
  var root: Vec3,
  var rootNormal: Vec3,
  val segments: MutableList<Vec3> = mutableListOf(),
  var targetLength: Float = 0.35f,
  var currentLength: Float = 0.35f,
  var curlPhase: Float = 0f,
  var clumpFactor: Float = 0f,
  var isCut: Boolean = false,
  var customColor: Color? = null
)

data class FurConfig(
  var enabled: Boolean = false,
  var preset: FurPreset = FurPreset.SOFT_TEDDY,
  var strandCount: Int = 180,
  var length: Float = 0.35f,
  var segmentsPerStrand: Int = 4,
  var thickness: Float = 2.0f,
  var rootThickness: Float = 2.8f,
  var tipThickness: Float = 1.0f,
  var curvature: Float = 0.25f,
  var waviness: Float = 0.2f,
  var randomness: Float = 0.15f,
  var clumping: Float = 0.2f,
  var rootColor: Color = Color(0xFF6D4C41),
  var tipColor: Color = Color(0xFFFFCC80),
  var gravity: Float = 0.4f,
  var windStrength: Float = 0.3f,
  var windDirection: Vec3 = Vec3(1f, 0f, 0.2f),
  var previewQuality: Int = 1 // 0=Draft, 1=Balanced, 2=Cinematic
)

class FurHairEngine {
  var config = FurConfig()
  val strands = mutableListOf<FurStrand>()
  private var animTime = 0f

  fun applyPreset(preset: FurPreset) {
    config.preset = preset
    when (preset) {
      FurPreset.SOFT_TEDDY -> {
        config.length = 0.32f
        config.strandCount = 200
        config.curvature = 0.35f
        config.waviness = 0.3f
        config.rootColor = Color(0xFF795548)
        config.tipColor = Color(0xFFD7CCC8)
        config.clumping = 0.25f
        config.gravity = 0.3f
      }
      FurPreset.CAT_FUR -> {
        config.length = 0.22f
        config.strandCount = 280
        config.curvature = 0.15f
        config.waviness = 0.12f
        config.rootColor = Color(0xFF3E2723)
        config.tipColor = Color(0xFFFFB74D)
        config.clumping = 0.15f
        config.gravity = 0.2f
      }
      FurPreset.DOG_FUR -> {
        config.length = 0.42f
        config.strandCount = 220
        config.curvature = 0.28f
        config.waviness = 0.22f
        config.rootColor = Color(0xFF8D6E63)
        config.tipColor = Color(0xFFFFE082)
        config.clumping = 0.35f
        config.gravity = 0.45f
      }
      FurPreset.RABBIT_FUR -> {
        config.length = 0.18f
        config.strandCount = 350
        config.curvature = 0.10f
        config.waviness = 0.08f
        config.rootColor = Color(0xFFBDBDBD)
        config.tipColor = Color(0xFFFAFAFA)
        config.clumping = 0.05f
        config.gravity = 0.15f
      }
      FurPreset.VELVET -> {
        config.length = 0.08f
        config.strandCount = 400
        config.curvature = 0.05f
        config.waviness = 0.04f
        config.rootColor = Color(0xFF880E4F)
        config.tipColor = Color(0xFFF06292)
        config.clumping = 0.0f
        config.gravity = 0.05f
      }
      FurPreset.WOOL -> {
        config.length = 0.28f
        config.strandCount = 220
        config.curvature = 0.55f
        config.waviness = 0.65f
        config.rootColor = Color(0xFFE0E0E0)
        config.tipColor = Color(0xFFFFFFFF)
        config.clumping = 0.4f
        config.gravity = 0.2f
      }
      FurPreset.PLUSH_TOY -> {
        config.length = 0.25f
        config.strandCount = 250
        config.curvature = 0.3f
        config.waviness = 0.25f
        config.rootColor = Color(0xFF0277BD)
        config.tipColor = Color(0xFF4FC3F7)
        config.clumping = 0.2f
        config.gravity = 0.25f
      }
      FurPreset.CARPET -> {
        config.length = 0.45f
        config.strandCount = 240
        config.curvature = 0.2f
        config.waviness = 0.35f
        config.rootColor = Color(0xFF424242)
        config.tipColor = Color(0xFF9E9E9E)
        config.clumping = 0.3f
        config.gravity = 0.35f
      }
      FurPreset.GRASS -> {
        config.length = 0.55f
        config.strandCount = 220
        config.curvature = 0.22f
        config.waviness = 0.15f
        config.rootColor = Color(0xFF2E7D32)
        config.tipColor = Color(0xFF81C784)
        config.clumping = 0.18f
        config.gravity = 0.3f
      }
      FurPreset.FLUFFY_PILLOW -> {
        config.length = 0.38f
        config.strandCount = 180
        config.curvature = 0.45f
        config.waviness = 0.4f
        config.rootColor = Color(0xFFCFD8DC)
        config.tipColor = Color(0xFFECEFF1)
        config.clumping = 0.2f
        config.gravity = 0.3f
      }
      FurPreset.FLEECE -> {
        config.length = 0.14f
        config.strandCount = 360
        config.curvature = 0.4f
        config.waviness = 0.5f
        config.rootColor = Color(0xFFE65100)
        config.tipColor = Color(0xFFFFB74D)
        config.clumping = 0.15f
        config.gravity = 0.1f
      }
      FurPreset.SOFT_BLANKET -> {
        config.length = 0.18f
        config.strandCount = 320
        config.curvature = 0.25f
        config.waviness = 0.3f
        config.rootColor = Color(0xFF3F51B5)
        config.tipColor = Color(0xFF9FA8DA)
        config.clumping = 0.1f
        config.gravity = 0.15f
      }
    }
  }

  fun generateFromMesh(mesh: Mesh3D) {
    strands.clear()
    if (mesh.faces.isEmpty() || mesh.vertices.isEmpty()) return

    val vMap = mesh.vertices.associateBy { it.id }
    val step = (mesh.faces.size / config.strandCount.coerceAtLeast(10)).coerceAtLeast(1)
    var strandId = 0

    for (fi in mesh.faces.indices step step) {
      val face = mesh.faces[fi]
      if (face.vertexIndices.size < 3) continue
      val v0 = vMap[face.vertexIndices[0]] ?: continue
      val v1 = vMap[face.vertexIndices[1]] ?: continue
      val v2 = vMap[face.vertexIndices[2]] ?: continue

      // Barycentric centroid on face
      val rootPos = (v0.position + v1.position + v2.position) * (1f / 3f)
      val norm = face.normal.normalize()

      val strand = FurStrand(
        id = strandId++,
        faceIndex = fi,
        root = rootPos,
        rootNormal = norm,
        targetLength = config.length * (0.85f + (sin(strandId * 17.3f) * 0.15f)),
        currentLength = config.length,
        curlPhase = (strandId * 1.618f) % (2f * PI.toFloat())
      )

      buildStrandPoints(strand, norm, Vec3.ZERO)
      strands.add(strand)
      if (strands.size >= config.strandCount) break
    }
  }

  private fun buildStrandPoints(strand: FurStrand, normal: Vec3, windOffset: Vec3) {
    strand.segments.clear()
    strand.segments.add(strand.root)

    val nSegs = config.segmentsPerStrand.coerceAtLeast(2)
    val segLen = strand.currentLength / nSegs
    var curPos = strand.root

    val sideA = if (abs(normal.x) < 0.8f) Vec3.RIGHT.cross(normal).normalize() else Vec3.UP.cross(normal).normalize()
    val sideB = normal.cross(sideA).normalize()

    val gravVector = Vec3(0f, -config.gravity * 0.18f, 0f)

    for (s in 1..nSegs) {
      val t = s.toFloat() / nSegs.toFloat()
      val curlFactor = sin(strand.curlPhase + t * 4f) * config.waviness * 0.12f * t
      val sideOffset = (sideA * cos(strand.curlPhase + t * 3f) + sideB * sin(strand.curlPhase + t * 3f)) * curlFactor
      val gravitySag = gravVector * (t * t)
      val windSag = windOffset * (t * t * config.windStrength)

      val growthDir = (normal * (1f - config.curvature * t) + sideOffset + gravitySag + windSag).normalize()
      curPos = curPos + (growthDir * segLen)
      strand.segments.add(curPos)
    }
  }

  fun stepSimulation(dt: Float) {
    if (!config.enabled || strands.isEmpty()) return
    animTime += dt

    val windOsc = sin(animTime * 4.2f) * 0.5f + sin(animTime * 8.7f) * 0.25f
    val dynamicWind = config.windDirection * (config.windStrength * (0.75f + windOsc * 0.45f))

    for (strand in strands) {
      if (strand.isCut) continue
      buildStrandPoints(strand, strand.rootNormal, dynamicWind)
    }
  }

  fun groomAt(worldPoint: Vec3, tool: GroomTool, brushRadius: Float = 0.8f, brushStrength: Float = 0.5f) {
    val rSq = brushRadius * brushRadius
    for (strand in strands) {
      val dSq = (strand.root - worldPoint).lengthSquared()
      if (dSq > rSq) continue
      val falloff = (1f - sqrt(dSq) / brushRadius) * brushStrength

      when (tool) {
        GroomTool.COMB -> {
          // Deflect normal along brush direction
          val tangent = Vec3.RIGHT * falloff * 0.4f
          strand.rootNormal = (strand.rootNormal + tangent).normalize()
        }
        GroomTool.SMOOTH -> {
          strand.rootNormal = strand.rootNormal.normalize()
          strand.curlPhase *= (1f - falloff * 0.5f)
        }
        GroomTool.LENGTHEN -> {
          strand.currentLength = (strand.currentLength * (1f + falloff * 0.5f)).coerceAtMost(3.0f)
        }
        GroomTool.SHORTEN -> {
          strand.currentLength = (strand.currentLength * (1f - falloff * 0.4f)).coerceAtLeast(0.04f)
        }
        GroomTool.CUT -> {
          if (falloff > 0.4f) strand.isCut = true
        }
        GroomTool.PUFF -> {
          strand.curlPhase += falloff * 2.0f
        }
        GroomTool.CLUMP -> {
          strand.clumpFactor = (strand.clumpFactor + falloff * 0.5f).coerceIn(0f, 1f)
        }
        GroomTool.ADD_FUR -> {
          strand.isCut = false
          strand.currentLength = config.length
        }
        GroomTool.REMOVE_FUR -> {
          strand.isCut = true
        }
      }
    }
  }
}
