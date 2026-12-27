import { DatabaseSync } from 'node:sqlite';
import { createHash, randomInt } from 'node:crypto';

export function requireValue(condition, message, status = 400) {
  if (!condition) throw Object.assign(new Error(message), { status });
}

const string = value => typeof value === 'string';
const object = value => value && typeof value === 'object' && !Array.isArray(value);
const list = xs => Array.isArray(xs) && xs.every(object);
const unique = xs => list(xs) && xs.every(x => string(x.id) && x.id.length > 0)
  && new Set(xs.map(x => x.id)).size === xs.length;
const flag = x => typeof x === 'boolean';
const integer = x => Number.isSafeInteger(x) && x >= 0;
const hash = bytes => createHash('sha256').update(bytes).digest('hex');

function validateSettings(s) {
  if (s === null) return;
  requireValue(object(s) && !('transport' in s), '设置中不得包含连接信息');
  const fields = {
    themeMode: v => ['DARK','LIGHT','SYSTEM'].includes(v),
    fontScale: Number.isFinite, selectedModel: string, voiceName: string,
    voiceSpeed: Number.isFinite, voicePitch: Number.isFinite,
    persona: v => object(v) && Object.entries(v).every(([k, x]) =>
      ['nickname','occupation','personality','customInstructions'].includes(k) ? string(x)
        : ['enableMemory','referenceHistory'].includes(k) && flag(x))
  };
  const switches = ['enterToSend','hapticFeedback','autoScrollStream','showReasoning',
    'notificationsEnabled','soundEnabled','vibrateEnabled','autoSpeakReplies',
    'wellBeingReminder','trainingOptOut','improveModel'];
  for (const [k,v] of Object.entries(s)) {
    requireValue(Object.hasOwn(fields,k) ? fields[k](v) : switches.includes(k) && flag(v), '设置字段无效');
  }
}

export class Store {
  constructor(path) {
    this.db = new DatabaseSync(path);
    this.db.exec(`PRAGMA journal_mode=WAL;
      CREATE TABLE IF NOT EXISTS workspace(id INTEGER PRIMARY KEY, revision INTEGER, state TEXT);
      INSERT OR IGNORE INTO workspace VALUES(1, 0, '{"conversations":[],"settings":null,"usage":{}}');
      CREATE TABLE IF NOT EXISTS config(id INTEGER PRIMARY KEY, data TEXT);
      CREATE TABLE IF NOT EXISTS onebot_sessions(chat TEXT PRIMARY KEY, uid INTEGER UNIQUE);
      CREATE TABLE IF NOT EXISTS chat_results(chat TEXT, message TEXT, result TEXT, expires INTEGER,
        PRIMARY KEY(chat, message));
      CREATE TABLE IF NOT EXISTS image_refs(name TEXT PRIMARY KEY, blob TEXT NOT NULL);
      CREATE TABLE IF NOT EXISTS blobs(id TEXT PRIMARY KEY, content BLOB, uploaded INTEGER);`);
  }
  // Results can arrive before the phone's first sync. Never recreate deleted chats.
  saveResult(chat, message, result) {
    this.db.prepare('DELETE FROM chat_results WHERE expires <= ?').run(Date.now());
    this.db.prepare('INSERT OR REPLACE INTO chat_results VALUES(?,?,?,?)')
      .run(chat, message, JSON.stringify(result), Date.now() + 86400000);
  }
  result(chat, message) {
    const row = this.db.prepare('SELECT result FROM chat_results WHERE chat=? AND message=? AND expires > ?')
      .get(chat, message, Date.now());
    return row && JSON.parse(row.result);
  }
  discardResult(chat, message) {
    this.db.prepare('DELETE FROM chat_results WHERE chat=? AND message=?').run(chat, message);
  }
  config() {
    const row = this.db.prepare('SELECT data FROM config WHERE id=1').get();
    return row ? JSON.parse(row.data) : {type:'MOCK', endpoint:'', token:'', model:'', timeoutSeconds:90};
  }
  publicConfig() {
    const {token, ...config} = this.config();
    return {...config, hasToken: Boolean(token)};
  }
  configure({type, endpoint = '', token, model = '', timeoutSeconds = 90, selfId = '10001', replyWaitMs = 1800, imageWaitMs = 0}) {
    requireValue(['MOCK','WEBSOCKET','WEBHOOK','HTTP_LONG_POLL','ASTRBOT','ONEBOT_V11'].includes(type), '未知协议');
    requireValue(string(endpoint) && string(model) && integer(timeoutSeconds) && timeoutSeconds >= 5 && timeoutSeconds <= 300, '超时范围为 5 到 300 秒');
    if (type === 'MOCK') endpoint = '';
    else {
      const url = URL.parse(endpoint);
      const protocols = ['WEBSOCKET','ONEBOT_V11'].includes(type) ? ['ws:','wss:'] : ['http:','https:'];
      requireValue(url && protocols.includes(url.protocol) && !url.username && !url.password && !url.hash, '请检查上游地址及协议');
      if (type === 'ONEBOT_V11') {
        requireValue(!url.search, 'OneBot 地址不能包含查询参数，请在密钥栏填写令牌');
        requireValue((string(selfId) || integer(selfId)) && /^[1-9]\d{0,11}$/.test(String(selfId)), '虚拟机器人 ID 应为 1 到 12 位正整数');
        requireValue(integer(replyWaitMs) && replyWaitMs >= 200 && replyWaitMs <= 30000 &&
          replyWaitMs < timeoutSeconds * 1000, '分段等待应为 200 到 30000 毫秒且小于总超时');
        requireValue(integer(imageWaitMs) && (imageWaitMs === 0 || imageWaitMs >= 1000 && imageWaitMs <= 300000 &&
          imageWaitMs < timeoutSeconds * 1000), '生图等待应为 0 或 1000 到 300000 毫秒且小于总超时');
      }
    }
    const old = this.config();
    if (token === undefined) token = old.type === type && old.endpoint === endpoint ? old.token : '';
    requireValue(string(token) && !/[\r\n]/.test(token), '密钥格式错误');
    const config = {type, endpoint, token: type === 'MOCK' ? '' : token, model, timeoutSeconds};
    if (type === 'ONEBOT_V11') {
      requireValue(/^[\x21-\x7e]*$/.test(token), 'OneBot 密钥不能包含空格或非 ASCII 字符');
      Object.assign(config, {selfId: String(selfId), replyWaitMs, imageWaitMs, model: ''});
    }
    const data = JSON.stringify(config);
    this.db.prepare('INSERT OR REPLACE INTO config VALUES(1, ?)').run(data);
    return this.publicConfig();
  }
  // Use virtual senders outside the normal QQ range. Never let an HTTP caller choose a sender ID.
  oneBotUser(conversationId, memoryOff = false) {
    const chat = (memoryOff ? 'off:' : '') + hash(conversationId);
    const row = this.db.prepare('SELECT uid FROM onebot_sessions WHERE chat=?').get(chat);
    if (row) return row.uid;
    const uid = randomInt(100000000000000, 300000000000000);
    this.db.prepare('INSERT INTO onebot_sessions VALUES(?,?)').run(chat, uid);
    return uid;
  }
  forgetOneBotUser(uid) {
    this.db.prepare('DELETE FROM onebot_sessions WHERE uid=?').run(uid);
  }
  revision() { return this.db.prepare('SELECT revision FROM workspace WHERE id=1').get().revision; }
  read() {
    const {revision, state} = this.db.prepare('SELECT revision,state FROM workspace WHERE id=1').get();
    return {revision, ...JSON.parse(state)};
  }
  save({revision, conversations, settings, usage = {}}) {
    requireValue(integer(revision) && revision === this.revision(), '数据已更新，请刷新后重试', 409);
    validateSettings(settings);
    requireValue(object(usage) && Object.entries(usage).every(([k,v]) => /^\d{4}-\d{2}-\d{2}:[a-f0-9-]{36}$/.test(k) && integer(v) && v <= 2147483647), '用量无效');
    requireValue(unique(conversations), '会话列表无效');
    const refs = new Set();
    for (const c of conversations) {
      requireValue(string(c.title) && integer(c.updatedAt) && flag(c.archived) && flag(c.pinned) && unique(c.messages), '会话格式错误');
      for (const m of c.messages) {
        requireValue(['USER','ASSISTANT'].includes(m.role) && string(m.content) && integer(m.createdAt)
          && ['DONE','ERROR','STOPPED'].includes(m.status) && list(m.attachments)
          && [m.reasoning,m.modelLabel,m.errorMessage].every(x => x == null || string(x))
          && (m.feedback === undefined || [-1,0,1].includes(m.feedback)), '消息格式错误');
        for (const a of m.attachments) {
          requireValue([a.id,a.name,a.uri,a.mimeType,a.caption].every(string) && ['IMAGE','FILE'].includes(a.kind)
            && integer(a.sizeBytes) && (a.uri === 'missing' || /^blob:[a-f0-9]{64}$/.test(a.uri)), '附件格式错误');
          if (a.uri !== 'missing') refs.add(a.uri.slice(5));
        }
      }
    }
    for (const id of refs) requireValue(this.hasBlob(id), '请先上传附件', 422);
    const state = JSON.stringify({conversations, settings, usage});
    this.db.exec('BEGIN IMMEDIATE');
    try {
      const result = this.db.prepare('UPDATE workspace SET revision=revision+1, state=? WHERE id=1 AND revision=?').run(state,revision);
      requireValue(result.changes === 1, '数据已更新，请刷新后重试', 409);
      for (const {chat,message} of this.db.prepare('SELECT chat,message FROM chat_results').all()) {
        const c = conversations.find(c => c.id === chat);
        if (c?.messages.some(m => m.id === message && m.role === 'ASSISTANT')) this.discardResult(chat,message);
      }
      // Keep uncommitted uploads for one day. Remove formerly referenced files on deletion.
      this.db.prepare(`DELETE FROM blobs WHERE uploaded < ? AND id NOT IN (SELECT blob FROM image_refs) AND id NOT IN (SELECT value FROM json_each(?))`)
        .run(Date.now() - 86400000, JSON.stringify([...refs]));
      this.db.prepare('UPDATE blobs SET uploaded=0 WHERE id IN (SELECT value FROM json_each(?))').run(JSON.stringify([...refs]));
      this.db.exec('COMMIT');
    } catch (e) { this.db.exec('ROLLBACK'); throw e; }
    return {revision: revision + 1};
  }
  // A reply the upstream delivers after its stream ended, such as a generated image,
  // joins the shared state directly so every client receives it on the next sync.
  appendMessage(conversationId, message) {
    const state = this.read();
    const index = state.conversations.findIndex(c => c.id === conversationId);
    if (index < 0) return false;
    const conversations = state.conversations.slice();
    const chat = conversations[index];
    conversations[index] = {...chat, messages: [...chat.messages, message], updatedAt: message.createdAt};
    this.save({...state, conversations});
    return true;
  }
  imageRefs() {
    return this.db.prepare('SELECT name,blob FROM image_refs ORDER BY name').all();
  }
  saveImageRef(name, blob) {
    this.db.prepare('INSERT OR IGNORE INTO image_refs VALUES(?,?)').run(name,blob);
  }
  forgetImageRef(name) {
    return this.db.prepare('DELETE FROM image_refs WHERE name=?').run(name).changes;
  }
  imageChunk(id, offset, length) {
    return this.db.prepare('SELECT substr(content,?,?) AS bytes FROM blobs WHERE id=?')
      .get(offset + 1,length,id)?.bytes;
  }
  hasBlob(id) { return Boolean(this.db.prepare('SELECT 1 FROM blobs WHERE id=?').get(id)); }
  blobSize(id) { return this.db.prepare('SELECT length(content) AS size FROM blobs WHERE id=?').get(id)?.size; }
  blob(id) { return this.db.prepare('SELECT content FROM blobs WHERE id=?').get(id)?.content; }
  putBlob(id, bytes) {
    requireValue(hash(bytes) === id, '附件摘要不匹配');
    this.db.prepare('INSERT OR IGNORE INTO blobs VALUES(?,?,?)').run(id, bytes, Date.now());
  }
}
