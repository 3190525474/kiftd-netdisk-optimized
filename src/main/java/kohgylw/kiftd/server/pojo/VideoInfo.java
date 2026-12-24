package kohgylw.kiftd.server.pojo;

import kohgylw.kiftd.server.model.Node;

/**
 * 
 * <h2>一种专门针对视频格式的封装</h2>
 * <p>该封装除了具备node对象的属性外，额外增加了“needEncode”属性，其值为“Y”或“N”，用于代表是否需要进行转码；
 * videoCodec 为探测到的视频编码（如 hevc / h264 / vp9 等），供前端判断本机是否可直接解码。</p>
 * @author 青阳龙野(kohgylw)
 * @version 1.1
 */
public class VideoInfo extends Node{
	
	public VideoInfo(Node n) {
		this.setFileId(n.getFileId());
		this.setFileName(n.getFileName());
		this.setFileParentFolder(n.getFileParentFolder());
		this.setFilePath(n.getFilePath());
		this.setFileSize(n.getFileSize());
		this.setFileCreationDate(n.getFileCreationDate());
		this.setFileCreator(n.getFileCreator());
	}
	
	private String needEncode;
	private String videoCodec;

	public String getNeedEncode() {
		return needEncode;
	}

	public void setNeedEncode(String needEncode) {
		this.needEncode = needEncode;
	}

	public String getVideoCodec() {
		return videoCodec;
	}

	public void setVideoCodec(String videoCodec) {
		this.videoCodec = videoCodec;
	}
	
}
