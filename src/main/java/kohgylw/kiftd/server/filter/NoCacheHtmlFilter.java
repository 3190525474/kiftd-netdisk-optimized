package kohgylw.kiftd.server.filter;

import java.io.IOException;

import javax.servlet.Filter;
import javax.servlet.FilterChain;
import javax.servlet.FilterConfig;
import javax.servlet.ServletException;
import javax.servlet.ServletRequest;
import javax.servlet.ServletResponse;
import javax.servlet.annotation.WebFilter;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.springframework.core.annotation.Order;

/**
 * 页面入口禁止浏览器缓存：避免升级/修复后仍加载到旧 HTML，导致旧脚本缺少超时与错误恢复逻辑。
 * 仅作用于 .html 页面与目录入口，静态资源仍由版本号查询串（?v=）控制缓存，下载与接口不受影响。
 */
@WebFilter(urlPatterns = { "/*" })
@Order(5)
public class NoCacheHtmlFilter implements Filter {

	@Override
	public void init(FilterConfig filterConfig) throws ServletException {
	}

	@Override
	public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
			throws IOException, ServletException {
		if (request instanceof HttpServletRequest && response instanceof HttpServletResponse) {
			final HttpServletRequest req = (HttpServletRequest) request;
			final HttpServletResponse res = (HttpServletResponse) response;
			final String uri = req.getRequestURI();
			if (uri != null && (uri.endsWith(".html") || uri.endsWith("/"))) {
				res.setHeader("Cache-Control", "no-store, no-cache, must-revalidate, max-age=0");
				res.setHeader("Pragma", "no-cache");
				res.setHeader("Expires", "0");
			}
		}
		chain.doFilter(request, response);
	}

	@Override
	public void destroy() {
	}
}
