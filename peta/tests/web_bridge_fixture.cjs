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
const claude = new JSDOM(`<body><div data-testid="user-message">Hi</div><div class="font-claude-response"><div class="standard-markdown"><p>Hello! How can I help?</p></div></div><div contenteditable="true" data-testid="chat-input"></div><button aria-label="Send message"></button></body>`, {url:'https://claude.ai/chat/example',runScripts:'outside-only'});
Object.defineProperty(claude.window.HTMLElement.prototype,'innerText',{get(){ return this.textContent; }});
assert.deepEqual(JSON.parse(claude.window.eval(snapshot)).answers,['Hello! How can I help?']);
claude.window.document.querySelector('.font-claude-response').setAttribute('data-is-streaming','true');
assert.equal(JSON.parse(claude.window.eval(snapshot)).stop, true);
console.log('Bridge fixtures passed: DeepSeek, Claude replies and streaming, send, login protection.');
const readerSource = fs.readFileSync('peta/app/src/main/java/com/peta/workspace/web/PageReaderEngine.kt', 'utf8');
const rs = readerSource.indexOf('"""');
const reader = readerSource.slice(rs + 3, readerSource.indexOf('"""', rs + 3));
const page = new JSDOM('<body><button aria-label="Send">Send</button><input type="password" value="supersecret" placeholder="Password"><textarea>private draft</textarea><div id="host"></div></body>', {url:'https://claude.ai/chat/a',runScripts:'outside-only'});
page.window.HTMLElement.prototype.getBoundingClientRect = function() { return {left:10,top:20,width:90,height:25}; };
Object.defineProperty(page.window.HTMLElement.prototype,'innerText',{get(){ return this.textContent; }});
const shadow = page.window.document.querySelector('#host').attachShadow({mode:'open'});
shadow.innerHTML = '<button aria-label="Next">Next</button>';
const inventory = JSON.parse(page.window.eval(reader));
assert(inventory.elements.some(e => e.label === 'Send'));
assert(inventory.elements.some(e => e.label === 'Next'));
assert(!JSON.stringify(inventory).includes('supersecret'));
assert(!JSON.stringify(inventory).includes('private draft'));
console.log('Page reader fixture passed: control inventory, shadow DOM, sensitive field values omitted.');
// Exercise the actual JS action source without trusting values or hardcoded DOM ids.
const actionStart = readerSource.indexOf('"""', readerSource.indexOf('fun actionJs'));
const actionTemplate = readerSource.slice(actionStart + 3, readerSource.indexOf('"""', actionStart + 3));
function act(win, operation, args) {
  return JSON.parse(win.eval(actionTemplate.replace('$input', JSON.stringify(JSON.stringify(args))).replace('$operation', JSON.stringify(operation))));
}
page.window.HTMLElement.prototype.scrollIntoView = function() {};
page.window.HTMLElement.prototype.getBoundingClientRect = function() { return {left:10,top:20,width:90,height:25,right:100,bottom:45}; };
const first = JSON.parse(page.window.eval(reader));
const sendRef = first.elements.find(e => e.label === 'Send').id;
const passwordRef = first.elements.find(e => e.label === '[sensitive]').id;
const fieldRef = first.elements.find(e => e.role === 'textarea').id;
assert.equal(JSON.parse(page.window.eval(reader)).elements.find(e => e.label === 'Send').id, sendRef);
assert.equal(act(page.window, 'prepare_click', {ref:sendRef}).ok, true);
assert.equal(act(page.window, 'type', {ref:passwordRef,text:'nope'}).error.code, 'needs_user');
assert.equal(act(page.window, 'type', {ref:fieldRef,text:'hello'}).ok, true);
assert.equal(page.window.document.querySelector('textarea').value, 'hello');
page.window.document.querySelector('button').remove();
assert.equal(act(page.window, 'prepare_click', {ref:sendRef}).error.code, 'ref_not_found');
console.log('Action fixture passed: stable refs, stale refs, sensitive fields, React-style input.');
const draftDom = new JSDOM('<body><textarea>unfinished draft</textarea></body>', {url:'https://claude.ai/chat/a',runScripts:'outside-only'});
assert.equal(draftDom.window.eval(insert), 'DRAFT_PRESENT');
assert.equal(draftDom.window.document.querySelector('textarea').value, 'unfinished draft');
const deleteButton = page.window.document.createElement('button');
deleteButton.setAttribute('aria-label', 'Delete conversation'); page.window.document.body.append(deleteButton);
const s2 = JSON.parse(page.window.eval(reader));
const deleteRef = s2.elements.find(e => e.label === 'Delete conversation').id;
assert.equal(act(page.window, 'prepare_click', {ref:deleteRef}).error.code, 'needs_user');
console.log('Safety fixtures passed: preserve draft and block labeled destructive page controls.');
// Venice's user bubbles also have .assistant-content. Only .assistant .prose is a reply.
const venice = new JSDOM(`<body><div class="assistant-content"><div class="prose">User's prompt</div></div><div class="assistant"><div class="assistant-content"><div class="prose">Doing well and ready to work.</div></div></div><textarea></textarea></body>`, {url:'https://venice.ai/chat/agent/example',runScripts:'outside-only'});
Object.defineProperty(venice.window.HTMLElement.prototype,'innerText',{get(){ return this.textContent; }});
assert.deepEqual(JSON.parse(venice.window.eval(snapshot)).answers,['Doing well and ready to work.']);
venice.window.document.querySelector('.assistant').setAttribute('aria-busy','true');
// aria-busy is checked on descendants; a streaming child should also prevent completion.
venice.window.document.querySelector('.assistant .prose').setAttribute('aria-busy','true');
assert.equal(JSON.parse(venice.window.eval(snapshot)).stop,true);
const otherSite = new JSDOM('<body><div class="assistant"><div class="prose">Not a verified assistant marker</div></div></body>', {url:'https://example.com/',runScripts:'outside-only'});
Object.defineProperty(otherSite.window.HTMLElement.prototype,'innerText',{get(){ return this.textContent; }});
assert.deepEqual(JSON.parse(otherSite.window.eval(snapshot)).answers,[]);
const guardedButton = page.window.document.createElement('button'); guardedButton.setAttribute('aria-label','Next'); page.window.document.body.append(guardedButton);
let guardedScan = JSON.parse(page.window.eval(reader)); let guardedRef = guardedScan.elements.find(e => e.label === 'Next' && e.role === 'button').id;
// Shadow DOM also has Next; select the new light-DOM button by using a unique label.
guardedButton.setAttribute('aria-label','Safe action'); guardedScan = JSON.parse(page.window.eval(reader)); guardedRef = guardedScan.elements.find(e => e.label === 'Safe action').id;
guardedButton.setAttribute('aria-label','Delete account');
assert.equal(act(page.window,'prepare_click',{ref:guardedRef}).error.code,'ref_not_found');
guardedButton.setAttribute('aria-label','Safe action'); guardedScan = JSON.parse(page.window.eval(reader)); guardedRef = guardedScan.elements.find(e => e.label === 'Safe action').id;
page.window.document.elementFromPoint = () => page.window.document.body;
assert.equal(act(page.window,'prepare_click',{ref:guardedRef}).error.code,'not_clickable');
console.log('Venice host-scoped reply and target identity/overlay safety fixtures passed.');
