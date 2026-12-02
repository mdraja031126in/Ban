package com.example.model3d

import androidx.compose.ui.graphics.Color
import com.example.engine.ObjectType
import com.example.engine.PbrMaterial
import com.example.engine.SceneObject
import com.example.engine.Transform3D
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class ClothingCategory(val label: String) {
  ALL("All"),
  SHIRTS("Shirts & T-Shirts"),
  OUTERWEAR("Jackets, Suits & Uniforms"),
  TRADITIONAL("Traditional"),
  PANTS("Jeans & Trousers"),
  DRESSES("Dresses & Skirts"),
  FOOTWEAR("Shoes & Socks"),
  ACCESSORIES("Accessories")
}

enum class FabricMaterialPreset(
  val label: String,
  val metallic: Float,
  val roughness: Float,
  val textureType: TextureType
) {
  COTTON("Cotton Jersey", 0.0f, 0.78f, TextureType.FABRIC),
  DENIM("Woven Denim", 0.02f, 0.84f, TextureType.FABRIC),
  WOOL("Tailored Wool", 0.0f, 0.86f, TextureType.FABRIC),
  SILK("Satin Silk", 0.08f, 0.34f, TextureType.NONE),
  LEATHER("Full-Grain Leather", 0.08f, 0.36f, TextureType.VORONOI),
  UNIFORM_TWILL("Uniform Twill", 0.04f, 0.66f, TextureType.FABRIC)
}

enum class ClothingGarmentArchetype {
  TSHIRT,
  DRESS_SHIRT,
  HOODIE,
  SUIT_JACKET,
  LEATHER_JACKET,
  UNIFORM_TUNIC,
  TRADITIONAL_KURTA,
  TRADITIONAL_ROBE,
  JEANS,
  TROUSERS,
  PLEATED_SKIRT,
  EVENING_DRESS,
  CASUAL_DRESS,
  SNEAKERS,
  DRESS_SHOES,
  CREW_SOCKS,
  WAIST_BELT,
  BASEBALL_CAP
}

data class ClothingAssetSpec(
  val id: String,
  val name: String,
  val category: ClothingCategory,
  val archetype: ClothingGarmentArchetype,
  val description: String,
  val defaultFabric: FabricMaterialPreset,
  val defaultColorHex: Long,
  val tags: List<String> = emptyList()
)

data class ClothingColorSwatch(
  val name: String,
  val color: Color
)

data class CharacterFitMetrics(
  val heightScale: Float,
  val chestHalfW: Float,
  val waistHalfW: Float,
  val hipHalfW: Float,
  val yOffset: Float,
  val isHalfBody: Boolean
)

/**
 * Standalone & Character-Fitted 3D Clothing Library.
 * Generates multi-ring lofted garments with UVs, collars, sleeves, pleats, trousers,
 * footwear, and accessories that fit and attach cleanly onto humanoid meshes.
 */
object ClothingLibrary {

  fun getColorSwatches(): List<ClothingColorSwatch> = listOf(
    ClothingColorSwatch("Charcoal", Color(0xFF2B303A)),
    ClothingColorSwatch("Navy", Color(0xFF1E3A5F)),
    ClothingColorSwatch("Crisp White", Color(0xFFF2F4F7)),
    ClothingColorSwatch("Denim Indigo", Color(0xFF35517A)),
    ClothingColorSwatch("Crimson", Color(0xFFA62639)),
    ClothingColorSwatch("Olive", Color(0xFF4F5D3D)),
    ClothingColorSwatch("Camel", Color(0xFFC29A6A)),
    ClothingColorSwatch("Royal Gold", Color(0xFFD4A017)),
    ClothingColorSwatch("Burgundy", Color(0xFF6B2435)),
    ClothingColorSwatch("Cognac", Color(0xFF7D4829))
  )

  fun getCatalog(): List<ClothingAssetSpec> = listOf(
    ClothingAssetSpec(
      id = "cloth_tshirt",
      name = "Crewneck T-Shirt",
      category = ClothingCategory.SHIRTS,
      archetype = ClothingGarmentArchetype.TSHIRT,
      description = "Fitted short-sleeve cotton tee with sculpted collar trim & anatomical chest drape.",
      defaultFabric = FabricMaterialPreset.COTTON,
      defaultColorHex = 0xFF2B303A,
      tags = listOf("shirt", "tshirt", "tee", "casual", "top")
    ),
    ClothingAssetSpec(
      id = "cloth_dress_shirt",
      name = "Collared Dress Shirt",
      category = ClothingCategory.SHIRTS,
      archetype = ClothingGarmentArchetype.DRESS_SHIRT,
      description = "Tailored long-sleeve button shirt with folded spread collar & tapered cuffs.",
      defaultFabric = FabricMaterialPreset.COTTON,
      defaultColorHex = 0xFFF2F4F7,
      tags = listOf("shirt", "formal", "office", "collar")
    ),
    ClothingAssetSpec(
      id = "cloth_hoodie",
      name = "Pullover Hoodie",
      category = ClothingCategory.SHIRTS,
      archetype = ClothingGarmentArchetype.HOODIE,
      description = "Relaxed streetwear hoodie with sculpted rear hood cowl, front kangaroo pocket & sleeves.",
      defaultFabric = FabricMaterialPreset.COTTON,
      defaultColorHex = 0xFF3A4454,
      tags = listOf("hoodie", "sweatshirt", "streetwear", "modern")
    ),
    ClothingAssetSpec(
      id = "cloth_suit_jacket",
      name = "Tailored Suit Blazer",
      category = ClothingCategory.OUTERWEAR,
      archetype = ClothingGarmentArchetype.SUIT_JACKET,
      description = "Structured wool blazer with notched lapels, padded shoulders & tailored waist.",
      defaultFabric = FabricMaterialPreset.WOOL,
      defaultColorHex = 0xFF1F2733,
      tags = listOf("suit", "blazer", "jacket", "formal")
    ),
    ClothingAssetSpec(
      id = "cloth_leather_jacket",
      name = "Leather Biker Jacket",
      category = ClothingCategory.OUTERWEAR,
      archetype = ClothingGarmentArchetype.LEATHER_JACKET,
      description = "Fitted moto jacket with asymmetric collar lapels, cuffed sleeves & belt hem.",
      defaultFabric = FabricMaterialPreset.LEATHER,
      defaultColorHex = 0xFF262120,
      tags = listOf("jacket", "leather", "biker", "modern")
    ),
    ClothingAssetSpec(
      id = "cloth_uniform_tunic",
      name = "Officer Uniform Tunic",
      category = ClothingCategory.OUTERWEAR,
      archetype = ClothingGarmentArchetype.UNIFORM_TUNIC,
      description = "Service uniform coat with stand collar, shoulder epaulettes, chest pockets & waist sash.",
      defaultFabric = FabricMaterialPreset.UNIFORM_TWILL,
      defaultColorHex = 0xFF1E3A5F,
      tags = listOf("uniform", "pilot", "police", "service")
    ),
    ClothingAssetSpec(
      id = "cloth_kurta",
      name = "Traditional Kurta Tunic",
      category = ClothingCategory.TRADITIONAL,
      archetype = ClothingGarmentArchetype.TRADITIONAL_KURTA,
      description = "Knee-length traditional mandarin-collar kurta with long sleeves & flared side hem.",
      defaultFabric = FabricMaterialPreset.SILK,
      defaultColorHex = 0xFFC29A6A,
      tags = listOf("kurta", "traditional", "ethnic", "tunic")
    ),
    ClothingAssetSpec(
      id = "cloth_robe",
      name = "Ceremonial Draped Robe",
      category = ClothingCategory.TRADITIONAL,
      archetype = ClothingGarmentArchetype.TRADITIONAL_ROBE,
      description = "Full-length flowing traditional robe with wide bell sleeves & belted sash drape.",
      defaultFabric = FabricMaterialPreset.SILK,
      defaultColorHex = 0xFF6B2435,
      tags = listOf("robe", "kimono", "traditional", "cloak")
    ),
    ClothingAssetSpec(
      id = "cloth_jeans",
      name = "Slim Denim Jeans",
      category = ClothingCategory.PANTS,
      archetype = ClothingGarmentArchetype.JEANS,
      description = "Contoured waistband, dual articulated trouser legs & stitched ankle cuffs.",
      defaultFabric = FabricMaterialPreset.DENIM,
      defaultColorHex = 0xFF35517A,
      tags = listOf("jeans", "denim", "pants", "casual")
    ),
    ClothingAssetSpec(
      id = "cloth_trousers",
      name = "Formal Tailored Trousers",
      category = ClothingCategory.PANTS,
      archetype = ClothingGarmentArchetype.TROUSERS,
      description = "Straight-leg formal slacks with crisp front creases & tailored hip seat.",
      defaultFabric = FabricMaterialPreset.WOOL,
      defaultColorHex = 0xFF2B303A,
      tags = listOf("trousers", "slacks", "pants", "suit", "formal")
    ),
    ClothingAssetSpec(
      id = "cloth_pleated_skirt",
      name = "Pleated Midi Skirt",
      category = ClothingCategory.DRESSES,
      archetype = ClothingGarmentArchetype.PLEATED_SKIRT,
      description = "High-waisted A-line skirt with sculpted vertical radial pleats.",
      defaultFabric = FabricMaterialPreset.WOOL,
      defaultColorHex = 0xFF6B2435,
      tags = listOf("skirt", "pleated", "women", "modern")
    ),
    ClothingAssetSpec(
      id = "cloth_evening_dress",
      name = "Evening Gown Dress",
      category = ClothingCategory.DRESSES,
      archetype = ClothingGarmentArchetype.EVENING_DRESS,
      description = "Fitted sweetheart bodice flowing seamlessly into a floor-sweeping satin gown.",
      defaultFabric = FabricMaterialPreset.SILK,
      defaultColorHex = 0xFFA62639,
      tags = listOf("dress", "gown", "evening", "formal")
    ),
    ClothingAssetSpec(
      id = "cloth_casual_dress",
      name = "A-Line Casual Dress",
      category = ClothingCategory.DRESSES,
      archetype = ClothingGarmentArchetype.CASUAL_DRESS,
      description = "Sculpted sleeveless summer dress with cinched waist & flared knee hem.",
      defaultFabric = FabricMaterialPreset.COTTON,
      defaultColorHex = 0xFF35517A,
      tags = listOf("dress", "summer", "casual")
    ),
    ClothingAssetSpec(
      id = "cloth_sneakers",
      name = "Athletic High-Top Sneakers",
      category = ClothingCategory.FOOTWEAR,
      archetype = ClothingGarmentArchetype.SNEAKERS,
      description = "Pair of sculpted left/right sneakers with cushioned soles, toe caps & ankle collars.",
      defaultFabric = FabricMaterialPreset.LEATHER,
      defaultColorHex = 0xFFF2F4F7,
      tags = listOf("shoes", "sneakers", "footwear")
    ),
    ClothingAssetSpec(
      id = "cloth_dress_shoes",
      name = "Leather Oxford Dress Shoes",
      category = ClothingCategory.FOOTWEAR,
      archetype = ClothingGarmentArchetype.DRESS_SHOES,
      description = "Polished left/right formal shoes with tapered vamp & stacked heel.",
      defaultFabric = FabricMaterialPreset.LEATHER,
      defaultColorHex = 0xFF3A241A,
      tags = listOf("shoes", "oxford", "formal", "footwear")
    ),
    ClothingAssetSpec(
      id = "cloth_socks",
      name = "Ribbed Crew Socks",
      category = ClothingCategory.FOOTWEAR,
      archetype = ClothingGarmentArchetype.CREW_SOCKS,
      description = "Fitted pair of mid-calf crew socks hugging ankle & foot profile.",
      defaultFabric = FabricMaterialPreset.COTTON,
      defaultColorHex = 0xFFF2F4F7,
      tags = listOf("socks", "footwear", "sports")
    ),
    ClothingAssetSpec(
      id = "cloth_belt",
      name = "Leather Waist Belt",
      category = ClothingCategory.ACCESSORIES,
      archetype = ClothingGarmentArchetype.WAIST_BELT,
      description = "Contoured waist strap with metallic center buckle clasp.",
      defaultFabric = FabricMaterialPreset.LEATHER,
      defaultColorHex = 0xFF4B2E1E,
      tags = listOf("belt", "accessory", "leather")
    ),
    ClothingAssetSpec(
      id = "cloth_cap",
      name = "Baseball Cap",
      category = ClothingCategory.ACCESSORIES,
      archetype = ClothingGarmentArchetype.BASEBALL_CAP,
      description = "Sculpted 6-panel domed crown cap with curved front sun visor.",
      defaultFabric = FabricMaterialPreset.COTTON,
      defaultColorHex = 0xFF1E3A5F,
      tags = listOf("hat", "cap", "accessory", "headwear")
    )
  )

  fun inferCharacterFit(character: SceneObject?): CharacterFitMetrics {
    val mesh = character?.mesh
    if (mesh == null || mesh.vertices.isEmpty()) {
      return CharacterFitMetrics(
        heightScale = 1.0f,
        chestHalfW = 0.37f,
        waistHalfW = 0.28f,
        hipHalfW = 0.32f,
        yOffset = 0f,
        isHalfBody = false
      )
    }
    val (minB, maxB) = mesh.getBounds()
    val totalH = (maxB.y - minB.y).coerceAtLeast(0.4f)
    val isHalf = totalH < 1.65f && character.name.contains("Half-Body", ignoreCase = true)
    val expectedCanonicalH = if (isHalf) 1.48f else 2.25f
    val hScale = (totalH / expectedCanonicalH).coerceIn(0.60f, 1.55f)
    val spanX = (maxB.x - minB.x).coerceAtLeast(0.30f)
    // Character full X span includes both arms; torso half-width is ~36% of total arm-to-arm span
    val chestHalfW = (spanX * 0.36f).coerceIn(0.24f, 0.54f)
    val waistHalfW = chestHalfW * 0.76f
    val hipHalfW = chestHalfW * 0.86f
    return CharacterFitMetrics(
      heightScale = hScale,
      chestHalfW = chestHalfW,
      waistHalfW = waistHalfW,
      hipHalfW = hipHalfW,
      yOffset = if (isHalf) -0.80f else 0f,
      isHalfBody = isHalf
    )
  }

  fun buildGarmentMesh(
    spec: ClothingAssetSpec,
    fit: CharacterFitMetrics = CharacterFitMetrics(1f, 0.37f, 0.28f, 0.32f, 0f, false),
    forStandalonePreview: Boolean = false
  ): Mesh3D {
    val mb = ProceduralMeshBuilder()
    val hs = fit.heightScale
    val yOff = if (forStandalonePreview) {
      when (spec.category) {
        ClothingCategory.FOOTWEAR -> 0.0f
        ClothingCategory.ACCESSORIES -> if (spec.archetype == ClothingGarmentArchetype.BASEBALL_CAP) -1.95f else -0.82f
        ClothingCategory.PANTS -> 0.0f
        ClothingCategory.DRESSES -> if (spec.archetype == ClothingGarmentArchetype.PLEATED_SKIRT) -0.25f else 0.0f
        else -> -0.78f
      }
    } else fit.yOffset

    val cw = fit.chestHalfW + 0.025f
    val ww = fit.waistHalfW + 0.024f
    val hw = fit.hipHalfW + 0.028f

    fun ringEllip(y: Float, rx: Float, rz: Float, zCenter: Float = 0f, segs: Int = 24, xCenter: Float = 0f, pleatAmp: Float = 0f): List<Vec3> =
      (0 until segs).map { i ->
        val th = (2.0 * PI * i / segs).toFloat()
        val pleat = if (pleatAmp > 0f) pleatAmp * sin(th * 12f) else 0f
        Vec3(xCenter + (rx + pleat) * cos(th), (y + yOff) * hs, zCenter + (rz + pleat) * sin(th))
      }

    fun addSleevePair(yShoulder: Float, sleeveLen: Float, rTop: Float, rBot: Float) {
      val armX = cw + 0.075f
      for (side in listOf(-1f, 1f)) {
        val sx = side * armX
        val secs = listOf(
          ringEllip(yShoulder, rTop, rTop, 0f, 16, sx - side * 0.03f),
          ringEllip(yShoulder - sleeveLen * 0.45f, (rTop + rBot) * 0.5f, (rTop + rBot) * 0.5f, 0.01f, 16, sx + side * 0.01f),
          ringEllip(yShoulder - sleeveLen, rBot, rBot, 0.02f, 16, sx + side * 0.025f)
        )
        mb.addLoftedProfile(secs, closedLoops = true, capEnds = true)
      }
    }

    fun addLegTubes(yHip: Float, yAnkle: Float, rTop: Float, rKnee: Float, rBot: Float) {
      val legX = hw * 0.48f
      for (side in listOf(-1f, 1f)) {
        val lx = side * legX
        val yMid = (yHip + yAnkle) * 0.5f
        val secs = listOf(
          ringEllip(yAnkle, rBot, rBot * 1.05f, 0f, 18, lx),
          ringEllip(yMid, rKnee, rKnee * 1.04f, 0.01f, 18, lx),
          ringEllip(yHip - 0.14f, rTop, rTop * 1.06f, 0f, 18, lx),
          ringEllip(yHip, rTop * 1.04f, rTop * 1.08f, 0f, 18, lx)
        )
        mb.addLoftedProfile(secs, closedLoops = true, capEnds = true)
      }
    }

    when (spec.archetype) {
      ClothingGarmentArchetype.TSHIRT -> {
        mb.addLoftedProfile(
          listOf(
            ringEllip(0.86f, ww * 1.02f, 0.19f),
            ringEllip(1.14f, ww * 0.96f, 0.185f, 0.01f),
            ringEllip(1.40f, cw * 1.02f, 0.215f, 0.02f),
            ringEllip(1.62f, cw * 1.05f, 0.22f, 0.01f),
            ringEllip(1.70f, 0.115f, 0.11f, 0.01f)
          ),
          closedLoops = true, capEnds = true
        )
        addSleevePair(yShoulder = 1.57f, sleeveLen = 0.28f, rTop = 0.125f, rBot = 0.105f)
      }

      ClothingGarmentArchetype.DRESS_SHIRT -> {
        mb.addLoftedProfile(
          listOf(
            ringEllip(0.82f, ww * 0.98f, 0.185f),
            ringEllip(1.14f, ww * 0.94f, 0.18f, 0.01f),
            ringEllip(1.40f, cw * 1.01f, 0.215f, 0.02f),
            ringEllip(1.63f, cw * 1.04f, 0.22f, 0.01f),
            ringEllip(1.72f, 0.108f, 0.105f, 0.01f),
            ringEllip(1.79f, 0.115f, 0.110f, 0.015f)
          ),
          closedLoops = true, capEnds = true
        )
        addSleevePair(yShoulder = 1.56f, sleeveLen = 0.68f, rTop = 0.12f, rBot = 0.075f)
      }

      ClothingGarmentArchetype.HOODIE -> {
        mb.addLoftedProfile(
          listOf(
            ringEllip(0.84f, ww * 1.06f, 0.205f),
            ringEllip(1.14f, ww * 1.08f, 0.215f, 0.02f),
            ringEllip(1.42f, cw * 1.08f, 0.235f, 0.02f),
            ringEllip(1.64f, cw * 1.06f, 0.23f, 0.01f),
            ringEllip(1.73f, 0.135f, 0.135f, 0f)
          ),
          closedLoops = true, capEnds = true
        )
        // Sculpted hood cowl resting behind neck
        mb.addEllipsoid(Vec3(0f, (1.76f + yOff) * hs, -0.14f), 0.17f, 0.12f * hs, 0.14f, rings = 8, segs = 16)
        mb.addBox(Vec3(0f, (1.02f + yOff) * hs, 0.21f), ww * 1.15f, 0.20f * hs, 0.04f)
        addSleevePair(yShoulder = 1.56f, sleeveLen = 0.68f, rTop = 0.135f, rBot = 0.088f)
      }

      ClothingGarmentArchetype.SUIT_JACKET, ClothingGarmentArchetype.LEATHER_JACKET, ClothingGarmentArchetype.UNIFORM_TUNIC -> {
        val hemY = if (spec.archetype == ClothingGarmentArchetype.LEATHER_JACKET) 0.88f else 0.76f
        mb.addLoftedProfile(
          listOf(
            ringEllip(hemY, hw * 1.04f, 0.205f),
            ringEllip(1.12f, ww * 1.00f, 0.195f, 0.01f),
            ringEllip(1.40f, cw * 1.08f, 0.23f, 0.02f),
            ringEllip(1.64f, cw * 1.10f, 0.23f, 0.01f),
            ringEllip(1.75f, 0.118f, 0.112f, 0.01f)
          ),
          closedLoops = true, capEnds = true
        )
        // Notched lapels or uniform epaulettes
        for (side in listOf(-1f, 1f)) {
          mb.addBox(Vec3(side * 0.09f, (1.52f + yOff) * hs, 0.22f), 0.075f, 0.28f * hs, 0.025f, Vec3(0f, 0f, side * -12f))
          if (spec.archetype == ClothingGarmentArchetype.UNIFORM_TUNIC) {
            mb.addBox(Vec3(side * cw * 0.85f, (1.66f + yOff) * hs, 0.02f), 0.14f, 0.028f, 0.06f)
          }
        }
        addSleevePair(yShoulder = 1.57f, sleeveLen = 0.68f, rTop = 0.132f, rBot = 0.082f)
      }

      ClothingGarmentArchetype.TRADITIONAL_KURTA -> {
        mb.addLoftedProfile(
          listOf(
            ringEllip(0.56f, hw * 1.20f, 0.24f),
            ringEllip(0.84f, hw * 1.05f, 0.21f),
            ringEllip(1.14f, ww * 1.02f, 0.195f, 0.01f),
            ringEllip(1.42f, cw * 1.04f, 0.22f, 0.02f),
            ringEllip(1.64f, cw * 1.06f, 0.22f, 0.01f),
            ringEllip(1.76f, 0.105f, 0.105f, 0.01f)
          ),
          closedLoops = true, capEnds = true
        )
        addSleevePair(yShoulder = 1.56f, sleeveLen = 0.68f, rTop = 0.125f, rBot = 0.088f)
      }

      ClothingGarmentArchetype.TRADITIONAL_ROBE -> {
        mb.addLoftedProfile(
          listOf(
            ringEllip(0.14f, hw * 1.48f, 0.34f, pleatAmp = 0.018f),
            ringEllip(0.58f, hw * 1.24f, 0.26f),
            ringEllip(0.96f, ww * 1.08f, 0.22f),
            ringEllip(1.38f, cw * 1.08f, 0.23f, 0.02f),
            ringEllip(1.64f, cw * 1.08f, 0.23f, 0.01f),
            ringEllip(1.74f, 0.125f, 0.120f, 0.01f)
          ),
          closedLoops = true, capEnds = true
        )
        addSleevePair(yShoulder = 1.55f, sleeveLen = 0.64f, rTop = 0.155f, rBot = 0.18f)
      }

      ClothingGarmentArchetype.JEANS, ClothingGarmentArchetype.TROUSERS -> {
        val isJeans = spec.archetype == ClothingGarmentArchetype.JEANS
        // Pelvis/waistband shell
        mb.addLoftedProfile(
          listOf(
            ringEllip(0.76f, hw * 1.02f, 0.19f),
            ringEllip(0.92f, hw * 0.98f, 0.185f),
            ringEllip(1.04f, ww * 0.98f, 0.175f)
          ),
          closedLoops = true, capEnds = true
        )
        addLegTubes(
          yHip = 0.86f,
          yAnkle = 0.12f,
          rTop = if (isJeans) 0.142f else 0.155f,
          rKnee = if (isJeans) 0.106f else 0.122f,
          rBot = if (isJeans) 0.092f else 0.112f
        )
      }

      ClothingGarmentArchetype.PLEATED_SKIRT -> {
        mb.addLoftedProfile(
          listOf(
            ringEllip(0.42f, hw * 1.45f, 0.34f, pleatAmp = 0.024f),
            ringEllip(0.68f, hw * 1.22f, 0.26f, pleatAmp = 0.015f),
            ringEllip(0.94f, hw * 0.98f, 0.19f),
            ringEllip(1.06f, ww * 0.96f, 0.17f)
          ),
          closedLoops = true, capEnds = true
        )
      }

      ClothingGarmentArchetype.EVENING_DRESS -> {
        mb.addLoftedProfile(
          listOf(
            ringEllip(0.08f, hw * 1.65f, 0.42f, pleatAmp = 0.025f),
            ringEllip(0.48f, hw * 1.28f, 0.30f, pleatAmp = 0.014f),
            ringEllip(0.86f, hw * 1.02f, 0.20f),
            ringEllip(1.12f, ww * 0.92f, 0.165f, 0.01f),
            ringEllip(1.38f, cw * 0.98f, 0.205f, 0.03f),
            ringEllip(1.54f, cw * 0.92f, 0.18f, 0.01f)
          ),
          closedLoops = true, capEnds = true
        )
      }

      ClothingGarmentArchetype.CASUAL_DRESS -> {
        mb.addLoftedProfile(
          listOf(
            ringEllip(0.48f, hw * 1.38f, 0.30f, pleatAmp = 0.014f),
            ringEllip(0.86f, hw * 1.02f, 0.20f),
            ringEllip(1.12f, ww * 0.94f, 0.17f, 0.01f),
            ringEllip(1.38f, cw * 0.98f, 0.205f, 0.03f),
            ringEllip(1.56f, cw * 0.96f, 0.185f, 0.01f)
          ),
          closedLoops = true, capEnds = true
        )
      }

      ClothingGarmentArchetype.SNEAKERS, ClothingGarmentArchetype.DRESS_SHOES -> {
        val legX = hw * 0.48f
        val topH = if (spec.archetype == ClothingGarmentArchetype.SNEAKERS) 0.18f else 0.13f
        for (side in listOf(-1f, 1f)) {
          val lx = side * legX
          mb.addLoftedProfile(
            listOf(
              ringEllip(0.005f, 0.098f, 0.165f, 0.06f, 18, lx),
              ringEllip(0.055f, 0.095f, 0.155f, 0.055f, 18, lx),
              ringEllip(topH, 0.082f, 0.098f, 0.01f, 16, lx)
            ),
            closedLoops = true, capEnds = true
          )
        }
      }

      ClothingGarmentArchetype.CREW_SOCKS -> {
        val legX = hw * 0.48f
        for (side in listOf(-1f, 1f)) {
          val lx = side * legX
          mb.addLoftedProfile(
            listOf(
              ringEllip(0.02f, 0.088f, 0.145f, 0.05f, 16, lx),
              ringEllip(0.11f, 0.078f, 0.088f, 0.01f, 16, lx),
              ringEllip(0.30f, 0.094f, 0.094f, -0.005f, 16, lx)
            ),
            closedLoops = true, capEnds = true
          )
        }
      }

      ClothingGarmentArchetype.WAIST_BELT -> {
        mb.addLoftedProfile(
          listOf(
            ringEllip(0.95f, ww * 1.04f, 0.185f, 0.005f, 24),
            ringEllip(1.03f, ww * 1.04f, 0.185f, 0.005f, 24)
          ),
          closedLoops = true, capEnds = true
        )
        mb.addBox(Vec3(0f, (0.99f + yOff) * hs, 0.20f), 0.11f, 0.09f * hs, 0.028f)
      }

      ClothingGarmentArchetype.BASEBALL_CAP -> {
        val headY = 2.09f + yOff
        mb.addDome(Vec3(0f, headY * hs, -0.01f), 0.215f, 0.145f * hs, rings = 8, segs = 22)
        // Curved front brim visor
        mb.addBox(Vec3(0f, (headY - 0.01f) * hs, 0.23f), 0.25f, 0.018f, 0.19f, Vec3(10f, 0f, 0f))
      }
    }

    val mesh = mb.toMesh()
    mesh.unwrapUvs(UvUnwrapMethod.CYLINDRICAL)
    mesh.recalculateNormals()
    return mesh
  }

  fun buildClothingObject(
    spec: ClothingAssetSpec,
    customColor: Color? = null,
    fabric: FabricMaterialPreset = spec.defaultFabric,
    targetCharacter: SceneObject? = null,
    idGen: (String) -> String
  ): SceneObject {
    val fit = inferCharacterFit(targetCharacter)
    val isPreview = targetCharacter == null
    val mesh = buildGarmentMesh(spec, fit, forStandalonePreview = isPreview)
    val col = customColor ?: Color(spec.defaultColorHex)
    val mat = PbrMaterial(
      name = "${spec.name} (${fabric.label})",
      baseColor = col,
      metallic = fabric.metallic,
      roughness = fabric.roughness,
      specular = if (fabric == FabricMaterialPreset.SILK || fabric == FabricMaterialPreset.LEATHER) 0.58f else 0.25f,
      textureType = fabric.textureType,
      textureScale = 10f,
      doubleSided = true
    )
    val baseTransform = if (targetCharacter != null) {
      Transform3D(
        position = Vec3.ZERO,
        rotation = Vec3.ZERO,
        scale = Vec3.ONE
      )
    } else {
      Transform3D()
    }
    return SceneObject(
      id = idGen("cloth_${spec.id}"),
      name = spec.name,
      type = ObjectType.MESH,
      transform = baseTransform,
      mesh = mesh,
      material = mat,
      parentId = targetCharacter?.id
    )
  }
}
