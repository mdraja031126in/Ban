package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.engine.SceneObject
import com.example.model3d.Vec3
import com.example.physics.DestructionPreset

@Composable
fun DestructionStudioDialog(
  selectedObject: SceneObject?,
  allObjects: List<SceneObject>,
  onDismiss: () -> Unit,
  onFractureObject: (preset: DestructionPreset, fragCount: Int, impactPoint: Vec3, impactForce: Float) -> Unit,
  onCharacterImpact: (charObj: SceneObject, targetObj: SceneObject, preset: DestructionPreset, isKick: Boolean) -> Unit,
  modifier: Modifier = Modifier
) {
  var selectedPreset by remember { mutableStateOf(DestructionPreset.CONCRETE_WALL) }
  var fragmentCount by remember { mutableFloatStateOf(16f) }
  var impactForce by remember { mutableFloatStateOf(18f) }
  var impactPointX by remember { mutableFloatStateOf(0f) }
  var impactPointY by remember { mutableFloatStateOf(0f) }
  var impactPointZ by remember { mutableFloatStateOf(0f) }

  // Character impact selection
  val characters = remember(allObjects) {
    allObjects.filter { it.name.contains("Human", ignoreCase = true) || it.name.contains("Robot", ignoreCase = true) || it.name.contains("Character", ignoreCase = true) }
  }
  var selectedCharId by remember { mutableStateOf(characters.firstOrNull()?.id ?: "") }

  Dialog(onDismissRequest = onDismiss) {
    Surface(
      modifier = modifier
        .fillMaxWidth()
        .heightIn(max = 680.dp),
      shape = RoundedCornerShape(20.dp),
      color = MaterialTheme.colorScheme.surface,
      tonalElevation = 6.dp
    ) {
      Column(
        modifier = Modifier
          .padding(20.dp)
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
      ) {
        // Header
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Icon(
              Icons.Default.BrokenImage,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.error,
              modifier = Modifier.size(24.dp)
            )
            Text(
              "Object Destruction Studio",
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
          }
          IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Default.Close, contentDescription = "Close")
          }
        }

        Spacer(Modifier.height(4.dp))
        Text(
          "Physically slice 3D meshes into individual rigid body fragments with real Voronoi fracture and kinetic impulses.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(14.dp))

        // Selected Target Banner
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = if (selectedObject != null) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer,
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Icon(
              imageVector = if (selectedObject != null) Icons.Default.CheckCircle else Icons.Default.Warning,
              contentDescription = null,
              tint = if (selectedObject != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
            )
            Column {
              Text(
                text = if (selectedObject != null) "Target: ${selectedObject.name}" else "No 3D Object Selected",
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
              )
              Text(
                text = if (selectedObject != null) "Ready for procedural cell fragmentation" else "Please select an object in the viewport first",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
          }
        }

        Spacer(Modifier.height(14.dp))

        Text(
          "Destruction Presets",
          style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
        )
        Spacer(Modifier.height(6.dp))

        // Preset Grid
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          val presets = DestructionPreset.values()
          for (chunk in presets.toList().chunked(2)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              for (preset in chunk) {
                val isSelected = selectedPreset == preset
                Surface(
                  shape = RoundedCornerShape(10.dp),
                  color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                  border = if (isSelected) androidx.compose.foundation.BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                  modifier = Modifier
                    .weight(1f)
                    .clickable { selectedPreset = preset }
                ) {
                  Column(modifier = Modifier.padding(10.dp)) {
                    Text(
                      text = preset.label,
                      style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                      color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                      text = "${preset.fragmentCount} pieces • ${preset.debrisSpeed} m/s",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.outline
                    )
                  }
                }
              }
            }
          }
        }

        Spacer(Modifier.height(14.dp))

        // Fragment Count Slider
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          Text("Fragment Count", style = MaterialTheme.typography.bodySmall)
          Text("${fragmentCount.toInt()} shards", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold))
        }
        Slider(
          value = fragmentCount,
          onValueChange = { fragmentCount = it },
          valueRange = 4f..48f,
          steps = 10
        )

        // Impact Force Slider
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          Text("Impact Impulse Force", style = MaterialTheme.typography.bodySmall)
          Text("${impactForce.toInt()} N", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold))
        }
        Slider(
          value = impactForce,
          onValueChange = { impactForce = it },
          valueRange = 2f..80f
        )

        Spacer(Modifier.height(12.dp))

        // Fracture Button
        Button(
          onClick = {
            if (selectedObject != null) {
              val point = Vec3(
                selectedObject.transform.position.x + impactPointX,
                selectedObject.transform.position.y + impactPointY,
                selectedObject.transform.position.z + impactPointZ
              )
              onFractureObject(selectedPreset, fragmentCount.toInt(), point, impactForce)
              onDismiss()
            }
          },
          enabled = selectedObject != null,
          modifier = Modifier.fillMaxWidth(),
          colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.error,
            contentColor = Color.White
          ),
          shape = RoundedCornerShape(12.dp)
        ) {
          Icon(Icons.Default.Grain, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(8.dp))
          Text("Fracture & Explode Object (${selectedPreset.label})")
        }

        Spacer(Modifier.height(16.dp))

        // Character Punch / Kick Section
        if (characters.isNotEmpty() && selectedObject != null) {
          Text(
            "Character Kinetic Impact",
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
          )
          Spacer(Modifier.height(6.dp))

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            val charObj = characters.firstOrNull { it.id == selectedCharId } ?: characters.first()
            OutlinedButton(
              onClick = {
                onCharacterImpact(charObj, selectedObject, selectedPreset, false)
                onDismiss()
              },
              modifier = Modifier.weight(1f),
              shape = RoundedCornerShape(10.dp)
            ) {
              Icon(Icons.Default.SportsMartialArts, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("Punch Strike", fontSize = 12.sp)
            }

            OutlinedButton(
              onClick = {
                onCharacterImpact(charObj, selectedObject, selectedPreset, true)
                onDismiss()
              },
              modifier = Modifier.weight(1f),
              shape = RoundedCornerShape(10.dp)
            ) {
              Icon(Icons.Default.DirectionsRun, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("Kick Strike", fontSize = 12.sp)
            }
          }
        }
      }
    }
  }
}
