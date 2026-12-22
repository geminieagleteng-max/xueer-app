package com.lightweight.xueer

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lightweight.xueer.ui.XueerScreen
import com.lightweight.xueer.ui.XueerViewModel
import com.lightweight.xueer.ui.theme.LightweightSeriesTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: XueerViewModel = viewModel()
            val state by vm.uiState.collectAsState()
            LightweightSeriesTheme(accent = state.accent) {
                XueerScreen(viewModel = vm)
            }
        }
    }
}
