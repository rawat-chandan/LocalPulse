import type { Departure } from '../shared/api';
import { clock, mumbaiMinute } from '../shared/text';

/** Next trains, drawn like the indicator over a platform. */
export function Board({ departures, onPick }: { departures: Departure[]; onPick: (serviceId: string) => void }) {
  const now = mumbaiMinute();
  const next = departures.filter((train) => train.minute >= now).slice(0, 3);
  return (
    <section className="board" aria-label="Next trains, sample timetable">
      {next.length === 0 && <p>NO MORE TRAINS TODAY</p>}
      <ul>
        {next.map((train) => {
          const wait = train.minute - now;
          return (
            <li key={train.serviceId}>
              <button onClick={() => onPick(train.serviceId)} aria-label={`${clock(train.minute)} to ${train.destination}, see crowd`}>
                <span>{clock(train.minute).replace(/ .m/, '')}</span>
                <span className="to">{train.destination}</span>
                <span>{wait === 0 ? 'NOW' : wait < 60 ? `${wait} MIN` : `${Math.floor(wait / 60)} H`}</span>
              </button>
            </li>
          );
        })}
      </ul>
      <small>Sample timetable. Tap a train to see its crowd.</small>
    </section>
  );
}
