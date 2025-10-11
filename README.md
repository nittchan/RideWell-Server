# RideWell BLR - Backend Server

## Overview
FastAPI backend server for RideWell BLR, providing Route Comfort Score (RCS) APIs for Bengaluru car and bike riders. The system processes crowd-sourced vibration data to compute road comfort metrics.

## Features
- **Route Planning API**: Generate routes with comfort scores using OpenRouteService integration
- **Comfort Data Ingestion**: Process motion sensor data from Android clients
- **Real-time Aggregation**: Compute rolling 24h/7d/30d comfort statistics per vehicle class
- **Heads-Up Alerts**: API for rough road segment detection during navigation
- **Edge-centric Data Model**: PostGIS-powered road network with stable segment IDs

## Architecture
- **FastAPI**: Async web framework with automatic API documentation
- **PostgreSQL + PostGIS**: Geospatial database for road network and comfort data
- **Redis**: Caching layer for route queries and aggregated data
- **Protobuf**: Efficient binary serialization for mobile data uploads
- **JWT Authentication**: Secure device and user management

## Quick Start

### Prerequisites
- Python 3.11+
- PostgreSQL 14+ with PostGIS extension
- Redis 6+

### Installation
```bash
# Create virtual environment
python3 -m venv venv
source venv/bin/activate  # On Windows: venv\Scripts\activate

# Install dependencies
pip install -r requirements.txt

# Generate protobuf files
python -m grpc_tools.protoc --python_out=proto/ --proto_path=proto proto/motion_data.proto proto/route_api.proto
```

### Database Setup
```bash
# Create database and user
createdb ridewell_db
psql -d ridewell_db -c "CREATE USER ridewell WITH PASSWORD 'ridewell';"
psql -d ridewell_db -c "GRANT ALL PRIVILEGES ON DATABASE ridewell_db TO ridewell;"

# Enable PostGIS and create schema
psql -d ridewell_db -c "CREATE EXTENSION IF NOT EXISTS postgis;"
psql -d ridewell_db -f sql/001_initial_schema.sql
```

### Configuration
Copy `.env.example` to `.env` and configure:
```bash
DATABASE_URL=postgresql://ridewell:ridewell@localhost/ridewell_db
JWT_SECRET=your-super-secret-key
ROUTING_API_KEY=your-openrouteservice-api-key
```

### Run Server
```bash
uvicorn main:app --reload --port 8000
```

API documentation available at: `http://localhost:8000/docs`

## API Endpoints

### Core APIs
- `GET /v1/health` - Health check
- `POST /v1/geocode` - Address to coordinates conversion
- `POST /v1/route` - Generate route with comfort scores
- `GET /v1/edges` - Fetch comfort data for road segments
- `POST /v1/ingest` - Upload motion sensor data (authenticated)

### User Management
- `POST /v1/users` - Register new user
- `POST /v1/auth/login` - Device authentication
- `GET /v1/favorites` - User's favorite routes (authenticated)

## Data Model

### Core Entities
- **Users**: Handle, consent tracking, device relationships
- **Devices**: Per-device settings including vehicle_class (car|bike)  
- **Edges**: Road segments with stable IDs and PostGIS geometry
- **Events**: Raw motion data windows mapped to road segments
- **Aggregates**: Time-windowed comfort statistics per vehicle class

### Key Metrics
- **RWI (Ride Wellness Index)**: 0-5 comfort score per segment (higher = smoother)
- **RCS (Route Comfort Score)**: Length-weighted route aggregate
- **Confidence**: Gated by data recency, sample count, and device diversity

## Development

### Running Tests
```bash
pytest tests/ -v
```

### Code Quality
```bash
# Formatting
black .

# Linting  
ruff check .

# Type checking
mypy .
```

### Database Migrations
```bash
# Generate migration
alembic revision --autogenerate -m "description"

# Apply migration
alembic upgrade head
```

## Deployment

### Production Setup
- Use environment variables for all secrets
- Enable SSL/TLS with reverse proxy (nginx/traefik)
- Configure PostgreSQL connection pooling
- Set up Redis cluster for high availability
- Enable structured logging with log aggregation

### Performance Tuning
- Database: Optimize PostGIS indexes, partition by time windows
- Redis: Configure appropriate eviction policies  
- API: Enable response caching, rate limiting per client
- Workers: Scale ingest and aggregation processes independently

## Contributing
1. Fork the repository
2. Create feature branch (`git checkout -b feature/amazing-feature`)
3. Commit changes (`git commit -m 'Add amazing feature'`)
4. Push to branch (`git push origin feature/amazing-feature`)
5. Open Pull Request

## License
MIT License - see LICENSE file for details

## Support
For issues and questions, please open a GitHub issue or contact the development team.