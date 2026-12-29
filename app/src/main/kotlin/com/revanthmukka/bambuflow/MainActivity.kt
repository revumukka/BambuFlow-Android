package com.revanthmukka.bambuflow

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.revanthmukka.bambuflow.ui.AppViewModel
import com.revanthmukka.bambuflow.ui.ThemeMode
import com.revanthmukka.bambuflow.ui.theme.BambuFlowTheme

class MainActivity : ComponentActivity() {
  private val vm: AppViewModel by viewModels()

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)

    enableEdgeToEdge()
    setContent {
      val state by vm.state.collectAsStateWithLifecycle()
      val dark = when (state.theme) { ThemeMode.Light -> false; ThemeMode.Dark -> true; ThemeMode.System -> isSystemInDarkTheme() }
      BambuFlowTheme(darkTheme = dark) { Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { MainNavigation(vm) } }
    }
  }

  // Keep the printer connection open only while BambuFlow is on screen.
  override fun onStart() { super.onStart(); vm.onForeground() }
  override fun onStop() { vm.onBackground(); super.onStop() }
}
