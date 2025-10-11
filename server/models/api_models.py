"""
API request/response models for RideWell BLR endpoints.
Uses Pydantic v2 for validation and serialization.
"""
from datetime import datetime
from typing import List, Optional, Literal
from pydantic import BaseModel, Field, validator
from enum import Enum


# Enums
class VehicleClass(str, Enum):
    CAR = "car"
    BIKE = "bike"


class AggWindow(str, Enum):
    H24 = "24h" 
    D7 = "7d"
    D30 = "30d"


class RouteProfile(str, Enum):
    DRIVING = "driving-car"
    CYCLING = "cycling-regular"


# Common models
class LatLon(BaseModel):
    lat: float = Field(..., ge=-90, le=90, description="Latitude in degrees")
    lon: float = Field(..., ge=-180, le=180, description="Longitude in degrees")


class BoundingBox(BaseModel):
    min_lat: float = Field(..., ge=-90, le=90)
    min_lon: float = Field(..., ge=-180, le=180)
    max_lat: float = Field(..., ge=-90, le=90)
    max_lon: float = Field(..., ge=-180, le=180)


# Geocoding API models
class GeocodeRequest(BaseModel):
    query: str = Field(..., min_length=1, max_length=500, description="Address or place name")
    city_bias: Optional[str] = Field(None, description="City to bias results towards")
    bbox: Optional[BoundingBox] = Field(None, description="Bounding box to limit results")
    limit: int = Field(5, ge=1, le=20, description="Maximum number of results")


class GeocodeResult(BaseModel):
    display_name: str = Field(..., description="Human-readable address")
    lat: float = Field(..., ge=-90, le=90)
    lon: float = Field(..., ge=-180, le=180)
    importance: float = Field(..., ge=0, le=1, description="Relevance score")
    place_type: str = Field(..., description="Type of place (house, street, city, etc)")
    bbox: Optional[BoundingBox] = Field(None)


class GeocodeResponse(BaseModel):
    results: List[GeocodeResult] = Field(..., description="Geocoding results")
    query: str = Field(..., description="Original query")


# Route API models
class RouteRequest(BaseModel):
    start: LatLon = Field(..., description="Route start coordinates")
    end: LatLon = Field(..., description="Route end coordinates")
    profile: RouteProfile = Field(RouteProfile.DRIVING, description="Routing profile")
    vehicle_class: VehicleClass = Field(VehicleClass.CAR, description="Vehicle type for comfort scoring")
    avoid_rough: bool = Field(False, description="Avoid rough road segments when possible")
    
    @validator('start', 'end')
    def validate_coordinates(cls, v):
        # Add validation for Bengaluru bounding box if needed
        return v


class RouteSegment(BaseModel):
    edge_id: str = Field(..., description="Unique edge identifier")
    geometry: List[List[float]] = Field(..., description="Segment geometry as [[lon,lat], ...]")
    distance_m: float = Field(..., ge=0, description="Segment length in meters")
    rwi_score: Optional[float] = Field(None, ge=0, le=5, description="Ride Wellness Index (0-5)")
    confidence: Optional[int] = Field(None, ge=0, le=5, description="Data confidence level")
    passes: Optional[int] = Field(None, ge=0, description="Number of recorded passes")


class RouteResponse(BaseModel):
    route_id: str = Field(..., description="Unique route identifier for caching")
    distance_m: float = Field(..., ge=0, description="Total route distance in meters")
    duration_s: float = Field(..., ge=0, description="Estimated travel time in seconds")
    rcs_score: Optional[float] = Field(None, ge=0, le=5, description="Route Comfort Score")
    geometry: List[List[float]] = Field(..., description="Full route geometry")
    segments: List[RouteSegment] = Field(..., description="Route segments with comfort data")
    rough_segments: List[int] = Field([], description="Indices of segments with low RWI")
    created_at: datetime = Field(default_factory=datetime.utcnow)


# Edges API models  
class EdgeQuery(BaseModel):
    edge_ids: List[str] = Field(..., min_items=1, max_items=100, description="Edge IDs to query")
    window: AggWindow = Field(AggWindow.D7, description="Time window for aggregated data")
    vehicle_class: VehicleClass = Field(VehicleClass.CAR, description="Vehicle class filter")


class EdgeComfortData(BaseModel):
    edge_id: str = Field(..., description="Edge identifier")
    rwi_mean: Optional[float] = Field(None, ge=0, le=5, description="Mean RWI score")
    rwi_p50: Optional[float] = Field(None, ge=0, le=5, description="Median RWI score") 
    rwi_std: Optional[float] = Field(None, ge=0, description="RWI standard deviation")
    passes: int = Field(0, ge=0, description="Number of recorded passes")
    device_count: int = Field(0, ge=0, description="Number of unique devices")
    last_seen: Optional[datetime] = Field(None, description="Last data update")
    confidence: int = Field(0, ge=0, le=5, description="Overall confidence score")


class EdgesResponse(BaseModel):
    edges: List[EdgeComfortData] = Field(..., description="Comfort data for requested edges")
    window: AggWindow = Field(..., description="Time window used")
    vehicle_class: VehicleClass = Field(..., description="Vehicle class used")
    cache_ttl: int = Field(300, ge=0, description="Response cache TTL in seconds")


# User management models
class UserRegistration(BaseModel):
    handle: str = Field(..., min_length=3, max_length=50, pattern=r"^[a-zA-Z0-9_-]+$")
    consent_version: int = Field(1, ge=1, description="Privacy policy version accepted")


class DeviceRegistration(BaseModel):
    model: Optional[str] = Field(None, max_length=100, description="Device model")
    os_version: Optional[str] = Field(None, max_length=50, description="OS version")
    vehicle_class: VehicleClass = Field(VehicleClass.CAR, description="Primary vehicle type")


class AuthResponse(BaseModel):
    access_token: str = Field(..., description="JWT access token")
    token_type: str = Field("bearer", description="Token type")
    expires_in: int = Field(..., description="Token expiration in seconds")
    user_id: str = Field(..., description="User UUID")
    device_id: str = Field(..., description="Device UUID")


# Motion data ingest models (using protobuf in practice)
class WindowFeature(BaseModel):
    start_ts_ms: int = Field(..., ge=0, description="Window start timestamp (ms)")
    end_ts_ms: int = Field(..., ge=0, description="Window end timestamp (ms)")  
    mean_speed_mps: float = Field(..., ge=0, description="Mean speed (m/s)")
    rms_vert: float = Field(..., ge=0, description="Vertical RMS acceleration")
    jerk_rms: float = Field(..., ge=0, description="RMS jerk magnitude")
    psd_energy_3_15: float = Field(..., ge=0, description="PSD energy 3-15Hz band")
    rwi: float = Field(..., ge=0, le=5, description="Computed RWI score")
    vehicle_class: VehicleClass = Field(..., description="Vehicle class used")
    edge_id: Optional[str] = Field(None, description="Map-matched edge ID")
    
    @validator('end_ts_ms')
    def end_after_start(cls, v, values):
        if 'start_ts_ms' in values and v <= values['start_ts_ms']:
            raise ValueError('end_ts_ms must be after start_ts_ms')
        return v


class IngestChunk(BaseModel):
    mode: Literal["WINDOW", "RAW"] = Field("WINDOW", description="Data upload mode")
    windows: List[WindowFeature] = Field(..., min_items=1, max_items=1000)
    schema_version: int = Field(1, description="Data schema version")


class IngestResponse(BaseModel):
    status: str = Field("ok", description="Processing status")
    processed: int = Field(..., ge=0, description="Number of windows processed")
    dedup: bool = Field(False, description="Whether this was a duplicate request")
    errors: List[str] = Field([], description="Processing errors")


# Error models
class ErrorDetail(BaseModel):
    type: str = Field(..., description="Error type")
    message: str = Field(..., description="Human-readable error message") 
    field: Optional[str] = Field(None, description="Field causing validation error")


class ErrorResponse(BaseModel):
    error: str = Field(..., description="Error category")
    message: str = Field(..., description="Error description")
    details: Optional[List[ErrorDetail]] = Field(None, description="Detailed error information")
    request_id: Optional[str] = Field(None, description="Request correlation ID")