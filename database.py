"""
Database connection and session management
"""

import databases
from sqlalchemy import create_engine, MetaData
from sqlalchemy.ext.declarative import declarative_base
from sqlalchemy.orm import sessionmaker

from config import settings

# Database setup
DATABASE_URL = settings.database_url

database = databases.Database(DATABASE_URL)
engine = create_engine(DATABASE_URL.replace("asyncpg", "psycopg2"))
SessionLocal = sessionmaker(autocommit=False, autoflush=False, bind=engine)

metadata = MetaData()
Base = declarative_base()


async def get_database():
    """Get database connection for dependency injection"""
    async with database.transaction():
        yield database
