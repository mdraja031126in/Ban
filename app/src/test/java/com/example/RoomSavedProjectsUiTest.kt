package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.database.AppDatabase
import com.example.database.DatabaseModule
import com.example.database.LocalStorageRepository
import com.example.database.ProjectMetadataEntity
import com.example.engine.AppThemeMode
import com.example.io.SavedProjectSummary
import com.example.ui.components.RoomSavedProjectsPanel
import com.example.ui.screens.HomeScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.viewmodel.StudioViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RoomSavedProjectsUiTest {

  @get:Rule
  val composeRule = createComposeRule()

  private val testDispatcher = UnconfinedTestDispatcher()
  private lateinit var context: Context
  private lateinit var db: AppDatabase
  private lateinit var repo: LocalStorageRepository

  @Before
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
    context = ApplicationProvider.getApplicationContext()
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
    Dispatchers.resetMain()
  }

  @Test
  fun viewModelReactsToRoomProjectsSavePinLoadAndDelete() = runBlocking {
    val vm = StudioViewModel()
    vm.refreshSavedProjects(context)

    vm.saveProject(context, "Mars_Rover")
    // Allow Dispatchers.IO coroutine + Room invalidation tracker to emit
    var attempts = 0
    while (vm.roomProjects.value.none { it.projectName == "Mars_Rover" } && attempts < 40) {
      delay(50)
      attempts++
    }
    val savedEntity = vm.roomProjects.value.firstOrNull { it.projectName == "Mars_Rover" }
    assertNotNull("Saved 3D project should appear in ViewModel roomProjects StateFlow", savedEntity)

    // Pin toggle should persist to Room and update StateFlow
    vm.toggleProjectPinned(context, savedEntity!!.fileName, true)
    attempts = 0
    while (vm.roomProjects.value.firstOrNull { it.fileName == savedEntity.fileName }?.isPinned != true && attempts < 40) {
      delay(50)
      attempts++
    }
    assertTrue(vm.roomProjects.value.first { it.fileName == savedEntity.fileName }.isPinned)

    // Load project back into ViewModel
    var loadedCallbackCalled = false
    vm.createProjectFromTemplate("Temp_Scene", "Empty Scene")
    vm.loadProject(context, savedEntity.fileName) {
      loadedCallbackCalled = true
    }
    attempts = 0
    while (!loadedCallbackCalled && attempts < 40) {
      delay(50)
      attempts++
    }
    assertTrue("loadProject should invoke onLoaded callback", loadedCallbackCalled)
    assertEquals("Mars_Rover", vm.currentProjectName.value)

    // Delete project should remove from both disk and Room DB
    vm.deleteSavedProject(context, savedEntity.fileName)
    attempts = 0
    while (vm.roomProjects.value.any { it.fileName == savedEntity.fileName } && attempts < 40) {
      delay(50)
      attempts++
    }
    assertFalse(
      "Deleted project should no longer exist in Room StateFlow",
      vm.roomProjects.value.any { it.fileName == savedEntity.fileName }
    )
  }

  @Test
  fun roomSavedProjectsPanelSelectFilterPinAndConfirmedDelete() {
    val projects = listOf(
      ProjectMetadataEntity(
        fileName = "orbital_station.in3d.json",
        projectName = "Orbital Station",
        objectCount = 18,
        totalFaces = 9600,
        modifiedAt = 1_700_000_200_000L,
        vfxQualityTier = "ULTRA",
        isPinned = true
      ),
      ProjectMetadataEntity(
        fileName = "low_poly_hut.in3d.json",
        projectName = "Low Poly Hut",
        objectCount = 4,
        totalFaces = 420,
        modifiedAt = 1_700_000_100_000L,
        vfxQualityTier = "LOW",
        isPinned = false
      )
    )

    var selected: ProjectMetadataEntity? = null
    var deleted: ProjectMetadataEntity? = null
    var pinnedToggled: ProjectMetadataEntity? = null

    composeRule.setContent {
      MyApplicationTheme(appThemeMode = AppThemeMode.MONOCHROME) {
        RoomSavedProjectsPanel(
          projects = projects,
          onSelectProject = { selected = it },
          onDeleteProject = { deleted = it },
          onTogglePin = { pinnedToggled = it },
          selectedFileName = "orbital_station.in3d.json"
        )
      }
    }

    composeRule.onNodeWithTag("room_saved_projects_panel").assertIsDisplayed()
    composeRule.onNodeWithTag("room_project_item_orbital_station.in3d.json").assertIsDisplayed()
    composeRule.onNodeWithTag("room_projects_list")
      .performScrollToNode(hasTestTag("room_project_item_low_poly_hut.in3d.json"))
    composeRule.onNodeWithTag("room_project_item_low_poly_hut.in3d.json").assertIsDisplayed()

    // Select item
    composeRule.onNodeWithTag("room_projects_list")
      .performScrollToNode(hasTestTag("room_project_item_orbital_station.in3d.json"))
    composeRule.onNodeWithTag("room_project_item_orbital_station.in3d.json").performClick()
    assertEquals("orbital_station.in3d.json", selected?.fileName)

    // Pin item
    composeRule.onNodeWithTag("room_projects_list")
      .performScrollToNode(hasTestTag("room_project_item_low_poly_hut.in3d.json"))
    composeRule.onNodeWithTag("btn_pin_project_low_poly_hut.in3d.json").performClick()
    assertEquals("low_poly_hut.in3d.json", pinnedToggled?.fileName)

    // Filter by Pinned
    composeRule.onNodeWithTag("chip_room_filter_pinned").performClick()
    composeRule.onNodeWithTag("room_project_item_orbital_station.in3d.json").assertIsDisplayed()
    composeRule.onNodeWithTag("room_project_item_low_poly_hut.in3d.json").assertDoesNotExist()

    // Reset filter to All, then delete Low Poly Hut via confirmation dialog
    composeRule.onNodeWithTag("chip_room_filter_all").performClick()
    composeRule.onNodeWithTag("room_projects_list")
      .performScrollToNode(hasTestTag("room_project_item_low_poly_hut.in3d.json"))
    composeRule.onNodeWithTag("btn_delete_project_low_poly_hut.in3d.json").performClick()
    composeRule.onNodeWithTag("dialog_confirm_delete_project").assertIsDisplayed()
    composeRule.onNodeWithTag("btn_confirm_delete_project").performClick()
    assertEquals("low_poly_hut.in3d.json", deleted?.fileName)

    // Search filter
    composeRule.onNodeWithTag("room_projects_search").performTextInput("Orbital")
    composeRule.onNodeWithTag("room_project_item_orbital_station.in3d.json").assertIsDisplayed()
  }

  @Test
  fun homeScreenRendersRoomProjectsAndDeletesFromRoom() = runBlocking {
    repo.saveProjectMetadata(
      summary = SavedProjectSummary(
        fileName = "cyber_car.in3d.json",
        projectName = "Cyber Car",
        objectCount = 12,
        totalFaces = 3200,
        modifiedAt = 1_700_000_500_000L
      ),
      vfxQualityTier = "HIGH"
    )

    val vm = StudioViewModel()
    composeRule.setContent {
      MyApplicationTheme(appThemeMode = AppThemeMode.MONOCHROME) {
        HomeScreen(
          viewModel = vm,
          onOpenStudio = {}
        )
      }
    }

    composeRule.waitUntil(timeoutMillis = 5000L) {
      vm.roomProjects.value.any { it.fileName == "cyber_car.in3d.json" }
    }
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("room_saved_projects_panel").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithText("Cyber Car").performScrollTo().assertIsDisplayed()

    composeRule.onNodeWithTag("btn_delete_project_cyber_car.in3d.json").performScrollTo().performClick()
    composeRule.onNodeWithTag("dialog_confirm_delete_project").assertIsDisplayed()
    composeRule.onNodeWithTag("btn_confirm_delete_project").performClick()

    composeRule.waitUntil(timeoutMillis = 5000L) {
      vm.roomProjects.value.none { it.fileName == "cyber_car.in3d.json" }
    }
    assertTrue(repo.getProjectByFileName("cyber_car.in3d.json") == null)
  }
}
