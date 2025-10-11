package com.ridewell.blr.ui.screen.route

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.ridewell.blr.data.model.VehicleClass
import com.ridewell.blr.ui.theme.RideWellBLRTheme

/**
 * Route Planning Screen
 * Main interface for planning routes with comfort scoring
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RouteScreen(
    modifier: Modifier = Modifier,
    viewModel: RouteViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Title
        Text(
            text = "🚗 RideWell BLR",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.primary
        )
        
        Text(
            text = "Route Comfort Scoring for Bengaluru",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(8.dp))

        // Vehicle Class Selection
        VehicleClassSelector(
            selectedClass = uiState.selectedVehicleClass,
            onClassSelected = viewModel::setVehicleClass
        )

        // Location Input Section
        LocationInputSection(
            fromLocation = uiState.fromLocation,
            toLocation = uiState.toLocation,
            onFromLocationChanged = viewModel::setFromLocation,
            onToLocationChanged = viewModel::setToLocation,
            onSwapLocations = viewModel::swapLocations
        )

        // Route Planning Button
        Button(
            onClick = viewModel::planRoute,
            modifier = Modifier.fillMaxWidth(),
            enabled = uiState.fromLocation.isNotBlank() && 
                     uiState.toLocation.isNotBlank() && 
                     !uiState.isLoading
        ) {
            if (uiState.isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(if (uiState.isLoading) "Planning Route..." else "Plan Route")
        }

        // Route Results
        RouteResultsSection(
            routeResult = uiState.routeResult,
            error = uiState.error
        )
    }
}

@Composable
private fun VehicleClassSelector(
    selectedClass: VehicleClass,
    onClassSelected: (VehicleClass) -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Text(
                text = "Vehicle Type",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            
            Spacer(modifier = Modifier.height(8.dp))
            
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VehicleClass.values().forEach { vehicleClass ->
                    FilterChip(
                        onClick = { onClassSelected(vehicleClass) },
                        label = { 
                            Text(
                                text = when (vehicleClass) {
                                    VehicleClass.CAR -> "🚗 Car"
                                    VehicleClass.BIKE -> "🏍️ Bike"
                                }
                            ) 
                        },
                        selected = selectedClass == vehicleClass
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LocationInputSection(
    fromLocation: String,
    toLocation: String,
    onFromLocationChanged: (String) -> Unit,
    onToLocationChanged: (String) -> Unit,
    onSwapLocations: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Route Details",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // From Location
            OutlinedTextField(
                value = fromLocation,
                onValueChange = onFromLocationChanged,
                label = { Text("From") },
                placeholder = { Text("Enter starting location") },
                leadingIcon = {
                    Icon(Icons.Default.MyLocation, contentDescription = "From location")
                },
                keyboardOptions = KeyboardOptions(
                    imeAction = ImeAction.Next
                ),
                modifier = Modifier.fillMaxWidth()
            )

            // Swap Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center
            ) {
                IconButton(
                    onClick = onSwapLocations
                ) {
                    Icon(
                        Icons.Default.Search, // Using Search as swap icon for now
                        contentDescription = "Swap locations",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            // To Location
            OutlinedTextField(
                value = toLocation,
                onValueChange = onToLocationChanged,
                label = { Text("To") },
                placeholder = { Text("Enter destination") },
                leadingIcon = {
                    Icon(Icons.Default.LocationOn, contentDescription = "To location")
                },
                keyboardOptions = KeyboardOptions(
                    imeAction = ImeAction.Done
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun RouteResultsSection(
    routeResult: RouteUiState.RouteResult?,
    error: String?,
    modifier: Modifier = Modifier
) {
    when {
        error != null -> {
            Card(
                modifier = modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp)
                ) {
                    Text(
                        text = "Error",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }
        
        routeResult != null -> {
            Card(
                modifier = modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Route Summary",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Distance:")
                        Text("${routeResult.distanceKm} km")
                    }
                    
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Duration:")
                        Text("${routeResult.durationMin} min")
                    }
                    
                    if (routeResult.comfortScore != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Comfort Score:")
                            Text(
                                text = "${routeResult.comfortScore}/5.0",
                                color = when {
                                    routeResult.comfortScore >= 4.0 -> MaterialTheme.colorScheme.primary
                                    routeResult.comfortScore >= 3.0 -> MaterialTheme.colorScheme.secondary
                                    else -> MaterialTheme.colorScheme.error
                                }
                            )
                        }
                        
                        Text(
                            text = routeResult.comfortLevel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    
                    if (routeResult.roughSegments > 0) {
                        Text(
                            text = "⚠️ ${routeResult.roughSegments} rough segments detected",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
fun RouteScreenPreview() {
    RideWellBLRTheme {
        RouteScreen()
    }
}