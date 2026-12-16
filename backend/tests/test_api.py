from fastapi.testclient import TestClient
from io import BytesIO
from PIL import Image
from app.main import app

def test_health():
    with TestClient(app) as client:
        response = client.get("/api/health")
    assert response.status_code == 200
    assert response.json()["status"] == "ok"

def test_project_crud(tmp_path, monkeypatch):
    import app.main as main
    monkeypatch.setattr(main, "DATA_DIR", tmp_path)
    monkeypatch.setattr(main, "DB_PATH", tmp_path / "test.sqlite3")
    with TestClient(app) as client:
        created = client.post("/api/projects", json={"name": "Test project"})
        assert created.status_code == 201
        project_id = created.json()["id"]
        assert client.get(f"/api/projects/{project_id}").status_code == 200
        assert client.delete(f"/api/projects/{project_id}").status_code == 204
        assert client.get(f"/api/projects/{project_id}").status_code == 404



def test_gif_export_endpoint_accepts_custom_dimensions():
    uploads = []
    for color in ("red", "blue"):
        image = Image.new("RGBA", (16, 16), color)
        buffer = BytesIO()
        image.save(buffer, format="PNG")
        uploads.append(("files", ("frame.png", buffer.getvalue(), "image/png")))

    with TestClient(app) as client:
        response = client.post(
            "/api/animations/export-gif",
            files=uploads,
            data={"fps": "10", "loop": "true", "frame_width": "32", "frame_height": "24"},
        )

    assert response.status_code == 200
    assert response.headers["content-type"] == "image/gif"
    with Image.open(BytesIO(response.content)) as gif:
        assert gif.size == (32, 24)
        assert gif.n_frames == 2


def test_reference_generation_accepts_custom_cell_size_and_style(monkeypatch):
    monkeypatch.delenv("CLOUDFLARE_ACCOUNT_ID", raising=False)
    monkeypatch.delenv("CLOUDFLARE_API_TOKEN", raising=False)
    monkeypatch.delenv("SPRITE_IMAGE_API_KEY", raising=False)
    with TestClient(app) as client:
        response = client.post(
            "/api/ai/generate-sprite-with-reference",
            files={"image": ("reference.png", b"not-used-by-provider", "image/png")},
            data={
                "character_description": "forest mage with wooden staff",
                "animation": "idle: gentle breathing and robe movement",
                "frame_count": "6",
                "frame_width": "48",
                "frame_height": "64",
                "style": "handheld 16-bit pixel art",
                "background": "green",
            },
        )
    assert response.status_code == 503
    assert "CLOUDFLARE_ACCOUNT_ID" in response.json()["detail"]
    assert "CLOUDFLARE_API_TOKEN" in response.json()["detail"]


def test_reference_generation_passes_uploaded_image_bytes(monkeypatch):
    import app.ai_routes as routes
    captured = {}

    async def fake_generate(payload, reference_image):
        captured["reference_image"] = reference_image
        return b"fake-png", "@cf/test-model"

    monkeypatch.setattr(routes, "generate_sprite_image", fake_generate)
    with TestClient(app) as client:
        response = client.post(
            "/api/ai/generate-sprite-with-reference",
            files={"image": ("reference.webp", b"valid-for-stub", "image/webp")},
            data={"character_description": "forest mage", "animation": "idle"},
        )

    assert response.status_code == 200
    assert captured["reference_image"] == b"valid-for-stub"

def test_refine_prompt_uses_local_template_without_external_provider(monkeypatch):
    import app.ai_routes as routes

    def forbidden_remote_call(*args, **kwargs):
        raise AssertionError("refine-prompt must not call a metered text API")

    monkeypatch.setattr(routes, "ask_text_provider", forbidden_remote_call, raising=False)
    with TestClient(app) as client:
        response = client.post(
            "/api/ai/refine-prompt",
            json={"character_description": "blue-robed cultivator", "animation": "idle"},
        )

    assert response.status_code == 200
    assert response.json()["provider"] == "local-template"
    assert response.json()["generated_image"] is False
    assert "blue-robed cultivator" in response.json()["prompt"]



def test_analyze_reference_endpoint_returns_editable_image_specific_prompt(monkeypatch):
    import app.ai_routes as routes

    captured = {}

    async def fake_analyze(image_bytes):
        captured["image_bytes"] = image_bytes
        return "Prompt derived from visible clothing, colors, face and proportions."

    monkeypatch.setattr(routes, "analyze_reference_image", fake_analyze)
    with TestClient(app) as client:
        response = client.post(
            "/api/ai/analyze-reference",
            files={"image": ("reference.png", b"test-image-bytes", "image/png")},
        )

    assert response.status_code == 200
    assert captured["image_bytes"] == b"test-image-bytes"
    assert "visible clothing" in response.json()["prompt"]
    assert response.json()["provider"] == "cloudflare-workers-ai"


def test_analyze_reference_rejects_unsupported_file_type():
    with TestClient(app) as client:
        response = client.post(
            "/api/ai/analyze-reference",
            files={"image": ("reference.svg", b"<svg/>", "image/svg+xml")},
        )
    assert response.status_code == 415
