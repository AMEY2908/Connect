package com.example.whatsAppClone.communityscreen

import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import com.example.whatsAppClone.homescreen.ConnectTabEmpty
import com.example.whatsAppClone.homescreen.BottomNavigation
import com.example.whatsAppClone.navigation.Routes
import androidx.compose.material3.*
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommunityScreen(navHostController: NavHostController) {
    Scaffold(topBar = { TopAppBar(title = { Text("Groups") }) },
        bottomBar = { BottomNavigation(2) { index ->
            val route = when(index) { 1 -> Routes.UpdateScreen; 2 -> Routes.CommunityScreen; 3 -> Routes.CallScreen; else -> Routes.HomeScreen }
            if (index != 2) navHostController.navigate(route) { popUpTo<Routes.HomeScreen>(); launchSingleTop = true }
        } }) { padding -> ConnectTabEmpty(2, Modifier.padding(padding)) }
}
