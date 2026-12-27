"""The model's inputs. Training and serving both build rows here, so they cannot drift apart."""

from collections.abc import Iterable
from dataclasses import dataclass
from math import nan

import numpy as np

LINES = ("western", "central", "harbour")


@dataclass(frozen=True)
class Moment:
    """One train at one station. Unknown values are None: the model learns what missing means."""

    line: str
    km: float
    """Distance from the city end of the line."""
    towards_city: bool
    minute: int
    """Minutes after midnight, Mumbai time."""
    weekday: int
    """0 is Monday, 6 is Sunday."""
    report_weight: float = 0.0
    """Trust weight behind delay reports on this line in the last 15 minutes."""
    report_minutes: float | None = None
    """Delay those reports claim, averaged by trust."""
    rain_mm: float | None = None
    """Rain during this hour."""


NAMES = (
    *(f"line_{line}" for line in LINES),
    "km",
    "towards_city",
    "minute",
    "weekday",
    "report_weight",
    "report_minutes",
    "rain_mm",
)

# What the app calls each input when it explains a forecast.
REASONS = {
    "PLACE": (*(f"line_{line}" for line in LINES), "km", "towards_city"),
    "TIME": ("minute", "weekday"),
    "REPORTS": ("report_weight", "report_minutes"),
    "RAIN": ("rain_mm",),
}


def _known(value: float | None) -> float:
    return nan if value is None else value


def matrix(moments: Iterable[Moment]) -> np.ndarray:
    rows = [
        [
            *(float(moment.line == line) for line in LINES),
            moment.km,
            float(moment.towards_city),
            moment.minute,
            moment.weekday,
            moment.report_weight,
            _known(moment.report_minutes),
            _known(moment.rain_mm),
        ]
        for moment in moments
    ]
    return np.array(rows, dtype=np.float32).reshape(len(rows), len(NAMES))
