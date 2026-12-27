# ChatTPG 生图桥接

AstrBot 插件，配合 [通用生图插件](https://github.com/railgun19457/astrbot_plugin_image_generation) 使用。

通用生图插件通过 LLM 工具提交生图任务后，图片要到任务完成才回传。本插件在 `generate_image` 调用成功的那一刻，向同一个 ChatTPG 会话发送一条控制消息，ChatTPG 服务端据此立即进入「等待图片」状态，客户端随之显示「正在生成图片」。不依赖模型回复的措辞。

## 安装

1.2.0 还负责 ChatTPG 私聊的文字流式输出。先更新服务端的 OneBot 实现，再更新桥接插件。无需打开 AstrBot 全局流式开关。已在 AstrBot 4.30.5 验证原生增量接口。工具调用和图片仍通过原有通道执行。模型或供应商只返回完整内容时，客户端会一次显示。

1. 先在 AstrBot 中安装并配置通用生图插件（要求 AstrBot ≥ 4.30.4）。
2. 把本目录复制为 AstrBot 的 `data/plugins/astrbot_plugin_chattpg_bridge/`，重载插件或重启 AstrBot。
3. 在 ChatTPG 服务端「上游接入」中，把「总超时」调到大于生图耗时加上模型响应时间，「生图等待」设为略小于总超时。

插件配置里的「生效的适配器 ID」默认只对 `chattpg` 生效，留空则对所有私聊会话生效。

## 历史图片与长期别名

升级时同时部署服务端的 `image-refs.mjs`、`main.mjs`、`store.mjs`、`onebot.mjs`，以及本目录的 `main.py`、`references.py` 和 `metadata.yaml`。保留原配置。已使用通用生图插件 v2.2.3 验证，升级后需复核其内部入口 `_start_generation_task`。需要同机 OneBot、支持工具调用的聊天模型和支持图生图的生图模型。

- 在原会话说“列出我之前上传的图，按配文区分”或“用刚才生成的第二张图改成水彩画”。打开引用历史记录后可查询本会话已同步的原图与生成图，当前上传可在同步之前使用。
- 明确要求“把配文为‘这是我’的图保存为长期参考图‘睦’”。开启记忆后可在同一共享工作区的其他会话使用“用 @睦 和 @龙龙 两张原图进行图生图”。别名在使用同一服务端的设备间共享。关闭记忆会停止提供别名，已保存的引用仍保留。
- 别名独立于历史会话，删除或清空对话不会清除别名。说“删除长期参考图 睦”解除关联。没有其他引用时原图按服务端附件回收规则清理。重名不会自动覆盖。
- 模型可用 `list_chat_images` 分页查找、`get_chat_image` 校验，使用 `save_image_reference` 和 `forget_image_reference` 管理别名。通过 `generate_from_chat_images` 按顺序一次选择 1 至 8 张，单图最多 16 MiB、合计最多 32 MiB。原图通过 OneBot 私有动作分块传输，仅允许当前未结束回合访问，模型无需知道路径、密钥或图片的 Base64 编码。缺图则取消该次提交。

## 说明

- 控制消息不会进入 LLM 历史，ChatTPG 服务端也不会把它显示给用户。
- 未安装本插件时，ChatTPG 仍可按回复措辞判断是否等待，图片晚到则写入会话记录。
- 协议细节见 [server/PROTOCOLS.md](../PROTOCOLS.md)。
