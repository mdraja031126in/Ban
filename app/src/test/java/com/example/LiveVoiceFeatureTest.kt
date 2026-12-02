package com.example

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.ai.LiveToolExecutionLog
import com.example.ai.LiveTranscriptItem
import com.example.ai.LiveVoiceStatus
import com.example.ai.LiveVoiceToolExecutor
import com.example.ai.LiveVoiceTools
import com.example.ai.RegisteredUiAction
import com.example.engine.AppThemeMode
import com.example.engine.SculptBrush
import com.example.model3d.ObjectMode
import com.example.model3d.ShadingMode
import com.example.ui.components.LiveVoiceOverlay
import com.example.ui.components.TopHeaderBar
import com.example.ui.components.WorkspaceTab
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.components.GizmoMode
import com.example.viewmodel.StudioViewModel
import com.google.firebase.ai.type.FunctionCallPart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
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
class LiveVoiceFeatureTest {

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
  fun liveVoiceToolsExposeExpectedDeclarationsAndColorResolution() {
    assertNotNull(LiveVoiceTools.studioTool)
    assertNotNull(LiveVoiceTools.selectToolDeclaration)
    assertNotNull(LiveVoiceTools.createShapeDeclaration)
    assertNotNull(LiveVoiceTools.setObjectColorDeclaration)
    assertNotNull(LiveVoiceTools.clickUiElementDeclaration)

    val white = LiveVoiceToolExecutor.resolveVoiceColor("white")
    assertNotNull(white)
    assertEquals(Color(0xFFFFFFFF), white!!.first)
    assertEquals("#FFFFFF", white.second)

    val shortHex = LiveVoiceToolExecutor.resolveVoiceColor("#abc")
    assertEquals("#AABBCC", shortHex?.second)

    assertEquals("cube", LiveVoiceToolExecutor.normalizeShapeType("default cube"))
    assertEquals("torus", LiveVoiceToolExecutor.normalizeShapeType("donut"))
  }

  @Test
  fun executeToolCallSupportsSelectCreateRecolorAndClickUi() {
    val vm = StudioViewModel()
    val initialCount = vm.objects.value.size
    val logs = mutableListOf<LiveToolExecutionLog>()

    // 1. select_tool("pencil")
    val pencilResponse = LiveVoiceToolExecutor.executeToolCall(
      call = FunctionCallPart(
        name = "select_tool",
        args = mapOf("toolName" to JsonPrimitive("pencil")),
        id = "call_1"
      ),
      delegate = vm,
      dispatchToMainThread = false
    ) { logs += it }

    assertEquals("call_1", pencilResponse.id)
    assertTrue(pencilResponse.response["success"]!!.jsonPrimitive.boolean)
    assertEquals(ObjectMode.SCULPT, vm.objectMode.value)
    assertEquals(SculptBrush.DRAW, vm.sculptEngine.currentBrush)
    assertEquals("pencil", vm.activeVoiceTool.value)

    // 2. select_tool("eraser") & select_tool("move") & select_tool("select")
    LiveVoiceToolExecutor.executeToolCall(
      call = FunctionCallPart(
        name = "select_tool",
        args = mapOf("toolName" to JsonPrimitive("eraser")),
        id = "call_2"
      ),
      delegate = vm,
      dispatchToMainThread = false
    ) { logs += it }
    assertEquals(SculptBrush.SMOOTH, vm.sculptEngine.currentBrush)
    assertEquals("eraser", vm.activeVoiceTool.value)

    LiveVoiceToolExecutor.executeToolCall(
      call = FunctionCallPart(
        name = "select_tool",
        args = mapOf("toolName" to JsonPrimitive("select")),
        id = "call_3"
      ),
      delegate = vm,
      dispatchToMainThread = false
    ) { logs += it }
    assertEquals(ObjectMode.OBJECT, vm.objectMode.value)
    assertEquals(GizmoMode.SELECT, vm.gizmoMode.value)
    assertEquals("select", vm.activeVoiceTool.value)

    // 3. create_shape("cube", "white", [1.0, 2.0, 3.0])
    val createResponse = LiveVoiceToolExecutor.executeToolCall(
      call = FunctionCallPart(
        name = "create_shape",
        args = mapOf(
          "shapeType" to JsonPrimitive("cube"),
          "color" to JsonPrimitive("white"),
          "position" to JsonArray(listOf(JsonPrimitive(1.0), JsonPrimitive(2.0), JsonPrimitive(3.0)))
        ),
        id = "call_4"
      ),
      delegate = vm,
      dispatchToMainThread = false
    ) { logs += it }

    assertTrue(createResponse.response["success"]!!.jsonPrimitive.boolean)
    assertEquals(initialCount + 1, vm.objects.value.size)
    val createdObj = vm.selectedObject
    assertNotNull(createdObj)
    assertEquals("Cube", createdObj!!.name)
    assertEquals(Color(0xFFFFFFFF), createdObj.material.baseColor)
    assertEquals(1f, createdObj.transform.position.x, 0.001f)
    assertEquals(2f, createdObj.transform.position.y, 0.001f)
    assertEquals(3f, createdObj.transform.position.z, 0.001f)

    // 4. set_object_color("latest", "blue") -> then back to "white"
    val colorBlueResponse = LiveVoiceToolExecutor.executeToolCall(
      call = FunctionCallPart(
        name = "set_object_color",
        args = mapOf(
          "targetIdOrLatest" to JsonPrimitive("latest"),
          "color" to JsonPrimitive("blue")
        ),
        id = "call_5"
      ),
      delegate = vm,
      dispatchToMainThread = false
    ) { logs += it }
    assertTrue(colorBlueResponse.response["success"]!!.jsonPrimitive.boolean)
    assertEquals(Color(0xFF1E88E5), vm.selectedObject!!.material.baseColor)

    val colorWhiteResponse = LiveVoiceToolExecutor.executeToolCall(
      call = FunctionCallPart(
        name = "set_object_color",
        args = mapOf(
          "targetIdOrLatest" to JsonPrimitive("latest"),
          "color" to JsonPrimitive("white")
        ),
        id = "call_6"
      ),
      delegate = vm,
      dispatchToMainThread = false
    ) { logs += it }
    assertTrue(colorWhiteResponse.response["success"]!!.jsonPrimitive.boolean)
    assertEquals(Color(0xFFFFFFFF), vm.selectedObject!!.material.baseColor)

    // 5. click_ui_element registered custom + built-in controls
    var customTriggered = false
    vm.registerUiActions(
      listOf(
        RegisteredUiAction("btn_custom_voice_test", "Custom Test", "Test action") {
          customTriggered = true
        }
      )
    )
    val clickCustomResp = LiveVoiceToolExecutor.executeToolCall(
      call = FunctionCallPart(
        name = "click_ui_element",
        args = mapOf("elementId" to JsonPrimitive("btn_custom_voice_test")),
        id = "call_7"
      ),
      delegate = vm,
      dispatchToMainThread = false
    ) { logs += it }
    assertTrue(clickCustomResp.response["success"]!!.jsonPrimitive.boolean)
    assertTrue(customTriggered)

    val beforeDuplicateCount = vm.objects.value.size
    val clickDupResp = LiveVoiceToolExecutor.executeToolCall(
      call = FunctionCallPart(
        name = "click_ui_element",
        args = mapOf("elementId" to JsonPrimitive("tool_duplicate")),
        id = "call_8"
      ),
      delegate = vm,
      dispatchToMainThread = false
    ) { logs += it }
    assertTrue(clickDupResp.response["success"]!!.jsonPrimitive.boolean)
    assertEquals(beforeDuplicateCount + 1, vm.objects.value.size)

    // Unknown UI element returns helpful availableElementIds array without crashing
    val unknownUiResp = LiveVoiceToolExecutor.executeToolCall(
      call = FunctionCallPart(
        name = "click_ui_element",
        args = mapOf("elementId" to JsonPrimitive("nonexistent_button")),
        id = "call_9"
      ),
      delegate = vm,
      dispatchToMainThread = false
    ) { logs += it }
    assertFalse(unknownUiResp.response["success"]!!.jsonPrimitive.boolean)
    assertTrue(unknownUiResp.response["availableElementIds"]!!.jsonArray.isNotEmpty())

    assertEquals(9, logs.size)
  }

  @Test
  fun startLiveVoiceWithoutMicPermissionTransitionsToErrorCleanly() {
    val vm = StudioViewModel()
    vm.startLiveVoice(context)

    assertEquals(LiveVoiceStatus.ERROR, vm.liveVoiceStatus.value)
    assertTrue(vm.isLiveVoicePanelVisible.value)
    assertFalse(vm.liveVoiceError.value.isNullOrBlank())

    vm.stopLiveVoice()
    assertEquals(LiveVoiceStatus.IDLE, vm.liveVoiceStatus.value)
  }

  @Test
  fun topHeaderBarAndLiveVoiceOverlayRenderControlsAndLogs() {
    var toggleClicked = false
    var clearedClicked = false
    var sentText = ""
    var closedClicked = false

    val transcripts = listOf(
      LiveTranscriptItem(1L, "You", "Create a white cube"),
      LiveTranscriptItem(2L, "Gemini", "Created a white cube.")
    )
    val toolLogs = listOf(
      LiveToolExecutionLog(
        id = 1L,
        toolName = "create_shape",
        argumentsSummary = "shapeType=cube, color=white",
        success = true,
        resultMessage = "Created Cube with color #FFFFFF."
      )
    )

    composeRule.setContent {
      MyApplicationTheme(appThemeMode = AppThemeMode.MONOCHROME) {
        Column(modifier = Modifier.fillMaxSize()) {
          TopHeaderBar(
            currentWorkspace = WorkspaceTab.LAYOUT,
            onSelectWorkspace = {},
            currentMode = ObjectMode.OBJECT,
            onSelectMode = {},
            selectionMode = com.example.model3d.SelectionMode.VERTEX,
            onSelectSelectionMode = {},
            shadingMode = ShadingMode.MATERIAL_PREVIEW,
            onSelectShadingMode = {},
            onFileMenuAction = {},
            onAddPrimitive = {},
            onUndo = {},
            onRedo = {},
            canUndo = false,
            canRedo = false,
            onToggleProperties = {},
            isPropertiesOpen = true,
            liveVoiceStatus = LiveVoiceStatus.LISTENING,
            onToggleLiveVoice = { toggleClicked = true },
            onOpenLiveVoicePanel = {}
          )
          LiveVoiceOverlay(
            status = LiveVoiceStatus.LISTENING,
            activeToolName = "pencil",
            errorMessage = null,
            transcripts = transcripts,
            toolLogs = toolLogs,
            onToggleLiveVoice = { toggleClicked = true },
            onSendText = { sentText = it },
            onClearLogs = { clearedClicked = true },
            onClosePanel = { closedClicked = true }
          )
        }
      }
    }

    composeRule.waitForIdle()
    composeRule.onNodeWithTag("btn_live_voice_toggle").performScrollTo().assertIsDisplayed().performClick()
    assertTrue(toggleClicked)

    composeRule.onNodeWithTag("live_voice_panel").assertIsDisplayed()
    composeRule.onNodeWithTag("live_voice_status_text").assertTextContains("Listening", substring = true)
    composeRule.onNodeWithTag("live_voice_status_text").assertTextContains("pencil", substring = true)
    composeRule.onNodeWithText("Create a white cube").assertIsDisplayed()
    composeRule.onNodeWithText("Created a white cube.").assertIsDisplayed()
    composeRule.onNodeWithTag("live_voice_tool_logs").assertIsDisplayed()

    composeRule.onNodeWithTag("input_live_voice_text").performTextInput("select eraser")
    composeRule.onNodeWithTag("btn_live_voice_send_text").performClick()
    assertEquals("select eraser", sentText)

    composeRule.onNodeWithTag("btn_live_voice_clear").performClick()
    assertTrue(clearedClicked)

    composeRule.onNodeWithTag("btn_live_voice_close").performClick()
    assertTrue(closedClicked)
  }
}
