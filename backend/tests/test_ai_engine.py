import base64
from io import BytesIO

import pytest
from PIL import Image

from app.ai_engine import SpritePromptRequest, build_sprite_prompt, generate_sprite_image


def _png_bytes():
    image_buffer = BytesIO()
    Image.new("RGBA", (16, 16), (20, 40, 60, 255)).save(image_buffer, format="PNG")
    return image_buffer.getvalue()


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
async def test_generate_sprite_image_uses_cloudflare_workers_ai(monkeypatch):
    encoded = base64.b64encode(_png_bytes()).decode("ascii")
    captured = {}

    class FakeResponse:
        def raise_for_status(self):
            return None

        def json(self):
            return {"success": True, "result": {"image": encoded}}

    class FakeClient:
        def __init__(self, *args, **kwargs):
            pass

        async def __aenter__(self):
            return self

        async def __aexit__(self, *args):
            return None

        async def post(self, url, **kwargs):
            captured["url"] = url
            captured.update(kwargs)
            return FakeResponse()

    monkeypatch.setenv("CLOUDFLARE_ACCOUNT_ID", "account-test")
    monkeypatch.setenv("CLOUDFLARE_API_TOKEN", "token-test")
    monkeypatch.delenv("SPRITE_IMAGE_API_KEY", raising=False)
    monkeypatch.delenv("CLOUDFLARE_IMAGE_MODEL", raising=False)
    monkeypatch.setattr("app.ai_engine.httpx.AsyncClient", FakeClient)

    result, model = await generate_sprite_image(
        SpritePromptRequest(character_description="blue-robed sword cultivator")
    )
    assert result.startswith(b"\\x89PNG")
    assert model == "@cf/black-forest-labs/flux-2-klein-4b"
    assert "/accounts/account-test/ai/run/@cf/black-forest-labs/flux-2-klein-4b" in captured["url"]
    assert "prompt" in captured["files"]
    assert captured["files"]["width"] == (None, "1024")
    assert captured["headers"]["Authorization"] == "Bearer token-test"


@pytest.mark.asyncio
async def test_cloudflare_accepts_and_resizes_reference_image(monkeypatch):
    encoded = base64.b64encode(_png_bytes()).decode("ascii")
    captured = {}

    class FakeResponse:
        def raise_for_status(self):
            return None

        def json(self):
            return {"success": True, "result": {"image": encoded}}

    class FakeClient:
        def __init__(self, *args, **kwargs):
            pass

        async def __aenter__(self):
            return self

        async def __aexit__(self, *args):
            return None

        async def post(self, url, **kwargs):
            captured.update(kwargs)
            return FakeResponse()

    monkeypatch.setenv("CLOUDFLARE_ACCOUNT_ID", "account-test")
    monkeypatch.setenv("CLOUDFLARE_API_TOKEN", "token-test")
    monkeypatch.setattr("app.ai_engine.httpx.AsyncClient", FakeClient)

    result, model = await generate_sprite_image(
        SpritePromptRequest(character_description="same character, new walking pose"),
        reference_image=_png_bytes(),
    )
    assert result.startswith(b"\\x89PNG")
    assert model == "@cf/black-forest-labs/flux-2-klein-4b"
    filename, image_bytes, content_type = captured["files"]["input_image_0"]
    assert filename == "reference.png"
    assert content_type == "image/png"
    with Image.open(BytesIO(image_bytes)) as reference:
        assert max(reference.size) <= 511


@pytest.mark.asyncio
async def test_generate_sprite_image_requires_credentials(monkeypatch):
    monkeypatch.delenv("CLOUDFLARE_ACCOUNT_ID", raising=False)
    monkeypatch.delenv("CLOUDFLARE_API_TOKEN", raising=False)
    monkeypatch.delenv("SPRITE_IMAGE_API_KEY", raising=False)
    with pytest.raises(RuntimeError, match="CLOUDFLARE_ACCOUNT_ID"):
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
