# HomeCapture — Android

HomeCapture is an Android app for capturing rooms, organising house scans and exploring 3D models on a phone.

## Android app features

- CameraX live camera preview and high-quality still capture.
- Runtime camera permission handling.
- Room-by-room house organisation.
- Local scan storage with captured photos and motion sensor samples.
- Minimum capture count and capture progress feedback.
- GLB model import from Android document picker.
- Filament-based 3D model viewer.
- Six-axis movement controls.
- Optional collision mesh support and metric scale calibration when a compatible model package is available.
- Adaptive Android launcher icon.

## Local-first behaviour

House, room and scan records are stored in the app's local Room database. Captured photos and motion samples are stored in app-private storage. The capture and library screens do not require an account, server URL, network connection or external computer.

The app currently captures and stores source photos. It does not create a reconstructed GLB model from those photos on the phone. To use the 3D viewer, import an existing GLB file. Reconstruction from captured photos is a separate capability and is not required to use the Android capture and model-viewing features.

## Build

Open the `android/` directory in Android Studio and build the `app` debug variant. The project uses Kotlin, Jetpack Compose, CameraX, Room and Filament.

## Accuracy

Photographs and motion sensor samples are source data, not a measured 3D survey. A GLB viewer can only display the geometry included in the imported model. Do not use model dimensions as certified architectural measurements.
