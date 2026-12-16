
import os
from abc import ABC, abstractmethod
from typing import Any

import httpx


class BaseVideoProvider(ABC):
    """Tüm video motorları için ortak bağlantı arayüzü."""

    def __init__(self, prefix: str):
        self.prefix = prefix
        self.create_url = os.getenv(f"{prefix}_VIDEO_CREATE_URL", "")
        self.status_url = os.getenv(f"{prefix}_VIDEO_STATUS_URL", "")
        self.api_key = os.getenv(f"{prefix}_VIDEO_API_KEY", "")

    def check_config(self):
        if not self.create_url or not self.status_url:
            raise ValueError(
                f"{self.prefix} video motoru URL ayarları eksik."
            )

    def headers(self):
        result = {"Content-Type": "application/json"}

        if self.api_key:
            result["Authorization"] = f"Bearer {self.api_key}"

        return result

    @abstractmethod
    async def create_video(
        self,
        prompt: str,
        style: str,
        duration_seconds: int,
        aspect_ratio: str,
    ) -> dict:
        pass

    async def get_status(self, job_id: str) -> dict:
        self.check_config()

        url = self.status_url.replace("{job_id}", job_id)

        async with httpx.AsyncClient(timeout=60) as client:
            response = await client.get(
                url,
                headers=self.headers()
            )
            response.raise_for_status()
            data = response.json()

        return self.normalize_response(data, job_id)

    @staticmethod
    def normalize_response(data: dict, fallback_id: str = "") -> dict:
        return {
            "jobId": str(
                data.get("jobId")
                or data.get("id")
                or fallback_id
            ),
            "status": str(
                data.get("status", "PROCESSING")
            ).upper(),
            "progress": int(data.get("progress", 0)),
            "videoUrl": (
                data.get("videoUrl")
                or data.get("video_url")
                or data.get("url")
            ),
            "errorMessage": (
                data.get("errorMessage")
                or data.get("error")
            ),
        }


class HttpVideoProvider(BaseVideoProvider):
    """Standart HTTP API kullanan video motoru bağlantısı."""

    async def create_video(
        self,
        prompt: str,
        style: str,
        duration_seconds: int,
        aspect_ratio: str,
    ) -> dict:
        self.check_config()

        payload = {
            "prompt": prompt,
            "style": style,
            "durationSeconds": duration_seconds,
            "aspectRatio": aspect_ratio,
        }

        async with httpx.AsyncClient(timeout=120) as client:
            response = await client.post(
                self.create_url,
                json=payload,
                headers=self.headers()
            )
            response.raise_for_status()
            data = response.json()

        result = self.normalize_response(data)

        if not result["jobId"]:
            raise ValueError(
                "Video servisi yanıtında jobId veya id bulunamadı."
            )

        return result


class FreeVideoProvider(HttpVideoProvider):
    """Ücretsiz video motoru."""

    def __init__(self):
        super().__init__("FREE")


class PaidVideoProvider(HttpVideoProvider):
    """Ücretli video motoru."""

    def __init__(self):
        super().__init__("PAID")


def get_provider(provider_name: str) -> BaseVideoProvider:
    name = provider_name.upper()

    if name == "FREE":
        return FreeVideoProvider()

    if name == "PAID":
        return PaidVideoProvider()

    raise ValueError(f"Bilinmeyen video motoru: {name}")
