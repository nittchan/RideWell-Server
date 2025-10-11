"""
API routes for RideWell BLR server
"""

from fastapi import APIRouter, Depends
from databases import Database
import redis
import asyncio

from database import get_database
from config import settings

router = APIRouter()

# Redis connection
redis_client = redis.from_url(settings.redis_url, decode_responses=True)


@router.get("/health")
async def health_check():
    """Basic health check endpoint"""
    return {"status": "healthy", "service": "ridewell-blr-api"}


@router.get("/health/detailed")
async def detailed_health_check(db: Database = Depends(get_database)):
    """Detailed health check with external dependencies"""
    health_status = {
        "status": "healthy",
        "checks": {}
    }
    
    # Database check
    try:
        await db.execute("SELECT 1")
        health_status["checks"]["database"] = {"status": "healthy"}
    except Exception as e:
        health_status["checks"]["database"] = {"status": "unhealthy", "error": str(e)}
        health_status["status"] = "unhealthy"
    
    # PostGIS check
    try:
        result = await db.fetch_one("SELECT PostGIS_Version()")
        health_status["checks"]["postgis"] = {
            "status": "healthy", 
            "version": result[0] if result else "unknown"
        }
    except Exception as e:
        health_status["checks"]["postgis"] = {"status": "unhealthy", "error": str(e)}
        health_status["status"] = "unhealthy"
    
    # Redis check
    try:
        redis_client.ping()
        health_status["checks"]["redis"] = {"status": "healthy"}
    except Exception as e:
        health_status["checks"]["redis"] = {"status": "unhealthy", "error": str(e)}
        health_status["status"] = "unhealthy"
    
    return health_status


@router.get("/v1/geocode")
async def geocode_endpoint():
    """Geocoding endpoint (placeholder)"""
    return {"message": "Geocoding endpoint - implementation pending"}


@router.post("/v1/route")
async def route_endpoint():
    """Route planning endpoint (placeholder)"""
    return {"message": "Route planning endpoint - implementation pending"}


@router.get("/v1/edges")
async def edges_endpoint():
    """Edge comfort data endpoint (placeholder)"""
    return {"message": "Edge data endpoint - implementation pending"}


@router.post("/v1/ingest")
async def ingest_endpoint():
    """Data ingestion endpoint (placeholder)"""
    return {"message": "Data ingest endpoint - implementation pending"}
