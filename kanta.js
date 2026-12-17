/* kanta.js — dukaan ka kanta (Contech CA-1202 jaisa) laptop ke Chrome/Edge se jodna.
 *
 * Kaise kaam karta hai:
 *  - Web Serial (sirf computer ke Chrome / Edge me). Phone / APK me ye button dikhta hi nahi.
 *  - Kisi bhi wajan wale box par  data-kanta  likh do -> uske neeche "⚖️ Kanta jodo" aa jata hai.
 *      data-kanta        = "Wajan lo" dabane par box me kante ka wajan bhar jata hai
 *      data-kanta="auto" = box khali/badalne wala ho to "Wajan lo", aur pehle se wajan likha ho
 *                          (jaise tag ka wajan) to "Milao" -> kante se fark dikhata hai
 *  - Pehli baar port chunna padta hai (USB-Serial COM3). Uske baad har page par apne-aap judta hai.
 *  - Kanta lagatar line bhejta hai jaise  "+000002.51  g". 3 baar ek jaisa aaye to "sthir".
 *  - PuTTY khula ho to Chrome COM3 nahi khol sakta, isliye PuTTY band rakhna.
 *
 * Page ke liye:
 *    BJKanta.isFromScale('id')  -> box ka abhi ka wajan kante se aaya? (haath se badla to false)
 *    BJKanta.compare('id')      -> aakhri "Milao" ka nateeja {scale, field, diff, tol, bad} ya null
 *    BJKanta.reset('id')        -> purana milan / nishan hatao (naya item khulne par)
 */
(function () {
    'use strict';
    if (window.BJKanta) return;

    const LS_BAUD = 'bj_kanta_baud', LS_OK = 'bj_kanta_ok', LS_TOL = 'bj_kanta_tol', LS_PORT = 'bj_kanta_port';
    const supported = !!(navigator.serial && window.isSecureContext);

    const S = {
        port: null, reader: null, state: 'off', // off | connecting | on | busy | error
        msg: '', readings: [], lastLineAt: 0, pending: null, rows: new Set(), raf: 0
    };

    function baud() { return parseInt(localStorage.getItem(LS_BAUD), 10) || 4800; }
    function tol() { const t = parseFloat(localStorage.getItem(LS_TOL)); return isFinite(t) && t >= 0 ? t : 0.02; }
    function el(x) { return typeof x === 'string' ? document.getElementById(x) : x; }
    function fmt(w, dec) { return (+w).toFixed(dec == null ? 3 : dec); }
    function sgn(d, dec) { const v = +(+d).toFixed(dec == null ? 3 : dec); return (v > 0 ? '+' : v < 0 ? '−' : '') + Math.abs(v).toFixed(dec == null ? 3 : dec); }

    // ---------- line padhna ----------
    // "+000002.51  g" | "ST,GS,+  2.51 g" | "US,NT,- 0.10g" | "W: 12.345 g" | "0.012 kg"
    function parseLine(raw) {
        const t = String(raw || '').replace(/[\x00-\x1f\x7f]/g, ' ').trim();
        if (!t) return null;
        if (/\b(OL|OVER|ERR|E\d)\b/i.test(t)) return null;
        const m = t.match(/([+-])?\s*(\d+(?:[.,]\d+)?)\s*(kg|mg|gm|g|ct|oz)?(?![a-z])/i);
        if (!m) return null;
        const numStr = m[2].replace(',', '.');
        let w = parseFloat(numStr);
        if (!isFinite(w)) return null;
        if (m[1] === '-') w = -w;
        const unit = (m[3] || 'g').toLowerCase();
        let dec = (numStr.split('.')[1] || '').length;
        if (unit === 'kg') { w *= 1000; dec = Math.max(0, dec - 3); }
        else if (unit === 'mg') { w /= 1000; dec = Math.min(3, dec + 3); }
        else if (unit === 'ct') { w *= 0.2; dec = Math.min(3, dec + 1); }
        else if (unit === 'oz') { w *= 28.3495; dec = 3; }
        dec = Math.min(3, Math.max(dec, 2));
        let flag = '';
        if (/\bUS\b/i.test(t)) flag = 'US';
        else if (/\bST\b/i.test(t)) flag = 'ST';
        return { w: Math.round(w * 1000) / 1000, dec, flag };
    }

    function reading() {
        const r = S.readings, now = Date.now();
        const last = r[r.length - 1];
        if (!last) return null;
        const age = now - last.t;
        let stable = false, stale = false;
        const cont = r.length >= 2 && (last.t - r[r.length - 2].t) < 1500; // lagatar aa raha
        if (last.flag === 'US') stable = false;
        else if (last.flag === 'ST' && age < 2500) stable = true;
        else if (r.length >= 3 && cont && age < 2500) {
            const a = r.slice(-3);
            stable = (Math.max(...a.map(x => x.w)) - Math.min(...a.map(x => x.w))) < 0.0005;
        } else if (!cont && age >= 600 && age < 60000) stable = true; // kanta "print" dabane par ek line bhejta hai
        if (cont && age > 3000) { stale = true; stable = false; }
        return { w: last.w, dec: last.dec, stable, stale, age };
    }

    function onLine(line) {
        const p = parseLine(line);
        if (!p) return;
        const now = Date.now();
        S.readings.push({ w: p.w, dec: p.dec, flag: p.flag, t: now });
        if (S.readings.length > 12) S.readings.splice(0, S.readings.length - 12);
        S.lastLineAt = now;
        schedule();
    }

    // ---------- port ----------
    async function pickSavedPort() {
        const ports = await navigator.serial.getPorts();
        if (!ports.length) return null;
        let want = null; try { want = JSON.parse(localStorage.getItem(LS_PORT) || 'null'); } catch (e) {}
        if (want) {
            const f = ports.find(p => { const i = p.getInfo ? p.getInfo() : {}; return i.usbVendorId === want.v && i.usbProductId === want.p; });
            if (f) return f;
        }
        return ports[0];
    }

    async function connect(fromClick, forcePick) {
        if (!supported) return false;
        if (S.state === 'on' && !forcePick) return true;
        if (S.state === 'connecting') return false;
        if (forcePick) await disconnect(true);
        S.state = 'connecting'; S.msg = ''; schedule();
        let port = null;
        try {
            port = forcePick ? null : await pickSavedPort();
            if (!port) {
                if (!fromClick) { S.state = 'off'; schedule(); return false; }
                port = await navigator.serial.requestPort();
            }
        } catch (e) {
            S.state = 'off';
            S.msg = (e && e.name === 'NotFoundError') ? 'Port nahi chuna. Dobara dabao aur "USB-Serial (COM3)" chuno.' : ('Port nahi mila: ' + (e && e.message || e));
            schedule(); return false;
        }
        try {
            if (!port.readable) await port.open({ baudRate: baud(), dataBits: 8, stopBits: 1, parity: 'none', flowControl: 'none', bufferSize: 4096 });
        } catch (e) {
            S.state = 'busy';
            S.msg = 'COM3 abhi kisi aur ne pakda hai (PuTTY ya app ka doosra tab). Use band karke ⚖️ dobara dabao.';
            schedule(); return false;
        }
        S.port = port; S.state = 'on'; S.readings = []; S.msg = '';
        try { const i = port.getInfo ? port.getInfo() : {}; if (i.usbVendorId) localStorage.setItem(LS_PORT, JSON.stringify({ v: i.usbVendorId, p: i.usbProductId })); } catch (e) {}
        localStorage.setItem(LS_OK, '1');
        schedule();
        readLoop(port);
        return true;
    }

    async function readLoop(port) {
        let buf = '';
        const dec = new TextDecoder();
        while (S.port === port && port.readable) {
            let reader;
            try { reader = port.readable.getReader(); } catch (e) { break; }
            S.reader = reader;
            try {
                for (;;) {
                    const { value, done } = await reader.read();
                    if (done) break;
                    buf += dec.decode(value, { stream: true });
                    let i;
                    while ((i = buf.search(/[\r\n]/)) >= 0) {
                        const line = buf.slice(0, i); buf = buf.slice(i + 1);
                        if (line.trim()) onLine(line);
                    }
                    if (buf.length > 256) buf = buf.slice(-64);
                }
            } catch (e) {
                // framing/parity jaisi chhoti galti par dobara padho; port hat gaya to bahar
                if (!port.readable) break;
                await new Promise(r => setTimeout(r, 200));
            } finally {
                try { reader.releaseLock(); } catch (e) {}
                S.reader = null;
            }
            if (S.port !== port) return;
        }
        if (S.port === port) {
            S.port = null; S.state = 'error';
            S.msg = 'Kante se rabta toot gaya (cable nikli ya kanta band). Cable lagakar ⚖️ dobara dabao.';
            schedule();
        }
    }

    async function disconnect(silent) {
        const port = S.port; S.port = null;
        try { if (S.reader) await S.reader.cancel(); } catch (e) {}
        try { if (port) await port.close(); } catch (e) {}
        S.reader = null; S.readings = []; S.pending = null;
        S.state = 'off'; if (!silent) S.msg = 'Kanta band kar diya. Ab PuTTY bhi khol sakte ho.';
        schedule();
    }

    // pichhla page port chhodne me thoda waqt le sakta hai, isliye ek baar aur koshish
    function autoConnect() {
        connect(false).then(ok => { if (!ok && S.state === 'busy') setTimeout(() => connect(false), 1500); });
    }
    if (supported) {
        window.addEventListener('pageshow', (e) => { if (e.persisted && localStorage.getItem(LS_OK) === '1' && S.rows.size && S.state !== 'on') autoConnect(); });
        navigator.serial.addEventListener('disconnect', (e) => {
            if (S.port && e.target === S.port) {
                S.port = null; S.state = 'error'; S.msg = 'Kante ki cable nikal gayi. Wapas lagakar ⚖️ dabao.'; schedule();
            }
        });
        window.addEventListener('pagehide', () => { try { if (S.reader) S.reader.cancel(); if (S.port) S.port.close(); } catch (e) {} });
    }

    // ---------- box ke neeche ki line ----------
    function css() {
        if (document.getElementById('bjkCss')) return;
        const st = document.createElement('style'); st.id = 'bjkCss';
        st.textContent = `
.bjk-row{display:flex;flex-wrap:wrap;align-items:center;gap:5px;margin-top:5px;max-width:100%;min-width:0;box-sizing:border-box;font-family:Poppins,sans-serif;font-size:.74rem;line-height:1.25}
.bjk-row button{font:700 .72rem Poppins,sans-serif;border-radius:7px;padding:4px 8px;cursor:pointer;border:1px solid #94a3b8;background:#fff;color:#334155;white-space:nowrap;width:auto;margin:0;min-width:0}
.bjk-row .bjk-go{background:#0f766e;border-color:#0f766e;color:#fff}
.bjk-row .bjk-cmp{background:#1d4ed8;border-color:#1d4ed8;color:#fff}
.bjk-row .bjk-cog{padding:4px 6px}
.bjk-live{font-weight:800;color:#0f172a;background:#f1f5f9;border:1px solid #cbd5e1;border-radius:7px;padding:3px 7px;white-space:nowrap}
.bjk-live.ok{background:#ecfdf5;border-color:#86efac;color:#166534}
.bjk-live.wait{background:#fffbeb;border-color:#fcd34d;color:#92400e}
.bjk-note{flex-basis:100%;min-width:0;overflow-wrap:anywhere;font-weight:600;color:#475569}
.bjk-note.bad{color:#b91c1c;font-weight:800}
.bjk-note.good{color:#15803d}
.bjk-filled{box-shadow:0 0 0 2px #22c55e !important}
#bjkMenu{position:fixed;inset:0;background:rgba(0,0,0,.45);z-index:100000;display:flex;align-items:center;justify-content:center;font-family:Poppins,sans-serif}
#bjkMenu .bx{background:#fff;border-radius:14px;padding:16px;width:92%;max-width:340px;box-sizing:border-box}
#bjkMenu h4{margin:0 0 10px;font-size:1rem}
#bjkMenu label{display:block;font-size:.75rem;font-weight:700;color:#475569;margin:8px 0 3px}
#bjkMenu select,#bjkMenu input{width:100%;box-sizing:border-box;padding:8px;border:1px solid #cbd5e1;border-radius:8px;font:600 .9rem Poppins,sans-serif}
#bjkMenu button{width:100%;margin-top:8px;padding:9px;border-radius:8px;border:1px solid #cbd5e1;background:#f8fafc;font:700 .85rem Poppins,sans-serif;cursor:pointer}
#bjkMenu .pri{background:#0f766e;color:#fff;border-color:#0f766e}
#bjkMenu small{display:block;color:#64748b;margin-top:8px;font-size:.72rem}`;
        document.head.appendChild(st);
    }

    function attach(x, opts) {
        if (!supported) return null;
        const inp = el(x);
        if (!inp || inp._bjk) return inp && inp._bjk;
        css();
        const mode = (opts && opts.mode) || inp.getAttribute('data-kanta') || 'fill';
        // innerHTML += se purani (bina button ki) line copy ho gayi ho to hatao
        let nx = inp.nextElementSibling;
        while (nx && nx.classList && nx.classList.contains('bjk-row')) { const d = nx; nx = nx.nextElementSibling; d.remove(); }
        const row = document.createElement('div');
        row.className = 'bjk-row';
        // patli line wale form me (Gross − Stone = Net) line ko alag jagah rakho: data-kanta-at="slotId"
        const slot = inp.getAttribute('data-kanta-at') && document.getElementById(inp.getAttribute('data-kanta-at'));
        if (slot) { slot.innerHTML = ''; slot.appendChild(row); } else inp.insertAdjacentElement('afterend', row);
        const o = { inp, row, mode: mode === 'auto' ? 'auto' : 'fill', note: '', noteCls: '' };
        inp._bjk = o;
        S.rows.add(o);
        inp.addEventListener('input', (e) => {
            if (e.isTrusted) { delete inp.dataset.kantaWt; inp.classList.remove('bjk-filled'); if (o.cmp) { o.cmp = null; o.note = ''; schedule(); } }
        });
        row.addEventListener('click', (e) => {
            const b = e.target.closest('button'); if (!b) return;
            e.preventDefault(); e.stopPropagation();
            const a = b.getAttribute('data-a');
            if (a === 'conn') connect(true);
            else if (a === 'take') take(o, 'fill');
            else if (a === 'cmp') take(o, 'cmp');
            else if (a === 'cog') menu();
        });
        draw(o);
        return o;
    }

    function setNote(o, text, cls) { o.note = text || ''; o.noteCls = cls || ''; schedule(); }

    async function take(o, kind) {
        if (S.state !== 'on') { const ok = await connect(true); if (!ok) return; }
        if (S.pending && S.pending.o !== o) { setNote(S.pending.o, ''); }
        S.pending = { o, kind, until: Date.now() + 8000 };
        setNote(o, 'Ruko, wajan sthir ho raha hai… maal ko mat chhuo.', '');
        tryPending();
    }

    function tryPending() {
        const P = S.pending; if (!P) return;
        const r = reading();
        if (Date.now() > P.until) {
            S.pending = null;
            setNote(P.o, r && r.stale ? 'Kante se wajan nahi aa raha. Kanta chalu hai? Speed ⚙ me dekho.' : 'Wajan sthir nahi hua. Hawa/haath hatao aur dobara dabao.', 'bad');
            return;
        }
        if (!r || !r.stable) return;
        S.pending = null;
        const o = P.o, inp = o.inp;
        if (r.w <= 0) { setNote(o, 'Kante par kuch nahi rakha (' + fmt(r.w, r.dec) + ' g). Maal rakhkar dobara dabao.', 'bad'); return; }
        if (P.kind === 'cmp') {
            const field = parseFloat(inp.value) || 0;
            const diff = Math.round((r.w - field) * 1000) / 1000;
            const t = tol();
            o.cmp = { scale: r.w, field, diff, tol: t, bad: Math.abs(diff) > t + 1e-9, at: new Date().toISOString() };
            const txt = 'Kanta ' + fmt(r.w, r.dec) + ' g · Likha ' + fmt(field) + ' g · Fark ' + sgn(diff) + ' g';
            setNote(o, o.cmp.bad ? '⚠️ ' + txt + ' — wajan alag hai!' : '✓ ' + txt + ' — theek hai', o.cmp.bad ? 'bad' : 'good');
            try { inp.dispatchEvent(new CustomEvent('kanta-compare', { detail: o.cmp, bubbles: true })); } catch (e) {}
            return;
        }
        const v = fmt(r.w, r.dec);
        inp.value = v;
        inp.dataset.kantaWt = v;
        o.cmp = null;
        inp.classList.add('bjk-filled');
        setTimeout(() => inp.classList.remove('bjk-filled'), 1500);
        inp.dispatchEvent(new Event('input', { bubbles: true }));
        inp.dispatchEvent(new Event('change', { bubbles: true }));
        setNote(o, '✓ Kante se ' + v + ' g bhar diya', 'good');
    }

    function draw(o) {
        const inp = o.inp, row = o.row;
        if (!document.body.contains(inp)) { S.rows.delete(o); row.remove(); return; }
        let h = '';
        if (S.state !== 'on') {
            const lbl = S.state === 'connecting' ? '⏳ Jod raha hai…' : '⚖️ Kanta jodo';
            h = `<button type="button" data-a="conn">${lbl}</button>`;
            const m = S.msg;
            if (m) h += `<span class="bjk-note ${S.state === 'busy' || S.state === 'error' ? 'bad' : ''}">${m}</span>`;
        } else {
            const r = reading();
            let live, cls = '';
            if (!r) { live = '⚖️ wajan aa raha hai…'; cls = 'wait'; }
            else if (r.stale) { live = '⚖️ kante se data nahi aa raha'; cls = 'wait'; }
            else { live = '⚖️ ' + fmt(r.w, r.dec) + ' g ' + (r.stable ? '✓' : '…'); cls = r.stable ? 'ok' : 'wait'; }
            h = `<span class="bjk-live ${cls}">${live}</span>`;
            const hasVal = String(inp.value || '').trim() !== '' && (parseFloat(inp.value) || 0) > 0;
            const canFill = !inp.readOnly && !inp.disabled;
            const showCmp = o.mode === 'auto' && hasVal;
            if (canFill) h += `<button type="button" class="bjk-go" data-a="take">Wajan lo</button>`;
            if (showCmp) h += `<button type="button" class="bjk-cmp" data-a="cmp">Milao</button>`;
            h += `<button type="button" class="bjk-cog" data-a="cog" title="Kante ki setting">⚙</button>`;
            if (o.note) h += `<span class="bjk-note ${o.noteCls}">${o.note}</span>`;
        }
        if (row._h !== h) { row.innerHTML = h; row._h = h; }
        // box chhupa ho (modal band) to line bhi chhupi rahe - CSS khud karta hai kyunki line usi ke saath hai
    }

    function schedule() {
        if (S.raf) return;
        S.raf = requestAnimationFrame(() => { S.raf = 0; tryPending(); S.rows.forEach(draw); });
    }
    setInterval(() => { if (S.state === 'on' || S.pending) schedule(); }, 500);

    // ---------- setting ----------
    function menu() {
        css();
        let m = document.getElementById('bjkMenu'); if (m) m.remove();
        m = document.createElement('div'); m.id = 'bjkMenu';
        const speeds = [1200, 2400, 4800, 9600, 19200];
        m.innerHTML = `<div class="bx">
            <h4>⚖️ Kante ki setting</h4>
            <label>Speed (baud) — PuTTY me jo chalta hai wahi</label>
            <select id="bjkBaud">${speeds.map(s => `<option value="${s}" ${s === baud() ? 'selected' : ''}>${s}</option>`).join('')}</select>
            <label>Kitna fark chalega (g) — isse zyada par chetavni</label>
            <input id="bjkTol" type="number" step="0.01" min="0" value="${tol()}">
            <button type="button" class="pri" data-a="save">Save karke dobara jodo</button>
            <button type="button" data-a="pick">Doosra port chuno</button>
            <button type="button" data-a="off">Kanta band karo (PuTTY ke liye)</button>
            <button type="button" data-a="x">Wapas</button>
            <small>Chrome jab tak kanta pakde hai, PuTTY COM3 nahi khol sakta. Aur PuTTY khula ho to app nahi jod sakta.</small>
        </div>`;
        m.addEventListener('click', async (e) => {
            if (e.target === m) { m.remove(); return; }
            const b = e.target.closest('button'); if (!b) return;
            const a = b.getAttribute('data-a');
            if (a === 'save') {
                localStorage.setItem(LS_BAUD, document.getElementById('bjkBaud').value);
                const t = parseFloat(document.getElementById('bjkTol').value);
                if (isFinite(t) && t >= 0) localStorage.setItem(LS_TOL, String(t));
                m.remove(); await disconnect(true); connect(true);
            } else if (a === 'pick') { m.remove(); connect(true, true); }
            else if (a === 'off') { m.remove(); localStorage.removeItem(LS_OK); disconnect(false); }
            else m.remove();
        });
        document.body.appendChild(m);
    }

    // ---------- page ke saare data-kanta box ----------
    function scan(root) {
        if (!supported) return;
        (root || document).querySelectorAll('input[data-kanta]').forEach(i => attach(i));
    }
    function boot() {
        scan();
        try {
            new MutationObserver(ms => {
                for (const mu of ms) for (const n of mu.addedNodes) {
                    if (n.nodeType !== 1) continue;
                    if (n.matches && n.matches('input[data-kanta]')) attach(n);
                    else if (n.querySelector && n.querySelector('input[data-kanta]')) scan(n);
                }
            }).observe(document.body, { childList: true, subtree: true });
        } catch (e) {}
        if (supported && localStorage.getItem(LS_OK) === '1' && S.rows.size) setTimeout(autoConnect, 600);
    }
    if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', boot); else boot();

    window.BJKanta = {
        supported,
        attach,
        connect: () => connect(true),
        disconnect: () => disconnect(false),
        isFromScale(x) { const i = el(x); return !!(i && i.dataset.kantaWt && String(i.value) === i.dataset.kantaWt); },
        compare(x) { const i = el(x); const o = i && i._bjk; if (!o || !o.cmp) return null; return (String(parseFloat(i.value) || 0) === String(o.cmp.field)) ? o.cmp : null; },
        reset(x) { const i = el(x); if (!i) return; delete i.dataset.kantaWt; const o = i._bjk; if (o) { o.cmp = null; o.note = ''; schedule(); } },
        live: () => ({ state: S.state, reading: reading() }), // abhi ka wajan (Lagatar tag ke liye)
        _parse: parseLine,
        _state: () => ({ state: S.state, reading: reading() })
    };
})();
