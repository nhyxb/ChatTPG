// Shared state model and three-way merge for the ChatTPG web client.
// Mirrors app/src/main/java/com/chatgpt/chattpg/data/SyncState.kt and Models.kt.

export function DEFAULT_SETTINGS() {
  return {
    themeMode: 'DARK',
    fontScale: 1.0,
    enterToSend: false,
    hapticFeedback: true,
    autoScrollStream: true,
    showReasoning: true,
    selectedModel: 'ChatTPG 5.2',
    notificationsEnabled: true,
    soundEnabled: true,
    vibrateEnabled: true,
    voiceName: '晓晓（温柔自然）',
    voiceSpeed: 1.0,
    voicePitch: 1.0,
    autoSpeakReplies: false,
    wellBeingReminder: false,
    trainingOptOut: true,
    improveModel: false,
    persona: {
      nickname: '',
      occupation: '',
      personality: 'default',
      customInstructions: '',
      enableMemory: true,
      referenceHistory: true
    }
  };
}

export function emptyWire() {
  return { revision: -1, conversations: [], settings: null, usage: {} };
}

// Stable stringify with sorted keys so structurally equal objects compare equal.
export function canonical(value) {
  if (value === undefined) return 'undefined';
  if (value === null || typeof value !== 'object') return JSON.stringify(value);
  if (Array.isArray(value)) return '[' + value.map(canonical).join(',') + ']';
  const keys = Object.keys(value).filter(k => value[k] !== undefined).sort();
  return '{' + keys.map(k => JSON.stringify(k) + ':' + canonical(value[k])).join(',') + '}';
}

export const eq = (a, b) => canonical(a) === canonical(b);

function normalizeAttachment(a) {
  return {
    id: String(a.id ?? a.uri ?? ''),
    kind: a.kind === 'FILE' ? 'FILE' : 'IMAGE',
    uri: String(a.uri ?? ''),
    name: String(a.name ?? ''),
    mimeType: String(a.mimeType ?? ''),
    sizeBytes: Number.isFinite(a.sizeBytes) ? a.sizeBytes : 0,
    caption: String(a.caption ?? '')
  };
}

export function normalizeMessage(m) {
  return {
    id: String(m.id ?? ''),
    role: m.role === 'USER' ? 'USER' : 'ASSISTANT',
    content: String(m.content ?? ''),
    createdAt: Number.isFinite(m.createdAt) ? m.createdAt : 0,
    attachments: Array.isArray(m.attachments) ? m.attachments.map(normalizeAttachment) : [],
    status: ['DONE', 'STOPPED', 'ERROR'].includes(m.status) ? m.status : 'DONE',
    feedback: [-1, 0, 1].includes(m.feedback) ? m.feedback : 0,
    reasoning: String(m.reasoning ?? ''),
    errorMessage: typeof m.errorMessage === 'string' ? m.errorMessage : null,
    modelLabel: String(m.modelLabel ?? '')
  };
}

export function normalizeConversation(c) {
  return {
    id: String(c.id ?? ''),
    title: String(c.title ?? ''),
    messages: Array.isArray(c.messages) ? c.messages.map(normalizeMessage) : [],
    updatedAt: Number.isFinite(c.updatedAt) ? c.updatedAt : 0,
    pinned: Boolean(c.pinned),
    archived: Boolean(c.archived)
  };
}

export function normalizeSettings(s) {
  if (!s || typeof s !== 'object' || Array.isArray(s)) return null;
  const base = DEFAULT_SETTINGS();
  const merged = { ...base, ...s };
  merged.persona = { ...base.persona, ...(s.persona && typeof s.persona === 'object' ? s.persona : {}) };
  return merged;
}

export function normalizeState(raw) {
  const r = raw && typeof raw === 'object' ? raw : {};
  return {
    revision: Number.isFinite(r.revision) ? r.revision : 0,
    conversations: Array.isArray(r.conversations) ? r.conversations.map(normalizeConversation) : [],
    settings: normalizeSettings(r.settings),
    usage: r.usage && typeof r.usage === 'object' ? { ...r.usage } : {}
  };
}

function mergeList(before, local, remote, key, combine) {
  const old = new Map(before.map(x => [key(x), x]));
  const here = new Map(local.map(x => [key(x), x]));
  const there = new Map(remote.map(x => [key(x), x]));
  const ids = new Set([...there.keys(), ...here.keys()]);
  const out = [];
  for (const id of ids) {
    const b = old.get(id), l = here.get(id), r = there.get(id);
    let value;
    if (l === undefined && r === undefined) value = undefined;
    else if (eq(l, b) || eq(l, r)) value = r;
    else if (eq(r, b)) value = l;
    else if (l === undefined || r === undefined) value = undefined;
    else value = combine(b, l, r);
    if (value !== undefined) out.push(value);
  }
  return out;
}

function isPlainObject(v) {
  return v !== null && typeof v === 'object' && !Array.isArray(v);
}

function mergeSettings(base, local, remote) {
  if (eq(base, local)) return remote;
  if (!isPlainObject(local) || !isPlainObject(remote)) return local;
  const out = {};
  for (const [k, v] of Object.entries(local)) {
    out[k] = Object.prototype.hasOwnProperty.call(remote, k)
      ? mergeSettings(isPlainObject(base) ? base[k] : undefined, v, remote[k])
      : v;
  }
  return out;
}

// Deletion wins over edits made elsewhere; independent appends on two devices survive.
export function mergeState(base, local, remote) {
  const conversations = mergeList(base.conversations, local.conversations, remote.conversations, c => c.id, (b, l, r) => ({
    ...l,
    title: eq(l.title, b?.title) ? r.title : l.title,
    archived: eq(l.archived, b?.archived) ? r.archived : l.archived,
    pinned: eq(l.pinned, b?.pinned) ? r.pinned : l.pinned,
    updatedAt: Math.max(l.updatedAt, r.updatedAt),
    messages: mergeList(b?.messages ?? [], l.messages, r.messages, m => m.id, (old, here, there) => {
      if (old) {
        const hereWithoutFeedback = { ...here, feedback: old.feedback };
        if (eq(hereWithoutFeedback, old)) return { ...there, feedback: here.feedback };
      }
      return here;
    }).sort((x, y) => x.createdAt - y.createdAt)
  }));

  let settings;
  if (remote.settings === null) settings = local.settings;
  else if (local.settings === null) settings = remote.settings;
  else if (eq(local.settings, remote.settings) || eq(local.settings, base.settings)) settings = remote.settings;
  else if (eq(remote.settings, base.settings)) settings = local.settings;
  else settings = mergeSettings(base.settings ?? DEFAULT_SETTINGS(), local.settings, remote.settings);

  const usage = { ...remote.usage };
  for (const [k, v] of Object.entries(local.usage ?? {})) usage[k] = Math.max(usage[k] ?? 0, Number(v) || 0);
  return { ...remote, conversations, settings, usage };
}
