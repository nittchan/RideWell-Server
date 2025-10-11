-- RideWell BLR Database Schema
-- Initial schema for PostgreSQL + PostGIS

-- Enable PostGIS extension (already done via command line)
CREATE EXTENSION IF NOT EXISTS postgis;

-- Users and device management
CREATE TABLE users (
    user_id UUID PRIMARY KEY,
    handle TEXT UNIQUE NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    deleted_at TIMESTAMPTZ,
    consent_version INT NOT NULL DEFAULT 1
);

CREATE TABLE devices (
    device_id UUID PRIMARY KEY,
    user_id UUID REFERENCES users(user_id) ON DELETE CASCADE,
    model TEXT,
    os_version TEXT,
    vehicle_class TEXT NOT NULL CHECK (vehicle_class IN ('car','bike')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Road network (edge-centric model)
CREATE TABLE edges (
    edge_id TEXT PRIMARY KEY,
    way_ids BIGINT[] NULL,
    geom geometry(LINESTRING,4326) NOT NULL,
    length_m REAL NOT NULL,
    city TEXT NOT NULL DEFAULT 'Bengaluru'
);

-- Spatial index for efficient geometric queries
CREATE INDEX edges_geom_gix ON edges USING GIST(geom);

-- Raw motion events from devices
CREATE TABLE edge_event (
    id BIGSERIAL PRIMARY KEY,
    edge_id TEXT REFERENCES edges(edge_id) ON DELETE SET NULL,
    ts TIMESTAMPTZ NOT NULL,
    rwi REAL NOT NULL CHECK (rwi >= 0 AND rwi <= 5),
    rms_vert REAL,
    jerk_rms REAL,
    psd_energy_3_15 REAL,
    mean_speed_mps REAL,
    vehicle_class TEXT NOT NULL CHECK (vehicle_class IN ('car','bike')),
    device_hash TEXT
);

-- Indexes for efficient querying
CREATE INDEX edge_event_edge_ts_idx ON edge_event(edge_id, ts);
CREATE INDEX edge_event_class_ts_idx ON edge_event(vehicle_class, ts);
CREATE INDEX edge_event_ts_idx ON edge_event(ts);

-- Time window aggregations
CREATE TYPE agg_window AS ENUM ('24h','7d','30d');

CREATE TABLE edge_agg_class (
    edge_id TEXT REFERENCES edges(edge_id) ON DELETE CASCADE,
    bucket_date DATE NOT NULL,
    time_window agg_window NOT NULL,
    vehicle_class TEXT NOT NULL CHECK (vehicle_class IN ('car','bike')),
    rwi_mean REAL NOT NULL,
    rwi_p50 REAL NOT NULL,
    rwi_std REAL,
    passes INT NOT NULL,
    device_count INT NOT NULL,
    last_seen_ts TIMESTAMPTZ NOT NULL,
    PRIMARY KEY(edge_id, bucket_date, time_window, vehicle_class)
);

-- Index for efficient aggregate queries
CREATE INDEX edge_agg_class_window_idx ON edge_agg_class(time_window, bucket_date, vehicle_class);
CREATE INDEX edge_agg_class_edge_window_idx ON edge_agg_class(edge_id, time_window, vehicle_class);

-- Cached routes for performance
CREATE TABLE routes_cache (
    route_id TEXT PRIMARY KEY,
    from_lat DOUBLE PRECISION NOT NULL,
    from_lon DOUBLE PRECISION NOT NULL,
    to_lat DOUBLE PRECISION NOT NULL,
    to_lon DOUBLE PRECISION NOT NULL,
    profile TEXT NOT NULL,
    edge_ids TEXT[] NOT NULL,
    geom geometry(LINESTRING,4326) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    ttl_seconds INT NOT NULL DEFAULT 86400
);

-- Spatial index for route queries
CREATE INDEX routes_cache_geom_gix ON routes_cache USING GIST(geom);
CREATE INDEX routes_cache_created_at_idx ON routes_cache(created_at);

-- User favorites
CREATE TABLE favorites (
    favorite_id UUID PRIMARY KEY,
    user_id UUID REFERENCES users(user_id) ON DELETE CASCADE,
    route_id TEXT REFERENCES routes_cache(route_id) ON DELETE SET NULL,
    name TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX favorites_user_idx ON favorites(user_id);

-- Insert sample data for testing
INSERT INTO users (user_id, handle) VALUES 
    ('550e8400-e29b-41d4-a716-446655440000', 'test_user_1'),
    ('550e8400-e29b-41d4-a716-446655440001', 'test_user_2');

INSERT INTO devices (device_id, user_id, model, os_version, vehicle_class) VALUES
    ('660e8400-e29b-41d4-a716-446655440000', '550e8400-e29b-41d4-a716-446655440000', 'Google Pixel 7', 'Android 14', 'car'),
    ('660e8400-e29b-41d4-a716-446655440001', '550e8400-e29b-41d4-a716-446655440001', 'Samsung Galaxy S23', 'Android 14', 'bike');

-- Sample edge for testing (MG Road segment in Bengaluru)
INSERT INTO edges (edge_id, geom, length_m, city) VALUES
    ('e_mg_road_001', ST_GeomFromText('LINESTRING(77.5946 12.9716, 77.5956 12.9726)', 4326), 150.0, 'Bengaluru'),
    ('e_brigade_road_001', ST_GeomFromText('LINESTRING(77.6012 12.9698, 77.6022 12.9708)', 4326), 200.0, 'Bengaluru');

-- Sample comfort data
INSERT INTO edge_event (edge_id, ts, rwi, rms_vert, jerk_rms, psd_energy_3_15, mean_speed_mps, vehicle_class, device_hash) VALUES
    ('e_mg_road_001', now() - interval '1 hour', 3.5, 1.2, 0.8, 0.15, 8.5, 'car', 'device_hash_001'),
    ('e_mg_road_001', now() - interval '2 hours', 3.2, 1.5, 1.1, 0.22, 6.2, 'bike', 'device_hash_002'),
    ('e_brigade_road_001', now() - interval '30 minutes', 4.1, 0.9, 0.6, 0.12, 12.3, 'car', 'device_hash_001');

-- Sample aggregated data
INSERT INTO edge_agg_class (edge_id, bucket_date, time_window, vehicle_class, rwi_mean, rwi_p50, rwi_std, passes, device_count, last_seen_ts) VALUES
    ('e_mg_road_001', CURRENT_DATE, '24h', 'car', 3.4, 3.5, 0.3, 15, 8, now()),
    ('e_mg_road_001', CURRENT_DATE, '24h', 'bike', 3.1, 3.2, 0.4, 12, 6, now()),
    ('e_brigade_road_001', CURRENT_DATE, '24h', 'car', 4.0, 4.1, 0.2, 8, 4, now());

COMMIT;