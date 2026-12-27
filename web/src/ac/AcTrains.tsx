import { useEffect, useState } from 'react';
import { api, type AcTrain } from '../shared/api';
import { ago, clock, mumbaiMinute } from '../shared/text';

type Props = { lineId: string; stationId: string; stationName: string; revision: number;
  /** Trains close enough to have a crowd meter. */
  canPick: (serviceId: string) => boolean;
  onPick: (serviceId: string) => void };

function status(train: AcTrain) {
  if (train.state === 'UNKNOWN') return 'Status unknown';
  if (train.state === 'CANCELLED') return 'Cancelled';
  if (train.state === 'ON_TIME') return 'On time';
  return train.late ? `${train.late} min late` : 'Late';
}

/** AC trains are few, so waiting for one only pays if you know whether it is coming. */
export function AcTrains({ lineId, stationId, stationName, revision, canPick, onPick }: Props) {
  const [trains, setTrains] = useState<AcTrain[] | null>(null);

  useEffect(() => {
    let current = true;
    api.acTrains(lineId, stationId).then((next) => current && setTrains(next)).catch(() => current && setTrains(null));
    return () => { current = false; };
  }, [lineId, stationId, revision]);

  if (!trains) return <p className="empty">Loading AC trains</p>;
  const now = mumbaiMinute();

  return (
    <section className="panel" aria-label="AC trains">
      <h2>AC trains at {stationName}</h2>
      {trains.length === 0 && <p className="meta">No more AC trains today in the sample timetable.</p>}
      <ul className="options ac">
        {trains.map((train) => (
          <li key={train.serviceId}>
            <button disabled={!canPick(train.serviceId)} onClick={() => onPick(train.serviceId)} aria-label={`${clock(train.minute)} to ${train.destination}, ${status(train)}`}>
              <b className={train.fast ? 'speed fast' : 'speed'}>{train.fast ? 'Fast' : 'Slow'}</b>
              <span>{clock(train.minute)}<small>to {train.destination}</small></span>
              <span className={`state ${train.state.toLowerCase()}`}>
                {status(train)}
                <small>{train.at && train.seenAt ? `${train.seenAt}, ${ago(train.at)}`
                  : train.minute < now ? 'was due already' : 'no reports yet'}</small>
              </span>
            </button>
          </li>
        ))}
      </ul>
      <p className="hint">The status comes from commuters in the last hour. On one? Tap it and say how full it is, and others will know it is running.</p>
      <p className="warning"><b>Sample timetable.</b> These are not the real AC train times.</p>
    </section>
  );
}
