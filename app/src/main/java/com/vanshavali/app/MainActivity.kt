package com.vanshavali.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.vanshavali.app.ui.AppNavigation
import com.vanshavali.app.ui.theme.VanshavaliTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            VanshavaliTheme {
                AppNavigation()
            }
        }
    }
}
