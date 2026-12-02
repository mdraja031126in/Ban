package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.*

@Composable
fun ImportCenterDialog(
  onLaunchFilePicker: () -> Unit,
  onSpawnSample: (String) -> Unit,
  onDismiss: () -> Unit
) {
  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = BlenderPanelSurface,
      border = BorderStroke(1.dp, BlenderBorder),
      modifier = Modifier
        .fillMaxWidth(0.92f)
        .widthIn(max = 640.dp)
        .heightIn(max = 600.dp)
        .testTag("dialog_import_center")
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(16.dp)
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Default.FileUpload, contentDescription = null, tint = BlenderCyan, modifier = Modifier.size(22.dp))
            Column {
              Text("Import Center", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
              Text("Load external 3D models or spawn smooth reference meshes", color = TextSecondary, fontSize = 11.sp)
            }
          }
          IconButton(
            onClick = onDismiss,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_close_import_center")
          ) {
            Icon(Icons.Default.Close, contentDescription = "Close Import Center", tint = TextPrimary)
          }
        }

        HorizontalDivider(color = BlenderBorder)

        Button(
          onClick = {
            onDismiss()
            onLaunchFilePicker()
          },
          colors = ButtonDefaults.buttonColors(containerColor = BlenderOrange),
          modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .testTag("btn_import_browse_device")
        ) {
          Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(8.dp))
          Text("Browse Device Storage (.GLB / .GLTF / .OBJ / .STL / .PLY / .SVG)", fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }

        Text("Supported 3D Formats", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          ImportFormatCard("GLB / glTF 2.0", "PBR Materials & Textures", Icons.Default.ViewInAr, BlenderOrange, Modifier.weight(1f)) {
            onDismiss(); onLaunchFilePicker()
          }
          ImportFormatCard("Wavefront OBJ", "Vertex Normals & UVs", Icons.Default.Category, BlenderCyan, Modifier.weight(1f)) {
            onDismiss(); onLaunchFilePicker()
          }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          ImportFormatCard("STL Mesh", "3D Print & CAD Solids", Icons.Default.Layers, BlenderGreen, Modifier.weight(1f)) {
            onDismiss(); onLaunchFilePicker()
          }
          ImportFormatCard("PLY / SVG", "Polygons & Extrude Vector", Icons.Default.Polyline, BlenderYellow, Modifier.weight(1f)) {
            onDismiss(); onLaunchFilePicker()
          }
        }

        HorizontalDivider(color = BlenderBorder)

        Text("Quick-Start Smooth Meshes & Statue Base", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          QuickSampleRow(
            title = "Human Statue / Character Figure",
            subtitle = "Proportioned smooth humanoid mesh with facial shape keys",
            icon = Icons.Default.AccessibilityNew,
            tint = BlenderOrange,
            testTag = "btn_sample_character"
          ) { onDismiss(); onSpawnSample("character") }

          QuickSampleRow(
            title = "High-Res UV Sphere (64x32 Smooth)",
            subtitle = "Outward smooth normals & UV coordinates",
            icon = Icons.Default.Circle,
            tint = BlenderCyan,
            testTag = "btn_sample_sphere"
          ) { onDismiss(); onSpawnSample("sphere") }

          QuickSampleRow(
            title = "Smooth Cylinder (64 Segments)",
            subtitle = "Curved smooth barrel with crisp top/bottom caps",
            icon = Icons.Default.ViewAgenda,
            tint = BlenderGreen,
            testTag = "btn_sample_cylinder"
          ) { onDismiss(); onSpawnSample("cylinder") }

          QuickSampleRow(
            title = "Subdivided Ground Plane (16x16)",
            subtitle = "Double-sided subdivided surface for staging & terrain",
            icon = Icons.Default.CropLandscape,
            tint = BlenderBlue,
            testTag = "btn_sample_plane"
          ) { onDismiss(); onSpawnSample("plane") }
        }
      }
    }
  }
}

@Composable
private fun ImportFormatCard(
  title: String,
  subtitle: String,
  icon: ImageVector,
  accent: Color,
  modifier: Modifier = Modifier,
  onClick: () -> Unit
) {
  Surface(
    color = BlenderCardBg,
    shape = RoundedCornerShape(10.dp),
    border = BorderStroke(1.dp, BlenderBorder),
    modifier = modifier
      .clip(RoundedCornerShape(10.dp))
      .clickable(onClick = onClick)
      .minimumInteractiveComponentSize()
  ) {
    Row(
      modifier = Modifier.padding(10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      Icon(icon, contentDescription = title, tint = accent, modifier = Modifier.size(20.dp))
      Column {
        Text(title, color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Text(subtitle, color = TextSecondary, fontSize = 10.sp)
      }
    }
  }
}

@Composable
private fun QuickSampleRow(
  title: String,
  subtitle: String,
  icon: ImageVector,
  tint: Color,
  testTag: String,
  onClick: () -> Unit
) {
  Surface(
    color = BlenderCardBg,
    shape = RoundedCornerShape(10.dp),
    border = BorderStroke(1.dp, BlenderBorder),
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(10.dp))
      .clickable(onClick = onClick)
      .minimumInteractiveComponentSize()
      .testTag(testTag)
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(title, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Text(subtitle, color = TextSecondary, fontSize = 11.sp)
      }
      Icon(Icons.Default.PlayArrow, contentDescription = "Spawn", tint = BlenderOrange, modifier = Modifier.size(20.dp))
    }
  }
}
