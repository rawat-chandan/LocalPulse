import { useEffect, useRef, useState, type FormEvent } from 'react';
import { ApiError, api, session } from '../shared/api';
import { Dialog } from '../shared/Dialog';

const RESEND_AFTER = 30;

export function SignIn({ guests, onClose, onDone }: { guests: boolean; onClose: () => void; onDone: () => void }) {
  const [phone, setPhone] = useState('');
  const [code, setCode] = useState('');
  const [sent, setSent] = useState(false);
  const [demoCode, setDemoCode] = useState<string>();
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const [wait, setWait] = useState(0);
  const codeInput = useRef<HTMLInputElement>(null);

  useEffect(() => {
    if (wait === 0) return;
    const timer = setTimeout(() => setWait(wait - 1), 1000);
    return () => clearTimeout(timer);
  }, [wait]);

  const run = async (action: () => Promise<void>) => {
    setBusy(true);
    setError('');
    try {
      await action();
    } catch (problem) {
      setError(problem instanceof ApiError ? problem.message : 'Cannot reach LocalPulse.');
    } finally {
      setBusy(false);
    }
  };

  const send = () => run(async () => {
    setDemoCode((await api.requestOtp(`+91${phone}`)).demoCode);
    setCode('');
    setSent(true);
    setWait(RESEND_AFTER);
    codeInput.current?.focus();
  });

  const verify = (value: string) => run(async () => {
    try {
      session.set((await api.verifyOtp(`+91${phone}`, value)).token);
    } catch (problem) {
      setCode('');
      throw problem;
    }
    onDone();
  });

  if (guests) {
    return (
      <Dialog title="Try LocalPulse" onClose={onClose}>
        <p>This is a public demo with made-up reports. No phone number is needed.</p>
        <p className="meta">You get a new account. New accounts count for almost nothing until they have been right a few times, and that is the point: open "Why?" on your report to see it.</p>
        {error && <p className="error" role="alert">{error}</p>}
        <button className="primary" autoFocus disabled={busy} onClick={() => run(async () => {
          session.set((await api.guest()).token);
          onDone();
        })}>{busy ? 'One moment' : 'Continue as a guest'}</button>
        <p className="hint">Do not write anything private. Everything is deleted every two hours.</p>
      </Dialog>
    );
  }

  const submit = (event: FormEvent) => {
    event.preventDefault();
    if (!busy) (sent ? verify(code) : send());
  };

  return (
    <Dialog title={sent ? 'Enter the code' : 'Sign in or sign up'} onClose={onClose}>
      <form onSubmit={submit}>
        {!sent ? (
          <>
            <p className="meta">One step for both. A new number gets a new account.</p>
            <label>
              Mobile number
              <span className="phone">
                <span>+91</span>
                <input
                  key="phone" autoFocus required inputMode="numeric" autoComplete="tel-national" pattern="[6-9][0-9]{9}"
                  title="10-digit Indian mobile number" value={phone}
                  onChange={(event) => setPhone(event.target.value.replace(/\D/g, '').slice(0, 10))}
                />
              </span>
            </label>
          </>
        ) : (
          <>
            <p className="meta">
              For +91 {phone}. <button type="button" className="link" onClick={() => { setSent(false); setError(''); }}>Change number</button>
            </p>
            <label className="code">
              <span className="sr">6-digit code</span>
              <input
                key="code" ref={codeInput} autoFocus required inputMode="numeric" autoComplete="one-time-code"
                pattern="[0-9]{6}" title="6 digits" value={code} readOnly={busy}
                onChange={(event) => {
                  const next = event.target.value.replace(/\D/g, '').slice(0, 6);
                  setCode(next);
                  if (next.length === 6) verify(next);
                }}
              />
              <span className="boxes" aria-hidden="true">
                {Array.from({ length: 6 }, (_, index) => (
                  <i key={index} className={index === Math.min(code.length, 5) ? 'next' : ''}>{code[index]}</i>
                ))}
              </span>
            </label>
          </>
        )}
        {sent && demoCode && <p className="warning">Demo mode sends no SMS. Your code is <b>{demoCode}</b>.</p>}
        {error && <p className="error" role="alert">{error}</p>}
        <button className="primary" disabled={busy}>{busy ? 'One moment' : sent ? 'Continue' : 'Send code'}</button>
        {sent && (
          <button type="button" className="link" disabled={busy || wait > 0} onClick={send}>
            {wait > 0 ? `Send a new code in ${wait} s` : 'Send a new code'}
          </button>
        )}
        <p className="hint">Your number is stored only as a one-way hash. Other commuters never see it.</p>
      </form>
    </Dialog>
  );
}
