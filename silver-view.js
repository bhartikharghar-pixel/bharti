/* v111 (website): Stock → Silver me "Product se / Box se". Product ki line par aaj ka Shuru + Aaya − Bika = Abhi (gram),
 * line dabao to box, box dabao to us box ka maal (box filter). Hisaab app (SilverHisaab.kt) jaisa. Sirf dikhana, koi data nahi likhta. */
(function () {
    let view = 'Product', open = null, purchases = null, loading = false, dFrom = '', dTo = '';
    const num = v => parseFloat(v) || 0;
    const wt = i => num(i.netWt) > 0 ? num(i.netWt) : (num(i.weight) > 0 ? num(i.weight) : num(i.grossWt));
    const g3 = v => (Math.round(v * 1000) / 1000).toFixed(3);
    const esc = s => String(s || '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
    const OLD = '2000-01-01';
    const pad = n => String(n).padStart(2, '0');
    function day(v) {
        if (!v) return OLD;
        const s = String(v);
        if (/^\d{4}-\d{2}-\d{2}$/.test(s)) return s;
        const d = new Date(v.toDate ? v.toDate() : v);
        if (isNaN(d)) return OLD;
        return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
    }
    const nice = d => d.split('-').reverse().join('/');
    const isSilv = i => (typeof checkIsSilver === 'function') ? checkIsSilver(i) : String(i.metal || '') === 'Silver';
    const isLoose = i => isSilv(i) && String(i.barcode || '').toUpperCase().startsWith('LOOSE');
    const inStock = i => (i.status || 'stock') === 'stock';

    function compute(inv, sales, purs, from, to) {
        const items = inv.filter(isLoose);
        const byId = {}; items.forEach(i => { [i.id, i._docId].filter(Boolean).forEach(k => byId[String(k)] = i); });
        const ev = new Map(); const key = i => String(i.id || i._docId);
        const add = (i, e) => { const k = key(i); if (!ev.has(k)) ev.set(k, []); ev.get(k).push(e); };
        (sales || []).forEach(s => {
            if (s.isDeleted === true || s.status === 'deleted') return;
            const d = day(s.date), canc = s.status === 'cancelled';
            (s.items || []).forEach(x => {
                if (!x || x.isOldGold) return;
                const it = byId[String(x.id || '')]; if (!it) return;
                const w = wt(x), pcs = parseInt(x.sellQty) > 0 ? parseInt(x.sellQty) : 1;
                add(it, { d, v: -w, k: 'S', p: pcs });
                if (canc) add(it, { d: day(s.cancelledAt || s.date), v: w, k: 'S', p: -pcs });
            });
        });
        const purKeys = new Set();
        (purs || []).forEach(p => {
            if (p.isDeleted === true || p.status === 'cancelled' || p.status === 'deleted') return;
            const d = day(p.date);
            (p.itemDetails || []).forEach(x => {
                if (!x) return;
                if (x.logKey) purKeys.add(String(x.logKey));
                const it = byId[String(x.id || '')]; if (!it) return;
                add(it, { d, v: wt(x), k: 'A' });
            });
        });
        items.forEach(i => {
            (i.addLog || []).forEach(l => { if (l && !purKeys.has(String(l.k || ''))) add(i, { d: day(l.date), v: wt(l), k: 'A' }); });
            (i.adjustLog || []).forEach(l => { if (l) add(i, { d: day(l.date), v: num(l.after) - num(l.before), k: 'B' }); });
        });
        const cur = i => inStock(i) ? wt(i) : 0;
        const rem = i => cur(i) - (ev.get(key(i)) || []).reduce((a, e) => a + e.v, 0);
        const splits = items.filter(i => i.source === 'box_split');
        const sr = new Map(splits.map(t => [t, rem(t)]));
        splits.forEach(t => {
            const r = sr.get(t) || 0, d = day(t.addedDate);
            add(t, { d, v: r, k: 'B' });
            const src = items.filter(i => i !== t && i.source !== 'box_split' && i.category === t.category && i.purity === t.purity)
                .sort((a, b) => day(a.addedDate).localeCompare(day(b.addedDate)))[0];
            if (src) add(src, { d, v: -r, k: 'B' });
        });
        items.filter(i => i.source !== 'box_split').forEach(i => { const r = rem(i); if (Math.abs(r) > 0.0005) add(i, { d: day(i.addedDate), v: r, k: 'A' }); });

        const out = {};
        items.forEach(i => {
            const p = i.product || '';
            const o = out[p] || (out[p] = { product: p, open: 0, aaya: 0, bika: 0, pcs: 0, bad: 0, close: 0 });
            const e = ev.get(key(i)) || [], c = cur(i);
            o.open += c - e.filter(x => x.d >= from).reduce((a, x) => a + x.v, 0);
            o.close += c - e.filter(x => x.d > to).reduce((a, x) => a + x.v, 0);
            e.filter(x => x.d >= from && x.d <= to).forEach(x => {
                if (x.k === 'A') o.aaya += x.v; else if (x.k === 'S') { o.bika -= x.v; o.pcs += x.p; } else o.bad += x.v;
            });
        });
        return Object.values(out).filter(r => [r.open, r.close, r.aaya, r.bika].some(v => Math.abs(v) > 0.0005));
    }

    function boxesOf(inv, product) {
        const m = {};
        inv.filter(i => isLoose(i) && inStock(i) && wt(i) > 0.0005 && (i.product || '') === product)
            .forEach(i => { m[i.category] = (m[i.category] || 0) + wt(i); });
        return Object.entries(m).sort((a, b) => (parseInt((a[0].match(/(\d+)\s*$/) || [])[1]) || 99999) - (parseInt((b[0].match(/(\d+)\s*$/) || [])[1]) || 99999));
    }

    function ensurePanel() {
        let p = document.getElementById('bjSilverProdPanel');
        if (!p) {
            const mob = document.getElementById('invMobile');
            if (!mob) return null;
            p = document.createElement('div');
            p.id = 'bjSilverProdPanel';
            p.style.cssText = 'margin:8px 0;';
            mob.parentElement.insertBefore(p, mob);
        }
        return p;
    }

    function showList(show) {
        const mob = document.getElementById('invMobile');
        const tbl = document.querySelector('.table-container');
        if (mob) mob.style.display = show ? '' : 'none';
        if (tbl) tbl.style.display = show ? '' : 'none';
    }

    // 24 Dec: from / to = Inventory ki From / To date (khaali = aaj)
    function render(metalFilter, searchTerm, catType, from, to) {
        if (from !== undefined) { dFrom = from || ''; dTo = to || from || ''; }
        const p = ensurePanel(); if (!p) return;
        const active = metalFilter === 'SILVER' && !searchTerm && (!catType || catType === 'ALL');
        if (!active) { p.innerHTML = ''; p.style.display = 'none'; showList(true); return; }
        p.style.display = '';
        if (purchases === null && !loading) {
            loading = true;
            getAllItems('purchases').then(x => { purchases = x || []; }).catch(() => { purchases = []; }).finally(() => { loading = false; render(metalFilter, searchTerm, catType); });
        }
        const sw = ['Product', 'Box'].map(v => `<span data-v="${v}" class="bj-sv-sw" style="display:inline-block;padding:6px 14px;border-radius:999px;cursor:pointer;font-weight:600;font-size:.85rem;margin-right:6px;${v === view ? 'background:#475569;color:#fff;' : 'background:#f1f5f9;color:#334155;border:1px solid #cbd5e1;'}">${v} se</span>`).join('');
        if (view === 'Box') { p.innerHTML = sw; bind(p, metalFilter, searchTerm, catType); showList(true); return; }
        showList(false);
        const inv = (typeof allInventory !== 'undefined' ? allInventory : []) || [];
        const sales = (typeof allSalesData !== 'undefined' ? allSalesData : []) || [];
        const today = day(new Date().toISOString());
        const rows = compute(inv, sales, purchases || [], dFrom || today, dTo || today)
            .sort((a, b) => (a.product === '') - (b.product === '') || b.close - a.close);
        let html = sw + `<div style="font-size:.75rem;color:#64748b;margin:6px 0 4px;">Shuru + Aaya − Bika = ${dTo && dTo !== today ? 'Us din ka' : 'Abhi'} (${dFrom ? (dFrom === dTo ? nice(dFrom) : nice(dFrom) + ' se ' + nice(dTo)) : 'aaj'}, gram)${purchases === null ? ' · purchase load ho rahi hai…' : ''}</div>`;
        if (!rows.length) html += `<div style="padding:16px;color:#94a3b8;">Abhi chaandi ka loose maal product se nahi juda. App me "Purane box jodo" se jodo.</div>`;
        rows.forEach(r => {
            const name = r.product || 'Bina product';
            const bad = Math.abs(r.bad) > 0.0005 ? ` <span style="color:#2563eb;font-weight:700;">${r.bad > 0 ? '+' : '−'}${g3(Math.abs(r.bad))}</span>` : '';
            html += `<div class="bj-sv-row" data-p="${esc(r.product)}" style="background:#fff;border:1px solid #e2e8f0;border-radius:12px;padding:10px 12px;margin:6px 0;cursor:pointer;">
                <div style="display:flex;justify-content:space-between;align-items:center;gap:8px;">
                  <div style="font-weight:700;font-size:1rem;color:${r.product ? '#0f172a' : '#dc2626'};">${esc(name)}</div>
                  <div style="text-align:right;font-size:.85rem;">
                    <span style="color:#475569;">${g3(r.open)}</span> <span style="color:#16a34a;font-weight:700;">+${g3(r.aaya)}</span>
                    <span style="color:#dc2626;font-weight:700;">−${g3(r.bika)}</span>${bad}
                    <div style="font-weight:800;color:#64748b;font-size:1rem;">= ${g3(r.close)} g</div>
                    ${r.pcs ? `<div style="font-size:.72rem;color:#94a3b8;">${r.pcs} pc bika</div>` : ''}
                  </div>
                </div>`;
            if (open === r.product) {
                const bx = boxesOf(inv, r.product);
                html += `<div style="margin-top:8px;border-top:1px dashed #e2e8f0;padding-top:6px;">` +
                    (bx.length ? bx.map(([c, w]) => `<div class="bj-sv-box" data-c="${esc(c)}" style="display:flex;justify-content:space-between;padding:6px 2px;color:#334155;"><span>${esc(c)}</span><b>${g3(w)} g</b></div>`).join('')
                        : `<div style="color:#94a3b8;font-size:.85rem;">Abhi kisi box me maal nahi</div>`) + `</div>`;
            }
            html += `</div>`;
        });
        p.innerHTML = html;
        bind(p, metalFilter, searchTerm, catType);
    }

    function bind(p, mf, st, ct) {
        p.querySelectorAll('.bj-sv-sw').forEach(el => el.onclick = () => { view = el.getAttribute('data-v'); render(mf, st, ct); });
        p.querySelectorAll('.bj-sv-row').forEach(el => el.onclick = () => { const v = el.getAttribute('data-p'); open = open === v ? null : v; render(mf, st, ct); });
        p.querySelectorAll('.bj-sv-box').forEach(el => el.onclick = (e) => {
            e.stopPropagation();
            const c = el.getAttribute('data-c');
            const sel = document.getElementById('filterCategory');
            if (sel) {
                if (![...sel.options].some(o => o.value === c)) sel.insertAdjacentHTML('beforeend', `<option value="${esc(c)}">${esc(c)}</option>`);
                sel.value = c;
                if (typeof applyFilters === 'function') applyFilters();
            }
        });
    }

    window.BJSilverView = { render, compute };
})();
