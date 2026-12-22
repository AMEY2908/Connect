package com.example.whatsAppClone.navigation

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.whatsAppClone.callscreen.CallScreen
import com.example.whatsAppClone.communityscreen.CommunityScreen
import com.example.whatsAppClone.homescreen.ChatScreen
import com.example.whatsAppClone.homescreen.Homescreen
import com.example.whatsAppClone.homescreen.SettingScreen
import com.example.whatsAppClone.homescreen.UpdateScreen
import com.example.whatsAppClone.profile.UserProfileScreen
import com.example.whatsAppClone.viewmodels.BaseViewModel
import com.example.whatsAppClone.whatsapp.presentation.RegistrationScreen
import com.example.whatsAppClone.whatsapp.presentation.SplashScreen
import com.example.whatsAppClone.whatsapp.presentation.WelcomeScreen


@Composable
fun WhatsAppNavigationSystem() {
    val navController = rememberNavController()

    NavHost(
        startDestination = Routes.SplashScreen,
        navController = navController,
        enterTransition = { slideInHorizontally(tween(245)) { it / 5 } + fadeIn(tween(180)) },
        exitTransition = { fadeOut(tween(130)) },
        popEnterTransition = { fadeIn(tween(200)) },
        popExitTransition = { slideOutHorizontally(tween(210)) { it / 4 } + fadeOut(tween(160)) }

    ) {

        composable<Routes.SplashScreen> {
            SplashScreen(navController)
        }
        composable<Routes.WelcomeScreen> {
            WelcomeScreen(navController)
        }

        composable<Routes.UserRegistrationScreen>{
            RegistrationScreen(navController)
        }
        composable<Routes.HomeScreen> {
            val baseViewModel: BaseViewModel= hiltViewModel()
            Homescreen(navController,baseViewModel)
        }
        composable<Routes.UpdateScreen> {
            UpdateScreen(navController)
        }
        composable<Routes.CommunityScreen> {
            CommunityScreen(navController)
        }
        composable<Routes.CallScreen> {
            CallScreen(navController)
        }
        composable<Routes.UserProfileScreen> {
            UserProfileScreen(navHostController = navController)
        }
        composable<Routes.SettingScreen> {
            SettingScreen(navController)
        }
        composable(route = Routes.ChatScreen.route) { backStackEntry ->
            val phoneNumber = backStackEntry.arguments?.getString("phoneNumber") ?: ""
            ChatScreen(navHostController = navController, receiverPhoneNumber = phoneNumber)
        }
    }
}