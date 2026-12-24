package kohgylw.kiftd.server.util;

import java.util.*;

import kohgylw.kiftd.printer.*;
import kohgylw.kiftd.server.enumeration.*;
import kohgylw.kiftd.server.model.Folder;
import kohgylw.kiftd.server.pojo.*;
import java.io.*;
import java.nio.file.Path;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.text.SimpleDateFormat;
import java.nio.charset.StandardCharsets;
import java.nio.file.StandardWatchEventKinds;
import java.nio.file.WatchEvent;
import java.nio.file.WatchKey;
import java.nio.file.WatchService;
import java.sql.Connection;
import java.sql.DriverManager;

/**
 * 
 * <h2>kiftd配置解析器</h2>
 * <p>
 * 该工具负责读取并解析配置文件，并将结果随时提供给kiftd服务器业务逻辑以完成相应功能（例如用户认证、权限判定、配置启动端口等）。
 * </p>
 * 
 * @author 青阳龙野(kohgylw)
 * @version 1.0
 */
public class ConfigureReader {

	public static final int INVALID_DOWNLOAD_ZIP_SETTING = 15;
	private static ConfigureReader cr;// 自体实体
	private KiftdProperties serverp;// 配置设置
	private volatile KiftdProperties accountp;// 账户设置
	private int propertiesStatus;// 当前配置检查结果
	private String path;// 程序主目录路径
	private String fileSystemPath;// 主文件系统路径
	private String confdir;// 设置文件夹路径
	private String mustLogin;// 必须登录
	private int port;// 端口号
	private String log;// 日志等级
	private String vc;// 验证码类型
	private String FSPath;// 主文件系统路径（设置的原始值）
	private List<ExtendStores> extendStores;// 扩展存储区路径列表
	private int bufferSize;// 缓存大小（byte）
	private String fileBlockPath;// 文件块存储路径（位于文件系统中）
	private String fileNodePath;// 文件节点存储路径（位于文件系统中）
	private String TFPath;
	private String dbURL;
	private String dbDriver;
	private String dbUser;
	private String dbPwd;
	private boolean allowChangePassword;// 是否允许用户修改密码
	private boolean openFileChain;// 是否开启永久外部链接
	private boolean allowSignUp;// 是否允许自由注册新账户（高级）
	private String signUpAuth;// 注册新账户的权限标识符（高级）
	private String signUpGroup;// 注册新账户的组标识符（高级）
	private final String ACCOUNT_PROPERTIES_FILE = "account.properties";
	private final String SERVER_PROPERTIES_FILE = "server.properties";
	private final int DEFAULT_BUFFER_SIZE = 1048576;
	private final int DEFAULT_PORT = 8080;
	private final String DEFAULT_LOG_LEVEL = "E";
	private final String DEFAULT_VC_LEVEL = "STANDARD";
	private final String DEFAULT_MUST_LOGIN = "O";
	private final String DEFAULT_FILE_SYSTEM_PATH;
	private final String DEFAULT_FILE_SYSTEM_PATH_SETTING = "DEFAULT";
	private final String DEFAULT_ACCOUNT_ID = "admin";
	private final String DEFAULT_ACCOUNT_PWD = "000000";
	private final String DEFAULT_ACCOUNT_AUTH = "cudrm";
	private final String DEFAULT_AUTH_OVERALL = "l";
	private final String DEFAULT_PASSWORD_CHANGE_SETTING = "N";
	private final String DEFAULT_FILE_CHAIN_SETTING = "CLOSE";
	public static final int INVALID_PORT = 1;// 端口无效
	public static final int INVALID_LOG = 2;// 日志设置无效
	public static final int INVALID_FILE_SYSTEM_PATH = 3;
	public static final int INVALID_BUFFER_SIZE = 4;
	public static final int CANT_CREATE_FILE_BLOCK_PATH = 5;
	public static final int CANT_CREATE_FILE_NODE_PATH = 6;
	public static final int CANT_CREATE_TF_PATH = 7;
	public static final int CANT_CONNECT_DB = 8;
	public static final int HTTPS_SETTING_ERROR = 9;
	public static final int INVALID_VC = 10;
	public static final int INVALID_CHANGE_PASSWORD_SETTING = 11;
	public static final int INVALID_FILE_CHAIN_SETTING = 12;
	public static final int INVALID_IP_XFF_SETTING = 13;
	public static final int INVALID_FFMPEG_SETTING = 14;
	public static final int INVALID_MUST_LOGIN_SETTING = 15;
	public static final int INVALID_WEBDAV_SETTING = 16;
	public static final int INVALID_RECYCLE_BIN_PATH = 17;
	public static final int LEGAL_PROPERTIES = 0;
	private static Thread accountPropertiesUpdateDaemonThread;
	private String timeZone;
	private boolean openHttps;
	private String httpsKeyFile;
	private String httpsKeyType;
	private String httpsKeyPass;
	private int httpsPort;
	private Set<String> ipRoster;// 需要检查的IP列表
	private boolean ipAllowOrBanned;// IP规则为允许还是禁止，若为允许则是false，否则应为true
	private boolean enableIPRule;// 是否启用IP规则检查
	private boolean ipXFFAnalysis = true;// 是否启用XFF解析
	private boolean enableFFMPEG = true;// 是否启用视频播放的在线解码功能
	private boolean enableDownloadByZip = true;// 是否启用“打包下载”功能
	private boolean enableWebDAV = true;// 是否启用WebDAV功能
	private String recycleBinPath;// 删除留档路径

	private static final int MAX_EXTENDSTORES_NUM = 255;// 扩展存储区最大数目
	private final static String DEFAULT_IMPORT_ACCOUNT = "SYS_IN";// 默认的导入账户
	private static final String[] SYS_ACCOUNTS = { DEFAULT_IMPORT_ACCOUNT, "Anonymous", "匿名用户" };// 一些系统的特殊账户

	// ===== 站点外观与注册体系扩展配置（持久化于 conf/server.properties） =====
	public static final String DEFAULT_SITE_TITLE = "青阳网络文件传输系统";
	public static final String DEFAULT_SITE_SUBTITLE = "KIFT";
	public static final String DEFAULT_SITE_ACCENT = "#2563eb";
	public static final String DEFAULT_SIGNUP_MODE = "CLOSE";
	private String siteTitle;
	private String siteSubtitle;
	private String siteBackground;
	private String siteAccent;
	private String siteAnnouncement;
	private String siteFooter;
	private String siteLoginText;
	private List<String> siteBackgrounds = new ArrayList<>();
	private String signupMode;
	private String signupInviteCode;
	private String signupDefaultAuth;
	private String signupDefaultGroup;
	private int passwordMinLength;
	private int recycleRetentionDays = 7;// 网页回收站保留天数（0 表示关闭回收站）
	// 已生效（运行时）的、需要重启才能更换的配置快照，用于提示“已保存，待重启生效”
	private Map<String, String> activeRestartSnapshot = new LinkedHashMap<>();
	// 账户配置读写的统一锁对象与“本进程最近一次保存时间”，避免监听器重载与内存写入相互覆盖
	private final Object accountLock = new Object();
	private volatile long lastSelfSaveAt = 0L;

	private ConfigureReader() {
		this.propertiesStatus = -1;
		this.path = System.getProperty("user.dir");// 开发环境下使用项目工程路径
		String classPath = System.getProperty("java.class.path");
		if (classPath.indexOf(File.pathSeparator) < 0) {
			File f = new File(classPath);
			classPath = f.getAbsolutePath();
			if (classPath.endsWith(".jar")) {
				this.path = classPath.substring(0, classPath.lastIndexOf(File.separator));// 使用环境下使用程序主目录
			}
		}
		this.DEFAULT_FILE_SYSTEM_PATH = this.path + File.separator + "filesystem" + File.separator;
		this.confdir = this.path + File.separator + "conf" + File.separator;
		this.serverp = new KiftdProperties();
		this.accountp = new KiftdProperties();
		extendStores = new ArrayList<>();
		ipRoster = new TreeSet<>();
		final File serverProp = new File(this.confdir + SERVER_PROPERTIES_FILE);
		if (!serverProp.isFile()) {
			Printer.instance.print("服务器配置文件不存在，需要初始化服务器配置。");
			this.createDefaultServerPropertiesFile();
		}
		final File accountProp = new File(this.confdir + ACCOUNT_PROPERTIES_FILE);
		if (!accountProp.isFile()) {
			Printer.instance.print("用户账户配置文件不存在，需要初始化账户配置。");
			this.createDefaultAccountPropertiesFile();
		}
		try {
			Printer.instance.print("正在载入配置文件...");
			final FileInputStream serverPropIn = new FileInputStream(serverProp);
			this.serverp.load(serverPropIn);
			final FileInputStream accountPropIn = new FileInputStream(accountProp);
			this.accountp.load(accountPropIn);
			initIPRules();
			initSignUpRules();
			Printer.instance.print("配置文件载入完毕。正在检查配置...");
			this.propertiesStatus = this.testServerPropertiesAndEffect();
			if (this.propertiesStatus == LEGAL_PROPERTIES) {
				Printer.instance.print("准备就绪。");
				startAccountRealTimeUpdateListener();
			}
		} catch (Exception e) {
			Printer.instance.print("错误：无法加载一个或多个配置文件（位于" + this.confdir + "路径下），请尝试删除旧的配置文件并重新启动本应用或查看安装路径的权限（必须可读写）。");
		}
	}

	public static ConfigureReader instance() {
		if (ConfigureReader.cr == null) {
			ConfigureReader.cr = new ConfigureReader();
		}
		return ConfigureReader.cr;
	}

	public boolean foundAccount(final String account) {
		// 如果是匿名账户，那么永远不存在
		if (account == null) {
			return false;
		}
		// 一些系统内置的特殊账户名直接认为已经存在（避免新账户注册为这种账户）
		for (String sysAccount : SYS_ACCOUNTS) {
			if (sysAccount.equalsIgnoreCase(account)) {
				return true;
			}
		}
		// 被设置为导入账户的值也直接认为已经存在（理由同上）
		if (getImportAccount().equalsIgnoreCase(account)) {
			return true;
		}
		return findAccountKey(account) != null;
	}

	/**
	 * 以不区分大小写的方式查找配置文件中已存在的账户名（返回配置文件中的原始写法）。
	 */
	public String findAccountKey(final String account) {
		if (account == null || account.length() == 0) {
			return null;
		}
		if (this.accountp.getProperty(account + ".pwd") != null) {
			return account;
		}
		final String lower = account.toLowerCase(Locale.ROOT);
		for (String key : this.accountp.stringPropertieNames()) {
			if (key.endsWith(".pwd")) {
				String name = key.substring(0, key.length() - 4);
				if (name.toLowerCase(Locale.ROOT).equals(lower)) {
					return name;
				}
			}
		}
		return null;
	}

	public boolean checkAccountPwd(final String account, final String pwd) {
		final String key = findAccountKey(account);
		if (key == null) {
			return false;
		}
		final String apwd = this.accountp.getProperty(key + ".pwd");
		if (!PasswordUtil.verify(pwd, apwd)) {
			return false;
		}
		// 历史明文密码校验通过后自动升级为加盐散列
		if (apwd != null && !PasswordUtil.isHashed(apwd)) {
			try {
				synchronized (accountLock) {
					this.accountp.setProperty(key + ".pwd", PasswordUtil.hash(pwd));
					saveAccountProperties();
				}
			} catch (Exception e) {
				Printer.instance.print("警告：账户密码散列升级失败，将在下次登录时重试。");
			}
		}
		return true;
	}

	/**
	 * 判断账户是否处于可用状态（active）。历史账户未配置状态时视为 active。
	 */
	public boolean isAccountActive(final String account) {
		final String key = findAccountKey(account);
		if (key == null) {
			return false;
		}
		String status = this.accountp.getProperty(key + ".status");
		return status == null || status.length() == 0 || "active".equalsIgnoreCase(status);
	}

	/**
	 * 获取账户状态：active / pending / disabled。
	 */
	public String getAccountStatus(final String account) {
		final String key = findAccountKey(account);
		if (key == null) {
			return "notfound";
		}
		String status = this.accountp.getProperty(key + ".status");
		return status == null || status.length() == 0 ? "active" : status.toLowerCase(Locale.ROOT);
	}

	/**
	 * 判断是否为超级管理员（privilege=S、role=admin 或内置 admin 账户）。
	 */
	public boolean isSuperAdmin(final String account) {
		if (account == null) {
			return false;
		}
		final String key = findAccountKey(account);
		if (key == null) {
			return false;
		}
		if (DEFAULT_ACCOUNT_ID.equals(key)) {
			return true;
		}
		return "S".equals(this.accountp.getProperty(key + ".privilege"))
				|| "admin".equalsIgnoreCase(this.accountp.getProperty(key + ".role"));
	}

	/**
	 * 获取账户信息（不含密码散列），供管理端展示。
	 */
	public Map<String, Object> getAccountInfo(final String account) {
		final String key = findAccountKey(account);
		if (key == null) {
			return null;
		}
		Map<String, Object> info = new LinkedHashMap<>();
		info.put("account", key);
		info.put("role", isSuperAdmin(key) ? "admin" : getAccountProperty(key, "role", "user"));
		info.put("status", getAccountStatus(key));
		info.put("auth", isSuperAdmin(key) ? "cudrml" : getAccountProperty(key, "auth", ""));
		info.put("group", getAccountProperty(key, "group", ""));
		info.put("nickname", getAccountProperty(key, "nickname", ""));
		info.put("email", getAccountProperty(key, "email", ""));
		info.put("maxSize", getAccountProperty(key, "maxSize", ""));
		info.put("maxRate", getAccountProperty(key, "maxRate", ""));
		info.put("quota", getAccountProperty(key, "quota", ""));
		info.put("mustChangePwd", "true".equalsIgnoreCase(getAccountProperty(key, "mustChangePwd", "false")));
		info.put("createdAt", getAccountProperty(key, "createdAt", ""));
		info.put("lastLoginAt", getAccountProperty(key, "lastLoginAt", ""));
		info.put("lastLoginIp", getAccountProperty(key, "lastLoginIp", ""));
		return info;
	}

	private String getAccountProperty(final String key, final String name, final String defaultValue) {
		String v = this.accountp.getProperty(key + "." + name);
		return v == null ? defaultValue : v;
	}

	/**
	 * 列出全部账户（按账户名排序，不含系统内置账户）。
	 */
	public List<Map<String, Object>> listAccounts() {
		List<Map<String, Object>> list = new ArrayList<>();
		for (String key : this.accountp.stringPropertieNames()) {
			if (!key.endsWith(".pwd")) {
				continue;
			}
			String name = key.substring(0, key.length() - 4);
			if (isSysAccount(name)) {
				continue;
			}
			Map<String, Object> info = getAccountInfo(name);
			if (info != null) {
				list.add(info);
			}
		}
		list.sort((a, b) -> String.valueOf(a.get("account")).compareToIgnoreCase(String.valueOf(b.get("account"))));
		return list;
	}

	private boolean isSysAccount(final String name) {
		for (String s : SYS_ACCOUNTS) {
			if (s.equalsIgnoreCase(name)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * 将账户配置安全写入 account.properties（临时文件 + 原子替换）。
	 */
	public void saveAccountProperties() throws Exception {
		File target = new File(this.confdir + ACCOUNT_PROPERTIES_FILE);
		File tmp = new File(this.confdir + ACCOUNT_PROPERTIES_FILE + ".tmp");
		synchronized (accountLock) {
			try (FileOutputStream out = new FileOutputStream(tmp)) {
				this.accountp.store(out, "<This is the kiftd account setting file. >");
			}
			Exception last = null;
			for (int attempt = 0; attempt < 10; attempt++) {
				try {
					try {
						Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING,
								StandardCopyOption.ATOMIC_MOVE);
					} catch (Exception atomicEx) {
						Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
					}
					lastSelfSaveAt = System.currentTimeMillis();
					return;
				} catch (Exception moveEx) {
					last = moveEx;
					try {
						Thread.sleep(25L * (attempt + 1));
					} catch (InterruptedException ie) {
						Thread.currentThread().interrupt();
						break;
					}
				}
			}
			// 最终退路：直接覆盖写入（仍在 accountp 锁内，避免与其他写入交错）
			try (FileOutputStream direct = new FileOutputStream(target)) {
				this.accountp.store(direct, "<This is the kiftd account setting file. >");
				lastSelfSaveAt = System.currentTimeMillis();
			} catch (Exception directEx) {
				throw last != null ? last : directEx;
			} finally {
				if (tmp.exists()) {
					tmp.delete();
				}
			}
		}
	}

	/**
	 * 管理端保存账户：新建或更新。role=admin 时自动授予超级权限。
	 * 返回 null 表示成功，否则返回错误码。
	 */
	public String saveAccountByAdmin(final String account, final String pwd, final String role, final String status,
			final String auth, final String group, final String nickname, final String email) {
		if (account == null) {
			return "invalidaccount";
		}
		final String name = account.trim();
		if (!name.matches("[A-Za-z0-9_][A-Za-z0-9_.-]{2,23}")) {
			return "invalidaccount";
		}
		String existingKey = findAccountKey(name);
		boolean creating = existingKey == null;
		if (creating) {
			if (isSysAccount(name) || getImportAccount().equalsIgnoreCase(name)) {
				return "illegalaccount";
			}
			if (pwd == null || !isValidNewPassword(pwd)) {
				return "invalidpwd";
			}
		} else {
			if (isSysAccount(existingKey)) {
				return "illegalaccount";
			}
			if (pwd != null && pwd.length() > 0 && !isValidNewPassword(pwd)) {
				return "invalidpwd";
			}
		}
		final String key = creating ? name : existingKey;
		String r = role == null || role.trim().isEmpty() ? "user" : role.trim().toLowerCase(Locale.ROOT);
		if (!r.equals("admin") && !r.equals("user") && !r.equals("guest")) {
			r = "user";
		}
		String st = status == null || status.trim().isEmpty() ? "active" : status.trim().toLowerCase(Locale.ROOT);
		if (!st.equals("active") && !st.equals("pending") && !st.equals("disabled")) {
			st = "active";
		}
		String cleanAuth = sanitizeAuth(auth);
		if (cleanAuth.isEmpty()) {
			cleanAuth = r.equals("guest") ? "l" : "lcudrm";
		}
		if (r.equals("admin")) {
			cleanAuth = "cudrml";
		}
		synchronized (accountLock) {
			if (creating) {
				this.accountp.setProperty(key + ".pwd", PasswordUtil.hash(pwd));
				this.accountp.setProperty(key + ".pwdChangedAt", String.valueOf(System.currentTimeMillis()));
				this.accountp.setProperty(key + ".role", r);
				this.accountp.setProperty(key + ".status", st);
				this.accountp.setProperty(key + ".auth", cleanAuth);
				if (group != null && !group.trim().isEmpty()) {
					this.accountp.setProperty(key + ".group", group.trim());
				}
				if (nickname != null && !nickname.trim().isEmpty()) {
					this.accountp.setProperty(key + ".nickname", nickname.trim());
				}
				if (email != null && !email.trim().isEmpty()) {
					this.accountp.setProperty(key + ".email", email.trim());
				}
				this.accountp.setProperty(key + ".createdAt", new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date()));
				if (r.equals("admin")) {
					this.accountp.setProperty(key + ".privilege", "S");
				}
			} else {
				if (pwd != null && pwd.length() > 0) {
					this.accountp.setProperty(key + ".pwd", PasswordUtil.hash(pwd));
					this.accountp.setProperty(key + ".pwdChangedAt", String.valueOf(System.currentTimeMillis()));
					this.accountp.removeProperty(key + ".mustChangePwd");
				}
				this.accountp.setProperty(key + ".role", r);
				this.accountp.setProperty(key + ".status", st);
				this.accountp.setProperty(key + ".auth", cleanAuth);
				if (group != null) {
					if (group.trim().isEmpty()) {
						this.accountp.removeProperty(key + ".group");
					} else {
						this.accountp.setProperty(key + ".group", group.trim());
					}
				}
				if (nickname != null) {
					if (nickname.trim().isEmpty()) {
						this.accountp.removeProperty(key + ".nickname");
					} else {
						this.accountp.setProperty(key + ".nickname", nickname.trim());
					}
				}
				if (email != null) {
					if (email.trim().isEmpty()) {
						this.accountp.removeProperty(key + ".email");
					} else {
						this.accountp.setProperty(key + ".email", email.trim());
					}
				}
				if (r.equals("admin")) {
					this.accountp.setProperty(key + ".privilege", "S");
				} else if ("S".equals(this.accountp.getProperty(key + ".privilege"))) {
					this.accountp.removeProperty(key + ".privilege");
				}
			}
			try {
				saveAccountProperties();
			} catch (Exception e) {
				return "savefailed";
			}
		}
		return null;
	}

	/**
	 * 管理端删除账户（连同其权限/资料配置）。
	 */
	public boolean deleteAccountByAdmin(final String account) {
		final String key = findAccountKey(account);
		if (key == null || isSysAccount(key) || DEFAULT_ACCOUNT_ID.equalsIgnoreCase(key)) {
			return false;
		}
		synchronized (accountLock) {
			List<String> toRemove = new ArrayList<>();
			for (String prop : this.accountp.stringPropertieNames()) {
				if (prop.startsWith(key + ".")) {
					toRemove.add(prop);
				}
			}
			for (String prop : toRemove) {
				this.accountp.removeProperty(prop);
			}
			try {
				saveAccountProperties();
				return true;
			} catch (Exception e) {
				return false;
			}
		}
	}

	/**
	 * 记录登录成功信息。
	 */
	public void recordLoginSuccess(final String account, final String ip) {
		final String key = findAccountKey(account);
		if (key == null) {
			return;
		}
		try {
			synchronized (accountLock) {
				this.accountp.setProperty(key + ".lastLoginAt", new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date()));
				if (ip != null) {
					this.accountp.setProperty(key + ".lastLoginIp", ip);
				}
				saveAccountProperties();
			}
		} catch (Exception e) {
			// 登录记录失败不影响登录
		}
	}

	/**
	 * 过滤权限标识，仅保留 c/u/d/r/l/m。
	 */
	public static String sanitizeAuth(String auth) {
		if (auth == null) {
			return "";
		}
		StringBuilder sb = new StringBuilder();
		for (char c : "cudrml".toCharArray()) {
			if (auth.indexOf(c) >= 0) {
				sb.append(c);
			}
		}
		return sb.toString();
	}

	/**
	 * 新密码合法性：最小长度可配置、最长 64、仅 ISO-8859-1 可编码字符。
	 */
	public boolean isValidNewPassword(final String pwd) {
		if (pwd == null) {
			return false;
		}
		int min = getPasswordMinLength();
		if (pwd.length() < min || pwd.length() > 64) {
			return false;
		}
		for (int i = 0; i < pwd.length(); i++) {
			if (pwd.charAt(i) > 0xFF) {
				return false;
			}
		}
		// 不允许全为同一字符
		boolean allSame = true;
		for (int i = 1; i < pwd.length(); i++) {
			if (pwd.charAt(i) != pwd.charAt(0)) {
				allSame = false;
				break;
			}
		}
		if (!allSame && isPasswordComplexRequired()) {
			boolean up = false, low = false, dig = false;
			for (int i = 0; i < pwd.length(); i++) {
				char ch = pwd.charAt(i);
				if (ch >= 'A' && ch <= 'Z') up = true;
				else if (ch >= 'a' && ch <= 'z') low = true;
				else if (ch >= '0' && ch <= '9') dig = true;
			}
			if (!(up && low && dig)) {
				return false;
			}
		}
		return !allSame;
	}

	/**
	 * 
	 * <h2>操作权限判别方法</h2>
	 * <p>
	 * 该方法用于判断账户是否具备执行指定操作的权限，若具备则返回true，否则返回false。在每一个用户操作执行前，均应先使用本方法进行判别。
	 * </p>
	 * 
	 * @author 青阳龙野(kohgylw)
	 * @param account java.lang.String 账户的ID，如果是匿名访问可传入null
	 * @param auth    kohgylw.kiftd.server.enumeration.AccountAuth
	 *                要判断的操作类型，使用枚举类中定义的各种操作作为参数传入
	 * @param folders 该操作所发生的文件夹序列，其中应包含该操作对应的文件夹和其所有上级文件夹的ID
	 * @return boolean 是否具备该操作的权限，若具备返回true，否则返回false
	 */
	public boolean authorized(final String account, final AccountAuth auth, List<String> folders) {
		if (hasSuperAuth(account)) {
			return true;// 对于具备超级权限的账户，判定其在任何文件夹内具备任何权限
		}
		if (account != null && account.length() > 0) {
			final StringBuffer auths = new StringBuffer();
			for (String id : folders) {
				String addedAuth = accountp.getProperty(account + ".auth." + id);
				if (addedAuth != null) {
					auths.append(addedAuth);
				}
			}
			final String accauth = this.accountp.getProperty(account + ".auth");
			final String overall = this.accountp.getProperty("authOverall");
			if (accauth != null) {
				auths.append(accauth);
			}
			if (overall != null) {
				auths.append(overall);
			}
			switch (auth) {
			case CREATE_NEW_FOLDER: {
				return auths.indexOf("c") >= 0;
			}
			case UPLOAD_FILES: {
				return auths.indexOf("u") >= 0;
			}
			case DELETE_FILE_OR_FOLDER: {
				return auths.indexOf("d") >= 0;
			}
			case RENAME_FILE_OR_FOLDER: {
				return auths.indexOf("r") >= 0;
			}
			case DOWNLOAD_FILES: {
				return auths.indexOf("l") >= 0;
			}
			case MOVE_FILES: {
				return auths.indexOf("m") >= 0;
			}
			default: {
				return false;
			}
			}
		} else {
			final String overall2 = this.accountp.getProperty("authOverall");
			if (overall2 == null) {
				return false;
			}
			switch (auth) {
			case CREATE_NEW_FOLDER: {
				return overall2.indexOf("c") >= 0;
			}
			case UPLOAD_FILES: {
				return overall2.indexOf("u") >= 0;
			}
			case DELETE_FILE_OR_FOLDER: {
				return overall2.indexOf("d") >= 0;
			}
			case RENAME_FILE_OR_FOLDER: {
				return overall2.indexOf("r") >= 0;
			}
			case DOWNLOAD_FILES: {
				return overall2.indexOf("l") >= 0;
			}
			case MOVE_FILES: {
				return overall2.indexOf("m") >= 0;
			}
			default: {
				return false;
			}
			}
		}
	}

	public int getBuffSize() {
		return this.bufferSize;
	}

	public String getInitBuffSize() {
		if (this.serverp != null && serverp.getProperty("buff.size") != null) {
			return serverp.getProperty("buff.size");
		} else {
			return DEFAULT_BUFFER_SIZE + "";
		}
	}

	public boolean inspectLogLevel(final LogLevel l) {
		int o = 0;
		int m = 0;
		if (l == null) {
			return false;
		}
		switch (l) {
		case None: {
			m = 0;
			break;
		}
		case Runtime_Exception: {
			m = 1;
		}
		case Event: {
			m = 2;
			break;
		}
		default: {
			m = 0;
			break;
		}
		}
		if (this.log == null) {
			this.log = "";
		}
		final String log = this.log;
		switch (log) {
		case "N": {
			o = 0;
			break;
		}
		case "R": {
			o = 1;
			break;
		}
		case "E": {
			o = 2;
			break;
		}
		default: {
			o = 1;
			break;
		}
		}
		return o >= m;
	}

	public boolean mustLogin() {
		return this.mustLogin != null && this.mustLogin.equals("N");
	}

	public String getFileSystemPath() {
		return this.fileSystemPath;
	}

	public String getInitFileSystemPath() {
		if (this.serverp != null && serverp.getProperty("FS.path") != null) {
			return serverp.getProperty("FS.path").equals("DEFAULT") ? DEFAULT_FILE_SYSTEM_PATH
					: serverp.getProperty("FS.path");
		} else {
			return DEFAULT_FILE_SYSTEM_PATH;
		}
	}

	public String getFileBlockPath() {
		return this.fileBlockPath;
	}

	/**
	 * 
	 * <h2>获取全部扩展存储区</h2>
	 * <p>
	 * 得到全部扩展存储区列表，以便进行文件块的存取操作。
	 * </p>
	 * 
	 * @author 青阳龙野(kohgylw)
	 * @return java.util.List<kohgylw.kiftd.server.pojo.ExtendStores> 所有扩展存储区对象的列表
	 */
	public List<ExtendStores> getExtendStores() {
		return extendStores;
	}

	public String getFileNodePath() {
		return this.fileNodePath;
	}

	public String getTemporaryfilePath() {
		return this.TFPath;
	}

	public String getPath() {
		return this.path;
	}

	public LogLevel getLogLevel() {
		if (this.log == null) {
			this.log = "";
		}
		final String log = this.log;
		switch (log) {
		case "N": {
			return LogLevel.None;
		}
		case "R": {
			return LogLevel.Runtime_Exception;
		}
		case "E": {
			return LogLevel.Event;
		}
		default: {
			return null;
		}
		}
	}

	public LogLevel getInitLogLevel() {
		if (serverp != null && serverp.getProperty("log") != null) {
			switch (serverp.getProperty("log")) {
			case "N": {
				return LogLevel.None;
			}
			case "R": {
				return LogLevel.Runtime_Exception;
			}
			case "E": {
				return LogLevel.Event;
			}
			default:
				return LogLevel.Event;
			}
		} else {
			return LogLevel.Event;
		}
	}

	/**
	 * 
	 * <h2>获得验证码等级</h2>
	 * <p>
	 * 返回设置的验证码等级枚举类（kohgylw.kiftd.server.enumeration.VCLevel），包括：关闭（CLOSE）、简单（Simplified）、标准（Standard）
	 * </p>
	 * 
	 * @author 青阳龙野(kohgylw)
	 * @return kohgylw.kiftd.server.enumeration.VCLevel 验证码等级
	 */
	public VCLevel getVCLevel() {
		if (this.vc == null) {
			this.vc = "";
		}
		final String vc = this.vc;
		switch (vc) {
		case "STANDARD": {
			return VCLevel.Standard;
		}
		case "SIMP": {
			return VCLevel.Simplified;
		}
		case "CLOSE": {
			return VCLevel.Close;
		}
		default: {
			return null;
		}
		}
	}

	public VCLevel getInitVCLevel() {
		if (serverp != null && serverp.getProperty("VC.level") != null) {
			switch (serverp.getProperty("VC.level")) {
			case "STANDARD":
				return VCLevel.Standard;
			case "SIMP":
				return VCLevel.Simplified;
			case "CLOSE":
				return VCLevel.Close;
			default:
				return VCLevel.Standard;
			}
		} else {
			return VCLevel.Standard;
		}
	}

	public int getPort() {
		return this.port;
	}

	public String getInitPort() {
		if (this.serverp != null && serverp.getProperty("port") != null) {
			return serverp.getProperty("port");
		} else {
			return DEFAULT_PORT + "";
		}
	}

	public int getPropertiesStatus() {
		return this.propertiesStatus;
	}

	/**
	 * 
	 * <h2>重新检查各项设置</h2>
	 * <p>
	 * 在服务器启动前再次检查各设置，实现某些设置的“即插即用”。
	 * </p>
	 * 
	 * @author 青阳龙野(kohgylw)
	 */
	public void reTestServerPropertiesAndEffect() {
		this.propertiesStatus = testServerPropertiesAndEffect();
	}

	/**
	 * 兼容桌面设置窗口的更新入口：统一走 {@link #updateServerSettings(Map, List)} 的校验与持久化流程，
	 * 避免原实现“先改内存、后校验”的毛病。
	 */
	public boolean doUpdate(final ServerSetting ss) {
		if (ss == null) {
			return false;
		}
		Printer.instance.print("正在更新服务器配置...");
		Map<String, String> values = new LinkedHashMap<>();
		values.put("mustLogin", ss.isMustLogin() ? "N" : "O");
		values.put("buff.size", String.valueOf(ss.getBuffSize()));
		values.put("password.change", ss.isAllowChangePassword() ? "Y" : "N");
		values.put("openFileChain", ss.isOpenFileChain() ? "OPEN" : "CLOSE");
		if (ss.getLog() != null) {
			values.put("log", ss.getLog() == LogLevel.Event ? "E"
					: (ss.getLog() == LogLevel.Runtime_Exception ? "R" : "N"));
		}
		if (ss.getVc() != null) {
			values.put("VC.level", ss.getVc() == VCLevel.Standard ? "STANDARD"
					: (ss.getVc() == VCLevel.Simplified ? "SIMP" : "CLOSE"));
		}
		if (ss.getPort() <= 0) {
			return false;
		}
		values.put("port", String.valueOf(ss.getPort()));
		if (ss.getFsPath() != null && !ss.getFsPath().trim().isEmpty()) {
			values.put("FS.path", ss.getFsPath());
		}
		List<String> extendPaths = new ArrayList<>();
		if (ss.getExtendStores() != null) {
			for (ExtendStores es : ss.getExtendStores()) {
				if (es != null && es.getPath() != null) {
					extendPaths.add(es.getPath().getAbsolutePath());
				}
			}
		}
		String err = updateServerSettings(values, extendPaths);
		if (err != null) {
			Printer.instance.print("错误：更新服务器设置失败（" + err + "）。");
			return false;
		}
		Map<String, String> siteValues = new LinkedHashMap<>();
		if (ss.getSiteTitle() != null) siteValues.put("site.title", ss.getSiteTitle());
		if (ss.getSiteSubtitle() != null) siteValues.put("site.subtitle", ss.getSiteSubtitle());
		if (ss.getSiteBackground() != null) siteValues.put("site.background", ss.getSiteBackground());
		if (ss.getSiteAccent() != null) siteValues.put("site.accent", ss.getSiteAccent());
		if (ss.getSiteAnnouncement() != null) siteValues.put("site.announcement", ss.getSiteAnnouncement());
		if (ss.getSiteFooter() != null) siteValues.put("site.footer", ss.getSiteFooter());
		if (ss.getSignupMode() != null) siteValues.put("signup.mode", ss.getSignupMode());
		if (ss.getSignupInviteCode() != null) siteValues.put("signup.invite", ss.getSignupInviteCode());
		if (ss.getSignupAuth() != null) siteValues.put("signup.auth", ss.getSignupAuth());
		if (!siteValues.isEmpty() && !updateSiteConfig(siteValues)) {
			Printer.instance.print("错误：更新站点外观/注册策略失败。");
			return false;
		}
		Printer.instance.print("配置更新完毕，准备就绪。");
		return true;
	}

	/**
	 * 将页面/窗口传入的展示字段映射为 server.properties 的配置键集合。
	 * 返回的错误码为 null 表示成功。
	 */
	public String updateServerSettingsFromForm(final Map<String, String> form, final String extendPathsRaw) {
		if (form == null) {
			return "invalidrequest";
		}
		Map<String, String> values = new LinkedHashMap<>();
		if (form.get("port") != null) values.put("port", form.get("port"));
		if (form.get("mustLogin") != null) values.put("mustLogin", form.get("mustLogin"));
		if (form.get("vcLevel") != null) values.put("VC.level", form.get("vcLevel"));
		if (form.get("bufferKb") != null) {
			try {
				long kb = Long.parseLong(form.get("bufferKb").trim());
				if (kb <= 0 || kb > 65536L) {
					return "invalidbuffer";
				}
				values.put("buff.size", String.valueOf(kb * 1024L));
			} catch (Exception e) {
				return "invalidbuffer";
			}
		}
		if (form.get("logLevel") != null) values.put("log", form.get("logLevel"));
		if (form.get("allowChangePassword") != null) {
			String v = form.get("allowChangePassword").trim();
			if ("true".equalsIgnoreCase(v) || "Y".equalsIgnoreCase(v) || "1".equals(v)) {
				values.put("password.change", "Y");
			} else if ("false".equalsIgnoreCase(v) || "N".equalsIgnoreCase(v) || "0".equals(v)) {
				values.put("password.change", "N");
			} else {
				return "invalidchangepwd";
			}
		}
		if (form.get("openFileChain") != null) {
			String v = form.get("openFileChain").trim();
			if ("true".equalsIgnoreCase(v) || "OPEN".equalsIgnoreCase(v)) {
				values.put("openFileChain", "OPEN");
			} else if ("false".equalsIgnoreCase(v) || "CLOSE".equalsIgnoreCase(v)) {
				values.put("openFileChain", "CLOSE");
			} else {
				return "invalidfilechain";
			}
		}
		if (form.get("fsPath") != null) values.put("FS.path", form.get("fsPath"));
		if (form.get("httpsEnable") != null) values.put("https.enable", form.get("httpsEnable"));
		if (form.get("httpsPort") != null) values.put("https.port", form.get("httpsPort"));
		if (form.get("httpsKeyPass") != null && form.get("httpsKeyPass").length() > 0) {
			values.put("https.keypass", form.get("httpsKeyPass"));
		}
		if (form.get("ipXff") != null) values.put("IP.xff", form.get("ipXff"));
		if (form.get("videoFfmpeg") != null) values.put("video.ffmpeg", form.get("videoFfmpeg"));
		if (form.get("downloadZip") != null) values.put("download.zip", form.get("downloadZip"));
		if (form.get("webdav") != null) values.put("webdav", form.get("webdav"));
		if (form.get("recycleBin") != null) values.put("recyclebin", form.get("recycleBin"));
		if (form.get("mysqlEnable") != null) values.put("mysql.enable", form.get("mysqlEnable"));
		if (form.get("mysqlUrl") != null) values.put("mysql.url", form.get("mysqlUrl"));
		if (form.get("mysqlUser") != null) values.put("mysql.user", form.get("mysqlUser"));
		if (form.get("mysqlPassword") != null && form.get("mysqlPassword").length() > 0) {
			values.put("mysql.password", form.get("mysqlPassword"));
		}
		if (form.get("mysqlTimezone") != null) values.put("mysql.timezone", form.get("mysqlTimezone"));
		if (form.get("recycleDays") != null) values.put("recycle.days", form.get("recycleDays"));
		if (form.get("passwordRequireComplex") != null) values.put("password.requireComplex", form.get("passwordRequireComplex"));
		if (form.get("passwordExpireDays") != null) values.put("password.expireDays", form.get("passwordExpireDays"));
		List<String> extendPaths = null;
		if (extendPathsRaw != null) {
			extendPaths = new ArrayList<>();
			for (String line : extendPathsRaw.split("\\r?\\n")) {
				String p = line.trim();
				if (p.length() > 0) {
					extendPaths.add(p);
				}
			}
		}
		return updateServerSettings(values, extendPaths);
	}

	private static boolean samePath(String a, String b) {
		if (a == null || b == null) {
			return false;
		}
		return a.equals(b) || (File.separatorChar == '\\' && a.equalsIgnoreCase(b));
	}

	/**
	 * 统一校验并保存服务器设置（端口、登录策略、存储路径、扩展存储区、HTTPS/功能开关/MySQL 等）。
	 * 先完整校验再写入；保存失败时回滚内存配置。动态类设置立即生效，端口/存储路径等重启后生效。
	 *
	 * @param values      配置键值（键使用 server.properties 中的原始键名）
	 * @param extendPaths 扩展存储区路径列表；null 表示保持原设置不变，空列表表示清空全部扩展存储区
	 * @return null 表示成功，否则为错误码
	 */
	public synchronized String updateServerSettings(final Map<String, String> values, final List<String> extendPaths) {
		if (values == null) {
			return "invalidrequest";
		}
		Map<String, String> updates = new LinkedHashMap<>();
		String v;

		if (values.containsKey("port")) {
			try {
				int p = Integer.parseInt(values.get("port").trim());
				if (p < 1 || p > 65535) {
					return "invalidport";
				}
				updates.put("port", String.valueOf(p));
			} catch (Exception e) {
				return "invalidport";
			}
		}
		if (values.containsKey("mustLogin")) {
			String m = values.get("mustLogin").trim();
			if ("N".equals(m) || "true".equalsIgnoreCase(m) || "1".equals(m)) {
				updates.put("mustLogin", "N");
			} else if ("O".equals(m) || "false".equalsIgnoreCase(m) || "0".equals(m)) {
				updates.put("mustLogin", "O");
			} else {
				return "invalidmustlogin";
			}
		}
		if (values.containsKey("VC.level")) {
			String vc = values.get("VC.level").trim().toUpperCase(Locale.ROOT);
			if (!vc.equals("STANDARD") && !vc.equals("SIMP") && !vc.equals("CLOSE")) {
				return "invalidvc";
			}
			updates.put("VC.level", vc);
		}
		if (values.containsKey("buff.size")) {
			try {
				long b = Long.parseLong(values.get("buff.size").trim());
				if (b < 1024L || b > 67108864L) {
					return "invalidbuffer";
				}
				updates.put("buff.size", String.valueOf((int) b));
			} catch (Exception e) {
				return "invalidbuffer";
			}
		}
		if (values.containsKey("log")) {
			String lg = values.get("log").trim().toUpperCase(Locale.ROOT);
			if (!lg.equals("E") && !lg.equals("R") && !lg.equals("N")) {
				return "invalidlog";
			}
			updates.put("log", lg);
		}
		if (values.containsKey("password.change")) {
			v = values.get("password.change").trim().toUpperCase(Locale.ROOT);
			if (!v.equals("Y") && !v.equals("N")) {
				return "invalidchangepwd";
			}
			updates.put("password.change", v);
		}
		if (values.containsKey("openFileChain")) {
			v = values.get("openFileChain").trim().toUpperCase(Locale.ROOT);
			if (!v.equals("OPEN") && !v.equals("CLOSE")) {
				return "invalidfilechain";
			}
			updates.put("openFileChain", v);
		}

		// 主文件系统路径校验（未提供时以当前保存值为准）
		String fsProp = values.containsKey("FS.path") ? values.get("FS.path").trim()
				: this.serverp.getProperty("FS.path", "DEFAULT");
		if (fsProp == null || fsProp.isEmpty()) {
			fsProp = "DEFAULT";
		}
		String normalizedFsProp;
		String effectiveFs;
		if ("DEFAULT".equalsIgnoreCase(fsProp)) {
			normalizedFsProp = "DEFAULT";
			effectiveFs = DEFAULT_FILE_SYSTEM_PATH;
		} else {
			File fsDir = new File(fsProp);
			if (!fsDir.isAbsolute() || !fsDir.isDirectory() || !fsDir.canRead() || !fsDir.canWrite()) {
				return "invalidfspath";
			}
			normalizedFsProp = fsDir.getAbsolutePath();
			effectiveFs = normalizedFsProp.endsWith(File.separator) ? normalizedFsProp
					: normalizedFsProp + File.separator;
		}
		if (values.containsKey("FS.path") || extendPaths != null) {
			List<String> paths = new ArrayList<>();
			if (extendPaths != null) {
				for (String raw : extendPaths) {
					if (raw == null) {
						continue;
					}
					String p = raw.trim();
					if (p.isEmpty()) {
						continue;
					}
					File d = new File(p);
					if (!d.isAbsolute() || !d.isDirectory() || !d.canRead() || !d.canWrite()) {
						return "invalidextend";
					}
					String abs = d.getAbsolutePath();
					for (String existed : paths) {
						if (samePath(existed, abs)) {
							return "invalidextenddup";
						}
					}
					paths.add(abs);
				}
			} else {
				for (ExtendStores es : this.extendStores) {
					paths.add(es.getPath().getAbsolutePath());
				}
			}
			if (paths.size() > MAX_EXTENDSTORES_NUM) {
				return "invalidextendcount";
			}
			String mainCmp = new File(effectiveFs).getAbsolutePath();
			if (!mainCmp.endsWith(File.separator)) {
				mainCmp = mainCmp + File.separator;
			}
			for (String p : paths) {
				String pc = p.endsWith(File.separator) ? p : p + File.separator;
				if (samePath(pc, mainCmp)) {
					return "invalidextendmain";
				}
			}
			if (values.containsKey("FS.path")) {
				updates.put("FS.path", normalizedFsProp);
			}
			if (extendPaths != null) {
				for (int i = 1; i <= MAX_EXTENDSTORES_NUM; i++) {
					updates.put("FS.extend." + i, null);
				}
				for (int i = 0; i < paths.size(); i++) {
					updates.put("FS.extend." + (i + 1), paths.get(i));
				}
			}
		}

		// 高级设置：HTTPS / XFF / 在线解码 / 打包下载 / WebDAV / 回收站 / MySQL
		if (values.containsKey("https.enable")) {
			v = values.get("https.enable").trim().toLowerCase(Locale.ROOT);
			if (!v.equals("true") && !v.equals("false")) {
				return "invalidhttps";
			}
			updates.put("https.enable", v);
		}
		if (values.containsKey("https.port")) {
			try {
				int p = Integer.parseInt(values.get("https.port").trim());
				if (p < 1 || p > 65535) {
					return "invalidhttps";
				}
				updates.put("https.port", String.valueOf(p));
			} catch (Exception e) {
				return "invalidhttps";
			}
		}
		if (values.containsKey("https.keypass")) {
			updates.put("https.keypass", values.get("https.keypass") == null ? "" : values.get("https.keypass"));
		}
		String httpsEnable = updates.containsKey("https.enable") ? updates.get("https.enable")
				: this.serverp.getProperty("https.enable", "false");
		if ("true".equalsIgnoreCase(httpsEnable)) {
			File keyFile = new File(this.path, "https.p12");
			if (!keyFile.isFile()) {
				keyFile = new File(this.path, "https.jks");
				if (!keyFile.isFile()) {
					return "httpscertmissing";
				}
			}
		}
		for (String flagKey : new String[] { "IP.xff", "video.ffmpeg", "download.zip", "webdav" }) {
			if (values.containsKey(flagKey)) {
				String fv = values.get(flagKey).trim().toLowerCase(Locale.ROOT);
				if (!fv.equals("enable") && !fv.equals("disable")) {
					return "invalidflag";
				}
				updates.put(flagKey, fv);
			}
		}
		if (values.containsKey("recyclebin")) {
			v = values.get("recyclebin").trim();
			if (v.isEmpty()) {
				updates.put("recyclebin", null);
			} else {
				File rd = new File(v);
				if (!rd.isAbsolute() || !rd.isDirectory() || !rd.canRead() || !rd.canWrite()) {
					return "invalidrecyclebin";
				}
				updates.put("recyclebin", rd.getAbsolutePath());
			}
		}
		if (values.containsKey("mysql.enable")) {
			v = values.get("mysql.enable").trim().toLowerCase(Locale.ROOT);
			if (!v.equals("true") && !v.equals("false")) {
				return "invalidmysql";
			}
			updates.put("mysql.enable", v);
		}
		if (values.containsKey("mysql.url")) {
			v = values.get("mysql.url").trim();
			if (!v.isEmpty() && (v.indexOf('/') <= 0 || v.substring(v.indexOf('/')).length() <= 1)) {
				return "invalidmysql";
			}
			updates.put("mysql.url", v);
		}
		if (values.containsKey("mysql.user")) {
			updates.put("mysql.user", values.get("mysql.user").trim());
		}
		if (values.containsKey("mysql.password")) {
			updates.put("mysql.password", values.get("mysql.password") == null ? "" : values.get("mysql.password"));
		}
		if (values.containsKey("mysql.timezone")) {
			v = values.get("mysql.timezone").trim();
			updates.put("mysql.timezone", v.isEmpty() ? null : v);
		}
		String mysqlEnable = updates.containsKey("mysql.enable") ? updates.get("mysql.enable")
				: this.serverp.getProperty("mysql.enable", "false");
		if ("true".equalsIgnoreCase(mysqlEnable)) {
			String url = updates.containsKey("mysql.url") ? updates.get("mysql.url")
					: this.serverp.getProperty("mysql.url", "");
			String user = updates.containsKey("mysql.user") ? updates.get("mysql.user")
					: this.serverp.getProperty("mysql.user", "");
			if (url == null || url.isEmpty() || url.indexOf('/') <= 0 || url.substring(url.indexOf('/')).length() <= 1
					|| user == null || user.isEmpty()) {
				return "invalidmysql";
			}
		}

		if (values.containsKey("password.requireComplex")) {
			String vv = values.get("password.requireComplex").trim().toLowerCase(Locale.ROOT);
			if (!vv.equals("true") && !vv.equals("false")) {
				return "invalidpwdpolicy";
			}
			updates.put("password.requireComplex", vv);
		}
		if (values.containsKey("password.expireDays")) {
			try {
				int days = Integer.parseInt(values.get("password.expireDays").trim());
				if (days < 0 || days > 3650) {
					return "invalidpwdpolicy";
				}
				updates.put("password.expireDays", String.valueOf(days));
			} catch (Exception e) {
				return "invalidpwdpolicy";
			}
		}
		if (values.containsKey("recycle.days")) {
			try {
				int days = Integer.parseInt(values.get("recycle.days").trim());
				if (days < 0 || days > 365) {
					return "invalidrecycledays";
				}
				updates.put("recycle.days", String.valueOf(days));
			} catch (Exception e) {
				return "invalidrecycledays";
			}
		}
		if (updates.isEmpty()) {
			return null;
		}

		// 备份旧值以便写入失败时回滚
		Map<String, String> before = new LinkedHashMap<>();
		for (String k : updates.keySet()) {
			before.put(k, this.serverp.getProperty(k));
		}
		for (Map.Entry<String, String> en : updates.entrySet()) {
			if (en.getValue() == null) {
				this.serverp.removeProperty(en.getKey());
			} else {
				this.serverp.setProperty(en.getKey(), en.getValue());
			}
		}
		if (!saveServerProperties()) {
			for (Map.Entry<String, String> en : before.entrySet()) {
				if (en.getValue() == null) {
					this.serverp.removeProperty(en.getKey());
				} else {
					this.serverp.setProperty(en.getKey(), en.getValue());
				}
			}
			applyDynamicRuntimeSettings();
			return "savefailed";
		}
		applyDynamicRuntimeSettings();
		// 在服务器未启动时（如桌面启动器处于停止状态），立即按新配置重算运行时字段
		if (!kohgylw.kiftd.server.ctl.KiftdCtl.isServerRunning()) {
			reTestServerPropertiesAndEffect();
			if (this.propertiesStatus != LEGAL_PROPERTIES) {
				Printer.instance.print("警告：新配置已保存，但按当前环境校验未通过（状态码 " + this.propertiesStatus + "）。");
			}
		}
		return null;
	}

	/**
	 * 仅刷新“可热更新”的运行时字段（不触碰端口、存储路径、数据库、HTTPS 等启动期配置）。
	 */
	private void applyDynamicRuntimeSettings() {
		String pMustLogin = this.serverp.getProperty("mustLogin");
		this.mustLogin = pMustLogin == null ? DEFAULT_MUST_LOGIN : pMustLogin;
		String logs = this.serverp.getProperty("log");
		this.log = logs == null ? DEFAULT_LOG_LEVEL : logs;
		String vcl = this.serverp.getProperty("VC.level");
		this.vc = vcl == null ? DEFAULT_VC_LEVEL : vcl;
		this.allowChangePassword = "Y".equals(this.serverp.getProperty("password.change"));
		this.openFileChain = "OPEN".equals(this.serverp.getProperty("openFileChain"));
		String xff = this.serverp.getProperty("IP.xff");
		this.ipXFFAnalysis = xff == null || !"disable".equalsIgnoreCase(xff);
		String vf = this.serverp.getProperty("video.ffmpeg");
		this.enableFFMPEG = vf == null || !"disable".equalsIgnoreCase(vf);
		String dz = this.serverp.getProperty("download.zip");
		this.enableDownloadByZip = dz == null || !"disable".equalsIgnoreCase(dz);
		String wd = this.serverp.getProperty("webdav");
		this.enableWebDAV = wd == null || !"disable".equalsIgnoreCase(wd);
		String rd = this.serverp.getProperty("recycle.days");
		try {
			this.recycleRetentionDays = rd == null ? 7 : Math.max(0, Math.min(365, Integer.parseInt(rd.trim())));
		} catch (Exception e) {
			this.recycleRetentionDays = 7;
		}
		String rbp = this.serverp.getProperty("recyclebin");
		if (rbp == null || rbp.trim().isEmpty()) {
			this.recycleBinPath = null;
		} else {
			String p = rbp.trim().replaceAll("\\\\:", ":").replaceAll("\\\\\\\\", "\\\\");
			if (!p.endsWith(File.separator)) {
				p = p + File.separator;
			}
			this.recycleBinPath = new File(p).getAbsolutePath();
		}
		loadSiteConfig();
	}

	/**
	 * 管理后台展示用：返回已保存的服务器设置（用于编辑表单）以及运行时状态信息。
	 */
	public synchronized Map<String, Object> getSavedServerSettings() {
		Map<String, Object> s = new LinkedHashMap<>();
		s.put("port", parseIntOrDefault(this.serverp.getProperty("port"), DEFAULT_PORT));
		s.put("mustLogin", "N".equals(this.serverp.getProperty("mustLogin")));
		s.put("vcLevel", trimOrDefault(this.serverp.getProperty("VC.level"), DEFAULT_VC_LEVEL));
		int buff = parseIntOrDefault(this.serverp.getProperty("buff.size"), DEFAULT_BUFFER_SIZE);
		if (buff <= 0) {
			buff = DEFAULT_BUFFER_SIZE;
		}
		s.put("bufferKb", Math.max(1, buff / 1024));
		s.put("logLevel", trimOrDefault(this.serverp.getProperty("log"), DEFAULT_LOG_LEVEL));
		s.put("allowChangePassword", "Y".equals(this.serverp.getProperty("password.change")));
		s.put("openFileChain", "OPEN".equals(this.serverp.getProperty("openFileChain")));
		String fs = this.serverp.getProperty("FS.path", normalizedFsProp(this.FSPath));
		s.put("fsPath", fs == null || fs.isEmpty() ? "DEFAULT" : fs);
		s.put("defaultFsPath", this.DEFAULT_FILE_SYSTEM_PATH);
		List<String> exts = new ArrayList<>();
		for (int i = 1; i <= MAX_EXTENDSTORES_NUM; i++) {
			String p = this.serverp.getProperty("FS.extend." + i);
			if (p != null && !p.trim().isEmpty()) {
				String path = p.trim().replaceAll("\\\\:", ":").replaceAll("\\\\\\\\", "\\\\");
				exts.add(path);
			}
		}
		s.put("extendPaths", exts);
		s.put("maxExtendStores", MAX_EXTENDSTORES_NUM);
		s.put("httpsEnable", "true".equalsIgnoreCase(this.serverp.getProperty("https.enable")));
		s.put("httpsPort", parseIntOrDefault(this.serverp.getProperty("https.port"), 443));
		s.put("httpsKeyPassSet", this.serverp.getProperty("https.keypass") != null
				&& this.serverp.getProperty("https.keypass").length() > 0);
		s.put("ipXff", trimOrDefault(this.serverp.getProperty("IP.xff"), "enable"));
		s.put("videoFfmpeg", trimOrDefault(this.serverp.getProperty("video.ffmpeg"), "enable"));
		s.put("downloadZip", trimOrDefault(this.serverp.getProperty("download.zip"), "enable"));
		s.put("webdav", trimOrDefault(this.serverp.getProperty("webdav"), "enable"));
		s.put("recycleBin", trimOrDefault(this.serverp.getProperty("recyclebin"), ""));
		s.put("mysqlEnable", "true".equalsIgnoreCase(this.serverp.getProperty("mysql.enable")));
		s.put("mysqlUrl", trimOrDefault(this.serverp.getProperty("mysql.url"), ""));
		s.put("mysqlUser", trimOrDefault(this.serverp.getProperty("mysql.user"), ""));
		s.put("mysqlPasswordSet", this.serverp.getProperty("mysql.password") != null
				&& this.serverp.getProperty("mysql.password").length() > 0);
		s.put("mysqlTimezone", trimOrDefault(this.serverp.getProperty("mysql.timezone"), ""));
		s.put("recycleDays", getRecycleRetentionDays());
		s.put("passwordComplex", isPasswordComplexRequired());
		s.put("passwordExpireDays", getPasswordExpireDays());
		s.put("defaultSiteTitle", DEFAULT_SITE_TITLE);
		return s;
	}

	private static String normalizedFsProp(String raw) {
		return raw == null ? "DEFAULT" : raw;
	}

	private static String trimOrDefault(String v, String def) {
		if (v == null) {
			return def;
		}
		v = v.trim();
		return v.isEmpty() ? def : v;
	}

	private static int parseIntOrDefault(String v, int def) {
		if (v == null) {
			return def;
		}
		try {
			return Integer.parseInt(v.trim());
		} catch (Exception e) {
			return def;
		}
	}

	/**
	 * 管理后台展示用：当前运行时状态。
	 */
	public Map<String, Object> getRuntimeServerInfo() {
		Map<String, Object> r = new LinkedHashMap<>();
		r.put("port", this.port);
		r.put("httpsEnabled", this.openHttps);
		r.put("httpsPort", this.httpsPort);
		r.put("bufferBytes", this.bufferSize);
		r.put("logLevel", this.log);
		r.put("mustLogin", this.mustLogin != null && "N".equals(this.mustLogin));
		r.put("vcLevel", this.vc);
		r.put("allowChangePassword", this.allowChangePassword);
		r.put("openFileChain", this.openFileChain);
		r.put("fsPath", this.fileSystemPath);
		r.put("blockPath", this.fileBlockPath);
		r.put("nodePath", this.fileNodePath);
		r.put("tempPath", this.TFPath);
		List<String> exts = new ArrayList<>();
		for (ExtendStores es : this.extendStores) {
			exts.add(es.getPath().getAbsolutePath());
		}
		r.put("extendPaths", exts);
		r.put("dbType", useMySQL() ? "MySQL" : "H2");
		r.put("dbUrl", useMySQL() ? this.dbURL : "embedded H2");
		r.put("ipXff", this.ipXFFAnalysis ? "enable" : "disable");
		r.put("videoFfmpeg", this.enableFFMPEG ? "enable" : "disable");
		r.put("downloadZip", this.enableDownloadByZip ? "enable" : "disable");
		r.put("webdav", this.enableWebDAV ? "enable" : "disable");
		r.put("recycleBin", this.recycleBinPath == null ? "" : this.recycleBinPath);
		r.put("httpPort", this.port);
		return r;
	}

	/**
	 * 管理后台展示用：访问策略（含全局限额与 IP 规则，存储于 account.properties）。
	 */
	public Map<String, Object> getAccessPolicy() {
		Map<String, Object> m = new LinkedHashMap<>();
		m.put("defaultMaxSize", trimOrDefault(this.accountp.getProperty("defaultMaxSize"), ""));
		m.put("defaultMaxRate", trimOrDefault(this.accountp.getProperty("defaultMaxRate"), ""));
		m.put("defaultQuota", trimOrDefault(this.accountp.getProperty("defaultQuota"), ""));
		m.put("ipAllow", trimOrDefault(this.accountp.getProperty("IP.allow"), ""));
		m.put("ipBanned", trimOrDefault(this.accountp.getProperty("IP.banned"), ""));
		m.put("importAccount", getImportAccount());
		return m;
	}

	/**
	 * 校验上传上限/下载限速配置字符串：空串表示不限制；允许整数 + 可选 K/M/G 或 KB/MB/GB 单位；0 视为非法。
	 */
	public static boolean isValidLimitValue(final String raw) {
		if (raw == null) {
			return true;
		}
		String v = raw.trim();
		if (v.isEmpty()) {
			return true;
		}
		if (!v.matches("^-?\\d+\\s*([kKmMgG][bB]?)?$")) {
			return false;
		}
		try {
			java.util.regex.Matcher m = java.util.regex.Pattern.compile("^(-?\\d+)\\s*([kKmMgG]?)[bB]?$").matcher(v);
			if (!m.matches()) {
				return false;
			}
			java.math.BigInteger num = new java.math.BigInteger(m.group(1));
			String unit = m.group(2).toUpperCase(java.util.Locale.ROOT);
			java.math.BigInteger mult = java.math.BigInteger.ONE;
			if ("K".equals(unit)) {
				mult = java.math.BigInteger.valueOf(1024L);
			} else if ("M".equals(unit)) {
				mult = java.math.BigInteger.valueOf(1048576L);
			} else if ("G".equals(unit)) {
				mult = java.math.BigInteger.valueOf(1073741824L);
			}
			java.math.BigInteger bytes = num.multiply(mult);
			if (bytes.signum() == 0) {
				return false;
			}
			// 只允许精确的 -1 表示“不限”，并拒绝超出 long 范围的数值（避免解析溢出后变成 0/负数引发误判）
			if (bytes.signum() < 0) {
				return bytes.compareTo(java.math.BigInteger.valueOf(-1L)) == 0;
			}
			return bytes.compareTo(java.math.BigInteger.valueOf(Long.MAX_VALUE)) <= 0;
		} catch (Exception e) {
			return false;
		}
	}

	/**
	 * 校验并保存单个账户的上传上限（{account}.maxSize）与下载限速（{account}.maxRate）。
	 * 传入 null 表示该项保持不变；空串表示清除该项（跟随全局默认）。
	 *
	 * @return null 表示成功，否则为错误码
	 */
	public synchronized String updateAccountLimits(final String account, final String maxSize, final String maxRate) {
		return updateAccountLimits(account, maxSize, maxRate, null);
	}

	/**
	 * 校验并保存单个账户的上传上限、下载限速与空间配额（{account}.quota）。
	 * 各参数传 null 表示保持不变；空串表示清除该项（跟随全局默认）。
	 */
	public synchronized String updateAccountLimits(final String account, final String maxSize, final String maxRate,
			final String quota) {
		final String key = findAccountKey(account);
		if (key == null) {
			return "notfound";
		}
		if (!isValidLimitValue(maxSize)) {
			return "invalidsize";
		}
		if (!isValidLimitValue(maxRate)) {
			return "invalidrate";
		}
		if (!isValidLimitValue(quota)) {
			return "invalidquota";
		}
		Map<String, String> updates = new LinkedHashMap<>();
		if (maxSize != null) {
			String v = maxSize.trim();
			updates.put(key + ".maxSize", v.isEmpty() ? null : v);
		}
		if (maxRate != null) {
			String v = maxRate.trim();
			updates.put(key + ".maxRate", v.isEmpty() ? null : v);
		}
		if (quota != null) {
			String v = quota.trim();
			updates.put(key + ".quota", v.isEmpty() ? null : v);
		}
		if (updates.isEmpty()) {
			return null;
		}
		synchronized (accountLock) {
			Map<String, String> before = new LinkedHashMap<>();
			for (String k : updates.keySet()) {
				before.put(k, this.accountp.getProperty(k));
			}
			for (Map.Entry<String, String> en : updates.entrySet()) {
				if (en.getValue() == null) {
					this.accountp.removeProperty(en.getKey());
				} else {
					this.accountp.setProperty(en.getKey(), en.getValue());
				}
			}
			try {
				saveAccountProperties();
			} catch (Exception e) {
				for (Map.Entry<String, String> en : before.entrySet()) {
					if (en.getValue() == null) {
						this.accountp.removeProperty(en.getKey());
					} else {
						this.accountp.setProperty(en.getKey(), en.getValue());
					}
				}
				return "savefailed";
			}
		}
		return null;
	}

	private String normalizeIpList(String raw) {
		if (raw == null) {
			return "";
		}
		StringBuilder sb = new StringBuilder();
		for (String token : raw.split("[;,\\r\\n]+")) {
			String ip = token.trim();
			if (ip.isEmpty()) {
				continue;
			}
			boolean ok = ip.matches("^((25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)\\.){3}(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)$")
					|| (ip.indexOf(':') >= 0 && ip.matches("^[0-9A-Fa-f:.]{2,45}$"));
			if (!ok) {
				return null;
			}
			if (ip.indexOf(':') >= 0) {
				ip = ip.toLowerCase(Locale.ROOT);
			}
			if (sb.length() > 0) {
				sb.append(';');
			}
			sb.append(ip);
		}
		return sb.toString();
	}

	/**
	 * 更新访问策略（defaultMaxSize / defaultMaxRate / IP.allow / IP.banned）。
	 *
	 * @return null 表示成功，否则为错误码
	 */
	public synchronized String updateAccessPolicy(final Map<String, String> values) {
		if (values == null) {
			return "invalidrequest";
		}
		Map<String, String> updates = new LinkedHashMap<>();
		if (values.containsKey("defaultMaxSize")) {
			String v = values.get("defaultMaxSize").trim();
			if (!isValidLimitValue(v)) {
				return "invalidsize";
			}
			updates.put("defaultMaxSize", v);
		}
		if (values.containsKey("defaultMaxRate")) {
			String v = values.get("defaultMaxRate").trim();
			if (!isValidLimitValue(v)) {
				return "invalidrate";
			}
			updates.put("defaultMaxRate", v);
		}
		if (values.containsKey("defaultQuota")) {
			String v = values.get("defaultQuota").trim();
			if (!isValidLimitValue(v)) {
				return "invalidquota";
			}
			updates.put("defaultQuota", v);
		}
		if (values.containsKey("importAccount")) {
			String v = values.get("importAccount").trim();
			if (v.isEmpty()) {
				updates.put("import.account", null);
			} else if (!v.matches("[A-Za-z0-9_][A-Za-z0-9_.-]{2,23}") && !"SYS_IN".equals(v)) {
				return "invalidimportaccount";
			} else if (!foundAccount(v) && !"SYS_IN".equals(v)) {
				return "invalidimportaccount";
			} else {
				updates.put("import.account", v);
			}
		}
		if (values.containsKey("ipAllow")) {
			String v = normalizeIpList(values.get("ipAllow"));
			if (v == null) {
				return "invalidip";
			}
			updates.put("IP.allow", v);
		}
		if (values.containsKey("ipBanned")) {
			String v = normalizeIpList(values.get("ipBanned"));
			if (v == null) {
				return "invalidip";
			}
			updates.put("IP.banned", v);
		}
		if (updates.isEmpty()) {
			return null;
		}
		synchronized (accountLock) {
			Map<String, String> before = new LinkedHashMap<>();
			for (String k : updates.keySet()) {
				before.put(k, this.accountp.getProperty(k));
			}
			for (Map.Entry<String, String> en : updates.entrySet()) {
				if (en.getValue() == null || en.getValue().isEmpty()) {
					this.accountp.removeProperty(en.getKey());
				} else {
					this.accountp.setProperty(en.getKey(), en.getValue());
				}
			}
			try {
				saveAccountProperties();
			} catch (Exception e) {
				for (Map.Entry<String, String> en : before.entrySet()) {
					if (en.getValue() == null) {
						this.accountp.removeProperty(en.getKey());
					} else {
						this.accountp.setProperty(en.getKey(), en.getValue());
					}
				}
				return "savefailed";
			}
			initIPRules();
		}
		return null;
	}

	/**
	 * 
	 * <h2>验证配置并完成赋值</h2>
	 * <p>
	 * 该方法用于对配置文件进行验证并将正确的值赋予相应的属性，必须在构造器中执行本方法。
	 * </p>
	 * 
	 * @author 青阳龙野(kohgylw)
	 * @return int 验证结果代码
	 */
	private int testServerPropertiesAndEffect() {
		Printer.instance.print("正在检查服务器配置...");
		// 先复位所有派生字段，避免关闭某项功能后残留旧值（如 https、回收站、各功能开关）
		this.openHttps = false;
		this.httpsKeyFile = null;
		this.httpsKeyType = null;
		this.httpsKeyPass = null;
		this.httpsPort = 443;
		this.recycleBinPath = null;
		this.ipXFFAnalysis = true;
		this.enableFFMPEG = true;
		this.enableDownloadByZip = true;
		this.enableWebDAV = true;
		try {
			String rd0 = this.serverp.getProperty("recycle.days");
			this.recycleRetentionDays = rd0 == null ? 7 : Math.max(0, Math.min(365, Integer.parseInt(rd0.trim())));
		} catch (Exception e) {
			this.recycleRetentionDays = 7;
		}
		loadSiteConfig();
		final String pMustLogin = this.serverp.getProperty("mustLogin");
		if (pMustLogin == null) {
			Printer.instance.print("警告：未找到是否必须登录配置，将采用默认值（O）。");
			this.mustLogin = "O";
		} else {
			if (!"N".equals(pMustLogin) && !"O".equals(pMustLogin)) {
				Printer.instance.print("错误：必须登入功能配置不正确（只能设置为“O”或“N”），请重新检查。");
				return INVALID_MUST_LOGIN_SETTING;
			}
			this.mustLogin = pMustLogin;
		}
		final String ports = this.serverp.getProperty("port");
		if (ports == null) {
			Printer.instance.print("警告：未找到端口配置，将采用默认值（8080）。");
			this.port = 8080;
		} else {
			try {
				this.port = Integer.parseInt(ports);
				if (this.port <= 0 || this.port > 65535) {
					Printer.instance.print("错误：端口号配置不正确，必须使用1-65535之间的整数。");
					return INVALID_PORT;
				}
			} catch (Exception e) {
				Printer.instance.print("错误：端口号配置不正确，必须使用1-65535之间的整数。");
				return INVALID_PORT;
			}
		}
		final String logs = this.serverp.getProperty("log");
		if (logs == null) {
			Printer.instance.print("警告：未找到日志等级配置，将采用默认值（E）。");
			this.log = "E";
		} else {
			if (!logs.equals("N") && !logs.equals("R") && !logs.equals("E")) {
				Printer.instance.print("错误：日志等级配置不正确（只能设置为“N”、“R”或“E”），请重新检查。");
				return INVALID_LOG;
			}
			this.log = logs;
		}
		final String vcl = this.serverp.getProperty("VC.level");
		if (vcl == null) {
			Printer.instance.print("警告：未找到登录验证码配置，将采用默认值（STANDARD）。");
			this.vc = DEFAULT_VC_LEVEL;
		} else {
			switch (vcl) {
			case "STANDARD":
			case "SIMP":
			case "CLOSE":
				this.vc = vcl;
				break;
			default:
				Printer.instance.print("错误：登录验证码配置不正确（只能设置为“STANDARD”、“SIMP”或“CLOSE”），请重新检查。");
				return INVALID_VC;
			}
		}
		// 是否允许用户修改密码
		final String changePassword = this.serverp.getProperty("password.change");
		if (changePassword == null) {
			Printer.instance.print("警告：未找到用户修改密码功能配置，将采用默认值（禁用）。");
			this.allowChangePassword = false;
		} else {
			switch (changePassword) {
			case "Y":
				this.allowChangePassword = true;
				break;
			case "N":
				this.allowChangePassword = false;
				break;
			default:
				Printer.instance.print("错误：用户修改账户密码功能配置不正确（只能设置为“Y”或“N”），请重新检查。");
				return INVALID_CHANGE_PASSWORD_SETTING;
			}
		}
		// 是否提供永久资源链接
		final String fileChain = this.serverp.getProperty("openFileChain");
		if (fileChain == null) {
			Printer.instance.print("警告：未找到永久资源链接功能配置，将采用默认值（禁用）。");
			this.openFileChain = false;
		} else {
			switch (fileChain) {
			case "OPEN":
				this.openFileChain = true;
				break;
			case "CLOSE":
				this.openFileChain = false;
				break;
			default:
				Printer.instance.print("错误：永久资源链接功能配置不正确（只能设置为“OPEN”或“CLOSE”），请重新检查。");
				return INVALID_FILE_CHAIN_SETTING;
			}
		}
		// 缓存大小
		final String bufferSizes = this.serverp.getProperty("buff.size");
		if (bufferSizes == null) {
			Printer.instance.print("警告：未找到缓冲大小配置，将采用默认值（1048576）。");
			this.bufferSize = 1048576;
		} else {
			try {
				this.bufferSize = Integer.parseInt(bufferSizes);
				if (this.bufferSize <= 0) {
					Printer.instance.print("错误：缓冲区大小设置无效。");
					return INVALID_BUFFER_SIZE;
				}
			} catch (Exception e2) {
				Printer.instance.print("错误：缓冲区大小设置无效。");
				return INVALID_BUFFER_SIZE;
			}
		}
		// 加载主文件系统路径配置
		this.FSPath = this.serverp.getProperty("FS.path");
		if (this.FSPath == null) {
			Printer.instance.print("警告：未找到主文件系统路径配置，将采用默认值。");
			this.fileSystemPath = this.DEFAULT_FILE_SYSTEM_PATH;
		} else if (this.FSPath.equals("DEFAULT")) {
			this.fileSystemPath = this.DEFAULT_FILE_SYSTEM_PATH;
		} else {
			this.fileSystemPath = this.FSPath.replaceAll("\\\\:", ":").replaceAll("\\\\\\\\", "\\\\");// 后面的替换是为了兼容以前版本的设置
		}
		if (!fileSystemPath.endsWith(File.separator)) {
			fileSystemPath = fileSystemPath + File.separator;
		}
		extendStores.clear();
		for (short i = 1; i < MAX_EXTENDSTORES_NUM + 1; i++) {
			if (serverp.getProperty("FS.extend." + i) != null) {
				ExtendStores es = new ExtendStores();
				es.setPath(new File(
						serverp.getProperty("FS.extend." + i).replaceAll("\\\\:", ":").replaceAll("\\\\\\\\", "\\\\")));
				es.setIndex(i);
				extendStores.add(es);
			}
		}
		final File fsFile = new File(this.fileSystemPath);
		if (!fsFile.isDirectory() || !fsFile.canRead() || !fsFile.canWrite()) {
			Printer.instance.print("错误：文件系统路径[" + this.fileSystemPath + "]无效，该路径必须指向一个具备读写权限的文件夹。");
			return INVALID_FILE_SYSTEM_PATH;
		}
		for (ExtendStores es : extendStores) {
			if (!es.getPath().isDirectory() || !es.getPath().canRead() || !es.getPath().canWrite()) {
				Printer.instance.print("错误：扩展存储区路径[" + es.getPath().getAbsolutePath() + "]无效，该路径必须指向一个具备读写权限的文件夹。");
				return INVALID_FILE_SYSTEM_PATH;
			}
		}
		for (int i = 0; i < extendStores.size() - 1; i++) {
			for (int j = i + 1; j < extendStores.size(); j++) {
				if (extendStores.get(i).getPath().equals(extendStores.get(j).getPath())) {
					Printer.instance.print(
							"错误：扩展存储区路径[" + extendStores.get(j).getPath().getAbsolutePath() + "]无效，该路径已被其他扩展存储区占用。");
					return INVALID_FILE_SYSTEM_PATH;
				}
			}
		}
		this.fileBlockPath = this.fileSystemPath + "fileblocks" + File.separator;
		final File fbFile = new File(this.fileBlockPath);
		if (!fbFile.isDirectory() && !fbFile.mkdirs()) {
			Printer.instance.print("错误：无法创建文件块存放区[" + this.fileBlockPath + "]。");
			return CANT_CREATE_FILE_BLOCK_PATH;
		}
		this.fileNodePath = this.fileSystemPath + "filenodes" + File.separator;
		final File fnFile = new File(this.fileNodePath);
		if (!fnFile.isDirectory() && !fnFile.mkdirs()) {
			Printer.instance.print("错误：无法创建文件节点存放区[" + this.fileNodePath + "]。");
			return CANT_CREATE_FILE_NODE_PATH;
		}
		this.TFPath = this.fileSystemPath + "temporaryfiles" + File.separator;
		final File tpFile = new File(TFPath);
		if (!tpFile.isDirectory() && !tpFile.mkdirs()) {
			Printer.instance.print("错误：无法创建临时文件存放区[" + this.TFPath + "]。");
			return CANT_CREATE_TF_PATH;
		}
		if ("true".equals(serverp.getProperty("mysql.enable"))) {
			dbDriver = "com.mysql.cj.jdbc.Driver";
			String url = serverp.getProperty("mysql.url", "127.0.0.1/kift");
			if (url.indexOf("/") <= 0 || url.substring(url.indexOf("/")).length() == 1) {
				Printer.instance.print("错误：自定义数据库的URL中必须指定数据库名称。");
				return CANT_CONNECT_DB;
			}
			dbURL = "jdbc:mysql://" + url + "?useUnicode=true&characterEncoding=utf8";
			dbUser = serverp.getProperty("mysql.user", "root");
			dbPwd = serverp.getProperty("mysql.password", "");
			timeZone = serverp.getProperty("mysql.timezone");
			if (timeZone != null) {
				dbURL = dbURL + "&serverTimezone=" + timeZone;
			}
			try {
				Class.forName(dbDriver).newInstance();
				Connection testConn = DriverManager.getConnection(dbURL, dbUser, dbPwd);
				testConn.close();
			} catch (Exception e) {
				Printer.instance.print(
						"错误：无法连接至自定义数据库：" + dbURL + "（user=" + dbUser + ",password=" + dbPwd + "），请确重新配置MySQL数据库相关项。");
				return CANT_CONNECT_DB;
			}
		} else {
			dbDriver = "org.h2.Driver";
			dbURL = "jdbc:h2:file:" + fileNodePath + "kift";
			dbUser = "root";
			dbPwd = "301537gY";
		}
		// https支持检查及生效处理
		String enableHttps = serverp.getProperty("https.enable");
		if (enableHttps != null) {
			if ("true".equals(enableHttps)) {
				File keyFile = new File(path, "https.p12");
				if (keyFile.isFile()) {
					httpsKeyType = "PKCS12";
				} else {
					keyFile = new File(path, "https.jks");
					if (keyFile.isFile()) {
						httpsKeyType = "JKS";
					} else {
						Printer.instance.print(
								"错误：无法启用https支持，因为kiftd未能找到https证书文件。您必须在应用主目录内放置PKCS12（必须命名为https.p12）或JKS（必须命名为https.jks）证书。");
						return HTTPS_SETTING_ERROR;
					}
				}
				httpsKeyFile = keyFile.getAbsolutePath();
				httpsKeyPass = serverp.getProperty("https.keypass", "");
				String httpsports = serverp.getProperty("https.port");
				if (httpsports == null) {
					Printer.instance.print("警告：未找到https端口配置，将采用默认值（443）。");
					httpsPort = 443;
				} else {
					try {
						this.httpsPort = Integer.parseInt(httpsports);
						if (httpsPort <= 0 || httpsPort > 65535) {
							Printer.instance.print("错误：无法启用https支持，https访问端口号配置不正确。");
							return HTTPS_SETTING_ERROR;
						}
					} catch (Exception e) {
						Printer.instance.print("错误：无法启用https支持，https访问端口号配置不正确。");
						return HTTPS_SETTING_ERROR;
					}
				}
				openHttps = true;
			} else if (!"false".equals(enableHttps)) {
				Printer.instance.print("错误：https支持功能的启用项配置不正确（只能设置为“true”或“false”），请重新检查。");
				return HTTPS_SETTING_ERROR;
			}
		}
		// 是否启用XFF解析
		String xffConf = serverp.getProperty("IP.xff");
		if (xffConf != null) {
			switch (xffConf) {
			case "disable":
				ipXFFAnalysis = false;
				break;
			case "enable":
				ipXFFAnalysis = true;
				break;
			default:
				Printer.instance.print("错误：IP地址xff解析配置不正确（只能设置为“disable”或“enable”），请重新检查。");
				return INVALID_IP_XFF_SETTING;
			}
		} else {
			ipXFFAnalysis = true;
		}
		// 是否启用视频播放的在线解码功能
		String ffmpegConf = serverp.getProperty("video.ffmpeg");
		if (ffmpegConf != null) {
			switch (ffmpegConf) {
			case "disable":
				enableFFMPEG = false;
				break;
			case "enable":
				enableFFMPEG = true;
				break;
			default:
				Printer.instance.print("错误：视频播放功能的在线解码配置不正确（只能设置为“disable”或“enable”），请重新检查。");
				return INVALID_FFMPEG_SETTING;
			}
		} else {
			enableFFMPEG = true;
		}
		// 是否启用“打包下载”功能
		String downloadZipConf = serverp.getProperty("download.zip");
		if (downloadZipConf != null) {
			switch (downloadZipConf) {
			case "disable":
				enableDownloadByZip = false;
				break;
			case "enable":
				enableDownloadByZip = true;
				break;
			default:
				Printer.instance.print("错误：“打包下载”功能的配置不正确（只能设置为“disable”或“enable”），请重新检查。");
				return INVALID_DOWNLOAD_ZIP_SETTING;
			}
		} else {
			enableDownloadByZip = true;
		}
		// 是否启用WebDAV功能
		String webdavConf = serverp.getProperty("webdav");
		if (webdavConf != null) {
			switch (webdavConf) {
			case "disable":
				enableWebDAV = false;
				break;
			case "enable":
				enableWebDAV = true;
				break;
			default:
				Printer.instance.print("错误：WebDAV功能的配置不正确（只能设置为“disable”或“enable”），请重新检查。");
				return INVALID_WEBDAV_SETTING;
			}
		} else {
			enableWebDAV = true;
		}
		// 检查是否设置了删除留档的路径
		String recycleBinPathProp = this.serverp.getProperty("recyclebin");
		if (recycleBinPathProp != null && !recycleBinPathProp.isEmpty()) {
			// 如果有，认为启用了“删除留档”功能
			recycleBinPathProp = recycleBinPathProp.replaceAll("\\\\:", ":").replaceAll("\\\\\\\\", "\\\\");
			if (!recycleBinPathProp.endsWith(File.separator)) {
				recycleBinPathProp = recycleBinPathProp + File.separator;
			}
			// 检查该路径是否指向一个可读写的文件夹
			File recycleBin = new File(recycleBinPathProp);
			if (!recycleBin.isDirectory() || !recycleBin.canWrite() || !recycleBin.canRead()) {
				Printer.instance.print("错误：删除留档功能的配置不正确，必须是一个可读写的文件夹。");
				return INVALID_RECYCLE_BIN_PATH;
			}
			// 检查完毕，将其规范为绝对路径
			this.recycleBinPath = recycleBin.getAbsolutePath();
		}
		Printer.instance.print("检查完毕。");
		// 记录本次已生效的启动期配置，供管理后台判断是否存在“待重启生效”的改动
		this.activeRestartSnapshot = snapshotRestartKeys();
		return LEGAL_PROPERTIES;
	}

	/**
	 * 采集需要重启服务器才能生效的配置键值快照。
	 */
	private Map<String, String> snapshotRestartKeys() {
		Map<String, String> m = new LinkedHashMap<>();
		for (String k : new String[] { "port", "buff.size", "FS.path", "https.enable", "https.port", "https.keypass",
				"mysql.enable", "mysql.url", "mysql.user", "mysql.password", "mysql.timezone" }) {
			m.put(k, normalizeRestartValue(k, this.serverp.getProperty(k)));
		}
		StringBuilder sb = new StringBuilder();
		for (int i = 1; i <= MAX_EXTENDSTORES_NUM; i++) {
			String v = this.serverp.getProperty("FS.extend." + i);
			if (v != null && !v.trim().isEmpty()) {
				sb.append(i).append('=').append(v.trim()).append('\n');
			}
		}
		m.put("FS.extend", sb.toString());
		return m;
	}

	/**
	 * 将“未配置”与“显式配置为默认值”视为等价，避免仅补齐默认项时误报需重启。
	 */
	private static String normalizeRestartValue(String key, String raw) {
		String v = raw == null ? "" : raw.trim();
		if ("port".equals(key)) {
			return v.isEmpty() ? String.valueOf(8080) : v;
		}
		if ("buff.size".equals(key)) {
			return v.isEmpty() ? String.valueOf(1048576) : v;
		}
		if ("FS.path".equals(key)) {
			return v.isEmpty() ? "DEFAULT" : v;
		}
		if ("https.enable".equals(key) || "mysql.enable".equals(key)) {
			return "true".equalsIgnoreCase(v) ? "true" : "false";
		}
		if ("https.port".equals(key)) {
			return v.isEmpty() ? String.valueOf(443) : v;
		}
		return v;
	}

	/**
	 * 返回已保存但尚未重启生效的配置键（空列表表示当前磁盘配置均已生效）。
	 */
	public synchronized List<String> getRestartRequiredKeys() {
		List<String> changed = new ArrayList<>();
		if (this.activeRestartSnapshot == null || this.activeRestartSnapshot.isEmpty()) {
			return changed;
		}
		Map<String, String> now = snapshotRestartKeys();
		for (Map.Entry<String, String> en : now.entrySet()) {
			String old = this.activeRestartSnapshot.get(en.getKey());
			if (old == null ? en.getValue() != null && !en.getValue().isEmpty() : !old.equals(en.getValue())) {
				changed.add(en.getKey());
			}
		}
		return changed;
	}

	public void createDefaultServerPropertiesFile() {
		Printer.instance.print("正在生成初始服务器配置文件（" + this.confdir + SERVER_PROPERTIES_FILE + "）...");
		final Properties dsp = new Properties();
		dsp.setProperty("mustLogin", DEFAULT_MUST_LOGIN);
		dsp.setProperty("port", DEFAULT_PORT + "");
		dsp.setProperty("log", DEFAULT_LOG_LEVEL);
		dsp.setProperty("VC.level", DEFAULT_VC_LEVEL);
		dsp.setProperty("FS.path", DEFAULT_FILE_SYSTEM_PATH_SETTING);
		dsp.setProperty("buff.size", DEFAULT_BUFFER_SIZE + "");
		dsp.setProperty("password.change", DEFAULT_PASSWORD_CHANGE_SETTING);
		dsp.setProperty("openFileChain", DEFAULT_FILE_CHAIN_SETTING);
		try {
			dsp.store(new FileOutputStream(this.confdir + SERVER_PROPERTIES_FILE),
					"<This is the default kiftd server setting file. >");
			Printer.instance.print("初始服务器配置文件生成完毕。");
		} catch (FileNotFoundException e) {
			Printer.instance.print("错误：无法生成初始服务器配置文件，存储路径不存在。");
		} catch (IOException e2) {
			Printer.instance.print("错误：无法生成初始服务器配置文件，写入失败。");
		}
	}

	private void createDefaultAccountPropertiesFile() {
		Printer.instance.print("正在生成初始账户配置文件（" + this.confdir + ACCOUNT_PROPERTIES_FILE + "）...");
		final Properties dap = new Properties();
		dap.setProperty(DEFAULT_ACCOUNT_ID + ".pwd", DEFAULT_ACCOUNT_PWD);
		dap.setProperty(DEFAULT_ACCOUNT_ID + ".auth", DEFAULT_ACCOUNT_AUTH);
		dap.setProperty("authOverall", DEFAULT_AUTH_OVERALL);

		try (FileOutputStream accountSettingOut = new FileOutputStream(this.confdir + ACCOUNT_PROPERTIES_FILE)) {
			dap.store(accountSettingOut, "<This is the default kiftd account setting file. >");
			Printer.instance.print("初始账户配置文件生成完毕。");
		} catch (FileNotFoundException e) {
			Printer.instance.print("错误：无法生成初始账户配置文件，存储路径不存在。");
		} catch (IOException e2) {
			Printer.instance.print("错误：无法生成初始账户配置文件，写入失败。");
		}
	}

	/**
	 * 
	 * <h2>检查是否开启了mysql数据库</h2>
	 * <p>
	 * 用于检查是否使用自定义的外部MySQL数据库。
	 * </p>
	 * 
	 * @author 青阳龙野(kohgylw)
	 * @return boolean 是否使用了外部MySQL数据库
	 */
	public boolean useMySQL() {
		return serverp == null ? false : "true".equals(serverp.getProperty("mysql.enable"));
	}

	/**
	 * 
	 * <h2>获取文件节点数据库链接URL</h2>
	 * <p>
	 * 该位置为存储文件系统的数据库的链接URL，如果使用内嵌数据库则表示为一个文件路径；
	 * 如果定义了MySQL数据库位置，则使用用户自定义URL，该数据库必须使用UTF-8编码集。
	 * </p>
	 * 
	 * @author 青阳龙野(kohgylw)
	 * @return String 用于数据源或jdbc进行连接的文件节点数据库URL地址
	 */
	public String getFileNodePathURL() {
		return dbURL;
	}

	/**
	 * 
	 * <h2>获取文件节点数据库链接驱动类型</h2>
	 * <p>
	 * 如设定使用MySQL，则使用外置MySQL-connector 8.0，否则使用默认内置数据库驱动。
	 * </p>
	 * 
	 * @author 青阳龙野(kohgylw)
	 * @return java.lang,String 数据库驱动类型
	 */
	public String getFileNodePathDriver() {
		return dbDriver;
	}

	/**
	 * 
	 * <h2>获取文件节点数据库链接用户名</h2>
	 * <p>
	 * 如设定使用MySQL，则使用用户自定义用户名，否则使用默认内置数据库用户名。
	 * </p>
	 * 
	 * @author 青阳龙野(kohgylw)
	 * @return java.lang,String 数据库用户名
	 */
	public String getFileNodePathUserName() {
		return dbUser;
	}

	/**
	 * 
	 * <h2>获取文件节点数据库链接密码</h2>
	 * <p>
	 * 如设定使用MySQL，则使用用户自定义密码，否则使用默认内置数据库密码。
	 * </p>
	 * 
	 * @author 青阳龙野(kohgylw)
	 * @return java.lang,String 数据库密码
	 */
	public String getFileNodePathPassWord() {
		return dbPwd;
	}

	/**
	 * 
	 * <h2>检查某一用户是否有权限访问某一文件夹</h2>
	 * <p>
	 * 当文件夹为null时，立即返回false；当访问文件夹的约束等级为“公开的”（0）时，永远返回true；当为“仅小组”（1）时，
	 * 如果文件夹创建者不为“匿名用户”且当前有登录账户，则比对当前登录账户与创建者的小组是否相同或登录账户是否与创建者相同，
	 * 相同返回true。其余情况均返回false；当为“仅创建者”（2）时，如果文件夹创建者不为“匿名用户”且与当前登录账户相同，
	 * 返回true，其余情况均返回false。
	 * </p>
	 * 
	 * @author 青阳龙野(kohgylw)
	 * @param f       Folder 要访问的文件夹对象
	 * @param account String 要访问的账户
	 * @return boolean true允许访问，false不允许访问
	 */
	public boolean accessFolder(Folder f, String account) {
		if (f == null) {
			return false;// 访问不存在的文件夹肯定是没权限
		}
		if (hasSuperAuth(account)) {
			return true;// 如果账户具备超级权限，则可无视访问级别对任意文件夹进行访问
		}
		// 否则，根据文件夹访问级别判定该账户是否具备访问权限
		int cl = f.getFolderConstraint();
		if (cl == 0) {
			return true;// 若是“公开的”（0）文件夹，任何账户均可访问
		} else {
			if (account != null) {
				if (cl == 1) {
					// 若是“仅小组”（1）文件夹，只允许创建者和同组账户访问
					if (f.getFolderCreator().equals(account)) {
						return true;
					}
					String vGroup = accountp.getProperty(account + ".group");
					String cGroup = accountp.getProperty(f.getFolderCreator() + ".group");
					if (vGroup != null && cGroup != null) {
						if ("*".equals(vGroup) || "*".equals(cGroup)) {
							return true;
						}
						String[] vgs = vGroup.split(";");
						String[] cgs = cGroup.split(";");
						for (String vs : vgs) {
							for (String cs : cgs) {
								if (vs.equals(cs)) {
									return true;
								}
							}
						}
					}
				}
				if (cl == 2) {
					// 若是“仅创建者”（2）文件夹，只允许创建者访问
					if (f.getFolderCreator().equals(account)) {
						return true;
					}
				}
			}
			return false;// 除了“公开的”文件夹外，匿名账户均无法访问
		}
	}

	/**
	 * 
	 * <h2>启动账户配置文件实时更新监听</h2>
	 * <p>
	 * 该方法负责启动对账户配置文件account.properties的修改监听，并自动载入最新配置，设计在应用运行时执行，应用关闭自动结束。
	 * </p>
	 * 
	 * @author 青阳龙野(kohgylw)
	 */
	public void startAccountRealTimeUpdateListener() {
		if (accountPropertiesUpdateDaemonThread == null) {
			final Path confPath = Paths.get(confdir);// 获取配置文件存放路径以对其中的变动进行监听
			accountPropertiesUpdateDaemonThread = new Thread(() -> {
				WatchService ws = null;
				while (true) {
					try {
						if (ws == null) {
							ws = confPath.getFileSystem().newWatchService();
							confPath.register(ws, StandardWatchEventKinds.ENTRY_MODIFY,
									StandardWatchEventKinds.ENTRY_DELETE, StandardWatchEventKinds.ENTRY_CREATE);
						}
						WatchKey wk = ws.take();
						List<WatchEvent<?>> es = wk.pollEvents();
						boolean hit = false;
						for (WatchEvent<?> we : es) {
							if (ACCOUNT_PROPERTIES_FILE.equals(we.context().toString())) {
								hit = true;
							}
						}
						wk.reset();
						if (hit) {
							try {
								reloadAccountPropertiesFromDisk();
							} catch (Exception reloadEx) {
								// 原子替换的瞬间可能读到不稳定状态，短暂等待后重试一次
								Printer.instance.print("警告：读取账户配置失败，将重试（" + reloadEx.getMessage() + "）。");
								Thread.sleep(150);
								try {
									reloadAccountPropertiesFromDisk();
								} catch (Exception again) {
									Printer.instance.print("错误：账户配置热更新失败，当前继续使用内存中的旧配置（"
											+ again.getMessage() + "）。");
								}
							}
						}
					} catch (InterruptedException ie) {
						break;
					} catch (java.nio.file.ClosedWatchServiceException cw) {
						ws = null;
						try {
							Thread.sleep(300);
						} catch (InterruptedException ie) {
							break;
						}
					} catch (Exception e) {
						// 监听级异常：重建 WatchService 后继续，避免一次意外导致热更新永久失效
						Printer.instance.print("警告：账户配置监听出现异常，正在重建监听（" + e.getMessage() + "）。");
						try {
							if (ws != null) {
								ws.close();
							}
						} catch (Exception ignored) {
						}
						ws = null;
						try {
							Thread.sleep(500);
						} catch (InterruptedException ie) {
							break;
						}
					}
				}
			}, "kiftd-account-reloader");
			accountPropertiesUpdateDaemonThread.setDaemon(true);
			accountPropertiesUpdateDaemonThread.start();
		}
	}

	/**
	 * 从磁盘重新加载 account.properties，并同步刷新 IP 规则与注册规则。
	 */
	private void reloadAccountPropertiesFromDisk() throws Exception {
		final File accountProp = new File(this.confdir + ACCOUNT_PROPERTIES_FILE);
		// 本进程刚保存过（mtime 不晚于最近保存时间）则无需回读，内存状态已是最新，避免并发覆盖
		final long mod = accountProp.isFile() ? accountProp.lastModified() : 0L;
		if (mod > 0L && mod <= lastSelfSaveAt) {
			return;
		}
		Printer.instance.print("正在更新账户配置信息...");
		if (accountProp.isFile() && accountProp.canRead()) {
			KiftdProperties fresh = new KiftdProperties();
			try (FileInputStream in = new FileInputStream(accountProp)) {
				fresh.load(in);
			}
			// 基础完整性校验：至少包含一个账户密码项，避免读到半截/空文件导致全部账户被清空
			boolean hasAccount = false;
			for (String k : fresh.stringPropertieNames()) {
				if (k.endsWith(".pwd")) {
					hasAccount = true;
					break;
				}
			}
			if (!hasAccount) {
				throw new IOException("账户配置文件内容为空或尚未写入完成");
			}
			synchronized (accountLock) {
				this.accountp = fresh;
			}
			initIPRules();
			initSignUpRules();
			Printer.instance.print("账户配置更新完成，已加载最新配置。");
		} else {
			synchronized (accountLock) {
				this.accountp = new KiftdProperties();
			}
			initIPRules();
			initSignUpRules();
			Printer.instance.print("警告：账户配置文件已被删除或无法读取，账户信息已清空。");
		}
	}

	/**
	 * 
	 * <h2>是否开启Https支持</h2>
	 * <p>
	 * 该方法将返回用户是否开启了https的设置项。
	 * </p>
	 * 
	 * @author 青阳龙野(kohgylw)
	 * @return boolean 是否开启
	 */
	public boolean openHttps() {
		return openHttps;
	}

	public String getHttpsKeyType() {
		return httpsKeyType;
	}

	public String getHttpsKeyFile() {
		return httpsKeyFile;
	}

	public String getHttpsKeyPass() {
		return httpsKeyPass;
	}

	public int getHttpsPort() {
		return httpsPort;
	}

	/**
	 * 
	 * <h2>获得某一账户的上传文件体积限制</h2>
	 * <p>
	 * 该方法用于判断指定用户上传的文件是否超过规定值。使用时需传入用户账户名字符串，返回该用户的最大上传限制。
	 * </p>
	 * 
	 * @author 青阳龙野(kohgylw)
	 * @param account java.lang.String 需要检查的账户名
	 * @return long 以byte为单位的最大阈值，若返回0则设置错误，若小于0则不限制。
	 */
	public long getUploadFileSize(String account) {
		String defaultMaxSizeP = accountp.getProperty("defaultMaxSize");
		if (account == null) {
			return getMaxSizeByString(defaultMaxSizeP);
		} else {
			String accountMaxSizeP = accountp.getProperty(account + ".maxSize");
			return accountMaxSizeP == null ? getMaxSizeByString(defaultMaxSizeP) : getMaxSizeByString(accountMaxSizeP);
		}
	}

	/**
	 * 
	 * <h2>上传文件大小设置值转化方法</h2>
	 * <p>
	 * 该方法用于将配置文件中的最大上传文件体积设置值转化为long类型的数值，例如当输入字符串“1
	 * KB”时，输出1024，输入“5GB”时，输出5368709120。
	 * </p>
	 * <p>
	 * 输入字符串格式规则：{数值}{存储单位（可选）}。其中，存储单位可使用下列字符串之一指代（不区分大小写）：
	 * </p>
	 * <ul>
	 * <li>KB 或 K</li>
	 * <li>MB 或 M</li>
	 * <li>GB 或 G</li>
	 * </ul>
	 * <p>
	 * 当不写存储单位时，则以“B”（byte）为单位进行转换。
	 * </p>
	 * 
	 * @author 青阳龙野(kohgylw)
	 * @param in java.lang.String 要转换的字符串内容，格式应为“{数值}{存储单位（可选）}”，例如“1024KB”或“10mb”。
	 * @return long 以Byte为单位计算的体积值，若为0则代表设置错误，若为负数则代表无限制
	 */
	private long getMaxSizeByString(String in) {
		long r = 0L;
		// 首先，判断是否为null，若是，则直接返回-1。
		if (in == null || in.length() <= 0) {
			return -1L;
		}
		// 接下来判断是否有单位，若字符串总长小于1，则必无单位，否则可能有单位。
		try {
			if (in.length() > 1) {
				String value = in.substring(0, in.length() - 1).trim();
				String unit = in.substring(in.length() - 1).toLowerCase();
				if (in.length() > 2) {
					if (in.toLowerCase().charAt(in.length() - 1) == 'b') {
						unit = in.substring(in.length() - 2, in.length() - 1).toLowerCase();
						value = in.substring(0, in.length() - 2).trim();
					}
				}
				switch (unit) {
				case "k":
					r = Integer.parseInt(value) * 1024L;
					break;
				case "m":
					r = Integer.parseInt(value) * 1048576L;
					break;
				case "g":
					r = Integer.parseInt(value) * 1073741824L;
					break;
				default:
					r = Integer.parseInt(in.trim());
					break;
				}
			} else {
				r = Integer.parseInt(in.trim());
			}
		} catch (Exception e) {
		}
		return r;
	}

	/**
	 * 
	 * <h2>获得某一账户的最大下载速率限制</h2>
	 * <p>
	 * 该方法用于限制用户的最大下载速度。使用时需传入用户账户名字符串，返回该用户的最大下载速度限制。
	 * </p>
	 * 
	 * @author 青阳龙野(kohgylw)
	 * @param account java.lang.String 需要获取限制的账户名
	 * @return long 最大下载速度限制，以B/s为单位
	 */
	public long getDownloadMaxRate(String account) {
		String defaultMaxRateP = accountp.getProperty("defaultMaxRate");
		if (account == null) {
			return getMaxRateByString(defaultMaxRateP);
		} else {
			String accountMaxRateP = accountp.getProperty(account + ".maxRate");
			return accountMaxRateP == null ? getMaxRateByString(defaultMaxRateP) : getMaxRateByString(accountMaxRateP);
		}
	}

	/**
	 * 
	 * <h2>下载限速设置值转化方法</h2>
	 * <p>
	 * 该方法用于将配置文件中的下载速度限制设置值转化为long类型的数值，例如当输入字符串“1”时，输出1024，输入“2MB”时，输出2097152。
	 * </p>
	 * <p>
	 * 输入字符串格式规则：{数值}{速率单位（可选）}。其中，速率单位可使用下列字符串之一指代（不区分大小写）：
	 * </p>
	 * <ul>
	 * <li>MB 或 M（代表MB/s）</li>
	 * <li>GB 或 G（代表GB/s）</li>
	 * </ul>
	 * <p>
	 * 当不写速率单位时，则以“KB/s”为单位进行转换。
	 * </p>
	 * 
	 * @author 青阳龙野(kohgylw)
	 * @param in java.lang.String 要转换的字符串内容，格式应为“{数值}{速率单位（可选）}”，例如“1024”或“10 mb”。
	 * @return long 以B/s为单位计算的下载速度，若为0则代表设置错误，若为负数则代表无限制
	 */
	private long getMaxRateByString(String in) {
		long r = 0L;
		// 首先，判断是否为null，若是，则直接返回-1。
		if (in == null || in.length() <= 0) {
			return -1L;
		}
		// 接下来判断是否有单位，若字符串总长小于1，则必无单位，否则可能有单位。
		try {
			if (in.length() > 1) {
				String value = in.substring(0, in.length() - 1).trim();
				String unit = in.substring(in.length() - 1).toLowerCase();
				if (in.length() > 2) {
					if (in.toLowerCase().charAt(in.length() - 1) == 'b') {
						unit = in.substring(in.length() - 2, in.length() - 1).toLowerCase();
						value = in.substring(0, in.length() - 2).trim();
					}
				}
				switch (unit) {
				case "k":
					r = Integer.parseInt(value) * 1024L;
					break;
				case "m":
					r = Integer.parseInt(value) * 1048576L;
					break;
				case "g":
					r = Integer.parseInt(value) * 1073741824L;
					break;
				default:
					r = Integer.parseInt(in.trim()) * 1024L;
					break;
				}
			} else {
				r = Integer.parseInt(in.trim()) * 1024L;
			}
		} catch (Exception e) {
		}
		return r;
	}

	public List<String> getAllAddedAuthFoldersId() {
		List<String> foldersId = new ArrayList<>();
		for (Iterator<String> it = accountp.stringPropertieNames().iterator(); it.hasNext();) {
			String config = it.next();
			int index = config.lastIndexOf(".auth.");
			if (index >= 0) {
				foldersId.add(config.substring(index + 6));
			}
		}
		return foldersId;
	}

	public boolean removeAddedAuthByFolderId(List<String> fIds) {
		if (fIds == null || fIds.size() == 0) {
			return false;
		}
		Set<String> configs = accountp.stringPropertieNames();
		List<String> invalidConfigs = new ArrayList<>();
		for (String fId : fIds) {
			for (String config : configs) {
				if (config.endsWith(".auth." + fId)) {
					invalidConfigs.add(config);
				}
			}
		}
		synchronized (accountLock) {
			for (String config : invalidConfigs) {
				accountp.removeProperty(config);
			}
			try (FileOutputStream accountSettingOut = new FileOutputStream(this.confdir + ACCOUNT_PROPERTIES_FILE)) {
				accountp.store(accountSettingOut, null);
				return true;
			} catch (Exception e) {
				Printer.instance.print("错误：更新账户配置文件时出现错误，请立即检查账户配置文件。");
				return false;
			}
		}
	}

	/**
	 * 
	 * <h2>是否允许用户修改密码</h2>
	 * <p>
	 * 判断是否允许用户修改密码，若允许则开启用户修改密码功能。
	 * </p>
	 * 
	 * @author 青阳龙野(kohgylw)
	 * @return boolean 允许则返回true，否则返回false
	 */
	public boolean isAllowChangePassword() {
		return allowChangePassword;
	}

	/**
	 * 
	 * <h2>是否开启永久资源链接</h2>
	 * <p>
	 * 判断是否开启永久资源链接，若开启则提供每个可下载文件的外部链接。
	 * </p>
	 * 
	 * @author 青阳龙野(kohgylw)
	 * @return boolean 开启则返回true，否则返回false
	 */
	public boolean isOpenFileChain() {
		return openFileChain;
	}

	/**
	 * 
	 * <h2>是否允许注册新账户</h2>
	 * <p>
	 * 判断是否允许注册新账户，若允许则访问者可以自由注册新的账户。
	 * </p>
	 * 
	 * @author 青阳龙野(kohgylw)
	 * @return boolean 允许则返回true，否则返回false
	 */
	public boolean isAllowSignUp() {
		return allowSignUp;
	}

	/**
	 * 
	 * <h2>将指定账户的密码修改为新密码</h2>
	 * <p>
	 * 该操作将修改已存在的账户的密码并写入账户配置文件中生效，该操作仅进行写入而不对新密码进行格式检查。
	 * </p>
	 * 
	 * @author 青阳龙野(kohgylw)
	 * @param account     java.lang.String 账户ID，该账户必须已经存在，否则会导致修改失败
	 * @param newPassword java.lang.String 新密码，必须不为null，否则会导致修改失败
	 * @return boolean 操作是否成功，成功则返回true
	 */
	public boolean changePassword(String account, String newPassword) throws Exception {
		String key = findAccountKey(account);
		if (key != null && newPassword != null) {
			synchronized (accountLock) {
				accountp.setProperty(key + ".pwd", PasswordUtil.hash(newPassword));
				accountp.setProperty(key + ".pwdChangedAt", String.valueOf(System.currentTimeMillis()));
				accountp.removeProperty(key + ".mustChangePwd");
				saveAccountProperties();
				return true;
			}
		}
		return false;
	}

	/**
	 * 是否需要强制修改密码（首次登录/管理员重置后）或密码已过期。
	 */
	public boolean isForcePasswordChange(final String account) {
		String key = findAccountKey(account);
		if (key == null) {
			return false;
		}
		if ("true".equalsIgnoreCase(accountp.getProperty(key + ".mustChangePwd"))) {
			return true;
		}
		int days = getPasswordExpireDays();
		if (days <= 0) {
			return false;
		}
		String changed = accountp.getProperty(key + ".pwdChangedAt");
		if (changed == null || changed.trim().isEmpty()) {
			return false;
		}
		try {
			long t = Long.parseLong(changed.trim());
			return System.currentTimeMillis() - t > days * 86400000L;
		} catch (Exception e) {
			return false;
		}
	}

	/**
	 * 标记账户下次登录必须修改密码（管理员新建/重置账户时可选）。
	 */
	public boolean setMustChangePassword(final String account, final boolean must) {
		final String key = findAccountKey(account);
		if (key == null) {
			return false;
		}
		synchronized (accountLock) {
			if (must) {
				accountp.setProperty(key + ".mustChangePwd", "true");
			} else {
				accountp.removeProperty(key + ".mustChangePwd");
			}
			try {
				saveAccountProperties();
				return true;
			} catch (Exception e) {
				return false;
			}
		}
	}

	/**
	 * 
	 * <h2>判断IP地址是否符合访问规则</h2>
	 * <p>
	 * 判断传入的IP是否允许访问。
	 * </p>
	 * 
	 * @author 青阳龙野(kohgylw)
	 * @param ipAddr java.lang.String 要判断的IP地址
	 * @return boolean 该地址是否被禁用，被禁用则返回true
	 */
	public boolean filterAccessIP(String ipAddr) {
		return enableIPRule == true ? ipAllowOrBanned ^ ipRoster.contains(ipAddr) : false;
	}

	/**
	 * 
	 * <h2>判断是否启用IP访问规则</h2>
	 * <p>
	 * 该方法用于判断是否启用IP访问规则，若未启用则无需进行IP过滤。
	 * </p>
	 * 
	 * @author 青阳龙野(kohgylw)
	 * @return boolean 启用则返回true，否则返回false
	 */
	public boolean enableIPRule() {
		return enableIPRule;
	}

	// 从账户配置文件中加载IP访问规则
	private void initIPRules() {
		// 初始化IP访问规则
		ipRoster.clear();
		String ipRosterSetting = accountp.getProperty("IP.allow");
		if (ipRosterSetting != null && ipRosterSetting.length() > 0) {
			ipAllowOrBanned = false;
			enableIPRule = true;
			ipRoster.addAll(Arrays.asList(ipRosterSetting.split(";")));
			return;
		}
		ipRosterSetting = accountp.getProperty("IP.banned");
		if (ipRosterSetting != null && ipRosterSetting.length() > 0) {
			ipAllowOrBanned = true;
			enableIPRule = true;
			ipRoster.addAll(Arrays.asList(ipRosterSetting.split(";")));
			return;
		}
		enableIPRule = false;
	}

	// 从配置文件中加载账户注册规则
	private void initSignUpRules() {
		final String modeConf = this.serverp.getProperty("signup.mode");
		if (modeConf != null && modeConf.trim().length() > 0) {
			String m = modeConf.trim().toUpperCase(Locale.ROOT);
			if (!m.equals("OPEN") && !m.equals("REVIEW") && !m.equals("INVITE") && !m.equals("CLOSE")) {
				m = "CLOSE";
			}
			this.signupMode = m;
			this.allowSignUp = !m.equals("CLOSE");
		} else {
			// 兼容旧版：account.properties 中存在 authSignup 或 groupSignup 即视为开放注册
			final String legacyAuth = this.accountp.getProperty("authSignup");
			final String legacyGroup = this.accountp.getProperty("groupSignup");
			if (legacyAuth != null || legacyGroup != null) {
				this.signupMode = "OPEN";
				this.allowSignUp = true;
			} else {
				this.signupMode = "CLOSE";
				this.allowSignUp = false;
			}
		}
		final String confAuth = this.serverp.getProperty("signup.auth");
		final String legacyAuth = this.accountp.getProperty("authSignup");
		this.signUpAuth = confAuth != null && confAuth.trim().length() > 0 ? sanitizeAuth(confAuth)
				: (legacyAuth != null ? sanitizeAuth(legacyAuth) : "lcudrm");
		final String confGroup = this.serverp.getProperty("signup.group");
		final String legacyGroup = this.accountp.getProperty("groupSignup");
		this.signUpGroup = confGroup != null ? confGroup.trim() : (legacyGroup == null ? "" : legacyGroup.trim());
		this.signupDefaultAuth = this.signUpAuth;
		this.signupDefaultGroup = this.signUpGroup;
		final String invite = this.serverp.getProperty("signup.invite");
		this.signupInviteCode = invite == null ? "" : invite.trim();
	}

	/**
	 * 加载站点外观与安全策略相关的扩展配置并做合法性校验。
	 */
	private void loadSiteConfig() {
		String title = trimOr(this.serverp.getProperty("site.title"), DEFAULT_SITE_TITLE);
		if (title.length() > 40) {
			title = title.substring(0, 40);
		}
		this.siteTitle = title;
		String subtitle = trimOr(this.serverp.getProperty("site.subtitle"), DEFAULT_SITE_SUBTITLE);
		if (subtitle.length() > 60) {
			subtitle = subtitle.substring(0, 60);
		}
		this.siteSubtitle = subtitle;
		String bg = trimOr(this.serverp.getProperty("site.background"), "");
		if (bg.length() > 0 && !(bg.startsWith("http://") || bg.startsWith("https://") || bg.startsWith("/"))) {
			bg = "";
		}
		if (bg.length() > 500) {
			bg = bg.substring(0, 500);
		}
		this.siteBackground = bg;
		String accent = trimOr(this.serverp.getProperty("site.accent"), DEFAULT_SITE_ACCENT);
		if (!accent.matches("^#[0-9a-fA-F]{6}$")) {
			accent = DEFAULT_SITE_ACCENT;
		}
		this.siteAccent = accent;
		String ann = trimOr(this.serverp.getProperty("site.announcement"), "");
		if (ann.length() > 500) {
			ann = ann.substring(0, 500);
		}
		this.siteAnnouncement = ann;
		String footer = trimOr(this.serverp.getProperty("site.footer"), "");
		if (footer.length() > 200) {
			footer = footer.substring(0, 200);
		}
		this.siteFooter = footer;
		String loginText = trimOr(this.serverp.getProperty("site.loginText"), "");
		if (loginText.length() > 200) {
			loginText = loginText.substring(0, 200);
		}
		this.siteLoginText = loginText;
		List<String> bgs = new ArrayList<>();
		String bgRaw = this.serverp.getProperty("site.backgrounds");
		if (bgRaw != null) {
			for (String line : bgRaw.split("\\r?\\n")) {
				String u = line.trim();
				if (!u.isEmpty() && u.length() <= 500 && (u.startsWith("http://") || u.startsWith("https://") || u.startsWith("/"))
						&& !u.matches(".*\\s.*") && u.indexOf('"') < 0 && u.indexOf('\\') < 0) {
					bgs.add(u);
					if (bgs.size() >= 8) {
						break;
					}
				}
			}
		}
		this.siteBackgrounds = bgs;
		int minLen = 6;
		String minLenConf = this.serverp.getProperty("password.minLength");
		if (minLenConf != null) {
			try {
				minLen = Integer.parseInt(minLenConf.trim());
			} catch (Exception e) {
				minLen = 6;
			}
		}
		if (minLen < 4) {
			minLen = 4;
		}
		if (minLen > 32) {
			minLen = 32;
		}
		this.passwordMinLength = minLen;
		initSignUpRules();
	}

	private static String trimOr(String v, String def) {
		if (v == null) {
			return def;
		}
		v = v.trim();
		return v.length() == 0 ? def : v;
	}

	/**
	 * 更新站点外观与注册策略配置（供管理端与设置窗口调用）。
	 *
	 * @param values 支持的键：site.title, site.subtitle, site.background, site.accent,
	 *               site.announcement, site.footer, signup.mode, signup.invite, signup.auth,
	 *               signup.group, password.minLength
	 * @return 是否保存成功
	 */
	public synchronized boolean updateSiteConfig(final Map<String, String> values) {
		if (values == null || values.isEmpty()) {
			return true;
		}
		// 先完整校验，全部合法后再写入，避免“失败但部分生效”
		Map<String, String> updates = new LinkedHashMap<>();
		for (Map.Entry<String, String> en : values.entrySet()) {
			String k = en.getKey();
			if (k == null) {
				continue;
			}
			String v = en.getValue() == null ? "" : en.getValue().trim();
			switch (k) {
			case "site.title":
				if (v.length() > 40) {
					return false;
				}
				updates.put(k, v);
				break;
			case "site.subtitle":
				if (v.length() > 60) {
					return false;
				}
				updates.put(k, v);
				break;
			case "site.background":
				if (v.length() > 500) {
					return false;
				}
				if (!v.isEmpty() && !(v.startsWith("http://") || v.startsWith("https://") || v.startsWith("/"))) {
					return false;
				}
				if (v.indexOf('"') >= 0 || v.indexOf('\\') >= 0 || v.matches(".*\\s.*")) {
					return false;
				}
				updates.put(k, v);
				break;
			case "site.accent":
				if (!v.matches("^#[0-9a-fA-F]{6}$")) {
					return false;
				}
				updates.put(k, v);
				break;
			case "site.announcement":
				if (v.length() > 500) {
					return false;
				}
				updates.put(k, v);
				break;
			case "site.footer":
				if (v.length() > 200) {
					return false;
				}
				updates.put(k, v);
				break;
			case "site.loginText":
				if (v.length() > 200) {
					return false;
				}
				updates.put(k, v);
				break;
			case "site.backgrounds": {
				if (v.length() > 2000) {
					return false;
				}
				List<String> urls = new ArrayList<>();
				for (String line : v.split("\\r?\\n")) {
					String u = line.trim();
					if (u.isEmpty()) {
						continue;
					}
					if (urls.size() >= 8 || u.length() > 500
							|| !(u.startsWith("http://") || u.startsWith("https://") || u.startsWith("/"))
							|| u.matches(".*\\s.*") || u.indexOf('"') >= 0 || u.indexOf('\\') >= 0) {
						return false;
					}
					urls.add(u);
				}
				updates.put(k, String.join("\n", urls));
				break;
			}
			case "signup.mode": {
				String m = v.toUpperCase(Locale.ROOT);
				if (!m.equals("OPEN") && !m.equals("REVIEW") && !m.equals("INVITE") && !m.equals("CLOSE")) {
					return false;
				}
				updates.put(k, m);
				break;
			}
			case "signup.invite":
				if (v.length() > 64) {
					return false;
				}
				updates.put(k, v);
				break;
			case "signup.auth": {
				String a = sanitizeAuth(v);
				updates.put(k, a.isEmpty() ? "l" : a);
				break;
			}
			case "signup.group":
				if (v.length() > 100) {
					return false;
				}
				updates.put(k, v);
				break;
			case "password.minLength":
				try {
					int n = Integer.parseInt(v);
					if (n < 4 || n > 32) {
						return false;
					}
					updates.put(k, String.valueOf(n));
				} catch (Exception e) {
					return false;
				}
				break;
			default:
				break;
			}
		}
		if (updates.isEmpty()) {
			return true;
		}
		// 邀请码模式下必须存在非空邀请码
		String mode = updates.containsKey("signup.mode") ? updates.get("signup.mode") : getSignupMode();
		String invite = updates.containsKey("signup.invite") ? updates.get("signup.invite") : getSignupInviteCode();
		if ("INVITE".equals(mode) && invite.trim().isEmpty()) {
			return false;
		}
		Map<String, String> before = new LinkedHashMap<>();
		for (String k : updates.keySet()) {
			before.put(k, this.serverp.getProperty(k));
		}
		for (Map.Entry<String, String> en : updates.entrySet()) {
			this.serverp.setProperty(en.getKey(), en.getValue());
		}
		if (!saveServerProperties()) {
			for (Map.Entry<String, String> en : before.entrySet()) {
				if (en.getValue() == null) {
					this.serverp.removeProperty(en.getKey());
				} else {
					this.serverp.setProperty(en.getKey(), en.getValue());
				}
			}
			loadSiteConfig();
			return false;
		}
		loadSiteConfig();
		Printer.instance.print("站点配置已更新。");
		return true;
	}

	/**
	 * 将 server.properties 原子写入磁盘。
	 */
	public boolean saveServerProperties() {
		File target = new File(this.confdir + SERVER_PROPERTIES_FILE);
		File tmp = new File(this.confdir + SERVER_PROPERTIES_FILE + ".tmp");
		try {
			try (FileOutputStream out = new FileOutputStream(tmp)) {
				this.serverp.store(out, "<This is the kiftd server setting file. >");
			}
			try {
				Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING,
						StandardCopyOption.ATOMIC_MOVE);
			} catch (Exception e) {
				Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
			}
			return true;
		} catch (Exception e) {
			Printer.instance.print("错误：更新服务器设置失败，无法存入设置文件。");
			return false;
		}
	}

	/**
	 * 
	 * <h2>注册新账户</h2>
	 * <p>
	 * 该方法用于在账户配置文件中写入一个新账户设置并设置新账户的权限。注意：该方法不对写入的账户名和密码进行格式检查。
	 * </p>
	 * 
	 * @author 青阳龙野(kohgylw)
	 * @param newAccount  java.lang.String 要写入的新账户名
	 * @param newPassword java.lang.String 新账户的密码
	 * @return boolean 是否写入成功。仅当账户名不存在且写入成功时返回true，否则返回false
	 * @throws Exception 写入时发生的异常
	 */
	public boolean createNewAccount(String newAccount, String newPassword) throws Exception {
		return createNewAccount(newAccount, newPassword, null, null, null, null, null, null);
	}

	/**
	 * 创建新账户（存储 PBKDF2 散列密码并写入注册资料）。
	 *
	 * @param status 账户状态：active / pending；传 null 时根据注册模式决定
	 */
	public boolean createNewAccount(String newAccount, String newPassword, String role, String status, String auth,
			String group, String nickname, String email) throws Exception {
		if (newAccount == null || newPassword == null) {
			return false;
		}
		if (foundAccount(newAccount)) {
			return false;
		}
		final String name = newAccount.trim();
		if (!name.matches("[A-Za-z0-9_][A-Za-z0-9_.-]{2,23}")) {
			return false;
		}
		final String r = (role == null || role.trim().isEmpty()) ? "user" : role.trim().toLowerCase(Locale.ROOT);
		String st = status;
		if (st == null || st.trim().isEmpty()) {
			st = isSignUpNeedsReview() ? "pending" : "active";
		}
		final String cleanAuth = sanitizeAuth(auth == null ? this.signUpAuth : auth);
		final String grp = group == null ? this.signUpGroup : group;
		synchronized (accountLock) {
			accountp.setProperty(name + ".pwd", PasswordUtil.hash(newPassword));
			accountp.setProperty(name + ".role", r.equals("admin") ? "user" : r);
			accountp.setProperty(name + ".status", st);
			if (cleanAuth.length() > 0) {
				accountp.setProperty(name + ".auth", cleanAuth);
			}
			if (grp != null && grp.length() > 0) {
				accountp.setProperty(name + ".group", grp);
			}
			if (nickname != null && nickname.trim().length() > 0) {
				accountp.setProperty(name + ".nickname", nickname.trim());
			}
			if (email != null && email.trim().length() > 0) {
				accountp.setProperty(name + ".email", email.trim());
			}
			accountp.setProperty(name + ".createdAt",
					new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date()));
			saveAccountProperties();
			return true;
		}
	}

	/**
	 * 
	 * <h2>获取允许扩展存储区的最大数量</h2>
	 * <p>
	 * 该方法用于获得系统允许创建的扩展存储区最大数目。
	 * </p>
	 * 
	 * @author 青阳龙野(kohgylw)
	 * @return int 扩展存储区最大数目
	 */
	public int getMaxExtendstoresNum() {
		return MAX_EXTENDSTORES_NUM;
	}

	/**
	 * 
	 * <h2>是否启用IP地址的XFF解析功能</h2>
	 * <p>
	 * 该功能用于返回是否禁用了IP地址的XFF解析功能。
	 * </p>
	 * 
	 * @author 青阳龙野(kohgylw)
	 * @return boolean 启用返回true，否则返回false
	 */
	public boolean isIpXFFAnalysis() {
		return ipXFFAnalysis;
	}

	/**
	 * 
	 * <h2>判断用户是否启用了在线解码功能</h2>
	 * <p>
	 * 该方法用于判断用户是否启用视频播放的在线解码功能。
	 * </p>
	 * 
	 * @author 青阳龙野(kohgylw)
	 * @return boolean 启用则返回true，否则返回false
	 */
	public boolean isEnableFFMPEG() {
		return enableFFMPEG;
	}

	/**
	 * 
	 * <h2>判断用户是否启用了“打包下载”功能</h2>
	 * <p>
	 * 该方法用于判断用户是否启用“打包下载”功能。
	 * </p>
	 * 
	 * @author 青阳龙野(kohgylw)
	 * @return boolean 启用则返回true，否则返回false
	 */
	public boolean isEnableDownloadByZip() {
		return enableDownloadByZip;
	}

	/**
	 * 
	 * <h2>判断用户是否启用了WebDAV功能</h2>
	 * <p>
	 * 判断用户是否启用了WebDAV功能。
	 * </p>
	 * 
	 * @author 青阳龙野(kohgylw)
	 * @return boolean 启用则返回true，否则返回false
	 */
	public boolean isEnableWebDAV() {
		return enableWebDAV;
	}

	/**
	 * 
	 * <h2>获取删除留档路径</h2>
	 * <p>
	 * 该方法返回删除留档路径（绝对路径），用以将删除的文件归档至该文件夹内。
	 * </p>
	 * 
	 * @author 青阳龙野(kohgylw)
	 * @return java.lang.String 归档文件夹的绝对路径。如果未启用此功能则返回null
	 */
	public String getRecycleBinPath() {
		return recycleBinPath;
	}

	/**
	 * 
	 * <h2>判断某一账户是否具备超级权限</h2>
	 * <p>
	 * 该方法用于判断某一账户是否具备超级权限，该权限在账户配置文件中由“{账户名}.privilege=S”指定。
	 * </p>
	 * 
	 * @param account 要检查的账户名，例如“admin”。
	 * @author 青阳龙野(kohgylw)
	 * @version 1.0
	 * @return boolean 该账户若具备超级权限则返回true，否则返回false。若账户名为null也返回false。
	 *
	 */
	private boolean hasSuperAuth(String account) {
		return isSuperAdmin(account);
	}

	// ===== 站点外观 / 注册策略 getter =====
	public String getSiteTitle() {
		return siteTitle == null ? DEFAULT_SITE_TITLE : siteTitle;
	}

	public String getSiteSubtitle() {
		return siteSubtitle == null ? DEFAULT_SITE_SUBTITLE : siteSubtitle;
	}

	public String getSiteBackground() {
		return siteBackground == null ? "" : siteBackground;
	}

	public String getSiteAccent() {
		return siteAccent == null ? DEFAULT_SITE_ACCENT : siteAccent;
	}

	public String getSiteAnnouncement() {
		return siteAnnouncement == null ? "" : siteAnnouncement;
	}

	public String getSiteFooter() {
		return siteFooter == null ? "" : siteFooter;
	}

	public String getSiteLoginText() {
		return siteLoginText == null ? "" : siteLoginText;
	}

	public List<String> getSiteBackgrounds() {
		return siteBackgrounds == null ? new ArrayList<>() : new ArrayList<>(siteBackgrounds);
	}

	/**
	 * 新密码复杂度策略开关（需同时包含大写、小写与数字）。
	 */
	public boolean isPasswordComplexRequired() {
		return "true".equalsIgnoreCase(serverp.getProperty("password.requireComplex"));
	}

	/**
	 * 密码有效期（天），0 表示永不过期。
	 */
	public int getPasswordExpireDays() {
		try {
			int d = Integer.parseInt(serverp.getProperty("password.expireDays", "0").trim());
			return Math.max(0, Math.min(3650, d));
		} catch (Exception e) {
			return 0;
		}
	}

	public String getSignupMode() {
		return signupMode == null ? DEFAULT_SIGNUP_MODE : signupMode;
	}

	public boolean isSignUpNeedsReview() {
		return "REVIEW".equalsIgnoreCase(getSignupMode());
	}

	public boolean isSignUpNeedsInvite() {
		return "INVITE".equalsIgnoreCase(getSignupMode());
	}

	public String getSignupInviteCode() {
		return signupInviteCode == null ? "" : signupInviteCode;
	}

	public String getSignupAuth() {
		return signUpAuth == null ? "lcudrm" : signUpAuth;
	}

	public String getSignupGroup() {
		return signUpGroup == null ? "" : signUpGroup;
	}

	public int getPasswordMinLength() {
		return passwordMinLength <= 0 ? 6 : passwordMinLength;
	}

	public boolean isLegacySignupMode() {
		return this.serverp != null && this.serverp.getProperty("signup.mode") == null;
	}

	/**
	 * 
	 * <h2>获取导入账户名</h2>
	 * <p>
	 * 该方法用于获取在“文件”功能中执行导入操作时，应为导入内容设置的账户名称。
	 * 该项目由账户配置文件中的“import.account”项设置，例如“import.account=admin”。
	 * </p>
	 * 
	 * @author 青阳龙野(kohgylw)
	 * @version 1.0
	 * @return String 账户配置文件中设置的导入账户名，若无此设置或此项设置的值为空则返回默认值“SYS_IN”。
	 *
	 */
	public String getImportAccount() {
		String importAccount = accountp.getProperty("import.account");
		if (importAccount != null && importAccount.length() > 0) {
			return importAccount;
		} else {
			return DEFAULT_IMPORT_ACCOUNT;
		}
	}


	// ===== 回收站 / 空间配额 / TOTP / SMTP 扩展配置 =====

	/**
	 * 网页回收站保留天数；0 表示关闭回收站（直接物理删除）。
	 */
	public int getRecycleRetentionDays() {
		return recycleRetentionDays;
	}

	/**
	 * 全局默认空间配额（byte）；<=0 表示不限制。
	 */
	public long getDefaultQuotaBytes() {
		return normalizeQuota(getMaxSizeByString(this.accountp.getProperty("defaultQuota")));
	}

	/**
	 * 指定账户的空间配额（byte）；账户未单独设置时回退到全局默认；<=0 表示不限制。
	 */
	public long getQuotaBytes(final String account) {
		if (account != null) {
			String key = findAccountKey(account);
			if (key != null) {
				String own = this.accountp.getProperty(key + ".quota");
				if (own != null && !own.trim().isEmpty()) {
					return normalizeQuota(getMaxSizeByString(own));
				}
			}
		}
		return getDefaultQuotaBytes();
	}

	private static long normalizeQuota(long v) {
		return v > 0L ? v : -1L;
	}

	/**
	 * 账户当前已用空间（逻辑字节数，按文件节点 file_creator 汇总；共享块按逻辑大小计）。
	 */
	public long getUsedBytes(final String account) {
		if (account == null) {
			return 0L;
		}
		return ExtraDb.queryLong(
				"SELECT COALESCE(SUM(CAST(file_size AS DECIMAL(20,0))),0) FROM FILE WHERE file_creator = ?", account);
	}

	// ----- 管理员两步验证（TOTP） -----
	public String getTotpSecret(final String account) {
		String key = findAccountKey(account);
		if (key == null) {
			return null;
		}
		return this.accountp.getProperty(key + ".totp.secret");
	}

	public boolean isTotpEnabled(final String account) {
		String key = findAccountKey(account);
		if (key == null) {
			return false;
		}
		String sec = this.accountp.getProperty(key + ".totp.secret");
		return sec != null && sec.length() > 0 && "true".equalsIgnoreCase(this.accountp.getProperty(key + ".totp.enabled"));
	}

	public synchronized boolean setTotp(final String account, final String secret, final boolean enabled) {
		final String key = findAccountKey(account);
		if (key == null) {
			return false;
		}
		synchronized (accountLock) {
			if (enabled) {
				if (secret == null || secret.length() < 16) {
					return false;
				}
				this.accountp.setProperty(key + ".totp.secret", secret);
				this.accountp.setProperty(key + ".totp.enabled", "true");
			} else {
				this.accountp.removeProperty(key + ".totp.secret");
				this.accountp.removeProperty(key + ".totp.enabled");
			}
			try {
				saveAccountProperties();
				return true;
			} catch (Exception e) {
				return false;
			}
		}
	}

	// ----- SMTP 邮件配置（持久化于 server.properties） -----
	public Map<String, Object> getMailSettings() {
		Map<String, Object> m = new LinkedHashMap<>();
		m.put("host", trimOrDefault(serverp.getProperty("smtp.host"), ""));
		m.put("port", parseIntOrDefault(serverp.getProperty("smtp.port"), 25));
		m.put("secure", trimOrDefault(serverp.getProperty("smtp.secure"), "none"));
		m.put("user", trimOrDefault(serverp.getProperty("smtp.user"), ""));
		m.put("from", trimOrDefault(serverp.getProperty("smtp.from"), ""));
		m.put("siteUrl", trimOrDefault(serverp.getProperty("site.url"), ""));
		m.put("passwordSet", serverp.getProperty("smtp.password") != null
				&& serverp.getProperty("smtp.password").length() > 0);
		return m;
	}

	public String getSmtpHost() { return trimOrDefault(serverp.getProperty("smtp.host"), ""); }
	public int getSmtpPort() { return parseIntOrDefault(serverp.getProperty("smtp.port"), 25); }
	public String getSmtpSecure() { return trimOrDefault(serverp.getProperty("smtp.secure"), "none"); }
	public String getSmtpUser() { return trimOrDefault(serverp.getProperty("smtp.user"), ""); }
	public String getSmtpPassword() { return serverp.getProperty("smtp.password", ""); }
	public String getSmtpFrom() { return trimOrDefault(serverp.getProperty("smtp.from"), ""); }
	public String getSiteUrl() { return trimOrDefault(serverp.getProperty("site.url"), ""); }

	public synchronized String updateMailSettings(final Map<String, String> values) {
		if (values == null) {
			return "invalidrequest";
		}
		Map<String, String> updates = new LinkedHashMap<>();
		if (values.containsKey("host")) {
			String v = values.get("host") == null ? "" : values.get("host").trim();
			if (v.length() > 200 || v.matches(".*\\s.*")) {
				return "invalidmailhost";
			}
			updates.put("smtp.host", v);
		}
		if (values.containsKey("port")) {
			try {
				int p = Integer.parseInt(values.get("port").trim());
				if (p < 1 || p > 65535) {
					return "invalidmailport";
				}
				updates.put("smtp.port", String.valueOf(p));
			} catch (Exception e) {
				return "invalidmailport";
			}
		}
		if (values.containsKey("secure")) {
			String v = values.get("secure").trim().toLowerCase(Locale.ROOT);
			if (!v.equals("none") && !v.equals("ssl") && !v.equals("starttls")) {
				return "invalidmailsecure";
			}
			updates.put("smtp.secure", v);
		}
		if (values.containsKey("user")) {
			String v = values.get("user") == null ? "" : values.get("user").trim();
			if (v.length() > 200) {
				return "invalidmailuser";
			}
			updates.put("smtp.user", v);
		}
		if (values.containsKey("password") && values.get("password") != null && !values.get("password").isEmpty()) {
			updates.put("smtp.password", values.get("password"));
		}
		if (values.containsKey("from")) {
			String v = values.get("from") == null ? "" : values.get("from").trim();
			if (v.length() > 200) {
				return "invalidmailfrom";
			}
			updates.put("smtp.from", v);
		}
		if (values.containsKey("siteUrl")) {
			String v = values.get("siteUrl") == null ? "" : values.get("siteUrl").trim();
			if (!v.isEmpty() && !(v.startsWith("http://") || v.startsWith("https://"))) {
				return "invalidmailurl";
			}
			if (v.length() > 300) {
				return "invalidmailurl";
			}
			updates.put("site.url", v);
		}
		if (updates.isEmpty()) {
			return null;
		}
		Map<String, String> before = new LinkedHashMap<>();
		for (String k : updates.keySet()) {
			before.put(k, this.serverp.getProperty(k));
		}
		for (Map.Entry<String, String> en : updates.entrySet()) {
			this.serverp.setProperty(en.getKey(), en.getValue());
		}
		if (!saveServerProperties()) {
			for (Map.Entry<String, String> en : before.entrySet()) {
				if (en.getValue() == null) {
					this.serverp.removeProperty(en.getKey());
				} else {
					this.serverp.setProperty(en.getKey(), en.getValue());
				}
			}
			return "savefailed";
		}
		return null;
	}

	/**
	 * 从磁盘重新加载 server.properties 与 account.properties 并立即校验、应用动态字段。
	 * 用于备份恢复后重载配置；端口/存储路径等启动项需重启后生效（可通过 getRestartRequiredKeys 检测）。
	 */
	public synchronized boolean reloadConfigFromDisk() {
		try {
			KiftdProperties freshServer = new KiftdProperties();
			try (FileInputStream in = new FileInputStream(new File(this.confdir + SERVER_PROPERTIES_FILE))) {
				freshServer.load(in);
			}
			KiftdProperties oldServer = this.serverp;
			Map<String, String> oldSnapshot = this.activeRestartSnapshot;
			this.serverp = freshServer;
			int status = testServerPropertiesAndEffect();
			if (status != LEGAL_PROPERTIES) {
				// 新配置无效则回滚内存配置
				this.serverp = oldServer;
				testServerPropertiesAndEffect();
				this.propertiesStatus = status;
				return false;
			}
			this.propertiesStatus = LEGAL_PROPERTIES;
			// 保留旧运行态快照，使端口/存储路径等启动项变更在后台显示为“待重启生效”
			if (oldSnapshot != null && !oldSnapshot.isEmpty()) {
				this.activeRestartSnapshot = oldSnapshot;
			}
			this.lastSelfSaveAt = 0L;
			reloadAccountPropertiesFromDisk();
			return true;
		} catch (Exception e) {
			return false;
		}
	}
}
