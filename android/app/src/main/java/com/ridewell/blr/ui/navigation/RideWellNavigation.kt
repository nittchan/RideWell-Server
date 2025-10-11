package com.ridewell.blr.ui.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.ridewell.blr.ui.screen.route.RouteScreen

/**
 * Main navigation graph for RideWell BLR
 */
@Composable
fun RideWellNavigation(navController: NavHostController) {
    NavHost(
        navController = navController,
        startDestination = "route"
    ) {
        composable("route") {
            RouteScreen(navController = navController)
        }
        
        // TODO: Add other screens as we implement them:
        // composable("onboarding") { OnboardingScreen() }
        // composable("heads_up") { HeadsUpScreen() }
        // composable("recorder") { RecorderScreen() }
        // composable("profile") { ProfileScreen() }
        // composable("settings") { SettingsScreen() }
    }
}

/**
 * Navigation destinations for the app
 */
object Destinations {
    const val ROUTE = "route"
    const val ONBOARDING = "onboarding"
    const val HEADS_UP = "heads_up"
    const val RECORDER = "recorder"
    const val PROFILE = "profile"
    const val SETTINGS = "settings"
}