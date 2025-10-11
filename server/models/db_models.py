"""
SQLAlchemy database models for RideWell BLR.
Matches the PostgreSQL schema defined in sql/001_initial_schema.sql
"""
import uuid
from datetime import datetime
from typing import Optional, List
from enum import Enum

from sqlalchemy import (
    Column, String, Integer, Float, DateTime, Boolean, Text, 
    ForeignKey, Index, CheckConstraint, ARRAY, Date
)
from sqlalchemy.ext.declarative import declarative_base
from sqlalchemy.orm import relationship
from sqlalchemy.dialects.postgresql import UUID
from geoalchemy2 import Geometry


Base = declarative_base()


class AggWindow(str, Enum):
    H24 = "24h"
    D7 = "7d" 
    D30 = "30d"


class VehicleClass(str, Enum):
    CAR = "car"
    BIKE = "bike"


class User(Base):
    """User accounts with consent tracking."""
    __tablename__ = "users"
    
    user_id = Column(UUID(as_uuid=True), primary_key=True, default=uuid.uuid4)
    handle = Column(String(50), unique=True, nullable=False, index=True)
    created_at = Column(DateTime, nullable=False, default=datetime.utcnow)
    deleted_at = Column(DateTime, nullable=True)
    consent_version = Column(Integer, nullable=False, default=1)
    
    # Relationships
    devices = relationship("Device", back_populates="user", cascade="all, delete-orphan")
    favorites = relationship("Favorite", back_populates="user", cascade="all, delete-orphan")
    
    def __repr__(self):
        return f"<User(id={self.user_id}, handle='{self.handle}')>"


class Device(Base):
    """User devices with vehicle class configuration."""
    __tablename__ = "devices"
    
    device_id = Column(UUID(as_uuid=True), primary_key=True, default=uuid.uuid4)
    user_id = Column(UUID(as_uuid=True), ForeignKey("users.user_id", ondelete="CASCADE"), nullable=False)
    model = Column(String(100), nullable=True)
    os_version = Column(String(50), nullable=True)
    vehicle_class = Column(String(10), nullable=False, default="car")
    created_at = Column(DateTime, nullable=False, default=datetime.utcnow)
    
    # Relationships
    user = relationship("User", back_populates="devices")
    
    # Constraints
    __table_args__ = (
        CheckConstraint(
            "vehicle_class IN ('car', 'bike')",
            name="device_vehicle_class_check"
        ),
        Index("idx_device_user_id", "user_id"),
    )
    
    def __repr__(self):
        return f"<Device(id={self.device_id}, vehicle_class='{self.vehicle_class}')>"


class Edge(Base):
    """Road network edges with PostGIS geometry."""
    __tablename__ = "edges"
    
    edge_id = Column(String(50), primary_key=True)
    way_ids = Column(ARRAY(Integer), nullable=True)
    geom = Column(Geometry("LINESTRING", srid=4326), nullable=False)
    length_m = Column(Float, nullable=False)
    city = Column(String(50), nullable=False, default="bengaluru")
    
    # Relationships  
    events = relationship("EdgeEvent", back_populates="edge")
    aggregates = relationship("EdgeAggClass", back_populates="edge")
    
    # Indexes
    __table_args__ = (
        Index("edges_geom_gix", "geom", postgresql_using="gist"),
        Index("idx_edge_city", "city"),
    )
    
    def __repr__(self):
        return f"<Edge(id='{self.edge_id}', length={self.length_m}m)>"


class EdgeEvent(Base):
    """Raw motion sensor events mapped to edges."""
    __tablename__ = "edge_event"
    
    id = Column(Integer, primary_key=True, autoincrement=True)
    edge_id = Column(String(50), ForeignKey("edges.edge_id", ondelete="SET NULL"), nullable=True)
    ts = Column(DateTime, nullable=False, index=True)
    rwi = Column(Float, nullable=False)
    rms_vert = Column(Float, nullable=True)
    jerk_rms = Column(Float, nullable=True)
    psd_energy_3_15 = Column(Float, nullable=True)
    mean_speed_mps = Column(Float, nullable=True)
    vehicle_class = Column(String(10), nullable=False)
    device_hash = Column(String(64), nullable=True)  # Hashed device ID for privacy
    
    # Relationships
    edge = relationship("Edge", back_populates="events")
    
    # Constraints and indexes
    __table_args__ = (
        CheckConstraint(
            "vehicle_class IN ('car', 'bike')",
            name="edge_event_vehicle_class_check"
        ),
        CheckConstraint(
            "rwi >= 0 AND rwi <= 5",
            name="edge_event_rwi_range_check"
        ),
        Index("edge_event_edge_ts_idx", "edge_id", "ts"),
        Index("edge_event_class_ts_idx", "vehicle_class", "ts"),
        Index("edge_event_device_hash_idx", "device_hash"),
    )
    
    def __repr__(self):
        return f"<EdgeEvent(id={self.id}, edge='{self.edge_id}', rwi={self.rwi})>"


class EdgeAggClass(Base):
    """Time-windowed aggregates per edge and vehicle class."""
    __tablename__ = "edge_agg_class"
    
    edge_id = Column(String(50), ForeignKey("edges.edge_id", ondelete="CASCADE"), primary_key=True)
    bucket_date = Column(Date, primary_key=True)
    window = Column(String(5), primary_key=True)  # Enum stored as string
    vehicle_class = Column(String(10), primary_key=True)
    rwi_mean = Column(Float, nullable=False)
    rwi_p50 = Column(Float, nullable=False)  # Median
    rwi_std = Column(Float, nullable=True)
    passes = Column(Integer, nullable=False, default=0)
    device_count = Column(Integer, nullable=False, default=0)
    last_seen_ts = Column(DateTime, nullable=False)
    
    # Relationships
    edge = relationship("Edge", back_populates="aggregates")
    
    # Constraints and indexes
    __table_args__ = (
        CheckConstraint(
            "window IN ('24h', '7d', '30d')",
            name="edge_agg_class_window_check"
        ),
        CheckConstraint(
            "vehicle_class IN ('car', 'bike')",
            name="edge_agg_class_vehicle_class_check"
        ),
        CheckConstraint(
            "rwi_mean >= 0 AND rwi_mean <= 5",
            name="edge_agg_class_rwi_mean_check"
        ),
        CheckConstraint(
            "rwi_p50 >= 0 AND rwi_p50 <= 5", 
            name="edge_agg_class_rwi_p50_check"
        ),
        CheckConstraint(
            "passes >= 0 AND device_count >= 0",
            name="edge_agg_class_counts_check"
        ),
        Index("edge_agg_class_window_idx", "window", "bucket_date", "vehicle_class"),
        Index("edge_agg_class_last_seen_idx", "last_seen_ts"),
    )
    
    def __repr__(self):
        return f"<EdgeAggClass(edge='{self.edge_id}', window='{self.window}', class='{self.vehicle_class}')>"


class RouteCache(Base):
    """Cached route geometries and metadata."""
    __tablename__ = "routes_cache"
    
    route_id = Column(String(50), primary_key=True)
    from_lat = Column(Float, nullable=False)
    from_lon = Column(Float, nullable=False)
    to_lat = Column(Float, nullable=False)
    to_lon = Column(Float, nullable=False)
    profile = Column(String(20), nullable=False)
    edge_ids = Column(ARRAY(String), nullable=False)
    geom = Column(Geometry("LINESTRING", srid=4326), nullable=False)
    created_at = Column(DateTime, nullable=False, default=datetime.utcnow)
    ttl_seconds = Column(Integer, nullable=False, default=86400)  # 24 hours
    
    # Relationships
    favorites = relationship("Favorite", back_populates="route")
    
    # Indexes
    __table_args__ = (
        Index("routes_cache_coords_idx", "from_lat", "from_lon", "to_lat", "to_lon"),
        Index("routes_cache_created_idx", "created_at"),
    )
    
    def __repr__(self):
        return f"<RouteCache(id='{self.route_id}', profile='{self.profile}')>"


class Favorite(Base):
    """User favorite routes."""
    __tablename__ = "favorites"
    
    favorite_id = Column(UUID(as_uuid=True), primary_key=True, default=uuid.uuid4)
    user_id = Column(UUID(as_uuid=True), ForeignKey("users.user_id", ondelete="CASCADE"), nullable=False)
    route_id = Column(String(50), ForeignKey("routes_cache.route_id", ondelete="SET NULL"), nullable=True)
    created_at = Column(DateTime, nullable=False, default=datetime.utcnow)
    
    # Relationships
    user = relationship("User", back_populates="favorites")
    route = relationship("RouteCache", back_populates="favorites")
    
    # Indexes
    __table_args__ = (
        Index("favorites_user_idx", "user_id"),
        Index("favorites_route_idx", "route_id"),
    )
    
    def __repr__(self):
        return f"<Favorite(id={self.favorite_id}, user={self.user_id})>"


# Helper functions for database operations
def create_tables(engine):
    """Create all tables in the database."""
    Base.metadata.create_all(engine)


def drop_tables(engine):
    """Drop all tables from the database."""
    Base.metadata.drop_all(engine)