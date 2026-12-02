package com.example.ui.components

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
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
import com.example.BuildConfig
import com.example.ai.*
import com.example.auth.AuthManager
import com.example.engine.*
import com.example.io.RecordingConfig
import com.example.io.StorageStats
import com.example.io.VideoResolution
import com.example.model3d.HdriPreset
import com.example.model3d.InputControlMode
import com.example.model3d.QualityMode
import com.example.ui.customization.ShortcutBinding
import com.example.ui.customization.UiCustomizationRepository
import com.example.ui.customization.UiCustomizationState
import com.example.ui.customization.UiElementConfig
import com.example.ui.theme.*
import com.example.viewmodel.StudioViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GraphicsSettingsSection(
  worldSettings: WorldSettings,
  viewModel: StudioViewModel
) {
  val palette = LocalStudioPalette.current
  SettingsSectionHeader("Viewport & Shader Quality", Icons.Default.HighQuality, palette.accent)

  Text("Quality Preset", color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
  FlowRow(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    ViewportQualityPreset.entries.forEach { preset ->
      SettingsChoiceChip(
        label = preset.label,
        selected = worldSettings.viewportQualityPreset == preset,
        onClick = { viewModel.applyViewportQualityPreset(preset) },
        testTag = "settings_quality_${preset.name.lowercase()}"
      )
    }
  }

  Text("Rendering Mode", color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
  FlowRow(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    QualityMode.entries.forEach { qm ->
      SettingsChoiceChip(
        label = qm.label,
        selected = worldSettings.qualityMode == qm,
        onClick = { viewModel.updateWorldSettings(worldSettings.copy(qualityMode = qm)) }
      )
    }
  }

  Text("Default UV Sphere Rings (${worldSettings.defaultSphereRings})", color = palette.textSecondary, fontSize = 11.sp)
  FlowRow(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    listOf(16, 24, 32, 48, 64).forEach { r ->
      SettingsChoiceChip(
        label = "$r",
        selected = worldSettings.defaultSphereRings == r,
        onClick = { viewModel.updateWorldSettings(worldSettings.copy(defaultSphereRings = r)) }
      )
    }
  }

  Text("Default Radial Segments (${worldSettings.defaultPrimitiveSegments})", color = palette.textSecondary, fontSize = 11.sp)
  FlowRow(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    listOf(16, 32, 64, 96, 128).forEach { segs ->
      SettingsChoiceChip(
        label = "$segs",
        selected = worldSettings.defaultPrimitiveSegments == segs,
        onClick = { viewModel.updateWorldSettings(worldSettings.copy(defaultPrimitiveSegments = segs)) }
      )
    }
  }

  Text("Anti-Aliasing Mode", color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
  FlowRow(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    AntiAliasingMode.entries.forEach { aa ->
      SettingsChoiceChip(
        label = aa.label,
        selected = worldSettings.antiAliasingMode == aa,
        onClick = {
          viewModel.updateWorldSettings(
            worldSettings.copy(
              antiAliasingMode = aa,
              antiAliasingEnabled = aa != AntiAliasingMode.OFF
            )
          )
        },
        testTag = "settings_aa_${aa.name.lowercase()}"
      )
    }
  }

  Text("Shadow Quality (${listOf("Off", "Low", "Medium", "High", "Ultra Soft").getOrElse(worldSettings.shadowQualityLevel) { "Med" }})", color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
  FlowRow(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    listOf("Off", "Low", "Medium", "High", "Ultra Soft").forEachIndexed { idx, lbl ->
      SettingsChoiceChip(
        label = lbl,
        selected = worldSettings.shadowQualityLevel == idx,
        onClick = {
          viewModel.updateWorldSettings(worldSettings.copy(shadowQualityLevel = idx, shadowsEnabled = idx > 0))
        }
      )
    }
  }

  Text("Texture Resolution (${listOf("256px", "512px", "1024px", "2048px").getOrElse(worldSettings.textureQualityLevel) { "1024px" }})", color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
  FlowRow(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    listOf("256px", "512px", "1024px", "2048px").forEachIndexed { idx, lbl ->
      SettingsChoiceChip(
        label = lbl,
        selected = worldSettings.textureQualityLevel == idx,
        onClick = { viewModel.updateWorldSettings(worldSettings.copy(textureQualityLevel = idx)) }
      )
    }
  }

  Text("Reflections (${listOf("Off", "Env", "Full Fresnel").getOrElse(worldSettings.reflectionQualityLevel) { "Full" }})", color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
  FlowRow(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    listOf("Off", "Env", "Full Fresnel").forEachIndexed { idx, lbl ->
      SettingsChoiceChip(
        label = lbl,
        selected = worldSettings.reflectionQualityLevel == idx,
        onClick = { viewModel.updateWorldSettings(worldSettings.copy(reflectionQualityLevel = idx)) }
      )
    }
  }

  Text("Ambient Occlusion (${listOf("Off", "Fast", "High").getOrElse(worldSettings.aoQualityLevel) { "High" }})", color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
  FlowRow(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    listOf("Off", "Fast", "High").forEachIndexed { idx, lbl ->
      SettingsChoiceChip(
        label = lbl,
        selected = worldSettings.aoQualityLevel == idx,
        onClick = { viewModel.updateWorldSettings(worldSettings.copy(aoQualityLevel = idx, aoEnabled = idx > 0)) }
      )
    }
  }

  Text("Render Resolution", color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
  FlowRow(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    RenderResolutionPreset.entries.forEach { res ->
      SettingsChoiceChip(
        label = res.label,
        selected = worldSettings.renderResolutionPreset == res,
        onClick = { viewModel.updateWorldSettings(worldSettings.copy(renderResolutionPreset = res)) }
      )
    }
  }

  Text("Geometry Detail (${listOf("Standard", "High", "Studio", "Ultra").getOrElse(worldSettings.geometryDetailLevel) { "Studio" }})", color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
  FlowRow(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    listOf("Standard", "High", "Studio", "Ultra").forEachIndexed { idx, lbl ->
      SettingsChoiceChip(
        label = lbl,
        selected = worldSettings.geometryDetailLevel == idx,
        onClick = { viewModel.updateWorldSettings(worldSettings.copy(geometryDetailLevel = idx)) }
      )
    }
  }

  Text("Default Subdivision Level (${worldSettings.defaultSubdivisionLevel})", color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
  FlowRow(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    (0..3).forEach { lvl ->
      SettingsChoiceChip(
        label = "Lvl $lvl",
        selected = worldSettings.defaultSubdivisionLevel == lvl,
        onClick = { viewModel.updateWorldSettings(worldSettings.copy(defaultSubdivisionLevel = lvl)) }
      )
    }
  }

  Text("Lighting Quality (${listOf("Fast", "Standard", "Full PBR", "Cinematic").getOrElse(worldSettings.lightingQualityLevel) { "Full PBR" }})", color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
  FlowRow(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    listOf("Fast", "Standard", "Full PBR", "Cinematic").forEachIndexed { idx, lbl ->
      SettingsChoiceChip(
        label = lbl,
        selected = worldSettings.lightingQualityLevel == idx,
        onClick = { viewModel.updateWorldSettings(worldSettings.copy(lightingQualityLevel = idx)) }
      )
    }
  }

  Text("Preview Quality (${listOf("Fast", "Balanced", "Per-Pixel High").getOrElse(worldSettings.previewQualityLevel) { "Per-Pixel High" }})", color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
  FlowRow(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    listOf("Fast", "Balanced", "Per-Pixel High").forEachIndexed { idx, lbl ->
      SettingsChoiceChip(
        label = lbl,
        selected = worldSettings.previewQualityLevel == idx,
        onClick = { viewModel.updateWorldSettings(worldSettings.copy(previewQualityLevel = idx)) }
      )
    }
  }

  Text("Final Render Quality", color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
  FlowRow(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    VfxQualityTier.entries.forEach { tier ->
      SettingsChoiceChip(
        label = tier.badge,
        selected = worldSettings.finalRenderQualityTier == tier,
        onClick = {
          viewModel.updateWorldSettings(
            worldSettings.copy(
              finalRenderQualityTier = tier,
              vfxQualityTier = tier,
              vfxRenderConfig = VfxRenderConfig.forTier(tier, worldSettings.lowMemoryMode)
            )
          )
        }
      )
    }
  }

  SettingsSwitchRow("Anti-Aliasing", worldSettings.antiAliasingEnabled) {
    viewModel.updateWorldSettings(
      worldSettings.copy(
        antiAliasingEnabled = it,
        antiAliasingMode = if (it) AntiAliasingMode.MSAA_2X else AntiAliasingMode.OFF
      )
    )
  }
  SettingsSwitchRow("Real-time Shadows", worldSettings.shadowsEnabled) {
    viewModel.updateWorldSettings(
      worldSettings.copy(shadowsEnabled = it, shadowQualityLevel = if (it) 2 else 0)
    )
  }
  SettingsSwitchRow("Ambient Occlusion (AO)", worldSettings.aoEnabled) {
    viewModel.updateWorldSettings(
      worldSettings.copy(aoEnabled = it, aoQualityLevel = if (it) 2 else 0)
    )
  }
  SettingsSwitchRow("Depth of Field", worldSettings.dofEnabled) {
    viewModel.updateWorldSettings(worldSettings.copy(dofEnabled = it))
  }
  SettingsSwitchRow("Motion Blur", worldSettings.motionBlurEnabled) {
    viewModel.updateWorldSettings(worldSettings.copy(motionBlurEnabled = it))
  }
  SettingsSwitchRow("Low Memory Mode", worldSettings.lowMemoryMode) {
    viewModel.updateWorldSettings(worldSettings.copy(lowMemoryMode = it))
  }

  Text("HDRI Environment", color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
  FlowRow(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    HdriPreset.entries.forEach { hdri ->
      SettingsChoiceChip(
        label = hdri.label,
        selected = worldSettings.hdriPreset == hdri,
        onClick = { viewModel.updateWorldSettings(worldSettings.copy(hdriPreset = hdri)) }
      )
    }
  }
}

@Composable
internal fun ViewportSettingsSection(
  worldSettings: WorldSettings,
  viewModel: StudioViewModel
) {
  val palette = LocalStudioPalette.current
  SettingsSectionHeader("Viewport Overlays & Infinite Grid", Icons.Default.Visibility, palette.secondaryAccent)

  val ov = worldSettings.overlays
  SettingsSwitchRow("Infinite Reference Grid", worldSettings.showGrid) {
    viewModel.updateWorldSettings(worldSettings.copy(showGrid = it))
  }
  SettingsSwitchRow("Ortho Vertical Plane Grid", worldSettings.gridShowOrtho) {
    viewModel.updateWorldSettings(worldSettings.copy(gridShowOrtho = it))
  }
  SettingsSwitchRow("World X / Y / Z Axes", worldSettings.gridShowAxes) {
    viewModel.updateWorldSettings(worldSettings.copy(gridShowAxes = it))
  }
  SettingsSwitchRow("Ground Plane Hint", worldSettings.showGroundPlane) {
    viewModel.updateWorldSettings(worldSettings.copy(showGroundPlane = it))
  }
  SettingsSwitchRow("Grid Snapping (Move Gizmo)", worldSettings.gridSnappingEnabled) {
    viewModel.updateWorldSettings(worldSettings.copy(gridSnappingEnabled = it))
  }

  Text("Grid Unit Size (${"%.1f".format(worldSettings.gridUnitSize)}m)", color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
  Row(
    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
    horizontalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    listOf(0.5f, 1.0f, 2.0f, 5.0f).forEach { unit ->
      SettingsChoiceChip(
        label = "${unit}m",
        selected = kotlin.math.abs(worldSettings.gridUnitSize - unit) < 0.05f,
        onClick = { viewModel.updateWorldSettings(worldSettings.copy(gridUnitSize = unit)) }
      )
    }
  }

  Text("Grid Subdivisions (${worldSettings.gridSubdivisions})", color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
  Row(
    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
    horizontalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    listOf(2, 4, 5, 10).forEach { sub ->
      SettingsChoiceChip(
        label = "${sub}x",
        selected = worldSettings.gridSubdivisions == sub,
        onClick = { viewModel.updateWorldSettings(worldSettings.copy(gridSubdivisions = sub)) }
      )
    }
  }

  Text("Grid Snap Step (${"%.2f".format(worldSettings.gridSnapStep)}m)", color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
  Row(
    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
    horizontalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    listOf(0.25f, 0.5f, 1.0f, 2.0f).forEach { step ->
      SettingsChoiceChip(
        label = "${step}m",
        selected = kotlin.math.abs(worldSettings.gridSnapStep - step) < 0.02f,
        onClick = { viewModel.updateWorldSettings(worldSettings.copy(gridSnapStep = step)) }
      )
    }
  }

  Text("Grid Opacity (${(worldSettings.gridOpacity * 100).toInt()}%)", color = palette.textSecondary, fontSize = 11.sp)
  Slider(
    value = worldSettings.gridOpacity,
    onValueChange = { viewModel.updateWorldSettings(worldSettings.copy(gridOpacity = it)) },
    valueRange = 0.15f..1.0f,
    colors = SliderDefaults.colors(thumbColor = palette.accent, activeTrackColor = palette.accent)
  )

  SettingsSwitchRow("Selection Outline", ov.showSelectionOutline) {
    viewModel.updateWorldSettings(worldSettings.copy(overlays = ov.copy(showSelectionOutline = it)))
  }
  SettingsSwitchRow("Transform Gizmo", ov.showTransformGizmo) {
    viewModel.updateWorldSettings(worldSettings.copy(overlays = ov.copy(showTransformGizmo = it)))
  }
  SettingsSwitchRow("Camera Guides & Objects", ov.showCameraGuides && ov.showCameraObjects) { enabled ->
    viewModel.updateWorldSettings(
      worldSettings.copy(overlays = ov.copy(showCameraGuides = enabled, showCameraObjects = enabled))
    )
  }
  SettingsSwitchRow("Armature & Bone Joints", ov.showArmature && ov.showBones && ov.showJointPoints) { enabled ->
    viewModel.updateWorldSettings(
      worldSettings.copy(overlays = ov.copy(showArmature = enabled, showBones = enabled, showJointPoints = enabled))
    )
  }
  SettingsSwitchRow("Particle Previews", worldSettings.showParticlePreviews) {
    viewModel.updateWorldSettings(worldSettings.copy(showParticlePreviews = it))
  }
  SettingsSwitchRow("Fullscreen Studio Viewport", worldSettings.fullscreenMode) {
    viewModel.updateWorldSettings(worldSettings.copy(fullscreenMode = it))
  }

  Text("Input Control Mode", color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
  Row(
    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
    horizontalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    InputControlMode.entries.forEach { mode ->
      SettingsChoiceChip(
        label = mode.label,
        selected = worldSettings.inputControlMode == mode,
        onClick = { viewModel.setInputControlMode(mode) }
      )
    }
  }

  Text("LOD Detail Bias (${"%.2f".format(worldSettings.lodBias)})", color = palette.textSecondary, fontSize = 11.sp)
  Slider(
    value = worldSettings.lodBias,
    onValueChange = { viewModel.updateWorldSettings(worldSettings.copy(lodBias = it)) },
    valueRange = -1.0f..1.0f,
    colors = SliderDefaults.colors(thumbColor = palette.accent, activeTrackColor = palette.accent)
  )
}

@Composable
internal fun InterfaceSettingsSection(
  context: Context,
  uiCustomization: UiCustomizationState,
  onUpdateElement: (UiElementConfig) -> Unit,
  onResetLayout: () -> Unit
) {
  val palette = LocalStudioPalette.current
  SettingsSectionHeader("Workspace Interface Layout", Icons.Default.DashboardCustomize, palette.accent)

  uiCustomization.elements.forEach { el ->
    Surface(
      color = palette.cardBg,
      shape = RoundedCornerShape(8.dp),
      border = BorderStroke(1.dp, palette.border),
      modifier = Modifier.fillMaxWidth()
    ) {
      Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(el.label, color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text("Dock: ${el.dockEdge.label} • Scale ${(el.scale * 100).toInt()}%", color = palette.textSecondary, fontSize = 10.sp)
          }
          Switch(
            checked = el.visible,
            onCheckedChange = { onUpdateElement(el.copy(visible = it)) },
            colors = SwitchDefaults.colors(checkedThumbColor = palette.textOnAccent, checkedTrackColor = palette.accent)
          )
        }
        Slider(
          value = el.scale,
          onValueChange = { onUpdateElement(el.copy(scale = it)) },
          valueRange = 0.7f..1.35f,
          colors = SliderDefaults.colors(thumbColor = palette.secondaryAccent, activeTrackColor = palette.secondaryAccent)
        )
      }
    }
  }

  OutlinedButton(
    onClick = onResetLayout,
    border = BorderStroke(1.dp, palette.accent),
    colors = ButtonDefaults.outlinedButtonColors(containerColor = palette.cardBg),
    modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("btn_reset_ui_layout")
  ) {
    Icon(Icons.Default.RestartAlt, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
    Spacer(Modifier.width(6.dp))
    Text("Reset Interface & Shortcuts", color = palette.textPrimary, fontWeight = FontWeight.Bold)
  }
}

@Composable
internal fun KeyboardSettingsSection(
  uiCustomization: UiCustomizationState,
  onUpdateShortcut: (ShortcutBinding) -> Unit,
  onResetShortcuts: () -> Unit
) {
  val palette = LocalStudioPalette.current
  SettingsSectionHeader("Keyboard & Shortcut Bindings", Icons.Default.Keyboard, palette.secondaryAccent)
  var query by remember { mutableStateOf("") }
  val keys = remember { UiCustomizationRepository.availableKeyLabels() }

  OutlinedTextField(
    value = query,
    onValueChange = { query = it },
    label = { Text("Filter shortcuts...") },
    singleLine = true,
    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = palette.textSecondary) },
    colors = OutlinedTextFieldDefaults.colors(
      focusedBorderColor = palette.accent,
      unfocusedBorderColor = palette.border,
      focusedTextColor = palette.textPrimary,
      unfocusedTextColor = palette.textPrimary
    ),
    modifier = Modifier.fillMaxWidth()
  )

  val filtered = remember(uiCustomization.shortcuts, query) {
    val q = query.trim()
    if (q.isEmpty()) uiCustomization.shortcuts
    else uiCustomization.shortcuts.filter {
      it.label.contains(q, ignoreCase = true) ||
        it.category.contains(q, ignoreCase = true) ||
        it.displayCombo.contains(q, ignoreCase = true)
    }
  }

  filtered.forEach { sc ->
    var expanded by remember(sc.actionId) { mutableStateOf(false) }
    Surface(
      color = palette.cardBg,
      shape = RoundedCornerShape(8.dp),
      border = BorderStroke(1.dp, palette.border),
      modifier = Modifier.fillMaxWidth()
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(sc.label, color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
          Text(sc.category, color = palette.textSecondary, fontSize = 10.sp)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          SmallToggleBadge("Ctrl", sc.ctrlRequired) {
            onUpdateShortcut(sc.copy(ctrlRequired = !sc.ctrlRequired))
          }
          SmallToggleBadge("Shift", sc.shiftRequired) {
            onUpdateShortcut(sc.copy(shiftRequired = !sc.shiftRequired))
          }
          Box {
            Surface(
              color = palette.panelSurface,
              shape = RoundedCornerShape(6.dp),
              border = BorderStroke(1.dp, palette.accent),
              modifier = Modifier.clickable { expanded = true }
            ) {
              Text(
                sc.keyLabel,
                color = palette.accentLight,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
              )
            }
            DropdownMenu(
              expanded = expanded,
              onDismissRequest = { expanded = false },
              modifier = Modifier.background(palette.panelSurface).heightIn(max = 260.dp)
            ) {
              keys.forEach { k ->
                DropdownMenuItem(
                  text = { Text(k, color = palette.textPrimary, fontSize = 12.sp) },
                  onClick = {
                    expanded = false
                    onUpdateShortcut(sc.copy(keyLabel = k))
                  }
                )
              }
            }
          }
        }
      }
    }
  }

  OutlinedButton(
    onClick = onResetShortcuts,
    border = BorderStroke(1.dp, palette.secondaryAccent),
    colors = ButtonDefaults.outlinedButtonColors(containerColor = palette.cardBg),
    modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize()
  ) {
    Text("Restore Default Keymap", color = palette.textPrimary, fontWeight = FontWeight.Bold)
  }
}

@Composable
internal fun ThemeSettingsSection(
  context: Context,
  currentTheme: AppThemeMode,
  onSelectTheme: (AppThemeMode) -> Unit
) {
  val palette = LocalStudioPalette.current
  SettingsSectionHeader("Application Theme & Contrast", Icons.Default.Palette, palette.accent)
  AppThemeMode.entries.forEach { mode ->
    val selected = mode == currentTheme
    Surface(
      color = if (selected) palette.accentDark.copy(alpha = 0.45f) else palette.cardBg,
      shape = RoundedCornerShape(10.dp),
      border = BorderStroke(1.5.dp, if (selected) palette.accent else palette.border),
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(10.dp))
        .clickable { onSelectTheme(mode) }
        .minimumInteractiveComponentSize()
        .testTag("theme_option_${mode.name.lowercase()}")
    ) {
      Row(
        modifier = Modifier.padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(mode.label, color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
          Text(
            when (mode) {
              AppThemeMode.BLENDER_DARK -> "Classic high-contrast dark studio workspace"
              AppThemeMode.MIDNIGHT_BLUE -> "Cool slate tones optimized for night sessions"
              AppThemeMode.STUDIO_LIGHT -> "Crisp light Material 3 palette for bright daylight"
              AppThemeMode.MONOCHROME -> "Pure black & white high-contrast workstation theme"
              AppThemeMode.MONOCHROME_WHITE -> "Crisp white & ink-black high-contrast workstation theme"
            },
            color = palette.textSecondary,
            fontSize = 11.sp
          )
        }
        RadioButton(
          selected = selected,
          onClick = { onSelectTheme(mode) },
          colors = RadioButtonDefaults.colors(selectedColor = palette.accent)
        )
      }
    }
  }
}

@Composable
internal fun StorageSettingsSection(
  worldSettings: WorldSettings,
  storageStats: StorageStats?,
  onToggleAutosave: (Boolean) -> Unit,
  onTrimCache: () -> Unit
) {
  val palette = LocalStudioPalette.current
  SettingsSectionHeader("Storage & Cache Management", Icons.Default.Storage, palette.positive)

  Surface(
    color = palette.cardBg,
    shape = RoundedCornerShape(10.dp),
    border = BorderStroke(1.dp, palette.border),
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      if (storageStats != null) {
        Text("Saved Projects: ${storageStats.projectCount}", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Text("Projects Size: ${"%.2f".format(storageStats.projectsUsedMb)} MB", color = palette.textSecondary, fontSize = 12.sp)
        Text("Asset Cache: ${"%.2f".format(storageStats.assetCacheUsedMb)} MB", color = palette.textSecondary, fontSize = 12.sp)
        Text(
          "Device Free: ${"%.1f".format(storageStats.deviceAvailableGb)} GB / ${"%.1f".format(storageStats.deviceTotalGb)} GB",
          color = palette.secondaryAccent,
          fontSize = 12.sp
        )
      } else {
        Text("Calculating local project storage...", color = palette.textSecondary, fontSize = 12.sp)
      }
    }
  }

  SettingsSwitchRow("Automatic Scene Recovery Autosave", worldSettings.autosaveEnabled) {
    onToggleAutosave(it)
  }

  Button(
    onClick = onTrimCache,
    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.textOnAccent),
    modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("btn_clear_cache")
  ) {
    Icon(Icons.Default.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
    Spacer(Modifier.width(6.dp))
    Text("Clear Texture & Undo Cache", fontWeight = FontWeight.Bold)
  }
}

@Composable
internal fun ExportSettingsSection(
  defaultFormat: String,
  recordingConfig: RecordingConfig,
  onSelectDefaultFormat: (String) -> Unit,
  onUpdateRecordingConfig: (RecordingConfig) -> Unit
) {
  val palette = LocalStudioPalette.current
  SettingsSectionHeader("Default 3D & Video Export", Icons.Default.FileDownload, palette.secondaryAccent)

  Text("Preferred 3D Export Format", color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
  Row(
    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
    horizontalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    listOf("GLB", "GLTF", "OBJ", "STL", "PLY").forEach { fmt ->
      SettingsChoiceChip(
        label = fmt,
        selected = defaultFormat.equals(fmt, ignoreCase = true),
        onClick = { onSelectDefaultFormat(fmt) },
        testTag = "export_fmt_${fmt.lowercase()}"
      )
    }
  }

  Text("Viewport Video Capture Resolution", color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
  Row(
    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
    horizontalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    listOf(VideoResolution.HD_720P, VideoResolution.FHD_1080P, VideoResolution.QHD_1440P).forEach { res ->
      SettingsChoiceChip(
        label = res.label,
        selected = recordingConfig.resolution == res,
        onClick = { onUpdateRecordingConfig(recordingConfig.copy(resolution = res)) }
      )
    }
  }

  Text("Video Frame Rate (${recordingConfig.fps} FPS)", color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
  Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    listOf(24, 30, 60).forEach { fps ->
      SettingsChoiceChip(
        label = "${fps}fps",
        selected = recordingConfig.fps == fps,
        onClick = { onUpdateRecordingConfig(recordingConfig.copy(fps = fps)) }
      )
    }
  }
}

@Composable
internal fun AccountSettingsSection(
  onOpenAuth: () -> Unit,
  onDismissAndOpenAuth: () -> Unit
) {
  val palette = LocalStudioPalette.current
  SettingsSectionHeader("Account & Cloud Sync", Icons.Default.AccountCircle, palette.accent)
  var user by remember { mutableStateOf(AuthManager.currentUser) }

  Surface(
    color = palette.cardBg,
    shape = RoundedCornerShape(10.dp),
    border = BorderStroke(1.dp, palette.border),
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      if (user != null) {
        Text(user?.displayName ?: "Signed In Creator", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Text(user?.email ?: "", color = palette.secondaryAccent, fontSize = 12.sp)
        OutlinedButton(
          onClick = {
            AuthManager.signOut()
            user = null
          },
          border = BorderStroke(1.dp, palette.danger),
          colors = ButtonDefaults.outlinedButtonColors(containerColor = palette.panelSurface),
          modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize()
        ) {
          Icon(Icons.Default.Logout, contentDescription = null, tint = palette.danger, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text("Sign Out", color = palette.danger, fontWeight = FontWeight.Bold)
        }
      } else {
        Text("Not signed in", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Text("Sign in with your Google Account to manage cloud identity and sync preferences.", color = palette.textSecondary, fontSize = 11.sp)
        Button(
          onClick = {
            onOpenAuth()
            onDismissAndOpenAuth()
          },
          colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.textOnAccent),
          modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("btn_settings_sign_in")
        ) {
          Icon(Icons.Default.Login, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text("Open Sign In / Account", fontWeight = FontWeight.Bold)
        }
      }
    }
  }
}

@Composable
internal fun AiSettingsSection(
  aiSettings: AiSettings,
  connectionResult: ApiConnectionTestResult?,
  isGenerating: Boolean,
  onSaveAiSettings: (AiSettings) -> Unit,
  onTestConnection: () -> Unit
) {
  val palette = LocalStudioPalette.current
  SettingsSectionHeader("AI Studio & Model Settings", Icons.Default.AutoAwesome, palette.warning)
  var provider by remember(aiSettings) { mutableStateOf(aiSettings.providerMode) }
  var tier by remember(aiSettings) { mutableStateOf(aiSettings.modelTier) }
  var proxyUrl by remember(aiSettings) { mutableStateOf(aiSettings.customProxyUrl) }

  Text("AI Provider", color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
  AiProviderMode.entries.forEach { mode ->
    SettingsChoiceChip(
      label = mode.label,
      selected = provider == mode,
      onClick = { provider = mode }
    )
  }

  Text("Model Tier", color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
  Row(
    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
    horizontalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    AiModelTier.entries.forEach { t ->
      SettingsChoiceChip(
        label = t.label,
        selected = tier == t,
        onClick = { tier = t }
      )
    }
  }

  if (provider == AiProviderMode.CUSTOM_BACKEND_PROXY) {
    OutlinedTextField(
      value = proxyUrl,
      onValueChange = { proxyUrl = it },
      label = { Text("Custom HTTPS Proxy URL") },
      singleLine = true,
      modifier = Modifier.fillMaxWidth()
    )
  }

  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Button(
      onClick = { onSaveAiSettings(aiSettings.copy(providerMode = provider, modelTier = tier, customProxyUrl = proxyUrl)) },
      colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.textOnAccent),
      modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
    ) {
      Text("Save AI Config", fontWeight = FontWeight.Bold)
    }
    OutlinedButton(
      onClick = onTestConnection,
      enabled = !isGenerating,
      border = BorderStroke(1.dp, palette.secondaryAccent),
      colors = ButtonDefaults.outlinedButtonColors(containerColor = palette.cardBg),
      modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
    ) {
      Text(if (isGenerating) "Testing..." else "Test Connection", color = palette.textPrimary, fontWeight = FontWeight.Bold)
    }
  }

  if (connectionResult != null) {
    Surface(
      color = (if (connectionResult.success) palette.positive else palette.danger).copy(alpha = 0.16f),
      shape = RoundedCornerShape(8.dp),
      border = BorderStroke(1.dp, if (connectionResult.success) palette.positive else palette.danger),
      modifier = Modifier.fillMaxWidth()
    ) {
      Text(
        "${connectionResult.providerLabel} (${connectionResult.modelId}): ${connectionResult.message}",
        color = palette.textPrimary,
        fontSize = 11.sp,
        modifier = Modifier.padding(10.dp)
      )
    }
  }
}

@Composable
internal fun AboutSettingsSection(
  onOpenDiagnostics: () -> Unit,
  onCheckForUpdates: () -> Unit
) {
  val palette = LocalStudioPalette.current
  SettingsSectionHeader("About IN3D ULTIMATE", Icons.Default.Info, palette.secondaryAccent)
  Surface(
    color = palette.cardBg,
    shape = RoundedCornerShape(10.dp),
    border = BorderStroke(1.dp, palette.border),
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
      Text("IN3D ULTIMATE", color = palette.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
      Text("Version ${BuildConfig.VERSION_NAME} (Code ${BuildConfig.VERSION_CODE})", color = palette.accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
      Text("App ID: ${BuildConfig.APPLICATION_ID}", color = palette.textSecondary, fontSize = 11.sp)
      Text("Engine: Software + PBR Smooth Shading Pipeline, Skeletal Rigging, Sculpting, Physics, VFX, OBJ/STL/PLY/GLTF/GLB I/O", color = palette.textSecondary, fontSize = 11.sp)
    }
  }

  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    OutlinedButton(
      onClick = onOpenDiagnostics,
      border = BorderStroke(1.dp, palette.secondaryAccent),
      colors = ButtonDefaults.outlinedButtonColors(containerColor = palette.cardBg),
      modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
    ) {
      Icon(Icons.Default.BugReport, contentDescription = null, tint = palette.secondaryAccent, modifier = Modifier.size(16.dp))
      Spacer(Modifier.width(6.dp))
      Text("Diagnostics", color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
    Button(
      onClick = onCheckForUpdates,
      colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.textOnAccent),
      modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
    ) {
      Icon(Icons.Default.SystemUpdate, contentDescription = null, modifier = Modifier.size(16.dp))
      Spacer(Modifier.width(6.dp))
      Text("Check Updates", fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
  }
}

@Composable
internal fun HelpSettingsSection() {
  val palette = LocalStudioPalette.current
  SettingsSectionHeader("Quick Start & Troubleshooting Guide", Icons.Default.MenuBook, palette.accent)
  val tips = listOf(
    "Smooth Spheres, Cylinders & Statues" to "Open Properties -> Material -> enable Smooth Shading, or use Graphics Settings to set Default Radial Segments (64/96/128) and Subdivision Surface.",
    "Planes & Open Surfaces" to "Planes generate a 16x16 subdivided grid with Double-Sided shading enabled so both top and bottom faces render cleanly.",
    "Importing Models (.GLB/.GLTF/.OBJ/.STL/.PLY)" to "Use Import Center on Home or File -> Import in Studio. Vertex normals (vn) and PBR textures are preserved automatically.",
    "Viewport Touch & Camera Navigation" to "One finger orbits, two fingers pan/pinch-zoom. Use the top Camera icon to toggle active 3D scene camera view.",
    "Recording & Export" to "Use the bottom REC toolbar for MP4 viewport capture or File -> Export for GLB/glTF/OBJ/STL/PLY output."
  )
  tips.forEach { (title, body) ->
    Surface(
      color = palette.cardBg,
      shape = RoundedCornerShape(8.dp),
      border = BorderStroke(1.dp, palette.border),
      modifier = Modifier.fillMaxWidth()
    ) {
      Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(title, color = palette.accentLight, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Text(body, color = palette.textSecondary, fontSize = 11.sp)
      }
    }
  }
}

@Composable
private fun SettingsSectionHeader(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color) {
  val palette = LocalStudioPalette.current
  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
    Text(title, color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
  }
}

@Composable
private fun SettingsSwitchRow(
  label: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit
) {
  val palette = LocalStudioPalette.current
  Surface(
    color = palette.cardBg,
    shape = RoundedCornerShape(8.dp),
    border = BorderStroke(1.dp, palette.border),
    modifier = Modifier
      .fillMaxWidth()
      .clickable { onCheckedChange(!checked) }
      .minimumInteractiveComponentSize()
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween
    ) {
      Text(label, color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
      Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        colors = SwitchDefaults.colors(
          checkedThumbColor = palette.textOnAccent,
          checkedTrackColor = palette.accent
        )
      )
    }
  }
}

@Composable
private fun SettingsChoiceChip(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  testTag: String? = null
) {
  val palette = LocalStudioPalette.current
  Surface(
    color = if (selected) palette.accent else palette.cardBg,
    shape = RoundedCornerShape(8.dp),
    border = BorderStroke(1.dp, if (selected) palette.accentLight else palette.border),
    modifier = (if (testTag != null) Modifier.testTag(testTag) else Modifier)
      .clip(RoundedCornerShape(8.dp))
      .clickable(onClick = onClick)
      .minimumInteractiveComponentSize()
  ) {
    Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
      Text(
        label,
        color = if (selected) palette.textOnAccent else palette.textPrimary,
        fontSize = 11.sp,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        maxLines = 1
      )
    }
  }
}

@Composable
private fun SmallToggleBadge(
  label: String,
  active: Boolean,
  onClick: () -> Unit
) {
  val palette = LocalStudioPalette.current
  Surface(
    color = if (active) palette.secondaryAccent else palette.panelSurface,
    shape = RoundedCornerShape(6.dp),
    border = BorderStroke(1.dp, if (active) palette.secondaryAccent else palette.border),
    modifier = Modifier.clickable(onClick = onClick)
  ) {
    Text(
      label,
      color = if (active) palette.textOnAccent else palette.textSecondary,
      fontSize = 10.sp,
      fontWeight = FontWeight.Bold,
      modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
    )
  }
}
