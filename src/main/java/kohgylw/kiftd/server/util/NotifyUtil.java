package kohgylw.kiftd.server.util;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 站内通知工具：存储于 USER_NOTIFY 表，支持发送、列表、未读数与标记已读。
 */
public final class NotifyUtil {

	private NotifyUtil() {
	}

	public static void send(final String account, final String title, final String content) {
		if (account == null || account.trim().isEmpty()) {
			return;
		}
		final String id = UUID.randomUUID().toString();
		ExtraDb.update(
				"INSERT INTO USER_NOTIFY (id, account, title, content, created_at, read_at) VALUES (?, ?, ?, ?, ?, 0)",
				id, account, title == null ? "" : title, content == null ? "" : content, System.currentTimeMillis());
	}

	public static void broadcast(final String title, final String content) {
		// 广播给全部现有账户（由管理员在后台触发）
		final ConfigureReader cr = ConfigureReader.instance();
		for (Map<String, Object> a : cr.listAccounts()) {
			send(String.valueOf(a.get("account")), title, content);
		}
	}

	public static List<Map<String, Object>> list(final String account, final int limit) {
		final List<Map<String, Object>> out = new ArrayList<>();
		if (account == null) {
			return out;
		}
		final int lim = Math.max(1, Math.min(limit, 200));
		ExtraDb.exec(c -> {
			try (PreparedStatement ps = c.prepareStatement(
					"SELECT id, title, content, created_at, read_at FROM USER_NOTIFY WHERE account = ? ORDER BY created_at DESC LIMIT "
							+ lim)) {
				ps.setString(1, account);
				try (ResultSet rs = ps.executeQuery()) {
					while (rs.next()) {
						Map<String, Object> m = new LinkedHashMap<>();
						m.put("id", rs.getString(1));
						m.put("title", rs.getString(2));
						m.put("content", rs.getString(3));
						m.put("createdAt", rs.getLong(4));
						m.put("readAt", rs.getLong(5));
						out.add(m);
					}
				}
			}
			return null;
		}, null);
		return out;
	}

	public static long unreadCount(final String account) {
		if (account == null) {
			return 0L;
		}
		return ExtraDb.queryLong("SELECT COUNT(*) FROM USER_NOTIFY WHERE account = ? AND read_at = 0", account);
	}

	public static void markRead(final String account, final String id) {
		if (account == null) {
			return;
		}
		if (id == null || id.isEmpty()) {
			ExtraDb.update("UPDATE USER_NOTIFY SET read_at = ? WHERE account = ? AND read_at = 0",
					System.currentTimeMillis(), account);
		} else {
			ExtraDb.update("UPDATE USER_NOTIFY SET read_at = ? WHERE account = ? AND id = ?",
					System.currentTimeMillis(), account, id);
		}
	}
}
