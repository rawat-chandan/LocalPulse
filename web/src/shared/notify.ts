/** Shows a notification if the person allowed it. The page always shows the same thing, so failing is fine. */
export async function notify(title: string, body: string, tag: string) {
  if (!('Notification' in window) || Notification.permission !== 'granted') return;
  try {
    // Android only allows it through a service worker.
    const worker = await navigator.serviceWorker?.getRegistration();
    if (worker) await worker.showNotification(title, { body, tag });
    else new Notification(title, { body, tag });
  } catch {
    // Not supported here.
  }
}

export type NotifyAnswer = 'ALLOWED' | 'BLOCKED' | 'NOT_SUPPORTED';

/** What the person said earlier, or null when they have not been asked. */
export function notifyAnswer(): NotifyAnswer | null {
  if (!('Notification' in window)) return 'NOT_SUPPORTED';
  if (Notification.permission === 'default') return null;
  return Notification.permission === 'granted' ? 'ALLOWED' : 'BLOCKED';
}

/** Call on a tap. Browsers ignore the question at any other time. Closing the question counts as a no. */
export async function askToNotify(): Promise<NotifyAnswer> {
  const known = notifyAnswer();
  if (known) return known;
  return (await Notification.requestPermission()) === 'granted' ? 'ALLOWED' : 'BLOCKED';
}
