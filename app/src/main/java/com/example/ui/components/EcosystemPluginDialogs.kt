package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ecosystem.*
import com.example.io.StorageStats
import com.example.model3d.CharacterBodyType
import com.example.model3d.ClothingStyle
import com.example.model3d.HairStylePreset
import com.example.ui.theme.*

@Composable
fun AssetMarketplaceDialog(
  assets: List<EcosystemAssetItem>,
  downloadProgress: Map<String, Float>,
  storageStats: StorageStats?,
  cdnUrl: String,
  onSaveCdnUrl: (String) -> Unit,
  onDownloadOrInstall: (EcosystemAssetItem) -> Unit,
  onInsertAsset: (EcosystemAssetItem) -> Unit,
  onDeletePack: (String) -> Unit,
  onDismiss: () -> Unit
) {
  val palette = LocalStudioPalette.current
  var searchQuery by remember { mutableStateOf("") }
  var selectedCategory by remember { mutableStateOf(AssetCategory.ALL) }
  var cdnInput by remember(cdnUrl) { mutableStateOf(cdnUrl) }
  var showCdnConfig by remember { mutableStateOf(false) }

  val filtered = remember(assets, searchQuery, selectedCategory) {
    val q = searchQuery.trim()
    assets.filter { item ->
      val catMatch = selectedCategory == AssetCategory.ALL || item.category == selectedCategory
      val qMatch = q.isBlank() ||
        item.title.contains(q, ignoreCase = true) ||
        item.description.contains(q, ignoreCase = true) ||
        item.category.label.contains(q, ignoreCase = true) ||
        item.tags.any { it.contains(q, ignoreCase = true) }
      catMatch && qMatch
    }
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    confirmButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("btn_close_asset_browser")
      ) {
        Text("Close", color = palette.textPrimary)
      }
    },
    title = {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
          Icon(Icons.Default.Inventory2, contentDescription = null, tint = palette.accent, modifier = Modifier.size(20.dp))
          Spacer(Modifier.width(8.dp))
          Text("3D Asset Browser (${filtered.size})", color = palette.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        IconButton(
          onClick = { showCdnConfig = !showCdnConfig },
          modifier = Modifier.size(48.dp).testTag("btn_asset_cdn_settings")
        ) {
          Icon(Icons.Default.Settings, contentDescription = "CDN Settings", tint = palette.secondaryAccent, modifier = Modifier.size(18.dp))
        }
      }
    },
    text = {
      Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (storageStats != null) {
          Card(colors = CardDefaults.cardColors(containerColor = palette.darkBase), shape = RoundedCornerShape(6.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(8.dp),
              horizontalArrangement = Arrangement.SpaceBetween
            ) {
              Text("Packs: ${"%.2f".format(storageStats.assetCacheUsedMb)} MB", color = palette.secondaryAccent, fontSize = 10.sp)
              Text("Projects: ${"%.2f".format(storageStats.projectsUsedMb)} MB", color = palette.textSecondary, fontSize = 10.sp)
              Text("Free: ${"%.1f".format(storageStats.deviceAvailableGb)} GB", color = palette.positive, fontSize = 10.sp)
            }
          }
        }

        if (showCdnConfig) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(
              value = cdnInput,
              onValueChange = { cdnInput = it },
              label = { Text("Cloud CDN Base URL (HTTP Range S3/R2)", fontSize = 10.sp) },
              placeholder = { Text("https://assets.example.com/in3d", fontSize = 10.sp) },
              singleLine = true,
              modifier = Modifier.weight(1f).testTag("input_asset_cdn_url")
            )
            Button(
              onClick = { onSaveCdnUrl(cdnInput) },
              colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
              modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("btn_save_asset_cdn"),
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
            ) {
              Text("Save", fontSize = 11.sp, color = palette.textOnAccent)
            }
          }
        }

        OutlinedTextField(
          value = searchQuery,
          onValueChange = { searchQuery = it },
          placeholder = { Text("Search humans, cars, trees, chairs, food, sci-fi...", fontSize = 11.sp) },
          leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search Assets", tint = palette.textSecondary, modifier = Modifier.size(16.dp)) },
          trailingIcon = if (searchQuery.isNotEmpty()) {
            {
              IconButton(onClick = { searchQuery = "" }, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Default.Clear, contentDescription = "Clear Search", tint = palette.textSecondary, modifier = Modifier.size(16.dp))
              }
            }
          } else null,
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("input_asset_search"),
          colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = palette.accent,
            unfocusedBorderColor = palette.border,
            focusedTextColor = palette.textPrimary,
            unfocusedTextColor = palette.textPrimary
          )
        )

        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
          AssetCategory.entries.forEach { cat ->
            val sel = cat == selectedCategory
            val count = remember(assets, cat) {
              if (cat == AssetCategory.ALL) assets.size else assets.count { it.category == cat }
            }
            FilterChip(
              selected = sel,
              onClick = { selectedCategory = cat },
              label = { Text("${cat.label} ($count)", fontSize = 10.sp) },
              colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = palette.accent,
                selectedLabelColor = palette.textOnAccent
              ),
              modifier = Modifier.defaultMinSize(minHeight = 32.dp).testTag("chip_asset_cat_${cat.name.lowercase()}")
            )
          }
        }

        LazyColumn(
          modifier = Modifier.fillMaxWidth().heightIn(max = 280.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          items(filtered, key = { it.id }) { item ->
            val progress = downloadProgress[item.id]
            Card(colors = CardDefaults.cardColors(containerColor = palette.cardBg), shape = RoundedCornerShape(6.dp)) {
              Column(modifier = Modifier.fillMaxWidth().padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(item.title, color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text(
                      "${item.category.label} • ${item.license} • ★${item.rating} • ${item.estimatedSizeKb}KB",
                      color = palette.textSecondary,
                      fontSize = 10.sp
                    )
                  }
                  Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (item.isDownloaded) {
                      Button(
                        onClick = { onInsertAsset(item) },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.positive),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                        modifier = Modifier.defaultMinSize(minHeight = 36.dp).testTag("btn_import_${item.id}")
                      ) {
                        Text("Insert", fontSize = 10.sp, color = Color.White)
                      }
                      IconButton(
                        onClick = { onDeletePack(item.id) },
                        modifier = Modifier.size(36.dp).testTag("btn_delete_${item.id}")
                      ) {
                        Icon(Icons.Default.Delete, contentDescription = "Remove Pack", tint = BlenderRed, modifier = Modifier.size(16.dp))
                      }
                    } else {
                      Button(
                        onClick = { onDownloadOrInstall(item) },
                        enabled = progress == null,
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                        modifier = Modifier.defaultMinSize(minHeight = 36.dp).testTag("btn_install_${item.id}")
                      ) {
                        Text(if (progress != null) "${(progress * 100).toInt()}%" else "Build & Cache", fontSize = 10.sp, color = palette.textOnAccent)
                      }
                    }
                  }
                }
                Text(item.description, color = palette.textMuted, fontSize = 10.sp)
                if (progress != null) {
                  LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth().height(3.dp),
                    color = palette.accent,
                    trackColor = palette.darkBase
                  )
                }
              }
            }
          }
        }
      }
    },
    containerColor = palette.panelSurface,
    shape = RoundedCornerShape(10.dp)
  )
}

@Composable
fun CharacterStudioDialog(
  onCreateCharacter: (
    bodyType: CharacterBodyType,
    heightScale: Float,
    shoulderWidth: Float,
    limbThickness: Float,
    materialPreset: String,
    withExpressionKeys: Boolean,
    withHumanoidRig: Boolean,
    withWalkCycle: Boolean,
    clothingStyle: ClothingStyle,
    hairStyle: HairStylePreset
  ) -> Unit,
  onDismiss: () -> Unit
) {
  var bodyType by remember { mutableStateOf(CharacterBodyType.ATHLETIC) }
  var heightScale by remember { mutableFloatStateOf(1.0f) }
  var shoulderWidth by remember { mutableFloatStateOf(1.0f) }
  var limbThickness by remember { mutableFloatStateOf(1.0f) }
  var materialPreset by remember { mutableStateOf("Armor Cloth") }
  var clothingStyle by remember { mutableStateOf(ClothingStyle.CASUAL_TUNIC) }
  var hairStyle by remember { mutableStateOf(HairStylePreset.SHORT) }
  var withExpressionKeys by remember { mutableStateOf(true) }
  var withRig by remember { mutableStateOf(true) }
  var withWalkCycle by remember { mutableStateOf(false) }

  AlertDialog(
    onDismissRequest = onDismiss,
    confirmButton = {
      Button(
        onClick = {
          onCreateCharacter(bodyType, heightScale, shoulderWidth, limbThickness, materialPreset, withExpressionKeys, withRig, withWalkCycle, clothingStyle, hairStyle)
          onDismiss()
        },
        colors = ButtonDefaults.buttonColors(containerColor = BlenderOrange),
        modifier = Modifier.testTag("btn_create_character")
      ) {
        Icon(Icons.Default.AccessibilityNew, null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text("Generate Character")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel", color = TextSecondary) }
    },
    title = {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.AccessibilityNew, null, tint = BlenderOrange)
        Spacer(Modifier.width(8.dp))
        Text("Character & Creature Studio", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
      }
    },
    text = {
      Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Parametric Body Template (Local Procedural Builder)", color = TextSecondary, fontSize = 11.sp)
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
          CharacterBodyType.entries.forEach { t ->
            FilterChip(
              selected = bodyType == t,
              onClick = { bodyType = t },
              label = { Text(t.label, fontSize = 10.sp) },
              colors = FilterChipDefaults.filterChipColors(selectedContainerColor = BlenderOrange, selectedLabelColor = Color.White),
              modifier = Modifier.height(26.dp)
            )
          }
        }

        Text("Height: ${"%.2f".format(heightScale)}x", color = TextPrimary, fontSize = 11.sp)
        Slider(value = heightScale, onValueChange = { heightScale = it }, valueRange = 0.6f..1.5f, modifier = Modifier.height(22.dp))
        Text("Shoulder / Torso Width: ${"%.2f".format(shoulderWidth)}x", color = TextPrimary, fontSize = 11.sp)
        Slider(value = shoulderWidth, onValueChange = { shoulderWidth = it }, valueRange = 0.7f..1.5f, modifier = Modifier.height(22.dp))
        Text("Limb Thickness: ${"%.2f".format(limbThickness)}x", color = TextPrimary, fontSize = 11.sp)
        Slider(value = limbThickness, onValueChange = { limbThickness = it }, valueRange = 0.7f..1.5f, modifier = Modifier.height(22.dp))

        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
          listOf("Armor Cloth", "Skin Warm", "Cyber Metal", "Alien Scales", "Eye Glass").forEach { preset ->
            FilterChip(
              selected = materialPreset == preset,
              onClick = { materialPreset = preset },
              label = { Text(preset, fontSize = 10.sp) },
              modifier = Modifier.height(26.dp)
            )
          }
        }
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
          ClothingStyle.entries.forEach { cs ->
            FilterChip(
              selected = clothingStyle == cs,
              onClick = { clothingStyle = cs },
              label = { Text(cs.label, fontSize = 9.5.sp) },
              modifier = Modifier.height(26.dp)
            )
          }
        }
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
          HairStylePreset.entries.forEach { hs ->
            FilterChip(
              selected = hairStyle == hs,
              onClick = { hairStyle = hs },
              label = { Text(hs.label, fontSize = 9.5.sp) },
              modifier = Modifier.height(26.dp)
            )
          }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
          Text("Facial Expression Shape Keys", color = TextPrimary, fontSize = 11.sp)
          Switch(checked = withExpressionKeys, onCheckedChange = { withExpressionKeys = it })
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
          Text("Attach Humanoid Rig", color = TextPrimary, fontSize = 11.sp)
          Switch(checked = withRig, onCheckedChange = { withRig = it })
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
          Text("Auto 60-Frame Walk Cycle", color = TextPrimary, fontSize = 11.sp)
          Switch(checked = withWalkCycle, onCheckedChange = { withWalkCycle = it })
        }
      }
    },
    containerColor = BlenderPanelSurface,
    shape = RoundedCornerShape(10.dp)
  )
}

@Composable
fun PluginManagerDialog(
  plugins: List<StudioPlugin>,
  onTogglePlugin: (String, Boolean) -> Unit,
  onRunPlugin: (StudioPlugin) -> Unit,
  onInstallCustomMacro: (String, String) -> Unit,
  onUninstallPlugin: (String) -> Unit,
  onDismiss: () -> Unit
) {
  var showCreateMacro by remember { mutableStateOf(false) }
  var macroName by remember { mutableStateOf("Quick Game Optimize") }
  var macroScript by remember { mutableStateOf("REPAIR_MESH\nUNWRAP_BOX\nDECIMATE:0.7") }

  AlertDialog(
    onDismissRequest = onDismiss,
    confirmButton = {
      TextButton(onClick = onDismiss) { Text("Close", color = TextPrimary) }
    },
    title = {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Default.Extension, null, tint = BlenderOrange, modifier = Modifier.size(20.dp))
          Spacer(Modifier.width(8.dp))
          Text("Sandboxed Plugins & Macros", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        IconButton(onClick = { showCreateMacro = !showCreateMacro }, modifier = Modifier.size(28.dp)) {
          Icon(Icons.Default.AddCircle, "New Macro", tint = BlenderCyan, modifier = Modifier.size(18.dp))
        }
      }
    },
    text = {
      Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (showCreateMacro) {
          Card(colors = CardDefaults.cardColors(containerColor = BlenderDarkBase), shape = RoundedCornerShape(6.dp)) {
            Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              OutlinedTextField(value = macroName, onValueChange = { macroName = it }, label = { Text("Plugin Name", fontSize = 10.sp) }, singleLine = true, modifier = Modifier.fillMaxWidth())
              OutlinedTextField(value = macroScript, onValueChange = { macroScript = it }, label = { Text("Commands (REPAIR_MESH, UNWRAP_BOX, DECIMATE:0.7, SET_HDRI:...)", fontSize = 9.sp) }, modifier = Modifier.fillMaxWidth())
              Button(
                onClick = {
                  onInstallCustomMacro(macroName, macroScript)
                  showCreateMacro = false
                },
                colors = ButtonDefaults.buttonColors(containerColor = BlenderOrange)
              ) { Text("Install Sandbox Macro", fontSize = 11.sp) }
            }
          }
        }

        LazyColumn(
          modifier = Modifier.fillMaxWidth().heightIn(max = 280.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          items(plugins, key = { it.id }) { p ->
            Card(colors = CardDefaults.cardColors(containerColor = BlenderCardBg), shape = RoundedCornerShape(6.dp)) {
              Column(modifier = Modifier.fillMaxWidth().padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text("${p.name} v${p.version}", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text("Permissions: ${p.permissions.joinToString { it.label }}", color = BlenderCyan, fontSize = 9.sp)
                  }
                  Switch(checked = p.isEnabled, onCheckedChange = { onTogglePlugin(p.id, it) })
                }
                Text(p.description, color = TextSecondary, fontSize = 10.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  Button(
                    onClick = { onRunPlugin(p); onDismiss() },
                    enabled = p.isEnabled,
                    colors = ButtonDefaults.buttonColors(containerColor = BlenderOrange),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                    modifier = Modifier.height(26.dp)
                  ) {
                    Text("Run Plugin", fontSize = 10.sp)
                  }
                  if (!p.isBuiltIn) {
                    OutlinedButton(
                      onClick = { onUninstallPlugin(p.id) },
                      contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                      modifier = Modifier.height(26.dp)
                    ) { Text("Uninstall", color = BlenderRed, fontSize = 10.sp) }
                  }
                }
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
