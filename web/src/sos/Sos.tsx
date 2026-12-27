import { useEffect, useRef, useState } from 'react';
import type { Departure, SosAlert, SosKind } from '../shared/api';
import { Dialog } from '../shared/Dialog';
import { Icon } from '../shared/icons';
import { ago, clock } from '../shared/text';

const HOLD_MS = 1500;
/** Ladies coaches in the sample 12-car layout. */
const LADIES = [2, 8, 11];

/** 139 is the railway helpline (press 1 for security). It took over the RPF number 182 in 2021. */
function Helplines({ onCall }: { onCall?: () => void }) {
  return (
    <div className="helplines">
      <a href="tel:139" onClick={onCall}><Icon name="phone" /><b>Call 139</b><span>Railway security (RPF), press 1</span></a>
      <a href="tel:112" onClick={onCall}><Icon name="phone" /><b>Call 112</b><span>Any emergency</span></a>
    </div>
  );
}

/** Has to be held, so a phone in a pocket does not call for help. */
function HoldButton({ busy, onHeld }: { busy: boolean; onHeld: () => void }) {
  const [holding, setHolding] = useState(false);
  const timer = useRef<ReturnType<typeof setTimeout>>(undefined);
  const start = () => {
    if (busy || holding) return;
    setHolding(true);
    timer.current = setTimeout(() => { setHolding(false); onHeld(); }, HOLD_MS);
  };
  const stop = () => {
    clearTimeout(timer.current);
    setHolding(false);
  };
  useEffect(() => () => clearTimeout(timer.current), []);
  return (
    <button
      type="button" className={holding ? 'hold holding' : 'hold'} disabled={busy}
      onPointerDown={start} onPointerUp={stop} onPointerLeave={stop} onPointerCancel={stop}
      onContextMenu={(event) => event.preventDefault()}
      onKeyDown={(event) => { if (event.key === 'Enter' || event.key === ' ') { event.preventDefault(); start(); } }}
      onKeyUp={stop} onBlur={stop}
    >
      <i /><span>{busy ? 'Sending' : holding ? 'Keep holding' : 'Hold to alert people nearby'}</span>
    </button>
  );
}

type DialogProps = {
  departures: Departure[];
  signedIn: boolean;
  open: boolean;
  onSignIn: () => void;
  onClose: () => void;
  onSend: (serviceId: string | null, coach: number | null) => Promise<void>;
};

export function SosDialog({ departures, signedIn, open, onSignIn, onClose, onSend }: DialogProps) {
  const [coach, setCoach] = useState<number | null>(null);
  const [serviceId, setServiceId] = useState('');
  const [busy, setBusy] = useState(false);
  const send = async () => {
    setBusy(true);
    await onSend(serviceId || null, coach);
    setBusy(false);
  };
  return (
    <Dialog title="Need help?" onClose={onClose}>
      <div className="sos-form">
        <Helplines />
        <p className="warning"><b>LocalPulse does not contact the police.</b> It only alerts people nearby who have the app open. Call first if you can.</p>
        {open && <p>Your alert is already on.</p>}
        {!open && !signedIn && <button className="primary" onClick={onSignIn}>Sign in to alert people nearby</button>}
        {!open && signedIn && (
          <>
            <fieldset>
              <legend>Ladies coach, if you know it</legend>
              <div className="chips three">
                {LADIES.map((number) => (
                  <button key={number} type="button" aria-pressed={coach === number}
                    onClick={() => setCoach(coach === number ? null : number)}>Coach {number}</button>
                ))}
              </div>
            </fieldset>
            <label className="field">
              Train, if you know it
              <select value={serviceId} onChange={(event) => setServiceId(event.target.value)}>
                <option value="">Not sure</option>
                {departures.map((train) => (
                  <option key={train.serviceId} value={train.serviceId}>{clock(train.minute)} to {train.destination}</option>
                ))}
              </select>
            </label>
            <HoldButton busy={busy} onHeld={send} />
            <p className="hint">They see the nearest station, the coach and the train. They never see your name, number or exact location.</p>
          </>
        )}
      </div>
    </Dialog>
  );
}

function where(alert: SosAlert) {
  const coach = alert.coach && `${alert.coachKind === 'LADIES' ? 'Ladies coach' : 'Coach'} ${alert.coach}`;
  return [coach, alert.destination && `train to ${alert.destination}`].filter(Boolean).join(', ');
}

type BannerProps = {
  alerts: SosAlert[];
  nameOf: (stationId: string) => string;
  moderator: boolean;
  onRespond: (id: string, kind: SosKind) => void;
  onEnd: (id: string) => void;
};

export function SosBanner({ alerts, nameOf, moderator, onRespond, onEnd }: BannerProps) {
  const seen = useRef(new Set<string>());
  useEffect(() => {
    const fresh = alerts.filter((alert) => !alert.mine && !seen.current.has(alert.id));
    fresh.forEach((alert) => seen.current.add(alert.id));
    if (fresh.length > 0) navigator.vibrate?.([300, 150, 300]);
  }, [alerts]);

  return (
    <div role="alert">
      {alerts.map((alert) => (
        <section key={alert.id} className="sos">
          <h2>{alert.mine ? 'Your alert is on' : `Someone needs help near ${nameOf(alert.stationId)}`}</h2>
          <p>{[where(alert), ago(alert.createdAt)].filter(Boolean).join(', ')}</p>
          <p><b>{alert.coming}</b> coming to help, <b>{alert.called}</b> called 139</p>
          {alert.mine ? (
            <>
              <Helplines />
              <button className="safe" onClick={() => onEnd(alert.id)}>I am safe, end the alert</button>
            </>
          ) : (
            <>
              <div className="sos-actions">
                <button disabled={alert.iAmComing} onClick={() => onRespond(alert.id, 'COMING')}>
                  {alert.iAmComing ? 'You said you are coming' : 'I am coming'}
                </button>
                <a href="tel:139" onClick={() => onRespond(alert.id, 'CALLED')}>Call 139 for them</a>
              </div>
              <p>Stay safe yourself. Go with others if you can.</p>
              {moderator && <button className="safe" onClick={() => onEnd(alert.id)}>End as moderator</button>}
            </>
          )}
        </section>
      ))}
    </div>
  );
}
