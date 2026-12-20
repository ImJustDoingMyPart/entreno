// Service worker mínimo: la app funciona sin conexión. La página va primero a la red (para tomar
// la versión nueva apenas haya) y cae al caché si no hay red; los assets del build llevan hash en el
// nombre, así que van primero al caché.
// v2: la página que se sirve sin red es la última que llegó de la red. En v1 era el index.html del
// install y nunca se pisaba, así que sin red el celular mostraba para siempre la primera versión.
const CACHE = 'entreno-v2';

self.addEventListener('install', (e) => {
  e.waitUntil(caches.open(CACHE).then((c) => c.addAll(['./', './index.html', './manifest.webmanifest', './icono.svg'])));
  self.skipWaiting();
});

self.addEventListener('activate', (e) => {
  e.waitUntil(
    caches.keys().then((ks) => Promise.all(ks.filter((k) => k !== CACHE).map((k) => caches.delete(k)))).then(() => self.clients.claim()),
  );
});

self.addEventListener('fetch', (e) => {
  const req = e.request;
  if (req.method !== 'GET' || new URL(req.url).origin !== location.origin) return;
  const guardar = (res) => {
    if (res.ok) {
      const copia = res.clone();
      caches.open(CACHE).then((c) => c.put(req, copia));
    }
    return res;
  };
  if (req.mode === 'navigate') {
    e.respondWith(
      fetch(req)
        .then((res) => {
          if (res.ok) {
            const copia = res.clone();
            caches.open(CACHE).then((c) => c.put('./index.html', copia));
          }
          return res;
        })
        .catch(() => caches.match('./index.html')),
    );
    return;
  }
  e.respondWith(caches.match(req).then((hit) => hit ?? fetch(req).then(guardar)));
});

// Toque en el recordatorio de la serie pendiente (src/lib/aviso.ts): si la app está abierta, se la
// trae al frente y se le pide ir al play; si no, se abre (con una sesión abierta, arranca en el play).
self.addEventListener('notificationclick', (e) => {
  e.notification.close();
  e.waitUntil(
    self.clients.matchAll({ type: 'window', includeUncontrolled: true }).then((cs) => {
      const c = cs[0];
      if (!c) return self.clients.openWindow('./');
      c.postMessage({ ir: 'play' });
      return c.focus();
    }),
  );
});
