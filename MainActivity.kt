package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.TerminalViewModel
import com.example.ui.screens.TerminalScreen
import com.example.ui.theme.AndroidTerminalTheme
import com.example.ui.theme.TerminalPalettes

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
    )
    setContent {
      val viewModel: TerminalViewModel = viewModel()
      val uiState by viewModel.uiState.collectAsStateWithLifecycle()
      val palette = TerminalPalettes.findById(uiState.prefs.themeId)

      AndroidTerminalTheme(palette = palette) {
        TerminalScreen(uiState = uiState, viewModel = viewModel)
      }
    }
  }
}
