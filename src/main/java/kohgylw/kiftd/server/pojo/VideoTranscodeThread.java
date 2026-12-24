package kohgylw.kiftd.server.pojo;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import org.apache.commons.codec.digest.DigestUtils;

import kohgylw.kiftd.printer.Printer;
import kohgylw.kiftd.server.util.ConfigureReader;
import ws.schild.jave.MultimediaObject;
import ws.schild.jave.encode.EncodingAttributes;
import ws.schild.jave.info.MultimediaInfo;
import ws.schild.jave.process.ProcessLocator;

/**
 * 
 * <h2>视频转码信息</h2>
 * <p>
 * 其中存放了视频的转码信息。转码由自定义 ffmpeg 进程完成：
 * <ul>
 * <li>源视频已是 H.264 时只做封装转换（-c:v copy），几秒完成，不再重新编码；</li>
 * <li>源视频为其他编码（如 H.265/HEVC）时优先使用显卡 NVENC 硬件编码，不可用时回退到
 * libx264 veryfast 软件编码（比原先默认预设快数倍）；</li>
 * <li>音频为 AAC 时直接复制，其余转为 AAC；</li>
 * <li>支持随时中止（进程销毁 + 删除输出），避免离开页面后持续占用 CPU。</li>
 * </ul>
 * </p>
 * 
 * @author 青阳龙野(kohgylw)
 * @version 2.0
 */
public class VideoTranscodeThread {

	private final String md5;
	private volatile String progress = "0.0";
	private volatile String outputFileName;
	private volatile boolean finished = false;
	private volatile boolean aborted = false;
	private volatile long lastPollAt = System.currentTimeMillis();
	private volatile long finishedAt = 0L;
	private volatile Process process;

	private final File input;
	private final String ffmpegPath;
	private final long durationMs;
	private final boolean hasAudio;
	private final boolean audioAac;
	private final boolean copyVideo;
	private final boolean nvencAvailable;

	public VideoTranscodeThread(File f, EncodingAttributes ea, ProcessLocator fl) throws Exception {
		this(f, ea, fl, false);
	}

	public VideoTranscodeThread(File f, EncodingAttributes ea, ProcessLocator fl, boolean nvencAvailable)
			throws Exception {
		this.input = f;
		this.nvencAvailable = nvencAvailable;
		this.ffmpegPath = fl.getExecutablePath();
		// 首先计算MD5值（用于判断源文件是否发生变化）
		try (FileInputStream in = new FileInputStream(f)) {
			this.md5 = DigestUtils.md5Hex(in);
		}
		// 探测源视频/音频编码与时长，决定走封装直转、硬件编码还是软件编码
		long dur = 0L;
		String vdec = "";
		String adec = "";
		boolean hasA = false;
		try {
			MultimediaInfo info = new MultimediaObject(f, fl).getInfo();
			if (info != null) {
				dur = info.getDuration() > 0 ? info.getDuration() : 0L;
				if (info.getVideo() != null && info.getVideo().getDecoder() != null) {
					vdec = info.getVideo().getDecoder().toLowerCase(Locale.ROOT);
				}
				if (info.getAudio() != null) {
					hasA = true;
					if (info.getAudio().getDecoder() != null) {
						adec = info.getAudio().getDecoder().toLowerCase(Locale.ROOT);
					}
				}
			}
		} catch (Exception ignored) {
		}
		this.durationMs = dur;
		this.hasAudio = hasA;
		this.audioAac = adec.contains("aac");
		this.copyVideo = vdec.contains("h264") || vdec.contains("avc");
		Thread t = new Thread(new Runnable() {
			public void run() {
				transcode();
			}
		}, "kiftd-transcode-" + UUID.randomUUID().toString().substring(0, 8));
		t.setDaemon(true);
		t.start();
	}

	private void transcode() {
		try {
			outputFileName = "video_" + UUID.randomUUID().toString() + ".mp4";
			File out = new File(ConfigureReader.instance().getTemporaryfilePath(), outputFileName);
			boolean ok = false;
			String mode;
			if (copyVideo) {
				// 已是 H.264：只换封装，不重编码（秒级完成）
				mode = "copy";
			} else if (nvencAvailable) {
				// 其他编码（HEVC 等）：优先显卡 NVENC 硬件编码
				mode = "nvenc";
			} else {
				mode = "x264";
			}
			ok = runFfmpeg(buildArgs(mode, out), out);
			if (!ok && !aborted) {
				// 回退策略：封装直转失败则重新编码；NVENC 失败则回退 CPU 软件编码
				if ("copy".equals(mode)) {
					ok = runFfmpeg(buildArgs(nvencAvailable ? "nvenc" : "x264", out), out);
					if (!ok && !aborted && nvencAvailable) {
						ok = runFfmpeg(buildArgs("x264", out), out);
					}
				} else if ("nvenc".equals(mode)) {
					ok = runFfmpeg(buildArgs("x264", out), out);
				}
			}
			if (aborted) {
				deleteOutputFile();
				return;
			}
			if (ok && out.isFile() && out.length() > 0) {
				progress = "FIN";
				finished = true;
				finishedAt = System.currentTimeMillis();
			} else {
				out.delete();
				progress = "ERROR";
			}
		} catch (Throwable e) {
			if (!aborted) {
				progress = "ERROR";
				Printer.instance.print("警告：在线转码功能出现意外错误。详细信息：" + e.getMessage());
			}
		}
	}

	private List<String> buildArgs(final String mode, final File out) {
		List<String> a = new ArrayList<String>();
		a.add(ffmpegPath);
		a.add("-y");
		a.add("-hide_banner");
		a.add("-nostdin");
		a.add("-loglevel");
		a.add("warning");
		a.add("-i");
		a.add(input.getAbsolutePath());
		a.add("-map");
		a.add("0:v:0");
		a.add("-map");
		a.add("0:a:0?");
		a.add("-sn");
		a.add("-dn");
		if ("copy".equals(mode)) {
			a.add("-c:v");
			a.add("copy");
		} else if ("nvenc".equals(mode)) {
			a.add("-c:v");
			a.add("h264_nvenc");
			a.add("-preset");
			a.add("fast");
			a.add("-b:v");
			a.add("0");
			a.add("-cq");
			a.add("23");
			a.add("-pix_fmt");
			a.add("yuv420p");
		} else {
			a.add("-c:v");
			a.add("libx264");
			a.add("-preset");
			a.add("veryfast");
			a.add("-crf");
			a.add("23");
			a.add("-pix_fmt");
			a.add("yuv420p");
			a.add("-threads");
			a.add("0");
		}
		if (hasAudio) {
			if (audioAac) {
				a.add("-c:a");
				a.add("copy");
			} else {
				a.add("-c:a");
				a.add("aac");
				a.add("-b:a");
				a.add("128k");
			}
		}
		a.add("-movflags");
		a.add("+faststart");
		a.add("-progress");
		a.add("pipe:1");
		a.add("-nostats");
		a.add(out.getAbsolutePath());
		return a;
	}

	private boolean runFfmpeg(final List<String> args, final File out) {
		if (aborted || ffmpegPath == null) {
			return false;
		}
		try {
			out.delete();
			ProcessBuilder pb = new ProcessBuilder(args);
			pb.redirectErrorStream(true);
			Process p = pb.start();
			this.process = p;
			if (aborted) {
				try {
					p.destroyForcibly();
				} catch (Exception ignored) {
				}
			}
			StringBuilder tail = new StringBuilder();
			try (BufferedReader br = new BufferedReader(
					new InputStreamReader(p.getInputStream(), Charset.defaultCharset()))) {
				String line;
				while ((line = br.readLine()) != null) {
					if (line.startsWith("out_time=")) {
						long ms = parseOutTime(line.substring(9).trim());
						if (durationMs > 0 && ms > 0) {
							double pct = Math.min(99.9, ms * 100.0 / durationMs);
							progress = String.format(Locale.ROOT, "%.1f", pct);
						}
					} else if (!isProgressKey(line)) {
						if (line.trim().length() > 0) {
							if (tail.length() > 1200) {
								tail.setLength(0);
							}
							tail.append(line).append('\n');
						}
					}
				}
			}
			int exit = p.waitFor();
			this.process = null;
			if (aborted) {
				return false;
			}
			if (exit != 0) {
				Printer.instance.print("警告：视频转码进程异常退出（" + exit + "）。"
						+ tail.toString().replace('\n', ' ').trim());
				return false;
			}
			return out.isFile() && out.length() > 0;
		} catch (Exception e) {
			this.process = null;
			if (!aborted) {
				Printer.instance.print("警告：在线转码功能出现意外错误。详细信息：" + e.getMessage());
			}
			return false;
		}
	}

	private static boolean isProgressKey(final String line) {
		return line.startsWith("frame=") || line.startsWith("fps=") || line.startsWith("stream_")
				|| line.startsWith("bitrate=") || line.startsWith("total_size=") || line.startsWith("out_time")
				|| line.startsWith("dup_frames=") || line.startsWith("drop_frames=") || line.startsWith("speed=")
				|| line.startsWith("progress=");
	}

	private static long parseOutTime(final String v) {
		if (v == null || v.isEmpty() || "N/A".equals(v)) {
			return -1;
		}
		try {
			String[] parts = v.split(":");
			if (parts.length != 3) {
				return -1;
			}
			double h = Double.parseDouble(parts[0]);
			double m = Double.parseDouble(parts[1]);
			double s = Double.parseDouble(parts[2]);
			return Math.round((h * 3600 + m * 60 + s) * 1000);
		} catch (Exception e) {
			return -1;
		}
	}

	public String getMd5() {
		return md5;
	}

	public String getProgress() {
		return progress;
	}

	public String getOutputFileName() {
		return outputFileName;
	}

	public boolean isFinished() {
		return finished;
	}

	public long getFinishedAt() {
		return finishedAt;
	}

	public long getLastPollAt() {
		return lastPollAt;
	}

	/** 每次前端轮询或播放已转码结果时更新，用于判断转码是否已无人使用。 */
	public void touch() {
		lastPollAt = System.currentTimeMillis();
	}

	/** 删除转码输出文件（用于缓存过期清理）。 */
	public void deleteOutputFile() {
		final String name = outputFileName;
		if (name != null && !name.isEmpty()) {
			try {
				new File(ConfigureReader.instance().getTemporaryfilePath(), name).delete();
			} catch (Exception ignored) {
			}
		}
	}

	/**
	 * 
	 * <h2>终止当前转码过程</h2>
	 * <p>
	 * 执行该方法将中断正在进行的转码进程，并删除原有的输出文件。
	 * </p>
	 * 
	 * @author 青阳龙野(kohgylw)
	 */
	public void abort() {
		aborted = true;
		final Process p = this.process;
		if (p != null) {
			try {
				p.destroyForcibly();
				p.waitFor(2, TimeUnit.SECONDS);
			} catch (Exception ignored) {
			}
		}
		deleteOutputFile();
	}

}
