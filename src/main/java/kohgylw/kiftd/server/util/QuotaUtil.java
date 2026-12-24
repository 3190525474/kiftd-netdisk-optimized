package kohgylw.kiftd.server.util;

/**
 * 空间配额计算与校验工具。
 */
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class QuotaUtil {

	private static final Map<String, Long> LAST_QUOTA_MAIL = new ConcurrentHashMap<>();

	private QuotaUtil() {
	}

	/**
	 * 判断账户在新增 addBytes、且可替换 replacedBytes（如覆盖同名文件）后是否仍不超过配额。
	 * 未登录账户（null）或配额未设置/无效（<=0）视为不限制。
	 */
	public static boolean canAdd(final String account, final long addBytes, final long replacedBytes) {
		if (account == null) {
			return true;
		}
		final ConfigureReader cr = ConfigureReader.instance();
		final long quota = cr.getQuotaBytes(account);
		if (quota <= 0L) {
			return true;
		}
		final long used = cr.getUsedBytes(account);
		final long base = Math.max(0L, used - Math.max(0L, replacedBytes));
		return base + Math.max(0L, addBytes) <= quota;
	}

	/**
	 * 构造存储用量信息：usedBytes / quotaBytes（-1 不限）/ fileCount。
	 */
	public static java.util.Map<String, Object> storageInfo(final String account) {
		final java.util.Map<String, Object> m = new java.util.LinkedHashMap<>();
		final long used = ConfigureReader.instance().getUsedBytes(account);
		final long quota = ConfigureReader.instance().getQuotaBytes(account);
		long files = 0L;
		if (account != null) {
			files = ExtraDb.queryLong("SELECT COUNT(*) FROM FILE WHERE file_creator = ?", account);
		}
		m.put("usedBytes", used);
		m.put("quotaBytes", quota > 0 ? quota : -1L);
		m.put("fileCount", files);
		m.put("percent", quota > 0 ? Math.min(100, Math.round(used * 1000.0D / quota) / 10.0D) : -1);
		return m;
	}

	/**
	 * 空间不足提醒：写入站内通知，并在配置 SMTP 且账户有邮箱时发送告警邮件（同一账户 12 小时内最多一封）。
	 */
	public static void notifyExceeded(final String account, final String detail) {
		NotifyUtil.send(account, "存储空间不足", detail);
		if (account == null) {
			return;
		}
		final long now = System.currentTimeMillis();
		Long last = LAST_QUOTA_MAIL.get(account);
		if (last != null && now - last.longValue() < 12L * 3600000L) {
			return;
		}
		final ConfigureReader cr = ConfigureReader.instance();
		java.util.Map<String, Object> info = cr.getAccountInfo(account);
		final String email = info == null || info.get("email") == null ? "" : String.valueOf(info.get("email"));
		if (email.isEmpty() || !MailUtil.isConfigured()) {
			return;
		}
		LAST_QUOTA_MAIL.put(account, now);
		new Thread(() -> {
			try {
				String quota = cr.getQuotaBytes(account) > 0 ? (cr.getQuotaBytes(account) / 1048576L) + " MB" : "不限";
				MailUtil.send(MailUtil.currentConfig(), email, "【" + cr.getSiteTitle() + "】存储空间不足提醒",
						"您好：\r\n\r\n" + detail + "\r\n当前空间配额：" + quota + "，已用：" + (cr.getUsedBytes(account) / 1048576L)
								+ " MB。\r\n请清理文件或联系管理员调整配额。\r\n");
			} catch (Exception ignored) {
			}
		}, "kiftd-quota-mail").start();
	}
}
