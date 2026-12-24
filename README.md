# kiftd-netdisk

<div align="center">

**更现代的开源私有云盘 —— 基于 kiftd 的深度优化版**
*Self-hosted private cloud drive, reimagined. An optimized fork of kiftd.*

[![License](https://img.shields.io/badge/License-kiftd%20Usage%20License-2563eb.svg)](#开源协议--license)
[![Java](https://img.shields.io/badge/Java-8%2B-0ea5e9?logo=openjdk&logoColor=white)](#快速开始--quick-start)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-2.7.0-6db33f?logo=springboot&logoColor=white)](#技术栈--tech-stack)
[![UI](https://img.shields.io/badge/UI-Responsive%20%2B%20Dark%20Mode-7c3aed)](#界面截图--screenshots)
[![PWA](https://img.shields.io/badge/PWA-Ready-0ea5e9?logo=pwa&logoColor=white)](#功能特性)
[![PRs Welcome](https://img.shields.io/badge/PRs-welcome-22c55e)](#致谢)

[简体中文](#简体中文) · [English](#english) · [界面截图 / Screenshots](#界面截图--screenshots)

</div>

---

## 简体中文

**kiftd-netdisk** 是基于 [kiftd 1.2.2](https://github.com/KOHGYLW/kiftd) 深度重构与美化的开源个人 / 团队私有云盘系统。它保留了 kiftd「单 jar 运行、轻量、零外部依赖」的优点，同时把前端交互、管理后台、账号体系与安全能力全面现代化：全新响应式界面（电脑 / 手机自适应）、独立管理后台路由、回收站、空间配额、分享链接、TOTP 二次验证、SMTP 邮件、断点续传分片上传、SHA-256 内容去重、暗色模式与 PWA 等一步到位。

### 界面截图 / Screenshots

<table>
  <tr>
    <td width="50%"><img src="docs/screenshots/home-desktop.jpg" alt="用户端首页 - 桌面浅色"/></td>
    <td width="50%"><img src="docs/screenshots/home-dark.jpg" alt="用户端首页 - 桌面暗色"/></td>
  </tr>
  <tr>
    <td align="center">用户端 · 桌面端（浅色主题）</td>
    <td align="center">用户端 · 桌面端（暗色主题）</td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/home-mobile.jpg" alt="用户端首页 - 手机端" width="360"/></td>
    <td><img src="docs/screenshots/login-desktop.jpg" alt="登录页" /></td>
  </tr>
  <tr>
    <td align="center">用户端 · 手机端自适应</td>
    <td align="center">登录页 · 可自定义站点外观与登录欢迎语</td>
  </tr>
</table>

<table>
  <tr>
    <td width="50%"><img src="docs/screenshots/admin-overview.jpg" alt="管理后台 - 概览"/></td>
    <td width="50%"><img src="docs/screenshots/admin-security.jpg" alt="管理后台 - 安全中心"/></td>
  </tr>
  <tr>
    <td align="center">管理后台 · 数据概览与快捷入口</td>
    <td align="center">管理后台 · 安全中心（2FA / 在线会话 / 去重 / 登录历史）</td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/admin-server.jpg" alt="管理后台 - 服务器设置"/></td>
    <td><img src="docs/screenshots/admin-accounts.jpg" alt="管理后台 - 账户管理"/></td>
  </tr>
  <tr>
    <td align="center">管理后台 · 服务器状态与设置（原桌面启动器功能全部 Web 化）</td>
    <td align="center">管理后台 · 账户管理与权限控制</td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/admin-appearance.jpg" alt="管理后台 - 站点外观"/></td>
    <td><img src="docs/screenshots/share-desktop.jpg" alt="公开分享页"/></td>
  </tr>
  <tr>
    <td align="center">管理后台 · 站点外观自定义（标题 / 主题色 / 背景 / 公告）</td>
    <td align="center">公开分享页（无需登录，可按需设置提取码与有效期）</td>
  </tr>
</table>

> 更多截图见 [`docs/screenshots/`](docs/screenshots)（含管理后台移动端等）。

### 功能特性

#### 现代响应式前端（电脑 + 手机）
- 全新卡片网格 / 列表双视图，面包屑导航、返回上级、当前目录实时搜索、全局搜索（`alt` 开头）
- 多选模式与批量操作：批量删除、批量打包下载（ZIP）
- 在线预览：视频（拖动进度条 / Range 断点播放）、图片（缩略图懒加载与查看器）、音频播放器、PDF / Word / PPT / TXT 在线预览
- **视频转码加速与兜底**：H.264 视频直接播放；HEVC/H.265 等需转码的视频优先使用 GPU NVENC 硬件编码（无显卡时回退 libx264 veryfast），H.264 源（MKV/MOV 等）仅重封装（秒级）；设备本身支持该编码时直接本机播放，服务器转码并发已满自动切到本机解码、不支持则排队等待；关闭播放页或 30 秒无轮询自动中止转码并清理临时文件
- 拖拽上传与上传队列；大于 8MB 的文件自动切换为 **4MB 分片断点续传**（中断后重新拖入同一文件自动续传）
- 顶部工具面板：收藏夹、最近访问、回收站、我的分享、通知中心、扫码访问（二维码）、存储用量
- 暗色模式、PWA（可安装到桌面 / 手机主屏幕）、响应式适配手机与平板

#### 文件与存储
- **网页回收站**：删除文件 / 文件夹进入回收站，可恢复或彻底删除；保留天数可配置（`recycle.days`，0 为关闭）
- **空间配额**：全局默认配额与单账户配额、已用空间实时统计，超限拦截并写入站内通知 / SMTP 告警
- **分享链接**：文件或文件夹分享；支持提取码、有效期、最大下载次数；公开分享页 `/share.html`
- **收藏 / 最近访问 / 标签**：按账户独立保存
- **SHA-256 内容去重**：相同内容的文件只保存一份物理块，多节点共享复用；删除时按引用计数安全回收；后台支持重建去重索引
- 站内通知中心：待审核通过、密码重置、空间不足、管理员广播等

#### 账号体系与安全
- **PBKDF2-HMAC-SHA256** 加盐密码散列，兼容旧版明文密码并自动迁移
- RSA 2048 登录载荷加密；登录失败锁定（5 次失败锁定 5 分钟）；登录后重建会话 ID（防会话固定）
- 注册模式：关闭 / 开放注册 / 审核制 / 邀请码；同 IP 限流、邮箱校验
- 权限模型：创建文件夹、上传、删除、重命名、下载、移动 + 文件夹级别约束 + 账户分组
- **管理员 TOTP 二次验证**；在线会话列表、强制下线 / 踢出全部会话；登录历史与审计日志
- **SMTP 邮件**：找回密码验证码、审核通过通知、配额告警、登录异常提醒（支持 none / STARTTLS / SSL）
- 密码策略与有效期、首次登录强制改密、管理员自保护（禁止删除 / 停用 / 降级自己）
- HTTPS：上传 PKCS12 / JKS 证书（校验结构与私钥）或一键生成自签证书
- 配置备份导出 / 导入（`server.properties` 与 `account.properties`）
- 文件名与路径安全：统一名称规则（拒绝路径分隔符、控制字符、超长、纯空白、前导点），分片会话绑定账号与大小，压缩包条目净化防 ZIP Slip

#### 独立管理后台（`/admin/`）
- 与用户页面完全分离的路由（`/admin/*` 静态页 + `/adminApi/*` 接口），未登录跳转登录页，普通用户强制回到首页
- 功能面板：概览、服务器状态与控制（启停 / 重启）、服务器设置（端口、缓冲、日志等级、存储路径、扩展存储区、HTTPS、MySQL 等）、站点外观、账户管理、注册与安全策略、安全中心、审计日志
- 原桌面启动器中的设置全部迁入 Web 后台，服务启动后由后端统一接管
- 日志以 UTF-8 写入与读取，修复后台日志乱码问题

### 技术栈 / Tech Stack

| 层次 | 技术 |
| --- | --- |
| 后端 | Java 8+（已在 JDK 25 实测）、Spring Boot 2.7.0、MyBatis 3.4、Gson |
| 数据库 | H2 2.1（内嵌默认）/ MySQL 8（可配置切换） |
| 前端 | 原生 JavaScript + jQuery + Bootstrap 3，全新项目样式（cloud.css / site.css / extras.css）、Viewer.js、Video.js、APlayer、qrcode-generator |
| 打包运行 | Maven，单 jar + `libs/` 依赖目录 + 外部 `webContext/` 资源 |

### 与上游 kiftd 1.2.2 的主要差异
- 全新电脑 / 手机响应式界面、暗色模式、PWA、二维码扫码访问、站点外观自定义
- 独立管理后台（`/admin/`）与统一鉴权过滤器，服务器设置 Web 化
- 注册体系（审核 / 邀请码 / 限流）、登录锁定、会话管理、TOTP、SMTP、找回密码、强制改密
- 回收站、空间配额、分享链接、收藏 / 最近 / 标签、通知中心、内容去重
- 分片断点续传、拖拽并发上传队列、上传 / 下载限额与限速
- HTTPS 证书上传与自签生成、配置备份导入导出、审计日志导出
- 大量边界与安全加固：畸形参数、越权、路径穿越、文件名注入、并发去重、会话固定等

### 快速开始 / Quick Start

**环境要求**：JDK 8 及以上（推荐 11 / 17 / 21 / 25），Maven 3.6+（仅构建时需要）；无需单独安装数据库（默认使用内嵌 H2）。

```bash
# 1. 获取源码
git clone https://github.com/3190525474/kiftd-netdisk-optimized.git
cd kiftd-netdisk-optimized

# 2. 构建（首次构建会下载 Maven 依赖，并自动复制依赖 jar 到 libs/）
mvn -B package -DskipTests

# 3. 运行（在源码根目录执行）
java -jar target/kiftd-1.2.3-SNAPSHOT.jar -start
```

启动后访问：
- 用户端：`http://127.0.0.1:8080/`（手机使用电脑的局域网 IP，如 `http://192.168.1.29:8080/`）
- 管理后台：`http://127.0.0.1:8080/admin/`
- 公开分享页：`http://127.0.0.1:8080/share.html?t=<分享token>`

默认管理员账号：`admin` / `000000`（**首次登录后请立即修改密码**）。首次启动会在当前目录自动生成 `conf/`、`filesystem/`、`logs/` 等目录与默认配置；端口、存储路径等可在管理后台「服务器」中修改。

> 说明：运行目录需包含 `libs/`、`webContext/`、`fonts/`、`mybatisResource/`（`mvn package` 已在源码根目录生成 `libs/`，发布包形式即源码根目录直接运行 `java -jar target/kiftd-1.2.3-SNAPSHOT.jar -start`）。

### 管理后台与关键路由

| 路径 | 说明 |
| --- | --- |
| `/home.html`、`/` | 用户端首页 |
| `/admin/` | 管理后台（仅超级管理员可访问） |
| `/adminApi/*.ajax` | 管理后台接口（仅 POST，未授权返回 403 JSON） |
| `/share.html?t=token` | 公开分享页 |
| `/homeController/extras/*.ajax` | 收藏、最近、回收站、分享、通知、分片上传等扩展接口 |
| `/prv/login.html`、`/prv/signup.html` | 登录页、注册页 |

主要配置项（`conf/server.properties`）：`port`、`mustLogin`、`VC.level`、`buff.size`、`log`、`FS.path`、`FS.extend.*`、`site.title` / `site.subtitle` / `site.accent` / `site.background` / `site.backgrounds` / `site.announcement` / `site.footer` / `site.loginText`、`signup.mode`、`signup.invite`、`password.minLength`、`password.requireComplex`、`password.expireDays`、`recycle.days`、`https.enable` / `https.port` / `https.keypass`、`smtp.*`、`mysql.*` 等。

### 开源协议 / License

本项目基于 kiftd（Copyright © 2018-2024 青阳龙野 `<kohgylw@163.com>`）修改，遵循其 **《kiftd 使用许可》**（非 GPL / MIT / Apache）：允许免费获取、使用、复制、分发与修改，商用与非商用均可，修改后的作品版权归修改者所有，无 copyleft 要求。完整条款见 [`LICENSE`](LICENSE)。

- 本项目新增 / 修改部分的版权归本项目贡献者所有，同样按《kiftd 使用许可》分发；
- 项目内第三方组件（Spring Boot、Bootstrap、jQuery、Viewer.js、Video.js、APlayer、qrcode-generator 等）遵循各自许可，版权归各自作者所有。

### 致谢
- 上游项目：[kiftd](https://github.com/KOHGYLW/kiftd) —— 青阳龙野（kohgylw）
- 所有为本项目提出建议、参与测试与反馈的用户

**如果这个项目对你有帮助，欢迎点一个 Star，或提交 Issue / PR 一起让它更好用。**

---

## English

**kiftd-netdisk** is an open-source, self-hosted private cloud drive for individuals, teams and small organizations — a deeply optimized fork of [kiftd 1.2.2](https://github.com/KOHGYLW/kiftd). It keeps the original "single-jar, lightweight, zero external services" philosophy while modernizing the entire experience: a brand-new responsive desktop/mobile UI, a separate admin console, recycle bin, storage quotas, share links, TOTP 2FA, SMTP mail, resumable chunked uploads, SHA-256 deduplication, dark mode and PWA support.

### Screenshots
See the [Screenshots](#界面截图--screenshots) section above, or browse [`docs/screenshots/`](docs/screenshots) for desktop, mobile, dark mode, login, share page and admin console captures.

### Highlights
- **Responsive modern UI (desktop + mobile)**: card grid / list views, breadcrumbs, instant folder search, multi-select, batch download (ZIP), drag-and-drop upload queue, lazy-loaded image/video thumbnails
- **Media & document preview**: streaming video with Range seeking, image viewer, audio player, PDF / Word / PPT / TXT preview
- **Smart video transcoding**: H.264 plays directly; videos needing conversion (HEVC/H.265 etc.) use GPU NVENC hardware encoding when available (libx264 veryfast fallback), H.264 sources are remuxed in seconds; clients try native decoding first and fall back to it when the server queue is busy (otherwise wait in queue); leaving the player aborts running transcodes automatically
- **Resumable uploads**: files larger than 8 MB are uploaded in 4 MB chunks with resume support after interruption
- **Dark mode & PWA**: installable on desktop and mobile home screens; built-in QR code for mobile access
- **Recycle bin & quotas**: soft delete with restore / purge (configurable retention), global and per-account storage quotas with in-app notifications and SMTP alerts
- **Share links**: share files or folders with optional password, expiry and download limits via `/share.html`
- **Favorites, recent files, tags & notification center**, per account
- **SHA-256 content deduplication**: identical content is stored as a single physical block and shared across nodes, with reference-counted safe cleanup and an index rebuild tool
- **Accounts & security**: PBKDF2-HMAC-SHA256 password hashing (legacy plaintext auto-migrates), RSA-encrypted login payload, login lockout, session ID rotation on login, registration modes (closed / open / review / invite), IP rate limiting
- **Admin security center**: TOTP 2FA, online session management and remote logout, login history, audit logs, SMTP mail (password reset / approval / quota alerts), password policy and forced rotation, HTTPS certificate upload or one-click self-signed generation, config backup export/import
- **Separate admin console (`/admin/`)**: fully isolated routes and APIs; server settings, appearance, accounts, registration policy, security center and audit logs — all former desktop-launcher functions are now web-based
- **Hardening**: unified file-name policy, chunk-session ownership and size validation, safe ZIP entry names, malformed-request handling (400/500 JSON), atomic config saves and more

### Tech Stack
- **Backend**: Java 8+ (tested on JDK 25), Spring Boot 2.7.0, MyBatis 3.4, Gson
- **Database**: embedded H2 2.1 by default, MySQL 8 optional
- **Frontend**: vanilla JavaScript + jQuery + Bootstrap 3 with a new custom design system, Viewer.js, Video.js, APlayer, qrcode-generator

### Quick Start
```bash
git clone https://github.com/3190525474/kiftd-netdisk-optimized.git
cd kiftd-netdisk-optimized
mvn -B package -DskipTests
java -jar target/kiftd-1.2.3-SNAPSHOT.jar -start
```
- User portal: `http://127.0.0.1:8080/` (from phones: use your LAN IP, e.g. `http://192.168.1.29:8080/`)
- Admin console: `http://127.0.0.1:8080/admin/`
- Public share page: `http://127.0.0.1:8080/share.html?t=<token>`

Default admin credentials: `admin` / `000000` — **change the password immediately after first login**. Configuration, `libs/`, `webContext/` and data directories are generated/kept alongside the jar; run from the project root.

### License
This project is a modified version of kiftd (Copyright © 2018-2024 青阳龙野 `<kohgylw@163.com>`) and is distributed under the original **kiftd Usage License** (not GPL/MIT/Apache): free to obtain, use, copy, distribute and modify, for commercial or non-commercial purposes; modified works are copyrighted by their modifiers, with no copyleft obligation. See [`LICENSE`](LICENSE) for the full text. Third-party components remain under their respective licenses.

### Acknowledgements
Thanks to [kohgylw](https://github.com/KOHGYLW) for creating kiftd, and to everyone who contributes issues, ideas and pull requests.
