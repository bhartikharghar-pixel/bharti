/**
 * Bharti Jewellers - Thermal receipt printer (58mm / 80mm, Bluetooth)
 *
 * Receipt ko photo (canvas) ki tarah banata hai -> Hindi, ₹ sab saaf chhapta hai
 * -> ESC/POS raster (GS v 0) bytes.
 *  - Bharti app (Android) me: seedha Bluetooth printer (AndroidInterface.btPrint)
 *  - Android Chrome me: RawBT app se
 *  - Computer par: purana (normal) print
 *
 * Use:
 *   BJThermal.print({ title: 'REPAIR RECEIPT', blocks: [...] }, fallbackFn)
 *   blocks: { t:'row', l:'Naam', r:'Ramesh', b:true, s:1.2 } | { t:'text', text, b, s } |
 *           { t:'center', text, b, s } | { t:'line' } | { t:'gap', h } | { t:'total', l, r }
 */
(function () {
    const KEY = 'bj_thermal_v1';
    const FONT = '"Noto Sans Devanagari","Noto Sans","Roboto","Segoe UI",Arial,sans-serif';

    function cfg() { try { return JSON.parse(localStorage.getItem(KEY) || '{}') || {}; } catch (e) { return {}; } }
    function setCfg(c) { try { localStorage.setItem(KEY, JSON.stringify(c || {})); } catch (e) {} }
    const A = () => window.AndroidInterface;
    function inApp() { const a = A(); return !!(a && typeof a.btPrint === 'function'); }
    function isAndroid() { return /Android/i.test(navigator.userAgent || ''); }
    function paperPx() { return Number(cfg().paper) === 80 ? 576 : 384; }

    // ---------- dukaan ka naam / pata (Settings > Bill Print Format se) ----------
    let shopCache = null;
    async function shop() {
        if (shopCache) return shopCache;
        let c = {};
        try { if (typeof getSetting === 'function') { const f = await getSetting('bill_print_format'); c = (f && f.common) || {}; } } catch (e) {}
        const name = `${c.logoTop || ''} ${c.logoSub || ''}`.trim();
        const addr = c.address !== undefined ? c.address : 'प्लॉट नं.डी ५६, गोखले स्कुल समोर,\nसेक्टर १२, खारघर, नवी मुंबई ४१०२१०.';
        shopCache = { name, logo: c.logoImg || '', address: String(addr || '').trim(), mobile: String(c.mobile || '').trim() };
        return shopCache;
    }

    // ---------- canvas par receipt ----------
    function render(blocks) {
        const W = paperPx(), P = 6;
        const base = W === 576 ? 26 : 22;
        const c = document.createElement('canvas');
        c.width = W; c.height = 6000;
        const g = c.getContext('2d');
        g.fillStyle = '#fff'; g.fillRect(0, 0, W, c.height);
        g.fillStyle = '#000'; g.strokeStyle = '#000'; g.textBaseline = 'top';
        let y = 6;
        const font = (s, b) => { const px = Math.round(base * (s || 1)); g.font = `${b ? 800 : 600} ${px}px ${FONT}`; return px; };
        const wrap = (text, maxW) => {
            const out = [];
            String(text == null ? '' : text).split('\n').forEach(par => {
                let line = '';
                par.split(' ').forEach(w => {
                    const test = line ? line + ' ' + w : w;
                    if (g.measureText(test).width <= maxW) { line = test; return; }
                    if (line) out.push(line);
                    if (g.measureText(w).width > maxW) { // bahut lamba shabd: tod do
                        let piece = '';
                        for (const ch of w) { if (piece && g.measureText(piece + ch).width > maxW) { out.push(piece); piece = ch; } else piece += ch; }
                        line = piece;
                    } else line = w;
                });
                out.push(line);
            });
            return out;
        };
        (blocks || []).forEach(b => {
            if (!b) return;
            const t = b.t || 'text';
            if (t === 'gap') { y += b.h || 8; return; }
            if (t === 'line') {
                y += 4;
                for (let x = P; x < W - P; x += 10) g.fillRect(x, y, 6, 2);
                y += 8; return;
            }
            if (t === 'line2') { y += 4; g.fillRect(P, y, W - 2 * P, 3); y += 9; return; }
            if (t === 'img') { // photo: black-white (dither) me
                const im = b._img;
                if (!im || !im.width) return;
                const maxW = Math.round((W - 2 * P) * (b.w || 0.8)), maxH = Math.round(W * (b.h || 0.8));
                const k = Math.min(maxW / im.width, maxH / im.height, 1.5);
                const dw = Math.max(8, Math.round(im.width * k)), dh = Math.max(8, Math.round(im.height * k));
                const x0 = Math.round((W - dw) / 2);
                g.drawImage(im, x0, y, dw, dh);
                dither(g, x0, y, dw, dh);
                g.fillStyle = '#000';
                y += dh + 6;
                if (b.caption) { const px = font(0.8, false); const cw = g.measureText(b.caption).width; g.fillText(b.caption, Math.max(P, (W - cw) / 2), y); y += Math.round(px * 1.3); }
                return;
            }
            if (t === 'entry') { // baayein rakam + ______/. , daayein naam / saman / tarikh
                const pxA = font(b.ls || 1.7, true);
                const amt = String(b.amt == null ? '' : b.amt);
                const leftW = Math.max(g.measureText(amt).width + 6, W * 0.3);
                let yl = y;
                g.fillText(amt, P, yl); yl += Math.round(pxA * 1.1);
                if (b.line) { const pxU = font(1, true); g.fillText('______/.', P, yl); yl += Math.round(pxU * 1.3); }
                const xr = P + leftW + 10, rw = W - P - xr;
                let yr = y;
                (b.lines || []).forEach(L => {
                    if (!L || !L.text) return;
                    const px = font(L.s || 1, L.b);
                    wrap(L.text, rw).forEach(ln => { g.fillText(ln, xr, yr); yr += Math.round(px * 1.25); });
                    yr += L.gap || 0;
                });
                y = Math.max(yl, yr) + 4;
                return;
            }
            if (t === 'sign') {
                y += 34;
                const px = font(0.9, true);
                const lw = Math.round((W - 2 * P) * 0.55);
                g.fillRect(W - P - lw, y, lw, 2);
                y += 6;
                const tw = g.measureText(b.text || 'Sign').width;
                g.fillText(b.text || 'Sign', W - P - lw + (lw - tw) / 2, y);
                y += Math.round(px * 1.3);
                return;
            }
            if (t === 'center' || t === 'text') {
                const px = font(b.s, b.b);
                wrap(b.text, W - 2 * P).forEach(ln => {
                    const x = t === 'center' ? Math.max(P, (W - g.measureText(ln).width) / 2) : P;
                    g.fillText(ln, x, y); y += Math.round(px * 1.3);
                });
                return;
            }
            if (t === 'row' || t === 'total') {
                const big = t === 'total';
                const px = font(b.s || (big ? 1.25 : 1), b.b || big);
                const r = String(b.r == null ? '' : b.r);
                const rw = g.measureText(r).width;
                if (rw > (W - 2 * P) * 0.58) { // daayan hissa lamba (jaise poora naam): label upar, value neeche daayein
                    wrap(b.l, W - 2 * P).forEach(ln => { g.fillText(ln, P, y); y += Math.round(px * 1.3); });
                    wrap(r, W - 2 * P - 20).forEach(ln => { const w = g.measureText(ln).width; g.fillText(ln, W - P - w, y); y += Math.round(px * 1.3); });
                    return;
                }
                const lines = wrap(b.l, Math.max(60, W - 2 * P - rw - 12));
                lines.forEach((ln, i) => {
                    g.fillText(ln, P, y);
                    if (i === 0 && r) g.fillText(r, W - P - rw, y);
                    y += Math.round(px * 1.3);
                });
                if (!lines.length && r) { g.fillText(r, W - P - rw, y); y += Math.round(px * 1.3); }
                return;
            }
        });
        y += 10;
        const H = Math.ceil(y / 8) * 8;
        const out = document.createElement('canvas');
        out.width = W; out.height = H;
        const og = out.getContext('2d');
        og.fillStyle = '#fff'; og.fillRect(0, 0, W, H);
        og.drawImage(c, 0, 0);
        return out;
    }

    // Photo -> sirf kaale/safed bindu (thermal printer ke liye)
    // 1) contrast khinchao (sabse andhera = kaala, sabse ujla = safed), 2) thoda ujla, 3) Atkinson bindu (halke, saaf)
    function dither(g, x0, y0, w, h) {
        const id = g.getImageData(x0, y0, w, h), d = id.data, n = w * h;
        const L = new Float32Array(n);
        const hist = new Uint32Array(256);
        for (let i = 0; i < n; i++) {
            const a = d[i * 4 + 3] / 255;
            const lum = (d[i * 4] * 0.3 + d[i * 4 + 1] * 0.59 + d[i * 4 + 2] * 0.11) * a + 255 * (1 - a);
            L[i] = lum; hist[Math.max(0, Math.min(255, lum | 0))]++;
        }
        const pick = q => { let c = 0; for (let v = 0; v < 256; v++) { c += hist[v]; if (c >= n * q) return v; } return 255; };
        const lo = pick(0.03), hi = Math.max(lo + 30, pick(0.97));
        for (let i = 0; i < n; i++) {
            let v = (L[i] - lo) / (hi - lo); v = Math.min(1, Math.max(0, v));
            L[i] = 255 * Math.pow(v, 0.8); // thoda ujla
        }
        for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) {
            const i = y * w + x, old = L[i], nw = old < 128 ? 0 : 255, e = (old - nw) / 8;
            L[i] = nw;
            if (x + 1 < w) L[i + 1] += e;
            if (x + 2 < w) L[i + 2] += e;
            if (y + 1 < h) { if (x > 0) L[i + w - 1] += e; L[i + w] += e; if (x + 1 < w) L[i + w + 1] += e; }
            if (y + 2 < h) L[i + 2 * w] += e;
        }
        for (let i = 0; i < n; i++) { const v = L[i] < 128 ? 0 : 255; d[i * 4] = d[i * 4 + 1] = d[i * 4 + 2] = v; d[i * 4 + 3] = 255; }
        g.putImageData(id, x0, y0);
    }
    function loadImg(src) {
        return new Promise(res => {
            if (!src) return res(null);
            const im = new Image();
            im.onload = () => res(im); im.onerror = () => res(null);
            im.src = src;
            setTimeout(() => res(im.complete ? im : null), 8000);
        });
    }

    // ---------- canvas -> ESC/POS bytes ----------
    function toEscPos(canvas) {
        const W = canvas.width, H = canvas.height, bw = W / 8;
        const d = canvas.getContext('2d').getImageData(0, 0, W, H).data;
        const BAND = 96;
        const parts = [new Uint8Array([0x1B, 0x40])]; // printer reset
        for (let y0 = 0; y0 < H; y0 += BAND) {
            const h = Math.min(BAND, H - y0);
            const band = new Uint8Array(8 + bw * h);
            band.set([0x1D, 0x76, 0x30, 0x00, bw & 255, (bw >> 8) & 255, h & 255, (h >> 8) & 255], 0);
            let k = 8;
            for (let y = y0; y < y0 + h; y++) {
                for (let xb = 0; xb < bw; xb++) {
                    let v = 0;
                    for (let bit = 0; bit < 8; bit++) {
                        const i = (y * W + xb * 8 + bit) * 4;
                        const lum = d[i] * 0.3 + d[i + 1] * 0.59 + d[i + 2] * 0.11;
                        if (lum < 150) v |= (0x80 >> bit);
                    }
                    band[k++] = v;
                }
            }
            parts.push(band);
        }
        parts.push(new Uint8Array([0x1B, 0x64, 0x04])); // 4 line aage - kaatne ke liye
        let n = 0; parts.forEach(p => n += p.length);
        const all = new Uint8Array(n); let o = 0;
        parts.forEach(p => { all.set(p, o); o += p.length; });
        return all;
    }
    function b64(u8) {
        let s = '';
        for (let i = 0; i < u8.length; i += 0x8000) s += String.fromCharCode.apply(null, u8.subarray(i, i + 0x8000));
        return btoa(s);
    }

    // ---------- Android app bridge ----------
    let seq = 0; const waits = {}; let permWait = null;
    window.__btPrintDone = function (id, ok, msg) { const f = waits[id]; delete waits[id]; if (f) f({ ok: !!ok, msg: msg || '' }); };
    window.__btPerm = function (ok) { const f = permWait; permWait = null; if (f) f(!!ok); };
    function appState() { try { return A().btState(); } catch (e) { return 'nobt'; } }
    async function ensureBt() {
        let st = appState();
        if (st === 'perm') {
            await new Promise(r => { permWait = r; try { A().btAskPerm(); } catch (e) { r(false); } setTimeout(() => { if (permWait === r) { permWait = null; r(false); } }, 60000); });
            st = appState();
        }
        if (st === 'nobt') { alert('Is phone me Bluetooth nahi mila.'); return false; }
        if (st === 'perm') { alert('Printer ke liye "Nearby devices / Bluetooth" ki permission chahiye.\nPhone Settings > Apps > Bharti > Permissions me Allow karo.'); return false; }
        if (st === 'off') { alert('Phone ka Bluetooth band hai. Bluetooth chalu karke dobara print dabao.'); return false; }
        return true;
    }
    function appSend(address, bytes) {
        return new Promise(res => {
            const id = 'p' + (++seq);
            waits[id] = res;
            try { A().btPrint(address, b64(bytes), id); } catch (e) { delete waits[id]; res({ ok: false, msg: String(e && e.message || e) }); }
            setTimeout(() => { if (waits[id]) { delete waits[id]; res({ ok: false, msg: 'Printer ne jawab nahi diya' }); } }, 90000);
        });
    }

    // ---------- printer chunne ka dabba ----------
    function choose(list) {
        return new Promise(res => {
            const ov = document.createElement('div');
            ov.style.cssText = 'position:fixed;inset:0;background:rgba(0,0,0,.55);z-index:99999;display:flex;align-items:center;justify-content:center;padding:16px;font-family:Poppins,Arial,sans-serif;';
            const guess = x => /print|pos|pt-|b41|mtp|rpp|thermal|bt-?\d|veer/i.test(x.name || '');
            const sorted = list.slice().sort((a, b) => (guess(b) ? 1 : 0) - (guess(a) ? 1 : 0));
            ov.innerHTML = `<div style="background:#fff;border-radius:12px;max-width:380px;width:100%;padding:16px;max-height:80vh;overflow:auto;">
                <div style="font-weight:800;font-size:1.05rem;margin-bottom:4px;">🖨️ Printer chuno</div>
                <div style="font-size:.8rem;color:#666;margin-bottom:10px;">Phone se pair kiye gaye Bluetooth device. Apna receipt printer (jaise B41) chuno.</div>
                ${sorted.map((x, i) => `<button data-i="${i}" style="display:block;width:100%;text-align:left;padding:12px;margin-bottom:8px;border:1px solid ${guess(x) ? '#2e7d32' : '#ddd'};background:${guess(x) ? '#f1f8e9' : '#fafafa'};border-radius:8px;font-weight:700;cursor:pointer;">${String(x.name || 'Device').replace(/</g, '&lt;')}<br><small style="font-weight:400;color:#777;">${x.address}</small></button>`).join('')}
                <button data-x="1" style="width:100%;padding:10px;border:none;background:#eee;border-radius:8px;font-weight:700;cursor:pointer;">Band karo</button></div>`;
            ov.addEventListener('click', e => {
                const bt = e.target.closest('button');
                if (!bt) return;
                ov.remove();
                if (bt.dataset.x) return res(null);
                res(sorted[parseInt(bt.dataset.i)]);
            });
            document.body.appendChild(ov);
        });
    }
    async function pickPrinter() {
        if (!inApp()) { alert('Printer chunna sirf Bharti ke Android app me hota hai. Chrome me RawBT se chhapega.'); return null; }
        if (!(await ensureBt())) return null;
        let list = [];
        try { list = JSON.parse(A().btPaired() || '[]'); } catch (e) {}
        if (!list.length) {
            alert('Koi Bluetooth printer pair nahi hai.\n\nPhone Settings > Bluetooth kholo, printer (B41) chalu karke "Pair" karo (PIN aksar 0000 ya 1234). Phir dobara yahan aao.');
            return null;
        }
        const p = await choose(list);
        if (!p) return null;
        const c = cfg(); c.address = p.address; c.name = p.name; setCfg(c);
        return p;
    }

    function toast(msg) {
        try {
            const t = document.createElement('div');
            t.textContent = msg;
            t.style.cssText = 'position:fixed;left:50%;bottom:30px;transform:translateX(-50%);background:#222;color:#fff;padding:10px 16px;border-radius:20px;z-index:99999;font-size:.9rem;font-family:Poppins,Arial,sans-serif;';
            document.body.appendChild(t); setTimeout(() => t.remove(), 2500);
        } catch (e) {}
    }

    async function buildBlocks(r) {
        if (r.raw) { // sirf diye gaye blocks (jaise dukaan ki girvi slip)
            const all = (r.blocks || []).slice();
            for (const b of all) if (b && b.t === 'img' && b.src && !b._img) b._img = await loadImg(b.src);
            return all;
        }
        const s = await shop();
        const head = [{ t: 'center', text: s.name, b: true, s: 1.5 }];
        if (s.logo) head.unshift({ t: 'img', src: s.logo, w: 0.5, h: 0.3 });
        if (s.address) head.push({ t: 'center', text: s.address.replace(/,?\s*\n+\s*/g, ', '), s: 0.8 });
        if (s.mobile) head.push({ t: 'center', text: 'Mob: ' + s.mobile, s: 0.85 });
        head.push({ t: 'line2' });
        if (r.title) { head.push({ t: 'center', text: r.title, b: true, s: 1.15 }); head.push({ t: 'line' }); }
        const foot = [{ t: 'line' }, { t: 'center', text: r.footer || 'धन्यवाद! Receipt sambhal ke rakhein.', s: 0.85 }, { t: 'gap', h: 6 }];
        const all = head.concat(r.blocks || [], foot);
        for (const b of all) if (b && b.t === 'img' && b.src && !b._img) b._img = await loadImg(b.src);
        return all;
    }

    // Computer / bina printer: receipt ki photo normal print se
    function printImage(canvas) {
        const w = window.open('', '_blank');
        if (!w) return alert('Print window nahi khula');
        w.document.write(`<html><head><title>Receipt</title><style>@page{size:${Number(cfg().paper) === 80 ? 80 : 58}mm auto;margin:0}body{margin:0}img{width:100%}</style></head><body><img src="${canvas.toDataURL('image/png')}" onload="setTimeout(function(){window.print();},200)"></body></html>`);
        w.document.close();
    }

    async function print(receipt, fallback) {
        const blocks = await buildBlocks(receipt || {});
        if (inApp()) {
            let c = cfg();
            if (!c.address) {
                const p = await pickPrinter();
                if (!p) { if (fallback && confirm('Printer nahi chuna. Normal print karein?')) fallback(); return false; }
                c = cfg();
            }
            if (!(await ensureBt())) return false;
            toast('🖨️ Print ho raha hai...');
            const bytes = toEscPos(render(blocks));
            const r = await appSend(c.address, bytes);
            if (r.ok) { toast('✅ Receipt chhap gayi'); return true; }
            const again = confirm(`Printer (${c.name || c.address}) se nahi juda.\n${r.msg}\n\nPrinter chalu hai aur paas hai? OK = dobara try, Cancel = doosra printer chuno`);
            if (again) return print(receipt, fallback);
            const p = await pickPrinter();
            if (p) return print(receipt, fallback);
            return false;
        }
        if (isAndroid()) { // Chrome: RawBT app
            const bytes = toEscPos(render(blocks));
            window.location.href = 'intent:base64,' + b64(bytes) + '#Intent;scheme=rawbt;package=ru.a402d.rawbtprinter;end;';
            return true;
        }
        if (fallback) fallback(); else printImage(render(blocks));
        return true;
    }

    async function testPrint() {
        const d = new Date();
        return print({
            title: 'TEST PRINT',
            blocks: [
                { t: 'row', l: 'Tarikh', r: d.toLocaleDateString('en-IN') + ' ' + d.toLocaleTimeString('en-IN', { hour: '2-digit', minute: '2-digit' }) },
                { t: 'row', l: 'Printer', r: cfg().name || '-' },
                { t: 'row', l: 'Kagaz', r: (Number(cfg().paper) === 80 ? '80' : '58') + 'mm' },
                { t: 'line' },
                { t: 'text', text: 'हिंदी: सोना, चांदी, गिरवी, रिपेयर ✓' },
                { t: 'total', l: 'Rakam', r: '₹12,345' }
            ],
            footer: 'Printer theek chal raha hai ✓'
        });
    }

    // ---------- English naam -> Hindi akshar ----------
    // Pehle Google Input Tools (achhi spelling), na mile to apna saada niyam
    const HI_KEY = 'bj_hi_cache_v1';
    function hiCache() { try { return JSON.parse(localStorage.getItem(HI_KEY) || '{}') || {}; } catch (e) { return {}; } }
    function ruleHindi(text) {
        const C = [['chh', 'छ'], ['kh', 'ख'], ['gh', 'घ'], ['ch', 'च'], ['jh', 'झ'], ['th', 'थ'], ['dh', 'ध'], ['ph', 'फ'], ['bh', 'भ'], ['sh', 'श'],
            ['k', 'क'], ['g', 'ग'], ['c', 'क'], ['j', 'ज'], ['t', 'त'], ['d', 'द'], ['n', 'न'], ['p', 'प'], ['b', 'ब'], ['m', 'म'], ['y', 'य'], ['r', 'र'],
            ['l', 'ल'], ['v', 'व'], ['w', 'व'], ['s', 'स'], ['h', 'ह'], ['f', 'फ'], ['z', 'ज़'], ['x', 'क्स'], ['q', 'क']];
        const V = [['aa', 'आ', 'ा'], ['ai', 'ऐ', 'ै'], ['au', 'औ', 'ौ'], ['ee', 'ई', 'ी'], ['oo', 'ऊ', 'ू'], ['a', 'अ', ''], ['i', 'इ', 'ि'], ['u', 'उ', 'ु'], ['e', 'ए', 'े'], ['o', 'ओ', 'ो']];
        const m = (w, i, L) => { for (const x of L) if (w.startsWith(x[0], i)) return x; return null; };
        const DICT = { earing: 'ईयरिंग', earring: 'ईयरिंग', earrings: 'ईयरिंग', ring: 'रिंग', chain: 'चेन', bali: 'बाली', tops: 'टॉप्स', mangalsutra: 'मंगलसूत्र',
            payal: 'पायल', kada: 'कड़ा', kangan: 'कंगन', bangle: 'बैंगल', bangles: 'बैंगल', necklace: 'नेकलेस', pendant: 'पेंडेंट', locket: 'लॉकेट', nath: 'नथ',
            jhumka: 'झुमका', bracelet: 'ब्रेसलेट', coin: 'सिक्का', sikka: 'सिक्का', gold: 'सोना', silver: 'चांदी', item: 'आइटम', set: 'सेट', patil: 'पाटिल', sharma: 'शर्मा' };
        return String(text || '').split(/(\s+|[^a-zA-Z\s]+)/).map(w => {
            if (!/^[a-zA-Z]+$/.test(w)) return w;
            w = w.toLowerCase();
            if (DICT[w]) return DICT[w];
            let out = '', i = 0, prevV = false;
            while (i < w.length) {
                const v = m(w, i, V);
                if (v) { out += v[1]; i += v[0].length; prevV = true; continue; }
                const c = m(w, i, C);
                if (!c) { i++; continue; }
                i += c[0].length;
                const nv = m(w, i, V), nc = !nv && i < w.length;
                if (c[0] === 'n' && nc && prevV) { out += 'ं'; prevV = false; continue; }
                out += c[1];
                if (nv) {
                    const last = i + nv[0].length >= w.length;
                    out += (last && nv[0] === 'a' && w.length > 3) ? 'ा' : (last && nv[0] === 'i') ? 'ी' : (last && nv[0] === 'u') ? 'ू' : nv[2];
                    i += nv[0].length; prevV = true;
                } else { if (nc) out += '्'; prevV = false; }
            }
            return out;
        }).join('');
    }
    function googleHindi(text) {
        return new Promise(res => {
            const url = 'https://inputtools.google.com/request?itc=hi-t-i0-und&num=1&cp=0&cs=1&ie=utf-8&oe=utf-8&text=' + encodeURIComponent(text);
            const done = v => { clearTimeout(tm); res(v); };
            const tm = setTimeout(() => res(null), 3500);
            fetch(url).then(r => r.json()).then(j => {
                if (j && j[0] === 'SUCCESS' && j[1] && j[1][0] && j[1][0][1] && j[1][0][1][0]) done(j[1][0][1][0]); else done(null);
            }).catch(() => done(null));
        });
    }
    async function hindi(text) {
        text = String(text || '').trim();
        if (!text || /[\u0900-\u097F]/.test(text)) return text; // pehle se Hindi
        const cache = hiCache(), k = text.toLowerCase();
        if (cache[k]) return cache[k];
        let hi = null;
        try { hi = await googleHindi(text); } catch (e) {}
        if (!hi) return ruleHindi(text);
        cache[k] = hi;
        try { localStorage.setItem(HI_KEY, JSON.stringify(cache)); } catch (e) {}
        return hi;
    }

    window.BJThermal = {
        hindi,
        print, testPrint, pickPrinter, render, toEscPos, inApp,
        config: cfg,
        setPaper(mm) { const c = cfg(); c.paper = Number(mm) === 80 ? 80 : 58; setCfg(c); },
        forget() { const c = cfg(); delete c.address; delete c.name; setCfg(c); },
        rs(v) { return '₹' + Math.round(parseFloat(v) || 0).toLocaleString('en-IN'); },
        wt(v) { return (parseFloat(v) || 0).toFixed(3) + ' g'; },
        dt(v) { const d = v ? new Date(v) : new Date(); return isNaN(d) ? '' : d.toLocaleDateString('en-IN', { day: '2-digit', month: 'short', year: 'numeric' }); }
    };
})();
