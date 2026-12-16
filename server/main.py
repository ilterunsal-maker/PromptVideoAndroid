
import os
import time
from uuid import uuid4
from enum import Enum
from typing import Optional
from collections import defaultdict, deque

from fastapi import FastAPI, HTTPException, Request
from fastapi.staticfiles import StaticFiles
from pydantic import BaseModel, Field

from providers import get_provider, OUTPUT_DIR


app = FastAPI(
    title="TRNC AI API",
    version="1.2.0",
    description="TRNC AI video generation server"
)

OUTPUT_DIR.mkdir(parents=True, exist_ok=True)

app.mount(
    "/generated",
    StaticFiles(directory=str(OUTPUT_DIR)),
    name="generated"
)


class VideoStatus(str, Enum):
    QUEUED = "QUEUED"
    PROCESSING = "PROCESSING"
    COMPLETED = "COMPLETED"
    FAILED = "FAILED"


class VideoRequest(BaseModel):
    prompt: str = Field(min_length=3, max_length=2000)
    style: str = "REALISTIC"
    durationSeconds: int = Field(default=10, ge=5, le=15)
    aspectRatio: str = "9:16"
    provider: str = "FREE"


class VideoJob(BaseModel):
    jobId: str
    status: VideoStatus
    progress: int = 0
    videoUrl: Optional[str] = None
    errorMessage: Optional[str] = None


jobs = {}
job_providers = {}

# Basit test koruması:
# Her IP adresine 10 dakikada en fazla 3 video isteği.
request_history = defaultdict(deque)
RATE_LIMIT = 3
RATE_WINDOW = 600


def check_rate_limit(request: Request):
    client_ip = (
        request.client.host
        if request.client
        else "unknown"
    )

    now = time.monotonic()
    history = request_history[client_ip]

    while history and now - history[0] > RATE_WINDOW:
        history.popleft()

    if len(history) >= RATE_LIMIT:
        raise HTTPException(
            status_code=429,
            detail="Video oluşturma sınırına ulaştınız. Daha sonra tekrar deneyin."
        )

    history.append(now)


def get_selected_provider(requested: str) -> str:
    name = requested.upper()

    if name in ("FREE", "AUTO"):
        return "FREE"

    if name == "PAID":
        raise HTTPException(
            status_code=503,
            detail="Paid video provider is not configured yet"
        )

    raise HTTPException(
        status_code=400,
        detail="Unknown video provider"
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
        "app": "TRNC AI",
        "status": "online",
        "version": "1.2.0"
    }


@app.get("/health")
def health():
    return {"status": "healthy"}


@app.get("/v1/providers")
def list_providers():
    return {
        "providers": [
            {
                "id": "FREE",
                "type": "free",
                "enabled": True,
                "name": "Hugging Face pi-H3",
                "note": "Free Space access; quota and availability may vary"
            },
            {
                "id": "PAID",
                "type": "paid",
                "enabled": False,
                "name": "Paid provider",
                "note": "Not configured yet"
            },
            {
                "id": "AUTO",
                "type": "automatic",
                "enabled": True
            }
        ]
    }


@app.post("/v1/videos", response_model=VideoJob)
async def create_video(
    request: VideoRequest,
    http_request: Request
):
    check_rate_limit(http_request)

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

    except Exception:
        raise HTTPException(
            status_code=503,
            detail="Video motoruna şu anda ulaşılamıyor. Daha sonra tekrar deneyin."
        )


@app.get("/v1/videos/{job_id}", response_model=VideoJob)
async def get_video_status(job_id: str):

    if job_id not in jobs:
        raise HTTPException(
            status_code=404,
            detail="Video job not found"
        )

    try:
        selected_provider = job_providers[job_id]
        engine = get_provider(selected_provider)

        result = await engine.get_status(job_id)

        video_url = result.get("videoUrl")

        if video_url and video_url.startswith("/"):
            base_url = os.getenv(
                "PUBLIC_BASE_URL",
                "https://promptvideoandroid.onrender.com"
            ).rstrip("/")

            video_url = base_url + video_url

        updated_job = VideoJob(
            jobId=job_id,
            status=normalize_status(
                result.get("status", "PROCESSING")
            ),
            progress=result.get("progress", 0),
            videoUrl=video_url,
            errorMessage=result.get("errorMessage")
        )

        jobs[job_id] = updated_job
        return updated_job

    except HTTPException:
        raise

    except Exception:
        raise HTTPException(
            status_code=503,
            detail="Video durumu şu anda alınamıyor."
        )
