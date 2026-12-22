# Build

Open android/ in Android Studio. Use JDK 17 and Android SDK 35. Build with ./gradlew :app:assembleDebug. Install on a physical Android phone and grant camera access.

For the backend, install COLMAP and Python dependencies:
    cd backend
    pip install -r requirements-reconstruction.txt
    uvicorn app.main:app --host 0.0.0.0 --port 8000

Set DATA_ROOT to persistent storage. Add authentication, TLS, quotas and per-user authorization before exposing this API publicly.

The current Android UI supports house and room creation, local CameraX capture, and opening a local GLB in the Filament viewer. The backend API is separate; scan ZIP export, upload, job polling and GLB download must be connected to complete the automated end-to-end workflow.
