package com.example.whatsAppClone.whatsapp.presentation

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.example.whatsAppClone.R
import com.example.whatsAppClone.navigation.Routes
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(navHostController: NavHostController) {
    LaunchedEffect(Unit) {
        delay(950)
        // FirebaseAuth is the source of truth. A stale preferences flag must not log users out.
        val next = if (Firebase.auth.currentUser != null) Routes.HomeScreen else Routes.WelcomeScreen
        navHostController.navigate(next) {
            popUpTo<Routes.SplashScreen> { inclusive = true }
            launchSingleTop = true
        }
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Image(painterResource(R.drawable.connect_logo), contentDescription = "Connect logo", Modifier.size(112.dp))
            Spacer(Modifier.height(20.dp))
            Text("Connect", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary)
            Text("Message. Share. Connect.", style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
