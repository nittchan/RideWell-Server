package com.ridewell.blr.ui.screen.route

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ridewell.blr.data.api.ApiResult
import com.ridewell.blr.data.model.*
import com.ridewell.blr.data.repository.RideWellRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * ViewModel for Route Planning Screen
 * Manages route planning state and business logic
 */
@HiltViewModel
class RouteViewModel @Inject constructor(
    private val repository: RideWellRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(RouteUiState())
    val uiState: StateFlow<RouteUiState> = _uiState.asStateFlow()

    init {
        // Load user's preferred vehicle class
        val preferredVehicleClass = repository.getCurrentVehicleClass() ?: VehicleClass.CAR
        _uiState.value = _uiState.value.copy(selectedVehicleClass = preferredVehicleClass)
    }

    fun setFromLocation(location: String) {
        _uiState.value = _uiState.value.copy(
            fromLocation = location,
            error = null
        )
    }

    fun setToLocation(location: String) {
        _uiState.value = _uiState.value.copy(
            toLocation = location,
            error = null
        )
    }

    fun setVehicleClass(vehicleClass: VehicleClass) {
        _uiState.value = _uiState.value.copy(selectedVehicleClass = vehicleClass)
        repository.setVehicleClass(vehicleClass)
    }

    fun swapLocations() {
        val currentState = _uiState.value
        _uiState.value = currentState.copy(
            fromLocation = currentState.toLocation,
            toLocation = currentState.fromLocation
        )
    }

    fun planRoute() {
        val currentState = _uiState.value
        
        if (currentState.fromLocation.isBlank() || currentState.toLocation.isBlank()) {
            _uiState.value = currentState.copy(error = "Please enter both start and destination locations")
            return
        }

        _uiState.value = currentState.copy(
            isLoading = true,
            error = null,
            routeResult = null
        )

        viewModelScope.launch {
            try {
                // Step 1: Geocode both locations
                val fromResult = repository.searchLocations(currentState.fromLocation, "bengaluru")
                val toResult = repository.searchLocations(currentState.toLocation, "bengaluru")

                when {
                    fromResult is ApiResult.Error || fromResult is ApiResult.NetworkError || fromResult is ApiResult.HttpError -> {
                        _uiState.value = currentState.copy(
                            isLoading = false,
                            error = "Could not find starting location: ${getErrorMessage(fromResult)}"
                        )
                        return@launch
                    }
                    
                    toResult is ApiResult.Error || toResult is ApiResult.NetworkError || toResult is ApiResult.HttpError -> {
                        _uiState.value = currentState.copy(
                            isLoading = false,
                            error = "Could not find destination: ${getErrorMessage(toResult)}"
                        )
                        return@launch
                    }
                }

                val fromSuccess = fromResult as ApiResult.Success
                val toSuccess = toResult as ApiResult.Success

                if (fromSuccess.data.isEmpty()) {
                    _uiState.value = currentState.copy(
                        isLoading = false,
                        error = "No results found for starting location"
                    )
                    return@launch
                }

                if (toSuccess.data.isEmpty()) {
                    _uiState.value = currentState.copy(
                        isLoading = false,
                        error = "No results found for destination"
                    )
                    return@launch
                }

                // Use the first (best) result for each location
                val fromCoords = fromSuccess.data.first().let { LatLon(it.lat, it.lon) }
                val toCoords = toSuccess.data.first().let { LatLon(it.lat, it.lon) }

                // Step 2: Plan the route
                val routeResult = repository.planRoute(
                    start = fromCoords,
                    end = toCoords,
                    vehicleClass = currentState.selectedVehicleClass,
                    avoidRough = false
                )

                when (routeResult) {
                    is ApiResult.Success -> {
                        val route = routeResult.data
                        val comfortLevel = route.rcsScore?.let { repository.formatComfortLevel(it) }
                        val roughSegmentCount = repository.identifyRoughSegments(route.segments).size

                        _uiState.value = currentState.copy(
                            isLoading = false,
                            routeResult = RouteUiState.RouteResult(
                                routeId = route.routeId,
                                distanceKm = String.format("%.1f", route.distanceKm),
                                durationMin = String.format("%.0f", route.durationMin),
                                comfortScore = route.rcsScore,
                                comfortLevel = comfortLevel ?: "Unknown",
                                roughSegments = roughSegmentCount,
                                segments = route.segments
                            ),
                            error = null
                        )
                    }
                    
                    is ApiResult.Error, is ApiResult.NetworkError, is ApiResult.HttpError -> {
                        _uiState.value = currentState.copy(
                            isLoading = false,
                            error = "Route planning failed: ${getErrorMessage(routeResult)}"
                        )
                    }
                }

            } catch (e: Exception) {
                _uiState.value = currentState.copy(
                    isLoading = false,
                    error = "Unexpected error: ${e.message}"
                )
            }
        }
    }

    private fun getErrorMessage(result: ApiResult<*>): String {
        return when (result) {
            is ApiResult.Error -> result.message
            is ApiResult.NetworkError -> result.message
            is ApiResult.HttpError -> "HTTP ${result.code}: ${result.message}"
            else -> "Unknown error"
        }
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(error = null)
    }

    fun clearRoute() {
        _uiState.value = _uiState.value.copy(
            routeResult = null,
            error = null
        )
    }
}

/**
 * UI State for Route Planning Screen
 */
data class RouteUiState(
    val fromLocation: String = "",
    val toLocation: String = "",
    val selectedVehicleClass: VehicleClass = VehicleClass.CAR,
    val isLoading: Boolean = false,
    val routeResult: RouteResult? = null,
    val error: String? = null
) {
    data class RouteResult(
        val routeId: String,
        val distanceKm: String,
        val durationMin: String,
        val comfortScore: Double?,
        val comfortLevel: String,
        val roughSegments: Int,
        val segments: List<RouteSegment>
    )
}