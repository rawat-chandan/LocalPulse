import { useEffect, useState } from 'react';
import { api, type ReporterCard } from '../shared/api';
import { Icon } from '../shared/icons';
import { BADGES } from './Badges';

const LEVEL: Record<ReporterCard['level'], string> = {
  NEW: 'New commuter', TRUSTED: 'Trusted commuter', MODERATOR: 'Moderator',
};

/** Who is behind a report: only what they chose to show, and what they earned. */
export function Reporter({ reportId }: { reportId: string }) {
  const [card, setCard] = useState<ReporterCard | null>(null);
  useEffect(() => {
    let current = true;
    api.reporter(reportId).then((next) => current && setCard(next)).catch(() => undefined);
    return () => { current = false; };
  }, [reportId]);

  if (!card) return null;
  return (
    <div className="reporter">
      <span className="badge"><Icon name="person" /></span>
      <div>
        <small>Reported by</small>
        <b>{card.name ?? 'A commuter'}</b>
        <small>{LEVEL[card.level]}</small>
      </div>
      <ul aria-label="Badges">
        {card.badges.map((id) => <li key={id}><Icon name={BADGES[id].icon} /> {BADGES[id].name}</li>)}
        {card.badges.length === 0 && <li>No badges yet</li>}
      </ul>
    </div>
  );
}
