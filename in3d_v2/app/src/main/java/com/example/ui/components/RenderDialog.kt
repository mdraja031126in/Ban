package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.Camera3D
import com.example.engine.SceneObject
import com.example.engine.WorldSettings
import com.example.io.FileExportHelper
import com.example.model3d.HdriPreset
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun RenderDialog(
  objects: List<SceneObject>,
  camera: Camera3D,
  worldSettings: WorldSettings,
  onUpdateWorldSettings: (WorldSettings) -> Unit = {},
  onDismiss: () -> Unit,
  onSaveImage: (String, Int, Int) -> Unit
) {
  val scope = rememberCoroutineScope()
  var selectedResolution by remember { mutableStateOf("1080p FHD") }
  var selectedSamples by remember { mutableIntStateOf(64) }
  var isRendering by remember { mutableStateOf(false) }
  var renderComplete by remember { mutableStateOf(false) }
  var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }

  DisposableEffect(Unit) {
    onDispose {
      previewBitmap?.let { if (!it.isRecycled) it.recycle() }
      previewBitmap = null
    }
  }

  val targetDims = when (selectedResolution) {
    "720p HD" -> 1280 to 720
    "4K UHD" -> 3840 to 2160
    else -> 1920 to 1080
  }

  AlertDialog(
    onDismissRequest = { if (!isRendering) onDismiss() },
    confirmButton = {
      Button(
        onClick = {
          if (!renderComplete) {
            isRendering = true
            scope.launch {
              val bmp = FileExportHelper.renderSceneToBitmap(
                objects = objects,
                camera = camera,
                worldSettings = worldSettings,
                requestedWidth = 640,
                requestedHeight = 360
              )
              previewBitmap?.let { if (!it.isRecycled) it.recycle() }
              previewBitmap = bmp
              isRendering = false
              renderComplete = bmp != null
            }
          } else {
            val safeTag = selectedResolution.replace(" ", "_")
            onSaveImage("IN3D_Render_${safeTag}_${System.currentTimeMillis()}.png", targetDims.first, targetDims.second)
            onDismiss()
          }
        },
        enabled = !isRendering,
        colors = ButtonDefaults.buttonColors(containerColor = BlenderOrange),
        modifier = Modifier.testTag("btn_confirm_render")
      ) {
        if (isRendering) {
          CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
          Spacer(Modifier.width(6.dp))
          Text("Rendering...")
        } else {
          Icon(if (renderComplete) Icons.Default.Download else Icons.Default.AutoAwesome, null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(6.dp))
          Text(if (renderComplete) "Save ${selectedResolution} PNG" else "Render Preview")
        }
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss, enabled = !isRendering) {
        Text("Close", color = TextSecondary)
      }
    },
    title = {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.AutoAwesome, null, tint = BlenderOrange, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text("IN3D PBR Render Engine", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
      }
    },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Text(
          "Software PBR Rasterizer (HDRI + AO + Glass Fresnel + Shadows + DOF + Motion Blur)",
          color = TextSecondary,
          fontSize = 11.sp
        )

        if (previewBitmap != null && !previewBitmap!!.isRecycled) {
          Image(
            bitmap = previewBitmap!!.asImageBitmap(),
            contentDescription = "Rendered Preview",
            contentScale = ContentScale.Crop,
            modifier = Modifier
              .fillMaxWidth()
              .height(140.dp)
              .clip(RoundedCornerShape(6.dp))
              .background(BlenderDarkBase)
          )
        }

        Text("HDRI Environment", color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          HdriPreset.entries.forEach { preset ->
            val sel = worldSettings.hdriPreset == preset
            FilterChip(
              selected = sel,
              onClick = {
                onUpdateWorldSettings(worldSettings.copy(hdriPreset = preset))
                renderComplete = false
              },
              label = { Text(preset.label, fontSize = 10.sp) },
              colors = FilterChipDefaults.filterChipColors(selectedContainerColor = BlenderOrange, selectedLabelColor = Color.White),
              modifier = Modifier.height(26.dp)
            )
          }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          FilterChip(
            selected = worldSettings.aoEnabled,
            onClick = { onUpdateWorldSettings(worldSettings.copy(aoEnabled = !worldSettings.aoEnabled)); renderComplete = false },
            label = { Text("AO", fontSize = 10.sp) },
            modifier = Modifier.height(26.dp)
          )
          FilterChip(
            selected = worldSettings.dofEnabled,
            onClick = { onUpdateWorldSettings(worldSettings.copy(dofEnabled = !worldSettings.dofEnabled)); renderComplete = false },
            label = { Text("DOF", fontSize = 10.sp) },
            modifier = Modifier.height(26.dp)
          )
          FilterChip(
            selected = worldSettings.motionBlurEnabled,
            onClick = { onUpdateWorldSettings(worldSettings.copy(motionBlurEnabled = !worldSettings.motionBlurEnabled)); renderComplete = false },
            label = { Text("Motion Blur", fontSize = 10.sp) },
            modifier = Modifier.height(26.dp)
          )
        }

        Text("Resolution", color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          listOf("720p HD", "1080p FHD", "4K UHD").forEach { res ->
            val isSelected = (res == selectedResolution)
            Box(
              modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(4.dp))
                .background(if (isSelected) BlenderOrange else BlenderCardBg)
                .clickable(enabled = !isRendering) {
                  selectedResolution = res
                }
                .padding(vertical = 6.dp),
              contentAlignment = Alignment.Center
            ) {
              Text(
                res,
                color = if (isSelected) Color.White else TextPrimary,
                fontSize = 10.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
              )
            }
          }
        }

        if (worldSettings.lowMemoryMode && selectedResolution == "4K UHD") {
          Text("Low Memory Mode active: 4K output automatically caps to 1280x720 for stability.", color = BlenderYellow, fontSize = 10.sp)
        }

        Text("AA / Quality Pass Samples: $selectedSamples", color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        Slider(
          value = selectedSamples.toFloat(),
          onValueChange = { selectedSamples = it.toInt() },
          valueRange = 16f..128f,
          steps = 3,
          colors = SliderDefaults.colors(thumbColor = BlenderOrange, activeTrackColor = BlenderOrange)
        )

        val totalVerts = objects.sumOf { it.mesh?.vertices?.size ?: 0 }
        val totalFaces = objects.sumOf { it.mesh?.faces?.size ?: 0 }

        Card(
          colors = CardDefaults.cardColors(containerColor = BlenderDarkBase),
          shape = RoundedCornerShape(6.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(8.dp)) {
            Text("Scene: ${objects.size} objs • $totalVerts verts • $totalFaces faces", color = TextMuted, fontSize = 10.sp)
            if (renderComplete) {
              Spacer(Modifier.height(4.dp))
              Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Check, null, tint = BlenderGreen, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text("Render completed! Ready to save.", color = BlenderGreen, fontSize = 11.sp, fontWeight = FontWeight.Bold)
              }
            }
          }
        }
      }
    },
    containerColor = BlenderPanelSurface,
    shape = RoundedCornerShape(10.dp)
  )
}
