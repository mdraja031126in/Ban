package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Help
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.auth.AuthManager
import com.example.database.ProjectMetadataEntity
import com.example.ui.components.AuthDialog
import com.example.ui.components.DeveloperDiagnosticsDialog
import com.example.ui.components.ImportCenterDialog
import com.example.ui.components.RoomSavedProjectsPanel
import com.example.ui.components.SettingsDialog
import com.example.ui.components.SettingsTab
import com.example.ui.components.UpdateCenterDialog
import com.example.ui.components.UpdateDialog
import com.example.ui.theme.*
import com.example.viewmodel.StudioViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
  viewModel: StudioViewModel,
  onOpenStudio: () -> Unit,
  onOpenVideoEditor: () -> Unit = {},
  onOpenGameDev: () -> Unit = {},
  onOpenTextStudio: () -> Unit = {},
  onOpenStickerStudio: () -> Unit = {},
  onOpenColorGrading: () -> Unit = {},
  onOpenEnvironmentStudio: () -> Unit = {},
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  val roomProjects by viewModel.roomProjects.collectAsStateWithLifecycle()
  val currentProjectName by viewModel.currentProjectName.collectAsStateWithLifecycle()
  val availableUpdate by viewModel.availableUpdate.collectAsStateWithLifecycle()
  val downloadState by viewModel.downloadState.collectAsStateWithLifecycle()
  val updateCheckState by viewModel.updateCheckState.collectAsStateWithLifecycle()
  val autoCheckEnabled by viewModel.autoCheckEnabled.collectAsStateWithLifecycle()
  val wifiOnlyDownload by viewModel.wifiOnlyDownload.collectAsStateWithLifecycle()
  val showUpdateCenter by viewModel.showUpdateCenter.collectAsStateWithLifecycle()

  val hasPendingRecovery by viewModel.hasPendingRecovery.collectAsStateWithLifecycle()

  var authUser by remember { mutableStateOf(AuthManager.currentUser) }
  var showAuthDialog by remember { mutableStateOf(false) }
  var showDiagnosticsDialog by remember { mutableStateOf(false) }
  var showSettingsDialog by remember { mutableStateOf(false) }
  var initialSettingsTab by remember { mutableStateOf(SettingsTab.GRAPHICS) }
  var showImportCenterDialog by remember { mutableStateOf(false) }
  var showOpenProjectDialog by remember { mutableStateOf(false) }

  var showNewProjectDialog by remember { mutableStateOf(false) }
  var newProjectName by remember { mutableStateOf("New Project") }
  var selectedTemplate by remember { mutableStateOf("Empty Scene") }

  val importLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument()
  ) { uri ->
    if (uri != null) {
      viewModel.importModelFromUri(context, uri)
      onOpenStudio()
    }
  }

  LaunchedEffect(Unit) {
    authUser = AuthManager.currentUser
    viewModel.initializeAppSession(context)
    viewModel.refreshSavedProjects(context)
  }

  val activeFileName = remember(roomProjects, currentProjectName) {
    roomProjects.firstOrNull { it.projectName == currentProjectName }?.fileName
  }

  val palette = LocalStudioPalette.current
  Box(
    modifier = modifier
      .fillMaxSize()
      .background(palette.darkBase)
      .windowInsetsPadding(WindowInsets.safeDrawing)
  ) {
    BoxWithConstraints(
      modifier = Modifier
        .fillMaxSize()
        .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
      val isCompactWidth = maxWidth < 640.dp

      Column(
        modifier = Modifier
          .fillMaxSize()
          .widthIn(max = 980.dp)
          .align(Alignment.TopCenter)
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
      ) {
        // Top Header (responsive compact / wide)
        if (isCompactWidth) {
          Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
              ) {
                Box(
                  modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.accent),
                  contentAlignment = Alignment.Center
                ) {
                  Icon(Icons.Default.Category, contentDescription = null, tint = palette.textOnAccent, modifier = Modifier.size(24.dp))
                }
                Column {
                  Text("IN3D ULTIMATE", color = palette.textPrimary, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                  Text("3D Creation, Modeling & Animation Suite", color = palette.textSecondary, fontSize = 11.sp)
                }
              }

              HomeIconPillButton(
                icon = Icons.Default.Settings,
                label = "Settings",
                tint = palette.accent,
                onClick = {
                  initialSettingsTab = SettingsTab.GRAPHICS
                  showSettingsDialog = true
                },
                testTag = "btn_home_settings"
              )
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              if (authUser != null) {
                Surface(
                  color = palette.cardBg,
                  shape = RoundedCornerShape(8.dp),
                  border = BorderStroke(1.dp, palette.border),
                  modifier = Modifier.weight(1f)
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                  ) {
                    Icon(Icons.Default.AccountCircle, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                    Text(
                      authUser?.displayName ?: authUser?.email ?: "User",
                      color = palette.textPrimary,
                      fontSize = 11.sp,
                      fontWeight = FontWeight.SemiBold,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                      modifier = Modifier.weight(1f)
                    )
                    TextButton(
                      onClick = {
                        AuthManager.signOut()
                        authUser = null
                      },
                      contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                    ) {
                      Text("Sign Out", color = palette.danger, fontSize = 10.sp)
                    }
                  }
                }
              } else {
                OutlinedButton(
                  onClick = { showAuthDialog = true },
                  colors = ButtonDefaults.outlinedButtonColors(containerColor = palette.cardBg),
                  border = BorderStroke(1.dp, palette.accent),
                  modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("btn_auth_dialog_compact")
                ) {
                  Icon(Icons.Default.Login, contentDescription = null, tint = palette.accent, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(6.dp))
                  Text("Sign In", color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
              }

              HomeUtilityIconButton(
                icon = Icons.AutoMirrored.Filled.Help,
                description = "Help",
                tint = palette.accentLight,
                onClick = {
                  initialSettingsTab = SettingsTab.HELP
                  showSettingsDialog = true
                },
                testTag = "btn_home_help"
              )
              HomeUtilityIconButton(
                icon = Icons.Default.Info,
                description = "About",
                tint = palette.secondaryAccent,
                onClick = {
                  initialSettingsTab = SettingsTab.ABOUT
                  showSettingsDialog = true
                },
                testTag = "btn_home_about"
              )
              HomeUtilityIconButton(
                icon = Icons.Default.BugReport,
                description = "Diagnostics",
                tint = palette.secondaryAccent,
                onClick = { showDiagnosticsDialog = true },
                testTag = "btn_home_diagnostics"
              )
              HomeUtilityIconButton(
                icon = Icons.Default.SystemUpdate,
                description = "Check Updates",
                tint = palette.positive,
                onClick = { viewModel.checkForUpdates(context, force = true) },
                testTag = "btn_home_updates"
              )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              Button(
                onClick = onOpenStudio,
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.textOnAccent),
                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("btn_return_studio")
              ) {
                Icon(Icons.Default.Workspaces, contentDescription = null, tint = palette.textOnAccent, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Studio", color = palette.textOnAccent, fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1)
              }
              Button(
                onClick = onOpenVideoEditor,
                colors = ButtonDefaults.buttonColors(containerColor = palette.cardBg, contentColor = palette.textPrimary),
                border = BorderStroke(1.dp, palette.borderBright),
                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("btn_open_video_editor")
              ) {
                Icon(Icons.Default.VideoCameraFront, contentDescription = null, tint = palette.secondaryAccent, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Video", color = palette.textPrimary, fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1)
              }
              Button(
                onClick = onOpenGameDev,
                colors = ButtonDefaults.buttonColors(containerColor = palette.cardBg, contentColor = palette.textPrimary),
                border = BorderStroke(1.dp, palette.secondaryAccent),
                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("btn_open_game_dev")
              ) {
                Icon(Icons.Default.SportsEsports, contentDescription = null, tint = palette.secondaryAccent, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Game Dev", color = palette.textPrimary, fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1)
              }
            }
          }
        } else {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
              Box(
                modifier = Modifier
                  .size(42.dp)
                  .clip(RoundedCornerShape(10.dp))
                  .background(palette.accent),
                contentAlignment = Alignment.Center
              ) {
                Icon(Icons.Default.Category, contentDescription = null, tint = palette.textOnAccent, modifier = Modifier.size(24.dp))
              }
              Column {
                Text("IN3D ULTIMATE", color = palette.textPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text("Professional Blender-Inspired 3D Creation Suite", color = palette.textSecondary, fontSize = 12.sp)
              }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
              HomeIconPillButton(
                icon = Icons.Default.Settings,
                label = "Settings",
                tint = palette.accent,
                onClick = {
                  initialSettingsTab = SettingsTab.GRAPHICS
                  showSettingsDialog = true
                },
                testTag = "btn_home_settings"
              )
              HomeUtilityIconButton(
                icon = Icons.AutoMirrored.Filled.Help,
                description = "Help",
                tint = palette.accentLight,
                onClick = {
                  initialSettingsTab = SettingsTab.HELP
                  showSettingsDialog = true
                },
                testTag = "btn_home_help"
              )
              HomeUtilityIconButton(
                icon = Icons.Default.Info,
                description = "About",
                tint = palette.secondaryAccent,
                onClick = {
                  initialSettingsTab = SettingsTab.ABOUT
                  showSettingsDialog = true
                },
                testTag = "btn_home_about"
              )
              HomeUtilityIconButton(
                icon = Icons.Default.BugReport,
                description = "Diagnostics",
                tint = palette.secondaryAccent,
                onClick = { showDiagnosticsDialog = true },
                testTag = "btn_home_diagnostics"
              )
              HomeUtilityIconButton(
                icon = Icons.Default.SystemUpdate,
                description = "Check Updates",
                tint = palette.positive,
                onClick = { viewModel.checkForUpdates(context, force = true) },
                testTag = "btn_home_updates"
              )

              if (authUser != null) {
                Surface(
                  color = palette.cardBg,
                  shape = RoundedCornerShape(8.dp),
                  border = BorderStroke(1.dp, palette.border)
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                  ) {
                    Icon(Icons.Default.AccountCircle, contentDescription = null, tint = palette.accent, modifier = Modifier.size(20.dp))
                    Text(authUser?.displayName ?: authUser?.email ?: "User", color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    TextButton(
                      onClick = {
                        AuthManager.signOut()
                        authUser = null
                      },
                      contentPadding = PaddingValues(4.dp)
                    ) {
                      Text("Sign Out", color = palette.danger, fontSize = 11.sp)
                    }
                  }
                }
              } else {
                OutlinedButton(
                  onClick = { showAuthDialog = true },
                  colors = ButtonDefaults.outlinedButtonColors(containerColor = palette.cardBg),
                  border = BorderStroke(1.dp, palette.accent),
                  modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_auth_dialog_wide")
                ) {
                  Icon(Icons.Default.Login, contentDescription = null, tint = palette.accent, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(6.dp))
                  Text("Sign In", color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
              }

              Button(
                onClick = onOpenStudio,
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.textOnAccent),
                modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_return_studio")
              ) {
                Icon(Icons.Default.Workspaces, contentDescription = null, tint = palette.textOnAccent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("3D Studio", color = palette.textOnAccent, fontWeight = FontWeight.Bold)
              }
              Button(
                onClick = onOpenVideoEditor,
                colors = ButtonDefaults.buttonColors(containerColor = palette.cardBg, contentColor = palette.textPrimary),
                border = BorderStroke(1.dp, palette.borderBright),
                modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_open_video_editor_wide")
              ) {
                Icon(Icons.Default.VideoCameraFront, contentDescription = null, tint = palette.secondaryAccent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Video", color = palette.textPrimary, fontWeight = FontWeight.Bold)
              }
              Button(
                onClick = onOpenGameDev,
                colors = ButtonDefaults.buttonColors(containerColor = palette.cardBg, contentColor = palette.textPrimary),
                border = BorderStroke(1.dp, palette.secondaryAccent),
                modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_open_game_dev_wide")
              ) {
                Icon(Icons.Default.SportsEsports, contentDescription = null, tint = palette.secondaryAccent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Game Dev", color = palette.textPrimary, fontWeight = FontWeight.Bold)
              }
            }
          }
        }

        HorizontalDivider(color = palette.border)

        // Primary 4 Quick Action Cards (New Project, Open Project, Import Center, Settings)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            HomeActionCard(
              title = "New Project",
              subtitle = "Start fresh with templates or smooth primitives.",
              icon = Icons.Default.AddCircle,
              accent = palette.accent,
              testTag = "card_create_project",
              onClick = {
                newProjectName = viewModel.getNextUniqueProjectNameSync()
                showNewProjectDialog = true
              },
              modifier = Modifier.weight(1f)
            )
            HomeActionCard(
              title = "Open Project",
              subtitle = "Browse and reopen saved 3D project scenes.",
              icon = Icons.Default.FolderOpen,
              accent = palette.warning,
              testTag = "card_open_project",
              onClick = {
                viewModel.refreshSavedProjects(context)
                showOpenProjectDialog = true
              },
              modifier = Modifier.weight(1f)
            )
          }

          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            HomeActionCard(
              title = "Import Center",
              subtitle = "Load OBJ, STL, PLY, GLTF, GLB or statue presets.",
              icon = Icons.Default.UploadFile,
              accent = palette.secondaryAccent,
              testTag = "card_import_model",
              onClick = { showImportCenterDialog = true },
              modifier = Modifier.weight(1f)
            )
            HomeActionCard(
              title = "Settings Hub",
              subtitle = "Graphics, Viewport, Interface, Keymap, Theme & AI.",
              icon = Icons.Default.Settings,
              accent = palette.positive,
              testTag = "card_home_settings",
              onClick = {
                initialSettingsTab = SettingsTab.GRAPHICS
                showSettingsDialog = true
              },
              modifier = Modifier.weight(1f)
            )
          }
        }

        // Creative Studios Suite (Text, Stickers, Color Grading, Day/Night Environment)
        FlowRow(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          HomeIconPillButton(
            icon = Icons.Default.TextFields,
            label = "Text Studio",
            tint = palette.accentLight,
            onClick = onOpenTextStudio,
            testTag = "btn_home_text_studio"
          )
          HomeIconPillButton(
            icon = Icons.Default.EmojiEmotions,
            label = "Stickers",
            tint = palette.secondaryAccent,
            onClick = onOpenStickerStudio,
            testTag = "btn_home_sticker_studio"
          )
          HomeIconPillButton(
            icon = Icons.Default.Tune,
            label = "Color Grade",
            tint = palette.warning,
            onClick = onOpenColorGrading,
            testTag = "btn_home_color_grading"
          )
          HomeIconPillButton(
            icon = Icons.Default.WbSunny,
            label = "Environment",
            tint = palette.positive,
            onClick = onOpenEnvironmentStudio,
            testTag = "btn_home_environment_studio"
          )
        }

        // Room Database Saved 3D Projects Panel (bounded height inside verticalScroll)
        RoomSavedProjectsPanel(
          projects = roomProjects,
          onSelectProject = { entity ->
            viewModel.loadProject(context, entity.fileName) {
              onOpenStudio()
            }
          },
          onDeleteProject = { entity ->
            viewModel.deleteSavedProject(context, entity.fileName)
          },
          onTogglePin = { entity ->
            viewModel.toggleProjectPinned(context, entity.fileName, !entity.isPinned)
          },
          onRefresh = {
            viewModel.refreshSavedProjects(context)
          },
          selectedFileName = activeFileName,
          title = "MY PROJECTS",
          modifier = Modifier.fillMaxWidth(),
          listModifier = Modifier.heightIn(min = 140.dp, max = 340.dp)
        )
      }
    }
  }

  if (showNewProjectDialog) {
    AlertDialog(
      onDismissRequest = { showNewProjectDialog = false },
      confirmButton = {
        Button(
          onClick = {
            showNewProjectDialog = false
            viewModel.createProjectFromTemplate(newProjectName, selectedTemplate)
            viewModel.saveProject(context, newProjectName)
            onOpenStudio()
          },
          colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.textOnAccent),
          modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_confirm_create_project")
        ) {
          Text("Create & Open", color = palette.textOnAccent, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { showNewProjectDialog = false }) {
          Text("Cancel", color = palette.textSecondary)
        }
      },
      title = { Text("Create New 3D Project", color = palette.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          OutlinedTextField(
            value = newProjectName,
            onValueChange = { newProjectName = it },
            label = { Text("Project Name") },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
              focusedBorderColor = palette.accent,
              unfocusedBorderColor = palette.border,
              focusedLabelColor = palette.accent,
              unfocusedLabelColor = palette.textSecondary,
              cursorColor = palette.accent,
              focusedTextColor = palette.textPrimary,
              unfocusedTextColor = palette.textPrimary
            ),
            modifier = Modifier.fillMaxWidth().testTag("input_project_name")
          )

          Text("Template / Starting Mesh", color = palette.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)

          val templates = listOf("Empty Scene", "Cube & Sphere", "Character Rig", "Low Poly Island", "CAD Machine Part")
          templates.forEach { tmpl ->
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .clickable { selectedTemplate = tmpl }
                .background(if (selectedTemplate == tmpl) palette.accent.copy(alpha = 0.2f) else Color.Transparent)
                .padding(horizontal = 8.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween
            ) {
              Text(tmpl, color = palette.textPrimary, fontSize = 13.sp)
              RadioButton(
                selected = selectedTemplate == tmpl,
                onClick = { selectedTemplate = tmpl },
                colors = RadioButtonDefaults.colors(selectedColor = palette.accent, unselectedColor = palette.textSecondary)
              )
            }
          }
        }
      },
      containerColor = palette.panelSurface
    )
  }

  if (showOpenProjectDialog) {
    OpenProjectPickerDialog(
      projects = roomProjects,
      selectedFileName = activeFileName,
      onSelectProject = { entity ->
        showOpenProjectDialog = false
        viewModel.loadProject(context, entity.fileName) {
          onOpenStudio()
        }
      },
      onDeleteProject = { entity ->
        viewModel.deleteSavedProject(context, entity.fileName)
      },
      onTogglePin = { entity ->
        viewModel.toggleProjectPinned(context, entity.fileName, !entity.isPinned)
      },
      onRefresh = { viewModel.refreshSavedProjects(context) },
      onDismiss = { showOpenProjectDialog = false }
    )
  }

  if (showImportCenterDialog) {
    ImportCenterDialog(
      onLaunchFilePicker = { importLauncher.launch(arrayOf("*/*")) },
      onSpawnSample = { type ->
        viewModel.addPrimitive(type)
        onOpenStudio()
      },
      onDismiss = { showImportCenterDialog = false }
    )
  }

  if (showSettingsDialog) {
    SettingsDialog(
      viewModel = viewModel,
      initialTab = initialSettingsTab,
      onOpenAuth = { showAuthDialog = true },
      onOpenDiagnostics = { showDiagnosticsDialog = true },
      onDismiss = { showSettingsDialog = false }
    )
  }

  if (availableUpdate != null) {
    UpdateDialog(
      updateInfo = availableUpdate!!,
      downloadState = downloadState,
      onStartDownload = { viewModel.startUpdateDownload(context, availableUpdate!!) },
      onInstallDownloaded = { file -> viewModel.triggerInstall(context, file) },
      onCancelDownload = { viewModel.cancelUpdateDownload() },
      onRemindLater = { viewModel.deferUpdate(context) },
      onDismiss = { viewModel.dismissUpdate() }
    )
  }

  if (showUpdateCenter) {
    UpdateCenterDialog(
      checkState = updateCheckState,
      downloadState = downloadState,
      autoCheckEnabled = autoCheckEnabled,
      wifiOnlyDownload = wifiOnlyDownload,
      onCheckNow = { url -> viewModel.checkForUpdates(context, force = true, customUrl = url) },
      onResetDefaultUrl = { viewModel.resetUpdateServerUrl(context) },
      onToggleAutoCheck = { enabled -> viewModel.setAutoUpdateCheck(context, enabled) },
      onToggleWifiOnly = { wifiOnly -> viewModel.setWifiOnlyDownload(context, wifiOnly) },
      onInstallLocalApkUri = { uri -> viewModel.installLocalApk(context, uri) },
      onInstallDownloadedFile = { file -> viewModel.triggerInstall(context, file) },
      onDismiss = { viewModel.closeUpdateCenter() }
    )
  }

  if (showAuthDialog) {
    AuthDialog(
      onDismiss = { showAuthDialog = false },
      onAuthSuccess = {
        authUser = AuthManager.currentUser
        showAuthDialog = false
      }
    )
  }

  if (showDiagnosticsDialog) {
    DeveloperDiagnosticsDialog(
      onDismiss = { showDiagnosticsDialog = false }
    )
  }

  if (hasPendingRecovery) {
    AlertDialog(
      onDismissRequest = { viewModel.dismissAutosave(context) },
      containerColor = palette.panelSurface,
      shape = RoundedCornerShape(16.dp),
      title = { Text("Recoverable 3D Session Found", color = palette.textPrimary, fontWeight = FontWeight.Bold) },
      text = { Text("An autosaved recovery session from your previous work was found. Would you like to restore it?", color = palette.textSecondary) },
      confirmButton = {
        Button(
          onClick = {
            viewModel.recoverAutosave(context)
            onOpenStudio()
          },
          colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.textOnAccent)
        ) {
          Text("Restore", color = palette.textOnAccent, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { viewModel.dismissAutosave(context) }) {
          Text("Discard", color = palette.danger)
        }
      }
    )
  }
}

@Composable
private fun HomeActionCard(
  title: String,
  subtitle: String,
  icon: ImageVector,
  accent: Color,
  testTag: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  val palette = LocalStudioPalette.current
  Card(
    modifier = modifier
      .heightIn(min = 104.dp)
      .clip(RoundedCornerShape(12.dp))
      .clickable(onClick = onClick)
      .minimumInteractiveComponentSize()
      .testTag(testTag),
    colors = CardDefaults.cardColors(containerColor = palette.cardBg),
    border = BorderStroke(1.dp, palette.border),
    shape = RoundedCornerShape(12.dp)
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
      Icon(icon, contentDescription = title, tint = accent, modifier = Modifier.size(26.dp))
      Text(title, color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
      Text(subtitle, color = palette.textSecondary, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
  }
}

@Composable
private fun HomeIconPillButton(
  icon: ImageVector,
  label: String,
  tint: Color,
  onClick: () -> Unit,
  testTag: String
) {
  val palette = LocalStudioPalette.current
  Surface(
    color = palette.cardBg,
    shape = RoundedCornerShape(8.dp),
    border = BorderStroke(1.dp, tint.copy(alpha = 0.7f)),
    modifier = Modifier
      .clip(RoundedCornerShape(8.dp))
      .clickable(onClick = onClick)
      .minimumInteractiveComponentSize()
      .testTag(testTag)
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
      Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(18.dp))
      Text(label, color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
  }
}

@Composable
private fun HomeUtilityIconButton(
  icon: ImageVector,
  description: String,
  tint: Color,
  onClick: () -> Unit,
  testTag: String
) {
  val palette = LocalStudioPalette.current
  Surface(
    color = palette.cardBg,
    shape = RoundedCornerShape(8.dp),
    border = BorderStroke(1.dp, palette.border),
    modifier = Modifier
      .clip(RoundedCornerShape(8.dp))
      .clickable(onClick = onClick)
      .minimumInteractiveComponentSize()
      .testTag(testTag)
  ) {
    Box(
      modifier = Modifier.size(42.dp),
      contentAlignment = Alignment.Center
    ) {
      Icon(icon, contentDescription = description, tint = tint, modifier = Modifier.size(20.dp))
    }
  }
}

@Composable
private fun OpenProjectPickerDialog(
  projects: List<ProjectMetadataEntity>,
  selectedFileName: String?,
  onSelectProject: (ProjectMetadataEntity) -> Unit,
  onDeleteProject: (ProjectMetadataEntity) -> Unit,
  onTogglePin: (ProjectMetadataEntity) -> Unit,
  onRefresh: () -> Unit,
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
      border = BorderStroke(1.dp, palette.border),
      modifier = Modifier
        .fillMaxWidth(0.94f)
        .widthIn(max = 600.dp)
        .heightIn(max = 600.dp)
        .testTag("dialog_open_project")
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
          Text("Open Saved Project", color = palette.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
          IconButton(
            onClick = onDismiss,
            modifier = Modifier.minimumInteractiveComponentSize()
          ) {
            Icon(Icons.Default.Close, contentDescription = "Close", tint = palette.textPrimary)
          }
        }

        RoomSavedProjectsPanel(
          projects = projects,
          onSelectProject = onSelectProject,
          onDeleteProject = onDeleteProject,
          onTogglePin = onTogglePin,
          onRefresh = onRefresh,
          selectedFileName = selectedFileName,
          title = "3D Files in Room Database",
          modifier = Modifier.fillMaxWidth(),
          listModifier = Modifier.heightIn(min = 160.dp, max = 360.dp)
        )
      }
    }
  }
}
