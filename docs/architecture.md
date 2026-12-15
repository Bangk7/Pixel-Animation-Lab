# Architecture

Phase 1 uses a Kotlin/Jetpack Compose Android shell, a FastAPI backend, SQLite project catalog, Pillow image processing and GitHub Actions CI.

Planned integrations: DeepSeek vision/reasoning adapter, image-generation provider adapter, Android Room/Retrofit/DataStore, sprite editor and animation preview.

AI provider calls are not mocked. They remain unconfigured until real provider credentials and a provider are selected.
