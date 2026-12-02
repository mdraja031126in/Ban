package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import com.example.physics.FurPreset
import com.example.physics.GroomTool
import com.example.ui.theme.*
import com.example.viewmodel.StudioViewModel

@Composable
fun FurStudioDialog(
  viewModel: StudioViewModel,
  onDismiss: () -> Unit
) {
  val furConfig by viewModel.furConfig.collectAsState()
  val activeGroomTool by viewModel.activeGroomTool.collectAsState()
  val isGroomingActive by viewModel.isFurGroomingActive.collectAsState()
  val selectedObj = viewModel.selectedObject

  var selectedCategory by remember { mutableStateOf("Presets") }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Card(
      modifier = Modifier
        .fillMaxWidth(0.94f)
        .fillMaxHeight(0.88f)
        .testTag("dialog_fur_studio"),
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
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Default.Pets, null, tint = BlenderOrange, modifier = Modifier.size(22.dp))
            Text("3D FUR, HAIR & FABRIC STUDIO", fontWeight = FontWeight.Bold, color = TextPrimary, fontSize = 14.sp)
          }
          IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
            Icon(Icons.Default.Close, null, tint = TextSecondary, modifier = Modifier.size(18.dp))
          }
        }

        Spacer(Modifier.height(8.dp))

        // Target Object & Enable Toggle
        Row(
          modifier = Modifier.fillMaxWidth().background(BlenderDarkBase, RoundedCornerShape(8.dp)).padding(8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          Text("Target: ${selectedObj?.name ?: "None Selected"}", fontSize = 11.sp, color = TextSecondary)
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Enable Fur:", fontSize = 11.sp, color = TextPrimary)
            Switch(
              checked = furConfig.enabled,
              onCheckedChange = { viewModel.toggleFurOnSelected(it) },
              colors = SwitchDefaults.colors(checkedThumbColor = BlenderOrange, checkedTrackColor = Color(0xFFE65100))
            )
          }
        }

        Spacer(Modifier.height(8.dp))

        // Tabs
        val tabs = listOf("Presets", "Parameters", "Grooming Tools", "Colors")
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          tabs.forEach { tab ->
            val sel = selectedCategory == tab
            Box(
              modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(6.dp))
                .background(if (sel) BlenderOrange else BlenderCardBg)
                .clickable { selectedCategory = tab }
                .padding(vertical = 6.dp),
              contentAlignment = Alignment.Center
            ) {
              Text(tab, fontSize = 10.sp, fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal, color = if (sel) Color.White else TextPrimary)
            }
          }
        }

        Spacer(Modifier.height(10.dp))

        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          when (selectedCategory) {
            "Presets" -> {
              item {
                Text("READY-MADE FUR & FABRIC PRESETS", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = BlenderOrange)
                Spacer(Modifier.height(4.dp))
              }
              val presets = FurPreset.values()
              items(presets.toList().chunked(2)) { pair ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  pair.forEach { p ->
                    val isCur = furConfig.preset == p
                    Button(
                      onClick = { viewModel.applyFurPreset(p) },
                      colors = ButtonDefaults.buttonColors(
                        containerColor = if (isCur) BlenderOrange else BlenderCardBg
                      ),
                      shape = RoundedCornerShape(6.dp),
                      modifier = Modifier.weight(1f).height(44.dp)
                    ) {
                      Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(p.label, fontSize = 10.sp, color = if (isCur) Color.White else TextPrimary, fontWeight = FontWeight.Bold)
                        Text(p.category, fontSize = 8.sp, color = TextSecondary)
                      }
                    }
                  }
                }
              }
            }

            "Parameters" -> {
              item {
                Text("STRAND GEOMETRY PARAMETERS", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = BlenderOrange)
                Spacer(Modifier.height(6.dp))

                Text("Strand Length: ${"%.2f".format(furConfig.length)}m", fontSize = 11.sp, color = TextSecondary)
                Slider(
                  value = furConfig.length,
                  onValueChange = {
                    furConfig.length = it
                    selectedObj?.getActiveMesh()?.let { m -> viewModel.furEngine.generateFromMesh(m) }
                  },
                  valueRange = 0.05f..1.5f
                )

                Text("Strand Density: ${furConfig.strandCount} fibers", fontSize = 11.sp, color = TextSecondary)
                Slider(
                  value = furConfig.strandCount.toFloat(),
                  onValueChange = {
                    furConfig.strandCount = it.toInt()
                    selectedObj?.getActiveMesh()?.let { m -> viewModel.furEngine.generateFromMesh(m) }
                  },
                  valueRange = 50f..450f
                )

                Text("Curvature & Bend: ${"%.2f".format(furConfig.curvature)}", fontSize = 11.sp, color = TextSecondary)
                Slider(
                  value = furConfig.curvature,
                  onValueChange = {
                    furConfig.curvature = it
                    selectedObj?.getActiveMesh()?.let { m -> viewModel.furEngine.generateFromMesh(m) }
                  },
                  valueRange = 0f..1f
                )

                Text("Waviness / Curl: ${"%.2f".format(furConfig.waviness)}", fontSize = 11.sp, color = TextSecondary)
                Slider(
                  value = furConfig.waviness,
                  onValueChange = {
                    furConfig.waviness = it
                    selectedObj?.getActiveMesh()?.let { m -> viewModel.furEngine.generateFromMesh(m) }
                  },
                  valueRange = 0f..1f
                )

                Text("Clumping Strength: ${"%.2f".format(furConfig.clumping)}", fontSize = 11.sp, color = TextSecondary)
                Slider(
                  value = furConfig.clumping,
                  onValueChange = { furConfig.clumping = it },
                  valueRange = 0f..1f
                )

                Text("Wind Influence: ${"%.2f".format(furConfig.windStrength)}", fontSize = 11.sp, color = TextSecondary)
                Slider(
                  value = furConfig.windStrength,
                  onValueChange = { furConfig.windStrength = it },
                  valueRange = 0f..1f
                )
              }
            }

            "Grooming Tools" -> {
              item {
                Text("INTERACTIVE GROOMING BRUSHES", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = BlenderOrange)
                Text("Select brush and drag over 3D model to comb, cut, or shape fur strands", fontSize = 10.sp, color = TextSecondary)
                Spacer(Modifier.height(6.dp))
              }
              val tools = GroomTool.values()
              items(tools.toList().chunked(3)) { rowItems ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  rowItems.forEach { t ->
                    val isCur = activeGroomTool == t && isGroomingActive
                    Button(
                      onClick = { viewModel.setGroomTool(t) },
                      colors = ButtonDefaults.buttonColors(
                        containerColor = if (isCur) BlenderOrange else BlenderCardBg
                      ),
                      shape = RoundedCornerShape(6.dp),
                      modifier = Modifier.weight(1f).height(40.dp)
                    ) {
                      Text(t.label, fontSize = 9.sp, color = if (isCur) Color.White else TextPrimary)
                    }
                  }
                }
              }
            }

            "Colors" -> {
              item {
                Text("HAIR ROOT & TIP COLOR", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = BlenderOrange)
                Spacer(Modifier.height(6.dp))

                Text("Root Color Palette:", fontSize = 11.sp, color = TextSecondary)
                val rootColors = listOf(
                  Color(0xFF3E2723), Color(0xFF4E342E), Color(0xFF795548),
                  Color(0xFF212121), Color(0xFFE65100), Color(0xFFF57F17),
                  Color(0xFF880E4F), Color(0xFF311B92), Color(0xFF004D40)
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  rootColors.forEach { c ->
                    Box(
                      modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(c)
                        .clickable { furConfig.rootColor = c }
                    )
                  }
                }

                Spacer(Modifier.height(12.dp))
                Text("Tip Highlight Palette:", fontSize = 11.sp, color = TextSecondary)
                val tipColors = listOf(
                  Color(0xFFFFCC80), Color(0xFFFFE082), Color(0xFFD7CCC8),
                  Color(0xFFFAFAFA), Color(0xFFFFB74D), Color(0xFFFFF59D),
                  Color(0xFFF48FB1), Color(0xFFB39DDB), Color(0xFF80CBC4)
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  tipColors.forEach { c ->
                    Box(
                      modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(c)
                        .clickable { furConfig.tipColor = c }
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
}
