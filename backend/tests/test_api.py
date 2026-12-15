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
