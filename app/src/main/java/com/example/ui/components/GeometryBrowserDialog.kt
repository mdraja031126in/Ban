package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.engine.Camera3D
import com.example.engine.Transform3D
import com.example.engine.geometry.MeshRenderOptions
import com.example.engine.geometry.MeshRenderStyle
import com.example.engine.geometry.MeshRenderer
import com.example.engine.geometry.PrimitiveFactory
import com.example.engine.geometry.PrimitiveParameters
import com.example.engine.geometry.PrimitiveType
import com.example.model3d.Vec3
import com.example.ui.theme.*
import com.example.viewmodel.StudioViewModel

data class GeoItem(val id: String, val label: String, val category: String)

@Composable
fun GeometryBrowserDialog(
  viewModel: StudioViewModel,
  initialCategory: String = "Core Engine",
  onOpenCharacterLibrary: () -> Unit = {},
  onOpenCharacterStudio: () -> Unit = {},
  onDismiss: () -> Unit
) {
  var selectedCategory by remember(initialCategory) { mutableStateOf(initialCategory) }
  var coreType by remember { mutableStateOf(PrimitiveType.CUBE) }
  var coreParams by remember { mutableStateOf(PrimitiveParameters()) }
  var coreRotY by remember { mutableFloatStateOf(0f) }
  var coreScale by remember { mutableFloatStateOf(1f) }
  var coreStyle by remember { mutableStateOf(MeshRenderStyle.SOLID_WIREFRAME) }
  val previewCamera = remember { Camera3D(distance = 5.2f) }

  var textInput by remember { mutableStateOf("IN3D") }
  var textDepth by remember { mutableFloatStateOf(0.35f) }
  var textBevel by remember { mutableFloatStateOf(0.04f) }
  var textStyle by remember { mutableStateOf("Gold") }
  var searchQuery by remember { mutableStateOf("") }

  val categories = listOf("Core Engine", "Basic", "Figures", "Advanced", "Arch", "Mech", "3D Text")

  val basicItems = listOf(
    GeoItem("cube", "Cube", "Basic"),
    GeoItem("rounded_cube", "Rounded Cube", "Basic"),
    GeoItem("sphere", "UV Sphere", "Basic"),
    GeoItem("icosphere", "Icosphere", "Basic"),
    GeoItem("cylinder", "Cylinder", "Basic"),
    GeoItem("cone", "Cone", "Basic"),
    GeoItem("plane", "Plane", "Basic"),
    GeoItem("circle", "Circle", "Basic"),
    GeoItem("torus", "Torus", "Basic"),
    GeoItem("torus_knot", "Torus Knot", "Basic"),
    GeoItem("capsule", "Capsule", "Basic"),
    GeoItem("hemisphere", "Hemisphere", "Basic"),
    GeoItem("ellipsoid", "Ellipsoid", "Basic"),
    GeoItem("pyramid", "Pyramid", "Basic"),
    GeoItem("tetrahedron", "Tetrahedron", "Basic"),
    GeoItem("octahedron", "Octahedron", "Basic"),
    GeoItem("dodecahedron", "Dodecahedron", "Basic"),
    GeoItem("icosahedron", "Icosahedron", "Basic"),
    GeoItem("prism_tri", "Triangular Prism", "Basic"),
    GeoItem("prism_hex", "Hexagonal Prism", "Basic"),
    GeoItem("prism_oct", "Octagonal Prism", "Basic"),
    GeoItem("wedge", "Wedge", "Basic"),
    GeoItem("ring", "Ring", "Basic"),
    GeoItem("pipe", "Hollow Pipe", "Basic"),
    GeoItem("diamond", "Diamond Crystal", "Basic"),
    GeoItem("gear", "Gear", "Basic"),
    GeoItem("spring", "Spring Coil", "Basic"),
    GeoItem("spiral", "Helix Spiral", "Basic"),
    GeoItem("mobius", "Mobius Strip", "Basic"),
    GeoItem("teapot", "Utah Teapot", "Basic")
  )

  val advancedItems = listOf(
    GeoItem("dome", "Geodesic Dome", "Advanced"),
    GeoItem("superellipsoid", "Superellipsoid", "Advanced"),
    GeoItem("vase", "Ceramic Vase", "Advanced"),
    GeoItem("bottle", "Glass Bottle", "Advanced"),
    GeoItem("barrel", "Wooden Barrel", "Advanced"),
    GeoItem("crystal", "Rock Crystal", "Advanced")
  )

  val archItems = listOf(
    GeoItem("wall", "Structural Wall", "Architecture"),
    GeoItem("door", "Door Frame", "Architecture"),
    GeoItem("window", "Window Frame", "Architecture"),
    GeoItem("arch", "Roman Arch", "Architecture"),
    GeoItem("column", "Corinthian Column", "Architecture"),
    GeoItem("stairs", "Linear Stairs", "Architecture"),
    GeoItem("spiral_stairs", "Spiral Staircase", "Architecture")
  )

  val mechItems = listOf(
    GeoItem("bolt", "Hex Bolt", "Mechanical"),
    GeoItem("nut", "Threaded Nut", "Mechanical"),
    GeoItem("piston", "Engine Piston", "Mechanical"),
    GeoItem("bearing", "Ball Bearing", "Mechanical"),
    GeoItem("turbine", "Turbine Blade", "Mechanical"),
    GeoItem("pipe_elbow", "Pipe 90° Elbow", "Mechanical")
  )

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Card(
      modifier = Modifier
        .fillMaxWidth(0.94f)
        .fillMaxHeight(0.88f)
        .testTag("dialog_geometry_browser"),
      shape = RoundedCornerShape(12.dp),
      colors = CardDefaults.cardColors(containerColor = BlenderPanelSurface),
      border = androidx.compose.foundation.BorderStroke(1.dp, BlenderBorder)
    ) {
      Column(modifier = Modifier.fillMaxSize().padding(14.dp)) {
        // Header
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
          ) {
            Icon(Icons.Default.Category, null, tint = BlenderOrange, modifier = Modifier.size(22.dp))
            Text("3D GEOMETRY & TYPOGRAPHY BROWSER", fontWeight = FontWeight.Bold, color = TextPrimary, fontSize = 14.sp, maxLines = 1)
          }
          StudioPanelCloseButton(
            onClick = onDismiss,
            contentDescription = "Close Geometry Browser Dialog",
            testTag = "btn_close_geometry_browser_dialog"
          )
        }

        Spacer(Modifier.height(8.dp))

        OutlinedTextField(
          value = searchQuery,
          onValueChange = { searchQuery = it },
          placeholder = { Text("Search geometry (sphere, gear, stairs, crystal, vase...)", fontSize = 11.sp) },
          leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search Geometry", tint = TextSecondary, modifier = Modifier.size(16.dp)) },
          trailingIcon = if (searchQuery.isNotEmpty()) {
            {
              IconButton(onClick = { searchQuery = "" }, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Default.Clear, contentDescription = "Clear Search", tint = TextSecondary, modifier = Modifier.size(16.dp))
              }
            }
          } else null,
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("input_geo_search"),
          colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = BlenderOrange,
            unfocusedBorderColor = BlenderBorder,
            focusedTextColor = TextPrimary,
            unfocusedTextColor = TextPrimary
          )
        )

        Spacer(Modifier.height(8.dp))

        // Category Switcher (Horizontally scrollable so labels stay readable on mobile)
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          categories.forEach { cat ->
            val sel = selectedCategory == cat && searchQuery.isBlank()
            StudioActionChip(
              label = cat,
              selected = sel,
              onClick = { searchQuery = ""; selectedCategory = cat }
            )
          }
        }

        Spacer(Modifier.height(10.dp))

        if (searchQuery.isNotBlank()) {
          val allItems = remember(basicItems, advancedItems, archItems, mechItems) {
            basicItems + advancedItems + archItems + mechItems + listOf(
              GeoItem("character", "Humanoid Character", "Figures"),
              GeoItem("robot", "Robot Figure", "Figures"),
              GeoItem("armature", "Humanoid Armature Rig", "Figures")
            )
          }
          val q = searchQuery.trim()
          val matches = allItems.filter { it.label.contains(q, ignoreCase = true) || it.category.contains(q, ignoreCase = true) }
          LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(matches.chunked(2)) { pair ->
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                pair.forEach { item ->
                  Button(
                    onClick = { viewModel.addPrimitive(item.id); onDismiss() },
                    colors = ButtonDefaults.buttonColors(containerColor = BlenderCardBg),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp)
                  ) {
                    Icon(Icons.Default.AddBox, contentDescription = null, tint = BlenderOrange, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(item.label, fontSize = 11.sp, color = Color.White)
                  }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
              }
            }
          }
        } else if (selectedCategory == "Core Engine") {
          var customSegmentsText by remember(coreParams.segments) { mutableStateOf(coreParams.segments.toString()) }
          var customRingsText by remember(coreParams.rings) { mutableStateOf(coreParams.rings.toString()) }
          val previewMesh = remember(coreType, coreParams, coreRotY, coreScale) {
            PrimitiveFactory.create(
              type = coreType,
              params = coreParams,
              transform = Transform3D(
                rotation = Vec3(0f, coreRotY, 0f),
                scale = Vec3(coreScale, coreScale, coreScale)
              )
            )
          }

          Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              listOf(PrimitiveType.CUBE, PrimitiveType.SPHERE, PrimitiveType.CYLINDER).forEach { pType ->
                val isCur = coreType == pType
                StudioActionChip(
                  label = pType.label,
                  selected = isCur,
                  onClick = { coreType = pType },
                  modifier = Modifier.weight(1f)
                )
              }
            }

            Box(
              modifier = Modifier
                .fillMaxWidth()
                .height(165.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(BlenderDarkBase)
            ) {
              MeshRenderer(
                mesh = previewMesh,
                camera = previewCamera,
                options = MeshRenderOptions(
                  style = coreStyle,
                  baseColor = BlenderOrange,
                  wireColor = Color(0xFF141418),
                  smoothShading = true
                )
              )
              Text(
                text = "Verts: ${previewMesh.vertexCount} | Tris: ${previewMesh.triangleCount}",
                color = TextPrimary,
                fontSize = 10.sp,
                modifier = Modifier
                  .align(Alignment.TopStart)
                  .padding(8.dp)
                  .background(BlenderDarkBase.copy(alpha = 0.85f), RoundedCornerShape(4.dp))
                  .padding(horizontal = 6.dp, vertical = 2.dp)
              )
              Row(
                modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
              ) {
                MeshRenderStyle.entries.forEach { st ->
                  val sel = coreStyle == st
                  Surface(
                    modifier = Modifier
                      .clip(RoundedCornerShape(4.dp))
                      .clickable { coreStyle = st },
                    color = if (sel) BlenderOrange else BlenderCardBg.copy(alpha = 0.94f),
                    border = BorderStroke(1.dp, if (sel) BlenderOrangeLight else BlenderBorder)
                  ) {
                    Text(
                      when (st) {
                        MeshRenderStyle.SOLID -> "Solid"
                        MeshRenderStyle.WIREFRAME -> "Wire"
                        MeshRenderStyle.SOLID_WIREFRAME -> "Both"
                      },
                      fontSize = 10.sp,
                      fontWeight = FontWeight.SemiBold,
                      color = Color.White,
                      modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                    )
                  }
                }
              }
            }

            LazyColumn(
              modifier = Modifier.weight(1f),
              verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
              when (coreType) {
                PrimitiveType.CUBE -> {
                  item {
                    ParamSliderRow("Width", coreParams.width, 0.4f..4.0f) {
                      coreParams = coreParams.copy(width = it)
                    }
                  }
                  item {
                    ParamSliderRow("Height", coreParams.height, 0.4f..4.0f) {
                      coreParams = coreParams.copy(height = it)
                    }
                  }
                  item {
                    ParamSliderRow("Depth", coreParams.depth, 0.4f..4.0f) {
                      coreParams = coreParams.copy(depth = it)
                    }
                  }
                  item {
                    ParamSliderRow("Subdivs", coreParams.subdivisions.toFloat(), 1f..8f) {
                      coreParams = coreParams.copy(subdivisions = it.toInt())
                    }
                  }
                }
                PrimitiveType.SPHERE -> {
                  item {
                    Text("Resolution Presets (Segments x Rings)", fontSize = 11.sp, color = BlenderOrange, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    Row(
                      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                      horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                      listOf(16, 32, 64, 96, 128).forEach { segPreset ->
                        val ringPreset = (segPreset / 2).coerceIn(8, 128)
                        val isPresetActive = coreParams.segments == segPreset
                        StudioActionChip(
                          label = "$segPreset",
                          selected = isPresetActive,
                          onClick = {
                            coreParams = coreParams.copy(segments = segPreset, rings = ringPreset)
                          },
                          testTag = "chip_sphere_res_$segPreset"
                        )
                      }
                    }
                  }
                  item {
                    ParamSliderRow("Radius", coreParams.radius, 0.4f..3.0f) {
                      coreParams = coreParams.copy(radius = it)
                    }
                  }
                  item {
                    ParamSliderRow("Rings", coreParams.rings.toFloat(), 8f..128f) {
                      coreParams = coreParams.copy(rings = it.toInt().coerceIn(8, 128))
                    }
                  }
                  item {
                    ParamSliderRow("Segments", coreParams.segments.toFloat(), 8f..128f) {
                      coreParams = coreParams.copy(segments = it.toInt().coerceIn(8, 128))
                    }
                  }
                  item {
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.spacedBy(8.dp),
                      verticalAlignment = Alignment.CenterVertically
                    ) {
                      OutlinedTextField(
                        value = customSegmentsText,
                        onValueChange = { txt ->
                          customSegmentsText = txt.filter { it.isDigit() }.take(3)
                          customSegmentsText.toIntOrNull()?.let { v ->
                            if (v in 8..256) coreParams = coreParams.copy(segments = v)
                          }
                        },
                        label = { Text("Custom Segs", fontSize = 10.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(
                          focusedBorderColor = BlenderOrange,
                          unfocusedBorderColor = BlenderBorder,
                          focusedTextColor = TextPrimary,
                          unfocusedTextColor = TextPrimary,
                          focusedLabelColor = BlenderOrange,
                          unfocusedLabelColor = TextSecondary
                        )
                      )
                      OutlinedTextField(
                        value = customRingsText,
                        onValueChange = { txt ->
                          customRingsText = txt.filter { it.isDigit() }.take(3)
                          customRingsText.toIntOrNull()?.let { v ->
                            if (v in 6..128) coreParams = coreParams.copy(rings = v)
                          }
                        },
                        label = { Text("Custom Rings", fontSize = 10.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(
                          focusedBorderColor = BlenderOrange,
                          unfocusedBorderColor = BlenderBorder,
                          focusedTextColor = TextPrimary,
                          unfocusedTextColor = TextPrimary,
                          focusedLabelColor = BlenderOrange,
                          unfocusedLabelColor = TextSecondary
                        )
                      )
                    }
                  }
                }
                PrimitiveType.CYLINDER -> {
                  item {
                    Text("Radial Segment Presets", fontSize = 11.sp, color = BlenderOrange, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    Row(
                      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                      horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                      listOf(16, 32, 64, 96, 128).forEach { segPreset ->
                        StudioActionChip(
                          label = "$segPreset",
                          selected = coreParams.segments == segPreset,
                          onClick = { coreParams = coreParams.copy(segments = segPreset) },
                          testTag = "chip_cylinder_res_$segPreset"
                        )
                      }
                    }
                  }
                  item {
                    ParamSliderRow("Top Rad", coreParams.topRadius, 0f..2.5f) {
                      coreParams = coreParams.copy(topRadius = it)
                    }
                  }
                  item {
                    ParamSliderRow("Bot Rad", coreParams.bottomRadius, 0.2f..2.5f) {
                      coreParams = coreParams.copy(bottomRadius = it)
                    }
                  }
                  item {
                    ParamSliderRow("Height", coreParams.height, 0.5f..4.5f) {
                      coreParams = coreParams.copy(height = it)
                    }
                  }
                  item {
                    ParamSliderRow("Segments", coreParams.segments.toFloat(), 8f..128f) {
                      coreParams = coreParams.copy(segments = it.toInt().coerceIn(8, 128))
                    }
                  }
                  item {
                    OutlinedTextField(
                      value = customSegmentsText,
                      onValueChange = { txt ->
                        customSegmentsText = txt.filter { it.isDigit() }.take(3)
                        customSegmentsText.toIntOrNull()?.let { v ->
                          if (v in 8..256) coreParams = coreParams.copy(segments = v)
                        }
                      },
                      label = { Text("Custom Radial Segments (8..256)", fontSize = 10.sp) },
                      singleLine = true,
                      modifier = Modifier.fillMaxWidth(),
                      colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = BlenderOrange,
                        unfocusedBorderColor = BlenderBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedLabelColor = BlenderOrange,
                        unfocusedLabelColor = TextSecondary
                      )
                    )
                  }
                  item {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                      Text("End Caps", fontSize = 11.sp, color = TextPrimary)
                      Switch(checked = coreParams.capped, onCheckedChange = { coreParams = coreParams.copy(capped = it) })
                    }
                  }
                }
                PrimitiveType.CUSTOM -> {}
              }
              item {
                ParamSliderRow("Rot Y", coreRotY, 0f..360f) { coreRotY = it }
              }
              item {
                ParamSliderRow("Scale", coreScale, 0.25f..2.5f) { coreScale = it }
              }
            }

            Button(
              onClick = {
                viewModel.spawnCoreMesh(previewMesh)
                onDismiss()
              },
              colors = ButtonDefaults.buttonColors(containerColor = BlenderOrange, contentColor = Color.White),
              modifier = Modifier.fillMaxWidth().height(44.dp).testTag("btn_spawn_core_mesh"),
              shape = RoundedCornerShape(8.dp)
            ) {
              Icon(Icons.Default.AddBox, null, tint = Color.White, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(6.dp))
              Text("Spawn ${coreType.label} into Scene", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
          }
        } else if (selectedCategory == "3D Text") {
          // Dedicated 3D Text & Typography Generator Panel
          Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("AUTHENTIC 3D VECTOR TYPOGRAPHY", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = BlenderOrange)
            Text("Extracts real vector glyph outlines with holes (A, B, O, 8) and extrudes genuine editable 3D mesh geometry.", fontSize = 10.sp, color = TextSecondary)

            OutlinedTextField(
              value = textInput,
              onValueChange = { textInput = it },
              label = { Text("Text String (English, Hindi, Numbers)") },
              modifier = Modifier.fillMaxWidth(),
              singleLine = false,
              maxLines = 3,
              colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = BlenderOrange,
                unfocusedBorderColor = BlenderBorder,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary,
                focusedLabelColor = BlenderOrange,
                unfocusedLabelColor = TextSecondary
              )
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
              Text("Extrusion: ${"%.2f".format(textDepth)}", fontSize = 11.sp, color = TextSecondary, modifier = Modifier.width(90.dp))
              Slider(
                value = textDepth,
                onValueChange = { textDepth = it },
                valueRange = 0.08f..1.5f,
                modifier = Modifier.weight(1f),
                colors = SliderDefaults.colors(thumbColor = BlenderOrange, activeTrackColor = BlenderOrange)
              )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
              Text("Bevel: ${"%.2f".format(textBevel)}", fontSize = 11.sp, color = TextSecondary, modifier = Modifier.width(90.dp))
              Slider(
                value = textBevel,
                onValueChange = { textBevel = it },
                valueRange = 0f..0.12f,
                modifier = Modifier.weight(1f),
                colors = SliderDefaults.colors(thumbColor = BlenderOrange, activeTrackColor = BlenderOrange)
              )
            }

            Text("Material Style Preset:", fontSize = 11.sp, color = TextSecondary)
            val styles = listOf("Gold", "Chrome", "Neon", "Glass", "Metallic", "Standard")
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
              styles.forEach { st ->
                val isCur = textStyle == st
                StudioActionChip(
                  label = st,
                  selected = isCur,
                  onClick = { textStyle = st }
                )
              }
            }

            Spacer(Modifier.weight(1f))

            Button(
              onClick = {
                viewModel.add3dText(textInput, textDepth, textBevel, textStyle)
                onDismiss()
              },
              colors = ButtonDefaults.buttonColors(containerColor = BlenderOrange, contentColor = Color.White),
              modifier = Modifier.fillMaxWidth().height(44.dp),
              shape = RoundedCornerShape(8.dp)
            ) {
              Icon(Icons.Default.TextFields, null, tint = Color.White, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(6.dp))
              Text("Create 3D Text Mesh", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
          }
        } else if (selectedCategory == "Figures") {
          LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            item {
              Text("3D FIGURES, CHARACTERS & RIGS", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = BlenderCyan)
              Spacer(Modifier.height(2.dp))
              Text("Add humanoid figures, robots, rigged skeletons, or open the Character Studio.", fontSize = 11.sp, color = TextSecondary)
            }
            item {
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                  onClick = { onOpenCharacterLibrary() },
                  colors = ButtonDefaults.buttonColors(containerColor = BlenderOrange),
                  shape = RoundedCornerShape(8.dp),
                  modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) {
                  Icon(Icons.Default.Groups, null, tint = Color.White, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(6.dp))
                  Text("Character Library", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
                OutlinedButton(
                  onClick = { onOpenCharacterStudio() },
                  border = BorderStroke(1.dp, BlenderCyan),
                  shape = RoundedCornerShape(8.dp),
                  modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) {
                  Icon(Icons.Default.AccessibilityNew, null, tint = BlenderCyan, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(6.dp))
                  Text("Character Studio", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = BlenderCyan)
                }
              }
            }
            val figureItems = listOf(
              GeoItem("character", "Humanoid Character", "Figures"),
              GeoItem("robot", "Robot Figure", "Figures"),
              GeoItem("suzanne", "Suzanne (Monkey)", "Figures"),
              GeoItem("armature", "Humanoid Armature Rig", "Figures")
            )
            items(figureItems.chunked(2)) { pair ->
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { item ->
                  Button(
                    onClick = {
                      viewModel.addPrimitive(item.id)
                      onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BlenderCardBg),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                  ) {
                    Icon(Icons.Default.AccessibilityNew, null, tint = BlenderOrange, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(item.label, fontSize = 11.sp, color = Color.White)
                  }
                }
              }
            }
          }
        } else {
          val activeList = when (selectedCategory) {
            "Basic" -> basicItems
            "Advanced" -> advancedItems
            "Arch" -> archItems
            else -> mechItems
          }

          Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (selectedCategory == "Basic") {
              GeometryBrowser(
                onAddPrimitive = { id ->
                  viewModel.addPrimitive(id)
                  onDismiss()
                }
              )
            }
            LazyColumn(
              modifier = Modifier.weight(1f),
              verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
              items(activeList.chunked(2)) { pair ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  pair.forEach { item ->
                    Button(
                      onClick = {
                        viewModel.addPrimitive(item.id)
                        onDismiss()
                      },
                      colors = ButtonDefaults.buttonColors(containerColor = BlenderCardBg),
                      shape = RoundedCornerShape(6.dp),
                      modifier = Modifier.weight(1f).height(44.dp)
                    ) {
                      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.AddBox, null, tint = BlenderOrange, modifier = Modifier.size(16.dp))
                        Text(item.label, fontSize = 11.sp, color = Color.White)
                      }
                    }
                  }
                  if (pair.size == 1) {
                    Spacer(Modifier.weight(1f))
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ParamSliderRow(
  label: String,
  value: Float,
  range: ClosedFloatingPointRange<Float>,
  onValueChange: (Float) -> Unit
) {
  Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
    Text("$label: ${"%.2f".format(value)}", fontSize = 11.sp, color = TextSecondary, modifier = Modifier.width(88.dp))
    Slider(
      value = value.coerceIn(range.start, range.endInclusive),
      onValueChange = onValueChange,
      valueRange = range,
      modifier = Modifier.weight(1f).height(24.dp),
      colors = SliderDefaults.colors(thumbColor = BlenderOrange, activeTrackColor = BlenderOrange)
    )
  }
}
