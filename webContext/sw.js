/* KIFT PWA Service Worker：仅缓存静态界面资源，不缓存任何 .ajax/.do/api 数据请求 */
const CACHE = 'kift-shell-v20261224g';
const SHELL = [
  '/home.html', '/prv/login.html', '/prv/signup.html', '/share.html',
  '/css/cloud.css', '/css/site.css', '/css/auth.css', '/css/extras.css', '/css/admin.css',
  '/js/site.js', '/js/theme.js', '/js/cloud.js', '/js/login.js', '/js/signup.js', '/js/admin.js', '/js/extras.js', '/js/share.js',
  '/manifest.webmanifest'
];

self.addEventListener('install', function (e) {
  self.skipWaiting();
  e.waitUntil(caches.open(CACHE).then(function (c) {
    return Promise.all(SHELL.map(function (u) { return c.add(new Request(u, { cache: 'reload' })).catch(function () {}); }));
  }));
});

self.addEventListener('activate', function (e) {
  e.waitUntil(caches.keys().then(function (keys) {
    return Promise.all(keys.filter(function (k) { return k !== CACHE; }).map(function (k) { return caches.delete(k); }));
  }).then(function () { return self.clients.claim(); }));
});

self.addEventListener('fetch', function (e) {
  var req = e.request;
  if (req.method !== 'GET') return;
  var url = new URL(req.url);
  if (url.origin !== location.origin) return;
  var p = url.pathname;
  // 接口与动态下载一律走网络，不缓存
  if (p.indexOf('/homeController/') === 0 || p.indexOf('/adminApi/') === 0 || p.indexOf('/shareApi/') === 0
      || p.indexOf('/api/') === 0 || p.indexOf('/admin/') === 0 || /\.(do|ajax)$/.test(p)) {
    return;
  }
  // 页面导航：网络优先，离线回退缓存
  if (req.mode === 'navigate') {
    e.respondWith(fetch(req).then(function (res) {
      var copy = res.clone();
      caches.open(CACHE).then(function (c) { c.put(req, copy).catch(function () {}); });
      return res;
    }).catch(function () {
      return caches.match(req).then(function (m) { return m || caches.match('/home.html'); });
    }));
    return;
  }
  // 静态资源：缓存优先并后台更新
  if (/\.(css|js|png|jpg|jpeg|webp|svg|woff2?)$/.test(p)) {
    e.respondWith(caches.match(req).then(function (hit) {
      var net = fetch(req).then(function (res) {
        if (res && res.ok) {
          var copy = res.clone();
          caches.open(CACHE).then(function (c) { c.put(req, copy).catch(function () {}); });
        }
        return res;
      }).catch(function () { return hit; });
      return hit || net;
    }));
  }
});
