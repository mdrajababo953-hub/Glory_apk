package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.python.IntegrityGuard
import com.example.ui.PyRunnerScreen
import com.example.ui.theme.PyRunnerTheme

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    IntegrityGuard.verifyOrExit(this, this)
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
    )
    setContent {
      PyRunnerTheme {
        PyRunnerScreen()
      }
    }
  }

  override fun onResume() {
    super.onResume()
    IntegrityGuard.verifyOrExit(this, this)
  }
}
