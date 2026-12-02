package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog

data class ShortcutEntry(val key: String, val action: String, val category: String)

@Composable
fun KeyboardShortcutsDialog(
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier
) {
  val shortcuts = listOf(
    // Transformation
    ShortcutEntry("G", "Grab / Translate Tool", "Transform"),
    ShortcutEntry("R", "Rotate Tool", "Transform"),
    ShortcutEntry("S", "Scale Tool", "Transform"),
    ShortcutEntry("X / Y / Z", "Constrain Axis (during transform)", "Transform"),
    ShortcutEntry("Shift + A", "Add Primitive / Character / Light Menu", "Modeling"),
    ShortcutEntry("Tab", "Toggle Object / Edit Mode", "Modeling"),
    ShortcutEntry("Delete / X", "Delete Selected Object", "Modeling"),
    // Viewport
    ShortcutEntry("NumPad 1", "Front View", "Navigation"),
    ShortcutEntry("NumPad 3", "Side (Right) View", "Navigation"),
    ShortcutEntry("NumPad 7", "Top View", "Navigation"),
    ShortcutEntry("NumPad 5", "Toggle Perspective / Orthographic", "Navigation"),
    ShortcutEntry("NumPad 0", "Active Camera View", "Navigation"),
    ShortcutEntry("Middle Mouse Drag", "Orbit 3D Viewport", "Mouse"),
    ShortcutEntry("Shift + Middle Drag", "Pan 3D Viewport", "Mouse"),
    ShortcutEntry("Mouse Wheel Scroll", "Zoom In / Out", "Mouse"),
    ShortcutEntry("Right Click", "Context Menu", "Mouse"),
    // System
    ShortcutEntry("Ctrl + Z", "Undo Action", "General"),
    ShortcutEntry("Ctrl + Shift + Z", "Redo Action", "General"),
    ShortcutEntry("F3", "Search Operator & Tools", "General"),
    ShortcutEntry("F11", "Toggle Fullscreen Mode", "General"),
    ShortcutEntry("F12", "Render High-Res Still / Frame", "Rendering"),
    ShortcutEntry("N", "Toggle Properties Sidebar", "Workspace"),
    ShortcutEntry("T", "Toggle Tool Shelf Sidebar", "Workspace")
  )

  Dialog(onDismissRequest = onDismiss) {
    Surface(
      modifier = modifier
        .fillMaxWidth()
        .heightIn(max = 620.dp),
      shape = RoundedCornerShape(20.dp),
      color = MaterialTheme.colorScheme.surface,
      tonalElevation = 6.dp
    ) {
      Column(
        modifier = Modifier
          .padding(20.dp)
          .fillMaxWidth()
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
              Icons.Default.Keyboard,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(24.dp)
            )
            Text(
              "Blender Keyboard & Mouse Shortcuts",
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
          }
          IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Default.Close, contentDescription = "Close")
          }
        }

        Spacer(Modifier.height(4.dp))
        Text(
          "Use physical or external USB/Bluetooth keyboard and mouse for desktop-grade 3D editing speed.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(14.dp))

        LazyColumn(
          modifier = Modifier
            .weight(1f, fill = false)
            .fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          items(shortcuts) { item ->
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
              modifier = Modifier.fillMaxWidth()
            ) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
              ) {
                Text(
                  text = item.action,
                  style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                  color = MaterialTheme.colorScheme.onSurface
                )

                Box(
                  modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                  Text(
                    text = item.key,
                    style = MaterialTheme.typography.labelSmall.copy(
                      fontFamily = FontFamily.Monospace,
                      fontWeight = FontWeight.Bold,
                      color = MaterialTheme.colorScheme.primary
                    )
                  )
                }
              }
            }
          }
        }

        Spacer(Modifier.height(14.dp))

        Button(
          onClick = onDismiss,
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(12.dp)
        ) {
          Text("Got It")
        }
      }
    }
  }
}
