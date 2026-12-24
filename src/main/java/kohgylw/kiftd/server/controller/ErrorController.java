package kohgylw.kiftd.server.controller;

import javax.annotation.*;
import kohgylw.kiftd.server.util.*;
import kohgylw.kiftd.printer.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

@ControllerAdvice
public class ErrorController {
	@Resource
	private FileBlockUtil fbu;
	@Resource
	private LogUtil lu;

	@ExceptionHandler(HttpRequestMethodNotSupportedException.class)
	public ResponseEntity<String> handleMethodNotSupported(final HttpRequestMethodNotSupportedException e) {
		return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED)
				.header("Content-Type", "application/json;charset=UTF-8")
				.body("{\"ok\":false,\"code\":\"method_not_allowed\",\"msg\":\"HTTP method not allowed\"}");
	}

	@ExceptionHandler({ MissingServletRequestParameterException.class, MethodArgumentTypeMismatchException.class,
			HttpMessageNotReadableException.class, MissingServletRequestPartException.class })
	public ResponseEntity<String> handleBadRequest(final Exception e) {
		return ResponseEntity.status(HttpStatus.BAD_REQUEST)
				.header("Content-Type", "application/json;charset=UTF-8")
				.body("{\"ok\":false,\"code\":\"bad_request\",\"msg\":\"请求参数缺失或格式不正确\"}");
	}

	@ExceptionHandler({ Exception.class })
	public ResponseEntity<String> handleException(final Exception e) {
		this.lu.writeException(e);
		this.fbu.checkFileBlocks();
		Printer.instance
				.print("\u5904\u7406\u8bf7\u6c42\u65f6\u53d1\u751f\u9519\u8bef\uff1a\n\r------\u4fe1\u606f------\n\r"
						+ e.getMessage() + "\n\r------\u4fe1\u606f------");
		return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
				.header("Content-Type", "application/json;charset=UTF-8")
				.body("{\"ok\":false,\"code\":\"server_error\",\"msg\":\"服务器处理请求时发生错误\"}");
	}
}
