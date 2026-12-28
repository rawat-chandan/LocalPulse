import { useEffect, useState } from 'react';
import { api, type Departure, type Line, type Station } from '../shared/api';
import { Icon } from '../shared/icons';
import { askToNotify, notifyAnswer } from '../shared/notify';
import { clock, mumbaiMinute } from '../shared/text';
import { WARN_BEFORE_MIN, type Reminder } from './reminder';

const NO_NOTIFICATIONS = {
  BLOCKED: 'Notifications are blocked, so you only see the warning inside LocalPulse. To get them, allow notifications for this site in your browser settings.',
  NOT_SUPPORTED: 'This browser cannot show notifications, so you only see the warning inside LocalPulse. On an iPhone, add LocalPulse to your home screen first.',
};

type Props = { line: Line; station: Station; reminder: Reminder | null; onRemind: (reminder: Reminder | null) => void };

export function LastTrains({ line, station, reminder, onRemind }: Props) {
  const [trains, setTrains] = useState<Departure[]>([]);
  const [answer, setAnswer] = useState(notifyAnswer);
  const [asking, setAsking] = useState(false);

  useEffect(() => {
    let current = true;
    setTrains([]);
    api.lastTrains(line.id, station.id).then((next) => current && setTrains(next)).catch(() => undefined);
    return () => { current = false; };
  }, [line.id, station.id]);

  if (trains.length === 0) return null;
  const isSet = (train: Departure) =>
    reminder?.lineId === line.id && reminder.stationId === station.id && reminder.destination === train.destination;

  const toggle = async (train: Departure) => {
    if (isSet(train)) return onRemind(null);
    // Asked first, because a warning that cannot reach the person is of little use.
    setAsking(true);
    setAnswer(await askToNotify());
    setAsking(false);
    onRemind({
      lineId: line.id, stationId: station.id, stationName: station.name,
      direction: train.direction, destination: train.destination, minute: train.minute,
    });
  };

  return (
    <section className="panel" aria-label="Last trains">
      <h2>Last train from {station.name}</h2>
      <ul className="last">
        {trains.map((train) => (
          <li key={train.serviceId}>
            <div>
              <b>{clock(train.minute)}</b> to {train.destination}
              {train.minute < mumbaiMinute() && <span className="meta"> Gone for today</span>}
            </div>
            <button disabled={asking} aria-pressed={isSet(train)} onClick={() => toggle(train)}>{isSet(train) ? 'Warning on' : 'Warn me'}</button>
          </li>
        ))}
      </ul>
      {asking && <p className="warning" role="status">Allow notifications, so the warning can reach you.</p>}
      {reminder && !asking && (answer === 'BLOCKED' || answer === 'NOT_SUPPORTED') && (
        <p className="warning" role="status">{NO_NOTIFICATIONS[answer]}</p>
      )}
      {reminder && !trains.some(isSet) && (
        <p className="meta">A warning is on for {reminder.stationName} to {reminder.destination}. A new one replaces it.</p>
      )}
      <p className="hint">You are warned {WARN_BEFORE_MIN} minutes before, every day, while LocalPulse is open.</p>
      <p className="warning"><b>Sample timetable.</b> Do not rely on this to get home. Check the station board.</p>
    </section>
  );
}

export function LastTrainBanner({ reminder, onClose }: { reminder: Reminder; onClose: () => void }) {
  const left = reminder.minute - mumbaiMinute();
  return (
    <section className="last-banner" role="alert">
      <Icon name="moon" />
      <p>
        <b>Last train to {reminder.destination} {left <= 0 ? 'leaves now' : `in ${left} min`}</b>
        <span>{clock(reminder.minute)} from {reminder.stationName}. Sample timetable, check the board.</span>
      </p>
      <button className="link" onClick={onClose}>Close</button>
    </section>
  );
}
