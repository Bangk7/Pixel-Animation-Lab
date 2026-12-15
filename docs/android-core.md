# Android Core — Phase 2

Implemented:
- Room database with a projects table and DAO.
- Project repository using coroutine Flow.
- Dashboard ViewModel and factory.
- Dashboard reads persisted projects and creates/deletes local projects.
- DataStore preferences wrapper for backend base URL.
- Retrofit API interface and configurable Retrofit client.
- Android dependencies for Room, Retrofit, DataStore, Navigation Compose and lifecycle ViewModel.

Current limitations:
- The dashboard currently persists projects locally only; remote synchronization is not yet wired.
- The Retrofit API client exists but requires a configured backend URL and network integration.
- The default backend URL is emulator-specific (10.0.2.2); physical phone testing requires the deployed backend URL.
- No API credentials are stored in the Android app.
