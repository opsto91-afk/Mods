/*
 * bridge.js — runs INSIDE the hidden WebView, before the page's own scripts.
 * It talks to the app through window.OrchNative.post(json).
 *
 * Direction of messages:
 *   app  -> page : window.__orchCmd('send'|'stop'|'state', arg)
 *   page -> app  : {"type":"ready"|"login"|"inserted"|"sent"|"stream"|"done"|"err"|"state", ...}
 *
 * Nothing here changes the site. It only reads the DOM and clicks what a user would click.
 */
(function () {
  if (window.__orchInstalled) return;
  window.__orchInstalled = true;

  var N = window.OrchNative;

  function post(o) {
    if (!N) return;
    try { N.post(JSON.stringify(o)); } catch (e) { /* page tore down */ }
  }

  // Selectors mirror the ones proven in TSRK's WebAiBridge, plus fallbacks.
  var SEL = {
    input: '[data-testid="chat-input"][contenteditable="true"],' +
           '[data-testid="chat-input"] [contenteditable="true"],' +
           'textarea:not([disabled]),' +
           '[contenteditable="true"][role="textbox"],' +
           '[contenteditable="true"]',
    send: 'button[type="submit"]:not([disabled]),' +
          'button[aria-label*="send" i]:not([disabled]),' +
          '[data-testid*="send" i]:not([disabled]),' +
          '[role="button"].ds-button--primary.ds-button--circle:not(.ds-button--disabled)',
    stop: 'button[aria-label*="stop" i],' +
          '[data-testid*="stop" i],' +
          '[data-is-streaming="true"]',
    ans: '.ds-message .ds-markdown,' +
         '[data-message-author-role="assistant"],' +
         '[data-message-role="assistant"],' +
         '[data-role="assistant"],' +
         '[data-testid="assistant-message"]'
  };

  var booted = false;
  var awaiting = false;
  var wentBusy = false;
  var nBefore = 0;
  var sentAt = 0;
  var lastText = '';
  var timer = null;
  var observer = null;
  var debounce = null;

  function q(sel) { try { return document.querySelector(sel); } catch (e) { return null; } }
  function qa(sel) { try { return Array.prototype.slice.call(document.querySelectorAll(sel)); } catch (e) { return []; } }

  // innerText is the visible text; jsdom and some frames only have textContent.
  function txt(e) {
    var t = e.innerText;
    if (t == null || t === '') t = e.textContent || '';
    return (t || '').trim();
  }

  function inputEl() { return q(SEL.input); }
  function isLogin() {
    try {
      return !!document.querySelector('input[type="password"]') ||
             /(sign[_-]?in|login)/i.test(location.pathname);
    } catch (e) { return false; }
  }
  function busy() { return !!q(SEL.stop); }

  function answers() {
    var nodes = qa(SEL.ans);
    var out = [];
    for (var i = 0; i < nodes.length; i++) {
      var e = nodes[i];
      if (e.closest && e.closest('.ds-think-content')) continue;   // hide chain-of-thought
      if (e.querySelector && e.querySelector(SEL.ans)) continue;   // keep leaf nodes only
      var t = txt(e);
      if (t) out.push(t);
    }
    return out;
  }
  function lastAnswer() {
    var a = answers();
    return a.length ? a[a.length - 1] : '';
  }

  function emitState() {
    post({ type: 'state', busy: busy(), ready: !!inputEl(), login: isLogin(), n: answers().length });
  }

  var MAX_WAIT_MS = 180000;   // a reply can never legitimately take longer than this

  function scan() {
    if (!booted) return;
    var list = answers();
    var t = list.length ? list[list.length - 1] : '';
    var newAnswer = list.length > nBefore;
    var b = busy();
    if (!awaiting) return;
    if (Date.now() - sentAt > MAX_WAIT_MS) {
      awaiting = false;
      wentBusy = false;
      stopTimer();
      var a = answers();
      post({ type: t ? 'done' : 'err', code: 'TIMEOUT', text: t || (a.length ? a[a.length - 1] : '') });
      return;
    }
    if (b) wentBusy = true;
    if (newAnswer && t && t !== lastText) {
      lastText = t;
      post({ type: 'stream', text: t });
    }
    var settled = !b && wentBusy && !!t;
    var quick = !b && newAnswer && !!t && (Date.now() - sentAt > 2500);
    if (settled || quick) {
      awaiting = false;
      wentBusy = false;
      nBefore = list.length;
      post({ type: 'done', text: t });
      stopTimer();
    }
  }

  function schedule() {
    if (debounce) return;
    debounce = setTimeout(function () {
      debounce = null;
      scan();
    }, 150);
  }

  function startTimer() {
    if (timer) return;
    timer = setInterval(scan, 700);
  }
  function stopTimer() {
    if (timer) { clearInterval(timer); timer = null; }
  }

  function insert(el, text) {
    if (el.isContentEditable) {
      var sel = window.getSelection();
      var r = document.createRange();
      r.selectNodeContents(el);
      sel.removeAllRanges();
      sel.addRange(r);
      var ok = false;
      try { ok = document.execCommand('insertText', false, text); } catch (e) { ok = false; }
      if (!ok) el.textContent = text;
      el.dispatchEvent(new Event('input', { bubbles: true }));
      var now = txt(el);
      return now.indexOf(text.trim()) >= 0 || now.length > 0;
    }
    var proto = Object.getPrototypeOf(el);
    var desc = null;
    try { desc = Object.getOwnPropertyDescriptor(proto, 'value'); } catch (e) {}
    if (!desc) desc = Object.getOwnPropertyDescriptor(HTMLTextAreaElement.prototype, 'value');
    if (desc && desc.set) desc.set.call(el, text); else el.value = text;
    el.dispatchEvent(new Event('input', { bubbles: true }));
    el.dispatchEvent(new Event('change', { bubbles: true }));
    return el.value === text;
  }

  function doSend(text) {
    var el = inputEl();
    if (!el) { post({ type: 'err', code: 'NO_INPUT' }); return; }
    try { el.focus(); } catch (e) {}

    var ok = false;
    try { ok = insert(el, text); } catch (e) { ok = false; }
    if (!ok) { post({ type: 'err', code: 'INSERT_FAILED' }); return; }
    post({ type: 'inserted' });

    setTimeout(function () {
      var b = q(SEL.send);
      if (b) { try { b.click(); } catch (e) {} }
      else {
        try {
          el.dispatchEvent(new KeyboardEvent('keydown', {
            key: 'Enter', code: 'Enter', keyCode: 13, which: 13, bubbles: true
          }));
        } catch (e) {}
      }

      nBefore = answers().length;
      lastText = lastAnswer();
      awaiting = true;
      wentBusy = false;
      sentAt = Date.now();
      post({ type: 'sent' });
      startTimer();

      // Second chance: if the input still holds our text, the click did not land.
      setTimeout(function () {
        var el2 = inputEl();
        if (!el2) return;
        var still = txt(el2).indexOf(text.trim()) >= 0;
        if (!still) return;
        var b2 = q(SEL.send);
        if (b2) { try { b2.click(); } catch (e) {} }
        try {
          el2.dispatchEvent(new KeyboardEvent('keydown', {
            key: 'Enter', code: 'Enter', keyCode: 13, which: 13, bubbles: true
          }));
        } catch (e) {}
      }, 900);
    }, 300);
  }

  function doStop() {
    var b = q(SEL.stop);
    if (b) { try { b.click(); } catch (e) {} }
    post({ type: 'stopped' });
  }

  // Native calls this.
  window.__orchCmd = function (cmd, arg) {
    try {
      if (cmd === 'send') doSend(String(arg == null ? '' : arg));
      else if (cmd === 'stop') doStop();
      else if (cmd === 'state') emitState();
      else if (cmd === 'diag') {
        post({ type: 'diag', url: (location.href || '').slice(0, 120), title: (document.title || '').slice(0, 80),
          href: (location.hostname || ''), input: !!inputEl(), stop: busy(),
          answers: answers().length, login: isLogin(), bt: !!document.body,
          n: qa('[contenteditable="true"]').length });
      }
    } catch (e) {
      post({ type: 'err', code: 'CMD_FAILED', detail: String(e) });
    }
  };

  var bootTimer = null;
  var bootTries = 0;

  // The site is a SPA: the composer can appear seconds after the document.
  // Until then this is "loading", NOT a login screen — only a password field says login.
  function waitForUi() {
    if (bootTimer) return;
    bootTries = 0;
    bootTimer = setInterval(function () {
      bootTries++;
      if (isLogin()) {
        post({ type: 'login' });
        clearInterval(bootTimer); bootTimer = null;
        return;
      }
      if (inputEl()) {
        post({ type: 'ready', n: answers().length });
        emitState();
        clearInterval(bootTimer); bootTimer = null;
        return;
      }
      if (bootTries >= 20) {          // ~20 s, then admit we are stuck
        clearInterval(bootTimer); bootTimer = null;
        post({ type: 'err', code: 'NO_INPUT', detail: 'composer never appeared' });
      }
    }, 1000);
  }

  function boot() {
    if (booted) return;
    booted = true;
    if (document.body) {
      observer = new MutationObserver(schedule);
      try { observer.observe(document.body, { subtree: true, childList: true, characterData: true }); } catch (e) {}
    }
    if (isLogin()) { post({ type: 'login' }); return; }
    if (inputEl()) {
      post({ type: 'ready', n: answers().length });
      emitState();
      return;
    }
    post({ type: 'state', loading: true, busy: false, ready: false, login: false, n: 0 });
    waitForUi();
  }

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', boot);
  } else {
    boot();
  }
})();
