import { imageAction } from './image-refs.mjs';
import { prepareTurn, AttachmentError } from './attachments.mjs';
import { createHash, randomInt, randomUUID } from 'node:crypto';
import WebSocket from 'ws';

const MAX_BYTES = 4 * 1024 * 1024;
// Generated images arrive base64-encoded inside one action frame.
const FRAME_BYTES = 48 * 1024 * 1024;
const IMAGE_BYTES = 16 * 1024 * 1024;
const TURN_IMAGE_BYTES = 64 * 1024 * 1024;
const TURN_IMAGES = 9;
const HEARTBEAT_MS = 15000;
const HOLD_PING_MS = 15000;
const LATE_TTL_MS = 15 * 60 * 1000;
const LATE_MAX = 256;
const PLACEHOLDER = '[非文本消息]';
// Sent by the AstrBot bridge plugin the moment the image tool accepts a task.
const CONTROL = '[[CHATTPG_IMAGE_PENDING]]';
const now = () => Math.floor(Date.now() / 1000);
const status = () => ({ online: true, good: true });
const escapeCQ = text => text.replaceAll('&', '&amp;').replaceAll('[', '&#91;').replaceAll(']', '&#93;');
const unescapeCQ = text => text.replaceAll('&#91;', '[').replaceAll('&#93;', ']').replaceAll('&amp;', '&');

// OneBot has no end-of-reply event, and a generated image is delivered long after the
// turn's text. Text that announces work in progress keeps the turn open for that image.
// Markers must sit in the same clause as an image word, so "请稍等，我查一下" from a web
// search never triggers a hold.
const CLAUSE = '[^。\\n！!？?，,]';
const IMAGE_PENDING = new RegExp([
  `(?:正在|已经?开始|已提交|这就|马上|立刻|立即|现在就?|已经?在)${CLAUSE}{0,10}(?:生图|生成|绘制|渲染|出图|画(?!面|册|廊|家|作|风|笔|框|展|报|稿|质)|制作|创作)`,
  `(?:已经?在|正在)转(?:了|着)`,
  `(?:生图|生成|绘制|渲染)(?:任务)?${CLAUSE}{0,4}(?:中|任务|已提交|已经提交)`,
  `(?:任务${CLAUSE}{0,6}(?:已经?|已)提交|已(?:经)?提交${CLAUSE}{0,6}(?:生图|生成|任务)|后台(?:生成|执行|处理|运行|渲染|绘制))`,
  `(?:请|您?需?要?)?稍(?:等|候|后)${CLAUSE}{0,10}(?:图|画|生成|绘制|结果|完成|成品|效果|出来|就好|马上)`,
  `图(?:片)?${CLAUSE}{0,6}(?:马上|很快|稍后)(?:就|会)?(?:好|出来|到|完成)`,
  `(?:完成|生成|画好|做好|出来|搞定|渲染完)${CLAUSE}{0,8}(?:发|给|送)(?:给)?(?:你|您)`,
  '任务\\s*ID',
  '(?:generating|creating|drawing|painting|rendering)\\b[^.\\n!?]{0,20}\\b(?:image|picture|photo|art|illustration)',
].join('|'), 'i');
export const imagePending = text => IMAGE_PENDING.test(text);
// A generated image that could not be delivered is reported with such wording. Conditional
// promises such as "如果生成失败我会重试" are progress text, not a report.
const IMAGE_FAILED = /❌|生成失败|生图失败|重试失败|任务失败|未能生成|没能生成|无法生成|没有生成|未生成|生成出错|任务已?取消|已取消|不支持(?:图生图|生图)|\b(?:failed|cancelled|canceled)\b/i;
const imageFailed = text => IMAGE_FAILED.test(text.replace(/如果[^。\n！!？?]*?(?:失败|出错)[^。\n！!？?]*/g, ''));

function imageType(b) {
  if (b.subarray(0,8).toString('hex') === '89504e470d0a1a0a') return ['png','image/png'];
  if (b[0]===255 && b[1]===216 && b[2]===255) return ['jpeg','image/jpeg'];
  if (b.toString('ascii',0,4)==='RIFF' && b.toString('ascii',8,12)==='WEBP') return ['webp','image/webp'];
  if (['GIF87a','GIF89a'].includes(b.toString('ascii',0,6))) return ['gif','image/gif'];
}

// Only inline base64 is accepted. Filesystem paths and media URLs in actions are never read.
function decodeImage(file) {
  if (typeof file !== 'string' || !file.startsWith('base64://')) return null;
  const b64 = file.slice('base64://'.length);
  if (b64.length % 4 || b64.length > Math.ceil(IMAGE_BYTES / 3) * 4 || !/^[A-Za-z0-9+/]+={0,2}$/.test(b64)) return null;
  const bytes = Buffer.from(b64, 'base64');
  const type = imageType(bytes);
  return type ? {bytes, ext:type[0], mime:type[1]} : null;
}

// Splits one reply action into ordered text chunks and inline images.
// Returns null for a stale quote or a malformed segment.
function replyParts(message, autoEscape, messageId) {
  const items = [];
  let text = '';
  const flush = () => { if (text) { items.push(unescapeCQ(text)); text = ''; } };
  const image = file => {
    const decoded = decodeImage(file);
    if (decoded) { flush(); items.push(decoded); } else text += PLACEHOLDER;
  };
  const quoted = id => messageId != null && Number(id) !== messageId;
  if (typeof message === 'string') {
    if (autoEscape === true || autoEscape === 'true') return [message];    let last = 0, stale = false;
    for (const m of message.matchAll(/\[CQ:(\w+)((?:,[^\[\]]*)?)\]/g)) {
      const type = m[1], args = m[2];
      text += message.slice(last, m.index);
      last = m.index + m[0].length;
      if (type === 'image') image(unescapeCQ(/(?:^|,)file=([^,]*)/.exec(args)?.[1] ?? ''));
      else if (type === 'reply') { if (quoted(/,id=(-?\d+)/.exec(args)?.[1])) stale = true; }
      else if (type !== 'at') text += PLACEHOLDER;
    }
    text += message.slice(last);
    flush();
    return stale ? null : items;
  }
  if (!Array.isArray(message)) return null;
  for (const part of message) {
    if (!part || !part.data || typeof part.type !== 'string') return null;
    if (part.type === 'reply') { if (quoted(part.data.id)) return null; }
    else if (part.type === 'text') { if (typeof part.data.text !== 'string') return null; text += part.data.text; }
    else if (part.type === 'image') image(part.data.file);
    else if (part.type !== 'at') text += PLACEHOLDER;
  }
  flush();
  return items;
}

function isControl(message) {
  if (typeof message === 'string') return message.trim() === CONTROL;
  return Array.isArray(message) && message.length > 0 && message.every(part => part?.type === 'text') &&
    message.map(part => part.data.text).join('').trim() === CONTROL;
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
    // Finished turns stay reachable for replies that outlive them, such as a generated image.
    this.recent = new Map();
    this.late = new Map();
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
      maxPayload: FRAME_BYTES, perMessageDeflate: false,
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
    for (const job of this.late.values()) clearTimeout(job.timer);
    this.late.clear();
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

  attachment({bytes, ext, mime}) {
    const id = createHash('sha256').update(bytes).digest('hex');
    this.store.putBlob(id, bytes);
    const stamp = new Date().toISOString().replace(/^(\d{4})-(\d\d)-(\d\d)T(\d\d):(\d\d):(\d\d).*$/, '$1$2$3_$4$5$6');
    return {id: randomUUID(), kind: 'IMAGE', uri: 'blob:' + id, name: `生成图片_${stamp}.${ext}`, mimeType: mime, sizeBytes: bytes.length, caption: ''};
  }

  remember(user_id, conversation_id) {
    const time = Date.now();
    for (const [uid, entry] of this.recent) if (entry.expires < time) this.recent.delete(uid);
    this.recent.delete(user_id);
    this.recent.set(user_id, {conversation_id, expires: time + LATE_TTL_MS});
    if (this.recent.size > LATE_MAX) this.recent.delete(this.recent.keys().next().value);
  }

  // A reply that outlives its turn is collected over one quiet period, then written into
  // the shared state so every client picks it up on its next sync.
  collectLate(user_id, conversation_id, items) {
    let job = this.late.get(user_id);
    if (!job) {
      if (this.late.size >= 64) return;
      job = {conversation_id, items: [], timer: null};
      this.late.set(user_id, job);
    }
    job.items.push(...items);
    clearTimeout(job.timer);
    job.timer = setTimeout(() => {
      this.late.delete(user_id);
      const text = [], attachments = [];
      for (const item of job.items) {
        if (typeof item === 'string') text.push(item);
        else attachments.push(this.attachment(item));
      }
      const content = text.join('\n\n').trim();
      if (content || attachments.length) {
        this.store.appendMessage(conversation_id, {
          id: randomUUID(), role: 'ASSISTANT', content, status: 'DONE', createdAt: Date.now(), attachments,
        });
      }
    }, this.config.replyWaitMs ?? 1800);
  }

  handleAction({ action, params, echo }) {
    const respond = (data, retcode = 0) => this.send({
      status: retcode ? 'failed' : 'ok', retcode, data, echo,
    });
    const fail = code => respond(null, code);
    const p = params ?? {};
    if (p.self_id != null && Number(p.self_id) !== this.selfId) return fail(1400);
    switch (action) {
      case 'chattpg_stream': {
        const turn = this.pending.get(Number(p.user_id));
        if (!turn?.sent || Number(p.message_id) !== turn.event.message_id) {
          return p.watch === true ? respond({accepted:false}) : fail(1404);
        }
        if (p.op === 'check') return respond({accepted:true});
        if (!turn.stream(p.op,p.delta)) return fail(1400);
        return respond(p.watch === true && p.op === 'start' ? {accepted:true,watch:true} : {accepted:true});
      }
      case 'chattpg_image': {
        const turn = this.pending.get(Number(p.user_id));
        if (!turn?.sent || Number(p.message_id) !== turn.event.message_id || !turn.refs) return fail(1404);
        return respond(imageAction(this.store, turn.refs, p));
      }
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
    const user_id = Number(target.user_id);
    const turn = this.pending.get(user_id);
    if (!quick && isControl(p.message)) {
      if (turn?.sent) turn.expect();
      return respond({ message_id: this.nextId() });
    }
    if (!turn?.sent) {
      // Only a reply to a finished turn is accepted late, never a lookup or quick operation.
      if (quick || action === 'get_stranger_info') return fail(1404);
      const recent = this.recent.get(user_id);
      if (!recent) return fail(1404);
      const items = replyParts(p.message, p.auto_escape);
      if (!items?.some(item => typeof item !== 'string' || item.trim())) return fail(1400);
      this.collectLate(user_id, recent.conversation_id, items);
      return respond({ message_id: this.nextId() });
    }
    if (action === 'get_stranger_info') return respond(turn.event.sender);
    if (quick && Number(target.message_id) !== turn.event.message_id) return fail(1404);
    const items = quick
      ? replyParts(p.operation?.reply, p.operation?.auto_escape, turn.event.message_id)
      : replyParts(p.message, p.auto_escape, turn.event.message_id);
    if (!items?.some(item => typeof item !== 'string' || item.trim())) return fail(1400);
    if (!turn.deliver(items)) return fail(1400);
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

  async *sendTurn({ conversation_id, prompt, workspace, attachments, imageAccess }, parts, signal) {
    if (!conversation_id) throw new OneBotError('OneBot 私聊需要会话 ID');
    if (!prompt?.trim() && !parts.length) throw new OneBotError('OneBot 私聊需要文字或附件');
    if (this.pending.size >= 64) throw new OneBotError('OneBot 正在处理的请求过多，请稍后重试');
    // Keep OneBot routing independent of the shared LivingMemory identity.
    const ephemeral = workspace?.history === false;
    const user_id = this.store.oneBotUser(ephemeral ? randomUUID() : conversation_id, workspace?.memory === false);
    if (this.pending.has(user_id)) throw new OneBotError('此会话正在等待 OneBot 回复');
    const event = {
      self_id: this.selfId, post_type: 'message', message_type: 'private', sub_type: 'friend',
      message_id: this.nextId(), user_id, font: 0, sender: { user_id, nickname: workspace?.nickname ?? 'ChatTPG', sex: 'unknown', age: 0 },
      message: prompt ? [{ type: 'text', data: { text: prompt } }, ...parts] : parts,
      raw_message: escapeCQ(prompt),
    };
    if (Buffer.byteLength(JSON.stringify(event)) > MAX_BYTES) throw new OneBotError('OneBot 消息过长');
    const queue = [];
    const replyWaitMs = this.config.replyWaitMs ?? 1800;
    const imageWaitMs = Number(this.config.imageWaitMs) || 0;
    let wake, timer, ping, ended = false, failed = false, size = 0, delivered = 0, text = '', images = 0, imageBytes = 0;
    let streaming = false, streamed = false;
    let expectImage = false, announced = false, holding = false, settled = false;
    // Tell the client that an image is on its way, so it can show a generating state.
    const announce = () => { if (!announced) { announced = true; queue.push({status: 'image'}); wake?.(); } };
    const turn = {
      event, sent: false,
      refs: imageAccess && ['localhost','127.0.0.1','[::1]'].includes(new URL(this.config.endpoint).hostname)
        ? {conversation_id, attachments, ...imageAccess} : null,
      stream: (op,delta) => {
        if (ended) return false;
        if (op === 'start' && !streaming) {
          streaming = true;
          streamed = false;
          clearTimeout(timer);
          ping ??= setInterval(() => { if (!ended) { queue.push({}); wake?.(); } }, HOLD_PING_MS);
          return true;
        }
        if (!streaming) return false;
        if (op === 'delta' && typeof delta === 'string' && delta.length) {
          const accepted = turn.deliver([delta],streamed,true);
          streamed = true;
          return accepted;
        }
        if (op === 'end' || op === 'error') {
          streaming = false;
          if (op === 'error') turn.finish(true);
          else {
            if (imageFailed(text.slice(-4000))) settled = true;
            timer = setTimeout(quiet, replyWaitMs);
          }
          return true;
        }
        return false;
      },
      deliver: (items,continuation = false,fragment = false) => {
        if (ended) return false;
        const out = [];
        for (let item of items) {
          if (typeof item === 'string') {
            // Consecutive actions are separated by a blank line.
            if (!continuation) item = (delivered && !out.length ? '\n\n' : out.length ? '\n' : '') + item;
            size += Buffer.byteLength(item);
            text += item;
            // A partial clause such as “如果生成失败…” is not a failure report.
            if (!fragment && imageFailed(item)) settled = true;
          } else {
            if (images >= TURN_IMAGES || imageBytes + item.bytes.length > TURN_IMAGE_BYTES) item = PLACEHOLDER;
            else { images++; imageBytes += item.bytes.length; item = {attachment: this.attachment(item)}; settled = true; }
          }
          out.push(item);
        }
        if (size > MAX_BYTES || queue.length + out.length > 512) { turn.finish(true); return false; }
        queue.push(...out);
        delivered += out.length;
        wake?.();
        // OneBot has no end-of-reply event. Collect consecutive send actions until quiet.
        clearTimeout(timer);
        if (!streaming) timer = setTimeout(quiet, replyWaitMs);
        return true;
      },
      // The bridge plugin reports an accepted image task before the model's text arrives.
      expect: () => {
        if (ended || expectImage || imageWaitMs <= 0) return;
        expectImage = true;
        announce();
        clearTimeout(timer);
        if (!streaming) timer = setTimeout(quiet, replyWaitMs);
      },
      finish: error => {
        if (ended) return;
        ended = true;
        failed = error;
        clearTimeout(timer);
        clearInterval(ping);
        this.pending.delete(user_id);
        // Only a turn that received a reply stays open for images that arrive later,
        // also after a timeout. A turn cancelled before any reply is closed for good.
        if (delivered && (!error || signal.reason?.name === 'TimeoutError')) this.remember(user_id, conversation_id);
        // An unquoted late reply only carries user_id. Retire that identity before a retry.
        if (ephemeral || (error && turn.sent)) this.store.forgetOneBotUser(user_id);
        wake?.();
      },
    };
    // After a quiet period, keep waiting for an announced image. Only the image itself or
    // a failure report settles the turn; the model's own progress text does not.
    const quiet = () => {
      if (ended) return;
      if (!expectImage && imageWaitMs > 0 && imagePending(text.slice(-4000))) expectImage = true;
      if (expectImage && imageWaitMs > 0 && !settled) {
        announce();
        if (!holding) {
          holding = true;
          // Keep proxies from closing an otherwise silent stream.
          ping ??= setInterval(() => { if (!ended) { queue.push({}); wake?.(); } }, HOLD_PING_MS);
        }
        clearTimeout(timer);
        timer = setTimeout(() => turn.finish(false), imageWaitMs);
        return;
      }
      turn.finish(false);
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
