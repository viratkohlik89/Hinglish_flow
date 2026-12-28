package com.hinglishflow.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hinglishflow.android.ui.HinglishFlowNav
import com.hinglishflow.android.ui.MainViewModel
import com.hinglishflow.android.ui.theme.HinglishFlowTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: MainViewModel = viewModel()
            val config by vm.config.collectAsStateWithLifecycle()
            HinglishFlowTheme(themeMode = config.themeMode) {
                HinglishFlowNav(viewModel = vm)
            }
        }
    }
}
