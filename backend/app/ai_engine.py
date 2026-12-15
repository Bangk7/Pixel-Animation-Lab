"""Provider adapters for AI-assisted sprite generation.

Text prompt refinement and image generation use separate provider credentials.
Image generation is real only when an image provider is configured.
"""
import base64
import os

import httpx
from PIL import Image, UnidentifiedImageError
from io import BytesIO
from pydantic import BaseModel, Field


class SpritePromptRequest(BaseModel):
    character_description: str = Field(min_length=3, max_length=1200)
    animation: str = Field(default="idle", min_length=2, max_length=1200)
    frame_count: int = Field(default=8, ge=1, le=32)
    frame_width: int = Field(default=64, ge=8, le=256)
    frame_height: int = Field(default=64, ge=8, le=256)
    style: str = Field(default="16-bit pixel art", max_length=100)
    background: str = Field(default="transparent", pattern="^(transparent|green)$")


def build_sprite_prompt(data: SpritePromptRequest) -> str:
    bg = "transparent background" if data.background == "transparent" else "solid #00FF00 green background"
    return (
        f"Create a {data.frame_count}-frame sprite animation sheet in {data.style}. "
        f"Character reference: {data.character_description}. "
        f"Animation: {data.animation}. Preserve the same character identity, outfit, "
        f"palette, proportions and equipment across every frame. "
        f"Arrange frames left-to-right in chronological order on a strict grid; "
        f"each cell exactly {data.frame_width}x{data.frame_height} pixels. "
        f"Use crisp pixel clusters, nearest-neighbor pixel edges, consistent scale and baseline. "
        f"Background: {bg}. No text, labels, watermark, shadows outside the character, or extra frames."
    )


async def ask_text_provider(prompt: str) -> str:
    """Call an OpenAI-compatible text endpoint configured on the server."""
    api_key = os.getenv("SPRITE_AI_API_KEY")
    base_url = os.getenv("SPRITE_AI_BASE_URL", "https://api.deepseek.com").rstrip("/")
    model = os.getenv("SPRITE_AI_MODEL", "deepseek-chat")
    if not api_key:
        raise RuntimeError("AI text provider is not configured. Set SPRITE_AI_API_KEY on the backend.")
    async with httpx.AsyncClient(timeout=45.0) as client:
        response = await client.post(
            f"{base_url}/chat/completions",
            headers={"Authorization": f"Bearer {api_key}"},
            json={
                "model": model,
                "messages": [
                    {"role": "system", "content": "You are a 2D pixel-art animation technical director. Refine prompts precisely; do not claim to generate images."},
                    {"role": "user", "content": prompt}
                ],
                "temperature": 0.4
            }
        )
        response.raise_for_status()
        payload = response.json()
        return payload["choices"][0]["message"]["content"]


async def _decode_provider_image(response: httpx.Response) -> tuple[bytes, str]:
    response.raise_for_status()
    payload = response.json()
    item = payload["data"][0]
    if item.get("b64_json"):
        image_bytes = base64.b64decode(item["b64_json"], validate=True)
    elif item.get("url"):
        image_response = await response._request.extensions.get("client").get(item["url"])
        image_response.raise_for_status()
        image_bytes = image_response.content
    else:
        raise ValueError("Image provider returned neither b64_json nor url.")
    try:
        with Image.open(BytesIO(image_bytes)) as image:
            image.verify()
    except (UnidentifiedImageError, OSError) as exc:
        raise ValueError("Image provider returned an invalid image.") from exc
    return image_bytes, payload.get("model", os.getenv("SPRITE_IMAGE_MODEL", "gpt-image-1"))


async def generate_sprite_image(data: SpritePromptRequest, reference_image: bytes | None = None, reference_filename: str = "character-reference.png") -> tuple[bytes, str]:
    """Generate a sprite image, optionally conditioning it on an uploaded character reference."""
    api_key = os.getenv("SPRITE_IMAGE_API_KEY")
    base_url = os.getenv("SPRITE_IMAGE_BASE_URL", "https://api.openai.com/v1").rstrip("/")
    model = os.getenv("SPRITE_IMAGE_MODEL", "gpt-image-1")
    if not api_key:
        raise RuntimeError("AI image provider is not configured. Set SPRITE_IMAGE_API_KEY on the backend.")

    prompt = (
        build_sprite_prompt(data)
        + " Render this as a clean game-art production sprite sheet, not a mockup or editor screenshot. "
        + "Keep the complete sheet centered with generous safe margins. "
        + "The requested per-cell pixel dimensions describe the intended grid; output is a draft image "
        + "that may need pixel-grid slicing and cleanup before game use."
    )
    headers = {"Authorization": f"Bearer {api_key}"}
    async with httpx.AsyncClient(timeout=120.0) as client:
        if reference_image:
            files = {"image": (reference_filename, reference_image, "image/png")}
            data_fields = {
                "model": model, "prompt": prompt, "size": "1024x1024",
                "quality": "medium", "output_format": "png", "n": "1"
            }
            response = await client.post(f"{base_url}/images/edits", headers=headers, data=data_fields, files=files)
        else:
            response = await client.post(
                f"{base_url}/images/generations",
                headers=headers,
                json={"model": model, "prompt": prompt, "size": "1024x1024", "quality": "medium", "output_format": "png", "n": 1},
            )
        response.raise_for_status()
        payload = response.json()
        item = payload["data"][0]
        if item.get("b64_json"):
            image_bytes = base64.b64decode(item["b64_json"], validate=True)
        elif item.get("url"):
            image_response = await client.get(item["url"])
            image_response.raise_for_status()
            image_bytes = image_response.content
        else:
            raise ValueError("Image provider returned neither b64_json nor url.")

    try:
        with Image.open(BytesIO(image_bytes)) as image:
            image.verify()
    except (UnidentifiedImageError, OSError) as exc:
        raise ValueError("Image provider returned an invalid image.") from exc
    return image_bytes, model
