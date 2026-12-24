package kohgylw.kiftd.server.util;

import java.net.URLEncoder;
import java.security.SecureRandom;
import java.util.Locale;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * 标准 TOTP（RFC 6238，HMAC-SHA1，30 秒步长，6 位数字）实现，供管理员两步验证使用。
 */
public final class TotpUtil {

	private TotpUtil() {
	}

	private static final String BASE32 = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
	private static final SecureRandom RND = new SecureRandom();

	/** 生成 160 位随机密钥（Base32，32 字符）。 */
	public static String generateSecret() {
		byte[] buf = new byte[20];
		RND.nextBytes(buf);
		return base32Encode(buf);
	}

	public static String base32Encode(final byte[] data) {
		StringBuilder sb = new StringBuilder();
		int buffer = 0;
		int bitsLeft = 0;
		for (byte b : data) {
			buffer = (buffer << 8) | (b & 0xff);
			bitsLeft += 8;
			while (bitsLeft >= 5) {
				sb.append(BASE32.charAt((buffer >> (bitsLeft - 5)) & 31));
				bitsLeft -= 5;
			}
		}
		if (bitsLeft > 0) {
			sb.append(BASE32.charAt((buffer << (5 - bitsLeft)) & 31));
		}
		return sb.toString();
	}

	public static byte[] base32Decode(final String s) {
		String clean = s == null ? "" : s.replaceAll("[=\\s-]", "").toUpperCase(Locale.ROOT);
		int len = clean.length() * 5 / 8;
		byte[] out = new byte[len];
		int buffer = 0;
		int bitsLeft = 0;
		int idx = 0;
		for (int i = 0; i < clean.length(); i++) {
			int val = BASE32.indexOf(clean.charAt(i));
			if (val < 0) {
				continue;
			}
			buffer = (buffer << 5) | val;
			bitsLeft += 5;
			if (bitsLeft >= 8) {
				out[idx++] = (byte) ((buffer >> (bitsLeft - 8)) & 0xff);
				bitsLeft -= 8;
			}
		}
		return out;
	}

	public static String generateCode(final String secret, final long timeMillis) {
		try {
			byte[] key = base32Decode(secret);
			long counter = timeMillis / 1000L / 30L;
			byte[] msg = new byte[8];
			for (int i = 7; i >= 0; i--) {
				msg[i] = (byte) (counter & 0xff);
				counter >>= 8;
			}
			Mac mac = Mac.getInstance("HmacSHA1");
			mac.init(new SecretKeySpec(key, "HmacSHA1"));
			byte[] hash = mac.doFinal(msg);
			int offset = hash[hash.length - 1] & 0x0f;
			int binary = ((hash[offset] & 0x7f) << 24) | ((hash[offset + 1] & 0xff) << 16)
					| ((hash[offset + 2] & 0xff) << 8) | (hash[offset + 3] & 0xff);
			int otp = binary % 1000000;
			return String.format("%06d", otp);
		} catch (Exception e) {
			return "";
		}
	}

	/**
	 * 校验验证码，允许前后各 1 个时间步长（约 ±30 秒）的时钟偏差。
	 */
	public static boolean verify(final String secret, final String code) {
		if (secret == null || code == null) {
			return false;
		}
		String c = code.replaceAll("\\s", "");
		if (!c.matches("^\\d{6}$")) {
			return false;
		}
		long now = System.currentTimeMillis();
		for (long offset = -1; offset <= 1; offset++) {
			String expect = generateCode(secret, now + offset * 30000L);
			if (expect.equals(c)) {
				return true;
			}
		}
		return false;
	}

	public static String otpauthUri(final String issuer, final String account, final String secret) {
		try {
			String label = URLEncoder.encode(issuer + ":" + account, "UTF-8").replace("+", "%20");
			return "otpauth://totp/" + label + "?secret=" + secret + "&issuer=" + URLEncoder.encode(issuer, "UTF-8")
					+ "&period=30&digits=6";
		} catch (Exception e) {
			return "otpauth://totp/" + account + "?secret=" + secret;
		}
	}
}
