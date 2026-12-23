# HomeCapture

HomeCapture is an Android room-capture and 3D reconstruction client. It stores camera images locally, sends a selected scan to a GPU-enabled COLMAP server, downloads a textured GLB, and opens that model in the 6DOF viewer.

## Android workflow

1. Create a house and room.
2. Capture at least 12 photos. For a full room, capture 40–80 photos with 60–80% overlap.
3. Open the saved scan and select **Create 3D model**.
4. Enter the HTTPS URL of your deployed reconstruction server and your account credentials.
5. HomeCapture uploads the photos, shows server-side reconstruction progress, downloads the textured GLB and collision data, and opens the model.
6. You can also import an existing GLB from the device.

The app stores the source photos locally. Photogrammetry runs on the remote COLMAP server; it does not run on the phone.

## Reconstruction server

The server uses COLMAP Structure-from-Motion and Multi-View Stereo. It estimates camera poses, builds dense geometry, creates a surface mesh, generates a texture atlas, and exports a GLB model. It also creates collision triangles for the mobile viewer.

See [backend deployment instructions](backend/DEPLOYMENT.md). The supported deployment uses a Linux x86_64 host with an NVIDIA GPU, Docker, NVIDIA Container Toolkit, a persistent data volume, and an HTTPS domain. The app does not include a hosted reconstruction service. You must deploy the backend and enter its HTTPS URL in the app.

## Build Android

Open `android/` in Android Studio, or run:

```bash
gradle -p android :app:testDebugUnitTest :app:assembleDebug
```

Use JDK 17 and Android SDK 35.

## Scan quality

Photogrammetry requires visual overlap and image detail. Move around the room in a steady loop. Capture corners and wall transitions. Avoid blur, reflective surfaces, glass, moving people, and large blank walls. A scan may fail when too few images register.

The output is an approximate photogrammetry model. It is not a certified architectural survey. The model scale is not guaranteed until calibrated against a known physical distance.
