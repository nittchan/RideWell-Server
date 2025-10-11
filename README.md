# RideWell BLR

Route Comfort Scoring app for Bengaluru using crowd-sourced vibration data

## Architecture

This project implements a comprehensive route comfort scoring system with:

- **Android Client**: Kotlin + Compose + Hilt for motion data collection and route visualization
- **FastAPI Backend**: Python server for data processing, aggregation, and route comfort scoring
- **PostgreSQL + PostGIS**: Geospatial database for storing road network and comfort data
- **Redis**: Caching layer for route and comfort data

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
# Copy and configure environment variables
cp server/.env.example server/.env
# Edit server/.env with your actual configuration
```

### 5. Generate Protobuf Files

```bash
# Generate Python protobuf classes
protoc --python_out=server/ proto/*.proto
```

### 6. Start the Server

```bash
# Run the FastAPI development server
cd server && uvicorn main:app --reload --host 0.0.0.0 --port 8000
```

### 7. Android Development

```bash
# Open Android project in Android Studio
open android/ in Android Studio
Sync Gradle files
Run on emulator or device
```

## API Endpoints

- `GET /health` - Basic health check
- `GET /health/detailed` - Detailed health check with dependencies
- `POST /v1/route` - Route planning with comfort scoring
- `GET /v1/edges` - Edge comfort data retrieval
- `POST /v1/ingest` - Motion data ingestion
- `GET /docs` - Interactive API documentation (development only)

## Development

### Server Development

The FastAPI server uses:
- **FastAPI** for web framework
- **SQLAlchemy + asyncpg** for database ORM
- **Redis** for caching
- **Pydantic** for data validation
- **GeoAlchemy2** for PostGIS integration

### Android Development

The Android app uses:
- **Jetpack Compose** for UI
- **Hilt** for dependency injection
- **Retrofit** for API communication
- **Coroutines + Flow** for async operations
- **Navigation Compose** for app navigation

### Database Schema

The database stores:
- **Users & Devices** - User accounts and device information
- **Road Network** - Edge-centric road segments with geometry
- **Motion Events** - Raw motion data from devices
- **Comfort Aggregates** - Processed comfort scores per time window
- **Route Cache** - Cached route computations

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
