package kohgylw.kiftd.server.service.impl;

import kohgylw.kiftd.server.service.*;
import org.springframework.stereotype.*;

import com.google.gson.Gson;

import kohgylw.kiftd.server.mapper.*;

import java.io.File;

import javax.annotation.*;
import javax.servlet.http.*;
import kohgylw.kiftd.server.model.*;
import kohgylw.kiftd.server.pojo.VideoInfo;
import kohgylw.kiftd.printer.Printer;
import kohgylw.kiftd.server.enumeration.*;
import kohgylw.kiftd.server.util.*;
import ws.schild.jave.MultimediaObject;

@Service
public class PlayVideoServiceImpl implements PlayVideoService {
	@Resource
	private NodeMapper fm;
	@Resource
	private Gson gson;
	@Resource
	private FileBlockUtil fbu;
	@Resource
	private LogUtil lu;
	@Resource
	private FolderMapper flm;
	@Resource
	private FolderUtil fu;
	@Resource
	private KiftdFFMPEGLocator kfl;

	private VideoInfo foundVideo(final HttpServletRequest request) {
		final String fileId = request.getParameter("fileId");
		if (fileId != null && fileId.length() > 0) {
			final Node f = this.fm.queryById(fileId);
			if (f != null) {
				final VideoInfo vi = new VideoInfo(f);
				final String account = (String) request.getSession().getAttribute("ACCOUNT");
				if (ConfigureReader.instance().authorized(account, AccountAuth.DOWNLOAD_FILES,
						fu.getAllFoldersId(f.getFileParentFolder()))
						&& ConfigureReader.instance().accessFolder(flm.queryById(f.getFileParentFolder()), account)) {
					final String fileName = f.getFileName();
					// 检查视频格式
					final String suffix = fileName.substring(fileName.lastIndexOf(".") + 1).toLowerCase();
					switch (suffix) {
					case "mp4":
						if (kfl.isEnableFFmpeg()) {
							// 因此对于mp4后缀的视频，进一步检查其编码是否为h264，如果是，则允许直接播放
							File target = fbu.getFileFromBlocks(f);
							if (target == null || !target.isFile()) {
								return null;
							}
							MultimediaObject mo = new MultimediaObject(target, kfl);
							try {
								String decoder = mo.getInfo().getVideo().getDecoder();
								vi.setVideoCodec(normalizeCodec(decoder));
								if (decoder != null && decoder.toLowerCase(java.util.Locale.ROOT).contains("h264")) {
									vi.setNeedEncode("N");
									return vi;
								}
							} catch (Exception e) {
								Printer.instance
										.print("错误：视频文件“" + f.getFileName() + "”在解析时出现意外错误。详细信息：" + e.getMessage());
								lu.writeException(e);
							}
							// 对于其他编码格式，则设定需要转码
							vi.setNeedEncode("Y");
							VideoTranscodeUtil.markNeedEncode(f.getFileId());
						} else {
							vi.setNeedEncode("N");// 如果禁用了ffmpeg，那么怎么都不需要转码
						}
						return vi;
					case "mkv":
					case "mov":
					case "webm":
					case "avi":
					case "wmv":
					case "flv":
						if (kfl.isEnableFFmpeg()) {
							vi.setNeedEncode("Y");
							VideoTranscodeUtil.markNeedEncode(f.getFileId());
							// 探测视频编码，供前端判断本机是否可直接解码（HEVC/VP9 等）
							try {
								File target = fbu.getFileFromBlocks(f);
								if (target != null && target.isFile()) {
									MultimediaObject mo = new MultimediaObject(target, kfl);
									if (mo.getInfo().getVideo() != null) {
										vi.setVideoCodec(normalizeCodec(mo.getInfo().getVideo().getDecoder()));
									}
								}
							} catch (Exception ignored) {
							}
						} else {
							vi.setNeedEncode("N");
						}
						return vi;
					default:
						break;
					}
				}
			}
		}
		return null;
	}

	/** 将 jave 返回的解码器描述归一化为简短编码名（hevc/h264/vp9/...），供前端判断本机解码能力。 */
	private static String normalizeCodec(final String decoder) {
		if (decoder == null) {
			return "";
		}
		final String d = decoder.toLowerCase(java.util.Locale.ROOT);
		if (d.contains("hevc") || d.contains("h265") || d.contains("h.265")) {
			return "hevc";
		}
		if (d.contains("h264") || d.contains("avc") || d.contains("h.264")) {
			return "h264";
		}
		if (d.contains("vp9")) {
			return "vp9";
		}
		if (d.contains("vp8")) {
			return "vp8";
		}
		if (d.contains("av1")) {
			return "av1";
		}
		if (d.contains("mpeg4")) {
			return "mpeg4";
		}
		if (d.contains("mpeg2") || d.contains("mpeg1")) {
			return "mpeg2";
		}
		if (d.contains("vc1") || d.contains("wmv")) {
			return "wmv3";
		}
		int sp = d.indexOf(' ');
		return sp > 0 ? d.substring(0, sp) : d;
	}

	@Override
	public String getPlayVideoJson(final HttpServletRequest request) {
		final VideoInfo v = this.foundVideo(request);
		if (v != null) {
			return gson.toJson((Object) v);
		}
		return "ERROR";
	}
}
