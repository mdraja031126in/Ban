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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.database.ProjectMetadataEntity
import com.example.ui.theme.LocalStudioPalette

@Composable
fun SaveProjectDialog(
  initialName: String,
  onConfirmSave: (String) -> Unit,
  onDismiss: () -> Unit
) {
  val palette = LocalStudioPalette.current
  var projectName by remember { mutableStateOf(initialName) }

  AlertDialog(
    onDismissRequest = onDismiss,
    confirmButton = {
      Button(
        onClick = { if (projectName.isNotBlank()) onConfirmSave(projectName.trim()) },
        enabled = projectName.isNotBlank(),
        colors = ButtonDefaults.buttonColors(
          containerColor = palette.accent,
          contentColor = palette.textOnAccent
        ),
        modifier = Modifier
          .minimumInteractiveComponentSize()
          .testTag("btn_confirm_save_project")
      ) {
        Icon(Icons.Default.Save, null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text("Save Project", fontWeight = FontWeight.Bold)
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.minimumInteractiveComponentSize()
      ) {
        Text("Cancel", color = palette.textSecondary)
      }
    },
    title = {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.Save, null, tint = palette.accent)
        Spacer(Modifier.width(8.dp))
        Text("Save IN3D Project", color = palette.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
      }
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          "Enter a project name to save all objects, meshes, materials, and camera state:",
          color = palette.textSecondary,
          fontSize = 12.sp
        )
        OutlinedTextField(
          value = projectName,
          onValueChange = { projectName = it },
          singleLine = true,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("input_save_project_name"),
          colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = palette.accent,
            unfocusedBorderColor = palette.border,
            focusedTextColor = palette.textPrimary,
            unfocusedTextColor = palette.textPrimary,
            cursorColor = palette.accent
          )
        )
      }
    },
    containerColor = palette.panelSurface,
    shape = RoundedCornerShape(12.dp)
  )
}

@Composable
fun LoadProjectDialog(
  projects: List<ProjectMetadataEntity>,
  onLoadProject: (ProjectMetadataEntity) -> Unit,
  onDeleteProject: (ProjectMetadataEntity) -> Unit,
  onTogglePin: ((ProjectMetadataEntity) -> Unit)? = null,
  onRefresh: (() -> Unit)? = null,
  selectedFileName: String? = null,
  onDismiss: () -> Unit
) {
  val palette = LocalStudioPalette.current
  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = palette.panelSurface,
      border = androidx.compose.foundation.BorderStroke(1.dp, palette.border),
      modifier = Modifier
        .fillMaxWidth(0.94f)
        .widthIn(max = 620.dp)
        .heightIn(max = 620.dp)
        .testTag("dialog_load_project")
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.FolderOpen, contentDescription = null, tint = palette.accent)
            Spacer(Modifier.width(8.dp))
            Text(
              text = "Saved 3D Projects (Room DB)",
              color = palette.textPrimary,
              fontSize = 16.sp,
              fontWeight = FontWeight.Bold
            )
          }
          TextButton(
            onClick = onDismiss,
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("btn_close_load_project_dialog")
          ) {
            Text("Close", color = palette.textPrimary, fontWeight = FontWeight.SemiBold)
          }
        }

        RoomSavedProjectsPanel(
          projects = projects,
          onSelectProject = onLoadProject,
          onDeleteProject = onDeleteProject,
          onTogglePin = onTogglePin,
          onRefresh = onRefresh,
          selectedFileName = selectedFileName,
          title = "3D Project Library",
          modifier = Modifier.fillMaxWidth(),
          listModifier = Modifier.heightIn(min = 160.dp, max = 360.dp)
        )
      }
    }
  }
}
