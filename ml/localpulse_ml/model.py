"""Training, honest evaluation and prediction."""

import json
from collections import defaultdict
from collections.abc import Sequence
from dataclasses import dataclass
from pathlib import Path

import numpy as np
import xgboost as xgb

from .data import Observation
from .features import NAMES, REASONS, Moment, matrix

ROUNDS = 220
PARAMS = {
    # Two quantiles from one model: the middle estimate, and a value that 8 of 10 trains stay under.
    "objective": "reg:quantileerror",
    "quantile_alpha": [0.5, 0.8],
    "tree_method": "hist",
    "max_depth": 5,
    "learning_rate": 0.06,
    "min_child_weight": 20,
    "subsample": 0.8,
    "seed": 7,
}


@dataclass(frozen=True)
class Report:
    """How the model did on the last days, which it never saw in training. Errors are in minutes."""

    source: str
    train_rows: int
    test_rows: int
    test_from: str
    model_error: float
    baseline_error: float
    under_upper: float
    """Share of trains that stayed under the upper estimate. Should be close to 0.8."""

    @property
    def beats_baseline(self) -> bool:
        return self.model_error < self.baseline_error


@dataclass(frozen=True)
class Forecast:
    minutes: float
    upper: float
    reasons: dict[str, float]


class Baseline:
    """The usual delay for that line, hour and kind of day. If the model cannot beat this, it has no use."""

    def __init__(self, observations: Sequence[Observation]) -> None:
        groups = defaultdict(list)
        for item in observations:
            groups[self._key(item.moment)].append(item.delay)
        self._usual = {key: float(np.median(delays)) for key, delays in groups.items()}
        self._overall = float(np.median([item.delay for item in observations]))

    def predict(self, moments: Sequence[Moment]) -> np.ndarray:
        return np.array([self._usual.get(self._key(moment), self._overall) for moment in moments])

    @staticmethod
    def _key(moment: Moment) -> tuple[str, int, int]:
        return moment.line, moment.minute // 60, max(moment.weekday, 4)


class DelayModel:
    def __init__(self, booster: xgb.Booster, report: Report) -> None:
        self._booster = booster
        self.report = report

    def predict(self, moments: Sequence[Moment]) -> list[Forecast]:
        rows = xgb.DMatrix(matrix(moments), feature_names=list(NAMES))
        quantiles = np.maximum(self._booster.predict(rows), 0)
        # SHAP values: how many minutes each input adds to the middle estimate.
        shares = self._booster.predict(rows, pred_contribs=True)[:, 0, :]
        index = {name: position for position, name in enumerate(NAMES)}
        return [
            Forecast(
                float(middle),
                float(max(middle, upper)),
                {reason: float(sum(share[index[name]] for name in names)) for reason, names in REASONS.items()},
            )
            for (middle, upper), share in zip(quantiles, shares, strict=True)
        ]

    def save(self, folder: Path) -> None:
        """JSON, not pickle: loading a model must never be able to run code."""
        folder.mkdir(parents=True, exist_ok=True)
        content = {"report": vars(self.report), "model": self._booster.save_raw("json").decode()}
        temporary = folder / "model.tmp"
        temporary.write_text(json.dumps(content))
        temporary.replace(folder / "model.json")

    @classmethod
    def load(cls, folder: Path) -> "DelayModel":
        content = json.loads((folder / "model.json").read_text())
        booster = xgb.Booster()
        booster.load_model(bytearray(content["model"], "utf-8"))
        if booster.feature_names != list(NAMES):
            raise ValueError("the saved model was trained on other inputs")
        return cls(booster, Report(**content["report"]))


def split_by_time(observations: Sequence[Observation]) -> tuple[list[Observation], list[Observation]]:
    """The last fifth of the days is the test. A random split would leak: trains of one day share their rain."""
    days = sorted({item.day for item in observations})
    first_test_day = days[int(len(days) * 0.8)]
    return (
        [item for item in observations if item.day < first_test_day],
        [item for item in observations if item.day >= first_test_day],
    )


def train(observations: Sequence[Observation], source: str) -> DelayModel:
    """Scores a model on unseen days, then fits the one to serve on everything."""
    past, future = split_by_time(observations)
    candidate = _fit(past)
    moments = [item.moment for item in future]
    actual = np.array([item.delay for item in future])
    predicted = candidate.predict(xgb.DMatrix(matrix(moments), feature_names=list(NAMES)))
    report = Report(
        source=source,
        train_rows=len(past),
        test_rows=len(future),
        test_from=min(item.day for item in future).isoformat(),
        model_error=round(float(np.mean(np.abs(predicted[:, 0] - actual))), 2),
        baseline_error=round(float(np.mean(np.abs(Baseline(past).predict(moments) - actual))), 2),
        under_upper=round(float(np.mean(actual <= predicted[:, 1])), 2),
    )
    return DelayModel(_fit(observations), report)


def _fit(observations: Sequence[Observation]) -> xgb.Booster:
    rows = xgb.DMatrix(
        matrix(item.moment for item in observations),
        label=np.array([item.delay for item in observations]),
        feature_names=list(NAMES),
    )
    return xgb.train(PARAMS, rows, ROUNDS)
