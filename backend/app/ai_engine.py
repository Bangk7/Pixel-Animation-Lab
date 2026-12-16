"""Provider adapters for AI-assisted sprite generation.

Text prompt refinement and image generation use separate provider credentials.
Cloudflare Workers AI is the only supported image provider. No paid image-provider fallback is used.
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
        f"Character description: {data.character_description}. "
        f"Animation: {data.animation}. Preserve the same character identity, outfit, "
        f"palette, proportions and equipment across every frame. "
        f"IDENTITY LOCK: Do not redesign, reinterpret, age, replace, or add character "
        f"features. Keep the face, hairstyle, hair color, body proportions, clothing layers, "
        f"accessories, weapon silhouette, and exact color palette consistent in every cell. "
        f"Only change pose, limb position, expression required by the action, and small "
        f"motion details. Keep scale, camera angle, lighting, and outline weight consistent. "
        f"Arrange frames left-to-right in chronological order on a strict grid; "
        f"each cell exactly {data.frame_width}x{data.frame_height} pixels. "
        f"Use crisp pixel clusters, nearest-neighbor pixel edges, consistent scale and baseline. "
        f"Background: {bg}. No text, labels, watermark, shadows outside the character, or extra frames."
    )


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


async def generate_sprite_image(
    data: SpritePromptRequest,
    reference_image: bytes | None = None,
) -> tuple[bytes, str]:
    """Generate a sprite image using Cloudflare Workers AI only."""
    columns = max(1, int((data.frame_count * 4 / 3) ** 0.5 + 0.999))
    rows = (data.frame_count + columns - 1) // columns
    if reference_image:
        # When a reference is uploaded, it is the visual source of truth.
        # Free-form text may describe the action, but must never replace the
        # reference character's age, face, hair, facial hair, armor, outfit,
        # headgear, palette, or carried equipment.
        prompt = (
            f"Create a {data.frame_count}-frame {data.style} animation sheet using the "
            "attached reference image as the PRIMARY AND AUTHORITATIVE visual identity. "
            "Reproduce the exact same character shown in the reference: same apparent age, "
            "face, facial hair, hairstyle, headgear, armor or clothing, colors, body shape, "
            "weapons, shield, accessories, and overall silhouette. Do not turn the character "
            "into a different person, do not remove distinctive equipment, and do not replace "
            "the outfit or palette. The written character description is secondary guidance "
            "only; IGNORE any written trait that conflicts with the reference image. "
            f"Requested action: {data.animation}. Make {data.frame_count} distinct sequential "
            "poses of that same character, changing only pose and movement needed for the action. "
            "Keep the character design identical in every frame. Arrange the frames left-to-right "
            f"in a strict grid of exactly {columns} columns and {rows} rows, "
            f"with exactly {data.frame_count} occupied cells, no missing or extra poses. "
            f"Intended cell size: {data.frame_width}x{data.frame_height} pixels. "
            "Use crisp pixel clusters, consistent scale, camera angle, baseline, and outline weight. "
            + ("Use a transparent background. " if data.background == "transparent" else "Use a solid flat #00FF00 green background. ")
            + "No text, labels, watermark, mockup, editor interface, or unrelated characters."
        )
    else:
        prompt = (
            build_sprite_prompt(data)
            + " Render this as a clean game-art production sprite sheet, not a mockup or editor screenshot. "
            + f"Arrange the frames in exactly {columns} columns and {rows} rows, with exactly {data.frame_count} occupied cells. "
            + "Keep the complete sheet centered with generous safe margins. "
            + "The requested per-cell pixel dimensions describe the intended grid; output is a draft image "
            + "that may need pixel-grid slicing and cleanup before game use."
        )

    return await _generate_with_cloudflare(prompt, reference_image)


async def analyze_reference_image(image_bytes: bytes) -> str:
    """Describe visible character design traits with Cloudflare vision, then form an editable prompt."""
    account_id = os.getenv("CLOUDFLARE_ACCOUNT_ID")
    api_token = os.getenv("CLOUDFLARE_API_TOKEN")
    model = os.getenv("CLOUDFLARE_VISION_MODEL", "@cf/moondream/moondream3.1-9B-A2B")
    if not account_id or not api_token:
        raise RuntimeError(
            "Cloudflare vision is not configured. Set CLOUDFLARE_ACCOUNT_ID "
            "and CLOUDFLARE_API_TOKEN on the backend."
        )
    try:
        with Image.open(BytesIO(image_bytes)) as source:
            source.load()
            source.thumbnail((1024, 1024))
            normalized = BytesIO()
            source.convert("RGB").save(normalized, format="JPEG", quality=88)
            mime = "image/jpeg"
            encoded = base64.b64encode(normalized.getvalue()).decode("ascii")
    except (UnidentifiedImageError, OSError) as exc:
        raise ValueError("Reference image is not a valid image file.") from exc

    url = f"https://api.cloudflare.com/client/v4/accounts/{account_id}/ai/run/{model}"
    request_body = {
        "task": "query",
        "image": f"data:{mime};base64,{encoded}",
        "question": (
            "Describe the visible fictional game character for a pixel-art sprite artist. "
            "Be specific about apparent age range, face shape, facial hair if visible, "
            "hair style and color, headwear, clothing and armor shapes, clothing layers, "
            "fabric or material appearance, dominant and accent colors, body proportions, "
            "pose, and non-weapon accessories. Do not guess hidden details. "
            "Do not describe weapons or weapon-like objects. "
            "Clearly say when a detail is unclear or partly hidden. "
            "Return concise visual facts only, not an art prompt."
        ),
        "reasoning": False,
        "max_tokens": 700,
        "temperature": 0.1,
    }
    async with httpx.AsyncClient(timeout=90.0) as client:
        response = await client.post(
            url,
            headers={"Authorization": f"Bearer {api_token}", "Content-Type": "application/json"},
            json=request_body,
        )
        response.raise_for_status()
        payload = response.json()
    facts = payload.get("result", {}).get("answer", "").strip()
    if not facts:
        raise ValueError("Vision model returned no description for this image.")
    return (
        "REFERENCE IMAGE VISUAL DESCRIPTION (use these visible facts as the source of truth): "
        + facts
        + "\\n\\nCreate a faithful 16-bit pixel-art game character based on the uploaded image. "
        "Preserve the same recognizable face, apparent age, hair, facial hair, headwear, "
        "clothing design, clothing layers, proportions, and visible color palette. "
        "Do not invent details that are hidden or unclear. Do not replace the character "
        "with a generic design. Keep the same identity across every animation frame. "
        "Only change pose and movement to match the selected animation. "
        "Clean dark outlines, crisp pixel clusters, consistent scale and camera angle. "
        "No text, labels, watermark, extra characters, or unrelated props."
    )
