// ChatTPG 网页端：与 Android 客户端共享同一套服务端会话与设置。
import { renderMarkdown } from './markdown.js';
import { createSingularity } from './singularity.js';
import { DEFAULT_SETTINGS, emptyWire, eq, mergeState, normalizeState } from './sync.js';

const $ = id => document.getElementById(id);
const sleep = ms => new Promise(resolve => setTimeout(resolve, ms));
const clamp = (v, lo, hi) => Math.min(hi, Math.max(lo, v));

function uuid() {
  if (globalThis.crypto?.randomUUID) return crypto.randomUUID();
  return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, c => {
    const r = Math.random() * 16 | 0;
    return (c === 'x' ? r : (r & 0x3 | 0x8)).toString(16);
  });
}

const LS = { token: 'chattpg.token', state: 'chattpg.state.v1', base: 'chattpg.base.v1', device: 'chattpg.device.v1', singularity: 'chattpg.singularity.v1' };
const MODEL_IDS = {
  'ChatTPG 5.2': 'gpt-5.2',
  'ChatTPG 5.2 思考': 'gpt-5.2-thinking',
  'ChatTPG 5 mini': 'gpt-5-mini'
};

const LOGO = "<svg class=\"logo\" viewBox=\"0 0 64 64\" aria-hidden=\"true\"><rect width=\"64\" height=\"64\" rx=\"14.2\" fill=\"#121214\"/><path fill=\"#FFFFFF\" d=\"M32.0,27.92C26.832,24.01 24.588,19.08 27.24,15.68C30.98,10.886 37.61,12.96 40.16,21.8C34.72,16.36 29.62,17.72 32.0,22.48C33.36,25.2 34.652,25.88 34.04,27.24C33.55,28.328 32.952,28.641 32.0,27.92ZM35.189,29.457C35.026,22.976 37.481,18.148 41.792,18.101C47.871,18.04 50.387,24.513 45.063,32.02C45.926,24.377 41.683,21.236 39.446,26.064C38.168,28.824 38.44,30.259 36.991,30.626C35.835,30.926 35.223,30.647 35.189,29.457ZM35.978,32.911C40.942,28.743 46.246,27.648 48.973,30.994C52.815,35.706 49.313,41.704 40.126,42.227C46.64,38.134 46.45,32.857 41.282,34.122C38.324,34.842 37.379,35.944 36.189,35.046C35.237,34.326 35.06,33.673 35.978,32.911ZM33.768,35.679C40.126,36.957 44.281,40.425 43.37,44.641C42.078,50.578 35.21,51.591 29.076,44.73C36.338,47.273 40.337,43.832 36.128,40.575C33.727,38.718 32.265,38.664 32.224,37.175C32.197,35.978 32.598,35.441 33.768,35.679ZM30.232,35.679C33.19,41.438 33.074,46.858 29.205,48.769C23.758,51.468 18.686,46.722 20.222,37.651C22.766,44.913 27.947,45.899 27.872,40.575C27.825,37.535 26.954,36.366 28.097,35.407C29.008,34.638 29.688,34.611 30.232,35.679ZM28.022,32.911C25.363,38.814 21.052,42.098 17.149,40.269C11.641,37.692 12.192,30.769 20.243,26.315C16.149,32.83 18.611,37.501 22.718,34.122C25.071,32.19 25.445,30.776 26.907,31.068C28.076,31.306 28.512,31.816 28.022,32.911ZM28.811,29.457C22.528,31.062 17.278,29.742 16.272,25.547C14.857,19.631 20.61,15.741 29.11,19.264C21.467,20.12 19.352,24.955 24.554,26.064C27.532,26.696 28.872,26.111 29.552,27.437C30.096,28.498 29.967,29.164 28.811,29.457Z\"/></svg>";

const ICONS = {
  drawer: '<path d="M4 8h16M4 16h16"/>',
  panelLeft: '<rect x="3.2" y="4" width="17.6" height="16" rx="3.2"/><path d="M9.2 4v16"/>',
  home: '<path d="M4 11.5 12 4l8 7.5V20a1 1 0 0 1-1 1h-5v-6h-4v6H5a1 1 0 0 1-1-1z"/>',
  homeFilled: '<path d="M4 11.5 12 4l8 7.5V20a1 1 0 0 1-1 1h-5v-6h-4v6H5a1 1 0 0 1-1-1z" fill="currentColor"/>',
  fourCircles: '<circle cx="8" cy="8" r="2.5"/><circle cx="16" cy="8" r="2.5"/><circle cx="8" cy="16" r="2.5"/><circle cx="16" cy="16" r="2.5"/>',
  voiceWave: '<path d="M5 10v4M9 7v10M13 4v16M17 8v8M21 11v2"/>',
  mic: '<rect x="9" y="3" width="6" height="11" rx="3"/><path d="M5 11a7 7 0 0 0 14 0M12 18v3"/>',
  plus: '<path d="M12 5v14M5 12h14"/>',
  arrowUp: '<path d="M12 19V5M6 11l6-6 6 6"/>',
  copy: '<rect x="9" y="9" width="11" height="11" rx="2.5"/><path d="M5 15V6.5A2.5 2.5 0 0 1 7.5 4H15"/>',
  check: '<path d="M5 12.5l4.5 4.5L19 7.5"/>',
  volume: '<path d="M4 9.5v5h3.5l4.5 3.8V5.7L7.5 9.5H4z"/><path d="M15.8 8.8a4.6 4.6 0 0 1 0 6.4M18.4 6.4a8 8 0 0 1 0 11.2"/>',
  volumeOff: '<path d="M4 9.5v5h3.5l4.5 3.8V5.7L7.5 9.5H4z"/><path d="M16 9.5l5 5M21 9.5l-5 5"/>',
  thumbUp: '<path d="M7 11v9H4.5A1.5 1.5 0 0 1 3 18.5v-6A1.5 1.5 0 0 1 4.5 11H7zm0 0 4-7.2a1.9 1.9 0 0 1 3 1.7V9h4a2 2 0 0 1 2 2.3l-1.1 6.3A3 3 0 0 1 15.9 20H7"/>',
  thumbDown: '<path d="M17 13V4h2.5A1.5 1.5 0 0 1 21 5.5v6a1.5 1.5 0 0 1-1.5 1.5H17zm0 0-4 7.2a1.9 1.9 0 0 1-3-1.7V15H6a2 2 0 0 1-2-2.3l1.1-6.3A3 3 0 0 1 8.1 4H17"/>',
  refresh: '<path d="M20 11a8 8 0 0 0-14.6-4M4 4v4.5h4.5M4 13a8 8 0 0 0 14.6 4M20 20v-4.5h-4.5"/>',
  trash: '<path d="M4 7h16M9 7V4h6v3M6.5 7l1 13h9l1-13M10 11v5.5M14 11v5.5"/>',
  edit: '<path d="M4 20h4L19 9l-4-4L4 16v4z"/><path d="M13.5 6.5l4 4"/>',
  share: '<path d="M12 15V4M8 8l4-4 4 4M5 12v7a1.5 1.5 0 0 0 1.5 1.5h11A1.5 1.5 0 0 0 19 19v-7"/>',
  pin: '<path d="M9 3h6l-1 6 3.5 3.5H6.5L10 9 9 3zM12 12.5V21"/>',
  close: '<path d="M6 6l12 12M18 6L6 18"/>',
  search: '<circle cx="11" cy="11" r="6.5"/><path d="M20 20l-4.2-4.2"/>',
  settings: '<circle cx="12" cy="12" r="3"/><path d="M19.4 15a1.7 1.7 0 0 0 .34 1.87l.06.06a2 2 0 1 1-2.83 2.83l-.06-.06a1.7 1.7 0 0 0-1.87-.34 1.7 1.7 0 0 0-1 1.55V21a2 2 0 1 1-4 0v-.09a1.7 1.7 0 0 0-1.1-1.55 1.7 1.7 0 0 0-1.87.34l-.06.06a2 2 0 1 1-2.83-2.83l.06-.06a1.7 1.7 0 0 0 .34-1.87 1.7 1.7 0 0 0-1.55-1H3a2 2 0 1 1 0-4h.09a1.7 1.7 0 0 0 1.55-1.1 1.7 1.7 0 0 0-.34-1.87l-.06-.06a2 2 0 1 1 2.83-2.83l.06.06a1.7 1.7 0 0 0 1.87.34h.01a1.7 1.7 0 0 0 1-1.55V3a2 2 0 1 1 4 0v.09a1.7 1.7 0 0 0 1 1.55 1.7 1.7 0 0 0 1.87-.34l.06-.06a2 2 0 1 1 2.83 2.83l-.06.06a1.7 1.7 0 0 0-.34 1.87v.01a1.7 1.7 0 0 0 1.55 1H21a2 2 0 1 1 0 4h-.09a1.7 1.7 0 0 0-1.55 1z"/>',
  chevronDown: '<path d="M6 9l6 6 6-6"/>',
  chevronLeft: '<path d="M15 6l-6 6 6 6"/>',
  chevronRight: '<path d="M9 6l6 6-6 6"/>',
  dots: '<circle cx="5" cy="12" r="1.7" fill="currentColor" stroke="none"/><circle cx="12" cy="12" r="1.7" fill="currentColor" stroke="none"/><circle cx="19" cy="12" r="1.7" fill="currentColor" stroke="none"/>',
  warning: '<path d="M12 4 2.5 20h19L12 4zM12 10v4.5M12 17.2v.3"/>',
  image: '<rect x="3" y="4" width="18" height="16" rx="3.5"/><circle cx="8.5" cy="9.5" r="1.6"/><path d="M21 15.5l-5-5-8.5 9"/>',
  file: '<path d="M6 3h8l4 4v13a1 1 0 0 1-1 1H6a1 1 0 0 1-1-1V4a1 1 0 0 1 1-1zM14 3v4h4"/>',
  camera: '<path d="M4 8h3l2-3h6l2 3h3a1 1 0 0 1 1 1v10a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1V9a1 1 0 0 1 1-1z"/><circle cx="12" cy="13.5" r="3.4"/>',
  download: '<path d="M12 4v11M7 11l5 5 5-5M4 20h16"/>',
  zoomIn: '<circle cx="11" cy="11" r="6.5"/><path d="M20 20l-4.2-4.2M8.2 11h5.6M11 8.2v5.6"/>',
  zoomOut: '<circle cx="11" cy="11" r="6.5"/><path d="M20 20l-4.2-4.2M8.2 11h5.6"/>',
  sparkles: '<path d="M12 3l1.8 4.7L18.5 9.5l-4.7 1.8L12 16l-1.8-4.7L5.5 9.5l4.7-1.8L12 3zM19 15l.9 2.1L22 18l-2.1.9L19 21l-.9-2.1L16 18l2.1-.9L19 15zM5 14l.7 1.6L7.4 16l-1.7.7L5 18.3l-.7-1.6L2.6 16l1.7-.4L5 14z"/>',
  logout: '<path d="M10 4H6a2 2 0 0 0-2 2v12a2 2 0 0 0 2 2h4M14 8l4 4-4 4M18 12H9"/>'
};

function icon(name, size = 24) {
  return `<svg class="ic" width="${size}" height="${size}" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${ICONS[name] || ''}</svg>`;
}

function h(tag, attrs = {}, ...children) {
  const el = document.createElement(tag);
  for (const [k, v] of Object.entries(attrs || {})) {
    if (v == null || v === false) continue;
    if (k === 'class') el.className = v;
    else if (k === 'style') Object.assign(el.style, v);
    else if (k === 'html') el.innerHTML = v;
    else if (k === 'text') el.textContent = v;
    else if (k === 'value') el.value = v;
    else if (k.startsWith('on') && typeof v === 'function') el.addEventListener(k.slice(2), v);
    else el.setAttribute(k, v === true ? '' : String(v));
  }
  for (const c of children.flat(Infinity)) {
    if (c == null || c === false) continue;
    el.append(c instanceof Node ? c : document.createTextNode(String(c)));
  }
  return el;
}

function weekdayGreeting() {
  const names = ['星期日', '星期一', '星期二', '星期三', '星期四', '星期五', '星期六'];
  return (names[new Date().getDay()] || '今天') + '愉快';
}

function formatBytes(n) {
  if (!n || n < 0) return '0 B';
  const units = ['B', 'KB', 'MB', 'GB'];
  let i = 0, v = n;
  while (v >= 1024 && i < units.length - 1) { v /= 1024; i++; }
  return (i === 0 ? Math.round(v) : v.toFixed(1)) + ' ' + units[i];
}

const isAwaiting = m => m.role === 'ASSISTANT' && (m.status === 'THINKING' || m.status === 'STREAMING');

// ---------- 状态 ----------
const S = {
  token: '', device: '', ready: false, view: 'chat', settingsFrom: 'chat',
  settings: DEFAULT_SETTINGS(),
  conversations: [], usage: {}, revision: -1, base: null,
  activeId: null,
  streaming: new Map(),        // `${convId}:${msgId}` -> { controller, convId, msgId }
  recovering: new Set(),
  pendingImages: new Set(),
  pending: [],                 // 待发送附件
  composerText: '',
  syncing: false, syncQueued: false, syncError: '',
  drawerOpen: false, drawerSearch: false, drawerQuery: '', sideCollapsed: false,
  moreQuery: '',
  renderedConv: undefined, lastRenderSig: '', stickBottom: true,
  viewer: null, speakingId: null,
  settingsFromMore: false,
  singularity: { density: 1, sound: true }   // 仅保存在此浏览器的奇点展示偏好
};

let singularity = null;

const desktopMQ = window.matchMedia('(min-width: 900px)');
const isDesktop = () => desktopMQ.matches;

class ApiError extends Error {
  constructor(message, status) { super(message); this.status = status; }
}

async function api(path, { method = 'GET', body, signal, rawBody = false } = {}) {
  const headers = { 'X-ChatTPG': '1' };
  if (S.token) headers.Authorization = 'Bearer ' + S.token;
  let payload = body;
  if (body !== undefined && !rawBody) {
    headers['Content-Type'] = 'application/json';
    payload = JSON.stringify(body);
  }
  let res;
  try {
    res = await fetch('/api/' + path, { method, headers, body: payload, signal, cache: 'no-store' });
  } catch (e) {
    if (e?.name === 'AbortError') throw e;
    throw new ApiError('网络连接失败', 0);
  }
  if (res.status === 401) throw new ApiError('令牌无效或已失效', 401);
  return res;
}

// ---------- 本地持久化 ----------
function saveLocal() {
  try {
    localStorage.setItem(LS.state, JSON.stringify({ revision: S.revision, conversations: S.conversations, settings: S.settings, usage: S.usage }));
  } catch { /* 超出配额时仅保留在内存中 */ }
}
function saveBase() {
  try { if (S.base) localStorage.setItem(LS.base, JSON.stringify(S.base)); } catch {}
}
function loadLocal() {
  try {
    const raw = localStorage.getItem(LS.state);
    if (raw) {
      const st = normalizeState(JSON.parse(raw));
      S.conversations = st.conversations;
      if (st.settings) S.settings = st.settings;
      S.usage = st.usage; S.revision = st.revision;
    }
  } catch {}
  try {
    const b = localStorage.getItem(LS.base);
    if (b) S.base = normalizeState(JSON.parse(b));
  } catch {}
  if (!S.settings) S.settings = DEFAULT_SETTINGS();
  // 一次性迁移到默认「回车发送、Shift+回车换行」，之后仍可在设置中关闭。
  if (localStorage.getItem('chattpg.enterSendMigrated.v2') !== '1') {
    S.settings = { ...S.settings, enterToSend: true };
    try { localStorage.setItem('chattpg.enterSendMigrated.v2', '1'); } catch {}
    saveLocal();
  }
  S.device = localStorage.getItem(LS.device) || '';
  if (!S.device) { S.device = uuid(); try { localStorage.setItem(LS.device, S.device); } catch {} }
}

function readTokenFromUrl() {
  const url = new URL(location.href);
  let token = url.searchParams.get('token') || '';
  const hash = url.hash.startsWith('#') ? url.hash.slice(1) : '';
  if (!token && hash) {
    const hp = new URLSearchParams(hash);
    token = hp.get('token') || '';
  }
  if (token) {
    url.searchParams.delete('token');
    if (hash) url.hash = '';
    history.replaceState(null, '', url.pathname + (url.search || ''));
    return token.trim();
  }
  return '';
}

// ---------- 主题与奇点背景 ----------
function resolvedDark() {
  const mode = S.settings?.themeMode || 'DARK';
  if (mode === 'LIGHT') return false;
  if (mode === 'SYSTEM') return window.matchMedia('(prefers-color-scheme: dark)').matches;
  return true;
}
function applyTheme() {
  const dark = resolvedDark();
  document.documentElement.dataset.theme = dark ? 'dark' : 'light';
  $('theme-color')?.setAttribute('content', dark ? '#05060c' : '#f4f0e8');
  const fs = clamp(Number(S.settings?.fontScale) || 1, 0.8, 1.35);
  document.documentElement.style.setProperty('--fs', String(fs));
  singularity?.syncTheme(dark);
}
function loadSingularityPrefs() {
  const defaults = { density: 1, sound: true };
  try {
    const raw = JSON.parse(localStorage.getItem(LS.singularity) || 'null');
    if (raw && typeof raw === 'object') {
      const density = Number(raw.density);
      return { density: [0.45, 1, 1.5].includes(density) ? density : 1, sound: raw.sound !== false };
    }
  } catch {}
  return defaults;
}
function saveSingularityPrefs() {
  try { localStorage.setItem(LS.singularity, JSON.stringify(S.singularity)); } catch {}
}
function updateSoundButton() {
  const btn = $('btn-sound');
  if (!btn) return;
  const on = S.singularity.sound !== false;
  btn.innerHTML = icon(on ? 'volume' : 'volumeOff', 18);
  btn.setAttribute('aria-label', on ? '关闭奇点音效' : '开启奇点音效');
  btn.title = on ? '关闭奇点音效' : '开启奇点音效';
}
function setSingularityDensity(value) {
  S.singularity = { ...S.singularity, density: Number(value) || 1 };
  saveSingularityPrefs();
  singularity?.setDensity(S.singularity.density);
}
function setSingularitySound(enabled) {
  S.singularity = { ...S.singularity, sound: !!enabled };
  saveSingularityPrefs();
  singularity?.setSoundEnabled(S.singularity.sound);
  updateSoundButton();
}
function scheduleSingularityResize() {
  requestAnimationFrame(() => singularity?.resize());
}

// ---------- 附件 Blob 缓存 ----------
const blobUrls = new Map();
const blobPromises = new Map();
function blobUrl(uri) {
  if (!uri || !uri.startsWith('blob:')) return Promise.reject(new Error('附件地址无效'));
  const sha = uri.slice(5);
  if (blobUrls.has(sha)) return Promise.resolve(blobUrls.get(sha));
  if (!blobPromises.has(sha)) {
    blobPromises.set(sha, (async () => {
      const res = await api('files/' + sha);
      if (!res.ok) throw new ApiError('附件不存在', res.status);
      const url = URL.createObjectURL(await res.blob());
      blobUrls.set(sha, url);
      return url;
    })().catch(e => { blobPromises.delete(sha); throw e; }));
  }
  return blobPromises.get(sha);
}

const imgObserver = new IntersectionObserver(entries => {
  for (const entry of entries) {
    if (entry.isIntersecting) { imgObserver.unobserve(entry.target); hydrateImage(entry.target); }
  }
}, { rootMargin: '320px' });

async function hydrateImage(img) {
  const uri = img.dataset.uri;
  if (!uri) return;
  try {
    const url = await blobUrl(uri);
    if (!img.isConnected) return;
    img.src = url;
    img.classList.add('loaded');
    img.addEventListener('load', () => {
      if (S.view === 'chat' && S.stickBottom) { scrollToBottom(); updateScrollButton(); }
    }, { once: true });
  } catch {
    img.classList.add('failed');
    img.alt = (img.alt || '图片') + '（加载失败）';
  }
}

// ---------- 同步引擎 ----------
let syncInterval = 0, syncTimer = 0;

function scheduleSync(delay = 250) {
  clearTimeout(syncTimer);
  syncTimer = setTimeout(() => { syncTimer = 0; syncNow(); }, delay);
}

function wireMessage(m) {
  return {
    id: m.id, role: m.role, content: m.content, createdAt: m.createdAt,
    attachments: (m.attachments || []).map(a => ({ id: a.id, kind: a.kind, uri: a.uri, name: a.name, mimeType: a.mimeType || '', sizeBytes: a.sizeBytes || 0, caption: a.caption || '' })),
    status: m.status, feedback: [-1, 0, 1].includes(m.feedback) ? m.feedback : 0, reasoning: m.reasoning || '',
    errorMessage: typeof m.errorMessage === 'string' ? m.errorMessage : null, modelLabel: m.modelLabel || ''
  };
}

function wireSnapshot() {
  return {
    revision: S.revision,
    conversations: S.conversations.map(c => ({
      id: c.id, title: c.title, updatedAt: c.updatedAt, pinned: !!c.pinned, archived: !!c.archived,
      messages: c.messages.filter(m => !isAwaiting(m)).map(wireMessage)
    })),
    // 主题是每台设备的本地偏好：同步载荷固定用 DARK 占位，避免手机与网页端互相覆盖主题。
    settings: { ...S.settings, themeMode: 'DARK' },
    usage: { ...S.usage }
  };
}

function syncStatusText() {
  if (S.syncing) return '正在同步…';
  if (S.syncError) return '同步失败：' + S.syncError;
  if (S.revision >= 0) return `已同步 · 服务端版本 ${S.revision}`;
  return '尚未同步';
}
function updateSyncIndicator() {
  const el = document.getElementById('sync-status-text');
  if (el) el.textContent = syncStatusText();
  const dot = document.getElementById('drawer-sync-dot');
  if (dot) dot.classList.toggle('error', !!S.syncError);
}

async function syncNow() {
  if (!S.token || !S.ready) return;
  if (S.syncing) { S.syncQueued = true; return; }
  S.syncing = true; S.syncError = '';
  updateSyncIndicator();
  let ok = false, failure = null;
  try {
    for (let attempt = 0; attempt < 4; attempt++) {
      let snapshot = wireSnapshot();
      const before = S.base ? normalizeState(S.base) : emptyWire();
      const res = await api(`state?since=${before.revision}`);
      const remote = res.status === 204 ? before : normalizeState(await res.json());
      if (res.status !== 204 && remote.revision < before.revision) {
        // 服务端版本回退意味着数据库被重建或恢复过：服务端数据为准，同时保留本机尚未上传成功的全新会话。
        const keptNew = snapshot.conversations.filter(c =>
          !before.conversations.some(bc => bc.id === c.id) && !remote.conversations.some(rc => rc.id === c.id));
        const localTheme = S.settings?.themeMode || 'DARK';
        S.conversations = [...keptNew, ...remote.conversations].sort((a, b) => b.updatedAt - a.updatedAt);
        S.settings = { ...(remote.settings || S.settings), themeMode: localTheme };
        S.usage = remote.usage;
        S.revision = remote.revision;
        S.base = remote;
        saveLocal(); saveBase();
        applyTheme();
        if (S.activeId && !S.conversations.some(c => c.id === S.activeId)) S.activeId = null;
        renderAfterSync();
        toast('服务端数据已重置，已重新对齐');
        // 把保留下来的新会话写回服务端
        S.syncing = false;
        S.syncQueued = false;
        if (keptNew.length) { scheduleSync(30); return; }
        ok = true;
        break;
      }
      const merged = mergeState(before, snapshot, remote);
      let wire;
      if (!eq(merged, remote)) {
        merged.revision = remote.revision;
        let put = await api('state', { method: 'PUT', body: merged });
        if (put.status === 409) { await sleep(120 + attempt * 180); continue; }
        if (put.status === 422) {
          // 本地缓存引用了服务端已不存在的附件（例如服务端清理过未引用文件）：保留元数据并标记 missing 后重试。
          const remoteBlobs = new Set();
          for (const c of remote.conversations) for (const m of c.messages) for (const a of (m.attachments || [])) {
            if (a.uri?.startsWith('blob:')) remoteBlobs.add(a.uri);
          }
          const sanitized = JSON.parse(JSON.stringify(merged));
          let changed = false;
          for (const c of sanitized.conversations) {
            for (const m of c.messages) {
              const next = m.attachments.map(a =>
                (a.uri === 'missing' || (a.uri?.startsWith('blob:') && remoteBlobs.has(a.uri))) ? a : { ...a, uri: 'missing' });
              if (!eq(next, m.attachments)) { m.attachments = next; changed = true; }
            }
          }
          if (changed) {
            put = await api('state', { method: 'PUT', body: sanitized });
            if (put.status === 409) { await sleep(120 + attempt * 180); continue; }
            if (put.ok) {
              const saved = await put.json();
              wire = { ...sanitized, revision: saved.revision };
            }
          }
        }
        if (!wire) {
          if (!put.ok) {
            let msg = `HTTP ${put.status}`;
            try { msg = (await put.json()).error || msg; } catch {}
            throw new ApiError(msg, put.status);
          }
          const saved = await put.json();
          wire = { ...merged, revision: saved.revision };
        }
      } else {
        wire = remote;
      }
      // 用合并后的服务端状态重放本地实时状态（保留正在生成的回复；附件以服务端确认为准）
      const live = { revision: S.revision, conversations: S.conversations, settings: S.settings, usage: S.usage };
      const rebased = mergeState(snapshot, live, wire);
      for (const c of rebased.conversations) {
        const wc = wire.conversations.find(x => x.id === c.id);
        if (!wc) continue;
        for (const m of c.messages) {
          const wm = wc.messages.find(x => x.id === m.id);
          if (!wm || isAwaiting(m)) continue;
          if (m.attachments.some(a => a.uri?.startsWith('blob:')) && wm.attachments.some(a => a.uri === 'missing')) {
            m.attachments = wm.attachments;
          }
        }
      }
      const localTheme = S.settings?.themeMode || 'DARK';
      S.conversations = rebased.conversations;
      S.settings = { ...(rebased.settings || S.settings), themeMode: localTheme };
      S.usage = rebased.usage;
      S.revision = wire.revision;
      S.base = wire;
      saveLocal(); saveBase();
      applyTheme();
      if (S.activeId && !S.conversations.some(c => c.id === S.activeId)) S.activeId = null;
      renderAfterSync();
      ok = true;
      break;
    }
    if (!ok) { failure = '保存冲突，稍后重试'; }
  } catch (e) {
    if (e?.status === 401) { showLogin('令牌无效或已失效，请重新输入'); return; }
    failure = e?.message || '无法连接服务端';
  } finally {
    S.syncing = false;
    S.syncError = failure || '';
    updateSyncIndicator();
  }
  if (S.syncQueued) { S.syncQueued = false; if (ok) syncNow(); }
}

function renderAfterSync() {
  if (!S.ready) return;
  if (S.view === 'chat') renderChatIfChanged();
  renderDrawer();
  renderTopbar();
  if (S.view === 'more') renderMore();
  updateSyncIndicator();
}

function persist() {
  saveLocal();
  scheduleSync();
}

function activeConversation() {
  return S.conversations.find(c => c.id === S.activeId) || null;
}
function activeSig() {
  const conv = activeConversation();
  return conv ? JSON.stringify(conv.messages) : '';
}
function activeGenerating() {
  const conv = activeConversation();
  return conv ? conv.messages.find(isAwaiting) || null : null;
}
function findMessage(convId, msgId) {
  return S.conversations.find(c => c.id === convId)?.messages.find(m => m.id === msgId) || null;
}
function findMessageAnywhere(msgId) {
  for (const c of S.conversations) {
    const m = c.messages.find(x => x.id === msgId);
    if (m) return m;
  }
  return null;
}
function updateMessage(convId, msgId, fn) {
  const conv = S.conversations.find(c => c.id === convId);
  const idx = conv?.messages.findIndex(m => m.id === msgId) ?? -1;
  if (!conv || idx < 0) return;
  const messages = conv.messages.slice();
  messages[idx] = fn(messages[idx]);
  S.conversations = S.conversations.map(c => c.id === convId ? { ...c, messages } : c);
}
function updateConversation(convId, fn) {
  S.conversations = S.conversations.map(c => c.id === convId ? fn(c) : c);
}
function bumpUsage() {
  const d = new Date();
  const day = `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
  const key = `${day}:${S.device}`;
  S.usage = { ...S.usage, [key]: Math.min(2147483647, (S.usage[key] || 0) + 1) };
}

// ---------- 消息渲染 ----------
function isNearBottom() {
  const list = $('messages');
  return list.scrollHeight - list.scrollTop - list.clientHeight < 96;
}
function scrollToBottom(instant = true) {
  const list = $('messages');
  if (instant) list.scrollTop = list.scrollHeight;
  else list.scrollTo({ top: list.scrollHeight, behavior: 'smooth' });
}
function updateScrollButton() {
  const conv = activeConversation();
  const has = !!(conv && conv.messages.length);
  $('btn-scroll-bottom').hidden = !(has && !isNearBottom());
}

function reasoningNode(msg) {
  return h('div', { class: 'reasoning' },
    h('button', { class: 'reasoning-toggle', type: 'button', 'data-action': 'toggle-reasoning', html: '<span>思考过程</span>' + icon('chevronDown', 14) }),
    h('div', { class: 'reasoning-body', text: msg.reasoning }));
}

function errorNode(msg) {
  return h('div', { class: 'error-card' },
    h('div', { class: 'error-head' }, h('span', { html: icon('warning', 18) }), h('span', { text: '回复中断或连接失败' })),
    h('div', { class: 'error-msg', text: msg.errorMessage || '未知错误' }),
    h('button', { class: 'error-retry', type: 'button', 'data-action': 'regen', 'data-mid': msg.id, text: '重试' }));
}

function actionBtn(action, msg, iconName, label, extra = '') {
  return h('button', {
    class: `action-btn-i ${extra}`.trim(), type: 'button', 'data-action': action, 'data-mid': msg.id,
    'aria-label': label, title: label, html: icon(iconName, 17)
  });
}

function actionsNode(msg) {
  const speaking = S.speakingId === msg.id;
  return h('div', { class: 'actions' },
    actionBtn('copy', msg, 'copy', '复制'),
    actionBtn('speak', msg, speaking ? 'stop' : 'volume', speaking ? '停止朗读' : '朗读', speaking ? 'accent' : ''),
    actionBtn('up', msg, 'thumbUp', '有帮助', msg.feedback === 1 ? 'accent' : ''),
    actionBtn('down', msg, 'thumbDown', '没帮助', msg.feedback === -1 ? 'accent' : ''),
    actionBtn('regen', msg, 'refresh', '重新生成'));
}

function attachmentsNode(msg, attachments, side) {
  return h('div', { class: `msg-atts ${side}` }, attachments.map((a, idx) => {
    if (a.kind === 'IMAGE' && a.uri !== 'missing') {
      return h('button', {
        class: 'att-img', type: 'button', 'data-action': 'image', 'data-mid': msg.id, 'data-idx': idx,
        'aria-label': a.name || '查看图片', title: a.name || '查看图片'
      }, h('img', { class: 'lazy-img', 'data-uri': a.uri, alt: a.name || '图片' }));
    }
    return h('button', {
      class: 'att-file', type: 'button', 'data-action': 'file', 'data-mid': msg.id, 'data-idx': idx, title: a.name || '文件'
    },
      h('span', { class: 'att-file-icon', html: icon('file', 22) }),
      h('span', { class: 'att-file-meta' },
        h('span', { class: 'att-file-name', text: a.name || '文件' }),
        h('span', { class: 'att-file-size', text: a.uri === 'missing' ? '未上传' : formatBytes(a.sizeBytes) })));
  }));
}

function messageNode(msg) {
  if (msg.role === 'USER') {
    const parts = [];
    if (msg.attachments?.length) parts.push(attachmentsNode(msg, msg.attachments, 'user'));
    if (msg.content) parts.push(h('div', { class: 'bubble', text: msg.content }));
    parts.push(h('div', { class: 'msg-tools' },
      h('button', { class: 'msg-tool', type: 'button', 'data-action': 'menu', 'data-mid': msg.id, 'aria-label': '消息操作', title: '更多操作', html: icon('dots', 18) })));
    return h('div', { class: 'msg user', 'data-mid': msg.id }, ...parts);
  }
  const streaming = msg.status === 'STREAMING';
  const thinking = msg.status === 'THINKING' && !msg.content;
  const imagePending = S.pendingImages.has(msg.id) && (streaming || msg.status === 'THINKING');
  const done = msg.status === 'DONE' || msg.status === 'STOPPED' || msg.status === 'ERROR';
  return h('div', { class: `msg assistant${streaming ? ' streaming' : ''}`, 'data-mid': msg.id },
    h('div', { class: 'ai-avatar', html: LOGO }),
    h('div', { class: 'ai-body' },
      h('div', { class: 'thinking', hidden: !thinking },
        h('span', { class: 'shimmer', text: '正在思考…' })),
      (msg.reasoning && S.settings.showReasoning !== false) ? reasoningNode(msg) : null,
      h('div', { class: `md${streaming ? ' live' : ''}`, html: renderMarkdown(msg.content) }),
      msg.attachments?.length ? attachmentsNode(msg, msg.attachments, 'assistant') : null,
      h('div', { class: 'image-pending', hidden: !imagePending },
        h('span', { class: 'shimmer', text: '正在生成图片…' })),
      msg.status === 'STOPPED' ? h('div', { class: 'stopped', text: '已停止生成' }) : null,
      msg.status === 'ERROR' ? errorNode(msg) : null,
      done ? actionsNode(msg) : null));
}

function refreshLiveMessage(msg) {
  const node = document.querySelector(`#messages .msg[data-mid="${CSS.escape(msg.id)}"]`);
  if (!node) return;
  const streaming = msg.status === 'STREAMING';
  node.classList.toggle('streaming', streaming);
  const md = node.querySelector('.md');
  if (md) {
    if (md.dataset.shown !== msg.content) {
      md.innerHTML = renderMarkdown(msg.content);
      md.dataset.shown = msg.content;
    }
    md.classList.toggle('live', streaming);
  }
  const thinking = node.querySelector('.thinking');
  if (thinking) thinking.hidden = !(msg.status === 'THINKING' && !msg.content);
  const pending = node.querySelector('.image-pending');
  if (pending) pending.hidden = !(S.pendingImages.has(msg.id) && (streaming || msg.status === 'THINKING'));
  node.querySelectorAll('img.lazy-img').forEach(img => { if (!img.src) imgObserver.observe(img); });
  S.lastRenderSig = activeSig();
}

function renderMessages() {
  const conv = activeConversation();
  const list = $('messages');
  const msgs = conv ? conv.messages : [];
  const stick = S.stickBottom || isNearBottom();
  S.renderedConv = conv?.id ?? null;
  S.lastRenderSig = activeSig();
  const nodes = msgs.map(messageNode);
  // 重建前记录当前滚动位置对应的消息，避免用户翻阅时跳动
  list.replaceChildren(...nodes);
  list.querySelectorAll('img.lazy-img').forEach(img => imgObserver.observe(img));
  if (stick) requestAnimationFrame(() => { list.scrollTop = list.scrollHeight; updateScrollButton(); });
  else updateScrollButton();
}

function renderChatIfChanged() {
  if (!S.ready) return;
  const conv = activeConversation();
  const sig = activeSig();
  if ((conv?.id ?? null) !== S.renderedConv || sig !== S.lastRenderSig) renderChat();
  else syncInput();
}

function renderChat() {
  const conv = activeConversation();
  if (!conv && S.activeId) S.activeId = null;
  const msgs = conv ? conv.messages : [];
  const greeting = $('greeting'), wrap = $('messages-wrap');
  $('chat-view').classList.toggle('is-empty', !msgs.length);
  if (!msgs.length) {
    greeting.hidden = false; wrap.hidden = true;
    $('messages').replaceChildren();
    S.renderedConv = null; S.lastRenderSig = '';
    scheduleSingularityResize();
  } else {
    greeting.hidden = true; wrap.hidden = false;
    renderMessages();
  }
  syncInput();
  updateScrollButton();
}

// ---------- 发送、流式接收与恢复 ----------
function newMessage(role, content, id, createdAt, attachments) {
  return { id, role, content, createdAt, attachments: attachments || [], status: 'DONE', feedback: 0, reasoning: '', errorMessage: null, modelLabel: '' };
}
function deriveTitle(prompt, attachments) {
  if (prompt.trim()) {
    const first = prompt.split('\n')[0].trim();
    return first.length > 18 ? first.slice(0, 18) + '…' : first;
  }
  return attachments.some(a => a.kind === 'IMAGE') ? '图片讨论' : '附件对话';
}
function buildSystemInstruction(persona = {}) {
  let out = '';
  if (persona.nickname?.trim()) out += `昵称：${persona.nickname.trim()}\n`;
  if (persona.occupation?.trim()) out += `职业：${persona.occupation.trim()}\n`;
  if (persona.personality === 'witty') out += '风格：幽默风趣\n';
  else if (persona.personality === 'concise') out += '风格：简洁干练\n';
  else if (persona.personality === 'empathetic') out += '风格：温暖共情\n';
  if (persona.customInstructions?.trim()) out += `自定义指令：${persona.customInstructions.trim()}\n`;
  return out;
}
function toAttachment(a) {
  return {
    id: String(a.id ?? a.uri ?? uuid()), kind: 'IMAGE', uri: String(a.uri ?? ''),
    name: String(a.name ?? '图片'), mimeType: String(a.mimeType ?? ''),
    sizeBytes: Number.isFinite(a.sizeBytes) ? a.sizeBytes : 0, caption: ''
  };
}

function sendCurrent(overrideText) {
  const text = overrideText ?? S.composerText;
  const prompt = text.trim();
  if (S.pending.some(p => !p.uri)) { toast('请等待附件上传完成，或重试失败的附件'); return; }
  const attachments = overrideText != null ? [] : S.pending.filter(p => p.uri).map(p => ({
    id: p.id, kind: p.kind, uri: p.uri, name: p.name, mimeType: p.mimeType || '', sizeBytes: p.sizeBytes || 0, caption: ''
  }));
  if (!prompt && !attachments.length) return;
  const existing = activeConversation();
  if (existing && existing.messages.some(isAwaiting)) stopGenerating(existing.id);
  const convId = existing?.id ?? uuid();
  const now = Date.now();
  const userMsg = newMessage('USER', prompt, uuid(), now, attachments);
  const assistantMsg = newMessage('ASSISTANT', '', uuid(), now + 1, []);
  assistantMsg.status = 'THINKING';
  assistantMsg.modelLabel = S.settings.selectedModel || 'ChatTPG 5.2';
  if (overrideText == null) {
    for (const p of S.pending) { p.xhr?.abort(); if (p.previewUrl) URL.revokeObjectURL(p.previewUrl); }
    S.pending = [];
    S.composerText = '';
    renderTray();
  }
  if (existing) {
    updateConversation(convId, c => ({ ...c, messages: [...c.messages, userMsg, assistantMsg], updatedAt: now, archived: false }));
  } else {
    S.conversations = [{ id: convId, title: deriveTitle(prompt, attachments), messages: [userMsg, assistantMsg], updatedAt: now, pinned: false, archived: false }, ...S.conversations];
  }
  S.activeId = convId;
  S.stickBottom = true;
  S.view = 'chat';
  bumpUsage();
  persist();
  if (S.view !== 'chat') renderAll();
  closeDrawer();
  renderTopbar(); renderView(); renderDrawer(); renderTabbar();
  launchStream(convId, assistantMsg.id);
}

async function launchStream(convId, assistantId) {
  const key = `${convId}:${assistantId}`;
  S.streaming.get(key)?.controller?.abort();
  const controller = new AbortController();
  S.streaming.set(key, { controller, convId, msgId: assistantId });
  const leave = () => { const cur = S.streaming.get(key); if (cur && cur.controller === controller) S.streaming.delete(key); };
  try {
    const conv = S.conversations.find(c => c.id === convId);
    const idx = conv?.messages.findIndex(m => m.id === assistantId) ?? -1;
    if (!conv || idx <= 0) { leave(); return; }
    const user = conv.messages[idx - 1];
    const prior = conv.messages.slice(0, idx - 1);
    const settings = S.settings;
    const persona = settings.persona || {};
    const body = {
      resumable: true,
      conversation_id: convId,
      message_id: assistantId,
      prompt: user.content,
      model: MODEL_IDS[settings.selectedModel] || settings.selectedModel || '',
      system_instruction: buildSystemInstruction(persona),
      history: persona.referenceHistory === false ? [] : prior.slice(-20).map(m => ({ role: m.role === 'USER' ? 'user' : 'assistant', content: m.content })),
      enable_memory: persona.enableMemory !== false,
      reference_history: persona.referenceHistory !== false,
      attachments: (user.attachments || []).filter(a => a.uri?.startsWith('blob:')).map(a => ({ name: a.name, mimeType: a.mimeType || '', uri: a.uri }))
    };
    let res;
    try {
      res = await api('chat', { method: 'POST', body, signal: controller.signal });
    } catch (e) {
      leave();
      if (controller.signal.aborted) return;
      scheduleRecover();
      return;
    }
    if (!res.ok) {
      if (res.status === 409) { leave(); scheduleRecover(); return; }
      let msg = `HTTP ${res.status}`;
      try { msg = (await res.json()).error || msg; } catch {}
      failMessage(convId, assistantId, msg);
      leave();
      return;
    }
    const reader = res.body.pipeThrough(new TextDecoderStream()).getReader();
    let buffer = '', text = findMessage(convId, assistantId)?.content || '', settled = false, scheduled = false;
    const flushDom = () => {
      scheduled = false;
      const cur = findMessage(convId, assistantId);
      if (cur) refreshLiveMessage(cur);
      if (S.settings.autoScrollStream !== false && S.stickBottom && cur === activeGenerating()) scrollToBottom();
    };
    const touch = () => {
      updateMessage(convId, assistantId, m => { m.content = text; return m; });
      if (!scheduled) { scheduled = true; setTimeout(flushDom, 50); }
    };
    while (true) {
      const { value, done } = await reader.read();
      if (done) break;
      buffer += value;
      let nl;
      while ((nl = buffer.indexOf('\n')) >= 0) {
        const line = buffer.slice(0, nl);
        buffer = buffer.slice(nl + 1);
        if (!line.trim()) continue;
        let ev;
        try { ev = JSON.parse(line); } catch { continue; }
        if (ev.error) {
          settled = true;
          updateMessage(convId, assistantId, m => { m.content = text; m.status = 'ERROR'; m.errorMessage = String(ev.error); return m; });
          break;
        }
        if (ev.done) { settled = true; break; }
        if (typeof ev.delta === 'string') {
          if (!ev.delta) continue;
          const cur = findMessage(convId, assistantId);
          if (cur && cur.status === 'THINKING') updateMessage(convId, assistantId, m => { m.status = 'STREAMING'; return m; });
          text += ev.delta;
          touch();
        } else if (ev.status === 'image') {
          S.pendingImages.add(assistantId);
          updateMessage(convId, assistantId, m => {
            if (m.status === 'THINKING') { m.status = 'STREAMING'; m.content = text; }
            return m;
          });
          const cur = findMessage(convId, assistantId);
          if (cur) refreshLiveMessage(cur);
          if (S.view === 'chat') renderChat();
        } else if (ev.attachment) {
          S.pendingImages.delete(assistantId);
          const att = toAttachment(ev.attachment);
          updateMessage(convId, assistantId, m => {
            m.content = text;
            if (m.status === 'THINKING') m.status = 'STREAMING';
            m.attachments = [...m.attachments, att];
            return m;
          });
          if (S.view === 'chat' && convId === S.activeId) renderChat();
        }
      }
      if (settled) break;
    }
    try { await reader.cancel(); } catch {}
    S.pendingImages.delete(assistantId);
    if (settled) {
      updateMessage(convId, assistantId, m => {
        if (m.status === 'ERROR') return m;
        m.content = text;
        if (!m.content && !m.attachments.length) m.content = '（本次回复为空）';
        m.status = 'DONE';
        return m;
      });
      leave();
      renderAfterReply(convId);
      return;
    }
    leave();
    scheduleRecover();
  } catch (e) {
    leave();
    S.pendingImages.delete(assistantId);
    if (e?.name === 'AbortError') return;
    if (e?.status === 401) { showLogin('令牌无效或已失效，请重新输入'); return; }
    scheduleRecover();
  }
}

function failMessage(convId, msgId, message) {
  S.pendingImages.delete(msgId);
  updateMessage(convId, msgId, m => { m.status = 'ERROR'; m.errorMessage = message; return m; });
  renderAfterReply(convId);
}

function renderAfterReply(convId) {
  if (S.view === 'chat' && convId === S.activeId) renderChat();
  renderDrawer();
  persist();
  scheduleSync(60);
}

function stopGenerating(convId = S.activeId) {
  const conv = S.conversations.find(c => c.id === convId);
  if (!conv) return;
  const live = [...conv.messages].reverse().find(isAwaiting);
  if (!live) return;
  const key = `${convId}:${live.id}`;
  const entry = S.streaming.get(key);
  if (entry) { entry.controller.abort(); S.streaming.delete(key); }
  S.pendingImages.delete(live.id);
  updateMessage(convId, live.id, m => { m.status = 'STOPPED'; return m; });
  api('chat/cancel', { method: 'POST', body: { conversation_id: convId, message_id: live.id } }).catch(() => {});
  persist();
  if (S.view === 'chat' && convId === S.activeId) renderChat();
  renderDrawer();
}

let recovering = false;
let recoverTimer = 0;
function scheduleRecover(delay = 1400) {
  clearTimeout(recoverTimer);
  recoverTimer = setTimeout(() => { recoverTimer = 0; recoverReplies(); }, delay);
}

async function recoverReplies() {
  if (recovering || !S.ready) return;
  const awaiting = [];
  for (const c of S.conversations) for (const m of c.messages) if (isAwaiting(m)) awaiting.push({ conv: c, msg: m });
  if (!awaiting.length) return;
  recovering = true;
  try {
    for (const { conv, msg } of awaiting) {
      const key = `${conv.id}:${msg.id}`;
      if (S.streaming.has(key) || S.recovering.has(key)) continue;
      S.recovering.add(key);
      try {
        const res = await api(`chat/result?conversation_id=${encodeURIComponent(conv.id)}&message_id=${encodeURIComponent(msg.id)}`);
        if (res.status === 202) continue;
        const cur = findMessage(conv.id, msg.id);
        if (!cur || !isAwaiting(cur)) continue;
        if (res.status === 404) {
          updateMessage(conv.id, msg.id, x => { x.status = 'ERROR'; x.errorMessage = '回复中断，服务端没有可恢复的结果，请重试'; return x; });
          S.pendingImages.delete(msg.id);
          renderAfterReply(conv.id);
          continue;
        }
        if (!res.ok) continue;
        const data = await res.json();
        updateMessage(conv.id, msg.id, x => {
          x.content = data.content || '';
          x.attachments = (data.attachments || []).map(toAttachment);
          if (data.error) { x.status = 'ERROR'; x.errorMessage = String(data.error); }
          else {
            x.status = 'DONE';
            if (!x.content && !x.attachments.length) x.content = '（本次回复为空）';
          }
          return x;
        });
        S.pendingImages.delete(msg.id);
        renderAfterReply(conv.id);
      } catch (e) {
        if (e?.status === 401) return;
      } finally {
        S.recovering.delete(key);
      }
    }
  } finally {
    recovering = false;
  }
}

function regenerate(messageId) {
  const before = activeConversation();
  if (!before) return;
  stopGenerating(before.id);
  const conv = activeConversation();
  const idx = conv?.messages.findIndex(m => m.id === messageId) ?? -1;
  if (!conv || idx < 0) return;
  let userIdx = idx;
  if (conv.messages[idx].role !== 'USER') {
    userIdx = -1;
    for (let i = idx; i >= 0; i--) if (conv.messages[i].role === 'USER') { userIdx = i; break; }
  }
  if (userIdx < 0) return;
  const assistant = newMessage('ASSISTANT', '', uuid(), Date.now(), []);
  assistant.status = 'THINKING';
  assistant.modelLabel = S.settings.selectedModel || 'ChatTPG 5.2';
  const kept = conv.messages.slice(0, userIdx + 1);
  updateConversation(conv.id, c => ({ ...c, messages: [...kept, assistant], updatedAt: Date.now() }));
  S.stickBottom = true;
  persist();
  if (S.view === 'chat') renderChat();
  launchStream(conv.id, assistant.id);
}

function editAndResend(userMsgId, newText) {
  const text = newText.trim();
  const before = activeConversation();
  if (!before || !text) return;
  stopGenerating(before.id);
  const conv = activeConversation();
  const idx = conv?.messages.findIndex(m => m.id === userMsgId && m.role === 'USER') ?? -1;
  if (!conv || idx < 0) return;
  const assistant = newMessage('ASSISTANT', '', uuid(), Date.now(), []);
  assistant.status = 'THINKING';
  assistant.modelLabel = S.settings.selectedModel || 'ChatTPG 5.2';
  const edited = { ...conv.messages[idx], content: text };
  const kept = [...conv.messages.slice(0, idx), edited];
  updateConversation(conv.id, c => ({ ...c, messages: [...kept, assistant], updatedAt: Date.now() }));
  S.stickBottom = true;
  persist();
  if (S.view === 'chat') renderChat();
  launchStream(conv.id, assistant.id);
}

function deleteMessage(msgId) {
  const conv = activeConversation();
  if (!conv) return;
  const msg = conv.messages.find(m => m.id === msgId);
  if (!msg) return;
  if (isAwaiting(msg)) stopGenerating(conv.id);
  const latest = activeConversation();
  if (!latest) return;
  updateConversation(latest.id, c => ({ ...c, messages: c.messages.filter(m => m.id !== msgId) }));
  persist();
  if (S.view === 'chat') renderChat();
  renderDrawer();
}

function setFeedback(msgId, value) {
  const conv = activeConversation();
  if (!conv) return;
  updateMessage(conv.id, msgId, m => ({ ...m, feedback: m.feedback === value ? 0 : value }));
  persist();
  if (S.view === 'chat') renderChat();
}

// ---------- 会话操作 ----------
function selectConversation(id) {
  S.activeId = id;
  S.stickBottom = true;
  closeDrawer();
  S.view = 'chat';
  renderAll();
}
function newChat() {
  for (const p of S.pending) { p.xhr?.abort(); if (p.previewUrl) URL.revokeObjectURL(p.previewUrl); }
  S.pending = [];
  S.composerText = '';
  S.activeId = null;
  S.stickBottom = true;
  closeDrawer();
  S.view = 'chat';
  renderAll();
  renderTray();
  setTimeout(() => { try { $('input').focus(); } catch {} }, 30);
}
function renameConversation(id, title) {
  const clean = title.trim();
  if (!clean) return;
  updateConversation(id, c => ({ ...c, title: clean }));
  persist();
  renderDrawer();
  renderTopbar();
}
function togglePin(id) {
  updateConversation(id, c => ({ ...c, pinned: !c.pinned }));
  persist();
  renderDrawer();
}
function deleteConversation(id) {
  const removed = S.conversations.find(c => c.id === id);
  if (!removed) return;
  stopGenerating(id);
  S.conversations = S.conversations.filter(c => c.id !== id);
  if (S.activeId === id) S.activeId = null;
  persist();
  renderAll();
  toast(`已删除「${removed.title.slice(0, 10)}」`);
}
function formatConversationForShare(conv) {
  let out = `# ${conv.title}\n\n`;
  for (const m of conv.messages) {
    if (m.content?.trim()) out += `${m.role === 'USER' ? '**我**' : '**ChatTPG**'}：${m.content}\n\n`;
  }
  return out;
}
async function shareText(text) {
  if (navigator.share) {
    try { await navigator.share({ text }); return; } catch (e) { if (e?.name === 'AbortError') return; }
  }
  const ok = await copyText(text);
  toast(ok ? '已复制到剪贴板' : '分享失败');
}

// ---------- 输入区与附件上传 ----------
function syncInput() {
  const ta = $('input');
  if (ta.value !== S.composerText) ta.value = S.composerText;
  ta.style.height = 'auto';
  ta.style.height = Math.min(ta.scrollHeight, 132) + 'px';
  const comp = $('composer');
  comp.classList.toggle('empty', !S.composerText);
  comp.classList.toggle('has-text', !!S.composerText);
  renderActionButton();
}

function renderActionButton() {
  const btn = $('btn-action');
  const generating = !!activeGenerating();
  const uploading = S.pending.some(p => !p.uri);
  const hasInput = !!S.composerText.trim() || S.pending.length > 0;
  let mode;
  if (generating && !S.composerText.trim()) mode = 'stop';
  else if (hasInput && !uploading) mode = 'send';
  else if (generating) mode = 'stop';
  else if (uploading) mode = 'waiting';
  else mode = 'mic';
  if (btn.dataset.mode === mode) return;
  btn.dataset.mode = mode;
  btn.className = 'action-btn ' + mode;
  btn.innerHTML = mode === 'stop' ? '<span class="stop-square"></span>' : icon(mode === 'mic' ? 'mic' : 'arrowUp', mode === 'mic' ? 28 : 23);
  const labels = { stop: '停止生成', send: '发送', mic: '语音输入', waiting: '等待附件上传' };
  btn.setAttribute('aria-label', labels[mode]);
  btn.title = labels[mode];
}

function renderTray() {
  const tray = $('attach-tray');
  tray.hidden = S.pending.length === 0;
  tray.replaceChildren(...S.pending.map(p => {
    const kids = [];
    if (p.kind === 'IMAGE' && p.previewUrl) kids.push(h('img', { src: p.previewUrl, alt: p.name }));
    else kids.push(h('div', { class: 'tray-file', html: icon('file', 26) }));
    if (!p.uri && !p.error) {
      kids.push(h('div', { class: 'tray-progress', text: p.progress >= 99 ? '' : `${p.progress || 0}%` }));
      kids.push(h('div', { class: 'tray-bar' }, h('span', { style: { width: `${Math.max(4, p.progress || 0)}%` } })));
    }
    if (p.error) kids.push(h('button', { class: 'tray-retry', type: 'button', 'data-tray-retry': p.id, text: '重试' }));
    kids.push(h('button', { class: 'tray-remove', type: 'button', 'data-tray-remove': p.id, 'aria-label': '移除附件', title: '移除', html: icon('close', 14) }));
    return h('div', { class: `tray-item${p.error ? ' error' : ''}`, 'data-pid': p.id }, ...kids);
  }));
}

function addFiles(list) {
  const files = [...(list || [])].filter(Boolean);
  if (!files.length) return;
  let count = S.pending.length;
  let total = S.pending.reduce((n, p) => n + (p.sizeBytes || 0), 0);
  let rejected = false;
  for (const file of files) {
    if (count >= 8 || !file.size || file.size > 16 * 1024 * 1024 || total + file.size > 32 * 1024 * 1024) {
      rejected = true;
      continue;
    }
    const kind = (file.type || '').startsWith('image/') ? 'IMAGE' : 'FILE';
    const entry = {
      id: uuid(), name: file.name || (kind === 'IMAGE' ? '图片' : '文件'), mimeType: file.type || '',
      sizeBytes: file.size, kind, previewUrl: kind === 'IMAGE' ? URL.createObjectURL(file) : '',
      progress: 0, error: '', uri: '', file, xhr: null
    };
    S.pending.push(entry);
    count++; total += file.size;
    uploadEntry(entry);
  }
  if (rejected) toast('请选择非空文件，单件最多 16 MiB，合计最多 8 件、32 MiB');
  if (S.view !== 'chat') { S.view = 'chat'; renderAll(); }
  renderTray();
  syncInput();
}

function uploadEntry(entry) {
  entry.error = ''; entry.progress = 0;
  const xhr = new XMLHttpRequest();
  entry.xhr = xhr;
  xhr.open('POST', '/api/files');
  xhr.setRequestHeader('X-ChatTPG', '1');
  xhr.setRequestHeader('Authorization', 'Bearer ' + S.token);
  xhr.responseType = 'json';
  xhr.timeout = 120000;
  xhr.upload.onprogress = e => {
    if (!e.lengthComputable) return;
    entry.progress = Math.floor(99 * e.loaded / e.total);
    renderTray();
  };
  xhr.onload = () => {
    if (xhr.status === 401) { showLogin('令牌无效或已失效，请重新输入'); return; }
    if (xhr.status === 200 && xhr.response?.uri) { entry.uri = xhr.response.uri; entry.progress = 100; }
    else entry.error = '上传失败';
    renderTray(); syncInput();
  };
  xhr.onerror = xhr.ontimeout = () => { entry.error = '上传失败'; renderTray(); syncInput(); };
  xhr.send(entry.file);
}

function removePending(id) {
  const idx = S.pending.findIndex(p => p.id === id);
  if (idx < 0) return;
  const p = S.pending[idx];
  try { p.xhr?.abort(); } catch {}
  if (p.previewUrl) URL.revokeObjectURL(p.previewUrl);
  S.pending = S.pending.filter(x => x.id !== id);
  renderTray(); syncInput();
}

// ---------- 侧栏 ----------
function openDrawer() {
  if (isDesktop()) { setSideCollapsed(false); return; }
  S.drawerOpen = true;
  document.body.classList.add('drawer-open');
  applySideState();
  renderDrawer();
}
function closeDrawer() {
  if (!S.drawerOpen) return;
  S.drawerOpen = false;
  document.body.classList.remove('drawer-open');
  applySideState();
}
function setSideCollapsed(collapsed) {
  if (S.sideCollapsed === collapsed) { applySideState(); renderTopbar(); return; }
  const focusInside = collapsed && $('drawer').contains(document.activeElement);
  S.sideCollapsed = collapsed;
  try { localStorage.setItem('chattpg.sideCollapsed', collapsed ? '1' : '0'); } catch {}
  renderTopbar();
  if (focusInside) { try { $('btn-toggle-side').focus({ preventScroll: true }); } catch {} }
}
function toggleSide() {
  if (isDesktop()) setSideCollapsed(!S.sideCollapsed);
  else if (S.drawerOpen) closeDrawer();
  else openDrawer();
}
function applySideState() {
  const collapsed = isDesktop() && S.sideCollapsed;
  document.body.classList.toggle('side-collapsed', collapsed);
  const drawer = $('drawer');
  drawer.setAttribute('aria-hidden', String(isDesktop() ? collapsed : !S.drawerOpen));
  if ('inert' in drawer) drawer.inert = collapsed || (!isDesktop() && !S.drawerOpen);
}
function searchChats(query) {
  const q = query.trim().toLowerCase();
  const convs = S.conversations.filter(c => !c.archived);
  const list = q ? convs.filter(c => c.title.toLowerCase().includes(q) || c.messages.some(m => (m.content || '').toLowerCase().includes(q))) : convs;
  return list.sort((a, b) => Number(b.pinned) - Number(a.pinned) || b.updatedAt - a.updatedAt);
}
function renderDrawer() {
  const listEl = $('drawer-list');
  if (!listEl) return;
  const q = S.drawerQuery.trim();
  const list = searchChats(q);
  if (!list.length) {
    listEl.replaceChildren(h('div', { class: 'drawer-empty', text: q ? `没有找到与「${q}」相关的聊天` : '还没有聊天记录\n在下方点击「新建」开始对话吧' }));
    return;
  }
  listEl.replaceChildren(...list.map(c => h('div', { class: `drawer-row${c.id === S.activeId && S.view !== 'more' ? ' active' : ''}`, 'data-cid': c.id },
    h('button', { class: 'drawer-row-main', type: 'button', 'data-action': 'open-conv', 'data-cid': c.id },
      h('span', { class: 'drawer-row-title', text: c.title }),
      c.pinned ? h('span', { class: 'drawer-pin', title: '已置顶', html: icon('pin', 15) }) : null),
    h('button', { class: 'drawer-row-more', type: 'button', 'data-action': 'conv-menu', 'data-cid': c.id, 'aria-label': '会话操作', title: '会话操作', html: icon('dots', 18) })
  )));
}
function setDrawerSearch(open) {
  S.drawerSearch = open;
  $('drawer-search').hidden = !open;
  $('drawer-search-toggle').hidden = !open;
  $('drawer-search-btn').classList.toggle('accent', open);
  $('side-search-btn').classList.toggle('accent', open);
  if (!open) {
    S.drawerQuery = '';
    $('drawer-search-input').value = '';
    $('drawer-search-clear').hidden = true;
    renderDrawer();
  } else {
    setTimeout(() => { try { $('drawer-search-input').focus(); } catch {} }, 60);
  }
}

// ---------- 更多 ----------
const MORE_ITEMS = [
  ['files', '资料空间', 'file'],
  ['images', '图像', 'image'],
  ['new', '新聊天', 'edit'],
  ['voice', '语音对话', 'mic'],
  ['sync', '服务端同步', 'refresh'],
  ['customize', '自定义', 'sparkles'],
  ['data', '数据管理', 'download']
];
function renderMore() {
  const grid = $('more-grid'), results = $('more-results');
  const q = S.moreQuery.trim();
  if (!q) {
    grid.hidden = false; results.hidden = true;
    grid.replaceChildren(...MORE_ITEMS.map(([id, title, ic], i) => h('button', {
      class: 'more-card', type: 'button', 'data-more': id, style: { animationDelay: `${i * 28}ms` }
    }, h('span', { class: 'more-card-title', text: title }), h('span', { class: 'more-card-icon', html: icon(ic, 30) }))));
    return;
  }
  grid.hidden = true; results.hidden = false;
  const list = searchChats(q);
  if (!list.length) { results.replaceChildren(h('div', { class: 'more-empty', text: '没有找到相关聊天' })); return; }
  results.replaceChildren(...list.map(c => h('button', { class: 'more-result', type: 'button', 'data-cid': c.id, text: c.title })));
}
function runMoreAction(action) {
  if (action === 'files') openLibrary('FILE');
  else if (action === 'images') openLibrary('IMAGE');
  else if (action === 'new') newChat();
  else if (action === 'voice') startVoiceInput();
  else if (action === 'sync') openSettingsSection('sync');
  else if (action === 'customize') openSettingsSection('persona');
  else if (action === 'data') openDataSheet();
}

// ---------- 设置 ----------
function segmented(key, options, value, extra = '', onPick = null) {
  const wrap = h('div', { class: `segmented ${extra}`.trim() });
  for (const [val, label] of options) {
    const b = h('button', { class: `seg-btn${val === value ? ' active' : ''}`, type: 'button', text: label });
    b.addEventListener('click', () => {
      for (const x of wrap.children) x.classList.toggle('active', x === b);
      if (onPick) onPick(val);
      else updateSettings({ [key]: val });
    });
    wrap.append(b);
  }
  return wrap;
}
function switchControl(checked, onChange) {
  const input = h('input', { class: 'switch-input', type: 'checkbox' });
  input.checked = !!checked;
  input.addEventListener('change', () => onChange(input.checked));
  return h('label', { class: 'switch' }, input, h('span', { class: 'switch-track' }));
}
function setRow(title, subtitle, control) {
  return h('div', { class: 'set-row' },
    h('div', { class: 'set-row-text' }, h('div', { class: 'set-title', text: title }), subtitle ? h('div', { class: 'set-sub', text: subtitle }) : null),
    control ? h('div', { class: 'set-control' }, control) : null);
}
function setRowFull(title, subtitle, content) {
  return h('div', { class: 'set-row-col' },
    h('div', { class: 'set-title', text: title }),
    subtitle ? h('div', { class: 'set-sub', text: subtitle, style: { marginBottom: '10px' } }) : null,
    content);
}
function setSection(id, label, children) {
  return h('section', { class: 'set-section', id: id ? 'set-' + id : null },
    h('div', { class: 'set-section-label', text: label }),
    h('div', { class: 'set-group' }, ...children));
}

function updateSettings(patch, live = false) {
  const onlyTheme = Object.keys(patch).length === 1 && 'themeMode' in patch;
  S.settings = { ...S.settings, ...patch };
  if (patch.persona) S.settings.persona = { ...(S.settings.persona || {}), ...patch.persona };
  applyTheme();
  saveLocal();
  // 主题是本设备本地偏好，只改主题时不需要向服务端同步。
  if (!onlyTheme) scheduleSync(live ? 700 : 120);
}

function buildPersonaSection(p) {
  const inherit = S.settings.persona || {};
  const nick = h('input', { class: 'set-input', type: 'text', maxlength: '40', placeholder: '留空则使用默认称呼', 'aria-label': '昵称', value: p.nickname || '' });
  nick.addEventListener('change', () => updateSettings({ persona: { ...(S.settings.persona || inherit), nickname: nick.value.trim() } }));
  const job = h('input', { class: 'set-input', type: 'text', maxlength: '60', placeholder: '例如：设计师、学生', 'aria-label': '职业', value: p.occupation || '' });
  job.addEventListener('change', () => updateSettings({ persona: { ...(S.settings.persona || inherit), occupation: job.value.trim() } }));
  const style = h('select', { class: 'set-select', 'aria-label': '说话风格' });
  for (const [v, l] of [['default', '默认'], ['witty', '幽默风趣'], ['concise', '简洁干练'], ['empathetic', '温暖共情']]) {
    const opt = h('option', { value: v, text: l });
    if ((p.personality || 'default') === v) opt.selected = true;
    style.append(opt);
  }
  style.addEventListener('change', () => updateSettings({ persona: { ...(S.settings.persona || inherit), personality: style.value } }));
  const custom = h('textarea', { class: 'set-textarea', rows: '3', maxlength: '1000', placeholder: '告诉 ChatTPG 你希望它如何回答', 'aria-label': '自定义指令' });
  custom.value = p.customInstructions || '';
  custom.addEventListener('change', () => updateSettings({ persona: { ...(S.settings.persona || inherit), customInstructions: custom.value.trim() } }));
  return setSection('persona', '个性化', [
    setRowFull('昵称', null, nick),
    setRowFull('职业', null, job),
    setRowFull('说话风格', null, style),
    setRowFull('自定义指令', '会作为系统指令发送给上游模型', custom),
    setRow('启用记忆', '允许上游在对话中记住你的偏好', switchControl(p.enableMemory !== false, v => updateSettings({ persona: { ...(S.settings.persona || inherit), enableMemory: v } }))),
    setRow('引用历史记录', '生成回复时附带之前的历史消息', switchControl(p.referenceHistory !== false, v => updateSettings({ persona: { ...(S.settings.persona || inherit), referenceHistory: v } })))
  ]);
}

function renderSettings() {
  const el = $('settings-view');
  if (!el) return;
  const s = S.settings || DEFAULT_SETTINGS();
  const p = s.persona || {};
  const percent = Math.round((Number(s.fontScale) || 1) * 100);
  const fontValue = h('span', { class: 'set-value', text: percent + '%' });
  const slider = h('input', { class: 'slider', type: 'range', min: '80', max: '135', step: '1', value: String(percent), 'aria-label': '字体大小' });
  slider.addEventListener('input', () => {
    fontValue.textContent = slider.value + '%';
    updateSettings({ fontScale: Number(slider.value) / 100 }, true);
  });
  slider.addEventListener('change', () => updateSettings({ fontScale: Number(slider.value) / 100 }));

  const tokenMasked = S.token ? S.token.slice(0, 4) + '••••' + S.token.slice(-3) : '未设置';
  const inner = h('div', { class: 'settings-inner' },
    setSection(null, '外观与显示', [
      setRowFull('主题', '与首页及顶栏的黑洞 × 白洞开关实时联动，仅本设备生效', segmented('themeMode', [['DARK', '深色'], ['LIGHT', '浅色'], ['SYSTEM', '跟随系统']], s.themeMode, 'wide')),
      setRow('字体大小', '调整聊天内容与输入文字的大小', h('div', { class: 'set-control' }, slider, fontValue)),
      setRow('显示思考过程', '在支持推理的回答中展示思考摘要', switchControl(s.showReasoning !== false, v => updateSettings({ showReasoning: v })))
    ]),
    setSection(null, '奇点背景', [
      setRowFull('背景粒子密度', '影响全屏星海粒子与涡旋爆发；仅保存在此浏览器', segmented(null, [[0.45, '柔和'], [1, '标准'], [1.5, '沉浸']], Number(S.singularity.density), 'wide', v => setSingularityDensity(v))),
      setRow('引力交互音效', '拖拽摩擦、黑洞坍缩低频与白洞喷发和弦（Web Audio）；仅保存在此浏览器', switchControl(S.singularity.sound, v => setSingularitySound(v)))
    ]),
    setSection(null, '交互', [
      setRow('回车键发送消息', '开启后回车直接发送，Shift+回车换行', switchControl(!!s.enterToSend, v => updateSettings({ enterToSend: v }))),
      setRow('流式回复自动滚动', '回复生成时自动跟随到最新内容', switchControl(s.autoScrollStream !== false, v => updateSettings({ autoScrollStream: v })))
    ]),
    buildPersonaSection(p),
    setSection('sync', '服务端同步', [
      h('div', { class: 'set-row' },
        h('div', { class: 'set-row-text' },
          h('div', { class: 'set-title', text: '同步状态' }),
          h('div', { class: 'set-sub', id: 'sync-status-text', text: syncStatusText() })),
        h('button', { class: 'icon-pill', type: 'button', title: '立即同步', 'aria-label': '立即同步', html: icon('refresh', 19), onclick: () => { syncNow(); toast('正在同步…'); } })),
      setRow('管理后台', '配置上游模型、查看全部会话记录', h('a', { class: 'set-link', href: '/admin', target: '_blank', rel: 'noopener', text: '打开' })),
      setRow('访问令牌', `当前：${tokenMasked} · 仅保存在此浏览器`, h('div', { class: 'set-control' },
        h('button', { class: 'btn-pill', type: 'button', text: '更换', onclick: () => { localStorage.removeItem(LS.token); showLogin('请输入新的访问令牌'); } }),
        h('button', { class: 'btn-pill danger', type: 'button', text: '退出', onclick: logout })))
    ]),
    setSection(null, '关于', [
      h('div', { class: 'about-text', text: 'ChatTPG 网页端 1.0.0 · 与 Android 客户端共享会话、附件与偏好设置。所有数据来自你自己的 ChatTPG 服务端。' })
    ])
  );
  el.replaceChildren(inner);
}

function openSettingsSection(id) {
  S.settingsFrom = S.view === 'more' ? 'more' : 'chat';
  closeDrawer();
  S.view = 'settings';
  renderAll();
  if (id) {
    requestAnimationFrame(() => {
      const target = document.getElementById('set-' + id);
      if (target) target.scrollIntoView({ block: 'start', behavior: 'smooth' });
    });
  }
}

// ---------- 顶栏 / 视图切换 ----------
function renderTopbar() {
  const left = $('btn-drawer'), action = $('btn-top-action'), title = $('top-title');
  const mini = $('mini-switch'), sound = $('btn-sound');
  const desktop = isDesktop();
  applySideState();
  const toggle = $('btn-toggle-side');
  const collapseBtn = $('btn-collapse-side');
  if (collapseBtn) {
    collapseBtn.innerHTML = icon('panelLeft', 19);
    collapseBtn.setAttribute('aria-label', '隐藏侧边栏');
    collapseBtn.title = '隐藏侧边栏（Ctrl+B）';
  }
  if (desktop) {
    left.hidden = true;
    toggle.hidden = !S.sideCollapsed;
    toggle.innerHTML = icon('panelLeft', 20);
    toggle.setAttribute('aria-label', '显示侧边栏');
    toggle.title = '显示侧边栏（Ctrl+B）';
  } else {
    toggle.hidden = true;
  }
  $('topbar').classList.toggle('has-back', S.view === 'settings');
  $('topbar').classList.toggle('is-left', desktop || S.view === 'settings');
  const heading = document.querySelector('.drawer-heading > span');
  if (heading) heading.textContent = desktop ? '最近' : '聊天';
  if (S.view === 'settings') {
    left.hidden = false;
    left.innerHTML = icon('chevronLeft', desktop ? 24 : 28);
    left.title = '返回'; left.setAttribute('aria-label', '返回');
    title.hidden = false;
    title.textContent = '设置';
    action.hidden = true;
    if (mini) mini.hidden = true;
    if (sound) sound.hidden = true;
  } else {
    if (mini) mini.hidden = false;
    if (sound) sound.hidden = false;
    left.hidden = desktop;
    left.innerHTML = icon('drawer', 26);
    left.title = '侧栏'; left.setAttribute('aria-label', '打开侧栏');
    if (desktop) {
      if (S.view === 'more') {
        title.hidden = false;
        title.textContent = '更多';
      } else if (S.sideCollapsed && activeConversation()) {
        title.hidden = false;
        title.textContent = activeConversation().title;
      } else {
        title.hidden = true;
        title.textContent = '';
      }
    } else {
      title.hidden = true;
    }
    action.hidden = false;
    if (S.view === 'more') {
      action.classList.remove('primary');
      action.innerHTML = icon('settings', 22);
      action.title = '设置'; action.setAttribute('aria-label', '设置');
    } else {
      action.classList.add('primary');
      action.innerHTML = icon('voiceWave', 24);
      action.title = '语音输入'; action.setAttribute('aria-label', '语音输入');
    }
  }
}
function renderTabbar() {
  const more = S.view === 'more';
  $('tab-pill').classList.toggle('on-more', more);
  $('tab-home').classList.toggle('active', !more);
  $('tab-more').classList.toggle('active', more);
  $('tab-home').innerHTML = icon(more ? 'home' : 'homeFilled', 27);
  $('tab-more').innerHTML = icon('fourCircles', 27);
}
function renderView() {
  const chat = S.view === 'chat', more = S.view === 'more', settings = S.view === 'settings';
  $('chat-view').hidden = !chat;
  $('more-view').hidden = !more;
  $('settings-view').hidden = !settings;
  $('tabbar').hidden = settings;
  if (chat) renderChat();
  else if (more) renderMore();
  else renderSettings();
  scheduleSingularityResize();
}
function renderAll() {
  applyTheme();
  renderTopbar();
  renderView();
  renderDrawer();
  renderTabbar();
}
function showView(view) {
  if (view === 'settings' && S.view !== 'settings') S.settingsFrom = S.view === 'more' ? 'more' : 'chat';
  closeDrawer(); closeAttachMenu(); closeSheet();
  S.view = view;
  if (view === 'chat') S.stickBottom = true;
  renderAll();
}

// ---------- 提示条 ----------
let toastTimer = 0;
function toast(text, ms = 2200) {
  const t = $('toast');
  t.textContent = text;
  t.hidden = false;
  t.classList.remove('show');
  void t.offsetWidth;
  t.classList.add('show');
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => {
    t.classList.remove('show');
    setTimeout(() => { if (!t.classList.contains('show')) t.hidden = true; }, 230);
  }, ms);
}

// ---------- 底部弹层与对话框 ----------
function openSheet(nodes) {
  const sheet = $('sheet');
  sheet.replaceChildren(...nodes);
  sheet.hidden = false;
  $('sheet-scrim').hidden = false;
  sheet.style.animation = 'none';
  void sheet.offsetWidth;
  sheet.style.animation = '';
}
function closeSheet() {
  $('sheet').hidden = true;
  $('sheet-scrim').hidden = true;
  $('sheet').replaceChildren();
}
function sheetItem(iconName, label, onClick, danger = false) {
  return h('button', {
    class: `sheet-item${danger ? ' danger' : ''}`, type: 'button',
    onclick: () => { closeSheet(); onClick(); }
  }, h('span', { class: 'sheet-item-icon', html: icon(iconName, 22) }), h('span', { text: label }));
}

let dialogConfirm = null;
function openDialog({ title, body, confirmText = '确定', dismissText = '取消', onConfirm = null, danger = false }) {
  dialogConfirm = onConfirm;
  const actions = h('div', { class: 'dialog-actions' },
    dismissText ? h('button', { class: 'dialog-btn', type: 'button', text: dismissText, onclick: closeDialog }) : null,
    h('button', { class: `dialog-btn primary${danger ? ' danger' : ''}`, type: 'button', text: confirmText, onclick: () => { const fn = dialogConfirm; closeDialog(); fn?.(); } }));
  $('dialog').replaceChildren(
    h('h2', { class: 'dialog-title', text: title }),
    body ? h('div', { class: 'dialog-body' }, body) : null,
    actions);
  $('dialog').hidden = false;
  $('dialog-scrim').hidden = false;
  setTimeout(() => { try { $('dialog').querySelector('input, textarea')?.focus(); } catch {} }, 40);
}
function closeDialog() {
  $('dialog').hidden = true;
  $('dialog-scrim').hidden = true;
  $('dialog').replaceChildren();
  dialogConfirm = null;
}
function confirmDialog(title, message, confirmText, onConfirm, danger = false) {
  openDialog({ title, body: h('div', { text: message }), confirmText, onConfirm, danger });
}
function promptDialog(title, value, confirmText, onConfirm) {
  const input = h('input', { class: 'dialog-input', type: 'text', value: value || '' });
  input.addEventListener('keydown', e => {
    if (e.key === 'Enter' && !e.isComposing) { e.preventDefault(); const v = input.value; closeDialog(); onConfirm(v); }
  });
  openDialog({ title, body: input, confirmText, onConfirm: () => onConfirm(input.value) });
}

function openMessageSheet(mid) {
  const msg = findMessageAnywhere(mid);
  if (!msg) return;
  const items = [];
  if (msg.content) items.push(sheetItem('copy', '复制', () => { copyText(msg.content); toast('已复制到剪贴板'); }));
  if (msg.content && 'speechSynthesis' in window) items.push(sheetItem('volume', S.speakingId === msg.id ? '停止朗读' : '朗读', () => speakMessage(msg)));
  if (msg.role === 'USER') items.push(sheetItem('edit', '编辑', () => openEditDialog(msg)));
  if (msg.role === 'ASSISTANT') items.push(sheetItem('refresh', '重新生成', () => regenerate(msg.id)));
  if (msg.content) items.push(sheetItem('share', '分享', () => shareText(msg.content)));
  items.push(sheetItem('trash', '删除', () => deleteMessage(msg.id), true));
  openSheet([h('div', { class: 'sheet-title', text: msg.role === 'USER' ? '我的消息' : 'ChatTPG 回复' }), ...items]);
}
function openConvSheet(cid) {
  const conv = S.conversations.find(c => c.id === cid);
  if (!conv) return;
  openSheet([
    h('div', { class: 'sheet-title', text: conv.title }),
    sheetItem('edit', '重命名', () => promptDialog('重命名聊天', conv.title, '保存', title => renameConversation(conv.id, title))),
    sheetItem('pin', conv.pinned ? '取消置顶' : '置顶聊天', () => togglePin(conv.id)),
    sheetItem('share', '分享', () => shareText(formatConversationForShare(conv))),
    sheetItem('trash', '删除', () => confirmDialog('删除会话', `将从服务端和所有同步设备删除「${conv.title}」，确定继续？`, '删除', () => deleteConversation(conv.id), true), true)
  ]);
}
function openEditDialog(msg) {
  const ta = h('textarea', { class: 'dialog-textarea', rows: '4' });
  ta.value = msg.content || '';
  openDialog({
    title: '编辑消息', body: ta, confirmText: '保存并发送',
    onConfirm: () => { const v = ta.value; if (v.trim()) editAndResend(msg.id, v); }
  });
}
function openDataSheet() {
  openSheet([
    h('div', { class: 'sheet-title', text: '数据管理' }),
    sheetItem('download', '导出全部会话为 Markdown', exportAll),
    sheetItem('trash', '清空全部历史会话', () => confirmDialog('清空全部历史', '将删除服务端与所有设备上的全部会话，且无法恢复。确定继续？', '清空', clearAllHistory, true), true)
  ]);
}
function exportAll() {
  const text = S.conversations.map(formatConversationForShare).join('\n---\n\n').trim();
  if (!text) { toast('暂无聊天记录可导出'); return; }
  const blob = new Blob([text], { type: 'text/markdown;charset=utf-8' });
  const url = URL.createObjectURL(blob);
  const d = new Date();
  const name = `chattpg-export-${d.getFullYear()}${String(d.getMonth() + 1).padStart(2, '0')}${String(d.getDate()).padStart(2, '0')}.md`;
  const a = h('a', { href: url, download: name });
  document.body.append(a); a.click(); a.remove();
  setTimeout(() => URL.revokeObjectURL(url), 30000);
  toast('已导出为 Markdown 文件');
}
function clearAllHistory() {
  for (const conv of S.conversations) {
    for (const m of conv.messages) if (isAwaiting(m)) api('chat/cancel', { method: 'POST', body: { conversation_id: conv.id, message_id: m.id } }).catch(() => {});
  }
  for (const entry of S.streaming.values()) entry.controller.abort();
  S.streaming.clear();
  S.pendingImages.clear();
  S.conversations = [];
  S.activeId = null;
  persist();
  if (S.view === 'settings') { S.view = 'chat'; }
  renderAll();
  toast('历史会话已清空');
}

// ---------- 文本与朗读 ----------
async function copyText(text) {
  try { await navigator.clipboard.writeText(text); return true; } catch {}
  try {
    const ta = document.createElement('textarea');
    ta.value = text;
    Object.assign(ta.style, { position: 'fixed', left: '-9999px', top: '0' });
    document.body.append(ta);
    ta.focus(); ta.select();
    const ok = document.execCommand('copy');
    ta.remove();
    return ok;
  } catch { return false; }
}
function flashCopied(btn) {
  btn.innerHTML = icon('check', 17);
  btn.classList.add('success');
  setTimeout(() => { if (btn.isConnected) { btn.innerHTML = icon('copy', 17); btn.classList.remove('success'); } }, 1500);
}
function stripMarkdown(md) {
  return String(md || '')
    .replace(/```[\s\S]*?```/g, ' 代码块。 ')
    .replace(/`([^`]+)`/g, '$1')
    .replace(/!\[([^\]]*)\]\([^)]*\)/g, '$1')
    .replace(/\[([^\]]+)\]\([^)]*\)/g, '$1')
    .replace(/^#{1,6}\s+/gm, '')
    .replace(/\*\*([^*]+)\*\*/g, '$1')
    .replace(/[*_~>|#]/g, ' ')
    .replace(/\s+/g, ' ')
    .trim();
}
function updateSpeakButtons() {
  document.querySelectorAll('#messages [data-action="speak"]').forEach(btn => {
    const on = S.speakingId === btn.dataset.mid;
    btn.innerHTML = icon(on ? 'stop' : 'volume', 17);
    btn.classList.toggle('accent', on);
    btn.title = on ? '停止朗读' : '朗读';
    btn.setAttribute('aria-label', btn.title);
  });
}
function speakMessage(msg) {
  if (!('speechSynthesis' in window)) { toast('当前浏览器不支持朗读'); return; }
  if (S.speakingId === msg.id) {
    speechSynthesis.cancel();
    S.speakingId = null;
    updateSpeakButtons();
    return;
  }
  speechSynthesis.cancel();
  const text = stripMarkdown(msg.content);
  if (!text) return;
  const u = new SpeechSynthesisUtterance(text);
  u.lang = 'zh-CN';
  u.rate = clamp(Number(S.settings.voiceSpeed) || 1, 0.5, 2);
  u.pitch = clamp(Number(S.settings.voicePitch) || 1, 0, 2);
  const voice = speechSynthesis.getVoices().find(v => v.lang?.startsWith('zh'));
  if (voice) u.voice = voice;
  u.onend = u.onerror = () => { if (S.speakingId === msg.id) { S.speakingId = null; updateSpeakButtons(); } };
  S.speakingId = msg.id;
  speechSynthesis.speak(u);
  updateSpeakButtons();
}

// ---------- 语音输入 ----------
let recognition = null, listening = false, voiceBase = '';
function startVoiceInput() {
  const SR = window.SpeechRecognition || window.webkitSpeechRecognition;
  if (!SR) { toast('当前浏览器不支持语音输入'); return; }
  if (listening) { try { recognition?.stop(); } catch {} return; }
  try {
    recognition = new SR();
    recognition.lang = 'zh-CN';
    recognition.interimResults = true;
    recognition.continuous = false;
    recognition.maxAlternatives = 1;
  } catch { toast('无法开始语音输入'); return; }
  voiceBase = S.composerText;
  listening = true;
  updateVoiceUi();
  let finalText = '';
  recognition.onresult = e => {
    let interim = '';
    for (let i = e.resultIndex; i < e.results.length; i++) {
      const r = e.results[i];
      if (r.isFinal) finalText += r[0].transcript;
      else interim += r[0].transcript;
    }
    const spoken = (finalText + interim).trim();
    const base = voiceBase.trim();
    S.composerText = base ? base + ' ' + spoken : spoken;
    if (S.view !== 'chat') { S.view = 'chat'; renderAll(); }
    syncInput();
  };
  recognition.onend = recognition.onerror = () => { listening = false; updateVoiceUi(); };
  try { recognition.start(); } catch { listening = false; updateVoiceUi(); toast('无法开始语音输入'); }
}
function updateVoiceUi() {
  $('btn-top-action')?.classList.toggle('listening', listening);
}

// ---------- 全屏图片查看器 ----------
function openViewer(items, index) {
  if (!items?.length) return;
  S.viewer = { items, index: clamp(index || 0, 0, items.length - 1), zoom: 1, x: 0, y: 0 };
  $('viewer').hidden = false;
  renderViewer();
}
function closeViewer() {
  S.viewer = null;
  $('viewer').hidden = true;
  $('viewer').replaceChildren();
}
function stepViewer(delta) {
  const v = S.viewer;
  if (!v || v.items.length < 2) return;
  v.index = (v.index + delta + v.items.length) % v.items.length;
  v.zoom = 1; v.x = 0; v.y = 0;
  renderViewer();
}
function renderViewer() {
  const v = S.viewer;
  if (!v) return;
  const item = v.items[v.index];
  const img = h('img', { alt: item.name || '图片', draggable: 'false' });
  const applyZoom = () => {
    img.classList.toggle('zoomed', v.zoom > 1);
    img.style.transform = `translate(${v.x}px, ${v.y}px) scale(${v.zoom})`;
    img.style.cursor = v.zoom > 1 ? 'grab' : 'zoom-in';
  };
  const resetZoom = () => { v.zoom = 1; v.x = 0; v.y = 0; applyZoom(); };
  img.addEventListener('dblclick', () => {
    if (v.zoom > 1) resetZoom();
    else { v.zoom = 2.4; v.x = 0; v.y = 0; applyZoom(); }
  });
  img.addEventListener('wheel', e => {
    e.preventDefault();
    v.zoom = clamp(v.zoom * (e.deltaY < 0 ? 1.15 : 0.87), 1, 6);
    if (v.zoom <= 1.001) { v.zoom = 1; v.x = 0; v.y = 0; }
    applyZoom();
  }, { passive: false });
  let drag = null;
  img.addEventListener('pointerdown', e => {
    if (v.zoom <= 1) return;
    drag = { x: e.clientX - v.x, y: e.clientY - v.y };
    try { img.setPointerCapture(e.pointerId); } catch {}
    img.style.cursor = 'grabbing';
  });
  img.addEventListener('pointermove', e => {
    if (!drag) return;
    v.x = e.clientX - drag.x; v.y = e.clientY - drag.y;
    img.style.transform = `translate(${v.x}px, ${v.y}px) scale(${v.zoom})`;
  });
  const endDrag = () => { drag = null; if (v.zoom > 1) img.style.cursor = 'grab'; };
  img.addEventListener('pointerup', endDrag);
  img.addEventListener('pointercancel', endDrag);

  const loading = h('span', { class: 'viewer-loading', text: '加载中…' });
  const stage = h('div', { class: 'viewer-stage' }, loading, img);
  if (v.items.length > 1) {
    stage.append(
      h('button', { class: 'viewer-nav prev', type: 'button', 'aria-label': '上一张', title: '上一张', html: icon('chevronLeft', 26), onclick: () => stepViewer(-1) }),
      h('button', { class: 'viewer-nav next', type: 'button', 'aria-label': '下一张', title: '下一张', html: icon('chevronRight', 26), onclick: () => stepViewer(1) }));
  }
  const zoomBy = d => { v.zoom = clamp(v.zoom + d, 1, 6); if (v.zoom <= 1) { v.zoom = 1; v.x = 0; v.y = 0; } applyZoom(); };
  $('viewer').replaceChildren(
    h('div', { class: 'viewer-bar' },
      h('button', { class: 'viewer-btn', type: 'button', 'aria-label': '关闭', title: '关闭', html: icon('close', 24), onclick: closeViewer }),
      h('span', { class: 'viewer-count', text: `${v.index + 1} / ${v.items.length}` }),
      h('button', { class: 'viewer-btn', type: 'button', 'aria-label': '下载', title: '下载', html: icon('download', 22), onclick: () => downloadAttachment(item) })),
    stage,
    h('div', { class: 'viewer-tools' },
      h('button', { class: 'viewer-btn', type: 'button', 'aria-label': '缩小', title: '缩小', html: icon('zoomOut', 21), onclick: () => zoomBy(-0.5) }),
      h('button', { class: 'viewer-btn', type: 'button', 'aria-label': '放大', title: '放大', html: icon('zoomIn', 21), onclick: () => zoomBy(0.5) })));
  blobUrl(item.uri).then(url => {
    if (S.viewer !== v) return;
    img.onload = () => loading.remove();
    img.src = url;
    applyZoom();
  }).catch(() => { loading.textContent = '图片加载失败'; });
}

// ---------- 资料库与文件 ----------
const TEXT_EXT = /\.(md|markdown|txt|json|kt|kts|java|py|js|ts|tsx|jsx|css|html|xml|yaml|yml|csv|log|sh|bat|gradle|toml|ini|conf)$/i;
function openLibrary(kind) {
  const items = [];
  const convs = [...S.conversations].sort((a, b) => b.updatedAt - a.updatedAt);
  for (const c of convs) for (const m of c.messages) for (const a of (m.attachments || [])) {
    if (a.kind === kind && a.uri !== 'missing' && a.uri?.startsWith('blob:')) items.push({ att: a, conv: c });
  }
  const body = h('div', { class: 'library-body' });
  if (!items.length) {
    body.append(h('div', { class: 'library-empty', text: kind === 'IMAGE' ? '还没有图片附件' : '还没有文件附件' }));
  } else if (kind === 'IMAGE') {
    const imgs = items.map(x => x.att);
    const grid = h('div', { class: 'library-grid' }, items.map((x, i) => {
      const img = h('img', { class: 'lazy-img', 'data-uri': x.att.uri, alt: x.att.name || '图片' });
      const tile = h('button', { class: 'library-tile', type: 'button', 'aria-label': x.att.name || '查看图片', title: x.att.name || '查看图片', onclick: () => openViewer(imgs, i) }, img);
      return tile;
    }));
    body.append(grid);
  } else {
    body.append(...items.map(x => h('button', { class: 'library-file', type: 'button', onclick: () => openFile(x.att) },
      h('span', { class: 'att-file-icon', html: icon('file', 22) }),
      h('span', { class: 'att-file-meta' },
        h('span', { class: 'att-file-name', text: x.att.name || '文件' }),
        h('span', { class: 'att-file-size', text: `${formatBytes(x.att.sizeBytes)} · ${x.conv.title}` })))));
  }
  const lib = $('library');
  lib.replaceChildren(
    h('div', { class: 'library-bar' },
      h('button', { class: 'circle-btn', type: 'button', style: { position: 'static', margin: '0' }, 'aria-label': '返回', title: '返回', html: icon('chevronLeft', 28), onclick: closeLibrary }),
      h('h2', { class: 'library-title', text: kind === 'IMAGE' ? '图像' : '资料空间' })),
    body);
  lib.hidden = false;
  lib.querySelectorAll('img.lazy-img').forEach(img => hydrateImage(img));
}
function closeLibrary() {
  $('library').hidden = true;
  $('library').replaceChildren();
}
async function downloadAttachment(att) {
  if (!att.uri || !att.uri.startsWith('blob:')) { toast('该文件尚未上传'); return; }
  try {
    const url = await blobUrl(att.uri);
    const a = h('a', { href: url, download: att.name || 'file' });
    document.body.append(a); a.click(); a.remove();
  } catch { toast('下载失败'); }
}
async function openFile(att) {
  if (!att.uri || !att.uri.startsWith('blob:')) { toast('该文件尚未上传'); return; }
  const name = att.name || '文件';
  const isText = /^text\//.test(att.mimeType || '') || TEXT_EXT.test(name);
  if (!isText) { downloadAttachment(att); return; }
  let text = '';
  try {
    const url = await blobUrl(att.uri);
    const blob = await (await fetch(url)).blob();
    if (blob.size > 512 * 1024) { downloadAttachment(att); return; }
    text = await blob.text();
  } catch { toast('文件加载失败'); return; }
  const isMd = /\.(md|markdown)$/i.test(name);
  const body = h('div', { class: 'dialog-preview' });
  if (isMd) { body.classList.add('rendered', 'md'); body.innerHTML = renderMarkdown(text); }
  else body.textContent = text;
  openDialog({ title: name, body, confirmText: '下载', onConfirm: () => downloadAttachment(att) });
}

// ---------- 添加附件菜单 ----------
function attachMenuItem(iconName, label, onClick) {
  return h('button', { class: 'attach-item', type: 'button', onclick: () => { closeAttachMenu(); onClick(); } },
    h('span', { class: 'attach-item-icon', html: icon(iconName, 22) }), h('span', { text: label }));
}
function toggleAttachMenu() {
  const menu = $('attach-menu');
  if (!menu.hidden) { closeAttachMenu(); return; }
  menu.replaceChildren(
    attachMenuItem('image', '照片', () => $('file-photos').click()),
    attachMenuItem('file', '文件', () => $('file-files').click()),
    attachMenuItem('camera', '拍照', () => $('file-camera').click()));
  menu.hidden = false;
  const rect = $('btn-plus').getBoundingClientRect();
  const left = clamp(rect.left, 8, window.innerWidth - menu.offsetWidth - 8);
  const top = Math.max(8, rect.top - menu.offsetHeight - 8);
  menu.style.left = left + 'px';
  menu.style.top = top + 'px';
  $('btn-plus').classList.add('open');
}
function closeAttachMenu() {
  const menu = $('attach-menu');
  if (!menu || menu.hidden) return;
  menu.hidden = true;
  $('btn-plus').classList.remove('open');
}

// ---------- 事件绑定 ----------
function onMessageClick(e) {
  const copyBtn = e.target.closest('[data-copy-code]');
  if (copyBtn) {
    e.preventDefault();
    const code = copyBtn.closest('.code-block')?.querySelector('pre code');
    copyText(code?.innerText || code?.textContent || '');
    copyBtn.textContent = '已复制';
    copyBtn.classList.add('copied');
    setTimeout(() => { if (copyBtn.isConnected) { copyBtn.textContent = '复制'; copyBtn.classList.remove('copied'); } }, 1500);
    return;
  }
  const btn = e.target.closest('[data-action]');
  if (!btn) return;
  const action = btn.dataset.action, mid = btn.dataset.mid;
  if (action === 'toggle-reasoning') { btn.closest('.reasoning')?.classList.toggle('open'); return; }
  if (action === 'image') {
    const msg = findMessageAnywhere(mid);
    if (!msg) return;
    const idx = Number(btn.dataset.idx);
    const imgs = msg.attachments.filter(a => a.kind === 'IMAGE' && a.uri !== 'missing');
    const target = msg.attachments[idx];
    openViewer(imgs, Math.max(0, imgs.indexOf(target)));
  } else if (action === 'file') {
    const msg = findMessageAnywhere(mid);
    const att = msg?.attachments[Number(btn.dataset.idx)];
    if (att) openFile(att);
  } else if (action === 'menu') openMessageSheet(mid);
  else if (action === 'copy') { const m = findMessageAnywhere(mid); if (m && copyText(m.content)) flashCopied(btn); }
  else if (action === 'speak') { const m = findMessageAnywhere(mid); if (m) speakMessage(m); }
  else if (action === 'up') setFeedback(mid, 1);
  else if (action === 'down') setFeedback(mid, -1);
  else if (action === 'regen') regenerate(mid);
}

function bindEvents() {
  const ta = $('input');
  ta.addEventListener('input', () => { S.composerText = ta.value; syncInput(); });
  ta.addEventListener('focus', () => { $('composer').classList.add('focused'); $('chat-view').classList.add('typing'); });
  ta.addEventListener('blur', () => { $('composer').classList.remove('focused'); $('chat-view').classList.remove('typing'); });
  ta.addEventListener('keydown', e => {
    if (e.key !== 'Enter' || e.isComposing) return;
    // 回车发送、Shift+回车换行（Ctrl/Cmd+Enter 也可发送）。
    if (!e.shiftKey && (S.settings.enterToSend !== false || e.ctrlKey || e.metaKey)) {
      e.preventDefault();
      sendCurrent();
    }
  });
  $('btn-action').addEventListener('click', () => {
    const mode = $('btn-action').dataset.mode;
    if (mode === 'send') sendCurrent();
    else if (mode === 'stop') stopGenerating(S.activeId);
    else if (mode === 'mic') startVoiceInput();
    else toast('请等待附件上传完成');
  });
  $('btn-plus').addEventListener('click', e => { e.stopPropagation(); toggleAttachMenu(); });
  document.addEventListener('click', e => {
    if (!$('attach-menu').hidden && !e.target.closest('#attach-menu') && !e.target.closest('#btn-plus')) closeAttachMenu();
  });
  for (const id of ['file-photos', 'file-files', 'file-camera']) {
    $(id).addEventListener('change', e => { addFiles(e.target.files); e.target.value = ''; });
  }
  $('attach-tray').addEventListener('click', e => {
    const rm = e.target.closest('[data-tray-remove]');
    if (rm) { removePending(rm.dataset.trayRemove); return; }
    const rt = e.target.closest('[data-tray-retry]');
    if (rt) { const p = S.pending.find(x => x.id === rt.dataset.trayRetry); if (p) uploadEntry(p); }
  });

  // 顶栏与标签
  $('btn-drawer').addEventListener('click', () => { if (S.view === 'settings') showView(S.settingsFrom || 'chat'); else openDrawer(); });
  $('btn-toggle-side').addEventListener('click', toggleSide);
  $('btn-collapse-side').addEventListener('click', () => setSideCollapsed(true));
  $('btn-top-action').addEventListener('click', () => { if (S.view === 'more') openSettingsSection(null); else startVoiceInput(); });
  $('tab-home').addEventListener('click', () => { if (S.view !== 'chat') showView('chat'); });
  $('tab-more').addEventListener('click', () => { if (S.view !== 'more') showView('more'); });
  $('btn-sound').addEventListener('click', () => {
    setSingularitySound(!S.singularity.sound);
    toast(S.singularity.sound ? '奇点音效已开启' : '已静音');
  });
  document.querySelectorAll('[data-prompt]').forEach(el => el.addEventListener('click', () => {
    if (S.ready) sendCurrent(el.dataset.prompt);
  }));

  // 侧栏
  $('drawer-scrim').addEventListener('click', closeDrawer);
  $('drawer-home').addEventListener('click', () => { if (S.activeId) newChat(); else { closeDrawer(); showView('chat'); } });
  $('drawer-more').addEventListener('click', () => { closeDrawer(); showView('more'); });
  $('drawer-search-btn').addEventListener('click', () => setDrawerSearch(!S.drawerSearch));
  $('drawer-search-toggle').addEventListener('click', () => setDrawerSearch(false));
  $('drawer-search-input').addEventListener('input', e => {
    S.drawerQuery = e.target.value;
    $('drawer-search-clear').hidden = !e.target.value;
    renderDrawer();
  });
  $('drawer-search-clear').addEventListener('click', () => {
    S.drawerQuery = ''; $('drawer-search-input').value = ''; $('drawer-search-clear').hidden = true;
    renderDrawer(); $('drawer-search-input').focus();
  });
  $('drawer-list').addEventListener('click', e => {
    const btn = e.target.closest('[data-action]');
    if (!btn) return;
    if (btn.dataset.action === 'open-conv') selectConversation(btn.dataset.cid);
    else if (btn.dataset.action === 'conv-menu') openConvSheet(btn.dataset.cid);
  });
  $('btn-new-chat').addEventListener('click', newChat);
  $('drawer-settings-btn').addEventListener('click', () => openSettingsSection(null));

  // 桌面侧栏（宽屏显示）
  $('side-search-btn').addEventListener('click', () => setDrawerSearch(!S.drawerSearch));
  $('side-settings-btn').addEventListener('click', () => openSettingsSection(null));
  $('side-new-chat').addEventListener('click', newChat);
  $('side-images').addEventListener('click', () => { if (S.view !== 'chat') showView('chat'); openLibrary('IMAGE'); });
  $('side-files').addEventListener('click', () => { if (S.view !== 'chat') showView('chat'); openLibrary('FILE'); });
  $('side-more').addEventListener('click', () => showView('more'));

  // 消息
  $('messages').addEventListener('click', onMessageClick);
  $('messages').addEventListener('scroll', () => { S.stickBottom = isNearBottom(); updateScrollButton(); }, { passive: true });
  $('btn-scroll-bottom').addEventListener('click', () => { S.stickBottom = true; scrollToBottom(false); updateScrollButton(); });

  // 更多
  $('more-grid').addEventListener('click', e => { const b = e.target.closest('[data-more]'); if (b) runMoreAction(b.dataset.more); });
  $('more-results').addEventListener('click', e => {
    const b = e.target.closest('[data-cid]');
    if (!b) return;
    S.moreQuery = ''; $('more-search-input').value = '';
    selectConversation(b.dataset.cid);
  });
  const moreInput = $('more-search-input');
  moreInput.addEventListener('input', () => { S.moreQuery = moreInput.value; renderMore(); });
  moreInput.addEventListener('focus', () => $('more-search-wrap').classList.add('focused'));
  moreInput.addEventListener('blur', () => $('more-search-wrap').classList.remove('focused'));
  $('more-search-voice').addEventListener('click', () => {
    if (S.moreQuery) { S.moreQuery = ''; moreInput.value = ''; renderMore(); }
    else startVoiceInput();
  });

  // 弹层
  $('sheet-scrim').addEventListener('click', closeSheet);
  $('dialog-scrim').addEventListener('click', closeDialog);
  $('dialog').addEventListener('keydown', e => {
    if (e.key === 'Enter' && !e.isComposing && e.target.tagName === 'INPUT') {
      e.preventDefault();
      $('dialog').querySelector('.dialog-btn.primary')?.click();
    }
  });

  // 粘贴与拖放
  document.addEventListener('paste', e => {
    if (!S.ready || S.view !== 'chat' || !$('dialog').hidden || !$('sheet').hidden) return;
    const files = e.clipboardData?.files;
    if (files && files.length) { e.preventDefault(); addFiles(files); }
  });
  const chatView = $('chat-view');
  chatView.addEventListener('dragover', e => {
    if (e.dataTransfer?.types?.includes('Files')) { e.preventDefault(); $('drop-hint').hidden = false; }
  });
  chatView.addEventListener('dragleave', e => { if (!chatView.contains(e.relatedTarget)) $('drop-hint').hidden = true; });
  chatView.addEventListener('drop', e => {
    e.preventDefault(); $('drop-hint').hidden = true;
    if (e.dataTransfer?.files?.length) addFiles(e.dataTransfer.files);
  });

  // 键盘
  document.addEventListener('keydown', e => {
    if ((e.ctrlKey || e.metaKey) && !e.shiftKey && e.key.toLowerCase() === 'b' && S.ready) {
      e.preventDefault();
      toggleSide();
      return;
    }
    if (e.key === 'Escape') {
      if (!$('viewer').hidden) return closeViewer();
      if (!$('dialog').hidden) return closeDialog();
      if (!$('sheet').hidden) return closeSheet();
      if (!$('library').hidden) return closeLibrary();
      if (!$('attach-menu').hidden) return closeAttachMenu();
      if (S.drawerOpen) return closeDrawer();
      if (S.view === 'settings') return showView(S.settingsFrom || 'chat');
    }
    if (!$('viewer').hidden && S.viewer) {
      if (e.key === 'ArrowLeft') stepViewer(-1);
      else if (e.key === 'ArrowRight') stepViewer(1);
    }
  });

  // 登录
  $('login-form').addEventListener('submit', async e => {
    e.preventDefault();
    if ($('login-submit').disabled) return;
    const token = $('login-token').value.trim();
    if (!token) { $('login-error').textContent = '请输入访问令牌'; return; }
    $('login-submit').disabled = true;
    $('login-error').textContent = '';
    const prev = S.token;
    S.token = token;
    try {
      const res = await api('state');
      if (!res.ok) throw new ApiError('无法连接服务端', res.status);
      await res.json().catch(() => {});
      try { localStorage.setItem(LS.token, token); } catch {}
      $('login-view').hidden = true;
      startApp();
    } catch (err) {
      S.token = prev;
      $('login-error').textContent = err?.status === 401 ? '令牌无效，请检查后重试' : (err?.message || '连接失败，请稍后重试');
      $('login-submit').disabled = false;
    }
  });

  // 其他
  window.addEventListener('resize', () => {
    singularity?.resize();
    if (!S.ready) return;
    closeAttachMenu();
  });
  window.matchMedia('(prefers-color-scheme: dark)').addEventListener?.('change', () => { if (S.ready) applyTheme(); });
  desktopMQ.addEventListener?.('change', () => { if (!S.ready) return; closeDrawer(); applySideState(); renderAll(); });
  document.addEventListener('visibilitychange', () => { if (!document.hidden && S.ready) { syncNow(); recoverReplies(); } });
  window.addEventListener('focus', () => { if (S.ready) syncNow(); });
  window.addEventListener('online', () => { if (S.ready) syncNow(); });
  try { new ResizeObserver(() => { singularity?.resize(); }).observe($('greeting')); } catch {}

  // 侧栏边缘滑动
  let touchStart = null;
  document.addEventListener('touchstart', e => {
    if (isDesktop() || e.touches.length !== 1 || !S.ready) return;
    const t = e.touches[0];
    if (!S.drawerOpen && t.clientX > 26) return;
    touchStart = { x: t.clientX, y: t.clientY };
  }, { passive: true });
  document.addEventListener('touchend', e => {
    if (!touchStart) return;
    const t = e.changedTouches[0];
    const dx = t.clientX - touchStart.x, dy = t.clientY - touchStart.y;
    const start = touchStart;
    touchStart = null;
    if (Math.abs(dx) < 56 || Math.abs(dx) < Math.abs(dy) * 1.4) return;
    if (!S.drawerOpen && dx > 0 && start.x <= 26) openDrawer();
    else if (S.drawerOpen && dx < 0) closeDrawer();
  }, { passive: true });
}

// ---------- 启动、登录与退出 ----------
function initIcons() {
  $('login-logo').innerHTML = LOGO;
  $('greeting-title').textContent = weekdayGreeting();
  $('btn-scroll-bottom').innerHTML = icon('chevronDown', 24);
  $('btn-plus').innerHTML = icon('plus', 25);
  $('drawer-search-btn').innerHTML = icon('search', 25);
  $('drawer-settings-btn').innerHTML = icon('settings', 25);
  $('side-search-btn').innerHTML = icon('search', 20);
  $('side-settings-btn').innerHTML = icon('settings', 20);
  $('drawer-search-clear').innerHTML = icon('close', 18);
  $('more-search-icon').innerHTML = icon('search', 28);
  $('more-search-voice').innerHTML = icon('mic', 27);
  updateSoundButton();
  document.querySelectorAll('[data-icon]').forEach(el => {
    const size = el.classList.contains('drawer-nav-icon') ? 28 : el.classList.contains('new-chat-icon') ? 25 : 24;
    el.innerHTML = icon(el.dataset.icon, size);
  });
}

function startApp() {
  S.ready = true;
  $('login-view').hidden = true;
  $('app').hidden = false;
  S.view = 'chat';
  $('greeting-title').textContent = weekdayGreeting();
  renderAll();
  renderTray();
  scheduleSingularityResize();
  syncNow();
  recoverReplies();
  clearInterval(syncInterval);
  syncInterval = setInterval(() => {
    if (document.hidden || !S.ready) return;
    syncNow();
    recoverReplies();
  }, 5000);
}

function showLogin(message = '') {
  S.ready = false;
  clearInterval(syncInterval); syncInterval = 0;
  for (const entry of S.streaming.values()) entry.controller.abort();
  S.streaming.clear();
  closeDrawer(); closeAttachMenu(); closeSheet(); closeDialog(); closeViewer(); closeLibrary();
  $('app').hidden = true;
  $('login-view').hidden = false;
  $('login-error').textContent = message;
  $('login-token').value = '';
  $('login-submit').disabled = false;
  setTimeout(() => { try { $('login-token').focus(); } catch {} }, 80);
}

function logout() {
  confirmDialog('退出登录', '将清除此浏览器保存的访问令牌，本机缓存会保留。', '退出', () => {
    try { localStorage.removeItem(LS.token); } catch {}
    S.token = '';
    showLogin('已退出登录');
  }, true);
}

async function boot() {
  try { S.sideCollapsed = localStorage.getItem('chattpg.sideCollapsed') === '1'; } catch {}
  loadLocal();
  S.singularity = loadSingularityPrefs();
  initIcons();
  singularity = createSingularity({
    initialDark: resolvedDark(),
    density: S.singularity.density,
    soundEnabled: S.singularity.sound,
    onThemeChange: dark => updateSettings({ themeMode: dark ? 'DARK' : 'LIGHT' })
  });
  singularity.resize();
  singularity.start();
  applyTheme();
  bindEvents();
  const urlToken = readTokenFromUrl();
  if (urlToken) { try { localStorage.setItem(LS.token, urlToken); } catch {} }
  S.token = urlToken || localStorage.getItem(LS.token) || '';
  if (!S.token) { showLogin(); return; }
  try {
    const res = await api('state');
    if (!res.ok) throw new ApiError('无法连接服务端', res.status);
    await res.json().catch(() => {});
    startApp();
  } catch (e) {
    if (e?.status === 401) {
      try { localStorage.removeItem(LS.token); } catch {}
      S.token = '';
      showLogin('令牌无效或已失效，请重新输入');
    } else {
      startApp();
      toast('离线模式：' + (e?.message || '无法连接服务端'));
    }
  }
}

boot();
