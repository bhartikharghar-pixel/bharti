// Gehno ki photo ke chhote kaam (LIVE aur offline dono me):
// 1. bjSplitPhoto: Gemini wali ek photo (ek taraf model, doosri taraf gehna) ko beech se do photo me kaatna
// 2. bjAiPhoto: wo do photo 'photos' khaane me (inv_ai_<id>), stock record me sirf nishaan (aiPhoto, aiSig)
// 3. bjPhotoOrig + ek baar ka "asli wapas": pehle wale "photo saaf karo" se badli photo ko asli par lautana
// (Photo saaf karne wala feature 15 Dec 2026 ko hata diya.)

(function (root) {
    if (typeof root.document === 'undefined') return;
    // Malik ka switch: "Salesman photo badal sake" (settings/salesman_photo). Band = sirf khaali gehne me photo.
    root.BJ_SM_PHOTO = false;
    root.bjCanEditPhoto = () => !root.BJ_SALESMAN || root.BJ_SM_PHOTO === true;
    root.bjLoadSmPhoto = async function () {
        if (!root.BJ_SALESMAN) return true;
        try { root.BJ_SM_PHOTO = (await root.getSetting('salesman_photo')) === true; } catch (e) { /* net nahi: pichhla hi */ }
        return root.BJ_SM_PHOTO;
    };
    function loadImg(src) {
        return new Promise((res, rej) => {
            const img = new Image();
            img.onload = () => res(img);
            img.onerror = () => rej(new Error('photo nahi khuli'));
            if (typeof src === 'string') { img.src = src; return; }
            const rd = new FileReader();
            rd.onerror = () => rej(new Error('photo padh nahi paye'));
            rd.onload = () => { img.src = rd.result; };
            rd.readAsDataURL(src);
        });
    }
    function cut(img, sx, sy, sw, sh, maxSide, q) {
        const r = Math.min(1, maxSide / Math.max(sw, sh, 1));
        const c = document.createElement('canvas');
        c.width = Math.max(1, Math.round(sw * r)); c.height = Math.max(1, Math.round(sh * r));
        c.getContext('2d').drawImage(img, sx, sy, sw, sh, 0, 0, c.width, c.height);
        return c.toDataURL('image/jpeg', q);
    }
    // Lambi taraf se beech me kaato: chaudi photo -> baayan / daayan, lambi photo -> upar / neeche
    root.bjSplitPhoto = async function (src, opts) {
        opts = opts || {};
        const maxSide = opts.maxSide || 1080, q = opts.quality || 0.82;
        const img = await loadImg(src);
        const w = img.naturalWidth || img.width || 1, h = img.naturalHeight || img.height || 1;
        if (w >= h) {
            const half = Math.floor(w / 2);
            return [cut(img, 0, 0, half, h, maxSide, q), cut(img, w - half, 0, half, h, maxSide, q)];
        }
        const half = Math.floor(h / 2);
        return [cut(img, 0, 0, w, half, maxSide, q), cut(img, 0, h - half, w, half, maxSide, q)];
    };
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

// Model wali photo + gehne wali photo. Grahak page par pehle model, fir gehna (slide karke).
(function (root) {
    if (typeof root.document === 'undefined') return;
    const key = id => 'inv_ai_' + String(id);
    root.bjAiPhoto = {
        // parts = [model, gehna]
        async save(id, parts, by) {
            const now = new Date().toISOString();
            const p = Array.isArray(parts) ? parts : [parts];
            await db.collection('photos').doc(key(id)).set({ id: key(id), kind: 'inv_ai', refId: String(id), data: p[0] || '', data2: p[1] || '', savedAt: now });
            const patch = { aiPhoto: true, aiSig: Date.now().toString(36), aiAt: now, aiBy: by || 'Malik' };
            await updateItem('inventory', String(id), patch);
            return patch;
        },
        async remove(id) {
            const patch = { aiPhoto: false, aiSig: '', aiAt: new Date().toISOString() };
            await updateItem('inventory', String(id), patch);
            try { await db.collection('photos').doc(key(id)).set({ id: key(id), kind: 'inv_ai', refId: String(id), data: '', data2: '', savedAt: patch.aiAt }); } catch (e) {}
            return patch;
        },
        // [model, gehna] (doosri na ho to sirf ek)
        async load(item) {
            if (!item || !item.aiPhoto) return [];
            try {
                const d = await db.collection('photos').doc(key(item.id)).get();
                const x = d.exists ? (d.data() || {}) : {};
                return [x.data, x.data2].filter(v => /^data:image/.test(String(v || '')));
            } catch (e) { return []; }
        }
    };

    // Ek baar: "photo saaf karo" se badli hui photo ko asli par lautao (sirf malik ke phone par)
    async function undoEnhanced() {
        try {
            if (root.BJ_SALESMAN || typeof getAllItems !== 'function' || !root.bjPhotoOrig) return;
            if (root.localStorage && localStorage.getItem('bj_unenh_v1')) return;
            // Sirf "saaf ki hui" photo wale item (poora photo wala stock nahi - usse page atakta tha)
            const snap = await db.collection('inventory').where('photoEnhanced', '==', true).get();
            const list = snap.docs.map(d => Object.assign({ id: d.id }, d.data() || {}));
            let left = 0;
            for (const it of list) {
                const orig = await root.bjPhotoOrig.load(it);
                if (!orig) { left++; continue; }
                await updateItem('inventory', String(it.id), { image: orig, imageUrl: orig, photoEnhanced: false });
            }
            // Ek hi baar: jinki asli photo nahi mili unhe baar-baar dhoondhna bekaar (har page par atakta tha)
            if (root.localStorage) localStorage.setItem('bj_unenh_v1', new Date().toISOString());
            if (list.length - left > 0) {
                console.log('[photo] asli photo wapas lagayi:', list.length - left);
                const d = document.createElement('div');
                d.textContent = `✅ ${list.length - left} photo asli par wapas aa gayi`;
                d.style.cssText = 'position:fixed;left:50%;bottom:24px;transform:translateX(-50%);background:#2e7d32;color:#fff;padding:10px 16px;border-radius:10px;font:600 14px Poppins,Arial,sans-serif;z-index:99999;box-shadow:0 4px 14px rgba(0,0,0,.25);max-width:90vw;text-align:center;';
                document.body.appendChild(d); setTimeout(() => d.remove(), 5000);
            }
        } catch (e) { console.warn('[photo] asli wapas nahi hui', e); }
    }
    root.bjUndoEnhanced = undoEnhanced;
    const start = () => setTimeout(undoEnhanced, 8000);
    if (document.readyState === 'complete') start(); else root.addEventListener('load', start);
})(typeof window !== 'undefined' ? window : globalThis);
