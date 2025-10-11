package com.ridewell.blr.data.repository

import com.ridewell.blr.data.api.*
import com.ridewell.blr.data.local.UserPreferences
import com.ridewell.blr.data.model.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Repository layer for RideWell BLR
 * Handles data operations between the API and local storage
 */
@Singleton
class RideWellRepository @Inject constructor(
    private val apiService: RideWellApiService,
    private val userPreferences: UserPreferences
) {

    /**
     * Geocoding operations
     */
    suspend fun searchLocations(query: String, city: String = "bengaluru"): ApiResult<List<GeocodeResult>> {
        return when (val result = apiService.geocodeLocationSafe(query, city)) {
            is ApiResult.Success -> ApiResult.Success(result.data.results)
            is ApiResult.Error -> result
            is ApiResult.NetworkError -> result
            is ApiResult.HttpError -> result
        }
    }

    /**
     * Route planning operations
     */
    suspend fun planRoute(
        start: LatLon,
        end: LatLon,
        vehicleClass: VehicleClass,
        avoidRough: Boolean = false
    ): ApiResult<RouteResponse> {
        val profile = when (vehicleClass) {
            VehicleClass.CAR -> RouteProfile.DRIVING_CAR
            VehicleClass.BIKE -> RouteProfile.CYCLING_REGULAR
        }
        
        val token = userPreferences.getAuthToken()
        return apiService.planRouteSafe(start, end, vehicleClass, profile, avoidRough, token)
    }

    /**
     * Edge comfort data operations
     */
    suspend fun getRouteComfortData(
        edgeIds: List<String>,
        window: AggWindow = AggWindow.WINDOW_7D,
        vehicleClass: VehicleClass
    ): ApiResult<List<EdgeComfortData>> {
        return when (val result = apiService.getEdgeComfortDataSafe(edgeIds, window, vehicleClass)) {
            is ApiResult.Success -> ApiResult.Success(result.data.edges)
            is ApiResult.Error -> result
            is ApiResult.NetworkError -> result
            is ApiResult.HttpError -> result
        }
    }

    /**
     * User management operations
     */
    suspend fun registerUser(
        handle: String,
        deviceModel: String,
        osVersion: String,
        vehicleClass: VehicleClass
    ): ApiResult<AuthResponse> {
        return when (val result = apiService.registerUserSafe(handle, deviceModel, osVersion, vehicleClass)) {
            is ApiResult.Success -> {
                // Store authentication data locally
                userPreferences.saveAuthData(
                    token = result.data.accessToken,
                    userId = result.data.userId,
                    deviceId = result.data.deviceId,
                    vehicleClass = vehicleClass
                )
                result
            }
            is ApiResult.Error -> result
            is ApiResult.NetworkError -> result
            is ApiResult.HttpError -> result
        }
    }

    /**
     * Motion data ingestion operations
     */
    suspend fun uploadMotionData(
        windows: List<WindowFeature>,
        idempotencyKey: String? = null
    ): ApiResult<IngestResponse> {
        val deviceId = userPreferences.getDeviceId()
        val token = userPreferences.getAuthToken()
        
        if (deviceId == null) {
            return ApiResult.Error(Exception("No device ID found"), "User not registered")
        }

        val chunk = IngestChunk(windows = windows)
        val authHeader = token?.let { "Bearer $it" }
        
        return apiService.ingestMotionData(chunk, deviceId, idempotencyKey, authHeader).toApiResult()
    }

    /**
     * Health monitoring operations
     */
    suspend fun checkApiHealth(): ApiResult<HealthResponse> {
        return apiService.getHealthStatus().toApiResult()
    }

    suspend fun getDetailedHealth(): ApiResult<DetailedHealthResponse> {
        return apiService.getDetailedHealthStatus().toApiResult()
    }

    /**
     * User preference operations
     */
    fun getCurrentVehicleClass(): VehicleClass? = userPreferences.getVehicleClass()
    
    fun setVehicleClass(vehicleClass: VehicleClass) = userPreferences.setVehicleClass(vehicleClass)
    
    fun isUserRegistered(): Boolean = userPreferences.isUserRegistered()
    
    fun getUserId(): String? = userPreferences.getUserId()
    
    fun getDeviceId(): String? = userPreferences.getDeviceId()

    /**
     * Cache and offline operations
     */
    suspend fun getCachedRoutes(): Flow<List<RouteResponse>> = flow {
        // TODO: Implement local database caching for routes
        emit(emptyList())
    }

    suspend fun cacheRoute(route: RouteResponse) {
        // TODO: Implement route caching to local database
    }

    /**
     * Utility operations
     */
    fun calculateRouteComfortScore(segments: List<RouteSegment>): Double {
        val segmentsWithScores = segments.filter { it.rwiScore != null }
        if (segmentsWithScores.isEmpty()) return 0.0
        
        val totalDistance = segmentsWithScores.sumOf { it.distanceM }
        val weightedSum = segmentsWithScores.sumOf { (it.rwiScore ?: 0.0) * it.distanceM }
        
        return if (totalDistance > 0) weightedSum / totalDistance else 0.0
    }

    fun identifyRoughSegments(segments: List<RouteSegment>, threshold: Double = 3.0): List<Int> {
        return segments.mapIndexedNotNull { index, segment ->
            if ((segment.rwiScore ?: 5.0) < threshold && (segment.confidence ?: 0) >= 2) {
                index
            } else {
                null
            }
        }
    }

    fun formatComfortLevel(rcsScore: Double): String {
        return when {
            rcsScore >= 4.5 -> "Excellent"
            rcsScore >= 4.0 -> "Very Good"
            rcsScore >= 3.5 -> "Good"
            rcsScore >= 3.0 -> "Moderate"
            rcsScore >= 2.5 -> "Poor"
            rcsScore >= 2.0 -> "Very Poor"
            else -> "Extremely Poor"
        }
    }

    fun getComfortColor(rcsScore: Double): String {
        return when {
            rcsScore >= 4.0 -> "#4CAF50" // Green
            rcsScore >= 3.5 -> "#8BC34A" // Light Green
            rcsScore >= 3.0 -> "#FFEB3B" // Yellow
            rcsScore >= 2.5 -> "#FF9800" // Orange
            rcsScore >= 2.0 -> "#FF5722" // Deep Orange
            else -> "#F44336" // Red
        }
    }
}