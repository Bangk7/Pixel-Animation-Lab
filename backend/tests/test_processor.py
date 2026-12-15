from io import BytesIO
from PIL import Image
import pytest
from app.processor import compose_sprite_sheet, encode_gif, slice_sprite_sheet


def test_composes_frames_in_grid():
    frames = [Image.new("RGBA", (12, 20), (255, 0, 0, 255)) for _ in range(5)]
    sheet = compose_sprite_sheet(frames, 64, 64, columns=3)
    assert sheet.size == (192, 128)
    assert sheet.mode == "RGBA"


def test_green_background():
    sheet = compose_sprite_sheet([Image.new("RGBA", (8, 8), (255, 0, 0, 255))], 32, 32, 1, "green")
    assert sheet.getpixel((0, 0)) == (0, 255, 0, 255)


def test_rejects_empty_frames():
    with pytest.raises(ValueError): compose_sprite_sheet([])


def test_rejects_invalid_background():
    with pytest.raises(ValueError): compose_sprite_sheet([Image.new("RGBA", (2, 2))], background="blue")


def test_slices_sprite_sheet_in_row_major_order():
    sheet = Image.new("RGBA", (32, 16))
    sheet.paste((255, 0, 0, 255), (0, 0, 16, 16))
    sheet.paste((0, 0, 255, 255), (16, 0, 32, 16))
    frames = slice_sprite_sheet(sheet, columns=2, rows=1)
    assert len(frames) == 2
    assert frames[0].size == (16, 16)
    assert frames[0].getpixel((0, 0)) == (255, 0, 0, 255)
    assert frames[1].getpixel((0, 0)) == (0, 0, 255, 255)


def test_slice_rejects_non_divisible_grid():
    with pytest.raises(ValueError, match="divide evenly"):
        slice_sprite_sheet(Image.new("RGBA", (31, 16)), columns=2, rows=1)


def test_slice_rejects_invalid_grid():
    with pytest.raises(ValueError):
        slice_sprite_sheet(Image.new("RGBA", (16, 16)), columns=0, rows=1)


def test_encodes_animated_gif():
    frames = [Image.new("RGBA", (16, 16), color) for color in ("red", "blue")]
    with Image.open(BytesIO(encode_gif(frames, fps=10))) as gif:
        assert gif.format == "GIF"
        assert gif.n_frames == 2
        assert gif.info["duration"] == 100


def test_gif_rejects_invalid_fps():
    with pytest.raises(ValueError): encode_gif([Image.new("RGBA", (4, 4))], fps=0)



def test_gif_exports_custom_frame_dimensions():
    frames = [Image.new("RGBA", (16, 24), "red"), Image.new("RGBA", (32, 12), "blue")]
    with Image.open(BytesIO(encode_gif(frames, fps=12, frame_width=64, frame_height=48))) as gif:
        assert gif.size == (64, 48)
        assert gif.n_frames == 2


def test_gif_rejects_invalid_dimensions():
    with pytest.raises(ValueError, match="dimensions"):
        encode_gif([Image.new("RGBA", (4, 4))], frame_width=0, frame_height=64)



def test_gif_preserves_transparent_sprite_background():
    frame = Image.new("RGBA", (8, 8), (0, 0, 0, 0))
    frame.putpixel((3, 3), (255, 0, 0, 255))
    with Image.open(BytesIO(encode_gif([frame], frame_width=8, frame_height=8))) as gif:
        rgba = gif.convert("RGBA")
        assert rgba.getpixel((0, 0))[3] == 0
        assert rgba.getpixel((3, 3))[3] == 255
