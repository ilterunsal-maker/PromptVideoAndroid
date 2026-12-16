
import os
from enum import Enum
from typing import Optional

from fastapi import FastAPI, Header, HTTPException
from pydantic import BaseModel, Field


app = FastAPI(
    title="Prompt Video API",
    version="1.0.0",
    description="Hybrid AI video generation server"
)


class VideoStatus(str, Enum):
    QUEUED = "QUEUED"
    PROCESSING = "PROCESSING"
    COMPLETED = "COMPLETED"
    FAILED = "FAILED"


class VideoRequest(BaseModel):
    prompt: str = Field(min_length=3, max_length=2000)
    style: str = "REALISTIC"
    durationSeconds: int = Field(default=10, ge=5, le=60)
    aspectRatio: str = "9:16"
    provider: str = "AUTO"


class VideoJob(BaseModel):
    jobId: str
    status: VideoStatus
    progress: int = 0
    videoUrl: Optional[str] = None
    errorMessage: Optional[str] = None


def verify_api_key(x_api_key: Optional[str]):
    expected_key = os.getenv("PROMPT_VIDEO_API_KEY")

    if not expected_key:
        raise HTTPException(
            status_code=503,
            detail="Server API key is not configured"
        )

    if x_api_key != expected_key:
        raise HTTPException(
            status_code=401,
            detail="Invalid API key"
        )


@app.get("/")
def home():
    return {
        "app": "Prompt Video",
        "status": "online",
        "version": "1.0.0"
    }


@app.get("/health")
def health():
    return {"status": "healthy"}


@app.post("/v1/videos", response_model=VideoJob)
def create_video(
    request: VideoRequest,
    x_api_key: Optional[str] = Header(default=None)
):
    verify_api_key(x_api_key)

    # Video provider will be connected in the next stage.
    raise HTTPException(
        status_code=503,
        detail="No video provider is configured yet"
    )


@app.get("/v1/videos/{job_id}", response_model=VideoJob)
def get_video_status(
    job_id: str,
    x_api_key: Optional[str] = Header(default=None)
):
    verify_api_key(x_api_key)

    raise HTTPException(
        status_code=404,
        detail="Video job not found"
    )
