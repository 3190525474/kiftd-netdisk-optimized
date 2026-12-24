(function () {
	'use strict';

	var lastCred = { accountId: '', accountPwd: '' };

	function box() { return document.getElementById('alertbox'); }

	function showAlert(text, ok) {
		var b = box();
		if (!b) return;
		b.textContent = text;
		b.className = 'auth-alert show' + (ok ? ' ok' : '');
	}

	function setLoading(on) {
		var btn = document.getElementById('loginBtn');
		if (!btn) return;
		btn.disabled = !!on;
		btn.textContent = on ? '正在登录...' : '登 录';
	}

	function markError(id, bad) {
		var el = document.getElementById(id);
		if (el) el.classList.toggle('is-error', !!bad);
	}

	function getNewVerCode() {
		var img = document.getElementById('showvercode');
		if (img) img.src = 'homeController/getNewVerCode.do?s=' + Date.now();
	}

	function showVercode() {
		var vb = document.getElementById('vercodebox');
		if (vb) vb.style.display = '';
		getNewVerCode();
		var input = document.getElementById('vercode');
		if (input) input.focus();
	}

	function getNextUrl() {
		try {
			var n = new URLSearchParams(location.search).get('next') || '';
			if (/^\/(?!\/)/.test(n) && n.indexOf('\\') < 0) return n;
		} catch (e) {}
		return '';
	}

	function sendLoginInfo(encrypted) {
		var xhr = new XMLHttpRequest();
		xhr.open('POST', 'homeController/doLogin.ajax', true);
		xhr.setRequestHeader('Content-Type', 'application/x-www-form-urlencoded; charset=UTF-8');
		xhr.onreadystatechange = function () {
			if (xhr.readyState !== 4) return;
			if (xhr.status !== 200) {
				setLoading(false);
				showAlert('登录请求失败，请检查网络或服务器状态');
				return;
			}
			var r = xhr.responseText;
			if (r === 'permitlogin') {
				window.location.href = getNextUrl() || '/home.html';
				return;
			}
			setLoading(false);
			if (r === 'needtotp' || r === 'totpinvalid') {
				ensureTotpField();
				showAlert(r === 'totpinvalid' ? '两步验证码不正确，请重新输入' : '该账户已启用两步验证，请输入 6 位动态验证码');
				var tf = document.getElementById('totpcode');
				if (tf) tf.focus();
				return;
			}
			if (r === 'needchangepwd') {
				showForceChange();
				return;
			}
			if (r === 'needsubmitvercode') { showVercode(); showAlert('请输入验证码后再次登录'); }
			else if (r === 'accountnotfound') { markError('accountid', true); showAlert('账户不存在，请检查账户名'); }
			else if (r === 'accountpwderror') { markError('accountpwd', true); showAlert('密码错误，请重试'); }
			else if (r === 'accountlocked') { showAlert('失败次数过多，账户临时锁定，请 5 分钟后再试'); }
			else if (r === 'accountpending') { showAlert('账户正在等待管理员审核，通过后即可登录'); }
			else if (r === 'accountdisabled') { showAlert('该账户已被停用，请联系管理员'); }
			else if (r === 'error') { showAlert('登录请求校验失败，请重试'); }
			else { showAlert('登录失败：' + r); }
		};
		var vc = document.getElementById('vercode');
		var tc = document.getElementById('totpcode');
		xhr.send('encrypted=' + encodeURIComponent(encrypted) + '&vercode=' + encodeURIComponent(vc ? vc.value : '')
			+ '&totp=' + encodeURIComponent(tc ? tc.value.trim() : ''));
	}
	function doLogin(e) {
		if (e) e.preventDefault();
		var acc = document.getElementById('accountid');
		var pwd = document.getElementById('accountpwd');
		if (!acc || !pwd) return;
		var accountId = acc.value.trim();
		var accountPwd = pwd.value;
		lastCred.accountId = accountId;
		lastCred.accountPwd = accountPwd;
		var ok = true;
		markError('accountid', !accountId);
		markError('accountpwd', !accountPwd);
		if (!accountId || !accountPwd) ok = false;
		if (!accountId || !accountPwd) {
			showAlert(!accountId ? '请输入账户名' : '请输入密码');
			return;
		}
		setLoading(true);
		var b = box();
		if (b) b.className = 'auth-alert';
		var xhr = new XMLHttpRequest();
		xhr.open('POST', 'homeController/getPublicKey.ajax', true);
		xhr.setRequestHeader('Content-Type', 'application/x-www-form-urlencoded; charset=UTF-8');
		xhr.onreadystatechange = function () {
			if (xhr.readyState !== 4) return;
			if (xhr.status !== 200) {
				setLoading(false);
				showAlert('登录请求失败，请检查网络或服务器状态');
				return;
			}
			try {
				var info = JSON.parse(xhr.responseText);
				var payload = JSON.stringify({ accountId: accountId, accountPwd: accountPwd, time: String(info.time) });
				var encrypt = new JSEncrypt();
				encrypt.setPublicKey(info.publicKey);
				var encrypted = encrypt.encrypt(payload);
				sendLoginInfo(encrypted);
			} catch (err) {
				setLoading(false);
				showAlert('登录加密失败，请刷新页面重试');
			}
		};
		xhr.send('');
	}

	function ensureTotpField() {
		if (document.getElementById('totpcode')) return;
		var form = document.getElementById('loginForm');
		if (!form) return;
		var d = document.createElement('div');
		d.className = 'auth-field';
		d.id = 'totpField';
		d.innerHTML = '<label for="totpcode">两步验证码</label><div class="auth-input-wrap">'
			+ '<span class="glyphicon glyphicon-phone" aria-hidden="true"></span>'
			+ '<input id="totpcode" name="totpcode" type="text" inputmode="numeric" maxlength="6" autocomplete="one-time-code" placeholder="身份验证器中的 6 位数字"></div>';
		var btn = document.getElementById('loginBtn');
		form.insertBefore(d, btn);
	}

	function showForceChange() {
		if (document.getElementById('forcePwdBox')) return;
		var form = document.getElementById('loginForm');
		if (!form) return;
		var d = document.createElement('div');
		d.id = 'forcePwdBox';
		d.className = 'auth-force-box';
		d.innerHTML = '<div class="auth-force-title">需要修改密码后才能继续</div>'
			+ '<p class="auth-force-hint">首次登录或密码已过期，请设置新密码（提交后将自动使用新密码登录）。</p>'
			+ '<div class="auth-field"><label for="forceNewPwd">新密码</label><div class="auth-input-wrap">'
			+ '<span class="glyphicon glyphicon-lock" aria-hidden="true"></span>'
			+ '<input id="forceNewPwd" type="password" autocomplete="new-password" placeholder="设置新密码"></div></div>'
			+ '<div class="auth-field"><label for="forceNewPwd2">确认新密码</label><div class="auth-input-wrap">'
			+ '<span class="glyphicon glyphicon-lock" aria-hidden="true"></span>'
			+ '<input id="forceNewPwd2" type="password" autocomplete="new-password" placeholder="再次输入新密码"></div></div>'
			+ '<button type="button" class="auth-btn" id="forcePwdBtn">修改密码并登录</button>';
		var btn = document.getElementById('loginBtn');
		form.insertBefore(d, btn);
		showAlert('为保障账户安全，请先修改密码', false);
		document.getElementById('forcePwdBtn').addEventListener('click', submitForceChange);
		var np = document.getElementById('forceNewPwd');
		if (np) np.focus();
	}

	function submitForceChange() {
		var p1 = (document.getElementById('forceNewPwd') || {}).value || '';
		var p2 = (document.getElementById('forceNewPwd2') || {}).value || '';
		if (!p1) { showAlert('请输入新密码', false); return; }
		if (p1 !== p2) { showAlert('两次输入的新密码不一致', false); return; }
		var btn = document.getElementById('forcePwdBtn');
		btn.disabled = true;
		btn.textContent = '正在修改...';
		var xhr = new XMLHttpRequest();
		xhr.open('POST', 'homeController/getPublicKey.ajax', true);
		xhr.setRequestHeader('Content-Type', 'application/x-www-form-urlencoded; charset=UTF-8');
		xhr.onreadystatechange = function () {
			if (xhr.readyState !== 4) return;
			try {
				var info = JSON.parse(xhr.responseText);
				var payload = JSON.stringify({ accountId: lastCred.accountId, accountPwd: lastCred.accountPwd, newPwd: p1, time: String(info.time) });
				var encrypt = new JSEncrypt();
				encrypt.setPublicKey(info.publicKey);
				var encrypted = encrypt.encrypt(payload);
				var x2 = new XMLHttpRequest();
				x2.open('POST', 'homeController/forceChangePassword.ajax', true);
				x2.setRequestHeader('Content-Type', 'application/x-www-form-urlencoded; charset=UTF-8');
				x2.onreadystatechange = function () {
					if (x2.readyState !== 4) return;
					btn.disabled = false;
					btn.textContent = '修改密码并登录';
					var res = {};
					try { res = JSON.parse(x2.responseText); } catch (e) {}
					if (!res || !res.ok) { showAlert((res && res.msg) || '修改失败，请重试', false); return; }
					var pwdInput = document.getElementById('accountpwd');
					if (pwdInput) pwdInput.value = p1;
					lastCred.accountPwd = p1;
					var boxEl = document.getElementById('forcePwdBox');
					if (boxEl) boxEl.parentNode.removeChild(boxEl);
					showAlert('密码已修改，正在登录...', true);
					doLogin();
				};
				x2.send('encrypted=' + encodeURIComponent(encrypted));
			} catch (e) {
				btn.disabled = false;
				btn.textContent = '修改密码并登录';
				showAlert('请求失败，请刷新页面重试', false);
			}
		};
		xhr.send('');
	}

	function openForgot() {
		if (document.getElementById('forgotModal')) {
			document.getElementById('forgotModal').classList.add('show');
			return;
		}
		var m = document.createElement('div');
		m.id = 'forgotModal';
		m.className = 'kf-xmodal-backdrop show';
		m.innerHTML = '<div class="kf-xmodal"><h3>通过邮箱重置密码</h3>'
			+ '<p class="kf-xm-desc">输入账户绑定的邮箱，获取 6 位验证码后设置新密码（需管理员已配置 SMTP 邮件服务）。</p>'
			+ '<div class="kf-xfield"><label>邮箱</label><input id="fpEmail" type="email" placeholder="name@example.com"></div>'
			+ '<div class="kf-xrow"><button type="button" class="kf-xbtn" id="fpSend">发送验证码</button><span id="fpMsg" class="kf-xmsg"></span></div>'
			+ '<div class="kf-xfield"><label>验证码（6 位）</label><input id="fpCode" maxlength="6" inputmode="numeric" placeholder="邮件中的验证码"></div>'
			+ '<div class="kf-xfield"><label>新密码</label><input id="fpNew" type="password" placeholder="设置新密码"></div>'
			+ '<div class="kf-xrow kf-xrow-end"><button type="button" class="kf-xbtn kf-xbtn-ghost" id="fpClose">关闭</button>'
			+ '<button type="button" class="kf-xbtn kf-xbtn-primary" id="fpReset">重置密码</button></div></div>';
		document.body.appendChild(m);
		document.getElementById('fpClose').addEventListener('click', function () { m.classList.remove('show'); });
		m.addEventListener('click', function (e) { if (e.target === m) m.classList.remove('show'); });
		document.getElementById('fpSend').addEventListener('click', function () {
			var email = document.getElementById('fpEmail').value.trim();
			var msg = document.getElementById('fpMsg');
			if (!email) { msg.textContent = '请输入邮箱'; return; }
			msg.textContent = '发送中...';
			var x = new XMLHttpRequest();
			x.open('POST', 'homeController/forgotPassword.ajax', true);
			x.setRequestHeader('Content-Type', 'application/x-www-form-urlencoded; charset=UTF-8');
			x.onreadystatechange = function () {
				if (x.readyState !== 4) return;
				var r = {};
				try { r = JSON.parse(x.responseText); } catch (e) {}
				msg.textContent = (r && r.msg) || '请求失败';
			};
			x.send('email=' + encodeURIComponent(email));
		});
		document.getElementById('fpReset').addEventListener('click', function () {
			var email = document.getElementById('fpEmail').value.trim();
			var code = document.getElementById('fpCode').value.trim();
			var np = document.getElementById('fpNew').value;
			var msg = document.getElementById('fpMsg');
			if (!email || !code || !np) { msg.textContent = '请完整填写邮箱、验证码与新密码'; return; }
			var x = new XMLHttpRequest();
			x.open('POST', 'homeController/resetPassword.ajax', true);
			x.setRequestHeader('Content-Type', 'application/x-www-form-urlencoded; charset=UTF-8');
			x.onreadystatechange = function () {
				if (x.readyState !== 4) return;
				var r = {};
				try { r = JSON.parse(x.responseText); } catch (e) {}
				if (r && r.ok) {
					showAlert(r.msg || '密码已重置，请登录', true);
					m.classList.remove('show');
				} else {
					msg.textContent = (r && r.msg) || '重置失败';
				}
			};
			x.send('email=' + encodeURIComponent(email) + '&code=' + encodeURIComponent(code) + '&newPassword=' + encodeURIComponent(np));
		});
		var f = document.getElementById('fpEmail');
		if (f) f.focus();
	}

	function init() {
		var form = document.getElementById('loginForm');
		var fl = document.getElementById('forgotLink');
		if (fl) fl.addEventListener('click', openForgot);
		if (form) form.addEventListener('submit', doLogin);
		var eye = document.getElementById('togglePwd');
		if (eye) {
			eye.addEventListener('click', function () {
				var pwd = document.getElementById('accountpwd');
				if (!pwd) return;
				pwd.type = pwd.type === 'password' ? 'text' : 'password';
				eye.innerHTML = pwd.type === 'password'
					? '<span class="glyphicon glyphicon-eye-open"></span>'
					: '<span class="glyphicon glyphicon-eye-close"></span>';
			});
		}
		var img = document.getElementById('showvercode');
		if (img) img.addEventListener('click', getNewVerCode);
		['accountid', 'accountpwd', 'vercode'].forEach(function (id) {
			var el = document.getElementById(id);
			if (el) el.addEventListener('input', function () { markError(id, false); });
		});
		var acc = document.getElementById('accountid');
		if (acc) acc.focus();
		var xhr = new XMLHttpRequest();
		xhr.open('POST', 'homeController/askForAllowSignUpOrNot.ajax', true);
		xhr.onreadystatechange = function () {
			if (xhr.readyState === 4 && xhr.status === 200 && xhr.responseText === 'true') {
				var sb = document.getElementById('signupBox');
				if (sb) sb.style.display = '';
			}
		};
		xhr.send('');
		if (typeof window.loadSiteConfig === 'function' && !window.KF_SITE) {
			window.loadSiteConfig(function (cfg) {
				if (!cfg) return;
				var t = document.getElementById('authTitle');
				var s = document.getElementById('authSubtitle');
				if (t) t.textContent = cfg.siteTitle;
				if (s) s.textContent = cfg.siteSubtitle;
				var note = document.getElementById('authNote');
				if (note) note.textContent = '登录遇到问题？请联系站点管理员';
			});
		}
	}

	if (document.readyState === 'loading') {
		document.addEventListener('DOMContentLoaded', init);
	} else {
		init();
	}
})();
