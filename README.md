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

Image generation is separate from DeepSeek text refinement. Configure these variables on the backend deployment (never in the APK or source control):
- \`SPRITE_IMAGE_API_KEY\`: image provider API key.
- \`SPRITE_IMAGE_BASE_URL\`: optional API base URL; defaults to \`https://api.openai.com/v1\`.
- \`SPRITE_IMAGE_MODEL\`: optional image model; defaults to \`gpt-image-1\`.

Text refinement uses \`SPRITE_AI_API_KEY\`, \`SPRITE_AI_BASE_URL\`, and \`SPRITE_AI_MODEL\`.

The first image-generation milestone produces a single PNG draft from text. Reference-image conditioning, automatic frame extraction, exact per-cell pixel snapping, and Android UI integration are follow-up milestones; generated output is not yet guaranteed to be a production-ready sprite sheet.

## Repository
- \`android/\`: Android application.
- \`backend/\`: FastAPI API and image processing.
- \`.github/workflows/\`: CI.

## Backend
\`\`\`bash
cd backend
python -m venv .venv
pip install -r requirements.txt
uvicorn app.main:app --reload
\`\`\`
API docs: http://127.0.0.1:8000/docs

Tests: \`cd backend && pip install -r requirements.txt && pytest\`

## Android
Open \`android/\` in Android Studio, or use JDK 17, Android SDK 35 and Gradle 8.9:
\`\`\`bash
gradle -p android assembleDebug
\`\`\`
APK: \`android/app/build/outputs/apk/debug/app-debug.apk\`. GitHub Actions uploads the APK artifact after a successful build.
