import { useEffect, useState } from 'react';
import { api, type Coach, type Departure, type Forecasts, type Line, type Station, type Suggestion, type TrainCrowd } from '../shared/api';
import { Icon } from '../shared/icons';
import { DelayCard } from '../delay/DelayCard';
import { AcTrains } from '../ac/AcTrains';
import { FirstThere } from '../journey/FirstThere';
import { CoachFinder } from './CoachFinder';
import { sameRoute } from '../network/branches';
import { StationOptions } from '../network/StationOptions';
import { LEVELS, clock, mumbaiMinute } from '../shared/text';

const DESTINATION = 'localpulse.destination';

type Props = {
  lineId: string;
  line: Line;
  stationId: string;
  departures: Departure[];
  forecasts: Forecasts | null;
  revision: number;
  picked: string | undefined;
  onPick: (serviceId: string) => void;
  onReading: (serviceId: string, coach: number, inCoach: number, level: number) => void;
};

const KIND = { GENERAL: '', LADIES: 'Ladies', FIRST: 'First' };

const describe = (coach: Coach) =>
  coach.level === null ? 'No reports yet' : LEVELS[Math.round(coach.level) - 1] + (coach.reliable ? '' : ', unsure');

/** Stations are listed from the city outwards, and UP trains run towards the city. */
function goesTo(train: Departure, stations: Station[], from: string, to: string) {
  const [here, there] = [from, to].map((id) => stations.findIndex((station) => station.id === id));
  return there >= 0 && here >= 0 && here !== there && sameRoute(stations[here], stations[there]) && (train.direction === 'UP') === (there < here);
}

export function Trains({ lineId, line, stationId, departures, forecasts, revision, picked, onPick, onReading }: Props) {
  const { stations } = line;
  const here = stations.find((station) => station.id === stationId);
  const [crowd, setCrowd] = useState<TrainCrowd | null>(null);
  const [suggestion, setSuggestion] = useState<Suggestion | null>(null);
  const [saved, setSaved] = useState(() => localStorage.getItem(DESTINATION) ?? '');
  const [acOnly, setAcOnly] = useState(false);
  const [coach, setCoach] = useState<number | null>(null);
  /** The coach this person says they are in, and on which train. */
  const [seat, setSeat] = useState<{ serviceId: string; coach: number } | null>(null);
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

  const destination = stations.find((station) => station.id === saved && station.id !== stationId && here && sameRoute(here, station));

  const filter = (
    <div className="chips two" role="group" aria-label="Which trains">
      <button aria-pressed={!acOnly} onClick={() => setAcOnly(false)}>All trains</button>
      <button aria-pressed={acOnly} onClick={() => setAcOnly(true)}>AC trains only</button>
    </div>
  );
  const picker = (
    <label className="field">
      Where are you going?
      <select value={destination?.id ?? ''} onChange={(event) => { setSaved(event.target.value); localStorage.setItem(DESTINATION, event.target.value); }}>
        <option value="">Pick a station to find your train and coach</option>
        <StationOptions line={line} only={(station) => station.id !== stationId && here !== undefined && sameRoute(here, station)} />
      </select>
    </label>
  );
  if (acOnly) {
    return (
      <>
        {filter}
        {picker}
        <AcTrains lineId={lineId} stationId={stationId} to={destination} revision={revision}
          stationName={stations.find((station) => station.id === stationId)?.name ?? ''}
          canPick={(id) => departures.some((train) => train.serviceId === id)}
          onPick={(id) => { onPick(id); setCoach(null); setAcOnly(false); }} />
      </>
    );
  }
  if (!serviceId) return <p className="empty">No more trains today in the sample timetable.</p>;

  const train = departures.find((item) => item.serviceId === serviceId);
  const inCoach = seat?.serviceId === serviceId ? seat.coach : null;
  const inSight = [inCoach! - 1, inCoach!, inCoach! + 1].filter((position) => position >= 1 && position <= (crowd?.coaches.length ?? 0));
  const selected = crowd?.coaches.find((item) => item.position === coach);
  return (
    <>
      {filter}
      {picker}

      {destination && (
        <FirstThere key={`${lineId} ${stationId} ${destination.id}`} lineId={lineId} from={stationId} to={destination.id}
          toName={destination.name} revision={revision} picked={serviceId} onPick={(id) => { onPick(id); setCoach(null); }} />
      )}

      <label className="field">
        Train
        <select value={serviceId} onChange={(event) => { onPick(event.target.value); setCoach(null); }}>
          {departures.map((train) => (
            <option key={train.serviceId} value={train.serviceId}>{clock(train.minute)} to {train.destination}{train.fast && ', fast'}{train.ac && ', AC'}</option>
          ))}
        </select>
      </label>

      {forecasts && <DelayCard forecasts={forecasts} serviceId={serviceId} />}

      {crowd && crowd.serviceId === serviceId && (
        <section aria-label="Crowd by coach">
          {train && destination && goesTo(train, stations, stationId, destination.id) && (
            <CoachFinder train={train} stationId={stationId} to={destination.id} revision={revision} onSuggest={setSuggestion} />
          )}
          {!suggestion && (
            <div className={crowd.emptiest ? 'tip' : 'tip none'}>
              <h2>{crowd.emptiest ? `Stand at coach ${crowd.emptiest}` : 'Be the first to report the crowd'}</h2>
              <p>{crowd.emptiest ? 'It is the emptiest general coach right now.' : 'Tap a coach below and say how full it is.'}</p>
            </div>
          )}
          <p className="hint">Each box is one coach. The colour shows how full it is.</p>
          <p className="ends"><span>City end</span><span>Other end</span></p>
          <div className="pointer" aria-hidden="true">
            {(suggestion?.coach ?? crowd.emptiest) && <b style={{ gridColumn: suggestion?.coach ?? crowd.emptiest! }}>▼</b>}
          </div>
          <div className="rake crowd">
            {crowd.coaches.map((item) => (
              <button
                key={item.position}
                className={`coach ${item.position === (suggestion?.coach ?? crowd.emptiest) ? 'best' : ''} level-${item.level === null ? 0 : Math.round(item.level)} ${item.reliable ? '' : 'unsure'}`}
                aria-pressed={item.position === coach}
                aria-label={`Coach ${item.position} ${KIND[item.kind]}: ${describe(item)}`}
                onClick={() => setCoach(item.position)}
              >
                <span className={item.level === null ? 'fill' : 'fill on'} />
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
            {LEVELS.map((name, index) => {
              const these = crowd.coaches.filter((item) => item.level !== null && Math.round(item.level) === index + 1);
              return (
                <li key={name}>
                  <i className={`level-${index + 1}`} /><b>{name}</b>
                  <span>{these.length > 0 ? `Coach ${these.map((item) => item.position).join(', ')}` : 'None'}</span>
                </li>
              );
            })}
            {crowd.coaches.some((item) => item.level === null) && (
              <li><i /><b>No reports yet</b><span>Coach {crowd.coaches.filter((item) => item.level === null).map((item) => item.position).join(', ')}</span></li>
            )}
          </ul>
          {crowd.coaches.some((item) => item.level !== null && !item.reliable) && <p className="hint">Striped: only new accounts said so, so it is not sure.</p>}
          {selected ? (
            <div className="reading">
              <p><b>Coach {selected.position}{KIND[selected.kind] && `, ${KIND[selected.kind]}`}.</b> {describe(selected)}. {selected.readings} recent {selected.readings === 1 ? 'reading' : 'readings'}.</p>
              {inCoach === null ? (
                <>
                  <button className="primary" onClick={() => setSeat({ serviceId, coach: selected.position })}>I am in coach {selected.position}</button>
                  <p className="hint">Only people in the train can say how full it is: for their own coach and the one on each side.</p>
                </>
              ) : (
                <>
                  {inSight.includes(selected.position) ? (
                    <>
                      <p>How full is coach {selected.position} now?</p>
                      <div className="levels">
                        {LEVELS.map((name, index) => (
                          <button key={name} onClick={() => onReading(serviceId, selected.position, inCoach, index + 1)}>{name}</button>
                        ))}
                      </div>
                    </>
                  ) : <p className="warning">You cannot see this coach from yours.</p>}
                  <p className="hint">You are in coach {inCoach}, so you can report {inSight.slice(0, -1).join(', ')} and {inSight.at(-1)}. <button className="link" onClick={() => setSeat(null)}>Change my coach</button></p>
                </>
              )}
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
