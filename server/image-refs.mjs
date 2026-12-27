// Private OneBot extension. Only the live turn chooses the conversation and permissions.
const CHUNK = 384 * 1024;
const label = id => 'img_' + id.slice(0,24);
const aliasPattern = /^[\p{L}\p{N}_-]{1,32}$/u;

function catalog(store, turn) {
  const images = [];
  function add(a, role, text, createdAt) {
    const blob = /^blob:([a-f0-9]{64})$/.exec(a.uri)?.[1];
    if (!blob) return;
    images.push({id:label(blob), blob, role, text:text.slice(0,160), createdAt});
  }
  for (const a of turn.attachments) {
    const blob = /^blob:([a-f0-9]{64})$/.exec(a.uri)?.[1];
    if (blob && isImage(store,blob)) add(a,'CURRENT',turn.prompt,null);
  }
  if (turn.history) {
    const chat = store.read().conversations.find(c => c.id === turn.conversation_id);
    for (const m of (chat?.messages ?? []).slice().reverse()) {
      for (const a of m.attachments) {
        if (a.kind === 'IMAGE') add(a,m.role,m.content,m.createdAt);
      }
    }
  }
  return images;
}

function isImage(store, blob) {
  const bytes = store.imageChunk(blob,0,12);
  if (!bytes) return false;
  const head = Buffer.from(bytes).toString('hex');
  return /^(89504e470d0a1a0a|ffd8ff|52494646.{8}57454250|47494638)/.test(head);
}

export function imageAction(store, turn, {op, ref, name, page = 1, offset = 0}) {
  const aliases = turn.memory ? store.imageRefs() : [];
  if (op === 'forget') {
    if (!turn.memory || typeof name !== 'string' || !aliasPattern.test(name) ||
        !turn.prompt.includes(name) || !/删除|忘记|移除|取消|解除|清除|forget|remove|delete/i.test(turn.prompt)) return {error:'请在当前消息中明确指定要删除的长期参考图名称，并开启记忆'};
    return store.forgetImageRef(name) ? {removed:name} : {error:'没有这个别名'};
  }
  if (op === 'list') {
    if (!Number.isSafeInteger(page) || page < 1) return {error:'页码无效'};
    const images = catalog(store,turn);
    return {aliases:aliases.map(a => '@'+a.name), memory:turn.memory, history:turn.history,
      total:images.length, page, images:images.slice((page-1)*20,page*20).map(({blob,...info}) => info)};
  }
  if (typeof ref !== 'string' || !ref) return {error:'缺少参考图编号'};
  // Continuations are bound to a previously authorized selection on this turn.
  if (op === 'get' && offset && turn.reads?.has(ref)) {
    return chunk(store,turn.reads.get(ref),offset);
  }
  const blob = ref.startsWith('@') ? aliases.find(a => '@'+a.name === ref)?.blob
    : catalog(store,turn).find(i => i.id === ref)?.blob;
  if (!blob || !isImage(store,blob)) return {error:'参考图不可用，请重新列出可用图片并确认选择'};
  if (op === 'save') {
    if (!turn.memory) return {error:'请先开启记忆'};
    if (!/记住|记下|记为|记忆|保存|存为|存成|设为|命名|绑定|长期|以后|永久|remember|save/i.test(turn.prompt))
      return {error:'请在当前消息里明确要求保存长期参考图'};
    if (typeof name !== 'string' || !aliasPattern.test(name)) return {error:'名称限 1 至 32 个字母、汉字、数字、下划线或短横线'};
    const old = aliases.find(a => a.name === name);
    if (old && old.blob !== blob) return {error:'别名已占用，请换名或先明确删除旧别名'};
    if (!old && aliases.length >= 128) return {error:'长期参考图已达 128 张上限'};
    store.saveImageRef(name,blob);
    return {saved:'@'+name};
  }
  if (op !== 'get') return {error:'未知图片操作'};
  turn.reads ??= new Map();
  turn.reads.set(ref,blob);
  return chunk(store,blob,offset);
}

function chunk(store,blob,offset) {
  const size = store.blobSize(blob);
  if (!size || size > 16*1024*1024 || !Number.isSafeInteger(offset) || offset < 0 || offset >= size)
    return {error:'图片不存在、位置错误或超过 16 MiB'};
  return {size, digest:blob, data:Buffer.from(store.imageChunk(blob,offset,CHUNK)).toString('base64')};
}
