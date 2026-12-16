
import os
import uuid
import shutil
import asyncio
from pathlib import Path
from typing import Any
from urllib.parse import urljoin

import httpx
from gradio_client import Client


SPACE_ID = "Lakonik/pi-H3"
SPACE_URL = "https://lakonik-pi-h3.hf.space"

AGNES_URL = "https://apihub.agnes-ai.com"
AGNES_MODEL = "agnes-video-2.5-flash"

OUTPUT_DIR = Path(__file__).resolve().parent / "generated"
OUTPUT_DIR.mkdir(parents=True, exist_ok=True)

JOBS = {}
CLIENT = None


def get_client():
    global CLIENT
    if CLIENT is None:
        CLIENT = Client(SPACE_ID)
    return CLIENT


def find_video_source(data: Any):
    if isinstance(data, dict):
        for key in ("video_url", "video", "url", "path", "name"):
            if key in data:
                found = find_video_source(data[key])
                if found:
                    return found

        for value in data.values():
            found = find_video_source(value)
            if found:
                return found

    elif isinstance(data, (list, tuple)):
        for value in data:
            found = find_video_source(value)
            if found:
                return found

    elif isinstance(data, str):
        if data.startswith(("http://", "https://", "/")):
            return data
        if os.path.isfile(data):
            return data

    return None


def download_video(source: str, base_url: str = SPACE_URL):
    filename = f"{uuid.uuid4().hex}.mp4"
    destination = OUTPUT_DIR / filename

    if os.path.isfile(source):
        shutil.copy2(source, destination)
    else:
        if source.startswith(("http://", "https://")):
            video_url = source
        else:
            video_url = urljoin(
                base_url.rstrip("/") + "/",
                source.lstrip("/")
            )

        with httpx.Client(
            timeout=180,
            follow_redirects=True
        ) as client:
            response = client.get(video_url)
            response.raise_for_status()
            destination.write_bytes(response.content)

    if not destination.exists() or destination.stat().st_size == 0:
        raise ValueError("Video dosyası indirilemedi veya boş.")

    return f"/generated/{filename}"


# HUGGING FACE MOTORU

def run_huggingface_generation(
    prompt: str,
    duration_seconds: int,
    aspect_ratio: str
):
    client = get_client()

    return client.submit(
        prompt=prompt,
        seed=0,
        randomize=True,
        in_image="",
        in_last_image="",
        aspect_ratio=aspect_ratio,
        megapixels=1.0,
        duration=float(duration_seconds),
        steps=2,
        remove_decoder=True,
        api_name="/generate"
    )


async def create_huggingface_job(
    prompt: str,
    duration_seconds: int,
    aspect_ratio: str
):
    job = await asyncio.to_thread(
        run_huggingface_generation,
        prompt,
        duration_seconds,
        aspect_ratio
    )

    job_id = str(uuid.uuid4())

    JOBS[job_id] = {
        "provider": "HUGGINGFACE",
        "job": job,
        "status": "PROCESSING",
        "videoUrl": None,
        "errorMessage": None
    }

    return {
        "jobId": job_id,
        "status": "PROCESSING",
        "progress": 5,
        "videoUrl": None,
        "errorMessage": None
    }


async def get_huggingface_status(job_id: str, item: dict):
    job = item["job"]

    if item["status"] == "COMPLETED":
        return {
            "jobId": job_id,
            "status": "COMPLETED",
            "progress": 100,
            "videoUrl": item["videoUrl"],
            "errorMessage": None
        }

    if item["status"] == "FAILED":
        return {
            "jobId": job_id,
            "status": "FAILED",
            "progress": 0,
            "videoUrl": None,
            "errorMessage": item["errorMessage"]
        }

    try:
        is_done = await asyncio.to_thread(job.done)

        if not is_done:
            return {
                "jobId": job_id,
                "status": "PROCESSING",
                "progress": 50,
                "videoUrl": None,
                "errorMessage": None
            }

        result = await asyncio.to_thread(job.result)
        source = find_video_source(result)

        if not source:
            raise ValueError("Hugging Face video adresi bulunamadı.")

        video_url = await asyncio.to_thread(
            download_video,
            source,
            SPACE_URL
        )

        item["status"] = "COMPLETED"
        item["videoUrl"] = video_url

        return {
            "jobId": job_id,
            "status": "COMPLETED",
            "progress": 100,
            "videoUrl": video_url,
            "errorMessage": None
        }

    except Exception as error:
        item["status"] = "FAILED"
        item["errorMessage"] = str(error)

        return {
            "jobId": job_id,
            "status": "FAILED",
            "progress": 0,
            "videoUrl": None,
            "errorMessage": str(error)
        }


# AGNES AI MOTORU

async def create_agnes_job(
    prompt: str,
    duration_seconds: int,
    aspect_ratio: str
):
    api_key = os.getenv("AGNES_API_KEY")

    if not api_key:
        raise ValueError("AGNES_API_KEY Render ortamında bulunamadı.")

    payload = {
        "model": AGNES_MODEL,
        "prompt": prompt,
        "mode": "text",
        "seconds": str(duration_seconds),
        "size": "720P",
        "aspect_ratio": aspect_ratio,
        "n": 1
    }

    headers = {
        "Authorization": f"Bearer {api_key}",
        "Content-Type": "application/json"
    }

    async with httpx.AsyncClient(timeout=90) as client:
        response = await client.post(
            f"{AGNES_URL}/v1/videos",
            json=payload,
            headers=headers
        )
        response.raise_for_status()
        data = response.json()

    video_id = (
        data.get("video_id")
        or data.get("id")
        or data.get("task_id")
    )

    if not video_id:
        raise ValueError(f"Agnes video kimliği döndürmedi: {data}")

    job_id = str(uuid.uuid4())

    JOBS[job_id] = {
        "provider": "AGNES",
        "video_id": str(video_id),
        "status": "PROCESSING",
        "videoUrl": None,
        "errorMessage": None
    }

    return {
        "jobId": job_id,
        "status": "PROCESSING",
        "progress": 5,
        "videoUrl": None,
        "errorMessage": None
    }


async def get_agnes_status(job_id: str, item: dict):
    if item["status"] == "COMPLETED":
        return {
            "jobId": job_id,
            "status": "COMPLETED",
            "progress": 100,
            "videoUrl": item["videoUrl"],
            "errorMessage": None
        }

    if item["status"] == "FAILED":
        return {
            "jobId": job_id,
            "status": "FAILED",
            "progress": 0,
            "videoUrl": None,
            "errorMessage": item["errorMessage"]
        }

    api_key = os.getenv("AGNES_API_KEY")

    headers = {
        "Authorization": f"Bearer {api_key}"
    }

    params = {
        "video_id": item["video_id"],
        "model_name": AGNES_MODEL
    }

    try:
        async with httpx.AsyncClient(timeout=90) as client:
            response = await client.get(
                f"{AGNES_URL}/agnesapi",
                params=params,
                headers=headers
            )
            response.raise_for_status()
            data = response.json()

        status = str(data.get("status", "")).lower()

        if status in ("failed", "error"):
            raise ValueError(
                str(data.get("error") or data.get("message") or data)
            )

        if status not in ("completed", "success", "succeeded", "done"):
            return {
                "jobId": job_id,
                "status": "PROCESSING",
                "progress": data.get("progress", 50),
                "videoUrl": None,
                "errorMessage": None
            }

        source = (
            data.get("url")
            or data.get("video_url")
            or data.get("videoUrl")
        )

        if not source:
            raise ValueError(f"Agnes video adresi döndürmedi: {data}")

        video_url = await asyncio.to_thread(
            download_video,
            source,
            AGNES_URL
        )

        item["status"] = "COMPLETED"
        item["videoUrl"] = video_url

        return {
            "jobId": job_id,
            "status": "COMPLETED",
            "progress": 100,
            "videoUrl": video_url,
            "errorMessage": None
        }

    except Exception as error:
        item["status"] = "FAILED"
        item["errorMessage"] = str(error)

        return {
            "jobId": job_id,
            "status": "FAILED",
            "progress": 0,
            "videoUrl": None,
            "errorMessage": str(error)
        }


# ÜCRETSİZ MOTOR SEÇİCİSİ

class FreeVideoProvider:

    async def create_video(
        self,
        prompt: str,
        style: str,
        duration_seconds: int,
        aspect_ratio: str
    ) -> dict:

        if not 5 <= duration_seconds <= 15:
            raise ValueError("Video süresi 5-15 saniye arasında olmalı.")

        if aspect_ratio not in ("9:16", "16:9"):
            raise ValueError("Format 9:16 veya 16:9 olmalı.")

        final_prompt = f"{prompt}. Visual style: {style}."

        # Agnes 4-12 saniye destekliyor.
        # 15 saniyelik videolar Hugging Face'e gider.
        if os.getenv("AGNES_API_KEY") and duration_seconds <= 12:
            try:
                return await create_agnes_job(
                    final_prompt,
                    duration_seconds,
                    aspect_ratio
                )
            except Exception:
                # Agnes erişilemiyorsa Hugging Face'i dene.
                pass

        return await create_huggingface_job(
            final_prompt,
            duration_seconds,
            aspect_ratio
        )

    async def get_status(self, job_id: str) -> dict:
        if job_id not in JOBS:
            raise ValueError("Video işi bulunamadı veya sunucu yeniden başladı.")

        item = JOBS[job_id]

        if item["provider"] == "AGNES":
            return await get_agnes_status(job_id, item)

        return await get_huggingface_status(job_id, item)


class PaidVideoProvider:

    async def create_video(self, *args, **kwargs):
        raise ValueError("Ücretli video motoru yapılandırılmadı.")

    async def get_status(self, job_id: str):
        raise ValueError("Ücretli video motoru yapılandırılmadı.")


def get_provider(provider_name: str):
    name = provider_name.upper()

    if name in ("FREE", "AUTO"):
        return FreeVideoProvider()

    if name == "PAID":
        return PaidVideoProvider()

    raise ValueError(f"Bilinmeyen video motoru: {name}")
