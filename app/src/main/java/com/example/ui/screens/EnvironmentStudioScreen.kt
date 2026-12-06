package com.example.ui.screens

import android.graphics.Color as AndroidColor
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.engine.*
import com.example.model3d.HdriPreset
import com.example.model3d.SkyMode
import com.example.model3d.WeatherPreset
import com.example.ui.components.StudioCancelButton
import com.example.ui.theme.*
import com.example.viewmodel.StudioViewModel
import com.example.world.*
import kotlinx.coroutines.launch

private enum class EnvStudioTab(val label: String) {
  SKY_TIME("Sky"),
  ATMOSPHERE("Weather"),
  LIGHTS("Lights"),
  WORLD_BUILDER("World")
}

private enum class EnvPreset(val label: String) {
  DAY("Day"),
  NIGHT("Night"),
  SUNRISE("Sunrise"),
  SUNSET("Sunset"),
  GOLDEN_HOUR("Golden Hour"),
  BLUE_HOUR("Blue Hour"),
  CLOUDY("Cloudy"),
  CLEAR("Clear"),
  STARRY("Starry Sky")
}

@Composable
fun EnvironmentStudioScreen(
  viewModel: StudioViewModel,
  onBack: () -> Unit,
  onReturnTo3dViewport: () -> Unit = onBack,
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val palette = LocalStudioPalette.current
  val worldSettings by viewModel.worldSettings.collectAsStateWithLifecycle()
  val objects by viewModel.objects.collectAsStateWithLifecycle()
  val viewportRevision by viewModel.viewportRevision.collectAsStateWithLifecycle()

  var activeTab by remember { mutableStateOf(EnvStudioTab.SKY_TIME) }
  var selectedPreset by remember { mutableStateOf(EnvPreset.DAY) }
  val sceneLights = remember(objects) { objects.filter { it.type == ObjectType.LIGHT && it.light != null } }
  var selectedLightId by remember { mutableStateOf(sceneLights.firstOrNull()?.id) }
  var worldBuildSpec by remember { mutableStateOf(WorldBuildSpec()) }
  var brushRadius by remember { mutableFloatStateOf(4.5f) }
  var brushStrength by remember { mutableFloatStateOf(0.85f) }
  var statusToast by remember { mutableStateOf<String?>(null) }

  LaunchedEffect(sceneLights) {
    if (selectedLightId == null || sceneLights.none { it.id == selectedLightId }) {
      selectedLightId = sceneLights.firstOrNull()?.id
    }
  }

  val customSkyPicker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia()
  ) { uri ->
    if (uri != null) {
      scope.launch {
        val res = TextureManager.loadCompressedTexture(context, uri, maxDimension = 1024)
        res.onSuccess { texId ->
          viewModel.updateWorldSettings(
            worldSettings.copy(skyMode = SkyMode.CUSTOM_SKY, customSkyTextureId = texId)
          )
          statusToast = "Loaded custom sky / HDRI texture"
        }.onFailure { err ->
          statusToast = "Sky import failed: ${err.message}"
        }
      }
    }
  }

  val customFloorPicker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia()
  ) { uri ->
    if (uri != null) {
      viewModel.applyFloorTextureFromUri(context, uri)
      statusToast = "Applied custom floor grid texture"
    }
  }

  fun applyEnvironmentPreset(preset: EnvPreset) {
    selectedPreset = preset
    val next = when (preset) {
      EnvPreset.DAY -> worldSettings.copy(
        timeOfDayHours = 13.5f, skyMode = SkyMode.DAY_SKY, sunAzimuthDeg = 42f, sunElevationDeg = 55f,
        sunIntensity = 1.25f, sunColor = Color(0xFFFFF6E5), moonVisible = false, moonBrightness = 0.2f,
        cloudDensity = 0.35f, starBrightness = 0f, fogDensityOverride = 0f, worldBrightness = 1.05f,
        ambientIntensity = 0.34f, ambientColor = Color(0xFFDCE8FA), weatherPreset = WeatherPreset.CLEAR,
        hdriPreset = HdriPreset.OVERCAST_OUTDOOR, customSkyGradientEnabled = false
      )
      EnvPreset.NIGHT -> worldSettings.copy(
        timeOfDayHours = 23.0f, skyMode = SkyMode.NIGHT_SKY, sunAzimuthDeg = 210f, sunElevationDeg = -18f,
        sunIntensity = 0.12f, sunColor = Color(0xFF7FA6E8), moonVisible = true, moonBrightness = 0.85f,
        cloudDensity = 0.22f, starBrightness = 1.0f, fogDensityOverride = 0.14f, fogColor = Color(0xFF0E172A),
        worldBrightness = 0.55f, ambientIntensity = 0.14f, ambientColor = Color(0xFF47608E),
        weatherPreset = WeatherPreset.CLEAR, hdriPreset = HdriPreset.NIGHT_NEON,
        customSkyGradientEnabled = true, skyTopColor = Color(0xFF040814), skyHorizonColor = Color(0xFF152544)
      )
      EnvPreset.SUNRISE -> worldSettings.copy(
        timeOfDayHours = 6.2f, skyMode = SkyMode.AUTO_TIME, sunAzimuthDeg = 85f, sunElevationDeg = 12f,
        sunIntensity = 1.1f, sunColor = Color(0xFFFFB074), moonVisible = false,
        cloudDensity = 0.45f, starBrightness = 0.1f, fogDensityOverride = 0.16f, fogColor = Color(0xFFE09F7D),
        worldBrightness = 0.95f, ambientIntensity = 0.28f, ambientColor = Color(0xFFF6C6A8),
        weatherPreset = WeatherPreset.CLEAR, hdriPreset = HdriPreset.SUNSET_GOLDEN,
        customSkyGradientEnabled = true, skyTopColor = Color(0xFF2E4D8A), skyHorizonColor = Color(0xFFF69E6C)
      )
      EnvPreset.SUNSET -> worldSettings.copy(
        timeOfDayHours = 18.4f, skyMode = SkyMode.AUTO_TIME, sunAzimuthDeg = 275f, sunElevationDeg = 10f,
        sunIntensity = 1.15f, sunColor = Color(0xFFFF884D), moonVisible = true, moonBrightness = 0.4f,
        cloudDensity = 0.48f, starBrightness = 0.2f, fogDensityOverride = 0.18f, fogColor = Color(0xFFCC725E),
        worldBrightness = 0.92f, ambientIntensity = 0.25f, ambientColor = Color(0xFFE8A496),
        weatherPreset = WeatherPreset.CLEAR, hdriPreset = HdriPreset.SUNSET_GOLDEN,
        customSkyGradientEnabled = true, skyTopColor = Color(0xFF281E4D), skyHorizonColor = Color(0xFFE86A42)
      )
      EnvPreset.GOLDEN_HOUR -> worldSettings.copy(
        timeOfDayHours = 17.5f, skyMode = SkyMode.AUTO_TIME, sunAzimuthDeg = 250f, sunElevationDeg = 18f,
        sunIntensity = 1.35f, sunColor = Color(0xFFFFC96E), moonVisible = false,
        cloudDensity = 0.30f, fogDensityOverride = 0.10f, fogColor = Color(0xFFE9BA80),
        worldBrightness = 1.12f, ambientIntensity = 0.32f, ambientColor = Color(0xFFFFDC9E),
        hdriPreset = HdriPreset.SUNSET_GOLDEN, customSkyGradientEnabled = true,
        skyTopColor = Color(0xFF2D5991), skyHorizonColor = Color(0xFFF7BD6A)
      )
      EnvPreset.BLUE_HOUR -> worldSettings.copy(
        timeOfDayHours = 19.6f, skyMode = SkyMode.AUTO_TIME, sunAzimuthDeg = 290f, sunElevationDeg = 2f,
        sunIntensity = 0.55f, sunColor = Color(0xFF7CA7E8), moonVisible = true, moonBrightness = 0.7f,
        cloudDensity = 0.28f, starBrightness = 0.55f, fogDensityOverride = 0.16f, fogColor = Color(0xFF314975),
        worldBrightness = 0.78f, ambientIntensity = 0.24f, ambientColor = Color(0xFF6B8ECC),
        customSkyGradientEnabled = true, skyTopColor = Color(0xFF102042), skyHorizonColor = Color(0xFF4772B0)
      )
      EnvPreset.CLOUDY -> worldSettings.copy(
        timeOfDayHours = 14.0f, skyMode = SkyMode.DAY_SKY, sunElevationDeg = 42f,
        sunIntensity = 0.78f, sunColor = Color(0xFFE2E8F0), cloudDensity = 0.92f,
        fogDensityOverride = 0.28f, fogColor = Color(0xFF8C9AAD), worldBrightness = 0.88f,
        ambientIntensity = 0.42f, ambientColor = Color(0xFFCBD5E1),
        weatherPreset = WeatherPreset.CLOUDY, hdriPreset = HdriPreset.OVERCAST_OUTDOOR,
        customSkyGradientEnabled = true, skyTopColor = Color(0xFF56667A), skyHorizonColor = Color(0xFF9BAAB8)
      )
      EnvPreset.CLEAR -> worldSettings.copy(
        timeOfDayHours = 12.0f, skyMode = SkyMode.DAY_SKY, sunElevationDeg = 68f,
        sunIntensity = 1.3f, sunColor = Color.White, cloudDensity = 0.08f,
        fogDensityOverride = 0f, worldBrightness = 1.08f, ambientIntensity = 0.35f,
        weatherPreset = WeatherPreset.CLEAR, hdriPreset = HdriPreset.STUDIO_NEUTRAL,
        customSkyGradientEnabled = false
      )
      EnvPreset.STARRY -> worldSettings.copy(
        timeOfDayHours = 1.0f, skyMode = SkyMode.NIGHT_SKY, sunElevationDeg = -32f,
        sunIntensity = 0.08f, moonVisible = true, moonBrightness = 0.95f, cloudDensity = 0.05f,
        starBrightness = 1.5f, fogDensityOverride = 0.05f, worldBrightness = 0.62f,
        ambientIntensity = 0.16f, ambientColor = Color(0xFF5272AC), weatherPreset = WeatherPreset.CLEAR,
        customSkyGradientEnabled = true, skyTopColor = Color(0xFF02040D), skyHorizonColor = Color(0xFF0F1D3A)
      )
    }
    viewModel.updateWorldSettings(next)
    statusToast = "Applied ${preset.label} environment"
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
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = palette.cardBg,
          border = BorderStroke(1.dp, palette.border),
          modifier = Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onBack)
            .testTag("btn_env_back")
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = palette.textPrimary)
          }
        }
        Icon(Icons.Default.WbSunny, null, tint = palette.accent, modifier = Modifier.size(20.dp))
        Text(
          "Environment & Lighting",
          color = palette.textPrimary,
          fontSize = 14.sp,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f)
        )

        Button(
          onClick = onReturnTo3dViewport,
          colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
          modifier = Modifier.height(34.dp).testTag("btn_env_apply_3d")
        ) {
          Text("View in 3D", color = palette.textOnAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }

        StudioCancelButton(
          label = "Exit",
          onClick = onBack,
          testTag = "btn_exit_env_studio"
        )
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
            val envBmp = remember(objects, worldSettings, viewportRevision) {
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
              if (envBmp != null) {
                Image(
                  bitmap = envBmp.asImageBitmap(),
                  contentDescription = "Environment 3D Preview",
                  contentScale = ContentScale.Crop,
                  modifier = Modifier.fillMaxSize()
                )
              }
              Surface(
                color = Color.Black.copy(alpha = 0.65f),
                shape = RoundedCornerShape(4.dp),
                modifier = Modifier.align(Alignment.TopStart).padding(8.dp)
              ) {
                val h = worldSettings.timeOfDayHours.toInt()
                val m = ((worldSettings.timeOfDayHours - h) * 60).toInt()
                Text(
                  "${worldSettings.skyMode.label} • %02d:%02d • ${sceneLights.size} Lights".format(h, m),
                  color = Color.White,
                  fontSize = 10.sp,
                  fontWeight = FontWeight.Bold,
                  modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
              }
            }

            // Environment Presets Bar
            Card(
              colors = CardDefaults.cardColors(containerColor = palette.panelSurface),
              border = BorderStroke(1.dp, palette.border),
              shape = RoundedCornerShape(8.dp)
            ) {
              Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Environment Presets", color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Row(
                  modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                  horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                  EnvPreset.entries.forEach { preset ->
                    FilterChip(
                      selected = selectedPreset == preset,
                      onClick = { applyEnvironmentPreset(preset) },
                      colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = palette.accent,
                        selectedLabelColor = palette.textOnAccent,
                        containerColor = palette.cardBg,
                        labelColor = palette.textPrimary
                      ),
                      label = { Text(preset.label, fontSize = 10.sp) },
                      modifier = Modifier.testTag("env_preset_${preset.name.lowercase()}")
                    )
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
                EnvStudioTab.entries.forEach { tab ->
                  val sel = tab == activeTab
                  Surface(
                    color = if (sel) palette.accent else palette.cardBg,
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, if (sel) palette.accentLight else palette.border),
                    modifier = Modifier.weight(1f).clickable { activeTab = tab }.testTag("env_tab_${tab.name.lowercase()}")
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
                  EnvStudioTab.SKY_TIME -> {
                    Text("Sky Mode", color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                      SkyMode.entries.forEach { sm ->
                        FilterChip(
                          selected = worldSettings.skyMode == sm,
                          onClick = { viewModel.updateWorldSettings(worldSettings.copy(skyMode = sm)) },
                          colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = palette.accent,
                            selectedLabelColor = palette.textOnAccent,
                            containerColor = palette.cardBg,
                            labelColor = palette.textPrimary
                          ),
                          label = { Text(sm.label, fontSize = 10.sp) }
                        )
                      }
                    }

                    StudioSliderRow("Time of Day (Hours)", worldSettings.timeOfDayHours, 0f, 24f) { v ->
                      viewModel.updateWorldSettings(worldSettings.copy(timeOfDayHours = v, skyMode = SkyMode.AUTO_TIME))
                    }
                    StudioSliderRow("Sun Azimuth (deg)", worldSettings.sunAzimuthDeg, 0f, 360f) { v ->
                      viewModel.updateWorldSettings(worldSettings.copy(sunAzimuthDeg = v))
                    }
                    StudioSliderRow("Sun Elevation (deg)", worldSettings.sunElevationDeg, -45f, 89f) { v ->
                      viewModel.updateWorldSettings(worldSettings.copy(sunElevationDeg = v))
                    }
                    StudioSliderRow("Sun Light Intensity", worldSettings.sunIntensity, 0f, 3.0f) { v ->
                      viewModel.updateWorldSettings(worldSettings.copy(sunIntensity = v))
                    }
                    Text("Sun Color", color = palette.textSecondary, fontSize = 11.sp)
                    ColorSwatchStrip(
                      colorsArgb = listOf(0xFFFFFFFF.toInt(), 0xFFFFF4DE.toInt(), 0xFFFFB074.toInt(), 0xFFFF7A45.toInt(), 0xFF93C5FD.toInt()),
                      selectedArgb = worldSettings.sunColor.toArgb()
                    ) { argb -> viewModel.updateWorldSettings(worldSettings.copy(sunColor = Color(argb))) }

                    HorizontalDivider(color = palette.border)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                      Text("Moon Disc & Night Glow", color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                      Switch(
                        checked = worldSettings.moonVisible,
                        onCheckedChange = { viewModel.updateWorldSettings(worldSettings.copy(moonVisible = it)) },
                        colors = SwitchDefaults.colors(checkedThumbColor = palette.textOnAccent, checkedTrackColor = palette.accent)
                      )
                    }
                    StudioSliderRow("Moon Brightness", worldSettings.moonBrightness, 0f, 2f) { v ->
                      viewModel.updateWorldSettings(worldSettings.copy(moonBrightness = v))
                    }
                    StudioSliderRow("Moon Phase", worldSettings.moonPhase, 0f, 1f) { v ->
                      viewModel.updateWorldSettings(worldSettings.copy(moonPhase = v))
                    }
                    StudioSliderRow("Starfield Brightness", worldSettings.starBrightness, 0f, 2f) { v ->
                      viewModel.updateWorldSettings(worldSettings.copy(starBrightness = v))
                    }

                    HorizontalDivider(color = palette.border)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                      Text("Custom Sky Gradient Colors", color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                      Switch(
                        checked = worldSettings.customSkyGradientEnabled,
                        onCheckedChange = { viewModel.updateWorldSettings(worldSettings.copy(customSkyGradientEnabled = it)) },
                        colors = SwitchDefaults.colors(checkedThumbColor = palette.textOnAccent, checkedTrackColor = palette.accent)
                      )
                    }
                    Text("Sky Top Color", color = palette.textSecondary, fontSize = 11.sp)
                    ColorSwatchStrip(
                      colorsArgb = listOf(0xFF1A529E.toInt(), 0xFF040814.toInt(), 0xFF281E4D.toInt(), 0xFF1E3A8A.toInt(), 0xFF56667A.toInt()),
                      selectedArgb = worldSettings.skyTopColor.toArgb()
                    ) { argb -> viewModel.updateWorldSettings(worldSettings.copy(customSkyGradientEnabled = true, skyTopColor = Color(argb))) }

                    Text("Sky Horizon Color", color = palette.textSecondary, fontSize = 11.sp)
                    ColorSwatchStrip(
                      colorsArgb = listOf(0xFF8CC5EE.toInt(), 0xFF152544.toInt(), 0xFFE86A42.toInt(), 0xFFF7BD6A.toInt(), 0xFF9BAAB8.toInt()),
                      selectedArgb = worldSettings.skyHorizonColor.toArgb()
                    ) { argb -> viewModel.updateWorldSettings(worldSettings.copy(customSkyGradientEnabled = true, skyHorizonColor = Color(argb))) }
                  }

                  EnvStudioTab.ATMOSPHERE -> {
                    StudioSliderRow("World Exposure / Brightness", worldSettings.worldBrightness, 0.2f, 2.2f) { v ->
                      viewModel.updateWorldSettings(worldSettings.copy(worldBrightness = v))
                    }
                    StudioSliderRow("Ambient Light Intensity", worldSettings.ambientIntensity, 0f, 1.2f) { v ->
                      viewModel.updateWorldSettings(worldSettings.copy(ambientIntensity = v))
                    }
                    Text("Ambient Light Color", color = palette.textSecondary, fontSize = 11.sp)
                    ColorSwatchStrip(
                      colorsArgb = listOf(0xFFDCE8FA.toInt(), 0xFF47608E.toInt(), 0xFFF6C6A8.toInt(), 0xFFFFFFFF.toInt(), 0xFF94A3B8.toInt()),
                      selectedArgb = worldSettings.ambientColor.toArgb()
                    ) { argb -> viewModel.updateWorldSettings(worldSettings.copy(ambientColor = Color(argb))) }

                    HorizontalDivider(color = palette.border)
                    StudioSliderRow("Cloud Density", worldSettings.cloudDensity, 0f, 1f) { v ->
                      viewModel.updateWorldSettings(worldSettings.copy(cloudDensity = v))
                    }
                    StudioSliderRow("Cloud Wind Speed", worldSettings.cloudSpeed, 0f, 2f) { v ->
                      viewModel.updateWorldSettings(worldSettings.copy(cloudSpeed = v))
                    }
                    StudioSliderRow("Atmospheric Haze Strength", worldSettings.atmosphereStrength, 0f, 2f) { v ->
                      viewModel.updateWorldSettings(worldSettings.copy(atmosphereStrength = v))
                    }
                    StudioSliderRow("Fog Density", worldSettings.fogDensityOverride, 0f, 1f) { v ->
                      viewModel.updateWorldSettings(worldSettings.copy(fogDensityOverride = v))
                    }
                    Text("Fog Tint Color", color = palette.textSecondary, fontSize = 11.sp)
                    ColorSwatchStrip(
                      colorsArgb = listOf(0xFF90A4AE.toInt(), 0xFF0E172A.toInt(), 0xFFE09F7D.toInt(), 0xFFCBD5E1.toInt(), 0xFF314975.toInt()),
                      selectedArgb = worldSettings.fogColor.toArgb()
                    ) { argb -> viewModel.updateWorldSettings(worldSettings.copy(fogColor = Color(argb))) }

                    HorizontalDivider(color = palette.border)
                    Text("Weather & Precipitation", color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                      WeatherPreset.entries.forEach { wp ->
                        FilterChip(
                          selected = worldSettings.weatherPreset == wp,
                          onClick = { viewModel.updateWorldSettings(worldSettings.copy(weatherPreset = wp)) },
                          colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = palette.accent,
                            selectedLabelColor = palette.textOnAccent,
                            containerColor = palette.cardBg,
                            labelColor = palette.textPrimary
                          ),
                          label = { Text(wp.label, fontSize = 10.sp) }
                        )
                      }
                    }

                    Text("HDRI Studio Lighting", color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                      HdriPreset.entries.forEach { hp ->
                        FilterChip(
                          selected = worldSettings.hdriPreset == hp,
                          onClick = { viewModel.updateWorldSettings(worldSettings.copy(hdriPreset = hp)) },
                          colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = palette.accent,
                            selectedLabelColor = palette.textOnAccent,
                            containerColor = palette.cardBg,
                            labelColor = palette.textPrimary
                          ),
                          label = { Text(hp.label, fontSize = 10.sp) }
                        )
                      }
                    }

                    OutlinedButton(
                      onClick = {
                        customSkyPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                      },
                      border = BorderStroke(1.dp, palette.secondaryAccent),
                      colors = ButtonDefaults.outlinedButtonColors(containerColor = palette.cardBg),
                      modifier = Modifier.fillMaxWidth().testTag("btn_import_custom_hdri")
                    ) {
                      Icon(Icons.Default.Image, null, tint = palette.secondaryAccent, modifier = Modifier.size(16.dp))
                      Spacer(Modifier.width(6.dp))
                      Text("Import Custom Sky / HDRI Image", color = palette.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                  }

                  EnvStudioTab.LIGHTS -> {
                    Text("Professional Studio Lighting Presets", color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                      StudioLightingPreset.entries.forEach { preset ->
                        FilterChip(
                          selected = false,
                          onClick = { viewModel.applyStudioLightingPreset(preset) },
                          colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = palette.accent,
                            selectedLabelColor = palette.textOnAccent,
                            containerColor = palette.cardBg,
                            labelColor = palette.textPrimary
                          ),
                          label = { Text(preset.label, fontSize = 10.sp) },
                          modifier = Modifier.testTag("studio_preset_${preset.name.lowercase()}")
                        )
                      }
                    }

                    HorizontalDivider(color = palette.border)

                    Text("Add Light Type", color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                      LightType.entries.forEach { lt ->
                        Button(
                          onClick = { viewModel.addSceneLight(lt) },
                          colors = ButtonDefaults.buttonColors(containerColor = palette.cardBg),
                          border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.7f)),
                          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                          modifier = Modifier.height(34.dp).testTag("btn_add_light_${lt.name.lowercase()}")
                        ) {
                          Icon(Icons.Default.Lightbulb, null, tint = palette.accent, modifier = Modifier.size(14.dp))
                          Spacer(Modifier.width(4.dp))
                          Text("+ ${lt.name}", color = palette.textPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                      }
                    }

                    Text("Scene Lights (${sceneLights.size})", color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    sceneLights.forEach { lightObj ->
                      val isSel = lightObj.id == selectedLightId
                      Surface(
                        color = if (isSel) palette.accent.copy(alpha = 0.18f) else palette.cardBg,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, if (isSel) palette.accent else palette.border),
                        modifier = Modifier.fillMaxWidth().clickable { selectedLightId = lightObj.id }
                      ) {
                        Row(
                          modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                          verticalAlignment = Alignment.CenterVertically,
                          horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                          Column(modifier = Modifier.weight(1f)) {
                            Text(lightObj.name, color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text(
                              "${lightObj.light?.type?.name} • Int: ${"%.2f".format(lightObj.light?.intensity ?: 1f)}",
                              color = palette.textSecondary,
                              fontSize = 10.sp
                            )
                          }
                          Row {
                            IconButton(
                              onClick = { viewModel.toggleSceneLightVisibility(lightObj.id) },
                              modifier = Modifier.size(32.dp)
                            ) {
                              Icon(
                                if (lightObj.isVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                contentDescription = "Toggle Light",
                                tint = if (lightObj.isVisible) palette.secondaryAccent else palette.textSecondary,
                                modifier = Modifier.size(16.dp)
                              )
                            }
                            IconButton(
                              onClick = { viewModel.deleteObject(lightObj) },
                              modifier = Modifier.size(32.dp)
                            ) {
                              Icon(Icons.Default.Delete, "Delete Light", tint = palette.danger, modifier = Modifier.size(16.dp))
                            }
                          }
                        }
                      }
                    }

                    val activeLightObj = sceneLights.firstOrNull { it.id == selectedLightId }
                    val activeLight = activeLightObj?.light
                    if (activeLightObj != null && activeLight != null) {
                      HorizontalDivider(color = palette.border)
                      Text("Editing: ${activeLightObj.name}", color = palette.accentLight, fontSize = 12.sp, fontWeight = FontWeight.Bold)

                      Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        LightType.entries.forEach { lt ->
                          FilterChip(
                            selected = activeLight.type == lt,
                            onClick = {
                              viewModel.updateSceneLight(activeLightObj.id) { o, l ->
                                o.copy(light = l.copy(type = lt))
                              }
                            },
                            colors = FilterChipDefaults.filterChipColors(
                              selectedContainerColor = palette.accent,
                              selectedLabelColor = palette.textOnAccent,
                              containerColor = palette.cardBg,
                              labelColor = palette.textPrimary
                            ),
                            label = { Text(lt.name, fontSize = 9.sp) }
                          )
                        }
                      }

                      Text("Light Color", color = palette.textSecondary, fontSize = 11.sp)
                      ColorSwatchStrip(
                        colorsArgb = listOf(
                          AndroidColor.WHITE, 0xFFFFF3DC.toInt(), 0xFFFFB074.toInt(),
                          0xFF38BDF8.toInt(), 0xFFF43F5E.toInt(), 0xFF4ADE80.toInt(), 0xFFA855F7.toInt()
                        ),
                        selectedArgb = activeLight.color.toArgb()
                      ) { argb ->
                        viewModel.updateSceneLight(activeLightObj.id) { o, l ->
                          o.copy(light = l.copy(color = Color(argb)))
                        }
                      }

                      StudioSliderRow("Intensity", activeLight.intensity, 0f, 5.0f, defaultValue = 1.0f) { v ->
                        viewModel.updateSceneLight(activeLightObj.id) { o, l -> o.copy(light = l.copy(intensity = v)) }
                      }
                      StudioSliderRow("Range", activeLight.range, 2f, 80f, unit = "m", defaultValue = 25f) { v ->
                        viewModel.updateSceneLight(activeLightObj.id) { o, l -> o.copy(light = l.copy(range = v)) }
                      }
                      if (activeLight.type == LightType.SPOT) {
                        StudioSliderRow("Spot Cone Angle", activeLight.spotAngle, 10f, 120f, unit = "°", decimals = 0, defaultValue = 45f) { v ->
                          viewModel.updateSceneLight(activeLightObj.id) { o, l -> o.copy(light = l.copy(spotAngle = v)) }
                        }
                      }
                      if (activeLight.type == LightType.AREA) {
                        StudioSliderRow("Area Size", activeLight.areaSize, 0.5f, 12f, unit = "m", defaultValue = 2f) { v ->
                          viewModel.updateSceneLight(activeLightObj.id) { o, l -> o.copy(light = l.copy(areaSize = v)) }
                        }
                      }
                      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Cast Shadows", color = palette.textPrimary, fontSize = 11.sp)
                        Switch(
                          checked = activeLight.castShadows,
                          onCheckedChange = { cs ->
                            viewModel.updateSceneLight(activeLightObj.id) { o, l -> o.copy(light = l.copy(castShadows = cs)) }
                          },
                          colors = SwitchDefaults.colors(checkedThumbColor = palette.textOnAccent, checkedTrackColor = palette.accent)
                        )
                      }
                      StudioSliderRow("Shadow Softness", activeLight.shadowSoftness, 0f, 1f, defaultValue = 0.5f) { v ->
                        viewModel.updateSceneLight(activeLightObj.id) { o, l -> o.copy(light = l.copy(shadowSoftness = v)) }
                      }
                      StudioSliderRow("Position X", activeLightObj.transform.position.x, -15f, 15f, defaultValue = 0f) { v ->
                        viewModel.updateSceneLight(activeLightObj.id) { o, _ ->
                          o.copy(transform = o.transform.clone().apply { position = position.copy(x = v) })
                        }
                      }
                      StudioSliderRow("Position Y", activeLightObj.transform.position.y, -5f, 20f, defaultValue = 5f) { v ->
                        viewModel.updateSceneLight(activeLightObj.id) { o, _ ->
                          o.copy(transform = o.transform.clone().apply { position = position.copy(y = v) })
                        }
                      }
                      StudioSliderRow("Position Z", activeLightObj.transform.position.z, -15f, 15f, defaultValue = 0f) { v ->
                        viewModel.updateSceneLight(activeLightObj.id) { o, _ ->
                          o.copy(transform = o.transform.clone().apply { position = position.copy(z = v) })
                        }
                      }
                    }
                  }

                  EnvStudioTab.WORLD_BUILDER -> {
                    Text("Terrain Biome & Relief", color = palette.accentLight, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                      TerrainBiomePreset.entries.forEach { biome ->
                        FilterChip(
                          selected = worldBuildSpec.biome == biome,
                          onClick = { worldBuildSpec = worldBuildSpec.copy(biome = biome, amplitude = biome.amplitude) },
                          colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = palette.accent,
                            selectedLabelColor = palette.textOnAccent,
                            containerColor = palette.cardBg,
                            labelColor = palette.textPrimary
                          ),
                          label = { Text(biome.label, fontSize = 10.sp) },
                          modifier = Modifier.testTag("chip_biome_${biome.name.lowercase()}")
                        )
                      }
                    }

                    StudioSliderRow("World Map Size", worldBuildSpec.terrainSize, 12f, 44f, unit = "m", decimals = 0) { v ->
                      worldBuildSpec = worldBuildSpec.copy(terrainSize = v)
                    }
                    StudioSliderRow("Elevation Amplitude", worldBuildSpec.amplitude, 0.2f, 5.5f) { v ->
                      worldBuildSpec = worldBuildSpec.copy(amplitude = v)
                    }
                    StudioSliderRow("Water Level Y", worldBuildSpec.waterLevelY, -2.5f, 2.0f) { v ->
                      worldBuildSpec = worldBuildSpec.copy(waterLevelY = v)
                    }

                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                      Text("Include Water Body", color = palette.textPrimary, fontSize = 11.sp)
                      Switch(
                        checked = worldBuildSpec.includeWater,
                        onCheckedChange = { worldBuildSpec = worldBuildSpec.copy(includeWater = it) },
                        colors = SwitchDefaults.colors(checkedThumbColor = palette.textOnAccent, checkedTrackColor = palette.accent)
                      )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                      Text("Include Procedural Road", color = palette.textPrimary, fontSize = 11.sp)
                      Switch(
                        checked = worldBuildSpec.includeRoad,
                        onCheckedChange = { worldBuildSpec = worldBuildSpec.copy(includeRoad = it) },
                        colors = SwitchDefaults.colors(checkedThumbColor = palette.textOnAccent, checkedTrackColor = palette.accent)
                      )
                    }

                    if (worldBuildSpec.includeRoad) {
                      Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        RoadStyle.entries.forEach { rs ->
                          FilterChip(
                            selected = worldBuildSpec.roadStyle == rs,
                            onClick = { worldBuildSpec = worldBuildSpec.copy(roadStyle = rs) },
                            colors = FilterChipDefaults.filterChipColors(
                              selectedContainerColor = palette.accent,
                              selectedLabelColor = palette.textOnAccent,
                              containerColor = palette.cardBg,
                              labelColor = palette.textPrimary
                            ),
                            label = { Text(rs.label, fontSize = 10.sp) }
                          )
                        }
                      }
                    }

                    Text("City & Architecture Style", color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                      BuildingStyle.entries.forEach { bs ->
                        FilterChip(
                          selected = worldBuildSpec.buildingStyle == bs,
                          onClick = { worldBuildSpec = worldBuildSpec.copy(buildingStyle = bs) },
                          colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = palette.accent,
                            selectedLabelColor = palette.textOnAccent,
                            containerColor = palette.cardBg,
                            labelColor = palette.textPrimary
                          ),
                          label = { Text(bs.label, fontSize = 10.sp) }
                        )
                      }
                    }

                    StudioSliderRow("Buildings (${worldBuildSpec.buildingCount})", worldBuildSpec.buildingCount.toFloat(), 0f, 10f, decimals = 0) { v ->
                      worldBuildSpec = worldBuildSpec.copy(buildingCount = v.toInt())
                    }
                    StudioSliderRow("Trees (${worldBuildSpec.treeCount})", worldBuildSpec.treeCount.toFloat(), 0f, 20f, decimals = 0) { v ->
                      worldBuildSpec = worldBuildSpec.copy(treeCount = v.toInt())
                    }

                    Button(
                      onClick = {
                        viewModel.generateWorldMap(worldBuildSpec)
                        statusToast = "Generated ${worldBuildSpec.biome.label} World Map"
                      },
                      colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                      modifier = Modifier.fillMaxWidth().height(48.dp).testTag("btn_generate_world_map")
                    ) {
                      Icon(Icons.Default.Public, contentDescription = null, tint = palette.textOnAccent, modifier = Modifier.size(18.dp))
                      Spacer(Modifier.width(6.dp))
                      Text("Generate 3D World & Terrain", color = palette.textOnAccent, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }

                    HorizontalDivider(color = palette.border)
                    Text("Terrain Sculpt Brushes (Center Zone)", color = palette.secondaryAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    StudioSliderRow("Brush Radius", brushRadius, 1.5f, 12f, unit = "m", defaultValue = 4.5f) { brushRadius = it }
                    StudioSliderRow("Brush Strength", brushStrength, 0.2f, 2.5f, defaultValue = 0.85f) { brushStrength = it }
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                      TerrainBrushMode.entries.forEach { bm ->
                        OutlinedButton(
                          onClick = {
                            viewModel.sculptActiveTerrain(bm, radius = brushRadius, strength = brushStrength)
                            statusToast = "Applied ${bm.label}"
                          },
                          border = BorderStroke(1.dp, palette.secondaryAccent),
                          colors = ButtonDefaults.outlinedButtonColors(containerColor = palette.cardBg),
                          modifier = Modifier.defaultMinSize(minHeight = 40.dp).testTag("btn_sculpt_${bm.name.lowercase()}")
                        ) {
                          Text(bm.label, color = palette.textPrimary, fontSize = 10.sp)
                        }
                      }
                    }

                    Text("Quick World Props", color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                      listOf("road" to "Add Road", "water" to "Add Water", "building" to "Add Building", "tree" to "Add Tree").forEach { (kind, lbl) ->
                        Button(
                          onClick = { viewModel.addWorldFeature(kind, worldBuildSpec); statusToast = "Added $kind" },
                          colors = ButtonDefaults.buttonColors(containerColor = palette.cardBg),
                          border = BorderStroke(1.dp, palette.border),
                          modifier = Modifier.defaultMinSize(minHeight = 40.dp).testTag("btn_add_world_$kind")
                        ) {
                          Text(lbl, color = palette.textPrimary, fontSize = 10.sp)
                        }
                      }
                    }

                    HorizontalDivider(color = palette.border)
                    Text("Floor Grid Style & Custom Texture", color = palette.secondaryAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                      GridStyle.entries.forEach { gs ->
                        FilterChip(
                          selected = worldSettings.gridStyle == gs,
                          onClick = {
                            viewModel.setGridStyle(gs)
                            statusToast = "Grid: ${gs.label}"
                          },
                          colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = palette.accent,
                            selectedLabelColor = palette.textOnAccent,
                            containerColor = palette.cardBg,
                            labelColor = palette.textPrimary
                          ),
                          label = { Text(gs.label, fontSize = 10.sp) },
                          modifier = Modifier.testTag("btn_env_grid_${gs.name.lowercase()}")
                        )
                      }
                    }
                    Button(
                      onClick = {
                        customFloorPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                      },
                      colors = ButtonDefaults.buttonColors(containerColor = palette.cardBg),
                      border = BorderStroke(1.dp, palette.accent),
                      modifier = Modifier.fillMaxWidth().height(44.dp).testTag("btn_env_import_floor_texture")
                    ) {
                      Icon(Icons.Default.Image, contentDescription = null, tint = palette.accent, modifier = Modifier.size(16.dp))
                      Spacer(Modifier.width(6.dp))
                      Text("Import Custom Floor Grid Texture", color = palette.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    StudioSliderRow("Floor Texture Scale", worldSettings.floorTextureScale, 0.25f, 8f, unit = "x", defaultValue = 1.0f) { s ->
                      viewModel.updateWorldSettings(worldSettings.copy(floorTextureScale = s))
                    }
                    StudioSliderRow("Floor Texture Opacity", worldSettings.floorTextureOpacity, 0.1f, 1f, defaultValue = 0.85f) { o ->
                      viewModel.updateWorldSettings(worldSettings.copy(floorTextureOpacity = o))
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
