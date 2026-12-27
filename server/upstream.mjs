import { createHash } from 'node:crypto';
import { setTimeout as delay } from 'node:timers/promises';
import WebSocket, { createWebSocketStream } from 'ws';
import { OneBotError } from './onebot.mjs';

const MAX_BYTES = 4 * 1024 * 1024;

// Only errors constructed here may cross the boundary. In particular, don't
// forward fetch/ws errors, JSON parser excerpts, abort reasons or upstream text.
class UpstreamError extends Error {}

function payloadFor(config, request) {
  const { conversation_id, message_id, prompt, system_instruction, history, attachments } = request;
  const model = config.model?.trim() || request.model;
  if (config.type === 'ASTRBOT') {
    if (!config.token?.trim()) throw new UpstreamError('AstrBot 需要 OpenAPI 密钥');
    if (!conversation_id || !prompt?.trim()) throw new UpstreamError('AstrBot 需要会话 ID 和文本消息');
    const id = createHash('sha256').update(conversation_id).digest('hex').slice(0, 24);
    return {
      username: `client_${id}`, session_id: conversation_id, message: prompt,
      selected_model: model || undefined,
      flags: { enable_streaming: true, enable_reasoning: false },
    };
  }
  return {
    conversation_id, session_id: conversation_id, message_id, model, prompt, message: prompt,
    stream: true, system_instruction, history: history?.slice(-20) ?? [], attachments: attachments ?? [],
  };
}

function parseFrame(raw, { astr = false, json = false, event = '' } = {}) {
  if (event === 'error') throw new UpstreamError('上游返回错误事件');
  const trimmed = raw.trim();
  if (trimmed === '[DONE]') return { done: true };
  if (!json && !astr && !trimmed.startsWith('{')) {
    return { text: raw, done: ['done', 'message_end', 'end'].includes(event) };
  }
  let obj;
  try {
    obj = JSON.parse(raw);
  } catch {
    throw new UpstreamError('上游 JSON 格式错误');
  }
  if (typeof obj === 'string' && !astr) return { text: obj };
  if (!obj || typeof obj !== 'object' || Array.isArray(obj)) throw new UpstreamError('上游响应格式错误');
  if (obj.error || obj.type === 'error' || ['error', 'failed'].includes(obj.status) || obj.success === false) {
    throw new UpstreamError('上游返回错误事件');
  }
  if (astr) {
    // AstrBot's complete frame repeats the accumulated reply, not a delta.
    // Never treat formatted tool payloads or reasoning as chat content.
    const plain = obj.type === 'plain' && !['tool_call', 'tool_call_result', 'reasoning', 'agent_stats'].includes(obj.chain_type);
    return { text: plain && typeof obj.data === 'string' ? obj.data : '', done: obj.type === 'end' };
  }
  const choice = obj.choices?.[0];
  const text = [choice?.delta?.content, choice?.message?.content, obj.delta, obj.delta?.content,
    obj.content, obj.text, obj.reply, obj.data?.content, obj.data?.reply]
    .find(value => typeof value === 'string' && value.length);
  const done = obj.done === true || !!choice?.finish_reason || !!obj.finish_reason ||
    ['done', 'message_end', 'end'].some(type => obj.type === type || event === type);
  return { text, done, obj };
}

async function post(url, headers, body, signal) {
  const response = await fetch(url, {
    method: 'POST', headers: { ...headers, 'Content-Type': 'application/json' },
    body: JSON.stringify(body), signal, redirect: 'manual',
  });
  if (!response.ok || !response.body) {
    await response.body?.cancel();
    throw new UpstreamError(`上游 HTTP ${response.status}`);
  }
  return response;
}

function mediaType(response) {
  return response.headers.get('content-type')?.split(';')[0].trim().toLowerCase();
}

async function readFrame(response, requireJson = false) {
  const mime = mediaType(response);
  if (mime === 'text/html' || mime === 'text/event-stream') {
    await response.body.cancel();
    throw new UpstreamError('上游响应类型不符，请检查接口地址');
  }
  const chunks = [];
  let size = 0;
  for await (const chunk of response.body) {
    size += chunk.length;
    if (size > MAX_BYTES) throw new UpstreamError('上游响应过大');
    chunks.push(chunk);
  }
  const raw = new TextDecoder('utf-8', { fatal: true }).decode(Buffer.concat(chunks));
  return parseFrame(raw, { json: requireJson || mime?.endsWith('json') });
}

// Split after decoding: UTF-8 code points and CRLF can both span network chunks.
async function* sseLines(body) {
  let pending = '', skipLF = false;
  for await (const chunk of body.pipeThrough(new TextDecoderStream('utf-8', { fatal: true }))) {
    let start = skipLF && chunk.startsWith('\n') ? 1 : 0;
    skipLF = false;
    for (let i = start; i < chunk.length; i++) {
      if (chunk[i] !== '\n' && chunk[i] !== '\r') continue;
      yield pending + chunk.slice(start, i);
      pending = '';
      if (chunk[i] === '\r') {
        if (chunk[i + 1] === '\n') i++;
        else if (i + 1 === chunk.length) skipLF = true;
      }
      start = i + 1;
    }
    pending += chunk.slice(start);
    if (pending.length > MAX_BYTES) throw new UpstreamError('上游 SSE 行过大');
  }
  if (pending) yield pending;
  yield '';
}

async function* webhook(url, headers, payload, signal, astr) {
  const response = await post(url, headers, payload, signal);
  if (mediaType(response) !== 'text/event-stream') {
    if (astr) {
      await response.body.cancel();
      throw new UpstreamError('AstrBot 未返回 SSE，请检查接口地址和密钥');
    }
    const frame = await readFrame(response);
    if (frame.text) yield frame.text;
    return;
  }

  let event = '', data = [], size = 0;
  for await (const line of sseLines(response.body)) {
    signal.throwIfAborted();
    if (line === '') {
      if (data.length || event) {
        const raw = data.join('\n');
        if (raw || event === 'error' || !astr) {
          const frame = parseFrame(raw, { astr, event });
          if (frame.text) yield frame.text;
          if (frame.done) return;
        }
      }
      event = '';
      data = [];
      size = 0;
    } else if (line.startsWith('data:') || line === 'data') {
      size += line.length;
      if (size > MAX_BYTES) throw new UpstreamError('上游 SSE 事件过大');
      data.push(line.slice(line[5] === ' ' ? 6 : 5));
    } else if (line.startsWith('event:')) {
      event = line.slice(6).trim();
    }
  }
  if (astr) throw new UpstreamError('AstrBot 响应提前结束');
}

async function* longPoll(url, headers, payload, signal) {
  const pollUrl = new URL(url);
  pollUrl.searchParams.set('poll', 'true');
  let state;
  for (;;) {
    const response = await post(state ? pollUrl : url, headers, { ...payload, ...state }, signal);
    const { obj, text, done } = await readFrame(response, !!state);
    if (text) yield text;
    if (done) return;
    if (!state && obj?.cursor == null && obj?.request_id == null && obj?.done !== false) {
      if (!text) throw new UpstreamError('上游未返回轮询标识或正文');
      return;
    }
    if (state) await delay(600, undefined, { signal });
    state = {
      request_id: String(obj?.request_id ?? state?.request_id ?? ''),
      cursor: String(obj?.cursor ?? state?.cursor ?? ''),
    };
  }
}

async function* socketChat(url, headers, payload, signal) {
  const message = JSON.stringify(payload);
  const socket = new WebSocket(url, { headers, followRedirects: false, maxPayload: MAX_BYTES });
  const stream = createWebSocketStream(socket, { readableObjectMode: true, readableHighWaterMark: 2, signal });
  let code;
  socket.once('open', () => socket.send(message));
  socket.once('close', status => { code = status; });
  try {
    for await (const raw of stream) {
      signal.throwIfAborted();
      if (typeof raw !== 'string') throw new UpstreamError('上游需要发送 WebSocket 文本帧');
      const { text, done } = parseFrame(raw.replace(/^data: ?/, ''));
      if (text) yield text;
      if (done) return;
    }
    if (code !== 1000 && code !== 1005) throw new UpstreamError('上游 WebSocket 异常关闭');
  } finally {
    stream.destroy();
  }
}

async function* generate(config, request, signal, onebot) {
  if (config.type === 'ONEBOT_V11') {
    if (!onebot) throw new UpstreamError('OneBot 未启用');
    return yield* onebot.chat(request, signal);
  }
  if (config.type === 'MOCK') {
    yield '【模拟回复】';
    await delay(50, undefined, { signal });
    yield '已收到消息，当前未连接真实上游。';
    return;
  }
  const url = new URL(config.endpoint);
  const protocols = config.type === 'WEBSOCKET' ? ['ws:', 'wss:'] : ['http:', 'https:'];
  if (!protocols.includes(url.protocol) || url.username || url.password || url.hash) {
    throw new UpstreamError('上游地址格式错误');
  }
  const headers = { Accept: 'application/json, text/event-stream' };
  const token = config.token?.trim();
  if (token) {
    headers.Authorization = `Bearer ${token}`;
    if (config.type !== 'ASTRBOT') headers['X-API-Key'] = token;
  }
  const payload = payloadFor(config, request);
  switch (config.type) {
    case 'WEBSOCKET': return yield* socketChat(url, headers, payload, signal);
    case 'HTTP_LONG_POLL': return yield* longPoll(url, headers, payload, signal);
    case 'WEBHOOK':
    case 'ASTRBOT': return yield* webhook(url, headers, payload, signal, config.type === 'ASTRBOT');
    default: throw new UpstreamError('未知上游类型');
  }
}

export async function* complete(config, request, signal, onebot) {
  const ms = config.timeoutSeconds * 1000;
  if (!Number.isFinite(ms) || ms <= 0 || ms > 2_147_483_647) throw new UpstreamError('上游超时配置错误');
  const deadline = new AbortController();
  const combined = signal ? AbortSignal.any([signal, deadline.signal]) : deadline.signal;
  const timer = setTimeout(() => deadline.abort(new DOMException('上游请求超时', 'TimeoutError')), ms);
  try {
    combined.throwIfAborted();
    let emitted = false;
    for await (const text of generate(config, request, combined, onebot)) {
      combined.throwIfAborted();
      emitted = true;
      yield text;
      combined.throwIfAborted();
    }
    if (!emitted) throw new UpstreamError('上游未返回文本');
  } catch (err) {
    if (signal?.aborted) throw new DOMException('上游请求已取消', 'AbortError');
    if (deadline.signal.aborted) throw new DOMException('上游请求超时', 'TimeoutError');
    if (err instanceof UpstreamError || err instanceof OneBotError) throw err;
    throw new UpstreamError('上游连接或读取失败');
  } finally {
    clearTimeout(timer);
  }
}
