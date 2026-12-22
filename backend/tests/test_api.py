from fastapi.testclient import TestClient
from app.main import app

client = TestClient(app)

def test_health():
    response = client.get("/health")
    assert response.status_code == 200
    assert response.json()["status"] == "ok"

def test_unknown_job_is_404():
    response = client.get("/v1/reconstructions/not-a-real-job")
    assert response.status_code == 404
