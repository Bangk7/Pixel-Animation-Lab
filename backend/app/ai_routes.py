from fastapi import APIRouter, HTTPException
from fastapi.responses import Response
import httpx
from .ai_engine import SpritePromptRequest, build_sprite_prompt, ask_text_provider, generate_sprite_image

router = APIRouter(prefix="/api/ai", tags=["AI Engine"])


@router.post("/sprite-prompt")
def create_sprite_prompt(payload: SpritePromptRequest):
    return {"prompt": build_sprite_prompt(payload), "provider": "local-template", "generated_image": False}


@router.post("/refine-prompt")
async def refine_sprite_prompt(payload: SpritePromptRequest):
    prompt = build_sprite_prompt(payload)
    try:
        refined = await ask_text_provider(prompt)
        return {"prompt": refined, "provider": "configured-text-model", "generated_image": False}
    except RuntimeError as exc:
        raise HTTPException(status_code=503, detail=str(exc)) from exc
    except (httpx.HTTPError, KeyError, ValueError) as exc:
        raise HTTPException(status_code=502, detail="AI provider request failed or returned an invalid response") from exc


@router.post("/generate-sprite")
async def generate_sprite(payload: SpritePromptRequest):
    """Return a real AI-generated PNG. Requires a separately configured image provider."""
    try:
        image_bytes, model = await generate_sprite_image(payload)
        return Response(
            content=image_bytes,
            media_type="image/png",
            headers={
                "Content-Disposition": 'attachment; filename="ai-sprite-draft.png"',
                "X-Sprite-Provider": "openai-compatible-images",
                "X-Sprite-Model": model,
            },
        )
    except RuntimeError as exc:
        raise HTTPException(status_code=503, detail=str(exc)) from exc
    except (httpx.HTTPError, KeyError, IndexError, ValueError) as exc:
        raise HTTPException(status_code=502, detail="AI image generation failed or returned an invalid image") from exc
