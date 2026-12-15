// huid-box.js — Sales page par "🏷️ HUID": koi bhi stock tag dhoondh kar uska HUID bharo.
// Bill banane ki zaroorat nahi. Sirf inventory ka huid (+ huidBy, huidAt) badalta hai,
// wazan / pieces / status / stock kuch nahi chhuta.
// Salesman: sirf khali HUID bhar sakta hai. Pehle se bhara HUID sirf malik badal sakta hai.
// Photo bhi yahin (chunte hi crop screen, Girvi wala BJCrop): wahi stock item ki photo (image / imageUrl) jo Inventory me dikhti hai.
// Photo ka bhi wahi niyam: salesman sirf khaali item me photo daale, lagi hui sirf malik badle.
(function () {
    'use strict';
    let ALL = null;           // inventory (ek baar padha)
    let CUR = null;           // chuna hua item
    let onlyMissing = false;
    let NEW_PHOTO = '';       // abhi chuni hui nayi photo (save se pehle) = NEW_ENH ya NEW_RAW
    let NEW_RAW = '';         // crop ke baad asli
    const AI_CACHE = {};      // item id -> AI photo (dobara padhna na pade)
    let NEW_ENH = '';         // saaf ki hui (photo-enhance.js)
    let NEW_BGW = false;      // background safed hua?
    let USE_ENH = true;       // kaunsi rakhni hai
    let ENH_BUSY = false;
    let ORIG_PHOTO = null;    // asli chuni hui photo (dobara crop ke liye)
    let LAST_INPUT = 'hbGal'; // kis button se photo li (Dobara lo ke liye)

    const esc = s => String(s == null ? '' : s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
    const num = v => parseFloat(v) || 0;
    const isOwner = () => !window.BJ_SALESMAN;
    const cleanBc = b => String(b || '').trim().replace(/-REM-[A-Za-z0-9]+$/i, '').replace(/-EXT-[A-Za-z0-9]+$/i, '');
    const wtOf = i => num(i.netWt !== undefined && i.netWt !== '' ? i.netWt : (i.grossWt || i.weight));
    function isSilver(i) {
        if (i.metal === 'Silver') return true;
        if (i.metal === 'Gold') return false;
        const p = String(i.purity || '').toUpperCase();
        return p.includes('SIL') || p.includes('92.5') || p.includes('S BOX');
    }
    const inStock = i => (i.status === 'stock' || i.status === 'order_reserved') && !String(i.barcode || '').toUpperCase().startsWith('LOOSE');
    const hasHuid = i => String(i.huid || '').trim() !== '';
    const photoOf = i => String(i.image || i.imageUrl || i.imageLink || i.photo || '');
    const hasPhoto = i => photoOf(i).trim() !== '';
    const needsHuid = i => !isSilver(i) && wtOf(i) >= 2 && !hasHuid(i);

    function css() {
        if (document.getElementById('huidBoxCss')) return;
        const st = document.createElement('style');
        st.id = 'huidBoxCss';
        st.textContent = `
#huidModal .hb-box{background:#fff;width:94%;max-width:480px;max-height:90vh;overflow-y:auto;overflow-x:hidden;border-radius:12px;padding:16px;box-sizing:border-box;}
#huidModal .hb-top{display:flex;justify-content:space-between;align-items:center;gap:8px;margin-bottom:10px;}
#huidModal .hb-top b{color:#6c1122;font-size:1.05rem;}
#huidModal .hb-x{border:none;background:#eee;border-radius:8px;width:34px;height:34px;font-size:1.1rem;cursor:pointer;flex:none;}
#huidModal input.hb-in{width:100%;box-sizing:border-box;padding:11px;border:1px solid #cbd5e1;border-radius:8px;font-size:1rem;}
#huidModal .hb-chk{display:flex;align-items:center;gap:6px;font-size:0.85rem;color:#444;margin:8px 0;}
#huidModal .hb-list{border:1px solid #e2e8f0;border-radius:8px;max-height:45vh;overflow-y:auto;}
#huidModal .hb-row{padding:9px 10px;border-bottom:1px solid #f1f5f9;cursor:pointer;font-size:0.88rem;word-break:break-word;}
#huidModal .hb-row:last-child{border-bottom:none;}
#huidModal .hb-row:active,#huidModal .hb-row:hover{background:#fdf6f7;}
#huidModal .hb-tag{font-weight:800;}
#huidModal .hb-sm{color:#64748b;font-size:0.78rem;}
#huidModal .hb-ok{color:#2e7d32;font-weight:700;}
#huidModal .hb-no{color:#c62828;font-weight:700;}
#huidModal .hb-card{background:#f8fafc;border:1px solid #e2e8f0;border-radius:8px;padding:10px;margin-bottom:10px;font-size:0.9rem;word-break:break-word;}
#huidModal .hb-huid{text-transform:uppercase;letter-spacing:3px;font-weight:700;text-align:center;font-size:1.2rem !important;}
#huidModal .hb-err{color:#c62828;font-size:0.8rem;margin-top:4px;min-height:1em;}
#huidModal .hb-btns{display:flex;gap:8px;margin-top:10px;flex-wrap:wrap;}
#huidModal .hb-btns button{flex:1;min-width:120px;padding:12px;border-radius:8px;font-weight:700;cursor:pointer;font-size:0.95rem;}
#huidModal .hb-save{background:#6c1122;color:#fff;border:none;}
#huidModal .hb-back{background:#fff;color:#334155;border:1px solid #cbd5e1;}
#huidModal .hb-ph{display:flex;align-items:center;gap:10px;flex-wrap:wrap;margin-bottom:10px;}
#huidModal .hb-ph img{width:72px;height:72px;object-fit:cover;border-radius:8px;border:2px solid #C5A059;cursor:pointer;flex:none;}
#huidModal .hb-ph .hb-pbtn{padding:9px 12px;border-radius:8px;border:1px solid #6c1122;background:#fff;color:#6c1122;font-weight:700;cursor:pointer;font-size:0.88rem;}
#huidModal .hb-ph-lbl{font-size:0.75rem;color:#64748b;text-align:center;}
#huidModal .hb-enh{display:flex;gap:6px;flex-wrap:wrap;margin:-2px 0 10px;}
#huidModal .hb-enh button{flex:1;min-width:110px;padding:8px 10px;border-radius:8px;border:1px solid #C5A059;background:#fff;color:#6c1122;font-weight:700;cursor:pointer;font-size:0.85rem;}
#huidModal .hb-enh button.on{background:#6c1122;color:#fff;border-color:#6c1122;}
#huidModal .hb-enh-n{font-size:0.75rem;color:#64748b;width:100%;}
#huidModal .hb-ai{border:1px dashed #C5A059;background:#fffbeb;border-radius:10px;padding:8px 10px;margin:0 0 10px;}
#huidModal .hb-ai-t{font-weight:800;color:#6c1122;font-size:0.88rem;margin-bottom:4px;}
#huidModal .hb-ai-row{display:flex;gap:8px;align-items:center;flex-wrap:wrap;}
#huidModal .hb-ai img{width:84px;height:84px;object-fit:contain;background:#fff;border-radius:8px;border:1px solid #eadfcd;cursor:pointer;}
#huidModal .hb-ai button{padding:8px 10px;border-radius:8px;border:1px solid #6c1122;background:#fff;color:#6c1122;font-weight:700;cursor:pointer;font-size:0.84rem;}
#huidModal .hb-ai button.pri{background:#6c1122;color:#fff;}
#huidModal .hb-ai-n{font-size:0.74rem;color:#64748b;margin-top:4px;}
#hbZoom{display:none;position:fixed;inset:0;background:rgba(0,0,0,0.85);z-index:2100;justify-content:center;align-items:center;padding:10px;box-sizing:border-box;}
#hbZoom img{max-width:100%;max-height:90vh;border-radius:8px;object-fit:contain;}
#huidModal .hb-empty{padding:14px;text-align:center;color:#64748b;font-size:0.85rem;}`;
        document.head.appendChild(st);
    }

    function shell() {
        let m = document.getElementById('huidModal');
        if (m) return m;
        css();
        m = document.createElement('div');
        m.id = 'huidModal';
        m.className = 'modal';
        m.innerHTML = '<div class="hb-box" id="hbBox"></div>' +
            '<input type="file" id="hbCam" accept="image/*" capture="environment" style="display:none;">' +
            '<input type="file" id="hbGal" accept="image/*" style="display:none;">' +
            '<input type="file" id="hbAiIn" accept="image/*" style="display:none;">';
        m.addEventListener('click', e => { if (e.target === m) closeHuidBox(); });
        document.body.appendChild(m);
        ['hbCam', 'hbGal'].forEach(id => document.getElementById(id).addEventListener('change', onPhotoPicked));
        document.getElementById('hbAiIn').addEventListener('change', onAiPicked);
        const z = document.createElement('div');
        z.id = 'hbZoom';
        z.innerHTML = '<img alt="Photo">';
        z.addEventListener('click', () => { z.style.display = 'none'; });
        document.body.appendChild(z);
        return m;
    }

    async function load(force) {
        if (ALL && !force) return ALL;
        ALL = (await getAllItems('inventory')) || [];
        return ALL;
    }

    function rowHtml(i) {
        const h = hasHuid(i) ? `<span class="hb-ok">HUID ${esc(i.huid)}</span>` : (isSilver(i) ? '<span class="hb-sm">Chaandi</span>' : '<span class="hb-no">No HUID</span>');
        const nm = i.name || i.category || '';
        return `<div class="hb-row" data-id="${esc(i.id)}"><span class="hb-tag">${esc(cleanBc(i.barcode))}</span>${hasPhoto(i) ? ' 📷' : ''} - ${esc(nm)}<br><span class="hb-sm">${esc(i.purity || '')} | ${wtOf(i).toFixed(3)} g</span> &nbsp; ${h}</div>`;
    }

    function renderSearch() {
        const box = document.getElementById('hbBox');
        box.innerHTML = `
<div class="hb-top"><b>🏷️ HUID bharo</b><button class="hb-x" onclick="closeHuidBox()">✕</button></div>
<input class="hb-in" id="hbQ" placeholder="Tag / barcode scan karo ya naam likho" autocomplete="off">
<label class="hb-chk"><input type="checkbox" id="hbMiss" ${onlyMissing ? 'checked' : ''}> Sirf bina HUID wale sone ke item (2 g se upar)</label>
<div class="hb-list" id="hbList"><div class="hb-empty">Load ho raha hai...</div></div>`;
        const q = document.getElementById('hbQ');
        q.addEventListener('input', renderList);
        q.addEventListener('keydown', e => { if (e.key === 'Enter') { const f = document.querySelector('#hbList .hb-row'); if (f) f.click(); } });
        document.getElementById('hbMiss').addEventListener('change', e => { onlyMissing = e.target.checked; renderList(); });
        document.getElementById('hbList').addEventListener('click', e => {
            const r = e.target.closest('.hb-row'); if (!r) return;
            const it = (ALL || []).find(x => String(x.id) === r.dataset.id);
            if (it) { NEW_PHOTO = ''; ORIG_PHOTO = null; NEW_RAW = ''; NEW_ENH = ''; USE_ENH = true; renderItem(it); }
        });
        load().then(renderList).catch(err => {
            document.getElementById('hbList').innerHTML = `<div class="hb-empty">Stock nahi khula: ${esc(err.message || err)}</div>`;
        });
        setTimeout(() => q.focus(), 50);
    }

    function renderList() {
        const list = document.getElementById('hbList');
        if (!list || !ALL) return;
        const t = String((document.getElementById('hbQ') || {}).value || '').trim().toUpperCase();
        let rows = ALL.filter(inStock);
        if (onlyMissing) rows = rows.filter(needsHuid);
        if (t) {
            rows = rows.filter(i => String(i.barcode || '').toUpperCase().includes(t) ||
                String(i.name || '').toUpperCase().includes(t) ||
                String(i.category || '').toUpperCase().includes(t) ||
                String(i.huid || '').toUpperCase().includes(t));
            // poora tag mile to wahi sabse upar
            rows.sort((a, b) => (cleanBc(b.barcode).toUpperCase() === t) - (cleanBc(a.barcode).toUpperCase() === t));
        } else if (!onlyMissing) {
            list.innerHTML = '<div class="hb-empty">Tag likho ya scan karo. Ya upar ka dabba tick karo.</div>';
            return;
        }
        const total = rows.length;
        rows = rows.slice(0, 40);
        list.innerHTML = rows.length ? rows.map(rowHtml).join('') + (total > 40 ? `<div class="hb-empty">${total} me se 40 dikhaye. Aur likh kar dhoondho.</div>` : '')
            : `<div class="hb-empty">${onlyMissing && !t ? 'Sab sone ke item me HUID bhara hai 👍' : 'Ye tag stock me nahi mila'}</div>`;
    }

    // Photo chhoti karo: Inventory jaisi (chaudai 720 px, JPEG 72%)
    function compressPhoto(src, maxW = 720, maxH = 1280, q = 0.72) {
        return new Promise((resolve, reject) => {
            const go = url => {
                const img = new Image();
                img.onerror = () => reject(new Error('ye photo nahi khuli'));
                img.onload = () => {
                    let w = img.width || 1, h = img.height || 1;
                    const r = Math.min(1, maxW / w, maxH / h);
                    w = Math.max(1, Math.round(w * r)); h = Math.max(1, Math.round(h * r));
                    const c = document.createElement('canvas');
                    c.width = w; c.height = h;
                    c.getContext('2d').drawImage(img, 0, 0, w, h);
                    resolve(c.toDataURL('image/jpeg', q));
                };
                img.src = url;
            };
            if (typeof src === 'string') return go(src);
            const rd = new FileReader();
            rd.onerror = () => reject(new Error('photo padh nahi paye'));
            rd.onload = () => go(rd.result);
            rd.readAsDataURL(src);
        });
    }

    // Crop screen (Girvi / Loan wala BJCrop). null = cancel / dobara photo.
    async function cropAndShrink(src) {
        let out = src;
        if (window.BJCrop && typeof window.BJCrop.open === 'function') {
            out = await window.BJCrop.open(src, { onRetake: () => { const inp = document.getElementById(LAST_INPUT); if (inp) inp.click(); } });
            if (!out) return null;
        }
        return compressPhoto(out);
    }

    // Nayi photo lagao aur phone me hi saaf karo (bina internet)
    async function setNewPhoto(raw, typed) {
        const item = CUR;
        NEW_RAW = raw; NEW_ENH = ''; NEW_BGW = false; USE_ENH = true; NEW_PHOTO = raw;
        if (typeof window.bjEnhancePhoto === 'function') {
            ENH_BUSY = true; renderItem(item, '', typed);
            let enh = '', bgw = false;
            try {
                const r = await window.bjEnhancePhoto(raw, { maxSide: 1280, quality: 0.8 });
                enh = await compressPhoto(r.dataUrl); bgw = !!r.bgWhite;
            } catch (e) { console.warn('[huid] photo saaf nahi hui', e); }
            ENH_BUSY = false;
            if (CUR !== item || NEW_RAW !== raw) return;   // beech me wapas / doosri photo
            NEW_ENH = enh; NEW_BGW = bgw;
            NEW_PHOTO = NEW_ENH || NEW_RAW;
            typed = (document.getElementById('hbH') || {}).value || typed;
        }
        if (CUR === item) renderItem(item, '', typed);
    }
    async function onPhotoPicked(e) {
        const f = e.target.files && e.target.files[0];
        e.target.value = '';
        if (!f || !CUR) return;
        LAST_INPUT = e.target.id;
        const typed = (document.getElementById('hbH') || {}).value || '';
        try {
            const out = await cropAndShrink(f);
            if (!out) return;               // cancel ya "Dobara lo"
            ORIG_PHOTO = f;
            await setNewPhoto(out, typed);
        } catch (err) {
            const el = document.getElementById('hbErr') || document.getElementById('hbPErr');
            if (el) el.textContent = 'Photo nahi lagi: ' + (err.message || err);
        }
    }

    // Gemini jaisi app se banayi photo: crop karke seedha save (grahak page par yahi dikhegi)
    async function onAiPicked(e) {
        const f = e.target.files && e.target.files[0];
        e.target.value = '';
        const item = CUR;
        if (!f || !item || !window.bjAiPhoto) return;
        LAST_INPUT = 'hbAiIn';
        const er = document.getElementById('hbAiErr');
        try {
            let out = f;
            if (window.BJCrop && typeof window.BJCrop.open === 'function') {
                out = await window.BJCrop.open(f, { onRetake: () => { const inp = document.getElementById('hbAiIn'); if (inp) inp.click(); } });
                if (!out) return;
            }
            if (er) { er.style.color = '#64748b'; er.textContent = 'AI photo save ho rahi hai...'; }
            const img = await compressPhoto(out, 1080, 1440, 0.82);
            const by = window.BJ_SALESMAN ? (window.BJ_SALESMAN.name || 'Salesman') : 'Malik';
            const patch = await window.bjAiPhoto.save(item.id, img, by);
            Object.assign(item, patch);
            const a = (ALL || []).find(x => String(x.id) === String(item.id)); if (a && a !== item) Object.assign(a, patch);
            AI_CACHE[String(item.id)] = img;
            if (CUR === item) renderItem(item, 'AI photo lag gayi. Shopping page par ab yahi dikhegi.', (document.getElementById('hbH') || {}).value);
        } catch (err) {
            const el = document.getElementById('hbAiErr');
            if (el) { el.style.color = ''; el.textContent = 'AI photo nahi lagi: ' + (err.message || err); }
        }
    }

    async function recrop() {
        if (!ORIG_PHOTO || !CUR) return;
        const typed = (document.getElementById('hbH') || {}).value || '';
        try {
            const out = await cropAndShrink(ORIG_PHOTO);
            if (!out) return;
            await setNewPhoto(out, typed);
        } catch (err) {
            const el = document.getElementById('hbPErr');
            if (el) el.textContent = 'Crop nahi hua: ' + (err.message || err);
        }
    }

    function zoom(src) {
        const z = document.getElementById('hbZoom');
        if (!z || !src) return;
        z.querySelector('img').src = src;
        z.style.display = 'flex';
    }

    function renderItem(i, okMsg, typedHuid) {
        CUR = i;
        const had = hasHuid(i);
        const huidLocked = had && !isOwner();
        const hadPh = hasPhoto(i);
        const photoLocked = hadPh && !isOwner();
        const box = document.getElementById('hbBox');
        const cur = photoOf(i);
        const huidVal = typedHuid !== undefined ? typedHuid : (had ? i.huid : '');
        box.innerHTML = `
<div class="hb-top"><b>🏷️ ${esc(cleanBc(i.barcode))}</b><button class="hb-x" onclick="closeHuidBox()">✕</button></div>
<div class="hb-card">
  <div><b>${esc(i.name || i.category || '')}</b> ${i.status === 'order_reserved' ? '<span class="hb-sm">(order me rakha)</span>' : ''}</div>
  <div class="hb-sm">${esc(i.category || '')} | ${esc(i.purity || '')} | Gross ${num(i.grossWt || i.weight).toFixed(3)} g | Net ${wtOf(i).toFixed(3)} g</div>
  <div style="margin-top:4px;">Abhi ka HUID: ${had ? `<span class="hb-ok">${esc(i.huid)}</span>` : '<span class="hb-no">nahi hai</span>'}</div>
  ${i.huidBy ? `<div class="hb-sm">HUID bhara: ${esc(i.huidBy)}${i.huidAt ? ' | ' + esc(new Date(i.huidAt).toLocaleString('en-IN')) : ''}</div>` : ''}
  ${i.photoBy ? `<div class="hb-sm">Photo daali: ${esc(i.photoBy)}${i.photoAt ? ' | ' + esc(new Date(i.photoAt).toLocaleString('en-IN')) : ''}</div>` : ''}
</div>
${okMsg ? `<div style="color:#2e7d32; font-weight:700; margin-bottom:8px;">✅ ${esc(okMsg)}</div>` : ''}
<div class="hb-ph">
  ${hadPh ? `<div><img id="hbCurImg" src="${esc(cur)}" alt="Photo"><div class="hb-ph-lbl">Abhi ki photo</div></div>` : ''}
  ${NEW_PHOTO ? `<div><img id="hbNewImg" src="${NEW_PHOTO}" alt="Nayi photo"><div class="hb-ph-lbl" style="color:#2e7d32;">${ENH_BUSY ? 'Saaf ho rahi hai...' : (NEW_ENH && USE_ENH ? '✨ Saaf photo' : 'Nayi photo')}</div></div>${ORIG_PHOTO ? '<button class="hb-pbtn" id="hbCropBtn">✂️ Crop</button>' : ''}` : ''}
  ${!NEW_PHOTO && hadPh && isOwner() && /^data:image/.test(cur) ? (i.photoEnhanced ? '<button class="hb-pbtn" id="hbOrigBtn">↩️ Asli photo wapas</button>' : '<button class="hb-pbtn" id="hbEnhBtn">✨ Saaf karo</button>') : ''}
  ${photoLocked ? '<div class="hb-sm" style="flex:1; min-width:140px;">Photo lagi hai. Badalni ho to malik se kaho.</div>'
            : `<div style="display:flex; gap:6px; flex-wrap:wrap;"><button class="hb-pbtn" id="hbCamBtn">📷 Camera</button><button class="hb-pbtn" id="hbGalBtn">🖼️ Gallery</button></div>`}
</div>
${NEW_ENH && !ENH_BUSY ? `<div class="hb-enh"><button id="hbUseEnh" class="${USE_ENH ? 'on' : ''}">✨ Saaf photo rakho</button><button id="hbUseRaw" class="${USE_ENH ? '' : 'on'}">Asli photo rakho</button><div class="hb-enh-n">${NEW_BGW ? 'Roshni, rang theek kiye aur peeche ka background safed kiya.' : 'Roshni aur rang theek kiye. Background bhara hua tha, use nahi chheda.'} Photo par dabake bada dekho.</div></div>` : ''}
${isOwner() && window.bjAiPhoto ? `<div class="hb-ai"><div class="hb-ai-t">🤖 Grahak ke liye AI photo</div><div class="hb-ai-row">${i.aiPhoto ? '<img id="hbAiImg" alt="AI photo">' : ''}<button class="pri" id="hbAiAdd">${i.aiPhoto ? '🔁 AI photo badlo' : '🤖 AI photo daalo'}</button>${i.aiPhoto ? '<button id="hbAiDel">🗑️ Hatao</button>' : ''}</div><div class="hb-ai-n">${i.aiPhoto ? 'Shopping page par asli ki jagah ye photo dikhti hai.' : 'Gemini me banayi photo yahan daalo. Shopping page par asli ki jagah wahi dikhegi.'}</div><div class="hb-err" id="hbAiErr"></div></div>` : ''}
<div class="hb-err" id="hbPErr"></div>
${huidLocked ? (okMsg ? '' : '<div class="hb-err" style="font-size:0.88rem;">Is item me HUID pehle se bhara hai. Badalna ho to malik se kaho.</div>')
            : `<input class="hb-in hb-huid" id="hbH" maxlength="6" placeholder="HUID (A1B2C3)" autocomplete="off" value="${esc(huidVal)}">`}
<div class="hb-err" id="hbErr"></div>
<div class="hb-btns">
  <button class="hb-back" onclick="huidBoxBack()">← Wapas</button>
  ${huidLocked && photoLocked ? '' : '<button class="hb-save" id="hbSave" onclick="huidBoxSave()">Save karo</button>'}
</div>`;
        const ci = document.getElementById('hbCurImg'); if (ci) ci.onclick = () => zoom(ci.src);
        const ni = document.getElementById('hbNewImg'); if (ni) ni.onclick = () => zoom(ni.src);
        const cb = document.getElementById('hbCamBtn'); if (cb) cb.onclick = () => document.getElementById('hbCam').click();
        const gb = document.getElementById('hbGalBtn'); if (gb) gb.onclick = () => document.getElementById('hbGal').click();
        const kb = document.getElementById('hbCropBtn'); if (kb) kb.onclick = recrop;
        const aa = document.getElementById('hbAiAdd'); if (aa) aa.onclick = () => document.getElementById('hbAiIn').click();
        const ai = document.getElementById('hbAiImg');
        if (ai) {
            ai.onclick = () => { if (ai.src) zoom(ai.src); };
            const k = String(i.id);
            if (AI_CACHE[k]) ai.src = AI_CACHE[k];
            else window.bjAiPhoto.load(i).then(u => { AI_CACHE[k] = u; if (u && document.getElementById('hbAiImg') === ai) ai.src = u; });
        }
        const ad = document.getElementById('hbAiDel'); if (ad) ad.onclick = async () => {
            if (!confirm('AI photo hatayein? Shopping page par fir asli photo dikhegi.')) return;
            try {
                const patch = await window.bjAiPhoto.remove(i.id);
                Object.assign(i, patch); delete AI_CACHE[String(i.id)];
                if (CUR === i) renderItem(i, 'AI photo hata di', typedNow());
            } catch (err) { const el = document.getElementById('hbAiErr'); if (el) el.textContent = 'Nahi hata: ' + (err.message || err); }
        };
        const typedNow = () => (document.getElementById('hbH') || {}).value || '';
        const ue = document.getElementById('hbUseEnh'); if (ue) ue.onclick = () => { USE_ENH = true; NEW_PHOTO = NEW_ENH; renderItem(CUR, '', typedNow()); };
        const ur = document.getElementById('hbUseRaw'); if (ur) ur.onclick = () => { USE_ENH = false; NEW_PHOTO = NEW_RAW; renderItem(CUR, '', typedNow()); };
        const eb = document.getElementById('hbEnhBtn'); if (eb) eb.onclick = () => { ORIG_PHOTO = null; setNewPhoto(cur, typedNow()); };
        const ob = document.getElementById('hbOrigBtn'); if (ob) ob.onclick = async () => {
            const orig = window.bjPhotoOrig ? await window.bjPhotoOrig.load(i) : '';
            if (!orig) { const pe = document.getElementById('hbPErr'); if (pe) pe.textContent = 'Asli photo nahi mili'; return; }
            ORIG_PHOTO = null; NEW_RAW = orig; NEW_ENH = ''; USE_ENH = false; NEW_PHOTO = orig; renderItem(CUR, '', typedNow());
        };
        const h = document.getElementById('hbH');
        if (h) {
            h.addEventListener('input', () => {
                const v = h.value.toUpperCase().replace(/[^A-Z0-9]/g, '').slice(0, 6);
                if (v !== h.value) h.value = v;
                document.getElementById('hbErr').textContent = '';
            });
            h.addEventListener('keydown', e => { if (e.key === 'Enter') huidBoxSave(); });
            if (!NEW_PHOTO && !okMsg) setTimeout(() => h.focus(), 50);
        }
    }

    async function save() {
        if (!CUR) return;
        const h = document.getElementById('hbH');
        const err = document.getElementById('hbErr');
        const btn = document.getElementById('hbSave');
        const v = String(h ? h.value : '').toUpperCase().trim();
        if (v && !/^[A-Z0-9]{6}$/.test(v)) { err.textContent = 'HUID 6 akshar/ank ka hota hai (jaise A1B2C3)'; return; }
        if (!v && !NEW_PHOTO) { err.textContent = hasHuid(CUR) ? 'Kuch naya nahi bhara' : 'HUID bharo ya photo lagao'; return; }
        if (btn) { btn.disabled = true; btn.textContent = 'Save ho raha hai...'; }
        try {
            await load(true);   // taaza stock, taaki dusre ka bhara HUID / photo bhi dikhe
            const fresh = ALL.find(x => String(x.id) === String(CUR.id));
            if (!fresh) throw new Error('Ye item stock me nahi mila');
            const owner = isOwner();
            const wantHuid = !!v && String(fresh.huid || '').toUpperCase() !== v && (owner || !hasHuid(fresh));
            const wantPhoto = !!NEW_PHOTO && (owner || !hasPhoto(fresh));
            if (!wantHuid && !wantPhoto) {
                const typed = v;
                renderItem(fresh, '', typed);
                const e2 = document.getElementById('hbErr');
                if (e2) e2.textContent = (v && String(fresh.huid || '').toUpperCase() === v) ? 'Yahi HUID pehle se bhara hai' : 'Ye item kisi ne abhi bhar diya hai. Badalna ho to malik se kaho.';
                return;
            }
            if (wantHuid) {
                const myBc = cleanBc(fresh.barcode).toUpperCase();
                const dup = ALL.find(x => String(x.id) !== String(fresh.id) && String(x.huid || '').trim().toUpperCase() === v && cleanBc(x.barcode).toUpperCase() !== myBc);
                if (dup) { err.textContent = `Ye HUID pehle se tag ${cleanBc(dup.barcode)} par laga hai (${dup.status === 'sold' ? 'bik chuka' : 'stock'}). Dobara check karo.`; return; }
            }
            const by = window.BJ_SALESMAN ? (window.BJ_SALESMAN.name || 'Salesman') : 'Malik';
            const now = new Date().toISOString();
            const patch = {};
            if (wantHuid) {
                Object.assign(patch, { huid: v, huidBy: by, huidAt: now });
                if (hasHuid(fresh)) patch.huidOld = fresh.huid;
            }
            if (wantPhoto) {
                Object.assign(patch, { image: NEW_PHOTO, imageUrl: NEW_PHOTO, photoBy: by, photoAt: now });
                const enh = !!(NEW_ENH && USE_ENH && NEW_PHOTO === NEW_ENH);
                patch.photoEnhanced = enh;
                if (enh && window.bjPhotoOrig) Object.assign(patch, await window.bjPhotoOrig.save(fresh.id, NEW_RAW));
            }
            await updateItem('inventory', String(fresh.id), patch);
            Object.assign(fresh, patch);
            NEW_PHOTO = ''; ORIG_PHOTO = null; NEW_RAW = ''; NEW_ENH = ''; USE_ENH = true;
            if (wantHuid) {
                // kaunse item ko sale form me khola hai, usme bhi dikhe
                const hf = document.getElementById('itemHuid'), idf = document.getElementById('itemId');
                if (hf && idf && String(idf.value) === String(fresh.id)) hf.value = v;
                if (window.currentSelectedItem && String(window.currentSelectedItem.id) === String(fresh.id)) window.currentSelectedItem.huid = v;
            }
            const msg = wantHuid && wantPhoto ? `HUID ${v} aur photo save ho gaye` : (wantHuid ? 'HUID save ho gaya: ' + v : 'Photo save ho gayi');
            renderItem(fresh, msg);
        } catch (e) {
            const e2 = document.getElementById('hbErr');
            if (e2) e2.textContent = 'Save nahi hua: ' + (e.message || e);
        } finally {
            const b = document.getElementById('hbSave');
            if (b) { b.disabled = false; b.textContent = 'Save karo'; }
        }
    }

    function openHuidBox() {
        shell();
        CUR = null; NEW_PHOTO = ''; ORIG_PHOTO = null; NEW_RAW = ''; NEW_ENH = '';
        renderSearch();
        if (typeof openModal === 'function') openModal('huidModal'); else document.getElementById('huidModal').style.display = 'flex';
    }
    function closeHuidBox() {
        if (typeof closeModal === 'function') closeModal('huidModal'); else { const m = document.getElementById('huidModal'); if (m) m.style.display = 'none'; }
    }

    window.openHuidBox = openHuidBox;
    window.closeHuidBox = closeHuidBox;
    window.huidBoxBack = () => { CUR = null; NEW_PHOTO = ''; ORIG_PHOTO = null; NEW_RAW = ''; NEW_ENH = ''; renderSearch(); };
    window.huidBoxSave = save;
})();
