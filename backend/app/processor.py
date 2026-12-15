from io import BytesIO
from math import ceil
from typing import Iterable

from PIL import Image


def compose_sprite_sheet(
    frames: Iterable[Image.Image],
    frame_width: int = 64,
    frame_height: int = 64,
    columns: int = 4,
    background: str = "transparent",
) -> Image.Image:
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
    for index, source in enumerate(frames):
        frame = source.convert("RGBA")
        frame.thumbnail((frame_width, frame_height), Image.Resampling.NEAREST)
        x = (index % columns) * frame_width + (frame_width - frame.width) // 2
        y = (index // columns) * frame_height + (frame_height - frame.height) // 2
        sheet.alpha_composite(frame, (x, y))
    return sheet


def slice_sprite_sheet(image: Image.Image, columns: int, rows: int) -> list[Image.Image]:
    """Split a sheet into equal cells in row-major order without rescaling."""
    if not (1 <= columns <= 32 and 1 <= rows <= 32):
        raise ValueError("Rows and columns must be between 1 and 32")
    if image.width % columns or image.height % rows:
        raise ValueError("Image dimensions must divide evenly by the selected grid")
    width, height = image.width // columns, image.height // rows
    if width < 1 or height < 1:
        raise ValueError("Each sprite cell must be at least one pixel")
    rgba = image.convert("RGBA")
    return [
        rgba.crop((col * width, row * height, (col + 1) * width, (row + 1) * height))
        for row in range(rows)
        for col in range(columns)
    ]


def encode_png(image: Image.Image) -> bytes:
    output = BytesIO()
    image.save(output, format="PNG", optimize=True)
    return output.getvalue()


def encode_gif(frames: Iterable[Image.Image], fps: int = 8, loop: bool = True, frame_width: int | None = None, frame_height: int | None = None) -> bytes:
    frames = list(frames)
    if not frames:
        raise ValueError("At least one frame is required")
    if not 1 <= fps <= 30:
        raise ValueError("FPS must be between 1 and 30")

    width = frame_width if frame_width is not None else max(frame.width for frame in frames)
    height = frame_height if frame_height is not None else max(frame.height for frame in frames)
    if not (1 <= width <= 512 and 1 <= height <= 512):
        raise ValueError("GIF frame dimensions must be between 1 and 512")
    rgba_frames = []
    for source in frames:
        frame = source.convert("RGBA")
        frame.thumbnail((width, height), Image.Resampling.NEAREST)
        canvas = Image.new("RGBA", (width, height), (0, 0, 0, 0))
        canvas.alpha_composite(frame, ((width - frame.width) // 2, (height - frame.height) // 2))
        rgba_frames.append(canvas)

    contact_sheet = Image.new("RGB", (width * len(rgba_frames), height), (0, 0, 0))
    for index, frame in enumerate(rgba_frames):
        contact_sheet.paste(frame.convert("RGB"), (index * width, 0), frame.getchannel("A"))
    palette = contact_sheet.quantize(colors=255)
    paletted = []
    for frame in rgba_frames:
        indexed = frame.convert("RGB").quantize(palette=palette)
        transparent_mask = frame.getchannel("A").point(lambda alpha: 255 if alpha < 128 else 0)
        indexed.paste(255, mask=transparent_mask)
        indexed.info["transparency"] = 255
        paletted.append(indexed)

    output = BytesIO()
    paletted[0].save(
        output,
        format="GIF",
        save_all=True,
        append_images=paletted[1:],
        duration=round(1000 / fps),
        loop=0 if loop else 1,
        disposal=2,
        transparency=255,
        optimize=False,
    )
    return output.getvalue()
