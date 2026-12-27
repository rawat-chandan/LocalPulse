import { useCallback, useEffect, useState } from 'react';
import { askToNotify, notify } from '../shared/notify';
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
        void notify(`Last train to ${reminder.destination} at ${clock(reminder.minute)}`,
          `From ${reminder.stationName}. Sample timetable, check the station board.`, 'last-train');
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
    if (next) askToNotify();
  }, []);

  const dismiss = useCallback(() => {
    localStorage.setItem(CLOSED, mumbaiDay());
    setDue(false);
  }, []);

  return { reminder, due: due ? reminder : null, set, dismiss };
}
