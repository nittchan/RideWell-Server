# RideWell BLR Deployment Guide

## Overview

This guide covers deployment strategies for the RideWell BLR backend API from development through production environments.

## Development Deployment

### Prerequisites

**System Requirements:**
- Python 3.11+
- PostgreSQL 17 with PostGIS 3.6
- Redis 7+
- Git

**macOS Setup:**
```bash
# Install system dependencies
brew install postgresql@17 postgis redis protobuf
brew services start postgresql@17
brew services start redis

# Verify installations
psql --version  # Should show PostgreSQL 17.x
redis-server --version  # Should show Redis 7.x
```

**Ubuntu/Debian Setup:**
```bash
# Install PostgreSQL and PostGIS
sudo apt update
sudo apt install postgresql-17 postgresql-17-postgis-3 redis-server

# Start services
sudo systemctl start postgresql
sudo systemctl start redis-server
sudo systemctl enable postgresql
sudo systemctl enable redis-server
```

### Database Setup

```bash
# Create database and user
sudo -u postgres psql << 'EOF'
CREATE USER ridewell WITH PASSWORD 'ridewell';
CREATE DATABASE ridewell_db OWNER ridewell;
GRANT ALL PRIVILEGES ON DATABASE ridewell_db TO ridewell;
EOF

# Enable PostGIS extension
psql -U ridewell -d ridewell_db -c "CREATE EXTENSION IF NOT EXISTS postgis;"

# Run schema migrations
cd server && alembic upgrade head
```

### Application Setup

```bash
# Clone repository
git clone https://github.com/yourusername/ridewell-blr.git
cd ridewell-blr

# Create virtual environment
python3 -m venv venv
source venv/bin/activate

# Install dependencies
pip install -r server/requirements.txt

# Configure environment
cp .env.example .env
# Edit .env with your configuration

# Generate protobuf files
protoc --python_out=server/ proto/*.proto

# Start development server
cd server && uvicorn main:app --reload --port 8000
```

### Development Configuration

**.env (Development)**
```bash
# Database Configuration
DATABASE_URL=postgresql://ridewell:ridewell@localhost/ridewell_db

# JWT Configuration  
JWT_SECRET=dev-secret-change-in-production
JWT_ALGORITHM=HS256
JWT_EXPIRE_MINUTES=60

# Redis Configuration
REDIS_URL=redis://localhost:6379/0

# External APIs
ROUTING_PROVIDER=openrouteservice
ROUTING_BASE_URL=https://api.openrouteservice.org
ROUTING_API_KEY=your-development-api-key
GEOCODER_BASE_URL=https://photon.komoot.io

# City Configuration
CITY_BBOX=77.3,12.7,77.9,13.2
CITY_NAME=bengaluru

# Feature Flags
ENVIRONMENT=development
DEBUG=true
HEADS_UP_ENABLED=true
TILES_ENABLED=false
```

## Production Deployment

### Docker Deployment

**Dockerfile:**
```dockerfile
FROM python:3.11-slim

# Install system dependencies
RUN apt-get update && apt-get install -y \
    postgresql-client \
    libpq-dev \
    gcc \
    && rm -rf /var/lib/apt/lists/*

# Set working directory
WORKDIR /app

# Copy requirements and install Python dependencies
COPY server/requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt

# Copy application code
COPY server/ ./server/
COPY proto/ ./proto/

# Generate protobuf files
RUN protoc --python_out=server/ proto/*.proto

# Expose port
EXPOSE 8000

# Set PYTHONPATH
ENV PYTHONPATH=/app/server

# Run application
CMD ["uvicorn", "server.main:app", "--host", "0.0.0.0", "--port", "8000"]
```

**docker-compose.yml:**
```yaml
version: '3.8'

services:
  api:
    build: .
    ports:
      - "8000:8000"
    environment:
      - DATABASE_URL=postgresql://ridewell:ridewell@db:5432/ridewell_db
      - REDIS_URL=redis://redis:6379/0
    depends_on:
      - db
      - redis
    volumes:
      - ./server:/app/server
    command: uvicorn server.main:app --host 0.0.0.0 --port 8000 --reload

  db:
    image: postgis/postgis:17-3.6
    environment:
      - POSTGRES_USER=ridewell
      - POSTGRES_PASSWORD=ridewell
      - POSTGRES_DB=ridewell_db
    volumes:
      - postgres_data:/var/lib/postgresql/data
      - ./sql:/docker-entrypoint-initdb.d
    ports:
      - "5432:5432"

  redis:
    image: redis:7-alpine
    ports:
      - "6379:6379"
    volumes:
      - redis_data:/data

volumes:
  postgres_data:
  redis_data:
```

### Cloud Deployment (AWS/GCP/Azure)

**Infrastructure Requirements:**
- **Compute**: 2+ vCPUs, 4GB+ RAM for API server
- **Database**: Managed PostgreSQL with PostGIS (RDS/CloudSQL/Azure Database)
- **Cache**: Managed Redis (ElastiCache/MemoryStore/Azure Cache)
- **Storage**: Block storage for logs and temporary files
- **Network**: Load balancer with SSL termination

**AWS ECS Deployment:**
```yaml
# ecs-task-definition.json
{
  "family": "ridewell-api",
  "networkMode": "awsvpc",
  "requiresCompatibilities": ["FARGATE"],
  "cpu": "1024",
  "memory": "2048",
  "executionRoleArn": "arn:aws:iam::ACCOUNT:role/ecsTaskExecutionRole",
  "taskRoleArn": "arn:aws:iam::ACCOUNT:role/ecsTaskRole",
  "containerDefinitions": [
    {
      "name": "ridewell-api",
      "image": "your-repo/ridewell-api:latest",
      "portMappings": [
        {
          "containerPort": 8000,
          "protocol": "tcp"
        }
      ],
      "environment": [
        {
          "name": "DATABASE_URL",
          "value": "postgresql://user:pass@rds-endpoint:5432/ridewell_db"
        },
        {
          "name": "REDIS_URL", 
          "value": "redis://elasticache-endpoint:6379/0"
        }
      ],
      "logConfiguration": {
        "logDriver": "awslogs",
        "options": {
          "awslogs-group": "/ecs/ridewell-api",
          "awslogs-region": "us-west-2",
          "awslogs-stream-prefix": "ecs"
        }
      }
    }
  ]
}
```

### Kubernetes Deployment

**k8s-deployment.yaml:**
```yaml
apiVersion: apps/v1
kind: Deployment
metadata:
  name: ridewell-api
spec:
  replicas: 3
  selector:
    matchLabels:
      app: ridewell-api
  template:
    metadata:
      labels:
        app: ridewell-api
    spec:
      containers:
      - name: api
        image: your-repo/ridewell-api:latest
        ports:
        - containerPort: 8000
        env:
        - name: DATABASE_URL
          valueFrom:
            secretKeyRef:
              name: ridewell-secrets
              key: database-url
        - name: JWT_SECRET
          valueFrom:
            secretKeyRef:
              name: ridewell-secrets
              key: jwt-secret
        - name: ROUTING_API_KEY
          valueFrom:
            secretKeyRef:
              name: ridewell-secrets
              key: routing-api-key
        resources:
          requests:
            memory: "1Gi"
            cpu: "500m"
          limits:
            memory: "2Gi"
            cpu: "1000m"
        livenessProbe:
          httpGet:
            path: /v1/health
            port: 8000
          initialDelaySeconds: 30
          periodSeconds: 10
        readinessProbe:
          httpGet:
            path: /v1/health
            port: 8000
          initialDelaySeconds: 5
          periodSeconds: 5

---
apiVersion: v1
kind: Service
metadata:
  name: ridewell-api-service
spec:
  selector:
    app: ridewell-api
  ports:
  - protocol: TCP
    port: 80
    targetPort: 8000
  type: LoadBalancer
```

## Environment Configuration

### Production Environment Variables

```bash
# Security
JWT_SECRET=random-256-bit-secret-key
JWT_ALGORITHM=HS256
JWT_EXPIRE_MINUTES=60

# Database (use connection pooling)
DATABASE_URL=postgresql://user:pass@db-host:5432/ridewell_db?sslmode=require
DATABASE_POOL_SIZE=20
DATABASE_MAX_OVERFLOW=30

# Redis (use cluster for high availability)
REDIS_URL=redis://redis-cluster-endpoint:6379/0
REDIS_POOL_SIZE=10

# External APIs (use production keys)
ROUTING_API_KEY=prod-openrouteservice-key
GEOCODER_BASE_URL=https://photon.komoot.io

# Performance tuning
WORKER_PROCESSES=4
MAX_REQUESTS=1000
MAX_REQUESTS_JITTER=100

# Monitoring
LOG_LEVEL=INFO
SENTRY_DSN=https://sentry-dsn@sentry.io/project
```

### Security Configuration

**SSL/TLS Setup:**
```nginx
# nginx.conf
server {
    listen 443 ssl http2;
    server_name api.ridewell.com;

    ssl_certificate /etc/ssl/certs/ridewell.crt;
    ssl_certificate_key /etc/ssl/private/ridewell.key;
    ssl_protocols TLSv1.2 TLSv1.3;
    ssl_ciphers ECDHE+AESGCM:ECDHE+CHACHA20:DHE+AESGCM:DHE+CHACHA20:!aNULL:!MD5:!DSS;

    location / {
        proxy_pass http://ridewell-api:8000;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
    }
}
```

## Database Migration & Backup

### Production Migration Strategy

```bash
# Pre-migration backup
pg_dump ridewell_db > backup_$(date +%Y%m%d_%H%M%S).sql

# Run migrations with timeout
cd server && timeout 300 alembic upgrade head

# Verify migration success
psql ridewell_db -c "SELECT version_num FROM alembic_version;"

# Test critical queries
psql ridewell_db -c "SELECT COUNT(*) FROM users;"
psql ridewell_db -c "SELECT COUNT(*) FROM edge_agg_class;"
```

### Backup Strategy

**Daily Backups:**
```bash
#!/bin/bash
# daily-backup.sh
BACKUP_DIR="/backups/$(date +%Y/%m)"
mkdir -p $BACKUP_DIR

# Database backup with compression
pg_dump -h $DB_HOST -U $DB_USER $DB_NAME | gzip > \
  $BACKUP_DIR/ridewell_db_$(date +%Y%m%d_%H%M%S).sql.gz

# Retain 30 days of backups
find /backups -name "*.sql.gz" -mtime +30 -delete
```

**Point-in-Time Recovery:**
```bash
# Configure continuous archiving
# postgresql.conf
archive_mode = on
archive_command = 'cp %p /archive/%f'
wal_level = replica
```

## Monitoring & Observability

### Health Checks

The API provides comprehensive health endpoints:

```bash
# Basic health check (load balancer)
curl https://api.ridewell.com/v1/health

# Detailed health check (monitoring)
curl https://api.ridewell.com/v1/health/detailed
```

### Application Metrics

**Key Metrics to Monitor:**
- **Request Latency**: p50, p95, p99 for all endpoints
- **Error Rate**: 4xx/5xx response rates
- **Database Performance**: Connection pool usage, query latency
- **Cache Hit Rate**: Redis cache effectiveness
- **External API Status**: OpenRouteService/Photon availability

**Prometheus Configuration:**
```yaml
# prometheus.yml
scrape_configs:
  - job_name: 'ridewell-api'
    static_configs:
      - targets: ['api.ridewell.com:8000']
    metrics_path: '/metrics'
    scrape_interval: 30s
```

### Logging

**Structured Logging Configuration:**
```python
# logging.py
import structlog

structlog.configure(
    processors=[
        structlog.stdlib.filter_by_level,
        structlog.stdlib.add_logger_name,
        structlog.stdlib.add_log_level,
        structlog.stdlib.PositionalArgumentsFormatter(),
        structlog.processors.TimeStamper(fmt="iso"),
        structlog.processors.StackInfoRenderer(),
        structlog.processors.format_exc_info,
        structlog.processors.JSONRenderer()
    ],
    context_class=dict,
    logger_factory=structlog.stdlib.LoggerFactory(),
    wrapper_class=structlog.stdlib.BoundLogger,
    cache_logger_on_first_use=True,
)
```

## Performance Optimization

### Database Optimization

```sql
-- Production database settings
-- postgresql.conf
shared_buffers = 256MB
effective_cache_size = 1GB
work_mem = 4MB
maintenance_work_mem = 64MB
checkpoint_completion_target = 0.9
wal_buffers = 16MB
default_statistics_target = 100
random_page_cost = 1.1
effective_io_concurrency = 200
```

### Application Optimization

```python
# gunicorn.conf.py
bind = "0.0.0.0:8000"
workers = 4
worker_class = "uvicorn.workers.UvicornWorker"
worker_connections = 1000
max_requests = 1000
max_requests_jitter = 50
preload_app = True
keepalive = 2
```

### Caching Strategy

```python
# Cache configuration
REDIS_CACHE_CONFIG = {
    "route_cache_ttl": 3600,  # 1 hour
    "edge_data_ttl": 300,     # 5 minutes
    "geocode_ttl": 86400,     # 24 hours
    "user_session_ttl": 3600, # 1 hour
}
```

## Troubleshooting

### Common Issues

**Database Connection Issues:**
```bash
# Check database connectivity
psql $DATABASE_URL -c "SELECT version();"

# Check connection pool status
echo "SELECT * FROM pg_stat_activity;" | psql $DATABASE_URL
```

**Redis Connection Issues:**
```bash
# Test Redis connectivity
redis-cli -u $REDIS_URL ping

# Check Redis memory usage
redis-cli -u $REDIS_URL info memory
```

**High Latency Issues:**
```bash
# Check slow queries
echo "SELECT query, mean_time, calls FROM pg_stat_statements ORDER BY mean_time DESC LIMIT 10;" | psql $DATABASE_URL

# Check API response times
curl -w "@curl-format.txt" -o /dev/null -s "https://api.ridewell.com/v1/health"
```

### Performance Debugging

```bash
# Database performance
EXPLAIN (ANALYZE, BUFFERS) SELECT * FROM edge_agg_class WHERE edge_id = 'e_test';

# Application profiling
py-spy top --pid $(pgrep -f uvicorn)

# Memory usage
docker stats ridewell-api
```

This deployment guide provides a comprehensive foundation for deploying RideWell BLR from development through production environments with proper monitoring, backup, and optimization strategies.