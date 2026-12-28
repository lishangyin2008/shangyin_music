// 零依赖纯前端 ISO/IEC 18004 二维码 SVG 生成器（Byte 模式，Versions 1–5，ECC Level L，单 RS 块）
// 所有二维码 URL 均在本机渲染，绝不发送给任何第三方在线生成服务。

const GF_EXP = new Uint8Array(512);
const GF_LOG = new Uint8Array(256);
(() => {
  let x = 1;
  for (let i = 0; i < 255; i++) {
    GF_EXP[i] = x;
    GF_LOG[x] = i;
    x <<= 1;
    if (x & 0x100) x ^= 0x11d;
  }
  for (let i = 255; i < 512; i++) GF_EXP[i] = GF_EXP[i - 255];
})();

function gfMul(a, b) {
  return a === 0 || b === 0 ? 0 : GF_EXP[GF_LOG[a] + GF_LOG[b]];
}

function rsGenerator(degree) {
  let poly = new Uint8Array([1]);
  for (let i = 0; i < degree; i++) {
    const next = new Uint8Array(poly.length + 1);
    const root = GF_EXP[i];
    for (let j = 0; j < poly.length; j++) {
      next[j] ^= poly[j];
      next[j + 1] ^= gfMul(poly[j], root);
    }
    poly = next;
  }
  return poly;
}

export function rsEncode(data, ecLen) {
  const gen = rsGenerator(ecLen);
  const rem = new Uint8Array(ecLen);
  for (let i = 0; i < data.length; i++) {
    const factor = data[i] ^ rem[0];
    rem.copyWithin(0, 1);
    rem[ecLen - 1] = 0;
    if (factor !== 0) {
      for (let j = 0; j < ecLen; j++) {
        rem[j] ^= gfMul(gen[j + 1], factor);
      }
    }
  }
  return rem;
}

// ISO/IEC 18004 ECC Level L 单块容量表（覆盖最多 106 字节 UTF-8，网易云扫码链接约 69 字节）
const VERSIONS = [
  null,
  { size: 21, data: 19, ec: 7, align: [] },
  { size: 25, data: 34, ec: 10, align: [6, 18] },
  { size: 29, data: 55, ec: 15, align: [6, 22] },
  { size: 33, data: 80, ec: 20, align: [6, 26] },
  { size: 37, data: 108, ec: 26, align: [6, 30] },
];

function formatBits(mask) {
  // ECC Level L = 01（2位），mask（3位）
  const data = (0b01 << 3) | mask;
  let rem = data << 10;
  for (let i = 14; i >= 10; i--) {
    if ((rem >> i) & 1) rem ^= 0x537 << (i - 10);
  }
  return ((data << 10) | rem) ^ 0x5412;
}

export function encodeQrMatrix(text) {
  const bytes = new TextEncoder().encode(String(text || ''));
  let ver = 0;
  for (let v = 1; v < VERSIONS.length; v++) {
    // 4-bit mode + 8-bit count + payload bytes => 12 bits + 8*len <= data*8
    if (bytes.length + 2 <= VERSIONS[v].data) { ver = v; break; }
  }
  if (!ver) throw new Error('二维码内容过长');
  const spec = VERSIONS[ver];

  // 1. 组装数据码字（Byte 模式 0100）
  const bits = [];
  const pushBits = (val, n) => {
    for (let i = n - 1; i >= 0; i--) bits.push((val >> i) & 1);
  };
  pushBits(0b0100, 4);
  pushBits(bytes.length, 8);
  for (const b of bytes) pushBits(b, 8);
  const maxBits = spec.data * 8;
  for (let i = 0; i < 4 && bits.length < maxBits; i++) bits.push(0);
  while (bits.length % 8 !== 0) bits.push(0);

  const codewords = new Uint8Array(spec.data);
  for (let i = 0; i < bits.length / 8; i++) {
    let val = 0;
    for (let j = 0; j < 8; j++) val = (val << 1) | bits[i * 8 + j];
    codewords[i] = val;
  }
  const pad = [0xec, 0x11];
  for (let i = bits.length / 8, p = 0; i < spec.data; i++, p++) {
    codewords[i] = pad[p & 1];
  }

  // 2. Reed-Solomon 纠错码字
  const ec = rsEncode(codewords, spec.ec);
  const stream = new Uint8Array(spec.data + spec.ec);
  stream.set(codewords, 0);
  stream.set(ec, spec.data);

  // 3. 构造功能区矩阵
  const size = spec.size;
  const base = Array.from({ length: size }, () => new Int8Array(size)); // 0=空, 1=黑, -1=白
  const isFunc = Array.from({ length: size }, () => new Uint8Array(size));
  const setFunc = (r, c, dark) => {
    if (r < 0 || c < 0 || r >= size || c >= size) return;
    base[r][c] = dark ? 1 : -1;
    isFunc[r][c] = 1;
  };

  // 定位图形（含 1 模块白边）
  const drawFinder = (tr, tc) => {
    for (let r = -1; r <= 7; r++) {
      for (let c = -1; c <= 7; c++) {
        const rr = tr + r; const cc = tc + c;
        if (rr < 0 || cc < 0 || rr >= size || cc >= size) continue;
        const onOuter = r >= 0 && r <= 6 && c >= 0 && c <= 6 && (r === 0 || r === 6 || c === 0 || c === 6);
        const onCore = r >= 2 && r <= 4 && c >= 2 && c <= 4;
        setFunc(rr, cc, onOuter || onCore);
      }
    }
  };
  drawFinder(0, 0);
  drawFinder(0, size - 7);
  drawFinder(size - 7, 0);

  // 校正图形（避开三个定位区）
  for (const ar of spec.align) {
    for (const ac of spec.align) {
      if ((ar === 6 && ac === 6) || (ar === 6 && ac === size - 7) || (ar === size - 7 && ac === 6)) continue;
      for (let r = -2; r <= 2; r++) {
        for (let c = -2; c <= 2; c++) {
          const dark = Math.max(Math.abs(r), Math.abs(c)) !== 1;
          setFunc(ar + r, ac + c, dark);
        }
      }
    }
  }

  // 时序图形
  for (let i = 8; i < size - 8; i++) {
    setFunc(6, i, i % 2 === 0);
    setFunc(i, 6, i % 2 === 0);
  }
  // 固定暗点
  setFunc(size - 8, 8, true);

  // 预留格式信息位
  for (let i = 0; i < 9; i++) {
    if (i !== 6) {
      isFunc[8][i] = 1;
      isFunc[i][8] = 1;
    }
  }
  for (let i = 0; i < 8; i++) {
    isFunc[8][size - 1 - i] = 1;
    isFunc[size - 1 - i][8] = 1;
  }

  // 4. 之字形填充数据与纠错位
  const dataBits = [];
  for (const b of stream) {
    for (let i = 7; i >= 0; i--) dataBits.push((b >> i) & 1);
  }
  let bitIdx = 0;
  let upward = true;
  for (let col = size - 1; col >= 1; col -= 2) {
    if (col === 6) col = 5;
    for (let step = 0; step < size; step++) {
      const r = upward ? size - 1 - step : step;
      for (let dx = 0; dx < 2; dx++) {
        const c = col - dx;
        if (isFunc[r][c]) continue;
        base[r][c] = bitIdx < dataBits.length && dataBits[bitIdx++] ? 1 : -1;
      }
    }
    upward = !upward;
  }

  // 5. 选择罚分最低的掩码 (0..7)
  const applyMask = (mask) => {
    const m = base.map((row) => new Uint8Array(row.length));
    for (let r = 0; r < size; r++) {
      for (let c = 0; c < size; c++) {
        let dark = base[r][c] === 1;
        if (!isFunc[r][c]) {
          let inv = false;
          if (mask === 0) inv = (r + c) % 2 === 0;
          else if (mask === 1) inv = r % 2 === 0;
          else if (mask === 2) inv = c % 3 === 0;
          else if (mask === 3) inv = (r + c) % 3 === 0;
          else if (mask === 4) inv = (Math.floor(r / 2) + Math.floor(c / 3)) % 2 === 0;
          else if (mask === 5) inv = ((r * c) % 2 + (r * c) % 3) === 0;
          else if (mask === 6) inv = (((r * c) % 2 + (r * c) % 3) % 2) === 0;
          else if (mask === 7) inv = (((r + c) % 2 + (r * c) % 3) % 2) === 0;
          if (inv) dark = !dark;
        }
        m[r][c] = dark ? 1 : 0;
      }
    }
    const fmt = formatBits(mask);
    for (let i = 0; i <= 5; i++) m[8][i] = (fmt >> i) & 1;
    m[8][7] = (fmt >> 6) & 1;
    m[8][8] = (fmt >> 7) & 1;
    m[7][8] = (fmt >> 8) & 1;
    for (let i = 9; i < 15; i++) m[14 - i][8] = (fmt >> i) & 1;
    for (let i = 0; i < 8; i++) m[size - 1 - i][8] = (fmt >> i) & 1;
    for (let i = 8; i < 15; i++) m[8][size - 15 + i] = (fmt >> i) & 1;
    m[size - 8][8] = 1;
    return m;
  };

  const scoreMatrix = (m) => {
    let penalty = 0;
    // 相邻同色长条罚分
    for (let r = 0; r < size; r++) {
      let run = 1;
      for (let c = 1; c < size; c++) {
        if (m[r][c] === m[r][c - 1]) run++;
        else { if (run >= 5) penalty += run - 2; run = 1; }
      }
      if (run >= 5) penalty += run - 2;
    }
    for (let c = 0; c < size; c++) {
      let run = 1;
      for (let r = 1; r < size; r++) {
        if (m[r][c] === m[r - 1][c]) run++;
        else { if (run >= 5) penalty += run - 2; run = 1; }
      }
      if (run >= 5) penalty += run - 2;
    }
    // 2x2 同色块
    for (let r = 0; r < size - 1; r++) {
      for (let c = 0; c < size - 1; c++) {
        const v = m[r][c];
        if (v === m[r][c + 1] && v === m[r + 1][c] && v === m[r + 1][c + 1]) penalty += 3;
      }
    }
    // 暗模块比例
    let dark = 0;
    for (let r = 0; r < size; r++) for (let c = 0; c < size; c++) dark += m[r][c];
    const pct = (dark * 100) / (size * size);
    penalty += Math.floor(Math.abs(pct - 50) / 5) * 10;
    return penalty;
  };

  let best = null;
  let bestScore = Infinity;
  for (let mask = 0; mask < 8; mask++) {
    const m = applyMask(mask);
    const sc = scoreMatrix(m);
    if (sc < bestScore) { bestScore = sc; best = m; }
  }
  return { version: ver, size, matrix: best };
}

export function qrSvgData(text, margin = 4) {
  const { size, matrix } = encodeQrMatrix(text);
  const total = size + margin * 2;
  const rects = [];
  for (let r = 0; r < size; r++) {
    for (let c = 0; c < size; c++) {
      if (matrix[r][c]) rects.push(`<rect x="${c + margin}" y="${r + margin}" width="1" height="1"/>`);
    }
  }
  return `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 ${total} ${total}" shape-rendering="crispEdges"><rect width="${total}" height="${total}" fill="#ffffff"/><g fill="#111114">${rects.join('')}</g></svg>`;
}
