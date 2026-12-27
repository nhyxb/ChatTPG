"""ChatTPG 生图桥接。

通用生图插件（astrbot_plugin_image_generation）通过 LLM 工具提交生图任务后，图片要到任务
完成才回传。本插件在 `generate_image` 调用成功的那一刻，向同一个 ChatTPG 会话发送一条控制
消息，ChatTPG 服务端据此立即进入「等待图片」状态并显示生成中提示，不依赖模型回复的措辞。

控制消息不会进入 LLM 历史，ChatTPG 服务端也不会把它显示给用户。
未安装本插件时，ChatTPG 仍可按回复措辞判断，并在图片晚到时写入会话记录。
"""

from __future__ import annotations

from typing import Any

from astrbot.api import logger
import astrbot.api.message_components as Comp
from astrbot.api.event import AstrMessageEvent, MessageChain, filter
from astrbot.api.star import Context, Star

CONTROL = "[[CHATTPG_IMAGE_PENDING]]"


class ChatTpgImageBridge(Star):
    def __init__(self, context: Context, config: dict[str, Any] | None = None):
        super().__init__(context)
        platforms = (config or {}).get("platforms") or []
        # An empty list means every private chat session.
        self.platforms = {str(item).strip() for item in platforms if str(item).strip()}

    @filter.on_llm_tool_respond()
    async def on_tool_respond(
        self,
        event: AstrMessageEvent,
        tool: Any,
        tool_args: dict[str, Any] | None,
        tool_result: Any,
    ) -> None:
        if getattr(tool, "name", None) != "generate_image":
            return
        origin = str(getattr(event, "unified_msg_origin", "") or "")
        if self.platforms and origin.split(":", 1)[0] not in self.platforms:
            return
        if isinstance(tool_result, str):
            text = tool_result
        else:
            content = getattr(tool_result, "content", None) or ()
            text = "\n".join(str(getattr(item, "text", "") or "") for item in content)
        # The image plugin marks accepted tasks with a check mark and rejections with a cross.
        if not text.lstrip().startswith("✅"):
            return
        try:
            await event.send(MessageChain([Comp.Plain(CONTROL)]))
        except Exception as exc:  # A missing bridge must never break the chat turn.
            logger.warning(f"[ChatTPGBridge] 发送生图等待提示失败: {exc}")
