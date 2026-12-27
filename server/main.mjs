import { createHash } from 'node:crypto';
import { createServer } from 'node:http';
import { mkdirSync, readFileSync } from 'node:fs';
import { fileURLToPath, pathToFileURL } from 'node:url';
import { join } from 'node:path';
import { once } from 'node:events';
import { Store, requireValue } from './store.mjs';
import { complete } from './upstream.mjs';
import { OneBot, OneBotError } from './onebot.mjs';

const MB = 1024 * 1024;
const assets = new Map([['/', ['index.html','text/html']], ['/app.js',['app.js','text/javascript']], ['/style.css',['style.css','text/css']]]);
const loopback = ['127.0.0.1','localhost','::1','[::1]'];

async function read(req, limit, binary = false) {
  const chunks = [];
  let size = 0;
  for await (const chunk of req) {
    size += chunk.length;
    requireValue(size <= limit, `请求超过 ${limit/MB} MiB`, 413);
    chunks.push(chunk);
  }
  const bytes = Buffer.concat(chunks);
  if (binary) return bytes;
  let data;
  try { data = JSON.parse(bytes); } catch { requireValue(false, 'JSON 解析失败'); }
  requireValue(data && typeof data === 'object' && !Array.isArray(data), '需要 JSON 对象');
  return data;
}

async function chat(store, req, res, getOneBot, memoryUser) {
  const input = await read(req, 8*MB);
  const {conversation_id, message_id, prompt, model = '', system_instruction = '', history = [], attachments = []} = input;
  requireValue([conversation_id,message_id,prompt,model,system_instruction].every(x => typeof x === 'string')
    && conversation_id && message_id && Array.isArray(history) && Array.isArray(attachments)
    && (prompt.trim() || attachments.length), '缺少消息参数');
  const config = store.config();
  let workspace;
  if (memoryUser && config.type === 'ONEBOT_V11') {
    const {enable_memory = false, reference_history = true} = input;
    requireValue(typeof enable_memory === 'boolean' && typeof reference_history === 'boolean', '记忆选项无效');
    workspace = {nickname: enable_memory ? memoryUser : 'ChatTPG', memory: enable_memory, history: reference_history};
  }
  const abort = new AbortController();
  res.once('close', () => abort.abort());
  res.writeHead(200, {'Content-Type':'application/x-ndjson; charset=utf-8', 'X-Accel-Buffering':'no'});
  res.flushHeaders();
  try {
    const stream = complete(config, {conversation_id,message_id,prompt,model,system_instruction,history,attachments,workspace}, abort.signal, getOneBot());
    let received = false;
    // Text arrives as strings; OneBot also yields images, status hints and keepalive objects.
    for await (const item of stream) {
      if (abort.signal.aborted) return;
      const event = typeof item === 'string' ? (item ? {delta: item} : null) : item;
      if (!event) continue;
      received = true;
      if (!res.write(JSON.stringify(event)+'\n')) await once(res,'drain',{signal:abort.signal});
    }
    res.end(JSON.stringify(received ? {done:true} : {error:'上游未返回文本'})+'\n');
  } catch (err) {
    if (!abort.signal.aborted) {
      const status = err.message?.match(/HTTP [1-5]\d\d/)?.[0];
      const error = err instanceof OneBotError ? err.message
        : config.type === 'ONEBOT_V11' && err.name === 'TimeoutError' ? '等待 OneBot 回复超时，请检查 AstrBot 唤醒前缀与白名单'
        : status ? `上游返回 ${status}` : '上游连接中断、超时或响应无效，请检查服务端接入设置';
      res.end(JSON.stringify({error})+'\n');
    }
  }
}

export function makeServer(store, {clientToken = '', adminToken = '', memoryUser = ''} = {}) {
  requireValue(!memoryUser || /^tpg_[a-z0-9]{12,48}$/.test(memoryUser), '记忆工作区标识无效');
  requireValue((!clientToken && !adminToken) || (clientToken && adminToken && adminToken !== clientToken), '请同时配置不同的客户端令牌与管理令牌');
  let onebot;
  function updateUpstream() {
    const config = store.config();
    if (onebot && config.type === 'ONEBOT_V11' && ['endpoint','token','selfId'].every(k => config[k] === onebot.config[k])) {
      onebot.config = config;
      return;
    }
    onebot?.close();
    onebot = config.type === 'ONEBOT_V11' ? new OneBot(config, store) : undefined;
  }
  const publicConfig = () => ({...store.publicConfig(), oneBotStatus: onebot?.state});
  const server = createServer(async (req,res) => {
    res.setHeader('Cache-Control','no-store');
    res.setHeader('X-Content-Type-Options','nosniff');
    res.setHeader('Content-Security-Policy',"default-src 'self'; img-src 'self' blob:; frame-ancestors 'none'; base-uri 'none'; form-action 'self'");
    const json = (data,status=200) => {
      res.writeHead(status, {'Content-Type':'application/json; charset=utf-8'});
      res.end(JSON.stringify(data));
    };
    try {
      const {pathname:path, searchParams} = new URL(req.url,'http://localhost');
      const method = req.method;
      if (!adminToken) {
        const host = URL.parse('http://' + req.headers.host)?.hostname;
        requireValue(loopback.includes(host) && loopback.includes(req.socket.remoteAddress), '无令牌时仅允许本机访问', 403);
      }
      if (method === 'GET' && assets.has(path)) {
        const [name,type] = assets.get(path);
        const page = readFileSync(new URL(`./web/${name}`,import.meta.url));
        res.writeHead(200, {'Content-Type':`${type}; charset=utf-8`});
        return res.end(page);
      }
      // A custom header precludes cross-origin form submissions. No CORS opt-in.
      requireValue(req.headers['x-chattpg'] === '1', '缺少客户端标识', 403);
      const admin = !adminToken || req.headers.authorization === `Bearer ${adminToken}`;
      requireValue(admin || (path !== '/api/config' && req.headers.authorization === `Bearer ${clientToken}`), '请输入有效令牌', 401);
      if (path === '/api/config') {
        if (method === 'GET') return json(publicConfig());
        if (method === 'PUT') {
          store.configure(await read(req,MB));
          updateUpstream();
          return json(publicConfig());
        }
      }
      if (path === '/api/state') {
        if (method === 'GET') {
          if (searchParams.get('since') === String(store.revision())) return res.writeHead(204).end();
          return json(store.read());
        }
        if (method === 'PUT') return json(store.save(await read(req,64*MB)));
      }
      if (method === 'POST' && path === '/api/chat') return await chat(store,req,res,() => onebot,memoryUser);
      if (method === 'POST' && path === '/api/files') {
        const bytes = await read(req,64*MB,true);
        const id = createHash('sha256').update(bytes).digest('hex');
        store.putBlob(id,bytes);
        return json({uri:'blob:'+id});
      }
      const blob = /^\/api\/files\/([0-9a-f]{64})$/.exec(path)?.[1];
      if (blob) {
        if (method === 'PUT') {
          store.putBlob(blob, await read(req,64*MB,true));
          return res.writeHead(204).end();
        }
        requireValue(store.hasBlob(blob),'附件不存在',404);
        if (method === 'HEAD') return res.writeHead(200).end();
        if (method === 'GET') {
          res.writeHead(200, {'Content-Type':'application/octet-stream','Content-Disposition':'attachment'});
          return res.end(store.blob(blob));
        }
      }
      json({error:'接口不存在'},404);
    } catch (err) {
      if (res.headersSent || res.destroyed) return res.end();
      if (!err.status) console.error('Request failed',err.code ?? err.name);
      json({error:err.status ? err.message : '服务端处理失败'},err.status || 500);
    }
  });
  server.on('listening', updateUpstream);
  server.on('close', () => onebot?.close());
  return server;
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  const {HOST:host='127.0.0.1', PORT:port='8787', CHATTPG_CLIENT_TOKEN:clientToken, CHATTPG_ADMIN_TOKEN:adminToken} = process.env;
  requireValue(loopback.includes(host) || (clientToken && adminToken), '对外监听必须设置 CHATTPG_CLIENT_TOKEN 和 CHATTPG_ADMIN_TOKEN');
  const dir = process.env.CHATTPG_DATA || fileURLToPath(new URL('./data/',import.meta.url));
  mkdirSync(dir,{recursive:true,mode:0o700});
  const store = new Store(join(dir,'chattpg.sqlite'));
  makeServer(store,{clientToken,adminToken,memoryUser:process.env.CHATTPG_MEMORY_USER}).listen(Number(port),host, () => console.log(`ChatTPG http://${host}:${port}`));
}
