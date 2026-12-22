# 6DOF Home Visualization

Android-first house capture, 3D reconstruction and phone-only 6DOF exploration.

## Modules
- android/: Kotlin, Jetpack Compose, CameraX, Room, local scan capture, HTTPS upload and Filament GLB viewer.
- backend/: FastAPI reconstruction API, COLMAP structure-from-motion and dense stereo, Open3D mesh reconstruction and GLB export.
- docs/: architecture, capture instructions, API contract, build notes and privacy constraints.

## Build
See docs/BUILDING.md. Android Studio, JDK 17 and Android SDK 35 are required. Dense reconstruction requires a CUDA-capable COLMAP build and a GPU-capable server.

## Known limits
COLMAP camera poses are not metric by default. The current mesh is a coloured reconstruction, not a UV-textured architectural model. The viewer supports touch-driven translation and rotation but uses a navigation envelope rather than mesh-based collision. Backend job state is in memory and the API is not public-deployment ready. See docs/ARCHITECTURE.md.
