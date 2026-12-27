import type { Departure, Forecasts } from '../shared/api';
import { clock, mumbaiMinute } from '../shared/text';

/** Next trains, drawn like the indicator over a platform. */
type Props = { departures: Departure[]; forecasts: Forecasts | null; onPick: (serviceId: string) => void };

export function Board({ departures, forecasts, onPick }: Props) {
  const now = mumbaiMinute();
  const next = departures.filter((train) => train.minute >= now).slice(0, 3);
  return (
    <section className="board" aria-label="Next trains, sample timetable">
      {next.length === 0 && <p>NO MORE TRAINS TODAY</p>}
      <ul>
        {next.map((train) => {
          const wait = train.minute - now;
          const late = forecasts?.trains.find((item) => item.serviceId === train.serviceId)?.minutes ?? 0;
          return (
            <li key={train.serviceId}>
              <button onClick={() => onPick(train.serviceId)} aria-label={`${clock(train.minute)} to ${train.destination}${train.fast ? ', fast' : ''}${train.ac ? ', AC' : ''}${late > 0 ? `, likely ${late} minutes late` : ''}, see crowd`}>
                <span>{clock(train.minute).replace(/ .m/, '')}</span>
                <span className="to">{train.fast && <i>F</i>}{train.ac && <i>AC</i>}<span>{train.destination}</span>{late > 0 && <em>+{late}</em>}</span>
                <span>{wait === 0 ? 'NOW' : wait < 60 ? `${wait} MIN` : `${Math.floor(wait / 60)} H`}</span>
              </button>
            </li>
          );
        })}
      </ul>
      <small>{forecasts?.available ? `Sample timetable. +5 means likely 5 min late, a ${forecasts.madeUp ? 'sample ' : ''}forecast.` : 'Sample timetable. Tap a train to see its crowd.'} F is a fast train.</small>
    </section>
  );
}
