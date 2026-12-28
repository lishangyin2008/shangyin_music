import { strict as assert } from 'node:assert';
import { qqCover, qqLists } from './qq-playlists.mjs';

const pic = 'https://p.qpic.cn/playlist/10?size=300&v=1';
assert.equal(qqCover({ cover_url: '', picurl: '//p.qpic.cn/playlist/10?size=300&amp;v=1' }), pic);
assert.equal(qqCover({ cover: { url: pic.replace('https:', 'http:') } }), pic);
assert.equal(qqCover({ logo: 'https://badqpic.cn/invalid' }), '');
const lists = qqLists({
  mydiss: { list: [{ dissid: 1, title: '旧名', picurl: pic }] },
  myfavdiss: { list: [{ dissid: 2, title: '海风', logo: pic }] },
}, [{ v_playlist: [{ tid: 1, diss_name: '我的歌单' }, { tid: 2, song_cnt: 4 }] }]);
assert.equal(lists.length, 2);
assert.equal(lists[0].name, '我的歌单');
assert.equal(lists[0].coverUrl, pic);
assert.equal(lists[1].subscribed, true);
assert.equal(lists[1].name, '海风');
assert.equal(lists[1].trackCount, 4);
assert.equal(lists[1].coverUrl, pic);
console.log('PASS QQ metadata, artwork and deduplication');
