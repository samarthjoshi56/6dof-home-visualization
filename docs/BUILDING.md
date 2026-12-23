# Build and deployment

## Android
Open android/ in Android Studio. Use JDK 17 and Android SDK 35. Gradle 8.9 is required by Android Gradle Plugin 8.7.3. Build :app:assembleDebug and run on a physical Android phone. Camera permission is requested at runtime.

## Backend
The backend requires a CUDA-capable COLMAP build for dense PatchMatch stereo. Install the Python packages:
    cd backend
    pip install -r requirements-reconstruction.txt
    uvicorn app.main:app --host 0.0.0.0 --port 8000

The reconstruction pipeline uses COLMAP mesh_texturer. The installed COLMAP binary must include this command and its multi-view texturing dependencies. The container recipe is a baseline; validate the COLMAP build and GPU access on the target host.

## Production configuration
Set DATA_ROOT to a persistent volume. Set ENVIRONMENT=production and JWT_SECRET to a random secret with at least 32 characters. Do not use the development fallback secret. Terminate TLS at a trusted reverse proxy. Restrict direct access to the application port. Back up the SQLite database and reconstruction files together.

The built-in SQLite worker provides durable job state and restart recovery for a single service instance. For multi-instance deployments, replace it with a shared database and distributed queue. Configure per-user quotas and operational monitoring before public launch.

## App workflow
1. Create an account or sign in.
2. Create a house and room.
3. Capture overlapping images.
4. Start reconstruction against the HTTPS API.
5. Wait for textured GLB and collision mesh downloads.
6. Open the 6DOF viewer.
7. Enter scale calibration, tap two visible points, and enter their measured real distance.

The viewer supports collision against the reconstructed mesh. Missing or incomplete geometry can still allow movement through unobserved openings. Review every model before using it for measurement or renovation.
