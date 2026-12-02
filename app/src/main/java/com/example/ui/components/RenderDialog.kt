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
import com.example.engine.VfxQualityTier
import com.example.engine.VfxRenderConfig
import com.example.engine.VfxSceneSnapshot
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
  vfxSnapshot: VfxSceneSnapshot = VfxSceneSnapshot(),
  onUpdateWorldSettings: (WorldSettings) -> Unit = {},
  onEnqueueRender: (String, Int, Int) -> Unit = { _, _, _ -> },
  onDismiss: () -> Unit,
  onSaveImage: (String, Int, Int) -> Unit
) {
  val scope = rememberCoroutineScope()
  var selectedResolution by remember { mutableStateOf("1080p FHD") }
  var isRendering by remember { mutableStateOf(false) }
  var renderComplete by remember { mutableStateOf(false) }
  var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }

  val vfxCfg = worldSettings.vfxRenderConfig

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
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedButton(
          onClick = {
            val safeTag = selectedResolution.replace(" ", "_")
            onEnqueueRender("IN3D_Queued_${safeTag}_${System.currentTimeMillis()}.png", targetDims.first, targetDims.second)
          },
          enabled = !isRendering
        ) {
          Text("Queue", fontSize = 11.sp, color = BlenderCyan)
        }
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
                  requestedHeight = 360,
                  vfx = vfxSnapshot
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
        Text("IN3D Photorealistic VFX Renderer", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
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
          "Multi-Pass PBR + Volumetrics + Caustics + Fresnel + GI + ACES Color Grading",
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
              .height(145.dp)
              .clip(RoundedCornerShape(6.dp))
              .background(BlenderDarkBase)
          )
        }

        Text("7 VFX Quality Tiers", color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          VfxQualityTier.entries.forEach { tier ->
            val sel = worldSettings.vfxQualityTier == tier
            FilterChip(
              selected = sel,
              onClick = {
                onUpdateWorldSettings(
                  worldSettings.copy(
                    vfxQualityTier = tier,
                    vfxRenderConfig = VfxRenderConfig.forTier(tier, worldSettings.lowMemoryMode)
                  )
                )
                renderComplete = false
              },
              label = { Text(tier.badge, fontSize = 10.sp) },
              colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = BlenderOrange,
                selectedLabelColor = Color.White,
                containerColor = BlenderCardBg,
                labelColor = TextPrimary
              ),
              modifier = Modifier.height(28.dp)
            )
          }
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
              colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = BlenderOrange,
                selectedLabelColor = Color.White,
                containerColor = BlenderCardBg,
                labelColor = TextPrimary
              ),
              modifier = Modifier.height(28.dp)
            )
          }
        }

        val toggleChipColors = FilterChipDefaults.filterChipColors(
          selectedContainerColor = BlenderOrange,
          selectedLabelColor = Color.White,
          containerColor = BlenderCardBg,
          labelColor = TextPrimary
        )
        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
          FilterChip(
            selected = worldSettings.aoEnabled,
            onClick = { onUpdateWorldSettings(worldSettings.copy(aoEnabled = !worldSettings.aoEnabled)); renderComplete = false },
            label = { Text("AO", fontSize = 10.sp) },
            colors = toggleChipColors,
            modifier = Modifier.height(28.dp)
          )
          FilterChip(
            selected = vfxCfg.causticsEnabled,
            onClick = { onUpdateWorldSettings(worldSettings.copy(vfxRenderConfig = vfxCfg.copy(causticsEnabled = !vfxCfg.causticsEnabled))); renderComplete = false },
            label = { Text("Caustics", fontSize = 10.sp) },
            colors = toggleChipColors,
            modifier = Modifier.height(28.dp)
          )
          FilterChip(
            selected = vfxCfg.volumetricLighting,
            onClick = { onUpdateWorldSettings(worldSettings.copy(vfxRenderConfig = vfxCfg.copy(volumetricLighting = !vfxCfg.volumetricLighting))); renderComplete = false },
            label = { Text("Vol Light", fontSize = 10.sp) },
            colors = toggleChipColors,
            modifier = Modifier.height(28.dp)
          )
          FilterChip(
            selected = vfxCfg.denoisingEnabled,
            onClick = { onUpdateWorldSettings(worldSettings.copy(vfxRenderConfig = vfxCfg.copy(denoisingEnabled = !vfxCfg.denoisingEnabled))); renderComplete = false },
            label = { Text("Denoise", fontSize = 10.sp) },
            colors = toggleChipColors,
            modifier = Modifier.height(28.dp)
          )
          FilterChip(
            selected = vfxCfg.acesToneMapping,
            onClick = { onUpdateWorldSettings(worldSettings.copy(vfxRenderConfig = vfxCfg.copy(acesToneMapping = !vfxCfg.acesToneMapping))); renderComplete = false },
            label = { Text("ACES", fontSize = 10.sp) },
            colors = toggleChipColors,
            modifier = Modifier.height(28.dp)
          )
          FilterChip(
            selected = worldSettings.dofEnabled,
            onClick = { onUpdateWorldSettings(worldSettings.copy(dofEnabled = !worldSettings.dofEnabled)); renderComplete = false },
            label = { Text("DOF", fontSize = 10.sp) },
            colors = toggleChipColors,
            modifier = Modifier.height(28.dp)
          )
          FilterChip(
            selected = worldSettings.motionBlurEnabled,
            onClick = { onUpdateWorldSettings(worldSettings.copy(motionBlurEnabled = !worldSettings.motionBlurEnabled)); renderComplete = false },
            label = { Text("Motion Blur", fontSize = 10.sp) },
            colors = toggleChipColors,
            modifier = Modifier.height(28.dp)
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
          Text("Low Memory Mode active: 4K output automatically caps to 1280x720 for 4GB stability.", color = BlenderYellow, fontSize = 10.sp)
        }

        Text("Render Samples: ${vfxCfg.renderSamples} • GI Bounces: ${vfxCfg.giBounces} • Exposure: ${"%.2f".format(vfxCfg.colorGradingExposure)}", color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        Slider(
          value = vfxCfg.renderSamples.toFloat(),
          onValueChange = {
            onUpdateWorldSettings(worldSettings.copy(vfxRenderConfig = vfxCfg.copy(renderSamples = it.toInt())))
            renderComplete = false
          },
          valueRange = 8f..256f,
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
            Text(
              "Tier: ${worldSettings.vfxQualityTier.label} | ${objects.size} objs • $totalVerts verts • $totalFaces faces",
              color = TextMuted,
              fontSize = 10.sp
            )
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
