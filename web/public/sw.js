// Keeps the app and the last updates on the phone. The network always comes first, so nobody sees old news while online.
const SHELL = 'localpulse-shell-1';
const DATA = 'localpulse-data-1';

// Answers about the signed-in person or about somebody in danger are never stored.
const PRIVATE = [/\/api\/me/, /\/api\/sos/, /\/api\/lost\/[^/]+\/chats/, /\/api\/stream/, /\/api\/auth/];

// Hosts often answer with "Vary: Origin". It would hide a saved file from the same page.
const SAME_URL = { ignoreVary: true };

self.addEventListener('install', () => self.skipWaiting());

self.addEventListener('activate', (event) => {
  event.waitUntil((async () => {
    for (const name of await caches.keys()) {
      if (name.startsWith('localpulse-') && name !== SHELL && name !== DATA) await caches.delete(name);
    }
    await self.clients.claim();
  })());
});

self.addEventListener('message', (event) => {
  if (event.data === 'forget') event.waitUntil(caches.delete(DATA));
});

self.addEventListener('notificationclick', (event) => {
  event.notification.close();
  event.waitUntil((async () => {
    const [open] = await self.clients.matchAll({ type: 'window' });
    return open ? open.focus() : self.clients.openWindow('./');
  })());
});

async function networkFirst(request, cacheName, key) {
  const cache = await caches.open(cacheName);
  try {
    const response = await fetch(request);
    if (response.ok) await cache.put(key, response.clone());
    return response;
  } catch (error) {
    const saved = await cache.match(key, SAME_URL);
    if (!saved) throw error;
    // Tells the page that this is not live.
    const headers = new Headers(saved.headers);
    headers.set('X-Saved', '1');
    return new Response(saved.body, { status: saved.status, headers });
  }
}

/** Built files have a hash in their name and never change. */
async function cacheFirst(request) {
  const cache = await caches.open(SHELL);
  const saved = await cache.match(request, SAME_URL);
  if (saved) return saved;
  const response = await fetch(request);
  if (response.ok) await cache.put(request, response.clone());
  return response;
}

self.addEventListener('fetch', (event) => {
  const { request } = event;
  if (request.method !== 'GET') return;
  const url = new URL(request.url);
  if (url.pathname.startsWith('/api/')) {
    if (!PRIVATE.some((path) => path.test(url.pathname))) event.respondWith(networkFirst(request, DATA, url.href));
  } else if (url.origin === self.location.origin) {
    event.respondWith(request.mode === 'navigate' ? networkFirst(request, SHELL, 'page') : cacheFirst(request));
  }
});
