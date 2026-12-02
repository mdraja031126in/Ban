package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import com.example.engine.*
import com.example.io.StorageStats
import com.example.model3d.*
import com.example.ui.theme.*

enum class PropertyTab {
  TRANSFORM,
  MODIFIERS,
  MATERIAL,
  OUTLINER,
  WORLD
}

@Composable
fun PropertiesPanel(
  selectedObject: SceneObject?,
  allObjects: List<SceneObject>,
  worldSettings: WorldSettings,
  performanceStats: PerformanceStats,
  storageStats: StorageStats? = null,
  viewportRevision: Int = 0,
  onSelectObject: (SceneObject) -> Unit,
  onToggleVisibility: (SceneObject) -> Unit,
  onDeleteObject: (SceneObject) -> Unit,
  onBeginTransform: () -> Unit,
  onTransformChangeLive: (Vec3, Vec3, Vec3) -> Unit,
  onCommitTransform: () -> Unit,
  onAddShapeKey: (String) -> Unit = {},
  onShapeKeyWeightChange: (String, Float) -> Unit = { _, _ -> },
  onMaterialChange: (PbrMaterial, Boolean) -> Unit,
  onPickImageTexture: () -> Unit,
  onAddModifier: (ModifierSpec) -> Unit,
  onApplyModifier: (ModifierSpec) -> Unit,
  onRemoveModifier: (ModifierSpec) -> Unit,
  onUpdateWorldSettings: (WorldSettings) -> Unit,
  onTrimMemory: () -> Unit,
  modifier: Modifier = Modifier
) {
  var activeTab by remember { mutableStateOf(PropertyTab.TRANSFORM) }
  var showAddModMenu by remember { mutableStateOf(false) }

  Column(
    modifier = modifier
      .width(268.dp)
      .fillMaxHeight()
      .background(BlenderPanelBg)
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .height(40.dp)
        .background(BlenderHeader)
        .padding(horizontal = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceAround
    ) {
      TabIcon(Icons.Default.Tune, "Transform & Shape Keys", activeTab == PropertyTab.TRANSFORM) { activeTab = PropertyTab.TRANSFORM }
      TabIcon(Icons.Default.Build, "Modifiers", activeTab == PropertyTab.MODIFIERS) { activeTab = PropertyTab.MODIFIERS }
      TabIcon(Icons.Default.Palette, "Material & Shader", activeTab == PropertyTab.MATERIAL) { activeTab = PropertyTab.MATERIAL }
      TabIcon(Icons.Default.AccountTree, "Outliner", activeTab == PropertyTab.OUTLINER) { activeTab = PropertyTab.OUTLINER }
      TabIcon(Icons.Default.Public, "World, HDRI & Perf", activeTab == PropertyTab.WORLD) { activeTab = PropertyTab.WORLD }
    }

    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .padding(10.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      when (activeTab) {
        PropertyTab.TRANSFORM -> {
          item {
            @Suppress("UNUSED_EXPRESSION")
            viewportRevision
            if (selectedObject != null) {
              Text(selectedObject.name, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
              val mesh = selectedObject.mesh
              if (mesh != null) {
                Text(
                  "Verts: ${mesh.vertices.size} | Edges: ${mesh.edges.size} | Faces: ${mesh.faces.size}",
                  color = TextSecondary,
                  fontSize = 11.sp
                )
              }
              Spacer(Modifier.height(8.dp))

              SectionHeader("Location")
              CoordinateRow("X", selectedObject.transform.position.x, AxisRedX,
                onStart = onBeginTransform,
                onChange = { onTransformChangeLive(selectedObject.transform.position.copy(x = it), selectedObject.transform.rotation, selectedObject.transform.scale) },
                onFinish = onCommitTransform
              )
              CoordinateRow("Y", selectedObject.transform.position.y, AxisGreenY,
                onStart = onBeginTransform,
                onChange = { onTransformChangeLive(selectedObject.transform.position.copy(y = it), selectedObject.transform.rotation, selectedObject.transform.scale) },
                onFinish = onCommitTransform
              )
              CoordinateRow("Z", selectedObject.transform.position.z, AxisBlueZ,
                onStart = onBeginTransform,
                onChange = { onTransformChangeLive(selectedObject.transform.position.copy(z = it), selectedObject.transform.rotation, selectedObject.transform.scale) },
                onFinish = onCommitTransform
              )

              Spacer(Modifier.height(8.dp))
              SectionHeader("Rotation (deg)")
              CoordinateRow("X", selectedObject.transform.rotation.x, AxisRedX, min = -180f, max = 180f,
                onStart = onBeginTransform,
                onChange = { onTransformChangeLive(selectedObject.transform.position, selectedObject.transform.rotation.copy(x = it), selectedObject.transform.scale) },
                onFinish = onCommitTransform
              )
              CoordinateRow("Y", selectedObject.transform.rotation.y, AxisGreenY, min = -180f, max = 180f,
                onStart = onBeginTransform,
                onChange = { onTransformChangeLive(selectedObject.transform.position, selectedObject.transform.rotation.copy(y = it), selectedObject.transform.scale) },
                onFinish = onCommitTransform
              )
              CoordinateRow("Z", selectedObject.transform.rotation.z, AxisBlueZ, min = -180f, max = 180f,
                onStart = onBeginTransform,
                onChange = { onTransformChangeLive(selectedObject.transform.position, selectedObject.transform.rotation.copy(z = it), selectedObject.transform.scale) },
                onFinish = onCommitTransform
              )

              Spacer(Modifier.height(8.dp))
              SectionHeader("Scale")
              CoordinateRow("X", selectedObject.transform.scale.x, AxisRedX, min = 0.1f, max = 5f,
                onStart = onBeginTransform,
                onChange = { onTransformChangeLive(selectedObject.transform.position, selectedObject.transform.rotation, selectedObject.transform.scale.copy(x = it)) },
                onFinish = onCommitTransform
              )
              CoordinateRow("Y", selectedObject.transform.scale.y, AxisGreenY, min = 0.1f, max = 5f,
                onStart = onBeginTransform,
                onChange = { onTransformChangeLive(selectedObject.transform.position, selectedObject.transform.rotation, selectedObject.transform.scale.copy(y = it)) },
                onFinish = onCommitTransform
              )
              CoordinateRow("Z", selectedObject.transform.scale.z, AxisBlueZ, min = 0.1f, max = 5f,
                onStart = onBeginTransform,
                onChange = { onTransformChangeLive(selectedObject.transform.position, selectedObject.transform.rotation, selectedObject.transform.scale.copy(z = it)) },
                onFinish = onCommitTransform
              )

              if (selectedObject.type == ObjectType.MESH) {
                Spacer(Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                  SectionHeader("Shape Keys / Blendshapes")
                  TextButton(
                    onClick = { onAddShapeKey("Smile_${selectedObject.shapeKeys.size + 1}") },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                    modifier = Modifier.height(24.dp)
                  ) { Text("+ Add", fontSize = 10.sp, color = BlenderCyan) }
                }
                if (selectedObject.shapeKeys.isEmpty()) {
                  Text("No shape keys attached yet", color = TextMuted, fontSize = 10.sp)
                } else {
                  selectedObject.shapeKeys.forEach { sk ->
                    SliderRow(sk.name, sk.weight, 0f, 1f) { w ->
                      onShapeKeyWeightChange(sk.id, w)
                    }
                  }
                }
              }
            } else {
              EmptySelectionText()
            }
          }
        }

        PropertyTab.MODIFIERS -> {
          item {
            if (selectedObject != null) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Text("Modifiers", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Box {
                  Button(
                    onClick = { showAddModMenu = true },
                    colors = ButtonDefaults.buttonColors(containerColor = BlenderOrange),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(30.dp)
                  ) {
                    Icon(Icons.Default.Add, null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add", fontSize = 11.sp)
                  }
                  DropdownMenu(
                    expanded = showAddModMenu,
                    onDismissRequest = { showAddModMenu = false },
                    modifier = Modifier.background(BlenderPanelSurface)
                  ) {
                    DropdownMenuItem(text = { Text("Mirror Modifier", color = TextPrimary, fontSize = 12.sp) }, onClick = { showAddModMenu = false; onAddModifier(ModifierSpec.Mirror(Axis.X)) })
                    DropdownMenuItem(text = { Text("Array Modifier", color = TextPrimary, fontSize = 12.sp) }, onClick = { showAddModMenu = false; onAddModifier(ModifierSpec.Array(3, Vec3(2.2f, 0f, 0f))) })
                    DropdownMenuItem(text = { Text("Solidify Modifier", color = TextPrimary, fontSize = 12.sp) }, onClick = { showAddModMenu = false; onAddModifier(ModifierSpec.Solidify(0.12f)) })
                    DropdownMenuItem(text = { Text("Subdivision Surface", color = TextPrimary, fontSize = 12.sp) }, onClick = { showAddModMenu = false; onAddModifier(ModifierSpec.Subdivide(1)) })
                    DropdownMenuItem(text = { Text("Decimate (Low-Poly)", color = TextPrimary, fontSize = 12.sp) }, onClick = { showAddModMenu = false; onAddModifier(ModifierSpec.Decimate(0.5f)) })
                  }
                }
              }

              Spacer(Modifier.height(8.dp))
              if (selectedObject.modifiers.isEmpty()) {
                Text("No active modifiers", color = TextMuted, fontSize = 12.sp)
              }
            } else {
              EmptySelectionText()
            }
          }

          if (selectedObject != null) {
            items(selectedObject.modifiers) { mod ->
              ModifierCard(
                modifier = mod,
                onApply = { onApplyModifier(mod) },
                onRemove = { onRemoveModifier(mod) }
              )
            }
          }
        }

        PropertyTab.MATERIAL -> {
          item {
            if (selectedObject != null) {
              val mat = selectedObject.material
              Text("Material & Shader", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
              Spacer(Modifier.height(6.dp))

              SectionHeader("Shader Type")
              Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                ShaderType.entries.forEach { st ->
                  val sel = mat.shaderType == st
                  Box(
                    modifier = Modifier
                      .clip(RoundedCornerShape(4.dp))
                      .background(if (sel) BlenderOrange else BlenderCardBg)
                      .clickable {
                        val updatedAlpha = when (st) {
                          ShaderType.GLASS -> if (mat.alpha > 0.85f) 0.4f else mat.alpha
                          ShaderType.TRANSPARENT -> if (mat.alpha > 0.85f) 0.55f else mat.alpha
                          else -> 1.0f
                        }
                        onMaterialChange(mat.copy(shaderType = st, alpha = updatedAlpha, transmission = if (st == ShaderType.GLASS) 0.88f else mat.transmission), true)
                      }
                      .padding(horizontal = 8.dp, vertical = 5.dp)
                  ) {
                    Text(st.label, fontSize = 9.sp, color = if (sel) Color.White else TextPrimary)
                  }
                }
              }

              Spacer(Modifier.height(8.dp))
              SectionHeader("Base Color")
              val colors = listOf(
                BlenderOrange, BlenderBlue, BlenderCyan, BlenderGreen,
                BlenderRed, BlenderYellow, Color(0xFFC0C0C8), Color(0xFF2C2C34), Color(0xFFFFD54F)
              )
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
              ) {
                for (c in colors) {
                  Box(
                    modifier = Modifier
                      .size(22.dp)
                      .clip(CircleShape)
                      .background(c)
                      .clickable { onMaterialChange(mat.copy(baseColor = c), true) }
                  )
                }
              }

              Spacer(Modifier.height(8.dp))
              SectionHeader("Procedural & Image Texture")
              val proceduralTex = listOf(
                TextureType.NONE, TextureType.CHECKER, TextureType.NOISE,
                TextureType.VORONOI, TextureType.WOOD, TextureType.BRICK, TextureType.GRID
              )
              Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                proceduralTex.chunked(3).forEach { rowItems ->
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                  ) {
                    rowItems.forEach { t ->
                      Box(
                        modifier = Modifier
                          .weight(1f)
                          .clip(RoundedCornerShape(4.dp))
                          .background(if (mat.textureType == t) BlenderOrange else BlenderCardBg)
                          .clickable { onMaterialChange(mat.copy(textureType = t), true) }
                          .padding(vertical = 5.dp),
                        contentAlignment = Alignment.Center
                      ) {
                        Text(t.label, fontSize = 9.sp, color = TextPrimary)
                      }
                    }
                  }
                }
              }

              Spacer(Modifier.height(6.dp))
              OutlinedButton(
                onClick = onPickImageTexture,
                modifier = Modifier.fillMaxWidth().height(32.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = BlenderCyan)
              ) {
                Icon(Icons.Default.Image, null, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (mat.textureType == TextureType.CUSTOM_IMAGE) "Change Image Texture" else "Load Image Texture", fontSize = 11.sp)
              }

              if (mat.textureType != TextureType.NONE) {
                SliderRow("Texture Tiling", mat.textureScale, 1f, 12f) {
                  onMaterialChange(mat.copy(textureScale = it), false)
                }
                SliderRow("Bump Strength", mat.bumpStrength, 0f, 1f) {
                  onMaterialChange(mat.copy(bumpStrength = it), false)
                }
              }

              Spacer(Modifier.height(6.dp))
              SliderRow("Metallic", mat.metallic, 0f, 1f) { onMaterialChange(mat.copy(metallic = it), false) }
              SliderRow("Roughness", mat.roughness, 0.01f, 1f) { onMaterialChange(mat.copy(roughness = it), false) }
              SliderRow("Specular", mat.specular, 0f, 1f) { onMaterialChange(mat.copy(specular = it), false) }
              if (mat.shaderType == ShaderType.GLASS || mat.shaderType == ShaderType.TRANSPARENT) {
                SliderRow("IOR", mat.ior, 1.0f, 2.4f) { onMaterialChange(mat.copy(ior = it), false) }
                SliderRow("Alpha / Opacity", mat.alpha, 0.1f, 1f) { onMaterialChange(mat.copy(alpha = it), false) }
              }
              SliderRow("Emission", mat.emissionStrength, 0f, 3f) {
                onMaterialChange(
                  mat.copy(
                    emissionStrength = it,
                    emissionColor = if (mat.emissionColor == Color.Black) mat.baseColor else mat.emissionColor
                  ),
                  false
                )
              }

              Spacer(Modifier.height(8.dp))
              SectionHeader("MatCap Shading")
              val matCaps = MatCapPreset.entries.toList()
              matCaps.chunked(3).forEach { rowCaps ->
                Row(
                  modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                  horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                  for (mc in rowCaps) {
                    Box(
                      modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (mat.matcap == mc) BlenderOrange else BlenderCardBg)
                        .clickable { onMaterialChange(mat.copy(matcap = mc), true) }
                        .padding(vertical = 5.dp),
                      contentAlignment = Alignment.Center
                    ) {
                      Text(mc.name.split("_").first(), fontSize = 9.sp, color = TextPrimary)
                    }
                  }
                }
              }
            } else {
              EmptySelectionText()
            }
          }
        }

        PropertyTab.OUTLINER -> {
          item {
            Text("Scene Collection", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
          }

          items(allObjects, key = { it.id }) { obj ->
            val isSelected = (obj.id == selectedObject?.id)
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(4.dp))
                .background(if (isSelected) BlenderCardBg else Color.Transparent)
                .clickable { onSelectObject(obj) }
                .padding(horizontal = 6.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
              ) {
                val icon = when (obj.type) {
                  ObjectType.MESH -> Icons.Default.Category
                  ObjectType.LIGHT -> Icons.Default.Lightbulb
                  ObjectType.CAMERA -> Icons.Default.Videocam
                  ObjectType.ARMATURE -> Icons.Default.Accessibility
                }
                Icon(icon, null, tint = if (isSelected) BlenderOrange else TextSecondary, modifier = Modifier.size(16.dp))
                Text(
                  obj.name,
                  color = if (isSelected) Color.White else TextPrimary,
                  fontSize = 12.sp,
                  fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                )
              }

              Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                IconButton(onClick = { onToggleVisibility(obj) }, modifier = Modifier.size(26.dp)) {
                  Icon(if (obj.isVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff, "Visibility", tint = TextSecondary, modifier = Modifier.size(15.dp))
                }
                IconButton(onClick = { onDeleteObject(obj) }, modifier = Modifier.size(26.dp).testTag("btn_delete_obj_${obj.id}")) {
                  Icon(Icons.Default.Delete, "Delete", tint = BlenderRed, modifier = Modifier.size(15.dp))
                }
              }
            }
          }
        }

        PropertyTab.WORLD -> {
          item {
            Text("World, HDRI & Performance", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))

            SectionHeader("HDRI Environment")
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
              HdriPreset.entries.forEach { preset ->
                val sel = worldSettings.hdriPreset == preset
                Box(
                  modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (sel) BlenderOrange else BlenderCardBg)
                    .clickable { onUpdateWorldSettings(worldSettings.copy(hdriPreset = preset)) }
                    .padding(horizontal = 8.dp, vertical = 5.dp)
                ) {
                  Text(preset.label, color = if (sel) Color.White else TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                }
              }
            }

            Spacer(Modifier.height(8.dp))
            SectionHeader("Graphics Quality (4GB Mode)")
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
              QualityMode.entries.forEach { mode ->
                val selected = worldSettings.qualityMode == mode
                Box(
                  modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (selected) BlenderOrange else BlenderCardBg)
                    .clickable { onUpdateWorldSettings(worldSettings.copy(qualityMode = mode)) }
                    .padding(horizontal = 8.dp, vertical = 5.dp)
                ) {
                  Text(mode.label, color = if (selected) Color.White else TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                }
              }
            }

            Spacer(Modifier.height(8.dp))
            SectionHeader("Lighting & Post-Process")
            SliderRow("Ambient Light", worldSettings.ambientIntensity, 0.05f, 0.8f) {
              onUpdateWorldSettings(worldSettings.copy(ambientIntensity = it))
            }
            ToggleRow("Ground Shadows", worldSettings.shadowsEnabled) { onUpdateWorldSettings(worldSettings.copy(shadowsEnabled = it)) }
            ToggleRow("Ambient Occlusion (AO)", worldSettings.aoEnabled) { onUpdateWorldSettings(worldSettings.copy(aoEnabled = it)) }
            ToggleRow("Depth of Field (Render)", worldSettings.dofEnabled) { onUpdateWorldSettings(worldSettings.copy(dofEnabled = it)) }
            ToggleRow("Motion Blur (Render)", worldSettings.motionBlurEnabled) { onUpdateWorldSettings(worldSettings.copy(motionBlurEnabled = it)) }
            ToggleRow("Low Memory Mode", worldSettings.lowMemoryMode) { onUpdateWorldSettings(worldSettings.copy(lowMemoryMode = it)) }
            ToggleRow("Show Floor Grid", worldSettings.showGrid) { onUpdateWorldSettings(worldSettings.copy(showGrid = it)) }

            Spacer(Modifier.height(8.dp))
            SectionHeader("Performance & Storage")
            Card(
              colors = CardDefaults.cardColors(containerColor = BlenderDarkBase),
              shape = RoundedCornerShape(6.dp),
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Render Time: ${"%.1f".format(performanceStats.frameTimeMs)} ms (${performanceStats.activeLodLabel})", color = TextSecondary, fontSize = 10.sp)
                Text("Heap RAM: ${performanceStats.usedHeapMb} / ${performanceStats.maxHeapMb} MB", color = TextSecondary, fontSize = 10.sp)
                if (storageStats != null) {
                  Text("Projects: ${"%.2f".format(storageStats.projectsUsedMb)} MB | Packs: ${"%.2f".format(storageStats.assetCacheUsedMb)} MB", color = BlenderCyan, fontSize = 10.sp)
                  Text("Device Free: ${"%.1f".format(storageStats.deviceAvailableGb)} GB / ${"%.1f".format(storageStats.deviceTotalGb)} GB", color = BlenderGreen, fontSize = 10.sp)
                }
              }
            }

            Spacer(Modifier.height(8.dp))
            OutlinedButton(
              onClick = onTrimMemory,
              modifier = Modifier.fillMaxWidth().height(32.dp),
              colors = ButtonDefaults.outlinedButtonColors(contentColor = BlenderOrange)
            ) {
              Icon(Icons.Default.CleaningServices, null, modifier = Modifier.size(14.dp))
              Spacer(Modifier.width(6.dp))
              Text("Clean RAM Cache", fontSize = 11.sp)
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically
  ) {
    Text(label, color = TextPrimary, fontSize = 11.sp)
    Switch(
      checked = checked,
      onCheckedChange = onChange,
      colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = BlenderOrange)
    )
  }
}

@Composable
private fun TabIcon(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  label: String,
  isSelected: Boolean,
  onClick: () -> Unit
) {
  IconButton(
    onClick = onClick,
    modifier = Modifier.size(32.dp)
  ) {
    Icon(
      icon,
      contentDescription = label,
      tint = if (isSelected) BlenderOrange else TextSecondary,
      modifier = Modifier.size(18.dp)
    )
  }
}

@Composable
private fun SectionHeader(title: String) {
  Text(title, color = BlenderOrange, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun CoordinateRow(
  axis: String,
  value: Float,
  axisColor: Color,
  min: Float = -10f,
  max: Float = 10f,
  onStart: () -> Unit,
  onChange: (Float) -> Unit,
  onFinish: () -> Unit
) {
  var isDragging by remember { mutableStateOf(false) }

  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 2.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Text(axis, color = axisColor, fontWeight = FontWeight.Bold, fontSize = 11.sp, modifier = Modifier.width(16.dp))
    Slider(
      value = value.coerceIn(min, max),
      onValueChange = {
        if (!isDragging) {
          isDragging = true
          onStart()
        }
        onChange(it)
      },
      onValueChangeFinished = {
        isDragging = false
        onFinish()
      },
      valueRange = min..max,
      modifier = Modifier.weight(1f).height(24.dp),
      colors = SliderDefaults.colors(thumbColor = axisColor, activeTrackColor = axisColor, inactiveTrackColor = BlenderBorder)
    )
    Text("%.2f".format(value), color = TextPrimary, fontSize = 10.sp, modifier = Modifier.width(38.dp))
  }
}

@Composable
private fun SliderRow(
  label: String,
  value: Float,
  min: Float,
  max: Float,
  onChange: (Float) -> Unit
) {
  Column(modifier = Modifier.padding(vertical = 2.dp)) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
      Text(label, color = TextPrimary, fontSize = 11.sp)
      Text("%.2f".format(value), color = TextSecondary, fontSize = 10.sp)
    }
    Slider(
      value = value.coerceIn(min, max),
      onValueChange = onChange,
      valueRange = min..max,
      modifier = Modifier.fillMaxWidth().height(24.dp),
      colors = SliderDefaults.colors(thumbColor = BlenderOrange, activeTrackColor = BlenderOrange, inactiveTrackColor = BlenderBorder)
    )
  }
}

@Composable
private fun ModifierCard(
  modifier: ModifierSpec,
  onApply: () -> Unit,
  onRemove: () -> Unit
) {
  Card(
    modifier = Modifier.fillMaxWidth(),
    colors = CardDefaults.cardColors(containerColor = BlenderCardBg),
    shape = RoundedCornerShape(6.dp)
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween
    ) {
      Column {
        Text(modifier.name, color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        val details = when (modifier) {
          is ModifierSpec.Mirror -> "Axis: ${modifier.axis}"
          is ModifierSpec.Array -> "Count: ${modifier.count}"
          is ModifierSpec.Solidify -> "Thickness: ${modifier.thickness}"
          is ModifierSpec.Subdivide -> "Levels: ${modifier.levels}"
          is ModifierSpec.Decimate -> "Ratio: ${modifier.ratio}"
        }
        Text(details, color = TextSecondary, fontSize = 10.sp)
      }

      Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Button(
          onClick = onApply,
          colors = ButtonDefaults.buttonColors(containerColor = BlenderGreen),
          contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
          modifier = Modifier.height(26.dp)
        ) { Text("Apply", fontSize = 10.sp) }
        IconButton(onClick = onRemove, modifier = Modifier.size(26.dp)) {
          Icon(Icons.Default.Close, "Remove", tint = BlenderRed, modifier = Modifier.size(14.dp))
        }
      }
    }
  }
}

@Composable
private fun EmptySelectionText() {
  Text("No object selected.\nTap an object in the viewport or Outliner.", color = TextMuted, fontSize = 12.sp)
}
