import { useEffect, useState } from 'react';
import { api, type Coach, type Departure, type Forecasts, type Station, type Suggestion, type TrainCrowd } from '../shared/api';
import { Icon } from '../shared/icons';
import { DelayCard } from '../delay/DelayCard';
import { CoachFinder } from './CoachFinder';
import { LEVELS, clock, mumbaiMinute } from '../shared/text';

type Props = {
  stations: Station[];
  stationId: string;
  departures: Departure[];
  forecasts: Forecasts | null;
  revision: number;
  picked: string | undefined;
  onPick: (serviceId: string) => void;
  onReading: (serviceId: string, coach: number, level: number) => void;
};

const KIND = { GENERAL: '', LADIES: 'Ladies', FIRST: 'First' };

const describe = (coach: Coach) =>
  coach.level === null ? 'No reports yet' : LEVELS[Math.round(coach.level) - 1] + (coach.reliable ? '' : ', unsure');

export function Trains({ stations, stationId, departures, forecasts, revision, picked, onPick, onReading }: Props) {
  const [crowd, setCrowd] = useState<TrainCrowd | null>(null);
  const [suggestion, setSuggestion] = useState<Suggestion | null>(null);
  const [coach, setCoach] = useState<number | null>(null);
  const next = departures.find((train) => train.minute >= mumbaiMinute()) ?? departures.at(-1);
  const serviceId = departures.some((train) => train.serviceId === picked) ? picked : next?.serviceId;

  useEffect(() => {
    if (!serviceId) return setCrowd(null);
    let current = true;
    api.crowd(serviceId).then((next) => current && setCrowd(next)).catch(() => current && setCrowd(null));
    return () => {
      current = false;
    };
  }, [serviceId, revision]);

  if (!serviceId) return <p className="empty">No more trains today in the sample timetable.</p>;

  const train = departures.find((item) => item.serviceId === serviceId);
  const selected = crowd?.coaches.find((item) => item.position === coach);
  return (
    <>
      <label className="field">
        Train
        <select value={serviceId} onChange={(event) => { onPick(event.target.value); setCoach(null); }}>
          {departures.map((train) => (
            <option key={train.serviceId} value={train.serviceId}>{clock(train.minute)} to {train.destination}</option>
          ))}
        </select>
      </label>

      {forecasts && <DelayCard forecasts={forecasts} serviceId={serviceId} />}

      {crowd && crowd.serviceId === serviceId && (
        <section aria-label="Crowd by coach">
          {train && (
            <CoachFinder train={train} stations={stations} stationId={stationId} revision={revision} onSuggest={setSuggestion} />
          )}
          {!suggestion && (
            <div className={crowd.emptiest ? 'tip' : 'tip none'}>
              <h2>{crowd.emptiest ? `Stand at coach ${crowd.emptiest}` : 'Be the first to report the crowd'}</h2>
              <p>{crowd.emptiest ? 'It is the emptiest general coach right now.' : 'Tap a coach below and say how full it is.'}</p>
            </div>
          )}
          <div className="rake">
            {crowd.coaches.map((item) => (
              <button
                key={item.position}
                className={`coach ${item.position === (suggestion?.coach ?? crowd.emptiest) ? 'best' : ''} level-${item.level === null ? 0 : Math.round(item.level)} ${item.reliable ? '' : 'unsure'}`}
                aria-pressed={item.position === coach}
                aria-label={`Coach ${item.position} ${KIND[item.kind]}: ${describe(item)}`}
                onClick={() => setCoach(item.position)}
              >
                <span className="fill" style={{ height: `${((item.level ?? 0) / 4) * 100}%` }} />
                <b>{item.position}</b>
                <small>{KIND[item.kind]}</small>
              </button>
            ))}
          </div>
          {suggestion && (
            <div className="exits" aria-hidden="true">
              {suggestion.exits.map((exit) => <span key={exit.id} style={{ gridColumn: exit.coach }}><Icon name="exit" /></span>)}
            </div>
          )}
          <ul className="legend">
            {LEVELS.map((name, index) => <li key={name}><i className={`level-${index + 1}`} />{name}</li>)}
          </ul>
          {selected ? (
            <div className="reading">
              <p><b>Coach {selected.position}{KIND[selected.kind] && `, ${KIND[selected.kind]}`}.</b> {describe(selected)}. {selected.readings} recent {selected.readings === 1 ? 'reading' : 'readings'}.</p>
              <p>How full is it now?</p>
              <div className="levels">
                {LEVELS.map((name, index) => (
                  <button key={name} onClick={() => onReading(serviceId, selected.position, index + 1)}>{name}</button>
                ))}
              </div>
            </div>
          ) : (
            <p className="hint">Tap a coach to see details or report how full it is.</p>
          )}
        </section>
      )}
      <p className="hint">Train times, coach positions and exits are sample data, not official.</p>
    </>
  );
}
