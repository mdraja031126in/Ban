package com.example.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.io.SavedProjectSummary
import com.example.ui.theme.*

@Composable
fun SaveProjectDialog(
  initialName: String,
  onConfirmSave: (String) -> Unit,
  onDismiss: () -> Unit
) {
  var projectName by remember { mutableStateOf(initialName) }

  AlertDialog(
    onDismissRequest = onDismiss,
    confirmButton = {
      Button(
        onClick = { if (projectName.isNotBlank()) onConfirmSave(projectName.trim()) },
        enabled = projectName.isNotBlank(),
        colors = ButtonDefaults.buttonColors(containerColor = BlenderOrange)
      ) {
        Icon(Icons.Default.Save, null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text("Save Project")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Cancel", color = TextSecondary)
      }
    },
    title = {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.Save, null, tint = BlenderOrange)
        Spacer(Modifier.width(8.dp))
        Text("Save IN3D Project", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
      }
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Enter a project name to save all objects, meshes, materials, and camera state:", color = TextSecondary, fontSize = 12.sp)
        OutlinedTextField(
          value = projectName,
          onValueChange = { projectName = it },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
          colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = BlenderOrange,
            unfocusedBorderColor = BlenderBorder,
            focusedTextColor = TextPrimary,
            unfocusedTextColor = TextPrimary
          )
        )
      }
    },
    containerColor = BlenderPanelSurface,
    shape = RoundedCornerShape(10.dp)
  )
}

@Composable
fun LoadProjectDialog(
  projects: List<SavedProjectSummary>,
  onLoadProject: (SavedProjectSummary) -> Unit,
  onDeleteProject: (SavedProjectSummary) -> Unit,
  onDismiss: () -> Unit
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    confirmButton = {
      TextButton(onClick = onDismiss) {
        Text("Close", color = TextPrimary)
      }
    },
    title = {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.FolderOpen, null, tint = BlenderOrange)
        Spacer(Modifier.width(8.dp))
        Text("Open Saved Project", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
      }
    },
    text = {
      SavedProjectsList(
        projects = projects,
        onSelectProject = onLoadProject,
        onDeleteProject = onDeleteProject,
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 320.dp)
      )
    },
    containerColor = BlenderPanelSurface,
    shape = RoundedCornerShape(10.dp)
  )
}
