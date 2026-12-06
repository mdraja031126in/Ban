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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.*
import com.example.io.StorageStats
import com.example.model3d.*
import com.example.physics.BodyMotionRole
import com.example.physics.MultiRigidBodyWorld
import com.example.rigging.Armature
import com.example.rigging.Bone
import com.example.ui.theme.*

enum class PropertyTab {
  TRANSFORM,
  MODIFIERS,
  MATERIAL,
  PHYSICS,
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
  multiRigidWorld: MultiRigidBodyWorld? = null,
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
  onOpenUvEditor: () -> Unit = {},
  onAddModifier: (ModifierSpec) -> Unit,
  onApplyModifier: (ModifierSpec) -> Unit,
  onRemoveModifier: (ModifierSpec) -> Unit,
  onSetBodyRole: (SceneObject, BodyMotionRole) -> Unit = { _, _ -> },
  onUpdateBodyPhysics: (String, Float, Float, Float) -> Unit = { _, _, _, _ -> },
  onApplyImpulse: (SceneObject, Vec3) -> Unit = { _, _ -> },
  onOpenPhysicsStudio: () -> Unit = {},
  onUpdateWorldSettings: (WorldSettings) -> Unit,
  onTrimMemory: () -> Unit,
  armature: Armature? = null,
  selectedBoneId: String? = null,
  sceneCameras: List<SceneCameraItem> = emptyList(),
  activeCameraId: String = "cam_main",
  onToggleArmatureVisibility: () -> Unit = {},
  onToggleArmatureLock: () -> Unit = {},
  onRenameArmature: (String) -> Unit = {},
  onRequestDeleteArmature: () -> Unit = {},
  onCreateArmature: () -> Unit = {},
  onSelectBone: (String) -> Unit = {},
  onClearRigSelection: () -> Unit = {},
  onBeginBoneTransform: () -> Unit = {},
  onBoneTransformChange: (boneId: String, rotationDeg: Vec3?, localOffset: Vec3?, rootOffset: Vec3?) -> Unit = { _, _, _, _ -> },
  onEndBoneTransform: () -> Unit = {},
  onResetArmaturePose: () -> Unit = {},
  onSelectCamera: (String) -> Unit = {},
  onToggleCameraView: () -> Unit = {},
  onAddCamera: () -> Unit = {},
  onDeleteCamera: (String) -> Unit = {},
  onOpenCameraStudio: () -> Unit = {},
  onClose: (() -> Unit)? = null,
  onToggleSmoothShading: () -> Unit = {},
  onRecalculateSmoothNormals: () -> Unit = {},
  onRebuildPrimitiveResolution: (rings: Int, segments: Int) -> Unit = { _, _ -> },
  onApplyViewportQualityPreset: (ViewportQualityPreset) -> Unit = {},
  onSubdivideSmooth: () -> Unit = {},
  onUpdateLight: (String, (SceneObject, Light3D) -> SceneObject) -> Unit = { _, _ -> },
  onOpenEnvironmentStudio: () -> Unit = {},
  onToggleObjectLock: (SceneObject) -> Unit = {},
  onRenameObject: (SceneObject, String) -> Unit = { _, _ -> },
  onDuplicateObject: (SceneObject) -> Unit = {},
  onReorderObject: (SceneObject, Int) -> Unit = { _, _ -> },
  onGroupObject: (SceneObject) -> Unit = {},
  onUngroupObject: (SceneObject) -> Unit = {},
  isClothActive: Boolean = false,
  onResetCloth: () -> Unit = {},
  onRemoveCloth: () -> Unit = {},
  onPickFloorTexture: () -> Unit = {},
  modifier: Modifier = Modifier
) {
  val palette = LocalStudioPalette.current
  var activeTab by remember { mutableStateOf(PropertyTab.TRANSFORM) }
  var showAddModMenu by remember { mutableStateOf(false) }
  var showRenameArmatureDialog by remember { mutableStateOf(false) }
  var renameArmatureText by remember { mutableStateOf("") }
  var renameObjectTarget by remember { mutableStateOf<SceneObject?>(null) }
  var renameObjectText by remember { mutableStateOf("") }

  Column(
    modifier = modifier
      .width(276.dp)
      .fillMaxHeight()
      .background(palette.panelBg)
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .height(44.dp)
        .background(palette.header)
        .padding(horizontal = 6.dp),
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
        TabIcon(Icons.Default.Tune, "Transform & Shape Keys", activeTab == PropertyTab.TRANSFORM) { activeTab = PropertyTab.TRANSFORM }
        TabIcon(Icons.Default.Build, "Modifiers", activeTab == PropertyTab.MODIFIERS) { activeTab = PropertyTab.MODIFIERS }
        TabIcon(Icons.Default.Palette, "Material & Shader", activeTab == PropertyTab.MATERIAL) { activeTab = PropertyTab.MATERIAL }
        TabIcon(Icons.Default.Science, "Physics Properties", activeTab == PropertyTab.PHYSICS) { activeTab = PropertyTab.PHYSICS }
        TabIcon(Icons.Default.AccountTree, "Outliner", activeTab == PropertyTab.OUTLINER) { activeTab = PropertyTab.OUTLINER }
        TabIcon(Icons.Default.Public, "World, HDRI & Perf", activeTab == PropertyTab.WORLD) { activeTab = PropertyTab.WORLD }
      }
      if (onClose != null) {
        Spacer(Modifier.width(4.dp))
        Surface(
          color = palette.cardBg,
          shape = RoundedCornerShape(4.dp),
          modifier = Modifier.testTag("badge_inspector_pinned")
        ) {
          Text(
            "PINNED",
            color = palette.secondaryAccent,
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
          )
        }
        Spacer(Modifier.width(4.dp))
        StudioPanelCloseButton(
          onClick = onClose,
          contentDescription = "Collapse Properties Panel",
          size = 32.dp,
          testTag = "btn_close_properties"
        )
      }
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
              Text(selectedObject.name, color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
              val mesh = selectedObject.mesh
              if (mesh != null) {
                Text(
                  "Verts: ${mesh.vertices.size} | Edges: ${mesh.edges.size} | Faces: ${mesh.faces.size}",
                  color = palette.textSecondary,
                  fontSize = 11.sp
                )
              }
              Spacer(Modifier.height(8.dp))

              SectionHeader("Location")
              CoordinateRow("X", selectedObject.transform.position.x, AxisRedX,
                defaultValue = 0f,
                testTagPrefix = "prop_loc_x",
                onStart = onBeginTransform,
                onChange = { onTransformChangeLive(selectedObject.transform.position.copy(x = it), selectedObject.transform.rotation, selectedObject.transform.scale) },
                onFinish = onCommitTransform
              )
              CoordinateRow("Y", selectedObject.transform.position.y, AxisGreenY,
                defaultValue = 0f,
                testTagPrefix = "prop_loc_y",
                onStart = onBeginTransform,
                onChange = { onTransformChangeLive(selectedObject.transform.position.copy(y = it), selectedObject.transform.rotation, selectedObject.transform.scale) },
                onFinish = onCommitTransform
              )
              CoordinateRow("Z", selectedObject.transform.position.z, AxisBlueZ,
                defaultValue = 0f,
                testTagPrefix = "prop_loc_z",
                onStart = onBeginTransform,
                onChange = { onTransformChangeLive(selectedObject.transform.position.copy(z = it), selectedObject.transform.rotation, selectedObject.transform.scale) },
                onFinish = onCommitTransform
              )

              Spacer(Modifier.height(8.dp))
              SectionHeader("Rotation (deg)")
              CoordinateRow("X", selectedObject.transform.rotation.x, AxisRedX, min = -180f, max = 180f,
                unit = "°", decimals = 1, defaultValue = 0f, testTagPrefix = "prop_rot_x",
                onStart = onBeginTransform,
                onChange = { onTransformChangeLive(selectedObject.transform.position, selectedObject.transform.rotation.copy(x = it), selectedObject.transform.scale) },
                onFinish = onCommitTransform
              )
              CoordinateRow("Y", selectedObject.transform.rotation.y, AxisGreenY, min = -180f, max = 180f,
                unit = "°", decimals = 1, defaultValue = 0f, testTagPrefix = "prop_rot_y",
                onStart = onBeginTransform,
                onChange = { onTransformChangeLive(selectedObject.transform.position, selectedObject.transform.rotation.copy(y = it), selectedObject.transform.scale) },
                onFinish = onCommitTransform
              )
              CoordinateRow("Z", selectedObject.transform.rotation.z, AxisBlueZ, min = -180f, max = 180f,
                unit = "°", decimals = 1, defaultValue = 0f, testTagPrefix = "prop_rot_z",
                onStart = onBeginTransform,
                onChange = { onTransformChangeLive(selectedObject.transform.position, selectedObject.transform.rotation.copy(z = it), selectedObject.transform.scale) },
                onFinish = onCommitTransform
              )

              Spacer(Modifier.height(8.dp))
              SectionHeader("Scale")
              CoordinateRow("X", selectedObject.transform.scale.x, AxisRedX, min = 0.1f, max = 5f,
                defaultValue = 1f, testTagPrefix = "prop_scale_x",
                onStart = onBeginTransform,
                onChange = { onTransformChangeLive(selectedObject.transform.position, selectedObject.transform.rotation, selectedObject.transform.scale.copy(x = it)) },
                onFinish = onCommitTransform
              )
              CoordinateRow("Y", selectedObject.transform.scale.y, AxisGreenY, min = 0.1f, max = 5f,
                defaultValue = 1f, testTagPrefix = "prop_scale_y",
                onStart = onBeginTransform,
                onChange = { onTransformChangeLive(selectedObject.transform.position, selectedObject.transform.rotation, selectedObject.transform.scale.copy(y = it)) },
                onFinish = onCommitTransform
              )
              CoordinateRow("Z", selectedObject.transform.scale.z, AxisBlueZ, min = 0.1f, max = 5f,
                defaultValue = 1f, testTagPrefix = "prop_scale_z",
                onStart = onBeginTransform,
                onChange = { onTransformChangeLive(selectedObject.transform.position, selectedObject.transform.rotation, selectedObject.transform.scale.copy(z = it)) },
                onFinish = onCommitTransform
              )

              if (selectedObject.type == ObjectType.MESH) {
                val lowerName = selectedObject.name.lowercase()
                val isCurvedPrimitive = listOf(
                  "sphere", "cylinder", "cone", "torus", "capsule",
                  "hemisphere", "ellipsoid", "circle", "ring", "pipe", "icosphere"
                ).any { it in lowerName }

                if (isCurvedPrimitive) {
                  Spacer(Modifier.height(10.dp))
                  var targetSegments by remember(selectedObject.id, worldSettings.defaultPrimitiveSegments) {
                    mutableIntStateOf(worldSettings.defaultPrimitiveSegments.coerceIn(16, 128))
                  }
                  var targetRings by remember(selectedObject.id, worldSettings.defaultSphereRings) {
                    mutableIntStateOf(worldSettings.defaultSphereRings.coerceIn(8, 128))
                  }
                  Card(
                    colors = CardDefaults.cardColors(containerColor = palette.cardBg),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                  ) {
                    Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                      SectionHeader("Mesh Resolution (Smoothness)")
                      Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                      ) {
                        listOf(16, 32, 64, 96, 128).forEach { segPreset ->
                          StudioActionChip(
                            label = "$segPreset",
                            selected = targetSegments == segPreset,
                            onClick = {
                              targetSegments = segPreset
                              targetRings = (segPreset / 2).coerceIn(8, 128)
                              onRebuildPrimitiveResolution(targetRings, targetSegments)
                            },
                            testTag = "prop_res_preset_$segPreset"
                          )
                        }
                      }
                      SliderRow("Radial Segments", targetSegments.toFloat(), 16f, 128f, decimals = 0, defaultValue = 64f) {
                        targetSegments = it.toInt().coerceIn(16, 128)
                      }
                      if ("sphere" in lowerName || "ellipsoid" in lowerName || "hemisphere" in lowerName || "capsule" in lowerName) {
                        SliderRow("Vertical Rings", targetRings.toFloat(), 8f, 128f, decimals = 0, defaultValue = 32f) {
                          targetRings = it.toInt().coerceIn(8, 128)
                        }
                      }
                      StudioCompactButton(
                        label = "Apply ${targetSegments}x${targetRings} Resolution",
                        onClick = { onRebuildPrimitiveResolution(targetRings, targetSegments) },
                        icon = Icons.Default.HighQuality,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "btn_apply_primitive_resolution"
                      )
                    }
                  }
                }

                Spacer(Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                  SectionHeader("Shape Keys / Blendshapes")
                  TextButton(
                    onClick = { onAddShapeKey("Smile_${selectedObject.shapeKeys.size + 1}") },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.height(30.dp)
                  ) { Text("+ Add", fontSize = 11.sp, color = palette.secondaryAccent, fontWeight = FontWeight.Bold) }
                }
                if (selectedObject.shapeKeys.isEmpty()) {
                  Text("No shape keys attached yet", color = palette.textSecondary, fontSize = 10.sp)
                } else {
                  selectedObject.shapeKeys.forEach { sk ->
                    SliderRow(sk.name, sk.weight, 0f, 1f, defaultValue = 0f) { w ->
                      onShapeKeyWeightChange(sk.id, w)
                    }
                  }
                }
              }

              val currentLight = selectedObject.light
              if (selectedObject.type == ObjectType.LIGHT && currentLight != null) {
                Spacer(Modifier.height(10.dp))
                Card(
                  colors = CardDefaults.cardColors(containerColor = palette.cardBg),
                  shape = RoundedCornerShape(8.dp),
                  modifier = Modifier.fillMaxWidth().testTag("card_light_properties")
                ) {
                  Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SectionHeader("Light Properties")
                    Row(
                      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                      horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                      LightType.entries.forEach { lt ->
                        StudioActionChip(
                          label = lt.name,
                          selected = currentLight.type == lt,
                          onClick = {
                            onUpdateLight(selectedObject.id) { obj, l ->
                              obj.copy(light = l.copy(type = lt))
                            }
                          },
                          testTag = "prop_light_type_${lt.name.lowercase()}"
                        )
                      }
                    }
                    SliderRow("Intensity", currentLight.intensity, 0f, 10f, defaultValue = 1.0f, testTagPrefix = "prop_light_intensity") { v ->
                      onUpdateLight(selectedObject.id) { obj, l -> obj.copy(light = l.copy(intensity = v)) }
                    }
                    SliderRow("Range", currentLight.range, 2f, 80f, unit = "m", defaultValue = 25f, testTagPrefix = "prop_light_range") { v ->
                      onUpdateLight(selectedObject.id) { obj, l -> obj.copy(light = l.copy(range = v)) }
                    }
                    if (currentLight.type == LightType.SPOT) {
                      SliderRow("Spot Cone (°)", currentLight.spotAngle, 5f, 120f, unit = "°", decimals = 0, defaultValue = 45f) { v ->
                        onUpdateLight(selectedObject.id) { obj, l -> obj.copy(light = l.copy(spotAngle = v)) }
                      }
                    }
                    if (currentLight.type == LightType.AREA) {
                      SliderRow("Area Size", currentLight.areaSize, 0.2f, 12f, unit = "m", defaultValue = 2f) { v ->
                        onUpdateLight(selectedObject.id) { obj, l -> obj.copy(light = l.copy(areaSize = v)) }
                      }
                    }
                    ToggleRow("Cast Shadows", currentLight.castShadows) { checked ->
                      onUpdateLight(selectedObject.id) { obj, l -> obj.copy(light = l.copy(castShadows = checked)) }
                    }
                    StudioCompactButton(
                      label = "Open Environment & Lights Studio",
                      onClick = onOpenEnvironmentStudio,
                      icon = Icons.Default.WbSunny,
                      modifier = Modifier.fillMaxWidth(),
                      testTag = "btn_open_env_from_props"
                    )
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
                Text("Modifiers", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Box {
                  Button(
                    onClick = { showAddModMenu = true },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.textOnAccent),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(34.dp)
                  ) {
                    Icon(Icons.Default.Add, null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                  }
                  DropdownMenu(
                    expanded = showAddModMenu,
                    onDismissRequest = { showAddModMenu = false },
                    modifier = Modifier.background(palette.panelSurface)
                  ) {
                    DropdownMenuItem(text = { Text("Subdivision Surface (Smooth)", color = palette.accentLight, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }, onClick = { showAddModMenu = false; onAddModifier(ModifierSpec.Subdivide(1, smooth = true)) })
                    DropdownMenuItem(text = { Text("Subdivision (Simple)", color = palette.textPrimary, fontSize = 12.sp) }, onClick = { showAddModMenu = false; onAddModifier(ModifierSpec.Subdivide(1, smooth = false)) })
                    DropdownMenuItem(text = { Text("Mirror Modifier", color = palette.textPrimary, fontSize = 12.sp) }, onClick = { showAddModMenu = false; onAddModifier(ModifierSpec.Mirror(Axis.X)) })
                    DropdownMenuItem(text = { Text("Array Modifier", color = palette.textPrimary, fontSize = 12.sp) }, onClick = { showAddModMenu = false; onAddModifier(ModifierSpec.Array(3, Vec3(2.2f, 0f, 0f))) })
                    DropdownMenuItem(text = { Text("Solidify Modifier", color = palette.textPrimary, fontSize = 12.sp) }, onClick = { showAddModMenu = false; onAddModifier(ModifierSpec.Solidify(0.12f)) })
                    DropdownMenuItem(text = { Text("Decimate (Low-Poly)", color = palette.textPrimary, fontSize = 12.sp) }, onClick = { showAddModMenu = false; onAddModifier(ModifierSpec.Decimate(0.5f)) })
                    DropdownMenuItem(text = { Text("Bevel Modifier", color = palette.textPrimary, fontSize = 12.sp) }, onClick = { showAddModMenu = false; onAddModifier(ModifierSpec.Bevel(0.16f)) })
                    DropdownMenuItem(text = { Text("Wireframe Struts", color = palette.textPrimary, fontSize = 12.sp) }, onClick = { showAddModMenu = false; onAddModifier(ModifierSpec.Wireframe(0.25f)) })
                    DropdownMenuItem(text = { Text("Simple Deform (Twist)", color = palette.textPrimary, fontSize = 12.sp) }, onClick = { showAddModMenu = false; onAddModifier(ModifierSpec.Twist(45f)) })
                    DropdownMenuItem(text = { Text("Shrinkwrap to Floor", color = palette.textPrimary, fontSize = 12.sp) }, onClick = { showAddModMenu = false; onAddModifier(ModifierSpec.ShrinkwrapFloor(0f)) })
                  }
                }
              }

              Spacer(Modifier.height(8.dp))
              StudioCompactButton(
                label = "Subdivide Smooth (Apply Now)",
                onClick = onSubdivideSmooth,
                icon = Icons.Default.Grid4x4,
                containerColor = palette.cardBg,
                contentColor = palette.secondaryAccent,
                modifier = Modifier.fillMaxWidth(),
                testTag = "btn_subdivide_smooth_now"
              )

              Spacer(Modifier.height(8.dp))
              if (selectedObject.modifiers.isEmpty()) {
                Text("No active modifiers", color = palette.textSecondary, fontSize = 12.sp)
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
              Text("Material & Shader", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
              Spacer(Modifier.height(6.dp))

              SectionHeader("Surface Shading & Normals")
              ToggleRow("Smooth Shading (Interpolated)", mat.smoothShading) {
                onToggleSmoothShading()
              }
              StudioCompactButton(
                label = "Recalculate Smooth Normals",
                onClick = onRecalculateSmoothNormals,
                icon = Icons.Default.BlurOn,
                containerColor = palette.cardBg,
                contentColor = palette.secondaryAccent,
                modifier = Modifier.fillMaxWidth(),
                testTag = "btn_recalc_smooth_normals"
              )

              Spacer(Modifier.height(8.dp))
              SectionHeader("Shader Type")
              Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                ShaderType.entries.forEach { st ->
                  val sel = mat.shaderType == st
                  Box(
                    modifier = Modifier
                      .clip(RoundedCornerShape(4.dp))
                      .background(if (sel) palette.accent else palette.cardBg)
                      .clickable {
                        val updatedAlpha = when (st) {
                          ShaderType.GLASS -> if (mat.alpha > 0.85f) 0.4f else mat.alpha
                          ShaderType.TRANSPARENT -> if (mat.alpha > 0.85f) 0.55f else mat.alpha
                          else -> 1.0f
                        }
                        onMaterialChange(mat.copy(shaderType = st, alpha = updatedAlpha, transmission = if (st == ShaderType.GLASS) 0.88f else mat.transmission), true)
                      }
                      .padding(horizontal = 8.dp, vertical = 6.dp)
                  ) {
                    Text(st.label, fontSize = 10.sp, color = if (sel) palette.textOnAccent else palette.textPrimary, fontWeight = FontWeight.SemiBold)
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
              val proceduralTex = TextureType.entries.filter { it != TextureType.CUSTOM_IMAGE }
              Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                proceduralTex.chunked(3).forEach { rowItems ->
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                  ) {
                    rowItems.forEach { t ->
                      val isTexSel = mat.textureType == t
                      Box(
                        modifier = Modifier
                          .weight(1f)
                          .clip(RoundedCornerShape(4.dp))
                          .background(if (isTexSel) palette.accent else palette.cardBg)
                          .clickable { onMaterialChange(mat.copy(textureType = t), true) }
                          .padding(vertical = 5.dp)
                          .testTag("tex_preset_${t.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                      ) {
                        Text(t.label, fontSize = 9.sp, color = if (isTexSel) palette.textOnAccent else palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                      }
                    }
                    repeat(3 - rowItems.size) {
                      Spacer(Modifier.weight(1f))
                    }
                  }
                }
              }

              Spacer(Modifier.height(6.dp))
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
              ) {
                OutlinedButton(
                  onClick = onPickImageTexture,
                  modifier = Modifier.weight(1f).height(34.dp).testTag("btn_pick_image_texture"),
                  contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                  colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.secondaryAccent)
                ) {
                  Icon(Icons.Default.Image, null, modifier = Modifier.size(14.dp))
                  Spacer(Modifier.width(4.dp))
                  Text(if (mat.textureType == TextureType.CUSTOM_IMAGE) "Change Image" else "Image Tex", fontSize = 10.sp, maxLines = 1)
                }
                OutlinedButton(
                  onClick = onOpenUvEditor,
                  modifier = Modifier.weight(1f).height(34.dp).testTag("btn_open_uv_editor"),
                  contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                  colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.accent)
                ) {
                  Icon(Icons.Default.Map, null, modifier = Modifier.size(14.dp))
                  Spacer(Modifier.width(4.dp))
                  Text("UV Editor", fontSize = 10.sp, maxLines = 1)
                }
              }

              if (mat.textureType != TextureType.NONE) {
                SliderRow("Texture Tiling", mat.textureScale, 1f, 12f, defaultValue = 1f) {
                  onMaterialChange(mat.copy(textureScale = it), false)
                }
                SliderRow("Bump Strength", mat.bumpStrength, 0f, 1f, defaultValue = 0f) {
                  onMaterialChange(mat.copy(bumpStrength = it), false)
                }
              }

              Spacer(Modifier.height(6.dp))
              SliderRow("Metallic", mat.metallic, 0f, 1f, defaultValue = 0f) { onMaterialChange(mat.copy(metallic = it), false) }
              SliderRow("Roughness", mat.roughness, 0.01f, 1f, defaultValue = 0.45f) { onMaterialChange(mat.copy(roughness = it), false) }
              SliderRow("Specular", mat.specular, 0f, 1f, defaultValue = 0.5f) { onMaterialChange(mat.copy(specular = it), false) }
              SliderRow("Subsurface (SSS)", mat.subsurface, 0f, 1f, defaultValue = 0f) { onMaterialChange(mat.copy(subsurface = it), false) }
              SliderRow("Anisotropy", mat.anisotropy, -0.9f, 0.9f, defaultValue = 0f) { onMaterialChange(mat.copy(anisotropy = it), false) }
              if (mat.shaderType == ShaderType.GLASS || mat.shaderType == ShaderType.TRANSPARENT || mat.shaderType == ShaderType.WATER) {
                SliderRow("IOR (Water 1.33 / Glass 1.5)", mat.ior, 1.0f, 2.4f, defaultValue = 1.5f) { onMaterialChange(mat.copy(ior = it), false) }
                SliderRow("Fresnel Strength", mat.fresnelStrength, 0f, 1.2f, defaultValue = 0.5f) { onMaterialChange(mat.copy(fresnelStrength = it), false) }
                SliderRow("Alpha / Opacity", mat.alpha, 0.05f, 1f, defaultValue = 1f) { onMaterialChange(mat.copy(alpha = it), false) }
              }
              if (mat.shaderType == ShaderType.WATER) {
                SliderRow("Water Caustics", mat.causticsStrength, 0f, 1.5f, defaultValue = 0.4f) { onMaterialChange(mat.copy(causticsStrength = it), false) }
              }
              if (mat.shaderType == ShaderType.SMOKE || mat.shaderType == ShaderType.VOLUME || mat.shaderType == ShaderType.FIRE) {
                SliderRow("Volume Density", mat.volumeDensity, 0.05f, 1.5f, defaultValue = 0.5f) { onMaterialChange(mat.copy(volumeDensity = it), false) }
              }
              SliderRow("Displacement", mat.displacementStrength, 0f, 1f, defaultValue = 0f) { onMaterialChange(mat.copy(displacementStrength = it), false) }
              SliderRow("Emission", mat.emissionStrength, 0f, 4f, defaultValue = 0f) {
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
                    val isMcSel = mat.matcap == mc
                    Box(
                      modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (isMcSel) palette.accent else palette.cardBg)
                        .clickable { onMaterialChange(mat.copy(matcap = mc), true) }
                        .padding(vertical = 5.dp),
                      contentAlignment = Alignment.Center
                    ) {
                      Text(mc.name.split("_").first(), fontSize = 9.sp, color = if (isMcSel) palette.textOnAccent else palette.textPrimary)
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
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              SectionHeader("Cameras (${sceneCameras.size})")
              Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(
                  onClick = onAddCamera,
                  contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                  modifier = Modifier.height(24.dp).testTag("btn_outliner_add_camera")
                ) { Text("+ Add", fontSize = 10.sp, color = palette.secondaryAccent) }
                TextButton(
                  onClick = onOpenCameraStudio,
                  contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                  modifier = Modifier.height(24.dp)
                ) { Text("Studio", fontSize = 10.sp, color = palette.accent) }
              }
            }
            Spacer(Modifier.height(4.dp))
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
              sceneCameras.forEach { cam ->
                val isCamActive = cam.id == activeCameraId
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (isCamActive) palette.cardBg else palette.darkBase.copy(alpha = 0.6f))
                    .clickable { onSelectCamera(cam.id) }
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                  ) {
                    Icon(
                      Icons.Default.Videocam,
                      contentDescription = "Camera",
                      tint = if (isCamActive) palette.accent else palette.textSecondary,
                      modifier = Modifier.size(15.dp)
                    )
                    Text(
                      cam.name,
                      color = palette.textPrimary,
                      fontSize = 11.sp,
                      fontWeight = if (isCamActive) FontWeight.Bold else FontWeight.Normal,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                      modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isCamActive) {
                      Surface(color = palette.accent, shape = RoundedCornerShape(3.dp)) {
                        Text("ACTIVE", fontSize = 8.sp, color = palette.textOnAccent, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp))
                      }
                    }
                  }
                  Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    IconButton(
                      onClick = {
                        onSelectCamera(cam.id)
                        onToggleCameraView()
                      },
                      modifier = Modifier.size(24.dp)
                    ) {
                      Icon(Icons.Default.CenterFocusStrong, "Toggle Camera View", tint = palette.secondaryAccent, modifier = Modifier.size(14.dp))
                    }
                    if (sceneCameras.size > 1) {
                      IconButton(
                        onClick = { onDeleteCamera(cam.id) },
                        modifier = Modifier.size(24.dp)
                      ) {
                        Icon(Icons.Default.Delete, "Delete Camera", tint = palette.danger, modifier = Modifier.size(14.dp))
                      }
                    }
                  }
                }
              }
            }

            Spacer(Modifier.height(10.dp))
            SectionHeader("Armature / Skeleton Rig")
            Spacer(Modifier.height(4.dp))
            if (armature != null) {
              Card(
                colors = CardDefaults.cardColors(containerColor = palette.cardBg),
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier.fillMaxWidth()
              ) {
                Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                  ) {
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(6.dp),
                      modifier = Modifier.weight(1f)
                    ) {
                      Icon(Icons.Default.Accessibility, null, tint = palette.secondaryAccent, modifier = Modifier.size(16.dp))
                      Column {
                        Text(armature.name, color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${armature.bones.size} bones", color = palette.textSecondary, fontSize = 10.sp)
                      }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                      IconButton(onClick = onToggleArmatureVisibility, modifier = Modifier.size(26.dp).testTag("btn_armature_visibility")) {
                        Icon(
                          if (armature.isVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                          "Toggle Armature Visibility",
                          tint = if (armature.isVisible) palette.secondaryAccent else palette.textMuted,
                          modifier = Modifier.size(15.dp)
                        )
                      }
                      IconButton(onClick = onToggleArmatureLock, modifier = Modifier.size(26.dp).testTag("btn_armature_lock")) {
                        Icon(
                          if (armature.isLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                          "Toggle Armature Lock",
                          tint = if (armature.isLocked) palette.warning else palette.textSecondary,
                          modifier = Modifier.size(15.dp)
                        )
                      }
                      IconButton(
                        onClick = {
                          renameArmatureText = armature.name
                          showRenameArmatureDialog = true
                        },
                        modifier = Modifier.size(26.dp)
                      ) {
                        Icon(Icons.Default.Edit, "Rename Armature", tint = palette.textSecondary, modifier = Modifier.size(14.dp))
                      }
                      IconButton(onClick = onRequestDeleteArmature, modifier = Modifier.size(26.dp).testTag("btn_delete_armature")) {
                        Icon(Icons.Default.Delete, "Delete Armature", tint = palette.danger, modifier = Modifier.size(15.dp))
                      }
                    }
                  }

                  val ov = worldSettings.overlays
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Text("Show Bones", color = palette.textSecondary, fontSize = 10.sp)
                    Switch(
                      checked = ov.showBones && ov.showArmature,
                      onCheckedChange = { checked ->
                        onUpdateWorldSettings(
                          worldSettings.copy(
                            overlays = ov.copy(
                              showArmature = if (checked) true else ov.showArmature,
                              showBones = checked
                            )
                          )
                        )
                      },
                      modifier = Modifier.testTag("switch_show_bones")
                    )
                  }
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Text("Show Joints", color = palette.textSecondary, fontSize = 10.sp)
                    Switch(
                      checked = ov.showJointPoints && ov.showArmature,
                      onCheckedChange = { checked ->
                        onUpdateWorldSettings(
                          worldSettings.copy(
                            overlays = ov.copy(
                              showArmature = if (checked) true else ov.showArmature,
                              showJointPoints = checked
                            )
                          )
                        )
                      },
                      modifier = Modifier.testTag("switch_show_joints")
                    )
                  }

                  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Bone Hierarchy (${armature.bones.size})", color = palette.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                    if (selectedBoneId != null) {
                      TextButton(
                        onClick = onClearRigSelection,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                        modifier = Modifier.height(22.dp)
                      ) { Text("Clear Sel", fontSize = 9.sp, color = palette.accent) }
                    }
                  }

                  val boneTree = remember(armature.bones, armature.bones.size) {
                    buildBoneTreeEntries(armature.bones)
                  }
                  Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.testTag("bone_hierarchy_list")) {
                    boneTree.forEach { (bone, depth) ->
                      val isBoneSel = bone.id == selectedBoneId || (selectedBoneId == null && bone.isSelected)
                      Row(
                        modifier = Modifier
                          .fillMaxWidth()
                          .padding(start = (depth * 10).coerceAtMost(48).dp)
                          .clip(RoundedCornerShape(4.dp))
                          .background(if (isBoneSel) palette.accent.copy(alpha = 0.25f) else palette.darkBase.copy(alpha = 0.55f))
                          .clickable(enabled = !armature.isLocked) { onSelectBone(bone.id) }
                          .padding(horizontal = 6.dp, vertical = 4.dp)
                          .testTag("bone_tree_item_${bone.id}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                      ) {
                        Text(
                          text = if (depth > 0) "└ ${bone.name}" else bone.name,
                          color = if (isBoneSel) palette.accent else palette.textPrimary,
                          fontSize = 10.sp,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                          modifier = Modifier.weight(1f)
                        )
                        Text(
                          "${bone.rotation.x.toInt()}°,${bone.rotation.y.toInt()}°,${bone.rotation.z.toInt()}°",
                          color = palette.textMuted,
                          fontSize = 8.sp
                        )
                      }
                    }
                  }

                  val activeBone = armature.bones.firstOrNull { it.id == selectedBoneId }
                    ?: armature.bones.firstOrNull { it.isSelected }
                  if (activeBone != null && !armature.isLocked) {
                    var bRotX by remember(activeBone.id, activeBone.rotation) { mutableFloatStateOf(activeBone.rotation.x) }
                    var bRotY by remember(activeBone.id, activeBone.rotation) { mutableFloatStateOf(activeBone.rotation.y) }
                    var bRotZ by remember(activeBone.id, activeBone.rotation) { mutableFloatStateOf(activeBone.rotation.z) }
                    val isRootBone = activeBone.parentId == null
                    val currentOffset = if (isRootBone) armature.rootOffset else activeBone.localOffset
                    var bOffX by remember(activeBone.id, currentOffset) { mutableFloatStateOf(currentOffset.x) }
                    var bOffY by remember(activeBone.id, currentOffset) { mutableFloatStateOf(currentOffset.y) }
                    var bOffZ by remember(activeBone.id, currentOffset) { mutableFloatStateOf(currentOffset.z) }

                    HorizontalDivider(color = palette.border)
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.SpaceBetween,
                      verticalAlignment = Alignment.CenterVertically
                    ) {
                      Text("Pose: ${activeBone.name}", color = palette.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.weight(1f))
                      TextButton(
                        onClick = {
                          onBeginBoneTransform()
                          bRotX = 0f; bRotY = 0f; bRotZ = 0f
                          bOffX = 0f; bOffY = 0f; bOffZ = 0f
                          if (isRootBone) {
                            onBoneTransformChange(activeBone.id, Vec3.ZERO, null, Vec3.ZERO)
                          } else {
                            onBoneTransformChange(activeBone.id, Vec3.ZERO, Vec3.ZERO, null)
                          }
                          onEndBoneTransform()
                        },
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                        modifier = Modifier.height(22.dp)
                      ) { Text("Zero", fontSize = 9.sp, color = palette.secondaryAccent) }
                      TextButton(
                        onClick = onResetArmaturePose,
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                        modifier = Modifier.height(22.dp)
                      ) { Text("Reset All", fontSize = 9.sp, color = palette.danger) }
                    }
                    PrecisionSliderField(
                      label = "Rotate X",
                      value = bRotX,
                      range = -160f..160f,
                      unit = "°",
                      decimals = 0,
                      defaultValue = 0f,
                      onValueChange = {
                        bRotX = it
                        onBoneTransformChange(activeBone.id, Vec3(it, bRotY, bRotZ), null, null)
                      },
                      onChangeStarted = onBeginBoneTransform,
                      onChangeFinished = onEndBoneTransform,
                      testTagPrefix = "prop_bone_rot_x"
                    )
                    PrecisionSliderField(
                      label = "Twist Y",
                      value = bRotY,
                      range = -160f..160f,
                      unit = "°",
                      decimals = 0,
                      defaultValue = 0f,
                      onValueChange = {
                        bRotY = it
                        onBoneTransformChange(activeBone.id, Vec3(bRotX, it, bRotZ), null, null)
                      },
                      onChangeStarted = onBeginBoneTransform,
                      onChangeFinished = onEndBoneTransform,
                      testTagPrefix = "prop_bone_rot_y"
                    )
                    PrecisionSliderField(
                      label = "Bend Z",
                      value = bRotZ,
                      range = -160f..160f,
                      unit = "°",
                      decimals = 0,
                      defaultValue = 0f,
                      onValueChange = {
                        bRotZ = it
                        onBoneTransformChange(activeBone.id, Vec3(bRotX, bRotY, it), null, null)
                      },
                      onChangeStarted = onBeginBoneTransform,
                      onChangeFinished = onEndBoneTransform,
                      testTagPrefix = "prop_bone_rot_z"
                    )
                    PrecisionSliderField(
                      label = if (isRootBone) "Root Move X" else "Offset X",
                      value = bOffX,
                      range = -2f..2f,
                      unit = "m",
                      decimals = 2,
                      defaultValue = 0f,
                      onValueChange = {
                        bOffX = it
                        val nextOff = Vec3(it, bOffY, bOffZ)
                        if (isRootBone) onBoneTransformChange(activeBone.id, null, null, nextOff)
                        else onBoneTransformChange(activeBone.id, null, nextOff, null)
                      },
                      onChangeStarted = onBeginBoneTransform,
                      onChangeFinished = onEndBoneTransform,
                      testTagPrefix = "prop_bone_off_x"
                    )
                    PrecisionSliderField(
                      label = if (isRootBone) "Root Move Y" else "Offset Y",
                      value = bOffY,
                      range = -2f..2f,
                      unit = "m",
                      decimals = 2,
                      defaultValue = 0f,
                      onValueChange = {
                        bOffY = it
                        val nextOff = Vec3(bOffX, it, bOffZ)
                        if (isRootBone) onBoneTransformChange(activeBone.id, null, null, nextOff)
                        else onBoneTransformChange(activeBone.id, null, nextOff, null)
                      },
                      onChangeStarted = onBeginBoneTransform,
                      onChangeFinished = onEndBoneTransform,
                      testTagPrefix = "prop_bone_off_y"
                    )
                    PrecisionSliderField(
                      label = if (isRootBone) "Root Move Z" else "Offset Z",
                      value = bOffZ,
                      range = -2f..2f,
                      unit = "m",
                      decimals = 2,
                      defaultValue = 0f,
                      onValueChange = {
                        bOffZ = it
                        val nextOff = Vec3(bOffX, bOffY, it)
                        if (isRootBone) onBoneTransformChange(activeBone.id, null, null, nextOff)
                        else onBoneTransformChange(activeBone.id, null, nextOff, null)
                      },
                      onChangeStarted = onBeginBoneTransform,
                      onChangeFinished = onEndBoneTransform,
                      testTagPrefix = "prop_bone_off_z"
                    )
                  }
                }
              }
            } else {
              Card(
                colors = CardDefaults.cardColors(containerColor = palette.darkBase),
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier.fillMaxWidth()
              ) {
                Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                  Text("No Armature in scene", color = palette.textMuted, fontSize = 11.sp)
                  Button(
                    onClick = onCreateArmature,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.secondaryAccent),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.fillMaxWidth().height(30.dp).testTag("btn_create_armature")
                  ) {
                    Icon(Icons.Default.Accessibility, null, tint = palette.textOnAccent, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Create Humanoid Rig", fontSize = 11.sp, color = palette.textOnAccent, fontWeight = FontWeight.Bold)
                  }
                }
              }
            }

            Spacer(Modifier.height(10.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text("Scene Collection (${allObjects.size})", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
              if (selectedObject != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                  IconButton(
                    onClick = { onReorderObject(selectedObject, -1) },
                    modifier = Modifier.size(26.dp).testTag("btn_layer_move_up")
                  ) {
                    Icon(Icons.Default.KeyboardArrowUp, "Move Layer Up", tint = palette.textSecondary, modifier = Modifier.size(16.dp))
                  }
                  IconButton(
                    onClick = { onReorderObject(selectedObject, 1) },
                    modifier = Modifier.size(26.dp).testTag("btn_layer_move_down")
                  ) {
                    Icon(Icons.Default.KeyboardArrowDown, "Move Layer Down", tint = palette.textSecondary, modifier = Modifier.size(16.dp))
                  }
                  IconButton(
                    onClick = { onDuplicateObject(selectedObject) },
                    modifier = Modifier.size(26.dp).testTag("btn_layer_duplicate")
                  ) {
                    Icon(Icons.Default.ContentCopy, "Duplicate Layer", tint = palette.secondaryAccent, modifier = Modifier.size(14.dp))
                  }
                  val isGrouped = selectedObject.parentId != null || allObjects.any { it.parentId == selectedObject.id }
                  IconButton(
                    onClick = {
                      if (isGrouped) onUngroupObject(selectedObject) else onGroupObject(selectedObject)
                    },
                    modifier = Modifier.size(26.dp).testTag("btn_layer_group_toggle")
                  ) {
                    Icon(
                      if (isGrouped) Icons.Default.LinkOff else Icons.Default.CreateNewFolder,
                      if (isGrouped) "Ungroup Layer" else "Group Layer",
                      tint = if (isGrouped) palette.warning else palette.accent,
                      modifier = Modifier.size(15.dp)
                    )
                  }
                }
              }
            }
            Spacer(Modifier.height(6.dp))
          }

          items(allObjects, key = { it.id }) { obj ->
            val isSelected = (obj.id == selectedObject?.id)
            val isChildLayer = obj.parentId != null
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(start = if (isChildLayer) 14.dp else 0.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(if (isSelected) palette.cardBg else Color.Transparent)
                .clickable { onSelectObject(obj) }
                .padding(horizontal = 6.dp, vertical = 5.dp)
                .testTag("layer_item_${obj.id}"),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.weight(1f)
              ) {
                val icon = when (obj.type) {
                  ObjectType.MESH -> Icons.Default.Category
                  ObjectType.LIGHT -> Icons.Default.Lightbulb
                  ObjectType.CAMERA -> Icons.Default.Videocam
                  ObjectType.ARMATURE -> Icons.Default.Accessibility
                }
                Icon(icon, null, tint = if (isSelected) palette.accent else palette.textSecondary, modifier = Modifier.size(15.dp))
                Text(
                  text = if (isChildLayer) "└ ${obj.name}" else obj.name,
                  color = if (obj.isLocked) palette.textMuted else palette.textPrimary,
                  fontSize = 11.sp,
                  fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
              }

              Row(horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                IconButton(
                  onClick = {
                    renameObjectTarget = obj
                    renameObjectText = obj.name
                  },
                  modifier = Modifier.size(24.dp).testTag("btn_rename_obj_${obj.id}")
                ) {
                  Icon(Icons.Default.Edit, "Rename Layer", tint = palette.textSecondary, modifier = Modifier.size(13.dp))
                }
                IconButton(
                  onClick = { onToggleObjectLock(obj) },
                  modifier = Modifier.size(24.dp).testTag("btn_lock_obj_${obj.id}")
                ) {
                  Icon(
                    if (obj.isLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                    "Toggle Lock",
                    tint = if (obj.isLocked) palette.warning else palette.textSecondary,
                    modifier = Modifier.size(13.dp)
                  )
                }
                IconButton(onClick = { onToggleVisibility(obj) }, modifier = Modifier.size(24.dp).testTag("btn_vis_obj_${obj.id}")) {
                  Icon(if (obj.isVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff, "Visibility", tint = palette.textSecondary, modifier = Modifier.size(14.dp))
                }
                IconButton(onClick = { onDeleteObject(obj) }, modifier = Modifier.size(24.dp).testTag("btn_delete_obj_${obj.id}")) {
                  Icon(Icons.Default.Delete, "Delete", tint = palette.danger, modifier = Modifier.size(14.dp))
                }
              }
            }
          }
        }

        PropertyTab.PHYSICS -> {
          item {
            if (selectedObject != null && selectedObject.type == ObjectType.MESH) {
              Text("Physics Properties", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
              Text(selectedObject.name, color = palette.accent, fontSize = 12.sp)
              Spacer(Modifier.height(8.dp))

              val body = multiRigidWorld?.bodies?.get(selectedObject.id)
              val currentRole = body?.role ?: BodyMotionRole.ACTIVE
              val currentMass = body?.mass ?: 2.0f
              val currentFriction = body?.friction ?: 0.45f
              val currentRestitution = body?.restitution ?: 0.6f

              SectionHeader("Collision & Motion Role")
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                BodyMotionRole.entries.forEach { role ->
                  val isSelected = currentRole == role
                  Button(
                    onClick = { onSetBodyRole(selectedObject, role) },
                    colors = ButtonDefaults.buttonColors(
                      containerColor = if (isSelected) palette.accent else palette.cardBg
                    ),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                    modifier = Modifier.weight(1f).height(30.dp)
                  ) {
                    Text(
                      role.label.substringBefore(' '),
                      fontSize = 9.sp,
                      color = if (isSelected) palette.textOnAccent else palette.textPrimary
                    )
                  }
                }
              }

              Spacer(Modifier.height(8.dp))
              SectionHeader("Physical Parameters")

              SliderRow("Mass", currentMass, 0.1f, 50f, unit = "kg", decimals = 1, defaultValue = 2.0f, testTagPrefix = "prop_phys_mass") { newMass ->
                onUpdateBodyPhysics(selectedObject.id, newMass, currentFriction, currentRestitution)
              }
              SliderRow("Friction", currentFriction, 0.0f, 1.0f, decimals = 2, defaultValue = 0.45f, testTagPrefix = "prop_phys_friction") { newFriction ->
                onUpdateBodyPhysics(selectedObject.id, currentMass, newFriction, currentRestitution)
              }
              SliderRow("Restitution (Bounce)", currentRestitution, 0.0f, 1.0f, decimals = 2, defaultValue = 0.6f, testTagPrefix = "prop_phys_bounce") { newBounce ->
                onUpdateBodyPhysics(selectedObject.id, currentMass, currentFriction, newBounce)
              }

              Spacer(Modifier.height(8.dp))
              SectionHeader("Impulse / Force Injection")
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Button(
                  onClick = { onApplyImpulse(selectedObject, Vec3(0f, 6.5f, 0f)) },
                  colors = ButtonDefaults.buttonColors(containerColor = palette.cardBg),
                  contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                  modifier = Modifier.weight(1f).height(28.dp)
                ) {
                  Text("Jump (+Y)", fontSize = 9.sp, color = palette.positive)
                }
                Button(
                  onClick = { onApplyImpulse(selectedObject, Vec3(0f, 0f, 5.0f)) },
                  colors = ButtonDefaults.buttonColors(containerColor = palette.cardBg),
                  contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                  modifier = Modifier.weight(1f).height(28.dp)
                ) {
                  Text("Push (+Z)", fontSize = 9.sp, color = palette.secondaryAccent)
                }
                Button(
                  onClick = { onApplyImpulse(selectedObject, Vec3(4.0f, 2.0f, 0f)) },
                  colors = ButtonDefaults.buttonColors(containerColor = palette.cardBg),
                  contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                  modifier = Modifier.weight(1f).height(28.dp)
                ) {
                  Text("Kick (+X)", fontSize = 9.sp, color = palette.accent)
                }
              }

              Spacer(Modifier.height(10.dp))
              if (isClothActive || selectedObject.name.contains("cloth", ignoreCase = true)) {
                SectionHeader("Cloth Simulation")
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  OutlinedButton(
                    onClick = onResetCloth,
                    modifier = Modifier.weight(1f).height(32.dp).testTag("btn_prop_reset_cloth"),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.secondaryAccent)
                  ) {
                    Text("Reset Cloth", fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                  }
                  OutlinedButton(
                    onClick = onRemoveCloth,
                    modifier = Modifier.weight(1f).height(32.dp).testTag("btn_prop_remove_cloth"),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.danger)
                  ) {
                    Text("Remove Cloth", fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                  }
                }
                Spacer(Modifier.height(8.dp))
              }
              Button(
                onClick = onOpenPhysicsStudio,
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.textOnAccent),
                modifier = Modifier.fillMaxWidth().height(32.dp)
              ) {
                Icon(Icons.Default.Science, null, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(6.dp))
                Text("Open Physics Studio & Bake", fontSize = 11.sp)
              }
            } else {
              EmptySelectionText()
            }
          }
        }

        PropertyTab.WORLD -> {
          item {
            Text("World, HDRI & Performance", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))

            SectionHeader("HDRI Environment")
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
              HdriPreset.entries.forEach { preset ->
                val sel = worldSettings.hdriPreset == preset
                Box(
                  modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (sel) palette.accent else palette.cardBg)
                    .clickable { onUpdateWorldSettings(worldSettings.copy(hdriPreset = preset)) }
                    .padding(horizontal = 8.dp, vertical = 5.dp)
                ) {
                  Text(preset.label, color = if (sel) palette.textOnAccent else palette.textPrimary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                }
              }
            }

            Spacer(Modifier.height(8.dp))
            SectionHeader("VFX Render Quality (7 Tiers)")
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
              VfxQualityTier.entries.forEach { tier ->
                val selected = worldSettings.vfxQualityTier == tier
                Box(
                  modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (selected) palette.accent else palette.cardBg)
                    .clickable {
                      onUpdateWorldSettings(
                        worldSettings.copy(
                          vfxQualityTier = tier,
                          vfxRenderConfig = VfxRenderConfig.forTier(tier, worldSettings.lowMemoryMode)
                        )
                      )
                    }
                    .padding(horizontal = 8.dp, vertical = 5.dp)
                ) {
                  Text(tier.label, color = if (selected) palette.textOnAccent else palette.textPrimary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                }
              }
            }

            Spacer(Modifier.height(8.dp))
            SectionHeader("Viewport Quality Preset")
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
              ViewportQualityPreset.entries.forEach { preset ->
                StudioActionChip(
                  label = preset.label,
                  selected = worldSettings.viewportQualityPreset == preset,
                  onClick = { onApplyViewportQualityPreset(preset) },
                  testTag = "chip_viewport_quality_${preset.name.lowercase()}"
                )
              }
            }

            Spacer(Modifier.height(6.dp))
            ToggleRow("Anti-Aliasing (Smooth Edges)", worldSettings.antiAliasingEnabled) {
              onUpdateWorldSettings(worldSettings.copy(antiAliasingEnabled = it))
            }
            SliderRow(
              label = "LOD Detail Bias (-1..+1)",
              value = worldSettings.lodBias,
              min = -1f,
              max = 1f,
              decimals = 2,
              defaultValue = 0f,
              testTagPrefix = "prop_world_lod"
            ) {
              onUpdateWorldSettings(worldSettings.copy(lodBias = it))
            }

            SectionHeader("Default Primitive Segments")
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
              listOf(16, 32, 64, 96, 128).forEach { segs ->
                StudioActionChip(
                  label = "$segs",
                  selected = worldSettings.defaultPrimitiveSegments == segs,
                  onClick = {
                    onUpdateWorldSettings(
                      worldSettings.copy(
                        defaultPrimitiveSegments = segs,
                        defaultSphereRings = (segs / 2).coerceIn(8, 128)
                      )
                    )
                  }
                )
              }
            }

            Spacer(Modifier.height(8.dp))
            SectionHeader("Viewport Performance Mode")
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
              QualityMode.entries.forEach { mode ->
                val selected = worldSettings.qualityMode == mode
                Box(
                  modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (selected) palette.accent else palette.cardBg)
                    .clickable { onUpdateWorldSettings(worldSettings.copy(qualityMode = mode)) }
                    .padding(horizontal = 8.dp, vertical = 5.dp)
                ) {
                  Text(mode.label, color = if (selected) palette.textOnAccent else palette.textPrimary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                }
              }
            }

            Spacer(Modifier.height(8.dp))
            SectionHeader("Lighting & Post-Process")
            SliderRow(
              label = "Ambient Light",
              value = worldSettings.ambientIntensity,
              min = 0.05f,
              max = 0.8f,
              decimals = 2,
              defaultValue = 0.34f,
              testTagPrefix = "prop_world_ambient"
            ) {
              onUpdateWorldSettings(worldSettings.copy(ambientIntensity = it))
            }
            ToggleRow("Ground Shadows", worldSettings.shadowsEnabled) { onUpdateWorldSettings(worldSettings.copy(shadowsEnabled = it)) }
            ToggleRow("Ambient Occlusion (AO)", worldSettings.aoEnabled) { onUpdateWorldSettings(worldSettings.copy(aoEnabled = it)) }
            ToggleRow("Depth of Field (Render)", worldSettings.dofEnabled) { onUpdateWorldSettings(worldSettings.copy(dofEnabled = it)) }
            ToggleRow("Motion Blur (Render)", worldSettings.motionBlurEnabled) { onUpdateWorldSettings(worldSettings.copy(motionBlurEnabled = it)) }
            ToggleRow("Low Memory Mode", worldSettings.lowMemoryMode) { onUpdateWorldSettings(worldSettings.copy(lowMemoryMode = it)) }
            ToggleRow("Show Floor Grid", worldSettings.showGrid) { onUpdateWorldSettings(worldSettings.copy(showGrid = it)) }
            ToggleRow("Ortho Vertical Grid", worldSettings.gridShowOrtho) { onUpdateWorldSettings(worldSettings.copy(gridShowOrtho = it)) }
            ToggleRow("Grid Snapping (Move)", worldSettings.gridSnappingEnabled) { onUpdateWorldSettings(worldSettings.copy(gridSnappingEnabled = it)) }
            ToggleRow("Ground Plane Hint", worldSettings.showGroundPlane) { onUpdateWorldSettings(worldSettings.copy(showGroundPlane = it)) }

            Spacer(Modifier.height(6.dp))
            SectionHeader("Grid Style & Floor Texture")
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
              GridStyle.entries.forEach { gs ->
                StudioActionChip(
                  label = gs.label,
                  selected = worldSettings.gridStyle == gs,
                  onClick = { onUpdateWorldSettings(worldSettings.copy(gridStyle = gs, showGrid = true)) },
                  testTag = "prop_grid_style_${gs.name.lowercase()}"
                )
              }
            }
            Spacer(Modifier.height(6.dp))
            OutlinedButton(
              onClick = onPickFloorTexture,
              modifier = Modifier.fillMaxWidth().height(34.dp).testTag("btn_pick_floor_texture"),
              contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
              colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.secondaryAccent)
            ) {
              Icon(Icons.Default.Image, null, modifier = Modifier.size(14.dp))
              Spacer(Modifier.width(6.dp))
              Text(
                if (worldSettings.customFloorTextureId.isNullOrBlank()) "Pick Floor Image" else "Change Floor Image",
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold
              )
            }
            if (worldSettings.gridStyle == GridStyle.CUSTOM_TEXTURE || !worldSettings.customFloorTextureId.isNullOrBlank()) {
              SliderRow(
                label = "Floor Tex Scale",
                value = worldSettings.floorTextureScale,
                min = 0.25f,
                max = 6f,
                decimals = 2,
                defaultValue = 1f,
                testTagPrefix = "prop_floor_tex_scale"
              ) {
                onUpdateWorldSettings(worldSettings.copy(floorTextureScale = it))
              }
              SliderRow(
                label = "Floor Tex Opacity",
                value = worldSettings.floorTextureOpacity,
                min = 0.1f,
                max = 1f,
                decimals = 2,
                defaultValue = 0.72f,
                testTagPrefix = "prop_floor_tex_opacity"
              ) {
                onUpdateWorldSettings(worldSettings.copy(floorTextureOpacity = it))
              }
            }

            Spacer(Modifier.height(8.dp))
            SectionHeader("Viewport Overlays")
            val ov = worldSettings.overlays
            ToggleRow("Show Armature", ov.showArmature) { onUpdateWorldSettings(worldSettings.copy(overlays = ov.copy(showArmature = it))) }
            ToggleRow("Show Bones", ov.showBones) { onUpdateWorldSettings(worldSettings.copy(overlays = ov.copy(showBones = it))) }
            ToggleRow("Show Joint Points", ov.showJointPoints) { onUpdateWorldSettings(worldSettings.copy(overlays = ov.copy(showJointPoints = it))) }
            ToggleRow("Selection Outline", ov.showSelectionOutline) { onUpdateWorldSettings(worldSettings.copy(overlays = ov.copy(showSelectionOutline = it))) }
            ToggleRow("Transform Gizmo", ov.showTransformGizmo) { onUpdateWorldSettings(worldSettings.copy(overlays = ov.copy(showTransformGizmo = it))) }
            ToggleRow("Camera Frustums", ov.showCameraObjects) { onUpdateWorldSettings(worldSettings.copy(overlays = ov.copy(showCameraObjects = it))) }
            ToggleRow("Camera Guides", ov.showCameraGuides) { onUpdateWorldSettings(worldSettings.copy(overlays = ov.copy(showCameraGuides = it))) }
            ToggleRow("Debug Wire Helpers", ov.showDebugObjects) { onUpdateWorldSettings(worldSettings.copy(overlays = ov.copy(showDebugObjects = it))) }

            Spacer(Modifier.height(8.dp))
            SectionHeader("Performance & Storage")
            Card(
              colors = CardDefaults.cardColors(containerColor = palette.darkBase),
              shape = RoundedCornerShape(6.dp),
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Render Time: ${"%.1f".format(performanceStats.frameTimeMs)} ms (${performanceStats.activeLodLabel})", color = palette.textSecondary, fontSize = 10.sp)
                Text("Heap RAM: ${performanceStats.usedHeapMb} / ${performanceStats.maxHeapMb} MB", color = palette.textSecondary, fontSize = 10.sp)
                if (storageStats != null) {
                  Text("Projects: ${"%.2f".format(storageStats.projectsUsedMb)} MB | Packs: ${"%.2f".format(storageStats.assetCacheUsedMb)} MB", color = palette.secondaryAccent, fontSize = 10.sp)
                  Text("Device Free: ${"%.1f".format(storageStats.deviceAvailableGb)} GB / ${"%.1f".format(storageStats.deviceTotalGb)} GB", color = palette.positive, fontSize = 10.sp)
                }
              }
            }

            Spacer(Modifier.height(8.dp))
            OutlinedButton(
              onClick = onTrimMemory,
              modifier = Modifier.fillMaxWidth().height(32.dp),
              colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.accent)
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

  if (showRenameArmatureDialog) {
    AlertDialog(
      onDismissRequest = { showRenameArmatureDialog = false },
      title = { Text("Rename Armature", color = palette.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold) },
      text = {
        OutlinedTextField(
          value = renameArmatureText,
          onValueChange = { renameArmatureText = it },
          label = { Text("Armature Name", color = palette.textSecondary) },
          singleLine = true,
          colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = palette.textPrimary,
            unfocusedTextColor = palette.textPrimary,
            focusedBorderColor = palette.accent,
            unfocusedBorderColor = palette.border
          ),
          modifier = Modifier.fillMaxWidth()
        )
      },
      confirmButton = {
        Button(
          onClick = {
            onRenameArmature(renameArmatureText)
            showRenameArmatureDialog = false
          },
          colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.textOnAccent)
        ) { Text("Save") }
      },
      dismissButton = {
        TextButton(onClick = { showRenameArmatureDialog = false }) { Text("Cancel", color = palette.textSecondary) }
      },
      containerColor = palette.panelSurface
    )
  }

  val targetRename = renameObjectTarget
  if (targetRename != null) {
    AlertDialog(
      onDismissRequest = { renameObjectTarget = null },
      title = { Text("Rename Layer", color = palette.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold) },
      text = {
        OutlinedTextField(
          value = renameObjectText,
          onValueChange = { renameObjectText = it },
          label = { Text("Layer Name", color = palette.textSecondary) },
          singleLine = true,
          colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = palette.textPrimary,
            unfocusedTextColor = palette.textPrimary,
            focusedBorderColor = palette.accent,
            unfocusedBorderColor = palette.border
          ),
          modifier = Modifier.fillMaxWidth().testTag("input_rename_layer")
        )
      },
      confirmButton = {
        Button(
          onClick = {
            onRenameObject(targetRename, renameObjectText)
            renameObjectTarget = null
          },
          colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.textOnAccent),
          modifier = Modifier.testTag("btn_confirm_rename_layer")
        ) { Text("Save") }
      },
      dismissButton = {
        TextButton(onClick = { renameObjectTarget = null }) { Text("Cancel", color = palette.textSecondary) }
      },
      containerColor = palette.panelSurface
    )
  }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
  val palette = LocalStudioPalette.current
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically
  ) {
    Text(label, color = palette.textPrimary, fontSize = 11.sp)
    Switch(
      checked = checked,
      onCheckedChange = onChange,
      colors = SwitchDefaults.colors(checkedThumbColor = palette.textOnAccent, checkedTrackColor = palette.accent)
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
  val palette = LocalStudioPalette.current
  IconButton(
    onClick = onClick,
    modifier = Modifier
      .size(34.dp)
      .clip(RoundedCornerShape(6.dp))
      .background(if (isSelected) palette.accent.copy(alpha = 0.24f) else palette.cardBg.copy(alpha = 0.7f))
  ) {
    Icon(
      icon,
      contentDescription = label,
      tint = if (isSelected) palette.accent else palette.textPrimary,
      modifier = Modifier.size(18.dp)
    )
  }
}

@Composable
private fun SectionHeader(title: String) {
  val palette = LocalStudioPalette.current
  Text(title, color = palette.accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun CoordinateRow(
  axis: String,
  value: Float,
  axisColor: Color,
  min: Float = -10f,
  max: Float = 10f,
  unit: String = "",
  decimals: Int = 2,
  defaultValue: Float? = null,
  testTagPrefix: String? = null,
  onStart: () -> Unit,
  onChange: (Float) -> Unit,
  onFinish: () -> Unit
) {
  PrecisionSliderField(
    label = axis,
    value = value,
    range = min..max,
    onValueChange = onChange,
    unit = unit,
    decimals = decimals,
    defaultValue = defaultValue,
    accentColor = axisColor,
    onChangeStarted = onStart,
    onChangeFinished = onFinish,
    testTagPrefix = testTagPrefix,
    modifier = Modifier.padding(vertical = 2.dp)
  )
}

@Composable
private fun SliderRow(
  label: String,
  value: Float,
  min: Float,
  max: Float,
  unit: String = "",
  decimals: Int = 2,
  defaultValue: Float? = null,
  testTagPrefix: String? = null,
  onChange: (Float) -> Unit
) {
  PrecisionSliderField(
    label = label,
    value = value,
    range = min..max,
    onValueChange = onChange,
    unit = unit,
    decimals = decimals,
    defaultValue = defaultValue,
    testTagPrefix = testTagPrefix,
    modifier = Modifier.padding(vertical = 2.dp)
  )
}

@Composable
private fun ModifierCard(
  modifier: ModifierSpec,
  onApply: () -> Unit,
  onRemove: () -> Unit
) {
  val palette = LocalStudioPalette.current
  Card(
    modifier = Modifier.fillMaxWidth(),
    colors = CardDefaults.cardColors(containerColor = palette.cardBg),
    shape = RoundedCornerShape(6.dp)
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween
    ) {
      Column {
        Text(modifier.name, color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        val details = when (modifier) {
          is ModifierSpec.Mirror -> "Axis: ${modifier.axis}"
          is ModifierSpec.Array -> "Count: ${modifier.count}"
          is ModifierSpec.Solidify -> "Thickness: ${modifier.thickness}"
          is ModifierSpec.Subdivide -> "Levels: ${modifier.levels} (${if (modifier.smooth) "Smooth" else "Simple"})"
          is ModifierSpec.Decimate -> "Ratio: ${modifier.ratio}"
          is ModifierSpec.Bevel -> "Width: ${modifier.width}"
          is ModifierSpec.Wireframe -> "Inset: ${modifier.inset}"
          is ModifierSpec.Twist -> "Angle: ${modifier.angleDeg}°"
          is ModifierSpec.ShrinkwrapFloor -> "Floor Y: ${modifier.groundY}"
        }
        Text(details, color = palette.textSecondary, fontSize = 10.sp)
      }

      Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Button(
          onClick = onApply,
          colors = ButtonDefaults.buttonColors(containerColor = palette.positive, contentColor = palette.textOnAccent),
          contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
          modifier = Modifier.height(26.dp)
        ) { Text("Apply", fontSize = 10.sp) }
        IconButton(onClick = onRemove, modifier = Modifier.size(26.dp)) {
          Icon(Icons.Default.Close, "Remove", tint = palette.danger, modifier = Modifier.size(14.dp))
        }
      }
    }
  }
}

@Composable
private fun EmptySelectionText() {
  val palette = LocalStudioPalette.current
  Text("No object selected.\nTap an object in the viewport or Outliner.", color = palette.textMuted, fontSize = 12.sp)
}

internal fun buildBoneTreeEntries(bones: List<Bone>): List<Pair<Bone, Int>> {
  if (bones.isEmpty()) return emptyList()
  val idSet = bones.mapTo(HashSet(bones.size)) { it.id }
  val childrenMap = LinkedHashMap<String?, MutableList<Bone>>()
  for (b in bones) {
    val parentKey = b.parentId?.takeIf { it in idSet && it != b.id }
    childrenMap.getOrPut(parentKey) { mutableListOf() }.add(b)
  }
  val result = ArrayList<Pair<Bone, Int>>(bones.size)
  val visited = HashSet<String>(bones.size)
  fun walk(parentId: String?, depth: Int) {
    val kids = childrenMap[parentId] ?: return
    for (b in kids) {
      if (!visited.add(b.id)) continue
      result.add(b to depth)
      walk(b.id, depth + 1)
    }
  }
  walk(null, 0)
  // Fallback for any disconnected/cyclic bones
  for (b in bones) {
    if (visited.add(b.id)) {
      result.add(b to 0)
    }
  }
  return result
}

