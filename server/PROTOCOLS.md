# 服务端到上游的协议

`upstream.mjs` 导出 `async function* complete(config, request, signal, onebot)`，仅 OneBot 模式需要服务端传入共享的 `onebot` 实例。每次产出一个非空的文本增量，调用者按顺序直接拼接；OneBot 回复携带图片时还会产出 `{attachment}`、`{status:"image"}` 与空心跳对象，`/api/chat` 原样作为 NDJSON 事件下发。没有收到任何文本、网络或协议出错时抛异常，不自动重发请求或回退到模拟模式。运行环境为 Node.js ≥ 22.13 和 `ws` 8。在 `server` 目录用 `node --test` 跑本地仿真测试，不需要真实密钥。

- `config`：`type`、`endpoint`（完整接口 URL，不会自动补路径）、`token`（只填原始值）、`model`（非空时覆盖请求模型）、`timeoutSeconds`（整个请求的秒数，包括握手、读取、轮询和等待）。
- `request`：`conversation_id`、`message_id`、`prompt`、`model`、`system_instruction`、`history: [{role, content}]`、`attachments: [{name, mimeType, uri}]`。
- 调用方通过 `signal` 传入 `AbortSignal`。取消抛 `AbortError`，超时抛 `TimeoutError`。中断只保证本端停止接收本次回复，不能保证上游停止后台任务。错误不透传响应体、关闭原因、URL、密钥或请求内容。
- HTTP 和 WebSocket 都拒绝重定向。只填写可信的上游地址，生产环境使用 HTTPS/WSS，勿把凭据放在 URL 中。普通 HTTP 响应和单条 WebSocket 消息上限为 4 MiB，SSE 按事件限制缓冲。

## AstrBot 官方 OpenAPI（`ASTRBOT`）

**配置示例：** `http://127.0.0.1:6185/api/v1/chat`。这里的回环地址指运行本服务的主机。在 AstrBot WebUI「设置 → OpenAPI」创建仅带 `chat` 权限的 API Key，令牌栏填 `abk_…`，不是管理端密码或登录令牌。使用 `Authorization: Bearer <token>`，官方也支持 `X-API-Key`，本适配器只发前者。不要填 `/v1/chat/completions`，也不要把本服务的入站地址填在此处。

官方文档称 HTTP API 从 **v4.18.0** 起提供。本实现按 **v4.30.5** 的文档、OpenAPI 描述和服务源码核对，未承诺所有较早版本具有相同字段。可在部署环境查看 `/api/v1/docs` 或 `/api/v1/openapi.json`。

向配置地址 POST JSON，示意如下：

```json
{
  "username": "client_0123456789abcdef01234567",
  "session_id": "conversation-42",
  "message": "你好",
  "selected_model": "model-id",
  "flags": {"enable_streaming": true, "enable_reasoning": false}
}
```

- API Key 模式需要 `username`。适配器将 `conversation_id` 的 SHA-256 前 24 位十六进制加 `client_` 前缀作为稳定的非管理员用户名；`session_id` 为原 `conversation_id`。同一会话复用 AstrBot 的上下文，换会话时用户名也会变化。调用方需保证会话 ID 唯一且有访问控制；已有其他 owner 的同名会话可能被拒绝。
- `selected_model` 取配置覆盖值或请求模型，两者都为空则省略。要使用 AstrBot 当前提供商支持的模型 ID，客户端内置模型标识未必可用。提供商、人格和历史由 AstrBot 管理，不在 `message` 中拼接系统提示或重放本地历史。
- 当前仅转发文本。服务端的 `blob:` 文件引用仅供同步，不能用作 AstrBot 的 `attachment_id`。纯附件请求会报错；带文本时仅发送文本。若需原生附件，官方流程为另用 `file` 权限向 `/api/v1/file` 上传，再引用取得的 `attachment_id`。
- 成功响应为 `text/event-stream`。提取 `{"type":"plain","data":"你好"}` 的字符串 `data`，过滤推理、工具调用/结果、统计与其他非正文事件。`complete` 可能携带已经发送过的汇总文本，不重复输出，也不作为整个请求结束。`type: end` 结束，`type: error` 抛错；缺少结束标记的提前断流按失败处理。

官方依据（固定版本）：[中文接入文档](https://github.com/AstrBotDevs/AstrBot/blob/v4.30.5/docs/zh/dev/openapi.md) · [ChatRequest 与权限](https://github.com/AstrBotDevs/AstrBot/blob/v4.30.5/openspec/openapi-v1.yaml) · [身份与会话校验](https://github.com/AstrBotDevs/AstrBot/blob/v4.30.5/astrbot/dashboard/services/open_api_service.py) · [SSE 封装](https://github.com/AstrBotDevs/AstrBot/blob/v4.30.5/astrbot/dashboard/services/chat_service.py) · [正文和结束事件](https://github.com/AstrBotDevs/AstrBot/blob/v4.30.5/astrbot/core/platform/sources/webchat/webchat_event.py)。

## OneBot v11 反向 WebSocket（`ONEBOT_V11`）

ChatTPG 充当 OneBot 协议端，主动连接 AstrBot 的 aiocqhttp 适配器。每次对话模拟一条好友私聊消息，无需真实 QQ 账号。支持文字、图片与文档私聊和相关查询，不提供群聊、主动推送或真实账号操作。

同机部署时，给 AstrBot 单独新增一个适配器，绑定 `127.0.0.1`，端口设为 `6199`，生成独立的反向 WebSocket 令牌。将下方占位符替换为该令牌。跨主机部署请使用受信任的 `wss://` 地址。地址要带完整路径，不能带查询参数。

```json
{
  "type": "ONEBOT_V11",
  "endpoint": "ws://127.0.0.1:6199/ws",
  "token": "<OneBot 访问令牌>",
  "selfId": "10001",
  "replyWaitMs": 1800,
  "imageWaitMs": 120000,
  "timeoutSeconds": 200
}
```

- `selfId` 是 1 到 12 位的正整数，同一 AstrBot 实例上的不同机器人应使用不同 ID。握手发送 `X-Self-ID`、`X-Client-Role: Universal`，配置令牌时使用 `Authorization: Bearer <token>`。服务端维持共享连接，每 15 秒发心跳，断线后自动重连，已发出的消息不会重放。
- 每个 `conversation_id` 对应一个随机生成的虚拟用户 ID。映射保存在 SQLite，重启服务后继续生效。不同会话可并发，同一会话一次只能等待一条请求。切换自 OpenAPI 时，AstrBot 会从新的私聊上下文开始。
- 模型、人格、历史和插件由 AstrBot 管理。只处理当前消息，不重放本地历史和系统提示。单独发送一张或多张图片时只转发图片段，保留用户提供的配文。含文档且无配文时自动请求概括附件。回复中的其他非文本段显示「[非文本消息]」。
- 服务端仅从自己的 SQLite 读取 `blob:<sha256>`。PNG、JPEG 和 WebP 通过 `image` 段转交同机 AstrBot，使用独立的随机回环端口和随机路径，本轮结束、取消或超时后关闭。需要视觉模型，不能使用远程 OneBot 或相互隔离的网络命名空间。
- UTF-8 文本、PDF、DOCX 和 XLSX 在独立子进程中读取。正文与文件名编码为 JSON 附在提问后，合计最多 48000 字符。文件内容属于不可信输入，启用具有写入权限的插件时请谨慎处理外部文档。单次最多 8 件，每件 16 MiB，合计 32 MiB。PDF 限 150 页，Office 解压所需 XML 限 12 MiB。表格读取单元格值，不计算公式。解析超时、无正文或超限时返回错误，不发送部分结果。
- 桥接插件 1.3.0 在 AstrBot 4.30.5 的 ChatTPG 私聊事件上单独启用原生流式输出。保留全局非流式配置，关闭 `show_tool_use_status` 和 `show_tool_call_result`。私有 OneBot 动作 `chattpg_stream` 按 `user_id`、`message_id` 绑定正在等待的回合。收到 `start` 后暂停静默计时，`delta` 原样拼接，`end` 后恢复静默期和生图等待，`error` 中断本轮。每 15 秒发心跳，工具执行时间计入总超时。服务端继续按原消息编号暂存完整回复供断线补收。
- 插件在 `start` 携带 `watch:true`，服务端确认支持后每秒通过 `op:check` 检查本轮。检查不会延长超时。已结束或编号不匹配时返回 `accepted:false`，插件停止对应的 Agent。旧版未带 watch 的消息仍返回 1404。
- 未装桥接插件时，建议开启 `buffer_intermediate_messages`，关闭全局 `streaming_response` 和平台分段回复，避免把“我查一下”当成完整回复。
- 收到 `send_private_msg`、私聊 `send_msg` 或快速回复后立即返回文本增量，多段之间插入两个换行。OneBot 没有统一的回复结束事件，最后一段之后静默 `replyWaitMs` 毫秒视为完成。范围为 200 至 30000 毫秒，须小于总超时。如果插件单独发送多条消息，过晚且没有引用原消息的分段可能丢失，或在同一会话的下次请求中被接收。
- 已发送的请求被取消、超时或意外中断后，下次请求会换用新的虚拟用户，避免迟到的回复串入重试。原先的 AstrBot 私聊上下文不会延续。

### 回复中的图片（生成图片）

生成图片通常在回合的文字之后很久才送达。服务端把回复里的 `image` 段（`file` 为 `base64://` 内联数据，PNG、JPEG、WebP、GIF，单张不超过 16 MiB）存入附件库，并以 `{attachment}` 事件下发，字段与同步状态里的附件一致（`uri` 为 `blob:<sha256>`）。不读取动作里的文件路径或媒体 URL，无法识别的段显示「[非文本消息]」。单个回合最多 9 张、合计 64 MiB。

- **等待图片**：`imageWaitMs` 为 0 时关闭等待，回合照旧在静默 `replyWaitMs` 后结束。开启后（1000 至 300000 毫秒，须小于总超时），以下两种情况会让服务端在静默后保持连接：回复文字命中「正在生图」类措辞；或收到桥接插件的控制消息。等待期间每 15 秒下发一个空的 `{}` 心跳，防止代理断开空闲连接。
- **控制消息**：`astrbot_plugin_chattpg_bridge`（本仓库 `server/astrbot-bridge/`）在 AstrBot 的 `generate_image` 工具接受任务的那一刻，向同一会话发送文本 `[[CHATTPG_IMAGE_PENDING]]`。服务端收到后立即下发 `{status:"image"}`，控制消息本身不会显示给用户，也不写入会话记录。它比按措辞判断可靠，因为模型的措辞并不固定。
- **回合何时结束**：进入等待后，只有图片本身或失败报告（含「❌」或「生成失败」等字样）送达才结束回合；模型自己的进度文字不会。超过 `imageWaitMs` 仍未结束则正常收尾。
- **晚到的图片**：回合结束后 15 分钟内到达的回复，会聚合一个静默周期后写入该会话的共享状态（新建一条助手消息），客户端在下次同步时收到。没有收到过任何回复的回合（被取消、上游离线）不接受晚到回复。WebUI 的测试会话不在共享状态里，晚到的图片会被丢弃。
- 客户端：`{status:"image"}` 用于显示「正在生成图片」，`{attachment}` 追加到当前助手消息。忽略未知字段即可向后兼容。

### OneBot 私人工作区记忆（可选）

单人使用的 ChatTPG 可在服务端设置 `CHATTPG_MEMORY_USER`（`tpg_` 后接 12–48 个小写字母或数字）。同一工作区所有持有客户端令牌的人共享记忆。使用独立 OneBot 适配器，避免其他平台的同名用户触发昵称映射。昵称不能用作身份认证。

- 在 LivingMemory 中配置嵌入与总结模型，记忆范围选 `user`，身份别名填 `<上述昵称>=tpg_owner`，启用白名单并仅允许 `tpg_owner`。按需开启主动写入。查看、编辑和清理记忆使用 AstrBot 的 LivingMemory 管理页。
- Android 请求携带 `enable_memory` 和 `reference_history`。前者为真时，服务端使用工作区昵称，保留每个对话原有的虚拟 ID。关闭或未传时使用普通昵称和另一组 ID，避免在关闭期间重放曾注入记忆的上下文。重新打开会恢复原上下文。后者为假时每条消息使用独立 ID。关闭开关不会清除已存数据。未配置工作区昵称时保持原行为。
- 压缩代理在模型提供商与 AstrBot 之间运行。将 billion-context 绑定到 `127.0.0.1:8788`，设置 `ACP_SESSION_HEADER=x-astrbot-conversation-id`，主聊天模型的 API Base 在原完整地址前加 `http://127.0.0.1:8788/bili/`。让嵌入和总结模型直连。确认代理健康、不同会话日志的会话 ID 不同，并在切换模型时核对新提供商是否也经过代理。停用前先恢复原 API Base 和原生上下文限制。

可在 WebUI 发送 `/sid` 核对身份。若连接在线却无回复，检查 AstrBot 的唤醒前缀、白名单和适配器配置。WebUI 测试消息不写入 ChatTPG 聊天记录，但可能保存在 AstrBot。协议参考 [反向 WebSocket](https://github.com/botuniverse/onebot-11/blob/master/communication/ws-reverse.md)、[私聊消息事件](https://github.com/botuniverse/onebot-11/blob/master/event/message.md) 和 [OneBot 公共 API](https://github.com/botuniverse/onebot-11/blob/master/api/public.md)。

## 通用适配器

下列三种协议沿用项目原有 Android 传输字段约定，并非任意厂商的通用聊天 API。配置了令牌时，同时发送 `Authorization: Bearer <token>` 和 `X-API-Key: <token>`。请求为同一个 JSON 对象：

```json
{
  "conversation_id": "c1", "session_id": "c1", "message_id": "m1",
  "model": "model-id", "prompt": "你好", "message": "你好", "stream": true,
  "system_instruction": "", "history": [{"role": "user", "content": "上一条消息"}],
  "attachments": [{"name": "a.txt", "mimeType": "text/plain", "uri": "blob:<sha256>"}]
}
```

`session_id` 复用 `conversation_id`，`message` 复用 `prompt`。`history` 最多取末 20 条；附件仅传元数据，不传文件内容。

正文可放在 `delta`、`delta.content`、`content`、`text`、`reply`、`data.content`、`data.reply`、`choices[0].delta.content` 或 `choices[0].message.content`。每条按增量解释，不做全量快照去重。`[DONE]`、`done: true`、非空 `finish_reason`（含首个 choice）或 `type` 为 `done`、`message_end`、`end` 表示结束。终帧的正文仍会输出。`error` 字段或错误事件触发失败。

### `WEBSOCKET`

地址使用 `ws://` 或 `wss://`。每次建立独立连接，握手成功后发送一次 JSON 文本消息。上游每条文本消息为一个 JSON 对象、原始增量或 `[DONE]`，支持单个 `data: ` 前缀。正常关闭也表示结束，异常关闭或二进制消息报错。

### `WEBHOOK`

向 `http://` 或 `https://` 地址 POST JSON。支持同步 JSON、纯文本和 `Content-Type: text/event-stream` 的 SSE。SSE 事件用空行分隔，支持注释心跳和多行 `data:`。例如：

```text
data: {"delta":"你"}

data: {"delta":"好"}

data: [DONE]

```

普通 Webhook 也可用响应体正常结束表示完成。不接收异步回调。

### `HTTP_LONG_POLL`

第一次向原 URL POST。若立即返回正文且没有 `request_id`、`cursor` 或 `done: false`，视为同步完成。否则向同一 URL 添加或替换 `poll=true`，保留其他查询参数，继续 POST 原请求体并附上最新的字符串 `request_id`、`cursor`。后续响应为 JSON，省略某个标识时沿用前值。首次查询立即发出，后续间隔 600 ms，直到终帧、取消或总超时。例如依次返回：

```json
{"request_id":"job1","cursor":"0","delta":"你"}
{"cursor":"1","delta":"好"}
{"done":true}
```

## `MOCK`

不访问网络，不使用密钥。分段返回带「【模拟回复】」标识的固定文本，仅用于验证本地链路。
