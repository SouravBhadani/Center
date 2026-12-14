import fs from 'node:fs';
import assert from 'node:assert/strict';

const html = fs.readFileSync(new URL('./center.html', import.meta.url), 'utf8');
const scriptMatch = html.match(/<script>([\s\S]*?)<\/script>\s*<\/body>/);
assert.ok(scriptMatch, 'Inline game script tag not found in center.html');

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
    if (id === 'playPage' || id === 'diffRow' || id === 'testPanel') {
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
  }
};

const store = {};
global.window = {
  d3: global.d3,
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

// 1. Test D3 point numbers toggle
byId.get('toggleNumbersBtn').click();
assert.equal(game.getSettings().showNumbers, true, 'Point numbers toggle should turn ON');
assert.equal(findDescendants(byId.get('pointLabels'), 'text.point-label').length, 24, '24 point labels should render in D3');
byId.get('toggleNumbersBtn').click();
assert.equal(findDescendants(byId.get('pointLabels'), 'text.point-label').length, 0, 'Point labels should clear when OFF');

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

// 3. Test built-in test runner button populates DOM panel cleanly
byId.get('runSelfTestsBtn').click();
assert.equal(byId.get('testPanel').classList.contains('hidden'), false, 'Test panel should become visible');
assert.ok(byId.get('testSummaryTitle').textContent.includes('10/10 Passed'), `Unexpected summary: ${byId.get('testSummaryTitle').textContent}`);

console.log('ALL HTML + D3 + GAMEPLAY + RESPONSIVE TEST CASES PASSED!');
process.exit(0);
