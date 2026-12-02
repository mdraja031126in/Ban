package com.example

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.database.AppDatabase
import com.example.database.DatabaseModule
import com.example.database.LocalStorageRepository
import com.example.engine.VfxQualityTier
import com.example.engine.WorldSettings
import com.example.io.SavedProjectSummary
import com.example.model3d.HdriPreset
import com.example.model3d.InputControlMode
import com.example.model3d.QualityMode
import com.example.model3d.Text3dBuilder
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RoomDatabaseTest {

  private lateinit var db: AppDatabase
  private lateinit var repo: LocalStorageRepository

  @Before
  fun setup() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    DatabaseModule.setTestInstances(db)
    repo = DatabaseModule.provideLocalStorageRepository(context)
  }

  @After
  fun tearDown() {
    DatabaseModule.setTestInstances(null)
    db.close()
  }

  @Test
  fun testProjectMetadataCrudAndFlow() = runTest {
    val summary = SavedProjectSummary(
      fileName = "cyber_mech.in3d.json",
      projectName = "Cyber Mech",
      objectCount = 14,
      totalFaces = 4820,
      modifiedAt = 1_700_000_000_000L
    )

    repo.saveProjectMetadata(summary, vfxQualityTier = "ULTRA")

    val all = repo.allProjects.first()
    assertEquals(1, all.size)
    assertEquals("Cyber Mech", all.first().projectName)
    assertEquals("ULTRA", all.first().vfxQualityTier)
    assertFalse(all.first().isPinned)

    repo.toggleProjectPinned("cyber_mech.in3d.json", true)
    val updated = repo.getProjectByFileName("cyber_mech.in3d.json")
    assertNotNull(updated)
    assertTrue(updated!!.isPinned)

    val searchHit = repo.searchProjects("Mech").first()
    assertEquals(1, searchHit.size)

    repo.deleteProjectMetadata("cyber_mech.in3d.json")
    assertTrue(repo.allProjects.first().isEmpty())
  }

  @Test
  fun testUserSettingsPersistenceRoundTrip() = runTest {
    val customSettings = WorldSettings(
      backgroundColor = Color(0xFF1F2430),
      ambientIntensity = 0.65f,
      shadowsEnabled = true,
      showGrid = false,
      qualityMode = QualityMode.HIGH,
      hdriPreset = HdriPreset.SUNSET_GOLDEN,
      aoEnabled = true,
      dofEnabled = true,
      dofFocusDistance = 9.5f,
      motionBlurEnabled = true,
      lowMemoryMode = false,
      vfxQualityTier = VfxQualityTier.CINEMATIC,
      showParticlePreviews = false,
      fullscreenMode = false,
      inputControlMode = InputControlMode.KEYBOARD_MOUSE
    )

    repo.saveSettings(customSettings)

    val loaded = repo.getSavedSettings()
    assertNotNull(loaded)
    assertEquals(QualityMode.HIGH, loaded!!.qualityMode)
    assertEquals(VfxQualityTier.CINEMATIC, loaded.vfxQualityTier)
    assertEquals(HdriPreset.SUNSET_GOLDEN, loaded.hdriPreset)
    assertFalse(loaded.showGrid)
    assertFalse(loaded.showParticlePreviews)
    assertEquals(InputControlMode.KEYBOARD_MOUSE, loaded.inputControlMode)
    assertEquals(9.5f, loaded.dofFocusDistance, 0.01f)

    val observed = repo.userSettings.first()
    assertNotNull(observed)
    assertEquals(VfxQualityTier.CINEMATIC, observed!!.vfxQualityTier)
  }

  @Test
  fun testText3dBuilderHolesAndBevel() {
    // Robolectric may not ship full system TTF glyph outlines, so verify safe fallback
    val roboMesh = Text3dBuilder.create3dText("O", depth = 0.4f, bevel = 0.05f)
    assertTrue("create3dText should always produce valid geometry", roboMesh.faces.isNotEmpty())

    // Verify contour hole-bridging & bevel geometry directly on an O-ring polygon
    val outer = listOf(
      com.example.model3d.Vec2(-1f, -1f),
      com.example.model3d.Vec2(1f, -1f),
      com.example.model3d.Vec2(1f, 1f),
      com.example.model3d.Vec2(-1f, 1f)
    )
    val hole = listOf(
      com.example.model3d.Vec2(-0.4f, -0.4f),
      com.example.model3d.Vec2(0.4f, -0.4f),
      com.example.model3d.Vec2(0.4f, 0.4f),
      com.example.model3d.Vec2(-0.4f, 0.4f)
    )
    val meshNoBevel = Text3dBuilder.extrudeContours(listOf(outer, hole), depth = 0.4f, bevel = 0f)
    val meshWithBevel = Text3dBuilder.extrudeContours(listOf(outer, hole), depth = 0.4f, bevel = 0.05f)
    assertTrue(
      "Beveled contour mesh should have more faces than flat extrusion (${meshWithBevel.faces.size} vs ${meshNoBevel.faces.size})",
      meshWithBevel.faces.size > meshNoBevel.faces.size
    )
    val (bMin, bMax) = meshWithBevel.getBounds()
    assertEquals(0.4f, bMax.z - bMin.z, 0.02f)

    // Ensure no cap triangle fills the hollow center (-0.2..0.2 square)
    val vById = meshNoBevel.vertices.associateBy { it.id }
    val frontCapTris = meshNoBevel.faces.filter { f ->
      f.vertexIndices.size == 3 && f.vertexIndices.all { (vById[it]?.position?.z ?: 0f) > 0.1f }
    }
    assertTrue("Front cap should be triangulated", frontCapTris.isNotEmpty())
    assertFalse(
      "No front cap triangle centroid may lie inside the inner hole",
      frontCapTris.any { f ->
        val pts = f.vertexIndices.mapNotNull { vById[it]?.position }
        val cx = pts.sumOf { it.x.toDouble() }.toFloat() / pts.size
        val cy = pts.sumOf { it.y.toDouble() }.toFloat() / pts.size
        kotlin.math.abs(cx) < 0.35f && kotlin.math.abs(cy) < 0.35f
      }
    )
  }
}
