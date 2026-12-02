package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.io.AssetCategory
import com.example.io.ImportCenterRepository
import com.example.textstudio.*
import com.example.ui.components.PrecisionSliderField
import com.example.ui.components.StudioCancelButton
import com.example.ui.theme.*
import com.example.viewmodel.StudioViewModel
import kotlinx.coroutines.delay
import java.util.Locale
import java.util.UUID

private enum class TextInspectorTab(val label: String) {
  TEXT_FONT("Text & Font"),
  STYLE_BG("Style & BG"),
  EXTRUDE_3D("3D Mesh"),
  ANIMATE("Animate & KF")
}

@Composable
fun TextStudioScreen(
  viewModel: StudioViewModel,
  onBack: () -> Unit,
  onOpen3dSceneAfterSpawn: () -> Unit = {},
  onOpenVideoAfterSend: () -> Unit = {},
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  val palette = LocalStudioPalette.current
  val layers by viewModel.textLayers.collectAsStateWithLifecycle()
  var selectedLayerId by remember { mutableStateOf(layers.firstOrNull()?.id) }
  var activeTab by remember { mutableStateOf(TextInspectorTab.TEXT_FONT) }
  var playheadSec by remember { mutableFloatStateOf(0.8f) }
  var isPlaying by remember { mutableStateOf(false) }
  var importedFonts by remember { mutableStateOf(ImportCenterRepository.listFonts(context)) }
  var statusToast by remember { mutableStateOf<String?>(null) }

  val undoStack = remember { mutableStateListOf<List<TextLayer>>() }
  val redoStack = remember { mutableStateListOf<List<TextLayer>>() }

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

  fun commitLayers(next: List<TextLayer>, selectId: String? = selectedLayerId) {
    undoStack.add(layers)
    if (undoStack.size > 40) undoStack.removeAt(0)
    redoStack.clear()
    viewModel.setTextLayers(next)
    selectedLayerId = selectId
  }

  fun updateSelected(transform: (TextLayer) -> TextLayer) {
    val sel = selectedLayer ?: return
    commitLayers(layers.map { if (it.id == sel.id) transform(it) else it }, sel.id)
  }

  val fontPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument()
  ) { uri ->
    if (uri != null) {
      val res = ImportCenterRepository.importFromUri(context, uri, AssetCategory.FONTS)
      res.onSuccess { item ->
        importedFonts = ImportCenterRepository.listFonts(context)
        updateSelected { it.copy(customFontPath = item.localPath) }
        statusToast = "Imported font: ${item.displayName}"
      }.onFailure { err ->
        statusToast = "Font import failed: ${err.message}"
      }
    }
  }

  val swatchColors = listOf(
    0xFFFFFFFF.toInt(), 0xFF000000.toInt(), 0xFFF97316.toInt(), 0xFF38BDF8.toInt(),
    0xFFFACC15.toInt(), 0xFF22C55E.toInt(), 0xFFEF4444.toInt(), 0xFFA855F7.toInt(),
    0xFFEC4899.toInt(), 0xFF14B8A6.toInt()
  )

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
      // Header Bar (splits action row on compact widths so no buttons clip or require blind scrolling)
      BoxWithConstraints(
        modifier = Modifier
          .fillMaxWidth()
          .background(palette.header)
      ) {
        val isCompactHeader = maxWidth < 540.dp
        val addLayerButton: @Composable () -> Unit = {
          Button(
            onClick = {
              val nl = TextLayer(
                name = "Layer ${layers.size + 1}",
                text = "NEW TITLE",
                startTimeSec = playheadSec,
                endTimeSec = playheadSec + 4f,
                posY = (0.35f + (layers.size % 3) * 0.2f).coerceIn(0.2f, 0.8f)
              )
              commitLayers(layers + nl, nl.id)
            },
            colors = ButtonDefaults.buttonColors(containerColor = palette.cardBg),
            border = BorderStroke(1.dp, palette.secondaryAccent),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
            modifier = Modifier.height(32.dp).testTag("btn_text_add_layer")
          ) {
            Text("+ Layer", color = palette.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
          }
        }
        val to3dButton: @Composable () -> Unit = {
          Button(
            onClick = {
              selectedLayer?.let {
                viewModel.spawnTextLayerIn3dScene(context, it)
                statusToast = "Added 3D Text mesh to Scene"
                onOpen3dSceneAfterSpawn()
              }
            },
            colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
            contentPadding = PaddingValues(horizontal = 9.dp, vertical = 2.dp),
            modifier = Modifier.height(32.dp).testTag("btn_text_send_3d")
          ) {
            Text("To 3D Scene", color = palette.textOnAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
          }
        }
        val toVideoButton: @Composable () -> Unit = {
          Button(
            onClick = {
              selectedLayer?.let {
                viewModel.sendTextLayerToVideoEditor(it)
                statusToast = "Sent '${it.name}' to Video Editor"
                onOpenVideoAfterSend()
              }
            },
            colors = ButtonDefaults.buttonColors(containerColor = palette.cardBg),
            border = BorderStroke(1.dp, palette.borderBright),
            contentPadding = PaddingValues(horizontal = 9.dp, vertical = 2.dp),
            modifier = Modifier.height(32.dp).testTag("btn_text_send_video")
          ) {
            Text("To Video", color = palette.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
          }
        }

        Column(modifier = Modifier.fillMaxWidth()) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .height(52.dp)
              .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              Surface(
                shape = RoundedCornerShape(8.dp),
                color = palette.cardBg,
                border = BorderStroke(1.dp, palette.border),
                modifier = Modifier
                  .size(36.dp)
                  .clip(RoundedCornerShape(8.dp))
                  .clickable(onClick = onBack)
                  .testTag("btn_text_studio_back")
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = palette.textPrimary)
                }
              }
              Icon(Icons.Default.Title, null, tint = palette.accent, modifier = Modifier.size(20.dp))
              Text("Text Studio", color = palette.textPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1)
            }

            Row(
              modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState()),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End)
            ) {
              IconButton(
                onClick = {
                  if (undoStack.isNotEmpty()) {
                    val prev = undoStack.removeAt(undoStack.lastIndex)
                    redoStack.add(layers)
                    viewModel.setTextLayers(prev)
                  }
                },
                enabled = undoStack.isNotEmpty(),
                modifier = Modifier.size(34.dp)
              ) {
                Icon(Icons.AutoMirrored.Filled.Undo, "Undo", tint = if (undoStack.isNotEmpty()) palette.textPrimary else palette.textMuted)
              }
              IconButton(
                onClick = {
                  if (redoStack.isNotEmpty()) {
                    val next = redoStack.removeAt(redoStack.lastIndex)
                    undoStack.add(layers)
                    viewModel.setTextLayers(next)
                  }
                },
                enabled = redoStack.isNotEmpty(),
                modifier = Modifier.size(34.dp)
              ) {
                Icon(Icons.AutoMirrored.Filled.Redo, "Redo", tint = if (redoStack.isNotEmpty()) palette.textPrimary else palette.textMuted)
              }
              if (!isCompactHeader) {
                addLayerButton()
                to3dButton()
                toVideoButton()
              }
              StudioCancelButton(label = "Exit", onClick = onBack, modifier = Modifier.height(34.dp), testTag = "btn_exit_text_studio")
            }
          }

          if (isCompactHeader) {
            HorizontalDivider(color = palette.border)
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
              addLayerButton()
              to3dButton()
              toVideoButton()
            }
          }
        }
      }

      if (statusToast != null) {
        Surface(
          color = palette.cardBg,
          modifier = Modifier.fillMaxWidth().clickable { statusToast = null }
        ) {
          Text(statusToast!!, color = palette.accent, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
        }
      }

      BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
        val isWide = maxWidth >= 700.dp

        val previewAndTimeline: @Composable (Modifier) -> Unit = { paneMod ->
          Column(
            modifier = paneMod.padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            // Live Preview Box (drag to position selected layer)
            BoxWithConstraints(
              modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF101218))
                .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                .pointerInput(selectedLayer?.id) {
                  detectDragGestures { change, dragAmount ->
                    change.consume()
                    val sel = selectedLayer ?: return@detectDragGestures
                    val dx = dragAmount.x / size.width.coerceAtLeast(1)
                    val dy = dragAmount.y / size.height.coerceAtLeast(1)
                    viewModel.upsertTextLayer(
                      sel.copy(
                        posX = (sel.posX + dx).coerceIn(0.05f, 0.95f),
                        posY = (sel.posY + dy).coerceIn(0.05f, 0.95f)
                      )
                    )
                  }
                },
              contentAlignment = Alignment.Center
            ) {
              val previewBmp = remember(layers, playheadSec) {
                val bmp = Bitmap.createBitmap(720, 405, Bitmap.Config.ARGB_8888)
                val c = Canvas(bmp)
                c.drawColor(0xFF12151E.toInt())
                // Subtle guide grid
                val gp = android.graphics.Paint().apply {
                  color = 0x22FFFFFF
                  strokeWidth = 1f
                }
                c.drawLine(360f, 0f, 360f, 405f, gp)
                c.drawLine(0f, 202.5f, 720f, 202.5f, gp)
                layers.forEach { layer ->
                  TextStudioEngine.renderTextLayerToCanvas(c, layer, playheadSec, 720, 405, context)
                }
                bmp
              }
              Image(
                bitmap = previewBmp.asImageBitmap(),
                contentDescription = "Animated Text Preview",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
              )
              Surface(
                color = Color.Black.copy(alpha = 0.7f),
                shape = RoundedCornerShape(4.dp),
                modifier = Modifier.align(Alignment.TopStart).padding(8.dp)
              ) {
                Text(
                  String.format(Locale.US, "t = %.2fs / %.1fs • Drag text to move", playheadSec, totalDuration),
                  color = Color.White,
                  fontSize = 10.sp,
                  modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
              }
            }

            // Playback + Layer Strip
            Card(
              colors = CardDefaults.cardColors(containerColor = palette.panelSurface),
              border = BorderStroke(1.dp, palette.border),
              shape = RoundedCornerShape(8.dp),
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  IconButton(onClick = { playheadSec = 0f }, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Default.SkipPrevious, "Rewind", tint = palette.textPrimary)
                  }
                  IconButton(onClick = { isPlaying = !isPlaying }, modifier = Modifier.size(34.dp).testTag("btn_text_play_pause")) {
                    Icon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, "Play/Pause", tint = palette.accent)
                  }
                  Slider(
                    value = playheadSec,
                    onValueChange = { isPlaying = false; playheadSec = it },
                    valueRange = 0f..totalDuration,
                    modifier = Modifier.weight(1f).height(24.dp),
                    colors = SliderDefaults.colors(thumbColor = palette.accent, activeTrackColor = palette.accent)
                  )
                }

                Row(
                  modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  layers.forEach { layer ->
                    val sel = layer.id == selectedLayer?.id
                    Surface(
                      shape = RoundedCornerShape(6.dp),
                      color = if (sel) palette.accent.copy(alpha = 0.28f) else palette.cardBg,
                      border = BorderStroke(1.dp, if (sel) palette.accent else palette.border),
                      modifier = Modifier.clickable { selectedLayerId = layer.id }
                    ) {
                      Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                      ) {
                        Text(layer.name, color = palette.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        if (layers.size > 1) {
                          Icon(
                            Icons.Default.Close,
                            "Remove Layer",
                            tint = palette.textPrimary,
                            modifier = Modifier.size(14.dp).clickable {
                              commitLayers(layers.filterNot { it.id == layer.id })
                            }
                          )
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
              // Tab strip
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .background(palette.header)
                  .horizontalScroll(rememberScrollState())
                  .padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
              ) {
                TextInspectorTab.entries.forEach { tab ->
                  val sel = tab == activeTab
                  Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (sel) palette.accent else palette.cardBg,
                    border = BorderStroke(1.dp, if (sel) palette.accentLight else palette.border),
                    modifier = Modifier.clickable { activeTab = tab }.testTag("text_tab_${tab.name.lowercase()}")
                  ) {
                    Text(
                      tab.label,
                      color = if (sel) palette.textOnAccent else palette.textPrimary,
                      fontSize = 11.sp,
                      fontWeight = FontWeight.Bold,
                      modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                  }
                }
              }

              val sel = selectedLayer
              if (sel == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                  Text("Tap + Layer to create a title", color = palette.textSecondary)
                }
              } else {
                Column(
                  modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(10.dp),
                  verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                  when (activeTab) {
                    TextInspectorTab.TEXT_FONT -> {
                      OutlinedTextField(
                        value = sel.text,
                        onValueChange = { txt -> updateSelected { it.copy(text = txt, name = txt.lines().firstOrNull()?.take(16)?.ifBlank { it.name } ?: it.name) } },
                        label = { Text("Text Content") },
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth().testTag("input_text_studio_content"),
                        colors = OutlinedTextFieldDefaults.colors(
                          focusedBorderColor = palette.accent,
                          unfocusedBorderColor = palette.border,
                          focusedTextColor = palette.textPrimary,
                          unfocusedTextColor = palette.textPrimary
                        )
                      )

                      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Font Family", color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        TextButton(onClick = { fontPickerLauncher.launch(arrayOf("*/*")) }, modifier = Modifier.testTag("btn_import_ttf_font")) {
                          Icon(Icons.Default.UploadFile, null, tint = palette.accent, modifier = Modifier.size(16.dp))
                          Spacer(Modifier.width(4.dp))
                          Text("Import .TTF/.OTF", color = palette.accent, fontSize = 11.sp)
                        }
                      }

                      Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        TextFontOption.entries.forEach { f ->
                          val active = sel.customFontPath == null && sel.fontId == f.id
                          FilterChip(
                            selected = active,
                            onClick = { updateSelected { it.copy(fontId = f.id, customFontPath = null) } },
                            label = { Text(f.displayName, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = palette.accent, selectedLabelColor = palette.textOnAccent)
                          )
                        }
                        importedFonts.forEach { item ->
                          val active = sel.customFontPath == item.localPath
                          FilterChip(
                            selected = active,
                            onClick = { updateSelected { it.copy(customFontPath = item.localPath) } },
                            label = { Text(item.displayName.substringBeforeLast('.'), fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = palette.accent, selectedLabelColor = palette.textOnAccent)
                          )
                        }
                      }

                      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                          selected = sel.bold,
                          onClick = { updateSelected { it.copy(bold = !it.bold) } },
                          label = { Text("Bold", fontWeight = FontWeight.Bold) }
                        )
                        FilterChip(
                          selected = sel.italic,
                          onClick = { updateSelected { it.copy(italic = !it.italic) } },
                          label = { Text("Italic") }
                        )
                        TextAlignmentOption.entries.forEach { al ->
                          FilterChip(
                            selected = sel.alignment == al,
                            onClick = { updateSelected { it.copy(alignment = al) } },
                            label = { Text(al.label, fontSize = 11.sp) }
                          )
                        }
                      }

                      StudioSliderRow("Font Size", sel.fontSizeSp, 16f, 120f) { v -> updateSelected { it.copy(fontSizeSp = v) } }
                      StudioSliderRow("Letter Tracking", sel.charSpacing, -0.05f, 0.55f) { v -> updateSelected { it.copy(charSpacing = v) } }
                      StudioSliderRow("Line Height", sel.lineSpacing, 0.8f, 2.2f) { v -> updateSelected { it.copy(lineSpacing = v) } }
                      StudioSliderRow("Start Time (s)", sel.startTimeSec, 0f, 15f) { v -> updateSelected { it.copy(startTimeSec = v, endTimeSec = maxOf(it.endTimeSec, v + 0.5f)) } }
                      StudioSliderRow("End Time (s)", sel.endTimeSec, sel.startTimeSec + 0.5f, 20f) { v -> updateSelected { it.copy(endTimeSec = v) } }
                    }

                    TextInspectorTab.STYLE_BG -> {
                      Text("Primary Color", color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                      ColorSwatchStrip(swatchColors, sel.primaryColorArgb) { c -> updateSelected { it.copy(primaryColorArgb = c) } }

                      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Multi-Stop Gradient Fill", color = palette.textPrimary, fontSize = 12.sp)
                        Switch(checked = sel.useGradient, onCheckedChange = { g -> updateSelected { it.copy(useGradient = g) } })
                      }
                      if (sel.useGradient) {
                        ColorSwatchStrip(swatchColors, sel.secondaryColorArgb) { c -> updateSelected { it.copy(secondaryColorArgb = c) } }
                        StudioSliderRow("Gradient Angle", sel.gradientAngleDeg, 0f, 360f) { v -> updateSelected { it.copy(gradientAngleDeg = v) } }
                      }

                      Text("Outline / Border Color", color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                      ColorSwatchStrip(swatchColors, sel.outlineColorArgb) { c -> updateSelected { it.copy(outlineColorArgb = c) } }
                      StudioSliderRow("Outline Width", sel.outlineWidth, 0f, 18f) { v -> updateSelected { it.copy(outlineWidth = v) } }
                      StudioSliderRow("Shadow Blur", sel.shadowRadius, 0f, 28f) { v -> updateSelected { it.copy(shadowRadius = v) } }
                      StudioSliderRow("Neon Glow", sel.glowIntensity, 0f, 2.5f) { v -> updateSelected { it.copy(glowIntensity = v) } }

                      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Background Card", color = palette.textPrimary, fontSize = 12.sp)
                        Switch(checked = sel.bgEnabled, onCheckedChange = { b -> updateSelected { it.copy(bgEnabled = b) } })
                      }
                      if (sel.bgEnabled) {
                        ColorSwatchStrip(
                          listOf(0xCC111827.toInt(), 0xCC000000.toInt(), 0xCCF97316.toInt(), 0xCC1D4ED8.toInt(), 0xCCEF4444.toInt(), 0xCCFFFFFF.toInt()),
                          sel.bgColorArgb
                        ) { c -> updateSelected { it.copy(bgColorArgb = c) } }
                        StudioSliderRow("Corner Radius", sel.bgCornerRadius, 0f, 40f) { v -> updateSelected { it.copy(bgCornerRadius = v) } }
                        StudioSliderRow("Box Padding", sel.bgPadding, 4f, 48f) { v -> updateSelected { it.copy(bgPadding = v) } }
                      }
                    }

                    TextInspectorTab.EXTRUDE_3D -> {
                      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Enable 3D Extruded Mesh", color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Switch(checked = sel.enable3dExtrude, onCheckedChange = { e -> updateSelected { it.copy(enable3dExtrude = e) } })
                      }
                      StudioSliderRow("Extrusion Depth", sel.extrudeDepth, 0.05f, 2.0f) { v -> updateSelected { it.copy(extrudeDepth = v) } }
                      StudioSliderRow("Edge Bevel", sel.bevelDepth, 0f, 0.16f) { v -> updateSelected { it.copy(bevelDepth = v) } }

                      Text("3D PBR Surface Material", color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                      Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text3dMaterialStyle.entries.forEach { ms ->
                          FilterChip(
                            selected = sel.materialStyle3d == ms,
                            onClick = { updateSelected { it.copy(materialStyle3d = ms) } },
                            label = { Text(ms.label, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = palette.accent, selectedLabelColor = palette.textOnAccent)
                          )
                        }
                      }

                      Button(
                        onClick = {
                          viewModel.spawnTextLayerIn3dScene(context, sel)
                          statusToast = "3D Extruded Mesh added to Scene"
                          onOpen3dSceneAfterSpawn()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize()
                      ) {
                        Icon(Icons.Default.ViewInAr, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Generate & Place in 3D Scene", color = palette.textOnAccent, fontWeight = FontWeight.Bold)
                      }
                    }

                    TextInspectorTab.ANIMATE -> {
                      Text("Animation Target", color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextAnimationTargetMode.entries.forEach { mode ->
                          FilterChip(
                            selected = sel.targetMode == mode,
                            onClick = { updateSelected { it.copy(targetMode = mode) } },
                            label = { Text(mode.label, fontSize = 10.sp) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = palette.accent, selectedLabelColor = palette.textOnAccent)
                          )
                        }
                      }

                      Text("Entrance Animation Preset", color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                      Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        TextAnimationPreset.entries.forEach { preset ->
                          FilterChip(
                            selected = sel.preset == preset,
                            onClick = { updateSelected { it.copy(preset = preset) } },
                            label = { Text(preset.label, fontSize = 10.sp) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = palette.accent, selectedLabelColor = palette.textOnAccent)
                          )
                        }
                      }

                      StudioSliderRow("Preset Duration (s)", sel.presetDurationSec, 0.2f, 4.0f) { v -> updateSelected { it.copy(presetDurationSec = v) } }
                      StudioSliderRow("Scale", sel.scale, 0.2f, 3.0f) { v -> updateSelected { it.copy(scale = v) } }
                      StudioSliderRow("2D Rotation (deg)", sel.rotationDeg, -180f, 180f) { v -> updateSelected { it.copy(rotationDeg = v) } }
                      StudioSliderRow("Opacity", sel.opacity, 0f, 1f) { v -> updateSelected { it.copy(opacity = v) } }

                      HorizontalDivider(color = palette.border)
                      Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Keyframes (${sel.keyframes.size})", color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Button(
                          onClick = {
                            val localT = (playheadSec - sel.startTimeSec).coerceAtLeast(0f)
                            val ev = TextStudioEngine.evaluateLayerAtTime(sel, playheadSec)
                            val kf = TextKeyframe(
                              timeSec = localT,
                              offsetX = ev.offsetXNorm,
                              offsetY = ev.offsetYNorm,
                              scale = sel.scale,
                              rotationDeg = sel.rotationDeg,
                              opacity = sel.opacity,
                              glowIntensity = sel.glowIntensity,
                              extrudeDepth = sel.extrudeDepth,
                              tracking = sel.charSpacing
                            )
                            val nextKfs = (sel.keyframes.filterNot { kotlin.math.abs(it.timeSec - localT) < 0.05f } + kf)
                              .sortedBy { it.timeSec }
                            updateSelected { it.copy(keyframes = nextKfs) }
                          },
                          colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                          contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                          modifier = Modifier.height(30.dp).testTag("btn_add_text_keyframe")
                        ) {
                          Text("+ Keyframe @ ${"%.1f".format(playheadSec)}s", color = palette.textOnAccent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                      }

                      sel.keyframes.forEach { kf ->
                        Surface(
                          color = palette.cardBg,
                          shape = RoundedCornerShape(6.dp),
                          border = BorderStroke(1.dp, palette.border),
                          modifier = Modifier.fillMaxWidth()
                        ) {
                          Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                              Text("KF @ ${"%.2f".format(kf.timeSec)}s • ${kf.easing.label}", color = palette.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                              IconButton(
                                onClick = { updateSelected { it.copy(keyframes = it.keyframes.filterNot { k -> k.id == kf.id }) } },
                                modifier = Modifier.size(22.dp)
                              ) {
                                Icon(Icons.Default.Delete, "Delete Keyframe", tint = palette.textPrimary, modifier = Modifier.size(14.dp))
                              }
                            }
                            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                              TextEasingCurve.entries.forEach { ec ->
                                FilterChip(
                                  selected = kf.easing == ec,
                                  onClick = {
                                    updateSelected { layer ->
                                      layer.copy(keyframes = layer.keyframes.map { if (it.id == kf.id) it.copy(easing = ec) else it })
                                    }
                                  },
                                  label = { Text(ec.label, fontSize = 9.sp) }
                                )
                              }
                            }
                            StudioSliderRow("KF Scale", kf.scale, 0.2f, 3f) { v ->
                              updateSelected { l -> l.copy(keyframes = l.keyframes.map { if (it.id == kf.id) it.copy(scale = v) else it }) }
                            }
                            StudioSliderRow("KF 3D Tilt Y", kf.rot3dY, -80f, 80f) { v ->
                              updateSelected { l -> l.copy(keyframes = l.keyframes.map { if (it.id == kf.id) it.copy(rot3dY = v) else it }) }
                            }
                            StudioSliderRow("KF Opacity", kf.opacity, 0f, 1f) { v ->
                              updateSelected { l -> l.copy(keyframes = l.keyframes.map { if (it.id == kf.id) it.copy(opacity = v) else it }) }
                            }
                            StudioSliderRow("KF Blur", kf.blurRadius, 0f, 16f) { v ->
                              updateSelected { l -> l.copy(keyframes = l.keyframes.map { if (it.id == kf.id) it.copy(blurRadius = v) else it }) }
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
            previewAndTimeline(Modifier.weight(1.2f).fillMaxHeight())
            inspectorPane(Modifier.width(340.dp).fillMaxHeight())
          }
        } else {
          Column(Modifier.fillMaxSize()) {
            previewAndTimeline(Modifier.weight(0.95f).fillMaxWidth())
            inspectorPane(Modifier.weight(1.05f).fillMaxWidth())
          }
        }
      }
    }
  }
}

@Composable
internal fun StudioSliderRow(
  label: String,
  value: Float,
  min: Float,
  max: Float,
  unit: String = "",
  decimals: Int = 2,
  defaultValue: Float? = null,
  testTagPrefix: String? = null,
  onValueChange: (Float) -> Unit
) {
  PrecisionSliderField(
    label = label,
    value = value,
    range = min..max,
    onValueChange = onValueChange,
    unit = unit,
    decimals = decimals,
    defaultValue = defaultValue,
    testTagPrefix = testTagPrefix
  )
}

@Composable
internal fun ColorSwatchStrip(
  colorsArgb: List<Int>,
  selectedArgb: Int,
  onSelect: (Int) -> Unit
) {
  val palette = LocalStudioPalette.current
  Row(
    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
    horizontalArrangement = Arrangement.spacedBy(8.dp)
  ) {
    colorsArgb.forEach { argb ->
      val isSel = argb == selectedArgb
      Box(
        modifier = Modifier
          .size(28.dp)
          .clip(CircleShape)
          .background(Color(argb))
          .border(if (isSel) 2.5.dp else 1.dp, if (isSel) palette.accent else palette.border, CircleShape)
          .clickable { onSelect(argb) }
      )
    }
  }
}
