package com.example.whatsAppClone

import android.os.Bundle
import com.example.whatsAppClone.data.PresenceManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.example.whatsAppClone.navigation.WhatsAppNavigationSystem
import com.example.whatsAppClone.ui.theme.WhatsAppTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onStart() {
        super.onStart()
        PresenceManager.start()
    }

    override fun onStop() {
        PresenceManager.stop()
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
//        enableEdgeToEdge()
        setContent {
            WhatsAppTheme()  {
                WhatsAppNavigationSystem()
            }
        }
    }
}



