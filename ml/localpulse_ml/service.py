"""HTTP API used by the main app. Set MODEL_KEY when the host cannot keep it off the internet."""

import logging
import os
import secrets
import threading
from contextlib import asynccontextmanager
from dataclasses import asdict, replace
from datetime import datetime, timedelta
from typing import Annotated, Literal

from fastapi import Depends, FastAPI, Header, HTTPException
from pydantic import BaseModel, Field

from .features import Moment
from .model import DelayModel
from .training import load_or_start, model_folder, nightly
from .weather import MUMBAI, CurrentRain

RETRAIN_HOUR = 3

log = logging.getLogger(__name__)


class Train(BaseModel):
    line: Literal["western", "central", "harbour"]
    km: Annotated[float, Field(ge=0, le=200)]
    towards_city: bool
    minute: Annotated[int, Field(ge=0, lt=1600)]
    weekday: Annotated[int, Field(ge=0, le=6)]
    report_weight: Annotated[float, Field(ge=0)] = 0
    report_minutes: Annotated[float, Field(ge=0, le=240)] | None = None
    water_level: Annotated[int, Field(ge=0, le=3)] = 0
    water_km: Annotated[float, Field(ge=0, le=200)] | None = None


class Request(BaseModel):
    trains: Annotated[list[Train], Field(max_length=50)]


class Prediction(BaseModel):
    minutes: float
    upper: float
    reasons: dict[str, float]


class Response(BaseModel):
    source: str
    """What the model learned from: "synthetic" or "real"."""
    model_error: float
    baseline_error: float
    rain_mm: float | None
    predictions: list[Prediction]


class State:
    def __init__(self, model: DelayModel) -> None:
        self.model = model
        self.rain = CurrentRain()
        self.stop = threading.Event()


def _seconds_until_retrain(now: datetime) -> float:
    due = now.replace(hour=RETRAIN_HOUR, minute=0, second=0, microsecond=0)
    if due <= now:
        due += timedelta(days=1)
    return (due - now).total_seconds()


def _retrain_every_night(state: State, database_url: str) -> None:
    while not state.stop.wait(_seconds_until_retrain(datetime.now(MUMBAI))):
        try:
            state.model = nightly(database_url) or state.model
        except Exception:
            log.exception("retraining failed, keeping the current model")


@asynccontextmanager
async def lifespan(app: FastAPI):
    state = State(load_or_start(model_folder()))
    app.state.ml = state
    state.rain.get()
    database_url = os.environ.get("TRAINING_DATABASE_URL")
    if database_url:
        threading.Thread(target=_retrain_every_night, args=(state, database_url), daemon=True).start()
    yield
    state.stop.set()


def check_key(x_model_key: Annotated[str, Header()] = "") -> None:
    key = os.environ.get("MODEL_KEY", "")
    if key and not secrets.compare_digest(x_model_key.encode(), key.encode()):
        raise HTTPException(401, "wrong or missing key")


app = FastAPI(title="LocalPulse delay model", lifespan=lifespan)


@app.get("/health")
def health() -> dict[str, str]:
    return {"status": "UP"}


@app.get("/model")
def model() -> dict:
    return asdict(app.state.ml.model.report)


@app.post("/predict", dependencies=[Depends(check_key)])
def predict(request: Request) -> Response:
    state: State = app.state.ml
    current, rain = state.model, state.rain.get()
    moments = [replace(Moment(**train.model_dump()), rain_mm=rain) for train in request.trains]
    predictions = current.predict(moments) if moments else []
    return Response(
        source=current.report.source,
        model_error=current.report.model_error,
        baseline_error=current.report.baseline_error,
        rain_mm=rain,
        predictions=[Prediction(**asdict(item)) for item in predictions],
    )
