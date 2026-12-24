package kohgylw.kiftd.server.service.impl;

import java.io.File;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import javax.annotation.Resource;

import org.springframework.stereotype.Service;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import kohgylw.kiftd.server.mapper.FolderMapper;
import kohgylw.kiftd.server.mapper.NodeMapper;
import kohgylw.kiftd.server.model.Folder;
import kohgylw.kiftd.server.model.Node;
import kohgylw.kiftd.server.util.ConfigureReader;
import kohgylw.kiftd.server.util.DedupUtil;
import kohgylw.kiftd.server.util.ExtraDb;
import kohgylw.kiftd.server.util.FileNodeUtil;
import kohgylw.kiftd.server.util.ServerTimeUtil;

/**
 * 网页回收站：删除文件/文件夹时登记快照并保留物理文件块，支持列表、恢复、彻底删除、清空与到期清理。
 * 数据表：RECYCLE（条目快照）与 RECYCLE_FILE（条目与文件块路径的引用关系）。
 */
@Service
public class RecycleBinService {

	@Resource
	private NodeMapper nm;
	@Resource
	private FolderMapper fm;
	@Resource
	private Gson gson;

	/**
	 * 当前是否启用网页回收站（保留天数 > 0 且为登录账户操作）。
	 */
	public boolean enabled(String account) {
		return account != null && ConfigureReader.instance().getRecycleRetentionDays() > 0;
	}

	private long parseSize(String s) {
		try {
			return Long.parseLong(s);
		} catch (Exception e) {
			return 0L;
		}
	}

	/**
	 * 登记单个文件的回收快照。返回回收条目ID；未启用或失败返回 null。
	 */
	public String recycleFile(final Node n, final String account) {
		if (!enabled(account) || n == null || n.getFileParentFolder() == null) {
			return null;
		}
		final String id = UUID.randomUUID().toString();
		final Map<String, Object> p = new LinkedHashMap<>();
		p.put("fileName", n.getFileName());
		p.put("fileSize", n.getFileSize());
		p.put("fileParentFolder", n.getFileParentFolder());
		p.put("fileCreationDate", n.getFileCreationDate());
		p.put("fileCreator", n.getFileCreator());
		p.put("filePath", n.getFilePath());
		final String payload = gson.toJson(p);
		ExtraDb.execUpdate(c -> {
			try (PreparedStatement ps = c.prepareStatement(
					"INSERT INTO RECYCLE (id, item_type, item_name, owner, original_parent, item_size, created_at, payload) VALUES (?,?,?,?,?,?,?,?)")) {
				ps.setString(1, id);
				ps.setString(2, "file");
				ps.setString(3, n.getFileName());
				ps.setString(4, account);
				ps.setString(5, n.getFileParentFolder());
				ps.setLong(6, parseSize(n.getFileSize()));
				ps.setLong(7, System.currentTimeMillis());
				ps.setString(8, payload);
				ps.executeUpdate();
			}
			try (PreparedStatement ps = c
					.prepareStatement("INSERT INTO RECYCLE_FILE (recycle_id, file_path) VALUES (?, ?)")) {
				ps.setString(1, id);
				ps.setString(2, n.getFilePath());
				ps.executeUpdate();
			}
			return null;
		});
		return id;
	}

	/**
	 * 登记文件夹整棵子树的回收快照（删除前调用）。
	 */
	public String recycleFolder(final Folder folder, final String account) {
		if (!enabled(account) || folder == null || "root".equals(folder.getFolderId())) {
			return null;
		}
		final List<String> filePaths = new ArrayList<>();
		final Map<String, Object> tree = snapshotFolder(folder, filePaths);
		final String id = UUID.randomUUID().toString();
		final String payload = gson.toJson(tree);
		double totalD = 0D;
		try {
			totalD = Double.parseDouble(String.valueOf(tree.get("size")));
		} catch (Exception ignored) {
		}
		final long total = (long) totalD;
		ExtraDb.execUpdate(c -> {
			try (PreparedStatement ps = c.prepareStatement(
					"INSERT INTO RECYCLE (id, item_type, item_name, owner, original_parent, item_size, created_at, payload) VALUES (?,?,?,?,?,?,?,?)")) {
				ps.setString(1, id);
				ps.setString(2, "folder");
				ps.setString(3, folder.getFolderName());
				ps.setString(4, account);
				ps.setString(5, folder.getFolderParent());
				ps.setLong(6, total);
				ps.setLong(7, System.currentTimeMillis());
				ps.setString(8, payload);
				ps.executeUpdate();
			}
			return null;
		});
		for (String path : filePaths) {
			ExtraDb.execUpdate(c -> {
				try (PreparedStatement ps = c
						.prepareStatement("INSERT INTO RECYCLE_FILE (recycle_id, file_path) VALUES (?, ?)")) {
					ps.setString(1, id);
					ps.setString(2, path);
					ps.executeUpdate();
				}
				return null;
			});
		}
		return id;
	}

	private Map<String, Object> snapshotFolder(final Folder f, final List<String> filePaths) {
		final Map<String, Object> m = new LinkedHashMap<>();
		m.put("kind", "folder");
		m.put("name", f.getFolderName());
		m.put("creationDate", f.getFolderCreationDate());
		m.put("creator", f.getFolderCreator());
		m.put("constraint", f.getFolderConstraint());
		final List<Map<String, Object>> folders = new ArrayList<>();
		final List<Map<String, Object>> files = new ArrayList<>();
		long total = 0L;
		try {
			List<Folder> children = fm.queryByParentId(f.getFolderId());
			if (children != null) {
				for (Folder child : children) {
					folders.add(snapshotFolder(child, filePaths));
				}
			}
			List<Node> fsn = nm.queryByParentFolderId(f.getFolderId());
			if (fsn != null) {
				for (Node n : fsn) {
					Map<String, Object> fm2 = new LinkedHashMap<>();
					fm2.put("name", n.getFileName());
					fm2.put("size", n.getFileSize());
					fm2.put("creationDate", n.getFileCreationDate());
					fm2.put("creator", n.getFileCreator());
					fm2.put("path", n.getFilePath());
					files.add(fm2);
					if (n.getFilePath() != null) {
						filePaths.add(n.getFilePath());
					}
					total += parseSize(n.getFileSize());
				}
			}
		} catch (Exception ignored) {
		}
		m.put("folders", folders);
		m.put("files", files);
		m.put("size", total);
		return m;
	}

	/**
	 * 删除文件节点失败时撤销回收登记。
	 */
	public void discard(final String recycleId) {
		if (recycleId == null) {
			return;
		}
		ExtraDb.update("DELETE FROM RECYCLE_FILE WHERE recycle_id = ?", recycleId);
		ExtraDb.update("DELETE FROM RECYCLE WHERE id = ?", recycleId);
	}

	// ===== 查询 =====
	public List<Map<String, Object>> list(final String account, final boolean adminAll) {
		purgeExpired();
		final List<Map<String, Object>> out = new ArrayList<>();
		ExtraDb.exec(c -> {
			final String sql = adminAll ? "SELECT id, item_type, item_name, owner, original_parent, item_size, created_at FROM RECYCLE ORDER BY created_at DESC"
					: "SELECT id, item_type, item_name, owner, original_parent, item_size, created_at FROM RECYCLE WHERE owner = ? ORDER BY created_at DESC";
			try (PreparedStatement ps = c.prepareStatement(sql)) {
				if (!adminAll) {
					ps.setString(1, account);
				}
				try (ResultSet rs = ps.executeQuery()) {
					while (rs.next()) {
						Map<String, Object> m = new LinkedHashMap<>();
						m.put("id", rs.getString(1));
						m.put("type", rs.getString(2));
						m.put("name", rs.getString(3));
						m.put("owner", rs.getString(4));
						m.put("originalParent", rs.getString(5));
						m.put("size", rs.getLong(6));
						m.put("createdAt", rs.getLong(7));
						out.add(m);
					}
				}
			}
			return null;
		}, null);
		for (Map<String, Object> m : out) {
			String fid = String.valueOf(m.get("originalParent"));
			Folder f = null;
			try {
				f = fm.queryById(fid);
			} catch (Exception ignored) {
			}
			m.put("parentName", f == null ? "" : f.getFolderName());
			m.put("expiresAt", expiresAt(((Number) m.get("createdAt")).longValue()));
		}
		return out;
	}

	private long expiresAt(final long createdAt) {
		int days = ConfigureReader.instance().getRecycleRetentionDays();
		if (days <= 0) {
			return 0L;
		}
		return createdAt + days * 86400000L;
	}

	// ===== 恢复 =====
	private Map<String, Object> loadRow(final String id) {
		final Map<String, Object> row = new LinkedHashMap<>();
		ExtraDb.exec(c -> {
			try (PreparedStatement ps = c.prepareStatement(
					"SELECT id, item_type, item_name, owner, original_parent, item_size, created_at, payload FROM RECYCLE WHERE id = ?")) {
				ps.setString(1, id);
				try (ResultSet rs = ps.executeQuery()) {
					if (rs.next()) {
						row.put("id", rs.getString(1));
						row.put("type", rs.getString(2));
						row.put("name", rs.getString(3));
						row.put("owner", rs.getString(4));
						row.put("originalParent", rs.getString(5));
						row.put("size", rs.getLong(6));
						row.put("createdAt", rs.getLong(7));
						row.put("payload", rs.getString(8));
					}
				}
			}
			return null;
		}, null);
		return row.isEmpty() ? null : row;
	}

	private List<String> refsOf(final String id) {
		final List<String> refs = new ArrayList<>();
		ExtraDb.exec(c -> {
			try (PreparedStatement ps = c.prepareStatement("SELECT file_path FROM RECYCLE_FILE WHERE recycle_id = ?")) {
				ps.setString(1, id);
				try (ResultSet rs = ps.executeQuery()) {
					while (rs.next()) {
						String p = rs.getString(1);
						if (p != null && !p.isEmpty()) {
							refs.add(p);
						}
					}
				}
			}
			return null;
		}, null);
		return refs;
	}

	/**
	 * 清理不再被任何文件节点或回收条目引用的物理文件块。
	 */
	private void purgeBlocks(final List<String> refs) {
		if (refs == null) {
			return;
		}
		for (String path : refs) {
			if (path == null || path.isEmpty()) {
				continue;
			}
			try {
				List<Node> nodes = nm.queryByPath(path);
				if (nodes != null && !nodes.isEmpty()) {
					continue;
				}
				if (DedupUtil.isRetainedByRecycle(path)) {
					continue;
				}
				File f = DedupUtil.resolveBlockFile(path);
				if (f != null && f.exists()) {
					f.delete();
				}
				DedupUtil.forget(path);
			} catch (Exception ignored) {
			}
		}
	}

	private String safeParent(final String preferred) {
		if (preferred != null && fm.queryById(preferred) != null) {
			return preferred;
		}
		return "root";
	}

	/**
	 * 恢复回收站条目到原目录（原目录不存在时恢复到根目录；同名自动重命名）。
	 *
	 * @return 结果映射：ok / msg / type / name
	 */
	public Map<String, Object> restore(final String id, final String actor, final boolean adminAll) {
		final Map<String, Object> res = new LinkedHashMap<>();
		final Map<String, Object> row = loadRow(id);
		if (row == null) {
			res.put("ok", false);
			res.put("msg", "回收站条目不存在或已被清理");
			return res;
		}
		final String owner = String.valueOf(row.get("owner"));
		if (!adminAll && !owner.equalsIgnoreCase(actor)) {
			res.put("ok", false);
			res.put("msg", "无权操作该回收站条目");
			return res;
		}
		try {
			final String parentId = safeParent(String.valueOf(row.get("originalParent")));
			final String type = String.valueOf(row.get("type"));
			if ("file".equals(type)) {
				Map<String, Object> p = gson.fromJson(String.valueOf(row.get("payload")),
						new TypeToken<Map<String, Object>>() {
						}.getType());
				String path = String.valueOf(p.get("filePath"));
				if (DedupUtil.resolveBlockFile(path) == null) {
					res.put("ok", false);
					res.put("msg", "物理文件块已丢失，无法恢复");
					return res;
				}
				String baseName = String.valueOf(p.get("fileName"));
				List<Node> siblings = nm.queryByParentFolderId(parentId);
				final String finalName = FileNodeUtil.getNewNodeName(baseName, siblings == null ? new ArrayList<>() : siblings);
				Node node = new Node();
				node.setFileId(UUID.randomUUID().toString());
				node.setFileName(finalName);
				node.setFileSize(String.valueOf(p.get("fileSize")));
				node.setFileParentFolder(parentId);
				node.setFileCreationDate(String.valueOf(p.get("fileCreationDate")));
				node.setFileCreator(String.valueOf(p.get("fileCreator")));
				node.setFilePath(path);
				if (nm.insert(node) <= 0) {
					res.put("ok", false);
					res.put("msg", "恢复失败：写入文件节点失败");
					return res;
				}
				final String parentName = folderName(parentId);
				cleanupRecycleRow(id);
				res.put("ok", true);
				res.put("type", "file");
				res.put("name", finalName);
				res.put("parentId", parentId);
				res.put("msg", "已恢复到「" + parentName + "」：" + finalName);
				return res;
			} else {
				Map<String, Object> tree = gson.fromJson(String.valueOf(row.get("payload")),
						new TypeToken<Map<String, Object>>() {
						}.getType());
				Map<String, Object> created = restoreFolderTree(tree, parentId, true);
				final String parentName = folderName(parentId);
				cleanupRecycleRow(id);
				res.put("ok", true);
				res.put("type", "folder");
				res.put("name", created.get("name"));
				res.put("folderId", created.get("folderId"));
				res.put("parentId", parentId);
				res.put("msg", "文件夹已恢复到「" + parentName + "」：" + created.get("name"));
				return res;
			}
		} catch (Exception e) {
			res.put("ok", false);
			res.put("msg", "恢复失败：" + e.getMessage());
			return res;
		}
	}

	private String folderName(final String parentId) {
		try {
			Folder f = fm.queryById(parentId);
			return f == null ? "根目录" : f.getFolderName();
		} catch (Exception e) {
			return "根目录";
		}
	}

	@SuppressWarnings("unchecked")
	private Map<String, Object> restoreFolderTree(final Map<String, Object> tree, final String parentId,
			final boolean topLevel) throws Exception {
		String name = String.valueOf(tree.get("name"));
		List<Folder> siblings = fm.queryByParentId(parentId);
		if (nameConflictFolder(siblings, name)) {
			if (topLevel) {
				String base = name;
				int n = 1;
				String candidate = base + " (恢复)";
				while (nameConflictFolder(siblings, candidate)) {
					n++;
					candidate = base + " (恢复 " + n + ")";
				}
				name = candidate;
			} else {
				name = name + " (" + UUID.randomUUID().toString().substring(0, 4) + ")";
			}
		}
		Folder f = new Folder();
		f.setFolderId(UUID.randomUUID().toString());
		f.setFolderName(name.length() > 128 ? name.substring(0, 128) : name);
		Object cd = tree.get("creationDate");
		f.setFolderCreationDate(cd == null ? ServerTimeUtil.accurateToDay() : String.valueOf(cd));
		Object cr = tree.get("creator");
		f.setFolderCreator(cr == null ? "匿名用户" : String.valueOf(cr));
		f.setFolderParent(parentId);
		int constraint = 0;
		try {
			constraint = (int) Double.parseDouble(String.valueOf(tree.get("constraint")));
		} catch (Exception ignored) {
		}
		f.setFolderConstraint(constraint);
		if (fm.insertNewFolder(f) <= 0) {
			throw new Exception("写入文件夹失败");
		}
		Object filesObj = tree.get("files");
		if (filesObj instanceof List) {
			for (Object o : (List<Object>) filesObj) {
				Map<String, Object> fmj = (Map<String, Object>) o;
				String path = String.valueOf(fmj.get("path"));
				if (DedupUtil.resolveBlockFile(path) == null) {
					continue;
				}
				Node node = new Node();
				node.setFileId(UUID.randomUUID().toString());
				String fn = String.valueOf(fmj.get("name"));
				node.setFileName(fn);
				node.setFileSize(String.valueOf(fmj.get("size")));
				node.setFileParentFolder(f.getFolderId());
				node.setFileCreationDate(String.valueOf(fmj.get("creationDate")));
				node.setFileCreator(String.valueOf(fmj.get("creator")));
				node.setFilePath(path);
				nm.insert(node);
			}
		}
		Object foldersObj = tree.get("folders");
		if (foldersObj instanceof List) {
			for (Object o : (List<Object>) foldersObj) {
				restoreFolderTree((Map<String, Object>) o, f.getFolderId(), false);
			}
		}
		Map<String, Object> out = new HashMap<>();
		out.put("folderId", f.getFolderId());
		out.put("name", name);
		return out;
	}

	private boolean nameConflictFolder(List<Folder> siblings, String name) {
		if (siblings == null) {
			return false;
		}
		for (Folder f : siblings) {
			if (f.getFolderName().equals(name)) {
				return true;
			}
		}
		return false;
	}

	private void cleanupRecycleRow(final String id) {
		List<String> refs = refsOf(id);
		ExtraDb.update("DELETE FROM RECYCLE_FILE WHERE recycle_id = ?", id);
		ExtraDb.update("DELETE FROM RECYCLE WHERE id = ?", id);
		purgeBlocks(refs);
	}

	/**
	 * 彻底删除单个回收站条目（并清理不再被引用的物理文件块）。
	 */
	public Map<String, Object> deletePermanent(final String id, final String actor, final boolean adminAll) {
		final Map<String, Object> res = new LinkedHashMap<>();
		final Map<String, Object> row = loadRow(id);
		if (row == null) {
			res.put("ok", false);
			res.put("msg", "条目不存在");
			return res;
		}
		if (!adminAll && !String.valueOf(row.get("owner")).equalsIgnoreCase(actor)) {
			res.put("ok", false);
			res.put("msg", "无权操作");
			return res;
		}
		List<String> refs = refsOf(id);
		ExtraDb.update("DELETE FROM RECYCLE_FILE WHERE recycle_id = ?", id);
		ExtraDb.update("DELETE FROM RECYCLE WHERE id = ?", id);
		purgeBlocks(refs);
		res.put("ok", true);
		res.put("msg", "已彻底删除");
		return res;
	}

	/**
	 * 清空回收站（普通用户仅清空自己的，管理员可清空全部）。
	 */
	public Map<String, Object> clear(final String actor, final boolean adminAll) {
		final List<Map<String, Object>> items = list(actor, adminAll);
		int count = 0;
		for (Map<String, Object> it : items) {
			Map<String, Object> r = deletePermanent(String.valueOf(it.get("id")), actor, adminAll);
			if (Boolean.TRUE.equals(r.get("ok"))) {
				count++;
			}
		}
		Map<String, Object> res = new LinkedHashMap<>();
		res.put("ok", true);
		res.put("count", count);
		res.put("msg", "已清空 " + count + " 个回收站条目");
		return res;
	}

	/**
	 * 清理已过期的回收站条目，返回清理数量。
	 */
	public int purgeExpired() {
		final int days = ConfigureReader.instance().getRecycleRetentionDays();
		final long cutoff = days <= 0 ? Long.MAX_VALUE : System.currentTimeMillis() - days * 86400000L;
		final List<String> ids = new ArrayList<>();
		ExtraDb.exec(c -> {
			try (PreparedStatement ps = c.prepareStatement("SELECT id FROM RECYCLE WHERE created_at < ?")) {
				ps.setLong(1, cutoff);
				try (ResultSet rs = ps.executeQuery()) {
					while (rs.next()) {
						ids.add(rs.getString(1));
					}
				}
			}
			return null;
		}, null);
		for (String id : ids) {
			deletePermanent(id, null, true);
		}
		return ids.size();
	}
}
