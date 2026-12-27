import { useEffect, useState } from 'react';
import { api, type PlatformGuide, type ReservedKind } from '../shared/api';
import { Icon } from '../shared/icons';

const KINDS: [ReservedKind, string][] = [['LADIES', 'Ladies'], ['DISABLED', 'Disabled (Divyangjan)']];

type Props = { lineId: string; stationId: string; stationName: string };

/** Where to stand on the platform, before any train is picked. */
export function ReservedCoaches({ lineId, stationId, stationName }: Props) {
  const [kind, setKind] = useState<ReservedKind>(() => (localStorage.getItem('localpulse.reserved') as ReservedKind) ?? 'LADIES');
  const [guide, setGuide] = useState<PlatformGuide | null>(null);

  useEffect(() => {
    let current = true;
    api.reservedCoaches(lineId, stationId).then((next) => current && setGuide(next)).catch(() => current && setGuide(null));
    return () => { current = false; };
  }, [lineId, stationId]);

  if (!guide) return null;
  const spots = guide.spots.filter((spot) => spot.kind === kind);
  const exitName = (id: string) => guide.exits.find((exit) => exit.id === id)?.name.toLowerCase() ?? 'exit';

  return (
    <section className="panel" aria-label="Ladies and disabled coaches">
      <h2>Where to stand at {stationName}</h2>
      <div className="chips two" role="group" aria-label="Coach type">
        {KINDS.map(([id, name]) => (
          <button key={id} aria-pressed={kind === id} onClick={() => { setKind(id); localStorage.setItem('localpulse.reserved', id); }}>{name}</button>
        ))}
      </div>
      <p className="ends"><span>{guide.cityEnd} end</span><span>{guide.farEnd} end</span></p>
      <div className="rake small" aria-hidden="true">
        {Array.from({ length: guide.cars }, (_, index) => index + 1).map((coach) => (
          <span key={coach} className={spots.some((spot) => spot.coach === coach) ? 'coach here' : 'coach'}><b>{coach}</b></span>
        ))}
      </div>
      <div className="exits" aria-hidden="true">
        {guide.exits.map((exit) => <span key={exit.id} style={{ gridColumn: exit.coach }}><Icon name="exit" /></span>)}
      </div>
      <ul className="spots">
        {spots.map((spot) => (
          <li key={spot.coach}>
            <b>Coach {spot.coach}{kind === 'DISABLED' && ', part of it'}</b>
            <span>{spot.walk === 0 ? `Right at the ${exitName(spot.exit)}` : `${spot.walk} ${spot.walk === 1 ? 'coach' : 'coaches'} from the ${exitName(spot.exit)}`}</span>
          </li>
        ))}
      </ul>
      <p className="warning"><b>Sample positions, 12-coach train.</b> Follow the signs on the platform.</p>
    </section>
  );
}
