/* v109 (website): Chaandi ka product system - app (Bharti Pro v102-v105) jaisa.
 * Purchase aur Naya item me: pehle product (Payal, Bichhiya...), box chunna zaroori nahi.
 * Box na chuno to us product ka sabse kam maal wala box; naya product ho to ek baar box chuno.
 * Barcode app jaisa: LOOSE-<BOX>-<PRODUCT>-<PURITY>. "+ Naya box": naam + number + plastic.
 * Purane box jodo / Product-Box page / box ka naam badalna sirf app me. */
(function () {
    let prods = [], pbox = {}, tares = {}, loaded = false, sel = '';
    const st = {};                      // selectId -> { box, metal }
    const clean = s => String(s || '').replace(/[^a-zA-Z0-9]/g, '').toUpperCase();
    const esc = s => String(s || '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
    const num = v => parseFloat(v) || 0;
    const wt = i => num(i.netWt) > 0 ? num(i.netWt) : (num(i.weight) > 0 ? num(i.weight) : num(i.grossWt));
    const silverCats = () => (typeof silverCategories !== 'undefined' && Array.isArray(silverCategories)) ? silverCategories : [];
    const isLoose = i => i && i.status === 'stock' && String(i.barcode || '').toUpperCase().startsWith('LOOSE') && silverCats().includes(i.category);

    async function load() {
        if (loaded) return;
        try {
            prods = (await getSetting('silver_products')) || [];
            pbox = (await getSetting('product_box')) || {};
            tares = (await getSetting('box_tare')) || {};
        } catch (e) { console.warn('silver product load', e); }
        if (!Array.isArray(prods)) prods = [];
        loaded = true;
    }

    /** Is product ke box me se sabse kam kul maal wala (mix box ka poora maal gina jata hai); warna yaad rakha box */
    function boxFor(prod, inv) {
        const items = (inv || []).filter(isLoose);
        const mine = [...new Set(items.filter(i => i.product === prod).map(i => i.category))];
        if (mine.length) {
            const tot = c => items.filter(i => i.category === c).reduce((a, i) => a + wt(i), 0);
            return mine.sort((a, b) => tot(a) - tot(b))[0];
        }
        return (pbox[prod] && silverCats().includes(pbox[prod]) && !(window.BJCode && BJCode.isHidden('Silver', pbox[prod]))) ? pbox[prod] : '';
    }

    /** Box me is product ka loose item; box me koi product nahi to bina product wala purana item; doosre product ka box ho to null */
    function find(inv, cat, purity, prod) {
        const list = (inv || []).filter(i => i.status === 'stock' && String(i.barcode || '').toUpperCase().startsWith('LOOSE') && (i.category || '') === cat && i.purity === purity);
        const hit = list.find(i => i.product === prod);
        if (hit) return hit;
        if (list.some(i => i.product)) return null;
        return list.find(i => !i.product) || null;
    }

    function barcode(cat, prod, purity) { return `LOOSE-${clean(cat)}-${clean(prod)}-${clean(purity)}`; }

    async function remember(prod, cat) {
        if (!prod || !cat || pbox[prod]) return;
        pbox[prod] = cat;
        try { await updateItem('settings', { key: 'product_box', value: pbox }); } catch (e) { console.warn(e); }
    }

    async function newBox() {
        const name = (prompt('Naye box ka naam (jaise SBOX):', 'SBOX') || '').trim();
        if (!name) return '';
        const no = (prompt('Box number (jaise 5) - khaali chhod sakte ho:', '') || '').trim();
        const full = (name + (no ? ' ' + no : '')).trim();
        if (silverCats().some(c => String(c).toLowerCase() === full.toLowerCase())) { alert(`"${full}" naam ka box pehle se hai.`); return ''; }
        const tare = num(prompt('Plastic box ka wazan (g) - pata na ho to khaali chhodo:', '') || 0);
        silverCats().push(full);
        await updateItem('settings', { key: 'silver_categories', value: silverCats() });
        if (typeof categoryModes !== 'undefined') { categoryModes[full] = 'bulk'; await updateItem('settings', { key: 'category_modes', value: categoryModes }); }
        if (tare > 0) { tares[full] = tare; await updateItem('settings', { key: 'box_tare', value: tares }); }
        return full;
    }

    async function newProduct() {
        const p = (prompt('Naye product ka naam (jaise Payal):', '') || '').trim();
        if (!p) return '';
        const f = p.charAt(0).toUpperCase() + p.slice(1);
        if (!prods.some(x => String(x).toLowerCase() === f.toLowerCase())) {
            prods.push(f);
            await updateItem('settings', { key: 'silver_products', value: prods });
        }
        return prods.find(x => String(x).toLowerCase() === f.toLowerCase()) || f;
    }

    function pickBox(selectId, box, onChange) {
        const s = document.getElementById(selectId);
        if (!s || !box) return;
        if (![...s.options].some(o => o.value === box)) s.insertAdjacentHTML('beforeend', `<option value="${esc(box)}">${esc(box)}</option>`);
        s.value = box;
        if (typeof onChange === 'function') onChange();
    }

    function draw(selectId, inv, onChange) {
        const box = document.getElementById('bjSp_' + selectId);
        if (!box) return;
        const chips = prods.map(p => `<span class="bj-sp-chip" data-p="${esc(p)}" style="display:inline-block;margin:3px 4px 3px 0;padding:5px 11px;border-radius:999px;cursor:pointer;font-size:0.82rem;font-weight:600;${p === sel ? 'background:#475569;color:#fff;' : 'background:#f1f5f9;color:#334155;border:1px solid #cbd5e1;'}">${esc(p)}</span>`).join('');
        let hint = 'Product chuno: maal us product ke sabse kam maal wale box me jayega. Box neeche khud bhi chun sakte ho.';
        if (sel) {
            const s = document.getElementById(selectId);
            const b = s ? s.value : '';
            const auto = boxFor(sel, inv);
            hint = b && b !== 'MIX' && b !== 'Other'
                ? `<b>${esc(sel)}</b> → box <b>${esc(b)}</b>${b === auto ? ' (sabse kam maal wala)' : ''}`
                : `<b>${esc(sel)}</b> naya product hai: neeche ek baar box chuno, phir yaad rahega.`;
        }
        box.innerHTML = `<div style="font-size:0.78rem;color:#64748b;margin-bottom:2px;">🥈 Chaandi ka product</div>${chips}
            <span class="bj-sp-new" style="display:inline-block;margin:3px 6px 3px 0;color:#2563eb;cursor:pointer;font-size:0.82rem;font-weight:600;">+ Product</span>
            <span class="bj-sp-box" style="display:inline-block;margin:3px 0;color:#2563eb;cursor:pointer;font-size:0.82rem;font-weight:600;">+ Naya box</span>
            <div style="font-size:0.78rem;color:#475569;margin-top:3px;">${hint}</div>`;
        box.querySelectorAll('.bj-sp-chip').forEach(el => el.onclick = () => {
            const p = el.getAttribute('data-p');
            sel = (sel === p) ? '' : p;
            if (sel) pickBox(selectId, boxFor(sel, inv), onChange);
            draw(selectId, inv, onChange);
        });
        box.querySelector('.bj-sp-new').onclick = async () => { const p = await newProduct(); if (p) { sel = p; pickBox(selectId, boxFor(p, inv), onChange); draw(selectId, inv, onChange); } };
        box.querySelector('.bj-sp-box').onclick = async () => { const b = await newBox(); if (b) { pickBox(selectId, b, onChange); draw(selectId, inv, onChange); } };
    }

    /** Category select ke upar product ki patti; sirf Chaandi par dikhe */
    async function mount(selectId, metal, inv, onChange) {
        const s = document.getElementById(selectId);
        if (!s) return;
        let box = document.getElementById('bjSp_' + selectId);
        if (!box) {
            box = document.createElement('div');
            box.id = 'bjSp_' + selectId;
            box.style.cssText = 'margin:2px 0 8px;';
            const grp = s.closest('.form-group') || s.parentElement;
            grp.parentElement.insertBefore(box, grp);
            s.addEventListener('change', () => { if (box.style.display !== 'none') draw(selectId, st[selectId].inv, st[selectId].onChange); });
        }
        st[selectId] = { inv, onChange };
        if (metal !== 'Silver') { box.style.display = 'none'; sel = ''; return; }
        box.style.display = '';
        await load();
        draw(selectId, inv, onChange);
    }

    window.BJSilverProd = {
        mount, find, barcode, remember, boxFor,
        selected: () => sel,
        select: p => { sel = p || ''; },   // v113: kai line parchi se
        products: () => prods.slice(),
        clear: () => { sel = ''; Object.keys(st).forEach(k => { const b = document.getElementById('bjSp_' + k); if (b && b.style.display !== 'none') draw(k, st[k].inv, st[k].onChange); }); },
        logEntry: (date, g, n, f, pcs, by) => ({ k: Date.now().toString(36) + Math.floor(1000 + Math.random() * 9000), date, grossWt: g, netWt: n, fineWt: f, pieces: pcs, by })
    };
})();
