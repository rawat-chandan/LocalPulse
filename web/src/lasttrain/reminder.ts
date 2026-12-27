import { useCallback, useEffect, useState } from 'react';
import { clock, mumbaiDay, mumbaiMinute } from '../shared/text';

export const WARN_BEFORE_MIN = 20;

/** One reminder, kept on the phone. The server never learns when somebody goes home. */
export type Reminder = { lineId: string; stationId: string; stationName: string; direction: 'UP' | 'DOWN'; destination: string; minute: number };

const KEY = 'localpulse.lastTrain';
/** The day it was last closed, so it does not come back until the next evening. */
const CLOSED = 'localpulse.lastTrain.closed';
const NOTIFIED = 'localpulse.lastTrain.notified';

function read(): Reminder | null {
  try {
    return JSON.parse(localStorage.getItem(KEY) ?? 'null');
  } catch {
    return null;
  }
}

function notify(reminder: Reminder) {
  if (!('Notification' in window) || Notification.permission !== 'granted') return;
  try {
    new Notification(`Last train to ${reminder.destination} at ${clock(reminder.minute)}`, {
      body: `From ${reminder.stationName}. Sample timetable, check the station board.`, tag: 'last-train',
    });
  } catch {
    // Chrome on Android refuses this outside a service worker. The banner is still there.
  }
}

export function useLastTrain() {
  const [reminder, setReminder] = useState(read);
  const [due, setDue] = useState(false);

  useEffect(() => {
    if (!reminder) return setDue(false);
    const check = () => {
      const left = reminder.minute - mumbaiMinute();
      const now = left >= 0 && left <= WARN_BEFORE_MIN && localStorage.getItem(CLOSED) !== mumbaiDay();
      setDue(now);
      if (now && localStorage.getItem(NOTIFIED) !== mumbaiDay()) {
        localStorage.setItem(NOTIFIED, mumbaiDay());
        notify(reminder);
      }
    };
    check();
    const timer = setInterval(check, 20_000);
    return () => clearInterval(timer);
  }, [reminder]);

  const set = useCallback((next: Reminder | null) => {
    if (next) localStorage.setItem(KEY, JSON.stringify(next));
    else localStorage.removeItem(KEY);
    localStorage.removeItem(CLOSED);
    localStorage.removeItem(NOTIFIED);
    setReminder(next);
    // Asked here, on a tap, because browsers ignore the question at any other time.
    if (next && 'Notification' in window && Notification.permission === 'default') void Notification.requestPermission();
  }, []);

  const dismiss = useCallback(() => {
    localStorage.setItem(CLOSED, mumbaiDay());
    setDue(false);
  }, []);

  return { reminder, due: due ? reminder : null, set, dismiss };
}
