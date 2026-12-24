(function () {
	'use strict';

	var state = { accounts: [], site: null, current: null, logs: '', server: null, console: [], security: null, totpSecret: '' };
	var editingOriginal = null;

	function q(id) { return document.getElementById(id); }
	function all(sel, root) { return Array.prototype.slice.call((root || document).querySelectorAll(sel)); }

	function esc(s) {
		return String(s == null ? '' : s).replace(/[&<>"']/g, function (c) {
			return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c];
		});
	}

	function toast(msg, type) {
		var t = q('adToast');
		if (!t) return;
		t.textContent = msg;
		t.className = 'ad-toast show' + (type ? ' ' + type : '');
		clearTimeout(toast._t);
		toast._t = setTimeout(function () { t.className = 'ad-toast'; }, 2600);
	}

	function post(url, params, cb) {
		var xhr = new XMLHttpRequest();
		xhr.open('POST', url, true);
		xhr.setRequestHeader('Content-Type', 'application/x-www-form-urlencoded; charset=UTF-8');
		xhr.onreadystatechange = function () {
			if (xhr.readyState !== 4) return;
			if (xhr.status !== 200) { cb('HTTP ' + xhr.status, null); return; }
			try { cb(null, JSON.parse(xhr.responseText)); } catch (e) { cb('bad json', null); }
		};
		var body = [];
		for (var k in params) {
			if (Object.prototype.hasOwnProperty.call(params, k)) {
				body.push(encodeURIComponent(k) + '=' + encodeURIComponent(params[k] == null ? '' : params[k]));
			}
		}
		xhr.send(body.join('&'));
	}

	function showDeny() {
		var app = q('adApp');
		if (app) app.style.display = 'none';
		var deny = q('adDeny');
		if (deny) deny.classList.add('show');
	}
	function fillAppearance(site) {
		if (!site) return;
		q('setTitle').value = site.siteTitle || '';
		q('setSubtitle').value = site.siteSubtitle || '';
		var accent = site.siteAccent || '#2563eb';
		q('setAccent').value = accent;
		if (/^#[0-9a-fA-F]{6}$/.test(accent)) q('setAccentPicker').value = accent;
		q('setBackground').value = site.siteBackground || '';
		q('setAnnouncement').value = site.siteAnnouncement || '';
		q('setFooter').value = site.siteFooter || '';
		q('setLoginText').value = site.siteLoginText || '';
		q('setBackgrounds').value = (site.siteBackgrounds || []).join('\n');
		q('pvTitle').textContent = site.siteTitle || '';
		q('pvSub').textContent = site.siteSubtitle || '';
	}

	function fillSignup(site) {
		if (!site) return;
		all('input[name="signupMode"]').forEach(function (r) { r.checked = (r.value === site.signupMode); });
		q('signupInvite').value = site.signupInviteCode || '';
		q('signupGroup').value = site.signupGroup || '';
		q('passwordMinLength').value = site.passwordMinLength || 6;
		var auth = String(site.signupAuth || '');
		all('#signupAuthChecks input').forEach(function (c) { c.checked = auth.indexOf(c.value) >= 0; });
	}

	function fillAccess(access) {
		if (!access) return;
		q('setDefaultMaxSize').value = access.defaultMaxSize || '';
		q('setDefaultMaxRate').value = access.defaultMaxRate || '';
		q('setDefaultQuota').value = access.defaultQuota || '';
		q('setIpAllow').value = access.ipAllow || '';
		q('setIpBanned').value = access.ipBanned || '';
		q('setImportAccount').value = (access.importAccount && access.importAccount !== 'SYS_IN') ? access.importAccount : '';
	}

	function pad2(n) { return (n < 10 ? '0' : '') + n; }
	function fmtUptime(sec) {
		sec = Math.max(0, Number(sec) || 0);
		var d = Math.floor(sec / 86400), h = Math.floor((sec % 86400) / 3600), m = Math.floor((sec % 3600) / 60), s = Math.floor(sec % 60);
		if (d > 0) return d + ' 天 ' + h + ' 小时';
		if (h > 0) return h + ' 小时 ' + m + ' 分';
		if (m > 0) return m + ' 分 ' + s + ' 秒';
		return s + ' 秒';
	}
	function fmtBytes(b) {
		b = Number(b) || 0;
		if (b >= 1048576) return (b / 1048576).toFixed(b % 1048576 === 0 ? 0 : 1) + ' MB';
		if (b >= 1024) return Math.round(b / 1024) + ' KB';
		return b + ' B';
	}
	var RESTART_LABEL = {
		port: '端口', 'buff.size': '缓存大小', 'FS.path': '主文件系统路径', 'FS.extend': '扩展存储区',
		'https.enable': 'HTTPS 开关', 'https.port': 'HTTPS 端口', 'https.keypass': 'HTTPS 证书密码',
		'mysql.enable': 'MySQL 开关', 'mysql.url': 'MySQL 地址', 'mysql.user': 'MySQL 用户',
		'mysql.password': 'MySQL 密码', 'mysql.timezone': 'MySQL 时区'
	};
	var LOG_LABEL = { E: '全部(E)', R: '仅异常(R)', N: '不记录(N)' };

	function renderRestartBanner(keys) {
		var b = q('srvRestartBanner');
		if (!keys || !keys.length) { b.style.display = 'none'; b.textContent = ''; return; }
		var names = keys.map(function (k) { return RESTART_LABEL[k] || k; }).join('、');
		b.textContent = '以下已保存设置需要重启服务后才会生效：' + names + '。请点击“重启服务”。';
		b.style.display = '';
	}

	function addExtendRow(p) {
		var box = q('srvExtendList');
		var empty = box.querySelector('.ad-ext-empty');
		if (empty) box.removeChild(empty);
		var row = document.createElement('div');
		row.className = 'ad-ext-row';
		row.innerHTML = '<input class="ad-input mono" maxlength="500" placeholder="例如 /data/kiftd-extend 或 D:/kiftd-extend" value="' + esc(p || '') + '">'
			+ '<button type="button" class="ad-btn small danger" data-ext-remove="1">移除</button>';
		box.appendChild(row);
	}
	function renderExtends(list) {
		var box = q('srvExtendList');
		box.innerHTML = '';
		if (!list || !list.length) {
			box.innerHTML = '<div class="hint ad-ext-empty" style="padding:4px 0;">暂无扩展存储区</div>';
			return;
		}
		list.forEach(function (p) { addExtendRow(p); });
	}
	function collectExtends() {
		return all('#srvExtendList input').map(function (i) { return i.value.trim(); }).filter(function (v) { return v.length > 0; });
	}
	function renderConsole() {
		var el = q('srvConsole');
		if (el) el.textContent = (state.console && state.console.length) ? state.console.join('\n') : '暂无输出信息';
	}

	function fillServer(srv, consoleLines) {
		if (!srv) return;
		state.server = srv;
		var rt = srv.runtime || {}, st = srv.settings || {};
		q('srvRun').textContent = srv.running ? '运行中' : '已停止';
		q('srvPort').textContent = (rt.port || '--') + (rt.httpsEnabled ? ' / HTTPS ' + rt.httpsPort : '');
		q('srvProto').textContent = rt.httpsEnabled ? 'HTTP + HTTPS' : 'HTTP';
		q('srvLog').textContent = LOG_LABEL[rt.logLevel] || rt.logLevel || '--';
		q('srvBufferVal').textContent = fmtBytes(rt.bufferBytes);
		q('srvUptime').textContent = fmtUptime(srv.uptimeSeconds);
		q('srvFs').textContent = rt.fsPath || '--';
		q('srvFs').title = rt.fsPath || '';
		q('srvDb').textContent = rt.dbType || '--';
		q('srvProc').textContent = 'PID ' + (srv.pid || '-') + ' · Java ' + (srv.javaVersion || '-');
		q('srvProc').title = srv.os || '';
		q('srvPortInput').value = st.port;
		q('srvMustLogin').value = String(!!st.mustLogin);
		q('srvVc').value = st.vcLevel || 'STANDARD';
		q('srvBuffer').value = st.bufferKb || 1024;
		q('srvLogLevel').value = st.logLevel || 'E';
		q('srvChangePwd').value = String(!!st.allowChangePassword);
		q('srvFileChain').value = String(!!st.openFileChain);
		q('srvFsPath').value = st.fsPath || 'DEFAULT';
		q('srvFsHint').textContent = '当前生效主路径：' + (rt.fsPath || '--') + '；默认路径：' + (st.defaultFsPath || '--');
		renderExtends(st.extendPaths || []);
		q('srvExtendHint').textContent = '当前已生效 ' + ((rt.extendPaths || []).length) + ' 个，上限 ' + (st.maxExtendStores || 255) + ' 个';
		q('srvHttpsEnable').value = String(!!st.httpsEnable);
		q('srvHttpsPort').value = st.httpsPort || 443;
		q('srvHttpsKeyPass').value = '';
		q('srvHttpsKeyPass').placeholder = st.httpsKeyPassSet ? '已设置，留空保持不变' : '未设置，留空保持不变';
		q('srvIpXff').value = st.ipXff || 'enable';
		q('srvFfmpeg').value = st.videoFfmpeg || 'enable';
		q('srvDownloadZip').value = st.downloadZip || 'enable';
		q('srvWebdav').value = st.webdav || 'enable';
		q('srvRecycleBin').value = st.recycleBin || '';
		if (q('srvRecycleDays')) q('srvRecycleDays').value = (st.recycleDays == null ? 7 : st.recycleDays);
		if (q('policyComplex')) q('policyComplex').value = String(!!st.passwordComplex);
		if (q('policyExpire')) q('policyExpire').value = (st.passwordExpireDays == null ? 0 : st.passwordExpireDays);
		q('srvMysqlEnable').value = String(!!st.mysqlEnable);
		q('srvMysqlUrl').value = st.mysqlUrl || '';
		q('srvMysqlUser').value = st.mysqlUser || '';
		q('srvMysqlPass').value = '';
		q('srvMysqlPass').placeholder = st.mysqlPasswordSet ? '已设置，留空保持不变' : '未设置，留空保持不变';
		q('srvMysqlTz').value = st.mysqlTimezone || '';
		renderRestartBanner(srv.restartRequired || []);
		fillAccess(srv.access || {});
		if (consoleLines) {
			state.console = consoleLines;
			renderConsole();
		}
	}

	function loadServer(quiet) {
		post('/adminApi/getServer.ajax', {}, function (err, data) {
			if (err || !data || !data.ok) { if (!quiet) toast('加载服务器状态失败：' + (err || (data && data.msg) || '网络错误'), 'err'); return; }
			state.server = data.server;
			if (data.server) fillServer(data.server, data.console || []);
			if (!quiet) toast('服务器状态已刷新', 'ok');
		});
	}

	function loadOverview(showOk) {
		post('/adminApi/getOverview.ajax', {}, function (err, data) {
			if (err || !data || !data.ok) { showDeny(); return; }
			state.accounts = data.accounts || [];
			state.site = data.site || {};
			state.current = data.current;
			state.logs = data.logs || '';
			q('adApp').style.display = '';
			q('adDeny').classList.remove('show');
			q('curAdmin').textContent = data.current || '-';
			q('adAvatar').textContent = (data.current || 'A').charAt(0).toUpperCase();
			q('statTotal').textContent = data.stats.total;
			q('statActive').textContent = data.stats.active;
			q('statPending').textContent = data.stats.pending;
			q('statDisabled').textContent = data.stats.disabled;
			q('statAdmins').textContent = data.stats.admins;
			fillAppearance(state.site);
			fillSignup(state.site);
			if (data.server) {
				fillServer(data.server, null);
			}
			renderAccounts();
			showLogs();
			if (window.applySiteConfig) {
				window.applySiteConfig({
					ok: true,
					siteTitle: state.site.siteTitle,
					siteSubtitle: state.site.siteSubtitle,
					siteAccent: state.site.siteAccent,
					siteBackground: '',
					siteAnnouncement: ''
				});
			}
			if (showOk) toast('\u5df2\u5237\u65b0', 'ok');
		});
	}
	var AUTH_LABEL = { c: '\u65b0\u5efa', u: '\u4e0a\u4f20', d: '\u5220\u9664', r: '\u91cd\u547d\u540d', l: '\u4e0b\u8f7d', m: '\u79fb\u52a8' };

	function renderAccounts() {
		var body = q('adAccountsBody');
		if (!body) return;
		var kw = (q('accSearch').value || '').trim().toLowerCase();
		var list = state.accounts.filter(function (a) {
			if (!kw) return true;
			return (String(a.account) + ' ' + (a.nickname || '') + ' ' + (a.email || '')).toLowerCase().indexOf(kw) >= 0;
		});
		q('adAccountsEmpty').style.display = list.length ? 'none' : '';
		var html = '';
		list.forEach(function (a) {
			var acc = esc(a.account);
			var isAdmin = a.role === 'admin';
			var isSelf = String(a.account).toLowerCase() === String(state.current || '').toLowerCase();
			var st = a.status || 'active';
			var stBadge = st === 'active' ? '<span class="ad-badge ok">\u6b63\u5e38</span>'
				: (st === 'pending' ? '<span class="ad-badge warn">\u5f85\u5ba1\u6838</span>' : '<span class="ad-badge off">\u5df2\u505c\u7528</span>');
			var roleBadge = isAdmin ? '<span class="ad-badge role">\u7ba1\u7406\u5458</span>'
				: (a.role === 'guest' ? '<span class="ad-badge gray">\u8bbf\u5ba2</span>' : '<span class="ad-badge gray">\u7528\u6237</span>');
			var tags = String(a.auth || '').split('').filter(function (c) { return AUTH_LABEL[c]; }).map(function (c) {
				return '<span class="ad-badge gray">' + AUTH_LABEL[c] + '</span>';
			}).join('');
			var profile = (a.nickname ? esc(a.nickname) : '<span style="color:#9aa6bc">\u672a\u8bbe\u6635\u79f0</span>')
				+ '<div class="ad-sub">' + (a.email ? esc(a.email) : '\u672a\u8bbe\u90ae\u7bb1') + '</div>';
			var acts = '<button type="button" class="ad-btn small" data-act="edit" data-acc="' + acc + '">\u7f16\u8f91</button> ';
			if (st === 'pending') acts += '<button type="button" class="ad-btn small primary" data-act="approve" data-acc="' + acc + '">\u5ba1\u6838\u901a\u8fc7</button> ';
			if (!isAdmin) {
				if (st === 'active') acts += '<button type="button" class="ad-btn small" data-act="disable" data-acc="' + acc + '">\u505c\u7528</button> ';
				else acts += '<button type="button" class="ad-btn small" data-act="enable" data-acc="' + acc + '">\u542f\u7528</button> ';
				if (!isSelf) acts += '<button type="button" class="ad-btn small danger" data-act="delete" data-acc="' + acc + '">\u5220\u9664</button>';
			}
			html += '<tr>'
				+ '<td><div class="ad-acc">' + acc + (isSelf ? ' <span class="ad-badge ok">\u5f53\u524d</span>' : '') + '</div></td>'
				+ '<td>' + profile + '</td>'
				+ '<td>' + roleBadge + '</td>'
				+ '<td>' + stBadge + '</td>'
				+ '<td><div class="ad-auth-tags">' + (tags || '<span style="color:#9aa6bc">-</span>') + '</div></td>'
				+ '<td>' + (a.group ? esc(a.group) : '-') + '</td>'
				+ '<td><div>' + (a.lastLoginAt ? esc(a.lastLoginAt) : '-') + '</div>'
				+ (a.lastLoginIp ? '<div class="ad-sub">' + esc(a.lastLoginIp) + '</div>' : '') + '</td>'
				+ '<td>' + acts + '</td></tr>';
		});
		body.innerHTML = html;
	}

	function showLogs() {
		var el = q('adLog');
		if (!el) return;
		var raw = state.logs || '';
		var kw = (q('logFilter') ? q('logFilter').value : '').trim().toLowerCase();
		if (kw) {
			var blocks = raw.split(/\n\s*\n/);
			var hit = blocks.filter(function (b) { return b.toLowerCase().indexOf(kw) >= 0; });
			raw = hit.length ? hit.join('\n\n') : '未找到包含“' + kw + '”的日志条目（共 ' + blocks.length + ' 条记录）';
		}
		el.textContent = raw || '暂无日志记录';
	}
	function setChecks(container, auth) {
		all('input', container).forEach(function (c) { c.checked = String(auth || '').indexOf(c.value) >= 0; });
	}

	function checkedAuth(container) {
		return all('input:checked', container).map(function (c) { return c.value; }).join('');
	}

	function closeModal() {
		q('accountModal').classList.remove('show');
		editingOriginal = null;
	}

	function openAccount(acc) {
		var a = null;
		if (acc) a = state.accounts.filter(function (x) { return x.account === acc; })[0];
		editingOriginal = a ? a.account : null;
		q('accModalTitle').textContent = a ? '\u7f16\u8f91\u8d26\u6237' : '\u65b0\u5efa\u8d26\u6237';
		q('fAccount').value = a ? a.account : '';
		q('fAccount').disabled = !!a;
		q('fPwd').value = '';
		q('fPwd').placeholder = a ? '\u7559\u7a7a\u5219\u4e0d\u6539\u5bc6\u7801' : '\u8bf7\u8bbe\u7f6e\u5bc6\u7801';
		q('fRole').value = a ? (a.role || 'user') : 'user';
		q('fStatus').value = a ? (a.status || 'active') : 'active';
		if (a && a.account === 'admin') { q('fRole').value = 'admin'; q('fStatus').value = 'active'; }
		setChecks(q('accAuthChecks'), a ? (a.auth || '') : 'lcudrm');
		q('fGroup').value = a ? (a.group || '') : '';
		q('fNickname').value = a ? (a.nickname || '') : '';
		q('fEmail').value = a ? (a.email || '') : '';
		q('fMaxSize').value = a ? (a.maxSize || '') : '';
		q('fMaxRate').value = a ? (a.maxRate || '') : '';
		q('fQuota').value = a ? (a.quota || '') : '';
		q('fForcePwd').checked = !!(a && a.mustChangePwd);
		q('accountModal').classList.add('show');
		setTimeout(function () { if (!a) q('fAccount').focus(); else q('fPwd').focus(); }, 30);
	}

	function saveAccount() {
		var account = q('fAccount').value.trim();
		var pwd = q('fPwd').value;
		if (!/^[A-Za-z0-9_][A-Za-z0-9_.-]{2,23}$/.test(account)) { toast('\u8d26\u6237\u540d\u683c\u5f0f\u4e0d\u6b63\u786e', 'err'); return; }
		if (!editingOriginal && !pwd) { toast('\u65b0\u5efa\u8d26\u6237\u5fc5\u987b\u8bbe\u7f6e\u5bc6\u7801', 'err'); return; }
		var payload = {
			account: account, pwd: pwd, role: q('fRole').value, status: q('fStatus').value,
			auth: checkedAuth(q('accAuthChecks')), group: q('fGroup').value, nickname: q('fNickname').value, email: q('fEmail').value,
			maxSize: q('fMaxSize').value.trim(), maxRate: q('fMaxRate').value.trim(),
			quota: q('fQuota').value.trim(), forcePwdChange: q('fForcePwd').checked ? 'true' : 'false'
		};
		if (!editingOriginal) payload.pwd = pwd;
		post('/adminApi/saveAccount.ajax', payload, function (err, data) {
			if (err || !data) { toast('\u4fdd\u5b58\u5931\u8d25\uff1a' + (err || 'network'), 'err'); return; }
			if (!data.ok) { toast(data.msg || '\u4fdd\u5b58\u5931\u8d25', 'err'); return; }
			state.accounts = data.accounts || state.accounts;
			renderAccounts();
			refreshStats();
			closeModal();
			toast(data.msg || '\u4fdd\u5b58\u6210\u529f', 'ok');
		});
	}
	function refreshStats() {
		var a = state.accounts;
		var o = { total: a.length, active: 0, pending: 0, disabled: 0, admins: 0 };
		a.forEach(function (x) {
			if (x.status === 'active') o.active++; else if (x.status === 'pending') o.pending++; else o.disabled++;
			if (x.role === 'admin') o.admins++;
		});
		q('statTotal').textContent = o.total;
		q('statActive').textContent = o.active;
		q('statPending').textContent = o.pending;
		q('statDisabled').textContent = o.disabled;
		q('statAdmins').textContent = o.admins;
	}

	function setStatus(acc, status) {
		post('/adminApi/setAccountStatus.ajax', { account: acc, status: status }, function (err, data) {
			if (err || !data || !data.ok) { toast((data && data.msg) || '\u64cd\u4f5c\u5931\u8d25', 'err'); return; }
			if (data.accounts) state.accounts = data.accounts;
			renderAccounts();
			refreshStats();
			toast(data.msg || '\u5df2\u66f4\u65b0\u72b6\u6001', 'ok');
		});
	}

	function removeAccount(acc) {
		if (!window.confirm('\u786e\u5b9a\u5220\u9664\u8d26\u6237 ' + acc + ' \u5417\uff1f\u6b64\u64cd\u4f5c\u4e0d\u53ef\u6062\u590d\u3002')) return;
		post('/adminApi/deleteAccount.ajax', { account: acc }, function (err, data) {
			if (err || !data || !data.ok) { toast((data && data.msg) || '\u5220\u9664\u5931\u8d25', 'err'); return; }
			if (data.accounts) state.accounts = data.accounts;
			renderAccounts();
			refreshStats();
			toast('\u8d26\u6237\u5df2\u5220\u9664', 'ok');
		});
	}

	function collectAuth(container) {
		return all('input:checked', container).map(function (c) { return c.value; }).join('');
	}
	function saveAppearance() {
		var payload = {
			title: q('setTitle').value, subtitle: q('setSubtitle').value, accent: q('setAccent').value,
			background: q('setBackground').value, announcement: q('setAnnouncement').value, footer: q('setFooter').value,
			loginText: q('setLoginText').value, backgrounds: q('setBackgrounds').value
		};
		post('/adminApi/saveSettings.ajax', payload, function (err, data) {
			if (err || !data || !data.ok) { toast((data && data.msg) || '\u4fdd\u5b58\u5931\u8d25', 'err'); return; }
			state.site = data.site || state.site;
			fillAppearance(state.site);
			toast(data.msg || '\u5df2\u4fdd\u5b58', 'ok');
		});
	}

	function saveSignup() {
		var modeEl = document.querySelector('input[name="signupMode"]:checked');
		var payload = {
			signupMode: modeEl ? modeEl.value : 'CLOSE',
			signupInvite: q('signupInvite').value,
			signupAuth: collectAuth(q('signupAuthChecks')),
			signupGroup: q('signupGroup').value,
			passwordMinLength: q('passwordMinLength').value
		};
		if (payload.signupMode === 'INVITE' && !payload.signupInvite.trim()) { toast('\u9080\u8bf7\u7801\u6a21\u5f0f\u4e0b\u5fc5\u987b\u586b\u5199\u9080\u8bf7\u7801', 'err'); return; }
		post('/adminApi/saveSettings.ajax', payload, function (err, data) {
			if (err || !data || !data.ok) { toast((data && data.msg) || '\u4fdd\u5b58\u5931\u8d25', 'err'); return; }
			state.site = data.site || state.site;
			fillSignup(state.site);
			post('/adminApi/saveServerSettings.ajax', {
				passwordRequireComplex: q('policyComplex').value,
				passwordExpireDays: q('policyExpire').value
			}, function (e2, d2) {
				if (e2 || !d2 || !d2.ok) { toast((d2 && d2.msg) || '站点策略已保存，但密码策略保存失败', 'err'); return; }
				if (d2.server) fillServer(d2.server, null);
				toast('站点外观、注册与密码策略已保存', 'ok');
			});
		});
	}
	function saveAccess() {
		var payload = {
			defaultMaxSize: q('setDefaultMaxSize').value.trim(),
			defaultMaxRate: q('setDefaultMaxRate').value.trim(),
			ipAllow: q('setIpAllow').value,
			ipBanned: q('setIpBanned').value,
			importAccount: q('setImportAccount').value.trim(),
			defaultQuota: q('setDefaultQuota').value.trim()
		};
		post('/adminApi/saveAccessPolicy.ajax', payload, function (err, data) {
			if (err || !data || !data.ok) { toast((data && data.msg) || '保存失败：' + (err || 'network'), 'err'); return; }
			state.access = data.access || state.access;
			fillAccess(data.access);
			if (state.server) state.server.access = data.access;
			toast(data.msg || '访问策略已保存', 'ok');
		});
	}

	function saveServer() {
		var port = q('srvPortInput').value.trim();
		var bufferKb = q('srvBuffer').value.trim();
		if (!/^\d+$/.test(port) || Number(port) < 1 || Number(port) > 65535) { toast('端口必须为 1-65535 的整数', 'err'); return; }
		if (!/^\d+$/.test(bufferKb) || Number(bufferKb) < 1 || Number(bufferKb) > 65536) { toast('缓存大小必须为 1-65536 KB 的整数', 'err'); return; }
		var httpsPort = q('srvHttpsPort').value.trim() || '443';
		if (!/^\d+$/.test(httpsPort) || Number(httpsPort) < 1 || Number(httpsPort) > 65535) { toast('HTTPS 端口必须为 1-65535 的整数', 'err'); return; }
		var payload = {
			port: port,
			mustLogin: q('srvMustLogin').value,
			vcLevel: q('srvVc').value,
			bufferKb: bufferKb,
			logLevel: q('srvLogLevel').value,
			allowChangePassword: q('srvChangePwd').value,
			openFileChain: q('srvFileChain').value,
			fsPath: q('srvFsPath').value.trim() || 'DEFAULT',
			extendPaths: collectExtends().join('\n'),
			httpsEnable: q('srvHttpsEnable').value,
			httpsPort: httpsPort,
			httpsKeyPass: q('srvHttpsKeyPass').value,
			ipXff: q('srvIpXff').value,
			videoFfmpeg: q('srvFfmpeg').value,
			downloadZip: q('srvDownloadZip').value,
			webdav: q('srvWebdav').value,
			recycleBin: q('srvRecycleBin').value.trim(),
			mysqlEnable: q('srvMysqlEnable').value,
			mysqlUrl: q('srvMysqlUrl').value.trim(),
			mysqlUser: q('srvMysqlUser').value.trim(),
			mysqlPassword: q('srvMysqlPass').value,
			mysqlTimezone: q('srvMysqlTz').value.trim(),
			recycleDays: q('srvRecycleDays').value.trim() || '7'
		};
		post('/adminApi/saveServerSettings.ajax', payload, function (err, data) {
			if (err || !data) { toast('保存失败：' + (err || 'network'), 'err'); return; }
			if (!data.ok) { toast(data.msg || '保存失败', 'err'); return; }
			if (data.server) fillServer(data.server, null);
			toast(data.msg || '服务器设置已保存', 'ok');
		});
	}

	function showServerOverlay(title, text, failed) {
		var ov = q('srvOverlay');
		if (!ov) return;
		q('srvOverlayTitle').textContent = title;
		q('srvOverlayText').textContent = text;
		ov.classList.toggle('failed', !!failed);
		ov.classList.add('show');
	}

	function pollRestart(tries) {
		tries = tries || 0;
		if (tries > 45) {
			showServerOverlay('服务重启超时', '服务暂未恢复。请查看启动窗口输出或服务器日志，确认配置无误后使用启动脚本重新启动，再访问登录页。', true);
			return;
		}
		setTimeout(function () {
			var xhr = new XMLHttpRequest();
			var done = false;
			function next() {
				if (done) return;
				done = true;
				if (xhr.status === 200) {
					window.location.href = '/prv/login.html?next=%2Fadmin%2F';
				} else {
					pollRestart(tries + 1);
				}
			}
			xhr.open('GET', '/homeController/getSiteConfig.ajax?_=' + Date.now(), true);
			xhr.timeout = 2500;
			xhr.onreadystatechange = function () { if (xhr.readyState === 4) next(); };
			xhr.ontimeout = function () { try { xhr.abort(); } catch (e) {} next(); };
			xhr.onerror = function () { next(); };
			xhr.send();
		}, tries === 0 ? 1300 : 700);
	}

	function restartServer() {
		if (!window.confirm('确定重启服务器吗？重启期间网页与传输会短暂中断，完成后需要重新登录管理后台。')) return;
		post('/adminApi/restartServer.ajax', {}, function (err, data) {
			if (err || !data) { toast('操作失败：' + (err || 'network'), 'err'); return; }
			if (!data.ok) { toast(data.msg || '操作失败', 'err'); return; }
			showServerOverlay('正在重启服务…', '服务暂时不可用，完成后将自动跳转到登录页，请重新登录管理后台。', false);
			pollRestart(0);
		});
	}

	function stopServer() {
		if (!window.confirm('确定停止服务器吗？停止后网页与传输将不可用，需要通过启动脚本或控制台重新启动。')) return;
		post('/adminApi/stopServer.ajax', {}, function (err, data) {
			if (err || !data) { toast('操作失败：' + (err || 'network'), 'err'); return; }
			if (!data.ok) { toast(data.msg || '操作失败', 'err'); return; }
			showServerOverlay('服务已停止', '服务器已停止，当前页面无法再访问后台。请使用启动脚本重新启动服务后再访问登录页。', true);
		});
	}

	function bindServer() {
		q('btnRefreshServer').addEventListener('click', function () { loadServer(false); });
		q('btnReloadServer').addEventListener('click', function () { loadServer(false); });
		q('btnRefreshConsole').addEventListener('click', function () { loadServer(false); });
		q('btnSaveServer').addEventListener('click', saveServer);
		q('btnSaveAccess').addEventListener('click', saveAccess);
		q('btnRestartServer').addEventListener('click', restartServer);
		q('btnStopServer').addEventListener('click', stopServer);
		q('btnAddExtend').addEventListener('click', function () {
			if (all('#srvExtendList input').length >= 255) { toast('扩展存储区数量已达上限 255', 'err'); return; }
			addExtendRow('');
			var inputs = all('#srvExtendList input');
			if (inputs.length) inputs[inputs.length - 1].focus();
		});
		q('srvExtendList').addEventListener('click', function (e) {
			var btn = e.target.closest ? e.target.closest('button[data-ext-remove]') : null;
			if (!btn) return;
			var row = btn.parentNode;
			row.parentNode.removeChild(row);
			if (!all('#srvExtendList input').length) renderExtends([]);
		});
		q('btnUploadCert').addEventListener('click', function () {
			var f = q('srvHttpsCertFile').files[0];
			if (!f) { toast('请选择 .p12 或 .jks 证书文件', 'err'); return; }
			var fd = new FormData();
			fd.append('file', f);
			fetch('/adminApi/uploadHttpsCert.ajax', { method: 'POST', body: fd, credentials: 'same-origin' })
				.then(function (r) { return r.json(); })
				.then(function (d) { toast((d && d.msg) || '上传完成', !(d && d.ok)); if (d && d.ok) { q('srvHttpsCertFile').value = ''; loadServer(true); } })
				.catch(function () { toast('证书上传失败：网络错误', 'err'); });
		});
		q('btnGenCert').addEventListener('click', function () {
			var pwd = q('srvCertPass').value;
			if (!pwd || pwd.length < 6) { toast('自签证书密码至少 6 位', 'err'); return; }
			var btn = q('btnGenCert'); btn.disabled = true;
			post('/adminApi/generateHttpsCert.ajax', { password: pwd, host: q('srvCertHost').value.trim() }, function (err, data) {
				btn.disabled = false;
				if (err || !data) { toast('生成失败：' + (err || '网络错误'), 'err'); return; }
				if (!data.ok) { toast(data.msg || '生成失败', 'err'); return; }
				toast(data.msg || '证书已生成', 'ok');
				q('srvCertPass').value = '';
				if (data.server) fillServer(data.server, null); else loadServer(true);
			});
		});
	}

	// ================= 安全中心 =================
	function fmtBig(v) {
		v = Number(v) || 0;
		if (v >= 1073741824) return (v / 1073741824).toFixed(2) + ' GB';
		if (v >= 1048576) return (v / 1048576).toFixed(1) + ' MB';
		if (v >= 1024) return Math.round(v / 1024) + ' KB';
		return v + ' B';
	}
	function fmtMs(ms) {
		if (!ms) return '--';
		var d = new Date(Number(ms));
		function p(n) { return n < 10 ? '0' + n : '' + n; }
		return d.getFullYear() + '-' + p(d.getMonth() + 1) + '-' + p(d.getDate()) + ' ' + p(d.getHours()) + ':' + p(d.getMinutes()) + ':' + p(d.getSeconds());
	}
	function loadSecurity(quiet) {
		post('/adminApi/getSecurity.ajax', {}, function (err, data) {
			if (err || !data || !data.ok) { if (!quiet) toast('加载安全中心失败', 'err'); return; }
			state.security = data;
			renderSecurity(data);
			if (!quiet) toast('安全中心已刷新', 'ok');
		});
	}
	function renderSecurity(s) {
		var en = !!s.totpEnabled;
		q('secTotpStatus').innerHTML = en
			? '<span class="ad-badge ok">已启用</span> 当前管理员账户登录时需输入身份验证器中的 6 位动态码。关闭两步验证需要输入当前动态码。'
			: '<span class="ad-badge gray">未启用</span> 建议启用两步验证，防止管理员密码泄露导致后台被登录。';
		q('btnTotpSetup').style.display = en ? 'none' : '';
		q('secTotpSetupBox').style.display = 'none';
		q('btnTotpDisable').style.display = en ? '' : 'none';
		q('totpDisableCode').style.display = en ? '' : 'none';
		renderSessions(s);
		renderHistory(s.loginHistory || []);
		fillMail(s.mail || {});
		renderDedup(s.dedup || {});
	}
	function renderSessions(s) {
		var box = q('secSessions');
		var list = s.sessions || [];
		if (!list.length) { box.innerHTML = '<div class="ad-empty">暂无在线会话</div>'; return; }
		box.innerHTML = list.map(function (it) {
			var cur = it.sessionId === s.currentSessionId || it.current;
			return '<div class="ad-sm-item"><div class="grow"><div class="t1">' + esc(it.account) + (cur ? ' <span class="ad-badge ok">当前会话</span>' : '')
				+ '</div><div class="t2">IP ' + esc(it.ip || '-') + ' · 登录 ' + fmtMs(it.loginAt) + ' · 最近活跃 ' + fmtMs(it.lastSeen)
				+ ' · ' + esc(it.userAgent || '未知设备') + '</div></div>'
				+ (cur ? '' : '<button type="button" class="ad-btn small danger" data-kick="' + esc(it.sessionId) + '">强制下线</button>') + '</div>';
		}).join('');
		box.onclick = function (e) {
			var b = e.target.closest ? e.target.closest('button[data-kick]') : null;
			if (!b) return;
			post('/adminApi/kickSession.ajax', { sessionId: b.getAttribute('data-kick') }, function (err, data) {
				if (err || !data) { toast('操作失败', 'err'); return; }
				toast(data.msg || '已处理', !data.ok);
				if (data.ok) { if (state.security) { state.security.sessions = data.sessions; state.security.currentSessionId = data.currentSessionId; } loadSecurity(true); }
			});
		};
	}
	function renderHistory(list) {
		var box = q('secLoginHistory');
		if (!list.length) { box.innerHTML = '<div class="ad-empty">暂无登录记录</div>'; return; }
		box.innerHTML = list.map(function (it) {
			return '<div class="ad-sm-item"><div class="grow"><div class="t1">' + esc(it.account) + ' · <span style="font-weight:600;">' + esc(it.ip || '-') + '</span></div>'
				+ '<div class="t2">' + fmtMs(it.at) + ' · ' + esc(it.ua || '未知设备') + '</div></div></div>';
		}).join('');
	}
	function fillMail(m) {
		q('mailHost').value = m.host || '';
		q('mailPort').value = m.port || 25;
		q('mailSecure').value = m.secure || 'none';
		q('mailUser').value = m.user || '';
		q('mailPass').value = '';
		q('mailPass').placeholder = m.passwordSet ? '已设置，留空保持不变' : '未设置，留空保持不变';
		q('mailFrom').value = m.from || '';
		q('mailSiteUrl').value = m.siteUrl || '';
	}
	function renderDedup(d) {
		q('secDedup').innerHTML = '逻辑文件 <b>' + (d.logicalFiles || 0) + '</b> 个 · 独立文件块 <b>' + (d.uniqueBlocks || 0)
			+ '</b> 个 · 共享复用文件块 <b>' + (d.sharedBlocks || 0) + '</b> 个 · 估计节省空间 <b>' + fmtBig(d.savedBytes || 0)
			+ '</b> · 已索引哈希 <b>' + (d.indexedHashes || 0) + '</b> 条 · 本次运行命中 <b>' + (d.runtimeHits || 0)
			+ '</b> 次（省 ' + fmtBig(d.runtimeSavedBytes || 0) + '）';
	}
	function bindSecurity() {
		q('btnTotpSetup').addEventListener('click', function () {
			post('/adminApi/totpSetup.ajax', {}, function (err, data) {
				if (err || !data || !data.ok) { toast((data && data.msg) || '生成失败', 'err'); return; }
				state.totpSecret = data.secret;
				q('totpSecretShow').value = data.secret;
				q('totpUriShow').value = data.uri || '';
				q('totpEnableCode').value = '';
				q('secTotpSetupBox').style.display = '';
			});
		});
		q('btnTotpEnable').addEventListener('click', function () {
			var code = q('totpEnableCode').value.trim();
			if (!/^\d{6}$/.test(code)) { toast('请输入 6 位动态验证码', 'err'); return; }
			post('/adminApi/totpEnable.ajax', { secret: state.totpSecret, code: code }, function (err, data) {
				if (err || !data) { toast('操作失败', 'err'); return; }
				if (!data.ok) { toast(data.msg || '启用失败', 'err'); return; }
				toast(data.msg || '已启用', 'ok');
				loadSecurity(true);
			});
		});
		q('btnTotpDisable').addEventListener('click', function () {
			var code = q('totpDisableCode').value.trim();
			if (!code) { toast('请输入当前动态验证码', 'err'); return; }
			post('/adminApi/totpDisable.ajax', { code: code }, function (err, data) {
				if (err || !data) { toast('操作失败', 'err'); return; }
				if (!data.ok) { toast(data.msg || '关闭失败', 'err'); return; }
				toast(data.msg || '已关闭', 'ok');
				q('totpDisableCode').value = '';
				loadSecurity(true);
			});
		});
		q('btnSecRefresh').addEventListener('click', function () { loadSecurity(false); });
		q('btnKickAll').addEventListener('click', function () {
			if (!window.confirm('确定强制下线除当前会话外的全部已登录会话吗？')) return;
			post('/adminApi/kickAllSessions.ajax', {}, function (err, data) {
				if (err || !data) { toast('操作失败', 'err'); return; }
				toast(data.msg || '已处理', !data.ok);
				loadSecurity(true);
			});
		});
		q('btnSaveMail').addEventListener('click', function () {
			post('/adminApi/saveMailSettings.ajax', {
				host: q('mailHost').value.trim(), port: q('mailPort').value.trim(), secure: q('mailSecure').value,
				user: q('mailUser').value.trim(), password: q('mailPass').value, from: q('mailFrom').value.trim(),
				siteUrl: q('mailSiteUrl').value.trim()
			}, function (err, data) {
				if (err || !data) { toast('保存失败：' + (err || '网络错误'), 'err'); return; }
				if (!data.ok) { toast(data.msg || '保存失败', 'err'); return; }
				toast(data.msg || '邮件配置已保存', 'ok');
				if (data.mail) fillMail(data.mail);
			});
		});
		q('btnTestMail').addEventListener('click', function () {
			var to = q('mailTestTo').value.trim();
			if (!to) { toast('请输入测试收件邮箱', 'err'); return; }
			var btn = q('btnTestMail'); btn.disabled = true;
			post('/adminApi/sendTestMail.ajax', { to: to }, function (err, data) {
				btn.disabled = false;
				if (err || !data) { toast('发送失败：' + (err || '网络错误'), 'err'); return; }
				toast(data.msg || (data.ok ? '已发送' : '发送失败'), !data.ok);
			});
		});
		q('btnRebuildDedup').addEventListener('click', function () {
			if (!window.confirm('将为现有全部文件块计算 SHA-256 并写入去重索引，文件较多时可能耗时较长，确定继续吗？')) return;
			var btn = q('btnRebuildDedup'); btn.disabled = true;
			post('/adminApi/rebuildDedup.ajax', {}, function (err, data) {
				btn.disabled = false;
				if (err || !data) { toast('重建失败：' + (err || '网络错误'), 'err'); return; }
				if (!data.ok) { toast(data.msg || '重建失败', 'err'); return; }
				toast(data.msg || '完成', 'ok');
				if (data.dedup) renderDedup(data.dedup);
			});
		});
		q('btnBroadcast').addEventListener('click', function () {
			var t = q('broadcastTitle').value.trim();
			if (!t) { toast('请输入通知标题', 'err'); return; }
			post('/adminApi/broadcastNotify.ajax', { title: t, content: q('broadcastContent').value }, function (err, data) {
				if (err || !data) { toast('发送失败：' + (err || '网络错误'), 'err'); return; }
				if (!data.ok) { toast(data.msg || '发送失败', 'err'); return; }
				toast(data.msg || '已推送', 'ok');
				q('broadcastTitle').value = ''; q('broadcastContent').value = '';
			});
		});
		q('btnExportBackup').addEventListener('click', function () {
			fetch('/adminApi/exportBackup.ajax', { method: 'POST', credentials: 'same-origin' }).then(function (r) {
				if (!r.ok) throw new Error('HTTP ' + r.status);
				return r.blob();
			}).then(function (blob) {
				var a = document.createElement('a');
				a.href = URL.createObjectURL(blob);
				a.download = 'kiftd-config-backup.zip';
				document.body.appendChild(a); a.click();
				setTimeout(function () { URL.revokeObjectURL(a.href); a.parentNode.removeChild(a); }, 500);
				toast('配置备份已开始下载', 'ok');
			}).catch(function () { toast('导出失败，请检查登录状态', 'err'); });
		});
		q('btnImportBackup').addEventListener('click', function () {
			var f = q('backupFile').files[0];
			if (!f) { toast('请选择备份 zip 文件', 'err'); return; }
			if (!window.confirm('恢复备份将覆盖当前服务器与账户配置（当前配置会自动备份到 conf/backup-时间戳）。确定继续吗？')) return;
			var fd = new FormData(); fd.append('file', f);
			var btn = q('btnImportBackup'); btn.disabled = true;
			fetch('/adminApi/importBackup.ajax', { method: 'POST', body: fd, credentials: 'same-origin' })
				.then(function (r) { return r.json(); })
				.then(function (d) {
					btn.disabled = false;
					toast((d && d.msg) || '操作完成', !(d && d.ok));
					q('backupFile').value = '';
					if (d && d.ok) { if (d.server) fillServer(d.server, null); else loadServer(true); }
				}).catch(function () { btn.disabled = false; toast('恢复失败：网络错误', 'err'); });
		});
	}

	function bindLogs() {
		q('logFilter').addEventListener('input', showLogs);
		q('btnExportLogs').addEventListener('click', function () {
			fetch('/adminApi/exportLogs.ajax', { method: 'POST', credentials: 'same-origin' }).then(function (r) {
				if (!r.ok) throw new Error('HTTP ' + r.status);
				return r.blob();
			}).then(function (blob) {
				var a = document.createElement('a');
				a.href = URL.createObjectURL(blob);
				a.download = 'kiftd-audit.log';
				document.body.appendChild(a); a.click();
				setTimeout(function () { URL.revokeObjectURL(a.href); a.parentNode.removeChild(a); }, 500);
			}).catch(function () { toast('导出失败，请检查登录状态', 'err'); });
		});
	}

	var TITLES = { overview: '\u6982\u89c8', server: '\u670d\u52a1\u5668', appearance: '\u7ad9\u70b9\u5916\u89c2', accounts: '\u8d26\u6237\u7ba1\u7406', signup: '\u6ce8\u518c\u4e0e\u5b89\u5168', security: '\u5b89\u5168\u4e2d\u5fc3', logs: '\u5ba1\u8ba1\u65e5\u5fd7' };

	function switchPanel(name) {
		all('#adNav button').forEach(function (b) { b.classList.toggle('active', b.getAttribute('data-panel') === name); });
		all('.ad-panel').forEach(function (p) { p.classList.toggle('active', p.getAttribute('data-panel') === name); });
		q('adPageTitle').textContent = TITLES[name] || name;
		if (name === 'server') {
			loadServer(true);
		}
		if (name === 'security') {
			loadSecurity(true);
		}
		if (name === 'logs') {
			post('/adminApi/getOverview.ajax', {}, function (err, data) {
				if (!err && data && data.ok) { state.logs = data.logs || ''; state.accounts = data.accounts || state.accounts; showLogs(); renderAccounts(); refreshStats(); }
			});
		}
	}

	function bindAppearance() {
		var picker = q('setAccentPicker');
		var text = q('setAccent');
		picker.addEventListener('input', function () { text.value = picker.value; });
		text.addEventListener('input', function () { if (/^#[0-9a-fA-F]{6}$/.test(text.value)) picker.value = text.value; });
		['setTitle', 'setSubtitle'].forEach(function (id) {
			q(id).addEventListener('input', function () {
				q('pvTitle').textContent = q('setTitle').value;
				q('pvSub').textContent = q('setSubtitle').value;
			});
		});
		q('btnSaveAppearance').addEventListener('click', saveAppearance);
		q('btnReloadSite').addEventListener('click', function () { loadOverview(false); toast('\u5df2\u91cd\u65b0\u8f7d\u5165', 'ok'); });
	}

	function bindSignup() {
		q('btnSaveSignup').addEventListener('click', saveSignup);
	}
	function bindAccounts() {
		q('accSearch').addEventListener('input', renderAccounts);
		q('btnRefreshAccounts').addEventListener('click', function () { loadOverview(true); });
		q('btnNewAccount').addEventListener('click', function () { openAccount(null); });
		q('adAccountsBody').addEventListener('click', function (e) {
			var btn = e.target.closest ? e.target.closest('button[data-act]') : null;
			if (!btn) return;
			var act = btn.getAttribute('data-act');
			var acc = btn.getAttribute('data-acc');
			if (act === 'edit') openAccount(acc);
			else if (act === 'approve') setStatus(acc, 'active');
			else if (act === 'disable') setStatus(acc, 'disabled');
			else if (act === 'enable') setStatus(acc, 'active');
			else if (act === 'delete') removeAccount(acc);
		});
		q('btnSaveAccount').addEventListener('click', saveAccount);
		q('btnCancelAccount').addEventListener('click', closeModal);
		q('accountModal').addEventListener('click', function (e) {
			if (e.target === q('accountModal')) closeModal();
		});
		document.addEventListener('keydown', function (e) {
			if (e.key === 'Escape' && q('accountModal').classList.contains('show')) closeModal();
		});
	}
	function init() {
		all('#adNav button').forEach(function (b) {
			b.addEventListener('click', function () { switchPanel(b.getAttribute('data-panel')); });
		});
		all('[data-goto]').forEach(function (b) {
			b.addEventListener('click', function () {
				var target = b.getAttribute('data-goto');
				switchPanel(target);
				if (target === 'accounts') { setTimeout(function () { q('btnNewAccount').focus(); }, 30); }
			});
		});
		q('btnTopRefresh').addEventListener('click', function () { loadOverview(true); });
		q('btnLogout').addEventListener('click', function () {
			post('/homeController/doLogout.ajax', {}, function () { window.location.href = '/prv/login.html'; });
		});
		q('btnRefreshLogs').addEventListener('click', function () { switchPanel('logs'); toast('\u65e5\u5fd7\u5df2\u5237\u65b0', 'ok'); });
		bindAppearance();
		bindSignup();
		bindAccounts();
		bindServer();
		bindSecurity();
		bindLogs();
		loadOverview(false);
	}

	if (document.readyState === 'loading') {
		document.addEventListener('DOMContentLoaded', init);
	} else {
		init();
	}
})();
