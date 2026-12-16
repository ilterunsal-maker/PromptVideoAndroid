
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


def is_enabled(variable_name: str) -> bool:
    return os.getenv(variable_name, "false").lower() == "true"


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
    free_enabled = is_enabled("FREE_VIDEO_ENABLED")
    paid_enabled = is_enabled("PAID_VIDEO_ENABLED")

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
                "enabled": True
            }
        ],
        "message": "Available video engines"
    }


@app.post("/v1/videos", response_model=VideoJob)
async def create_video(
    request: VideoRequest,
    x_api_key: Optional[str] = Header(default=None)
):
    verify_api_key(x_api_key)

    selected_provider = request.provider.upper()

    if selected_provider == "AUTO":
        if is_enabled("FREE_VIDEO_ENABLED"):
            selected_provider = "FREE"
        elif is_enabled("PAID_VIDEO_ENABLED"):
            selected_provider = "PAID"
        else:
            raise HTTPException(
                status_code=503,
                detail="No video engine is currently enabled."
            )

    try:
        engine = get_provider(selected_provider)

        result = await engine.create_video(
            prompt=request.prompt,
            style=request.style,
            duration_seconds=request.durationSeconds,
            aspect_ratio=request.aspectRatio
        )

        job_id = str(result.get("jobId") or result.get("job_id") or uuid4())

        job = VideoJob(
            jobId=job_id,
            status=result.get("status", VideoStatus.QUEUED),
            progress=result.get("progress", 0),
            videoUrl=result.get("videoUrl") or result.get("video_url"),
            errorMessage=result.get("errorMessage")
        )

        jobs[job_id] = job

        return job

    except NotImplementedError as error:
        raise HTTPException(
            status_code=503,
            detail=str(error)
        )

    except ValueError as error:
        raise HTTPException(
            status_code=400,
            detail=str(error)
        )

    except HTTPException:
        raise

    except Exception:
        raise HTTPException(
            status_code=500,
            detail="Video generation failed. Please try again."
        )


@app.get("/v1/videos/{job_id}", response_model=VideoJob)
def get_video_status(
    job_id: str,
    x_api_key: Optional[str] = Header(default=None)
):
    verify_api_key(x_api_key)

    job = jobs.get(job_id)

    if not job:
        raise HTTPException(
            status_code=404,
            detail="Video job not found"
        )

    return job
