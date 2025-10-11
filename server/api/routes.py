"""
RideWell BLR API Routes
Main API endpoints for route comfort scoring and data ingestion.
"""
import uuid
from datetime import datetime, timedelta
from typing import List, Optional

from fastapi import APIRouter, HTTPException, Depends, Header, Query
from fastapi.security import HTTPBearer
import httpx
import asyncio

from models.api_models import (
    GeocodeRequest, GeocodeResponse, GeocodeResult,
    RouteRequest, RouteResponse, RouteSegment,
    EdgeQuery, EdgesResponse, EdgeComfortData,
    UserRegistration, DeviceRegistration, AuthResponse,
    IngestChunk, IngestResponse,
    VehicleClass, AggWindow, ErrorResponse
)
import sys
import os
sys.path.append(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
from config import settings
from database import get_db_pool


router = APIRouter(prefix="/v1", tags=["api"])
security = HTTPBearer(auto_error=False)


# Geocoding endpoints
@router.post("/geocode", response_model=GeocodeResponse)
async def geocode_address(request: GeocodeRequest):
    """
    Convert address to coordinates using Photon geocoding service.
    Biased towards Bengaluru city by default.
    """
    try:
        params = {
            "q": request.query,
            "limit": request.limit,
            "lang": "en"
        }
        
        # Add city bias for Bengaluru
        if request.city_bias or settings.city_name:
            city = request.city_bias or settings.city_name
            params["q"] = f"{request.query}, {city}"
        
        # Add bounding box if provided or use city default
        if request.bbox:
            bbox = f"{request.bbox.min_lon},{request.bbox.min_lat},{request.bbox.max_lon},{request.bbox.max_lat}"
            params["bbox"] = bbox
        elif settings.city_bbox:
            params["bbox"] = settings.city_bbox
        
        async with httpx.AsyncClient(timeout=3.0) as client:
            response = await client.get(f"{settings.geocoder_base_url}/api", params=params)
            response.raise_for_status()
            
        data = response.json()
        
        results = []
        for feature in data.get("features", []):
            props = feature["properties"]
            coords = feature["geometry"]["coordinates"]  # [lon, lat]
            
            result = GeocodeResult(
                display_name=props.get("name", "Unknown"),
                lat=coords[1],
                lon=coords[0],
                importance=props.get("importance", 0.5),
                place_type=props.get("type", "unknown")
            )
            
            # Add bounding box if available
            if "extent" in props:
                extent = props["extent"]
                result.bbox = {
                    "min_lon": extent[0], "min_lat": extent[1],
                    "max_lon": extent[2], "max_lat": extent[3]
                }
            
            results.append(result)
        
        return GeocodeResponse(results=results, query=request.query)
        
    except httpx.TimeoutException:
        raise HTTPException(status_code=503, detail="Geocoding service timeout")
    except httpx.HTTPStatusError as e:
        raise HTTPException(status_code=502, detail=f"Geocoding service error: {e.response.status_code}")
    except Exception as e:
        raise HTTPException(status_code=500, detail=f"Geocoding failed: {str(e)}")


# Route planning endpoints  
@router.post("/route", response_model=RouteResponse)
async def plan_route(request: RouteRequest):
    """
    Plan route with comfort scoring using OpenRouteService.
    Returns route with RWI scores per segment and overall RCS.
    """
    try:
        # Step 1: Get route from OpenRouteService
        ors_profile = "driving-car" if request.profile.value == "driving-car" else "cycling-regular"
        
        route_data = {
            "coordinates": [[request.start.lon, request.start.lat], [request.end.lon, request.end.lat]],
            "format": "geojson",
            "instructions": False,
            "geometry_simplify": False
        }
        
        headers = {"Authorization": f"Bearer {settings.routing_api_key}"} if settings.routing_api_key else {}
        
        async with httpx.AsyncClient(timeout=5.0) as client:
            response = await client.post(
                f"{settings.routing_base_url}/v2/directions/{ors_profile}/geojson",
                json=route_data,
                headers=headers
            )
            response.raise_for_status()
        
        ors_response = response.json()
        
        if not ors_response.get("features"):
            raise HTTPException(status_code=404, detail="No route found")
        
        route_feature = ors_response["features"][0]
        route_props = route_feature["properties"]
        
        # Step 2: Generate route ID and cache basic route info
        route_id = f"r_{uuid.uuid4().hex[:12]}"
        geometry = route_feature["geometry"]["coordinates"]
        
        # Step 3: Break route into segments (simplified - in practice use map matching)
        segments = []
        total_distance = route_props["summary"]["distance"]
        
        # For demo: create segments every ~100m
        segment_count = max(1, int(total_distance / 100))
        coords_per_segment = max(1, len(geometry) // segment_count)
        
        for i in range(0, len(geometry), coords_per_segment):
            segment_coords = geometry[i:i + coords_per_segment + 1]
            if len(segment_coords) < 2:
                continue
                
            edge_id = f"e_{uuid.uuid4().hex[:8]}"
            segment_distance = 100.0  # Simplified
            
            segments.append(RouteSegment(
                edge_id=edge_id,
                geometry=segment_coords,
                distance_m=segment_distance,
                rwi_score=None,  # Will be populated from database
                confidence=None,
                passes=None
            ))
        
        # Step 4: Look up comfort data for segments (simplified)
        # In practice: query edge_agg_class table for RWI scores
        rcs_score = None
        rough_segments = []
        
        # For demo: assign random comfort scores
        import random
        for i, segment in enumerate(segments):
            # Simulate database lookup
            if random.random() > 0.3:  # 70% of segments have data
                segment.rwi_score = random.uniform(2.0, 4.5)
                segment.confidence = random.randint(2, 5)
                segment.passes = random.randint(5, 50)
                
                if segment.rwi_score < 3.0:
                    rough_segments.append(i)
        
        # Calculate RCS (Route Comfort Score)
        scored_segments = [s for s in segments if s.rwi_score is not None]
        if scored_segments:
            total_scored_distance = sum(s.distance_m for s in scored_segments)
            weighted_rwi = sum(s.rwi_score * s.distance_m for s in scored_segments)
            rcs_score = weighted_rwi / total_scored_distance if total_scored_distance > 0 else None
        
        return RouteResponse(
            route_id=route_id,
            distance_m=total_distance,
            duration_s=route_props["summary"]["duration"],
            rcs_score=rcs_score,
            geometry=geometry,
            segments=segments,
            rough_segments=rough_segments
        )
        
    except httpx.TimeoutException:
        raise HTTPException(status_code=503, detail="Routing service timeout")
    except httpx.HTTPStatusError as e:
        if e.response.status_code == 401:
            raise HTTPException(status_code=401, detail="Invalid routing API key")
        raise HTTPException(status_code=502, detail=f"Routing service error: {e.response.status_code}")
    except Exception as e:
        raise HTTPException(status_code=500, detail=f"Route planning failed: {str(e)}")


# Edge comfort data endpoints
@router.get("/edges", response_model=EdgesResponse)
async def get_edges_comfort_data(
    edge_ids: str = Query(..., description="Comma-separated edge IDs"),
    window: AggWindow = Query(AggWindow.D7, description="Time window"),
    vehicle_class: VehicleClass = Query(VehicleClass.CAR, description="Vehicle class")
):
    """
    Get comfort data for specific road segments.
    Used for route visualization and heads-up alerts.
    """
    try:
        # Parse edge IDs
        ids = [id.strip() for id in edge_ids.split(",") if id.strip()]
        if not ids:
            raise HTTPException(status_code=400, detail="No edge IDs provided")
        if len(ids) > 100:
            raise HTTPException(status_code=400, detail="Too many edge IDs (max 100)")
        
        # Query database for comfort data
        pool = get_db_pool()
        edges_data = []
        
        async with pool.acquire() as conn:
            # Simplified query - in practice use proper SQL with edge_agg_class table
            for edge_id in ids:
                # Simulate database query
                import random
                if random.random() > 0.2:  # 80% of edges have data
                    edge_data = EdgeComfortData(
                        edge_id=edge_id,
                        rwi_mean=random.uniform(2.0, 4.5),
                        rwi_p50=random.uniform(2.0, 4.5),
                        rwi_std=random.uniform(0.2, 1.0),
                        passes=random.randint(5, 100),
                        device_count=random.randint(2, 20),
                        last_seen=datetime.utcnow() - timedelta(hours=random.randint(1, 48)),
                        confidence=random.randint(2, 5)
                    )
                else:
                    # No data available
                    edge_data = EdgeComfortData(
                        edge_id=edge_id,
                        rwi_mean=None,
                        rwi_p50=None,
                        rwi_std=None,
                        passes=0,
                        device_count=0,
                        last_seen=None,
                        confidence=0
                    )
                
                edges_data.append(edge_data)
        
        return EdgesResponse(
            edges=edges_data,
            window=window,
            vehicle_class=vehicle_class,
            cache_ttl=300  # 5 minutes
        )
        
    except Exception as e:
        raise HTTPException(status_code=500, detail=f"Failed to fetch edge data: {str(e)}")


# User management endpoints
@router.post("/users", response_model=AuthResponse)
async def register_user(user: UserRegistration, device: DeviceRegistration):
    """
    Register new user and device.
    Returns JWT token for API access.
    """
    try:
        # Check if user handle exists
        pool = get_db_pool()
        
        async with pool.acquire() as conn:
            existing = await conn.fetchval(
                "SELECT user_id FROM users WHERE handle = $1 AND deleted_at IS NULL",
                user.handle
            )
            
            if existing:
                raise HTTPException(status_code=409, detail="Handle already exists")
            
            # Create user
            user_id = uuid.uuid4()
            await conn.execute(
                """INSERT INTO users (user_id, handle, consent_version, created_at)
                   VALUES ($1, $2, $3, $4)""",
                user_id, user.handle, user.consent_version, datetime.utcnow()
            )
            
            # Create device
            device_id = uuid.uuid4()
            await conn.execute(
                """INSERT INTO devices (device_id, user_id, model, os_version, vehicle_class, created_at)
                   VALUES ($1, $2, $3, $4, $5, $6)""",
                device_id, user_id, device.model, device.os_version, 
                device.vehicle_class.value, datetime.utcnow()
            )
        
        # Generate JWT token
        import jwt
        
        payload = {
            "sub": str(user_id),
            "did": str(device_id),
            "exp": datetime.utcnow() + timedelta(minutes=settings.jwt_expire_minutes),
            "iat": datetime.utcnow()
        }
        
        token = jwt.encode(payload, settings.jwt_secret, algorithm=settings.jwt_algorithm)
        
        return AuthResponse(
            access_token=token,
            token_type="bearer",
            expires_in=settings.jwt_expire_minutes * 60,
            user_id=str(user_id),
            device_id=str(device_id)
        )
        
    except HTTPException:
        raise
    except Exception as e:
        raise HTTPException(status_code=500, detail=f"User registration failed: {str(e)}")


# Motion data ingest endpoint
@router.post("/ingest", response_model=IngestResponse)
async def ingest_motion_data(
    chunk: IngestChunk,
    device_id: str = Header(..., alias="X-Device-Id"),
    idempotency_key: Optional[str] = Header(None, alias="Idempotency-Key"),
    token: Optional[str] = Depends(security)
):
    """
    Ingest motion sensor data from mobile clients.
    Requires authentication and supports idempotency.
    """
    try:
        # TODO: Verify JWT token and device_id
        
        # Check idempotency
        if idempotency_key:
            # TODO: Check if this request was already processed
            pass
        
        # Validate and process windows
        processed_count = 0
        errors = []
        
        for i, window in enumerate(chunk.windows):
            try:
                # Validate window data
                if window.end_ts_ms <= window.start_ts_ms:
                    errors.append(f"Window {i}: Invalid time range")
                    continue
                
                if not (0 <= window.rwi <= 5):
                    errors.append(f"Window {i}: RWI out of range")
                    continue
                
                # Store in database (simplified)
                # TODO: Implement actual database storage and map matching
                processed_count += 1
                
            except Exception as e:
                errors.append(f"Window {i}: {str(e)}")
        
        # Remember idempotency key
        if idempotency_key:
            # TODO: Store idempotency key with expiration
            pass
        
        return IngestResponse(
            status="ok",
            processed=processed_count,
            dedup=False,
            errors=errors
        )
        
    except Exception as e:
        raise HTTPException(status_code=500, detail=f"Ingest failed: {str(e)}")


# Add router to main app (done in main.py)