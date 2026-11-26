/* Slider — sliding-block puzzle (web / iPhone version). */
"use strict";

const W = 4, H = 5, GOAL_X = 1, GOAL_Y = 3;
const GREEN = "#3ddc3d";

// ===================================================================== storage
const store = {
  get(k, d) { try { const v = localStorage.getItem("slider." + k); return v === null ? d : JSON.parse(v); } catch (e) { return d; } },
  set(k, v) { try { localStorage.setItem("slider." + k, JSON.stringify(v)); } catch (e) {} },
};
const best = (i) => store.get("best_" + i, 0);
const solvedCount = () => LEVELS.reduce((n, _, i) => n + (best(i) > 0 ? 1 : 0), 0);
function firstUnsolved() { let i = 0; while (i < LEVELS.length && best(i) > 0) i++; return i; }
const unlocked = (i) => i <= firstUnsolved() + 2 || best(i) > 0;
function starsFor(moves, min) { if (!moves) return 0; if (moves <= min) return 3; if (moves <= Math.floor(min * 3 / 2) + 2) return 2; return 1; }
const stars = (i) => starsFor(best(i), LEVELS[i][0]);

// ===================================================================== solver
function parse(board) {
  const seen = {}, out = [];
  for (let i = 0; i < board.length; i++) {
    const c = board[i];
    if (c === "." || seen[c]) continue;
    seen[c] = true;
    let x0 = 9, y0 = 9, x1 = -1, y1 = -1;
    for (let j = 0; j < board.length; j++) if (board[j] === c) {
      const x = j % W, y = (j / W) | 0;
      x0 = Math.min(x0, x); y0 = Math.min(y0, y); x1 = Math.max(x1, x); y1 = Math.max(y1, y);
    }
    out.push([x0, y0, x1 - x0 + 1, y1 - y0 + 1]);
  }
  return out;
}
const copy = (p) => p.map((q) => q.slice());
function key(p) {
  const g = new Array(W * H).fill(".");
  for (const q of p) {
    const t = q[2] === 2 && q[3] === 2 ? "A" : q[2] === 1 && q[3] === 2 ? "V" : q[2] === 2 ? "H" : "S";
    for (let dy = 0; dy < q[3]; dy++) for (let dx = 0; dx < q[2]; dx++) g[(q[1] + dy) * W + q[0] + dx] = t;
  }
  return g.join("");
}
function solved(p) { for (const q of p) if (q[2] === 2 && q[3] === 2) return q[0] === GOAL_X && q[1] === GOAL_Y; return false; }
function canMove(p, i, dx, dy) {
  const q = p[i], nx = q[0] + dx, ny = q[1] + dy;
  if (nx < 0 || ny < 0 || nx + q[2] > W || ny + q[3] > H) return false;
  for (let j = 0; j < p.length; j++) {
    if (j === i) continue;
    const o = p[j];
    if (nx < o[0] + o[2] && o[0] < nx + q[2] && ny < o[1] + o[3] && o[1] < ny + q[3]) return false;
  }
  return true;
}
const DIRS = [[1, 0], [-1, 0], [0, 1], [0, -1]];
/** BFS; returns {distance, first:[piece,dx,dy]} (one move = one cell). */
function solve(start) {
  if (solved(start)) return { distance: 0, first: null };
  const seen = new Map([[key(start), null]]);
  let frontier = [[start, null]], d = 0;
  while (frontier.length) {
    d++;
    const next = [];
    for (const [s, fm] of frontier) {
      for (let i = 0; i < s.length; i++) for (const [dx, dy] of DIRS) {
        if (!canMove(s, i, dx, dy)) continue;
        const n = copy(s); n[i][0] += dx; n[i][1] += dy;
        const k = key(n);
        if (seen.has(k)) continue;
        const f = fm || [i, dx, dy];
        seen.set(k, f);
        if (solved(n)) return { distance: d, first: f };
        next.push([n, f]);
      }
    }
    frontier = next;
  }
  return { distance: -1, first: null };
}

// ===================================================================== audio (Web Audio)
const audio = {
  ctx: null, buffers: {}, music: null, musicGain: null, unlocked: false,
  sfxOn() { return store.get("sfx", true); },
  musicOn() { return store.get("music", true); },
  async init() {
    const AC = window.AudioContext || window.webkitAudioContext;
    if (!AC) return;
    this.ctx = new AC();
    this.musicGain = this.ctx.createGain();
    this.musicGain.gain.value = 0.35;
    this.musicGain.connect(this.ctx.destination);
    const files = { clack1: "audio/clack1.wav", clack2: "audio/clack2.wav", clack3: "audio/clack3.wav", win: "audio/win.wav", music: "audio/music.m4a" };
    await Promise.all(Object.entries(files).map(async ([k, url]) => {
      try {
        const data = await (await fetch(url)).arrayBuffer();
        this.buffers[k] = await new Promise((res, rej) => this.ctx.decodeAudioData(data, res, rej));
      } catch (e) { /* missing audio is not fatal */ }
    }));
    if (this.unlocked) this.startMusic();
  },
  /** iOS only allows audio after a user gesture. */
  unlock() {
    if (!this.ctx) return;
    if (this.ctx.state !== "running") this.ctx.resume();
    if (!this.unlocked) {
      this.unlocked = true;
      const b = this.ctx.createBuffer(1, 1, 22050), s = this.ctx.createBufferSource();
      s.buffer = b; s.connect(this.ctx.destination); s.start(0);
      this.startMusic();
    }
  },
  play(name, vol, rate) {
    if (!this.ctx || !this.buffers[name] || !this.sfxOn()) return;
    const s = this.ctx.createBufferSource(), g = this.ctx.createGain();
    s.buffer = this.buffers[name]; s.playbackRate.value = rate || 1; g.gain.value = vol;
    s.connect(g); g.connect(this.ctx.destination); s.start();
  },
  move(cells) {
    this.play("clack" + (1 + Math.floor(Math.random() * 3)), Math.min(1, 0.75 + 0.1 * cells), 0.94 + Math.random() * 0.14);
  },
  win() { this.play("win", 0.9, 1); },
  startMusic() {
    if (!this.ctx || this.music || !this.musicOn() || !this.unlocked || !this.buffers.music) return;
    const b = this.buffers.music, loopLen = 53.3333;
    const s = this.ctx.createBufferSource();
    s.buffer = b; s.loop = true;
    const extra = Math.max(0, b.duration - loopLen);
    s.loopStart = Math.min(extra, 0.05); s.loopEnd = s.loopStart + Math.min(loopLen, b.duration);
    s.connect(this.musicGain); s.start(0, s.loopStart);
    this.music = s;
  },
  stopMusic() { if (this.music) { try { this.music.stop(); } catch (e) {} this.music = null; } },
  setMusic(on) { store.set("music", on); if (on) this.startMusic(); else this.stopMusic(); },
  setSfx(on) { store.set("sfx", on); },
};
document.addEventListener("visibilitychange", () => {
  if (!audio.ctx) return;
  if (document.hidden) audio.ctx.suspend(); else if (audio.unlocked) audio.ctx.resume();
});
["pointerdown", "touchend", "click"].forEach((ev) => window.addEventListener(ev, () => audio.unlock(), { capture: true, passive: true }));

// ===================================================================== drawing helpers
function rr(c, x, y, w, h, r) {
  r = Math.min(r, w / 2, h / 2);
  c.beginPath();
  c.moveTo(x + r, y);
  c.arcTo(x + w, y, x + w, y + h, r);
  c.arcTo(x + w, y + h, x, y + h, r);
  c.arcTo(x, y + h, x, y, r);
  c.arcTo(x, y, x + w, y, r);
  c.closePath();
}
function lin(c, x0, y0, x1, y1, stops) {
  const g = c.createLinearGradient(x0, y0, x1, y1);
  stops.forEach((s, i) => Array.isArray(s) ? g.addColorStop(s[0], s[1]) : g.addColorStop(i / (stops.length - 1), s));
  return g;
}
/** Glow by stroking with a blurred shadow. */
function glowStroke(c, color, blur, width) {
  c.save();
  c.shadowColor = color; c.shadowBlur = blur;
  c.strokeStyle = color; c.lineWidth = width;
  c.stroke();
  c.stroke();
  c.restore();
}

// ===================================================================== background canvas
const bgCanvas = document.getElementById("bg");
function drawBackground() {
  const dpr = Math.min(window.devicePixelRatio || 1, 3);
  const w = window.innerWidth, h = window.innerHeight;
  bgCanvas.width = w * dpr; bgCanvas.height = h * dpr;
  const c = bgCanvas.getContext("2d");
  c.setTransform(dpr, 0, 0, dpr, 0, 0);
  c.fillStyle = lin(c, 0, 0, 0, h, ["#0c2352", [0.5, "#081736"], [1, "#040b1f"]]);
  c.fillRect(0, 0, w, h);
  const rg = c.createRadialGradient(w / 2, h * 0.42, 0, w / 2, h * 0.42, w * 0.9);
  rg.addColorStop(0, "rgba(43,92,200,.33)"); rg.addColorStop(1, "rgba(43,92,200,0)");
  c.fillStyle = rg; c.fillRect(0, 0, w, h);
  // perspective grid
  c.strokeStyle = "rgba(47,107,255,.10)"; c.lineWidth = 1;
  const hy = h * 0.86;
  for (let i = -6; i <= 6; i++) { c.beginPath(); c.moveTo(w / 2 + i * w * 0.06, hy); c.lineTo(w / 2 + i * w * 0.3, h); c.stroke(); }
  for (let i = 0; i < 4; i++) { const y = hy + (h - hy) * (i * i + 1) / 17; c.beginPath(); c.moveTo(0, y); c.lineTo(w, y); c.stroke(); }
  // swooshes
  const sw = (pts, color, core, width) => {
    c.beginPath(); c.moveTo(pts[0], pts[1]); c.bezierCurveTo(pts[2], pts[3], pts[4], pts[5], pts[6], pts[7]);
    glowStroke(c, color, 18, width * 2);
    c.strokeStyle = core; c.lineWidth = width; c.stroke();
  };
  sw([-w * .05, h * .075, w * .18, h * .02, w * .35, h * .05, w * .62, -h * .01], "rgba(79,195,255,.45)", "rgba(138,216,255,.7)", 1.5);
  sw([-w * .05, h * .885, w * .2, h * .9, w * .45, h * .97, w * 1.05, h * .905], "rgba(255,154,31,.5)", "rgba(255,210,122,.85)", 1.7);
  sw([-w * .05, h * .93, w * .3, h * .99, w * .7, h * .9, w * 1.05, h * .95], "rgba(79,195,255,.35)", "rgba(136,204,255,.6)", 1.3);
}
window.addEventListener("resize", () => { drawBackground(); if (current && current.resize) current.resize(); });

// ===================================================================== board
const PIECE = {
  big:   { light: "#ff6a5c", base: "#e5211b", dark: "#8e0e0b", edge: "#b3140f", rim: "#ff9c90", glow: "#ff5a4e" },
  small: { light: "#ffe45c", base: "#ffc107", dark: "#9a6500", edge: "#d99100", rim: "#fff1a6", glow: "#ffd54f" },
  long:  { light: "#4fa3ff", base: "#1e63f0", dark: "#0b2c86", edge: "#1546b8", rim: "#8fcbff", glow: "#4fc3ff" },
};
const kind = (q) => (q[2] === 2 && q[3] === 2 ? "big" : q[2] === 1 && q[3] === 1 ? "small" : "long");
const easeOut = (t) => 1 - (1 - t) * (1 - t);

class Board {
  constructor(wrap, pieces, opts = {}) {
    this.wrap = wrap;
    this.canvas = document.createElement("canvas");
    wrap.appendChild(this.canvas);
    this.c = this.canvas.getContext("2d");
    this.pieces = pieces;
    this.locked = !!opts.locked || solved(pieces);
    this.onMove = opts.onMove || (() => {});
    this.onSolved = opts.onSolved || (() => {});
    this.drag = null;     // {i, axis, sx, sy, off, min, max}
    this.snap = null;     // {i, axis, from, t0}
    this.glow = null;     // {i, t0}
    this.hint = null;     // {i, dx, dy, t0}
    this.exit = null;     // {i, t0}
    this.resize();
    if (!opts.locked) this.bindInput();
    this.loop = this.loop.bind(this);
    this.raf = requestAnimationFrame(this.loop);
  }
  destroy() { cancelAnimationFrame(this.raf); this.dead = true; }
  setPieces(p) { this.pieces = p; this.drag = this.snap = this.glow = this.hint = this.exit = null; this.locked = solved(p); this.dirty = true; }
  resize() {
    const r = this.wrap.getBoundingClientRect();
    const dpr = Math.min(window.devicePixelRatio || 1, 3);
    this.w = r.width; this.h = r.height;
    this.canvas.width = Math.max(1, r.width * dpr); this.canvas.height = Math.max(1, r.height * dpr);
    this.c.setTransform(dpr, 0, 0, dpr, 0, 0);
    const cell = Math.min(this.w / 4.75, this.h / 6.3);
    this.cell = cell; this.frame = cell * 0.3; this.lip = cell * 0.78; this.pad = cell * 0.035;
    this.ox = (this.w - cell * W) / 2;
    this.oy = (this.h - (this.frame + H * cell + this.lip)) / 2 + this.frame;
    this.dirty = true;
  }
  showHint(i, dx, dy) { this.hint = { i, dx, dy, t0: performance.now() }; }

  // ------------------------------------------------------------- input
  bindInput() {
    const cv = this.canvas;
    const pos = (e) => { const r = cv.getBoundingClientRect(); return [e.clientX - r.left, e.clientY - r.top]; };
    cv.addEventListener("pointerdown", (e) => {
      if (this.locked || this.snap || this.exit) return;
      const [x, y] = pos(e);
      const cx = Math.floor((x - this.ox) / this.cell), cy = Math.floor((y - this.oy) / this.cell);
      const i = this.pieces.findIndex((q) => cx >= q[0] && cx < q[0] + q[2] && cy >= q[1] && cy < q[1] + q[3]);
      if (i < 0) return;
      cv.setPointerCapture(e.pointerId);
      this.drag = { i, axis: -1, sx: x, sy: y, off: 0, min: 0, max: 0, id: e.pointerId };
      e.preventDefault();
    });
    cv.addEventListener("pointermove", (e) => {
      const d = this.drag;
      if (!d || e.pointerId !== d.id) return;
      const [x, y] = pos(e);
      const ddx = x - d.sx, ddy = y - d.sy;
      if (d.axis < 0) {
        if (Math.max(Math.abs(ddx), Math.abs(ddy)) < this.cell * 0.12) return;
        let ax = Math.abs(ddx) > Math.abs(ddy) ? 0 : 1;
        let neg = this.free(d.i, ax, -1), posv = this.free(d.i, ax, 1);
        if (neg + posv === 0) {
          const n2 = this.free(d.i, 1 - ax, -1), p2 = this.free(d.i, 1 - ax, 1);
          if (n2 + p2 === 0) return;
          ax = 1 - ax; neg = n2; posv = p2;
        }
        d.axis = ax; d.min = -neg * this.cell; d.max = posv * this.cell;
      }
      d.off = Math.max(d.min, Math.min(d.max, d.axis === 0 ? ddx : ddy));
      this.dirty = true;
    });
    const end = (e) => {
      const d = this.drag;
      if (!d || e.pointerId !== d.id) return;
      this.drag = null;
      if (d.axis < 0) { this.dirty = true; return; }
      const cells = Math.round(d.off / this.cell);
      this.pieces[d.i][d.axis] += cells;
      this.snap = { i: d.i, axis: d.axis, from: d.off - cells * this.cell, t0: performance.now(), cells };
    };
    cv.addEventListener("pointerup", end);
    cv.addEventListener("pointercancel", end);
  }
  free(i, axis, dir) {
    const q = this.pieces[i], x0 = q[0], y0 = q[1];
    const dx = axis === 0 ? dir : 0, dy = axis === 1 ? dir : 0;
    let n = 0;
    while (canMove(this.pieces, i, dx, dy)) { q[0] += dx; q[1] += dy; n++; }
    q[0] = x0; q[1] = y0;
    return n;
  }

  // ------------------------------------------------------------- loop
  loop(now) {
    if (this.dead) return;
    let animating = false;
    if (this.snap) {
      const t = Math.min(1, (now - this.snap.t0) / 110);
      this.snap.cur = this.snap.from * (1 - easeOut(t));
      animating = true;
      if (t >= 1) {
        const s = this.snap; this.snap = null;
        if (s.cells !== 0) {
          this.hint = null;
          this.glow = { i: s.i, t0: now };
          this.onMove(s.i, s.axis, s.cells);
          if (solved(this.pieces)) {
            this.locked = true;
            this.exit = { i: this.pieces.findIndex((q) => q[2] === 2 && q[3] === 2), t0: now + 120 };
          }
        }
      }
    }
    if (this.glow) { if (now - this.glow.t0 > 650) this.glow = null; animating = true; }
    if (this.hint) { if (now - this.hint.t0 > 2200) this.hint = null; animating = true; }
    if (this.exit) {
      const t = Math.max(0, Math.min(1, (now - this.exit.t0) / 650));
      this.exit.cur = t * t * this.cell * 2.6;
      animating = true;
      if (t >= 1 && !this.exit.done) { this.exit.done = true; this.onSolved(); }
    }
    if (animating || this.dirty || this.drag) { this.draw(now); this.dirty = false; }
    this.raf = requestAnimationFrame(this.loop);
  }

  // ------------------------------------------------------------- render
  draw(now) {
    const c = this.c, cell = this.cell, ox = this.ox, oy = this.oy, bw = W * cell, bh = H * cell;
    c.clearRect(0, 0, this.w, this.h);
    // frame
    const fr = cell * 0.36;
    rr(c, ox - this.frame, oy - this.frame, bw + 2 * this.frame, bh + this.frame + this.lip, fr);
    c.save(); c.shadowColor = "rgba(255,167,38,.8)"; c.shadowBlur = cell * 0.28;
    c.fillStyle = lin(c, 0, oy - this.frame, 0, oy + bh + this.lip, ["#1a2e5c", "#0d1a3a"]); c.fill(); c.restore();
    c.lineWidth = cell * 0.035;
    c.strokeStyle = lin(c, 0, oy - this.frame, 0, oy + bh + this.lip, ["#ffd27a", "#8a6a3a", "#ffb547"]); c.stroke();
    rr(c, ox - this.frame + cell * .06, oy - this.frame + cell * .06, bw + 2 * this.frame - cell * .12, bh + this.frame + this.lip - cell * .12, fr * .8);
    c.lineWidth = cell * 0.015; c.strokeStyle = "rgba(61,107,196,.33)"; c.stroke();
    // tray
    rr(c, ox - cell * .03, oy - cell * .03, bw + cell * .06, bh + cell * .06, cell * .16);
    c.fillStyle = lin(c, 0, oy, 0, oy + bh, ["#07112a", "#0a1734"]); c.fill();
    c.lineWidth = cell * .02; c.strokeStyle = "#1c3566"; c.stroke();
    c.fillStyle = "#1b3263";
    for (let x = 0; x <= W; x++) for (let y = 0; y <= H; y++) {
      if ((x === 0 || x === W) && (y === 0 || y === H)) continue;
      c.beginPath(); c.arc(ox + x * cell, oy + y * cell, cell * .035, 0, 7); c.fill();
    }
    // goal
    const gx = ox + cell * GOAL_X, gy = oy + cell * GOAL_Y, gp = this.pad * 1.5;
    rr(c, gx + gp, gy + gp, 2 * cell - 2 * gp, 2 * cell - 2 * gp, cell * .16);
    c.fillStyle = "rgba(16,192,64,.13)"; c.fill();
    glowStroke(c, "rgba(61,220,61,.8)", cell * .18, cell * .04);
    c.strokeStyle = GREEN; c.lineWidth = cell * .04; c.stroke();
    const gcx = gx + cell, gcy = gy + cell * 1.05, ts = cell * .55;
    c.beginPath(); c.moveTo(gcx, gcy - ts); c.lineTo(gcx + ts * .95, gcy + ts * .62); c.lineTo(gcx - ts * .95, gcy + ts * .62); c.closePath();
    c.lineJoin = "round";
    glowStroke(c, "rgba(61,220,61,.7)", cell * .14, cell * .04);
    c.strokeStyle = GREEN; c.lineWidth = cell * .04; c.stroke();
    // exit bar
    const ey = oy + bh + this.lip * .42;
    rr(c, ox + cell * .55, ey - cell * .13, bw - cell * 1.1, cell * .26, cell * .13);
    c.fillStyle = "#050b1c"; c.fill(); c.lineWidth = cell * .015; c.strokeStyle = "#2a4580"; c.stroke();
    rr(c, ox + cell * .59, ey - cell * .09, bw - cell * 1.18, cell * .18, cell * .09);
    c.save(); c.shadowColor = "rgba(61,220,61,.9)"; c.shadowBlur = cell * .2;
    c.fillStyle = lin(c, 0, ey - cell * .09, 0, ey + cell * .09, ["#8cff6a", "#1fbf2a"]); c.fill(); c.restore();

    // pieces
    c.save();
    c.beginPath(); c.rect(ox - this.frame, oy - this.frame, bw + 2 * this.frame, bh + this.frame + cell * .04); c.clip();
    const special = new Set();
    const d = this.drag, s = this.snap, g = this.glow, ex = this.exit;
    if (d) special.add(d.i); if (s) special.add(s.i); if (g) special.add(g.i); if (ex) special.add(ex.i);
    this.pieces.forEach((_, i) => { if (!special.has(i)) this.piece(i, 0, 0); });
    const glowLevel = g ? 1 - easeOut(Math.min(1, (now - g.t0) / 650)) : 0;
    if (g && (!s || s.i !== g.i) && (!d || d.i !== g.i) && (!ex || ex.i !== g.i)) this.lit(g.i, 0, 0, glowLevel);
    if (ex) this.lit(ex.i, 0, ex.cur || 0, g && g.i === ex.i ? glowLevel : 0);
    if (s) this.lit(s.i, s.axis === 0 ? s.cur || 0 : 0, s.axis === 1 ? s.cur || 0 : 0, 0.8);
    if (d) this.lit(d.i, d.axis === 0 ? d.off : 0, d.axis === 1 ? d.off : 0, d.axis >= 0 ? 0.8 : 0);
    c.restore();

    if (this.hint) this.drawHint(now);
  }

  lit(i, dx, dy, level) {
    if (level > 0.01) this.halo(i, dx, dy, level);
    this.piece(i, dx, dy);
    if (level > 0.01) this.rim(i, dx, dy, level);
  }
  rect(i, dx, dy) {
    const q = this.pieces[i], cell = this.cell, pad = this.pad;
    return [this.ox + q[0] * cell + pad + dx, this.oy + q[1] * cell + pad + dy, q[2] * cell - 2 * pad, q[3] * cell - 2 * pad];
  }
  halo(i, dx, dy, level) {
    const c = this.c, [x, y, w, h] = this.rect(i, dx, dy), col = PIECE[kind(this.pieces[i])].glow;
    c.save();
    c.globalAlpha = level;
    c.shadowColor = col; c.shadowBlur = this.cell * (0.35 + 0.35 * level);
    rr(c, x, y, w, h, this.cell * .16);
    c.fillStyle = col; c.fill(); c.fill();
    c.restore();
  }
  rim(i, dx, dy, level) {
    const c = this.c, [x, y, w, h] = this.rect(i, dx, dy);
    rr(c, x, y, w, h, this.cell * .16);
    c.save();
    c.globalAlpha = level;
    c.fillStyle = "rgba(255,255,255,.18)"; c.fill();
    c.strokeStyle = "#fff"; c.globalAlpha = level * 0.75; c.lineWidth = this.cell * .045; c.stroke();
    c.restore();
  }

  piece(i, dx, dy) {
    const c = this.c, cell = this.cell, q = this.pieces[i], k = kind(q), P = PIECE[k];
    let [l, t, w, h] = this.rect(i, dx, dy);
    const r = l + w, b = t + h, rad = cell * .16, depth = cell * .06, fb = b - depth;
    // shadow
    c.save(); c.shadowColor = "rgba(0,0,0,.55)"; c.shadowBlur = cell * .12; c.shadowOffsetY = cell * .05;
    rr(c, l, t + depth, w, h - depth, rad); c.fillStyle = P.dark; c.fill(); c.restore();
    // face
    rr(c, l, t, w, fb - t, rad);
    c.fillStyle = lin(c, l, t, l + w * .3, fb, [P.light, P.base]); c.fill();
    rr(c, l + cell * .012, t + cell * .012, w - cell * .024, fb - t - cell * .024, rad * .9);
    c.lineWidth = cell * .025; c.strokeStyle = lin(c, 0, t, 0, fb, [P.rim, P.edge]); c.stroke();
    const cx = (l + r) / 2, cy = (t + fb) / 2, inn = cell * .12;
    c.lineJoin = "round"; c.lineCap = "round";
    if (k === "big") {
      rr(c, l + inn, t + inn, w - 2 * inn, fb - t - 2 * inn, rad * .8);
      c.fillStyle = lin(c, l + inn, t + inn, r - inn, fb - inn, ["#ff4a3e", "#d41a15"]); c.fill();
      c.lineWidth = cell * .03; c.strokeStyle = "rgba(255,154,143,.6)"; c.stroke();
      const s = cell * .56, ty = cy + cell * .05;
      const tri = () => { c.beginPath(); c.moveTo(cx, ty - s); c.lineTo(cx + s * .98, ty + s * .66); c.lineTo(cx - s * .98, ty + s * .66); c.closePath(); };
      c.save(); c.translate(0, cell * .025); tri(); c.lineWidth = cell * .12; c.strokeStyle = "#b3140f"; c.stroke(); c.restore();
      tri(); c.lineWidth = cell * .1; c.strokeStyle = "#ff7a6e"; c.stroke();
      c.lineWidth = cell * .035; c.strokeStyle = "#e0251f"; c.stroke();
    } else if (k === "small") {
      const a = inn * .55, L = l + a, T = t + a, R = r - a, B = fb - a;
      rr(c, L, T, R - L, B - T, rad * .6);
      c.lineWidth = cell * .022; c.strokeStyle = "rgba(179,115,0,.6)"; c.stroke();
      c.beginPath(); c.moveTo(L + cell * .03, T + cell * .03); c.lineTo(R - cell * .03, B - cell * .03);
      c.moveTo(R - cell * .03, T + cell * .03); c.lineTo(L + cell * .03, B - cell * .03); c.stroke();
      const rr2 = cell * .17;
      c.beginPath(); c.arc(cx, cy, rr2, 0, 7);
      c.fillStyle = lin(c, 0, cy - rr2, 0, cy + rr2, ["#ffe979", "#f0a800"]); c.fill();
      c.lineWidth = cell * .035; c.strokeStyle = "#c98600"; c.stroke();
      c.beginPath(); c.arc(cx, cy, rr2 * .45, 0, 7); c.lineWidth = cell * .03; c.stroke();
      c.beginPath(); c.arc(cx - rr2 * .35, cy - rr2 * .4, rr2 * .18, 0, 7); c.fillStyle = "rgba(255,255,255,.53)"; c.fill();
    } else {
      const gg = cell * .15;
      let gx0, gy0, gw, gh;
      if (q[3] === 2) { gx0 = cx - gg; gy0 = t + inn * 1.4; gw = 2 * gg; gh = fb - t - inn * 2.8; }
      else { gx0 = l + inn * 1.4; gy0 = cy - gg; gw = w - inn * 2.8; gh = 2 * gg; }
      rr(c, gx0, gy0, gw, gh, gg);
      c.fillStyle = lin(c, gx0, gy0, gx0 + gw, gy0 + gh, ["#1550d0", "#2d7bff"]); c.fill();
      c.lineWidth = cell * .045; c.strokeStyle = "#0e3a9e"; c.stroke();
      rr(c, gx0 - cell * .035, gy0 - cell * .035, gw + cell * .07, gh + cell * .07, gg * 1.2);
      c.lineWidth = cell * .02; c.strokeStyle = "rgba(153,208,255,.53)"; c.stroke();
    }
    // gloss
    const gh2 = Math.min(cell * .32, (fb - t) * .3);
    rr(c, l + rad * .5, t + cell * .03, w - rad, gh2, rad * .7);
    c.fillStyle = lin(c, 0, t + cell * .03, 0, t + cell * .03 + gh2, ["rgba(255,255,255,.33)", "rgba(255,255,255,0)"]); c.fill();
    rr(c, l + cell * .07, t + cell * .05, cell * .19, cell * .05, cell * .03);
    c.fillStyle = "rgba(255,255,255,.6)"; c.fill();
  }

  drawHint(now) {
    const c = this.c, cell = this.cell, hnt = this.hint, q = this.pieces[hnt.i];
    const a = Math.min(1, (1 - (now - hnt.t0) / 2200) * 1.5);
    const l = this.ox + q[0] * cell, t = this.oy + q[1] * cell, r = l + q[2] * cell, b = t + q[3] * cell;
    c.save();
    c.globalAlpha = Math.max(0, a);
    rr(c, l + this.pad, t + this.pad, r - l - 2 * this.pad, b - t - 2 * this.pad, cell * .16);
    glowStroke(c, "rgba(255,224,130,.9)", cell * .3, cell * .05);
    c.strokeStyle = "#fff3c4"; c.lineWidth = cell * .05; c.stroke();
    const cx = (l + r) / 2, cy = (t + b) / 2, ex = cx + hnt.dx * cell * .85, ey = cy + hnt.dy * cell * .85;
    c.lineCap = "round";
    c.beginPath(); c.moveTo(cx, cy); c.lineTo(ex, ey);
    c.lineWidth = cell * .14; c.strokeStyle = "rgba(58,37,0,.5)"; c.stroke();
    c.lineWidth = cell * .1; c.strokeStyle = "#ffe27a"; c.stroke();
    const hs = cell * .28;
    c.beginPath(); c.moveTo(ex + hnt.dx * hs, ey + hnt.dy * hs); c.lineTo(ex - hnt.dy * hs, ey + hnt.dx * hs); c.lineTo(ex + hnt.dy * hs, ey - hnt.dx * hs); c.closePath();
    c.fillStyle = "#ffe27a"; c.fill();
    c.restore();
  }
}

// ===================================================================== SVG icons
const GRAD = '<defs><linearGradient id="gold" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#ffe27a"/><stop offset="1" stop-color="#d98a00"/></linearGradient></defs>';
const svgDefs = document.createElementNS("http://www.w3.org/2000/svg", "svg");
svgDefs.setAttribute("width", "0"); svgDefs.setAttribute("height", "0"); svgDefs.style.position = "absolute";
svgDefs.innerHTML = GRAD;
document.body.appendChild(svgDefs);

const ICON = {
  back: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="3.2" stroke-linecap="round" stroke-linejoin="round"><path d="M20 12H4.5M11 4.5 3.5 12l7.5 7.5"/></svg>',
  next: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="3.2" stroke-linecap="round" stroke-linejoin="round"><path d="M4 12h15.5M13 4.5l7.5 7.5-7.5 7.5"/></svg>',
  undo: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="3" stroke-linecap="round" stroke-linejoin="round"><path d="M6.3 6.3A8 8 0 1 1 4 12"/><path d="M3 3.5v5h5" fill="none"/></svg>',
  restart: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="3" stroke-linecap="round" stroke-linejoin="round"><path d="M20 12a8 8 0 0 1-14 5.3M4 12a8 8 0 0 1 14-5.3"/><path d="M18.5 2.5v4.5H14M5.5 21.5V17H10"/></svg>',
  bulb: '<svg viewBox="0 0 24 24"><defs><radialGradient id="bulbg" cx=".4" cy=".35" r=".7"><stop offset="0" stop-color="#fff6c8"/><stop offset="1" stop-color="#ffb300"/></radialGradient></defs><path d="M12 2a7 7 0 0 0-4 12.7c.6.5 1 1.3 1 2.1V17h6v-.2c0-.8.4-1.6 1-2.1A7 7 0 0 0 12 2z" fill="url(#bulbg)" stroke="#5a3a00" stroke-width="1.3"/><rect x="8.8" y="17.5" width="6.4" height="4.5" rx="1.3" fill="#6b4e1e"/><path d="M8.8 19.2h6.4M8.8 20.7h6.4" stroke="#b79552" stroke-width=".8"/><circle cx="9.5" cy="6.5" r="1.4" fill="#fff" opacity=".8"/></svg>',
  play: '<svg viewBox="0 0 24 24" fill="currentColor"><path d="M7 4.5v15l12.5-7.5z" stroke="currentColor" stroke-width="1.5" stroke-linejoin="round"/></svg>',
  grid: '<svg viewBox="0 0 24 24" fill="currentColor"><rect x="3" y="3" width="8" height="8" rx="2"/><rect x="13" y="3" width="8" height="8" rx="2"/><rect x="3" y="13" width="8" height="8" rx="2"/><rect x="13" y="13" width="8" height="8" rx="2"/></svg>',
  help: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="3.2" stroke-linecap="round"><path d="M8.5 8.5a3.5 3.5 0 1 1 5 3.2c-1 .5-1.5 1.3-1.5 2.3v.5"/><circle cx="12" cy="19.5" r=".6" fill="currentColor"/></svg>',
  music: '<svg viewBox="0 0 24 24" fill="currentColor"><path d="M9 18V5l11-2v12" fill="none" stroke="currentColor" stroke-width="2.4"/><ellipse cx="6.5" cy="18" rx="3.3" ry="2.6"/><ellipse cx="17.5" cy="15.5" rx="3.3" ry="2.6"/></svg>',
  sound: '<svg viewBox="0 0 24 24" fill="currentColor"><path d="M3 9h4l5-4.5v15L7 15H3z"/><path d="M15.5 8.5a5 5 0 0 1 0 7M18.5 5.5a9 9 0 0 1 0 13" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round"/></svg>',
  off: '<svg class="slash" viewBox="0 0 24 24" style="position:absolute"><path d="M3 3l18 18" stroke="#ff5a4e" stroke-width="3" stroke-linecap="round"/></svg>',
  lock: '<svg class="lock" viewBox="0 0 24 24" fill="#4e5f86"><path d="M7 10V7.5a5 5 0 0 1 10 0V10" fill="none" stroke="#4e5f86" stroke-width="2.6"/><rect x="4" y="10" width="16" height="11" rx="2.5"/></svg>',
  steps: '<svg viewBox="0 0 24 24" fill="#f2f5ff"><g transform="rotate(-12 7 12)"><ellipse cx="7" cy="9" rx="3.2" ry="5.4"/><ellipse cx="7" cy="18.5" rx="2.3" ry="2.6"/></g><g transform="rotate(12 17 10)"><ellipse cx="17" cy="7" rx="3.2" ry="5.4"/><ellipse cx="17" cy="16.5" rx="2.3" ry="2.6"/></g></svg>',
  trophy: '<svg viewBox="0 0 24 24"><path d="M6.5 3h11c0 6-1.8 8.2-4.5 9v3.5h3.5V20h-9v-4.5H11V12C8.3 11.2 6.5 9 6.5 3z" fill="url(#gold)"/><path d="M6.6 5H3.5c0 3.2 1.4 5 4 5.5M17.4 5h3.1c0 3.2-1.4 5-4 5.5" fill="none" stroke="#ffc21a" stroke-width="1.8"/></svg>',
  crown: '<svg viewBox="0 0 24 24"><path d="M2.5 8 7 13l5-8.5 5 8.5 4.5-5-1.8 10H4.3z" fill="url(#gold)"/><rect x="4.3" y="19" width="15.4" height="2.4" rx=".8" fill="url(#gold)"/><circle cx="12" cy="14.5" r="1.6" fill="#e53935"/><circle cx="2.5" cy="7.5" r="1.4" fill="#ffe27a"/><circle cx="12" cy="4" r="1.4" fill="#ffe27a"/><circle cx="21.5" cy="7.5" r="1.4" fill="#ffe27a"/></svg>',
};
function starSvg(on) {
  const pts = [];
  for (let i = 0; i < 10; i++) { const a = -Math.PI / 2 + i * Math.PI / 5, r = i % 2 ? 4.6 : 10.5; pts.push((12 + Math.cos(a) * r).toFixed(2) + "," + (12.5 + Math.sin(a) * r).toFixed(2)); }
  return on
    ? `<svg class="on" viewBox="0 0 24 24"><polygon points="${pts.join(" ")}" fill="url(#gold)" stroke="#b06a00" stroke-width="1.1" stroke-linejoin="round"/></svg>`
    : `<svg viewBox="0 0 24 24"><polygon points="${pts.join(" ")}" fill="rgba(16,28,58,.35)" stroke="url(#gold)" stroke-width="1.9" stroke-linejoin="round"/></svg>`;
}
const starsHtml = (n, cls = "") => `<div class="stars ${cls}">${[0, 1, 2].map((i) => starSvg(i < n)).join("")}</div>`;
function laurelSvg(right) {
  let leaves = "";
  const cx = 31, cy = 30, a = 24, b = 23;
  for (let i = 0; i < 6; i++) {
    const ang = (120 + i * 25) * Math.PI / 180;
    const px = cx + Math.cos(ang) * a, py = cy + Math.sin(ang) * b, deg = ang * 180 / Math.PI + 180;
    for (const side of [-1, 1]) leaves += `<ellipse cx="${px.toFixed(1)}" cy="${(py - 4).toFixed(1)}" rx="2.4" ry="4.6" transform="rotate(${(deg + side * 42).toFixed(1)} ${px.toFixed(1)} ${py.toFixed(1)})" fill="url(#gold)"/>`;
  }
  const s = (deg) => [cx + Math.cos(deg * Math.PI / 180) * a, cy + Math.sin(deg * Math.PI / 180) * b].map((v) => v.toFixed(1)).join(" ");
  return `<svg class="laurel ${right ? "r" : ""}" viewBox="0 0 32 60"><path d="M${s(115)} A${a} ${b} 0 0 1 ${s(245)}" fill="none" stroke="#d98a00" stroke-width="2" stroke-linecap="round"/>${leaves}</svg>`;
}

// ===================================================================== DOM helpers
const app = document.getElementById("app");
function h(html) { const t = document.createElement("template"); t.innerHTML = html.trim(); return t.content.firstElementChild; }
function button(label, icon, style, onClick, extra = "") {
  const b = h(`<button class="btn ${style} ${extra}">${icon ? ICON[icon] : ""}${label ? `<span>${label}</span>` : ""}</button>`);
  b.addEventListener("click", onClick);
  return b;
}
function title(prefix, number, laurels = true) {
  return `<div class="title">${laurels ? laurelSvg(false) : ""}<div class="pill"><b>${prefix}${number ? ` <i>${number}</i>` : ""}</b></div>${laurels ? laurelSvg(true) : ""}</div>`;
}
let toastTimer;
function toast(msg) {
  document.querySelectorAll(".toast").forEach((t) => t.remove());
  const t = h(`<div class="toast">${msg}</div>`);
  document.body.appendChild(t);
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => t.remove(), 2200);
}
let current = null;
function mount(screen) {
  if (current && current.destroy) current.destroy();
  closeOverlay();
  document.querySelectorAll(".toast").forEach((t) => t.remove());
  app.innerHTML = "";
  current = screen;
  app.appendChild(screen.el);
  if (screen.mounted) screen.mounted();
}
let overlayEl = null;
function openOverlay(dismissable) {
  closeOverlay();
  const o = h('<div class="overlay"><div class="panel"></div></div>');
  if (dismissable) o.addEventListener("click", (e) => { if (e.target === o) closeOverlay(); });
  document.body.appendChild(o);
  overlayEl = o;
  return o.firstElementChild;
}
function closeOverlay() { if (overlayEl) { overlayEl.remove(); overlayEl = null; } }

// ===================================================================== screens
function menuScreen() {
  const el = h(`<section class="screen menu">
    ${title("SLIDER", "")}
    <div class="sub">Quebra-cabeça de blocos deslizantes</div>
    <div class="boardwrap"></div>
    <div class="prog">${solvedCount()} / ${LEVELS.length} fases concluídas</div>
  </section>`);
  el.appendChild(button("Jogar", "play", "gold", () => mount(gameScreen(Math.min(firstUnsolved(), LEVELS.length - 1))), "big"));
  const row = h('<div class="row"></div>');
  row.appendChild(button("Fases", "grid", "blue", () => mount(levelsScreen())));
  row.appendChild(button("Como jogar", "help", "dark", showHelp));
  el.appendChild(row);
  const row2 = h('<div class="row"></div>');
  const mus = button("Música", "music", "dark", () => { audio.setMusic(!audio.musicOn()); mount(menuScreen()); }, "small");
  if (!audio.musicOn()) mus.insertAdjacentHTML("afterbegin", ICON.off);
  const snd = button("Sons", "sound", "dark", () => { audio.setSfx(!audio.sfxOn()); audio.move(1); mount(menuScreen()); }, "small");
  if (!audio.sfxOn()) snd.insertAdjacentHTML("afterbegin", ICON.off);
  row2.appendChild(mus); row2.appendChild(snd);
  el.appendChild(row2);
  const scr = { el };
  scr.mounted = () => { scr.board = new Board(el.querySelector(".boardwrap"), parse("baacbaacdeefdghfi..j"), { locked: true }); };
  scr.resize = () => scr.board && scr.board.resize();
  scr.destroy = () => scr.board && scr.board.destroy();
  return scr;
}

function showHelp() {
  const p = openOverlay(true);
  p.innerHTML = `${title("Como jogar", "", false)}
    <p>• Arraste os blocos para deslizá-los pelos espaços vazios.<br><br>
    • Leve o bloco vermelho grande até a área verde, na parte de baixo do tabuleiro.<br><br>
    • Cada casa percorrida conta como 1 movimento. Termine com o mínimo de movimentos para ganhar 3 estrelas.<br><br>
    • Travou? “Dica” mostra o próximo passo da solução ótima e “Desfazer” volta uma jogada.</p>`;
  p.appendChild(button("Entendi", null, "gold", closeOverlay));
}

function levelsScreen() {
  const el = h(`<section class="screen"><div class="row"></div><div class="grid"></div></section>`);
  const top = el.firstElementChild;
  top.appendChild(button("", "back", "dark", () => mount(menuScreen()), "icon"));
  top.appendChild(h(`<div class="grow">${title("Fases", `${solvedCount()}/${LEVELS.length}`)}</div>`));
  top.appendChild(h('<div style="width:20px"></div>'));
  const grid = el.querySelector(".grid");
  const next = firstUnsolved();
  LEVELS.forEach(([min], i) => {
    const open = unlocked(i);
    const state = !open ? "locked" : best(i) > 0 ? "solved" : i === next ? "next" : "";
    const diff = min < 30 ? "rgba(61,139,255,.85)" : min < 70 ? "rgba(255,179,0,.85)" : "rgba(255,77,64,.85)";
    const t = h(`<div class="tile ${state}" style="--d:${diff}">${open ? `<div class="n">${i + 1}</div>${starsHtml(stars(i))}` : ICON.lock}</div>`);
    if (open) t.addEventListener("click", () => mount(gameScreen(i)));
    grid.appendChild(t);
  });
  const scr = { el };
  scr.mounted = () => {
    const tile = grid.children[Math.min(next, LEVELS.length - 1)];
    if (tile && next > 8) grid.scrollTop = tile.offsetTop - grid.clientHeight / 3;
  };
  return scr;
}

function gameScreen(level) {
  const [min, boardStr] = LEVELS[level];
  let moves = 0, hintBusy = false;
  const history = [];
  const el = h(`<section class="screen">
    <div class="row top"></div>
    <div class="stats">
      <div class="card"><div class="lbl">${ICON.steps}Movimentos</div><div class="val" id="mv">0</div></div>
      <div class="card green"><div class="lbl">${ICON.trophy}Mínimo</div><div class="val">${min}</div></div>
      <div class="card gold"><div class="lbl">${ICON.crown}Recorde</div><div class="val" id="bs">${best(level) || "—"}</div></div>
    </div>
    <div class="boardwrap"></div>
    <div class="row bottom"></div>
  </section>`);
  const top = el.querySelector(".top");
  top.appendChild(button("", "back", "dark", () => mount(levelsScreen()), "icon"));
  top.appendChild(h(`<div class="grow">${title("Fase", String(level + 1))}</div>`));
  top.appendChild(h(starsHtml(stars(level))));
  const mv = el.querySelector("#mv"), bs = el.querySelector("#bs");
  const bottom = el.querySelector(".bottom");
  const scr = { el };

  const undo = () => {
    const b = scr.board;
    if (!history.length || solved(b.pieces) || b.snap) return;
    const m = history.pop(), p = copy(b.pieces);
    p[m[0]][m[1]] -= m[2];
    moves = Math.max(0, moves - Math.abs(m[2]));
    mv.textContent = moves;
    b.setPieces(p);
  };
  const hint = () => {
    const b = scr.board;
    if (hintBusy || solved(b.pieces)) return;
    hintBusy = true;
    const snap = copy(b.pieces);
    setTimeout(() => {
      const r = solve(snap);
      hintBusy = false;
      if (current !== scr) return;
      if (!r.first) { toast("Sem solução daqui — use Desfazer"); return; }
      b.showHint(r.first[0], r.first[1], r.first[2]);
      toast(`Faltam ${r.distance} movimentos`);
    }, 10);
  };
  bottom.appendChild(button("Desfazer", "undo", "blue grow", undo));
  bottom.appendChild(button("Reiniciar", "restart", "dark grow", () => mount(gameScreen(level))));
  bottom.appendChild(button("Dica", "bulb", "gold grow", hint));

  const win = () => {
    audio.win();
    const prev = best(level), record = !prev || moves < prev;
    if (record) store.set("best_" + level, moves);
    bs.textContent = best(level);
    const earned = starsFor(moves, min);
    const p = openOverlay(false);
    p.innerHTML = `${title("Parabéns!", "")}${starsHtml(earned, "big")}
      <div class="msg">Resolvido em ${moves} movimentos<br>Mínimo possível: ${min}${moves <= min ? "<br><br>Solução perfeita!" : record && prev ? "<br><br>Novo recorde!" : ""}</div><div style="height:14px"></div>`;
    if (level + 1 < LEVELS.length) p.appendChild(button("Próxima fase", "next", "gold", () => mount(gameScreen(level + 1)), "big"));
    const row = h('<div class="row"></div>');
    row.appendChild(button("Repetir", "restart", "blue", () => mount(gameScreen(level))));
    row.appendChild(button("Fases", "grid", "dark", () => mount(levelsScreen())));
    p.appendChild(row);
  };

  scr.mounted = () => {
    scr.board = new Board(el.querySelector(".boardwrap"), parse(boardStr), {
      onMove: (i, axis, cells) => { history.push([i, axis, cells]); moves += Math.abs(cells); mv.textContent = moves; audio.move(Math.abs(cells)); },
      onSolved: win,
    });
  };
  scr.resize = () => scr.board && scr.board.resize();
  scr.destroy = () => scr.board && scr.board.destroy();
  return scr;
}

// ===================================================================== boot
drawBackground();
audio.init();
mount(menuScreen());
if ("serviceWorker" in navigator && location.protocol === "https:") {
  navigator.serviceWorker.register("sw.js").catch(() => {});
}
