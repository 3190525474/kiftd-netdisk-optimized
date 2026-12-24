package kohgylw.kiftd.server.controller;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;

import javax.annotation.Resource;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpSession;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import com.google.gson.Gson;

import kohgylw.kiftd.printer.Printer;
import kohgylw.kiftd.server.ctl.KiftdCtl;
import kohgylw.kiftd.server.util.ConfigureReader;
import kohgylw.kiftd.server.util.LogUtil;

import java.lang.management.ManagementFactory;
import java.lang.management.RuntimeMXBean;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import javax.servlet.http.HttpServletResponse;

import org.springframework.web.multipart.MultipartFile;

import kohgylw.kiftd.server.util.DedupUtil;
import kohgylw.kiftd.server.util.ExtraDb;
import kohgylw.kiftd.server.util.MailUtil;
import kohgylw.kiftd.server.util.NotifyUtil;
import kohgylw.kiftd.server.util.SessionRegistry;
import kohgylw.kiftd.server.util.TotpUtil;

/**
 * Web admin console APIs (account management, site settings, audit logs).
 * All endpoints require a logged-in super admin session.
 */
@Controller
@RequestMapping({ "/adminApi" })
public class AdminController {

	@Resource
	private Gson gson;
	@Resource
	private LogUtil lu;

	private String json(Map<String, Object> m) {
		return gson.toJson(m);
	}

	private String currentAdmin(HttpServletRequest request) {
		HttpSession session = request.getSession(false);
		if (session == null) {
			return null;
		}
		String acc = (String) session.getAttribute("ACCOUNT");
		if (acc == null) {
			return null;
		}
		ConfigureReader cr = ConfigureReader.instance();
		if (!cr.foundAccount(acc) || !cr.isAccountActive(acc) || !cr.isSuperAdmin(acc)) {
			return null;
		}
		return cr.findAccountKey(acc);
	}

	private String forbidden() {
		Map<String, Object> r = new LinkedHashMap<>();
		r.put("ok", false);
		r.put("code", "forbidden");
		r.put("msg", "需要超级管理员权限");
		return json(r);
	}

	private Map<String, Object> siteMap(ConfigureReader cr, boolean forAdmin) {
		Map<String, Object> s = new LinkedHashMap<>();
		s.put("siteTitle", cr.getSiteTitle());
		s.put("siteSubtitle", cr.getSiteSubtitle());
		s.put("siteBackground", cr.getSiteBackground());
		s.put("siteAccent", cr.getSiteAccent());
		s.put("siteAnnouncement", cr.getSiteAnnouncement());
		s.put("siteFooter", cr.getSiteFooter());
		s.put("siteLoginText", cr.getSiteLoginText());
		s.put("siteBackgrounds", cr.getSiteBackgrounds());
		s.put("signupMode", cr.getSignupMode());
		s.put("signupAuth", cr.getSignupAuth());
		s.put("signupGroup", cr.getSignupGroup());
		s.put("passwordMinLength", cr.getPasswordMinLength());
		s.put("vcLevel", String.valueOf(cr.getVCLevel()));
		s.put("mustLogin", cr.mustLogin());
		s.put("allowChangePassword", cr.isAllowChangePassword());
		if (forAdmin) {
			s.put("signupInviteCode", cr.getSignupInviteCode());
		}
		return s;
	}

	@RequestMapping(value = { "/getOverview.ajax" }, method = RequestMethod.POST, produces = { "application/json;charset=UTF-8" })
	@ResponseBody
	public String getOverview(final HttpServletRequest request) {
		final String admin = currentAdmin(request);
		if (admin == null) {
			return forbidden();
		}
		ConfigureReader cr = ConfigureReader.instance();
		Map<String, Object> r = new LinkedHashMap<>();
		r.put("ok", true);
		r.put("current", admin);
		r.put("site", siteMap(cr, true));
		List<Map<String, Object>> accounts = cr.listAccounts();
		r.put("accounts", accounts);
		int active = 0;
		int pending = 0;
		int disabled = 0;
		int adminCount = 0;
		for (Map<String, Object> a : accounts) {
			String st = String.valueOf(a.get("status"));
			if ("active".equals(st)) {
				active++;
			} else if ("pending".equals(st)) {
				pending++;
			} else {
				disabled++;
			}
			if ("admin".equals(String.valueOf(a.get("role")))) {
				adminCount++;
			}
		}
		Map<String, Object> stats = new LinkedHashMap<>();
		stats.put("total", accounts.size());
		stats.put("active", active);
		stats.put("pending", pending);
		stats.put("disabled", disabled);
		stats.put("admins", adminCount);
		r.put("stats", stats);
		r.put("server", serverPayload(cr, false));
		r.put("logs", lu.readRecentLogs(160));
		return json(r);
	}

	/**
	 * 汇总服务器运行状态、已保存设置、待重启项、访问策略（可选附带输出信息）。
	 */
	private Map<String, Object> serverPayload(ConfigureReader cr, boolean withConsole) {
		Map<String, Object> s = new LinkedHashMap<>();
		final long startedAt = KiftdCtl.getStartedAt();
		final boolean running = KiftdCtl.isServerRunning();
		final RuntimeMXBean rt = ManagementFactory.getRuntimeMXBean();
		s.put("running", running && startedAt > 0);
		s.put("version", "1.2.3-optimized");
		s.put("pid", rt.getName().split("@")[0]);
		s.put("startTime", startedAt);
		s.put("uptimeSeconds", startedAt > 0 ? Math.max(0L, (System.currentTimeMillis() - startedAt) / 1000L) : 0L);
		s.put("javaVersion", System.getProperty("java.version"));
		s.put("os", System.getProperty("os.name") + " " + System.getProperty("os.arch"));
		s.put("runtime", cr.getRuntimeServerInfo());
		s.put("settings", cr.getSavedServerSettings());
		s.put("restartRequired", cr.getRestartRequiredKeys());
		s.put("access", cr.getAccessPolicy());
		if (withConsole) {
			s.put("console", Printer.recentMessages(160));
		}
		return s;
	}

	@RequestMapping(value = { "/getServer.ajax" }, method = RequestMethod.POST, produces = { "application/json;charset=UTF-8" })
	@ResponseBody
	public String getServer(final HttpServletRequest request) {
		final String admin = currentAdmin(request);
		if (admin == null) {
			return forbidden();
		}
		Map<String, Object> r = new LinkedHashMap<>();
		r.put("ok", true);
		r.put("server", serverPayload(ConfigureReader.instance(), true));
		r.put("console", Printer.recentMessages(160));
		r.put("dedup", DedupUtil.stats());
		return json(r);
	}

	@RequestMapping(value = { "/saveServerSettings.ajax" }, method = RequestMethod.POST, produces = { "application/json;charset=UTF-8" })
	@ResponseBody
	public String saveServerSettings(final HttpServletRequest request,
			@RequestParam(value = "port", required = false) String port,
			@RequestParam(value = "mustLogin", required = false) String mustLogin,
			@RequestParam(value = "vcLevel", required = false) String vcLevel,
			@RequestParam(value = "bufferKb", required = false) String bufferKb,
			@RequestParam(value = "logLevel", required = false) String logLevel,
			@RequestParam(value = "allowChangePassword", required = false) String allowChangePassword,
			@RequestParam(value = "openFileChain", required = false) String openFileChain,
			@RequestParam(value = "fsPath", required = false) String fsPath,
			@RequestParam(value = "extendPaths", required = false) String extendPaths,
			@RequestParam(value = "httpsEnable", required = false) String httpsEnable,
			@RequestParam(value = "httpsPort", required = false) String httpsPort,
			@RequestParam(value = "httpsKeyPass", required = false) String httpsKeyPass,
			@RequestParam(value = "ipXff", required = false) String ipXff,
			@RequestParam(value = "videoFfmpeg", required = false) String videoFfmpeg,
			@RequestParam(value = "downloadZip", required = false) String downloadZip,
			@RequestParam(value = "webdav", required = false) String webdav,
			@RequestParam(value = "recycleBin", required = false) String recycleBin,
			@RequestParam(value = "mysqlEnable", required = false) String mysqlEnable,
			@RequestParam(value = "mysqlUrl", required = false) String mysqlUrl,
			@RequestParam(value = "mysqlUser", required = false) String mysqlUser,
			@RequestParam(value = "mysqlPassword", required = false) String mysqlPassword,
			@RequestParam(value = "mysqlTimezone", required = false) String mysqlTimezone,
			@RequestParam(value = "recycleDays", required = false) String recycleDays,
			@RequestParam(value = "passwordRequireComplex", required = false) String passwordRequireComplex,
			@RequestParam(value = "passwordExpireDays", required = false) String passwordExpireDays) {
		final String admin = currentAdmin(request);
		if (admin == null) {
			return forbidden();
		}
		Map<String, String> form = new LinkedHashMap<>();
		if (port != null) form.put("port", port);
		if (mustLogin != null) form.put("mustLogin", mustLogin);
		if (vcLevel != null) form.put("vcLevel", vcLevel);
		if (bufferKb != null) form.put("bufferKb", bufferKb);
		if (logLevel != null) form.put("logLevel", logLevel);
		if (allowChangePassword != null) form.put("allowChangePassword", allowChangePassword);
		if (openFileChain != null) form.put("openFileChain", openFileChain);
		if (fsPath != null) form.put("fsPath", fsPath);
		if (httpsEnable != null) form.put("httpsEnable", httpsEnable);
		if (httpsPort != null) form.put("httpsPort", httpsPort);
		if (httpsKeyPass != null) form.put("httpsKeyPass", httpsKeyPass);
		if (ipXff != null) form.put("ipXff", ipXff);
		if (videoFfmpeg != null) form.put("videoFfmpeg", videoFfmpeg);
		if (downloadZip != null) form.put("downloadZip", downloadZip);
		if (webdav != null) form.put("webdav", webdav);
		if (recycleBin != null) form.put("recycleBin", recycleBin);
		if (mysqlEnable != null) form.put("mysqlEnable", mysqlEnable);
		if (mysqlUrl != null) form.put("mysqlUrl", mysqlUrl);
		if (mysqlUser != null) form.put("mysqlUser", mysqlUser);
		if (mysqlPassword != null) form.put("mysqlPassword", mysqlPassword);
		if (mysqlTimezone != null) form.put("mysqlTimezone", mysqlTimezone);
		if (recycleDays != null) form.put("recycleDays", recycleDays);
		if (passwordRequireComplex != null) form.put("passwordRequireComplex", passwordRequireComplex);
		if (passwordExpireDays != null) form.put("passwordExpireDays", passwordExpireDays);
		ConfigureReader cr = ConfigureReader.instance();
		String err = cr.updateServerSettingsFromForm(form, extendPaths);
		Map<String, Object> r = new LinkedHashMap<>();
		if (err != null) {
			r.put("ok", false);
			r.put("code", err);
			r.put("msg", serverErrorText(err));
			return json(r);
		}
		lu.writeAdminEvent(request, admin, "SaveServerSettings",
				"port=" + cr.getInitPort() + ", fsPath=" + cr.getInitFileSystemPath() + ", restartRequired="
						+ cr.getRestartRequiredKeys());
		r.put("ok", true);
		List<String> pending = cr.getRestartRequiredKeys();
		r.put("msg", pending.isEmpty() ? "服务器设置已保存并生效" : "服务器设置已保存；端口/存储路径等启动项需重启服务后生效");
		r.put("server", serverPayload(cr, false));
		return json(r);
	}

	@RequestMapping(value = { "/saveAccessPolicy.ajax" }, method = RequestMethod.POST, produces = { "application/json;charset=UTF-8" })
	@ResponseBody
	public String saveAccessPolicy(final HttpServletRequest request,
			@RequestParam(value = "defaultMaxSize", required = false) String defaultMaxSize,
			@RequestParam(value = "defaultMaxRate", required = false) String defaultMaxRate,
			@RequestParam(value = "ipAllow", required = false) String ipAllow,
			@RequestParam(value = "ipBanned", required = false) String ipBanned,
			@RequestParam(value = "importAccount", required = false) String importAccount,
			@RequestParam(value = "defaultQuota", required = false) String defaultQuota) {
		final String admin = currentAdmin(request);
		if (admin == null) {
			return forbidden();
		}
		Map<String, String> values = new LinkedHashMap<>();
		if (defaultMaxSize != null) values.put("defaultMaxSize", defaultMaxSize);
		if (defaultMaxRate != null) values.put("defaultMaxRate", defaultMaxRate);
		if (ipAllow != null) values.put("ipAllow", ipAllow);
		if (ipBanned != null) values.put("ipBanned", ipBanned);
		if (importAccount != null) values.put("importAccount", importAccount);
		if (defaultQuota != null) values.put("defaultQuota", defaultQuota);
		ConfigureReader cr = ConfigureReader.instance();
		String err = cr.updateAccessPolicy(values);
		Map<String, Object> r = new LinkedHashMap<>();
		if (err != null) {
			r.put("ok", false);
			r.put("code", err);
			r.put("msg", accessErrorText(err));
			return json(r);
		}
		lu.writeAdminEvent(request, admin, "SaveAccessPolicy",
				"maxSize=" + cr.getAccessPolicy().get("defaultMaxSize") + ", maxRate="
						+ cr.getAccessPolicy().get("defaultMaxRate"));
		r.put("ok", true);
		r.put("msg", "访问策略已保存并生效");
		r.put("access", cr.getAccessPolicy());
		return json(r);
	}

	@RequestMapping(value = { "/restartServer.ajax" }, method = RequestMethod.POST, produces = { "application/json;charset=UTF-8" })
	@ResponseBody
	public String restartServer(final HttpServletRequest request) {
		final String admin = currentAdmin(request);
		if (admin == null) {
			return forbidden();
		}
		Map<String, Object> r = new LinkedHashMap<>();
		if (!KiftdCtl.scheduleRestart(800L)) {
			r.put("ok", false);
			r.put("msg", "服务器正在重启或停止中，请稍候重试");
			return json(r);
		}
		lu.writeAdminEvent(request, admin, "RestartServer", "restart requested from admin console");
		r.put("ok", true);
		r.put("msg", "服务器正在重启，完成后请重新登录");
		return json(r);
	}

	@RequestMapping(value = { "/stopServer.ajax" }, method = RequestMethod.POST, produces = { "application/json;charset=UTF-8" })
	@ResponseBody
	public String stopServer(final HttpServletRequest request) {
		final String admin = currentAdmin(request);
		if (admin == null) {
			return forbidden();
		}
		Map<String, Object> r = new LinkedHashMap<>();
		if (!KiftdCtl.scheduleStop(800L)) {
			r.put("ok", false);
			r.put("msg", "服务器正在重启或停止中，请稍候重试");
			return json(r);
		}
		lu.writeAdminEvent(request, admin, "StopServer", "stop requested from admin console");
		r.put("ok", true);
		r.put("msg", "服务器正在停止");
		return json(r);
	}

	private String serverErrorText(String code) {
		if ("invalidport".equals(code)) return "端口必须为 1-65535 的整数";
		if ("invalidmustlogin".equals(code)) return "必须登录选项无效";
		if ("invalidvc".equals(code)) return "验证码设置无效";
		if ("invalidbuffer".equals(code)) return "缓存大小必须为 1-65536 KB 之间的整数";
		if ("invalidlog".equals(code)) return "日志等级设置无效";
		if ("invalidchangepwd".equals(code)) return "允许修改密码设置无效";
		if ("invalidfilechain".equals(code)) return "永久资源链接设置无效";
		if ("invalidfspath".equals(code)) return "主文件系统路径无效：必须是已存在且可读写的绝对路径";
		if ("invalidextend".equals(code)) return "扩展存储区路径无效：必须是已存在且可读写的绝对路径";
		if ("invalidextenddup".equals(code)) return "扩展存储区路径重复";
		if ("invalidextendmain".equals(code)) return "扩展存储区不能与主文件系统路径相同";
		if ("invalidextendcount".equals(code)) return "扩展存储区数量超出上限";
		if ("invalidhttps".equals(code)) return "HTTPS 设置无效";
		if ("httpscertmissing".equals(code)) return "未找到 HTTPS 证书：请在程序主目录放置 https.p12 或 https.jks";
		if ("invalidflag".equals(code)) return "功能开关取值无效";
		if ("invalidrecyclebin".equals(code)) return "删除留档路径必须是已存在且可读写的绝对路径";
		if ("invalidmysql".equals(code)) return "MySQL 设置无效：请检查地址（需包含数据库名）、用户名";
		if ("savefailed".equals(code)) return "写入配置文件失败，原配置未改变";
		if ("invalidsize".equals(code)) return "上传上限格式无效，例如 10GB、500MB";
		if ("invalidrate".equals(code)) return "下载限速格式无效，例如 2MB、500KB";
		if ("invalidquota".equals(code)) return "空间配额格式无效，例如 10GB、500MB，留空表示不限制";
		if ("invalidrecycledays".equals(code)) return "回收站保留天数必须为 0-365 的整数（0 表示关闭回收站）";
		if ("invalidpwdpolicy".equals(code)) return "密码策略设置无效：复杂度需为布尔值，有效期 0-3650 天";
		return "设置保存失败：" + code;
	}

	private String accessErrorText(String code) {
		if ("invalidsize".equals(code)) return "默认上传上限格式无效，例如 10GB、500MB、-1（不限制）";
		if ("invalidrate".equals(code)) return "默认下载限速格式无效，例如 2MB、500KB";
		if ("invalidip".equals(code)) return "IP 列表格式无效，每行或用分号分隔单个 IPv4/IPv6 地址";
		if ("invalidimportaccount".equals(code)) return "导入账户不存在或格式无效，可留空使用内置 SYS_IN";
		if ("invalidquota".equals(code)) return "默认空间配额格式无效，例如 10GB、500MB，留空不限制";
		if ("notfound".equals(code)) return "账户不存在";
		if ("savefailed".equals(code)) return "写入账户配置文件失败，原配置未改变";
		return "访问策略保存失败：" + code;
	}
	@RequestMapping(value = { "/saveSettings.ajax" }, method = RequestMethod.POST, produces = { "application/json;charset=UTF-8" })
	@ResponseBody
	public String saveSettings(final HttpServletRequest request,
			@RequestParam(value = "title", required = false) String title,
			@RequestParam(value = "subtitle", required = false) String subtitle,
			@RequestParam(value = "background", required = false) String background,
			@RequestParam(value = "accent", required = false) String accent,
			@RequestParam(value = "announcement", required = false) String announcement,
			@RequestParam(value = "footer", required = false) String footer,
			@RequestParam(value = "signupMode", required = false) String signupMode,
			@RequestParam(value = "signupInvite", required = false) String signupInvite,
			@RequestParam(value = "signupAuth", required = false) String signupAuth,
			@RequestParam(value = "signupGroup", required = false) String signupGroup,
			@RequestParam(value = "passwordMinLength", required = false) String passwordMinLength,
			@RequestParam(value = "loginText", required = false) String loginText,
			@RequestParam(value = "backgrounds", required = false) String backgrounds) {
		final String admin = currentAdmin(request);
		if (admin == null) {
			return forbidden();
		}
		ConfigureReader cr = ConfigureReader.instance();
		Map<String, String> values = new LinkedHashMap<>();
		if (title != null) values.put("site.title", title);
		if (subtitle != null) values.put("site.subtitle", subtitle);
		if (background != null) values.put("site.background", background);
		if (accent != null) values.put("site.accent", accent);
		if (announcement != null) values.put("site.announcement", announcement);
		if (footer != null) values.put("site.footer", footer);
		if (signupMode != null) values.put("signup.mode", signupMode);
		if (signupInvite != null) values.put("signup.invite", signupInvite);
		if (signupAuth != null) values.put("signup.auth", signupAuth);
		if (signupGroup != null) values.put("signup.group", signupGroup);
		if (passwordMinLength != null) values.put("password.minLength", passwordMinLength);
		if (loginText != null) values.put("site.loginText", loginText);
		if (backgrounds != null) values.put("site.backgrounds", backgrounds);
		boolean saved = cr.updateSiteConfig(values);
		Map<String, Object> r = new LinkedHashMap<>();
		r.put("ok", saved);
		r.put("msg", saved ? "设置已保存并生效"
				: "保存失败：请检查主题色(#RRGGBB)、背景图(http(s):// 或 / 开头且无空格)、标题/副标题长度、邀请码模式必须填写邀请码、密码最小长度(4-32)");
		if (saved) {
			lu.writeAdminEvent(request, admin, "SaveSettings",
					"title=" + cr.getSiteTitle() + ", signupMode=" + cr.getSignupMode());
			r.put("site", siteMap(cr, true));
		}
		return json(r);
	}
	@RequestMapping(value = { "/saveAccount.ajax" }, method = RequestMethod.POST, produces = { "application/json;charset=UTF-8" })
	@ResponseBody
	public String saveAccount(final HttpServletRequest request,
			@RequestParam("account") String account,
			@RequestParam(value = "pwd", required = false) String pwd,
			@RequestParam(value = "role", required = false) String role,
			@RequestParam(value = "status", required = false) String status,
			@RequestParam(value = "auth", required = false) String auth,
			@RequestParam(value = "group", required = false) String group,
			@RequestParam(value = "nickname", required = false) String nickname,
			@RequestParam(value = "email", required = false) String email,
			@RequestParam(value = "maxSize", required = false) String maxSize,
			@RequestParam(value = "maxRate", required = false) String maxRate,
			@RequestParam(value = "quota", required = false) String quota,
			@RequestParam(value = "forcePwdChange", required = false) String forcePwdChange) {
		final String admin = currentAdmin(request);
		if (admin == null) {
			return forbidden();
		}
		ConfigureReader cr = ConfigureReader.instance();
		Map<String, Object> r = new LinkedHashMap<>();
		final String name = account == null ? "" : account.trim();
		final String existingKey = cr.findAccountKey(name);
		final boolean isCreate = existingKey == null;
		if ("admin".equalsIgnoreCase(name) && existingKey != null) {
			role = "admin";
			status = "active";
		}
		if (existingKey != null && existingKey.equalsIgnoreCase(admin)) {
			String rl = role == null || role.trim().isEmpty() ? "user" : role.trim();
			String stt = status == null || status.trim().isEmpty() ? "active" : status.trim();
			if (!"admin".equalsIgnoreCase(rl) || !"active".equalsIgnoreCase(stt)) {
				r.put("ok", false);
				r.put("code", "selfprotect");
				r.put("msg", "\u4e0d\u80fd\u964d\u7ea7\u6216\u505c\u7528\u5f53\u524d\u767b\u5f55\u7684\u7ba1\u7406\u5458\u8d26\u6237\uff0c\u8bf7\u7531\u5176\u4ed6\u7ba1\u7406\u5458\u64cd\u4f5c");
				return json(r);
			}
		}
		if (email != null && email.trim().length() > 0) {
			if (email.trim().length() > 100 || !email.trim().matches("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,32}$")) {
				r.put("ok", false);
				r.put("code", "invalidemail");
				r.put("msg", "邮箱格式不正确");
				return json(r);
			}
		}
		if (nickname != null && nickname.trim().length() > 32) {
			nickname = nickname.trim().substring(0, 32);
		}
		if (isCreate && (pwd == null || pwd.trim().length() == 0)) {
			r.put("ok", false);
			r.put("code", "invalidpwd");
			r.put("msg", "新建账户必须设置密码");
			return json(r);
		}
		if (!ConfigureReader.isValidLimitValue(maxSize)) {
			r.put("ok", false);
			r.put("code", "invalidsize");
			r.put("msg", "上传上限格式无效，例如 500MB、10GB，留空跟随全局默认");
			return json(r);
		}
		if (!ConfigureReader.isValidLimitValue(maxRate)) {
			r.put("ok", false);
			r.put("code", "invalidrate");
			r.put("msg", "下载限速格式无效，例如 2MB、500KB，留空跟随全局默认");
			return json(r);
		}
		if (!ConfigureReader.isValidLimitValue(quota)) {
			r.put("ok", false);
			r.put("code", "invalidquota");
			r.put("msg", "空间配额格式无效，例如 10GB、500MB，留空跟随全局默认");
			return json(r);
		}
		String err = cr.saveAccountByAdmin(name, pwd, role, status, auth, group, nickname, email);
		if (err != null) {
			r.put("ok", false);
			r.put("code", err);
			r.put("msg", errorText(err));
			return json(r);
		}
		if (maxSize != null || maxRate != null || quota != null) {
			String limErr = cr.updateAccountLimits(name, maxSize, maxRate, quota);
			if (limErr != null) {
				r.put("ok", false);
				r.put("code", limErr);
				r.put("msg", "账户资料已保存，但限额写入失败：" + serverErrorText(limErr));
				return json(r);
			}
		}
		if (forcePwdChange != null) {
			cr.setMustChangePassword(name, "true".equalsIgnoreCase(forcePwdChange.trim()));
		}
		lu.writeAdminEvent(request, admin, isCreate ? "CreateAccount" : "UpdateAccount",
				"account=" + name + ", role=" + (role == null ? "user" : role) + ", status=" + (status == null ? "active" : status));
		r.put("ok", true);
		r.put("msg", isCreate ? "账户已创建" : "账户已更新");
		r.put("accounts", cr.listAccounts());
		return json(r);
	}
	@RequestMapping(value = { "/setAccountStatus.ajax" }, method = RequestMethod.POST, produces = { "application/json;charset=UTF-8" })
	@ResponseBody
	public String setAccountStatus(final HttpServletRequest request,
			@RequestParam("account") String account,
			@RequestParam("status") String status) {
		final String admin = currentAdmin(request);
		if (admin == null) {
			return forbidden();
		}
		ConfigureReader cr = ConfigureReader.instance();
		Map<String, Object> r = new LinkedHashMap<>();
		final String newStatus = status == null ? "" : status.trim().toLowerCase(Locale.ROOT);
		if (!"active".equals(newStatus) && !"pending".equals(newStatus) && !"disabled".equals(newStatus)) {
			r.put("ok", false);
			r.put("code", "invalidstatus");
			r.put("msg", "账户状态只能是 active / pending / disabled");
			return json(r);
		}
		Map<String, Object> info = cr.getAccountInfo(account);
		if (info == null) {
			r.put("ok", false);
			r.put("msg", "账户不存在");
			return json(r);
		}
		String key = String.valueOf(info.get("account"));
		if ("admin".equalsIgnoreCase(key)) {
			r.put("ok", false);
			r.put("msg", "内置管理员账户不允许停用或降级");
			return json(r);
		}
		if (key.equalsIgnoreCase(admin) && !"active".equals(newStatus)) {
			r.put("ok", false);
			r.put("msg", "不能停用当前登录账户");
			return json(r);
		}
		final String oldStatus = String.valueOf(info.get("status"));
		String err = cr.saveAccountByAdmin(key, null, String.valueOf(info.get("role")), newStatus,
				String.valueOf(info.get("auth")), String.valueOf(info.get("group")),
				String.valueOf(info.get("nickname")), String.valueOf(info.get("email")));
		if (err != null) {
			r.put("ok", false);
			r.put("msg", errorText(err));
			return json(r);
		}
		lu.writeAdminEvent(request, admin, "SetAccountStatus", "account=" + key + ", status=" + newStatus);
		if ("pending".equalsIgnoreCase(oldStatus) && "active".equals(newStatus)) {
			NotifyUtil.send(key, "账户审核通过", "您的账户已通过管理员审核，可以正常登录使用。");
			final Map<String, Object> approved = cr.getAccountInfo(key);
			final String mailTo = approved == null || approved.get("email") == null ? "" : String.valueOf(approved.get("email"));
			if (!mailTo.isEmpty() && MailUtil.isConfigured()) {
				new Thread(() -> {
					try {
						MailUtil.send(MailUtil.currentConfig(), mailTo, "【" + cr.getSiteTitle() + "】账户审核通过",
								"您好，您的账户 [" + key + "] 已通过审核，现在可以正常登录 " + (cr.getSiteUrl().isEmpty() ? "" : cr.getSiteUrl()) + " 。");
					} catch (Exception ignored) {
					}
				}, "kiftd-approve-mail").start();
			}
		}
		r.put("ok", true);
		r.put("msg", "账户状态已更新");
		r.put("accounts", cr.listAccounts());
		return json(r);
	}

	@RequestMapping(value = { "/deleteAccount.ajax" }, method = RequestMethod.POST, produces = { "application/json;charset=UTF-8" })
	@ResponseBody
	public String deleteAccount(final HttpServletRequest request, @RequestParam("account") String account) {
		final String admin = currentAdmin(request);
		if (admin == null) {
			return forbidden();
		}
		ConfigureReader cr = ConfigureReader.instance();
		Map<String, Object> r = new LinkedHashMap<>();
		final String key = cr.findAccountKey(account);
		if (key == null) {
			r.put("ok", false);
			r.put("msg", "账户不存在");
			return json(r);
		}
		if (key.equalsIgnoreCase(admin)) {
			r.put("ok", false);
			r.put("msg", "不能删除当前登录账户");
			return json(r);
		}
		if ("admin".equalsIgnoreCase(key)) {
			r.put("ok", false);
			r.put("msg", "内置管理员账户不允许删除");
			return json(r);
		}
		boolean done = cr.deleteAccountByAdmin(key);
		r.put("ok", done);
		r.put("msg", done ? "账户已删除" : "删除失败");
		if (done) {
			lu.writeAdminEvent(request, admin, "DeleteAccount", "account=" + key);
			r.put("accounts", cr.listAccounts());
		}
		return json(r);
	}

	private String errorText(String code) {
		if ("invalidaccount".equals(code)) return "账户名需为3-24位字母、数字、下划线、点或短横线，且以字母或数字开头";
		if ("illegalaccount".equals(code)) return "该账户名不可用";
		if ("invalidpwd".equals(code)) return "密码不符合安全策略（长度不足、全为同一字符或与账户名相同）";
		if ("savefailed".equals(code)) return "写入配置文件失败";
		return "操作失败: " + code;
	}

	// ===== 安全中心：两步验证 / 在线会话 / 登录历史 / 邮件配置 / 去重与备份 =====

	private Map<String, Object> sessionListWithCurrent(HttpServletRequest request) {
		Map<String, Object> out = new LinkedHashMap<>();
		javax.servlet.http.HttpSession ses = request.getSession(false);
		String cur = ses == null ? "" : ses.getId();
		List<Map<String, Object>> list = SessionRegistry.list();
		for (Map<String, Object> m : list) {
			m.put("current", cur.equals(m.get("sessionId")));
		}
		out.put("currentSessionId", cur);
		out.put("sessions", list);
		return out;
	}

	private List<Map<String, Object>> loginHistory(final String account, final boolean all) {
		final List<Map<String, Object>> out = new ArrayList<>();
		ExtraDb.exec(c -> {
			String sql = all
					? "SELECT account, ip, ua, created_at FROM LOGIN_HISTORY ORDER BY created_at DESC LIMIT 60"
					: "SELECT account, ip, ua, created_at FROM LOGIN_HISTORY WHERE account = ? ORDER BY created_at DESC LIMIT 60";
			try (java.sql.PreparedStatement ps = c.prepareStatement(sql)) {
				if (!all) {
					ps.setString(1, account);
				}
				try (java.sql.ResultSet rs = ps.executeQuery()) {
					while (rs.next()) {
						Map<String, Object> m = new LinkedHashMap<>();
						m.put("account", rs.getString(1));
						m.put("ip", rs.getString(2));
						m.put("ua", rs.getString(3));
						m.put("at", rs.getLong(4));
						out.add(m);
					}
				}
			}
			return null;
		}, null);
		return out;
	}

	@RequestMapping(value = { "/getSecurity.ajax" }, method = RequestMethod.POST, produces = "application/json;charset=UTF-8")
	@ResponseBody
	public String getSecurity(final HttpServletRequest request) {
		final String admin = currentAdmin(request);
		if (admin == null) {
			return forbidden();
		}
		ConfigureReader cr = ConfigureReader.instance();
		Map<String, Object> r = new LinkedHashMap<>();
		r.put("ok", true);
		r.put("admin", admin);
		r.put("totpEnabled", cr.isTotpEnabled(admin));
		r.put("mail", cr.getMailSettings());
		r.put("dedup", DedupUtil.stats());
		r.putAll(sessionListWithCurrent(request));
		r.put("loginHistory", loginHistory(null, true));
		return json(r);
	}

	@RequestMapping(value = { "/totpSetup.ajax" }, method = RequestMethod.POST, produces = "application/json;charset=UTF-8")
	@ResponseBody
	public String totpSetup(final HttpServletRequest request) {
		final String admin = currentAdmin(request);
		if (admin == null) {
			return forbidden();
		}
		String secret = TotpUtil.generateSecret();
		Map<String, Object> r = new LinkedHashMap<>();
		r.put("ok", true);
		r.put("secret", secret);
		r.put("uri", TotpUtil.otpauthUri("KIFT:" + ConfigureReader.instance().getSiteTitle(), admin, secret));
		return json(r);
	}

	@RequestMapping(value = { "/totpEnable.ajax" }, method = RequestMethod.POST, produces = "application/json;charset=UTF-8")
	@ResponseBody
	public String totpEnable(final HttpServletRequest request, @RequestParam("secret") String secret,
			@RequestParam("code") String code) {
		final String admin = currentAdmin(request);
		if (admin == null) {
			return forbidden();
		}
		ConfigureReader cr = ConfigureReader.instance();
		Map<String, Object> r = new LinkedHashMap<>();
		if (!TotpUtil.verify(secret, code)) {
			r.put("ok", false);
			r.put("msg", "验证码不正确，请确认手机时间准确后重试");
			return json(r);
		}
		if (!cr.setTotp(admin, secret, true)) {
			r.put("ok", false);
			r.put("msg", "启用两步验证失败");
			return json(r);
		}
		lu.writeAdminEvent(request, admin, "EnableTotp", "two-factor authentication enabled");
		r.put("ok", true);
		r.put("msg", "两步验证已启用，下次登录需输入动态验证码");
		return json(r);
	}

	@RequestMapping(value = { "/totpDisable.ajax" }, method = RequestMethod.POST, produces = "application/json;charset=UTF-8")
	@ResponseBody
	public String totpDisable(final HttpServletRequest request, @RequestParam("code") String code) {
		final String admin = currentAdmin(request);
		if (admin == null) {
			return forbidden();
		}
		ConfigureReader cr = ConfigureReader.instance();
		Map<String, Object> r = new LinkedHashMap<>();
		if (cr.isTotpEnabled(admin) && !TotpUtil.verify(cr.getTotpSecret(admin), code)) {
			r.put("ok", false);
			r.put("msg", "动态验证码不正确");
			return json(r);
		}
		cr.setTotp(admin, null, false);
		lu.writeAdminEvent(request, admin, "DisableTotp", "two-factor authentication disabled");
		r.put("ok", true);
		r.put("msg", "两步验证已关闭");
		return json(r);
	}

	@RequestMapping(value = { "/saveMailSettings.ajax" }, method = RequestMethod.POST, produces = "application/json;charset=UTF-8")
	@ResponseBody
	public String saveMailSettings(final HttpServletRequest request,
			@RequestParam(value = "host", required = false) String host,
			@RequestParam(value = "port", required = false) String port,
			@RequestParam(value = "secure", required = false) String secure,
			@RequestParam(value = "user", required = false) String user,
			@RequestParam(value = "password", required = false) String password,
			@RequestParam(value = "from", required = false) String from,
			@RequestParam(value = "siteUrl", required = false) String siteUrl) {
		final String admin = currentAdmin(request);
		if (admin == null) {
			return forbidden();
		}
		ConfigureReader cr = ConfigureReader.instance();
		Map<String, String> values = new LinkedHashMap<>();
		if (host != null) values.put("host", host);
		if (port != null) values.put("port", port);
		if (secure != null) values.put("secure", secure);
		if (user != null) values.put("user", user);
		if (password != null) values.put("password", password);
		if (from != null) values.put("from", from);
		if (siteUrl != null) values.put("siteUrl", siteUrl);
		String err = cr.updateMailSettings(values);
		Map<String, Object> r = new LinkedHashMap<>();
		if (err != null) {
			r.put("ok", false);
			r.put("code", err);
			r.put("msg", mailErrorText(err));
			return json(r);
		}
		lu.writeAdminEvent(request, admin, "SaveMailSettings", "host=" + cr.getSmtpHost() + ", port=" + cr.getSmtpPort());
		r.put("ok", true);
		r.put("msg", "邮件服务配置已保存");
		r.put("mail", cr.getMailSettings());
		return json(r);
	}

	private String mailErrorText(String code) {
		if ("invalidmailhost".equals(code)) return "SMTP 服务器地址格式无效";
		if ("invalidmailport".equals(code)) return "SMTP 端口必须为 1-65535 的整数";
		if ("invalidmailsecure".equals(code)) return "加密方式无效（none / ssl / starttls）";
		if ("invalidmailuser".equals(code)) return "SMTP 用户名过长";
		if ("invalidmailfrom".equals(code)) return "发件人地址过长";
		if ("invalidmailurl".equals(code)) return "站点访问地址必须以 http:// 或 https:// 开头";
		if ("savefailed".equals(code)) return "写入配置文件失败";
		return "邮件设置保存失败：" + code;
	}

	@RequestMapping(value = { "/sendTestMail.ajax" }, method = RequestMethod.POST, produces = "application/json;charset=UTF-8")
	@ResponseBody
	public String sendTestMail(final HttpServletRequest request, @RequestParam("to") String to) {
		final String admin = currentAdmin(request);
		if (admin == null) {
			return forbidden();
		}
		ConfigureReader cr = ConfigureReader.instance();
		Map<String, Object> r = new LinkedHashMap<>();
		if (!MailUtil.isConfigured()) {
			r.put("ok", false);
			r.put("msg", "请先配置并保存 SMTP 服务器地址");
			return json(r);
		}
		try {
			MailUtil.send(MailUtil.currentConfig(), to.trim(), "【" + cr.getSiteTitle() + "】SMTP 测试邮件",
					"这是一封来自 " + cr.getSiteTitle() + " 的测试邮件，说明邮件服务配置可用。\r\n发送时间："
							+ new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new java.util.Date()));
			lu.writeAdminEvent(request, admin, "SendTestMail", "to=" + to);
			r.put("ok", true);
			r.put("msg", "测试邮件已发送至 " + to);
		} catch (Exception e) {
			r.put("ok", false);
			r.put("msg", "发送失败：" + e.getMessage());
		}
		return json(r);
	}

	@RequestMapping(value = { "/kickSession.ajax" }, method = RequestMethod.POST, produces = "application/json;charset=UTF-8")
	@ResponseBody
	public String kickSession(final HttpServletRequest request, @RequestParam("sessionId") String sessionId) {
		final String admin = currentAdmin(request);
		if (admin == null) {
			return forbidden();
		}
		Map<String, Object> r = new LinkedHashMap<>();
		javax.servlet.http.HttpSession cur = request.getSession(false);
		if (cur != null && sessionId.equals(cur.getId())) {
			r.put("ok", false);
			r.put("msg", "不能强制下线当前正在使用的会话");
			return json(r);
		}
		boolean done = SessionRegistry.kick(sessionId);
		if (done) {
			lu.writeAdminEvent(request, admin, "KickSession", "session=" + sessionId);
		}
		r.put("ok", done);
		r.put("msg", done ? "该会话已强制下线" : "会话不存在或已失效");
		if (done) {
			r.putAll(sessionListWithCurrent(request));
		}
		return json(r);
	}

	@RequestMapping(value = { "/kickAllSessions.ajax" }, method = RequestMethod.POST, produces = "application/json;charset=UTF-8")
	@ResponseBody
	public String kickAllSessions(final HttpServletRequest request) {
		final String admin = currentAdmin(request);
		if (admin == null) {
			return forbidden();
		}
		javax.servlet.http.HttpSession cur = request.getSession(false);
		int n = SessionRegistry.kickAllExcept(cur == null ? "" : cur.getId());
		lu.writeAdminEvent(request, admin, "KickAllSessions", "count=" + n);
		Map<String, Object> r = new LinkedHashMap<>();
		r.put("ok", true);
		r.put("count", n);
		r.put("msg", "已强制下线 " + n + " 个其他会话");
		r.putAll(sessionListWithCurrent(request));
		return json(r);
	}

	@RequestMapping(value = { "/broadcastNotify.ajax" }, method = RequestMethod.POST, produces = "application/json;charset=UTF-8")
	@ResponseBody
	public String broadcastNotify(final HttpServletRequest request, @RequestParam("title") String title,
			@RequestParam("content") String content) {
		final String admin = currentAdmin(request);
		if (admin == null) {
			return forbidden();
		}
		Map<String, Object> r = new LinkedHashMap<>();
		String t = title == null ? "" : title.trim();
		if (t.isEmpty() || t.length() > 100) {
			r.put("ok", false);
			r.put("msg", "通知标题不能为空且不超过 100 字");
			return json(r);
		}
		String c = content == null ? "" : content.trim();
		if (c.length() > 2000) {
			c = c.substring(0, 2000);
		}
		NotifyUtil.broadcast(t, c);
		lu.writeAdminEvent(request, admin, "BroadcastNotify", "title=" + t);
		r.put("ok", true);
		r.put("msg", "通知已推送给全部账户");
		return json(r);
	}

	private static boolean isValidKeyStore(final byte[] data, final String type) {
		if (data == null || data.length == 0) {
			return false;
		}
		try {
			final java.security.KeyStore ks = java.security.KeyStore.getInstance(type);
			ks.load(new java.io.ByteArrayInputStream(data), null);
			final java.util.Enumeration<String> aliases = ks.aliases();
			while (aliases.hasMoreElements()) {
				if (ks.isKeyEntry(aliases.nextElement())) {
					return true;
				}
			}
		} catch (Exception ignored) {
		}
		return false;
	}

	@RequestMapping(value = { "/uploadHttpsCert.ajax" }, method = RequestMethod.POST, produces = "application/json;charset=UTF-8")
	@ResponseBody
	public String uploadHttpsCert(final HttpServletRequest request, @RequestParam("file") MultipartFile file) {
		final String admin = currentAdmin(request);
		if (admin == null) {
			return forbidden();
		}
		Map<String, Object> r = new LinkedHashMap<>();
		try {
			if (file == null || file.isEmpty()) {
				r.put("ok", false);
				r.put("msg", "请选择证书文件");
				return json(r);
			}
			if (file.getSize() > 5L * 1024 * 1024) {
				r.put("ok", false);
				r.put("msg", "证书文件不能超过 5MB");
				return json(r);
			}
			String name = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase();
			File dir = new File(ConfigureReader.instance().getPath());
			final byte[] certBytes = file.getBytes();
			if (name.endsWith(".p12")) {
				if (!isValidKeyStore(certBytes, "PKCS12")) {
					r.put("ok", false);
					r.put("code", "invalidcert");
					r.put("msg", "文件不是有效的 PKCS12(.p12) 证书库或未包含私钥");
					return json(r);
				}
				File target = new File(dir, "https.p12");
				Files.write(target.toPath(), certBytes);
				new File(dir, "https.jks").delete();
				r.put("msg", "PKCS12 证书已保存为 https.p12；请设置证书密码并开启 HTTPS 后重启服务");
			} else if (name.endsWith(".jks")) {
				if (!isValidKeyStore(certBytes, "JKS")) {
					r.put("ok", false);
					r.put("code", "invalidcert");
					r.put("msg", "文件不是有效的 JKS(.jks) 证书库或未包含私钥");
					return json(r);
				}
				File target = new File(dir, "https.jks");
				Files.write(target.toPath(), certBytes);
				new File(dir, "https.p12").delete();
				r.put("msg", "JKS 证书已保存为 https.jks；请设置证书密码并开启 HTTPS 后重启服务");
			} else {
				r.put("ok", false);
				r.put("msg", "仅支持 .p12 或 .jks 证书文件");
				return json(r);
			}
			lu.writeAdminEvent(request, admin, "UploadHttpsCert", name);
			r.put("ok", true);
			return json(r);
		} catch (Exception e) {
			r.put("ok", false);
			r.put("msg", "证书上传失败：" + e.getMessage());
			return json(r);
		}
	}

	@RequestMapping(value = { "/generateHttpsCert.ajax" }, method = RequestMethod.POST, produces = "application/json;charset=UTF-8")
	@ResponseBody
	public String generateHttpsCert(final HttpServletRequest request,
			@RequestParam("password") String password,
			@RequestParam(value = "host", required = false) String host) {
		final String admin = currentAdmin(request);
		if (admin == null) {
			return forbidden();
		}
		Map<String, Object> r = new LinkedHashMap<>();
		if (password == null || password.length() < 6) {
			r.put("ok", false);
			r.put("msg", "证书密码至少 6 位");
			return json(r);
		}
		String h = host == null ? "" : host.trim();
		if (h.isEmpty()) {
			h = "localhost";
		}
		if (h.length() > 100 || !h.matches("^[A-Za-z0-9._-]+$")) {
			r.put("ok", false);
			r.put("msg", "主机名/域名格式无效");
			return json(r);
		}
		try {
			File dir = new File(ConfigureReader.instance().getPath());
			File keytool = new File(System.getProperty("java.home"), "bin/keytool");
			if (!keytool.isFile()) {
				keytool = new File(System.getProperty("java.home"), "bin/keytool.exe");
			}
			String san = "dns:localhost,ip:127.0.0.1,"
					+ (h.matches("^\\d{1,3}(\\.\\d{1,3}){3}$") ? "ip:" + h : "dns:" + h);
			List<String> cmd = new ArrayList<>();
			cmd.add(keytool.getAbsolutePath());
			cmd.add("-genkeypair");
			cmd.add("-alias"); cmd.add("kiftd");
			cmd.add("-keyalg"); cmd.add("RSA");
			cmd.add("-keysize"); cmd.add("2048");
			cmd.add("-storetype"); cmd.add("PKCS12");
			cmd.add("-keystore"); cmd.add("https.p12.new");
			cmd.add("-storepass"); cmd.add(password);
			cmd.add("-dname"); cmd.add("CN=" + h);
			cmd.add("-validity"); cmd.add("3650");
			cmd.add("-ext"); cmd.add("SAN=" + san);
			File newP12 = new File(dir, "https.p12.new");
			if (newP12.exists()) {
				newP12.delete();
			}
			ProcessBuilder pb = new ProcessBuilder(cmd);
			pb.directory(dir);
			pb.redirectErrorStream(true);
			Process p = pb.start();
			java.io.ByteArrayOutputStream kbout = new java.io.ByteArrayOutputStream();
			try (InputStream in = p.getInputStream()) {
				byte[] buf = new byte[2048];
				int n;
				while ((n = in.read(buf)) > 0) {
					if (kbout.size() < 8000) kbout.write(buf, 0, n);
				}
			}
			String outStr;
			try {
				outStr = new String(kbout.toByteArray(), java.nio.charset.Charset.defaultCharset());
			} catch (Exception e0) {
				outStr = new String(kbout.toByteArray(), "UTF-8");
			}
			if (!p.waitFor(40, java.util.concurrent.TimeUnit.SECONDS)) {
				p.destroyForcibly();
				newP12.delete();
				r.put("ok", false);
				r.put("msg", "生成证书超时");
				return json(r);
			}
			if (p.exitValue() != 0 || !newP12.isFile()) {
				newP12.delete();
				r.put("ok", false);
				r.put("msg", "证书生成失败：" + outStr.trim());
				return json(r);
			}
			// 使用临时文件名生成后再替换，避免覆盖已有同名别名证书时报错
			File finalP12 = new File(dir, "https.p12");
			try {
				Files.move(newP12.toPath(), finalP12.toPath(), StandardCopyOption.REPLACE_EXISTING);
			} catch (Exception mvErr) {
				if (!newP12.renameTo(finalP12)) {
					newP12.delete();
					r.put("ok", false);
					r.put("msg", "证书已生成但无法写入 https.p12（可能被进程占用）：" + mvErr.getMessage());
					return json(r);
				}
			}
			newP12.delete();
			new File(dir, "https.jks").delete();
			Map<String, String> vals = new LinkedHashMap<>();
			vals.put("https.enable", "true");
			vals.put("https.keypass", password);
			String err = ConfigureReader.instance().updateServerSettings(vals, null);
			if (err != null) {
				r.put("ok", false);
				r.put("msg", "证书已生成但写入 HTTPS 配置失败：" + serverErrorText(err));
				return json(r);
			}
			lu.writeAdminEvent(request, admin, "GenerateHttpsCert", "host=" + h);
			r.put("ok", true);
			r.put("msg", "自签证书 https.p12 已生成并写入证书密码，HTTPS 已设为开启；重启服务后生效");
			r.put("server", serverPayload(ConfigureReader.instance(), false));
			return json(r);
		} catch (Exception e) {
			r.put("ok", false);
			r.put("msg", "证书生成失败：" + e.getMessage());
			return json(r);
		}
	}

	@RequestMapping(value = { "/rebuildDedup.ajax" }, method = RequestMethod.POST, produces = "application/json;charset=UTF-8")
	@ResponseBody
	public String rebuildDedup(final HttpServletRequest request) {
		final String admin = currentAdmin(request);
		if (admin == null) {
			return forbidden();
		}
		int count = DedupUtil.indexExistingBlocks();
		lu.writeAdminEvent(request, admin, "RebuildDedupIndex", "blocksProcessed=" + count);
		Map<String, Object> r = new LinkedHashMap<>();
		r.put("ok", true);
		r.put("count", count);
		r.put("dedup", DedupUtil.stats());
		r.put("msg", "去重索引已处理 " + count + " 个文件块");
		return json(r);
	}

	@RequestMapping(value = { "/exportBackup.ajax" }, method = RequestMethod.POST)
	public void exportBackup(final HttpServletRequest request, final HttpServletResponse response) {
		final String admin = currentAdmin(request);
		if (admin == null) {
			return;
		}
		try {
			String ts = new java.text.SimpleDateFormat("yyyyMMdd-HHmmss").format(new java.util.Date());
			response.setContentType("application/zip");
			response.setHeader("Content-Disposition", "attachment; filename*=UTF-8''kiftd-config-backup-" + ts + ".zip");
			File conf = new File(ConfigureReader.instance().getPath(), "conf");
			try (ZipOutputStream zos = new ZipOutputStream(response.getOutputStream())) {
				for (String fn : new String[] { "server.properties", "account.properties" }) {
					File f = new File(conf, fn);
					if (f.isFile()) {
						zos.putNextEntry(new ZipEntry(fn));
						try (FileInputStream in = new FileInputStream(f)) {
							byte[] buf = new byte[8192];
							int n;
							while ((n = in.read(buf)) > 0) {
								zos.write(buf, 0, n);
							}
						}
						zos.closeEntry();
					}
				}
			}
			lu.writeAdminEvent(request, admin, "ExportBackup", "config backup exported");
		} catch (Exception e) {
			try {
				response.setStatus(500);
			} catch (Exception ignored) {
			}
		}
	}

	@RequestMapping(value = { "/importBackup.ajax" }, method = RequestMethod.POST, produces = "application/json;charset=UTF-8")
	@ResponseBody
	public String importBackup(final HttpServletRequest request, @RequestParam("file") MultipartFile file) {
		final String admin = currentAdmin(request);
		if (admin == null) {
			return forbidden();
		}
		Map<String, Object> r = new LinkedHashMap<>();
		try {
			if (file == null || file.isEmpty() || file.getSize() > 2L * 1024 * 1024) {
				r.put("ok", false);
				r.put("msg", "请选择不超过 2MB 的配置备份 zip 文件");
				return json(r);
			}
			byte[] serverBytes = null;
			byte[] accountBytes = null;
			try (ZipInputStream zis = new ZipInputStream(file.getInputStream())) {
				ZipEntry ze;
				while ((ze = zis.getNextEntry()) != null) {
					String name = ze.getName().replace('\\', '/');
					if (name.contains("..") || ze.isDirectory()) {
						continue;
					}
					byte[] data = readLimited(zis, 1024 * 1024);
					if (name.endsWith("server.properties")) {
						serverBytes = data;
					} else if (name.endsWith("account.properties")) {
						accountBytes = data;
					}
				}
			}
			if (serverBytes == null && accountBytes == null) {
				r.put("ok", false);
				r.put("msg", "备份包中未找到 server.properties 或 account.properties");
				return json(r);
			}
			if (serverBytes != null && !new String(serverBytes, "UTF-8").contains("port=")) {
				r.put("ok", false);
				r.put("msg", "server.properties 内容不合法");
				return json(r);
			}
			if (accountBytes != null && !new String(accountBytes, "UTF-8").contains(".pwd=")) {
				r.put("ok", false);
				r.put("msg", "account.properties 内容不合法（缺少账户密码项）");
				return json(r);
			}
			File conf = new File(ConfigureReader.instance().getPath(), "conf");
			String ts = new java.text.SimpleDateFormat("yyyyMMdd-HHmmss").format(new java.util.Date());
			File bak = new File(conf, "backup-" + ts);
			bak.mkdirs();
			for (String fn : new String[] { "server.properties", "account.properties" }) {
				File cur = new File(conf, fn);
				if (cur.isFile()) {
					Files.copy(cur.toPath(), new File(bak, fn).toPath(), StandardCopyOption.REPLACE_EXISTING);
				}
			}
			if (serverBytes != null) {
				Files.write(new File(conf, "server.properties").toPath(), serverBytes);
			}
			if (accountBytes != null) {
				Files.write(new File(conf, "account.properties").toPath(), accountBytes);
			}
			lu.writeAdminEvent(request, admin, "ImportBackup", "restored; previous saved in " + bak.getName());
			boolean reloaded = ConfigureReader.instance().reloadConfigFromDisk();
			r.put("ok", true);
			r.put("reloaded", reloaded);
			r.put("restartRequired", ConfigureReader.instance().getRestartRequiredKeys());
			r.put("msg", "配置已从备份恢复（旧配置已存至 conf/" + bak.getName() + "），请重启服务使全部设置生效");
			r.put("server", serverPayload(ConfigureReader.instance(), false));
			return json(r);
		} catch (Exception e) {
			r.put("ok", false);
			r.put("msg", "备份恢复失败：" + e.getMessage());
			return json(r);
		}
	}

	private byte[] readLimited(final InputStream in, final int max) throws Exception {
		java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
		byte[] buf = new byte[8192];
		int n;
		while ((n = in.read(buf)) > 0) {
			bos.write(buf, 0, n);
			if (bos.size() > max) {
				throw new Exception("文件内容过大");
			}
		}
		return bos.toByteArray();
	}

	@RequestMapping(value = { "/exportLogs.ajax" }, method = RequestMethod.POST)
	public void exportLogs(final HttpServletRequest request, final HttpServletResponse response) {
		final String admin = currentAdmin(request);
		if (admin == null) {
			return;
		}
		try {
			String ts = new java.text.SimpleDateFormat("yyyyMMdd-HHmmss").format(new java.util.Date());
			response.setContentType("text/plain;charset=UTF-8");
			response.setHeader("Content-Disposition", "attachment; filename=\"kiftd-audit-" + ts + ".log\"");
			response.getWriter().write(lu.readRecentLogs(5000));
			response.getWriter().flush();
		} catch (Exception ignored) {
		}
	}
}
