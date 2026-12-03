package com.peta.workspace.web

/** Read-only page inventory; values of inputs and text editors are never included. */
object PageReaderEngine {
    val scanJs = """
        (function(){
          var out = [], seen = new Set(), count = 0, max = 50;
          function scrub(s) {
            s = String(s || '').replace(/\s+/g,' ').trim();
            if (/password|passcode|secret|credential|api.?key|token|sk-[a-z0-9]{8,}/i.test(s)) return '[sensitive]';
            return s.slice(0,80);
          }
          function scan(root, dx, dy, depth) {
            if (!root || depth > 5 || out.length >= max) return;
            var all = root.querySelectorAll('*');
            for (var i=0; i<all.length && out.length<max && count<4000; i++) {
              var e=all[i]; count++;
              if (e.shadowRoot) scan(e.shadowRoot, dx, dy, depth+1);
              if (e.tagName === 'IFRAME') {
                try { var fr=e.getBoundingClientRect(); if (e.contentDocument && e.contentWindow.location.origin === location.origin) scan(e.contentDocument, dx+fr.left, dy+fr.top, depth+1); } catch (_) {}
              }
              if (!e.matches('input,textarea,button,select,a[href],[role="button"],[role="tab"],[role="switch"],[role="menuitem"],[contenteditable="true"]') || seen.has(e)) continue;
              seen.add(e);
              var r=e.getBoundingClientRect(), style=getComputedStyle(e);
              if (!r.width || !r.height || style.display==='none' || style.visibility==='hidden') continue;
              var type=(e.getAttribute('type')||'').toLowerCase();
              var isEditor=e.matches('input,textarea,[contenteditable="true"]');
              var label=type==='password' ? '[sensitive]' : scrub(e.getAttribute('aria-label') || e.getAttribute('placeholder') || e.getAttribute('title') || (isEditor ? '' : e.innerText));
              var x=Math.round(r.left+dx), y=Math.round(r.top+dy), w=Math.round(r.width), h=Math.round(r.height);
              var region=(y < innerHeight/3 ? 'top' : y < 2*innerHeight/3 ? 'middle' : 'bottom') + '-' + (x < innerWidth/3 ? 'left' : x < 2*innerWidth/3 ? 'center' : 'right');
              out.push({id:out.length+1, role: e.getAttribute('role') || e.tagName.toLowerCase(), label:label, disabled:!!e.disabled || e.getAttribute('aria-disabled')==='true', checked:e.getAttribute('aria-checked') || (e.checked ? 'true' : ''), expanded:e.getAttribute('aria-expanded')||'', x:x,y:y,w:w,h:h,region:region,offscreen:y+h<0 || y>innerHeight || x+w<0 || x>innerWidth});
            }
          }
          scan(document,0,0,0);
          return JSON.stringify({width:innerWidth,height:innerHeight,elements:out,truncated:out.length>=max});
        })()
    """.trimIndent()
}
