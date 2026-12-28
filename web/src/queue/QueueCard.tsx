import { useEffect, useState } from 'react';
import { api, kmBetween, type Located, type Position, type Queue, type Station } from '../shared/api';
import { NO_LOCATION, ago } from '../shared/text';

const WAITS = ['Under 5 min', '5 to 10 min', '10 to 20 min', 'Over 20 min'];

/** The server allows this much. Here it only saves people from answering for nothing. */
const NEAR_KM = 1;

type Props = {
  station: Station;
  revision: number;
  signedIn: boolean;
  onSignIn: () => void;
  onLocate: () => Promise<Located>;
  onReading: (level: number, where: Position) => Promise<void>;
};

export function QueueCard({ station, revision, signedIn, onSignIn, onLocate, onReading }: Props) {
  const [queue, setQueue] = useState<Queue | null>(null);
  const [busy, setBusy] = useState(false);
  const [where, setWhere] = useState<Position | null>(null);
  const [problem, setProblem] = useState('');

  useEffect(() => {
    let current = true;
    api.queue(station.id).then((next) => current && setQueue(next)).catch(() => current && setQueue(null));
    return () => { current = false; };
  }, [station.id, revision]);

  const level = queue?.level ? Math.round(queue.level) : 0;

  const start = async () => {
    if (!signedIn) return onSignIn();
    setBusy(true);
    const found = await onLocate();
    setBusy(false);
    if ('problem' in found) return setProblem(NO_LOCATION[found.problem]);
    const km = kmBetween(found.position, station);
    if (km > NEAR_KM + Math.min(found.position.accuracyM, 200) / 1000) {
      return setProblem(`You are about ${km < 10 ? km.toFixed(1) : Math.round(km)} km from ${station.name}. Only people at the station can report its queue.`);
    }
    setProblem('');
    setWhere(found.position);
  };

  const say = async (value: number) => {
    if (!where) return;
    setBusy(true);
    await onReading(value, where);
    setBusy(false);
    setWhere(null);
  };

  return (
    <section className="panel" aria-label="Ticket queue">
      <h2>Ticket queue at {station.name}</h2>
      {queue && level > 0 ? (
        <div className={`wait level-${level}`}>
          <strong>{WAITS[level - 1]}</strong>
          <span>{queue.reliable ? '' : 'Unsure, only new accounts. '}{queue.readings} {queue.readings === 1 ? 'person' : 'people'}, {queue.updatedAt && ago(queue.updatedAt)}</span>
        </div>
      ) : (
        <p className="meta">Nobody has reported the queue in the last 45 minutes.</p>
      )}
      {queue?.reliable && level >= 3 && <p className="warning">Long wait. You can buy a ticket in the RailOne app instead.</p>}
      {where ? (
        <>
          <p>You are at the station. How long is the wait?</p>
          <div className="levels">
            {WAITS.map((name, index) => <button key={name} disabled={busy} onClick={() => say(index + 1)}>{name}</button>)}
          </div>
        </>
      ) : (
        <>
          <button className="primary" disabled={busy} onClick={start}>{busy ? 'Checking your location' : problem ? 'Try again' : 'I am in the queue now'}</button>
          {problem
            ? <p className="warning" role="alert">{problem}</p>
            : <p className="hint">You are asked for your location first, to check that you are at the station. It is not saved.</p>}
        </>
      )}
    </section>
  );
}
