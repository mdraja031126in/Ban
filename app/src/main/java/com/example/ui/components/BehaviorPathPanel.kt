package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.behavior.BehaviorRole
import com.example.behavior.MotionPath3D
import com.example.behavior.SceneBehaviorConfig
import com.example.engine.SceneObject
import com.example.ui.theme.LocalStudioPalette

/**
 * Unified docked Real-World Behavior & Motion Path panel inside StudioScreen.
 * Lets users assign object physics/mechanical behaviors, create 3D paths, preview live, and bake to Timeline keyframes.
 */
@Composable
fun BehaviorPathPanel(
  selectedObject: SceneObject?,
  behaviors: List<SceneBehaviorConfig>,
  motionPaths: List<MotionPath3D>,
  isLivePlaying: Boolean,
  onToggleLivePlay: () -> Unit,
  onAttachRole: (BehaviorRole, Boolean) -> Unit,
  onUpdateBehavior: (SceneBehaviorConfig) -> Unit,
  onAddPathPreset: (MotionPath3D) -> Unit,
  onBakeToTimeline: () -> Unit,
  onClose: () -> Unit,
  modifier: Modifier = Modifier
) {
  val palette = LocalStudioPalette.current
  val activeConfig = remember(selectedObject?.id, behaviors) {
    val selId = selectedObject?.id
    behaviors.firstOrNull { config ->
      config.rootObjectId == selId || config.parts.any { it.objectId == selId }
    } ?: behaviors.firstOrNull()
  }

  val commonRoles = listOf(
    BehaviorRole.CAR_DRIVE,
    BehaviorRole.AIRCRAFT_FLIGHT,
    BehaviorRole.HELICOPTER_FLIGHT,
    BehaviorRole.TRAIN_RAIL,
    BehaviorRole.BOAT_WATER,
    BehaviorRole.HINGED_DOOR,
    BehaviorRole.FAN_ROTOR,
    BehaviorRole.WASHER_DRUM,
    BehaviorRole.BIRD_FLIGHT,
    BehaviorRole.ROBOT_ARM,
    BehaviorRole.SOLAR_TRACKER,
    BehaviorRole.SWAY_FOLIAGE,
    BehaviorRole.HUMAN_WALK,
    BehaviorRole.QUADRUPED_WALK,
    BehaviorRole.FISH_SWIM,
    BehaviorRole.NONE
  )

  Surface(
    modifier = modifier
      .fillMaxWidth()
      .heightIn(min = 165.dp, max = 270.dp),
    color = palette.panelSurface,
    tonalElevation = 4.dp
  ) {
    Column(modifier = Modifier.fillMaxSize()) {
      // Header bar
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .background(palette.header)
          .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.weight(1f)
        ) {
          Icon(Icons.Default.Route, contentDescription = null, tint = palette.accent, modifier = Modifier.size(16.dp))
          Text(
            text = selectedObject?.let { "Motion & Behavior: ${it.name}" } ?: "Motion & Real-World Behavior",
            color = palette.textPrimary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
          Surface(
            shape = RoundedCornerShape(6.dp),
            color = if (isLivePlaying) palette.accent else palette.cardBg,
            border = BorderStroke(1.dp, if (isLivePlaying) palette.accentLight else palette.border),
            modifier = Modifier
              .clip(RoundedCornerShape(6.dp))
              .clickable(onClick = onToggleLivePlay)
              .testTag("btn_toggle_behavior_play")
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              Icon(
                if (isLivePlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                contentDescription = "Toggle Live Behavior",
                tint = if (isLivePlaying) palette.textOnAccent else palette.textPrimary,
                modifier = Modifier.size(14.dp)
              )
              Spacer(Modifier.width(4.dp))
              Text(
                if (isLivePlaying) "Live ON" else "Play Live",
                color = if (isLivePlaying) palette.textOnAccent else palette.textPrimary,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
              )
            }
          }

          Surface(
            shape = RoundedCornerShape(6.dp),
            color = palette.cardBg,
            border = BorderStroke(1.dp, palette.accent),
            modifier = Modifier
              .clip(RoundedCornerShape(6.dp))
              .clickable(onClick = onBakeToTimeline)
              .testTag("btn_bake_behaviors")
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              Icon(Icons.Default.Diamond, contentDescription = "Bake to Timeline", tint = palette.accent, modifier = Modifier.size(13.dp))
              Spacer(Modifier.width(4.dp))
              Text("Bake to Timeline", color = palette.textPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
          }

          StudioPanelCloseButton(
            onClick = onClose,
            contentDescription = "Close Motion Panel",
            size = 28.dp,
            testTag = "btn_close_motion_panel"
          )
        }
      }

      Column(
        modifier = Modifier
          .fillMaxSize()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        // Assign Real-World Role
        Text("Real-World Purpose / Behavior Role", color = palette.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
          commonRoles.forEach { role ->
            val isSel = activeConfig?.role == role
            FilterChip(
              selected = isSel,
              onClick = { onAttachRole(role, true) },
              label = { Text(role.label, fontSize = 10.sp) },
              colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = palette.accent,
                selectedLabelColor = palette.textOnAccent,
                containerColor = palette.cardBg,
                labelColor = palette.textPrimary
              ),
              modifier = Modifier.height(28.dp).testTag("btn_behavior_role_${role.name.lowercase()}")
            )
          }
        }

        // Motion Path Presets
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text("Scene Motion Paths (${motionPaths.size})", color = palette.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
          Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            OutlinedButton(
              onClick = { onAddPathPreset(MotionPath3D.createOvalRoad("path_road_${motionPaths.size + 1}")) },
              contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
              modifier = Modifier.height(26.dp)
            ) { Text("+ Road Loop", color = palette.textPrimary, fontSize = 9.5.sp) }
            OutlinedButton(
              onClick = { onAddPathPreset(MotionPath3D.createFlightRunwayAndSky("path_sky_${motionPaths.size + 1}")) },
              contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
              modifier = Modifier.height(26.dp)
            ) { Text("+ Sky Takeoff", color = palette.textPrimary, fontSize = 9.5.sp) }
            OutlinedButton(
              onClick = { onAddPathPreset(MotionPath3D.createRailCircuit("path_rail_${motionPaths.size + 1}")) },
              contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
              modifier = Modifier.height(26.dp)
            ) { Text("+ Rail Loop", color = palette.textPrimary, fontSize = 9.5.sp) }
          }
        }

        if (activeConfig != null) {
          // Path Assignment Chips
          if (motionPaths.isNotEmpty()) {
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
              motionPaths.forEach { mp ->
                val linked = activeConfig.pathId == mp.id
                FilterChip(
                  selected = linked,
                  onClick = { onUpdateBehavior(activeConfig.copy(pathId = mp.id, isEnabled = true)) },
                  label = { Text("${mp.name} (${mp.waypoints.size} pts)", fontSize = 9.5.sp) },
                  colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = palette.accent,
                    selectedLabelColor = palette.textOnAccent,
                    containerColor = palette.cardBg,
                    labelColor = palette.textPrimary
                  ),
                  modifier = Modifier.height(26.dp)
                )
              }
            }
          }

          // Parameters Row
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text("Speed: ${"%.2f".format(activeConfig.speed)}x", color = palette.textPrimary, fontSize = 10.sp)
              Slider(
                value = activeConfig.speed.coerceIn(0.1f, 3.0f),
                onValueChange = { onUpdateBehavior(activeConfig.copy(speed = it)) },
                valueRange = 0.1f..3.0f,
                modifier = Modifier.height(20.dp),
                colors = SliderDefaults.colors(thumbColor = palette.accent, activeTrackColor = palette.accent)
              )
            }
            Column(modifier = Modifier.weight(1f)) {
              Text("Intensity / Tilt: ${"%.2f".format(activeConfig.intensity)}", color = palette.textPrimary, fontSize = 10.sp)
              Slider(
                value = activeConfig.intensity.coerceIn(0.1f, 2.0f),
                onValueChange = { onUpdateBehavior(activeConfig.copy(intensity = it)) },
                valueRange = 0.1f..2.0f,
                modifier = Modifier.height(20.dp),
                colors = SliderDefaults.colors(thumbColor = palette.accent, activeTrackColor = palette.accent)
              )
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Checkbox(
                checked = activeConfig.snapToEnvironment,
                onCheckedChange = { onUpdateBehavior(activeConfig.copy(snapToEnvironment = it)) },
                colors = CheckboxDefaults.colors(checkedColor = palette.accent, checkmarkColor = palette.textOnAccent)
              )
              Text("Snap Road/Water", color = palette.textPrimary, fontSize = 10.sp)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
              Checkbox(
                checked = activeConfig.cameraFollow,
                onCheckedChange = { onUpdateBehavior(activeConfig.copy(cameraFollow = it)) },
                colors = CheckboxDefaults.colors(checkedColor = palette.accent, checkmarkColor = palette.textOnAccent)
              )
              Text("Camera Follow", color = palette.textPrimary, fontSize = 10.sp)
            }
          }
        } else {
          Text(
            "Select any object or spawn an Expansion Hub vehicle/appliance/animal to configure live behavior & path animation.",
            color = palette.textMuted,
            fontSize = 10.5.sp
          )
        }
      }
    }
  }
}
