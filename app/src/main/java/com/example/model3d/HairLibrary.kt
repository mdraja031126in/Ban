package com.example.model3d

import androidx.compose.ui.graphics.Color
import com.example.engine.ObjectType
import com.example.engine.PbrMaterial
import com.example.engine.SceneObject
import com.example.engine.Transform3D
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class HairCategory(val label: String) {
  ALL("All"),
  MALE("Male Styles"),
  FEMALE("Female Styles"),
  EYEBROWS("Eyebrows"),
  FACIAL_HAIR("Facial Hair")
}

enum class HairArchetype {
  SHORT_CROP,
  BUZZ_CREW,
  SIDE_PART,
  UNDERCUT_QUIFF,
  CURLY_FADE,
  AFRO_CURLS,
  MOHAWK,
  LONG_STRAIGHT,
  LONG_WAVY,
  CHIN_BOB,
  HIGH_PONYTAIL,
  TOP_BUN,
  TWIN_BRAIDS,
  BROWS_NATURAL,
  BROWS_ARCHED,
  BROWS_THICK,
  STUBBLE_BEARD,
  FULL_BEARD,
  MUSTACHE,
  GOATEE
}

data class HairColorSwatch(
  val name: String,
  val color: Color
)

data class HairAssetSpec(
  val id: String,
  val name: String,
  val category: HairCategory,
  val archetype: HairArchetype,
  val description: String,
  val defaultColorHex: Long,
  val tags: List<String> = emptyList()
)

data class HeadFitMetrics(
  val headCenterY: Float,
  val headRadius: Float,
  val faceFrontZ: Float
)

/**
 * 3D Hair, Eyebrow & Facial Hair Library with customizable color, sheen/roughness & head attachment.
 */
object HairLibrary {

  fun getColorSwatches(): List<HairColorSwatch> = listOf(
    HairColorSwatch("Jet Black", Color(0xFF19191C)),
    HairColorSwatch("Dark Espresso", Color(0xFF2E1E16)),
    HairColorSwatch("Chestnut", Color(0xFF5D3A26)),
    HairColorSwatch("Warm Auburn", Color(0xFF8B3E26)),
    HairColorSwatch("Golden Blonde", Color(0xFFD6AE5E)),
    HairColorSwatch("Platinum", Color(0xFFE8E2D0)),
    HairColorSwatch("Silver Gray", Color(0xFFA8ADB5)),
    HairColorSwatch("Copper Red", Color(0xFFA8422A))
  )

  fun getCatalog(): List<HairAssetSpec> = listOf(
    // Male Hairstyles
    HairAssetSpec("hair_m_short_crop", "Short Textured Crop", HairCategory.MALE, HairArchetype.SHORT_CROP, "Layered textured short crown with natural fringe contour.", 0xFF2E1E16, listOf("male", "short", "crop", "hair")),
    HairAssetSpec("hair_m_buzz", "Crew Buzz Cut", HairCategory.MALE, HairArchetype.BUZZ_CREW, "Close-cropped sculpted scalp cap with clean hairline.", 0xFF19191C, listOf("male", "short", "buzz", "military")),
    HairAssetSpec("hair_m_side_part", "Classic Side Part", HairCategory.MALE, HairArchetype.SIDE_PART, "Combed side-part silhouette with fuller top volume & tapered sides.", 0xFF472C1E, listOf("male", "formal", "side part", "short")),
    HairAssetSpec("hair_m_undercut", "Modern Undercut Quiff", HairCategory.MALE, HairArchetype.UNDERCUT_QUIFF, "Swept-back voluminous top pompadour over closely tapered sides.", 0xFF2E1E16, listOf("male", "undercut", "quiff", "modern")),
    HairAssetSpec("hair_m_curly_fade", "Curly Taper Fade", HairCategory.MALE, HairArchetype.CURLY_FADE, "Clustered coiled curls concentrated across the upper crown.", 0xFF19191C, listOf("male", "curly", "fade")),
    HairAssetSpec("hair_m_afro", "Full Curly Afro", HairCategory.MALE, HairArchetype.AFRO_CURLS, "Voluminous rounded cluster of textured curly locks.", 0xFF19191C, listOf("male", "female", "curly", "afro")),
    HairAssetSpec("hair_m_mohawk", "Sculpted Mohawk Crest", HairCategory.MALE, HairArchetype.MOHAWK, "High central swept crest running from forehead to nape.", 0xFF19191C, listOf("mohawk", "crest", "punk")),

    // Female Hairstyles
    HairAssetSpec("hair_f_long_straight", "Long Sleek Straight", HairCategory.FEMALE, HairArchetype.LONG_STRAIGHT, "Smooth parted crown cascading straight past the shoulders.", 0xFF2E1E16, listOf("female", "long", "straight", "silky")),
    HairAssetSpec("hair_f_long_wavy", "Long Flowing Waves", HairCategory.FEMALE, HairArchetype.LONG_WAVY, "Soft layered S-wave strands draping around shoulders & back.", 0xFF5D3A26, listOf("female", "long", "wavy", "curly")),
    HairAssetSpec("hair_f_bob", "Layered Chin Bob", HairCategory.FEMALE, HairArchetype.CHIN_BOB, "Rounded mid-length bob framing cheekbones & jawline.", 0xFF8B3E26, listOf("female", "bob", "short", "straight")),
    HairAssetSpec("hair_f_ponytail", "High Sleek Ponytail", HairCategory.FEMALE, HairArchetype.HIGH_PONYTAIL, "Pulled-back crown tied cleanly with flowing rear tail.", 0xFFD6AE5E, listOf("female", "ponytail", "athletic")),
    HairAssetSpec("hair_f_bun", "Sculpted Top Bun", HairCategory.FEMALE, HairArchetype.TOP_BUN, "Smooth updo hair crown topped with twisted chignon bun.", 0xFF2E1E16, listOf("female", "bun", "updo", "formal")),
    HairAssetSpec("hair_f_braids", "Twin Shoulder Braids", HairCategory.FEMALE, HairArchetype.TWIN_BRAIDS, "Center-parted crown braided into twin articulated side plaits.", 0xFF472C1E, listOf("female", "braids", "wavy", "traditional")),

    // Eyebrows
    HairAssetSpec("brow_natural", "Natural Tapered Eyebrows", HairCategory.EYEBROWS, HairArchetype.BROWS_NATURAL, "Balanced left & right brow arches following natural orbital ridge.", 0xFF2E1E16, listOf("eyebrows", "brows", "face")),
    HairAssetSpec("brow_arched", "High Arched Eyebrows", HairCategory.EYEBROWS, HairArchetype.BROWS_ARCHED, "Defined sculpted high-arch eyebrows for expressive portraits.", 0xFF19191C, listOf("eyebrows", "arched", "face")),
    HairAssetSpec("brow_thick", "Thick Expressive Eyebrows", HairCategory.EYEBROWS, HairArchetype.BROWS_THICK, "Full-volume brow ridges for strong male/stylized faces.", 0xFF19191C, listOf("eyebrows", "thick", "male")),

    // Facial Hair
    HairAssetSpec("facial_stubble", "Light Stubble Beard", HairCategory.FACIAL_HAIR, HairArchetype.STUBBLE_BEARD, "Close-fitting sculpted jawline & chin contour beard trim.", 0xFF2E1E16, listOf("beard", "stubble", "facial hair", "male")),
    HairAssetSpec("facial_full_beard", "Full Sculpted Beard", HairCategory.FACIAL_HAIR, HairArchetype.FULL_BEARD, "Thick contoured beard + mustache wrapping cheeks, chin & jaw.", 0xFF2E1E16, listOf("beard", "full beard", "facial hair")),
    HairAssetSpec("facial_mustache", "Classic Sculpted Mustache", HairCategory.FACIAL_HAIR, HairArchetype.MUSTACHE, "Tapered twin-curve upper-lip mustache.", 0xFF2E1E16, listOf("mustache", "facial hair", "male")),
    HairAssetSpec("facial_goatee", "Van Dyke Goatee", HairCategory.FACIAL_HAIR, HairArchetype.GOATEE, "Defined chin beard & connected upper mustache.", 0xFF19191C, listOf("goatee", "beard", "facial hair"))
  )

  fun inferHeadFit(character: SceneObject?): HeadFitMetrics {
    val mesh = character?.mesh
    if (mesh == null || mesh.vertices.isEmpty()) {
      return HeadFitMetrics(headCenterY = 2.04f, headRadius = 0.20f, faceFrontZ = 0.20f)
    }
    val (minB, maxB) = mesh.getBounds()
    val maxY = maxB.y
    val totalH = (maxB.y - minB.y).coerceAtLeast(0.4f)
    val approxHeadR = if (totalH < 1.65f) 0.195f else (0.195f * (totalH / 2.25f)).coerceIn(0.15f, 0.28f)
    val headCenterY = maxY - approxHeadR * 1.15f
    return HeadFitMetrics(
      headCenterY = headCenterY,
      headRadius = approxHeadR,
      faceFrontZ = approxHeadR * 1.02f
    )
  }

  fun buildHairMesh(
    spec: HairAssetSpec,
    fit: HeadFitMetrics = HeadFitMetrics(2.04f, 0.20f, 0.20f),
    forStandalonePreview: Boolean = false
  ): Mesh3D {
    val mb = ProceduralMeshBuilder()
    val cy = if (forStandalonePreview) 0.36f else fit.headCenterY
    val r = fit.headRadius
    val frontZ = fit.faceFrontZ

    fun addStrand(points: List<Pair<Vec3, Float>>, segs: Int = 12) {
      val sections = points.map { (p, rad) ->
        (0 until segs).map { i ->
          val th = (2.0 * PI * i / segs).toFloat()
          Vec3(p.x + rad * cos(th), p.y, p.z + rad * sin(th))
        }
      }
      mb.addLoftedProfile(sections, closedLoops = true, capEnds = true)
    }

    fun addScalpCap(rxMul: Float = 1.08f, ryMul: Float = 0.72f, rzMul: Float = 1.10f, yBias: Float = 0.07f, zBias: Float = -0.02f) {
      mb.addEllipsoid(
        center = Vec3(0f, cy + yBias * r * 5f, zBias),
        rx = r * rxMul,
        ry = r * ryMul,
        rz = r * rzMul,
        rings = 10,
        segs = 20
      )
    }

    when (spec.archetype) {
      HairArchetype.BUZZ_CREW -> {
        addScalpCap(1.03f, 0.68f, 1.04f, yBias = 0.055f, zBias = -0.015f)
      }
      HairArchetype.SHORT_CROP -> {
        addScalpCap(1.07f, 0.72f, 1.08f, yBias = 0.065f, zBias = -0.02f)
        for (i in -3..3) {
          mb.addEllipsoid(Vec3(i * 0.045f, cy + r * 0.65f, r * 0.68f), 0.048f, 0.042f, 0.07f, rings = 6, segs = 10)
        }
      }
      HairArchetype.SIDE_PART -> {
        addScalpCap(1.08f, 0.72f, 1.10f, yBias = 0.07f, zBias = -0.02f)
        mb.addEllipsoid(Vec3(0.04f, cy + r * 0.85f, 0.03f), r * 0.88f, r * 0.36f, r * 0.96f, rings = 8, segs = 18)
      }
      HairArchetype.UNDERCUT_QUIFF -> {
        addScalpCap(1.04f, 0.68f, 1.08f, yBias = 0.05f, zBias = -0.025f)
        addStrand(
          listOf(
            Vec3(0f, cy + r * 0.72f, r * 0.95f) to 0.075f,
            Vec3(0f, cy + r * 1.15f, r * 0.45f) to 0.115f,
            Vec3(0f, cy + r * 1.05f, -r * 0.35f) to 0.095f,
            Vec3(0f, cy + r * 0.62f, -r * 0.82f) to 0.060f
          ),
          segs = 14
        )
      }
      HairArchetype.CURLY_FADE -> {
        addScalpCap(1.02f, 0.66f, 1.04f, yBias = 0.05f, zBias = -0.01f)
        for (ix in -2..2) for (iz in -2..2) {
          val cx = ix * 0.062f
          val cz = iz * 0.062f
          if (cx * cx + cz * cz <= r * r * 1.1f) {
            mb.addEllipsoid(Vec3(cx, cy + r * 0.86f - cz * 0.1f, cz), 0.058f, 0.058f, 0.058f, rings = 6, segs = 10)
          }
        }
      }
      HairArchetype.AFRO_CURLS -> {
        mb.addEllipsoid(Vec3(0f, cy + r * 0.48f, -0.02f), r * 1.48f, r * 1.25f, r * 1.48f, rings = 10, segs = 18)
        for (k in 0 until 14) {
          val th = (2.0 * PI * k / 14.0).toFloat()
          val cr = r * 1.25f
          mb.addEllipsoid(Vec3(cr * cos(th), cy + r * 0.55f, cr * sin(th) - 0.02f), 0.075f, 0.075f, 0.075f, rings = 5, segs = 8)
        }
      }
      HairArchetype.MOHAWK -> {
        for (i in 0..6) {
          val t = i / 6f
          val z = r * 0.85f - t * r * 1.75f
          val y = cy + r * 0.72f + sin(t * PI.toFloat()) * r * 0.75f
          mb.addEllipsoid(Vec3(0f, y, z), 0.048f, 0.12f, 0.07f, rings = 6, segs = 12)
        }
      }
      HairArchetype.LONG_STRAIGHT -> {
        addScalpCap(1.10f, 0.78f, 1.14f, yBias = 0.07f, zBias = -0.03f)
        // Side + back curtains falling straight below shoulders
        for (i in -3..3) {
          val x = i * (r * 0.34f)
          val zBack = -r * 0.92f + kotlin.math.abs(i) * 0.025f
          addStrand(
            listOf(
              Vec3(x, cy + r * 0.35f, zBack) to 0.068f,
              Vec3(x * 1.08f, cy - 0.15f, zBack - 0.03f) to 0.065f,
              Vec3(x * 1.14f, cy - 0.46f, zBack - 0.04f) to 0.052f
            ),
            segs = 10
          )
        }
      }
      HairArchetype.LONG_WAVY -> {
        addScalpCap(1.12f, 0.78f, 1.15f, yBias = 0.07f, zBias = -0.03f)
        for (i in -3..3) {
          val x = i * (r * 0.35f)
          val zBack = -r * 0.90f + kotlin.math.abs(i) * 0.025f
          val waveOffset = if (i % 2 == 0) 0.035f else -0.035f
          addStrand(
            listOf(
              Vec3(x, cy + r * 0.38f, zBack) to 0.072f,
              Vec3(x * 1.08f + waveOffset, cy - 0.08f, zBack - 0.05f) to 0.070f,
              Vec3(x * 1.12f - waveOffset, cy - 0.28f, zBack - 0.02f) to 0.065f,
              Vec3(x * 1.16f + waveOffset * 0.5f, cy - 0.48f, zBack - 0.06f) to 0.048f
            ),
            segs = 10
          )
        }
      }
      HairArchetype.CHIN_BOB -> {
        addScalpCap(1.10f, 0.78f, 1.14f, yBias = 0.07f, zBias = -0.02f)
        for (side in listOf(-1f, 1f)) {
          addStrand(
            listOf(
              Vec3(side * r * 0.95f, cy + r * 0.30f, 0.02f) to 0.070f,
              Vec3(side * r * 1.08f, cy - 0.04f, 0.03f) to 0.075f,
              Vec3(side * r * 0.85f, cy - 0.20f, 0.05f) to 0.052f
            ),
            segs = 12
          )
        }
        addStrand(
          listOf(
            Vec3(0f, cy + r * 0.30f, -r * 0.92f) to r * 0.95f,
            Vec3(0f, cy - 0.16f, -r * 0.88f) to r * 0.85f
          ),
          segs = 16
        )
      }
      HairArchetype.HIGH_PONYTAIL -> {
        addScalpCap(1.06f, 0.72f, 1.10f, yBias = 0.06f, zBias = -0.02f)
        mb.addEllipsoid(Vec3(0f, cy + r * 0.36f, -r * 1.05f), 0.065f, 0.065f, 0.065f, rings = 6, segs = 12)
        addStrand(
          listOf(
            Vec3(0f, cy + r * 0.34f, -r * 1.08f) to 0.058f,
            Vec3(0f, cy + r * 0.05f, -r * 1.38f) to 0.088f,
            Vec3(0f, cy - 0.28f, -r * 1.46f) to 0.072f,
            Vec3(0f, cy - 0.46f, -r * 1.48f) to 0.034f
          ),
          segs = 14
        )
      }
      HairArchetype.TOP_BUN -> {
        addScalpCap(1.06f, 0.72f, 1.08f, yBias = 0.06f, zBias = -0.02f)
        mb.addEllipsoid(Vec3(0f, cy + r * 1.24f, -r * 0.45f), 0.105f, 0.095f, 0.105f, rings = 10, segs = 16)
      }
      HairArchetype.TWIN_BRAIDS -> {
        addScalpCap(1.08f, 0.74f, 1.10f, yBias = 0.06f, zBias = -0.02f)
        for (side in listOf(-1f, 1f)) {
          for (seg in 0..5) {
            val y = cy + r * 0.15f - seg * 0.095f
            val x = side * (r * 0.98f + seg * 0.012f)
            val z = -0.06f + seg * 0.028f
            mb.addEllipsoid(Vec3(x, y, z), 0.048f, 0.052f, 0.048f, rings = 6, segs = 10)
          }
        }
      }
      HairArchetype.BROWS_NATURAL, HairArchetype.BROWS_ARCHED, HairArchetype.BROWS_THICK -> {
        val thick = when (spec.archetype) {
          HairArchetype.BROWS_THICK -> 0.016f
          HairArchetype.BROWS_ARCHED -> 0.009f
          else -> 0.011f
        }
        val archLift = if (spec.archetype == HairArchetype.BROWS_ARCHED) 0.024f else 0.011f
        val browY = cy + r * 0.24f
        val browZ = frontZ * 0.94f
        for (side in listOf(-1f, 1f)) {
          addStrand(
            listOf(
              Vec3(side * 0.025f, browY, browZ) to thick * 1.15f,
              Vec3(side * 0.065f, browY + archLift, browZ * 0.94f) to thick,
              Vec3(side * 0.105f, browY - 0.004f, browZ * 0.80f) to thick * 0.55f
            ),
            segs = 10
          )
        }
      }
      HairArchetype.STUBBLE_BEARD -> {
        addStrand(
          listOf(
            Vec3(0f, cy - r * 0.86f, frontZ * 0.54f) to r * 0.52f,
            Vec3(0f, cy - r * 0.54f, frontZ * 0.56f) to r * 0.64f
          ),
          segs = 18
        )
      }
      HairArchetype.FULL_BEARD -> {
        addStrand(
          listOf(
            Vec3(0f, cy - r * 1.14f, frontZ * 0.62f) to r * 0.36f,
            Vec3(0f, cy - r * 0.86f, frontZ * 0.62f) to r * 0.58f,
            Vec3(0f, cy - r * 0.54f, frontZ * 0.56f) to r * 0.68f
          ),
          segs = 20
        )
        // Mustache bridge
        for (side in listOf(-1f, 1f)) {
          addStrand(
            listOf(
              Vec3(0f, cy - r * 0.38f, frontZ * 0.98f) to 0.020f,
              Vec3(side * 0.055f, cy - r * 0.42f, frontZ * 0.90f) to 0.018f
            ),
            segs = 10
          )
        }
      }
      HairArchetype.MUSTACHE -> {
        for (side in listOf(-1f, 1f)) {
          addStrand(
            listOf(
              Vec3(0f, cy - r * 0.36f, frontZ * 1.00f) to 0.018f,
              Vec3(side * 0.045f, cy - r * 0.39f, frontZ * 0.94f) to 0.020f,
              Vec3(side * 0.082f, cy - r * 0.44f, frontZ * 0.82f) to 0.008f
            ),
            segs = 10
          )
        }
      }
      HairArchetype.GOATEE -> {
        addStrand(
          listOf(
            Vec3(0f, cy - r * 0.98f, frontZ * 0.72f) to r * 0.24f,
            Vec3(0f, cy - r * 0.70f, frontZ * 0.84f) to r * 0.30f
          ),
          segs = 14
        )
        for (side in listOf(-1f, 1f)) {
          addStrand(
            listOf(
              Vec3(0f, cy - r * 0.37f, frontZ * 0.99f) to 0.016f,
              Vec3(side * 0.05f, cy - r * 0.42f, frontZ * 0.92f) to 0.014f
            ),
            segs = 10
          )
        }
      }
    }

    val mesh = mb.toMesh()
    mesh.unwrapUvs(UvUnwrapMethod.CYLINDRICAL)
    mesh.recalculateNormals()
    return mesh
  }

  fun buildHairObject(
    spec: HairAssetSpec,
    hairColor: Color? = null,
    roughness: Float = 0.44f,
    targetCharacter: SceneObject? = null,
    idGen: (String) -> String
  ): SceneObject {
    val fit = inferHeadFit(targetCharacter)
    val isPreview = targetCharacter == null
    val mesh = buildHairMesh(spec, fit, forStandalonePreview = isPreview)
    val col = hairColor ?: Color(spec.defaultColorHex)
    val mat = PbrMaterial(
      name = "${spec.name} Hair",
      baseColor = col,
      metallic = 0.05f,
      roughness = roughness.coerceIn(0.22f, 0.82f),
      specular = 0.56f,
      clearcoat = (1f - roughness).coerceIn(0.15f, 0.65f),
      doubleSided = true
    )
    return SceneObject(
      id = idGen("hair_${spec.id}"),
      name = spec.name,
      type = ObjectType.MESH,
      transform = Transform3D(),
      mesh = mesh,
      material = mat,
      parentId = targetCharacter?.id
    )
  }
}
