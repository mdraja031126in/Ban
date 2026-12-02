package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.*
import com.example.viewmodel.StudioViewModel

enum class SettingsTab(val label: String, val icon: ImageVector) {
  GRAPHICS("Graphics", Icons.Default.HighQuality),
  VIEWPORT("Viewport", Icons.Default.Visibility),
  INTERFACE("Interface", Icons.Default.DashboardCustomize),
  KEYBOARD("Keyboard", Icons.Default.Keyboard),
  THEME("Theme", Icons.Default.Palette),
  STORAGE("Storage", Icons.Default.Storage),
  EXPORT("Export", Icons.Default.FileDownload),
  ACCOUNT("Account", Icons.Default.AccountCircle),
  AI("AI", Icons.Default.AutoAwesome),
  ABOUT("About", Icons.Default.Info),
  HELP("Help", Icons.AutoMirrored.Filled.Help)
}

@Composable
fun SettingsDialog(
  viewModel: StudioViewModel,
  initialTab: SettingsTab = SettingsTab.GRAPHICS,
  onOpenAuth: () -> Unit = {},
  onOpenDiagnostics: () -> Unit = {},
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  val palette = LocalStudioPalette.current
  val worldSettings by viewModel.worldSettings.collectAsState()
  val uiCustomization by viewModel.uiCustomization.collectAsState()
  val storageStats by viewModel.storageStats.collectAsState()
  val recordingConfig by viewModel.recordingConfig.collectAsState()
  val aiSettings by viewModel.aiSettings.collectAsState()
  val aiConnectionResult by viewModel.aiConnectionResult.collectAsState()
  val isAiGenerating by viewModel.isAiGenerating.collectAsState()

  var activeTab by remember(initialTab) { mutableStateOf(initialTab) }

  LaunchedEffect(activeTab) {
    if (activeTab == SettingsTab.STORAGE) {
      viewModel.refreshStorageStats(context)
    }
  }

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
        .widthIn(max = 720.dp)
        .heightIn(min = 320.dp, max = 640.dp)
        .testTag("dialog_settings")
    ) {
      Column(modifier = Modifier.fillMaxSize().padding(14.dp)) {
        // Dialog Header
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Default.Settings, contentDescription = null, tint = palette.accent, modifier = Modifier.size(22.dp))
            Column {
              Text("IN3D ULTIMATE Settings", color = palette.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
              Text("Engine, Interface, Keymap, Storage & Account", color = palette.textSecondary, fontSize = 11.sp)
            }
          }
          IconButton(
            onClick = onDismiss,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_close_settings")
          ) {
            Icon(Icons.Default.Close, contentDescription = "Close Settings", tint = palette.textPrimary)
          }
        }

        Spacer(Modifier.height(10.dp))

        // Scrollable Category Tabs
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          SettingsTab.entries.forEach { tab ->
            val selected = tab == activeTab
            Surface(
              color = if (selected) palette.accent else palette.cardBg,
              shape = RoundedCornerShape(8.dp),
              border = BorderStroke(1.dp, if (selected) palette.accentLight else palette.border),
              modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable { activeTab = tab }
                .minimumInteractiveComponentSize()
                .testTag("settings_tab_${tab.name.lowercase()}")
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
              ) {
                Icon(
                  tab.icon,
                  contentDescription = null,
                  tint = if (selected) palette.textOnAccent else palette.secondaryAccent,
                  modifier = Modifier.size(16.dp)
                )
                Text(
                  tab.label,
                  color = if (selected) palette.textOnAccent else palette.textPrimary,
                  fontSize = 12.sp,
                  fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                  maxLines = 1
                )
              }
            }
          }
        }

        Spacer(Modifier.height(10.dp))
        HorizontalDivider(color = palette.border)
        Spacer(Modifier.height(10.dp))

        // Active Tab Body
        Column(
          modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          when (activeTab) {
            SettingsTab.GRAPHICS -> GraphicsSettingsSection(worldSettings, viewModel)
            SettingsTab.VIEWPORT -> ViewportSettingsSection(worldSettings, viewModel)
            SettingsTab.INTERFACE -> InterfaceSettingsSection(
              context = context,
              uiCustomization = uiCustomization,
              onUpdateElement = { viewModel.updateUiElementConfig(context, it) },
              onResetLayout = { viewModel.resetUiCustomization(context) }
            )
            SettingsTab.KEYBOARD -> KeyboardSettingsSection(
              uiCustomization = uiCustomization,
              onUpdateShortcut = { viewModel.updateShortcutBinding(context, it) },
              onResetShortcuts = { viewModel.resetUiCustomization(context) }
            )
            SettingsTab.THEME -> ThemeSettingsSection(
              context = context,
              currentTheme = worldSettings.appThemeMode,
              onSelectTheme = { viewModel.setAppThemeMode(it, context) }
            )
            SettingsTab.STORAGE -> StorageSettingsSection(
              worldSettings = worldSettings,
              storageStats = storageStats,
              onToggleAutosave = { viewModel.setAutosaveEnabled(it, context) },
              onTrimCache = { viewModel.trimMemory() }
            )
            SettingsTab.EXPORT -> ExportSettingsSection(
              defaultFormat = worldSettings.defaultExportFormat,
              recordingConfig = recordingConfig,
              onSelectDefaultFormat = { viewModel.setDefaultExportFormat(it, context) },
              onUpdateRecordingConfig = { viewModel.updateRecordingConfig(it) }
            )
            SettingsTab.ACCOUNT -> AccountSettingsSection(
              onOpenAuth = onOpenAuth,
              onDismissAndOpenAuth = onDismiss
            )
            SettingsTab.AI -> AiSettingsSection(
              aiSettings = aiSettings,
              connectionResult = aiConnectionResult,
              isGenerating = isAiGenerating,
              onSaveAiSettings = { viewModel.updateAiSettings(context, it) },
              onTestConnection = { viewModel.testAiConnection() }
            )
            SettingsTab.ABOUT -> AboutSettingsSection(
              onOpenDiagnostics = {
                onDismiss()
                onOpenDiagnostics()
              },
              onCheckForUpdates = { viewModel.checkForUpdates(context, force = true) }
            )
            SettingsTab.HELP -> HelpSettingsSection()
          }
        }

        Spacer(Modifier.height(10.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.End
        ) {
          Button(
            onClick = onDismiss,
            colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.textOnAccent),
            modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_settings_done")
          ) {
            Text("Done", fontWeight = FontWeight.Bold)
          }
        }
      }
    }
  }
}
