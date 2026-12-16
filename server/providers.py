
from abc import ABC, abstractmethod
from typing import Optional


class VideoProvider(ABC):
    """Tüm video motorları için ortak arayüz."""

    name: str
    is_free: bool

    @abstractmethod
    async def create_video(
        self,
        prompt: str,
        style: str,
        duration_seconds: int,
        aspect_ratio: str = "9:16"
    ) -> dict:
        pass


class FreeVideoProvider(VideoProvider):
    name = "FREE"
    is_free = True

    async def create_video(
        self,
        prompt: str,
        style: str,
        duration_seconds: int,
        aspect_ratio: str = "9:16"
    ) -> dict:
        raise NotImplementedError(
            "Ücretsiz video motoru henüz bağlanmadı."
        )


class PaidVideoProvider(VideoProvider):
    name = "PAID"
    is_free = False

    async def create_video(
        self,
        prompt: str,
        style: str,
        duration_seconds: int,
        aspect_ratio: str = "9:16"
    ) -> dict:
        raise NotImplementedError(
            "Ücretli video motoru henüz bağlanmadı."
        )


def get_provider(provider: str) -> VideoProvider:
    """İstenen video motorunu seçer."""

    selected = provider.upper()

    if selected == "FREE":
        return FreeVideoProvider()

    if selected == "PAID":
        return PaidVideoProvider()

    raise ValueError("Geçersiz video motoru seçimi.")
