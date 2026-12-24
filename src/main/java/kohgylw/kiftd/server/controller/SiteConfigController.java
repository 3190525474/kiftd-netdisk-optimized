package kohgylw.kiftd.server.controller;

import java.util.LinkedHashMap;
import java.util.Map;

import javax.annotation.Resource;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseBody;

import com.google.gson.Gson;

import kohgylw.kiftd.server.util.ConfigureReader;

/**
 * Public site configuration endpoint used by login/signup/home pages.
 */
@Controller
@RequestMapping({ "/homeController" })
public class SiteConfigController {

	@Resource
	private Gson gson;

	@RequestMapping(value = { "/getSiteConfig.ajax" }, produces = { "application/json;charset=UTF-8" })
	@ResponseBody
	public String getSiteConfig() {
		final ConfigureReader cr = ConfigureReader.instance();
		Map<String, Object> r = new LinkedHashMap<>();
		r.put("ok", true);
		r.put("siteTitle", cr.getSiteTitle());
		r.put("siteSubtitle", cr.getSiteSubtitle());
		r.put("siteBackground", cr.getSiteBackground());
		r.put("siteAccent", cr.getSiteAccent());
		r.put("siteAnnouncement", cr.getSiteAnnouncement());
		r.put("siteFooter", cr.getSiteFooter());
		r.put("siteLoginText", cr.getSiteLoginText());
		r.put("siteBackgrounds", cr.getSiteBackgrounds());
		r.put("signupMode", cr.getSignupMode());
		r.put("signupEnabled", cr.isAllowSignUp());
		r.put("signupNeedsInvite", cr.isSignUpNeedsInvite());
		r.put("signupNeedsReview", cr.isSignUpNeedsReview());
		r.put("passwordMinLength", cr.getPasswordMinLength());
		r.put("vcLevel", String.valueOf(cr.getVCLevel()));
		r.put("mustLogin", cr.mustLogin());
		r.put("allowChangePassword", cr.isAllowChangePassword());
		r.put("version", "1.2.3-optimized");
		return gson.toJson(r);
	}
}
