package kohgylw.kiftd.server.util;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.security.MessageDigest;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import kohgylw.kiftd.printer.Printer;
import kohgylw.kiftd.server.pojo.ExtendStores;

/**
 * 基于 SHA-256 的内容寻址去重工具：相同内容的文件只保存一份文件块，其余文件节点共享该文件块。
 * 索引表 FILEHASH(hash, file_path, file_size) 保存在节点数据库中；引用计数沿用 FILE.file_path。
 */
public final class DedupUtil {

	private DedupUtil() {
	}

	private static final Object[] SAVE_STRIPES = new Object[128];
	static {
		for (int i = 0; i < SAVE_STRIPES.length; i++) {
			SAVE_STRIPES[i] = new Object();
		}
	}

	/**
	 * 按内容哈希分段加锁：同一内容并发上传时串行执行“查重 + 写盘 + 登记”，避免生成重复物理块。
	 */
	public static Object saveLock(final String hash) {
		final int h = hash == null ? 0 : hash.hashCode();
		return SAVE_STRIPES[(h & 0x7fffffff) % SAVE_STRIPES.length];
	}

	private static final AtomicLong HITS = new AtomicLong();
	private static final AtomicLong SAVED_BYTES = new AtomicLong();

	public static String sha256(final InputStream in) {
		try {
			MessageDigest md = MessageDigest.getInstance("SHA-256");
			byte[] buf = new byte[65536];
			int n;
			while ((n = in.read(buf)) > 0) {
				md.update(buf, 0, n);
			}
			return hex(md.digest());
		} catch (Exception e) {
			return null;
		}
	}

	public static String sha256(final File f) {
		try (InputStream in = new FileInputStream(f)) {
			return sha256(in);
		} catch (Exception e) {
			return null;
		}
	}

	private static String hex(final byte[] bytes) {
		StringBuilder sb = new StringBuilder(bytes.length * 2);
		for (byte b : bytes) {
			sb.append(Character.forDigit((b >> 4) & 0xf, 16)).append(Character.forDigit(b & 0xf, 16));
		}
		return sb.toString();
	}

	/**
	 * 根据文件块名称解析实际物理文件（主文件块目录或扩展存储区）。
	 */
	public static File resolveBlockFile(final String blockName) {
		if (blockName == null || blockName.isEmpty()) {
			return null;
		}
		try {
			if (blockName.startsWith("file_")) {
				File f = new File(ConfigureReader.instance().getFileBlockPath(), blockName);
				return f.isFile() ? f : null;
			}
			int us = blockName.indexOf('_');
			if (us <= 0) {
				return null;
			}
			short index = Short.parseShort(blockName.substring(0, us));
			for (ExtendStores es : ConfigureReader.instance().getExtendStores()) {
				if (es.getIndex() == index) {
					File f = new File(es.getPath(), blockName);
					return f.isFile() ? f : null;
				}
			}
		} catch (Exception ignored) {
		}
		return null;
	}

	/**
	 * 查找同哈希、同大小的已存在文件块；失效索引会自动清理。
	 */
	public static File findDuplicate(final String hash, final long size) {
		if (hash == null) {
			return null;
		}
		final String path = ExtraDb.queryString("SELECT file_path FROM FILEHASH WHERE hash = ? AND file_size = ?", hash,
				size);
		if (path == null) {
			return null;
		}
		File f = resolveBlockFile(path);
		if (f == null || !f.isFile() || f.length() != size) {
			ExtraDb.update("DELETE FROM FILEHASH WHERE hash = ? AND file_path = ?", hash, path);
			return null;
		}
		HITS.incrementAndGet();
		SAVED_BYTES.addAndGet(size);
		return f;
	}

	/**
	 * 登记 哈希 -> 文件块 索引（同一哈希仅保留一条）。
	 */
	public static void register(final String hash, final long size, final String blockName) {
		if (hash == null || blockName == null) {
			return;
		}
		ExtraDb.execUpdate(c -> {
			try (PreparedStatement del = c.prepareStatement("DELETE FROM FILEHASH WHERE hash = ?")) {
				del.setString(1, hash);
				del.executeUpdate();
			}
			try (PreparedStatement ins = c
					.prepareStatement("INSERT INTO FILEHASH (hash, file_path, file_size) VALUES (?, ?, ?)")) {
				ins.setString(1, hash);
				ins.setString(2, blockName);
				ins.setLong(3, size);
				ins.executeUpdate();
			}
			return null;
		});
	}

	/**
	 * 物理文件块被删除/移走后，清理指向它的索引。
	 */
	public static void forget(final String blockName) {
		if (blockName == null) {
			return;
		}
		ExtraDb.update("DELETE FROM FILEHASH WHERE file_path = ?", blockName);
	}

	/**
	 * 判断该文件块是否仍被回收站引用（若是，则物理文件块必须保留以便恢复）。
	 */
	public static boolean isRetainedByRecycle(final String blockName) {
		return ExtraDb.queryLong("SELECT COUNT(*) FROM RECYCLE_FILE WHERE file_path = ?", blockName) > 0L;
	}

	/**
	 * 扫描现有全部文件节点引用的文件块并建立去重索引（用于让升级前已有的文件参与后续去重）。
	 *
	 * @return 本次新建索引的文件块数量
	 */
	public static int indexExistingBlocks() {
		final List<String> paths = new ArrayList<>();
		ExtraDb.exec(c -> {
			try (PreparedStatement ps = c.prepareStatement("SELECT DISTINCT file_path FROM FILE");
					ResultSet rs = ps.executeQuery()) {
				while (rs.next()) {
					String p = rs.getString(1);
					if (p != null && !p.isEmpty()) {
						paths.add(p);
					}
				}
			}
			return null;
		}, null);
		int count = 0;
		for (String p : paths) {
			File f = resolveBlockFile(p);
			if (f == null) {
				continue;
			}
			String hash = sha256(f);
			if (hash == null) {
				continue;
			}
			ExtraDb.execUpdate(c -> {
				try (PreparedStatement ps = c
						.prepareStatement("SELECT file_path FROM FILEHASH WHERE hash = ? AND file_size = ?")) {
					ps.setString(1, hash);
					ps.setLong(2, f.length());
					try (ResultSet rs = ps.executeQuery()) {
						if (rs.next()) {
							return null;
						}
					}
				}
				register(hash, f.length(), p);
				return null;
			});
			count++;
		}
		Printer.instance.print("去重索引重建完成，共处理 " + count + " 个文件块。");
		return count;
	}

	/**
	 * 去重统计：逻辑文件数、独立文件块数、估计节省空间、运行时命中次数等。
	 */
	public static Map<String, Object> stats() {
		final Map<String, Object> m = new LinkedHashMap<>();
		long logicalFiles = 0L;
		long uniqueBlocks = 0L;
		long saved = 0L;
		long sharedBlocks = 0L;
		long maxGroup = 1L;
		final Map<String, long[]> groups = new LinkedHashMap<>();
		ExtraDb.exec(c -> {
			try (PreparedStatement ps = c.prepareStatement("SELECT file_path, file_size, COUNT(*) FROM FILE GROUP BY file_path, file_size");
					ResultSet rs = ps.executeQuery()) {
				while (rs.next()) {
					String path = rs.getString(1);
					long size = 0L;
					try {
						size = Long.parseLong(rs.getString(2));
					} catch (Exception ignored) {
					}
					long cnt = rs.getLong(3);
					long[] g = groups.get(path);
					if (g == null) {
						groups.put(path, new long[] { size, cnt });
					} else {
						g[1] += cnt;
					}
				}
			}
			return null;
		}, null);
		for (Map.Entry<String, long[]> en : groups.entrySet()) {
			long size = en.getValue()[0];
			long cnt = en.getValue()[1];
			uniqueBlocks++;
			if (cnt > 1) {
				sharedBlocks++;
				saved += size * (cnt - 1);
				if (cnt > maxGroup) {
					maxGroup = cnt;
				}
			}
			logicalFiles += cnt;
		}
		long indexed = ExtraDb.queryLong("SELECT COUNT(*) FROM FILEHASH");
		m.put("logicalFiles", logicalFiles);
		m.put("uniqueBlocks", uniqueBlocks);
		m.put("sharedBlocks", sharedBlocks);
		m.put("maxReferences", maxGroup);
		m.put("savedBytes", saved);
		m.put("indexedHashes", indexed);
		m.put("runtimeHits", HITS.get());
		m.put("runtimeSavedBytes", SAVED_BYTES.get());
		return m;
	}

	/**
	 * 文件块被删除后，如果存在同哈希的其他索引冲突则无需处理；此处提供空实现占位以便未来扩展。
	 */
	public static void onBlockRemoved(final String blockName) {
		forget(blockName);
	}
}
