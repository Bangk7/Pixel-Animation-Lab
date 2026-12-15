from app.ai_engine import SpritePromptRequest, build_sprite_prompt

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

def test_prompt_rejects_invalid_frame_count():
    import pytest
    from pydantic import ValidationError
    with pytest.raises(ValidationError):
        SpritePromptRequest(character_description="knight", frame_count=0)
