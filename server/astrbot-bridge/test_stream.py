"""Run with AstrBot v4.30.5 and the bridge directory on the plugin search path."""

from types import SimpleNamespace as Obj
from unittest import IsolatedAsyncioTestCase
from unittest.mock import AsyncMock, Mock

from astrbot.core.agent.events import MessageCompleted, ReasoningDelta, TextDelta
from astrbot.core.agent.output import PlainOutput
from astrbot.core.agent_output import present_turn
from astrbot_plugin_chattpg_bridge.main import ChatTpgImageBridge


class StreamingTest(IsolatedAsyncioTestCase):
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
