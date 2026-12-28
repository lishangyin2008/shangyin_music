// 与 Android studio.flow.Lyrics 对齐的 LRC / 双语 / 逐字时间解析与引导词

const TAG_TIME = /\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]/g;
const TAG_OFFSET = /\[offset:\s*([+-]?\d+)\s*]/i;
const TAG_WORD = /<(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?>/g;

function fracToMs(frac) {
  if (!frac) return 0;
  if (frac.length === 1) return Number(frac) * 100;
  if (frac.length === 2) return Number(frac) * 10;
  return Number(frac.slice(0, 3));
}

function parseStamp(min, sec, frac) {
  return Number(min) * 60000 + Number(sec) * 1000 + fracToMs(frac);
}

function parseWords(text, fallbackStart) {
  const words = [];
  TAG_WORD.lastIndex = 0;
  const matches = [];
  let m;
  while ((m = TAG_WORD.exec(text)) !== null) {
    matches.push({ index: m.index, end: m.index + m[0].length, timeMs: parseStamp(m[1], m[2], m[3]) });
  }
  if (!matches.length) return { clean: text, words: null };

  let clean = '';
  for (let i = 0; i < matches.length; i++) {
    const cur = matches[i];
    const nextStart = i + 1 < matches.length ? matches[i + 1].index : text.length;
    const chunk = text.slice(cur.end, nextStart);
    if (i === 0 && cur.index > 0) {
      const lead = text.slice(0, cur.index);
      if (lead) {
        words.push({ timeMs: fallbackStart, text: lead });
        clean += lead;
      }
    }
    if (chunk) {
      words.push({ timeMs: cur.timeMs, text: chunk });
      clean += chunk;
    }
  }
  return { clean: clean.trim(), words: words.length ? words : null };
}

export function guideLyrics(art = 0) {
  const sets = [
    ['海风来信', '先听远处的声音', '潮水慢慢靠岸', '留一点空白给风', '让思绪漂远一点', '再回到这片海', '听最后一层余韵'],
    ['红色时差', '把城市留在窗外', '留意低频的起伏', '跟着拍子呼吸', '街灯从身旁掠过', '听见远处的回声', '夜色又安静下来'],
    ['去山野', '放慢脚步', '把耳朵交给山谷', '听轻重之间的变化', '等云影走过', '分辨远近的层次', '在山风里停一停'],
    ['月落之前', '把灯调暗一点', '听声音缓缓铺开', '在空隙里呼吸', '让时间慢下来', '月光落在窗边', '听它慢慢消散'],
  ];
  const idx = ((art % 4) + 4) % 4;
  return {
    synced: true,
    isGuide: true,
    lines: sets[idx].map((text, n) => ({ timeMs: n * 4500, text, trans: '', words: null })),
  };
}

export function parseLyrics(rawLrc, rawTransLrc = '') {
  if (!rawLrc || !rawLrc.trim()) return { synced: false, isGuide: false, lines: [] };
  const offsetMatch = TAG_OFFSET.exec(rawLrc);
  const shift = offsetMatch ? Math.max(-3600000, Math.min(3600000, -Number(offsetMatch[1]))) : 0;

  const timed = [];
  const plain = [];
  const rows = rawLrc.split(/\r?\n/);

  for (const row of rows) {
    const trimmed = row.trim();
    if (!trimmed) continue;
    TAG_TIME.lastIndex = 0;
    const stamps = [];
    let lastEnd = 0;
    let m;
    while ((m = TAG_TIME.exec(trimmed)) !== null) {
      stamps.push(parseStamp(m[1], m[2], m[3]));
      lastEnd = m.index + m[0].length;
    }
    if (stamps.length) {
      const rawText = trimmed.slice(lastEnd).trim();
      if (!rawText || (rawText.startsWith('作词') && rawText.length < 4)) continue;
      for (const stamp of stamps) {
        if (timed.length >= 10000) break;
        const { clean, words } = parseWords(rawText, stamp + shift);
        if (!clean) continue;
        timed.push({ timeMs: Math.max(0, stamp + shift), text: clean, trans: '', words });
      }
    } else if (!trimmed.startsWith('[')) {
      if (plain.length < 10000) plain.push(trimmed);
    }
  }

  if (timed.length) {
    timed.sort((a, b) => a.timeMs - b.timeMs);
    // 合并相同时间戳的双语翻译行
    const aligned = [];
    for (const line of timed) {
      const last = aligned[aligned.length - 1];
      if (last && last.timeMs === line.timeMs && !last.trans) {
        if (line.text !== last.text) last.trans = line.text;
      } else {
        aligned.push(line);
      }
    }
    if (rawTransLrc && rawTransLrc.trim()) {
      const transInput = TAG_OFFSET.test(rawTransLrc) ? rawTransLrc : (offsetMatch ? `[offset:${offsetMatch[1]}]\n${rawTransLrc}` : rawTransLrc);
      const transSheet = parseLyrics(transInput, '');
      if (transSheet.synced && transSheet.lines.length) {
        let j = 0;
        for (const line of aligned) {
          while (j < transSheet.lines.length && transSheet.lines[j].timeMs < line.timeMs - 400) j++;
          if (j < transSheet.lines.length && Math.abs(transSheet.lines[j].timeMs - line.timeMs) <= 400) {
            line.trans = transSheet.lines[j].text;
          }
        }
      }
    }
    return { synced: true, isGuide: false, lines: aligned };
  }

  return {
    synced: false,
    isGuide: false,
    lines: plain.map((text, i) => ({ timeMs: i * 4000, text, trans: '', words: null })),
  };
}

export function indexAt(sheet, positionMs) {
  const lines = sheet?.lines || [];
  if (!lines.length) return -1;
  if (!sheet.synced) return 0;
  let lo = 0;
  let hi = lines.length - 1;
  let ans = -1;
  while (lo <= hi) {
    const mid = (lo + hi) >>> 1;
    if (lines[mid].timeMs <= positionMs) {
      ans = mid;
      lo = mid + 1;
    } else {
      hi = mid - 1;
    }
  }
  return ans;
}

export function formatTime(ms) {
  const totalSec = Math.max(0, Math.floor((Number(ms) || 0) / 1000));
  const m = Math.floor(totalSec / 60);
  const s = totalSec % 60;
  return `${m}:${String(s).padStart(2, '0')}`;
}
