import assert from 'node:assert/strict';
import test from 'node:test';
import { once, on } from 'node:events';
import { setTimeout as delay } from 'node:timers/promises';
import { createHash } from 'node:crypto';
import { WebSocketServer } from 'ws';
import { makeServer } from './main.mjs';
import { Store } from './store.mjs';
import { OneBot, imagePending } from './onebot.mjs';
import { complete } from './upstream.mjs';

const options = {type:'ONEBOT_V11', selfId:'17991', token:'fixture-secret', timeoutSeconds:5, replyWaitMs:200};
const png = Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=','base64');
const pngSha = createHash('sha256').update(png).digest('hex');
const request = (id, prompt='你好 [CQ:at,qq=all] &') => ({
  conversation_id:id, message_id:'message-'+id, prompt, history:[{content:'private-history'}],
  model:'unused-model', system_instruction:'private-persona', attachments:[],
});

async function setup(t, memoryUser = '') {
  const store = new Store(':memory:');
  const ws = new WebSocketServer({host:'127.0.0.1', port:0, path:'/ws'});
  await once(ws,'listening');
  const connections = on(ws,'connection');
  const config = {...options,endpoint:'ws://127.0.0.1:'+ws.address().port+'/ws'};
  async function connect() {
    const {value:[socket,req]} = await connections.next();
    const frames = on(socket,'message');
    const read = async () => JSON.parse((await frames.next()).value[0]);
    const send = (action,params={},echo='request') => socket.send(JSON.stringify({action,params,echo}));
    const lifecycle = await read();
    assert.equal(lifecycle.meta_event_type,'lifecycle');
    assert.equal(lifecycle.sub_type,'connect');
    assert.equal(lifecycle.self_id,17991);
    return {socket,read,send,headers:req.headers};
  }
  const server = makeServer(store,{adminToken:'admin',clientToken:'client',memoryUser});
  server.listen(0,'127.0.0.1');
  await once(server,'listening');
  const api = (route,body,token='admin',signal) => fetch('http://127.0.0.1:'+server.address().port+'/api/'+route,{
    method:body ? ['chat','chat/cancel'].includes(route) ? 'POST' : 'PUT' : 'GET',
    headers:{'X-ChatTPG':'1',Authorization:'Bearer '+token},body:JSON.stringify(body),signal
  });
  const chat = async (id,signal) => {
    const res = await api('chat',request(id),'client',signal);
    return (await res.text()).trim().split('\n').map(line=>JSON.parse(line));
  };
  t.after(async () => {
    server.closeAllConnections();
    await new Promise(resolve=>server.close(resolve));
    connections.return();
    for (const client of ws.clients) client.terminate();
    ws.close();
    store.db.close();
  });
  return {config,store,api,chat,connect,url:'http://127.0.0.1:'+server.address().port+'/api'};
}

test('OneBot config is admin only, validates transport and rotates credentials on endpoint change', {timeout:6000}, async t=>{
  const {api,config,connect} = await setup(t);
  assert.equal((await api('config',config,'client')).status,401);
  for (const invalid of [{endpoint:'https://wrong.invalid/ws'},{endpoint:config.endpoint+'?token=bad'},
    {selfId:'0'},{selfId:'a1'},{replyWaitMs:100},{replyWaitMs:5000},{token:'bad key'}]) {
    assert.equal((await api('config',{...config,...invalid})).status,400);
  }
  const saved = await (await api('config',config)).json();
  assert.equal(saved.hasToken,true);
  assert.equal(saved.token,undefined);
  const {socket,headers} = await connect();
  assert.equal(headers['x-client-role'],'Universal');
  assert.equal(headers['x-self-id'],'17991');
  assert.equal(headers.authorization,'Bearer fixture-secret');
  assert.equal(headers['x-api-key'],undefined);
  assert.equal((await (await api('config')).json()).oneBotStatus,'online');
  const disconnected = once(socket,'close');
  const changed = await (await api('config',{...saved,endpoint:config.endpoint+'/other'})).json();
  assert.equal(changed.hasToken,false);
  await disconnected;
  await api('config',{type:'MOCK'});
  assert.equal((await (await api('config')).json()).oneBotStatus,undefined);
});

test('OneBot memory alias shares preferences but keeps chats and opt-out histories separate', {timeout:7000}, async t=>{
  const alias = 'tpg_123456789abc';
  const {api,config,connect} = await setup(t,alias);
  await api('config',config);
  const {send,read} = await connect();
  async function turn(id,enabled,history=true) {
    const response = api('chat',{...request(id),enable_memory:enabled,reference_history:history},'client');
    const event = await read();
    assert.equal(event.sender.nickname,enabled ? alias : 'ChatTPG');
    send('send_private_msg',{user_id:event.user_id,message:'ok'});
    await read();
    assert.match(await (await response).text(),/done/);
    return event.user_id;
  }
  const a = await turn('a',true);
  assert.notEqual(a,await turn('b',true));
  assert.notEqual(a,await turn('a',false));
  assert.equal(a,await turn('a',true));
  assert.notEqual(await turn('a',true,false),await turn('a',true,false));
});

test('OneBot /api/chat preserves session identity and streams isolated private replies with echo', {timeout:7000}, async t=>{
  const {api,config,chat,connect} = await setup(t);
  await api('config',config);
  const {send,read,socket} = await connect();
  socket.send('{');
  assert.equal((await read()).retcode,1400);
  const echo = {seq:3};
  send('get_login_info',{},echo);
  assert.deepEqual(await read(),{status:'ok',retcode:0,data:{user_id:17991,nickname:'ChatTPG'},echo});
  const a = chat('a');
  const first = await read();
  assert.equal(first.post_type,'message');
  assert.equal(first.message_type,'private');
  assert.equal(first.sub_type,'friend');
  assert.equal(first.sender.user_id,first.user_id);
  assert.ok(Number.isSafeInteger(first.user_id));
  assert.deepEqual(first.message,[{type:'text',data:{text:request('a').prompt}}]);
  assert.equal(first.raw_message,'你好 &#91;CQ:at,qq=all&#93; &amp;');
  assert.doesNotMatch(JSON.stringify(first),/private-persona|unused-model|private-history/);
  const b = chat('b');
  const second = await read();
  assert.notEqual(first.user_id,second.user_id);
  assert.notEqual(first.message_id,second.message_id);
  assert.match((await chat('a'))[0].error,/此会话/);
  send('send_msg',{user_id:second.user_id,message_type:'private',message:'B &#91;ok&#93;'});
  assert.ok(Number.isInteger((await read()).data.message_id));
  send('send_private_msg',{user_id:String(first.user_id),message:[
    {type:'reply',data:{id:String(first.message_id)}},{type:'text',data:{text:'A'}},{type:'text',data:{text:'1'}}
  ]},0);
  assert.equal((await read()).echo,0);
  send('send_private_msg',{user_id:first.user_id,message:'A2'});
  assert.equal((await read()).status,'ok');
  assert.deepEqual(await a,[{delta:'A1'},{delta:'\n\nA2'},{done:true}]);
  assert.deepEqual(await b,[{delta:'B [ok]'},{done:true}]);
  const next = chat('a');
  const third = await read();
  assert.equal(third.user_id,first.user_id);
  send('send_msg',{user_id:third.user_id,message:'[CQ:reply,id='+first.message_id+']旧消息'});
  assert.equal((await read()).status,'failed');
  send('send_group_msg',{group_id:123,message:'unrelated'});
  assert.equal((await read()).retcode,1404);
  send('send_msg',{user_id:third.user_id,message_type:'group',message:'unrelated'});
  assert.equal((await read()).status,'failed');
  send('.handle_quick_operation',{context:third,operation:{reply:'第三条'}});
  assert.equal((await read()).status,'ok');
  assert.deepEqual(await next,[{delta:'第三条'},{done:true}]);
  assert.equal((await (await api('state')).json()).revision,0);
});

test('disconnect before first reply preserves text and image until sync, explicit stop discards', {timeout:6000}, async t=>{
  const {api,config,connect,store} = await setup(t);
  await api('config',config);
  const {send,read} = await connect();
  const turn = {...request('phone'),resumable:true};
  const result = 'chat/result?conversation_id=phone&message_id=message-phone';
  const controller = new AbortController();
  const response = await api('chat',turn,'client',controller.signal);
  const {user_id} = await read();
  controller.abort();
  await response.text().catch(()=>{});
  await delay(60);
  assert.equal((await api(result,undefined,'client')).status,202);
  assert.equal((await api('chat',turn,'client')).status,409);
  send('send_private_msg',{user_id,message:'第一段'});
  assert.equal((await read()).status,'ok');
  send('send_private_msg',{user_id,message:'第二段[CQ:image,file=base64://'+png.toString('base64')+']'});
  assert.equal((await read()).status,'ok');
  await delay(350);
  assert.equal((await api(result,undefined,'bad')).status,401);
  assert.equal((await api(result.replace('id=phone','id=other'))).status,404);
  const reply = await (await api(result,undefined,'client')).json();
  assert.equal(reply.content,'第一段\n\n第二段');
  assert.equal(reply.attachments[0].uri,'blob:'+pngSha);
  assert.deepEqual(await (await api(result)).json(),reply);
  assert.equal((await api('chat',turn,'client')).status,409);
  assert.equal(store.revision(),0);
  const message = {...reply,id:turn.message_id,role:'ASSISTANT',createdAt:2,status:'DONE'};
  const chat = {id:'phone',title:'test',archived:false,pinned:false,updatedAt:2,messages:[message]};
  store.save({...store.read(),conversations:[chat]});
  assert.equal((await api(result)).status,404);
  const next = {...request('stopped'),resumable:true};
  const stream = await api('chat',next,'client');
  const event = await read();
  assert.equal((await api('chat/cancel',next,'client')).status,204);
  await stream.text();
  send('send_private_msg',{user_id:event.user_id,message:'late'});
  assert.equal((await read()).retcode,1404);
  assert.equal((await api('chat/result?conversation_id=stopped&message_id=message-stopped')).status,404);
});

test('image references bind to a live turn, survive deletion by alias and respect switches', {timeout:8000}, async t=>{
  const {api,config,connect,store} = await setup(t);
  await api('config',config);
  const {send,read} = await connect();
  const large = Buffer.concat([png,Buffer.alloc(400000)]);
  const id = createHash('sha256').update(large).digest('hex');
  store.putBlob(id,large);
  store.putBlob(pngSha,png);
  const attachment = {id:'file1',kind:'IMAGE',name:'input.png',mimeType:'image/png',sizeBytes:large.length,uri:'blob:'+id,caption:''};
  const message = {id:'old',role:'USER',createdAt:1,status:'DONE',content:'立绘',attachments:[attachment]};
  const chat = {id:'a',title:'a',archived:false,pinned:false,updatedAt:1,messages:[message]};
  store.save({...store.read(),conversations:[chat]});
  async function start(id, opts={}) {
    const stream = api('chat',{...request(id,'保存参考图 龙龙'),enable_memory:true,...opts},'client');
    const {user_id,message_id} = await read();
    return {
      call:async(op,params={})=>{
        send('chattpg_image',{user_id,message_id,op,...params});
        return await read();
      },
      end:async()=>{
        send('send_private_msg',{user_id,message:'ok'});
        await read();
        await (await stream).text();
      }
    };
  }
  const a = await start('a',{attachments:[{uri:'blob:'+pngSha,name:'current.png'}]});
  assert.equal((await a.call('list',{message_id:-1})).retcode,1404);
  const list = (await a.call('list')).data.images;
  assert.deepEqual(list.map(i=>i.role),['CURRENT','USER']);
  assert.equal(list[1].text,'立绘');
  const ref = list[1].id;
  const get = async offset=>Buffer.from((await a.call('get',{ref,offset})).data.data,'base64');
  const first = await get(0);
  assert.deepEqual(Buffer.concat([first,await get(first.length)]),large);
  assert.equal((await a.call('save',{ref,name:'龙龙'})).data.saved,'@龙龙');
  assert.ok((await a.call('forget',{name:'龙龙'})).data.error);
  assert.ok((await a.call('save',{ref:list[0].id,name:'龙龙'})).data.error);
  await a.end();
  assert.equal((await a.call('list')).retcode,1404);
  const off = await start('a',{enable_memory:false,reference_history:false});
  assert.equal((await off.call('list')).data.total,0);
  assert.ok((await off.call('get',{ref:'@龙龙'})).data.error);
  await off.end();
  store.save({...store.read(),conversations:[]});
  assert.ok(store.hasBlob(id));
  const b = await start('b',{prompt:'删除参考图 龙龙'});
  assert.ok((await b.call('get',{ref})).data.error);
  assert.equal((await b.call('get',{ref:'@龙龙'})).data.digest,id);
  assert.equal((await b.call('forget',{name:'龙龙'})).data.removed,'龙龙');
  await b.end();
  store.save(store.read());
  assert.equal(store.hasBlob(id),false);
});

test('the bridge can stop and resume with the same stored sender and changed timings', {timeout:7000}, async t=>{
  const {config,api,connect,chat} = await setup(t);
  await api('config',config);
  const first = await connect();
  const a = chat('restored');
  const original = await first.read();
  first.send('send_msg',{user_id:original.user_id,message:'ok'});
  assert.equal((await a).at(-1).done,true);
  await api('config',{type:'MOCK'});
  await api('config',config);
  const second = await connect();
  const saved = await (await api('config',{...config,token:undefined,replyWaitMs:300})).json();
  assert.equal(saved.hasToken,true);
  const b = chat('restored');
  const restored = await second.read();
  assert.equal(restored.user_id,original.user_id);
  second.send('send_private_msg',{user_id:restored.user_id,message:'[CQ:image,file=file:///sensitive]'});
  assert.deepEqual(await b,[{delta:'[非文本消息]'},{done:true}]);
});

test('abort, timeout and stale responses are isolated, while other conversations remain usable', {timeout:6500}, async t=>{
  const {config,store,connect} = await setup(t);
  const bot = new OneBot(config,store);
  t.after(()=>bot.close());
  const {read,send} = await connect();
  const stop = new AbortController();
  const old = Array.fromAsync(complete(config,request('x'),stop.signal,bot));
  const sent = await read();
  stop.abort();
  await assert.rejects(old,{name:'AbortError'});
  assert.equal(bot.pending.size,0);
  const retry = Array.fromAsync(complete(config,request('x'),undefined,bot));
  const fresh = await read();
  assert.notEqual(sent.user_id,fresh.user_id);
  send('send_msg',{user_id:sent.user_id,message:'late'});
  assert.equal((await read()).retcode,1404);
  send('send_msg',{user_id:fresh.user_id,message:'new'});
  assert.equal((await read()).status,'ok');
  assert.deepEqual(await retry,['new']);
  await assert.rejects(Array.fromAsync(complete({...config,timeoutSeconds:0.08},request('x'),undefined,bot)),{name:'TimeoutError'});
  assert.equal(bot.pending.size,0);
  await assert.rejects(Array.fromAsync(complete(config,request('x',''),undefined,bot)),/需要文字/);
});

test('disconnect fails the pending chat and reconnects without replay', {timeout:7500},async t=>{
  const {api,config,chat,connect} = await setup(t);
  await api('config',config);
  const first = await connect();
  const lost = chat('a');
  await first.read();
  first.socket.terminate();
  const failure = await lost;
  assert.match(failure[0].error,/连接中断/);
  assert.doesNotMatch(failure[0].error,/fixture-secret|127.0.0.1/);
  const next = await connect();
  await delay(30);
  next.send('get_status');
  assert.equal((await next.read()).data.online,true);
  const live = chat('b');
  const event = await next.read();
  next.send('send_msg',{user_id:event.user_id,message:'ok'});
  assert.deepEqual(await live,[{delta:'ok'},{done:true}]);
});

test('OneBot reads stored documents and serves images only during the turn', {timeout:8000}, async t=>{
  const {api,config,connect,store} = await setup(t);
  await api('config',config);
  const {read,send} = await connect();
  const {createHash} = await import('node:crypto');
  function put(name,bytes) {
    const id = createHash('sha256').update(bytes).digest('hex');
    store.putBlob(id,bytes);
    return {name,uri:'blob:'+id};
  }
  const png = Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=','base64');
  const doc = put('code.txt',Buffer.from('文件标记 572'));
  const image = put('x.png',png);
  const turn = async (attachments, prompt='') => (await api('chat',{...request('media',prompt),attachments},'client')).text();
  assert.match(await turn([{...doc,uri:'missing'}]),/重新选择/);
  assert.match(await turn([{...doc,name:'bad.pdf'}]),/无法提取/);
  assert.match(await turn(Array(9).fill(doc)),/最多/);
  for (const [attachments, prompt] of [[[image], ''], [[image,image], '  '], [[image], '看看这个']]) {
    const reply = turn(attachments, prompt);
    const incoming = await read();
    assert.equal(incoming.raw_message, prompt.trim());
    const parts = [...incoming.message];
    if (prompt.trim()) assert.deepEqual(parts.shift(), {type:'text',data:{text:prompt}});
    assert.deepEqual(parts.map(part=>part.type), attachments.map(()=>'image'));
    send('send_private_msg',{user_id:incoming.user_id,message:'received'});
    assert.equal((await read()).status,'ok');
    assert.match(await reply,/received/);
  }
  const result = turn([image,doc]);
  const event = await read();
  assert.match(event.message[0].data.text,/^请概括所附内容/);
  assert.match(event.message[0].data.text,/文件标记 572/);
  const {url} = event.message[1].data;
  assert.equal(new URL(url).hostname,'127.0.0.1');
  assert.equal((await fetch(new URL('/unknown',url))).status,404);
  assert.deepEqual(Buffer.from(await (await fetch(url)).arrayBuffer()),png);
  send('send_private_msg',{user_id:event.user_id,message:'received'});
  assert.match(await result,/received/);
  await assert.rejects(fetch(url));
});

test('reply images are stored as attachments; paths and URLs from actions are never read', {timeout:8000}, async t=>{
  const {api,config,chat,connect} = await setup(t);
  await api('config',config);
  const {send,read} = await connect();
  const chunks = async (id, parts, field='message') => {
    const reply = chat(id);
    const event = await read();
    send('send_private_msg',{user_id:event.user_id,[field]:parts});
    assert.equal((await read()).status,'ok');
    return reply;
  };
  const inline = 'base64://'+png.toString('base64');
  const [first, second] = await chunks('a',[
    {type:'text',data:{text:'画好了：'}},
    {type:'image',data:{file:inline}},
    {type:'image',data:{file:'http://127.0.0.1:1/secret'}},
    {type:'image',data:{file:'file:///etc/passwd'}},
    {type:'image',data:{file:'base64://'+Buffer.from('not an image').toString('base64')}},
    {type:'image',data:{file:'base64://%%%%'}},
    {type:'record',data:{file:inline}},
  ]);
  assert.equal(first.delta,'画好了：');
  assert.deepEqual(second.attachment,{
    id:second.attachment.id, kind:'IMAGE', uri:'blob:'+pngSha, mimeType:'image/png', sizeBytes:png.length,
    name:second.attachment.name, caption:'',
  });
  assert.match(second.attachment.name,/^生成图片_\d{8}_\d{6}\.png$/);
  assert.deepEqual((await chunks('a',[{type:'image',data:{file:inline}},{type:'text',data:{text:'🧾 任务ID'}}]))
    .filter(e=>!e.done).map(e=>e.delta??e.attachment?.uri), ['blob:'+pngSha,'\n🧾 任务ID']);
  const fetched = await api('files/'+pngSha,undefined,'client');
  assert.deepEqual(Buffer.from(await fetched.arrayBuffer()),png);
  // The string form also decodes inline images and keeps placeholders in place.
  const cq = (await chunks('a','前 [CQ:image,file='+inline+'] 后','message')).filter(e=>!e.done);
  assert.deepEqual(cq.map(e=>e.delta??e.attachment?.kind),['前 ','IMAGE','\n 后']);
  assert.deepEqual((await chunks('a','[CQ:image,file=https://example.invalid/x.png]')).filter(e=>!e.done).map(e=>e.delta),['[非文本消息]']);
  assert.deepEqual((await chunks('a',[{type:'image',data:{file:inline}}])).filter(e=>!e.done).map(e=>e.attachment.kind),['IMAGE']);
});

test('a reply that announces an image keeps the stream open for it', {timeout:8000}, async t=>{
  const {api,config,chat,connect} = await setup(t);
  for (const invalid of [{imageWaitMs:500},{imageWaitMs:5000},{imageWaitMs:-1},{imageWaitMs:'1000'}]) {
    assert.equal((await api('config',{...config,...invalid})).status,400);
  }
  const saved = await (await api('config',{...config,imageWaitMs:1200})).json();
  assert.equal(saved.imageWaitMs,1200);
  const {send,read} = await connect();
  const start = Date.now();
  const held = chat('a');
  const event = await read();
  send('send_private_msg',{user_id:event.user_id,message:'已开始生图任务 [任务ID: 1a2b]'});
  assert.equal((await read()).status,'ok');
  await delay(350);
  send('send_private_msg',{user_id:event.user_id,message:[{type:'text',data:{text:'生成好了'}},{type:'image',data:{file:'base64://'+png.toString('base64')}}]});
  assert.equal((await read()).status,'ok');
  const events = await held;
  assert.deepEqual(events.map(e=>e.delta??e.status??e.attachment?.kind??'done'),
    ['已开始生图任务 [任务ID: 1a2b]','image','\n\n生成好了','IMAGE','done']);
  assert.ok(Date.now()-start < 1100, 'the image ends the hold instead of waiting for its timeout');
  // Ordinary replies still end after the quiet period.
  const plain = chat('b');
  const other = await read();
  send('send_private_msg',{user_id:other.user_id,message:'正在思考的画面很美，稍等。'});
  assert.equal((await read()).status,'ok');
  const began = Date.now();
  assert.deepEqual(await plain,[{delta:'正在思考的画面很美，稍等。'},{done:true}]);
  assert.ok(Date.now()-began < 1000);
  // A hold that outlives its wait ends normally and keeps the stream alive meanwhile.
  const expired = chat('c');
  const third = await read();
  send('send_private_msg',{user_id:third.user_id,message:'好的，马上为你绘制一张海报，请稍等图片完成'});
  assert.deepEqual(await expired,[{delta:'好的，马上为你绘制一张海报，请稍等图片完成'},{status:'image'},{done:true}]);
  assert.ok(Date.now()-began >= 1400);
});

test('the bridge control message starts the wait before any text arrives', {timeout:8000}, async t=>{
  const {api,config,chat,connect,url} = await setup(t);
  await api('config',{...config,imageWaitMs:1200});
  const {send,read} = await connect();
  // A control message for an unknown sender is acknowledged and dropped.
  send('send_private_msg',{user_id:424242,message:'[[CHATTPG_IMAGE_PENDING]]'});
  assert.equal((await read()).status,'ok');
  const opened = Date.now();
  const response = await fetch(url+'/chat',{method:'POST',headers:{'X-ChatTPG':'1',Authorization:'Bearer client'},body:JSON.stringify(request('bridge'))});
  const reader = response.body.pipeThrough(new TextDecoderStream()).getReader();
  let buffer = '';
  const next = async () => {
    for (;;) {
      const nl = buffer.indexOf('\n');
      if (nl >= 0) { const line = buffer.slice(0, nl); buffer = buffer.slice(nl + 1); return JSON.parse(line); }
      const {value} = await reader.read();
      buffer += value;
    }
  };
  const event = await read();
  send('send_private_msg',{user_id:event.user_id,message:[{type:'text',data:{text:'  [[CHATTPG_IMAGE_PENDING]] '}}]});
  assert.equal((await read()).status,'ok');
  assert.deepEqual(await next(),{status:'image'});
  assert.ok(Date.now()-opened < 400, 'the status is not delayed by the quiet period');
  send('send_private_msg',{user_id:event.user_id,message:'已经在转了，稍等一下。如果生成失败我会重试。'});
  assert.equal((await read()).status,'ok');
  assert.equal((await next()).delta,'已经在转了，稍等一下。如果生成失败我会重试。');
  await delay(300);
  send('send_private_msg',{user_id:event.user_id,message:[{type:'image',data:{file:'base64://'+png.toString('base64')}}]});
  assert.equal((await read()).status,'ok');
  assert.equal((await next()).attachment.kind,'IMAGE');
  assert.deepEqual(await next(),{done:true});
  assert.equal((await (await api('state')).json()).revision,0);
  // A failure report settles the wait instead of holding until the timeout.
  const failing = chat('failure');
  const second = await read();
  send('send_private_msg',{user_id:second.user_id,message:'[[CHATTPG_IMAGE_PENDING]]'});
  assert.equal((await read()).status,'ok');
  send('send_private_msg',{user_id:second.user_id,message:'❌ 生成失败: 模型未返回图片'});
  assert.equal((await read()).status,'ok');
  const began = Date.now();
  assert.deepEqual(await failing,[{status:'image'},{delta:'❌ 生成失败: 模型未返回图片'},{done:true}]);
  assert.ok(Date.now()-began < 900);
});

test('bridge sees cancellation and deadline while silent, without closing a retry', {timeout:5000}, async t=>{
  const {config,api,connect} = await setup(t);
  await api('config',config);
  const {read,send} = await connect();
  const check = async ({user_id,message_id},op='check') => {
    send('chattpg_stream',{user_id,message_id,op,watch:true});
    return (await read()).data;
  };
  const body = {...request('watch'),resumable:true};
  const pending = api('chat',body,'client');
  const old = await read();
  assert.deepEqual(await check(old,'start'),{accepted:true,watch:true});
  assert.deepEqual(await check(old),{accepted:true});
  assert.deepEqual(await check({...old,message_id:-1}),{accepted:false});
  assert.equal((await api('chat/cancel',body,'client')).status,204);
  await (await pending).text();
  const retry = api('chat',{...body,message_id:'new'},'client');
  const fresh = await read();
  assert.deepEqual(await check(old),{accepted:false});
  assert.deepEqual(await check(old,'delta'),{accepted:false});
  assert.deepEqual(await check(fresh),{accepted:true});
  send('send_msg',{user_id:fresh.user_id,message:'retried'});
  await read();
  assert.match(await (await retry).text(),/retried/);
});

test('bridge detects a silent turn expiring before stream start', {timeout:3000}, async t=>{
  const {config,store,connect} = await setup(t);
  const bot = new OneBot(config,store);
  t.after(()=>bot.close());
  const {read,send} = await connect();
  const expired = assert.rejects(Array.fromAsync(complete({...config,timeoutSeconds:0.2},request('late'),undefined,bot)),{name:'TimeoutError'});
  const {user_id,message_id} = await read();
  await expired;
  for (const op of ['start','check']) {
    send('chattpg_stream',{user_id,message_id,op,watch:true});
    assert.deepEqual((await read()).data,{accepted:false});
  }
});

test('native stream survives tool pauses, phone disconnect, and delayed images', {timeout:6000}, async t=>{
  const {api,config,connect} = await setup(t);
  await api('config',{...config,imageWaitMs:1200});
  const {send,read} = await connect();
  const stop = new AbortController();
  const response = await api('chat',{...request('live'),resumable:true},'client',stop.signal);
  const {user_id,message_id} = await read();
  const action = async (op,delta) => {
    send('chattpg_stream',{user_id,message_id,op,delta});
    assert.equal((await read()).data.accepted,true);
  };
  send('chattpg_stream',{user_id,message_id:-1,op:'start'});
  assert.equal((await read()).retcode,1404);
  await action('start');
  await action('delta','查询');
  const reader = response.body.pipeThrough(new TextDecoderStream()).getReader();
  let line = '';
  while (!line.includes('\n')) line += (await reader.read()).value;
  assert.equal(JSON.parse(line).delta,'查询');
  stop.abort();
  await delay(350);
  await action('delta','中…');
  send('send_private_msg',{user_id,message:'[[CHATTPG_IMAGE_PENDING]]'});
  assert.equal((await read()).status,'ok');
  await delay(320);
  await action('delta','\n\n如果');
  await action('delta','生成失败');
  await action('delta','我会重试。完成 ');
  await action('delta','✅');
  await action('end');
  await delay(330);
  const result = 'chat/result?conversation_id=live&message_id=message-live';
  assert.equal((await api(result)).status,202);
  send('send_private_msg',{user_id,message:[{type:'image',data:{file:'base64://'+png.toString('base64')}}]});
  assert.equal((await read()).status,'ok');
  await delay(330);
  const reply = await (await api(result)).json();
  assert.equal(reply.content,'查询中…\n\n如果生成失败我会重试。完成 ✅');
  assert.equal(reply.attachments[0].uri,'blob:'+pngSha);
  send('chattpg_stream',{user_id,message_id,op:'delta',delta:'stale'});
  assert.equal((await read()).retcode,1404);
});

test('image pending heuristics', () => {
  for (const text of ['好的，正在为你生成一张赛博朋克夜景','已开始生图任务 [任务ID: 1]','这就为你画一幅水墨画','图片生成中，请稍候',
    'Sure, generating the image now!','收到，稍等片刻，图片马上就好','已经在转了，稍等一下。赛博洪崖洞加些水彩晕染。',
    '生图任务已经提交了（16:9 横版），渲染完成后发给你。稍等片刻。','好的，任务已提交，正在后台执行，画好后发给你']) {
    assert.ok(imagePending(text), text);
  }
  for (const text of ['重庆夜景很美，画面中灯火辉煌','我可以帮你画，你想要什么风格？','让我搜索一下，请稍等','正在为你查询相关信息，如图所示',
    '画家的作品在展厅里','The image you sent shows a cat','任务已经完成了','正在转账，请稍等','画面感很强的构图']) {
    assert.ok(!imagePending(text), text);
  }
});

test('replies that outlive their turn are written into the shared conversation', {timeout:8000}, async t=>{
  const {api,config,chat,connect} = await setup(t);
  await api('config',config);
  const message = {id:'u1',role:'USER',content:'画一只猫',createdAt:1,status:'DONE',attachments:[]};
  assert.equal((await api('state',{revision:0,conversations:[{id:'late',title:'生图',messages:[message],updatedAt:1,pinned:false,archived:false}],settings:null,usage:{}})).status,200);
  const {send,read} = await connect();
  const reply = chat('late');
  const event = await read();
  send('send_private_msg',{user_id:event.user_id,message:'正在为你画一只猫'});
  assert.equal((await read()).status,'ok');
  assert.deepEqual(await reply,[{delta:'正在为你画一只猫'},{done:true}]);
  await delay(250);
  send('send_private_msg',{user_id:event.user_id,message:[{type:'image',data:{file:'base64://'+png.toString('base64')}},{type:'text',data:{text:'画好了'}}]});
  assert.equal((await read()).status,'ok');
  send('.handle_quick_operation',{context:event,operation:{reply:'late'}});
  assert.equal((await read()).retcode,1404);
  send('send_msg',{user_id:event.user_id,message:'   '});
  assert.equal((await read()).status,'failed');
  await delay(400);
  const state = await (await api('state')).json();
  const messages = state.conversations[0].messages;
  assert.equal(messages.length,2);
  assert.equal(messages[0].id,'u1');
  assert.equal(messages[1].role,'ASSISTANT');
  assert.equal(messages[1].content,'画好了');
  assert.equal(messages[1].status,'DONE');
  assert.equal(messages[1].attachments[0].uri,'blob:'+pngSha);
  assert.deepEqual(Buffer.from(await (await api('files/'+pngSha,undefined,'client')).arrayBuffer()),png);
  send('send_private_msg',{user_id:event.user_id,message:'又来一条'});
  assert.equal((await read()).status,'ok');
  await delay(250);
  assert.equal((await (await api('state')).json()).conversations[0].messages.length,3);
  // Unknown senders stay rejected, and so does a conversation whose only turn was cancelled.
  send('send_private_msg',{user_id:424242,message:'orphan'});
  assert.equal((await read()).retcode,1404);
  const stop = new AbortController();
  const cancelled = chat('fresh',stop.signal);
  const again = await read();
  stop.abort();
  await cancelled.catch(()=>{});
  // The disconnect reaches the server slightly after the client has stopped waiting.
  await delay(50);
  send('send_private_msg',{user_id:again.user_id,message:'too late'});
  assert.equal((await read()).retcode,1404);
});

test('a timed-out turn still receives its image, a deleted conversation does not', {timeout:8000}, async t=>{
  const {config,store,connect} = await setup(t);
  // The hold keeps the turn open past the deadline, as a slow generation would.
  const bot = new OneBot({...config,imageWaitMs:5000},store);
  t.after(()=>bot.close());
  const seed = {id:'seed',role:'USER',content:'画一只猫',createdAt:1,status:'DONE',attachments:[]};
  const conversation = {id:'x',title:'生图',messages:[seed],updatedAt:1,pinned:false,archived:false};
  store.save({revision:0,conversations:[conversation],settings:null,usage:{}});
  const {send,read} = await connect();
  const turn = Array.fromAsync(complete({...config,timeoutSeconds:0.6},request('x'),undefined,bot));
  const event = await read();
  send('send_private_msg',{user_id:event.user_id,message:'正在画了'});
  assert.equal((await read()).status,'ok');
  await assert.rejects(turn,{name:'TimeoutError'});
  assert.equal(bot.pending.size,0);
  const image = [{type:'image',data:{file:'base64://'+png.toString('base64')}}];
  send('send_private_msg',{user_id:event.user_id,message:image});
  assert.equal((await read()).status,'ok');
  await delay(300);
  const messages = store.read().conversations[0].messages;
  assert.equal(messages.length,2);
  assert.equal(messages[1].content,'');
  assert.equal(messages[1].attachments[0].uri,'blob:'+pngSha);
  store.save({revision:store.revision(),conversations:[],settings:null,usage:{}});
  send('send_private_msg',{user_id:event.user_id,message:image});
  assert.equal((await read()).status,'ok');
  await delay(300);
  assert.deepEqual(store.read().conversations,[]);
});
