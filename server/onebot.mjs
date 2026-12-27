import { prepareTurn, AttachmentError } from './attachments.mjs';
import { randomInt, randomUUID } from 'node:crypto';
import WebSocket from 'ws';

const MAX_BYTES = 4 * 1024 * 1024;
const HEARTBEAT_MS = 15000;
const now = () => Math.floor(Date.now() / 1000);
const status = () => ({ online: true, good: true });
const escapeCQ = text => text.replaceAll('&', '&amp;').replaceAll('[', '&#91;').replaceAll(']', '&#93;');
const unescapeCQ = text => text.replaceAll('&#91;', '[').replaceAll('&#93;', ']').replaceAll('&amp;', '&');

// No filesystem paths, base64 data or media URLs from actions are forwarded to the app.
function replyText(message, autoEscape, messageId) {
  if (typeof message === 'string') {
    if (autoEscape === true || autoEscape === 'true') return message;
    let stale = false;
    const text = message.replace(/\[CQ:(\w+)((?:,[^\[\]]*)?)\]/g, (_, type, args) => {
      if (type === 'reply' && Number(/,id=(-?\d+)/.exec(args)?.[1]) !== messageId) stale = true;
      return type === 'reply' || type === 'at' ? '' : '[非文本消息]';
    });
    return stale ? null : unescapeCQ(text);
  }
  if (!Array.isArray(message)) return null;
  let text = '';
  for (const part of message) {
    if (!part || !part.data || typeof part.type !== 'string') return null;
    if (part.type === 'reply') {
      if (Number(part.data.id) !== messageId) return null;
    } else if (part.type === 'text') {
      if (typeof part.data.text !== 'string') return null;
      text += part.data.text;
    } else if (part.type !== 'at') text += '[非文本消息]';
  }
  return text;
}

// One connection per enabled server, shared across independent virtual private chats.
export class OneBot {
  constructor(config, store) {
    const url = new URL(config.endpoint);
    if (!['ws:', 'wss:'].includes(url.protocol) || url.username || url.password || url.hash || url.search) {
      throw Error('OneBot 地址无效');
    }
    this.config = config;
    this.store = store;
    this.selfId = Number(config.selfId ?? 10001);
    this.pending = new Map();
    this.sequence = randomInt(1, 0x7fffffff);
    this.retryMs = 1000;
    this.connect();
  }

  get state() {
    if (this.socket?.readyState === WebSocket.OPEN) return 'online';
    return this.retry ? 'reconnecting' : 'connecting';
  }

  nextId() {
    this.sequence = this.sequence % 0x7fffffff + 1;
    return this.sequence;
  }

  connect() {
    this.retry = null;
    const headers = { 'X-Self-ID': String(this.selfId), 'X-Client-Role': 'Universal', 'User-Agent': 'ChatTPG/1.1' };
    if (this.config.token) headers.Authorization = 'Bearer ' + this.config.token;
    const ws = new WebSocket(this.config.endpoint, {
      headers, followRedirects: false, handshakeTimeout: 10000,
      maxPayload: MAX_BYTES, perMessageDeflate: false,
    });
    this.socket = ws;
    let alive = true;
    ws.on('pong', () => { alive = true; });
    ws.on('open', () => {
      if (ws !== this.socket) return;
      this.retryMs = 1000;
      const meta = (meta_event_type, extra) => this.send({
        time: now(), self_id: this.selfId, post_type: 'meta_event', meta_event_type, ...extra,
      });
      meta('lifecycle', { sub_type: 'connect' });
      this.heartbeat = setInterval(() => {
        if (!alive) return ws.terminate();
        alive = false;
        ws.ping();
        meta('heartbeat', { status: status(), interval: HEARTBEAT_MS });
      }, HEARTBEAT_MS);
      for (const turn of this.pending.values()) this.dispatch(turn);
    });
    ws.on('message', (raw, binary) => {
      if (ws !== this.socket || binary) return;
      try {
        const action = JSON.parse(raw);
        if (typeof action?.action === 'string') this.handleAction(action);
      } catch {
        // Don't let malformed parameters or deeply nested echoes crash the shared server.
        this.send({ status: 'failed', retcode: 1400, data: null });
      }
    });
    ws.on('error', () => ws.terminate());
    ws.once('close', () => {
      if (ws !== this.socket) return;
      clearInterval(this.heartbeat);
      this.failAll();
      // Never replay already dispatched messages after a network interruption.
      this.retry = setTimeout(() => this.connect(), this.retryMs);
      this.retry.unref();
      this.retryMs = Math.min(this.retryMs * 2, 30000);
    });
  }

  close() {
    clearTimeout(this.retry);
    clearInterval(this.heartbeat);
    const ws = this.socket;
    this.socket = null;
    ws?.terminate();
    this.failAll();
  }

  failAll() {
    for (const turn of this.pending.values()) turn.finish(true);
  }

  send(obj) {
    if (this.socket?.readyState !== WebSocket.OPEN) return false;
    this.socket.send(JSON.stringify(obj));
    return true;
  }

  dispatch(turn) {
    if (!turn.sent) {
      turn.event.time = now();
      turn.sent = this.send(turn.event);
    }
  }

  handleAction({ action, params, echo }) {
    const respond = (data, retcode = 0) => this.send({
      status: retcode ? 'failed' : 'ok', retcode, data, echo,
    });
    const fail = code => respond(null, code);
    const p = params ?? {};
    if (p.self_id != null && Number(p.self_id) !== this.selfId) return fail(1400);
    switch (action) {
      case 'get_login_info': return respond({ user_id: this.selfId, nickname: 'ChatTPG' });
      case 'get_status': return respond(status());
      case 'get_version_info': return respond({ app_name: 'ChatTPG', app_version: '1.1.0', protocol_version: 'v11' });
      case 'can_send_image':
      case 'can_send_record': return respond({ yes: false });
      case 'get_msg': {
        const turn = [...this.pending.values()].find(t => t.event.message_id === Number(p.message_id));
        return turn ? respond({ ...turn.event, real_id: turn.event.message_id }) : fail(1404);
      }
      case 'get_stranger_info':
      case 'send_private_msg':
      case 'send_msg':
      case '.handle_quick_operation': break;
      default: return fail(1404);
    }
    const quick = action === '.handle_quick_operation';
    const target = quick ? p.context : p;
    if (!target || target.group_id != null || (target.message_type && target.message_type !== 'private')) return fail(1400);
    const turn = this.pending.get(Number(target.user_id));
    if (!turn?.sent) return fail(1404);
    if (action === 'get_stranger_info') return respond(turn.event.sender);
    if (quick && Number(target.message_id) !== turn.event.message_id) return fail(1404);
    const text = quick
      ? replyText(p.operation?.reply, p.operation?.auto_escape, turn.event.message_id)
      : replyText(p.message, p.auto_escape, turn.event.message_id);
    if (!text?.trim()) return fail(1400);
    if (!turn.append(text)) return fail(1400);
    respond(quick ? null : { message_id: this.nextId() });
  }

  async *chat(request, signal) {
    if (!request.attachments?.length) return yield* this.sendTurn(request, [], signal);
    let turn;
    try {
      turn = await prepareTurn(this.store, request, signal, this.config.endpoint);
      yield* this.sendTurn({...request, prompt:turn.prompt}, turn.parts, signal);
    } catch (err) {
      if (err instanceof AttachmentError) throw new OneBotError(err.message);
      throw err;
    } finally { turn?.close?.(); }
  }

  async *sendTurn({ conversation_id, prompt, workspace }, parts, signal) {
    if (!prompt?.trim() || !conversation_id) throw new OneBotError('OneBot 私聊需要文字消息');
    if (this.pending.size >= 64) throw new OneBotError('OneBot 正在处理的请求过多，请稍后重试');
    // Keep OneBot routing independent of the shared LivingMemory identity.
    const ephemeral = workspace?.history === false;
    const user_id = this.store.oneBotUser(ephemeral ? randomUUID() : conversation_id, workspace?.memory === false);
    if (this.pending.has(user_id)) throw new OneBotError('此会话正在等待 OneBot 回复');
    const event = {
      self_id: this.selfId, post_type: 'message', message_type: 'private', sub_type: 'friend',
      message_id: this.nextId(), user_id, font: 0, sender: { user_id, nickname: workspace?.nickname ?? 'ChatTPG', sex: 'unknown', age: 0 },
      message: [{ type: 'text', data: { text: prompt } }, ...parts], raw_message: escapeCQ(prompt),
    };
    if (Buffer.byteLength(JSON.stringify(event)) > MAX_BYTES) throw new OneBotError('OneBot 消息过长');
    const queue = [];
    let wake, timer, ended = false, failed = false, size = 0;
    const turn = {
      event, sent: false,
      append: text => {
        const delta = size ? '\n\n' + text : text;
        size += Buffer.byteLength(delta);
        if (size > MAX_BYTES || queue.length >= 512) { turn.finish(true); return false; }
        queue.push(delta);
        wake?.();
        // OneBot has no end-of-reply event. Collect consecutive send actions until quiet.
        clearTimeout(timer);
        timer = setTimeout(() => turn.finish(false), this.config.replyWaitMs ?? 1800);
        return true;
      },
      finish: error => {
        if (ended) return;
        ended = true;
        failed = error;
        clearTimeout(timer);
        this.pending.delete(user_id);
        // An unquoted late reply only carries user_id. Retire that identity before a retry.
        if (ephemeral || (error && turn.sent)) this.store.forgetOneBotUser(user_id);
        wake?.();
      },
    };
    signal.throwIfAborted();
    this.pending.set(user_id, turn);
    const abort = () => turn.finish(true);
    signal.addEventListener('abort', abort, { once: true });
    try {
      if (this.retry) {
        clearTimeout(this.retry);
        this.connect();
      }
      this.dispatch(turn);
      while (true) {
        signal.throwIfAborted();
        if (failed) throw new OneBotError('OneBot 连接中断，请检查反向 WebSocket 地址和令牌');
        if (queue.length) yield queue.shift();
        else if (ended) return;
        else await new Promise(resolve => { wake = resolve; });
      }
    } finally {
      signal.removeEventListener('abort', abort);
      turn.finish(true);
    }
  }
}

export class OneBotError extends Error {}
