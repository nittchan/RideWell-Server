"""
Configuration management for RideWell BLR server
"""

from pydantic_settings import BaseSettings
from typing import List


class Settings(BaseSettings):
    # Database
    database_url: str = "postgresql+asyncpg://postgres:password@localhost:5432/ridewell_dev"
    
    # Redis
    redis_url: str = "redis://localhost:6379/0"
    
    # JWT
    jwt_secret: str = "your-super-secret-jwt-key-change-in-production"
    jwt_algorithm: str = "HS256"
    jwt_access_token_expire_minutes: int = 30
    
    # External APIs
    routing_provider: str = "openrouteservice"
    routing_base_url: str = "https://api.openrouteservice.org"
    routing_api_key: str = ""
    geocoder_base_url: str = "https://photon.komoot.io"
    
    # City configuration
    city_bbox: str = "77.4601,12.8339,77.7847,13.1394"
    
    # Data processing
    min_passes: int = 5
    stale_hours: int = 24
    confidence_threshold: int = 3
    
    # Server
    host: str = "0.0.0.0"
    port: int = 8000
    debug: bool = True
    
    # CORS
    allowed_origins: List[str] = ["http://localhost:3000", "http://localhost:8080"]
    
    # Rate limiting
    rate_limit_per_minute: int = 60
    ingest_rate_limit_per_minute: int = 30

    class Config:
        env_file = ".env"


settings = Settings()
