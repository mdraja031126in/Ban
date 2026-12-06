package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.automirrored.filled.MenuBook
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
import androidx.compose.ui.graphics.vector.ImageVector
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
  MOTION("Motion & Paths"),
  RIGGING("Rigging"),
  PHYSICS("Physics"),
  VFX("VFX"),
  VIDEO("Video & Audio"),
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
  onOpenAssetLibrary: (AssetLibraryTab) -> Unit = {},
  onImportAsset: () -> Unit = {},
  onOpenCharacterStudio: () -> Unit = {},
  onOpenCharacterLibrary: () -> Unit = {},
  onOpenVehicleStudio: () -> Unit = {},
  onOpenDiagnostics: () -> Unit = {},
  onOpenAuth: () -> Unit = {},
  onOpenPlugins: () -> Unit = {},
  onOpenAiHub: () -> Unit = {},
  onUndo: () -> Unit,
  onRedo: () -> Unit,
  canUndo: Boolean,
  canRedo: Boolean,
  onToggleProperties: () -> Unit,
  isPropertiesOpen: Boolean,
  onBackToHome: () -> Unit = {},
  onOpen3dText: () -> Unit = {},
  onOpenVideoStudio: () -> Unit = {},
  onOpenPdfReader: () -> Unit = {},
  onOpenRiggingStudio: () -> Unit = {},
  onOpenMotionStudio: () -> Unit = {},
  onOpenPhysicsStudio: () -> Unit = {},
  onOpenDestructionStudio: () -> Unit = {},
  onToggleFullscreen: () -> Unit = {},
  onOpenShortcuts: () -> Unit = {},
  onCheckForUpdates: () -> Unit = {},
  onOpenCameras: () -> Unit = {},
  onOpenGeometryBrowser: () -> Unit = {},
  onOpenFurStudio: () -> Unit = {},
  onToggleCameraView: () -> Unit = {},
  onOpenSettings: () -> Unit = {},
  onOpenHistory: () -> Unit = {},
  onOpenFullVideoEditor: () -> Unit = {},
  onOpenTextStudio: () -> Unit = {},
  onOpenStickerStudio: () -> Unit = {},
  onOpenColorGrading: () -> Unit = {},
  onOpenEnvironmentStudio: () -> Unit = {},
  onOpenProjects: () -> Unit = {},
  liveVoiceStatus: com.example.ai.LiveVoiceStatus = com.example.ai.LiveVoiceStatus.IDLE,
  onToggleLiveVoice: () -> Unit = {},
  onOpenLiveVoicePanel: () -> Unit = {},
  onOpenSearch: () -> Unit = {},
  onOpenUserManual: () -> Unit = {},
  isCloudAuthenticated: Boolean = false,
  isCameraViewActive: Boolean = false,
  isFullscreen: Boolean = false,
  modifier: Modifier = Modifier
) {
  val palette = LocalStudioPalette.current
  var showFileMenu by remember { mutableStateOf(false) }
  var showAddMenu by remember { mutableStateOf(false) }
  var showModeMenu by remember { mutableStateOf(false) }
  var showEcoMenu by remember { mutableStateOf(false) }

  BoxWithConstraints(
    modifier = modifier
      .fillMaxWidth()
      .background(palette.header)
  ) {
    val isCompactWidth = maxWidth < 660.dp

    val menuCluster: @Composable (Modifier) -> Unit = { clusterMod ->
      Row(
        modifier = clusterMod.horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        Surface(
          shape = RoundedCornerShape(6.dp),
          color = palette.accent,
          border = BorderStroke(1.dp, palette.accentLight),
          modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .clickable { onBackToHome() }
            .testTag("btn_home_in3d")
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Icon(Icons.Default.Home, contentDescription = "Home", tint = palette.textOnAccent, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(4.dp))
            Text("IN3D", color = palette.textOnAccent, fontSize = 11.sp, fontWeight = FontWeight.Black)
          }
        }

        // Projects (Room DB) Quick Pill
        HeaderMenuPill(
          label = "Projects",
          icon = Icons.Default.CollectionsBookmark,
          accentColor = palette.accent,
          onClick = onOpenProjects,
          testTag = "btn_header_projects"
        )

        // File Menu
        Box {
          HeaderMenuPill(
            label = "File",
            icon = Icons.Default.FolderOpen,
            accentColor = palette.textPrimary,
            onClick = { showFileMenu = true },
            testTag = "menu_file"
          )
          DropdownMenu(
            expanded = showFileMenu,
            onDismissRequest = { showFileMenu = false },
            modifier = Modifier.background(palette.panelSurface)
          ) {
            DropdownMenuItem(
              text = { Text("New Scene", color = palette.textPrimary, fontSize = 13.sp) },
              onClick = { showFileMenu = false; onFileMenuAction("new") },
              leadingIcon = { Icon(Icons.Default.Add, null, tint = palette.accent, modifier = Modifier.size(18.dp)) }
            )
            DropdownMenuItem(
              text = { Text("Save Project", color = palette.textPrimary, fontSize = 13.sp) },
              onClick = { showFileMenu = false; onFileMenuAction("save") },
              leadingIcon = { Icon(Icons.Default.Save, null, tint = palette.accent, modifier = Modifier.size(18.dp)) }
            )
            DropdownMenuItem(
              text = { Text("Save Project As...", color = palette.textPrimary, fontSize = 13.sp) },
              onClick = { showFileMenu = false; onFileMenuAction("save_as") },
              leadingIcon = { Icon(Icons.Default.SaveAs, null, tint = palette.accentLight, modifier = Modifier.size(18.dp)) }
            )
            DropdownMenuItem(
              text = { Text("Open / Load Project", color = palette.textPrimary, fontSize = 13.sp) },
              onClick = { showFileMenu = false; onFileMenuAction("load") },
              leadingIcon = { Icon(Icons.Default.FolderOpen, null, tint = palette.warning, modifier = Modifier.size(18.dp)) }
            )
            DropdownMenuItem(
              text = { Text("Open PDF Blueprint / Manual...", color = palette.warning, fontSize = 13.sp) },
              onClick = { showFileMenu = false; onOpenPdfReader() },
              leadingIcon = { Icon(Icons.AutoMirrored.Filled.MenuBook, null, tint = palette.warning, modifier = Modifier.size(18.dp)) }
            )
            HorizontalDivider(color = palette.border)
            DropdownMenuItem(
              text = { Text("Import (.OBJ/.STL/.GLB/.glTF/.PLY/.SVG)", color = palette.textPrimary, fontSize = 12.sp) },
              onClick = { showFileMenu = false; onFileMenuAction("import_model") },
              leadingIcon = { Icon(Icons.Default.FileUpload, null, tint = palette.positive, modifier = Modifier.size(18.dp)) }
            )
            DropdownMenuItem(
              text = { Text("Export Binary glTF (.GLB)", color = palette.textPrimary, fontSize = 12.sp) },
              onClick = { showFileMenu = false; onFileMenuAction("export_glb") },
              leadingIcon = { Icon(Icons.Default.FileDownload, null, tint = palette.accent, modifier = Modifier.size(18.dp)) }
            )
            DropdownMenuItem(
              text = { Text("Export glTF 2.0 (.glTF)", color = palette.textPrimary, fontSize = 12.sp) },
              onClick = { showFileMenu = false; onFileMenuAction("export_gltf") },
              leadingIcon = { Icon(Icons.Default.FileDownload, null, tint = palette.positive, modifier = Modifier.size(18.dp)) }
            )
            DropdownMenuItem(
              text = { Text("Export Polygon (.PLY)", color = palette.textPrimary, fontSize = 12.sp) },
              onClick = { showFileMenu = false; onFileMenuAction("export_ply") },
              leadingIcon = { Icon(Icons.Default.FileDownload, null, tint = palette.warning, modifier = Modifier.size(18.dp)) }
            )
            DropdownMenuItem(
              text = { Text("Export Wavefront (.OBJ)", color = palette.textPrimary, fontSize = 12.sp) },
              onClick = { showFileMenu = false; onFileMenuAction("export_obj") },
              leadingIcon = { Icon(Icons.Default.FileDownload, null, tint = palette.secondaryAccent, modifier = Modifier.size(18.dp)) }
            )
            DropdownMenuItem(
              text = { Text("Export STL (.STL)", color = palette.textPrimary, fontSize = 12.sp) },
              onClick = { showFileMenu = false; onFileMenuAction("export_stl") },
              leadingIcon = { Icon(Icons.Default.FileDownload, null, tint = palette.secondaryAccent, modifier = Modifier.size(18.dp)) }
            )
            HorizontalDivider(color = palette.border)
            DropdownMenuItem(
              text = { Text("Settings (Graphics / Theme / Keys)...", color = palette.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold) },
              onClick = { showFileMenu = false; onOpenSettings() },
              leadingIcon = { Icon(Icons.Default.Settings, null, tint = palette.accent, modifier = Modifier.size(18.dp)) },
              modifier = Modifier.testTag("menu_item_settings")
            )
            DropdownMenuItem(
              text = { Text("Developer Diagnostics & Logs...", color = palette.secondaryAccent, fontSize = 12.sp) },
              onClick = { showFileMenu = false; onOpenDiagnostics() },
              leadingIcon = { Icon(Icons.Default.BugReport, null, tint = palette.secondaryAccent, modifier = Modifier.size(18.dp)) }
            )
            DropdownMenuItem(
              text = { Text("User Account / Sign In...", color = palette.accent, fontSize = 12.sp) },
              onClick = { showFileMenu = false; onOpenAuth() },
              leadingIcon = { Icon(Icons.Default.AccountCircle, null, tint = palette.accent, modifier = Modifier.size(18.dp)) }
            )
            DropdownMenuItem(
              text = { Text("Check for Updates...", color = palette.positive, fontSize = 12.sp, fontWeight = FontWeight.Bold) },
              onClick = { showFileMenu = false; onCheckForUpdates() },
              leadingIcon = { Icon(Icons.Default.SystemUpdate, null, tint = palette.positive, modifier = Modifier.size(18.dp)) }
            )
          }
        }

        // Add Menu
        Box {
          HeaderMenuPill(
            label = "Add",
            icon = Icons.Default.Add,
            accentColor = palette.textOnAccent,
            labelColor = palette.textOnAccent,
            containerColor = palette.accent,
            borderColor = palette.accentLight,
            onClick = { showAddMenu = true },
            testTag = "menu_add"
          )
          DropdownMenu(
            expanded = showAddMenu,
            onDismissRequest = { showAddMenu = false },
            modifier = Modifier.background(palette.panelSurface)
          ) {
            DropdownMenuItem(
              text = { Text("Human Character Library...", color = palette.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold) },
              onClick = { showAddMenu = false; onOpenAssetLibrary(AssetLibraryTab.HUMANS) },
              leadingIcon = { Icon(Icons.Default.AccessibilityNew, null, tint = palette.accent, modifier = Modifier.size(18.dp)) },
              modifier = Modifier.testTag("menu_add_human_library")
            )
            DropdownMenuItem(
              text = { Text("Clothing Library...", color = palette.secondaryAccent, fontSize = 13.sp, fontWeight = FontWeight.Bold) },
              onClick = { showAddMenu = false; onOpenAssetLibrary(AssetLibraryTab.CLOTHING) },
              leadingIcon = { Icon(Icons.Default.Checkroom, null, tint = palette.secondaryAccent, modifier = Modifier.size(18.dp)) },
              modifier = Modifier.testTag("menu_add_clothing_library")
            )
            DropdownMenuItem(
              text = { Text("Hair & Facial Library...", color = palette.warning, fontSize = 13.sp, fontWeight = FontWeight.Bold) },
              onClick = { showAddMenu = false; onOpenAssetLibrary(AssetLibraryTab.HAIR) },
              leadingIcon = { Icon(Icons.Default.FaceRetouchingNatural, null, tint = palette.warning, modifier = Modifier.size(18.dp)) },
              modifier = Modifier.testTag("menu_add_hair_library")
            )
            DropdownMenuItem(
              text = { Text("Realistic Object Library...", color = palette.positive, fontSize = 13.sp, fontWeight = FontWeight.Bold) },
              onClick = { showAddMenu = false; onOpenAssetLibrary(AssetLibraryTab.OBJECTS) },
              leadingIcon = { Icon(Icons.Default.ViewInAr, null, tint = palette.positive, modifier = Modifier.size(18.dp)) },
              modifier = Modifier.testTag("menu_add_object_library")
            )
            DropdownMenuItem(
              text = { Text("Geometry Primitives...", color = palette.accentLight, fontSize = 13.sp, fontWeight = FontWeight.Bold) },
              onClick = { showAddMenu = false; onOpenGeometryBrowser() },
              leadingIcon = { Icon(Icons.Default.Category, null, tint = palette.accent, modifier = Modifier.size(18.dp)) },
              modifier = Modifier.testTag("menu_add_geometry")
            )
            DropdownMenuItem(
              text = { Text("Import Custom Asset (.GLB/.glTF/.OBJ)...", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) },
              onClick = { showAddMenu = false; onImportAsset() },
              leadingIcon = { Icon(Icons.Default.FileUpload, null, tint = palette.secondaryAccent, modifier = Modifier.size(18.dp)) },
              modifier = Modifier.testTag("menu_add_import_asset")
            )
            DropdownMenuItem(
              text = { Text("3D Cameras & Cinematic Shots...", color = palette.secondaryAccent, fontSize = 13.sp, fontWeight = FontWeight.Bold) },
              onClick = { showAddMenu = false; onOpenCameras() },
              leadingIcon = { Icon(Icons.Default.Videocam, null, tint = palette.secondaryAccent, modifier = Modifier.size(18.dp)) },
              modifier = Modifier.testTag("menu_add_cameras")
            )
            DropdownMenuItem(
              text = { Text("3D Typography / Vector Text...", color = palette.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold) },
              onClick = { showAddMenu = false; onOpen3dText() },
              leadingIcon = { Icon(Icons.Default.Subtitles, null, tint = palette.accent, modifier = Modifier.size(18.dp)) },
              modifier = Modifier.testTag("menu_add_3d_text")
            )
            HorizontalDivider(color = palette.border)
            DropdownMenuItem(
              text = { Text("Cube", color = palette.textPrimary, fontSize = 13.sp) },
              onClick = { showAddMenu = false; onAddPrimitive("cube") },
              leadingIcon = { Icon(Icons.Default.Square, null, tint = palette.accent, modifier = Modifier.size(18.dp)) }
            )
            DropdownMenuItem(
              text = { Text("UV Sphere", color = palette.textPrimary, fontSize = 13.sp) },
              onClick = { showAddMenu = false; onAddPrimitive("sphere") },
              leadingIcon = { Icon(Icons.Default.Circle, null, tint = palette.accent, modifier = Modifier.size(18.dp)) }
            )
            DropdownMenuItem(
              text = { Text("Cylinder", color = palette.textPrimary, fontSize = 13.sp) },
              onClick = { showAddMenu = false; onAddPrimitive("cylinder") },
              leadingIcon = { Icon(Icons.Default.ViewAgenda, null, tint = palette.accent, modifier = Modifier.size(18.dp)) }
            )
            DropdownMenuItem(
              text = { Text("Cone", color = palette.textPrimary, fontSize = 13.sp) },
              onClick = { showAddMenu = false; onAddPrimitive("cone") },
              leadingIcon = { Icon(Icons.Default.ChangeHistory, null, tint = palette.accent, modifier = Modifier.size(18.dp)) }
            )
            DropdownMenuItem(
              text = { Text("Torus", color = palette.textPrimary, fontSize = 13.sp) },
              onClick = { showAddMenu = false; onAddPrimitive("torus") },
              leadingIcon = { Icon(Icons.Default.DonutLarge, null, tint = palette.accent, modifier = Modifier.size(18.dp)) }
            )
            DropdownMenuItem(
              text = { Text("Suzanne (Monkey)", color = palette.textPrimary, fontSize = 13.sp) },
              onClick = { showAddMenu = false; onAddPrimitive("suzanne") },
              leadingIcon = { Icon(Icons.Default.Face, null, tint = palette.accentLight, modifier = Modifier.size(18.dp)) }
            )
            DropdownMenuItem(
              text = { Text("Plane", color = palette.textPrimary, fontSize = 13.sp) },
              onClick = { showAddMenu = false; onAddPrimitive("plane") },
              leadingIcon = { Icon(Icons.Default.CropLandscape, null, tint = palette.accent, modifier = Modifier.size(18.dp)) }
            )
            DropdownMenuItem(
              text = { Text("Icosphere", color = palette.textPrimary, fontSize = 13.sp) },
              onClick = { showAddMenu = false; onAddPrimitive("icosphere") },
              leadingIcon = { Icon(Icons.Default.Hexagon, null, tint = palette.accent, modifier = Modifier.size(18.dp)) }
            )
            DropdownMenuItem(
              text = { Text("Capsule", color = palette.textPrimary, fontSize = 13.sp) },
              onClick = { showAddMenu = false; onAddPrimitive("capsule") },
              leadingIcon = { Icon(Icons.Default.Medication, null, tint = palette.accent, modifier = Modifier.size(18.dp)) }
            )
            DropdownMenuItem(
              text = { Text("Pyramid", color = palette.textPrimary, fontSize = 13.sp) },
              onClick = { showAddMenu = false; onAddPrimitive("pyramid") },
              leadingIcon = { Icon(Icons.Default.ChangeHistory, null, tint = palette.accent, modifier = Modifier.size(18.dp)) }
            )
            DropdownMenuItem(
              text = { Text("Rounded Cube", color = palette.textPrimary, fontSize = 13.sp) },
              onClick = { showAddMenu = false; onAddPrimitive("rounded_cube") },
              leadingIcon = { Icon(Icons.Default.RoundedCorner, null, tint = palette.accent, modifier = Modifier.size(18.dp)) }
            )
            DropdownMenuItem(
              text = { Text("Prism (Tri / Hex / Oct)", color = palette.textPrimary, fontSize = 13.sp) },
              onClick = { showAddMenu = false; onAddPrimitive("prism_hex") },
              leadingIcon = { Icon(Icons.Default.Pentagon, null, tint = palette.accent, modifier = Modifier.size(18.dp)) }
            )
            DropdownMenuItem(
              text = { Text("Mechanical Gear", color = palette.textPrimary, fontSize = 13.sp) },
              onClick = { showAddMenu = false; onAddPrimitive("gear") },
              leadingIcon = { Icon(Icons.Default.Settings, null, tint = palette.secondaryAccent, modifier = Modifier.size(18.dp)) }
            )
            DropdownMenuItem(
              text = { Text("Hollow Pipe", color = palette.textPrimary, fontSize = 13.sp) },
              onClick = { showAddMenu = false; onAddPrimitive("pipe") },
              leadingIcon = { Icon(Icons.Default.DonutSmall, null, tint = palette.secondaryAccent, modifier = Modifier.size(18.dp)) }
            )
            DropdownMenuItem(
              text = { Text("Diamond Crystal", color = palette.textPrimary, fontSize = 13.sp) },
              onClick = { showAddMenu = false; onAddPrimitive("diamond") },
              leadingIcon = { Icon(Icons.Default.Diamond, null, tint = palette.secondaryAccent, modifier = Modifier.size(18.dp)) }
            )
            DropdownMenuItem(
              text = { Text("3D Star", color = palette.textPrimary, fontSize = 13.sp) },
              onClick = { showAddMenu = false; onAddPrimitive("star") },
              leadingIcon = { Icon(Icons.Default.Star, null, tint = palette.warning, modifier = Modifier.size(18.dp)) }
            )
            DropdownMenuItem(
              text = { Text("Helix Spiral", color = palette.textPrimary, fontSize = 13.sp) },
              onClick = { showAddMenu = false; onAddPrimitive("spiral") },
              leadingIcon = { Icon(Icons.Default.AllInclusive, null, tint = palette.secondaryAccent, modifier = Modifier.size(18.dp)) }
            )
            DropdownMenuItem(
              text = { Text("Cloth Banner (7x7 Physics)", color = palette.textPrimary, fontSize = 13.sp) },
              onClick = { showAddMenu = false; onAddPrimitive("cloth") },
              leadingIcon = { Icon(Icons.Default.Flag, null, tint = palette.secondaryAccent, modifier = Modifier.size(18.dp)) }
            )
            HorizontalDivider(color = palette.border)
            DropdownMenuItem(
              text = { Text("Point Light", color = palette.textPrimary, fontSize = 13.sp) },
              onClick = { showAddMenu = false; onAddPrimitive("light_point") },
              leadingIcon = { Icon(Icons.Default.Lightbulb, null, tint = palette.warning, modifier = Modifier.size(18.dp)) }
            )
            DropdownMenuItem(
              text = { Text("Scene Camera", color = palette.textPrimary, fontSize = 13.sp) },
              onClick = { showAddMenu = false; onAddPrimitive("camera") },
              leadingIcon = { Icon(Icons.Default.Videocam, null, tint = palette.positive, modifier = Modifier.size(18.dp)) }
            )
            DropdownMenuItem(
              text = { Text("Humanoid Armature", color = palette.textPrimary, fontSize = 13.sp) },
              onClick = { showAddMenu = false; onAddPrimitive("armature") },
              leadingIcon = { Icon(Icons.Default.Accessibility, null, tint = palette.secondaryAccent, modifier = Modifier.size(18.dp)) }
            )
          }
        }

        // Studio / Ecosystem Menu
        Box {
          HeaderMenuPill(
            label = "Studio",
            icon = Icons.Default.AutoAwesome,
            accentColor = palette.accent,
            borderColor = palette.borderBright,
            onClick = { showEcoMenu = true },
            testTag = "menu_studio"
          )
          DropdownMenu(
            expanded = showEcoMenu,
            onDismissRequest = { showEcoMenu = false },
            modifier = Modifier.background(palette.panelSurface)
          ) {
            DropdownMenuItem(
              text = { Text("Vehicle & Aviation Studio", color = palette.warning, fontSize = 13.sp, fontWeight = FontWeight.Bold) },
              onClick = { showEcoMenu = false; onOpenVehicleStudio() },
              leadingIcon = { Icon(Icons.Default.DirectionsCar, null, tint = palette.warning, modifier = Modifier.size(18.dp)) },
              modifier = Modifier.testTag("menu_studio_vehicle")
            )
            DropdownMenuItem(
              text = { Text("Dynamic Strands & Fur Physics", color = palette.accentLight, fontSize = 13.sp) },
              onClick = { showEcoMenu = false; onOpenFurStudio() },
              leadingIcon = { Icon(Icons.Default.Waves, null, tint = palette.accentLight, modifier = Modifier.size(18.dp)) },
              modifier = Modifier.testTag("menu_studio_fur_physics")
            )
            DropdownMenuItem(
              text = { Text("AI Hub (3D / Photo / Mesh / Chat)", color = palette.textPrimary, fontSize = 13.sp) },
              onClick = { showEcoMenu = false; onOpenAiHub() },
              leadingIcon = { Icon(Icons.Default.AutoAwesome, null, tint = palette.warning, modifier = Modifier.size(18.dp)) }
            )
            DropdownMenuItem(
              text = { Text("Sandboxed Plugins & Macros", color = palette.textPrimary, fontSize = 13.sp) },
              onClick = { showEcoMenu = false; onOpenPlugins() },
              leadingIcon = { Icon(Icons.Default.Extension, null, tint = palette.positive, modifier = Modifier.size(18.dp)) }
            )
            DropdownMenuItem(
              text = { Text("3D Camera & Turntable Video Studio", color = palette.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold) },
              onClick = { showEcoMenu = false; onOpenVideoStudio() },
              leadingIcon = { Icon(Icons.Default.VideoCameraFront, null, tint = palette.accent, modifier = Modifier.size(18.dp)) }
            )
            DropdownMenuItem(
              text = { Text("Multi-Track Video Editor", color = palette.secondaryAccent, fontSize = 13.sp, fontWeight = FontWeight.Bold) },
              onClick = { showEcoMenu = false; onOpenFullVideoEditor() },
              leadingIcon = { Icon(Icons.Default.MovieCreation, null, tint = palette.secondaryAccent, modifier = Modifier.size(18.dp)) },
              modifier = Modifier.testTag("menu_studio_video_editor")
            )
            DropdownMenuItem(
              text = { Text("Text Studio (Animated & 3D)", color = palette.accentLight, fontSize = 13.sp, fontWeight = FontWeight.Bold) },
              onClick = { showEcoMenu = false; onOpenTextStudio() },
              leadingIcon = { Icon(Icons.Default.TextFields, null, tint = palette.accentLight, modifier = Modifier.size(18.dp)) },
              modifier = Modifier.testTag("menu_studio_text")
            )
            DropdownMenuItem(
              text = { Text("Sticker Studio (PNG / SVG / GIF)", color = palette.secondaryAccent, fontSize = 13.sp, fontWeight = FontWeight.Bold) },
              onClick = { showEcoMenu = false; onOpenStickerStudio() },
              leadingIcon = { Icon(Icons.Default.EmojiEmotions, null, tint = palette.secondaryAccent, modifier = Modifier.size(18.dp)) },
              modifier = Modifier.testTag("menu_studio_stickers")
            )
            DropdownMenuItem(
              text = { Text("Color Grading & 3D LUT Studio", color = palette.warning, fontSize = 13.sp, fontWeight = FontWeight.Bold) },
              onClick = { showEcoMenu = false; onOpenColorGrading() },
              leadingIcon = { Icon(Icons.Default.Tune, null, tint = palette.warning, modifier = Modifier.size(18.dp)) },
              modifier = Modifier.testTag("menu_studio_grading")
            )
            DropdownMenuItem(
              text = { Text("Day / Night Environment & Lights", color = palette.positive, fontSize = 13.sp, fontWeight = FontWeight.Bold) },
              onClick = { showEcoMenu = false; onOpenEnvironmentStudio() },
              leadingIcon = { Icon(Icons.Default.WbSunny, null, tint = palette.positive, modifier = Modifier.size(18.dp)) },
              modifier = Modifier.testTag("menu_studio_environment")
            )
            HorizontalDivider(color = palette.border)
            DropdownMenuItem(
              text = { Text("Rigging & Skin Weights Studio", color = palette.secondaryAccent, fontSize = 13.sp) },
              onClick = { showEcoMenu = false; onOpenRiggingStudio() },
              leadingIcon = { Icon(Icons.Default.Accessibility, null, tint = palette.secondaryAccent, modifier = Modifier.size(18.dp)) }
            )
            DropdownMenuItem(
              text = { Text("Character Motion & BVH Mocap", color = palette.positive, fontSize = 13.sp) },
              onClick = { showEcoMenu = false; onOpenMotionStudio() },
              leadingIcon = { Icon(Icons.AutoMirrored.Filled.DirectionsWalk, null, tint = palette.positive, modifier = Modifier.size(18.dp)) }
            )
            DropdownMenuItem(
              text = { Text("Physics Engine & Ragdoll Studio", color = palette.accent, fontSize = 13.sp) },
              onClick = { showEcoMenu = false; onOpenPhysicsStudio() },
              leadingIcon = { Icon(Icons.Default.Science, null, tint = palette.accent, modifier = Modifier.size(18.dp)) }
            )
            DropdownMenuItem(
              text = { Text("Object Destruction & Fracture", color = palette.danger, fontSize = 13.sp, fontWeight = FontWeight.Bold) },
              onClick = { showEcoMenu = false; onOpenDestructionStudio() },
              leadingIcon = { Icon(Icons.Default.BrokenImage, null, tint = palette.danger, modifier = Modifier.size(18.dp)) }
            )
            DropdownMenuItem(
              text = { Text("Keyboard & Mouse Shortcuts", color = palette.textPrimary, fontSize = 13.sp) },
              onClick = { showEcoMenu = false; onOpenShortcuts() },
              leadingIcon = { Icon(Icons.Default.Keyboard, null, tint = palette.secondaryAccent, modifier = Modifier.size(18.dp)) }
            )
            DropdownMenuItem(
              text = { Text("All Studio Settings...", color = palette.accentLight, fontSize = 13.sp, fontWeight = FontWeight.Bold) },
              onClick = { showEcoMenu = false; onOpenSettings() },
              leadingIcon = { Icon(Icons.Default.Settings, null, tint = palette.accent, modifier = Modifier.size(18.dp)) },
              modifier = Modifier.testTag("menu_studio_settings")
            )
          }
        }

        val isVoiceLive = liveVoiceStatus == com.example.ai.LiveVoiceStatus.CONNECTING ||
          liveVoiceStatus == com.example.ai.LiveVoiceStatus.LISTENING ||
          liveVoiceStatus == com.example.ai.LiveVoiceStatus.SPEAKING ||
          liveVoiceStatus == com.example.ai.LiveVoiceStatus.EXECUTING_TOOL
        HeaderMenuPill(
          label = if (isVoiceLive) "Stop Voice" else "Live Voice",
          icon = if (isVoiceLive) Icons.Default.Stop else Icons.Default.Mic,
          accentColor = if (isVoiceLive) palette.textOnAccent else palette.accent,
          labelColor = if (isVoiceLive) palette.textOnAccent else palette.textPrimary,
          containerColor = if (isVoiceLive) palette.danger else palette.buttonSurface,
          borderColor = if (isVoiceLive) palette.danger else palette.accent,
          onClick = onToggleLiveVoice,
          testTag = "btn_live_voice_toggle"
        )
        HeaderCompactIconButton(
          icon = Icons.Default.GraphicEq,
          contentDescription = "Live Voice Panel",
          selected = isVoiceLive,
          onClick = onOpenLiveVoicePanel,
          testTag = "btn_live_voice_panel"
        )

        // Mode Pill Selector
        Box {
          val modeIcon = when (currentMode) {
            ObjectMode.OBJECT -> Icons.Default.Category
            ObjectMode.EDIT -> Icons.Default.Edit
            ObjectMode.SCULPT -> Icons.Default.Brush
            ObjectMode.POSE -> Icons.AutoMirrored.Filled.DirectionsWalk
          }
          Surface(
            shape = RoundedCornerShape(6.dp),
            color = palette.cardBg,
            border = BorderStroke(1.dp, palette.border),
            modifier = Modifier
              .clip(RoundedCornerShape(6.dp))
              .clickable { showModeMenu = true }
              .testTag("menu_mode")
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              Icon(modeIcon, null, tint = palette.accent, modifier = Modifier.size(14.dp))
              Spacer(Modifier.width(4.dp))
              Text(
                currentMode.name.lowercase().replaceFirstChar { it.uppercase() },
                color = palette.textPrimary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
              )
              Icon(Icons.Default.ArrowDropDown, null, tint = palette.textPrimary, modifier = Modifier.size(15.dp))
            }
          }
          DropdownMenu(
            expanded = showModeMenu,
            onDismissRequest = { showModeMenu = false },
            modifier = Modifier.background(palette.panelSurface)
          ) {
            DropdownMenuItem(
              text = { Text("Object Mode", color = palette.textPrimary, fontSize = 12.sp) },
              onClick = { showModeMenu = false; onSelectMode(ObjectMode.OBJECT) },
              leadingIcon = { Icon(Icons.Default.Category, null, tint = palette.accent, modifier = Modifier.size(16.dp)) }
            )
            DropdownMenuItem(
              text = { Text("Edit Mode", color = palette.textPrimary, fontSize = 12.sp) },
              onClick = { showModeMenu = false; onSelectMode(ObjectMode.EDIT) },
              leadingIcon = { Icon(Icons.Default.Edit, null, tint = palette.accent, modifier = Modifier.size(16.dp)) }
            )
            DropdownMenuItem(
              text = { Text("Sculpt Mode", color = palette.textPrimary, fontSize = 12.sp) },
              onClick = { showModeMenu = false; onSelectMode(ObjectMode.SCULPT) },
              leadingIcon = { Icon(Icons.Default.Brush, null, tint = palette.accent, modifier = Modifier.size(16.dp)) }
            )
            DropdownMenuItem(
              text = { Text("Pose Mode", color = palette.textPrimary, fontSize = 12.sp) },
              onClick = { showModeMenu = false; onSelectMode(ObjectMode.POSE) },
              leadingIcon = { Icon(Icons.AutoMirrored.Filled.DirectionsWalk, null, tint = palette.accent, modifier = Modifier.size(16.dp)) }
            )
          }
        }

        if (currentMode == ObjectMode.EDIT) {
          Row(
            modifier = Modifier
              .clip(RoundedCornerShape(6.dp))
              .background(palette.cardBg)
              .border(1.dp, palette.border, RoundedCornerShape(6.dp))
              .padding(2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
          ) {
            HeaderCompactIconButton(
              icon = Icons.Default.Adjust,
              contentDescription = "Vertex Select",
              selected = selectionMode == SelectionMode.VERTEX,
              onClick = { onSelectSelectionMode(SelectionMode.VERTEX) },
              testTag = "sel_mode_vertex"
            )
            HeaderCompactIconButton(
              icon = Icons.Default.HorizontalRule,
              contentDescription = "Edge Select",
              selected = selectionMode == SelectionMode.EDGE,
              onClick = { onSelectSelectionMode(SelectionMode.EDGE) },
              testTag = "sel_mode_edge"
            )
            HeaderCompactIconButton(
              icon = Icons.Default.CropSquare,
              contentDescription = "Face Select",
              selected = selectionMode == SelectionMode.FACE,
              onClick = { onSelectSelectionMode(SelectionMode.FACE) },
              testTag = "sel_mode_face"
            )
          }
        }
      }
    }

    val utilityCluster: @Composable (Modifier) -> Unit = { utilMod ->
      Row(
        modifier = utilMod.horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
      ) {
        HeaderCompactIconButton(
          icon = Icons.AutoMirrored.Filled.Undo,
          contentDescription = "Undo",
          enabled = canUndo,
          selected = false,
          onClick = onUndo,
          testTag = "btn_undo"
        )
        HeaderCompactIconButton(
          icon = Icons.AutoMirrored.Filled.Redo,
          contentDescription = "Redo",
          enabled = canRedo,
          selected = false,
          onClick = onRedo,
          testTag = "btn_redo"
        )
        HeaderCompactIconButton(
          icon = Icons.Default.History,
          contentDescription = "Edit History & Checkpoints",
          selected = false,
          onClick = onOpenHistory,
          testTag = "btn_edit_history"
        )

        Row(
          modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(palette.cardBg)
            .border(1.dp, palette.border, RoundedCornerShape(6.dp))
            .padding(2.dp),
          horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
          HeaderCompactIconButton(
            icon = Icons.Outlined.GridOn,
            contentDescription = "Wireframe",
            selected = shadingMode == ShadingMode.WIREFRAME,
            onClick = { onSelectShadingMode(ShadingMode.WIREFRAME) },
            testTag = "shading_wireframe",
            drawOwnSurface = false
          )
          HeaderCompactIconButton(
            icon = Icons.Default.Circle,
            contentDescription = "Solid",
            selected = shadingMode == ShadingMode.SOLID,
            onClick = { onSelectShadingMode(ShadingMode.SOLID) },
            testTag = "shading_solid",
            drawOwnSurface = false
          )
          HeaderCompactIconButton(
            icon = Icons.Default.Palette,
            contentDescription = "Material Preview",
            selected = shadingMode == ShadingMode.MATERIAL_PREVIEW,
            onClick = { onSelectShadingMode(ShadingMode.MATERIAL_PREVIEW) },
            testTag = "shading_material",
            drawOwnSurface = false
          )
          HeaderCompactIconButton(
            icon = Icons.Default.AutoAwesome,
            contentDescription = "Rendered",
            selected = shadingMode == ShadingMode.RENDERED,
            onClick = { onSelectShadingMode(ShadingMode.RENDERED) },
            testTag = "shading_rendered",
            drawOwnSurface = false
          )
        }

        HeaderCompactIconButton(
          icon = Icons.Default.Search,
          contentDescription = "Search Tools & Settings",
          selected = false,
          onClick = onOpenSearch,
          testTag = "btn_universal_search"
        )
        HeaderCompactIconButton(
          icon = Icons.AutoMirrored.Filled.MenuBook,
          contentDescription = "User Manual",
          selected = false,
          onClick = onOpenUserManual,
          testTag = "btn_user_manual"
        )
        HeaderCompactIconButton(
          icon = Icons.Default.CloudSync,
          contentDescription = "Cloud Account",
          selected = isCloudAuthenticated,
          onClick = onOpenAuth,
          testTag = "btn_header_auth"
        )
        HeaderCompactIconButton(
          icon = Icons.Default.Videocam,
          contentDescription = "Toggle Camera View",
          selected = isCameraViewActive,
          onClick = onToggleCameraView,
          testTag = "btn_toggle_camera_view"
        )
        HeaderCompactIconButton(
          icon = if (isFullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
          contentDescription = "Fullscreen",
          selected = isFullscreen,
          onClick = onToggleFullscreen,
          testTag = "btn_toggle_fullscreen"
        )
        HeaderCompactIconButton(
          icon = if (isPropertiesOpen) Icons.AutoMirrored.Filled.ViewSidebar else Icons.AutoMirrored.Outlined.ViewSidebar,
          contentDescription = "Properties",
          selected = isPropertiesOpen,
          onClick = onToggleProperties,
          testTag = "btn_toggle_properties"
        )
      }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
      if (isCompactWidth) {
        // Two compact rows on portrait phones so every menu and icon is visible without crushing
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 5.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          menuCluster(Modifier.fillMaxWidth())
        }
        HorizontalDivider(color = palette.border.copy(alpha = 0.6f))
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          utilityCluster(Modifier.fillMaxWidth())
        }
      } else {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .padding(horizontal = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          menuCluster(Modifier.weight(1f))
          utilityCluster(Modifier.wrapContentWidth())
        }
      }

      Row(
        modifier = Modifier
          .fillMaxWidth()
          .height(34.dp)
          .background(palette.darkBase)
          .horizontalScroll(rememberScrollState())
          .padding(horizontal = 6.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
      ) {
        for (tab in WorkspaceTab.entries) {
          val isSelected = (tab == currentWorkspace)
          Surface(
            shape = RoundedCornerShape(6.dp),
            color = if (isSelected) palette.accent else palette.cardBg,
            border = BorderStroke(1.dp, if (isSelected) palette.accentLight else palette.border),
            modifier = Modifier
              .clip(RoundedCornerShape(6.dp))
              .clickable { onSelectWorkspace(tab) }
              .testTag("workspace_tab_${tab.name.lowercase()}")
          ) {
            Box(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
              contentAlignment = Alignment.Center
            ) {
              Text(
                tab.title,
                color = if (isSelected) palette.textOnAccent else palette.textPrimary,
                fontSize = 11.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun HeaderMenuPill(
  label: String,
  icon: ImageVector,
  accentColor: Color,
  onClick: () -> Unit,
  testTag: String,
  containerColor: Color? = null,
  borderColor: Color? = null,
  labelColor: Color? = null
) {
  val palette = LocalStudioPalette.current
  val resolvedBg = containerColor ?: palette.buttonSurface
  val resolvedBorder = borderColor ?: palette.borderBright
  val resolvedLabel = labelColor ?: palette.textPrimary
  Surface(
    shape = RoundedCornerShape(6.dp),
    color = resolvedBg,
    border = BorderStroke(1.2.dp, resolvedBorder),
    modifier = Modifier
      .clip(RoundedCornerShape(6.dp))
      .clickable(onClick = onClick)
      .testTag(testTag)
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
      Icon(icon, contentDescription = null, tint = accentColor, modifier = Modifier.size(15.dp))
      Text(label, color = resolvedLabel, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
  }
}

@Composable
private fun HeaderCompactIconButton(
  icon: ImageVector,
  contentDescription: String,
  selected: Boolean,
  onClick: () -> Unit,
  testTag: String,
  enabled: Boolean = true,
  drawOwnSurface: Boolean = true
) {
  val palette = LocalStudioPalette.current
  val bgColor = when {
    selected -> palette.accent
    enabled -> palette.buttonSurface
    else -> palette.panelSurface
  }
  val iconTint = when {
    selected -> palette.textOnAccent
    enabled -> palette.textPrimary
    else -> palette.textMuted
  }
  val border = when {
    selected -> BorderStroke(1.5.dp, palette.accentLight)
    enabled -> BorderStroke(1.dp, palette.borderBright)
    else -> BorderStroke(1.dp, palette.border)
  }
  Surface(
    shape = RoundedCornerShape(6.dp),
    color = bgColor,
    border = border,
    modifier = Modifier
      .size(34.dp)
      .clip(RoundedCornerShape(6.dp))
      .clickable(enabled = enabled, onClick = onClick)
      .testTag(testTag)
  ) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
      Icon(
        imageVector = icon,
        contentDescription = contentDescription,
        tint = iconTint,
        modifier = Modifier.size(18.dp)
      )
    }
  }
}

