# RideWell BLR

Route Comfort Scoring app for Bengaluru using crowd-sourced vibration data collected from car and bike riders. This system provides Route Comfort Scores (RCS) for navigation planning and real-time heads-up alerts for rough road segments.

## Architecture

This project implements a comprehensive route comfort scoring system with:

- **Android Client**: Kotlin + Compose + Hilt for motion data collection and route visualization
- **FastAPI Backend**: Python server with async PostgreSQL, Redis caching, and external API integration
- **PostgreSQL + PostGIS**: Geospatial database for edge-centric road network and time-windowed comfort data
- **Redis**: High-performance caching for routes and comfort scores
- **External APIs**: OpenRouteService for routing, Photon for geocoding

## Key Features

- **Vehicle-Class Support**: Separate comfort scoring for cars and bikes with class-specific normalization
- **Time-Windowed Data**: Rolling 24h/7d/30d aggregations with confidence-based filtering
- **Edge-Centric Model**: Small road segments (10-50m) with stable IDs for consistent routing
- **Real-time Processing**: Async data ingestion with idempotency and background aggregation
- **Route Comfort Scoring**: Length-weighted RWI aggregation with worst-segment identification

## Quick Start

### 1. System Dependencies

```bash
# Install required system packages
brew install postgresql@17 postgis redis protobuf
brew services start postgresql@17
brew services start redis
```

### 2. Database Setup

```bash
# Create and configure database
createdb ridewell_dev
psql ridewell_dev -c "CREATE EXTENSION IF NOT EXISTS postgis;"
psql ridewell_dev -f sql/001_initial_schema.sql
```

### 3. Python Environment

```bash
# Set up Python environment and dependencies
python3 -m venv venv
source venv/bin/activate
pip install -r server/requirements.txt
```

### 4. Environment Configuration

```bash
# Create environment configuration
cat > .env << 'EOF'
# Database Configuration
DATABASE_URL=postgresql://ridewell:ridewell@localhost/ridewell_db

# JWT Configuration  
JWT_SECRET=super-secret-jwt-key-change-in-production
JWT_ALGORITHM=HS256
JWT_EXPIRE_MINUTES=60

# Redis Configuration
REDIS_URL=redis://localhost:6379/0

# Routing Service Configuration
ROUTING_PROVIDER=openrouteservice
ROUTING_BASE_URL=https://api.openrouteservice.org
ROUTING_API_KEY=your-ors-api-key

# Geocoding Configuration
GEOCODER_BASE_URL=https://photon.komoot.io

# City Configuration
CITY_BBOX=77.3,12.7,77.9,13.2
CITY_NAME=bengaluru

# Processing Configuration
MIN_PASSES=5
STALE_HOURS=24
K_MIN_PASSES=3

# Feature Flags
HEADS_UP_ENABLED=true
TILES_ENABLED=false
DIAGNOSTIC_RAW_UPLOAD=false

# Environment
ENVIRONMENT=development
EOF
```

### 5. Generate Protobuf Files

```bash
# Generate Python protobuf classes
protoc --python_out=server/ proto/*.proto
```

### 6. Start the Server

```bash
# Run the FastAPI development server
cd server && uvicorn main:app --reload --port 8000

# Or with custom environment
cd server && PYTHONPATH=. uvicorn main:app --reload --port 8000
```

The API will be available at:
- **API Base**: http://localhost:8000
- **Swagger Documentation**: http://localhost:8000/docs
- **Health Check**: http://localhost:8000/v1/health

### 7. Android Development

```bash
# Open Android project in Android Studio
open android/ in Android Studio
Sync Gradle files
Run on emulator or device
```

## API Endpoints

### Core Functionality
- `POST /v1/geocode` - Photon-based geocoding with Bengaluru bias and bounding box filtering
- `POST /v1/route` - Route planning with OpenRouteService integration and comfort scoring
- `GET /v1/edges` - Edge comfort data retrieval with time windows and vehicle class filtering
- `POST /v1/users` - User registration with device pairing and JWT token generation
- `POST /v1/ingest` - Motion data ingestion with idempotency and batch processing

### Health & Monitoring
- `GET /v1/health` - Basic health check
- `GET /v1/health/detailed` - Detailed health check (PostgreSQL, PostGIS, Redis status)

### Development
- `GET /docs` - Interactive Swagger UI documentation
- `GET /openapi.json` - OpenAPI schema for API clients

## Development

### Server Development

The FastAPI server uses:
- **FastAPI 0.115.5** - Modern async web framework with automatic OpenAPI docs
- **SQLAlchemy 2.0.36 + asyncpg 0.30.0** - Async PostgreSQL ORM with connection pooling  
- **GeoAlchemy2 0.16.0** - PostGIS integration for geospatial queries
- **Redis 5.2.1** - High-performance caching and session storage
- **Pydantic 2.10.3** - Data validation and serialization with type safety
- **python-jose 3.3.0** - JWT token generation and validation
- **httpx 0.28.1** - Async HTTP client for external API integration
- **Shapely 2.0.6** - Geospatial geometry processing

### Android Development

The Android app uses:
- **Jetpack Compose** for UI
- **Hilt** for dependency injection
- **Retrofit** for API communication
- **Coroutines + Flow** for async operations
- **Navigation Compose** for app navigation

### Database Schema

The database uses an edge-centric model optimized for geospatial queries:

- **Users & Devices** - User accounts with device registration and vehicle class defaults
- **Road Network** - Edge-centric road segments (10-50m) with stable IDs and PostGIS geometry
- **Motion Events** - Raw windowed motion data with vehicle class tagging and device hashing
- **Comfort Aggregates** - Time-windowed RWI stats (24h/7d/30d) per edge and vehicle class
- **Route Cache** - Cached route computations with edge ID sequences and TTL

Key design patterns:
- **Vehicle Class Separation**: All data tagged with vehicle_class (car|bike) for class-specific scoring
- **Time Windows**: Rolling aggregations with confidence-based filtering by passes/device_count/recency
- **Edge ID Stability**: Consistent segment IDs across routing providers and map-matching services
- **Spatial Indexing**: GiST indexes on geometry columns for fast geospatial queries

## Current Implementation Status

### ✅ Completed
- **FastAPI Backend**: Complete implementation with all core endpoints
- **Database Integration**: PostgreSQL + PostGIS with full schema and models
- **Redis Caching**: Functional caching layer for performance optimization
- **Data Models**: Comprehensive Pydantic v2 models with validation
- **Authentication**: JWT token generation and validation system
- **Health Monitoring**: Database, Redis, and PostGIS health checks
- **API Documentation**: Auto-generated Swagger UI at `/docs`

### 🔧 In Progress  
- **OpenRouteService Integration**: API key configuration required for route planning
- **Android Client**: Development ready to begin with backend API available

### 📋 Next Steps
1. Configure OpenRouteService API key for route planning
2. Begin Android app development with Compose + Hilt
3. Implement background aggregation jobs for comfort data
4. Add comprehensive API testing and validation

### Testing the API

```bash
# Test geocoding
curl -X POST "http://localhost:8000/v1/geocode" \
  -H "Content-Type: application/json" \
  -d '{"query": "Koramangala", "city": "bengaluru"}'

# Test user registration  
curl -X POST "http://localhost:8000/v1/users" \
  -H "Content-Type: application/json" \
  -d '{
    "user": {"handle": "testuser123"}, 
    "device": {"model": "iPhone 14", "os_version": "iOS 16", "vehicle_class": "car"}
  }'

# Test health check
curl "http://localhost:8000/v1/health/detailed"
```

## Deployment

### Development
- Local PostgreSQL + PostGIS + Redis
- FastAPI with uvicorn auto-reload
- Android Studio for client development

### Production
- Dockerized FastAPI deployment
- Cloud PostgreSQL with PostGIS extension
- Redis Cloud or ElastiCache
- Google Play Store distribution

## Contributing

1. Fork the repository
2. Create a feature branch
3. Make your changes
4. Add tests
5. Submit a pull request

## License

[Your License Here]
