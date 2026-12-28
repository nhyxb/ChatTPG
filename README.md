# ChatTPG

[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)
[![Android](https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-3ddc84.svg)](https://developer.android.com/)
[![Node.js](https://img.shields.io/badge/node.js-%E2%89%A522.13-339933.svg)](https://nodejs.org/)

ChatTPG 是用 Kotlin 和 Jetpack Compose 编写的原生 Android 聊天应用，沿用 ChatGPT 客户端的对话布局，采用 One UI 风格的控件与动效。手机通过编译时指定的服务端同步数据并接收流式回复。服务端同时自带**网页端**：在浏览器打开服务端域名并输入客户端令牌，即可与手机共享同一份会话；更换上游模型服务时，在管理 WebUI（`/admin`）中修改配置即可，无须重新编译应用。

| 首页 | 更多 | 常规设置 |
| --- | --- | --- |
| ![深色首页与输入栏](docs/screenshots/home.png) | ![更多页的快捷操作和搜索栏](docs/screenshots/more.png) | ![深色主题下的外观与交互设置](docs/screenshots/general.png) |

## 功能

### Android 客户端

- **One UI 风格**的界面采用圆角分组、滑动选中指示器和按压回弹。「更多」的卡片和「+」菜单项依次入场，侧栏可跟随手指拖动。首页、更多页与设置页背景统一使用全屏「黑洞 × 白洞」奇点背景（宇宙星云 / 暖瓷白洞光场与轨道粒子），首页保持纯净问候文案不放开关；开关本体位于「更多」页底部的占两格「黑洞 × 白洞」卡片中（原「语音对话」卡片已移除），由与网页端实例同款的片元着色器渲染（API 33+ 使用 Compose 原生 `RuntimeShader` + `ShaderBrush`，低版本用 Canvas 渐变降级），吸积盘与白洞持续流动，支持点击切换、按住拖动与松手弹簧回弹，切换时在黑洞深色与白洞浅色主题之间过渡并触发全屏涡旋。在「更多」页横滑不会打开侧边栏（首页右滑开侧栏不变），语音入口仍保留在首页右上角与输入栏麦克风。
- **对话**：流式回复、思考态动效、停止生成、重新生成、点赞点踩、系统 TTS 朗读，长按消息可复制、朗读或重新生成。
- **Markdown**：自研解析与渲染，支持标题、强调、列表与任务列表、引用、表格横向滚动、代码块语法高亮与一键复制。旧版渲染示例包括[图文排版](docs/screenshots/markdown_top.png)和[代码高亮与表格](docs/screenshots/markdown.png)。
- **附件**：点击「+」可拍照、多选照片或选择文件。「插件」中保留了示例图片、示例文档和快捷话题。消息内多图横滑，全屏查看器支持缩放、翻页、分享与保存；Markdown 文件可切换渲染预览与原文。
- **生成图片**：接入 AstrBot 生图插件后，直接说「帮我画一张…」或上传图片后说「把这张图改成水彩画」，生成的图片显示在回复中，等待期间有生成中提示，可查看原图、保存到相册或分享。
- **会话管理**：侧栏新建、搜索、重命名、置顶、分享和删除，从左缘滑出。
- **设置**：默认回车直接发送、Shift+回车换行（可在「常规 → 回车键发送消息」关闭后改回回车换行）、深色 / 浅色 / 跟随系统、字号、触感反馈、朗读音色与语速、个人资料等，支持关键词搜索。
- **离线可用**：本机保留完整副本，断网时的修改在恢复连接后自动合并。

### 网页端（浏览器，免安装）

- 直接访问服务端域名（如 `https://chat.example.org`），输入**客户端令牌**即可使用；也可以把令牌放进链接 `https://chat.example.org/?token=<客户端令牌>` 一键登录（打开后令牌只保存在该浏览器的 localStorage 中，并从地址栏移除）。
- **黑洞×白洞奇点主题**：全屏 Canvas 背景在宇宙星云（深色「黑洞 · 视界态」）与暖瓷白洞光场（浅色「白洞 · 辐射态」）之间平滑过渡，叠加曲线涡旋粒子与主题切换时的冲击波、日食闪白；首页问候区与顶栏各有一个 WebGL 奇点开关（点击或拖拽黑洞吞噬白洞，拖至一半松手会引力回弹），与「设置 → 主题」实时联动（仅本设备生效，不随同步改动其他设备）。磨砂玻璃材质的侧栏、顶栏圆钮、消息卡片与输入胶囊透出背景；网站图标（favicon / PWA / 苹果触摸图标）使用与安卓 App 一致的启动图标。设置中可调「背景粒子密度」（柔和 / 标准 / 沉浸）与「引力交互音效」（Web Audio），这两项仅保存在当前浏览器。**桌面宽屏（≥900px）**下为可显示/隐藏的左侧常驻会话侧栏（右上角面板按钮、主区左上角展开按钮或 `Ctrl + B` 切换，选择会被浏览器记住；侧栏内提供「新聊天 / 图像 / 资料空间 / 更多」、最近会话列表与搜索、设置），顶栏、背景与消息流铺满右侧主区，消息流与输入框居中限宽，没有底部导航栏；**窄屏**自动切回与手机端一致的侧栏抽屉 + 底部主页/更多标签栏。
- 功能对齐手机端：NDJSON 流式回复与「正在思考 / 正在生成图片」动效、Markdown 与代码高亮、表格横滑、复制、重新生成、编辑重发、点赞点踩、朗读、语音输入（浏览器支持时）、停止与断线补收、图片拖放/粘贴上传、全屏图片查看器、文件预览与下载、资料空间与图像浏览、会话搜索/重命名/置顶/分享/删除、导出 Markdown。
- 与手机实时共用同一份服务端会话：浏览器里的改动（包括字号、回车发送——默认回车直接发送、Shift+回车换行，个性化人设与记忆开关）会在下次同步时出现在手机上，反之亦然；三方合并保证独立追加不丢失、删除优先。**深色 / 浅色 / 跟随系统只保存在各自设备本地**，手机和网页端（以及多个浏览器）各自记住自己的主题，互不覆盖。

### 服务端

- **多设备同步**：会话、附件、置顶、反馈、个人偏好、语音设置、模型选择和按设备统计的用量，在连接同一服务端的设备间共享。
- 支持六种上游，包括模拟回复、WebSocket、Webhook（同步响应或 SSE）、HTTP 长轮询、AstrBot OpenAPI 和 OneBot v11 反向 WebSocket。
- **管理 WebUI（`/admin`）**：使用管理令牌切换上游、保存密钥、发送测试消息、查看会话记录。
- **轻量依赖**：Node.js 内置 SQLite 存储，附件按 SHA-256 去重，OneBot 使用 `ws`，文档解析使用 `unpdf`、`yauzl` 和 `@xmldom/xmldom`。
- **令牌鉴权**：客户端令牌与管理令牌分离；仅本机回环访问时可不设令牌。

## 工作原理

```mermaid
flowchart LR
    Phone[Android 客户端] -- "HTTPS：同步、上传附件、流式聊天" --> Server[ChatTPG 服务端<br>Node.js + SQLite]
    Web[网页端 / 浏览器] -- "HTTPS：客户端令牌" --> Server
    Server -- "按配置的协议转发" --> Upstream[上游模型服务]
    Admin[管理 WebUI /admin] -- "管理令牌" --> Server
```

客户端只认识一个服务端地址。所有上游协议、地址和密钥都保存在服务端，手机上只有客户端令牌。

| 目录 | 内容 |
| --- | --- |
| `app/` | Android 客户端，Kotlin + Jetpack Compose |
| `app/src/main/java/com/chatgpt/chattpg/data/` | 数据模型、本地存储、服务端同步与三方合并 |
| `app/src/main/java/com/chatgpt/chattpg/transport/` | 服务端传输与本地模拟传输 |
| `app/src/main/java/com/chatgpt/chattpg/ui/` | `chat`（会话）、`drawer`（侧栏）、`more`（更多）、`settings`（设置）、`components`（控件、Markdown、附件）、`singularity`（奇点背景与动画模型）、`navigation`（导航）、`theme`（配色与动效） |
| `server/` | Node.js 服务端，包含 `main.mjs`（接口）、`store.mjs`（SQLite）、`upstream.mjs`（上游适配）、`onebot.mjs`（OneBot 私聊）、`client/`（网页端，托管于 `/`）、`web/`（管理 WebUI，托管于 `/admin`）和 `astrbot-bridge/`（AstrBot 生图桥接插件） |
| `server/PROTOCOLS.md` | 六种上游的请求与响应约定 |
| `docs/screenshots/` | README 截图 |

| | 技术 |
| --- | --- |
| 客户端 | Kotlin 2.0.21、Jetpack Compose BOM 2024.12.01（Material 3）、Coroutines 1.9.0、kotlinx.serialization 1.7.3、OkHttp 4.12.0、Coil 2.7.0 |
| 构建 | AGP 8.9.1、Gradle 8.11.1、JDK 21；minSdk 26，compileSdk / targetSdk 35 |
| 服务端 | Node.js 22.13 或更新版本（内置 `node:sqlite`）、`ws` 8 |

## 快速开始

### 方式一：USB 连接电脑试用

不需要域名和令牌。服务端跑在电脑上，通过 ADB 反向端口映射让手机访问。

```bash
# 1. 启动服务端。默认只监听 127.0.0.1:8787，无需令牌
npm --prefix server ci --ignore-scripts
npm --prefix server start

# 2. 把手机的 127.0.0.1:8787 转发到电脑
adb reverse tcp:8787 tcp:8787

# 3. 构建并安装默认 APK。服务端地址为 http://127.0.0.1:8787，不含令牌
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

在电脑浏览器打开 [ChatTPG 网页端](http://127.0.0.1:8787/) 即可直接聊天（本机回环无需令牌）；上游接入与会话记录在 [管理 WebUI](http://127.0.0.1:8787/admin)。先用默认的模拟回复检查链路。Windows 下请使用 `npm.cmd` 和 `gradlew.bat`。断开 USB 后反向映射失效，重新连接需再执行一次 `adb reverse`。

### 方式二：部署到自己的服务器

**1. 在服务器上设置环境变量。** 请在部署环境设置，勿把真实凭据写入仓库。

| 变量 | 含义 |
| --- | --- |
| `HOST`、`PORT` | 默认 `127.0.0.1`、`8787`。非回环地址强制要求两种不同的令牌。 |
| `CHATTPG_DATA` | 默认 `server/data`。SQLite 数据库、会话、附件和上游密钥都在这里，请限制文件权限。 |
| `CHATTPG_CLIENT_TOKEN` | 客户端令牌，服务端与构建环境必须一致。可读取、修改和删除整个共享空间的数据，并发起聊天请求。 |
| `CHATTPG_ADMIN_TOKEN` | 管理令牌，仅服务端和管理员使用。在管理 WebUI（`/admin`）的「管理令牌」输入，页面刷新后需重输。 |

```bash
export HOST=127.0.0.1 PORT=8787
export CHATTPG_DATA=/var/lib/chattpg
export CHATTPG_CLIENT_TOKEN='<随机生成>' CHATTPG_ADMIN_TOKEN='<另一随机值>'
npm --prefix server ci --ignore-scripts
npm --prefix server start
```

对外服务请按下文[部署到公网](#部署到公网)放在 HTTPS 域名下。

**2. 构建指向该地址的 APK。** 需要 JDK 21 和 Android SDK 35，SDK 路径由 `local.properties` 或 `ANDROID_HOME` 提供。

```bash
export JAVA_HOME='<JDK 21 目录>'
export CHATTPG_SERVER_URL=https://chat.example.org
export CHATTPG_CLIENT_TOKEN='<与服务端一致的客户端令牌>'
./gradlew :app:assembleDebug
```

把示例域名换成实际地址，不加 `/api`。产物为 `app/build/outputs/apk/debug/app-debug.apk`。更换服务端地址或客户端令牌后需要重新构建。手机端「设置 → 服务端同步」只显示状态并提供立即同步。旧版保存在手机上的上游地址与令牌不会迁往新服务端。

### 构建本机优化版

日常使用或测试动画流畅度时，可沿用上面任一方式的服务端配置，执行以下命令。

```bash
./gradlew :app:assembleOptimized
adb install -r app/build/outputs/apk/optimized/app-optimized.apk
```

`optimized` 关闭调试，启用 R8 代码优化和资源压缩。它与 `debug` 使用相同包名和本机调试签名，可覆盖安装同一签名的调试版，保留应用数据。请勿公开分发含有客户端令牌的 APK。性能对比及测量方法见[实机测试记录](docs/performance.md)。

### 接入真实上游

在管理 WebUI（`/admin`，也可从网页端「设置 → 管理后台」打开）点击「管理令牌」输入管理令牌，进入「上游接入」，选择协议，填写可信的完整接口地址、可选的模型标识和密钥，保存后发送测试消息。测试消息不会写入聊天历史。切换地址或协议时要重新填写密钥，服务端只保留一套生效的上游配置。

部署到公网后，手机浏览器或电脑浏览器访问 `https://chat.example.org`，输入客户端令牌即可使用网页端；打开 `https://chat.example.org/?token=<客户端令牌>` 可跳过输入。客户端令牌可读写整个共享空间，请只在自己的设备上保存。

**AstrBot OpenAPI** 使用 `/api/v1/chat`，例如 `http://127.0.0.1:6185/api/v1/chat`。在 AstrBot 的「设置 → OpenAPI」创建仅带 `chat` 权限的 API Key，输入原始密钥和对应提供商支持的模型 ID。

**OneBot v11** 让 ChatTPG 以虚拟私聊身份使用 AstrBot 的模型、人格和插件。先在 AstrBot 新增 OneBot v11（aiocqhttp）反向 WebSocket 适配器，设置独立访问令牌。同机部署时可只监听 `127.0.0.1:6199`。在 ChatTPG 的「上游接入」选择「OneBot v11」，填入 `ws://127.0.0.1:6199/ws` 和相同的令牌。保存并等到「已连接」后，发送 `/sid` 检查私聊身份。测试消息可能保存在 AstrBot。

切换协议会保留 ChatTPG 的聊天记录，AstrBot 端会启用独立的私聊上下文。上述回环地址指运行 ChatTPG 服务端的主机。通用上游只收到文件元数据及 `blob:` 引用，AstrBot OpenAPI 只转发文字。OneBot 可发送图片和文档正文，也能接收回复中的图片。配置、分段回复和限制见 [server/PROTOCOLS.md](server/PROTOCOLS.md)。

**生成图片（文生图 / 图生图）** 使用 AstrBot 的 [通用生图插件](https://github.com/railgun19457/astrbot_plugin_image_generation)（要求 AstrBot ≥ 4.30.4）。在 AstrBot 中安装该插件并配置生图供应商，再安装本仓库提供的 [`server/astrbot-bridge`](server/astrbot-bridge) 桥接插件：生图任务一提交，它就通知 ChatTPG 服务端进入等待，客户端立即显示「正在生成图片」。然后在「上游接入」把「总超时」调到大于生图耗时加上模型响应时间（例如 200 秒），「生图等待」设为略小于总超时（例如 120000 毫秒）。之后用自然语言描述想要的图片即可，上传图片后再描述改法就是图生图。没有桥接插件时，服务端按回复措辞判断是否等待，图片晚到则会写入会话记录。

## 服务端

### 配置

| 类型 | 说明 |
| --- | --- |
| `MOCK` | 不访问网络。分段返回带「【模拟回复】」标识的固定文本，用于验证链路。 |
| `WEBSOCKET` | 每次请求建立独立连接，发送一条 JSON，按消息帧接收文本增量。 |
| `WEBHOOK` | POST 一次，接收同步 JSON、纯文本或 SSE 流。 |
| `HTTP_LONG_POLL` | 首次 POST 后按请求编号和游标持续拉取。 |
| `ASTRBOT` | AstrBot 官方 OpenAPI，只转发文本。 |
| `ONEBOT_V11` | 维持一条反向 WebSocket 连接，每个会话对应一个虚拟私聊用户，按回复消息分段返回文字。 |

`timeoutSeconds` 为单个请求的总时限，范围 5 到 300 秒。没有收到任何文本、网络或协议出错时直接报错，不自动重试或回退到模拟模式。

### HTTP 接口

所有 `/api` 请求都必须带请求头 `X-ChatTPG: 1`，否则返回 403。服务端不开放 CORS。

| 方法 | 路径 | 权限 | 说明 |
| --- | --- | --- | --- |
| GET | `/`、`/app.js`、`/singularity.js`、`/style.css`、`/markdown.js`、`/sync.js`、`/manifest.webmanifest`、`/icon.svg`、`/icon-192.png`、`/icon-512.png`、`/apple-touch-icon.png` | 无 | 网页端静态页面与图标（聊天界面，令牌在页面内输入） |
| GET | `/admin`、`/admin/app.js`、`/admin/style.css` | 无 | 管理 WebUI 静态页面（上游接入与会话记录） |
| GET / PUT | `/api/config` | 管理 | 读取上游配置（不返回密钥）或保存 |
| GET | `/api/state?since=版本号` | 客户端或管理 | 返回整份 JSON 快照；版本未变时返回 204 |
| PUT | `/api/state` | 客户端或管理 | 条件写入整份快照，版本过期返回 409 |
| POST | `/api/chat` | 客户端或管理 | 以 NDJSON 流返回回复 |
| GET | `/api/chat/result?conversation_id=…&message_id=…` | 客户端或管理 | 202 等待中，200 返回完整文字、附件与可选错误，404 无可恢复结果 |
| POST | `/api/chat/cancel` | 客户端或管理 | 按 JSON 中的 `conversation_id` 和 `message_id` 停止等待并清理暂存结果 |
| POST | `/api/files` | 客户端或管理 | 上传原始字节（网页端附件与管理 WebUI 测试区），由服务端计算摘要并返回 `uri` |
| HEAD / GET / PUT | `/api/files/<SHA-256>` | 客户端或管理 | 按 SHA-256 去重存储的附件 |

聊天接口每行输出 `{"delta":"文本"}`，以 `{"done":true}` 或 `{"error":"说明"}` 结束：

```bash
curl -N https://chat.example.org/api/chat \
  -H 'X-ChatTPG: 1' -H "Authorization: Bearer $CHATTPG_CLIENT_TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{"conversation_id":"c1","message_id":"m1","prompt":"你好","model":"","system_instruction":"","history":[],"attachments":[]}'
```

请求体上限：配置 1 MiB，聊天 8 MiB，状态快照和单个附件各 64 MiB。

### 部署到公网

推荐继续监听回环地址，由反向代理终止 TLS。代理需要保留 `Authorization` 和 `X-ChatTPG` 请求头，关闭响应缓冲以保证流式回复逐段到达，放行 64 MiB 请求体，并为流式请求设置足够长的超时。经内网穿透或其他方式暴露到公网时，同样必须设置两种令牌。

Caddy 的最小配置：

```caddyfile
chat.example.org {
    reverse_proxy 127.0.0.1:8787 {
        flush_interval -1
    }
}
```

systemd 单元示例，令牌写在仅 root 可读的 `/etc/chattpg.env` 中：

```ini
[Unit]
Description=ChatTPG server
After=network.target

[Service]
User=chattpg
EnvironmentFile=/etc/chattpg.env
ExecStart=/usr/bin/node /opt/chattpg/main.mjs
Restart=on-failure

[Install]
WantedBy=multi-user.target
```

## 数据与同步

- 所有连接同一服务端的设备共享会话、附件、置顶、反馈、个人偏好、语音设置、模型选择和按设备统计的每日用量。没有多用户隔离。初次启动会合并旧版已有会话，新安装不会自动填入示例数据。手机保留离线副本。草稿、尚未发送的文件、设备临时缓存与未完成的生成状态留在本机。
- Android 与网页端发送时都带 `resumable: true`。断线后服务端继续接收，结果暂存于 SQLite，24 小时内可查，消息同步成功或主动停止后清除。App 回前台、重启或连接中断后按原消息 ID 补取，不重复提交问题。管理 WebUI 的测试区沿用断线取消。升级时先更新服务端，再安装新版 App。
- 客户端在启动、回到前台、修改和回复结束时同步。聊天视图模型存活时约每 10 秒检查一次版本，失败约 5 秒后重试。进程退出后下次启动继续。断网时本地修改会保留，失败的对话请求需手动重试，以免重复调用上游。
- `GET /api/state?since=版本号` 在没有变化时返回 204。变更使用整份 JSON 快照和条件写入，版本过期返回 409。客户端按上次同步副本、当前副本、服务端副本合并。会话与消息按 ID 合并，同一记录的删除优先，独立追加会保留。同一设置同时修改时本次提交的本机改动优先。管理 WebUI 修改会话记录发生冲突时会刷新记录后重试。
- 单个文件和整份会话 JSON 各限 64 MiB。附件按 SHA-256 去重，经 `/api/files/摘要` 独立上传和下载。超过限制或本地已丢失且无备份的附件只记录元数据。删除会话会同步到其他客户端，服务端移除不再引用的原件。本机文件和已有备份不会被远程擦除。
- SQLite 默认路径为 `server/data/chattpg.sqlite`。备份时停止服务后复制整个数据目录，或用 SQLite 在线备份工具。运行期间只复制主文件可能漏掉 WAL 数据。建议定期备份，尤其在批量删除、切换部署或升级前。

## 安全须知

- 客户端令牌编译在 APK 里，可以被提取，等同整个共享空间的读写权限。只向可信设备分发。
- 管理令牌和上游密钥不得放入 APK。上游密钥保存在 SQLite 中，接口只返回是否已设置。
- 无令牌模式仅适用于可信环境：服务端只接受来自本机回环地址的请求，而本机进程可以访问全部数据。
- 请勿把密钥放在 URL 查询参数中。HTTP 和 WebSocket 上游都拒绝重定向，只填写可信的上游地址，生产环境使用 HTTPS / WSS。

## 开发与验证

```bash
npm --prefix server test          # 服务端本地仿真测试，不需要真实密钥
./gradlew :app:testDebugUnitTest  # 客户端 JVM 测试，默认跳过外部联调
```

需要完整联调时，另开终端启动只监听本机的内存测试库，再带参数运行客户端测试：

```bash
node server/fixture.mjs
./gradlew :app:testDebugUnitTest -PCHATTPG_SERVER_URL=http://127.0.0.1:18787 -PCHATTPG_CLIENT_TOKEN=fixture-phone --rerun-tasks
```

联调使用两个独立临时目录，覆盖带鉴权的流式聊天、附件上传、恢复、重启后合并和删除。客户端单元测试还覆盖深浅主题对比度、流式代码高亮、消息重排和删除后的增量更新。测试完成后关闭测试库，交付时使用正常部署参数重新构建 APK。

## 已知限制

- 单用户设计，没有多用户隔离，所有设备共享同一份数据。
- 语音模式是界面演示，未接入语音识别；通知、声音、震动等开关只保存偏好。
- 内置示例会话的 ID 是随机生成的。两台设备各自恢复过示例再同步，会保留两份标题相同的示例，需要手动删除其中一份。
- Android 选中附件后即上传至共享服务端。发送时 OneBot 会把图片和文档正文交给 AstrBot 与配置的模型，删除本地附件不会撤回已发送的内容。
- OneBot 单次最多 8 个附件，解析上限为单件 16 MiB、合计 32 MiB。图片需同机 AstrBot 与视觉模型。文档支持 UTF-8 文本、代码、文字版 PDF（最多 150 页）、DOCX 正文和 XLSX 单元格值。暂不支持扫描件 OCR、加密文件和旧版 Office 格式。
- 生成图片由 AstrBot 侧的生图插件调用外部模型完成，费用与内容审核取决于所配置的供应商。回复最多接收 9 张、合计 64 MiB 的图片；超出「生图等待」仍未到达的图片，会在 15 分钟内到达时追加到该会话。

## 许可证

ChatTPG 使用 [MIT 许可证](LICENSE)。

侧栏和搜索图标、勾选动画取自 [tribalfs/oneui-design](https://github.com/tribalfs/oneui-design/tree/1befedd193025f2271f741e10fd12bc0f101b17e)。圆角分段控件、侧栏配色、触摸反馈与动效曲线已移植到 Compose。[资源清单及原始 MIT 许可声明](app/src/main/assets/licenses/oneui-design.txt)随 APK 一同打包。

## 声明

本项目是非官方的个人项目，与 OpenAI 没有关联。「ChatGPT」及相关名称、标识归 OpenAI 所有，本项目仅为学习与个人使用而参考其界面风格。
