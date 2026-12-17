from contextlib import asynccontextmanager

from fastapi import Depends, FastAPI, HTTPException
from sqlalchemy import text
from sqlalchemy.orm import Session

from .db import Base, engine, get_db
from .routers import companies, contacts


@asynccontextmanager
async def lifespan(app: FastAPI):
    # Simple for a toy: create tables at startup. In production use Alembic migrations.
    Base.metadata.create_all(bind=engine)
    yield


app = FastAPI(title="contacts-api", version="0.1.0", lifespan=lifespan)
app.include_router(companies.router)
app.include_router(contacts.router)


@app.get("/health", tags=["ops"])
def health():
    """Liveness: the process is up. Does NOT touch the database."""
    return {"status": "ok"}


@app.get("/ready", tags=["ops"])
def ready(db: Session = Depends(get_db)):
    """Readiness: can we serve traffic (is the DB reachable)?"""
    try:
        db.execute(text("SELECT 1"))
    except Exception:
        raise HTTPException(503, "database unavailable")
    return {"status": "ready"}
