import { useSyncExternalStore } from 'react';

/** Null while the app gets live answers. Otherwise when the shown data was saved, or 'unknown'. */
let savedAt: string | null = null;
const listeners = new Set<() => void>();

function set(next: string | null) {
  if (next === savedAt) return;
  savedAt = next;
  listeners.forEach((listener) => listener());
}

/** Called for every answer. The service worker marks the ones it had to take from the phone. */
export function sawAnswer(response: Response) {
  if (!response.headers.has('X-Saved')) return set(null);
  const date = response.headers.get('Date');
  // The oldest one is the honest one to show.
  if (date && (savedAt === null || savedAt === 'unknown' || Date.parse(date) < Date.parse(savedAt))) set(date);
  else if (savedAt === null) set('unknown');
}

export function sawNoNetwork() {
  if (savedAt === null) set('unknown');
}

export const useSavedAt = () =>
  useSyncExternalStore((listener) => { listeners.add(listener); return () => listeners.delete(listener); }, () => savedAt);

const PRIVATE = /\/api\/(stream|me|sos|auth|lost\/[^/]+\/chats)/;
const SETTLED_MS = 3000;

/**
 * On a first visit the page loads before the worker is in charge, so the worker sees only part of it. Once things have
 * settled, whatever is missing is fetched again, this time through the worker.
 */
async function saveWhatIsMissing() {
  const loaded = performance.getEntriesByType('resource').map((entry) => entry.name).filter((name) => !PRIVATE.test(name));
  for (const url of new Set(loaded)) {
    if (!(await caches.match(url, { ignoreVary: true }))) await fetch(url).catch(() => undefined);
  }
  const shell = await caches.open('localpulse-shell-1');
  if (!(await shell.match('page'))) {
    const page = await fetch(document.baseURI);
    if (page.ok) await shell.put('page', page);
  }
}

/** Only in the built app. While developing, saved files would hide changes. */
export async function startOffline() {
  if (!import.meta.env.PROD || !('serviceWorker' in navigator)) return;
  try {
    await navigator.serviceWorker.register(`${import.meta.env.BASE_URL}sw.js`);
    await navigator.serviceWorker.ready;
    setTimeout(() => void saveWhatIsMissing().catch(() => undefined), SETTLED_MS);
  } catch {
    // The app works without it, only not offline.
  }
}

/** On sign-out, so the next person on this phone does not see what the last one answered. */
export const forgetSaved = () => navigator.serviceWorker?.controller?.postMessage('forget');
