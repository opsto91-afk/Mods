// Run: npm install --prefix /tmp/tsrk-jsdom jsdom@24 && NODE_PATH=/tmp/tsrk-jsdom/node_modules node peta/tests/web_bridge_fixture.cjs
const { JSDOM } = require('jsdom');
const fs = require('fs');
const assert = require('assert');
const src = fs.readFileSync('peta/app/src/main/java/com/peta/workspace/web/WebAiBridge.kt', 'utf8');
function script(marker) {
  const start = src.indexOf('"""', src.indexOf(marker));
  assert(start >= 0, marker);
  return src.slice(start + 3, src.indexOf('"""', start + 3)).replaceAll("${'$'}", '$').replace('${JSONObject.quote(prompt)}', JSON.stringify('What is 2+2?'));
}
const snapshot = script('private val snapshotJs');
const insert = script('private fun insertJs');
const send = script('private val sendJs');
const dom = new JSDOM(`<body><div class="ds-message"><div class="ds-think-content"><div class="ds-markdown">private reasoning</div></div><div class="ds-markdown">Four.</div></div><textarea></textarea><div role="button" class="ds-button--primary ds-button--circle"></div></body>`, {url:'https://chat.deepseek.com/a/chat/s/example',runScripts:'outside-only'});
Object.defineProperty(dom.window.HTMLElement.prototype,'innerText',{get(){ return this.textContent; }});
let clicked = false;
dom.window.document.querySelector('[role=button]').addEventListener('click',()=> clicked=true);
const snap = JSON.parse(dom.window.eval(snapshot));
assert.deepEqual(snap.answers,['Four.']);
assert.equal(dom.window.eval(insert),'INSERTED');
assert.equal(dom.window.document.querySelector('textarea').value,'What is 2+2?');
assert.equal(dom.window.eval(send),'CLICKED');
assert(clicked);
const login = new JSDOM('<body><input type="password"><textarea></textarea></body>', {url:'https://chat.deepseek.com/sign_in', runScripts:'outside-only'});
assert.equal(JSON.parse(login.window.eval(snapshot)).login,true);
assert.equal(login.window.eval(insert),'LOGIN');
assert.equal(login.window.document.querySelector('textarea').value,'');
console.log('Bridge fixtures passed: DeepSeek answer, reasoning exclusion, send, login protection.');
