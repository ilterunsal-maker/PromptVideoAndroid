
import os
from uuid import uuid4
from enum import Enum
from typing import Optional

from fastapi import FastAPI, Header, HTTPException
from pydantic import BaseModel, Field

from providers import get_provider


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


jobs = {}
job_providers = {}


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


def get_selected_provider(requested: str) -> str:
    name = requested.upper()

    if name in ("FREE", "PAID"):
        return name

    if name != "AUTO":
        raise HTTPException(
            status_code=400,
            detail="Unknown video provider"
        )

    free_ready = bool(
        os.getenv("FREE_VIDEO_CREATE_URL")
        and os.getenv("FREE_VIDEO_STATUS_URL")
    )

    paid_ready = bool(
        os.getenv("PAID_VIDEO_CREATE_URL")
        and os.getenv("PAID_VIDEO_STATUS_URL")
    )

    if free_ready:
        return "FREE"

    if paid_ready:
        return "PAID"

    raise HTTPException(
        status_code=503,
        detail="No video provider is configured"
    )


def normalize_status(value: str) -> VideoStatus:
    status = value.upper()

    if status in ("QUEUED", "PENDING"):
        return VideoStatus.QUEUED

    if status in ("PROCESSING", "RUNNING", "IN_PROGRESS"):
        return VideoStatus.PROCESSING

    if status in ("COMPLETED", "SUCCEEDED", "SUCCESS", "DONE"):
        return VideoStatus.COMPLETED

    if status in ("FAILED", "ERROR", "CANCELLED"):
        return VideoStatus.FAILED

    return VideoStatus.PROCESSING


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


@app.get("/v1/providers")
def list_providers():
    free_enabled = bool(
        os.getenv("FREE_VIDEO_CREATE_URL")
        and os.getenv("FREE_VIDEO_STATUS_URL")
    )

    paid_enabled = bool(
        os.getenv("PAID_VIDEO_CREATE_URL")
        and os.getenv("PAID_VIDEO_STATUS_URL")
    )

    return {
        "providers": [
            {
                "id": "FREE",
                "type": "free",
                "enabled": free_enabled
            },
            {
                "id": "PAID",
                "type": "paid",
                "enabled": paid_enabled
            },
            {
                "id": "AUTO",
                "type": "automatic",
                "enabled": free_enabled or paid_enabled
            }
        ]
    }


@app.post("/v1/videos", response_model=VideoJob)
async def create_video(
    request: VideoRequest,
    x_api_key: Optional[str] = Header(default=None)
):
    verify_api_key(x_api_key)

    selected_provider = get_selected_provider(request.provider)

    try:
        engine = get_provider(selected_provider)

        result = await engine.create_video(
            prompt=request.prompt,
            style=request.style,
            duration_seconds=request.durationSeconds,
            aspect_ratio=request.aspectRatio
        )

        job_id = str(result.get("jobId") or uuid4())

        job = VideoJob(
            jobId=job_id,
            status=normalize_status(
                result.get("status", "QUEUED")
            ),
            progress=result.get("progress", 0),
            videoUrl=result.get("videoUrl"),
            errorMessage=result.get("errorMessage")
        )

        jobs[job_id] = job
        job_providers[job_id] = selected_provider

        return job

    except HTTPException:
        raise

    except Exception as error:
        raise HTTPException(
            status_code=503,
            detail=str(error)
        )


@app.get("/v1/videos/{job_id}", response_model=VideoJob)
async def get_video_status(
    job_id: str,
    x_api_key: Optional[str] = Header(default=None)
):
    verify_api_key(x_api_key)

    if job_id not in jobs:
        raise HTTPException(
            status_code=404,
            detail="Video job not found"
        )

    try:
        selected_provider = job_providers[job_id]
        engine = get_provider(selected_provider)

        result = await engine.get_status(job_id)

        updated_job = VideoJob(
            jobId=job_id,
            status=normalize_status(
                result.get("status", "PROCESSING")
            ),
            progress=result.get("progress", 0),
            videoUrl=result.get("videoUrl"),
            errorMessage=result.get("errorMessage")
        )

        jobs[job_id] = updated_job
        return updated_job

    except HTTPException:
        raise

    except Exception as error:
        raise HTTPException(
            status_code=503,
            detail=str(error)
        )
