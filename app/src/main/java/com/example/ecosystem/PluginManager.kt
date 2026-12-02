package com.example.ecosystem

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

enum class PluginPermission(val label: String) {
  SCENE_EDIT("Modify Scene Objects"),
  LIGHTING("Configure Lights & HDRI"),
  ANIMATION("Write Keyframes"),
  MESH_OP("Apply Mesh Operators")
}

data class StudioPlugin(
  val id: String,
  val name: String,
  val version: String,
  val author: String,
  val description: String,
  val permissions: List<PluginPermission>,
  val scriptCommands: List<String>,
  val isEnabled: Boolean = true,
  val isBuiltIn: Boolean = true
)

/**
 * Sandboxed IN3D ULTIMATE Plugin & Extension Manager.
 * Executes declarative scene-automation macros safely without arbitrary native code loading (Play Policy compliant).
 */
object PluginManager {

  private const val FILE_CUSTOM_PLUGINS = "custom_plugins.json"

  val builtInPlugins = listOf(
    StudioPlugin(
      id = "plg_3pt_lighting",
      name = "Studio 3-Point Lighting Rig",
      version = "1.2.0",
      author = "IN3D Core",
      description = "Adds Key, Fill & Rim lights around the origin with softbox HDRI.",
      permissions = listOf(PluginPermission.LIGHTING),
      scriptCommands = listOf("SET_HDRI:STUDIO_NEUTRAL", "ADD_LIGHT:Key:4,5,4", "ADD_LIGHT:Rim:-4,4,-4")
    ),
    StudioPlugin(
      id = "plg_turntable",
      name = "360 Turntable Animator",
      version = "1.0.5",
      author = "IN3D Core",
      description = "Creates a 120-frame 360-degree Y-axis rotation loop on selected mesh.",
      permissions = listOf(PluginPermission.ANIMATION),
      scriptCommands = listOf("KEY_ROT_Y:1:0", "KEY_ROT_Y:120:360")
    ),
    StudioPlugin(
      id = "plg_game_prep",
      name = "Mobile Game Mesh Prep",
      version = "1.1.0",
      author = "IN3D Perf Lab",
      description = "Repairs manifold issues, decimate-optimizes 65%, and applies Box UV unwrap.",
      permissions = listOf(PluginPermission.MESH_OP),
      scriptCommands = listOf("REPAIR_MESH", "UNWRAP_BOX", "DECIMATE:0.65")
    ),
    StudioPlugin(
      id = "plg_sunset_showcase",
      name = "Golden Sunset Stage",
      version = "1.0.2",
      author = "IN3D Looks",
      description = "Applies Golden Sunset HDRI + AO + Ground Shadows for product showcase.",
      permissions = listOf(PluginPermission.LIGHTING),
      scriptCommands = listOf("SET_HDRI:SUNSET_GOLDEN", "ENABLE_AO:true", "ENABLE_SHADOWS:true")
    )
  )

  fun loadAllPlugins(context: Context): List<StudioPlugin> {
    val prefs = context.getSharedPreferences("in3d_plugins", Context.MODE_PRIVATE)
    val builtIns = builtInPlugins.map { p ->
      p.copy(isEnabled = prefs.getBoolean("enabled_${p.id}", true))
    }
    val customFile = File(context.filesDir, FILE_CUSTOM_PLUGINS)
    val customs = if (customFile.exists()) {
      runCatching {
        val arr = JSONArray(customFile.readText())
        (0 until arr.length()).map { i ->
          val o = arr.getJSONObject(i)
          val cmdsArr = o.optJSONArray("commands") ?: JSONArray()
          val cmds = (0 until cmdsArr.length()).map { cmdsArr.getString(it) }
          StudioPlugin(
            id = o.getString("id"),
            name = o.getString("name"),
            version = o.optString("version", "1.0"),
            author = o.optString("author", "User Macro"),
            description = o.optString("description", "Custom declarative macro plugin"),
            permissions = listOf(PluginPermission.SCENE_EDIT, PluginPermission.MESH_OP),
            scriptCommands = cmds,
            isEnabled = prefs.getBoolean("enabled_${o.getString("id")}", true),
            isBuiltIn = false
          )
        }
      }.getOrDefault(emptyList())
    } else emptyList()
    return builtIns + customs
  }

  fun setPluginEnabled(context: Context, pluginId: String, enabled: Boolean) {
    context.getSharedPreferences("in3d_plugins", Context.MODE_PRIVATE)
      .edit()
      .putBoolean("enabled_$pluginId", enabled)
      .apply()
  }

  fun installCustomMacroPlugin(context: Context, name: String, scriptLines: String): StudioPlugin {
    val id = "custom_${System.currentTimeMillis()}"
    val cmds = scriptLines.lines().map { it.trim() }.filter { it.isNotEmpty() }
    val plugin = StudioPlugin(
      id = id,
      name = name.ifBlank { "Custom Macro" },
      version = "1.0.0",
      author = "Local Author",
      description = "User declarative macro (${cmds.size} commands)",
      permissions = listOf(PluginPermission.SCENE_EDIT, PluginPermission.MESH_OP),
      scriptCommands = cmds,
      isEnabled = true,
      isBuiltIn = false
    )
    val existing = loadAllPlugins(context).filter { !it.isBuiltIn } + plugin
    val arr = JSONArray()
    for (p in existing) {
      arr.put(JSONObject().apply {
        put("id", p.id)
        put("name", p.name)
        put("version", p.version)
        put("author", p.author)
        put("description", p.description)
        put("commands", JSONArray(p.scriptCommands))
      })
    }
    File(context.filesDir, FILE_CUSTOM_PLUGINS).writeText(arr.toString(2))
    return plugin
  }

  fun uninstallCustomPlugin(context: Context, pluginId: String): Boolean {
    val file = File(context.filesDir, FILE_CUSTOM_PLUGINS)
    if (!file.exists()) return false
    val remaining = loadAllPlugins(context).filter { !it.isBuiltIn && it.id != pluginId }
    val arr = JSONArray()
    for (p in remaining) {
      arr.put(JSONObject().apply {
        put("id", p.id); put("name", p.name); put("version", p.version)
        put("author", p.author); put("description", p.description)
        put("commands", JSONArray(p.scriptCommands))
      })
    }
    file.writeText(arr.toString(2))
    return true
  }
}
