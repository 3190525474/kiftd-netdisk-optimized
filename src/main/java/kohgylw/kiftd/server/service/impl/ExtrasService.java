package kohgylw.kiftd.server.service.impl;

import java.security.SecureRandom;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.annotation.Resource;

import org.springframework.stereotype.Service;

import kohgylw.kiftd.server.mapper.FolderMapper;
import kohgylw.kiftd.server.mapper.NodeMapper;
import kohgylw.kiftd.server.model.Folder;
import kohgylw.kiftd.server.model.Node;
import kohgylw.kiftd.server.util.ConfigureReader;
import kohgylw.kiftd.server.util.ExtraDb;
import kohgylw.kiftd.server.util.PasswordUtil;

/**
 * 收藏、最近访问、分享链接、API 令牌等扩展业务的数据访问层。
 */
@Service
public class ExtrasService {

	@Resource
	private NodeMapper nm;
	@Resource
	private FolderMapper fm;

	private static final SecureRandom RND = new SecureRandom();

	private static String randomToken(final int bytes) {
		byte[] b = new byte[bytes];
		RND.nextBytes(b);
		StringBuilder sb = new StringBuilder();
		for (byte x : b) {
			sb.append(Character.forDigit((x >> 4) & 0xf, 16)).append(Character.forDigit(x & 0xf, 16));
		}
		return sb.toString();
	}

	// ===== 收藏 =====
	public Map<String, Object> toggleFavorite(final String account, final String id, final String type,
			final String name) {
		Map<String, Object> res = new LinkedHashMap<>();
		if (account == null || id == null || id.isEmpty() || !(("file".equals(type)) || ("folder".equals(type)))) {
			res.put("ok", false);
			res.put("msg", "参数无效");
			return res;
		}
		final String safeName = name == null ? "" : (name.length() > 200 ? name.substring(0, 200) : name);
		final boolean exists = ExtraDb.queryLong("SELECT COUNT(*) FROM USER_FAV WHERE account = ? AND item_id = ?",
				account, id) > 0L;
		if (exists) {
			ExtraDb.update("DELETE FROM USER_FAV WHERE account = ? AND item_id = ?", account, id);
			res.put("ok", true);
			res.put("favorited", false);
			res.put("msg", "已取消收藏");
		} else {
			ExtraDb.update("DELETE FROM USER_FAV WHERE account = ? AND item_id = ?", account, id);
			ExtraDb.update(
					"INSERT INTO USER_FAV (account, item_id, item_type, item_name, created_at) VALUES (?, ?, ?, ?, ?)",
					account, id, type, safeName, System.currentTimeMillis());
			res.put("ok", true);
			res.put("favorited", true);
			res.put("msg", "已加入收藏");
		}
		return res;
	}

	public List<Map<String, Object>> listFavorites(final String account) {
		List<Map<String, Object>> out = new ArrayList<>();
		if (account == null) {
			return out;
		}
		ExtraDb.exec(c -> {
			try (PreparedStatement ps = c.prepareStatement(
					"SELECT item_id, item_type, item_name, created_at FROM USER_FAV WHERE account = ? ORDER BY created_at DESC")) {
				ps.setString(1, account);
				try (ResultSet rs = ps.executeQuery()) {
					while (rs.next()) {
						Map<String, Object> m = new LinkedHashMap<>();
						m.put("id", rs.getString(1));
						m.put("type", rs.getString(2));
						m.put("name", rs.getString(3));
						m.put("createdAt", rs.getLong(4));
						m.put("exists", isItemAlive(rs.getString(1), rs.getString(2)));
						out.add(m);
					}
				}
			}
			return null;
		}, null);
		return out;
	}

	public java.util.Set<String> favoriteIds(final String account) {
		final java.util.Set<String> ids = new java.util.HashSet<>();
		if (account == null) {
			return ids;
		}
		ExtraDb.exec(c -> {
			try (PreparedStatement ps = c.prepareStatement("SELECT item_id FROM USER_FAV WHERE account = ?")) {
				ps.setString(1, account);
				try (ResultSet rs = ps.executeQuery()) {
					while (rs.next()) {
						ids.add(rs.getString(1));
					}
				}
			}
			return null;
		}, null);
		return ids;
	}

	private boolean isItemAlive(final String id, final String type) {
		try {
			if ("file".equals(type)) {
				return nm.queryById(id) != null;
			}
			return fm.queryById(id) != null;
		} catch (Exception e) {
			return false;
		}
	}

	// ===== 最近访问 =====
	public void touchRecent(final String account, final String id, final String type, final String name) {
		if (account == null || id == null || id.isEmpty() || !(("file".equals(type)) || ("folder".equals(type)))) {
			return;
		}
		final String safeName = name == null ? "" : (name.length() > 200 ? name.substring(0, 200) : name);
		final long now = System.currentTimeMillis();
		ExtraDb.execUpdate(c -> {
			try (PreparedStatement del = c.prepareStatement(
					"DELETE FROM USER_RECENT WHERE account = ? AND item_id = ?")) {
				del.setString(1, account);
				del.setString(2, id);
				del.executeUpdate();
			}
			try (PreparedStatement ins = c.prepareStatement(
					"INSERT INTO USER_RECENT (account, item_id, item_type, item_name, accessed_at) VALUES (?, ?, ?, ?, ?)")) {
				ins.setString(1, account);
				ins.setString(2, id);
				ins.setString(3, type);
				ins.setString(4, safeName);
				ins.setLong(5, now);
				ins.executeUpdate();
			}
			return null;
		});
	}

	public List<Map<String, Object>> listRecent(final String account) {
		List<Map<String, Object>> out = new ArrayList<>();
		if (account == null) {
			return out;
		}
		ExtraDb.exec(c -> {
			try (PreparedStatement ps = c.prepareStatement(
					"SELECT item_id, item_type, item_name, accessed_at FROM USER_RECENT WHERE account = ? ORDER BY accessed_at DESC LIMIT 50")) {
				ps.setString(1, account);
				try (ResultSet rs = ps.executeQuery()) {
					while (rs.next()) {
						Map<String, Object> m = new LinkedHashMap<>();
						m.put("id", rs.getString(1));
						m.put("type", rs.getString(2));
						m.put("name", rs.getString(3));
						m.put("at", rs.getLong(4));
						m.put("exists", isItemAlive(rs.getString(1), rs.getString(2)));
						out.add(m);
					}
				}
			}
			return null;
		}, null);
		return out;
	}

	// ===== 分享 =====
	public boolean targetExists(final String kind, final String targetId) {
		try {
			if ("file".equals(kind)) {
				return nm.queryById(targetId) != null;
			}
			if ("folder".equals(kind)) {
				return fm.queryById(targetId) != null;
			}
		} catch (Exception ignored) {
		}
		return false;
	}

	public String targetName(final String kind, final String targetId) {
		try {
			if ("file".equals(kind)) {
				Node n = nm.queryById(targetId);
				return n == null ? "" : n.getFileName();
			}
			if ("folder".equals(kind)) {
				Folder f = fm.queryById(targetId);
				return f == null ? "" : f.getFolderName();
			}
		} catch (Exception ignored) {
		}
		return "";
	}

	public Map<String, Object> createShare(final String owner, final String kind, final String targetId,
			final String password, final long expireHours, final int maxDownloads) {
		Map<String, Object> res = new LinkedHashMap<>();
		if (owner == null || targetId == null || !(("file".equals(kind)) || ("folder".equals(kind)))
				|| !targetExists(kind, targetId)) {
			res.put("ok", false);
			res.put("msg", "分享目标不存在或参数无效");
			return res;
		}
		if (password != null && password.length() > 32) {
			res.put("ok", false);
			res.put("msg", "访问密码最长 32 位");
			return res;
		}
		final String name = targetName(kind, targetId);
		final String token = randomToken(6);
		final long now = System.currentTimeMillis();
		final long expireAt = expireHours > 0 ? now + expireHours * 3600000L : 0L;
		final String pwdHash = (password == null || password.isEmpty()) ? "" : PasswordUtil.hash(password);
		Integer inserted = ExtraDb.exec(c -> {
			try (PreparedStatement ps = c.prepareStatement(
					"INSERT INTO SHARE (token, kind, target_id, owner, item_name, pwd, expire_at, max_downloads, downloads, created_at, enabled) VALUES (?,?,?,?,?,?,?,?,?,?,?)")) {
				ps.setString(1, token);
				ps.setString(2, kind);
				ps.setString(3, targetId);
				ps.setString(4, owner);
				ps.setString(5, name);
				ps.setString(6, pwdHash);
				ps.setLong(7, expireAt);
				ps.setInt(8, Math.max(0, maxDownloads));
				ps.setInt(9, 0);
				ps.setLong(10, now);
				ps.setInt(11, 1);
				return ps.executeUpdate();
			}
		}, 0);
		if (inserted == null || inserted <= 0) {
			res.put("ok", false);
			res.put("msg", "创建分享失败：写入数据库失败");
			return res;
		}
		res.put("ok", true);
		res.put("token", token);
		res.put("url", "/share.html?t=" + token);
		res.put("name", name);
		res.put("kind", kind);
		res.put("targetId", targetId);
		res.put("hasPassword", !pwdHash.isEmpty());
		res.put("expireAt", expireAt);
		res.put("maxDownloads", Math.max(0, maxDownloads));
		res.put("msg", "分享链接已生成");
		return res;
	}

	public Map<String, Object> findShare(final String token) {
		if (token == null || token.isEmpty() || token.length() > 64) {
			return null;
		}
		final Map<String, Object> row = new LinkedHashMap<>();
		ExtraDb.exec(c -> {
			try (PreparedStatement ps = c.prepareStatement(
					"SELECT token, kind, target_id, owner, item_name, pwd, expire_at, max_downloads, downloads, created_at, enabled FROM SHARE WHERE token = ?")) {
				ps.setString(1, token);
				try (ResultSet rs = ps.executeQuery()) {
					if (rs.next()) {
						row.put("token", rs.getString(1));
						row.put("kind", rs.getString(2));
						row.put("targetId", rs.getString(3));
						row.put("owner", rs.getString(4));
						row.put("name", rs.getString(5));
						row.put("pwd", rs.getString(6));
						row.put("expireAt", rs.getLong(7));
						row.put("maxDownloads", rs.getInt(8));
						row.put("downloads", rs.getInt(9));
						row.put("createdAt", rs.getLong(10));
						row.put("enabled", rs.getInt(11));
					}
				}
			}
			return null;
		}, null);
		return row.isEmpty() ? null : row;
	}

	public boolean verifySharePassword(final Map<String, Object> row, final String pwd) {
		String hash = String.valueOf(row.get("pwd"));
		if (hash == null || hash.isEmpty()) {
			return true;
		}
		return pwd != null && PasswordUtil.verify(pwd, hash);
	}

	public boolean shareUsable(final Map<String, Object> row) {
		if (row == null) {
			return false;
		}
		if (((Number) row.get("enabled")).intValue() != 1) {
			return false;
		}
		long exp = ((Number) row.get("expireAt")).longValue();
		if (exp > 0 && System.currentTimeMillis() > exp) {
			return false;
		}
		int max = ((Number) row.get("maxDownloads")).intValue();
		int dl = ((Number) row.get("downloads")).intValue();
		return max <= 0 || dl < max;
	}

	public void incrementDownloads(final String token) {
		ExtraDb.update("UPDATE SHARE SET downloads = downloads + 1 WHERE token = ?", token);
	}

	public List<Map<String, Object>> listShares(final String actor, final boolean adminAll) {
		List<Map<String, Object>> out = new ArrayList<>();
		ExtraDb.exec(c -> {
			final String sql = adminAll
					? "SELECT token, kind, target_id, owner, item_name, pwd, expire_at, max_downloads, downloads, created_at, enabled FROM SHARE ORDER BY created_at DESC"
					: "SELECT token, kind, target_id, owner, item_name, pwd, expire_at, max_downloads, downloads, created_at, enabled FROM SHARE WHERE owner = ? ORDER BY created_at DESC";
			try (PreparedStatement ps = c.prepareStatement(sql)) {
				if (!adminAll) {
					ps.setString(1, actor);
				}
				try (ResultSet rs = ps.executeQuery()) {
					while (rs.next()) {
						Map<String, Object> m = new LinkedHashMap<>();
						m.put("token", rs.getString(1));
						m.put("kind", rs.getString(2));
						m.put("targetId", rs.getString(3));
						m.put("owner", rs.getString(4));
						m.put("name", rs.getString(5));
						String pwd = rs.getString(6);
						m.put("hasPassword", pwd != null && !pwd.isEmpty());
						m.put("expireAt", rs.getLong(7));
						m.put("maxDownloads", rs.getInt(8));
						m.put("downloads", rs.getInt(9));
						m.put("createdAt", rs.getLong(10));
						m.put("enabled", rs.getInt(11));
						out.add(m);
					}
				}
			}
			return null;
		}, null);
		for (Map<String, Object> m : out) {
			m.put("url", "/share.html?t=" + m.get("token"));
			long exp = ((Number) m.get("expireAt")).longValue();
			m.put("expired", exp > 0 && System.currentTimeMillis() > exp);
		}
		return out;
	}

	public Map<String, Object> deleteShare(final String token, final String actor, final boolean adminAll) {
		Map<String, Object> res = new LinkedHashMap<>();
		Map<String, Object> row = findShare(token);
		if (row == null) {
			res.put("ok", false);
			res.put("msg", "分享不存在");
			return res;
		}
		if (!adminAll && !String.valueOf(row.get("owner")).equalsIgnoreCase(actor)) {
			res.put("ok", false);
			res.put("msg", "无权删除该分享");
			return res;
		}
		ExtraDb.update("DELETE FROM SHARE WHERE token = ?", token);
		res.put("ok", true);
		res.put("msg", "分享已取消");
		return res;
	}

	// ===== API 令牌 =====
	public String createApiToken(final String account) {
		if (account == null || ConfigureReader.instance().findAccountKey(account) == null) {
			return null;
		}
		final String token = "kf_" + randomToken(20);
		ExtraDb.update("INSERT INTO API_TOKEN (token, account, created_at) VALUES (?, ?, ?)", token, account,
				System.currentTimeMillis());
		return token;
	}

	public List<Map<String, Object>> listApiTokens() {
		List<Map<String, Object>> out = new ArrayList<>();
		ExtraDb.exec(c -> {
			try (PreparedStatement ps = c
					.prepareStatement("SELECT token, account, created_at FROM API_TOKEN ORDER BY created_at DESC");
					ResultSet rs = ps.executeQuery()) {
				while (rs.next()) {
					Map<String, Object> m = new LinkedHashMap<>();
					m.put("token", rs.getString(1));
					m.put("account", rs.getString(2));
					m.put("createdAt", rs.getLong(3));
					out.add(m);
				}
			}
			return null;
		}, null);
		return out;
	}

	public boolean revokeApiToken(final String token) {
		if (token == null) {
			return false;
		}
		return ExtraDb.update("DELETE FROM API_TOKEN WHERE token = ?", token) > 0;
	}

	public String accountByApiToken(final String token) {
		if (token == null || token.length() > 128) {
			return null;
		}
		String acc = ExtraDb.queryString("SELECT account FROM API_TOKEN WHERE token = ?", token);
		if (acc == null) {
			return null;
		}
		ConfigureReader cr = ConfigureReader.instance();
		if (!cr.foundAccount(acc) || !cr.isAccountActive(acc)) {
			return null;
		}
		return cr.findAccountKey(acc);
	}
}
