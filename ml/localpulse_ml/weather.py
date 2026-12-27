"""Rain over Mumbai from Open-Meteo: free without a key for non-commercial use, data under CC BY 4.0."""

import json
import logging
import threading
import time
import urllib.request
from datetime import datetime, timedelta
from zoneinfo import ZoneInfo

MUMBAI = ZoneInfo("Asia/Kolkata")
URL = (
    "https://api.open-meteo.com/v1/forecast?latitude=19.07&longitude=72.88&hourly=precipitation"
    "&forecast_days=1&timezone=Asia%2FKolkata&past_days="
)
REFRESH_SECONDS = 900

log = logging.getLogger(__name__)


def parse(payload: dict) -> dict[datetime, float]:
    """Rain in mm by the hour it started to fall. Open-Meteo labels an hour by its end."""
    hourly = payload["hourly"]
    return {
        datetime.fromisoformat(end).replace(tzinfo=MUMBAI) - timedelta(hours=1): float(mm)
        for end, mm in zip(hourly["time"], hourly["precipitation"], strict=True)
        if mm is not None
    }


def hourly_rain(past_days: int) -> dict[datetime, float]:
    """Empty when the weather service fails. The model treats rain as unknown then."""
    try:
        with urllib.request.urlopen(URL + str(past_days), timeout=5) as response:
            return parse(json.load(response))
    except (OSError, ValueError, KeyError) as error:
        log.warning("no rain data: %s", error)
        return {}


class CurrentRain:
    """Keeps the latest value and refreshes it in the background, so no forecast waits for the weather."""

    def __init__(self) -> None:
        self._value: float | None = None
        self._checked = float("-inf")
        self._lock = threading.Lock()

    def get(self) -> float | None:
        with self._lock:
            if time.monotonic() - self._checked > REFRESH_SECONDS:
                self._checked = time.monotonic()
                threading.Thread(target=self._refresh, daemon=True).start()
            return self._value

    def _refresh(self) -> None:
        hour = datetime.now(MUMBAI).replace(minute=0, second=0, microsecond=0)
        value = hourly_rain(past_days=1).get(hour)
        with self._lock:
            self._value = value
