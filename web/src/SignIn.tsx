import { useState, type FormEvent } from 'react';
import { ApiError, api, session } from './api';
import { Dialog } from './Dialog';

export function SignIn({ onClose, onDone }: { onClose: () => void; onDone: () => void }) {
  const [phone, setPhone] = useState('');
  const [code, setCode] = useState('');
  const [sent, setSent] = useState(false);
  const [demoCode, setDemoCode] = useState<string>();
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    setBusy(true);
    setError('');
    try {
      const number = `+91${phone}`;
      if (!sent) {
        setDemoCode((await api.requestOtp(number)).demoCode);
        setSent(true);
      } else {
        session.set((await api.verifyOtp(number, code)).token);
        onDone();
      }
    } catch (problem) {
      setError(problem instanceof ApiError ? problem.message : 'Cannot reach LocalPulse.');
    } finally {
      setBusy(false);
    }
  };

  return (
    <Dialog title="Sign in" onClose={onClose}>
      <form onSubmit={submit}>
        {!sent ? (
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
        ) : (
          <label>
            6-digit code sent to +91 {phone}
            <input
              key="code" autoFocus required inputMode="numeric" autoComplete="one-time-code" pattern="[0-9]{6}"
              title="6 digits" value={code}
              onChange={(event) => setCode(event.target.value.replace(/\D/g, '').slice(0, 6))}
            />
          </label>
        )}
        {demoCode && <p className="hint">Demo mode sends no SMS. Your code is <b>{demoCode}</b>.</p>}
        {error && <p className="error" role="alert">{error}</p>}
        <button className="primary" disabled={busy}>{sent ? 'Sign in' : 'Send code'}</button>
        <p className="hint">Your number is stored only as a one-way hash. Other commuters never see it.</p>
      </form>
    </Dialog>
  );
}
