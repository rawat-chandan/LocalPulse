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

/** Call on a tap. Browsers ignore the question at any other time. */
export function askToNotify() {
  if ('Notification' in window && Notification.permission === 'default') void Notification.requestPermission();
}
