package kohgylw.kiftd.server.util;

import org.springframework.stereotype.*;
import javax.annotation.*;
import kohgylw.kiftd.server.mapper.*;
import kohgylw.kiftd.printer.Printer;
import kohgylw.kiftd.server.enumeration.*;
import javax.servlet.http.*;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import kohgylw.kiftd.server.model.*;

import java.io.*;

/**
 * 
 * <h2>日志生成工具</h2>
 * <p>
 * 该工具用于生成日志文件并在其中添加标准化日志。
 * </p>
 * 
 * @author 青阳龙野(kohgylw)
 * @version 1.0
 */
@Component
public class LogUtil {

	@Resource
	private FolderUtil fu;
	@Resource
	private FolderMapper fm;
	@Resource
	private NodeMapper fim;
	@Resource
	private IpAddrGetter idg;
	@Resource
	private FileBlockUtil fbu;

	private ExecutorService writerThread;
	private java.io.Writer writer;
	private String logName;

	private String sep = "";
	private String logs = "";

	public LogUtil() {
		sep = File.separator;
		logs = ConfigureReader.instance().getPath() + sep + "logs";
		writerThread = Executors.newSingleThreadExecutor();
		File l = new File(logs);
		if (!l.exists()) {
			l.mkdir();
		} else {
			if (!l.isDirectory()) {
				l.delete();
				l.mkdir();
			}
		}
	}

	/**
	 * 以格式化记录异常信息
	 * <p>
	 * 创建日志文件并写入异常信息，当同日期的日志文件存在时，则在其后面追加该信息
	 * </p>
	 * 
	 * @param e Exception 需要记录的异常对象
	 */
	public void writeException(Exception e) {
		if (ConfigureReader.instance().inspectLogLevel(LogLevel.Runtime_Exception)) {
			StringBuffer exceptionInfo = new StringBuffer(e.toString());
			StackTraceElement[] stes = e.getStackTrace();
			for (int i = 0; i < stes.length && i < 10; i++) {
				StackTraceElement ste = stes[i];
				exceptionInfo.append("\r\n	at " + ste.getClassName() + "." + ste.getMethodName() + "("
						+ ste.getFileName() + ":" + ste.getLineNumber() + ")");
			}
			if (stes.length > 10) {
				exceptionInfo.append("\r\n......");
			}
			writeToLog("Exception", exceptionInfo.toString());
		}
	}

	/**
	 * 以格式化记录新建文件夹日志
	 * <p>
	 * 写入新建文件夹信息，包括操作者、路劲及新文件夹名称
	 * </p>
	 */
	public void writeCreateFolderEvent(String account, String ip, Folder f) {
		if (ConfigureReader.instance().inspectLogLevel(LogLevel.Event)) {
			if (account == null || account.length() == 0) {
				account = "Anonymous";
			}
			String a = account;// 方便下方使用终态操作
			writerThread.execute(() -> {
				List<Folder> l = fu.getParentList(f.getFolderId());
				String pl = new String();
				for (Folder i : l) {
					pl = pl + i.getFolderName() + "/";
				}
				String content = ">IP [" + ip + "]\r\n>ACCOUNT [" + a + "]\r\n>OPERATE [Create new folder]\r\n>PATH ["
						+ pl + "]\r\n>NAME [" + f.getFolderName() + "],CONSTRAINT [" + f.getFolderConstraint() + "]";
				writeToLog("Event", content);
			});
		}
	}

	/**
	 * 以格式化记录重命名文件夹日志
	 * <p>
	 * 写入重命名文件夹信息
	 * </p>
	 */
	public void writeRenameFolderEvent(String account, String ip, String folderId, String oldName, String newName,
			String oldConstraint, String newConstraint) {
		if (ConfigureReader.instance().inspectLogLevel(LogLevel.Event)) {
			if (account == null || account.length() == 0) {
				account = "Anonymous";
			}
			String a = account;
			writerThread.execute(() -> {
				List<Folder> l = fu.getParentList(folderId);
				String pl = new String();
				for (Folder i : l) {
					pl = pl + i.getFolderName() + "/";
				}
				String content = ">IP [" + ip + "]\r\n>ACCOUNT [" + a + "]\r\n>OPERATE [Edit folder]\r\n>PATH [" + pl
						+ "]\r\n>NAME [" + oldName + "]->[" + newName + "],CONSTRAINT [" + oldConstraint + "]->["
						+ newConstraint + "]";
				writeToLog("Event", content);
			});
		}
	}

	/**
	 * 以格式化记录删除文件夹日志
	 * <p>
	 * 写入删除文件夹信息
	 * </p>
	 */
	public void writeDeleteFolderEvent(HttpServletRequest request, Folder f, List<Folder> l) {
		if (ConfigureReader.instance().inspectLogLevel(LogLevel.Event)) {
			String account = (String) request.getSession().getAttribute("ACCOUNT");
			if (account == null || account.length() == 0) {
				account = "Anonymous";
			}
			String a = account;
			String ip = idg.getIpAddr(request);
			writerThread.execute(() -> {
				String pl = new String();
				for (Folder i : l) {
					pl = pl + i.getFolderName() + "/";
				}
				String content = ">IP [" + ip + "]\r\n>ACCOUNT [" + a + "]\r\n>OPERATE [Delete folder]\r\n>PATH [" + pl
						+ "]\r\n>NAME [" + f.getFolderName() + "]";
				writeToLog("Event", content);
			});
		}
	}

	/**
	 * 以格式化记录删除文件日志
	 * <p>
	 * 写入删除文件信息
	 * </p>
	 */
	public void writeDeleteFileEvent(HttpServletRequest request, Node f) {
		if (ConfigureReader.instance().inspectLogLevel(LogLevel.Event)) {
			String account = (String) request.getSession().getAttribute("ACCOUNT");
			if (account == null || account.length() == 0) {
				account = "Anonymous";
			}
			String a = account;
			String ip = idg.getIpAddr(request);
			writerThread.execute(() -> {
				Folder folder = fm.queryById(f.getFileParentFolder());
				List<Folder> l = fu.getParentList(folder.getFolderId());
				String pl = new String();
				for (Folder i : l) {
					pl = pl + i.getFolderName() + "/";
				}
				String content = ">IP [" + ip + "]\r\n>ACCOUNT [" + a + "]\r\n>OPERATE [Delete file]\r\n>PATH [" + pl
						+ folder.getFolderName() + "]\r\n>NAME [" + f.getFileName() + "]";
				writeToLog("Event", content);
			});
		}
	}

	/**
	 * 以格式化记录上传文件日志
	 * <p>
	 * 写入上传文件信息
	 * </p>
	 */
	public void writeUploadFileEvent(HttpServletRequest request, Node f, String account) {
		if (ConfigureReader.instance().inspectLogLevel(LogLevel.Event)) {
			if (account == null || account.length() == 0) {
				account = "Anonymous";
			}
			String a = account;
			String ip = idg.getIpAddr(request);
			writerThread.execute(() -> {
				Folder folder = fm.queryById(f.getFileParentFolder());
				if (folder == null) {
					return;
				}
				List<Folder> l = fu.getParentList(folder.getFolderId());
				String pl = new String();
				for (Folder i : l) {
					pl = pl + i.getFolderName() + "/";
				}
				String content = ">IP [" + ip + "]\r\n>ACCOUNT [" + a + "]\r\n>OPERATE [Upload file]\r\n>PATH [" + pl
						+ folder.getFolderName() + "]\r\n>NAME [" + f.getFileName() + "]";
				writeToLog("Event", content);
			});
		}
	}

	/**
	 * 以格式化记录下载文件日志
	 * <p>
	 * 写入下载文件信息
	 * </p>
	 */
	public void writeDownloadFileEvent(String account, String ip, Node f) {
		if (ConfigureReader.instance().inspectLogLevel(LogLevel.Event)) {
			if (account == null || account.length() == 0) {
				account = "Anonymous";
			}
			String a = account;
			writerThread.execute(() -> {
				Folder folder = fm.queryById(f.getFileParentFolder());
				List<Folder> l = fu.getParentList(folder.getFolderId());
				String pl = new String();
				for (Folder i : l) {
					pl = pl + i.getFolderName() + "/";
				}
				String content = ">IP [" + ip + "]\r\n>ACCOUNT [" + a + "]\r\n>OPERATE [Download file]\r\n>PATH [" + pl
						+ folder.getFolderName() + "]\r\n>NAME [" + f.getFileName() + "]";
				writeToLog("Event", content);
			});
		}
	}

	/**
	 * 以格式化记录永久资源链接请求日志
	 * <p>
	 * 写入永久资源链接被请求的信息
	 * </p>
	 */
	public void writeChainEvent(HttpServletRequest request, Node f) {
		if (ConfigureReader.instance().inspectLogLevel(LogLevel.Event)) {
			String ip = idg.getIpAddr(request);
			writerThread.execute(() -> {
				Folder folder = fm.queryById(f.getFileParentFolder());
				List<Folder> l = fu.getParentList(folder.getFolderId());
				String pl = new String();
				for (Folder i : l) {
					pl = pl + i.getFolderName() + "/";
				}
				String content = ">IP [" + ip + "]\r\n>OPERATE [Request Chain]\r\n>PATH [" + pl + folder.getFolderName()
						+ "]\r\n>NAME [" + f.getFileName() + "]";
				writeToLog("Event", content);
			});
		}
	}

	/**
	 * 
	 * <h2>记录使用链接下载文件的操作日志</h2>
	 * <p>
	 * 写入一个下载文件日志，该操作由使用外部链接触发。
	 * </p>
	 * 
	 * @author 青阳龙野(kohgylw)
	 * @param f kohgylw.kiftd.server.model.Node 下载目标
	 */
	public void writeDownloadFileByKeyEvent(HttpServletRequest request, Node f) {
		if (ConfigureReader.instance().inspectLogLevel(LogLevel.Event)) {
			String ip = idg.getIpAddr(request);
			writerThread.execute(() -> {
				Folder folder = fm.queryById(f.getFileParentFolder());
				List<Folder> l = fu.getParentList(folder.getFolderId());
				String pl = new String();
				for (Folder i : l) {
					pl = pl + i.getFolderName() + "/";
				}
				String content = ">IP [" + ip + "]\r\n>OPERATE [Download file By Shared URL]\r\n>PATH [" + pl
						+ folder.getFolderName() + "]\r\n>NAME [" + f.getFileName() + "]";
				writeToLog("Event", content);
			});
		}
	}

	/**
	 * 
	 * <h2>记录分享下载链接事件</h2>
	 * <p>
	 * 当用户试图获取一个资源的下载链接时，记录此事件。
	 * </p>
	 * 
	 * @author 青阳龙野(kohgylw)
	 */
	public void writeShareFileURLEvent(HttpServletRequest request, Node f) {
		if (ConfigureReader.instance().inspectLogLevel(LogLevel.Event)) {
			String account = (String) request.getSession().getAttribute("ACCOUNT");
			if (account == null || account.length() == 0) {
				account = "Anonymous";
			}
			String a = account;
			String ip = idg.getIpAddr(request);
			writerThread.execute(() -> {
				Folder folder = fm.queryById(f.getFileParentFolder());
				List<Folder> l = fu.getParentList(folder.getFolderId());
				String pl = new String();
				for (Folder i : l) {
					pl = pl + i.getFolderName() + "/";
				}
				String content = ">IP [" + ip + "]\r\n>ACCOUNT [" + a
						+ "]\r\n>OPERATE [Share Download file URL]\r\n>PATH [" + pl + folder.getFolderName()
						+ "]\r\n>NAME [" + f.getFileName() + "]";
				writeToLog("Event", content);
			});
		}
	}

	/**
	 * 以格式化记录重命名文件日志
	 * <p>
	 * 写入重命名文件信息
	 * </p>
	 */
	public void writeRenameFileEvent(String account, String ip, String parentFolderId, String oldName, String newName) {
		if (ConfigureReader.instance().inspectLogLevel(LogLevel.Event)) {
			if (account == null || account.length() == 0) {
				account = "Anonymous";
			}
			String a = account;
			writerThread.execute(() -> {
				Folder folder = fm.queryById(parentFolderId);
				List<Folder> l = fu.getParentList(folder.getFolderId());
				String pl = new String();
				for (Folder i : l) {
					pl = pl + i.getFolderName() + "/";
				}
				String content = ">IP [" + ip + "]\r\n>ACCOUNT [" + a + "]\r\n>OPERATE [Rename file]\r\n>PATH [" + pl
						+ folder.getFolderName() + "]\r\n>NAME [" + oldName + "]->[" + newName + "]";
				writeToLog("Event", content);
			});
		}
	}

	/**
	 * 
	 * <h2>日志记录：移动/复制文件</h2>
	 * <p>
	 * 记录移动/复制文件操作，谁、在什么时候、将哪个文件移动/复制到哪。
	 * </p>
	 * 
	 * @author 青阳龙野(kohgylw)
	 * @param account    java.lang.String 操作者账户名
	 * @param ip         java.lang.String 操作者IP地址
	 * @param finalPath  java.lang.String 被操作后的节点完整路径
	 * @param originPath java.lang.String 未操作前的节点完整路径
	 * @param isCopy     boolean 是否为复制模式
	 */
	public void writeMoveFileEvent(String account, String ip, String originPath, String finalPath, boolean isCopy) {
		if (ConfigureReader.instance().inspectLogLevel(LogLevel.Event)) {
			if (account == null || account.length() == 0) {
				account = "Anonymous";
			}
			String a = account;
			writerThread.execute(() -> {
				String content = ">IP [" + ip + "]\r\n>ACCOUNT [" + a + "]\r\n>OPERATE ["
						+ (isCopy ? "Copy file" : "Move file") + "]\r\n>FROM [" + originPath + "]\r\n>TO   ["
						+ finalPath + "]";
				writeToLog("Event", content);
			});
		}
	}

	/**
	 * 
	 * <h2>日志记录：移动/复制文件夹</h2>
	 * <p>
	 * 记录移动/复制文件夹操作，谁、在什么时候、将哪个文件夹移动/复制到哪。
	 * </p>
	 * 
	 * @author 青阳龙野(kohgylw)
	 * @param account    java.lang.String 操作者账户名
	 * @param ip         java.lang.String 操作者IP地址
	 * @param finalPath  java.lang.String 被操作后的文件夹完整路径
	 * @param originPath java.lang.String 未操作前的文件夹完整路径
	 * @param isCopy     boolean 是否为复制模式
	 */
	public void writeMoveFolderEvent(String account, String ip, String originPath, String finalPath, boolean isCopy) {
		if (ConfigureReader.instance().inspectLogLevel(LogLevel.Event)) {
			if (account == null || account.length() == 0) {
				account = "Anonymous";
			}
			String a = account;
			writerThread.execute(() -> {
				String content = ">IP [" + ip + "]\r\n>ACCOUNT [" + a + "]\r\n>OPERATE ["
						+ (isCopy ? "Copy Folder" : "Move Folder") + "]\r\n>FROM [" + originPath + "]\r\n>TO   ["
						+ finalPath + "]";
				writeToLog("Event", content);
			});
		}
	}

	// 将文本信息以格式化标准写入日志文件中
	private void writeToLog(String type, String content) {
		String t = ServerTimeUtil.accurateToLogName();
		String finalContent = "\r\n\r\nTIME:\r\n" + ServerTimeUtil.accurateToSecond() + "\r\nTYPE:\r\n" + type
				+ "\r\nCONTENT:\r\n" + content;
		try {
			if (t.equals(logName) && writer != null) {
				writer.write(finalContent);
				writer.flush();
			} else {
				File f = new File(logs, t + ".klog");
				logName = t;
				if (writer != null) {
					writer.close();
				}
				writer = new java.io.OutputStreamWriter(new java.io.FileOutputStream(f, true), java.nio.charset.StandardCharsets.UTF_8);
				writer.write(finalContent);
				writer.flush();
			}
		} catch (Exception e1) {
			if (Printer.instance != null) {
				Printer.instance.print("KohgylwIFT:[Log]Cannt write to file,message:" + e1.getMessage());
			} else {
				System.out.println("KohgylwIFT:[Log]Cannt write to file,message:" + e1.getMessage());
			}
		}
	}

	/**
	 * 以格式化记录打包下载文件日志
	 * <p>
	 * 写入打包下载文件信息
	 * </p>
	 */
	public void writeDownloadCheckedFileEvent(HttpServletRequest request, List<String> idList, List<String> fidList) {
		if (ConfigureReader.instance().inspectLogLevel(LogLevel.Event)) {
			String account = (String) request.getSession().getAttribute("ACCOUNT");
			if (account == null || account.length() == 0) {
				account = "Anonymous";
			}
			String a = account;
			String ip = idg.getIpAddr(request);
			writerThread.execute(() -> {
				StringBuffer content = new StringBuffer(">IP [" + ip + "]\r\n>ACCOUNT [" + a
						+ "]\r\n>OPERATE [Download package]\r\n----------------\r\n");
				for (String fid : idList) {
					Node f = fim.queryById(fid);
					if (f != null) {
						content.append(">File [" + fbu.getNodePath(f) + "]\r\n");
					}
				}
				for (String ffid : fidList) {
					Folder fl = fm.queryById(ffid);
					if (fl != null) {
						content.append(">Folder [" + fu.getFolderPath(fl) + "]\r\n");
					}
				}
				content.append("----------------");
				writeToLog("Event", content.toString());
			});
		}
	}

	/**
	 * 以格式化记录账户修改密码日志
	 * <p>
	 * 写入修改密码的信息
	 * </p>
	 */
	public void writeChangePasswordEvent(HttpServletRequest request, String account, String newPassword) {
		if (ConfigureReader.instance().inspectLogLevel(LogLevel.Event)) {
			String ip = idg.getIpAddr(request);
			writerThread.execute(() -> {
				// 安全优化：日志中不再记录明文密码
				String content = ">IP [" + ip + "]\r\n>ACCOUNT [" + account + "]\r\n>OPERATE [Change Password]";
				writeToLog("Event", content);
			});
		}
	}

	/**
	 * 以格式化记录新账户注册日志（不记录密码）
	 */
	public void writeSignUpEvent(HttpServletRequest request, String account, String status) {
		if (ConfigureReader.instance().inspectLogLevel(LogLevel.Event)) {
			String ip = idg.getIpAddr(request);
			writerThread.execute(() -> {
				String content = ">IP [" + ip + "]\r\n>OPERATE [Sign Up]\r\n>NEW ACCOUNT [" + account
						+ "]\r\n>STATUS [" + status + "]";
				writeToLog("Event", content);
			});
		}
	}

	/**
	 * 记录管理端操作审计日志（管理端账号管理、站点设置变更等）。
	 */
	public void writeAdminEvent(HttpServletRequest request, String operator, String action, String detail) {
		if (ConfigureReader.instance().inspectLogLevel(LogLevel.Event)) {
			String ip = request == null ? "-" : idg.getIpAddr(request);
			writerThread.execute(() -> {
				String content = ">IP [" + ip + "]\r\n>OPERATOR [" + operator + "]\r\n>OPERATE [Admin:" + action
						+ "]\r\n>DETAIL [" + (detail == null ? "" : detail) + "]";
				writeToLog("Event", content);
			});
		}
	}

	/**
	 * 记录登录成功审计日志。
	 */
	public void writeLoginEvent(HttpServletRequest request, String account) {
		if (ConfigureReader.instance().inspectLogLevel(LogLevel.Event)) {
			String ip = request == null ? "-" : idg.getIpAddr(request);
			writerThread.execute(() -> {
				String content = ">IP [" + ip + "]\r\n>ACCOUNT [" + account + "]\r\n>OPERATE [Login Success]";
				writeToLog("Event", content);
			});
		}
	}

	/**
	 * 通用用户操作审计日志（收藏/分享/回收站/2FA/令牌等扩展功能）。
	 */
	public void writeUserEvent(final HttpServletRequest request, final String account, final String action,
			final String detail) {
		if (ConfigureReader.instance().inspectLogLevel(LogLevel.Event)) {
			final String ip = request == null ? "-" : idg.getIpAddr(request);
			final String acc = account == null ? "Anonymous" : account;
			writerThread.execute(() -> {
				String content = ">IP [" + ip + "]\r\n>ACCOUNT [" + acc + "]\r\n>OPERATE [" + action
						+ "]\r\n>DETAIL [" + (detail == null ? "" : detail) + "]";
				writeToLog("Event", content);
			});
		}
	}

	/**
	 * 读取最近的日志文本（最多 maxLines 行），供管理端审计查看。
	 */
	public String readRecentLogs(int maxLines) {
		File logDir = new File(logs);
		// 优先读取主审计日志 *.klog；没有时兼容旧版 *.log
		File[] files = logDir.listFiles((dir, name) -> name.endsWith(".klog"));
		if (files == null || files.length == 0) {
			files = logDir.listFiles((dir, name) -> name.endsWith(".log"));
		}
		if (files == null || files.length == 0) {
			return "";
		}
		java.util.Arrays.sort(files, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
		final File latest = files[0];
		final String text;
		try {
			byte[] bytes = java.nio.file.Files.readAllBytes(latest.toPath());
			// 去除 UTF-8 BOM
			if (bytes.length >= 3 && (bytes[0] & 0xFF) == 0xEF && (bytes[1] & 0xFF) == 0xBB && (bytes[2] & 0xFF) == 0xBF) {
				byte[] stripped = new byte[bytes.length - 3];
				System.arraycopy(bytes, 3, stripped, 0, stripped.length);
				bytes = stripped;
			}
			text = decodeLogBytes(bytes);
		} catch (Exception e) {
			return "";
		}
		String[] all = text.split("\\r?\\n", -1);
		int from = Math.max(0, all.length - maxLines);
		StringBuilder sb = new StringBuilder();
		for (int i = from; i < all.length; i++) {
			sb.append(all[i]).append("\n");
		}
		return sb.toString();
	}

	/**
	 * 日志文本解码：优先严格 UTF-8，失败时回退 GB18030（兼容旧版 Windows/JDK8 日志）。
	 */
	private String decodeLogBytes(byte[] bytes) {
		try {
			java.nio.charset.CharsetDecoder dec = java.nio.charset.StandardCharsets.UTF_8.newDecoder()
					.onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
					.onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT);
			return dec.decode(java.nio.ByteBuffer.wrap(bytes)).toString();
		} catch (Exception e) {
			return new String(bytes, java.nio.charset.Charset.forName("GB18030"));
		}
	}

	/**
	 * 上下文关闭时停止日志写线程并关闭文件句柄，避免服务器原地重启/停止时残留非守护线程或文件占用。
	 */
	@javax.annotation.PreDestroy
	public void shutdown() {
		try {
			writerThread.shutdown();
			if (!writerThread.awaitTermination(1200, java.util.concurrent.TimeUnit.MILLISECONDS)) {
				writerThread.shutdownNow();
			}
		} catch (Exception ignored) {
		}
		try {
			if (writer != null) {
				writer.flush();
				writer.close();
				writer = null;
			}
		} catch (Exception ignored) {
		}
	}

	@Override
	protected void finalize() throws Throwable {
		super.finalize();
		shutdown();
	}

}
