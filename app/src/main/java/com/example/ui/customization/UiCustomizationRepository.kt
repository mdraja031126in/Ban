package com.example.ui.customization

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

enum class DockEdge(val label: String) {
  TOP("Top"),
  BOTTOM("Bottom"),
  LEFT("Left"),
  RIGHT("Right")
}

data class UiElementConfig(
  val id: String,
  val label: String,
  val offsetX: Float = 0f,
  val offsetY: Float = 0f,
  val scale: Float = 1.0f,
  val visible: Boolean = true,
  val dockEdge: DockEdge = DockEdge.LEFT
)

data class UiLayoutPreset(
  val name: String,
  val elements: List<UiElementConfig>
)

data class ShortcutBinding(
  val actionId: String,
  val category: String,
  val label: String,
  val keyLabel: String,
  val ctrlRequired: Boolean = false,
  val shiftRequired: Boolean = false
) {
  val displayCombo: String
    get() = buildString {
      if (ctrlRequired) append("Ctrl+")
      if (shiftRequired) append("Shift+")
      append(keyLabel)
    }
}

data class UiCustomizationState(
  val editMode: Boolean = false,
  val elements: List<UiElementConfig> = UiCustomizationRepository.defaultElements(),
  val namedPresets: List<UiLayoutPreset> = emptyList(),
  val shortcuts: List<ShortcutBinding> = UiCustomizationRepository.defaultShortcuts()
)

/**
 * Persists customizable workspace button layout (position offset, scale, visibility, dock edge),
 * named layout presets, and editable keyboard shortcuts with conflict detection.
 */
object UiCustomizationRepository {
  private const val FILE_NAME = "ui_customization.json"
  private val lock = Any()

  fun defaultElements(): List<UiElementConfig> = listOf(
    UiElementConfig("top_header", "Top Header Bar", 0f, 0f, 1.0f, true, DockEdge.TOP),
    UiElementConfig("tool_shelf", "Transform Tool Shelf", 0f, 0f, 1.0f, true, DockEdge.LEFT),
    UiElementConfig("nav_gizmo", "Viewport Nav Gizmo", 0f, 0f, 1.0f, true, DockEdge.RIGHT),
    UiElementConfig("properties_panel", "Properties Inspector", 0f, 0f, 1.0f, true, DockEdge.RIGHT),
    UiElementConfig("recording_bar", "REC / Camera Controls", 0f, 0f, 1.0f, true, DockEdge.BOTTOM),
    UiElementConfig("timeline_bar", "Animation Timeline", 0f, 0f, 1.0f, true, DockEdge.BOTTOM),
    UiElementConfig("quick_add_fab", "Quick Add Primitive", 0f, 0f, 1.0f, true, DockEdge.RIGHT)
  )

  fun defaultShortcuts(): List<ShortcutBinding> = listOf(
    ShortcutBinding("global_search", "General", "Global Search", "F3", ctrlRequired = false, shiftRequired = false),
    ShortcutBinding("tool_select", "Transform", "Select Tool", "Q"),
    ShortcutBinding("tool_move", "Transform", "Move (Grab)", "G"),
    ShortcutBinding("tool_rotate", "Transform", "Rotate", "R"),
    ShortcutBinding("tool_scale", "Transform", "Scale", "S"),
    ShortcutBinding("duplicate", "Objects", "Duplicate Selected", "D", shiftRequired = true),
    ShortcutBinding("delete", "Objects", "Delete Selected", "X"),
    ShortcutBinding("undo", "History", "Undo", "Z", ctrlRequired = true),
    ShortcutBinding("redo", "History", "Redo", "Z", ctrlRequired = true, shiftRequired = true),
    ShortcutBinding("save_project", "Project", "Save Scene", "S", ctrlRequired = true),
    ShortcutBinding("play_pause", "Animation", "Play / Pause Timeline", "Space"),
    ShortcutBinding("insert_keyframe", "Animation", "Insert Keyframe", "I"),
    ShortcutBinding("focus_selected", "Viewport", "Frame Selected", "Numpad ."),
    ShortcutBinding("camera_view", "Camera", "Active Camera View", "Numpad 0"),
    ShortcutBinding("toggle_fullscreen", "View", "Fullscreen Viewport", "F11"),
    ShortcutBinding("toggle_grid", "View", "Toggle Floor Grid", "Alt+G")
  )

  fun availableKeyLabels(): List<String> = listOf(
    "A", "B", "C", "D", "E", "F", "G", "H", "I", "J", "K", "L", "M",
    "N", "O", "P", "Q", "R", "S", "T", "U", "V", "W", "X", "Y", "Z",
    "Space", "Delete", "Backspace", "Enter", "Tab",
    "F1", "F2", "F3", "F4", "F5", "F11", "F12", "Numpad 0", "Numpad ."
  )

  fun findShortcutConflict(
    shortcuts: List<ShortcutBinding>,
    candidate: ShortcutBinding
  ): ShortcutBinding? {
    return shortcuts.firstOrNull { existing ->
      existing.actionId != candidate.actionId &&
        existing.keyLabel.equals(candidate.keyLabel, ignoreCase = true) &&
        existing.ctrlRequired == candidate.ctrlRequired &&
        existing.shiftRequired == candidate.shiftRequired
    }
  }

  fun updateShortcut(
    shortcuts: List<ShortcutBinding>,
    updated: ShortcutBinding,
    swapOnConflict: Boolean = true
  ): Pair<List<ShortcutBinding>, ShortcutBinding?> {
    val conflict = findShortcutConflict(shortcuts, updated)
    val oldTarget = shortcuts.firstOrNull { it.actionId == updated.actionId }
    val next = shortcuts.map { item ->
      when {
        item.actionId == updated.actionId -> updated
        swapOnConflict && conflict != null && item.actionId == conflict.actionId && oldTarget != null ->
          item.copy(
            keyLabel = oldTarget.keyLabel,
            ctrlRequired = oldTarget.ctrlRequired,
            shiftRequired = oldTarget.shiftRequired
          )
        else -> item
      }
    }
    return next to conflict
  }

  fun load(context: Context): UiCustomizationState = synchronized(lock) {
    val file = File(context.filesDir, FILE_NAME)
    if (!file.exists()) return UiCustomizationState()
    return try {
      val root = JSONObject(file.readText())
      val elMap = defaultElements().associateBy { it.id }.toMutableMap()
      val elArr = root.optJSONArray("elements")
      if (elArr != null) {
        for (i in 0 until elArr.length()) {
          val o = elArr.getJSONObject(i)
          val id = o.optString("id")
          if (id.isNotBlank()) {
            elMap[id] = UiElementConfig(
              id = id,
              label = o.optString("label", elMap[id]?.label ?: id),
              offsetX = o.optDouble("offsetX", 0.0).toFloat(),
              offsetY = o.optDouble("offsetY", 0.0).toFloat(),
              scale = o.optDouble("scale", 1.0).toFloat().coerceIn(0.65f, 1.5f),
              visible = o.optBoolean("visible", true),
              dockEdge = runCatching { DockEdge.valueOf(o.optString("dockEdge", "LEFT")) }
                .getOrDefault(DockEdge.LEFT)
            )
          }
        }
      }

      val presets = mutableListOf<UiLayoutPreset>()
      val pArr = root.optJSONArray("presets")
      if (pArr != null) {
        for (i in 0 until pArr.length()) {
          val po = pArr.getJSONObject(i)
          val list = mutableListOf<UiElementConfig>()
          val items = po.optJSONArray("elements") ?: JSONArray()
          for (j in 0 until items.length()) {
            val eo = items.getJSONObject(j)
            list.add(
              UiElementConfig(
                id = eo.getString("id"),
                label = eo.optString("label", eo.getString("id")),
                offsetX = eo.optDouble("offsetX", 0.0).toFloat(),
                offsetY = eo.optDouble("offsetY", 0.0).toFloat(),
                scale = eo.optDouble("scale", 1.0).toFloat().coerceIn(0.65f, 1.5f),
                visible = eo.optBoolean("visible", true),
                dockEdge = runCatching { DockEdge.valueOf(eo.optString("dockEdge", "LEFT")) }
                  .getOrDefault(DockEdge.LEFT)
              )
            )
          }
          presets.add(UiLayoutPreset(po.optString("name", "Preset ${i + 1}"), list))
        }
      }

      val scMap = defaultShortcuts().associateBy { it.actionId }.toMutableMap()
      val scArr = root.optJSONArray("shortcuts")
      if (scArr != null) {
        for (i in 0 until scArr.length()) {
          val so = scArr.getJSONObject(i)
          val actionId = so.optString("actionId")
          val base = scMap[actionId]
          if (actionId.isNotBlank()) {
            scMap[actionId] = ShortcutBinding(
              actionId = actionId,
              category = so.optString("category", base?.category ?: "General"),
              label = so.optString("label", base?.label ?: actionId),
              keyLabel = so.optString("keyLabel", base?.keyLabel ?: ""),
              ctrlRequired = so.optBoolean("ctrlRequired", false),
              shiftRequired = so.optBoolean("shiftRequired", false)
            )
          }
        }
      }

      UiCustomizationState(
        editMode = false,
        elements = elMap.values.toList(),
        namedPresets = presets,
        shortcuts = scMap.values.toList()
      )
    } catch (_: Throwable) {
      UiCustomizationState()
    }
  }

  fun save(context: Context, state: UiCustomizationState): Boolean = synchronized(lock) {
    return try {
      val root = JSONObject()
      val elArr = JSONArray()
      for (e in state.elements) {
        elArr.put(elementToJson(e))
      }
      root.put("elements", elArr)

      val pArr = JSONArray()
      for (p in state.namedPresets) {
        val po = JSONObject().apply {
          put("name", p.name)
          val arr = JSONArray()
          p.elements.forEach { arr.put(elementToJson(it)) }
          put("elements", arr)
        }
        pArr.put(po)
      }
      root.put("presets", pArr)

      val scArr = JSONArray()
      for (s in state.shortcuts) {
        scArr.put(JSONObject().apply {
          put("actionId", s.actionId)
          put("category", s.category)
          put("label", s.label)
          put("keyLabel", s.keyLabel)
          put("ctrlRequired", s.ctrlRequired)
          put("shiftRequired", s.shiftRequired)
        })
      }
      root.put("shortcuts", scArr)

      val file = File(context.filesDir, FILE_NAME)
      val tmp = File(context.filesDir, "$FILE_NAME.tmp")
      tmp.writeText(root.toString())
      if (file.exists()) file.delete()
      tmp.renameTo(file)
      true
    } catch (_: Throwable) {
      false
    }
  }

  private fun elementToJson(e: UiElementConfig): JSONObject = JSONObject().apply {
    put("id", e.id)
    put("label", e.label)
    put("offsetX", e.offsetX.toDouble())
    put("offsetY", e.offsetY.toDouble())
    put("scale", e.scale.toDouble())
    put("visible", e.visible)
    put("dockEdge", e.dockEdge.name)
  }
}
