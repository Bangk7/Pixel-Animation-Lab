"""Provider adapters for AI-assisted sprite prompt planning.

No fake generations: missing credentials/providers produce an explicit unavailable error.
"""
import os
import httpx
from pydantic import BaseModel, Field

class SpritePromptRequest(BaseModel):
    character_description: str = Field(min_length=3, max_length=1200)
    animation: str = Field(default="idle", min_length=2, max_length=40)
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
        raise RuntimeError("AI provider is not configured. Set SPRITE_AI_API_KEY on the backend.")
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
