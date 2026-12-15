# AI Engine — Phase 4 foundation

## Implemented
- Deterministic sprite prompt builder with animation, frame count, cell dimensions, pixel style and background constraints.
- Optional OpenAI-compatible text-model adapter; DeepSeek is the default base URL/model.
- Provider credentials are read only from backend environment variables.
- Explicit 503 response when no key is configured; 502 on provider failure.
- API endpoints: POST /api/ai/sprite-prompt and POST /api/ai/refine-prompt.

## Not implemented yet
- Image generation provider adapter and generated image download.
- Vision analysis of uploaded reference images.
- Frame consistency evaluation and automatic sprite slicing.

## Backend configuration
Set SPRITE_AI_API_KEY, SPRITE_AI_BASE_URL (optional), and SPRITE_AI_MODEL (optional) on the backend host. Never put provider secrets in Android resources, source control, or the APK.

The local prompt endpoint works without any AI credentials. The refine endpoint requires a configured compatible text API. A prompt response is not an image generation result.
