import assert from 'node:assert/strict';
import { once } from 'node:events';
import http from 'node:http';
import { test } from 'node:test';
import { setImmediate as tick } from 'node:timers/promises';
import { WebSocketServer } from 'ws';
import { complete } from './upstream.mjs';

const request = {
  conversation_id: 'conversation-42', message_id: 'message-1', prompt: 'private-prompt', model: 'request-model',
  system_instruction: 'system', history: [{ role: 'user', content: 'earlier' }],
  attachments: [{ name: 'test.txt', mimeType: 'text/plain', uri: 'content://device-local' }],
};
const config = { type: 'WEBHOOK', token: 'private-key', model: 'override', timeoutSeconds: 3 };
const read = (options, signal) => Array.fromAsync(complete({ ...config, ...options }, request, signal));
const privateText = 'private-key private-prompt';

async function listen(t, handle) {
  const server = http.createServer(async (req, res) => {
    const chunks = [];
    for await (const chunk of req) chunks.push(chunk);
    const body = JSON.parse(Buffer.concat(chunks).toString());
    await handle(req, res, body);
  });
  server.listen(0, '127.0.0.1');
  await once(server, 'listening');
  t.after(() => {
    server.close();
    server.closeAllConnections();
  });
  return { server, endpoint: `http://127.0.0.1:${server.address().port}/chat?version=2` };
}

async function wsServer(t, handle) {
  const { server, endpoint } = await listen(t);
  const wss = new WebSocketServer({ server });
  wss.on('connection', (socket, req) => {
    socket.on('error', () => {});
    socket.once('message', data => handle(socket, req, JSON.parse(data)));
  });
  t.after(() => {
    for (const client of wss.clients) client.terminate();
    wss.close();
  });
  return endpoint.replace('http:', 'ws:');
}

function checkGeneric(req, body) {
  assert.equal(req.headers.authorization, 'Bearer private-key');
  assert.equal(req.headers['x-api-key'], 'private-key');
  assert.deepEqual(body, {
    ...request, model: 'override', session_id: request.conversation_id, message: request.prompt, stream: true,
  });
}

function safeError(err) {
  assert.doesNotMatch(err.stack, /private-|content:\/\//);
  assert.equal(err.cause, undefined);
  return true;
}

test('MOCK explicitly labels simulated output; an aborted request never emits', async () => {
  const chunks = await read({ type: 'MOCK' });
  assert.match(chunks[0], /模拟/);
  assert.ok(chunks.length > 1 && chunks.every(s => typeof s === 'string' && s.length > 0));
  await assert.rejects(read({ type: 'MOCK' }, AbortSignal.abort(privateText)), { name: 'AbortError' });
});

test('Webhook sends Android fields and supports synchronous JSON or plain text', async t => {
  const { endpoint } = await listen(t, (req, res, body) => {
    assert.equal(req.method, 'POST');
    if (body.model === 'override') {
      checkGeneric(req, body);
      res.setHeader('Content-Type', 'application/json');
      res.end(JSON.stringify({ data: { reply: '同步' } }, null, 2));
    } else {
      assert.equal(body.model, request.model);
      assert.equal(req.headers.authorization, undefined);
      assert.equal(req.headers['x-api-key'], undefined);
      res.setHeader('Content-Type', 'text/plain');
      res.end(' a\nb ');
    }
  });
  assert.deepEqual(await read({ endpoint }), ['同步']);
  assert.deepEqual(await read({ endpoint, model: '', token: '' }), [' a\nb ']);
});

test('Webhook SSE decodes UTF-8, CRLF, multiline events and stops before EOF', async t => {
  const { endpoint } = await listen(t, async (_, res) => {
    res.setHeader('Content-Type', 'text/event-stream; charset=utf-8');
    const bytes = Buffer.from(': heartbeat\r\n\r\nevent: message\r\ndata: {"choices":[\r\ndata: {"delta":{"content":"你"}}]}\r\n\r\n');
    for (const byte of bytes) {
      res.write(Buffer.from([byte]));
      await tick();
    }
    res.write('data: {"delta":""}\n\ndata:  \n\ndata: {"content":"好"}\n\ndata: [DONE]\n\ndata: bad\n\n');
  });
  assert.deepEqual(await read({ endpoint }), ['你', ' ', '好']);
});

test('WebSocket sends one JSON request and preserves message boundaries', async t => {
  const endpoint = await wsServer(t, (socket, req, body) => {
    checkGeneric(req, body);
    socket.send('data: {"delta":{"content":"A"}}');
    socket.send('B');
    socket.send('{"choices":[{"message":{"content":"C"},"finish_reason":"stop"}]}');
  });
  assert.deepEqual(await read({ type: 'WEBSOCKET', endpoint }), ['A', 'B', 'C']);
});

test('WebSocket distinguishes normal close from upstream failure', async t => {
  let code = 1000;
  const endpoint = await wsServer(t, socket => {
    socket.send('part');
    socket.close(code, privateText);
  });
  assert.deepEqual(await read({ type: 'WEBSOCKET', endpoint }), ['part']);
  code = 1011;
  await assert.rejects(read({ type: 'WEBSOCKET', endpoint }), safeError);
});

test('long polling keeps query parameters, consumes initial delta and advances cursor', async t => {
  const calls = [];
  const { endpoint } = await listen(t, (req, res, body) => {
    calls.push([req.url, body.request_id, body.cursor]);
    res.end(JSON.stringify([
      { request_id: 'r', cursor: 0, delta: 'A' },
      { cursor: 1, data: { content: 'B' } },
      { text: 'C', done: true },
    ][calls.length - 1]));
  });
  assert.deepEqual(await read({ type: 'HTTP_LONG_POLL', endpoint }), ['A', 'B', 'C']);
  assert.deepEqual(calls, [
    ['/chat?version=2', undefined, undefined],
    ['/chat?version=2&poll=true', 'r', '0'],
    ['/chat?version=2&poll=true', 'r', '1'],
  ]);
});

test('long polling accepts immediately completed JSON and plain replies', async t => {
  const replies = ['{"reply":"ready"}', 'ready'];
  const { endpoint } = await listen(t, (_, res) => res.end(replies.shift()));
  const options = { type: 'HTTP_LONG_POLL', endpoint };
  assert.deepEqual(await read(options), ['ready']);
  assert.deepEqual(await read(options), ['ready']);
});

test('long polling fails on later HTTP errors without sending their contents', async t => {
  const { endpoint } = await listen(t, (req, res) => {
    if (req.url.includes('poll=true')) res.writeHead(403).end(privateText);
    else res.end('{"request_id":"job"}');
  });
  await assert.rejects(read({ type: 'HTTP_LONG_POLL', endpoint }), err => /HTTP 403/.test(err.message) && safeError(err));
});

test('AstrBot v4.30.5 sends stable identity and emits only plain text, never duplicate complete data', async t => {
  const usernames = [];
  const { endpoint } = await listen(t, (req, res, body) => {
    assert.equal(req.url, '/api/v1/chat');
    assert.equal(req.headers.authorization, 'Bearer private-key');
    assert.equal(req.headers['x-api-key'], undefined);
    assert.match(body.username, /^client_[0-9a-f]{24}$/);
    usernames.push(body.username);
    assert.deepEqual(body, {
      username: body.username, session_id: request.conversation_id, message: request.prompt,
      selected_model: config.model, flags: { enable_streaming: true, enable_reasoning: false },
    });
    res.setHeader('Content-Type', 'text/event-stream');
    for (const frame of [
      { type: 'session_id', data: null, session_id: body.session_id },
      { type: 'user_message_saved', data: { id: 1 } },
      { type: 'plain', chain_type: 'reasoning', data: 'hidden' },
      { type: 'plain', chain_type: 'tool_call', data: 'hidden' },
      { type: 'plain', chain_type: 'tool_call_result', data: 'hidden' },
      { type: 'plain', chain_type: null, data: 'A', streaming: true },
      { type: 'complete', data: 'A', streaming: true },
      { type: 'plain', data: 'B', streaming: false },
      { type: 'end', data: '', streaming: false },
    ]) res.write(`data: ${JSON.stringify(frame)}\n\n`);
  });
  const options = { type: 'ASTRBOT', endpoint: new URL('/api/v1/chat', endpoint).href };
  assert.deepEqual(await read(options), ['A', 'B']);
  assert.deepEqual(await read(options), ['A', 'B']);
  assert.equal(usernames[0], usernames[1]);
  await assert.rejects(read({ ...options, token: '' }), /密钥/);
});

test('upstream errors, malformed JSON, empty answers and incomplete AstrBot streams fail safely', async t => {
  const replies = [
    [401, 'text/plain', privateText],
    [200, 'application/json', `{ "${privateText}"`],
    [200, 'application/json', JSON.stringify({ error: { message: privateText } })],
    [200, 'text/event-stream', `event: error\ndata: ${privateText}\n\n`],
    [200, 'text/event-stream', 'data: [DONE]\n\n'],
    [200, 'text/event-stream', `data: {"type":"error","data":"${privateText}"}\n\n`, 'ASTRBOT'],
    [200, 'text/event-stream', 'data: {"type":"plain","data":"part"}\n\n', 'ASTRBOT'],
  ];
  let index = 0;
  const { endpoint } = await listen(t, (_, res) => {
    const [status, mime, body] = replies[index];
    res.writeHead(status, { 'Content-Type': mime });
    res.end(body);
  });
  for (; index < replies.length; index++) {
    await assert.rejects(read({ endpoint, type: replies[index][3] ?? 'WEBHOOK' }), safeError);
  }
});

test('HTTP and WebSocket refuse redirects even on the same origin', async t => {
  let followed = false;
  const redirect = req => {
    if (req.url === '/sink') followed = true;
  };
  const { server, endpoint } = await listen(t, (req, res) => {
    redirect(req);
    res.writeHead(307, { Location: '/sink' });
    res.end(privateText);
  });
  server.on('upgrade', (req, socket) => {
    redirect(req);
    socket.end('HTTP/1.1 302 Found\r\nLocation: /sink\r\nContent-Length: 0\r\n\r\n');
  });
  await assert.rejects(read({ endpoint }), /HTTP 307/);
  await assert.rejects(read({ type: 'WEBSOCKET', endpoint: endpoint.replace('http:', 'ws:') }), safeError);
  assert.equal(followed, false);
});

test('deadline includes a stalled response body and WebSocket wait', async t => {
  const { endpoint } = await listen(t, (_, res) => res.write('unfinished'));
  const ws = await wsServer(t, () => {});
  for (const options of [{ endpoint }, { type: 'WEBSOCKET', endpoint: ws }]) {
    await assert.rejects(read({ ...options, timeoutSeconds: 0.1 }), { name: 'TimeoutError' });
  }
});

test('caller abort interrupts an active SSE or WebSocket wait and hides its reason', async t => {
  const { endpoint } = await listen(t, (_, res) => {
    res.setHeader('Content-Type', 'text/event-stream');
    res.write('data: part\n\n');
  });
  const ws = await wsServer(t, socket => socket.send('part'));
  for (const options of [{ endpoint }, { type: 'WEBSOCKET', endpoint: ws }]) {
    const controller = new AbortController();
    const stream = complete({ ...config, ...options }, request, controller.signal);
    assert.equal((await stream.next()).value, 'part');
    const next = stream.next();
    await tick();
    controller.abort(new Error(privateText));
    await assert.rejects(next, err => err.name === 'AbortError' && safeError(err));
  }
});
