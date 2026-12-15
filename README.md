# Sprite Studio AI

Android-first AI-assisted sprite-sheet studio for 2D games.

## Current foundation
- Kotlin + Jetpack Compose Android shell.
- FastAPI backend with project CRUD, character upload and sprite-sheet composition.
- Pillow PNG/GIF processing.
- GitHub Actions for backend tests and Android debug APK build.

## AI capabilities
- \`POST /api/ai/sprite-prompt\`: build a structured sprite-sheet prompt locally.
- \`POST /api/ai/refine-prompt\`: optionally refine the prompt with an OpenAI-compatible text model.
- \`POST /api/ai/generate-sprite\`: generate an actual PNG draft through an OpenAI Images-compatible provider.
- \`POST /api/ai/generate-sprite-with-reference\`: generate a draft conditioned on an uploaded character reference image.
- Android AI Studio includes directional/action presets (walk up/down/left/right, run, attack, hurt, meditate, idle), editable motion instructions, reference-image selection, grid slicing, and handoff to Sprite Editor.

Image generation is separate from DeepSeek text refinement. Configure these variables on the backend deployment (never in the APK or source control):
- \`SPRITE_IMAGE_API_KEY\`: image provider API key.
- \`SPRITE_IMAGE_BASE_URL\`: optional API base URL; defaults to \`https://api.openai.com/v1\`.
- \`SPRITE_IMAGE_MODEL\`: optional image model; defaults to \`gpt-image-1\`.

Text refinement uses \`SPRITE_AI_API_KEY\`, \`SPRITE_AI_BASE_URL\`, and \`SPRITE_AI_MODEL\`.

Image generation currently returns a single PNG draft. Reference conditioning sends the selected image to the configured image provider; it can guide appearance but cannot guarantee exact identity or outfit consistency. The Android app can slice the returned PNG into equal grid cells and import them into Sprite Editor. Slicing does not infer animation poses or repair an incorrectly arranged sheet, so inspect the draft and grid before importing.

## Repository
- \`android/\`: Android application.
- \`backend/\`: FastAPI API and image processing.
- \`.github/workflows/\`: CI.

## Backend
\`\`\`bash
cd backend
python -m venv .venv
pip install -r requirements.txt
uvicorn app.main:app --host 0.0.0.0 --port 8000 --reload
\`\`\`
API docs: http://127.0.0.1:8000/docs

For a physical Android phone on the same Wi-Fi network, set the app's Backend URL to `http://<COMPUTER-LAN-IP>:8000/` (for example `http://192.168.1.10:8000/`). Find the computer's LAN IPv4 address in its network settings. Keep the phone and computer on the same network and allow inbound TCP port 8000 in the computer firewall. `10.0.2.2` is only for the Android Emulator, not a physical phone.

Tests: \`cd backend && pip install -r requirements.txt && pytest\`

## Android
Open \`android/\` in Android Studio, or use JDK 17, Android SDK 35 and Gradle 8.9:
\`\`\`bash
gradle -p android assembleDebug
\`\`\`
APK: \`android/app/build/outputs/apk/debug/app-debug.apk\`. GitHub Actions uploads the APK artifact after a successful build.
