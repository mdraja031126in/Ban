package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.behavior.BehaviorRole
import com.example.expansion.ExpansionCategory
import com.example.expansion.MassiveExpansionStudio
import com.example.ui.theme.LocalStudioPalette
import kotlinx.coroutines.launch

@Composable
fun MassiveExpansionDialog(
  onDismiss: () -> Unit,
  onSpawnAsset: (String, String) -> Unit,
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val palette = LocalStudioPalette.current

  var selectedTab by remember { mutableIntStateOf(1) } // 0 = Packs, 1 = Worldwide Asset Library
  var searchQuery by remember { mutableStateOf("") }
  var selectedCategory by remember { mutableStateOf(ExpansionCategory.ALL) }
  var showFavoritesOnly by remember { mutableStateOf(false) }
  var showRecentsOnly by remember { mutableStateOf(false) }

  var packs by remember { mutableStateOf(MassiveExpansionStudio.getPacksWithRealCacheState(context)) }
  var installedMb by remember { mutableFloatStateOf(MassiveExpansionStudio.getInstalledPacksSizeMb(context)) }
  var favoriteIds by remember { mutableStateOf(MassiveExpansionStudio.getFavoriteIds(context)) }
  var recentIds by remember { mutableStateOf(MassiveExpansionStudio.getRecentIds(context)) }
  var busyPackId by remember { mutableStateOf<String?>(null) }
  var packStatus by remember { mutableStateOf<String?>(null) }

  val allAssets = remember { MassiveExpansionStudio.getCatalogAssets() }
  val filteredAssets = remember(allAssets, searchQuery, selectedCategory, showFavoritesOnly, showRecentsOnly, favoriteIds, recentIds) {
    val q = searchQuery.trim().lowercase()
    allAssets.filter { asset ->
      val catOk = selectedCategory == ExpansionCategory.ALL || asset.domain == selectedCategory
      val favOk = !showFavoritesOnly || asset.id in favoriteIds
      val recOk = !showRecentsOnly || asset.id in recentIds
      val qOk = q.isBlank() ||
        asset.name.lowercase().contains(q) ||
        asset.description.lowercase().contains(q) ||
        asset.domain.label.lowercase().contains(q) ||
        asset.behaviorRole.label.lowercase().contains(q) ||
        asset.tags.any { it.lowercase().contains(q) }
      catOk && favOk && recOk && qOk
    }
  }

  val totalCatalogMb = remember(packs) { packs.sumOf { it.sizeMb.toDouble() }.toFloat() }
  val downloadedPackCount = remember(packs) { packs.count { it.isDownloaded } }

  Surface(
    modifier = modifier
      .fillMaxWidth(0.95f)
      .fillMaxHeight(0.90f)
      .clip(RoundedCornerShape(12.dp))
      .border(1.5.dp, palette.borderBright, RoundedCornerShape(12.dp)),
    color = palette.darkBase,
    tonalElevation = 16.dp
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(14.dp)
    ) {
      // Header
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Row(
          modifier = Modifier.weight(1f),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Icon(Icons.Filled.Storage, contentDescription = null, tint = palette.accent, modifier = Modifier.size(22.dp))
          Column {
            Text(
              "IN3D Worldwide 3D Studio Library",
              color = palette.textPrimary,
              fontSize = 15.sp,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
            Text(
              "${allAssets.size} Built-in 3D Assemblies • Local Procedural & GLB Pack Cache",
              color = palette.textSecondary,
              fontSize = 10.5.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }
        }
        IconButton(
          onClick = onDismiss,
          modifier = Modifier.size(48.dp).testTag("btn_close_expansion_dialog")
        ) {
          Icon(Icons.Filled.Close, contentDescription = "Close Library", tint = palette.textPrimary)
        }
      }

      Spacer(Modifier.height(8.dp))

      // Top Tabs
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
          onClick = { selectedTab = 1 },
          colors = ButtonDefaults.buttonColors(
            containerColor = if (selectedTab == 1) palette.accent else palette.cardBg,
            contentColor = if (selectedTab == 1) palette.textOnAccent else palette.textPrimary
          ),
          border = BorderStroke(1.dp, if (selectedTab == 1) palette.accentLight else palette.border),
          modifier = Modifier.weight(1f).height(40.dp).testTag("tab_expansion_library")
        ) {
          Text("3D Library (${filteredAssets.size})", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
        }
        Button(
          onClick = { selectedTab = 0 },
          colors = ButtonDefaults.buttonColors(
            containerColor = if (selectedTab == 0) palette.accent else palette.cardBg,
            contentColor = if (selectedTab == 0) palette.textOnAccent else palette.textPrimary
          ),
          border = BorderStroke(1.dp, if (selectedTab == 0) palette.accentLight else palette.border),
          modifier = Modifier.weight(1f).height(40.dp).testTag("tab_expansion_packs")
        ) {
          Text("GLB Packs ($downloadedPackCount/${packs.size})", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
        }
      }

      if (packStatus != null) {
        Spacer(Modifier.height(6.dp))
        Text(
          packStatus!!,
          color = palette.secondaryAccent,
          fontSize = 10.5.sp,
          fontWeight = FontWeight.SemiBold
        )
      }

      Spacer(Modifier.height(8.dp))

      if (selectedTab == 0) {
        LazyColumn(
          modifier = Modifier.weight(1f).fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          items(packs, key = { it.id }) { pack ->
            val isBusy = busyPackId == pack.id
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = palette.cardBg,
              border = BorderStroke(1.dp, if (pack.isDownloaded) palette.accentLight else palette.border),
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(modifier = Modifier.padding(12.dp)) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Text(
                    pack.name,
                    color = palette.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                  )
                  Spacer(Modifier.width(8.dp))
                  Surface(
                    color = if (pack.isDownloaded) palette.accent else palette.panelSurface,
                    shape = RoundedCornerShape(4.dp),
                    border = BorderStroke(1.dp, palette.border)
                  ) {
                    Text(
                      text = if (pack.isDownloaded) "Cached (${pack.sizeMb} MB)" else "${pack.sizeMb} MB",
                      color = if (pack.isDownloaded) palette.textOnAccent else palette.textSecondary,
                      fontSize = 10.sp,
                      fontWeight = FontWeight.Bold,
                      modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                  }
                }
                Spacer(Modifier.height(4.dp))
                Text(pack.description, color = palette.textSecondary, fontSize = 11.sp)
                Spacer(Modifier.height(8.dp))
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Text("${pack.assetCount} realistic models", color = palette.secondaryAccent, fontSize = 10.5.sp)
                  Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (pack.isDownloaded) {
                      OutlinedButton(
                        onClick = {
                          MassiveExpansionStudio.deleteExpansionPack(context, pack.id)
                          packs = MassiveExpansionStudio.getPacksWithRealCacheState(context)
                          installedMb = MassiveExpansionStudio.getInstalledPacksSizeMb(context)
                          packStatus = "Cleared cached GLBs for ${pack.name}"
                        },
                        border = BorderStroke(1.dp, palette.border),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.textPrimary),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(34.dp).testTag("btn_delete_pack_${pack.id}")
                      ) {
                        Icon(Icons.Filled.DeleteOutline, contentDescription = "Remove Pack", modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Clear", fontSize = 10.sp)
                      }
                    }
                    Button(
                      onClick = {
                        if (!isBusy) {
                          scope.launch {
                            busyPackId = pack.id
                            packStatus = "Building & caching GLB meshes for ${pack.name}..."
                            val res = MassiveExpansionStudio.installExpansionPack(context, pack.id)
                            packs = MassiveExpansionStudio.getPacksWithRealCacheState(context)
                            installedMb = MassiveExpansionStudio.getInstalledPacksSizeMb(context)
                            busyPackId = null
                            packStatus = res.fold(
                              onSuccess = { "Installed & cached ${pack.name} locally" },
                              onFailure = { "Cache failed: ${it.message}" }
                            )
                          }
                        }
                      },
                      enabled = !isBusy,
                      colors = ButtonDefaults.buttonColors(
                        containerColor = if (pack.isDownloaded) palette.buttonSurface else palette.accent,
                        contentColor = if (pack.isDownloaded) palette.textPrimary else palette.textOnAccent
                      ),
                      contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                      modifier = Modifier.height(34.dp).testTag("btn_install_pack_${pack.id}")
                    ) {
                      if (isBusy) {
                        CircularProgressIndicator(
                          modifier = Modifier.size(14.dp),
                          strokeWidth = 2.dp,
                          color = palette.accent
                        )
                      } else {
                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (pack.isDownloaded) "Rebuild Cache" else "Install GLB Pack", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                      }
                    }
                  }
                }
              }
            }
          }
        }
      } else {
        // Search + Favorites/Recents Row
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search car, jet, train, fridge, landmark...", color = palette.textMuted, fontSize = 11.sp) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "Search", tint = palette.textSecondary, modifier = Modifier.size(16.dp)) },
            trailingIcon = {
              if (searchQuery.isNotEmpty()) {
                IconButton(onClick = { searchQuery = "" }, modifier = Modifier.size(28.dp)) {
                  Icon(Icons.Filled.Close, contentDescription = "Clear search", tint = palette.textSecondary, modifier = Modifier.size(14.dp))
                }
              }
            },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
              focusedTextColor = palette.textPrimary,
              unfocusedTextColor = palette.textPrimary,
              focusedBorderColor = palette.accent,
              unfocusedBorderColor = palette.border,
              focusedContainerColor = palette.panelBg,
              unfocusedContainerColor = palette.panelBg
            ),
            modifier = Modifier.weight(1f).testTag("input_expansion_search")
          )

          Surface(
            shape = RoundedCornerShape(8.dp),
            color = if (showFavoritesOnly) palette.accent else palette.cardBg,
            border = BorderStroke(1.dp, if (showFavoritesOnly) palette.accentLight else palette.border),
            modifier = Modifier
              .size(48.dp)
              .clip(RoundedCornerShape(8.dp))
              .clickable { showFavoritesOnly = !showFavoritesOnly }
              .testTag("btn_filter_favorites")
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                if (showFavoritesOnly) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                contentDescription = "Favorites Filter",
                tint = if (showFavoritesOnly) palette.textOnAccent else palette.textPrimary,
                modifier = Modifier.size(18.dp)
              )
            }
          }

          Surface(
            shape = RoundedCornerShape(8.dp),
            color = if (showRecentsOnly) palette.accent else palette.cardBg,
            border = BorderStroke(1.dp, if (showRecentsOnly) palette.accentLight else palette.border),
            modifier = Modifier
              .size(48.dp)
              .clip(RoundedCornerShape(8.dp))
              .clickable { showRecentsOnly = !showRecentsOnly }
              .testTag("btn_filter_recents")
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                Icons.Filled.History,
                contentDescription = "Recent Models Filter",
                tint = if (showRecentsOnly) palette.textOnAccent else palette.textPrimary,
                modifier = Modifier.size(18.dp)
              )
            }
          }
        }

        Spacer(Modifier.height(6.dp))

        // Category Filter Chips
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
          ExpansionCategory.entries.forEach { cat ->
            val sel = selectedCategory == cat
            Surface(
              shape = RoundedCornerShape(6.dp),
              color = if (sel) palette.accent else palette.cardBg,
              border = BorderStroke(1.dp, if (sel) palette.accentLight else palette.border),
              modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .clickable { selectedCategory = cat }
                .testTag("cat_chip_${cat.name.lowercase()}")
            ) {
              Text(
                cat.label,
                color = if (sel) palette.textOnAccent else palette.textPrimary,
                fontSize = 10.sp,
                fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
              )
            }
          }
        }

        Spacer(Modifier.height(8.dp))

        if (filteredAssets.isEmpty()) {
          Box(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentAlignment = Alignment.Center
          ) {
            Text(
              "No matching models. Try clearing search or category filters.",
              color = palette.textSecondary,
              fontSize = 12.sp
            )
          }
        } else {
          LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(7.dp)
          ) {
            items(filteredAssets, key = { it.id }) { asset ->
              val isFav = asset.id in favoriteIds
              Surface(
                shape = RoundedCornerShape(8.dp),
                color = palette.cardBg,
                border = BorderStroke(1.dp, palette.border),
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable {
                    MassiveExpansionStudio.recordRecent(context, asset.id)
                    recentIds = MassiveExpansionStudio.getRecentIds(context)
                    onSpawnAsset(asset.id, asset.name)
                    onDismiss()
                  }
              ) {
                Row(
                  modifier = Modifier.padding(10.dp).fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                      Text(
                        asset.name,
                        color = palette.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                      )
                      if (asset.behaviorRole != BehaviorRole.NONE) {
                        Surface(
                          color = palette.panelSurface,
                          border = BorderStroke(1.dp, palette.accentLight),
                          shape = RoundedCornerShape(4.dp)
                        ) {
                          Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                          ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = palette.accent, modifier = Modifier.size(10.dp))
                            Spacer(Modifier.width(2.dp))
                            Text(asset.behaviorRole.label, color = palette.accent, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                          }
                        }
                      }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(asset.description, color = palette.textSecondary, fontSize = 10.5.sp)
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                      Text("${asset.domain.label}", color = palette.secondaryAccent, fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold)
                      Text("• ${asset.polygonCount} polys", color = palette.textMuted, fontSize = 9.5.sp)
                      Text("• ${asset.pbrMaterialName}", color = palette.textSecondary, fontSize = 9.5.sp)
                    }
                  }
                  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    IconButton(
                      onClick = {
                        favoriteIds = MassiveExpansionStudio.toggleFavorite(context, asset.id)
                      },
                      modifier = Modifier.size(40.dp).testTag("btn_fav_${asset.id}")
                    ) {
                      Icon(
                        if (isFav) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = if (isFav) "Remove Favorite" else "Add Favorite",
                        tint = if (isFav) palette.accent else palette.textMuted,
                        modifier = Modifier.size(17.dp)
                      )
                    }
                    Button(
                      onClick = {
                        MassiveExpansionStudio.recordRecent(context, asset.id)
                        recentIds = MassiveExpansionStudio.getRecentIds(context)
                        onSpawnAsset(asset.id, asset.name)
                        onDismiss()
                      },
                      colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accent,
                        contentColor = palette.textOnAccent
                      ),
                      contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                      modifier = Modifier.height(36.dp).testTag("spawn_expansion_${asset.id}")
                    ) {
                      Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                      Spacer(Modifier.width(3.dp))
                      Text("Spawn", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                  }
                }
              }
            }
          }
        }
      }

      Spacer(Modifier.height(8.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(
          "GLB Cache On Disk: ${"%.2f".format(installedMb)} MB ($downloadedPackCount/${packs.size} packs)",
          color = palette.textSecondary,
          fontSize = 10.5.sp,
          modifier = Modifier.weight(1f)
        )
        OutlinedButton(
          onClick = onDismiss,
          colors = ButtonDefaults.outlinedButtonColors(
            containerColor = palette.buttonSurface,
            contentColor = palette.textPrimary
          ),
          border = BorderStroke(1.dp, palette.borderBright),
          modifier = Modifier.height(38.dp)
        ) {
          Text("Close", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
      }
    }
  }
}
