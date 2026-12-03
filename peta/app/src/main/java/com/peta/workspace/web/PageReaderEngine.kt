package com.peta.workspace.web

import org.json.JSONObject

/** Read-only page inventory; values of inputs and text editors are never included. */
object PageReaderEngine {
    val scanJs = """
        (function(){
          var out = [], seen = new Set(), count = 0, max = 60;
          window.__petaIds = window.__petaIds || new WeakMap();
          window.__petaCounter = window.__petaCounter || 0;
          var refs = new Map();
          // Snapshot-qualified references cannot accidentally target a later scan.
          var bytes = new Uint32Array(4);
          crypto.getRandomValues(bytes);
          var snapshotId = 's' + Array.from(bytes, function(n) { return n.toString(16).padStart(8, '0'); }).join('');
          function scrub(s) {
            s = String(s || '').replace(/\s+/g,' ').trim();
            if (/password|passcode|secret|credential|api.?key|token|sk-[a-z0-9]{8,}/i.test(s)) return '[sensitive]';
            return s.slice(0,80);
          }
          function identity(e) {
            var editor=e.matches('input,textarea,[contenteditable="true"]');
            return [e.tagName, e.getAttribute('role') || '', e.getAttribute('type') || '',
              e.getAttribute('aria-label') || e.getAttribute('placeholder') || e.getAttribute('title') || (editor ? '' : e.innerText || '')].join('|');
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
              var interactive=e.matches('input,textarea,button,select,a[href],[role="button"],[role="tab"],[role="switch"],[role="menuitem"],[contenteditable="true"]');
              var style=getComputedStyle(e);
              var scroller=/(auto|scroll)/.test(style.overflowY) && e.scrollHeight>e.clientHeight+1;
              if ((!interactive && !scroller) || seen.has(e)) continue;
              seen.add(e);
              var r=e.getBoundingClientRect();
              if (!r.width || !r.height || style.display==='none' || style.visibility==='hidden') continue;
              var type=(e.getAttribute('type')||'').toLowerCase();
              var isEditor=e.matches('input,textarea,[contenteditable="true"]');
              var label=type==='password' ? '[sensitive]' : scrub(e.getAttribute('aria-label') || e.getAttribute('placeholder') || e.getAttribute('title') || (isEditor ? '' : e.innerText));
              var x=Math.round(r.left+dx), y=Math.round(r.top+dy), w=Math.round(r.width), h=Math.round(r.height);
              var region=(y < innerHeight/3 ? 'top' : y < 2*innerHeight/3 ? 'middle' : 'bottom') + '-' + (x < innerWidth/3 ? 'left' : x < 2*innerWidth/3 ? 'center' : 'right');
              var id=window.__petaIds.get(e);
              if (!id) { id=++window.__petaCounter; window.__petaIds.set(e,id); }
              var ref='@'+snapshotId+':e'+id;
              refs.set(ref, {el:e, dx:dx, dy:dy, identity:identity(e)});
              out.push({id:id,ref:ref, role: (!interactive && scroller) ? 'scroll_area' : (e.getAttribute('role') || e.tagName.toLowerCase()), label:label, disabled:!!e.disabled || e.getAttribute('aria-disabled')==='true', checked:e.getAttribute('aria-checked') || (e.checked ? 'true' : ''), expanded:e.getAttribute('aria-expanded')||'', x:x,y:y,w:w,h:h,region:region,offscreen:y+h<0 || y>innerHeight || x+w<0 || x>innerWidth});
            }
          }
          scan(document,0,0,0);
          window.__petaSnapshotRefs = refs;
          var text='';
          try {
            var clone=document.body.cloneNode(true);
            clone.querySelectorAll('input,textarea,[contenteditable],script,style').forEach(function(e){e.remove();});
            text=(clone.innerText || clone.textContent || '').replace(/\s+/g,' ').trim().slice(0,2000);
            text=text.replace(/(sk-[a-z0-9_-]{8,}|bearer\s+[a-z0-9._-]{8,})/gi,'[redacted]');
          } catch (_) {}
          return JSON.stringify({snapshot_id:snapshotId,url:location.origin+location.pathname,title:scrub(document.title),width:innerWidth,height:innerHeight,elements:out,text:text,truncated:out.length>=max || count>=4000});
        })()
    """.trimIndent()

    /** Executes only a ref from the most recent snapshot. No automatic retry of a click. */
    fun actionJs(action: String, args: JSONObject): String {
        val input = JSONObject.quote(args.toString())
        val operation = JSONObject.quote(action)
        return """
        (function(){
          var a=JSON.parse($input), action=$operation;
          function fail(code,message) { return JSON.stringify({ok:false,error:{code:code,message:message}}); }
          function success(data) { return JSON.stringify({ok:true,data:data||{}}); }
          var entry = window.__petaSnapshotRefs && window.__petaSnapshotRefs.get(String(a.ref || ''));
          var e = entry && entry.el;
          var needsRef = ['prepare_click','type','select'].indexOf(action)>=0 || (action==='scroll' && a.target && a.target!=='page');
          if (action==='scroll' && a.target && a.target!=='page') { entry=window.__petaSnapshotRefs && window.__petaSnapshotRefs.get(String(a.target)); e=entry && entry.el; }
          if (needsRef && (!e || !e.isConnected)) return fail('ref_not_found','Use the complete ref from the latest snapshot; do not reuse an older ref.');
          if (e && entry) {
            var editor=e.matches('input,textarea,[contenteditable="true"]');
            var identity=[e.tagName, e.getAttribute('role') || '', e.getAttribute('type') || '',
              e.getAttribute('aria-label') || e.getAttribute('placeholder') || e.getAttribute('title') || (editor ? '' : e.innerText || '')].join('|');
            if (identity !== entry.identity) return fail('ref_not_found','Target changed since snapshot. Take a new snapshot.');
          }
          if (e) {
            var style=getComputedStyle(e), rect=e.getBoundingClientRect();
            if (!rect.width || !rect.height || style.visibility==='hidden' || style.display==='none' || style.opacity==='0') return fail('not_visible','Element is not visible.');
            if (e.disabled || e.getAttribute('aria-disabled')==='true') return fail('not_clickable','Element is disabled.');
          }
          function sensitive(node) {
            var t=[node.type,node.getAttribute('autocomplete'),node.getAttribute('aria-label'),node.getAttribute('name'),node.getAttribute('placeholder'),node.getAttribute('title')].join(' ');
            return /password|passcode|secret|credential|api.?key|one.time.code|otp|credit.card|cc-number/i.test(t);
          }
          if (action==='prepare_click') {
            var label=[e.getAttribute('aria-label'),e.getAttribute('title'),e.innerText,e.getAttribute('data-testid')].join(' ');
            if (/delete|remove|logout|log.?out|sign.?out|erase|destroy/i.test(label)) return fail('needs_user','Potential delete or logout: use the page manually.');
            if (sensitive(e)) return fail('needs_user','Sensitive field is not automated.');
            var link=e.closest('a[href]');
            if (link) { try { var u=new URL(link.href, location.href); if (u.protocol!=='https:' || u.host!==location.host) return fail('needs_user','External links require manual navigation.'); } catch (_) { return fail('bad_args','Invalid link.'); } }
            if (e.ownerDocument !== document) return fail('needs_user','Frame interaction requires manual use.');
            e.scrollIntoView({block:'center',inline:'center'});
            var r=e.getBoundingClientRect();
            if (r.left<0 || r.top<0 || r.right>innerWidth || r.bottom>innerHeight) return fail('not_visible','Element remains outside the viewport.');
            // Never tap through a blocking overlay. For open shadow DOM, inspect the local root too.
            var cx=r.left+r.width/2, cy=r.top+r.height/2, root=e.getRootNode();
            if (typeof document.elementFromPoint === 'function') {
              var hit=document.elementFromPoint(cx,cy);
              if (!hit || (root === document && hit !== e && !e.contains(hit)) || (root !== document && hit !== root.host && hit !== e && !e.contains(hit))) return fail('not_clickable','Target is covered; take a fresh snapshot.');
              if (root !== document && typeof root.elementFromPoint === 'function') {
                var innerHit=root.elementFromPoint(cx,cy);
                if (!innerHit || (innerHit !== e && !e.contains(innerHit))) return fail('not_clickable','Target is covered inside shadow root.');
              }
            }
            return success({x:r.left+r.width/2,y:r.top+r.height/2,width:innerWidth,height:innerHeight});
          }
          if (action==='prepare_key') {
            e=document.activeElement;
            if (!e || sensitive(e)) return fail('needs_user','Sensitive or missing focus; use page manually.');
            var focused=[e.getAttribute('aria-label'),e.getAttribute('title'),e.innerText].join(' ');
            if (/delete|logout|log.?out|sign.?out|erase/i.test(focused)) return fail('needs_user','Potential delete or logout requires manual use.');
            return success({focused:true});
          }
          if (action==='type') {
            if (sensitive(e) || e.type==='password') return fail('needs_user','Sensitive fields are not automated.');
            if (!e.matches('input:not([type=file]),textarea,[contenteditable="true"]')) return fail('bad_args','Ref is not an editable field.');
            var text=String(a.text||'').slice(0,20000); e.focus();
            if (e.isContentEditable) {
              if (a.clear!==false) document.execCommand('selectAll',false,null);
              if (!document.execCommand('insertText',false,text)) return fail('needs_user','Editor rejected inserted text.');
              e.dispatchEvent(new Event('input',{bubbles:true}));
              if (text && !(e.innerText || e.textContent || '').includes(text)) return fail('needs_user','Editor did not retain typed text.');
            } else {
              var proto=e.tagName==='TEXTAREA' ? HTMLTextAreaElement.prototype : HTMLInputElement.prototype;
              var setter=Object.getOwnPropertyDescriptor(proto,'value').set;
              var value=a.clear===false ? e.value+text : text; setter.call(e,value);
              e.dispatchEvent(new Event('input',{bubbles:true})); e.dispatchEvent(new Event('change',{bubbles:true}));
              if (e.value!==value) return fail('needs_user','Editor did not retain typed text.');
            }
            return success({strategy:'native_setter',verified:true});
          }
          if (action==='select') {
            if (e.tagName!=='SELECT' || sensitive(e)) return fail('bad_args','Ref is not a safe select.');
            var option=Array.from(e.options).find(function(o){return o.value===a.option || o.text===a.option;});
            if (!option || option.disabled) return fail('bad_args','Option not found or disabled.');
            e.value=option.value; e.dispatchEvent(new Event('change',{bubbles:true})); return success({selected:true});
          }
          if (action==='scroll') {
            var target=e || document.scrollingElement || document.documentElement;
            var direction=a.direction || 'down', amount=Math.max(1,Math.min(2000,Number(a.amount)||500));
            if (['up','down','top','bottom'].indexOf(direction)<0) return fail('bad_args','Invalid scroll direction.');
            if (direction==='top') target.scrollTop=0; else if (direction==='bottom') target.scrollTop=target.scrollHeight; else target.scrollTop+=direction==='down'?amount:-amount;
            return success({scrollTop:target.scrollTop});
          }
          return fail('bad_args','Unsupported action.');
        })()
        """.trimIndent()
    }

}
