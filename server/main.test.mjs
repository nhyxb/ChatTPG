import test from 'node:test';
import assert from 'node:assert/strict';
import { once } from 'node:events';
import { createHash } from 'node:crypto';
import { mkdtempSync, rmSync } from 'node:fs';
import { join } from 'node:path';
import { tmpdir } from 'node:os';
import { Store } from './store.mjs';
import { makeServer } from './main.mjs';

async function fixture(t) {
  const folder = mkdtempSync(join(tmpdir(),'chattpg-test-'));
  const path = join(folder,'test.db');
  const store = new Store(path);
  const server = makeServer(store,{adminToken:'admin',clientToken:'phone'});
  server.listen(0,'127.0.0.1');
  await once(server,'listening');
  t.after(async () => {
    await new Promise(resolve=>server.close(resolve));
    store.db.close();
    rmSync(folder,{recursive:true,force:true});
  });
  const api = (route,method='GET',data,token='phone') => fetch(`http://127.0.0.1:${server.address().port}/api/${route}`,{
    method,headers:{'X-ChatTPG':'1',Authorization:`Bearer ${token}`},body:Buffer.isBuffer(data)?data:JSON.stringify(data)
  });
  return {api,path};
}

test('administrator access, token redaction and endpoint changes',async t=>{
  const {api} = await fixture(t);
  assert.equal((await api('state','GET',undefined,'invalid')).status,401);
  assert.equal((await api('config')).status,401);
  const config = {type:'WEBSOCKET',endpoint:'wss://example.org/ws',token:'private-key'};
  assert.equal((await api('config','PUT',config)).status,401);
  const saved = await (await api('config','PUT',config,'admin')).json();
  assert.equal(saved.hasToken,true);
  assert.equal(saved.token,undefined);
  assert.equal((await api('config','PUT',{...saved,endpoint:'file:///test'},'admin')).status,400);
  const changed = await (await api('config','PUT',{...saved,endpoint:'wss://example.org/other'},'admin')).json();
  assert.equal(changed.hasToken,false);
});

test('SQLite round trip, stale write rejection, binary restoration and deletion',async t=>{
  const {api,path} = await fixture(t);
  const bytes = Buffer.from([0,1,2,3,255]);
  const id = createHash('sha256').update(bytes).digest('hex');
  const file = `files/${id}`;
  const attachment = {id:'f',kind:'FILE',name:'附件.bin',mimeType:'application/octet-stream',sizeBytes:5,uri:`blob:${id}`,caption:''};
  const message = {id:'m',role:'USER',content:'你好',createdAt:1,attachments:[attachment],status:'DONE',feedback:0,reasoning:'',modelLabel:'',errorMessage:null};
  const conv = {id:'c',title:'会话',updatedAt:1,pinned:false,archived:false,messages:[message]};
  const data = {revision:0,conversations:[conv],settings:{themeMode:'DARK',persona:{nickname:'ABC'}},usage:{'2026-12-26:00000000-0000-0000-0000-000000000000':1}};
  assert.equal((await api('state','PUT',data)).status,422);
  assert.equal((await api(file,'PUT',Buffer.from('oops'))).status,400);
  assert.equal((await api(file,'PUT',bytes)).status,204);
  assert.equal((await api(file,'HEAD')).status,200);
  assert.equal((await api('state','PUT',data)).status,200);
  assert.equal((await api('state','PUT',data)).status,409);
  assert.equal((await api('state?since=1')).status,204);
  const copy = new Store(path);
  try { assert.deepEqual(copy.read(),{...data,revision:1}); } finally { copy.db.close(); }
  assert.deepEqual(Buffer.from(await (await api(file)).arrayBuffer()),bytes);
  assert.equal((await api('state','PUT',{...data,revision:1,settings:{transport:{token:'secret'}}})).status,400);
  assert.equal((await api('state','PUT',{...data,revision:1,conversations:[]})).status,200);
  assert.equal((await api(file)).status,404);
  assert.deepEqual((await (await api('state')).json()).conversations,[]);
});

test('streaming response ends with done and does not create a test conversation',async t=>{
  const {api} = await fixture(t);
  const reply = await api('chat','POST',{conversation_id:'c',message_id:'m',prompt:'hello'});
  const events = (await reply.text()).trim().split('\n').map(line=>JSON.parse(line));
  assert.equal(events.at(-1).done,true);
  assert.match(events[0].delta,/模拟/);
  assert.equal((await (await api('state')).json()).revision,0);
});

test('web client at root and admin WebUI at /admin are served without a token',async t=>{
  const folder = mkdtempSync(join(tmpdir(),'chattpg-test-'));
  const store = new Store(join(folder,'test.db'));
  const server = makeServer(store,{adminToken:'admin',clientToken:'phone'});
  server.listen(0,'127.0.0.1');
  await once(server,'listening');
  t.after(async () => {
    await new Promise(resolve=>server.close(resolve));
    store.db.close();
    rmSync(folder,{recursive:true,force:true});
  });
  const base = `http://127.0.0.1:${server.address().port}`;
  for (const [route, marker] of [
    ['/', '/app.js'], ['/', 'hero-switch'], ['/app.js', 'launchStream'], ['/singularity.js', 'createSingularity'],
    ['/sync.js', 'mergeState'], ['/markdown.js', 'renderMarkdown'],
    ['/style.css', '--user-bubble'], ['/manifest.webmanifest', 'ChatTPG'], ['/icon.svg', '<svg'],
    ['/admin', '/admin/app.js'], ['/admin/', '/admin/app.js'], ['/admin/app.js', '/api/'], ['/admin/style.css', '--accent']
  ]) {
    const res = await fetch(base + route);
    assert.equal(res.status, 200, route);
    const body = await res.text();
    assert.ok(body.includes(marker), `${route} contains ${marker}`);
    assert.match(res.headers.get('content-security-policy'), /default-src 'self'/);
  }
  for (const route of ['/icon-192.png', '/icon-512.png', '/apple-touch-icon.png']) {
    const res = await fetch(base + route);
    assert.equal(res.status, 200, route);
    assert.match(res.headers.get('content-type'), /^image\/png/);
    const bytes = Buffer.from(await res.arrayBuffer());
    assert.ok(bytes.subarray(0, 8).equals(Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a])), `${route} PNG header`);
  }
  assert.equal((await fetch(base + '/api/state', {headers:{'X-ChatTPG':'1'}})).status, 401);
});
