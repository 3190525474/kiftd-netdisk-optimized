/**
 * Kplayer播放器内置功能（kiftd-netdisk 优化版）
 * 1. 需要转码的视频：若当前设备本身支持该编码（如 HEVC/VP9），直接本机解码播放，无需等待服务器转码；
 * 2. 服务器转码排队已满（BUSY）或转码失败（ERROR）时，自动兜底切到本机解码；
 * 3. 离开/关闭播放页时通知服务端中止未完成的转码，避免后台白占 CPU。
 */
var tReq;
var tTimer;
var pingInt;
var transcodePolling = false;
var localTried = false;

// 用户离开/关闭播放页时通知服务端中止未完成的转码，避免后台继续占 CPU
function cancelTranscodeIfNeeded() {
	if (!transcodePolling) return;
	transcodePolling = false;
	try {
		var fid = (typeof f !== 'undefined' && f && f.fileId) ? f.fileId : getFileId();
		var url = 'resourceController/cancelVideoTranscode.ajax';
		var body = 'fileId=' + encodeURIComponent(fid);
		if (navigator.sendBeacon) {
			navigator.sendBeacon(url, new Blob([body], { type: 'application/x-www-form-urlencoded' }));
		} else {
			var xhr = new XMLHttpRequest();
			xhr.open('POST', url, false);
			xhr.setRequestHeader('Content-Type', 'application/x-www-form-urlencoded');
			xhr.send(body);
		}
	} catch (e) {}
}
window.addEventListener('pagehide', cancelTranscodeIfNeeded);
window.addEventListener('beforeunload', cancelTranscodeIfNeeded);

$(function() {
	window.onresize = function() {
		showCloseBtn();
	}
	pingInt = setInterval("ping()", 60000);
	var fileId = getFileId();
	$
		.ajax({
			url: 'homeController/playVideo.ajax',
			type: 'POST',
			dataType: 'text',
			data: {
				fileId: fileId
			},
			success: function(result) {
				if (result != "ERROR") {
					f = eval("(" + result + ")");
					$("#vname").text(f.fileName);
					$("#vcreator").text(f.fileCreator);
					$("#vcdate").text(f.fileCreationDate);
					var fileSizeToInt = parseInt(f.fileSize);// 换算文件体积
					if (fileSizeToInt < 1024) {
						// 文件体积小于1KB时
						$("#vsize").text(fileSizeToInt + " B");
					} else if (fileSizeToInt < 1048576) {
						// 文件体积介于1KB至1MB时
						$("#vsize").text((fileSizeToInt / 1024).toFixed(1) + " KB");
					} else if (fileSizeToInt < 1073741824) {
						// 文件体积介于1MB至1GB时
						$("#vsize").text((fileSizeToInt / 1048576).toFixed(1) + " MB");
					} else if (fileSizeToInt < 1099511627776) {
						// 文件体积介于1GB至1TB时
						$("#vsize").text((fileSizeToInt / 1073741824).toFixed(1) + " GB");
					} else if (fileSizeToInt < 9007199254740991) {
						// 文件体积介于1TB至8192TB时
						$("#vsize").text((fileSizeToInt / 1099511627776).toFixed(1) + " TB");
					} else {
						// 文件体积已经大得无法描述时
						$("#vsize").text(">= 8192 TB");
					}
					if (f.needEncode == "N") {
						playVideo();
					} else if (canLocalDecode(f.videoCodec)) {
						// 当前设备可直接解码该编码：先尝试本机播放源文件（通常立即可播）
						tryLocalDecode(function() {
							startServerTranscode(false);
						});
					} else {
						startServerTranscode(false);
					}
				} else {
					alert("错误：无法定位要预览的文件或该操作未被授权。");
					reMainPage();
				}
			},
			error: function() {
				alert("错误：请求失败，请刷新重试。");
				reMainPage();
			}
		});
});

// 判断当前浏览器/设备是否声明支持该视频编码
function canLocalDecode(codec) {
	try {
		var v = document.createElement('video');
		var c = (codec || '').toLowerCase();
		if (!c) return false;
		if (c.indexOf('hevc') >= 0 || c.indexOf('h265') >= 0 || c.indexOf('h.265') >= 0) {
			return !!(v.canPlayType('video/mp4; codecs="hvc1.1.6.L120.90"')
				|| v.canPlayType('video/mp4; codecs="hev1.1.6.L120.90"')
				|| v.canPlayType('video/mp4; codecs="hvc1"')
				|| v.canPlayType('video/mp4; codecs="hev1"'));
		}
		if (c.indexOf('av1') >= 0) {
			return !!v.canPlayType('video/mp4; codecs="av01.0.05M.08"');
		}
		if (c.indexOf('vp9') >= 0) {
			return !!v.canPlayType('video/webm; codecs="vp9"') || !!v.canPlayType('video/mp4; codecs="vp09.00.10.08"');
		}
		if (c.indexOf('vp8') >= 0) {
			return !!v.canPlayType('video/webm; codecs="vp8"');
		}
		return false;
	} catch (e) {
		return false;
	}
}

function guessMime(name) {
	var n = (name || '').toLowerCase();
	if (n.slice(-5) === '.webm') return 'video/webm';
	if (n.slice(-4) === '.mov') return 'video/quicktime';
	if (n.slice(-4) === '.mkv') return 'video/x-matroska';
	if (n.slice(-4) === '.avi') return 'video/x-msvideo';
	if (n.slice(-4) === '.wmv') return 'video/x-ms-wmv';
	if (n.slice(-4) === '.flv') return 'video/x-flv';
	return 'video/mp4';
}

// 将原始视频流直接交给本机解码播放；失败（编码/容器不支持、无响应）时回调 onFail
function tryLocalDecode(onFail) {
	if (localTried) {
		if (onFail) onFail();
		return;
	}
	localTried = true;
	try {
		var box = document.getElementById('playerbox');
		if (!box || !window.videojs || typeof f === 'undefined' || !f || !f.fileId) {
			if (onFail) onFail();
			return;
		}
		$("#playerMassage").html("");
		// 先静音试播探测：本机解不了时不会传出声音
		box.innerHTML = '<video id="kiftplayer" class="video-js" controls preload="auto" muted playsinline webkit-playsinline></video>';
		var p = window.videojs('kiftplayer', {
			preload: 'auto',
			playsinline: true,
			autoplay: false,
			muted: true,
			inactivityTimeout: 2000
		});
		var settled = false;
		var guard = null;
		var poll = null;
		var started = Date.now();
		function cleanup() {
			if (guard) { clearTimeout(guard); guard = null; }
			if (poll) { clearInterval(poll); poll = null; }
		}
		function fail() {
			if (settled) return;
			settled = true;
			cleanup();
			try { if (p && p.dispose) p.dispose(); } catch (e) {}
			if (onFail) onFail();
		}
		function succeed() {
			if (settled) return;
			settled = true;
			cleanup();
			window.__kfPlayer = p;
			try { p.muted(false); } catch (e) {}
			try {
				var pr = p.play();
				if (pr && pr.catch) pr.catch(function() {});
			} catch (e) {}
			try { if (window.kfLayoutPlayer) window.kfLayoutPlayer(); } catch (e) {}
		}
		p.on('error', fail);
		window.__kfPlayer = p;
		// 走独立探测通道（getProbe 始终返回源文件且禁止缓存），避免源文件响应被浏览器媒体缓存污染后续转码播放
		p.src({ src: 'resourceController/getProbe/' + encodeURIComponent(f.fileId), type: guessMime(f.fileName) });
		p.ready(function() {
			try {
				var pr = p.play();
				if (pr && pr.catch) pr.catch(function() {});
			} catch (e) {}
			try { if (window.kfLayoutPlayer) window.kfLayoutPlayer(); } catch (e) {}
		});
		// 轮询真实 <video> 元素状态：只有真正解出画面（videoWidth>0）才算本机支持该编码
		poll = setInterval(function() {
			if (settled) { clearInterval(poll); return; }
			try {
				var el = box.querySelector('video');
				if (!el) return;
				if (el.error) { fail(); return; }
				if (el.videoWidth > 0 && el.readyState >= 2) { succeed(); return; }
				if (Date.now() - started > 6000) { fail(); }
			} catch (e) {}
		}, 300);
		guard = setTimeout(function() {
			guard = null;
			if (!settled) fail();
		}, 9000);
	} catch (e) {
		if (onFail) onFail();
	}
}

function showTranscodeMessage(queued) {
	var m = document.getElementById('playerMassage');
	if (!m) {
		// 本机试播失败后 playerbox 被重建，需要重新补回提示容器
		var box = document.getElementById('playerbox');
		if (!box) return;
		m = document.createElement('div');
		m.id = 'playerMassage';
		m.className = 'kp-msg';
		box.appendChild(m);
	}
	if (queued) {
		$(m).html("<h2>服务器转码繁忙，正在排队等待…</h2><p class='text-muted'>队列空闲后将自动开始转码，请稍候。</p>");
	} else {
		$(m).html("<h2>播放器正在努力解码中...</h2><h3>已完成：<span id='transcodeProgress'>0</span>%</h3><p class='text-muted'>提示：该视频需解码后播放，请耐心等待！</p>");
	}
}

function startServerTranscode(queued) {
	showTranscodeMessage(queued);
	doTranscode();
}

// 获取URL上的视频id参数，它必须是第一个参数。
function getFileId() {
	var url = location.search;
	if (url.indexOf("?") != -1) {
		var str = url.substr(1);
		strs = str.split("=");
		return strs[1];
	}
	return "";
}

// 显示视频信息并播放视频（该函数会被 quickview/player.js 覆盖为增强版播放器）
function playVideo() {
	$("#playerbox")
		.html(
			"<video id='kiftplayer' class='video-js col-md-12' controls preload='auto' height='500'>"
			+ "<source src='resourceController/getResource/"
			+ f.fileId + "' type='video/mp4'></video>");
	var player = videojs('kiftplayer', {
		preload: 'auto'
	});
	player.ready(function() {
		this.play();
	});
}

// 关闭当前窗口并释放播放器
function reMainPage() {
	cancelTranscodeIfNeeded();
	if (tReq != null) {
		tReq.abort();
	}
	if (tTimer != null) {
		window.clearTimeout(tTimer);
	}
	window.opener = null;
	window.open('', '_self');
	window.close();
}

// 进行转码请求并监听进度状态（轮询）
function doTranscode() {
	transcodePolling = true;
	tReq = $.ajax({
		url: 'resourceController/getVideoTranscodeStatus.ajax',
		type: 'POST',
		dataType: 'text',
		data: {
			fileId: f.fileId
		},
		success: function(result) {
			if (result == "FIN") {
				transcodePolling = false;
				playVideo();
			} else if (result == "BUSY") {
				// 服务器转码已满：兜底切到本机解码；本机也解不了则排队等待
				transcodePolling = false;
				tryLocalDecode(function() {
					transcodePolling = true;
					showTranscodeMessage(true);
					tTimer = setTimeout('doTranscode()', 2500);
				});
			} else if (result == "ERROR") {
				transcodePolling = false;
				// 服务器转码失败：兜底尝试本机解码
				tryLocalDecode(function() {
					alert("错误：该视频暂时无法在线播放，请下载后在本地播放。");
					reMainPage();
				});
			} else {
				$("#transcodeProgress").text(result);
				tTimer = setTimeout('doTranscode()', 500);// 每0.5秒询问一次进度
			}
		},
		error: function() {
			transcodePolling = false;
			alert("错误：请求失败，请刷新重试。");
			reMainPage();
		}
	});
}

function showCloseBtn() {
	var win = $(window).width();
	if (win < 450) {
		$("#closeBtn").addClass("hidden");
	} else {
		$("#closeBtn").removeClass("hidden");
	}
}

// 防止播放视频时会话超时的应答器，每分钟应答一次
function ping() {
	$.ajax({
		url: "homeController/ping.ajax",
		type: "POST",
		dataType: "text",
		data: {},
		success: function(result) {
			if (result != 'pong') {
				window.clearInterval(pingInt);
			}
		},
		error: function() {
			window.clearInterval(pingInt);
		}
	});
}
