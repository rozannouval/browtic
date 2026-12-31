(function (action, payload) {
  'use strict';

  const clean = (s) => String(s || '').replace(/\s+/g, ' ').trim();
  const safeLower = (s) => clean(s).toLowerCase();

  function isLayoutVisible(el) {
    if (!el || el.nodeType !== 1) return false;
    if (el.hidden || el.getAttribute('aria-hidden') === 'true') return false;
    const style = window.getComputedStyle(el);
    if (!style || style.display === 'none' || style.visibility === 'hidden') return false;
    const op = parseFloat(style.opacity);
    if (!Number.isNaN(op) && op <= 0.05) return false;
    const rect = el.getBoundingClientRect();
    return rect.width > 2 && rect.height > 2;
  }

  function isInViewport(el) {
    const r = el.getBoundingClientRect();
    const vh = window.innerHeight || document.documentElement.clientHeight;
    const vw = window.innerWidth || document.documentElement.clientWidth;
    return r.bottom > 0 && r.right > 0 && r.top < vh && r.left < vw;
  }

  function deepQueryAll(selector, root = document) {
    const results = [];
    const seen = new Set();
    const visit = (node) => {
      if (!node || !node.querySelectorAll) return;
      try {
        const matched = node.querySelectorAll(selector);
        for (const el of matched) {
          if (!seen.has(el)) {
            seen.add(el);
            results.push(el);
          }
        }
        const all = node.querySelectorAll('*');
        for (const el of all) {
          if (el.shadowRoot) visit(el.shadowRoot);
          if (el.tagName === 'IFRAME') {
            try {
              const doc = el.contentDocument;
              if (doc && doc.body) visit(doc);
            } catch (_) {}
          }
        }
      } catch (_) {}
    };
    visit(root);
    return results;
  }

  function deepActiveElement() {
    let el = document.activeElement;
    while (el && el.shadowRoot && el.shadowRoot.activeElement) {
      el = el.shadowRoot.activeElement;
    }
    return el;
  }

  function isHiddenInjectionTrap(el) {
    if (!el || el.nodeType !== 1) return false;
    try {
      const rawStyle = (el.getAttribute('style') || '').toLowerCase().replace(/\s+/g, '');
      if (rawStyle.includes('display:none') || rawStyle.includes('visibility:hidden') ||
          rawStyle.includes('opacity:0') || rawStyle.includes('font-size:0') ||
          rawStyle.includes('clip-path:inset(100%)') || rawStyle.includes('clip:rect(0')) {
        return true;
      }
      if (/left:-\d{3,4}px|top:-\d{3,4}px|text-indent:-\d{3,4}px/.test(rawStyle)) return true;
      const st = window.getComputedStyle(el);
      if (st) {
        if (st.display === 'none' || st.visibility === 'hidden') return true;
        const op = parseFloat(st.opacity);
        if (!Number.isNaN(op) && op <= 0.02) return true;
        const fs = parseFloat(st.fontSize);
        if (!Number.isNaN(fs) && fs <= 0.5) return true;
        if (st.position === 'absolute' || st.position === 'fixed') {
          const left = parseFloat(st.left);
          const top = parseFloat(st.top);
          if ((!Number.isNaN(left) && left < -1000) || (!Number.isNaN(top) && top < -1000)) return true;
        }
      }
    } catch (_) {}
    return false;
  }

  function stripHiddenTraps(original, clone) {
    try {
      const origNodes = original.querySelectorAll('*');
      const cloneNodes = clone.querySelectorAll('*');
      const len = Math.min(origNodes.length, cloneNodes.length);
      for (let i = len - 1; i >= 0; i--) {
        if (isHiddenInjectionTrap(origNodes[i]) && clone.contains(cloneNodes[i])) {
          cloneNodes[i].remove();
        }
      }
    } catch (_) {}
  }

  function serializeTables(clone) {
    clone.querySelectorAll('table').forEach((table) => {
      if (!clone.contains(table)) return;
      const rows = Array.from(table.querySelectorAll('tr')).map((tr) => {
        const cells = Array.from(tr.querySelectorAll('th, td')).map((td) => clean(td.textContent));
        return cells.length ? '| ' + cells.join(' | ') + ' |' : '';
      }).filter(Boolean);
      if (rows.length > 0) {
        table.replaceWith(document.createTextNode('\n' + rows.join('\n') + '\n'));
      }
    });
  }

  // ---------- BRAVE-STYLE COSMETIC AD & STUBBORN OVERLAY CLEANER ----------
  function cleanAds() {
    const active = deepActiveElement();
    const containsActive = (el) => {
      if (!active) return false;
      if (el.contains(active)) return true;
      let cur = active;
      while (cur) {
        const root = cur.getRootNode && cur.getRootNode();
        if (root && root.host) {
          if (el.contains(root.host) || el === root.host) return true;
          cur = root.host;
        } else break;
      }
      return false;
    };
    const protectedInput = el => containsActive(el) ||
      el.matches('input,select,textarea,[contenteditable]') ||
      !!el.querySelector('form,input,select,textarea,[contenteditable],[role="dialog"],[role="textbox"]');
    // Never strip fixed overlays on Google Search / AI Overview so Google's interactive AI input stays intact
    if (/(^|\.)google\.(com|co\.id)$/i.test(location.hostname || '')) {
      return { removed: 0 };
    }
    let removed = 0;
    const adSelectors = [
      'ins.adsbygoogle',
      'iframe[src*="doubleclick" i]',
      'iframe[src*="googlesyndication" i]',
      'iframe[src*="exoclick" i]',
      'iframe[src*="popads" i]',
      'iframe[src*="adsterra" i]',
      'iframe[src*="highcpmgate" i]',
      'iframe[id*="google_ads" i]',
      '[id*="ad-overlay" i]',
      '[class*="ad-overlay" i]',
      '[class*="popup-ads" i]',
      '[class*="floating-ads" i]',
      '[class*="sticky-ad" i]',
      '[class*="ads-popup" i]',
      '[id*="floating-banner" i]',
      '.iklanslot', '.banner-iklan', '.iklan-tengah', '.iklan-bawah', '.ads-floating',
      '[data-ad-slot]', '[data-ad-client]'
    ];
    for (const sel of adSelectors) {
      try {
        document.querySelectorAll(sel).forEach((el) => {
          if (protectedInput(el)) return;
          el.remove();
          removed++;
        });
      } catch (_) {}
    }

    // Remove stubborn full-screen ad clickjacking overlays / fake-close traps
    const vw = window.innerWidth || 390;
    const vh = window.innerHeight || 800;
    const adHrefRe = /doubleclick|googlesyndication|popads|popcash|propeller|exoclick|adsterra|highcpm|monetag|bet365|1xbet|slot|casino|judi|shrtfly|ouo\.io|clickadu/i;

    for (const el of document.querySelectorAll('div, section, aside')) {
      if (protectedInput(el) || (el.id && el.id.startsWith('__browtic_'))) continue;
      if (el.closest('form, [role="dialog"][aria-label*="login" i]')) continue;
      const st = window.getComputedStyle(el);
      if (st.position !== 'fixed' && st.position !== 'absolute') continue;
      const z = parseInt(st.zIndex, 10) || 0;
      if (z < 900) continue;
      const r = el.getBoundingClientRect();
      if (r.width < vw * 0.55 || r.height < vh * 0.35) continue;

      const txt = safeLower(el.innerText);
      const links = Array.from(el.querySelectorAll('a[href]'));
      const hasAdLink = links.some((a) => adHrefRe.test(a.href || ''));
      const isTransparentTrap = txt.length === 0 && (st.backgroundColor === 'rgba(0, 0, 0, 0)' || st.backgroundColor === 'transparent' || parseFloat(st.opacity) < 0.08);
      const hasAdKeyword = /\b(iklan|advertisement|sponsored|tutup iklan|lewati iklan|close ad|skip ad)\b/i.test(txt) && txt.length < 280;

      if (hasAdLink || isTransparentTrap || hasAdKeyword) {
        el.remove();
        removed++;
      }
    }

    if (removed && !document.querySelector('[role="dialog"],dialog[open]')) {
      for (const root of [document.body, document.documentElement]) {
        if (root && root.style.overflow === 'hidden') root.style.overflow = '';
      }
    }
    return { removed };
  }

  function detectBlocker(mode) {
    const captchaSelectors = [
      'iframe[src*="captcha" i]',
      'iframe[src*="recaptcha" i]',
      'iframe[src*="turnstile" i]',
      '.g-recaptcha',
      '.h-captcha',
      '.cf-turnstile',
      '#challenge-form',
      '#cf-challenge-running'
    ];
    for (const sel of captchaSelectors) {
      for (const el of deepQueryAll(sel)) {
        const rect = el.getBoundingClientRect();
        if (isLayoutVisible(el) && rect.width > 30 && rect.height > 25) {
          return {
            type: 'captcha',
            message: 'Verifikasi manusia (CAPTCHA) terdeteksi. Selesaikan verifikasi di layar lalu ketuk Lanjutkan.'
          };
        }
      }
    }

    const bodyText = clean(document.body ? document.body.innerText : '');
    if (
      bodyText.length < 1800 &&
      /verify you are human|verifikasi bahwa anda manusia|checking your browser|just a moment\.\.\.|i am not a robot|saya bukan robot|attention required! \| cloudflare/i.test(bodyText)
    ) {
      return {
        type: 'captcha',
        message: 'Halaman meminta verifikasi keamanan/CAPTCHA. Selesaikan di layar lalu ketuk Lanjutkan.'
      };
    }

    if (mode === 'extract') return null;

    // Payment wall check
    const ccInputs = deepQueryAll('input[autocomplete^="cc-"], input[name*="cardnumber" i], input[name*="card_number" i], input[name*="cvv" i]');
    for (const el of ccInputs) {
      if (isLayoutVisible(el)) {
        const r = el.getBoundingClientRect();
        if (r.width > 40 && r.height > 18) {
          return {
            type: 'payment',
            message: 'Halaman pembayaran terdeteksi. Browtic berhenti otomatis demi keamanan Anda.'
          };
        }
      }
    }

    // Only treat as login wall on short dedicated login pages (never on Google Forms / articles)
    if (!/docs\.google\.com\/forms/i.test(location.href)) {
      const pwInputs = deepQueryAll('input[type="password"]').filter((el) => {
        if (!isLayoutVisible(el)) return false;
        const r = el.getBoundingClientRect();
        return r.width >= 80 && r.height >= 20 && !el.closest('header, nav, [role="banner"]');
      });
      if (pwInputs.length > 0 && bodyText.length < 1800) {
        return {
          type: 'login',
          message: 'Halaman memerlukan login. Masuk secara manual lalu ketuk Lanjutkan.'
        };
      }
    }
    return null;
  }

  function ensureVisuals() {
    if (!document.getElementById('__browtic_style')) {
      const style = document.createElement('style');
      style.id = '__browtic_style';
      style.textContent = `
        #__browtic_cursor {
          position: fixed; left: 0; top: 0; width: 22px; height: 22px;
          pointer-events: none; z-index: 2147483647;
          transform: translate(-100px, -100px);
          transition: transform 280ms cubic-bezier(0.22, 1, 0.36, 1), opacity 200ms ease;
          filter: drop-shadow(0 2px 8px rgba(74, 84, 200, 0.55));
          opacity: 0;
        }
        #__browtic_ring {
          position: fixed; left: 0; top: 0; width: 0; height: 0;
          border-radius: 12px; border: 2px solid #5B6CF9;
          box-shadow: 0 0 0 3px rgba(91, 108, 249, 0.25);
          pointer-events: none; z-index: 2147483646;
          transition: all 240ms cubic-bezier(0.22, 1, 0.36, 1), opacity 200ms ease;
          opacity: 0;
        }
        #__browtic_toast {
          position: fixed; left: 50%; top: 12px; transform: translateX(-50%);
          background: rgba(15, 16, 32, 0.92); color: #F6F4FF;
          border-radius: 999px; padding: 6px 14px;
          font: 600 12px/1.2 -apple-system, Roboto, sans-serif;
          z-index: 2147483647; pointer-events: none;
          box-shadow: 0 4px 16px rgba(0,0,0,0.3);
          max-width: 86vw; white-space: nowrap; overflow: hidden; text-overflow: ellipsis;
          opacity: 0; transition: opacity 180ms ease;
        }
      `;
      (document.head || document.documentElement).appendChild(style);
    }
    let cursor = document.getElementById('__browtic_cursor');
    if (!cursor) {
      cursor = document.createElement('div');
      cursor.id = '__browtic_cursor';
      cursor.innerHTML = '<svg viewBox="0 0 24 24" width="22" height="22"><path d="M3 2l16 9-7.5 1.8L9 20z" fill="#5B6CF9" stroke="#FFFFFF" stroke-width="1.5" stroke-linejoin="round"/></svg>';
      document.documentElement.appendChild(cursor);
    }
    let ring = document.getElementById('__browtic_ring');
    if (!ring) {
      ring = document.createElement('div');
      ring.id = '__browtic_ring';
      document.documentElement.appendChild(ring);
    }
    let toast = document.getElementById('__browtic_toast');
    if (!toast) {
      toast = document.createElement('div');
      toast.id = '__browtic_toast';
      document.documentElement.appendChild(toast);
    }
    return { cursor, ring, toast };
  }

  function highlightElement(el, label) {
    try {
      const { cursor, ring, toast } = ensureVisuals();
      const rect = el.getBoundingClientRect();
      ring.style.left = Math.max(0, rect.left - 3) + 'px';
      ring.style.top = Math.max(0, rect.top - 3) + 'px';
      ring.style.width = Math.max(16, rect.width + 6) + 'px';
      ring.style.height = Math.max(16, rect.height + 6) + 'px';
      ring.style.opacity = '1';
      cursor.style.opacity = '1';
      cursor.style.transform = `translate(${Math.round(rect.left + Math.min(rect.width / 2, 100))}px, ${Math.round(rect.top + rect.height / 2)}px)`;
      if (label) {
        toast.textContent = label;
        toast.style.opacity = '1';
      }
      clearTimeout(window.__browticVisualTimer);
      window.__browticVisualTimer = setTimeout(() => {
        ring.style.opacity = '0';
        toast.style.opacity = '0';
      }, 1200);
    } catch (_) {}
  }

  function clearVisuals() {
    for (const id of ['__browtic_cursor', '__browtic_ring', '__browtic_toast']) {
      const el = document.getElementById(id);
      if (el) el.remove();
    }
    return { ok: true };
  }

  function dispatchRealClick(el) {
    const opts = { bubbles: true, cancelable: true, view: window };
    try { el.dispatchEvent(new PointerEvent('pointerdown', opts)); } catch (_) {}
    try { el.dispatchEvent(new MouseEvent('mousedown', opts)); } catch (_) {}
    try { el.focus(); } catch (_) {}
    try { el.dispatchEvent(new PointerEvent('pointerup', opts)); } catch (_) {}
    try { el.dispatchEvent(new MouseEvent('mouseup', opts)); } catch (_) {}
    try {
      el.click();
    } catch (_) {
      el.dispatchEvent(new MouseEvent('click', opts));
    }
  }

  function setNativeValue(el, value) {
    if (el.isContentEditable) {
      el.innerText = value;
      try { el.dispatchEvent(new InputEvent('input', { bubbles: true, data: value, inputType: 'insertText' })); }
      catch (_) { el.dispatchEvent(new Event('input', { bubbles: true })); }
      el.dispatchEvent(new Event('change', { bubbles: true }));
      el.dispatchEvent(new Event('blur', { bubbles: true }));
      return;
    }
    const proto = el.tagName === 'TEXTAREA' ? HTMLTextAreaElement.prototype : HTMLInputElement.prototype;
    const desc = Object.getOwnPropertyDescriptor(proto, 'value');
    if (desc && desc.set) desc.set.call(el, value);
    else el.value = value;
    try { el.dispatchEvent(new InputEvent('input', { bubbles: true, data: value, inputType: 'insertText' })); }
    catch (_) { el.dispatchEvent(new Event('input', { bubbles: true })); }
    el.dispatchEvent(new Event('change', { bubbles: true }));
    el.dispatchEvent(new Event('blur', { bubbles: true }));
  }

  function extractArticle() {
    const blocker = detectBlocker('extract');
    if (blocker) return { blocker, text: '', title: document.title, url: publicUrl(location.href) };

    const mainCandidates = [
      document.querySelector('article'),
      document.querySelector('main'),
      document.querySelector('[role="main"]'),
      document.querySelector('.post-content, .entry-content, .article-content, .article-body, #content, .content')
    ].filter(Boolean);

    let source = document.body;
    for (const c of mainCandidates) {
      if (clean(c.innerText).length >= 200) {
        source = c;
        break;
      }
    }
    const clone = source.cloneNode(true);
    stripHiddenTraps(source, clone);
    clone.querySelectorAll('script, style, noscript, svg, canvas, iframe, nav, footer, aside, [hidden], [aria-hidden="true"], .ads, .advertisement, .cookie-banner, #__browtic_cursor, #__browtic_ring, #__browtic_toast').forEach((n) => n.remove());
    serializeTables(clone);
    const headings = Array.from(clone.querySelectorAll('h1, h2, h3')).map((h) => clean(h.textContent)).filter((t) => t.length > 2 && t.length < 180).slice(0, 20);
    return {
      title: clean(document.title),
      url: publicUrl(location.href),
      headings,
      text: clean(clone.textContent).slice(0, 16000),
      linksCount: document.querySelectorAll('a[href]').length
    };
  }

  const DOWNLOAD_HINT_RE = /\.(mp4|mkv|avi|webm|zip|rar|7z|pdf|apk|exe|dmg|iso|mp3|flac|docx?|xlsx?|pptx?)(\?|$|#)|download|unduh|pixeldrain|mega\.nz|gofile|mediafire|drive\.google|krakenfiles|acefile|desudrive|mirror|batch|1080p|720p|480p|360p/i;

  function sensitive(el) {
    return el.matches('input[type="password"],input[type="email"],input[type="tel"],[autocomplete^="cc-"],[autocomplete*="password"],[autocomplete="username"],[autocomplete="one-time-code"]') ||
      /password|passwd|sandi|otp|cvv|cardnumber|kartu kredit|username|e-?mail|nomor telepon|\bnim\b/i.test(
        [el.name, el.id, el.placeholder, el.getAttribute('aria-label')].join(' '));
  }

  function publicText(el) {
    const copy = el.cloneNode(true);
    stripHiddenTraps(el, copy);
    copy.querySelectorAll('script,style,noscript,input,textarea,select,[contenteditable],[role="textbox"],[hidden],[aria-hidden="true"]').forEach(n => n.remove());
    return clean(copy.textContent);
  }

  function publicUrl(raw) {
    try {
      const u = new URL(raw);
      return /^https?:$/.test(u.protocol) ? u.origin + u.pathname : '';
    } catch { return ''; }
  }

  // DOM identity stays in this document. Replacing a node or changing the
  // destination after observation invalidates the old action.
  const observedNode = Symbol.for('browtic.observed.node');
  function identity(el) {
    return JSON.stringify([el.tagName, el.type, el.getAttribute('role'), el.getAttribute('aria-label'),
      el.getAttribute('name'), el.getAttribute('placeholder'), el.href || el.closest('a')?.href || '',
      el.form?.action || '', el.matches('button,a,[role="button"],[role="link"]') ? publicText(el) : '']);
  }

  // An autofocus search box can stay focused after our own type action.
  // Track only ownership, never the field contents. The next edit or blur hands it back.
  const agentInput = Symbol.for('browtic.agent.input');
  function markAgentInput(el) {
    if (el[agentInput]) return;
    el[agentInput] = true;
    function release() {
      delete el[agentInput];
      el.removeEventListener('input', release, true);
      el.removeEventListener('blur', release, true);
    }
    el.addEventListener('input', release, true);
    el.addEventListener('blur', release, true);
  }

  function editing() {
    const el = deepActiveElement();
    if (!el || !el.matches('input,textarea,[contenteditable=true],[role=textbox]')) return false;
    if (el.matches('input[type=button],input[type=radio],input[type=checkbox],input[type=submit]')) return false;
    return !el[agentInput] && !!(el.value || el.innerText);
  }

  function observeDom(p) {
    const blocker = detectBlocker('observe');
    deepQueryAll('[data-browtic-id]').forEach((el) => el.removeAttribute('data-browtic-id'));

    const interactiveSel = 'a[href], button, input:not([type="hidden"]), textarea, select, [role="button"], [role="link"], [role="tab"], [role="menuitem"], [role="option"], [role="radio"], [role="checkbox"], [contenteditable="true"], [onclick]';
    const raw = deepQueryAll(interactiveSel).filter((el) => {
      if (!isLayoutVisible(el)) return false;
      if (sensitive(el)) return false;
      if (el.id && el.id.startsWith('__browtic_')) return false;
      const r = el.getBoundingClientRect();
      return r.width >= 10 && r.height >= 10 && !el.disabled;
    });

    const inView = raw.filter(isInViewport);
    const outView = raw.filter((el) => !isInViewport(el));
    const ordered = inView.concat(outView).slice(0, 65);

    const elements = [];
    const downloadLinks = [];
    ordered.forEach((el, idx) => {
      const id = idx + 1;
      el.setAttribute('data-browtic-id', String(id));
      el[observedNode] = identity(el);
      const tag = el.tagName.toLowerCase();
      const type = (el.getAttribute('type') || '').toLowerCase();
      const role = (el.getAttribute('role') || '').toLowerCase();
      const text = clean(el.matches('input,textarea,select,[contenteditable],[role="textbox"]') ? '' : publicText(el) || el.getAttribute('title')).slice(0, 80);
      const placeholder = clean(el.getAttribute('placeholder') || '').slice(0, 50);
      const aria = clean(el.getAttribute('aria-label') || '').slice(0, 50);
      const href = tag === 'a' && el.href ? publicUrl(el.href).slice(0, 200) : '';

      const item = { id, tag };
      if (type) item.type = type;
      if (role) item.role = role;
      if (text) item.text = text;
      if (placeholder) item.placeholder = placeholder;
      if (aria && aria !== text) item.aria = aria;
      if (href) item.href = href;
      if (type === 'checkbox' || type === 'radio') item.checked = !!el.checked;
      item.inView = isInViewport(el);
      elements.push(item);

      if (href && (DOWNLOAD_HINT_RE.test(href) || DOWNLOAD_HINT_RE.test(text))) {
        downloadLinks.push({ id, text: text || href.split('/').pop() || 'download', href });
      }
    });

    return {
      url: publicUrl(location.href),
      title: clean(document.title),
      editing: editing(),
      networkError: location.protocol === 'chrome-error:' ||
        (!!document.querySelector('#main-frame-error, #errorPageContainer') &&
          /\b(?:ERR_(?:NAME_NOT_RESOLVED|CONNECTION_REFUSED|CONNECTION_TIMED_OUT|TOO_MANY_REDIRECTS)|DNS_PROBE_FINISHED_NXDOMAIN)\b/i.test(document.body?.innerText || '')),
      readyState: document.readyState,
      scrollY: Math.round(window.scrollY || 0),
      scrollHeight: Math.round(document.documentElement.scrollHeight || 0),
      viewportHeight: Math.round(window.innerHeight || 0),
      blocker,
      text: document.body ? publicText(document.body).slice(0, 1400) : '',
      elements,
      downloadLinks: downloadLinks.slice(0, 20)
    };
  }

  function isSearch(el) {
    return !!el && (el.matches('[role="search"]') ||
      !!el.querySelector('input[type="search"],input[name="q"],input[name="search"]') ||
      /\b(cari|search)\b/i.test(el.querySelector('button')?.innerText || '')) &&
      !el.querySelector('input[type="password"],input[type="radio"],textarea,[autocomplete^="cc-"]');
  }

  function performAct(p) {
    const type = p.type;
    if (type === 'clear_visuals') return clearVisuals();
    if (editing()) return { ok: false, editing: true };
    if (type === 'scroll') {
      const dir = p.direction || 'down';
      const amt = p.amount || Math.round((window.innerHeight || 600) * 0.8);
      if (dir === 'top') window.scrollTo({ top: 0, behavior: 'instant' });
      else if (dir === 'bottom') window.scrollTo({ top: document.documentElement.scrollHeight, behavior: 'instant' });
      else if (dir === 'up') window.scrollBy({ top: -amt, behavior: 'instant' });
      else window.scrollBy({ top: amt, behavior: 'instant' });
      return { ok: true, scrollY: Math.round(window.scrollY || 0) };
    }
    if (!Number.isInteger(p.id)) return { ok: false };
    const el = deepQueryAll(`[data-browtic-id="${p.id}"]`)[0];
    if (!el) return { ok: false, error: `Elemen ID ${p.id} tidak ditemukan.` };
    if (sensitive(el) || el.disabled || !isLayoutVisible(el) || el[observedNode] !== identity(el)) return { ok: false };
    try { el.scrollIntoView({ behavior: 'instant', block: 'center' }); } catch (_) {}

    if (type === 'click') {
      if ((el.form && el.type === 'submit' && !isSearch(el.form)) ||
          /^(submit|kirim|bayar|kumpulkan|hapus|delete|checkout|masuk|login)\b/i.test(clean(el.innerText || el.value || el.getAttribute('aria-label')))) {
        return { ok: false };
      }
      const label = clean(el.innerText || el.getAttribute('aria-label') || el.value || 'elemen').slice(0, 38);
      highlightElement(el, `Klik: ${label}`);
      if (el.tagName === 'A' && el.getAttribute('target') === '_blank' && p.sameTab !== false) {
        el.removeAttribute('target');
      }
      dispatchRealClick(el);
      return { ok: true, clickedText: label, href: el.tagName === 'A' ? el.href : '' };
    }
    if (type === 'type') {
      if (!el.matches('input[type=text],input:not([type]),input[type=search],textarea,[contenteditable=true]') ||
          (p.submit && !isSearch(el.closest('form,[role=search]')) && el.type !== 'search')) return { ok: false };
      const txt = String(p.text ?? '');
      highlightElement(el, 'Mengisi kolom');
      setNativeValue(el, txt);
      if (el.matches(':focus')) markAgentInput(el);
      if (p.submit) {
        const keyOpts = { key: 'Enter', code: 'Enter', keyCode: 13, which: 13, bubbles: true, cancelable: true };
        el.dispatchEvent(new KeyboardEvent('keydown', keyOpts));
        el.dispatchEvent(new KeyboardEvent('keyup', keyOpts));
        const form = el.closest('form');
        if (form) {
          if (!isSearch(form) || typeof form.requestSubmit !== 'function') return { ok: false };
          form.requestSubmit();
        }
      }
      return { ok: p.submit || (el.isContentEditable ? el.innerText : el.value) === txt };
    }
    if (type === 'select') {
      if (el.tagName !== 'SELECT') return { ok: false, error: 'Bukan dropdown select.' };
      const want = safeLower(p.value);
      const opts = Array.from(el.options);
      let idx = opts.findIndex((o) => safeLower(o.value) === want || safeLower(o.text) === want);
      if (idx === -1 && Number.isInteger(Number(p.value))) idx = Number(p.value) - 1;
      if (idx === -1) idx = opts.findIndex((o) => safeLower(o.text).includes(want));
      if (idx < 0 || idx >= opts.length) return { ok: false, error: `Opsi '${p.value}' tidak ditemukan.` };
      el.selectedIndex = idx;
      el.dispatchEvent(new Event('input', { bubbles: true }));
      el.dispatchEvent(new Event('change', { bubbles: true }));
      return { ok: true, selected: opts[idx].text };
    }
    return { ok: false, error: `Aksi '${type}' tidak dikenal.` };
  }

  // ---------- UNIVERSAL 50+ QUESTION QUIZ / GOOGLE FORMS DETECTOR ----------

  const CODE_SYNTAX_RE = /\b(def |function |public static|private |class |#include|console\.log|System\.out|SELECT .+ FROM|int main|printf\(|for\s*\(|while\s*\(|return |import |const |let |var )\b/;

  function extractTextWithCode(root) {
    if (!root) return { text: '', hasMedia: false, hasCode: false };
    let hasMedia = false;
    let hasCode = false;
    const codeBlocks = [];
    const clone = root.cloneNode(true);
    stripHiddenTraps(root, clone);
    clone.querySelectorAll('script, style, noscript, [hidden], [aria-hidden="true"], .feedback, .accesshide, .sr-only').forEach((n) => n.remove());
    serializeTables(clone);

    // Preserve <pre> and multi-line <code> / highlighter blocks verbatim with indentation & newlines!
    const preNodes = Array.from(clone.querySelectorAll('pre, .hljs, .prism, .code-block, .highlight'));
    preNodes.forEach((pre) => {
      if (!clone.contains(pre)) return;
      // Avoid double-capturing nested pre/code highlighter containers
      if (pre.parentElement && pre.parentElement.closest('pre, .hljs, .prism, .code-block, .highlight')) return;
      const rawCode = String(pre.textContent || '').replace(/\r\n/g, '\n').replace(/^\n+|\n+$/g, '');
      if (rawCode.trim().length > 0) {
        hasCode = true;
        const token = `__BROWTIC_CODE_${codeBlocks.length}__`;
        codeBlocks.push('\n```\n' + rawCode + '\n```\n');
        const holder = document.createTextNode(' ' + token + ' ');
        pre.replaceWith(holder);
      }
    });

    // Preserve inline <code> tags clearly
    clone.querySelectorAll('code').forEach((c) => {
      const raw = String(c.textContent || '').replace(/\r\n/g, '\n');
      if (raw.includes('\n')) {
        hasCode = true;
        const token = `__BROWTIC_CODE_${codeBlocks.length}__`;
        codeBlocks.push('\n```\n' + raw.replace(/^\n+|\n+$/g, '') + '\n```\n');
        c.replaceWith(document.createTextNode(' ' + token + ' '));
      } else if (raw.trim().length > 0) {
        hasCode = true;
        c.replaceWith(document.createTextNode(' `' + raw.trim() + '` '));
      }
    });

    clone.querySelectorAll('.katex, mjx-container, .MathJax, math').forEach((m) => {
      hasMedia = true;
      const ann = m.querySelector('annotation');
      const alt = ann ? ann.textContent : (m.getAttribute('aria-label') || m.textContent);
      m.replaceWith(document.createTextNode(' ' + clean(alt) + ' '));
    });
    clone.querySelectorAll('img').forEach((img) => {
      hasMedia = true;
      const alt = clean(img.getAttribute('alt') || '');
      img.replaceWith(document.createTextNode(alt ? ` [Gambar: ${alt}] ` : ' [Gambar] '));
    });

    // Preserve paragraph breaks roughly when joining non-code text
    clone.querySelectorAll('br, p, div, h1, h2, h3, h4, li').forEach((el) => {
      if (el.tagName === 'BR') el.replaceWith(document.createTextNode(' '));
      else el.appendChild(document.createTextNode(' '));
    });

    let text = clean(clone.textContent);
    if (CODE_SYNTAX_RE.test(text)) hasCode = true;
    codeBlocks.forEach((snippet, idx) => {
      text = text.replace(`__BROWTIC_CODE_${idx}__`, snippet);
    });
    text = text.trim();
    return { text, hasMedia, hasCode };
  }

  function extractTextWithMedia(root) {
    const info = extractTextWithCode(root);
    return { text: info.text, hasMedia: info.hasMedia };
  }

  function getOptionLabel(input) {
    // Google Forms / ARIA custom radio/checkbox often carry label in aria-label or sibling span
    if (input.getAttribute('role') === 'radio' || input.getAttribute('role') === 'checkbox') {
      const aria = clean(input.getAttribute('aria-label') || '');
      if (aria) return aria;
      const wrap = input.closest('label, .docssharedWizToggleLabeledContainer, .nWQGrd, div');
      const txt = wrap ? clean(wrap.innerText) : '';
      if (txt) return txt;
    }
    if (input.labels && input.labels.length > 0) {
      const { text } = extractTextWithMedia(input.labels[0]);
      if (text) return text;
    }
    if (input.id) {
      try {
        const lbl = document.querySelector(`label[for="${CSS.escape(input.id)}"]`);
        if (lbl) {
          const { text } = extractTextWithMedia(lbl);
          if (text) return text;
        }
      } catch (_) {}
    }
    const aria = clean(input.getAttribute('aria-label') || '');
    if (aria) return aria;
    const parent = input.closest('label, li, td, .form-check, .radio, .checkbox, [class*="option" i], [class*="choice" i], div');
    if (parent) {
      const clone = parent.cloneNode(true);
      clone.querySelectorAll('input, script, style').forEach((n) => n.remove());
      const t = clean(clone.textContent);
      if (t) return t;
    }
    return clean(input.value || '');
  }

  function extractQuestionPrompt(block, optionEls) {
    // ALWAYS extract the FULL non-option body of the question block so sibling <pre><code> blocks
    // below <h3> / .M7eMe headings are NEVER dropped!
    const clone = block.cloneNode(true);
    const optTexts = new Set(optionEls.map((o) => clean(o.innerText || o.getAttribute('aria-label') || '')).filter((t) => t.length > 0 && t.length < 220));
    clone.querySelectorAll('script, style, input, textarea, select, [contenteditable], [role="textbox"], button, [role="radiogroup"], [role="radio"], [role="checkbox"], [role="option"], [hidden], .feedback, .accesshide, .sr-only, .CodeMirror, .monaco-editor, .ace_editor').forEach((n) => n.remove());
    clone.querySelectorAll('label, li, [class*="option" i], [class*="choice" i], [class*="pilihan" i]').forEach((el) => {
      if (el.querySelector('pre, code')) return;
      const t = clean(el.textContent);
      if (optTexts.has(t)) el.remove();
    });
    // Remove leaf duplicate option text nodes without ever touching <pre>/<code>
    clone.querySelectorAll('span, div').forEach((el) => {
      if (el.children.length > 0 || el.closest('pre, code')) return;
      if (optTexts.has(clean(el.textContent))) el.remove();
    });
    const info = extractTextWithCode(clone);
    if (info.text.length >= 2) return info;

    const heading = block.querySelector('.M7eMe, [role="heading"], legend, .qtext, .question-text, .question-title, .soal-text, h1, h2, h3, h4');
    if (heading) return extractTextWithCode(heading);
    return info;
  }

  function findSubmitButton() {
    const btns = Array.from(document.querySelectorAll('button, input[type="submit"], [role="button"]')).filter(isLayoutVisible);
    return btns.find((b) => {
      const label = safeLower(b.innerText || b.value || b.getAttribute('aria-label') || '');
      return /\b(submit|kirim|selesai|finish|kumpulkan|turn in|simpan.*jawaban|finish attempt)\b/i.test(label) &&
        !/next|berikutnya|selanjutnya|kembali|prev|batal|cancel|clear form|kosongkan/i.test(label);
    }) || null;
  }

  function findCustomOptionCards(block) {
    const ariaOpts = Array.from(block.querySelectorAll('[role="radio"], [role="checkbox"], [role="option"]')).filter(isLayoutVisible);
    if (ariaOpts.length >= 2 && ariaOpts.length <= 12) return ariaOpts;

    const classOpts = Array.from(block.querySelectorAll('button, li, [class*="option" i], [class*="choice" i], [class*="pilihan" i], [class*="answer-item" i], [tabindex="0"]'))
      .filter((el) => {
        if (!isLayoutVisible(el)) return false;
        const txt = clean(el.innerText || el.getAttribute('aria-label') || '');
        if (!txt || txt.length > 260) return false;
        if (/^(next|berikutnya|selanjutnya|prev|kembali|submit|kirim|selesai|reset|clear|bantuan|hint|kosongkan formulir)$/i.test(txt)) return false;
        return el.tagName === 'BUTTON' || el.getAttribute('role') === 'button' || el.getAttribute('tabindex') === '0' || window.getComputedStyle(el).cursor === 'pointer';
      });
    const leaf = classOpts.filter((el) => !classOpts.some((other) => other !== el && el.contains(other)));
    return leaf.length >= 2 && leaf.length <= 10 ? leaf : [];
  }

  function scanQuestions() {
    const blocker = detectBlocker('scan');
    if (blocker) return { blocker, error: blocker.message, qs: [], links: [], hasNextButton: false };

    deepQueryAll('[data-browtic-q], [data-browtic-opt], [data-browtic-next]').forEach((el) => {
      el.removeAttribute('data-browtic-q');
      el.removeAttribute('data-browtic-opt');
      el.removeAttribute('data-browtic-next');
    });

    const controlsSel = 'textarea, select, input:not([type]), input[type="text"], input[type="number"], input[type="email"], input[type="radio"], input[type="checkbox"], [contenteditable="true"], [role="combobox"]';
    // NOTE: Do NOT put [role="radiogroup"] directly here so we never drop its parent [role="listitem"] / .Qr7Oae holding the question heading!
    const semanticSel = '.Qr7Oae, .freebirdFormviewerComponentsQuestionBaseRoot, .que, .question, .question-card, .quiz-question, [data-question], [data-question-id], [data-qid], fieldset, [role="listitem"], [class*="question-box" i], [class*="question-item" i], [class*="quiz-item" i], [class*="soal" i], [id*="question-" i], [id*="soal-" i]';

    const matchedBlocks = [];
    const pushIfNew = (el) => {
      if (!el || !isLayoutVisible(el)) return;
      if (el === document.body || el === document.documentElement) return;
      if (matchedBlocks.some((b) => b === el)) return;
      matchedBlocks.push(el);
    };

    // Pass 1: Semantic containers (Google Forms, Moodle, Quiz plugins, custom cards)
    const semanticCandidates = deepQueryAll(semanticSel).filter((b) => {
      if (!isLayoutVisible(b)) return false;
      if (b.tagName === 'HEADER' || b.tagName === 'NAV' || b.tagName === 'FOOTER') return false;
      const hasCtrl = b.querySelector(controlsSel + ', [role="radio"], [role="checkbox"], [role="option"]');
      if (hasCtrl) return true;
      return findCustomOptionCards(b).length >= 2;
    });

    // Keep innermost semantic containers that still hold controls (avoids double-wrapping outer list vs single item)
    const leafSemantic = semanticCandidates.filter((b) => {
      return !semanticCandidates.some((other) => other !== b && b.contains(other));
    });
    leafSemantic.forEach(pushIfNew);

    // Pass 2: Fallback clustering for native controls (handles plain forms, Bootstrap/Tailwind, CBT tables)
    const orphanControls = deepQueryAll(controlsSel).filter((c) => {
      if (!isLayoutVisible(c)) return false;
      if (c.closest('header, nav, footer, [role="search"], form[action*="search" i]')) return false;
      if (c.type === 'search' || /search|cari|filter/i.test(c.name || c.placeholder || '')) return false;
      return !matchedBlocks.some((b) => b.contains(c));
    });

    const usedOrphans = new Set();
    for (const c of orphanControls) {
      if (usedOrphans.has(c)) continue;
      if (c.type === 'radio' && c.name) {
        const group = orphanControls.filter((x) => x.type === 'radio' && x.name === c.name);
        group.forEach((x) => usedOrphans.add(x));
        let anc = c.parentElement;
        while (anc && anc !== document.body && !group.every((g) => anc.contains(g))) anc = anc.parentElement;
        // Walk up 1–2 levels to capture the question text sibling if container only holds options
        if (anc && anc.parentElement && anc.parentElement !== document.body) {
          const up = anc.parentElement;
          const upRadioNames = new Set(Array.from(up.querySelectorAll('input[type="radio"]')).map((r) => r.name));
          if (upRadioNames.size === 1 && clean(up.innerText).length < 900) anc = up;
        }
        pushIfNew(anc);
      } else if (c.type === 'checkbox' && c.name) {
        const group = orphanControls.filter((x) => x.type === 'checkbox' && x.name === c.name);
        group.forEach((x) => usedOrphans.add(x));
        let anc = c.parentElement;
        while (anc && anc !== document.body && !group.every((g) => anc.contains(g))) anc = anc.parentElement;
        pushIfNew(anc);
      } else {
        usedOrphans.add(c);
        let anc = c.parentElement;
        while (anc && anc !== document.body && clean(anc.innerText).length < 8) anc = anc.parentElement;
        if (anc && anc !== document.body) pushIfNew(anc);
      }
    }

    // Pass 3: Custom clickable div/button cards if nothing found yet
    if (matchedBlocks.length === 0) {
      const containers = Array.from(document.querySelectorAll('section, article, form, div, main')).filter((el) => {
        if (!isLayoutVisible(el)) return false;
        const cards = findCustomOptionCards(el);
        const txt = clean(el.innerText);
        return cards.length >= 2 && cards.length <= 6 && txt.length > 15 && txt.length < 1800;
      });
      containers.filter((b) => !containers.some((other) => other !== b && b.contains(other))).forEach(pushIfNew);
    }

    const qs = [];
    matchedBlocks.sort((a, b) => {
      if (a.ownerDocument === b.ownerDocument) {
        return a.compareDocumentPosition(b) & Node.DOCUMENT_POSITION_PRECEDING ? 1 : -1;
      }
      return 0;
    });
    matchedBlocks.forEach((block) => {
      if (block.closest('[role="search"]') || Array.from(block.querySelectorAll(controlsSel)).some(sensitive)) return;
      const qId = qs.length + 1;
      const nativeInputs = Array.from(block.querySelectorAll(controlsSel)).filter((f) => isLayoutVisible(f) && !f.disabled && !f.readOnly && !sensitive(f));
      const ariaOptions = Array.from(block.querySelectorAll('[role="radio"], [role="checkbox"], [role="option"]')).filter(isLayoutVisible);

      let type = 'review';
      let options = [];
      let optionEls = [];
      let promptInfo = { text: '', hasMedia: false, hasCode: false };
      let answered = false;

      const nativeRadios = nativeInputs.filter((f) => f.type === 'radio');
      const nativeChecks = nativeInputs.filter((f) => f.type === 'checkbox');
      const nativeSelect = nativeInputs.find((f) => f.tagName === 'SELECT' && !f.multiple);
      const ariaCombo = nativeInputs.find((f) => f.getAttribute('role') === 'combobox');
      const nativeText = nativeInputs.find((f) => f.tagName === 'TEXTAREA' || f.isContentEditable || ['text', 'number', 'email', ''].includes(f.type));

      if (nativeRadios.length >= 2) {
        type = 'radio';
        optionEls = nativeRadios;
        answered = nativeRadios.some((f) => !!f.checked);
        options = nativeRadios.map((f, oi) => {
          f.setAttribute('data-browtic-opt', `${qId}-${oi + 1}`);
          return getOptionLabel(f);
        });
        promptInfo = extractQuestionPrompt(block, nativeRadios.map((f) => f.closest('label') || f));
      } else if (ariaCombo) {
        const listId = ariaCombo.getAttribute('aria-controls') || ariaCombo.getAttribute('aria-owns');
        const listRoot = (listId && (block.ownerDocument || document).getElementById(listId)) || block.querySelector('[role="listbox"]');
        const listOpts = listRoot ? Array.from(listRoot.querySelectorAll('[role="option"]')) : [];
        if (listOpts.length >= 2) {
          type = 'custom_radio';
          optionEls = listOpts;
          ariaCombo.setAttribute('data-browtic-combo', String(qId));
          answered = listOpts.some((o) => o.getAttribute('aria-selected') === 'true');
          options = listOpts.map((o, oi) => {
            o.setAttribute('data-browtic-opt', `${qId}-${oi + 1}`);
            return clean(o.textContent || o.getAttribute('aria-label') || `Pilihan ${oi + 1}`);
          });
          promptInfo = extractQuestionPrompt(block, [ariaCombo, ...listOpts]);
        }
      } else if (ariaOptions.length >= 2) {
        const isMulti = ariaOptions.some((o) => o.getAttribute('role') === 'checkbox');
        type = isMulti ? 'custom_multi' : 'custom_radio';
        optionEls = ariaOptions;
        answered = ariaOptions.some((o) => o.getAttribute('aria-checked') === 'true' || o.getAttribute('aria-selected') === 'true');
        options = ariaOptions.map((o, oi) => {
          o.setAttribute('data-browtic-opt', `${qId}-${oi + 1}`);
          return getOptionLabel(o) || `Pilihan ${oi + 1}`;
        });
        promptInfo = extractQuestionPrompt(block, ariaOptions);
      } else if (nativeChecks.length >= 2) {
        type = 'multi';
        optionEls = nativeChecks;
        answered = nativeChecks.some((f) => !!f.checked);
        options = nativeChecks.map((f, oi) => {
          f.setAttribute('data-browtic-opt', `${qId}-${oi + 1}`);
          return getOptionLabel(f);
        });
        promptInfo = extractQuestionPrompt(block, nativeChecks.map((f) => f.closest('label') || f));
      } else if (nativeSelect) {
        type = 'select';
        optionEls = [nativeSelect];
        answered = nativeSelect.selectedIndex > 0 && !!nativeSelect.value;
        nativeSelect.setAttribute('data-browtic-opt', `${qId}-1`);
        options = Array.from(nativeSelect.options).map((o) => clean(o.text));
        promptInfo = extractQuestionPrompt(block, [nativeSelect]);
      } else if (nativeText) {
        type = 'text';
        optionEls = [nativeText];
        const curVal = nativeText.isContentEditable ? clean(nativeText.innerText) : clean(nativeText.value);
        answered = curVal.length > 0;
        nativeText.setAttribute('data-browtic-opt', `${qId}-1`);
        promptInfo = extractQuestionPrompt(block, [nativeText]);
      } else {
        const cards = findCustomOptionCards(block);
        if (cards.length >= 2) {
          type = 'custom_radio';
          optionEls = cards;
          answered = cards.some((c) => c.getAttribute('aria-checked') === 'true' || c.getAttribute('aria-selected') === 'true');
          options = cards.map((c, oi) => {
            c.setAttribute('data-browtic-opt', `${qId}-${oi + 1}`);
            return clean(c.innerText || c.getAttribute('aria-label') || `Pilihan ${oi + 1}`);
          });
          promptInfo = extractQuestionPrompt(block, cards);
        }
      }

      if (!promptInfo.text && block.querySelector('img,canvas')) promptInfo.text = '[Gambar]';
      if (!promptInfo.text || promptInfo.text.length < 2 || type === 'review') return;
      block.setAttribute('data-browtic-q', String(qId));
      const media = mediaIn(block, optElsFor(block, qId)).map(({owner, node}) => ({
        owner, label: clean(node.getAttribute('alt')), width: node.naturalWidth || node.width || 0
      }));
      qs.push({
        id: qId,
        question: promptInfo.text,
        type,
        options, media,
        hasMedia: media.length > 0 || promptInfo.hasMedia,
        hasCode: !!promptInfo.hasCode,
        answered
      });
    });

    // Pagination links (?page=N, ?p=N, ?halaman=N)
    const links = [];
    const base = new URL(location.href);
    const pageKeys = ['page', 'p', 'halaman'];
    const restParams = (u) => {
      const sp = new URLSearchParams(u.search);
      pageKeys.forEach((k) => sp.delete(k));
      sp.sort();
      return sp.toString();
    };
    if (!/submit|finish|delete|logout|confirm|kirim|selesai/i.test(base.pathname + restParams(base))) {
      for (const a of document.querySelectorAll('a[href]')) {
        let u;
        try { u = new URL(a.href); } catch { continue; }
        if (u.origin !== base.origin || u.username || u.password || u.pathname !== base.pathname || restParams(u) !== restParams(base) || u.hash) continue;
        if (a.hasAttribute('download') || /submit|finish|kirim|selesai/i.test(a.textContent || '')) continue;
        const arr = [...u.searchParams].filter(([k]) => pageKeys.includes(k));
        if (arr.length !== 1 || !/^\d{1,5}$/.test(arr[0][1])) continue;
        if (u.href !== base.href && !links.includes(u.href)) links.push(u.href);
      }
    }

    const nextBtn = Array.from(document.querySelectorAll('button, a, input[type="button"], [role="button"]')).filter(isLayoutVisible).find((el) => {
      if (el.disabled || el.getAttribute('aria-disabled') === 'true') return false;
      if (el.classList && (el.classList.contains('disabled') || el.classList.contains('inactive'))) return false;
      const txt = safeLower(el.innerText || el.value || el.getAttribute('aria-label') || '');
      return /\b(next|berikutnya|selanjutnya|soal berikut)\b/i.test(txt) &&
        !/submit|kirim|selesai|finish|prev|sebelumnya|kembali|back/i.test(txt);
    });
    if (nextBtn && !isFinalControl(nextBtn)) nextBtn.setAttribute('data-browtic-next', '1');

    // Strip URL fragments so ?page=1#top and ?page=1 are never treated as different pages
    const cleanLinks = links.map((l) => l.split('#')[0]);
    const uniqueLinks = [...new Set(cleanLinks)];

    return {
      qs,
      links: uniqueLinks.slice(0, 30),
      hasNextButton: !!nextBtn && !isFinalControl(nextBtn),
      hasSubmitButton: !!findSubmitButton(),
      url: publicUrl(location.href),
      title: clean(document.title)
    };
  }

  function optElsFor(block, id) {
    const inside = Array.from(block.querySelectorAll(`[data-browtic-opt^="${id}-"]`));
    if (inside.length > 0) return inside;
    const combo = block.querySelector(`[data-browtic-combo="${id}"]`);
    const listId = combo && (combo.getAttribute('aria-controls') || combo.getAttribute('aria-owns'));
    const listRoot = listId && (block.ownerDocument || document).getElementById(listId);
    if (listRoot) return Array.from(listRoot.querySelectorAll(`[data-browtic-opt^="${id}-"]`));
    return inside;
  }

  function mediaIn(block, controls) {
    return Array.from(block.querySelectorAll('img,canvas')).map(node => {
      const index = controls.findIndex(el => el.contains(node) ||
        Array.from(el.labels || []).some(label => label.contains(node)));
      return { node, owner: index < 0 ? 'question' : 'option-' + (index + 1) };
    });
  }

  function targetFor(id) {
    if (!Number.isInteger(id)) return null;
    return deepQueryAll(`[data-browtic-q="${id}"]`)[0];
  }

  // Only elements inside the requested question. Never capture the whole tab.
  function mediaFor(id) {
    const block = targetFor(id);
    if (!block) return { images: [] };
    const items = mediaIn(block, optElsFor(block, id));
    if (items.length > 8) return { images: [] };
    const images = [];
    let total = 0;
    for (const {node, owner} of items) {
      try {
        const w = node.naturalWidth ?? node.width, h = node.naturalHeight ?? node.height;
        if (!w || !h) return { images: [] };
        const canvas = document.createElement('canvas');
        const ratio = Math.min(1, 1600 / Math.max(w, h));
        canvas.width = Math.max(1, Math.round(w * ratio));
        canvas.height = Math.max(1, Math.round(h * ratio));
        const ctx = canvas.getContext('2d');
        ctx.fillStyle = 'white';
        ctx.fillRect(0, 0, canvas.width, canvas.height);
        ctx.drawImage(node, 0, 0, canvas.width, canvas.height);
        const jpeg = canvas.toDataURL('image/jpeg', 0.92).split(',')[1];
        if (!jpeg || (total += jpeg.length) > 3000000) return { images: [] };
        images.push({ owner, jpeg });
      } catch { return { images: [] }; }
    }
    return { images };
  }

  function selected(el) {
    return !!el.checked || el.getAttribute('aria-checked') === 'true' ||
      el.getAttribute('aria-selected') === 'true';
  }

  function matchesAnswer(answer, write) {
    const block = targetFor(answer.id);
    if (!block || !isLayoutVisible(block)) return false;
    const controls = optElsFor(block, answer.id);
    const first = controls[0];
    if (!first || controls.some(el => el.disabled || el.readOnly || sensitive(el) ||
      el.getAttribute('aria-disabled') === 'true')) return false;
    if (write && block.contains(document.activeElement)) return false;
    const picks = answer.choices || [];
    if (first.tagName === 'SELECT') {
      const opt = first.options[picks[0] - 1];
      if (picks.length !== 1 || !opt || opt.disabled || !opt.value) return false;
      if (write) {
        if (first.selectedIndex > 0 && first.value) return false;
        first.selectedIndex = picks[0] - 1;
        first.dispatchEvent(new Event('input', { bubbles: true }));
        first.dispatchEvent(new Event('change', { bubbles: true }));
      }
      return first.isConnected && first.selectedIndex === picks[0] - 1;
    }
    if (first.tagName === 'TEXTAREA' || first.isContentEditable ||
        (first.tagName === 'INPUT' && !['radio', 'checkbox'].includes(first.type))) {
      const text = String(answer.text ?? '').trim();
      const read = () => (first.isContentEditable ? first.innerText : first.value).trim();
      if (!text || (write && read())) return false;
      if (write) setNativeValue(first, text);
      return first.isConnected && read() === text && first.validity?.valid !== false;
    }
    if (!Array.isArray(picks) || !picks.length || new Set(picks).size !== picks.length ||
        picks.some(n => !Number.isInteger(n) || n < 1 || n > controls.length)) return false;
    if (picks.length > 1 && !first.matches('[type=checkbox],[role=checkbox]')) return false;
    if (write) {
      if (controls.some(selected)) return false;
      const combo = block.querySelector(`[data-browtic-combo="${answer.id}"]`);
      if (combo && combo.getAttribute('aria-expanded') === 'false') {
        try { combo.click(); } catch (_) {}
      }
      for (const n of picks) {
        const el = controls[n - 1];
        if (!el.isConnected) return false;
        el.click();
      }
    }
    return controls.every((el, i) => el.isConnected && selected(el) === picks.includes(i + 1));
  }

  function fillQuestions(payloadObj, write = true) {
    const answers = Array.isArray(payloadObj) ? payloadObj : (payloadObj.answers || []);
    const verified = [];
    for (const a of answers) {
      if (a && !a.skip && !verified.includes(a.id) && matchesAnswer(a, write)) verified.push(a.id);
    }
    return { filled: verified.length, verified, submitted: false, allowSubmit: false };
  }

  function isFinalControl(el) {
    return el.disabled || el.getAttribute('aria-disabled') === 'true' ||
      (el.form && el.type === 'submit') ||
      /submit|kirim|finish|selesai|kumpulkan|logout|delete/i.test(
        [el.innerText, el.value, el.getAttribute('aria-label'), el.href].join(' ')) ||
      (el.href && new URL(el.href).origin !== location.origin);
  }

  function clickNextButton() {
    const btn = document.querySelector('[data-browtic-next="1"]');
    if (!btn || !isLayoutVisible(btn) || isFinalControl(btn)) return { ok: false };
    btn.click();
    return { ok: true };
  }

  function stamp() {
    return [performance.timeOrigin, document.body?.childElementCount, document.body?.textContent.length,
      document.querySelectorAll('a,button,input').length, window.scrollY].join('|');
  }

  switch (action) {
    case 'editing': return { editing: editing() };
    case 'ready': return { state: document.readyState };
    case 'clean_ads': return cleanAds();
    case 'extract': return extractArticle();
    case 'observe': return observeDom(payload || {});
    case 'act': {
      const before = stamp();
      return { ...performAct(payload || {}), before };
    }
    case 'changed': return { changed: stamp() !== payload.before };
    case 'detect_questions': return {
      found: !document.querySelector('input[type=password]') &&
        deepQueryAll('.question,.que,[role=radiogroup],input[type=radio],fieldset legend,[role=listitem] [role=textbox],.quiz-question,[role=combobox]').length > 0
    };
    case 'scan_questions': return scanQuestions();
    case 'question_media': return mediaFor(payload.id);
    case 'verify_questions': return fillQuestions(payload, false);
    case 'fill_questions': return fillQuestions(payload || {});
    case 'click_next': return clickNextButton();
    case 'clear_visuals': return clearVisuals();
    default: return { error: 'Unknown action: ' + action };
  }
})
