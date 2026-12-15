from PIL import Image
import pytest
from app.processor import compose_sprite_sheet

def test_composes_frames_in_grid():
    frames = [Image.new("RGBA", (12, 20), (255, 0, 0, 255)) for _ in range(5)]
    sheet = compose_sprite_sheet(frames, 64, 64, columns=3)
    assert sheet.size == (192, 128)
    assert sheet.mode == "RGBA"

def test_green_background():
    sheet = compose_sprite_sheet([Image.new("RGBA", (8, 8), (255, 0, 0, 255))], 32, 32, 1, "green")
    assert sheet.getpixel((0, 0)) == (0, 255, 0, 255)

def test_rejects_empty_frames():
    with pytest.raises(ValueError):
        compose_sprite_sheet([])

def test_rejects_invalid_background():
    with pytest.raises(ValueError):
        compose_sprite_sheet([Image.new("RGBA", (2, 2))], background="blue")
