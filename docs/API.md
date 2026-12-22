# Reconstruction API

GET /health returns readiness.
POST /v1/reconstructions accepts multipart fields scan_id and archive (ZIP), then returns job_id.
GET /v1/reconstructions/{job_id} returns status, stage, progress, message and error.
GET /v1/reconstructions/{job_id}/model returns the completed GLB.

ZIP layout: images/frame_00001.jpg, images/frame_00002.jpg, motion.json.
States: processing, complete, failed.
