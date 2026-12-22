package com.example.whatsAppClone.homescreen

import android.app.Activity
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.foundation.layout.*
import com.example.whatsAppClone.ui.theme.LocalDisplay
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.navigation.NavHostController
import com.example.whatsAppClone.R
import com.example.whatsAppClone.navigation.Routes
import com.example.whatsAppClone.viewmodels.PhoneAuthViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

@Composable
fun SettingScreen(
    navHostController: NavHostController,
    phoneAuthViewModel: PhoneAuthViewModel = hiltViewModel(
        checkNotNull<ViewModelStoreOwner>(LocalViewModelStoreOwner.current) {
                "No ViewModelStoreOwner was provided via LocalViewModelStoreOwner"
            },
        null
    )
) {
    val phoneNumber = Firebase.auth.currentUser?.phoneNumber ?: ""
    val activity = LocalActivity.current as? Activity

    Scaffold(
        topBar = {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 4.dp, top = 16.dp, end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { navHostController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                    Text(
                        text = "Settings",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                HorizontalDivider()
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize().verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            Text(text = "Signed in as", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = phoneNumber, fontSize = 18.sp, fontWeight = FontWeight.Bold)

            TextButton(onClick = { navHostController.navigate(Routes.UserProfileScreen) }) {
                Text("Edit profile")
            }
            HorizontalDivider()
            val display = LocalDisplay.current
            Spacer(Modifier.height(20.dp))
            Text("Appearance", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("System", "Light", "Dark").forEach { mode ->
                    FilterChip(selected = display.mode == mode, onClick = { display.choose(mode) },
                        label = { Text(mode) })
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Message previews", style = MaterialTheme.typography.titleMedium)
                    Text("Show message text in Chats, Unread and Starred on this device.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = display.previews, onCheckedChange = display::showPreviews)
            }
            Spacer(Modifier.height(24.dp))
            HorizontalDivider()
            Spacer(Modifier.height(24.dp))

            StorageSection()
            Spacer(Modifier.height(24.dp))
            Text("Chat tools", style = MaterialTheme.typography.titleMedium)
            Text("Tap the sparkles beside a draft or select messages and tap Tools. Translation and date detection download models on first use. Drafts and pins stay on this device.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(10.dp))
            Text(if (com.example.whatsAppClone.BuildConfig.CONNECT_CLOUD_AI)
                "Gemini available · Requires approval each time · 10 attempts per day on this device"
                else "Cloud AI off · On-device tools available", color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(12.dp))
            Text("Swipe between the four main tabs. Swipe right on a chat header to go back or on a message to reply.",
                style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(24.dp))
            Button(
                onClick = {
                    activity?.let {
                        phoneAuthViewModel.signOut(it)
                        navHostController.navigate(Routes.WelcomeScreen) {
                            popUpTo(0) { inclusive = true }
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary
                )
            ) {
                Text("Sign Out")
            }
        }
    }
}
