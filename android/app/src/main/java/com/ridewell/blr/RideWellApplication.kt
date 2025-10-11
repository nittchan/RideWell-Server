package com.ridewell.blr

import android.app.Application
import dagger.hilt.android.HiltAndroidApp

/**
 * RideWell BLR Application class
 * Entry point for the Android application with Hilt dependency injection
 */
@HiltAndroidApp
class RideWellApplication : Application() {
    
    override fun onCreate() {
        super.onCreate()
        
        // Initialize application-level components
        initializeLogging()
        initializeAppConfig()
    }
    
    private fun initializeLogging() {
        // TODO: Initialize logging framework (e.g., Timber)
    }
    
    private fun initializeAppConfig() {
        // TODO: Initialize app configuration and feature flags
    }
}