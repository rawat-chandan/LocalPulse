import { useState, type FormEvent } from 'react';
import type { Departure, Report, ReportType, SpokenReport, Station } from '../shared/api';
import { Dialog } from '../shared/Dialog';
import { Icon, TYPE_ICON } from '../shared/icons';
import { Speak } from './Speak';
import { REPORT_TYPES, WATER_LEVELS, clock } from '../shared/text';

type Props = {
  station: Station;
  departures: Departure[];
  /** The report to correct. Without one, a new report is made. */
  editing?: Report;
  /** Moves to another station of this line. Tells whether it is on the line. */
  onStation: (id: string) => boolean;
  onClose: () => void;
  onSubmit: (body: object) => Promise<void>;
};

const TYPES = Object.keys(REPORT_TYPES) as ReportType[];
const NEEDS_TRAIN: ReportType[] = ['TRAIN_NOT_ARRIVED', 'CANCELLED'];
const DELAYS = [5, 10, 15, 20, 30, 45];

export function ReportForm({ station, departures, editing, onStation, onClose, onSubmit }: Props) {
  const [type, setType] = useState<ReportType | null>(editing?.type ?? null);
  const [serviceId, setServiceId] = useState(editing?.serviceId ?? '');
  const [platform, setPlatform] = useState(editing?.platform ? String(editing.platform) : '');
  const [delay, setDelay] = useState<number | null>(editing?.delayMinutes ?? null);
  const [water, setWater] = useState(editing?.waterLevel ?? 2);
  const [note, setNote] = useState(editing?.note ?? '');
  const [speaking, setSpeaking] = useState(false);
  const [heard, setHeard] = useState('');
  const [busy, setBusy] = useState(false);

  const fillIn = (draft: SpokenReport, text: string) => {
    const moved = !draft.stationId || onStation(draft.stationId);
    setSpeaking(false);
    setType(draft.type);
    setDelay(draft.delayMinutes);
    setPlatform(draft.platform ? String(draft.platform) : '');
    setWater(draft.waterLevel ?? 2);
    setNote(text);
    setHeard(draft.denied ? 'It sounds like there is no problem. If there is one, pick it here.'
      : !draft.type ? 'We could not tell what happened. Pick it here, your words are kept.'
      : moved ? 'Filled in from your words. Please check it.'
      : 'The station you named is not on this line. Please check the station.');
  };

  if (speaking) {
    return (
      <Dialog title="Say what is happening" onClose={onClose}>
        <Speak onDraft={fillIn} />
        <button type="button" className="link" onClick={() => setSpeaking(false)}>Pick from the list instead</button>
      </Dialog>
    );
  }

  if (!type) {
    return (
      <Dialog title={`What is happening at ${station.name}?`} onClose={onClose}>
        {heard && <p className="warning" role="status">{heard}</p>}
        <button type="button" className="mic" onClick={() => setSpeaking(true)}><Icon name="mic" /> Say it in हिंदी, मराठी or English</button>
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

  const aboutTrain = type === 'DELAY' || type === 'PLATFORM_CHANGE' || NEEDS_TRAIN.includes(type);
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
    <Dialog title={editing ? `Edit: ${REPORT_TYPES[type]}` : REPORT_TYPES[type]} onClose={onClose}>
      <form onSubmit={submit}>
        {heard && <p className="warning" role="status">{heard}</p>}
        <p className="meta">At {station.name}. {!editing && <button type="button" className="link" onClick={() => { setType(null); setHeard(''); }}>Change what happened</button>}</p>
        {aboutTrain && (
          <label>
            Train
            <select value={serviceId} required={NEEDS_TRAIN.includes(type)} onChange={(event) => setServiceId(event.target.value)}>
              <option value="">{NEEDS_TRAIN.includes(type) ? 'Pick a train' : 'All trains'}</option>
              {editing?.serviceId && editing.train && !departures.some((train) => train.serviceId === editing.serviceId) && (
                <option value={editing.serviceId}>{clock(editing.train.due)} to {editing.train.destination}</option>
              )}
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
              {(delay && !DELAYS.includes(delay) ? [...DELAYS.slice(0, 5), delay] : DELAYS).map((minutes) => (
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
          Details (optional)
          <textarea maxLength={280} rows={3} value={note} onChange={(event) => setNote(event.target.value)} />
        </label>
        <button className="primary" disabled={busy}>{editing ? 'Save changes' : busy ? 'Checking your location' : 'Send report'}</button>
        {!editing && <p className="hint">Your location is used once, to check that you are near the station. It is not saved.</p>}
      </form>
    </Dialog>
  );
}
