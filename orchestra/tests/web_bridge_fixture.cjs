/*
 * Fixture test for bridge.js — runs in jsdom, same style as TSRK's fixture test.
 * We only prove OUR side of the contract:
 *   send -> input filled -> send clicked -> reply observed -> "done" posted.
 * Real DeepSeek DOM may differ; selectors have fallbacks and the app has a health line.
 */
const { JSDOM } = require('jsdom');
const fs = require('fs');
const path = require('path');

const bridge = fs.readFileSync(path.join(__dirname, '..', 'app', 'src', 'main', 'assets', 'bridge.js'), 'utf8');

let failed = 0;
function check(name, cond, extra) {
  if (cond) console.log('ok   - ' + name);
  else { failed++; console.log('FAIL - ' + name + (extra ? ' :: ' + extra : '')); }
}

function bootFixture(withComposer = true) {
  const dom = new JSDOM('<!doctype html><html><body></body></html>', {
    url: 'https://chat.deepseek.com/',
    runScripts: 'outside-only',
    pretendToBeVisual: true,
  });
  const w = dom.window;
  const events = [];
  w.OrchNative = { post: (json) => events.push(JSON.parse(json)) };
  // jsdom lacks execCommand; our fallback sets textContent.
  w.document.execCommand = () => false;
  if (withComposer) {
    const ta = w.document.createElement('textarea');
    ta.id = 'fixture-input';
    w.document.body.appendChild(ta);
  }
  w.eval(bridge);
  w.document.dispatchEvent(new w.Event('DOMContentLoaded'));
  return { w, events };
}

function addComposer(w) {
  const d = w.document;
  const ta = d.getElementById('fixture-input') || d.createElement('textarea');
  if (!ta.parentNode) d.body.appendChild(ta);
  const btn = d.createElement('button');
  btn.type = 'submit';
  let clicks = 0;
  btn.addEventListener('click', () => { clicks++; });
  d.body.appendChild(btn);
  return { ta, btn, clicks: () => clicks };
}

function addAnswer(w, text) {
  const d = w.document;
  const msg = d.createElement('div');
  msg.className = 'ds-message';
  const md = d.createElement('div');
  md.className = 'ds-markdown';
  md.textContent = text;
  msg.appendChild(md);
  d.body.appendChild(msg);
  return md;
}

function addStop(w) {
  const d = w.document;
  const b = d.createElement('button');
  b.setAttribute('aria-label', 'Stop generating');
  d.body.appendChild(b);
  return b;
}

const tick = (ms) => new Promise(r => setTimeout(r, ms));

(async () => {
  // 1. login page is reported
  {
    const dom = new JSDOM('<!doctype html><html><body><input type="password"></body></html>', {
      url: 'https://chat.deepseek.com/sign_in', runScripts: 'outside-only', pretendToBeVisual: true,
    });
    const events = [];
    dom.window.OrchNative = { post: (j) => events.push(JSON.parse(j)) };
    dom.window.document.execCommand = () => false;
    dom.window.eval(bridge);
    dom.window.document.dispatchEvent(new dom.window.Event('DOMContentLoaded'));
    check('login page -> login event', events.some(e => e.type === 'login'), JSON.stringify(events));
  }

  // 2. send flow end to end
  {
    const { w, events } = bootFixture();
    const c = addComposer(w);
    check('ready event on boot', events.some(e => e.type === 'ready'), JSON.stringify(events.map(e => e.type)));

    w.__orchCmd('send', 'hello');
    await tick(450); // insert + click delay (300ms)
    check('send clicked once', c.clicks() === 1, 'clicks=' + c.clicks());
    check('input got text', c.ta.value === 'hello', 'value=' + JSON.stringify(c.ta.value));
    check('sent event', events.some(e => e.type === 'sent'));

    // reply appears while "busy"
    const stop = addStop(w);
    addAnswer(w, 'H');
    await tick(180);
    addAnswer(w, 'Hi');
    await tick(180);
    addAnswer(w, 'Hi!');
    await tick(200);
    check('stream event while busy', events.some(e => e.type === 'stream'), JSON.stringify(events.map(e => e.type)));

    // reply completes
    stop.remove();
    await tick(900);
    const done = events.find(e => e.type === 'done');
    check('done event with final text', !!done && done.text.startsWith('Hi'), JSON.stringify(done));
    const streamAfterDone = events.filter(e => e.type === 'stream').length;
    await tick(1600);
    check('no stream after done', events.filter(e => e.type === 'stream').length === streamAfterDone);

    // 3. stop button
    addStop(w);
    w.__orchCmd('stop');
    check('stopped event', events.some(e => e.type === 'stopped'));
  }

  // 4. quick reply (no stop button ever) still completes
  {
    const { w, events } = bootFixture();
    addComposer(w);
    w.__orchCmd('send', 'hi');
    await tick(400);
    addAnswer(w, 'fast reply');
    await tick(3200);
    check('done without stop button', events.some(e => e.type === 'done' && e.text === 'fast reply'),
      JSON.stringify(events.map(e => e.type)));
  }

  // 5. missing input -> clear error
  {
    const { w, events } = bootFixture(false);
    w.__orchCmd('send', 'x');
    check('NO_INPUT error', events.some(e => e.type === 'err' && e.code === 'NO_INPUT'));
  }

  // 5b. composer appears late (SPA) -> reports loading first, ready after
  {
    const { w, events } = bootFixture(false);
    check('late composer: loading, not login', events.some(e => e.type === 'state' && e.loading === true) &&
      !events.some(e => e.type === 'login'), JSON.stringify(events.map(e => e.type)));
    const ta = w.document.createElement('textarea');
    w.document.body.appendChild(ta);
    await tick(1200);
    check('late composer: ready within a second', events.some(e => e.type === 'ready'),
      JSON.stringify(events.map(e => e.type)));
  }

  // 6. chain-of-thought is never reported as the answer
  {
    const { w, events } = bootFixture();
    const c = addComposer(w);
    w.__orchCmd('send', 'think');
    await tick(450);
    const d = w.document;
    const think = d.createElement('div');
    think.className = 'ds-think-content';
    const hidden = d.createElement('div');
    hidden.className = 'ds-markdown';
    hidden.textContent = 'secret reasoning';
    think.appendChild(hidden);
    d.body.appendChild(think);
    addAnswer(w, 'public answer');
    await tick(3200);
    const done = events.find(e => e.type === 'done');
    check('think content ignored', !!done && done.text === 'public answer', JSON.stringify(done));
  }

  console.log(failed === 0 ? '\nALL PASS' : '\n' + failed + ' FAILED');
  process.exit(failed === 0 ? 0 : 1);
})().catch(e => { console.error(e); process.exit(1); });
