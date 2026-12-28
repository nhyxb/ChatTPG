// 黑洞×白洞奇点主题：全屏星云/白洞光场背景、涡旋粒子、WebAudio 音效与 WebGL 开关。

const $ = id => document.getElementById(id);
const clamp = (v, lo, hi) => (v < lo ? lo : v > hi ? hi : v);
const lerp = (a, b, t) => a + (b - a) * t;
const smoothstep = (e0, e1, x) => {
  const t = clamp((x - e0) / (e1 - e0), 0, 1);
  return t * t * (3 - 2 * t);
};

const VERT_SRC = `
  attribute vec2 a_pos;
  void main() { gl_Position = vec4(a_pos, 0.0, 1.0); }
`;

const SWITCH_FRAG_SRC = `
  precision highp float;
  uniform vec2 u_res;
  uniform float u_time;
  uniform float u_progress;
  uniform float u_darkness;
  uniform float u_hover;
  uniform float u_eclipseFlash;
  uniform float u_padScale;

  float hash21(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
  }
  float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(
      mix(hash21(i), hash21(i + vec2(1.0, 0.0)), f.x),
      mix(hash21(i + vec2(0.0, 1.0)), hash21(i + vec2(1.0, 1.0)), f.x),
      f.y
    );
  }
  float fbm(vec2 p) {
    float v = 0.0;
    float a = 0.5;
    mat2 rot = mat2(0.8, 0.6, -0.6, 0.8);
    for (int i = 0; i < 4; i++) {
      v += a * noise(p);
      p = rot * p * 2.03 + vec2(13.7, 7.3);
      a *= 0.5;
    }
    return v;
  }
  float sdCapsule(vec2 p, vec2 a, vec2 b, float r) {
    vec2 pa = p - a;
    vec2 ba = b - a;
    float h = clamp(dot(pa, ba) / max(dot(ba, ba), 1e-5), 0.0, 1.0);
    return length(pa - ba * h) - r;
  }
  vec3 aces(vec3 x) {
    return clamp((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0);
  }

  void main() {
    vec2 uv = gl_FragCoord.xy / u_res;
    float edgeDist = min(min(uv.x, 1.0 - uv.x), min(uv.y, 1.0 - uv.y));
    float edgeFade = smoothstep(0.0, 0.24, edgeDist);
    edgeFade = edgeFade * edgeFade;

    float scale = u_res.y * u_padScale;
    vec2 p = (gl_FragCoord.xy - 0.5 * u_res) / scale;

    float trackR = 0.48;
    float halfSpan = 0.62;
    float orbR = 0.382;
    vec2 leftPos = vec2(-halfSpan, 0.0);
    vec2 rightPos = vec2(halfSpan, 0.0);

    float prog = clamp(u_progress, -0.08, 1.08);
    float prog01 = clamp(u_progress, 0.0, 1.0);
    float dark = clamp(u_darkness, 0.0, 1.0);
    float corona = smoothstep(0.45, 1.0, prog01);
    float eclipse = smoothstep(0.42, 0.96, prog01);
    float whVis = 1.0 - smoothstep(0.88, 1.0, prog01);

    vec2 bhPos = mix(leftPos, rightPos, prog);
    vec2 whPos = rightPos;
    float bhR = orbR * (1.0 + u_hover * 0.028);

    // Gravitational lensing around Black Hole
    vec2 toBH = p - bhPos;
    float dBH = length(toBH);
    vec2 dirBH = toBH / max(dBH, 1e-4);
    float dragBridge = sin(prog01 * 3.14159);
    float lensPower = bhR * bhR * (0.04 + 0.28 * dragBridge + 0.18 * corona);
    float deflect = lensPower / (dBH * dBH + bhR * bhR * 0.46);
    vec2 lensedP = bhPos + toBH * (1.0 - min(deflect, 0.55));

    // Sculpted recessed capsule track with transparent alpha outside its outer bevel + glow
    float capD = sdCapsule(lensedP, leftPos, rightPos, trackR);
    float trackMask = 1.0 - smoothstep(-0.015, 0.018, capD);

    // Track rim & interior sculpted shading
    float wallT = clamp(-capD / (trackR * 0.28), 0.0, 1.0);
    float innerShade = mix(0.76, 1.0, wallT * wallT * (3.0 - 2.0 * wallT));
    float topShadow = smoothstep(-0.35, 0.45, lensedP.y);
    vec3 trackLightCol = vec3(0.87, 0.85, 0.81) * innerShade * mix(1.04, 0.92, topShadow);
    vec3 trackDarkCol  = vec3(0.032, 0.038, 0.062) * innerShade;
    vec3 trackCol = mix(trackLightCol, trackDarkCol, dark);

    // White Hole & Black Hole light bounce inside the track
    float dWHTrack = length(lensedP - whPos);
    vec3 whBounce = mix(vec3(1.25, 0.96, 0.58), vec3(2.0, 0.72, 0.2), eclipse) *
                    exp(-dWHTrack * 1.65) * 0.52 * whVis;
    vec3 bhBounce = mix(vec3(1.4, 0.72, 0.32), vec3(0.68, 0.48, 1.45), 0.42) *
                    exp(-dBH * 1.9) * 0.42 * dark * (0.2 + corona);
    trackCol += whBounce + bhBounce;

    // Subtle capsule border bevel
    float rimLine = exp(-pow(capD / 0.022, 2.0));
    vec3 rimCol = mix(
      mix(vec3(0.68, 0.65, 0.61), vec3(1.0, 0.99, 0.96), smoothstep(0.3, -0.3, lensedP.y)),
      vec3(0.24, 0.28, 0.42),
      dark
    );

    vec3 col = trackCol * trackMask + rimCol * rimLine * 0.55;
    float alpha = clamp(trackMask + rimLine * 0.65, 0.0, 1.0);

    // --- White Hole (Right) ---
    vec2 toWH = lensedP - whPos;
    float dWH = length(toWH);
    if (whVis > 0.005) {
      float whAngle = atan(toWH.y, toWH.x);
      float plasma = fbm(vec2(whAngle * 2.5 + u_time * 0.2, log(max(dWH, 0.02) / orbR + 0.15) * 4.2 - u_time * 1.15));
      float outerGlow = exp(-max(dWH - orbR, 0.0) / (orbR * 0.36)) * edgeFade;
      vec3 whOuter = mix(vec3(1.45, 0.98, 0.42), vec3(2.2, 0.65, 0.16), eclipse);
      col += whOuter * outerGlow * 0.48 * whVis * smoothstep(orbR * 0.95, orbR * 1.02, dWH);
      alpha = max(alpha, outerGlow * 0.55 * whVis);

      float whMask = 1.0 - smoothstep(orbR * 0.96, orbR * 1.02, dWH);
      if (whMask > 0.001) {
        float rN = clamp(dWH / orbR, 0.0, 1.0);
        float limb = pow(max(1.0 - rN * rN, 0.0), 0.5);
        vec3 rimGold = mix(vec3(1.38, 0.74, 0.24), vec3(1.98, 1.42, 0.65), plasma);
        vec3 hotCore = vec3(2.8, 2.7, 2.45);
        vec3 coreLight = mix(rimGold, hotCore, smoothstep(0.08, 0.88, limb * (0.82 + 0.24 * plasma)));
        vec3 coreEclipse = mix(vec3(1.8, 0.3, 0.06), vec3(2.6, 1.2, 0.34), limb * (0.78 + 0.25 * plasma));
        col = mix(col, mix(coreLight, coreEclipse, eclipse), whMask * whVis);
        alpha = max(alpha, whMask * whVis);
      }
    }

    // --- Gargantua Relativistic Black Hole (Draggable) ---
    float bhAngle = atan(toBH.y, toBH.x);
    float tilt = -0.24;
    float ct = cos(tilt), st = sin(tilt);
    vec2 diskP = vec2(ct * toBH.x - st * toBH.y, st * toBH.x + ct * toBH.y);
    vec2 squashed = vec2(diskP.x * 0.62, diskP.y * 2.8);
    float dDisk = length(squashed);
    float diskAngle = atan(squashed.y, squashed.x);
    float swirl1 = fbm(vec2(diskAngle * 3.0 + u_time * 1.4, dDisk / bhR * 6.0 - u_time * 0.9));
    float swirl2 = fbm(vec2(bhAngle * 4.0 - u_time * 1.6, dBH / bhR * 6.5));
    float doppler = 0.72 + 0.42 * smoothstep(-1.0, 1.0, -diskP.x / max(bhR * 1.6, 1e-4));

    float diskBand = exp(-pow((dDisk - bhR * 1.15) / (bhR * 0.24), 2.0));
    float diskVis = (0.6 + corona * 0.55 + u_eclipseFlash * 0.9) * (0.52 + 0.68 * swirl1);
    vec3 diskHot = mix(vec3(1.65, 0.48, 0.12), vec3(2.85, 2.2, 1.28), clamp(swirl1 * doppler, 0.0, 1.0));
    vec3 diskCool = vec3(0.62, 0.38, 1.62);
    vec3 diskCol = mix(diskCool, diskHot, smoothstep(bhR * 1.62, bhR * 1.0, dDisk));

    float outsideBH = smoothstep(bhR * 0.95, bhR * 1.03, dBH);
    float diskContrib = diskBand * diskVis * doppler * outsideBH * edgeFade;
    col += diskCol * diskContrib * (0.68 + 0.48 * dark);
    alpha = max(alpha, clamp(diskContrib * 0.82, 0.0, 1.0));

    // Corona & Einstein Photon Ring (strictly faded before canvas border so zero rectangular seam)
    float photonRing = exp(-abs(dBH - bhR * 1.015) / (bhR * (0.046 + 0.024 * corona + 0.028 * u_eclipseFlash)));
    float innerCorona = exp(-max(dBH - bhR, 0.0) / (bhR * (0.20 + 0.20 * corona + 0.20 * u_eclipseFlash))) * outsideBH * edgeFade;
    vec3 coronaCol = mix(
      vec3(2.6, 2.34, 1.86),
      mix(vec3(2.15, 0.8, 0.26), vec3(0.74, 0.54, 1.68), smoothstep(bhR * 1.05, bhR * 1.52, dBH)),
      smoothstep(bhR * 1.0, bhR * 1.25, dBH)
    );
    float cBoost = mix(0.42, 1.26, corona) + u_eclipseFlash * 1.35;
    float cGlow = (photonRing * 0.88 + innerCorona * 0.38 * (0.7 + 0.5 * swirl2)) * cBoost;
    col += coronaCol * cGlow * (0.52 + 0.58 * dark);
    alpha = max(alpha, clamp(cGlow * 0.68, 0.0, 1.0) * edgeFade);

    // Pitch-black Event Horizon Silhouette
    float bhCoreMask = 1.0 - smoothstep(bhR * 0.96, bhR * 1.015, dBH);
    if (bhCoreMask > 0.001) {
      float edge = smoothstep(bhR * 0.58, bhR * 1.0, dBH);
      vec3 bhCore = vec3(0.003, 0.004, 0.008) + vec3(0.03, 0.02, 0.055) * edge * swirl2;
      float rightFacing = smoothstep(0.18, 0.98, dirBH.x);
      bhCore += vec3(1.85, 1.18, 0.52) * pow(edge, 2.5) * rightFacing * (1.0 - eclipse * 0.92) * 0.72;

      float frontArc = exp(-abs(diskP.y + bhR * 0.06) / (bhR * 0.065)) *
                       smoothstep(bhR * 1.04, bhR * 0.3, abs(diskP.x));
      float frontCore = exp(-abs(diskP.y + bhR * 0.06) / (bhR * 0.02)) *
                        smoothstep(bhR * 1.02, bhR * 0.25, abs(diskP.x));
      float frontVis = (0.64 + 0.52 * corona) * (0.55 + 0.55 * swirl1);
      bhCore += diskHot * frontArc * frontVis * 0.75 + vec3(2.65, 2.3, 1.7) * frontCore * frontVis * 0.65;

      col = mix(col, bhCore, bhCoreMask);
      alpha = max(alpha, bhCoreMask);
    }

    // Razor-sharp photon hairline
    float hairline = exp(-pow((dBH - bhR * 1.005) / (bhR * 0.018), 2.0));
    col += vec3(2.45, 2.18, 1.72) * hairline * (mix(0.45, 1.38, corona) + u_eclipseFlash * 1.4) * (0.62 + 0.48 * dark);
    alpha = max(alpha, hairline * 0.85);

    col = aces(col);
    col = pow(col, vec3(1.0 / 2.2));
    gl_FragColor = vec4(col, clamp(alpha, 0.0, 1.0));
  }
`;

export function createSingularity({
  initialDark = true,
  density = 1,
  soundEnabled = true,
  onThemeChange = () => {}
} = {}) {
  const heroEl = $('hero-switch');
  const miniEl = $('mini-switch');
  const greetingEl = $('greeting');
  const chatViewEl = $('chat-view');
  const bgCanvas = $('bg-canvas');
  const bgCtx = bgCanvas ? bgCanvas.getContext('2d') : null;

  const sim = {
    // Default to Dark (Black Hole = 1) matching <html data-theme="dark">
    progress: initialDark ? 1 : 0,
    target: initialDark ? 1 : 0,
    velocity: 0,
    darkness: initialDark ? 1 : 0,
    isDragging: false,
    dragSource: null,
    dragStartX: 0,
    dragStartProg: 1,
    dragMoved: false,
    lastDragX: 0,
    dragVelPx: 0,
    hoverHero: 0,
    hoverMini: 0,
    isHoverHero: false,
    isHoverMini: false,
    time: 0,
    eclipseFlash: 0,
    whiteFlash: 0,
    density: clamp(Number(density) || 1, 0.2, 2),
    soundEnabled: soundEnabled !== false,
    burstX: window.innerWidth * 0.5,
    burstY: window.innerHeight * 0.42,
    shockwaves: []
  };

  // ---------- Web Audio procedural sound engine ----------
  const audio = {
    ctx: null,
    noiseBuf: null,
    dragGain: null,
    dragFilter: null,
    dragSrc: null,

    ensure() {
      if (!sim.soundEnabled) return false;
      if (!this.ctx) {
        const Ctx = window.AudioContext || window.webkitAudioContext;
        if (!Ctx) return false;
        this.ctx = new Ctx();
        const len = this.ctx.sampleRate * 2;
        const buf = this.ctx.createBuffer(1, len, this.ctx.sampleRate);
        const d = buf.getChannelData(0);
        for (let i = 0; i < len; i++) d[i] = Math.random() * 2 - 1;
        this.noiseBuf = buf;
      }
      if (this.ctx.state === 'suspended') this.ctx.resume().catch(() => {});
      return true;
    },

    startDrag() {
      if (!this.ensure() || this.dragGain) return;
      const now = this.ctx.currentTime;
      const src = this.ctx.createBufferSource();
      src.buffer = this.noiseBuf;
      src.loop = true;
      const filter = this.ctx.createBiquadFilter();
      filter.type = 'bandpass';
      filter.frequency.setValueAtTime(160, now);
      filter.Q.setValueAtTime(2.6, now);
      const gain = this.ctx.createGain();
      gain.gain.setValueAtTime(0.0001, now);
      src.connect(filter);
      filter.connect(gain);
      gain.connect(this.ctx.destination);
      src.start(now);
      this.dragSrc = src;
      this.dragFilter = filter;
      this.dragGain = gain;
    },

    updateDrag(speedNorm, prog) {
      if (!this.dragGain || !this.ctx) return;
      const now = this.ctx.currentTime;
      this.dragGain.gain.setTargetAtTime(sim.soundEnabled ? Math.min(0.1, speedNorm * 0.08) : 0.0001, now, 0.04);
      this.dragFilter.frequency.setTargetAtTime(120 + prog * 280 + speedNorm * 380, now, 0.04);
    },

    stopDrag() {
      if (!this.dragGain || !this.ctx) return;
      const now = this.ctx.currentTime;
      this.dragGain.gain.setTargetAtTime(0.0001, now, 0.05);
      const src = this.dragSrc;
      setTimeout(() => { try { src && src.stop(); } catch (_) {} }, 150);
      this.dragSrc = null;
      this.dragFilter = null;
      this.dragGain = null;
    },

    playBlackHole() {
      if (!this.ensure()) return;
      const now = this.ctx.currentTime;
      const osc = this.ctx.createOscillator();
      const g = this.ctx.createGain();
      osc.type = 'sine';
      osc.frequency.setValueAtTime(124, now);
      osc.frequency.exponentialRampToValueAtTime(32, now + 0.85);
      g.gain.setValueAtTime(0.001, now);
      g.gain.linearRampToValueAtTime(0.22, now + 0.04);
      g.gain.exponentialRampToValueAtTime(0.0008, now + 1.15);
      osc.connect(g);
      g.connect(this.ctx.destination);
      osc.start(now);
      osc.stop(now + 1.2);

      const src = this.ctx.createBufferSource();
      src.buffer = this.noiseBuf;
      const f = this.ctx.createBiquadFilter();
      f.type = 'bandpass';
      f.Q.setValueAtTime(2.0, now);
      f.frequency.setValueAtTime(920, now);
      f.frequency.exponentialRampToValueAtTime(120, now + 0.95);
      const ng = this.ctx.createGain();
      ng.gain.setValueAtTime(0.001, now);
      ng.gain.linearRampToValueAtTime(0.11, now + 0.06);
      ng.gain.exponentialRampToValueAtTime(0.0008, now + 1.0);
      src.connect(f);
      f.connect(ng);
      ng.connect(this.ctx.destination);
      src.start(now);
      src.stop(now + 1.05);
    },

    playWhiteHole() {
      if (!this.ensure()) return;
      const now = this.ctx.currentTime;
      [261.63, 392.0, 523.25].forEach((freq, i) => {
        const osc = this.ctx.createOscillator();
        const g = this.ctx.createGain();
        osc.type = i % 2 === 0 ? 'sine' : 'triangle';
        osc.frequency.setValueAtTime(freq * 0.9, now);
        osc.frequency.exponentialRampToValueAtTime(freq, now + 0.22);
        g.gain.setValueAtTime(0.0001, now);
        g.gain.linearRampToValueAtTime(0.04 / (1 + i * 0.3), now + 0.06);
        g.gain.exponentialRampToValueAtTime(0.0001, now + 0.85);
        osc.connect(g);
        g.connect(this.ctx.destination);
        osc.start(now);
        osc.stop(now + 0.9);
      });
    },

    playSnap() {
      if (!this.ensure()) return;
      const now = this.ctx.currentTime;
      const osc = this.ctx.createOscillator();
      const g = this.ctx.createGain();
      osc.type = 'sine';
      osc.frequency.setValueAtTime(150, now);
      osc.frequency.exponentialRampToValueAtTime(84, now + 0.16);
      g.gain.setValueAtTime(0.001, now);
      g.gain.linearRampToValueAtTime(0.07, now + 0.02);
      g.gain.exponentialRampToValueAtTime(0.0005, now + 0.2);
      osc.connect(g);
      g.connect(this.ctx.destination);
      osc.start(now);
      osc.stop(now + 0.22);
    }
  };

  // ---------- Shared WebGL Singularity Switch Shader (Hero + Mini) ----------
  function createSwitchRenderer(canvasEl, padScale) {
    const gl = canvasEl && (
      canvasEl.getContext('webgl', { antialias: true, alpha: true, premultipliedAlpha: false })
      || canvasEl.getContext('experimental-webgl', { antialias: true, alpha: true })
    );
    if (!gl) return null;

    const compile = (type, src) => {
      const sh = gl.createShader(type);
      gl.shaderSource(sh, src);
      gl.compileShader(sh);
      if (!gl.getShaderParameter(sh, gl.COMPILE_STATUS)) {
        console.error(gl.getShaderInfoLog(sh));
        return null;
      }
      return sh;
    };
    const vs = compile(gl.VERTEX_SHADER, VERT_SRC);
    const fs = compile(gl.FRAGMENT_SHADER, SWITCH_FRAG_SRC);
    if (!vs || !fs) return null;

    const prog = gl.createProgram();
    gl.attachShader(prog, vs);
    gl.attachShader(prog, fs);
    gl.linkProgram(prog);
    if (!gl.getProgramParameter(prog, gl.LINK_STATUS)) return null;

    const buf = gl.createBuffer();
    gl.bindBuffer(gl.ARRAY_BUFFER, buf);
    gl.bufferData(gl.ARRAY_BUFFER, new Float32Array([-1, -1, 1, -1, -1, 1, 1, 1]), gl.STATIC_DRAW);
    const loc = gl.getAttribLocation(prog, 'a_pos');
    gl.enableVertexAttribArray(loc);
    gl.vertexAttribPointer(loc, 2, gl.FLOAT, false, 0, 0);

    const u = {};
    ['u_res', 'u_time', 'u_progress', 'u_darkness', 'u_hover', 'u_eclipseFlash', 'u_padScale'].forEach((k) => {
      u[k] = gl.getUniformLocation(prog, k);
    });

    return {
      canvas: canvasEl,
      gl,
      resize() {
        const rect = canvasEl.getBoundingClientRect();
        if (rect.width < 2 || rect.height < 2) return;
        const dpr = Math.min(window.devicePixelRatio || 1, 2);
        const w = Math.round(rect.width * dpr);
        const h = Math.round(rect.height * dpr);
        if (canvasEl.width !== w || canvasEl.height !== h) {
          canvasEl.width = w;
          canvasEl.height = h;
        }
        gl.viewport(0, 0, w, h);
      },
      render(hoverVal) {
        if (canvasEl.width < 2 || canvasEl.height < 2) return;
        gl.clearColor(0, 0, 0, 0);
        gl.clear(gl.COLOR_BUFFER_BIT);
        gl.useProgram(prog);
        gl.uniform2f(u.u_res, canvasEl.width, canvasEl.height);
        gl.uniform1f(u.u_time, sim.time);
        gl.uniform1f(u.u_progress, sim.progress);
        gl.uniform1f(u.u_darkness, sim.darkness);
        gl.uniform1f(u.u_hover, hoverVal);
        gl.uniform1f(u.u_eclipseFlash, sim.eclipseFlash);
        gl.uniform1f(u.u_padScale, padScale);
        gl.drawArrays(gl.TRIANGLE_STRIP, 0, 4);
      }
    };
  }

  const heroRenderer = heroEl ? createSwitchRenderer($('hero-gl'), 0.37) : null;
  const miniRenderer = miniEl ? createSwitchRenderer($('mini-gl'), 0.46) : null;

  // ---------- Full-Viewport Cosmic / Ceramic Background + Curved Vortex Particles ----------
  const MAX_PARTICLES = Math.max(420, Math.min(960, Math.round(window.innerWidth * window.innerHeight / 420)));
  const particles = [];

  function initParticles() {
    particles.length = 0;
    const maxD = Math.hypot(window.innerWidth, window.innerHeight) * 0.95;
    for (let i = 0; i < MAX_PARTICLES; i++) {
      const angle = Math.random() * Math.PI * 2;
      const rNorm = Math.pow(Math.random(), 0.64);
      const radius = 36 + rNorm * maxD;
      particles.push({
        angle, radius,
        angularVel: 0, radialVel: 0,
        size: 0.55 + Math.random() * 1.45,
        twinklePhase: Math.random() * Math.PI * 2,
        twinkleSpeed: 0.6 + Math.random() * 2.1,
        heat: 0,
        alpha: 0.18 + Math.random() * 0.78,
        prevAngle: angle, prevRadius: radius, hasPrev: false
      });
    }
  }

  const whiteMotes = Array.from({ length: 42 }, () => ({
    x: Math.random(),
    y: Math.random(),
    vx: (Math.random() - 0.5) * 0.015,
    vy: -0.008 - Math.random() * 0.014,
    r: 1.0 + Math.random() * 2.2,
    a: 0.12 + Math.random() * 0.25
  }));

  function heroVisible() {
    return !!(heroEl && greetingEl && chatViewEl && !greetingEl.hidden && !chatViewEl.hidden);
  }

  function updateBurstOrigin(sourceEl) {
    if (sourceEl) {
      const rect = sourceEl.getBoundingClientRect();
      if (rect.width > 0 && rect.height > 0) {
        sim.burstX = rect.left + rect.width * 0.72;
        sim.burstY = rect.top + rect.height * 0.5;
        return;
      }
    }
    sim.burstX = window.innerWidth * 0.58;
    sim.burstY = window.innerHeight * 0.42;
  }

  function triggerVortex(toBlackHole, sourceEl) {
    updateBurstOrigin(sourceEl);
    const maxD = Math.hypot(window.innerWidth, window.innerHeight) * 0.95;

    if (toBlackHole) {
      sim.eclipseFlash = 1.0;
      sim.shockwaves.push({
        x: sim.burstX, y: sim.burstY, r: 30, maxR: maxD * 0.9,
        alpha: 0.85, color: '255, 168, 86', speed: 1050
      });
      for (let i = 0; i < particles.length; i++) {
        const p = particles[i];
        const rNorm = Math.pow(Math.random(), 0.7);
        p.angle = Math.random() * Math.PI * 2;
        p.radius = 38 + rNorm * maxD;
        const invR = 1 / (0.28 + rNorm * 1.6);
        p.angularVel = (1.7 + Math.random() * 1.55) * invR;
        p.radialVel = -(100 + Math.random() * 200) * (0.35 + (1 - rNorm) * 0.85);
        p.heat = 0.65 + (1 - rNorm) * 0.48;
        p.hasPrev = false;
      }
    } else {
      sim.whiteFlash = 1.0;
      sim.shockwaves.push({
        x: sim.burstX, y: sim.burstY, r: 28, maxR: maxD * 0.95,
        alpha: 0.9, color: '255, 218, 138', speed: 1320
      });
      for (let i = 0; i < particles.length; i++) {
        const p = particles[i];
        const rNorm = Math.pow(Math.random(), 0.82);
        p.angle = Math.random() * Math.PI * 2;
        p.radius = 34 + rNorm * maxD * 0.72;
        p.angularVel = -(1.5 + Math.random() * 1.65) / (0.35 + rNorm * 1.35);
        p.radialVel = (280 + Math.random() * 480) * (0.5 + (1 - rNorm) * 0.7);
        p.heat = 0.86 + Math.random() * 0.24;
        p.hasPrev = false;
      }
    }
  }

  function renderBackground(dt) {
    if (!bgCtx) return;
    const w = window.innerWidth;
    const h = window.innerHeight;
    const dpr = Math.min(window.devicePixelRatio || 1, 2);
    bgCtx.setTransform(dpr, 0, 0, dpr, 0, 0);

    const dark = sim.darkness;
    // 1. Base cosmic void (#05060c) <-> warm ceramic alabaster (#f4f0e8)
    const r = Math.round(lerp(244, 5, dark));
    const g = Math.round(lerp(240, 6, dark));
    const b = Math.round(lerp(232, 12, dark));
    bgCtx.fillStyle = `rgb(${r},${g},${b})`;
    bgCtx.fillRect(0, 0, w, h);

    // 2. Ambient atmospheric glow anchored around the singularity
    const cx = sim.burstX;
    const cy = sim.burstY;
    const maxR = Math.max(w, h) * 0.88;

    if (dark < 0.99) {
      const la = (1 - dark) * 0.72;
      const grad = bgCtx.createRadialGradient(cx, cy, 24, cx, cy, maxR);
      grad.addColorStop(0, `rgba(255, 245, 212, ${la})`);
      grad.addColorStop(0.32, `rgba(255, 232, 188, ${la * 0.42})`);
      grad.addColorStop(0.7, `rgba(244, 238, 226, ${la * 0.1})`);
      grad.addColorStop(1, 'rgba(244, 240, 232, 0)');
      bgCtx.fillStyle = grad;
      bgCtx.fillRect(0, 0, w, h);

      // Delicate floating golden radiation motes in White Hole mode
      for (let i = 0; i < whiteMotes.length; i++) {
        const m = whiteMotes[i];
        m.x += m.vx * dt;
        m.y += m.vy * dt;
        if (m.y < -0.05) { m.y = 1.05; m.x = Math.random(); }
        if (m.x < -0.05) m.x = 1.05;
        if (m.x > 1.05) m.x = -0.05;
        bgCtx.fillStyle = `rgba(235, 178, 76, ${m.a * (1 - dark) * sim.density})`;
        bgCtx.beginPath();
        bgCtx.arc(m.x * w, m.y * h, m.r, 0, Math.PI * 2);
        bgCtx.fill();
      }
    }

    if (dark > 0.01) {
      // Multi-layered deep-space nebula (indigo + violet + warm accretion horizon hint)
      const da = dark * 0.52;
      const n1 = bgCtx.createRadialGradient(cx, cy, 30, cx, cy, maxR * 0.82);
      n1.addColorStop(0, `rgba(128, 78, 224, ${da * 0.34})`);
      n1.addColorStop(0.26, `rgba(52, 34, 118, ${da * 0.36})`);
      n1.addColorStop(0.58, `rgba(14, 20, 46, ${da * 0.28})`);
      n1.addColorStop(1, 'rgba(5, 6, 12, 0)');
      bgCtx.fillStyle = n1;
      bgCtx.fillRect(0, 0, w, h);

      const driftX = w * (0.78 + Math.sin(sim.time * 0.14) * 0.04);
      const driftY = h * (0.24 + Math.cos(sim.time * 0.11) * 0.04);
      const n2 = bgCtx.createRadialGradient(driftX, driftY, 10, driftX, driftY, maxR * 0.55);
      n2.addColorStop(0, `rgba(232, 118, 48, ${da * 0.18})`);
      n2.addColorStop(0.45, `rgba(74, 42, 128, ${da * 0.14})`);
      n2.addColorStop(1, 'rgba(5, 6, 12, 0)');
      bgCtx.fillStyle = n2;
      bgCtx.fillRect(0, 0, w, h);
    }

    // 3. Curved-Arc Vortex Embers & Orbiting Starfield
    const showP = dark > 0.015 || sim.whiteFlash > 0.015 || sim.eclipseFlash > 0.015;
    if (showP) {
      const activeCount = Math.min(particles.length, Math.round(particles.length * Math.min(sim.density, 1.0)));
      const maxD = Math.hypot(w, h) * 0.95;

      bgCtx.save();
      bgCtx.globalCompositeOperation = dark > 0.35 ? 'lighter' : 'source-over';
      bgCtx.lineCap = 'round';

      for (let i = 0; i < activeCount; i++) {
        const p = particles[i];
        p.prevAngle = p.angle;
        p.prevRadius = p.radius;

        p.angle += p.angularVel * dt;
        p.radius += p.radialVel * dt;
        p.angularVel *= Math.exp(-1.45 * dt);
        p.radialVel *= Math.exp(-2.05 * dt);
        p.heat *= Math.exp(-1.3 * dt);

        if (p.radius < 24) {
          p.radius = 48 + Math.random() * maxD * 0.9;
          p.hasPrev = false;
        } else if (p.radius > maxD * 1.15 && sim.target === 1) {
          p.radius = 48 + Math.random() * maxD * 0.78;
          p.hasPrev = false;
        }

        p.angle += (dark * 0.012 / (0.35 + (p.radius / maxD) * 1.6)) * dt;

        const x = cx + Math.cos(p.angle) * p.radius;
        const y = cy + Math.sin(p.angle) * p.radius;
        const twinkle = 0.5 + 0.5 * Math.sin(sim.time * p.twinkleSpeed + p.twinklePhase);
        const burstVis = Math.max(sim.eclipseFlash, sim.whiteFlash * 1.15);
        const alpha = clamp(p.alpha * Math.max(dark * twinkle, burstVis) * Math.min(sim.density, 1.35), 0, 1);

        if (alpha > 0.015) {
          const hVal = clamp(p.heat, 0, 1);
          let cr, cg, cb;
          if (hVal > 0.45) {
            const t = (hVal - 0.45) / 0.55;
            cr = Math.round(lerp(158, 255, t));
            cg = Math.round(lerp(116, 152, t));
            cb = Math.round(lerp(255, 68, t));
          } else {
            const t = hVal / 0.45;
            cr = Math.round(lerp(220, 158, t));
            cg = Math.round(lerp(232, 116, t));
            cb = Math.round(lerp(255, 255, t));
          }

          const px = cx + Math.cos(p.prevAngle) * p.prevRadius;
          const py = cy + Math.sin(p.prevAngle) * p.prevRadius;
          const spd = p.hasPrev ? Math.hypot(x - px, y - py) : 0;

          if (p.hasPrev && spd > 1.25) {
            const tailA = p.angle - (p.angle - p.prevAngle) * 2.15;
            const tailR = Math.max(24, p.radius - (p.radius - p.prevRadius) * 2.15);
            const midA = 0.5 * (p.angle + tailA);
            const midR = 0.5 * (p.radius + tailR);
            bgCtx.strokeStyle = `rgba(${cr},${cg},${cb},${alpha * 0.9})`;
            bgCtx.lineWidth = p.size * (0.68 + Math.min(spd * 0.034, 0.7));
            bgCtx.beginPath();
            bgCtx.moveTo(cx + Math.cos(tailA) * tailR, cy + Math.sin(tailA) * tailR);
            bgCtx.quadraticCurveTo(cx + Math.cos(midA) * midR, cy + Math.sin(midA) * midR, x, y);
            bgCtx.stroke();
          } else if (dark > 0.14) {
            bgCtx.fillStyle = `rgba(${cr},${cg},${cb},${alpha * 0.85})`;
            bgCtx.beginPath();
            bgCtx.arc(x, y, p.size * 0.56, 0, Math.PI * 2);
            bgCtx.fill();
          }
        }
        p.hasPrev = true;
      }
      bgCtx.restore();
    }

    // 4. Shockwaves
    if (sim.shockwaves.length > 0) {
      bgCtx.save();
      bgCtx.globalCompositeOperation = 'lighter';
      for (let i = sim.shockwaves.length - 1; i >= 0; i--) {
        const s = sim.shockwaves[i];
        s.r += s.speed * dt;
        s.speed *= Math.exp(-1.9 * dt);
        s.alpha *= Math.exp(-3.2 * dt);
        if (s.alpha < 0.01 || s.r > s.maxR) {
          sim.shockwaves.splice(i, 1);
          continue;
        }
        bgCtx.strokeStyle = `rgba(${s.color}, ${s.alpha * 0.36})`;
        bgCtx.lineWidth = 1.6 + s.alpha * 3.8;
        bgCtx.beginPath();
        bgCtx.arc(s.x, s.y, s.r, 0, Math.PI * 2);
        bgCtx.stroke();
      }
      bgCtx.restore();
    }
  }

  // ---------- Singularity Toggle State Sync + Pointer Binding (Hero & Mini) ----------
  function setAria(isBlack) {
    heroEl?.setAttribute('aria-checked', String(isBlack));
    miniEl?.setAttribute('aria-checked', String(isBlack));
  }

  function commitTarget(nextTarget, sourceEl, { notify = false, animate = true } = {}) {
    const prev = sim.target;
    sim.target = nextTarget;
    const isBlack = nextTarget === 1;
    setAria(isBlack);
    if (prev !== nextTarget) {
      if (animate) {
        triggerVortex(isBlack, sourceEl || (heroVisible() ? heroEl : miniEl));
        if (isBlack) audio.playBlackHole();
        else audio.playWhiteHole();
      }
      if (notify) onThemeChange(isBlack);
    }
  }

  function bindSwitchInteraction(el, sourceName) {
    if (!el) return;
    el.addEventListener('pointerdown', (e) => {
      if (e.button !== 0 && e.pointerType === 'mouse') return;
      e.preventDefault();
      try { el.setPointerCapture(e.pointerId); } catch {}
      sim.isDragging = true;
      sim.dragSource = sourceName;
      sim.dragMoved = false;
      sim.dragStartX = e.clientX;
      sim.lastDragX = e.clientX;
      sim.dragStartProg = sim.progress;
      sim.dragVelPx = 0;
      sim.velocity = 0;
      audio.startDrag();
    });

    el.addEventListener('pointermove', (e) => {
      if (!sim.isDragging || sim.dragSource !== sourceName) return;
      const dx = e.clientX - sim.dragStartX;
      if (Math.abs(dx) > 4) sim.dragMoved = true;

      const step = e.clientX - sim.lastDragX;
      sim.dragVelPx = lerp(sim.dragVelPx, step, 0.45);
      sim.lastDragX = e.clientX;

      const travel = Math.max(el.getBoundingClientRect().width * 0.54, 34);
      let raw = sim.dragStartProg + dx / travel;
      if (raw < 0) raw *= 0.2;
      if (raw > 1) raw = 1 + (raw - 1) * 0.2;
      sim.progress = clamp(raw, -0.08, 1.08);
      audio.updateDrag(clamp(Math.abs(sim.dragVelPx) / 24, 0, 1), clamp(sim.progress, 0, 1));
    });

    const end = (e) => {
      if (!sim.isDragging || sim.dragSource !== sourceName) return;
      sim.isDragging = false;
      sim.dragSource = null;
      audio.stopDrag();
      try { if (e && e.pointerId !== undefined) el.releasePointerCapture(e.pointerId); } catch {}

      if (!sim.dragMoved) {
        commitTarget(sim.target === 0 ? 1 : 0, el, { notify: true });
        return;
      }
      const next = (sim.progress + sim.dragVelPx * 0.015) >= 0.52 ? 1 : 0;
      if (next === sim.target) audio.playSnap();
      commitTarget(next, el, { notify: true });
    };

    el.addEventListener('pointerup', end);
    el.addEventListener('pointercancel', end);
    el.addEventListener('pointerenter', () => {
      if (sourceName === 'hero') sim.isHoverHero = true;
      else sim.isHoverMini = true;
    });
    el.addEventListener('pointerleave', () => {
      if (sourceName === 'hero') sim.isHoverHero = false;
      else sim.isHoverMini = false;
    });
    el.addEventListener('keydown', (e) => {
      if (e.key === ' ' || e.key === 'Enter') {
        e.preventDefault();
        commitTarget(sim.target === 0 ? 1 : 0, el, { notify: true });
      }
    });
  }

  bindSwitchInteraction(heroEl, 'hero');
  bindSwitchInteraction(miniEl, 'mini');

  // ---------- Resize & Animation Loop ----------
  function resize() {
    if (bgCanvas && bgCtx) {
      const dpr = Math.min(window.devicePixelRatio || 1, 2);
      bgCanvas.width = Math.round(window.innerWidth * dpr);
      bgCanvas.height = Math.round(window.innerHeight * dpr);
    }
    heroRenderer?.resize();
    miniRenderer?.resize();
    updateBurstOrigin(heroVisible() ? heroEl : miniEl);
    if (particles.length === 0) initParticles();
  }

  let lastTime = performance.now();
  let started = false;
  function tick(now) {
    const dt = Math.min((now - lastTime) / 1000, 0.05);
    lastTime = now;
    sim.time += dt;

    if (!sim.isDragging) {
      const force = (sim.target - sim.progress) * 175;
      sim.velocity = (sim.velocity + force * dt) * Math.exp(-14.2 * dt);
      sim.progress += sim.velocity * dt;
      if (Math.abs(sim.target - sim.progress) < 0.0004 && Math.abs(sim.velocity) < 0.0004) {
        sim.progress = sim.target;
        sim.velocity = 0;
      }
    }

    const targetDark = smoothstep(0.32, 0.94, clamp(sim.progress, 0, 1));
    sim.darkness = lerp(sim.darkness, targetDark, 1 - Math.exp(-12 * dt));
    sim.hoverHero = lerp(sim.hoverHero, sim.isHoverHero ? 1 : 0, 1 - Math.exp(-10 * dt));
    sim.hoverMini = lerp(sim.hoverMini, sim.isHoverMini ? 1 : 0, 1 - Math.exp(-10 * dt));
    sim.eclipseFlash *= Math.exp(-2.3 * dt);
    sim.whiteFlash *= Math.exp(-2.7 * dt);

    renderBackground(dt);
    miniRenderer?.render(sim.hoverMini);
    if (heroRenderer && heroVisible()) heroRenderer.render(sim.hoverHero);

    requestAnimationFrame(tick);
  }

  return {
    start() {
      if (started) return;
      started = true;
      lastTime = performance.now();
      requestAnimationFrame(tick);
    },
    resize,
    syncTheme(dark) {
      commitTarget(dark ? 1 : 0, null, { notify: false, animate: true });
    },
    setDensity(value) {
      sim.density = clamp(Number(value) || 1, 0.2, 2);
    },
    setSoundEnabled(enabled) {
      sim.soundEnabled = !!enabled;
      if (!sim.soundEnabled) audio.stopDrag();
    }
  };
}
