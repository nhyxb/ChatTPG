"""Run with AstrBot v4.30.5 and the bridge directory on the plugin search path."""

import asyncio
from types import SimpleNamespace as Obj
from unittest import IsolatedAsyncioTestCase
from unittest.mock import AsyncMock, Mock, patch

from astrbot.core.agent.events import MessageCompleted, ReasoningDelta, TextDelta
from astrbot.core.agent.output import PlainOutput
from astrbot.core.agent_output import present_turn
from astrbot.core.provider.entities import LLMResponse
from astrbot_plugin_chattpg_bridge.main import ChatTpgImageBridge, ReceiptFilter


class StreamingTest(IsolatedAsyncioTestCase):
    def test_receipts_across_chunks(self):
        text = ("普通 English\n❌ [ACP] Compression FAILED: internal\n"
                "📊 [ACP] acp_status result:\n[acp-status]\ndetails\n[/acp-status]\n"
                "❌ 这是普通文字，保留 [ACP]。\nAnswer")
        for i in range(len(text) + 1):
            f = ReceiptFilter()
            self.assertEqual(f.feed(text[:i]) + f.feed(text[i:], final=True),
                             "普通 English\n❌ 这是普通文字，保留 [ACP]。\nAnswer")

    async def test_receipt_only_without_recall_cap(self):
        event = self.event()
        plugin = ChatTpgImageBridge(Obj())
        await plugin.enable_stream(event)
        req = Obj(system_prompt="", func_tool=object())
        await plugin.guide_images(event, req)
        turn = Obj(input=Obj(content=[]), steer=Mock())
        event.set_extra("chattpg_turn", turn)
        resp = LLMResponse(role="assistant", completion_text="\n❌ [ACP] Compression FAILED: internal\n")
        await plugin.finish_capped_reply(event, resp)
        self.assertFalse(resp.completion_text)
        self.assertIsNone(req.func_tool)
        turn.steer.assert_called_once()
        resp.completion_text = "📦 [ACP] Compressed 123\n中文回答"
        await plugin.finish_capped_reply(event, resp)
        self.assertEqual(resp.completion_text, "中文回答")
        turn.steer.assert_called_once()

    async def test_capped_reasoning_only_continues_once(self):
        plugin = ChatTpgImageBridge(Obj())
        event = self.event()
        turn = Obj(input=Obj(content=[]), steer=Mock())
        event.set_extra("chattpg_turn", turn)
        empty = LLMResponse(role="assistant", reasoning_content="internal")
        await plugin.finish_capped_reply(event, empty)
        event.set_extra("chattpg_capped", True)
        await plugin.finish_capped_reply(event, LLMResponse(role="assistant", completion_text="正常"))
        turn.steer.assert_not_called()
        await plugin.finish_capped_reply(event, empty)
        self.assertEqual(turn.input.content, [])
        self.assertTrue(turn.steer.call_args.args[0].content)
        await plugin.finish_capped_reply(event, empty)
        self.assertIn("上限", empty.completion_text)
        turn.steer.assert_called_once()
        event.set_extra("chattpg_closed", True)
        cancelled = LLMResponse(role="assistant", reasoning_content="internal")
        await plugin.finish_capped_reply(event, cancelled)
        self.assertFalse(cancelled.completion_text)

    def event(self, action=None):
        extras = {}
        return Obj(
            unified_msg_origin="chattpg:FriendMessage:123", is_private_chat=lambda: True,
            get_sender_id=lambda: "123", get_self_id=lambda: "10001",
            platform_meta=Obj(support_streaming_message=False),
            get_extra=extras.get, set_extra=extras.__setitem__, bot=Obj(call_action=action),
            send_streaming=AsyncMock(), _record_streaming_send=Mock(), message_obj=Obj(message_id="456"),
        )

    async def test_budget_is_per_request(self):
        plugin = ChatTpgImageBridge(Obj())
        tools = object()
        for name, limit in [("recall_long_term_memory", 3), ("save_image_reference", 10)]:
            event = self.event()
            req = Obj(system_prompt="", func_tool=tools)
            await plugin.guide_images(event, req)
            for _ in range(limit):
                self.assertIs(req.func_tool, tools)
                await plugin.limit_tools(event, Obj(name=name), {})
            self.assertIsNone(req.func_tool)
        event = self.event()
        event.unified_msg_origin = "other:FriendMessage:123"
        await plugin.guide_images(event, Obj(system_prompt="", func_tool=tools))
        self.assertIsNone(event.get_extra("chattpg_request"))

    async def test_silent_stop_and_stale_start(self):
        plugin = ChatTpgImageBridge(Obj())
        for stale in (False, True):
            stopped = asyncio.Event()
            calls = []

            async def action(action, **params):
                calls.append(params["op"])
                return {"accepted": not stale and params["op"] == "start", "watch": True}

            async def silent():
                await stopped.wait()
                yield Obj(type="plain", chain=[])

            event = self.event(action)
            await plugin.enable_stream(event)
            stop = Mock(side_effect=stopped.set)
            ctx = Obj(context=Obj(_output_turn=Obj(request_stop=stop)))
            with patch("astrbot_plugin_chattpg_bridge.main.CHECK_INTERVAL", 0.01):
                task = asyncio.create_task(event.send_streaming(silent()))
                await asyncio.sleep(0)
                await plugin.bind_turn(event, ctx)
                await asyncio.wait_for(task, 1)
            self.assertEqual(calls, ["start"] if stale else ["start", "check"])
            stop.assert_called_once()
            event._record_streaming_send.assert_not_called()

    async def test_native_stream(self):
        plugin = ChatTpgImageBridge(Obj())
        frames = []
        extras = {}
        meta = Obj(support_streaming_message=False)

        async def action(action, **params):
            self.assertEqual(action, "chattpg_stream")
            self.assertEqual(params["message_id"], "456")
            frames.append((params["op"], params["delta"]))
            return {"accepted": True}

        event = Obj(
            unified_msg_origin="chattpg:FriendMessage:123", is_private_chat=lambda: True,
            get_sender_id=lambda: "123", get_self_id=lambda: "10001",
            get_platform_name=lambda: "aiocqhttp", platform_meta=meta,
            get_extra=extras.get, set_extra=extras.__setitem__, bot=Obj(call_action=action),
            send_streaming=AsyncMock(), _record_streaming_send=Mock(), message_obj=Obj(message_id="456"),
        )
        await plugin.enable_stream(event)
        self.assertTrue(extras["enable_streaming"])
        self.assertFalse(meta.support_streaming_message)

        async def events():
            yield Obj(payload=ReasoningDelta(message_id="1", part_index=0, text="internal"))
            yield Obj(payload=TextDelta(message_id="1", part_index=0, text="查询"))
            self.assertEqual(frames[-1], ("delta", "查询"))
            yield Obj(payload=MessageCompleted(message_id="1", content=(PlainOutput(text="查询"),)))
            await plugin.on_tool_respond(event, Obj(name="search"), {}, "tool payload")
            yield Obj(payload=TextDelta(message_id="2", part_index=0, text="结果"))
            yield Obj(payload=TextDelta(message_id="2", part_index=0, text=" 1"))

        turn = Obj(events=events, input=Obj(event=event))
        await event.send_streaming(present_turn(turn, streaming=True, show_reasoning=True,
                                              buffer_intermediate_messages=True))
        self.assertEqual(frames, [("start", None), ("delta", "查询"), ("delta", "\n\n结果"),
                                  ("delta", " 1"), ("end", None)])
        event._record_streaming_send.assert_called_once()
