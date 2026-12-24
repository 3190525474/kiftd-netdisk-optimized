package kohgylw.kiftd.server.util;

import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/**
 * <h2>账户密码安全工具</h2>
 * <p>
 * 使用 PBKDF2-HMAC-SHA256 对账户密码进行加盐散列存储，替代原版的明文存储方式。
 * 散列格式：{@code PBKDF2$迭代次数$盐(Base64)$散列(Base64)}。
 * 对于历史配置中的明文密码，校验时保持兼容并在校验成功后自动升级为散列值。
 * </p>
 *
 * @author kiftd-optimized
 */
public final class PasswordUtil {

	public static final String PREFIX = "PBKDF2$";
	private static final int ITERATIONS = 60000;
	private static final int KEY_LENGTH = 256;
	private static final int SALT_SIZE = 16;
	private static final SecureRandom RANDOM = new SecureRandom();

	private PasswordUtil() {
	}

	/**
	 * 判断配置中的值是否已经是 PBKDF2 散列。
	 */
	public static boolean isHashed(String stored) {
		return stored != null && stored.startsWith(PREFIX);
	}

	/**
	 * 将明文密码转换为加盐散列字符串。
	 */
	public static String hash(String plain) {
		if (plain == null) {
			return null;
		}
		byte[] salt = new byte[SALT_SIZE];
		RANDOM.nextBytes(salt);
		byte[] derived = pbkdf2(plain.toCharArray(), salt, ITERATIONS, KEY_LENGTH);
		return PREFIX + ITERATIONS + "$" + Base64.getEncoder().encodeToString(salt) + "$"
				+ Base64.getEncoder().encodeToString(derived);
	}

	/**
	 * 校验密码。兼容历史明文值；使用常量时间比较避免时序攻击。
	 */
	public static boolean verify(String plain, String stored) {
		if (plain == null || stored == null || stored.length() == 0) {
			return false;
		}
		if (!isHashed(stored)) {
			// 历史明文密码：常量时间比较
			return MessageDigest.isEqual(plain.getBytes(java.nio.charset.StandardCharsets.UTF_8),
					stored.getBytes(java.nio.charset.StandardCharsets.UTF_8));
		}
		try {
			String[] parts = stored.split("\\$");
			if (parts.length != 4) {
				return false;
			}
			int iterations = Integer.parseInt(parts[1]);
			byte[] salt = Base64.getDecoder().decode(parts[2]);
			byte[] expected = Base64.getDecoder().decode(parts[3]);
			byte[] actual = pbkdf2(plain.toCharArray(), salt, iterations, expected.length * 8);
			return MessageDigest.isEqual(expected, actual);
		} catch (Exception e) {
			return false;
		}
	}

	private static byte[] pbkdf2(char[] password, byte[] salt, int iterations, int keyLengthBits) {
		try {
			PBEKeySpec spec = new PBEKeySpec(password, salt, iterations, keyLengthBits);
			SecretKeyFactory skf = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
			return skf.generateSecret(spec).getEncoded();
		} catch (Exception e) {
			throw new IllegalStateException("无法生成密码散列", e);
		}
	}
}
