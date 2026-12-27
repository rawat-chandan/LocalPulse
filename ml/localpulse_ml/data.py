"""Training data: made-up history to start with, real observations once there are enough of them."""

from dataclasses import dataclass, replace
from datetime import UTC, date, datetime, timedelta

import numpy as np

from .features import Moment
from .weather import MUMBAI, hourly_rain

LINE_KM = {"western": 60.0, "central": 53.5, "harbour": 49.5}
HISTORY_DAYS = 90
MAX_DELAY = 90


@dataclass(frozen=True)
class Observation:
    day: date
    moment: Moment
    delay: float


def synthetic(days: int = 150, trains_per_day: int = 240, seed: int = 7) -> list[Observation]:
    """Invents delays from rules we chose: rush hours, rain, water on the tracks, quieter Sundays, a few incidents a day.

    A model that scores well here has only rediscovered these rules. It says nothing about real trains.
    """
    rng = np.random.default_rng(seed)
    first = date(2026, 6, 1)
    observations = []
    for offset in range(days):
        day = first + timedelta(days=offset)
        sunday = day.weekday() == 6
        wet = rng.random() < 0.45
        rain_by_hour = rng.gamma(0.8, 6.0, 24) * (rng.random(24) < 0.6) if wet else np.zeros(24)
        # An incident slows one line for about an hour. People start to report it a few minutes in.
        incidents = [
            (str(rng.choice(list(LINE_KM))), rng.uniform(300, 1320), rng.uniform(30, 90), rng.gamma(4.0, 4.0))
            for _ in range(rng.poisson(1.5 + 1.5 * wet))
        ]
        # Heavy rain can flood one spot on a line for a few hours. Trains near it suffer most.
        floods = {
            line: (rng.uniform(300, 1100), rng.uniform(90, 240), rng.uniform(0, length), int(rng.integers(1, 4)))
            for line, length in LINE_KM.items()
            if rain_by_hour.max() > 12 and rng.random() < 0.5
        }
        for _ in range(trains_per_day):
            line = str(rng.choice(list(LINE_KM)))
            minute = int(rng.integers(260, 1430))
            rain = float(rain_by_hour[minute // 60])
            towards_city = bool(rng.random() < 0.5)
            rush = _bump(minute, 540, 70) * (1.0 if towards_city else 0.5) + _bump(minute, 1110, 80) * (
                0.5 if towards_city else 1.0
            )
            km = float(rng.uniform(0, LINE_KM[line]))
            usual = 1.0 + (1.5 if sunday else 6.0) * rush + 0.02 * km + (1.0 if line == "harbour" else 0.0)
            usual += 0.35 * rain * (1 + 0.5 * rush)

            level, distance = 0, None
            if line in floods:
                start, length, flooded_km, how_bad = floods[line]
                if start <= minute <= start + length:
                    level, distance = how_bad, abs(km - flooded_km)
                    usual += 5.0 * level * float(np.exp(-distance / 15))

            weight, claimed = 0.0, None
            for where, start, length, size in incidents:
                if where == line and start <= minute <= start + length:
                    usual += size
                    if minute >= start + 5 and rng.random() < 0.85:
                        weight = float(rng.uniform(0.3, 3.0))
                        claimed = float(np.clip(size + rng.normal(0, 4), 1, MAX_DELAY))
            if weight == 0 and rng.random() < 0.03:
                weight, claimed = float(rng.uniform(0.02, 0.3)), float(rng.uniform(5, 30))

            delay = float(np.clip(rng.gamma(3.0, usual / 3.0), 0, MAX_DELAY))
            rain_known = None if rng.random() < 0.1 else rain
            moment = Moment(line, km, towards_city, minute, day.weekday(), weight, claimed, rain_known, level, distance)
            observations.append(Observation(day, moment, delay))
    return observations


def _bump(minute: int, centre: float, width: float) -> float:
    return float(np.exp(-(((minute - centre) / width) ** 2) / 2))


def real(database_url: str) -> list[Observation]:
    """Reads the delay_observation view, which is the contract with the main app's database."""
    import psycopg

    since = datetime.now(UTC) - timedelta(days=HISTORY_DAYS)
    with psycopg.connect(database_url, connect_timeout=5) as connection:
        rows = connection.execute(
            """select service_date, line_id, km, towards_city, minute, delay, report_weight, report_minutes,
                      water_level, water_km
               from delay_observation where observed_at > %s""",
            (since,),
        ).fetchall()
    rain = hourly_rain(past_days=HISTORY_DAYS)
    observations = []
    for day, line, km, towards_city, minute, delay, weight, claimed, water, water_km in rows:
        moment = Moment(line, km, towards_city, minute, day.weekday(), weight, claimed, None, water, water_km)
        hour = datetime(day.year, day.month, day.day, tzinfo=MUMBAI) + timedelta(hours=minute // 60)
        observations.append(Observation(day, replace(moment, rain_mm=rain.get(hour)), min(delay, MAX_DELAY)))
    return observations
