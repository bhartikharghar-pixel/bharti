/**
 * Photo saaf karo (phone ke andar hi, bina internet / bina paisa).
 * - Roshni aur contrast theek (rang ka mizaaj nahi badalta, sona sona hi dikhe)
 * - Thoda chatak rang aur thodi dhaar (sharp)
 * - Peeche ka saada background (kapda / tray / mez) safed. Background bhara-pura
 *   ho to use nahi chhedte, sirf roshni-rang theek karte hain.
 * Asli photo hamesha alag rakhi jaati hai, isliye wapas laana mumkin hai.
 *
 * window.bjEnhancePhoto(dataUrl, {maxSide}) -> Promise<{ dataUrl, bgWhite, changed }>
 * window.bjEnhancePixels(rgba, w, h)        -> { bgWhite }   (test ke liye)
 */
(function (root) {
    function lum(r, g, b) { return 0.299 * r + 0.587 * g + 0.114 * b; }

    // Kinaare ke pixel se background ka rang aur wo kitna saada hai
    function borderStats(d, w, h) {
        const band = Math.max(2, Math.round(Math.min(w, h) * 0.03));
        const rs = [], gs = [], bs = [];
        const step = Math.max(1, Math.round((w + h) / 600));
        const take = (x, y) => { const i = (y * w + x) * 4; rs.push(d[i]); gs.push(d[i + 1]); bs.push(d[i + 2]); };
        for (let y = 0; y < h; y += step) for (let x = 0; x < band; x++) { take(x, y); take(w - 1 - x, y); }
        for (let x = 0; x < w; x += step) for (let y = 0; y < band; y++) { take(x, y); take(x, h - 1 - y); }
        const med = a => { const s = a.slice().sort((p, q) => p - q); return s[s.length >> 1]; };
        const bg = [med(rs), med(gs), med(bs)];
        const dist = rs.map((r, k) => Math.hypot(r - bg[0], gs[k] - bg[1], bs[k] - bg[2]));
        const mad = med(dist);
        const near = dist.filter(v => v < 45).length / dist.length;
        return { bg, mad, near };
    }

    // Kinaare se judta hua, background jaisa hissa (flood fill). 1 = background
    function bgMask(d, w, h, bg, tol) {
        const n = w * h, m = new Uint8Array(n), q = new Int32Array(n);
        let head = 0, tail = 0;
        const t2 = tol * tol;
        const like = p => { const i = p * 4, a = d[i] - bg[0], b = d[i + 1] - bg[1], c = d[i + 2] - bg[2]; return a * a + b * b + c * c < t2; };
        const push = p => { if (!m[p] && like(p)) { m[p] = 1; q[tail++] = p; } };
        for (let x = 0; x < w; x++) { push(x); push((h - 1) * w + x); }
        for (let y = 0; y < h; y++) { push(y * w); push(y * w + w - 1); }
        while (head < tail) {
            const p = q[head++], x = p % w;
            if (x > 0) push(p - 1);
            if (x < w - 1) push(p + 1);
            if (p >= w) push(p - w);
            if (p < n - w) push(p + w);
        }
        // chhote andar wale chhed (jaise kade ke beech ka background) bhi, agar rang bilkul background jaisa ho
        const t3 = (tol * 0.6) * (tol * 0.6);
        for (let p = 0; p < n; p++) {
            if (m[p]) continue;
            const i = p * 4, a = d[i] - bg[0], b = d[i + 1] - bg[1], c = d[i + 2] - bg[2];
            if (a * a + b * b + c * c < t3) m[p] = 2;
        }
        return m;
    }

    // Mask ke kinaare mulayam (3x3 do baar)
    function softAlpha(m, w, h) {
        let a = new Float32Array(w * h);
        for (let p = 0; p < a.length; p++) a[p] = m[p] ? 1 : 0;
        for (let pass = 0; pass < 2; pass++) {
            const o = new Float32Array(a.length);
            for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) {
                let s = 0, c = 0;
                for (let dy = -1; dy <= 1; dy++) { const yy = y + dy; if (yy < 0 || yy >= h) continue;
                    for (let dx = -1; dx <= 1; dx++) { const xx = x + dx; if (xx < 0 || xx >= w) continue; s += a[yy * w + xx]; c++; } }
                o[y * w + x] = s / c;
            }
            a = o;
        }
        return a;
    }

    function enhancePixels(d, w, h) {
        const n = w * h;
        // 1. Background
        const st = borderStats(d, w, h);
        let alpha = null, bgWhite = false;
        if (st.near >= 0.72) {
            const tol = Math.min(70, Math.max(28, st.mad * 3 + 18));
            const m = bgMask(d, w, h, st.bg, tol);
            let cnt = 0; for (let p = 0; p < n; p++) if (m[p]) cnt++;
            const frac = cnt / n;
            if (frac > 0.08 && frac < 0.93) { alpha = softAlpha(m, w, h); bgWhite = true; }
        }
        // 2. Gehne ke hisse ki roshni (sirf aage wala hissa ginte hain)
        const hist = new Uint32Array(256);
        let tot = 0;
        for (let p = 0; p < n; p++) {
            if (alpha && alpha[p] > 0.5) continue;
            const i = p * 4; hist[Math.round(lum(d[i], d[i + 1], d[i + 2]))]++; tot++;
        }
        if (!tot) return { bgWhite: false };
        const pct = f => { let s = 0; for (let v = 0; v < 256; v++) { s += hist[v]; if (s >= tot * f) return v; } return 255; };
        let lo = pct(0.005), hi = pct(0.995);
        lo = Math.min(lo, 40); hi = Math.max(hi, 160);           // zyada khinchav nahi
        const scale = Math.min(1.8, 255 / Math.max(40, hi - lo));
        let mean = 0;
        for (let v = 0; v < 256; v++) mean += hist[v] * Math.min(255, Math.max(0, (v - lo) * scale));
        mean = mean / tot / 255;
        const gamma = mean < 0.45 ? Math.max(0.65, Math.log(0.5) / Math.log(Math.max(0.05, mean))) : 1;
        const lut = new Uint8ClampedArray(256);
        // 75% naya + 25% asli: parchhai kaali na pade
        for (let v = 0; v < 256; v++) lut[v] = 0.75 * 255 * Math.pow(Math.min(1, Math.max(0, (v - lo) * scale / 255)), gamma) + 0.25 * 255 * Math.pow(v / 255, gamma);
        // 3. Roshni + rang (luminance se ek hi guna, taaki rang ka mizaaj na badle) + thoda chatak
        const out = new Uint8ClampedArray(d.length);
        const SAT = 1.1;
        for (let p = 0; p < n; p++) {
            const i = p * 4, r = d[i], g = d[i + 1], b = d[i + 2];
            const L = lum(r, g, b), L2 = lut[Math.round(L)];
            const k = L > 1 ? L2 / L : 1;
            let R = r * k, G = g * k, B = b * k;
            const M = lum(R, G, B);
            R = M + (R - M) * SAT; G = M + (G - M) * SAT; B = M + (B - M) * SAT;
            out[i] = R; out[i + 1] = G; out[i + 2] = B; out[i + 3] = 255;
        }
        // 4. Halki dhaar (unsharp, 3x3)
        const AMT = 0.45;
        for (let y = 1; y < h - 1; y++) for (let x = 1; x < w - 1; x++) {
            const p = y * w + x, i = p * 4;
            for (let c = 0; c < 3; c++) {
                const s = out[i - 4 + c] + out[i + 4 + c] + out[i - w * 4 + c] + out[i + w * 4 + c];
                const blur = (s + out[i + c] * 4) / 8;
                d[i + c] = out[i + c] + AMT * (out[i + c] - blur);
            }
            d[i + 3] = 255;
        }
        for (let p = 0; p < n; p++) {
            const y = (p / w) | 0, x = p % w;
            if (y > 0 && y < h - 1 && x > 0 && x < w - 1) continue;
            const i = p * 4; d[i] = out[i]; d[i + 1] = out[i + 1]; d[i + 2] = out[i + 2]; d[i + 3] = 255;
        }
        // 5. Background safed
        if (alpha) {
            for (let p = 0; p < n; p++) {
                const a = alpha[p]; if (a <= 0) continue;
                const i = p * 4;
                d[i] = d[i] + (255 - d[i]) * a; d[i + 1] = d[i + 1] + (255 - d[i + 1]) * a; d[i + 2] = d[i + 2] + (255 - d[i + 2]) * a;
            }
        }
        return { bgWhite };
    }

    function enhancePhoto(src, opts) {
        opts = opts || {};
        const maxSide = opts.maxSide || 1280, q = opts.quality || 0.85;
        return new Promise((resolve, reject) => {
            if (typeof src !== 'string' || !src.startsWith('data:image')) return reject(new Error('photo nahi mili'));
            const img = new Image();
            img.onerror = () => reject(new Error('photo nahi khuli'));
            img.onload = () => {
                try {
                    const r = Math.min(1, maxSide / Math.max(img.width || 1, img.height || 1));
                    const w = Math.max(1, Math.round((img.width || 1) * r)), h = Math.max(1, Math.round((img.height || 1) * r));
                    const c = document.createElement('canvas'); c.width = w; c.height = h;
                    const x = c.getContext('2d');
                    x.fillStyle = '#fff'; x.fillRect(0, 0, w, h);
                    x.drawImage(img, 0, 0, w, h);
                    const id = x.getImageData(0, 0, w, h);
                    const res = enhancePixels(id.data, w, h);
                    x.putImageData(id, 0, 0);
                    resolve({ dataUrl: c.toDataURL('image/jpeg', q), bgWhite: res.bgWhite, changed: true });
                } catch (e) { reject(e); }
            };
            img.src = src;
        });
    }

    root.bjEnhancePixels = enhancePixels;
    root.bjEnhancePhoto = enhancePhoto;
    if (typeof module !== 'undefined' && module.exports) module.exports = { enhancePixels };
})(typeof window !== 'undefined' ? window : globalThis);

// Asli photo alag rakho ('photos' khaane me), taaki "Asli photo wapas" ho sake.
// Inventory ke record me nahi rakhte, warna har page par dugna bojh.
(function (root) {
    if (typeof root.document === 'undefined') return;
    const key = id => 'inv_orig_' + String(id);
    root.bjPhotoOrig = {
        // patch me jodne ke liye fields lautata hai
        async save(id, dataUrl) {
            if (!dataUrl) return {};
            try {
                await db.collection('photos').doc(key(id)).set({ id: key(id), kind: 'inv_orig', refId: String(id), data: dataUrl, savedAt: new Date().toISOString() });
                return { imageOrig: '' };
            } catch (e) {
                console.warn('[photo] asli alag nahi rakhi, record me rakhi', e);
                return { imageOrig: dataUrl };
            }
        },
        async load(item) {
            if (!item) return '';
            if (item.imageOrig) return item.imageOrig;
            try { const d = await db.collection('photos').doc(key(item.id)).get(); return d.exists ? ((d.data() || {}).data || '') : ''; }
            catch (e) { console.warn('[photo] asli nahi mili', e); return ''; }
        }
    };
})(typeof window !== 'undefined' ? window : globalThis);

// Gemini jaisi app se banayi "AI photo": grahak page par asli ki jagah yahi dikhti hai.
// Photo 'photos' khaane me (inv_ai_<id>), stock record me sirf nishaan (aiPhoto, aiSig).
(function (root) {
    if (typeof root.document === 'undefined') return;
    const key = id => 'inv_ai_' + String(id);
    root.bjAiPhoto = {
        async save(id, dataUrl, by) {
            const now = new Date().toISOString();
            await db.collection('photos').doc(key(id)).set({ id: key(id), kind: 'inv_ai', refId: String(id), data: dataUrl, savedAt: now });
            const patch = { aiPhoto: true, aiSig: Date.now().toString(36), aiAt: now, aiBy: by || 'Malik' };
            await updateItem('inventory', String(id), patch);
            return patch;
        },
        async remove(id) {
            const patch = { aiPhoto: false, aiSig: '', aiAt: new Date().toISOString() };
            await updateItem('inventory', String(id), patch);
            try { await db.collection('photos').doc(key(id)).set({ id: key(id), kind: 'inv_ai', refId: String(id), data: '', savedAt: patch.aiAt }); } catch (e) {}
            return patch;
        },
        async load(item) {
            if (!item || !item.aiPhoto) return '';
            try { const d = await db.collection('photos').doc(key(item.id)).get(); return d.exists ? String((d.data() || {}).data || '') : ''; }
            catch (e) { return ''; }
        }
    };
})(typeof window !== 'undefined' ? window : globalThis);
