package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.PbrMaterial
import com.example.nodes.*
import com.example.ui.theme.*
import kotlin.math.roundToInt

@Composable
fun NodeEditorCanvas(
  nodeGraph: NodeGraph,
  onGraphChanged: (PbrMaterial) -> Unit,
  onClose: (() -> Unit)? = null,
  modifier: Modifier = Modifier
) {
  val palette = LocalStudioPalette.current
  var panOffset by remember { mutableStateOf(Offset(20f, 20f)) }
  var graphTick by remember { mutableIntStateOf(0) }
  var showAddNodeMenu by remember { mutableStateOf(false) }
  var pendingOutput by remember { mutableStateOf<Pair<String, String>?>(null) }

  val density = LocalDensity.current
  val cardWidthPx = with(density) { 164.dp.toPx() }
  val headerHeightPx = with(density) { 26.dp.toPx() }
  val rowHeightPx = with(density) { 20.dp.toPx() }

  Box(
    modifier = modifier
      .fillMaxWidth()
      .heightIn(min = 165.dp, max = 265.dp)
      .background(palette.darkBase)
  ) {
    Canvas(
      modifier = Modifier
        .fillMaxSize()
        .pointerInput(Unit) {
          detectDragGestures { change, dragAmount ->
            change.consume()
            panOffset += dragAmount
          }
        }
    ) {
      @Suppress("UNUSED_EXPRESSION")
      graphTick
      val gridSpacing = 32f
      val startX = panOffset.x % gridSpacing
      val startY = panOffset.y % gridSpacing
      var x = startX
      while (x < size.width) {
        drawLine(palette.border.copy(alpha = 0.45f), Offset(x, 0f), Offset(x, size.height), 0.6f)
        x += gridSpacing
      }
      var y = startY
      while (y < size.height) {
        drawLine(palette.border.copy(alpha = 0.45f), Offset(0f, y), Offset(size.width, y), 0.6f)
        y += gridSpacing
      }

      val wirePath = Path()
      for (link in nodeGraph.links) {
        val fromNode = nodeGraph.nodes.firstOrNull { it.id == link.fromNodeId } ?: continue
        val toNode = nodeGraph.nodes.firstOrNull { it.id == link.toNodeId } ?: continue
        val fromIdx = fromNode.outputs.indexOfFirst { it.id == link.fromSocketId }.coerceAtLeast(0)
        val toIdx = toNode.inputs.indexOfFirst { it.id == link.toSocketId }.coerceAtLeast(0)

        val fromYOffset = headerHeightPx + (fromNode.inputs.size + fromIdx) * rowHeightPx + rowHeightPx * 0.6f
        val toYOffset = headerHeightPx + toIdx * rowHeightPx + rowHeightPx * 0.6f

        val fromPos = fromNode.position + panOffset + Offset(cardWidthPx, fromYOffset)
        val toPos = toNode.position + panOffset + Offset(0f, toYOffset)
        wirePath.reset()
        wirePath.moveTo(fromPos.x, fromPos.y)
        val dx = ((toPos.x - fromPos.x) * 0.5f).coerceAtLeast(40f)
        wirePath.cubicTo(
          fromPos.x + dx, fromPos.y,
          toPos.x - dx, toPos.y,
          toPos.x, toPos.y
        )
        drawPath(path = wirePath, color = palette.accentLight, style = Stroke(width = 3.0f))
      }
    }

    Box(modifier = Modifier.fillMaxSize()) {
      for (node in nodeGraph.nodes) {
        key(node.id) {
          NodeCard(
            node = node,
            panOffset = panOffset,
            graphTick = graphTick,
            pendingOutput = pendingOutput,
            onPositionChanged = { newPos ->
              node.position = newPos
              graphTick++
            },
            onValueChanged = {
              graphTick++
              onGraphChanged(nodeGraph.evaluateToMaterial())
            },
            onOutputSocketTap = { sockId ->
              pendingOutput = if (pendingOutput == (node.id to sockId)) null else (node.id to sockId)
            },
            onInputSocketTap = { sockId ->
              val src = pendingOutput
              if (src != null) {
                if (nodeGraph.connectSockets(src.first, src.second, node.id, sockId)) {
                  pendingOutput = null
                  graphTick++
                  onGraphChanged(nodeGraph.evaluateToMaterial())
                }
              } else {
                // Tapping a linked input without a pending output disconnects it
                nodeGraph.removeLinksTo(node.id, sockId)
                graphTick++
                onGraphChanged(nodeGraph.evaluateToMaterial())
              }
            },
            onDeleteNode = {
              if (nodeGraph.removeNode(node.id)) {
                pendingOutput = null
                graphTick++
                onGraphChanged(nodeGraph.evaluateToMaterial())
              }
            }
          )
        }
      }
    }

    // Floating Node Toolbar
    Row(
      modifier = Modifier
        .align(Alignment.TopStart)
        .padding(8.dp)
        .clip(RoundedCornerShape(8.dp))
        .background(BlenderHeader.copy(alpha = 0.96f))
        .border(1.dp, BlenderBorder, RoundedCornerShape(8.dp))
        .padding(horizontal = 8.dp, vertical = 5.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
      Icon(Icons.Default.Palette, null, tint = BlenderOrange, modifier = Modifier.size(16.dp))
      Text("Shader Nodes", color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)

      Box {
        StudioActionChip(
          label = "Add Node",
          icon = Icons.Default.Add,
          onClick = { showAddNodeMenu = true },
          accentColor = BlenderCyan,
          testTag = "node_add_button"
        )
        DropdownMenu(
          expanded = showAddNodeMenu,
          onDismissRequest = { showAddNodeMenu = false },
          modifier = Modifier.background(BlenderPanelSurface)
        ) {
          val addableTypes = listOf(
            ShaderNodeType.WATER_SHADER,
            ShaderNodeType.FIRE_SHADER,
            ShaderNodeType.SMOKE_SHADER,
            ShaderNodeType.VOLUME_SHADER,
            ShaderNodeType.SUBSURFACE_SCATTERING,
            ShaderNodeType.GLASS_BSDF,
            ShaderNodeType.TRANSPARENT_BSDF,
            ShaderNodeType.EMISSION_SHADER,
            ShaderNodeType.FRESNEL_NODE,
            ShaderNodeType.VORONOI_TEXTURE,
            ShaderNodeType.NOISE_TEXTURE,
            ShaderNodeType.RGB_COLOR,
            ShaderNodeType.VALUE_FLOAT,
            ShaderNodeType.MATH_OP
          )
          for (type in addableTypes) {
            DropdownMenuItem(
              text = { Text("Add ${type.label}", color = TextPrimary, fontSize = 12.sp) },
              onClick = {
                showAddNodeMenu = false
                val spawnPos = Offset(140f - panOffset.x * 0.25f, 150f + (nodeGraph.nodes.size % 4) * 24f)
                val added = nodeGraph.addNode(type, spawnPos)
                val isSurfaceShader = type in listOf(
                  ShaderNodeType.GLASS_BSDF,
                  ShaderNodeType.WATER_SHADER,
                  ShaderNodeType.FIRE_SHADER,
                  ShaderNodeType.SMOKE_SHADER,
                  ShaderNodeType.VOLUME_SHADER,
                  ShaderNodeType.TRANSPARENT_BSDF,
                  ShaderNodeType.SUBSURFACE_SCATTERING,
                  ShaderNodeType.EMISSION_SHADER
                )
                if (isSurfaceShader) {
                  val outId = added.outputs.firstOrNull()?.id
                  if (outId != null) {
                    nodeGraph.connectSockets(added.id, outId, "output", "surface")
                  }
                }
                graphTick++
                onGraphChanged(nodeGraph.evaluateToMaterial())
              }
            )
          }
          HorizontalDivider(color = BlenderBorder)
          DropdownMenuItem(
            text = { Text("Link Principled BSDF -> Output", color = BlenderGreen, fontSize = 12.sp) },
            onClick = {
              showAddNodeMenu = false
              nodeGraph.connectSockets("principled", "bsdf", "output", "surface")
              graphTick++
              onGraphChanged(nodeGraph.evaluateToMaterial())
            }
          )
        }
      }

      Surface(
        shape = RoundedCornerShape(6.dp),
        color = BlenderCardBg,
        border = BorderStroke(1.dp, BlenderBorder),
        modifier = Modifier
          .size(28.dp)
          .clip(RoundedCornerShape(6.dp))
          .clickable {
            pendingOutput = null
            nodeGraph.createDefaultGraph()
            graphTick++
            onGraphChanged(nodeGraph.evaluateToMaterial())
          }
          .testTag("btn_reset_nodes")
      ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
          Icon(Icons.Default.Refresh, "Reset Nodes", tint = TextPrimary, modifier = Modifier.size(15.dp))
        }
      }

      if (onClose != null) {
        StudioPanelCloseButton(
          onClick = onClose,
          contentDescription = "Close Node Editor",
          size = 28.dp,
          testTag = "btn_close_node_editor"
        )
      }
    }

    if (pendingOutput != null) {
      Surface(
        modifier = Modifier
          .align(Alignment.BottomCenter)
          .padding(8.dp)
          .clickable { pendingOutput = null },
        color = BlenderOrangeDark,
        shape = RoundedCornerShape(12.dp)
      ) {
        Text(
          "Tap an input dot to connect (tap here to cancel)",
          color = Color.White,
          fontSize = 10.sp,
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
      }
    }
  }
}

@Composable
private fun NodeCard(
  node: ShaderNode,
  panOffset: Offset,
  graphTick: Int,
  pendingOutput: Pair<String, String>?,
  onPositionChanged: (Offset) -> Unit,
  onValueChanged: () -> Unit,
  onOutputSocketTap: (String) -> Unit,
  onInputSocketTap: (String) -> Unit,
  onDeleteNode: () -> Unit
) {
  @Suppress("UNUSED_EXPRESSION")
  graphTick
  val currentNode by rememberUpdatedState(node)

  Card(
    modifier = Modifier
      .offset {
        IntOffset(
          (currentNode.position.x + panOffset.x).roundToInt(),
          (currentNode.position.y + panOffset.y).roundToInt()
        )
      }
      .width(164.dp)
      .pointerInput(node.id) {
        detectDragGestures { change, dragAmount ->
          change.consume()
          onPositionChanged(currentNode.position + dragAmount)
        }
      },
    colors = CardDefaults.cardColors(containerColor = BlenderPanelSurface),
    shape = RoundedCornerShape(6.dp),
    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
  ) {
    Column {
      val headerColor = when (node.type) {
        ShaderNodeType.MATERIAL_OUTPUT -> Color(0xFFC62828)
        ShaderNodeType.PRINCIPLED_BSDF -> Color(0xFF2E7D32)
        ShaderNodeType.GLASS_BSDF, ShaderNodeType.TRANSPARENT_BSDF -> Color(0xFF00838F)
        ShaderNodeType.WATER_SHADER -> Color(0xFF0277BD)
        ShaderNodeType.FIRE_SHADER, ShaderNodeType.EMISSION_SHADER -> Color(0xFFE65100)
        ShaderNodeType.SMOKE_SHADER, ShaderNodeType.VOLUME_SHADER -> Color(0xFF455A64)
        ShaderNodeType.SUBSURFACE_SCATTERING -> Color(0xFFAD1457)
        ShaderNodeType.RGB_COLOR -> Color(0xFFF9A825)
        ShaderNodeType.NOISE_TEXTURE, ShaderNodeType.VORONOI_TEXTURE -> Color(0xFF1565C0)
        else -> BlenderCardBg
      }
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .background(headerColor)
          .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(
          node.title,
          color = Color.White,
          fontSize = 10.sp,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.weight(1f)
        )
        if (node.id != "output" && node.id != "principled") {
          Icon(
            Icons.Default.Close,
            "Delete Node",
            tint = Color.White.copy(alpha = 0.85f),
            modifier = Modifier
              .size(13.dp)
              .clickable { onDeleteNode() }
          )
        }
      }
      Column(
        modifier = Modifier.padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
      ) {
        if (node.type == ShaderNodeType.MATH_OP) {
          Text(
            "Op: ${node.mathMode.label}",
            color = BlenderCyan,
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clickable {
              val modes = MathNodeMode.entries
              node.mathMode = modes[(node.mathMode.ordinal + 1) % modes.size]
              onValueChanged()
            }
          )
        }
        for (input in node.inputs) {
          Row(
            modifier = Modifier.fillMaxWidth().height(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
          ) {
            Box(
              modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(getSocketColor(input.type))
                .border(
                  width = if (pendingOutput != null) 1.dp else 0.dp,
                  color = Color.White,
                  shape = CircleShape
                )
                .clickable { onInputSocketTap(input.id) }
            )
            Text(input.name, color = TextPrimary, fontSize = 9.sp, modifier = Modifier.weight(1f))
            if (input.type == SocketType.COLOR) {
              Box(
                modifier = Modifier
                  .size(16.dp)
                  .clip(RoundedCornerShape(3.dp))
                  .background(input.colorValue)
                  .clickable {
                    val palette = listOf(BlenderOrange, BlenderCyan, BlenderGreen, BlenderRed, BlenderBlue, Color.White, Color(0xFFC8ECFF))
                    val nextIdx = (palette.indexOf(input.colorValue) + 1) % palette.size
                    input.colorValue = palette[nextIdx]
                    onValueChanged()
                  }
              )
            } else if (input.type == SocketType.FLOAT) {
              Text(
                "%.2f".format(input.floatValue),
                color = BlenderCyan,
                fontSize = 9.sp,
                modifier = Modifier.clickable {
                  val step = if (input.id == "scale") 2f else if (input.id == "ior") 0.15f else 0.2f
                  val maxVal = if (input.id == "scale") 14f else if (input.id == "ior") 2.2f else 1.0f
                  val minVal = if (input.id == "ior") 1.1f else 0f
                  val next = input.floatValue + step
                  input.floatValue = if (next > maxVal) minVal else next
                  onValueChanged()
                }
              )
            }
          }
        }
        for (output in node.outputs) {
          val isPending = pendingOutput == (node.id to output.id)
          Row(
            modifier = Modifier.fillMaxWidth().height(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.End
          ) {
            if (output.type == SocketType.COLOR) {
              Box(
                modifier = Modifier
                  .size(14.dp)
                  .clip(RoundedCornerShape(3.dp))
                  .background(output.colorValue)
                  .clickable {
                    val palette = listOf(BlenderOrange, BlenderCyan, BlenderGreen, BlenderRed, BlenderBlue, Color.White)
                    val nextIdx = (palette.indexOf(output.colorValue) + 1) % palette.size
                    output.colorValue = palette[nextIdx]
                    onValueChanged()
                  }
              )
              Spacer(Modifier.width(4.dp))
            }
            Text(output.name, color = TextPrimary, fontSize = 9.sp)
            Spacer(Modifier.width(4.dp))
            Box(
              modifier = Modifier
                .size(11.dp)
                .clip(CircleShape)
                .background(getSocketColor(output.type))
                .border(
                  width = if (isPending) 2.dp else 0.dp,
                  color = Color.White,
                  shape = CircleShape
                )
                .clickable { onOutputSocketTap(output.id) }
            )
          }
        }
      }
    }
  }
}

private fun getSocketColor(type: SocketType): Color = when (type) {
  SocketType.SHADER -> Color(0xFF66BB6A)
  SocketType.COLOR -> Color(0xFFFFEE58)
  SocketType.FLOAT -> Color(0xFFB0BEC5)
  SocketType.VECTOR -> Color(0xFF42A5F5)
}
