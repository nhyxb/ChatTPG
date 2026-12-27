"""Only opaque image IDs and aliases cross the model boundary."""

import asyncio
import base64
from copy import copy
from hashlib import sha256
from importlib import import_module


class ReferenceError(ValueError):
    pass


async def request(event, op, **args):
    try:
        result = await event.bot.call_action(
            "chattpg_image", self_id=event.get_self_id(), user_id=event.get_sender_id(),
            message_id=event.message_obj.message_id, op=op, **args,
        )
    except Exception as exc:
        raise ReferenceError("当前会话无法访问 ChatTPG 图片，请检查桥接连接或稍后重试") from exc
    if not isinstance(result, dict) or result.get("error"):
        raise ReferenceError(result.get("error") if isinstance(result, dict) else "图片服务响应无效")
    return result


async def read_image(event, ref, remaining):
    data = bytearray()
    first = await request(event, "get", ref=ref)
    size = first["size"]
    if not 0 < size <= min(remaining, 16 * 1024**2):
        raise ReferenceError("参考图超过单张 16 MiB 或合计 32 MiB 限制")
    part = first
    while True:
        chunk = base64.b64decode(part["data"], validate=True)
        if not chunk or len(data) + len(chunk) > size:
            raise ReferenceError("原图传输不完整")
        data.extend(chunk)
        if len(data) == size:
            break
        part = await request(event, "get", ref=ref, offset=len(data))
    if sha256(data).hexdigest() != first["digest"]:
        raise ReferenceError("原图校验失败")
    return bytes(data)


async def generate(plugin, event, prompt, references, model):
    if not isinstance(references, list) or not 1 <= len(references) <= 8 or not prompt.strip():
        raise ReferenceError("请提供修改要求及 1 至 8 个参考图编号或别名")
    package = plugin.__class__.__module__.rsplit(".", 1)[0]
    main = import_module(plugin.__class__.__module__)
    if not plugin.config_manager.is_llm_tool_enabled(main.LLM_TOOL_IMAGE_GENERATION):
        raise ReferenceError("通用生图工具未启用")
    tools = import_module(package + ".core.llm.tools")
    images = []
    remaining = 32 * 1024**2
    for ref in references:
        raw = await read_image(event, ref, remaining)
        remaining -= len(raw)
        image = await asyncio.to_thread(plugin.image_processor.validate_image_data, raw)
        if image is None:
            raise ReferenceError("原图格式无效，已取消图生图")
        images.append(image)

    # v2.2.3 checks the current message before its cache. Mask only the copied
    # chain so an unrelated fresh upload cannot displace the explicit selection.
    source = copy(event)
    source.message_obj = copy(event.message_obj)
    source.message_obj.message = []
    return await tools._start_generation_task(
        plugin, source, prompt=prompt.strip(), model=model.strip() or None,
        aspect_ratio=plugin.config_manager.default_aspect_ratio,
        resolution=plugin.config_manager.default_resolution,
        cached_context_images=images, use_context_images=True,
    )
