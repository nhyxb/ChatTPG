const $ = id => document.getElementById(id);
const types = {
  ONEBOT_V11:['OneBot v11','ChatTPG 主动连接 AstrBot，按会话模拟独立私聊，支持发送图片与文档，也能接收生成的图片。模型、人格和插件由 AstrBot 管理。','ws://127.0.0.1:6199/ws','M8 4H5a2 2 0 0 0-2 2v12a2 2 0 0 0 2 2h3m8-16h3a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2h-3M7 12h10m-4-4 4 4-4 4'],
  MOCK:['模拟回复','不调用外部服务。可以用它检查手机、服务端和消息流是否连通。','','M4 4h16v13H9l-5 4z M8 9h8m-8 4h4'],
  WEBSOCKET:['WebSocket','建立连接后发送 JSON，按消息帧接收文本增量。','wss://example.org/ws','M3 8h17l-4-4m5 12H4l4 4'],
  WEBHOOK:['Webhook','向接口发送一次 POST 请求，接收 JSON、纯文本或 SSE 流。','https://example.org/webhook','M12 8a3 3 0 1 0-.1 0M6 20a3 3 0 1 0-.1 0M18 20a3 3 0 1 0-.1 0M8 14l3-6m2 0 3 6m-7 3h6'],
  HTTP_LONG_POLL:['HTTP 长轮询','提交消息后，使用请求编号和游标持续拉取回复。','https://example.org/poll','M20 9a8.5 8.5 0 1 0 0 6M20 4v5h-5M12 7v5l3 2'],
  ASTRBOT:['AstrBot API','填写完整的 /api/v1/chat 地址、有 chat 权限的 OpenAPI 密钥和可用的模型 ID。当前只转发文本。','http://127.0.0.1:6185/api/v1/chat','M12 2v4M5 6h14q2 0 2 2v10q0 2-2 2H5q-2 0-2-2V8q0-2 2-2M8 11v2m8-2v2m-6 3h4']
};
let credential = '', config, selected, state, current;
function notice(text='', error=false) {
  $('notice').hidden = !text;
  $('notice').className = error ? 'error' : '';
  $('notice').textContent = text;
}
function action(fn) {
  return async event => {
    event?.preventDefault();
    notice();
    try { await fn(); } catch(e) { notice(e.message,true); }
  };
}
async function api(path, body, method='PUT') {
  const headers = {'X-ChatTPG':'1'};
  if (credential) headers.Authorization = `Bearer ${credential}`;
  if (body) headers['Content-Type'] = 'application/json';
  const response = await fetch(`/api/${path}`, {headers, method:body ? method : 'GET', body:JSON.stringify(body)});
  if (response.status === 401) $('login').showModal();
  if (!response.ok) throw Error((await response.json()).error || `HTTP ${response.status}`);
  return response;
}
function element(tag, text, fn) {
  const node = document.createElement(tag);
  node.textContent = text;
  if (fn) node.onclick = action(fn);
  return node;
}
function page(setup) {
  $('setup').hidden = !setup;
  $('archive').hidden = setup;
  $('connect').setAttribute('aria-current',setup);
  $('history').setAttribute('aria-current',!setup);
}
function showStatus(saved) {
  const labels = {online:'已连接',connecting:'连接中',reconnecting:'重连中'};
  const status = labels[saved.oneBotStatus];
  $('active').textContent = status ? `OneBot v11 · ${status}` : `已启用 ${types[saved.type][0]}`;
  $('active').classList.toggle('pending', Boolean(status && saved.oneBotStatus !== 'online'));
}
function choose(type) {
  selected = type;
  const [title, hint, example] = types[type];
  const saved = type === config.type;
  const onebot = type === 'ONEBOT_V11';
  const existing = saved && config.hasToken;
  for (const option of $('types').children) option.setAttribute('aria-pressed', option.dataset.type === type);
  $('protocol').textContent = title;
  $('hint').textContent = hint;
  $('remote').hidden = type === 'MOCK';
  $('endpoint').required = type !== 'MOCK';
  $('endpoint').placeholder = example;
  $('endpointLabel').textContent = onebot ? 'AstrBot 反向 WebSocket 地址' : '上游接口地址';
  $('tokenLabel').textContent = onebot ? 'OneBot 访问令牌' : '上游密钥';
  $('endpoint').value = saved ? config.endpoint : onebot ? example : '';
  $('token').value = '';
  $('token').placeholder = existing ? '留空保留原密钥，修改地址后需重新输入' : '按需填写，不含 Bearer 前缀';
  $('model').value = saved ? config.model : '';
  $('modelField').hidden = onebot;
  $('botField').hidden = $('selfId').disabled = !onebot;
  $('waitField').hidden = $('replyWaitMs').disabled = $('imageWait').disabled = !onebot;
  $('selfId').value = config.selfId ?? '10001';
  $('replyWaitMs').value = config.replyWaitMs ?? 1800;
  // Suggest a wait that fits the saved timeout when none has been configured yet.
  $('imageWait').value = config.imageWaitMs ?? Math.max(0, Math.min(120000, (config.timeoutSeconds - 30) * 1000));
  $('timeout').value = config.timeoutSeconds;
  $('clearBox').hidden = !existing;
  $('clear').checked = false;
  $('save').textContent = saved ? '保存配置' : '保存并启用';
  showStatus(config);
  $('testHint').textContent = config.type === 'ONEBOT_V11'
    ? '通过已启用的 OneBot v11 发送。可用 /sid 检查私聊身份，测试消息可能保存在 AstrBot。'
    : `通过已保存的${types[config.type][0]}发送，测试内容不加入会话记录。`;
  $('media').hidden = config.type !== 'ONEBOT_V11';
  clearFiles();
  $('prompt').value = config.type === 'ONEBOT_V11' ? '/sid' : '你好，请用一句话介绍自己。';
  $('reply').hidden = true;
}
for (const [type,[name,,,path]] of Object.entries(types)) {
  const option = element('button',name,()=>choose(type));
  option.dataset.type = type;
  const svg = document.createElementNS('http://www.w3.org/2000/svg','svg');
  svg.setAttribute('viewBox','0 0 24 24');
  svg.setAttribute('aria-hidden','true');
  const icon = document.createElementNS(svg.namespaceURI,'path');
  icon.setAttribute('d',path); svg.append(icon); option.prepend(svg);
  $('types').append(option);
}
async function setup() {
  config = await (await api('config')).json();
  choose(config.type);
  page(true);
}
$('connect').onclick = action(setup);
$('access').onclick = () => $('login').showModal();
$('close').onclick = () => { $('secret').value = ''; $('login').close(); };
$('auth').onsubmit = action(async () => {
  credential = $('secret').value;
  $('close').click();
  await setup();
});
$('reset').onclick = action(setup);
$('config').onsubmit = action(async () => {
  const body = {type:selected,endpoint:$('endpoint').value.trim(),model:$('model').value.trim(),timeoutSeconds:Number($('timeout').value)};
  if (selected === 'ONEBOT_V11') {
    body.selfId = $('selfId').value.trim();
    body.replyWaitMs = Number($('replyWaitMs').value);
    if (body.replyWaitMs >= body.timeoutSeconds * 1000) throw Error('分段等待必须短于总超时');
    body.imageWaitMs = Number($('imageWait').value || 0);
    if (body.imageWaitMs && (body.imageWaitMs < 1000 || body.imageWaitMs >= body.timeoutSeconds * 1000))
      throw Error('生图等待应为 1000 到 300000 毫秒且短于总超时，0 表示关闭');
  }
  if ($('clear').checked) body.token = '';
  else if ($('token').value) body.token = $('token').value;
  config = await (await api('config',body)).json();
  choose(config.type);
  notice('配置已保存。下一条消息将使用当前接入方式。');
});
const files = new Set();
function clearFiles() {
  for (const row of files) row.xhr.abort();
  files.clear();
  $('files').replaceChildren();
}
function addFiles(list) {
  if ($('media').hidden || $('send').disabled) return;
  for (const file of list) {
    if (files.size >= 8 || file.size > 16*1024**2 || !file.size ||
        [...files].reduce((n,f)=>n+f.size,file.size)>32*1024**2) {
      notice('请选择非空文件，单件最多 16 MiB，合计最多 8 件、32 MiB。',true);
      continue;
    }
    if ($('prompt').value.trim()==='/sid') $('prompt').value = '';
    const row = {size:file.size};
    files.add(row);
    const line = element('div','');
    const status = element('span','');
    const retry = element('button','重试',upload);
    const remove = element('button','移除',()=>{row.xhr.abort();files.delete(row);line.remove();});
    retry.type = remove.type = 'button';
    line.append(element('span',file.name),status,retry,remove);
    $('files').append(line);
    function upload() {
      retry.hidden = true;
      status.textContent = '正在上传';
      const xhr = row.xhr = new XMLHttpRequest();
      xhr.open('POST','/api/files');
      xhr.responseType = 'json';
      xhr.timeout = 120000;
      xhr.setRequestHeader('X-ChatTPG','1');
      if (credential) xhr.setRequestHeader('Authorization','Bearer '+credential);
      xhr.upload.onprogress = e=>{status.textContent = Math.floor(99*e.loaded/file.size)+'%';};
      xhr.onloadend = ()=>{
        if (xhr.status===200 && xhr.response?.uri) {
          row.attachment = {name:file.name,mimeType:file.type,uri:xhr.response.uri};
          status.textContent = '已上传';
        } else { status.textContent = '上传失败'; retry.hidden=false; }
      };
      xhr.send(file);
    }
    upload();
  }
}
$('pick').onclick = ()=>$('picker').click();
$('picker').onchange = e=>{addFiles(e.target.files);e.target.value='';};
$('test').ondragover = e=>e.preventDefault();
$('test').ondrop = e=>{e.preventDefault();addFiles(e.dataTransfer.files);};
$('test').onpaste = e=>{if(!$('media').hidden && e.clipboardData.files.length){e.preventDefault();addFiles(e.clipboardData.files);}};
// Generated images are blob references fetched with the page's credential.
const objectUrls = new Set(), recordUrls = new Set();
async function picture(a, urls = objectUrls) {
  const link = document.createElement('a');
  link.target = '_blank';
  link.title = a.name || '查看原图';
  link.className = 'picture';
  const img = document.createElement('img');
  img.alt = a.name || '图片';
  link.append(img);
  const url = URL.createObjectURL(await (await api(`files/${a.uri.slice(5)}`)).blob());
  urls.add(url);
  link.href = url;
  img.src = url;
  return link;
}
const viewport = new IntersectionObserver(entries => {
  for (const e of entries) if (e.isIntersecting && e.target._load) { viewport.unobserve(e.target); e.target._load(); }
}, {rootMargin:'400px'});
$('test').onsubmit = action(async () => {
  const attachments = [...files].map(f=>f.attachment);
  if (attachments.some(a=>!a)) throw Error('请等待上传完成，或重试失败的附件');
  if (!attachments.length && !$('prompt').value.trim()) throw Error('请先输入消息或选择附件');
  $('send').disabled = true;
  const out = $('reply');
  const body = document.createTextNode('正在等待回复…');
  out.replaceChildren(body);
  out.hidden = false;
  const pending = () => out.querySelector('.pending')?.remove();
  try {
    const response = await api('chat',{attachments,prompt:$('prompt').value, conversation_id:`test-${Date.now()}`, message_id:`msg-${Date.now()}`},'POST');
    const reader = response.body.pipeThrough(new TextDecoderStream()).getReader();
    let buffer = '', text = '';
    while (true) {
      const {value,done} = await reader.read();
      if (done) throw Error('回复中断');
      const lines = (buffer + value).split('\n');
      buffer = lines.pop();
      for (const line of lines) {
        const event = JSON.parse(line);
        if (event.error) throw Error(event.error);
        if (event.delta) text += event.delta;
        body.data = text;
        if (event.status === 'image' && !out.querySelector('.pending')) {
          const hint = document.createElement('div');
          hint.className = 'pending';
          hint.textContent = '正在生成图片…';
          out.append(hint);
        }
        if (event.attachment) picture(event.attachment).then(node => { pending(); out.append(node); }).catch(e => notice(e.message,true));
        if (event.done) { pending(); clearFiles(); return; }
      }
    }
  } catch(e) { pending(); out.append(e.message); }
  finally { $('send').disabled = false; }
});
async function download(a) {
  if (a.uri === 'missing') throw Error('该文件尚未上传');
  const link = element('a','');
  link.href = URL.createObjectURL(await (await api(`files/${a.uri.slice(5)}`)).blob());
  link.download = a.name;
  link.click();
  setTimeout(()=>URL.revokeObjectURL(link.href),30000);
}
async function change(id, patch) {
  const conversations = state.conversations.flatMap(c => c.id !== id ? [c] : patch ? [{...c,...patch}] : []);
  await api('state',{...state,conversations});
  await history();
  notice('已保存，客户端将在下次同步时更新。');
}
function draw() {
  for (const url of recordUrls) URL.revokeObjectURL(url);
  recordUrls.clear();
  const q = $('filter').value.toLowerCase();
  const list = state.conversations.filter(c => c.title.toLowerCase().includes(q) || c.messages.some(m=>m.content.toLowerCase().includes(q)))
    .sort((a,b)=>b.pinned-a.pinned || b.updatedAt-a.updatedAt);
  const c = list.find(x=>x.id===current) || list[0];
  $('threads').replaceChildren(); $('messages').replaceChildren(); $('meta').replaceChildren();
  if (!c) {
    $('meta').append(element('h2',q ? '没有匹配的会话' : '还没有同步记录'),element('p',q ? '试试其他关键词。' : '在手机上发送消息，待同步完成后刷新记录。'));
    return;
  }
  current = c.id;
  for (const item of list) {
    const row = element('button',(item.pinned ? '置顶 · ' : '')+item.title,()=>{current=item.id;draw();});
    row.setAttribute('aria-pressed',item===c); $('threads').append(row);
  }
  const tools = element('div',''); tools.className='actions';
  tools.append(element('button',c.pinned?'取消置顶':'置顶',()=>change(c.id,{pinned:!c.pinned})),
    element('button','重命名',()=>{const title=window.prompt('会话标题',c.title)?.trim(); if(title) return change(c.id,{title});}),
    element('button','删除',()=>{if(confirm('将从服务端和所有同步设备删除此会话，确定继续？')) return change(c.id,null);}));
  $('meta').append(element('h2',c.title),element('p',`${new Date(c.updatedAt).toLocaleString()} 更新，共 ${c.messages.length} 条消息`),tools);
  for (const m of c.messages) {
    const block = element('section','');
    block.append(element('b',m.role==='USER'?'我':'ChatTPG'),document.createTextNode(m.content || m.errorMessage || ''));
    const pictures = element('div',''); pictures.className='pictures';
    const downloads = [];
    for (const a of m.attachments) {
      const button = element('button',`下载 ${a.name}`,()=>download(a));
      if (a.kind !== 'IMAGE' || a.uri === 'missing') { downloads.push(button); continue; }
      const link = element('a',''); link.target = '_blank'; link.title = '查看原图';
      const img = document.createElement('img'); img.alt = a.name; img.loading = 'lazy';
      link.append(img); pictures.append(link); downloads.push(button);
      // Thumbnails are fetched only when they scroll near the viewport.
      img._load = async () => {
        try {
          const url = URL.createObjectURL(await (await api(`files/${a.uri.slice(5)}`)).blob());
          recordUrls.add(url); link.href = url; img.src = url;
        } catch(e) { img.alt = `${a.name}（加载失败）`; }
      };
      viewport.observe(img);
    }
    if (pictures.childElementCount) block.append(pictures);
    block.append(...downloads);
    $('messages').append(block);
  }
}
async function history() {
  state = await (await api('state')).json();
  page(false); draw();
}
$('filter').oninput = draw;
$('history').onclick = $('refresh').onclick = action(history);
await action(setup)();
// Refresh only connection status so polling never overwrites unsaved edits.
setInterval(async () => {
  if (document.hidden || $('setup').hidden || config?.type !== 'ONEBOT_V11' || $('login').open) return;
  const snapshot = config;
  try {
    const latest = await (await api('config')).json();
    if (config === snapshot && latest.type === config.type) {
      config.oneBotStatus = latest.oneBotStatus;
      showStatus(config);
    }
  } catch {
    if (config === snapshot) {
      $('active').textContent = '无法获取连接状态';
      $('active').classList.add('pending');
    }
  }
}, 4000);
