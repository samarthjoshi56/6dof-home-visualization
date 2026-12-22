# Reconstruction API

Public:
- GET /health
- POST /auth/register
- POST /auth/login

Bearer-token protected:
- POST /v1/reconstructions: multipart scan_id and archive ZIP; returns a queued job ID.
- GET /v1/reconstructions: list the authenticated user's latest jobs.
- GET /v1/reconstructions/{job_id}: read owned job status.
- GET /v1/reconstructions/{job_id}/model: download textured GLB.
- GET /v1/reconstructions/{job_id}/collision: download triangle collision data.
- GET /v1/reconstructions/{job_id}/quality: download reconstruction quality metrics.
- POST /v1/reconstructions/{job_id}/calibrate: apply a known physical distance to two selected 3D points.

ZIP layout:
images/frame_00001.jpg
images/frame_00002.jpg
motion.json

Job states: queued, processing, complete, failed.
