# Build

## Android
Open android/ in Android Studio. Use JDK 17 and Android SDK 35. Gradle 8.9 is required by Android Gradle Plugin 8.7.3. Run the Gradle task :app:assembleDebug from Android Studio or with Gradle installed.

Install the app on a physical Android phone. Grant camera access when prompted. The app stores scans in private app storage.

## Reconstruction backend
The backend requires a CUDA-capable COLMAP build for dense PatchMatch stereo. It also requires Open3D and trimesh:
    cd backend
    pip install -r requirements-reconstruction.txt
    uvicorn app.main:app --host 0.0.0.0 --port 8000

Set DATA_ROOT to persistent storage. The sample Dockerfile is a dependency starting point; confirm that the installed COLMAP build has CUDA support before running dense reconstruction.

## Security and operations
The API currently keeps job status in process memory. It has no user authentication, durable queue, multi-worker coordination or account isolation. Run it only on a trusted network until those controls are added. Use TLS, authentication, per-user quotas and persistent job storage before public deployment.

## Implemented Android flow
House and room creation, CameraX photo capture, motion metadata, local scan storage, ZIP export, HTTPS upload, job polling, GLB download and phone-based Filament viewing are included. The viewer normalizes the model to a unit cube. It does not yet have mesh-based wall collision or a calibrated metric coordinate system.
