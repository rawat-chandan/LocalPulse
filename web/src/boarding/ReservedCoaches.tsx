import { useEffect, useState } from 'react';
import { api, type Departure, type PlatformGuide, type ReservedKind, type TrainCrowd } from '../shared/api';
import { Icon } from '../shared/icons';
import { LEVELS, clock, mumbaiMinute } from '../shared/text';

const KINDS: [ReservedKind, string][] = [['LADIES', 'Ladies'], ['DISABLED', 'Disabled (Divyangjan)']];

/** The next train each way, with the general coach that has the most room, from the crowd meter. */
function LeastCrowded({ trains, guide, revision }: { trains: Departure[]; guide: PlatformGuide; revision: number }) {
  const [crowds, setCrowds] = useState<TrainCrowd[]>([]);
  const ids = trains.map((train) => train.serviceId).join(' ');

  useEffect(() => {
    let current = true;
    Promise.all((ids ? ids.split(' ') : []).map((id) => api.crowd(id)))
      .then((next) => current && setCrowds(next)).catch(() => current && setCrowds([]));
    return () => { current = false; };
  }, [ids, revision]);

  const advice = (train: Departure) => {
    const crowd = crowds.find((item) => item.serviceId === train.serviceId);
    const coach = crowd?.coaches.find((item) => item.position === crowd.emptiest);
    if (!coach || coach.level === null) return 'Not known yet. No trusted commuter has said how full it is.';
    const [exit] = [...guide.exits].sort((a, b) => Math.abs(a.coach - coach.position) - Math.abs(b.coach - coach.position));
    return <><b>Coach {coach.position}</b>, {LEVELS[Math.round(coach.level) - 1].toLowerCase()}. Stand near the {exit.name.toLowerCase()}.</>;
  };

  return (
    <>
      <h3>Least crowded general coach</h3>
      <ul className="spots least">
        {trains.map((train) => <li key={train.serviceId}><b>{clock(train.minute)} to {train.destination}</b><span>{advice(train)}</span></li>)}
        {trains.length === 0 && <li>No more trains today.</li>}
      </ul>
      <h3>Ladies and disabled coaches</h3>
    </>
  );
}

type Props = { lineId: string; stationId: string; stationName: string; departures: Departure[]; revision: number };

/** Where to stand on the platform, before any train is picked. */
export function ReservedCoaches({ lineId, stationId, stationName, departures, revision }: Props) {
  const [kind, setKind] = useState<ReservedKind>(() => (localStorage.getItem('localpulse.reserved') as ReservedKind) ?? 'LADIES');
  const [guide, setGuide] = useState<PlatformGuide | null>(null);

  useEffect(() => {
    let current = true;
    api.reservedCoaches(lineId, stationId).then((next) => current && setGuide(next)).catch(() => current && setGuide(null));
    return () => { current = false; };
  }, [lineId, stationId]);

  if (!guide) return null;
  const spots = guide.spots.filter((spot) => spot.kind === kind);
  const coming = departures.filter((train) => train.minute >= mumbaiMinute());
  const nextEachWay = (['UP', 'DOWN'] as const).flatMap((way) => coming.find((train) => train.direction === way) ?? []);
  const exitName = (id: string) => guide.exits.find((exit) => exit.id === id)?.name.toLowerCase() ?? 'exit';

  return (
    <section className="panel" aria-label="Where to stand">
      <h2>Where to stand at {stationName}</h2>
      <LeastCrowded trains={nextEachWay} guide={guide} revision={revision} />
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
