package kohgylw.kiftd.server.filter;

import javax.servlet.annotation.*;
import javax.servlet.*;
import kohgylw.kiftd.server.util.*;
import javax.servlet.http.*;

import org.springframework.core.annotation.Order;

import java.io.*;

@WebFilter
@Order(2)
public class MastLoginFilter implements Filter {
	public void init(final FilterConfig filterConfig) throws ServletException {
	}

	public void doFilter(final ServletRequest request, final ServletResponse response, final FilterChain chain)
			throws IOException, ServletException {
		final ConfigureReader cr = ConfigureReader.instance();
		final boolean s = cr.mustLogin();
		final HttpServletRequest hsq = (HttpServletRequest) request;
		final HttpServletResponse hsr = (HttpServletResponse) response;
		final String url = hsq.getServletPath();
		final HttpSession session = hsq.getSession();
		SessionRegistry.touch(session);
		// 管理后台使用独立路由命名空间，由 AdminAccessFilter 统一鉴权
		if (url.equals("/admin") || url.startsWith("/admin/") || url.startsWith("/adminApi/")) {
			chain.doFilter(request, response);
			return;
		}
		if (url.startsWith("/externalLinksController") || url.startsWith("//externalLinksController")
				|| url.startsWith("/homeController/getNewVerCode.do")
				|| url.startsWith("//homeController/getNewVerCode.do") || url.startsWith("/dav")
				|| url.startsWith("//dav") || url.startsWith("/share.html") || url.startsWith("/shareApi/")
				|| url.startsWith("/api/") || url.equals("/homeController/forgotPassword.ajax")
				|| url.equals("/homeController/resetPassword.ajax")
				|| url.equals("/homeController/forceChangePassword.ajax")) {
			chain.doFilter(request, response);// 外部链接、验证码、WebDAV、公开分享、公开API与找回密码接口直接放行
			return;
		}
		// 如果是无需登录的请求，那么直接放行（如果访问者已经登录，那么会被后面的过滤器重定向至主页，此处无需处理）
		switch (url) {
		case "/prv/login.html":
		case "//prv/login.html":
		case "/homeController/askForAllowSignUpOrNot.ajax":
		case "//homeController/askForAllowSignUpOrNot.ajax":
		case "/prv/signup.html":
		case "//prv/signup.html":
		case "/homeController/getSiteConfig.ajax":
		case "//homeController/getSiteConfig.ajax":
			chain.doFilter(request, response);
			return;
		default:
			break;
		}
		// 会话中的账户若已被删除或禁用/待审核，立即清除登录态
		final Object sessAccount = session.getAttribute("ACCOUNT");
		if (sessAccount != null && (!cr.foundAccount((String) sessAccount) || !cr.isAccountActive((String) sessAccount))) {
			session.removeAttribute("ACCOUNT");
		}
		if (s) {
			if (url.equals("/") || url.endsWith(".html") || url.endsWith(".do")) {
				if (session.getAttribute("ACCOUNT") != null) {
					final String account = (String) session.getAttribute("ACCOUNT");
					if (cr.foundAccount(account) && cr.isAccountActive(account)) {
						chain.doFilter(request, response);
					} else {
						hsr.sendRedirect("/prv/login.html");
					}
				} else {
					hsr.sendRedirect("/prv/login.html");
				}
			} else if (url.endsWith(".ajax")) {
				if (url.equals("/homeController/doLogin.ajax") || url.equals("/homeController/getPublicKey.ajax")
						|| url.equals("/homeController/doSigUp.ajax")) {
					chain.doFilter(request, response);
				} else if (session.getAttribute("ACCOUNT") != null) {
					final String account2 = (String) session.getAttribute("ACCOUNT");
					if (cr.foundAccount(account2) && cr.isAccountActive(account2)) {
						chain.doFilter(request, response);
					} else {
						hsr.setCharacterEncoding("UTF-8");
						final PrintWriter pw = hsr.getWriter();
						pw.print("mustLogin");
						pw.flush();
					}
				} else {
					hsr.setCharacterEncoding("UTF-8");
					final PrintWriter pw2 = hsr.getWriter();
					pw2.print("mustLogin");
					pw2.flush();
				}
			} else {
				chain.doFilter(request, response);
			}
		} else {
			chain.doFilter(request, response);
		}
	}

	public void destroy() {
	}
}
