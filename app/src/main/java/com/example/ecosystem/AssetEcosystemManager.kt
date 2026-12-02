package com.example.ecosystem

import android.content.Context
import androidx.compose.ui.graphics.Color
import com.example.engine.PbrMaterial
import com.example.engine.SceneObject
import com.example.engine.Transform3D
import com.example.io.ModelIO
import com.example.model3d.CharacterBodyType
import com.example.model3d.CharacterStudio
import com.example.model3d.ClothingStyle
import com.example.model3d.HairStylePreset
import com.example.model3d.Mat4
import com.example.model3d.Mesh3D
import com.example.model3d.Primitives
import com.example.model3d.ShaderType
import com.example.model3d.TextureType
import com.example.model3d.UvUnwrapMethod
import com.example.model3d.Vec3
import com.example.model3d.unwrapUvs
import com.example.vehicle.VehicleBuildSpec
import com.example.vehicle.VehicleStudioEngine
import com.example.vehicle.VehicleType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class AssetCategory(val label: String) {
  ALL("All"),
  HUMANS("Humans"),
  VEHICLES("Vehicles"),
  FURNITURE("Furniture"),
  ARCHITECTURE("Architecture"),
  NATURE("Nature"),
  PROPS("Props"),
  FOOD("Food"),
  MECHANICAL("Mechanical"),
  SCI_FI("Sci-Fi"),
  MATERIALS("PBR Materials"),
  HDRI("HDRI Maps")
}

data class EcosystemAssetItem(
  val id: String,
  val title: String,
  val category: AssetCategory,
  val description: String,
  val license: String,
  val rating: Float,
  val estimatedSizeKb: Int,
  val version: String = "1.0",
  val remoteRelativePath: String? = null,
  val isDownloaded: Boolean = false,
  val tags: List<String> = emptyList()
)

/**
 * Searchable & Expandable 3D Asset Browser & Streaming Cache Manager.
 * Every built-in asset constructs genuine, smooth, multi-part procedural topology with clean UVs.
 */
object AssetEcosystemManager {

  private const val PREFS_NAME = "in3d_ecosystem_prefs"
  private const val KEY_CDN_URL = "asset_cdn_base_url"

  fun getCdnBaseUrl(context: Context): String {
    return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .getString(KEY_CDN_URL, "").orEmpty()
  }

  fun setCdnBaseUrl(context: Context, url: String) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putString(KEY_CDN_URL, url.trim().trimEnd('/'))
      .apply()
  }

  private fun getPacksDir(context: Context): File {
    val dir = File(context.filesDir, "in3d_asset_packs")
    if (!dir.exists()) dir.mkdirs()
    return dir
  }

  fun getCatalog(context: Context): List<EcosystemAssetItem> {
    val dir = getPacksDir(context)
    val base = listOf(
      // Humans
      EcosystemAssetItem("pack_hero_rig", "Athletic Hero Humanoid", AssetCategory.HUMANS, "Contoured humanoid anatomy with tailored tunic & clean edge loops", "CC0 Public", 4.9f, 64, "1.4", "models/hero_rig.glb", tags = listOf("male", "human", "character", "rig")),
      EcosystemAssetItem("pack_female_model", "Sculpted Female Explorer", AssetCategory.HUMANS, "Proportional female anatomy with flowing hair crown & coat", "CC0 Public", 4.9f, 62, "1.3", "models/female_explorer.glb", tags = listOf("female", "human", "portrait")),
      EcosystemAssetItem("pack_child_model", "Child Character Model", AssetCategory.HUMANS, "Youthful proportions with smooth cranial geometry", "CC0 Public", 4.8f, 52, "1.1", "models/child_char.glb", tags = listOf("child", "kid", "human")),
      EcosystemAssetItem("pack_elder_model", "Elderly Character Model", AssetCategory.HUMANS, "Mature character silhouette with tailored long coat", "CC0 Public", 4.8f, 58, "1.1", "models/elder_char.glb", tags = listOf("elder", "senior", "human")),
      EcosystemAssetItem("pack_anatomy_ref", "Anatomy Écorché Reference", AssetCategory.HUMANS, "Sculpted muscle reference figure for figure study", "CC0 Public", 4.9f, 76, "1.2", "models/anatomy_ref.glb", tags = listOf("anatomy", "muscle", "sculpture")),
      // Vehicles
      EcosystemAssetItem("pack_veh_sports", "GT Sports Coupe", AssetCategory.VEHICLES, "Aerodynamic curved body, GT spoiler & 5-spoke alloy wheels", "CC0 Public", 4.9f, 88, "1.4", "models/sports_car.glb", tags = listOf("car", "supercar", "racing")),
      EcosystemAssetItem("pack_veh_suv", "All-Terrain 4x4 SUV", AssetCategory.VEHICLES, "Raised SUV chassis with roof rails & deep tread wheels", "CC0 Public", 4.8f, 84, "1.2", "models/suv_4x4.glb", tags = listOf("car", "suv", "truck")),
      EcosystemAssetItem("pack_veh_plane", "Twin-Prop Aircraft", AssetCategory.VEHICLES, "Airfoil wings, streamlined fuselage & tricycle landing gear", "CC0 Public", 4.9f, 78, "1.2", "models/aircraft.glb", tags = listOf("plane", "airplane", "aviation")),
      EcosystemAssetItem("pack_veh_heli", "Utility Helicopter", AssetCategory.VEHICLES, "Teardrop cockpit, landing skids, main & tail rotor assembly", "CC0 Public", 4.8f, 74, "1.2", "models/helicopter.glb", tags = listOf("helicopter", "rotor", "air")),
      // Furniture
      EcosystemAssetItem("pack_furn_chair", "Modern Lounge Armchair", AssetCategory.FURNITURE, "Curved shell backrest, plush seat cushion & 4 tapered legs", "CC0 Public", 4.8f, 44, "1.1", "models/lounge_chair.glb", tags = listOf("chair", "interior", "sofa")),
      EcosystemAssetItem("pack_furn_table", "Pedestal Dining Table", AssetCategory.FURNITURE, "Lathed central column pedestal with beveled tabletop", "CC0 Public", 4.7f, 36, "1.0", "models/dining_table.glb", tags = listOf("table", "desk", "interior")),
      EcosystemAssetItem("pack_furn_lamp", "Studio Floor Lamp", AssetCategory.FURNITURE, "Lathed conical shade, brushed brass stem & weighted base", "CC0 Public", 4.8f, 28, "1.0", "models/floor_lamp.glb", tags = listOf("lamp", "light", "interior")),
      // Architecture
      EcosystemAssetItem("pack_arch_temple", "Classical Pillar Temple", AssetCategory.ARCHITECTURE, "Stepped stylobate podium, 6 fluted columns & pediment roof", "CC0 Public", 4.9f, 68, "1.4", "models/arch_temple.glb", tags = listOf("temple", "building", "column")),
      EcosystemAssetItem("pack_arch_stairs", "Architectural Spiral Staircase", AssetCategory.ARCHITECTURE, "Central structural core with 14 swept curved treads", "CC0 Public", 4.8f, 46, "1.1", "models/spiral_stairs.glb", tags = listOf("stairs", "building", "interior")),
      EcosystemAssetItem("pack_arch_dome", "Geodesic Pavilion Dome", AssetCategory.ARCHITECTURE, "Ribbed structural dome canopy over circular plinth", "CC0 Public", 4.7f, 42, "1.0", "models/geodesic_dome.glb", tags = listOf("dome", "pavilion", "roof")),
      // Nature
      EcosystemAssetItem("pack_nat_pine", "Alpine Conifer Pine Tree", AssetCategory.NATURE, "Multi-tier sculpted evergreen canopy on tapered bark trunk", "CC0 Public", 4.9f, 52, "1.2", "models/pine_tree.glb", tags = listOf("tree", "forest", "pine")),
      EcosystemAssetItem("pack_nat_oak", "Broadleaf Canopy Tree", AssetCategory.NATURE, "Organic multi-crown foliage clusters with branched trunk", "CC0 Public", 4.8f, 56, "1.2", "models/oak_tree.glb", tags = listOf("tree", "leaf", "nature")),
      EcosystemAssetItem("pack_nat_crystal", "Quartz Crystal Cluster", AssetCategory.NATURE, "Faceted hexagonal mineral spires growing from rock base", "CC0 Public", 4.8f, 32, "1.0", "models/quartz_cluster.glb", tags = listOf("rock", "crystal", "stone")),
      // Props
      EcosystemAssetItem("pack_prop_vase", "Artisan Ceramic Amphora", AssetCategory.PROPS, "High-resolution lathed pottery vessel with flared rim", "CC0 Public", 4.9f, 34, "1.1", "models/ceramic_vase.glb", tags = listOf("vase", "pottery", "decor")),
      EcosystemAssetItem("pack_prop_teapot", "Classic Studio Teapot", AssetCategory.PROPS, "Curved Utah-style teapot mesh for shading calibration", "CC0 Public", 4.9f, 42, "1.0", "models/teapot.glb", tags = listOf("teapot", "kitchen", "prop")),
      EcosystemAssetItem("pack_prop_barrel", "Oak Tavern Barrel", AssetCategory.PROPS, "Lathed bulged stave barrel with iron hoop bands", "CC0 Public", 4.7f, 38, "1.0", "models/oak_barrel.glb", tags = listOf("barrel", "wood", "medieval")),
      // Food
      EcosystemAssetItem("pack_food_donut", "Glazed Frosted Donut", AssetCategory.FOOD, "Classic smooth pastry torus topped with sculpted icing ring", "CC0 Public", 4.9f, 36, "1.1", "models/glazed_donut.glb", tags = listOf("donut", "pastry", "dessert")),
      EcosystemAssetItem("pack_food_cake", "Celebration Tiered Cake", AssetCategory.FOOD, "Two-tier sculpted pastry cake with cherry crown garnish", "CC0 Public", 4.8f, 40, "1.0", "models/tiered_cake.glb", tags = listOf("cake", "bakery", "food")),
      // Mechanical
      EcosystemAssetItem("pack_studio_gear", "Precision Helical Gear", AssetCategory.MECHANICAL, "Multi-tooth machined steel gear with center axle bore", "CC0 Public", 4.8f, 32, "1.0", "models/gear.glb", tags = listOf("gear", "cog", "machinery")),
      EcosystemAssetItem("pack_mech_piston", "Radial Engine Piston", AssetCategory.MECHANICAL, "Machined alloy piston crown, wrist pin & connecting rod", "CC0 Public", 4.8f, 38, "1.0", "models/piston.glb", tags = listOf("engine", "piston", "metal")),
      EcosystemAssetItem("pack_mech_bearing", "Precision Ball Bearing", AssetCategory.MECHANICAL, "Inner/outer races packed with spherical roller bearings", "CC0 Public", 4.7f, 34, "1.0", "models/bearing.glb", tags = listOf("bearing", "metal", "cad")),
      // Sci-Fi
      EcosystemAssetItem("pack_scifi_rover", "6x6 Mars Recon Rover", AssetCategory.SCI_FI, "Articulated 6-wheel rover chassis, mast camera & twin solar wings", "Apache-2.0", 4.9f, 76, "2.0", "models/scifi_rover.glb", tags = listOf("rover", "space", "mars", "robot")),
      EcosystemAssetItem("pack_scifi_reactor", "Plasma Gyro Core", AssetCategory.SCI_FI, "Triple gimbal containment rings surrounding glowing energy core", "CC0 Public", 4.9f, 54, "1.1", "models/gyro_core.glb", tags = listOf("reactor", "scifi", "energy")),
      EcosystemAssetItem("pack_tpl_product", "Product Turntable Podium", AssetCategory.SCI_FI, "Beveled metallic display plinth topped by sculpted sculpture", "CC0 Public", 4.8f, 44, "1.3", "models/turntable_podium.glb", tags = listOf("stage", "podium", "turntable")),
      // Materials & HDRI
      EcosystemAssetItem("pack_mat_gold", "24K Brushed Gold PBR", AssetCategory.MATERIALS, "High-metalness calibrated specular PBR preset", "CC0 Public", 4.9f, 8, "1.0", tags = listOf("gold", "metal", "pbr")),
      EcosystemAssetItem("pack_mat_glass", "Crystal Architectural Glass", AssetCategory.MATERIALS, "IOR 1.52 Fresnel glass transmission shader", "CC0 Public", 4.8f, 8, "1.0", tags = listOf("glass", "crystal", "shader")),
      EcosystemAssetItem("pack_mat_brick", "Weathered Masonry Wall", AssetCategory.MATERIALS, "Procedural brick albedo + bump perturbation", "CC0 Public", 4.6f, 10, "1.0", tags = listOf("brick", "stone", "wall")),
      EcosystemAssetItem("pack_mat_carbon", "Woven Carbon Fiber PBR", AssetCategory.MATERIALS, "Clearcoated anisotropic checkerboard weave for vehicles", "CC0 Public", 4.9f, 8, "1.0", tags = listOf("carbon", "car", "shader")),
      EcosystemAssetItem("pack_hdri_sunset", "Golden Hour Sky HDRI", AssetCategory.HDRI, "Warm horizon environment light & reflections", "CC0 Public", 4.9f, 12, "1.0", tags = listOf("sunset", "sky", "hdri")),
      EcosystemAssetItem("pack_hdri_studio", "Neutral Studio Softbox HDRI", AssetCategory.HDRI, "Balanced 3-point product photography environment map", "CC0 Public", 4.9f, 12, "1.0", tags = listOf("studio", "hdri", "lighting"))
    )
    return base.map { item ->
      item.copy(isDownloaded = File(dir, "${item.id}.glb").exists() || File(dir, "${item.id}.meta").exists())
    }
  }

  private fun transformMeshCopy(src: Mesh3D, translate: Vec3 = Vec3.ZERO, rotDeg: Vec3 = Vec3.ZERO, scale: Vec3 = Vec3.ONE): Mesh3D {
    val m = src.clone()
    val t = Mat4.translation(translate.x, translate.y, translate.z)
    val rx = Mat4.rotationX((rotDeg.x * PI / 180.0).toFloat())
    val ry = Mat4.rotationY((rotDeg.y * PI / 180.0).toFloat())
    val rz = Mat4.rotationZ((rotDeg.z * PI / 180.0).toFloat())
    val s = Mat4.scale(scale.x, scale.y, scale.z)
    val mat = t * (rz * ry * rx) * s
    for (v in m.vertices) {
      v.position = mat.transformPoint(v.position)
    }
    m.recalculateNormals()
    m.markDirty()
    return m
  }

  suspend fun downloadOrInstallAsset(
    context: Context,
    item: EcosystemAssetItem,
    onProgress: (Float) -> Unit
  ): Result<File> = withContext(Dispatchers.IO) {
    try {
      val dir = getPacksDir(context)
      val cdn = getCdnBaseUrl(context)
      val outFile = File(dir, if (item.remoteRelativePath != null) "${item.id}.glb" else "${item.id}.meta")

      if (cdn.isNotBlank() && item.remoteRelativePath != null) {
        val url = URL("$cdn/${item.remoteRelativePath}")
        val existingBytes = if (outFile.exists()) outFile.length() else 0L
        val conn = (url.openConnection() as HttpURLConnection).apply {
          connectTimeout = 10_000
          readTimeout = 20_000
          if (existingBytes > 0L) setRequestProperty("Range", "bytes=$existingBytes-")
        }
        val code = conn.responseCode
        if (code in 200..299) {
          val total = (conn.contentLengthLong.takeIf { it > 0 } ?: (item.estimatedSizeKb * 1024L)) + existingBytes
          val append = (code == 206)
          conn.inputStream.use { input ->
            FileOutputStream(outFile, append).use { output ->
              val buf = ByteArray(8192)
              var readSum = existingBytes
              while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                output.write(buf, 0, n)
                readSum += n
                onProgress((readSum.toFloat() / total.coerceAtLeast(1L)).coerceIn(0f, 1f))
              }
            }
          }
          return@withContext Result.success(outFile)
        } else {
          return@withContext Result.failure(IllegalStateException("CDN HTTP $code (${conn.responseMessage})"))
        }
      }

      onProgress(0.35f)
      val sampleObj = buildAssetSceneObject(item)
      if (outFile.name.endsWith(".glb")) {
        val bytes = ModelIO.exportToGlbBytes(sampleObj)
        outFile.writeBytes(bytes)
      } else {
        outFile.writeText("IN3D_PACK=${item.id}\nVERSION=${item.version}\nLICENSE=${item.license}\n")
      }
      onProgress(1.0f)
      Result.success(outFile)
    } catch (e: Throwable) {
      Result.failure(e)
    }
  }

  fun deleteCachedAsset(context: Context, itemId: String): Boolean {
    val dir = getPacksDir(context)
    val a = File(dir, "$itemId.glb").delete()
    val b = File(dir, "$itemId.meta").delete()
    return a || b
  }

  fun loadCachedMeshOrBuild(context: Context, item: EcosystemAssetItem): Mesh3D? {
    val glbFile = File(getPacksDir(context), "${item.id}.glb")
    if (glbFile.exists() && glbFile.length() > 24L) {
      val parsed = runCatching { ModelIO.importFromGlbOrGltf(glbFile.readBytes()) }.getOrNull()
      if (parsed != null) return parsed.mesh
    }
    return buildAssetSceneObject(item).mesh
  }

  fun buildAssetSceneObject(item: EcosystemAssetItem): SceneObject {
    val uid = "asset_${item.id}_${System.currentTimeMillis() % 10000}"
    return when (item.id) {
      "pack_hero_rig" -> SceneObject(
        uid, item.title,
        mesh = CharacterStudio.buildProceduralCharacter(CharacterBodyType.ATHLETIC, clothingStyle = ClothingStyle.ARMOR_VEST, hairStyle = HairStylePreset.SHORT),
        material = CharacterStudio.skinPresetMaterial("Armor Cloth")
      )
      "pack_female_model" -> SceneObject(
        uid, item.title,
        mesh = CharacterStudio.buildProceduralCharacter(CharacterBodyType.FEMALE_HUMAN, clothingStyle = ClothingStyle.CASUAL_TUNIC, hairStyle = HairStylePreset.LONG_WAVY),
        material = CharacterStudio.skinPresetMaterial("Skin Warm")
      )
      "pack_child_model" -> SceneObject(
        uid, item.title,
        mesh = CharacterStudio.buildProceduralCharacter(CharacterBodyType.CHILD_HUMAN, clothingStyle = ClothingStyle.CASUAL_TUNIC, hairStyle = HairStylePreset.SHORT),
        material = CharacterStudio.skinPresetMaterial("Skin Warm")
      )
      "pack_elder_model" -> SceneObject(
        uid, item.title,
        mesh = CharacterStudio.buildProceduralCharacter(CharacterBodyType.ELDERLY_HUMAN, clothingStyle = ClothingStyle.LONG_COAT, hairStyle = HairStylePreset.SHORT),
        material = CharacterStudio.skinPresetMaterial("Armor Cloth")
      )
      "pack_anatomy_ref" -> SceneObject(
        uid, item.title,
        mesh = CharacterStudio.buildProceduralCharacter(CharacterBodyType.ANATOMY_REFERENCE, clothingStyle = ClothingStyle.NONE, hairStyle = HairStylePreset.NONE),
        material = CharacterStudio.skinPresetMaterial("Skin Warm")
      )
      "pack_veh_sports" -> {
        val asm = VehicleStudioEngine.buildVehicleAssembly(VehicleBuildSpec(type = VehicleType.SPORTS_CAR)) { "tmp_$it" }
        val combined = asm.rootObj.mesh!!.clone()
        asm.allObjects.drop(1).forEach { sub ->
          sub.mesh?.let { sm -> combined.mergeWith(transformMeshCopy(sm, sub.transform.position, sub.transform.rotation, sub.transform.scale)) }
        }
        SceneObject(uid, item.title, mesh = combined, material = asm.rootObj.material)
      }
      "pack_veh_suv" -> {
        val asm = VehicleStudioEngine.buildVehicleAssembly(VehicleBuildSpec(type = VehicleType.SUV, bodyColor = Color(0xFF1E88E5))) { "tmp_$it" }
        val combined = asm.rootObj.mesh!!.clone()
        asm.allObjects.drop(1).forEach { sub ->
          sub.mesh?.let { sm -> combined.mergeWith(transformMeshCopy(sm, sub.transform.position, sub.transform.rotation, sub.transform.scale)) }
        }
        SceneObject(uid, item.title, mesh = combined, material = asm.rootObj.material)
      }
      "pack_veh_plane" -> {
        val asm = VehicleStudioEngine.buildVehicleAssembly(VehicleBuildSpec(type = VehicleType.AIRPLANE, bodyColor = Color(0xFFECEFF1))) { "tmp_$it" }
        val combined = asm.rootObj.mesh!!.clone()
        asm.allObjects.drop(1).forEach { sub ->
          sub.mesh?.let { sm -> combined.mergeWith(transformMeshCopy(sm, sub.transform.position, sub.transform.rotation, sub.transform.scale)) }
        }
        SceneObject(uid, item.title, mesh = combined, material = asm.rootObj.material)
      }
      "pack_veh_heli" -> {
        val asm = VehicleStudioEngine.buildVehicleAssembly(VehicleBuildSpec(type = VehicleType.HELICOPTER, bodyColor = Color(0xFF2E7D32))) { "tmp_$it" }
        val combined = asm.rootObj.mesh!!.clone()
        asm.allObjects.drop(1).forEach { sub ->
          sub.mesh?.let { sm -> combined.mergeWith(transformMeshCopy(sm, sub.transform.position, sub.transform.rotation, sub.transform.scale)) }
        }
        SceneObject(uid, item.title, mesh = combined, material = asm.rootObj.material)
      }
      "pack_furn_chair" -> {
        val seat = transformMeshCopy(Primitives.createSuperellipsoid(Vec3(0.55f, 0.14f, 0.52f), 0.35f, 0.35f), translate = Vec3(0f, 0.52f, 0f))
        val back = transformMeshCopy(Primitives.createSuperellipsoid(Vec3(0.52f, 0.42f, 0.12f), 0.35f, 0.35f), translate = Vec3(0f, 0.92f, 0.44f), rotDeg = Vec3(-10f, 0f, 0f))
        val legProto = Primitives.createCylinder(radius = 0.045f, height = 0.50f, segments = 16, stacks = 2)
        listOf(Vec3(-0.38f, 0.25f, -0.35f), Vec3(0.38f, 0.25f, -0.35f), Vec3(-0.38f, 0.25f, 0.35f), Vec3(0.38f, 0.25f, 0.35f)).forEach { p ->
          seat.mergeWith(transformMeshCopy(legProto, translate = p))
        }
        seat.mergeWith(back)
        seat.unwrapUvs(UvUnwrapMethod.BOX)
        SceneObject(uid, item.title, mesh = seat, material = PbrMaterial("Warm Walnut & Fabric", Color(0xFF8D5B4C), 0.05f, 0.55f))
      }
      "pack_furn_table" -> {
        val top = transformMeshCopy(Primitives.createSuperellipsoid(Vec3(1.25f, 0.08f, 0.85f), 0.3f, 0.4f), translate = Vec3(0f, 0.82f, 0f))
        val stem = transformMeshCopy(Primitives.createVase(radius = 0.26f, height = 0.78f, segments = 32), translate = Vec3(0f, 0.39f, 0f))
        val foot = transformMeshCopy(Primitives.createCylinder(radius = 0.52f, height = 0.07f, segments = 32), translate = Vec3(0f, 0.035f, 0f))
        top.mergeWith(stem)
        top.mergeWith(foot)
        top.unwrapUvs(UvUnwrapMethod.BOX)
        SceneObject(uid, item.title, mesh = top, material = PbrMaterial("Oiled Oak", Color(0xFFA17854), 0.04f, 0.42f))
      }
      "pack_furn_lamp" -> {
        val base = transformMeshCopy(Primitives.createCylinder(0.28f, 0.06f, 32), translate = Vec3(0f, 0.03f, 0f))
        val pole = transformMeshCopy(Primitives.createCylinder(0.032f, 1.55f, 20), translate = Vec3(0f, 0.80f, 0f))
        val shade = transformMeshCopy(Primitives.createHollowCone(0.42f, 0.42f, 0.03f, 36), translate = Vec3(0f, 1.65f, 0f))
        base.mergeWith(pole)
        base.mergeWith(shade)
        base.unwrapUvs(UvUnwrapMethod.BOX)
        SceneObject(uid, item.title, mesh = base, material = PbrMaterial("Brushed Brass", Color(0xFFD4AF37), 0.75f, 0.28f))
      }
      "pack_arch_temple" -> {
        val podium = transformMeshCopy(Primitives.createCylinder(radius = 1.65f, height = 0.22f, segments = 6), translate = Vec3(0f, 0.11f, 0f))
        val colProto = Primitives.createColumn(radius = 0.14f, height = 1.85f, segments = 24)
        for (i in 0 until 6) {
          val th = (2.0 * PI * i / 6.0).toFloat()
          podium.mergeWith(transformMeshCopy(colProto, translate = Vec3(1.18f * cos(th), 1.14f, 1.18f * sin(th))))
        }
        val capDome = transformMeshCopy(Primitives.createCone(radius = 1.62f, height = 0.65f, segments = 6, stacks = 2), translate = Vec3(0f, 2.38f, 0f))
        podium.mergeWith(capDome)
        podium.unwrapUvs(UvUnwrapMethod.BOX)
        SceneObject(uid, item.title, mesh = podium, material = PbrMaterial("Classical Marble", Color(0xFFEAE6DF), 0.05f, 0.35f))
      }
      "pack_arch_stairs" -> {
        val m = Primitives.createSpiralStairs(steps = 14, outerRadius = 1.45f, innerRadius = 0.28f, totalHeight = 3.2f)
        SceneObject(uid, item.title, mesh = m, material = PbrMaterial("Architectural Travertine", Color(0xFFD7CCC8), 0.05f, 0.62f))
      }
      "pack_arch_dome" -> {
        val m = Primitives.createGeodesicDome(radius = 1.6f)
        SceneObject(uid, item.title, mesh = m, material = PbrMaterial("Anodized Pavilion", Color(0xFF90CAF9), 0.45f, 0.25f))
      }
      "pack_nat_pine" -> {
        val trunk = transformMeshCopy(Primitives.createCylinder(0.14f, 1.0f, 20, 2), translate = Vec3(0f, 0.50f, 0f))
        val c1 = transformMeshCopy(Primitives.createCone(1.05f, 1.25f, 28, 3), translate = Vec3(0f, 1.32f, 0f))
        val c2 = transformMeshCopy(Primitives.createCone(0.82f, 1.10f, 28, 3), translate = Vec3(0f, 1.98f, 0f))
        val c3 = transformMeshCopy(Primitives.createCone(0.54f, 0.90f, 24, 3), translate = Vec3(0f, 2.58f, 0f))
        trunk.mergeWith(c1)
        trunk.mergeWith(c2)
        trunk.mergeWith(c3)
        trunk.unwrapUvs(UvUnwrapMethod.BOX)
        SceneObject(uid, item.title, mesh = trunk, material = PbrMaterial("Evergreen Needle", Color(0xFF2E7D32), 0f, 0.85f))
      }
      "pack_nat_oak" -> {
        val trunk = transformMeshCopy(Primitives.createCylinder(0.18f, 1.35f, 20, 3), translate = Vec3(0f, 0.68f, 0f))
        val crownMain = transformMeshCopy(Primitives.createUvSphere(0.92f, 16, 28), translate = Vec3(0f, 1.85f, 0f))
        val crownL = transformMeshCopy(Primitives.createUvSphere(0.64f, 14, 24), translate = Vec3(-0.62f, 1.62f, 0.22f))
        val crownR = transformMeshCopy(Primitives.createUvSphere(0.68f, 14, 24), translate = Vec3(0.58f, 1.68f, -0.25f))
        trunk.mergeWith(crownMain)
        trunk.mergeWith(crownL)
        trunk.mergeWith(crownR)
        trunk.unwrapUvs(UvUnwrapMethod.BOX)
        SceneObject(uid, item.title, mesh = trunk, material = PbrMaterial("Oak Foliage", Color(0xFF558B2F), 0f, 0.88f))
      }
      "pack_nat_crystal" -> {
        val center = Primitives.createRockCrystal(0.42f, 1.95f, 6)
        val sideA = transformMeshCopy(Primitives.createRockCrystal(0.28f, 1.35f, 6), translate = Vec3(-0.36f, 0f, 0.14f), rotDeg = Vec3(12f, 0f, 22f))
        val sideB = transformMeshCopy(Primitives.createRockCrystal(0.26f, 1.25f, 6), translate = Vec3(0.32f, 0f, -0.18f), rotDeg = Vec3(-14f, 0f, -20f))
        center.mergeWith(sideA)
        center.mergeWith(sideB)
        SceneObject(
          uid, item.title, mesh = center,
          material = PbrMaterial("Amethyst Quartz", Color(0xFFBA68C8), 0.05f, 0.12f, alpha = 0.72f, shaderType = ShaderType.GLASS, ior = 1.54f, transmission = 0.75f)
        )
      }
      "pack_prop_vase" -> SceneObject(
        uid, item.title, mesh = Primitives.createVase(0.72f, 2.1f, 48),
        material = PbrMaterial("Glazed Terracotta", Color(0xFFD87A56), 0.05f, 0.28f, clearcoat = 0.6f)
      )
      "pack_prop_teapot" -> SceneObject(
        uid, item.title, mesh = Primitives.createUtahTeapot(),
        material = PbrMaterial("Porcelain Enamel", Color(0xFFECEFF1), 0.1f, 0.18f, clearcoat = 0.85f)
      )
      "pack_prop_barrel" -> SceneObject(
        uid, item.title, mesh = Primitives.createBarrel(0.75f, 1.5f, 0.18f, 36),
        material = PbrMaterial("Aged Oak", Color(0xFF795548), 0.04f, 0.72f, textureType = TextureType.WOOD, textureScale = 4f)
      )
      "pack_food_donut" -> {
        val dough = Primitives.createTorus(majorRadius = 0.82f, minorRadius = 0.34f, majorSegments = 48, minorSegments = 24)
        val icing = transformMeshCopy(Primitives.createTorus(majorRadius = 0.82f, minorRadius = 0.35f, majorSegments = 48, minorSegments = 20), translate = Vec3(0f, 0.07f, 0f), scale = Vec3(1.0f, 0.88f, 1.0f))
        dough.mergeWith(icing)
        SceneObject(uid, item.title, mesh = dough, material = PbrMaterial("Strawberry Glaze", Color(0xFFF06292), 0.02f, 0.22f, clearcoat = 0.8f))
      }
      "pack_food_cake" -> {
        val tier1 = transformMeshCopy(Primitives.createCylinder(0.95f, 0.55f, 40, 2), translate = Vec3(0f, 0.28f, 0f))
        val tier2 = transformMeshCopy(Primitives.createCylinder(0.62f, 0.48f, 36, 2), translate = Vec3(0f, 0.78f, 0f))
        val cherry = transformMeshCopy(Primitives.createUvSphere(0.14f, 14, 20), translate = Vec3(0f, 1.14f, 0f))
        tier1.mergeWith(tier2)
        tier1.mergeWith(cherry)
        SceneObject(uid, item.title, mesh = tier1, material = PbrMaterial("Vanilla Cream Frosting", Color(0xFFFFF3E0), 0f, 0.45f, subsurface = 0.25f))
      }
      "pack_studio_gear" -> SceneObject(
        uid, item.title, mesh = Primitives.createGear(teeth = 14, innerRadius = 0.55f, outerRadius = 1.25f, height = 0.36f),
        material = PbrMaterial("Machined Steel", Color(0xFFB0BEC5), 0.9f, 0.24f)
      )
      "pack_mech_piston" -> SceneObject(
        uid, item.title, mesh = Primitives.createPiston(),
        material = PbrMaterial("Forged Aluminum", Color(0xFFCFD8DC), 0.92f, 0.22f)
      )
      "pack_mech_bearing" -> SceneObject(
        uid, item.title, mesh = Primitives.createBearing(),
        material = PbrMaterial("Chrome Steel", Color(0xFFE0E0E0), 0.95f, 0.14f)
      )
      "pack_scifi_rover" -> {
        // Real 6x6 Mars Recon Rover (chassis + curved dome nose + MastCam + solar wings + 6 wheels)
        val hull = transformMeshCopy(Primitives.createSuperellipsoid(Vec3(0.72f, 0.26f, 1.10f), 0.25f, 0.30f), translate = Vec3(0f, 0.55f, 0f))
        val nose = transformMeshCopy(Primitives.createHemisphere(0.55f, 12, 24), translate = Vec3(0f, 0.72f, -0.58f), rotDeg = Vec3(0f, 0f, 0f))
        val mast = transformMeshCopy(Primitives.createCylinder(0.05f, 0.85f, 14), translate = Vec3(0.22f, 1.18f, -0.52f))
        val camHead = transformMeshCopy(Primitives.createSuperellipsoid(Vec3(0.24f, 0.12f, 0.16f), 0.3f, 0.3f), translate = Vec3(0.22f, 1.62f, -0.56f))
        val solarWingL = transformMeshCopy(Primitives.createSuperellipsoid(Vec3(0.52f, 0.03f, 0.56f), 0.15f, 0.15f), translate = Vec3(-1.12f, 0.78f, 0.25f), rotDeg = Vec3(0f, 0f, 10f))
        val solarWingR = transformMeshCopy(Primitives.createSuperellipsoid(Vec3(0.52f, 0.03f, 0.56f), 0.15f, 0.15f), translate = Vec3(1.12f, 0.78f, 0.25f), rotDeg = Vec3(0f, 0f, -10f))
        val dish = transformMeshCopy(Primitives.createHemisphere(0.32f, 10, 20), translate = Vec3(-0.28f, 1.06f, 0.64f), rotDeg = Vec3(40f, 0f, 0f))
        val wheelMesh = VehicleStudioEngine.buildWheelMesh(radius = 0.28f, width = 0.22f, tireSegments = 20)
        hull.mergeWith(nose)
        hull.mergeWith(mast)
        hull.mergeWith(camHead)
        hull.mergeWith(solarWingL)
        hull.mergeWith(solarWingR)
        hull.mergeWith(dish)
        for (wz in listOf(-0.85f, 0.05f, 0.92f)) {
          for (wx in listOf(-0.86f, 0.86f)) {
            hull.mergeWith(transformMeshCopy(wheelMesh, translate = Vec3(wx, 0.28f, wz)))
          }
        }
        hull.unwrapUvs(UvUnwrapMethod.BOX)
        SceneObject(uid, item.title, mesh = hull, material = PbrMaterial("Rover Titanium Gold", Color(0xFFB0BEC5), 0.82f, 0.28f, clearcoat = 0.35f))
      }
      "pack_scifi_reactor" -> {
        val core = transformMeshCopy(Primitives.createUvSphere(0.46f, 20, 32), translate = Vec3(0f, 1.15f, 0f))
        val ring1 = transformMeshCopy(Primitives.createTorus(0.75f, 0.07f, 40, 14), translate = Vec3(0f, 1.15f, 0f), rotDeg = Vec3(35f, 0f, 0f))
        val ring2 = transformMeshCopy(Primitives.createTorus(0.95f, 0.08f, 44, 14), translate = Vec3(0f, 1.15f, 0f), rotDeg = Vec3(-45f, 45f, 0f))
        val base = transformMeshCopy(Primitives.createCylinder(0.85f, 0.22f, 36, 2), translate = Vec3(0f, 0.11f, 0f))
        base.mergeWith(core)
        base.mergeWith(ring1)
        base.mergeWith(ring2)
        SceneObject(uid, item.title, mesh = base, material = PbrMaterial("Plasma Core Alloy", Color(0xFF4FC3F7), 0.78f, 0.18f, emissionColor = Color(0xFF00E5FF), emissionStrength = 1.8f))
      }
      "pack_tpl_product" -> {
        val plinth = transformMeshCopy(Primitives.createCylinder(1.25f, 0.26f, 48, 2), translate = Vec3(0f, 0.13f, 0f))
        val rim = transformMeshCopy(Primitives.createTorus(1.18f, 0.06f, 48, 14), translate = Vec3(0f, 0.26f, 0f))
        val hero = transformMeshCopy(Primitives.createTorusKnot(p = 2, q = 3, radius = 0.56f, tube = 0.16f), translate = Vec3(0f, 1.08f, 0f))
        plinth.mergeWith(rim)
        plinth.mergeWith(hero)
        SceneObject(uid, item.title, mesh = plinth, material = PbrMaterial("Showroom Chrome", Color(0xFFE0E0E0), 0.88f, 0.16f, clearcoat = 0.7f))
      }
      "pack_mat_gold" -> SceneObject(
        uid, item.title, mesh = Primitives.createUvSphere(radius = 1.0f, rings = 24, segments = 48),
        material = PbrMaterial("24K Gold", Color(0xFFFFD54F), metallic = 0.95f, roughness = 0.18f, specular = 0.9f)
      )
      "pack_mat_glass" -> SceneObject(
        uid, item.title, mesh = Primitives.createUvSphere(radius = 1.0f, rings = 24, segments = 48),
        material = PbrMaterial("Crystal Glass", Color(0xFFC8ECFF), metallic = 0f, roughness = 0.06f, specular = 0.95f, alpha = 0.32f, shaderType = ShaderType.GLASS, ior = 1.52f, transmission = 0.94f)
      )
      "pack_mat_brick" -> SceneObject(
        uid, item.title, mesh = Primitives.createRoundedCube(1.8f, 0.14f),
        material = PbrMaterial("Masonry Brick", Color(0xFFB74C38), metallic = 0.02f, roughness = 0.82f, textureType = TextureType.BRICK, textureScale = 4f, bumpStrength = 0.55f)
      )
      "pack_mat_carbon" -> SceneObject(
        uid, item.title, mesh = Primitives.createUvSphere(1.0f, 24, 48),
        material = PbrMaterial("Carbon Fiber", Color(0xFF263238), metallic = 0.35f, roughness = 0.24f, clearcoat = 0.85f, textureType = TextureType.CHECKER, textureScale = 14f)
      )
      else -> SceneObject(
        uid, item.title, mesh = Primitives.createSuperellipsoid(Vec3(0.85f, 0.85f, 0.85f), 0.45f, 0.45f),
        transform = Transform3D(position = Vec3(0f, 0.85f, 0f)),
        material = PbrMaterial("Studio Matte", Color(0xFFCFD8DC), 0.15f, 0.45f)
      )
    }
  }
}
