# Architecture

The Android app creates house and room records in Room. CameraX captures original-resolution JPG frames. The motion recorder stores accelerometer, gyroscope and rotation-vector samples in app-private storage. Scans work offline.

The reconstruction API accepts a ZIP containing images/ and optional motion.json. COLMAP estimates camera poses and dense point clouds. Open3D creates a mesh and trimesh exports GLB. Filament renders the GLB on Android.

Phone-only 6DOF is virtual-camera translation on X/Y/Z and rotation on yaw/pitch/roll. It is not a 360-degree photo viewer. The current controller uses a conservative navigation envelope. True collision requires a cleaned collision mesh and walkable-space extraction.

COLMAP does not guarantee metric scale. Add a known measurement or scale marker when dimensions matter. Blank walls, glass, mirrors, repeated patterns, moving objects and blur reduce reconstruction quality.
