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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.animation.FacialExpression
import com.example.model3d.CharacterBodyType
import com.example.model3d.CharacterPresetInfo
import com.example.model3d.CharacterStudio
import com.example.model3d.ClothingStyle
import com.example.model3d.HairStylePreset
import com.example.ui.theme.*

@Composable
fun CharacterLibraryDialog(
  onSpawnCharacter: (
    preset: CharacterPresetInfo,
    heightScale: Float,
    shoulderWidth: Float,
    limbThickness: Float,
    materialPreset: String,
    withRig: Boolean,
    withShapeKeys: Boolean,
    withWalkCycle: Boolean,
    clothingStyle: ClothingStyle,
    hairStyle: HairStylePreset,
    initialExpression: FacialExpression
  ) -> Unit,
  onDismiss: () -> Unit
) {
  val library = remember { CharacterStudio.getBuiltInCharacterLibrary() }
  var selectedPreset by remember { mutableStateOf(library.first()) }

  var heightScale by remember { mutableFloatStateOf(1.0f) }
  var shoulderWidth by remember { mutableFloatStateOf(1.0f) }
  var limbThickness by remember { mutableFloatStateOf(1.0f) }
  var materialPreset by remember { mutableStateOf(selectedPreset.materialPreset) }
  var clothingStyle by remember { mutableStateOf(ClothingStyle.CASUAL_TUNIC) }
  var hairStyle by remember { mutableStateOf(HairStylePreset.SHORT) }
  var initialExpression by remember { mutableStateOf(FacialExpression.NEUTRAL) }
  var withRig by remember { mutableStateOf(false) }
  var withShapeKeys by remember { mutableStateOf(true) }
  var withWalkCycle by remember { mutableStateOf(false) }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Surface(
      modifier = Modifier
        .fillMaxWidth(0.94f)
        .fillMaxHeight(0.90f),
      shape = RoundedCornerShape(14.dp),
      color = BlenderPanelSurface,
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
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Default.AccessibilityNew, contentDescription = null, tint = BlenderOrange)
            Text(
              "3D Character & Creature Library",
              color = TextPrimary,
              fontSize = 16.sp,
              fontWeight = FontWeight.Bold
            )
            Surface(
              color = BlenderCardBg,
              shape = RoundedCornerShape(10.dp)
            ) {
              Text(
                "Offline Models",
                color = BlenderCyan,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
              )
            }
          }

          IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp).testTag("btn_close_char_lib")) {
            Icon(Icons.Default.Close, contentDescription = "Close", tint = TextPrimary)
          }
        }

        // Two-pane layout on wide screens or stacked on compact
        Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
          // Left: Character Model List
          LazyColumn(
            modifier = Modifier.weight(1.1f).fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            items(library, key = { it.id }) { preset ->
              val isSelected = preset.id == selectedPreset.id
              Surface(
                color = if (isSelected) BlenderOrange.copy(alpha = 0.15f) else BlenderCardBg,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, if (isSelected) BlenderOrange else BlenderBorder),
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable {
                    selectedPreset = preset
                    materialPreset = preset.materialPreset
                  }
                  .testTag("item_char_${preset.id}")
              ) {
                Row(
                  modifier = Modifier.padding(10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                  Box(
                    modifier = Modifier
                      .size(42.dp)
                      .background(if (isSelected) BlenderOrange else BlenderDarkBase, RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center
                  ) {
                    Icon(
                      when (preset.bodyType) {
                        CharacterBodyType.CYBER_ROBOT -> Icons.Default.SmartToy
                        CharacterBodyType.CREATURE -> Icons.Default.Pets
                        CharacterBodyType.QUADRUPED -> Icons.Default.Pets
                        CharacterBodyType.ANATOMY_REFERENCE -> Icons.Default.Science
                        else -> Icons.Default.Person
                      },
                      contentDescription = null,
                      tint = Color.White,
                      modifier = Modifier.size(22.dp)
                    )
                  }

                  Column(modifier = Modifier.weight(1f)) {
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                      Text(preset.name, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                      Surface(color = BlenderDarkBase, shape = RoundedCornerShape(4.dp)) {
                        Text(preset.category, color = TextSecondary, fontSize = 9.sp, modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp))
                      }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(preset.description, color = TextSecondary, fontSize = 10.sp, maxLines = 2)
                    Spacer(Modifier.height(4.dp))
                    Text("~${preset.estimatedPolys} Polygons • 16 Bones • UV Unwrapped", color = BlenderOrangeLight, fontSize = 9.sp)
                  }
                }
              }
            }
          }

          // Right: Properties & Tuning Controls
          Surface(
            color = BlenderDarkBase,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.weight(0.9f).fillMaxHeight()
          ) {
            LazyColumn(
              modifier = Modifier.fillMaxSize().padding(12.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
              item {
                Text("Model Configuration", color = BlenderOrange, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(selectedPreset.name, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(selectedPreset.description, color = TextSecondary, fontSize = 11.sp)
              }

              item {
                HorizontalDivider(color = BlenderBorder)
                Text("Proportions & Scale", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))

                Text("Height Scale: ${"%.2f".format(heightScale)}x", color = TextSecondary, fontSize = 10.sp)
                Slider(value = heightScale, onValueChange = { heightScale = it }, valueRange = 0.6f..1.5f, modifier = Modifier.height(28.dp))

                Text("Torso / Shoulder Width: ${"%.2f".format(shoulderWidth)}x", color = TextSecondary, fontSize = 10.sp)
                Slider(value = shoulderWidth, onValueChange = { shoulderWidth = it }, valueRange = 0.7f..1.5f, modifier = Modifier.height(28.dp))

                Text("Limb Thickness: ${"%.2f".format(limbThickness)}x", color = TextSecondary, fontSize = 10.sp)
                Slider(value = limbThickness, onValueChange = { limbThickness = it }, valueRange = 0.7f..1.5f, modifier = Modifier.height(28.dp))
              }

              item {
                Text("Clothing & Accessories", color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Row(
                  modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                  horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                  ClothingStyle.entries.forEach { style ->
                    FilterChip(
                      selected = clothingStyle == style,
                      onClick = { clothingStyle = style },
                      label = { Text(style.label, fontSize = 10.sp) },
                      colors = FilterChipDefaults.filterChipColors(selectedContainerColor = BlenderOrange, selectedLabelColor = Color.White),
                      modifier = Modifier.defaultMinSize(minHeight = 32.dp).testTag("chip_clothing_${style.name.lowercase()}")
                    )
                  }
                }
              }

              item {
                Text("Hairstyle / Headgear", color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Row(
                  modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                  horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                  HairStylePreset.entries.forEach { hair ->
                    FilterChip(
                      selected = hairStyle == hair,
                      onClick = { hairStyle = hair },
                      label = { Text(hair.label, fontSize = 10.sp) },
                      colors = FilterChipDefaults.filterChipColors(selectedContainerColor = BlenderCyan, selectedLabelColor = Color.Black),
                      modifier = Modifier.defaultMinSize(minHeight = 32.dp).testTag("chip_hair_${hair.name.lowercase()}")
                    )
                  }
                }
              }

              item {
                Text("Initial Facial Expression", color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Row(
                  modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                  horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                  FacialExpression.entries.forEach { expr ->
                    FilterChip(
                      selected = initialExpression == expr,
                      onClick = { initialExpression = expr },
                      label = { Text(expr.label, fontSize = 10.sp) },
                      colors = FilterChipDefaults.filterChipColors(selectedContainerColor = BlenderOrange, selectedLabelColor = Color.White),
                      modifier = Modifier.defaultMinSize(minHeight = 32.dp).testTag("chip_expr_${expr.name.lowercase()}")
                    )
                  }
                }
              }

              item {
                Text("Default Material Preset", color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Row(
                  modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                  horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                  CharacterStudio.getAvailableMaterialPresets().forEach { mat ->
                    FilterChip(
                      selected = materialPreset == mat,
                      onClick = { materialPreset = mat },
                      label = { Text(mat, fontSize = 10.sp) },
                      colors = FilterChipDefaults.filterChipColors(selectedContainerColor = BlenderOrange, selectedLabelColor = Color.White),
                      modifier = Modifier.defaultMinSize(minHeight = 32.dp)
                    )
                  }
                }
              }

              item {
                HorizontalDivider(color = BlenderBorder)
                Text("Rigging & Animation", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))

                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Text("Add Armature Skeleton", color = TextSecondary, fontSize = 11.sp)
                  Switch(checked = withRig, onCheckedChange = { withRig = it })
                }

                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Text("Facial Expression Keys", color = TextSecondary, fontSize = 11.sp)
                  Switch(checked = withShapeKeys, onCheckedChange = { withShapeKeys = it })
                }

                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Text("Auto Walk Cycle Track", color = TextSecondary, fontSize = 11.sp)
                  Switch(checked = withWalkCycle, onCheckedChange = { withWalkCycle = it })
                }
              }

              item {
                Spacer(Modifier.height(4.dp))
                Button(
                  onClick = {
                    onSpawnCharacter(
                      selectedPreset,
                      heightScale,
                      shoulderWidth,
                      limbThickness,
                      materialPreset,
                      withRig,
                      withShapeKeys,
                      withWalkCycle,
                      clothingStyle,
                      hairStyle,
                      initialExpression
                    )
                    onDismiss()
                  },
                  colors = ButtonDefaults.buttonColors(containerColor = BlenderOrange),
                  modifier = Modifier.fillMaxWidth().height(48.dp).testTag("btn_spawn_character")
                ) {
                  Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(6.dp))
                  Text("Add Character to Scene", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
              }
            }
          }
        }
      }
    }
  }
}
