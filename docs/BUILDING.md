# Build and deployment

## Android client

Open `android/` in Android Studio. Use JDK 17 and Android SDK 35. Build `:app:assembleDebug`. The app uses Kotlin, Jetpack Compose, CameraX, Room and Filament. It needs the Android INTERNET permission to communicate with the reconstruction API over HTTPS.

## GPU reconstruction server

Follow [backend/DEPLOYMENT.md](../backend/DEPLOYMENT.md). The supported deployment uses the official CUDA-enabled COLMAP Docker image, a Linux NVIDIA GPU host, a persistent data directory, and Caddy for HTTPS. The Android app cannot create a 3D model until a server is deployed and its HTTPS URL is configured in the scan gallery.

## End-to-end workflow

1. Capture at least 12 overlapping photos. Use 40–80 photos for a typical room.
2. Open the saved scan and select **Create 3D model**.
3. Enter the server HTTPS URL and account credentials.
4. The app creates a ZIP archive and uploads it to the API.
5. The API queues a COLMAP job and reports progress.
6. The app downloads the textured GLB and collision mesh.
7. The app opens the model in the Filament viewer.

## Validation boundary

GitHub Actions checks Android unit tests, APK assembly, Python syntax, and backend imports. These checks do not prove that COLMAP can reconstruct a particular room or that a GPU host has the required runtime. Validate the server image with real room scans before production use. The resulting geometry and scale are approximate and must not be treated as certified building measurements.
