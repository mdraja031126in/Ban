package com.example.model3d

import androidx.compose.ui.graphics.Color
import com.example.behavior.BehaviorRole
import com.example.engine.ObjectType
import com.example.engine.PbrMaterial
import com.example.engine.SceneObject
import com.example.engine.Transform3D
import com.example.expansion.MassiveExpansionStudio
import com.example.expansion.SpawnedExpansionAssembly
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class RealisticObjectCategory(val label: String) {
  ALL("All"),
  PHONES_TABLETS("Phones & Tablets"),
  COMPUTERS("Computers & Laptops"),
  WATCHES_GLASSES("Watches & Glasses"),
  FURNITURE("Furniture & Home"),
  VEHICLES("Vehicles"),
  TOOLS_EVERYDAY("Tools & Everyday")
}

data class RealisticObjectSpec(
  val id: String,
  val name: String,
  val category: RealisticObjectCategory,
  val description: String,
  val materialSummary: String,
  val hasBehavior: Boolean = false,
  val expansionAssetId: String? = null,
  val tags: List<String> = emptyList()
)

/**
 * Curated Library of Realistic Everyday Objects: Smartphones, Tablets, Computers, Laptops,
 * Watches, Eyewear, Furniture, Vehicles, and Hand/Power Tools.
 * Every asset generates real multi-part UV-unwrapped 3D meshes with PBR materials (zero placeholders).
 */
object RealisticObjectLibrary {

  fun getCatalog(): List<RealisticObjectSpec> = listOf(
    // Phones & Tablets
    RealisticObjectSpec("obj_smartphone", "Pro Titanium Smartphone", RealisticObjectCategory.PHONES_TABLETS, "Chamfered titanium frame, OLED front glass, camera island & triple lenses.", "Titanium & OLED", expansionAssetId = "elec_smartphone", tags = listOf("phone", "smartphone", "mobile", "iphone", "android")),
    RealisticObjectSpec("obj_pro_tablet", "Pro Tablet & Stylus Pen", RealisticObjectCategory.PHONES_TABLETS, "Ultra-thin aluminum slate tablet with wide OLED display & docked stylus pen.", "Aluminum & Glass", tags = listOf("tablet", "ipad", "stylus", "drawing")),

    // Computers & Laptops
    RealisticObjectSpec("obj_laptop", "Pro Creator Laptop", RealisticObjectCategory.COMPUTERS, "CNC unibody keyboard deck, trackpad & hinged OLED display lid.", "Anodized Aluminum", hasBehavior = true, expansionAssetId = "elec_laptop", tags = listOf("laptop", "macbook", "computer", "pc")),
    RealisticObjectSpec("obj_desktop_pc", "Desktop Workstation + Ultrawide", RealisticObjectCategory.COMPUTERS, "ATX glass-side PC tower, curved ultrawide monitor, keyboard & wireless mouse.", "Steel, Glass & RGB", tags = listOf("computer", "desktop", "monitor", "keyboard", "mouse", "pc")),
    RealisticObjectSpec("obj_oled_tv", "85-inch 8K Smart TV & Soundbar", RealisticObjectCategory.COMPUTERS, "Ultra-thin display panel, stand pedestal & front soundbar array.", "Obsidian OLED", expansionAssetId = "elec_oled_tv", tags = listOf("tv", "television", "display", "screen")),

    // Watches & Glasses
    RealisticObjectSpec("obj_chronograph_watch", "Chronograph Wristwatch", RealisticObjectCategory.WATCHES_GLASSES, "Brushed steel bezel case, domed glass dial, hands, crown & segmented strap.", "Steel & Sapphire", tags = listOf("watch", "wrist", "timepiece", "chronograph")),
    RealisticObjectSpec("obj_aviator_glasses", "Aviator Sunglasses", RealisticObjectCategory.WATCHES_GLASSES, "Gold metal brow bridge, twin teardrop tinted lenses & temple arms.", "Gold & Tinted Glass", tags = listOf("glasses", "sunglasses", "aviator", "eyewear")),
    RealisticObjectSpec("obj_optical_glasses", "Classic Eyeglasses", RealisticObjectCategory.WATCHES_GLASSES, "Acetate browline frame, clear refractive glass lenses & hinged temples.", "Acetate & Glass", tags = listOf("glasses", "eyeglasses", "spectacles", "eyewear")),

    // Furniture & Household
    RealisticObjectSpec("obj_lounge_chair", "Modern Lounge Armchair", RealisticObjectCategory.FURNITURE, "Curved shell backrest, plush seat cushion & 4 tapered oak legs.", "Boucle & Oak", expansionAssetId = "furn_lounge_chair", tags = listOf("chair", "armchair", "furniture")),
    RealisticObjectSpec("obj_modern_sofa", "Modern 3-Seat Sofa", RealisticObjectCategory.FURNITURE, "Upholstered frame, 3 deep seat cushions, tufted back cushions & armrests.", "Woven Linen & Oak", tags = listOf("sofa", "couch", "furniture", "living room")),
    RealisticObjectSpec("obj_dining_table", "Walnut Dining Table", RealisticObjectCategory.FURNITURE, "Lathed central pedestal base with solid beveled walnut tabletop.", "Walnut Satin Wood", expansionAssetId = "furn_dining_table", tags = listOf("table", "desk", "dining", "furniture")),
    RealisticObjectSpec("obj_floor_lamp", "Studio Tripod Floor Lamp", RealisticObjectCategory.FURNITURE, "Weighted brass base, slender stem, fabric shade & warm glowing bulb.", "Brass & Linen", expansionAssetId = "furn_floor_lamp", tags = listOf("lamp", "light", "interior", "furniture")),
    RealisticObjectSpec("obj_smart_fridge", "Double-Door Smart Fridge", RealisticObjectCategory.FURNITURE, "Stainless steel fridge with dual hinged interactive doors & shelves.", "Stainless Steel", hasBehavior = true, expansionAssetId = "elec_smart_fridge", tags = listOf("fridge", "kitchen", "appliance")),
    RealisticObjectSpec("obj_coffee_mug", "Ceramic Espresso Mug", RealisticObjectCategory.FURNITURE, "Lathed stoneware coffee mug with curved loop handle & dark espresso fill.", "Glazed Ceramic", tags = listOf("mug", "cup", "coffee", "kitchen", "everyday")),

    // Vehicles
    RealisticObjectSpec("obj_hypercar", "V12 Carbon Hypercar", RealisticObjectCategory.VEHICLES, "Sculpted aerodynamic coupe with cabin glazing & rolling alloy wheels.", "Clearcoat & Carbon", hasBehavior = true, expansionAssetId = "veh_hypercar", tags = listOf("car", "supercar", "vehicle")),
    RealisticObjectSpec("obj_sedan", "Executive Fastback Sedan", RealisticObjectCategory.VEHICLES, "4-door fastback sedan with hinged doors & steerable rolling wheels.", "Midnight Metallic", hasBehavior = true, expansionAssetId = "veh_sedan", tags = listOf("car", "sedan", "vehicle")),
    RealisticObjectSpec("obj_suv", "All-Terrain 4x4 SUV", RealisticObjectCategory.VEHICLES, "Lifted 4x4 SUV with roof rails, rear spare tire & off-road wheels.", "Forest Metallic", hasBehavior = true, expansionAssetId = "veh_suv", tags = listOf("suv", "car", "4x4", "vehicle")),
    RealisticObjectSpec("obj_motorcycle", "Sport Superbike", RealisticObjectCategory.VEHICLES, "Aero fairing, sculpted tank, twin front forks & spoked wheels.", "Racing Red", hasBehavior = true, expansionAssetId = "veh_motorcycle", tags = listOf("motorcycle", "bike", "vehicle")),

    // Tools & Everyday Objects
    RealisticObjectSpec("obj_wrench", "Chrome Open-End Wrench", RealisticObjectCategory.TOOLS_EVERYDAY, "Drop-forged mechanic spanner with angled U-jaw heads & contoured shank.", "Chrome Vanadium", tags = listOf("wrench", "spanner", "tool", "mechanic")),
    RealisticObjectSpec("obj_claw_hammer", "Steel Claw Hammer", RealisticObjectCategory.TOOLS_EVERYDAY, "Ergonomic grip handle, forged striking face & curved nail-puller claw.", "Forged Steel & Grip", tags = listOf("hammer", "tool", "carpentry")),
    RealisticObjectSpec("obj_power_drill", "Cordless Power Drill", RealisticObjectCategory.TOOLS_EVERYDAY, "Pistol-grip driver housing, battery pack, rotating chuck & drill bit.", "Polymer & Steel", tags = listOf("drill", "power tool", "tool")),
    RealisticObjectSpec("obj_headphones", "Over-Ear Studio Headphones", RealisticObjectCategory.TOOLS_EVERYDAY, "Padded spring headband, articulated yokes & plush acoustic earcups.", "Matte Leather & Alloy", tags = listOf("headphones", "audio", "everyday", "music")),
    RealisticObjectSpec("obj_acoustic_guitar", "Acoustic Dreadnought Guitar", RealisticObjectCategory.TOOLS_EVERYDAY, "Hourglass spruce/mahogany soundbox, soundhole, fretted neck & headstock.", "Spruce & Mahogany", tags = listOf("guitar", "instrument", "music", "everyday")),
    RealisticObjectSpec("obj_drone", "4K Camera Quadcopter", RealisticObjectCategory.TOOLS_EVERYDAY, "Carbon quadcopter body, gimbal camera & 4 spinning propellers.", "Carbon Matte", hasBehavior = true, expansionAssetId = "elec_camera_drone", tags = listOf("drone", "camera", "quadcopter"))
  )

  fun spawnRealisticObjectAssembly(
    spec: RealisticObjectSpec,
    idGen: (String) -> String
  ): SpawnedExpansionAssembly {
    if (spec.expansionAssetId != null) {
      return MassiveExpansionStudio.spawnExpansionAssembly(spec.expansionAssetId, idGen)
    }
    return when (spec.id) {
      "obj_pro_tablet" -> buildProTablet(idGen)
      "obj_desktop_pc" -> buildDesktopWorkstation(idGen)
      "obj_chronograph_watch" -> buildChronographWatch(idGen)
      "obj_aviator_glasses" -> buildGlasses(isSunglasses = true, idGen = idGen)
      "obj_optical_glasses" -> buildGlasses(isSunglasses = false, idGen = idGen)
      "obj_modern_sofa" -> buildModernSofa(idGen)
      "obj_coffee_mug" -> buildCoffeeMug(idGen)
      "obj_wrench" -> buildWrench(idGen)
      "obj_claw_hammer" -> buildClawHammer(idGen)
      "obj_power_drill" -> buildPowerDrill(idGen)
      "obj_headphones" -> buildHeadphones(idGen)
      "obj_acoustic_guitar" -> buildAcousticGuitar(idGen)
      else -> buildCoffeeMug(idGen)
    }
  }

  private fun singleRoot(
    idGen: (String) -> String,
    prefix: String,
    name: String,
    mesh: Mesh3D,
    material: PbrMaterial
  ): SpawnedExpansionAssembly {
    val root = SceneObject(idGen(prefix), name, ObjectType.MESH, mesh = mesh, material = material)
    return SpawnedExpansionAssembly(listOf(root), root)
  }

  private fun buildProTablet(idGen: (String) -> String): SpawnedExpansionAssembly {
    val body = ProceduralMeshBuilder().apply {
      addBox(Vec3(0f, 0.24f, 0f), 0.56f, 0.40f, 0.016f, Vec3(-12f, 0f, 0f)) // chassis
      addBox(Vec3(0.30f, 0.24f, 0.01f), 0.016f, 0.28f, 0.016f, Vec3(-12f, 0f, 0f)) // magnetic stylus
    }.toMesh()
    val screen = ProceduralMeshBuilder().apply {
      addBox(Vec3(0f, 0.24f, 0.010f), 0.52f, 0.36f, 0.004f, Vec3(-12f, 0f, 0f))
    }.toMesh()
    val root = SceneObject(
      idGen("tablet_body"), "Pro Tablet Chassis", ObjectType.MESH,
      mesh = body,
      material = PbrMaterial("Anodized Slate", Color(0xFF78909C), metallic = 0.84f, roughness = 0.24f)
    )
    val glass = SceneObject(
      idGen("tablet_screen"), "Tablet OLED Display", ObjectType.MESH,
      mesh = screen,
      material = PbrMaterial("OLED Screen", Color(0xFF1A2230), metallic = 0.25f, roughness = 0.08f, emissionColor = Color(0xFF29B6F6), emissionStrength = 0.45f),
      parentId = root.id
    )
    return SpawnedExpansionAssembly(listOf(root, glass), root)
  }

  private fun buildDesktopWorkstation(idGen: (String) -> String): SpawnedExpansionAssembly {
    val monitorMesh = ProceduralMeshBuilder().apply {
      addBox(Vec3(0f, 0.02f, 0f), 0.42f, 0.025f, 0.24f) // V stand base
      addBox(Vec3(0f, 0.26f, -0.08f), 0.08f, 0.44f, 0.06f) // stand neck
      addBox(Vec3(0f, 0.52f, 0f), 1.18f, 0.54f, 0.045f) // ultrawide bezel
      addBox(Vec3(-0.92f, 0.34f, -0.04f), 0.32f, 0.68f, 0.62f) // ATX tower case
      addBox(Vec3(0f, 0.022f, 0.32f), 0.52f, 0.024f, 0.19f) // mechanical keyboard
      addEllipsoid(Vec3(0.42f, 0.025f, 0.32f), 0.048f, 0.026f, 0.082f, rings = 6, segs = 14) // wireless mouse
    }.toMesh()
    val screenMesh = ProceduralMeshBuilder().apply {
      addBox(Vec3(0f, 0.52f, 0.026f), 1.13f, 0.49f, 0.008f)
    }.toMesh()
    val root = SceneObject(
      idGen("pc_rig"), "Desktop Workstation Rig", ObjectType.MESH,
      mesh = monitorMesh,
      material = PbrMaterial("Matte Graphite Steel", Color(0xFF2B313B), metallic = 0.65f, roughness = 0.32f)
    )
    val screen = SceneObject(
      idGen("pc_screen"), "Ultrawide Monitor Panel", ObjectType.MESH,
      mesh = screenMesh,
      material = PbrMaterial("Display Panel", Color(0xFF17202A), metallic = 0.2f, roughness = 0.1f, emissionColor = Color(0xFF4FC3F7), emissionStrength = 0.5f),
      parentId = root.id
    )
    return SpawnedExpansionAssembly(listOf(root, screen), root)
  }

  private fun buildChronographWatch(idGen: (String) -> String): SpawnedExpansionAssembly {
    val caseMesh = ProceduralMeshBuilder().apply {
      addCylinderY(Vec3(0f, 0.14f, 0f), 0.16f, 0.16f, 0.055f, 28) // watch case
      addCylinderY(Vec3(0f, 0.172f, 0f), 0.145f, 0.155f, 0.015f, 28) // bezel
      addCylinderX(Vec3(0.18f, 0.14f, 0f), 0.024f, 0.036f, 12) // winding crown
      addBox(Vec3(0f, 0.14f, -0.26f), 0.14f, 0.024f, 0.24f, Vec3(-22f, 0f, 0f)) // top strap
      addBox(Vec3(0f, 0.14f, 0.26f), 0.14f, 0.024f, 0.24f, Vec3(22f, 0f, 0f)) // bottom strap
      // Watch hands
      addBox(Vec3(0f, 0.182f, 0.035f), 0.010f, 0.006f, 0.08f)
      addBox(Vec3(0.03f, 0.184f, 0f), 0.065f, 0.006f, 0.010f)
    }.toMesh()
    val crystalMesh = ProceduralMeshBuilder().apply {
      addCylinderY(Vec3(0f, 0.186f, 0f), 0.138f, 0.140f, 0.010f, 28)
    }.toMesh()
    val root = SceneObject(
      idGen("watch_case"), "Chronograph Watch Case", ObjectType.MESH,
      mesh = caseMesh,
      material = PbrMaterial("Brushed Steel", Color(0xFFB0BEC5), metallic = 0.90f, roughness = 0.22f)
    )
    val glass = SceneObject(
      idGen("watch_crystal"), "Sapphire Watch Glass", ObjectType.MESH,
      mesh = crystalMesh,
      material = PbrMaterial("Sapphire Glass", Color(0xFFCFD8DC), metallic = 0.05f, roughness = 0.05f, alpha = 0.42f, shaderType = ShaderType.GLASS, ior = 1.76f),
      parentId = root.id
    )
    return SpawnedExpansionAssembly(listOf(root, glass), root)
  }

  private fun buildGlasses(isSunglasses: Boolean, idGen: (String) -> String): SpawnedExpansionAssembly {
    val frameMesh = ProceduralMeshBuilder().apply {
      // Twin lens rims + bridge + temple arms
      for (side in listOf(-1f, 1f)) {
        addTorusZ(Vec3(side * 0.13f, 0.10f, 0.12f), 0.095f, 0.011f, 22, 8)
        addBox(Vec3(side * 0.225f, 0.12f, -0.06f), 0.012f, 0.016f, 0.36f)
        addBox(Vec3(side * 0.225f, 0.09f, -0.24f), 0.012f, 0.05f, 0.03f, Vec3(35f, 0f, 0f))
      }
      addBox(Vec3(0f, 0.14f, 0.12f), 0.08f, 0.014f, 0.014f)
    }.toMesh()
    val lensMesh = ProceduralMeshBuilder().apply {
      for (side in listOf(-1f, 1f)) {
        addCylinderZ(Vec3(side * 0.13f, 0.10f, 0.12f), 0.086f, 0.086f, 0.008f, 20)
      }
    }.toMesh()
    val frameMat = if (isSunglasses) {
      PbrMaterial("Aviator Gold", Color(0xFFD4AF37), metallic = 0.92f, roughness = 0.18f)
    } else {
      PbrMaterial("Tortoise Acetate", Color(0xFF3E2723), metallic = 0.12f, roughness = 0.28f)
    }
    val lensMat = if (isSunglasses) {
      PbrMaterial("Tinted Shade Glass", Color(0xFF212121), metallic = 0.1f, roughness = 0.06f, alpha = 0.72f, shaderType = ShaderType.GLASS)
    } else {
      PbrMaterial("Optical Lens", Color(0xFFE0F7FA), metallic = 0.05f, roughness = 0.04f, alpha = 0.35f, shaderType = ShaderType.GLASS, ior = 1.52f)
    }
    val root = SceneObject(idGen("glasses_frame"), if (isSunglasses) "Aviator Sunglasses" else "Optical Eyeglasses", ObjectType.MESH, mesh = frameMesh, material = frameMat)
    val lenses = SceneObject(idGen("glasses_lens"), "Glasses Lenses", ObjectType.MESH, mesh = lensMesh, material = lensMat, parentId = root.id)
    return SpawnedExpansionAssembly(listOf(root, lenses), root)
  }

  private fun buildModernSofa(idGen: (String) -> String): SpawnedExpansionAssembly {
    val mb = ProceduralMeshBuilder().apply {
      addBox(Vec3(0f, 0.24f, 0f), 2.30f, 0.20f, 0.90f) // base plinth
      for (cx in listOf(-0.68f, 0f, 0.68f)) {
        addBox(Vec3(cx, 0.40f, 0.04f), 0.66f, 0.16f, 0.78f) // 3 seat cushions
        addBox(Vec3(cx, 0.72f, -0.32f), 0.66f, 0.48f, 0.20f, Vec3(-8f, 0f, 0f)) // 3 back cushions
      }
      for (sx in listOf(-1.08f, 1.08f)) {
        addBox(Vec3(sx, 0.48f, 0f), 0.18f, 0.44f, 0.90f) // armrests
      }
      for (lx in listOf(-1.02f, 1.02f)) for (lz in listOf(-0.36f, 0.36f)) {
        addCylinderY(Vec3(lx, 0.07f, lz), 0.032f, 0.022f, 0.14f, 10)
      }
    }
    return singleRoot(idGen, "sofa", "Modern 3-Seat Sofa", mb.toMesh(), PbrMaterial("Warm Linen Fabric", Color(0xFFBDB5A8), roughness = 0.80f, textureType = TextureType.FABRIC, textureScale = 10f))
  }

  private fun buildCoffeeMug(idGen: (String) -> String): SpawnedExpansionAssembly {
    val mb = ProceduralMeshBuilder().apply {
      addLatheY(listOf(0.082f to 0f, 0.092f to 0.02f, 0.095f to 0.14f, 0.096f to 0.21f, 0.088f to 0.21f, 0.084f to 0.04f), segments = 28)
      addTorusZ(Vec3(0.115f, 0.115f, 0f), 0.056f, 0.015f, 18, 8)
    }
    return singleRoot(idGen, "mug", "Ceramic Coffee Mug", mb.toMesh(), PbrMaterial("Stoneware Glaze", Color(0xFFF3EFEA), metallic = 0.05f, roughness = 0.22f, specular = 0.72f))
  }

  private fun buildWrench(idGen: (String) -> String): SpawnedExpansionAssembly {
    val mb = ProceduralMeshBuilder().apply {
      addBox(Vec3(0f, 0.03f, 0f), 0.62f, 0.024f, 0.065f) // shank
      for (side in listOf(-1f, 1f)) {
        addBox(Vec3(side * 0.34f, 0.03f, 0.052f), 0.14f, 0.028f, 0.045f, Vec3(0f, side * 15f, 0f))
        addBox(Vec3(side * 0.34f, 0.03f, -0.052f), 0.14f, 0.028f, 0.045f, Vec3(0f, -side * 15f, 0f))
      }
    }
    return singleRoot(idGen, "wrench", "Chrome Open-End Wrench", mb.toMesh(), PbrMaterial("Forged Chrome Steel", Color(0xFFCFD8DC), metallic = 0.94f, roughness = 0.18f))
  }

  private fun buildClawHammer(idGen: (String) -> String): SpawnedExpansionAssembly {
    val mb = ProceduralMeshBuilder().apply {
      addCylinderY(Vec3(0f, 0.28f, 0f), 0.028f, 0.036f, 0.56f, 14) // handle
      addBox(Vec3(0f, 0.56f, 0.02f), 0.075f, 0.075f, 0.18f) // head neck
      addCylinderZ(Vec3(0f, 0.56f, 0.12f), 0.038f, 0.036f, 0.09f, 16) // striking face
      addBox(Vec3(-0.022f, 0.54f, -0.10f), 0.022f, 0.036f, 0.12f, Vec3(-22f, 0f, 0f)) // claw fork L
      addBox(Vec3(0.022f, 0.54f, -0.10f), 0.022f, 0.036f, 0.12f, Vec3(-22f, 0f, 0f)) // claw fork R
    }
    return singleRoot(idGen, "hammer", "Steel Claw Hammer", mb.toMesh(), PbrMaterial("Brushed Steel & Ash", Color(0xFF90A4AE), metallic = 0.72f, roughness = 0.30f))
  }

  private fun buildPowerDrill(idGen: (String) -> String): SpawnedExpansionAssembly {
    val mb = ProceduralMeshBuilder().apply {
      addBox(Vec3(0f, 0.05f, 0f), 0.12f, 0.08f, 0.18f) // battery foot
      addBox(Vec3(0f, 0.19f, -0.02f), 0.068f, 0.24f, 0.085f, Vec3(-14f, 0f, 0f)) // grip
      addCylinderZ(Vec3(0f, 0.32f, 0.02f), 0.062f, 0.066f, 0.28f, 18) // motor body
      addCylinderZ(Vec3(0f, 0.32f, 0.20f), 0.042f, 0.052f, 0.09f, 16) // chuck
      addCylinderZ(Vec3(0f, 0.32f, 0.32f), 0.009f, 0.009f, 0.16f, 10) // drill bit
    }
    return singleRoot(idGen, "drill", "Cordless Power Drill", mb.toMesh(), PbrMaterial("Industrial Polymer & Steel", Color(0xFF00897B), metallic = 0.35f, roughness = 0.36f))
  }

  private fun buildHeadphones(idGen: (String) -> String): SpawnedExpansionAssembly {
    val mb = ProceduralMeshBuilder().apply {
      // Curved headband arc + twin plush earcups
      for (i in 0..10) {
        val th = (-0.5f * PI + PI * i / 10.0).toFloat()
        val x = 0.17f * sin(th)
        val y = 0.26f + 0.17f * cos(th)
        addBox(Vec3(x, y, 0f), 0.036f, 0.055f, 0.052f, Vec3(0f, 0f, -th * 180f / PI.toFloat()))
      }
      for (side in listOf(-1f, 1f)) {
        addCylinderX(Vec3(side * 0.18f, 0.16f, 0f), 0.095f, 0.075f, 22)
        addEllipsoid(Vec3(side * 0.145f, 0.16f, 0f), 0.035f, 0.092f, 0.092f, rings = 8, segs = 18)
      }
    }
    return singleRoot(idGen, "headphones", "Studio Over-Ear Headphones", mb.toMesh(), PbrMaterial("Matte Charcoal & Alloy", Color(0xFF263238), metallic = 0.45f, roughness = 0.32f))
  }

  private fun buildAcousticGuitar(idGen: (String) -> String): SpawnedExpansionAssembly {
    val mb = ProceduralMeshBuilder().apply {
      addEllipsoid(Vec3(0f, 0.24f, 0f), 0.28f, 0.22f, 0.085f, rings = 10, segs = 22) // lower bout
      addEllipsoid(Vec3(0f, 0.50f, 0f), 0.21f, 0.18f, 0.082f, rings = 10, segs = 22) // upper bout
      addCylinderZ(Vec3(0f, 0.44f, 0.072f), 0.075f, 0.075f, 0.02f, 20) // soundhole rosette
      addBox(Vec3(0f, 0.22f, 0.088f), 0.20f, 0.04f, 0.02f) // bridge
      addBox(Vec3(0f, 0.94f, 0.02f), 0.068f, 0.62f, 0.032f) // fretted neck
      addBox(Vec3(0f, 1.32f, 0.01f), 0.105f, 0.18f, 0.024f, Vec3(-10f, 0f, 0f)) // headstock
    }
    return singleRoot(idGen, "guitar", "Acoustic Dreadnought Guitar", mb.toMesh(), PbrMaterial("Sitka Spruce & Mahogany", Color(0xFFB87333), metallic = 0.08f, roughness = 0.28f, clearcoat = 0.65f))
  }
}
