# RideWell BLR Database Documentation

## Overview

The RideWell BLR database uses PostgreSQL 17 with PostGIS 3.6 for geospatial data processing. The schema is designed around an edge-centric model optimized for vehicle-class-specific comfort scoring and time-windowed aggregations.

## Architecture Principles

- **Edge-Centric Design**: Road network divided into small segments (10-50m) with stable IDs
- **Vehicle Class Separation**: All data tagged with `vehicle_class` (car|bike) for class-specific analysis
- **Time-Windowed Aggregations**: Rolling 24h/7d/30d windows with confidence-based filtering
- **Spatial Optimization**: PostGIS geometry columns with GiST indexes for fast geospatial queries
- **Scalability**: Designed for partition-friendly growth and TimescaleDB integration

## Schema Overview

```sql
-- Enable PostGIS extension
CREATE EXTENSION IF NOT EXISTS postgis;

-- Core entity relationships:
-- users 1→N devices (each device has default vehicle_class)
-- edges 1→N edge_event (motion data events)  
-- edges 1→N edge_agg_class (aggregated comfort stats)
-- routes_cache 1→N favorites (user saved routes)
```

## Core Tables

### Users & Authentication

#### users
```sql
CREATE TABLE users (
  user_id UUID PRIMARY KEY,
  handle TEXT UNIQUE NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  deleted_at TIMESTAMPTZ,
  consent_version INT NOT NULL DEFAULT 1
);

-- Indexes
CREATE UNIQUE INDEX users_handle_active_idx ON users(handle) WHERE deleted_at IS NULL;
CREATE INDEX users_created_idx ON users(created_at);
```

**Purpose**: User account management with soft deletion and consent tracking.

#### devices  
```sql
CREATE TABLE devices (
  device_id UUID PRIMARY KEY,
  user_id UUID REFERENCES users(user_id) ON DELETE CASCADE,
  model TEXT,
  os_version TEXT,
  vehicle_class TEXT NOT NULL CHECK (vehicle_class IN ('car','bike')),
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Indexes
CREATE INDEX devices_user_idx ON devices(user_id);
CREATE INDEX devices_class_idx ON devices(vehicle_class);
```

**Purpose**: Device registration with default vehicle class for data collection.

### Road Network

#### edges
```sql
CREATE TABLE edges (
  edge_id TEXT PRIMARY KEY,
  way_ids BIGINT[] NULL,
  geom geometry(LINESTRING,4326) NOT NULL,
  length_m REAL NOT NULL,
  city TEXT NOT NULL
);

-- Spatial indexes
CREATE INDEX edges_geom_gix ON edges USING GIST(geom);
CREATE INDEX edges_city_idx ON edges(city);
CREATE INDEX edges_length_idx ON edges(length_m);
```

**Purpose**: Road network segments with PostGIS geometry for spatial queries.

**Edge ID Format**: `e_<osm_way>_<direction>_<start_node>_<end_node>`

### Motion Data

#### edge_event
```sql
CREATE TABLE edge_event (
  id BIGSERIAL PRIMARY KEY,
  edge_id TEXT REFERENCES edges(edge_id) ON DELETE SET NULL,
  ts TIMESTAMPTZ NOT NULL,
  rwi REAL NOT NULL,
  rms_vert REAL,
  jerk_rms REAL,
  psd_energy_3_15 REAL,
  mean_speed_mps REAL,
  vehicle_class TEXT NOT NULL CHECK (vehicle_class IN ('car','bike')),
  device_hash TEXT
);

-- Performance indexes
CREATE INDEX edge_event_edge_ts_idx ON edge_event(edge_id, ts);
CREATE INDEX edge_event_class_ts_idx ON edge_event(vehicle_class, ts);
CREATE INDEX edge_event_ts_idx ON edge_event(ts);
```

**Purpose**: Raw windowed motion data from devices with vehicle class tagging.

**Partitioning Strategy**: 
- TimescaleDB hypertable partitioned by `ts` (monthly chunks)
- Optional compression for data older than 7 days
- Retention policy to drop data older than 14 days

### Aggregated Data

#### edge_agg_class
```sql
CREATE TYPE agg_window AS ENUM ('24h','7d','30d');

CREATE TABLE edge_agg_class (
  edge_id TEXT REFERENCES edges(edge_id) ON DELETE CASCADE,
  bucket_date DATE NOT NULL,
  window agg_window NOT NULL,
  vehicle_class TEXT NOT NULL CHECK (vehicle_class IN ('car','bike')),
  rwi_mean REAL NOT NULL,
  rwi_p50 REAL NOT NULL,
  rwi_std REAL,
  passes INT NOT NULL,
  device_count INT NOT NULL,
  last_seen_ts TIMESTAMPTZ NOT NULL,
  PRIMARY KEY(edge_id, bucket_date, window, vehicle_class)
);

-- Query optimization indexes
CREATE INDEX edge_agg_class_window_idx ON edge_agg_class(window, bucket_date, vehicle_class);
CREATE INDEX edge_agg_class_edge_window_idx ON edge_agg_class(edge_id, window, vehicle_class);
CREATE INDEX edge_agg_class_last_seen_idx ON edge_agg_class(last_seen_ts);
```

**Purpose**: Time-windowed comfort statistics per edge and vehicle class.

**Partitioning Strategy**:
- List partition by `window` (separate partitions for 24h/7d/30d)
- Range sub-partitions by `bucket_date` (monthly)
- Enables efficient pruning of old aggregations

### Route Caching

#### routes_cache
```sql
CREATE TABLE routes_cache (
  route_id TEXT PRIMARY KEY,
  from_lat DOUBLE PRECISION,
  from_lon DOUBLE PRECISION,
  to_lat DOUBLE PRECISION,
  to_lon DOUBLE PRECISION,
  profile TEXT NOT NULL,
  edge_ids TEXT[] NOT NULL,
  geom geometry(LINESTRING,4326) NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  ttl_seconds INT NOT NULL DEFAULT 86400
);

-- Cache optimization indexes
CREATE INDEX routes_cache_coords_idx ON routes_cache(from_lat, from_lon, to_lat, to_lon);
CREATE INDEX routes_cache_created_idx ON routes_cache(created_at);
CREATE INDEX routes_cache_geom_gix ON routes_cache USING GIST(geom);
```

**Purpose**: Cached route computations with edge ID sequences for comfort scoring.

#### favorites
```sql
CREATE TABLE favorites (
  favorite_id UUID PRIMARY KEY,
  user_id UUID REFERENCES users(user_id) ON DELETE CASCADE,
  route_id TEXT REFERENCES routes_cache(route_id) ON DELETE SET NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- User favorites optimization
CREATE INDEX favorites_user_idx ON favorites(user_id, created_at DESC);
CREATE INDEX favorites_route_idx ON favorites(route_id);
```

**Purpose**: User-saved routes with reference to cached route data.

## Key Query Patterns

### 1. Route Comfort Scoring

```sql
-- Calculate Route Comfort Score (RCS) for a route
WITH r AS (
  SELECT route_id, unnest(edge_ids) WITH ORDINALITY AS (edge_id, seq)
  FROM routes_cache WHERE route_id = $1
), e AS (
  SELECT r.seq, a.rwi_p50, ST_Length(ST_Segmentize(ed.geom, 25)) AS len_m
  FROM r
  JOIN edges ed ON ed.edge_id = r.edge_id
  JOIN edge_agg_class a ON a.edge_id = r.edge_id 
    AND a.window = $2 AND a.vehicle_class = $3
)
SELECT SUM(e.rwi_p50 * e.len_m) / NULLIF(SUM(e.len_m),0) AS rcs
FROM e;
```

### 2. Confidence-Filtered Edge Data

```sql
-- Get edges with sufficient confidence for heads-up alerts
SELECT edge_id, rwi_p50, passes, device_count
FROM edge_agg_class
WHERE window = '7d' 
  AND vehicle_class = 'car'
  AND passes >= 5 
  AND device_count >= 2
  AND last_seen_ts >= now() - interval '24 hours'
  AND rwi_p50 < 3.0  -- Rough segments
ORDER BY rwi_p50 ASC;
```

### 3. Spatial Edge Lookup

```sql
-- Find edges near a point for map-matching
SELECT edge_id, ST_Distance(geom, ST_Point($lon, $lat)::geometry) as distance
FROM edges
WHERE ST_DWithin(geom, ST_Point($lon, $lat)::geometry, 0.001)  -- ~100m
ORDER BY distance
LIMIT 5;
```

### 4. Aggregate Upsert (Hourly Job)

```sql
-- Upsert aggregate data with conflict resolution
INSERT INTO edge_agg_class(edge_id, bucket_date, window, vehicle_class, 
                          rwi_mean, rwi_p50, rwi_std, passes, device_count, last_seen_ts)
VALUES ($1,$2,$3,$4,$5,$6,$7,$8,$9,$10)
ON CONFLICT (edge_id, bucket_date, window, vehicle_class)
DO UPDATE SET
  rwi_mean = EXCLUDED.rwi_mean,
  rwi_p50  = EXCLUDED.rwi_p50,
  rwi_std  = EXCLUDED.rwi_std,
  passes   = EXCLUDED.passes,
  device_count = EXCLUDED.device_count,
  last_seen_ts = GREATEST(edge_agg_class.last_seen_ts, EXCLUDED.last_seen_ts);
```

## Performance Optimization

### Connection Pooling
```python
# asyncpg connection pool configuration
DATABASE_URL = "postgresql://user:pass@host/db"
pool = await asyncpg.create_pool(
    DATABASE_URL,
    min_size=5,
    max_size=20,
    command_timeout=3,
    server_settings={'application_name': 'ridewell-api'}
)
```

### Index Strategy
- **GiST indexes** on all geometry columns for spatial queries
- **B-tree indexes** on high-cardinality foreign keys and timestamp columns
- **Partial indexes** on active records (WHERE deleted_at IS NULL)
- **Composite indexes** on frequently queried column combinations

### Query Optimization
- Use `unnest(... WITH ORDINALITY)` to preserve edge order in route queries
- Leverage PostGIS functions like `ST_DWithin` for distance-based filtering
- Batch operations with `COPY` or multi-row `INSERT` for data ingestion
- Set appropriate `work_mem` and statement timeouts for large queries

## Monitoring & Maintenance

### Key Metrics
- **Query Performance**: Track p95 latency for route and edge queries
- **Data Freshness**: Monitor `last_seen_ts` distribution across edges
- **Coverage**: Percentage of edges with recent data (< 7 days)
- **Confidence**: Distribution of passes and device_count per edge

### Maintenance Tasks
- **Hourly**: Run aggregation jobs to update `edge_agg_class`
- **Daily**: Clean expired route cache entries (TTL-based)
- **Weekly**: Analyze and update table statistics
- **Monthly**: Archive old event data and refresh edge network

### TimescaleDB Integration (Optional)

For high-volume deployments, convert `edge_event` to TimescaleDB hypertable:

```sql
-- Convert to hypertable
SELECT create_hypertable('edge_event', 'ts', chunk_time_interval => INTERVAL '1 month');

-- Add compression
ALTER TABLE edge_event SET (timescaledb.compress);
SELECT add_compression_policy('edge_event', INTERVAL '7 days');

-- Add retention policy  
SELECT add_retention_policy('edge_event', INTERVAL '14 days');
```

## Migration Strategy

### Database Versioning
- Use Alembic for schema migrations
- Version each migration with timestamp and description
- Test migrations on copy of production data
- Support both upgrade and downgrade paths

### Data Migration Patterns
```python
# Example migration for adding vehicle_class column
def upgrade():
    op.add_column('edge_event', sa.Column('vehicle_class', sa.String(), nullable=True))
    op.execute("UPDATE edge_event SET vehicle_class = 'car' WHERE vehicle_class IS NULL")
    op.alter_column('edge_event', 'vehicle_class', nullable=False)
    op.create_check_constraint('edge_event_vehicle_class_check', 'edge_event', 
                              "vehicle_class IN ('car', 'bike')")
```

## Backup & Recovery

### Backup Strategy
- **Continuous**: WAL-E or pgBackRest for point-in-time recovery
- **Daily**: Full database dumps with compression
- **Weekly**: Test restore procedures on staging environment

### Critical Data Protection
- **Users & Devices**: Essential for authentication and data attribution
- **Aggregates**: Time-consuming to recompute from raw events
- **Route Cache**: Performance optimization, can be regenerated
- **Raw Events**: Bulk data, compress and archive after aggregation