from fastapi import APIRouter, HTTPException
import httpx
from .ai_engine import SpritePromptRequest, build_sprite_prompt, ask_text_provider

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
