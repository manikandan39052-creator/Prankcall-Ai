package com.prankcallai.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.prankcallai.app.ui.navigation.PrankCallNavHost
import com.prankcallai.app.ui.theme.PrankCallAITheme
import com.prankcallai.app.ui.viewmodel.CallViewModel
import com.prankcallai.app.ui.viewmodel.MainViewModel

class MainActivity : ComponentActivity() {
    private val mainViewModel: MainViewModel by viewModels()
    private val callViewModel: CallViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val preferences by mainViewModel.preferences.collectAsState()
            PrankCallAITheme(darkTheme = preferences.darkThemeEnabled) {
                PrankCallNavHost(
                    mainViewModel = mainViewModel,
                    callViewModel = callViewModel
                )
            }
        }
    }
}
