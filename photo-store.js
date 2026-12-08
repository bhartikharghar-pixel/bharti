/**
 * Photo Store - order / repair / girvi ki badi photo alag 'photos' khaane me.
 * Order / girvi ke record me sirf chhoti jhalak (thumb) rehti hai, taaki har page
 * par pura data mangwate waqt photo ka bojh na aaye. Puri photo sirf kholne / print par.
 *
 * kind: 'order_design' | 'order_item' | 'repair' | 'loan'
 */
(function () {
    const COL = 'photos';
    const cache = {};
    const pid = (kind, refId) => kind + '_' + String(refId);
    const isData = v => typeof v === 'string' && v.startsWith('data:image');

    // Chhoti jhalak (list card ke liye) - ~2-4 KB
    function makePhotoThumb(dataUrl, max = 120, q = 0.6) {
        return new Promise(resolve => {
            if (!isData(dataUrl)) return resolve('');
            const img = new Image();
            img.onload = () => {
                try {
                    const r = Math.min(1, max / Math.max(img.width || 1, img.height || 1));
                    const c = document.createElement('canvas');
                    c.width = Math.max(1, Math.round(img.width * r));
                    c.height = Math.max(1, Math.round(img.height * r));
                    c.getContext('2d').drawImage(img, 0, 0, c.width, c.height);
                    resolve(c.toDataURL('image/jpeg', q));
                } catch (e) { resolve(''); }
            };
            img.onerror = () => resolve('');
            img.src = dataUrl;
        });
    }

    // true = alag save ho gayi; false = nahi hui (tab record me hi rakhni hai)
    async function savePhotoDoc(kind, refId, dataUrl) {
        if (!isData(dataUrl) || refId === undefined || refId === null || refId === '') return false;
        try {
            await db.collection(COL).doc(pid(kind, refId)).set({
                id: pid(kind, refId), kind, refId: String(refId), data: dataUrl, savedAt: new Date().toISOString()
            });
            cache[pid(kind, refId)] = dataUrl;
            return true;
        } catch (e) {
            console.warn('[photos] save nahi hui, record me hi rakhenge', e);
            return false;
        }
    }

    async function loadPhotoDoc(kind, refId) {
        const k = pid(kind, refId);
        if (cache[k]) return cache[k];
        try {
            const d = await db.collection(COL).doc(k).get();
            const v = d.exists ? ((d.data() || {}).data || '') : '';
            if (v) cache[k] = v;
            return v;
        } catch (e) {
            console.warn('[photos] load nahi hui', e);
            return '';
        }
    }

    async function deletePhotoDoc(kind, refId) {
        delete cache[pid(kind, refId)];
        try { await db.collection(COL).doc(pid(kind, refId)).delete(); } catch (e) { console.warn('[photos] delete', e); }
    }

    window.makePhotoThumb = makePhotoThumb;
    window.savePhotoDoc = savePhotoDoc;
    window.loadPhotoDoc = loadPhotoDoc;
    window.deletePhotoDoc = deletePhotoDoc;
    window.isPhotoData = isData;
})();
