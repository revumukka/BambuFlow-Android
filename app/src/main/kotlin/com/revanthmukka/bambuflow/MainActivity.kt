package com.revanthmukka.bambuflow

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.revanthmukka.bambuflow.ui.theme.BambuFlowTheme
import com.revanthmukka.bambuflow.ui.AppViewModel
import com.revanthmukka.bambuflow.ui.ThemeMode
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)

    enableEdgeToEdge()
    setContent {
      val vm: AppViewModel = viewModel()
      val state by vm.state.collectAsStateWithLifecycle()
      val dark = when (state.theme) { ThemeMode.Light -> false; ThemeMode.Dark -> true; ThemeMode.System -> isSystemInDarkTheme() }
      BambuFlowTheme(darkTheme = dark) { Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { MainNavigation(vm) } }
    }
  }
}
