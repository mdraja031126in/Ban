package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMerge
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.SculptBrush
import com.example.engine.SculptEngine
import com.example.model3d.BooleanOp
import com.example.model3d.ObjectMode
import com.example.model3d.UvUnwrapMethod
import com.example.ui.theme.*

@Composable
fun ToolShelf(
  objectMode: ObjectMode,
  gizmoMode: GizmoMode,
  isKnifeToolActive: Boolean = false,
  proportionalEnabled: Boolean = false,
  onSelectGizmoMode: (GizmoMode) -> Unit,
  onToggleKnife: () -> Unit = {},
  onToggleProportional: () -> Unit = {},
  onDuplicateObject: () -> Unit = {},
  onJoinObject: () -> Unit = {},
  onSeparateFaces: () -> Unit = {},
  onExtrude: () -> Unit,
  onInset: () -> Unit,
  onBevel: () -> Unit,
  onLoopCut: () -> Unit = {},
  onBisect: () -> Unit = {},
  onBridge: () -> Unit = {},
  onBoolean: (BooleanOp) -> Unit = {},
  onRetopo: () -> Unit = {},
  onUvUnwrap: (UvUnwrapMethod) -> Unit = {},
  onRepairMesh: () -> Unit = {},
  onSubdivide: () -> Unit,
  onMerge: () -> Unit,
  onDelete: () -> Unit,
  onSelectAll: () -> Unit = {},
  onClearSelection: () -> Unit = {},
  sculptEngine: SculptEngine,
  onSelectSculptBrush: (SculptBrush) -> Unit,
  onClearMask: () -> Unit = {},
  onInvertMask: () -> Unit = {},
  onVoxelRemesh: () -> Unit = {},
  onMultires: () -> Unit = {},
  modifier: Modifier = Modifier
) {
  var activeBrush by remember { mutableStateOf(sculptEngine.currentBrush) }
  var showBooleanMenu by remember { mutableStateOf(false) }
  var showUvMenu by remember { mutableStateOf(false) }

  Column(
    modifier = modifier
      .width(48.dp)
      .fillMaxHeight()
      .background(BlenderHeader)
      .verticalScroll(rememberScrollState())
      .padding(vertical = 4.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(4.dp)
  ) {
    if (objectMode == ObjectMode.SCULPT) {
      val selectBrush: (SculptBrush) -> Unit = { b ->
        activeBrush = b
        onSelectSculptBrush(b)
      }
      SculptBrushItem(SculptBrush.DRAW, "Draw", Icons.Default.Brush, activeBrush == SculptBrush.DRAW, selectBrush)
      SculptBrushItem(SculptBrush.CLAY, "Clay", Icons.Default.Layers, activeBrush == SculptBrush.CLAY, selectBrush)
      SculptBrushItem(SculptBrush.SMOOTH, "Smooth", Icons.Default.BlurOn, activeBrush == SculptBrush.SMOOTH, selectBrush)
      SculptBrushItem(SculptBrush.GRAB, "Grab", Icons.Default.PanTool, activeBrush == SculptBrush.GRAB, selectBrush)
      SculptBrushItem(SculptBrush.INFLATE, "Inflate", Icons.Default.ControlPointDuplicate, activeBrush == SculptBrush.INFLATE, selectBrush)
      SculptBrushItem(SculptBrush.FLATTEN, "Flatten", Icons.Default.HorizontalRule, activeBrush == SculptBrush.FLATTEN, selectBrush)
      SculptBrushItem(SculptBrush.PINCH, "Pinch", Icons.Default.FilterCenterFocus, activeBrush == SculptBrush.PINCH, selectBrush)
      SculptBrushItem(SculptBrush.CREASE, "Crease", Icons.Default.ContentCut, activeBrush == SculptBrush.CREASE, selectBrush)
      SculptBrushItem(SculptBrush.MASK, "Mask Paint", Icons.Default.Masks, activeBrush == SculptBrush.MASK, selectBrush)

      HorizontalDivider(color = BlenderBorder, modifier = Modifier.padding(horizontal = 6.dp))
      ToolActionItem(icon = Icons.Default.LayersClear, label = "Clear Mask", onClick = onClearMask, tint = BlenderCyan, testTag = "sculpt_clear_mask")
      ToolActionItem(icon = Icons.Default.Flip, label = "Invert Mask", onClick = onInvertMask, tint = BlenderCyan, testTag = "sculpt_invert_mask")
      ToolActionItem(icon = Icons.Default.GridOn, label = "Voxel Remesh", onClick = onVoxelRemesh, tint = BlenderGreen, testTag = "sculpt_remesh")
      ToolActionItem(icon = Icons.Default.AutoAwesomeMotion, label = "Multiresolution", onClick = onMultires, tint = BlenderOrangeLight, testTag = "sculpt_multires")
    } else {
      ToolItem(
        icon = Icons.Default.AdsClick,
        label = "Select",
        isSelected = (gizmoMode == GizmoMode.SELECT && !isKnifeToolActive),
        onClick = { onSelectGizmoMode(GizmoMode.SELECT) },
        testTag = "tool_select"
      )
      ToolItem(
        icon = Icons.Default.OpenWith,
        label = "Move",
        isSelected = (gizmoMode == GizmoMode.TRANSLATE && !isKnifeToolActive),
        onClick = { onSelectGizmoMode(GizmoMode.TRANSLATE) },
        testTag = "tool_move"
      )
      ToolItem(
        icon = Icons.Default.Sync,
        label = "Rotate",
        isSelected = (gizmoMode == GizmoMode.ROTATE && !isKnifeToolActive),
        onClick = { onSelectGizmoMode(GizmoMode.ROTATE) },
        testTag = "tool_rotate"
      )
      ToolItem(
        icon = Icons.Default.AspectRatio,
        label = "Scale",
        isSelected = (gizmoMode == GizmoMode.SCALE && !isKnifeToolActive),
        onClick = { onSelectGizmoMode(GizmoMode.SCALE) },
        testTag = "tool_scale"
      )

      if (objectMode == ObjectMode.OBJECT) {
        HorizontalDivider(color = BlenderBorder, modifier = Modifier.padding(horizontal = 6.dp))
        ToolActionItem(icon = Icons.Default.ContentCopy, label = "Duplicate Object", onClick = onDuplicateObject, tint = BlenderCyan, testTag = "tool_duplicate")
        ToolActionItem(icon = Icons.AutoMirrored.Filled.CallMerge, label = "Join Meshes", onClick = onJoinObject, tint = BlenderGreen, testTag = "tool_join")
        Box {
          ToolActionItem(icon = Icons.Default.Difference, label = "Boolean CSG", onClick = { showBooleanMenu = true }, tint = BlenderOrangeLight, testTag = "tool_boolean")
          DropdownMenu(expanded = showBooleanMenu, onDismissRequest = { showBooleanMenu = false }, modifier = Modifier.background(BlenderPanelSurface)) {
            BooleanOp.entries.forEach { op ->
              DropdownMenuItem(
                text = { Text("Boolean ${op.label}", color = TextPrimary, fontSize = 12.sp) },
                onClick = { showBooleanMenu = false; onBoolean(op) }
              )
            }
          }
        }
        ToolActionItem(icon = Icons.Default.Healing, label = "Repair Mesh", onClick = onRepairMesh, tint = BlenderGreen, testTag = "tool_obj_repair")
      }

      if (objectMode == ObjectMode.EDIT) {
        HorizontalDivider(color = BlenderBorder, modifier = Modifier.padding(horizontal = 6.dp))
        ToolItem(
          icon = Icons.Default.Grain,
          label = "Proportional Edit",
          isSelected = proportionalEnabled,
          onClick = onToggleProportional,
          selectedColor = BlenderBlue,
          testTag = "tool_proportional"
        )
        ToolItem(
          icon = Icons.Default.ContentCut,
          label = "Knife Tool",
          isSelected = isKnifeToolActive,
          onClick = onToggleKnife,
          selectedColor = BlenderCyan,
          testTag = "tool_knife"
        )
        ToolActionItem(icon = Icons.Default.SelectAll, label = "Select All", onClick = onSelectAll, testTag = "tool_select_all")
        ToolActionItem(icon = Icons.Default.Deselect, label = "Clear Selection", onClick = onClearSelection, testTag = "tool_deselect")
        ToolActionItem(icon = Icons.Default.Publish, label = "Extrude", onClick = onExtrude, testTag = "tool_extrude")
        ToolActionItem(icon = Icons.Default.FilterFrames, label = "Inset", onClick = onInset, testTag = "tool_inset")
        ToolActionItem(icon = Icons.Default.CropRotate, label = "Bevel", onClick = onBevel, testTag = "tool_bevel")
        ToolActionItem(icon = Icons.Default.LinearScale, label = "Loop Cut", onClick = onLoopCut, tint = BlenderCyan, testTag = "tool_loop_cut")
        ToolActionItem(icon = Icons.Default.Carpenter, label = "Bisect Plane", onClick = onBisect, tint = BlenderOrangeLight, testTag = "tool_bisect")
        ToolActionItem(icon = Icons.Default.Link, label = "Bridge Edge Loops", onClick = onBridge, tint = BlenderYellow, testTag = "tool_bridge")
        ToolActionItem(icon = Icons.Default.Grid4x4, label = "Subdivide", onClick = onSubdivide, testTag = "tool_subdivide")
        ToolActionItem(icon = Icons.Default.GridOn, label = "Quad Retopology", onClick = onRetopo, tint = BlenderGreen, testTag = "tool_retopo")
        Box {
          ToolActionItem(icon = Icons.Default.Map, label = "UV Unwrap", onClick = { showUvMenu = true }, tint = BlenderCyan, testTag = "tool_uv_unwrap")
          DropdownMenu(expanded = showUvMenu, onDismissRequest = { showUvMenu = false }, modifier = Modifier.background(BlenderPanelSurface)) {
            UvUnwrapMethod.entries.forEach { method ->
              DropdownMenuItem(
                text = { Text("UV: ${method.label}", color = TextPrimary, fontSize = 12.sp) },
                onClick = { showUvMenu = false; onUvUnwrap(method) }
              )
            }
          }
        }
        ToolActionItem(icon = Icons.AutoMirrored.Filled.CallSplit, label = "Separate Selected Faces", onClick = onSeparateFaces, tint = BlenderYellow, testTag = "tool_separate")
        ToolActionItem(icon = Icons.Default.Healing, label = "Repair Mesh", onClick = onRepairMesh, tint = BlenderGreen, testTag = "tool_repair")
        ToolActionItem(icon = Icons.AutoMirrored.Filled.CallMerge, label = "Merge Vertices", onClick = onMerge, testTag = "tool_merge")
        ToolActionItem(icon = Icons.Default.Delete, label = "Delete Geometry", onClick = onDelete, tint = BlenderRed, testTag = "tool_delete")
      }
    }
  }
}

@Composable
private fun ToolItem(
  icon: ImageVector,
  label: String,
  isSelected: Boolean,
  onClick: () -> Unit,
  selectedColor: Color = BlenderOrange,
  testTag: String
) {
  Box(
    modifier = Modifier
      .size(40.dp)
      .clip(RoundedCornerShape(6.dp))
      .background(if (isSelected) selectedColor else Color.Transparent)
      .clickable { onClick() }
      .testTag(testTag),
    contentAlignment = Alignment.Center
  ) {
    Icon(
      icon,
      contentDescription = label,
      tint = if (isSelected) Color.White else TextPrimary,
      modifier = Modifier.size(20.dp)
    )
  }
}

@Composable
private fun ToolActionItem(
  icon: ImageVector,
  label: String,
  onClick: () -> Unit,
  tint: Color = TextPrimary,
  testTag: String
) {
  Box(
    modifier = Modifier
      .size(40.dp)
      .clip(RoundedCornerShape(6.dp))
      .clickable { onClick() }
      .testTag(testTag),
    contentAlignment = Alignment.Center
  ) {
    Icon(
      icon,
      contentDescription = label,
      tint = tint,
      modifier = Modifier.size(19.dp)
    )
  }
}

@Composable
private fun SculptBrushItem(
  brush: SculptBrush,
  name: String,
  icon: ImageVector,
  isSelected: Boolean,
  onSelect: (SculptBrush) -> Unit
) {
  Box(
    modifier = Modifier
      .size(40.dp)
      .clip(RoundedCornerShape(6.dp))
      .background(if (isSelected) BlenderOrange else Color.Transparent)
      .clickable { onSelect(brush) },
    contentAlignment = Alignment.Center
  ) {
    Icon(
      icon,
      contentDescription = name,
      tint = if (isSelected) Color.White else TextPrimary,
      modifier = Modifier.size(19.dp)
    )
  }
}
