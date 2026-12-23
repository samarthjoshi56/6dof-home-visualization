# Architecture

## Android capture
The Android app creates house and room records in Room. CameraX captures original-resolution JPG frames. Motion sensors record accelerometer, gyroscope and rotation-vector samples. Scans remain in app-private storage.

## Reconstruction
The FastAPI service accepts a ZIP archive. A persistent SQLite job table stores job ownership and state. A worker claims queued jobs using a write transaction. Jobs marked as processing are returned to the queue after a server restart.

COLMAP runs structure-from-motion, sparse registration validation, dense multi-view stereo, Poisson meshing, mesh simplification and multi-view texture projection. Its texture mapper creates a UV atlas from calibrated source images. The textured mesh is exported as GLB. A separate simplified triangle surface is exported for mobile collision checks. A quality report records image registration, sparse points, mesh size and texture dimensions.

## Metric calibration
The viewer lets the user select two points on the reconstructed surface. The user enters the measured real-world distance in metres. The backend computes the scale ratio and applies it to both the GLB and collision triangles. The calibrated model coordinate system is in metres.

## Navigation
The Filament viewer renders the GLB. The camera controller supports translation and yaw, pitch and roll. A sphere-versus-triangle collision test blocks camera movement through reconstructed surfaces. The collision mesh is decimated to a mobile-friendly triangle budget.

## Security
Accounts use scrypt password hashes and signed JWT access tokens. Each reconstruction belongs to one account. Status, model, collision, quality and calibration endpoints check ownership. The API requires HTTPS at the Android client. Set a unique JWT_SECRET in production and place the API behind a TLS reverse proxy with request limits.

## Limits
Photogrammetry cannot infer hidden surfaces. Glass, mirrors, blank walls, repeated patterns, moving objects and blur reduce quality. Scale calibration depends on accurate point selection and a correct physical measurement. Mesh collision is only as complete as the reconstructed surface. It is not a substitute for a manually authored architectural collision model.
