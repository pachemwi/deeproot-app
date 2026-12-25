// The service worker: lets the app open and run with no internet.
// The build (vite.config.ts) fills in VERSION and SHELL, the list of the app's own files.
//  - The app's own files (pages, code, fonts, icons) are saved when it is installed or updated.
//  - The Bible data is saved into "deeproot-data" by the page (src/offline.ts) and served from there;
//    anything read before that is saved too, the first time it is fetched.
const VERSION = '__VERSION__';
const SHELL = __SHELL__;
const SHELL_CACHE = `deeproot-shell-${VERSION}`;
const DATA_CACHE = 'deeproot-data';

// The start page is saved as "./" rather than "index.html": some hosts (Cloudflare) redirect
// index.html to "/", and Safari refuses to open a saved page that came through a redirect.
const START = './';
const URLS = SHELL.map(file => (file === 'index.html' ? START : file));

self.addEventListener('install', event => {
  event.waitUntil((async () => {
    const cache = await caches.open(SHELL_CACHE);
    await Promise.all(URLS.map(async url => {
      const response = await fetch(url, { cache: 'reload' });
      if (!response.ok) throw new Error(`Could not save ${url}`);
      // A copy that does not remember any redirect, so Safari will serve it.
      const clean = response.redirected
        ? new Response(await response.blob(), { status: 200, headers: response.headers })
        : response;
      await cache.put(url, clean);
    }));
    await self.skipWaiting();
  })());
});

self.addEventListener('activate', event => {
  event.waitUntil((async () => {
    for (const name of await caches.keys()) {
      if (name.startsWith('deeproot-shell-') && name !== SHELL_CACHE) await caches.delete(name);
    }
    await self.clients.claim();
  })());
});

self.addEventListener('fetch', event => {
  const request = event.request;
  if (request.method !== 'GET') return;
  const url = new URL(request.url);
  if (url.origin !== self.location.origin) return;

  // The visitor counter's pages (/api/...) are not part of the app: always ask the server.
  const scopePath = new URL(self.registration.scope).pathname;
  if (url.pathname.startsWith(scopePath + 'api/')) return;

  // Opening the app: the saved page, so it starts even without internet.
  if (request.mode === 'navigate') {
    event.respondWith((async () => {
      const cache = await caches.open(SHELL_CACHE);
      return (await cache.match(START)) ?? fetch(request);
    })());
    return;
  }

  const scope = new URL(self.registration.scope);
  const path = url.pathname.slice(scope.pathname.length);

  // The list of data files is checked online first, so updates are noticed.
  if (path === 'data/files.json') {
    event.respondWith(fetch(request).catch(async () => (await caches.match(request)) ?? Response.error()));
    return;
  }

  if (path.startsWith('data/')) {
    event.respondWith((async () => {
      const cache = await caches.open(DATA_CACHE);
      // When the page is saving a newer copy it asks for a fresh one ("reload").
      const fresh = request.cache === 'reload' || request.cache === 'no-store';
      const saved = fresh ? null : await cache.match(request, { ignoreSearch: true });
      if (saved) return saved;
      const response = await fetch(request);
      if (response.ok) cache.put(request, response.clone());
      return response;
    })());
    return;
  }

  // The app's own files.
  event.respondWith((async () => (await caches.match(request, { ignoreSearch: true })) ?? fetch(request))());
});
