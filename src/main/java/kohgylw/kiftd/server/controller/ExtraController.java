package kohgylw.kiftd.server.controller;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import javax.annotation.Resource;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import com.google.gson.Gson;

import kohgylw.kiftd.server.enumeration.AccountAuth;
import kohgylw.kiftd.server.mapper.FolderMapper;
import kohgylw.kiftd.server.mapper.NodeMapper;
import kohgylw.kiftd.server.model.Folder;
import kohgylw.kiftd.server.model.Node;
import kohgylw.kiftd.server.service.impl.ExtrasService;
import kohgylw.kiftd.server.service.impl.RecycleBinService;
import kohgylw.kiftd.server.util.ConfigureReader;
import kohgylw.kiftd.server.util.FolderUtil;
import kohgylw.kiftd.server.util.LogUtil;
import kohgylw.kiftd.server.util.MailUtil;
import kohgylw.kiftd.server.util.FileBlockUtil;
import kohgylw.kiftd.server.util.QuotaUtil;
import kohgylw.kiftd.server.util.NotifyUtil;
import kohgylw.kiftd.server.util.ExtraDb;
import kohgylw.kiftd.server.util.NotifyUtil;
import kohgylw.kiftd.server.util.RSAKeyUtil;
import kohgylw.kiftd.server.util.RSADecryptUtil;
import kohgylw.kiftd.server.util.QuotaUtil;

/**
 * 用户端扩展功能接口：收藏/最近访问/存储用量/回收站/分享管理，以及公开的邮箱找回密码流程。
 */
@Controller
@RequestMapping({ "/homeController" })
public class ExtraController {

	@Resource
	private Gson gson;
	@Resource
	private ExtrasService extras;
	@Resource
	private RecycleBinService recycle;
	@Resource
	private NodeMapper nm;
	@Resource
	private FolderMapper fm;
	@Resource
	private FolderUtil fu;
	@Resource
	private LogUtil lu;
	@Resource
	private FileBlockUtil fbu;
	@Resource
	private RSAKeyUtil ku;

	private String json(Map<String, Object> m) {
		return gson.toJson(m);
	}

	private String accountOf(HttpServletRequest request) {
		HttpSession s = request.getSession(false);
		if (s == null) {
			return null;
		}
		Object a = s.getAttribute("ACCOUNT");
		if (a == null) {
			return null;
		}
		String acc = String.valueOf(a);
		ConfigureReader cr = ConfigureReader.instance();
		if (!cr.foundAccount(acc) || !cr.isAccountActive(acc)) {
			return null;
		}
		return cr.findAccountKey(acc);
	}

	private Map<String, Object> err(String code, String msg) {
		Map<String, Object> m = new LinkedHashMap<>();
		m.put("ok", false);
		m.put("code", code);
		m.put("msg", msg);
		return m;
	}

	// ===== 收藏 / 最近访问 / 存储用量 =====
	@RequestMapping(value = { "/extras/fav.ajax" }, produces = "application/json;charset=UTF-8")
	@ResponseBody
	public String toggleFav(HttpServletRequest request, @RequestParam("id") String id,
			@RequestParam(value = "type", defaultValue = "file") String type,
			@RequestParam(value = "name", required = false) String name) {
		String acc = accountOf(request);
		if (acc == null) {
			return json(err("mustlogin", "请先登录"));
		}
		return json(extras.toggleFavorite(acc, id, type, name));
	}

	@RequestMapping(value = { "/extras/favorites.ajax" }, produces = "application/json;charset=UTF-8")
	@ResponseBody
	public String listFav(HttpServletRequest request) {
		String acc = accountOf(request);
		if (acc == null) {
			return json(err("mustlogin", "请先登录"));
		}
		Map<String, Object> r = new LinkedHashMap<>();
		r.put("ok", true);
		r.put("items", extras.listFavorites(acc));
		return json(r);
	}

	@RequestMapping(value = { "/extras/touch.ajax" }, produces = "application/json;charset=UTF-8")
	@ResponseBody
	public String touchRecent(HttpServletRequest request, @RequestParam("id") String id,
			@RequestParam(value = "type", defaultValue = "folder") String type,
			@RequestParam(value = "name", required = false) String name) {
		String acc = accountOf(request);
		Map<String, Object> r = new LinkedHashMap<>();
		if (acc != null) {
			extras.touchRecent(acc, id, type, name);
		}
		r.put("ok", true);
		return json(r);
	}

	@RequestMapping(value = { "/extras/recent.ajax" }, produces = "application/json;charset=UTF-8")
	@ResponseBody
	public String listRecent(HttpServletRequest request) {
		String acc = accountOf(request);
		if (acc == null) {
			return json(err("mustlogin", "请先登录"));
		}
		Map<String, Object> r = new LinkedHashMap<>();
		r.put("ok", true);
		r.put("items", extras.listRecent(acc));
		return json(r);
	}

	@RequestMapping(value = { "/extras/storage.ajax" }, produces = "application/json;charset=UTF-8")
	@ResponseBody
	public String storage(HttpServletRequest request) {
		String acc = accountOf(request);
		Map<String, Object> r = new LinkedHashMap<>();
		r.put("ok", true);
		r.put("account", acc == null ? "" : acc);
		r.put("storage", acc == null ? QuotaUtil.storageInfo(null) : QuotaUtil.storageInfo(acc));
		return json(r);
	}

	// ===== 回收站 =====
	@RequestMapping(value = { "/extras/recycleList.ajax" }, produces = "application/json;charset=UTF-8")
	@ResponseBody
	public String recycleList(HttpServletRequest request) {
		String acc = accountOf(request);
		if (acc == null) {
			return json(err("mustlogin", "请先登录"));
		}
		boolean adminAll = ConfigureReader.instance().isSuperAdmin(acc);
		Map<String, Object> r = new LinkedHashMap<>();
		r.put("ok", true);
		r.put("adminAll", adminAll);
		r.put("retentionDays", ConfigureReader.instance().getRecycleRetentionDays());
		r.put("items", recycle.list(acc, adminAll));
		return json(r);
	}

	@RequestMapping(value = { "/extras/recycleRestore.ajax" }, produces = "application/json;charset=UTF-8")
	@ResponseBody
	public String recycleRestore(HttpServletRequest request, @RequestParam("id") String id) {
		String acc = accountOf(request);
		if (acc == null) {
			return json(err("mustlogin", "请先登录"));
		}
		boolean adminAll = ConfigureReader.instance().isSuperAdmin(acc);
		Map<String, Object> r = recycle.restore(id, acc, adminAll);
		if (Boolean.TRUE.equals(r.get("ok"))) {
			lu.writeUserEvent(request, acc, "RecycleRestore", id + " -> " + r.get("name"));
		}
		return json(r);
	}

	@RequestMapping(value = { "/extras/recycleDelete.ajax" }, produces = "application/json;charset=UTF-8")
	@ResponseBody
	public String recycleDelete(HttpServletRequest request, @RequestParam("id") String id) {
		String acc = accountOf(request);
		if (acc == null) {
			return json(err("mustlogin", "请先登录"));
		}
		boolean adminAll = ConfigureReader.instance().isSuperAdmin(acc);
		Map<String, Object> r = recycle.deletePermanent(id, acc, adminAll);
		if (Boolean.TRUE.equals(r.get("ok"))) {
			lu.writeUserEvent(request, acc, "RecycleDeletePermanent", id);
		}
		return json(r);
	}

	@RequestMapping(value = { "/extras/recycleClear.ajax" }, produces = "application/json;charset=UTF-8")
	@ResponseBody
	public String recycleClear(HttpServletRequest request) {
		String acc = accountOf(request);
		if (acc == null) {
			return json(err("mustlogin", "请先登录"));
		}
		boolean adminAll = ConfigureReader.instance().isSuperAdmin(acc);
		Map<String, Object> r = recycle.clear(acc, adminAll);
		lu.writeUserEvent(request, acc, "RecycleClear", "count=" + r.get("count"));
		return json(r);
	}

	// ===== 分享管理 =====
	@RequestMapping(value = { "/extras/shareCreate.ajax" }, produces = "application/json;charset=UTF-8")
	@ResponseBody
	public String shareCreate(HttpServletRequest request, @RequestParam("kind") String kind,
			@RequestParam("targetId") String targetId,
			@RequestParam(value = "password", required = false) String password,
			@RequestParam(value = "expireHours", defaultValue = "24") String expireHours,
			@RequestParam(value = "maxDownloads", defaultValue = "0") String maxDownloads) {
		String acc = accountOf(request);
		if (acc == null) {
			return json(err("mustlogin", "请先登录"));
		}
		ConfigureReader cr = ConfigureReader.instance();
		try {
			if ("file".equals(kind)) {
				Node n = nm.queryById(targetId);
				if (n == null) {
					return json(err("notfound", "文件不存在"));
				}
				Folder parent = fm.queryById(n.getFileParentFolder());
				if (parent == null || !cr.accessFolder(parent, acc) || !cr.authorized(acc, AccountAuth.DOWNLOAD_FILES,
						fu.getAllFoldersId(parent.getFolderId()))) {
					return json(err("noauthorized", "没有该文件的分享权限"));
				}
			} else if ("folder".equals(kind)) {
				Folder f = fm.queryById(targetId);
				if (f == null) {
					return json(err("notfound", "文件夹不存在"));
				}
				if (!cr.accessFolder(f, acc)) {
					return json(err("noauthorized", "没有该文件夹的访问权限"));
				}
			} else {
				return json(err("invalid", "参数无效"));
			}
		} catch (Exception e) {
			return json(err("error", "校验分享对象失败"));
		}
		long hours;
		int maxDl;
		try {
			hours = Long.parseLong(expireHours.trim());
			if (hours < 0 || hours > 24 * 365) {
				hours = 24;
			}
		} catch (Exception e) {
			hours = 24;
		}
		try {
			maxDl = Integer.parseInt(maxDownloads.trim());
			if (maxDl < 0) {
				maxDl = 0;
			}
		} catch (Exception e) {
			maxDl = 0;
		}
		Map<String, Object> r = extras.createShare(acc, kind, targetId, password, hours, maxDl);
		if (Boolean.TRUE.equals(r.get("ok"))) {
			lu.writeUserEvent(request, acc, "ShareCreate", kind + ":" + r.get("name") + " token=" + r.get("token"));
		}
		return json(r);
	}

	@RequestMapping(value = { "/extras/shareList.ajax" }, produces = "application/json;charset=UTF-8")
	@ResponseBody
	public String shareList(HttpServletRequest request) {
		String acc = accountOf(request);
		if (acc == null) {
			return json(err("mustlogin", "请先登录"));
		}
		Map<String, Object> r = new LinkedHashMap<>();
		r.put("ok", true);
		r.put("items", extras.listShares(acc, false));
		return json(r);
	}

	@RequestMapping(value = { "/extras/shareDelete.ajax" }, produces = "application/json;charset=UTF-8")
	@ResponseBody
	public String shareDelete(HttpServletRequest request, @RequestParam("token") String token) {
		String acc = accountOf(request);
		if (acc == null) {
			return json(err("mustlogin", "请先登录"));
		}
		Map<String, Object> r = extras.deleteShare(token, acc, ConfigureReader.instance().isSuperAdmin(acc));
		if (Boolean.TRUE.equals(r.get("ok"))) {
			lu.writeUserEvent(request, acc, "ShareDelete", token);
		}
		return json(r);
	}

	// ===== 公开：邮箱验证码找回密码 =====
	private static class ResetEntry {
		String account;
		String code;
		long expiresAt;
		int tries;
	}

	private static final Map<String, ResetEntry> RESET_CODES = new ConcurrentHashMap<>();

	@RequestMapping(value = { "/forgotPassword.ajax" }, produces = "application/json;charset=UTF-8")
	@ResponseBody
	public String forgotPassword(HttpServletRequest request, HttpServletResponse response,
			@RequestParam("email") String email) {
		Map<String, Object> r = new LinkedHashMap<>();
		String mail = email == null ? "" : email.trim();
		if (mail.isEmpty() || mail.length() > 100 || !mail.matches("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,32}$")) {
			return json(err("invalidemail", "邮箱格式不正确"));
		}
		if (!MailUtil.isConfigured()) {
			return json(err("mailnotconfigured", "站点尚未配置邮件服务，请联系管理员"));
		}
		final ConfigureReader cr = ConfigureReader.instance();
		String matched = null;
		for (Map<String, Object> a : cr.listAccounts()) {
			String em = String.valueOf(a.get("email") == null ? "" : a.get("email"));
			if (em.equalsIgnoreCase(mail)) {
				matched = String.valueOf(a.get("account"));
				break;
			}
		}
		// 为防止邮箱枚举，无论是否匹配都返回统一提示；仅匹配时真正发送
		if (matched != null) {
			ResetEntry old = RESET_CODES.get(mail.toLowerCase());
			if (old == null || System.currentTimeMillis() - (old.expiresAt - 600000L) > 45000L) {
				ResetEntry en = new ResetEntry();
				en.account = matched;
				en.code = String.format("%06d", new java.security.SecureRandom().nextInt(1000000));
				en.expiresAt = System.currentTimeMillis() + 600000L;
				en.tries = 0;
				RESET_CODES.put(mail.toLowerCase(), en);
				try {
					MailUtil.MailConfig cfg = MailUtil.currentConfig();
					String site = cr.getSiteUrl();
					StringBuilder body = new StringBuilder();
					body.append("您好，\r\n\r\n您正在重置 ").append(cr.getSiteTitle()).append(" 账户 [").append(matched)
							.append("] 的登录密码。\r\n");
					body.append("本次验证码为：").append(en.code).append("（10 分钟内有效，仅可使用一次）。\r\n");
					if (site != null && !site.isEmpty()) {
						body.append("重置页面：").append(site).append("\r\n");
					}
					body.append("\r\n如非本人操作，请忽略本邮件，并建议尽快修改密码。\r\n");
					MailUtil.send(cfg, mail, "【" + cr.getSiteTitle() + "】找回密码验证码", body.toString());
				} catch (Exception e) {
					RESET_CODES.remove(mail.toLowerCase());
					return json(err("mailfailed", "验证码发送失败，请稍后重试或联系管理员"));
				}
			}
		}
		r.put("ok", true);
		r.put("msg", "若该邮箱已绑定账户，验证码已发送，请查收（10 分钟内有效）");
		return json(r);
	}

	@RequestMapping(value = { "/resetPassword.ajax" }, produces = "application/json;charset=UTF-8")
	@ResponseBody
	public String resetPassword(HttpServletRequest request, @RequestParam("email") String email,
			@RequestParam("code") String code, @RequestParam("newPassword") String newPassword) {
		String mail = email == null ? "" : email.trim().toLowerCase();
		ResetEntry en = RESET_CODES.get(mail);
		if (en == null) {
			return json(err("invalidcode", "验证码不存在或已过期，请重新获取"));
		}
		if (System.currentTimeMillis() > en.expiresAt) {
			RESET_CODES.remove(mail);
			return json(err("invalidcode", "验证码已过期，请重新获取"));
		}
		if (en.tries >= 5) {
			RESET_CODES.remove(mail);
			return json(err("invalidcode", "验证码尝试次数过多，请重新获取"));
		}
		if (code == null || !en.code.equals(code.trim())) {
			en.tries++;
			return json(err("invalidcode", "验证码不正确"));
		}
		ConfigureReader cr = ConfigureReader.instance();
		if (newPassword == null || !cr.isValidNewPassword(newPassword) || newPassword.equalsIgnoreCase(en.account)) {
			return json(err("invalidpwd", "新密码不符合安全策略（长度不足或包含非法字符）"));
		}
		try {
			if (!cr.changePassword(en.account, newPassword)) {
				return json(err("error", "密码重置失败"));
			}
			RESET_CODES.remove(mail);
			lu.writeUserEvent(request, en.account, "PasswordReset", "via email code");
			NotifyUtil.send(en.account, "密码已重置", "您的账户密码已通过邮箱验证码重置，如非本人操作请立即联系管理员。");
			Map<String, Object> r = new LinkedHashMap<>();
			r.put("ok", true);
			r.put("msg", "密码已重置，请使用新密码登录");
			return json(r);
		} catch (Exception e) {
			return json(err("error", "密码重置失败"));
		}
	}

	/**
	 * 首次登录/密码过期后的强制改密（凭当前密码换取新密码，无需已登录会话）。
	 * 请求参数 encrypted 为 RSA 加密后的 JSON：{accountId, accountPwd, newPwd, time}
	 */
	@RequestMapping(value = { "/forceChangePassword.ajax" }, produces = "application/json;charset=UTF-8")
	@ResponseBody
	public String forceChangePassword(HttpServletRequest request,
			@RequestParam(value = "encrypted", required = false) String encrypted) {
		Map<String, Object> r = new LinkedHashMap<>();
		try {
			if (encrypted == null || encrypted.isEmpty()) {
				r.put("ok", false);
				r.put("msg", "参数无效");
				return gson.toJson(r);
			}
			String str = RSADecryptUtil.dncryption(encrypted, ku.getPrivateKey());
			Map<String, Object> p = gson.fromJson(str, new com.google.gson.reflect.TypeToken<Map<String, Object>>() {
			}.getType());
			long t = Long.parseLong(String.valueOf(p.get("time")));
			if (System.currentTimeMillis() - t > 60000L) {
				r.put("ok", false);
				r.put("msg", "请求已过期，请重试");
				return gson.toJson(r);
			}
			String acc = String.valueOf(p.get("accountId"));
			String oldPwd = String.valueOf(p.get("accountPwd"));
			String newPwd = String.valueOf(p.get("newPwd"));
			ConfigureReader cr = ConfigureReader.instance();
			if (!cr.checkAccountPwd(acc, oldPwd)) {
				r.put("ok", false);
				r.put("msg", "当前密码不正确");
				return gson.toJson(r);
			}
			if (!cr.isValidNewPassword(newPwd) || newPwd.equalsIgnoreCase(acc)) {
				r.put("ok", false);
				r.put("msg", "新密码不符合安全策略（长度、复杂度或与账户名相同）");
				return gson.toJson(r);
			}
			if (newPwd.equals(oldPwd)) {
				r.put("ok", false);
				r.put("msg", "新密码不能与当前密码相同");
				return gson.toJson(r);
			}
			if (cr.changePassword(acc, newPwd)) {
				r.put("ok", true);
				r.put("msg", "密码已更新，请使用新密码登录");
				lu.writeUserEvent(request, acc, "ForceChangePassword", "first-login or expired password updated");
			} else {
				r.put("ok", false);
				r.put("msg", "修改失败");
			}
			return gson.toJson(r);
		} catch (Exception e) {
			r.put("ok", false);
			r.put("msg", "请求处理失败：" + e.getMessage());
			return gson.toJson(r);
		}
	}

	// ===== 通知中心 =====
	@RequestMapping(value = { "/extras/notifyList.ajax" }, produces = "application/json;charset=UTF-8")
	@ResponseBody
	public String notifyList(HttpServletRequest request) {
		String acc = accountOf(request);
		if (acc == null) {
			return json(err("mustlogin", "请先登录"));
		}
		Map<String, Object> r = new LinkedHashMap<>();
		r.put("ok", true);
		r.put("unread", NotifyUtil.unreadCount(acc));
		r.put("items", NotifyUtil.list(acc, 50));
		return json(r);
	}

	@RequestMapping(value = { "/extras/notifyRead.ajax" }, produces = "application/json;charset=UTF-8")
	@ResponseBody
	public String notifyRead(HttpServletRequest request, @RequestParam(value = "id", required = false) String id) {
		String acc = accountOf(request);
		if (acc == null) {
			return json(err("mustlogin", "请先登录"));
		}
		NotifyUtil.markRead(acc, id);
		Map<String, Object> r = new LinkedHashMap<>();
		r.put("ok", true);
		r.put("unread", NotifyUtil.unreadCount(acc));
		return json(r);
	}

	// ===== 文件标签（按账户） =====
	@RequestMapping(value = { "/extras/tags.ajax" }, produces = "application/json;charset=UTF-8")
	@ResponseBody
	public String tags(HttpServletRequest request, @RequestParam("id") String id,
			@RequestParam(value = "set", required = false) String set) {
		String acc = accountOf(request);
		if (acc == null) {
			return json(err("mustlogin", "请先登录"));
		}
		Map<String, Object> r = new LinkedHashMap<>();
		if (set != null) {
			List<String> tags = new ArrayList<>();
			for (String t : set.split("[,;，；\\r\\n]+")) {
				String v = t.trim();
				if (v.isEmpty()) {
					continue;
				}
				if (v.length() > 24) {
					v = v.substring(0, 24);
				}
				if (!tags.contains(v)) {
					tags.add(v);
				}
				if (tags.size() >= 10) {
					break;
				}
			}
			final String itemId = id;
			final List<String> newTags = tags;
			ExtraDb.execUpdate(c -> {
				try (java.sql.PreparedStatement del = c
						.prepareStatement("DELETE FROM USER_TAG WHERE account = ? AND item_id = ?")) {
					del.setString(1, acc);
					del.setString(2, itemId);
					del.executeUpdate();
				}
				for (String t : newTags) {
					try (java.sql.PreparedStatement ins = c
							.prepareStatement("INSERT INTO USER_TAG (account, item_id, tag) VALUES (?, ?, ?)")) {
						ins.setString(1, acc);
						ins.setString(2, itemId);
						ins.setString(3, t);
						ins.executeUpdate();
					}
				}
				return null;
			});
		}
		final List<String> out = new ArrayList<>();
		ExtraDb.exec(c -> {
			try (java.sql.PreparedStatement ps = c
					.prepareStatement("SELECT tag FROM USER_TAG WHERE account = ? AND item_id = ?")) {
				ps.setString(1, acc);
				ps.setString(2, id);
				try (java.sql.ResultSet rs = ps.executeQuery()) {
					while (rs.next()) {
						out.add(rs.getString(1));
					}
				}
			}
			return null;
		}, null);
		r.put("ok", true);
		r.put("tags", out);
		return json(r);
	}

	// ================= 断点续传分片上传 =================
	private static final long CHUNK_MAX_TOTAL = 200L * 1024 * 1024 * 1024; // 单文件上限 200GB 仅作安全边界
	private static final long CHUNK_BYTES = 4L * 1024 * 1024;
	private static final int CHUNK_MAX_COUNT = 60000;

	/** 已初始化的分片上传会话：uploadId -> (账户、文件名、大小)。分片与合并必须命中同一会话且属于当前账户。 */
	private static class ChunkSession {
		final String account;
		final String name;
		final long size;
		final long createdAt;

		ChunkSession(final String account, final String name, final long size) {
			this.account = account;
			this.name = name;
			this.size = size;
			this.createdAt = System.currentTimeMillis();
		}
	}

	private static final Map<String, ChunkSession> CHUNK_SESSIONS = new ConcurrentHashMap<String, ChunkSession>();
	private static final java.util.concurrent.atomic.AtomicLong LAST_CHUNK_SWEEP = new java.util.concurrent.atomic.AtomicLong(0L);

	private static int expectedChunks(final long size) {
		if (size <= 0) {
			return 0;
		}
		long n = (size + CHUNK_BYTES - 1) / CHUNK_BYTES;
		return n > CHUNK_MAX_COUNT ? CHUNK_MAX_COUNT + 1 : (int) n;
	}

	private static long expectedPartLength(final long size, final int index, final int total) {
		return index == total - 1 ? size - (long) index * CHUNK_BYTES : CHUNK_BYTES;
	}

	private static boolean validChunkName(final String name) {
		return name != null && kohgylw.kiftd.server.util.TextFormateUtil.instance().matcherFileName(name)
				&& !name.startsWith(".");
	}

	private static String chunkId(final String account, final String name, final long size) {
		try {
			MessageDigest md = MessageDigest.getInstance("SHA-256");
			byte[] h = md.digest((account + "|" + name + "|" + size).getBytes("UTF-8"));
			StringBuilder sb = new StringBuilder();
			for (int i = 0; i < 16; i++) {
				sb.append(Character.forDigit((h[i] >> 4) & 0xf, 16)).append(Character.forDigit(h[i] & 0xf, 16));
			}
			return sb.toString();
		} catch (Exception e) {
			return null;
		}
	}

	private File chunkDir(final String uploadId) {
		if (uploadId == null || !uploadId.matches("^[a-f0-9]{16,64}$")) {
			return null;
		}
		File base = new File(ConfigureReader.instance().getTemporaryfilePath(), "chunks");
		File dir = new File(base, uploadId);
		try {
			String baseCanon = base.getCanonicalPath() + File.separator;
			String dirCanon = dir.getCanonicalPath();
			if (!dirCanon.startsWith(baseCanon)) {
				return null;
			}
		} catch (Exception e) {
			return null;
		}
		return dir;
	}

	private void deleteTree(final File f) {
		if (f == null || !f.exists()) {
			return;
		}
		if (f.isDirectory()) {
			File[] cs = f.listFiles();
			if (cs != null) {
				for (File c : cs) {
					deleteTree(c);
				}
			}
		}
		f.delete();
	}

	/** 清理超过 24 小时未更新的孤儿分片目录（每进程每小时最多扫描一次，避免临时目录无限膨胀）。 */
	private void sweepStaleChunks() {
		final long now = System.currentTimeMillis();
		final long last = LAST_CHUNK_SWEEP.get();
		if (now - last < 3600000L || !LAST_CHUNK_SWEEP.compareAndSet(last, now)) {
			return;
		}
		try {
			File base = new File(ConfigureReader.instance().getTemporaryfilePath(), "chunks");
			File[] dirs = base.listFiles();
			if (dirs == null) {
				return;
			}
			for (File d : dirs) {
				if (!d.isDirectory()) {
					continue;
				}
				ChunkSession ses = CHUNK_SESSIONS.get(d.getName());
				if (ses == null && now - d.lastModified() > 24L * 3600000L) {
					deleteTree(d);
				}
			}
		} catch (Exception ignored) {
		}
	}

	private boolean canUploadTo(final String acc, final String folderId) {
		if (acc == null) {
			return false;
		}
		try {
			Folder folder = fm.queryById(folderId);
			return folder != null && ConfigureReader.instance().accessFolder(folder, acc) && ConfigureReader.instance()
					.authorized(acc, AccountAuth.UPLOAD_FILES, fu.getAllFoldersId(folderId));
		} catch (Exception e) {
			return false;
		}
	}

	@RequestMapping(value = { "/extras/uploadInit.ajax" }, produces = "application/json;charset=UTF-8")
	@ResponseBody
	public String chunkUploadInit(HttpServletRequest request, @RequestParam("name") String name,
			@RequestParam("size") String sizeStr, @RequestParam("folderId") String folderId) {
		String acc = accountOf(request);
		if (acc == null) {
			return json(err("mustlogin", "请先登录"));
		}
		if (!canUploadTo(acc, folderId)) {
			return json(err("noauthorized", "没有该目录的上传权限"));
		}
		final String fileName = name == null ? "" : name.trim();
		if (!validChunkName(fileName)) {
			return json(err("invalid", "文件名无效（不能为空、不能包含路径分隔符/非法字符、不能以点开头且不超过255字符）"));
		}
		long size;
		try {
			size = Long.parseLong(sizeStr);
		} catch (Exception e) {
			return json(err("invalid", "文件大小无效"));
		}
		if (size < 0 || size > CHUNK_MAX_TOTAL || expectedChunks(size) > CHUNK_MAX_COUNT) {
			return json(err("invalid", "文件大小无效"));
		}
		long maxSingle = ConfigureReader.instance().getUploadFileSize(acc);
		if (maxSingle >= 0 && size > maxSingle) {
			return json(err("fileTooLarge", "文件超过账户单文件上传上限"));
		}
		if (!QuotaUtil.canAdd(acc, size, 0L)) {
			return json(err("quotaExceeded", "超出账户空间配额"));
		}
		String id = chunkId(acc, fileName, size);
		File dir = chunkDir(id);
		if (dir == null) {
			return json(err("error", "无法初始化上传"));
		}
		ChunkSession old = CHUNK_SESSIONS.get(id);
		if (old != null && !old.account.equalsIgnoreCase(acc)) {
			return json(err("noauthorized", "无权操作该上传会话"));
		}
		sweepStaleChunks();
		if (!dir.isDirectory() && !dir.mkdirs()) {
			return json(err("error", "无法创建上传临时目录"));
		}
		CHUNK_SESSIONS.put(id, new ChunkSession(acc, fileName, size));
		final int total = expectedChunks(size);
		List<Integer> existing = new ArrayList<>();
		for (int i = 0; i < total; i++) {
			File part = new File(dir, i + ".part");
			if (part.isFile() && part.length() == expectedPartLength(size, i, total)) {
				existing.add(i);
			}
		}
		Map<String, Object> r = new LinkedHashMap<>();
		r.put("ok", true);
		r.put("uploadId", id);
		r.put("existing", existing);
		r.put("chunkSize", CHUNK_BYTES);
		return json(r);
	}

	@RequestMapping(value = { "/extras/uploadChunk.ajax" }, produces = "application/json;charset=UTF-8")
	@ResponseBody
	public String chunkUploadPart(HttpServletRequest request, @RequestParam("uploadId") String uploadId,
			@RequestParam("index") String indexStr, @RequestParam("total") String totalStr,
			@RequestParam("chunk") org.springframework.web.multipart.MultipartFile chunk) {
		String acc = accountOf(request);
		if (acc == null) {
			return json(err("mustlogin", "请先登录"));
		}
		File dir = chunkDir(uploadId);
		if (dir == null) {
			return json(err("invalid", "上传会话无效"));
		}
		final ChunkSession session = CHUNK_SESSIONS.get(uploadId);
		if (session == null) {
			return json(err("invalid", "上传会话不存在或已过期，请重新发起上传"));
		}
		if (!session.account.equalsIgnoreCase(acc)) {
			return json(err("noauthorized", "无权操作该上传会话"));
		}
		int index, total;
		try {
			index = Integer.parseInt(indexStr);
			total = Integer.parseInt(totalStr);
		} catch (Exception e) {
			return json(err("invalid", "分片参数无效"));
		}
		final int expectedTotal = expectedChunks(session.size);
		if (total != expectedTotal || index < 0 || index >= total || chunk == null || chunk.isEmpty()) {
			return json(err("invalid", "分片参数或内容无效"));
		}
		final long expectedLen = expectedPartLength(session.size, index, total);
		if (chunk.getSize() != expectedLen || chunk.getSize() > CHUNK_BYTES) {
			return json(err("invalid", "分片大小与声明不一致"));
		}
		if (!dir.isDirectory() && !dir.mkdirs()) {
			return json(err("error", "临时目录不可用"));
		}
		try {
			File tmp = new File(dir, index + ".part.tmp");
			File dest = new File(dir, index + ".part");
			try (InputStream in = chunk.getInputStream()) {
				Files.copy(in, tmp.toPath(), StandardCopyOption.REPLACE_EXISTING);
			}
			try {
				Files.move(tmp.toPath(), dest.toPath(), StandardCopyOption.REPLACE_EXISTING,
						StandardCopyOption.ATOMIC_MOVE);
			} catch (Exception e) {
				Files.move(tmp.toPath(), dest.toPath(), StandardCopyOption.REPLACE_EXISTING);
			}
			Map<String, Object> r = new LinkedHashMap<>();
			r.put("ok", true);
			r.put("index", index);
			r.put("bytes", dest.length());
			return json(r);
		} catch (Exception e) {
			return json(err("error", "分片保存失败：" + e.getMessage()));
		}
	}

	@RequestMapping(value = { "/extras/uploadFinish.ajax" }, produces = "application/json;charset=UTF-8")
	@ResponseBody
	public String chunkUploadFinish(HttpServletRequest request, @RequestParam("uploadId") String uploadId,
			@RequestParam("name") String name, @RequestParam("size") String sizeStr,
			@RequestParam("folderId") String folderId, @RequestParam("total") String totalStr) {
		String acc = accountOf(request);
		if (acc == null) {
			return json(err("mustlogin", "请先登录"));
		}
		if (!canUploadTo(acc, folderId)) {
			return json(err("noauthorized", "没有该目录的上传权限"));
		}
		final String fileName = name == null ? "" : name.trim();
		if (!validChunkName(fileName)) {
			return json(err("invalid", "文件名无效"));
		}
		long size;
		int total;
		try {
			size = Long.parseLong(sizeStr);
			total = Integer.parseInt(totalStr);
		} catch (Exception e) {
			return json(err("invalid", "参数无效"));
		}
		File dir = chunkDir(uploadId);
		final ChunkSession session = CHUNK_SESSIONS.get(uploadId);
		if (dir == null || session == null || !dir.isDirectory()) {
			return json(err("invalid", "上传会话不存在或已过期，请重新上传"));
		}
		if (!session.account.equalsIgnoreCase(acc)) {
			return json(err("noauthorized", "无权操作该上传会话"));
		}
		if (!session.name.equals(fileName) || session.size != size || !uploadId.equals(chunkId(acc, fileName, size))) {
			return json(err("invalid", "完成参数与上传会话不一致"));
		}
		if (size < 0 || size > CHUNK_MAX_TOTAL || total != expectedChunks(size)) {
			return json(err("invalid", "分片参数与文件大小不一致"));
		}
		final long maxSingle = ConfigureReader.instance().getUploadFileSize(acc);
		if (maxSingle >= 0 && size > maxSingle) {
			return json(err("fileTooLarge", "文件超过账户单文件上传上限"));
		}
		synchronized (session) {
			if (CHUNK_SESSIONS.get(uploadId) != session || !dir.isDirectory()) {
				return json(err("invalid", "上传会话已结束"));
			}
			// 校验分片齐全且每个分片长度与预期完全一致
			for (int i = 0; i < total; i++) {
				File part = new File(dir, i + ".part");
				if (!part.isFile() || part.length() != expectedPartLength(size, i, total)) {
					return json(err("incomplete", "缺少分片 " + i + " 或分片大小不正确，请继续上传"));
				}
			}
			if (!QuotaUtil.canAdd(acc, size, 0L)) {
				QuotaUtil.notifyExceeded(acc, "上传文件「" + fileName + "」失败：已超出当前账户的空间配额。");
				return json(err("quotaExceeded", "超出账户空间配额"));
			}
			File merged = new File(dir, "merged.tmp");
			try (FileOutputStream out = new FileOutputStream(merged)) {
				byte[] buf = new byte[65536];
				for (int i = 0; i < total; i++) {
					File part = new File(dir, i + ".part");
					try (FileInputStream in = new FileInputStream(part)) {
						int n;
						while ((n = in.read(buf)) > 0) {
							out.write(buf, 0, n);
						}
					}
				}
			} catch (Exception e) {
				CHUNK_SESSIONS.remove(uploadId);
				deleteTree(dir);
				return json(err("error", "合并分片失败：" + e.getMessage()));
			}
			try {
				List<Node> siblings = nm.queryByParentFolderId(folderId);
				String finalName = kohgylw.kiftd.server.util.FileNodeUtil.getNewNodeName(fileName,
						siblings == null ? new ArrayList<Node>() : siblings);
				File block = fbu.saveToFileBlocks(merged);
				if (block == null) {
					CHUNK_SESSIONS.remove(uploadId);
					deleteTree(dir);
					return json(err("error", "文件保存失败"));
				}
				Node node = fbu.insertNewNode(finalName, acc, block.getName(), String.valueOf(size), folderId);
				if (node == null) {
					fbu.releaseUnusedBlock(block);
					CHUNK_SESSIONS.remove(uploadId);
					deleteTree(dir);
					return json(err("error", "写入文件节点失败"));
				}
				lu.writeUploadFileEvent(request, node, acc);
				lu.writeUserEvent(request, acc, "ChunkedUpload", finalName + " (" + size + " B)");
				CHUNK_SESSIONS.remove(uploadId);
				deleteTree(dir);
				Map<String, Object> r = new LinkedHashMap<>();
				r.put("ok", true);
				r.put("fileId", node.getFileId());
				r.put("name", finalName);
				return json(r);
			} catch (Exception e) {
				CHUNK_SESSIONS.remove(uploadId);
				deleteTree(dir);
				return json(err("error", "完成上传失败：" + e.getMessage()));
			}
		}
	}
}
