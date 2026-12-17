package com.vanshavali.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.vanshavali.app.ui.AppNavigation
import com.vanshavali.app.ui.theme.VanshavaliTheme
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {

    /** A family link the app was opened with (from a scanned QR code or a WhatsApp message). */
    private val openedLink = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) openedLink.value = linkFrom(intent)
        setContent {
            VanshavaliTheme {
                AppNavigation(openedLink = openedLink)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        linkFrom(intent)?.let { openedLink.value = it }
    }

    private fun linkFrom(intent: Intent?): String? =
        intent?.data?.toString()?.takeIf { it.startsWith("vanshavali:") || it.contains("join=") || it.contains("?f=") || it.contains("&c=") }
}
