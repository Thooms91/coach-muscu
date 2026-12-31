// Service worker : l'app s'ouvre même sans réseau ; les séances se synchronisent au retour de la connexion.
const V = 'coach-v25';
const SUPA = 'https://cdn.jsdelivr.net/npm/@supabase/supabase-js@2.49.4/dist/umd/supabase.js';
const SHELL = ['./', 'index.html', 'manifest.webmanifest', 'config.js', 'icons/icon-192.png', 'icons/icon-512.png', SUPA];
self.addEventListener('install', e => { e.waitUntil(caches.open(V).then(c => c.addAll(SHELL.map(u => new Request(u, { cache: 'reload' })))).then(() => self.skipWaiting())); });
self.addEventListener('activate', e => { e.waitUntil(caches.keys().then(ks => Promise.all(ks.filter(k => k !== V).map(k => caches.delete(k)))).then(() => self.clients.claim())); });
self.addEventListener('fetch', e => {
  const r = e.request, u = new URL(r.url);
  if (r.method !== 'GET' || u.hostname.endsWith('supabase.co')) return;
  const page = r.mode === 'navigate' || (u.origin === location.origin && /\.(html|js|webmanifest)$|\/$/.test(u.pathname));
  if (page) {
    // réseau d'abord pour avoir la dernière version, cache en secours
    // no-cache : GitHub Pages laisse sinon l'ancienne page 10 min dans le cache du navigateur
    e.respondWith(fetch(r.url, { cache: 'no-cache' }).then(res => { const c = res.clone(); caches.open(V).then(x => x.put(r, c)); return res; }).catch(() => caches.match(r).then(m => m || caches.match('index.html'))));
  } else {
    // polices, icônes, bibliothèque : cache d'abord
    e.respondWith(caches.match(r).then(m => m || fetch(r).then(res => { if (res.ok || res.type === 'opaque') { const c = res.clone(); caches.open(V).then(x => x.put(r, c)); } return res; })));
  }
});
