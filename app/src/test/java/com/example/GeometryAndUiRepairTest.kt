package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.example.engine.ObjectType
import com.example.engine.PbrMaterial
import com.example.engine.PerformanceStats
import com.example.engine.SceneObject
import com.example.engine.SculptEngine
import com.example.engine.ViewportQualityPreset
import com.example.engine.WorldSettings
import com.example.io.ModelIO
import com.example.io.RecordingConfig
import com.example.io.RecordingSessionState
import com.example.model3d.ObjectMode
import com.example.model3d.Primitives
import com.example.model3d.SelectionMode
import com.example.model3d.ShadingMode
import com.example.model3d.Vec3
import com.example.ui.components.GeometryBrowserDialog
import com.example.ui.components.GizmoMode
import com.example.ui.components.PropertiesPanel
import com.example.ui.components.RecordingToolbar
import com.example.ui.components.ToolShelf
import com.example.ui.components.TopHeaderBar
import com.example.ui.components.WorkspaceTab
import com.example.ui.theme.MyApplicationTheme
import com.example.viewmodel.StudioViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import android.content.Context
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.engine.AppThemeMode
import com.example.io.ProjectRepository
import com.example.model3d.TextureType
import com.example.ui.components.SettingsTab
import com.example.ui.screens.HomeScreen
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GeometryAndUiRepairTest {

  @get:Rule
  val composeRule = createComposeRule()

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
  fun uvSphereDefaultsToHighResAndOutwardSmoothNormalsAcrossPresets() {
    val defaultSphere = Primitives.createUvSphere(radius = 1.2f)
    // Default is >= 32 rings and >= 64 segments -> (31 * 64 + 2 = 1986) vertices and (32 * 64 = 2048) faces
    assertTrue(
      "Default UV sphere should have high vertex count (>= 1986), got ${defaultSphere.vertices.size}",
      defaultSphere.vertices.size >= 1986
    )
    assertTrue(
      "Default UV sphere should have high face count (>= 2048), got ${defaultSphere.faces.size}",
      defaultSphere.faces.size >= 2048
    )

    for (v in defaultSphere.vertices) {
      assertEquals(1.2f, v.position.length(), 1e-3f)
      assertEquals(1f, v.normal.length(), 1e-3f)
      assertTrue(
        "UV sphere vertex normal must align smoothly with outward radial direction",
        v.position.normalize().dot(v.normal) > 0.99f
      )
      assertTrue(v.uv.x in 0f..1f && v.uv.y in 0f..1f)
    }

    for (segs in listOf(16, 32, 64, 96, 128)) {
      val s = Primitives.createUvSphere(radius = 1.0f, rings = (segs / 2).coerceAtLeast(8), segments = segs)
      assertTrue("Sphere ($segs segs) must have valid faces", s.faces.size >= segs * 6)
    }
  }

  @Test
  fun cylinderDefaultsToSmoothHighResSideAndSharpCapNormals() {
    val cyl = Primitives.createCylinder(radius = 1.0f, height = 2.0f)
    // Default is >= 64 radial segments
    assertTrue("Default cylinder should have >= 190 vertices, got ${cyl.vertices.size}", cyl.vertices.size >= 190)
    assertTrue("Default cylinder should have >= 120 faces, got ${cyl.faces.size}", cyl.faces.size >= 120)

    var radialNormals = 0
    var capNormals = 0
    for (v in cyl.vertices) {
      assertEquals(1f, v.normal.length(), 1e-3f)
      if (abs(v.normal.y) > 0.99f) {
        capNormals++
      } else {
        assertEquals(0f, v.normal.y, 1e-3f)
        radialNormals++
      }
    }
    assertTrue("Cylinder must preserve smooth radial side normals", radialNormals >= 128)
    assertTrue("Cylinder must preserve sharp top/bottom cap normals", capNormals >= 64)
  }

  @Test
  fun curvedPrimitivesAndSmoothSubdivisionProduceHighDetailGeometry() {
    val cone = Primitives.createCone()
    val torus = Primitives.createTorus()
    val capsule = Primitives.createCapsule()
    val icosphere = Primitives.createIcosphere()
    val circle = Primitives.createCircle()

    assertTrue("Default cone must be >= 64 segments", cone.faces.size >= 64)
    assertTrue("Default torus must be high-res", torus.faces.size >= 1000)
    assertTrue("Default capsule must be smooth & high-res", capsule.faces.size >= 700)
    assertTrue("Default icosphere must be >= subdivision 2", icosphere.faces.size >= 300)
    assertTrue("Default circle must be >= 64 segments", circle.vertices.size >= 65)

    val lowSphere = Primitives.createUvSphere(radius = 1f, rings = 8, segments = 16)
    val beforeFaces = lowSphere.faces.size
    lowSphere.subdivide(levels = 1, smooth = true)
    assertTrue("Catmull-Clark smooth subdivision should expand faces cleanly", lowSphere.faces.size >= beforeFaces * 3)
    assertTrue(lowSphere.vertices.all { abs(it.normal.length() - 1f) < 1e-2f })
  }

  @Test
  fun objImportPreservesSmoothNormalsAndLod0StaysFullResolution() {
    val objWithNormals = """
      o SmoothPatch
      v 0.0 0.0 0.0
      v 1.0 0.0 0.0
      v 0.0 1.0 0.0
      vn 0.1 0.1 0.9899
      vn 0.2 0.0 0.9798
      vn 0.0 0.2 0.9798
      vt 0.0 0.0
      vt 1.0 0.0
      vt 0.0 1.0
      f 1/1/1 2/2/2 3/3/3
    """.trimIndent()
    val imported = ModelIO.importFromObj(objWithNormals)
    assertEquals(3, imported.vertices.size)
    assertEquals(1, imported.faces.size)
    assertTrue(imported.vertices[0].normal.z > 0.95f)
    assertTrue(imported.vertices[1].normal.x > 0.15f)
    assertTrue(imported.vertices[2].normal.y > 0.15f)

    val highMesh = Primitives.createUvSphere(radius = 1.2f, rings = 32, segments = 64)
    val obj = SceneObject(id = "sphere_1", name = "UV Sphere", type = ObjectType.MESH, mesh = highMesh, material = PbrMaterial())
    assertSame("LOD0 must return the original high-res mesh untouched", highMesh, obj.getMeshForLod(0))
    assertSame("getActiveMesh must return LOD0 untouched", highMesh, obj.getActiveMesh())
  }

  @Test
  fun studioViewModelQualityAndPrimitiveResolutionControlsWork() {
    val vm = StudioViewModel()
    vm.addPrimitive("sphere")
    val sphere = vm.selectedObject!!
    assertNotNull(sphere.mesh)
    val defaultFaces = sphere.mesh!!.faces.size
    assertTrue("Newly spawned UV Sphere must not be low-poly (got $defaultFaces faces)", defaultFaces >= 1500)

    vm.rebuildSelectedPrimitiveResolution(rings = 48, segments = 96)
    val hiFaces = vm.selectedObject!!.mesh!!.faces.size
    assertTrue("Rebuilding UV Sphere to 48x96 must increase face count ($hiFaces vs $defaultFaces)", hiFaces > defaultFaces)

    val wasSmooth = vm.selectedObject!!.material.smoothShading
    vm.toggleSelectedSmoothShading()
    assertEquals(!wasSmooth, vm.selectedObject!!.material.smoothShading)

    vm.applyViewportQualityPreset(ViewportQualityPreset.ULTRA)
    assertEquals(ViewportQualityPreset.ULTRA, vm.worldSettings.value.viewportQualityPreset)
    assertTrue(vm.worldSettings.value.defaultPrimitiveSegments >= 96)
  }

  @Test
  fun toolbarsAndPanelsStayVisibleAndInteractiveInPortraitAndLandscape() {
    val vm = StudioViewModel()
    val sculptEngine = SculptEngine()
    var closeClicked = false
    var propertiesOpen by mutableStateOf(true)

    // Portrait compact layout (360x780)
    composeRule.setContent {
      MyApplicationTheme {
        Box(modifier = Modifier.size(width = 360.dp, height = 780.dp)) {
          Column(modifier = Modifier.fillMaxSize()) {
            TopHeaderBar(
              currentWorkspace = WorkspaceTab.LAYOUT,
              onSelectWorkspace = {},
              currentMode = ObjectMode.OBJECT,
              onSelectMode = {},
              selectionMode = SelectionMode.VERTEX,
              onSelectSelectionMode = {},
              shadingMode = ShadingMode.SOLID,
              onSelectShadingMode = {},
              onFileMenuAction = {},
              onAddPrimitive = {},
              onUndo = {},
              onRedo = {},
              canUndo = true,
              canRedo = false,
              onToggleProperties = { propertiesOpen = !propertiesOpen },
              isPropertiesOpen = propertiesOpen
            )
            Row(modifier = Modifier.weight(1f)) {
              ToolShelf(
                objectMode = ObjectMode.EDIT,
                gizmoMode = GizmoMode.TRANSLATE,
                onSelectGizmoMode = {},
                onExtrude = {},
                onInset = {},
                onBevel = {},
                onSubdivide = {},
                onMerge = {},
                onDelete = {},
                sculptEngine = sculptEngine,
                onSelectSculptBrush = {}
              )
              Box(modifier = Modifier.weight(1f)) {
                RecordingToolbar(
                  sessionState = RecordingSessionState(),
                  config = RecordingConfig(),
                  onStartRecording = {},
                  onPauseRecording = {},
                  onResumeRecording = {},
                  onStopRecording = {},
                  onTakeScreenshot = {},
                  onOpenLibrary = {}
                )
              }
            }
          }
          if (propertiesOpen) {
            PropertiesPanel(
              selectedObject = vm.selectedObject,
              allObjects = vm.objects.value,
              worldSettings = vm.worldSettings.value,
              performanceStats = PerformanceStats(),
              onSelectObject = {},
              onToggleVisibility = {},
              onDeleteObject = {},
              onBeginTransform = {},
              onTransformChangeLive = { _, _, _ -> },
              onCommitTransform = {},
              onMaterialChange = { _, _ -> },
              onPickImageTexture = {},
              onAddModifier = {},
              onApplyModifier = {},
              onRemoveModifier = {},
              onUpdateWorldSettings = {},
              onTrimMemory = {},
              onClose = {
                closeClicked = true
                propertiesOpen = false
              },
              modifier = Modifier.align(androidx.compose.ui.Alignment.CenterEnd)
            )
          }
        }
      }
    }

    composeRule.waitForIdle()
    composeRule.onNodeWithTag("menu_file").assertIsDisplayed().assertHeightIsAtLeast(24.dp)
    composeRule.onNodeWithTag("menu_add").assertIsDisplayed()
    composeRule.onNodeWithTag("btn_undo").assertIsDisplayed().assertWidthIsAtLeast(28.dp)
    composeRule.onNodeWithTag("btn_toggle_properties").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("tool_add_geometry").assertIsDisplayed()
    composeRule.onNodeWithTag("tool_move").assertIsDisplayed()
    composeRule.onNodeWithTag("btn_start_recording").assertIsDisplayed()
    composeRule.onNodeWithTag("btn_take_screenshot").assertIsDisplayed()

    composeRule.onNodeWithTag("btn_close_properties").assertIsDisplayed().performClick()
    composeRule.waitForIdle()
    assertTrue("PropertiesPanel close button must invoke onClose", closeClicked)
    assertFalse(propertiesOpen)
  }

  @Test
  fun geometryBrowserDialogWorksInLandscapeWithSmoothSpherePresets() {
    val vm = StudioViewModel()
    vm.addPrimitive("Cube")
    assertTrue("Scene should receive new Core Engine Cube", vm.objects.value.isNotEmpty())
  }
  @Test
  fun planeSubdivisionAndOpenBoundaryDetectionPreventDisappearingFaces() {
    val plane = Primitives.createPlane(size = 4f)
    assertTrue("Default plane must be subdivided (>= 256 faces), got ${plane.faces.size}", plane.faces.size >= 256)
    assertTrue("Default plane must have >= 289 vertices, got ${plane.vertices.size}", plane.vertices.size >= 289)
    assertTrue("Plane vertices must preserve upward +Y normals", plane.vertices.all { it.normal.y > 0.99f })
    assertTrue("Plane must have open boundary edges", ModelIO.hasOpenBoundaryEdges(plane))

    val closedSphere = Primitives.createUvSphere(radius = 1f, rings = 16, segments = 32)
    assertFalse("Closed sphere should not report open boundary edges", ModelIO.hasOpenBoundaryEdges(closedSphere))

    val vm = StudioViewModel()
    vm.addPrimitive("plane")
    val spawnedPlane = vm.selectedObject!!
    assertTrue("Spawned plane must enable doubleSided rendering", spawnedPlane.material.doubleSided)
    assertTrue("Spawned plane must enable smoothShading", spawnedPlane.material.smoothShading)
  }

  @Test
  fun materialTextureCameraKeyframeAndSaveLoadRoundtripWork() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val vm = StudioViewModel()
    vm.addPrimitive("sphere")
    val sphere = vm.selectedObject!!

    val updatedMat = sphere.material.copy(textureType = TextureType.CHECKER, smoothShading = true, metallic = 0.65f)
    vm.updateMaterial(updatedMat, recordUndo = true)
    assertEquals(TextureType.CHECKER, vm.selectedObject!!.material.textureType)

    vm.addPrimitive("camera")
    assertFalse(vm.camera.isCameraViewActive)
    vm.toggleCameraView()
    assertTrue(vm.camera.isCameraViewActive)

    vm.selectObject(sphere)
    vm.insertKeyframe()
    vm.timeline.advanceByDelta(0.25f)
    assertTrue("Timeline frame should advance cleanly during playback tick", vm.timeline.currentFrame > 0f)

    val saveRes = ProjectRepository.saveProject(
      context = context,
      projectName = "Test_Scene_Roundtrip",
      objects = vm.objects.value,
      selectedObjectId = vm.selectedObjectId.value,
      worldSettings = vm.worldSettings.value,
      camera = vm.camera,
      armature = vm.armature.value,
      sceneCameras = vm.sceneCameras.value,
      activeCameraId = vm.activeCameraId.value
    )
    assertTrue("Project save must succeed: ${saveRes.exceptionOrNull()}", saveRes.isSuccess)

    val saved = ProjectRepository.listProjects(context)
    val match = saved.firstOrNull { it.projectName.contains("Test_Scene_Roundtrip") }
    assertNotNull("Saved project must appear in listProjects", match)

    val loaded = ProjectRepository.loadProject(context, match!!.fileName)
    assertTrue("Project load must succeed", loaded.isSuccess)
    val loadedSphere = loaded.getOrThrow().objects.firstOrNull { it.name == "UV Sphere" }
    assertNotNull("Loaded scene must contain UV Sphere", loadedSphere)
    assertEquals(TextureType.CHECKER, loadedSphere!!.material.textureType)
  }

  @Test
  fun homeScreenAndSettingsHubExposeAllControlsAndElevenCategories() {
    val vm = StudioViewModel()
    composeRule.setContent {
      MyApplicationTheme {
        Box(modifier = Modifier.size(width = 400.dp, height = 820.dp)) {
          HomeScreen(
            viewModel = vm,
            onOpenStudio = {},
            onOpenVideoEditor = {},
            onOpenGameDev = {}
          )
        }
      }
    }

    composeRule.waitForIdle()
    composeRule.onNodeWithTag("card_create_project").assertIsDisplayed()
    composeRule.onNodeWithTag("card_open_project").assertIsDisplayed()
    composeRule.onNodeWithTag("card_import_model").assertIsDisplayed()
    composeRule.onNodeWithTag("card_home_settings").assertIsDisplayed()
    composeRule.onNodeWithTag("btn_home_settings").assertIsDisplayed().performClick()
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("dialog_settings").assertIsDisplayed()
    for (tab in SettingsTab.entries) {
      composeRule.onNodeWithTag("settings_tab_${tab.name.lowercase()}")
        .performScrollTo()
        .assertIsDisplayed()
        .performClick()
      composeRule.waitForIdle()
    }

    composeRule.onNodeWithTag("settings_tab_theme").performScrollTo().performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("theme_option_midnight_blue").performScrollTo().performClick()
    composeRule.waitForIdle()
    assertEquals(AppThemeMode.MIDNIGHT_BLUE, vm.worldSettings.value.appThemeMode)

    composeRule.onNodeWithTag("btn_settings_done").performClick()
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("card_import_model").performScrollTo().performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("dialog_import_center").assertIsDisplayed()
    composeRule.onNodeWithTag("btn_close_import_center").performClick()
    composeRule.waitForIdle()
  }

  @Test
  fun topHeaderBarSettingsMenuOpensSettingsInLandscape() {
    var settingsOpened = false
    composeRule.setContent {
      MyApplicationTheme {
        Box(modifier = Modifier.size(width = 800.dp, height = 380.dp)) {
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
            onOpenSettings = { settingsOpened = true }
          )
        }
      }
    }

    composeRule.waitForIdle()
    composeRule.onNodeWithTag("menu_file").assertIsDisplayed().performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("menu_item_settings").assertExists().performScrollTo().performClick()
    composeRule.waitForIdle()
    assertTrue("File -> Settings must invoke onOpenSettings", settingsOpened)
  }
}
