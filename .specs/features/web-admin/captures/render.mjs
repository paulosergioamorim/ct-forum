import { chromium } from 'playwright-core';
import fs from 'node:fs';
import path from 'node:path';

const SRC = path.dirname(new URL(import.meta.url).pathname);
const exe = process.env.HOME + '/.cache/ms-playwright/chromium_headless_shell-1255/chrome-headless-shell-linux64/chrome-headless-shell';

// Minimal Design Component runtime: runs renderVals() and expands {{ }}, sc-if, sc-for.
const runtime = `
window.renderDC = (scriptText, props, stateOverride) => {
  class DCLogic { constructor(p){ this.props = p; this.state = {}; } setState(s){ Object.assign(this.state, s); } }
  const Component = new Function('DCLogic', scriptText + '; return Component;')(DCLogic);
  const inst = new Component(props);
  Object.assign(inst.state, stateOverride || {});
  const vals = inst.renderVals();
  const get = (expr, scope) => expr.trim().split('.').reduce((o, k) => (o == null ? o : o[k]), scope);
  const fill = (str, scope) => str.replace(/\\{\\{([^}]+)\\}\\}/g, (_, e) => { const v = get(e, scope); return v == null ? '' : String(v); });
  const whole = (str) => { const m = str.match(/^\\s*\\{\\{([^}]+)\\}\\}\\s*$/); return m ? m[1] : null; };
  const walk = (parent, scope) => {
    for (const node of Array.from(parent.childNodes)) {
      if (node.nodeType === 3) { node.textContent = fill(node.textContent, scope); continue; }
      if (node.nodeType !== 1) continue;
      const tag = node.localName;
      if (tag === 'sc-if') {
        const ok = !!get(whole(node.getAttribute('value')), scope);
        if (ok) { walk(node, scope); node.replaceWith(...Array.from(node.childNodes)); } else node.remove();
        continue;
      }
      if (tag === 'sc-for') {
        const list = get(whole(node.getAttribute('list')), scope) || [];
        const as = node.getAttribute('as');
        const frag = document.createDocumentFragment();
        for (const item of list) {
          const holder = document.createElement('div');
          holder.innerHTML = '';
          for (const c of Array.from(node.childNodes)) holder.appendChild(c.cloneNode(true));
          walk(holder, { ...scope, [as]: item });
          while (holder.firstChild) frag.appendChild(holder.firstChild);
        }
        node.replaceWith(frag);
        continue;
      }
      for (const a of Array.from(node.attributes)) {
        if (/^on/i.test(a.name) || a.name.startsWith('hint-')) node.removeAttribute(a.name);
        else if (a.value.includes('{{')) node.setAttribute(a.name, fill(a.value, scope));
      }
      walk(node, scope);
    }
  };
  const root = document.querySelector('x-dc');
  walk(root, vals);
};`;

function parts(file) {
  const html = fs.readFileSync(path.join(SRC, file), 'utf8');
  const helmet = html.match(/<helmet>([\s\S]*?)<\/helmet>/)[1];
  const body = html.match(/<x-dc>([\s\S]*)<\/x-dc>/)[1].replace(/<helmet>[\s\S]*?<\/helmet>/, '');
  const script = html.match(/<script type="text\/x-dc"[^>]*>([\s\S]*?)<\/script>/)[1];
  return { helmet, body, script };
}

const all = { '0192f3a0-7b5e-7c11-9a42-3e8d51c0aa17': true, '0192f9c4-12d0-7e3b-8f61-b2c4d7e09a55': true };
const shots = [
  ["admin.dc.html", "exclusoes-light", false, {}],
  ["admin.dc.html", "exclusoes-dark", true, {}],
  ["admin.dc.html", "exclusoes-confirmando", false, { asking: '0192f3a0-7b5e-7c11-9a42-3e8d51c0aa17' }],
  ["admin.dc.html", "exclusoes-confirmada", false, { confirmed: { '0192f3a0-7b5e-7c11-9a42-3e8d51c0aa17': true }, justConfirmed: true }],
  ["admin.dc.html", "exclusoes-vazia", false, { confirmed: all }],
  ["admin.dc.html", "categorias-light", false, { tab: 'cat' }],
  ["admin.dc.html", "categorias-dark", true, { tab: 'cat' }],
  ["admin.dc.html", "categorias-erro", false, { tab: 'cat', catName: 'Cálculo', catSlug: 'calculo', catErr: 'dup' }],
  ["admin.dc.html", "cursos-light", false, { tab: 'cur' }],
  ["admin.dc.html", "cursos-erro", false, { tab: 'cur', courseName: 'Física', courseErr: 'dup' }],
];

const browser = await chromium.launch({ executablePath: exe });
for (const [file, name, dark, state] of shots) {
  const { helmet, body, script } = parts(file);
  const page = await browser.newPage({ viewport: { width: 390, height: 844 }, deviceScaleFactor: 2 });
  await page.setContent(`<!doctype html><html lang="pt-BR"><head><meta charset="utf-8">${helmet}</head><body><x-dc>${body}</x-dc></body></html>`, { waitUntil: 'networkidle' });
  await page.addScriptTag({ content: runtime });
  await page.evaluate(([s, d, st]) => window.renderDC(s, { dark: d }, st), [script, dark, state]);
  await page.evaluate(() => document.fonts.ready);
  const fonts = await page.evaluate(() => [...document.fonts].filter(f => f.status === 'loaded').map(f => f.family + f.weight));
  if (state.tab) {
    await page.evaluate(() => {
      const frame = document.querySelector('x-dc > div');
      frame.style.height = 'auto'; frame.style.overflow = 'visible';
      frame.lastElementChild.style.overflow = 'visible';
    });
  }
  await page.screenshot({ fullPage: true, path: path.join(SRC, name + '.png') });
  if (false) await page.screenshot({ path: path.join(SRC, name + '.png') });
  console.log(name, 'fonts loaded:', [...new Set(fonts)].join(','));
  await page.close();
}
await browser.close();
