from dataclasses import replace
from datetime import datetime, timedelta

import numpy as np
import pytest
from fastapi.testclient import TestClient

from localpulse_ml import service, training, weather
from localpulse_ml.data import synthetic
from localpulse_ml.features import NAMES, REASONS, Moment, matrix
from localpulse_ml.model import DelayModel, split_by_time, train

QUIET = Moment("western", 10.0, True, 780, 2, rain_mm=0.0)


@pytest.fixture(scope="session")
def model() -> DelayModel:
    return train(synthetic(), "synthetic")


def test_every_input_has_a_reason():
    assert sorted(NAMES) == sorted(name for names in REASONS.values() for name in names)
    assert np.isnan(matrix([Moment("western", 1, True, 600, 1)])[0][NAMES.index("rain_mm")])


def test_split_never_trains_on_the_future():
    past, future = split_by_time(synthetic(days=20, trains_per_day=10))
    assert max(item.day for item in past) < min(item.day for item in future)


def test_model_beats_the_usual_delay(model):
    assert model.report.model_error < model.report.baseline_error * 0.95
    assert 0.75 <= model.report.under_upper <= 0.85


def test_forecast_reacts_the_right_way(model):
    quiet, rush, rain, reported, near_water, far_from_water = model.predict(
        [
            QUIET,
            replace(QUIET, minute=540),
            replace(QUIET, rain_mm=20.0),
            replace(QUIET, report_weight=2.0, report_minutes=25.0),
            replace(QUIET, water_level=3, water_km=1.0),
            replace(QUIET, water_level=3, water_km=45.0),
        ]
    )
    assert rush.minutes > quiet.minutes + 2
    assert rain.minutes > quiet.minutes + 2
    assert reported.minutes > quiet.minutes + 5
    assert near_water.minutes > far_from_water.minutes + 3
    assert max(near_water.reasons, key=near_water.reasons.get) == "WATER"
    assert max(reported.reasons, key=reported.reasons.get) == "REPORTS"
    assert all(item.upper >= item.minutes >= 0 for item in (quiet, rush, rain, reported))


def test_saved_model_predicts_the_same(model, tmp_path):
    model.save(tmp_path)
    loaded = DelayModel.load(tmp_path)
    assert loaded.report == model.report
    assert loaded.predict([QUIET])[0].minutes == pytest.approx(model.predict([QUIET])[0].minutes)


def test_a_model_with_other_inputs_is_not_used(model, tmp_path):
    model.save(tmp_path)
    saved = (tmp_path / "model.json").read_text()
    (tmp_path / "model.json").write_text(saved.replace("rain_mm", "old_input"))
    with pytest.raises(ValueError):
        DelayModel.load(tmp_path)
    assert training.load(tmp_path).report.source == "synthetic"


def test_the_first_model_is_up_to_date(model, tmp_path):
    """If this fails, run `python -m localpulse_ml.training` and commit the file."""
    first = training.load(tmp_path)
    assert first.report.model_error == pytest.approx(model.report.model_error, abs=0.02)
    assert first.report.train_rows == model.report.train_rows
    moments = [replace(QUIET, minute=minute, rain_mm=rain) for minute in (540, 780, 1100) for rain in (0.0, 20.0)]
    expected = [item.minutes for item in model.predict(moments)]
    assert [item.minutes for item in first.predict(moments)] == pytest.approx(expected, abs=0.3)


def test_starting_never_trains(tmp_path, monkeypatch):
    def fail(*_):
        raise AssertionError("trained at start")

    monkeypatch.setattr(training, "train", fail)
    assert training.load(tmp_path)


def test_retraining_waits_for_enough_real_data(tmp_path):
    assert training.retrain(synthetic(days=10), tmp_path) is None
    assert not (tmp_path / "model.json").exists()


def test_only_a_model_that_beats_the_usual_delay_is_used(model, tmp_path, monkeypatch):
    data = synthetic(days=40, trains_per_day=60)
    worse = DelayModel(None, replace(model.report, model_error=3.0, baseline_error=2.5))
    monkeypatch.setattr(training, "train", lambda observations, source: worse)
    assert training.retrain(data, tmp_path) is None
    assert not (tmp_path / "model.json").exists()
    monkeypatch.undo()
    assert training.retrain(data, tmp_path).report.source == "real"
    assert (tmp_path / "model.json").exists()


def test_rain_is_filed_under_the_hour_it_fell():
    rain = weather.parse({"hourly": {"time": ["2026-07-01T09:00", "2026-07-01T10:00"], "precipitation": [2.5, None]}})
    assert rain == {datetime(2026, 7, 1, 8, tzinfo=weather.MUMBAI): 2.5}


def test_retraining_is_always_in_the_future():
    now = datetime(2026, 7, 1, 3, 0, tzinfo=weather.MUMBAI)
    assert service._seconds_until_retrain(now) == timedelta(days=1).total_seconds()
    assert service._seconds_until_retrain(now - timedelta(minutes=5)) == 300


def test_api(model, tmp_path, monkeypatch):
    model.save(tmp_path)
    monkeypatch.setenv("MODEL_DIR", str(tmp_path))
    monkeypatch.setattr(weather, "hourly_rain", lambda past_days: {})
    train_body = {"line": "western", "km": 10, "towards_city": True, "minute": 540, "weekday": 2}
    with TestClient(service.app) as client:
        body = client.post("/predict", json={"trains": [train_body]}).json()
        assert body["source"] == "synthetic"
        assert body["rain_mm"] is None
        assert set(body["predictions"][0]["reasons"]) == set(REASONS)
        assert client.post("/predict", json={"trains": []}).json()["predictions"] == []
        assert client.post("/predict", json={"trains": [{**train_body, "line": "metro"}]}).status_code == 422
        assert client.get("/health").json() == {"status": "UP"}

        monkeypatch.setenv("MODEL_KEY", "right")
        assert client.post("/predict", json={"trains": []}).status_code == 401
        assert client.post("/predict", json={"trains": []}, headers={"X-Model-Key": "wrong"}).status_code == 401
        assert client.post("/predict", json={"trains": []}, headers={"X-Model-Key": "right"}).status_code == 200
