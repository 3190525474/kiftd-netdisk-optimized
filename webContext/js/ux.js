/* KIFT UX layer: desktop keyboard/shift-range selection + mobile friendly helpers. */
(function () {
	'use strict';

	function isTyping(e) {
		var t = e.target;
		if (!t) return false;
		var tag = (t.tagName || '').toLowerCase();
		return tag === 'input' || tag === 'textarea' || tag === 'select' || t.isContentEditable;
	}

	function isTouch() {
		return !!(window.matchMedia && window.matchMedia('(hover: none), (pointer: coarse)').matches);
	}

	function items() {
		var list = [];
		if (document.body.classList.contains('view-list')) {
			var trs = document.querySelectorAll('#foldertable tr.filerow');
			for (var i = 0; i < trs.length; i++) list.push(trs[i]);
		} else {
			var cards = document.querySelectorAll('#kfGrid .kf-card');
			for (var j = 0; j < cards.length; j++) list.push(cards[j]);
		}
		return list;
	}

	function syncSelectBar() {
		var count = document.querySelectorAll('.filerow.info, .kf-card.info').length;
		var cnt = document.getElementById('kfSelCount');
		if (cnt) cnt.textContent = String(count);
		var dl = document.getElementById('kfSelDownloadBtn');
		var del = document.getElementById('kfSelDeleteBtn');
		if (dl) dl.disabled = count === 0;
		if (del) del.disabled = count === 0;
	}

	function ensureSelectMode() {
		if (!document.body.classList.contains('kf-selecting')) {
			var toggle = document.getElementById('kfSelectToggleBtn');
			if (toggle) toggle.click();
		}
	}

	var anchorId = null;

	function itemOf(target) {
		var el = target;
		while (el && el !== document) {
			if (el.nodeType === 1) {
				if (el.classList && el.classList.contains('kf-card')) return el;
				if (el.tagName === 'TR' && el.classList.contains('filerow')) return el;
			}
			el = el.parentNode;
		}
		return null;
	}
	// SHIFT / CTRL range selection
	function onModifierClick(e) {
		if (isTouch()) return;
		if (!(e.shiftKey || e.ctrlKey || e.metaKey)) return;
		var el = itemOf(e.target);
		if (!el) return;
		if (e.target.closest && e.target.closest('[data-act]')) return;
		e.preventDefault();
		e.stopPropagation();
		ensureSelectMode();
		if (e.shiftKey && anchorId) {
			var all = items();
			var from = -1, to = -1;
			for (var i = 0; i < all.length; i++) {
				if (all[i].id === anchorId) from = i;
				if (all[i] === el) to = i;
			}
			if (from >= 0 && to >= 0) {
				var a = Math.min(from, to), b = Math.max(from, to);
				for (var k = a; k <= b; k++) all[k].classList.add('info');
				syncSelectBar();
				return;
			}
		}
		el.classList.toggle('info');
		anchorId = el.id;
		syncSelectBar();
	}
	function onKeydown(e) {
		var k = e.key || '';
		if (k === 'Escape') {
			var sel = document.getElementById('sreachKeyWordIn');
			if (sel && document.activeElement === sel && sel.value) {
				sel.value = '';
				if (typeof window.refreshFolderView === 'function') window.refreshFolderView();
				return;
			}
			if (document.body.classList.contains('kf-selecting')) {
				var toggle = document.getElementById('kfSelectToggleBtn');
				if (toggle) toggle.click();
				return;
			}
			var openDrop = document.querySelector('.dropdown.open');
			if (openDrop) openDrop.classList.remove('open');
			return;
		}
		if (isTyping(e)) return;
		if (k === '/' || k === 'Slash') {
			var input = document.getElementById('sreachKeyWordIn');
			if (input) {
				e.preventDefault();
				input.focus();
				input.select();
			}
			return;
		}
		if (!document.body.classList.contains('kf-selecting')) return;
		if ((e.ctrlKey || e.metaKey) && (k === 'a' || k === 'A')) {
			e.preventDefault();
			var allBtn = document.getElementById('kfSelAllBtn');
			if (allBtn) allBtn.click();
			syncSelectBar();
			return;
		}
		if (k === 'Delete' || k === 'Backspace') {
			var delBtn = document.getElementById('kfSelDeleteBtn');
			if (delBtn && !delBtn.disabled) {
				e.preventDefault();
				delBtn.click();
			}
		}
	}

	function setupSearchClear() {
		var input = document.getElementById('sreachKeyWordIn');
		if (!input || !input.parentNode) return;
		var clear = document.createElement('button');
		clear.type = 'button';
		clear.id = 'kfSearchClear';
		clear.className = 'kf-search-clear';
		clear.setAttribute('aria-label', 'Clear search');
		clear.innerHTML = '&times;';
		input.parentNode.insertBefore(clear, input.nextSibling);
		function update() {
			clear.style.display = input.value ? 'flex' : 'none';
		}
		input.addEventListener('input', update);
		clear.addEventListener('click', function () {
			input.value = '';
			update();
			input.focus();
			if (typeof window.refreshFolderView === 'function') window.refreshFolderView();
		});
		update();
	}

	function setupBackTop() {
		var btn = document.createElement('button');
		btn.type = 'button';
		btn.id = 'kfBackTop';
		btn.className = 'kf-backtop';
		btn.setAttribute('aria-label', 'Back to top');
		btn.innerHTML = '<span class="glyphicon glyphicon-chevron-up" aria-hidden="true"></span>';
		document.body.appendChild(btn);
		btn.addEventListener('click', function () {
			window.scrollTo({ top: 0, behavior: 'smooth' });
		});
		window.addEventListener('scroll', function () {
			btn.classList.toggle('show', window.scrollY > 500);
		}, { passive: true });
	}

	function init() {
		document.addEventListener('click', onModifierClick, true);
		document.addEventListener('keydown', onKeydown);
		var grid = document.getElementById('kfGrid');
		if (grid) {
			grid.addEventListener('click', function (e) {
				var el = itemOf(e.target);
				if (el && document.body.classList.contains('kf-selecting')) anchorId = el.id;
			});
		}
		setupSearchClear();
		setupBackTop();
	}

	if (document.readyState === 'loading') {
		document.addEventListener('DOMContentLoaded', init);
	} else {
		init();
	}
})();
