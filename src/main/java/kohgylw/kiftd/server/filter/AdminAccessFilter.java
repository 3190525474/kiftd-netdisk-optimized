package kohgylw.kiftd.server.filter;

import java.io.IOException;
import java.net.URLEncoder;

import javax.servlet.Filter;
import javax.servlet.FilterChain;
import javax.servlet.FilterConfig;
import javax.servlet.ServletException;
import javax.servlet.ServletRequest;
import javax.servlet.ServletResponse;
import javax.servlet.annotation.WebFilter;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

import org.springframework.core.annotation.Order;

import kohgylw.kiftd.server.util.ConfigureReader;

/**
 * Route-level guard for the separated admin namespace (/admin/*, /adminApi/*).
 * User pages never expose or link to these routes.
 */
@WebFilter(urlPatterns = { "/admin", "/admin/*", "/adminApi/*" })
@Order(1)
public class AdminAccessFilter implements Filter {

	@Override
	public void init(FilterConfig filterConfig) throws ServletException {
	}

	@Override
	public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
			throws IOException, ServletException {
		final HttpServletRequest hsq = (HttpServletRequest) request;
		final HttpServletResponse hsr = (HttpServletResponse) response;
		final String path = hsq.getRequestURI().substring(hsq.getContextPath().length());
		final HttpSession session = hsq.getSession(false);
		final String account = session == null ? null : (String) session.getAttribute("ACCOUNT");
		final ConfigureReader cr = ConfigureReader.instance();
		final boolean allowed = account != null && cr.foundAccount(account) && cr.isAccountActive(account)
				&& cr.isSuperAdmin(account);
		if (allowed) {
			chain.doFilter(request, response);
			return;
		}
		if (path.startsWith("/adminApi/")) {
			hsr.setStatus(HttpServletResponse.SC_FORBIDDEN);
			hsr.setContentType("application/json;charset=UTF-8");
			hsr.getWriter().write("{\"ok\":false,\"code\":\"forbidden\",\"msg\":\"需要超级管理员权限\"}");
			return;
		}
		if (account != null && cr.foundAccount(account)) {
			hsr.sendRedirect("/home.html");
			return;
		}
		hsr.sendRedirect("/prv/login.html?next=" + URLEncoder.encode("/admin/", "UTF-8"));
	}

	@Override
	public void destroy() {
	}
}
