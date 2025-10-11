"""
Configuration settings for RideWell BLR API
Uses environment variables with sensible defaults.
"""
import os
from typing import Optional

from pydantic_settings import BaseSettings


class Settings(BaseSettings):
    """Application settings loaded from environment variables."""
    
    # Database
    database_url: str = "postgresql://localhost/ridewell_dev"
    database_pool_min_size: int = 5
    database_pool_max_size: int = 20
    
    # Redis
    redis_url: str = "redis://localhost:6379/0"
    
    # JWT Authentication
    jwt_secret: str = "dev-secret-change-in-production"
    jwt_algorithm: str = "HS256"
    jwt_expire_minutes: int = 60
    
    # External Services
    routing_provider: str = "openrouteservice"
    routing_base_url: str = "https://api.openrouteservice.org"
    routing_api_key: Optional[str] = None
    
    geocoder_base_url: str = "https://photon.komoot.io"
    
        # City Configuration
    city_name: str = "bengaluru"
    city_bbox: str = "77.3,12.7,77.9,13.2"
    
    # Processing Configuration
    min_passes: int = 5
    stale_hours: int = 24
    k_min_passes: int = 3
    
    # Feature Flags
    heads_up_enabled: bool = True
    tiles_enabled: bool = False
    diagnostic_raw_upload: bool = False
    
    # Environment
    environment: str = "development"
    
    # Data Quality Thresholds
    min_passes: int = 5
    min_devices: int = 2
    stale_hours: int = 24
    
    # Rate Limiting
    rate_limit_per_minute: int = 60
    ingest_chunks_per_minute: int = 30
    
    # Caching
    route_cache_ttl: int = 3600  # 1 hour
    edges_cache_ttl: int = 300   # 5 minutes
    
    # Heads-up Navigation
    heads_up_enabled: bool = True
    heads_up_distance_m: int = 200
    heads_up_min_confidence: int = 3
    
    # Development/Debug
    debug: bool = False
    log_level: str = "INFO"
    
    class Config:
        env_file = ".env"
        env_file_encoding = "utf-8"


# Global settings instance
settings = Settings()