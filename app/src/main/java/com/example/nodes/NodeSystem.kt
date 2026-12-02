package com.example.nodes

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import com.example.engine.PbrMaterial
import com.example.model3d.ShaderType
import com.example.model3d.TextureType

enum class SocketType {
  FLOAT,
  COLOR,
  VECTOR,
  SHADER
}

data class NodeSocket(
  val id: String,
  val name: String,
  val type: SocketType,
  val isOutput: Boolean,
  var floatValue: Float = 0f,
  var colorValue: Color = Color.White
)

enum class ShaderNodeType(val label: String) {
  MATERIAL_OUTPUT("Material Output"),
  PRINCIPLED_BSDF("Principled BSDF"),
  GLASS_BSDF("Glass BSDF"),
  WATER_SHADER("Water Shader"),
  FIRE_SHADER("Fire Volumetric"),
  SMOKE_SHADER("Smoke Volume"),
  VOLUME_SHADER("Principled Volume"),
  TRANSPARENT_BSDF("Transparent BSDF"),
  SUBSURFACE_SCATTERING("Subsurface BSDF"),
  EMISSION_SHADER("Emission Shader"),
  FRESNEL_NODE("Fresnel / IOR"),
  RGB_COLOR("RGB Color"),
  VALUE_FLOAT("Value"),
  NOISE_TEXTURE("Noise Texture"),
  VORONOI_TEXTURE("Voronoi Texture"),
  MATH_OP("Math (Mix/Add/Mul)")
}

enum class MathNodeMode(val label: String) {
  ADD("Add"),
  MULTIPLY("Multiply"),
  AVERAGE("Mix 50%")
}

data class ShaderNode(
  val id: String,
  var title: String,
  val type: ShaderNodeType,
  var position: Offset,
  val inputs: MutableList<NodeSocket> = mutableListOf(),
  val outputs: MutableList<NodeSocket> = mutableListOf(),
  var mathMode: MathNodeMode = MathNodeMode.MULTIPLY
)

data class NodeLink(
  val id: String,
  val fromNodeId: String,
  val fromSocketId: String,
  val toNodeId: String,
  val toSocketId: String
)

class NodeGraph {
  val nodes = mutableListOf<ShaderNode>()
  val links = mutableListOf<NodeLink>()
  private var nextId = 10
  var metallicEnabled: Boolean = true
  var roughnessEnabled: Boolean = true
  var emissiveEnabled: Boolean = true

  init {
    createDefaultGraph()
  }

  fun createDefaultGraph() {
    nodes.clear()
    links.clear()
    metallicEnabled = true
    roughnessEnabled = true
    emissiveEnabled = true

    val outputNode = ShaderNode(
      id = "output",
      title = "Material Output",
      type = ShaderNodeType.MATERIAL_OUTPUT,
      position = Offset(620f, 110f),
      inputs = mutableListOf(
        NodeSocket("surface", "Surface", SocketType.SHADER, false),
        NodeSocket("displacement", "Displacement", SocketType.FLOAT, false, floatValue = 0f)
      )
    )

    val bsdfNode = ShaderNode(
      id = "principled",
      title = "Principled BSDF",
      type = ShaderNodeType.PRINCIPLED_BSDF,
      position = Offset(315f, 36f),
      inputs = mutableListOf(
        NodeSocket("base_color", "Base Color", SocketType.COLOR, false, colorValue = Color(0xFFE87D0D)),
        NodeSocket("metallic", "Metallic", SocketType.FLOAT, false, floatValue = 0.2f),
        NodeSocket("roughness", "Roughness", SocketType.FLOAT, false, floatValue = 0.35f),
        NodeSocket("specular", "Specular", SocketType.FLOAT, false, floatValue = 0.5f),
        NodeSocket("bump", "Bump", SocketType.FLOAT, false, floatValue = 0f),
        NodeSocket("emission", "Emission Color", SocketType.COLOR, false, colorValue = Color.Black),
        NodeSocket("emission_str", "Emission Str", SocketType.FLOAT, false, floatValue = 0f)
      ),
      outputs = mutableListOf(
        NodeSocket("bsdf", "BSDF", SocketType.SHADER, true)
      )
    )

    val colorNode = ShaderNode(
      id = "color_source",
      title = "RGB Color",
      type = ShaderNodeType.RGB_COLOR,
      position = Offset(20f, 28f),
      outputs = mutableListOf(
        NodeSocket("color_out", "Color", SocketType.COLOR, true, colorValue = Color(0xFFE87D0D))
      )
    )

    val noiseNode = ShaderNode(
      id = "noise",
      title = "Noise Texture",
      type = ShaderNodeType.NOISE_TEXTURE,
      position = Offset(20f, 165f),
      inputs = mutableListOf(
        NodeSocket("scale", "Scale", SocketType.FLOAT, false, floatValue = 5f),
        NodeSocket("detail", "Detail", SocketType.FLOAT, false, floatValue = 2f)
      ),
      outputs = mutableListOf(
        NodeSocket("fac", "Fac", SocketType.FLOAT, true, floatValue = 0.5f),
        NodeSocket("noise_color", "Color", SocketType.COLOR, true, colorValue = Color(0xFF42A5F5))
      )
    )

    nodes.addAll(listOf(colorNode, noiseNode, bsdfNode, outputNode))

    links.add(NodeLink("link1", "color_source", "color_out", "principled", "base_color"))
    links.add(NodeLink("link2", "principled", "bsdf", "output", "surface"))
  }

  fun syncFromMaterial(mat: PbrMaterial) {
    metallicEnabled = mat.metallicEnabled
    roughnessEnabled = mat.roughnessEnabled
    emissiveEnabled = mat.emissiveEnabled

    val colorNode = nodes.firstOrNull { it.id == "color_source" || it.type == ShaderNodeType.RGB_COLOR }
    colorNode?.outputs?.firstOrNull { it.id == "color_out" }?.colorValue = mat.baseColor

    val bsdfNode = nodes.firstOrNull { it.id == "principled" || it.type == ShaderNodeType.PRINCIPLED_BSDF }
    bsdfNode?.inputs?.forEach { sock ->
      when (sock.id) {
        "base_color" -> sock.colorValue = mat.baseColor
        "metallic" -> sock.floatValue = mat.metallic
        "roughness" -> sock.floatValue = mat.roughness
        "specular" -> sock.floatValue = mat.specular
        "bump" -> sock.floatValue = mat.bumpStrength
        "emission" -> sock.colorValue = mat.emissionColor
        "emission_str" -> sock.floatValue = mat.emissionStrength
      }
    }

    nodes.firstOrNull { it.type == ShaderNodeType.MATERIAL_OUTPUT }?.inputs?.firstOrNull { it.id == "displacement" }
      ?.floatValue = mat.displacementStrength

    nodes.filter { it.type == ShaderNodeType.GLASS_BSDF }.forEach { glassNode ->
      glassNode.inputs.forEach { sock ->
        when (sock.id) {
          "color" -> sock.colorValue = mat.baseColor
          "roughness" -> sock.floatValue = mat.roughness
          "ior" -> sock.floatValue = mat.ior
        }
      }
    }

    nodes.filter { it.type == ShaderNodeType.EMISSION_SHADER }.forEach { emNode ->
      emNode.inputs.forEach { sock ->
        when (sock.id) {
          "color" -> sock.colorValue = mat.emissionColor
          "strength" -> sock.floatValue = mat.emissionStrength
        }
      }
    }
  }

  fun hasLinkToPrincipled(socketId: String): Boolean {
    val bsdf = nodes.firstOrNull { it.id == "principled" || it.type == ShaderNodeType.PRINCIPLED_BSDF } ?: return false
    return links.any { it.toNodeId == bsdf.id && it.toSocketId == socketId }
  }

  fun toggleProceduralLinkToPrincipled(socketId: String): Boolean {
    val bsdf = nodes.firstOrNull { it.id == "principled" || it.type == ShaderNodeType.PRINCIPLED_BSDF } ?: return false
    val existing = links.any { it.toNodeId == bsdf.id && it.toSocketId == socketId }
    if (existing) {
      links.removeAll { it.toNodeId == bsdf.id && it.toSocketId == socketId }
      return false
    }
    val noise = nodes.firstOrNull { it.type == ShaderNodeType.NOISE_TEXTURE }
      ?: addNode(ShaderNodeType.NOISE_TEXTURE, Offset(20f, 165f))
    val outSock = if (socketId == "base_color" || socketId == "emission") "noise_color" else "fac"
    connectSockets(noise.id, outSock, bsdf.id, socketId)
    return true
  }

  fun addNode(type: ShaderNodeType, position: Offset = Offset(160f, 180f)): ShaderNode {
    val uid = "node_${nextId++}"
    val node = when (type) {
      ShaderNodeType.RGB_COLOR -> ShaderNode(
        id = uid, title = "RGB Color", type = type, position = position,
        outputs = mutableListOf(NodeSocket("color_out", "Color", SocketType.COLOR, true, colorValue = Color(0xFF42A5F5)))
      )
      ShaderNodeType.VALUE_FLOAT -> ShaderNode(
        id = uid, title = "Value", type = type, position = position,
        inputs = mutableListOf(NodeSocket("in_val", "Set", SocketType.FLOAT, false, floatValue = 0.5f)),
        outputs = mutableListOf(NodeSocket("val_out", "Value", SocketType.FLOAT, true, floatValue = 0.5f))
      )
      ShaderNodeType.NOISE_TEXTURE -> ShaderNode(
        id = uid, title = "Noise Texture", type = type, position = position,
        inputs = mutableListOf(NodeSocket("scale", "Scale", SocketType.FLOAT, false, floatValue = 5f)),
        outputs = mutableListOf(
          NodeSocket("fac", "Fac", SocketType.FLOAT, true, floatValue = 0.5f),
          NodeSocket("noise_color", "Color", SocketType.COLOR, true, colorValue = Color(0xFF42A5F5))
        )
      )
      ShaderNodeType.VORONOI_TEXTURE -> ShaderNode(
        id = uid, title = "Voronoi Texture", type = type, position = position,
        inputs = mutableListOf(NodeSocket("scale", "Scale", SocketType.FLOAT, false, floatValue = 6f)),
        outputs = mutableListOf(
          NodeSocket("fac", "Distance", SocketType.FLOAT, true, floatValue = 0.45f),
          NodeSocket("voronoi_color", "Color", SocketType.COLOR, true, colorValue = Color(0xFFAB47BC))
        )
      )
      ShaderNodeType.MATH_OP -> ShaderNode(
        id = uid, title = "Math", type = type, position = position,
        inputs = mutableListOf(
          NodeSocket("a", "Value A", SocketType.FLOAT, false, floatValue = 0.5f),
          NodeSocket("b", "Value B", SocketType.FLOAT, false, floatValue = 0.5f)
        ),
        outputs = mutableListOf(NodeSocket("result", "Value", SocketType.FLOAT, true, floatValue = 0.25f))
      )
      ShaderNodeType.GLASS_BSDF -> ShaderNode(
        id = uid, title = "Glass BSDF", type = type, position = position,
        inputs = mutableListOf(
          NodeSocket("color", "Color", SocketType.COLOR, false, colorValue = Color(0xFFC8ECFF)),
          NodeSocket("roughness", "Roughness", SocketType.FLOAT, false, floatValue = 0.08f),
          NodeSocket("ior", "IOR", SocketType.FLOAT, false, floatValue = 1.45f)
        ),
        outputs = mutableListOf(NodeSocket("glass_out", "BSDF", SocketType.SHADER, true))
      )
      ShaderNodeType.WATER_SHADER -> ShaderNode(
        id = uid, title = "Water Shader", type = type, position = position,
        inputs = mutableListOf(
          NodeSocket("color", "Tint", SocketType.COLOR, false, colorValue = Color(0xFF0E7490)),
          NodeSocket("roughness", "Roughness", SocketType.FLOAT, false, floatValue = 0.04f),
          NodeSocket("ior", "IOR", SocketType.FLOAT, false, floatValue = 1.333f),
          NodeSocket("caustics", "Caustics", SocketType.FLOAT, false, floatValue = 0.75f)
        ),
        outputs = mutableListOf(NodeSocket("water_out", "Shader", SocketType.SHADER, true))
      )
      ShaderNodeType.FIRE_SHADER -> ShaderNode(
        id = uid, title = "Fire Volumetric", type = type, position = position,
        inputs = mutableListOf(
          NodeSocket("color", "Flame Tint", SocketType.COLOR, false, colorValue = Color(0xFFFF6D00)),
          NodeSocket("temp", "Temp (x1000K)", SocketType.FLOAT, false, floatValue = 2.8f),
          NodeSocket("strength", "Intensity", SocketType.FLOAT, false, floatValue = 2.5f)
        ),
        outputs = mutableListOf(NodeSocket("fire_out", "Volume", SocketType.SHADER, true))
      )
      ShaderNodeType.SMOKE_SHADER -> ShaderNode(
        id = uid, title = "Smoke Volume", type = type, position = position,
        inputs = mutableListOf(
          NodeSocket("color", "Smoke Albedo", SocketType.COLOR, false, colorValue = Color(0xFF78909C)),
          NodeSocket("density", "Density", SocketType.FLOAT, false, floatValue = 0.7f)
        ),
        outputs = mutableListOf(NodeSocket("smoke_out", "Volume", SocketType.SHADER, true))
      )
      ShaderNodeType.VOLUME_SHADER -> ShaderNode(
        id = uid, title = "Principled Volume", type = type, position = position,
        inputs = mutableListOf(
          NodeSocket("color", "Scatter", SocketType.COLOR, false, colorValue = Color(0xFFB0BEC5)),
          NodeSocket("density", "Density", SocketType.FLOAT, false, floatValue = 0.55f),
          NodeSocket("anisotropy", "Anisotropy", SocketType.FLOAT, false, floatValue = 0.35f)
        ),
        outputs = mutableListOf(NodeSocket("vol_out", "Volume", SocketType.SHADER, true))
      )
      ShaderNodeType.TRANSPARENT_BSDF -> ShaderNode(
        id = uid, title = "Transparent BSDF", type = type, position = position,
        inputs = mutableListOf(
          NodeSocket("color", "Color", SocketType.COLOR, false, colorValue = Color(0xFFE0F7FA)),
          NodeSocket("alpha", "Opacity", SocketType.FLOAT, false, floatValue = 0.35f)
        ),
        outputs = mutableListOf(NodeSocket("transp_out", "BSDF", SocketType.SHADER, true))
      )
      ShaderNodeType.SUBSURFACE_SCATTERING -> ShaderNode(
        id = uid, title = "Subsurface BSDF", type = type, position = position,
        inputs = mutableListOf(
          NodeSocket("color", "Base Color", SocketType.COLOR, false, colorValue = Color(0xFFE8A48A)),
          NodeSocket("sss", "SSS Weight", SocketType.FLOAT, false, floatValue = 0.65f),
          NodeSocket("roughness", "Roughness", SocketType.FLOAT, false, floatValue = 0.38f)
        ),
        outputs = mutableListOf(NodeSocket("sss_out", "BSDF", SocketType.SHADER, true))
      )
      ShaderNodeType.FRESNEL_NODE -> ShaderNode(
        id = uid, title = "Fresnel / IOR", type = type, position = position,
        inputs = mutableListOf(NodeSocket("ior", "IOR", SocketType.FLOAT, false, floatValue = 1.45f)),
        outputs = mutableListOf(NodeSocket("fac", "Fac", SocketType.FLOAT, true, floatValue = 0.45f))
      )
      ShaderNodeType.EMISSION_SHADER -> ShaderNode(
        id = uid, title = "Emission Shader", type = type, position = position,
        inputs = mutableListOf(
          NodeSocket("color", "Color", SocketType.COLOR, false, colorValue = Color(0xFFFF9800)),
          NodeSocket("strength", "Strength", SocketType.FLOAT, false, floatValue = 1.8f)
        ),
        outputs = mutableListOf(NodeSocket("emission_out", "Emission", SocketType.SHADER, true))
      )
      ShaderNodeType.PRINCIPLED_BSDF -> ShaderNode(
        id = uid, title = "Principled BSDF", type = type, position = position,
        inputs = mutableListOf(
          NodeSocket("base_color", "Base Color", SocketType.COLOR, false, colorValue = Color(0xFFE87D0D)),
          NodeSocket("metallic", "Metallic", SocketType.FLOAT, false, floatValue = 0.2f),
          NodeSocket("roughness", "Roughness", SocketType.FLOAT, false, floatValue = 0.35f),
          NodeSocket("specular", "Specular", SocketType.FLOAT, false, floatValue = 0.5f),
          NodeSocket("bump", "Bump", SocketType.FLOAT, false, floatValue = 0f),
          NodeSocket("sss", "Subsurface", SocketType.FLOAT, false, floatValue = 0f),
          NodeSocket("anisotropy", "Anisotropy", SocketType.FLOAT, false, floatValue = 0f)
        ),
        outputs = mutableListOf(NodeSocket("bsdf", "BSDF", SocketType.SHADER, true))
      )
      ShaderNodeType.MATERIAL_OUTPUT -> ShaderNode(
        id = uid, title = "Material Output", type = type, position = position,
        inputs = mutableListOf(
          NodeSocket("surface", "Surface", SocketType.SHADER, false),
          NodeSocket("displacement", "Displacement", SocketType.FLOAT, false)
        )
      )
    }
    nodes.add(node)
    return node
  }

  fun removeNode(nodeId: String): Boolean {
    if (nodeId == "output" || nodeId == "principled") return false
    val removed = nodes.removeAll { it.id == nodeId }
    if (removed) {
      links.removeAll { it.fromNodeId == nodeId || it.toNodeId == nodeId }
    }
    return removed
  }

  fun connectSockets(
    fromNodeId: String,
    fromSocketId: String,
    toNodeId: String,
    toSocketId: String
  ): Boolean {
    if (fromNodeId == toNodeId) return false
    val fromNode = nodes.firstOrNull { it.id == fromNodeId } ?: return false
    val toNode = nodes.firstOrNull { it.id == toNodeId } ?: return false
    val fromSock = fromNode.outputs.firstOrNull { it.id == fromSocketId } ?: return false
    val toSock = toNode.inputs.firstOrNull { it.id == toSocketId } ?: return false
    // Allow FLOAT <-> COLOR implicit conversion like Blender, but keep SHADER strict
    if ((fromSock.type == SocketType.SHADER) != (toSock.type == SocketType.SHADER)) return false

    links.removeAll { it.toNodeId == toNodeId && it.toSocketId == toSocketId }
    links.add(NodeLink("link_${nextId++}", fromNodeId, fromSocketId, toNodeId, toSocketId))
    return true
  }

  fun removeLinksTo(toNodeId: String, toSocketId: String) {
    links.removeAll { it.toNodeId == toNodeId && it.toSocketId == toSocketId }
  }

  fun evaluateToMaterial(preserveFrom: PbrMaterial? = null): PbrMaterial {
    val base = preserveFrom ?: PbrMaterial()
    val outputNode = nodes.firstOrNull { it.type == ShaderNodeType.MATERIAL_OUTPUT }
    val surfaceLink = outputNode?.let { out ->
      links.firstOrNull { it.toNodeId == out.id && it.toSocketId == "surface" }
    }
    val surfaceSrcNode = surfaceLink?.let { link -> nodes.firstOrNull { it.id == link.fromNodeId } }
    val outputDisp = outputNode?.let { resolveFloatInput(it, "displacement", 0f) } ?: 0f

    if (surfaceSrcNode?.type == ShaderNodeType.EMISSION_SHADER) {
      val emColor = resolveColorInput(surfaceSrcNode, "color", Color(0xFFFF9800))
      val emStr = resolveFloatInput(surfaceSrcNode, "strength", 1.5f)
      return base.copy(
        name = "Emission Shader",
        baseColor = emColor,
        metallic = 0f,
        roughness = 0.8f,
        specular = 0.1f,
        emissionColor = emColor,
        emissionStrength = emStr.coerceIn(0f, 5f),
        shaderType = ShaderType.EMISSION,
        bumpStrength = outputDisp.coerceIn(0f, 1f),
        metallicEnabled = metallicEnabled,
        roughnessEnabled = roughnessEnabled,
        emissiveEnabled = emissiveEnabled
      )
    }

    if (surfaceSrcNode?.type == ShaderNodeType.GLASS_BSDF) {
      val glassColor = resolveColorInput(surfaceSrcNode, "color", Color(0xFFC8ECFF))
      val glassRough = resolveFloatInput(surfaceSrcNode, "roughness", 0.08f)
      val glassIor = resolveFloatInput(surfaceSrcNode, "ior", 1.45f)
      return base.copy(
        name = "Glass BSDF",
        baseColor = glassColor,
        metallic = 0f,
        roughness = glassRough.coerceIn(0.01f, 0.9f),
        specular = 0.95f,
        alpha = 0.35f,
        shaderType = ShaderType.GLASS,
        ior = glassIor.coerceIn(1.0f, 2.4f),
        transmission = 0.92f,
        bumpStrength = outputDisp.coerceIn(0f, 1f),
        displacementStrength = outputDisp.coerceIn(0f, 1f),
        metallicEnabled = metallicEnabled,
        roughnessEnabled = roughnessEnabled,
        emissiveEnabled = emissiveEnabled
      )
    }

    if (surfaceSrcNode?.type == ShaderNodeType.WATER_SHADER) {
      val waterColor = resolveColorInput(surfaceSrcNode, "color", Color(0xFF0E7490))
      val rough = resolveFloatInput(surfaceSrcNode, "roughness", 0.04f)
      val ior = resolveFloatInput(surfaceSrcNode, "ior", 1.333f)
      val caustics = resolveFloatInput(surfaceSrcNode, "caustics", 0.75f)
      return base.copy(
        name = "Water Shader",
        baseColor = waterColor,
        metallic = 0.04f,
        roughness = rough.coerceIn(0.01f, 0.45f),
        specular = 0.98f,
        alpha = 0.58f,
        shaderType = ShaderType.WATER,
        ior = ior.coerceIn(1.25f, 1.55f),
        transmission = 0.94f,
        fresnelStrength = 0.92f,
        causticsStrength = caustics.coerceIn(0f, 1.5f),
        displacementStrength = outputDisp.coerceIn(0f, 1f),
        metallicEnabled = metallicEnabled,
        roughnessEnabled = roughnessEnabled,
        emissiveEnabled = emissiveEnabled
      )
    }

    if (surfaceSrcNode?.type == ShaderNodeType.FIRE_SHADER) {
      val flameCol = resolveColorInput(surfaceSrcNode, "color", Color(0xFFFF6D00))
      val tempK = (resolveFloatInput(surfaceSrcNode, "temp", 2.8f) * 1000f).coerceIn(1000f, 6500f)
      val str = resolveFloatInput(surfaceSrcNode, "strength", 2.5f)
      return base.copy(
        name = "Volumetric Fire",
        baseColor = flameCol,
        metallic = 0f,
        roughness = 0.95f,
        emissionColor = flameCol,
        emissionStrength = str.coerceIn(0.2f, 5f),
        alpha = 0.85f,
        shaderType = ShaderType.FIRE,
        volumeDensity = 0.8f,
        emissionTempKelvin = tempK,
        metallicEnabled = metallicEnabled,
        roughnessEnabled = roughnessEnabled,
        emissiveEnabled = emissiveEnabled
      )
    }

    if (surfaceSrcNode?.type == ShaderNodeType.SMOKE_SHADER) {
      val smokeCol = resolveColorInput(surfaceSrcNode, "color", Color(0xFF78909C))
      val dens = resolveFloatInput(surfaceSrcNode, "density", 0.7f)
      return base.copy(
        name = "Smoke Volume",
        baseColor = smokeCol,
        metallic = 0f,
        roughness = 0.96f,
        specular = 0.1f,
        alpha = (0.35f + dens * 0.55f).coerceIn(0.15f, 0.95f),
        shaderType = ShaderType.SMOKE,
        volumeDensity = dens.coerceIn(0.05f, 1.5f),
        metallicEnabled = metallicEnabled,
        roughnessEnabled = roughnessEnabled,
        emissiveEnabled = emissiveEnabled
      )
    }

    if (surfaceSrcNode?.type == ShaderNodeType.VOLUME_SHADER) {
      val col = resolveColorInput(surfaceSrcNode, "color", Color(0xFFB0BEC5))
      val dens = resolveFloatInput(surfaceSrcNode, "density", 0.55f)
      val aniso = resolveFloatInput(surfaceSrcNode, "anisotropy", 0.35f)
      return base.copy(
        name = "Principled Volume",
        baseColor = col,
        metallic = 0f,
        roughness = 0.92f,
        alpha = (0.28f + dens * 0.55f).coerceIn(0.1f, 0.95f),
        shaderType = ShaderType.VOLUME,
        volumeDensity = dens.coerceIn(0.05f, 1.5f),
        anisotropy = aniso.coerceIn(-0.8f, 0.95f),
        metallicEnabled = metallicEnabled,
        roughnessEnabled = roughnessEnabled,
        emissiveEnabled = emissiveEnabled
      )
    }

    if (surfaceSrcNode?.type == ShaderNodeType.TRANSPARENT_BSDF) {
      val col = resolveColorInput(surfaceSrcNode, "color", Color(0xFFE0F7FA))
      val op = resolveFloatInput(surfaceSrcNode, "alpha", 0.35f)
      return base.copy(
        name = "Transparent BSDF",
        baseColor = col,
        metallic = 0f,
        roughness = 0.12f,
        specular = 0.5f,
        alpha = op.coerceIn(0.05f, 0.98f),
        shaderType = ShaderType.TRANSPARENT,
        transmission = (1f - op).coerceIn(0.1f, 0.98f),
        metallicEnabled = metallicEnabled,
        roughnessEnabled = roughnessEnabled,
        emissiveEnabled = emissiveEnabled
      )
    }

    if (surfaceSrcNode?.type == ShaderNodeType.SUBSURFACE_SCATTERING) {
      val col = resolveColorInput(surfaceSrcNode, "color", Color(0xFFE8A48A))
      val sss = resolveFloatInput(surfaceSrcNode, "sss", 0.65f)
      val rough = resolveFloatInput(surfaceSrcNode, "roughness", 0.38f)
      return base.copy(
        name = "Subsurface BSDF",
        baseColor = col,
        metallic = 0f,
        roughness = rough.coerceIn(0.05f, 0.95f),
        specular = 0.55f,
        shaderType = ShaderType.SUBSURFACE,
        subsurface = sss.coerceIn(0f, 1f),
        bumpStrength = outputDisp.coerceIn(0f, 1f),
        metallicEnabled = metallicEnabled,
        roughnessEnabled = roughnessEnabled,
        emissiveEnabled = emissiveEnabled
      )
    }

    val bsdfNode = (if (surfaceSrcNode?.type == ShaderNodeType.PRINCIPLED_BSDF) surfaceSrcNode else null)
      ?: nodes.firstOrNull { it.type == ShaderNodeType.PRINCIPLED_BSDF }
      ?: return base

    val baseColorLink = links.firstOrNull { it.toNodeId == bsdfNode.id && it.toSocketId == "base_color" }
    var texType = base.textureType
    var texScale = base.textureScale
    val baseColor = if (baseColorLink != null) {
      val srcNode = nodes.firstOrNull { it.id == baseColorLink.fromNodeId }
      if (srcNode?.type == ShaderNodeType.NOISE_TEXTURE) {
        texType = TextureType.NOISE
        texScale = resolveFloatInput(srcNode, "scale", 5f).coerceIn(1f, 16f)
      } else if (srcNode?.type == ShaderNodeType.VORONOI_TEXTURE) {
        texType = TextureType.VORONOI
        texScale = resolveFloatInput(srcNode, "scale", 6f).coerceIn(1f, 16f)
      }
      resolveColorOutput(srcNode, baseColorLink.fromSocketId)
        ?: bsdfNode.inputs.firstOrNull { it.id == "base_color" }?.colorValue
        ?: Color.Gray
    } else {
      bsdfNode.inputs.firstOrNull { it.id == "base_color" }?.colorValue ?: Color.Gray
    }

    val metallic = resolveFloatInput(bsdfNode, "metallic", 0.1f)
    val roughness = resolveFloatInput(bsdfNode, "roughness", 0.4f)
    val specular = resolveFloatInput(bsdfNode, "specular", 0.5f)
    val bump = maxOf(resolveFloatInput(bsdfNode, "bump", 0f), outputDisp)
    val emission = resolveColorInput(bsdfNode, "emission", Color.Black)
    val emissionStr = resolveFloatInput(bsdfNode, "emission_str", 0f)

    val bumpLinked = links.any { it.toNodeId == bsdfNode.id && it.toSocketId == "bump" }
    val resolvedBump = if (bumpLinked && bump <= 0.01f) 0.45f else bump
    val sss = resolveFloatInput(bsdfNode, "sss", base.subsurface)
    val anisotropy = resolveFloatInput(bsdfNode, "anisotropy", base.anisotropy)

    return base.copy(
      name = "Principled BSDF",
      baseColor = baseColor,
      metallic = metallic.coerceIn(0f, 1f),
      roughness = roughness.coerceIn(0.01f, 1f),
      specular = specular.coerceIn(0f, 1f),
      emissionColor = emission,
      emissionStrength = emissionStr.coerceIn(0f, 5f),
      textureType = texType,
      textureScale = texScale,
      shaderType = ShaderType.PRINCIPLED,
      bumpStrength = resolvedBump.coerceIn(0f, 1f),
      subsurface = sss.coerceIn(0f, 1f),
      anisotropy = anisotropy.coerceIn(-0.9f, 0.9f),
      displacementStrength = outputDisp.coerceIn(0f, 1f),
      metallicEnabled = metallicEnabled,
      roughnessEnabled = roughnessEnabled,
      emissiveEnabled = emissiveEnabled
    )
  }

  private fun resolveColorInput(node: ShaderNode, socketId: String, fallback: Color): Color {
    val link = links.firstOrNull { it.toNodeId == node.id && it.toSocketId == socketId }
    if (link != null) {
      val srcNode = nodes.firstOrNull { it.id == link.fromNodeId }
      resolveColorOutput(srcNode, link.fromSocketId)?.let { return it }
    }
    return node.inputs.firstOrNull { it.id == socketId }?.colorValue ?: fallback
  }

  private fun resolveColorOutput(node: ShaderNode?, socketId: String): Color? {
    if (node == null) return null
    val outSock = node.outputs.firstOrNull { it.id == socketId } ?: return null
    if (outSock.type == SocketType.FLOAT) {
      val v = evaluateNodeFloatOutput(node, socketId).coerceIn(0f, 1f)
      return Color(v, v, v, 1f)
    }
    return outSock.colorValue
  }

  private fun resolveFloatInput(node: ShaderNode, socketId: String, fallback: Float, depth: Int = 0): Float {
    if (depth > 8) return fallback
    val link = links.firstOrNull { it.toNodeId == node.id && it.toSocketId == socketId }
    if (link != null) {
      val srcNode = nodes.firstOrNull { it.id == link.fromNodeId }
      if (srcNode != null) return evaluateNodeFloatOutput(srcNode, link.fromSocketId, depth + 1)
    }
    return node.inputs.firstOrNull { it.id == socketId }?.floatValue ?: fallback
  }

  private fun evaluateNodeFloatOutput(node: ShaderNode, socketId: String, depth: Int = 0): Float {
    return when (node.type) {
      ShaderNodeType.VALUE_FLOAT -> node.inputs.firstOrNull { it.id == "in_val" }?.floatValue
        ?: node.outputs.firstOrNull()?.floatValue ?: 0.5f
      ShaderNodeType.MATH_OP -> {
        val a = resolveFloatInput(node, "a", 0.5f, depth + 1)
        val b = resolveFloatInput(node, "b", 0.5f, depth + 1)
        when (node.mathMode) {
          MathNodeMode.ADD -> a + b
          MathNodeMode.MULTIPLY -> a * b
          MathNodeMode.AVERAGE -> (a + b) * 0.5f
        }
      }
      ShaderNodeType.FRESNEL_NODE -> {
        val ior = resolveFloatInput(node, "ior", 1.45f, depth + 1).coerceIn(1.0f, 2.5f)
        val r0 = ((1f - ior) / (1f + ior)).let { it * it }
        (r0 + (1f - r0) * 0.32f).coerceIn(0.04f, 1.0f)
      }
      ShaderNodeType.NOISE_TEXTURE, ShaderNodeType.VORONOI_TEXTURE -> {
        node.outputs.firstOrNull { it.id == socketId }?.floatValue ?: 0.5f
      }
      else -> node.outputs.firstOrNull { it.id == socketId }?.floatValue ?: 0f
    }
  }
}
