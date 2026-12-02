package com.example.model3d

enum class SelectionMode {
  VERTEX,
  EDGE,
  FACE
}

enum class ObjectMode {
  OBJECT,
  EDIT,
  SCULPT,
  POSE
}

enum class ShadingMode {
  WIREFRAME,
  SOLID,
  MATERIAL_PREVIEW,
  REALISTIC_PREVIEW,
  RENDERED,
  FINAL_RENDER
}

enum class SkyMode(val label: String) {
  AUTO_TIME("Auto Time of Day"),
  DAY_SKY("Daylight Sky"),
  NIGHT_SKY("Starry Night Sky"),
  CUSTOM_SKY("Custom Sky / HDRI")
}

enum class WeatherPreset(val label: String) {
  CLEAR("Clear Sky"),
  CLOUDY("Partly Cloudy"),
  RAIN("Rain Showers"),
  SNOW("Snowfall"),
  FOG("Atmospheric Fog"),
  WIND("Windy Breeze"),
  STORM("Thunderstorm")
}

enum class MatCapPreset {
  STUDIO_GRAY,
  SHINY_CHROME,
  CLAY_RED,
  EMERALD,
  OBSIDIAN,
  GOLD
}

enum class TextureType(val label: String) {
  NONE("Solid"),
  CHECKER("Checker"),
  NOISE("Noise"),
  VORONOI("Voronoi"),
  WOOD("Wood"),
  BRICK("Brick"),
  GRID("UV Grid"),
  CONCRETE("Concrete"),
  MARBLE("Marble"),
  TILES("Ceramic Tiles"),
  STONE("Stone Floor"),
  WAVE("Wave / Ripple"),
  GRADIENT("Gradient"),
  ASPHALT("Asphalt"),
  SAND("Sand"),
  FABRIC("Fabric"),
  LEATHER("Leather"),
  METAL_PANEL("Metal Panels"),
  CUSTOM_IMAGE("Image")
}

enum class InputControlMode(val label: String) {
  TOUCH("Touch Mode"),
  KEYBOARD_MOUSE("Keyboard + Mouse"),
  HYBRID("Hybrid (Touch + Mouse/Keys)")
}

enum class ShaderType(val label: String) {
  PRINCIPLED("Principled BSDF"),
  GLASS("Glass BSDF"),
  WATER("Water BSDF"),
  FIRE("Volumetric Fire"),
  SMOKE("Volumetric Smoke"),
  VOLUME("Principled Volume"),
  SUBSURFACE("Subsurface SSS"),
  EMISSION("Emission"),
  TRANSPARENT("Transparent")
}

enum class HdriPreset(val label: String) {
  NONE("Dark Studio"),
  STUDIO_NEUTRAL("Softbox HDRI"),
  SUNSET_GOLDEN("Sunset HDRI"),
  NIGHT_NEON("Neon HDRI"),
  OVERCAST_OUTDOOR("Outdoor Sky")
}

enum class UvUnwrapMethod(val label: String) {
  BOX("Box Project"),
  PLANAR_TOP("Planar Top"),
  SPHERICAL("Spherical"),
  CYLINDRICAL("Cylindrical")
}

enum class BooleanOp(val label: String) {
  UNION("Union"),
  DIFFERENCE("Difference"),
  INTERSECT("Intersect")
}

enum class QualityMode(val label: String) {
  AUTO("Auto (Adaptive)"),
  HIGH("High Quality"),
  BALANCED("Balanced (4GB)"),
  LOW_POLY("Low-Poly Fast")
}

data class ShapeKey(
  val id: String,
  var name: String,
  var weight: Float = 0f,
  val vertexOffsets: MutableMap<Int, Vec3> = mutableMapOf()
) {
  fun clone(): ShapeKey = ShapeKey(id, name, weight, HashMap(vertexOffsets))
}

data class Vertex(
  val id: Int,
  var position: Vec3,
  var normal: Vec3 = Vec3.UP,
  var uv: Vec2 = Vec2.ZERO,
  var isSelected: Boolean = false,
  var mask: Float = 0f,
  val boneWeights: MutableMap<String, Float> = mutableMapOf()
) {
  fun copyVertex(newId: Int = id): Vertex = Vertex(
    id = newId,
    position = position,
    normal = normal,
    uv = uv,
    isSelected = isSelected,
    mask = mask,
    boneWeights = HashMap(boneWeights)
  )
}

data class Edge(
  val v1: Int,
  val v2: Int,
  var isSelected: Boolean = false
) {
  fun contains(v: Int): Boolean = v1 == v || v2 == v
  fun other(v: Int): Int = if (v1 == v) v2 else v1
  fun matches(a: Int, b: Int): Boolean = (v1 == a && v2 == b) || (v1 == b && v2 == a)
}

data class Face(
  val id: Int,
  val vertexIndices: List<Int>,
  var normal: Vec3 = Vec3.UP,
  var isSelected: Boolean = false,
  var materialIndex: Int = 0
) {
  fun copyFace(newId: Int = id): Face = Face(
    id = newId,
    vertexIndices = ArrayList(vertexIndices),
    normal = normal,
    isSelected = isSelected,
    materialIndex = materialIndex
  )
}
