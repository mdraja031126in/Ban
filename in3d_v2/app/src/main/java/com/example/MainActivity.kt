package com.example

import android.content.ComponentCallbacks2
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.Lifecycle
import com.example.ai.configureAppCheck
import com.example.ui.screens.StudioScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.viewmodel.StudioViewModel

class MainActivity : ComponentActivity() {
  private val viewModel: StudioViewModel by viewModels()

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)

    // Configure Firebase App Check with launch intent before UI, ViewModels, or Firebase operations
    configureAppCheck(this, intent)

    enableEdgeToEdge()
    setContent {
      MyApplicationTheme {
        StudioScreen(viewModel = viewModel)
      }
    }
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
