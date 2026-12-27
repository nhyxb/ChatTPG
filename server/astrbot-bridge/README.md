# ChatTPG 生图桥接

AstrBot 插件，配合 [通用生图插件](https://github.com/railgun19457/astrbot_plugin_image_generation) 使用。

通用生图插件通过 LLM 工具提交生图任务后，图片要到任务完成才回传。本插件在 `generate_image` 调用成功的那一刻，向同一个 ChatTPG 会话发送一条控制消息，ChatTPG 服务端据此立即进入「等待图片」状态，客户端随之显示「正在生成图片」。不依赖模型回复的措辞。

## 安装

1. 先在 AstrBot 中安装并配置通用生图插件（要求 AstrBot ≥ 4.30.4）。
2. 把本目录复制为 AstrBot 的 `data/plugins/astrbot_plugin_chattpg_bridge/`，重载插件或重启 AstrBot。
3. 在 ChatTPG 服务端「上游接入」中，把「总超时」调到大于生图耗时加上模型响应时间，「生图等待」设为略小于总超时。

插件配置里的「生效的适配器 ID」默认只对 `chattpg` 生效，留空则对所有私聊会话生效。

## 说明

- 控制消息不会进入 LLM 历史，ChatTPG 服务端也不会把它显示给用户。
- 未安装本插件时，ChatTPG 仍可按回复措辞判断是否等待，图片晚到则写入会话记录。
- 协议细节见 [server/PROTOCOLS.md](../PROTOCOLS.md)。
