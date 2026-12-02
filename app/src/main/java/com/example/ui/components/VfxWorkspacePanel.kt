package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import com.example.engine.VfxQualityTier
import com.example.engine.VfxRenderConfig
import com.example.engine.WorldSettings
import com.example.nodes.CompositorGraph
import com.example.nodes.CompositorNodeType
import com.example.physics.*
import com.example.ui.theme.*

/**
 * Dedicated Photorealistic VFX Workspace Dock:
 * Fluid Water / Ocean, Volumetric Fire & Smoke, 11 Shaded Particle Types,
 * Rain/Snow/Weather/Underwater, 7 Quality Tiers, Simulation Cache & Render Queue.
 */
@Composable
fun VfxWorkspacePanel(
  fluidWater: FluidWaterSimulator,
  fireSmoke: VolumetricFireSmokeSolver,
  particleSystem: AdvancedParticleSystem,
  weather: WeatherVfxSimulator,
  worldSettings: WorldSettings,
  cacheSummary: VfxCacheSummary,
  renderQueue: List<RenderQueueItem>,
  onSpawnOrToggleWater: (WaterFlowMode) -> Unit,
  onWaterSplashImpulse: () -> Unit,
  onToggleFireSmoke: (fire: Boolean, smoke: Boolean) -> Unit,
  onToggleParticles: (VfxParticleType) -> Unit,
  onSelectWeather: (WeatherPreset) -> Unit,
  onUpdateWorldSettings: (WorldSettings) -> Unit,
  onBakeAllVfx: () -> Unit,
  onScrubBakedFrame: (Int) -> Unit,
  onClearAllCaches: () -> Unit,
  onResetAllVfx: () -> Unit,
  onProcessRenderQueue: () -> Unit,
  onOpenFullRenderDialog: () -> Unit,
  compositorGraph: CompositorGraph? = null,
  compositorRevision: Int = 0,
  onAddCompositorNode: (CompositorNodeType) -> Unit = {},
  onRemoveCompositorNode: (String) -> Unit = {},
  onResetCompositor: () -> Unit = {},
  onCompositorChanged: (Boolean) -> Unit = {},
  onClose: (() -> Unit)? = null,
  modifier: Modifier = Modifier
) {
  val palette = LocalStudioPalette.current
  var selectedSubTab by remember { mutableIntStateOf(0) }
  val subTabs = listOf("Water", "Fire/Smoke", "Particles", "Weather", "Quality", "Bake/Queue", "Compositor")

  Surface(
    modifier = modifier
      .fillMaxWidth()
      .heightIn(min = 160.dp, max = 265.dp),
    color = palette.panelSurface,
    tonalElevation = 4.dp
  ) {
    Column(modifier = Modifier.fillMaxSize()) {
      // Top VFX Workspace Bar + Play/Reset/Render/Close Actions
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .background(palette.header)
          .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Row(
          modifier = Modifier
            .weight(1f)
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
          subTabs.forEachIndexed { idx, label ->
            val sel = selectedSubTab == idx
            Surface(
              shape = RoundedCornerShape(6.dp),
              color = if (sel) palette.accent else palette.cardBg,
              border = BorderStroke(1.dp, if (sel) palette.accentLight else palette.border),
              modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .clickable { selectedSubTab = idx }
                .testTag("btn_vfx_subtab_${label.lowercase().replace("/", "_")}")
            ) {
              Text(
                label,
                color = if (sel) palette.textOnAccent else palette.textPrimary,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
              )
            }
          }
        }
        Spacer(Modifier.width(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
          StudioActionChip(
            label = "Render",
            onClick = onOpenFullRenderDialog,
            accentColor = BlenderCyan,
            testTag = "btn_vfx_render"
          )
          StudioActionChip(
            label = "Reset",
            onClick = onResetAllVfx,
            accentColor = BlenderRed,
            testTag = "btn_vfx_reset"
          )
          if (onClose != null) {
            StudioPanelCloseButton(
              onClick = onClose,
              contentDescription = "Close VFX Panel",
              size = 30.dp,
              testTag = "btn_close_vfx_panel"
            )
          }
        }
      }

      Column(
        modifier = Modifier
          .fillMaxSize()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        when (selectedSubTab) {
          0 -> {
            // WATER & FLUID
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              Button(
                onClick = { onSpawnOrToggleWater(fluidWater.mode) },
                colors = ButtonDefaults.buttonColors(containerColor = if (fluidWater.isRunning) BlenderCyan else BlenderOrange),
                modifier = Modifier.weight(1f).height(34.dp).testTag("btn_vfx_water_toggle"),
                contentPadding = PaddingValues(horizontal = 8.dp)
              ) { Text(if (fluidWater.isRunning) "Pause Fluid Sim" else "Spawn / Start Water", fontSize = 11.sp, fontWeight = FontWeight.Bold) }

              Button(
                onClick = onWaterSplashImpulse,
                colors = ButtonDefaults.buttonColors(containerColor = BlenderBlue),
                modifier = Modifier.height(34.dp).testTag("btn_vfx_splash"),
                contentPadding = PaddingValues(horizontal = 10.dp)
              ) { Text("Splash!", fontSize = 11.sp, color = Color.White) }
            }

            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
              WaterFlowMode.entries.forEach { mode ->
                val sel = fluidWater.mode == mode
                FilterChip(
                  selected = sel,
                  onClick = { onSpawnOrToggleWater(mode) },
                  label = { Text(mode.label, fontSize = 9.sp) },
                  colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = BlenderCyan,
                    selectedLabelColor = Color.Black,
                    containerColor = BlenderCardBg,
                    labelColor = TextPrimary
                  ),
                  modifier = Modifier.height(28.dp)
                )
              }
            }

            VfxSlider("Flow Speed", fluidWater.flowSpeed, 0.2f, 6f) { fluidWater.flowSpeed = it }
            VfxSlider("Wave Amplitude", fluidWater.waveAmplitude, 0.04f, 0.85f) { fluidWater.waveAmplitude = it }
            VfxSlider("Viscosity (Water..Honey)", fluidWater.viscosity, 0.02f, 0.95f) { fluidWater.viscosity = it }
            VfxSlider("Surface Tension", fluidWater.surfaceTension, 0.05f, 1.0f) { fluidWater.surfaceTension = it }
            VfxSlider("Density & Pressure", fluidWater.fluidPressure, 0.4f, 2.2f) { fluidWater.fluidPressure = it; fluidWater.fluidDensity = it }
            VfxSlider("Whitewater Foam", fluidWater.foamAmount, 0f, 1.4f) { fluidWater.foamAmount = it }
          }

          1 -> {
            // VOLUMETRIC FIRE & SMOKE
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              Button(
                onClick = { onToggleFireSmoke(!fireSmoke.isRunning || !fireSmoke.fireEnabled, fireSmoke.smokeEnabled) },
                colors = ButtonDefaults.buttonColors(containerColor = if (fireSmoke.isRunning && fireSmoke.fireEnabled) BlenderOrange else BlenderCardBg),
                modifier = Modifier.weight(1f).height(34.dp).testTag("btn_vfx_fire_toggle")
              ) { Text(if (fireSmoke.isRunning && fireSmoke.fireEnabled) "Fire: ON" else "Start Fire", fontSize = 11.sp) }

              Button(
                onClick = { onToggleFireSmoke(fireSmoke.fireEnabled, !fireSmoke.smokeEnabled || !fireSmoke.isRunning) },
                colors = ButtonDefaults.buttonColors(containerColor = if (fireSmoke.isRunning && fireSmoke.smokeEnabled) BlenderBlue else BlenderCardBg),
                modifier = Modifier.weight(1f).height(34.dp).testTag("btn_vfx_smoke_toggle")
              ) { Text(if (fireSmoke.isRunning && fireSmoke.smokeEnabled) "Smoke: ON" else "Toggle Smoke", fontSize = 11.sp) }
            }

            Text("Flame Temperature Palette", color = TextSecondary, fontSize = 10.sp)
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
              FireColorPalette.entries.forEach { pal ->
                FilterChip(
                  selected = fireSmoke.firePalette == pal,
                  onClick = { fireSmoke.firePalette = pal },
                  label = { Text(pal.label, fontSize = 9.sp) },
                  colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = BlenderOrange,
                    selectedLabelColor = Color.White,
                    containerColor = BlenderCardBg,
                    labelColor = TextPrimary
                  ),
                  modifier = Modifier.height(28.dp)
                )
              }
            }
            Text("Smoke Albedo Style", color = TextSecondary, fontSize = 10.sp)
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
              SmokeColorPalette.entries.forEach { pal ->
                FilterChip(
                  selected = fireSmoke.smokePalette == pal,
                  onClick = { fireSmoke.smokePalette = pal },
                  label = { Text(pal.label, fontSize = 9.sp) },
                  colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = BlenderCyan,
                    selectedLabelColor = Color.Black,
                    containerColor = BlenderCardBg,
                    labelColor = TextPrimary
                  ),
                  modifier = Modifier.height(28.dp)
                )
              }
            }

            VfxSlider("Flame Height", fireSmoke.flameHeight, 0.6f, 5.0f) { fireSmoke.flameHeight = it }
            VfxSlider("Fire Intensity", fireSmoke.fireIntensity, 0.3f, 2.5f) { fireSmoke.fireIntensity = it }
            VfxSlider("Temp (Kelvin)", fireSmoke.temperatureBaseK, 1200f, 5000f) { fireSmoke.temperatureBaseK = it }
            VfxSlider("Smoke Density", fireSmoke.smokeDensity, 0.1f, 1.5f) { fireSmoke.smokeDensity = it }
            VfxSlider("Smoke Rise Speed", fireSmoke.smokeRiseSpeed, 0.4f, 4.0f) { fireSmoke.smokeRiseSpeed = it }
            VfxSlider("Vorticity / Turbulence", fireSmoke.turbulence, 0f, 3.5f) { fireSmoke.turbulence = it }
            VfxSlider("Wind Force X", fireSmoke.windX, -4f, 4f) { fireSmoke.windX = it }
          }

          2 -> {
            // 11 ADVANCED SHADED 3D PARTICLE TYPES
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
              Text("3D Particle Emitter (${particleSystem.particles.size} active)", color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
              Button(
                onClick = { onToggleParticles(particleSystem.activeType) },
                colors = ButtonDefaults.buttonColors(containerColor = if (particleSystem.isRunning) BlenderGreen else BlenderOrange),
                contentPadding = PaddingValues(horizontal = 10.dp),
                modifier = Modifier.height(28.dp).testTag("btn_vfx_particle_toggle")
              ) { Text(if (particleSystem.isRunning) "Pause Emitter" else "Emit Particles", fontSize = 10.sp) }
            }

            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
              VfxParticleType.entries.forEach { pt ->
                FilterChip(
                  selected = particleSystem.activeType == pt,
                  onClick = {
                    particleSystem.activeType = pt
                    if (!particleSystem.isRunning) onToggleParticles(pt)
                  },
                  label = { Text(pt.label, fontSize = 9.sp) },
                  colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = BlenderOrange,
                    selectedLabelColor = Color.White,
                    containerColor = BlenderCardBg,
                    labelColor = TextPrimary
                  ),
                  modifier = Modifier.height(28.dp)
                )
              }
            }

            VfxSlider("Max Particles (${particleSystem.maxParticles})", particleSystem.maxParticles.toFloat(), 40f, 500f) {
              particleSystem.maxParticles = it.toInt()
            }
            VfxSlider("Emission Rate", particleSystem.emissionRate, 15f, 240f) { particleSystem.emissionRate = it }
            VfxSlider("Gravity", particleSystem.gravity, -20f, 5f) { particleSystem.gravity = it }
            VfxSlider("Initial Speed", particleSystem.particleSpeed, 0.5f, 10f) { particleSystem.particleSpeed = it }
            VfxSlider("Turbulence", particleSystem.turbulence, 0f, 5f) { particleSystem.turbulence = it }
            VfxSlider("Attractor (+Pull / -Repel)", particleSystem.attractorStrength, -15f, 15f) { particleSystem.attractorStrength = it }
          }

          3 -> {
            // WEATHER, OCEAN & ATMOSPHERE
            Text("Weather & Underwater Presets", color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
              WeatherPreset.entries.forEach { wp ->
                FilterChip(
                  selected = weather.preset == wp,
                  onClick = { onSelectWeather(wp) },
                  label = { Text(wp.label, fontSize = 9.sp) },
                  colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = BlenderCyan,
                    selectedLabelColor = Color.Black,
                    containerColor = BlenderCardBg,
                    labelColor = TextPrimary
                  ),
                  modifier = Modifier.height(28.dp)
                )
              }
            }
            Text(
              "Floor Puddle Wetness: ${(weather.puddleWetness * 100).toInt()}% • Snow Layer: ${(weather.snowAccumulation * 100).toInt()}%",
              color = BlenderCyan,
              fontSize = 10.sp
            )
            VfxSlider("Rain Intensity", weather.rainIntensity, 0f, 1f) { weather.rainIntensity = it; weather.isRunning = true }
            VfxSlider("Snow Intensity", weather.snowIntensity, 0f, 1f) { weather.snowIntensity = it; weather.isRunning = true }
            VfxSlider("Volumetric Fog Density", weather.fogDensity, 0f, 1f) { weather.fogDensity = it; weather.isRunning = true }
            VfxSlider("Wind Gust Speed", weather.windSpeed, 0f, 8f) { weather.windSpeed = it }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
              Text("Rain on Camera Lens", color = TextPrimary, fontSize = 11.sp)
              Switch(checked = weather.glassDropletsEnabled, onCheckedChange = { weather.glassDropletsEnabled = it })
            }
          }

          4 -> {
            // 7 QUALITY TIERS & GRANULAR SETTINGS
            val cfg = worldSettings.vfxRenderConfig
            Text("Select VFX Quality Tier (${worldSettings.vfxQualityTier.label})", color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
              VfxQualityTier.entries.forEach { tier ->
                FilterChip(
                  selected = worldSettings.vfxQualityTier == tier,
                  onClick = {
                    onUpdateWorldSettings(
                      worldSettings.copy(
                        vfxQualityTier = tier,
                        vfxRenderConfig = VfxRenderConfig.forTier(tier, worldSettings.lowMemoryMode)
                      )
                    )
                  },
                  label = { Text(tier.badge, fontSize = 9.sp) },
                  colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = BlenderOrange,
                    selectedLabelColor = Color.White,
                    containerColor = BlenderCardBg,
                    labelColor = TextPrimary
                  ),
                  modifier = Modifier.height(28.dp)
                )
              }
            }
            VfxSlider("Fluid Grid Res (${cfg.simulationResolution}x${cfg.simulationResolution})", cfg.simulationResolution.toFloat(), 10f, 24f) {
              val n = it.toInt().coerceIn(10, 24)
              fluidWater.setResolution(n)
              onUpdateWorldSettings(worldSettings.copy(vfxRenderConfig = cfg.copy(simulationResolution = n)))
            }
            VfxSlider("Sim Substeps Accuracy (${cfg.simulationAccuracy})", cfg.simulationAccuracy.toFloat(), 1f, 6f) {
              onUpdateWorldSettings(worldSettings.copy(vfxRenderConfig = cfg.copy(simulationAccuracy = it.toInt())))
            }
            VfxSlider("Render Samples (${cfg.renderSamples})", cfg.renderSamples.toFloat(), 8f, 256f) {
              onUpdateWorldSettings(worldSettings.copy(vfxRenderConfig = cfg.copy(renderSamples = it.toInt())))
            }
            VfxSlider("Shadow Quality (${cfg.shadowQuality})", cfg.shadowQuality.toFloat(), 0f, 3f) {
              onUpdateWorldSettings(worldSettings.copy(vfxRenderConfig = cfg.copy(shadowQuality = it.toInt())))
            }
            VfxSlider("Bloom Glow", cfg.bloomIntensity, 0f, 1f) {
              onUpdateWorldSettings(worldSettings.copy(vfxRenderConfig = cfg.copy(bloomIntensity = it)))
            }
          }

          5 -> {
            // BAKE, CACHE & RENDER QUEUE
            var scrubF by remember { mutableFloatStateOf(0f) }
            Text(
              "Baked Cache — Fluid: ${cacheSummary.fluidBakedFrames}f • Fire/Smoke: ${cacheSummary.fireSmokeBakedFrames}f • Particles: ${cacheSummary.particleBakedFrames}f (${"%.2f".format(cacheSummary.estimatedRamMb)} MB)",
              color = palette.accent,
              fontSize = 10.sp
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              Button(
                onClick = onBakeAllVfx,
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.textOnAccent),
                modifier = Modifier.weight(1f).height(34.dp).testTag("btn_vfx_bake_all")
              ) { Text("Bake All VFX (60f)", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
              OutlinedButton(
                onClick = onClearAllCaches,
                modifier = Modifier.height(34.dp)
              ) { Text("Clear Cache", fontSize = 11.sp, color = BlenderRed) }
            }

            if (cacheSummary.fluidBakedFrames > 0 || cacheSummary.fireSmokeBakedFrames > 0 || cacheSummary.particleBakedFrames > 0) {
              VfxSlider("Scrub Baked Cache Frame (${scrubF.toInt()})", scrubF, 0f, 59f) {
                scrubF = it
                onScrubBakedFrame(it.toInt())
              }
            }

            HorizontalDivider(color = palette.border)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
              Text("Render Queue (${renderQueue.size} jobs)", color = palette.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
              Button(
                onClick = onProcessRenderQueue,
                enabled = renderQueue.any { it.status == RenderJobStatus.QUEUED },
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.textOnAccent),
                contentPadding = PaddingValues(horizontal = 8.dp),
                modifier = Modifier.height(28.dp)
              ) { Text("Process Queue", fontSize = 10.sp) }
            }
            for (job in renderQueue.take(4)) {
              Text("${job.fileName} (${job.width}x${job.height} ${job.qualityTier.badge}) — ${job.status.label}", color = palette.textSecondary, fontSize = 10.sp)
            }
          }

          else -> {
            // NODE COMPOSITOR (Wired to VideoEditorEngine + Render output)
            @Suppress("UNUSED_EXPRESSION")
            compositorRevision
            val graph = compositorGraph
            if (graph == null) {
              Text("Compositor Graph unavailable", color = palette.textMuted, fontSize = 11.sp)
            } else {
              val eval = graph.evaluateCompositeParams()
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Text(
                  "Compositor Chain (${graph.nodes.size} nodes) • Exp ${"%.2f".format(eval.exposure)} • Vignette ${"%.2f".format(eval.vignetteStrength)}",
                  color = palette.accent,
                  fontSize = 10.sp,
                  fontWeight = FontWeight.Bold
                )
                OutlinedButton(
                  onClick = onResetCompositor,
                  contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                  modifier = Modifier.height(26.dp).testTag("btn_comp_reset")
                ) { Text("Reset", color = palette.textPrimary, fontSize = 9.5.sp) }
              }

              // Add Compositor Node Chips
              Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
              ) {
                listOf(
                  CompositorNodeType.CHROMA_KEY to "+Chroma Key",
                  CompositorNodeType.COLOR_GRADE to "+Color Grade",
                  CompositorNodeType.BLUR_GLOW to "+Glow/Bloom",
                  CompositorNodeType.VIGNETTE to "+Vignette",
                  CompositorNodeType.ALPHA_MIX to "+Alpha Mix"
                ).forEach { (type, lbl) ->
                  OutlinedButton(
                    onClick = { onAddCompositorNode(type) },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier.height(26.dp).testTag("btn_comp_add_${type.name.lowercase()}")
                  ) { Text(lbl, color = palette.textPrimary, fontSize = 9.5.sp) }
                }
              }

              // Node List & Parameter Controls
              graph.nodes.forEach { node ->
                key(node.id, compositorRevision) {
                  Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = palette.cardBg,
                    border = BorderStroke(1.dp, if (node.isMuted) palette.border else palette.accent.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                  ) {
                    Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                      Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                      ) {
                        Text(node.title, color = palette.textPrimary, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                          OutlinedButton(
                            onClick = {
                              onCompositorChanged(true)
                              node.isMuted = !node.isMuted
                              onCompositorChanged(false)
                            },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                            modifier = Modifier.height(24.dp)
                          ) {
                            Text(if (node.isMuted) "Muted" else "Active", color = palette.textPrimary, fontSize = 9.sp)
                          }
                          if (node.id != "comp_render" && node.id != "comp_out") {
                            IconButton(
                              onClick = { onRemoveCompositorNode(node.id) },
                              modifier = Modifier.size(24.dp)
                            ) {
                              Icon(Icons.Default.Delete, contentDescription = "Remove Node", tint = BlenderRed, modifier = Modifier.size(14.dp))
                            }
                          }
                        }
                      }

                      when (node.type) {
                        CompositorNodeType.COLOR_GRADE -> {
                          VfxSlider("Exposure", node.floatParam1, -1.2f, 1.2f) {
                            node.floatParam1 = it
                            onCompositorChanged(false)
                          }
                          VfxSlider("Contrast", node.floatParam2, 0.4f, 2.2f) {
                            node.floatParam2 = it
                            onCompositorChanged(false)
                          }
                        }
                        CompositorNodeType.CHROMA_KEY -> {
                          VfxSlider("Chroma Tolerance", node.floatParam1, 0.05f, 0.85f) {
                            node.floatParam1 = it
                            onCompositorChanged(false)
                          }
                        }
                        CompositorNodeType.BLUR_GLOW -> {
                          VfxSlider("Glow Intensity", node.floatParam1, 0f, 1.5f) {
                            node.floatParam1 = it
                            onCompositorChanged(false)
                          }
                          VfxSlider("Saturation", node.floatParam2, 0.2f, 2.0f) {
                            node.floatParam2 = it
                            onCompositorChanged(false)
                          }
                        }
                        CompositorNodeType.VIGNETTE -> {
                          VfxSlider("Vignette Strength", node.floatParam1, 0f, 1.0f) {
                            node.floatParam1 = it
                            onCompositorChanged(false)
                          }
                        }
                        CompositorNodeType.ALPHA_MIX -> {
                          VfxSlider("Mix Factor", node.floatParam1, 0f, 1.0f) {
                            node.floatParam1 = it
                            onCompositorChanged(false)
                          }
                        }
                        else -> Unit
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

@Composable
private fun VfxSlider(label: String, value: Float, min: Float, max: Float, onChange: (Float) -> Unit) {
  Column(modifier = Modifier.fillMaxWidth()) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
      Text(label, color = TextPrimary, fontSize = 10.sp)
      Text("%.2f".format(value), color = BlenderOrange, fontSize = 10.sp)
    }
    Slider(
      value = value.coerceIn(min, max),
      onValueChange = onChange,
      valueRange = min..max,
      modifier = Modifier.height(20.dp),
      colors = SliderDefaults.colors(thumbColor = BlenderOrange, activeTrackColor = BlenderOrange)
    )
  }
}
