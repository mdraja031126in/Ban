package com.example.model3d

import com.example.animation.AnimProp
import com.example.animation.TimelineController
import com.example.engine.PbrMaterial
import com.example.engine.SceneObject
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class CharacterBodyType(val label: String) {
  ATHLETIC("Athletic Human"),
  STYLIZED("Stylized Hero"),
  HEAVY("Heavy Titan"),
  QUADRUPED("Quadruped Animal"),
  CREATURE("Sci-Fi Creature")
}

/**
 * Parametric procedural Character, Body, Face, Hair, Clothing, Animal, and Walk-Cycle generator.
 * Pure local algorithmic geometry construction (distinct from external Gemini AI generation).
 */
object CharacterStudio {

  fun buildProceduralCharacter(
    bodyType: CharacterBodyType,
    heightScale: Float = 1.0f,
    shoulderWidth: Float = 1.0f,
    limbThickness: Float = 1.0f
  ): Mesh3D {
    val verts = mutableListOf<Vertex>()
    val faces = mutableListOf<Face>()
    var vid = 0
    var fid = 0

    fun addBoxPart(center: Vec3, halfSize: Vec3) {
      val signs = arrayOf(
        Vec3(-1f, -1f, 1f), Vec3(1f, -1f, 1f), Vec3(1f, 1f, 1f), Vec3(-1f, 1f, 1f),
        Vec3(-1f, -1f, -1f), Vec3(1f, -1f, -1f), Vec3(1f, 1f, -1f), Vec3(-1f, 1f, -1f)
      )
      val baseId = vid
      for (s in signs) {
        val pos = Vec3(
          center.x + s.x * halfSize.x,
          (center.y + s.y * halfSize.y) * heightScale,
          center.z + s.z * halfSize.z
        )
        verts.add(Vertex(id = vid++, position = pos, uv = Vec2((s.x + 1f) * 0.5f, (s.y + 1f) * 0.5f)))
      }
      val quads = arrayOf(
        intArrayOf(0, 1, 2, 3), intArrayOf(5, 4, 7, 6),
        intArrayOf(3, 2, 6, 7), intArrayOf(4, 5, 1, 0),
        intArrayOf(1, 5, 6, 2), intArrayOf(4, 0, 3, 7)
      )
      for (q in quads) {
        faces.add(Face(fid++, listOf(baseId + q[0], baseId + q[1], baseId + q[2], baseId + q[3])))
      }
    }

    when (bodyType) {
      CharacterBodyType.ATHLETIC, CharacterBodyType.STYLIZED, CharacterBodyType.HEAVY -> {
        val torsoW = (if (bodyType == CharacterBodyType.HEAVY) 0.45f else if (bodyType == CharacterBodyType.STYLIZED) 0.34f else 0.36f) * shoulderWidth
        val legW = 0.12f * limbThickness
        val armW = 0.10f * limbThickness
        val headR = if (bodyType == CharacterBodyType.STYLIZED) 0.26f else 0.21f
        addBoxPart(Vec3(0f, 0.95f, 0f), Vec3(torsoW * 0.72f, 0.16f, 0.18f))
        addBoxPart(Vec3(0f, 1.38f, 0f), Vec3(torsoW, 0.30f, 0.22f))
        addBoxPart(Vec3(0f, 1.74f, 0f), Vec3(0.09f, 0.08f, 0.09f))
        addBoxPart(Vec3(0f, 2.02f, 0f), Vec3(headR, headR * 1.15f, headR))
        addBoxPart(Vec3(0f, 2.27f, -0.02f), Vec3(headR * 1.05f, 0.08f, headR * 1.08f))
        val armX = torsoW + armW + 0.04f
        addBoxPart(Vec3(-armX, 1.48f, 0f), Vec3(armW, 0.22f, armW))
        addBoxPart(Vec3(-armX - 0.04f, 1.04f, 0.04f), Vec3(armW * 0.88f, 0.22f, armW * 0.88f))
        addBoxPart(Vec3(armX, 1.48f, 0f), Vec3(armW, 0.22f, armW))
        addBoxPart(Vec3(armX + 0.04f, 1.04f, 0.04f), Vec3(armW * 0.88f, 0.22f, armW * 0.88f))
        addBoxPart(Vec3(-0.18f, 0.60f, 0f), Vec3(legW, 0.26f, legW))
        addBoxPart(Vec3(-0.18f, 0.18f, 0f), Vec3(legW * 0.9f, 0.20f, legW * 1.3f))
        addBoxPart(Vec3(0.18f, 0.60f, 0f), Vec3(legW, 0.26f, legW))
        addBoxPart(Vec3(0.18f, 0.18f, 0f), Vec3(legW * 0.9f, 0.20f, legW * 1.3f))
      }
      CharacterBodyType.QUADRUPED -> {
        addBoxPart(Vec3(0f, 0.72f, 0f), Vec3(0.30f * shoulderWidth, 0.26f, 0.68f))
        addBoxPart(Vec3(0f, 1.05f, 0.62f), Vec3(0.16f, 0.20f, 0.20f))
        addBoxPart(Vec3(0f, 1.15f, 0.88f), Vec3(0.13f, 0.12f, 0.24f))
        val lw = 0.09f * limbThickness
        addBoxPart(Vec3(-0.22f, 0.30f, 0.48f), Vec3(lw, 0.30f, lw))
        addBoxPart(Vec3(0.22f, 0.30f, 0.48f), Vec3(lw, 0.30f, lw))
        addBoxPart(Vec3(-0.22f, 0.30f, -0.48f), Vec3(lw, 0.30f, lw))
        addBoxPart(Vec3(0.22f, 0.30f, -0.48f), Vec3(lw, 0.30f, lw))
        addBoxPart(Vec3(0f, 0.82f, -0.82f), Vec3(0.06f, 0.06f, 0.26f))
      }
      CharacterBodyType.CREATURE -> {
        addBoxPart(Vec3(0f, 1.15f, 0f), Vec3(0.45f * shoulderWidth, 0.34f, 0.28f))
        addBoxPart(Vec3(0f, 1.62f, 0.12f), Vec3(0.24f, 0.22f, 0.26f))
        addBoxPart(Vec3(0f, 1.48f, -0.24f), Vec3(0.08f, 0.28f, 0.12f))
        val armW = 0.14f * limbThickness
        addBoxPart(Vec3(-0.62f * shoulderWidth, 1.05f, 0.1f), Vec3(armW, 0.38f, armW))
        addBoxPart(Vec3(0.62f * shoulderWidth, 1.05f, 0.1f), Vec3(armW, 0.38f, armW))
        addBoxPart(Vec3(-0.24f, 0.48f, 0f), Vec3(armW, 0.42f, armW))
        addBoxPart(Vec3(0.24f, 0.48f, 0f), Vec3(armW, 0.42f, armW))
      }
    }

    val mesh = Mesh3D(verts, mutableListOf(), faces)
    mesh.unwrapUvs(UvUnwrapMethod.BOX)
    return mesh
  }

  fun generateWalkCycleKeyframes(
    targetObj: SceneObject,
    timeline: TimelineController,
    strideLength: Float = 2.4f
  ) {
    val startPos = targetObj.transform.position
    val keyFrames = listOf(1, 15, 30, 45, 60)
    for (f in keyFrames) {
      val phase = ((f - 1) / 59f) * 2f * PI.toFloat()
      val bobY = kotlin.math.abs(sin(phase)) * 0.14f
      val swayY = sin(phase) * 7f
      val leanX = cos(phase * 2f) * 4f
      val forwardZ = ((f - 1) / 59f) * strideLength

      timeline.getOrCreateTrack(targetObj.id, AnimProp.LOC_Y).insert(f, startPos.y + bobY)
      timeline.getOrCreateTrack(targetObj.id, AnimProp.LOC_Z).insert(f, startPos.z + forwardZ)
      timeline.getOrCreateTrack(targetObj.id, AnimProp.ROT_Y).insert(f, swayY)
      timeline.getOrCreateTrack(targetObj.id, AnimProp.ROT_X).insert(f, leanX)
    }
    timeline.endFrame = maxOf(timeline.endFrame, 60)
    timeline.keyframeRevision++
  }

  fun createExpressionShapeKey(mesh: Mesh3D, expressionName: String, smileLift: Float): ShapeKey {
    val (_, maxB) = mesh.getBounds()
    val headThreshold = maxB.y - 0.45f
    val offsets = mutableMapOf<Int, Vec3>()
    for (v in mesh.vertices) {
      if (v.position.y >= headThreshold) {
        val factor = ((v.position.y - headThreshold) / 0.45f).coerceIn(0f, 1f)
        offsets[v.id] = Vec3(v.position.x * 0.08f * smileLift, 0.06f * smileLift * factor, 0.05f * smileLift)
      }
    }
    return ShapeKey(
      id = "expr_${System.currentTimeMillis()}",
      name = expressionName,
      weight = 0.7f,
      vertexOffsets = offsets
    )
  }

  fun skinPresetMaterial(presetName: String): PbrMaterial = when (presetName) {
    "Skin Warm" -> PbrMaterial(
      name = "Subsurface Skin",
      baseColor = androidx.compose.ui.graphics.Color(0xFFE0A88C),
      metallic = 0f,
      roughness = 0.58f,
      specular = 0.35f
    )
    "Eye Glass" -> PbrMaterial(
      name = "Glossy Cornea",
      baseColor = androidx.compose.ui.graphics.Color(0xFF4FC3F7),
      metallic = 0.05f,
      roughness = 0.06f,
      specular = 0.95f,
      shaderType = ShaderType.GLASS,
      ior = 1.38f,
      transmission = 0.65f,
      alpha = 0.78f
    )
    else -> PbrMaterial(
      name = "Armor Cloth",
      baseColor = androidx.compose.ui.graphics.Color(0xFF3949AB),
      metallic = 0.25f,
      roughness = 0.68f,
      textureType = TextureType.NOISE,
      textureScale = 8f
    )
  }
}
