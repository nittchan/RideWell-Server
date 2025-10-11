"""
Database connection and pool management for RideWell BLR API.
"""
import asyncpg
from typing import Optional
import logging

logger = logging.getLogger(__name__)

# Global connection pool
_db_pool: Optional[asyncpg.Pool] = None


async def init_db_pool(database_url: str, min_size: int = 5, max_size: int = 20) -> None:
    """Initialize the database connection pool."""
    global _db_pool
    
    try:
        _db_pool = await asyncpg.create_pool(
            database_url,
            min_size=min_size,
            max_size=max_size,
            command_timeout=5.0,
            server_settings={
                'application_name': 'ridewell_api',
                'jit': 'off'  # Disable JIT for better connection time
            }
        )
        logger.info(f"Database pool initialized with {min_size}-{max_size} connections")
        
        # Test the connection
        async with _db_pool.acquire() as conn:
            result = await conn.fetchval("SELECT 1")
            logger.info(f"Database connection test successful: {result}")
            
    except Exception as e:
        logger.error(f"Failed to initialize database pool: {e}")
        raise


async def close_db_pool() -> None:
    """Close the database connection pool."""
    global _db_pool
    
    if _db_pool:
        await _db_pool.close()
        _db_pool = None
        logger.info("Database pool closed")


def get_db_pool() -> asyncpg.Pool:
    """Get the current database pool."""
    if _db_pool is None:
        raise RuntimeError("Database pool not initialized")
    return _db_pool


async def get_db_connection():
    """Get a database connection from the pool (for dependency injection)."""
    pool = get_db_pool()
    async with pool.acquire() as connection:
        yield connection


# Database utility functions
async def execute_query(query: str, *args) -> list:
    """Execute a SELECT query and return results."""
    pool = get_db_pool()
    async with pool.acquire() as conn:
        return await conn.fetch(query, *args)


async def execute_one(query: str, *args):
    """Execute a query and return a single result."""
    pool = get_db_pool()
    async with pool.acquire() as conn:
        return await conn.fetchrow(query, *args)


async def execute_scalar(query: str, *args):
    """Execute a query and return a single value."""
    pool = get_db_pool()
    async with pool.acquire() as conn:
        return await conn.fetchval(query, *args)


async def execute_write(query: str, *args) -> str:
    """Execute an INSERT/UPDATE/DELETE query."""
    pool = get_db_pool()
    async with pool.acquire() as conn:
        return await conn.execute(query, *args)