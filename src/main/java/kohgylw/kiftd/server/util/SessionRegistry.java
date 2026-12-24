package kohgylw.kiftd.server.util;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import javax.servlet.http.HttpSession;

/**
 * 内存在线会话登记表：记录登录账户、IP、登录时间、最近活跃与 UA，支持查看与强制下线。
 */
public final class SessionRegistry {

	private SessionRegistry() {
	}

	public static class SessionInfo {
		public HttpSession session;
		public String sessionId;
		public String account;
		public String ip;
		public String userAgent;
		public long loginAt;
		public long lastSeen;
	}

	private static final Map<String, SessionInfo> SESSIONS = new ConcurrentHashMap<>();

	public static void register(final HttpSession session, final String account, final String ip, final String ua) {
		if (session == null || account == null) {
			return;
		}
		SessionInfo info = new SessionInfo();
		info.session = session;
		info.sessionId = session.getId();
		info.account = account;
		info.ip = ip == null ? "" : ip;
		info.userAgent = ua == null ? "" : (ua.length() > 160 ? ua.substring(0, 160) : ua);
		info.loginAt = System.currentTimeMillis();
		info.lastSeen = info.loginAt;
		SESSIONS.put(info.sessionId, info);
	}

	public static void touch(final HttpSession session) {
		if (session == null) {
			return;
		}
		SessionInfo info = SESSIONS.get(session.getId());
		if (info != null) {
			info.lastSeen = System.currentTimeMillis();
		}
	}

	public static void remove(final String sessionId) {
		if (sessionId != null) {
			SESSIONS.remove(sessionId);
		}
	}

	public static void removeBySession(final HttpSession session) {
		if (session != null) {
			remove(session.getId());
		}
	}

	/**
	 * 在线会话列表（按登录时间倒序）；会自动剔除已失效会话。
	 */
	public static List<Map<String, Object>> list() {
		List<Map<String, Object>> out = new ArrayList<>();
		List<String> dead = new ArrayList<>();
		for (SessionInfo info : SESSIONS.values()) {
			String acc;
			try {
				Object o = info.session.getAttribute("ACCOUNT");
				acc = o == null ? null : String.valueOf(o);
			} catch (Exception e) {
				acc = null;
			}
			if (acc == null) {
				dead.add(info.sessionId);
				continue;
			}
			Map<String, Object> m = new LinkedHashMap<>();
			m.put("sessionId", info.sessionId);
			m.put("account", acc);
			m.put("ip", info.ip);
			m.put("loginAt", info.loginAt);
			m.put("lastSeen", info.lastSeen);
			m.put("userAgent", info.userAgent);
			m.put("current", false);
			out.add(m);
		}
		for (String d : dead) {
			SESSIONS.remove(d);
		}
		out.sort((a, b) -> Long.compare(((Number) b.get("loginAt")).longValue(),
				((Number) a.get("loginAt")).longValue()));
		return out;
	}

	public static boolean kick(final String sessionId) {
		if (sessionId == null) {
			return false;
		}
		SessionInfo info = SESSIONS.remove(sessionId);
		if (info == null) {
			return false;
		}
		try {
			info.session.invalidate();
		} catch (Exception ignored) {
		}
		return true;
	}

	public static int kickAccount(final String account, final String exceptSessionId) {
		int n = 0;
		if (account == null) {
			return 0;
		}
		for (SessionInfo info : new ArrayList<>(SESSIONS.values())) {
			if (account.equalsIgnoreCase(info.account) && !info.sessionId.equals(exceptSessionId)) {
				if (kick(info.sessionId)) {
					n++;
				}
			}
		}
		return n;
	}

	public static int kickAllExcept(final String exceptSessionId) {
		int n = 0;
		for (SessionInfo info : new ArrayList<>(SESSIONS.values())) {
			if (!info.sessionId.equals(exceptSessionId) && kick(info.sessionId)) {
				n++;
			}
		}
		return n;
	}
}
