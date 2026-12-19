package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.example.ui.HorizonLockScreen
import com.example.ui.HorizonViewModel
import com.example.ui.theme.HorizonLockTheme

class MainActivity : ComponentActivity() {

    private val viewModel: HorizonViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        setContent {
            HorizonLockTheme {
                HorizonLockScreen(viewModel = viewModel)
            }
        }
    }
}
