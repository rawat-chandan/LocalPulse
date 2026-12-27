import { useEffect, useState } from 'react';
import { api, type Queue } from '../shared/api';
import { ago } from '../shared/text';

const WAITS = ['Under 5 min', '5 to 10 min', '10 to 20 min', 'Over 20 min'];

type Props = { stationId: string; stationName: string; revision: number; onReading: (level: number) => Promise<void> };

export function QueueCard({ stationId, stationName, revision, onReading }: Props) {
  const [loaded, setLoaded] = useState<{ stationId: string; queue: Queue } | null>(null);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    let current = true;
    api.queue(stationId).then((queue) => current && setLoaded({ stationId, queue })).catch(() => current && setLoaded(null));
    return () => { current = false; };
  }, [stationId, revision]);

  // Never shows the queue of the station picked before.
  const queue = loaded?.stationId === stationId ? loaded.queue : null;
  const level = queue?.level ? Math.round(queue.level) : 0;

  const say = async (value: number) => {
    setBusy(true);
    await onReading(value);
    setBusy(false);
  };

  return (
    <section className="panel" aria-label="Ticket queue">
      <h2>Ticket queue at {stationName}</h2>
      {queue && level > 0 ? (
        <div className={`wait level-${level}`}>
          <strong>{WAITS[level - 1]}</strong>
          <span>{queue.reliable ? '' : 'Unsure, only new accounts. '}{queue.readings} {queue.readings === 1 ? 'person' : 'people'}, {queue.updatedAt && ago(queue.updatedAt)}</span>
        </div>
      ) : (
        <p className="meta">Nobody has reported the queue in the last 45 minutes.</p>
      )}
      {queue?.reliable && level >= 3 && <p className="warning">Long wait. You can buy a ticket in the RailOne app instead.</p>}
      <p>In the queue now? How long is the wait?</p>
      <div className="levels">
        {WAITS.map((name, index) => <button key={name} disabled={busy} onClick={() => say(index + 1)}>{name}</button>)}
      </div>
    </section>
  );
}
