/* KIFT 主题与 PWA 增强：暗色模式切换、manifest/service worker 注册 */
(function () {
	'use strict';
	var KEY = 'kf_theme';

	function preferred() {
		try {
			var saved = localStorage.getItem(KEY);
			if (saved === 'dark' || saved === 'light') return saved;
		} catch (e) {}
		try {
			if (window.matchMedia && window.matchMedia('(prefers-color-scheme: dark)').matches) return 'dark';
		} catch (e) {}
		return 'light';
	}

	function apply(theme) {
		var dark = theme === 'dark';
		document.documentElement.classList.toggle('kf-dark', dark);
		var btns = document.querySelectorAll('.kf-theme-toggle');
		for (var i = 0; i < btns.length; i++) {
			btns[i].innerHTML = '<span class="glyphicon glyphicon-adjust" aria-hidden="true"></span> ' + (dark ? '浅色' : '深色');
			btns[i].title = dark ? '切换到浅色模式' : '切换到深色模式';
		}
	}

	function toggle() {
		var next = document.documentElement.classList.contains('kf-dark') ? 'light' : 'dark';
		try { localStorage.setItem(KEY, next); } catch (e) {}
		apply(next);
	}

	function mountButton() {
		var btn = document.createElement('button');
		btn.type = 'button';
		btn.className = 'kf-theme-toggle';
		btn.addEventListener('click', toggle);
		var host = document.querySelector('.kf-header-actions') || document.querySelector('.ad-user');
		if (host) {
			host.insertBefore(btn, host.firstChild);
		} else if (!document.querySelector('.kf-theme-toggle')) {
			btn.classList.add('kf-theme-float');
			document.body.appendChild(btn);
		} else {
			return;
		}
	}

	function mountHead() {
		if (!document.querySelector('link[rel="manifest"]')) {
			var l = document.createElement('link');
			l.rel = 'manifest';
			l.href = '/manifest.webmanifest';
			document.head.appendChild(l);
		}
		if (!document.querySelector('meta[name="theme-color"]')) {
			var m = document.createElement('meta');
			m.name = 'theme-color';
			m.content = '#2563eb';
			document.head.appendChild(m);
		}
		if (!document.querySelector('link[rel="apple-touch-icon"]')) {
			var i = document.createElement('link');
			i.rel = 'apple-touch-icon';
			i.href = '/icons/icon-192.png';
			document.head.appendChild(i);
		}
	}

	function registerSW() {
		try {
			if ('serviceWorker' in navigator) {
				navigator.serviceWorker.register('/sw.js').catch(function () {});
			}
		} catch (e) {}
	}

	function pauseMediaOnHide() {
		try {
			document.addEventListener('visibilitychange', function () {
				if (!document.hidden) return;
				try {
					var els = document.querySelectorAll('video, audio');
					for (var i = 0; i < els.length; i++) {
						try { els[i].pause(); } catch (e) {}
					}
				} catch (e) {}
			});
		} catch (e) {}
	}

	function init() {
		pauseMediaOnHide();
		apply(preferred());
		mountButton();
		mountHead();
		registerSW();
		apply(preferred());
	}

	window.kfToggleTheme = toggle;
	if (document.readyState === 'loading') {
		// 尽早应用暗色类，减少闪烁
		try { if (preferred() === 'dark') document.documentElement.classList.add('kf-dark'); } catch (e) {}
		document.addEventListener('DOMContentLoaded', init);
	} else {
		init();
	}
})();
