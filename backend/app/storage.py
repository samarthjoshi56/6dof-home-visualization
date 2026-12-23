import os, sqlite3, time
from contextlib import contextmanager
from pathlib import Path

DATA=Path(os.getenv("DATA_ROOT","./data")).resolve()
DATA.mkdir(parents=True,exist_ok=True)
DB_PATH=DATA/"homecapture.sqlite3"

@contextmanager
def connect():
    db=sqlite3.connect(DB_PATH,timeout=30,isolation_level=None)
    db.row_factory=sqlite3.Row
    db.execute("PRAGMA journal_mode=WAL")
    db.execute("PRAGMA foreign_keys=ON")
    db.execute("PRAGMA busy_timeout=30000")
    try:
        yield db
    finally:
        db.close()

def init_db():
    with connect() as db:
        db.executescript("""
        CREATE TABLE IF NOT EXISTS users(
          id TEXT PRIMARY KEY,email TEXT NOT NULL UNIQUE,password_hash TEXT NOT NULL,created_at REAL NOT NULL
        );
        CREATE TABLE IF NOT EXISTS auth_attempts(
          ip TEXT NOT NULL, attempted_at REAL NOT NULL
        );
        CREATE INDEX IF NOT EXISTS auth_attempts_ip_time ON auth_attempts(ip,attempted_at);
        CREATE TABLE IF NOT EXISTS jobs(
          id TEXT PRIMARY KEY,owner_id TEXT NOT NULL REFERENCES users(id),scan_id TEXT NOT NULL,
          root TEXT NOT NULL,status TEXT NOT NULL,stage TEXT NOT NULL,progress INTEGER NOT NULL,
          message TEXT NOT NULL,error TEXT,model_path TEXT,created_at REAL NOT NULL,updated_at REAL NOT NULL
        );
        CREATE INDEX IF NOT EXISTS jobs_owner_created ON jobs(owner_id,created_at DESC);
        CREATE INDEX IF NOT EXISTS jobs_status_created ON jobs(status,created_at);
        """)
        db.execute("UPDATE jobs SET status='queued',stage='QUEUED',message='Recovered after server restart',updated_at=? WHERE status='processing'",(time.time(),))
