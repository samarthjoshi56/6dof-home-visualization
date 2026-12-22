import os
import shutil
import uuid
import zipfile
from datetime import datetime, timezone
from pathlib import Path
from threading import Lock, Thread
from fastapi import FastAPI, File, Form, HTTPException, UploadFile
from fastapi.responses import FileResponse
from .pipeline import reconstruct

DATA = Path(os.getenv("DATA_ROOT", "./data")).resolve()
LIMIT = int(os.getenv("MAX_UPLOAD_MB", "2048")) * 1024 * 1024
DATA.mkdir(parents=True, exist_ok=True)
app = FastAPI(title="HomeCapture Reconstruction API", version="1.0.0")
jobs = {}
guard = Lock()

def progress(job, stage, value, message):
    with guard:
        jobs[job].update(stage=stage, progress=value, message=message,
                         updated_at=datetime.now(timezone.utc).isoformat())

def process(job):
    root = DATA / job
    try:
        archive = root / "upload.zip"
        with zipfile.ZipFile(archive) as z:
            base = (root / "input").resolve()
            members = z.infolist()
            if len(members) > 50000:
                raise ValueError("Archive contains too many files")
            expanded = sum(item.file_size for item in members)
            if expanded > 20 * 1024 * 1024 * 1024:
                raise ValueError("Archive expands beyond the 20 GB processing limit")
            for item in members:
                target = (base / item.filename).resolve()
                if base not in target.parents and target != base:
                    raise ValueError("Unsafe ZIP entry")
            z.extractall(base)
        images = base / "images"
        images.mkdir(parents=True, exist_ok=True)
        for item in base.rglob("*"):
            if item.is_file() and item.suffix.lower() in {".jpg", ".jpeg", ".png"} and item.parent != images:
                shutil.copy2(item, images / item.name)
        model = reconstruct(root, lambda s, p, m: progress(job, s, p, m))
        with guard:
            jobs[job].update(status="complete", model_url="/v1/reconstructions/" + job + "/model",
                             model_path=str(model))
    except Exception as exc:
        with guard:
            jobs[job].update(status="failed", stage="FAILED", error=str(exc), message="Reconstruction failed")

@app.get("/health")
def health():
    return {"status": "ok"}

@app.post("/v1/reconstructions", status_code=202)
async def create(scan_id: str = Form(...), archive: UploadFile = File(...)):
    job = str(uuid.uuid4())
    root = DATA / job
    root.mkdir(parents=True)
    path, size = root / "upload.zip", 0
    with path.open("wb") as out:
        while chunk := await archive.read(1024 * 1024):
            size += len(chunk)
            if size > LIMIT:
                shutil.rmtree(root, ignore_errors=True)
                raise HTTPException(413, "Upload exceeds server size limit")
            out.write(chunk)
    with guard:
        jobs[job] = {"job_id": job, "scan_id": scan_id, "status": "processing", "stage": "QUEUED",
                     "progress": 0, "message": "Queued",
                     "created_at": datetime.now(timezone.utc).isoformat()}
    Thread(target=process, args=(job,), daemon=True).start()
    return {"job_id": job, "status": "processing"}

@app.get("/v1/reconstructions/{job}")
def status(job: str):
    with guard:
        value = jobs.get(job)
    if not value:
        raise HTTPException(404, "Job not found")
    return {k: v for k, v in value.items() if k != "model_path"}

@app.get("/v1/reconstructions/{job}/model")
def model(job: str):
    with guard:
        value = jobs.get(job)
    if not value or value.get("status") != "complete":
        raise HTTPException(409, "Model is not ready")
    file = Path(value["model_path"])
    if not file.is_file():
        raise HTTPException(404, "Model file is missing")
    return FileResponse(file, media_type="model/gltf-binary", filename="model.glb")
