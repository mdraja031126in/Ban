package com.example

import android.content.ComponentCallbacks2
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.*
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.configureAppCheck
import com.example.auth.AuthManager
import com.example.ui.screens.ColorGradingScreen
import com.example.ui.screens.EnvironmentStudioScreen
import com.example.ui.screens.GameDevScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.StickerStudioScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.screens.TextStudioScreen
import com.example.ui.screens.VideoEditorScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.viewmodel.StudioViewModel

class MainActivity : ComponentActivity() {
  private val viewModel: StudioViewModel by viewModels()

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)

    // Configure Firebase App Check with launch intent before UI, ViewModels, or Firebase operations
    configureAppCheck(this, intent)

    WindowCompat.setDecorFitsSystemWindows(window, false)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      window.attributes = window.attributes.apply {
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
      }
    }
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
    )

    setContent {
      val worldSettings by viewModel.worldSettings.collectAsStateWithLifecycle()
      val authState by AuthManager.userState.collectAsStateWithLifecycle()

      LaunchedEffect(Unit) {
        AuthManager.attemptAutoSignIn(applicationContext)
      }

      LaunchedEffect(authState.isAuthenticated, authState.uid) {
        val uid = authState.uid
        if (authState.isAuthenticated && !uid.isNullOrBlank()) {
          viewModel.startCloudProjectObserver(applicationContext, uid)
        } else {
          viewModel.stopCloudProjectObserver()
        }
      }

      MyApplicationTheme(appThemeMode = worldSettings.appThemeMode) {
        var currentScreen by remember { mutableStateOf("studio") }
        var previousScreen by remember { mutableStateOf("studio") }

        LaunchedEffect(worldSettings.fullscreenMode, currentScreen) {
          val controller = WindowInsetsControllerCompat(window, window.decorView)
          controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
          controller.isAppearanceLightStatusBars = false
          controller.isAppearanceLightNavigationBars = false
          if (worldSettings.fullscreenMode || currentScreen == "video_editor" || currentScreen == "game_dev") {
            controller.hide(WindowInsetsCompat.Type.systemBars())
          } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
          }
        }

        BackHandler(enabled = currentScreen != "studio") {
          currentScreen = when (currentScreen) {
            "video_editor", "game_dev", "text_studio", "sticker_studio", "color_grading", "environment_studio" ->
              if (previousScreen == "home" || previousScreen == "studio" || previousScreen == "video_editor") previousScreen else "studio"
            else -> "studio"
          }
        }

        val navigateTo: (String) -> Unit = { target ->
          if (currentScreen != target) {
            previousScreen = currentScreen
            currentScreen = target
          }
        }

        when (currentScreen) {
          "home" -> HomeScreen(
            viewModel = viewModel,
            onOpenStudio = { navigateTo("studio") },
            onOpenVideoEditor = { navigateTo("video_editor") },
            onOpenGameDev = { navigateTo("game_dev") },
            onOpenTextStudio = { navigateTo("text_studio") },
            onOpenStickerStudio = { navigateTo("sticker_studio") },
            onOpenColorGrading = { navigateTo("color_grading") },
            onOpenEnvironmentStudio = { navigateTo("environment_studio") }
          )
          "video_editor" -> VideoEditorScreen(
            viewModel = viewModel,
            onBack = { currentScreen = if (previousScreen == "studio") "studio" else "home" },
            onOpenTextStudio = { navigateTo("text_studio") },
            onOpenStickerStudio = { navigateTo("sticker_studio") },
            onOpenColorGrading = { navigateTo("color_grading") }
          )
          "text_studio" -> TextStudioScreen(
            viewModel = viewModel,
            onBack = {
              currentScreen = if (previousScreen in setOf("home", "studio", "video_editor")) previousScreen else "studio"
            },
            onOpen3dSceneAfterSpawn = { currentScreen = "studio" },
            onOpenVideoAfterSend = {
              previousScreen = "text_studio"
              currentScreen = "video_editor"
            }
          )
          "sticker_studio" -> StickerStudioScreen(
            viewModel = viewModel,
            onBack = {
              currentScreen = if (previousScreen in setOf("home", "studio", "video_editor")) previousScreen else "studio"
            },
            onOpen3dSceneAfterSpawn = { currentScreen = "studio" },
            onOpenVideoAfterSend = {
              previousScreen = "sticker_studio"
              currentScreen = "video_editor"
            }
          )
          "color_grading" -> ColorGradingScreen(
            viewModel = viewModel,
            onBack = {
              currentScreen = if (previousScreen in setOf("home", "studio", "video_editor")) previousScreen else "studio"
            },
            onOpenVideoEditor = {
              previousScreen = "color_grading"
              currentScreen = "video_editor"
            }
          )
          "environment_studio" -> EnvironmentStudioScreen(
            viewModel = viewModel,
            onBack = {
              currentScreen = if (previousScreen in setOf("home", "studio")) previousScreen else "studio"
            },
            onReturnTo3dViewport = { currentScreen = "studio" }
          )
          "game_dev" -> GameDevScreen(
            viewModel = viewModel,
            onBack = { currentScreen = if (previousScreen == "studio") "studio" else "home" }
          )
          else -> StudioScreen(
            viewModel = viewModel,
            onBackToHome = { currentScreen = "home" },
            onOpenVideoEditor = { navigateTo("video_editor") },
            onOpenGameDev = { navigateTo("game_dev") },
            onOpenTextStudio = { navigateTo("text_studio") },
            onOpenStickerStudio = { navigateTo("sticker_studio") },
            onOpenColorGrading = { navigateTo("color_grading") },
            onOpenEnvironmentStudio = { navigateTo("environment_studio") }
          )
        }
      }
    }
  }

  override fun onPause() {
    viewModel.saveAutosaveNow(applicationContext)
    super.onPause()
  }

  override fun onStop() {
    viewModel.saveAutosaveNow(applicationContext)
    super.onStop()
  }

  override fun onTrimMemory(level: Int) {
    super.onTrimMemory(level)
    if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN &&
      lifecycle.currentState.isAtLeast(Lifecycle.State.CREATED)
    ) {
      viewModel.trimMemory()
    }
  }

  override fun onLowMemory() {
    super.onLowMemory()
    if (lifecycle.currentState.isAtLeast(Lifecycle.State.CREATED)) {
      viewModel.trimMemory()
    }
  }
}
