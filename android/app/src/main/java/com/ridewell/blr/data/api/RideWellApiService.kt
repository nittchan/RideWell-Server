package com.ridewell.blr.data.api

import com.ridewell.blr.data.model.*
import retrofit2.Response
import retrofit2.http.*

/**
 * RideWell BLR API Service
 * Interfaces with the FastAPI backend running on http://127.0.0.1:8002
 * All endpoints match the implemented backend API structure
 */
interface RideWellApiService {

    // Geocoding Endpoints
    @POST("v1/geocode")
    suspend fun geocodeLocation(
        @Body request: GeocodeRequest
    ): Response<GeocodeResponse>

    // Route Planning Endpoints
    @POST("v1/route")
    suspend fun planRoute(
        @Body request: RouteRequest,
        @Header("Authorization") token: String? = null
    ): Response<RouteResponse>

    // Edge Comfort Data Endpoints
    @GET("v1/edges")
    suspend fun getEdgeComfortData(
        @Query("edge_ids") edgeIds: String, // Comma-separated edge IDs
        @Query("window") window: String = "7d",
        @Query("vehicle_class") vehicleClass: String = "car"
    ): Response<EdgesResponse>

    // User Management Endpoints
    @POST("v1/users")
    suspend fun registerUser(
        @Body request: UserRegistrationRequest
    ): Response<AuthResponse>

    // Motion Data Ingestion Endpoints
    @POST("v1/ingest")
    suspend fun ingestMotionData(
        @Body chunk: IngestChunk,
        @Header("X-Device-Id") deviceId: String,
        @Header("Idempotency-Key") idempotencyKey: String? = null,
        @Header("Authorization") token: String? = null
    ): Response<IngestResponse>

    // Health Check Endpoints
    @GET("v1/health")
    suspend fun getHealthStatus(): Response<HealthResponse>

    @GET("v1/health/detailed")
    suspend fun getDetailedHealthStatus(): Response<DetailedHealthResponse>

    companion object {
    const val BASE_URL = "http://10.0.2.2:8000/" // Android emulator localhost (backend running on 8000)
        const val LOCALHOST_URL = "http://127.0.0.1:8002/" // For testing
        
        // API Configuration
        const val TIMEOUT_SECONDS = 30L
        const val RATE_LIMIT_REQUESTS_PER_MINUTE = 60
        const val INGEST_RATE_LIMIT_PER_MINUTE = 30
        
        // Request Headers
        const val HEADER_CONTENT_TYPE = "Content-Type: application/json"
        const val HEADER_USER_AGENT = "RideWell-Android/1.0"
    }
}

/**
 * API Response wrapper for handling success/error states
 */
sealed class ApiResult<out T> {
    data class Success<T>(val data: T) : ApiResult<T>()
    data class Error(val exception: Exception, val message: String) : ApiResult<Nothing>()
    data class NetworkError(val message: String) : ApiResult<Nothing>()
    data class HttpError(val code: Int, val message: String) : ApiResult<Nothing>()
}

/**
 * Extension function to convert Retrofit Response to ApiResult
 */
fun <T> Response<T>.toApiResult(): ApiResult<T> {
    return try {
        if (isSuccessful) {
            val body = body()
            if (body != null) {
                ApiResult.Success(body)
            } else {
                ApiResult.Error(Exception("Empty response body"), "No data received")
            }
        } else {
            val errorMessage = errorBody()?.string() ?: "Unknown HTTP error"
            ApiResult.HttpError(code(), errorMessage)
        }
    } catch (e: Exception) {
        ApiResult.NetworkError(e.message ?: "Network error occurred")
    }
}

/**
 * API request extensions for easier usage
 */
suspend fun RideWellApiService.geocodeLocationSafe(query: String, city: String = "bengaluru"): ApiResult<GeocodeResponse> {
    return try {
        geocodeLocation(GeocodeRequest(query, city)).toApiResult()
    } catch (e: Exception) {
        ApiResult.NetworkError(e.message ?: "Failed to geocode location")
    }
}

suspend fun RideWellApiService.planRouteSafe(
    start: LatLon,
    end: LatLon,
    vehicleClass: VehicleClass = VehicleClass.CAR,
    profile: RouteProfile = RouteProfile.DRIVING_CAR,
    avoidRough: Boolean = false,
    token: String? = null
): ApiResult<RouteResponse> {
    return try {
        val request = RouteRequest(start, end, profile, vehicleClass, avoidRough)
        val authHeader = token?.let { "Bearer $it" }
        planRoute(request, authHeader).toApiResult()
    } catch (e: Exception) {
        ApiResult.NetworkError(e.message ?: "Failed to plan route")
    }
}

suspend fun RideWellApiService.getEdgeComfortDataSafe(
    edgeIds: List<String>,
    window: AggWindow = AggWindow.WINDOW_7D,
    vehicleClass: VehicleClass = VehicleClass.CAR
): ApiResult<EdgesResponse> {
    return try {
        val edgeIdsString = edgeIds.joinToString(",")
        val windowString = when (window) {
            AggWindow.WINDOW_24H -> "24h"
            AggWindow.WINDOW_7D -> "7d"
            AggWindow.WINDOW_30D -> "30d"
        }
        val vehicleClassString = when (vehicleClass) {
            VehicleClass.CAR -> "car"
            VehicleClass.BIKE -> "bike"
        }
        getEdgeComfortData(edgeIdsString, windowString, vehicleClassString).toApiResult()
    } catch (e: Exception) {
        ApiResult.NetworkError(e.message ?: "Failed to get edge comfort data")
    }
}

suspend fun RideWellApiService.registerUserSafe(
    handle: String,
    deviceModel: String,
    osVersion: String,
    vehicleClass: VehicleClass = VehicleClass.CAR
): ApiResult<AuthResponse> {
    return try {
        val request = UserRegistrationRequest(
            user = UserRegistration(handle),
            device = DeviceRegistration(deviceModel, osVersion, vehicleClass)
        )
        registerUser(request).toApiResult()
    } catch (e: Exception) {
        ApiResult.NetworkError(e.message ?: "Failed to register user")
    }
}