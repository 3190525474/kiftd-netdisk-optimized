package kohgylw.kiftd.server.service.impl;

import kohgylw.kiftd.server.service.*;
import org.springframework.stereotype.*;
import com.google.gson.Gson;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.nio.charset.CharsetEncoder;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import javax.annotation.Resource;
import javax.servlet.http.*;
import kohgylw.kiftd.server.util.*;
import kohgylw.kiftd.server.enumeration.VCLevel;
import kohgylw.kiftd.server.pojo.*;

@Service
public class AccountServiceImpl implements AccountService {
	@Resource
	private RSAKeyUtil ku;
	@Resource
	private LogUtil lu;
	@Resource
	private IpAddrGetter idg;
	@Resource
	private Gson gson;

	private static final long TIME_OUT = 30000L;
	private VerificationCodeFactory vcf;
	private CharsetEncoder ios8859_1Encoder;

	{
		ios8859_1Encoder = Charset.forName("ISO-8859-1").newEncoder();
		if (!ConfigureReader.instance().getVCLevel().equals(VCLevel.Close)) {
			int line = 6;
			int oval = 2;
			if (ConfigureReader.instance().getVCLevel() == VCLevel.Simplified) {
				line = 1;
				oval = 0;
			}
			vcf = new VerificationCodeFactory(45, line, oval, 'a', 'b', 'c', 'd', 'e', 'f', 'g', 'h', 'j', 'k', 'm',
					'n', 'p', 'q', 'r', 's', 't', 'w', 'x', 'y', 'z', '2', '3', '4', '5', '6', '7', '8', '9', 'A', 'B',
					'C', 'D', 'E', 'F', 'G', 'H', 'J', 'K', 'M', 'N', 'P', 'Q', 'R', 'S', 'T', 'W', 'X', 'Y', 'Z');
		}
	}

	private static final Set<String> focusAccount = new HashSet<>();
	private static final int MAX_LOGIN_FAILS = 5;
	private static final long LOGIN_LOCK_MS = 5 * 60 * 1000L;
	private static final Map<String, long[]> loginFailStore = new ConcurrentHashMap<>();
	private static final int MAX_SIGNUP_PER_WINDOW = 20;
	private static final long SIGNUP_WINDOW_MS = 10 * 60 * 1000L;
	private static final Map<String, long[]> signupRateStore = new ConcurrentHashMap<>();
	private static final Pattern ACCOUNT_PATTERN = Pattern.compile("^[A-Za-z0-9_][A-Za-z0-9_.-]{2,23}$");
	private static final Pattern EMAIL_PATTERN = Pattern
			.compile("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,32}$");

	private String getIp(final HttpServletRequest request) {
		try {
			return idg.getIpAddr(request);
		} catch (Exception e) {
			return request == null ? "-" : request.getRemoteAddr();
		}
	}

	private boolean isLoginLocked(final String key) {
		long[] rec = loginFailStore.get(key);
		return rec != null && rec.length > 1 && rec[1] > System.currentTimeMillis();
	}

	private void markLoginFail(final String key) {
		long now = System.currentTimeMillis();
		long[] rec = loginFailStore.computeIfAbsent(key, k -> new long[] { 0L, 0L, now });
		synchronized (rec) {
			if (rec[2] == 0L || now - rec[2] > 15 * 60 * 1000L) {
				rec[0] = 0L;
				rec[2] = now;
			}
			rec[0]++;
			if (rec[0] >= MAX_LOGIN_FAILS) {
				rec[1] = now + LOGIN_LOCK_MS;
				rec[0] = 0L;
				rec[2] = now;
			}
		}
	}

	private void clearLoginFail(final String key) {
		loginFailStore.remove(key);
	}

	private boolean isSignupRateLimited(final String ip) {
		long now = System.currentTimeMillis();
		long[] rec = signupRateStore.computeIfAbsent(ip, k -> new long[] { 0L, now });
		synchronized (rec) {
			if (now - rec[1] > SIGNUP_WINDOW_MS) {
				rec[0] = 0L;
				rec[1] = now;
			}
			if (rec[0] >= MAX_SIGNUP_PER_WINDOW) {
				return true;
			}
			rec[0]++;
			return false;
		}
	}

	private <T> T parseEncryptedJson(final String json, final Class<T> cls) {
		try {
			return gson.fromJson(json, cls);
		} catch (Exception e) {
			return gson.fromJson(json.replaceAll("\\\\", "\\\\\\\\"), cls);
		}
	}

	private String reqOr(final HttpServletRequest request, final String name, final String fallback) {
		String v = request.getParameter(name);
		if (v == null) {
			v = fallback;
		}
		return v == null ? "" : v;
	}

	public String checkLoginRequest(final HttpServletRequest request, final HttpSession session) {
		final String encrypted = request.getParameter("encrypted");
		final String ip = getIp(request);
		try {
			final String loginInfoStr = RSADecryptUtil.dncryption(encrypted, ku.getPrivateKey());
			final LoginInfoPojo info = parseEncryptedJson(loginInfoStr, LoginInfoPojo.class);
			if (System.currentTimeMillis() - Long.parseLong(info.getTime()) > TIME_OUT) {
				return "error";
			}
			final String accountId = info.getAccountId();
			if (!ConfigureReader.instance().foundAccount(accountId)) {
				return "accountnotfound";
			}
			final String canonical = ConfigureReader.instance().findAccountKey(accountId);
			final String lockKey = (canonical == null ? accountId : canonical).toLowerCase() + "|" + ip;
			if (isLoginLocked(lockKey)) {
				return "accountlocked";
			}
			final String status = ConfigureReader.instance().getAccountStatus(accountId);
			if ("pending".equals(status)) {
				return "accountpending";
			}
			if (!"active".equals(status)) {
				return "accountdisabled";
			}
			if (!ConfigureReader.instance().getVCLevel().equals(VCLevel.Close)) {
				synchronized (focusAccount) {
					if (focusAccount.contains(accountId)) {
						String reqVerCode = request.getParameter("vercode");
						String trueVerCode = (String) session.getAttribute("VERCODE");
						session.removeAttribute("VERCODE");
						if (reqVerCode == null || trueVerCode == null
								|| !trueVerCode.equals(reqVerCode.toLowerCase())) {
							return "needsubmitvercode";
						}
					}
				}
			}
			if (ConfigureReader.instance().checkAccountPwd(accountId, info.getAccountPwd())) {
				final String loginAcc = canonical == null ? accountId : canonical;
				// 管理端两步验证（TOTP）：密码正确后仍需提供 6 位动态码
				if (ConfigureReader.instance().isTotpEnabled(loginAcc)) {
					final String code = request.getParameter("totp");
					if (code == null || code.trim().isEmpty()) {
						return "needtotp";
					}
					if (!TotpUtil.verify(ConfigureReader.instance().getTotpSecret(loginAcc), code.trim())) {
						return "totpinvalid";
					}
				}
				// 首次登录强制改密 / 密码过期：让登录页先完成改密再登录
				if (ConfigureReader.instance().isForcePasswordChange(loginAcc)) {
					return "needchangepwd";
				}
				clearLoginFail(lockKey);
				// 登录成功后更换会话ID，防止会话固定攻击（旧 JSESSIONID 在登录后立即失效）
				try {
					request.changeSessionId();
				} catch (Throwable ignored) {
				}
				session.setAttribute("ACCOUNT", loginAcc);
				SessionRegistry.register(session, loginAcc, ip, request.getHeader("User-Agent"));
				if (!ConfigureReader.instance().getVCLevel().equals(VCLevel.Close)) {
					synchronized (focusAccount) {
						focusAccount.remove(accountId);
					}
				}
				ConfigureReader.instance().recordLoginSuccess(loginAcc, ip);
				final String ua = request.getHeader("User-Agent");
				ExtraDb.update("INSERT INTO LOGIN_HISTORY (id, account, ip, ua, created_at) VALUES (?, ?, ?, ?, ?)",
						java.util.UUID.randomUUID().toString(), loginAcc, ip,
						ua == null ? "" : (ua.length() > 190 ? ua.substring(0, 190) : ua), System.currentTimeMillis());
				lu.writeLoginEvent(request, loginAcc);
				return "permitlogin";
			}
			markLoginFail(lockKey);
			synchronized (focusAccount) {
				if (!ConfigureReader.instance().getVCLevel().equals(VCLevel.Close)) {
					focusAccount.add(accountId);
				}
			}
			if (isLoginLocked(lockKey)) {
				notifyLoginLock(accountId, ip);
				return "accountlocked";
			}
			return "accountpwderror";
		} catch (Exception e) {
			return "error";
		}
	}
	private void notifyLoginLock(final String accountId, final String ip) {
		new Thread(() -> {
			try {
				final ConfigureReader cr = ConfigureReader.instance();
				NotifyUtil.send(accountId, "登录异常提醒", "IP " + ip + " 多次输入错误密码，账户已被临时锁定 5 分钟。如非本人操作，请及时修改密码。");
				Map<String, Object> info = cr.getAccountInfo(accountId);
				String email = info == null || info.get("email") == null ? "" : String.valueOf(info.get("email"));
				if (!email.isEmpty() && MailUtil.isConfigured()) {
					StringBuilder body = new StringBuilder();
					body.append("您的账户 [").append(accountId).append("] 在 IP ").append(ip)
							.append(" 连续 5 次密码错误，账户已临时锁定 5 分钟。\r\n如非本人操作，建议立即修改密码。\r\n");
					MailUtil.send(MailUtil.currentConfig(), email, "【" + cr.getSiteTitle() + "】登录失败提醒", body.toString());
				}
			} catch (Exception ignored) {
			}
		}, "kiftd-login-alert").start();
	}

	public void logout(final HttpSession session) {
		SessionRegistry.removeBySession(session);
		session.invalidate();
	}

	public String getPublicKey() {
		PublicKeyInfo pki = new PublicKeyInfo();
		pki.setPublicKey(ku.getPublicKey());
		pki.setTime(System.currentTimeMillis());
		return gson.toJson(pki);
	}

	@Override
	public void getNewLoginVerCode(HttpServletRequest request, HttpServletResponse response, HttpSession session) {
		try {
			if (ConfigureReader.instance().getVCLevel().equals(VCLevel.Close)) {
				response.sendError(404);
			} else {
				VerificationCode vc = vcf.next(4);
				session.setAttribute("VERCODE", vc.getCode());
				response.setContentType("image/png");
				OutputStream out = response.getOutputStream();
				vc.saveTo(out);
				out.flush();
				out.close();
			}
		} catch (IOException e) {
			try {
				response.sendError(500);
			} catch (IOException e1) {
			}
		}
	}

	@Override
	public String doPong(HttpServletRequest request) {
		if (request.getSession().getAttribute("ACCOUNT") != null) {
			return "pong";
		}
		return "";
	}
	@Override
	public String changePassword(HttpServletRequest request) {
		if (!ConfigureReader.instance().isAllowChangePassword()) {
			return "illegal";
		}
		HttpSession session = request.getSession();
		final String account = (String) session.getAttribute("ACCOUNT");
		if (account == null) {
			return "mustlogin";
		}
		final String encrypted = request.getParameter("encrypted");
		try {
			final String str = RSADecryptUtil.dncryption(encrypted, ku.getPrivateKey());
			final ChangePasswordInfoPojo info = parseEncryptedJson(str, ChangePasswordInfoPojo.class);
			if (System.currentTimeMillis() - Long.parseLong(info.getTime()) > TIME_OUT) {
				return "error";
			}
			if (!ConfigureReader.instance().getVCLevel().equals(VCLevel.Close)) {
				synchronized (focusAccount) {
					if (focusAccount.contains(account)) {
						String reqVerCode = request.getParameter("vercode");
						String trueVerCode = (String) session.getAttribute("VERCODE");
						session.removeAttribute("VERCODE");
						if (reqVerCode == null || trueVerCode == null
								|| !trueVerCode.equals(reqVerCode.toLowerCase())) {
							return "needsubmitvercode";
						}
					}
				}
			}
			if (ConfigureReader.instance().checkAccountPwd(account, info.getOldPwd())) {
				if (!ConfigureReader.instance().getVCLevel().equals(VCLevel.Close)) {
					synchronized (focusAccount) {
						focusAccount.remove(account);
					}
				}
				String newPassword = info.getNewPwd();
				if (newPassword != null && ConfigureReader.instance().isValidNewPassword(newPassword)
						&& !newPassword.equalsIgnoreCase(account)) {
					if (ConfigureReader.instance().changePassword(account, newPassword)) {
						lu.writeChangePasswordEvent(request, account, newPassword);
						return "success";
					}
				}
				return "invalidnewpwd";
			} else {
				synchronized (focusAccount) {
					if (!ConfigureReader.instance().getVCLevel().equals(VCLevel.Close)) {
						focusAccount.add(account);
					}
				}
				return "oldpwderror";
			}
		} catch (Exception e) {
			lu.writeException(e);
			return "cannotchangepwd";
		}
	}
	@Override
	public String isAllowSignUp() {
		return ConfigureReader.instance().isAllowSignUp() ? "true" : "false";
	}

	@Override
	public String doSignUp(HttpServletRequest request) {
		final ConfigureReader cr = ConfigureReader.instance();
		if (!cr.isAllowSignUp()) {
			return "illegal";
		}
		HttpSession session = request.getSession();
		if (session.getAttribute("ACCOUNT") != null) {
			return "mustlogout";
		}
		final String ip = getIp(request);
		if (isSignupRateLimited(ip)) {
			return "toomanyrequests";
		}
		String reqVerCode = request.getParameter("vercode");
		if (!cr.getVCLevel().equals(VCLevel.Close)) {
			String trueVerCode = (String) session.getAttribute("VERCODE");
			session.removeAttribute("VERCODE");
			if (reqVerCode == null || trueVerCode == null || !trueVerCode.equals(reqVerCode.toLowerCase())) {
				return "needvercode";
			}
		}
		final String encrypted = request.getParameter("encrypted");
		try {
			final String str = RSADecryptUtil.dncryption(encrypted, ku.getPrivateKey());
			final SignUpInfoPojo info = parseEncryptedJson(str, SignUpInfoPojo.class);
			if (System.currentTimeMillis() - Long.parseLong(info.getTime()) > TIME_OUT) {
				return "error";
			}
			String account = info.getAccount() == null ? "" : info.getAccount().trim();
			String password = info.getPwd();
			String nickname = reqOr(request, "nickname", info.getNickname()).trim();
			String email = reqOr(request, "email", info.getEmail()).trim();
			String inviteCode = reqOr(request, "inviteCode", info.getInviteCode()).trim();
			if (cr.isSignUpNeedsInvite()) {
				String trueInvite = cr.getSignupInviteCode();
				if (trueInvite.length() == 0 || !trueInvite.equals(inviteCode)) {
					return "invalidinvite";
				}
			}
			if (!ACCOUNT_PATTERN.matcher(account).matches()) {
				return "invalidaccount";
			}
			if (cr.foundAccount(account)) {
				return "accountexists";
			}
			if (password == null || !cr.isValidNewPassword(password) || password.equalsIgnoreCase(account)) {
				return "invalidpwd";
			}
			if (nickname.length() > 32) {
				nickname = nickname.substring(0, 32);
			}
			if (email.length() > 100 || (email.length() > 0 && !EMAIL_PATTERN.matcher(email).matches())) {
				return "invalidemail";
			}
			final boolean review = cr.isSignUpNeedsReview();
			final String status = review ? "pending" : "active";
			if (cr.createNewAccount(account, password, "user", status, cr.getSignupAuth(), cr.getSignupGroup(),
					nickname, email)) {
				lu.writeSignUpEvent(request, account, status);
				if (review) {
					return "pending";
				}
				session.setAttribute("ACCOUNT", account);
				SessionRegistry.register(session, account, ip, request.getHeader("User-Agent"));
				cr.recordLoginSuccess(account, ip);
				return "success";
			}
			return "cannotsignup";
		} catch (Exception e) {
			lu.writeException(e);
			return "cannotsignup";
		}
	}
}
