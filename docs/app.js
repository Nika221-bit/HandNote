/* HandNote website: live phone demo, paper previews, scroll reveals.
   The demo uses the same maths as the Android app: a word is stored in "line units"
   (1.0 = distance between ruled lines, y = 0 on the line, negative = up). */
{
  const REDUCED = matchMedia('(prefers-reduced-motion: reduce)').matches;

  // ---------------------------------------------------------------- themes (same as Themes.kt)
  const THEMES = [
    { name: 'Classic Notebook', paper: '#FDFBF5', line: '#A9C6E8', margin: '#E57373', ink: '#1A3D8F', pad: '#F3F0E6', guide: '#9DB7D6', text: '#263238', style: 'lined', holes: true },
    { name: 'Yellow Legal Pad', paper: '#FFF6B3', line: '#8FB8DE', margin: '#D9534F', ink: '#222222', pad: '#FBEE9A', guide: '#7FA6CC', text: '#3E3A1E', style: 'lined', double: true },
    { name: 'Graph Paper', paper: '#FFFFFF', line: '#B7DCC8', margin: null, ink: '#2B2B2B', pad: '#F2FAF5', guide: '#8CC4A6', text: '#1E3A2C', style: 'grid' },
    { name: 'Chalkboard', paper: '#2F4A3A', line: '#46634F', margin: null, ink: '#F2F2E8', pad: '#263D30', guide: '#5D7E68', text: '#F5E9D6', style: 'lined', dark: true },
    { name: 'Midnight', paper: '#121826', line: '#26314A', margin: '#7A3B5C', ink: '#9FD3FF', pad: '#0D1220', guide: '#33416A', text: '#D7E3FF', style: 'lined', dark: true },
    { name: 'Kraft Paper', paper: '#D9B98C', line: '#A9845B', margin: null, ink: '#3B2A1A', pad: '#CFAE80', guide: '#9C774E', text: '#2E1F12', style: 'dotted' },
    { name: 'Rose', paper: '#FFF0F3', line: '#F5B8C8', margin: '#E0708F', ink: '#6A1B4D', pad: '#FFE4EA', guide: '#E89AB0', text: '#5A1740', style: 'lined' },
    { name: 'Old Sepia', paper: '#F4ECD8', line: '#D8C9A6', margin: null, ink: '#4B3621', pad: '#EADFC4', guide: '#C4B086', text: '#3D2C1A', style: 'plain' },
  ];
  const COLOR_KEYS = ['paper', 'line', 'margin', 'ink', 'pad', 'guide', 'text'];

  const CAP = 0.62, MAX_UP = 0.95, MAX_DOWN = 0.42, WORD_GAP = 0.32, SPACE = 0.55, PEN = 0.058;

  // ---------------------------------------------------------------- helpers
  const hex2rgb = h => [1, 3, 5].map(i => parseInt(h.slice(i, i + 2), 16));
  const mix = (a, b, t) => a.map((v, i) => Math.round(v + (b[i] - v) * t));
  const rgb = c => `rgb(${c[0]},${c[1]},${c[2]})`;
  const ease = t => t < .5 ? 4 * t * t * t : 1 - (-2 * t + 2) ** 3 / 2;
  const clamp = (v, a, b) => Math.max(a, Math.min(b, v));
  let seed = 7;
  const rand = () => (seed = seed * 16807 % 2147483647) / 2147483647;

  function smoothPath(ctx, pts, upto = pts.length / 2) {
    const n = Math.min(pts.length / 2, Math.floor(upto));
    if (n < 1) return;
    ctx.moveTo(pts[0], pts[1]);
    if (n === 1) { ctx.lineTo(pts[0] + 0.0001, pts[1]); return; }
    for (let i = 1; i < n - 1; i++) {
      const x = pts[i * 2], y = pts[i * 2 + 1], nx = pts[i * 2 + 2], ny = pts[i * 2 + 3];
      ctx.quadraticCurveTo(x, y, (x + nx) / 2, (y + ny) / 2);
    }
    ctx.lineTo(pts[(n - 1) * 2], pts[(n - 1) * 2 + 1]);
  }

  /** Draws a word (line units) at x, baseline y with scale s. progress 0..1 draws it partially. */
  function drawWord(ctx, word, x, y, s, color, progress = 1, widthPx = 0) {
    ctx.save();
    ctx.translate(x, y);
    ctx.scale(s, s);
    ctx.strokeStyle = color;
    ctx.lineWidth = widthPx ? widthPx / s : PEN;
    ctx.lineCap = 'round';
    ctx.lineJoin = 'round';
    let budget = progress >= 1 ? Infinity : progress * word.total;
    ctx.beginPath();
    for (const st of word.strokes) {
      const n = st.length / 2;
      if (budget <= 0) break;
      smoothPath(ctx, st, Math.min(n, budget));
      budget -= n;
    }
    ctx.stroke();
    ctx.restore();
  }

  function makeWordObj(strokes, width) {
    return { strokes, width, total: strokes.reduce((a, s) => a + s.length / 2, 0) };
  }

  /** A believable cursive scribble, in line units. Sample handwriting for the autoplay demo. */
  function sampleWord() {
    const letters = 3 + Math.floor(rand() * 5);
    const pts = [0, 0];
    const extras = [];
    const step = 0.23 + rand() * 0.04;
    for (let i = 0; i < letters; i++) {
      const r = rand();
      const kind = r < 0.24 ? 'tall' : r < 0.31 ? 'desc' : r < 0.42 ? 'dot' : 'small';
      const h = kind === 'tall' ? 0.72 + rand() * 0.12 : 0.3 + rand() * 0.07;
      const steps = 16;
      for (let k = 1; k <= steps; k++) {
        const u = k / steps;
        const a = 2 * Math.PI * u;
        // forward motion with a small backward swing makes rounded, joined loops
        const loop = kind === 'tall' ? 0.075 : 0.05;
        const x = (i + u) * step - loop * Math.sin(a);
        let y;
        if (kind === 'desc') y = u < 0.5 ? -0.33 * Math.sin(a) : -0.36 * Math.sin(a);
        else y = -h * (1 - Math.cos(a)) / 2;
        pts.push(x + (rand() - .5) * 0.006, y + (rand() - .5) * 0.006);
      }
      const cx = (i + 0.5) * step;
      if (kind === 'dot') extras.push([cx, -0.58]);
      if (kind === 'tall' && rand() < 0.35) extras.push([cx - 0.09, -0.5, cx + 0.11, -0.53]);
    }
    const width = letters * step + 0.04;
    return makeWordObj([pts, ...extras], width);
  }

  // ---------------------------------------------------------------- layout (same rules as PaperView.kt)
  function layout(entries, L, left, right) {
    const placed = [];
    let x = left, line = 0, gap = false;
    for (const e of entries) {
      if (e.t === 'w') {
        if (gap) x += WORD_GAP * L;
        const ww = e.w.width * L;
        if (x > left && x + ww > right) { line++; x = left; }
        placed.push({ w: e.w, x, line });
        x += ww; gap = true;
      } else if (e.t === 's') {
        x += SPACE * L;
        if (x > right) { line++; x = left; gap = false; }
      } else { line++; x = left; gap = false; }
    }
    let cx = gap ? x + WORD_GAP * L * 0.5 : x;
    if (cx > right) { line++; cx = left; }
    return { placed, cursorX: cx, cursorLine: line };
  }

  function drawPaper(ctx, c, theme, x0, y0, w, h, L, top, marginX, scroll) {
    ctx.fillStyle = rgb(c.paper);
    ctx.fillRect(x0, y0, w, h);
    ctx.save();
    ctx.beginPath(); ctx.rect(x0, y0, w, h); ctx.clip();
    ctx.strokeStyle = rgb(c.line);
    ctx.fillStyle = rgb(c.line);
    ctx.lineWidth = 1;
    const first = top + L - scroll;
    if (theme.style === 'lined' || theme.style === 'grid') {
      for (let y = first; y < y0 + h; y += L) if (y > y0) { ctx.beginPath(); ctx.moveTo(x0, y + .5); ctx.lineTo(x0 + w, y + .5); ctx.stroke(); }
    }
    if (theme.style === 'grid') {
      ctx.globalAlpha = .5;
      for (let y = first - L / 2; y < y0 + h; y += L) { ctx.beginPath(); ctx.moveTo(x0, y + .5); ctx.lineTo(x0 + w, y + .5); ctx.stroke(); }
      for (let x = x0 + marginX % (L / 2); x < x0 + w; x += L / 2) { ctx.beginPath(); ctx.moveTo(x + .5, y0); ctx.lineTo(x + .5, y0 + h); ctx.stroke(); }
      ctx.globalAlpha = 1;
    }
    if (theme.style === 'dotted') {
      for (let y = first - L * 4; y < y0 + h; y += L / 2) for (let x = x0 + 6; x < x0 + w; x += L / 2) { ctx.beginPath(); ctx.arc(x, y, 1.1, 0, 7); ctx.fill(); }
    }
    if (theme.margin) {
      ctx.strokeStyle = rgb(c.margin);
      ctx.lineWidth = 1.3;
      ctx.beginPath(); ctx.moveTo(x0 + marginX, y0); ctx.lineTo(x0 + marginX, y0 + h); ctx.stroke();
      if (theme.double) { ctx.beginPath(); ctx.moveTo(x0 + marginX + 3, y0); ctx.lineTo(x0 + marginX + 3, y0 + h); ctx.stroke(); }
    }
    if (theme.holes) {
      ctx.fillStyle = rgb(mix(c.paper, [0, 0, 0], 0.12));
      for (let y = first + L * 0.5; y < y0 + h; y += L * 4) { ctx.beginPath(); ctx.arc(x0 + marginX * 0.45, y, L * 0.17, 0, 7); ctx.fill(); }
    }
    ctx.restore();
  }

  // ================================================================= phone demo
  const phone = document.getElementById('phone');
  const cv = document.getElementById('screen');
  const ctx = cv.getContext('2d');
  const toolrow = document.getElementById('toolrow');
  const hint = document.getElementById('hint');

  let theme = THEMES[0];
  let colors = Object.fromEntries(COLOR_KEYS.map(k => [k, hex2rgb(theme[k] || theme.paper)]));
  let fromColors = colors, toColors = colors, colorT = 1;

  let W = 300, H = 640, dpr = 1;
  const G = {};  // geometry
  const entries = [];
  let scroll = 0, scrollTarget = 0;

  function measure() {
    const r = cv.getBoundingClientRect();
    W = r.width; H = r.height; dpr = Math.min(devicePixelRatio || 1, 2.5);
    cv.width = Math.round(W * dpr); cv.height = Math.round(H * dpr);
    G.status = 26;
    G.bar = G.status + 44;
    G.card = Math.round(H * 0.585);
    G.tools = G.card + 4;
    G.padTop = G.card + 50;
    G.padBot = H - 14;
    const ph = G.padBot - G.padTop;
    G.gTop = G.padTop + ph * 0.17;
    G.gBase = G.padTop + ph * 0.66;
    G.band = G.gBase - G.gTop;
    G.L = Math.round(W * 0.088);
    G.marginX = W * 0.115;
    G.left = G.marginX + G.L * 0.25;
    G.right = W - G.L * 0.4;
    G.top = G.bar + G.L * 0.55;
    toolrow.style.top = (10 + G.tools) + 'px';
  }

  function setThemeColors(t) {
    fromColors = currentColors();
    toColors = Object.fromEntries(COLOR_KEYS.map(k => [k, hex2rgb(t[k] || t.paper)]));
    colorT = REDUCED ? 1 : 0;
    theme = t;
    phone.style.setProperty('--tool', t.text);
    phone.style.setProperty('--done-bg', t.ink);
    phone.style.setProperty('--done-fg', t.paper);
  }
  function currentColors() {
    const t = ease(clamp(colorT, 0, 1));
    return Object.fromEntries(COLOR_KEYS.map(k => [k, mix(fromColors[k], toColors[k], t)]));
  }

  const ICONS = {
    palette: new Path2D('M12 3c-4.97 0-9 4.03-9 9s4.03 9 9 9c.83 0 1.5-.67 1.5-1.5 0-.39-.15-.74-.39-1.01-.23-.26-.38-.61-.38-.99 0-.83.67-1.5 1.5-1.5H16c2.76 0 5-2.24 5-5 0-4.42-4.03-8-9-8zM6.5 12a1.5 1.5 0 110-3 1.5 1.5 0 010 3zm3-4a1.5 1.5 0 110-3 1.5 1.5 0 010 3zm5 0a1.5 1.5 0 110-3 1.5 1.5 0 010 3zm3 4a1.5 1.5 0 110-3 1.5 1.5 0 010 3z'),
    pen: new Path2D('M3 17.25V21h3.75L17.81 9.94l-3.75-3.75L3 17.25zM20.71 7.04a1 1 0 000-1.41l-2.34-2.34a1 1 0 00-1.41 0l-1.83 1.83 3.75 3.75 1.83-1.83z'),
    size: new Path2D('M9 4v3h5v12h3V7h5V4H9zM3 12h3v7h3v-7h3V9H3v3z'),
    more: new Path2D('M12 8a2 2 0 100-4 2 2 0 000 4zm0 2a2 2 0 100 4 2 2 0 000-4zm0 6a2 2 0 100 4 2 2 0 000-4z'),
  };

  // ---- pad input / animation state
  let strokes = [];            // user strokes in pixels
  let drawing = null;
  let idleTimer = 0;
  let anim = null;             // { word, phase, t0, from:{x,y,s}, to:{x,y,s} }
  let auto = !REDUCED;
  let autoTimer = 0;
  let blink = 0;

  function paperBaseline(line) { return G.top + (line + 1) * G.L - scroll; }

  function targetFor(word) {
    const lay = layout([...entries, { t: 'w', w: word }], G.L, G.left, G.right);
    const p = lay.placed[lay.placed.length - 1];
    return { x: p.x, line: p.line };
  }

  function ensureVisible(line) {
    const limit = G.card - G.L * 0.75;
    const base = G.top + (line + 1) * G.L;
    scrollTarget = Math.max(0, base - limit);
  }

  const padScale = word => Math.min(G.band / CAP, (W - 44) / word.width);
  const PAD_PEN = 3.4;

  function placeWord(word) {
    const sPad = padScale(word);
    const from = { x: (W - word.width * sPad) / 2, y: G.gBase, s: sPad };
    const tgt = targetFor(word);
    ensureVisible(tgt.line);
    anim = { word, phase: 'fly', t0: performance.now(), from, tgtLine: tgt.line, tgtX: tgt.x };
    if (REDUCED) finishFly();
  }

  function finishFly() {
    entries.push({ t: 'w', w: anim.word });
    anim = null;
    refreshPreview();
  }

  function commitUser() {
    clearTimeout(idleTimer);
    if (!strokes.length) return;
    let minX = Infinity, maxX = -Infinity;
    for (const s of strokes) for (let i = 0; i < s.length; i += 2) { minX = Math.min(minX, s[i]); maxX = Math.max(maxX, s[i]); }
    let scale = CAP / G.band;
    let minY = 0, maxY = 0;
    for (const s of strokes) for (let i = 1; i < s.length; i += 2) { const y = (s[i] - G.gBase) * scale; minY = Math.min(minY, y); maxY = Math.max(maxY, y); }
    let fit = 1;
    if (minY < -MAX_UP) fit = Math.min(fit, MAX_UP / -minY);
    if (maxY > MAX_DOWN) fit = Math.min(fit, MAX_DOWN / maxY);
    scale *= fit;
    const out = strokes.map(s => s.map((v, i) => i % 2 ? (v - G.gBase) * scale : (v - minX) * scale));
    const word = makeWordObj(out, Math.max((maxX - minX) * scale, 0.08));
    strokes = [];
    // fly from where it was actually written
    const sPad = 1 / scale;
    const tgt = targetFor(word);
    ensureVisible(tgt.line);
    anim = { word, phase: 'fly', t0: performance.now(), from: { x: minX, y: G.gBase, s: sPad }, tgtLine: tgt.line, tgtX: tgt.x };
    if (REDUCED) finishFly();
  }

  // ---- autoplay script
  function autoStep() {
    if (!auto) return;
    const lay = layout(entries, G.L, G.left, G.right);
    if (lay.cursorLine >= 5) {           // page is full enough: clear and start over
      autoTimer = setTimeout(() => { if (!auto) return; entries.length = 0; scrollTarget = 0; refreshPreview(); autoStep(); }, 1800);
      return;
    }
    if (entries.length && rand() < 0.12) entries.push({ t: 'n' });
    const word = sampleWord();
    const sPad = padScale(word);
    anim = { word, phase: 'write', t0: performance.now(), from: { x: (W - word.width * sPad) / 2, y: G.gBase, s: sPad } };
  }

  function stopAuto() {
    if (!auto) return;
    auto = false;
    clearTimeout(autoTimer);
    if (anim && anim.phase === 'write') anim = null;
    hint.textContent = 'Pause for a moment and your word lands on the line';
  }

  // ---- drawing
  function frame(now) {
    if (colorT < 1) colorT += 1 / 20;
    scroll += (scrollTarget - scroll) * 0.15;
    const c = currentColors();
    ctx.setTransform(dpr, 0, 0, dpr, 0, 0);

    // paper (whole screen behind)
    drawPaper(ctx, c, theme, 0, G.bar, W, G.card - G.bar + 30, G.L, G.top, G.marginX, scroll);
    const lay = layout(entries, G.L, G.left, G.right);
    for (const p of lay.placed) drawWord(ctx, p.w, p.x, paperBaseline(p.line), G.L, rgb(c.ink));
    if (!anim && Math.floor(now / 530) % 2 === 0) {
      ctx.strokeStyle = rgb(c.ink); ctx.globalAlpha = .55; ctx.lineWidth = 1.6;
      const by = paperBaseline(lay.cursorLine);
      ctx.beginPath(); ctx.moveTo(lay.cursorX, by - G.L * 0.72); ctx.lineTo(lay.cursorX, by + G.L * 0.08); ctx.stroke();
      ctx.globalAlpha = 1;
    }

    // status + app bar
    ctx.fillStyle = rgb(c.paper);
    ctx.fillRect(0, 0, W, G.bar);
    ctx.fillStyle = rgb(c.text);
    ctx.font = '600 12px Inter, system-ui, sans-serif';
    ctx.fillText('9:41', 26, 18);
    ctx.fillRect(W - 44, 9, 18, 9); ctx.fillRect(W - 25, 12, 2, 3);
    ctx.font = '600 16px Inter, system-ui, sans-serif';
    ctx.fillText('HandNote', 18, G.status + 27);
    ctx.save();
    ctx.globalAlpha = .85;
    const icons = ['palette', 'pen', 'size', 'more'];
    icons.forEach((k, i) => {
      ctx.save(); ctx.translate(W - 30 - (icons.length - 1 - i) * 30, G.status + 13); ctx.scale(.78, .78); ctx.fill(ICONS[k]); ctx.restore();
    });
    ctx.restore();
    ctx.fillStyle = rgb(c.line); ctx.globalAlpha = .6; ctx.fillRect(0, G.bar - 1, W, 1); ctx.globalAlpha = 1;

    // writing card
    ctx.save();
    ctx.shadowColor = 'rgba(0,0,0,.18)'; ctx.shadowBlur = 18; ctx.shadowOffsetY = -2;
    ctx.fillStyle = rgb(c.pad);
    ctx.beginPath(); ctx.roundRect(0, G.card, W, H - G.card + 20, [20, 20, 0, 0]); ctx.fill();
    ctx.restore();

    // guides
    ctx.strokeStyle = rgb(c.guide);
    ctx.lineWidth = 1; ctx.globalAlpha = .65; ctx.setLineDash([6, 6]);
    ctx.beginPath(); ctx.moveTo(14, G.gTop); ctx.lineTo(W - 14, G.gTop); ctx.stroke();
    ctx.globalAlpha = .35; ctx.setLineDash([2, 5]);
    const mid = (G.gTop + G.gBase) / 2;
    ctx.beginPath(); ctx.moveTo(14, mid); ctx.lineTo(W - 14, mid); ctx.stroke();
    ctx.globalAlpha = 1; ctx.setLineDash([]); ctx.lineWidth = 1.5;
    ctx.beginPath(); ctx.moveTo(14, G.gBase); ctx.lineTo(W - 14, G.gBase); ctx.stroke();

    // user ink on pad
    if (strokes.length) {
      ctx.strokeStyle = rgb(c.ink); ctx.lineWidth = PAD_PEN;
      ctx.lineCap = 'round'; ctx.lineJoin = 'round';
      ctx.beginPath(); for (const s of strokes) smoothPath(ctx, s); ctx.stroke();
    } else if (!anim && !auto) {
      ctx.fillStyle = rgb(c.guide); ctx.globalAlpha = .8;
      ctx.font = '500 12px Inter, system-ui, sans-serif'; ctx.textAlign = 'center';
      ctx.fillText('Write a word on the line', W / 2, G.padTop + (G.padBot - G.padTop) * 0.88);
      ctx.textAlign = 'left'; ctx.globalAlpha = 1;
    }

    // home indicator
    ctx.fillStyle = rgb(c.text); ctx.globalAlpha = .35;
    ctx.beginPath(); ctx.roundRect(W / 2 - 50, H - 8, 100, 4, 2); ctx.fill(); ctx.globalAlpha = 1;

    // animated word
    if (anim) {
      const t = now - anim.t0;
      if (anim.phase === 'write') {
        const dur = 260 * anim.word.strokes[0].length / 18;
        drawWord(ctx, anim.word, anim.from.x, anim.from.y, anim.from.s, rgb(c.ink), clamp(t / dur, 0, 1), PAD_PEN);
        if (t > dur + 380) placeWord(anim.word);
      } else if (anim.phase === 'fly') {
        const k = ease(clamp(t / 560, 0, 1));
        const toY = paperBaseline(anim.tgtLine);
        const x = anim.from.x + (anim.tgtX - anim.from.x) * k;
        const y = anim.from.y + (toY - anim.from.y) * k - Math.sin(Math.PI * k) * 26;
        const s = anim.from.s + (G.L - anim.from.s) * k;
        drawWord(ctx, anim.word, x, y, s, rgb(c.ink), 1, PAD_PEN + (PEN * G.L - PAD_PEN) * k);
        if (t >= 560) { finishFly(); if (auto) autoTimer = setTimeout(autoStep, 260); }
      }
    }
    if (running) requestAnimationFrame(frame);
  }

  // ---- input
  const inPad = y => y > G.padTop - 6;
  function pos(e) { const r = cv.getBoundingClientRect(); return [(e.clientX - r.left) * W / r.width, (e.clientY - r.top) * H / r.height]; }
  cv.addEventListener('pointerdown', e => {
    const [x, y] = pos(e);
    if (!inPad(y)) return;
    stopAuto();
    if (anim && anim.phase === 'fly') finishFly();
    clearTimeout(idleTimer);
    cv.setPointerCapture(e.pointerId);
    drawing = [x, y];
    strokes.push(drawing);
    e.preventDefault();
  });
  cv.addEventListener('pointermove', e => {
    if (!drawing) return;
    const evs = e.getCoalescedEvents ? e.getCoalescedEvents() : [e];
    for (const ev of evs) {
      const [x, y] = pos(ev);
      const lx = drawing[drawing.length - 2], ly = drawing[drawing.length - 1];
      if ((x - lx) ** 2 + (y - ly) ** 2 > 1.5) drawing.push(x, y);
    }
  });
  const end = () => { if (!drawing) return; drawing = null; idleTimer = setTimeout(commitUser, 900); };
  cv.addEventListener('pointerup', end);
  cv.addEventListener('pointercancel', end);

  toolrow.addEventListener('click', e => {
    const b = e.target.closest('button'); if (!b) return;
    stopAuto();
    if (anim && anim.phase === 'fly') finishFly();
    const act = b.dataset.act;
    if (act === 'done') commitUser();
    else if (act === 'space') { commitUser(); if (!anim) { entries.push({ t: 's' }); refreshPreview(); } }
    else if (act === 'line') { commitUser(); if (!anim) { entries.push({ t: 'n' }); ensureVisible(layout(entries, G.L, G.left, G.right).cursorLine); refreshPreview(); } }
    else if (act === 'undo') { if (strokes.length) strokes = []; else { entries.pop(); refreshPreview(); } scrollTarget = Math.min(scrollTarget, Math.max(0, G.top + (layout(entries, G.L, G.left, G.right).cursorLine + 1) * G.L - (G.card - G.L * 0.75))); }
  });

  // run only while the phone is on screen
  let running = false;
  new IntersectionObserver(([en]) => {
    if (en.isIntersecting && !running) { running = true; requestAnimationFrame(frame); }
    else if (!en.isIntersecting) running = false;
  }).observe(phone);

  const resizeObs = new ResizeObserver(() => { measure(); });
  resizeObs.observe(cv);
  measure();
  setThemeColors(THEMES[0]); colorT = 1; fromColors = toColors;

  // starting state: a few words already on the page so the demo opens mid-use
  for (let i = 0; i < 4; i++) entries.push({ t: 'w', w: sampleWord() });
  if (REDUCED) for (let i = 0; i < 8; i++) entries.push({ t: 'w', w: sampleWord() });
  autoTimer = setTimeout(autoStep, 700);

  // ================================================================= paper picker + preview
  const sw = document.getElementById('swatches');
  const pv = document.getElementById('preview');
  const pctx = pv.getContext('2d');
  const pname = document.getElementById('previewName');
  let pTheme = THEMES[0];

  sw.innerHTML = THEMES.map((t, i) => {
    const lines = t.style === 'plain' ? '' : t.style === 'dotted'
      ? `radial-gradient(${t.line} 1.2px, transparent 1.5px) 0 0/9px 9px,`
      : t.style === 'grid'
        ? `linear-gradient(${t.line} 1px, transparent 1px) 0 0/9px 9px, linear-gradient(90deg, ${t.line} 1px, transparent 1px) 0 0/9px 9px,`
        : `repeating-linear-gradient(transparent 0 10px, ${t.line} 10px 11px),`;
    const margin = t.margin ? `linear-gradient(90deg, transparent 12px, ${t.margin} 12px 13.5px, transparent 13.5px),` : '';
    return `<button type="button" class="swatch" role="radio" aria-checked="${i === 0}" data-i="${i}">
      <i style="background:${margin}${lines}${t.paper}"></i><span>${t.name}</span></button>`;
  }).join('');

  sw.addEventListener('click', e => {
    const b = e.target.closest('.swatch'); if (!b) return;
    const t = THEMES[+b.dataset.i];
    sw.querySelectorAll('.swatch').forEach(x => x.setAttribute('aria-checked', x === b));
    pTheme = t;
    pname.textContent = t.name;
    setThemeColors(t);
    refreshPreview();
  });

  function refreshPreview() {
    const r = pv.getBoundingClientRect();
    if (!r.width) return;
    const d = Math.min(devicePixelRatio || 1, 2.5);
    pv.width = Math.round(r.width * d); pv.height = Math.round(r.height * d);
    pctx.setTransform(d, 0, 0, d, 0, 0);
    const w = r.width, h = r.height;
    const L = Math.round(w / 12);
    const marginX = w * 0.12;
    const c = Object.fromEntries(COLOR_KEYS.map(k => [k, hex2rgb(pTheme[k] || pTheme.paper)]));
    const top = L * 0.6;
    drawPaper(pctx, c, pTheme, 0, 0, w, h, L, top, marginX, 0);
    const lay = layout(entries, L, marginX + L * 0.3, w - L * 0.5);
    for (const p of lay.placed) {
      const by = top + (p.line + 1) * L;
      if (by < h + L) drawWord(pctx, p.w, p.x, by, L, rgb(c.ink));
    }
  }
  const pvObs = new ResizeObserver(refreshPreview);
  pvObs.observe(pv);

  // ================================================================= scroll reveal
  const revealObs = new IntersectionObserver(items => {
    for (const it of items) if (it.isIntersecting) { it.target.classList.add('in'); revealObs.unobserve(it.target); }
  }, { threshold: 0.18, rootMargin: '0px 0px -40px 0px' });
  document.querySelectorAll('[data-reveal]').forEach(el => revealObs.observe(el));
}
