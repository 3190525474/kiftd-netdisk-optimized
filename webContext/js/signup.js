(function () {
	'use strict';

	var cfg = null;

	function showAlert(text, ok) {
		var b = document.getElementById('alertbox');
		if (!b) return;
		b.textContent = text;
		b.className = 'auth-alert show' + (ok ? ' ok' : '');
	}

	function setLoading(on) {
		var btn = document.getElementById('signupBtn');
		if (!btn) return;
		btn.disabled = !!on;
		btn.textContent = on ? '正在提交...' : '创建账户';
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

	function pwdScore(p) {
		var score = 0;
		if (p.length >= 6) score++;
		if (p.length >= 10) score++;
		if (/[a-z]/.test(p) && /[A-Z]/.test(p)) score++;
		if (/\d/.test(p)) score++;
		if (/[^A-Za-z0-9]/.test(p)) score++;
		return Math.min(score, 4);
	}

	function updateStrength() {
		var pwd = document.getElementById('accountpwd');
		var bar = document.getElementById('pwdStrengthBar');
		if (!pwd || !bar) return;
		var s = pwd.value ? pwdScore(pwd.value) : 0;
		var colors = ['#e5484d', '#f59e0b', '#eab308', '#3b82f6', '#18a058'];
		bar.style.width = (s * 25) + '%';
		bar.style.background = colors[s];
	}
	function setLoading2(on) {
		var btn = document.getElementById('signupBtn');
		if (!btn) return;
		btn.disabled = !!on;
		btn.textContent = on ? '\u6b63\u5728\u63d0\u4ea4...' : '\u521b\u5efa\u8d26\u6237';
	}

	function sendSignUp(encrypted) {
		var vc = document.getElementById('vercode');
		var xhr = new XMLHttpRequest();
		xhr.open('POST', 'homeController/doSigUp.ajax', true);
		xhr.setRequestHeader('Content-Type', 'application/x-www-form-urlencoded; charset=UTF-8');
		xhr.onreadystatechange = function () {
			if (xhr.readyState !== 4) return;
			if (xhr.status !== 200) { setLoading2(false); showAlert('\u6ce8\u518c\u8bf7\u6c42\u5931\u8d25\uff0c\u8bf7\u68c0\u67e5\u7f51\u7edc'); return; }
			var r = xhr.responseText;
			if (r === 'success') { window.location.href = '/home.html'; return; }
			setLoading2(false);
			if (r === 'pending') { showAlert('\u6ce8\u518c\u7533\u8bf7\u5df2\u63d0\u4ea4\uff0c\u7b49\u5f85\u7ba1\u7406\u5458\u5ba1\u6838\u901a\u8fc7\u540e\u5373\u53ef\u767b\u5f55', true); }
			else if (r === 'illegal') { showAlert('\u6ce8\u518c\u529f\u80fd\u5df2\u5173\u95ed'); }
			else if (r === 'accountexists') { markError('accountid', true); showAlert('\u8be5\u8d26\u6237\u540d\u5df2\u5b58\u5728\uff0c\u8bf7\u66f4\u6362'); }
			else if (r === 'invalidaccount') { markError('accountid', true); showAlert('\u8d26\u6237\u540d\u9700\u4e3a 3-24 \u4f4d\u5b57\u6bcd\u3001\u6570\u5b57\u3001\u4e0b\u5212\u7ebf\u3001\u70b9\u6216\u77ed\u6a2a\u7ebf'); }
			else if (r === 'invalidpwd') { markError('accountpwd', true); markError('repaccountpwd', true); showAlert('\u5bc6\u7801\u4e0d\u7b26\u5408\u5b89\u5168\u8981\u6c42\uff08\u957f\u5ea6\u4e0d\u8db3\u3001\u5168\u90e8\u76f8\u540c\u6216\u4e0e\u8d26\u6237\u540d\u76f8\u540c\uff09'); }
			else if (r === 'invalidemail') { markError('email', true); showAlert('\u90ae\u7bb1\u683c\u5f0f\u4e0d\u6b63\u786e'); }
			else if (r === 'invalidinvite') { markError('inviteCode', true); showAlert('\u9080\u8bf7\u7801\u65e0\u6548\uff0c\u8bf7\u5411\u7ba1\u7406\u5458\u786e\u8ba4'); }
			else if (r === 'needvercode') { showVercode(); showAlert('\u8bf7\u8f93\u5165\u56fe\u5f62\u9a8c\u8bc1\u7801\u540e\u91cd\u65b0\u63d0\u4ea4'); }
			else if (r === 'toomanyrequests') { showAlert('\u64cd\u4f5c\u8fc7\u4e8e\u9891\u7e41\uff0c\u8bf7\u7a0d\u540e\u518d\u8bd5'); }
			else if (r === 'mustlogout') { showAlert('\u60a8\u5df2\u767b\u5f55\uff0c\u8bf7\u5148\u6ce8\u9500\u540e\u518d\u6ce8\u518c'); }
			else if (r === 'error') { showAlert('\u6ce8\u518c\u8bf7\u6c42\u6821\u9a8c\u5931\u8d25\uff0c\u8bf7\u91cd\u8bd5'); }
			else { showAlert('\u6ce8\u518c\u5931\u8d25\uff1a' + r); }
		};
		var g = function (id) { var el = document.getElementById(id); return el ? el.value : ''; };
		xhr.send('encrypted=' + encodeURIComponent(encrypted) + '&vercode=' + encodeURIComponent(vc ? vc.value : '') + '&nickname=' + encodeURIComponent(g('nickname').trim()) + '&email=' + encodeURIComponent(g('email').trim()) + '&inviteCode=' + encodeURIComponent(g('inviteCode').trim()));
	}
	function doSignUp(e) {
		if (e) e.preventDefault();
		if (cfg && cfg.signupEnabled === false) { showAlert('\u6ce8\u518c\u529f\u80fd\u5df2\u5173\u95ed'); return; }
		var v = function (id) { var el = document.getElementById(id); return el ? el.value : ''; };
		var account = v('accountid').trim();
		var nickname = v('nickname').trim();
		var email = v('email').trim();
		var pwd = v('accountpwd');
		var rep = v('repaccountpwd');
		var invite = v('inviteCode').trim();
		var minLen = (cfg && cfg.passwordMinLength) || 6;
		['accountid', 'accountpwd', 'repaccountpwd', 'email', 'inviteCode'].forEach(function (id) { markError(id, false); });
		if (!account) { markError('accountid', true); showAlert('\u8bf7\u8f93\u5165\u8d26\u6237\u540d'); return; }
		if (!/^[A-Za-z0-9_][A-Za-z0-9_.-]{2,23}$/.test(account)) { markError('accountid', true); showAlert('\u8d26\u6237\u540d\u9700\u4e3a 3-24 \u4f4d\u5b57\u6bcd\u3001\u6570\u5b57\u3001\u4e0b\u5212\u7ebf\u3001\u70b9\u6216\u77ed\u6a2a\u7ebf'); return; }
		if (!pwd) { markError('accountpwd', true); showAlert('\u8bf7\u8bbe\u7f6e\u5bc6\u7801'); return; }
		if (pwd.length < minLen || pwd.length > 64) { markError('accountpwd', true); showAlert('\u5bc6\u7801\u957f\u5ea6\u9700\u4e3a ' + minLen + '-64 \u4f4d'); return; }
		if (pwd.toLowerCase() === account.toLowerCase()) { markError('accountpwd', true); showAlert('\u5bc6\u7801\u4e0d\u80fd\u4e0e\u8d26\u6237\u540d\u76f8\u540c'); return; }
		if (pwd !== rep) { markError('repaccountpwd', true); showAlert('\u4e24\u6b21\u8f93\u5165\u7684\u5bc6\u7801\u4e0d\u4e00\u81f4'); return; }
		if (email && !/^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,32}$/.test(email)) { markError('email', true); showAlert('\u90ae\u7bb1\u683c\u5f0f\u4e0d\u6b63\u786e'); return; }
		if (cfg && cfg.signupNeedsInvite && !invite) { markError('inviteCode', true); showAlert('\u8bf7\u8f93\u5165\u9080\u8bf7\u7801'); return; }
		setLoading2(true);
		var xhr = new XMLHttpRequest();
		xhr.open('POST', 'homeController/getPublicKey.ajax', true);
		xhr.onreadystatechange = function () {
			if (xhr.readyState !== 4) return;
			if (xhr.status !== 200) { setLoading2(false); showAlert('\u6ce8\u518c\u8bf7\u6c42\u5931\u8d25\uff0c\u8bf7\u68c0\u67e5\u7f51\u7edc'); return; }
			try {
				var info = JSON.parse(xhr.responseText);
				var payload = JSON.stringify({ account: account, pwd: pwd, time: String(info.time) });
				var enc = new JSEncrypt();
				enc.setPublicKey(info.publicKey);
				sendSignUp(enc.encrypt(payload));
			} catch (err) { setLoading2(false); showAlert('\u6ce8\u518c\u52a0\u5bc6\u5931\u8d25\uff0c\u8bf7\u5237\u65b0\u91cd\u8bd5'); }
		};
		xhr.send('');
	}
	function applyCfg(c) {
		cfg = c;
		if (!c) return;
		var t = document.getElementById('authTitle');
		var s = document.getElementById('authSubtitle');
		if (t) t.textContent = c.siteTitle;
		if (s) s.textContent = c.siteSubtitle;
		var inv = document.getElementById('inviteBox');
		if (inv && c.signupNeedsInvite) inv.style.display = '';
		var hint = document.getElementById('signupHint');
		if (hint && c.signupNeedsReview) hint.textContent = '\u63d0\u4ea4\u540e\u9700\u7ba1\u7406\u5458\u5ba1\u6838\u901a\u8fc7\u624d\u80fd\u767b\u5f55';
		var ph = document.getElementById('pwdHint');
		if (ph) ph.textContent = '\u81f3\u5c11 ' + (c.passwordMinLength || 6) + ' \u4f4d\uff0c\u4e0d\u80fd\u4e0e\u8d26\u6237\u540d\u76f8\u540c\u6216\u5168\u90e8\u76f8\u540c\u5b57\u7b26';
		if (c.signupEnabled === false) showAlert('\u7ad9\u70b9\u5df2\u5173\u95ed\u6ce8\u518c\u529f\u80fd');
	}

	function init() {
		var form = document.getElementById('signupForm');
		if (form) form.addEventListener('submit', doSignUp);
		var pwd = document.getElementById('accountpwd');
		if (pwd) pwd.addEventListener('input', updateStrength);
		var img = document.getElementById('showvercode');
		if (img) img.addEventListener('click', getNewVerCode);
		['accountid', 'accountpwd', 'repaccountpwd', 'email', 'inviteCode'].forEach(function (id) {
			var el = document.getElementById(id);
			if (el) el.addEventListener('input', function () { markError(id, false); });
		});
		var acc = document.getElementById('accountid');
		if (acc) acc.focus();
		if (window.KF_SITE) applyCfg(window.KF_SITE);
		if (typeof window.loadSiteConfig === 'function') window.loadSiteConfig(applyCfg);
	}

	if (document.readyState === 'loading') {
		document.addEventListener('DOMContentLoaded', init);
	} else {
		init();
	}
})();
