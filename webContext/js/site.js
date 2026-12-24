/* KIFT site config applier: fetches public settings and applies title/background/theme/accent. */
(function () {
	'use strict';

	function hexToRgb(hex) {
		var m = /^#?([a-f\d]{2})([a-f\d]{2})([a-f\d]{2})$/i.exec(hex || '');
		return m ? [parseInt(m[1], 16), parseInt(m[2], 16), parseInt(m[3], 16)] : [37, 99, 235];
	}

	function mix(hex, ratio) {
		var c = hexToRgb(hex);
		var r = Math.round(c[0] + (255 - c[0]) * ratio);
		var g = Math.round(c[1] + (255 - c[1]) * ratio);
		var b = Math.round(c[2] + (255 - c[2]) * ratio);
		return 'rgb(' + r + ',' + g + ',' + b + ')';
	}

	function esc(s) {
		return String(s == null ? '' : s).replace(/[&<>"']/g, function (ch) {
			return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[ch];
		});
	}

	window.applySiteConfig = function (cfg) {
		if (!cfg || !cfg.ok) return;
		window.KF_SITE = cfg;
		var root = document.documentElement;
		var accent = cfg.siteAccent || '#2563eb';
		root.style.setProperty('--kf-primary', accent);
		root.style.setProperty('--kf-primary-2', mix(accent, 0.3));
		root.style.setProperty('--kf-primary-soft', mix(accent, 0.9));
		root.style.setProperty('--kf-accent-rgb', hexToRgb(accent).join(','));
		var slides = (cfg.siteBackgrounds && cfg.siteBackgrounds.length) ? cfg.siteBackgrounds.slice(0) : [];
		if (cfg.siteBackground && slides.indexOf(cfg.siteBackground) < 0) slides.unshift(cfg.siteBackground);
		if (slides.length) {
			var applyBg = function (u) {
				root.style.setProperty('--kf-site-bg', 'url("' + String(u).replace(/"/g, '%22') + '")');
				document.body.classList.add('kf-has-bg');
			};
			applyBg(slides[0]);
			if (slides.length > 1) {
				if (window._kfBgTimer) clearInterval(window._kfBgTimer);
				var bi = 0;
				var reduce = false;
				try { reduce = window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches; } catch (e) {}
				if (!reduce) {
					window._kfBgTimer = setInterval(function () {
						bi = (bi + 1) % slides.length;
						applyBg(slides[bi]);
					}, 8000);
				}
			}
		}
		var title = cfg.siteTitle || 'KIFT';
		var subtitle = cfg.siteSubtitle || 'KIFT';
		document.title = title + ' · ' + subtitle;
		var brandStrong = document.querySelector('.kf-brand-text strong');
		var brandSmall = document.querySelector('.kf-brand-text small');
		if (brandStrong) brandStrong.textContent = title;
		if (brandSmall) brandSmall.textContent = subtitle;
		var header = document.querySelector('.kf-header');
		if (header && cfg.siteAnnouncement) {
			var ann = document.getElementById('kfAnnouncement');
			if (!ann) {
				ann = document.createElement('div');
				ann.id = 'kfAnnouncement';
				ann.className = 'kf-announcement';
				header.insertAdjacentElement('afterend', ann);
			}
			ann.innerHTML = '<span class="glyphicon glyphicon-bullhorn" aria-hidden="true"></span><span>' + esc(cfg.siteAnnouncement) + '</span>';
		}
		var lw = document.getElementById('loginWelcome');
		if (lw) {
			if (cfg.siteLoginText) { lw.textContent = cfg.siteLoginText; lw.style.display = ''; }
			else { lw.textContent = ''; lw.style.display = 'none'; }
		}
		var af = document.getElementById('authFooter');
		if (af && cfg.siteFooter) {
			af.textContent = cfg.siteFooter;
		}
		if (cfg.siteFooter && !/^(\/(prv\/(login|signup)\.html|admin(\/|$)))/.test(location.pathname) && !document.getElementById('kfSiteFooter')) {
			var f = document.createElement('footer');
			f.id = 'kfSiteFooter';
			f.className = 'kf-site-footer';
			f.textContent = cfg.siteFooter;
			document.body.appendChild(f);
		}
	};

	window.loadSiteConfig = function (cb) {
		try {
			var xhr = new XMLHttpRequest();
			xhr.open('GET', '/homeController/getSiteConfig.ajax?_=' + Date.now(), true);
			xhr.onreadystatechange = function () {
				if (xhr.readyState === 4) {
					var cfg = null;
					try { cfg = JSON.parse(xhr.responseText); } catch (e) {}
					if (cfg) window.applySiteConfig(cfg);
					if (typeof cb === 'function') cb(cfg);
				}
			};
			xhr.send();
		} catch (e) {
			if (typeof cb === 'function') cb(null);
		}
	};

	if (document.readyState === 'loading') {
		document.addEventListener('DOMContentLoaded', function () { window.loadSiteConfig(); });
	} else {
		window.loadSiteConfig();
	}
})();
