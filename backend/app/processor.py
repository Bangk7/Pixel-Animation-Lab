from io import BytesIO
from math import ceil
from typing import Iterable
from PIL import Image

def compose_sprite_sheet(frames: Iterable[Image.Image], frame_width: int = 64, frame_height: int = 64, columns: int = 4, background: str = "transparent") -> Image.Image:
    """Fit ordered frames into fixed cells without stretching or cropping."""
    frames = list(frames)
    if not frames:
        raise ValueError("At least one frame is required")
    if not (1 <= frame_width <= 512 and 1 <= frame_height <= 512):
        raise ValueError("Frame dimensions must be between 1 and 512")
    if not (1 <= columns <= 32):
        raise ValueError("Columns must be between 1 and 32")
    if background not in {"transparent", "green"}:
        raise ValueError("Background must be transparent or green")
    rows = ceil(len(frames) / columns)
    fill = (0, 255, 0, 255) if background == "green" else (0, 0, 0, 0)
    sheet = Image.new("RGBA", (columns * frame_width, rows * frame_height), fill)
    for i, source in enumerate(frames):
        frame = source.convert("RGBA")
        frame.thumbnail((frame_width, frame_height), Image.Resampling.NEAREST)
        x = (i % columns) * frame_width + (frame_width - frame.width) // 2
        y = (i // columns) * frame_height + (frame_height - frame.height) // 2
        sheet.alpha_composite(frame, (x, y))
    return sheet

def encode_png(image: Image.Image) -> bytes:
    output = BytesIO()
    image.save(output, format="PNG", optimize=True)
    return output.getvalue()
