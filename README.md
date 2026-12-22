# 6DOF Home Visualization

Android house capture, photogrammetric reconstruction and 6DOF exploration.

## Capabilities
- Android camera permission and CameraX capture.
- Local house, room and scan management.
- Accelerometer, gyroscope and rotation-vector capture.
- Account registration and JWT sign-in.
- Persistent reconstruction job records and restart recovery.
- COLMAP structure-from-motion and dense multi-view stereo.
- Poisson surface reconstruction, mesh simplification and UV texture atlas generation.
- Textured GLB output and mobile collision triangle export.
- Two-point metric scale calibration.
- Filament model viewer with translation, rotation and triangle collision.

## Components
- android/: Kotlin, Jetpack Compose, CameraX, Room, OkHttp and Filament.
- backend/: FastAPI, SQLite, JWT, COLMAP, Open3D, trimesh and Pillow.
- docs/: build, deployment, capture and architecture notes.

## Build
See docs/BUILDING.md. Dense reconstruction requires a compatible CUDA-enabled COLMAP installation and a GPU-capable host.

## Accuracy and safety
The model only contains surfaces supported by captured images. Texture quality depends on image overlap, focus, exposure and lighting. Metric scale depends on two accurately selected points and a correct physical measurement. Collision quality depends on mesh completeness. Do not treat the model as a certified architectural survey.
