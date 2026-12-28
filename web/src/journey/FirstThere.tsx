import { useEffect, useState } from 'react';
import { api, type JourneyOption } from '../shared/api';
import { clock } from '../shared/text';

const WHY: Record<JourneyOption['source'], (delay: number) => string> = {
  REPORTS: (delay) => (delay > 3 ? `${delay} min late, commuters say` : 'on time, commuters say'),
  FORECAST: (delay) => (delay > 0 ? `likely ${delay} min late` : 'likely on time'),
  TIMETABLE: () => 'by the timetable, no delay known',
};

type Props = { lineId: string; from: string; to: string; toName: string; revision: number; picked: string; onPick: (serviceId: string) => void };

/** The train that arrives first is not always the next one, and not always the fast one. */
export function FirstThere({ lineId, from, to, toName, revision, picked, onPick }: Props) {
  const [options, setOptions] = useState<JourneyOption[] | null>(null);

  useEffect(() => {
    let current = true;
    api.journeys(lineId, from, to).then((next) => current && setOptions(next)).catch(() => current && setOptions(null));
    return () => { current = false; };
  }, [lineId, from, to, revision]);

  if (!options) return null;
  if (options.length === 0) return <p className="meta">No direct train to {toName} soon in the sample timetable. You may have to change trains.</p>;
  const [best, second] = options;
  const ahead = second ? second.arrives - best.arrives : 0;

  return (
    <section className="panel" aria-label={`Trains to ${toName}`}>
      <h2>Take the {clock(best.leaves)} {best.fast ? 'fast' : 'slow'} train</h2>
      <p>It reaches {toName} first, at about {clock(best.arrives)}{ahead > 0 && `, ${ahead} min before the next best`}.</p>
      <ul className="options">
        {options.map((option) => (
          <li key={option.serviceId}>
            <button aria-pressed={option.serviceId === picked} onClick={() => onPick(option.serviceId)}>
              <b className={option.fast ? 'speed fast' : 'speed'}>{option.fast ? 'Fast' : 'Slow'}</b>
              <span>{clock(option.leaves)}<small>{WHY[option.source](option.delay)}</small></span>
              <span className="arrives">{clock(option.arrives)}<small>arrives</small></span>
            </button>
          </li>
        ))}
      </ul>
      <p className="warning"><b>Sample timetable.</b> Do not plan a real trip by it yet.</p>
    </section>
  );
}
