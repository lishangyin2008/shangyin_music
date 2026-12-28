// Keep public artwork separate from authenticated playlist requests.
export function qqCover(row = {}) {
  for (const field of ['cover_url', 'cover_url_big', 'cover_url_small', 'coverUrl', 'picurl', 'picUrl', 'logo', 'cover', 'pic', 'imgurl', 'diss_cover', 'pic_url']) {
    const value = row[field]?.url || row[field];
    if (typeof value !== 'string') continue;
    const src = value.trim().replaceAll('&amp;', '&').replace(/^\/\//, 'https://').replace(/^http:/, 'https:');
    try {
      const url = new URL(src);
      if (url.protocol === 'https:' && !url.username && !url.password && /(^|\.)(qpic\.cn|y\.gtimg\.cn|imgcache\.qq\.com|y\.gtimg\.com)$/.test(url.hostname)) return url.href;
    } catch {}
  }
  return '';
}

export function qqLists(profile, pages = []) {
  const items = new Map();
  function add(rows, saved) {
    if (!Array.isArray(rows)) return;
    for (const row of rows) {
      const id = Number(row?.tid || row?.dissid || row?.diss_id);
      if (!Number.isSafeInteger(id) || id <= 0) continue;
      const subscribed = saved || Boolean(Number(row.subscribed) || Number(row.is_fav) || Number(row.is_collect));
      const item = items.get(id) || {
        platform: 'QQ', id, name: String(row.diss_name || row.dissname || row.title || 'QQ 歌单'),
        creator: String(row.nickname || row.creator_name || 'QQ 音乐'), trackCount: 0, coverUrl: '', subscribed: false,
      };
      if (item.name === 'QQ 歌单' && (row.diss_name || row.dissname || row.title)) item.name = String(row.diss_name || row.dissname || row.title);
      item.coverUrl ||= qqCover(row);
      item.trackCount ||= Math.max(0, Number(row.song_cnt || row.songnum || row.subtitle_num || row.song_num) || 0);
      item.subscribed ||= subscribed;
      items.set(id, item);
    }
  }
  for (const page of pages) {
    add(page.v_playlist || page.list, false);
    add(page.v_fav_playlist, true);
  }
  for (const key of ['mydiss', 'myfavdiss', 'favdiss', 'collectdiss']) {
    add(profile?.[key]?.list || profile?.[key], key !== 'mydiss');
  }
  return Array.from(items.values());
}
