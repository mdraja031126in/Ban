package com.example

import androidx.compose.ui.geometry.Offset
import com.example.engine.*
import com.example.model3d.*
import com.example.nodes.*
import com.example.physics.*
import com.example.physics.WeatherPreset
import com.example.viewmodel.StudioViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class VfxEngineTest {

  private val testDispatcher = UnconfinedTestDispatcher()

  @Before
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun testFluidWaterAllModesAndObjectCollision() {
    val water = FluidWaterSimulator(initialGridN = 14)
    val waterObj = SceneObject(
      id = "water_0",
      name = "Water",
      transform = Transform3D(position = Vec3(0f, 0.25f, 0f)),
      mesh = water.buildWaterMesh()
    )
    assertEquals(14 * 14, waterObj.mesh!!.vertices.size)
    assertEquals(13 * 13, waterObj.mesh!!.faces.size)

    val colliderObj = SceneObject(
      id = "cube_col",
      name = "Obstacle",
      transform = Transform3D(position = Vec3(0.4f, 0.2f, 0.3f)),
      mesh = Primitives.createCube(1f)
    )

    water.isRunning = true
    for (mode in WaterFlowMode.entries) {
      water.mode = mode
      water.injectSplash(Vec3(0f, 0.25f, 0f), strength = 0.65f, waterTransformPos = waterObj.transform.position)
      repeat(10) {
        water.step(listOf(waterObj, colliderObj), waterObj, 1f / 30f, substeps = 2)
      }
      assertTrue("Heightfield should respond in ${mode.label}", water.heights.any { kotlin.math.abs(it) > 0.0005f })
      assertTrue("Caustics should compute values", water.causticsGrid.any { it > 0.01f })
    }

    assertTrue(water.splashDrops.isNotEmpty() || water.ripples.isNotEmpty())
  }

  @Test
  fun testFluidWaterViscosityAndBakingCache() {
    val lowVisc = FluidWaterSimulator(12).apply { viscosity = 0.05f; isRunning = true }
    lowVisc.injectSplash(Vec3.ZERO, strength = 0.8f)
    repeat(12) { lowVisc.step(emptyList(), null, 1f / 30f) }

    val highVisc = FluidWaterSimulator(12).apply { viscosity = 0.90f; isRunning = true }
    highVisc.injectSplash(Vec3.ZERO, strength = 0.8f)
    repeat(12) { highVisc.step(emptyList(), null, 1f / 30f) }

    val energyLow = lowVisc.heights.sumOf { kotlin.math.abs(it).toDouble() }
    val energyHigh = highVisc.heights.sumOf { kotlin.math.abs(it).toDouble() }
    assertTrue("High viscosity fluid should damp faster ($energyHigh vs $energyLow)", energyHigh <= energyLow * 1.05)

    val baked = lowVisc.bakeSimulation(emptyList(), null, frameCount = 24)
    assertEquals(24, baked)
    assertEquals(24, lowVisc.bakedFrameCount)
    assertTrue(lowVisc.scrubCachedFrame(12, null))
    lowVisc.clearCache()
    assertEquals(0, lowVisc.bakedFrameCount)
  }

  @Test
  fun testVolumetricFireSmokeDissipationAndPalettes() {
    val fireSmoke = VolumetricFireSmokeSolver().apply {
      isRunning = true
      fireEnabled = true
      smokeEnabled = true
      flameHeight = 2.6f
      turbulence = 1.6f
    }
    val blocker = SceneObject(
      id = "blocker",
      name = "Block",
      transform = Transform3D(position = Vec3(0f, 1.2f, 0f)),
      mesh = Primitives.createCube(1.2f)
    )

    repeat(35) {
      fireSmoke.step(listOf(blocker), 1f / 30f)
    }

    assertTrue("Volumetric cells should populate", fireSmoke.cells.isNotEmpty())
    assertTrue("Should contain burning fire cells", fireSmoke.cells.any { it.isFire && it.fireIntensity > 0.1f })
    assertTrue("Should dissipate or emit smoke cells", fireSmoke.cells.any { !it.isFire || it.smokeDensity > 0.05f })

    for (fPal in FireColorPalette.entries) {
      fireSmoke.firePalette = fPal
      val hotCol = fireSmoke.fireColorForTemperature(3800f, 0.1f)
      assertTrue(hotCol.alpha > 0.5f)
    }
    for (sPal in SmokeColorPalette.entries) {
      fireSmoke.smokePalette = sPal
      assertNotNull(fireSmoke.smokeBaseColor())
    }

    assertEquals(20, fireSmoke.bakeFrames(listOf(blocker), frameCount = 20))
    assertTrue(fireSmoke.scrubCachedFrame(10))
  }

  @Test
  fun testAdvancedParticleSystemAll11TypesAndCache() {
    val ps = AdvancedParticleSystem().apply {
      isRunning = true
      emissionRate = 180f
      maxParticles = 80
      enableCollisions = true
      enableTrails = true
    }

    for (ptype in VfxParticleType.entries) {
      ps.activeType = ptype
      ps.particles.clear()
      repeat(10) {
        ps.step(emptyList(), null, 1f / 30f)
      }
      assertTrue("Particle type ${ptype.label} should emit active particles", ps.particles.isNotEmpty())
      assertTrue("All particles should match requested type", ps.particles.all { it.type == ptype })
    }

    // Verify glowing sparks build trails
    ps.activeType = VfxParticleType.GLOWING_SPARK
    repeat(8) { ps.step(emptyList(), null, 1f / 30f) }
    assertTrue(ps.particles.any { it.trail.isNotEmpty() })

    val baked = ps.bakeFrames(emptyList(), null, frameCount = 18)
    assertEquals(18, baked)
    assertTrue(ps.scrubCachedFrame(9))
    ps.clearCache()
    assertEquals(0, ps.bakedFrameCount)
  }

  @Test
  fun testWeatherPresetsAccumulationAndUnderwater() {
    val weather = WeatherVfxSimulator()

    for (preset in WeatherPreset.entries) {
      weather.applyPreset(preset)
      if (preset != WeatherPreset.CLEAR) {
        assertTrue("${preset.label} should activate simulation", weather.isRunning)
        repeat(15) { weather.step(0.08f, maxWeatherParticles = 60) }
      }
    }

    weather.applyPreset(WeatherPreset.HEAVY_STORM)
    repeat(30) { weather.step(0.08f, maxWeatherParticles = 60) }
    assertTrue("Heavy rain should accumulate puddle wetness", weather.puddleWetness > 0.25f)
    assertTrue("Rain should spawn droplets on camera glass", weather.glassDrops.isNotEmpty())

    weather.applyPreset(WeatherPreset.BLIZZARD)
    repeat(40) { weather.step(0.04f, maxWeatherParticles = 60) }
    assertTrue("Blizzard should accumulate snow (${weather.snowAccumulation})", weather.snowAccumulation > 0.2f)

    weather.applyPreset(WeatherPreset.UNDERWATER_ABYSS)
    assertTrue(weather.underwaterMode)
  }

  @Test
  fun testVfxShaderNodeGraphEvaluation() {
    val graph = NodeGraph()
    val outNode = graph.nodes.first { it.type == ShaderNodeType.MATERIAL_OUTPUT }

    val checks = listOf(
      ShaderNodeType.WATER_SHADER to ShaderType.WATER,
      ShaderNodeType.FIRE_SHADER to ShaderType.FIRE,
      ShaderNodeType.SMOKE_SHADER to ShaderType.SMOKE,
      ShaderNodeType.VOLUME_SHADER to ShaderType.VOLUME,
      ShaderNodeType.TRANSPARENT_BSDF to ShaderType.TRANSPARENT,
      ShaderNodeType.SUBSURFACE_SCATTERING to ShaderType.SUBSURFACE
    )

    for ((nodeType, expectedShader) in checks) {
      val shaderNode = graph.addNode(nodeType, Offset(320f, 120f))
      val outSock = shaderNode.outputs.first()
      assertTrue(graph.connectSockets(shaderNode.id, outSock.id, outNode.id, "surface"))
      val mat = graph.evaluateToMaterial()
      assertEquals("Expected $expectedShader for $nodeType", expectedShader, mat.shaderType)
    }

    val bsdfNode = graph.nodes.first { it.type == ShaderNodeType.PRINCIPLED_BSDF }
    val fresnel = graph.addNode(ShaderNodeType.FRESNEL_NODE, Offset(80f, 180f))
    fresnel.inputs.first().floatValue = 1.65f
    assertTrue(graph.connectSockets(bsdfNode.id, "bsdf", outNode.id, "surface"))
    assertTrue(graph.connectSockets(fresnel.id, "fac", bsdfNode.id, "specular"))
    val matWithFresnel = graph.evaluateToMaterial()
    assertTrue(matWithFresnel.specular in 0.04f..1.0f)
    assertNotEquals(0.5f, matWithFresnel.specular, 0.001f)
  }

  @Test
  fun testQualityTiersFresnelCausticsAndAces() {
    assertEquals(8, VfxQualityTier.entries.size)
    for (tier in VfxQualityTier.entries) {
      val cfg = VfxRenderConfig.forTier(tier, lowMemory = false)
      val lowCfg = VfxRenderConfig.forTier(tier, lowMemory = true)
      assertTrue(lowCfg.simulationResolution <= 14)
      assertTrue(lowCfg.renderSamples <= 48)
      assertTrue(cfg.renderSamples >= 8)
    }

    val fresnelCenter = VfxRenderEngine.schlickFresnel(1.0f, 1.333f)
    val fresnelGrazing = VfxRenderEngine.schlickFresnel(0.05f, 1.333f)
    assertTrue("Grazing angle Fresnel ($fresnelGrazing) must exceed center ($fresnelCenter)", fresnelGrazing > fresnelCenter)

    val caustics = VfxRenderEngine.sampleWaterCaustics(1.2f, 0.7f, 2.5f, 1.0f)
    assertTrue(caustics in 0f..1.5f)

    val graded = VfxRenderEngine.acesToneMapColor(3.5f, 1.8f, 0.4f, exposure = 1.1f)
    assertTrue(graded.red in 0f..1f && graded.green in 0f..1f && graded.blue in 0f..1f)
  }

  @Test
  fun testStudioViewModelVfxIntegrationAndRenderQueue() {
    val vm = StudioViewModel()

    vm.spawnOrToggleVfxWater(WaterFlowMode.FOUNTAIN)
    assertTrue(vm.fluidWaterSimulator.isRunning)
    assertEquals(WaterFlowMode.FOUNTAIN, vm.fluidWaterSimulator.mode)
    assertTrue(vm.objects.value.any { it.id == vm.fluidWaterSimulator.targetObjectId && it.material.shaderType == ShaderType.WATER })

    vm.triggerWaterSplashImpulse()
    assertTrue(vm.fluidWaterSimulator.splashDrops.isNotEmpty() || vm.fluidWaterSimulator.ripples.isNotEmpty())

    vm.toggleFireSmoke(fireOn = true, smokeOn = true)
    assertTrue(vm.volumetricFireSmoke.isRunning)

    vm.toggleAdvancedParticles(VfxParticleType.LIGHT_ORB)
    assertTrue(vm.advancedParticles.isRunning)
    assertEquals(VfxParticleType.LIGHT_ORB, vm.advancedParticles.activeType)

    vm.selectWeatherPreset(WeatherPreset.SNOWFALL)
    assertEquals(WeatherPreset.SNOWFALL, vm.weatherSimulator.preset)
    assertTrue(vm.weatherSimulator.isRunning)

    vm.enqueueRenderJob("Test_Render.png", 1280, 720)
    assertEquals(1, vm.renderQueue.value.size)
    assertEquals(RenderJobStatus.QUEUED, vm.renderQueue.value.first().status)

    vm.resetAllVfx()
    assertFalse(vm.fluidWaterSimulator.isRunning)
    assertFalse(vm.volumetricFireSmoke.isRunning)
    assertFalse(vm.advancedParticles.isRunning)
    assertFalse(vm.weatherSimulator.isRunning)
  }
}
