import assert from 'node:assert/strict';
import test from 'node:test';
import { once, on } from 'node:events';
import { setTimeout as delay } from 'node:timers/promises';
import { WebSocketServer } from 'ws';
import { makeServer } from './main.mjs';
import { Store } from './store.mjs';
import { OneBot } from './onebot.mjs';
import { complete } from './upstream.mjs';

const options = {type:'ONEBOT_V11', selfId:'17991', token:'fixture-secret', timeoutSeconds:5, replyWaitMs:200};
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
    method:body ? route === 'chat' ? 'POST' : 'PUT' : 'GET',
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
  return {config,store,api,chat,connect};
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
  const turn = async attachments => (await api('chat',{...request('media',''),attachments},'client')).text();
  assert.match(await turn([{...doc,uri:'missing'}]),/重新选择/);
  assert.match(await turn([{...doc,name:'bad.pdf'}]),/无法提取/);
  assert.match(await turn(Array(9).fill(doc)),/最多/);
  const result = turn([image,doc]);
  const event = await read();
  assert.match(event.message[0].data.text,/文件标记 572/);
  const {url} = event.message[1].data;
  assert.equal(new URL(url).hostname,'127.0.0.1');
  assert.equal((await fetch(new URL('/unknown',url))).status,404);
  assert.deepEqual(Buffer.from(await (await fetch(url)).arrayBuffer()),png);
  send('send_private_msg',{user_id:event.user_id,message:'received'});
  assert.match(await result,/received/);
  await assert.rejects(fetch(url));
});
