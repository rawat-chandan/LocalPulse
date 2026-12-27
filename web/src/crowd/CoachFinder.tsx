import { useEffect, useState } from 'react';
import { api, type Coach, type Departure, type Suggestion } from '../shared/api';
import { LEVELS } from '../shared/text';

const KINDS: [Coach['kind'], string][] = [['GENERAL', 'General'], ['LADIES', 'Ladies'], ['FIRST', 'First class']];

type Props = {
  train: Departure;
  stationId: string;
  /** Where they get off. The train goes there. */
  to: string;
  revision: number;
  onSuggest: (suggestion: Suggestion | null) => void;
};

function reason(found: Suggestion, exit: string) {
  const walk = found.walk === 0 ? `It stops right at the ${exit}` : `${found.walk} ${found.walk === 1 ? 'coach' : 'coaches'} from the ${exit}`;
  const crowd = found.crowdKnown && found.level !== null
    ? LEVELS[Math.round(found.level) - 1].toLowerCase() + ' right now'
    : 'nobody has reported its crowd yet';
  return `${walk}, ${crowd}.`;
}

export function CoachFinder({ train, stationId, to, revision, onSuggest }: Props) {
  const [exit, setExit] = useState<string | null>(null);
  const [kind, setKind] = useState<Coach['kind']>('GENERAL');
  const [found, setFound] = useState<Suggestion | null>(null);

  useEffect(() => {
    let current = true;
    const show = (next: Suggestion | null) => {
      if (!current) return;
      setFound(next);
      onSuggest(next);
    };
    api.suggest(train.serviceId, stationId, to, exit, kind).then(show).catch(() => show(null));
    return () => {
      current = false;
      onSuggest(null);
    };
  }, [train.serviceId, stationId, to, exit, kind, revision, onSuggest]);

  const closest = found && [...found.exits].sort((a, b) => Math.abs(a.coach - found.coach) - Math.abs(b.coach - found.coach))[0];
  const target = found?.exits.find((item) => item.id === exit) ?? closest;

  return (
    <div className="finder">
      <div className="chips three" role="group" aria-label="Coach type">
        {KINDS.map(([id, name]) => <button key={id} aria-pressed={kind === id} onClick={() => setKind(id)}>{name}</button>)}
      </div>
      {found && (
        <div className="chips three" role="group" aria-label="Exit you want">
          {found.exits.map((item) => (
            <button key={item.id} aria-pressed={exit === item.id} onClick={() => setExit(exit === item.id ? null : item.id)}>
              {item.name.replace(' bridge', '')}
            </button>
          ))}
        </div>
      )}
      {found && target && (
        <div className="tip" role="status">
          <h2>Board coach {found.coach}</h2>
          <p>{reason(found, target.name.toLowerCase())}</p>
          <p className="meta">Exit positions are sample data.</p>
        </div>
      )}
    </div>
  );
}
