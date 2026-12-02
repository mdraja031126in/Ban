package com.example.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.VideoCameraFront
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*

@Composable
fun Text3dGeneratorDialog(
  onGenerate: (String, Float) -> Unit,
  onDismiss: () -> Unit
) {
  var textInput by remember { mutableStateOf("IN3D ULTIMATE") }
  var extrusionDepth by remember { mutableFloatStateOf(0.4f) }

  AlertDialog(
    onDismissRequest = onDismiss,
    confirmButton = {
      Button(
        onClick = { if (textInput.isNotBlank()) onGenerate(textInput.trim(), extrusionDepth) },
        colors = ButtonDefaults.buttonColors(containerColor = BlenderOrange)
      ) {
        Text("Generate 3D Text")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel", color = TextSecondary) }
    },
    title = {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.Subtitles, null, tint = BlenderOrange)
        Spacer(Modifier.width(8.dp))
        Text("3D Typography & Text Studio", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
      }
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Type custom text to generate professional 3D extruded block letter geometry with bevel profiles:", color = TextSecondary, fontSize = 12.sp)

        OutlinedTextField(
          value = textInput,
          onValueChange = { textInput = it },
          label = { Text("Text Content") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
          colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = BlenderOrange,
            unfocusedBorderColor = BlenderBorder,
            focusedTextColor = TextPrimary,
            unfocusedTextColor = TextPrimary
          )
        )

        Text("Extrusion Depth: ${"%.2f".format(extrusionDepth)}", color = TextSecondary, fontSize = 12.sp)
        Slider(
          value = extrusionDepth,
          onValueChange = { extrusionDepth = it },
          valueRange = 0.1f..1.5f,
          colors = SliderDefaults.colors(thumbColor = BlenderOrange, activeTrackColor = BlenderOrange)
        )
      }
    },
    containerColor = BlenderPanelSurface,
    shape = RoundedCornerShape(12.dp)
  )
}

@Composable
fun TurntableVideoStudioDialog(
  onRenderVideo: (Int, Int) -> Unit,
  onDismiss: () -> Unit
) {
  var fps by remember { mutableIntStateOf(30) }
  var durationSec by remember { mutableIntStateOf(4) }

  AlertDialog(
    onDismissRequest = onDismiss,
    confirmButton = {
      Button(
        onClick = { onRenderVideo(fps, durationSec) },
        colors = ButtonDefaults.buttonColors(containerColor = BlenderOrange)
      ) {
        Icon(Icons.Default.VideoCameraFront, null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text("Export Turntable Animation")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel", color = TextSecondary) }
    },
    title = {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.VideoCameraFront, null, tint = BlenderCyan)
        Spacer(Modifier.width(8.dp))
        Text("3D Camera & Video Studio", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
      }
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Render smooth 360° turntable animations and frame sequences into your Downloads/IN3D_Studio folder:", color = TextSecondary, fontSize = 12.sp)

        Text("Frame Rate: $fps FPS", color = TextSecondary, fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          listOf(24, 30, 60).forEach { rate ->
            FilterChip(
              selected = fps == rate,
              onClick = { fps = rate },
              label = { Text("$rate FPS") },
              colors = FilterChipDefaults.filterChipColors(selectedContainerColor = BlenderOrange, selectedLabelColor = Color.White)
            )
          }
        }

        Text("Duration: $durationSec seconds (${fps * durationSec} total frames)", color = TextSecondary, fontSize = 12.sp)
        Slider(
          value = durationSec.toFloat(),
          onValueChange = { durationSec = it.toInt() },
          valueRange = 2f..10f,
          steps = 7,
          colors = SliderDefaults.colors(thumbColor = BlenderOrange, activeTrackColor = BlenderOrange)
        )
      }
    },
    containerColor = BlenderPanelSurface,
    shape = RoundedCornerShape(12.dp)
  )
}
