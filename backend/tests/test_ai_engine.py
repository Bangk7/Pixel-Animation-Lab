import base64
import pytest
from PIL import Image
from io import BytesIO

from app.ai_engine import SpritePromptRequest, build_sprite_prompt, generate_sprite_image


def test_prompt_contains_grid_and_character_constraints():
    result = build_sprite_prompt(SpritePromptRequest(
        character_description="warrior with silver sword",
        animation="walk",
        frame_count=8,
        frame_width=64,
        frame_height=64,
        background="green"
    ))
    assert "8-frame" in result
    assert "64x64 pixels" in result
    assert "warrior with silver sword" in result
    assert "#00FF00" in result
    assert "same character identity" in result
    assert "IDENTITY LOCK" in result
    assert "hairstyle, hair color, body proportions" in result
    assert "Only change pose, limb position" in result


def test_prompt_rejects_invalid_frame_count():
    from pydantic import ValidationError
    with pytest.raises(ValidationError):
        SpritePromptRequest(character_description="knight", frame_count=0)


@pytest.mark.asyncio
async def test_generate_sprite_image_uses_configured_image_provider(monkeypatch):
    image_buffer = BytesIO()
    Image.new("RGBA", (16, 16), (20, 40, 60, 255)).save(image_buffer, format="PNG")
    encoded = base64.b64encode(image_buffer.getvalue()).decode("ascii")

    class FakeResponse:
        def raise_for_status(self):
            return None

        def json(self):
            return {"data": [{"b64_json": encoded}]}

    class FakeClient:
        def __init__(self, *args, **kwargs):
            pass

        async def __aenter__(self):
            return self

        async def __aexit__(self, *args):
            return None

        async def post(self, *args, **kwargs):
            return FakeResponse()

    monkeypatch.setenv("SPRITE_IMAGE_API_KEY", "test-key")
    monkeypatch.setattr("app.ai_engine.httpx.AsyncClient", FakeClient)
    result, model = await generate_sprite_image(
        SpritePromptRequest(character_description="blue-robed sword cultivator")
    )
    assert result.startswith(b"\x89PNG")
    assert model == "gpt-image-1"


@pytest.mark.asyncio
async def test_generate_sprite_image_requires_credentials(monkeypatch):
    monkeypatch.delenv("SPRITE_IMAGE_API_KEY", raising=False)
    with pytest.raises(RuntimeError, match="SPRITE_IMAGE_API_KEY"):
        await generate_sprite_image(
            SpritePromptRequest(character_description="blue-robed sword cultivator")
        )


def test_prompt_accepts_detailed_animation_instruction_over_40_chars():
    instruction = "walk down: 8 distinct sequential walking poses facing toward the camera, loopable"
    request = SpritePromptRequest(
        character_description="blue-robed sword cultivator",
        animation=instruction,
        frame_count=8,
    )
    prompt = build_sprite_prompt(request)
    assert instruction in prompt


def test_prompt_uses_custom_style_and_cell_dimensions():
    request = SpritePromptRequest(
        character_description="forest mage",
        frame_count=6,
        frame_width=48,
        frame_height=64,
        style="handheld 16-bit pixel art",
    )
    prompt = build_sprite_prompt(request)
    assert "handheld 16-bit pixel art" in prompt
    assert "48x64 pixels" in prompt
