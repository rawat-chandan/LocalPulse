import { useCallback, useEffect, useState } from 'react';
import { ApiError, api, session } from '../shared/api';

/** A report made without network. It waits on the phone. */
export type Waiting = { id: string; body: object; madeAt: string };

const KEY = 'localpulse.outbox';
const MOST = 10;

function read(): Waiting[] {
  try {
    return JSON.parse(localStorage.getItem(KEY) ?? '[]');
  } catch {
    return [];
  }
}

const write = (items: Waiting[]) => localStorage.setItem(KEY, JSON.stringify(items));

let sending = false;

/**
 * Sending twice is safe: the server counts one answer per person and report. So a report whose answer got lost on the
 * way back is simply sent again.
 */
async function sendAll(tell: (message: string) => void): Promise<boolean> {
  if (sending || !session.get()) return false;
  sending = true;
  let sent = 0;
  let problem = '';
  try {
    for (const item of read()) {
      try {
        await api.submit({ ...item.body, madeAt: item.madeAt });
        sent++;
      } catch (error) {
        // No network, signed out, too many at once, or the server is down: keep it for later.
        if (!(error instanceof ApiError) || error.status === 401 || error.status === 429 || error.status >= 500) break;
        problem = `A saved report was not accepted: ${error.message}`;
      }
      write(read().filter((other) => other.id !== item.id));
    }
  } finally {
    sending = false;
  }
  if (problem) tell(problem);
  else if (sent > 0) tell(sent === 1 ? 'Back online. Your saved report was sent.' : `Back online. Your ${sent} saved reports were sent.`);
  return sent > 0 || problem !== '';
}

export function useOutbox(tell: (message: string) => void, onSent: () => void) {
  const [waiting, setWaiting] = useState(() => read().length);

  const flush = useCallback(async () => {
    if (read().length === 0) return;
    const changed = await sendAll(tell);
    setWaiting(read().length);
    if (changed) onSent();
  }, [tell, onSent]);

  useEffect(() => {
    void flush();
    // The browser's own signal comes first. The timer helps where the signal is wrong, as on station Wi-Fi.
    window.addEventListener('online', flush);
    const timer = setInterval(flush, 30_000);
    return () => {
      window.removeEventListener('online', flush);
      clearInterval(timer);
    };
  }, [flush]);

  const save = useCallback((body: object) => {
    const items = read();
    if (items.length >= MOST) return false;
    write([...items, { id: crypto.randomUUID?.() ?? String(Math.random()), body, madeAt: new Date().toISOString() }]);
    setWaiting(items.length + 1);
    return true;
  }, []);

  return { waiting, save };
}
