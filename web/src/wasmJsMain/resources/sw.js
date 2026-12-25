/*
 * Offline-Start. scripts/build_pwa.py trägt Version und Dateiliste ein. Eine neue Version wird vollständig geladen, bevor sie gilt,
 * boot.js schaltet sie beim nächsten Start der App frei. Nutzerdaten liegen nicht in diesem Cache.
 */
const VERSION = '__VERSION__';
const FILES = [/*__FILES__*/];
const PREFIX = 'stickpump-app-';

self.addEventListener('install', (event) => {
  event.waitUntil((async () => {
    const cache = await caches.open(PREFIX + VERSION);
    try {
      await cache.addAll(FILES.map((file) => new Request(file, { cache: 'no-cache' })));
    } catch (e) {
      await caches.delete(PREFIX + VERSION);
      throw e;
    }
  })());
});

self.addEventListener('activate', (event) => {
  event.waitUntil((async () => {
    for (const name of await caches.keys()) if (name.startsWith(PREFIX) && name !== PREFIX + VERSION) await caches.delete(name);
    await self.clients.claim();
  })());
});

self.addEventListener('message', (event) => { if (event.data === 'activate') self.skipWaiting(); });

self.addEventListener('fetch', (event) => {
  const url = new URL(event.request.url);
  if (event.request.method !== 'GET' || url.origin !== location.origin) return;
  if (url.pathname.endsWith('/version.json') || url.pathname.endsWith('/foods.bin')) return;
  event.respondWith((async () => {
    const cache = await caches.open(PREFIX + VERSION);
    const hit = await cache.match(event.request.mode === 'navigate' ? './' : event.request, { ignoreSearch: true });
    return hit ?? fetch(event.request);
  })());
});

// Tipp auf die Trainings-Mitteilung: bestehendes Fenster nach vorn, sonst die App öffnen.
self.addEventListener('notificationclick', (event) => {
  event.notification.close();
  event.waitUntil((async () => {
    const windows = await self.clients.matchAll({ type: 'window', includeUncontrolled: true });
    if (windows.length) return windows[0].focus();
    return self.clients.openWindow('./');
  })());
});
