package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.automirrored.filled.ViewSidebar
import androidx.compose.material.icons.automirrored.outlined.ViewSidebar
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model3d.ObjectMode
import com.example.model3d.SelectionMode
import com.example.model3d.ShadingMode
import com.example.ui.theme.*

enum class WorkspaceTab(val title: String) {
  LAYOUT("Layout"),
  MODELING("Modeling"),
  SCULPTING("Sculpting"),
  SHADING("Shading"),
  ANIMATION("Animation"),
  RIGGING("Rigging"),
  PHYSICS("Physics"),
  RENDER("Render")
}

@Composable
fun TopHeaderBar(
  currentWorkspace: WorkspaceTab,
  onSelectWorkspace: (WorkspaceTab) -> Unit,
  currentMode: ObjectMode,
  onSelectMode: (ObjectMode) -> Unit,
  selectionMode: SelectionMode,
  onSelectSelectionMode: (SelectionMode) -> Unit,
  shadingMode: ShadingMode,
  onSelectShadingMode: (ShadingMode) -> Unit,
  onFileMenuAction: (String) -> Unit,
  onAddPrimitive: (String) -> Unit,
  onOpenAssetStore: () -> Unit = {},
  onOpenCharacterStudio: () -> Unit = {},
  onOpenPlugins: () -> Unit = {},
  onOpenAiHub: () -> Unit = {},
  onUndo: () -> Unit,
  onRedo: () -> Unit,
  canUndo: Boolean,
  canRedo: Boolean,
  onToggleProperties: () -> Unit,
  isPropertiesOpen: Boolean,
  modifier: Modifier = Modifier
) {
  var showFileMenu by remember { mutableStateOf(false) }
  var showAddMenu by remember { mutableStateOf(false) }
  var showModeMenu by remember { mutableStateOf(false) }
  var showEcoMenu by remember { mutableStateOf(false) }

  Column(
    modifier = modifier
      .fillMaxWidth()
      .background(BlenderHeader)
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .height(48.dp)
        .padding(horizontal = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween
    ) {
      Row(
        modifier = Modifier
          .weight(1f)
          .horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
      ) {
        Row(
          modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(BlenderOrange)
            .padding(horizontal = 8.dp, vertical = 4.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Icon(Icons.Default.Widgets, contentDescription = "Logo", tint = Color.White, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text("IN3D", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black)
        }

        // File Menu
        Box {
          TextButton(
            onClick = { showFileMenu = true },
            modifier = Modifier.testTag("menu_file"),
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
          ) {
            Text("File", color = TextPrimary, fontSize = 12.sp)
          }
          DropdownMenu(
            expanded = showFileMenu,
            onDismissRequest = { showFileMenu = false },
            modifier = Modifier.background(BlenderPanelSurface)
          ) {
            DropdownMenuItem(
              text = { Text("New Scene", color = TextPrimary, fontSize = 13.sp) },
              onClick = { showFileMenu = false; onFileMenuAction("new") },
              leadingIcon = { Icon(Icons.Default.Add, null, tint = BlenderOrange, modifier = Modifier.size(18.dp)) }
            )
            DropdownMenuItem(
              text = { Text("Save Project", color = TextPrimary, fontSize = 13.sp) },
              onClick = { showFileMenu = false; onFileMenuAction("save") },
              leadingIcon = { Icon(Icons.Default.Save, null, tint = BlenderOrange, modifier = Modifier.size(18.dp)) }
            )
            DropdownMenuItem(
              text = { Text("Save Project As...", color = TextPrimary, fontSize = 13.sp) },
              onClick = { showFileMenu = false; onFileMenuAction("save_as") },
              leadingIcon = { Icon(Icons.Default.SaveAs, null, tint = BlenderOrangeLight, modifier = Modifier.size(18.dp)) }
            )
            DropdownMenuItem(
              text = { Text("Open / Load Project", color = TextPrimary, fontSize = 13.sp) },
              onClick = { showFileMenu = false; onFileMenuAction("load") },
              leadingIcon = { Icon(Icons.Default.FolderOpen, null, tint = BlenderYellow, modifier = Modifier.size(18.dp)) }
            )
            HorizontalDivider(color = BlenderBorder)
            DropdownMenuItem(
              text = { Text("Import (.OBJ/.STL/.GLB/.glTF/.PLY/.SVG)", color = TextPrimary, fontSize = 12.sp) },
              onClick = { showFileMenu = false; onFileMenuAction("import_model") },
              leadingIcon = { Icon(Icons.Default.FileUpload, null, tint = BlenderGreen, modifier = Modifier.size(18.dp)) }
            )
            DropdownMenuItem(
              text = { Text("Export Binary glTF (.GLB)", color = TextPrimary, fontSize = 12.sp) },
              onClick = { showFileMenu = false; onFileMenuAction("export_glb") },
              leadingIcon = { Icon(Icons.Default.FileDownload, null, tint = BlenderOrange, modifier = Modifier.size(18.dp)) }
            )
            DropdownMenuItem(
              text = { Text("Export glTF 2.0 (.glTF)", color = TextPrimary, fontSize = 12.sp) },
              onClick = { showFileMenu = false; onFileMenuAction("export_gltf") },
              leadingIcon = { Icon(Icons.Default.FileDownload, null, tint = BlenderGreen, modifier = Modifier.size(18.dp)) }
            )
            DropdownMenuItem(
              text = { Text("Export Polygon (.PLY)", color = TextPrimary, fontSize = 12.sp) },
              onClick = { showFileMenu = false; onFileMenuAction("export_ply") },
              leadingIcon = { Icon(Icons.Default.FileDownload, null, tint = BlenderYellow, modifier = Modifier.size(18.dp)) }
            )
            DropdownMenuItem(
              text = { Text("Export Wavefront (.OBJ)", color = TextPrimary, fontSize = 12.sp) },
              onClick = { showFileMenu = false; onFileMenuAction("export_obj") },
              leadingIcon = { Icon(Icons.Default.FileDownload, null, tint = BlenderBlue, modifier = Modifier.size(18.dp)) }
            )
            DropdownMenuItem(
              text = { Text("Export STL (.STL)", color = TextPrimary, fontSize = 12.sp) },
              onClick = { showFileMenu = false; onFileMenuAction("export_stl") },
              leadingIcon = { Icon(Icons.Default.FileDownload, null, tint = BlenderCyan, modifier = Modifier.size(18.dp)) }
            )
          }
        }

        // Add Menu
        Box {
          TextButton(
            onClick = { showAddMenu = true },
            modifier = Modifier.testTag("menu_add"),
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
          ) {
            Text("Add", color = TextPrimary, fontSize = 12.sp)
          }
          DropdownMenu(
            expanded = showAddMenu,
            onDismissRequest = { showAddMenu = false },
            modifier = Modifier.background(BlenderPanelSurface)
          ) {
            DropdownMenuItem(
              text = { Text("Character & Creature Studio...", color = BlenderCyan, fontSize = 13.sp, fontWeight = FontWeight.Bold) },
              onClick = { showAddMenu = false; onOpenCharacterStudio() },
              leadingIcon = { Icon(Icons.Default.AccessibilityNew, null, tint = BlenderCyan, modifier = Modifier.size(18.dp)) }
            )
            HorizontalDivider(color = BlenderBorder)
            DropdownMenuItem(
              text = { Text("Cube", color = TextPrimary, fontSize = 13.sp) },
              onClick = { showAddMenu = false; onAddPrimitive("cube") },
              leadingIcon = { Icon(Icons.Default.Square, null, tint = BlenderOrange, modifier = Modifier.size(18.dp)) }
            )
            DropdownMenuItem(
              text = { Text("UV Sphere", color = TextPrimary, fontSize = 13.sp) },
              onClick = { showAddMenu = false; onAddPrimitive("sphere") },
              leadingIcon = { Icon(Icons.Default.Circle, null, tint = BlenderOrange, modifier = Modifier.size(18.dp)) }
            )
            DropdownMenuItem(
              text = { Text("Cylinder", color = TextPrimary, fontSize = 13.sp) },
              onClick = { showAddMenu = false; onAddPrimitive("cylinder") },
              leadingIcon = { Icon(Icons.Default.ViewAgenda, null, tint = BlenderOrange, modifier = Modifier.size(18.dp)) }
            )
            DropdownMenuItem(
              text = { Text("Cone", color = TextPrimary, fontSize = 13.sp) },
              onClick = { showAddMenu = false; onAddPrimitive("cone") },
              leadingIcon = { Icon(Icons.Default.ChangeHistory, null, tint = BlenderOrange, modifier = Modifier.size(18.dp)) }
            )
            DropdownMenuItem(
              text = { Text("Torus", color = TextPrimary, fontSize = 13.sp) },
              onClick = { showAddMenu = false; onAddPrimitive("torus") },
              leadingIcon = { Icon(Icons.Default.DonutLarge, null, tint = BlenderOrange, modifier = Modifier.size(18.dp)) }
            )
            DropdownMenuItem(
              text = { Text("Suzanne (Monkey)", color = TextPrimary, fontSize = 13.sp) },
              onClick = { showAddMenu = false; onAddPrimitive("suzanne") },
              leadingIcon = { Icon(Icons.Default.Face, null, tint = BlenderOrangeLight, modifier = Modifier.size(18.dp)) }
            )
            DropdownMenuItem(
              text = { Text("Robot Character", color = TextPrimary, fontSize = 13.sp) },
              onClick = { showAddMenu = false; onAddPrimitive("robot") },
              leadingIcon = { Icon(Icons.Default.SmartToy, null, tint = BlenderCyan, modifier = Modifier.size(18.dp)) }
            )
            DropdownMenuItem(
              text = { Text("Plane", color = TextPrimary, fontSize = 13.sp) },
              onClick = { showAddMenu = false; onAddPrimitive("plane") },
              leadingIcon = { Icon(Icons.Default.CropLandscape, null, tint = BlenderOrange, modifier = Modifier.size(18.dp)) }
            )
            DropdownMenuItem(
              text = { Text("Cloth Banner (7x7 Physics)", color = TextPrimary, fontSize = 13.sp) },
              onClick = { showAddMenu = false; onAddPrimitive("cloth") },
              leadingIcon = { Icon(Icons.Default.Flag, null, tint = BlenderBlue, modifier = Modifier.size(18.dp)) }
            )
            HorizontalDivider(color = BlenderBorder)
            DropdownMenuItem(
              text = { Text("Point Light", color = TextPrimary, fontSize = 13.sp) },
              onClick = { showAddMenu = false; onAddPrimitive("light_point") },
              leadingIcon = { Icon(Icons.Default.Lightbulb, null, tint = BlenderYellow, modifier = Modifier.size(18.dp)) }
            )
            DropdownMenuItem(
              text = { Text("Humanoid Armature", color = TextPrimary, fontSize = 13.sp) },
              onClick = { showAddMenu = false; onAddPrimitive("armature") },
              leadingIcon = { Icon(Icons.Default.Accessibility, null, tint = BlenderBlue, modifier = Modifier.size(18.dp)) }
            )
          }
        }

        // Studio / Ecosystem Menu
        Box {
          TextButton(
            onClick = { showEcoMenu = true },
            modifier = Modifier.testTag("menu_studio"),
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
          ) {
            Text("Studio", color = BlenderCyan, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
          }
          DropdownMenu(
            expanded = showEcoMenu,
            onDismissRequest = { showEcoMenu = false },
            modifier = Modifier.background(BlenderPanelSurface)
          ) {
            DropdownMenuItem(
              text = { Text("1TB Asset Marketplace", color = TextPrimary, fontSize = 13.sp) },
              onClick = { showEcoMenu = false; onOpenAssetStore() },
              leadingIcon = { Icon(Icons.Default.CloudDownload, null, tint = BlenderOrange, modifier = Modifier.size(18.dp)) }
            )
            DropdownMenuItem(
              text = { Text("Character & Creature Studio", color = TextPrimary, fontSize = 13.sp) },
              onClick = { showEcoMenu = false; onOpenCharacterStudio() },
              leadingIcon = { Icon(Icons.Default.AccessibilityNew, null, tint = BlenderCyan, modifier = Modifier.size(18.dp)) }
            )
            DropdownMenuItem(
              text = { Text("AI Hub (3D / Photo / Mesh / Chat)", color = TextPrimary, fontSize = 13.sp) },
              onClick = { showEcoMenu = false; onOpenAiHub() },
              leadingIcon = { Icon(Icons.Default.AutoAwesome, null, tint = BlenderYellow, modifier = Modifier.size(18.dp)) }
            )
            DropdownMenuItem(
              text = { Text("Sandboxed Plugins & Macros", color = TextPrimary, fontSize = 13.sp) },
              onClick = { showEcoMenu = false; onOpenPlugins() },
              leadingIcon = { Icon(Icons.Default.Extension, null, tint = BlenderGreen, modifier = Modifier.size(18.dp)) }
            )
          }
        }

        // Mode Pill Selector
        Box {
          Row(
            modifier = Modifier
              .clip(RoundedCornerShape(4.dp))
              .background(BlenderCardBg)
              .clickable { showModeMenu = true }
              .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            val modeIcon = when (currentMode) {
              ObjectMode.OBJECT -> Icons.Default.Category
              ObjectMode.EDIT -> Icons.Default.Edit
              ObjectMode.SCULPT -> Icons.Default.Brush
              ObjectMode.POSE -> Icons.AutoMirrored.Filled.DirectionsWalk
            }
            Icon(modeIcon, null, tint = BlenderOrange, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(4.dp))
            Text(
              currentMode.name.lowercase().replaceFirstChar { it.uppercase() },
              color = TextPrimary,
              fontSize = 11.sp,
              fontWeight = FontWeight.SemiBold
            )
            Icon(Icons.Default.ArrowDropDown, null, tint = TextSecondary, modifier = Modifier.size(16.dp))
          }
          DropdownMenu(
            expanded = showModeMenu,
            onDismissRequest = { showModeMenu = false },
            modifier = Modifier.background(BlenderPanelSurface)
          ) {
            DropdownMenuItem(
              text = { Text("Object Mode", color = TextPrimary, fontSize = 12.sp) },
              onClick = { showModeMenu = false; onSelectMode(ObjectMode.OBJECT) },
              leadingIcon = { Icon(Icons.Default.Category, null, tint = BlenderOrange, modifier = Modifier.size(16.dp)) }
            )
            DropdownMenuItem(
              text = { Text("Edit Mode", color = TextPrimary, fontSize = 12.sp) },
              onClick = { showModeMenu = false; onSelectMode(ObjectMode.EDIT) },
              leadingIcon = { Icon(Icons.Default.Edit, null, tint = BlenderOrange, modifier = Modifier.size(16.dp)) }
            )
            DropdownMenuItem(
              text = { Text("Sculpt Mode", color = TextPrimary, fontSize = 12.sp) },
              onClick = { showModeMenu = false; onSelectMode(ObjectMode.SCULPT) },
              leadingIcon = { Icon(Icons.Default.Brush, null, tint = BlenderOrange, modifier = Modifier.size(16.dp)) }
            )
            DropdownMenuItem(
              text = { Text("Pose Mode", color = TextPrimary, fontSize = 12.sp) },
              onClick = { showModeMenu = false; onSelectMode(ObjectMode.POSE) },
              leadingIcon = { Icon(Icons.AutoMirrored.Filled.DirectionsWalk, null, tint = BlenderOrange, modifier = Modifier.size(16.dp)) }
            )
          }
        }

        if (currentMode == ObjectMode.EDIT) {
          Row(
            modifier = Modifier
              .clip(RoundedCornerShape(4.dp))
              .background(BlenderCardBg)
              .padding(2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
          ) {
            IconButton(
              onClick = { onSelectSelectionMode(SelectionMode.VERTEX) },
              modifier = Modifier.size(26.dp).testTag("sel_mode_vertex")
            ) {
              Icon(
                Icons.Default.Adjust,
                contentDescription = "Vertex Select",
                tint = if (selectionMode == SelectionMode.VERTEX) BlenderOrange else TextSecondary,
                modifier = Modifier.size(16.dp)
              )
            }
            IconButton(
              onClick = { onSelectSelectionMode(SelectionMode.EDGE) },
              modifier = Modifier.size(26.dp).testTag("sel_mode_edge")
            ) {
              Icon(
                Icons.Default.HorizontalRule,
                contentDescription = "Edge Select",
                tint = if (selectionMode == SelectionMode.EDGE) BlenderOrange else TextSecondary,
                modifier = Modifier.size(16.dp)
              )
            }
            IconButton(
              onClick = { onSelectSelectionMode(SelectionMode.FACE) },
              modifier = Modifier.size(26.dp).testTag("sel_mode_face")
            ) {
              Icon(
                Icons.Default.CropSquare,
                contentDescription = "Face Select",
                tint = if (selectionMode == SelectionMode.FACE) BlenderOrange else TextSecondary,
                modifier = Modifier.size(16.dp)
              )
            }
          }
        }
      }

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
      ) {
        IconButton(
          onClick = onUndo,
          enabled = canUndo,
          modifier = Modifier.size(32.dp).testTag("btn_undo")
        ) {
          Icon(Icons.AutoMirrored.Filled.Undo, "Undo", tint = if (canUndo) TextPrimary else TextMuted, modifier = Modifier.size(18.dp))
        }
        IconButton(
          onClick = onRedo,
          enabled = canRedo,
          modifier = Modifier.size(32.dp).testTag("btn_redo")
        ) {
          Icon(Icons.AutoMirrored.Filled.Redo, "Redo", tint = if (canRedo) TextPrimary else TextMuted, modifier = Modifier.size(18.dp))
        }

        Row(
          modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(BlenderCardBg)
            .padding(2.dp),
          horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
          IconButton(
            onClick = { onSelectShadingMode(ShadingMode.WIREFRAME) },
            modifier = Modifier.size(26.dp).testTag("shading_wireframe")
          ) {
            Icon(Icons.Outlined.GridOn, "Wireframe", tint = if (shadingMode == ShadingMode.WIREFRAME) BlenderOrange else TextSecondary, modifier = Modifier.size(15.dp))
          }
          IconButton(
            onClick = { onSelectShadingMode(ShadingMode.SOLID) },
            modifier = Modifier.size(26.dp).testTag("shading_solid")
          ) {
            Icon(Icons.Default.Circle, "Solid", tint = if (shadingMode == ShadingMode.SOLID) BlenderOrange else TextSecondary, modifier = Modifier.size(15.dp))
          }
          IconButton(
            onClick = { onSelectShadingMode(ShadingMode.MATERIAL_PREVIEW) },
            modifier = Modifier.size(26.dp).testTag("shading_material")
          ) {
            Icon(Icons.Default.Palette, "Material Preview", tint = if (shadingMode == ShadingMode.MATERIAL_PREVIEW) BlenderOrange else TextSecondary, modifier = Modifier.size(15.dp))
          }
          IconButton(
            onClick = { onSelectShadingMode(ShadingMode.RENDERED) },
            modifier = Modifier.size(26.dp).testTag("shading_rendered")
          ) {
            Icon(Icons.Default.AutoAwesome, "Rendered", tint = if (shadingMode == ShadingMode.RENDERED) BlenderOrange else TextSecondary, modifier = Modifier.size(15.dp))
          }
        }

        IconButton(
          onClick = onToggleProperties,
          modifier = Modifier.size(32.dp).testTag("btn_toggle_properties")
        ) {
          Icon(
            if (isPropertiesOpen) Icons.AutoMirrored.Filled.ViewSidebar else Icons.AutoMirrored.Outlined.ViewSidebar,
            "Properties",
            tint = if (isPropertiesOpen) BlenderOrange else TextSecondary,
            modifier = Modifier.size(18.dp)
          )
        }
      }
    }

    Row(
      modifier = Modifier
        .fillMaxWidth()
        .height(32.dp)
        .background(BlenderDarkBase)
        .horizontalScroll(rememberScrollState())
        .padding(horizontal = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
      for (tab in WorkspaceTab.entries) {
        val isSelected = (tab == currentWorkspace)
        Box(
          modifier = Modifier
            .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
            .background(if (isSelected) BlenderPanelBg else Color.Transparent)
            .clickable { onSelectWorkspace(tab) }
            .padding(horizontal = 12.dp, vertical = 6.dp),
          contentAlignment = Alignment.Center
        ) {
          Text(
            tab.title,
            color = if (isSelected) BlenderOrange else TextSecondary,
            fontSize = 11.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
          )
        }
      }
    }
  }
}
