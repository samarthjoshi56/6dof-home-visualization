import os, shutil, time, uuid, zipfile
from pathlib import Path
from threading import Event, Thread
from fastapi import FastAPI, File, Form, HTTPException, UploadFile, Depends, Request
from fastapi.responses import FileResponse
from pydantic import BaseModel, EmailStr, Field
from .pipeline import reconstruct
from .storage import DATA, connect, init_db
from .security import current_user, hash_password, verify_password, issue_token

LIMIT = int(os.getenv("MAX_UPLOAD_MB", "2048")) * 1024 * 1024
PRODUCTION = os.getenv("ENVIRONMENT", "development").lower() == "production"
app = FastAPI(title="HomeCapture Reconstruction API", version="2.0.0",
              docs_url=None if PRODUCTION else "/docs",
              redoc_url=None if PRODUCTION else "/redoc",
              openapi_url=None if PRODUCTION else "/openapi.json")
stop_worker = Event()

@app.middleware("http")
async def security_headers(request: Request, call_next):
    response = await call_next(request)
    response.headers["X-Content-Type-Options"] = "nosniff"
    response.headers["X-Frame-Options"] = "DENY"
    response.headers["Referrer-Policy"] = "no-referrer"
    response.headers["Permissions-Policy"] = "camera=(), microphone=(), geolocation=()"
    if request.url.path.startswith(("/auth", "/v1")):
        response.headers["Cache-Control"] = "no-store"
    return response

class Credentials(BaseModel):
    email: EmailStr
    password: str = Field(min_length=10, max_length=256)

class ScaleCalibration(BaseModel):
    point_a: list[float] = Field(min_length=3, max_length=3)
    point_b: list[float] = Field(min_length=3, max_length=3)
    known_distance_m: float = Field(gt=0.05, le=100)

def owned_job(job_id: str, user_id: str):
    with connect() as db:
        row = db.execute("SELECT * FROM jobs WHERE id=? AND owner_id=?", (job_id, user_id)).fetchone()
    if row is None: raise HTTPException(404, "Reconstruction not found")
    return dict(row)

def set_progress(job_id, stage, progress, message):
    with connect() as db:
        db.execute("UPDATE jobs SET stage=?, progress=?, message=?, updated_at=? WHERE id=?",
                   (stage, progress, message, time.time(), job_id))

def run_job(job_id):
    with connect() as db:
        row = db.execute("SELECT * FROM jobs WHERE id=?", (job_id,)).fetchone()
    if row is None: return
    root = Path(row["root"])
    try:
        archive = root / "upload.zip"
        with zipfile.ZipFile(archive) as z:
            base = (root / "input").resolve()
            members = z.infolist()
            if len(members) > 50000: raise ValueError("Archive contains too many files")
            if sum(item.file_size for item in members) > 20 * 1024**3: raise ValueError("Archive expands beyond 20 GB")
            for item in members:
                target = (base / item.filename).resolve()
                if base not in target.parents and target != base: raise ValueError("Unsafe ZIP entry")
            z.extractall(base)
        images = base / "images"
        images.mkdir(parents=True, exist_ok=True)
        for item in list(base.rglob("*")):
            if item.is_file() and item.suffix.lower() in {".jpg",".jpeg",".png"} and item.parent != images:
                shutil.copy2(item, images / item.name)
        model = reconstruct(root, lambda s,p,m: set_progress(job_id,s,p,m))
        with connect() as db:
            db.execute("UPDATE jobs SET status='complete', stage='COMPLETE', progress=100, message='Reconstruction complete', model_path=?, updated_at=? WHERE id=?",
                       (str(model), time.time(), job_id))
    except Exception as exc:
        with connect() as db:
            db.execute("UPDATE jobs SET status='failed', stage='FAILED', error=?, message='Reconstruction failed', updated_at=? WHERE id=?",
                       (str(exc)[:4000], time.time(), job_id))

def worker_loop():
    while not stop_worker.is_set():
        claimed = None
        with connect() as db:
            db.execute("BEGIN IMMEDIATE")
            row = db.execute("SELECT id FROM jobs WHERE status='queued' ORDER BY created_at LIMIT 1").fetchone()
            if row:
                claimed = row["id"]
                db.execute("UPDATE jobs SET status='processing', stage='STARTING', message='Worker started', updated_at=? WHERE id=? AND status='queued'", (time.time(), claimed))
            db.commit()
        if claimed: run_job(claimed)
        else: stop_worker.wait(2)

@app.on_event("startup")
def startup():
    init_db()
    Thread(target=worker_loop, daemon=True, name="reconstruction-worker").start()

@app.on_event("shutdown")
def shutdown():
    stop_worker.set()

@app.get("/health")
def health():
    return {"status":"ok","service":"homecapture-api"}

@app.post("/auth/register", status_code=201)
def register(body: Credentials, request: Request):
    ip = request.client.host if request.client else "unknown"
    now = time.time()
    with connect() as db:
        db.execute("DELETE FROM auth_attempts WHERE attempted_at < ?", (now-900,))
        attempts = db.execute("SELECT COUNT(*) AS n FROM auth_attempts WHERE ip=? AND attempted_at>=?", (ip,now-900)).fetchone()["n"]
        if attempts >= 10:
            raise HTTPException(429,"Too many authentication attempts. Try again in 15 minutes.")
        db.execute("INSERT INTO auth_attempts(ip,attempted_at) VALUES(?,?)",(ip,now))
    user_id = str(uuid.uuid4())
    try:
        with connect() as db:
            db.execute("INSERT INTO users(id,email,password_hash,created_at) VALUES(?,?,?,?)",
                       (user_id, body.email.lower(), hash_password(body.password), now))
    except Exception:
        raise HTTPException(409, "An account with this email already exists")
    return {"access_token":issue_token(user_id),"token_type":"bearer","expires_in":86400}

@app.post("/auth/login")
def login(body: Credentials, request: Request):
    ip = request.client.host if request.client else "unknown"
    now = time.time()
    with connect() as db:
        db.execute("DELETE FROM auth_attempts WHERE attempted_at < ?", (now-900,))
        attempts = db.execute("SELECT COUNT(*) AS n FROM auth_attempts WHERE ip=? AND attempted_at>=?", (ip,now-900)).fetchone()["n"]
        if attempts >= 10:
            raise HTTPException(429,"Too many login attempts. Try again in 15 minutes.")
        db.execute("INSERT INTO auth_attempts(ip,attempted_at) VALUES(?,?)",(ip,now))
        user = db.execute("SELECT id,password_hash FROM users WHERE email=?", (body.email.lower(),)).fetchone()
    if user is None or not verify_password(body.password,user["password_hash"]):
        raise HTTPException(401,"Invalid email or password")
    return {"access_token":issue_token(user["id"]),"token_type":"bearer","expires_in":86400}

@app.post("/v1/reconstructions", status_code=202)
async def create(scan_id: str = Form(...), archive: UploadFile = File(...), user_id: str = Depends(current_user)):
    if not scan_id or len(scan_id)>128: raise HTTPException(400,"Invalid scan_id")
    now=time.time()
    with connect() as db:
        active=db.execute("SELECT COUNT(*) AS n FROM jobs WHERE owner_id=? AND status IN ('queued','processing')",(user_id,)).fetchone()["n"]
        daily=db.execute("SELECT COUNT(*) AS n FROM jobs WHERE owner_id=? AND created_at>=?",(user_id,now-86400)).fetchone()["n"]
    if active>=2: raise HTTPException(429,"You already have two active reconstructions.")
    if daily>=10: raise HTTPException(429,"Daily reconstruction limit reached.")
    job_id=str(uuid.uuid4()); root=DATA/job_id; root.mkdir(parents=True)
    path=root/"upload.zip"; size=0
    try:
        with path.open("wb") as out:
            while chunk := await archive.read(1024*1024):
                size += len(chunk)
                if size>LIMIT: raise HTTPException(413,"Upload exceeds server size limit")
                out.write(chunk)
        with zipfile.ZipFile(path) as z:
            if z.testzip() is not None: raise HTTPException(400,"Invalid ZIP archive")
    except Exception:
        shutil.rmtree(root,ignore_errors=True); raise
    with connect() as db:
        db.execute("INSERT INTO jobs(id,owner_id,scan_id,root,status,stage,progress,message,created_at,updated_at) VALUES(?,?,?,?,?,?,?,?,?,?)",
                   (job_id,user_id,scan_id,str(root),"queued","QUEUED",0,"Waiting for reconstruction worker",now,now))
    return {"job_id":job_id,"status":"queued"}

@app.get("/v1/reconstructions")
def list_jobs(user_id: str = Depends(current_user)):
    with connect() as db:
        rows=db.execute("SELECT id,scan_id,status,stage,progress,message,error,created_at,updated_at FROM jobs WHERE owner_id=? ORDER BY created_at DESC LIMIT 100",(user_id,)).fetchall()
    return {"items":[dict(row) for row in rows]}

@app.get("/v1/reconstructions/{job_id}")
def status(job_id: str,user_id: str=Depends(current_user)):
    row=owned_job(job_id,user_id)
    return {k:row[k] for k in ("id","scan_id","status","stage","progress","message","error","created_at","updated_at")}

@app.get("/v1/reconstructions/{job_id}/model")
def model(job_id: str,user_id: str=Depends(current_user)):
    row=owned_job(job_id,user_id)
    if row["status"]!="complete": raise HTTPException(409,"Model is not ready")
    file=Path(row["model_path"])
    if not file.is_file(): raise HTTPException(404,"Model file is missing")
    return FileResponse(file,media_type="model/gltf-binary",filename="model.glb")

@app.get("/v1/reconstructions/{job_id}/quality")
def quality(job_id: str,user_id: str=Depends(current_user)):
    row=owned_job(job_id,user_id)
    report=Path(row["root"])/"quality_report.json"
    if row["status"]!="complete" or not report.is_file():
        raise HTTPException(404,"Quality report is not ready")
    import json
    return json.loads(report.read_text())

@app.get("/v1/reconstructions/{job_id}/collision")
def collision(job_id: str,user_id: str=Depends(current_user)):
    row=owned_job(job_id,user_id)
    file=Path(row["root"])/"collision.bin"
    if row["status"]!="complete" or not file.is_file(): raise HTTPException(404,"Collision geometry is not ready")
    return FileResponse(file,media_type="application/octet-stream",filename="collision.bin")

@app.post("/v1/reconstructions/{job_id}/calibrate")
def calibrate(job_id: str,body: ScaleCalibration,user_id: str=Depends(current_user)):
    row=owned_job(job_id,user_id)
    if row["status"]!="complete": raise HTTPException(409,"Reconstruction is not complete")
    import numpy as np, trimesh, json
    a=np.asarray(body.point_a,dtype=float); b=np.asarray(body.point_b,dtype=float)
    measured=float(np.linalg.norm(a-b))
    if not np.isfinite(measured) or measured<1e-6: raise HTTPException(422,"Calibration points must be different")
    factor=body.known_distance_m/measured
    if not np.isfinite(factor) or factor<1e-3 or factor>1e3:
        raise HTTPException(422,"Calibration scale is outside the supported range")
    root=Path(row["root"]); model_path=Path(row["model_path"])
    collision_path=root/"collision.bin"
    if not collision_path.is_file(): raise HTTPException(409,"Collision geometry is missing")
    collision=np.fromfile(collision_path,dtype="<f4")
    if collision.size%9 or collision.size==0: raise HTTPException(500,"Collision geometry is corrupt")
    vertices=collision.reshape((-1,3))
    lower=vertices.min(axis=0)-1e-3; upper=vertices.max(axis=0)+1e-3
    if np.any(a<lower) or np.any(a>upper) or np.any(b<lower) or np.any(b>upper):
        raise HTTPException(422,"Calibration points must lie on the reconstructed model")
    scene=trimesh.load(model_path,force="scene")
    scale_transform=np.eye(4)
    scale_transform[:3,:3]*=factor
    scene.apply_transform(scale_transform)
    scene.export(model_path,file_type="glb")
    # Keep collision triangles in exactly the same metric coordinate frame as the GLB.
    collision*=factor
    collision.tofile(collision_path)
    meta_path=root/"calibration.json"
    previous={}
    if meta_path.is_file():
        previous=json.loads(meta_path.read_text())
    cumulative=float(previous.get("cumulative_scale_factor",1.0))*factor
    meta={"known_distance_m":body.known_distance_m,"measured_distance_units":measured,
          "applied_scale_factor":factor,"cumulative_scale_factor":cumulative,
          "calibrated":True,"coordinate_system":"meters"}
    meta_path.write_text(json.dumps(meta,indent=2))
    return meta
