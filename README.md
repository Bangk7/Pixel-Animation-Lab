# Sprite Studio AI

Android-first AI-assisted sprite-sheet studio for 2D games.

## Current foundation
- Kotlin + Jetpack Compose Android app.
- FastAPI backend with project CRUD, character upload and sprite-sheet composition.
- Pillow PNG/GIF processing and sprite-sheet slicing.
- GitHub Actions checks backend tests and builds the Android debug APK.
- Render hosts the backend API.

## AI capabilities
- `POST /api/ai/sprite-prompt`: build a structured sprite-sheet prompt locally; no AI API key required.
- `POST /api/ai/refine-prompt`: optionally refine the prompt with a separately configured OpenAI-compatible text model.
- `POST /api/ai/generate-sprite`: generate a PNG using Cloudflare Workers AI FLUX.2 klein 4B.
- `POST /api/ai/generate-sprite-with-reference`: generate a PNG using an uploaded character reference image and Cloudflare Workers AI.
- Android AI Studio includes animation presets, editable motion instructions, reference-image selection, grid slicing, and handoff to Sprite Editor.

### Image generation provider (Cloudflare Workers AI)
Cloudflare Workers AI is the only configured image provider. There is no paid image-provider fallback.

Set these variables in the backend hosting environment (Render); never put credentials in the Android app or source control:
- `CLOUDFLARE_ACCOUNT_ID`: Cloudflare account ID.
- `CLOUDFLARE_API_TOKEN`: API token with the Workers AI permissions required to run models.
- `CLOUDFLARE_IMAGE_MODEL`: optional; defaults to `@cf/black-forest-labs/flux-2-klein-4b`.

The model accepts multipart form data and up to four reference images. Each reference image must be smaller than 512x512 pixels; the backend resizes the uploaded reference before sending it. The generated PNG is a draft: inspect it and slice/clean it before using it in a game.

Workers AI usage is subject to Cloudflare's current plan limits and model pricing. Free-plan quotas are limited, not unlimited; when the free quota is exhausted, generation may fail until quota resets. No paid image-provider fallback is used.

### Optional text prompt refinement
Text refinement is separate from image generation and is not required to generate images. It uses:
- `SPRITE_AI_API_KEY`
- `SPRITE_AI_BASE_URL` (defaults to `https://api.deepseek.com`)
- `SPRITE_AI_MODEL` (defaults to `deepseek-chat`)

The cost and free-tier availability of text refinement depend on the configured provider account. Leave these variables unset to use the local prompt builder and avoid text-provider API calls.

## Backend
Render service:
- URL: https://sprite-studio-backend-nixi.onrender.com
- Health check: https://sprite-studio-backend-nixi.onrender.com/api/health
- API docs: https://sprite-studio-backend-nixi.onrender.com/docs

Local development:
```bash
cd backend
python -m venv .venv
pip install -r requirements.txt
uvicorn app.main:app --host 0.0.0.0 --port 8000 --reload
```

Tests:
```bash
cd backend
pip install -r requirements.txt
pytest
```

## Android
The project is under `android/`. CI builds the debug APK with:
```bash
gradle -p android assembleDebug
```
GitHub Actions uploads the APK as a workflow artifact after a successful build.

## Notes
- The app can slice a generated PNG into equal grid cells, but slicing does not infer missing animation poses or repair a badly arranged sheet.
- Render's free service may sleep when idle, and its local filesystem is ephemeral. Do not treat local SQLite/uploads on the free service as durable long-term storage.
- Keep all provider credentials in Render environment variables, not in GitHub commits, screenshots, or chat messages.
