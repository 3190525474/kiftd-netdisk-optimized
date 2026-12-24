/* KIFT player enhancements: layout / orientation / swipe seek / long-press / settings */
(function () {
	'use strict';

	var CFG_KEY = 'kiftd_player_cfg';
	var cfg = { seekRate: 1, holdRate: 2 };
	var toastTimer = null;
	var hideCtlTimer = null;

	function el(id) { return document.getElementById(id); }
	function getFrame() { return el('kpFrame'); }
	function getBox() { return el('playerbox'); }
	function getPlayer() { return window.__kfPlayer || null; }
	function getVideoEl() { var b = getBox(); return b ? b.querySelector('video') : null; }

	function loadCfg() {
		try {
			var raw = localStorage.getItem(CFG_KEY);
			if (raw) {
				var o = JSON.parse(raw);
				var sr = parseFloat(o.seekRate);
				var hr = parseFloat(o.holdRate);
				if ([0.5, 1, 2, 3].indexOf(sr) >= 0) cfg.seekRate = sr;
				if ([1.5, 2, 3].indexOf(hr) >= 0) cfg.holdRate = hr;
			}
		} catch (e) {}
	}

	function saveCfg() {
		try { localStorage.setItem(CFG_KEY, JSON.stringify(cfg)); } catch (e) {}
	}

	function pad2(n) { return (n < 10 ? '0' : '') + n; }

	function fmtTime(sec) {
		if (!isFinite(sec) || sec < 0) sec = 0;
		sec = Math.floor(sec);
		var h = Math.floor(sec / 3600);
		var m = Math.floor((sec % 3600) / 60);
		var s = sec % 60;
		if (h > 0) return h + ':' + pad2(m) + ':' + pad2(s);
		return pad2(m) + ':' + pad2(s);
	}

	function showToast(text, sticky) {
		var t = el('kpToast');
		if (!t) return;
		t.textContent = text;
		t.classList.add('show');
		if (toastTimer) { clearTimeout(toastTimer); toastTimer = null; }
		toastTimer = setTimeout(function () {
			t.classList.remove('show');
			toastTimer = null;
		}, 2000);
	}

	function hideToast() {
		var t = el('kpToast');
		if (!t) return;
		if (toastTimer) { clearTimeout(toastTimer); toastTimer = null; }
		t.classList.remove('show');
	}

	function fsEl() {
		return document.fullscreenElement || document.webkitFullscreenElement || document.webkitCurrentFullScreenElement || document.msFullscreenElement || null;
	}

	/* ---------- controls auto-hide: hide bottom control bar 2s after activity ---------- */
	function armHideControls() {
		var p = getPlayer();
		if (hideCtlTimer) { clearTimeout(hideCtlTimer); hideCtlTimer = null; }
		if (!p) return;
		var playing = true;
		try { playing = !(typeof p.paused === 'function' && p.paused()); } catch (e) {}
		if (!playing) return;
		hideCtlTimer = setTimeout(function () {
			hideCtlTimer = null;
			var pl = getPlayer();
			if (!pl) return;
			try {
				var stillPlaying = !(typeof pl.paused === 'function' && pl.paused());
				if (stillPlaying && typeof pl.userActive === 'function') pl.userActive(false);
			} catch (e) {}
		}, 2000);
	}

	/* ---------- layout: fit player box to video ratio, center it ---------- */
	function layoutPlayer() {
		var box = getBox();
		var frame = getFrame();
		if (!box || !frame || fsEl()) return;
		var p = getPlayer();
		var vw = 0, vh = 0;
		if (p && typeof p.videoWidth === 'function') {
			try { vw = p.videoWidth(); vh = p.videoHeight(); } catch (e) {}
		}
		if (!vw || !vh) {
			var v = box.querySelector('video');
			if (v) { vw = v.videoWidth; vh = v.videoHeight; }
		}
		if (!vw || !vh) return;
		var ratio = vw / vh;
		var stage = frame.parentNode;
		var avail = stage ? stage.clientWidth : frame.clientWidth;
		if (!avail) return;
		var viewH = window.innerHeight || document.documentElement.clientHeight || 800;
		var isMobile = window.innerWidth < 768;
		var maxH = Math.max(200, viewH * (isMobile ? 0.64 : 0.76));
		var w = Math.min(avail, maxH * ratio);
		frame.style.width = Math.round(w) + 'px';
		box.style.aspectRatio = vw + ' / ' + vh;
	}
	window.kfLayoutPlayer = layoutPlayer;

	/* ---------- override original playVideo ---------- */
	window.playVideo = function () {
		var fileId = (window.f && window.f.fileId) ? window.f.fileId : '';
		var box = getBox();
		var frame = getFrame();
		if (frame) frame.style.width = '';
		if (box) {
			box.style.aspectRatio = '';
			box.innerHTML = '<video id="kiftplayer" class="video-js" controls preload="auto" playsinline webkit-playsinline></video>';
		}
		var player = window.videojs('kiftplayer', {
			preload: 'auto',
			playsinline: true,
			autoplay: false,
			inactivityTimeout: 2000
		});
		player.src({ src: 'resourceController/getResource/' + fileId, type: 'video/mp4' });
		player.ready(function () {
			try {
				var pr = player.play();
				if (pr && pr.catch) pr.catch(function () {});
			} catch (e) {}
			layoutPlayer();
		});
		player.on('loadedmetadata', function () {
			layoutPlayer();
		});
		window.__kfPlayer = player;
		player.on('useractive', function () { armHideControls(); });
		player.on('play', function () { armHideControls(); });
		armHideControls();
	};

	/* ---------- override back: close tab, fallback to home ---------- */
	window.reMainPage = function () {
		try {
			if (typeof window.cancelTranscodeIfNeeded === 'function') window.cancelTranscodeIfNeeded();
		} catch (e) {}
		try {
			if (window.tReq && window.tReq.abort) window.tReq.abort();
		} catch (e) {}
		if (window.tTimer) window.clearTimeout(window.tTimer);
		if (window.pingInt) window.clearInterval(window.pingInt);
		try {
			if (window.__kfPlayer && window.__kfPlayer.dispose) window.__kfPlayer.dispose();
		} catch (e) {}
		window.opener = null;
		try {
			window.open('', '_self');
			window.close();
		} catch (e) {}
		window.setTimeout(function () {
			try {
				if (!window.closed) window.location.href = '/home.html';
			} catch (e) {}
		}, 260);
	};

	/* keep back button visible on narrow screens (original hides it) */
	window.showCloseBtn = function () {};

	function initDownload() {
		var a = el('kpDownload');
		if (!a) return;
		var fid = '';
		try { fid = window.getFileId ? window.getFileId() : ''; } catch (e) {}
		if (fid) {
			a.href = 'homeController/downloadFile.do?fileId=' + encodeURIComponent(fid);
			a.setAttribute('download', '');
		} else {
			a.style.display = 'none';
		}
	}

	function watchTranscode() {
		var msg = el('playerMassage');
		var loading = el('kpLoading');
		if (!msg || !loading) return;
		function sync() {
			var txt = (msg.textContent || '').replace(/\s/g, '');
			loading.style.display = txt.length > 0 ? 'none' : '';
		}
		sync();
		if (window.MutationObserver) {
			try {
				new MutationObserver(sync).observe(msg, { childList: true, subtree: true, characterData: true });
			} catch (e) {}
		}
	}

	/* ---------- orientation / fullscreen ---------- */
	function lockOrientation(mode) {
		try {
			if (screen.orientation && screen.orientation.lock) {
				var q = screen.orientation.lock(mode);
				if (q && q.catch) q.catch(function () {});
			} else if (typeof screen.lockOrientation === 'function') {
				screen.lockOrientation(mode);
			} else if (typeof screen.mozLockOrientation === 'function') {
				screen.mozLockOrientation(mode);
			}
		} catch (e) {}
	}

	function unlockOrientation() {
		try {
			if (screen.orientation && screen.orientation.unlock) screen.orientation.unlock();
			else if (typeof screen.unlockOrientation === 'function') screen.unlockOrientation();
		} catch (e) {}
	}

	function enterNativeFullscreen() {
		var v = getVideoEl();
		if (v && typeof v.webkitEnterFullscreen === 'function') {
			try { v.webkitEnterFullscreen(); return true; } catch (e) {}
		}
		return false;
	}

	function exitFullscreen() {
		var ex = document.exitFullscreen || document.webkitExitFullscreen || document.msExitFullscreen;
		if (ex) {
			try {
				var r = ex.call(document);
				if (r && typeof r.catch === 'function') r.catch(function () {});
			} catch (e) {}
		}
		unlockOrientation();
	}

	function goLandscape() {
		var frame = getFrame();
		if (!frame) return;
		if (fsEl()) { exitFullscreen(); return; }
		var req = frame.requestFullscreen || frame.webkitRequestFullscreen || frame.msRequestFullscreen;
		if (req) {
			var ret = null;
			try { ret = req.call(frame); } catch (e) { ret = null; }
			if (ret && typeof ret.then === 'function') {
				ret.then(function () { lockOrientation('landscape'); })
					.catch(function () {
						if (!enterNativeFullscreen()) showToast('当前浏览器不支持横屏全屏，请旋转手机或使用浏览器全屏按钮');
					});
			} else {
				setTimeout(function () {
					if (fsEl()) lockOrientation('landscape');
					else if (!enterNativeFullscreen()) showToast('当前浏览器不支持横屏全屏，请旋转手机或使用浏览器全屏按钮');
				}, 160);
			}
		} else if (!enterNativeFullscreen()) {
			showToast('当前浏览器不支持横屏全屏');
		}
	}

	function syncFullscreenUI() {
		var on = fsEl() === getFrame();
		var land = el('kpRotateLandBtn');
		var port = el('kpRotatePortBtn');
		var back = el('kpFsBackBtn');
		if (land) land.style.display = on ? 'none' : '';
		if (port) port.style.display = on ? '' : 'none';
		if (back) back.style.display = on ? 'inline-flex' : 'none';
		if (on) {
			lockOrientation('landscape');
		} else {
			setTimeout(layoutPlayer, 60);
		}
		armHideControls();
	}

	function bindOrientation() {
		var land = el('kpRotateLandBtn');
		var port = el('kpRotatePortBtn');
		if (land) land.addEventListener('click', function (e) { e.stopPropagation(); goLandscape(); });
		if (port) port.addEventListener('click', function (e) { e.stopPropagation(); exitFullscreen(); });
		var backBtn = el('kpFsBackBtn');
		if (backBtn) backBtn.addEventListener('click', function (e) { e.stopPropagation(); exitFullscreen(); });
		document.addEventListener('fullscreenchange', syncFullscreenUI);
		document.addEventListener('webkitfullscreenchange', syncFullscreenUI);
		window.addEventListener('orientationchange', function () {
			setTimeout(layoutPlayer, 180);
		});
	}

	/* ---------- settings panel ---------- */
	function syncRateBtns() {
		var groups = [['kpSeekRates', 'seekRate'], ['kpHoldRates', 'holdRate']];
		for (var i = 0; i < groups.length; i++) {
			var wrap = el(groups[i][0]);
			if (!wrap) continue;
			var btns = wrap.querySelectorAll('button');
			for (var j = 0; j < btns.length; j++) {
				var r = parseFloat(btns[j].getAttribute('data-rate'));
				btns[j].classList.toggle('active', Math.abs(r - cfg[groups[i][1]]) < 0.001);
			}
		}
	}

	function closePanel() {
		var panel = el('kpSetPanel');
		var btn = el('kpSetBtn');
		if (panel) panel.classList.remove('open');
		if (btn) btn.classList.remove('active');
	}

	function bindSettings() {
		var btn = el('kpSetBtn');
		var panel = el('kpSetPanel');
		var close = el('kpSetClose');
		if (btn && panel) {
			btn.addEventListener('click', function (e) {
				e.stopPropagation();
				var open = panel.classList.toggle('open');
				btn.classList.toggle('active', open);
			});
		}
		if (close) {
			close.addEventListener('click', function (e) {
				e.stopPropagation();
				closePanel();
			});
		}
		document.addEventListener('pointerdown', function (e) {
			if (!panel || !panel.classList.contains('open')) return;
			if (panel.contains(e.target) || (btn && btn.contains(e.target))) return;
			closePanel();
		});
		var groups = [['kpSeekRates', 'seekRate'], ['kpHoldRates', 'holdRate']];
		groups.forEach(function (g) {
			var wrap = el(g[0]);
			if (!wrap) return;
			wrap.addEventListener('click', function (e) {
				var b = e.target && e.target.closest ? e.target.closest('button[data-rate]') : null;
				if (!b) return;
				var v = parseFloat(b.getAttribute('data-rate'));
				if (isFinite(v)) {
					cfg[g[1]] = v;
					saveCfg();
					syncRateBtns();
				}
			});
		});
		syncRateBtns();
	}

	/* ---------- gestures: swipe seek + long press fast-forward / rewind ---------- */
	var HOLD_DELAY = 480;
	var HOLD_BACK_SPEED = 6;
	var G = { active: false, id: null, x0: 0, y0: 0, x: 0, y: 0, mode: '', startTime: 0, duration: 0, target: 0, holdTimer: null, backTimer: null, wasRate: 1, wasPaused: false, holdStartT: 0, holdStartTs: 0 };

	function boxRect() {
		var b = getBox();
		return b ? b.getBoundingClientRect() : { left: 0, top: 0, width: 1, height: 1 };
	}

	function isExcludedTarget(t) {
		if (!t || !t.closest) return false;
		return !!t.closest('.vjs-control-bar, .vjs-big-play-button, .vjs-button, .vjs-control, .kp-tools, .kp-setpanel, button, a, input, select, textarea, .kp-toast');
	}

	function isPanelOpen() {
		var p = el('kpSetPanel');
		return !!(p && p.classList.contains('open'));
	}

	function durationOf() {
		var v = getVideoEl();
		var d = 0;
		try { d = v && isFinite(v.duration) ? v.duration : 0; } catch (e) {}
		if (!d) {
			var p = getPlayer();
			if (p && typeof p.duration === 'function') { try { d = p.duration(); } catch (e) {} }
		}
		return isFinite(d) && d > 0 ? d : 0;
	}

	function currentTimeOf() {
		var v = getVideoEl();
		try { return v && isFinite(v.currentTime) ? v.currentTime : 0; } catch (e) { return 0; }
	}

	function seekTo(t) {
		var v = getVideoEl();
		var p = getPlayer();
		if (!v || !isFinite(t)) return;
		var d = durationOf();
		if (d > 0) t = Math.max(0, Math.min(t, d));
		try {
			if (p && typeof p.currentTime === 'function') p.currentTime(t);
			else v.currentTime = t;
		} catch (e) {
			try { v.currentTime = t; } catch (e2) {}
		}
	}

	function clearGestureTimers() {
		if (G.holdTimer) { clearTimeout(G.holdTimer); G.holdTimer = null; }
		if (G.backTimer) { clearInterval(G.backTimer); G.backTimer = null; }
	}

	function startHold() {
		var r = boxRect();
		var frac = r.width > 0 ? (G.x - r.left) / r.width : 0.5;
		var player = getPlayer();
		if (frac >= 0.5) {
			G.mode = 'hold-fwd';
			G.wasRate = 1;
			G.wasPaused = false;
			try {
				if (player && typeof player.playbackRate === 'function') G.wasRate = player.playbackRate() || 1;
				if (player && typeof player.paused === 'function') G.wasPaused = player.paused();
				if (player && typeof player.playbackRate === 'function') player.playbackRate(cfg.holdRate);
				if (G.wasPaused && player && typeof player.play === 'function') {
					var pr = player.play();
					if (pr && pr.catch) pr.catch(function () {});
				}
			} catch (e) {}
			showToast('>> 快进中 ' + cfg.holdRate + 'x，松手恢复正常速度', true);
		} else {
			G.mode = 'hold-back';
			G.holdStartT = currentTimeOf();
			G.holdStartTs = Date.now();
			G.backTimer = setInterval(function () {
				if (G.mode !== 'hold-back') return;
				var back = ((Date.now() - G.holdStartTs) / 1000) * HOLD_BACK_SPEED;
				var t = Math.max(0, G.holdStartT - back);
				seekTo(t);
				showToast('<< 快退中 ' + fmtTime(t) + ' / ' + fmtTime(durationOf()), true);
			}, 90);
			try { if (navigator.vibrate) navigator.vibrate(12); } catch (e) {}
			showToast('<< 快退中...', true);
		}
	}

	function onDown(e) {
		if (G.active) return;
		if (e.pointerType === 'mouse' && e.button !== 0) return;
		if (isExcludedTarget(e.target) || isPanelOpen()) return;
		if (!getVideoEl()) return;
		G.active = true;
		G.id = e.pointerId;
		G.x0 = G.x = e.clientX;
		G.y0 = G.y = e.clientY;
		G.mode = 'pending';
		G.startTime = currentTimeOf();
		G.duration = durationOf();
		G.target = G.startTime;
		clearGestureTimers();
		G.holdTimer = setTimeout(function () {
			G.holdTimer = null;
			if (G.mode === 'pending' && G.active) startHold();
		}, HOLD_DELAY);
	}

	function onMove(e) {
		if (!G.active || e.pointerId !== G.id) return;
		G.x = e.clientX;
		G.y = e.clientY;
		var dx = G.x - G.x0;
		var dy = G.y - G.y0;
		if (G.mode === 'pending') {
			if (Math.abs(dx) < 10 && Math.abs(dy) < 10) return;
			clearGestureTimers();
			if (Math.abs(dx) > Math.abs(dy) * 1.2) {
				G.mode = 'seek';
				G.duration = durationOf();
				G.startTime = currentTimeOf();
				G.target = G.startTime;
				var box = getBox();
				if (box) {
					box.classList.add('kp-seeking');
					try { if (box.setPointerCapture) box.setPointerCapture(e.pointerId); } catch (err) {}
				}
			} else {
				G.mode = 'ignore';
			}
		}
		if (G.mode === 'seek') {
			if (e.cancelable) { try { e.preventDefault(); } catch (err) {} }
			var r = boxRect();
			var w = r.width || 1;
			var span = 60 * cfg.seekRate;
			var delta = (dx / w) * span;
			if (G.duration > 0) {
				G.target = Math.max(0, Math.min(G.startTime + delta, G.duration));
				var real = G.target - G.startTime;
				var word = real >= 0 ? '快进 ' : '快退 ';
				var mark = real >= 0 ? '>> ' : '<< ';
				showToast(mark + word + Math.abs(Math.round(real)) + 's  ' + fmtTime(G.target) + ' / ' + fmtTime(G.duration), true);
			}
		}
	}

	function endGesture(e) {
		if (!G.active) return;
		if (e && e.pointerId !== undefined && e.pointerId !== G.id) return;
		clearGestureTimers();
		var mode = G.mode;
		var player = getPlayer();
		var box = getBox();
		if (box) {
			box.classList.remove('kp-seeking');
			try {
				if (e && box.hasPointerCapture && box.hasPointerCapture(e.pointerId) && box.releasePointerCapture) {
					box.releasePointerCapture(e.pointerId);
				}
			} catch (err) {}
		}
		if (mode === 'seek') {
			seekTo(G.target);
			hideToast();
		} else if (mode === 'hold-fwd') {
			try {
				if (player && typeof player.playbackRate === 'function') player.playbackRate(G.wasRate || 1);
			} catch (err) {}
			hideToast();
		} else if (mode === 'hold-back') {
			hideToast();
		}
		G.active = false;
		armHideControls();
		G.id = null;
		G.mode = '';
	}

	function bindGestures() {
		var box = getBox();
		if (!box) return;
		box.addEventListener('pointerdown', onDown);
		window.addEventListener('pointermove', onMove, { passive: false });
		window.addEventListener('pointerup', endGesture);
		window.addEventListener('pointercancel', endGesture);
		box.addEventListener('contextmenu', function (e) {
			if (!isExcludedTarget(e.target)) e.preventDefault();
		});
	}

	function boot() {
		loadCfg();
		initDownload();
		watchTranscode();
		bindOrientation();
		bindSettings();
		bindGestures();
		window.addEventListener('resize', function () { layoutPlayer(); });
	}

	document.addEventListener('visibilitychange', function () {
		if (!document.hidden) return;
		try {
			if (window.__kfPlayer && typeof window.__kfPlayer.pause === 'function') window.__kfPlayer.pause();
		} catch (e) {}
		try {
			var vs = document.querySelectorAll('video, audio');
			for (var i = 0; i < vs.length; i++) { try { vs[i].pause(); } catch (e2) {} }
		} catch (e) {}
	});

	if (document.readyState === 'loading') {
		document.addEventListener('DOMContentLoaded', boot);
	} else {
		boot();
	}
})();
