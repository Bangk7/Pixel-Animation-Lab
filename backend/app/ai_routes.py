import os
from fastapi import APIRouter, HTTPException, Response, UploadFile, File, Form
import httpx
from .ai_engine import SpritePromptRequest, build_sprite_prompt, generate_sprite_image, analyze_reference_image

router = APIRouter(prefix="/api/ai", tags=["AI Engine"])


@router.post("/sprite-prompt")
def create_sprite_prompt(payload: SpritePromptRequest):
    return {"prompt": build_sprite_prompt(payload), "provider": "local-template", "generated_image": False}


@router.post("/refine-prompt")
def refine_sprite_prompt(payload: SpritePromptRequest):
    """Return the locally refined prompt without calling a metered text API."""
    return {
        "prompt": build_sprite_prompt(payload),
        "provider": "local-template",
        "generated_image": False,
    }


@router.post("/analyze-reference")
async def analyze_reference(
    image: UploadFile = File(...),
):
    """Analyze one uploaded image and return a prompt the user can edit."""
    if image.content_type not in {"image/png", "image/jpeg", "image/webp"}:
        raise HTTPException(status_code=415, detail="Reference must be PNG, JPEG, or WEBP.")
    image_bytes = await image.read()
    if not image_bytes or len(image_bytes) > 10 * 1024 * 1024:
        raise HTTPException(status_code=413, detail="Reference image must be between 1 byte and 10 MB.")
    try:
        prompt = await analyze_reference_image(image_bytes)
        return {"prompt": prompt, "provider": "cloudflare-workers-ai", "model": os.getenv("CLOUDFLARE_VISION_MODEL", "@cf/moondream/moondream3.1-9B-A2B")}
    except RuntimeError as exc:
        raise HTTPException(status_code=503, detail=str(exc)) from exc
    except (httpx.HTTPError, KeyError, ValueError) as exc:
        raise HTTPException(status_code=502, detail="Could not analyze the uploaded reference image.") from exc


def _image_response(image_bytes: bytes, model: str) -> Response:
    provider = "cloudflare-workers-ai"
    return Response(
        content=image_bytes,
        media_type="image/png",
        headers={
            "Content-Disposition": 'attachment; filename="ai-sprite-draft.png"',
            "X-Sprite-Provider": provider,
            "X-Sprite-Model": model,
        },
    )


@router.post("/generate-sprite")
async def generate_sprite(payload: SpritePromptRequest):
    """Return an AI-generated PNG from a text prompt."""
    try:
        image_bytes, model = await generate_sprite_image(payload)
        return _image_response(image_bytes, model)
    except RuntimeError as exc:
        raise HTTPException(status_code=503, detail=str(exc)) from exc
    except (httpx.HTTPError, KeyError, IndexError, ValueError) as exc:
        raise HTTPException(status_code=502, detail="AI image generation failed or returned an invalid image") from exc


@router.post("/generate-sprite-with-reference")
async def generate_sprite_with_reference(
    image: UploadFile = File(...),
    character_description: str = Form(..., min_length=3, max_length=4000),
    animation: str = Form("idle", min_length=2, max_length=1200),
    frame_count: int = Form(8, ge=1, le=32),
    frame_width: int = Form(64, ge=8, le=256),
    frame_height: int = Form(64, ge=8, le=256),
    style: str = Form("16-bit pixel art", min_length=1, max_length=100),
    background: str = Form("transparent", pattern="^(transparent|green)$"),
):
    """Use an uploaded image as a visual identity reference for sprite generation."""
    if image.content_type not in {"image/png", "image/jpeg", "image/webp"}:
        raise HTTPException(status_code=415, detail="Reference must be PNG, JPEG, or WEBP.")
    image_bytes = await image.read()
    if not image_bytes or len(image_bytes) > 10 * 1024 * 1024:
        raise HTTPException(status_code=413, detail="Reference image must be between 1 byte and 10 MB.")
    payload = SpritePromptRequest(
        character_description=character_description,
        animation=animation,
        frame_count=frame_count,
        frame_width=frame_width,
        frame_height=frame_height,
        style=style,
        background=background,
    )
    try:
        result, model = await generate_sprite_image(payload, image_bytes)
        return _image_response(result, model)
    except RuntimeError as exc:
        raise HTTPException(status_code=503, detail=str(exc)) from exc
    except (httpx.HTTPError, KeyError, IndexError, ValueError) as exc:
        raise HTTPException(status_code=502, detail="Reference-guided image generation failed or returned an invalid image") from exc
