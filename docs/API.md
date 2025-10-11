# RideWell BLR API Documentation

## Overview

The RideWell BLR API provides route comfort scoring based on crowd-sourced vibration data from car and bike riders. The API supports vehicle-class-specific scoring, time-windowed aggregations, and real-time data ingestion.

**Base URL**: `http://localhost:8000` (development)
**API Version**: `v1`
**Authentication**: JWT Bearer tokens

## Authentication

User registration returns a JWT token that must be included in protected endpoints:

```http
Authorization: Bearer <jwt_token>
```

## Core Endpoints

### 1. Geocoding

**POST** `/v1/geocode`

Geocode addresses with Bengaluru bias using Photon geocoding service.

**Request Body:**
```json
{
  "query": "Koramangala",
  "city": "bengaluru",
  "limit": 5
}
```

**Response:**
```json
{
  "results": [
    {
      "display_name": "Koramangala",
      "lat": 12.9357366,
      "lon": 77.624081,
      "importance": 0.5,
      "place_type": "district",
      "bbox": null
    }
  ],
  "query": "Koramangala"
}
```

### 2. Route Planning

**POST** `/v1/route`

Plan routes with comfort scoring using OpenRouteService integration.

**Request Body:**
```json
{
  "start": {"lat": 12.9357366, "lon": 77.624081},
  "end": {"lat": 12.9716, "lon": 77.5946},
  "profile": "driving-car",
  "vehicle_class": "car",
  "avoid_rough": false
}
```

**Response:**
```json
{
  "route_id": "r_abc123",
  "start": {"lat": 12.9357366, "lon": 77.624081},
  "end": {"lat": 12.9716, "lon": 77.5946},
  "distance_km": 4.2,
  "duration_min": 12,
  "rcs_score": 3.8,
  "vehicle_class": "car",
  "segments": [
    {
      "edge_id": "e_seg001",
      "geometry": [[77.624081, 12.9357366], [77.624123, 12.9358001]],
      "distance_m": 95.0,
      "rwi_score": 4.2,
      "confidence": 4,
      "passes": 25
    }
  ],
  "rough_segments": [2, 5, 8]
}
```

### 3. Edge Comfort Data

**GET** `/v1/edges`

Retrieve comfort data for specific road segments.

**Query Parameters:**
- `edge_ids`: Comma-separated edge IDs
- `window`: Time window (`24h`, `7d`, `30d`)
- `vehicle_class`: Vehicle type (`car`, `bike`)

**Example:**
```http
GET /v1/edges?edge_ids=e_test1,e_test2&window=7d&vehicle_class=car
```

**Response:**
```json
{
  "edges": [
    {
      "edge_id": "e_test1",
      "rwi_mean": 3.2,
      "rwi_p50": 3.4,
      "rwi_std": 0.8,
      "passes": 45,
      "device_count": 12,
      "last_seen": "2025-10-11T10:30:00Z",
      "confidence": 4
    }
  ],
  "window": "7d",
  "vehicle_class": "car",
  "cache_ttl": 300
}
```

### 4. User Registration

**POST** `/v1/users`

Register new user and device, returning JWT authentication token.

**Request Body:**
```json
{
  "user": {
    "handle": "testuser123",
    "consent_version": 1
  },
  "device": {
    "model": "iPhone 14",
    "os_version": "iOS 16.0",
    "vehicle_class": "car"
  }
}
```

**Response:**
```json
{
  "access_token": "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9...",
  "token_type": "bearer",
  "expires_in": 3600,
  "user_id": "u_abc123",
  "device_id": "d_def456"
}
```

### 5. Motion Data Ingestion

**POST** `/v1/ingest`

Ingest motion sensor data from mobile clients.

**Headers:**
- `X-Device-Id`: Device UUID
- `Idempotency-Key`: Optional deduplication key

**Request Body:**
```json
{
  "mode": "WINDOW",
  "windows": [
    {
      "start_ts_ms": 1728648000000,
      "end_ts_ms": 1728648003000,
      "mean_speed_mps": 8.5,
      "rms_vert": 0.15,
      "jerk_rms": 0.25,
      "psd_energy_3_15": 0.08,
      "rwi": 4.2,
      "vehicle_class": "car",
      "edge_id": "e_segment_123"
    }
  ],
  "schema_version": 1
}
```

**Response:**
```json
{
  "status": "ok",
  "processed": 1,
  "dedup": false,
  "errors": []
}
```

## Health Endpoints

### Basic Health Check

**GET** `/v1/health`

```json
{
  "status": "healthy",
  "service": "ridewell-api"
}
```

### Detailed Health Check

**GET** `/v1/health/detailed`

```json
{
  "status": "healthy",
  "service": "ridewell-api",
  "version": "0.1.0",
  "checks": {
    "database": "healthy",
    "redis": "healthy",
    "postgis": "healthy: 3.6 USE_GEOS=1 USE_PROJ=1 USE_STATS=1"
  }
}
```

## Data Models

### Core Types

```python
# Vehicle Classes
VehicleClass = Literal["car", "bike"]

# Time Windows  
AggWindow = Literal["24h", "7d", "30d"]

# Route Profiles
RouteProfile = Literal["driving-car", "cycling-regular"]

# Coordinates
class LatLon(BaseModel):
    lat: float = Field(..., ge=-90, le=90)
    lon: float = Field(..., ge=-180, le=180)
```

### RWI Scoring

The Ride Wellness Index (RWI) ranges from 0-5 where:
- **5**: Very smooth road
- **4**: Smooth road  
- **3**: Moderate comfort
- **2**: Rough road
- **1**: Very rough road
- **0**: Extremely poor conditions

RWI is computed from motion features:
```
RWI = clamp(5.0 - α * (w1*rms_vert' + w2*jerk_rms' + w3*energy_3_15'), 0, 5)
```

Where features are speed-normalized and vehicle-class specific.

## Error Handling

### Standard Error Response

```json
{
  "detail": "Error description",
  "error_code": "ROUTING_FAILED",
  "timestamp": "2025-10-11T10:30:00Z"
}
```

### Common HTTP Status Codes

- **200**: Success
- **400**: Bad Request (validation errors)
- **401**: Unauthorized (invalid/missing JWT)
- **404**: Not Found
- **422**: Unprocessable Entity (validation errors)
- **429**: Too Many Requests (rate limited)
- **500**: Internal Server Error

## Rate Limits

- **Public endpoints**: 60 requests/minute
- **Ingest endpoint**: 30 chunks/minute
- **Route planning**: 10 requests/minute

## Configuration

### Environment Variables

```bash
# Database
DATABASE_URL=postgresql://user:pass@host/db

# Authentication
JWT_SECRET=your-secret-key
JWT_EXPIRE_MINUTES=60

# External APIs
ROUTING_API_KEY=your-ors-key
GEOCODER_BASE_URL=https://photon.komoot.io

# Processing
MIN_PASSES=5
STALE_HOURS=24
```

## Development

### Interactive Documentation

Visit `http://localhost:8000/docs` for Swagger UI with:
- Interactive API testing
- Request/response schemas
- Authentication testing
- Example requests

### OpenAPI Schema

Download the OpenAPI schema at `http://localhost:8000/openapi.json` for:
- Client SDK generation
- API testing automation
- Documentation integration