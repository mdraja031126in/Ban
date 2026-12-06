package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.LocalStudioPalette

data class UserManualSection(
  val id: String,
  val category: String,
  val title: String,
  val summary: String,
  val tips: List<String>
)

private val USER_MANUAL_SECTIONS = listOf(
  UserManualSection(
    id = "nav_gizmos",
    category = "Navigation",
    title = "Viewport Camera & Transform Gizmos",
    summary = "Orbit, pan, zoom, and precision-transform 3D objects directly in the viewport.",
    tips = listOf(
      "1-finger drag on empty space orbits around the scene target; 2-finger drag pans; pinch zooms.",
      "Tap an object to select it. Use Move (G), Rotate (R), or Scale (S) from the left shelf.",
      "In Scale mode, drag the X/Y/Z axis rods for single-axis scaling, or drag the bright corner diamonds/center box for uniform XYZ scaling.",
      "Use the top-right cube gizmo to snap to Front, Right, Top, or Orthographic views."
    )
  ),
  UserManualSection(
    id = "ui_persistence",
    category = "Workspace",
    title = "Pinned Inspector, Suites & Project Creation",
    summary = "Keep sidebars docked, switch creative suites in-place, and spawn unique new scenes cleanly.",
    tips = listOf(
      "The Properties Inspector stays pinned open even when tapping empty space; collapse it manually with the top-right sidebar toggle or its header button.",
      "Use the Workspace Creative Suites strip (Video, Text, Stickers, Color Grading, Environment, GameDev) directly inside the 3D Studio without leaving to Home.",
      "Selecting File -> New generates a unique fresh project (New Project, New Project 1, ...) with a default matte clay Cube centered on the grid.",
      "Every sub-mode (Sculpt, Pose, Physics, Animation, Shading, VFX) includes an explicit Exit / Close button to return to Object Layout."
    )
  ),
  UserManualSection(
    id = "modeling_modifiers",
    category = "Modeling",
    title = "Mesh Editing & Non-Destructive Modifiers",
    summary = "Build complex 3D assets using Edit Mode tools and stackable modifiers.",
    tips = listOf(
      "Switch to Edit Mode (Tab or top bar) to select Vertices, Edges, or Faces.",
      "Use Extrude, Inset, Bevel, Loop Cut, Knife Cut, Subdivide, and Proportional Editing from the left shelf.",
      "Add Mirror, Subdivision Surface, Solidify, Array, Decimate, Wireframe, Twist, or Shrinkwrap modifiers inside the Inspector -> Modifiers tab.",
      "Use Mesh Check and Measure from the top viewport bar to inspect watertight geometry and dimensions."
    )
  ),
  UserManualSection(
    id = "sculpting",
    category = "Sculpting",
    title = "Clay Sculpting & Dynamic Topology",
    summary = "Organic sculpting with Draw, Clay Strips, Grab, Smooth, Inflate, Pinch, Flatten, and Crease.",
    tips = listOf(
      "Enable Symmetry X/Y/Z in the floating Brush Settings bar to sculpt symmetrical characters.",
      "Turn on Dyntopo to automatically subdivide strokes for finer facial and cloth folds.",
      "Tap 'Exit Sculpt' on the Brush Settings bar anytime to return to Object Mode."
    )
  ),
  UserManualSection(
    id = "rigging_animation",
    category = "Rigging & Animation",
    title = "Humanoid Rigs, Skin Weights & Always-On Timeline",
    summary = "Pose articulated characters with IK/FK limbs, finger curls, facial expressions, and timeline keyframes.",
    tips = listOf(
      "Spawn realistic Humanoids from Asset Library or Character Studio, or attach Full Humanoid / Quadruped rigs via Rig Studio.",
      "Enter Pose Mode to rotate bones directly or adjust X/Y/Z sliders in the Armature Pose Bar. Use 'Exit Pose' to leave Pose Mode.",
      "Toggle 'Timeline' in the bottom status bar anytime to keep the keyframe scrubber, Play/Pause, Loop, and Insert Keyframe docked across any tab."
    )
  ),
  UserManualSection(
    id = "environment_grid",
    category = "Environment & Grid",
    title = "Skyboxes, Weather & Custom Floor Grids",
    summary = "Control Day/Night/Sunset/Starry skies, weather, ambient light, and floor grid styling inside the viewport.",
    tips = listOf(
      "Use the Viewport Environment & Grid Quick Strip to toggle Day, Night, Sunset, or Starry skies, Weather, and Grid Styles in one tap.",
      "Switch between Standard, Technical Drafting, Blueprint, Radial / Polar, and Custom Image floor textures.",
      "Import any image from your gallery as a projected ground reference texture via 'Floor Tex' (uses Android Photo Picker, no extra storage permissions)."
    )
  ),
  UserManualSection(
    id = "physics_vfx",
    category = "Physics & VFX",
    title = "Cloth Collision, Fire Lighting & Volumetric Effects",
    summary = "Simulate real-time rigid bodies, cloth colliding with scene objects, fluid water, and dynamic fire.",
    tips = listOf(
      "Cloth simulation collides smoothly against scene meshes and the ground floor. Use Reset Cloth or Remove Cloth in Physics Quick Bar or Inspector -> Physics.",
      "Volumetric Fire & Smoke injects a flickering warm orange dynamic point light onto nearby 3D objects and renders rising heat-distortion waves.",
      "Bake Rigid Physics, Ragdoll skeletons, Fluid Water, and Fire/Smoke to cache frames for smooth timeline scrubbing and rendering."
    )
  ),
  UserManualSection(
    id = "cloud_voice",
    category = "Cloud & AI",
    title = "Google Cloud Sync, AI Modeling & Live Voice",
    summary = "Back up projects to Firestore with Google Sign-In, generate 3D scenes with Gemini, or speak voice commands.",
    tips = listOf(
      "Sign in with Google via the Cloud Account icon or Projects -> Cloud Sync tab to save, sync, and load scenes across devices.",
      "Open AI Studio to generate 3D scenes from text or images, inspect meshes, or generate PBR textures.",
      "Tap the Microphone button to issue voice commands such as 'Night mode लगाओ' or 'Road texture लगाओ' for instant environment and texture updates."
    )
  )
)

@Composable
fun UserManualDialog(
  onDismiss: () -> Unit
) {
  val palette = LocalStudioPalette.current
  var query by remember { mutableStateOf("") }
  var selectedCategory by remember { mutableStateOf("All") }

  val categories = remember {
    listOf("All") + USER_MANUAL_SECTIONS.map { it.category }.distinct()
  }

  val filtered = remember(query, selectedCategory) {
    val q = query.trim().lowercase()
    USER_MANUAL_SECTIONS.filter { sec ->
      val catMatch = selectedCategory == "All" || sec.category == selectedCategory
      if (!catMatch) return@filter false
      if (q.isEmpty()) return@filter true
      sec.title.lowercase().contains(q) ||
        sec.summary.lowercase().contains(q) ||
        sec.category.lowercase().contains(q) ||
        sec.tips.any { it.lowercase().contains(q) }
    }
  }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = palette.panelSurface,
      border = BorderStroke(1.dp, palette.border),
      modifier = Modifier
        .fillMaxWidth(0.94f)
        .widthIn(max = 640.dp)
        .heightIn(max = 660.dp)
        .testTag("dialog_user_manual")
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, tint = palette.accent)
            Column {
              Text(
                text = "IN3D Studio User Manual",
                color = palette.textPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
              )
              Text(
                text = "Complete guide to tools, modifiers, rigging, physics & grids",
                color = palette.textSecondary,
                fontSize = 11.sp
              )
            }
          }
          IconButton(
            onClick = onDismiss,
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("btn_close_user_manual")
          ) {
            Icon(Icons.Default.Close, contentDescription = "Close Manual", tint = palette.textSecondary)
          }
        }

        OutlinedTextField(
          value = query,
          onValueChange = { query = it },
          placeholder = { Text("Search manual topics (e.g. gizmo, cloth, blueprint, cloud)...", fontSize = 12.sp) },
          leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = palette.accent) },
          trailingIcon = {
            if (query.isNotEmpty()) {
              IconButton(onClick = { query = "" }) {
                Icon(Icons.Default.Clear, contentDescription = "Clear", tint = palette.textSecondary)
              }
            }
          },
          singleLine = true,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("input_user_manual_search"),
          colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = palette.accent,
            unfocusedBorderColor = palette.border,
            focusedTextColor = palette.textPrimary,
            unfocusedTextColor = palette.textPrimary,
            cursorColor = palette.accent
          )
        )

        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          categories.forEach { cat ->
            FilterChip(
              selected = selectedCategory == cat,
              onClick = { selectedCategory = cat },
              label = { Text(cat, fontSize = 11.sp) }
            )
          }
        }

        LazyColumn(
          modifier = Modifier
            .fillMaxWidth()
            .weight(1f, fill = false)
            .heightIn(min = 200.dp, max = 420.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          items(filtered, key = { it.id }) { sec ->
            Surface(
              color = palette.cardBg,
              shape = RoundedCornerShape(10.dp),
              border = BorderStroke(1.dp, palette.border),
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Text(
                    text = sec.title,
                    color = palette.textPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                  )
                  Surface(
                    color = palette.panelSurface,
                    shape = RoundedCornerShape(6.dp)
                  ) {
                    Text(
                      text = sec.category,
                      color = palette.accent,
                      fontSize = 10.sp,
                      fontWeight = FontWeight.SemiBold,
                      modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                  }
                }
                Text(
                  text = sec.summary,
                  color = palette.textSecondary,
                  fontSize = 12.sp
                )
                HorizontalDivider(color = palette.border.copy(alpha = 0.6f))
                sec.tips.forEach { tip ->
                  Text(
                    text = "• $tip",
                    color = palette.textPrimary,
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}
