import { useState, type FormEvent } from 'react';
import type { Departure, ReportType, Station } from '../shared/api';
import { Dialog } from '../shared/Dialog';
import { Icon, TYPE_ICON } from '../shared/icons';
import { REPORT_TYPES, WATER_LEVELS, clock } from '../shared/text';

type Props = {
  station: Station;
  departures: Departure[];
  onClose: () => void;
  onSubmit: (body: object) => Promise<void>;
};

const TYPES = Object.keys(REPORT_TYPES) as ReportType[];
const NEEDS_TRAIN: ReportType[] = ['TRAIN_NOT_ARRIVED', 'CANCELLED'];
const DELAYS = [5, 10, 15, 20, 30, 45];

export function ReportForm({ station, departures, onClose, onSubmit }: Props) {
  const [type, setType] = useState<ReportType | null>(null);
  const [serviceId, setServiceId] = useState('');
  const [platform, setPlatform] = useState('');
  const [delay, setDelay] = useState<number | null>(null);
  const [water, setWater] = useState(2);
  const [note, setNote] = useState('');
  const [busy, setBusy] = useState(false);

  if (!type) {
    return (
      <Dialog title={`What is happening at ${station.name}?`} onClose={onClose}>
        <div className="types">
          {TYPES.map((id) => (
            <button key={id} type="button" onClick={() => setType(id)}>
              <Icon name={TYPE_ICON[id]} />
              {REPORT_TYPES[id]}
            </button>
          ))}
        </div>
      </Dialog>
    );
  }

  const aboutTrain = type === 'DELAY' || NEEDS_TRAIN.includes(type);
  const aboutPlatform = type === 'PLATFORM_ISSUE' || type === 'PLATFORM_CHANGE';

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    setBusy(true);
    await onSubmit({
      type,
      serviceId: aboutTrain && serviceId ? serviceId : null,
      platform: aboutPlatform && platform ? Number(platform) : null,
      delayMinutes: type === 'DELAY' ? delay : null,
      waterLevel: type === 'WATERLOGGING' ? water : null,
      note: note || null,
    });
    setBusy(false);
  };

  return (
    <Dialog title={REPORT_TYPES[type]} onClose={onClose}>
      <form onSubmit={submit}>
        <p className="meta">At {station.name}. <button type="button" className="link" onClick={() => setType(null)}>Change what happened</button></p>
        {aboutTrain && (
          <label>
            Train
            <select value={serviceId} required={NEEDS_TRAIN.includes(type)} onChange={(event) => setServiceId(event.target.value)}>
              <option value="">{NEEDS_TRAIN.includes(type) ? 'Pick a train' : 'All trains'}</option>
              {departures.map((train) => (
                <option key={train.serviceId} value={train.serviceId}>{clock(train.minute)} to {train.destination}</option>
              ))}
            </select>
          </label>
        )}
        {type === 'DELAY' && (
          <fieldset>
            <legend>How late, in minutes?</legend>
            <div className="chips">
              {DELAYS.map((minutes) => (
                <button key={minutes} type="button" aria-pressed={delay === minutes}
                  onClick={() => setDelay(delay === minutes ? null : minutes)}>{minutes}</button>
              ))}
            </div>
          </fieldset>
        )}
        {type === 'WATERLOGGING' && (
          <fieldset>
            <legend>How bad is it?</legend>
            <div className="chips stack">
              {WATER_LEVELS.map((name, index) => (
                <button key={name} type="button" aria-pressed={water === index + 1} onClick={() => setWater(index + 1)}>{name}</button>
              ))}
            </div>
            <p className="hint">Look from the platform. Do not go near the water.</p>
          </fieldset>
        )}
        {aboutPlatform && (
          <label>
            {type === 'PLATFORM_CHANGE' ? 'New platform' : 'Platform'}
            <input type="number" inputMode="numeric" min="1" max="20" required value={platform} onChange={(event) => setPlatform(event.target.value)} />
          </label>
        )}
        <label>
          Details, optional
          <textarea maxLength={280} rows={3} value={note} onChange={(event) => setNote(event.target.value)} />
        </label>
        <button className="primary" disabled={busy}>{busy ? 'Checking your location' : 'Send report'}</button>
        <p className="hint">Your location is used once, to check that you are near the station. It is not saved.</p>
      </form>
    </Dialog>
  );
}
