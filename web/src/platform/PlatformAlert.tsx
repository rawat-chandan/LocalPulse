import { useEffect, useState } from 'react';
import { api, type PlatformChange } from '../shared/api';
import { Icon } from '../shared/icons';
import { notify } from '../shared/notify';
import { ago, clock } from '../shared/text';

type Props = { lineId: string; stationId: string; stationName: string; revision: number };

const which = (change: PlatformChange) =>
  change.due !== null ? `${clock(change.due)} to ${change.destination}` : 'Trains here';

/** Closed and announced changes, for as long as the page is open. A change that gets confirmed is news again. */
const closed = new Set<string>();
const announced = new Set<string>();
const keyOf = (change: PlatformChange) => `${change.reportId} ${change.confirmed}`;

export function PlatformAlert({ lineId, stationId, stationName, revision }: Props) {
  const [changes, setChanges] = useState<PlatformChange[]>([]);
  const [, redraw] = useState(0);

  useEffect(() => {
    let current = true;
    api.platformChanges(lineId, stationId).then((next) => {
      if (!current) return;
      setChanges(next);
      const fresh = next.filter((change) => !announced.has(keyOf(change)));
      fresh.forEach((change) => announced.add(keyOf(change)));
      if (fresh.length === 0) return;
      navigator.vibrate?.(200);
      fresh.forEach((change) => void notify(`Platform ${change.platform}: ${which(change)}`,
        `${stationName}. ${change.confirmed ? 'Confirmed by commuters.' : 'Not confirmed yet.'}`, change.reportId));
    }).catch(() => current && setChanges([]));
    return () => { current = false; };
  }, [lineId, stationId, stationName, revision]);

  return changes.filter((change) => !closed.has(keyOf(change))).map((change) => (
    <section key={change.reportId} className={change.confirmed ? 'platform-alert' : 'platform-alert unsure'} role="alert">
      <strong><small>Platform</small>{change.platform}</strong>
      <p>
        <b>{which(change)}</b>
        <span>{change.confirmed ? 'Platform changed, confirmed' : 'Platform may have changed, not confirmed yet'}, {ago(change.since)}. Listen for the announcement.</span>
      </p>
      <button className="link" aria-label="Close this alert" onClick={() => { closed.add(keyOf(change)); redraw((value) => value + 1); }}><Icon name="close" /></button>
    </section>
  ));
}
