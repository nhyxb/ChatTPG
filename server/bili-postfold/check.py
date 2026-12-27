"""Exercise an isolated proxy on 28788 using only synthetic local traffic."""
import json
import threading
import time
import urllib.request
import uuid
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

URL = "http://127.0.0.1:28788"
started = threading.Event()
release = threading.Event()
sent = []
summaries = []
marker = "TEST_ARCHIVE_42"
fail = False
reason = "stop"


class Endpoint(BaseHTTPRequestHandler):
    def log_message(self, *args):
        pass

    def do_POST(self):
        body = json.loads(self.rfile.read(int(self.headers["Content-Length"])))
        summary = self.server.server_port == 28790
        if summary:
            summaries.append(time.monotonic())
            started.set()
            assert release.wait(20)
            if fail:
                self.send_error(400)
                return
            text = marker + " Orchard inventory. Apple and pear trees were watered weekly through the summer and survived."
        else:
            sent.append(json.dumps(body["messages"]))
            assert [t["function"]["name"] for t in body.get("tools", [])] == ["recall_long_term_memory"]
            text = "OK"
        out = dict(id="chatcmpl-test", object="chat.completion", model=body["model"],
                   created=int(time.time()), choices=[dict(index=0, finish_reason="stop" if summary else reason,
                   message=dict(role="assistant", content=text))])
        if body.get("stream"):
            out["object"] = "chat.completion.chunk"
            choice = out["choices"][0]
            choice["delta"] = choice.pop("message")
            data = ("data: " + json.dumps(out) + "\n\ndata: [DONE]\n\n").encode()
            mime = "text/event-stream"
        else:
            data = json.dumps(out).encode()
            mime = "application/json"
        self.send_response(200)
        self.send_header("Content-Type", mime)
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)


def post(history, sid, stream=True):
    body = dict(model="tencent/hy4", messages=history, stream=stream,
                tools=[dict(type="function", function=dict(name="recall_long_term_memory",
                       description="Test", parameters=dict(type="object", properties={})))])
    request = urllib.request.Request(URL + "/bili/http://127.0.0.1:28791/v1/chat/completions",
        data=json.dumps(body).encode(), headers={"Content-Type": "application/json",
        "X-Astrbot-Conversation-Id": sid, "Authorization": "Bearer synthetic"})
    t = time.monotonic()
    with urllib.request.urlopen(request, timeout=14) as r:
        assert b"OK" in r.read()
    print("forwarded bytes", len(sent[-1]), "seconds", round(time.monotonic()-t, 2),
          "folded", marker in sent[-1], flush=True)


def conversation():
    history = [dict(role="system", content="Synthetic orchard inventory. Reply OK.")]
    for i in range(14):
        history += [dict(role="user", content=f"Orchard {i}: what was planted?"),
                    dict(role="assistant", content=(f"Orchard {i} planted apple and pear trees in spring. "
                        "Water was measured weekly and all trees survived. ") * 60)]
    history.append(dict(role="user", content="First request."))
    return history


if __name__ == "__main__":
    for port in [28790, 28791]:
        server = ThreadingHTTPServer(("127.0.0.1", port), Endpoint)
        threading.Thread(target=server.serve_forever, daemon=True).start()
    sid = str(uuid.uuid4())
    history = conversation()
    post(history, sid)
    assert started.wait(3), "no background work"
    history.extend([dict(role="assistant", content="OK"), dict(role="user", content="NEW_MESSAGE_1")])
    post(history, sid)
    assert "NEW_MESSAGE_1" in sent[-1] and marker not in sent[-1]
    release.set()
    time.sleep(2)
    history.extend([dict(role="assistant", content="OK"), dict(role="user", content="NEW_MESSAGE_2")])
    post(history, sid, False)
    assert marker in sent[-1] and all(s in sent[-1] for s in ("NEW_MESSAGE_1", "NEW_MESSAGE_2"))
    assert len(sent[-1]) < len(sent[0])
    print("PASS: concurrent append preserved, summary calls", len(summaries))
    assert len(summaries) == 5
    started.clear()
    release.clear()
    post([dict(role="user", content="short")], str(uuid.uuid4()))
    reason = "tool_calls"
    post(conversation(), str(uuid.uuid4()))
    assert not started.wait(0.6)
    print("PASS: short and intermediate requests skipped")
    reason = "stop"
    sid = str(uuid.uuid4())
    post(conversation(), sid)
    assert started.wait(3)
    changed = conversation()
    for row in changed:
        if row["role"] == "assistant":
            row["content"] = "REPLACED. No prior notes apply."
    post(changed, sid)
    release.set()
    time.sleep(1)
    post(changed, sid)
    assert marker not in sent[-1] and "REPLACED" in sent[-1]
    print("PASS: rewritten history did not receive stale summaries")
    started.clear()
    fail = True
    sid = str(uuid.uuid4())
    post(conversation(), sid)
    assert started.wait(3)
    time.sleep(1)
    post(conversation(), sid)
    assert marker not in sent[-1] and "Orchard 0 planted" in sent[-1]
    print("PASS: summary failure retained original messages")
