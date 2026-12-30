(function (action, payload) {
  'use strict';

  const clean = (s) => String(s || '').replace(/\s+/g, ' ').trim();
  const safeLower = (s) => clean(s).toLowerCase();

  function isVisible(el) {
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
        }
      } catch (_) {}
    };
    visit(root);
    return results;
  }

  function detectBlocker(mode) {
    // 1. Visible CAPTCHA widgets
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
        if (isVisible(el) && rect.width > 30 && rect.height > 25) {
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

    // 2. For article extraction, NEVER block because of login forms / hidden modals
    // unless the whole page has virtually no content.
    if (mode === 'extract') {
      return null;
    }

    // 3. Visible payment checkout wall
    const ccInputs = deepQueryAll('input[autocomplete^="cc-"], input[name*="cardnumber" i], input[name*="card_number" i], input[name*="cvv" i], input[name*="cvc" i]');
    for (const el of ccInputs) {
      if (isVisible(el)) {
        const r = el.getBoundingClientRect();
        if (r.width > 40 && r.height > 18) {
          return {
            type: 'payment',
            message: 'Halaman pembayaran terdeteksi. Browtic berhenti otomatis agar Anda dapat meninjau transaksi secara manual.'
          };
        }
      }
    }

    // 4. Visible primary login wall (ignores hidden modals & tiny header login popups)
    const pwInputs = deepQueryAll('input[type="password"]');
    const visiblePw = pwInputs.filter((el) => {
      if (!isVisible(el)) return false;
      const r = el.getBoundingClientRect();
      if (r.width < 80 || r.height < 20) return false;
      if (el.closest('header, nav, [role="banner"]')) return false;
      return true;
    });
    if (visiblePw.length > 0 && bodyText.length < 2200) {
      return {
        type: 'login',
        message: 'Halaman memerlukan login. Masuk secara manual lalu ketuk Lanjutkan.'
      };
    }

    return null;
  }

  function ensureVisuals() {
    if (!document.getElementById('__browtic_style')) {
      const style = document.createElement('style');
      style.id = '__browtic_style';
      style.textContent = `
        #__browtic_cursor {
          position: fixed;
          left: 0; top: 0;
          width: 24px; height: 24px;
          pointer-events: none;
          z-index: 2147483647;
          transform: translate(-100px, -100px);
          transition: transform 340ms cubic-bezier(0.22, 1, 0.36, 1), opacity 220ms ease;
          filter: drop-shadow(0 3px 10px rgba(92, 225, 230, 0.65));
          opacity: 0;
        }
        #__browtic_ring {
          position: fixed;
          left: 0; top: 0;
          width: 0; height: 0;
          border-radius: 14px;
          border: 2.5px solid #5CE1E6;
          box-shadow: 0 0 0 4px rgba(124, 140, 255, 0.32), 0 0 22px rgba(92, 225, 230, 0.55);
          pointer-events: none;
          z-index: 2147483646;
          transition: all 280ms cubic-bezier(0.22, 1, 0.36, 1), opacity 240ms ease;
          opacity: 0;
        }
        #__browtic_toast {
          position: fixed;
          left: 50%;
          top: 14px;
          transform: translateX(-50%);
          background: rgba(15, 16, 32, 0.92);
          color: #F6F4FF;
          border: 1px solid rgba(124, 140, 255, 0.6);
          border-radius: 999px;
          padding: 7px 14px;
          font: 600 12px/1.2 -apple-system, Roboto, sans-serif;
          letter-spacing: 0.1px;
          z-index: 2147483647;
          pointer-events: none;
          box-shadow: 0 8px 24px rgba(0,0,0,0.35);
          max-width: 86vw;
          white-space: nowrap;
          overflow: hidden;
          text-overflow: ellipsis;
          opacity: 0;
          transition: opacity 220ms ease;
        }
      `;
      (document.head || document.documentElement).appendChild(style);
    }

    let cursor = document.getElementById('__browtic_cursor');
    if (!cursor) {
      cursor = document.createElement('div');
      cursor.id = '__browtic_cursor';
      cursor.innerHTML = '<svg viewBox="0 0 24 24" width="24" height="24"><defs><linearGradient id="btg" x1="0" y1="1" x2="1" y2="0"><stop offset="0" stop-color="#7C8CFF"/><stop offset="1" stop-color="#5CE1E6"/></linearGradient></defs><path d="M3 2l16 9-7.5 1.8L9 20z" fill="url(#btg)" stroke="#0F1020" stroke-width="1.4" stroke-linejoin="round"/></svg>';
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
      const pad = 4;
      ring.style.left = Math.max(0, rect.left - pad) + 'px';
      ring.style.top = Math.max(0, rect.top - pad) + 'px';
      ring.style.width = Math.max(16, rect.width + pad * 2) + 'px';
      ring.style.height = Math.max(16, rect.height + pad * 2) + 'px';
      ring.style.opacity = '1';

      const cx = rect.left + Math.min(rect.width / 2, 120);
      const cy = rect.top + rect.height / 2;
      cursor.style.opacity = '1';
      cursor.style.transform = `translate(${Math.round(cx)}px, ${Math.round(cy)}px)`;

      if (label) {
        toast.textContent = label;
        toast.style.opacity = '1';
      }
      clearTimeout(window.__browticVisualTimer);
      window.__browticVisualTimer = setTimeout(() => {
        ring.style.opacity = '0';
        toast.style.opacity = '0';
      }, 1500);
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
    const tag = el.tagName;
    if (el.isContentEditable) {
      el.focus();
      el.innerText = value;
      try {
        el.dispatchEvent(new InputEvent('input', { bubbles: true, data: value, inputType: 'insertText' }));
      } catch (_) {
        el.dispatchEvent(new Event('input', { bubbles: true }));
      }
      el.dispatchEvent(new Event('change', { bubbles: true }));
      el.dispatchEvent(new Event('blur', { bubbles: true }));
      return;
    }
    const proto = tag === 'TEXTAREA' ? HTMLTextAreaElement.prototype : HTMLInputElement.prototype;
    const desc = Object.getOwnPropertyDescriptor(proto, 'value');
    if (desc && desc.set) desc.set.call(el, value);
    else el.value = value;
    try {
      el.dispatchEvent(new InputEvent('input', { bubbles: true, data: value, inputType: 'insertText' }));
    } catch (_) {
      el.dispatchEvent(new Event('input', { bubbles: true }));
    }
    el.dispatchEvent(new Event('change', { bubbles: true }));
    el.dispatchEvent(new Event('blur', { bubbles: true }));
  }

  function extractArticle() {
    const blocker = detectBlocker('extract');
    if (blocker) return { blocker, text: '', title: document.title, url: location.href };

    const mainCandidates = [
      document.querySelector('article'),
      document.querySelector('main'),
      document.querySelector('[role="main"]'),
      document.querySelector('.post-content, .entry-content, .article-content, .article-body, #content, .content')
    ].filter(Boolean);

    let source = document.body;
    for (const c of mainCandidates) {
      const len = clean(c.innerText).length;
      if (len >= 220) {
        source = c;
        break;
      }
    }

    const clone = source.cloneNode(true);
    const removeSel = 'script, style, noscript, svg, canvas, iframe, nav, footer, aside, [hidden], [aria-hidden="true"], .ads, .advertisement, .cookie-banner, #__browtic_cursor, #__browtic_ring, #__browtic_toast, [class*="modal" i][style*="display: none"]';
    clone.querySelectorAll(removeSel).forEach((n) => n.remove());

    const headings = Array.from(clone.querySelectorAll('h1, h2, h3'))
      .map((h) => clean(h.textContent))
      .filter((t) => t.length > 2 && t.length < 180)
      .slice(0, 20);

    const text = clean(clone.innerText || clone.textContent).slice(0, 16000);
    return {
      title: clean(document.title),
      url: location.href,
      headings,
      text,
      linksCount: document.querySelectorAll('a[href]').length
    };
  }

  const DOWNLOAD_HINT_RE = /\.(mp4|mkv|avi|webm|zip|rar|7z|pdf|apk|exe|dmg|iso|mp3|flac|docx?|xlsx?|pptx?)(\?|$|#)|download|unduh|pixeldrain|mega\.nz|gofile|mediafire|drive\.google|krakenfiles|acefile|desudrive|zippyshare|mirror|batch|1080p|720p|480p|360p/i;

  function observeDom() {
    const blocker = detectBlocker('observe');
    // Remove previous ids
    deepQueryAll('[data-browtic-id]').forEach((el) => el.removeAttribute('data-browtic-id'));

    const interactiveSel = 'a[href], button, input:not([type="hidden"]), textarea, select, [role="button"], [role="link"], [role="tab"], [role="menuitem"], [role="option"], [role="radio"], [role="checkbox"], [contenteditable="true"], [onclick]';
    const raw = deepQueryAll(interactiveSel).filter((el) => {
      if (!isVisible(el)) return false;
      if (el.id && el.id.startsWith('__browtic_')) return false;
      const r = el.getBoundingClientRect();
      if (r.width < 10 || r.height < 10) return false;
      if (el.disabled) return false;
      return true;
    });

    // Also include obvious clickable div/span cards with cursor:pointer and short labels
    const extraClickable = [];
    for (const el of document.querySelectorAll('div, span, li')) {
      if (raw.includes(el) || !isVisible(el) || el.children.length > 3) continue;
      const txt = clean(el.innerText);
      if (!txt || txt.length > 72) continue;
      const st = window.getComputedStyle(el);
      if (st.cursor === 'pointer' && el.getBoundingClientRect().height < 90) {
        if (!el.closest('a, button, [role="button"]')) {
          extraClickable.push(el);
        }
      }
      if (extraClickable.length >= 25) break;
    }

    const combined = raw.concat(extraClickable);
    // Prioritize viewport-visible items first, then remaining document order
    const inViewItems = combined.filter(isInViewport);
    const outViewItems = combined.filter((el) => !isInViewport(el));
    const ordered = inViewItems.concat(outViewItems).slice(0, 120);

    const elements = [];
    const downloadLinks = [];

    ordered.forEach((el, idx) => {
      const id = idx + 1;
      el.setAttribute('data-browtic-id', String(id));
      const tag = el.tagName.toLowerCase();
      const type = (el.getAttribute('type') || '').toLowerCase();
      const role = (el.getAttribute('role') || '').toLowerCase();
      const text = clean(el.innerText || el.value || el.getAttribute('title') || '').slice(0, 90);
      const placeholder = clean(el.getAttribute('placeholder') || '').slice(0, 60);
      const aria = clean(el.getAttribute('aria-label') || '').slice(0, 60);
      let href = '';
      if (tag === 'a' && el.href) href = el.href.slice(0, 220);

      const item = { id, tag };
      if (type) item.type = type;
      if (role) item.role = role;
      if (text) item.text = text;
      if (placeholder) item.placeholder = placeholder;
      if (aria && aria !== text) item.aria = aria;
      if (href) item.href = href;
      if ((tag === 'input' || tag === 'textarea' || tag === 'select') && el.value && type !== 'password') {
        item.value = clean(el.value).slice(0, 50);
      }
      if (type === 'checkbox' || type === 'radio') item.checked = !!el.checked;
      item.inView = isInViewport(el);
      elements.push(item);

      if (href && (DOWNLOAD_HINT_RE.test(href) || DOWNLOAD_HINT_RE.test(text))) {
        downloadLinks.push({ id, text: text || href.split('/').pop() || 'download', href });
      }
    });

    const pageText = clean(document.body ? document.body.innerText : '').slice(0, 2800);
    return {
      url: location.href,
      title: clean(document.title),
      scrollY: Math.round(window.scrollY || 0),
      scrollHeight: Math.round(document.documentElement.scrollHeight || 0),
      viewportHeight: Math.round(window.innerHeight || 0),
      blocker,
      text: pageText,
      elements,
      downloadLinks: downloadLinks.slice(0, 25)
    };
  }

  function performAct(p) {
    const type = p.type;
    if (type === 'clear_visuals') return clearVisuals();
    if (type === 'scroll') {
      const dir = p.direction || 'down';
      const amt = p.amount || Math.round((window.innerHeight || 600) * 0.78);
      if (dir === 'top') window.scrollTo({ top: 0, behavior: 'smooth' });
      else if (dir === 'bottom') window.scrollTo({ top: document.documentElement.scrollHeight, behavior: 'smooth' });
      else if (dir === 'up') window.scrollBy({ top: -amt, behavior: 'smooth' });
      else window.scrollBy({ top: amt, behavior: 'smooth' });
      return { ok: true, scrollY: Math.round(window.scrollY || 0) };
    }

    const el = deepQueryAll(`[data-browtic-id="${p.id}"]`)[0];
    if (!el) return { ok: false, error: `Elemen ID ${p.id} tidak ditemukan di halaman.` };

    try { el.scrollIntoView({ behavior: 'smooth', block: 'center', inline: 'center' }); } catch (_) {}

    if (type === 'click') {
      const label = clean(el.innerText || el.getAttribute('aria-label') || el.value || 'elemen').slice(0, 40);
      highlightElement(el, `Mengeklik: ${label}`);
      if (el.tagName === 'A' && el.getAttribute('target') === '_blank' && p.sameTab !== false) {
        el.removeAttribute('target');
      }
      const href = el.tagName === 'A' ? el.href : '';
      dispatchRealClick(el);
      return { ok: true, clickedText: label, href };
    }

    if (type === 'type') {
      const txt = String(p.text ?? '');
      highlightElement(el, `Mengetik: ${txt.slice(0, 32)}`);
      setNativeValue(el, txt);
      if (p.submit) {
        const keyOpts = { key: 'Enter', code: 'Enter', keyCode: 13, which: 13, bubbles: true, cancelable: true };
        el.dispatchEvent(new KeyboardEvent('keydown', keyOpts));
        el.dispatchEvent(new KeyboardEvent('keypress', keyOpts));
        el.dispatchEvent(new KeyboardEvent('keyup', keyOpts));
        const form = el.closest('form');
        if (form) {
          if (typeof form.requestSubmit === 'function') {
            try { form.requestSubmit(); } catch (_) { form.submit(); }
          } else {
            form.submit();
          }
        }
      }
      return { ok: true, value: txt };
    }

    if (type === 'select') {
      if (el.tagName !== 'SELECT') return { ok: false, error: 'Elemen bukan dropdown select.' };
      highlightElement(el, `Memilih: ${p.value}`);
      const want = safeLower(p.value);
      let idx = -1;
      const opts = Array.from(el.options);
      opts.forEach((o, i) => {
        if (idx === -1 && (safeLower(o.value) === want || safeLower(o.text) === want)) idx = i;
      });
      if (idx === -1) {
        const num = Number(p.value);
        if (Number.isInteger(num) && num >= 1 && num <= opts.length) idx = num - 1;
      }
      if (idx === -1) {
        opts.forEach((o, i) => {
          if (idx === -1 && safeLower(o.text).includes(want)) idx = i;
        });
      }
      if (idx === -1) return { ok: false, error: `Opsi '${p.value}' tidak ditemukan.` };
      el.selectedIndex = idx;
      el.dispatchEvent(new Event('input', { bubbles: true }));
      el.dispatchEvent(new Event('change', { bubbles: true }));
      return { ok: true, selected: opts[idx].text };
    }

    return { ok: false, error: `Aksi '${type}' tidak dikenal.` };
  }

  // ---------- UNIVERSAL QUIZ / FORM DETECTOR ----------

  function extractTextWithMedia(root) {
    if (!root) return { text: '', hasMedia: false };
    let hasMedia = false;
    const clone = root.cloneNode(true);
    clone.querySelectorAll('script, style, noscript, [hidden], .feedback, .accesshide, .sr-only').forEach((n) => n.remove());
    // Replace KaTeX/MathJax annotations with plain LaTeX text
    clone.querySelectorAll('.katex, mjx-container, .MathJax, math').forEach((m) => {
      hasMedia = true;
      const ann = m.querySelector('annotation');
      const alt = ann ? ann.textContent : (m.getAttribute('aria-label') || m.textContent);
      const span = document.createElement('span');
      span.textContent = ' ' + clean(alt) + ' ';
      m.replaceWith(span);
    });
    clone.querySelectorAll('img').forEach((img) => {
      hasMedia = true;
      const alt = clean(img.getAttribute('alt') || '');
      const span = document.createElement('span');
      span.textContent = alt ? ` [Gambar: ${alt}] ` : ' [Gambar] ';
      img.replaceWith(span);
    });
    if (clone.querySelector('canvas, video, svg:not(.lucide)')) {
      const svgs = clone.querySelectorAll('svg');
      if (Array.from(svgs).some((s) => {
        const w = parseFloat(s.getAttribute('width') || '0');
        const h = parseFloat(s.getAttribute('height') || '0');
        return w > 48 || h > 48;
      }) || clone.querySelector('canvas, video')) {
        hasMedia = true;
      }
    }
    return { text: clean(clone.textContent), hasMedia };
  }

  function getOptionLabel(input) {
    if (input.labels && input.labels.length > 0) {
      const { text } = extractTextWithMedia(input.labels[0]);
      if (text) return text;
    }
    if (input.id) {
      const lbl = document.querySelector(`label[for="${CSS.escape(input.id)}"]`);
      if (lbl) {
        const { text } = extractTextWithMedia(lbl);
        if (text) return text;
      }
    }
    const aria = clean(input.getAttribute('aria-label') || '');
    if (aria) return aria;
    const parent = input.closest('label, li, [role="radio"], [role="checkbox"], [class*="option" i], [class*="choice" i], div');
    if (parent) {
      const clone = parent.cloneNode(true);
      clone.querySelectorAll('input, script, style').forEach((n) => n.remove());
      const t = clean(clone.textContent);
      if (t) return t;
    }
    return clean(input.value || '');
  }

  function findSubmitButton() {
    const btns = Array.from(document.querySelectorAll('button, input[type="submit"], [role="button"]')).filter(isVisible);
    return btns.find((b) => {
      const label = safeLower(b.innerText || b.value || b.getAttribute('aria-label') || '');
      return /\b(submit|kirim|selesai|finish|kumpulkan|turn in|simpan.*jawaban|finish attempt)\b/i.test(label) &&
        !/next|berikutnya|selanjutnya|kembali|prev|batal|cancel/i.test(label);
    }) || null;
  }

  function findCustomOptionCards(block) {
    const explicit = Array.from(block.querySelectorAll('[role="radio"], [role="checkbox"], [role="option"]')).filter(isVisible);
    if (explicit.length >= 2 && explicit.length <= 10) return explicit;

    const classOpts = Array.from(block.querySelectorAll('button, li, [class*="option" i], [class*="choice" i], [class*="pilihan" i], [class*="answer-item" i], [tabindex="0"]'))
      .filter((el) => {
        if (!isVisible(el)) return false;
        const txt = clean(el.innerText);
        if (!txt || txt.length > 260) return false;
        if (/^(next|berikutnya|selanjutnya|prev|kembali|submit|kirim|selesai|reset|clear|bantuan|hint)$/i.test(txt)) return false;
        const isClickable = el.tagName === 'BUTTON' || el.getAttribute('role') === 'button' || el.getAttribute('tabindex') === '0' || window.getComputedStyle(el).cursor === 'pointer';
        return isClickable;
      });
    // Keep only leaf-most option candidates (no option containing another option)
    const leaf = classOpts.filter((el) => !classOpts.some((other) => other !== el && el.contains(other)));
    // Filter to siblings sharing a common parent container if > 1 parent
    if (leaf.length >= 2 && leaf.length <= 8) return leaf;
    return [];
  }

  function stripOptionTextsFromQuestion(block, optionEls) {
    const clone = block.cloneNode(true);
    const optTexts = new Set(optionEls.map((o) => clean(o.innerText)).filter(Boolean));
    clone.querySelectorAll('script, style, input, textarea, select, button, [role="radio"], [role="checkbox"], [role="option"], [hidden], .feedback, .accesshide, .sr-only').forEach((n) => n.remove());
    // Also remove exact matching custom option divs
    clone.querySelectorAll('div, li, label, span').forEach((el) => {
      if (optTexts.has(clean(el.textContent))) el.remove();
    });
    const res = extractTextWithMedia(clone);
    return res;
  }

  function scanQuestions() {
    const blocker = detectBlocker('scan');
    if (blocker) return { blocker, error: blocker.message, qs: [], links: [], hasNextButton: false };

    // Clear old tags
    deepQueryAll('[data-browtic-q], [data-browtic-opt], [data-browtic-next]').forEach((el) => {
      el.removeAttribute('data-browtic-q');
      el.removeAttribute('data-browtic-opt');
      el.removeAttribute('data-browtic-next');
    });

    const controlsSel = 'textarea, select, input:not([type]), input[type="text"], input[type="number"], input[type="email"], input[type="radio"], input[type="checkbox"], [contenteditable="true"]';
    const semanticSel = '.que, .question, .question-card, .quiz-question, [data-question], [data-question-id], [data-qid], fieldset, [role="listitem"], [role="radiogroup"], .freebirdFormviewerComponentsQuestionBaseRoot, [class*="question" i], [class*="soal" i], [class*="quiz-item" i], [id*="question" i]';

    const matchedBlocks = [];
    const pushIfNew = (el) => {
      if (!el || !isVisible(el)) return;
      if (el === document.body || el === document.documentElement) return;
      if (matchedBlocks.some((b) => b === el)) return;
      matchedBlocks.push(el);
    };

    // Pass 1: Semantic containers containing either native inputs OR custom option cards
    const semanticCandidates = deepQueryAll(semanticSel).filter((b) => {
      if (!isVisible(b)) return false;
      if (b.tagName === 'HEADER' || b.tagName === 'NAV' || b.tagName === 'FOOTER') return false;
      const hasCtrl = b.querySelector(controlsSel + ', [role="radio"], [role="checkbox"], [role="option"]');
      if (hasCtrl) return true;
      return findCustomOptionCards(b).length >= 2;
    });

    // Keep innermost meaningful blocks (do not keep outer wrapper if it wraps multiple question blocks)
    const leafSemantic = semanticCandidates.filter((b) => {
      const innerCount = semanticCandidates.filter((other) => other !== b && b.contains(other)).length;
      if (innerCount === 0) return true;
      // Only discard wrapper if it actually wraps 2+ distinct child question blocks or an inner block with controls
      return false;
    });
    leafSemantic.forEach(pushIfNew);

    // Pass 2: Fallback clustering for native controls not yet inside any matched block
    const orphanControls = deepQueryAll(controlsSel).filter((c) => {
      if (!isVisible(c)) return false;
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
        if (anc && anc.parentElement && anc.parentElement !== document.body && clean(anc.innerText).length < 180) {
          // One level up might include the question heading
          const up = anc.parentElement;
          const upRadios = new Set(Array.from(up.querySelectorAll('input[type="radio"]')).map((r) => r.name));
          if (upRadios.size === 1) anc = up;
        }
        pushIfNew(anc);
      } else {
        usedOrphans.add(c);
        let anc = c.parentElement;
        while (anc && anc !== document.body && clean(anc.innerText).length < 10) anc = anc.parentElement;
        if (anc && anc !== document.body) pushIfNew(anc);
      }
    }

    // Pass 3: Custom div/button option card clustering when ZERO native controls were matched
    if (matchedBlocks.length === 0) {
      const containers = Array.from(document.querySelectorAll('section, article, form, div, main')).filter((el) => {
        if (!isVisible(el)) return false;
        const cards = findCustomOptionCards(el);
        if (cards.length < 2 || cards.length > 6) return false;
        const txt = clean(el.innerText);
        return txt.length > 15 && txt.length < 1600;
      });
      // Keep smallest containers containing both prompt + options
      const leafCards = containers.filter((b) => !containers.some((other) => other !== b && b.contains(other)));
      leafCards.forEach(pushIfNew);
    }

    const qs = [];
    matchedBlocks.forEach((block) => {
      if (qs.length >= 60) return;
      const qId = qs.length + 1;
      const fields = Array.from(block.querySelectorAll(controlsSel)).filter((f) => isVisible(f) && !f.disabled && !f.readOnly);

      let type = 'review';
      let options = [];
      let question = '';
      let hasMedia = false;

      if (fields.length > 0 && fields.every((f) => f.type === 'radio' || f.type === 'checkbox')) {
        type = fields.every((f) => f.type === 'radio') ? 'radio' : 'multi';
        options = fields.map((f, oi) => {
          f.setAttribute('data-browtic-opt', `${qId}-${oi + 1}`);
          return getOptionLabel(f);
        });
        const info = stripOptionTextsFromQuestion(block, fields.map((f) => f.closest('label') || f));
        question = info.text;
        hasMedia = info.hasMedia;
      } else if (fields.length === 1) {
        const f = fields[0];
        f.setAttribute('data-browtic-opt', `${qId}-1`);
        if (f.tagName === 'SELECT' && !f.multiple) {
          type = 'select';
          options = Array.from(f.options).map((o) => clean(o.text));
        } else {
          type = 'text';
        }
        const info = extractTextWithMedia(block);
        question = info.text;
        hasMedia = info.hasMedia;
      } else if (fields.length === 0) {
        const cards = findCustomOptionCards(block);
        if (cards.length >= 2) {
          const isMulti = cards.some((c) => c.getAttribute('role') === 'checkbox');
          type = isMulti ? 'custom_multi' : 'custom_radio';
          options = cards.map((c, oi) => {
            c.setAttribute('data-browtic-opt', `${qId}-${oi + 1}`);
            return clean(c.innerText || c.getAttribute('aria-label') || `Pilihan ${oi + 1}`);
          });
          const info = stripOptionTextsFromQuestion(block, cards);
          question = info.text;
          hasMedia = info.hasMedia;
        }
      }

      if (!question || question.length < 3 || type === 'review') return;
      block.setAttribute('data-browtic-q', String(qId));
      qs.push({
        id: qId,
        question: question.slice(0, 700),
        type,
        options: options.map((o) => o.slice(0, 200)),
        hasMedia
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

    // Detect clickable Next button for SPA / POST pagination
    const nextBtn = Array.from(document.querySelectorAll('button, a, input[type="button"], [role="button"]')).filter(isVisible).find((el) => {
      const txt = safeLower(el.innerText || el.value || el.getAttribute('aria-label') || '');
      return /\b(next|berikutnya|selanjutnya|soal berikut)\b/i.test(txt) && !/submit|kirim|selesai|finish/i.test(txt);
    });
    if (nextBtn) nextBtn.setAttribute('data-browtic-next', '1');

    return {
      qs,
      links: links.slice(0, 30),
      hasNextButton: !!nextBtn,
      hasSubmitButton: !!findSubmitButton(),
      url: location.href,
      title: clean(document.title)
    };
  }

  function fillQuestions(payloadObj) {
    const answers = Array.isArray(payloadObj) ? payloadObj : (payloadObj.answers || []);
    const allowSubmit = !!(payloadObj && payloadObj.allowSubmit === true);
    let filled = 0;
    const skipped = [];

    for (const a of answers) {
      if (!a || a.skip) {
        if (a) skipped.push(a.id);
        continue;
      }
      const qId = a.id;
      const block = document.querySelector(`[data-browtic-q="${qId}"]`);
      if (!block) continue;

      const optEls = Array.from(block.querySelectorAll(`[data-browtic-opt^="${qId}-"]`));
      if (!optEls.length) continue;

      const first = optEls[0];
      const tag = first.tagName;

      if (tag === 'SELECT') {
        const pick = Array.isArray(a.choices) ? a.choices[0] : null;
        if (Number.isInteger(pick) && pick >= 1 && pick <= first.options.length) {
          const targetOpt = first.options[pick - 1];
          if (!targetOpt.disabled && first.selectedIndex !== pick - 1) {
            first.selectedIndex = pick - 1;
            first.dispatchEvent(new Event('input', { bubbles: true }));
            first.dispatchEvent(new Event('change', { bubbles: true }));
            highlightElement(block, `Soal #${qId} terjawab`);
            filled++;
          }
        }
        continue;
      }

      if (tag === 'TEXTAREA' || (tag === 'INPUT' && !['radio', 'checkbox'].includes(first.type)) || first.isContentEditable) {
        const txt = String(a.text ?? '').trim();
        if (!txt) continue;
        const currentVal = first.isContentEditable ? clean(first.innerText) : clean(first.value);
        if (!currentVal) {
          setNativeValue(first, txt);
          highlightElement(block, `Soal #${qId} diisi`);
          filled++;
        }
        continue;
      }

      // Radio / Checkbox / Custom option cards
      const picks = Array.isArray(a.choices) ? a.choices.filter((n) => Number.isInteger(n) && n >= 1 && n <= optEls.length) : [];
      if (!picks.length) continue;

      let touched = false;
      for (const n of picks) {
        const target = optEls[n - 1];
        if (!target) continue;
        if (target.tagName === 'INPUT' && (target.type === 'radio' || target.type === 'checkbox')) {
          if (!target.checked) {
            // Prefer clicking associated label so frameworks update styling & state
            const clickTarget = (target.labels && target.labels[0]) || target;
            dispatchRealClick(clickTarget);
            if (!target.checked) {
              target.checked = true;
              target.dispatchEvent(new Event('input', { bubbles: true }));
              target.dispatchEvent(new Event('change', { bubbles: true }));
            }
            touched = true;
          }
        } else {
          // Custom React/Vue/ARIA button or div option card
          const alreadySelected = target.getAttribute('aria-checked') === 'true' || target.getAttribute('aria-selected') === 'true';
          if (!alreadySelected) {
            dispatchRealClick(target);
            touched = true;
          }
        }
      }
      if (touched) {
        highlightElement(block, `Soal #${qId} dipilih`);
        filled++;
      }
    }

    let submitted = false;
    if (allowSubmit) {
      const submitBtn = findSubmitButton();
      if (submitBtn) {
        highlightElement(submitBtn, 'Mengirim jawaban...');
        dispatchRealClick(submitBtn);
        submitted = true;
      }
    }

    return { filled, skipped, submitted, allowSubmit };
  }

  function clickNextButton() {
    const btn = document.querySelector('[data-browtic-next="1"]');
    if (!btn || !isVisible(btn)) return { ok: false };
    highlightElement(btn, 'Halaman berikutnya');
    dispatchRealClick(btn);
    return { ok: true };
  }

  switch (action) {
    case 'extract': return extractArticle();
    case 'observe': return observeDom();
    case 'act': return performAct(payload || {});
    case 'scan_questions': return scanQuestions();
    case 'fill_questions': return fillQuestions(payload || {});
    case 'click_next': return clickNextButton();
    case 'clear_visuals': return clearVisuals();
    default: return { error: 'Unknown action: ' + action };
  }
})
