package com.ridewell.blr.data.local

import android.content.Context
import android.content.SharedPreferences
import com.ridewell.blr.data.model.VehicleClass
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Local storage for user preferences and authentication data
 */
@Singleton
class UserPreferences @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    companion object {
        private const val PREFS_NAME = "ridewell_prefs"
        
        // Authentication keys
        private const val KEY_AUTH_TOKEN = "auth_token"
        private const val KEY_USER_ID = "user_id"
        private const val KEY_DEVICE_ID = "device_id"
        private const val KEY_TOKEN_EXPIRES_AT = "token_expires_at"
        
        // User preferences
        private const val KEY_VEHICLE_CLASS = "vehicle_class"
        private const val KEY_USER_HANDLE = "user_handle"
        private const val KEY_FIRST_RUN = "first_run"
        private const val KEY_ONBOARDING_COMPLETED = "onboarding_completed"
        
        // App settings
        private const val KEY_HEADS_UP_ENABLED = "heads_up_enabled"
        private const val KEY_RECORDING_ENABLED = "recording_enabled"
        private const val KEY_UPLOAD_ON_WIFI_ONLY = "upload_wifi_only"
        private const val KEY_COMFORT_THRESHOLD = "comfort_threshold"
    }

    /**
     * Authentication data management
     */
    fun saveAuthData(token: String, userId: String, deviceId: String, vehicleClass: VehicleClass) {
        prefs.edit().apply {
            putString(KEY_AUTH_TOKEN, token)
            putString(KEY_USER_ID, userId)
            putString(KEY_DEVICE_ID, deviceId)
            putString(KEY_VEHICLE_CLASS, vehicleClass.name)
            putLong(KEY_TOKEN_EXPIRES_AT, System.currentTimeMillis() + (60 * 60 * 1000)) // 1 hour from now
            apply()
        }
    }

    fun getAuthToken(): String? {
        val token = prefs.getString(KEY_AUTH_TOKEN, null)
        val expiresAt = prefs.getLong(KEY_TOKEN_EXPIRES_AT, 0)
        
        return if (token != null && System.currentTimeMillis() < expiresAt) {
            token
        } else {
            clearAuthData()
            null
        }
    }

    fun getUserId(): String? = prefs.getString(KEY_USER_ID, null)
    
    fun getDeviceId(): String? = prefs.getString(KEY_DEVICE_ID, null)

    fun isUserRegistered(): Boolean = getUserId() != null && getDeviceId() != null

    fun clearAuthData() {
        prefs.edit().apply {
            remove(KEY_AUTH_TOKEN)
            remove(KEY_USER_ID)
            remove(KEY_DEVICE_ID)
            remove(KEY_TOKEN_EXPIRES_AT)
            apply()
        }
    }

    /**
     * Vehicle class preferences
     */
    fun getVehicleClass(): VehicleClass? {
        val vehicleClassString = prefs.getString(KEY_VEHICLE_CLASS, null)
        return vehicleClassString?.let { 
            try {
                VehicleClass.valueOf(it)
            } catch (e: IllegalArgumentException) {
                VehicleClass.CAR // Default fallback
            }
        }
    }

    fun setVehicleClass(vehicleClass: VehicleClass) {
        prefs.edit().putString(KEY_VEHICLE_CLASS, vehicleClass.name).apply()
    }

    /**
     * User profile preferences
     */
    fun getUserHandle(): String? = prefs.getString(KEY_USER_HANDLE, null)
    
    fun setUserHandle(handle: String) {
        prefs.edit().putString(KEY_USER_HANDLE, handle).apply()
    }

    /**
     * App state preferences
     */
    fun isFirstRun(): Boolean = prefs.getBoolean(KEY_FIRST_RUN, true)
    
    fun setFirstRunCompleted() {
        prefs.edit().putBoolean(KEY_FIRST_RUN, false).apply()
    }

    fun isOnboardingCompleted(): Boolean = prefs.getBoolean(KEY_ONBOARDING_COMPLETED, false)
    
    fun setOnboardingCompleted() {
        prefs.edit().putBoolean(KEY_ONBOARDING_COMPLETED, true).apply()
    }

    /**
     * Feature preferences
     */
    fun isHeadsUpEnabled(): Boolean = prefs.getBoolean(KEY_HEADS_UP_ENABLED, true)
    
    fun setHeadsUpEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_HEADS_UP_ENABLED, enabled).apply()
    }

    fun isRecordingEnabled(): Boolean = prefs.getBoolean(KEY_RECORDING_ENABLED, true)
    
    fun setRecordingEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_RECORDING_ENABLED, enabled).apply()
    }

    fun isUploadOnWifiOnly(): Boolean = prefs.getBoolean(KEY_UPLOAD_ON_WIFI_ONLY, true)
    
    fun setUploadOnWifiOnly(wifiOnly: Boolean) {
        prefs.edit().putBoolean(KEY_UPLOAD_ON_WIFI_ONLY, wifiOnly).apply()
    }

    /**
     * Comfort scoring preferences
     */
    fun getComfortThreshold(): Float = prefs.getFloat(KEY_COMFORT_THRESHOLD, 3.0f)
    
    fun setComfortThreshold(threshold: Float) {
        prefs.edit().putFloat(KEY_COMFORT_THRESHOLD, threshold).apply()
    }

    /**
     * Utility methods
     */
    fun exportSettings(): Map<String, Any> {
        return mapOf(
            "vehicle_class" to (getVehicleClass()?.name ?: "CAR"),
            "heads_up_enabled" to isHeadsUpEnabled(),
            "recording_enabled" to isRecordingEnabled(),
            "upload_wifi_only" to isUploadOnWifiOnly(),
            "comfort_threshold" to getComfortThreshold(),
            "user_handle" to (getUserHandle() ?: ""),
            "onboarding_completed" to isOnboardingCompleted()
        )
    }

    fun clearAllData() {
        prefs.edit().clear().apply()
    }

    /**
     * Privacy and data management
     */
    fun shouldUploadData(): Boolean {
        return isRecordingEnabled() && isUserRegistered()
    }

    fun canUploadNow(isWifiConnected: Boolean): Boolean {
        return shouldUploadData() && (!isUploadOnWifiOnly() || isWifiConnected)
    }
}