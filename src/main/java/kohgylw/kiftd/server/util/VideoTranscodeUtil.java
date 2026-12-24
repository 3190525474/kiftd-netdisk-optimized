package kohgylw.kiftd.server.util;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;

import javax.annotation.Resource;

import org.apache.commons.codec.digest.DigestUtils;
import org.springframework.stereotype.Component;

import kohgylw.kiftd.printer.Printer;
import kohgylw.kiftd.server.mapper.NodeMapper;
import kohgylw.kiftd.server.model.Node;
import kohgylw.kiftd.server.pojo.VideoTranscodeThread;
import ws.schild.jave.encode.AudioAttributes;
import ws.schild.jave.encode.EncodingAttributes;
import ws.schild.jave.encode.VideoAttributes;

/**
 * 
 * <h2>视频转码工具</h2>
 * <p>
 * 该工具用于进行视频转码操作，使用Spring IOC容器管理。
 * 转码任务与页面生命周期绑定：前端停止轮询（关闭/离开播放页）超过 {@link #STALE_POLL_MS} 后
 * 自动中止 ffmpeg 进程并删除未完成的临时文件；已完成的转码产物缓存 {@link #FIN_CACHE_MS}
 * 后清理，避免临时目录无限增长。
 * </p>
 * 
 * @author 青阳龙野(kohgylw)
 * @version 2.0
 */
@Component
public class VideoTranscodeUtil {

	/** 超过该时间没有任何轮询，视为页面已关闭，中止正在进行的转码（可用 -Dkiftd.transcode.staleMs 调整）。 */
	public static final long STALE_POLL_MS = Long.getLong("kiftd.transcode.staleMs", 30_000L);
	/** 已完成的转码产物在临时目录中的缓存时间。 */
	public static final long FIN_CACHE_MS = 2L * 3600L * 1000L;
	/** 服务器同时进行的转码任务上限，超过后返回 BUSY，由前端自动改走本机解码或排队等待。 */
	public static final int MAX_PARALLEL = Integer.getInteger("kiftd.transcode.maxParallel", 2);

	private EncodingAttributes ea;// 转码设定（保留用于兼容旧构造）
	@Resource
	private FileBlockUtil fbu;
	@Resource
	private NodeMapper nm;
	@Resource
	private KiftdFFMPEGLocator kfl;

	public static Map<String, VideoTranscodeThread> videoTranscodeThreads = new HashMap<>();

	/** 调试开关：-Dkiftd.transcode.debug=true 时在日志中输出转码/资源状态流转。 */
	public static final boolean DEBUG = Boolean.getBoolean("kiftd.transcode.debug");

	/** 记录被 playVideo 探测判定为“需要转码”的视频：源文件浏览器多半无法直接解码，资源响应不能按 max-age 缓存。 */
	private static final Map<String, Long> NEED_ENCODE = new java.util.concurrent.ConcurrentHashMap<String, Long>();

	public static void markNeedEncode(final String fileId) {
		if (fileId == null) {
			return;
		}
		if (NEED_ENCODE.size() > 5000) {
			NEED_ENCODE.clear();
		}
		NEED_ENCODE.put(fileId, System.currentTimeMillis());
	}

	public static boolean isNeedEncode(final String fileId) {
		return fileId != null && NEED_ENCODE.containsKey(fileId);
	}

	private volatile Boolean nvencAvailable;
	private volatile boolean sweeperStarted = false;

	private static final ScheduledExecutorService SWEEPER = Executors
			.newSingleThreadScheduledExecutor(new ThreadFactory() {
				public Thread newThread(Runnable r) {
					Thread t = new Thread(r, "kiftd-transcode-sweeper");
					t.setDaemon(true);
					return t;
				}
			});

	{
		AudioAttributes audio = new AudioAttributes();
		audio.setCodec("libmp3lame");
		audio.setBitRate(128000);
		audio.setChannels(2);
		audio.setSamplingRate(44100);
		VideoAttributes video = new VideoAttributes();
		video.setCodec("libx264");
		ea = new EncodingAttributes();
		ea.setOutputFormat("MP4");
		ea.setVideoAttributes(video);
		ea.setAudioAttributes(audio);
	}

	private void ensureSweeper() {
		if (sweeperStarted) {
			return;
		}
		synchronized (this) {
			if (sweeperStarted) {
				return;
			}
			sweeperStarted = true;
			SWEEPER.scheduleWithFixedDelay(new Runnable() {
				public void run() {
					try {
						sweepStale();
					} catch (Throwable ignored) {
					}
				}
			}, 5L, 5L, TimeUnit.SECONDS);
		}
	}

	/** 清理无人使用的转码任务与过期缓存产物。 */
	private void sweepStale() {
		final long now = System.currentTimeMillis();
		List<VideoTranscodeThread> toAbort = new ArrayList<VideoTranscodeThread>();
		List<VideoTranscodeThread> toDrop = new ArrayList<VideoTranscodeThread>();
		synchronized (videoTranscodeThreads) {
			Iterator<Map.Entry<String, VideoTranscodeThread>> it = videoTranscodeThreads.entrySet().iterator();
			while (it.hasNext()) {
				Map.Entry<String, VideoTranscodeThread> e = it.next();
				VideoTranscodeThread vtt = e.getValue();
				if (vtt.isFinished()) {
					long lastUsed = Math.max(vtt.getFinishedAt(), vtt.getLastPollAt());
					if (now - lastUsed > FIN_CACHE_MS) {
						it.remove();
						toDrop.add(vtt);
					}
				} else if (now - vtt.getLastPollAt() > STALE_POLL_MS) {
					it.remove();
					toAbort.add(vtt);
				}
			}
		}
		for (VideoTranscodeThread vtt : toAbort) {
			try {
				vtt.abort();
			} catch (Exception ignored) {
			}
		}
		for (VideoTranscodeThread vtt : toDrop) {
			try {
				vtt.deleteOutputFile();
			} catch (Exception ignored) {
			}
		}
	}

	/** 检测本机 ffmpeg 是否支持 NVIDIA NVENC 硬件编码（结果缓存）。 */
	private boolean hasNvenc() {
		Boolean v = nvencAvailable;
		if (v != null) {
			return v;
		}
		synchronized (this) {
			if (nvencAvailable != null) {
				return nvencAvailable;
			}
			boolean ok = false;
			Process p = null;
			try {
				String ff = kfl.getExecutablePath();
				if (ff != null) {
					ProcessBuilder pb = new ProcessBuilder(ff, "-hide_banner", "-loglevel", "error", "-f", "lavfi",
							"-i", "testsrc=size=640x480:rate=30:duration=1", "-c:v", "h264_nvenc", "-f", "null", "-");
					pb.redirectErrorStream(true);
					p = pb.start();
					try (InputStream in = p.getInputStream()) {
						byte[] buf = new byte[2048];
						while (in.read(buf) > 0) {
							// 丢弃探测输出
						}
					}
					if (p.waitFor(15, TimeUnit.SECONDS)) {
						ok = p.exitValue() == 0;
					} else {
						p.destroyForcibly();
					}
				}
			} catch (Throwable e) {
				ok = false;
			}
			nvencAvailable = ok;
			Printer.instance.print(ok ? "视频转码：已启用 NVIDIA NVENC 硬件加速。" : "视频转码：使用 CPU 软件编码（libx264 veryfast）。");
			return ok;
		}
	}

	private static String md5Of(final File f) {
		try (FileInputStream in = new FileInputStream(f)) {
			return DigestUtils.md5Hex(in);
		} catch (Exception e) {
			return "";
		}
	}

	/**
	 * 
	 * <h2>获取指定视频转码进度</h2>
	 * <p>
	 * 以百分制返回指定ID的视频转码进度，如若未开始则自动开始。
	 * </p>
	 * 
	 * @author 青阳龙野(kohgylw)
	 * @param fId
	 *            java.lang.String 转码视频的ID
	 * @return java.lang.String 转码进度，按百分制返回，例如“1.2”代表完成1.2%，返回null则参数不正确。
	 * @throws Exception
	 *             获取失败
	 */
	public String getTranscodeProcess(String fId) throws Exception {
		ensureSweeper();
		synchronized (videoTranscodeThreads) {
			VideoTranscodeThread vtt = videoTranscodeThreads.get(fId);
			Node n = nm.queryById(fId);
			if (n == null) {
				throw new IllegalArgumentException();
			}
			File f = fbu.getFileFromBlocks(n);
			if (f == null || !f.isFile()) {
				throw new IllegalArgumentException();
			}
			if (DEBUG) {
				Printer.instance.print("[tc-debug] status " + fId + " entry=" + (vtt == null ? "null" : vtt.getProgress() + "/fin=" + vtt.isFinished() + "/lastPoll=" + vtt.getLastPollAt()));
			}
			if (vtt != null) {
				vtt.touch();
				if ("ERROR".equals(vtt.getProgress())) {
					return "ERROR";
				}
				if ("FIN".equals(vtt.getProgress())) {
					String md5 = md5Of(f);
					if (md5.equals(vtt.getMd5())
							&& new File(ConfigureReader.instance().getTemporaryfilePath(), vtt.getOutputFileName())
									.isFile()) {
						return vtt.getProgress();
					} else {
						videoTranscodeThreads.remove(fId);
					}
				} else {
					return vtt.getProgress();
				}
			}
			String suffix = n.getFileName().substring(n.getFileName().lastIndexOf(".") + 1).toLowerCase();
			switch (suffix) {
			case "mp4":
			case "webm":
			case "mov":
			case "avi":
			case "wmv":
			case "mkv":
			case "flv":
				break;
			default:
				throw new IllegalArgumentException();
			}
			// 服务器转码并发已满：返回 BUSY，由前端兜底改走本机解码，本机不支持时再排队重试
			int active = 0;
			for (VideoTranscodeThread t : videoTranscodeThreads.values()) {
				if (!t.isFinished() && !"ERROR".equals(t.getProgress())) {
					active++;
				}
			}
			if (active >= MAX_PARALLEL) {
				if (DEBUG) {
					Printer.instance.print("[tc-debug] status " + fId + " -> BUSY active=" + active);
				}
				return "BUSY";
			}
			if (DEBUG) {
				Printer.instance.print("[tc-debug] status " + fId + " -> START active=" + active);
			}
			videoTranscodeThreads.put(fId, new VideoTranscodeThread(f, ea, kfl, hasNvenc()));
			return "0.0";
		}
	}

	/**
	 * 取消指定视频的转码：仅中止仍在进行中的任务并清理临时输出，已完成的缓存保留。
	 */
	public String cancel(final String fId) {
		if (fId == null || fId.isEmpty()) {
			return "ERROR";
		}
		VideoTranscodeThread target = null;
		synchronized (videoTranscodeThreads) {
			VideoTranscodeThread vtt = videoTranscodeThreads.get(fId);
			if (vtt != null && !vtt.isFinished()) {
				videoTranscodeThreads.remove(fId);
				target = vtt;
			}
		}
		if (target != null) {
			try {
				target.abort();
			} catch (Exception ignored) {
			}
		}
		return "OK";
	}

}
