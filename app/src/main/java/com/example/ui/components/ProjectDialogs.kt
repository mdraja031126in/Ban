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
  cloudProjects: List<com.example.io.CloudProjectRecord> = emptyList(),
  isCloudAuthenticated: Boolean = false,
  isCloudSyncing: Boolean = false,
  cloudSyncError: String? = null,
  onLoadCloudProject: ((com.example.io.CloudProjectRecord) -> Unit)? = null,
  onDeleteCloudProject: ((com.example.io.CloudProjectRecord) -> Unit)? = null,
  onSyncCurrentToCloud: (() -> Unit)? = null,
  onOpenAuth: (() -> Unit)? = null,
  onDismiss: () -> Unit
) {
  val palette = LocalStudioPalette.current
  var showCloudTab by remember { mutableStateOf(false) }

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
        .heightIn(max = 640.dp)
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
              text = if (showCloudTab) "Cloud Synced Projects" else "Saved 3D Projects (Room DB)",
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

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          FilterChip(
            selected = !showCloudTab,
            onClick = { showCloudTab = false },
            label = { Text("Local (${projects.size})", fontSize = 12.sp) },
            modifier = Modifier.testTag("tab_projects_local")
          )
          FilterChip(
            selected = showCloudTab,
            onClick = { showCloudTab = true },
            label = { Text("Cloud Sync (${cloudProjects.size})", fontSize = 12.sp) },
            modifier = Modifier.testTag("tab_projects_cloud")
          )
          Spacer(Modifier.weight(1f))
          if (showCloudTab && isCloudAuthenticated && onSyncCurrentToCloud != null) {
            Button(
              onClick = onSyncCurrentToCloud,
              enabled = !isCloudSyncing,
              colors = ButtonDefaults.buttonColors(
                containerColor = palette.accent,
                contentColor = palette.textOnAccent
              ),
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
              modifier = Modifier.height(36.dp).testTag("btn_sync_project_cloud")
            ) {
              Text(if (isCloudSyncing) "Syncing..." else "Sync Current", fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
          }
        }

        if (!showCloudTab) {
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
        } else {
          if (!isCloudAuthenticated) {
            Surface(
              color = palette.cardBg,
              shape = RoundedCornerShape(10.dp),
              border = androidx.compose.foundation.BorderStroke(1.dp, palette.border),
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
              ) {
                Text(
                  "Sign in with Google to back up and load your 3D scenes across devices.",
                  color = palette.textSecondary,
                  fontSize = 12.sp
                )
                if (onOpenAuth != null) {
                  Button(
                    onClick = onOpenAuth,
                    colors = ButtonDefaults.buttonColors(
                      containerColor = palette.accent,
                      contentColor = palette.textOnAccent
                    ),
                    modifier = Modifier.height(44.dp).testTag("btn_cloud_sign_in")
                  ) {
                    Text("Sign in with Google", fontWeight = FontWeight.Bold)
                  }
                }
              }
            }
          } else {
            if (!cloudSyncError.isNullOrBlank()) {
              Text(cloudSyncError, color = com.example.ui.theme.BlenderRed, fontSize = 11.sp)
            }
            if (cloudProjects.isEmpty()) {
              Surface(
                color = palette.cardBg,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
              ) {
                Text(
                  "No cloud projects yet. Tap 'Sync Current' above to upload the open scene.",
                  color = palette.textSecondary,
                  fontSize = 12.sp,
                  modifier = Modifier.padding(16.dp)
                )
              }
            } else {
              androidx.compose.foundation.lazy.LazyColumn(
                modifier = Modifier
                  .fillMaxWidth()
                  .heightIn(min = 160.dp, max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                items(cloudProjects.size) { idx ->
                  val record = cloudProjects[idx]
                  Surface(
                    color = palette.cardBg,
                    shape = RoundedCornerShape(10.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, palette.border),
                    modifier = Modifier.fillMaxWidth()
                  ) {
                    Row(
                      modifier = Modifier.fillMaxWidth().padding(12.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                      Column(modifier = Modifier.weight(1f)) {
                        Text(record.projectName, color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                          "${record.objectCount} objects • ${record.totalFaces} faces",
                          color = palette.textSecondary,
                          fontSize = 11.sp
                        )
                      }
                      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (onDeleteCloudProject != null) {
                          OutlinedButton(
                            onClick = { onDeleteCloudProject(record) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.height(36.dp)
                          ) {
                            Text("Delete", color = com.example.ui.theme.BlenderRed, fontSize = 11.sp)
                          }
                        }
                        if (onLoadCloudProject != null) {
                          Button(
                            onClick = { onLoadCloudProject(record) },
                            colors = ButtonDefaults.buttonColors(
                              containerColor = palette.accent,
                              contentColor = palette.textOnAccent
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier.height(36.dp)
                          ) {
                            Text("Load", fontSize = 11.sp, fontWeight = FontWeight.Bold)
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
      }
    }
  }
}
