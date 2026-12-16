
import os
from abc import ABC, abstractmethod


class BaseVideoProvider(ABC):
    """Bütün video motorları için ortak arayüz."""

    @abstractmethod
    async def create_video(
        self,
        prompt: str,
        style: str,
        duration_seconds: int,
        aspect_ratio: str,
    ) -> dict:
        pass


class FreeVideoProvider(BaseVideoProvider):
    """Ücretsiz video motoru bağlantısı."""

    async def create_video(
        self,
        prompt: str,
        style: str,
        duration_seconds: int,
        aspect_ratio: str,
    ) -> dict:
        raise NotImplementedError(
            "Ücretsiz video motoru henüz bağlanmadı."
        )


class PaidVideoProvider(BaseVideoProvider):
    """Ücretli video motorları için ortak bağlantı noktası."""

    async def create_video(
        self,
        prompt: str,
        style: str,
        duration_seconds: int,
        aspect_ratio: str,
    ) -> dict:
        raise NotImplementedError(
            "Ücretli video motoru henüz bağlanmadı."
        )


def get_provider(provider_name: str) -> BaseVideoProvider:
    name = provider_name.upper()

    if name == "FREE":
        if os.getenv("FREE_VIDEO_ENABLED", "false").lower() != "true":
            raise ValueError("Ücretsiz video motoru henüz etkinleştirilmedi.")
        return FreeVideoProvider()

    if name == "PAID":
        if os.getenv("PAID_VIDEO_ENABLED", "false").lower() != "true":
            raise ValueError("Ücretli video motoru henüz etkinleştirilmedi.")
        return PaidVideoProvider()

    raise ValueError(f"Bilinmeyen video motoru: {name}")
