package com.privacyguard.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.privacyguard.app.ui.MainScreen
import com.privacyguard.app.ui.theme.PrivacyGuardTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            PrivacyGuardTheme {
                MainScreen()
            }
        }
    }
}
