import { qqCover, qqLists } from './qq-playlists.mjs';
import http from 'node:http';
import https from 'node:https';
import fs from 'node:fs';
import path from 'node:path';
import crypto from 'node:crypto';
import { fileURLToPath } from 'node:url';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const REPO_ROOT = path.resolve(__dirname, '..');
const PUBLIC_DIR = path.join(__dirname, 'public');
const ASSETS_DIR = path.join(REPO_ROOT, 'app', 'src', 'main', 'assets');
const APP_ICON = path.join(REPO_ROOT, 'docs', 'ui', 'app-icon.png');

const DATA_ROOT = process.env.SHANGYIN_DATA_DIR
  ? path.resolve(process.env.SHANGYIN_DATA_DIR)
  : path.join(process.env.LOCALAPPDATA || path.join(process.env.USERPROFILE || REPO_ROOT, '.shangyin_music'), 'ShangyinMusic-Preview');
const COVERS_DIR = path.join(DATA_ROOT, 'covers');
const CACHE_AUDIO_DIR = path.join(DATA_ROOT, 'cached_audio');
const LOCAL_AUDIO_DIR = path.join(DATA_ROOT, 'local_audio');
const STATE_FILE = path.join(DATA_ROOT, 'collection.json');
const STATE_BAK = path.join(DATA_ROOT, 'collection.bak.json');
const AUTH_FILE = path.join(DATA_ROOT, 'auth.json');

for (const d of [DATA_ROOT, COVERS_DIR, CACHE_AUDIO_DIR, LOCAL_AUDIO_DIR]) {
  fs.mkdirSync(d, { recursive: true });
}

const SESSION_TOKEN = crypto.randomBytes(24).toString('hex');
const UA = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36';
const DEFAULT_PORT = Number(process.env.PORT || 45722);

const ALLOWED_IMAGE_HOSTS = [
  'music.126.net',
  'y.gtimg.cn',
  'qpic.cn',
  'imgcache.qq.com',
  'y.gtimg.com',
  'p1.music.126.net',
  'p2.music.126.net',
  'p3.music.126.net',
  'p4.music.126.net',
];

const DEMO_SONGS = [
  { uid: 'demo-0', name: '海风来信', artist: 'Shangyin Studio', album: 'Shangyin 原声', duration: 32000, art: 0, origins: 1, liked: true, files: [{ uri: '/assets/s0.mp3', codec: 'audio/mpeg', rate: 48000, bits: 0, kbps: 320 }], neteaseId: 0, qqMid: '', coverUrl: '', preferredSource: 0, lyricUri: '' },
  { uid: 'demo-1', name: '红色时差', artist: 'Shangyin Studio', album: 'Shangyin 原声', duration: 32000, art: 1, origins: 1, liked: false, files: [{ uri: '/assets/s1.mp3', codec: 'audio/mpeg', rate: 48000, bits: 0, kbps: 320 }], neteaseId: 0, qqMid: '', coverUrl: '', preferredSource: 0, lyricUri: '' },
  { uid: 'demo-2', name: '去山野', artist: 'Shangyin Studio', album: 'Shangyin 原声', duration: 32000, art: 2, origins: 1, liked: false, files: [{ uri: '/assets/s2.mp3', codec: 'audio/mpeg', rate: 48000, bits: 0, kbps: 320 }], neteaseId: 0, qqMid: '', coverUrl: '', preferredSource: 0, lyricUri: '' },
  { uid: 'demo-3', name: '月落之前', artist: 'Shangyin Studio', album: 'Shangyin 原声', duration: 32000, art: 3, origins: 1, liked: false, files: [{ uri: '/assets/s3.mp3', codec: 'audio/mpeg', rate: 48000, bits: 0, kbps: 320 }], neteaseId: 0, qqMid: '', coverUrl: '', preferredSource: 0, lyricUri: '' },
];

function defaultState() {
  return {
    schema: 2,
    songs: structuredClone(DEMO_SONGS),
    deck: [0, 1, 2, 3],
    queue: [0, 1, 2, 3],
    history: [0, 1, 2],
    playlists: [],
    favoriteAlbums: ['Shangyin Studio::Shangyin 原声'],
    listeningSeconds: seedDemoCalendar(),
    current: 0,
    resumeMs: 0,
    mode: 0,
    prefer: 1,
    volume: 0.82,
    prefs: {
      accentMode: 0,
      globalSourceOrder: 0, // 0=自动 1=网易云优先 2=QQ优先 3=仅本地离线
      autoSyncPlaylists: true,
      askSourceOnClick: false,
      zenIdleSeconds: 4.2,
      lyricFontScale: 1.0,
      showTranslation: true,
      defaultQualityKey: 'exhigh',
      defaultFormatKey: 'original',
    },
    sound: {
      gains: [0, 0, 0, 0, 0, 0, 0, 0, 0, 0],
      balance: 0,
      peakHz: 1000,
      peakDb: 0,
      q10: 10,
      preset: 0,
      vinyl: false,
      eq: false,
      autoLevel: false,
      fade: true,
      gapless: true,
      skip: false,
      reduceMotion: false,
    },
    downloadQueue: [],
  };
}

function seedDemoCalendar() {
  // 仅初始化空对象，真实听歌时长由用户播放时累计，绝不伪造统计数据
  return {};
}

function readJsonSafe(file, fallback) {
  try {
    if (!fs.existsSync(file)) return fallback;
    return JSON.parse(fs.readFileSync(file, 'utf8'));
  } catch {
    return fallback;
  }
}

function writeJsonAtomic(file, obj, backupFile = null) {
  const raw = JSON.stringify(obj, null, 2);
  const tmp = `${file}.${process.pid}.tmp`;
  fs.writeFileSync(tmp, raw, 'utf8');
  if (backupFile && fs.existsSync(file)) {
    try { fs.copyFileSync(file, backupFile); } catch {}
  }
  fs.renameSync(tmp, file);
}

let appState = loadState();
let authState = readJsonSafe(AUTH_FILE, { netease: { cookie: '', nickname: '', verified: false }, qq: { cookie: '', nickname: '', verified: false } });
const lyricsMemCache = new Map();
const streamMetaCache = new Map();
const qrSessions = new Map(); // 仅保存在内存中，绝不落盘，5 分钟自动过期

function pruneQrSessions() {
  const now = Date.now();
  for (const [k, v] of qrSessions.entries()) {
    if (now - v.createdAt > 5 * 60 * 1000) qrSessions.delete(k);
  }
}

function hash33(str) {
  let e = 0;
  const s = String(str || '');
  for (let i = 0; i < s.length; i++) e += (e << 5) + s.charCodeAt(i);
  return 2147483647 & e;
}

function parseSetCookies(headers) {
  const raw = headers?.['set-cookie'];
  const list = Array.isArray(raw) ? raw : raw ? [raw] : [];
  const jar = new Map();
  for (const line of list) {
    const first = String(line).split(';')[0] || '';
    const eq = first.indexOf('=');
    if (eq <= 0) continue;
    const k = first.slice(0, eq).trim();
    const v = first.slice(eq + 1).trim();
    if (!v || /max-age=0/i.test(line)) continue;
    jar.set(k, v);
  }
  return jar;
}

function mergeCookieJar(jar, headers) {
  const next = parseSetCookies(headers);
  for (const [k, v] of next.entries()) jar.set(k, v);
}

function jarToString(jar) {
  return Array.from(jar.entries()).map(([k, v]) => `${k}=${v}`).join('; ');
}

function isQqLoginHost(host) {
  const h = String(host || '').toLowerCase();
  return h === 'qq.com' || h.endsWith('.qq.com') || h === 'y.qq.com' || h.endsWith('.y.qq.com');
}

function httpsFetchOnce(urlStr, opts = {}) {
  const parsed = new URL(urlStr);
  if (parsed.protocol !== 'https:') return Promise.reject(new Error('仅允许 HTTPS 请求'));
  const headers = {
    'User-Agent': UA,
    Accept: opts.accept || '*/*',
    ...(opts.headers || {}),
  };
  if (opts.body && !headers['Content-Length']) headers['Content-Length'] = Buffer.byteLength(opts.body);
  return new Promise((resolve, reject) => {
    const req = https.request(parsed, {
      method: opts.method || 'GET',
      headers,
      timeout: opts.timeout || 15000,
    }, (res) => {
      const chunks = [];
      let total = 0;
      const limit = opts.maxBytes || 2 * 1024 * 1024;
      res.on('data', (c) => {
        total += c.length;
        if (total > limit) { req.destroy(new Error('响应过大')); return; }
        chunks.push(c);
      });
      res.on('end', () => resolve({ status: res.statusCode || 0, headers: res.headers, buffer: Buffer.concat(chunks) }));
    });
    req.on('timeout', () => req.destroy(new Error('网络请求超时')));
    req.on('error', reject);
    if (opts.body) req.write(opts.body);
    req.end();
  });
}

async function qqExchangeCode(code, strAppid, loginType) {
  const payload = JSON.stringify({
    comm: { tmeLoginType: String(loginType) },
    'music.login.LoginServer.Login': {
      module: 'music.login.LoginServer',
      method: 'Login',
      param: { code, strAppid },
    },
  });
  const res = await httpsFetchOnce('https://u.y.qq.com/cgi-bin/musicu.fcg', {
    method: 'POST',
    body: payload,
    headers: { 'Content-Type': 'application/json;charset=UTF-8', Referer: 'https://y.qq.com/', Origin: 'https://y.qq.com' },
  });
  const root = JSON.parse(res.buffer.toString('utf8'));
  const d = root?.['music.login.LoginServer.Login']?.data || {};
  const musicid = String(d.musicid || d.uin || '');
  const musickey = String(d.musickey || '');
  if (!musicid || !musickey) return null;
  return {
    cookie: `uin=${musicid}; p_uin=o${musicid}; qqmusic_key=${musickey}; qm_keyst=${musickey}; tmeLoginType=${loginType}`,
    nickname: String(d.nick || `QQ ${musicid}`),
  };
}

async function finishQqPtLogin(checkSigUrl, nickHint = '') {
  const jar = new Map();
  let cur = checkSigUrl;
  for (let i = 0; i < 6 && cur; i++) {
    const parsed = new URL(cur);
    if (parsed.protocol !== 'https:' || !isQqLoginHost(parsed.hostname)) break;
    const res = await httpsFetchOnce(cur, {
      headers: {
        Referer: 'https://xui.ptlogin2.qq.com/',
        ...(jar.size ? { Cookie: jarToString(jar) } : {}),
      },
    });
    mergeCookieJar(jar, res.headers);
    if ([301, 302, 303, 307, 308].includes(res.status) && res.headers.location) {
      cur = new URL(res.headers.location.trim(), parsed).toString();
    } else break;
  }

  // 尝试用 graph.qq.com OAuth 换取正式 qqmusic_key（失败时回退有效 cookie jar）
  const pSkey = jar.get('p_skey') || jar.get('skey') || '';
  if (pSkey) {
    try {
      const form = new URLSearchParams({
        response_type: 'code',
        client_id: '100497308',
        redirect_uri: 'https://y.qq.com/portal/wx_redirect.html?login_type=1&surl=https://y.qq.com/',
        scope: 'get_user_info',
        state: 'state',
        switch: '',
        from_ptlogin: '1',
        src: '1',
        update_auth: '1',
        openapi: '1010_1030',
        g_tk: String(hash33(pSkey)),
        auth_time: String(Date.now()),
        ui: crypto.randomUUID(),
      }).toString();
      const authRes = await httpsFetchOnce('https://graph.qq.com/oauth2.0/authorize', {
        method: 'POST',
        body: form,
        headers: {
          'Content-Type': 'application/x-www-form-urlencoded',
          Cookie: jarToString(jar),
          Referer: 'https://graph.qq.com/oauth2.0/show',
          Origin: 'https://graph.qq.com',
        },
      });
      const loc = String(authRes.headers.location || '');
      const cm = loc.match(/[?&]code=([^&]+)/);
      if (cm?.[1]) {
        const exchanged = await qqExchangeCode(decodeURIComponent(cm[1]), '100497308', 2);
        if (exchanged) return exchanged;
      }
    } catch {}
  }

  const fallbackCookie = jarToString(jar);
  const uin = extractQqUin(fallbackCookie);
  if (!fallbackCookie || uin === '0') throw new Error('未能提取 QQ 登录凭据，请重试或改用微信扫码');
  return { cookie: fallbackCookie, nickname: nickHint || `QQ ${uin}` };
}

function loadState() {
  const base = defaultState();
  const saved = readJsonSafe(STATE_FILE, null) || readJsonSafe(STATE_BAK, null);
  if (!saved || !Array.isArray(saved.songs) || saved.songs.length < 4) return base;
  return {
    ...base,
    ...saved,
    prefs: { ...base.prefs, ...(saved.prefs || {}) },
    sound: { ...base.sound, ...(saved.sound || {}) },
    listeningSeconds: saved.listeningSeconds || {},
    favoriteAlbums: Array.isArray(saved.favoriteAlbums) ? saved.favoriteAlbums : [],
    playlists: Array.isArray(saved.playlists) ? saved.playlists : [],
    downloadQueue: Array.isArray(saved.downloadQueue) ? saved.downloadQueue : [],
  };
}

function saveState() {
  writeJsonAtomic(STATE_FILE, appState, STATE_BAK);
}

function saveAuth() {
  writeJsonAtomic(AUTH_FILE, authState);
}

function isOffline() {
  return Number(appState.prefs?.globalSourceOrder) === 3;
}

function maskCookie(cookie) {
  if (!cookie) return '';
  if (cookie.length <= 10) return '****';
  return `${cookie.slice(0, 4)}…${cookie.slice(-4)}`;
}

function publicAuthStatus() {
  const ne = authState.netease || {};
  const qq = authState.qq || {};
  return {
    netease: {
      bound: Boolean(ne.cookie),
      verified: Boolean(ne.verified),
      nickname: ne.nickname || '',
      badge: ne.cookie ? (ne.nickname ? `已绑定 · ${ne.nickname}` : `已绑定 · ${maskCookie(ne.cookie)}`) : '未绑定',
    },
    qq: {
      bound: Boolean(qq.cookie),
      verified: Boolean(qq.verified),
      nickname: qq.nickname || '',
      badge: qq.cookie ? (qq.nickname ? `已绑定 · ${qq.nickname}` : `已绑定 · ${maskCookie(qq.cookie)}`) : '未绑定',
    },
  };
}

function normalizeNeteaseCookie(raw) {
  let s = String(raw || '').trim();
  if (/^cookie:/i.test(s)) s = s.slice(7).trim();
  s = s.replace(/[\r\n]+/g, '; ');
  if (!s) return '';
  if (!s.includes('=')) s = `MUSIC_U=${s}`;
  return s;
}

function normalizeQqCookie(raw) {
  let s = String(raw || '').trim();
  if (/^cookie:/i.test(s)) s = s.slice(7).trim();
  return s.replace(/[\r\n]+/g, '; ');
}

function extractQqUin(cookie) {
  const m = String(cookie || '').match(/(?:^|;\s*)(?:p_uin|uin)=o?0*(\d{5,})/);
  return m ? m[1] : '0';
}

function isNeteaseHost(host) {
  const h = String(host || '').toLowerCase();
  return h === 'music.163.com' || h.endsWith('.music.163.com');
}

function isQqApiHost(host) {
  const h = String(host || '').toLowerCase();
  return h === 'y.qq.com' || h.endsWith('.y.qq.com');
}

function isAllowedImageHost(host) {
  const h = String(host || '').toLowerCase();
  return ALLOWED_IMAGE_HOSTS.some((d) => h === d || h.endsWith(`.${d}`));
}

function httpsFetch(urlStr, opts = {}, hops = 0) {
  if (hops > 6) return Promise.reject(new Error('重定向次数过多'));
  let parsed;
  try {
    parsed = new URL(urlStr.startsWith('http://') ? `https://${urlStr.slice(7)}` : urlStr);
  } catch {
    return Promise.reject(new Error('无效URL'));
  }
  if (parsed.protocol !== 'https:') return Promise.reject(new Error('仅允许 HTTPS 请求'));

  const headers = {
    'User-Agent': UA,
    Accept: opts.accept || 'application/json, text/plain, */*',
    ...(opts.headers || {}),
  };
  if (opts.cookieScope === 'netease' && isNeteaseHost(parsed.hostname) && opts.cookie) {
    headers.Cookie = opts.cookie;
  } else if (opts.cookieScope === 'qq' && isQqApiHost(parsed.hostname) && opts.cookie) {
    headers.Cookie = opts.cookie;
  }
  if (opts.body && !headers['Content-Length']) {
    headers['Content-Length'] = Buffer.byteLength(opts.body);
  }

  return new Promise((resolve, reject) => {
    const req = https.request(parsed, {
      method: opts.method || 'GET',
      headers,
      timeout: opts.timeout || 14000,
    }, (res) => {
      const code = res.statusCode || 0;
      if ([301, 302, 303, 307, 308].includes(code) && res.headers.location) {
        res.resume();
        const nextUrl = new URL(res.headers.location.trim(), parsed).toString();
        resolve(httpsFetch(nextUrl, { ...opts, method: code === 303 ? 'GET' : (opts.method || 'GET'), body: undefined }, hops + 1));
        return;
      }
      if (opts.stream) {
        resolve({ status: code, headers: res.headers, stream: res, url: parsed.toString() });
        return;
      }
      const chunks = [];
      let total = 0;
      const limit = opts.maxBytes || 8 * 1024 * 1024;
      res.on('data', (c) => {
        total += c.length;
        if (total > limit) {
          req.destroy(new Error('响应过大'));
          return;
        }
        chunks.push(c);
      });
      res.on('end', () => {
        resolve({ status: code, headers: res.headers, buffer: Buffer.concat(chunks), url: parsed.toString() });
      });
    });
    req.on('timeout', () => req.destroy(new Error('网络请求超时')));
    req.on('error', reject);
    if (opts.body) req.write(opts.body);
    req.end();
  });
}

// ─── NetEase & QQ API ───────────────────────────────────────────────
async function neJson(url) {
  const cookie = authState.netease?.cookie || '';
  const res = await httpsFetch(url, {
    cookie,
    cookieScope: 'netease',
    headers: { Referer: 'https://music.163.com/' },
  });
  if (res.status !== 200) throw new Error(`网易云接口返回 HTTP ${res.status}`);
  const txt = res.buffer.toString('utf8').replace(/^\ufeff/, '').trim();
  const root = JSON.parse(txt);
  const code = Number(root.code || 0);
  if (code !== 0 && code !== 200) throw new Error(`网易云接口错误 (${code})`);
  return root;
}

function readNeTrack(o) {
  if (!o || !o.id) return null;
  const artists = (o.ar || o.artists || []).map((a) => a?.name || '').filter(Boolean).join(' / ');
  const al = o.al || o.album || {};
  let cover = String(al.picUrl || '');
  if (cover.startsWith('http://')) cover = `https://${cover.slice(7)}`;
  return {
    neteaseId: Number(o.id),
    qqMid: '',
    origins: 4,
    title: String(o.name || ''),
    artist: artists,
    album: String(al.name || ''),
    durationMs: Math.max(0, Number(o.dt ?? o.duration ?? 0)),
    coverUrl: cover,
    vipOnly: Number(o.fee || 0) === 1,
  };
}

async function neSearch(keyword, limit = 18) {
  if (!keyword.trim()) return [];
  const enc = encodeURIComponent(keyword.trim());
  const cap = Math.max(1, Math.min(30, limit));
  let root;
  try {
    root = await neJson(`https://music.163.com/api/cloudsearch/get/web?s=${enc}&type=1&limit=${cap}&offset=0`);
  } catch {
    root = await neJson(`https://music.163.com/api/search/get/web?s=${enc}&type=1&limit=${cap}&offset=0`);
  }
  const songs = root?.result?.songs || [];
  return songs.map(readNeTrack).filter((t) => t && t.title);
}

async function neVerifyAccount(cookie) {
  const res = await httpsFetch('https://music.163.com/api/nuser/account/get', {
    cookie,
    cookieScope: 'netease',
    headers: { Referer: 'https://music.163.com/' },
  });
  if (res.status !== 200) throw new Error(`HTTP ${res.status}`);
  const root = JSON.parse(res.buffer.toString('utf8').replace(/^\ufeff/, '').trim());
  const uid = Number(root?.profile?.userId || root?.account?.id || 0);
  if (uid <= 0) return null;
  return { uid, nickname: String(root?.profile?.nickname || '') };
}

async function neUserPlaylists() {
  const cookie = authState.netease?.cookie || '';
  if (!cookie) return { created: [], subscribed: [] };
  const acc = await neVerifyAccount(cookie);
  if (!acc) throw new Error('网易云登录态已失效，请重新绑定 Cookie');
  const root = await neJson(`https://music.163.com/api/user/playlist?uid=${acc.uid}&limit=100&offset=0`);
  const created = [];
  const subscribed = [];
  for (const o of root.playlist || []) {
    const id = Number(o?.id || 0);
    if (!id) continue;
    let cover = String(o.coverImgUrl || '');
    if (cover.startsWith('http://')) cover = `https://${cover.slice(7)}`;
    const creatorId = Number(o?.creator?.userId || acc.uid);
    const isSub = Boolean(o.subscribed) || (creatorId > 0 && creatorId !== acc.uid);
    const item = {
      platform: 'NETEASE',
      id,
      name: String(o.name || '网易云歌单'),
      creator: String(o?.creator?.nickname || ''),
      coverUrl: cover,
      trackCount: Math.max(0, Number(o.trackCount || 0)),
      subscribed: isSub,
    };
    if (isSub) subscribed.push(item);
    else created.push(item);
  }
  return { created, subscribed };
}

async function nePlaylistTracks(id) {
  const root = await neJson(`https://music.163.com/api/v6/playlist/detail?id=${id}&n=1000`);
  const p = root.playlist;
  if (!p) throw new Error('歌单不存在或无访问权限');
  const byId = new Map();
  for (const tr of p.tracks || []) {
    const t = readNeTrack(tr);
    if (t) byId.set(t.neteaseId, t);
  }
  const order = (p.trackIds || []).map((x) => Number(x?.id || 0)).filter(Boolean).slice(0, 1000);
  const missing = order.filter((sid) => !byId.has(sid));
  // 最多 3 批并行拉取详情，按歌单原顺序展示
  const batches = [];
  for (let i = 0; i < missing.length; i += 80) batches.push(missing.slice(i, i + 80));
  for (let i = 0; i < batches.length; i += 3) {
    const chunk = batches.slice(i, i + 3);
    await Promise.all(chunk.map(async (ids) => {
      try {
        const enc = encodeURIComponent(JSON.stringify(ids));
        const d = await neJson(`https://music.163.com/api/song/detail?ids=${enc}`);
        for (const s of d.songs || []) {
          const t = readNeTrack(s);
          if (t) byId.set(t.neteaseId, t);
        }
      } catch {}
    }));
  }
  const tracks = (order.length ? order : Array.from(byId.keys())).map((sid) => byId.get(sid)).filter(Boolean);
  let cover = String(p.coverImgUrl || '');
  if (cover.startsWith('http://')) cover = `https://${cover.slice(7)}`;
  return { name: String(p.name || '网易云歌单'), coverUrl: cover, declaredTotal: Number(p.trackCount || tracks.length), tracks };
}

async function neResolve(trackId, preferTier = 1) {
  const levels = preferTier >= 3
    ? [['hires', 'flac'], ['lossless', 'flac'], ['exhigh', 'mp3'], ['standard', 'mp3']]
    : preferTier === 2
      ? [['lossless', 'flac'], ['exhigh', 'mp3'], ['standard', 'mp3']]
      : [['exhigh', 'mp3'], ['standard', 'mp3']];
  let trialSeen = false;
  let lastErr = null;
  for (const [level, enc] of levels) {
    try {
      const ids = encodeURIComponent(JSON.stringify([Number(trackId)]));
      const root = await neJson(`https://music.163.com/api/song/enhance/player/url/v1?ids=${ids}&level=${level}&encodeType=${enc}`);
      const item = root?.data?.[0];
      let url = String(item?.url || '');
      if (!url) continue;
      if (item.freeTrialInfo !== null && item.freeTrialInfo !== undefined) { trialSeen = true; continue; }
      if (url.startsWith('http://')) url = `https://${url.slice(7)}`;
      if (!url.startsWith('https://')) continue;
      return {
        url,
        level: String(item.level || level),
        ext: String(item.type || enc).toLowerCase(),
        br: Number(item.br || 0),
        platform: 'NETEASE',
      };
    } catch (e) {
      lastErr = e;
    }
  }
  if (trialSeen) throw new Error('仅提供试听片段（需要登录或会员）');
  if (lastErr) throw lastErr;
  throw new Error('没有可用的完整音源（可能无版权或已下架）');
}

async function neLyrics(songId) {
  if (!songId) return { lrc: '', trans: '' };
  const key = `ne:${songId}`;
  if (lyricsMemCache.has(key)) return lyricsMemCache.get(key);
  try {
    const root = await neJson(`https://music.163.com/api/song/lyric?id=${songId}&lv=1&tv=1`);
    const out = {
      lrc: String(root?.lrc?.lyric || ''),
      trans: String(root?.tlyric?.lyric || ''),
    };
    lyricsMemCache.set(key, out);
    return out;
  } catch {
    return { lrc: '', trans: '' };
  }
}

function parseQqSongs(list) {
  const out = [];
  for (const o of list || []) {
    const mid = String(o?.mid || o?.songmid || '');
    const title = String(o?.title || o?.songname || o?.name || '');
    if (!mid || !title) continue;
    const artist = (o.singer || []).map((s) => s?.name || '').filter(Boolean).join(' / ');
    const alb = o.album || {};
    const albumName = String(alb.name || o.albumname || '');
    const albumMid = String(alb.mid || o.albummid || '');
    const coverUrl = albumMid ? `https://y.gtimg.cn/music/photo_new/T002R300x300M000${albumMid}.jpg` : '';
    const vip = Number(o?.pay?.pay_play ?? o?.pay?.payplay ?? 0) === 1;
    out.push({
      neteaseId: 0,
      qqMid: mid,
      origins: 8,
      title,
      artist,
      album: albumName,
      durationMs: Math.max(0, Number(o.interval || 0) * 1000),
      coverUrl,
      vipOnly: vip,
    });
  }
  return out;
}

async function qqSearch(keyword, limit = 18) {
  if (!keyword.trim()) return [];
  const cap = Math.max(1, Math.min(30, limit));
  const cookie = authState.qq?.cookie || '';
  const uin = Number(extractQqUin(cookie)) || 0;
  try {
    const payload = JSON.stringify({
      comm: { uin, format: 'json', ct: 19, cv: 1873 },
      req: { module: 'music.search.SearchCgiService', method: 'DoSearchForQQMusicDesktop', param: { query: keyword.trim(), page_num: 1, num_per_page: cap, search_type: 0 } },
    });
    const res = await httpsFetch('https://u.y.qq.com/cgi-bin/musicu.fcg', {
      method: 'POST',
      body: payload,
      cookie,
      cookieScope: 'qq',
      headers: { 'Content-Type': 'application/json;charset=UTF-8', Referer: 'https://y.qq.com/', Origin: 'https://y.qq.com' },
    });
    if (res.status === 200) {
      const root = JSON.parse(res.buffer.toString('utf8'));
      const list = root?.req?.data?.body?.song?.list || [];
      if (list.length) return parseQqSongs(list);
    }
  } catch {}
  try {
    const url = `https://c.y.qq.com/soso/fcgi-bin/client_search_cp?ct=24&qqmusic_ver=1298&format=json&outCharset=utf-8&p=1&n=${cap}&w=${encodeURIComponent(keyword.trim())}`;
    const res = await httpsFetch(url, { cookie, cookieScope: 'qq', headers: { Referer: 'https://y.qq.com/', Origin: 'https://y.qq.com' } });
    if (res.status === 200) {
      const root = JSON.parse(res.buffer.toString('utf8'));
      return parseQqSongs(root?.data?.song?.list || []);
    }
  } catch {}
  return [];
}

async function qqResolve(mid) {
  const cookie = authState.qq?.cookie || '';
  const uin = extractQqUin(cookie);
  const payload = JSON.stringify({
    comm: { uin, format: 'json', ct: 24, cv: 0 },
    req: { module: 'vkey.GetVkeyServer', method: 'CgiGetVkey', param: { guid: '0', songmid: [mid], songtype: [0], uin, loginflag: uin === '0' ? 0 : 1, platform: '20' } },
  });
  const res = await httpsFetch('https://u.y.qq.com/cgi-bin/musicu.fcg', {
    method: 'POST',
    body: payload,
    cookie,
    cookieScope: 'qq',
    headers: { 'Content-Type': 'application/json;charset=UTF-8', Referer: 'https://y.qq.com/', Origin: 'https://y.qq.com' },
  });
  if (res.status !== 200) throw new Error(`QQ 音乐接口返回 HTTP ${res.status}`);
  const data = JSON.parse(res.buffer.toString('utf8'))?.req?.data;
  const purl = String(data?.midurlinfo?.[0]?.purl || '');
  if (!purl) throw new Error('QQ 音乐未返回完整直链（受版权或会员限制）');
  let sip = String(data?.sip?.[0] || 'https://ws.stream.qqmusic.qq.com/');
  if (sip.startsWith('http://')) sip = `https://${sip.slice(7)}`;
  return { url: sip + purl, level: 'standard', ext: 'm4a', br: 128000, platform: 'QQ' };
}

async function qqUserPlaylists() {
  const cookie = authState.qq?.cookie || '';
  const uin = extractQqUin(cookie);
  if (!cookie || uin === '0') return [];
  const headers = { Referer: 'https://y.qq.com/', Origin: 'https://y.qq.com' };
  const opts = { cookie, cookieScope: 'qq', headers };
  const url = `https://c.y.qq.com/rsc/fcgi-bin/fcg_get_profile_homepage.fcg?cid=205360838&ct=20&userid=${encodeURIComponent(uin)}&reqfrom=1&reqtype=0&format=json`;
  const profile = httpsFetch(url, opts)
    .then((res) => JSON.parse(res.buffer.toString('utf8'))?.data).catch(() => null);
  const pages = [];
  const seen = new Set();
  for (let offset = 0; offset < 2000 && !isOffline() && authState.qq?.cookie === cookie; offset += 100) {
    try {
      const body = JSON.stringify({
        comm: { uin, format: 'json', ct: 24, cv: 0 },
        req: { module: 'music.musicasset.PlaylistBaseRead', method: 'GetPlaylistByUin', param: { uin, offset, size: 100, order: 1 } },
      });
      const res = await httpsFetch('https://u.y.qq.com/cgi-bin/musicu.fcg', {
        ...opts, method: 'POST', body, headers: { ...headers, 'Content-Type': 'application/json;charset=UTF-8' },
      });
      const data = JSON.parse(res.buffer.toString('utf8'))?.req?.data;
      if (!data) break;
      pages.push(data);
      const rows = data.v_playlist || data.list;
      if (!Array.isArray(rows) || rows.length < 100) break;
      const before = seen.size;
      rows.forEach((row) => seen.add(row?.tid || row?.dissid || row?.diss_id));
      if (seen.size === before) break;
    } catch { break; }
  }
  const lists = qqLists(await profile, pages);
  return !isOffline() && authState.qq?.cookie === cookie ? lists : [];
}

async function qqPlaylistTracks(id) {
  const cookie = authState.qq?.cookie || '';
  const url = `https://c.y.qq.com/qzone/fcg-bin/fcg_ucc_getcdinfo_byids_cp.fcg?type=1&json=1&utf8=1&onlysong=0&format=json&disstid=${id}`;
  const res = await httpsFetch(url, { cookie, cookieScope: 'qq', headers: { Referer: 'https://y.qq.com/', Origin: 'https://y.qq.com' } });
  if (res.status !== 200) throw new Error(`QQ 歌单返回 HTTP ${res.status}`);
  const root = JSON.parse(res.buffer.toString('utf8'));
  const cd = root?.cdlist?.[0];
  if (!cd) throw new Error('QQ 歌单不存在或受隐私限制');
  const tracks = parseQqSongs(cd.songlist || []);
  const cover = qqCover(cd) || tracks.find((t) => t.coverUrl)?.coverUrl || '';
  return { name: String(cd.dissname || 'QQ 歌单'), coverUrl: cover, declaredTotal: tracks.length, tracks };
}

// ─── 跨平台轻量匹配器（与 TrackMatcher.java 核心规则一致）──────────────
const VERSION_TAGS = ['live', '现场', 'cover', '翻唱', '伴奏', 'inst', 'instrumental', 'remix', 'acoustic', '不插电', 'demo', 'remaster', '重制', 'sped up', '变速', 'tv版'];
function normTitle(s) {
  return String(s || '').normalize('NFKC').toLowerCase()
    .replace(/[\(\[（【][^)\]）】]*(feat|ft\.|prod)[^)\]）】]*[\)\]）】]/gi, '')
    .replace(/\s+(feat|ft\.)\s+.+$/i, '')
    .replace(/[^\p{L}\p{N}]+/gu, ' ')
    .trim();
}
function versionSignature(s) {
  const low = String(s || '').toLowerCase();
  return VERSION_TAGS.filter((t) => low.includes(t)).sort().join('|');
}
function mergeSearch(neList, qqList) {
  const out = [];
  let mergedCount = 0;
  for (const n of neList) out.push({ ...n });
  for (const q of qqList) {
    const qKey = normTitle(q.title);
    const qVer = versionSignature(q.title);
    const match = out.find((x) => {
      if (x.qqMid) return false;
      if (normTitle(x.title) !== qKey) return false;
      if (versionSignature(x.title) !== qVer) return false;
      if (x.durationMs > 0 && q.durationMs > 0 && Math.abs(x.durationMs - q.durationMs) > 2500) return false;
      const xa = x.artist.toLowerCase().split(/[/,&×、]+/).map((s) => s.trim()).filter(Boolean);
      const qa = q.artist.toLowerCase().split(/[/,&×、]+/).map((s) => s.trim()).filter(Boolean);
      if (xa.length && qa.length && !xa.some((a) => qa.includes(a))) return false;
      return true;
    });
    if (match) {
      match.qqMid = q.qqMid;
      match.origins |= q.origins;
      if (!match.coverUrl && q.coverUrl) match.coverUrl = q.coverUrl;
      mergedCount++;
    } else {
      out.push({ ...q });
    }
  }
  return { tracks: out, mergedCount, neCount: neList.length, qqCount: qqList.length };
}

function cacheBaseName(neteaseId, qqMid) {
  if (Number(neteaseId) > 0) return `ne_${Number(neteaseId)}`;
  if (qqMid) return `qq_${String(qqMid).replace(/[^A-Za-z0-9_-]/g, '')}`;
  return '';
}

function findCachedFile(neteaseId, qqMid) {
  const base = cacheBaseName(neteaseId, qqMid);
  if (!base) return null;
  for (const ext of ['flac', 'mp3', 'm4a', 'wav', 'ogg']) {
    const p = path.join(CACHE_AUDIO_DIR, `${base}.${ext}`);
    if (fs.existsSync(p) && fs.statSync(p).size > 1024) return { path: p, ext };
  }
  return null;
}

function listCachedMeta() {
  const files = fs.existsSync(CACHE_AUDIO_DIR) ? fs.readdirSync(CACHE_AUDIO_DIR) : [];
  let total = 0;
  const items = [];
  for (const name of files) {
    const full = path.join(CACHE_AUDIO_DIR, name);
    try {
      const st = fs.statSync(full);
      if (!st.isFile()) continue;
      total += st.size;
      items.push({ name, size: st.size, mtime: st.mtimeMs });
    } catch {}
  }
  return { totalBytes: total, items };
}

function tempCoverBytes() {
  const files = fs.existsSync(COVERS_DIR) ? fs.readdirSync(COVERS_DIR) : [];
  let total = 0;
  for (const name of files) {
    try {
      const st = fs.statSync(path.join(COVERS_DIR, name));
      if (st.isFile()) total += st.size;
    } catch {}
  }
  return total;
}

// ─── HTTP Helpers ───────────────────────────────────────────────────
function readBody(req, limit = 8 * 1024 * 1024) {
  return new Promise((resolve, reject) => {
    const chunks = [];
    let len = 0;
    req.on('data', (c) => {
      len += c.length;
      if (len > limit) { req.destroy(new Error('请求体过大')); return; }
      chunks.push(c);
    });
    req.on('end', () => resolve(Buffer.concat(chunks)));
    req.on('error', reject);
  });
}

function sendJson(res, status, data) {
  const buf = Buffer.from(JSON.stringify(data), 'utf8');
  res.writeHead(status, {
    'Content-Type': 'application/json; charset=utf-8',
    'Content-Length': buf.length,
    'Cache-Control': 'no-store',
  });
  res.end(buf);
}

function serveFileWithRange(req, res, filePath, contentType) {
  if (!fs.existsSync(filePath)) { res.writeHead(404); res.end('Not found'); return; }
  const stat = fs.statSync(filePath);
  const total = stat.size;
  const range = req.headers.range;
  if (range) {
    const m = /^bytes=(\d*)-(\d*)$/.exec(range);
    if (!m) { res.writeHead(416); res.end(); return; }
    const start = m[1] ? Number(m[1]) : 0;
    const end = m[2] ? Math.min(total - 1, Number(m[2])) : total - 1;
    if (start > end || start >= total) { res.writeHead(416); res.end(); return; }
    res.writeHead(206, {
      'Content-Type': contentType,
      'Content-Length': end - start + 1,
      'Content-Range': `bytes ${start}-${end}/${total}`,
      'Accept-Ranges': 'bytes',
    });
    fs.createReadStream(filePath, { start, end }).pipe(res);
  } else {
    res.writeHead(200, {
      'Content-Type': contentType,
      'Content-Length': total,
      'Accept-Ranges': 'bytes',
    });
    fs.createReadStream(filePath).pipe(res);
  }
}

const MIME = {
  '.html': 'text/html; charset=utf-8',
  '.css': 'text/css; charset=utf-8',
  '.js': 'application/javascript; charset=utf-8',
  '.mjs': 'application/javascript; charset=utf-8',
  '.json': 'application/json; charset=utf-8',
  '.png': 'image/png',
  '.jpg': 'image/jpeg',
  '.jpeg': 'image/jpeg',
  '.svg': 'image/svg+xml',
  '.mp3': 'audio/mpeg',
  '.flac': 'audio/flac',
  '.m4a': 'audio/mp4',
  '.wav': 'audio/wav',
  '.ogg': 'audio/ogg',
};

function safeJoin(base, target) {
  const full = path.resolve(base, target);
  if (!full.startsWith(base + path.sep) && full !== base) return null;
  return full;
}

const server = http.createServer(async (req, res) => {
  try {
    const u = new URL(req.url || '/', `http://127.0.0.1`);
    const pathname = u.pathname;

    // 仅允许本地环回请求，写操作强制校验会话 CSRF Token
    if (req.method !== 'GET' && req.method !== 'HEAD') {
      if (req.headers['x-shangyin-token'] !== SESSION_TOKEN) {
        sendJson(res, 403, { error: '无效会话令牌' });
        return;
      }
    }

    if (pathname === '/api/health') {
      sendJson(res, 200, { ok: true, app: 'ShangyinMusic', version: '0.9.2-pc-preview', offline: isOffline() });
      return;
    }

    if (pathname === '/api/state' && req.method === 'GET') {
      sendJson(res, 200, {
        state: appState,
        auth: publicAuthStatus(),
        cacheBytes: tempCoverBytes(),
        offlineCache: listCachedMeta(),
        dataDir: DATA_ROOT,
      });
      return;
    }

    if (pathname === '/api/state' && req.method === 'POST') {
      const incoming = JSON.parse((await readBody(req)).toString('utf8'));
      if (incoming && typeof incoming === 'object') {
        if (Array.isArray(incoming.songs) && incoming.songs.length >= 4) appState.songs = incoming.songs;
        if (Array.isArray(incoming.deck)) appState.deck = incoming.deck;
        if (Array.isArray(incoming.queue)) appState.queue = incoming.queue;
        if (Array.isArray(incoming.history)) appState.history = incoming.history;
        if (Array.isArray(incoming.playlists)) appState.playlists = incoming.playlists;
        if (Array.isArray(incoming.favoriteAlbums)) appState.favoriteAlbums = incoming.favoriteAlbums;
        if (incoming.listeningSeconds && typeof incoming.listeningSeconds === 'object') appState.listeningSeconds = incoming.listeningSeconds;
        if (typeof incoming.current === 'number') appState.current = incoming.current;
        if (typeof incoming.resumeMs === 'number') appState.resumeMs = incoming.resumeMs;
        if (typeof incoming.mode === 'number') appState.mode = incoming.mode;
        if (typeof incoming.prefer === 'number') appState.prefer = incoming.prefer;
        if (typeof incoming.volume === 'number') appState.volume = incoming.volume;
        if (incoming.prefs) appState.prefs = { ...appState.prefs, ...incoming.prefs };
        if (incoming.sound) appState.sound = { ...appState.sound, ...incoming.sound };
        if (Array.isArray(incoming.downloadQueue)) appState.downloadQueue = incoming.downloadQueue;
        saveState();
      }
      sendJson(res, 200, { ok: true });
      return;
    }

    if (pathname === '/api/auth/status') {
      sendJson(res, 200, publicAuthStatus());
      return;
    }

    if (pathname === '/api/auth/save' && req.method === 'POST') {
      const { platform, cookie } = JSON.parse((await readBody(req)).toString('utf8'));
      if (platform === 'NETEASE') {
        const clean = normalizeNeteaseCookie(cookie);
        if (!clean) { sendJson(res, 400, { error: '请输入有效的网易云 Cookie' }); return; }
        let nick = ''; let verified = false; let errMsg = '';
        if (!isOffline()) {
          try {
            const acc = await neVerifyAccount(clean);
            if (acc) { nick = acc.nickname; verified = true; }
          } catch (e) { errMsg = e.message; }
        }
        authState.netease = { cookie: clean, nickname: nick, verified };
        saveAuth();
        sendJson(res, 200, { ok: true, auth: publicAuthStatus(), warning: errMsg });
        return;
      }
      if (platform === 'QQ') {
        const clean = normalizeQqCookie(cookie);
        if (!clean) { sendJson(res, 400, { error: '请输入有效的 QQ 音乐 Cookie' }); return; }
        const uin = extractQqUin(clean);
        authState.qq = { cookie: clean, nickname: uin !== '0' ? `QQ ${uin}` : '', verified: uin !== '0' };
        saveAuth();
        sendJson(res, 200, { ok: true, auth: publicAuthStatus() });
        return;
      }
      sendJson(res, 400, { error: '未知平台' });
      return;
    }

    if (pathname === '/api/auth/clear' && req.method === 'POST') {
      const { platform } = JSON.parse((await readBody(req)).toString('utf8'));
      if (platform === 'NETEASE') authState.netease = { cookie: '', nickname: '', verified: false };
      if (platform === 'QQ') authState.qq = { cookie: '', nickname: '', verified: false };
      saveAuth();
      sendJson(res, 200, { ok: true, auth: publicAuthStatus() });
      return;
    }

    if (pathname === '/api/auth/qr/start' && req.method === 'POST') {
      if (isOffline()) { sendJson(res, 403, { error: '仅本地离线模式下无法扫码登录' }); return; }
      pruneQrSessions();
      const { provider } = JSON.parse((await readBody(req)).toString('utf8'));
      const sessionId = crypto.randomBytes(18).toString('hex');

      if (provider === 'netease') {
        const r = await httpsFetchOnce('https://music.163.com/api/login/qrcode/unikey?type=1', {
          method: 'POST',
          body: 'type=1',
          headers: { Referer: 'https://music.163.com/', 'Content-Type': 'application/x-www-form-urlencoded' },
        });
        const j = JSON.parse(r.buffer.toString('utf8'));
        if (!j.unikey) { sendJson(res, 502, { error: '网易云未返回二维码凭证' }); return; }
        qrSessions.set(sessionId, { provider: 'netease', key: j.unikey, createdAt: Date.now() });
        sendJson(res, 200, {
          sessionId,
          provider: 'netease',
          qrUrl: `https://music.163.com/login?codekey=${j.unikey}`,
          hint: '请打开手机网易云音乐 App 扫一扫确认登录',
        });
        return;
      }

      if (provider === 'qq') {
        const r = await httpsFetchOnce(`https://ssl.ptlogin2.qq.com/ptqrshow?appid=716027609&e=2&l=M&s=3&d=72&v=4&t=${Math.random()}&daid=383&pt_3rd_aid=100497308`, {
          headers: { Referer: 'https://xui.ptlogin2.qq.com/' },
        });
        const qrsig = parseSetCookies(r.headers).get('qrsig') || '';
        if (!qrsig || r.buffer.length < 100) { sendJson(res, 502, { error: 'QQ 登录服务未返回有效二维码' }); return; }
        qrSessions.set(sessionId, { provider: 'qq', qrsig, createdAt: Date.now() });
        sendJson(res, 200, {
          sessionId,
          provider: 'qq',
          qrDataUrl: `data:image/png;base64,${r.buffer.toString('base64')}`,
          hint: '请打开手机 QQ 扫一扫并确认授权 QQ 音乐',
        });
        return;
      }

      if (provider === 'wx') {
        const wxPage = 'https://open.weixin.qq.com/connect/qrconnect?appid=wx48db31d50e334801&redirect_uri=https%3A%2F%2Fy.qq.com%2Fportal%2Fwx_redirect.html%3Flogin_type%3D2%26surl%3Dhttps%3A%2F%2Fy.qq.com%2F&response_type=code&scope=snsapi_login&state=STATE&href=https%3A%2F%2Fy.qq.com%2Fmediastyle%2Fmusic_v17%2Fsrc%2Fcss%2Fpopup_wechat.css';
        const r = await httpsFetchOnce(wxPage);
        const m = r.buffer.toString('utf8').match(/\/connect\/qrcode\/([A-Za-z0-9_-]+)/);
        if (!m?.[1]) { sendJson(res, 502, { error: '微信登录页未返回二维码标识' }); return; }
        const img = await httpsFetchOnce(`https://open.weixin.qq.com/connect/qrcode/${m[1]}`);
        const ct = String(img.headers['content-type'] || 'image/jpeg').split(';')[0];
        qrSessions.set(sessionId, { provider: 'wx', uuid: m[1], last: '', createdAt: Date.now() });
        sendJson(res, 200, {
          sessionId,
          provider: 'wx',
          qrDataUrl: `data:${ct};base64,${img.buffer.toString('base64')}`,
          hint: '请打开手机微信扫一扫并确认登录 QQ 音乐',
        });
        return;
      }

      sendJson(res, 400, { error: '未知扫码平台' });
      return;
    }

    if (pathname === '/api/auth/qr/poll') {
      pruneQrSessions();
      const sessionId = String(u.searchParams.get('sessionId') || '');
      const sess = qrSessions.get(sessionId);
      if (!sess) { sendJson(res, 200, { status: 'expired', message: '二维码已过期，请刷新' }); return; }

      if (sess.provider === 'netease') {
        const r = await httpsFetchOnce(`https://music.163.com/api/login/qrcode/client/login?key=${encodeURIComponent(sess.key)}&type=1`, {
          method: 'POST',
          body: `key=${encodeURIComponent(sess.key)}&type=1`,
          headers: { Referer: 'https://music.163.com/', 'Content-Type': 'application/x-www-form-urlencoded' },
        });
        const j = JSON.parse(r.buffer.toString('utf8'));
        const code = Number(j.code || 0);
        if (code === 801) { sendJson(res, 200, { status: 'waiting', message: '等待手机扫码…' }); return; }
        if (code === 802) { sendJson(res, 200, { status: 'scanned', message: '已扫码，请在手机网易云点「确认登录」' }); return; }
        if (code === 800) { qrSessions.delete(sessionId); sendJson(res, 200, { status: 'expired', message: '二维码已失效，请重新生成' }); return; }
        if (code === 803) {
          qrSessions.delete(sessionId);
          const jar = parseSetCookies(r.headers);
          let cookie = jarToString(jar);
          if (!cookie && j.cookie) cookie = normalizeNeteaseCookie(j.cookie);
          if (!cookie) { sendJson(res, 200, { status: 'error', message: '未获取到登录 Cookie，请重试' }); return; }
          let nick = ''; let verified = false;
          try {
            const acc = await neVerifyAccount(cookie);
            if (acc) { nick = acc.nickname; verified = true; }
          } catch {}
          authState.netease = { cookie, nickname: nick, verified };
          saveAuth();
          sendJson(res, 200, { status: 'ok', message: nick ? `欢迎回来，${nick}` : '网易云登录成功', auth: publicAuthStatus() });
          return;
        }
        sendJson(res, 200, { status: 'waiting', message: j.message || '等待扫码…' });
        return;
      }

      if (sess.provider === 'qq') {
        const ptqrtoken = hash33(sess.qrsig);
        const chkUrl = `https://ssl.ptlogin2.qq.com/ptqrlogin?u1=${encodeURIComponent('https://graph.qq.com/oauth2.0/login_jump')}&ptqrtoken=${ptqrtoken}&ptredirect=0&h=1&t=1&g=1&from_ui=1&ptlang=2052&action=0-0-${Date.now()}&js_ver=20102616&js_type=1&pt_uistyle=40&aid=716027609&daid=383&pt_3rd_aid=100497308&`;
        const r = await httpsFetchOnce(chkUrl, {
          headers: { Cookie: `qrsig=${sess.qrsig}`, Referer: 'https://xui.ptlogin2.qq.com/' },
        });
        const txt = r.buffer.toString('utf8');
        const m = txt.match(/ptuiCB\('([^']*)','([^']*)','([^']*)','([^']*)','([^']*)',\s*'([^']*)'\)/);
        if (!m) { sendJson(res, 200, { status: 'waiting', message: '等待手机扫码…' }); return; }
        const [, code, , jumpUrl, , msg, nick] = m;
        if (code === '66') { sendJson(res, 200, { status: 'waiting', message: '等待手机 QQ 扫码…' }); return; }
        if (code === '67') { sendJson(res, 200, { status: 'scanned', message: '已扫码，请在手机 QQ 点击确认' }); return; }
        if (code === '65') { qrSessions.delete(sessionId); sendJson(res, 200, { status: 'expired', message: '二维码已失效，请刷新' }); return; }
        if (code === '0' && jumpUrl) {
          qrSessions.delete(sessionId);
          try {
            const done = await finishQqPtLogin(jumpUrl, nick);
            authState.qq = { cookie: done.cookie, nickname: done.nickname, verified: true };
            saveAuth();
            sendJson(res, 200, { status: 'ok', message: `QQ 音乐已绑定 · ${done.nickname}`, auth: publicAuthStatus() });
          } catch (e) {
            sendJson(res, 200, { status: 'error', message: e.message });
          }
          return;
        }
        sendJson(res, 200, { status: 'waiting', message: msg || '等待扫码…' });
        return;
      }

      if (sess.provider === 'wx') {
        const lpUrl = `https://lp.open.weixin.qq.com/connect/l/qrconnect?uuid=${encodeURIComponent(sess.uuid)}${sess.last ? `&last=${sess.last}` : ''}&_=${Date.now()}`;
        let r;
        try {
          r = await httpsFetchOnce(lpUrl, { timeout: 28000 });
        } catch {
          sendJson(res, 200, { status: 'waiting', message: '等待手机微信扫码…' });
          return;
        }
        const txt = r.buffer.toString('utf8');
        const errCode = Number((txt.match(/wx_errcode\s*=\s*(\d+)/) || [])[1] || 0);
        const wxCode = (txt.match(/wx_code\s*=\s*'([^']*)'/) || [])[1] || '';
        if (errCode === 408) { sendJson(res, 200, { status: 'waiting', message: '等待手机微信扫码…' }); return; }
        if (errCode === 404) { sess.last = '404'; sendJson(res, 200, { status: 'scanned', message: '已扫码，请在手机微信点「允许登录」' }); return; }
        if (errCode === 402 || errCode === 403) { qrSessions.delete(sessionId); sendJson(res, 200, { status: 'expired', message: errCode === 403 ? '已取消授权，请重新扫码' : '二维码已过期，请刷新' }); return; }
        if (errCode === 405 && wxCode) {
          qrSessions.delete(sessionId);
          try {
            const done = await qqExchangeCode(wxCode, 'wx48db31d50e334801', 1);
            if (!done) throw new Error('微信授权成功，但未换取到 QQ 音乐登录态');
            authState.qq = { cookie: done.cookie, nickname: done.nickname, verified: true };
            saveAuth();
            sendJson(res, 200, { status: 'ok', message: `QQ 音乐已绑定 · ${done.nickname}`, auth: publicAuthStatus() });
          } catch (e) {
            sendJson(res, 200, { status: 'error', message: e.message });
          }
          return;
        }
        sendJson(res, 200, { status: 'waiting', message: '等待手机微信扫码…' });
        return;
      }

      sendJson(res, 200, { status: 'error', message: '未知登录方式' });
      return;
    }

    if (pathname === '/api/search') {
      if (isOffline()) { sendJson(res, 200, { tracks: [], mergedCount: 0, neCount: 0, qqCount: 0, offline: true }); return; }
      const q = String(u.searchParams.get('q') || '').trim();
      if (!q) { sendJson(res, 200, { tracks: [], mergedCount: 0, neCount: 0, qqCount: 0 }); return; }
      const [neRes, qqRes] = await Promise.allSettled([neSearch(q, 20), qqSearch(q, 20)]);
      const neList = neRes.status === 'fulfilled' ? neRes.value : [];
      const qqList = qqRes.status === 'fulfilled' ? qqRes.value : [];
      sendJson(res, 200, {
        ...mergeSearch(neList, qqList),
        neError: neRes.status === 'rejected' ? neRes.reason?.message : '',
        qqError: qqRes.status === 'rejected' ? qqRes.reason?.message : '',
      });
      return;
    }

    if (pathname === '/api/playlists/remote') {
      if (isOffline()) { sendJson(res, 200, { neteaseCreated: [], neteaseSubscribed: [], qqPlaylists: [], offline: true }); return; }
      const [neRes, qqRes] = await Promise.allSettled([neUserPlaylists(), qqUserPlaylists()]);
      sendJson(res, 200, {
        neteaseCreated: neRes.status === 'fulfilled' ? neRes.value.created : [],
        neteaseSubscribed: neRes.status === 'fulfilled' ? neRes.value.subscribed : [],
        qqPlaylists: qqRes.status === 'fulfilled' ? qqRes.value : [],
        error: neRes.status === 'rejected' ? neRes.reason?.message : '',
      });
      return;
    }

    if (pathname === '/api/playlists/remote/tracks') {
      if (isOffline()) { sendJson(res, 403, { error: '仅本地离线模式已开启' }); return; }
      const platform = String(u.searchParams.get('platform') || '').toUpperCase();
      const id = Number(u.searchParams.get('id') || 0);
      if (!id) { sendJson(res, 400, { error: '无效歌单 ID' }); return; }
      const data = platform === 'QQ' ? await qqPlaylistTracks(id) : await nePlaylistTracks(id);
      sendJson(res, 200, data);
      return;
    }

    if (pathname === '/api/playlist/link' && req.method === 'POST') {
      if (isOffline()) { sendJson(res, 403, { error: '仅本地离线模式已开启' }); return; }
      const { link } = JSON.parse((await readBody(req)).toString('utf8'));
      const text = String(link || '').trim();
      const isQq = /y\.qq\.com/i.test(text);
      const m = text.match(isQq ? /(?:\/playlist\/|playlist[?&]id=|[?&]disstid=|[?&]id=)(\d{5,})/i : /(?:[?&]id=|\/playlist\/)(\d{4,})/i)
        || text.match(/^(\d{4,})$/);
      if (!m) { sendJson(res, 400, { error: '未识别到有效的网易云或 QQ 音乐歌单 ID' }); return; }
      const id = Number(m[1]);
      const data = isQq ? await qqPlaylistTracks(id) : await nePlaylistTracks(id);
      sendJson(res, 200, { platform: isQq ? 'QQ' : 'NETEASE', id, ...data });
      return;
    }

    if (pathname === '/api/lyrics') {
      const neId = Number(u.searchParams.get('neteaseId') || 0);
      if (isOffline() || !neId) { sendJson(res, 200, { lrc: '', trans: '' }); return; }
      sendJson(res, 200, await neLyrics(neId));
      return;
    }

    if (pathname === '/api/cover') {
      const rawUrl = String(u.searchParams.get('url') || '').trim();
      const big = u.searchParams.get('big') === '1';
      if (!rawUrl) { res.writeHead(404); res.end(); return; }
      let norm = rawUrl.startsWith('http://') ? `https://${rawUrl.slice(7)}` : rawUrl;
      let parsed;
      try { parsed = new URL(norm); } catch { res.writeHead(400); res.end(); return; }
      if (parsed.protocol !== 'https:' || !isAllowedImageHost(parsed.hostname)) {
        res.writeHead(403); res.end(); return;
      }
      if (parsed.hostname.includes('music.126.net') && !norm.includes('param=')) {
        norm += (norm.includes('?') ? '&' : '?') + `param=${big ? 640 : 280}y${big ? 640 : 280}`;
      }
      const key = crypto.createHash('sha256').update(norm).digest('hex').slice(0, 32);
      const cached = path.join(COVERS_DIR, `${key}.img`);
      if (fs.existsSync(cached)) {
        res.writeHead(200, { 'Content-Type': 'image/jpeg', 'Cache-Control': 'public, max-age=86400' });
        fs.createReadStream(cached).pipe(res);
        return;
      }
      if (isOffline()) { res.writeHead(404); res.end(); return; }
      const imgRes = await httpsFetch(norm, {
        maxBytes: 4 * 1024 * 1024,
        accept: 'image/*,*/*;q=0.8',
        headers: { Referer: !parsed.hostname.endsWith('music.126.net') ? 'https://y.qq.com/' : 'https://music.163.com/' },
      });
      if (imgRes.status !== 200 || imgRes.buffer.length < 64) { res.writeHead(404); res.end(); return; }
      try { fs.writeFileSync(cached, imgRes.buffer); } catch {}
      res.writeHead(200, {
        'Content-Type': imgRes.headers['content-type'] || 'image/jpeg',
        'Cache-Control': 'public, max-age=86400',
      });
      res.end(imgRes.buffer);
      return;
    }

    if (pathname === '/api/stream/meta') {
      const neId = Number(u.searchParams.get('neteaseId') || 0);
      const qqMid = String(u.searchParams.get('qqMid') || '');
      const offlineHit = findCachedFile(neId, qqMid);
      if (offlineHit) {
        sendJson(res, 200, { source: '本地缓存', tier: offlineHit.ext.toUpperCase(), cached: true });
        return;
      }
      const key = `${neId}:${qqMid}`;
      const hit = streamMetaCache.get(key);
      sendJson(res, 200, hit || { source: '', tier: '', cached: false });
      return;
    }

    if (pathname === '/api/stream') {
      const neId = Number(u.searchParams.get('neteaseId') || 0);
      const qqMid = String(u.searchParams.get('qqMid') || '');
      const prefer = Number(u.searchParams.get('prefer') || appState.prefer || 1);
      const policy = Number(u.searchParams.get('sourceOrder') ?? appState.prefs?.globalSourceOrder ?? 0);

      // 优先命中本地已缓存的离线音频（即使离线模式也立即可播）
      const offlineHit = findCachedFile(neId, qqMid);
      if (offlineHit) {
        streamMetaCache.set(`${neId}:${qqMid}`, { source: '本地缓存', tier: offlineHit.ext.toUpperCase(), cached: true });
        res.setHeader('X-Flow-Source', encodeURIComponent('本地缓存'));
        res.setHeader('X-Flow-Tier', offlineHit.ext.toUpperCase());
        serveFileWithRange(req, res, offlineHit.path, MIME[`.${offlineHit.ext}`] || 'audio/mpeg');
        return;
      }
      if (policy === 3) { sendJson(res, 403, { error: '当前为仅本地离线模式' }); return; }

      const order = policy === 2 ? ['QQ', 'NE'] : ['NE', 'QQ'];
      let resolved = null;
      const errors = [];
      for (const p of order) {
        try {
          if (p === 'NE' && neId > 0) { resolved = await neResolve(neId, prefer); break; }
          if (p === 'QQ' && qqMid) { resolved = await qqResolve(qqMid); break; }
        } catch (e) {
          errors.push(`${p === 'NE' ? '网易云' : 'QQ音乐'}：${e.message}`);
        }
      }
      if (!resolved) {
        sendJson(res, 404, { error: errors.join('；') || '暂无可用音源' });
        return;
      }

      const sourceLabel = resolved.platform === 'QQ' ? 'QQ音乐在线' : '网易云在线';
      const tierLabel = `${resolved.ext.toUpperCase()}${resolved.br ? ` · ${Math.round(resolved.br / 1000)} kbps` : ''}`;
      streamMetaCache.set(`${neId}:${qqMid}`, { source: sourceLabel, tier: tierLabel, cached: false, br: resolved.br || 0, level: resolved.level || '' });

      const upstreamHeaders = {
        Referer: resolved.platform === 'QQ' ? 'https://y.qq.com/' : 'https://music.163.com/',
        Accept: 'audio/*,*/*;q=0.8',
      };
      if (req.headers.range) upstreamHeaders.Range = req.headers.range;
      // 严禁向音频 CDN 发送账号 Cookie
      const up = await httpsFetch(resolved.url, { stream: true, headers: upstreamHeaders });
      const outHeaders = {
        'Content-Type': up.headers['content-type'] || MIME[`.${resolved.ext}`] || 'audio/mpeg',
        'Accept-Ranges': 'bytes',
        'X-Flow-Source': encodeURIComponent(sourceLabel),
        'X-Flow-Tier': encodeURIComponent(tierLabel),
      };
      if (up.headers['content-length']) outHeaders['Content-Length'] = up.headers['content-length'];
      if (up.headers['content-range']) outHeaders['Content-Range'] = up.headers['content-range'];
      res.writeHead(up.status, outHeaders);
      up.stream.on('error', () => { try { res.destroy(); } catch {} });
      up.stream.pipe(res);
      req.on('close', () => up.stream.destroy());
      return;
    }

    if (pathname === '/api/cache/track' && req.method === 'POST') {
      if (isOffline()) { sendJson(res, 403, { error: '当前为仅本地离线模式' }); return; }
      const { neteaseId, qqMid, prefer } = JSON.parse((await readBody(req)).toString('utf8'));
      const base = cacheBaseName(neteaseId, qqMid);
      if (!base) { sendJson(res, 400, { error: '该歌曲无可缓存的在线编号' }); return; }
      const existing = findCachedFile(neteaseId, qqMid);
      if (existing) { sendJson(res, 200, { ok: true, already: true, ext: existing.ext, size: fs.statSync(existing.path).size }); return; }

      let resolved = null;
      if (Number(neteaseId) > 0) {
        try { resolved = await neResolve(Number(neteaseId), Number(prefer || appState.prefer || 1)); } catch {}
      }
      if (!resolved && qqMid) {
        resolved = await qqResolve(String(qqMid));
      }
      if (!resolved) { sendJson(res, 404, { error: '暂无可缓存的完整直链' }); return; }
      const up = await httpsFetch(resolved.url, {
        maxBytes: 240 * 1024 * 1024,
        accept: 'audio/*,*/*;q=0.8',
        headers: { Referer: resolved.platform === 'QQ' ? 'https://y.qq.com/' : 'https://music.163.com/' },
      });
      if (up.status !== 200 && up.status !== 206) { sendJson(res, 502, { error: `音频下载失败 HTTP ${up.status}` }); return; }
      const ext = resolved.ext || 'mp3';
      const dest = path.join(CACHE_AUDIO_DIR, `${base}.${ext}`);
      const part = `${dest}.part`;
      fs.writeFileSync(part, up.buffer);
      fs.renameSync(part, dest);
      sendJson(res, 200, { ok: true, ext, size: up.buffer.length, level: resolved.level });
      return;
    }

    if (pathname === '/api/cache/track' && req.method === 'DELETE') {
      const { neteaseId, qqMid } = JSON.parse((await readBody(req)).toString('utf8'));
      const hit = findCachedFile(neteaseId, qqMid);
      if (hit) fs.unlinkSync(hit.path);
      sendJson(res, 200, { ok: true, removed: Boolean(hit) });
      return;
    }

    if (pathname === '/api/cache/clear-temp' && req.method === 'POST') {
      let count = 0;
      for (const name of fs.readdirSync(COVERS_DIR)) {
        try { fs.unlinkSync(path.join(COVERS_DIR, name)); count++; } catch {}
      }
      sendJson(res, 200, { ok: true, count });
      return;
    }

    if (pathname === '/api/local/upload' && req.method === 'POST') {
      const rawName = decodeURIComponent(String(req.headers['x-file-name'] || 'track.mp3'));
      const safeBase = rawName.replace(/[\\/:*?"<>|]/g, '_').slice(0, 120);
      const ext = path.extname(safeBase).toLowerCase();
      if (!['.mp3', '.flac', '.m4a', '.wav', '.ogg'].includes(ext)) {
        sendJson(res, 400, { error: '仅支持 MP3 / FLAC / M4A / WAV / OGG 本地音频' });
        return;
      }
      const buf = await readBody(req, 200 * 1024 * 1024);
      const id = crypto.createHash('sha1').update(safeBase + buf.length).digest('hex').slice(0, 12);
      const stored = `${id}_${safeBase}`;
      fs.writeFileSync(path.join(LOCAL_AUDIO_DIR, stored), buf);
      sendJson(res, 200, { ok: true, uri: `/local/${encodeURIComponent(stored)}`, name: path.basename(safeBase, ext), ext: ext.slice(1), size: buf.length });
      return;
    }

    if (pathname.startsWith('/local/')) {
      const fileName = decodeURIComponent(pathname.slice('/local/'.length));
      const full = safeJoin(LOCAL_AUDIO_DIR, fileName);
      if (!full) { res.writeHead(403); res.end(); return; }
      serveFileWithRange(req, res, full, MIME[path.extname(full).toLowerCase()] || 'audio/mpeg');
      return;
    }

    if (pathname === '/api/export/device' && req.method === 'POST') {
      const { targetDir, files } = JSON.parse((await readBody(req)).toString('utf8'));
      const dir = String(targetDir || '').trim();
      if (!dir || !fs.existsSync(dir) || !fs.statSync(dir).isDirectory()) {
        sendJson(res, 400, { error: '目标文件夹不存在，请检查 U 盘 / 随身听路径' });
        return;
      }
      let copied = 0; let skipped = 0; const failed = [];
      for (let i = 0; i < (files || []).length; i++) {
        const item = files[i];
        if (!item?.uri?.startsWith('/local/')) { skipped++; continue; }
        const srcName = decodeURIComponent(item.uri.slice('/local/'.length));
        const src = safeJoin(LOCAL_AUDIO_DIR, srcName);
        if (!src || !fs.existsSync(src) || path.extname(src).toLowerCase() !== '.mp3') { skipped++; continue; }
        const base = `${String(i + 1).padStart(4, '0')} ${(item.artist ? `${item.artist} - ` : '') + item.name}`.replace(/[\\/:*?"<>|]/g, '_').slice(0, 80);
        const dest = path.join(dir, `${base}.mp3`);
        if (fs.existsSync(dest)) { skipped++; continue; }
        try { fs.copyFileSync(src, dest); copied++; } catch (e) { failed.push(`${item.name}: ${e.message}`); }
      }
      sendJson(res, 200, { ok: true, copied, skipped, failed });
      return;
    }

    if (pathname === '/api/backup/export') {
      // 与 Android Backup.java 完全兼容的 schema: 1 格式
      const backup = {
        app: 'ShangyinMusic',
        schema: 1,
        exportedAt: Date.now(),
        prefer: appState.prefer,
        mode: appState.mode,
        songs: appState.songs.map((s, idx) => ({
          key: String(idx),
          demo: Boolean(s.origins & 1),
          name: s.name,
          artist: s.artist || '',
          album: s.album || '',
          duration: s.duration || 0,
          origins: s.origins || 0,
          liked: Boolean(s.liked),
          preferredSource: s.preferredSource || 0,
          ...(s.neteaseId > 0 ? { neteaseId: s.neteaseId } : {}),
          ...(s.qqMid ? { qqMid: s.qqMid } : {}),
          ...(s.coverUrl ? { coverUrl: s.coverUrl } : {}),
        })),
        playlists: appState.playlists.map((p) => ({
          id: p.id,
          name: p.name,
          createdAt: p.createdAt,
          refs: (p.songIds || []).map((id) => String(id)),
        })),
      };
      sendJson(res, 200, backup);
      return;
    }

    if (pathname === '/api/backup/import' && req.method === 'POST') {
      const root = JSON.parse((await readBody(req)).toString('utf8'));
      if (!root || !Array.isArray(root.songs)) { sendJson(res, 400, { error: '无效的备份 JSON' }); return; }
      let songsAdded = 0; let likesMerged = 0; let playlistsMerged = 0;
      const keyMap = new Map();
      root.songs.forEach((o, idx) => {
        const key = String(o.key ?? idx);
        if (o.demo && idx < 4) {
          if (o.liked && !appState.songs[idx].liked) { appState.songs[idx].liked = true; likesMerged++; }
          keyMap.set(key, idx);
          return;
        }
        const existingIdx = appState.songs.findIndex((s) =>
          (o.neteaseId > 0 && s.neteaseId === o.neteaseId) ||
          (o.qqMid && s.qqMid === o.qqMid) ||
          (normTitle(s.name) === normTitle(o.name) && s.artist === (o.artist || ''))
        );
        if (existingIdx >= 0) {
          const t = appState.songs[existingIdx];
          if (o.liked && !t.liked) { t.liked = true; likesMerged++; }
          if (!t.coverUrl && o.coverUrl) t.coverUrl = o.coverUrl;
          if (!t.neteaseId && o.neteaseId) t.neteaseId = o.neteaseId;
          if (!t.qqMid && o.qqMid) t.qqMid = o.qqMid;
          keyMap.set(key, existingIdx);
        } else {
          const next = appState.songs.length;
          appState.songs.push({
            uid: crypto.randomUUID(),
            name: o.name || '未命名',
            artist: o.artist || '',
            album: o.album || '',
            duration: Number(o.duration || 0),
            art: -1 - next,
            origins: Number(o.origins || 0) & ~1,
            liked: Boolean(o.liked),
            files: [],
            neteaseId: Number(o.neteaseId || 0),
            qqMid: o.qqMid || '',
            coverUrl: o.coverUrl || '',
            preferredSource: Number(o.preferredSource || 0),
            lyricUri: '',
          });
          keyMap.set(key, next);
          songsAdded++;
        }
      });
      for (const p of root.playlists || []) {
        let target = appState.playlists.find((x) => x.id === p.id);
        if (!target) {
          target = { id: p.id || crypto.randomUUID(), name: p.name || '导入歌单', createdAt: p.createdAt || Date.now(), songIds: [] };
          appState.playlists.push(target);
          playlistsMerged++;
        }
        for (const r of p.refs || []) {
          const mapped = keyMap.get(String(r));
          if (mapped !== undefined && !target.songIds.includes(mapped)) target.songIds.push(mapped);
        }
      }
      saveState();
      sendJson(res, 200, { ok: true, summary: `新增条目 ${songsAdded} · 合并收藏 ${likesMerged} · 合并歌单 ${playlistsMerged}` });
      return;
    }

    if (pathname.startsWith('/assets/')) {
      const target = pathname.slice('/assets/'.length);
      if (target === 'app-icon.png' && fs.existsSync(APP_ICON)) {
        serveFileWithRange(req, res, APP_ICON, 'image/png');
        return;
      }
      const full = safeJoin(ASSETS_DIR, target);
      if (!full) { res.writeHead(403); res.end(); return; }
      serveFileWithRange(req, res, full, MIME[path.extname(full).toLowerCase()] || 'application/octet-stream');
      return;
    }

    // 静态页面与 CSRF 令牌注入
    if (pathname === '/' || pathname === '/index.html') {
      const html = fs.readFileSync(path.join(PUBLIC_DIR, 'index.html'), 'utf8')
        .replace('__SHANGYIN_TOKEN__', SESSION_TOKEN);
      res.writeHead(200, {
        'Content-Type': 'text/html; charset=utf-8',
        'Cache-Control': 'no-store',
        'Content-Security-Policy': "default-src 'self'; img-src 'self' data: blob:; media-src 'self' blob:; style-src 'self' 'unsafe-inline'; script-src 'self'; connect-src 'self'",
      });
      res.end(html);
      return;
    }

    const staticPath = safeJoin(PUBLIC_DIR, pathname.slice(1));
    if (staticPath && fs.existsSync(staticPath) && fs.statSync(staticPath).isFile()) {
      serveFileWithRange(req, res, staticPath, MIME[path.extname(staticPath).toLowerCase()] || 'application/octet-stream');
      return;
    }

    res.writeHead(404);
    res.end('Not found');
  } catch (err) {
    sendJson(res, 500, { error: err?.message || '内部服务错误' });
  }
});

server.listen(DEFAULT_PORT, '127.0.0.1', () => {
  const addr = server.address();
  const url = `http://127.0.0.1:${addr.port}/`;
  console.log(`SHANGYIN_URL=${url}`);
  console.log(`ShangyinMusic Desktop server running at ${url}`);
  console.log(`Data directory: ${DATA_ROOT}`);
});
server.on('error', (err) => {
  if (err.code === 'EADDRINUSE' && DEFAULT_PORT !== 0) {
    server.listen(0, '127.0.0.1');
  } else {
    console.error(err);
    process.exit(1);
  }
});
