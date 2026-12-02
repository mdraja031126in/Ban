package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.engine.*
import com.example.grading.ColorGradingEngine
import com.example.grading.ColorGradingSettings
import com.example.io.ProjectRepository
import com.example.model3d.*
import com.example.stickers.*
import com.example.textstudio.*
import com.example.ui.components.SettingsDialog
import com.example.ui.components.SettingsTab
import com.example.ui.components.TopHeaderBar
import com.example.ui.components.WorkspaceTab
import com.example.ui.screens.*
import com.example.ui.theme.MyApplicationTheme
import com.example.videoeditor.*
import com.example.viewmodel.StudioViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StudioUpgradeAcceptanceTest {

  @get:Rule
  val composeRule = createComposeRule()

  private val testDispatcher = UnconfinedTestDispatcher()
  private lateinit var context: Context

  @Before
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
    context = ApplicationProvider.getApplicationContext()
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun smoothPrimitivesAndPbrMultiLightRenderProduceCleanShadedPixels() {
    val sphere = Primitives.createUvSphere(radius = 1.1f)
    assertTrue(sphere.vertices.size >= 1986)
    assertTrue(sphere.faces.size >= 2048)
    assertTrue(sphere.vertices.all { !it.position.x.isNaN() && !it.normal.z.isNaN() })

    val cyl = Primitives.createCylinder(radius = 0.8f, height = 1.6f)
    assertTrue(cyl.faces.size >= 120)
    val plane = Primitives.createPlane(size = 5f)
    assertTrue(plane.faces.size >= 256)
    assertTrue(plane.vertices.all { abs(it.position.y) < 1e-4f && it.normal.y > 0.99f })

    val sphereObj = SceneObject(
      id = "s1",
      name = "UV Sphere",
      type = ObjectType.MESH,
      mesh = sphere,
      material = PbrMaterial(
        baseColor = Color(0xFF42A5F5),
        metallic = 0.45f,
        roughness = 0.28f,
        smoothShading = true,
        textureType = TextureType.CHECKER
      )
    )
    val pointLight = SceneObject(
      id = "l_pt",
      name = "Point",
      type = ObjectType.LIGHT,
      transform = Transform3D(position = Vec3(3f, 4f, 3f)),
      light = Light3D(type = LightType.POINT, intensity = 2.0f, range = 30f)
    )
    val spotLight = SceneObject(
      id = "l_sp",
      name = "Spot",
      type = ObjectType.LIGHT,
      transform = Transform3D(position = Vec3(-3f, 4f, 2f), rotation = Vec3(-35f, 30f, 0f)),
      light = Light3D(type = LightType.SPOT, intensity = 1.8f, spotAngle = 50f, range = 25f)
    )
    val areaLight = SceneObject(
      id = "l_ar",
      name = "Area",
      type = ObjectType.LIGHT,
      transform = Transform3D(position = Vec3(0f, 5f, 3f)),
      light = Light3D(type = LightType.AREA, intensity = 1.4f, areaSize = 3.0f)
    )

    val bmp = RasterPipeline.renderSceneToPbrBitmap(
      objects = listOf(sphereObj, pointLight, spotLight, areaLight),
      camera = Camera3D(),
      worldSettings = WorldSettings(antiAliasingMode = AntiAliasingMode.FXAA_SMOOTH),
      width = 160,
      height = 120
    )
    assertNotNull(bmp)
    val px = IntArray(bmp!!.width * bmp.height)
    bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
    assertTrue("PBR render must output varied shaded pixel colors", px.toSet().size > 25)
    bmp.recycle()
  }

  @Test
  fun textStudioKeyframesTypewriterCanvasAnd3dExtrusionWork() {
    val layer = TextLayer(
      name = "Hero Title",
      text = "IN3D STUDIO",
      preset = TextAnimationPreset.TYPEWRITER,
      presetDurationSec = 1.0f,
      enable3dExtrude = true,
      extrudeDepth = 0.45f,
      materialStyle3d = Text3dMaterialStyle.NEON_EMISSION,
      keyframes = listOf(
        TextKeyframe(timeSec = 0f, scale = 0.5f, opacity = 0.2f),
        TextKeyframe(timeSec = 1.0f, scale = 1.5f, opacity = 1.0f)
      )
    )

    val mid = TextStudioEngine.evaluateLayerAtTime(layer, 0.5f)
    assertEquals(1.0f, mid.scale, 0.2f)
    assertEquals(0.6f, mid.opacity, 0.2f)
    assertEquals(0.5f, mid.presetProgress, 0.05f)

    val canvasBmp = Bitmap.createBitmap(320, 180, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(canvasBmp)
    TextStudioEngine.renderTextLayerToCanvas(canvas, layer, 0.9f, 320, 180, context)
    val px = IntArray(320 * 180)
    canvasBmp.getPixels(px, 0, 320, 0, 0, 320, 180)
    assertTrue("TextStudioEngine canvas draw must paint non-transparent text pixels", px.any { (it ushr 24) > 0 })
    canvasBmp.recycle()

    val obj3d = TextStudioEngine.build3dTextSceneObject(context, layer)
    assertEquals(ObjectType.MESH, obj3d.type)
    assertNotNull(obj3d.mesh)
    assertTrue("3D Text extrusion mesh must have faces", obj3d.mesh!!.faces.size > 20)
    assertEquals(ShaderType.EMISSION, obj3d.material.shaderType)
  }

  @Test
  fun stickerRepositoryCategoriesFavoritesPngSvgAnd3dExportWork() {
    assertEquals(16, StickerCategory.entries.size)
    assertTrue(StickerRepository.builtInCatalog.size >= 30)

    val searchHit = StickerRepository.searchCatalog(null, "flame", favoritesOnly = false, favoriteIds = emptySet())
    assertTrue(searchHit.any { it.id == "fire_flame" })

    val favs1 = StickerRepository.toggleFavorite(context, "fire_flame")
    assertTrue("fire_flame" in favs1)
    assertTrue("fire_flame" in StickerRepository.getFavorites(context))

    // Verify PNG ARGB alpha preservation
    val tmpPng = File(context.cacheDir, "test_alpha_sticker.png")
    val srcBmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply {
      eraseColor(AndroidColor.TRANSPARENT)
      val c = Canvas(this)
      val p = android.graphics.Paint().apply { color = AndroidColor.CYAN }
      c.drawCircle(32f, 32f, 16f, p)
    }
    FileOutputStream(tmpPng).use { srcBmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    srcBmp.recycle()

    val decodedPng = StickerRepository.decodeImportedStickerBitmap(tmpPng.absolutePath, 0f, 128)
    assertNotNull(decodedPng)
    assertEquals(0, AndroidColor.alpha(decodedPng!!.getPixel(0, 0)))
    assertTrue(AndroidColor.alpha(decodedPng.getPixel(32, 32)) > 200)

    // Verify SVG XML rasterization
    val tmpSvg = File(context.cacheDir, "test_star_sticker.svg")
    tmpSvg.writeText(
      """
      <svg viewBox="0 0 24 24">
        <circle cx="12" cy="12" r="9" fill="#FF6D00" />
      </svg>
      """.trimIndent()
    )
    val decodedSvg = StickerRepository.decodeImportedStickerBitmap(tmpSvg.absolutePath, 0f, 128)
    assertNotNull(decodedSvg)
    assertEquals(0, AndroidColor.alpha(decodedSvg!!.getPixel(2, 2)))
    assertTrue(AndroidColor.alpha(decodedSvg.getPixel(64, 64)) > 200)

    // Verify built-in animated frame sprite & 3D scene object creation
    val layer = StickerLayer(name = "Flame Badge", builtinId = "fire_flame", isAnimated = true)
    val sprite = StickerRepository.renderStickerSpriteBitmap(layer, animTimeSec = 0.6f, sizePx = 128)
    assertNotNull(sprite)
    val stickerObj = StickerRepository.build3dStickerSceneObject(layer)
    assertEquals(ObjectType.MESH, stickerObj.type)
    assertNotNull(stickerObj.mesh)
    assertTrue(stickerObj.material.doubleSided)
  }

  @Test
  fun colorGradingLutParsingGradingAndJsonRoundtripWork() {
    val cubeText = """
      TITLE "Warm Test"
      LUT_3D_SIZE 2
      0.0 0.0 0.0
      1.0 0.2 0.2
      0.0 1.0 0.0
      1.0 1.0 0.2
      0.0 0.0 1.0
      1.0 0.2 1.0
      0.0 1.0 1.0
      1.0 1.0 1.0
    """.trimIndent()
    val lut = ColorGradingEngine.parseCubeLut(cubeText, "Warm Test")
    assertNotNull(lut)
    assertEquals(2, lut!!.size)
    assertEquals(24, lut.table.size)

    val settings = ColorGradingSettings(
      enabled = true,
      presetName = "Studio Warm",
      exposure = 0.65f,
      contrast = 1.2f,
      temperature = 0.25f,
      lutName = lut.title,
      lutIntensity = 0.8f,
      activeLut = lut
    )
    val out = FloatArray(3)
    ColorGradingEngine.gradeRgb(0.4f, 0.4f, 0.4f, settings, out)
    assertTrue("Positive exposure and warm temperature must brighten red channel (> 0.5)", out[0] > 0.5f)

    val restored = ColorGradingEngine.fromJson(ColorGradingEngine.toJson(settings))
    assertTrue(restored.enabled)
    assertEquals(0.65f, restored.exposure, 1e-3f)
    assertEquals(lut.size, restored.activeLut?.size)

    val src = Bitmap.createBitmap(40, 40, Bitmap.Config.ARGB_8888).apply { eraseColor(AndroidColor.rgb(90, 90, 90)) }
    val graded = ColorGradingEngine.applyToBitmap(src, settings, splitRatio = 1f)
    assertTrue(AndroidColor.red(graded.getPixel(20, 20)) > AndroidColor.red(src.getPixel(20, 20)))
    src.recycle()
    graded.recycle()
  }

  @Test
  fun videoEditorMultiTrackCompositeGradingAndJsonRoundtripWork() {
    val engine = VideoEditorEngine()
    engine.addSceneCaptureClip("Main 3D Shot", 4f)
    engine.addTextLayerClip(TextLayer(name = "Overlay Title", text = "LIVE TEST", startTimeSec = 0f, endTimeSec = 4f))
    engine.addStickerLayerClip(StickerLayer(name = "Star", builtinId = "star_burst", startTimeSec = 0f, endTimeSec = 4f))
    engine.addClip(
      TimelineClip(
        name = "Audio Bed",
        trackType = VideoTrackType.AUDIO,
        startTimeSec = 0f,
        durationSec = 4f
      )
    )
    assertEquals(4, engine.state.clips.size)

    engine.setPlayhead(1.0f)
    val frame = engine.renderCompositeFrameBitmap(
      timeSec = 1.0f,
      width = 160,
      height = 90,
      sceneObjects = listOf(
        SceneObject("c1", "Cube", ObjectType.MESH, mesh = Primitives.createCube(), material = PbrMaterial())
      ),
      camera = Camera3D(),
      worldSettings = WorldSettings(colorGrading = ColorGradingSettings(enabled = true, contrast = 1.25f)),
      context = context
    )
    assertEquals(160, frame.width)
    assertEquals(90, frame.height)
    frame.recycle()

    val json = engine.toJsonString()
    val restored = VideoEditorEngine()
    assertTrue(restored.loadFromJsonString(json))
    assertEquals(4, restored.state.clips.size)
    assertTrue(restored.state.clips.any { it.trackType == VideoTrackType.TEXT && it.textLayer != null })
    assertTrue(restored.state.clips.any { it.trackType == VideoTrackType.STICKER && it.stickerLayer != null })
    assertTrue(restored.state.clips.any { it.trackType == VideoTrackType.AUDIO })
  }

  @Test
  fun dayAndNightEnvironmentPresetsProduceDistinctSkyAndSceneLuminance() {
    val objs = listOf(
      SceneObject("s1", "Sphere", ObjectType.MESH, mesh = Primitives.createUvSphere(1f, 16, 32), material = PbrMaterial())
    )
    val dayWorld = WorldSettings(
      timeOfDayHours = 13.5f,
      skyMode = SkyMode.DAY_SKY,
      sunElevationDeg = 60f,
      sunIntensity = 1.4f,
      worldBrightness = 1.15f,
      ambientIntensity = 0.42f
    )
    val nightWorld = WorldSettings(
      timeOfDayHours = 23.0f,
      skyMode = SkyMode.NIGHT_SKY,
      sunElevationDeg = -20f,
      sunIntensity = 0.08f,
      moonVisible = true,
      starBrightness = 1.0f,
      worldBrightness = 0.45f,
      ambientIntensity = 0.12f
    )

    val dayBmp = VfxRenderEngine.renderSceneToBitmap(objs, Camera3D(), dayWorld, 120, 90)!!
    val nightBmp = VfxRenderEngine.renderSceneToBitmap(objs, Camera3D(), nightWorld, 120, 90)!!

    fun avgLum(b: Bitmap): Double {
      val px = IntArray(b.width * b.height)
      b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
      return px.map { c ->
        0.2126 * AndroidColor.red(c) + 0.7152 * AndroidColor.green(c) + 0.0722 * AndroidColor.blue(c)
      }.average()
    }

    val dayL = avgLum(dayBmp)
    val nightL = avgLum(nightBmp)
    dayBmp.recycle()
    nightBmp.recycle()
    assertTrue("Day render luminance ($dayL) must exceed Night render luminance ($nightL)", dayL > nightL + 20.0)
  }

  @Test
  fun fullProjectSaveAndReloadPreservesAllStudioData() = runBlocking {
    val vm = StudioViewModel()
    vm.addSceneLight(LightType.SPOT, "Key Spot")
    val spotId = vm.selectedObjectId.value!!
    vm.updateSceneLight(spotId) { obj, l ->
      obj.copy(light = l.copy(spotAngle = 33f, range = 42f, shadowSoftness = 0.75f, areaSize = 3.5f))
    }
    vm.updateWorldSettings(
      vm.worldSettings.value.copy(
        antiAliasingMode = AntiAliasingMode.SSAA_4X,
        shadowQualityLevel = 4,
        textureQualityLevel = 3,
        reflectionQualityLevel = 2,
        aoQualityLevel = 2,
        renderResolutionPreset = RenderResolutionPreset.UHD_4K,
        geometryDetailLevel = 3,
        defaultSubdivisionLevel = 2,
        lightingQualityLevel = 3,
        previewQualityLevel = 2,
        finalRenderQualityTier = VfxQualityTier.PHOTOREALISTIC_FINAL,
        timeOfDayHours = 18.2f,
        skyMode = SkyMode.AUTO_TIME,
        fogDensityOverride = 0.35f,
        colorGrading = ColorGradingSettings(enabled = true, presetName = "Noir Test", contrast = 1.3f)
      )
    )
    vm.upsertTextLayer(TextLayer(name = "Saved Title", text = "SAVED TITLE"))
    vm.upsertStickerLayer(StickerLayer(name = "Saved Sticker", builtinId = "sym_crown"))
    vm.videoEditorEngine.addSceneCaptureClip("Saved Video Shot", 3.5f)

    val res = ProjectRepository.saveProject(
      context = context,
      projectName = "Full_Studio_Upgrade_Project",
      objects = vm.objects.value,
      selectedObjectId = vm.selectedObjectId.value,
      worldSettings = vm.worldSettings.value,
      camera = vm.camera,
      armature = vm.armature.value,
      sceneCameras = vm.sceneCameras.value,
      activeCameraId = vm.activeCameraId.value,
      textLayers = vm.textLayers.value,
      stickerLayers = vm.stickerLayers.value,
      videoEditorJson = vm.videoEditorEngine.toJsonString()
    )
    assertTrue("Full project save failed: ${res.exceptionOrNull()}", res.isSuccess)

    val saved = ProjectRepository.listProjects(context).first { it.projectName.contains("Full_Studio_Upgrade_Project") }
    val loaded = ProjectRepository.loadProject(context, saved.fileName).getOrThrow()

    assertEquals(AntiAliasingMode.SSAA_4X, loaded.worldSettings.antiAliasingMode)
    assertEquals(4, loaded.worldSettings.shadowQualityLevel)
    assertEquals(RenderResolutionPreset.UHD_4K, loaded.worldSettings.renderResolutionPreset)
    assertEquals(VfxQualityTier.PHOTOREALISTIC_FINAL, loaded.worldSettings.finalRenderQualityTier)
    assertEquals(SkyMode.AUTO_TIME, loaded.worldSettings.skyMode)
    assertTrue(loaded.worldSettings.colorGrading.enabled)
    assertEquals("Noir Test", loaded.worldSettings.colorGrading.presetName)

    val loadedSpot = loaded.objects.firstOrNull { it.name == "Key Spot" }?.light
    assertNotNull(loadedSpot)
    assertEquals(33f, loadedSpot!!.spotAngle, 0.5f)
    assertEquals(42f, loadedSpot.range, 0.5f)

    assertTrue(loaded.textLayers.any { it.text == "SAVED TITLE" })
    assertTrue(loaded.stickerLayers.any { it.builtinId == "sym_crown" })
    assertFalse(loaded.videoEditorJson.isNullOrBlank())
  }

  @Test
  fun homeScreenExposesAllNewStudiosInCompactLayout() {
    val vm = StudioViewModel()
    var openedText = false
    var openedSticker = false
    var openedGrading = false
    var openedEnv = false

    composeRule.setContent {
      MyApplicationTheme {
        Box(modifier = Modifier.size(width = 390.dp, height = 820.dp)) {
          HomeScreen(
            viewModel = vm,
            onOpenStudio = {},
            onOpenVideoEditor = {},
            onOpenGameDev = {},
            onOpenTextStudio = { openedText = true },
            onOpenStickerStudio = { openedSticker = true },
            onOpenColorGrading = { openedGrading = true },
            onOpenEnvironmentStudio = { openedEnv = true }
          )
        }
      }
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("btn_home_text_studio").performScrollTo().assertIsDisplayed().performClick()
    composeRule.onNodeWithTag("btn_home_sticker_studio").performScrollTo().assertIsDisplayed().performClick()
    composeRule.onNodeWithTag("btn_home_color_grading").performScrollTo().assertIsDisplayed().performClick()
    composeRule.onNodeWithTag("btn_home_environment_studio").performScrollTo().assertIsDisplayed().performClick()
    composeRule.waitForIdle()

    assertTrue(openedText)
    assertTrue(openedSticker)
    assertTrue(openedGrading)
    assertTrue(openedEnv)
  }

  @Test
  fun topHeaderStudioMenuExposesEnvironmentAndStudiosInLandscape() {
    var menuEnvClicked = false
    composeRule.setContent {
      MyApplicationTheme {
        Box(modifier = Modifier.size(width = 840.dp, height = 400.dp)) {
          TopHeaderBar(
            currentWorkspace = WorkspaceTab.LAYOUT,
            onSelectWorkspace = {},
            currentMode = ObjectMode.OBJECT,
            onSelectMode = {},
            selectionMode = SelectionMode.FACE,
            onSelectSelectionMode = {},
            shadingMode = ShadingMode.SOLID,
            onSelectShadingMode = {},
            onFileMenuAction = {},
            onAddPrimitive = {},
            onUndo = {},
            onRedo = {},
            canUndo = false,
            canRedo = false,
            onToggleProperties = {},
            isPropertiesOpen = false,
            onOpenEnvironmentStudio = { menuEnvClicked = true }
          )
        }
      }
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("menu_studio").assertIsDisplayed().performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("menu_studio_environment").assertExists().performScrollTo().performClick()
    composeRule.waitForIdle()
    assertTrue(menuEnvClicked)
  }

  @Test
  fun textStudioUiIsVisibleAndInteractive() {
    val vm = StudioViewModel()
    composeRule.setContent {
      MyApplicationTheme {
        Box(modifier = Modifier.size(width = 400.dp, height = 820.dp)) {
          TextStudioScreen(viewModel = vm, onBack = {})
        }
      }
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("btn_text_studio_back").assertIsDisplayed().assertHeightIsAtLeast(32.dp)
    composeRule.onNodeWithTag("btn_text_add_layer").assertIsDisplayed().performClick()
    composeRule.onNodeWithTag("btn_text_send_3d").assertIsDisplayed()
    composeRule.onNodeWithTag("btn_text_send_video").assertIsDisplayed()
  }

  @Test
  fun stickerStudioUiIsVisibleAndInteractive() {
    val vm = StudioViewModel()
    composeRule.setContent {
      MyApplicationTheme {
        Box(modifier = Modifier.size(width = 400.dp, height = 820.dp)) {
          StickerStudioScreen(viewModel = vm, onBack = {})
        }
      }
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("btn_sticker_studio_back").assertIsDisplayed()
    composeRule.onNodeWithTag("btn_sticker_import_photo").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("sticker_tile_3d_orb").performScrollTo().assertIsDisplayed().performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("btn_sticker_send_3d").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("btn_sticker_send_video").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun videoEditorColorGradingAndEnvironmentUiAreVisibleInLandscape() {
    val vm = StudioViewModel()
    val activeUi = androidx.compose.runtime.mutableStateOf("video")
    composeRule.setContent {
      MyApplicationTheme {
        Box(modifier = Modifier.size(width = 840.dp, height = 420.dp)) {
          when (activeUi.value) {
            "video" -> VideoEditorScreen(viewModel = vm, onBack = {})
            "grading" -> ColorGradingScreen(viewModel = vm, onBack = {})
            else -> EnvironmentStudioScreen(viewModel = vm, onBack = {})
          }
        }
      }
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("btn_video_back").assertIsDisplayed()
    composeRule.onNodeWithTag("btn_export_mp4").assertIsDisplayed()
    composeRule.onNodeWithTag("btn_video_color_grade").assertIsDisplayed()
    composeRule.onNodeWithTag("btn_video_add_3d_shot").performScrollTo().assertIsDisplayed()

    composeRule.runOnUiThread { activeUi.value = "grading" }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("btn_grading_back").assertIsDisplayed()
    composeRule.onNodeWithTag("btn_import_cube_lut").assertIsDisplayed()
    composeRule.onNodeWithTag("btn_grading_reset").assertIsDisplayed()

    composeRule.runOnUiThread { activeUi.value = "env" }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("btn_env_back").assertIsDisplayed()
    composeRule.onNodeWithTag("btn_env_apply_3d").assertIsDisplayed()
    composeRule.onNodeWithTag("env_preset_night").performScrollTo().assertIsDisplayed().performClick()
    composeRule.waitForIdle()
    assertEquals(SkyMode.NIGHT_SKY, vm.worldSettings.value.skyMode)
  }

  @Test
  fun graphicsSettingsExposeQualityAndAntiAliasingControls() {
    val vm = StudioViewModel()
    composeRule.setContent {
      MyApplicationTheme {
        Box(modifier = Modifier.size(width = 400.dp, height = 820.dp)) {
          SettingsDialog(viewModel = vm, initialTab = SettingsTab.GRAPHICS, onDismiss = {})
        }
      }
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("settings_quality_ultra").performScrollTo().assertIsDisplayed().performClick()
    composeRule.onNodeWithTag("settings_aa_ssaa_4x").performScrollTo().assertIsDisplayed().performClick()
    composeRule.waitForIdle()
    assertEquals(AntiAliasingMode.SSAA_4X, vm.worldSettings.value.antiAliasingMode)
  }
}
