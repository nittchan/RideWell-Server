"""
RideWell BLR FastAPI Server

Main application entry point with FastAPI setup, middleware, and route mounting.
"""

from fastapi import FastAPI, Request
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import JSONResponse
import time

from config import Settings
from api.routes import router
from database import database, engine

settings = Settings()

app = FastAPI(
    title="RideWell BLR API",
    description="Route Comfort Scoring API for Bengaluru",
    version="0.1.0",
    docs_url="/docs" if settings.debug else None,
    redoc_url="/redoc" if settings.debug else None
)

# CORS middleware
app.add_middleware(
    CORSMiddleware,
    allow_origins=settings.allowed_origins,
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)

# Request timing middleware
@app.middleware("http")
async def add_process_time_header(request: Request, call_next):
    start_time = time.time()
    response = await call_next(request)
    process_time = time.time() - start_time
    response.headers["X-Process-Time"] = str(process_time)
    return response

# Include API routes
app.include_router(router)

@app.on_event("startup")
async def startup():
    await database.connect()

@app.on_event("shutdown") 
async def shutdown():
    await database.disconnect()

@app.get("/")
async def root():
    return {
        "service": "RideWell BLR API",
        "version": "0.1.0",
        "status": "running",
        "docs": "/docs" if settings.debug else None
    }

if __name__ == "__main__":
    import uvicorn
    uvicorn.run(app, host=settings.host, port=settings.port)
