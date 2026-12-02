package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalStudioPalette
import com.example.vehicle.VehicleControlState
import com.example.vehicle.VehicleType
import kotlin.math.abs

@Composable
fun VehicleControlOverlay(
  state: VehicleControlState,
  onDrive: (throttle: Float, steer: Float, lift: Float, brake: Boolean, stunt: Boolean) -> Unit,
  onToggleHeadlights: () -> Unit,
  onPlayPath: () -> Unit,
  onExit: () -> Unit,
  modifier: Modifier = Modifier
) {
  val palette = LocalStudioPalette.current
  val isAircraft = state.type == VehicleType.AIRPLANE || state.type == VehicleType.HELICOPTER
  val kmh = (abs(state.speedMps) * 3.6f).toInt()

  Surface(
    modifier = modifier
      .fillMaxWidth(0.96f)
      .widthIn(max = 560.dp)
      .testTag("vehicle_control_hud"),
    shape = RoundedCornerShape(12.dp),
    color = palette.header.copy(alpha = 0.94f),
    border = BorderStroke(1.2.dp, palette.borderBright),
    shadowElevation = 6.dp
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
      // HUD Top Status & Toggles
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier.weight(1f)
        ) {
          Icon(
            if (isAircraft) Icons.Default.Flight else Icons.Default.DirectionsCar,
            contentDescription = state.label,
            tint = palette.accent,
            modifier = Modifier.size(16.dp)
          )
          Text(
            text = "${state.label} • $kmh km/h" + if (isAircraft) " • Alt ${"%.1f".format(state.altitude)}m" else "",
            color = palette.textPrimary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
          )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
          Surface(
            onClick = onToggleHeadlights,
            shape = RoundedCornerShape(6.dp),
            color = if (state.headlightsOn) palette.accent else palette.cardBg,
            border = BorderStroke(1.dp, palette.border),
            modifier = Modifier.height(30.dp).testTag("btn_veh_headlights")
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
              Icon(
                Icons.Default.Lightbulb,
                contentDescription = "Toggle Headlights",
                tint = if (state.headlightsOn) palette.textOnAccent else palette.textPrimary,
                modifier = Modifier.size(14.dp)
              )
              Text(
                if (state.headlightsOn) "Lights ON" else "Lights OFF",
                color = if (state.headlightsOn) palette.textOnAccent else palette.textPrimary,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
              )
            }
          }

          if (state.hasBakedPath) {
            Surface(
              onClick = onPlayPath,
              shape = RoundedCornerShape(6.dp),
              color = palette.cardBg,
              border = BorderStroke(1.dp, palette.borderBright),
              modifier = Modifier.height(30.dp).testTag("btn_veh_play_path")
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
              ) {
                Icon(Icons.Default.PlayArrow, contentDescription = "Play Path", tint = palette.accent, modifier = Modifier.size(14.dp))
                Text("Path", color = palette.textPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
              }
            }
          }

          Surface(
            onClick = onExit,
            shape = RoundedCornerShape(6.dp),
            color = palette.cardBg,
            border = BorderStroke(1.dp, palette.borderBright),
            modifier = Modifier.height(30.dp).testTag("btn_exit_vehicle_hud")
          ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
              Text("Exit", color = palette.textPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
          }
        }
      }

      // Controls Row: Steering + Throttle/Brake/Stunt/Altitude
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        // Steering Pad
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
          HudControlBtn("◄ Left", "btn_veh_steer_left") {
            onDrive(0f, -1f, 0f, false, false)
          }
          HudControlBtn("► Right", "btn_veh_steer_right") {
            onDrive(0f, 1f, 0f, false, false)
          }
        }

        // Throttle / Climb / Brake / Stunt
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
          if (isAircraft) {
            HudControlBtn("▲ Up", "btn_veh_climb") {
              onDrive(0.25f, 0f, 1f, false, false)
            }
            HudControlBtn("▼ Down", "btn_veh_descend") {
              onDrive(0.25f, 0f, -1f, false, false)
            }
          }
          HudControlBtn("Fwd", "btn_veh_forward", highlighted = true) {
            onDrive(1f, 0f, 0f, false, false)
          }
          HudControlBtn("Rev", "btn_veh_reverse") {
            onDrive(-1f, 0f, 0f, false, false)
          }
          HudControlBtn("Brake", "btn_veh_brake") {
            onDrive(0f, 0f, 0f, true, false)
          }
          HudControlBtn("Stunt", "btn_veh_stunt") {
            onDrive(0.8f, 0f, 0f, false, true)
          }
        }
      }
    }
  }
}

@Composable
private fun HudControlBtn(
  label: String,
  tag: String,
  highlighted: Boolean = false,
  onClick: () -> Unit
) {
  val palette = LocalStudioPalette.current
  Button(
    onClick = onClick,
    colors = ButtonDefaults.buttonColors(
      containerColor = if (highlighted) palette.accent else palette.cardBg,
      contentColor = if (highlighted) palette.textOnAccent else palette.textPrimary
    ),
    border = BorderStroke(1.dp, if (highlighted) palette.accentLight else palette.border),
    shape = RoundedCornerShape(7.dp),
    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
    modifier = Modifier.height(34.dp).testTag(tag)
  ) {
    Text(label, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
  }
}
