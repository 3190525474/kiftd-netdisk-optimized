/* KIFT 用户端扩展：收藏/最近/标签、回收站、分享、通知中心、用量、拖拽并发上传 */
(function () {
	'use strict';
	if (!/(home\.html|\/$)/.test(location.pathname)) return;

	function q(id) { return document.getElementById(id); }
	function all(sel, root) { return Array.prototype.slice.call((root || document).querySelectorAll(sel)); }
	function esc(s) {
		return String(s == null ? '' : s).replace(/[&<>"']/g, function (c) {
			return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c];
		});
	}
	function fmtSize(v) {
		v = Number(v) || 0;
		if (v >= 1073741824) return (v / 1073741824).toFixed(2) + ' GB';
		if (v >= 1048576) return (v / 1048576).toFixed(1) + ' MB';
		if (v >= 1024) return Math.round(v / 1024) + ' KB';
		return v + ' B';
	}
	function fmtTime(ms) {
		if (!ms) return '';
		var d = new Date(Number(ms));
		function p(n) { return n < 10 ? '0' + n : '' + n; }
		return d.getFullYear() + '-' + p(d.getMonth() + 1) + '-' + p(d.getDate()) + ' ' + p(d.getHours()) + ':' + p(d.getMinutes());
	}
	function post(url, data) {
		return new Promise(function (resolve) {
			var xhr = new XMLHttpRequest();
			xhr.open('POST', url, true);
			xhr.setRequestHeader('Content-Type', 'application/x-www-form-urlencoded; charset=UTF-8');
			xhr.onreadystatechange = function () {
				if (xhr.readyState !== 4) return;
				if (xhr.status !== 200) { resolve({ ok: false, msg: '网络错误(' + xhr.status + ')' }); return; }
				try { resolve(JSON.parse(xhr.responseText)); }
				catch (e) { resolve({ ok: false, msg: '响应解析失败' }); }
			};
			var body = [];
			for (var k in (data || {})) {
				if (Object.prototype.hasOwnProperty.call(data, k)) {
					body.push(encodeURIComponent(k) + '=' + encodeURIComponent(data[k] == null ? '' : data[k]));
				}
			}
			xhr.send(body.join('&'));
		});
	}
	function copyText(text) {
		if (navigator.clipboard && navigator.clipboard.writeText) {
			navigator.clipboard.writeText(text).then(function () {}, function () { fallbackCopy(text); });
		} else fallbackCopy(text);
	}
	function fallbackCopy(text) {
		var ta = document.createElement('textarea');
		ta.value = text;
		ta.style.position = 'fixed'; ta.style.left = '-9999px';
		document.body.appendChild(ta); ta.select();
		try { document.execCommand('copy'); } catch (e) {}
		document.body.removeChild(ta);
	}
	function qrHtml(url, cell) {
		try {
			if (typeof window.qrcode !== 'function') return '<div class="kf-xmsg">二维码组件未加载</div>';
			var qr = window.qrcode(0, 'M');
			qr.addData(url);
			qr.make();
			return qr.createImgTag(cell || 4, 4, '二维码');
		} catch (e) {
			return '<div class="kf-xmsg">二维码生成失败</div>';
		}
	}
	function showQR(title, desc, url) {
		openX(title, desc, '<div style="text-align:center;">'
			+ '<div style="display:inline-block;padding:10px;background:#fff;border-radius:14px;border:1px solid #e4e9f2;line-height:0;">' + qrHtml(url, 5) + '</div>'
			+ '<div class="kf-xshare-out" style="margin-top:12px;text-align:left;">' + esc(url) + '</div>'
			+ '<div class="kf-xrow" style="justify-content:center;margin-top:10px;"><button type="button" class="kf-xbtn kf-xbtn-primary" id="kfQrCopy">复制链接</button></div></div>');
		var c = q('kfQrCopy');
		if (c) c.addEventListener('click', function () { copyText(url); toast('链接已复制'); });
	}
	function toast(msg, bad) {
		var t = document.createElement('div');
		t.className = 'kf-xtoast' + (bad ? ' bad' : '');
		t.textContent = msg;
		t.style.cssText = 'position:fixed;left:50%;bottom:34px;transform:translateX(-50%);z-index:2500;padding:9px 16px;border-radius:10px;font-size:13px;color:#fff;background:' + (bad ? '#c62828' : '#1f2d47') + ';box-shadow:0 8px 24px rgba(0,0,0,.25);max-width:80vw;text-align:center;';
		document.body.appendChild(t);
		setTimeout(function () { if (t.parentNode) t.parentNode.removeChild(t); }, 2400);
	}
	function ensureModal() {
		var m = q('kfXModal');
		if (m) return m;
		m = document.createElement('div');
		m.id = 'kfXModal';
		m.className = 'kf-xmodal-backdrop';
		m.innerHTML = '<div class="kf-xmodal" role="dialog" aria-modal="true">'
			+ '<div class="kf-xm-head" style="display:flex;justify-content:space-between;align-items:flex-start;gap:10px;">'
			+ '<div><h3 id="kfxTitle">--</h3><p class="kf-xm-desc" id="kfxDesc"></p></div>'
			+ '<button type="button" class="kf-xbtn kf-xbtn-ghost" id="kfxClose">关闭</button></div>'
			+ '<div id="kfxBody"></div></div>';
		document.body.appendChild(m);
		m.addEventListener('click', function (e) { if (e.target === m) m.classList.remove('show'); });
		q('kfxClose').addEventListener('click', function () { m.classList.remove('show'); });
		document.addEventListener('keydown', function (e) {
			if (e.key === 'Escape' && m.classList.contains('show')) m.classList.remove('show');
		});
		return m;
	}
	function openX(title, desc, bodyHtml) {
		var m = ensureModal();
		q('kfxTitle').textContent = title || '';
		q('kfxDesc').textContent = desc || '';
		var oldBody = q('kfxBody');
		var fresh = document.createElement('div');
		fresh.id = 'kfxBody';
		fresh.innerHTML = bodyHtml || '';
		if (oldBody && oldBody.parentNode) oldBody.parentNode.replaceChild(fresh, oldBody);
		m.classList.add('show');
		return fresh;
	}
	function currentFolder() {
		var fv = window.folderView || {};
		return fv.folder || {};
	}
	function itemName(id) {
		var fv = window.folderView || {};
		var arr = (fv.folderList || []);
		for (var i = 0; i < arr.length; i++) if (arr[i].folderId === id) return arr[i].folderName;
		arr = (fv.fileList || []);
		for (var j = 0; j < arr.length; j++) if (arr[j].fileId === id) return arr[j].fileName;
		return '';
	}
	function openItem(it) {
		if (!it || !it.exists && it.exists !== undefined) { toast('目标已不存在，可能已被删除', true); return; }
		ensureModal().classList.remove('show');
		if (it.type === 'folder') {
			if (typeof window.showFolderView === 'function') window.showFolderView(it.id);
		} else {
			var id = it.id, name = it.name || '';
			var ext = (name.lastIndexOf('.') >= 0 ? name.slice(name.lastIndexOf('.') + 1) : '').toLowerCase();
			if (ext === 'pdf' && typeof window.pdfView === 'function') { window.pdfView(id); return; }
			if ((ext === 'png' || ext === 'jpg' || ext === 'jpeg' || ext === 'gif' || ext === 'webp' || ext === 'bmp') && typeof window.showPicture === 'function') { window.showPicture(id); return; }
			if ((ext === 'mp4' || ext === 'webm' || ext === 'ogg' || ext === 'mov') && typeof window.playVideo === 'function') { window.playVideo(id); return; }
			if ((ext === 'mp3' || ext === 'wav' || ext === 'flac' || ext === 'aac' || ext === 'm4a' || ext === 'ogg') && typeof window.playAudio === 'function') { window.playAudio(id); return; }
			if (ext === 'txt' && typeof window.txtView === 'function') { window.txtView(id); return; }
			if (ext === 'docx' && typeof window.docxView === 'function') { window.docxView(id); return; }
			if ((ext === 'ppt' || ext === 'pptx') && typeof window.pptView === 'function') { window.pptView(id); return; }
			if (typeof window.showDownloadModel === 'function') window.showDownloadModel(id, name);
		}
	}

	// ================= 收藏 / 最近 / 标签 =================
	var favIds = {};

	function refreshFavMarks() {
		all('[data-xfav]').forEach(function (b) {
			b.classList.toggle('on', !!favIds[b.getAttribute('data-xfav')]);
			b.innerHTML = favIds[b.getAttribute('data-xfav')] ? '<span class="glyphicon glyphicon-star"></span>' : '<span class="glyphicon glyphicon-star-empty"></span>';
			b.title = favIds[b.getAttribute('data-xfav')] ? '取消收藏' : '收藏';
		});
	}
	function loadFavIds() {
		return post('/homeController/extras/favorites.ajax', {}).then(function (r) {
			if (r && r.ok && r.items) {
				favIds = {};
				r.items.forEach(function (it) { favIds[it.id] = true; });
				refreshFavMarks();
			}
		});
	}
	function toggleFav(id, type, name) {
		return post('/homeController/extras/fav.ajax', { id: id, type: type, name: name }).then(function (r) {
			if (!r || !r.ok) { toast((r && r.msg) || '操作失败', true); return; }
			if (r.favorited) favIds[id] = true; else delete favIds[id];
			refreshFavMarks();
			toast(r.msg || '已更新收藏');
			if (q('kfXModal') && q('kfXModal').classList.contains('show') && q('kfxTitle').textContent === '我的收藏') showFavorites();
		});
	}

	function showFavorites() {
		openX('我的收藏', '收藏的文件/文件夹按账户保存；可为收藏项设置标签，点击名称打开。', '<div class="kf-xempty">加载中...</div>');
		post('/homeController/extras/favorites.ajax', {}).then(function (r) {
			var body = q('kfxBody');
			if (!r || !r.ok) { body.innerHTML = '<div class="kf-xempty">' + esc((r && r.msg) || '加载失败') + '</div>'; return; }
			var items = r.items || [];
			if (!items.length) { body.innerHTML = '<div class="kf-xempty">暂无收藏。将鼠标悬停在文件/文件夹卡片上，点击星标即可收藏。</div>'; return; }
			body.innerHTML = '<div class="kf-xlist">' + items.map(function (it) {
				return '<div class="kf-xitem" data-item="' + esc(it.id) + '" data-type="' + esc(it.type) + '" data-name="' + esc(it.name) + '">'
					+ '<span class="ic"><span class="glyphicon ' + (it.type === 'folder' ? 'glyphicon-folder-close' : 'glyphicon-file') + '"></span></span>'
					+ '<div class="meta"><div class="name">' + esc(it.name || '（未命名）') + (it.exists === false ? ' <span class="kf-xmsg">[已失效]</span>' : '') + '</div>'
					+ '<div class="sub">' + (it.type === 'folder' ? '文件夹' : '文件') + ' · 收藏于 ' + fmtTime(it.createdAt) + ' · <span class="kf-xtags" data-tags-for="' + esc(it.id) + '"></span></div></div>'
					+ '<div class="ops"><button type="button" class="kf-xbtn" data-op="open">打开</button>'
					+ '<button type="button" class="kf-xbtn" data-op="tag">标签</button>'
					+ '<button type="button" class="kf-xbtn kf-xbtn-danger" data-op="unfav">取消收藏</button></div></div>';
			}).join('') + '</div>';
			items.forEach(function (it) {
				post('/homeController/extras/tags.ajax', { id: it.id }).then(function (tr) {
					var el = body.querySelector('[data-tags-for="' + cssEsc(it.id) + '"]');
					if (!el) return;
					var tags = (tr && tr.tags) || [];
					el.innerHTML = tags.length ? tags.map(function (t) { return '<span class="kf-xbtn" style="padding:1px 6px;font-size:11px;">' + esc(t) + '</span>'; }).join(' ') : '<span style="color:#9aa6bc">无标签</span>';
				});
			});
			body.addEventListener('click', function (e) {
				var btn = e.target.closest ? e.target.closest('button[data-op]') : null;
				if (!btn) return;
				var row = btn.closest('.kf-xitem');
				if (!row) return;
				var id = row.getAttribute('data-item'), type = row.getAttribute('data-type'), name = row.getAttribute('data-name');
				var op = btn.getAttribute('data-op');
				if (op === 'open') openItem({ id: id, type: type, name: name, exists: true });
				else if (op === 'unfav') toggleFav(id, type, name);
				else if (op === 'tag') {
					var cur = '';
					post('/homeController/extras/tags.ajax', { id: id }).then(function (tr) {
						cur = ((tr && tr.tags) || []).join(', ');
						var nv = window.prompt('输入标签（多个用逗号分隔，最多 10 个，每个不超过 24 字）：', cur);
						if (nv === null) return;
						post('/homeController/extras/tags.ajax', { id: id, set: nv }).then(function (sr) {
							toast((sr && sr.ok) ? '标签已更新' : ((sr && sr.msg) || '更新失败'), !(sr && sr.ok));
							showFavorites();
						});
					});
				}
			}, { once: false });
		});
	}
	function cssEsc(s) { return String(s == null ? '' : s).replace(/["\\]/g, '\\$&'); }

	function showRecent() {
		openX('最近访问', '记录当前账户最近打开的文件夹与预览/下载的文件（最多 50 条）。', '<div class="kf-xempty">加载中...</div>');
		post('/homeController/extras/recent.ajax', {}).then(function (r) {
			var body = q('kfxBody');
			if (!r || !r.ok) { body.innerHTML = '<div class="kf-xempty">' + esc((r && r.msg) || '请先登录') + '</div>'; return; }
			var items = r.items || [];
			if (!items.length) { body.innerHTML = '<div class="kf-xempty">暂无访问记录</div>'; return; }
			body.innerHTML = '<div class="kf-xlist">' + items.map(function (it) {
				return '<div class="kf-xitem" data-item="' + esc(it.id) + '" data-type="' + esc(it.type) + '" data-name="' + esc(it.name) + '">'
					+ '<span class="ic"><span class="glyphicon ' + (it.type === 'folder' ? 'glyphicon-folder-close' : 'glyphicon-file') + '"></span></span>'
					+ '<div class="meta"><div class="name">' + esc(it.name || '（未命名）') + (it.exists === false ? ' <span class="kf-xmsg">[已失效]</span>' : '') + '</div>'
					+ '<div class="sub">' + (it.type === 'folder' ? '文件夹' : '文件') + ' · ' + fmtTime(it.at) + '</div></div>'
					+ '<div class="ops"><button type="button" class="kf-xbtn" data-op="open">打开</button></div></div>';
			}).join('') + '</div>';
			body.querySelectorAll('button[data-op="open"]').forEach(function (btn) {
				btn.addEventListener('click', function () {
					var row = btn.closest('.kf-xitem');
					openItem({ id: row.getAttribute('data-item'), type: row.getAttribute('data-type'), name: row.getAttribute('data-name'), exists: true });
				});
			});
		});
	}

	// ================= 回收站 =================
	function showRecycle() {
		openX('回收站', '删除的文件/文件夹会先进入回收站；普通用户仅看到自己的条目，管理员可查看全部。到期条目自动清理。', '<div class="kf-xempty">加载中...</div>');
		post('/homeController/extras/recycleList.ajax', {}).then(function (r) {
			var body = q('kfxBody');
			if (!r || !r.ok) { body.innerHTML = '<div class="kf-xempty">' + esc((r && r.msg) || '请先登录后使用回收站') + '</div>'; return; }
			var items = r.items || [];
			var head = '<div class="kf-xrow" style="justify-content:space-between;margin-bottom:6px;">'
				+ '<span class="kf-xm-desc" style="margin:0;">保留 ' + (r.retentionDays > 0 ? r.retentionDays + ' 天' : '已关闭（新删除不再进入回收站）') + (r.adminAll ? ' · 管理员视图（全部账户）' : '') + '</span>'
				+ (items.length ? '<button type="button" class="kf-xbtn kf-xbtn-danger" id="kfRecycleClear">清空回收站</button>' : '') + '</div>';
			if (!items.length) { body.innerHTML = head + '<div class="kf-xempty">回收站是空的</div>'; return; }
			body.innerHTML = head + '<div class="kf-xlist">' + items.map(function (it) {
				return '<div class="kf-xitem" data-id="' + esc(it.id) + '">'
					+ '<span class="ic"><span class="glyphicon ' + (it.type === 'folder' ? 'glyphicon-folder-close' : 'glyphicon-file') + '"></span></span>'
					+ '<div class="meta"><div class="name">' + esc(it.name || '（未命名）') + '</div>'
					+ '<div class="sub">' + (it.type === 'folder' ? '文件夹' : '文件') + ' · ' + fmtSize(it.size) + ' · 原位置：' + esc(it.parentName || it.originalParent || '根目录')
					+ (r.adminAll && it.owner ? ' · 删除者：' + esc(it.owner) : '') + ' · 删除于 ' + fmtTime(it.createdAt) + '</div></div>'
					+ '<div class="ops"><button type="button" class="kf-xbtn kf-xbtn-primary" data-op="restore">恢复</button>'
					+ '<button type="button" class="kf-xbtn kf-xbtn-danger" data-op="purge">彻底删除</button></div></div>';
			}).join('') + '</div>';
			body.addEventListener('click', function (e) {
				var btn = e.target.closest ? e.target.closest('button') : null;
				if (!btn) return;
				if (btn.id === 'kfRecycleClear') {
					if (!window.confirm('确定清空回收站吗？所有条目将被彻底删除且无法恢复。')) return;
					post('/homeController/extras/recycleClear.ajax', {}).then(function (cr) {
						toast((cr && cr.msg) || '已清空', !(cr && cr.ok));
						showRecycle(); reloadCurrent();
					});
					return;
				}
				var row = btn.closest('.kf-xitem');
				if (!row) return;
				var id = row.getAttribute('data-id');
				var op = btn.getAttribute('data-op');
				if (op === 'restore') {
					btn.disabled = true;
					post('/homeController/extras/recycleRestore.ajax', { id: id }).then(function (rr) {
						toast((rr && rr.msg) || '已恢复', !(rr && rr.ok));
						showRecycle();
						reloadCurrent();
					});
				} else if (op === 'purge') {
					if (!window.confirm('彻底删除后无法恢复，确定继续吗？')) return;
					post('/homeController/extras/recycleDelete.ajax', { id: id }).then(function (dr) {
						toast((dr && dr.msg) || '已彻底删除', !(dr && dr.ok));
						showRecycle();
					});
				}
			});
		});
	}

	// ================= 分享 =================
	function openShareModal(id, type, name) {
		var body = openX('创建分享链接', '生成公开访问链接，可设置提取码、有效期与下载次数；对方无需登录即可通过链接下载。',
			'<div class="kf-xfield"><label>分享对象</label><input value="' + esc(name || '') + '" disabled></div>'
			+ '<div class="kf-xrow">'
			+ '<div class="kf-xfield" style="flex:1 1 160px;"><label>提取码（选填，留空不需要）</label><input id="kfShPwd" maxlength="32" placeholder="例如 8888"></div>'
			+ '<div class="kf-xfield" style="flex:1 1 140px;"><label>有效期</label><select id="kfShExp"><option value="24">1 天</option><option value="168" selected>7 天</option><option value="720">30 天</option><option value="0">永久有效</option></select></div>'
			+ '<div class="kf-xfield" style="flex:1 1 130px;"><label>最多下载次数（0=不限）</label><input id="kfShMax" type="number" min="0" value="0"></div>'
			+ '</div><div class="kf-xrow kf-xrow-end"><button type="button" class="kf-xbtn kf-xbtn-primary" id="kfShGo">生成分享链接</button></div>'
			+ '<div id="kfShOut"></div>');
		q('kfShGo').addEventListener('click', function () {
			var btn = q('kfShGo');
			btn.disabled = true; btn.textContent = '生成中...';
			post('/homeController/extras/shareCreate.ajax', {
				kind: type, targetId: id, password: q('kfShPwd').value.trim(),
				expireHours: q('kfShExp').value, maxDownloads: q('kfShMax').value || '0'
			}).then(function (r) {
				btn.disabled = false; btn.textContent = '生成分享链接';
				if (!r || !r.ok) { toast((r && r.msg) || '创建失败', true); return; }
				var url = location.origin + r.url;
				q('kfShOut').innerHTML = '<div class="kf-xshare-out"><b>分享链接已生成</b>'
					+ '<div id="kfShUrl" style="margin-bottom:8px;">' + esc(url) + '</div>'
					+ '<div class="kf-xrow"><button type="button" class="kf-xbtn kf-xbtn-primary" id="kfShCopy">复制链接</button>'
					+ '<a class="kf-xbtn" href="' + esc(r.url) + '" target="_blank" rel="noopener">打开分享页</a>'
					+ (r.hasPassword ? '<span class="kf-xmsg">已设置提取码</span>' : '') + '</div>'
					+ '<div style="text-align:center;margin-top:12px;"><div style="font-size:12px;color:#7d8aa3;margin-bottom:6px;">手机扫码打开分享</div>'
					+ '<div style="display:inline-block;padding:8px;background:#fff;border-radius:12px;border:1px solid #e4e9f2;line-height:0;">' + qrHtml(url, 4) + '</div></div></div>';
				q('kfShCopy').addEventListener('click', function () { copyText(url); toast('链接已复制'); });
			});
		});
	}

	function showMyShares() {
		openX('我的分享', '管理已生成的分享链接；可复制链接、打开分享页或取消分享。', '<div class="kf-xempty">加载中...</div>');
		post('/homeController/extras/shareList.ajax', {}).then(function (r) {
			var body = q('kfxBody');
			if (!r || !r.ok) { body.innerHTML = '<div class="kf-xempty">' + esc((r && r.msg) || '请先登录') + '</div>'; return; }
			var items = r.items || [];
			var head = '<div class="kf-xrow" style="justify-content:space-between;margin-bottom:6px;">'
				+ '<span class="kf-xm-desc" style="margin:0;">共 ' + items.length + ' 个分享</span>'
				+ '<button type="button" class="kf-xbtn" id="kfShareCurFolder">分享当前文件夹</button></div>';
			if (!items.length) { body.innerHTML = head + '<div class="kf-xempty">暂无分享记录</div>'; bindCur(); return; }
			body.innerHTML = head + '<div class="kf-xlist">' + items.map(function (it) {
				var exp = it.expireAt > 0 ? ('到期 ' + fmtTime(it.expireAt)) : '永久有效';
				var dl = it.maxDownloads > 0 ? (it.downloads + '/' + it.maxDownloads + ' 次下载') : (it.downloads + ' 次下载');
				return '<div class="kf-xitem" data-token="' + esc(it.token) + '">'
					+ '<span class="ic"><span class="glyphicon ' + (it.kind === 'folder' ? 'glyphicon-folder-close' : 'glyphicon-link') + '"></span></span>'
					+ '<div class="meta"><div class="name">' + esc(it.name || '（未命名）') + (it.expired ? ' <span class="kf-xmsg">[已过期]</span>' : '') + '</div>'
					+ '<div class="sub">' + (it.kind === 'folder' ? '文件夹' : '文件') + ' · ' + exp + ' · ' + dl + (it.hasPassword ? ' · 有提取码' : '') + ' · 创建于 ' + fmtTime(it.createdAt) + '</div></div>'
					+ '<div class="ops"><button type="button" class="kf-xbtn" data-op="copy">复制链接</button>'
					+ '<button type="button" class="kf-xbtn" data-op="qr">二维码</button>'
					+ '<a class="kf-xbtn" href="' + esc(it.url) + '" target="_blank" rel="noopener">打开</a>'
					+ '<button type="button" class="kf-xbtn kf-xbtn-danger" data-op="del">取消</button></div></div>';
			}).join('') + '</div>';
			body.addEventListener('click', function (e) {
				if (e.target && e.target.id === 'kfShareCurFolder') { bindCur(); return; }
				var btn = e.target.closest ? e.target.closest('button[data-op]') : null;
				if (!btn) return;
				var row = btn.closest('.kf-xitem');
				if (!row) return;
				var token = row.getAttribute('data-token');
				var op = btn.getAttribute('data-op');
				if (op === 'copy') {
					var it = items.filter(function (x) { return x.token === token; })[0];
					copyText(location.origin + (it ? it.url : ''));
					toast('链接已复制');
				} else if (op === 'qr') {
					var it2 = items.filter(function (x) { return x.token === token; })[0];
					showQR('分享二维码', '手机扫描二维码即可打开该分享链接' + (it2 && it2.hasPassword ? '（访问时需输入提取码）' : '') + '。', location.origin + (it2 ? it2.url : ''));
				} else if (op === 'del') {
					if (!window.confirm('确定取消该分享吗？取消后原链接立即失效。')) return;
					post('/homeController/extras/shareDelete.ajax', { token: token }).then(function (dr) {
						toast((dr && dr.msg) || '已取消', !(dr && dr.ok));
						showMyShares();
					});
				}
			});
			bindCur();
			function bindCur() {
				var cb = q('kfShareCurFolder');
				if (cb) cb.addEventListener('click', function () {
					var f = currentFolder();
					if (!f.folderId) { toast('无法获取当前文件夹', true); return; }
					openShareModal(f.folderId, 'folder', f.folderName || '当前文件夹');
				});
			}
		});
	}

	// ================= 通知中心 =================
	function refreshNotifyBadge() {
		post('/homeController/extras/notifyList.ajax', {}).then(function (r) {
			if (!r || !r.ok) return;
			var btn = q('kfNotifyBtn');
			if (!btn) return;
			var badge = btn.querySelector('.kf-xbadge');
			var n = Number(r.unread) || 0;
			if (n > 0) {
				if (!badge) { badge = document.createElement('span'); badge.className = 'kf-xbadge'; btn.appendChild(badge); }
				badge.textContent = n > 99 ? '99+' : String(n);
			} else if (badge) badge.parentNode.removeChild(badge);
		});
	}
	function showNotify() {
		openX('通知中心', '账户审核、空间不足、密码变更等系统消息会在这里提示。', '<div class="kf-xempty">加载中...</div>');
		post('/homeController/extras/notifyList.ajax', {}).then(function (r) {
			var body = q('kfxBody');
			if (!r || !r.ok) { body.innerHTML = '<div class="kf-xempty">' + esc((r && r.msg) || '请先登录') + '</div>'; return; }
			var items = r.items || [];
			var head = '<div class="kf-xrow" style="justify-content:space-between;margin-bottom:6px;"><span class="kf-xm-desc" style="margin:0;">未读 ' + (r.unread || 0) + ' 条</span>'
				+ (items.length ? '<button type="button" class="kf-xbtn" id="kfNotifyAll">全部标为已读</button>' : '') + '</div>';
			if (!items.length) { body.innerHTML = head + '<div class="kf-xempty">暂无通知</div>'; refreshNotifyBadge(); return; }
			body.innerHTML = head + '<div class="kf-xlist">' + items.map(function (it) {
				return '<div class="kf-xitem" data-nid="' + esc(it.id) + '" style="' + (it.readAt ? 'opacity:.68;' : '') + '">'
					+ '<span class="ic"><span class="glyphicon ' + (it.readAt ? 'glyphicon-envelope' : 'glyphicon-bell') + '"></span></span>'
					+ '<div class="meta"><div class="name">' + esc(it.title) + (it.readAt ? '' : ' <span class="kf-xbadge" style="vertical-align:middle;">新</span>') + '</div>'
					+ '<div class="sub" style="white-space:normal;line-height:1.55;">' + esc(it.content) + '</div>'
					+ '<div class="sub">' + fmtTime(it.createdAt) + '</div></div></div>';
			}).join('') + '</div>';
			var allBtn = q('kfNotifyAll');
			if (allBtn) allBtn.addEventListener('click', function () {
				post('/homeController/extras/notifyRead.ajax', {}).then(function () { showNotify(); refreshNotifyBadge(); });
			});
			body.querySelectorAll('.kf-xitem[data-nid]').forEach(function (el) {
				el.addEventListener('click', function () {
					post('/homeController/extras/notifyRead.ajax', { id: el.getAttribute('data-nid') }).then(function () {
						el.style.opacity = '.68';
						refreshNotifyBadge();
					});
				});
			});
			refreshNotifyBadge();
		});
	}

	// ================= 存储用量 =================
	var lastStorageAt = 0;
	function loadStorage(force) {
		var now = Date.now();
		if (!force && now - lastStorageAt < 4000) return;
		lastStorageAt = now;
		post('/homeController/extras/storage.ajax', {}).then(function (r) {
			if (!r || !r.ok) return;
			var chip = q('kfStorageChip');
			if (!chip) return;
			if (!r.account) { chip.style.display = 'none'; return; }
			var s = r.storage || {};
			var used = Number(s.usedBytes) || 0;
			if (s.quotaBytes && s.quotaBytes > 0) {
				chip.style.display = '';
				chip.textContent = '已用 ' + fmtSize(used) + ' / ' + fmtSize(s.quotaBytes) + '（' + s.percent + '%）';
				chip.title = '空间配额：账户 ' + r.account + '，共 ' + (s.fileCount || 0) + ' 个文件';
				chip.classList.toggle('over', Number(s.percent) >= 90);
			} else {
				chip.style.display = '';
				chip.textContent = '已用 ' + fmtSize(used);
				chip.title = '未设置空间配额（不限）· 共 ' + (s.fileCount || 0) + ' 个文件';
				chip.classList.remove('over');
			}
		});
	}

	// ================= 卡片/列表行注入星标与分享按钮 =================
	function decorate() {
		all('#kfGrid .kf-card[id]').forEach(function (card) {
			if (card.querySelector(':scope > .kf-xacts')) return;
			var isFolder = card.getAttribute('iskfolder') === 'true' || card.getAttribute('data-kind') === 'folder';
			var id = card.id;
			var name = itemName(id);
			var box = document.createElement('div');
			box.className = 'kf-xacts';
			box.innerHTML = '<button type="button" data-xfav="' + esc(id) + '" data-xtype="' + (isFolder ? 'folder' : 'file') + '" data-xname="' + esc(name) + '"><span class="glyphicon glyphicon-star-empty"></span></button>'
				+ '<button type="button" class="kf-xs-share" data-xshare="' + esc(id) + '" data-xtype="' + (isFolder ? 'folder' : 'file') + '" data-xname="' + esc(name) + '" title="分享"><span class="glyphicon glyphicon-share-alt"></span></button>';
			card.appendChild(box);
		});
		all('#foldertable tr.filerow[id]').forEach(function (tr) {
			if (tr.classList.contains('kf-uprod') || tr.querySelector('.kf-row-xacts')) return;
			var isFolder = tr.getAttribute('iskfolder') === 'true';
			var id = tr.id;
			var name = itemName(id);
			var span = document.createElement('span');
			span.className = 'kf-row-xacts';
			span.innerHTML = '<button type="button" data-xfav="' + esc(id) + '" data-xtype="' + (isFolder ? 'folder' : 'file') + '" data-xname="' + esc(name) + '"><span class="glyphicon glyphicon-star-empty"></span></button>'
				+ '<button type="button" data-xshare="' + esc(id) + '" data-xtype="' + (isFolder ? 'folder' : 'file') + '" data-xname="' + esc(name) + '">分享</button>';
			var acts = tr.querySelector('.kf-acts');
			if (acts) acts.appendChild(span);
			else {
				var tds = tr.querySelectorAll('td');
				if (tds.length) tds[tds.length - 1].appendChild(span);
			}
		});
		refreshFavMarks();
	}
	function decorateDebounced() {
		clearTimeout(decorateDebounced._t);
		decorateDebounced._t = setTimeout(decorate, 40);
	}

	// 捕获阶段处理扩展按钮点击，避免触发卡片/行原有事件
	document.addEventListener('click', function (e) {
		var fav = e.target.closest ? e.target.closest('[data-xfav]') : null;
		if (fav) {
			e.preventDefault(); e.stopPropagation(); e.stopImmediatePropagation();
			toggleFav(fav.getAttribute('data-xfav'), fav.getAttribute('data-xtype'), fav.getAttribute('data-xname'));
			return;
		}
		var sh = e.target.closest ? e.target.closest('[data-xshare]') : null;
		if (sh) {
			e.preventDefault(); e.stopPropagation(); e.stopImmediatePropagation();
			openShareModal(sh.getAttribute('data-xshare'), sh.getAttribute('data-xtype'), sh.getAttribute('data-xname'));
		}
	}, true);

	// 监听打开文件动作 -> 最近访问
	document.addEventListener('click', function (e) {
		var btn = e.target.closest ? e.target.closest('[data-act="open"], [data-act="download"], .kf-open') : null;
		if (!btn || btn.closest('[data-xfav],[data-xshare]')) return;
		var host = btn.closest('.kf-card[id], tr.filerow[id]');
		if (!host) return;
		var isFolder = host.getAttribute('iskfolder') === 'true' || host.getAttribute('data-kind') === 'folder';
		var name = itemName(host.id);
		if (!isFolder && name) {
			post('/homeController/extras/touch.ajax', { id: host.id, type: 'file', name: name });
		}
	}, true);

	function hookFolderView() {
		if (typeof window.showFolderTable === 'function' && !window.showFolderTable._kfWrapped) {
			var orig = window.showFolderTable;
			window.showFolderTable = function (fv) {
				orig.apply(this, arguments);
				onFolderShown(fv);
			};
			window.showFolderTable._kfWrapped = true;
		}
	}
	var lastFolderTouchId = '';
	function onFolderShown(fv) {
		decorateDebounced();
		loadStorage(false);
		if (fv && fv.folder && fv.folder.folderId && fv.folder.folderId !== lastFolderTouchId) {
			lastFolderTouchId = fv.folder.folderId;
			post('/homeController/extras/touch.ajax', { id: fv.folder.folderId, type: 'folder', name: fv.folder.folderName || '' });
		}
	}
	function reloadCurrent() {
		if (typeof window.refreshFolderView === 'function') window.refreshFolderView();
		else if (typeof window.showFolderView === 'function') window.showFolderView(window.locationpath || 'root');
		loadStorage(true);
	}

	// ================= 拖拽并发上传 =================
	var upQueue = [], upActive = 0, upTotal = 0, upDone = 0;
	function ensureUploadUI() {
		if (q('kfDropMask')) return;
		var mask = document.createElement('div');
		mask.id = 'kfDropMask';
		mask.className = 'kf-drop-mask';
		mask.innerHTML = '<div class="kf-drop-box">松开鼠标，上传文件到当前文件夹</div>';
		document.body.appendChild(mask);
		var panel = document.createElement('div');
		panel.id = 'kfUpQueue';
		panel.className = 'kf-upq';
		panel.innerHTML = '<div class="kf-upq-head"><span id="kfUpTitle">上传队列</span><button type="button" class="kf-upq-close" id="kfUpClose" title="收起">×</button></div>'
			+ '<div class="kf-upq-bar"><i id="kfUpBar"></i></div><div class="kf-upq-list" id="kfUpList"></div>';
		document.body.appendChild(panel);
		q('kfUpClose').addEventListener('click', function () { panel.classList.remove('show'); });
	}
	function uploadFmtStatus() {
		upTotal = upDone + upQueue.length + upActive;
		var title = '上传队列：已完成 ' + upDone + (upActive > 0 ? '，上传中 ' + upActive : '') + (upQueue.length ? '，等待 ' + upQueue.length : '');
		if (q('kfUpTitle')) q('kfUpTitle').textContent = title;
		var sum = 0, n = 0;
		all('#kfUpList .kf-upq-item').forEach(function (el) {
			sum += Number(el.getAttribute('data-p') || 0); n++;
		});
		if (q('kfUpBar')) q('kfUpBar').style.width = (n ? Math.round(sum / n) : 0) + '%';
	}
	function enqueueUpload(files) {
		ensureUploadUI();
		var panel = q('kfUpQueue');
		if (!panel) return;
		panel.classList.add('show');
		var arr = Array.prototype.slice.call(files || []);
		if (!arr.length) return;
		var fid = window.locationpath || currentFolder().folderId || 'root';
		arr.forEach(function (f) {
			var job = { file: f, fid: fid, percent: 0, status: '等待' };
			upQueue.push(job);
			var row = document.createElement('div');
			row.className = 'kf-upq-item';
			row.setAttribute('data-p', '0');
			row.innerHTML = '<span>' + esc(f.name) + '</span><span class="st">等待</span>';
			job.row = row;
			q('kfUpList').appendChild(row);
		});
		uploadFmtStatus();
		pumpUpload();
	}
	function pumpUpload() {
		while (upActive < 2 && upQueue.length) {
			var job = upQueue.shift();
			upActive++;
			doUploadJob(job);
		}
	}
	function setJobRow(job, pct, text, cls) {
		job.percent = pct;
		if (job.row) {
			job.row.setAttribute('data-p', String(pct));
			var st = job.row.querySelector('.st');
			if (st) { st.textContent = text; st.className = 'st' + (cls ? ' ' + cls : ''); }
		}
		uploadFmtStatus();
	}
	function finishChunkJob(job, ok, msg) {
		upActive--;
		upDone++;
		if (job.row) {
			job.row.setAttribute('data-p', ok ? '100' : String(job.percent || 0));
			var st = job.row.querySelector('.st');
			if (st) { st.textContent = ok ? '完成' : ('失败：' + (msg || '错误')); st.className = 'st ' + (ok ? 'st-ok' : 'st-err'); }
		}
		uploadFmtStatus();
		pumpUpload();
		if (upActive === 0 && upQueue.length === 0) {
			setTimeout(function () {
				if ((window.locationpath || 'root') === job.fid) reloadCurrent();
				else loadStorage(true);
			}, 250);
		}
	}
	function uploadOneChunk(uploadId, index, total, blob, onProg) {
		return new Promise(function (resolve) {
			var fd = new FormData();
			fd.append('chunk', blob, 'chunk' + index);
			fd.append('uploadId', uploadId);
			fd.append('index', String(index));
			fd.append('total', String(total));
			var xhr = new XMLHttpRequest();
			xhr.open('POST', '/homeController/extras/uploadChunk.ajax', true);
			xhr.upload.onprogress = function (ev) { if (ev.lengthComputable && onProg) onProg(ev.loaded); };
			xhr.onload = function () {
				var ok = false;
				try { ok = JSON.parse(xhr.responseText).ok === true; } catch (e) {}
				resolve(ok);
			};
			xhr.onerror = function () { resolve(false); };
			xhr.send(fd);
		});
	}
	async function doResumableUpload(job) {
		var CHUNK = 4 * 1024 * 1024;
		setJobRow(job, 0, '准备续传...', '');
		var init = await post('/homeController/extras/uploadInit.ajax', { name: job.file.name, size: String(job.file.size), folderId: job.fid });
		if (!init || !init.ok) {
			finishChunkJob(job, false, (init && init.msg) || '初始化失败');
			return;
		}
		var total = Math.ceil(job.file.size / CHUNK);
		var doneMap = {};
		(init.existing || []).forEach(function (i) { doneMap[i] = 1; });
		var doneBytes = 0;
		for (var k = 0; k < total; k++) {
			if (doneMap[k]) doneBytes += Math.min(job.file.size, (k + 1) * CHUNK) - k * CHUNK;
		}
		if (doneBytes > 0) setJobRow(job, Math.floor(doneBytes * 100 / job.file.size), '续传中 ' + Math.floor(doneBytes * 100 / job.file.size) + '%', '');
		for (var i = 0; i < total; i++) {
			if (doneMap[i]) continue;
			var start = i * CHUNK, end = Math.min(job.file.size, start + CHUNK);
			var blob = job.file.slice(start, end);
			var baseBytes = doneBytes;
			var ok = await uploadOneChunk(init.uploadId, i, total, blob, function (loaded) {
				var pct = Math.floor((baseBytes + loaded) * 100 / job.file.size);
				if (pct > 99) pct = 99;
				setJobRow(job, pct, '上传中 ' + pct + '%', '');
			});
			if (!ok) {
				setJobRow(job, Math.floor(doneBytes * 100 / job.file.size), '已中断，重新拖入同一文件可续传', 'st-err');
				finishChunkJob(job, false, '上传中断（已保留分片，可续传）');
				return;
			}
			doneBytes = end;
			setJobRow(job, Math.min(99, Math.floor(doneBytes * 100 / job.file.size)), '上传中 ' + Math.min(99, Math.floor(doneBytes * 100 / job.file.size)) + '%', '');
		}
		setJobRow(job, 99, '合并文件中...', '');
		var fin = await post('/homeController/extras/uploadFinish.ajax', {
			uploadId: init.uploadId, name: job.file.name, size: String(job.file.size), folderId: job.fid, total: String(total)
		});
		if (fin && fin.ok) finishChunkJob(job, true, '');
		else finishChunkJob(job, false, (fin && fin.msg) || '合并失败');
	}
	function doUploadJob(job) {
		if (job.file.size > 8 * 1024 * 1024) { doResumableUpload(job); return; }
		var fd = new FormData();
		fd.append('file', job.file, job.file.name);
		fd.append('folderId', job.fid);
		fd.append('fname', job.file.name);
		fd.append('repeType', 'both');
		if (job.row) { job.row.querySelector('.st').textContent = '上传中'; job.row.querySelector('.st').className = 'st'; }
		var xhr = new XMLHttpRequest();
		xhr.open('POST', '/homeController/douploadFile.ajax', true);
		xhr.upload.onprogress = function (ev) {
			if (ev.lengthComputable) {
				job.percent = Math.round(ev.loaded * 100 / ev.total);
				if (job.row) {
					job.row.setAttribute('data-p', String(job.percent));
					job.row.querySelector('.st').textContent = job.percent + '%';
				}
				uploadFmtStatus();
			}
		};
		function finish(ok, msg) {
			upActive--;
			upDone++;
			if (job.row) {
				job.row.setAttribute('data-p', ok ? '100' : String(job.percent));
				job.row.querySelector('.st').textContent = ok ? '完成' : ('失败：' + (msg || '错误'));
				job.row.querySelector('.st').className = 'st ' + (ok ? 'st-ok' : 'st-err');
			}
			uploadFmtStatus();
			pumpUpload();
			if (upActive === 0 && upQueue.length === 0) {
				setTimeout(function () {
					var cur = window.locationpath || 'root';
					if (cur === job.fid) reloadCurrent();
					else loadStorage(true);
				}, 250);
			}
		}
		xhr.onload = function () {
			var t = xhr.responseText || '';
			if (xhr.status !== 200) { finish(false, 'HTTP ' + xhr.status); return; }
			if (t === 'uploadsuccess') { finish(true); return; }
			if (t === 'quotaExceeded') { finish(false, '超出空间配额'); loadStorage(true); return; }
			if (t === 'filesTotalOutOfLimit') { finish(false, '目录文件数量超限'); return; }
			finish(false, '服务端拒绝');
		};
		xhr.onerror = function () { finish(false, '网络异常'); };
		xhr.send(fd);
	}
	function bindDropUpload() {
		var dragDepth = 0;
		window.addEventListener('dragenter', function (e) {
			if (!e.dataTransfer || Array.prototype.indexOf.call(e.dataTransfer.types || [], 'Files') < 0) return;
			e.preventDefault();
			dragDepth++;
			ensureUploadUI();
			if (q('kfDropMask')) q('kfDropMask').classList.add('show');
		});
		window.addEventListener('dragover', function (e) {
			if (e.dataTransfer && Array.prototype.indexOf.call(e.dataTransfer.types || [], 'Files') >= 0) {
				e.preventDefault();
				e.dataTransfer.dropEffect = 'copy';
			}
		});
		window.addEventListener('dragleave', function (e) {
			if (!e.dataTransfer || Array.prototype.indexOf.call(e.dataTransfer.types || [], 'Files') < 0) return;
			dragDepth = Math.max(0, dragDepth - 1);
			if (dragDepth === 0 && q('kfDropMask')) q('kfDropMask').classList.remove('show');
		});
		window.addEventListener('drop', function (e) {
			if (!e.dataTransfer || !e.dataTransfer.files || !e.dataTransfer.files.length) return;
			e.preventDefault();
			dragDepth = 0;
			if (q('kfDropMask')) q('kfDropMask').classList.remove('show');
			enqueueUpload(e.dataTransfer.files);
		});
	}

	// ================= 初始化 =================
	function injectToolbar() {
		var host = document.querySelector('.kf-header-actions');
		if (!host || q('kfTools')) return;
		var tools = document.createElement('div');
		tools.id = 'kfTools';
		tools.className = 'kf-tools';
		tools.innerHTML = '<button type="button" class="kf-tool-btn" id="kfFavBtn"><span class="glyphicon glyphicon-star"></span> 收藏夹</button>'
			+ '<button type="button" class="kf-tool-btn" id="kfRecentBtn"><span class="glyphicon glyphicon-time"></span> 最近</button>'
			+ '<button type="button" class="kf-tool-btn" id="kfRecycleBtn"><span class="glyphicon glyphicon-trash"></span> 回收站</button>'
			+ '<button type="button" class="kf-tool-btn" id="kfShareBtn"><span class="glyphicon glyphicon-share-alt"></span> 我的分享</button>'
			+ '<button type="button" class="kf-tool-btn" id="kfNotifyBtn"><span class="glyphicon glyphicon-bell"></span> 通知</button>'
			+ '<button type="button" class="kf-tool-btn" id="kfQrBtn"><span class="glyphicon glyphicon-qrcode"></span> 扫码访问</button>'
			+ '<span class="kf-storage-chip" id="kfStorageChip" style="display:none;"></span>';
		host.insertBefore(tools, host.firstChild);
		q('kfFavBtn').addEventListener('click', showFavorites);
		q('kfRecentBtn').addEventListener('click', showRecent);
		q('kfRecycleBtn').addEventListener('click', showRecycle);
		q('kfShareBtn').addEventListener('click', showMyShares);
		q('kfNotifyBtn').addEventListener('click', showNotify);
		q('kfQrBtn').addEventListener('click', function () {
			var url = location.origin + '/home.html';
			var hint = '用手机扫码打开网盘（手机需与服务器处于可互通的网络）；打开后即可在手机端浏览与上传文件。';
			if (/\/\/(127\.0\.0\.1|localhost)(:|\/|$)/.test(location.origin)) {
				hint += '当前地址是本机回环地址，手机无法访问；请先在电脑浏览器改用服务器局域网 IP 访问本页，再重新打开此二维码。';
			}
			showQR('扫码打开 / 手机上传', hint, url);
		});
	}

	function init() {
		injectToolbar();
		hookFolderView();
		bindDropUpload();
		loadFavIds();
		loadStorage(true);
		refreshNotifyBadge();
		var grid = q('kfGrid'), tb = q('foldertable');
		if (window.MutationObserver) {
			var mo = new MutationObserver(decorateDebounced);
			if (grid) mo.observe(grid, { childList: true });
			if (tb) mo.observe(tb, { childList: true });
		}
		decorateDebounced();
		if (window.folderView && window.folderView.folder) onFolderShown(window.folderView);
		setInterval(function () { if (!document.hidden) refreshNotifyBadge(); loadStorage(false); }, 60000);
	}

	if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', init);
	else init();
})();
