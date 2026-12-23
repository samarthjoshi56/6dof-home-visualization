import time
import uuid
from fastapi.testclient import TestClient
from app.main import app
from app.storage import connect

def register(client, email=None):
    email = email or (str(uuid.uuid4()) + "@example.com")
    response = client.post("/auth/register", json={"email":email,"password":"a-strong-password-123"})
    assert response.status_code == 201, response.text
    return email, response.json()["access_token"]

def test_health_and_auth_boundary():
    with TestClient(app) as client:
        assert client.get("/health").json()["status"] == "ok"
        assert client.get("/v1/reconstructions").status_code == 401

def test_register_login_and_duplicate():
    with TestClient(app) as client:
        email, token = register(client)
        assert token
        login = client.post("/auth/login", json={"email":email,"password":"a-strong-password-123"})
        assert login.status_code == 200
        assert login.json()["token_type"] == "bearer"
        assert client.post("/auth/login",json={"email":email,"password":"wrong-password"}).status_code == 401
        assert client.post("/auth/register",json={"email":email,"password":"a-strong-password-123"}).status_code == 409

def test_jobs_are_isolated_by_owner():
    with TestClient(app) as client:
        email_a, token_a = register(client)
        _, token_b = register(client)
        with connect() as db:
            user = db.execute("SELECT id FROM users WHERE email=?",(email_a,)).fetchone()
            job_id = str(uuid.uuid4())
            now = time.time()
            db.execute("""INSERT INTO jobs(id,owner_id,scan_id,root,status,stage,progress,message,created_at,updated_at)
                          VALUES(?,?,?,?,?,?,?,?,?,?)""",
                       (job_id,user["id"],"scan","/tmp/scan","queued","QUEUED",0,"queued",now,now))
        own = client.get("/v1/reconstructions/"+job_id,headers={"Authorization":"Bearer "+token_a})
        other = client.get("/v1/reconstructions/"+job_id,headers={"Authorization":"Bearer "+token_b})
        assert own.status_code == 200
        assert other.status_code == 404

def test_processing_jobs_are_requeued_on_restart():
    from app.storage import init_db
    job_id = str(uuid.uuid4())
    user_id = str(uuid.uuid4())
    now = time.time()
    with connect() as db:
        db.execute("INSERT INTO users(id,email,password_hash,created_at) VALUES(?,?,?,?)",
                   (user_id,job_id+"@example.com","not-used",now))
        db.execute("""INSERT INTO jobs(id,owner_id,scan_id,root,status,stage,progress,message,created_at,updated_at)
                      VALUES(?,?,?,?,?,?,?,?,?,?)""",
                   (job_id,user_id,"scan","/tmp/restart-test","processing","DENSE",60,"running",now,now))
    init_db()
    with connect() as db:
        state = db.execute("SELECT status,stage FROM jobs WHERE id=?",(job_id,)).fetchone()
    assert state["status"] == "queued"
    assert state["stage"] == "QUEUED"
