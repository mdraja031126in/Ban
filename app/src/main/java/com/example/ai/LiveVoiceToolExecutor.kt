package com.example.ai

import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.ui.graphics.Color
import com.example.diagnostics.DiagnosticLogger
import com.example.diagnostics.LogCategory
import com.google.firebase.ai.type.FunctionCallPart
import com.google.firebase.ai.type.FunctionDeclaration
import com.google.firebase.ai.type.FunctionResponsePart
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.Tool
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

private const val LIVE_TOOLS_TAG = "LiveVoiceTools"

enum class LiveVoiceStatus(val label: String) {
  IDLE("Off"),
  CONNECTING("Connecting..."),
  LISTENING("Listening"),
  SPEAKING("Gemini Speaking"),
  EXECUTING_TOOL("Executing Action"),
  ERROR("Error")
}

data class LiveTranscriptItem(
  val id: Long,
  val speaker: String,
  val text: String,
  val timestampMs: Long = System.currentTimeMillis()
)

data class LiveToolExecutionLog(
  val id: Long,
  val toolName: String,
  val argumentsSummary: String,
  val success: Boolean,
  val resultMessage: String,
  val timestampMs: Long = System.currentTimeMillis()
)

data class RegisteredUiAction(
  val id: String,
  val label: String,
  val description: String,
  val onClick: () -> Unit
)

interface LiveVoiceStudioDelegate {
  fun selectVoiceTool(toolName: String): Pair<Boolean, String>
  fun createVoiceShape(
    shapeType: String,
    color: String? = null,
    position: List<Float>? = null
  ): Pair<Boolean, String>

  fun setObjectColorByTargetOrLatest(targetIdOrLatest: String, color: String): Pair<Boolean, String>
  fun clickUiElementById(elementId: String): Pair<Boolean, String>
  fun getRegisteredUiElementIds(): List<String>
}

object LiveVoiceTools {
  val selectToolDeclaration: FunctionDeclaration by lazy {
    FunctionDeclaration(
      name = "select_tool",
      description = "Activates a modeling, sculpting, or transform tool in the 3D studio and updates the active UI tool state. Examples: pencil, eraser, select, move, rotate, scale, knife, extrude, inset, bevel, subdivide, clay, smooth.",
      parameters = mapOf(
        "toolName" to Schema.string(
          "The tool name to activate, such as 'pencil', 'eraser', 'select', 'move', 'rotate', 'scale', 'knife', 'extrude', 'inset', 'bevel', 'subdivide', 'clay', or 'smooth'."
        )
      )
    )
  }

  val createShapeDeclaration: FunctionDeclaration by lazy {
    FunctionDeclaration(
      name = "create_shape",
      description = "Creates a 3D shape/object in the viewport and optionally sets its material color and [x, y, z] position. Defaults to '#FFFFFF' when white is requested.",
      parameters = mapOf(
        "shapeType" to Schema.string(
          "The shape type to create: cube, sphere, cylinder, cone, torus, plane, pyramid, capsule, icosphere, diamond, star, gear, suzanne, rounded_cube."
        ),
        "color" to Schema.string(
          "Optional color hex string (e.g. '#FFFFFF', '#E53935') or color name (e.g. 'white', 'black', 'red', 'blue', 'green')."
        ),
        "position" to Schema.array(
          items = Schema.double("Coordinate value"),
          description = "Optional 3-element [x, y, z] world coordinates."
        )
      ),
      optionalParameters = listOf("color", "position")
    )
  }

  val setObjectColorDeclaration: FunctionDeclaration by lazy {
    FunctionDeclaration(
      name = "set_object_color",
      description = "Changes the material base color of the targeted or latest/selected 3D object in the scene.",
      parameters = mapOf(
        "targetIdOrLatest" to Schema.string(
          "Object ID, object name, 'selected', or 'latest' to target the most recently added/selected object."
        ),
        "color" to Schema.string(
          "Target color as hex (e.g. '#FFFFFF') or color name (e.g. 'white', 'black', 'red', 'blue', 'gold')."
        )
      )
    )
  }

  val clickUiElementDeclaration: FunctionDeclaration by lazy {
    FunctionDeclaration(
      name = "click_ui_element",
      description = "Triggers a click/action on a registered interactive UI element in the studio by its ID (e.g. 'btn_undo', 'btn_redo', 'tool_duplicate', 'tool_delete', 'tool_extrude', 'btn_toggle_properties', 'btn_quick_add_geometry', 'btn_quick_add_figure', 'btn_ai_build', 'btn_play_pause', 'shading_rendered').",
      parameters = mapOf(
        "elementId" to Schema.string(
          "The registered UI element ID or shorthand action name to click."
        )
      )
    )
  }

  val studioTool: Tool by lazy {
    Tool.functionDeclarations(
      listOf(
        selectToolDeclaration,
        createShapeDeclaration,
        setObjectColorDeclaration,
        clickUiElementDeclaration
      )
    )
  }
}

object LiveVoiceToolExecutor {
  private val logIdGen = AtomicLong(1L)

  private val NAMED_COLORS: Map<String, Pair<Color, String>> = mapOf(
    "white" to (Color(0xFFFFFFFF) to "#FFFFFF"),
    "pure white" to (Color(0xFFFFFFFF) to "#FFFFFF"),
    "off white" to (Color(0xFFF5F5F5) to "#F5F5F5"),
    "ivory" to (Color(0xFFFFFFF0) to "#FFFFF0"),
    "black" to (Color(0xFF000000) to "#000000"),
    "pure black" to (Color(0xFF000000) to "#000000"),
    "red" to (Color(0xFFE53935) to "#E53935"),
    "crimson" to (Color(0xFFC62828) to "#C62828"),
    "blue" to (Color(0xFF1E88E5) to "#1E88E5"),
    "sky blue" to (Color(0xFF29B6F6) to "#29B6F6"),
    "navy" to (Color(0xFF1A237E) to "#1A237E"),
    "green" to (Color(0xFF43A047) to "#43A047"),
    "lime" to (Color(0xFF8BC34A) to "#8BC34A"),
    "yellow" to (Color(0xFFFDD835) to "#FDD835"),
    "orange" to (Color(0xFFFB8C00) to "#FB8C00"),
    "purple" to (Color(0xFF8E24AA) to "#8E24AA"),
    "violet" to (Color(0xFF7E57C2) to "#7E57C2"),
    "pink" to (Color(0xFFEC407A) to "#EC407A"),
    "magenta" to (Color(0xFFD81B60) to "#D81B60"),
    "cyan" to (Color(0xFF00ACC1) to "#00ACC1"),
    "teal" to (Color(0xFF00897B) to "#00897B"),
    "gray" to (Color(0xFF9E9E9E) to "#9E9E9E"),
    "grey" to (Color(0xFF9E9E9E) to "#9E9E9E"),
    "silver" to (Color(0xFFC0C0C0) to "#C0C0C0"),
    "gold" to (Color(0xFFFFD700) to "#FFD700"),
    "brown" to (Color(0xFF6D4C41) to "#6D4C41"),
    "beige" to (Color(0xFFF5F5DC) to "#F5F5DC")
  )

  fun resolveVoiceColor(rawColor: String?): Pair<Color, String>? {
    val trimmed = rawColor?.trim().orEmpty()
    if (trimmed.isEmpty()) return null
    val lower = trimmed.lowercase(Locale.US)
    NAMED_COLORS[lower]?.let { return it }

    val hexCandidate = when {
      lower.startsWith("#") -> lower.substring(1)
      lower.startsWith("0x") -> lower.substring(2)
      else -> lower
    }
    return try {
      when (hexCandidate.length) {
        3 -> {
          val expanded = hexCandidate.map { "$it$it" }.joinToString("")
          val rgb = expanded.toInt(16)
          Color(0xFF000000L or rgb.toLong()) to "#${expanded.uppercase(Locale.US)}"
        }
        6 -> {
          val rgb = hexCandidate.toInt(16)
          Color(0xFF000000L or rgb.toLong()) to "#${hexCandidate.uppercase(Locale.US)}"
        }
        8 -> {
          val argb = hexCandidate.toLong(16)
          Color(argb) to "#${hexCandidate.substring(2).uppercase(Locale.US)}"
        }
        else -> null
      }
    } catch (_: Throwable) {
      null
    }
  }

  fun normalizeShapeType(raw: String): String {
    val lower = raw.trim().lowercase(Locale.US)
      .replace("-", "_")
      .replace(" ", "_")
    return when (lower) {
      "box", "block", "cube", "default_cube" -> "cube"
      "ball", "sphere", "uv_sphere" -> "sphere"
      "cylinder", "tube" -> "cylinder"
      "cone" -> "cone"
      "donut", "doughnut", "torus" -> "torus"
      "plane", "floor", "ground", "sheet" -> "plane"
      "circle", "disc", "disk" -> "circle"
      "icosphere", "ico_sphere" -> "icosphere"
      "capsule", "pill" -> "capsule"
      "pyramid" -> "pyramid"
      "diamond", "crystal" -> "diamond"
      "star" -> "star"
      "gear", "cog" -> "gear"
      "monkey", "suzanne" -> "suzanne"
      "rounded_cube", "round_cube" -> "rounded_cube"
      "camera" -> "camera"
      "light", "point_light", "light_point" -> "light_point"
      else -> lower
    }
  }

  fun executeToolCall(
    call: FunctionCallPart,
    delegate: LiveVoiceStudioDelegate,
    dispatchToMainThread: Boolean = true,
    onLog: (LiveToolExecutionLog) -> Unit = {}
  ): FunctionResponsePart {
    val args = call.args
    val argsSummary = formatArgsSummary(args)
    Log.i(LIVE_TOOLS_TAG, "ToolCall received: ${call.name}($argsSummary) id=${call.id}")
    DiagnosticLogger.info(
      LogCategory.APP,
      LIVE_TOOLS_TAG,
      "Live ToolCall -> ${call.name}($argsSummary)"
    )

    val (success, message) = try {
      val runner: () -> Pair<Boolean, String> = {
        when (call.name) {
          "select_tool" -> {
            val toolName = extractString(args["toolName"])
            if (toolName.isNullOrBlank()) {
              false to "Missing required parameter 'toolName'."
            } else {
              delegate.selectVoiceTool(toolName)
            }
          }

          "create_shape" -> {
            val shapeType = extractString(args["shapeType"])
            val color = extractString(args["color"])
            val pos = extractFloatList(args["position"])
            if (shapeType.isNullOrBlank()) {
              false to "Missing required parameter 'shapeType'."
            } else {
              delegate.createVoiceShape(shapeType, color, pos)
            }
          }

          "set_object_color" -> {
            val target = extractString(args["targetIdOrLatest"]) ?: "latest"
            val color = extractString(args["color"])
            if (color.isNullOrBlank()) {
              false to "Missing required parameter 'color'."
            } else {
              delegate.setObjectColorByTargetOrLatest(target, color)
            }
          }

          "click_ui_element" -> {
            val elementId = extractString(args["elementId"])
            if (elementId.isNullOrBlank()) {
              false to "Missing required parameter 'elementId'."
            } else {
              delegate.clickUiElementById(elementId)
            }
          }

          else -> false to "Unknown tool '${call.name}'."
        }
      }

      if (dispatchToMainThread) runOnMainSync(runner) else runner()
    } catch (t: Throwable) {
      Log.e(LIVE_TOOLS_TAG, "Tool execution error for ${call.name}", t)
      DiagnosticLogger.error(
        LogCategory.APP,
        LIVE_TOOLS_TAG,
        "Tool execution error for ${call.name}: ${t.message}",
        throwable = t
      )
      false to (t.message ?: "Unexpected execution error")
    }

    val logEntry = LiveToolExecutionLog(
      id = logIdGen.getAndIncrement(),
      toolName = call.name,
      argumentsSummary = argsSummary,
      success = success,
      resultMessage = message
    )
    onLog(logEntry)

    if (success) {
      Log.i(LIVE_TOOLS_TAG, "ToolResult OK: ${call.name} -> $message")
      DiagnosticLogger.info(LogCategory.APP, LIVE_TOOLS_TAG, "Live ToolResult OK: ${call.name} -> $message")
    } else {
      Log.w(LIVE_TOOLS_TAG, "ToolResult FAIL: ${call.name} -> $message")
      DiagnosticLogger.warn(LogCategory.APP, LIVE_TOOLS_TAG, "Live ToolResult FAIL: ${call.name} -> $message")
    }

    val responseFields = mutableMapOf<String, kotlinx.serialization.json.JsonElement>(
      "success" to JsonPrimitive(success),
      "tool" to JsonPrimitive(call.name),
      "message" to JsonPrimitive(message)
    )
    if (!success && call.name == "click_ui_element") {
      val available = runCatching {
        if (dispatchToMainThread) runOnMainSync { delegate.getRegisteredUiElementIds() }
        else delegate.getRegisteredUiElementIds()
      }.getOrDefault(emptyList())
      if (available.isNotEmpty()) {
        responseFields["availableElementIds"] = JsonArray(available.take(25).map { JsonPrimitive(it) })
      }
    }

    val responseObj = JsonObject(responseFields)
    val callId = call.id
    return if (!callId.isNullOrBlank()) {
      FunctionResponsePart(name = call.name, response = responseObj, id = callId)
    } else {
      FunctionResponsePart(name = call.name, response = responseObj)
    }
  }

  private fun extractString(el: kotlinx.serialization.json.JsonElement?): String? {
    if (el == null) return null
    return runCatching { el.jsonPrimitive.contentOrNull }.getOrNull()
  }

  private fun extractFloatList(el: kotlinx.serialization.json.JsonElement?): List<Float>? {
    if (el == null) return null
    return runCatching {
      val arr = el.jsonArray
      if (arr.size >= 3) {
        listOf(
          arr[0].jsonPrimitive.doubleOrNull?.toFloat() ?: 0f,
          arr[1].jsonPrimitive.doubleOrNull?.toFloat() ?: 0f,
          arr[2].jsonPrimitive.doubleOrNull?.toFloat() ?: 0f
        )
      } else null
    }.getOrNull()
  }

  private fun formatArgsSummary(args: Map<String, kotlinx.serialization.json.JsonElement>): String {
    if (args.isEmpty()) return ""
    return args.entries.joinToString(", ") { (k, v) ->
      val str = runCatching { v.jsonPrimitive.contentOrNull }.getOrNull() ?: v.toString()
      "$k=$str"
    }
  }

  private fun <T> runOnMainSync(block: () -> T): T {
    val mainLooper = runCatching { Looper.getMainLooper() }.getOrNull()
    if (mainLooper == null || mainLooper.thread === Thread.currentThread()) {
      return block()
    }
    val latch = CountDownLatch(1)
    val resultRef = AtomicReference<Result<T>>()
    Handler(mainLooper).post {
      resultRef.set(runCatching(block))
      latch.countDown()
    }
    val completed = latch.await(5, TimeUnit.SECONDS)
    if (!completed) {
      throw IllegalStateException("Timed out waiting for main-thread studio tool execution")
    }
    return resultRef.get().getOrThrow()
  }
}
