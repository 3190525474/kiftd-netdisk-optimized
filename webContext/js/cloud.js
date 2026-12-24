/* ============================================================
   KIFT 网盘 · 现代化界面交互（cloud.js）
   仅做外观层增强：缩略图网格 / 视图切换 / 面包屑 / 空状态
   不修改任何服务端接口与原有权限逻辑
   ============================================================ */
(function () {
	'use strict';

	var LS_KEY = 'kiftd_view_mode';
	var state = { mode: 'grid', fv: null, io: null, touch: false, selecting: false };
	var suppressClickUntil = 0;

	try {
		var saved = localStorage.getItem(LS_KEY);
		if (saved === 'list' || saved === 'grid') {
			state.mode = saved;
		}
	} catch (e) {}

	var VIDEO_EXT = { mp4: 1, webm: 1, mov: 1, avi: 1, wmv: 1, mkv: 1, flv: 1, m4v: 1, ogv: 1, mpg: 1, mpeg: 1, rmvb: 1, ts: 1, '3gp': 1 };
	var CAPTURE_EXT = { mp4: 1, webm: 1, mov: 1, m4v: 1, ogv: 1 };
	var IMAGE_EXT = { jpg: 1, jpeg: 1, png: 1, gif: 1, bmp: 1, webp: 1, avif: 1, svg: 1, ico: 1, heic: 1 };
	var AUDIO_EXT = { mp3: 1, wav: 1, ogg: 1, m4a: 1, flac: 1, aac: 1, wma: 1, ape: 1 };
	var ARCHIVE_EXT = { zip: 1, rar: 1, '7z': 1, tar: 1, gz: 1, bz2: 1, iso: 1, cab: 1 };
	var DOC_EXT = { pdf: 1, doc: 1, docx: 1, xls: 1, xlsx: 1, ppt: 1, pptx: 1, txt: 1, md: 1, csv: 1, json: 1, xml: 1, html: 1, htm: 1, js: 1, css: 1, log: 1, ini: 1, yml: 1, yaml: 1 };

	var ICON = {
		folder: '<svg viewBox="0 0 48 48" fill="none" xmlns="http://www.w3.org/2000/svg"><path d="M5 13.5A4.5 4.5 0 0 1 9.5 9h8.2c1.3 0 2.5.55 3.36 1.5l1.9 2.15h15.54A4.5 4.5 0 0 1 43 17.15v17.35A4.5 4.5 0 0 1 38.5 39h-29A4.5 4.5 0 0 1 5 34.5v-21z" fill="currentColor"/><path d="M5 20h38v14.5A4.5 4.5 0 0 1 38.5 39h-29A4.5 4.5 0 0 1 5 34.5V20z" fill="#ffffff" fill-opacity=".2"/></svg>',
		video: '<svg viewBox="0 0 48 48" fill="none" xmlns="http://www.w3.org/2000/svg"><circle cx="24" cy="24" r="19" stroke="currentColor" stroke-width="3"/><path d="M20 16.5l13 7.5-13 7.5v-15z" fill="currentColor"/></svg>',
		image: '<svg viewBox="0 0 48 48" fill="none" xmlns="http://www.w3.org/2000/svg"><rect x="6" y="9" width="36" height="30" rx="6" stroke="currentColor" stroke-width="3"/><circle cx="17" cy="19" r="3.2" fill="currentColor"/><path d="M9 35l10-10 7 7 5-5 8 8" stroke="currentColor" stroke-width="3" stroke-linecap="round" stroke-linejoin="round"/></svg>',
		audio: '<svg viewBox="0 0 48 48" fill="none" xmlns="http://www.w3.org/2000/svg"><path d="M21 32V12l17-3.5V29" stroke="currentColor" stroke-width="3" stroke-linecap="round" stroke-linejoin="round"/><circle cx="16.5" cy="32.5" r="5" fill="currentColor"/><circle cx="33.5" cy="29" r="5" fill="currentColor"/></svg>',
		doc: '<svg viewBox="0 0 48 48" fill="none" xmlns="http://www.w3.org/2000/svg"><path d="M12 6h16l9 9v25a3 3 0 0 1-3 3H12a3 3 0 0 1-3-3V9a3 3 0 0 1 3-3z" stroke="currentColor" stroke-width="3" stroke-linejoin="round"/><path d="M28 6v9h9" stroke="currentColor" stroke-width="3" stroke-linejoin="round"/><path d="M16 25h16M16 32h11" stroke="currentColor" stroke-width="3" stroke-linecap="round"/></svg>',
		archive: '<svg viewBox="0 0 48 48" fill="none" xmlns="http://www.w3.org/2000/svg"><rect x="6" y="9" width="36" height="30" rx="4" stroke="currentColor" stroke-width="3"/><path d="M6 18h36" stroke="currentColor" stroke-width="3"/><path d="M21 13h6" stroke="currentColor" stroke-width="3" stroke-linecap="round"/><rect x="19" y="24" width="10" height="9" rx="2" fill="currentColor"/></svg>',
		other: '<svg viewBox="0 0 48 48" fill="none" xmlns="http://www.w3.org/2000/svg"><path d="M12 6h16l9 9v25a3 3 0 0 1-3 3H12a3 3 0 0 1-3-3V9a3 3 0 0 1 3-3z" stroke="currentColor" stroke-width="3" stroke-linejoin="round"/><path d="M28 6v9h9" stroke="currentColor" stroke-width="3" stroke-linejoin="round"/></svg>'
	};

	function esc(s) {
		return String(s == null ? '' : s).replace(/[&<>"']/g, function (c) {
			return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c];
		});
	}

	function attr(s) {
		return esc(s);
	}

	function closest(el, sel) {
		while (el && el !== document) {
			if (el.nodeType === 1 && el.matches && el.matches(sel)) {
				return el;
			}
			el = el.parentNode;
		}
		return null;
	}

	function extOf(name) {
		var s = String(name || '');
		var i = s.lastIndexOf('.');
		if (i <= 0 || i === s.length - 1) {
			return '';
		}
		return s.substring(i + 1).toLowerCase();
	}

	function kindOf(ext) {
		if (VIDEO_EXT[ext]) return 'video';
		if (IMAGE_EXT[ext]) return 'image';
		if (AUDIO_EXT[ext]) return 'audio';
		if (ARCHIVE_EXT[ext]) return 'archive';
		if (DOC_EXT[ext]) return 'doc';
		return 'other';
	}

	function dateShort(s) {
		if (!s) return '';
		var m = String(s).match(/(\d{4})年(\d{1,2})月(\d{1,2})日/);
		if (!m) return String(s);
		return m[1] + '-' + (m[2].length < 2 ? '0' + m[2] : m[2]) + '-' + (m[3].length < 2 ? '0' + m[3] : m[3]);
	}

	function fmtSize(v) {
		if (typeof window.formatFileSize === 'function') {
			try {
				return window.formatFileSize(v);
			} catch (e) {}
		}
		var n = parseInt(v, 10) || 0;
		if (n < 1024) return n + 'B';
		if (n < 1048576) return (n / 1024).toFixed(1) + 'KB';
		if (n < 1073741824) return (n / 1048576).toFixed(1) + 'MB';
		if (n < 1099511627776) return (n / 1073741824).toFixed(1) + 'GB';
		return (n / 1099511627776).toFixed(1) + 'TB';
	}

	function hasAuth(fv, auth) {
		var list = fv && fv.authList;
		if (!list) return false;
		if (typeof window.checkAuth === 'function') {
			try {
				return !!window.checkAuth(list, auth);
			} catch (e) {}
		}
		return list.indexOf(auth) >= 0;
	}

	function findItem(fv, id) {
		if (!fv || !id) return null;
		var i;
		var folders = fv.folderList || [];
		for (i = 0; i < folders.length; i++) {
			if (folders[i].folderId === id) {
				return { folder: true, item: folders[i], name: folders[i].folderName };
			}
		}
		var files = fv.fileList || [];
		for (i = 0; i < files.length; i++) {
			if (files[i].fileId === id) {
				return { folder: false, item: files[i], name: files[i].fileName };
			}
		}
		return null;
	}

	/* 主操作：与原始表格中“播放/查看/预览/播放音频”按钮的条件保持一致 */
	var TEXT_VIEWABLE = ['md', 'markdown', 'json', 'xml', 'log', 'csv', 'tsv', 'yml', 'yaml', 'ini', 'conf', 'properties', 'java', 'js', 'ts', 'py', 'c', 'cpp', 'h', 'go', 'rs', 'sql', 'sh', 'bat', 'html', 'htm', 'css', 'vue', 'php', 'rb', 'toml', 'env'];
	function isTextViewable(ext) { return TEXT_VIEWABLE.indexOf(ext) >= 0; }

	function primaryMeta(fv, name, isFolder) {
		if (isFolder) {
			return { label: '打开', icon: 'glyphicon-folder-open' };
		}
		var ext = extOf(name);
		var ff = fv && (fv.enableFFMPEG === true || fv.enableFFMPEG === 'true');
		if (ext === 'mp4') return { label: '播放', icon: 'glyphicon-play' };
		if (ext === 'webm' || ext === 'mov' || ext === 'avi' || ext === 'wmv' || ext === 'mkv' || ext === 'flv') {
			return ff ? { label: '播放', icon: 'glyphicon-play' } : null;
		}
		if (ext === 'jpg' || ext === 'jpeg' || ext === 'gif' || ext === 'png' || ext === 'bmp') {
			return { label: '查看', icon: 'glyphicon-picture' };
		}
		if (ext === 'pdf' || ext === 'docx' || ext === 'txt' || ext === 'ppt' || ext === 'pptx' || isTextViewable(ext)) {
			return { label: '预览', icon: 'glyphicon-eye-open' };
		}
		if (ext === 'mp3' || ext === 'wav' || ext === 'ogg' || ext === 'flac' || ext === 'aac' || ext === 'm4a') {
			return { label: '播放', icon: 'glyphicon-play' };
		}
		return null;
	}

	function dispatchOpen(fv, id, name, isFolder) {
		if (isFolder) {
			if (typeof window.entryFolder === 'function') window.entryFolder(id);
			return;
		}
		var ext = extOf(name);
		if (ext === 'mp4' || ext === 'webm' || ext === 'mov' || ext === 'avi' || ext === 'wmv' || ext === 'mkv' || ext === 'flv') {
			if (ext === 'mp4' || primaryMeta(fv, name, false)) {
				if (typeof window.playVideo === 'function') window.playVideo(id);
				return;
			}
		}
		if (ext === 'jpg' || ext === 'jpeg' || ext === 'gif' || ext === 'png' || ext === 'bmp') {
			if (typeof window.showPicture === 'function') window.showPicture(id);
			return;
		}
		if (ext === 'pdf') {
			if (typeof window.pdfView === 'function') window.pdfView(id);
			return;
		}
		if (ext === 'docx') {
			if (typeof window.docxView === 'function') window.docxView(id);
			return;
		}
		if (ext === 'txt' || isTextViewable(ext)) {
			if (typeof window.txtView === 'function') window.txtView(id);
			return;
		}
		if (ext === 'ppt' || ext === 'pptx') {
			if (typeof window.pptView === 'function') window.pptView(id);
			return;
		}
		if (ext === 'mp3' || ext === 'wav' || ext === 'ogg' || ext === 'flac' || ext === 'aac' || ext === 'm4a') {
			if (typeof window.playAudio === 'function') window.playAudio(id);
			return;
		}
		if (typeof window.showDownloadModel === 'function') window.showDownloadModel(id, name);
	}

	/* ---------------- 顶部信息（面包屑 / 统计 / 搜索提示） ---------------- */
	function updateChrome(fv) {
		if (!fv || !fv.folder) return;
		var folder = fv.folder;
		var folders = fv.folderList || [];
		var files = fv.fileList || [];

		var nameEl = document.getElementById('currentFolderName');
		if (nameEl) {
			nameEl.textContent = (folder.folderName === 'ROOT' ? '根目录' : folder.folderName);
		}

		var stats = document.getElementById('kfStats');
		if (stats) {
			var parts = [];
			if (folders.length > 0) parts.push('<b>' + folders.length + '</b> 个文件夹');
			if (files.length > 0 || folders.length === 0) parts.push('<b>' + files.length + '</b> 个文件');
			stats.innerHTML = parts.join('<span class="kf-sep">·</span>');
		}

		var isRoot = folder.folderId === 'root';
		var upBtn = document.getElementById('kfUpBtn');
		if (upBtn) upBtn.style.display = isRoot ? 'none' : '';

		var crumbs = document.getElementById('kfCrumbs');
		if (crumbs) {
			var html = '';
			if (!isRoot) {
				html += '<button type="button" class="kf-backbtn" onclick="returnPF()" title="返回上一级" aria-label="返回上一级"><span class="glyphicon glyphicon-menu-left"></span></button>';
			}
			html += '<span class="kf-crumb-label">当前位置</span>';
			html += '<a class="kf-crumb" href="javascript:void(0);" onclick="showFolderView(\'root\')"><span class="glyphicon glyphicon-home"></span> 根目录</a>';
			var parents = fv.parentList || [];
			for (var i = 0; i < parents.length; i++) {
				var c = parents[i];
				if (c.folderId === 'root') continue;
				html += '<span class="kf-crumb-sep">/</span><a class="kf-crumb" href="javascript:void(0);" onclick="showFolderView(\'' + attr(c.folderId) + '\')">' + esc(c.folderName) + '</a>';
			}
			if (folder.folderId !== 'root') {
				html += '<span class="kf-crumb-sep">/</span><span class="kf-crumb kf-crumb-cur">' + esc(folder.folderName) + '</span>';
			}
			crumbs.innerHTML = html;
		}

		var tip = document.getElementById('kfSearchTip');
		if (tip) {
			if (fv.keyWorld) {
				tip.style.display = '';
				tip.textContent = '搜索“' + fv.keyWorld + '” · 共 ' + (folders.length + files.length) + ' 项结果';
			} else {
				tip.style.display = 'none';
				tip.textContent = '';
			}
		}
	}

	function setEmpty(isEmpty, fv) {
		document.body.classList.toggle('is-empty', !!isEmpty);
		var t = document.getElementById('kfEmptyTitle');
		var s = document.getElementById('kfEmptySub');
		var searching = !!(fv && fv.keyWorld);
		if (t) t.textContent = searching ? '没有找到匹配的内容' : '这里还没有内容';
		if (s) s.textContent = searching ? '换个关键词试试，或在搜索框输入 all:关键词 进行全局搜索' : '上传文件或新建文件夹，开始整理你的文件';
	}

	function clearTableBody() {
		var tb = document.getElementById('foldertable');
		if (tb) tb.innerHTML = '';
	}

	function clearGrid() {
		var g = document.getElementById('kfGrid');
		if (g) g.innerHTML = '';
	}

	/* ---------------- 网格卡片 ---------------- */
	function actBtn(act, icon, label, extraClass) {
		return '<button type="button" class="kf-act' + (extraClass ? ' ' + extraClass : '') + '" data-act="' + act + '">'
			+ '<span class="glyphicon ' + icon + '"></span>' + (label ? ' ' + label : '') + '</button>';
	}

	function thumbInnerFor(kind, ext, labelExt, extra) {
		var html = '<div class="kf-fallback">' + (ICON[kind] || ICON.other);
		if (labelExt && ext) {
			html += '<span class="kf-fallback-ext">' + esc(ext.slice(0, 5)) + '</span>';
		}
		html += '</div>' + (extra || '');
		return html;
	}

	function folderCardHTML(f) {
		return '<div class="kf-card kf-card-folder filerow" id="' + attr(f.folderId) + '" iskfolder="true" data-kind="folder">'
			+ '<div class="kf-thumb" data-kind="folder">'
			+ thumbInnerFor('folder', '', false)
			+ '<div class="kf-thumb-acts"><button type="button" class="kf-open" data-act="open" title="打开文件夹" aria-label="打开文件夹"><span class="glyphicon glyphicon-folder-open"></span></button></div>'
			+ '<span class="kf-check"><span class="glyphicon glyphicon-ok"></span></span>'
			+ '</div>'
			+ '<div class="kf-info"><div class="kf-name" title="' + attr(f.folderName) + '">' + esc(f.folderName) + '</div>'
			+ '<div class="kf-meta"><span class="kf-meta-size">文件夹</span><span class="kf-meta-date">' + esc(dateShort(f.folderCreationDate)) + '</span></div></div>'
			+ '</div>';
	}

	function fileCardHTML(fi, fv, canL) {
		var ext = extOf(fi.fileName);
		var kind = kindOf(ext);
		var id = fi.fileId;
		var canCapture = canL && kind === 'video' && CAPTURE_EXT[ext] === 1;
		var canImg = canL && kind === 'image' && ext !== 'svg' && ext !== 'ico' && ext !== 'heic' && ext !== 'avif';
		var labelExt = kind === 'doc' || kind === 'archive' || kind === 'other' || kind === 'image';

		var extra = '';
		if (canImg) {
			extra += '<img class="kf-thumbimg" loading="lazy" decoding="async" alt="" src="homeController/downloadFile.do?fileId=' + encodeURIComponent(id) + '">';
		}
		if (canCapture) {
			extra += '<div class="kf-skel"></div>';
		}

		var thumbAttrs = 'data-kind="' + kind + '"';
		if (ext) thumbAttrs += ' data-ext="' + attr(ext.slice(0, 10)) + '"';
		if (kind === 'video') thumbAttrs += ' data-file-id="' + attr(id) + '"';

		var badge = ext ? '<span class="kf-type">' + esc(ext.toUpperCase()) + '</span>' : '';

		var pm = primaryMeta(fv, fi.fileName, false);
		var actBtns = '';
		if (canL) {
			var ic = pm ? pm.icon : 'glyphicon-cloud-download';
			var lb = pm ? pm.label : '下载';
			actBtns += '<button type="button" class="kf-open" data-act="open" title="' + attr(lb) + '" aria-label="' + attr(lb) + '"><span class="glyphicon ' + ic + '"></span></button>';
			actBtns += '<button type="button" class="kf-quick" data-act="download" title="下载" aria-label="下载"><span class="glyphicon glyphicon-cloud-download"></span></button>';
		}
		var actsHtml = actBtns ? '<div class="kf-thumb-acts">' + actBtns + '</div>' : '';

		return '<div class="kf-card kf-card-file filerow" id="' + attr(id) + '" data-kind="' + kind + '">'
			+ '<div class="kf-thumb" ' + thumbAttrs + '>'
			+ thumbInnerFor(kind, ext, labelExt, extra)
			+ badge
			+ '<span class="kf-dur"></span>'
			+ actsHtml
			+ '<span class="kf-check"><span class="glyphicon glyphicon-ok"></span></span>'
			+ '</div>'
			+ '<div class="kf-info"><div class="kf-name" title="' + attr(fi.fileName) + '">' + esc(fi.fileName) + '</div>'
			+ '<div class="kf-meta"><span class="kf-meta-size">' + fmtSize(fi.fileSize) + '</span><span class="kf-meta-date">' + esc(dateShort(fi.fileCreationDate)) + '</span></div></div>'
			+ '</div>';
	}

	function renderGrid(fv) {
		var grid = document.getElementById('kfGrid');
		if (!grid) return;
		var folders = fv.folderList || [];
		var files = fv.fileList || [];
		var canL = hasAuth(fv, 'L');
		var isEmpty = folders.length === 0 && files.length === 0;
		setEmpty(isEmpty, fv);
		if (isEmpty) {
			grid.innerHTML = '';
			return;
		}
		var html = [];
		var i;
		for (i = folders.length - 1; i >= 0; i--) {
			html.push(folderCardHTML(folders[i]));
		}
		for (i = files.length - 1; i >= 0; i--) {
			html.push(fileCardHTML(files[i], fv, canL));
		}
		grid.innerHTML = html.join('');
		bindImageThumbs(grid);
		observeVideoThumbs(grid);
	}

	function bindImageThumbs(root) {
		var imgs = root.querySelectorAll('img.kf-thumbimg');
		for (var i = 0; i < imgs.length; i++) {
			(function (img) {
				var holder = img.parentNode;
				var ok = function () {
					holder.classList.add('kf-thumb-loaded');
				};
				var bad = function () {
					holder.classList.add('kf-thumb-fail');
				};
				if (img.complete) {
					if (img.naturalWidth > 0) ok(); else bad();
				}
				img.addEventListener('load', ok);
				img.addEventListener('error', bad);
			})(imgs[i]);
		}
	}

	/* ---------------- 视频首帧缩略图 ---------------- */
	var thumbCache = {};
	var thumbFailed = {};
	var videoPending = {};
	var videoQueue = [];
	var videoActive = 0;
	var VIDEO_MAX = 2;
	var activeVideoCancels = {};

	function observeVideoThumbs(root) {
		var nodes = root.querySelectorAll('.kf-thumb[data-kind="video"], .kf-rowthumb[data-kind="video"]');
		if (!nodes.length) return;
		var list = [];
		for (var i = 0; i < nodes.length; i++) {
			var n = nodes[i];
			var id = n.getAttribute('data-file-id');
			if (!id) continue;
			if (thumbCache[id]) {
				applyVideoThumb(n, thumbCache[id]);
				continue;
			}
			if (thumbFailed[id]) {
				n.classList.add('kf-thumb-fail');
				continue;
			}
			if (!n.querySelector('.kf-skel')) continue;
			list.push(n);
		}
		if (!list.length) return;
		if (!('IntersectionObserver' in window)) {
			for (var j = 0; j < list.length; j++) enqueueVideoThumb(list[j]);
			return;
		}
		if (!state.io) {
			state.io = new IntersectionObserver(function (entries) {
				entries.forEach(function (en) {
					if (en.isIntersecting) {
						state.io.unobserve(en.target);
						enqueueVideoThumb(en.target);
					}
				});
			}, { rootMargin: '120px 0px' });
		}
		for (var k = 0; k < list.length; k++) {
			state.io.observe(list[k]);
		}
	}

	function enqueueVideoThumb(el) {
		var id = el.getAttribute('data-file-id');
		if (!id) return;
		if (thumbCache[id]) {
			applyVideoThumb(el, thumbCache[id]);
			return;
		}
		if (thumbFailed[id]) {
			el.classList.add('kf-thumb-fail');
			return;
		}
		if (videoPending[id]) {
			videoPending[id].push(el);
			return;
		}
		videoPending[id] = [el];
		videoQueue.push(id);
		pumpVideoQueue();
	}

	function pumpVideoQueue() {
		// 后台标签页不抓取视频缩略图，避免多标签时占满浏览器的同站连接数
		if (document.hidden) return;
		while (videoActive < VIDEO_MAX && videoQueue.length) {
			(function () {
				var id = videoQueue.shift();
				videoActive++;
				var cancel = captureVideoFrame(id, function (res) {
					videoActive--;
					delete activeVideoCancels[id];
					if (res === '__paused__') {
						// 标签页切到后台：保留队列与占位，等回到前台继续，不标记失败
						videoQueue.unshift(id);
						if (!document.hidden) setTimeout(pumpVideoQueue, 0);
						return;
					}
					var els = videoPending[id] || [];
					delete videoPending[id];
					if (res) {
						thumbCache[id] = res;
						for (var i = 0; i < els.length; i++) applyVideoThumb(els[i], res);
						applyVideoThumbToAll(id, res);
					} else {
						thumbFailed[id] = true;
						for (var j = 0; j < els.length; j++) els[j].classList.add('kf-thumb-fail');
					}
					pumpVideoQueue();
				});
				if (cancel) activeVideoCancels[id] = cancel;
			})();
		}
	}

	function bindVideoVisibility() {
		try {
			document.addEventListener('visibilitychange', function () {
				if (document.hidden) {
					var ids = Object.keys(activeVideoCancels);
					for (var i = 0; i < ids.length; i++) {
						var fn = activeVideoCancels[ids[i]];
						if (fn) { try { fn(); } catch (e) {} }
					}
				} else {
					var grid = document.getElementById('kfGrid');
					if (grid) observeVideoThumbs(grid);
					pumpVideoQueue();
				}
			});
		} catch (e) {}
	}

	function applyVideoThumb(el, res) {
		if (!el || el.classList.contains('kf-thumb-loaded')) return;
		if (res.url) {
			el.style.backgroundImage = 'url("' + res.url + '")';
			el.classList.add('kf-thumb-loaded');
		}
		var dur = el.querySelector('.kf-dur');
		if (dur && res.duration && isFinite(res.duration) && res.duration > 0) {
			dur.textContent = formatDuration(res.duration);
			dur.classList.add('has-dur');
		}
		var skel = el.querySelector('.kf-skel');
		if (skel && skel.parentNode) skel.parentNode.removeChild(skel);
	}

	function applyVideoThumbToAll(id, res) {
		var nodes = document.querySelectorAll('.kf-thumb[data-kind="video"], .kf-rowthumb[data-kind="video"]');
		for (var i = 0; i < nodes.length; i++) {
			if (nodes[i].getAttribute('data-file-id') === id) {
				applyVideoThumb(nodes[i], res);
			}
		}
	}

	function formatDuration(sec) {
		sec = Math.round(sec);
		var h = Math.floor(sec / 3600);
		var m = Math.floor((sec % 3600) / 60);
		var s = sec % 60;
		var mm = (m < 10 ? '0' : '') + m;
		var ss = (s < 10 ? '0' : '') + s;
		if (h > 0) {
			return h + ':' + mm + ':' + ss;
		}
		return mm + ':' + ss;
	}

	function captureVideoFrame(fileId, cb) {
		var finished = false;
		var tries = 0;
		var duration = 0;
		var video = document.createElement('video');
		video.muted = true;
		video.playsInline = true;
		video.setAttribute('playsinline', '');
		video.preload = 'metadata';
		var timer = setTimeout(function () {
			finish(null);
		}, 25000);

		function finish(res) {
			if (finished) return;
			finished = true;
			clearTimeout(timer);
			try {
				video.removeAttribute('src');
				video.load();
			} catch (e) {}
			cb(res);
		}

		function pickTime() {
			if (duration <= 0) return 0.1;
			if (duration < 2) return duration * 0.4;
			return Math.min(duration * 0.12, 4);
		}

		function secondTime() {
			if (duration <= 0) return 1;
			return Math.max(1, Math.min(duration * 0.3, duration * 0.5));
		}

		function seekTo(t) {
			try {
				video.currentTime = Math.max(0.05, t);
			} catch (e) {
				finish(null);
			}
		}

		video.addEventListener('error', function () {
			finish(null);
		});

		video.addEventListener('loadedmetadata', function () {
			duration = (isFinite(video.duration) && video.duration > 0) ? video.duration : 0;
			if (!video.videoWidth || !video.videoHeight) {
				finish(null);
				return;
			}
			seekTo(tries === 0 ? pickTime() : secondTime());
		});

		video.addEventListener('seeked', function () {
			try {
				var vw = video.videoWidth;
				var vh = video.videoHeight;
				if (!vw || !vh) {
					finish(null);
					return;
				}
				var W = 480;
				var H = Math.max(2, Math.round(W * vh / vw));
				var canvas = document.createElement('canvas');
				canvas.width = W;
				canvas.height = H;
				var ctx = canvas.getContext('2d');
				ctx.drawImage(video, 0, 0, W, H);
				if (tries === 0 && duration > 6 && isTooDark(ctx, W, H)) {
					tries = 1;
					seekTo(secondTime());
					return;
				}
				finish({ url: canvas.toDataURL('image/jpeg', 0.72), duration: duration });
			} catch (e) {
				finish(null);
			}
		});

		video.src = 'homeController/downloadFile.do?fileId=' + encodeURIComponent(fileId);
		return function () {
			finish('__paused__');
		};
	}

	function isTooDark(ctx, w, h) {
		try {
			var d = ctx.getImageData(0, 0, w, h).data;
			var sum = 0;
			var n = 0;
			for (var i = 0; i < d.length; i += 4 * 37) {
				sum += 0.299 * d[i] + 0.587 * d[i + 1] + 0.114 * d[i + 2];
				n++;
			}
			return n > 0 && (sum / n) < 14;
		} catch (e) {
			return false;
		}
	}

	/* ---------------- 网格事件 ---------------- */
	function gridOpen(card) {
		var id = card.id;
		var isFolder = card.getAttribute('iskfolder') === 'true';
		if (isFolder) {
			dispatchOpen(state.fv || window.folderView, id, '', true);
			return;
		}
		var found = findItem(state.fv || window.folderView, id);
		if (!found) return;
		dispatchOpen(state.fv || window.folderView, id, found.name, false);
	}

	function gridAction(card, act) {
		if (act === 'open') {
			gridOpen(card);
			return;
		}
		if (act === 'download') {
			var found = findItem(state.fv || window.folderView, card.id);
			if (found && typeof window.showDownloadModel === 'function') {
				window.showDownloadModel(card.id, found.name);
			}
		}
	}

	function updateSelectBar() {
		var count = document.querySelectorAll('.filerow.info').length;
		var cnt = document.getElementById('kfSelCount');
		if (cnt) cnt.textContent = count;
		var dl = document.getElementById('kfSelDownloadBtn');
		var del = document.getElementById('kfSelDeleteBtn');
		if (dl) dl.disabled = (count === 0);
		if (del) del.disabled = (count === 0);
	}

	function enterSelectMode() {
		if (state.selecting) return;
		state.selecting = true;
		document.body.classList.add('kf-selecting');
		var tx = document.getElementById('kfSelectToggleTx');
		if (tx) tx.textContent = '完成';
		var btn = document.getElementById('kfSelectToggleBtn');
		if (btn) btn.classList.add('active');
		var fv = state.fv || window.folderView;
		var canZip = fv && (fv.enableDownloadZip === true || fv.enableDownloadZip === 'true') && hasAuth(fv, 'L');
		var canDel = fv && hasAuth(fv, 'D');
		var dl = document.getElementById('kfSelDownloadBtn');
		var del = document.getElementById('kfSelDeleteBtn');
		if (dl) dl.style.display = canZip ? '' : 'none';
		if (del) del.style.display = canDel ? '' : 'none';
		updateSelectBar();
	}

	function exitSelectMode() {
		if (!state.selecting) return;
		state.selecting = false;
		document.body.classList.remove('kf-selecting');
		var tx = document.getElementById('kfSelectToggleTx');
		if (tx) tx.textContent = '选择';
		var btn = document.getElementById('kfSelectToggleBtn');
		if (btn) btn.classList.remove('active');
		var els = document.querySelectorAll('.filerow.info');
		for (var i = 0; i < els.length; i++) els[i].classList.remove('info');
		updateSelectBar();
	}

	function toggleSelectEl(el) {
		if (!el) return;
		el.classList.toggle('info');
		updateSelectBar();
	}

	function bindSelectionUI() {
		var tgl = document.getElementById('kfSelectToggleBtn');
		if (tgl) tgl.addEventListener('click', function () {
			if (state.selecting) exitSelectMode(); else enterSelectMode();
		});
		var all = document.getElementById('kfSelAllBtn');
		if (all) all.addEventListener('click', function () {
			if (typeof window.checkallfile === 'function') window.checkallfile();
			updateSelectBar();
		});
		var dl = document.getElementById('kfSelDownloadBtn');
		if (dl) {
			dl.addEventListener('click', function () {
				if (document.querySelectorAll('.filerow.info').length === 0) return;
				if (typeof window.showDownloadAllCheckedModel === 'function') window.showDownloadAllCheckedModel();
			});
		}
		var del = document.getElementById('kfSelDeleteBtn');
		if (del) {
			del.addEventListener('click', function () {
				if (document.querySelectorAll('.filerow.info').length === 0) return;
				if (typeof window.showDeleteAllCheckedModel === 'function') window.showDeleteAllCheckedModel();
			});
		}
	}

	/* 触屏长按进入多选（移动端单击 = 直接打开） */
	function bindLongPress(container, selector, onLongPress) {
		var timer = null, x0 = 0, y0 = 0, target = null;
		function cancel() {
			if (timer) { clearTimeout(timer); timer = null; }
			target = null;
		}
		container.addEventListener('pointerdown', function (e) {
			if (!state.touch || e.pointerType === 'mouse') return;
			var el = closest(e.target, selector);
			if (!el || closest(e.target, '[data-act]')) return;
			cancel();
			x0 = e.clientX; y0 = e.clientY; target = el;
			timer = setTimeout(function () {
				timer = null;
				var elNow = target;
				target = null;
				if (!elNow) return;
				suppressClickUntil = Date.now() + 700;
				try { if (navigator.vibrate) navigator.vibrate(18); } catch (err) {}
				onLongPress(elNow);
			}, 550);
		});
		container.addEventListener('pointermove', function (e) {
			if (!timer) return;
			if (Math.abs(e.clientX - x0) > 10 || Math.abs(e.clientY - y0) > 10) cancel();
		});
		container.addEventListener('pointerup', cancel);
		container.addEventListener('pointercancel', cancel);
		container.addEventListener('pointerleave', cancel);
		container.addEventListener('contextmenu', function (e) {
			if (state.touch && closest(e.target, selector)) e.preventDefault();
		});
	}

	function bindGridEvents() {
		var grid = document.getElementById('kfGrid');
		if (!grid) return;
		grid.addEventListener('click', function (e) {
			var card = closest(e.target, '.kf-card');
			if (!card) return;
			if (Date.now() < suppressClickUntil) { e.preventDefault(); return; }
			var btn = closest(e.target, '[data-act]');
			if (btn) {
				e.preventDefault();
				e.stopPropagation();
				if (state.selecting && btn.getAttribute('data-act') === 'open') {
					toggleSelectEl(card);
					return;
				}
				gridAction(card, btn.getAttribute('data-act'));
				return;
			}
			if (state.selecting) {
				e.preventDefault();
				toggleSelectEl(card);
				return;
			}
			if (state.touch) {
				if (Date.now() < suppressClickUntil) return;
				gridOpen(card);
				return;
			}
			if (typeof window.checkfile === 'function') window.checkfile(e, card.id);
		});
		grid.addEventListener('dblclick', function (e) {
			if (state.touch) return;
			var card = closest(e.target, '.kf-card');
			if (!card) return;
			if (closest(e.target, '[data-act]')) return;
			if (e.shiftKey) {
				if (typeof window.checkConsFile === 'function') window.checkConsFile(e, card.id);
				return;
			}
			gridOpen(card);
		});
		bindLongPress(grid, '.kf-card', function (card) {
			if (!state.selecting) enterSelectMode();
			toggleSelectEl(card);
		});
	}

	/* ---------------- 列表视图 ---------------- */
	function upRowHTML() {
		return '<tr class="kf-uprod filerow-up"><td><button type="button" class="kf-namebtn" data-act="up">'
			+ '<span class="kf-rowicon" data-kind="folder">' + ICON.folder + '</span>'
			+ '<span class="kf-nametext">返回上一级</span></button></td>'
			+ '<td class="hidden-xs kf-col-date">--</td><td class="kf-col-size">--</td>'
			+ '<td class="hidden-xs kf-col-owner">--</td><td class="kf-col-act">--</td></tr>';
	}

	function folderRowHTML(f, canD, canR, canO) {
		var acts = '';
		if (canD) acts += actBtn('delete', 'glyphicon-remove', '删除', 'kf-act-danger');
		if (canR) acts += actBtn('rename', 'glyphicon-wrench', '编辑');
		if (canO) acts += actBtn('locate', 'glyphicon-sunglasses', '定位');
		if (!acts) acts = '--';
		return '<tr class="filerow" id="' + attr(f.folderId) + '" iskfolder="true">'
			+ '<td><button type="button" class="kf-namebtn" data-act="open">'
			+ '<span class="kf-rowicon" data-kind="folder">' + ICON.folder + '</span>'
			+ '<span class="kf-nametext">' + esc(f.folderName) + '</span></button></td>'
			+ '<td class="hidden-xs kf-col-date">' + esc(f.folderCreationDate || '--') + '</td>'
			+ '<td class="kf-col-size">--</td>'
			+ '<td class="hidden-xs kf-col-owner">' + esc(f.folderCreator || '--') + '</td>'
			+ '<td class="kf-col-act"><div class="kf-acts">' + acts + '</div></td></tr>';
	}

	function rowThumbHTML(fi, kind, ext, canL) {
		var id = fi.fileId;
		var canCapture = canL && kind === 'video' && CAPTURE_EXT[ext] === 1;
		var canImg = canL && kind === 'image' && ext !== 'svg' && ext !== 'ico' && ext !== 'heic' && ext !== 'avif';
		var attrs = 'data-kind="' + kind + '"';
		if (ext) attrs += ' data-ext="' + attr(ext.slice(0, 10)) + '"';
		if (kind === 'video') attrs += ' data-file-id="' + attr(id) + '"';
		var extra = '';
		if (canImg) {
			extra += '<img class="kf-thumbimg" loading="lazy" decoding="async" alt="" src="homeController/downloadFile.do?fileId=' + encodeURIComponent(id) + '">';
		}
		if (canCapture) {
			extra += '<div class="kf-skel"></div>';
		}
		return '<span class="kf-rowthumb" ' + attrs + '>'
			+ '<span class="kf-fallback">' + (ICON[kind] || ICON.other) + '</span>'
			+ extra
			+ '</span>';
	}

	function fileRowHTML(fi, fv, canL, canD, canR, canO, showChain) {
		var ext = extOf(fi.fileName);
		var kind = kindOf(ext);
		var acts = '';
		if (canL) acts += actBtn('download', 'glyphicon-cloud-download', '下载');
		if (canL) {
			var pm = primaryMeta(fv, fi.fileName, false);
			if (pm) acts += actBtn('open', pm.icon, pm.label);
		}
		if (canD) acts += actBtn('delete', 'glyphicon-remove', '删除', 'kf-act-danger');
		if (canR) acts += actBtn('rename', 'glyphicon-wrench', '重命名');
		if (canO) acts += actBtn('locate', 'glyphicon-sunglasses', '定位');
		if (canL && showChain) acts += actBtn('chain', 'glyphicon-link', '链接');
		if (!acts) acts = '--';
		var iconHtml = rowThumbHTML(fi, kind, ext, canL);
		return '<tr class="filerow" id="' + attr(fi.fileId) + '">'
			+ '<td><button type="button" class="kf-namebtn" data-act="open">' + iconHtml
			+ '<span class="kf-nametext">' + esc(fi.fileName) + '</span></button></td>'
			+ '<td class="hidden-xs kf-col-date">' + esc(fi.fileCreationDate || '--') + '</td>'
			+ '<td class="kf-col-size">' + fmtSize(fi.fileSize) + '</td>'
			+ '<td class="hidden-xs kf-col-owner">' + esc(fi.fileCreator || '--') + '</td>'
			+ '<td class="kf-col-act"><div class="kf-acts">' + acts + '</div></td></tr>';
	}

	function renderList(fv) {
		var tb = document.getElementById('foldertable');
		if (!tb) return;
		var folders = fv.folderList || [];
		var files = fv.fileList || [];
		var canL = hasAuth(fv, 'L');
		var canD = hasAuth(fv, 'D');
		var canR = hasAuth(fv, 'R');
		var canO = hasAuth(fv, 'O');
		var showChain = fv.showFileChain === true || fv.showFileChain === 'true';
		var isEmpty = folders.length === 0 && files.length === 0;
		setEmpty(isEmpty, fv);
		var html = [];
		var pp = window.parentpath;
		if (pp != null && pp != 'null') {
			html.push(upRowHTML());
		}
		var i;
		for (i = folders.length - 1; i >= 0; i--) {
			html.push(folderRowHTML(folders[i], canD, canR, canO));
		}
		for (i = files.length - 1; i >= 0; i--) {
			html.push(fileRowHTML(files[i], fv, canL, canD, canR, canO, showChain));
		}
		tb.innerHTML = html.join('');
		bindImageThumbs(tb);
		observeVideoThumbs(tb);
	}

	function listOpen(id, isFolder) {
		var fv = state.fv || window.folderView;
		if (isFolder) {
			dispatchOpen(fv, id, '', true);
			return;
		}
		var found = findItem(fv, id);
		if (!found) return;
		dispatchOpen(fv, id, found.name, false);
	}

	function listAction(tr, id, act) {
		var fv = state.fv || window.folderView;
		var isFolder = tr.getAttribute('iskfolder') === 'true';
		var found = findItem(fv, id);
		var name = found ? found.name : '';
		var item = found ? found.item : null;
		switch (act) {
			case 'open':
				listOpen(id, isFolder);
				break;
			case 'download':
				if (typeof window.showDownloadModel === 'function') window.showDownloadModel(id, name);
				break;
			case 'delete':
				if (isFolder) {
					if (typeof window.showDeleteFolderModel === 'function') window.showDeleteFolderModel(id, name);
				} else {
					if (typeof window.showDeleteFileModel === 'function') window.showDeleteFileModel(id, name);
				}
				break;
			case 'rename':
				if (isFolder) {
					if (typeof window.showRenameFolderModel === 'function') {
						window.showRenameFolderModel(id, name, item ? item.folderConstraint : 0);
					}
				} else {
					if (typeof window.showRenameFileModel === 'function') window.showRenameFileModel(id, name);
				}
				break;
			case 'locate':
				if (isFolder) {
					if (typeof window.showFolderView === 'function' && item) window.showFolderView(item.folderParent, id);
				} else {
					if (typeof window.showFolderView === 'function' && item) window.showFolderView(item.fileParentFolder, id);
				}
				break;
			case 'chain':
				if (typeof window.getFileChain === 'function') window.getFileChain(id, name);
				break;
		}
	}

	function bindListEvents() {
		var tb = document.getElementById('foldertable');
		if (!tb) return;
		tb.addEventListener('click', function (e) {
			var tr = closest(e.target, 'tr');
			if (!tr) return;
			if (Date.now() < suppressClickUntil) { e.preventDefault(); return; }
			if (tr.classList.contains('kf-uprod')) {
				if (typeof window.returnPF === 'function') window.returnPF();
				return;
			}
			if (!tr.classList.contains('filerow')) return;
			var btn = closest(e.target, '[data-act]');
			if (btn) {
				e.preventDefault();
				e.stopPropagation();
				var act = btn.getAttribute('data-act');
				if (state.selecting && act === 'open') {
					toggleSelectEl(tr);
					return;
				}
				listAction(tr, tr.id, act);
				return;
			}
			if (state.selecting) {
				e.preventDefault();
				toggleSelectEl(tr);
				return;
			}
			if (state.touch) {
				if (Date.now() < suppressClickUntil) return;
				listOpen(tr.id, tr.getAttribute('iskfolder') === 'true');
				return;
			}
			if (typeof window.checkfile === 'function') window.checkfile(e, tr.id);
		});
		tb.addEventListener('dblclick', function (e) {
			if (state.touch) return;
			var tr = closest(e.target, 'tr');
			if (!tr || !tr.classList.contains('filerow')) return;
			if (closest(e.target, '[data-act]')) return;
			if (e.shiftKey) {
				if (typeof window.checkConsFile === 'function') window.checkConsFile(e, tr.id);
				return;
			}
			listOpen(tr.id, tr.getAttribute('iskfolder') === 'true');
		});
		bindLongPress(tb, 'tr.filerow', function (tr) {
			if (!state.selecting) enterSelectMode();
			toggleSelectEl(tr);
		});
	}

	/* ---------------- 视图模式 ---------------- */
	function setMode(mode, persist) {
		state.mode = mode === 'list' ? 'list' : 'grid';
		document.body.classList.remove('view-grid', 'view-list');
		document.body.classList.add('view-' + state.mode);
		var segs = document.querySelectorAll('#kfViewToggle .kf-seg-btn');
		for (var i = 0; i < segs.length; i++) {
			segs[i].classList.toggle('active', segs[i].getAttribute('data-view') === state.mode);
		}
		if (persist !== false) {
			try {
				localStorage.setItem(LS_KEY, state.mode);
			} catch (e) {}
		}
		var fv = state.fv || window.folderView;
		if (fv && fv.folder) {
			updateChrome(fv);
			if (state.mode === 'list') {
				clearGrid();
				renderList(fv);
			} else {
				renderGrid(fv);
				clearTableBody();
			}
		}
	}

	/* ---------------- 接管原表格渲染 ---------------- */
	function mergeRemaining(fv, remainingFV) {
		function has(arr, key, id) {
			for (var i = arr.length - 1; i >= 0; i--) {
				if (arr[i][key] === id) return true;
			}
			return false;
		}
		if (remainingFV.folderList && remainingFV.folderList.length > 0) {
			for (var i = remainingFV.folderList.length - 1; i >= 0; i--) {
				var f = remainingFV.folderList[i];
				if (!has(fv.folderList || [], 'folderId', f.folderId)) {
					fv.folderList.unshift(f);
				}
			}
		}
		if (remainingFV.fileList && remainingFV.fileList.length > 0) {
			for (var j = remainingFV.fileList.length - 1; j >= 0; j--) {
				var fi = remainingFV.fileList[j];
				if (!has(fv.fileList || [], 'fileId', fi.fileId)) {
					fv.fileList.unshift(fi);
				}
			}
		}
	}

	function renderCurrent(fv) {
		if (state.selecting) exitSelectMode();
		state.fv = fv;
		updateChrome(fv);
		if (state.mode === 'list') {
			clearGrid();
			renderList(fv);
		} else {
			renderGrid(fv);
			clearTableBody();
		}
	}

	window.showFolderTable = function (fv) {
		fv = fv || window.folderView;
		if (!fv) return;
		renderCurrent(fv);
	};

	window.updateFolderTable = function (remainingFV) {
		var fv = window.folderView;
		if (!fv || !remainingFV) return;
		mergeRemaining(fv, remainingFV);
		if (typeof window.updateTheFolderInfo === 'function') window.updateTheFolderInfo();
		renderCurrent(fv);
	};

	function fixFolderTitleTrigger() {
		var a = document.getElementById('filetableheadera');
		if (a) {
			a.setAttribute('data-toggle', 'modal');
			a.setAttribute('data-target', '#folderInfoModal');
			a.classList.remove('filetableheaderstyle');
		}
		var m = document.getElementById('mdropdownicon');
		if (m) m.textContent = '';
	}

	window.changeFilesTableStyle = function () {
		fixFolderTitleTrigger();
	};

	/* ---------------- 初始化 ---------------- */
	function init() {
		state.touch = !!(window.matchMedia && window.matchMedia('(hover: none), (pointer: coarse)').matches);
		bindGridEvents();
		bindListEvents();
		bindSelectionUI();
		bindVideoVisibility();

		var seg = document.getElementById('kfViewToggle');
		if (seg) {
			seg.addEventListener('click', function (e) {
				var btn = closest(e.target, '.kf-seg-btn');
				if (btn) setMode(btn.getAttribute('data-view'));
			});
		}

		var si = document.getElementById('sreachKeyWordIn');
		if (si) {
			si.addEventListener('keydown', function (e) {
				var k = e.key || '';
				if (k === 'Enter' || e.keyCode === 13) {
					e.preventDefault();
					if (typeof window.doSearchFile === 'function') window.doSearchFile();
				}
			});
		}

		setMode(state.mode, false);
		fixFolderTitleTrigger();
		window.addEventListener('resize', function () {
			setTimeout(fixFolderTitleTrigger, 0);
		});
	}

	if (document.readyState === 'loading') {
		document.addEventListener('DOMContentLoaded', init);
	} else {
		init();
	}
})();
