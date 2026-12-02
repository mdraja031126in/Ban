package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.stickers.*
import com.example.ui.components.StudioCancelButton
import com.example.ui.theme.*
import com.example.viewmodel.StudioViewModel
import kotlinx.coroutines.delay
import java.util.Locale

private enum class StickerStudioTab(val label: String) {
  CATALOG("Stickers Catalog"),
  TRANSFORM_CROP("Transform & Crop"),
  LOOK_KEYFRAMES("Look & Keyframes")
}

@Composable
fun StickerStudioScreen(
  viewModel: StudioViewModel,
  onBack: () -> Unit,
  onOpen3dSceneAfterSpawn: () -> Unit = {},
  onOpenVideoAfterSend: () -> Unit = {},
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  val palette = LocalStudioPalette.current
  val layers by viewModel.stickerLayers.collectAsStateWithLifecycle()

  var selectedLayerId by remember { mutableStateOf(layers.firstOrNull()?.id) }
  var activeTab by remember { mutableStateOf(StickerStudioTab.CATALOG) }
  var selectedCategory by remember { mutableStateOf<StickerCategory?>(null) }
  var searchQuery by remember { mutableStateOf("") }
  var favoritesOnly by remember { mutableStateOf(false) }
  var favoriteIds by remember { mutableStateOf(StickerRepository.getFavorites(context)) }
  var recentIds by remember { mutableStateOf(StickerRepository.getRecentIds(context)) }
  var importedStickers by remember { mutableStateOf(StickerRepository.listImportedStickers(context)) }

  var playheadSec by remember { mutableFloatStateOf(0.5f) }
  var isPlaying by remember { mutableStateOf(false) }
  var statusToast by remember { mutableStateOf<String?>(null) }

  val selectedLayer = layers.firstOrNull { it.id == selectedLayerId } ?: layers.firstOrNull()
  val totalDuration = (layers.maxOfOrNull { it.endTimeSec } ?: 5f).coerceAtLeast(5f)

  LaunchedEffect(layers) {
    if (selectedLayerId == null || layers.none { it.id == selectedLayerId }) {
      selectedLayerId = layers.firstOrNull()?.id
    }
  }

  LaunchedEffect(isPlaying, totalDuration) {
    while (isPlaying) {
      delay(33L)
      val next = playheadSec + 0.033f
      playheadSec = if (next > totalDuration) 0f else next
    }
  }

  fun updateSelected(transform: (StickerLayer) -> StickerLayer) {
    val sel = selectedLayer ?: return
    viewModel.setStickerLayers(layers.map { if (it.id == sel.id) transform(it) else it })
  }

  fun addOrSelectBuiltin(item: BuiltInSticker) {
    StickerRepository.markRecent(context, item.id)
    recentIds = StickerRepository.getRecentIds(context)
    val layer = StickerLayer(
      name = item.name,
      builtinId = item.id,
      isAnimated = item.isAnimated,
      startTimeSec = 0f,
      endTimeSec = 5f,
      layerOrder = layers.size
    )
    viewModel.setStickerLayers(layers + layer)
    selectedLayerId = layer.id
    statusToast = "Added sticker: ${item.name}"
  }

  fun handleImportedUri(uri: Uri) {
    val res = StickerRepository.importStickerFromUri(context, uri)
    res.onSuccess { imported ->
      importedStickers = StickerRepository.listImportedStickers(context)
      StickerRepository.markRecent(context, "imp:${imported.localPath}")
      recentIds = StickerRepository.getRecentIds(context)
      val ext = imported.extension.lowercase()
      val layer = StickerLayer(
        name = imported.displayName,
        importedPath = imported.localPath,
        isAnimated = ext == "gif" || ext == "webp",
        startTimeSec = 0f,
        endTimeSec = 5f,
        layerOrder = layers.size
      )
      viewModel.setStickerLayers(layers + layer)
      selectedLayerId = layer.id
      statusToast = "Imported sticker: ${imported.displayName}"
    }.onFailure { err ->
      statusToast = "Import failed: ${err.message}"
    }
  }

  val photoPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia()
  ) { uri -> if (uri != null) handleImportedUri(uri) }

  val docPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument()
  ) { uri -> if (uri != null) handleImportedUri(uri) }

  val filteredBuiltins = remember(selectedCategory, searchQuery, favoritesOnly, favoriteIds) {
    StickerRepository.searchCatalog(selectedCategory, searchQuery, favoritesOnly, favoriteIds)
  }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    containerColor = palette.darkBase,
    contentWindowInsets = WindowInsets.safeDrawing
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .background(palette.darkBase)
    ) {
      // Top Bar
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .height(52.dp)
          .background(palette.header)
          .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = palette.cardBg,
            border = BorderStroke(1.dp, palette.border),
            modifier = Modifier
              .size(38.dp)
              .clip(RoundedCornerShape(8.dp))
              .clickable(onClick = onBack)
              .testTag("btn_sticker_studio_back")
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = palette.textPrimary)
            }
          }
          Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = palette.accent, modifier = Modifier.size(20.dp))
          Text("Sticker Studio", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }

        Row(
          modifier = Modifier.horizontalScroll(rememberScrollState()),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          OutlinedButton(
            onClick = {
              photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            border = BorderStroke(1.dp, palette.borderBright),
            colors = ButtonDefaults.outlinedButtonColors(containerColor = palette.cardBg),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
            modifier = Modifier.height(32.dp).testTag("btn_sticker_import_photo")
          ) {
            Icon(Icons.Default.Image, null, tint = palette.accent, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(4.dp))
            Text("PNG/Photo", color = palette.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
          }

          OutlinedButton(
            onClick = {
              docPickerLauncher.launch(arrayOf("image/*", "image/svg+xml", "*/*"))
            },
            border = BorderStroke(1.dp, palette.borderBright),
            colors = ButtonDefaults.outlinedButtonColors(containerColor = palette.cardBg),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
            modifier = Modifier.height(32.dp).testTag("btn_sticker_import_file")
          ) {
            Icon(Icons.Default.UploadFile, null, tint = palette.textPrimary, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(4.dp))
            Text("SVG/GIF", color = palette.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
          }

          if (selectedLayer != null) {
            Button(
              onClick = {
                viewModel.spawnStickerLayerIn3dScene(selectedLayer)
                onOpen3dSceneAfterSpawn()
              },
              colors = ButtonDefaults.buttonColors(containerColor = palette.cardBg),
              border = BorderStroke(1.dp, palette.accent),
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
              modifier = Modifier.height(32.dp).testTag("btn_sticker_send_3d")
            ) {
              Text("To 3D", color = palette.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }

            Button(
              onClick = {
                viewModel.sendStickerLayerToVideoEditor(selectedLayer)
                onOpenVideoAfterSend()
              },
              colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
              modifier = Modifier.height(32.dp).testTag("btn_sticker_send_video")
            ) {
              Text("To Video", color = palette.textOnAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
          }

          StudioCancelButton(label = "Exit", onClick = onBack, modifier = Modifier.height(34.dp), testTag = "btn_exit_sticker_studio")
        }
      }

      statusToast?.let { msg ->
        Surface(color = palette.cardBg, modifier = Modifier.fillMaxWidth()) {
          Text(msg, color = palette.accent, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
        }
      }

      BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
        val isWide = maxWidth >= 720.dp

        val previewPane: @Composable (Modifier) -> Unit = { paneMod ->
          Column(modifier = paneMod.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val previewBmp = remember(layers, playheadSec) {
              val bmp = Bitmap.createBitmap(640, 360, Bitmap.Config.ARGB_8888)
              val canvas = Canvas(bmp)
              canvas.drawColor(0xFF141822.toInt())
              val gridPaint = android.graphics.Paint().apply {
                color = 0x22FFFFFF
                strokeWidth = 1f
              }
              for (gx in 0..640 step 40) canvas.drawLine(gx.toFloat(), 0f, gx.toFloat(), 360f, gridPaint)
              for (gy in 0..360 step 40) canvas.drawLine(0f, gy.toFloat(), 640f, gy.toFloat(), gridPaint)
              layers.sortedBy { it.layerOrder }.forEach { l ->
                StickerRepository.renderStickerLayerToCanvas(canvas, l, playheadSec, 640, 360)
              }
              bmp
            }

            Box(
              modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(10.dp))
                .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                .pointerInput(selectedLayer?.id) {
                  detectDragGestures { change, dragAmount ->
                    change.consume()
                    val sel = selectedLayer ?: return@detectDragGestures
                    val dx = dragAmount.x / size.width.coerceAtLeast(1)
                    val dy = dragAmount.y / size.height.coerceAtLeast(1)
                    updateSelected {
                      it.copy(
                        posX = (it.posX + dx).coerceIn(0.05f, 0.95f),
                        posY = (it.posY + dy).coerceIn(0.05f, 0.95f)
                      )
                    }
                  }
                },
              contentAlignment = Alignment.Center
            ) {
              Image(
                bitmap = previewBmp.asImageBitmap(),
                contentDescription = "Sticker Preview",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
              )
              if (layers.isEmpty()) {
                Text("Pick any sticker or import PNG/SVG/GIF below", color = palette.textSecondary, fontSize = 12.sp)
              }
              Surface(
                color = Color.Black.copy(alpha = 0.68f),
                shape = RoundedCornerShape(4.dp),
                modifier = Modifier.align(Alignment.TopStart).padding(8.dp)
              ) {
                Text(
                  "Drag to position • ${String.format(Locale.US, "%.2fs / %.1fs", playheadSec, totalDuration)}",
                  color = Color.White,
                  fontSize = 10.sp,
                  modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
              }
            }

            // Playback & Active Sticker Layers strip
            Card(
              colors = CardDefaults.cardColors(containerColor = palette.panelSurface),
              border = BorderStroke(1.dp, palette.border),
              shape = RoundedCornerShape(8.dp)
            ) {
              Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  IconButton(onClick = { isPlaying = !isPlaying }, modifier = Modifier.size(34.dp)) {
                    Icon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, "Play Sticker Preview", tint = palette.accent)
                  }
                  Slider(
                    value = playheadSec.coerceIn(0f, totalDuration),
                    onValueChange = { playheadSec = it },
                    valueRange = 0f..totalDuration,
                    modifier = Modifier.weight(1f).height(24.dp),
                    colors = SliderDefaults.colors(thumbColor = palette.accent, activeTrackColor = palette.accent)
                  )
                }

                if (layers.isNotEmpty()) {
                  Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                  ) {
                    layers.forEach { layer ->
                      val sel = layer.id == selectedLayer?.id
                      Surface(
                        color = if (sel) palette.accent.copy(alpha = 0.25f) else palette.cardBg,
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, if (sel) palette.accent else palette.border),
                        modifier = Modifier.clickable { selectedLayerId = layer.id }
                      ) {
                        Row(
                          modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                          verticalAlignment = Alignment.CenterVertically,
                          horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                          Text(layer.name, color = palette.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                          IconButton(
                            onClick = { viewModel.removeStickerLayer(layer.id) },
                            modifier = Modifier.size(18.dp)
                          ) {
                            Icon(Icons.Default.Close, "Remove Sticker", tint = palette.textPrimary, modifier = Modifier.size(13.dp))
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

        val inspectorPane: @Composable (Modifier) -> Unit = { inspMod ->
          Card(
            modifier = inspMod,
            colors = CardDefaults.cardColors(containerColor = palette.panelSurface),
            border = BorderStroke(1.dp, palette.border),
            shape = RoundedCornerShape(0.dp)
          ) {
            Column(modifier = Modifier.fillMaxSize()) {
              Row(
                modifier = Modifier.fillMaxWidth().background(palette.header).padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
              ) {
                StickerStudioTab.entries.forEach { tab ->
                  val sel = tab == activeTab
                  Surface(
                    color = if (sel) palette.accent else palette.cardBg,
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, if (sel) palette.accentLight else palette.border),
                    modifier = Modifier.weight(1f).clickable { activeTab = tab }
                  ) {
                    Box(modifier = Modifier.padding(vertical = 7.dp), contentAlignment = Alignment.Center) {
                      Text(tab.label, color = if (sel) palette.textOnAccent else palette.textPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                  }
                }
              }

              Column(
                modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
              ) {
                when (activeTab) {
                  StickerStudioTab.CATALOG -> {
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                      OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        label = { Text("Search stickers...") },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Default.Search, null, tint = palette.textSecondary) },
                        colors = OutlinedTextFieldDefaults.colors(
                          focusedBorderColor = palette.accent,
                          unfocusedBorderColor = palette.border,
                          focusedTextColor = palette.textPrimary,
                          unfocusedTextColor = palette.textPrimary
                        ),
                        modifier = Modifier.weight(1f).testTag("input_sticker_search")
                      )
                      FilterChip(
                        selected = favoritesOnly,
                        onClick = { favoritesOnly = !favoritesOnly },
                        label = { Text("Favs", fontSize = 11.sp) },
                        leadingIcon = {
                          Icon(
                            if (favoritesOnly) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            null,
                            tint = palette.accent,
                            modifier = Modifier.size(16.dp)
                          )
                        }
                      )
                    }

                    // All 16 Category Chips
                    Row(
                      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                      horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                      FilterChip(
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null },
                        label = { Text("All (${StickerRepository.builtInCatalog.size})", fontSize = 10.sp) }
                      )
                      StickerCategory.entries.forEach { cat ->
                        FilterChip(
                          selected = selectedCategory == cat,
                          onClick = { selectedCategory = cat },
                          label = { Text(cat.label, fontSize = 10.sp) },
                          modifier = Modifier.testTag("sticker_cat_${cat.name.lowercase()}")
                        )
                      }
                    }

                    if (selectedCategory == StickerCategory.IMPORTED || importedStickers.isNotEmpty()) {
                      Text("Imported Stickers (${importedStickers.size})", color = palette.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                      if (importedStickers.isEmpty()) {
                        Text("Tap PNG/Photo or SVG/GIF in the top bar to import custom artwork.", color = palette.textSecondary, fontSize = 11.sp)
                      } else {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                          items(importedStickers, key = { it.id }) { imp ->
                            val previewLayer = StickerLayer(name = imp.displayName, importedPath = imp.localPath)
                            val thumb = remember(imp.localPath) {
                              StickerRepository.renderStickerSpriteBitmap(previewLayer, 0f, 128)
                            }
                            Surface(
                              color = palette.cardBg,
                              shape = RoundedCornerShape(8.dp),
                              border = BorderStroke(1.dp, palette.border),
                              modifier = Modifier
                                .width(86.dp)
                                .clickable {
                                  val ext = imp.extension.lowercase()
                                  val next = StickerLayer(
                                    name = imp.displayName,
                                    importedPath = imp.localPath,
                                    isAnimated = ext == "gif" || ext == "webp",
                                    layerOrder = layers.size
                                  )
                                  viewModel.setStickerLayers(layers + next)
                                  selectedLayerId = next.id
                                  statusToast = "Added ${imp.displayName}"
                                }
                            ) {
                              Column(modifier = Modifier.padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                if (thumb != null) {
                                  Image(bitmap = thumb.asImageBitmap(), contentDescription = imp.displayName, modifier = Modifier.size(48.dp))
                                } else {
                                  Icon(Icons.Default.Image, null, tint = palette.accent, modifier = Modifier.size(48.dp))
                                }
                                Text(imp.displayName, color = palette.textPrimary, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                              }
                            }
                          }
                        }
                      }
                    }

                    if (recentIds.isNotEmpty() && searchQuery.isBlank() && selectedCategory == null) {
                      val recentItems = recentIds.mapNotNull { id -> StickerRepository.builtInCatalog.firstOrNull { it.id == id } }
                      if (recentItems.isNotEmpty()) {
                        Text("Recently Used", color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                          items(recentItems, key = { "rec_${it.id}" }) { st ->
                            StickerCatalogTile(
                              item = st,
                              isFavorite = favoriteIds.contains(st.id),
                              onAdd = { addOrSelectBuiltin(st) },
                              onToggleFavorite = { favoriteIds = StickerRepository.toggleFavorite(context, st.id) }
                            )
                          }
                        }
                      }
                    }

                    Text("Catalog (${filteredBuiltins.size})", color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    filteredBuiltins.chunked(3).forEach { rowItems ->
                      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        rowItems.forEach { st ->
                          Box(modifier = Modifier.weight(1f)) {
                            StickerCatalogTile(
                              item = st,
                              isFavorite = favoriteIds.contains(st.id),
                              onAdd = { addOrSelectBuiltin(st) },
                              onToggleFavorite = { favoriteIds = StickerRepository.toggleFavorite(context, st.id) },
                              modifier = Modifier.fillMaxWidth()
                            )
                          }
                        }
                        repeat(3 - rowItems.size) { Spacer(Modifier.weight(1f)) }
                      }
                    }
                  }

                  StickerStudioTab.TRANSFORM_CROP -> {
                    if (selectedLayer == null) {
                      Text("Add or select a sticker layer to adjust scale, flip, and crop.", color = palette.textSecondary, fontSize = 12.sp)
                    } else {
                      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                          onClick = { updateSelected { it.copy(flipH = !it.flipH) } },
                          border = BorderStroke(1.dp, if (selectedLayer.flipH) palette.accent else palette.border),
                          modifier = Modifier.weight(1f)
                        ) { Text("Flip H", color = palette.textPrimary, fontSize = 11.sp) }
                        OutlinedButton(
                          onClick = { updateSelected { it.copy(flipV = !it.flipV) } },
                          border = BorderStroke(1.dp, if (selectedLayer.flipV) palette.accent else palette.border),
                          modifier = Modifier.weight(1f)
                        ) { Text("Flip V", color = palette.textPrimary, fontSize = 11.sp) }
                      }
                      StudioSliderRow("Scale", selectedLayer.scale, 0.25f, 3.0f, defaultValue = 1.0f) { v ->
                        updateSelected { it.copy(scale = v) }
                      }
                      StudioSliderRow("Rotation (deg)", selectedLayer.rotationDeg, -180f, 180f, unit = "°", decimals = 0, defaultValue = 0f) { v ->
                        updateSelected { it.copy(rotationDeg = v) }
                      }
                      StudioSliderRow("Position X", selectedLayer.posX, 0.05f, 0.95f, defaultValue = 0.5f) { v ->
                        updateSelected { it.copy(posX = v) }
                      }
                      StudioSliderRow("Position Y", selectedLayer.posY, 0.05f, 0.95f, defaultValue = 0.5f) { v ->
                        updateSelected { it.copy(posY = v) }
                      }
                      HorizontalDivider(color = palette.border)
                      Text("Crop Edges", color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                      StudioSliderRow("Crop Left", selectedLayer.cropLeft, 0f, 0.45f, defaultValue = 0f) { v ->
                        updateSelected { it.copy(cropLeft = v) }
                      }
                      StudioSliderRow("Crop Right", selectedLayer.cropRight, 0.55f, 1f, defaultValue = 1f) { v ->
                        updateSelected { it.copy(cropRight = v) }
                      }
                      StudioSliderRow("Crop Top", selectedLayer.cropTop, 0f, 0.45f, defaultValue = 0f) { v ->
                        updateSelected { it.copy(cropTop = v) }
                      }
                      StudioSliderRow("Crop Bottom", selectedLayer.cropBottom, 0.55f, 1f, defaultValue = 1f) { v ->
                        updateSelected { it.copy(cropBottom = v) }
                      }
                    }
                  }

                  StickerStudioTab.LOOK_KEYFRAMES -> {
                    if (selectedLayer == null) {
                      Text("Add or select a sticker layer to adjust color, glow, outline, and keyframes.", color = palette.textSecondary, fontSize = 12.sp)
                    } else {
                      StudioSliderRow("Opacity", selectedLayer.opacity, 0f, 1f, defaultValue = 1f) { v ->
                        updateSelected { it.copy(opacity = v) }
                      }
                      StudioSliderRow("Brightness", selectedLayer.brightness, -0.5f, 0.5f, defaultValue = 0f) { v ->
                        updateSelected { it.copy(brightness = v) }
                      }
                      StudioSliderRow("Contrast", selectedLayer.contrast, 0.3f, 2.2f, defaultValue = 1f) { v ->
                        updateSelected { it.copy(contrast = v) }
                      }
                      Text("Tint Color", color = palette.textSecondary, fontSize = 11.sp)
                      ColorSwatchStrip(
                        colorsArgb = listOf(
                          AndroidColor.WHITE, 0xFFFB923C.toInt(), 0xFF38BDF8.toInt(),
                          0xFFF43F5E.toInt(), 0xFF4ADE80.toInt(), 0xFFFACC15.toInt(), 0xFFA855F7.toInt()
                        ),
                        selectedArgb = selectedLayer.tintColorArgb
                      ) { argb -> updateSelected { it.copy(tintColorArgb = argb) } }
                      StudioSliderRow("Tint Strength", selectedLayer.tintStrength, 0f, 1f, defaultValue = 0f) { v ->
                        updateSelected { it.copy(tintStrength = v) }
                      }
                      StudioSliderRow("Outline Width", selectedLayer.outlineWidth, 0f, 14f, defaultValue = 0f) { v ->
                        updateSelected { it.copy(outlineWidth = v) }
                      }
                      StudioSliderRow("Shadow Radius", selectedLayer.shadowRadius, 0f, 18f, defaultValue = 0f) { v ->
                        updateSelected { it.copy(shadowRadius = v) }
                      }
                      StudioSliderRow("Glow Intensity", selectedLayer.glowIntensity, 0f, 1f, defaultValue = 0f) { v ->
                        updateSelected { it.copy(glowIntensity = v) }
                      }
                      HorizontalDivider(color = palette.border)
                      Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                      ) {
                        Text("Sticker Keyframes (${selectedLayer.keyframes.size})", color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Button(
                          onClick = {
                            val localT = (playheadSec - selectedLayer.startTimeSec).coerceAtLeast(0f)
                            val kf = StickerKeyframe(
                              timeSec = localT,
                              posX = selectedLayer.posX,
                              posY = selectedLayer.posY,
                              scale = selectedLayer.scale,
                              rotationDeg = selectedLayer.rotationDeg,
                              opacity = selectedLayer.opacity
                            )
                            val nextKfs = (selectedLayer.keyframes.filterNot { kotlin.math.abs(it.timeSec - localT) < 0.08f } + kf)
                              .sortedBy { it.timeSec }
                            updateSelected { it.copy(keyframes = nextKfs) }
                          },
                          colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                          contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                          modifier = Modifier.height(30.dp).testTag("btn_add_sticker_keyframe")
                        ) {
                          Text("+ KF @ ${"%.1f".format(playheadSec)}s", color = palette.textOnAccent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                      }
                      selectedLayer.keyframes.forEach { kf ->
                        Surface(
                          color = palette.cardBg,
                          shape = RoundedCornerShape(6.dp),
                          border = BorderStroke(1.dp, palette.border),
                          modifier = Modifier.fillMaxWidth()
                        ) {
                          Row(
                            modifier = Modifier.padding(8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                          ) {
                            Text(
                              "KF @ ${"%.2f".format(kf.timeSec)}s • Scale ${"%.1f".format(kf.scale)} • Rot ${kf.rotationDeg.toInt()}°",
                              color = palette.accent,
                              fontSize = 10.sp
                            )
                            IconButton(
                              onClick = { updateSelected { it.copy(keyframes = it.keyframes.filterNot { k -> k.id == kf.id }) } },
                              modifier = Modifier.size(22.dp)
                            ) {
                              Icon(Icons.Default.Delete, "Delete Keyframe", tint = palette.textPrimary, modifier = Modifier.size(14.dp))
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

        if (isWide) {
          Row(Modifier.fillMaxSize()) {
            previewPane(Modifier.weight(1.1f).fillMaxHeight())
            inspectorPane(Modifier.width(360.dp).fillMaxHeight())
          }
        } else {
          Column(Modifier.fillMaxSize()) {
            previewPane(Modifier.weight(0.85f).fillMaxWidth())
            inspectorPane(Modifier.weight(1.15f).fillMaxWidth())
          }
        }
      }
    }
  }
}

@Composable
private fun StickerCatalogTile(
  item: BuiltInSticker,
  isFavorite: Boolean,
  onAdd: () -> Unit,
  onToggleFavorite: () -> Unit,
  modifier: Modifier = Modifier
) {
  val palette = LocalStudioPalette.current
  val thumb = remember(item.id) {
    StickerRepository.renderStickerSpriteBitmap(
      StickerLayer(name = item.name, builtinId = item.id, isAnimated = item.isAnimated),
      animTimeSec = 0.25f,
      sizePx = 128
    )
  }
  Surface(
    color = palette.cardBg,
    shape = RoundedCornerShape(8.dp),
    border = BorderStroke(1.dp, palette.border),
    modifier = modifier
      .clip(RoundedCornerShape(8.dp))
      .clickable(onClick = onAdd)
      .testTag("sticker_tile_${item.id}")
  ) {
    Box(modifier = Modifier.padding(6.dp)) {
      Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
      ) {
        if (thumb != null) {
          Image(bitmap = thumb.asImageBitmap(), contentDescription = item.name, modifier = Modifier.size(50.dp))
        }
        Text(item.name, color = palette.textPrimary, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
          if (item.isAnimated) "Animated" else item.category.label,
          color = if (item.isAnimated) palette.accent else palette.textSecondary,
          fontSize = 8.5.sp,
          maxLines = 1
        )
      }
      IconButton(
        onClick = onToggleFavorite,
        modifier = Modifier.align(Alignment.TopEnd).size(22.dp)
      ) {
        Icon(
          if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
          contentDescription = "Favorite",
          tint = palette.textPrimary,
          modifier = Modifier.size(14.dp)
        )
      }
    }
  }
}
