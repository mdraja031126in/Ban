package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.LocalStudioPalette
import com.example.vehicle.VehicleBuildSpec
import com.example.vehicle.VehicleDrivePath
import com.example.vehicle.VehicleType

@Composable
fun VehicleStudioDialog(
  onSpawnVehicle: (VehicleBuildSpec) -> Unit,
  onDismiss: () -> Unit
) {
  val palette = LocalStudioPalette.current
  var selectedCategory by remember { mutableStateOf("All") }
  var selectedType by remember { mutableStateOf(VehicleType.SPORTS_CAR) }
  var bodyColor by remember { mutableStateOf(Color(0xFFD32F2F)) }
  var accentColor by remember { mutableStateOf(Color(0xFF263238)) }
  var scale by remember { mutableFloatStateOf(1.0f) }
  var doorOpenDeg by remember { mutableFloatStateOf(0f) }
  var headlightsOn by remember { mutableStateOf(true) }
  var animatePath by remember { mutableStateOf(false) }
  var drivePath by remember { mutableStateOf(VehicleDrivePath.OVAL_TRACK) }
  var cameraFollow by remember { mutableStateOf(false) }

  val filteredTypes = remember(selectedCategory) {
    if (selectedCategory == "All") VehicleType.entries
    else VehicleType.entries.filter { it.category == selectedCategory }
  }

  val paintSwatches = listOf(
    Color(0xFFD32F2F), // Racing Red
    Color(0xFF1976D2), // Sapphire Blue
    Color(0xFFFFB300), // Amber Gold
    Color(0xFFECEFF1), // Pearl White
    Color(0xFF212121), // Carbon Black
    Color(0xFF2E7D32), // British Racing Green
    Color(0xFF5E35B1)  // Metallic Violet
  )

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Surface(
      modifier = Modifier
        .fillMaxWidth(0.94f)
        .fillMaxHeight(0.90f)
        .testTag("dialog_vehicle_studio"),
      shape = RoundedCornerShape(14.dp),
      color = palette.panelSurface,
      border = BorderStroke(1.dp, palette.border),
      tonalElevation = 8.dp
    ) {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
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
            Icon(Icons.Default.DirectionsCar, contentDescription = null, tint = palette.accent)
            Text(
              "3D Vehicle & Aviation Studio",
              color = palette.textPrimary,
              fontSize = 15.sp,
              fontWeight = FontWeight.Bold
            )
          }
          IconButton(
            onClick = onDismiss,
            modifier = Modifier.size(48.dp).testTag("btn_close_vehicle_studio")
          ) {
            Icon(Icons.Default.Close, contentDescription = "Close Vehicle Studio", tint = palette.textPrimary)
          }
        }

        // Category Filter Row
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          listOf("All", "Ground", "Air", "Water").forEach { cat ->
            val sel = selectedCategory == cat
            FilterChip(
              selected = sel,
              onClick = { selectedCategory = cat },
              label = { Text(cat, fontSize = 11.sp) },
              colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = palette.accent,
                selectedLabelColor = palette.textOnAccent
              ),
              modifier = Modifier.defaultMinSize(minHeight = 36.dp).testTag("chip_veh_cat_${cat.lowercase()}")
            )
          }
        }

        Row(
          modifier = Modifier.weight(1f).fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          // Vehicle Presets List
          LazyColumn(
            modifier = Modifier.weight(1f).fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            items(filteredTypes, key = { it.name }) { type ->
              val isSelected = selectedType == type
              Surface(
                color = if (isSelected) palette.accent.copy(alpha = 0.16f) else palette.cardBg,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, if (isSelected) palette.accent else palette.border),
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable { selectedType = type }
                  .testTag("item_vehicle_${type.name.lowercase()}")
              ) {
                Row(
                  modifier = Modifier.padding(10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                  Box(
                    modifier = Modifier
                      .size(40.dp)
                      .background(if (isSelected) palette.accent else palette.darkBase, RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center
                  ) {
                    Icon(
                      when (type) {
                        VehicleType.AIRPLANE -> Icons.Default.Flight
                        VehicleType.HELICOPTER -> Icons.Default.AirplanemodeActive
                        VehicleType.BOAT -> Icons.Default.DirectionsBoat
                        VehicleType.MOTORCYCLE -> Icons.Default.TwoWheeler
                        VehicleType.TRUCK -> Icons.Default.LocalShipping
                        VehicleType.BUS -> Icons.Default.DirectionsBus
                        else -> Icons.Default.DirectionsCar
                      },
                      contentDescription = type.label,
                      tint = if (isSelected) palette.textOnAccent else palette.textPrimary
                    )
                  }
                  Column(modifier = Modifier.weight(1f)) {
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                      Text(type.label, color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                      Surface(color = palette.darkBase, shape = RoundedCornerShape(4.dp)) {
                        Text(type.category, color = palette.secondaryAccent, fontSize = 9.sp, modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp))
                      }
                    }
                    Text(type.description, color = palette.textSecondary, fontSize = 10.sp, maxLines = 2)
                  }
                }
              }
            }
          }

          // Configuration Panel
          Surface(
            color = palette.darkBase,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.weight(0.95f).fillMaxHeight()
          ) {
            LazyColumn(
              modifier = Modifier.fillMaxSize().padding(12.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
              item {
                Text("Paint & Trim", color = palette.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Row(
                  modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                  horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                  paintSwatches.forEachIndexed { idx, col ->
                    val sel = bodyColor == col
                    Box(
                      modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(col)
                        .border(if (sel) 2.5.dp else 1.dp, if (sel) palette.accentLight else palette.border, CircleShape)
                        .clickable { bodyColor = col }
                        .testTag("swatch_veh_paint_$idx")
                    )
                  }
                }
              }

              item {
                PrecisionSliderField(
                  label = "Scale",
                  value = scale,
                  range = 0.5f..2.2f,
                  unit = "x",
                  decimals = 2,
                  defaultValue = 1.0f,
                  onValueChange = { scale = it },
                  testTagPrefix = "veh_scale"
                )

                if (selectedType in setOf(VehicleType.SEDAN, VehicleType.SUV, VehicleType.SPORTS_CAR)) {
                  PrecisionSliderField(
                    label = "Open Hinged Doors",
                    value = doorOpenDeg,
                    range = 0f..65f,
                    unit = "°",
                    decimals = 0,
                    defaultValue = 0f,
                    onValueChange = { doorOpenDeg = it },
                    testTagPrefix = "veh_doors"
                  )
                }
              }

              item {
                HorizontalDivider(color = palette.border)
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Text("Headlights Emissive", color = palette.textPrimary, fontSize = 12.sp)
                  Switch(
                    checked = headlightsOn,
                    onCheckedChange = { headlightsOn = it },
                    modifier = Modifier.testTag("switch_veh_headlights")
                  )
                }

                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Text("Bake Wheel & Drive Animation", color = palette.textPrimary, fontSize = 12.sp)
                  Switch(
                    checked = animatePath,
                    onCheckedChange = { animatePath = it },
                    modifier = Modifier.testTag("switch_veh_animate")
                  )
                }

                if (animatePath) {
                  Text("Drive / Flight Path", color = palette.textSecondary, fontSize = 11.sp)
                  Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                  ) {
                    VehicleDrivePath.entries.forEach { path ->
                      FilterChip(
                        selected = drivePath == path,
                        onClick = { drivePath = path },
                        label = { Text(path.label, fontSize = 10.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                          selectedContainerColor = palette.accent,
                          selectedLabelColor = palette.textOnAccent
                        ),
                        modifier = Modifier.defaultMinSize(minHeight = 32.dp).testTag("chip_veh_path_${path.name.lowercase()}")
                      )
                    }
                  }

                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Text("Camera Follow Chase Cam", color = palette.textPrimary, fontSize = 12.sp)
                    Switch(
                      checked = cameraFollow,
                      onCheckedChange = { cameraFollow = it },
                      modifier = Modifier.testTag("switch_veh_cam_follow")
                    )
                  }
                }
              }

              item {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                  StudioCancelButton(
                    label = "Cancel",
                    onClick = onDismiss,
                    modifier = Modifier.weight(0.45f).height(48.dp),
                    testTag = "btn_cancel_vehicle_studio"
                  )
                  Button(
                    onClick = {
                      onSpawnVehicle(
                        VehicleBuildSpec(
                          type = selectedType,
                          bodyColor = bodyColor,
                          accentColor = accentColor,
                          doorOpenDeg = doorOpenDeg,
                          headlightsOn = headlightsOn,
                          animatePath = animatePath,
                          drivePath = drivePath,
                          cameraFollow = cameraFollow,
                          scale = scale
                        )
                      )
                      onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("btn_spawn_vehicle")
                  ) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = palette.textOnAccent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Add ${selectedType.label}", color = palette.textOnAccent, fontWeight = FontWeight.Bold, fontSize = 13.sp)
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
