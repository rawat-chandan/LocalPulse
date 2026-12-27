import { useState, type FormEvent } from 'react';
import type { Departure, ReportType, Station } from './api';
import { Dialog } from './Dialog';
import { REPORT_TYPES, clock } from './text';

type Props = {
  station: Station;
  departures: Departure[];
  onClose: () => void;
  onSubmit: (body: object) => Promise<void>;
};

const NEEDS_TRAIN: ReportType[] = ['TRAIN_NOT_ARRIVED', 'CANCELLED'];

export function ReportForm({ station, departures, onClose, onSubmit }: Props) {
  const [type, setType] = useState<ReportType>('DELAY');
  const [serviceId, setServiceId] = useState('');
  const [platform, setPlatform] = useState('');
  const [delay, setDelay] = useState('');
  const [note, setNote] = useState('');
  const [busy, setBusy] = useState(false);

  const aboutTrain = type === 'DELAY' || NEEDS_TRAIN.includes(type);
  const aboutPlatform = type === 'PLATFORM_ISSUE' || type === 'PLATFORM_CHANGE';

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    setBusy(true);
    await onSubmit({
      type,
      serviceId: aboutTrain && serviceId ? serviceId : null,
      platform: aboutPlatform && platform ? Number(platform) : null,
      delayMinutes: type === 'DELAY' && delay ? Number(delay) : null,
      note: note || null,
    });
    setBusy(false);
  };

  return (
    <Dialog title={`Report at ${station.name}`} onClose={onClose}>
      <form onSubmit={submit}>
        <label>
          What is happening?
          <select value={type} onChange={(event) => setType(event.target.value as ReportType)}>
            {Object.entries(REPORT_TYPES).map(([id, name]) => <option key={id} value={id}>{name}</option>)}
          </select>
        </label>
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
          <label>
            Minutes late
            <input type="number" min="1" max="240" value={delay} onChange={(event) => setDelay(event.target.value)} />
          </label>
        )}
        {aboutPlatform && (
          <label>
            Platform
            <input type="number" min="1" max="20" required value={platform} onChange={(event) => setPlatform(event.target.value)} />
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
