package com.example.ui.screens

import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.engine.VfxRenderEngine
import com.example.grading.ColorGradingEngine
import com.example.grading.ColorGradingSettings
import com.example.ui.components.PrecisionSliderField
import com.example.ui.components.StudioCancelButton
import com.example.ui.theme.*
import com.example.viewmodel.StudioViewModel
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

@Composable
fun ColorGradingScreen(
  viewModel: StudioViewModel,
  onBack: () -> Unit,
  onOpenVideoEditor: () -> Unit = {},
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  val palette = LocalStudioPalette.current
  val worldSettings by viewModel.worldSettings.collectAsStateWithLifecycle()
  val objects by viewModel.objects.collectAsStateWithLifecycle()
  val viewportRevision by viewModel.viewportRevision.collectAsStateWithLifecycle()
  val grading = worldSettings.colorGrading

  var customPresets by remember { mutableStateOf(ColorGradingEngine.loadCustomPresets(context)) }
  var showSavePresetDialog by remember { mutableStateOf(false) }
  var presetNameInput by remember { mutableStateOf("My Grade Look") }
  var statusToast by remember { mutableStateOf<String?>(null) }

  fun updateGrade(next: ColorGradingSettings) {
    viewModel.updateColorGrading(next.copy(enabled = true))
  }

  val lutPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument()
  ) { uri ->
    if (uri != null) {
      val name = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
          if (c.moveToFirst()) c.getString(0) else null
        }
      }.getOrNull() ?: "Custom.cube"
      val text = runCatching {
        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
      }.getOrNull()
      val parsed = if (text != null) ColorGradingEngine.parseCubeLut(text, name) else null
      if (parsed != null) {
        updateGrade(grading.copy(lutName = parsed.title, activeLut = parsed))
        statusToast = "Loaded ${parsed.size}³ 3D LUT: ${parsed.title}"
      } else {
        statusToast = "Could not parse .cube 3D LUT file"
      }
    }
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
      @OptIn(ExperimentalLayoutApi::class)
      FlowRow(
        modifier = Modifier
          .fillMaxWidth()
          .background(palette.header)
          .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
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
              .testTag("btn_grading_back")
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = palette.textPrimary)
            }
          }
          Icon(Icons.Default.ColorLens, null, tint = palette.accent, modifier = Modifier.size(20.dp))
          Text("Color Grading", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }

        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          Switch(
            checked = grading.enabled,
            onCheckedChange = { viewModel.updateColorGrading(grading.copy(enabled = it)) },
            colors = SwitchDefaults.colors(checkedThumbColor = palette.textOnAccent, checkedTrackColor = palette.accent),
            modifier = Modifier.testTag("switch_grading_enabled")
          )
          OutlinedButton(
            onClick = { lutPickerLauncher.launch(arrayOf("*/*")) },
            border = BorderStroke(1.dp, palette.secondaryAccent),
            colors = ButtonDefaults.outlinedButtonColors(containerColor = palette.cardBg),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
            modifier = Modifier.height(34.dp).testTag("btn_import_cube_lut")
          ) { Text("+ .cube LUT", color = palette.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }

          OutlinedButton(
            onClick = { showSavePresetDialog = true },
            border = BorderStroke(1.dp, palette.borderBright),
            colors = ButtonDefaults.outlinedButtonColors(containerColor = palette.cardBg),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
            modifier = Modifier.height(34.dp).testTag("btn_save_grading_preset")
          ) { Text("Save Preset", color = palette.textPrimary, fontSize = 11.sp) }

          OutlinedButton(
            onClick = {
              viewModel.updateColorGrading(ColorGradingSettings(enabled = true))
              statusToast = "Reset color grading to Natural"
            },
            border = BorderStroke(1.dp, palette.danger.copy(alpha = 0.7f)),
            colors = ButtonDefaults.outlinedButtonColors(containerColor = palette.cardBg),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
            modifier = Modifier.height(34.dp).testTag("btn_grading_reset")
          ) { Text("Reset", color = palette.danger, fontSize = 11.sp) }

          Button(
            onClick = onOpenVideoEditor,
            colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
            modifier = Modifier.height(34.dp).testTag("btn_grading_apply_video")
          ) { Text("Apply -> Video", color = palette.textOnAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold) }

          StudioCancelButton(
            label = "Exit",
            onClick = onBack,
            testTag = "btn_exit_grading"
          )
        }
      }

      statusToast?.let { msg ->
        Surface(color = palette.cardBg, modifier = Modifier.fillMaxWidth()) {
          Text(msg, color = palette.secondaryAccent, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
        }
      }

      BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
        val isWide = maxWidth >= 720.dp

        val previewPane: @Composable (Modifier) -> Unit = { paneMod ->
          Column(modifier = paneMod.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val previewBmp = remember(objects, worldSettings, viewportRevision, grading) {
              VfxRenderEngine.renderSceneToBitmap(
                objects = objects,
                camera = viewModel.getRenderCameraSnapshot(false),
                worldSettings = worldSettings,
                requestedWidth = 512,
                requestedHeight = 288
              )
            }

            Box(
              modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(10.dp))
                .background(Color.Black)
                .border(1.dp, palette.border, RoundedCornerShape(10.dp)),
              contentAlignment = Alignment.Center
            ) {
              if (previewBmp != null) {
                Image(
                  bitmap = previewBmp.asImageBitmap(),
                  contentDescription = "Color Graded Preview",
                  contentScale = ContentScale.Fit,
                  modifier = Modifier.fillMaxSize()
                )
              }
              if (grading.enabled && grading.compareSplitRatio in 0.02f..0.98f) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                  val x = size.width * grading.compareSplitRatio
                  drawLine(Color.White, Offset(x, 0f), Offset(x, size.height), strokeWidth = 3f)
                }
                Surface(
                  color = Color.Black.copy(alpha = 0.75f),
                  shape = RoundedCornerShape(4.dp),
                  modifier = Modifier.align(Alignment.TopStart).padding(8.dp)
                ) {
                  Text("AFTER (${grading.presetName})", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                }
                Surface(
                  color = Color.Black.copy(alpha = 0.75f),
                  shape = RoundedCornerShape(4.dp),
                  modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)
                ) {
                  Text("BEFORE (RAW)", color = Color.LightGray, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                }
              }
            }

            Card(
              colors = CardDefaults.cardColors(containerColor = palette.panelSurface),
              border = BorderStroke(1.dp, palette.border),
              shape = RoundedCornerShape(8.dp)
            ) {
              Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                PrecisionSliderField(
                  label = "Before / After Split Wipe",
                  value = grading.compareSplitRatio,
                  range = 0f..1f,
                  onValueChange = { v -> viewModel.updateColorGrading(grading.copy(compareSplitRatio = v)) },
                  decimals = 2,
                  defaultValue = 1f,
                  testTagPrefix = "grading_split"
                )
                Text("Built-in & Saved Presets", color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Row(
                  modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                  horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                  (ColorGradingEngine.builtinPresets + customPresets).forEach { p ->
                    val sel = grading.presetName == p.presetName
                    FilterChip(
                      selected = sel,
                      onClick = {
                        viewModel.updateColorGrading(
                          p.copy(
                            enabled = true,
                            compareSplitRatio = grading.compareSplitRatio,
                            activeLut = p.activeLut ?: grading.activeLut,
                            lutName = if (p.activeLut != null) p.lutName else grading.lutName
                          )
                        )
                      },
                      colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = palette.accent,
                        selectedLabelColor = palette.textOnAccent,
                        containerColor = palette.cardBg,
                        labelColor = palette.textPrimary
                      ),
                      label = { Text(p.presetName, fontSize = 10.sp) }
                    )
                  }
                }
              }
            }
          }
        }

        val controlsPane: @Composable (Modifier) -> Unit = { ctrlMod ->
          Card(
            modifier = ctrlMod,
            colors = CardDefaults.cardColors(containerColor = palette.panelSurface),
            border = BorderStroke(1.dp, palette.border),
            shape = RoundedCornerShape(0.dp)
          ) {
            Column(
              modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
              Text("3-Way Color Wheels", color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                RgbColorWheel(
                  label = "Lift (Shadows)",
                  deltaR = grading.liftR * 2f,
                  deltaB = grading.liftB * 2f,
                  onOffsetChange = { rx, by ->
                    updateGrade(grading.copy(liftR = rx * 0.45f, liftG = -(rx + by) * 0.15f, liftB = by * 0.45f))
                  }
                )
                RgbColorWheel(
                  label = "Gamma (Mids)",
                  deltaR = grading.gammaWheelR * 2f,
                  deltaB = grading.gammaWheelB * 2f,
                  onOffsetChange = { rx, by ->
                    updateGrade(grading.copy(gammaWheelR = rx * 0.45f, gammaWheelG = -(rx + by) * 0.15f, gammaWheelB = by * 0.45f))
                  }
                )
                RgbColorWheel(
                  label = "Gain (High)",
                  deltaR = (grading.gainR - 1f) * 2f,
                  deltaB = (grading.gainB - 1f) * 2f,
                  onOffsetChange = { rx, by ->
                    updateGrade(grading.copy(gainR = 1f + rx * 0.4f, gainG = 1f - (rx + by) * 0.12f, gainB = 1f + by * 0.4f))
                  }
                )
              }

              if (grading.activeLut != null) {
                Surface(color = palette.cardBg, shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, palette.secondaryAccent)) {
                  Column(modifier = Modifier.padding(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                      Text("LUT: ${grading.lutName} (${grading.activeLut.size}³)", color = palette.secondaryAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                      TextButton(onClick = { updateGrade(grading.copy(activeLut = null, lutName = "None")) }) {
                        Text("Clear", color = palette.danger, fontSize = 10.sp)
                      }
                    }
                    PrecisionSliderField(
                      label = "LUT Intensity",
                      value = grading.lutIntensity,
                      range = 0f..1f,
                      onValueChange = { v -> updateGrade(grading.copy(lutIntensity = v)) },
                      defaultValue = 0.85f,
                      testTagPrefix = "grading_lut"
                    )
                  }
                }
              }

              HorizontalDivider(color = palette.border)
              Text("Light & Tone", color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
              PrecisionSliderField("Exposure", grading.exposure, -2.0f..2.0f, { v -> updateGrade(grading.copy(exposure = v)) }, unit = "EV", defaultValue = 0f, testTagPrefix = "grading_exposure")
              PrecisionSliderField("Brightness", (grading.brightness * 100f) + 50f, 0f..100f, { v -> updateGrade(grading.copy(brightness = ((v - 50f) / 100f).coerceIn(-0.5f, 0.5f))) }, unit = "%", decimals = 0, defaultValue = 50f, testTagPrefix = "grading_brightness")
              PrecisionSliderField("Contrast", grading.contrast, 0.25f..2.2f, { v -> updateGrade(grading.copy(contrast = v)) }, defaultValue = 1f, testTagPrefix = "grading_contrast")
              PrecisionSliderField("Highlights", grading.highlights, -1f..1f, { v -> updateGrade(grading.copy(highlights = v)) }, defaultValue = 0f, testTagPrefix = "grading_highlights")
              PrecisionSliderField("Shadows", grading.shadows, -1f..1f, { v -> updateGrade(grading.copy(shadows = v)) }, defaultValue = 0f, testTagPrefix = "grading_shadows")
              PrecisionSliderField("Whites", grading.whites, -1f..1f, { v -> updateGrade(grading.copy(whites = v)) }, defaultValue = 0f, testTagPrefix = "grading_whites")
              PrecisionSliderField("Blacks", grading.blacks, -1f..1f, { v -> updateGrade(grading.copy(blacks = v)) }, defaultValue = 0f, testTagPrefix = "grading_blacks")
              PrecisionSliderField("Gamma", grading.gamma, 0.4f..2.2f, { v -> updateGrade(grading.copy(gamma = v)) }, defaultValue = 1f, testTagPrefix = "grading_gamma")

              HorizontalDivider(color = palette.border)
              Text("Color & Detail", color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
              PrecisionSliderField("Saturation", grading.saturation, 0f..2.2f, { v -> updateGrade(grading.copy(saturation = v)) }, defaultValue = 1f, testTagPrefix = "grading_saturation")
              PrecisionSliderField("Hue Shift", grading.hueDeg, -180f..180f, { v -> updateGrade(grading.copy(hueDeg = v)) }, unit = "°", decimals = 0, defaultValue = 0f, testTagPrefix = "grading_hue")
              PrecisionSliderField("Temperature", grading.temperature, -1f..1f, { v -> updateGrade(grading.copy(temperature = v)) }, defaultValue = 0f, testTagPrefix = "grading_temp")
              PrecisionSliderField("Tint", grading.tint, -1f..1f, { v -> updateGrade(grading.copy(tint = v)) }, defaultValue = 0f, testTagPrefix = "grading_tint")
              PrecisionSliderField("Sharpness", grading.sharpness * 100f, 0f..100f, { v -> updateGrade(grading.copy(sharpness = (v / 100f).coerceIn(0f, 1f))) }, unit = "%", decimals = 0, defaultValue = 0f, testTagPrefix = "grading_sharpness")
              PrecisionSliderField("Soft Blur", grading.blurRadius, 0f..4f, { v -> updateGrade(grading.copy(blurRadius = v)) }, unit = "px", defaultValue = 0f, testTagPrefix = "grading_blur")
              PrecisionSliderField("Red Channel", grading.redChannel, 0.2f..2.0f, { v -> updateGrade(grading.copy(redChannel = v)) }, defaultValue = 1f, testTagPrefix = "grading_red")
              PrecisionSliderField("Green Channel", grading.greenChannel, 0.2f..2.0f, { v -> updateGrade(grading.copy(greenChannel = v)) }, defaultValue = 1f, testTagPrefix = "grading_green")
              PrecisionSliderField("Blue Channel", grading.blueChannel, 0.2f..2.0f, { v -> updateGrade(grading.copy(blueChannel = v)) }, defaultValue = 1f, testTagPrefix = "grading_blue")
            }
          }
        }

        if (isWide) {
          Row(Modifier.fillMaxSize()) {
            previewPane(Modifier.weight(1.1f).fillMaxHeight())
            controlsPane(Modifier.width(360.dp).fillMaxHeight())
          }
        } else {
          Column(Modifier.fillMaxSize()) {
            previewPane(Modifier.weight(0.85f).fillMaxWidth())
            controlsPane(Modifier.weight(1.15f).fillMaxWidth())
          }
        }
      }
    }
  }

  if (showSavePresetDialog) {
    AlertDialog(
      onDismissRequest = { showSavePresetDialog = false },
      containerColor = palette.panelSurface,
      title = { Text("Save Color Grading Preset", color = palette.textPrimary, fontWeight = FontWeight.Bold) },
      text = {
        OutlinedTextField(
          value = presetNameInput,
          onValueChange = { presetNameInput = it },
          label = { Text("Preset Name") },
          singleLine = true,
          colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = palette.accent,
            unfocusedBorderColor = palette.border,
            focusedTextColor = palette.textPrimary,
            unfocusedTextColor = palette.textPrimary
          ),
          modifier = Modifier.fillMaxWidth()
        )
      },
      confirmButton = {
        Button(
          onClick = {
            val clean = presetNameInput.trim().ifBlank { "Custom Look" }
            val nextItem = grading.copy(enabled = true, presetName = clean)
            val updated = customPresets.filterNot { it.presetName == clean } + nextItem
            customPresets = updated
            ColorGradingEngine.saveCustomPresets(context, updated)
            viewModel.updateColorGrading(nextItem)
            showSavePresetDialog = false
            statusToast = "Saved preset: $clean"
          },
          colors = ButtonDefaults.buttonColors(containerColor = palette.accent)
        ) { Text("Save", color = palette.textOnAccent) }
      },
      dismissButton = {
        TextButton(onClick = { showSavePresetDialog = false }) { Text("Cancel", color = palette.textSecondary) }
      }
    )
  }
}

@Composable
private fun RgbColorWheel(
  label: String,
  deltaR: Float,
  deltaB: Float,
  onOffsetChange: (Float, Float) -> Unit
) {
  val palette = LocalStudioPalette.current
  Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Box(
      modifier = Modifier
        .size(76.dp)
        .pointerInput(Unit) {
          detectDragGestures { change, _ ->
            change.consume()
            val cx = size.width * 0.5f
            val cy = size.height * 0.5f
            val rMax = (minOf(size.width, size.height) * 0.45f).coerceAtLeast(1f)
            val dx = (change.position.x - cx) / rMax
            val dy = (change.position.y - cy) / rMax
            val mag = hypot(dx, dy)
            val clampedX = if (mag > 1f) dx / mag else dx
            val clampedY = if (mag > 1f) dy / mag else dy
            onOffsetChange(clampedX.coerceIn(-1f, 1f), (-clampedY).coerceIn(-1f, 1f))
          }
        }
    ) {
      Canvas(modifier = Modifier.fillMaxSize()) {
        val radius = size.minDimension * 0.46f
        val center = Offset(size.width * 0.5f, size.height * 0.5f)
        val sweepColors = listOf(
          Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red
        )
        drawCircle(brush = Brush.sweepGradient(sweepColors, center), radius = radius, center = center)
        drawCircle(
          brush = Brush.radialGradient(
            listOf(Color(0xFF282B36), Color.Transparent),
            center = center,
            radius = radius
          ),
          radius = radius,
          center = center
        )
        drawCircle(color = Color.White.copy(alpha = 0.55f), radius = radius, center = center, style = Stroke(2f))
        val dotX = center.x + (deltaR.coerceIn(-1f, 1f) * radius * 0.85f)
        val dotY = center.y - (deltaB.coerceIn(-1f, 1f) * radius * 0.85f)
        drawCircle(color = Color.White, radius = 6f, center = Offset(dotX, dotY))
        drawCircle(color = Color.Black, radius = 6f, center = Offset(dotX, dotY), style = Stroke(2f))
      }
    }
    Text(label, color = palette.textSecondary, fontSize = 10.sp)
  }
}
