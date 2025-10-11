"""
RideWell BLR FastAPI Server
Main application entry point with health checks and basic setup.
"""
import os
from contextlib import asynccontextmanager
from typing import AsyncGenerator

import asyncpg
from fastapi import FastAPI, HTTPException
from fastapi.middleware.cors import CORSMiddleware
import redis.asyncio as redis

from database import init_db_pool, close_db_pool, get_db_pool
from config import settings
from api.routes import router as api_router


@asynccontextmanager
async def lifespan(app: FastAPI) -> AsyncGenerator[None, None]:
    """Startup and shutdown events."""
    # Startup: Initialize database and Redis connections
    await init_db_pool(settings.database_url)
    app.state.redis = await redis.from_url(settings.redis_url)
    
    yield
    
    # Shutdown: Close connections
    await close_db_pool()
    await app.state.redis.close()


app = FastAPI(
    title="RideWell BLR API",
    description="Route comfort scoring API for Bengaluru",
    version="0.1.0",
    lifespan=lifespan
)

# Include API routes
app.include_router(api_router)

# CORS middleware
app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],  # Configure properly for production
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)


@app.get("/v1/health")
async def health_check():
    """Basic health check endpoint."""
    return {"status": "healthy", "service": "ridewell-api"}


@app.get("/v1/health/detailed")
async def detailed_health_check():
    """Detailed health check with dependency status."""
    health_status = {
        "status": "healthy",
        "service": "ridewell-api",
        "version": "0.1.0",
        "checks": {}
    }
    
    # Check database connection
    try:
        pool = get_db_pool()
        async with pool.acquire() as conn:
            result = await conn.fetchval("SELECT 1")
            health_status["checks"]["database"] = "healthy" if result == 1 else "unhealthy"
    except Exception as e:
        health_status["checks"]["database"] = f"unhealthy: {str(e)}"
        health_status["status"] = "unhealthy"
    
    # Check Redis connection
    try:
        await app.state.redis.ping()
        health_status["checks"]["redis"] = "healthy"
    except Exception as e:
        health_status["checks"]["redis"] = f"unhealthy: {str(e)}"
        health_status["status"] = "unhealthy"
    
    # Check PostGIS extension
    try:
        pool = get_db_pool()
        async with pool.acquire() as conn:
            result = await conn.fetchval("SELECT PostGIS_Version()")
            health_status["checks"]["postgis"] = f"healthy: {result}"
    except Exception as e:
        health_status["checks"]["postgis"] = f"unhealthy: {str(e)}"
        health_status["status"] = "unhealthy"
    
    if health_status["status"] == "unhealthy":
        raise HTTPException(status_code=503, detail=health_status)
    
    return health_status


@app.get("/")
async def root():
    """Root endpoint with API information."""
    return {
        "message": "RideWell BLR API",
        "version": "0.1.0",
        "docs": "/docs",
        "health": "/health"
    }


if __name__ == "__main__":
    import uvicorn
    uvicorn.run(
        "main:app",
        host="0.0.0.0",
        port=8000,
        reload=True,
        log_level="info"
    )