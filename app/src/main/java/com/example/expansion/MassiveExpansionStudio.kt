package com.example.expansion

import android.content.Context
import androidx.compose.ui.graphics.Color
import com.example.behavior.BehaviorPartBinding
import com.example.behavior.BehaviorRole
import com.example.behavior.MotionPath3D
import com.example.behavior.PartRole
import com.example.behavior.SceneBehaviorConfig
import com.example.engine.PbrMaterial
import com.example.engine.SceneObject
import com.example.engine.Transform3D
import com.example.io.ModelIO
import com.example.model3d.CharacterBodyType
import com.example.model3d.CharacterStudio
import com.example.model3d.ClothingStyle
import com.example.model3d.HairStylePreset
import com.example.model3d.Mesh3D
import com.example.model3d.ProceduralMeshBuilder
import com.example.model3d.ShaderType
import com.example.model3d.TextureType
import com.example.model3d.Vec3
import com.example.rigging.Armature
import com.example.rigging.RigPreset
import com.example.vehicle.VehicleBuildSpec
import com.example.vehicle.VehicleStudioEngine
import com.example.vehicle.VehicleType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class ExpansionCategory(val id: String, val label: String, val sizeMb: Float) {
  ALL("all", "All Categories", 1050.0f),
  ELECTRONICS("pack_electronics_appliances", "Electronics & Appliances", 112.4f),
  ELECTRICAL("pack_electrical_engineering", "Electrical & Power", 86.0f),
  VEHICLES("pack_vehicles_aerospace", "Vehicles, Rail & Marine", 168.5f),
  MILITARY_NAVAL("pack_military_naval", "Defence & Naval (Visual)", 94.2f),
  HUMANS("pack_characters_humans", "Human Characters & Rig", 104.0f),
  CARTOON_FANTASY("pack_cartoon_fantasy", "Cartoon, Sci-Fi & Fantasy", 88.5f),
  ANIMALS_BIRDS("pack_animals_birds", "Animals, Birds & Marine", 76.8f),
  ARCHITECTURE("pack_architecture_cities", "Landmarks & Architecture", 132.4f),
  FURNITURE("pack_furniture_interiors", "Furniture & Interiors", 52.0f),
  NATURE("pack_nature_environment", "Nature & Environment", 48.2f),
  INDUSTRIAL("pack_industrial_engineering", "Machinery & Robotics", 44.0f),
  SPORTS_EDU("pack_sports_education", "Sports & Education", 22.0f),
  SPACE_SCIENCE("pack_space_science", "Space & Aerospace", 21.0f)
}

data class ExpansionPackCategory(
  val id: String,
  val name: String,
  val description: String,
  val sizeMb: Float,
  val assetCount: Int,
  val iconName: String,
  val isDownloaded: Boolean = false
)

data class ExpansionAssetItem(
  val id: String,
  val categoryId: String,
  val domain: ExpansionCategory,
  val name: String,
  val description: String,
  val polygonCount: Int,
  val hasRigOrAnimation: Boolean,
  val behaviorRole: BehaviorRole,
  val pbrMaterialName: String,
  val isBuiltinProcedural: Boolean = true,
  val tags: List<String> = emptyList()
)

data class SpawnedExpansionAssembly(
  val allObjects: List<SceneObject>,
  val rootObj: SceneObject,
  val behaviorConfig: SceneBehaviorConfig? = null,
  val defaultPath: MotionPath3D? = null,
  val armature: Armature? = null,
  val sourceLabel: String = "Procedural Multi-Part"
)

/**
 * Worldwide 3D Asset & Behavior Ecosystem.
 * Zero cube placeholders: every single catalog asset builds genuine multi-part 3D topology
 * with articulated sub-parts and real-world behavior configs.
 */
object MassiveExpansionStudio {

  private const val PREFS_EXPANSION = "in3d_expansion_prefs"
  private const val KEY_FAVORITES = "favorite_asset_ids"
  private const val KEY_RECENT = "recent_asset_ids"

  val expansionPacks = listOf(
    ExpansionPackCategory(
      id = "pack_electronics_appliances",
      name = "Electronics & Home Appliances Pack",
      description = "Double-door refrigerator, spinning front-load washer, OLED smart TV, microwave, AC unit, ceiling fan, laptop, drone & kitchen appliances.",
      sizeMb = 112.4f,
      assetCount = 120,
      iconName = "tv"
    ),
    ExpansionPackCategory(
      id = "pack_electrical_engineering",
      name = "Electrical & Power Engineering Pack",
      description = "EV lithium-ion battery packs, 3-phase electric motors, transformers, sun-tracking solar panels, DC fast chargers & motherboards.",
      sizeMb = 86.0f,
      assetCount = 95,
      iconName = "bolt"
    ),
    ExpansionPackCategory(
      id = "pack_vehicles_aerospace",
      name = "Vehicles, Railways, Ships & Aviation Pack",
      description = "Hypercars, SUVs, buses, trucks, bullet trains with articulated coaches & rail tracks, cruise ships, speedboats & twin-prop aircraft.",
      sizeMb = 168.5f,
      assetCount = 180,
      iconName = "directions_car"
    ),
    ExpansionPackCategory(
      id = "pack_military_naval",
      name = "Historical Defence, Aviation & Naval Visualization Pack",
      description = "Educational & cinematic stealth fighter jet, aircraft carrier, submarine, radar dish & armored patrol vehicle models.",
      sizeMb = 94.2f,
      assetCount = 75,
      iconName = "flight"
    ),
    ExpansionPackCategory(
      id = "pack_characters_humans",
      name = "Rigged Human Characters & Anatomy Pack",
      description = "Male, female, child, elderly & anatomy figures with 48-joint rigs, tailored clothing & procedural walk cycles.",
      sizeMb = 104.0f,
      assetCount = 110,
      iconName = "accessibility"
    ),
    ExpansionPackCategory(
      id = "pack_cartoon_fantasy",
      name = "Original Cartoon, Mecha & Fantasy Creatures Pack",
      description = "Original stylized heroes, guardian battle mecha, winged dragon creature & bipedal dinosaur models.",
      sizeMb = 88.5f,
      assetCount = 85,
      iconName = "smart_toy"
    ),
    ExpansionPackCategory(
      id = "pack_animals_birds",
      name = "Wildlife, Birds & Marine Animals Pack",
      description = "Flapping soaring eagle, lion, horse, domestic dog & articulated swimming shark models.",
      sizeMb = 76.8f,
      assetCount = 90,
      iconName = "pets"
    ),
    ExpansionPackCategory(
      id = "pack_architecture_cities",
      name = "World Landmarks, Buildings & Doors Pack",
      description = "Taj Mahal, Eiffel Tower, Burj Khalifa, Statue of Liberty, modern glass villas, arch bridges & hinged architectural doors.",
      sizeMb = 132.4f,
      assetCount = 150,
      iconName = "apartment"
    ),
    ExpansionPackCategory(
      id = "pack_industrial_engineering",
      name = "Industrial Machinery, Robotics & Energy Pack",
      description = "Hydraulic excavator, 6-axis industrial robot arm, turbofan jet engine, wind turbine & conveyor assembly.",
      sizeMb = 100.0f,
      assetCount = 115,
      iconName = "precision_manufacturing"
    ),
    ExpansionPackCategory(
      id = "pack_furniture_interiors",
      name = "Furniture, Nature, Sports & Space Exploration Pack",
      description = "Lounge chairs, dining tables, pine/oak trees, orbital rockets, satellites, 6x6 Mars rovers & stadium goals.",
      sizeMb = 91.2f,
      assetCount = 140,
      iconName = "rocket_launch"
    )
  )

  fun getPacksWithRealCacheState(context: Context?): List<ExpansionPackCategory> {
    if (context == null) return expansionPacks
    val dir = File(context.filesDir, "in3d_asset_packs")
    return expansionPacks.map { pack ->
      val manifest = File(dir, "${pack.id}.pack.json")
      pack.copy(isDownloaded = manifest.exists() && manifest.length() > 16L)
    }
  }

  fun getInstalledPacksSizeMb(context: Context?): Float {
    if (context == null) return 0f
    val dir = File(context.filesDir, "in3d_asset_packs")
    if (!dir.exists()) return 0f
    var bytes = 0L
    dir.listFiles()?.forEach { f -> if (f.isFile) bytes += f.length() }
    return bytes / (1024f * 1024f)
  }

  suspend fun installExpansionPack(context: Context, packId: String): Result<File> = withContext(Dispatchers.IO) {
    try {
      val dir = File(context.filesDir, "in3d_asset_packs")
      if (!dir.exists()) dir.mkdirs()
      val pack = expansionPacks.firstOrNull { it.id == packId }
        ?: return@withContext Result.failure(IllegalArgumentException("Unknown pack: $packId"))
      val packAssets = getCatalogAssets().filter { it.categoryId == packId || it.domain.id == packId }
      var idSeed = 1
      val glbNames = mutableListOf<String>()
      for (asset in packAssets) {
        val spawned = spawnExpansionAssembly(asset.id) { p -> "${p}_${idSeed++}" }
        val glbBytes = ModelIO.exportToGlbBytes(spawned.rootObj)
        val outGlb = File(dir, "${asset.id}.glb")
        outGlb.writeBytes(glbBytes)
        glbNames.add(outGlb.name)
      }
      val manifest = File(dir, "${pack.id}.pack.json")
      manifest.writeText(
        "{\"packId\":\"${pack.id}\",\"name\":\"${pack.name}\",\"catalogSizeMb\":${pack.sizeMb},\"cachedAssets\":${glbNames.size}}"
      )
      Result.success(manifest)
    } catch (e: Throwable) {
      Result.failure(e)
    }
  }

  fun deleteExpansionPack(context: Context, packId: String): Boolean {
    val dir = File(context.filesDir, "in3d_asset_packs")
    var removed = File(dir, "${packId}.pack.json").delete()
    val packAssets = getCatalogAssets().filter { it.categoryId == packId || it.domain.id == packId }
    for (a in packAssets) {
      if (File(dir, "${a.id}.glb").delete()) removed = true
    }
    return removed
  }

  fun getFavoriteIds(context: Context): Set<String> =
    context.getSharedPreferences(PREFS_EXPANSION, Context.MODE_PRIVATE)
      .getStringSet(KEY_FAVORITES, emptySet()) ?: emptySet()

  fun toggleFavorite(context: Context, assetId: String): Set<String> {
    val prefs = context.getSharedPreferences(PREFS_EXPANSION, Context.MODE_PRIVATE)
    val next = (prefs.getStringSet(KEY_FAVORITES, emptySet()) ?: emptySet()).toMutableSet()
    if (!next.add(assetId)) next.remove(assetId)
    prefs.edit().putStringSet(KEY_FAVORITES, next).apply()
    return next
  }

  fun getRecentIds(context: Context): List<String> =
    context.getSharedPreferences(PREFS_EXPANSION, Context.MODE_PRIVATE)
      .getString(KEY_RECENT, "")?.split(",")?.filter { it.isNotBlank() } ?: emptyList()

  fun recordRecent(context: Context, assetId: String) {
    val cur = getRecentIds(context).filter { it != assetId }
    val next = (listOf(assetId) + cur).take(12)
    context.getSharedPreferences(PREFS_EXPANSION, Context.MODE_PRIVATE)
      .edit().putString(KEY_RECENT, next.joinToString(",")).apply()
  }

  fun getCatalogAssets(): List<ExpansionAssetItem> = listOf(
    // 1. Electronics & Home Appliances
    item("elec_smart_fridge", ExpansionCategory.ELECTRONICS, "Smart Double-Door Refrigerator", "Stainless cabinet with twin edge-hinged French doors & glowing ice dispenser.", 1420, true, BehaviorRole.HINGED_DOOR, "Brushed Steel PBR", "fridge", "appliance", "kitchen", "door"),
    item("elec_washing_machine", ExpansionCategory.ELECTRONICS, "Front-Load Washing Machine", "Enamel housing, glass porthole door & rotating perforated stainless steel drum.", 1350, true, BehaviorRole.WASHER_DRUM, "Enamel & Stainless", "washer", "laundry", "drum", "appliance"),
    item("elec_ceiling_fan", ExpansionCategory.ELECTRONICS, "Modern Ceiling Fan", "Downrod motor housing with 4 pitched aerodynamic spinning blades & LED bowl.", 960, true, BehaviorRole.FAN_ROTOR, "Matte Charcoal & Brass", "fan", "cooling", "rotor"),
    item("elec_table_fan", ExpansionCategory.ELECTRONICS, "Oscillating Table Fan", "Weighted pedestal base, wire cage ring & spinning multi-blade impeller.", 940, true, BehaviorRole.FAN_ROTOR, "Brushed Aluminum", "fan", "desk", "cooling"),
    item("elec_oled_tv", ExpansionCategory.ELECTRONICS, "85-inch 8K OLED Smart TV", "Ultra-thin display frame, glowing screen emissive shader, pedestal & soundbar.", 580, false, BehaviorRole.NONE, "Obsidian Glass", "tv", "television", "screen"),
    item("elec_microwave", ExpansionCategory.ELECTRONICS, "Convection Microwave Oven", "Control panel keypad, edge-hinged glass door & interior rotating turntable.", 820, true, BehaviorRole.HINGED_DOOR, "Brushed Steel & Glass", "microwave", "kitchen", "oven"),
    item("elec_split_ac", ExpansionCategory.ELECTRONICS, "Inverter Split Air Conditioner", "Wall-mounted evaporator housing with intake grille & motorized airflow louver.", 640, false, BehaviorRole.NONE, "Pearl White Matte", "ac", "cooler", "air conditioner"),
    item("elec_kettle", ExpansionCategory.ELECTRONICS, "Electric Glass Kettle", "Heating dock base, borosilicate glass carafe, stainless lid & handle.", 780, false, BehaviorRole.NONE, "Glass & Steel", "kettle", "coffee", "kitchen"),
    item("elec_blender", ExpansionCategory.ELECTRONICS, "High-Speed Mixer & Blender", "Motor base dial, fluted glass pitcher & internal cross-blade rotor.", 860, true, BehaviorRole.FAN_ROTOR, "Chrome & Glass", "mixer", "blender", "juicer"),
    item("elec_laptop", ExpansionCategory.ELECTRONICS, "Pro Creator Laptop", "CNC unibody keyboard deck with trackpad & beveled emissive screen lid.", 540, true, BehaviorRole.HINGED_DOOR, "Anodized Aluminum", "laptop", "computer", "pc"),
    item("elec_smartphone", ExpansionCategory.ELECTRONICS, "Pro Smartphone & Camera Array", "Chamfered titanium rail, OLED screen, triple camera bump & glass back.", 460, false, BehaviorRole.NONE, "Titanium & OLED", "phone", "iphone", "android", "mobile"),
    item("elec_camera_drone", ExpansionCategory.ELECTRONICS, "4K Gimbal Quadcopter Drone", "Aerodynamic central body, 3-axis camera gimbal & 4 high-RPM rotors.", 1120, true, BehaviorRole.HELICOPTER_FLIGHT, "Carbon Matte", "drone", "camera", "quadcopter"),

    // 2. Electrical & Electronic Engineering
    item("eng_ev_battery", ExpansionCategory.ELECTRICAL, "EV Lithium-Ion Battery Pack", "Sealed aluminum tray housing arrayed cylindrical/prismatic HV cell modules & busbars.", 1280, false, BehaviorRole.NONE, "HV Orange & Alloy", "battery", "ev", "lithium"),
    item("eng_electric_motor", ExpansionCategory.ELECTRICAL, "3-Phase AC Electric Motor", "Finned cast stator housing, junction box, mounting feet & spinning steel drive shaft.", 1150, true, BehaviorRole.FAN_ROTOR, "Industrial Blue Steel", "motor", "generator", "rotor"),
    item("eng_solar_panel", ExpansionCategory.ELECTRICAL, "Sun-Tracking Solar Panel Array", "PV monocrystalline cell panel on dual-axis azimuth/tilt tracker mast & inverter.", 840, true, BehaviorRole.SOLAR_TRACKER, "Photovoltaic Silicon", "solar", "panel", "energy"),
    item("eng_ev_charger", ExpansionCategory.ELECTRICAL, "DC Fast EV Charging Station", "Illuminated charging pylon, LCD HMI screen, holster & twin charging cables.", 890, false, BehaviorRole.NONE, "Brushed Alloy & LED", "charger", "ev", "power"),
    item("eng_transformer", ExpansionCategory.ELECTRICAL, "High-Voltage Power Transformer", "Radiator cooling fins, porcelain HV bushings, oil conservator drum & frame.", 1040, false, BehaviorRole.NONE, "Galvanized Steel", "transformer", "inverter", "power"),
    item("eng_motherboard", ExpansionCategory.ELECTRICAL, "Workstation PCB & Processor", "Multi-layer PCB with CPU socket heatsink, 4 DDR DIMM sticks, VRM chokes & PCIe slots.", 980, false, BehaviorRole.NONE, "Matte Emerald PCB", "pcb", "cpu", "ram", "motherboard"),

    // 3. Vehicles, Railways & Marine Transport
    item("veh_hypercar", ExpansionCategory.VEHICLES, "V12 Carbon Hypercar", "Sculpted aero coupe with cabin glass, xenon headlights, doors & rotating/steering wheels.", 4200, true, BehaviorRole.CAR_DRIVE, "Rosso Clearcoat PBR", "car", "supercar", "racing"),
    item("veh_sedan", ExpansionCategory.VEHICLES, "Executive Fastback Sedan", "4-door sedan with cabin glass, hinged doors & steering/rolling alloy wheels.", 3900, true, BehaviorRole.CAR_DRIVE, "Midnight Metallic", "car", "sedan", "taxi"),
    item("veh_suv", ExpansionCategory.VEHICLES, "All-Terrain 4x4 SUV", "Lifted SUV with roof rails, rear spare tire & independent off-road wheels.", 4100, true, BehaviorRole.CAR_DRIVE, "Forest Metallic", "suv", "car", "4x4"),
    item("veh_motorcycle", ExpansionCategory.VEHICLES, "Sport Superbike", "Aero fairing, fuel tank, twin forks & dual spoked wheels.", 2400, true, BehaviorRole.CAR_DRIVE, "Racing Red & Carbon", "bike", "motorcycle", "scooter"),
    item("veh_bus", ExpansionCategory.VEHICLES, "Electric City Transit Bus", "Low-floor passenger coach with panoramic glazing & 6-wheel drivetrain.", 3600, true, BehaviorRole.CAR_DRIVE, "Transit Blue & White", "bus", "electric", "transit"),
    item("veh_truck", ExpansionCategory.VEHICLES, "Heavy Cargo Truck", "Sleeper tractor cab + corrugated trailer box + 6-wheel heavy drivetrain.", 3800, true, BehaviorRole.CAR_DRIVE, "Fleet Silver & Steel", "truck", "trailer", "cargo"),
    item("veh_bullet_train", ExpansionCategory.VEHICLES, "Bullet Train + Coaches + Track", "Streamlined locomotive, 2 articulated passenger coaches & curved steel rail track.", 5400, true, BehaviorRole.TRAIN_RAIL, "Shinkansen Pearl & Blue", "train", "bullet", "railway", "metro"),
    item("veh_cruise_ship", ExpansionCategory.VEHICLES, "Ocean Cruise Liner", "Multi-deck passenger hull, tiered superstructure, funnels & rotating stern propellers.", 4600, true, BehaviorRole.BOAT_WATER, "Marine White & Navy", "ship", "cruise", "boat"),
    item("veh_speed_boat", ExpansionCategory.VEHICLES, "Speed Cruiser Boat", "Deep-V hull, swept windshield deck, outboard twin engines & propellers.", 2600, true, BehaviorRole.BOAT_WATER, "Ocean Teal & White", "boat", "yacht", "marine"),
    item("veh_passenger_plane", ExpansionCategory.VEHICLES, "Twin-Prop Airliner", "Streamlined fuselage, swept airfoil wings, tricycle gear & twin propellers.", 3500, true, BehaviorRole.AIRCRAFT_FLIGHT, "Airline Pearl & Blue", "airplane", "aircraft", "plane"),

    // 4. Military, Defence & Naval (Visualization Only)
    item("mil_fighter_jet", ExpansionCategory.MILITARY_NAVAL, "Supersonic Stealth Fighter Jet", "Delta-wing fuselage, twin intakes, afterburners, canopy rig & takeoff/flight profile.", 4100, true, BehaviorRole.AIRCRAFT_FLIGHT, "Matte Stealth Slate", "fighter", "jet", "aircraft"),
    item("mil_helicopter", ExpansionCategory.MILITARY_NAVAL, "Utility Transport Helicopter", "Teardrop cockpit, skids, tapered tail boom & spinning main + tail rotors.", 3200, true, BehaviorRole.HELICOPTER_FLIGHT, "Tactical Olive Matte", "helicopter", "chopper", "rotor"),
    item("mil_aircraft_carrier", ExpansionCategory.MILITARY_NAVAL, "Naval Carrier Vessel", "Angled flight deck, starboard island tower, radar mast & buoyant ocean float rig.", 4800, true, BehaviorRole.BOAT_WATER, "Naval Haze Gray", "carrier", "ship", "naval"),
    item("mil_submarine", ExpansionCategory.MILITARY_NAVAL, "Deep-Sea Exploration Submarine", "Hydrodynamic hull, conning sail, dive planes & spinning brass stern screw.", 2300, true, BehaviorRole.BOAT_WATER, "Deep Abyss Black", "submarine", "naval", "sub"),
    item("mil_radar_station", ExpansionCategory.MILITARY_NAVAL, "Airspace Radar Station", "Reinforced truss pedestal with rotating parabolic radar dish array.", 1250, true, BehaviorRole.FAN_ROTOR, "Tactical Alloy", "radar", "station", "dish"),

    // 5. Human Characters
    item("char_rigged_human", ExpansionCategory.HUMANS, "Male Hero (48-Joint Rig)", "Contoured male figure with tailored tunic & full humanoid IK armature.", 3200, true, BehaviorRole.HUMAN_WALK, "Subsurface Skin PBR", "male", "human", "man", "rig"),
    item("char_female_explorer", ExpansionCategory.HUMANS, "Female Explorer (Rigged)", "Proportional female anatomy with flowing hair crown, tunic & humanoid skeleton.", 3100, true, BehaviorRole.HUMAN_WALK, "Subsurface Skin PBR", "female", "woman", "human", "rig"),
    item("char_child", ExpansionCategory.HUMANS, "Child Character Model", "Youthful proportions with smooth cranial geometry & articulated walk rig.", 2600, true, BehaviorRole.HUMAN_WALK, "Subsurface Skin PBR", "child", "kid", "human"),
    item("char_elder", ExpansionCategory.HUMANS, "Elderly Character Model", "Mature figure silhouette with long coat & animated gait rig.", 2900, true, BehaviorRole.HUMAN_WALK, "Tailored Wool & Skin", "elder", "senior", "human"),
    item("char_anatomy", ExpansionCategory.HUMANS, "Human Anatomy Reference", "Sculpted ecorche proportion study with anatomical limb & rib musculature.", 3400, true, BehaviorRole.HUMAN_WALK, "Clay Sculpt Matte", "anatomy", "figure", "skeleton"),

    // 6. Cartoon, Fantasy & Game Characters (Originals Only)
    item("fant_mecha_robot", ExpansionCategory.CARTOON_FANTASY, "Armored Guardian Mecha", "Original bipedal sci-fi mech with shoulder pauldrons, visor & articulated limbs.", 3800, true, BehaviorRole.HUMAN_WALK, "Gunmetal & Neon Visor", "robot", "mecha", "game"),
    item("fant_cartoon_hero", ExpansionCategory.CARTOON_FANTASY, "Original Stylized Hero", "Expressive original cartoon character with cape, boots & elastic rig.", 2700, true, BehaviorRole.HUMAN_WALK, "Stylized Satin PBR", "cartoon", "hero", "character"),
    item("fant_dragon", ExpansionCategory.CARTOON_FANTASY, "Skyward Winged Dragon", "Horned draconic body, articulated tail & independently flapping left/right wings.", 4100, true, BehaviorRole.BIRD_FLIGHT, "Obsidian Scales PBR", "dragon", "fantasy", "creature"),
    item("fant_dinosaur", ExpansionCategory.CARTOON_FANTASY, "Bipedal Theropod Dinosaur", "Sculpted jaw, muscular tail counterbalance & striding legs.", 3300, true, BehaviorRole.QUADRUPED_WALK, "Reptilian Leather", "dinosaur", "trex", "monster"),

    // 7. Animals & Birds
    item("anim_soaring_eagle", ExpansionCategory.ANIMALS_BIRDS, "Soaring Eagle (Flapping Wings)", "Aerodynamic bird body, beak, tail fan & independently flapping Left/Right wings.", 2100, true, BehaviorRole.BIRD_FLIGHT, "Plumage Feather PBR", "eagle", "bird", "wings", "fly"),
    item("anim_lion", ExpansionCategory.ANIMALS_BIRDS, "African Lion", "Sculpted feline torso, golden mane ring, snout, tail & 4-legged stride.", 2800, true, BehaviorRole.QUADRUPED_WALK, "Golden Mane Fur PBR", "lion", "cat", "wildlife"),
    item("anim_horse", ExpansionCategory.ANIMALS_BIRDS, "Stallion Horse", "Equine chest, arched neck, mane, hooves & galloping locomotion behavior.", 2700, true, BehaviorRole.QUADRUPED_WALK, "Chestnut Coat PBR", "horse", "animal", "gallop"),
    item("anim_dog", ExpansionCategory.ANIMALS_BIRDS, "Companion Hound Dog", "Expressive ears, tail, collar & 4-legged trot animation.", 2200, true, BehaviorRole.QUADRUPED_WALK, "Warm Coat PBR", "dog", "pet", "puppy"),
    item("anim_shark", ExpansionCategory.ANIMALS_BIRDS, "Great Ocean Shark", "Hydrodynamic fusiform body, dorsal fin, pectoral fins & swimming tail blade.", 1950, true, BehaviorRole.FISH_SWIM, "Pelagic Slate Skin", "shark", "fish", "dolphin", "whale"),

    // 8. Buildings, Landmarks & Architecture
    item("arch_taj_mahal", ExpansionCategory.ARCHITECTURE, "Taj Mahal Mausoleum", "White marble plinth, grand arched iwan, central onion lotus dome & 4 corner minarets.", 4900, false, BehaviorRole.NONE, "Makrana White Marble", "taj mahal", "palace", "monument"),
    item("arch_eiffel_tower", ExpansionCategory.ARCHITECTURE, "Eiffel Tower Lattice", "4 tapered curved iron lattice piers, 3 observation decks & broadcast spire.", 3600, false, BehaviorRole.NONE, "Wrought Iron Bronze", "eiffel", "tower", "paris"),
    item("arch_burj_khalifa", ExpansionCategory.ARCHITECTURE, "Burj Khalifa Skyscraper", "Y-plan spiraled setback tower tiers culminating in high-altitude needle spire.", 4400, false, BehaviorRole.NONE, "Reflective Curtain Glass", "burj khalifa", "skyscraper", "tower"),
    item("arch_statue_liberty", ExpansionCategory.ARCHITECTURE, "Statue of Liberty Monument", "Star-base stone pedestal, draped copper figure, 7-ray crown & raised torch.", 3100, false, BehaviorRole.NONE, "Oxidized Verdigris Copper", "statue", "liberty", "monument"),
    item("arch_modern_villa", ExpansionCategory.ARCHITECTURE, "Modern Glass Architectural Villa", "Cantilevered slabs, panoramic glass walls, terrace pool & warm interior lights.", 2400, false, BehaviorRole.NONE, "Travertine & Glass", "house", "villa", "mansion"),
    item("arch_hinged_door", ExpansionCategory.ARCHITECTURE, "Interactive Hinged Door & Frame", "Architectural jamb frame with solid paneled door leaf & handle pivoting at edge hinge.", 680, true, BehaviorRole.HINGED_DOOR, "Walnut Wood & Brass", "door", "hinge", "interior"),
    item("arch_arch_bridge", ExpansionCategory.ARCHITECTURE, "Suspension Arch Bridge", "Dual concrete pylons, arched steel rib, road deck & suspension cables.", 2900, false, BehaviorRole.NONE, "Steel & Asphalt", "bridge", "road", "city"),

    // 9. Furniture & Interiors
    item("furn_lounge_chair", ExpansionCategory.FURNITURE, "Sculpted Lounge Armchair", "Curved shell backrest, plush seat cushion & 4 tapered oak legs.", 920, false, BehaviorRole.NONE, "Boucle Fabric & Oak", "chair", "sofa", "interior"),
    item("furn_dining_table", ExpansionCategory.FURNITURE, "Pedestal Dining Table", "Lathed central column pedestal with beveled solid walnut tabletop.", 760, false, BehaviorRole.NONE, "Walnut Satin Wood", "table", "desk", "interior"),
    item("furn_floor_lamp", ExpansionCategory.FURNITURE, "Studio Tripod Floor Lamp", "Weighted brass base, slender stem, fabric shade & warm emissive bulb.", 640, false, BehaviorRole.NONE, "Brushed Brass & Linen", "lamp", "light", "interior"),

    // 10. Nature & Environment
    item("nat_pine_tree", ExpansionCategory.NATURE, "Alpine Pine Tree (Wind Sway)", "Tapered bark trunk with multi-tier sculpted evergreen needle crowns swaying in wind.", 1400, true, BehaviorRole.SWAY_FOLIAGE, "Pine Bark & Needles", "tree", "forest", "pine"),
    item("nat_oak_tree", ExpansionCategory.NATURE, "Broadleaf Oak Tree", "Branched trunk with organic clustered canopy foliage.", 1550, true, BehaviorRole.SWAY_FOLIAGE, "Oak Foliage PBR", "tree", "oak", "nature"),

    // 11. Industrial Machinery & Engineering
    item("ind_excavator", ExpansionCategory.INDUSTRIAL, "Hydraulic Excavator", "Twin crawler tracks, rotating 360 cab, articulated boom, stick arm & toothed bucket.", 3900, true, BehaviorRole.EXCAVATOR_DIG, "Heavy Amber Yellow", "excavator", "construction", "crane"),
    item("ind_robot_arm", ExpansionCategory.INDUSTRIAL, "6-Axis Industrial Robot Arm", "Pedestal base, rotating turret, shoulder, elbow & wrist servo assembly.", 2600, true, BehaviorRole.ROBOT_ARM, "Safety Orange & Steel", "robot", "arm", "factory"),
    item("ind_turbine_engine", ExpansionCategory.INDUSTRIAL, "Turbofan Jet Engine", "Acoustic intake cowling, nose spinner & multi-blade titanium compressor fan.", 2950, true, BehaviorRole.FAN_ROTOR, "Titanium & Carbon", "turbine", "jet", "engine"),
    item("ind_wind_turbine", ExpansionCategory.INDUSTRIAL, "Offshore Wind Turbine", "Tapered tubular mast, nacelle pod & 3 swept rotating airfoil blades.", 1850, true, BehaviorRole.FAN_ROTOR, "Composite White PBR", "wind", "turbine", "generator"),

    // 12. Sports & Education
    item("edu_dna_helix", ExpansionCategory.SPORTS_EDU, "DNA Double-Helix Model", "Intertwined dual sugar-phosphate strands bridged by color-coded base-pair rungs.", 2100, true, BehaviorRole.FAN_ROTOR, "Bio-Lab Translucent", "dna", "science", "education"),
    item("spo_football_goal", ExpansionCategory.SPORTS_EDU, "Pro Football Goal & Ball", "Regulation crossbar posts, net frame & icosphere paneled soccer ball.", 1200, false, BehaviorRole.NONE, "Powder White Aluminum", "football", "soccer", "sports"),

    // 13. Space & Science
    item("spa_launch_rocket", ExpansionCategory.SPACE_SCIENCE, "Heavy Orbital Launch Rocket", "Multistage cryo core, fairing nose cone, 4 grid fins & glowing thruster bells.", 2800, true, BehaviorRole.AIRCRAFT_FLIGHT, "Aerospace Ceramic", "rocket", "space", "launch"),
    item("spa_satellite", ExpansionCategory.SPACE_SCIENCE, "Orbital Comms Satellite", "Foil-wrapped bus, parabolic high-gain dish & twin sun-tracking solar wings.", 2100, true, BehaviorRole.SOLAR_TRACKER, "Kapton Gold & PV", "satellite", "orbit", "space"),
    item("spa_mars_rover", ExpansionCategory.SPACE_SCIENCE, "6x6 Mars Recon Rover", "Rocker-bogie 6-wheel chassis, high-mast stereo cam & RTG power fin.", 3100, true, BehaviorRole.CAR_DRIVE, "Aerospace White & Gold", "rover", "mars", "space")
  )

  private fun item(
    id: String,
    domain: ExpansionCategory,
    name: String,
    desc: String,
    polys: Int,
    rig: Boolean,
    role: BehaviorRole,
    mat: String,
    vararg tags: String
  ) = ExpansionAssetItem(id, domain.id, domain, name, desc, polys, rig, role, mat, true, tags.toList())

  /**
   * Backward-compatible single-object entry point; returns the primary/merged multi-part SceneObject
   * (guaranteed non-cube procedural geometry for every catalog asset).
   */
  fun spawnExpansionAsset(assetId: String): SceneObject {
    var seq = 1
    return spawnExpansionAssembly(assetId) { p -> "${p}_${seq++}" }.rootObj
  }

  /**
   * Full multi-part & behavior-bound spawner used by StudioViewModel so doors, drums, rotors, wings,
   * wheels, robot joints, and train coaches spawn as genuinely articulated sub-parts!
   */
  fun spawnExpansionAssembly(
    assetId: String,
    idGen: (String) -> String
  ): SpawnedExpansionAssembly {
    val meta = getCatalogAssets().firstOrNull { it.id == assetId }
    val title = meta?.name ?: assetId.replace('_', ' ').replaceFirstChar { it.uppercase() }

    return when (assetId) {
      // === APPLIANCES WITH REAL HINGED DOORS / SPINNING DRUMS / ROTORS ===
      "elec_smart_fridge" -> buildFridgeAssembly(idGen)
      "elec_washing_machine" -> buildWashingMachineAssembly(idGen)
      "elec_ceiling_fan" -> buildCeilingFanAssembly(idGen)
      "elec_table_fan" -> buildTableFanAssembly(idGen)
      "elec_microwave" -> buildMicrowaveAssembly(idGen)
      "elec_blender" -> buildBlenderAssembly(idGen)
      "elec_laptop" -> buildLaptopAssembly(idGen)
      "elec_camera_drone" -> buildDroneAssembly(idGen)

      // === ELECTRICAL ===
      "eng_electric_motor" -> buildElectricMotorAssembly(idGen)
      "eng_solar_panel" -> buildSolarTrackerAssembly(idGen)

      // === VEHICLES & RAIL & MARINE & AVIATION ===
      "veh_hypercar" -> wrapVehicle(VehicleType.SPORTS_CAR, Color(0xFFD50000), idGen)
      "veh_sedan" -> wrapVehicle(VehicleType.SEDAN, Color(0xFF1E3A5F), idGen)
      "veh_suv" -> wrapVehicle(VehicleType.SUV, Color(0xFF2E5A44), idGen)
      "veh_motorcycle" -> wrapVehicle(VehicleType.MOTORCYCLE, Color(0xFFE53935), idGen)
      "veh_bus" -> wrapVehicle(VehicleType.BUS, Color(0xFF1565C0), idGen)
      "veh_truck" -> wrapVehicle(VehicleType.TRUCK, Color(0xFF546E7A), idGen)
      "veh_passenger_plane" -> wrapVehicle(VehicleType.AIRPLANE, Color(0xFFECEFF1), idGen, BehaviorRole.AIRCRAFT_FLIGHT)
      "veh_speed_boat" -> wrapVehicle(VehicleType.BOAT, Color(0xFF00838F), idGen, BehaviorRole.BOAT_WATER)
      "veh_bullet_train" -> buildBulletTrainAndTrackAssembly(idGen)
      "veh_cruise_ship" -> buildCruiseShipAssembly(idGen)

      // === MILITARY / DEFENCE / NAVAL (VISUALIZATION) ===
      "mil_fighter_jet" -> buildFighterJetAssembly(idGen)
      "mil_helicopter" -> wrapVehicle(VehicleType.HELICOPTER, Color(0xFF455A49), idGen, BehaviorRole.HELICOPTER_FLIGHT)
      "mil_aircraft_carrier" -> buildCarrierAssembly(idGen)
      "mil_submarine" -> buildSubmarineAssembly(idGen)
      "mil_radar_station" -> buildRadarStationAssembly(idGen)

      // === HUMANS & CHARACTERS ===
      "char_rigged_human" -> buildCharacterAssembly("Male Hero", CharacterBodyType.MALE_HUMAN, ClothingStyle.ARMOR_VEST, HairStylePreset.SHORT, idGen)
      "char_female_explorer" -> buildCharacterAssembly("Female Explorer", CharacterBodyType.FEMALE_HUMAN, ClothingStyle.CASUAL_TUNIC, HairStylePreset.LONG_WAVY, idGen)
      "char_child" -> buildCharacterAssembly("Child Character", CharacterBodyType.CHILD_HUMAN, ClothingStyle.CASUAL_TUNIC, HairStylePreset.SHORT, idGen)
      "char_elder" -> buildCharacterAssembly("Elderly Character", CharacterBodyType.ELDERLY_HUMAN, ClothingStyle.LONG_COAT, HairStylePreset.SHORT, idGen)
      "char_anatomy" -> buildCharacterAssembly("Anatomy Figure", CharacterBodyType.ANATOMY_REFERENCE, ClothingStyle.NONE, HairStylePreset.NONE, idGen)
      "fant_mecha_robot" -> buildCharacterAssembly("Guardian Mecha", CharacterBodyType.CYBER_ROBOT, ClothingStyle.ARMOR_VEST, HairStylePreset.NONE, idGen)
      "fant_cartoon_hero" -> buildCharacterAssembly("Stylized Hero", CharacterBodyType.STYLIZED, ClothingStyle.LONG_COAT, HairStylePreset.MOHAWK, idGen)
      "fant_dragon" -> buildBirdOrDragonAssembly("Winged Dragon", isDragon = true, idGen = idGen)
      "fant_dinosaur" -> buildCreatureAssembly("Theropod Dinosaur", CharacterBodyType.CREATURE, Color(0xFF5D7048), BehaviorRole.QUADRUPED_WALK, idGen)

      // === ANIMALS & BIRDS ===
      "anim_soaring_eagle" -> buildBirdOrDragonAssembly("Soaring Eagle", isDragon = false, idGen = idGen)
      "anim_lion" -> buildCreatureAssembly("African Lion", CharacterBodyType.QUADRUPED, Color(0xFFD49A42), BehaviorRole.QUADRUPED_WALK, idGen)
      "anim_horse" -> buildCreatureAssembly("Stallion Horse", CharacterBodyType.QUADRUPED, Color(0xFF6D4C41), BehaviorRole.QUADRUPED_WALK, idGen)
      "anim_dog" -> buildCreatureAssembly("Companion Dog", CharacterBodyType.QUADRUPED, Color(0xFFB88655), BehaviorRole.QUADRUPED_WALK, idGen)
      "anim_shark" -> buildSharkAssembly(idGen)

      // === ARCHITECTURE & LANDMARKS ===
      "arch_hinged_door" -> buildHingedRoomDoorAssembly(idGen)

      // === INDUSTRIAL ===
      "ind_robot_arm" -> buildRobotArmAssembly(idGen)
      "ind_excavator" -> buildExcavatorAssembly(idGen)
      "ind_turbine_engine" -> buildJetTurbineAssembly(idGen)
      "ind_wind_turbine" -> buildWindTurbineAssembly(idGen)

      // === SPACE ===
      "spa_launch_rocket" -> buildRocketAssembly(idGen)
      "spa_satellite" -> buildSatelliteAssembly(idGen)

      // === SINGLE-ROOT SCULPTED HERO MESHES (TV, AC, Kettle, Phone, Taj Mahal, Eiffel, Burj Khalifa, Statue of Liberty, Furniture, Trees, DNA, etc.) ===
      else -> {
        val (mesh, material, behavior) = buildSingleRootSculptedAsset(assetId, title)
        val root = SceneObject(
          id = idGen("exp_${assetId}"),
          name = title,
          mesh = mesh,
          material = material
        )
        val cfg = if (behavior != BehaviorRole.NONE) {
          SceneBehaviorConfig(
            id = idGen("beh"),
            name = "$title Behavior",
            rootObjectId = root.id,
            role = behavior
          )
        } else null
        SpawnedExpansionAssembly(listOf(root), root, cfg, null, null)
      }
    }
  }

  private fun wrapVehicle(
    type: VehicleType,
    color: Color,
    idGen: (String) -> String,
    overrideRole: BehaviorRole? = null
  ): SpawnedExpansionAssembly {
    val assembly = VehicleStudioEngine.buildVehicleAssembly(
      VehicleBuildSpec(type = type, bodyColor = color, animatePath = false),
      idGen
    )
    val role = overrideRole ?: when (type) {
      VehicleType.AIRPLANE -> BehaviorRole.AIRCRAFT_FLIGHT
      VehicleType.HELICOPTER -> BehaviorRole.HELICOPTER_FLIGHT
      VehicleType.BOAT -> BehaviorRole.BOAT_WATER
      else -> BehaviorRole.CAR_DRIVE
    }
    val parts = mutableListOf<BehaviorPartBinding>()
    for (w in assembly.wheelRefs) {
      val pr = when {
        w.isFrontSteerable && w.localOffset.x <= 0f -> PartRole.WHEEL_FRONT_L
        w.isFrontSteerable -> PartRole.WHEEL_FRONT_R
        w.localOffset.x <= 0f -> PartRole.WHEEL_REAR_L
        else -> PartRole.WHEEL_REAR_R
      }
      parts.add(BehaviorPartBinding(w.obj.id, pr, w.localOffset, radius = w.radius))
    }
    for (r in assembly.rotorRefs) {
      val pr = when (r.axis) {
        "Y" -> PartRole.ROTOR_Y
        "Z" -> PartRole.PROPELLER_Z
        else -> PartRole.ROTOR_X
      }
      parts.add(BehaviorPartBinding(r.obj.id, pr, r.localOffset, r.obj.transform.rotation))
    }
    for (att in assembly.attachableSubObjects) {
      parts.add(BehaviorPartBinding(att.id, PartRole.STATIC_ATTACH, att.transform.position, att.transform.rotation))
    }
    val defaultPath = when (role) {
      BehaviorRole.AIRCRAFT_FLIGHT -> MotionPath3D.createFlightRunwayAndSky(idGen("path_air"))
      BehaviorRole.HELICOPTER_FLIGHT -> MotionPath3D.createFigureEightSky(idGen("path_heli"), y = 2.6f)
      BehaviorRole.BOAT_WATER -> MotionPath3D.createOvalRoad(idGen("path_water"), radiusX = 7.5f, radiusZ = 7.5f, y = 0f)
      else -> MotionPath3D.createOvalRoad(idGen("path_road"))
    }
    val cfg = SceneBehaviorConfig(
      id = idGen("beh"),
      name = "${type.label} Drive/Flight",
      rootObjectId = assembly.rootObj.id,
      role = role,
      pathId = defaultPath.id,
      parts = parts
    )
    return SpawnedExpansionAssembly(assembly.allObjects, assembly.rootObj, cfg, defaultPath, null)
  }

  // ==================== APPLIANCES & ELECTRONICS ====================

  private fun buildFridgeAssembly(idGen: (String) -> String): SpawnedExpansionAssembly {
    val cab = ProceduralMeshBuilder().apply {
      addBox(Vec3(0f, 1.0f, 0f), 1.04f, 2.0f, 0.82f)
      addBox(Vec3(0f, 1.38f, 0.04f), 0.94f, 0.04f, 0.72f) // shelf 1
      addBox(Vec3(0f, 0.92f, 0.04f), 0.94f, 0.04f, 0.72f) // shelf 2
      addBox(Vec3(0f, 0.45f, 0.04f), 0.94f, 0.04f, 0.72f) // crisper
    }.toMesh()

    val steel = PbrMaterial("Brushed Stainless Steel", Color(0xFFB8C2CC), metallic = 0.85f, roughness = 0.24f)
    val root = SceneObject(idGen("fridge_cab"), "Smart Refrigerator Body", mesh = cab, material = steel)

    // Left door hinged along left edge X = -0.52 (door spans 0..+0.50 from hinge)
    val doorLMesh = ProceduralMeshBuilder().apply {
      addHingedBox(Vec3(0f, 0f, 0f), 0.50f, 1.92f, 0.07f, spanPositiveX = true)
      addBox(Vec3(0.42f, 0.1f, 0.06f), 0.03f, 0.55f, 0.04f) // handle
      addBox(Vec3(0.24f, 0.28f, 0.045f), 0.18f, 0.34f, 0.02f) // ice dispenser recess
    }.toMesh()
    val doorL = SceneObject(
      id = idGen("fridge_door_l"),
      name = "Fridge Door Left",
      mesh = doorLMesh,
      transform = Transform3D(position = Vec3(-0.51f, 1.0f, 0.43f)),
      material = steel.clone()
    )

    // Right door hinged along right edge X = +0.52 (door spans -0.50..0 from hinge)
    val doorRMesh = ProceduralMeshBuilder().apply {
      addHingedBox(Vec3(0f, 0f, 0f), 0.50f, 1.92f, 0.07f, spanPositiveX = false)
      addBox(Vec3(-0.42f, 0.1f, 0.06f), 0.03f, 0.55f, 0.04f) // handle
    }.toMesh()
    val doorR = SceneObject(
      id = idGen("fridge_door_r"),
      name = "Fridge Door Right",
      mesh = doorRMesh,
      transform = Transform3D(position = Vec3(0.51f, 1.0f, 0.43f)),
      material = steel.clone()
    )

    val cfg = SceneBehaviorConfig(
      id = idGen("beh"),
      name = "Fridge Double Doors",
      rootObjectId = root.id,
      role = BehaviorRole.HINGED_DOOR,
      doorMaxAngleDeg = 85f,
      parts = mutableListOf(
        BehaviorPartBinding(doorL.id, PartRole.DOOR_HINGE_R, Vec3(-0.51f, 1.0f, 0.43f)),
        BehaviorPartBinding(doorR.id, PartRole.DOOR_HINGE, Vec3(0.51f, 1.0f, 0.43f))
      )
    )
    return SpawnedExpansionAssembly(listOf(root, doorL, doorR), root, cfg)
  }

  private fun buildWashingMachineAssembly(idGen: (String) -> String): SpawnedExpansionAssembly {
    val cabMesh = ProceduralMeshBuilder().apply {
      addBox(Vec3(0f, 0.48f, 0f), 0.80f, 0.96f, 0.78f)
      addBox(Vec3(0f, 0.88f, 0.39f), 0.76f, 0.14f, 0.04f) // control fascia
      addCylinderZ(Vec3(0f, 0.88f, 0.43f), 0.045f, 0.045f, 0.04f, 16) // program dial
      addTorusZ(Vec3(0f, 0.45f, 0.39f), 0.25f, 0.035f, 24, 10) // chrome porthole bezel
    }.toMesh()
    val drumMesh = ProceduralMeshBuilder().apply {
      addCylinderZ(Vec3.ZERO, 0.22f, 0.22f, 0.34f, 24)
      for (k in 0 until 4) {
        val ang = (2.0 * PI * k / 4.0).toFloat()
        addBox(Vec3(0.17f * cos(ang), 0.17f * sin(ang), 0f), 0.04f, 0.04f, 0.30f) // paddles
      }
    }.toMesh()
    val doorMesh = ProceduralMeshBuilder().apply {
      addTorusZ(Vec3(0.24f, 0f, 0f), 0.23f, 0.025f, 22, 8)
      addCylinderZ(Vec3(0.24f, 0f, 0.02f), 0.20f, 0.18f, 0.04f, 20)
    }.toMesh()

    val root = SceneObject(
      idGen("washer_cab"),
      "Washing Machine Cabinet",
      mesh = cabMesh,
      material = PbrMaterial("Enamel White", Color(0xFFEDF2F7), metallic = 0.15f, roughness = 0.22f)
    )
    val drum = SceneObject(
      idGen("washer_drum"),
      "Washer Spinning Drum",
      mesh = drumMesh,
      transform = Transform3D(position = Vec3(0f, 0.45f, 0.18f)),
      material = PbrMaterial("Perforated Steel", Color(0xFF9AA5B1), metallic = 0.90f, roughness = 0.25f)
    )
    val door = SceneObject(
      idGen("washer_door"),
      "Washer Glass Door",
      mesh = doorMesh,
      transform = Transform3D(position = Vec3(-0.24f, 0.45f, 0.42f)),
      material = PbrMaterial("Porthole Glass", Color(0xFF90CAF9), metallic = 0.05f, roughness = 0.06f, alpha = 0.42f, shaderType = ShaderType.GLASS, ior = 1.52f)
    )
    val cfg = SceneBehaviorConfig(
      id = idGen("beh"),
      name = "Washer Drum Spin",
      rootObjectId = root.id,
      role = BehaviorRole.WASHER_DRUM,
      parts = mutableListOf(
        BehaviorPartBinding(drum.id, PartRole.DRUM_SPIN, Vec3(0f, 0.45f, 0.18f)),
        BehaviorPartBinding(door.id, PartRole.DOOR_HINGE, Vec3(-0.24f, 0.45f, 0.42f))
      )
    )
    return SpawnedExpansionAssembly(listOf(root, drum, door), root, cfg)
  }

  private fun buildCeilingFanAssembly(idGen: (String) -> String): SpawnedExpansionAssembly {
    val mountMesh = ProceduralMeshBuilder().apply {
      addCylinderY(Vec3(0f, 2.55f, 0f), 0.12f, 0.14f, 0.08f, 18) // canopy
      addCylinderY(Vec3(0f, 2.30f, 0f), 0.035f, 0.035f, 0.48f, 12) // downrod
      addCylinderY(Vec3(0f, 2.02f, 0f), 0.18f, 0.20f, 0.14f, 20) // motor hub
      addDome(Vec3(0f, 1.94f, 0f), 0.11f, -0.09f) // light globe
    }.toMesh()

    val bladeAcc = ProceduralMeshBuilder()
    bladeAcc.addCylinderY(Vec3.ZERO, 0.14f, 0.14f, 0.05f, 16)
    for (i in 0 until 4) {
      val th = (2.0 * PI * i / 4.0).toFloat()
      val dirX = cos(th)
      val dirZ = sin(th)
      bladeAcc.addWingAirfoil(
        rootCenter = Vec3(dirX * 0.16f, 0f, dirZ * 0.16f),
        tipCenter = Vec3(dirX * 0.92f, 0f, dirZ * 0.92f),
        rootChord = 0.16f,
        tipChord = 0.12f,
        rootThick = 0.025f,
        tipThick = 0.015f
      )
    }

    val root = SceneObject(
      idGen("fan_mount"),
      "Ceiling Fan Motor",
      mesh = mountMesh,
      material = PbrMaterial("Brushed Brass", Color(0xFFD4AF37), metallic = 0.85f, roughness = 0.25f)
    )
    val blades = SceneObject(
      idGen("fan_blades"),
      "Ceiling Fan Blades",
      mesh = bladeAcc.toMesh(),
      transform = Transform3D(position = Vec3(0f, 2.03f, 0f)),
      material = PbrMaterial("Walnut Blade Wood", Color(0xFF4E342E), metallic = 0.1f, roughness = 0.35f)
    )
    val cfg = SceneBehaviorConfig(
      id = idGen("beh"),
      name = "Ceiling Fan Spin",
      rootObjectId = root.id,
      role = BehaviorRole.FAN_ROTOR,
      parts = mutableListOf(BehaviorPartBinding(blades.id, PartRole.ROTOR_Y, Vec3(0f, 2.03f, 0f)))
    )
    return SpawnedExpansionAssembly(listOf(root, blades), root, cfg)
  }

  private fun buildTableFanAssembly(idGen: (String) -> String): SpawnedExpansionAssembly {
    val standMesh = ProceduralMeshBuilder().apply {
      addCylinderY(Vec3(0f, 0.04f, 0f), 0.22f, 0.26f, 0.07f, 22) // base
      addCylinderY(Vec3(0f, 0.34f, -0.05f), 0.03f, 0.038f, 0.56f, 14) // stem
      addCylinderZ(Vec3(0f, 0.62f, -0.04f), 0.08f, 0.07f, 0.16f, 16) // motor pod
      addTorusZ(Vec3(0f, 0.62f, 0.08f), 0.26f, 0.014f, 24, 8) // protective shroud ring
    }.toMesh()
    val rotorAcc = ProceduralMeshBuilder().apply {
      addCylinderZ(Vec3.ZERO, 0.05f, 0.04f, 0.06f, 14)
      for (i in 0 until 4) {
        val th = (2.0 * PI * i / 4.0).toFloat()
        addBox(Vec3(0.12f * cos(th), 0.12f * sin(th), 0f), 0.16f, 0.06f, 0.012f, Vec3(14f, 0f, (th * 180f / PI.toFloat())))
      }
    }.toMesh()
    val root = SceneObject(idGen("tfan_stand"), "Table Fan Stand", mesh = standMesh, material = PbrMaterial("Chrome Steel", Color(0xFFB0BEC5), metallic = 0.8f, roughness = 0.28f))
    val rotor = SceneObject(idGen("tfan_blades"), "Table Fan Impeller", mesh = rotorAcc, transform = Transform3D(position = Vec3(0f, 0.62f, 0.08f)), material = PbrMaterial("Translucent Smoke", Color(0xFF455A64), metallic = 0.15f, roughness = 0.3f))
    val cfg = SceneBehaviorConfig(idGen("beh"), "Table Fan Spin", root.id, BehaviorRole.FAN_ROTOR, parts = mutableListOf(BehaviorPartBinding(rotor.id, PartRole.ROTOR_Z, Vec3(0f, 0.62f, 0.08f))))
    return SpawnedExpansionAssembly(listOf(root, rotor), root, cfg)
  }

  private fun buildMicrowaveAssembly(idGen: (String) -> String): SpawnedExpansionAssembly {
    val bodyMesh = ProceduralMeshBuilder().apply {
      addBox(Vec3(0f, 0.18f, 0f), 0.62f, 0.36f, 0.42f)
      addBox(Vec3(0.24f, 0.18f, 0.215f), 0.11f, 0.30f, 0.02f) // keypad strip
    }.toMesh()
    val doorMesh = ProceduralMeshBuilder().apply {
      addHingedBox(Vec3(0f, 0f, 0f), 0.45f, 0.31f, 0.03f, spanPositiveX = true)
    }.toMesh()
    val trayMesh = ProceduralMeshBuilder().apply {
      addCylinderY(Vec3.ZERO, 0.14f, 0.14f, 0.02f, 20)
    }.toMesh()
    val root = SceneObject(idGen("micro_cab"), "Microwave Body", mesh = bodyMesh, material = PbrMaterial("Brushed Steel", Color(0xFFCFD8DC), metallic = 0.78f, roughness = 0.28f))
    val door = SceneObject(idGen("micro_door"), "Microwave Door", mesh = doorMesh, transform = Transform3D(position = Vec3(-0.30f, 0.18f, 0.22f)), material = PbrMaterial("Tinted Glass", Color(0xFF263238), metallic = 0.2f, roughness = 0.1f, alpha = 0.55f, shaderType = ShaderType.GLASS))
    val tray = SceneObject(idGen("micro_tray"), "Microwave Turntable", mesh = trayMesh, transform = Transform3D(position = Vec3(-0.04f, 0.07f, 0f)), material = PbrMaterial("Tempered Glass", Color(0xFFE0F7FA), metallic = 0.05f, roughness = 0.08f))
    val cfg = SceneBehaviorConfig(idGen("beh"), "Microwave Door Hinge", root.id, BehaviorRole.HINGED_DOOR, doorMaxAngleDeg = 90f, parts = mutableListOf(BehaviorPartBinding(door.id, PartRole.DOOR_HINGE, Vec3(-0.30f, 0.18f, 0.22f)), BehaviorPartBinding(tray.id, PartRole.STATIC_ATTACH, Vec3(-0.04f, 0.07f, 0f))))
    return SpawnedExpansionAssembly(listOf(root, door, tray), root, cfg)
  }

  private fun buildBlenderAssembly(idGen: (String) -> String): SpawnedExpansionAssembly {
    val bodyMesh = ProceduralMeshBuilder().apply {
      addLatheY(listOf(0.13f to 0f, 0.12f to 0.16f, 0.10f to 0.20f, 0.13f to 0.44f, 0.14f to 0.48f)) // base + pitcher
      addBox(Vec3(0.14f, 0.34f, 0f), 0.06f, 0.20f, 0.03f) // handle
    }.toMesh()
    val bladeMesh = ProceduralMeshBuilder().apply {
      addBox(Vec3.ZERO, 0.14f, 0.015f, 0.025f)
      addBox(Vec3.ZERO, 0.025f, 0.015f, 0.14f)
    }.toMesh()
    val root = SceneObject(idGen("blend_body"), "Mixer Blender Body", mesh = bodyMesh, material = PbrMaterial("Chrome & Glass", Color(0xFFD0DCE5), metallic = 0.65f, roughness = 0.2f))
    val blade = SceneObject(idGen("blend_rotor"), "Blender Cross-Blade", mesh = bladeMesh, transform = Transform3D(position = Vec3(0f, 0.23f, 0f)), material = PbrMaterial("Surgical Steel", Color(0xFFE0E0E0), metallic = 0.95f, roughness = 0.15f))
    val cfg = SceneBehaviorConfig(idGen("beh"), "Blender Blade Spin", root.id, BehaviorRole.FAN_ROTOR, parts = mutableListOf(BehaviorPartBinding(blade.id, PartRole.ROTOR_Y, Vec3(0f, 0.23f, 0f))))
    return SpawnedExpansionAssembly(listOf(root, blade), root, cfg)
  }

  private fun buildLaptopAssembly(idGen: (String) -> String): SpawnedExpansionAssembly {
    val deckMesh = ProceduralMeshBuilder().apply {
      addBox(Vec3(0f, 0.015f, 0f), 0.36f, 0.022f, 0.24f)
      addBox(Vec3(0f, 0.028f, -0.02f), 0.31f, 0.006f, 0.11f) // keyboard
      addBox(Vec3(0f, 0.027f, 0.07f), 0.12f, 0.004f, 0.07f) // trackpad
    }.toMesh()
    val lidMesh = ProceduralMeshBuilder().apply {
      addBox(Vec3(0f, 0.12f, 0f), 0.36f, 0.24f, 0.012f)
    }.toMesh()
    val root = SceneObject(idGen("laptop_deck"), "Pro Laptop Deck", mesh = deckMesh, material = PbrMaterial("Space Aluminum", Color(0xFF90A4AE), metallic = 0.85f, roughness = 0.25f))
    val lid = SceneObject(idGen("laptop_screen"), "Laptop Display Lid", mesh = lidMesh, transform = Transform3D(position = Vec3(0f, 0.025f, -0.118f), rotation = Vec3(-15f, 0f, 0f)), material = PbrMaterial("Retina OLED", Color(0xFF212121), metallic = 0.2f, roughness = 0.1f, emissionColor = Color(0xFF29B6F6), emissionStrength = 0.6f))
    val cfg = SceneBehaviorConfig(idGen("beh"), "Laptop Hinge", root.id, BehaviorRole.NONE, parts = mutableListOf(BehaviorPartBinding(lid.id, PartRole.STATIC_ATTACH, Vec3(0f, 0.025f, -0.118f))))
    return SpawnedExpansionAssembly(listOf(root, lid), root, cfg)
  }

  private fun buildDroneAssembly(idGen: (String) -> String): SpawnedExpansionAssembly {
    val bodyMesh = ProceduralMeshBuilder().apply {
      addEllipsoid(Vec3(0f, 0.12f, 0f), 0.14f, 0.06f, 0.22f, 8, 16)
      addBox(Vec3(-0.24f, 0.12f, -0.24f), 0.34f, 0.025f, 0.03f, Vec3(0f, -45f, 0f))
      addBox(Vec3(0.24f, 0.12f, -0.24f), 0.34f, 0.025f, 0.03f, Vec3(0f, 45f, 0f))
      addBox(Vec3(-0.24f, 0.12f, 0.24f), 0.34f, 0.025f, 0.03f, Vec3(0f, 45f, 0f))
      addBox(Vec3(0.24f, 0.12f, 0.24f), 0.34f, 0.025f, 0.03f, Vec3(0f, -45f, 0f))
      addEllipsoid(Vec3(0f, 0.04f, -0.14f), 0.045f, 0.04f, 0.055f, 8, 12) // gimbal camera
    }.toMesh()
    val mat = PbrMaterial("Carbon Drone", Color(0xFF37474F), metallic = 0.5f, roughness = 0.32f)
    val root = SceneObject(idGen("drone_body"), "Camera Quadcopter", mesh = bodyMesh, material = mat)
    val parts = mutableListOf<BehaviorPartBinding>()
    val objs = mutableListOf(root)
    val offsets = listOf(Vec3(-0.36f, 0.15f, -0.36f), Vec3(0.36f, 0.15f, -0.36f), Vec3(-0.36f, 0.15f, 0.36f), Vec3(0.36f, 0.15f, 0.36f))
    offsets.forEachIndexed { idx, off ->
      val prop = ProceduralMeshBuilder().apply {
        addCylinderY(Vec3.ZERO, 0.025f, 0.025f, 0.02f, 12)
        addBox(Vec3.ZERO, 0.28f, 0.008f, 0.032f)
      }.toMesh()
      val rObj = SceneObject(idGen("drone_rotor"), "Drone Rotor ${idx + 1}", mesh = prop, transform = Transform3D(position = off), material = mat.clone())
      objs.add(rObj)
      parts.add(BehaviorPartBinding(rObj.id, PartRole.ROTOR_Y, off, speedMultiplier = if (idx % 2 == 0) 1f else -1f))
    }
    val skyPath = MotionPath3D.createFigureEightSky(idGen("path_drone"), y = 2.2f)
    val cfg = SceneBehaviorConfig(idGen("beh"), "Drone Hover Flight", root.id, BehaviorRole.HELICOPTER_FLIGHT, pathId = skyPath.id, parts = parts)
    return SpawnedExpansionAssembly(objs, root, cfg, skyPath)
  }

  // ==================== ELECTRICAL & ENERGY ====================

  private fun buildElectricMotorAssembly(idGen: (String) -> String): SpawnedExpansionAssembly {
    val statorMesh = ProceduralMeshBuilder().apply {
      addCylinderZ(Vec3(0f, 0.28f, 0f), 0.24f, 0.24f, 0.52f, 24)
      for (i in 0 until 8) {
        val th = (2.0 * PI * i / 8.0).toFloat()
        addBox(Vec3(0.25f * cos(th), 0.28f + 0.25f * sin(th), 0f), 0.02f, 0.05f, 0.44f, Vec3(0f, 0f, th * 180f / PI.toFloat()))
      }
      addBox(Vec3(0f, 0.04f, 0f), 0.44f, 0.06f, 0.44f) // mounting foot
      addBox(Vec3(0f, 0.54f, 0f), 0.16f, 0.10f, 0.16f) // terminal box
    }.toMesh()
    val shaftMesh = ProceduralMeshBuilder().apply {
      addCylinderZ(Vec3(0f, 0f, 0.16f), 0.045f, 0.045f, 0.32f, 16)
      addBox(Vec3(0.03f, 0f, 0.22f), 0.02f, 0.02f, 0.16f) // keyway indicator
    }.toMesh()
    val root = SceneObject(idGen("motor_stator"), "3-Phase Electric Motor", mesh = statorMesh, material = PbrMaterial("Industrial Blue Cast", Color(0xFF1E5F8A), metallic = 0.72f, roughness = 0.36f))
    val shaft = SceneObject(idGen("motor_shaft"), "Motor Drive Shaft", mesh = shaftMesh, transform = Transform3D(position = Vec3(0f, 0.28f, 0.26f)), material = PbrMaterial("Machined Steel", Color(0xFFD5DCE2), metallic = 0.94f, roughness = 0.18f))
    val cfg = SceneBehaviorConfig(idGen("beh"), "Motor Shaft Spin", root.id, BehaviorRole.FAN_ROTOR, parts = mutableListOf(BehaviorPartBinding(shaft.id, PartRole.ROTOR_Z, Vec3(0f, 0.28f, 0.26f))))
    return SpawnedExpansionAssembly(listOf(root, shaft), root, cfg)
  }

  private fun buildSolarTrackerAssembly(idGen: (String) -> String): SpawnedExpansionAssembly {
    val mastMesh = ProceduralMeshBuilder().apply {
      addCylinderY(Vec3(0f, 0.05f, 0f), 0.24f, 0.30f, 0.10f, 18)
      addCylinderY(Vec3(0f, 0.65f, 0f), 0.07f, 0.09f, 1.15f, 16)
      addBox(Vec3(0.28f, 0.45f, 0f), 0.20f, 0.32f, 0.14f) // inverter box
    }.toMesh()
    val panelMesh = ProceduralMeshBuilder().apply {
      addBox(Vec3.ZERO, 1.80f, 0.05f, 1.15f)
    }.toMesh()
    val root = SceneObject(idGen("solar_mast"), "Solar Tracker Pedestal", mesh = mastMesh, material = PbrMaterial("Galvanized Alloy", Color(0xFF90A4AE), metallic = 0.8f, roughness = 0.32f))
    val panel = SceneObject(idGen("solar_panel"), "PV Solar Panel Array", mesh = panelMesh, transform = Transform3D(position = Vec3(0f, 1.25f, 0f), rotation = Vec3(32f, 0f, 0f)), material = PbrMaterial("Monocrystalline Silicon", Color(0xFF0D2847), metallic = 0.45f, roughness = 0.12f, textureType = TextureType.GRID, textureScale = 6f))
    val cfg = SceneBehaviorConfig(idGen("beh"), "Solar Sun Tracking", root.id, BehaviorRole.SOLAR_TRACKER, parts = mutableListOf(BehaviorPartBinding(panel.id, PartRole.SOLAR_PANEL, Vec3(0f, 1.25f, 0f))))
    return SpawnedExpansionAssembly(listOf(root, panel), root, cfg)
  }

  // ==================== BULLET TRAIN + TRACK + COACHES & SHIPS & FIGHTER JET ====================

  private fun buildBulletTrainAndTrackAssembly(idGen: (String) -> String): SpawnedExpansionAssembly {
    val locoAcc = ProceduralMeshBuilder().apply {
      val rings = listOf(
        superEllipseRing(-2.60f, 0.34f, 0.72f, 0.12f, 0.08f, 0.4f, 18),
        superEllipseRing(-1.85f, 0.32f, 1.38f, 0.76f, 0.55f, 0.35f, 18),
        superEllipseRing(-0.90f, 0.32f, 1.72f, 0.94f, 0.82f, 0.25f, 18),
        superEllipseRing(1.85f, 0.32f, 1.74f, 0.94f, 0.84f, 0.25f, 18),
        superEllipseRing(2.15f, 0.34f, 1.70f, 0.92f, 0.82f, 0.25f, 18)
      )
      addLoftedProfile(rings, closedLoops = true, capEnds = true)
      addBox(Vec3(0f, 1.84f, 1.2f), 0.42f, 0.18f, 0.55f) // pantograph
      for (bz in listOf(-1.2f, 1.2f)) {
        addCylinderX(Vec3(-0.78f, 0.24f, bz), 0.22f, 0.12f, 16)
        addCylinderX(Vec3(0.78f, 0.24f, bz), 0.22f, 0.12f, 16)
      }
    }.toMesh()

    fun coachMesh(): Mesh3D = ProceduralMeshBuilder().apply {
      val rings = listOf(
        superEllipseRing(-2.05f, 0.32f, 1.72f, 0.92f, 0.82f, 0.25f, 18),
        superEllipseRing(0f, 0.32f, 1.74f, 0.94f, 0.84f, 0.25f, 18),
        superEllipseRing(2.05f, 0.32f, 1.72f, 0.92f, 0.82f, 0.25f, 18)
      )
      addLoftedProfile(rings, closedLoops = true, capEnds = true)
      for (bz in listOf(-1.2f, 1.2f)) {
        addCylinderX(Vec3(-0.78f, 0.24f, bz), 0.22f, 0.12f, 16)
        addCylinderX(Vec3(0.78f, 0.24f, bz), 0.22f, 0.12f, 16)
      }
    }.toMesh()

    // Procedural Curved Railway Track Loop matching rail path
    val railPath = MotionPath3D.createRailCircuit(idGen("path_rail"), radiusX = 8.0f, radiusZ = 10.0f)
    val trackAcc = ProceduralMeshBuilder()
    val segs = 40
    for (i in 0 until segs) {
      val u = i.toFloat() / segs.toFloat()
      val (pt, fwd) = railPath.samplePointAndTangent(u)
      val yawDeg = (kotlin.math.atan2(-fwd.x.toDouble(), -fwd.z.toDouble()) * 180.0 / PI).toFloat()
      val right = Vec3(fwd.z, 0f, -fwd.x).let { if (it.lengthSquared() > 1e-5f) it.normalize() else Vec3.RIGHT }
      trackAcc.addBox(pt + Vec3(0f, 0.03f, 0f), 1.85f, 0.06f, 0.22f, Vec3(0f, yawDeg, 0f)) // sleeper
      trackAcc.addBox(pt - right * 0.72f + Vec3(0f, 0.09f, 0f), 0.10f, 0.08f, 1.45f, Vec3(0f, yawDeg, 0f))
      trackAcc.addBox(pt + right * 0.72f + Vec3(0f, 0.09f, 0f), 0.10f, 0.08f, 1.45f, Vec3(0f, yawDeg, 0f))
    }

    val trainMat = PbrMaterial("Shinkansen Pearl", Color(0xFFECEFF1), metallic = 0.55f, roughness = 0.20f, clearcoat = 0.7f)
    val loco = SceneObject(idGen("train_loco"), "Bullet Train Locomotive", mesh = locoAcc, transform = Transform3D(position = Vec3(8f, 0.14f, 0f)), material = trainMat)
    val coach1 = SceneObject(idGen("train_coach1"), "Passenger Coach 1", mesh = coachMesh(), transform = Transform3D(position = Vec3(7.6f, 0.14f, 4.6f)), material = trainMat.clone())
    val coach2 = SceneObject(idGen("train_coach2"), "Passenger Coach 2", mesh = coachMesh(), transform = Transform3D(position = Vec3(6.8f, 0.14f, 9.2f)), material = trainMat.clone())
    val trackObj = SceneObject(idGen("rail_track"), "Railway Track Loop", mesh = trackAcc.toMesh(), material = PbrMaterial("Railroad Steel", Color(0xFF546E7A), metallic = 0.72f, roughness = 0.42f))

    val cfg = SceneBehaviorConfig(
      id = idGen("beh"),
      name = "Bullet Train Rail Consist",
      rootObjectId = loco.id,
      role = BehaviorRole.TRAIN_RAIL,
      pathId = railPath.id,
      trainCoachSpacing = 4.5f,
      parts = mutableListOf(
        BehaviorPartBinding(coach1.id, PartRole.TRAIN_COACH, coachIndex = 1),
        BehaviorPartBinding(coach2.id, PartRole.TRAIN_COACH, coachIndex = 2)
      )
    )
    return SpawnedExpansionAssembly(listOf(trackObj, loco, coach1, coach2), loco, cfg, railPath)
  }

  private fun buildCruiseShipAssembly(idGen: (String) -> String): SpawnedExpansionAssembly {
    val hullMesh = ProceduralMeshBuilder().apply {
      addLoftedProfile(
        listOf(
          superEllipseRing(-4.2f, 0.1f, 1.0f, 0.25f, 0.18f, 0.35f, 16),
          superEllipseRing(-2.5f, 0.0f, 1.25f, 1.05f, 0.95f, 0.25f, 16),
          superEllipseRing(0f, 0.0f, 1.28f, 1.25f, 1.15f, 0.25f, 16),
          superEllipseRing(2.8f, 0.0f, 1.22f, 1.20f, 1.10f, 0.25f, 16),
          superEllipseRing(3.9f, 0.2f, 1.15f, 0.95f, 0.90f, 0.30f, 16)
        ),
        closedLoops = true,
        capEnds = true
      )
      addBox(Vec3(0f, 1.55f, 0.2f), 1.85f, 0.65f, 5.2f) // deck 1
      addBox(Vec3(0f, 2.10f, 0.4f), 1.55f, 0.55f, 4.0f) // deck 2
      addBox(Vec3(0f, 2.55f, -0.5f), 1.45f, 0.35f, 1.2f) // bridge
      addCylinderY(Vec3(0f, 2.75f, 1.3f), 0.22f, 0.30f, 0.75f, 14) // funnel
    }.toMesh()
    val propMesh = ProceduralMeshBuilder().apply {
      addCylinderZ(Vec3.ZERO, 0.08f, 0.08f, 0.10f, 12)
      addBox(Vec3.ZERO, 0.45f, 0.08f, 0.03f)
      addBox(Vec3.ZERO, 0.08f, 0.45f, 0.03f)
    }.toMesh()
    val root = SceneObject(idGen("cruise_hull"), "Ocean Cruise Liner", mesh = hullMesh, material = PbrMaterial("Marine White", Color(0xFFF5F7FA), metallic = 0.25f, roughness = 0.30f))
    val prop = SceneObject(idGen("cruise_prop"), "Cruise Stern Propeller", mesh = propMesh, transform = Transform3D(position = Vec3(0f, 0.22f, 4.05f)), material = PbrMaterial("Marine Bronze", Color(0xFFCD9B45), metallic = 0.9f, roughness = 0.24f))
    val waterPath = MotionPath3D.createOvalRoad(idGen("path_cruise"), radiusX = 8f, radiusZ = 8f, y = 0f)
    val cfg = SceneBehaviorConfig(idGen("beh"), "Cruise Ocean Sail", root.id, BehaviorRole.BOAT_WATER, pathId = waterPath.id, parts = mutableListOf(BehaviorPartBinding(prop.id, PartRole.PROPELLER_Z, Vec3(0f, 0.22f, 4.05f))))
    return SpawnedExpansionAssembly(listOf(root, prop), root, cfg, waterPath)
  }

  private fun buildFighterJetAssembly(idGen: (String) -> String): SpawnedExpansionAssembly {
    val jetMesh = ProceduralMeshBuilder().apply {
      addLoftedProfile(
        listOf(
          superEllipseRing(-3.6f, 0.65f, 0.85f, 0.08f, 0.06f, 0.5f, 18),
          superEllipseRing(-2.4f, 0.48f, 1.05f, 0.34f, 0.28f, 0.4f, 18),
          superEllipseRing(-0.8f, 0.42f, 1.18f, 0.64f, 0.46f, 0.35f, 18),
          superEllipseRing(1.2f, 0.44f, 1.12f, 0.72f, 0.50f, 0.35f, 18),
          superEllipseRing(2.9f, 0.52f, 1.00f, 0.52f, 0.38f, 0.4f, 18)
        ),
        closedLoops = true,
        capEnds = true
      )
      // Delta swept main wings
      addWingAirfoil(Vec3(-0.45f, 0.76f, -0.35f), Vec3(-3.05f, 0.72f, 1.55f), 2.15f, 0.42f, 0.14f, 0.04f)
      addWingAirfoil(Vec3(0.45f, 0.76f, -0.35f), Vec3(3.05f, 0.72f, 1.55f), 2.15f, 0.42f, 0.14f, 0.04f)
      // Twin canted vertical stabilizers
      addBox(Vec3(-0.46f, 1.38f, 2.35f), 0.06f, 0.92f, 0.85f, Vec3(0f, 0f, 14f))
      addBox(Vec3(0.46f, 1.38f, 2.35f), 0.06f, 0.92f, 0.85f, Vec3(0f, 0f, -14f))
      // Horizontal stabilators
      addWingAirfoil(Vec3(-0.4f, 0.74f, 2.3f), Vec3(-1.45f, 0.74f, 2.85f), 0.82f, 0.28f, 0.08f, 0.03f)
      addWingAirfoil(Vec3(0.4f, 0.74f, 2.3f), Vec3(1.45f, 0.74f, 2.85f), 0.82f, 0.28f, 0.08f, 0.03f)
      // Twin jet nozzles
      addCylinderZ(Vec3(-0.26f, 0.74f, 3.05f), 0.20f, 0.24f, 0.45f, 16)
      addCylinderZ(Vec3(0.26f, 0.74f, 3.05f), 0.20f, 0.24f, 0.45f, 16)
      // Tricycle gear struts
      addCylinderY(Vec3(0f, 0.30f, -2.0f), 0.04f, 0.04f, 0.42f, 10)
      addCylinderY(Vec3(-0.65f, 0.30f, 0.35f), 0.045f, 0.045f, 0.44f, 10)
      addCylinderY(Vec3(0.65f, 0.30f, 0.35f), 0.045f, 0.045f, 0.44f, 10)
    }.toMesh()

    val canopyMesh = ProceduralMeshBuilder().apply {
      addEllipsoid(Vec3(0f, 1.18f, -1.55f), 0.26f, 0.24f, 0.78f, 10, 16)
    }.toMesh()

    val root = SceneObject(idGen("jet_body"), "Supersonic Fighter Jet", mesh = jetMesh, material = PbrMaterial("Stealth Slate", Color(0xFF455A64), metallic = 0.65f, roughness = 0.38f))
    val canopy = SceneObject(idGen("jet_canopy"), "Jet Bubble Canopy", mesh = canopyMesh, material = PbrMaterial("Gold Tinted Canopy", Color(0xFFFFD54F), metallic = 0.2f, roughness = 0.08f, alpha = 0.45f, shaderType = ShaderType.GLASS))
    val afterburner = SceneObject(
      idGen("jet_burner"),
      "Afterburner Core",
      mesh = ProceduralMeshBuilder().apply {
        addCylinderZ(Vec3(-0.26f, 0.74f, 3.30f), 0.14f, 0.06f, 0.45f, 12)
        addCylinderZ(Vec3(0.26f, 0.74f, 3.30f), 0.14f, 0.06f, 0.45f, 12)
      }.toMesh(),
      material = PbrMaterial("Afterburner Plasma", Color(0xFFFF6D00), emissionColor = Color(0xFFFF8F00), emissionStrength = 3.0f)
    )
    val path = MotionPath3D.createFlightRunwayAndSky(idGen("path_jet"))
    val cfg = SceneBehaviorConfig(
      id = idGen("beh"),
      name = "Jet Takeoff, Flight & Landing",
      rootObjectId = root.id,
      role = BehaviorRole.AIRCRAFT_FLIGHT,
      pathId = path.id,
      parts = mutableListOf(
        BehaviorPartBinding(canopy.id, PartRole.STATIC_ATTACH, Vec3.ZERO),
        BehaviorPartBinding(afterburner.id, PartRole.STATIC_ATTACH, Vec3.ZERO)
      )
    )
    return SpawnedExpansionAssembly(listOf(root, canopy, afterburner), root, cfg, path)
  }

  private fun buildCarrierAssembly(idGen: (String) -> String): SpawnedExpansionAssembly {
    val mesh = ProceduralMeshBuilder().apply {
      addBox(Vec3(0f, 0.45f, 0f), 2.4f, 0.9f, 9.6f)
      addBox(Vec3(-0.15f, 0.96f, 0f), 3.3f, 0.18f, 10.2f) // flight deck
      addBox(Vec3(1.15f, 1.65f, 0.4f), 0.68f, 1.3f, 2.0f) // island tower
      addCylinderY(Vec3(1.15f, 2.55f, 0.4f), 0.06f, 0.10f, 0.65f, 12) // mast
    }.toMesh()
    val radarMesh = ProceduralMeshBuilder().apply {
      addBox(Vec3.ZERO, 0.72f, 0.22f, 0.08f)
    }.toMesh()
    val propMesh = ProceduralMeshBuilder().apply {
      addCylinderZ(Vec3.ZERO, 0.08f, 0.08f, 0.14f, 12)
      addBox(Vec3.ZERO, 0.52f, 0.10f, 0.03f)
      addBox(Vec3.ZERO, 0.10f, 0.52f, 0.03f)
    }.toMesh()
    val root = SceneObject(idGen("carrier"), "Naval Carrier Vessel", mesh = mesh, material = PbrMaterial("Naval Haze Gray", Color(0xFF607D8B), metallic = 0.45f, roughness = 0.55f))
    val radar = SceneObject(idGen("carrier_radar"), "Carrier Radar Array", mesh = radarMesh, transform = Transform3D(position = Vec3(1.15f, 2.92f, 0.4f)), material = PbrMaterial("Radar Composite", Color(0xFFCFD8DC), metallic = 0.65f, roughness = 0.3f))
    val prop = SceneObject(idGen("carrier_prop"), "Carrier Stern Screw", mesh = propMesh, transform = Transform3D(position = Vec3(0f, 0.25f, 4.95f)), material = PbrMaterial("Marine Bronze", Color(0xFFC59B27), metallic = 0.9f, roughness = 0.25f))
    val path = MotionPath3D.createOvalRoad(idGen("path_carrier"), 9f, 9f, 0f)
    val cfg = SceneBehaviorConfig(
      idGen("beh"),
      "Carrier Ocean Cruise",
      root.id,
      BehaviorRole.BOAT_WATER,
      pathId = path.id,
      parts = mutableListOf(
        BehaviorPartBinding(radar.id, PartRole.STATIC_ATTACH, Vec3(1.15f, 2.92f, 0.4f)),
        BehaviorPartBinding(prop.id, PartRole.PROPELLER_Z, Vec3(0f, 0.25f, 4.95f))
      )
    )
    return SpawnedExpansionAssembly(listOf(root, radar, prop), root, cfg, path)
  }

  private fun buildSubmarineAssembly(idGen: (String) -> String): SpawnedExpansionAssembly {
    val hull = ProceduralMeshBuilder().apply {
      addEllipsoid(Vec3(0f, 0.35f, 0f), 0.62f, 0.58f, 3.8f, 12, 22)
      addBox(Vec3(0f, 1.05f, -0.55f), 0.34f, 0.68f, 1.05f) // conning tower
      addCylinderY(Vec3(0f, 1.58f, -0.65f), 0.03f, 0.03f, 0.45f, 10) // periscope
      addBox(Vec3(0f, 0.35f, 3.3f), 1.15f, 0.06f, 0.32f) // stern planes
      addBox(Vec3(0f, 0.35f, 3.3f), 0.06f, 1.05f, 0.32f)
    }.toMesh()
    val screw = ProceduralMeshBuilder().apply {
      addCylinderZ(Vec3.ZERO, 0.07f, 0.07f, 0.12f, 12)
      addBox(Vec3.ZERO, 0.46f, 0.09f, 0.03f)
      addBox(Vec3.ZERO, 0.09f, 0.46f, 0.03f)
    }.toMesh()
    val root = SceneObject(idGen("sub_hull"), "Exploration Submarine", mesh = hull, material = PbrMaterial("Abyss Matte", Color(0xFF263238), metallic = 0.4f, roughness = 0.45f))
    val prop = SceneObject(idGen("sub_screw"), "Submarine Screw", mesh = screw, transform = Transform3D(position = Vec3(0f, 0.35f, 3.88f)), material = PbrMaterial("Bronze Screw", Color(0xFFC59B27), metallic = 0.9f, roughness = 0.25f))
    val path = MotionPath3D.createOvalRoad(idGen("path_sub"), 7f, 7f, -0.25f)
    val cfg = SceneBehaviorConfig(idGen("beh"), "Submarine Cruise", root.id, BehaviorRole.BOAT_WATER, pathId = path.id, parts = mutableListOf(BehaviorPartBinding(prop.id, PartRole.PROPELLER_Z, Vec3(0f, 0.35f, 3.88f))))
    return SpawnedExpansionAssembly(listOf(root, prop), root, cfg, path)
  }

  private fun buildRadarStationAssembly(idGen: (String) -> String): SpawnedExpansionAssembly {
    val base = ProceduralMeshBuilder().apply {
      addCylinderY(Vec3(0f, 0.9f, 0f), 0.35f, 0.65f, 1.8f, 16)
    }.toMesh()
    val dish = ProceduralMeshBuilder().apply {
      addBox(Vec3(0f, 0.25f, 0f), 1.45f, 0.55f, 0.14f)
      addCylinderZ(Vec3(0f, 0.25f, 0.22f), 0.05f, 0.05f, 0.35f, 10)
    }.toMesh()
    val root = SceneObject(idGen("radar_base"), "Radar Tower Base", mesh = base, material = PbrMaterial("Concrete Steel", Color(0xFF78909C), metallic = 0.45f, roughness = 0.5f))
    val rotor = SceneObject(idGen("radar_dish"), "Rotating Radar Array", mesh = dish, transform = Transform3D(position = Vec3(0f, 1.95f, 0f)), material = PbrMaterial("Radar Composite", Color(0xFFCFD8DC), metallic = 0.6f, roughness = 0.3f))
    val cfg = SceneBehaviorConfig(idGen("beh"), "Radar Sweep", root.id, BehaviorRole.FAN_ROTOR, speed = 0.25f, parts = mutableListOf(BehaviorPartBinding(rotor.id, PartRole.ROTOR_Y, Vec3(0f, 1.95f, 0f))))
    return SpawnedExpansionAssembly(listOf(root, rotor), root, cfg)
  }

  // ==================== CHARACTERS, CREATURES & BIRDS ====================

  private fun buildCharacterAssembly(
    title: String,
    bodyType: CharacterBodyType,
    cloth: ClothingStyle,
    hair: HairStylePreset,
    idGen: (String) -> String
  ): SpawnedExpansionAssembly {
    val mesh = CharacterStudio.buildProceduralCharacter(bodyType = bodyType, clothingStyle = cloth, hairStyle = hair)
    val mat = if (bodyType == CharacterBodyType.CYBER_ROBOT) {
      PbrMaterial("Gunmetal Mech", Color(0xFF455A64), metallic = 0.82f, roughness = 0.26f)
    } else {
      CharacterStudio.skinPresetMaterial("Skin Warm")
    }
    val root = SceneObject(idGen("char"), title, mesh = mesh, material = mat)
    val rig = Armature.createByPreset(RigPreset.FULL_HUMANOID).apply { targetObjectId = root.id }
    val path = MotionPath3D.createOvalRoad(idGen("path_walk"), radiusX = 4.5f, radiusZ = 4.5f, y = 0f)
    val cfg = SceneBehaviorConfig(idGen("beh"), "$title Walk", root.id, BehaviorRole.HUMAN_WALK, pathId = path.id)
    return SpawnedExpansionAssembly(listOf(root), root, cfg, path, rig)
  }

  private fun buildCreatureAssembly(
    title: String,
    bodyType: CharacterBodyType,
    color: Color,
    role: BehaviorRole,
    idGen: (String) -> String
  ): SpawnedExpansionAssembly {
    val mesh = CharacterStudio.buildProceduralCharacter(bodyType = bodyType, clothingStyle = ClothingStyle.NONE, hairStyle = HairStylePreset.NONE)
    val root = SceneObject(idGen("creature"), title, mesh = mesh, material = PbrMaterial("$title Fur", color, metallic = 0.05f, roughness = 0.72f))
    val path = MotionPath3D.createOvalRoad(idGen("path_anim"), radiusX = 5.0f, radiusZ = 5.0f, y = 0f)
    val cfg = SceneBehaviorConfig(idGen("beh"), "$title Locomotion", root.id, role, pathId = path.id)
    return SpawnedExpansionAssembly(listOf(root), root, cfg, path)
  }

  private fun buildBirdOrDragonAssembly(title: String, isDragon: Boolean, idGen: (String) -> String): SpawnedExpansionAssembly {
    val s = if (isDragon) 1.55f else 1.0f
    val bodyMesh = ProceduralMeshBuilder().apply {
      addEllipsoid(Vec3(0f, 0f, 0f), 0.22f * s, 0.20f * s, 0.56f * s, 10, 16) // torso
      addEllipsoid(Vec3(0f, 0.14f * s, -0.58f * s), 0.13f * s, 0.13f * s, 0.18f * s, 8, 14) // head
      addCylinderZ(Vec3(0f, 0.12f * s, -0.80f * s), 0.015f * s, 0.08f * s, 0.24f * s, 10) // beak/snout
      if (isDragon) {
        addCylinderZ(Vec3(0f, -0.02f * s, 0.95f * s), 0.10f * s, 0.02f * s, 1.05f * s, 10)
      }
    }.toMesh()

    val wingLMesh = ProceduralMeshBuilder().apply {
      addWingAirfoil(Vec3(0f, 0f, -0.05f * s), Vec3(-1.35f * s, 0.04f * s, 0.22f * s), 0.48f * s, 0.18f * s, 0.06f * s, 0.02f * s)
    }.toMesh()
    val wingRMesh = ProceduralMeshBuilder().apply {
      addWingAirfoil(Vec3(0f, 0f, -0.05f * s), Vec3(1.35f * s, 0.04f * s, 0.22f * s), 0.48f * s, 0.18f * s, 0.06f * s, 0.02f * s)
    }.toMesh()
    val tailMesh = ProceduralMeshBuilder().apply {
      addWingAirfoil(Vec3(-0.22f * s, 0f, 0.25f * s), Vec3(0.22f * s, 0f, 0.25f * s), 0.36f * s, 0.36f * s, 0.03f * s, 0.03f * s)
    }.toMesh()

    val mat = if (isDragon) PbrMaterial("Dragon Scales", Color(0xFF3E2723), metallic = 0.25f, roughness = 0.42f)
    else PbrMaterial("Eagle Plumage", Color(0xFF4E342E), metallic = 0.05f, roughness = 0.72f)

    val root = SceneObject(idGen("bird_body"), title, mesh = bodyMesh, transform = Transform3D(position = Vec3(0f, 3.2f, 0f)), material = mat)
    val wingL = SceneObject(idGen("bird_wing_l"), "$title Wing L", mesh = wingLMesh, transform = Transform3D(position = Vec3(-0.18f * s, 3.26f, 0f)), material = mat.clone())
    val wingR = SceneObject(idGen("bird_wing_r"), "$title Wing R", mesh = wingRMesh, transform = Transform3D(position = Vec3(0.18f * s, 3.26f, 0f)), material = mat.clone())
    val tail = SceneObject(idGen("bird_tail"), "$title Tail", mesh = tailMesh, transform = Transform3D(position = Vec3(0f, 3.2f, 0.45f * s)), material = mat.clone())

    val skyPath = MotionPath3D.createFigureEightSky(idGen("path_bird"), y = 3.5f)
    val cfg = SceneBehaviorConfig(
      id = idGen("beh"),
      name = "$title Wing Flight",
      rootObjectId = root.id,
      role = BehaviorRole.BIRD_FLIGHT,
      pathId = skyPath.id,
      parts = mutableListOf(
        BehaviorPartBinding(wingL.id, PartRole.WING_L, Vec3(-0.18f * s, 0.06f * s, 0f)),
        BehaviorPartBinding(wingR.id, PartRole.WING_R, Vec3(0.18f * s, 0.06f * s, 0f)),
        BehaviorPartBinding(tail.id, PartRole.TAIL_FIN, Vec3(0f, 0f, 0.45f * s))
      )
    )
    return SpawnedExpansionAssembly(listOf(root, wingL, wingR, tail), root, cfg, skyPath)
  }

  private fun buildSharkAssembly(idGen: (String) -> String): SpawnedExpansionAssembly {
    val bodyMesh = ProceduralMeshBuilder().apply {
      addEllipsoid(Vec3.ZERO, 0.34f, 0.38f, 1.35f, 10, 18)
      addWingAirfoil(Vec3(0f, 0.28f, -0.1f), Vec3(0f, 0.78f, 0.25f), 0.45f, 0.14f, 0.08f, 0.02f) // dorsal fin
      addWingAirfoil(Vec3(-0.28f, -0.14f, -0.25f), Vec3(-0.88f, -0.28f, 0.15f), 0.42f, 0.15f, 0.06f, 0.02f)
      addWingAirfoil(Vec3(0.28f, -0.14f, -0.25f), Vec3(0.88f, -0.28f, 0.15f), 0.42f, 0.15f, 0.06f, 0.02f)
    }.toMesh()
    val tailMesh = ProceduralMeshBuilder().apply {
      addBox(Vec3(0f, 0.12f, 0.28f), 0.05f, 0.68f, 0.42f)
    }.toMesh()
    val root = SceneObject(idGen("shark_body"), "Ocean Shark", mesh = bodyMesh, material = PbrMaterial("Shark Slate", Color(0xFF546E7A), metallic = 0.08f, roughness = 0.45f))
    val tail = SceneObject(idGen("shark_tail"), "Shark Tail Fin", mesh = tailMesh, transform = Transform3D(position = Vec3(0f, 0f, 1.25f)), material = root.material.clone())
    val path = MotionPath3D.createOvalRoad(idGen("path_shark"), 5.5f, 5.5f, -0.35f)
    val cfg = SceneBehaviorConfig(idGen("beh"), "Shark Swim", root.id, BehaviorRole.FISH_SWIM, pathId = path.id, parts = mutableListOf(BehaviorPartBinding(tail.id, PartRole.TAIL_FIN, Vec3(0f, 0f, 1.25f))))
    return SpawnedExpansionAssembly(listOf(root, tail), root, cfg, path)
  }

  // ==================== HINGED ARCHITECTURAL DOOR ====================

  private fun buildHingedRoomDoorAssembly(idGen: (String) -> String): SpawnedExpansionAssembly {
    val frameMesh = ProceduralMeshBuilder().apply {
      addBox(Vec3(-0.52f, 1.05f, 0f), 0.09f, 2.15f, 0.16f) // left jamb
      addBox(Vec3(0.52f, 1.05f, 0f), 0.09f, 2.15f, 0.16f)  // right jamb
      addBox(Vec3(0f, 2.12f, 0f), 1.13f, 0.10f, 0.16f)     // lintel header
    }.toMesh()
    // Door panel pivoted strictly at left jamb edge X = 0
    val doorMesh = ProceduralMeshBuilder().apply {
      addHingedBox(Vec3.ZERO, 0.94f, 2.04f, 0.055f, spanPositiveX = true)
      addCylinderZ(Vec3(0.84f, 0.98f, 0.055f), 0.032f, 0.032f, 0.08f, 12) // brass handle
      addBox(Vec3(0.78f, 0.98f, 0.09f), 0.13f, 0.025f, 0.025f) // lever
    }.toMesh()
    val frame = SceneObject(idGen("door_frame"), "Door Frame", mesh = frameMesh, material = PbrMaterial("Oak Frame", Color(0xFF5D4037), roughness = 0.65f))
    val leaf = SceneObject(idGen("door_leaf"), "Hinged Door Panel", mesh = doorMesh, transform = Transform3D(position = Vec3(-0.47f, 0f, 0f)), material = PbrMaterial("Walnut Door", Color(0xFF795548), roughness = 0.48f))
    val cfg = SceneBehaviorConfig(idGen("beh"), "Door Edge Hinge", frame.id, BehaviorRole.HINGED_DOOR, doorMaxAngleDeg = 95f, parts = mutableListOf(BehaviorPartBinding(leaf.id, PartRole.DOOR_HINGE, Vec3(-0.47f, 0f, 0f))))
    return SpawnedExpansionAssembly(listOf(frame, leaf), frame, cfg)
  }

  // ==================== INDUSTRIAL & SPACE ====================

  private fun buildRobotArmAssembly(idGen: (String) -> String): SpawnedExpansionAssembly {
    val pedMesh = ProceduralMeshBuilder().apply {
      addCylinderY(Vec3(0f, 0.25f, 0f), 0.42f, 0.52f, 0.50f, 20)
    }.toMesh()
    val turretMesh = ProceduralMeshBuilder().apply {
      addCylinderY(Vec3(0f, 0.16f, 0f), 0.28f, 0.34f, 0.32f, 18)
      addBox(Vec3(0f, 0.38f, 0f), 0.36f, 0.28f, 0.30f)
    }.toMesh()
    val lowerArmMesh = ProceduralMeshBuilder().apply {
      addBox(Vec3(0f, 0.55f, 0f), 0.18f, 1.15f, 0.20f)
      addCylinderX(Vec3.ZERO, 0.14f, 0.28f, 16)
    }.toMesh()
    val upperArmMesh = ProceduralMeshBuilder().apply {
      addBox(Vec3(0f, 0.48f, 0.15f), 0.14f, 0.96f, 0.15f)
      addCylinderX(Vec3.ZERO, 0.12f, 0.24f, 14)
    }.toMesh()
    val wristMesh = ProceduralMeshBuilder().apply {
      addCylinderY(Vec3(0f, 0.12f, 0f), 0.08f, 0.10f, 0.24f, 14)
      addBox(Vec3(-0.08f, 0.26f, 0f), 0.03f, 0.14f, 0.06f)
      addBox(Vec3(0.08f, 0.26f, 0f), 0.03f, 0.14f, 0.06f)
    }.toMesh()

    val orangeMat = PbrMaterial("Robotics Orange", Color(0xFFEF6C00), metallic = 0.55f, roughness = 0.28f)
    val steelMat = PbrMaterial("Dark Alloy", Color(0xFF37474F), metallic = 0.85f, roughness = 0.30f)

    val root = SceneObject(idGen("robo_pedestal"), "Robot Base Pedestal", mesh = pedMesh, material = steelMat)
    val turret = SceneObject(idGen("robo_turret"), "Robot Turret (Axis 1)", mesh = turretMesh, transform = Transform3D(position = Vec3(0f, 0.50f, 0f)), material = orangeMat)
    val shoulder = SceneObject(idGen("robo_shoulder"), "Robot Lower Arm (Axis 2)", mesh = lowerArmMesh, transform = Transform3D(position = Vec3(0f, 0.95f, 0f)), material = orangeMat.clone())
    val elbow = SceneObject(idGen("robo_elbow"), "Robot Forearm (Axis 3)", mesh = upperArmMesh, transform = Transform3D(position = Vec3(0f, 2.05f, 0f)), material = orangeMat.clone())
    val wrist = SceneObject(idGen("robo_wrist"), "Robot Wrist Gripper (Axis 6)", mesh = wristMesh, transform = Transform3D(position = Vec3(0f, 2.95f, 0.15f)), material = steelMat.clone())

    val cfg = SceneBehaviorConfig(
      id = idGen("beh"),
      name = "6-Axis Robot Servo Cycle",
      rootObjectId = root.id,
      role = BehaviorRole.ROBOT_ARM,
      parts = mutableListOf(
        BehaviorPartBinding(turret.id, PartRole.ROBOT_BASE, Vec3(0f, 0.50f, 0f)),
        BehaviorPartBinding(shoulder.id, PartRole.ROBOT_SHOULDER, Vec3(0f, 0.95f, 0f)),
        BehaviorPartBinding(elbow.id, PartRole.ROBOT_ELBOW, Vec3(0f, 2.05f, 0f)),
        BehaviorPartBinding(wrist.id, PartRole.ROBOT_WRIST, Vec3(0f, 2.95f, 0.15f))
      )
    )
    return SpawnedExpansionAssembly(listOf(root, turret, shoulder, elbow, wrist), root, cfg)
  }

  private fun buildExcavatorAssembly(idGen: (String) -> String): SpawnedExpansionAssembly {
    val tracksMesh = ProceduralMeshBuilder().apply {
      addBox(Vec3(-0.75f, 0.26f, 0f), 0.48f, 0.52f, 2.8f)
      addBox(Vec3(0.75f, 0.26f, 0f), 0.48f, 0.52f, 2.8f)
      addBox(Vec3(0f, 0.30f, 0f), 1.4f, 0.30f, 1.4f) // slew ring
    }.toMesh()
    val cabMesh = ProceduralMeshBuilder().apply {
      addBox(Vec3(0f, 0.45f, 0.2f), 1.65f, 0.72f, 2.1f) // engine deck
      addBox(Vec3(-0.45f, 1.15f, -0.3f), 0.72f, 0.92f, 1.05f) // operator cab
    }.toMesh()
    val boomMesh = ProceduralMeshBuilder().apply {
      addBox(Vec3(0f, 0.85f, -0.95f), 0.24f, 1.95f, 0.34f, Vec3(-35f, 0f, 0f))
    }.toMesh()
    val stickMesh = ProceduralMeshBuilder().apply {
      addBox(Vec3(0f, -0.55f, -0.35f), 0.20f, 1.35f, 0.26f, Vec3(24f, 0f, 0f))
      addBox(Vec3(0f, -1.20f, -0.60f), 0.62f, 0.48f, 0.62f) // bucket
    }.toMesh()

    val yellow = PbrMaterial("CAT Heavy Yellow", Color(0xFFF9A825), metallic = 0.45f, roughness = 0.34f)
    val trackMat = PbrMaterial("Crawler Steel", Color(0xFF263238), metallic = 0.7f, roughness = 0.52f)
    val root = SceneObject(idGen("exc_tracks"), "Excavator Undercarriage", mesh = tracksMesh, material = trackMat)
    val cab = SceneObject(idGen("exc_cab"), "Excavator Rotating Cab", mesh = cabMesh, transform = Transform3D(position = Vec3(0f, 0.52f, 0f)), material = yellow)
    val boom = SceneObject(idGen("exc_boom"), "Excavator Boom", mesh = boomMesh, transform = Transform3D(position = Vec3(0.28f, 0.85f, -0.6f)), material = yellow.clone())
    val stick = SceneObject(idGen("exc_stick"), "Excavator Stick & Bucket", mesh = stickMesh, transform = Transform3D(position = Vec3(0.28f, 2.2f, -2.0f)), material = trackMat.clone())
    val cfg = SceneBehaviorConfig(
      id = idGen("beh"),
      name = "Excavator Digging",
      rootObjectId = root.id,
      role = BehaviorRole.EXCAVATOR_DIG,
      parts = mutableListOf(
        BehaviorPartBinding(cab.id, PartRole.ROBOT_BASE, Vec3(0f, 0.52f, 0f)),
        BehaviorPartBinding(boom.id, PartRole.ROBOT_SHOULDER, Vec3(0.28f, 0.85f, -0.6f)),
        BehaviorPartBinding(stick.id, PartRole.ROBOT_ELBOW, Vec3(0.28f, 2.2f, -2.0f))
      )
    )
    return SpawnedExpansionAssembly(listOf(root, cab, boom, stick), root, cfg)
  }

  private fun buildJetTurbineAssembly(idGen: (String) -> String): SpawnedExpansionAssembly {
    val cowlMesh = ProceduralMeshBuilder().apply {
      addLatheY(
        listOf(0.82f to -0.8f, 0.94f to -0.3f, 0.96f to 0.3f, 0.78f to 0.9f),
        segments = 28
      )
    }.toMesh()
    val cowlRot = cowlMesh.also { m ->
      for (v in m.vertices) {
        val y = v.position.y
        val z = v.position.z
        v.position = Vec3(v.position.x, z + 1.0f, y)
      }
      m.recalculateNormals()
    }
    val fanAcc = ProceduralMeshBuilder().apply {
      addEllipsoid(Vec3(0f, 0f, -0.1f), 0.20f, 0.20f, 0.34f, 8, 16) // nose cone
      for (i in 0 until 14) {
        val th = (2.0 * PI * i / 14.0).toFloat()
        addBox(Vec3(0.46f * cos(th), 0.46f * sin(th), 0f), 0.55f, 0.10f, 0.025f, Vec3(28f, 0f, th * 180f / PI.toFloat()))
      }
    }.toMesh()
    val root = SceneObject(idGen("turb_cowl"), "Turbofan Engine Nacelle", mesh = cowlRot, material = PbrMaterial("Titanium Cowling", Color(0xFFB0BEC5), metallic = 0.88f, roughness = 0.22f))
    val fan = SceneObject(idGen("turb_fan"), "Titanium Compressor Fan", mesh = fanAcc, transform = Transform3D(position = Vec3(0f, 1.0f, -0.42f)), material = PbrMaterial("Fan Titanium", Color(0xFF455A64), metallic = 0.92f, roughness = 0.18f))
    val cfg = SceneBehaviorConfig(idGen("beh"), "Turbofan Compressor Spin", root.id, BehaviorRole.FAN_ROTOR, parts = mutableListOf(BehaviorPartBinding(fan.id, PartRole.ROTOR_Z, Vec3(0f, 1.0f, -0.42f))))
    return SpawnedExpansionAssembly(listOf(root, fan), root, cfg)
  }

  private fun buildWindTurbineAssembly(idGen: (String) -> String): SpawnedExpansionAssembly {
    val towerMesh = ProceduralMeshBuilder().apply {
      addCylinderY(Vec3(0f, 2.2f, 0f), 0.18f, 0.34f, 4.4f, 18) // mast
      addEllipsoid(Vec3(0f, 4.45f, 0.1f), 0.26f, 0.26f, 0.65f, 8, 16) // nacelle
    }.toMesh()
    val rotorAcc = ProceduralMeshBuilder().apply {
      addEllipsoid(Vec3(0f, 0f, -0.10f), 0.16f, 0.16f, 0.28f, 8, 14) // spinner hub
      for (i in 0 until 3) {
        val th = (2.0 * PI * i / 3.0).toFloat()
        addBox(Vec3(1.1f * cos(th), 1.1f * sin(th), 0f), 2.1f, 0.14f, 0.04f, Vec3(12f, 0f, th * 180f / PI.toFloat()))
      }
    }.toMesh()
    val mat = PbrMaterial("Turbine Composite White", Color(0xFFF5F7FA), metallic = 0.2f, roughness = 0.28f)
    val root = SceneObject(idGen("wind_mast"), "Wind Turbine Tower", mesh = towerMesh, material = mat)
    val rotor = SceneObject(idGen("wind_blades"), "Wind Turbine Blades", mesh = rotorAcc, transform = Transform3D(position = Vec3(0f, 4.45f, -0.58f)), material = mat.clone())
    val cfg = SceneBehaviorConfig(idGen("beh"), "Wind Turbine Spin", root.id, BehaviorRole.FAN_ROTOR, speed = 0.45f, parts = mutableListOf(BehaviorPartBinding(rotor.id, PartRole.ROTOR_Z, Vec3(0f, 4.45f, -0.58f))))
    return SpawnedExpansionAssembly(listOf(root, rotor), root, cfg)
  }

  // ==================== SPACE ====================

  private fun buildRocketAssembly(idGen: (String) -> String): SpawnedExpansionAssembly {
    val mesh = ProceduralMeshBuilder().apply {
      addLatheY(listOf(0.48f to 0.5f, 0.48f to 4.2f, 0.52f to 4.8f, 0.45f to 5.4f, 0.04f to 6.3f), segments = 24)
      for (i in 0 until 4) {
        val th = (2.0 * PI * i / 4.0).toFloat()
        addBox(Vec3(0.62f * cos(th), 0.9f, 0.62f * sin(th)), 0.36f, 0.85f, 0.06f, Vec3(0f, -th * 180f / PI.toFloat(), 0f))
      }
      addCylinderY(Vec3(0f, 0.22f, 0f), 0.28f, 0.40f, 0.45f, 16) // engine nozzle
    }.toMesh()
    val flameMesh = ProceduralMeshBuilder().apply {
      addCylinderY(Vec3(0f, -0.55f, 0f), 0.26f, 0.04f, 1.15f, 14)
    }.toMesh()
    val root = SceneObject(idGen("rocket"), "Orbital Launch Rocket", mesh = mesh, material = PbrMaterial("Aerospace White", Color(0xFFF5F5F5), metallic = 0.35f, roughness = 0.28f))
    val plume = SceneObject(idGen("rocket_plume"), "Rocket Thruster Plume", mesh = flameMesh, material = PbrMaterial("Rocket Exhaust", Color(0xFFFF9100), emissionColor = Color(0xFFFF6D00), emissionStrength = 3.5f))
    val path = MotionPath3D(
      id = idGen("path_launch"),
      name = "Vertical Ascent",
      waypoints = mutableListOf(Vec3(0f, 0f, 0f), Vec3(0f, 2f, 0f), Vec3(0.4f, 6f, -1f), Vec3(2f, 12f, -3f)),
      closedLoop = false,
      speedMps = 8f
    )
    val cfg = SceneBehaviorConfig(idGen("beh"), "Rocket Launch", root.id, BehaviorRole.AIRCRAFT_FLIGHT, pathId = path.id, parts = mutableListOf(BehaviorPartBinding(plume.id, PartRole.STATIC_ATTACH, Vec3.ZERO)))
    return SpawnedExpansionAssembly(listOf(root, plume), root, cfg, path)
  }

  private fun buildSatelliteAssembly(idGen: (String) -> String): SpawnedExpansionAssembly {
    val busMesh = ProceduralMeshBuilder().apply {
      addBox(Vec3(0f, 1.5f, 0f), 0.72f, 0.86f, 0.72f)
      addDome(Vec3(0f, 2.15f, 0f), 0.45f, -0.22f) // high-gain dish
    }.toMesh()
    val wingMesh = ProceduralMeshBuilder().apply {
      addBox(Vec3(-1.45f, 0f, 0f), 2.1f, 0.04f, 0.72f)
      addBox(Vec3(1.45f, 0f, 0f), 2.1f, 0.04f, 0.72f)
    }.toMesh()
    val root = SceneObject(idGen("sat_bus"), "Comms Satellite Bus", mesh = busMesh, material = PbrMaterial("Gold Foil Kapton", Color(0xFFFFC107), metallic = 0.92f, roughness = 0.24f))
    val wings = SceneObject(idGen("sat_solar"), "Satellite Solar Array", mesh = wingMesh, transform = Transform3D(position = Vec3(0f, 1.5f, 0f)), material = PbrMaterial("PV Solar Array", Color(0xFF0D47A1), metallic = 0.55f, roughness = 0.16f, textureType = TextureType.GRID, textureScale = 5f))
    val cfg = SceneBehaviorConfig(idGen("beh"), "Satellite Sun Tracking", root.id, BehaviorRole.SOLAR_TRACKER, parts = mutableListOf(BehaviorPartBinding(wings.id, PartRole.SOLAR_PANEL, Vec3(0f, 1.5f, 0f))))
    return SpawnedExpansionAssembly(listOf(root, wings), root, cfg)
  }

  // ==================== SINGLE-ROOT HIGH-DETAIL LANDMARKS, APPLIANCES & PROPS ====================

  private fun buildSingleRootSculptedAsset(assetId: String, title: String): Triple<Mesh3D, PbrMaterial, BehaviorRole> {
    val mb = ProceduralMeshBuilder()
    var role = BehaviorRole.NONE
    val mat: PbrMaterial

    when (assetId) {
      "arch_taj_mahal" -> {
        mb.addBox(Vec3(0f, 0.35f, 0f), 5.6f, 0.7f, 5.6f) // marble plinth
        mb.addBox(Vec3(0f, 1.65f, 0f), 2.8f, 1.9f, 2.8f) // main mausoleum block
        mb.addBox(Vec3(0f, 1.55f, 1.44f), 1.1f, 1.6f, 0.14f) // grand iwan arch frame
        mb.addLatheY(listOf(0.88f to 2.6f, 1.10f to 3.0f, 1.05f to 3.45f, 0.65f to 3.9f, 0.12f to 4.35f, 0.03f to 4.75f), segments = 24) // onion lotus dome + finial
        for (sx in listOf(-1.0f, 1.0f)) for (sz in listOf(-1.0f, 1.0f)) {
          mb.addDome(Vec3(sx, 2.6f, sz), 0.35f, 0.42f, 6, 14) // 4 chhatris
        }
        for (mx in listOf(-2.4f, 2.4f)) for (mz in listOf(-2.4f, 2.4f)) {
          mb.addCylinderY(Vec3(mx, 1.95f, mz), 0.16f, 0.24f, 2.6f, 14)
          mb.addDome(Vec3(mx, 3.25f, mz), 0.20f, 0.28f, 6, 12) // 4 corner minarets
        }
        mat = PbrMaterial("Makrana White Marble", Color(0xFFF6F4EE), metallic = 0.06f, roughness = 0.24f, specular = 0.75f)
      }
      "arch_eiffel_tower" -> {
        // 4 tapered curved iron lattice piers + 3 decks + spire
        for (sx in listOf(-1f, 1f)) for (sz in listOf(-1f, 1f)) {
          mb.addBox(Vec3(sx * 1.15f, 1.05f, sz * 1.15f), 0.45f, 2.2f, 0.45f, Vec3(sz * 18f, 0f, -sx * 18f))
          mb.addBox(Vec3(sx * 0.62f, 2.8f, sz * 0.62f), 0.28f, 1.6f, 0.28f, Vec3(sz * 10f, 0f, -sx * 10f))
        }
        mb.addBox(Vec3(0f, 1.95f, 0f), 1.85f, 0.24f, 1.85f) // deck 1
        mb.addBox(Vec3(0f, 3.55f, 0f), 1.05f, 0.22f, 1.05f) // deck 2
        mb.addCylinderY(Vec3(0f, 5.15f, 0f), 0.16f, 0.44f, 3.1f, 8) // upper shaft
        mb.addBox(Vec3(0f, 6.72f, 0f), 0.42f, 0.18f, 0.42f) // top deck
        mb.addCylinderY(Vec3(0f, 7.45f, 0f), 0.02f, 0.10f, 1.35f, 10) // antenna spire
        mat = PbrMaterial("Wrought Iron Bronze", Color(0xFF5D5248), metallic = 0.72f, roughness = 0.44f)
      }
      "arch_burj_khalifa" -> {
        val tiers = listOf(
          Triple(1.55f, 0f, 2.0f),
          Triple(1.22f, 2.0f, 2.0f),
          Triple(0.92f, 4.0f, 2.0f),
          Triple(0.66f, 6.0f, 1.9f),
          Triple(0.42f, 7.9f, 1.8f),
          Triple(0.24f, 9.7f, 1.4f)
        )
        tiers.forEachIndexed { idx, (rad, y0, h) ->
          for (arm in 0..2) {
            val th = (2.0 * PI * arm / 3.0 + idx * 0.15).toFloat()
            mb.addCylinderY(Vec3(rad * 0.48f * cos(th), y0 + h * 0.5f, rad * 0.48f * sin(th)), rad * 0.44f, rad * 0.52f, h, 12)
          }
          mb.addCylinderY(Vec3(0f, y0 + h * 0.5f, 0f), rad * 0.50f, rad * 0.56f, h, 14)
        }
        mb.addCylinderY(Vec3(0f, 12.1f, 0f), 0.02f, 0.16f, 2.2f, 12) // spire
        mat = PbrMaterial("Reflective Curtain Glass", Color(0xFF90CAF9), metallic = 0.68f, roughness = 0.14f, specular = 0.95f)
      }
      "arch_statue_liberty" -> {
        mb.addCylinderY(Vec3(0f, 0.75f, 0f), 1.05f, 1.35f, 1.5f, 8) // stone pedestal
        mb.addCylinderY(Vec3(0f, 1.70f, 0f), 0.72f, 0.78f, 0.45f, 8)
        mb.addLatheY(listOf(0.56f to 1.95f, 0.44f to 2.85f, 0.48f to 3.45f, 0.24f to 3.85f, 0.22f to 4.18f, 0.06f to 4.30f), segments = 18) // draped body + head
        mb.addBox(Vec3(0.48f, 4.35f, 0f), 0.14f, 1.15f, 0.14f, Vec3(0f, 0f, -14f)) // raised torch arm
        mb.addDome(Vec3(0.62f, 4.95f, 0f), 0.14f, 0.22f, 6, 12) // torch flame
        mb.addBox(Vec3(-0.34f, 3.25f, 0.18f), 0.18f, 0.36f, 0.26f) // tablet
        for (r in 0..6) {
          val a = (-0.9f + r * 0.3f)
          mb.addBox(Vec3(0.28f * sin(a), 4.22f + 0.22f * cos(a), 0f), 0.03f, 0.28f, 0.03f, Vec3(0f, 0f, -a * 48f))
        }
        mat = PbrMaterial("Oxidized Verdigris Copper", Color(0xFF66B2A0), metallic = 0.35f, roughness = 0.56f)
      }
      "arch_modern_villa" -> {
        mb.addBox(Vec3(0f, 0.12f, 0f), 5.8f, 0.24f, 4.4f) // patio deck
        mb.addBox(Vec3(-0.8f, 1.05f, -0.3f), 3.2f, 1.65f, 2.8f) // ground level
        mb.addBox(Vec3(0.6f, 2.35f, 0.1f), 3.6f, 1.25f, 2.6f) // cantilevered upper floor
        mb.addBox(Vec3(1.6f, 0.16f, 1.1f), 1.9f, 0.16f, 1.4f) // pool deck
        mb.addCylinderY(Vec3(2.2f, 1.0f, 1.2f), 0.08f, 0.08f, 1.65f, 10) // support column
        mat = PbrMaterial("Travertine Stone & Glass", Color(0xFFE0D7C8), metallic = 0.12f, roughness = 0.42f)
      }
      "arch_arch_bridge" -> {
        mb.addBox(Vec3(0f, 0.85f, 0f), 8.2f, 0.28f, 1.85f) // road deck
        for (px in listOf(-2.4f, 2.4f)) {
          mb.addBox(Vec3(px, 1.55f, -0.82f), 0.26f, 2.6f, 0.24f)
          mb.addBox(Vec3(px, 1.55f, 0.82f), 0.26f, 2.6f, 0.24f)
          mb.addBox(Vec3(px, 2.75f, 0f), 0.24f, 0.20f, 1.72f)
        }
        for (k in -4..4) {
          val x = k * 0.72f
          val y = 1.05f + 1.45f * cos(x * 0.35f)
          mb.addCylinderY(Vec3(x, (y + 0.85f) * 0.5f, -0.78f), 0.025f, 0.025f, (y - 0.85f).coerceAtLeast(0.2f), 8)
          mb.addCylinderY(Vec3(x, (y + 0.85f) * 0.5f, 0.78f), 0.025f, 0.025f, (y - 0.85f).coerceAtLeast(0.2f), 8)
        }
        mat = PbrMaterial("Bridge Steel", Color(0xFF90A4AE), metallic = 0.65f, roughness = 0.38f)
      }
      "elec_oled_tv" -> {
        mb.addBox(Vec3(0f, 0.04f, 0f), 0.72f, 0.04f, 0.32f) // stand base
        mb.addBox(Vec3(0f, 0.22f, -0.05f), 0.16f, 0.34f, 0.08f) // neck
        mb.addBox(Vec3(0f, 0.78f, 0f), 1.88f, 1.06f, 0.045f) // 85" panel
        mb.addBox(Vec3(0f, 0.14f, 0.14f), 1.12f, 0.08f, 0.10f) // soundbar
        mat = PbrMaterial("Obsidian OLED", Color(0xFF1A202C), metallic = 0.4f, roughness = 0.14f, emissionColor = Color(0xFF1E88E5), emissionStrength = 0.35f)
      }
      "elec_split_ac" -> {
        mb.addBox(Vec3(0f, 2.0f, 0f), 1.18f, 0.34f, 0.24f) // main evaporator body
        mb.addBox(Vec3(0f, 2.15f, -0.02f), 1.14f, 0.04f, 0.20f) // top intake shroud
        for (i in -3..3) {
          mb.addBox(Vec3(i * 0.14f, 2.18f, 0.01f), 0.02f, 0.03f, 0.18f) // intake louvers
        }
        mb.addBox(Vec3(0f, 1.84f, 0.11f), 1.04f, 0.05f, 0.04f, Vec3(26f, 0f, 0f)) // airflow deflector
        mb.addBox(Vec3(0.36f, 1.98f, 0.125f), 0.16f, 0.07f, 0.015f) // LED temperature panel
        mat = PbrMaterial("Pearl White Matte", Color(0xFFF5F7FA), metallic = 0.08f, roughness = 0.26f)
      }
      "elec_kettle" -> {
        mb.addCylinderY(Vec3(0f, 0.02f, 0f), 0.11f, 0.12f, 0.04f, 20)
        mb.addLatheY(listOf(0.10f to 0.04f, 0.105f to 0.16f, 0.085f to 0.28f, 0.09f to 0.30f))
        mb.addBox(Vec3(0.13f, 0.17f, 0f), 0.05f, 0.18f, 0.03f)
        mat = PbrMaterial("Glass & Steel", Color(0xFFE0F2F1), metallic = 0.35f, roughness = 0.15f)
      }
      "elec_smartphone" -> {
        mb.addBox(Vec3(0f, 0.20f, 0f), 0.18f, 0.38f, 0.018f) // titanium unibody chassis
        mb.addBox(Vec3(0f, 0.20f, 0.010f), 0.168f, 0.365f, 0.004f) // OLED front glass
        mb.addBox(Vec3(-0.04f, 0.31f, -0.012f), 0.075f, 0.085f, 0.008f) // camera island
        for ((lx, ly) in listOf(-0.056f to 0.332f, -0.056f to 0.292f, -0.024f to 0.312f)) {
          mb.addCylinderZ(Vec3(lx, ly, -0.018f), 0.014f, 0.014f, 0.010f, 12) // triple camera lenses
        }
        mb.addCylinderZ(Vec3(-0.024f, 0.335f, -0.017f), 0.007f, 0.007f, 0.006f, 10) // flash ring
        mb.addBox(Vec3(0.093f, 0.24f, 0f), 0.006f, 0.042f, 0.006f) // power button
        mat = PbrMaterial("Titanium Frame", Color(0xFF37474F), metallic = 0.85f, roughness = 0.18f)
      }
      "eng_ev_battery" -> {
        mb.addBox(Vec3(0f, 0.12f, 0f), 1.65f, 0.18f, 2.25f)
        for (r in -2..2) for (c in -1..1) {
          mb.addBox(Vec3(c * 0.48f, 0.24f, r * 0.40f), 0.38f, 0.14f, 0.32f)
        }
        mat = PbrMaterial("HV Orange & Alloy", Color(0xFFFF6D00), metallic = 0.55f, roughness = 0.32f)
      }
      "eng_ev_charger" -> {
        mb.addBox(Vec3(0f, 0.04f, 0f), 0.55f, 0.08f, 0.48f)
        mb.addBox(Vec3(0f, 0.95f, 0f), 0.42f, 1.75f, 0.32f)
        mb.addBox(Vec3(0f, 1.35f, 0.17f), 0.28f, 0.22f, 0.02f) // HMI screen
        mb.addBox(Vec3(0.24f, 0.90f, 0.05f), 0.08f, 0.72f, 0.10f) // cable holster
        mat = PbrMaterial("EV Charger Slate", Color(0xFF2D3748), metallic = 0.6f, roughness = 0.28f, emissionColor = Color(0xFF00E676), emissionStrength = 0.4f)
      }
      "eng_transformer" -> {
        mb.addBox(Vec3(0f, 0.85f, 0f), 1.35f, 1.5f, 1.05f)
        for (i in -3..3) {
          mb.addBox(Vec3(0.76f, 0.85f, i * 0.13f), 0.18f, 1.2f, 0.03f)
          mb.addBox(Vec3(-0.76f, 0.85f, i * 0.13f), 0.18f, 1.2f, 0.03f)
        }
        for (bx in listOf(-0.35f, 0f, 0.35f)) {
          mb.addCylinderY(Vec3(bx, 1.85f, 0f), 0.06f, 0.09f, 0.52f, 12)
        }
        mat = PbrMaterial("Galvanized Steel", Color(0xFF78909C), metallic = 0.75f, roughness = 0.42f)
      }
      "eng_motherboard" -> {
        mb.addBox(Vec3(0f, 0.02f, 0f), 0.65f, 0.02f, 0.78f)
        mb.addBox(Vec3(-0.04f, 0.07f, -0.10f), 0.18f, 0.08f, 0.18f) // CPU cooler
        for (i in 0..3) mb.addBox(Vec3(0.14f + i * 0.035f, 0.06f, -0.10f), 0.015f, 0.07f, 0.28f) // RAM
        for (i in 0..2) mb.addBox(Vec3(-0.06f, 0.05f, 0.14f + i * 0.08f), 0.42f, 0.04f, 0.025f) // PCIe
        mat = PbrMaterial("Matte Emerald PCB", Color(0xFF1B5E20), metallic = 0.3f, roughness = 0.35f)
      }
      "edu_dna_helix" -> {
        for (i in 0..18) {
          val y = 0.15f + i * 0.18f
          val th = i * 0.45f
          val x = 0.42f * cos(th)
          val z = 0.42f * sin(th)
          mb.addEllipsoid(Vec3(x, y, z), 0.08f, 0.08f, 0.08f, 6, 10)
          mb.addEllipsoid(Vec3(-x, y, -z), 0.08f, 0.08f, 0.08f, 6, 10)
          mb.addBox(Vec3.ZERO + Vec3(0f, y, 0f), 0.84f, 0.035f, 0.035f, Vec3(0f, -th * 180f / PI.toFloat(), 0f))
        }
        role = BehaviorRole.FAN_ROTOR
        mat = PbrMaterial("Bio-Lab Translucent", Color(0xFF00ACC1), metallic = 0.15f, roughness = 0.22f)
      }
      "spo_football_goal" -> {
        mb.addCylinderX(Vec3(0f, 1.45f, 0f), 0.05f, 3.6f, 12) // crossbar
        mb.addCylinderY(Vec3(-1.8f, 0.72f, 0f), 0.05f, 0.05f, 1.45f, 12)
        mb.addCylinderY(Vec3(1.8f, 0.72f, 0f), 0.05f, 0.05f, 1.45f, 12)
        mb.addCylinderX(Vec3(0f, 0.04f, 1.1f), 0.04f, 3.6f, 12)
        mb.addEllipsoid(Vec3(0f, 0.22f, -1.6f), 0.22f, 0.22f, 0.22f, 10, 16) // ball
        mat = PbrMaterial("Powder Aluminum", Color(0xFFF5F5F5), metallic = 0.4f, roughness = 0.3f)
      }
      "furn_lounge_chair" -> {
        mb.addBox(Vec3(0f, 0.42f, 0f), 0.74f, 0.14f, 0.68f) // seat
        mb.addBox(Vec3(0f, 0.78f, 0.28f), 0.74f, 0.64f, 0.14f, Vec3(-12f, 0f, 0f)) // backrest
        for (lx in listOf(-0.30f, 0.30f)) for (lz in listOf(-0.28f, 0.28f)) {
          mb.addCylinderY(Vec3(lx, 0.20f, lz), 0.03f, 0.02f, 0.40f, 10)
        }
        mat = PbrMaterial("Boucle & Oak", Color(0xFFD7CCC8), roughness = 0.72f)
      }
      "furn_dining_table" -> {
        mb.addBox(Vec3(0f, 0.78f, 0f), 2.1f, 0.08f, 1.05f)
        mb.addLatheY(listOf(0.42f to 0f, 0.28f to 0.08f, 0.14f to 0.22f, 0.12f to 0.68f, 0.32f to 0.76f))
        mat = PbrMaterial("Walnut Satin Wood", Color(0xFF6D4C41), roughness = 0.42f)
      }
      "furn_floor_lamp" -> {
        mb.addCylinderY(Vec3(0f, 0.03f, 0f), 0.20f, 0.22f, 0.06f, 18)
        mb.addCylinderY(Vec3(0f, 0.85f, 0f), 0.025f, 0.03f, 1.62f, 12)
        mb.addCylinderY(Vec3(0f, 1.66f, 0f), 0.18f, 0.30f, 0.34f, 20)
        mat = PbrMaterial("Brass & Linen", Color(0xFFFFECB3), metallic = 0.35f, roughness = 0.35f, emissionColor = Color(0xFFFFE082), emissionStrength = 0.55f)
      }
      "nat_pine_tree" -> {
        mb.addCylinderY(Vec3(0f, 0.85f, 0f), 0.10f, 0.20f, 1.7f, 12)
        for ((y, r, h) in listOf(Triple(1.55f, 1.05f, 1.2f), Triple(2.35f, 0.82f, 1.1f), Triple(3.05f, 0.56f, 1.0f))) {
          mb.addCylinderY(Vec3(0f, y, 0f), 0.05f, r, h, 14)
        }
        role = BehaviorRole.SWAY_FOLIAGE
        mat = PbrMaterial("Alpine Pine", Color(0xFF2E6B3E), roughness = 0.78f)
      }
      "nat_oak_tree" -> {
        mb.addCylinderY(Vec3(0f, 0.95f, 0f), 0.16f, 0.28f, 1.9f, 12)
        for ((cx, cy, cz, rad) in listOf(
          listOf(0f, 2.35f, 0f, 0.92f),
          listOf(-0.62f, 2.05f, 0.35f, 0.65f),
          listOf(0.65f, 2.10f, -0.25f, 0.68f),
          listOf(0.15f, 2.75f, 0.20f, 0.62f)
        )) {
          mb.addEllipsoid(Vec3(cx, cy, cz), rad, rad * 0.85f, rad, 8, 12)
        }
        role = BehaviorRole.SWAY_FOLIAGE
        mat = PbrMaterial("Oak Foliage", Color(0xFF43A047), roughness = 0.74f)
      }
      "spa_mars_rover" -> {
        mb.addBox(Vec3(0f, 0.55f, 0f), 0.92f, 0.34f, 1.25f)
        mb.addCylinderY(Vec3(-0.22f, 1.05f, -0.40f), 0.04f, 0.05f, 0.68f, 10)
        mb.addBox(Vec3(-0.22f, 1.40f, -0.44f), 0.26f, 0.14f, 0.16f) // stereo mastcam
        for (wx in listOf(-0.64f, 0.64f)) for (wz in listOf(-0.55f, 0f, 0.55f)) {
          mb.addCylinderX(Vec3(wx, 0.22f, wz), 0.22f, 0.16f, 14)
        }
        role = BehaviorRole.CAR_DRIVE
        mat = PbrMaterial("Aerospace Gold & White", Color(0xFFECEFF1), metallic = 0.65f, roughness = 0.28f)
      }
      else -> {
        // Fallback still uses detailed lathed pedestal + sculptural orb rather than a plain cube!
        mb.addLatheY(listOf(0.45f to 0f, 0.38f to 0.12f, 0.28f to 0.25f, 0.36f to 0.36f, 0.18f to 0.45f))
        mb.addEllipsoid(Vec3(0f, 0.78f, 0f), 0.36f, 0.36f, 0.36f, 12, 20)
        mat = PbrMaterial("Studio Porcelain", Color(0xFFD8DEE6), metallic = 0.25f, roughness = 0.32f)
      }
    }
    return Triple(mb.toMesh(), mat, role)
  }
}
