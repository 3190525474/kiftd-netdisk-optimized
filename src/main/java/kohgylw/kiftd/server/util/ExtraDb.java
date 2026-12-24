package kohgylw.kiftd.server.util;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

import kohgylw.kiftd.printer.Printer;

/**
 * 扩展功能数据库工具：承载回收站、分享、收藏/最近、去重索引、API 令牌等附加表。
 * 使用独立连接并串行化访问，兼容内置 H2 与外部 MySQL；任何失败都不会中断主流程。
 */
public final class ExtraDb {

	private static Connection conn;
	private static String connUrl;
	private static final Object LOCK = new Object();

	private ExtraDb() {
	}

	public interface SqlWork<T> {
		T run(Connection c) throws Exception;
	}

	private static void ensureConn() throws Exception {
		final String url = ConfigureReader.instance().getFileNodePathURL();
		if (conn != null && url != null && url.equals(connUrl)) {
			return;
		}
		closeQuietly();
		Class.forName(ConfigureReader.instance().getFileNodePathDriver()).newInstance();
		conn = DriverManager.getConnection(url, ConfigureReader.instance().getFileNodePathUserName(),
				ConfigureReader.instance().getFileNodePathPassWord());
		connUrl = url;
	}

	private static void closeQuietly() {
		if (conn != null) {
			try {
				conn.close();
			} catch (Exception ignored) {
			}
		}
		conn = null;
		connUrl = null;
	}

	/**
	 * 供服务停止/重启时关闭扩展连接。
	 */
	public static void shutdown() {
		synchronized (LOCK) {
			closeQuietly();
		}
	}

	/**
	 * 在扩展连接上执行一组 JDBC 操作；失败时重连重试一次，最终失败返回 fallback。
	 */
	public static <T> T exec(final SqlWork<T> work, final T fallback) {
		synchronized (LOCK) {
			try {
				ensureConn();
				try {
					return work.run(conn);
				} catch (SQLException first) {
					closeQuietly();
					ensureConn();
					return work.run(conn);
				}
			} catch (Exception e) {
				Printer.instance.print("扩展数据库操作失败（已忽略，功能降级）：" + e.getMessage());
				return fallback;
			}
		}
	}

	public static void execUpdate(final SqlWork<Void> work) {
		exec(c -> {
			work.run(c);
			return null;
		}, null);
	}

	private static String textType() {
		return ConfigureReader.instance().useMySQL() ? "LONGTEXT" : "CLOB";
	}

	/**
	 * 建立扩展功能所需的数据表（幂等）。
	 */
	public static void initTables() {
		execUpdate(c -> {
			final String tx = textType();
			final String[] ddls = new String[] {
					"CREATE TABLE IF NOT EXISTS FILEHASH (hash VARCHAR(64) PRIMARY KEY, file_path VARCHAR(160) NOT NULL, file_size BIGINT NOT NULL)",
					"CREATE TABLE IF NOT EXISTS RECYCLE (id VARCHAR(64) PRIMARY KEY, item_type VARCHAR(16), item_name VARCHAR(255), owner VARCHAR(128), original_parent VARCHAR(128), item_size BIGINT, created_at BIGINT, payload " + tx + ")",
					"CREATE TABLE IF NOT EXISTS RECYCLE_FILE (recycle_id VARCHAR(64), file_path VARCHAR(160), PRIMARY KEY (recycle_id, file_path))",
					"CREATE TABLE IF NOT EXISTS SHARE (token VARCHAR(64) PRIMARY KEY, kind VARCHAR(16), target_id VARCHAR(160), owner VARCHAR(128), item_name VARCHAR(255), pwd VARCHAR(200), expire_at BIGINT, max_downloads INT, downloads INT, created_at BIGINT, enabled INT)",
					"CREATE TABLE IF NOT EXISTS USER_FAV (account VARCHAR(128), item_id VARCHAR(160), item_type VARCHAR(16), item_name VARCHAR(255), created_at BIGINT, PRIMARY KEY (account, item_id))",
					"CREATE TABLE IF NOT EXISTS USER_RECENT (account VARCHAR(128), item_id VARCHAR(160), item_type VARCHAR(16), item_name VARCHAR(255), accessed_at BIGINT, PRIMARY KEY (account, item_id))",
					"CREATE TABLE IF NOT EXISTS API_TOKEN (token VARCHAR(128) PRIMARY KEY, account VARCHAR(128), created_at BIGINT)",
					"CREATE TABLE IF NOT EXISTS LOGIN_HISTORY (id VARCHAR(64) PRIMARY KEY, account VARCHAR(128), ip VARCHAR(64), ua VARCHAR(200), created_at BIGINT)",
					"CREATE TABLE IF NOT EXISTS USER_TAG (account VARCHAR(128), item_id VARCHAR(160), tag VARCHAR(64), PRIMARY KEY (account, item_id, tag))",
					"CREATE TABLE IF NOT EXISTS USER_NOTIFY (id VARCHAR(64) PRIMARY KEY, account VARCHAR(128), title VARCHAR(255), content " + tx + ", created_at BIGINT, read_at BIGINT)" };
			try (Statement st = c.createStatement()) {
				for (String ddl : ddls) {
					try {
						st.execute(ddl);
					} catch (Exception e) {
						Printer.instance.print("警告：扩展数据表初始化失败：" + e.getMessage());
					}
				}
				// 兼容旧版本表结构：pwd 列扩容以存放 PBKDF2 散列
				try {
					st.execute(ConfigureReader.instance().useMySQL() ? "ALTER TABLE SHARE MODIFY COLUMN pwd VARCHAR(200)"
							: "ALTER TABLE SHARE ALTER COLUMN pwd VARCHAR(200)");
				} catch (Exception ignored) {
				}
			}
			return null;
		});
	}

	// ===== 小工具 =====
	public static long queryLong(final String sql, final Object... args) {
		Long v = exec(c -> {
			try (PreparedStatement ps = c.prepareStatement(sql)) {
				bind(ps, args);
				try (ResultSet rs = ps.executeQuery()) {
					return rs.next() ? rs.getLong(1) : 0L;
				}
			}
		}, 0L);
		return v == null ? 0L : v;
	}

	public static String queryString(final String sql, final Object... args) {
		return exec(c -> {
			try (PreparedStatement ps = c.prepareStatement(sql)) {
				bind(ps, args);
				try (ResultSet rs = ps.executeQuery()) {
					return rs.next() ? rs.getString(1) : null;
				}
			}
		}, null);
	}

	public static int update(final String sql, final Object... args) {
		Integer v = exec(c -> {
			try (PreparedStatement ps = c.prepareStatement(sql)) {
				bind(ps, args);
				return ps.executeUpdate();
			}
		}, 0);
		return v == null ? 0 : v;
	}

	public static void bind(final PreparedStatement ps, final Object... args) throws SQLException {
		if (args == null) {
			return;
		}
		for (int i = 0; i < args.length; i++) {
			Object a = args[i];
			if (a == null) {
				ps.setObject(i + 1, null);
			} else if (a instanceof Integer) {
				ps.setInt(i + 1, (Integer) a);
			} else if (a instanceof Long) {
				ps.setLong(i + 1, (Long) a);
			} else if (a instanceof Boolean) {
				ps.setInt(i + 1, ((Boolean) a) ? 1 : 0);
			} else {
				ps.setString(i + 1, String.valueOf(a));
			}
		}
	}
}
