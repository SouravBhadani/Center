import fs from 'node:fs';
import assert from 'node:assert/strict';

const html = fs.readFileSync(new URL('./app/src/main/assets/center.html', import.meta.url), 'utf8');
const scriptMatch = html.match(/<script>([\s\S]*?)<\/script>\s*<\/body>/);
assert.ok(scriptMatch, 'Inline game script tag not found in center.html');
assert.ok(html.includes('id="modeHumanBtn" type="button" class="active">2 Players</button>'), 'Expected 2 Players mode label');
assert.ok(html.includes('id="modeCpuBtn" type="button">Play vs AI</button>'), 'Expected Play vs AI mode label');

// Minimal DOM + SVG + D3 v7 harness so center.html runs end-to-end in Node
class FakeElement {
  constructor(tag, id = '') {
    this.tagName = tag.toUpperCase();
    this.id = id;
    this.children = [];
    this.parentNode = null;
    this.attrs = {};
    this.style = {};
    this.listeners = {};
    this.value = '';
    this.textContent = '';
    this.disabled = false;
    this._innerHTML = '';
    this._classes = new Set();
    if (id === 'playPage' || id === 'personalizePage' || id === 'diffRow' || id === 'testPanel' || id === 'turnTimerTrack' || id === 'turnTimerBadge') {
      this._classes.add('hidden');
    }
    this.classList = {
      add: (...ks) => ks.forEach(k => this._classes.add(k)),
      remove: (...ks) => ks.forEach(k => this._classes.delete(k)),
      toggle: (k, f) => {
        if (f === undefined) {
          if (this._classes.has(k)) this._classes.delete(k);
          else this._classes.add(k);
        } else if (f) {
          this._classes.add(k);
        } else {
          this._classes.delete(k);
        }
      },
      contains: k => this._classes.has(k)
    };
  }
  get innerHTML() { return this._innerHTML; }
  set innerHTML(val) {
    this._innerHTML = String(val);
    if (val === '') this.children = [];
  }
  appendChild(child) {
    child.parentNode = this;
    this.children.push(child);
    return child;
  }
  remove() {
    if (this.parentNode) {
      this.parentNode.children = this.parentNode.children.filter(c => c !== this);
      this.parentNode = null;
    }
  }
  setAttribute(k, v) {
    this.attrs[k] = String(v);
    if (k === 'class') {
      this._classes = new Set(String(v).split(/\s+/).filter(Boolean));
    } else if (k === 'id') {
      this.id = String(v);
    }
  }
  getAttribute(k) {
    if (k === 'class') return [...this._classes].join(' ');
    return this.attrs[k] ?? null;
  }
  addEventListener(ev, fn) {
    (this.listeners[ev] = this.listeners[ev] || []).push(fn);
  }
  click() {
    (this.listeners.click || []).forEach(fn => fn({ target: this, preventDefault() {} }));
  }
  emit(ev) {
    (this.listeners[ev] || []).forEach(fn => fn({ target: this, preventDefault() {} }));
  }
  querySelector(selector) {
    return findDescendants(this, selector)[0] || null;
  }
  querySelectorAll(selector) {
    // The lightweight harness stores ID-backed nodes in a flat map rather than
    // constructing a complete HTML tree. Preserve the real DOM query semantics
    // for the one structural assertion that inspects buttons inside #morePage.
    if (this.id === 'morePage' && selector === 'button') {
      const start = html.indexOf('id="morePage"');
      const end = html.indexOf('<nav id="bottomNavigation"', start);
      const markup = start >= 0 && end > start ? html.slice(start, end) : '';
      return [...markup.matchAll(/<button\b[^>]*\bid="([^"]+)"/g)]
        .map(match => byId.get(match[1]) || new FakeElement('button', match[1]));
    }
    return findDescendants(this, selector);
  }
  matches(selector) {
    return selector.split(/\s+/).every(() => true);
  }
}

const byId = new Map();
for (const m of html.matchAll(/id="([^"]+)"/g)) {
  if (!byId.has(m[1])) byId.set(m[1], new FakeElement('div', m[1]));
}

function findDescendants(root, selector) {
  const parts = selector.trim().split(/\s+/);
  function matchSingle(el, part) {
    if (part.startsWith('#')) return el.id === part.slice(1);
    const dotParts = part.split('.');
    const tag = dotParts[0];
    const classes = dotParts.slice(1);
    if (tag && el.tagName.toLowerCase() !== tag.toLowerCase()) return false;
    return classes.every(c => el.classList.contains(c));
  }
  function walk(node, partIdx, out) {
    for (const child of node.children) {
      if (matchSingle(child, parts[partIdx])) {
        if (partIdx === parts.length - 1) out.push(child);
        else walk(child, partIdx + 1, out);
      }
      walk(child, partIdx, out);
    }
  }
  if (parts.length === 1 && parts[0].startsWith('#')) {
    const found = byId.get(parts[0].slice(1));
    return found ? [found] : [];
  }
  const out = [];
  walk(root, 0, out);
  return out;
}

const rootDoc = new FakeElement('document');
for (const el of byId.values()) rootDoc.appendChild(el);
const docListeners = {};

class D3Selection {
  constructor(nodes) {
    this._nodes = nodes.filter(Boolean);
  }
  select(sel) {
    const out = this._nodes.map(n => {
      const child = findDescendants(n, sel)[0] || null;
      if (child) child.__data__ = n.__data__;
      return child;
    });
    return new D3Selection(out);
  }
  selectAll(sel) {
    const out = [];
    this._nodes.forEach(n => {
      if (n) out.push(...findDescendants(n, sel));
    });
    return new D3Selection(out);
  }
  append(tag) {
    const created = this._nodes.map(parent => {
      const child = new FakeElement(tag);
      child.__data__ = parent.__data__;
      parent.appendChild(child);
      return child;
    });
    return new D3Selection(created);
  }
  attr(name, val) {
    this._nodes.forEach((n, idx) => {
      const v = typeof val === 'function' ? val(n.__data__, idx) : val;
      if (n) n.setAttribute(name, v);
      if (name === 'id' && v) byId.set(String(v), n);
    });
    return this;
  }
  style(name, val) {
    this._nodes.forEach((n, idx) => {
      const v = typeof val === 'function' ? val(n.__data__, idx) : val;
      if (n) n.style[name] = v;
    });
    return this;
  }
  text(val) {
    this._nodes.forEach((n, idx) => {
      const v = typeof val === 'function' ? val(n.__data__, idx) : val;
      if (n) n.textContent = String(v);
    });
    return this;
  }
  classed(name, flag) {
    this._nodes.forEach((n, idx) => {
      const f = typeof flag === 'function' ? flag(n.__data__, idx) : flag;
      if (n) n.classList.toggle(name, Boolean(f));
    });
    return this;
  }
  on(ev, fn) {
    this._nodes.forEach(n => {
      if (n) n.listeners[ev] = [e => fn(e, n.__data__)];
    });
    return this;
  }
  each(fn) {
    this._nodes.forEach((n, idx) => {
      if (n) fn.call(n, n.__data__, idx);
    });
    return this;
  }
  transition() { return this; }
  duration() { return this; }
  ease() { return this; }
  remove() {
    this._nodes.forEach(n => n && n.remove());
    return this;
  }
  data(arr, keyFn) {
    const parent = this._nodes[0]?.parentNode || rootDoc;
    const existing = [...this._nodes];
    const existingMap = new Map();
    existing.forEach((n, i) => {
      const k = keyFn ? keyFn(n.__data__, i) : String(i);
      existingMap.set(k, n);
    });
    const enterItems = [];
    const updateNodes = [];
    arr.forEach((d, i) => {
      const k = keyFn ? keyFn(d, i) : String(i);
      const match = existingMap.get(k);
      if (match) {
        match.__data__ = d;
        updateNodes.push(match);
        existingMap.delete(k);
      } else {
        enterItems.push({ d, k });
      }
    });
    const exitNodes = [...existingMap.values()];
    const sel = new D3Selection(updateNodes);
    sel._parent = parent;
    sel._enterItems = enterItems;
    sel._exitNodes = exitNodes;
    sel.join = (onEnter, onUpdate, onExit) => {
      const entered = enterItems.map(({ d }) => {
        const placeholder = {
          append(tag) {
            const el = new FakeElement(tag);
            el.__data__ = d;
            parent.appendChild(el);
            return new D3Selection([el]);
          }
        };
        let res;
        if (typeof onEnter === 'function') {
          res = onEnter(placeholder);
        } else {
          res = placeholder.append(onEnter);
        }
        res._nodes.forEach(n => { n.__data__ = d; });
        return res._nodes[0];
      });
      if (typeof onUpdate === 'function') onUpdate(new D3Selection(updateNodes));
      if (typeof onExit === 'function') onExit(new D3Selection(exitNodes));
      else exitNodes.forEach(n => n.remove());
      return new D3Selection([...updateNodes, ...entered]);
    };
    return sel;
  }
}
D3Selection.prototype.join = function () { return this; };

// Override selectAll so empty container creates data-join cleanly against parent
const origSelectAll = D3Selection.prototype.selectAll;
D3Selection.prototype.selectAll = function (sel) {
  const parent = this._nodes[0] || rootDoc;
  const res = origSelectAll.call(this, sel);
  const origData = res.data.bind(res);
  res.data = (arr, keyFn) => {
    const dSel = origData(arr, keyFn);
    const origJoin = dSel.join;
    dSel.join = (onEnter, onUpdate, onExit) => {
      const entered = dSel._enterItems.map(({ d }) => {
        const placeholder = {
          append(tag) {
            const el = new FakeElement(tag);
            el.__data__ = d;
            parent.appendChild(el);
            return new D3Selection([el]);
          }
        };
        const out = typeof onEnter === 'function' ? onEnter(placeholder) : placeholder.append(onEnter);
        out._nodes.forEach(n => { n.__data__ = d; });
        return out._nodes[0];
      });
      if (typeof onUpdate === 'function') onUpdate(new D3Selection(dSel._nodes));
      if (typeof onExit === 'function') onExit(new D3Selection(dSel._exitNodes));
      else dSel._exitNodes.forEach(n => n.remove());
      return new D3Selection([...dSel._nodes, ...entered]);
    };
    return dSel;
  };
  return res;
};

global.d3 = {
  select: sel => new D3Selection(typeof sel === 'string' ? findDescendants(rootDoc, sel) : (sel ? [sel] : [])),
  scaleBand() {
    let dom = [], rng = [0, 1], pad = 0;
    const fn = val => {
      const idx = dom.indexOf(val);
      const step = (rng[1] - rng[0]) / Math.max(1, dom.length);
      return rng[0] + idx * step + (step * pad) / 2;
    };
    fn.domain = d => { dom = d; return fn; };
    fn.range = r => { rng = r; return fn; };
    fn.padding = p => { pad = p; return fn; };
    fn.bandwidth = () => {
      const step = (rng[1] - rng[0]) / Math.max(1, dom.length);
      return step * (1 - pad);
    };
    return fn;
  },
  scaleLinear() {
    let dom = [0, 1], rng = [0, 1];
    const fn = val => rng[0] + ((val - dom[0]) / ((dom[1] - dom[0]) || 1)) * (rng[1] - rng[0]);
    fn.domain = d => { dom = d; return fn; };
    fn.range = r => { rng = r; return fn; };
    return fn;
  },
  easeBackOut: (() => {
    const fn = t => t;
    fn.overshoot = () => fn;
    return fn;
  })()
};

const audioCalls = [];
class FakeAudioContext {
  constructor() {
    this.currentTime = 0;
    this.sampleRate = 44100;
    this.state = 'running';
    this.destination = {};
  }
  resume() {}
  createOscillator() {
    const rec = { kind: 'osc', type: 'sine', freq: 0, endFreq: null, gainPeak: 0 };
    audioCalls.push(rec);
    return {
      set type(t) { rec.type = t; },
      get type() { return rec.type; },
      frequency: {
        setValueAtTime: v => { rec.freq = v; },
        exponentialRampToValueAtTime: v => { rec.endFreq = v; }
      },
      connect: () => {},
      start: () => {},
      stop: () => {}
    };
  }
  createGain() {
    const target = audioCalls[audioCalls.length - 1] || {};
    return {
      gain: {
        setValueAtTime: v => { target.gainStart = v; },
        exponentialRampToValueAtTime: v => {
          if (v > (target.gainPeak || 0)) target.gainPeak = v;
        }
      },
      connect: () => {}
    };
  }
  createBiquadFilter() {
    return { type: 'bandpass', frequency: { value: 0 }, Q: { value: 1 }, connect: () => {} };
  }
  createBuffer(channels, len, sr) {
    const arr = new Float32Array(len);
    return { getChannelData: () => arr };
  }
  createBufferSource() {
    const rec = { kind: 'noise', gainPeak: 0 };
    audioCalls.push(rec);
    return { buffer: null, connect: () => {}, start: () => {}, stop: () => {} };
  }
}

const store = {};
global.window = {
  d3: global.d3,
  AudioContext: FakeAudioContext,
  scrollTo: () => {},
  innerWidth: 1024,
  innerHeight: 768,
  location: { search: '' }
};
global.localStorage = {
  getItem: k => store[k] ?? null,
  setItem: (k, v) => { store[k] = String(v); },
  removeItem: k => { delete store[k]; }
};
global.document = {
  readyState: 'complete',
  documentElement: { style: { setProperty: () => {} } },
  getElementById: id => byId.get(id) || null,
  querySelectorAll: sel => findDescendants(rootDoc, sel),
  querySelector: sel => findDescendants(rootDoc, sel)[0] || null,
  createElement: tag => new FakeElement(tag),
  createElementNS: (ns, tag) => new FakeElement(tag),
  addEventListener: (ev, fn) => { (docListeners[ev] = docListeners[ev] || []).push(fn); }
};
global.requestAnimationFrame = () => 1;
global.cancelAnimationFrame = () => {};

eval(scriptMatch[1]);

assert.ok(!byId.get('status').textContent.startsWith('Init error:'), byId.get('status').textContent);
const builtInResults = global.window.CenterGame.runBuiltInTests();
console.log(`Built-in browser tests: ${builtInResults.filter(r => r.pass).length}/${builtInResults.length}`);
for (const r of builtInResults) {
  assert.equal(r.pass, true, `Built-in test failed: ${r.name} -> ${r.error}`);
}

// Additional Node verification tests:
const game = global.window.CenterGame;

// 1. Test 24 board points and hit targets on SVG board
assert.equal(findDescendants(byId.get('points'), 'circle.hit-target').length, 24, '24 hit targets should render on SVG board');
assert.equal(findDescendants(byId.get('points'), 'circle.point').length, 24, '24 board points should render on SVG board');

// 2. Test keyboard shortcuts on laptop (when on playPage)
game.setMode('local');
game.setVariant('classic');
game.startNewConfiguredGame();
game.clickPoint(0);
assert.equal(game.getState().moveCount, 1);
docListeners.keydown.forEach(fn => fn({ key: 'z', target: { tagName: 'BODY' }, preventDefault() {} }));
assert.equal(game.getState().moveCount, 0, 'Keyboard Z should trigger Undo');
docListeners.keydown.forEach(fn => fn({ key: 'y', target: { tagName: 'BODY' }, preventDefault() {} }));
assert.equal(game.getState().moveCount, 1, 'Keyboard Y should trigger Redo');

// 3. Test fine-grained audio volume sliders, mute pill, and custom capture/win SFX styles
byId.get('masterVolumeRange').value = '50';
byId.get('masterVolumeRange').emit('input');
assert.equal(game.getSettings().masterVolume, 50, 'Master volume slider should update setting to 50');
assert.equal(byId.get('masterVolumeVal').textContent, '50%', 'Master volume label should display 50%');
assert.equal(byId.get('quickSoundBtn').textContent, '🔊 50%', 'Quick sound pill should mirror master volume');

byId.get('sfxVolumeRange').value = '60';
byId.get('sfxVolumeRange').emit('input');
byId.get('winVolumeRange').value = '90';
byId.get('winVolumeRange').emit('input');
assert.equal(game.getSettings().effectsVolume, 60);
assert.equal(game.getSettings().winVolume, 90);

for (const capStyle of ['classic', 'snap', 'gong', 'zapper']) {
  audioCalls.length = 0;
  byId.get('captureSoundStyle').value = capStyle;
  byId.get('captureSoundStyle').emit('change');
  assert.equal(game.getSettings().captureSoundStyle, capStyle);
  assert.ok(audioCalls.length >= 2, `Capture style ${capStyle} should synthesize custom audio nodes`);
}

for (const winStyle of ['fanfare', 'royal', 'chimes', 'arcade']) {
  audioCalls.length = 0;
  byId.get('winSoundStyle').value = winStyle;
  byId.get('winSoundStyle').emit('change');
  assert.equal(game.getSettings().winSoundStyle, winStyle);
  assert.ok(audioCalls.length >= 4, `Win style ${winStyle} should synthesize custom celebration notes`);
}

byId.get('quickSoundBtn').click();
assert.equal(game.getSettings().sound, 'off', 'Quick sound toggle should mute');
audioCalls.length = 0;
game.Sound.playCapture();
game.Sound.playWin();
assert.equal(audioCalls.length, 0, 'Muted audio must not schedule oscillators');
byId.get('quickSoundBtn').click();
assert.equal(game.getSettings().sound, 'on', 'Quick sound toggle should unmute');

// 4. Test optional turn countdown timer UI, urgency thresholds, capture bonus, and undo reset
byId.get('turnTimerLimit').value = '10';
byId.get('turnTimerLimit').emit('change');
byId.get('turnTimeoutAction').value = 'auto_move';
byId.get('turnTimeoutAction').emit('change');
game.setMode('local');
game.setVariant('classic');
game.startNewConfiguredGame();
assert.equal(game.getTurnTimerLimit(game.getState()), 10);
assert.equal(byId.get('turnTimerBadge').classList.contains('hidden'), false, 'Turn timer badge should be visible');
assert.equal(byId.get('turnTimerTrack').classList.contains('hidden'), false, 'Turn timer bar should be visible');
assert.equal(byId.get('turnTimerBadge').textContent, '⏳ 10s');

game.clickPoint(0); // P1 places -> P2 turn
assert.equal(game.getState().turn, 2);
assert.equal(game.getState().turnRemainingSec, 10);
game.undo();
assert.equal(game.getState().turn, 1);
assert.equal(game.getState().turnRemainingSec, 10, 'Undo should reset turn timer cleanly');

// Turn off timer again
byId.get('turnTimerLimit').value = '0';
byId.get('turnTimerLimit').emit('change');
game.startNewConfiguredGame();
assert.equal(byId.get('turnTimerBadge').classList.contains('hidden'), true, 'Turn timer badge should hide when Off');

// 5. Test opponent last move indicator & used mills highlight toggle
game.setMode('local');
game.setVariant('classic');
game.startNewConfiguredGame();
assert.equal(byId.get('lastMovePill').textContent, 'Opponent last move: —');
game.clickPoint(4); // P1 places at point 5 -> P2's turn
assert.equal(game.getState().turn, 2);
assert.ok(byId.get('lastMovePill').textContent.includes('placed 5'), `Expected placed 5 in ${byId.get('lastMovePill').textContent}`);
assert.equal(findDescendants(byId.get('lastMoveLayer'), 'circle.last-move-halo').length, 1, 'Halo should highlight opponent last move');
game.undo();
assert.equal(byId.get('lastMovePill').textContent, 'Opponent last move: —', 'Undo should restore previous last-move banner');

// Used mills highlight via toolbar button and setup select
byId.get('usedMillsRule').value = 'on';
byId.get('usedMillsRule').emit('change');
assert.equal(game.getSettings().highlightUsedMills, true, 'Setup dropdown should enable used mills highlight');
byId.get('toggleUsedMillsBtn').click();
assert.equal(game.getSettings().highlightUsedMills, false, 'Toolbar toggle should disable used mills highlight');

// 6. Test separate Personalisation section, spring drop-in placement class, and Turn Statistics modal
game.newGame();
assert.equal(byId.get('setupPage').classList.contains('hidden'), false);
assert.equal(byId.get('personalizePage').classList.contains('hidden'), true);
byId.get('morePersonaliseBtn').click(); // Open Personalise from the More page entry point
assert.equal(byId.get('setupPage').classList.contains('hidden'), true);
assert.equal(byId.get('personalizePage').classList.contains('hidden'), false);
byId.get('backToSetupBtn').click();
assert.equal(byId.get('setupPage').classList.contains('hidden'), false);
assert.equal(byId.get('personalizePage').classList.contains('hidden'), true);

game.setMode('local');
game.setVariant('classic');
game.startNewConfiguredGame();
game.clickPoint(0); // P1 place at 1
assert.equal(findDescendants(byId.get('pieces'), 'g.goti-drop-in').length, 1, 'Newly placed goti should have goti-drop-in class');
game.clickPoint(5); // P2 place at 6
game.clickPoint(1); // P1 place at 2
game.clickPoint(6); // P2 place at 7
game.getState().elapsedSec = 4;
game.clickPoint(2); // P1 forms mill [0,1,2]
game.clickPoint(5); // P1 captures P2 at 6
const p1Metrics = game.getPlayerTurnMetrics(1);
assert.equal(p1Metrics.turns, 3);
assert.equal(p1Metrics.captures, 1);
assert.equal(p1Metrics.captureRatePct, 33);
byId.get('openTurnStatsBtn').click();
assert.equal(byId.get('turnStatsModal').classList.contains('open'), true);
assert.equal(byId.get('tsP1CapRate').textContent, '33%');
assert.ok(byId.get('tsP1AvgTime').textContent !== '—', 'Average move time should be populated');
byId.get('closeTurnStatsBtn').click();
assert.equal(byId.get('turnStatsModal').classList.contains('open'), false);

// 7. Test capitalised Match Rules options, 'M' shortcut key, and piece count pulse animation
assert.ok(html.includes('>ON · Each Player, Each Line Once</option>'), 'Match rules should have capitalised mill rule ON');
assert.ok(html.includes('>OFF · Standard Repeat Mills</option>'), 'Match rules should have capitalised mill rule OFF');
assert.ok(html.includes('>ON · Gentle Tap Vibration</option>'), 'Match rules should have capitalised haptics ON');
assert.ok(html.includes('>OFF · Silent Touch</option>'), 'Match rules should have capitalised haptics OFF');
assert.ok(html.includes('>Off · Unlimited Time</option>'), 'Match rules should have capitalised timer Off');
assert.ok(html.includes('>Auto-Play Legal Move</option>'), 'Match rules should have capitalised timeout auto-play');
assert.ok(html.includes('>Forfeit Match</option>'), 'Match rules should have capitalised timeout forfeit');
assert.ok(html.includes('>OFF · Clean Board</option>'), 'Match rules should have capitalised used mills OFF');
assert.ok(html.includes('>ON · Mark Used Mill Lines</option>'), 'Match rules should have capitalised used mills ON');

game.setMode('local');
game.setVariant('classic');
game.startNewConfiguredGame();
assert.equal(byId.get('count1').classList.contains('count-pulse'), false);
game.clickPoint(0); // P1 places at point 0
assert.equal(byId.get('count1').classList.contains('count-pulse'), true, 'P1 piece count header should pulse on placement');

const initialMuteState = game.getSettings().sound;
(docListeners['keydown'] || []).forEach(fn => fn({ key: 'm', target: { tagName: 'DIV' }, preventDefault() {} }));
assert.notEqual(game.getSettings().sound, initialMuteState, 'Pressing M key should toggle sound mute');
(docListeners['keydown'] || []).forEach(fn => fn({ key: 'M', target: { tagName: 'DIV' }, preventDefault() {} }));
assert.equal(game.getSettings().sound, initialMuteState, 'Pressing uppercase M key should unmute sound');

// 8. Test built-in test runner button populates DOM panel cleanly
byId.get('runSelfTestsBtn').click();
assert.equal(byId.get('testPanel').classList.contains('hidden'), false, 'Test panel should become visible');
assert.ok(byId.get('testSummaryTitle').textContent.includes('18/18 Passed'), `Unexpected summary: ${byId.get('testSummaryTitle').textContent}`);

console.log('ALL HTML + D3 + AUDIO + TIMER + LAST-MOVE + USED-MILLS + SPRING + TURN-STATS + PERSONALISE + M-SHORTCUT + PULSE TESTS PASSED!');
process.exit(0);
