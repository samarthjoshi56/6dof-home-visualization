# HomeCapture reconstruction server

The Android app sends a ZIP of the captured room photos to this API. The server runs COLMAP Structure-from-Motion and multi-view stereo, creates a textured mesh, exports GLB, and returns it to the app.

## Hardware

Use a Linux x86_64 host with an NVIDIA GPU, working NVIDIA drivers, Docker Engine, Docker Compose v2, and NVIDIA Container Toolkit. Dense COLMAP reconstruction uses CUDA. A CPU-only host is not a supported production target for this deployment. Keep a persistent disk mounted for `./data`; scans and generated models are stored there.

The official COLMAP Docker image includes CUDA support. Follow the official host setup before deployment:
- https://colmap.github.io/install.html
- https://github.com/colmap/colmap/tree/main/docker

## Deploy

1. Point a DNS A/AAAA record for your scan domain to the host.
2. Copy `backend/.env.example` to `.env` in the repository root.
3. Set `DOMAIN` and `ACME_EMAIL` to real values.
4. Generate a secret with `openssl rand -hex 32` and set it as `JWT_SECRET`. Never commit `.env`.
5. Confirm the NVIDIA container runtime works with `docker run --rm --gpus all colmap/colmap:latest nvidia-smi`.
6. Start the service with `docker compose up -d --build`.
7. Check `https://YOUR_DOMAIN/health`.
8. Enter that HTTPS URL in HomeCapture > scan > Create 3D model.

Caddy terminates HTTPS and proxies requests to the API. The API port is not published to the public network. Keep the host firewall open only for SSH and TCP 80/443. The app requires HTTPS.

## Reconstruction workflow

The app creates an archive with the captured images in `images/` and the motion log. It authenticates with the API, uploads the archive, polls job status, downloads `model.glb` and the collision triangles, then opens the GLB in Filament.

The API accepts a minimum of 12 photos. For a full room, capture 40–80 clear photos with 60–80% overlap. Move around the room in a steady loop. Capture corners and wall transitions. Avoid blur, reflective surfaces, glass, moving people, and blank walls. Keep the camera at a similar height and distance. A scan can fail if too few images register.

## Limits and security

- The server processes one reconstruction at a time per service instance.
- Each account can have up to two active jobs and ten jobs per day.
- Uploads are limited by `MAX_UPLOAD_MB`; the Android client currently limits each archive to 1 GB.
- Use a persistent disk and backups. Do not expose the SQLite database or data directory.
- Set a strong JWT secret. Use HTTPS only. Do not commit credentials or real scans.
- The output is an approximate photogrammetry model, not a certified building survey. Scale is not guaranteed unless calibrated with a known physical distance.
- The current pipeline must be validated with real room scans on the target GPU image before public production use. The CI checks the Android build and Python imports; it does not prove GPU reconstruction quality.
