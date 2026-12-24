package kohgylw.kiftd.server.listener;

import javax.servlet.annotation.*;

import org.apache.ftpserver.FtpServer;
import org.apache.ftpserver.FtpServerFactory;
import org.apache.ftpserver.filesystem.nativefs.NativeFileSystemFactory;
import org.apache.ftpserver.ftplet.Authority;
import org.apache.ftpserver.ftplet.FtpException;
import org.apache.ftpserver.ftplet.User;
import org.apache.ftpserver.ftplet.UserManager;
import org.apache.ftpserver.listener.ListenerFactory;
import org.apache.ftpserver.usermanager.PropertiesUserManagerFactory;
import org.apache.ftpserver.usermanager.UserFactory;
import org.apache.ftpserver.usermanager.impl.WritePermission;
import org.springframework.context.ApplicationContext;
import org.springframework.web.context.support.WebApplicationContextUtils;

import java.io.File;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardWatchEventKinds;
import java.nio.file.WatchEvent;
import java.nio.file.WatchKey;
import java.nio.file.WatchService;
import java.util.ArrayList;
import java.util.List;

import javax.servlet.*;

import kohgylw.kiftd.printer.Printer;
import kohgylw.kiftd.server.mapper.FolderMapper;
import kohgylw.kiftd.server.util.*;

/**
 * 
 * <h2>服务器初始化监听器</h2>
 * <p>
 * 该监听器用于在服务器启动和关闭时执行一些必要的初始化或清理操作。
 * </p>
 * 
 * @author 青阳龙野(kohgylw)
 * @version 1.0
 */
@WebListener
public class ServerInitListener implements ServletContextListener {

	private static final int CYVLE_TIME = 30000;// 定时检查失效额外权限的周期，以毫秒为单位
	private Thread pathWatchServiceThread;// 用于在服务器启动后动态监听服务器主目录的线程，以便实现某些文件的动态更新
	private Thread cleanInnvalidAddedAuthThread;// 用于在服务器启动后实时清理失效额外权限配置的线程，以便及时清理被删除的文件夹对应的额外权限配置
	private WatchService noticeWatchService;// 公告目录监听句柄，关闭上下文时用于解除阻塞
	private boolean run; // 是否继续监听服务器主目录下的文件改动（用以控制监听的停止）
	/**
	 * 是否需要重新检查失效额外权限，当出现文件夹删除操作后，应将该属性置为true。
	 */
	public static boolean needCheck;
	private boolean continueCheck;// 是否需要继续检查失效额外权限（用以控制检查的停止；实例级，避免重启时新旧线程互相影响）
	// 一些必须用到的工具类（应确保在contextInitialized方法中初始化它们）
	private FileBlockUtil fbu;// 文件块操作工具
	private NoticeUtil nu;// 公告信息解析工具
	private FolderMapper nm;// 文件夹映射表
	private LogUtil lu;// 日志记录工具
	private FtpServer ftpServer; // FTP服务器

	public void contextInitialized(final ServletContextEvent sce) {
		// 获取IOC容器，用于实例化一些必要的工具
		final ApplicationContext context = (ApplicationContext) WebApplicationContextUtils
				.getWebApplicationContext(sce.getServletContext());
		// 1，初始化文件节点数据库
		FileNodeUtil.initNodeTableToDataBase();
		// 2，校对文件块并清理临时文件夹
		Printer.instance.print("文件系统节点信息校对...");
		final String fsp = ConfigureReader.instance().getFileSystemPath();
		final File fspf = new File(fsp);
		if (fspf.isDirectory() && fspf.canRead() && fspf.canWrite()) {
			fbu = context.getBean(FileBlockUtil.class);
			fbu.checkFileBlocks();
			fbu.initTempDir();
			Printer.instance.print("校对完成。");
		} else {
			Printer.instance.print("错误：文件系统节点信息校对失败，存储位置无法读写或不存在。");
		}
		// 3，内置 FTP 调试服务已停用：原实现固定占用 21 端口、硬编码账户，
		// 与 kiftd 账户/权限体系无关，且端口被占用时会导致整站启动失败。
		// 如需 FTP 访问，请使用独立 FTP 网关对接，不建议重新启用本段代码。
		// 4，解析公告信息（请确保该操作在校对文件块后进行）
		nu = context.getBean(NoticeUtil.class);
		nu.loadNotice();// 解析公告文件
		// 5，启动文件自动更新监听，对需要自动更新的文件进行实时更新
		doWatch();
		// 6，启动失效额外权限检查线程，对删除的文件夹对应的额外权限设置进行清理工作，避免堆积
		nm = context.getBean(FolderMapper.class);
		lu = context.getBean(LogUtil.class);
		cleanInvalidAddedAuth();
	}

	public void contextDestroyed(final ServletContextEvent sce) {
		// 停止服务器主目录改动的动态监听：置位并中断线程、关闭 WatchService，确保重启/停止时不会残留旧监听
		run = false;
		continueCheck = false;
		final WatchService ws = this.noticeWatchService;
		this.noticeWatchService = null;
		if (ws != null) {
			try {
				ws.close();
			} catch (Exception ignored) {
			}
		}
		if (pathWatchServiceThread != null) {
			try {
				pathWatchServiceThread.interrupt();
			} catch (Exception ignored) {
			}
			pathWatchServiceThread = null;
		}
		if (cleanInnvalidAddedAuthThread != null) {
			try {
				cleanInnvalidAddedAuthThread.interrupt();
			} catch (Exception ignored) {
			}
			cleanInnvalidAddedAuthThread = null;
		}
		// 停止FTP服务器（如有）
		if (ftpServer != null) {
			ftpServer.stop();
		}
		// 清理临时文件
		if (fbu != null) {
			Printer.instance.print("清理临时文件...");
			try {
				fbu.initTempDir();
			} catch (Exception e) {
				Printer.instance.print("警告：清理临时文件失败：" + e);
			}
		}
	}

	private void doWatch() {
		// 后期的动态监听部分
		run = true;
		// 之后当监听到改动操作时再重载内容
		if (pathWatchServiceThread == null) {
			// 对服务器主目录进行监听，主要监听文件改动事件
			final Path confPath = Paths.get(ConfigureReader.instance().getPath());
			pathWatchServiceThread = new Thread(() -> {
				try {
					this.noticeWatchService = confPath.getFileSystem().newWatchService();
					confPath.register(this.noticeWatchService, StandardWatchEventKinds.ENTRY_MODIFY,
							StandardWatchEventKinds.ENTRY_DELETE, StandardWatchEventKinds.ENTRY_CREATE);
					while (run) {
						WatchKey wk = this.noticeWatchService.take();
						List<WatchEvent<?>> es = wk.pollEvents();
						for (WatchEvent<?> we : es) {
							// 根据改动文件的不同调用不同的处理方法
							switch (we.context().toString()) {
							case NoticeUtil.NOTICE_FILE_NAME:
								if (nu != null) {
									nu.loadNotice();// 更新公告文件
								}
								break;

							default:
								break;
							}
						}
						wk.reset();
					}
				} catch (InterruptedException e) {
					// 正常停止
				} catch (Exception e) {
					if (run) {
						Printer.instance.print("错误：服务器文件自动更新失败，该功能已失效。某些文件将无法自动载入最新内容（请尝试重启程序以恢复该功能）。");
					}
				}
			}, "kiftd-notice-watcher");
			pathWatchServiceThread.setDaemon(true);
			pathWatchServiceThread.start();
		}
	}

	private void cleanInvalidAddedAuth() {
		needCheck = true;
		continueCheck = true;
		if (cleanInnvalidAddedAuthThread == null) {
			cleanInnvalidAddedAuthThread = new Thread(() -> {
				while (continueCheck) {
					if (needCheck) {
						List<String> invalidIdList = new ArrayList<>();
						List<String> idList = ConfigureReader.instance().getAllAddedAuthFoldersId();
						for (String id : idList) {
							if (nm.queryById(id) == null) {
								invalidIdList.add(id);
								Printer.instance.print("文件夹ID：" + id + "对应的文件夹不存在或已被删除，相关的额外权限设置将被清理。");
							}
						}
						if (ConfigureReader.instance().removeAddedAuthByFolderId(invalidIdList)) {
							Printer.instance.print("失效的额外权限设置已经清理完成。");
						}
						needCheck = false;
					}
					try {
						Thread.sleep(CYVLE_TIME);
					} catch (InterruptedException e) {
						continueCheck = false;
					}
				}
			}, "kiftd-added-auth-cleaner");
			cleanInnvalidAddedAuthThread.setDaemon(true);
			cleanInnvalidAddedAuthThread.start();
		}
	}
}
