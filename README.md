# Sprite Studio AI

Android-first AI-assisted sprite-sheet studio for 2D games.

## Phase 1 foundation
- Kotlin + Jetpack Compose Android shell.
- FastAPI backend with project CRUD, character upload and sprite-sheet composition.
- Real Pillow PNG processing; no mocked AI output.
- GitHub Actions for backend tests and Android debug APK build.

DeepSeek orchestration and image generation are extension points, not yet connected. Configure provider credentials only on a backend deployment; never commit API keys or put them in the APK.

## Repository
- `android/`: Android application.
- `backend/`: FastAPI API and image processing.
- `docs/`: architecture and setup.
- `.github/workflows/`: CI.

## Backend
```bash
cd backend
python -m venv .venv
pip install -r requirements.txt
uvicorn app.main:app --reload
```
API docs: http://127.0.0.1:8000/docs

Tests: `cd backend && pip install -r requirements.txt && pytest`

## Android
Open `android/` in Android Studio, or use JDK 17, Android SDK 35 and Gradle 8.9:
```bash
gradle -p android assembleDebug
```
APK: `android/app/build/outputs/apk/debug/app-debug.apk`. GitHub Actions uploads the APK artifact after a successful build.
