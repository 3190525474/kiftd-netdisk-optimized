package kohgylw.kiftd.server.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;

/**
 * Entry routes for the separate admin console page namespace (/admin/).
 */
@Controller
public class AdminPageController {

	@RequestMapping(value = { "/admin" }, method = RequestMethod.GET)
	public String adminRoot() {
		return "redirect:/admin/";
	}

	@RequestMapping(value = { "/admin/" }, method = RequestMethod.GET)
	public String adminIndex() {
		return "forward:/admin/index.html";
	}
}
