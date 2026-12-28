// Web Audio API 桌面音频引擎：10段EQ + 单峰PEQ + 自动响度 + 声道平衡 + 黑胶暖声 + SMTC媒体键

export const EQ_HZ = [31, 63, 125, 250, 500, 1000, 2000, 4000, 8000, 16000];
export const EQ_LABELS = ['31', '63', '125', '250', '500', '1k', '2k', '4k', '8k', '16k'];
export const EQ_NAMES = ['原声', '律动', '人声', '暖夜'];
export const EQ_CURVES = [
  [0, 0, 0, 0, 0, 0, 0, 0, 0, 0],
  [3, 3, 2, 0, -1, 0, 1, 2, 2, 1],
  [-2, -1, 0, 1, 2, 3, 2, 1, 0, 0],
  [2, 2, 1, 0, -1, -1, -1, -1, -2, -2],
];

export function sampleResponseDb(sound, hz) {
  const gains = sound?.gains || EQ_CURVES[0];
  let x = Math.log(Math.max(1, hz) / 31.25) / Math.log(2);
  x = Math.max(0, Math.min(9, x));
  const lo = Math.floor(x);
  const hi = Math.min(9, lo + 1);
  const base = gains[lo] + (gains[hi] - gains[lo]) * (x - lo);
  const peakHz = Number(sound?.peakHz || 1000);
  const peakDb = Number(sound?.peakDb || 0);
  const q10 = Number(sound?.q10 || 10);
  const d = hz / peakHz - peakHz / hz;
  const bell = peakDb / (1 + d * d * q10 * q10 * 0.01);
  return Math.max(-12, Math.min(12, base + bell));
}

export class AudioEngine {
  constructor(callbacks = {}) {
    this.cb = callbacks;
    this.audio = new Audio();
    this.audio.preload = 'auto';
    this.audio.volume = 1; // 实际音量由 GainNode 控制，若未初始化 DSP 则回退 audio.volume

    this.ctx = null;
    this.filters = [];
    this.peq = null;
    this.vinylLow = null;
    this.vinylHigh = null;
    this.compressor = null;
    this.panner = null;
    this.gain = null;
    this.targetVolume = 0.82;
    this.muted = false;
    this.sound = null;
    this.fadeTimer = null;
    this.currentUrl = '';

    this.audio.addEventListener('play', () => this.cb.onState?.(true));
    this.audio.addEventListener('pause', () => this.cb.onState?.(false));
    this.audio.addEventListener('timeupdate', () => {
      this.cb.onTime?.(this.audio.currentTime * 1000, (this.audio.duration || 0) * 1000);
    });
    this.audio.addEventListener('loadedmetadata', () => {
      this.cb.onMeta?.((this.audio.duration || 0) * 1000);
    });
    this.audio.addEventListener('ended', () => this.cb.onEnded?.());
    this.audio.addEventListener('error', () => {
      if (!this.currentUrl) return;
      this.cb.onError?.('当前音频无法解码或音源暂不可用');
    });
    this.audio.addEventListener('waiting', () => this.cb.onBuffering?.(true));
    this.audio.addEventListener('canplay', () => this.cb.onBuffering?.(false));
  }

  ensureGraph() {
    if (this.ctx) {
      if (this.ctx.state === 'suspended') this.ctx.resume().catch(() => {});
      return;
    }
    const AC = window.AudioContext || window.webkitAudioContext;
    if (!AC) return;
    const ctx = new AC();
    const src = ctx.createMediaElementSource(this.audio);

    let node = src;
    this.filters = EQ_HZ.map((hz) => {
      const f = ctx.createBiquadFilter();
      f.type = 'peaking';
      f.frequency.value = hz;
      f.Q.value = 1.4;
      f.gain.value = 0;
      node.connect(f);
      node = f;
      return f;
    });

    this.peq = ctx.createBiquadFilter();
    this.peq.type = 'peaking';
    this.peq.frequency.value = 1000;
    this.peq.Q.value = 1;
    this.peq.gain.value = 0;
    node.connect(this.peq);
    node = this.peq;

    // 轻微黑胶温暖音色（无人工底噪）
    this.vinylLow = ctx.createBiquadFilter();
    this.vinylLow.type = 'lowshelf';
    this.vinylLow.frequency.value = 130;
    this.vinylLow.gain.value = 0;
    node.connect(this.vinylLow);
    node = this.vinylLow;

    this.vinylHigh = ctx.createBiquadFilter();
    this.vinylHigh.type = 'highshelf';
    this.vinylHigh.frequency.value = 8800;
    this.vinylHigh.gain.value = 0;
    node.connect(this.vinylHigh);
    node = this.vinylHigh;

    this.compressor = ctx.createDynamicsCompressor();
    this.compressor.threshold.value = 0;
    this.compressor.knee.value = 18;
    this.compressor.ratio.value = 1;
    this.compressor.attack.value = 0.015;
    this.compressor.release.value = 0.18;
    node.connect(this.compressor);
    node = this.compressor;

    this.panner = ctx.createStereoPanner();
    this.panner.pan.value = 0;
    node.connect(this.panner);
    node = this.panner;

    this.gain = ctx.createGain();
    this.gain.gain.value = this.muted ? 0 : this.targetVolume;
    node.connect(this.gain);
    this.gain.connect(ctx.destination);

    this.ctx = ctx;
    if (this.sound) this.applySound(this.sound);
  }

  applySound(sound) {
    this.sound = sound;
    if (!this.ctx) return;
    const now = this.ctx.currentTime;
    const eqOn = Boolean(sound?.eq);
    const gains = sound?.gains || EQ_CURVES[0];
    this.filters.forEach((f, i) => {
      f.gain.setTargetAtTime(eqOn ? Number(gains[i] || 0) : 0, now, 0.04);
    });
    this.peq.frequency.setTargetAtTime(Math.max(40, Math.min(18000, Number(sound?.peakHz || 1000))), now, 0.04);
    this.peq.Q.setTargetAtTime(Math.max(0.2, Math.min(6, Number(sound?.q10 || 10) / 10)), now, 0.04);
    this.peq.gain.setTargetAtTime(eqOn ? Number(sound?.peakDb || 0) : 0, now, 0.04);

    const vinyl = Boolean(sound?.vinyl);
    this.vinylLow.gain.setTargetAtTime(vinyl ? 1.6 : 0, now, 0.08);
    this.vinylHigh.gain.setTargetAtTime(vinyl ? -2.2 : 0, now, 0.08);

    const autoLvl = Boolean(sound?.autoLevel);
    this.compressor.threshold.setTargetAtTime(autoLvl ? -18 : 0, now, 0.08);
    this.compressor.ratio.setTargetAtTime(autoLvl ? 3.5 : 1, now, 0.08);

    const bal = Math.max(-100, Math.min(100, Number(sound?.balance || 0)));
    this.panner.pan.setTargetAtTime(bal / 100, now, 0.04);
  }

  setVolume(vol, muted = this.muted) {
    this.targetVolume = Math.max(0, Math.min(1, Number(vol) || 0));
    this.muted = Boolean(muted);
    const effective = this.muted ? 0 : this.targetVolume;
    if (this.gain && this.ctx) {
      this.gain.gain.setTargetAtTime(effective, this.ctx.currentTime, 0.025);
    } else {
      this.audio.volume = effective;
    }
  }

  async loadAndPlay(url, { startMs = 0, autoPlay = true, fade = true } = {}) {
    clearTimeout(this.fadeTimer);
    if (autoPlay) this.ensureGraph();
    if (this.currentUrl !== url) {
      this.currentUrl = url;
      this.audio.src = url;
      this.audio.load();
    }
    if (startMs > 0) {
      const applySeek = () => {
        try { this.audio.currentTime = startMs / 1000; } catch {}
      };
      if (this.audio.readyState >= 1) applySeek();
      else this.audio.addEventListener('loadedmetadata', applySeek, { once: true });
    }
    if (!autoPlay) return;
    if (fade && this.gain && this.ctx && !this.muted) {
      const now = this.ctx.currentTime;
      this.gain.gain.cancelScheduledValues(now);
      this.gain.gain.setValueAtTime(Math.max(0.0001, this.targetVolume * 0.2), now);
      this.gain.gain.exponentialRampToValueAtTime(Math.max(0.0001, this.targetVolume), now + 0.35);
    }
    await this.audio.play();
  }

  async play() {
    this.ensureGraph();
    if (this.sound?.fade && this.gain && this.ctx && !this.muted) {
      const now = this.ctx.currentTime;
      this.gain.gain.cancelScheduledValues(now);
      this.gain.gain.setValueAtTime(Math.max(0.0001, this.targetVolume * 0.35), now);
      this.gain.gain.exponentialRampToValueAtTime(Math.max(0.0001, this.targetVolume), now + 0.22);
    }
    await this.audio.play();
  }

  pause() {
    clearTimeout(this.fadeTimer);
    if (this.sound?.fade && this.gain && this.ctx && !this.muted && !this.audio.paused) {
      const now = this.ctx.currentTime;
      this.gain.gain.cancelScheduledValues(now);
      this.gain.gain.setValueAtTime(Math.max(0.0001, this.gain.gain.value), now);
      this.gain.gain.linearRampToValueAtTime(0.0001, now + 0.14);
      this.fadeTimer = setTimeout(() => {
        this.audio.pause();
        if (this.gain && this.ctx) {
          this.gain.gain.setValueAtTime(this.muted ? 0 : this.targetVolume, this.ctx.currentTime);
        }
      }, 150);
    } else {
      this.audio.pause();
    }
  }

  seek(ms) {
    try {
      this.audio.currentTime = Math.max(0, Number(ms) || 0) / 1000;
    } catch {}
  }

  get currentMs() {
    return (this.audio.currentTime || 0) * 1000;
  }

  get durationMs() {
    return Number.isFinite(this.audio.duration) ? this.audio.duration * 1000 : 0;
  }

  get isPlaying() {
    return !this.audio.paused && !this.audio.ended;
  }

  updateMediaSession(track, handlers = {}) {
    if (!('mediaSession' in navigator) || !track) return;
    try {
      navigator.mediaSession.metadata = new MediaMetadata({
        title: track.name || '未命名',
        artist: track.artist || 'ShangyinMusic',
        album: track.album || '',
        artwork: track.artworkUrl ? [{ src: track.artworkUrl, sizes: '512x512', type: 'image/jpeg' }] : [],
      });
      navigator.mediaSession.setActionHandler('play', handlers.play || null);
      navigator.mediaSession.setActionHandler('pause', handlers.pause || null);
      navigator.mediaSession.setActionHandler('previoustrack', handlers.prev || null);
      navigator.mediaSession.setActionHandler('nexttrack', handlers.next || null);
      navigator.mediaSession.setActionHandler('seekto', handlers.seekTo || null);
    } catch {}
  }
}
