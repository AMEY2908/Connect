package com.example.whatsAppClone.whatsapp.presentation

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.example.whatsAppClone.R
import com.example.whatsAppClone.navigation.Routes
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.delay


@Composable
fun SplashScreen(navHostController: NavHostController) {

    val context = LocalContext.current

    LaunchedEffect(Unit) {
        delay(2000)

        val sharedPreferences = context.getSharedPreferences("app_prefs", android.content.Context.MODE_PRIVATE)
        val isSignedIn = sharedPreferences.getBoolean("isSignedIn", false)
        val currentUser = Firebase.auth.currentUser

        val destination = if (isSignedIn && currentUser != null) {
            Routes.HomeScreen
        } else {
            Routes.WelcomeScreen
        }

        navHostController.navigate(destination){
            popUpTo<Routes.SplashScreen>{
                inclusive=true
            }
        }
    }


    Box(modifier = Modifier.fillMaxSize()) {
        Image(
            painter = painterResource(id = R.drawable.whatsapplogo),
            contentDescription = null,
            modifier = Modifier
                .size(80.dp)
                .align(Alignment.Center)
        )
        Column(modifier = Modifier.align(Alignment.BottomCenter), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(text = "Welcome to", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Row() {
                Icon(
                    painter = painterResource(R.drawable.meta),
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                    tint = colorResource(id=R.color.lightGreen)
                )
                Text(text="Connect", fontSize =18.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}