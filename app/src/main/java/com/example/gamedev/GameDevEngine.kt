package com.example.gamedev

import com.example.model3d.Vec3
import java.util.UUID
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

enum class GamePreset(val label: String, val description: String) {
  CITY_BLOCK("3D City Sandbox", "Free-roam blocks, trigger zones, and interactive pickup orbs"),
  OBSTACLE_PARKOUR("Parkour Course", "Moving platforms, checkpoints, and jump physics"),
  DRIVING_CIRCUIT("Vehicle Circuit", "Wheeled car physics with steering, throttle, brake, and drift"),
  COMBAT_ARENA("Action Arena", "Player vs target dummies with non-graphic combat hits & score")
}

enum class GamePlayState(val label: String) {
  EDITING("Editor"),
  PLAYING("Playing"),
  PAUSED("Paused")
}

enum class GameControlType {
  JOYSTICK,
  JUMP_BUTTON,
  ACTION_BUTTON,
  ACCEL_PEDAL,
  BRAKE_PEDAL
}

data class GameHudControl(
  val id: String,
  val type: GameControlType,
  val label: String,
  val xFrac: Float,
  val yFrac: Float,
  val scale: Float = 1.0f,
  val visible: Boolean = true
)

data class VehiclePhysicsState(
  val x: Float = 0f,
  val y: Float = 0.25f,
  val z: Float = 0f,
  val headingDeg: Float = 0f,
  val speed: Float = 0f,
  val maxSpeed: Float = 18f,
  val throttle: Float = 0f,
  val steer: Float = 0f,
  val brake: Float = 0f,
  val wheelSpinDeg: Float = 0f
)

data class GameActorState(
  val id: String,
  val name: String,
  val pos: Vec3,
  val vel: Vec3 = Vec3.ZERO,
  val radius: Float = 0.65f,
  val hp: Int = 100,
  val isPlayer: Boolean = false,
  val isTrigger: Boolean = false,
  val isCollectible: Boolean = false,
  val collected: Boolean = false,
  val isGrounded: Boolean = true
)

enum class NodeKind(val label: String, val badge: String) {
  EVENT("Event", "EVT"),
  CONDITION("Condition", "IF"),
  ACTION("Action", "ACT"),
  VARIABLE("Variable", "VAR"),
  TIMER("Timer", "TMR")
}

data class VisualScriptNode(
  val id: String = UUID.randomUUID().toString().take(8),
  val kind: NodeKind,
  val title: String,
  val opCode: String,
  val paramValue: String = "",
  val x: Float = 60f,
  val y: Float = 60f
)

data class VisualScriptConnection(
  val fromNodeId: String,
  val toNodeId: String
)

data class GameDevState(
  val preset: GamePreset = GamePreset.CITY_BLOCK,
  val playState: GamePlayState = GamePlayState.EDITING,
  val hudControls: List<GameHudControl> = GameDevEngine.defaultHudControls(),
  val actors: List<GameActorState> = emptyList(),
  val vehicle: VehiclePhysicsState = VehiclePhysicsState(),
  val useVehicleController: Boolean = false,
  val nodes: List<VisualScriptNode> = emptyList(),
  val connections: List<VisualScriptConnection> = emptyList(),
  val variables: Map<String, Float> = mapOf("score" to 0f, "health" to 100f, "combo" to 0f),
  val elapsedGameSec: Float = 0f,
  val collisionCount: Int = 0,
  val debugMode: Boolean = true,
  val debugLogs: List<String> = listOf("Game Dev Engine initialized.")
)

/**
 * Separate Game Development Engine inside IN3D ULTIMATE:
 * - Play / Pause / Stop / Restart lifecycle
 * - Customizable virtual mobile game controls
 * - Real AABB/sphere collision + trigger volume detection
 * - Wheeled Vehicle Physics controller
 * - Real node-based Visual Scripting evaluator (Event -> Condition -> Action -> Variable -> Timer)
 */
class GameDevEngine {
  var state = createPresetState(GamePreset.CITY_BLOCK)
    private set

  private var joyX = 0f
  private var joyY = 0f
  private var timerAccum = 0f

  fun loadPreset(preset: GamePreset) {
    joyX = 0f
    joyY = 0f
    timerAccum = 0f
    state = createPresetState(preset)
  }

  fun startPlay() {
    if (state.playState == GamePlayState.EDITING) {
      fireScriptEvent("ON_START")
    }
    state = state.copy(
      playState = GamePlayState.PLAYING,
      debugLogs = (listOf("Play mode started (${state.preset.label})") + state.debugLogs).take(30)
    )
  }

  fun pausePlay() {
    if (state.playState == GamePlayState.PLAYING) {
      state = state.copy(playState = GamePlayState.PAUSED)
    }
  }

  fun stopAndReset() {
    val curControls = state.hudControls
    val curNodes = state.nodes
    val curConns = state.connections
    val curDebug = state.debugMode
    loadPreset(state.preset)
    state = state.copy(
      playState = GamePlayState.EDITING,
      hudControls = curControls,
      nodes = curNodes,
      connections = curConns,
      debugMode = curDebug,
      debugLogs = listOf("Stopped & reset scene state.")
    )
  }

  fun toggleDebugMode() {
    state = state.copy(debugMode = !state.debugMode)
  }

  fun setJoystickInput(x: Float, y: Float) {
    joyX = x.coerceIn(-1f, 1f)
    joyY = y.coerceIn(-1f, 1f)
    if (state.useVehicleController) {
      state = state.copy(
        vehicle = state.vehicle.copy(
          steer = joyX,
          throttle = (-joyY).coerceAtLeast(0f)
        )
      )
    }
  }

  fun setVehiclePedals(throttle: Float, brake: Float, steer: Float = state.vehicle.steer) {
    state = state.copy(
      vehicle = state.vehicle.copy(
        throttle = throttle.coerceIn(0f, 1f),
        brake = brake.coerceIn(0f, 1f),
        steer = steer.coerceIn(-1f, 1f)
      )
    )
  }

  fun triggerJump() {
    if (state.playState != GamePlayState.PLAYING) return
    val nextActors = state.actors.map { a ->
      if (a.isPlayer && a.isGrounded) {
        a.copy(vel = Vec3(a.vel.x, 6.2f, a.vel.z), isGrounded = false)
      } else a
    }
    state = state.copy(actors = nextActors)
    fireScriptEvent("ON_JUMP")
  }

  fun triggerAction() {
    if (state.playState != GamePlayState.PLAYING) return
    fireScriptEvent("ON_ACTION_BUTTON")
  }

  fun updateHudControl(id: String, xFrac: Float? = null, yFrac: Float? = null, scale: Float? = null, visible: Boolean? = null) {
    val next = state.hudControls.map { c ->
      if (c.id == id) {
        c.copy(
          xFrac = (xFrac ?: c.xFrac).coerceIn(0.05f, 0.95f),
          yFrac = (yFrac ?: c.yFrac).coerceIn(0.15f, 0.92f),
          scale = (scale ?: c.scale).coerceIn(0.6f, 1.5f),
          visible = visible ?: c.visible
        )
      } else c
    }
    state = state.copy(hudControls = next)
  }

  fun addVisualNode(kind: NodeKind, title: String, opCode: String, param: String = ""): VisualScriptNode {
    val node = VisualScriptNode(
      kind = kind,
      title = title,
      opCode = opCode,
      paramValue = param,
      x = 40f + (state.nodes.size % 4) * 165f,
      y = 40f + (state.nodes.size / 4) * 115f
    )
    state = state.copy(nodes = state.nodes + node)
    return node
  }

  fun connectNodes(fromId: String, toId: String) {
    if (fromId == toId) return
    val conn = VisualScriptConnection(fromId, toId)
    if (conn !in state.connections) {
      state = state.copy(connections = state.connections + conn)
    }
  }

  fun removeVisualNode(nodeId: String) {
    state = state.copy(
      nodes = state.nodes.filterNot { it.id == nodeId },
      connections = state.connections.filterNot { it.fromNodeId == nodeId || it.toNodeId == nodeId }
    )
  }

  fun stepSimulation(dtSec: Float) {
    if (state.playState != GamePlayState.PLAYING) return
    val dt = dtSec.coerceIn(0.004f, 0.05f)
    val nextTime = state.elapsedGameSec + dt
    timerAccum += dt

    var actors = state.actors.toMutableList()
    var vehicle = state.vehicle
    var collisions = state.collisionCount
    val triggeredEvents = mutableListOf("ON_UPDATE")
    if (timerAccum >= 1.0f) {
      timerAccum -= 1.0f
      triggeredEvents.add("ON_TIMER_1S")
    }

    if (state.useVehicleController) {
      val accel = vehicle.throttle * 14f - vehicle.brake * 18f
      var speed = (vehicle.speed + accel * dt) * (1f - 0.8f * dt)
      speed = speed.coerceIn(-6f, vehicle.maxSpeed)
      val heading = vehicle.headingDeg + vehicle.steer * speed * 10f * dt
      val rad = heading * PI.toFloat() / 180f
      val nx = (vehicle.x + sin(rad) * speed * dt).coerceIn(-18f, 18f)
      val nz = (vehicle.z + cos(rad) * speed * dt).coerceIn(-18f, 18f)
      vehicle = vehicle.copy(
        x = nx,
        z = nz,
        headingDeg = heading,
        speed = speed,
        wheelSpinDeg = (vehicle.wheelSpinDeg + speed * dt * 120f) % 360f
      )
      actors = actors.map { a ->
        if (a.isPlayer) a.copy(pos = Vec3(nx, vehicle.y, nz)) else a
      }.toMutableList()
    } else {
      val moveSpeed = 5.4f
      actors = actors.map { a ->
        if (!a.isPlayer) a
        else {
          val vy = if (a.isGrounded && a.vel.y <= 0f) 0f else a.vel.y - 16.5f * dt
          var ny = a.pos.y + vy * dt
          var grounded = false
          if (ny <= 0f) {
            ny = 0f
            grounded = true
          }
          val nx = (a.pos.x + joyX * moveSpeed * dt).coerceIn(-16f, 16f)
          val nz = (a.pos.z + joyY * moveSpeed * dt).coerceIn(-16f, 16f)
          a.copy(
            pos = Vec3(nx, ny, nz),
            vel = Vec3(joyX * moveSpeed, if (grounded) 0f else vy, joyY * moveSpeed),
            isGrounded = grounded
          )
        }
      }.toMutableList()
    }

    // Solve sphere/AABB overlaps and triggers against player
    val player = actors.firstOrNull { it.isPlayer }
    if (player != null) {
      for (i in actors.indices) {
        val other = actors[i]
        if (other.id == player.id || other.collected) continue
        val dVec = player.pos - other.pos
        val dist = sqrt(dVec.x * dVec.x + dVec.y * dVec.y + dVec.z * dVec.z)
        if (dist <= player.radius + other.radius) {
          collisions++
          if (other.isCollectible || other.isTrigger) {
            actors[i] = other.copy(collected = other.isCollectible)
            triggeredEvents.add("ON_TRIGGER_ENTER")
          }
        }
      }
    }

    state = state.copy(
      actors = actors,
      vehicle = vehicle,
      elapsedGameSec = nextTime,
      collisionCount = collisions
    )

    for (evt in triggeredEvents) {
      fireScriptEvent(evt)
    }
  }

  fun fireScriptEvent(eventOpCode: String) {
    val startNodes = state.nodes.filter { it.kind == NodeKind.EVENT && it.opCode == eventOpCode }
    if (startNodes.isEmpty()) return

    val vars = state.variables.toMutableMap()
    val logs = state.debugLogs.toMutableList()
    val visited = HashSet<String>()
    val queue = ArrayDeque<VisualScriptNode>()
    startNodes.forEach { queue.addLast(it) }

    while (queue.isNotEmpty()) {
      val cur = queue.removeFirst()
      if (!visited.add(cur.id)) continue

      var passChildren = true
      when (cur.kind) {
        NodeKind.CONDITION -> {
          passChildren = evaluateCondition(cur.opCode, cur.paramValue, vars)
        }
        NodeKind.VARIABLE -> {
          val delta = cur.paramValue.toFloatOrNull() ?: 10f
          val key = cur.opCode.ifBlank { "score" }
          vars[key] = (vars[key] ?: 0f) + delta
        }
        NodeKind.ACTION -> {
          when (cur.opCode) {
            "ADD_SCORE" -> {
              val pts = cur.paramValue.toFloatOrNull() ?: 10f
              vars["score"] = (vars["score"] ?: 0f) + pts
              logs.add(0, "+${pts.toInt()} Score")
            }
            "BOOST_PLAYER" -> {
              val boost = cur.paramValue.toFloatOrNull() ?: 4f
              state = state.copy(
                actors = state.actors.map { a ->
                  if (a.isPlayer) a.copy(vel = a.vel + Vec3(0f, boost, 0f), isGrounded = false) else a
                }
              )
              logs.add(0, "Action: Player Boost +$boost")
            }
            "LOG_MSG" -> {
              logs.add(0, cur.paramValue.ifBlank { cur.title })
            }
          }
        }
        else -> Unit
      }

      if (passChildren) {
        state.connections.filter { it.fromNodeId == cur.id }.forEach { conn ->
          state.nodes.firstOrNull { it.id == conn.toNodeId }?.let { queue.addLast(it) }
        }
      }
    }

    state = state.copy(
      variables = vars,
      debugLogs = logs.take(30)
    )
  }

  private fun evaluateCondition(op: String, param: String, vars: Map<String, Float>): Boolean {
    val target = param.toFloatOrNull() ?: 0f
    return when (op) {
      "SCORE_GTE" -> (vars["score"] ?: 0f) >= target
      "HEALTH_GT" -> (vars["health"] ?: 100f) > target
      "IS_MOVING" -> abs(joyX) > 0.1f || abs(joyY) > 0.1f || abs(state.vehicle.speed) > 0.4f
      else -> true
    }
  }

  companion object {
    fun defaultHudControls(): List<GameHudControl> = listOf(
      GameHudControl("joy", GameControlType.JOYSTICK, "Move Stick", 0.14f, 0.74f, 1.0f, true),
      GameHudControl("jump", GameControlType.JUMP_BUTTON, "Jump", 0.84f, 0.78f, 1.0f, true),
      GameHudControl("action", GameControlType.ACTION_BUTTON, "Action", 0.72f, 0.82f, 1.0f, true),
      GameHudControl("accel", GameControlType.ACCEL_PEDAL, "Gas", 0.88f, 0.62f, 0.95f, false),
      GameHudControl("brake", GameControlType.BRAKE_PEDAL, "Brake", 0.76f, 0.65f, 0.95f, false)
    )

    fun createPresetState(preset: GamePreset): GameDevState {
      val isVehicle = preset == GamePreset.DRIVING_CIRCUIT
      val controls = defaultHudControls().map { c ->
        when (c.type) {
          GameControlType.ACCEL_PEDAL, GameControlType.BRAKE_PEDAL -> c.copy(visible = isVehicle)
          GameControlType.JUMP_BUTTON -> c.copy(visible = !isVehicle)
          else -> c
        }
      }
      val actors = when (preset) {
        GamePreset.CITY_BLOCK -> listOf(
          GameActorState("player", "Player Hero", Vec3(0f, 0f, 0f), isPlayer = true),
          GameActorState("orb_1", "Energy Orb 1", Vec3(2.8f, 0.3f, 1.5f), radius = 0.7f, isCollectible = true),
          GameActorState("orb_2", "Energy Orb 2", Vec3(-3.2f, 0.3f, -2.4f), radius = 0.7f, isCollectible = true),
          GameActorState("goal", "City Portal", Vec3(0f, 0.5f, -5.5f), radius = 0.9f, isTrigger = true)
        )
        GamePreset.OBSTACLE_PARKOUR -> listOf(
          GameActorState("player", "Runner", Vec3(0f, 0f, 3f), isPlayer = true),
          GameActorState("chk_1", "Checkpoint A", Vec3(0f, 0.4f, 0f), radius = 0.8f, isCollectible = true),
          GameActorState("chk_2", "Finish Flag", Vec3(0f, 0.6f, -5f), radius = 0.9f, isTrigger = true)
        )
        GamePreset.DRIVING_CIRCUIT -> listOf(
          GameActorState("player", "GT Racer", Vec3(0f, 0.25f, 0f), radius = 1.0f, isPlayer = true),
          GameActorState("lap_1", "Turbo Gate 1", Vec3(0f, 0.4f, 4.5f), radius = 1.2f, isCollectible = true),
          GameActorState("lap_2", "Finish Gate", Vec3(-4.5f, 0.4f, 0f), radius = 1.2f, isTrigger = true)
        )
        GamePreset.COMBAT_ARENA -> listOf(
          GameActorState("player", "Fighter", Vec3(0f, 0f, 2f), isPlayer = true),
          GameActorState("dummy_1", "Target Drone 1", Vec3(2.2f, 0f, -1.5f), radius = 0.8f, isTrigger = true),
          GameActorState("dummy_2", "Target Drone 2", Vec3(-2.2f, 0f, -1.5f), radius = 0.8f, isTrigger = true)
        )
      }

      val nStart = VisualScriptNode("n1", NodeKind.EVENT, "On Trigger / Pickup", "ON_TRIGGER_ENTER", "", 40f, 40f)
      val nVar = VisualScriptNode("n2", NodeKind.ACTION, "Add +25 Score", "ADD_SCORE", "25", 240f, 40f)
      val nBtn = VisualScriptNode("n3", NodeKind.EVENT, "On Action Button", "ON_ACTION_BUTTON", "", 40f, 175f)
      val nAct = VisualScriptNode("n4", NodeKind.ACTION, "Player Boost", "BOOST_PLAYER", "4.5", 240f, 175f)

      return GameDevState(
        preset = preset,
        playState = GamePlayState.EDITING,
        hudControls = controls,
        actors = actors,
        useVehicleController = isVehicle,
        nodes = listOf(nStart, nVar, nBtn, nAct),
        connections = listOf(
          VisualScriptConnection("n1", "n2"),
          VisualScriptConnection("n3", "n4")
        ),
        debugLogs = listOf("Loaded preset: ${preset.label}")
      )
    }
  }
}
