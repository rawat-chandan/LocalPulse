import type { LineWater, Station } from '../shared/api';
import { Icon } from '../shared/icons';
import { WATER_LEVELS, ago } from '../shared/text';

type Props = { water: LineWater; stations: Station[]; onPick: (id: string) => void };

/** Shown only while there is water on the line, so a dry day looks no different. */
export function WaterCard({ water, stations, onPick }: Props) {
  if (water.spots.length === 0) return null;
  const nameOf = (id: string) => stations.find((station) => station.id === id)?.name ?? id;
  const [first, last] = [water.mayStop[0], water.mayStop[water.mayStop.length - 1]];

  return (
    <section className="water" aria-label="Water on this line">
      <h2><Icon name="water" /> {first ? `Trains may stop between ${nameOf(first)} and ${nameOf(last)}` : 'Water reported on this line'}</h2>
      <ul>
        {water.spots.map((spot) => (
          <li key={spot.stationId}>
            <button className="link" onClick={() => onPick(spot.stationId)}>{nameOf(spot.stationId)}</button>
            <span>{WATER_LEVELS[spot.level - 1]}, {ago(spot.since)}</span>
            <b className={spot.confirmed ? 'sure' : ''}>{spot.confirmed ? 'Confirmed' : 'Unconfirmed'}</b>
          </li>
        ))}
      </ul>
      <p className="meta">From commuters, not from the railway. Never walk on the tracks, even if your train has stopped.</p>
    </section>
  );
}
