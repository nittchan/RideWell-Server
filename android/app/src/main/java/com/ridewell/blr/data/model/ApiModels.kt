package com.ridewell.blr.data.model

import com.google.gson.annotations.SerializedName

/**
 * Data models matching the FastAPI backend API
 * Based on the Pydantic models from server/models/api_models.py
 */

// Core Types
enum class VehicleClass {
    @SerializedName("car") CAR,
    @SerializedName("bike") BIKE
}

enum class AggWindow {
    @SerializedName("24h") WINDOW_24H,
    @SerializedName("7d") WINDOW_7D,
    @SerializedName("30d") WINDOW_30D
}

enum class RouteProfile {
    @SerializedName("driving-car") DRIVING_CAR,
    @SerializedName("cycling-regular") CYCLING_REGULAR
}

// Coordinates
data class LatLon(
    val lat: Double,
    val lon: Double
)

data class BoundingBox(
    @SerializedName("min_lon") val minLon: Double,
    @SerializedName("min_lat") val minLat: Double,
    @SerializedName("max_lon") val maxLon: Double,
    @SerializedName("max_lat") val maxLat: Double
)

// Geocoding Models
data class GeocodeRequest(
    val query: String,
    val city: String = "bengaluru",
    val limit: Int = 5
)

data class GeocodeResult(
    @SerializedName("display_name") val displayName: String,
    val lat: Double,
    val lon: Double,
    val importance: Double,
    @SerializedName("place_type") val placeType: String,
    val bbox: BoundingBox?
)

data class GeocodeResponse(
    val results: List<GeocodeResult>,
    val query: String
)

// Route Planning Models
data class RouteRequest(
    val start: LatLon,
    val end: LatLon,
    val profile: RouteProfile = RouteProfile.DRIVING_CAR,
    @SerializedName("vehicle_class") val vehicleClass: VehicleClass = VehicleClass.CAR,
    @SerializedName("avoid_rough") val avoidRough: Boolean = false
)

data class RouteSegment(
    @SerializedName("edge_id") val edgeId: String,
    val geometry: List<List<Double>>, // Array of [lon, lat] coordinates
    @SerializedName("distance_m") val distanceM: Double,
    @SerializedName("rwi_score") val rwiScore: Double?,
    val confidence: Int?,
    val passes: Int?
)

data class RouteResponse(
    @SerializedName("route_id") val routeId: String,
    val start: LatLon,
    val end: LatLon,
    @SerializedName("distance_m") val distanceM: Double,
    @SerializedName("distance_km") val distanceKm: Double,
    @SerializedName("duration_s") val durationS: Double,
    @SerializedName("duration_min") val durationMin: Double,
    @SerializedName("rcs_score") val rcsScore: Double?,
    @SerializedName("vehicle_class") val vehicleClass: VehicleClass,
    val profile: RouteProfile,
    val segments: List<RouteSegment>,
    @SerializedName("rough_segments") val roughSegments: List<Int> // Indices of rough segments
)

// Edge Comfort Data Models
data class EdgeQuery(
    @SerializedName("edge_ids") val edgeIds: List<String>,
    val window: AggWindow = AggWindow.WINDOW_7D,
    @SerializedName("vehicle_class") val vehicleClass: VehicleClass = VehicleClass.CAR
)

data class EdgeComfortData(
    @SerializedName("edge_id") val edgeId: String,
    @SerializedName("rwi_mean") val rwiMean: Double?,
    @SerializedName("rwi_p50") val rwiP50: Double?,
    @SerializedName("rwi_std") val rwiStd: Double?,
    val passes: Int,
    @SerializedName("device_count") val deviceCount: Int,
    @SerializedName("last_seen") val lastSeen: String?, // ISO timestamp
    val confidence: Int
)

data class EdgesResponse(
    val edges: List<EdgeComfortData>,
    val window: AggWindow,
    @SerializedName("vehicle_class") val vehicleClass: VehicleClass,
    @SerializedName("cache_ttl") val cacheTtl: Int
)

// User Management Models
data class UserRegistration(
    val handle: String,
    @SerializedName("consent_version") val consentVersion: Int = 1
)

data class DeviceRegistration(
    val model: String?,
    @SerializedName("os_version") val osVersion: String?,
    @SerializedName("vehicle_class") val vehicleClass: VehicleClass = VehicleClass.CAR
)

data class UserRegistrationRequest(
    val user: UserRegistration,
    val device: DeviceRegistration
)

data class AuthResponse(
    @SerializedName("access_token") val accessToken: String,
    @SerializedName("token_type") val tokenType: String,
    @SerializedName("expires_in") val expiresIn: Int,
    @SerializedName("user_id") val userId: String,
    @SerializedName("device_id") val deviceId: String
)

// Motion Data Ingestion Models
data class WindowFeature(
    @SerializedName("start_ts_ms") val startTsMs: Long,
    @SerializedName("end_ts_ms") val endTsMs: Long,
    @SerializedName("mean_speed_mps") val meanSpeedMps: Double,
    @SerializedName("rms_vert") val rmsVert: Double,
    @SerializedName("jerk_rms") val jerkRms: Double,
    @SerializedName("psd_energy_3_15") val psdEnergy315: Double,
    val rwi: Double,
    @SerializedName("vehicle_class") val vehicleClass: VehicleClass,
    @SerializedName("edge_id") val edgeId: String?
)

data class IngestChunk(
    val mode: String = "WINDOW", // or "RAW"
    val windows: List<WindowFeature>,
    @SerializedName("schema_version") val schemaVersion: Int = 1
)

data class IngestResponse(
    val status: String,
    val processed: Int,
    val dedup: Boolean,
    val errors: List<String>
)

// Health Check Models
data class HealthResponse(
    val status: String,
    val service: String
)

data class DetailedHealthResponse(
    val status: String,
    val service: String,
    val version: String,
    val checks: Map<String, String>
)

// Error Models
data class ErrorResponse(
    val detail: String,
    @SerializedName("error_code") val errorCode: String? = null,
    val timestamp: String? = null
)

// UI State Models for Android
data class RouteComfortInfo(
    val rcsScore: Double,
    val totalDistance: Double,
    val estimatedTime: Double,
    val roughSegmentCount: Int,
    val confidenceLevel: String
)

data class LocationSuggestion(
    val displayName: String,
    val coordinates: LatLon,
    val placeType: String,
    val isRecent: Boolean = false,
    val isFavorite: Boolean = false
)