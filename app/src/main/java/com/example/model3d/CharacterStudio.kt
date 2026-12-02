package com.example.model3d

import androidx.compose.ui.graphics.Color
import com.example.animation.AnimProp
import com.example.animation.TimelineController
import com.example.diagnostics.DiagnosticLogger
import com.example.diagnostics.LogCategory
import com.example.engine.PbrMaterial
import com.example.engine.SceneObject
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class CharacterBodyType(val label: String) {
  DEFAULT_HUMAN("Default Human"),
  MALE_HUMAN("Realistic Male"),
  FEMALE_HUMAN("Realistic Female"),
  HALF_BODY_MALE("Half-Body Male"),
  HALF_BODY_FEMALE("Half-Body Female"),
  CHILD_HUMAN("Child Character"),
  ELDERLY_HUMAN("Elderly Character"),
  ANATOMY_REFERENCE("Anatomy Écorché"),
  CYBER_ROBOT("Cyber Robot"),
  CREATURE("Sci-Fi Creature"),
  QUADRUPED("Quadruped Animal"),
  ATHLETIC("Athletic Human"),
  STYLIZED("Stylized Hero"),
  HEAVY("Heavy Titan")
}

enum class HairStylePreset(val label: String) {
  SHORT("Short Crop"),
  LONG_WAVY("Long Flowing"),
  PONYTAIL("Ponytail"),
  MOHAWK("Mohawk Crest"),
  HELMET("Armor Helmet"),
  NONE("None")
}

enum class ClothingStyle(val label: String) {
  NONE("Base Mesh"),
  CASUAL_TUNIC("Tunic & Boots"),
  ARMOR_VEST("Tactical Vest"),
  LONG_COAT("Tailored Coat"),
  ATHLETIC_SUIT("Fitted Suit")
}

/**
 * Real-time body proportion & facial feature morph parameters applied during mesh generation.
 */
data class CharacterProportionParams(
  val heightScale: Float = 1.0f,
  val shoulderWidth: Float = 1.0f,
  val waistRatio: Float = 1.0f,
  val hipWidth: Float = 1.0f,
  val limbThickness: Float = 1.0f,
  val headScale: Float = 1.0f,
  val jawWidth: Float = 1.0f,
  val noseProminence: Float = 1.0f,
  val browRidge: Float = 1.0f,
  val cheekboneFullness: Float = 1.0f,
  val lipFullness: Float = 1.0f,
  val eyeSpacing: Float = 1.0f
)

data class CharacterPresetInfo(
  val id: String,
  val name: String,
  val bodyType: CharacterBodyType,
  val category: String,
  val description: String,
  val materialPreset: String,
  val estimatedPolys: Int,
  val hasRig: Boolean = true,
  val hasShapeKeys: Boolean = true,
  val isHalfBody: Boolean = false
)

/**
 * Parametric procedural Character, Body, Face, Hair, Robot, Animal and Animation Generator.
 * Uses smooth organic multi-ring loft/lathe topology and smooth vertex normals (no blocky cubes).
 */
object CharacterStudio {
  private const val TAG = "CharacterStudio"

  fun getAvailableMaterialPresets(): List<String> = listOf(
    "White Clay",
    "Skin Fair",
    "Skin Warm",
    "Skin Golden Tan",
    "Skin Rich Brown",
    "Skin Deep Ebony",
    "Armor Cloth",
    "Cyber Metal",
    "Alien Scales",
    "Eye Glass"
  )

  fun getBuiltInCharacterLibrary(): List<CharacterPresetInfo> = listOf(
    CharacterPresetInfo(
      id = "char_male_hero",
      name = "Realistic Male Full-Body",
      bodyType = CharacterBodyType.MALE_HUMAN,
      category = "Full-Body",
      description = "Anatomical male mesh with sculpted pectoral/ribcage topology, nose/jaw facial contour & humanoid rig.",
      materialPreset = "Skin Warm",
      estimatedPolys = 680
    ),
    CharacterPresetInfo(
      id = "char_female_hero",
      name = "Realistic Female Full-Body",
      bodyType = CharacterBodyType.FEMALE_HUMAN,
      category = "Full-Body",
      description = "Balanced female anatomical mesh with sculpted waist/hips, expressive face contours & rig.",
      materialPreset = "Skin Fair",
      estimatedPolys = 660
    ),
    CharacterPresetInfo(
      id = "char_white_clay_male",
      name = "White Clay Male Model",
      bodyType = CharacterBodyType.MALE_HUMAN,
      category = "White Clay",
      description = "Studio matte chalk-white clay sculpting base mesh ideal for lighting, posing & clothing fitting.",
      materialPreset = "White Clay",
      estimatedPolys = 680
    ),
    CharacterPresetInfo(
      id = "char_white_clay_female",
      name = "White Clay Female Model",
      bodyType = CharacterBodyType.FEMALE_HUMAN,
      category = "White Clay",
      description = "Matte sculptural white clay female mannequin base mesh for garment fitting & anatomy study.",
      materialPreset = "White Clay",
      estimatedPolys = 660
    ),
    CharacterPresetInfo(
      id = "char_half_body_male",
      name = "Half-Body Male Bust",
      bodyType = CharacterBodyType.HALF_BODY_MALE,
      category = "Half-Body",
      description = "Clean upper-torso & portrait bust male figure for close-up facial expressions, hair & shirts.",
      materialPreset = "Skin Warm",
      estimatedPolys = 520,
      isHalfBody = true
    ),
    CharacterPresetInfo(
      id = "char_half_body_female",
      name = "Half-Body Female Bust",
      bodyType = CharacterBodyType.HALF_BODY_FEMALE,
      category = "Half-Body",
      description = "Clean upper-torso & portrait bust female figure with matte White Clay or realistic skin finish.",
      materialPreset = "White Clay",
      estimatedPolys = 510,
      isHalfBody = true
    ),
    CharacterPresetInfo(
      id = "char_default_human",
      name = "Neutral Base Humanoid",
      bodyType = CharacterBodyType.DEFAULT_HUMAN,
      category = "Full-Body",
      description = "Balanced neutral base human mesh with clean edge loops, UV unwrap, 16-bone skeleton & facial morphs.",
      materialPreset = "Skin Golden Tan",
      estimatedPolys = 620
    ),
    CharacterPresetInfo(
      id = "char_child_explorer",
      name = "Child Character",
      bodyType = CharacterBodyType.CHILD_HUMAN,
      category = "Ages",
      description = "Youthful proportions with larger cranial ratio, soft facial contours & articulated rig.",
      materialPreset = "Skin Warm",
      estimatedPolys = 1280
    ),
    CharacterPresetInfo(
      id = "char_elderly_sage",
      name = "Elderly Character",
      bodyType = CharacterBodyType.ELDERLY_HUMAN,
      category = "Ages",
      description = "Mature sculpted posture with gentle forward spine curve & facial expression shape keys.",
      materialPreset = "Skin Rich Brown",
      estimatedPolys = 1420
    ),
    CharacterPresetInfo(
      id = "char_anatomy_ecorche",
      name = "Anatomy Écorché Reference",
      bodyType = CharacterBodyType.ANATOMY_REFERENCE,
      category = "Anatomy",
      description = "High-definition anatomical écorché sculpting deltoids, pectorals, abdominals & limb musculature.",
      materialPreset = "Skin Warm",
      estimatedPolys = 1860
    ),
    CharacterPresetInfo(
      id = "char_cyber_robot",
      name = "Cybernetic Mech Robot",
      bodyType = CharacterBodyType.CYBER_ROBOT,
      category = "Stylized",
      description = "Beveled cylindrical android mech with dome helmet, curved visor optics & articulated joints.",
      materialPreset = "Cyber Metal",
      estimatedPolys = 480
    ),
    CharacterPresetInfo(
      id = "char_alien_creature",
      name = "Sci-Fi Alien Creature",
      bodyType = CharacterBodyType.CREATURE,
      category = "Creature",
      description = "Organic bipedal creature with sculpted horns, dorsal ridge, clawed forearms & curved tail.",
      materialPreset = "Alien Scales",
      estimatedPolys = 1640
    ),
    CharacterPresetInfo(
      id = "char_quadruped_wolf",
      name = "Quadruped Animal",
      bodyType = CharacterBodyType.QUADRUPED,
      category = "Animal",
      description = "Four-legged quadruped with organic ribcage, tapered muzzle, four articulated legs & flowing tail.",
      materialPreset = "Armor Cloth",
      estimatedPolys = 1520
    )
  )

  private data class LoftRing(
    val center: Vec3,
    val rx: Float,
    val rz: Float,
    val tiltXRad: Float = 0f
  )

  fun buildProceduralCharacter(
    bodyType: CharacterBodyType,
    heightScale: Float = 1.0f,
    shoulderWidth: Float = 1.0f,
    limbThickness: Float = 1.0f,
    clothingStyle: ClothingStyle = ClothingStyle.CASUAL_TUNIC,
    hairStyle: HairStylePreset = HairStylePreset.SHORT,
    proportions: CharacterProportionParams = CharacterProportionParams()
  ): Mesh3D {
    val verts = mutableListOf<Vertex>()
    val faces = mutableListOf<Face>()
    var vid = 0
    var fid = 0
    val effHeight = heightScale * proportions.heightScale
    val effShoulder = shoulderWidth * proportions.shoulderWidth
    val effLimb = limbThickness * proportions.limbThickness
    val effWaist = proportions.waistRatio
    val effHip = proportions.hipWidth
    val effHead = proportions.headScale

    fun addLoftRings(rings: List<LoftRing>, segments: Int = 18, capEnds: Boolean = true) {
      if (rings.size < 2) return
      val ringStarts = ArrayList<Int>(rings.size)
      for ((rIdx, ring) in rings.withIndex()) {
        val vCoord = rIdx.toFloat() / (rings.size - 1).coerceAtLeast(1)
        val start = vid
        ringStarts.add(start)
        val cTilt = cos(ring.tiltXRad)
        val sTilt = sin(ring.tiltXRad)
        for (s in 0 until segments) {
          val uCoord = s.toFloat() / segments
          val th = (2.0 * PI * uCoord).toFloat()
          val lx = ring.rx * cos(th)
          val lz = -ring.rz * sin(th)
          val ry = -lz * sTilt
          val rz = lz * cTilt
          val pos = Vec3(
            ring.center.x + lx,
            (ring.center.y + ry) * effHeight,
            ring.center.z + rz
          )
          verts.add(Vertex(id = vid++, position = pos, uv = Vec2(uCoord, vCoord)))
        }
      }
      for (r in 0 until rings.size - 1) {
        val r0 = ringStarts[r]
        val r1 = ringStarts[r + 1]
        for (s in 0 until segments) {
          val next = (s + 1) % segments
          faces.add(Face(fid++, listOf(r0 + s, r0 + next, r1 + next, r1 + s)))
        }
      }
      if (capEnds) {
        val first = rings.first()
        val botCenter = vid++
        verts.add(Vertex(botCenter, Vec3(first.center.x, first.center.y * effHeight, first.center.z), uv = Vec2(0.5f, 0f)))
        val botCapStart = vid
        val r0Verts = ringStarts.first()
        for (s in 0 until segments) {
          val src = verts[r0Verts + s]
          verts.add(Vertex(vid++, src.position, uv = src.uv))
        }
        for (s in 0 until segments) {
          val next = (s + 1) % segments
          faces.add(Face(fid++, listOf(botCenter, botCapStart + next, botCapStart + s)))
        }
        val last = rings.last()
        val topCenter = vid++
        verts.add(Vertex(topCenter, Vec3(last.center.x, last.center.y * effHeight, last.center.z), uv = Vec2(0.5f, 1f)))
        val topCapStart = vid
        val rLastVerts = ringStarts.last()
        for (s in 0 until segments) {
          val src = verts[rLastVerts + s]
          verts.add(Vertex(vid++, src.position, uv = src.uv))
        }
        for (s in 0 until segments) {
          val next = (s + 1) % segments
          faces.add(Face(fid++, listOf(topCenter, topCapStart + s, topCapStart + next)))
        }
      }
    }

    fun addSculptedEllipsoid(
      center: Vec3,
      rx: Float,
      ry: Float,
      rz: Float,
      rings: Int = 12,
      segments: Int = 20,
      frontBulge: Float = 0f,
      isHumanHead: Boolean = false
    ) {
      val topPole = vid++
      verts.add(Vertex(topPole, Vec3(center.x, (center.y + ry) * effHeight, center.z), uv = Vec2(0.5f, 0f)))
      val rowStarts = ArrayList<Int>(rings - 1)
      for (r in 1 until rings) {
        val vCoord = r.toFloat() / rings
        val phi = (PI * vCoord).toFloat()
        val cy = center.y + ry * cos(phi)
        val sinP = sin(phi)
        rowStarts.add(vid)
        for (s in 0 until segments) {
          val uCoord = s.toFloat() / segments
          val th = (2.0 * PI * uCoord).toFloat()
          val sinTh = sin(th)
          val cosTh = cos(th)
          var x = center.x + rx * sinP * sinTh
          val rawZ = rz * sinP * cosTh
          val noseBump = if (frontBulge != 0f && rawZ > 0f && vCoord in 0.42f..0.70f && kotlin.math.abs(sinTh) < 0.25f) {
            frontBulge * proportions.noseProminence * (1f - kotlin.math.abs(vCoord - 0.56f) * 6f).coerceIn(0f, 1f)
          } else 0f
          var faceZ = center.z + rawZ + noseBump
          if (isHumanHead && rawZ > 0f) {
            // Brow ridge sculpt (vCoord ~0.34..0.46)
            if (vCoord in 0.34f..0.46f && kotlin.math.abs(sinTh) < 0.55f) {
              faceZ += 0.016f * proportions.browRidge
            }
            // Eye socket subtle recess + spacing (vCoord ~0.46..0.55)
            val eyeCenter = 0.28f * proportions.eyeSpacing
            if (vCoord in 0.46f..0.55f && kotlin.math.abs(kotlin.math.abs(sinTh) - eyeCenter) < 0.14f) {
              faceZ -= 0.014f
            }
            // Cheekbone prominence (vCoord ~0.56..0.68)
            if (vCoord in 0.56f..0.68f && kotlin.math.abs(sinTh) in 0.30f..0.78f) {
              val cheekW = 0.018f * (proportions.cheekboneFullness - 0.5f)
              x += kotlin.math.sign(sinTh) * cheekW
              faceZ += cheekW * 0.8f
            }
            // Lip fullness (vCoord ~0.71..0.80)
            if (vCoord in 0.71f..0.80f && kotlin.math.abs(sinTh) < 0.30f) {
              faceZ += 0.015f * proportions.lipFullness
            }
            // Jawline width contour (vCoord ~0.76..0.94)
            if (vCoord > 0.76f) {
              x *= (0.85f + 0.15f * proportions.jawWidth)
            }
          }
          verts.add(Vertex(vid++, Vec3(x, cy * effHeight, faceZ), uv = Vec2(uCoord, vCoord)))
        }
      }
      val botPole = vid++
      verts.add(Vertex(botPole, Vec3(center.x, (center.y - ry) * effHeight, center.z), uv = Vec2(0.5f, 1f)))

      val firstRow = rowStarts.first()
      for (s in 0 until segments) {
        val next = (s + 1) % segments
        faces.add(Face(fid++, listOf(topPole, firstRow + s, firstRow + next)))
      }
      for (r in 0 until rowStarts.size - 1) {
        val a = rowStarts[r]
        val b = rowStarts[r + 1]
        for (s in 0 until segments) {
          val next = (s + 1) % segments
          faces.add(Face(fid++, listOf(a + s, b + s, b + next, a + next)))
        }
      }
      val lastRow = rowStarts.last()
      for (s in 0 until segments) {
        val next = (s + 1) % segments
        faces.add(Face(fid++, listOf(lastRow + s, botPole, lastRow + next)))
      }
    }

    fun addHumanoidLimbs(torsoW: Float, armW: Float, legW: Float, isFemale: Boolean) {
      val armX = torsoW + armW * 0.85f + 0.04f
      val legX = torsoW * (if (isFemale) 0.48f else 0.46f)
      for (side in listOf(-1f, 1f)) {
        val sx = side * armX
        // Shoulder deltoid cap
        addSculptedEllipsoid(Vec3(sx - side * 0.03f, 1.56f, 0f), armW * 1.12f, 0.11f, armW * 1.08f, rings = 8, segments = 16)
        // Tapered arm: bicep -> elbow -> forearm -> wrist -> sculpted hand
        addLoftRings(
          listOf(
            LoftRing(Vec3(sx, 1.52f, 0f), armW * 1.05f, armW * 1.02f),
            LoftRing(Vec3(sx, 1.34f, 0.01f), armW * 0.98f, armW * 0.96f),
            LoftRing(Vec3(sx + side * 0.015f, 1.16f, 0.01f), armW * 0.84f, armW * 0.84f),
            LoftRing(Vec3(sx + side * 0.025f, 0.96f, 0.03f), armW * 0.86f, armW * 0.82f),
            LoftRing(Vec3(sx + side * 0.03f, 0.80f, 0.04f), armW * 0.64f, armW * 0.62f),
            LoftRing(Vec3(sx + side * 0.035f, 0.72f, 0.05f), armW * 0.78f, armW * 0.95f),
            LoftRing(Vec3(sx + side * 0.035f, 0.65f, 0.05f), armW * 0.50f, armW * 0.68f)
          ),
          segments = 16
        )

        val lx = side * legX
        // Tapered leg: hip -> thigh -> knee -> calf -> ankle
        addLoftRings(
          listOf(
            LoftRing(Vec3(lx, 0.86f, 0f), legW * 1.18f, legW * 1.15f),
            LoftRing(Vec3(lx, 0.68f, 0.01f), legW * 1.08f, legW * 1.05f),
            LoftRing(Vec3(lx, 0.48f, 0.01f), legW * 0.85f, legW * 0.86f),
            LoftRing(Vec3(lx, 0.30f, -0.01f), legW * 0.92f, legW * 0.94f),
            LoftRing(Vec3(lx, 0.12f, 0f), legW * 0.68f, legW * 0.70f)
          ),
          segments = 18
        )
        // Sculpted foot / boot
        addLoftRings(
          listOf(
            LoftRing(Vec3(lx, 0.01f, 0.06f), legW * 0.86f, legW * 1.52f),
            LoftRing(Vec3(lx, 0.07f, 0.05f), legW * 0.82f, legW * 1.40f),
            LoftRing(Vec3(lx, 0.12f, 0.01f), legW * 0.66f, legW * 0.84f)
          ),
          segments = 16
        )
      }
    }

    fun addUpperArmsOnly(torsoW: Float, armW: Float, yShift: Float = 0f) {
      val armX = torsoW + armW * 0.85f + 0.04f
      for (side in listOf(-1f, 1f)) {
        val sx = side * armX
        addSculptedEllipsoid(Vec3(sx - side * 0.03f, 1.56f + yShift, 0f), armW * 1.12f, 0.11f, armW * 1.08f, rings = 8, segments = 16)
        addLoftRings(
          listOf(
            LoftRing(Vec3(sx, 1.52f + yShift, 0f), armW * 1.05f, armW * 1.02f),
            LoftRing(Vec3(sx, 1.32f + yShift, 0.01f), armW * 0.96f, armW * 0.94f),
            LoftRing(Vec3(sx + side * 0.015f, 1.12f + yShift, 0.02f), armW * 0.82f, armW * 0.82f),
            LoftRing(Vec3(sx + side * 0.020f, 0.92f + yShift, 0.03f), armW * 0.68f, armW * 0.68f)
          ),
          segments = 16
        )
      }
    }

    when (bodyType) {
      CharacterBodyType.DEFAULT_HUMAN, CharacterBodyType.MALE_HUMAN, CharacterBodyType.ATHLETIC, CharacterBodyType.STYLIZED, CharacterBodyType.HEAVY -> {
        val isMale = bodyType == CharacterBodyType.MALE_HUMAN || bodyType == CharacterBodyType.HEAVY
        val torsoW = (if (bodyType == CharacterBodyType.HEAVY) 0.44f else if (isMale) 0.40f else 0.35f) * effShoulder
        val legW = (if (isMale) 0.125f else 0.108f) * effLimb
        val armW = (if (isMale) 0.105f else 0.088f) * effLimb
        val headR = 0.20f * effHead

        // Anatomical sculpted torso: pelvis -> waist -> ribcage -> chest -> shoulders -> neck
        addLoftRings(
          listOf(
            LoftRing(Vec3(0f, 0.82f, 0f), torsoW * 0.66f * effHip, 0.15f),
            LoftRing(Vec3(0f, 0.96f, 0f), torsoW * 0.76f * effHip, 0.17f),
            LoftRing(Vec3(0f, 1.14f, 0.01f), torsoW * 0.72f * effWaist, 0.16f),
            LoftRing(Vec3(0f, 1.36f, 0.02f), torsoW * 0.92f, 0.20f),
            LoftRing(Vec3(0f, 1.56f, 0.01f), torsoW * 1.02f, 0.21f),
            LoftRing(Vec3(0f, 1.68f, 0f), torsoW * 0.65f, 0.14f),
            LoftRing(Vec3(0f, 1.72f, 0f), 0.085f, 0.085f),
            LoftRing(Vec3(0f, 1.84f, 0.01f), 0.078f, 0.082f)
          ),
          segments = 24
        )
        // Contoured head cranium + nose bridge + jaw + hair volume
        addSculptedEllipsoid(Vec3(0f, 2.04f, 0f), headR, headR * 1.12f, headR * 1.06f, rings = 14, segments = 26, frontBulge = 0.048f, isHumanHead = true)
        addSculptedEllipsoid(Vec3(0f, 1.88f, 0.05f), headR * 0.66f * proportions.jawWidth, 0.09f, headR * 0.72f, rings = 8, segments = 16)
        addSculptedEllipsoid(Vec3(0f, 2.16f, -0.02f), headR * 1.06f, 0.11f, headR * 1.10f, rings = 8, segments = 20)
        addHumanoidLimbs(torsoW, armW, legW, isFemale = false)
      }

      CharacterBodyType.FEMALE_HUMAN -> {
        val torsoW = 0.33f * effShoulder
        val legW = 0.095f * effLimb
        val armW = 0.080f * effLimb
        val headR = 0.188f * effHead

        addLoftRings(
          listOf(
            LoftRing(Vec3(0f, 0.80f, 0f), torsoW * 0.78f * effHip, 0.16f),
            LoftRing(Vec3(0f, 0.94f, 0f), torsoW * 0.88f * effHip, 0.18f),
            LoftRing(Vec3(0f, 1.14f, 0.01f), torsoW * 0.64f * effWaist, 0.145f),
            LoftRing(Vec3(0f, 1.38f, 0.03f), torsoW * 0.86f, 0.19f),
            LoftRing(Vec3(0f, 1.54f, 0f), torsoW * 0.90f, 0.17f),
            LoftRing(Vec3(0f, 1.64f, 0f), torsoW * 0.45f, 0.11f),
            LoftRing(Vec3(0f, 1.70f, 0f), 0.068f, 0.072f),
            LoftRing(Vec3(0f, 1.82f, 0.01f), 0.065f, 0.070f)
          ),
          segments = 24
        )
        addSculptedEllipsoid(Vec3(0f, 2.00f, 0f), headR, headR * 1.10f, headR * 1.04f, rings = 14, segments = 26, frontBulge = 0.042f, isHumanHead = true)
        addSculptedEllipsoid(Vec3(0f, 1.84f, 0.04f), headR * 0.60f * proportions.jawWidth, 0.08f, headR * 0.66f, rings = 8, segments = 16)
        // Flowing sculpted back hair
        addSculptedEllipsoid(Vec3(0f, 2.08f, -0.05f), headR * 1.10f, 0.14f, headR * 1.15f, rings = 8, segments = 20)
        addLoftRings(
          listOf(
            LoftRing(Vec3(0f, 2.04f, -0.13f), headR * 0.92f, 0.08f),
            LoftRing(Vec3(0f, 1.82f, -0.15f), headR * 0.96f, 0.07f),
            LoftRing(Vec3(0f, 1.58f, -0.17f), headR * 0.70f, 0.05f)
          ),
          segments = 16
        )
        addHumanoidLimbs(torsoW, armW, legW, isFemale = true)
      }

      CharacterBodyType.HALF_BODY_MALE -> {
        val torsoW = 0.40f * effShoulder
        val armW = 0.105f * effLimb
        val headR = 0.20f * effHead
        val yOff = -0.80f
        // Sculpted bust pedestal cut cleanly at pelvis/waist -> chest -> shoulders -> neck
        addLoftRings(
          listOf(
            LoftRing(Vec3(0f, 0.82f + yOff, 0f), torsoW * 0.66f * effHip, 0.15f),
            LoftRing(Vec3(0f, 0.96f + yOff, 0f), torsoW * 0.76f * effWaist, 0.17f),
            LoftRing(Vec3(0f, 1.14f + yOff, 0.01f), torsoW * 0.74f * effWaist, 0.165f),
            LoftRing(Vec3(0f, 1.36f + yOff, 0.02f), torsoW * 0.94f, 0.205f),
            LoftRing(Vec3(0f, 1.56f + yOff, 0.01f), torsoW * 1.02f, 0.21f),
            LoftRing(Vec3(0f, 1.68f + yOff, 0f), torsoW * 0.65f, 0.14f),
            LoftRing(Vec3(0f, 1.72f + yOff, 0f), 0.085f, 0.085f),
            LoftRing(Vec3(0f, 1.84f + yOff, 0.01f), 0.078f, 0.082f)
          ),
          segments = 24
        )
        addSculptedEllipsoid(Vec3(0f, 2.04f + yOff, 0f), headR, headR * 1.12f, headR * 1.06f, rings = 14, segments = 26, frontBulge = 0.048f, isHumanHead = true)
        addSculptedEllipsoid(Vec3(0f, 1.88f + yOff, 0.05f), headR * 0.66f * proportions.jawWidth, 0.09f, headR * 0.72f, rings = 8, segments = 16)
        addUpperArmsOnly(torsoW, armW, yOff)
      }

      CharacterBodyType.HALF_BODY_FEMALE -> {
        val torsoW = 0.33f * effShoulder
        val armW = 0.080f * effLimb
        val headR = 0.188f * effHead
        val yOff = -0.80f
        addLoftRings(
          listOf(
            LoftRing(Vec3(0f, 0.80f + yOff, 0f), torsoW * 0.78f * effHip, 0.16f),
            LoftRing(Vec3(0f, 0.94f + yOff, 0f), torsoW * 0.84f * effWaist, 0.175f),
            LoftRing(Vec3(0f, 1.14f + yOff, 0.01f), torsoW * 0.64f * effWaist, 0.145f),
            LoftRing(Vec3(0f, 1.38f + yOff, 0.03f), torsoW * 0.86f, 0.19f),
            LoftRing(Vec3(0f, 1.54f + yOff, 0f), torsoW * 0.90f, 0.17f),
            LoftRing(Vec3(0f, 1.64f + yOff, 0f), torsoW * 0.45f, 0.11f),
            LoftRing(Vec3(0f, 1.70f + yOff, 0f), 0.068f, 0.072f),
            LoftRing(Vec3(0f, 1.82f + yOff, 0.01f), 0.065f, 0.070f)
          ),
          segments = 24
        )
        addSculptedEllipsoid(Vec3(0f, 2.00f + yOff, 0f), headR, headR * 1.10f, headR * 1.04f, rings = 14, segments = 26, frontBulge = 0.042f, isHumanHead = true)
        addSculptedEllipsoid(Vec3(0f, 1.84f + yOff, 0.04f), headR * 0.60f * proportions.jawWidth, 0.08f, headR * 0.66f, rings = 8, segments = 16)
        addUpperArmsOnly(torsoW, armW, yOff)
      }

      CharacterBodyType.CYBER_ROBOT -> {
        val torsoW = 0.41f * shoulderWidth
        val armW = 0.112f * limbThickness
        val legW = 0.125f * limbThickness

        // Tapered armored mech chassis
        addLoftRings(
          listOf(
            LoftRing(Vec3(0f, 0.84f, 0f), torsoW * 0.72f, 0.17f),
            LoftRing(Vec3(0f, 1.00f, 0f), torsoW * 0.80f, 0.20f),
            LoftRing(Vec3(0f, 1.18f, 0f), 0.15f, 0.14f),
            LoftRing(Vec3(0f, 1.38f, 0.02f), torsoW * 0.95f, 0.23f),
            LoftRing(Vec3(0f, 1.60f, 0.01f), torsoW * 1.06f, 0.24f),
            LoftRing(Vec3(0f, 1.72f, 0f), torsoW * 0.60f, 0.15f),
            LoftRing(Vec3(0f, 1.84f, 0f), 0.085f, 0.085f)
          ),
          segments = 20
        )
        // Chest power core ring
        addSculptedEllipsoid(Vec3(0f, 1.52f, 0.22f), 0.10f, 0.10f, 0.06f, rings = 8, segments = 18)
        // Dome helmet + curved optic visor + comm antenna
        addSculptedEllipsoid(Vec3(0f, 2.04f, 0f), 0.20f, 0.19f, 0.22f, rings = 10, segments = 20)
        addSculptedEllipsoid(Vec3(0f, 2.05f, 0.18f), 0.15f, 0.055f, 0.06f, rings = 6, segments = 16)
        addLoftRings(
          listOf(
            LoftRing(Vec3(0f, 2.21f, -0.02f), 0.025f, 0.025f),
            LoftRing(Vec3(0f, 2.40f, -0.02f), 0.010f, 0.010f)
          ),
          segments = 12
        )
        addHumanoidLimbs(torsoW, armW, legW, isFemale = false)
      }

      CharacterBodyType.CHILD_HUMAN -> {
        val childH = 0.78f
        val torsoW = 0.27f * shoulderWidth
        val legW = 0.082f * limbThickness
        val armW = 0.072f * limbThickness
        val headR = 0.21f
        addLoftRings(
          listOf(
            LoftRing(Vec3(0f, 0.72f * childH, 0f), torsoW * 0.72f, 0.14f),
            LoftRing(Vec3(0f, 0.96f * childH, 0f), torsoW * 0.80f, 0.15f),
            LoftRing(Vec3(0f, 1.24f * childH, 0.01f), torsoW * 0.84f, 0.16f),
            LoftRing(Vec3(0f, 1.48f * childH, 0.01f), torsoW * 0.92f, 0.17f),
            LoftRing(Vec3(0f, 1.66f * childH, 0f), 0.075f, 0.075f),
            LoftRing(Vec3(0f, 1.78f * childH, 0.01f), 0.072f, 0.076f)
          ),
          segments = 22
        )
        addSculptedEllipsoid(Vec3(0f, 1.98f * childH, 0f), headR, headR * 1.08f, headR * 1.05f, rings = 14, segments = 24, frontBulge = 0.032f)
        addSculptedEllipsoid(Vec3(0f, 1.84f * childH, 0.04f), headR * 0.62f, 0.07f, headR * 0.68f, rings = 10, segments = 18)
        addHumanoidLimbs(torsoW, armW, legW, isFemale = false)
      }

      CharacterBodyType.ELDERLY_HUMAN -> {
        val torsoW = 0.36f * shoulderWidth
        val legW = 0.098f * limbThickness
        val armW = 0.082f * limbThickness
        val headR = 0.195f
        addLoftRings(
          listOf(
            LoftRing(Vec3(0f, 0.80f, 0f), torsoW * 0.74f, 0.16f),
            LoftRing(Vec3(0f, 0.98f, 0.02f), torsoW * 0.84f, 0.19f),
            LoftRing(Vec3(0f, 1.18f, 0.04f), torsoW * 0.86f, 0.20f),
            LoftRing(Vec3(0f, 1.38f, 0.07f), torsoW * 0.90f, 0.21f),
            LoftRing(Vec3(0f, 1.54f, 0.10f), torsoW * 0.88f, 0.19f),
            LoftRing(Vec3(0f, 1.66f, 0.12f), 0.082f, 0.084f),
            LoftRing(Vec3(0f, 1.78f, 0.14f), 0.076f, 0.080f)
          ),
          segments = 24
        )
        addSculptedEllipsoid(Vec3(0f, 1.95f, 0.15f), headR, headR * 1.10f, headR * 1.04f, rings = 14, segments = 24, frontBulge = 0.045f)
        addSculptedEllipsoid(Vec3(0f, 1.80f, 0.20f), headR * 0.64f, 0.085f, headR * 0.70f, rings = 10, segments = 18)
        addHumanoidLimbs(torsoW, armW, legW, isFemale = false)
      }

      CharacterBodyType.ANATOMY_REFERENCE -> {
        val torsoW = 0.42f * shoulderWidth
        val legW = 0.130f * limbThickness
        val armW = 0.108f * limbThickness
        val headR = 0.195f
        addLoftRings(
          listOf(
            LoftRing(Vec3(0f, 0.80f, 0f), torsoW * 0.62f, 0.14f),
            LoftRing(Vec3(0f, 0.94f, 0.01f), torsoW * 0.74f, 0.17f),
            LoftRing(Vec3(0f, 1.10f, 0.02f), torsoW * 0.68f, 0.155f),
            LoftRing(Vec3(0f, 1.24f, 0.03f), torsoW * 0.78f, 0.175f),
            LoftRing(Vec3(0f, 1.40f, 0.04f), torsoW * 0.96f, 0.215f),
            LoftRing(Vec3(0f, 1.56f, 0.02f), torsoW * 1.06f, 0.22f),
            LoftRing(Vec3(0f, 1.66f, 0f), torsoW * 0.68f, 0.15f),
            LoftRing(Vec3(0f, 1.72f, 0f), 0.092f, 0.090f),
            LoftRing(Vec3(0f, 1.84f, 0.01f), 0.082f, 0.084f)
          ),
          segments = 28
        )
        // Pectoral & shoulder anatomy volumes
        for (side in listOf(-1f, 1f)) {
          addSculptedEllipsoid(Vec3(side * 0.14f, 1.44f, 0.13f), 0.13f, 0.10f, 0.08f, rings = 10, segments = 18)
          addSculptedEllipsoid(Vec3(side * 0.11f, 1.04f, 0.11f), 0.08f, 0.14f, 0.06f, rings = 10, segments = 16)
        }
        addSculptedEllipsoid(Vec3(0f, 2.04f, 0f), headR, headR * 1.14f, headR * 1.08f, rings = 14, segments = 26, frontBulge = 0.05f)
        addSculptedEllipsoid(Vec3(0f, 1.88f, 0.05f), headR * 0.68f, 0.092f, headR * 0.74f, rings = 10, segments = 18)
        addHumanoidLimbs(torsoW, armW, legW, isFemale = false)
      }

      CharacterBodyType.CREATURE -> {
        val torsoW = 0.44f * shoulderWidth
        val armW = 0.13f * limbThickness
        // Hunched muscular creature torso + neck + cranium (high segment smoothness)
        addLoftRings(
          listOf(
            LoftRing(Vec3(0f, 0.78f, -0.04f), torsoW * 0.64f, 0.22f),
            LoftRing(Vec3(0f, 0.96f, -0.01f), torsoW * 0.86f, 0.26f),
            LoftRing(Vec3(0f, 1.16f, 0.03f), torsoW * 1.02f, 0.30f),
            LoftRing(Vec3(0f, 1.44f, 0.08f), torsoW * 0.88f, 0.26f),
            LoftRing(Vec3(0f, 1.62f, 0.12f), 0.16f, 0.18f)
          ),
          segments = 22
        )
        addSculptedEllipsoid(Vec3(0f, 1.78f, 0.14f), 0.23f, 0.22f, 0.26f, rings = 14, segments = 22, frontBulge = 0.08f)
        // Swept cranial horns
        for (side in listOf(-1f, 1f)) {
          addLoftRings(
            listOf(
              LoftRing(Vec3(side * 0.14f, 1.88f, 0.10f), 0.055f, 0.055f),
              LoftRing(Vec3(side * 0.18f, 1.96f, 0.06f), 0.046f, 0.046f),
              LoftRing(Vec3(side * 0.20f, 2.04f, 0.01f), 0.032f, 0.032f),
              LoftRing(Vec3(side * 0.22f, 2.16f, -0.05f), 0.012f, 0.012f)
            ),
            segments = 16
          )
        }
        // Tapered muscular tail
        addLoftRings(
          listOf(
            LoftRing(Vec3(0f, 0.88f, -0.22f), 0.11f, 0.11f),
            LoftRing(Vec3(0f, 0.82f, -0.38f), 0.092f, 0.092f),
            LoftRing(Vec3(0f, 0.74f, -0.58f), 0.068f, 0.068f),
            LoftRing(Vec3(0f, 0.64f, -0.84f), 0.028f, 0.028f)
          ),
          segments = 18
        )
        addHumanoidLimbs(torsoW * 0.92f, armW, armW, isFemale = false)
      }

      CharacterBodyType.QUADRUPED -> {
        // Horizontal chest/ribcage/pelvis loft along Z (high segment smoothness)
        addLoftRings(
          listOf(
            LoftRing(Vec3(0f, 0.74f, -0.66f), 0.20f * shoulderWidth, 0.18f, tiltXRad = (PI / 2f).toFloat()),
            LoftRing(Vec3(0f, 0.72f, -0.42f), 0.23f * shoulderWidth, 0.21f, tiltXRad = (PI / 2f).toFloat()),
            LoftRing(Vec3(0f, 0.72f, -0.18f), 0.25f * shoulderWidth, 0.23f, tiltXRad = (PI / 2f).toFloat()),
            LoftRing(Vec3(0f, 0.76f, 0.26f), 0.29f * shoulderWidth, 0.26f, tiltXRad = (PI / 2f).toFloat()),
            LoftRing(Vec3(0f, 0.86f, 0.56f), 0.20f * shoulderWidth, 0.20f, tiltXRad = (PI / 2.6f).toFloat()),
            LoftRing(Vec3(0f, 1.04f, 0.66f), 0.14f, 0.15f, tiltXRad = (PI / 3.5f).toFloat())
          ),
          segments = 22
        )
        // Sculpted skull & tapered muzzle
        addSculptedEllipsoid(Vec3(0f, 1.10f, 0.70f), 0.17f, 0.17f, 0.20f, rings = 12, segments = 20)
        addLoftRings(
          listOf(
            LoftRing(Vec3(0f, 1.06f, 0.82f), 0.11f, 0.10f, tiltXRad = (PI / 2f).toFloat()),
            LoftRing(Vec3(0f, 1.05f, 0.94f), 0.085f, 0.08f, tiltXRad = (PI / 2f).toFloat()),
            LoftRing(Vec3(0f, 1.04f, 1.06f), 0.060f, 0.055f, tiltXRad = (PI / 2f).toFloat())
          ),
          segments = 16
        )
        val lw = 0.085f * limbThickness
        for (zPos in listOf(0.46f, -0.48f)) {
          for (side in listOf(-1f, 1f)) {
            addLoftRings(
              listOf(
                LoftRing(Vec3(side * 0.22f, 0.62f, zPos), lw * 1.15f, lw * 1.15f),
                LoftRing(Vec3(side * 0.22f, 0.34f, zPos), lw * 0.85f, lw * 0.85f),
                LoftRing(Vec3(side * 0.22f, 0.04f, zPos + 0.03f), lw * 0.95f, lw * 1.25f)
              ),
              segments = 16
            )
          }
        }
        // Tapered curved tail
        addLoftRings(
          listOf(
            LoftRing(Vec3(0f, 0.78f, -0.68f), 0.072f, 0.072f),
            LoftRing(Vec3(0f, 0.80f, -0.86f), 0.056f, 0.056f),
            LoftRing(Vec3(0f, 0.84f, -1.00f), 0.040f, 0.040f),
            LoftRing(Vec3(0f, 0.90f, -1.16f), 0.018f, 0.018f)
          ),
          segments = 16
        )
      }
    }

    // Apply optional Hair Style & Clothing layers on upright humanoid archetypes
    val isHumanoidArchetype = bodyType != CharacterBodyType.QUADRUPED && bodyType != CharacterBodyType.CREATURE && bodyType != CharacterBodyType.CYBER_ROBOT
    if (isHumanoidArchetype) {
      val halfOffsetY = if (bodyType == CharacterBodyType.HALF_BODY_MALE || bodyType == CharacterBodyType.HALF_BODY_FEMALE) -0.80f else 0f
      val headBaseY = (if (bodyType == CharacterBodyType.CHILD_HUMAN) 2.02f * 0.78f else 2.05f) + halfOffsetY
      val headScale = (if (bodyType == CharacterBodyType.CHILD_HUMAN) 0.21f else 0.195f) * effHead
      val zShift = if (bodyType == CharacterBodyType.ELDERLY_HUMAN) 0.14f else 0f
      when (hairStyle) {
        HairStylePreset.LONG_WAVY -> {
          addLoftRings(
            listOf(
              LoftRing(Vec3(0f, headBaseY + 0.02f, zShift - 0.14f), headScale * 1.05f, 0.09f),
              LoftRing(Vec3(0f, headBaseY - 0.22f, zShift - 0.16f), headScale * 1.12f, 0.08f),
              LoftRing(Vec3(0f, headBaseY - 0.46f, zShift - 0.17f), headScale * 0.86f, 0.06f)
            ),
            segments = 18
          )
        }
        HairStylePreset.PONYTAIL -> {
          addSculptedEllipsoid(Vec3(0f, headBaseY + 0.06f, zShift - 0.18f), 0.08f, 0.08f, 0.08f, rings = 8, segments = 14)
          addLoftRings(
            listOf(
              LoftRing(Vec3(0f, headBaseY + 0.04f, zShift - 0.20f), 0.065f, 0.065f),
              LoftRing(Vec3(0f, headBaseY - 0.18f, zShift - 0.25f), 0.085f, 0.075f),
              LoftRing(Vec3(0f, headBaseY - 0.40f, zShift - 0.27f), 0.035f, 0.035f)
            ),
            segments = 16
          )
        }
        HairStylePreset.MOHAWK -> {
          addLoftRings(
            listOf(
              LoftRing(Vec3(0f, headBaseY + 0.08f, zShift + 0.02f), 0.045f, headScale * 0.95f),
              LoftRing(Vec3(0f, headBaseY + 0.22f, zShift + 0.02f), 0.030f, headScale * 0.85f),
              LoftRing(Vec3(0f, headBaseY + 0.30f, zShift + 0.01f), 0.012f, headScale * 0.65f)
            ),
            segments = 14
          )
        }
        HairStylePreset.HELMET -> {
          addSculptedEllipsoid(Vec3(0f, headBaseY + 0.01f, zShift), headScale * 1.18f, headScale * 1.16f, headScale * 1.22f, rings = 12, segments = 22)
          addSculptedEllipsoid(Vec3(0f, headBaseY + 0.02f, zShift + headScale * 1.02f), headScale * 0.76f, 0.055f, 0.055f, rings = 8, segments = 16)
        }
        HairStylePreset.SHORT, HairStylePreset.NONE -> Unit
      }

      val torsoFactor = if (bodyType == CharacterBodyType.CHILD_HUMAN) 0.78f else 1f
      val tw = (if (bodyType == CharacterBodyType.CHILD_HUMAN) 0.28f else 0.37f) * effShoulder
      when (clothingStyle) {
        ClothingStyle.ARMOR_VEST -> {
          addLoftRings(
            listOf(
              LoftRing(Vec3(0f, 1.06f * torsoFactor + halfOffsetY, zShift * 0.3f), tw * 0.86f, 0.19f),
              LoftRing(Vec3(0f, 1.38f * torsoFactor + halfOffsetY, zShift * 0.5f), tw * 1.04f, 0.23f),
              LoftRing(Vec3(0f, 1.60f * torsoFactor + halfOffsetY, zShift * 0.6f), tw * 1.08f, 0.23f)
            ),
            segments = 22
          )
          for (side in listOf(-1f, 1f)) {
            addSculptedEllipsoid(Vec3(side * (tw + 0.06f), 1.56f * torsoFactor + halfOffsetY, zShift * 0.6f), 0.14f, 0.09f, 0.14f, rings = 8, segments = 16)
          }
        }
        ClothingStyle.LONG_COAT -> {
          val coatBotY = if (halfOffsetY != 0f) 0.82f + halfOffsetY else 0.44f * torsoFactor
          addLoftRings(
            listOf(
              LoftRing(Vec3(0f, coatBotY, 0f), tw * 1.06f, 0.24f),
              LoftRing(Vec3(0f, 0.88f * torsoFactor + halfOffsetY, zShift * 0.2f), tw * 0.96f, 0.22f),
              LoftRing(Vec3(0f, 1.14f * torsoFactor + halfOffsetY, zShift * 0.4f), tw * 0.86f, 0.20f),
              LoftRing(Vec3(0f, 1.54f * torsoFactor + halfOffsetY, zShift * 0.6f), tw * 1.04f, 0.22f)
            ),
            segments = 24
          )
        }
        ClothingStyle.CASUAL_TUNIC -> {
          addLoftRings(
            listOf(
              LoftRing(Vec3(0f, 0.86f * torsoFactor + halfOffsetY, 0f), tw * 0.84f, 0.19f),
              LoftRing(Vec3(0f, 1.24f * torsoFactor + halfOffsetY, zShift * 0.4f), tw * 0.92f, 0.21f),
              LoftRing(Vec3(0f, 1.56f * torsoFactor + halfOffsetY, zShift * 0.6f), tw * 1.02f, 0.215f)
            ),
            segments = 20
          )
        }
        ClothingStyle.NONE, ClothingStyle.ATHLETIC_SUIT -> Unit
      }
    }

    val mesh = Mesh3D(verts, mutableListOf(), faces)
    mesh.unwrapUvs(UvUnwrapMethod.CYLINDRICAL)
    mesh.recalculateNormals()
    DiagnosticLogger.info(LogCategory.RENDERING, TAG, "Built smooth sculpted mesh for ${bodyType.label}: ${verts.size} vertices, ${faces.size} faces.")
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
    DiagnosticLogger.info(LogCategory.RENDERING, TAG, "Generated walk cycle tracks for ${targetObj.name}")
  }

  fun createExpressionShapeKey(mesh: Mesh3D, expressionName: String, smileLift: Float): ShapeKey {
    val (_, maxB) = mesh.getBounds()
    val headThreshold = maxB.y - 0.48f
    val offsets = mutableMapOf<Int, Vec3>()
    for (v in mesh.vertices) {
      if (v.position.y >= headThreshold) {
        val factor = ((v.position.y - headThreshold) / 0.48f).coerceIn(0f, 1f)
        val lowHeadFactor = (1f - factor).coerceIn(0f, 1f)
        val dx = if (expressionName.lowercase().contains("jaw") || expressionName.lowercase().contains("surpris")) 0f else v.position.x * 0.08f * smileLift
        val dy = if (expressionName.lowercase().contains("jaw")) -0.10f * smileLift * lowHeadFactor else 0.06f * smileLift * factor
        val dz = 0.05f * smileLift
        offsets[v.id] = Vec3(dx, dy, dz)
      }
    }
    return ShapeKey(
      id = "expr_${expressionName.lowercase().replace(' ', '_')}_${System.nanoTime() and 0xFFFF}",
      name = expressionName,
      weight = 0.0f,
      vertexOffsets = offsets
    )
  }

  fun createStandardFacialShapeKeys(mesh: Mesh3D): List<ShapeKey> = listOf(
    createExpressionShapeKey(mesh, "Smile", 1.0f),
    createExpressionShapeKey(mesh, "Sad", -0.75f),
    createExpressionShapeKey(mesh, "Angry", -1.0f),
    createExpressionShapeKey(mesh, "Surprised", 0.95f),
    createExpressionShapeKey(mesh, "Jaw Open", 1.1f),
    createExpressionShapeKey(mesh, "Blink", -0.35f)
  )

  fun skinPresetMaterial(presetName: String): PbrMaterial = when (presetName) {
    "White Clay" -> PbrMaterial(
      name = "White Sculpting Clay",
      baseColor = Color(0xFFF3F2EE),
      metallic = 0f,
      roughness = 0.78f,
      specular = 0.22f,
      subsurface = 0.08f
    )
    "Skin Fair" -> PbrMaterial(
      name = "Fair Subsurface Skin",
      baseColor = Color(0xFFF2C8B4),
      metallic = 0f,
      roughness = 0.50f,
      specular = 0.36f,
      subsurface = 0.42f
    )
    "Skin Warm" -> PbrMaterial(
      name = "Subsurface Skin",
      baseColor = Color(0xFFE0A88C),
      metallic = 0f,
      roughness = 0.54f,
      specular = 0.35f,
      subsurface = 0.40f
    )
    "Skin Golden Tan" -> PbrMaterial(
      name = "Olive Tan Skin",
      baseColor = Color(0xFFC98B63),
      metallic = 0f,
      roughness = 0.52f,
      specular = 0.36f,
      subsurface = 0.38f
    )
    "Skin Rich Brown" -> PbrMaterial(
      name = "Rich Brown Skin",
      baseColor = Color(0xFF8D5538),
      metallic = 0f,
      roughness = 0.48f,
      specular = 0.40f,
      subsurface = 0.32f
    )
    "Skin Deep Ebony" -> PbrMaterial(
      name = "Deep Ebony Skin",
      baseColor = Color(0xFF543323),
      metallic = 0f,
      roughness = 0.44f,
      specular = 0.42f,
      subsurface = 0.28f
    )
    "Cyber Metal" -> PbrMaterial(
      name = "Cybernetic Alloy",
      baseColor = Color(0xFFB0BEC5),
      metallic = 0.88f,
      roughness = 0.24f,
      specular = 0.92f
    )
    "Alien Scales" -> PbrMaterial(
      name = "Alien Bio-Chitin",
      baseColor = Color(0xFF43A047),
      metallic = 0.35f,
      roughness = 0.45f,
      textureType = TextureType.VORONOI,
      textureScale = 6f
    )
    "Eye Glass" -> PbrMaterial(
      name = "Glossy Cornea",
      baseColor = Color(0xFF4FC3F7),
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
      baseColor = Color(0xFF3949AB),
      metallic = 0.25f,
      roughness = 0.68f,
      textureType = TextureType.FABRIC,
      textureScale = 8f
    )
  }
}
