// huid-box.js — Sales page par "🏷️ HUID": koi bhi stock tag dhoondh kar uska HUID bharo.
// Bill banane ki zaroorat nahi. Sirf inventory ka huid (+ huidBy, huidAt) badalta hai,
// wazan / pieces / status / stock kuch nahi chhuta.
// Salesman: sirf khali HUID bhar sakta hai. Pehle se bhara HUID sirf malik badal sakta hai.
(function () {
    'use strict';
    let ALL = null;           // inventory (ek baar padha)
    let CUR = null;           // chuna hua item
    let onlyMissing = false;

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
        m.innerHTML = '<div class="hb-box" id="hbBox"></div>';
        m.addEventListener('click', e => { if (e.target === m) closeHuidBox(); });
        document.body.appendChild(m);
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
        return `<div class="hb-row" data-id="${esc(i.id)}"><span class="hb-tag">${esc(cleanBc(i.barcode))}</span> - ${esc(nm)}<br><span class="hb-sm">${esc(i.purity || '')} | ${wtOf(i).toFixed(3)} g</span> &nbsp; ${h}</div>`;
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
            if (it) renderItem(it);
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

    function renderItem(i, okMsg) {
        CUR = i;
        const had = hasHuid(i);
        const locked = had && !isOwner();
        const box = document.getElementById('hbBox');
        box.innerHTML = `
<div class="hb-top"><b>🏷️ ${esc(cleanBc(i.barcode))}</b><button class="hb-x" onclick="closeHuidBox()">✕</button></div>
<div class="hb-card">
  <div><b>${esc(i.name || i.category || '')}</b> ${i.status === 'order_reserved' ? '<span class="hb-sm">(order me rakha)</span>' : ''}</div>
  <div class="hb-sm">${esc(i.category || '')} | ${esc(i.purity || '')} | Gross ${num(i.grossWt || i.weight).toFixed(3)} g | Net ${wtOf(i).toFixed(3)} g</div>
  <div style="margin-top:4px;">Abhi ka HUID: ${had ? `<span class="hb-ok">${esc(i.huid)}</span>` : '<span class="hb-no">nahi hai</span>'}</div>
  ${i.huidBy ? `<div class="hb-sm">Bhara: ${esc(i.huidBy)}${i.huidAt ? ' | ' + esc(new Date(i.huidAt).toLocaleString('en-IN')) : ''}</div>` : ''}
</div>
${okMsg ? `<div style="color:#2e7d32; font-weight:700; margin-bottom:8px;">✅ ${esc(okMsg)}</div>` : ''}
${locked ? (okMsg ? '' : '<div class="hb-err" style="font-size:0.88rem;">Is item me HUID pehle se bhara hai. Badalna ho to malik se kaho.</div>')
            : `<input class="hb-in hb-huid" id="hbH" maxlength="6" placeholder="A1B2C3" autocomplete="off" value="${esc(had ? i.huid : '')}">
<div class="hb-err" id="hbErr"></div>`}
<div class="hb-btns">
  <button class="hb-back" onclick="huidBoxBack()">← Wapas</button>
  ${locked ? '' : `<button class="hb-save" id="hbSave" onclick="huidBoxSave()">${had ? 'HUID badlo' : 'HUID save karo'}</button>`}
</div>`;
        const h = document.getElementById('hbH');
        if (h) {
            h.addEventListener('input', () => {
                const v = h.value.toUpperCase().replace(/[^A-Z0-9]/g, '').slice(0, 6);
                if (v !== h.value) h.value = v;
                document.getElementById('hbErr').textContent = '';
            });
            h.addEventListener('keydown', e => { if (e.key === 'Enter') huidBoxSave(); });
            setTimeout(() => h.focus(), 50);
        }
    }

    async function save() {
        if (!CUR) return;
        const h = document.getElementById('hbH');
        const err = document.getElementById('hbErr');
        const btn = document.getElementById('hbSave');
        const v = String(h ? h.value : '').toUpperCase().trim();
        if (!/^[A-Z0-9]{6}$/.test(v)) { err.textContent = 'HUID 6 akshar/ank ka hota hai (jaise A1B2C3)'; return; }
        if (btn) { btn.disabled = true; btn.textContent = 'Save ho raha hai...'; }
        try {
            await load(true);   // taaza stock, taaki dusre ka bhara HUID bhi dikhe
            const fresh = ALL.find(x => String(x.id) === String(CUR.id));
            if (!fresh) throw new Error('Ye item stock me nahi mila');
            if (hasHuid(fresh) && !isOwner()) { renderItem(fresh); return; }
            if (String(fresh.huid || '').toUpperCase() === v) { err.textContent = 'Yahi HUID pehle se bhara hai'; return; }
            const myBc = cleanBc(fresh.barcode).toUpperCase();
            const dup = ALL.find(x => String(x.id) !== String(fresh.id) && String(x.huid || '').trim().toUpperCase() === v && cleanBc(x.barcode).toUpperCase() !== myBc);
            if (dup) { err.textContent = `Ye HUID pehle se tag ${cleanBc(dup.barcode)} par laga hai (${dup.status === 'sold' ? 'bik chuka' : 'stock'}). Dobara check karo.`; return; }
            const by = window.BJ_SALESMAN ? (window.BJ_SALESMAN.name || 'Salesman') : 'Malik';
            const patch = { huid: v, huidBy: by, huidAt: new Date().toISOString() };
            if (hasHuid(fresh)) patch.huidOld = fresh.huid;
            await updateItem('inventory', String(fresh.id), patch);
            Object.assign(fresh, patch);
            // kaunse item ko sale form me khola hai, usme bhi dikhe
            const hf = document.getElementById('itemHuid'), idf = document.getElementById('itemId');
            if (hf && idf && String(idf.value) === String(fresh.id)) hf.value = v;
            if (window.currentSelectedItem && String(window.currentSelectedItem.id) === String(fresh.id)) window.currentSelectedItem.huid = v;
            CUR = fresh;
            renderItem(fresh, 'HUID save ho gaya: ' + v);
        } catch (e) {
            err.textContent = 'Save nahi hua: ' + (e.message || e);
        } finally {
            const b = document.getElementById('hbSave');
            if (b) { b.disabled = false; b.textContent = hasHuid(CUR || {}) ? 'HUID badlo' : 'HUID save karo'; }
        }
    }

    function openHuidBox() {
        shell();
        CUR = null;
        renderSearch();
        if (typeof openModal === 'function') openModal('huidModal'); else document.getElementById('huidModal').style.display = 'flex';
    }
    function closeHuidBox() {
        if (typeof closeModal === 'function') closeModal('huidModal'); else { const m = document.getElementById('huidModal'); if (m) m.style.display = 'none'; }
    }

    window.openHuidBox = openHuidBox;
    window.closeHuidBox = closeHuidBox;
    window.huidBoxBack = () => { CUR = null; renderSearch(); };
    window.huidBoxSave = save;
})();
