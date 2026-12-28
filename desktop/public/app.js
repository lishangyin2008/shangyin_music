import { parseLyrics, guideLyrics, indexAt, formatTime } from './lyrics.js';
import { AudioEngine, EQ_HZ, EQ_LABELS, EQ_NAMES, EQ_CURVES, sampleResponseDb } from './audio.js';
import { qrSvgData } from './qr.js';

// 读取服务端注入的随机会话 CSRF 令牌（严禁内联脚本，配合严格 CSP）
const TOKEN = document.querySelector('meta[name="shangyin-token"]')?.content || '';

const COVER_PALETTES = [
  { amb1: '#244465', amb2: '#132438', accent: '#bfe3ff', rgb: '191, 227, 255', glow: '92, 127, 168', ink: '#0b1018' },
  { amb1: '#66202f', amb2: '#2c1118', accent: '#ff5c6c', rgb: '255, 92, 108', glow: '200, 75, 82', ink: '#fff6f7' },
  { amb1: '#24473e', amb2: '#10241f', accent: '#abeddb', rgb: '171, 237, 219', glow: '90, 128, 104', ink: '#061f18' },
  { amb1: '#393449', amb2: '#1a1826', accent: '#dfd0ff', rgb: '223, 208, 255', glow: '110, 109, 125', ink: '#120d1f' },
];
const VIEW_META = {
  home: { title: '首页', sub: '商隐音乐 · 桌面液态玻璃工作台' },
  search: { title: '搜索', sub: '网易云与 QQ 音乐双平台统一检索与匹配' },
  library: { title: '资料库', sub: '本地曲库、收藏、双平台歌单与离线缓存' },
  records: { title: '唱片架', sub: '点击封套抽出黑胶唱片，浏览专辑曲目' },
  calendar: { title: '听歌日历', sub: '仅记录本机真实播放时长，不伪造统计' },
  device: { title: '设备传输', sub: '批量复制本地 MP3 至 U 盘或外接随身听' },
};
const TIER_SHORT = { 1: 'HD', 2: '无损', 3: 'Hi-Res' };
const SOURCE_ORDER_LABELS = ['自动切换（双平台）', '网易云优先', 'QQ 音乐优先', '仅本地离线'];

// 应用状态
let state = null;
let auth = { netease: { bound: false, badge: '未绑定' }, qq: { bound: false, badge: '未绑定' } };
let offlineCache = { totalBytes: 0, items: [] };
let cacheBytes = 0;
let dataDir = '';
let remotePlaylists = { neteaseCreated: [], neteaseSubscribed: [], qqPlaylists: [], loaded: false, loading: false, error: '' };

let currentView = 'home';
let libTab = 'all';
const playlistPlatforms = { all: '全部', local: '本机', ne: '网易云', qq: 'QQ 音乐' };
const remembered = localStorage.getItem('pl-platform');
let plPlatform = Object.hasOwn(playlistPlatforms, remembered) ? remembered : 'all';
const folded = new Set((localStorage.getItem('pl-folded') || '').split(',').filter(Boolean));
let activePlaylist = null; // { kind: 'local'|'remote', data, tracks }
let searchState = { q: '', filter: 'all', results: [], mergedCount: 0, neCount: 0, qqCount: 0, loading: false, error: '' };
let openAlbumKey = null;
let calMonth = new Date();
let calSelectedDay = todayKey();
let deckCursor = 0;
let npOpen = false;
let currentDrawer = null;
let drawerCloseFn = null;
let saveTimer = null;
let zenTimer = null;
let lyricBrowseTimer = null;
let lyricBrowsing = false;
let lyricBrowseIdx = -1;
let currentSheet = guideLyrics(0);
let currentLyricIdx = -1;
let lastPositionMs = 0;
let lastDurationMs = 32000;
let lastStreamInfo = { source: '本地演示', tier: '320 kbps' };
let trackOffsets = new Map(); // uid -> seconds
let pendingLrcTargetIdx = -1;
let muted = false;
let dlRunning = false;
let dlPaused = false;
let deviceSelected = new Set();
let deviceDir = '';
let activeDeviceResult = null;
let dragQueueFrom = -1;

// DOM 快捷引用
const $ = (id) => document.getElementById(id);
const el = (tag, cls, html) => {
  const n = document.createElement(tag);
  if (cls) n.className = cls;
  if (html !== undefined) n.innerHTML = html;
  return n;
};
const esc = (s) => String(s ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));

function todayKey(d = new Date()) {
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
}
function formatBytes(b) {
  const n = Number(b || 0);
  if (n < 1024) return `${n} B`;
  if (n < 1024 * 1024) return `${(n / 1024).toFixed(1)} KB`;
  return `${(n / (1024 * 1024)).toFixed(1)} MB`;
}
function formatDurationHuman(sec) {
  const s = Math.max(0, Math.floor(Number(sec || 0)));
  const h = Math.floor(s / 3600);
  const m = Math.floor((s % 3600) / 60);
  if (h > 0) return `${h} 小时 ${m} 分钟`;
  if (m > 0) return `${m} 分钟`;
  return `${s} 秒`;
}
function isCachedSong(song) {
  if (!song) return false;
  const base = song.neteaseId > 0 ? `ne_${song.neteaseId}.` : song.qqMid ? `qq_${String(song.qqMid).replace(/[^A-Za-z0-9_-]/g, '')}.` : '';
  if (!base) return false;
  return (offlineCache.items || []).some((it) => it.name.startsWith(base));
}
function cachedFileName(song) {
  const base = song?.neteaseId > 0 ? `ne_${song.neteaseId}.` : song?.qqMid ? `qq_${String(song.qqMid).replace(/[^A-Za-z0-9_-]/g, '')}.` : '';
  if (!base) return '';
  return (offlineCache.items || []).find((it) => it.name.startsWith(base))?.name || '';
}
function paletteIndexForSong(song) {
  if (!song) return 0;
  if (song.art >= 0 && song.art <= 3) return song.art;
  let hash = 0;
  const seed = song.name || 'S';
  for (let i = 0; i < seed.length; i++) hash = (hash * 31 + seed.charCodeAt(i)) | 0;
  return Math.abs(hash) % 4;
}
function proxyCover(url, big = false) {
  if (!url) return '';
  return `/api/cover?url=${encodeURIComponent(url)}&big=${big ? '1' : '0'}`;
}
function coverHtml(song, big = false, extraClass = '') {
  if (song?.coverUrl) {
    return `<div class="cover-art ${extraClass}"><img src="${esc(proxyCover(song.coverUrl, big))}" alt="" loading="lazy"></div>`;
  }
  if (song && song.art >= 0 && song.art <= 3) {
    return `<div class="cover-art is-demo is-demo-${song.art} ${extraClass}"></div>`;
  }
  const idx = paletteIndexForSong(song);
  const p = COVER_PALETTES[idx];
  const ch = esc((song?.name || '音').slice(0, 1).toUpperCase());
  return `<div class="cover-art ${extraClass}" style="background:linear-gradient(135deg,${p.amb1},${p.amb2})"><div class="cover-monogram">${ch}</div></div>`;
}
function coverRawUrl(song, big = true) {
  if (song?.coverUrl) return proxyCover(song.coverUrl, big);
  return '/assets/app-icon.png';
}
function originBadgesHtml(song) {
  const o = Number(song?.origins || 0);
  const parts = [];
  if (isCachedSong(song)) parts.push('<span class="src-badge is-cached">已缓存</span>');
  if ((o & 4) && (o & 8)) parts.push('<span class="src-badge is-dual">双源匹配</span>');
  else if (o & 4) parts.push('<span class="src-badge is-ne">网易云</span>');
  else if (o & 8) parts.push('<span class="src-badge is-qq">QQ 音乐</span>');
  else if (o & 2) parts.push('<span class="src-badge">本地</span>');
  else if (o & 1) parts.push('<span class="src-badge">演示</span>');
  if (song?.vipOnly) parts.push('<span class="src-badge is-vip">VIP</span>');
  return parts.join('');
}

// API 封装（自动附带 X-Shangyin-Token）
async function api(url, opts = {}) {
  const headers = { ...(opts.headers || {}) };
  if (opts.method && opts.method !== 'GET' && opts.method !== 'HEAD') {
    headers['X-Shangyin-Token'] = TOKEN;
  }
  if (opts.json !== undefined) {
    headers['Content-Type'] = 'application/json; charset=utf-8';
    opts.body = JSON.stringify(opts.json);
    delete opts.json;
  }
  const res = await fetch(url, { ...opts, headers });
  const text = await res.text();
  let data = {};
  try { data = text ? JSON.parse(text) : {}; } catch { data = { error: text || `HTTP ${res.status}` }; }
  if (!res.ok) throw new Error(data.error || `请求失败 (${res.status})`);
  return data;
}

function toast(msg, isErr = false) {
  const box = $('toast-stack');
  const t = el('div', `toast${isErr ? ' is-err' : ''}`);
  t.textContent = msg;
  box.appendChild(t);
  setTimeout(() => {
    t.style.opacity = '0';
    t.style.transform = 'translateY(-8px)';
    t.style.transition = 'opacity 220ms ease, transform 220ms ease';
    setTimeout(() => t.remove(), 240);
  }, 2600);
}

function scheduleSave(immediate = false) {
  clearTimeout(saveTimer);
  const run = async () => {
    if (!state) return;
    try { await api('/api/state', { method: 'POST', json: state }); } catch {}
  };
  if (immediate) run();
  else saveTimer = setTimeout(run, 420);
}

// 音频引擎实例
const engine = new AudioEngine({
  onState: (playing) => {
    updatePlayButtons(playing);
    $('np-art-stage')?.classList.toggle('is-playing', playing);
    if (playing) resetZenTimer();
    else {
      clearTimeout(zenTimer);
      scheduleSave(true);
    }
  },
  onTime: (posMs, durMs) => {
    lastPositionMs = posMs;
    if (durMs > 0) lastDurationMs = durMs;
    updateProgressUi(posMs, lastDurationMs);
    syncLyricHighlight(posMs);
  },
  onMeta: (durMs) => {
    if (durMs > 0) {
      lastDurationMs = durMs;
      const cur = currentSong();
      if (cur && !cur.duration) {
        cur.duration = Math.round(durMs);
        scheduleSave();
      }
      updateProgressUi(lastPositionMs, lastDurationMs);
    }
  },
  onEnded: () => {
    if (Number(state?.mode) === 2) {
      engine.seek(0);
      engine.play().catch(() => {});
      return;
    }
    playNext(1);
  },
  onError: (msg) => {
    toast(msg, true);
    updatePlayButtons(false);
  },
});

// 真实听歌时长累计（每秒检测播放状态，绝不伪造数据）
let listenedUnsaved = 0;
setInterval(() => {
  if (!state || !engine.isPlaying) return;
  const k = todayKey();
  state.listeningSeconds = state.listeningSeconds || {};
  state.listeningSeconds[k] = Number(state.listeningSeconds[k] || 0) + 1;
  listenedUnsaved++;
  if (currentView === 'home') {
    const miniVal = document.querySelector('[data-mini-today]');
    if (miniVal) miniVal.textContent = formatDurationHuman(state.listeningSeconds[k]);
  }
  if (listenedUnsaved >= 15) {
    listenedUnsaved = 0;
    scheduleSave();
  }
}, 1000);
window.addEventListener('beforeunload', () => {
  if (state) {
    state.resumeMs = Math.floor(lastPositionMs);
    fetch('/api/state', {
      method: 'POST',
      keepalive: true,
      headers: { 'Content-Type': 'application/json', 'X-Shangyin-Token': TOKEN },
      body: JSON.stringify(state),
    }).catch(() => {});
  }
});

function currentSong() {
  if (!state?.songs?.length) return null;
  const i = Math.max(0, Math.min(state.songs.length - 1, Number(state.current || 0)));
  return state.songs[i];
}

function applyAccent() {
  const song = currentSong();
  const mode = Number(state?.prefs?.accentMode || 0);
  const root = document.documentElement.style;
  let pal;
  if (mode === 1) {
    pal = { amb1: '#5d1c29', amb2: '#230e15', accent: '#fa2d48', rgb: '250, 45, 72', glow: '250, 45, 72', ink: '#fff' };
  } else if (mode === 2) {
    pal = { amb1: '#2f323d', amb2: '#161820', accent: '#f2f2f7', rgb: '242, 242, 247', glow: '185, 190, 204', ink: '#111216' };
  } else {
    pal = COVER_PALETTES[paletteIndexForSong(song)];
  }
  root.setProperty('--amb-1', pal.amb1);
  root.setProperty('--amb-2', pal.amb2);
  root.setProperty('--accent', pal.accent);
  root.setProperty('--accent-rgb', pal.rgb);
  root.setProperty('--glow-rgb', pal.glow);
  root.setProperty('--accent-ink', pal.ink);
  document.body.classList.toggle('reduce-motion', Boolean(state?.sound?.reduceMotion));
  root.setProperty('--lyric-scale', String(state?.prefs?.lyricFontScale || 1));
}

function updateNetworkStatus() {
  const offline = Number(state?.prefs?.globalSourceOrder) === 3;
  const ns = $('net-status');
  const dot = ns.querySelector('.dot');
  const span = ns.querySelector('span');
  dot.className = `dot${offline ? ' is-off' : ''}`;
  span.textContent = offline ? '仅本地离线' : '在线就绪';

  const pill = $('account-pill-text');
  const pillDot = $('btn-account-pill').querySelector('.dot');
  const ne = auth.netease?.bound;
  const qq = auth.qq?.bound;
  if (offline) {
    pill.textContent = '离线模式';
    pillDot.className = 'dot is-off';
  } else if (ne && qq) {
    pill.textContent = '双平台已绑定';
    pillDot.className = 'dot';
  } else if (ne) {
    pill.textContent = auth.netease.nickname || '网易云已绑定';
    pillDot.className = 'dot';
  } else if (qq) {
    pill.textContent = auth.qq.nickname || 'QQ 已绑定';
    pillDot.className = 'dot';
  } else {
    pill.textContent = '绑定账号';
    pillDot.className = 'dot is-warn';
  }
}

function updatePlayButtons(playing) {
  $('btn-dock-play').classList.toggle('is-playing', playing);
  $('btn-np-play').classList.toggle('is-playing', playing);
  $('btn-dock-play').setAttribute('aria-label', playing ? '暂停' : '播放');
}

function updateModeButtons() {
  const mode = Number(state?.mode || 0);
  const shuf = mode === 3;
  $('btn-dock-shuffle').classList.toggle('is-active', shuf);
  $('btn-np-shuffle').classList.toggle('is-active', shuf);
  $('btn-dock-mode').classList.toggle('is-active', mode === 1 || mode === 2);
  $('btn-np-mode').classList.toggle('is-active', mode === 1 || mode === 2);
  $('mode-one-dot').hidden = mode !== 2;
  $('np-mode-one-dot').hidden = mode !== 2;
}

function updatePlayerChrome() {
  const song = currentSong();
  if (!song) return;
  applyAccent();
  updateModeButtons();
  $('dock-cover').innerHTML = coverHtml(song, false);
  $('dock-title').textContent = song.name;
  $('dock-artist').textContent = song.artist || '未知歌手';
  $('btn-dock-like').classList.toggle('is-liked', Boolean(song.liked));
  $('btn-dock-tier').textContent = TIER_SHORT[Number(state.prefer || 1)] || 'HD';

  // 全屏播放页同步
  $('np-cover-card').innerHTML = coverHtml(song, true);
  $('np-title').textContent = song.name;
  $('np-artist').textContent = [song.artist || '未知歌手', song.album].filter(Boolean).join(' · ');
  $('btn-np-like').classList.toggle('is-liked', Boolean(song.liked));
  $('np-source-chip').textContent = `${lastStreamInfo.source}${lastStreamInfo.tier ? ` · ${lastStreamInfo.tier}` : ''}`;
  $('np-art-stage').classList.toggle('is-vinyl', Boolean(state.sound?.vinyl));
  $('np-art-stage').classList.toggle('is-playing', engine.isPlaying);

  document.querySelectorAll('#np-quality-row .q-card').forEach((btn) => {
    btn.classList.toggle('is-active', Number(btn.dataset.tier) === Number(state.prefer || 1));
  });

  const cached = isCachedSong(song);
  const cacheBtn = $('btn-np-cache');
  if (song.neteaseId > 0 || song.qqMid) {
    cacheBtn.hidden = false;
    cacheBtn.textContent = cached ? '已离线缓存' : '下载缓存';
    cacheBtn.classList.toggle('is-active', cached);
  } else {
    cacheBtn.hidden = true;
  }
  const albKey = albumKeyOf(song);
  const favAlb = (state.favoriteAlbums || []).includes(albKey);
  $('btn-np-album').textContent = favAlb ? '已收藏专辑' : '收藏专辑';
  $('btn-np-album').classList.toggle('is-active', favAlb);

  const offSec = trackOffsets.get(song.uid) || 0;
  $('lyric-offset-slider').value = String(offSec);
  $('lyric-offset-val').textContent = `${offSec >= 0 ? '+' : ''}${offSec.toFixed(1)}s`;
  $('btn-lyric-trans').classList.toggle('is-active', Boolean(state.prefs?.showTranslation));
  $('btn-np-zen').classList.toggle('is-active', $('now-playing').classList.contains('is-zen'));
}

function updateProgressUi(posMs, durMs) {
  const safeDur = Math.max(1000, durMs || 32000);
  const pct = Math.max(0, Math.min(100, (posMs / safeDur) * 100));
  $('dock-progress-fill').style.width = `${pct}%`;
  $('dock-progress-thumb').style.left = `${pct}%`;
  $('dock-pos').textContent = formatTime(posMs);
  $('dock-dur').textContent = formatTime(durMs || safeDur);
  $('np-seek-fill').style.width = `${pct}%`;
  $('np-seek-thumb').style.left = `${pct}%`;
  $('np-pos').textContent = formatTime(posMs);
  $('np-dur').textContent = formatTime(durMs || safeDur);
}

// 音源解析与播放
function audioUrlForSong(song) {
  if (!song) return '';
  const localFile = (song.files || [])[0];
  if (localFile?.uri) return localFile.uri;
  if (song.neteaseId > 0 || song.qqMid) {
    const policy = song.preferredSource || state.prefs?.globalSourceOrder || 0;
    const prefer = Number(state.prefer || 1);
    return `/api/stream?neteaseId=${encodeURIComponent(song.neteaseId || 0)}&qqMid=${encodeURIComponent(song.qqMid || '')}&prefer=${prefer}&sourceOrder=${policy}`;
  }
  return '';
}

async function playSongIndex(idx, { startMs = 0, autoPlay = true } = {}) {
  if (!state?.songs?.length) return;
  const clamped = Math.max(0, Math.min(state.songs.length - 1, idx));
  state.current = clamped;
  const song = state.songs[clamped];
  state.history = [clamped, ...(state.history || []).filter((x) => x !== clamped)].slice(0, 30);
  if (!state.queue.includes(clamped)) state.queue.push(clamped);

  lastPositionMs = startMs;
  lastDurationMs = song.duration || 32000;

  if (song.files?.[0]?.uri?.startsWith('/assets/')) {
    lastStreamInfo = { source: '本地演示', tier: 'MP3 · 320 kbps' };
  } else if (song.files?.[0]?.uri?.startsWith('/local/')) {
    const ext = (song.files[0].codec || '').replace('audio/', '').toUpperCase() || 'LOCAL';
    lastStreamInfo = { source: '本地曲库', tier: ext };
  } else if (isCachedSong(song)) {
    lastStreamInfo = { source: '本地缓存', tier: cachedFileName(song).split('.').pop()?.toUpperCase() || 'AUDIO' };
  } else {
    lastStreamInfo = { source: '正在解析音源…', tier: TIER_SHORT[Number(state.prefer || 1)] || 'HD' };
  }

  updatePlayerChrome();
  updateProgressUi(startMs, lastDurationMs);
  renderRailPlaylists();
  loadLyricsForSong(song);
  scheduleSave();

  const url = audioUrlForSong(song);
  if (!url) {
    toast('该曲目暂无可用音源', true);
    return;
  }

  try {
    await engine.loadAndPlay(url, { startMs, autoPlay, fade: Boolean(state.sound?.fade) });
    if (song.neteaseId > 0 || song.qqMid) {
      api(`/api/stream/meta?neteaseId=${encodeURIComponent(song.neteaseId || 0)}&qqMid=${encodeURIComponent(song.qqMid || '')}`)
        .then((meta) => {
          if (currentSong()?.uid === song.uid && meta.source) {
            lastStreamInfo = { source: meta.source, tier: meta.tier };
            $('np-source-chip').textContent = `${meta.source}${meta.tier ? ` · ${meta.tier}` : ''}`;
          }
        })
        .catch(() => {});
    }
    engine.updateMediaSession(
      { ...song, artworkUrl: coverRawUrl(song, true) },
      {
        play: () => engine.play().catch(() => {}),
        pause: () => engine.pause(),
        prev: () => playNext(-1),
        next: () => playNext(1),
        seekTo: (d) => engine.seek((d.seekTime || 0) * 1000),
      },
    );
  } catch (err) {
    if (autoPlay) toast(err?.message || '播放失败，请检查音源或账号状态', true);
  }

  if (currentView === 'home' || currentView === 'library') renderView();
}

function playNext(step = 1) {
  const q = state?.queue?.length ? state.queue : state.songs.map((_, i) => i);
  if (!q.length) return;
  if (Number(state.mode) === 3 && q.length > 1) {
    let pick = state.current;
    while (pick === state.current) pick = q[Math.floor(Math.random() * q.length)];
    playSongIndex(pick);
    return;
  }
  const pos = q.indexOf(state.current);
  const nextPos = pos >= 0 ? (pos + step + q.length) % q.length : 0;
  playSongIndex(q[nextPos]);
}

function addOrFindTrack(remote) {
  const existingIdx = state.songs.findIndex((s) =>
    (remote.neteaseId > 0 && s.neteaseId === remote.neteaseId) ||
    (remote.qqMid && s.qqMid === remote.qqMid)
  );
  if (existingIdx >= 0) {
    const s = state.songs[existingIdx];
    if (!s.coverUrl && remote.coverUrl) s.coverUrl = remote.coverUrl;
    if (!s.qqMid && remote.qqMid) { s.qqMid = remote.qqMid; s.origins |= 8; }
    if (!s.neteaseId && remote.neteaseId) { s.neteaseId = remote.neteaseId; s.origins |= 4; }
    return existingIdx;
  }
  const idx = state.songs.length;
  state.songs.push({
    uid: `online-${Date.now()}-${Math.random().toString(36).slice(2, 7)}`,
    name: remote.title || remote.name || '未命名',
    artist: remote.artist || '',
    album: remote.album || '',
    duration: Number(remote.durationMs ?? remote.duration ?? 0),
    art: -1 - idx,
    origins: Number(remote.origins || ((remote.neteaseId ? 4 : 0) | (remote.qqMid ? 8 : 0))),
    liked: false,
    files: [],
    neteaseId: Number(remote.neteaseId || 0),
    qqMid: remote.qqMid || '',
    coverUrl: remote.coverUrl || '',
    preferredSource: 0,
    lyricUri: '',
    vipOnly: Boolean(remote.vipOnly),
  });
  scheduleSave();
  return idx;
}

function handleOnlineTrackClick(remote, forceAsk = false) {
  const ask = forceAsk || Boolean(state.prefs?.askSourceOnClick);
  if (ask && remote.neteaseId > 0 && remote.qqMid) {
    openModal('选择播放音源', `<p>「${esc(remote.title || remote.name)}」已匹配双平台，请选择优先音源：</p>`, [
      { label: '网易云优先', primary: true, onClick: () => { const idx = addOrFindTrack(remote); state.songs[idx].preferredSource = 1; playSongIndex(idx); } },
      { label: 'QQ 音乐优先', onClick: () => { const idx = addOrFindTrack(remote); state.songs[idx].preferredSource = 2; playSongIndex(idx); } },
    ]);
    return;
  }
  const idx = addOrFindTrack(remote);
  playSongIndex(idx);
}

// ═══════════ 歌词加载、渲染、浏览虚线与沉浸全屏 ═══════════
async function loadLyricsForSong(song) {
  currentLyricIdx = -1;
  lyricBrowsing = false;
  $('lyric-guide-layer').hidden = true;
  clearSeekPreview();

  if (!song) {
    currentSheet = guideLyrics(0);
    renderLyrics();
    return;
  }
  if (song.lyricText) {
    currentSheet = parseLyrics(song.lyricText);
    $('lyric-tag').textContent = '已导入 LRC 歌词';
    renderLyrics();
    return;
  }
  if (song.origins & 1) {
    currentSheet = guideLyrics(song.art);
    $('lyric-tag').textContent = '引导词 · 非歌词';
    renderLyrics();
    return;
  }
  if (song.neteaseId > 0 && Number(state.prefs?.globalSourceOrder) !== 3) {
    $('lyric-tag').textContent = '正在加载歌词…';
    renderLyrics();
    try {
      const res = await api(`/api/lyrics?neteaseId=${song.neteaseId}`);
      if (currentSong()?.uid !== song.uid) return;
      if (res.lrc) {
        currentSheet = parseLyrics(res.lrc, res.trans || '');
        $('lyric-tag').textContent = currentSheet.synced ? '网易云同步歌词' : '纯文本歌词';
      } else {
        currentSheet = { synced: false, isGuide: false, lines: [{ timeMs: 0, text: '暂无歌词，可点击下方导入本地 LRC', trans: '', words: null }] };
        $('lyric-tag').textContent = '暂无歌词';
      }
    } catch {
      currentSheet = { synced: false, isGuide: false, lines: [{ timeMs: 0, text: '歌词加载失败', trans: '', words: null }] };
      $('lyric-tag').textContent = '歌词不可用';
    }
    renderLyrics();
    return;
  }
  currentSheet = { synced: false, isGuide: false, lines: [{ timeMs: 0, text: '暂无本地歌词，点击「导入 LRC」添加', trans: '', words: null }] };
  $('lyric-tag').textContent = '本地曲目';
  renderLyrics();
}

function renderLyrics() {
  const track = $('lyric-track');
  const showTrans = Boolean(state?.prefs?.showTranslation);
  track.innerHTML = (currentSheet.lines || []).map((line, i) => {
    const inner = line.words?.length
      ? line.words.map((w, wi) => `<span class="w-span" data-w="${wi}" data-wt="${w.timeMs}">${esc(w.text)}</span>`).join('')
      : esc(line.text);
    const trans = showTrans && line.trans ? `<span class="l-trans">${esc(line.trans)}</span>` : '';
    return `<button class="lyric-line" type="button" data-lidx="${i}" data-lt="${line.timeMs}">${inner}${trans}</button>`;
  }).join('');

  track.querySelectorAll('.lyric-line').forEach((btn) => {
    btn.addEventListener('click', () => {
      const t = Number(btn.dataset.lt || 0);
      const song = currentSong();
      const offMs = (trackOffsets.get(song?.uid) || 0) * 1000;
      if (currentSheet.synced) {
        engine.seek(Math.max(0, t - offMs));
        exitLyricBrowse();
        if (!engine.isPlaying) engine.play().catch(() => {});
      }
    });
  });
  syncLyricHighlight(lastPositionMs, true);
}

function syncLyricHighlight(posMs, forceScroll = false) {
  if (!currentSheet?.lines?.length) return;
  const song = currentSong();
  const offMs = (trackOffsets.get(song?.uid) || 0) * 1000;
  const effectiveMs = posMs + offMs;
  const idx = indexAt(currentSheet, effectiveMs);
  if (idx !== currentLyricIdx || forceScroll) {
    currentLyricIdx = idx;
    const nodes = $('lyric-track').querySelectorAll('.lyric-line');
    nodes.forEach((n, i) => n.classList.toggle('is-active', i === idx));
    if (npOpen && !lyricBrowsing && idx >= 0 && nodes[idx]) {
      const vp = $('lyric-viewport');
      const target = nodes[idx].offsetTop - vp.clientHeight * 0.44 + nodes[idx].offsetHeight * 0.5;
      vp.scrollTo({ top: Math.max(0, target), behavior: forceScroll ? 'auto' : 'smooth' });
    }
  }
  // 逐字高亮
  if (idx >= 0 && currentSheet.lines[idx]?.words?.length) {
    const activeNode = $('lyric-track').querySelector(`.lyric-line[data-lidx="${idx}"]`);
    activeNode?.querySelectorAll('.w-span').forEach((sp) => {
      sp.classList.toggle('is-lit', Number(sp.dataset.wt) <= effectiveMs);
    });
  }
}

function showSeekPreview(targetMs) {
  const dur = Math.max(1000, lastDurationMs || 32000);
  const curPct = Math.max(0, Math.min(100, (lastPositionMs / dur) * 100));
  const tgtPct = Math.max(0, Math.min(100, (targetMs / dur) * 100));
  const left = Math.min(curPct, tgtPct);
  const width = Math.abs(tgtPct - curPct);
  const track = $('np-seek-bar').querySelector('.np-seek-track');
  track.classList.add('is-scrubbing');
  const ghost = $('np-seek-ghost');
  ghost.style.left = `${left}%`;
  ghost.style.width = `${width}%`;
  ghost.hidden = false;
  const marker = $('np-seek-marker');
  marker.style.left = `${tgtPct}%`;
  marker.hidden = false;
  const label = $('np-ghost-label');
  label.textContent = `目标歌词 ${formatTime(targetMs)}`;
  label.hidden = false;
}

function clearSeekPreview() {
  $('np-seek-bar')?.querySelector('.np-seek-track')?.classList.remove('is-scrubbing');
  $('np-seek-ghost').hidden = true;
  $('np-seek-marker').hidden = true;
  $('np-ghost-label').hidden = true;
}

function handleLyricScroll() {
  if (!npOpen || !currentSheet?.synced) return;
  const vp = $('lyric-viewport');
  const centerY = vp.scrollTop + vp.clientHeight * 0.45;
  const nodes = $('lyric-track').querySelectorAll('.lyric-line');
  let best = -1;
  let bestDist = Infinity;
  nodes.forEach((n, i) => {
    const mid = n.offsetTop + n.offsetHeight * 0.5;
    const d = Math.abs(mid - centerY);
    if (d < bestDist) { bestDist = d; best = i; }
  });
  if (best < 0) return;
  lyricBrowsing = true;
  lyricBrowseIdx = best;
  nodes.forEach((n, i) => n.classList.toggle('is-guide-target', i === best));
  const t = Number(currentSheet.lines[best]?.timeMs || 0);
  $('btn-lyric-jump').textContent = `▶ ${formatTime(t)}`;
  $('lyric-guide-layer').hidden = false;
  showSeekPreview(t);
  clearTimeout(lyricBrowseTimer);
  lyricBrowseTimer = setTimeout(exitLyricBrowse, 3800);
}

function exitLyricBrowse() {
  lyricBrowsing = false;
  lyricBrowseIdx = -1;
  clearTimeout(lyricBrowseTimer);
  $('lyric-guide-layer').hidden = true;
  $('lyric-track').querySelectorAll('.lyric-line').forEach((n) => n.classList.remove('is-guide-target'));
  clearSeekPreview();
  syncLyricHighlight(lastPositionMs, true);
}

function resetZenTimer() {
  clearTimeout(zenTimer);
  const np = $('now-playing');
  np.classList.remove('is-zen');
  $('btn-np-zen').classList.remove('is-active');
  const wait = Number(state?.prefs?.zenIdleSeconds ?? 4.2);
  if (!npOpen || wait <= 0 || !engine.isPlaying) return;
  zenTimer = setTimeout(() => {
    if (npOpen && !lyricBrowsing && engine.isPlaying && !currentDrawer) {
      np.classList.add('is-zen');
      $('btn-np-zen').classList.add('is-active');
    }
  }, wait * 1000);
}

function openNowPlaying() {
  npOpen = true;
  const np = $('now-playing');
  np.classList.add('is-open');
  np.setAttribute('aria-hidden', 'false');
  syncLyricHighlight(lastPositionMs, true);
  resetZenTimer();
}

function closeNowPlaying() {
  if (!npOpen) return;
  npOpen = false;
  clearTimeout(zenTimer);
  exitLyricBrowse();
  const np = $('now-playing');
  np.classList.remove('is-zen', 'is-open');
  np.setAttribute('aria-hidden', 'true');
}

// ═══════════ 视图切换与渲染 ═══════════
function switchView(view) {
  if (!VIEW_META[view]) return;
  currentView = view;
  if (view !== 'library') activePlaylist = null;
  document.querySelectorAll('#rail-nav .nav-item').forEach((b) => b.classList.toggle('is-active', b.dataset.view === view));
  $('stage-title').textContent = VIEW_META[view].title;
  $('stage-sub').textContent = VIEW_META[view].sub;
  $('main-stage').scrollTop = 0;
  renderView();
}

function renderView() {
  const root = $('view-root');
  // 重新触发轻微进入动画
  root.style.animation = 'none';
  void root.offsetWidth;
  root.style.animation = '';

  if (currentView === 'home') renderHome(root);
  else if (currentView === 'search') renderSearch(root);
  else if (currentView === 'library') renderLibrary(root);
  else if (currentView === 'records') renderRecords(root);
  else if (currentView === 'calendar') renderCalendar(root);
  else if (currentView === 'device') renderDevice(root);
}

function renderRailPlaylists() {
  const box = $('rail-playlists');
  const locals = state?.playlists || [];
  const remotes = [
    ...(remotePlaylists.neteaseCreated || []),
    ...(remotePlaylists.neteaseSubscribed || []),
    ...(remotePlaylists.qqPlaylists || []),
  ].slice(0, 8);
  if (!locals.length && !remotes.length) {
    box.innerHTML = `<div class="rail-pl-empty">暂无歌单，点击右上角 <strong>+</strong> 新建或同步账号歌单。</div>`;
    return;
  }
  const items = [];
  locals.forEach((p) => {
    items.push(`<button class="rail-pl-item" type="button" data-rail-local="${esc(p.id)}"><span class="rail-pl-thumb">♪</span><span>${esc(p.name)}</span></button>`);
  });
  remotes.forEach((p) => {
    const bg = p.coverUrl ? `style="background-image:url('${esc(proxyCover(p.coverUrl, false))}')"` : '';
    items.push(`<button class="rail-pl-item" type="button" data-rail-remote="${esc(p.platform)}:${p.id}"><span class="rail-pl-thumb" ${bg}>${p.coverUrl ? '' : p.platform === 'QQ' ? 'Q' : '网'}</span><span>${esc(p.name)}</span></button>`);
  });
  box.innerHTML = items.join('');
  box.querySelectorAll('[data-rail-local]').forEach((b) => b.addEventListener('click', () => {
    const p = state.playlists.find((x) => x.id === b.dataset.railLocal);
    if (!p) return;
    currentView = 'library';
    libTab = 'playlists';
    activePlaylist = { kind: 'local', data: p };
    switchView('library');
  }));
  box.querySelectorAll('[data-rail-remote]').forEach((b) => b.addEventListener('click', () => {
    const [plat, id] = b.dataset.railRemote.split(':');
    const all = [...remotePlaylists.neteaseCreated, ...remotePlaylists.neteaseSubscribed, ...remotePlaylists.qqPlaylists];
    const p = all.find((x) => x.platform === plat && String(x.id) === id);
    if (p) openRemotePlaylist(p);
  }));
}

function buildTrackRowHtml(song, opts = {}) {
  const isCurrent = opts.libIdx !== undefined && opts.libIdx === state.current;
  const dur = song.durationMs ?? song.duration ?? 0;
  return `
    <div class="track-row${isCurrent ? ' is-current' : ''}" data-row-key="${esc(opts.key ?? '')}">
      ${coverHtml(song, false)}
      <div class="track-main">
        <strong>${esc(song.name || song.title)}</strong>
        <span>${esc(song.artist || '未知歌手')}</span>
      </div>
      <div class="track-album">${esc(song.album || '')}</div>
      <div class="track-badges">${originBadgesHtml(song)}</div>
      <div class="track-dur">${dur > 0 ? formatTime(dur) : '--:--'}</div>
      <div class="track-ops">
        <button class="icon-btn small pressable" type="button" data-act="like" title="喜欢">${song.liked ? '♥' : '♡'}</button>
        <button class="icon-btn small pressable" type="button" data-act="more" title="更多操作">⋯</button>
      </div>
    </div>
  `;
}

// ─── 首页 ───
function renderHome(root) {
  const deckIds = (state.deck?.length ? state.deck : [0, 1, 2, 3]).filter((i) => i >= 0 && i < state.songs.length);
  const deckCount = deckIds.length || 1;
  deckCursor = ((deckCursor % deckCount) + deckCount) % deckCount;

  const recentIds = Array.from(new Set([...(state.history || []), 0, 1, 2])).filter((i) => state.songs[i]).slice(0, 3);
  const secToday = Number(state.listeningSeconds?.[todayKey()] || 0);
  const weekBars = [];
  for (let i = 6; i >= 0; i--) {
    const d = new Date(); d.setDate(d.getDate() - i);
    const s = Number(state.listeningSeconds?.[todayKey(d)] || 0);
    const lv = s >= 3600 ? 'lv3' : s >= 900 ? 'lv2' : s >= 60 ? 'lv1' : '';
    weekBars.push(`<span class="${lv}" title="${todayKey(d)} · ${formatDurationHuman(s)}"></span>`);
  }

  const albumGroups = computeAlbums().slice(0, 2);
  const recentRows = Array.from(new Set([...(state.history || []), 0, 1, 2, 3])).filter((i) => state.songs[i]).slice(0, 8);

  root.innerHTML = `
    <section class="home-hero-grid">
      <div class="glass-panel deck-panel" id="deck-panel">
        <div class="deck-top-row">
          <div class="deck-badge">精选焦点卡组 · 滚轮或点击切换</div>
          <div class="deck-controls">
            <button class="icon-chip pressable" id="deck-prev" type="button" title="上一张">‹</button>
            <button class="icon-chip pressable" id="deck-next" type="button" title="下一张">›</button>
            <button class="ghost-btn small pressable" id="deck-manage" type="button">管理卡片</button>
          </div>
        </div>
        <div class="deck-stage" id="deck-stage">
          ${deckIds.map((songIdx, i) => {
            const s = state.songs[songIdx];
            const pal = COVER_PALETTES[paletteIndexForSong(s)];
            const slot = deckSlot(i, deckCursor, deckCount);
            return `
              <div class="deck-card" data-slot="${slot}" data-dpos="${i}" data-sidx="${songIdx}" style="--card-glow:${pal.glow}">
                ${coverHtml(s, true)}
                <div class="deck-card-scrim">
                  <span class="deck-card-tag">${s.origins & 1 ? '原声推荐' : '曲库焦点'}</span>
                  <div class="deck-card-meta">
                    <div>
                      <h3>${esc(s.name)}</h3>
                      <p>${esc(s.artist || 'Shangyin Studio')}</p>
                    </div>
                    <button class="deck-play-fab pressable" type="button" data-dplay="${songIdx}" title="立即播放">
                      <svg viewBox="0 0 24 24"><path d="M8.5 6.4 18.2 12l-9.7 5.6z" fill="currentColor" stroke="none"/></svg>
                    </button>
                  </div>
                </div>
              </div>
            `;
          }).join('')}
        </div>
        <div class="deck-dots">
          ${deckIds.map((_, i) => `<button class="deck-dot${i === deckCursor ? ' is-active' : ''}" type="button" data-ddot="${i}" aria-label="第 ${i + 1} 张"></button>`).join('')}
        </div>
      </div>

      <div class="home-side-col">
        <div class="glass-panel resume-panel">
          <div class="section-head">
            <h2>接着听</h2>
            <button class="sub-link pressable" type="button" data-jump="library">全部曲库 ›</button>
          </div>
          <div class="resume-list">
            ${recentIds.map((idx) => {
              const s = state.songs[idx];
              return `
                <button class="resume-card pressable" type="button" data-play-idx="${idx}">
                  ${coverHtml(s, false)}
                  <div class="resume-info">
                    <strong>${esc(s.name)}</strong>
                    <span>${esc(s.artist || '未知歌手')} · ${s.duration ? formatTime(s.duration) : '在线'}</span>
                  </div>
                  <svg class="resume-play-icon" viewBox="0 0 24 24"><path d="M8 6.5 18 12 8 17.5z" fill="currentColor" stroke="none"/></svg>
                </button>
              `;
            }).join('')}
          </div>
        </div>

        <button class="glass-panel mini-cal-panel pressable" type="button" data-jump="calendar">
          <div class="mini-cal-text">
            <small>今日真实收听 · 点击展开日历</small>
            <strong data-mini-today>${formatDurationHuman(secToday)}</strong>
          </div>
          <div class="mini-heat">${weekBars.join('')}</div>
        </button>
      </div>
    </section>

    <section class="home-bottom-grid">
      <div class="glass-panel" style="padding:18px 20px;">
        <div class="section-head">
          <h2>最近播放</h2>
          <button class="sub-link pressable" type="button" data-jump="search">发现双平台新歌</button>
        </div>
        <div class="track-list" id="home-recent-list">
          ${recentRows.map((idx) => buildTrackRowHtml(state.songs[idx], { key: idx, libIdx: idx })).join('')}
        </div>
      </div>

      <div class="glass-panel" style="padding:18px 20px;">
        <div class="section-head">
          <h2>我的唱片架</h2>
          <button class="sub-link pressable" type="button" data-jump="records">全部唱片 ›</button>
        </div>
        <div class="home-album-grid${albumGroups.length === 1 ? ' is-single' : ''}">
          ${albumGroups.map((a) => `
            <button class="quick-album-card pressable" type="button" data-open-album="${esc(a.key)}">
              ${coverHtml(a.sample, true)}
              <div style="min-width:0">
                <strong>${esc(a.album)}</strong>
                <span>${esc(a.artist)} · ${a.tracks.length} 首</span>
              </div>
            </button>
          `).join('')}
        </div>
      </div>
    </section>
  `;

  // 堆叠卡组交互（无限模运算齿轮切换）
  const stepDeck = (delta) => {
    deckCursor = (deckCursor + delta + deckCount) % deckCount;
    const cards = root.querySelectorAll('.deck-card');
    cards.forEach((c) => {
      const i = Number(c.dataset.dpos);
      c.setAttribute('data-slot', deckSlot(i, deckCursor, deckCount));
    });
    root.querySelectorAll('.deck-dot').forEach((d, i) => d.classList.toggle('is-active', i === deckCursor));
  };
  root.querySelector('#deck-prev')?.addEventListener('click', () => stepDeck(-1));
  root.querySelector('#deck-next')?.addEventListener('click', () => stepDeck(1));
  root.querySelector('#deck-manage')?.addEventListener('click', openDeckManager);
  root.querySelectorAll('[data-ddot]').forEach((b) => b.addEventListener('click', () => stepDeck(Number(b.dataset.ddot) - deckCursor)));

  const stage = root.querySelector('#deck-stage');
  let dragStartX = null;
  let wasDrag = false;
  let wheelLock = false;
  stage?.addEventListener('pointerdown', (e) => {
    wasDrag = false;
    if (e.target.closest('button')) return;
    dragStartX = e.clientX;
  });
  stage?.addEventListener('pointerup', (e) => {
    if (dragStartX === null) return;
    const dx = e.clientX - dragStartX;
    dragStartX = null;
    wasDrag = Math.abs(dx) > 8;
    if (Math.abs(dx) > 40) stepDeck(dx < 0 ? 1 : -1);
  });
  stage?.addEventListener('pointercancel', () => { dragStartX = null; });
  stage?.addEventListener('click', (e) => {
    if (wasDrag && e.detail) { e.stopPropagation(); wasDrag = false; }
  }, true);
  stage?.addEventListener('wheel', (e) => {
    if (Math.abs(e.deltaX) + Math.abs(e.deltaY) < 12 || wheelLock) return;
    e.preventDefault();
    wheelLock = true;
    stepDeck((e.deltaY + e.deltaX) > 0 ? 1 : -1);
    setTimeout(() => { wheelLock = false; }, 220);
  }, { passive: false });

  root.querySelectorAll('.deck-card').forEach((c) => {
    c.addEventListener('click', (e) => {
      if (e.target.closest('[data-dplay]')) {
        playSongIndex(Number(e.target.closest('[data-dplay]').dataset.dplay));
        return;
      }
      const slot = c.getAttribute('data-slot');
      if (slot === '0') playSongIndex(Number(c.dataset.sidx));
      else stepDeck(Number(c.dataset.dpos) - deckCursor);
    });
  });

  root.querySelectorAll('[data-play-idx]').forEach((b) => b.addEventListener('click', () => playSongIndex(Number(b.dataset.playIdx))));
  root.querySelectorAll('[data-jump]').forEach((b) => b.addEventListener('click', () => switchView(b.dataset.jump)));
  root.querySelectorAll('[data-open-album]').forEach((b) => b.addEventListener('click', () => {
    openAlbumKey = b.dataset.openAlbum;
    switchView('records');
  }));
  bindTrackRows(root.querySelector('#home-recent-list'), (k) => state.songs[Number(k)], (k) => playSongIndex(Number(k)));
}

function deckSlot(i, cursor, n) {
  if (n <= 1) return '0';
  const rel = (i - cursor + n) % n;
  if (rel === 0) return '0';
  if (rel === 1) return '1';
  if (rel === 2 && n > 3) return '2';
  if (rel === n - 1) return '-1';
  return 'hidden';
}

// ─── 搜索视图 ───
function renderSearch(root) {
  const localHits = searchState.q.trim()
    ? state.songs.map((s, idx) => ({ s, idx })).filter(({ s }) => {
      const kw = searchState.q.toLowerCase();
      return (s.name || '').toLowerCase().includes(kw) || (s.artist || '').toLowerCase().includes(kw) || (s.album || '').toLowerCase().includes(kw);
    })
    : [];

  let list = [];
  if (searchState.filter === 'local') {
    list = localHits.map(({ s, idx }) => ({ ...s, _localIdx: idx }));
  } else {
    list = (searchState.results || []).filter((t) => {
      if (searchState.filter === 'ne') return t.neteaseId > 0;
      if (searchState.filter === 'qq') return Boolean(t.qqMid);
      if (searchState.filter === 'dual') return t.neteaseId > 0 && Boolean(t.qqMid);
      return true;
    });
  }

  root.innerHTML = `
    <section class="glass-panel search-bar-panel">
      <form class="search-input-row" id="search-form">
        <input class="glass-input" id="search-input" type="search" placeholder="输入歌名、歌手或专辑，同时搜索网易云与 QQ 音乐…" value="${esc(searchState.q)}">
        <button class="primary-btn pressable" type="submit">${searchState.loading ? '检索中…' : '搜索'}</button>
      </form>
      <div class="filter-pills">
        ${[['all', '全部'], ['dual', '双源已匹配'], ['ne', '网易云'], ['qq', 'QQ 音乐'], ['local', '本地曲库']].map(([k, lb]) =>
          `<button class="pill-tab pressable${searchState.filter === k ? ' is-active' : ''}" type="button" data-sf="${k}">${lb}</button>`
        ).join('')}
        ${searchState.results.length ? `<span class="src-badge is-dual" style="margin-left:auto">网易 ${searchState.neCount} · QQ ${searchState.qqCount} · 已合并 ${searchState.mergedCount} 首同曲</span>` : ''}
      </div>
      <form class="link-import-row" id="link-import-form">
        <input class="glass-input small" id="link-import-input" type="text" placeholder="粘贴网易云或 QQ 音乐歌单链接 / ID，一键解析导入">
        <button class="ghost-btn small pressable" type="submit">解析歌单</button>
      </form>
    </section>

    <section class="glass-panel" style="padding:18px 20px;">
      <div class="section-head">
        <h2>${searchState.filter === 'local' ? `本地匹配 (${list.length})` : `搜索结果 (${list.length})`}</h2>
        ${searchState.error ? `<span style="font-size:12px;color:#fda4af">${esc(searchState.error)}</span>` : ''}
      </div>
      <div class="track-list" id="search-results">
        ${searchState.loading
          ? `<div class="empty-state"><strong>正在并发检索双平台…</strong>网易云与 QQ 音乐结果将自动合并去重。</div>`
          : list.length
            ? list.map((t, i) => buildTrackRowHtml({ ...t, name: t.title || t.name }, { key: i, libIdx: t._localIdx })).join('')
            : `<div class="empty-state"><strong>${searchState.q ? '未找到匹配曲目' : '输入关键词开始双平台检索'}</strong>支持歌名、歌手、专辑，或直接粘贴上方歌单链接导入。</div>`
        }
      </div>
    </section>
  `;

  root.querySelector('#search-form')?.addEventListener('submit', async (e) => {
    e.preventDefault();
    const q = root.querySelector('#search-input').value.trim();
    if (!q) return;
    searchState.q = q;
    if (searchState.filter === 'local') { renderSearch(root); return; }
    searchState.loading = true;
    searchState.error = '';
    renderSearch(root);
    try {
      const res = await api(`/api/search?q=${encodeURIComponent(q)}`);
      if (res.offline) {
        searchState.error = '当前为仅本地离线模式，可在设置中切换音源策略';
        searchState.results = [];
      } else {
        searchState.results = res.tracks || [];
        searchState.mergedCount = res.mergedCount || 0;
        searchState.neCount = res.neCount || 0;
        searchState.qqCount = res.qqCount || 0;
        if (!searchState.results.length && (res.neError || res.qqError)) {
          searchState.error = [res.neError, res.qqError].filter(Boolean).join('；');
        }
      }
    } catch (err) {
      searchState.error = err.message;
    } finally {
      searchState.loading = false;
      if (currentView === 'search') renderSearch(root);
    }
  });

  root.querySelectorAll('[data-sf]').forEach((b) => b.addEventListener('click', () => {
    searchState.filter = b.dataset.sf;
    renderSearch(root);
  }));

  root.querySelector('#link-import-form')?.addEventListener('submit', async (e) => {
    e.preventDefault();
    const link = root.querySelector('#link-import-input').value.trim();
    if (!link) return;
    try {
      toast('正在解析歌单链接…');
      const data = await api('/api/playlist/link', { method: 'POST', json: { link } });
      openImportedPlaylistModal(data);
    } catch (err) {
      toast(err.message, true);
    }
  });

  bindTrackRows(
    root.querySelector('#search-results'),
    (k) => list[Number(k)],
    (k) => {
      const t = list[Number(k)];
      if (!t) return;
      if (t._localIdx !== undefined) playSongIndex(t._localIdx);
      else handleOnlineTrackClick(t);
    },
  );
}

// ─── 资料库 & 三区歌单 ───
function renderLibrary(root) {
  if (activePlaylist) {
    renderPlaylistDetail(root, activePlaylist);
    return;
  }

  const tabs = [['all', '全部'], ['liked', '喜欢'], ['playlists', '歌单'], ['local', '本地'], ['cached', '离线缓存']];
  let bodyHtml = '';
  let listRef = [];

  if (libTab === 'playlists') {
    const locals = state.playlists || [];
    const neCreated = remotePlaylists.neteaseCreated || [];
    const neSub = remotePlaylists.neteaseSubscribed || [];
    const qqPls = remotePlaylists.qqPlaylists || [];
    function section(key, title, items, render, empty, extra = '') {
      const closed = folded.has(key);
      return `<section class="pl-group">
        <button class="pl-toggle" data-pl-fold="${key}" aria-expanded="${!closed}" type="button">
          <svg viewBox="0 0 24 24" width="16" height="16"><path d="M8 5l7 7-7 7"/></svg>
          ${title} <span>${items.length}</span>
        </button>
        ${closed ? '' : items.length || extra
          ? `<div class="pl-grid">${extra}${items.map(render).join('')}</div>`
          : `<p class="pl-empty">${esc(empty)}</p>`}
      </section>`;
    }
    const remote = (p) => `<button class="pl-card pressable" type="button" data-open-rem-pl="${esc(p.platform)}:${esc(p.id)}">
      ${coverHtml({ name: p.name, coverUrl: p.coverUrl, art: -1 }, false)}
      <strong>${esc(p.name)}</strong>
      <span>${p.trackCount > 0 ? esc(p.trackCount) + ' 首' : '曲数未知'}${p.subscribed && p.creator ? ' · ' + esc(p.creator) : ''}</span>
    </button>`;
    const local = (p) => `<button class="pl-card pressable" type="button" data-open-local-pl="${esc(p.id)}">
      ${coverHtml(state.songs[p.songIds?.[0]], false)}
      <strong>${esc(p.name)}</strong><span>${(p.songIds || []).length} 首 · 自建</span>
    </button>`;
    bodyHtml = `<div class="pl-platforms">
      ${Object.entries(playlistPlatforms).map(([key, label]) => `<button type="button" class="chip-btn${plPlatform === key ? ' is-active' : ''}" aria-pressed="${plPlatform === key}" data-pl-platform="${key}">${label}</button>`).join('')}
      <button class="ghost-btn small pressable" id="btn-sync-remote" type="button" ${remotePlaylists.loading ? 'disabled' : ''}>${remotePlaylists.loading ? '同步中…' : '刷新同步'}</button>
    </div>`;
    if (plPlatform === 'all' || plPlatform === 'local') {
      bodyHtml += section('local', '本机 · 自建', locals, local, '',
        '<button class="pl-card is-new pressable" id="btn-new-pl-card" type="button"><strong>＋ 新建歌单</strong></button>');
    }
    for (const [key, label, created, saved, bound] of [
      ['ne', '网易云', neCreated, neSub, auth.netease?.bound],
      ['qq', 'QQ 音乐', qqPls.filter((p) => !p.subscribed), qqPls.filter((p) => p.subscribed), auth.qq?.bound],
    ]) {
      if (plPlatform !== 'all' && plPlatform !== key) continue;
      const empty = !bound ? '在右上角绑定账号后同步歌单' : remotePlaylists.loading ? '正在同步…' : remotePlaylists.error || '平台暂未返回歌单';
      bodyHtml += section(key + '-own', label + ' · 我创建', created, remote, empty);
      if (bound || saved.length) bodyHtml += section(key + '-saved', label + ' · 我收藏', saved, remote, empty);
    }
  } else if (libTab === 'cached') {
    const items = offlineCache.items || [];
    bodyHtml = `
      <section class="glass-panel" style="padding:18px 20px;">
        <div class="section-head">
          <h2>离线音频缓存 (${items.length} 首 · ${formatBytes(offlineCache.totalBytes)})</h2>
          <span style="font-size:12px;color:var(--text-3)">即使开启离线模式仍可播放</span>
        </div>
        ${items.length
          ? `<div class="track-list">${items.map((it) => {
            const matchSong = state.songs.find((s) => cachedFileName(s) === it.name);
            return `
              <div class="dl-row">
                <div class="dl-row-top">
                  <strong>${esc(matchSong ? `${matchSong.name} — ${matchSong.artist}` : it.name)}</strong>
                  <div style="display:flex;align-items:center;gap:8px;">
                    <span class="src-badge is-cached">${formatBytes(it.size)}</span>
                    ${matchSong ? `<button class="ghost-btn small pressable" type="button" data-play-cached="${esc(matchSong.uid)}">播放</button>` : ''}
                    ${matchSong ? `<button class="ghost-btn small danger-btn pressable" type="button" data-del-cached="${esc(matchSong.uid)}">删除</button>` : ''}
                  </div>
                </div>
              </div>
            `;
          }).join('')}</div>`
          : `<div class="empty-state"><strong>暂无离线缓存音频</strong>在全屏播放页或歌曲菜单中点击「下载缓存」即可保存到本机。</div>`
        }
      </section>
    `;
  } else {
    listRef = state.songs.map((s, idx) => ({ s, idx })).filter(({ s }) => {
      if (libTab === 'liked') return Boolean(s.liked);
      if (libTab === 'local') return Boolean(s.origins & 2) || Boolean(s.origins & 1);
      return true;
    });
    bodyHtml = `
      <section class="glass-panel" style="padding:18px 20px;">
        <div class="section-head">
          <h2>${tabs.find((t) => t[0] === libTab)[1]}曲目 (${listRef.length})</h2>
          ${listRef.length ? `<button class="primary-btn small pressable" id="btn-play-filtered" type="button">播放全部</button>` : ''}
        </div>
        <div class="track-list" id="lib-track-list">
          ${listRef.length
            ? listRef.map(({ s, idx }) => buildTrackRowHtml(s, { key: idx, libIdx: idx })).join('')
            : `<div class="empty-state"><strong>这里还没有曲目</strong>点击右上角 <strong>+</strong> 导入本地音频或从搜索页添加。</div>`
          }
        </div>
      </section>
    `;
  }

  root.innerHTML = `
    <div class="lib-toolbar">
      <div class="segmented">
        ${tabs.map(([k, lb]) => `<button class="seg-btn${libTab === k ? ' is-active' : ''}" type="button" data-lt="${k}">${lb}</button>`).join('')}
      </div>
      <div style="display:flex;gap:8px;">
        <button class="ghost-btn small pressable" id="btn-lib-new-pl" type="button">+ 新建歌单</button>
        <button class="ghost-btn small pressable" id="btn-lib-import" type="button">导入音频</button>
      </div>
    </div>
    ${bodyHtml}
  `;

  root.querySelectorAll('[data-pl-platform]').forEach((b) => b.addEventListener('click', () => {
    plPlatform = b.dataset.plPlatform;
    localStorage.setItem('pl-platform', plPlatform);
    renderLibrary(root);
    $('main-stage').scrollTo({ top: 0, behavior: 'instant' });
    root.querySelector(`[data-pl-platform="${plPlatform}"]`)?.focus({ preventScroll: true });
  }));
  root.querySelectorAll('[data-pl-fold]').forEach((b) => b.addEventListener('click', () => {
    const key = b.dataset.plFold;
    if (folded.has(key)) folded.delete(key); else folded.add(key);
    localStorage.setItem('pl-folded', Array.from(folded).join(','));
    renderLibrary(root);
    root.querySelector(`[data-pl-fold="${key}"]`)?.focus({ preventScroll: true });
  }));
  root.querySelectorAll('[data-lt]').forEach((b) => b.addEventListener('click', () => {
    libTab = b.dataset.lt;
    if (libTab === 'playlists' && !remotePlaylists.loaded && (auth.netease?.bound || auth.qq?.bound)) syncRemotePlaylists();
    renderLibrary(root);
  }));
  root.querySelector('#btn-lib-new-pl')?.addEventListener('click', promptCreatePlaylist);
  root.querySelector('#btn-new-pl-card')?.addEventListener('click', promptCreatePlaylist);
  root.querySelector('#btn-lib-import')?.addEventListener('click', () => $('file-audio').click());
  root.querySelector('#btn-sync-remote')?.addEventListener('click', () => syncRemotePlaylists(true));
  root.querySelector('#btn-play-filtered')?.addEventListener('click', () => {
    state.queue = listRef.map((x) => x.idx);
    playSongIndex(listRef[0].idx);
  });
  root.querySelectorAll('[data-open-local-pl]').forEach((b) => b.addEventListener('click', () => {
    const p = state.playlists.find((x) => x.id === b.dataset.openLocalPl);
    if (p) { activePlaylist = { kind: 'local', data: p }; renderLibrary(root); }
  }));
  root.querySelectorAll('[data-open-rem-pl]').forEach((b) => b.addEventListener('click', () => {
    const [plat, id] = b.dataset.openRemPl.split(':');
    const all = [...remotePlaylists.neteaseCreated, ...remotePlaylists.neteaseSubscribed, ...remotePlaylists.qqPlaylists];
    const p = all.find((x) => x.platform === plat && String(x.id) === id);
    if (p) openRemotePlaylist(p);
  }));
  root.querySelectorAll('[data-play-cached]').forEach((b) => b.addEventListener('click', () => {
    const idx = state.songs.findIndex((s) => s.uid === b.dataset.playCached);
    if (idx >= 0) playSongIndex(idx);
  }));
  root.querySelectorAll('[data-del-cached]').forEach((b) => b.addEventListener('click', async () => {
    const s = state.songs.find((x) => x.uid === b.dataset.delCached);
    if (!s) return;
    await deleteCachedTrack(s);
    renderLibrary(root);
  }));
  bindTrackRows(root.querySelector('#lib-track-list'), (k) => state.songs[Number(k)], (k) => playSongIndex(Number(k)));
}

async function openRemotePlaylist(pl) {
  toast(`正在加载「${pl.name}」曲目…`);
  try {
    const data = await api(`/api/playlists/remote/tracks?platform=${encodeURIComponent(pl.platform)}&id=${pl.id}`);
    pl.coverUrl ||= data.coverUrl || data.tracks?.find((t) => t.coverUrl)?.coverUrl || '';
    activePlaylist = { kind: 'remote', data: { ...pl, coverUrl: pl.coverUrl, name: data.name || pl.name }, tracks: data.tracks || [] };
    currentView = 'library';
    libTab = 'playlists';
    switchView('library');
  } catch (err) {
    toast(err.message, true);
  }
}

function renderPlaylistDetail(root, ap) {
  const isLocal = ap.kind === 'local';
  const songs = isLocal
    ? (ap.data.songIds || []).map((i) => ({ s: state.songs[i], idx: i })).filter((x) => x.s)
    : (ap.tracks || []).map((t, i) => ({ s: { ...t, name: t.title || t.name }, idx: i, remote: t }));
  const firstCover = isLocal ? songs[0]?.s : { name: ap.data.name, coverUrl: ap.data.coverUrl, art: -1 };

  root.innerHTML = `
    <div style="margin-bottom:8px;">
      <button class="ghost-btn small pressable" id="btn-pl-back" type="button">‹ 返回歌单列表</button>
    </div>
    <section class="glass-panel pl-detail-hero">
      ${coverHtml(firstCover, true)}
      <div class="pl-detail-meta">
        <small>${isLocal ? '自建歌单' : ap.data.platform === 'QQ' ? 'QQ 音乐歌单' : '网易云歌单'}</small>
        <h2>${esc(ap.data.name)}</h2>
        <p>${songs.length} 首曲目${ap.data.creator ? ` · ${esc(ap.data.creator)}` : ''}</p>
        <div class="pl-detail-actions">
          ${songs.length ? `<button class="primary-btn small pressable" id="btn-pl-play-all" type="button">播放全部</button>` : ''}
          ${!isLocal && songs.length ? `<button class="ghost-btn small pressable" id="btn-pl-save-local" type="button">存入资料库</button>` : ''}
          ${!isLocal && songs.length ? `<button class="ghost-btn small pressable" id="btn-pl-cache-all" type="button">批量加入下载</button>` : ''}
          ${isLocal ? `<button class="ghost-btn small pressable" id="btn-pl-rename" type="button">重命名</button>` : ''}
          ${isLocal ? `<button class="ghost-btn small danger-btn pressable" id="btn-pl-delete" type="button">删除歌单</button>` : ''}
        </div>
      </div>
    </section>
    <section class="glass-panel" style="padding:18px 20px;">
      <div class="track-list" id="pl-detail-list">
        ${songs.length
          ? songs.map(({ s, idx }) => buildTrackRowHtml(s, { key: idx, libIdx: isLocal ? idx : undefined })).join('')
          : `<div class="empty-state"><strong>歌单为空</strong>可在曲目菜单中选择「加入歌单」添加。</div>`
        }
      </div>
    </section>
  `;

  root.querySelector('#btn-pl-back')?.addEventListener('click', () => { activePlaylist = null; renderLibrary(root); });
  root.querySelector('#btn-pl-play-all')?.addEventListener('click', () => {
    if (isLocal) {
      state.queue = songs.map((x) => x.idx);
      playSongIndex(songs[0].idx);
    } else {
      const idxs = songs.map((x) => addOrFindTrack(x.remote));
      state.queue = idxs;
      playSongIndex(idxs[0]);
    }
  });
  root.querySelector('#btn-pl-save-local')?.addEventListener('click', () => {
    const idxs = songs.map((x) => addOrFindTrack(x.remote));
    state.playlists.push({ id: `pl-${Date.now()}`, name: ap.data.name, createdAt: Date.now(), songIds: idxs });
    scheduleSave(true);
    renderRailPlaylists();
    toast(`已将「${ap.data.name}」存入自建歌单 (${idxs.length} 首)`);
  });
  root.querySelector('#btn-pl-cache-all')?.addEventListener('click', () => {
    enqueueDownloads(songs.map((x) => x.remote));
    openDrawer('downloads');
  });
  root.querySelector('#btn-pl-rename')?.addEventListener('click', () => {
    openInputModal('重命名歌单', ap.data.name, (val) => {
      ap.data.name = val;
      scheduleSave(true);
      renderRailPlaylists();
      renderPlaylistDetail(root, ap);
    });
  });
  root.querySelector('#btn-pl-delete')?.addEventListener('click', () => {
    openModal('删除歌单', `<p>确定删除「${esc(ap.data.name)}」？不会删除曲库里的歌曲文件。</p>`, [
      { label: '取消' },
      { label: '删除', danger: true, onClick: () => {
        state.playlists = state.playlists.filter((x) => x.id !== ap.data.id);
        activePlaylist = null;
        scheduleSave(true);
        renderRailPlaylists();
        renderLibrary(root);
      } },
    ]);
  });

  bindTrackRows(
    root.querySelector('#pl-detail-list'),
    (k) => (isLocal ? state.songs[Number(k)] : songs[Number(k)]?.remote),
    (k) => {
      if (isLocal) playSongIndex(Number(k));
      else handleOnlineTrackClick(songs[Number(k)].remote);
    },
  );
}

// ─── 唱片架（点击抽碟动效） ───
function albumKeyOf(song) {
  return `${song?.artist || '未知歌手'}::${song?.album || '未分类专辑'}`;
}
function computeAlbums() {
  const map = new Map();
  state.songs.forEach((s, idx) => {
    const key = albumKeyOf(s);
    if (!map.has(key)) map.set(key, { key, artist: s.artist || '未知歌手', album: s.album || '未分类专辑', sample: s, tracks: [] });
    map.get(key).tracks.push({ s, idx });
  });
  return Array.from(map.values());
}

function renderRecords(root) {
  const albums = computeAlbums();
  const favSet = new Set(state.favoriteAlbums || []);
  root.innerHTML = `
    <div class="records-grid">
      ${albums.map((a) => {
        const isOpen = openAlbumKey === a.key;
        const isFav = favSet.has(a.key);
        return `
          <article class="glass-panel record-slot${isOpen ? ' is-open' : ''}" data-alb="${esc(a.key)}">
            <div class="sleeve-stage" data-toggle-alb="${esc(a.key)}" title="点击抽出 / 收回黑胶唱片">
              <div class="vinyl-disc">
                <div class="vinyl-label">${coverHtml(a.sample, false)}</div>
              </div>
              <div class="sleeve-jacket">${coverHtml(a.sample, true)}</div>
            </div>
            <div class="record-meta">
              <div style="min-width:0">
                <h3>${esc(a.album)}</h3>
                <p>${esc(a.artist)} · ${a.tracks.length} 首</p>
              </div>
              <div style="display:flex;gap:6px;">
                <button class="icon-chip pressable" type="button" data-fav-alb="${esc(a.key)}" title="${isFav ? '取消收藏专辑' : '收藏专辑'}" style="color:${isFav ? '#fa2d48' : ''}">${isFav ? '♥' : '♡'}</button>
                <button class="primary-btn small pressable" type="button" data-play-alb="${esc(a.key)}">播放</button>
              </div>
            </div>
            ${isOpen ? `
              <div class="record-tracks">
                ${a.tracks.map(({ s, idx }, n) => `
                  <button class="record-track-btn pressable" type="button" data-play-rec="${idx}">
                    <em>${String(n + 1).padStart(2, '0')}</em>
                    <span>${esc(s.name)}</span>
                    <em>${s.duration ? formatTime(s.duration) : ''}</em>
                  </button>
                `).join('')}
              </div>
            ` : ''}
          </article>
        `;
      }).join('')}
    </div>
  `;

  root.querySelectorAll('[data-toggle-alb]').forEach((elNode) => elNode.addEventListener('click', () => {
    const k = elNode.dataset.toggleAlb;
    openAlbumKey = openAlbumKey === k ? null : k;
    renderRecords(root);
  }));
  root.querySelectorAll('[data-play-alb]').forEach((b) => b.addEventListener('click', () => {
    const alb = albums.find((x) => x.key === b.dataset.playAlb);
    if (!alb?.tracks.length) return;
    state.queue = alb.tracks.map((t) => t.idx);
    playSongIndex(alb.tracks[0].idx);
  }));
  root.querySelectorAll('[data-fav-alb]').forEach((b) => b.addEventListener('click', () => {
    const k = b.dataset.favAlb;
    state.favoriteAlbums = state.favoriteAlbums || [];
    const i = state.favoriteAlbums.indexOf(k);
    if (i >= 0) state.favoriteAlbums.splice(i, 1);
    else state.favoriteAlbums.push(k);
    scheduleSave(true);
    renderRecords(root);
  }));
  root.querySelectorAll('[data-play-rec]').forEach((b) => b.addEventListener('click', () => playSongIndex(Number(b.dataset.playRec))));
}

// ─── 听歌日历 ───
function renderCalendar(root) {
  const map = state.listeningSeconds || {};
  const tKey = todayKey();
  const todaySec = Number(map[tKey] || 0);
  let weekSec = 0;
  for (let i = 0; i < 7; i++) {
    const d = new Date(); d.setDate(d.getDate() - i);
    weekSec += Number(map[todayKey(d)] || 0);
  }
  const y = calMonth.getFullYear();
  const m = calMonth.getMonth();
  const prefix = `${y}-${String(m + 1).padStart(2, '0')}-`;
  let monthSec = 0;
  Object.entries(map).forEach(([k, v]) => { if (k.startsWith(prefix)) monthSec += Number(v || 0); });

  const firstDay = new Date(y, m, 1).getDay(); // 0=周日
  const offset = (firstDay + 6) % 7; // 周一起算
  const daysInMonth = new Date(y, m + 1, 0).getDate();
  const cells = [];
  for (let i = 0; i < offset; i++) cells.push('<div class="cal-cell is-empty"></div>');
  for (let d = 1; d <= daysInMonth; d++) {
    const key = `${y}-${String(m + 1).padStart(2, '0')}-${String(d).padStart(2, '0')}`;
    const sec = Number(map[key] || 0);
    const lv = sec >= 3600 ? 'lv3' : sec >= 900 ? 'lv2' : sec >= 60 ? 'lv1' : '';
    const cls = ['cal-cell', lv, key === tKey ? 'is-today' : '', key === calSelectedDay ? 'is-selected' : ''].filter(Boolean).join(' ');
    cells.push(`<button class="${cls}" type="button" data-cal-day="${key}"><strong>${d}</strong><small>${sec > 0 ? formatDurationHuman(sec) : ''}</small></button>`);
  }

  root.innerHTML = `
    <section class="cal-stats-row">
      <div class="glass-panel stat-card"><small>今日收听</small><strong>${formatDurationHuman(todaySec)}</strong><span>${tKey}</span></div>
      <div class="glass-panel stat-card"><small>近 7 天累计</small><strong>${formatDurationHuman(weekSec)}</strong><span>真实播放秒数统计</span></div>
      <div class="glass-panel stat-card"><small>${m + 1} 月累计</small><strong>${formatDurationHuman(monthSec)}</strong><span>零伪造历史数据</span></div>
    </section>

    <section class="glass-panel calendar-panel">
      <div class="cal-head">
        <h2>${y} 年 ${m + 1} 月</h2>
        <div style="display:flex;gap:8px;">
          <button class="ghost-btn small pressable" id="cal-prev" type="button">‹ 上月</button>
          <button class="ghost-btn small pressable" id="cal-today" type="button">回到今天</button>
          <button class="ghost-btn small pressable" id="cal-next" type="button">下月 ›</button>
        </div>
      </div>
      <div class="cal-weekdays"><span>一</span><span>二</span><span>三</span><span>四</span><span>五</span><span>六</span><span>日</span></div>
      <div class="cal-grid">${cells.join('')}</div>
      <div class="cal-detail">选中日期 <strong>${esc(calSelectedDay)}</strong>：累计收听 <strong>${formatDurationHuman(Number(map[calSelectedDay] || 0))}</strong></div>
    </section>
  `;

  root.querySelector('#cal-prev')?.addEventListener('click', () => { calMonth = new Date(y, m - 1, 1); renderCalendar(root); });
  root.querySelector('#cal-next')?.addEventListener('click', () => { calMonth = new Date(y, m + 1, 1); renderCalendar(root); });
  root.querySelector('#cal-today')?.addEventListener('click', () => { calMonth = new Date(); calSelectedDay = todayKey(); renderCalendar(root); });
  root.querySelectorAll('[data-cal-day]').forEach((b) => b.addEventListener('click', () => { calSelectedDay = b.dataset.calDay; renderCalendar(root); }));
}

// ─── 设备传输 ───
function renderDevice(root) {
  const mp3s = state.songs.filter((s) => (s.files || [])[0]?.uri?.startsWith('/local/') && s.files[0].uri.toLowerCase().endsWith('.mp3'));
  root.innerHTML = `
    <div class="device-grid">
      <section class="glass-panel device-card">
        <div class="section-head">
          <h2>可传输的本地 MP3 (${mp3s.length})</h2>
          <div style="display:flex;gap:6px;">
            <button class="ghost-btn small pressable" id="dev-all" type="button">全选</button>
            <button class="ghost-btn small pressable" id="dev-none" type="button">清空</button>
          </div>
        </div>
        ${mp3s.length
          ? mp3s.map((s) => `
            <label class="check-row">
              <input type="checkbox" data-dev-uid="${esc(s.uid)}"${deviceSelected.has(s.uid) ? ' checked' : ''}>
              <div style="min-width:0;flex:1;">
                <strong style="display:block;font-size:13px;">${esc(s.name)}</strong>
                <span style="font-size:11.5px;color:var(--text-3);">${esc(s.artist || '未知歌手')}</span>
              </div>
              <span class="src-badge">MP3</span>
            </label>
          `).join('')
          : `<div class="empty-state"><strong>暂无可复制的本地 MP3</strong>先通过右上角 <strong>+</strong> 导入本地 MP3 音频文件，再批量传输至外接设备。</div>`
        }
      </section>

      <section class="glass-panel device-card" style="display:flex;flex-direction:column;gap:14px;">
        <h2 style="margin:0;font-size:17px;">目标文件夹 / U 盘路径</h2>
        <input class="glass-input" id="dev-dir-input" type="text" placeholder="例如：E:\\Music 或 D:\\MP3Export" value="${esc(deviceDir)}">
        <button class="primary-btn pressable" id="dev-copy-btn" type="button">复制所选 MP3 (${deviceSelected.size})</button>
        ${activeDeviceResult ? `<div class="note-box">${esc(activeDeviceResult)}</div>` : ''}
        <div class="note-box">
          说明：与 Android <code>0.9.0</code> 一致，仅复制你已导入的本地 MP3 文件，已存在的同名文件会自动跳过；不包含加密专有格式解密（<code>Ncm.java</code> 已排除）。
        </div>
      </section>
    </div>
  `;

  root.querySelector('#dev-all')?.addEventListener('click', () => { mp3s.forEach((s) => deviceSelected.add(s.uid)); renderDevice(root); });
  root.querySelector('#dev-none')?.addEventListener('click', () => { deviceSelected.clear(); renderDevice(root); });
  root.querySelectorAll('[data-dev-uid]').forEach((cb) => cb.addEventListener('change', () => {
    if (cb.checked) deviceSelected.add(cb.dataset.devUid);
    else deviceSelected.delete(cb.dataset.devUid);
    root.querySelector('#dev-copy-btn').textContent = `复制所选 MP3 (${deviceSelected.size})`;
  }));
  root.querySelector('#dev-copy-btn')?.addEventListener('click', async () => {
    deviceDir = root.querySelector('#dev-dir-input').value.trim();
    const files = mp3s.filter((s) => deviceSelected.has(s.uid)).map((s) => ({ uri: s.files[0].uri, name: s.name, artist: s.artist }));
    if (!files.length) { toast('请先勾选至少一首 MP3', true); return; }
    try {
      const res = await api('/api/export/device', { method: 'POST', json: { targetDir: deviceDir, files } });
      activeDeviceResult = `完成：成功复制 ${res.copied} 首，跳过 ${res.skipped} 首${res.failed?.length ? `，失败 ${res.failed.length} 首` : ''}`;
      toast(activeDeviceResult);
      renderDevice(root);
    } catch (err) {
      toast(err.message, true);
    }
  });
}

function bindTrackRows(container, getItem, onPlay) {
  if (!container) return;
  container.querySelectorAll('.track-row').forEach((row) => {
    const key = row.dataset.rowKey;
    row.addEventListener('click', (e) => {
      const btn = e.target.closest('[data-act]');
      const item = getItem(key);
      if (!item) return;
      if (btn) {
        e.stopPropagation();
        if (btn.dataset.act === 'like') {
          if (item.uid) {
            item.liked = !item.liked;
            scheduleSave(true);
            updatePlayerChrome();
            btn.textContent = item.liked ? '♥' : '♡';
          } else {
            const idx = addOrFindTrack(item);
            state.songs[idx].liked = true;
            scheduleSave(true);
            btn.textContent = '♥';
            toast('已加入喜欢');
          }
        } else if (btn.dataset.act === 'more') {
          openTrackActions(item);
        }
        return;
      }
      onPlay(key);
    });
  });
}

// ═══════════ 抽屉系统（统一 + / 音效 EQ / 设置 / 队列 / 下载 / 卡片管理） ═══════════
function openDrawer(kind, payload = null) {
  currentDrawer = kind;
  $('drawer-backdrop').hidden = false;
  $('drawer').hidden = false;
  const title = $('drawer-title');
  const sub = $('drawer-sub');
  const body = $('drawer-body');
  drawerCloseFn = null;

  if (kind === 'plus') {
    title.textContent = '快捷添加';
    sub.textContent = '导入音频、歌词、链接或管理账号与备份';
    body.innerHTML = `
      <div class="bento-grid">
        <button class="bento-tile pressable" data-plus="audio" type="button">
          <svg viewBox="0 0 24 24"><path d="M9 17.5a2.5 2.5 0 1 1-5 0 2.5 2.5 0 0 1 5 0Zm11-2a2.5 2.5 0 1 1-5 0 2.5 2.5 0 0 1 5 0ZM9 17.5V6l11-2v11.5"/></svg>
          <strong>导入本地音频</strong><span>支持 MP3 / FLAC / M4A / WAV / OGG 多选或拖拽</span>
        </button>
        <button class="bento-tile pressable" data-plus="lrc" type="button">
          <svg viewBox="0 0 24 24"><path d="M5 6h14M5 11h10M5 16h12"/></svg>
          <strong>导入 LRC 歌词</strong><span>绑定给当前播放歌曲，支持双语与逐字时间轴</span>
        </button>
        <button class="bento-tile pressable" data-plus="link" type="button">
          <svg viewBox="0 0 24 24"><path d="M10 14a4 4 0 0 0 5.7 0l2.8-2.8a4 4 0 0 0-5.7-5.7L11 7.3M14 10a4 4 0 0 0-5.7 0l-2.8 2.8a4 4 0 1 0 5.7 5.7L13 16.7"/></svg>
          <strong>粘贴歌单链接</strong><span>解析网易云 / QQ 音乐公开或已授权歌单</span>
        </button>
        <button class="bento-tile pressable" data-plus="newpl" type="button">
          <svg viewBox="0 0 24 24"><path d="M4 7h10M4 12h10M4 17h6M17 11v8M13 15h8"/></svg>
          <strong>新建自建歌单</strong><span>自由整理本地、网易云与 QQ 歌曲</span>
        </button>
        <button class="bento-tile pressable" data-plus="csv" type="button">
          <svg viewBox="0 0 24 24"><rect x="4" y="4" width="16" height="16" rx="3"/><path d="M4 10h16M10 4v16"/></svg>
          <strong>导入歌单 CSV</strong><span>导入外部导出的歌名/歌手/专辑清单</span>
        </button>
        <button class="bento-tile pressable" data-plus="settings" type="button">
          <svg viewBox="0 0 24 24"><circle cx="12" cy="8" r="3.6"/><path d="M5 19.5a7 7 0 0 1 14 0"/></svg>
          <strong>账号与设置</strong><span>绑定 Cookie、主题色、离线模式与备份</span>
        </button>
      </div>
      <div class="sheet-group">
        <h4>快捷工具</h4>
        <div style="display:flex;gap:8px;flex-wrap:wrap;">
          <button class="ghost-btn small pressable" data-plus="downloads" type="button">下载队列</button>
          <button class="ghost-btn small pressable" data-plus="export" type="button">导出 JSON 备份</button>
          <button class="ghost-btn small pressable" data-plus="import" type="button">导入 JSON 备份</button>
        </div>
      </div>
    `;
    body.querySelectorAll('[data-plus]').forEach((b) => b.addEventListener('click', () => {
      const act = b.dataset.plus;
      if (act === 'audio') { closeDrawer(); $('file-audio').click(); }
      else if (act === 'lrc') { pendingLrcTargetIdx = state.current; closeDrawer(); $('file-lrc').click(); }
      else if (act === 'link') { closeDrawer(); switchView('search'); setTimeout(() => document.querySelector('#link-import-input')?.focus(), 80); }
      else if (act === 'newpl') { closeDrawer(); promptCreatePlaylist(); }
      else if (act === 'csv') { closeDrawer(); $('file-csv').click(); }
      else if (act === 'settings') openDrawer('settings');
      else if (act === 'downloads') openDrawer('downloads');
      else if (act === 'export') exportBackup();
      else if (act === 'import') { closeDrawer(); $('file-backup').click(); }
    }));
  } else if (kind === 'eq') {
    title.textContent = '音效与均衡器';
    sub.textContent = 'Web Audio 实时 10 段均衡 + 单峰参数 EQ';
    renderEqDrawer(body);
  } else if (kind === 'settings') {
    title.textContent = '设置与账号';
    sub.textContent = '外观主题、双平台 Cookie、缓存与互通备份';
    renderSettingsDrawer(body);
  } else if (kind === 'queue') {
    title.textContent = '播放队列';
    sub.textContent = '拖拽可调整顺序，点击立即切歌';
    renderQueueDrawer(body);
  } else if (kind === 'downloads') {
    title.textContent = '下载与缓存队列';
    sub.textContent = '支持暂停、继续、失败重试与进度追踪';
    renderDownloadsDrawer(body);
  } else if (kind === 'track' && payload) {
    title.textContent = payload.name || payload.title || '歌曲操作';
    sub.textContent = [payload.artist, payload.album].filter(Boolean).join(' · ');
    renderTrackActionDrawer(body, payload);
  }
}

function closeDrawer() {
  currentDrawer = null;
  $('drawer-backdrop').hidden = true;
  $('drawer').hidden = true;
  drawerCloseFn?.();
  drawerCloseFn = null;
}

function buildEqSvg(sound) {
  const w = 380; const h = 92;
  const pts = [];
  for (let i = 0; i <= 60; i++) {
    const hz = 24 * Math.pow(20000 / 24, i / 60);
    const db = sampleResponseDb(sound, hz);
    const x = (i / 60) * w;
    const y = h / 2 - (db / 12) * (h / 2 - 10);
    pts.push(`${i === 0 ? 'M' : 'L'}${x.toFixed(1)},${y.toFixed(1)}`);
  }
  const d = pts.join(' ');
  const fill = `${d} L${w},${h} L0,${h} Z`;
  return `
    <svg viewBox="0 0 ${w} ${h}" style="width:100%;height:96px;display:block;">
      <line x1="0" y1="${h / 2}" x2="${w}" y2="${h / 2}" stroke="rgba(255,255,255,0.14)" stroke-dasharray="4 4"/>
      <path d="${fill}" fill="rgba(var(--accent-rgb), 0.14)" stroke="none"/>
      <path d="${d}" fill="none" stroke="var(--accent)" stroke-width="2.2"/>
    </svg>
  `;
}

function renderEqDrawer(body) {
  const s = state.sound;
  body.innerHTML = `
    <div class="sheet-group">
      <div class="setting-row">
        <div class="label"><strong>启用均衡器</strong><span>实时调节频响，平滑无爆音</span></div>
        <button class="toggle-switch${s.eq ? ' is-on' : ''}" id="eq-enable" type="button" aria-label="启用均衡器"></button>
      </div>
      <div class="eq-curve-box" id="eq-curve-box">${buildEqSvg(s)}</div>
      <div class="filter-pills">
        ${EQ_NAMES.map((nm, i) => `<button class="pill-tab pressable${Number(s.preset) === i ? ' is-active' : ''}" type="button" data-eqp="${i}">${nm}</button>`).join('')}
      </div>
      <div class="eq-sliders">
        ${EQ_LABELS.map((lb, i) => `
          <div class="eq-band">
            <em id="eq-v-${i}">${s.gains[i] > 0 ? '+' : ''}${s.gains[i]}</em>
            <input type="range" min="-12" max="12" step="1" value="${s.gains[i]}" data-eqb="${i}" aria-label="${lb}Hz">
            <span>${lb}</span>
          </div>
        `).join('')}
      </div>
    </div>

    <div class="sheet-group">
      <h4>单峰参数 EQ（PEQ）</h4>
      <div class="setting-row"><div class="label"><strong>中心频点</strong><span id="peq-hz-v" class="tabular">${s.peakHz} Hz</span></div>
        <input class="glass-slider" id="peq-hz" type="range" min="60" max="12000" step="20" value="${s.peakHz}" style="width:170px;"></div>
      <div class="setting-row"><div class="label"><strong>增益</strong><span id="peq-db-v" class="tabular">${s.peakDb > 0 ? '+' : ''}${s.peakDb} dB</span></div>
        <input class="glass-slider" id="peq-db" type="range" min="-10" max="10" step="1" value="${s.peakDb}" style="width:170px;"></div>
      <div class="setting-row"><div class="label"><strong>带宽 Q 值</strong><span id="peq-q-v" class="tabular">${(s.q10 / 10).toFixed(1)}</span></div>
        <input class="glass-slider" id="peq-q" type="range" min="2" max="60" step="1" value="${s.q10}" style="width:170px;"></div>
    </div>

    <div class="sheet-group">
      <h4>播放质感与辅助</h4>
      <div class="setting-row"><div class="label"><strong>左右声道平衡</strong><span id="bal-v" class="tabular">${s.balance === 0 ? '居中' : s.balance < 0 ? `偏左 ${-s.balance}%` : `偏右 ${s.balance}%`}</span></div>
        <input class="glass-slider" id="bal-slider" type="range" min="-100" max="100" step="2" value="${s.balance}" style="width:160px;"></div>
      ${[
        ['vinyl', '黑胶暖声模式', '柔化极高频并旋转黑胶唱片（无人工底噪）'],
        ['autoLevel', '自动响度均衡', '使用柔和压缩器平滑不同歌曲响度差'],
        ['fade', '淡入淡出', '切歌与暂停时平滑过渡音量'],
        ['reduceMotion', '减少动态效果', '降低弹跳与位移，响应系统无障碍偏好'],
      ].map(([k, t, d]) => `
        <div class="setting-row">
          <div class="label"><strong>${t}</strong><span>${d}</span></div>
          <button class="toggle-switch${s[k] ? ' is-on' : ''}" type="button" data-st="${k}" aria-label="${t}"></button>
        </div>
      `).join('')}
    </div>
  `;

  const sync = () => {
    engine.applySound(s);
    body.querySelector('#eq-curve-box').innerHTML = buildEqSvg(s);
    applyAccent();
    updatePlayerChrome();
    scheduleSave();
  };
  body.querySelector('#eq-enable').addEventListener('click', (e) => { s.eq = !s.eq; e.currentTarget.classList.toggle('is-on', s.eq); sync(); });
  body.querySelectorAll('[data-eqp]').forEach((b) => b.addEventListener('click', () => {
    const p = Number(b.dataset.eqp);
    s.preset = p; s.eq = p !== 0; s.gains = [...EQ_CURVES[p]]; s.peakDb = 0;
    engine.applySound(s); scheduleSave(); renderEqDrawer(body);
  }));
  body.querySelectorAll('[data-eqb]').forEach((r) => r.addEventListener('input', () => {
    const i = Number(r.dataset.eqb);
    s.gains[i] = Number(r.value);
    s.eq = true;
    body.querySelector(`#eq-v-${i}`).textContent = `${s.gains[i] > 0 ? '+' : ''}${s.gains[i]}`;
    body.querySelector('#eq-enable').classList.add('is-on');
    sync();
  }));
  body.querySelector('#peq-hz').addEventListener('input', (e) => { s.peakHz = Number(e.target.value); body.querySelector('#peq-hz-v').textContent = `${s.peakHz} Hz`; sync(); });
  body.querySelector('#peq-db').addEventListener('input', (e) => { s.peakDb = Number(e.target.value); s.eq = true; body.querySelector('#peq-db-v').textContent = `${s.peakDb > 0 ? '+' : ''}${s.peakDb} dB`; sync(); });
  body.querySelector('#peq-q').addEventListener('input', (e) => { s.q10 = Number(e.target.value); body.querySelector('#peq-q-v').textContent = (s.q10 / 10).toFixed(1); sync(); });
  body.querySelector('#bal-slider').addEventListener('input', (e) => {
    s.balance = Number(e.target.value);
    body.querySelector('#bal-v').textContent = s.balance === 0 ? '居中' : s.balance < 0 ? `偏左 ${-s.balance}%` : `偏右 ${s.balance}%`;
    sync();
  });
  body.querySelectorAll('[data-st]').forEach((b) => b.addEventListener('click', () => {
    const k = b.dataset.st;
    s[k] = !s[k];
    b.classList.toggle('is-on', s[k]);
    sync();
  }));
}

function renderSettingsDrawer(body) {
  const p = state.prefs;
  body.innerHTML = `
    <div class="sheet-group">
      <h4>强调色主题</h4>
      <div class="filter-pills">
        ${['跟随封面', '珊瑚红', '极简银白'].map((nm, i) => `<button class="pill-tab pressable${Number(p.accentMode) === i ? ' is-active' : ''}" type="button" data-acc="${i}">${nm}</button>`).join('')}
      </div>
    </div>

    <div class="sheet-group">
      <h4>网易云音乐账号（仅存本机）</h4>
      <div style="font-size:12px;color:var(--text-2);">${esc(auth.netease?.badge || '未绑定')}</div>
      <div style="display:flex;gap:8px;flex-wrap:wrap;">
        <button class="primary-btn small pressable" id="btn-qr-ne" type="button">扫码登录</button>
        ${auth.netease?.bound ? `<button class="ghost-btn small danger-btn pressable" id="btn-clear-ne" type="button">解绑</button>` : ''}
      </div>
      <details class="cookie-fold">
        <summary>手动粘贴 Cookie（备用）</summary>
        <textarea class="glass-input" id="ne-cookie" rows="2" style="padding:10px 12px;height:auto;resize:vertical;width:100%;" placeholder="粘贴完整 Cookie 或 MUSIC_U 值…"></textarea>
        <div style="display:flex;gap:8px;margin-top:8px;">
          <button class="ghost-btn small pressable" id="btn-save-ne" type="button">保存并校验</button>
        </div>
      </details>
    </div>

    <div class="sheet-group">
      <h4>QQ 音乐账号（仅存本机）</h4>
      <div style="font-size:12px;color:var(--text-2);">${esc(auth.qq?.badge || '未绑定')}</div>
      <div style="display:flex;gap:8px;flex-wrap:wrap;">
        <button class="primary-btn small pressable" id="btn-qr-qq" type="button">QQ 扫码登录</button>
        <button class="ghost-btn small pressable" id="btn-qr-wx" type="button">微信扫码登录</button>
        ${auth.qq?.bound ? `<button class="ghost-btn small danger-btn pressable" id="btn-clear-qq" type="button">解绑</button>` : ''}
      </div>
      <details class="cookie-fold">
        <summary>手动粘贴 Cookie（备用）</summary>
        <textarea class="glass-input" id="qq-cookie" rows="2" style="padding:10px 12px;height:auto;resize:vertical;width:100%;" placeholder="粘贴含 uin / p_uin 的 QQ 音乐 Cookie…"></textarea>
        <div style="display:flex;gap:8px;margin-top:8px;">
          <button class="ghost-btn small pressable" id="btn-save-qq" type="button">保存</button>
        </div>
      </details>
    </div>

    <div class="sheet-group">
      <h4>音源与播放行为</h4>
      <div class="setting-row">
        <div class="label"><strong>全局音源顺序</strong><span>切换至仅本地离线后停止所有外网请求</span></div>
      </div>
      <div class="filter-pills">
        ${SOURCE_ORDER_LABELS.map((lb, i) => `<button class="pill-tab pressable${Number(p.globalSourceOrder) === i ? ' is-active' : ''}" type="button" data-ord="${i}">${lb}</button>`).join('')}
      </div>
      <div class="setting-row">
        <div class="label"><strong>自动同步外部歌单</strong><span>启动时拉取已绑定账号歌单列表</span></div>
        <button class="toggle-switch${p.autoSyncPlaylists ? ' is-on' : ''}" id="sw-autosync" type="button"></button>
      </div>
      <div class="setting-row">
        <div class="label"><strong>双源曲目点击时询问</strong><span>关闭则按全局优先级直接播放</span></div>
        <button class="toggle-switch${p.askSourceOnClick ? ' is-on' : ''}" id="sw-asksrc" type="button"></button>
      </div>
    </div>

    <div class="sheet-group">
      <h4>歌词与沉浸体验</h4>
      <div class="setting-row"><div class="label"><strong>沉浸歌词等待时长</strong><span>播放页无操作后自动进入全屏歌词</span></div></div>
      <div class="filter-pills">
        ${[[0, '关闭'], [2.2, '2.2 秒'], [4.2, '4.2 秒']].map(([v, lb]) => `<button class="pill-tab pressable${Number(p.zenIdleSeconds) === v ? ' is-active' : ''}" type="button" data-zen="${v}">${lb}</button>`).join('')}
      </div>
      <div class="setting-row">
        <div class="label"><strong>显示双语译文</strong><span>歌词支持同时间戳与独立翻译轨</span></div>
        <button class="toggle-switch${p.showTranslation ? ' is-on' : ''}" id="sw-trans" type="button"></button>
      </div>
    </div>

    <div class="sheet-group">
      <h4>存储与互通备份（兼容 Android schema: 1）</h4>
      <div style="font-size:12px;color:var(--text-3);word-break:break-all;">数据目录：${esc(dataDir)}</div>
      <div style="display:flex;flex-wrap:wrap;gap:8px;">
        <button class="ghost-btn small pressable" id="btn-clear-covers" type="button">清理封面缓存 (${formatBytes(cacheBytes)})</button>
        <button class="ghost-btn small pressable" id="btn-exp-bk" type="button">导出 JSON 备份</button>
        <button class="ghost-btn small pressable" id="btn-imp-bk" type="button">导入 JSON 备份</button>
      </div>
    </div>

    <div class="note-box">
      <strong>快捷键：</strong><code>Space</code> 播放/暂停 · <code>←/→</code> 快退快进 5s · <code>Ctrl+←/→</code> 切歌 · <code>Ctrl+K</code> 搜索 · <code>L</code> 播放/歌词 · <code>E</code> 音效 · <code>Q</code> 队列 · <code>Esc</code> 收起。
    </div>
  `;

  body.querySelectorAll('[data-acc]').forEach((b) => b.addEventListener('click', () => {
    p.accentMode = Number(b.dataset.acc); applyAccent(); scheduleSave(); renderSettingsDrawer(body);
  }));
  body.querySelectorAll('[data-ord]').forEach((b) => b.addEventListener('click', () => {
    p.globalSourceOrder = Number(b.dataset.ord); updateNetworkStatus(); scheduleSave(true); renderSettingsDrawer(body);
  }));
  body.querySelectorAll('[data-zen]').forEach((b) => b.addEventListener('click', () => {
    p.zenIdleSeconds = Number(b.dataset.zen); resetZenTimer(); scheduleSave(); renderSettingsDrawer(body);
  }));
  body.querySelector('#sw-autosync').addEventListener('click', (e) => { p.autoSyncPlaylists = !p.autoSyncPlaylists; e.currentTarget.classList.toggle('is-on', p.autoSyncPlaylists); scheduleSave(); });
  body.querySelector('#sw-asksrc').addEventListener('click', (e) => { p.askSourceOnClick = !p.askSourceOnClick; e.currentTarget.classList.toggle('is-on', p.askSourceOnClick); scheduleSave(); });
  body.querySelector('#sw-trans').addEventListener('click', (e) => { p.showTranslation = !p.showTranslation; e.currentTarget.classList.toggle('is-on', p.showTranslation); renderLyrics(); updatePlayerChrome(); scheduleSave(); });

  body.querySelector('#btn-qr-ne').addEventListener('click', () => startQrLogin('netease'));
  body.querySelector('#btn-qr-qq').addEventListener('click', () => startQrLogin('qq'));
  body.querySelector('#btn-qr-wx').addEventListener('click', () => startQrLogin('wx'));

  body.querySelector('#btn-save-ne').addEventListener('click', async () => {
    const cookie = body.querySelector('#ne-cookie').value.trim();
    if (!cookie) return;
    try {
      const r = await api('/api/auth/save', { method: 'POST', json: { platform: 'NETEASE', cookie } });
      auth = r.auth; updateNetworkStatus(); toast(r.warning ? `已保存（${r.warning}）` : '网易云账号已绑定');
      if (p.autoSyncPlaylists) syncRemotePlaylists(true);
      renderSettingsDrawer(body);
    } catch (err) { toast(err.message, true); }
  });
  body.querySelector('#btn-clear-ne')?.addEventListener('click', async () => {
    const r = await api('/api/auth/clear', { method: 'POST', json: { platform: 'NETEASE' } });
    auth = r.auth; remotePlaylists.neteaseCreated = []; remotePlaylists.neteaseSubscribed = []; updateNetworkStatus(); renderRailPlaylists(); renderSettingsDrawer(body);
  });
  body.querySelector('#btn-save-qq').addEventListener('click', async () => {
    const cookie = body.querySelector('#qq-cookie').value.trim();
    if (!cookie) return;
    try {
      const r = await api('/api/auth/save', { method: 'POST', json: { platform: 'QQ', cookie } });
      auth = r.auth; updateNetworkStatus(); toast('QQ 音乐账号已保存');
      if (p.autoSyncPlaylists) syncRemotePlaylists(true);
      renderSettingsDrawer(body);
    } catch (err) { toast(err.message, true); }
  });
  body.querySelector('#btn-clear-qq')?.addEventListener('click', async () => {
    const r = await api('/api/auth/clear', { method: 'POST', json: { platform: 'QQ' } });
    auth = r.auth; remotePlaylists.qqPlaylists = []; updateNetworkStatus(); renderRailPlaylists(); renderSettingsDrawer(body);
  });
  body.querySelector('#btn-clear-covers').addEventListener('click', async () => {
    const r = await api('/api/cache/clear-temp', { method: 'POST' });
    cacheBytes = 0; toast(`已清理 ${r.count} 个临时封面文件`); renderSettingsDrawer(body);
  });
  body.querySelector('#btn-exp-bk').addEventListener('click', exportBackup);
  body.querySelector('#btn-imp-bk').addEventListener('click', () => $('file-backup').click());
}

function renderQueueDrawer(body) {
  const q = state.queue || [];
  body.innerHTML = `
    <div style="display:flex;justify-content:space-between;align-items:center;">
      <span style="font-size:12.5px;color:var(--text-3);">共 ${q.length} 首曲目</span>
      <button class="ghost-btn small pressable" id="q-reset" type="button">重排为默认曲库</button>
    </div>
    <div style="display:flex;flex-direction:column;gap:6px;" id="q-list">
      ${q.map((sidx, qi) => {
        const s = state.songs[sidx];
        if (!s) return '';
        return `
          <div class="queue-row${sidx === state.current ? ' is-current' : ''}" draggable="true" data-qi="${qi}" data-si="${sidx}">
            ${coverHtml(s, false)}
            <div class="q-meta"><strong>${esc(s.name)}</strong><span>${esc(s.artist || '未知歌手')}</span></div>
            <button class="icon-chip pressable" type="button" data-qdel="${qi}" title="移出队列">×</button>
          </div>
        `;
      }).join('')}
    </div>
  `;
  body.querySelector('#q-reset').addEventListener('click', () => {
    state.queue = state.songs.map((_, i) => i); scheduleSave(); renderQueueDrawer(body);
  });
  body.querySelectorAll('.queue-row').forEach((row) => {
    row.addEventListener('click', (e) => {
      if (e.target.closest('[data-qdel]')) return;
      playSongIndex(Number(row.dataset.si));
      renderQueueDrawer(body);
    });
    row.addEventListener('dragstart', () => { dragQueueFrom = Number(row.dataset.qi); });
    row.addEventListener('dragover', (e) => { e.preventDefault(); row.classList.add('is-drag-over'); });
    row.addEventListener('dragleave', () => row.classList.remove('is-drag-over'));
    row.addEventListener('drop', (e) => {
      e.preventDefault();
      row.classList.remove('is-drag-over');
      const to = Number(row.dataset.qi);
      if (dragQueueFrom < 0 || dragQueueFrom === to) return;
      const [moved] = state.queue.splice(dragQueueFrom, 1);
      state.queue.splice(to, 0, moved);
      dragQueueFrom = -1;
      scheduleSave();
      renderQueueDrawer(body);
    });
  });
  body.querySelectorAll('[data-qdel]').forEach((b) => b.addEventListener('click', (e) => {
    e.stopPropagation();
    state.queue.splice(Number(b.dataset.qdel), 1);
    scheduleSave();
    renderQueueDrawer(body);
  }));
}

function enqueueDownloads(list) {
  state.downloadQueue = state.downloadQueue || [];
  let added = 0;
  for (const t of list) {
    const neId = Number(t.neteaseId || 0);
    const qqMid = t.qqMid || '';
    if (!neId && !qqMid) continue;
    const key = neId ? `ne:${neId}` : `qq:${qqMid}`;
    if (state.downloadQueue.some((x) => x.key === key && x.status !== 'failed')) continue;
    state.downloadQueue.push({ key, name: t.title || t.name || '未命名', artist: t.artist || '', neteaseId: neId, qqMid, status: 'pending', error: '' });
    added++;
  }
  updateDlBadge();
  scheduleSave();
  toast(added ? `已加入 ${added} 首到下载队列` : '已在队列中');
  runDownloadQueue();
}

function updateDlBadge() {
  const active = (state?.downloadQueue || []).filter((x) => x.status === 'pending' || x.status === 'downloading').length;
  const b = $('dl-badge');
  b.hidden = active === 0;
  b.textContent = String(active);
}

async function runDownloadQueue() {
  if (dlRunning || dlPaused) return;
  dlRunning = true;
  try {
    while (!dlPaused) {
      const next = (state.downloadQueue || []).find((x) => x.status === 'pending');
      if (!next) break;
      next.status = 'downloading';
      next.error = '';
      if (currentDrawer === 'downloads') renderDownloadsDrawer($('drawer-body'));
      try {
        const res = await api('/api/cache/track', { method: 'POST', json: { neteaseId: next.neteaseId, qqMid: next.qqMid, prefer: state.prefer } });
        next.status = 'done';
        next.note = `${(res.ext || 'audio').toUpperCase()} · ${formatBytes(res.size || 0)}`;
        await refreshMeta();
      } catch (err) {
        next.status = 'failed';
        next.error = err.message;
      }
      updateDlBadge();
      scheduleSave();
      if (currentDrawer === 'downloads') renderDownloadsDrawer($('drawer-body'));
    }
  } finally {
    dlRunning = false;
    updatePlayerChrome();
  }
}

function renderDownloadsDrawer(body) {
  const q = state.downloadQueue || [];
  body.innerHTML = `
    <div style="display:flex;flex-wrap:wrap;gap:8px;">
      <button class="primary-btn small pressable" id="dl-toggle" type="button">${dlPaused ? '继续队列' : '暂停队列'}</button>
      <button class="ghost-btn small pressable" id="dl-retry" type="button">重试失败项</button>
      <button class="ghost-btn small pressable" id="dl-clear" type="button">清空已完成</button>
    </div>
    <div style="display:flex;flex-direction:column;gap:8px;">
      ${q.length ? q.map((it) => {
        const label = it.status === 'done' ? `已完成 · ${it.note || ''}` : it.status === 'downloading' ? '缓存中…' : it.status === 'failed' ? `失败 · ${it.error}` : '等待中';
        const pct = it.status === 'done' ? 100 : it.status === 'downloading' ? 58 : 0;
        return `
          <div class="dl-row">
            <div class="dl-row-top">
              <strong style="flex:1">${esc(it.name)}</strong>
              <span class="src-badge${it.status === 'done' ? ' is-cached' : it.status === 'failed' ? ' is-ne' : ''}">${esc(label)}</span>
            </div>
            <div class="dl-bar"><i style="width:${pct}%"></i></div>
          </div>
        `;
      }).join('') : `<div class="empty-state"><strong>下载队列为空</strong>可在播放页或歌单详情中点击「下载缓存 / 批量加入下载」。</div>`}
    </div>
  `;
  body.querySelector('#dl-toggle').addEventListener('click', () => {
    dlPaused = !dlPaused;
    if (!dlPaused) runDownloadQueue();
    renderDownloadsDrawer(body);
  });
  body.querySelector('#dl-retry').addEventListener('click', () => {
    q.forEach((x) => { if (x.status === 'failed') x.status = 'pending'; });
    dlPaused = false;
    updateDlBadge();
    runDownloadQueue();
    renderDownloadsDrawer(body);
  });
  body.querySelector('#dl-clear').addEventListener('click', () => {
    state.downloadQueue = q.filter((x) => x.status !== 'done');
    scheduleSave();
    renderDownloadsDrawer(body);
  });
}

function renderTrackActionDrawer(body, item) {
  const isLocal = Boolean(item.uid);
  const libIdx = isLocal ? state.songs.findIndex((s) => s.uid === item.uid) : -1;
  const cached = isCachedSong(item);
  const prefSrc = Number(item.preferredSource || 0);
  body.innerHTML = `
    <div class="sheet-group">
      <div style="display:flex;gap:12px;align-items:center;">
        ${coverHtml({ ...item, name: item.name || item.title }, false)}
        <div style="min-width:0;">
          <strong style="display:block;font-size:15px;">${esc(item.name || item.title)}</strong>
          <span style="font-size:12px;color:var(--text-3);">${esc(item.artist || '未知歌手')}</span>
        </div>
      </div>
      <div style="display:flex;flex-direction:column;gap:7px;">
        <button class="primary-btn small pressable" id="ta-play" type="button">立即播放</button>
        <button class="ghost-btn small pressable" id="ta-add-queue" type="button">添加到播放队列</button>
        <button class="ghost-btn small pressable" id="ta-add-pl" type="button">加入自建歌单</button>
        ${(item.neteaseId > 0 || item.qqMid) ? `<button class="ghost-btn small pressable" id="ta-cache" type="button">${cached ? '移除离线缓存' : '下载缓存到本地'}</button>` : ''}
        <button class="ghost-btn small pressable" id="ta-lrc" type="button">导入本地 LRC 歌词</button>
      </div>
    </div>
    ${(item.neteaseId > 0 && item.qqMid) ? `
      <div class="sheet-group">
        <h4>此曲优先音源</h4>
        <div class="filter-pills">
          ${[[0, '跟随全局'], [1, '网易云'], [2, 'QQ 音乐']].map(([v, lb]) => `<button class="pill-tab pressable${prefSrc === v ? ' is-active' : ''}" type="button" data-ps="${v}">${lb}</button>`).join('')}
        </div>
      </div>
    ` : ''}
  `;
  const ensureIdx = () => (libIdx >= 0 ? libIdx : addOrFindTrack(item));
  body.querySelector('#ta-play').addEventListener('click', () => { closeDrawer(); playSongIndex(ensureIdx()); });
  body.querySelector('#ta-add-queue').addEventListener('click', () => {
    const i = ensureIdx();
    if (!state.queue.includes(i)) state.queue.push(i);
    scheduleSave(); toast('已加入播放队列'); closeDrawer();
  });
  body.querySelector('#ta-add-pl').addEventListener('click', () => {
    const i = ensureIdx();
    openPickPlaylistModal(i);
  });
  body.querySelector('#ta-cache')?.addEventListener('click', async () => {
    const i = ensureIdx();
    const s = state.songs[i];
    if (isCachedSong(s)) { await deleteCachedTrack(s); closeDrawer(); }
    else { enqueueDownloads([s]); openDrawer('downloads'); }
  });
  body.querySelector('#ta-lrc').addEventListener('click', () => {
    pendingLrcTargetIdx = ensureIdx();
    closeDrawer();
    $('file-lrc').click();
  });
  body.querySelectorAll('[data-ps]').forEach((b) => b.addEventListener('click', () => {
    const i = ensureIdx();
    state.songs[i].preferredSource = Number(b.dataset.ps);
    scheduleSave(true);
    toast('已更新此曲优先音源');
    renderTrackActionDrawer(body, state.songs[i]);
  }));
}

function openTrackActions(item) {
  openDrawer('track', item);
}

function openDeckManager() {
  openDrawer('custom');
  $('drawer-title').textContent = '管理首页焦点卡片';
  $('drawer-sub').textContent = '勾选要在首页堆叠展示的曲目（最多 8 张）';
  const body = $('drawer-body');
  const set = new Set(state.deck || []);
  body.innerHTML = state.songs.slice(0, 40).map((s, idx) => `
    <label class="check-row">
      <input type="checkbox" data-dk="${idx}"${set.has(idx) ? ' checked' : ''}>
      ${coverHtml(s, false)}
      <div style="flex:1;min-width:0;">
        <strong style="display:block;font-size:13px;">${esc(s.name)}</strong>
        <span style="font-size:11.5px;color:var(--text-3);">${esc(s.artist || '')}</span>
      </div>
    </label>
  `).join('');
  body.querySelectorAll('[data-dk]').forEach((cb) => cb.addEventListener('change', () => {
    const i = Number(cb.dataset.dk);
    if (cb.checked) {
      if (set.size >= 8) { cb.checked = false; toast('最多保留 8 张焦点卡片', true); return; }
      set.add(i);
    } else if (set.size > 1) {
      set.delete(i);
    } else {
      cb.checked = true;
      toast('至少保留 1 张卡片', true);
      return;
    }
    state.deck = Array.from(set);
    scheduleSave(true);
    if (currentView === 'home') renderView();
  }));
}

// ═══════════ 弹窗与扫码登录工具 ═══════════
let qrPollAbort = 0;

async function startQrLogin(provider) {
  if (Number(state?.prefs?.globalSourceOrder) === 3) {
    toast('当前为仅本地离线模式，请先切换音源策略', true);
    return;
  }
  const titles = { netease: '网易云音乐扫码登录', qq: 'QQ 音乐 · QQ 扫码', wx: 'QQ 音乐 · 微信扫码' };
  const runId = ++qrPollAbort;

  const renderLoading = (msg = '正在向官方登录服务获取二维码…') => {
    openModal(titles[provider] || '扫码登录', `
      <div class="qr-stage">
        <div class="qr-frame" id="qr-frame"><span style="color:#666;font-size:12px;">加载中…</span></div>
        <div class="qr-status" id="qr-status">${esc(msg)}</div>
      </div>
    `, [
      { label: '刷新二维码', onClick: () => startQrLogin(provider) },
      { label: '取消' },
    ]);
  };
  renderLoading();

  let start;
  try {
    start = await api('/api/auth/qr/start', { method: 'POST', json: { provider } });
  } catch (err) {
    if (runId !== qrPollAbort) return;
    const st = document.querySelector('#qr-status');
    if (st) { st.textContent = err.message; st.classList.add('is-err'); }
    return;
  }
  if (runId !== qrPollAbort) return;

  const frame = document.querySelector('#qr-frame');
  const statusEl = document.querySelector('#qr-status');
  if (!frame || !statusEl) return;
  try {
    if (start.qrUrl) frame.innerHTML = qrSvgData(start.qrUrl, 3);
    else if (start.qrDataUrl) frame.innerHTML = `<img src="${esc(start.qrDataUrl)}" alt="登录二维码">`;
  } catch (err) {
    statusEl.textContent = `二维码渲染失败：${err.message}`;
    statusEl.classList.add('is-err');
    return;
  }
  statusEl.textContent = start.hint || '请使用手机扫一扫确认登录';

  const delay = (ms) => new Promise((r) => setTimeout(r, ms));
  while (runId === qrPollAbort && !$('modal-backdrop').hidden) {
    await delay(provider === 'wx' ? 400 : 1800);
    if (runId !== qrPollAbort || $('modal-backdrop').hidden) break;
    try {
      const res = await api(`/api/auth/qr/poll?sessionId=${encodeURIComponent(start.sessionId)}`);
      if (runId !== qrPollAbort || $('modal-backdrop').hidden) break;
      const st = document.querySelector('#qr-status');
      if (st) {
        st.textContent = res.message || '';
        st.classList.toggle('is-scanned', res.status === 'scanned' || res.status === 'ok');
        st.classList.toggle('is-err', res.status === 'expired' || res.status === 'error');
      }
      if (res.status === 'ok') {
        auth = res.auth || auth;
        updateNetworkStatus();
        toast(res.message || '登录成功');
        if (state.prefs?.autoSyncPlaylists) syncRemotePlaylists(true);
        setTimeout(() => {
          if (runId === qrPollAbort) closeModal();
          if (currentDrawer === 'settings') renderSettingsDrawer($('drawer-body'));
        }, 550);
        break;
      }
      if (res.status === 'expired' || res.status === 'error') break;
    } catch {
      // 网络短暂抖动时继续重试一次
    }
  }
}

function openModal(title, html, actions = []) {
  $('modal-title').textContent = title;
  $('modal-body').innerHTML = html;
  const foot = $('modal-foot');
  foot.innerHTML = '';
  actions.forEach((a) => {
    const b = el('button', `${a.primary ? 'primary-btn' : 'ghost-btn'}${a.danger ? ' danger-btn' : ''} small pressable`);
    b.type = 'button';
    b.textContent = a.label;
    b.addEventListener('click', () => {
      closeModal();
      a.onClick?.();
    });
    foot.appendChild(b);
  });
  $('modal-backdrop').hidden = false;
}
function closeModal() {
  qrPollAbort++;
  $('modal-backdrop').hidden = true;
}
function openInputModal(title, initial, onConfirm) {
  openModal(title, `<input class="glass-input" id="modal-inp" type="text" value="${esc(initial)}">`, [
    { label: '取消' },
    { label: '确定', primary: true, onClick: () => {
      const val = document.querySelector('#modal-inp')?.value.trim();
      if (val) onConfirm(val);
    } },
  ]);
  setTimeout(() => document.querySelector('#modal-inp')?.focus(), 40);
}
function promptCreatePlaylist() {
  openInputModal('新建自建歌单', '', (name) => {
    state.playlists.push({ id: `pl-${Date.now()}`, name, createdAt: Date.now(), songIds: [] });
    scheduleSave(true);
    renderRailPlaylists();
    if (currentView === 'library') renderLibrary($('view-root'));
    toast(`已创建歌单「${name}」`);
  });
}
function openPickPlaylistModal(songIdx) {
  if (!state.playlists.length) { promptCreatePlaylist(); return; }
  openModal('加入自建歌单', state.playlists.map((p) => `<button class="ghost-btn pressable" style="width:100%;justify-content:flex-start;" data-pick-pl="${esc(p.id)}" type="button">${esc(p.name)} (${(p.songIds || []).length} 首)</button>`).join(''), [{ label: '取消' }]);
  $('modal-body').querySelectorAll('[data-pick-pl]').forEach((b) => b.addEventListener('click', () => {
    const p = state.playlists.find((x) => x.id === b.dataset.pickPl);
    if (p && !p.songIds.includes(songIdx)) p.songIds.push(songIdx);
    scheduleSave(true);
    closeModal();
    toast(`已加入「${p?.name}」`);
  }));
}
function openImportedPlaylistModal(data) {
  const tracks = data.tracks || [];
  openModal(`解析成功：${data.name}`, `<p>来源：${data.platform === 'QQ' ? 'QQ 音乐' : '网易云音乐'} · 共读取 <strong>${tracks.length}</strong> 首曲目。</p>`, [
    { label: '取消' },
    { label: '导入为歌单', primary: true, onClick: () => {
      const idxs = tracks.map((t) => addOrFindTrack(t));
      const pl = { id: `pl-${Date.now()}`, name: data.name || '导入歌单', createdAt: Date.now(), songIds: idxs };
      state.playlists.push(pl);
      scheduleSave(true);
      renderRailPlaylists();
      activePlaylist = { kind: 'local', data: pl };
      currentView = 'library'; libTab = 'playlists';
      switchView('library');
      toast(`已导入「${pl.name}」`);
    } },
  ]);
}

// ═══════════ 文件导入 / 缓存 / 备份 / 同步 ═══════════
async function refreshMeta() {
  try {
    const r = await api('/api/state');
    offlineCache = r.offlineCache || offlineCache;
    cacheBytes = r.cacheBytes || 0;
  } catch {}
}
async function deleteCachedTrack(song) {
  try {
    await api('/api/cache/track', { method: 'DELETE', json: { neteaseId: song.neteaseId, qqMid: song.qqMid } });
    await refreshMeta();
    updatePlayerChrome();
    toast('已移除离线缓存');
  } catch (err) { toast(err.message, true); }
}
async function syncRemotePlaylists(showToast = false) {
  if (remotePlaylists.loading || Number(state?.prefs?.globalSourceOrder) === 3) return;
  remotePlaylists.loading = true;
  if (currentView === 'library' && libTab === 'playlists') renderLibrary($('view-root'));
  try {
    const res = await api('/api/playlists/remote');
    remotePlaylists = {
      neteaseCreated: res.neteaseCreated || [],
      neteaseSubscribed: res.neteaseSubscribed || [],
      qqPlaylists: res.qqPlaylists || [],
      loaded: true,
      loading: false,
      error: res.error || '',
    };
    renderRailPlaylists();
    if (showToast) toast(`歌单同步完成（网易 ${remotePlaylists.neteaseCreated.length + remotePlaylists.neteaseSubscribed.length} · QQ ${remotePlaylists.qqPlaylists.length}）`);
  } catch (err) {
    remotePlaylists.loading = false;
    remotePlaylists.error = err.message;
    if (showToast) toast(err.message, true);
  }
  if (currentView === 'library' && libTab === 'playlists') renderLibrary($('view-root'));
}

async function importAudioFiles(fileList) {
  const files = Array.from(fileList || []).filter((f) => /\.(mp3|flac|m4a|wav|ogg)$/i.test(f.name));
  if (!files.length) return;
  toast(`正在导入 ${files.length} 个本地音频…`);
  let added = 0;
  for (const f of files) {
    try {
      const buf = await f.arrayBuffer();
      const res = await fetch('/api/local/upload', {
        method: 'POST',
        headers: { 'X-Shangyin-Token': TOKEN, 'X-File-Name': encodeURIComponent(f.name) },
        body: buf,
      });
      const data = await res.json();
      if (!res.ok) throw new Error(data.error || '上传失败');
      const idx = state.songs.length;
      state.songs.push({
        uid: `local-${Date.now()}-${Math.random().toString(36).slice(2, 6)}`,
        name: data.name || f.name,
        artist: '本地导入',
        album: '本地曲库',
        duration: 0,
        art: -1 - idx,
        origins: 2,
        liked: false,
        files: [{ uri: data.uri, codec: `audio/${data.ext}`, rate: 48000, bits: 0, kbps: 0 }],
        neteaseId: 0, qqMid: '', coverUrl: '', preferredSource: 0, lyricUri: '',
      });
      added++;
    } catch (err) { toast(`${f.name}: ${err.message}`, true); }
  }
  if (added) {
    scheduleSave(true);
    renderView();
    toast(`成功导入 ${added} 首本地音频`);
  }
}

async function importLrcFile(file) {
  if (!file) return;
  const text = await file.text();
  const idx = pendingLrcTargetIdx >= 0 ? pendingLrcTargetIdx : state.current;
  pendingLrcTargetIdx = -1;
  const song = state.songs[idx];
  if (!song) return;
  song.lyricText = text.slice(0, 128000);
  scheduleSave(true);
  if (idx === state.current) loadLyricsForSong(song);
  toast(`已为「${song.name}」导入歌词`);
}

async function importCsvFile(file) {
  if (!file) return;
  const raw = await file.text();
  const rows = raw.split(/\r?\n/).map((r) => r.trim()).filter(Boolean);
  if (!rows.length) return;
  const idxs = [];
  for (let i = 0; i < rows.length; i++) {
    const cols = rows[i].split(',').map((c) => c.replace(/^"|"$/g, '').trim());
    if (i === 0 && /title|歌名|name|song/i.test(cols[0])) continue;
    if (!cols[0]) continue;
    idxs.push(addOrFindTrack({ title: cols[0], artist: cols[1] || '', album: cols[2] || '', origins: 0 }));
  }
  if (!idxs.length) { toast('CSV 中未解析到歌曲行', true); return; }
  const plName = file.name.replace(/\.[^.]+$/, '') || 'CSV 导入歌单';
  state.playlists.push({ id: `pl-${Date.now()}`, name: plName, createdAt: Date.now(), songIds: idxs });
  scheduleSave(true);
  renderRailPlaylists();
  toast(`已从 CSV 导入 ${idxs.length} 首至「${plName}」`);
}

async function exportBackup() {
  try {
    const data = await api('/api/backup/export');
    const blob = new Blob([JSON.stringify(data, null, 2)], { type: 'application/json' });
    const a = document.createElement('a');
    a.href = URL.createObjectURL(blob);
    a.download = `ShangyinMusic-backup-${todayKey()}.json`;
    a.click();
    setTimeout(() => URL.revokeObjectURL(a.href), 2000);
    toast('已导出 Android 兼容 JSON 备份');
  } catch (err) { toast(err.message, true); }
}

async function importBackupFile(file) {
  if (!file) return;
  try {
    const json = JSON.parse(await file.text());
    const r = await api('/api/backup/import', { method: 'POST', json });
    const refreshed = await api('/api/state');
    state = refreshed.state;
    renderRailPlaylists();
    renderView();
    toast(r.summary || '备份已合并');
  } catch (err) { toast(err.message, true); }
}

// ═══════════ 事件绑定与初始化 ═══════════
function bindSeekBar(barEl, onSeek) {
  let dragging = false;
  const ratioFrom = (e) => {
    const rect = barEl.getBoundingClientRect();
    return Math.max(0, Math.min(1, (e.clientX - rect.left) / Math.max(1, rect.width)));
  };
  barEl.addEventListener('pointerdown', (e) => {
    dragging = true;
    barEl.setPointerCapture?.(e.pointerId);
    onSeek(ratioFrom(e) * Math.max(1000, lastDurationMs));
  });
  barEl.addEventListener('pointermove', (e) => {
    const r = ratioFrom(e);
    if (barEl.id === 'dock-progress') {
      const tip = $('dock-seek-tip');
      tip.hidden = false;
      tip.style.left = `${r * 100}%`;
      tip.textContent = formatTime(r * Math.max(1000, lastDurationMs));
    }
    if (dragging) onSeek(r * Math.max(1000, lastDurationMs));
  });
  barEl.addEventListener('pointerup', () => { dragging = false; });
  barEl.addEventListener('pointerleave', () => {
    if (barEl.id === 'dock-progress') $('dock-seek-tip').hidden = true;
  });
}

function bindGlobalEvents() {
  $('btn-brand-home').addEventListener('click', () => switchView('home'));
  document.querySelectorAll('#rail-nav .nav-item').forEach((b) => b.addEventListener('click', () => switchView(b.dataset.view)));
  $('btn-rail-new-pl').addEventListener('click', promptCreatePlaylist);
  $('btn-rail-plus').addEventListener('click', () => openDrawer('plus'));
  $('btn-header-plus').addEventListener('click', () => openDrawer('plus'));
  $('btn-rail-downloads').addEventListener('click', () => openDrawer('downloads'));
  $('btn-rail-settings').addEventListener('click', () => openDrawer('settings'));
  $('btn-account-pill').addEventListener('click', () => openDrawer('settings'));
  $('btn-cmd-search').addEventListener('click', () => { switchView('search'); setTimeout(() => document.querySelector('#search-input')?.focus(), 60); });

  $('btn-expand-np').addEventListener('click', openNowPlaying);
  $('btn-dock-lyrics').addEventListener('click', () => (npOpen ? closeNowPlaying() : openNowPlaying()));
  $('btn-np-close').addEventListener('click', closeNowPlaying);
  $('btn-np-zen').addEventListener('click', () => {
    const np = $('now-playing');
    const on = !np.classList.contains('is-zen');
    np.classList.toggle('is-zen', on);
    $('btn-np-zen').classList.toggle('is-active', on);
  });
  $('btn-np-more').addEventListener('click', () => openTrackActions(currentSong()));
  $('btn-np-eq').addEventListener('click', () => openDrawer('eq'));
  $('btn-dock-eq').addEventListener('click', () => openDrawer('eq'));
  $('btn-dock-queue').addEventListener('click', () => openDrawer('queue'));

  const togglePlay = () => (engine.isPlaying ? engine.pause() : engine.play().catch(() => playSongIndex(state.current || 0)));
  $('btn-dock-play').addEventListener('click', togglePlay);
  $('btn-np-play').addEventListener('click', togglePlay);
  $('btn-dock-prev').addEventListener('click', () => playNext(-1));
  $('btn-np-prev').addEventListener('click', () => playNext(-1));
  $('btn-dock-next').addEventListener('click', () => playNext(1));
  $('btn-np-next').addEventListener('click', () => playNext(1));

  const toggleLike = () => {
    const s = currentSong();
    if (!s) return;
    s.liked = !s.liked;
    scheduleSave(true);
    updatePlayerChrome();
    if (currentView === 'home' || currentView === 'library') renderView();
  };
  $('btn-dock-like').addEventListener('click', toggleLike);
  $('btn-np-like').addEventListener('click', toggleLike);

  const cycleMode = () => { state.mode = ((Number(state.mode || 0) + 1) % 3); updateModeButtons(); scheduleSave(); toast(['顺序播放', '列表循环', '单曲循环'][state.mode]); };
  const toggleShuffle = () => { state.mode = Number(state.mode) === 3 ? 0 : 3; updateModeButtons(); scheduleSave(); toast(state.mode === 3 ? '已开启随机播放' : '已关闭随机播放'); };
  $('btn-dock-mode').addEventListener('click', cycleMode);
  $('btn-np-mode').addEventListener('click', cycleMode);
  $('btn-dock-shuffle').addEventListener('click', toggleShuffle);
  $('btn-np-shuffle').addEventListener('click', toggleShuffle);

  $('btn-dock-tier').addEventListener('click', () => {
    state.prefer = (Number(state.prefer || 1) % 3) + 1;
    updatePlayerChrome(); scheduleSave();
    toast(`音质偏好：${TIER_SHORT[state.prefer]}`);
  });
  document.querySelectorAll('#np-quality-row .q-card').forEach((b) => b.addEventListener('click', () => {
    state.prefer = Number(b.dataset.tier);
    updatePlayerChrome(); scheduleSave();
    if (currentSong()?.neteaseId > 0) playSongIndex(state.current, { startMs: lastPositionMs, autoPlay: engine.isPlaying });
  }));

  $('btn-np-cache').addEventListener('click', () => {
    const s = currentSong();
    if (!s) return;
    if (isCachedSong(s)) deleteCachedTrack(s);
    else { enqueueDownloads([s]); openDrawer('downloads'); }
  });
  $('btn-np-album').addEventListener('click', () => {
    const s = currentSong();
    if (!s) return;
    const k = albumKeyOf(s);
    state.favoriteAlbums = state.favoriteAlbums || [];
    const i = state.favoriteAlbums.indexOf(k);
    if (i >= 0) state.favoriteAlbums.splice(i, 1);
    else state.favoriteAlbums.push(k);
    scheduleSave(true); updatePlayerChrome();
  });
  $('btn-np-add-pl').addEventListener('click', () => openPickPlaylistModal(state.current));
  $('btn-np-lrc').addEventListener('click', () => { pendingLrcTargetIdx = state.current; $('file-lrc').click(); });

  $('volume-slider').addEventListener('input', (e) => {
    state.volume = Number(e.target.value);
    muted = state.volume === 0;
    engine.setVolume(state.volume, muted);
    scheduleSave();
  });
  $('btn-dock-mute').addEventListener('click', () => {
    muted = !muted;
    engine.setVolume(state.volume, muted);
  });

  bindSeekBar($('dock-progress'), (ms) => { engine.seek(ms); lastPositionMs = ms; updateProgressUi(ms, lastDurationMs); });
  bindSeekBar($('np-seek-bar'), (ms) => { engine.seek(ms); lastPositionMs = ms; updateProgressUi(ms, lastDurationMs); });

  $('lyric-viewport').addEventListener('wheel', () => handleLyricScroll(), { passive: true });
  $('lyric-viewport').addEventListener('scroll', () => {
    if (npOpen && !currentDrawer) resetZenTimer();
  }, { passive: true });
  $('btn-lyric-jump').addEventListener('click', () => {
    if (lyricBrowseIdx >= 0 && currentSheet.lines[lyricBrowseIdx]) {
      const t = currentSheet.lines[lyricBrowseIdx].timeMs;
      const offMs = (trackOffsets.get(currentSong()?.uid) || 0) * 1000;
      engine.seek(Math.max(0, t - offMs));
      if (!engine.isPlaying) engine.play().catch(() => {});
    }
    exitLyricBrowse();
  });
  $('btn-lyric-back').addEventListener('click', exitLyricBrowse);
  $('lyric-offset-slider').addEventListener('input', (e) => {
    const s = currentSong();
    if (!s) return;
    const v = Number(e.target.value);
    trackOffsets.set(s.uid, v);
    $('lyric-offset-val').textContent = `${v >= 0 ? '+' : ''}${v.toFixed(1)}s`;
    syncLyricHighlight(lastPositionMs, true);
  });
  $('btn-lyric-trans').addEventListener('click', () => {
    state.prefs.showTranslation = !state.prefs.showTranslation;
    scheduleSave(); updatePlayerChrome(); renderLyrics();
  });
  $('btn-lyric-size').addEventListener('click', () => {
    const cur = Number(state.prefs.lyricFontScale || 1);
    state.prefs.lyricFontScale = cur >= 1.15 ? 0.9 : Number((cur + 0.12).toFixed(2));
    applyAccent(); scheduleSave();
  });
  $('now-playing').addEventListener('mousemove', resetZenTimer);

  $('drawer-backdrop').addEventListener('click', closeDrawer);
  $('btn-drawer-close').addEventListener('click', closeDrawer);
  $('modal-backdrop').addEventListener('click', (e) => { if (e.target === $('modal-backdrop')) closeModal(); });
  $('btn-modal-close').addEventListener('click', closeModal);

  $('file-audio').addEventListener('change', (e) => { importAudioFiles(e.target.files); e.target.value = ''; });
  $('file-lrc').addEventListener('change', (e) => { importLrcFile(e.target.files[0]); e.target.value = ''; });
  $('file-csv').addEventListener('change', (e) => { importCsvFile(e.target.files[0]); e.target.value = ''; });
  $('file-backup').addEventListener('change', (e) => { importBackupFile(e.target.files[0]); e.target.value = ''; });

  // 拖拽导入音频或 LRC
  let dragDepth = 0;
  window.addEventListener('dragenter', (e) => { if (e.dataTransfer?.types?.includes('Files')) { dragDepth++; $('drop-overlay').hidden = false; } });
  window.addEventListener('dragleave', () => { dragDepth = Math.max(0, dragDepth - 1); if (!dragDepth) $('drop-overlay').hidden = true; });
  window.addEventListener('dragover', (e) => { if (e.dataTransfer?.types?.includes('Files')) e.preventDefault(); });
  window.addEventListener('drop', (e) => {
    dragDepth = 0;
    $('drop-overlay').hidden = true;
    const files = Array.from(e.dataTransfer?.files || []);
    if (!files.length) return;
    e.preventDefault();
    const lrc = files.find((f) => /\.lrc$/i.test(f.name));
    if (lrc) importLrcFile(lrc);
    importAudioFiles(files);
  });

  // 桌面快捷键
  window.addEventListener('keydown', (e) => {
    const tag = document.activeElement?.tagName;
    const typing = tag === 'INPUT' || tag === 'TEXTAREA';
    if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 'k') {
      e.preventDefault();
      switchView('search');
      setTimeout(() => document.querySelector('#search-input')?.focus(), 50);
      return;
    }
    if (e.key === 'Escape') {
      if (!$('modal-backdrop').hidden) closeModal();
      else if (currentDrawer) closeDrawer();
      else if (npOpen) closeNowPlaying();
      return;
    }
    if (typing) return;
    if (e.code === 'Space') { e.preventDefault(); togglePlay(); }
    else if (e.key === 'ArrowLeft' && e.ctrlKey) { e.preventDefault(); playNext(-1); }
    else if (e.key === 'ArrowRight' && e.ctrlKey) { e.preventDefault(); playNext(1); }
    else if (e.key === 'ArrowLeft') { engine.seek(Math.max(0, lastPositionMs - 5000)); }
    else if (e.key === 'ArrowRight') { engine.seek(Math.min(lastDurationMs, lastPositionMs + 5000)); }
    else if (e.key === 'ArrowUp') { e.preventDefault(); state.volume = Math.min(1, Number(state.volume || 0.8) + 0.05); $('volume-slider').value = state.volume; engine.setVolume(state.volume, false); }
    else if (e.key === 'ArrowDown') { e.preventDefault(); state.volume = Math.max(0, Number(state.volume || 0.8) - 0.05); $('volume-slider').value = state.volume; engine.setVolume(state.volume, false); }
    else if (e.key.toLowerCase() === 'l') { npOpen ? closeNowPlaying() : openNowPlaying(); }
    else if (e.key.toLowerCase() === 'e') { currentDrawer === 'eq' ? closeDrawer() : openDrawer('eq'); }
    else if (e.key.toLowerCase() === 'q') { currentDrawer === 'queue' ? closeDrawer() : openDrawer('queue'); }
  });
}

async function init() {
  try {
    const res = await api('/api/state');
    state = res.state;
    auth = res.auth || auth;
    offlineCache = res.offlineCache || offlineCache;
    cacheBytes = res.cacheBytes || 0;
    dataDir = res.dataDir || '';

    engine.applySound(state.sound);
    engine.setVolume(state.volume ?? 0.82, false);
    $('volume-slider').value = String(state.volume ?? 0.82);

    bindGlobalEvents();
    updateNetworkStatus();
    updateDlBadge();
    renderRailPlaylists();
    updatePlayerChrome();
    renderView();

    // 预载上次曲目（不自动播放）
    const startIdx = Math.max(0, Math.min(state.songs.length - 1, Number(state.current || 0)));
    const startSong = state.songs[startIdx];
    const startUrl = audioUrlForSong(startSong);
    if (startUrl) {
      engine.loadAndPlay(startUrl, { startMs: Number(state.resumeMs || 0), autoPlay: false }).catch(() => {});
      loadLyricsForSong(startSong);
      updateProgressUi(Number(state.resumeMs || 0), startSong.duration || 32000);
    }

    if (state.prefs?.autoSyncPlaylists && (auth.netease?.bound || auth.qq?.bound) && Number(state.prefs?.globalSourceOrder) !== 3) {
      syncRemotePlaylists(false);
    }
  } catch (err) {
    $('view-root').innerHTML = `<div class="empty-state"><strong>无法连接本地桌面服务</strong>${esc(err.message)}</div>`;
  }
}

init();
