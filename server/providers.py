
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

OUTPUT_DIR = Path(__file__).resolve().parent / "generated"
OUTPUT_DIR.mkdir(parents=True, exist_ok=True)

JOBS = {}
CLIENT = None


def get_client():
    global CLIENT

    if CLIENT is None:
        hf_token = os.getenv("HF_TOKEN")

        CLIENT = Client(
            SPACE_ID,
            token=hf_token
        )

    return CLIENT


def find_video_source(data: Any):
    """Gradio yanıtından video adresini bulur."""

    if isinstance(data, dict):
        preferred_keys = (
            "video_url",
            "video",
            "url",
            "path",
            "name"
        )

        for key in preferred_keys:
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


def save_video(result):
    """Üretilen videoyu Render sunucusuna indirir."""

    source = find_video_source(result)

    if not source:
        raise ValueError(
            f"Video adresi Gradio yanıtında bulunamadı: {result}"
        )

    filename = f"{uuid.uuid4().hex}.mp4"
    destination = OUTPUT_DIR / filename

    if os.path.isfile(source):
        shutil.copy2(source, destination)

    else:
        if source.startswith(("http://", "https://")):
            video_url = source
        else:
            video_url = urljoin(
                SPACE_URL + "/",
                source.lstrip("/")
            )

        with httpx.Client(
            timeout=180,
            follow_redirects=True
        ) as client:
            response = client.get(video_url)
            response.raise_for_status()

            with open(destination, "wb") as video_file:
                video_file.write(response.content)

    if not destination.exists() or destination.stat().st_size == 0:
        raise ValueError(
            "Video dosyası indirilemedi veya boş."
        )

    return f"/generated/{filename}"


def run_generation(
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
                "Video formatı 9:16 veya 16:9 olmalı."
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
