package com.example.vehicle

import androidx.compose.ui.graphics.Color
import com.example.animation.AnimProp
import com.example.animation.InterpolationMode
import com.example.animation.TimelineController
import com.example.engine.PbrMaterial
import com.example.engine.SceneObject
import com.example.engine.Transform3D
import com.example.model3d.Face
import com.example.model3d.Mat4
import com.example.model3d.Mesh3D
import com.example.model3d.ShaderType
import com.example.model3d.UvUnwrapMethod
import com.example.model3d.Vec2
import com.example.model3d.Vec3
import com.example.model3d.Vertex
import com.example.model3d.unwrapUvs
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

enum class VehicleType(val label: String, val category: String, val description: String) {
  SEDAN("Executive Sedan", "Ground", "Sculpted 4-door fastback sedan with alloy wheels, cabin glass, hinged doors & headlights"),
  SUV("All-Terrain SUV", "Ground", "Lifted 4x4 SUV with flared wheel arches, roof rails, spare carrier & off-road tires"),
  SPORTS_CAR("GT Sports Coupe", "Ground", "Low-slung aerodynamic supercar with sculpted air intakes, rear diffuser & GT wing"),
  MOTORCYCLE("Sport Motorcycle", "Ground", "Streamlined fairings, twin forks, sculpted fuel tank & dual spoked wheels"),
  TRUCK("Cargo Hauler Truck", "Ground", "Aero sleeper cab + ribbed cargo box + 6-wheel heavy duty drivetrain"),
  BUS("Transit Coach Bus", "Ground", "Panoramic curved-windshield passenger coach with panoramic side glazing & 6 wheels"),
  AIRPLANE("Twin-Prop Aircraft", "Air", "Swept fuselage, airfoil wings, tail stabilizers, tricycle gear & twin spinning propellers"),
  HELICOPTER("Utility Helicopter", "Air", "Teardrop glass cockpit, landing skids, tapered tail boom, main & tail rotors"),
  BOAT("Speed Cruiser Boat", "Water", "Deep-V planing hull, swept windshield deck, twin outboards & sculpted cabin")
}

enum class VehicleDrivePath(val label: String) {
  STRAIGHT_CRUISE("Straight Cruise"),
  OVAL_TRACK("Oval Circuit"),
  FIGURE_EIGHT("Figure-8 Turn"),
  AIR_ORBIT("Banking Orbit")
}

data class VehicleBuildSpec(
  val type: VehicleType = VehicleType.SPORTS_CAR,
  val bodyColor: Color = Color(0xFFD32F2F),
  val accentColor: Color = Color(0xFF263238),
  val doorOpenDeg: Float = 0f,
  val headlightsOn: Boolean = true,
  val animatePath: Boolean = false,
  val drivePath: VehicleDrivePath = VehicleDrivePath.OVAL_TRACK,
  val cameraFollow: Boolean = false,
  val speedMps: Float = 9.0f,
  val scale: Float = 1.0f
)

data class VehicleWheelRef(
  val obj: SceneObject,
  val localOffset: Vec3,
  val radius: Float,
  val isFrontSteerable: Boolean
)

data class VehicleRotorRef(
  val obj: SceneObject,
  val localOffset: Vec3,
  val axis: String, // "Y" or "Z" or "X"
  val rpmSpeedDegPerSec: Float
)

data class VehicleAssembly(
  val rootObj: SceneObject,
  val wheelRefs: List<VehicleWheelRef>,
  val rotorRefs: List<VehicleRotorRef>,
  val attachableSubObjects: List<SceneObject>, // static child parts like cabin glass, doors, headlights
  val allObjects: List<SceneObject>
)

data class VehicleControlState(
  val rootObjectId: String,
  val label: String,
  val type: VehicleType,
  val speedMps: Float = 0f,
  val steerAngleDeg: Float = 0f,
  val wheelSpinDeg: Float = 0f,
  val rotorSpinDeg: Float = 0f,
  val altitude: Float = 0f,
  val headlightsOn: Boolean = true,
  val spotLightId: String? = null,
  val hasBakedPath: Boolean = false
)

/**
 * Procedural High-Detail Multi-Part Vehicle Studio Engine.
 * Builds smooth contoured curved hulls, fenders, alloy wheels, glass canopies, rotors, and propellers
 * with real hierarchy-synchronized driving & flight keyframe animation.
 */
object VehicleStudioEngine {

  private class MeshAccumulator {
    val verts = mutableListOf<Vertex>()
    val faces = mutableListOf<Face>()
    private var nextV = 0
    private var nextF = 0

    fun addLoftedProfile(
      sections: List<List<Vec3>>,
      closedLoops: Boolean = true,
      capEnds: Boolean = true
    ) {
      if (sections.size < 2) return
      val ringCount = sections.size
      val ptsPerRing = sections.first().size
      if (ptsPerRing < 3) return
      val normalized = sections.map { ring ->
        if (ring.size == ptsPerRing) ring
        else {
          val res = ArrayList<Vec3>(ptsPerRing)
          for (i in 0 until ptsPerRing) {
            val f = (i.toFloat() / ptsPerRing) * ring.size
            val idx0 = f.toInt() % ring.size
            val idx1 = (idx0 + 1) % ring.size
            val frac = f - f.toInt()
            res.add(ring[idx0].lerp(ring[idx1], frac))
          }
          res
        }
      }
      val starts = IntArray(ringCount)
      for (r in 0 until ringCount) {
        starts[r] = nextV
        val ring = normalized[r]
        val vCoord = r.toFloat() / (ringCount - 1).coerceAtLeast(1)
        for (p in 0 until ptsPerRing) {
          val uCoord = p.toFloat() / ptsPerRing
          verts.add(Vertex(nextV++, ring[p], uv = Vec2(uCoord, vCoord)))
        }
      }
      val edgeLimit = if (closedLoops) ptsPerRing else ptsPerRing - 1
      for (r in 0 until ringCount - 1) {
        val a0 = starts[r]
        val b0 = starts[r + 1]
        for (p in 0 until edgeLimit) {
          val pNext = (p + 1) % ptsPerRing
          faces.add(Face(nextF++, listOf(a0 + p, a0 + pNext, b0 + pNext, b0 + p)))
        }
      }
      if (capEnds && closedLoops) {
        val firstRing = normalized.first()
        val fCenter = firstRing.fold(Vec3.ZERO) { acc, p -> acc + p } / firstRing.size.toFloat()
        val fCenterId = nextV++
        verts.add(Vertex(fCenterId, fCenter, uv = Vec2(0.5f, 0f)))
        val fCapStart = nextV
        for (p in 0 until ptsPerRing) {
          verts.add(Vertex(nextV++, firstRing[p], uv = Vec2(p.toFloat() / ptsPerRing, 0f)))
        }
        for (p in 0 until ptsPerRing) {
          val pNext = (p + 1) % ptsPerRing
          faces.add(Face(nextF++, listOf(fCenterId, fCapStart + pNext, fCapStart + p)))
        }

        val lastRing = normalized.last()
        val lCenter = lastRing.fold(Vec3.ZERO) { acc, p -> acc + p } / lastRing.size.toFloat()
        val lCenterId = nextV++
        verts.add(Vertex(lCenterId, lCenter, uv = Vec2(0.5f, 1f)))
        val lCapStart = nextV
        for (p in 0 until ptsPerRing) {
          verts.add(Vertex(nextV++, lastRing[p], uv = Vec2(p.toFloat() / ptsPerRing, 1f)))
        }
        for (p in 0 until ptsPerRing) {
          val pNext = (p + 1) % ptsPerRing
          faces.add(Face(nextF++, listOf(lCenterId, lCapStart + p, lCapStart + pNext)))
        }
      }
    }

    /**
     * Generates a smooth super-ellipsoidal rounded car/hull cross-section ring at Z with rounded shoulder bevels.
     */
    fun superEllipseRing(
      zPos: Float,
      yBottom: Float,
      yTop: Float,
      halfWidthBottom: Float,
      halfWidthTop: Float,
      shoulderHeightRatio: Float = 0.56f,
      roundness: Float = 0.22f,
      segments: Int = 20
    ): List<Vec3> {
      val pts = ArrayList<Vec3>(segments)
      val h = (yTop - yBottom).coerceAtLeast(0.05f)
      val yMid = yBottom + h * shoulderHeightRatio
      for (i in 0 until segments) {
        val th = (2.0 * PI * i / segments).toFloat()
        val cx = cos(th)
        val sy = sin(th)
        // Smooth super-ellipse shaping so bottom sits flat-ish & top arches smoothly
        val signX = if (cx >= 0f) 1f else -1f
        val ax = kotlin.math.abs(cx)
        val rxInterp = if (sy >= 0f) {
          halfWidthBottom + (halfWidthTop - halfWidthBottom) * sy
        } else {
          halfWidthBottom * (1f - 0.08f * (-sy))
        }
        val shapedX = signX * ax.toDouble().pow((1.0 - roundness).coerceIn(0.45, 0.92)).toFloat() * rxInterp
        val shapedY = if (sy >= 0f) {
          yMid + (yTop - yMid) * sy.toDouble().pow(0.78).toFloat()
        } else {
          yMid - (yMid - yBottom) * (-sy).toDouble().pow(0.65).toFloat()
        }
        pts.add(Vec3(shapedX, shapedY, zPos))
      }
      return pts
    }

    fun addCylinderX(center: Vec3, radius: Float, length: Float, segments: Int = 24) {
      val half = length * 0.5f
      val r0 = (0 until segments).map { i ->
        val th = (2.0 * PI * i / segments).toFloat()
        Vec3(center.x - half, center.y + radius * cos(th), center.z + radius * sin(th))
      }
      val r1 = (0 until segments).map { i ->
        val th = (2.0 * PI * i / segments).toFloat()
        Vec3(center.x + half, center.y + radius * cos(th), center.z + radius * sin(th))
      }
      addLoftedProfile(listOf(r0, r1), closedLoops = true, capEnds = true)
    }

    fun addCylinderY(center: Vec3, radiusTop: Float, radiusBottom: Float, height: Float, segments: Int = 24) {
      val half = height * 0.5f
      val r0 = (0 until segments).map { i ->
        val th = (2.0 * PI * i / segments).toFloat()
        Vec3(center.x + radiusBottom * cos(th), center.y - half, center.z + radiusBottom * sin(th))
      }
      val r1 = (0 until segments).map { i ->
        val th = (2.0 * PI * i / segments).toFloat()
        Vec3(center.x + radiusTop * cos(th), center.y + half, center.z + radiusTop * sin(th))
      }
      addLoftedProfile(listOf(r0, r1), closedLoops = true, capEnds = true)
    }

    fun addTorusAroundX(center: Vec3, majorR: Float, minorR: Float, majorSeg: Int = 28, minorSeg: Int = 14) {
      val sections = ArrayList<List<Vec3>>(majorSeg + 1)
      for (i in 0..majorSeg) {
        val u = (2.0 * PI * i / majorSeg).toFloat()
        val cu = cos(u)
        val su = sin(u)
        val ring = ArrayList<Vec3>(minorSeg)
        for (j in 0 until minorSeg) {
          val v = (2.0 * PI * j / minorSeg).toFloat()
          val radial = majorR + minorR * cos(v)
          val x = center.x + minorR * sin(v)
          val y = center.y + radial * cu
          val z = center.z + radial * su
          ring.add(Vec3(x, y, z))
        }
        sections.add(ring)
      }
      addLoftedProfile(sections, closedLoops = true, capEnds = false)
    }

    fun addEllipsoid(center: Vec3, rx: Float, ry: Float, rz: Float, rings: Int = 10, segs: Int = 18) {
      val sections = ArrayList<List<Vec3>>(rings + 1)
      for (r in 0..rings) {
        val phi = (PI * r / rings).toFloat()
        val y = center.y + ry * cos(phi)
        val sp = max(0.04f, sin(phi))
        val ring = (0 until segs).map { s ->
          val th = (2.0 * PI * s / segs).toFloat()
          Vec3(center.x + rx * sp * cos(th), y, center.z + rz * sp * sin(th))
        }
        sections.add(ring)
      }
      addLoftedProfile(sections, closedLoops = true, capEnds = false)
    }

    fun addWingAirfoil(
      rootCenter: Vec3,
      tipCenter: Vec3,
      rootChord: Float,
      tipChord: Float,
      rootThick: Float,
      tipThick: Float,
      spanSections: Int = 6,
      chordSegs: Int = 16
    ) {
      val sections = ArrayList<List<Vec3>>(spanSections)
      for (s in 0 until spanSections) {
        val t = s.toFloat() / (spanSections - 1).coerceAtLeast(1)
        val cx = rootCenter.x + (tipCenter.x - rootCenter.x) * t
        val cy = rootCenter.y + (tipCenter.y - rootCenter.y) * t
        val cz = rootCenter.z + (tipCenter.z - rootCenter.z) * t
        val chord = rootChord + (tipChord - rootChord) * t
        val thick = rootThick + (tipThick - rootThick) * t
        val ring = (0 until chordSegs).map { k ->
          val th = (2.0 * PI * k / chordSegs).toFloat()
          // Cambered teardrop airfoil
          val u = (1f - cos(th)) * 0.5f // 0 trailing -> 1 leading? Let's make cos>0 leading
          val xLocal = cx
          val zLocal = cz + cos(th) * (chord * 0.5f)
          val camber = sin(u * PI.toFloat()) * thick * 0.18f
          val taperTail = 0.45f + 0.55f * ((cos(th) + 1f) * 0.5f)
          val yLocal = cy + sin(th) * (thick * 0.5f) * taperTail + camber
          Vec3(xLocal, yLocal, zLocal)
        }
        sections.add(ring)
      }
      addLoftedProfile(sections, closedLoops = true, capEnds = true)
    }

    fun toMesh(): Mesh3D {
      val m = Mesh3D(verts, mutableListOf(), faces)
      m.rebuildEdges()
      m.recalculateNormals()
      m.unwrapUvs(UvUnwrapMethod.BOX)
      m.markDirty()
      return m
    }
  }

  /**
   * Builds a standalone spoked wheel + grooved tire centered at origin, axle along X axis.
   */
  fun buildWheelMesh(radius: Float = 0.36f, width: Float = 0.24f, tireSegments: Int = 28): Mesh3D {
    val acc = MeshAccumulator()
    val minorR = radius * 0.28f
    val majorR = radius - minorR
    // Tire tread & sidewall torus
    acc.addTorusAroundX(Vec3.ZERO, majorR = majorR, minorR = minorR, majorSeg = tireSegments, minorSeg = 14)
    // Inner alloy drum & center hub
    acc.addCylinderX(Vec3.ZERO, radius = majorR * 0.86f, length = width * 0.72f, segments = tireSegments)
    acc.addCylinderX(Vec3(0f, 0f, 0f), radius = majorR * 0.28f, length = width * 0.92f, segments = 16)
    // 5 sculpted alloy spokes on both sides
    for (k in 0 until 5) {
      val ang = (2.0 * PI * k / 5.0).toFloat()
      val cy = cos(ang) * (majorR * 0.50f)
      val cz = sin(ang) * (majorR * 0.50f)
      val r0 = (0 until 8).map { s ->
        val th = (2.0 * PI * s / 8).toFloat()
        Vec3(width * 0.28f + 0.03f * cos(th), 0.035f * sin(th), 0.035f * cos(th))
      }
      val r1 = (0 until 8).map { s ->
        val th = (2.0 * PI * s / 8).toFloat()
        Vec3(width * 0.32f + 0.025f * cos(th), cy + 0.028f * sin(th), cz + 0.028f * cos(th))
      }
      acc.addLoftedProfile(listOf(r0, r1), closedLoops = true, capEnds = true)
    }
    return acc.toMesh()
  }

  private fun buildBodyMesh(spec: VehicleBuildSpec): Mesh3D {
    val acc = MeshAccumulator()
    when (spec.type) {
      VehicleType.SPORTS_CAR -> {
        val sections = listOf(
          acc.superEllipseRing(-2.15f, 0.24f, 0.52f, 0.76f, 0.54f, 0.45f, 0.34f, 22),
          acc.superEllipseRing(-1.60f, 0.20f, 0.72f, 0.92f, 0.74f, 0.50f, 0.28f, 22),
          acc.superEllipseRing(-0.92f, 0.19f, 0.78f, 0.96f, 0.82f, 0.54f, 0.25f, 22),
          acc.superEllipseRing(-0.25f, 0.19f, 1.16f, 0.97f, 0.68f, 0.52f, 0.28f, 22),
          acc.superEllipseRing(0.55f, 0.19f, 1.20f, 0.98f, 0.66f, 0.50f, 0.28f, 22),
          acc.superEllipseRing(1.30f, 0.22f, 0.96f, 0.96f, 0.74f, 0.55f, 0.26f, 22),
          acc.superEllipseRing(2.05f, 0.28f, 0.84f, 0.86f, 0.72f, 0.60f, 0.24f, 22)
        )
        acc.addLoftedProfile(sections, closedLoops = true, capEnds = true)
        // Rear GT aerodynamic spoiler wing + dual pylons
        acc.addWingAirfoil(Vec3(-0.78f, 1.06f, 1.88f), Vec3(0.78f, 1.06f, 1.88f), 0.30f, 0.24f, 0.05f, 0.04f)
        acc.addCylinderY(Vec3(-0.42f, 0.95f, 1.88f), 0.03f, 0.045f, 0.24f, 10)
        acc.addCylinderY(Vec3(0.42f, 0.95f, 1.88f), 0.03f, 0.045f, 0.24f, 10)
      }
      VehicleType.SEDAN -> {
        val sections = listOf(
          acc.superEllipseRing(-2.12f, 0.25f, 0.62f, 0.78f, 0.62f, 0.50f, 0.28f, 22),
          acc.superEllipseRing(-1.42f, 0.22f, 0.88f, 0.92f, 0.80f, 0.58f, 0.24f, 22),
          acc.superEllipseRing(-0.70f, 0.22f, 1.32f, 0.93f, 0.70f, 0.52f, 0.22f, 22),
          acc.superEllipseRing(0.35f, 0.22f, 1.36f, 0.93f, 0.70f, 0.52f, 0.22f, 22),
          acc.superEllipseRing(1.12f, 0.24f, 1.24f, 0.92f, 0.72f, 0.55f, 0.22f, 22),
          acc.superEllipseRing(1.85f, 0.28f, 0.94f, 0.88f, 0.76f, 0.62f, 0.24f, 22),
          acc.superEllipseRing(2.14f, 0.32f, 0.82f, 0.78f, 0.66f, 0.58f, 0.26f, 22)
        )
        acc.addLoftedProfile(sections, closedLoops = true, capEnds = true)
      }
      VehicleType.SUV -> {
        val sections = listOf(
          acc.superEllipseRing(-2.18f, 0.36f, 0.84f, 0.88f, 0.74f, 0.52f, 0.20f, 22),
          acc.superEllipseRing(-1.45f, 0.34f, 1.04f, 1.00f, 0.88f, 0.60f, 0.18f, 22),
          acc.superEllipseRing(-0.78f, 0.34f, 1.62f, 1.02f, 0.80f, 0.50f, 0.16f, 22),
          acc.superEllipseRing(0.85f, 0.34f, 1.64f, 1.02f, 0.80f, 0.50f, 0.16f, 22),
          acc.superEllipseRing(1.85f, 0.36f, 1.56f, 0.98f, 0.80f, 0.52f, 0.18f, 22),
          acc.superEllipseRing(2.22f, 0.40f, 1.32f, 0.90f, 0.76f, 0.55f, 0.20f, 22)
        )
        acc.addLoftedProfile(sections, closedLoops = true, capEnds = true)
        // Roof rack rails & rear mounted spare wheel cover
        acc.addCylinderY(Vec3(-0.62f, 1.68f, 0.15f), 0.03f, 0.03f, 0.06f, 10)
        acc.addCylinderY(Vec3(0.62f, 1.68f, 0.15f), 0.03f, 0.03f, 0.06f, 10)
        acc.addEllipsoid(Vec3(0f, 1.02f, 2.26f), 0.38f, 0.38f, 0.14f, rings = 8, segs = 20)
      }
      VehicleType.MOTORCYCLE -> {
        // Sculpted aero fairing, fuel tank, seat & swingarm
        val fairing = listOf(
          acc.superEllipseRing(-1.05f, 0.44f, 0.88f, 0.16f, 0.12f, 0.55f, 0.35f, 18),
          acc.superEllipseRing(-0.62f, 0.38f, 1.06f, 0.26f, 0.22f, 0.55f, 0.32f, 18),
          acc.superEllipseRing(-0.15f, 0.42f, 0.98f, 0.24f, 0.20f, 0.55f, 0.30f, 18),
          acc.superEllipseRing(0.42f, 0.50f, 0.78f, 0.18f, 0.15f, 0.55f, 0.28f, 18),
          acc.superEllipseRing(0.95f, 0.62f, 0.84f, 0.14f, 0.10f, 0.55f, 0.32f, 18)
        )
        acc.addLoftedProfile(fairing, closedLoops = true, capEnds = true)
        // Twin front fork tubes & handlebars
        acc.addCylinderY(Vec3(-0.11f, 0.64f, -0.78f), 0.032f, 0.032f, 0.72f, 12)
        acc.addCylinderY(Vec3(0.11f, 0.64f, -0.78f), 0.032f, 0.032f, 0.72f, 12)
        acc.addCylinderX(Vec3(0f, 0.98f, -0.66f), 0.024f, 0.68f, 12)
      }
      VehicleType.TRUCK -> {
        // Aero tractor cab (front Z < 0) + cargo trailer box (Z > 0)
        val cab = listOf(
          acc.superEllipseRing(-2.65f, 0.42f, 1.18f, 0.98f, 0.86f, 0.48f, 0.20f, 20),
          acc.superEllipseRing(-2.05f, 0.40f, 1.44f, 1.06f, 0.94f, 0.52f, 0.18f, 20),
          acc.superEllipseRing(-1.45f, 0.40f, 2.28f, 1.08f, 0.92f, 0.48f, 0.16f, 20),
          acc.superEllipseRing(-0.65f, 0.42f, 2.34f, 1.08f, 0.94f, 0.48f, 0.16f, 20)
        )
        acc.addLoftedProfile(cab, closedLoops = true, capEnds = true)
        val cargo = listOf(
          acc.superEllipseRing(-0.45f, 0.62f, 2.62f, 1.14f, 1.10f, 0.50f, 0.10f, 20),
          acc.superEllipseRing(0.95f, 0.62f, 2.62f, 1.14f, 1.10f, 0.50f, 0.10f, 20),
          acc.superEllipseRing(2.45f, 0.62f, 2.62f, 1.14f, 1.10f, 0.50f, 0.10f, 20)
        )
        acc.addLoftedProfile(cargo, closedLoops = true, capEnds = true)
        // Chassis rail underneath
        acc.addLoftedProfile(
          listOf(
            acc.superEllipseRing(-2.3f, 0.36f, 0.62f, 0.68f, 0.68f, 0.5f, 0.15f, 12),
            acc.superEllipseRing(2.3f, 0.36f, 0.62f, 0.68f, 0.68f, 0.5f, 0.15f, 12)
          ),
          closedLoops = true,
          capEnds = true
        )
      }
      VehicleType.BUS -> {
        val coach = listOf(
          acc.superEllipseRing(-3.10f, 0.42f, 1.72f, 0.96f, 0.84f, 0.45f, 0.24f, 22),
          acc.superEllipseRing(-2.70f, 0.36f, 2.38f, 1.08f, 0.98f, 0.50f, 0.18f, 22),
          acc.superEllipseRing(-1.00f, 0.36f, 2.42f, 1.10f, 1.00f, 0.50f, 0.16f, 22),
          acc.superEllipseRing(1.00f, 0.36f, 2.42f, 1.10f, 1.00f, 0.50f, 0.16f, 22),
          acc.superEllipseRing(2.85f, 0.38f, 2.36f, 1.06f, 0.96f, 0.50f, 0.18f, 22),
          acc.superEllipseRing(3.15f, 0.48f, 2.10f, 0.94f, 0.82f, 0.50f, 0.24f, 22)
        )
        acc.addLoftedProfile(coach, closedLoops = true, capEnds = true)
      }
      VehicleType.AIRPLANE -> {
        // Streamlined cylindrical/ellipsoidal fuselage
        val fuselage = listOf(
          acc.superEllipseRing(-2.45f, 1.08f, 1.24f, 0.08f, 0.08f, 0.5f, 0.5f, 22),
          acc.superEllipseRing(-1.95f, 0.82f, 1.48f, 0.38f, 0.36f, 0.5f, 0.45f, 22),
          acc.superEllipseRing(-1.00f, 0.72f, 1.74f, 0.54f, 0.48f, 0.48f, 0.42f, 22),
          acc.superEllipseRing(0.45f, 0.72f, 1.72f, 0.52f, 0.46f, 0.48f, 0.42f, 22),
          acc.superEllipseRing(1.75f, 0.92f, 1.50f, 0.30f, 0.26f, 0.50f, 0.45f, 22),
          acc.superEllipseRing(2.55f, 1.12f, 1.34f, 0.12f, 0.10f, 0.50f, 0.48f, 22)
        )
        acc.addLoftedProfile(fuselage, closedLoops = true, capEnds = true)
        // Left & Right main swept wings
        acc.addWingAirfoil(Vec3(-0.35f, 1.02f, -0.30f), Vec3(-2.85f, 1.14f, 0.18f), 1.05f, 0.44f, 0.16f, 0.07f)
        acc.addWingAirfoil(Vec3(0.35f, 1.02f, -0.30f), Vec3(2.85f, 1.14f, 0.18f), 1.05f, 0.44f, 0.16f, 0.07f)
        // Horizontal tailplane + Vertical fin
        acc.addWingAirfoil(Vec3(-0.10f, 1.22f, 2.15f), Vec3(-1.05f, 1.26f, 2.35f), 0.52f, 0.26f, 0.08f, 0.04f)
        acc.addWingAirfoil(Vec3(0.10f, 1.22f, 2.15f), Vec3(1.05f, 1.26f, 2.35f), 0.52f, 0.26f, 0.08f, 0.04f)
        // Vertical fin built via lofted sections
        val fin = listOf(
          listOf(Vec3(-0.05f, 1.28f, 1.72f), Vec3(0.05f, 1.28f, 1.72f), Vec3(0.03f, 1.28f, 2.52f), Vec3(-0.03f, 1.28f, 2.52f)),
          listOf(Vec3(-0.03f, 2.18f, 2.15f), Vec3(0.03f, 2.18f, 2.15f), Vec3(0.015f, 2.18f, 2.62f), Vec3(-0.015f, 2.18f, 2.62f))
        )
        acc.addLoftedProfile(fin, closedLoops = true, capEnds = true)
        // Landing gear struts
        acc.addCylinderY(Vec3(0f, 0.52f, -1.65f), 0.04f, 0.04f, 0.58f, 10)
        acc.addCylinderY(Vec3(-0.75f, 0.54f, 0.15f), 0.045f, 0.045f, 0.62f, 10)
        acc.addCylinderY(Vec3(0.75f, 0.54f, 0.15f), 0.045f, 0.045f, 0.62f, 10)
      }
      VehicleType.HELICOPTER -> {
        // Teardrop cabin + engine cowling + tapered tail boom + skids
        val pod = listOf(
          acc.superEllipseRing(-1.75f, 0.74f, 1.22f, 0.24f, 0.18f, 0.45f, 0.45f, 22),
          acc.superEllipseRing(-1.05f, 0.56f, 1.76f, 0.66f, 0.52f, 0.42f, 0.40f, 22),
          acc.superEllipseRing(0.05f, 0.54f, 1.88f, 0.72f, 0.56f, 0.45f, 0.36f, 22),
          acc.superEllipseRing(0.95f, 0.72f, 1.78f, 0.46f, 0.34f, 0.50f, 0.38f, 22),
          acc.superEllipseRing(2.85f, 1.22f, 1.46f, 0.12f, 0.10f, 0.50f, 0.44f, 22)
        )
        acc.addLoftedProfile(pod, closedLoops = true, capEnds = true)
        // Tail vertical stabilizer
        val tailFin = listOf(
          listOf(Vec3(-0.04f, 1.25f, 2.55f), Vec3(0.04f, 1.25f, 2.55f), Vec3(0.02f, 1.25f, 3.00f), Vec3(-0.02f, 1.25f, 3.00f)),
          listOf(Vec3(-0.02f, 1.98f, 2.82f), Vec3(0.02f, 1.98f, 2.82f), Vec3(0.01f, 1.98f, 3.12f), Vec3(-0.01f, 1.98f, 3.12f))
        )
        acc.addLoftedProfile(tailFin, closedLoops = true, capEnds = true)
        // Rotor mast & twin landing skids
        acc.addCylinderY(Vec3(0f, 1.98f, -0.10f), 0.08f, 0.10f, 0.32f, 14)
        for (side in listOf(-0.62f, 0.62f)) {
          val skidR0 = (0 until 10).map { s ->
            val th = (2.0 * PI * s / 10).toFloat()
            Vec3(side + 0.045f * cos(th), 0.06f + 0.045f * sin(th), -1.35f)
          }
          val skidR1 = (0 until 10).map { s ->
            val th = (2.0 * PI * s / 10).toFloat()
            Vec3(side + 0.045f * cos(th), 0.06f + 0.045f * sin(th), 0.95f)
          }
          acc.addLoftedProfile(listOf(skidR0, skidR1), closedLoops = true, capEnds = true)
          acc.addCylinderY(Vec3(side * 0.92f, 0.36f, -0.70f), 0.035f, 0.035f, 0.60f, 10)
          acc.addCylinderY(Vec3(side * 0.92f, 0.36f, 0.45f), 0.035f, 0.035f, 0.60f, 10)
        }
      }
      VehicleType.BOAT -> {
        // Deep-V boat hull cross-sections
        val sections = listOf(
          listOf(Vec3(0f, 0.48f, -2.55f), Vec3(0.12f, 0.72f, -2.35f), Vec3(0f, 0.80f, -2.35f), Vec3(-0.12f, 0.72f, -2.35f)),
          listOf(Vec3(0f, 0.14f, -1.50f), Vec3(0.72f, 0.52f, -1.50f), Vec3(0.68f, 0.88f, -1.50f), Vec3(0f, 0.96f, -1.50f), Vec3(-0.68f, 0.88f, -1.50f), Vec3(-0.72f, 0.52f, -1.50f)),
          listOf(Vec3(0f, 0.04f, -0.25f), Vec3(1.06f, 0.44f, -0.25f), Vec3(1.02f, 0.92f, -0.25f), Vec3(0f, 1.05f, -0.25f), Vec3(-1.02f, 0.92f, -0.25f), Vec3(-1.06f, 0.44f, -0.25f)),
          listOf(Vec3(0f, 0.06f, 1.10f), Vec3(1.04f, 0.44f, 1.10f), Vec3(1.00f, 0.88f, 1.10f), Vec3(0f, 0.90f, 1.10f), Vec3(-1.00f, 0.88f, 1.10f), Vec3(-1.04f, 0.44f, 1.10f)),
          listOf(Vec3(0f, 0.12f, 2.25f), Vec3(0.94f, 0.44f, 2.25f), Vec3(0.92f, 0.82f, 2.25f), Vec3(0f, 0.82f, 2.25f), Vec3(-0.92f, 0.82f, 2.25f), Vec3(-0.94f, 0.44f, 2.25f))
        )
        // Interpolate smooth 12-point rings for clean hull shading
        val smoothHull = sections.map { poly ->
          val res = ArrayList<Vec3>(12)
          for (i in 0 until 12) {
            val f = (i.toFloat() / 12f) * poly.size
            val idx0 = f.toInt() % poly.size
            val idx1 = (idx0 + 1) % poly.size
            val frac = f - f.toInt()
            res.add(poly[idx0].lerp(poly[idx1], frac))
          }
          res
        }
        acc.addLoftedProfile(smoothHull, closedLoops = true, capEnds = true)
        // Twin outboard engine pods at stern
        acc.addEllipsoid(Vec3(-0.34f, 0.56f, 2.42f), 0.15f, 0.34f, 0.22f, 8, 14)
        acc.addEllipsoid(Vec3(0.34f, 0.56f, 2.42f), 0.15f, 0.34f, 0.22f, 8, 14)
      }
    }
    return acc.toMesh()
  }

  private fun buildGlassCanopyMesh(type: VehicleType): Mesh3D? {
    val acc = MeshAccumulator()
    when (type) {
      VehicleType.SPORTS_CAR, VehicleType.SEDAN, VehicleType.SUV -> {
        val topY = when (type) {
          VehicleType.SUV -> 1.65f
          VehicleType.SEDAN -> 1.38f
          else -> 1.22f
        }
        val zFront = if (type == VehicleType.SUV) -0.82f else -0.68f
        val zRear = if (type == VehicleType.SUV) 1.55f else 0.92f
        val glass = listOf(
          acc.superEllipseRing(zFront, topY - 0.38f, topY - 0.04f, 0.78f, 0.60f, 0.45f, 0.24f, 18),
          acc.superEllipseRing((zFront + zRear) * 0.5f, topY - 0.36f, topY + 0.02f, 0.80f, 0.62f, 0.45f, 0.24f, 18),
          acc.superEllipseRing(zRear, topY - 0.34f, topY - 0.06f, 0.76f, 0.60f, 0.45f, 0.24f, 18)
        )
        acc.addLoftedProfile(glass, closedLoops = true, capEnds = true)
        return acc.toMesh()
      }
      VehicleType.AIRPLANE -> {
        acc.addEllipsoid(Vec3(0f, 1.54f, -1.05f), 0.34f, 0.28f, 0.68f, 10, 18)
        return acc.toMesh()
      }
      VehicleType.HELICOPTER -> {
        acc.addEllipsoid(Vec3(0f, 1.12f, -1.18f), 0.50f, 0.42f, 0.62f, 10, 18)
        return acc.toMesh()
      }
      VehicleType.BOAT -> {
        val shield = listOf(
          acc.superEllipseRing(-0.75f, 0.94f, 1.18f, 0.84f, 0.64f, 0.4f, 0.22f, 16),
          acc.superEllipseRing(0.10f, 0.92f, 1.30f, 0.88f, 0.66f, 0.4f, 0.22f, 16)
        )
        acc.addLoftedProfile(shield, closedLoops = true, capEnds = true)
        return acc.toMesh()
      }
      VehicleType.TRUCK -> {
        acc.addEllipsoid(Vec3(0f, 1.72f, -1.52f), 0.86f, 0.32f, 0.24f, 8, 16)
        return acc.toMesh()
      }
      VehicleType.BUS -> {
        val winBand = listOf(
          acc.superEllipseRing(-2.60f, 1.48f, 2.15f, 1.11f, 1.02f, 0.5f, 0.14f, 18),
          acc.superEllipseRing(2.60f, 1.48f, 2.15f, 1.11f, 1.02f, 0.5f, 0.14f, 18)
        )
        acc.addLoftedProfile(winBand, closedLoops = true, capEnds = true)
        return acc.toMesh()
      }
      VehicleType.MOTORCYCLE -> {
        acc.addEllipsoid(Vec3(0f, 1.04f, -0.82f), 0.18f, 0.18f, 0.24f, 8, 14)
        return acc.toMesh()
      }
    }
  }

  private fun buildRotorMesh(length: Float, bladeCount: Int, aroundY: Boolean): Mesh3D {
    val acc = MeshAccumulator()
    if (aroundY) {
      acc.addCylinderY(Vec3.ZERO, 0.12f, 0.14f, 0.14f, 16)
      for (i in 0 until bladeCount) {
        val ang = (2.0 * PI * i / bladeCount).toFloat()
        val c = cos(ang)
        val s = sin(ang)
        val r0 = (0 until 10).map { k ->
          val th = (2.0 * PI * k / 10).toFloat()
          val local = Vec3(0.08f * cos(th), 0.025f * sin(th), 0.08f)
          Vec3(local.x * c - local.z * s, local.y, local.x * s + local.z * c)
        }
        val r1 = (0 until 10).map { k ->
          val th = (2.0 * PI * k / 10).toFloat()
          val local = Vec3(0.055f * cos(th), 0.015f * sin(th), length)
          Vec3(local.x * c - local.z * s, local.y, local.x * s + local.z * c)
        }
        acc.addLoftedProfile(listOf(r0, r1), closedLoops = true, capEnds = true)
      }
    } else {
      acc.addCylinderX(Vec3.ZERO, 0.08f, 0.16f, 14)
      for (i in 0 until bladeCount) {
        val ang = (2.0 * PI * i / bladeCount).toFloat()
        val c = cos(ang)
        val s = sin(ang)
        val r0 = (0 until 10).map { k ->
          val th = (2.0 * PI * k / 10).toFloat()
          val local = Vec3(0.05f * cos(th), 0.06f, 0.018f * sin(th))
          Vec3(local.x * c - local.y * s, local.x * s + local.y * c, local.z)
        }
        val r1 = (0 until 10).map { k ->
          val th = (2.0 * PI * k / 10).toFloat()
          val local = Vec3(0.032f * cos(th), length, 0.012f * sin(th))
          Vec3(local.x * c - local.y * s, local.x * s + local.y * c, local.z)
        }
        acc.addLoftedProfile(listOf(r0, r1), closedLoops = true, capEnds = true)
      }
    }
    return acc.toMesh()
  }

  private fun buildHeadlightClusterMesh(type: VehicleType): Mesh3D? {
    val acc = MeshAccumulator()
    val zFront = when (type) {
      VehicleType.SPORTS_CAR -> -2.14f
      VehicleType.SEDAN -> -2.10f
      VehicleType.SUV -> -2.16f
      VehicleType.TRUCK -> -2.64f
      VehicleType.BUS -> -3.08f
      VehicleType.MOTORCYCLE -> -1.04f
      else -> return null
    }
    val yLamp = when (type) {
      VehicleType.SUV, VehicleType.TRUCK, VehicleType.BUS -> 0.88f
      VehicleType.MOTORCYCLE -> 0.78f
      else -> 0.44f
    }
    if (type == VehicleType.MOTORCYCLE) {
      acc.addEllipsoid(Vec3(0f, yLamp, zFront), 0.11f, 0.09f, 0.06f, 8, 14)
    } else {
      val xOff = if (type == VehicleType.TRUCK || type == VehicleType.BUS) 0.76f else 0.62f
      acc.addEllipsoid(Vec3(-xOff, yLamp, zFront), 0.16f, 0.08f, 0.06f, 8, 14)
      acc.addEllipsoid(Vec3(xOff, yLamp, zFront), 0.16f, 0.08f, 0.06f, 8, 14)
    }
    return acc.toMesh()
  }

  /**
   * Builds a complete multi-part [VehicleAssembly] using unique ids from [idGen].
   */
  fun buildVehicleAssembly(
    spec: VehicleBuildSpec,
    idGen: (String) -> String
  ): VehicleAssembly {
    val s = spec.scale.coerceIn(0.4f, 3.0f)
    val prefix = spec.type.name.lowercase()
    val bodyMat = PbrMaterial(
      name = "${spec.type.label} Paint",
      baseColor = spec.bodyColor,
      metallic = 0.72f,
      roughness = 0.22f,
      specular = 0.88f,
      clearcoat = 0.75f,
      clearcoatRoughness = 0.08f
    )
    val wheelMat = PbrMaterial(
      name = "Alloy & Rubber",
      baseColor = Color(0xFF23272E),
      metallic = 0.55f,
      roughness = 0.42f,
      specular = 0.72f
    )
    val glassMat = PbrMaterial(
      name = "Tinted Auto Glass",
      baseColor = Color(0xFF81D4FA),
      metallic = 0.05f,
      roughness = 0.08f,
      specular = 0.95f,
      alpha = 0.45f,
      shaderType = ShaderType.GLASS,
      ior = 1.52f,
      transmission = 0.85f
    )

    val root = SceneObject(
      id = idGen("veh_${prefix}"),
      name = spec.type.label,
      mesh = buildBodyMesh(spec),
      transform = Transform3D(scale = Vec3(s, s, s)),
      material = bodyMat
    )

    val attachables = mutableListOf<SceneObject>()
    val wheelRefs = mutableListOf<VehicleWheelRef>()
    val rotorRefs = mutableListOf<VehicleRotorRef>()

    buildGlassCanopyMesh(spec.type)?.let { glassMesh ->
      attachables.add(
        SceneObject(
          id = idGen("veh_glass"),
          name = "${spec.type.label} Cabin Glass",
          mesh = glassMesh,
          transform = Transform3D(scale = Vec3(s, s, s)),
          material = glassMat
        )
      )
    }

    buildHeadlightClusterMesh(spec.type)?.let { lampMesh ->
      attachables.add(
        SceneObject(
          id = idGen("veh_lights"),
          name = "${spec.type.label} Headlights",
          mesh = lampMesh,
          transform = Transform3D(scale = Vec3(s, s, s)),
          material = PbrMaterial(
            name = "Xenon Headlights",
            baseColor = Color(0xFFE3F2FD),
            metallic = 0.1f,
            roughness = 0.12f,
            emissionColor = Color(0xFFFFF8E1),
            emissionStrength = if (spec.headlightsOn) 3.0f else 0.0f
          )
        )
      )
    }

    // Hinged doors for ground passenger cars & SUV
    if (spec.type in setOf(VehicleType.SEDAN, VehicleType.SUV, VehicleType.SPORTS_CAR)) {
      val doorH = if (spec.type == VehicleType.SUV) 0.56f else 0.46f
      val doorY = if (spec.type == VehicleType.SUV) 0.78f else 0.62f
      val doorLen = 0.92f
      val xSide = if (spec.type == VehicleType.SUV) 1.00f else 0.95f
      for ((idx, sx) in listOf(-xSide, xSide).withIndex()) {
        val accDoor = MeshAccumulator()
        val z0 = 0f
        val z1 = doorLen
        val r0 = listOf(Vec3(-0.04f, -doorH * 0.5f, z0), Vec3(0.04f, -doorH * 0.5f, z0), Vec3(0.03f, doorH * 0.5f, z0), Vec3(-0.03f, doorH * 0.5f, z0))
        val r1 = listOf(Vec3(-0.04f, -doorH * 0.5f, z1), Vec3(0.04f, -doorH * 0.5f, z1), Vec3(0.03f, doorH * 0.5f, z1), Vec3(-0.03f, doorH * 0.5f, z1))
        accDoor.addLoftedProfile(listOf(r0, r1), closedLoops = true, capEnds = true)
        val openYaw = if (idx == 0) -spec.doorOpenDeg else spec.doorOpenDeg
        attachables.add(
          SceneObject(
            id = idGen("veh_door"),
            name = "${spec.type.label} Door ${if (idx == 0) "L" else "R"}",
            mesh = accDoor.toMesh(),
            transform = Transform3D(
              position = Vec3(sx * s, doorY * s, -0.45f * s),
              rotation = Vec3(0f, openYaw, 0f),
              scale = Vec3(s, s, s)
            ),
            material = bodyMat.clone()
          )
        )
      }
    }

    // Wheel definitions (localOffset, radius, width, frontSteerable, label)
    data class WSpec(val off: Vec3, val r: Float, val w: Float, val front: Boolean, val lbl: String)
    val wheelSpecs: List<WSpec> = when (spec.type) {
      VehicleType.SPORTS_CAR, VehicleType.SEDAN -> listOf(
        WSpec(Vec3(-0.92f, 0.34f, -1.32f), 0.34f, 0.24f, true, "Wheel FL"),
        WSpec(Vec3(0.92f, 0.34f, -1.32f), 0.34f, 0.24f, true, "Wheel FR"),
        WSpec(Vec3(-0.94f, 0.35f, 1.32f), 0.35f, 0.27f, false, "Wheel RL"),
        WSpec(Vec3(0.94f, 0.35f, 1.32f), 0.35f, 0.27f, false, "Wheel RR")
      )
      VehicleType.SUV -> listOf(
        WSpec(Vec3(-1.00f, 0.44f, -1.38f), 0.44f, 0.30f, true, "Wheel FL"),
        WSpec(Vec3(1.00f, 0.44f, -1.38f), 0.44f, 0.30f, true, "Wheel FR"),
        WSpec(Vec3(-1.00f, 0.44f, 1.36f), 0.44f, 0.30f, false, "Wheel RL"),
        WSpec(Vec3(1.00f, 0.44f, 1.36f), 0.44f, 0.30f, false, "Wheel RR")
      )
      VehicleType.MOTORCYCLE -> listOf(
        WSpec(Vec3(0f, 0.34f, -0.82f), 0.34f, 0.14f, true, "Front Wheel"),
        WSpec(Vec3(0f, 0.34f, 0.80f), 0.34f, 0.18f, false, "Rear Wheel")
      )
      VehicleType.TRUCK -> listOf(
        WSpec(Vec3(-1.04f, 0.48f, -1.85f), 0.48f, 0.30f, true, "Steer Wheel L"),
        WSpec(Vec3(1.04f, 0.48f, -1.85f), 0.48f, 0.30f, true, "Steer Wheel R"),
        WSpec(Vec3(-1.06f, 0.48f, 0.65f), 0.48f, 0.32f, false, "Drive Wheel ML"),
        WSpec(Vec3(1.06f, 0.48f, 0.65f), 0.48f, 0.32f, false, "Drive Wheel MR"),
        WSpec(Vec3(-1.06f, 0.48f, 1.75f), 0.48f, 0.32f, false, "Drive Wheel RL"),
        WSpec(Vec3(1.06f, 0.48f, 1.75f), 0.48f, 0.32f, false, "Drive Wheel RR")
      )
      VehicleType.BUS -> listOf(
        WSpec(Vec3(-1.04f, 0.46f, -2.05f), 0.46f, 0.28f, true, "Front Wheel L"),
        WSpec(Vec3(1.04f, 0.46f, -2.05f), 0.46f, 0.28f, true, "Front Wheel R"),
        WSpec(Vec3(-1.04f, 0.46f, 1.25f), 0.46f, 0.30f, false, "Rear Wheel ML"),
        WSpec(Vec3(1.04f, 0.46f, 1.25f), 0.46f, 0.30f, false, "Rear Wheel MR"),
        WSpec(Vec3(-1.04f, 0.46f, 2.30f), 0.46f, 0.30f, false, "Rear Wheel RL"),
        WSpec(Vec3(1.04f, 0.46f, 2.30f), 0.46f, 0.30f, false, "Rear Wheel RR")
      )
      VehicleType.AIRPLANE -> listOf(
        WSpec(Vec3(0f, 0.22f, -1.65f), 0.22f, 0.14f, true, "Nose Gear"),
        WSpec(Vec3(-0.75f, 0.24f, 0.15f), 0.24f, 0.16f, false, "Main Gear L"),
        WSpec(Vec3(0.75f, 0.24f, 0.15f), 0.24f, 0.16f, false, "Main Gear R")
      )
      VehicleType.HELICOPTER, VehicleType.BOAT -> emptyList()
    }

    for (ws in wheelSpecs) {
      val wObj = SceneObject(
        id = idGen("veh_wheel"),
        name = "${spec.type.label} ${ws.lbl}",
        mesh = buildWheelMesh(radius = ws.r, width = ws.w),
        transform = Transform3D(position = ws.off * s, scale = Vec3(s, s, s)),
        material = wheelMat.clone()
      )
      wheelRefs.add(VehicleWheelRef(wObj, ws.off * s, ws.r * s, ws.front))
    }

    // Rotors & propellers
    val rotorMat = PbrMaterial("Carbon Rotor", spec.accentColor, metallic = 0.65f, roughness = 0.28f)
    when (spec.type) {
      VehicleType.AIRPLANE -> {
        for ((idx, rx) in listOf(-1.15f, 1.15f).withIndex()) {
          val off = Vec3(rx, 1.06f, -0.78f) * s
          val propObj = SceneObject(
            id = idGen("veh_prop"),
            name = "Propeller ${idx + 1}",
            mesh = buildRotorMesh(length = 0.68f, bladeCount = 3, aroundY = false),
            transform = Transform3D(position = off, scale = Vec3(s, s, s)),
            material = rotorMat.clone()
          )
          rotorRefs.add(VehicleRotorRef(propObj, off, "Z", 1080f))
        }
      }
      VehicleType.HELICOPTER -> {
        val mainOff = Vec3(0f, 2.12f, -0.10f) * s
        val mainRotor = SceneObject(
          id = idGen("veh_rotor"),
          name = "Main Rotor",
          mesh = buildRotorMesh(length = 2.65f, bladeCount = 4, aroundY = true),
          transform = Transform3D(position = mainOff, scale = Vec3(s, s, s)),
          material = rotorMat.clone()
        )
        rotorRefs.add(VehicleRotorRef(mainRotor, mainOff, "Y", 900f))

        val tailOff = Vec3(0.10f, 1.72f, 2.95f) * s
        val tailRotor = SceneObject(
          id = idGen("veh_tail_rotor"),
          name = "Tail Rotor",
          mesh = buildRotorMesh(length = 0.42f, bladeCount = 2, aroundY = false),
          transform = Transform3D(position = tailOff, rotation = Vec3(0f, 90f, 0f), scale = Vec3(s, s, s)),
          material = rotorMat.clone()
        )
        rotorRefs.add(VehicleRotorRef(tailRotor, tailOff, "X", 1440f))
      }
      else -> Unit
    }

    val all = buildList {
      add(root)
      addAll(attachables)
      addAll(wheelRefs.map { it.obj })
      addAll(rotorRefs.map { it.obj })
    }
    return VehicleAssembly(root, wheelRefs, rotorRefs, attachables, all)
  }

  /**
   * Evaluates path position (X, Y, Z) and heading yaw (deg) for [drivePath] at normalized [u] in 0..1.
   */
  fun samplePathPose(
    type: VehicleType,
    drivePath: VehicleDrivePath,
    u: Float
  ): Pair<Vec3, Vec3> { // (position, eulerRotationDeg)
    val t = u.coerceIn(0f, 1f)
    val baseAlt = when (type) {
      VehicleType.AIRPLANE -> 2.8f
      VehicleType.HELICOPTER -> 2.2f
      VehicleType.BOAT -> 0.05f
      else -> 0f
    }
    fun posAt(p: Float): Vec3 {
      val th = (2.0 * PI * p).toFloat()
      return when (drivePath) {
        VehicleDrivePath.STRAIGHT_CRUISE -> {
          val waveY = if (type == VehicleType.BOAT) sin(th * 3f) * 0.06f else 0f
          Vec3(0f, baseAlt + waveY, -12f * (p - 0.5f))
        }
        VehicleDrivePath.OVAL_TRACK -> {
          val rx = 6.5f
          val rz = 9.0f
          Vec3(rx * cos(th), baseAlt, rz * sin(th))
        }
        VehicleDrivePath.FIGURE_EIGHT -> {
          val rx = 7.5f
          val rz = 6.0f
          Vec3(rx * sin(th), baseAlt, rz * sin(th * 2f) * 0.85f)
        }
        VehicleDrivePath.AIR_ORBIT -> {
          val r = 8.0f
          val climb = if (type == VehicleType.AIRPLANE || type == VehicleType.HELICOPTER) 1.4f * sin(th) else 0f
          Vec3(r * cos(th), baseAlt + climb, r * sin(th))
        }
      }
    }
    val p0 = posAt(t)
    val p1 = posAt((t + 0.01f).coerceAtMost(1.01f))
    val d = p1 - p0
    // Vehicle forward faces -Z at yaw = 0
    val yawRad = atan2(-d.x, -d.z)
    val yawDeg = (yawRad * 180.0 / PI).toFloat()
    val bankRoll = if (drivePath != VehicleDrivePath.STRAIGHT_CRUISE && (type == VehicleType.AIRPLANE || type == VehicleType.MOTORCYCLE)) {
      -12f
    } else 0f
    val pitch = if (type == VehicleType.AIRPLANE && drivePath == VehicleDrivePath.AIR_ORBIT) {
      cos((2.0 * PI * t).toFloat()) * 10f
    } else 0f
    return p0 to Vec3(pitch, yawDeg, bankRoll)
  }

  /**
   * Keyframes full multi-part hierarchy transform (chassis, glass, lights, spinning/steering wheels, spinning rotors)
   * and optionally keys a chase camera track along the driving/flight path.
   */
  fun bakeVehicleAnimation(
    assembly: VehicleAssembly,
    spec: VehicleBuildSpec,
    timeline: TimelineController,
    startFrame: Int = 1,
    endFrame: Int = timeline.endFrame.coerceAtLeast(120)
  ) {
    val spanFrames = (endFrame - startFrame).coerceAtLeast(24)
    val steps = 24
    val durationSec = spanFrames.toFloat() / timeline.fps.coerceAtLeast(1).toFloat()
    var traveled = 0f
    var prevPos: Vec3? = null
    var prevYaw: Float? = null

    for (i in 0..steps) {
      val frac = i.toFloat() / steps.toFloat()
      val frame = startFrame + (frac * spanFrames).toInt()
      val (worldPos, worldEuler) = samplePathPose(spec.type, spec.drivePath, frac)
      if (prevPos != null) {
        traveled += (worldPos - prevPos).length()
      }
      val yawDelta = if (prevYaw != null) {
        var dy = worldEuler.y - prevYaw
        while (dy > 180f) dy -= 360f
        while (dy < -180f) dy += 360f
        dy
      } else 0f
      prevPos = worldPos
      prevYaw = worldEuler.y

      val rxMat = Mat4.rotationX((worldEuler.x * PI / 180.0).toFloat())
      val ryMat = Mat4.rotationY((worldEuler.y * PI / 180.0).toFloat())
      val rzMat = Mat4.rotationZ((worldEuler.z * PI / 180.0).toFloat())
      val rotMat = rzMat * ryMat * rxMat

      fun keyObj(obj: SceneObject, localOff: Vec3, localEuler: Vec3) {
        val wp = worldPos + rotMat.transformVector(localOff)
        timeline.getOrCreateTrack(obj.id, AnimProp.LOC_X).insert(frame, wp.x, InterpolationMode.LINEAR)
        timeline.getOrCreateTrack(obj.id, AnimProp.LOC_Y).insert(frame, wp.y, InterpolationMode.LINEAR)
        timeline.getOrCreateTrack(obj.id, AnimProp.LOC_Z).insert(frame, wp.z, InterpolationMode.LINEAR)
        timeline.getOrCreateTrack(obj.id, AnimProp.ROT_X).insert(frame, worldEuler.x + localEuler.x, InterpolationMode.LINEAR)
        timeline.getOrCreateTrack(obj.id, AnimProp.ROT_Y).insert(frame, worldEuler.y + localEuler.y, InterpolationMode.LINEAR)
        timeline.getOrCreateTrack(obj.id, AnimProp.ROT_Z).insert(frame, worldEuler.z + localEuler.z, InterpolationMode.LINEAR)
      }

      keyObj(assembly.rootObj, Vec3.ZERO, Vec3.ZERO)
      for (part in assembly.attachableSubObjects) {
        keyObj(part, part.transform.position, part.transform.rotation)
      }
      val steerAngle = (yawDelta * 2.2f).coerceIn(-28f, 28f)
      for (w in assembly.wheelRefs) {
        val spinDeg = if (w.radius > 0.01f) -(traveled / w.radius) * (180f / PI.toFloat()) else 0f
        val localSteer = if (w.isFrontSteerable) steerAngle else 0f
        keyObj(w.obj, w.localOffset, Vec3(spinDeg, localSteer, 0f))
      }
      val tSec = frac * durationSec
      for (r in assembly.rotorRefs) {
        val angle = r.rpmSpeedDegPerSec * tSec
        val localRot = when (r.axis) {
          "Y" -> Vec3(0f, angle, 0f)
          "Z" -> Vec3(0f, 0f, angle)
          else -> Vec3(angle, 0f, 0f)
        }
        keyObj(r.obj, r.localOffset, localRot)
      }

      if (spec.cameraFollow) {
        timeline.cameraTracks.getOrPut(AnimProp.CAM_AZIMUTH) {
          com.example.animation.AnimationTrack(AnimProp.CAM_AZIMUTH)
        }.insert(frame, -worldEuler.y + 18f, InterpolationMode.LINEAR)
        timeline.cameraTracks.getOrPut(AnimProp.CAM_ELEVATION) {
          com.example.animation.AnimationTrack(AnimProp.CAM_ELEVATION)
        }.insert(frame, 18f, InterpolationMode.LINEAR)
        timeline.cameraTracks.getOrPut(AnimProp.CAM_DISTANCE) {
          com.example.animation.AnimationTrack(AnimProp.CAM_DISTANCE)
        }.insert(frame, (8.5f * spec.scale).coerceIn(3f, 24f), InterpolationMode.LINEAR)
      }
    }
    timeline.addMarker(startFrame, "${spec.type.label} Start")
    timeline.addMarker(endFrame, "${spec.type.label} End")
    timeline.keyframeRevision++
  }
}
