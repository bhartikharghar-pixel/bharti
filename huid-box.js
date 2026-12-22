// huid-box.js — Sales page par "🏷️ HUID": koi bhi stock tag dhoondh kar uska HUID bharo.
// Bill banane ki zaroorat nahi. Sirf inventory ka huid (+ huidBy, huidAt) badalta hai,
// wazan / pieces / status / stock kuch nahi chhuta.
// Salesman: sirf khali HUID bhar sakta hai. Pehle se bhara HUID sirf malik badal sakta hai.
// Photo bhi yahin (chunte hi crop screen, Girvi wala BJCrop): wahi stock item ki photo (image / imageUrl) jo Inventory me dikhti hai.
// Photo ka bhi wahi niyam: salesman sirf khaali item me photo daale, lagi hui sirf malik badle.
(function () {
    'use strict';
    let ALL = null;           // poora stock - SIRF jab "Sirf bina HUID wale" tick ho (baaki time kuch load nahi)
    const FOUND = new Map();  // tag dhoondhne par aaye item (id -> item)
    let RES = null;           // aakhri khoj { t, rows }
    let SEQ = 0, TIMER = null;
    let CUR = null;           // chuna hua item
    let onlyMissing = false;
    let NEW_PHOTO = '';       // abhi chuni hui nayi photo (save se pehle) = NEW_ENH ya NEW_RAW
    let NEW_RAW = '';         // crop ke baad asli
    const AI_CACHE = {};      // item id -> [model, gehna] (dobara padhna na pade)
    let AI_NEW = null;        // { id, parts:[model, gehna] } save se pehle
    let NEW_ENH = '';         // saaf ki hui (photo-enhance.js)
    let NEW_BGW = false;      // background safed hua?
    let USE_ENH = true;       // kaunsi rakhni hai
    let ENH_BUSY = false;
    let ORIG_PHOTO = null;    // asli chuni hui photo (dobara crop ke liye)
    let LAST_INPUT = 'hbGal'; // kis button se photo li (Dobara lo ke liye)

    const esc = s => String(s == null ? '' : s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
    const num = v => parseFloat(v) || 0;
    const isOwner = () => !window.BJ_SALESMAN;
    const canPhoto = () => window.bjCanEditPhoto ? window.bjCanEditPhoto() : isOwner();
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
    // photo alag khaane me ho to pehle chhoti jhalak, phir poori (bjInvPhoto)
    const photoOf = i => String(i.image || i.imageUrl || i.imageLink || i.photo || i.photoThumb || '');
    const hasPhoto = i => photoOf(i).trim() !== '' || !!i.photoRef;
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
#huidModal .hb-chk{display:flex;align-items:center;gap:8px;font-size:0.85rem;color:#444;margin:8px 0;justify-content:flex-start;text-align:left;cursor:pointer;}
#huidModal .hb-chk input{width:20px !important;height:20px;flex:none;margin:0;padding:0;}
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
#huidModal .hb-ai-p{display:flex;flex-direction:column;align-items:center;gap:2px;font-size:0.72rem;color:#6c1122;font-weight:700;}
#huidModal .hb-ai img{width:96px;height:96px;object-fit:cover;background:#fff;border-radius:8px;border:1px solid #eadfcd;cursor:pointer;}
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
    let LOADING = null;
    // Stock na khule to saaf wajah + "Dobara try" (pehle sirf angrezi error aata tha aur likhne se kuch nahi hota tha)
    function loadErrHtml(err) {
        const perm = err && (err.code === 'permission-denied' || /permission/i.test(String(err.message || err)));
        let msg;
        if (!perm) msg = `Stock nahi khula (${esc(err && err.message || err)}). Net check karke dobara try karo.`;
        else if (window.BJ_SALESMAN) msg = 'Stock nahi khula: is salesman login ko stock dekhne ki ijazat nahi mili. Malik Settings &rarr; Salesman me is salesman ko ek baar BAND phir CHALU karein.';
        else msg = 'Stock nahi khula: Firebase ne ijazat nahi di (login purana ho gaya lagta hai). "Dobara try" dabao. Na chale to page refresh karo ya dobara login karo.';
        return `<div class="hb-empty">${msg}<br><button type="button" id="hbRetry" style="margin-top:10px;padding:9px 16px;border-radius:8px;border:none;background:#6c1122;color:#fff;font-weight:700;cursor:pointer;">Dobara try</button></div>`;
    }
    // Poora stock: sirf "Sirf bina HUID wale" tick karne par
    function tryLoad() {
        if (LOADING) return LOADING;
        const l = document.getElementById('hbList');
        if (l && !ALL) l.innerHTML = '<div class="hb-empty">Poora stock load ho raha hai (isme thoda time lagta hai)...</div>';
        LOADING = load(!ALL).then(renderList).catch(err => {
            const box = document.getElementById('hbList'); if (!box) return;
            box.innerHTML = loadErrHtml(err);
            const b = document.getElementById('hbRetry'); if (b) b.onclick = () => tryLoad();
        }).finally(() => { LOADING = null; });
        return LOADING;
    }
    // Firebase se sirf likhe hue tag ka maal (poora stock nahi). Naya token wala dobara-try db.js se.
    const qGet = q => (typeof _bjAuthRetry === 'function' ? _bjAuthRetry(() => q.get()) : q.get());
    // Net dheema ho to server ka intezaar nahi: itne ms me jawab na aaye to phone me pada (cache) data
    const SLOW = {};
    const raceMs = (p, ms) => Promise.race([p, new Promise(r => setTimeout(() => r(SLOW), ms))]);
    async function qGetFast(q, ms = 3000) {
        const r = await raceMs(qGet(q).catch(() => SLOW), ms);
        if (r !== SLOW) return r;
        try { return await q.get({ source: 'cache' }); } catch (e) { return { docs: [] }; }
    }
    async function freshItem(id, ms = 3000) {
        const r = await raceMs(getItem('inventory', id).then(x => ({ x }), () => SLOW), ms);
        if (r !== SLOW) return r.x;   // server ne jawab diya (null = sach me nahi hai)
        try { const d = await db.collection('inventory').doc(String(id)).get({ source: 'cache' }); if (d.exists) return d.data(); } catch (e) {}
        return CUR ? Object.assign({}, CUR) : null;
    }
    // Peeche (background) chal rahi entry fail ho to batao
    function bgFail(what, bc, e) {
        const m = `⚠️ Tag ${bc}: ${what} save nahi hui (${(e && e.message) || e}). Item dobara khol kar lagao.`;
        console.warn('[huid-box]', m, e);
        if (typeof _bjPendPill === 'function') _bjPendPill(m, 'bad');
        setTimeout(() => alert(m), 50);   // patti baad me "pahunch gayi" se badal sakti hai, isliye alert bhi
    }
    const qVal = () => String((document.getElementById('hbQ') || {}).value || '').trim();
    async function searchTag(t) {
        const out = new Map();
        const add = snap => snap.docs.forEach(d => { const x = d.data() || {}; if (x.id == null) x.id = d.id; out.set(String(x.id), x); });
        const up = t.toUpperCase();
        const pre = [...new Set([t, up, up.replace(/\s+/g, ''), up.replace(/\s+/g, '-')])].filter(Boolean);
        const jobs = pre.map(v => qGet(db.collection('inventory').where('barcode', '>=', v).where('barcode', '<=', v + '\uf8ff').limit(30)).then(add));
        if (/^\d+$/.test(t)) jobs.push(qGet(db.collection('inventory').where('barcode', '==', Number(t))).then(add)); // number me save tag
        if (/^[A-Z0-9]{6}$/.test(up)) jobs.push(qGet(db.collection('inventory').where('huid', '==', up)).then(add)); // HUID se bhi
        await Promise.all(jobs);
        return [...out.values()];
    }
    async function runSearch(t, openIfOne) {
        const my = ++SEQ;
        const list = document.getElementById('hbList');
        if (list) list.innerHTML = '<div class="hb-empty">Dhoondh raha hai...</div>';
        try {
            const rows = await searchTag(t);
            if (my !== SEQ) return;
            rows.forEach(x => FOUND.set(String(x.id), x));
            RES = { t: t.toUpperCase(), rows };
            renderList();
            if (openIfOne) {
                const ex = rows.filter(inStock).filter(i => cleanBc(i.barcode).toUpperCase() === t.toUpperCase());
                if (ex.length === 1) renderItem(ex[0]);
            }
        } catch (err) {
            if (my !== SEQ || !list) return;
            list.innerHTML = loadErrHtml(err);
            const b = document.getElementById('hbRetry'); if (b) b.onclick = () => runSearch(t, openIfOne);
        }
    }
    function onType(enter) {
        clearTimeout(TIMER);
        const t = qVal();
        if (onlyMissing || t.length < 2) { renderList(); return; }
        if (enter) { runSearch(t, true); return; }
        TIMER = setTimeout(() => runSearch(t), 400);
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
        q.addEventListener('input', () => onType(false));
        q.addEventListener('keydown', e => {
            if (e.key !== 'Enter') return;
            e.preventDefault();
            if (onlyMissing) { const f = document.querySelector('#hbList .hb-row'); if (f) f.click(); return; }
            const t = qVal();
            if (RES && RES.t === t.toUpperCase()) { const f = document.querySelector('#hbList .hb-row'); if (f) f.click(); }
            else if (t.length >= 1) { clearTimeout(TIMER); runSearch(t, true); }
        });
        document.getElementById('hbMiss').addEventListener('change', e => { onlyMissing = e.target.checked; if (onlyMissing && !ALL) tryLoad(); else onType(false); });
        document.getElementById('hbList').addEventListener('click', e => {
            const r = e.target.closest('.hb-row'); if (!r) return;
            const it = FOUND.get(r.dataset.id) || (ALL || []).find(x => String(x.id) === r.dataset.id);
            if (it) { NEW_PHOTO = ''; ORIG_PHOTO = null; NEW_RAW = ''; NEW_ENH = ''; USE_ENH = false; AI_NEW = null; renderItem(it); }
        });
        if (onlyMissing) tryLoad(); else renderList();
        setTimeout(() => q.focus(), 50);
    }

    function renderList() {
        const list = document.getElementById('hbList');
        if (!list) return;
        const t = qVal().toUpperCase();
        let rows;
        if (onlyMissing) {
            if (!ALL) return;
            rows = ALL.filter(inStock).filter(needsHuid);
            if (t) rows = rows.filter(i => String(i.barcode || '').toUpperCase().includes(t) ||
                String(i.name || '').toUpperCase().includes(t) ||
                String(i.category || '').toUpperCase().includes(t) ||
                String(i.huid || '').toUpperCase().includes(t));
        } else {
            if (t.length < 2) { list.innerHTML = '<div class="hb-empty">Tag likho ya scan karo (kam se kam 2 akshar).</div>'; return; }
            if (!RES || RES.t !== t) return; // khoj chal rahi hai
            rows = RES.rows.filter(inStock);
        }
        // poora tag mile to wahi sabse upar
        rows.sort((a, b) => (cleanBc(b.barcode).toUpperCase() === t) - (cleanBc(a.barcode).toUpperCase() === t));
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
            out = await window.BJCrop.open(src, { square: true, onRetake: () => { const inp = document.getElementById(LAST_INPUT); if (inp) inp.click(); } });
            if (!out) return null;
        }
        return compressPhoto(out);
    }

    // Nayi photo lagao (saaf karne wala feature hata diya)
    async function setNewPhoto(raw, typed) {
        NEW_RAW = raw; NEW_ENH = ''; NEW_BGW = false; USE_ENH = false; NEW_PHOTO = raw;
        if (CUR) renderItem(CUR, '', typed);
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

    // Gemini wali ek photo (ek taraf model, doosri taraf gehna): beech se kaat kar do photo, save se pehle dikhao
    async function onAiPicked(e) {
        const f = e.target.files && e.target.files[0];
        e.target.value = '';
        const item = CUR;
        if (!f || !item || !window.bjSplitPhoto) return;
        const er = document.getElementById('hbAiErr');
        try {
            if (er) { er.style.color = '#64748b'; er.textContent = 'Photo do hisso me kaat rahe hain...'; }
            const parts = await window.bjSplitPhoto(f, { maxSide: 1080, quality: 0.82 });
            if (CUR !== item) return;
            AI_NEW = { id: String(item.id), parts };
            renderItem(item, '', (document.getElementById('hbH') || {}).value);
        } catch (err) {
            const el = document.getElementById('hbAiErr');
            if (el) { el.style.color = ''; el.textContent = 'Photo nahi kati: ' + (err.message || err); }
        }
    }
    async function aiSave(item, parts, msg) {
        const er = document.getElementById('hbAiErr');
        if (er) { er.style.color = '#64748b'; er.textContent = 'Save ho raha hai...'; }
        const by = window.BJ_SALESMAN ? (window.BJ_SALESMAN.name || 'Salesman') : 'Malik';
        const patch = await window.bjAiPhoto.save(item.id, parts, by);
        Object.assign(item, patch);
        const a = (ALL || []).find(x => String(x.id) === String(item.id)); if (a && a !== item) Object.assign(a, patch);
        const f = FOUND.get(String(item.id)); if (f && f !== item) Object.assign(f, patch);
        AI_CACHE[String(item.id)] = parts.slice();
        AI_NEW = null;
        if (CUR === item) renderItem(item, msg, (document.getElementById('hbH') || {}).value);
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

    function aiHtml(i) {
        const pend = AI_NEW && AI_NEW.id === String(i.id) ? AI_NEW.parts : null;
        const imgs = (pend ? [0, 1] : (i.aiPhoto ? [0, 1] : [])).map(n =>
            `<div class="hb-ai-p"><img id="hbAiImg${n}" alt=""><span>${n === 0 ? '1. Pehle (model)' : '2. Fir (gehna)'}</span></div>`).join('');
        let btns, note;
        if (pend) {
            btns = '<button id="hbAiSwap">🔁 Ulta karo</button><button class="pri" id="hbAiOk">✅ Save karo</button><button id="hbAiNo">Cancel</button>';
            note = 'Photo do hisso me kati. Model wali pehle honi chahiye, ulti ho to "Ulta karo" dabao.';
        } else if (i.aiPhoto) {
            btns = '<button id="hbAiSwap">🔁 Ulta karo</button><button id="hbAiAdd">📷 Nayi photo</button><button id="hbAiDel">🗑️ Hatao</button>';
            note = 'Shopping page par pehle model wali, fir slide karke gehne wali photo dikhti hai.';
        } else {
            btns = '<button class="pri" id="hbAiAdd">👩 Model wali photo daalo</button>';
            note = 'Gemini ki ek photo daalo jisme ek taraf model aur doosri taraf gehna ho. App use beech se kaat kar do photo bana dega.';
        }
        return `<div class="hb-ai"><div class="hb-ai-t">👩 Grahak ke liye model + gehna photo</div>${imgs ? `<div class="hb-ai-row">${imgs}</div>` : ''}<div class="hb-ai-row" style="margin-top:6px;">${btns}</div><div class="hb-ai-n">${note}</div><div class="hb-err" id="hbAiErr"></div></div>`;
    }
    function wireAi(i, typedNow) {
        const k = String(i.id);
        const pend = AI_NEW && AI_NEW.id === k ? AI_NEW.parts : null;
        const show = parts => [0, 1].forEach(n => { const el = document.getElementById('hbAiImg' + n); if (el && parts[n]) { el.src = parts[n]; el.onclick = () => zoom(el.src); } });
        if (pend) show(pend);
        else if (i.aiPhoto) {
            if (AI_CACHE[k]) show(AI_CACHE[k]);
            else window.bjAiPhoto.load(i).then(p => { AI_CACHE[k] = p; if (CUR === i) show(p); });
        }
        const on = (id, fn) => { const b = document.getElementById(id); if (b) b.onclick = fn; };
        const fail = err => { if (window.bjFsFatal && window.bjFsFatal(err)) return; const el = document.getElementById('hbAiErr'); if (el) { el.style.color = ''; el.textContent = 'Nahi hua: ' + (err.message || err); } };
        on('hbAiAdd', () => document.getElementById('hbAiIn').click());
        on('hbAiNo', () => { AI_NEW = null; renderItem(i, '', typedNow()); });
        on('hbAiOk', () => aiSave(i, pend, 'Photo save ho gayi. Shopping page par pehle model, fir gehna dikhega.').catch(fail));
        on('hbAiSwap', async () => {
            if (pend) { AI_NEW.parts = [pend[1], pend[0]]; renderItem(i, '', typedNow()); return; }
            const p = AI_CACHE[k] || await window.bjAiPhoto.load(i);
            if (p.length < 2) return fail(new Error('doosri photo nahi mili'));
            aiSave(i, [p[1], p[0]], 'Ulta kar diya').catch(fail);
        });
        on('hbAiDel', async () => {
            if (!confirm('Model wali photo hatayein? Shopping page par fir asli photo dikhegi.')) return;
            try {
                const patch = await window.bjAiPhoto.remove(i.id);
                Object.assign(i, patch); delete AI_CACHE[k];
                if (CUR === i) renderItem(i, 'Model wali photo hata di', typedNow());
            } catch (err) { fail(err); }
        });
    }

    function renderItem(i, okMsg, typedHuid) {
        CUR = i;
        const had = hasHuid(i);
        const huidLocked = had && !isOwner();
        const hadPh = hasPhoto(i);
        const photoLocked = hadPh && !canPhoto();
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
  ${NEW_PHOTO ? `<div><img id="hbNewImg" src="${NEW_PHOTO}" alt="Nayi photo"><div class="hb-ph-lbl" style="color:#2e7d32;">Nayi photo</div></div>${ORIG_PHOTO ? '<button class="hb-pbtn" id="hbCropBtn">✂️ Crop</button>' : ''}` : ''}
  ${photoLocked ? '<div class="hb-sm" style="flex:1; min-width:140px;">Photo lagi hai. Badalni ho to malik se kaho.</div>'
            : `<div style="display:flex; gap:6px; flex-wrap:wrap;"><button class="hb-pbtn" id="hbCamBtn">📷 Camera</button><button class="hb-pbtn" id="hbGalBtn">🖼️ Gallery</button></div>`}
</div>
${canPhoto() && window.bjAiPhoto ? aiHtml(i) : ''}
<div class="hb-err" id="hbPErr"></div>
${huidLocked ? (okMsg ? '' : '<div class="hb-err" style="font-size:0.88rem;">Is item me HUID pehle se bhara hai. Badalna ho to malik se kaho.</div>')
            : `<input class="hb-in hb-huid" id="hbH" maxlength="6" placeholder="HUID (A1B2C3)" autocomplete="off" value="${esc(huidVal)}">`}
<div class="hb-err" id="hbErr"></div>
<div class="hb-btns">
  <button class="hb-back" onclick="huidBoxBack()">← Wapas</button>
  ${huidLocked && photoLocked ? '' : '<button class="hb-save" id="hbSave" onclick="huidBoxSave()">Save karo</button>'}
</div>`;
        const ci = document.getElementById('hbCurImg'); if (ci) ci.onclick = () => zoom(ci.src);
        if (ci && i.photoRef && !i.image && !i.imageUrl && window.bjInvPhoto) bjInvPhoto(i).then(full => { if (full && CUR === i) ci.src = full; });
        const ni = document.getElementById('hbNewImg'); if (ni) ni.onclick = () => zoom(ni.src);
        const cb = document.getElementById('hbCamBtn'); if (cb) cb.onclick = () => document.getElementById('hbCam').click();
        const gb = document.getElementById('hbGalBtn'); if (gb) gb.onclick = () => document.getElementById('hbGal').click();
        const kb = document.getElementById('hbCropBtn'); if (kb) kb.onclick = recrop;
        const typedNow = () => (document.getElementById('hbH') || {}).value || '';
        wireAi(i, typedNow);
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
            // Sirf YAHI item taaza padho (poora stock nahi), taaki dusre ka bhara HUID / photo bhi dikhe.
            // Net dheema ho to 3 second baad phone ka data (pehle server ka intezaar me button atka rehta tha)
            // HUID ki duplicate jaanch bhi saath-saath shuru (dono ka intezaar ek saath, alag-alag nahi)
            const dupP = v ? Promise.all([...new Set([v, v.toLowerCase()])].map(hv => qGetFast(db.collection('inventory').where('huid', '==', hv), 2500))) : null;
            const fresh = await freshItem(String(CUR.id), 2500);
            if (!fresh) throw new Error('Ye item stock me nahi mila');
            if (fresh.id == null) fresh.id = CUR.id;
            FOUND.set(String(fresh.id), fresh);
            if (ALL) { const ix = ALL.findIndex(x => String(x.id) === String(fresh.id)); if (ix >= 0) ALL[ix] = fresh; }
            const owner = isOwner();
            const wantHuid = !!v && String(fresh.huid || '').toUpperCase() !== v && (owner || !hasHuid(fresh));
            const wantPhoto = !!NEW_PHOTO && (canPhoto() || !hasPhoto(fresh));
            if (!wantHuid && !wantPhoto) {
                const typed = v;
                renderItem(fresh, '', typed);
                const e2 = document.getElementById('hbErr');
                if (e2) e2.textContent = (v && String(fresh.huid || '').toUpperCase() === v) ? 'Yahi HUID pehle se bhara hai' : 'Ye item kisi ne abhi bhar diya hai. Badalna ho to malik se kaho.';
                return;
            }
            if (wantHuid) {
                const myBc = cleanBc(fresh.barcode).toUpperCase();
                // Same HUID kisi aur tag pe? Sirf us HUID wale item Firebase se (poora stock nahi)
                const hs = [];
                (await dupP).forEach(r => r.docs.forEach(d => hs.push(d.data() || {})));
                const dup = hs.find(x => String(x.id) !== String(fresh.id) && String(x.huid || '').trim().toUpperCase() === v && cleanBc(x.barcode).toUpperCase() !== myBc);
                if (dup) { err.textContent = `Ye HUID pehle se tag ${cleanBc(dup.barcode)} par laga hai (${dup.status === 'sold' ? 'bik chuka' : 'stock'}). Dobara check karo.`; return; }
            }
            const by = window.BJ_SALESMAN ? (window.BJ_SALESMAN.name || 'Salesman') : 'Malik';
            const now = new Date().toISOString();
            const id = String(fresh.id), bc = cleanBc(fresh.barcode);
            const shown = {};
            // 1) HUID: chhota record. Firebase phone me turant likh deta hai; server tak peeche jaata hai (upar patti batati hai)
            if (wantHuid) {
                const hp = { huid: v, huidBy: by, huidAt: now };
                if (hasHuid(fresh)) hp.huidOld = fresh.huid;
                Object.assign(shown, hp);
                updateItem('inventory', id, hp).catch(e => bgFail('HUID ' + v, bc, e));
            }
            // 2) Photo: bhaari (100-200 KB). Button iska intezaar nahi karta, peeche upload hoti hai
            if (wantPhoto) {
                const photo = NEW_PHOTO, raw = NEW_RAW;
                const enh = !!(NEW_ENH && USE_ENH && NEW_PHOTO === NEW_ENH);
                Object.assign(shown, { image: photo, imageUrl: photo, photoBy: by, photoAt: now });
                (async () => {
                    const pp = { image: photo, imageUrl: photo, photoBy: by, photoAt: now, photoEnhanced: enh };
                    if (enh && window.bjPhotoOrig) Object.assign(pp, await window.bjPhotoOrig.save(id, raw));
                    await updateItem('inventory', id, pp);
                })().catch(e => bgFail('photo', bc, e));
            }
            Object.assign(fresh, shown);
            NEW_PHOTO = ''; ORIG_PHOTO = null; NEW_RAW = ''; NEW_ENH = ''; USE_ENH = true;
            if (wantHuid) {
                // kaunse item ko sale form me khola hai, usme bhi dikhe
                const hf = document.getElementById('itemHuid'), idf = document.getElementById('itemId');
                if (hf && idf && String(idf.value) === String(fresh.id)) hf.value = v;
                if (window.currentSelectedItem && String(window.currentSelectedItem.id) === String(fresh.id)) window.currentSelectedItem.huid = v;
            }
            const msg = (wantHuid && wantPhoto ? `HUID ${v} aur photo save ho gaye` : (wantHuid ? 'HUID save ho gaya: ' + v : 'Photo save ho gayi')) +
                (wantPhoto ? ' (photo peeche se Firebase par ja rahi hai, agla item bhar sakte ho)' : '');
            renderItem(fresh, msg);
        } catch (e) {
            if (window.bjFsFatal && window.bjFsFatal(e)) return;
            const e2 = document.getElementById('hbErr');
            if (e2) e2.textContent = 'Save nahi hua: ' + (e.message || e);
        } finally {
            const b = document.getElementById('hbSave');
            if (b) { b.disabled = false; b.textContent = 'Save karo'; }
        }
    }

    function openHuidBox() {
        shell();
        CUR = null; NEW_PHOTO = ''; ORIG_PHOTO = null; NEW_RAW = ''; NEW_ENH = ''; AI_NEW = null;
        renderSearch();
        if (window.bjLoadSmPhoto) window.bjLoadSmPhoto();
        if (typeof openModal === 'function') openModal('huidModal'); else document.getElementById('huidModal').style.display = 'flex';
    }
    function closeHuidBox() {
        if (typeof closeModal === 'function') closeModal('huidModal'); else { const m = document.getElementById('huidModal'); if (m) m.style.display = 'none'; }
        try { document.dispatchEvent(new Event('huidbox-closed')); } catch (e) {} // HUID page ka hisaab taaza ho
    }

    window.openHuidBox = openHuidBox;
    window.closeHuidBox = closeHuidBox;
    window.huidBoxBack = () => { CUR = null; NEW_PHOTO = ''; ORIG_PHOTO = null; NEW_RAW = ''; NEW_ENH = ''; AI_NEW = null; renderSearch(); };
    window.huidBoxSave = save;
    // HUID page ka karat-wise hisaab: wahi stock (dobara Firebase read nahi) aur wahi niyam
    window.huidBoxStock = force => load(force);
    window.huidBoxRules = { isSilver, inStock, hasHuid, wtOf };
})();
