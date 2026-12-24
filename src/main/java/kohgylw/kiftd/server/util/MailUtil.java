package kohgylw.kiftd.server.util;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/**
 * 轻量 SMTP 发信工具（不依赖 javax.mail）：支持 none / STARTTLS / SSL 三种连接方式与 AUTH LOGIN。
 */
public final class MailUtil {

	private MailUtil() {
	}

	public static class MailConfig {
		public String host;
		public int port = 25;
		public String secure = "none";
		public String user = "";
		public String password = "";
		public String from = "";
	}

	public static MailConfig currentConfig() {
		ConfigureReader cr = ConfigureReader.instance();
		MailConfig c = new MailConfig();
		c.host = cr.getSmtpHost();
		c.port = cr.getSmtpPort();
		c.secure = cr.getSmtpSecure();
		c.user = cr.getSmtpUser();
		c.password = cr.getSmtpPassword();
		c.from = cr.getSmtpFrom();
		if (c.from == null || c.from.trim().isEmpty()) {
			c.from = c.user;
		}
		return c;
	}

	public static boolean isConfigured() {
		MailConfig c = currentConfig();
		return c.host != null && !c.host.trim().isEmpty();
	}

	/**
	 * 发送纯文本 UTF-8 邮件（Base64 正文）。
	 */
	public static void send(final MailConfig cfg, final String to, final String subject, final String body)
			throws Exception {
		if (cfg == null || cfg.host == null || cfg.host.trim().isEmpty()) {
			throw new IOException("SMTP 未配置");
		}
		if (to == null || to.trim().isEmpty() || !to.contains("@")) {
			throw new IOException("收件人邮箱格式无效");
		}
		if (cfg.from == null || cfg.from.trim().isEmpty()) {
			throw new IOException("发件人地址（smtp.from）未配置");
		}
		Socket socket = new Socket();
		socket.connect(new InetSocketAddress(cfg.host.trim(), cfg.port), 8000);
		socket.setSoTimeout(10000);
		try {
			if ("ssl".equalsIgnoreCase(cfg.secure)) {
				SSLSocketFactory sf = SSLContext.getDefault().getSocketFactory();
				SSLSocket ssl = (SSLSocket) sf.createSocket(socket, cfg.host, cfg.port, true);
				ssl.startHandshake();
				socket = ssl;
			}
			BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
			BufferedWriter out = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));
			expect(in, 220);
			write(out, "EHLO kiftd.local");
			expect(in, 250);
			if ("starttls".equalsIgnoreCase(cfg.secure)) {
				write(out, "STARTTLS");
				expect(in, 220);
				SSLSocket ssl = (SSLSocket) ((SSLSocketFactory) SSLSocketFactory.getDefault()).createSocket(socket,
						cfg.host, cfg.port, true);
				ssl.startHandshake();
				socket = ssl;
				in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
				out = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));
				write(out, "EHLO kiftd.local");
				expect(in, 250);
			}
			if (cfg.user != null && !cfg.user.isEmpty()) {
				write(out, "AUTH LOGIN");
				expect(in, 334);
				write(out, Base64.getEncoder().encodeToString(cfg.user.getBytes(StandardCharsets.UTF_8)));
				expect(in, 334);
				write(out, Base64.getEncoder().encodeToString(
						(cfg.password == null ? "" : cfg.password).getBytes(StandardCharsets.UTF_8)));
				expect(in, 235);
			}
			write(out, "MAIL FROM:<" + cfg.from.trim() + ">");
			expect(in, 250);
			write(out, "RCPT TO:<" + to.trim() + ">");
			expectAny(in, 250, 251);
			write(out, "DATA");
			expect(in, 354);
			String msg = buildMessage(cfg.from.trim(), to.trim(), subject, body);
			out.write(msg);
			out.flush();
			write(out, ".");
			expect(in, 250);
			write(out, "QUIT");
		} finally {
			try {
				socket.close();
			} catch (Exception ignored) {
			}
		}
	}

	private static String buildMessage(final String from, final String to, final String subject, final String body) {
		String boundary = "kiftd_" + System.currentTimeMillis();
		StringBuilder sb = new StringBuilder();
		sb.append("From: <").append(from).append(">\r\n");
		sb.append("To: <").append(to).append(">\r\n");
		sb.append("Subject: =?UTF-8?B?")
				.append(Base64.getEncoder().encodeToString((subject == null ? "" : subject).getBytes(StandardCharsets.UTF_8)))
				.append("?=\r\n");
		sb.append("MIME-Version: 1.0\r\n");
		sb.append("Content-Type: text/plain; charset=UTF-8\r\n");
		sb.append("Content-Transfer-Encoding: base64\r\n");
		sb.append("Date: ").append(java.time.ZonedDateTime.now()
				.format(java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME)).append("\r\n");
		sb.append("\r\n");
		String b64 = Base64.getMimeEncoder(76, "\r\n".getBytes(StandardCharsets.UTF_8))
				.encodeToString((body == null ? "" : body).getBytes(StandardCharsets.UTF_8));
		sb.append(b64).append("\r\n");
		return sb.toString();
	}

	private static void write(final BufferedWriter out, final String line) throws IOException {
		out.write(line);
		out.write("\r\n");
		out.flush();
	}

	private static String readReply(final BufferedReader in) throws IOException {
		StringBuilder sb = new StringBuilder();
		String line;
		while ((line = in.readLine()) != null) {
			sb.append(line).append('\n');
			if (line.length() < 4 || line.charAt(3) != '-') {
				break;
			}
		}
		return sb.toString();
	}

	private static void expect(final BufferedReader in, final int code) throws IOException {
		expectAny(in, code);
	}

	private static void expectAny(final BufferedReader in, final int... codes) throws IOException {
		String reply = readReply(in);
		if (reply.isEmpty()) {
			throw new IOException("SMTP 服务器提前关闭连接");
		}
		int got;
		try {
			got = Integer.parseInt(reply.substring(0, 3));
		} catch (Exception e) {
			throw new IOException("SMTP 响应无法解析：" + reply.trim());
		}
		for (int c : codes) {
			if (got == c) {
				return;
			}
		}
		throw new IOException("SMTP 错误(" + got + ")：" + reply.trim().replace('\n', ' '));
	}
}
