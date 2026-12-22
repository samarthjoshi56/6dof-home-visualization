# 6DOF Home Visualization

Android-first house capture, 3D reconstruction, and six-degree-of-freedom exploration.

## Architecture

- Android: Kotlin, Jetpack Compose, CameraX, Room, DataStore, Android motion sensors.
- Reconstruction service: FastAPI, FFmpeg, COLMAP, OpenMVS (optional textured-mesh stage).
- Mobile viewer: Filament glTF/GLB renderer with touch-driven 6DOF camera navigation and collision bounds.
- Capture is offline-first. Reconstruction is a separate, explicitly configured service because dense reconstruction is not practical on most phones.

## Important constraints

A phone-only 6DOF viewer uses touch controls to translate the virtual camera and rotate its view. It does not require a headset or AR session. Camera poses are estimated from image sequences by COLMAP; IMU samples are retained as auxiliary capture metadata. The app does not claim metric accuracy unless a scale reference is supplied.

## Modules

- `android/`: Android application.
- `backend/`: asynchronous reconstruction API and worker pipeline.
- `docs/`: architecture, capture protocol, API contract, privacy and build instructions.

See `docs/ARCHITECTURE.md` and `docs/BUILDING.md`.