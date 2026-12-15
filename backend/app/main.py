import os
import sqlite3
import uuid
import zipfile
from pathlib import Path
from io import BytesIO
from fastapi import FastAPI, File, Form, HTTPException, UploadFile
from fastapi.responses import Response
from pydantic import BaseModel, Field
from PIL import Image, UnidentifiedImageError
from .processor import compose_sprite_sheet, encode_png, encode_gif, slice_sprite_sheet
from .ai_routes import router as ai_router

DATA_DIR = Path(os.getenv("SPRITE_STUDIO_DATA", "./data")).resolve()
UPLOAD_DIR = DATA_DIR / "uploads"
DB_PATH = DATA_DIR / "projects.sqlite3"
MAX_UPLOAD_BYTES = 10 * 1024 * 1024
ALLOWED_TYPES = {"image/png", "image/jpeg", "image/webp"}
app = FastAPI(title="Sprite Studio AI API", version="1.5.0")
app.include_router(ai_router)

def db_connection():
    DATA_DIR.mkdir(parents=True, exist_ok=True)
    db = sqlite3.connect(DB_PATH)
    db.row_factory = sqlite3.Row
    return db

@app.on_event("startup")
def initialize_database():
    with db_connection() as db:
        db.execute("CREATE TABLE IF NOT EXISTS projects (id TEXT PRIMARY KEY, name TEXT NOT NULL, created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP)")

class ProjectCreate(BaseModel):
    name: str = Field(min_length=1, max_length=80)

@app.get("/api/health")
def health():
    return {"status": "ok", "service": "sprite-studio-api", "version": "1.5.0"}

@app.get("/api/projects")
def list_projects():
    with db_connection() as db:
        rows = db.execute("SELECT id, name, created_at FROM projects ORDER BY created_at DESC").fetchall()
    return [dict(row) for row in rows]

@app.post("/api/projects", status_code=201)
def create_project(payload: ProjectCreate):
    project_id = str(uuid.uuid4())
    with db_connection() as db:
        db.execute("INSERT INTO projects (id, name) VALUES (?, ?)", (project_id, payload.name.strip()))
        row = db.execute("SELECT id, name, created_at FROM projects WHERE id = ?", (project_id,)).fetchone()
    return dict(row)

@app.get("/api/projects/{project_id}")
def get_project(project_id: str):
    with db_connection() as db:
        row = db.execute("SELECT id, name, created_at FROM projects WHERE id = ?", (project_id,)).fetchone()
    if row is None: raise HTTPException(404, "Project not found")
    return dict(row)

@app.delete("/api/projects/{project_id}", status_code=204)
def delete_project(project_id: str):
    with db_connection() as db:
        cursor = db.execute("DELETE FROM projects WHERE id = ?", (project_id,))
    if cursor.rowcount == 0: raise HTTPException(404, "Project not found")
    return Response(status_code=204)

@app.post("/api/characters/upload", status_code=201)
async def upload_character(file: UploadFile = File(...)):
    if file.content_type not in ALLOWED_TYPES: raise HTTPException(415, "Only PNG, JPEG and WEBP are supported")
    content = await file.read(MAX_UPLOAD_BYTES + 1)
    if len(content) > MAX_UPLOAD_BYTES: raise HTTPException(413, "Image exceeds 10 MB limit")
    try:
        with Image.open(BytesIO(content)) as image: image.verify()
    except (UnidentifiedImageError, OSError): raise HTTPException(400, "Uploaded file is not a valid image")
    UPLOAD_DIR.mkdir(parents=True, exist_ok=True)
    suffix = {"image/png": ".png", "image/jpeg": ".jpg", "image/webp": ".webp"}[file.content_type]
    file_id = f"{uuid.uuid4()}{suffix}"
    (UPLOAD_DIR / file_id).write_bytes(content)
    return {"id": file_id, "filename": file.filename, "content_type": file.content_type, "size": len(content)}

async def read_animation_frames(files: list[UploadFile]) -> list[Image.Image]:
    if not files: raise HTTPException(400, "Upload at least one frame")
    if len(files) > 120: raise HTTPException(413, "A maximum of 120 frames is supported")
    frames = []
    try:
        for upload in files:
            if upload.content_type not in ALLOWED_TYPES: raise HTTPException(415, "Only PNG, JPEG and WEBP frames are supported")
            raw = await upload.read(MAX_UPLOAD_BYTES + 1)
            if len(raw) > MAX_UPLOAD_BYTES: raise HTTPException(413, "Each frame must be 10 MB or smaller")
            with Image.open(BytesIO(raw)) as image:
                image.load()
                frames.append(image.copy())
    except HTTPException: raise
    except (UnidentifiedImageError, OSError) as exc: raise HTTPException(400, "One or more uploaded frames are invalid images") from exc
    return frames

@app.post("/api/spritesheets/compose")
async def create_sprite_sheet(files: list[UploadFile] = File(...), frame_width: int = Form(64, ge=1, le=512), frame_height: int = Form(64, ge=1, le=512), columns: int = Form(4, ge=1, le=32), background: str = Form("transparent")):
    frames = await read_animation_frames(files)
    try:
        result = compose_sprite_sheet(frames, frame_width, frame_height, columns, background)
        return Response(encode_png(result), media_type="image/png", headers={"Content-Disposition": 'attachment; filename="sprite-sheet.png"'})
    except ValueError as exc: raise HTTPException(400, str(exc)) from exc

@app.post("/api/spritesheets/slice")
async def slice_uploaded_sprite_sheet(file: UploadFile = File(...), columns: int = Form(..., ge=1, le=32), rows: int = Form(..., ge=1, le=32)):
    if file.content_type not in ALLOWED_TYPES:
        raise HTTPException(415, "Only PNG, JPEG and WEBP sprite sheets are supported")
    raw = await file.read(MAX_UPLOAD_BYTES + 1)
    if len(raw) > MAX_UPLOAD_BYTES:
        raise HTTPException(413, "Sprite sheet exceeds 10 MB limit")
    try:
        with Image.open(BytesIO(raw)) as source:
            source.load()
            frames = slice_sprite_sheet(source, columns, rows)
    except ValueError as exc:
        raise HTTPException(400, str(exc)) from exc
    except (UnidentifiedImageError, OSError) as exc:
        raise HTTPException(400, "Uploaded sprite sheet is not a valid image") from exc

    archive = BytesIO()
    with zipfile.ZipFile(archive, "w", compression=zipfile.ZIP_DEFLATED) as bundle:
        for index, frame in enumerate(frames):
            bundle.writestr(f"frame_{index:03d}.png", encode_png(frame))
    return Response(archive.getvalue(), media_type="application/zip", headers={"Content-Disposition": 'attachment; filename="sprite-frames.zip"'})

@app.post("/api/animations/export-gif")
async def export_animation_gif(files: list[UploadFile] = File(...), fps: int = Form(8, ge=1, le=30), loop: bool = Form(True), frame_width: int = Form(64, ge=1, le=512), frame_height: int = Form(64, ge=1, le=512)):
    frames = await read_animation_frames(files)
    try:
        encoded = encode_gif(frames, fps=fps, loop=loop, frame_width=frame_width, frame_height=frame_height)
        return Response(encoded, media_type="image/gif", headers={"Content-Disposition": 'attachment; filename="animation.gif"'})
    except ValueError as exc: raise HTTPException(400, str(exc)) from exc
