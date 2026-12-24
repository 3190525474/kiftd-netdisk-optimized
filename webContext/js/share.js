(function () {
	'use strict';
	var token = '';
	var pwd = '';
	var shareInfo = null;
	var curFid = '';

	function q(id) { return document.getElementById(id); }
	function esc(s) {
		return String(s == null ? '' : s).replace(/[&<>"']/g, function (c) {
			return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c];
		});
	}
	function fmtSize(v) {
		v = Number(v) || 0;
		if (v >= 1073741824) return (v / 1073741824).toFixed(1) + ' GB';
		if (v >= 1048576) return (v / 1048576).toFixed(1) + ' MB';
		if (v >= 1024) return Math.round(v / 1024) + ' KB';
		return v + ' B';
	}
	function post(url, data) {
		return fetch(url, {
			method: 'POST',
			headers: { 'Content-Type': 'application/x-www-form-urlencoded; charset=UTF-8' },
			body: new URLSearchParams(data || {}).toString()
		}).then(function (r) { return r.json(); });
	}
	function dlUrl(id) {
		return '/shareApi/download.do?token=' + encodeURIComponent(token) + '&id=' + encodeURIComponent(id)
			+ (pwd ? '&pwd=' + encodeURIComponent(pwd) : '');
	}
	function setMsg(t) { q('shMsg').textContent = t || ''; }

	function showFatal(title, sub, msg) {
		q('shTitle').textContent = title || '无法访问';
		q('shSub').textContent = sub || '';
		q('shList').innerHTML = '';
		q('shPwdBox').style.display = 'none';
		setMsg(msg || '');
	}

	function loadInfo() {
		setMsg('');
		post('/shareApi/info.ajax', { token: token }).then(function (r) {
			if (!r || !r.ok) {
				shareInfo = null;
				q('shPwdBox').style.display = 'none';
				showFatal('分享不可用', '', (r && r.msg) || '链接不存在或已失效');
				return;
			}
			shareInfo = r;
			q('shTitle').textContent = r.name || '共享文件';
			var parts = [];
			parts.push(r.kind === 'folder' ? '文件夹分享' : '文件分享');
			if (r.owner) parts.push('分享者：' + r.owner);
			if (r.expireAt > 0) {
				var exp = new Date(r.expireAt);
				parts.push('有效期至 ' + exp.getFullYear() + '-' + String(exp.getMonth() + 1).padStart(2, '0') + '-' + String(exp.getDate()).padStart(2, '0') + ' ' + String(exp.getHours()).padStart(2, '0') + ':' + String(exp.getMinutes()).padStart(2, '0'));
			}
			if (r.maxDownloads > 0) parts.push('剩余下载：' + Math.max(0, r.maxDownloads - r.downloads) + ' / ' + r.maxDownloads);
			q('shSub').textContent = parts.join(' · ');
			if (r.needsPassword && !pwd) {
				q('shPwdBox').style.display = '';
				q('shList').innerHTML = '';
				q('shPwdInput').focus();
				return;
			}
			q('shPwdBox').style.display = 'none';
			loadContent('');
		}).catch(function () { showFatal('加载失败', '', '网络异常，请稍后重试'); });
	}

	function loadContent(fid) {
		curFid = fid || '';
		setMsg('');
		if (shareInfo.kind === 'file') {
			post('/shareApi/list.ajax', { token: token, pwd: pwd }).then(function (r) {
				if (!r || !r.ok) { handleErr(r); return; }
				renderFile(r.files && r.files[0]);
			});
			return;
		}
		post('/shareApi/list.ajax', { token: token, pwd: pwd, fid: curFid }).then(function (r) {
			if (!r || !r.ok) { handleErr(r); return; }
			renderFolder(r);
		}).catch(function () { setMsg('加载目录失败，请重试'); });
	}

	function handleErr(r) {
		var code = r && r.code;
		if (code === 'needpassword') {
			pwd = '';
			q('shPwdBox').style.display = '';
			setMsg((r && r.msg) || '需要提取码');
			return;
		}
		showFatal('无法访问', '', (r && r.msg) || '分享不可用');
	}

	function renderFile(f) {
		q('shCrumb').innerHTML = '';
		q('shList').innerHTML = '';
		if (!f) { setMsg('分享的文件已不存在'); return; }
		var row = document.createElement('div');
		row.className = 'kf-share-row';
		row.innerHTML = '<span class="ic"><span class="glyphicon glyphicon-file"></span></span>'
			+ '<span class="nm">' + esc(f.name) + '</span>'
			+ '<span class="sz">' + fmtSize(f.size) + '</span>'
			+ '<a class="dl" href="' + dlUrl(f.id) + '" target="_blank" rel="noopener">下载文件</a>';
		q('shList').appendChild(row);
	}

	function renderFolder(r) {
		var f = r.folder || {};
		q('shTitle').textContent = shareInfo.name || '共享文件夹';
		var crumb = '';
		if (f.parent) {
			crumb = '<a href="javascript:void(0)" id="shUp">← 返回上一级</a> · 当前：' + esc(f.name || '');
		} else {
			crumb = '当前目录：' + esc(f.name || '/');
		}
		q('shCrumb').innerHTML = crumb;
		var up = q('shUp');
		if (up) up.addEventListener('click', function () {
			loadContent(f.parent === (r.rootFolderId || '') ? '' : f.parent);
		});
		var list = q('shList');
		list.innerHTML = '';
		var folders = r.folders || [];
		var files = r.files || [];
		if (!folders.length && !files.length) {
			list.innerHTML = '<div class="kf-xempty">此文件夹为空</div>';
			return;
		}
		folders.forEach(function (fd) {
			var row = document.createElement('div');
			row.className = 'kf-share-row';
			row.innerHTML = '<span class="ic"><span class="glyphicon glyphicon-folder-close"></span></span>'
				+ '<span class="nm">' + esc(fd.name) + '</span><span class="sz"></span>';
			row.style.cursor = 'pointer';
			row.addEventListener('click', function () { loadContent(fd.id); });
			list.appendChild(row);
		});
		files.forEach(function (fi) {
			var row = document.createElement('div');
			row.className = 'kf-share-row';
			row.innerHTML = '<span class="ic"><span class="glyphicon glyphicon-file"></span></span>'
				+ '<span class="nm">' + esc(fi.name) + '</span>'
				+ '<span class="sz">' + fmtSize(fi.size) + '</span>'
				+ '<a class="dl" href="' + dlUrl(fi.id) + '" target="_blank" rel="noopener">下载</a>';
			list.appendChild(row);
		});
	}

	function init() {
		try {
			token = new URLSearchParams(location.search).get('t') || '';
		} catch (e) {}
		var th = q('shTheme');
		if (th) {
			th.addEventListener('click', function () {
				if (window.kfToggleTheme) window.kfToggleTheme();
			});
		}
		function syncThemeLabel() {
			if (!th) return;
			var dark = document.documentElement.classList.contains('kf-dark');
			th.innerHTML = '<span class="glyphicon glyphicon-adjust" aria-hidden="true"></span> ' + (dark ? '浅色' : '深色');
		}
		syncThemeLabel();
		if (window.MutationObserver) {
			new MutationObserver(syncThemeLabel).observe(document.documentElement, { attributes: true, attributeFilter: ['class'] });
		}
		if (!token) {
			showFatal('缺少分享参数', '', '链接不完整，请向分享者重新获取');
			return;
		}
		q('shPwdBtn').addEventListener('click', function () {
			pwd = q('shPwdInput').value;
			if (!pwd) { setMsg('请输入提取码'); return; }
			loadInfo();
		});
		q('shPwdInput').addEventListener('keydown', function (e) {
			if (e.key === 'Enter') q('shPwdBtn').click();
		});
		loadInfo();
	}

	if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', init);
	else init();
})();
