
import os
import uuid
import shutil
import asyncio
from pathlib import Path
from typing import Any

from gradio_client import Client


SPACE_ID = "Lakonik/pi-H3"
OUTPUT_DIR = Path(__file__).resolve().parent / "generated"
OUTPUT_DIR.mkdir(parents=True, exist_ok=True)

JOBS = {}
CLIENT = None


def get_client():
    global CLIENT

    if CLIENT is None:
        CLIENT = Client(
            SPACE_ID,
            hf_token=os.getenv("HF_TOKEN") or None
        )

    return CLIENT


def find_video_file(data: Any):
    if isinstance(data, dict):
        for key in ("video", "path", "url", "name"):
            value = data.get(key)

            if value:
                found = find_video_file(value)
                if found:
                    return found

        for value in data.values():
            found = find_video_file(value)
            if found:
                return found

    elif isinstance(data, (list, tuple)):
        for value in data:
            found = find_video_file(value)
            if found:
                return found

    elif isinstance(data, str):
        if data.startswith(("http://", "https://")):
            return data

        if os.path.isfile(data):
            return data

    return None


def save_video(result):
    source = find_video_file(result)

    if not source:
        raise ValueError(
            f"Video dosyası yanıt içinde bulunamadı: {result}"
        )

    if source.startswith(("http://", "https://")):
        return source

    extension = Path(source).suffix or ".mp4"
    filename = f"{uuid.uuid4().hex}{extension}"
    destination = OUTPUT_DIR / filename

    shutil.copy2(source, destination)

    return f"/generated/{filename}"


def run_generation(prompt, duration_seconds, aspect_ratio):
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


class BaseVideoProvider:

    async def create_video(
        self,
        prompt: str,
        style: str,
        duration_seconds: int,
        aspect_ratio: str
    ) -> dict:

        if not 5 <= duration_seconds <= 15:
            raise ValueError(
                "Video süresi 5-15 saniye arasında olmalı."
            )

        if aspect_ratio not in ("9:16", "16:9"):
            raise ValueError(
                "Görüntü oranı 9:16 veya 16:9 olmalı."
            )

        final_prompt = f"{prompt}. Visual style: {style}."

        job_id = str(uuid.uuid4())

        job = await asyncio.to_thread(
            run_generation,
            final_prompt,
            duration_seconds,
            aspect_ratio
        )

        JOBS[job_id] = {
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

    async def get_status(self, job_id: str) -> dict:

        if job_id not in JOBS:
            raise ValueError(
                "Video işi bulunamadı veya sunucu yeniden başladı."
            )

        item = JOBS[job_id]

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

        job = item["job"]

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

            video_url = await asyncio.to_thread(
                save_video,
                result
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


class FreeVideoProvider(BaseVideoProvider):
    """Hugging Face pi-H3 ücretsiz erişim motoru."""


class PaidVideoProvider:

    async def create_video(self, *args, **kwargs):
        raise ValueError(
            "Ücretli video motoru henüz yapılandırılmadı."
        )

    async def get_status(self, job_id: str):
        raise ValueError(
            "Ücretli video motoru henüz yapılandırılmadı."
        )


def get_provider(provider_name: str):
    name = provider_name.upper()

    if name in ("FREE", "AUTO"):
        return FreeVideoProvider()

    if name == "PAID":
        return PaidVideoProvider()

    raise ValueError(
        f"Bilinmeyen video motoru: {name}"
    )
