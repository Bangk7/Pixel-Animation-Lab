"""Provider adapters for AI-assisted sprite generation.

Text prompt refinement and image generation use separate provider credentials.
Cloudflare Workers AI is the preferred image provider; the legacy
OpenAI-compatible image adapter remains available as a fallback.
"""
import base64
import os
from io import BytesIO

import httpx
from PIL import Image, UnidentifiedImageError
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
        f"IDENTITY LOCK: Treat the supplied character description and reference image as "
        f"the source of truth. Do not redesign, reinterpret, age, replace, or add character "
        f"features. Keep the face, hairstyle, hair color, body proportions, clothing layers, "
        f"accessories, weapon silhouette, and exact color palette consistent in every cell. "
        f"Only change pose, limb position, expression required by the action, and small "
        f"motion details. Keep scale, camera angle, lighting, and outline weight consistent. "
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


def _validate_and_normalize_png(image_bytes: bytes) -> bytes:
    """Validate provider output and normalize it to PNG for the Android client."""
    try:
        with Image.open(BytesIO(image_bytes)) as image:
            image.load()
            output = BytesIO()
            image.save(output, format="PNG")
            return output.getvalue()
    except (UnidentifiedImageError, OSError) as exc:
        raise ValueError("Image provider returned an invalid image.") from exc


async def _generate_with_cloudflare(prompt: str, reference_image: bytes | None = None) -> tuple[bytes, str]:
    """Call FLUX.2 klein using multipart form data, optionally with a reference image."""
    account_id = os.getenv("CLOUDFLARE_ACCOUNT_ID")
    api_token = os.getenv("CLOUDFLARE_API_TOKEN")
    model = os.getenv("CLOUDFLARE_IMAGE_MODEL", "@cf/black-forest-labs/flux-2-klein-4b")
    if not account_id or not api_token:
        raise RuntimeError(
            "Cloudflare image provider is not configured. Set CLOUDFLARE_ACCOUNT_ID "
            "and CLOUDFLARE_API_TOKEN on the backend."
        )

    # FLUX.2 klein accepts up to four reference images, each smaller than 512x512.
    files = {
        "prompt": (None, prompt),
        "width": (None, "1024"),
        "height": (None, "768"),
    }
    if reference_image:
        try:
            with Image.open(BytesIO(reference_image)) as reference:
                reference.load()
                reference.thumbnail((511, 511))
                normalized = BytesIO()
                reference.convert("RGB").save(normalized, format="PNG")
                files["input_image_0"] = ("reference.png", normalized.getvalue(), "image/png")
        except (UnidentifiedImageError, OSError) as exc:
            raise ValueError("Reference image is not a valid image file.") from exc

    url = f"https://api.cloudflare.com/client/v4/accounts/{account_id}/ai/run/{model}"
    async with httpx.AsyncClient(timeout=180.0) as client:
        response = await client.post(
            url,
            headers={"Authorization": f"Bearer {api_token}"},
            files=files,
        )
        response.raise_for_status()
        payload = response.json()
    encoded = payload.get("result", {}).get("image")
    if not encoded:
        raise ValueError("Cloudflare Workers AI returned no image.")
    try:
        image_bytes = base64.b64decode(encoded, validate=True)
    except (ValueError, TypeError) as exc:
        raise ValueError("Cloudflare Workers AI returned invalid image data.") from exc
    return _validate_and_normalize_png(image_bytes), model


async def _generate_with_openai_compatible(
    prompt: str,
    reference_image: bytes | None,
    reference_filename: str,
    reference_content_type: str,
) -> tuple[bytes, str]:
    api_key = os.getenv("SPRITE_IMAGE_API_KEY")
    base_url = os.getenv("SPRITE_IMAGE_BASE_URL", "https://api.openai.com/v1").rstrip("/")
    model = os.getenv("SPRITE_IMAGE_MODEL", "gpt-image-1")
    if not api_key:
        raise RuntimeError(
            "AI image provider is not configured. Set CLOUDFLARE_ACCOUNT_ID and "
            "CLOUDFLARE_API_TOKEN for Cloudflare Workers AI."
        )
    headers = {"Authorization": f"Bearer {api_key}"}
    async with httpx.AsyncClient(timeout=120.0) as client:
        if reference_image:
            files = {"image": (reference_filename, reference_image, reference_content_type)}
            data_fields = {
                "model": model, "prompt": prompt, "size": "1024x1024",
                "quality": "medium", "output_format": "png", "n": "1"
            }
            response = await client.post(
                f"{base_url}/images/edits", headers=headers, data=data_fields, files=files
            )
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
    return _validate_and_normalize_png(image_bytes), model


async def generate_sprite_image(
    data: SpritePromptRequest,
    reference_image: bytes | None = None,
    reference_filename: str = "character-reference.png",
    reference_content_type: str = "image/png",
) -> tuple[bytes, str]:
    """Generate a sprite image using Cloudflare first, then the legacy image adapter."""
    prompt = (
        build_sprite_prompt(data)
        + " Render this as a clean game-art production sprite sheet, not a mockup or editor screenshot. "
        + "Keep the complete sheet centered with generous safe margins. "
        + "The requested per-cell pixel dimensions describe the intended grid; output is a draft image "
        + "that may need pixel-grid slicing and cleanup before game use."
    )

    if os.getenv("CLOUDFLARE_ACCOUNT_ID") or os.getenv("CLOUDFLARE_API_TOKEN"):
        return await _generate_with_cloudflare(prompt, reference_image)

    return await _generate_with_openai_compatible(
        prompt, reference_image, reference_filename, reference_content_type
    )
