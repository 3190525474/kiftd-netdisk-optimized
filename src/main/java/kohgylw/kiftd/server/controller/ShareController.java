package kohgylw.kiftd.server.controller;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.annotation.Resource;
import javax.servlet.http.HttpServletResponse;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import com.google.gson.Gson;

import kohgylw.kiftd.server.mapper.FolderMapper;
import kohgylw.kiftd.server.mapper.NodeMapper;
import kohgylw.kiftd.server.model.Folder;
import kohgylw.kiftd.server.model.Node;
import kohgylw.kiftd.server.service.impl.ExtrasService;
import kohgylw.kiftd.server.util.FileBlockUtil;

/**
 * 公开分享访问接口：无需登录，凭分享 token（与可选提取码）查看、列出和下载共享内容。
 */
@Controller
@RequestMapping({ "/shareApi" })
public class ShareController {

	@Resource
	private ExtrasService extras;
	@Resource
	private Gson gson;
	@Resource
	private NodeMapper nm;
	@Resource
	private FolderMapper fm;
	@Resource
	private FileBlockUtil fbu;

	private String json(Map<String, Object> m) {
		return gson.toJson(m);
	}

	private Map<String, Object> fail(String code, String msg) {
		Map<String, Object> m = new LinkedHashMap<>();
		m.put("ok", false);
		m.put("code", code);
		m.put("msg", msg);
		return m;
	}

	private boolean isDescendantFolder(final String fid, final String rootId) {
		String cur = fid;
		int guard = 0;
		while (cur != null && guard++ < 512) {
			if (cur.equals(rootId)) {
				return true;
			}
			Folder f = fm.queryById(cur);
			if (f == null) {
				return false;
			}
			cur = f.getFolderParent();
		}
		return false;
	}

	private boolean isFileInSharedFolder(final Node n, final String rootId) {
		return n != null && isDescendantFolder(n.getFileParentFolder(), rootId);
	}

	private Map<String, Object> checkAccess(final String token, final String pwd) {
		Map<String, Object> row = extras.findShare(token);
		if (row == null) {
			return fail("notfound", "分享链接不存在");
		}
		if (((Number) row.get("enabled")).intValue() != 1) {
			return fail("disabled", "分享已被取消");
		}
		long exp = ((Number) row.get("expireAt")).longValue();
		if (exp > 0 && System.currentTimeMillis() > exp) {
			return fail("expired", "分享已过期");
		}
		int max = ((Number) row.get("maxDownloads")).intValue();
		int dl = ((Number) row.get("downloads")).intValue();
		if (max > 0 && dl >= max) {
			return fail("exhausted", "分享下载次数已用完");
		}
		if (!extras.verifySharePassword(row, pwd)) {
			return fail("needpassword", "需要访问密码或密码不正确");
		}
		row.put("ok", true);
		return row;
	}

	@RequestMapping(value = { "/info.ajax" }, produces = "application/json;charset=UTF-8")
	@ResponseBody
	public String info(@RequestParam("token") String token) {
		Map<String, Object> row = extras.findShare(token);
		if (row == null) {
			return json(fail("notfound", "分享链接不存在"));
		}
		Map<String, Object> r = new LinkedHashMap<>();
		if (((Number) row.get("enabled")).intValue() != 1) {
			return json(fail("disabled", "分享已被取消"));
		}
		long exp = ((Number) row.get("expireAt")).longValue();
		if (exp > 0 && System.currentTimeMillis() > exp) {
			return json(fail("expired", "分享已过期"));
		}
		int max = ((Number) row.get("maxDownloads")).intValue();
		int dl = ((Number) row.get("downloads")).intValue();
		if (max > 0 && dl >= max) {
			return json(fail("exhausted", "分享下载次数已用完"));
		}
		r.put("ok", true);
		r.put("kind", row.get("kind"));
		r.put("name", row.get("name"));
		r.put("owner", row.get("owner"));
		r.put("needsPassword", row.get("pwd") != null && !String.valueOf(row.get("pwd")).isEmpty());
		r.put("expireAt", exp);
		r.put("maxDownloads", max);
		r.put("downloads", dl);
		if ("file".equals(row.get("kind"))) {
			Node n = nm.queryById(String.valueOf(row.get("targetId")));
			r.put("size", n == null ? 0L : parseSize(n.getFileSize()));
			r.put("available", n != null && fbu.getFileFromBlocks(n) != null);
		} else {
			r.put("available", fm.queryById(String.valueOf(row.get("targetId"))) != null);
		}
		return json(r);
	}

	private long parseSize(String s) {
		try {
			return Long.parseLong(s);
		} catch (Exception e) {
			return 0L;
		}
	}

	@RequestMapping(value = { "/list.ajax" }, produces = "application/json;charset=UTF-8")
	@ResponseBody
	public String list(@RequestParam("token") String token,
			@RequestParam(value = "pwd", required = false) String pwd,
			@RequestParam(value = "fid", required = false) String fid) {
		Map<String, Object> chk = checkAccess(token, pwd);
		if (!Boolean.TRUE.equals(chk.get("ok"))) {
			return json(chk);
		}
		final String kind = String.valueOf(chk.get("kind"));
		final String rootId = String.valueOf(chk.get("targetId"));
		if ("file".equals(kind)) {
			Map<String, Object> r = new LinkedHashMap<>();
			r.put("ok", true);
			r.put("folder", null);
			r.put("folders", new ArrayList<>());
			List<Map<String, Object>> files = new ArrayList<>();
			Node n = nm.queryById(rootId);
			if (n != null) {
				Map<String, Object> f = new LinkedHashMap<>();
				f.put("id", n.getFileId());
				f.put("name", n.getFileName());
				f.put("size", parseSize(n.getFileSize()));
				f.put("date", n.getFileCreationDate());
				files.add(f);
			}
			r.put("files", files);
			r.put("rootFolderId", null);
			return json(r);
		}
		Folder root = fm.queryById(rootId);
		if (root == null) {
			return json(fail("notfound", "分享的文件夹已不存在"));
		}
		String curId = (fid == null || fid.isEmpty()) ? rootId : fid;
		if (!isDescendantFolder(curId, rootId)) {
			return json(fail("forbidden", "无权访问该目录"));
		}
		Folder cur = fm.queryById(curId);
		if (cur == null) {
			return json(fail("notfound", "目录不存在"));
		}
		Map<String, Object> r = new LinkedHashMap<>();
		r.put("ok", true);
		r.put("rootFolderId", rootId);
		Map<String, Object> folder = new LinkedHashMap<>();
		folder.put("id", cur.getFolderId());
		folder.put("name", cur.getFolderName());
		folder.put("parent", curId.equals(rootId) ? "" : cur.getFolderParent());
		r.put("folder", folder);
		List<Map<String, Object>> folders = new ArrayList<>();
		for (Folder f : fm.queryByParentId(curId)) {
			Map<String, Object> m = new LinkedHashMap<>();
			m.put("id", f.getFolderId());
			m.put("name", f.getFolderName());
			m.put("date", f.getFolderCreationDate());
			folders.add(m);
		}
		List<Map<String, Object>> files = new ArrayList<>();
		for (Node n : nm.queryByParentFolderId(curId)) {
			Map<String, Object> m = new LinkedHashMap<>();
			m.put("id", n.getFileId());
			m.put("name", n.getFileName());
			m.put("size", parseSize(n.getFileSize()));
			m.put("date", n.getFileCreationDate());
			files.add(m);
		}
		r.put("folders", folders);
		r.put("files", files);
		return json(r);
	}

	@RequestMapping(value = { "/download.do" })
	public void download(@RequestParam("token") String token,
			@RequestParam(value = "pwd", required = false) String pwd,
			@RequestParam("id") String id, HttpServletResponse response) throws IOException {
		Map<String, Object> chk = checkAccess(token, pwd);
		if (!Boolean.TRUE.equals(chk.get("ok"))) {
			response.setStatus(HttpServletResponse.SC_FORBIDDEN);
			response.setContentType("application/json;charset=UTF-8");
			response.getWriter().write(json(chk));
			return;
		}
		final String kind = String.valueOf(chk.get("kind"));
		final String rootId = String.valueOf(chk.get("targetId"));
		Node n = nm.queryById(id);
		if (n == null) {
			response.sendError(404);
			return;
		}
		boolean allowed = "file".equals(kind) ? n.getFileId().equals(rootId) : isFileInSharedFolder(n, rootId);
		if (!allowed) {
			response.setStatus(HttpServletResponse.SC_FORBIDDEN);
			response.setContentType("application/json;charset=UTF-8");
			response.getWriter().write(json(fail("forbidden", "该文件不在此分享范围内")));
			return;
		}
		File block = fbu.getFileFromBlocks(n);
		if (block == null) {
			response.sendError(404);
			return;
		}
		extras.incrementDownloads(token);
		String enc = URLEncoder.encode(n.getFileName(), "UTF-8").replace("+", "%20");
		response.setContentType("application/octet-stream");
		response.setHeader("Content-Disposition", "attachment; filename*=UTF-8''" + enc);
		response.setContentLengthLong(block.length());
		try (BufferedInputStream in = new BufferedInputStream(new FileInputStream(block));
				OutputStream out = response.getOutputStream()) {
			byte[] buf = new byte[65536];
			int len;
			while ((len = in.read(buf)) > 0) {
				out.write(buf, 0, len);
			}
			out.flush();
		}
	}
}
