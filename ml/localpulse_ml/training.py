"""Picks the data, trains, and only replaces the running model when the new one has earned it.

The first model is in the repository, so starting never trains. After changing the inputs, the made-up data or the
settings, run `python -m localpulse_ml.training` and commit the new file.
"""

import logging
import os
from pathlib import Path

from .data import Observation, real, synthetic
from .model import DelayModel, train

FIRST_MODEL = Path(__file__).parent / "first_model"
MIN_ROWS = 2_000
MIN_DAYS = 30

log = logging.getLogger(__name__)


def model_folder() -> Path:
    return Path(os.environ.get("MODEL_DIR", "model"))


def enough(observations: list[Observation]) -> bool:
    return len(observations) >= MIN_ROWS and len({item.day for item in observations}) >= MIN_DAYS


def retrain(observations: list[Observation], folder: Path) -> DelayModel | None:
    """Trains on real observations. Real and made-up data are never mixed."""
    if not enough(observations):
        log.info("keeping the current model: %d real observations are not enough yet", len(observations))
        return None
    model = train(observations, "real")
    if not model.report.beats_baseline:
        log.warning("keeping the current model: the new one does not beat the usual delay %s", model.report)
        return None
    model.save(folder)
    log.info("new model: %s", model.report)
    return model


def load(folder: Path) -> DelayModel:
    """The retrained model, or the first one when there is none that fits this version."""
    try:
        return DelayModel.load(folder)
    except (OSError, ValueError, KeyError, TypeError) as error:
        log.warning("using the first model: %s", error)
        return DelayModel.load(FIRST_MODEL)


def nightly(database_url: str) -> DelayModel | None:
    return retrain(real(database_url), model_folder())


if __name__ == "__main__":
    first = train(synthetic(), "synthetic")
    first.save(FIRST_MODEL)
    print(first.report)
