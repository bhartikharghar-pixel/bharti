// photo-box.js — Sale app ka "📸 Photo" tab: stock ke gehnon ki photo ka saara kaam ek jagah.
// - Photo daalo / Badlo / Hatao (wahi image / imageUrl jo Inventory aur HUID box me dikhti hai)
// - Model photo: Gemini ki ek photo (ek taraf model, doosri taraf gehna) beech se kaat kar do photo,
//   Ulta karo, Hatao (photo-enhance.js ka bjSplitPhoto / bjAiPhoto)
// Niyam HUID box jaisa: salesman sirf khaali gehne me photo daal sakta hai; badalna, hatana aur model photo sirf malik.
// Grahak shopping page apne-aap badal jata hai (db.js ka updateItem catalog bhi theek karta hai).
(function () {
    'use strict';
    const PAGE = 60;
    let ALL = null, FILTER = 'all', Q = '', SHOW = PAGE;
    let PEND = null;          // { id, parts:[model, gehna] } model photo save se pehle
    let PICK = null;          // { id, kind:'photo'|'model' } kis gehne ke liye photo chuni ja rahi hai
    const MODEL = {};         // id -> [model, gehna]

    const esc = s => String(s == null ? '' : s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
    const num = v => parseFloat(v) || 0;
    const isOwner = () => window.bjCanEditPhoto ? window.bjCanEditPhoto() : !window.BJ_SALESMAN;   // photo ka haq: malik, ya switch chalu ho to salesman
    const cleanBc = b => String(b || '').trim().replace(/-REM-[A-Za-z0-9]+$/i, '').replace(/-EXT-[A-Za-z0-9]+$/i, '');
    const wtOf = i => num(i.netWt !== undefined && i.netWt !== '' ? i.netWt : (i.grossWt || i.weight));
    // photo alag khaane me ho to list me chhoti jhalak; zoom par poori (bjInvPhoto)
    const photoOf = i => String(i.image || i.imageUrl || i.imageLink || i.photo || i.photoThumb || '');
    const hasPhoto = i => photoOf(i).trim() !== '' || !!i.photoRef;
    const inStock = i => (i.status === 'stock' || i.status === 'order_reserved') && !String(i.barcode || '').toUpperCase().startsWith('LOOSE');
    const by = () => window.BJ_SALESMAN ? (window.BJ_SALESMAN.name || 'Salesman') : 'Malik';

    function css() {
        if (document.getElementById('pbCss')) return;
        const s = document.createElement('style');
        s.id = 'pbCss';
        s.textContent = `
#photoModal{position:fixed;inset:0;background:rgba(0,0,0,.6);z-index:9000;display:none;align-items:flex-start;justify-content:center;overflow-y:auto;padding:10px 8px;box-sizing:border-box;}
#photoModal.on{display:flex;}
#photoModal *{box-sizing:border-box;}
#photoModal .pb-box{background:#fff;width:100%;max-width:640px;border-radius:14px;padding:12px;font-family:Poppins,Arial,sans-serif;min-width:0;overflow:hidden;}
#photoModal .pb-top{display:flex;align-items:center;justify-content:space-between;gap:8px;margin-bottom:8px;}
#photoModal .pb-top b{font-size:1.05rem;color:#6c1122;}
#photoModal .pb-x{border:none;background:#eee;border-radius:50%;width:36px;height:36px;font-size:1.1rem;cursor:pointer;flex:none;}
#photoModal .pb-q{width:100%;padding:10px 12px;border:1px solid #ccc;border-radius:10px;font-size:.95rem;margin-bottom:8px;}
#photoModal .pb-f{display:flex;gap:6px;flex-wrap:wrap;margin-bottom:8px;}
#photoModal .pb-f button{border:1px solid #6c1122;background:#fff;color:#6c1122;border-radius:16px;padding:6px 11px;font-weight:700;font-size:.8rem;cursor:pointer;}
#photoModal .pb-f button.on{background:#6c1122;color:#fff;}
#photoModal .pb-f button b{font-weight:400;opacity:.8;margin-left:3px;}
#photoModal .pb-row{display:flex;gap:10px;padding:10px 0;border-top:1px solid #eee;min-width:0;}
#photoModal .pb-th{width:64px;height:64px;flex:none;border-radius:8px;border:1px solid #eadfcd;background:#faf7f2;object-fit:contain;cursor:pointer;display:flex;align-items:center;justify-content:center;font-size:1.4rem;color:#bbb;}
#photoModal .pb-in{flex:1;min-width:0;}
#photoModal .pb-t{font-weight:700;font-size:.9rem;overflow:hidden;text-overflow:ellipsis;white-space:nowrap;}
#photoModal .pb-s{font-size:.76rem;color:#64748b;overflow:hidden;text-overflow:ellipsis;white-space:nowrap;}
#photoModal .pb-b{display:flex;gap:6px;flex-wrap:wrap;margin-top:6px;}
#photoModal .pb-b button{border:1px solid #6c1122;background:#fff;color:#6c1122;border-radius:8px;padding:6px 9px;font-weight:700;font-size:.78rem;cursor:pointer;}
#photoModal .pb-b button.pri{background:#6c1122;color:#fff;}
#photoModal .pb-b button.gold{border-color:#b45309;color:#b45309;}
#photoModal .pb-b button.del{border-color:#b91c1c;color:#b91c1c;}
#photoModal .pb-tag{display:inline-block;font-size:.68rem;font-weight:700;border-radius:8px;padding:1px 6px;margin-left:4px;background:#fef3c7;color:#92400e;}
#photoModal .pb-m{display:flex;gap:8px;margin-top:8px;flex-wrap:wrap;}
#photoModal .pb-m div{display:flex;flex-direction:column;align-items:center;font-size:.7rem;color:#6c1122;font-weight:700;gap:2px;}
#photoModal .pb-m img{width:88px;height:88px;object-fit:cover;border-radius:8px;border:1px solid #eadfcd;cursor:pointer;}
#photoModal .pb-msg{font-size:.78rem;margin-top:4px;}
#photoModal .pb-more{width:100%;padding:10px;border:1px dashed #6c1122;background:#fff;color:#6c1122;border-radius:10px;font-weight:700;margin-top:8px;cursor:pointer;}
#photoModal .pb-empty{text-align:center;color:#64748b;padding:24px 8px;}
#pbZoom{position:fixed;inset:0;background:rgba(0,0,0,.9);z-index:9500;display:none;align-items:center;justify-content:center;}
#pbZoom img{max-width:96vw;max-height:92vh;object-fit:contain;}`;
        document.head.appendChild(s);
    }

    function shell() {
        let m = document.getElementById('photoModal');
        if (m) return m;
        css();
        m = document.createElement('div');
        m.id = 'photoModal';
        m.innerHTML = `<div class="pb-box">
<div class="pb-top"><b>📸 Photo</b><button class="pb-x" id="pbX">✕</button></div>
<input class="pb-q" id="pbQ" placeholder="Tag, naam ya HUID se dhoondho" autocomplete="off">
<div class="pb-f" id="pbF"></div>
<div id="pbList"><div class="pb-empty">Load ho raha hai...</div></div>
</div><input type="file" id="pbIn" accept="image/*" style="display:none;">`;
        m.addEventListener('click', e => { if (e.target === m) closePhotoBox(); });
        document.body.appendChild(m);
        document.getElementById('pbX').onclick = closePhotoBox;
        document.getElementById('pbQ').addEventListener('input', e => { Q = e.target.value.trim().toUpperCase(); SHOW = PAGE; renderList(); });
        document.getElementById('pbIn').addEventListener('change', onPicked);
        document.getElementById('pbList').addEventListener('click', onListClick);
        const z = document.createElement('div');
        z.id = 'pbZoom'; z.innerHTML = '<img alt="Photo">';
        z.onclick = () => { z.style.display = 'none'; };
        document.body.appendChild(z);
        return m;
    }
    function zoom(src) { if (!src) return; const z = document.getElementById('pbZoom'); z.querySelector('img').src = src; z.style.display = 'flex'; }

    async function load(force) {
        if (ALL && !force) return ALL;
        ALL = ((await getAllItems('inventory')) || []).filter(inStock);
        ALL.sort((a, b) => cleanBc(a.barcode).localeCompare(cleanBc(b.barcode), undefined, { numeric: true }));
        return ALL;
    }

    const FILTERS = [['all', 'Sab'], ['has', 'Photo hai'], ['none', 'Photo nahi'], ['model', 'Model wali']];
    const passF = (i, f) => f === 'all' ? true : f === 'has' ? hasPhoto(i) : f === 'none' ? !hasPhoto(i) : !!i.aiPhoto;
    function renderFilters() {
        const box = document.getElementById('pbF');
        box.innerHTML = FILTERS.map(([k, l]) => `<button data-f="${k}" class="${k === FILTER ? 'on' : ''}">${l}<b>${(ALL || []).filter(i => passF(i, k)).length}</b></button>`).join('');
        box.querySelectorAll('button').forEach(b => b.onclick = () => { FILTER = b.dataset.f; SHOW = PAGE; renderFilters(); renderList(); });
    }
    function matches(i) {
        if (!passF(i, FILTER)) return false;
        if (!Q) return true;
        return [cleanBc(i.barcode), i.name, i.category, i.huid].some(v => String(v || '').toUpperCase().includes(Q));
    }

    function rowHtml(i) {
        const id = esc(i.id), ph = hasPhoto(i), own = isOwner();
        const pend = PEND && PEND.id === String(i.id) ? PEND.parts : null;
        let b = '';
        if (!ph) b += `<button class="pri" data-a="add" data-id="${id}">📷 Photo daalo</button>`;
        else if (own) b += `<button data-a="add" data-id="${id}">🔁 Badlo</button><button class="del" data-a="del" data-id="${id}">🗑️ Hatao</button>`;
        if (own && !pend) {
            b += i.aiPhoto
                ? `<button class="gold" data-a="madd" data-id="${id}">👩 Model photo badlo</button><button class="gold" data-a="mswap" data-id="${id}">🔁 Ulta karo</button><button class="del" data-a="mdel" data-id="${id}">🗑️ Model hatao</button>`
                : `<button class="gold" data-a="madd" data-id="${id}">👩 Model photo daalo</button>`;
        }
        let m = '';
        if (pend) {
            m = `<div class="pb-m"><div><img src="${pend[0]}" data-z="1" alt="">1. Pehle (model)</div><div><img src="${pend[1]}" data-z="1" alt="">2. Fir (gehna)</div></div>
<div class="pb-b"><button data-a="pswap" data-id="${id}">🔁 Ulta karo</button><button class="pri" data-a="pok" data-id="${id}">✅ Save karo</button><button data-a="pno" data-id="${id}">Cancel</button></div>
<div class="pb-msg" style="color:#64748b;">Model wali photo pehle honi chahiye. Ulti ho to "Ulta karo" dabao.</div>`;
        }
        return `<div class="pb-row" data-row="${id}">
${ph ? `<img class="pb-th" src="${esc(photoOf(i))}" data-z="1" data-id="${esc(i.id)}" loading="lazy" alt="">` : '<div class="pb-th">📷</div>'}
<div class="pb-in">
<div class="pb-t">${esc(cleanBc(i.barcode))} · ${esc(i.name || i.category || '')}${i.aiPhoto ? '<span class="pb-tag">👩 Model</span>' : ''}</div>
<div class="pb-s">${esc(i.purity || '')} | ${wtOf(i).toFixed(3)} g${i.huid ? ' | HUID ' + esc(i.huid) : ''}</div>
${b ? `<div class="pb-b">${b}</div>` : (ph ? '<div class="pb-s" style="margin-top:4px;">Photo lagi hai. Badalni ho to malik se kaho.</div>' : '')}
${m}<div class="pb-msg" id="pbMsg_${id}"></div>
</div></div>`;
    }
    function renderList() {
        const box = document.getElementById('pbList');
        if (!box || !ALL) return;
        const list = ALL.filter(matches);
        if (!list.length) { box.innerHTML = '<div class="pb-empty">Koi gehna nahi mila.</div>'; return; }
        box.innerHTML = list.slice(0, SHOW).map(rowHtml).join('') +
            (list.length > SHOW ? `<button class="pb-more" id="pbMore">Aur dikhao (${list.length - SHOW} baaki)</button>` : '');
        const mo = document.getElementById('pbMore'); if (mo) mo.onclick = () => { SHOW += PAGE; renderList(); };
    }
    function msg(id, text, bad) {
        const el = document.getElementById('pbMsg_' + id);
        if (el) { el.style.color = bad ? '#b91c1c' : '#2e7d32'; el.textContent = text; }
    }
    const item = id => (ALL || []).find(x => String(x.id) === String(id));
    async function patchItem(i, patch) {
        await updateItem('inventory', String(i.id), patch);
        Object.assign(i, patch);
    }
    function redraw(i, text, bad) { renderFilters(); renderList(); if (text) msg(i.id, text, bad); }

    async function onListClick(e) {
        const z = e.target.closest('[data-z]');
        if (z) {
            zoom(z.src);
            const zi = z.dataset.id && item(z.dataset.id);
            if (zi && zi.photoRef && window.bjInvPhoto) bjInvPhoto(zi).then(full => { const zz = document.getElementById('pbZoom'); if (full && zz && zz.style.display !== 'none') zz.querySelector('img').src = full; });
            return;
        }
        const b = e.target.closest('button[data-a]'); if (!b) return;
        const i = item(b.dataset.id); if (!i) return;
        const a = b.dataset.a;
        try {
            if (a === 'add') {
                if (hasPhoto(i) && !isOwner()) return;
                PICK = { id: String(i.id), kind: 'photo' }; document.getElementById('pbIn').click();
            } else if (a === 'del') {
                if (!isOwner() || !confirm(`${cleanBc(i.barcode)} ki photo hatayein?`)) return;
                await patchItem(i, { image: '', imageUrl: '', photoEnhanced: false, photoBy: by(), photoAt: new Date().toISOString() });
                redraw(i, 'Photo hata di');
            } else if (a === 'madd') {
                if (!isOwner()) return;
                PICK = { id: String(i.id), kind: 'model' }; document.getElementById('pbIn').click();
            } else if (a === 'mswap') {
                const p = MODEL[i.id] || await window.bjAiPhoto.load(i);
                if (p.length < 2) { msg(i.id, 'Doosri photo nahi mili', true); return; }
                msg(i.id, 'Save ho raha hai...');
                const patch = await window.bjAiPhoto.save(i.id, [p[1], p[0]], by());
                Object.assign(i, patch); MODEL[i.id] = [p[1], p[0]];
                redraw(i, 'Ulta kar diya. Ab pehle wo photo dikhegi jo pehle doosri thi.');
            } else if (a === 'mdel') {
                if (!confirm(`${cleanBc(i.barcode)} ki model wali photo hatayein? Shopping page par fir normal photo dikhegi.`)) return;
                const patch = await window.bjAiPhoto.remove(i.id);
                Object.assign(i, patch); delete MODEL[i.id];
                redraw(i, 'Model wali photo hata di');
            } else if (a === 'pswap') {
                if (PEND) PEND.parts = [PEND.parts[1], PEND.parts[0]]; renderList();
            } else if (a === 'pno') {
                PEND = null; renderList();
            } else if (a === 'pok') {
                if (!PEND || PEND.id !== String(i.id)) return;
                msg(i.id, 'Save ho raha hai...');
                const parts = PEND.parts;
                const patch = await window.bjAiPhoto.save(i.id, parts, by());
                Object.assign(i, patch); MODEL[i.id] = parts.slice(); PEND = null;
                redraw(i, 'Save ho gayi. Shopping page par pehle model, fir gehna dikhega.');
            }
        } catch (err) { if (window.bjFsFatal && window.bjFsFatal(err)) return; msg(i.id, 'Nahi hua: ' + (err.message || err), true); }
    }

    function shrink(src, maxW, maxH, q) {
        return new Promise((res, rej) => {
            const go = url => {
                const img = new Image();
                img.onerror = () => rej(new Error('ye photo nahi khuli'));
                img.onload = () => {
                    const r = Math.min(1, maxW / (img.width || 1), maxH / (img.height || 1));
                    const c = document.createElement('canvas');
                    c.width = Math.max(1, Math.round((img.width || 1) * r)); c.height = Math.max(1, Math.round((img.height || 1) * r));
                    c.getContext('2d').drawImage(img, 0, 0, c.width, c.height);
                    res(c.toDataURL('image/jpeg', q));
                };
                img.src = url;
            };
            if (typeof src === 'string') return go(src);
            const rd = new FileReader();
            rd.onerror = () => rej(new Error('photo padh nahi paye'));
            rd.onload = () => go(rd.result);
            rd.readAsDataURL(src);
        });
    }

    async function onPicked(e) {
        const f = e.target.files && e.target.files[0];
        e.target.value = '';
        const pk = PICK; PICK = null;
        if (!f || !pk) return;
        const i = item(pk.id); if (!i) return;
        try {
            if (pk.kind === 'model') {
                msg(i.id, 'Photo do hisso me kaat rahe hain...');
                const parts = await window.bjSplitPhoto(f, { maxSide: 1080, quality: 0.82 });
                PEND = { id: String(i.id), parts };
                renderList();
                const row = document.querySelector(`[data-row="${CSS.escape(String(i.id))}"]`); if (row && row.scrollIntoView) row.scrollIntoView({ block: 'nearest' });
                return;
            }
            let out = f;
            if (window.BJCrop && typeof window.BJCrop.open === 'function') {
                out = await window.BJCrop.open(f, { square: true, onRetake: () => { PICK = pk; document.getElementById('pbIn').click(); } });
                if (!out) return;
            }
            msg(i.id, 'Save ho raha hai...');
            const img = await shrink(out, 720, 1280, 0.72);
            const fresh = (await getItem('inventory', String(i.id))) || i;
            if (hasPhoto(fresh) && !isOwner()) { Object.assign(i, fresh); redraw(i, 'Is gehne me kisi ne abhi photo daal di. Badalni ho to malik se kaho.', true); return; }
            const had = hasPhoto(i);
            await patchItem(i, { image: img, imageUrl: img, photoEnhanced: false, photoBy: by(), photoAt: new Date().toISOString() });
            redraw(i, had ? 'Nayi photo lag gayi' : 'Photo lag gayi');
        } catch (err) { if (window.bjFsFatal && window.bjFsFatal(err)) return; msg(i.id, 'Photo nahi lagi: ' + (err.message || err), true); }
    }

    async function openPhotoBox() {
        const m = shell();
        m.classList.add('on');
        document.body.style.overflow = 'hidden';
        PEND = null; SHOW = PAGE;
        try {
            if (window.bjLoadSmPhoto) await window.bjLoadSmPhoto();
            await load(true);
            renderFilters(); renderList();
        } catch (err) {
            const perm = err && (err.code === 'permission-denied' || /permission/i.test(String(err.message || err)));
            const msg = !perm ? `Stock nahi khula (${esc(err && err.message || err)}). Net check karke dobara try karo.`
                : window.BJ_SALESMAN ? 'Stock nahi khula: is salesman login ko stock dekhne ki ijazat nahi mili. Malik Settings &rarr; Salesman me is salesman ko ek baar BAND phir CHALU karein.'
                : 'Stock nahi khula: Firebase ne ijazat nahi di (login purana ho gaya lagta hai). "Dobara try" dabao. Na chale to page refresh karo ya dobara login karo.';
            document.getElementById('pbList').innerHTML = `<div class="pb-empty">${msg}<br><button type="button" id="pbRetry" style="margin-top:10px;padding:9px 16px;border-radius:8px;border:none;background:#6c1122;color:#fff;font-weight:700;cursor:pointer;">Dobara try</button></div>`;
            const b = document.getElementById('pbRetry'); if (b) b.onclick = () => openPhotoBox();
        }
    }
    function closePhotoBox() {
        const m = document.getElementById('photoModal');
        if (m) m.classList.remove('on');
        document.body.style.overflow = '';
        PEND = null;
    }
    window.openPhotoBox = openPhotoBox;
    window.closePhotoBox = closePhotoBox;
})();
