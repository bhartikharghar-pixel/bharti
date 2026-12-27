/* 27 Dec (malik): Purchase form me hi "+ Item add karo" (Sale jaisa). Ek parchi, kai item; purana "Kai line" page hata.
 * Upar vyapari / tareekh / bhav ek baar; item list me; paisa, chhoot, parchi ka fine / total poori parchi par.
 * Save: har item purane savePurchase() se hi (form bhar kar), sab par ek parchiId (window.__bjParchiTag).
 * Ek hi item ho aur kuch khaas na ho to seedha savePurchase(), jaisa pehle. */
(function () {
    const $ = id => document.getElementById(id);
    const num = v => parseFloat(v) || 0;
    const r2 = v => Math.round(v * 100) / 100, r3 = v => Math.round(v * 1000) / 1000;
    const esc = s => String(s || '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
    const rs = v => '₹' + Math.round(v).toLocaleString('en-IN');
    let items = [], at = -1, frozen = null, saving = false; // at: ✏️ wale item ki jagah

    const editing = () => !!($('editPurchaseId') && $('editPurchaseId').value);
    const unfixed = () => $('purchaseType').value === 'Unfixed';
    const noStock = () => !!($('bjNoStock') && $('bjNoStock').checked);

    /** total ko hisse ke hisaab se baanto; bacha farak aakhri me, jod hamesha barabar */
    function split(total, w, r) {
        const s = w.reduce((a, b) => a + b, 0);
        if (s <= 0) return w.map((_, i) => i === 0 ? total : 0);
        const p = w.slice(0, -1).map(x => r(total * x / s));
        return p.concat([r3(total - p.reduce((a, b) => a + b, 0))]);
    }
    /** Paisa pehle item se bharte jao (har item ka baaki saaf rahe); zyada diya ho to aakhri item par */
    function pour(total, room) {
        let left = total;
        const out = room.map(x => { const t = r2(Math.max(0, Math.min(left, x))); left = r2(left - t); return t; });
        if (left > 0) out[out.length - 1] = r2(out[out.length - 1] + left);
        return out;
    }
    function plan(list, h) {
        const sysFine = list.map(i => i.fine), kulFine = sysFine.reduce((a, b) => a + b, 0);
        const fine = h.slipFine > 0 ? split(h.slipFine, sysFine, r3) : sysFine;
        const sub = list.map((i, k) => h.unfixed ? 0 : Math.round(fine[k] * h.rate + i.making + i.other));
        const gstT = !h.unfixed && h.gstOn ? Math.round(sub.reduce((a, b) => a + b, 0) * h.gstPct / 100) : 0;
        const gst = gstT > 0 ? split(gstT, sub, Math.round) : sub.map(() => 0);
        const sys = sub.map((s, k) => s + gst[k]);
        const slip = h.unfixed ? 0 : Math.round(h.slipAmt);
        const bill = slip > 0 ? split(slip, sys, Math.round) : sys;
        let disc, cash, bank;
        if (h.unfixed) { const f = v => list.map((_, k) => k === 0 ? v : 0); disc = f(0); cash = f(h.cash); bank = f(h.bank); }
        else {
            disc = pour(Math.round(h.disc), bill); cash = pour(h.cash, bill.map((b, k) => b - disc[k])); bank = pour(h.bank, bill.map((b, k) => b - disc[k] - cash[k]));
        }
        return { kulFine, rows: list.map((_, k) => ({ fine: fine[k], gst: gst[k], sys: sys[k], bill: bill[k], disc: disc[k], cash: cash[k], bank: bank[k] })) };
    }

    const HEAD = ['merchantSelect', 'purchaseDate', 'purchaseType', 'billNoInput', 'metalRate', 'purchaseGstPct', 'merchantSlipAmt', 'merchantSlipFineWt', 'billPaidCash', 'billPaidBank', 'billDiscount'];
    function readHead() {
        const raw = {}; HEAD.forEach(k => { raw[k] = $(k).value; });
        const un = unfixed(), pos = k => Math.max(0, num(raw[k]));
        return { raw, unfixed: un, base: rateBase, rate: rateTo100(num(raw.metalRate)), gstOn: !un && $('applyGstCheck').checked, gstPct: num(raw.purchaseGstPct),
            slipFine: pos('merchantSlipFineWt'), slipAmt: un ? 0 : pos('merchantSlipAmt'), cash: pos('billPaidCash'), bank: pos('billPaidBank'), disc: un ? 0 : pos('billDiscount') };
    }
    function writeHead(h) {
        HEAD.forEach(k => { $(k).value = h.raw[k]; });
        $('applyGstCheck').checked = h.gstOn; rateBase = h.base;
        syncMerchantSearch(); toggleTypeUI();
    }
    function readItem() {
        const net = Math.max(0, num($('totalGrossWt').value) - num($('totalStoneWt').value)), w = num($('wastageVal').value), pct = $('wastageMode').value === 'pct';
        const vals = c => [...document.querySelectorAll(c)].map(e => e.value);
        return { metal: $('itemMetal').value, cat: $('itemCategory').value, mode: $('stockMode').value, sub: $('itemSubCat').value.trim(), mark: $('itemMark').value.trim(),
            pcs: parseInt($('itemPieces').value) || 1, pg: vals('.piece-gross'), ps: vals('.piece-stone'), purity: $('itemPurity').value, touch: $('purityTouchPct').value,
            gross: num($('totalGrossWt').value), stone: num($('totalStoneWt').value), net, fine: net * getEffectivePurityFactor($('itemPurity').value) + (pct ? net * w / 100 : w),
            wast: $('wastageVal').value, wastMode: $('wastageMode').value, photo: $('photoBase64').value,
            making: num($('totalMakingChg').value), other: num($('totalOtherChg').value), umk: num($('bjUnfixMaking').value),
            prod: $('itemMetal').value === 'Silver' && window.BJSilverProd ? BJSilverProd.selected() : '', saved: '' };
    }
    function setSel(id, v) {
        const s = $(id);
        if (v && ![...s.options].some(o => o.value === v)) s.insertAdjacentHTML('beforeend', `<option value="${esc(v)}">${esc(v)}</option>`);
        s.value = v;
    }
    function fill(i) {
        setSel('itemMetal', i.metal); populateCategoryDropdown(); populatePurityDropdowns();
        setSel('itemCategory', i.cat); handlePurchaseCategoryChange();
        if (window.BJSilverProd && i.metal === 'Silver') BJSilverProd.select(i.prod);
        $('itemSubCat').value = i.sub; $('itemMark').value = i.mark;
        setSel('itemPurity', i.purity); $('purityTouchPct').value = i.touch;
        $('wastageVal').value = i.wast; $('wastageMode').value = i.wastMode;
        $('itemPieces').value = i.pcs; generatePieceInputs();
        if (i.pg.length) {
            document.querySelectorAll('.piece-gross').forEach((e, k) => { e.value = i.pg[k] || ''; });
            document.querySelectorAll('.piece-stone').forEach((e, k) => { e.value = i.ps[k] || 0; });
            sumPieceWeights();
        } else { $('totalGrossWt').value = i.gross || ''; $('totalStoneWt').value = i.stone || 0; }
        $('totalMakingChg').value = i.making; $('totalOtherChg').value = i.other; $('bjUnfixMaking').value = i.umk || '';
        clearSelectedPhoto();
        if (i.photo) { $('photoBase64').value = i.photo; $('imgPreview').src = i.photo; $('photoPreviewBox').style.display = 'block'; }
        calcTotals();
    }
    /** Agla item: purity / touch / wastage wahi rahe, baaki khaali */
    function clearItem() {
        const keep = { purity: $('itemPurity').value, touch: $('purityTouchPct').value, wast: $('wastageVal').value, wastMode: $('wastageMode').value };
        fill(Object.assign({ metal: $('itemMetal').value, cat: 'MIX', sub: '', mark: '', pcs: 1, pg: [], ps: [], gross: 0, stone: 0, making: 0, other: 0, umk: 0, photo: '', prod: '' }, keep));
        if (window.BJSilverProd) BJSilverProd.clear();
    }
    function check(i) {
        if (i.gross <= 0) return 'Item ka wazan bharo';
        if (i.net <= 0) return 'Stone ka wazan gross se kam hona chahiye';
        if (i.mode !== 'bulk' && i.pcs > 1 && !noStock()) { const k = i.pg.findIndex(x => num(x) <= 0); if (k >= 0) return `Piece ${k + 1} ka wazan bharo`; }
        if (i.mode === 'bulk' && i.cat !== 'MIX' && !noStock() && (allInventoryData || []).some(x => x.category === i.cat && x.status === 'stock' && x.barcode && !/^(LOOSE|BL)/i.test(x.barcode)))
            return `${i.cat} me alag-alag tag wala maal hai, usme loose nahi jud sakta`;
        return '';
    }
    const started = i => !!(i.sub || i.mark || i.photo || i.making || i.other || i.umk || i.stone);
    const say = (m, t) => showToast(m, t || 'error');

    function add() {
        if (frozen || saving || editing()) return;
        const i = readItem(), e = check(i); if (e) return say(e);
        put(i); clearItem();
        say(`${items.length} item add ho gaye. Ab agla item bharo, ya Save dabao.`, 'success');
        const s = $('bjItemTitle'); if (s && s.scrollIntoView) s.scrollIntoView({ block: 'start', behavior: 'smooth' });
    }
    function put(i) { if (at >= 0) { items.splice(at, 0, i); at = -1; } else items.push(i); }
    function edit(k) {
        if (frozen || saving) return;
        if (readItem().gross > 0) return say('Pehle khula hua item add karo, phir ye badlo');
        const i = items.splice(k, 1)[0]; at = k; fill(i); // baaki list waisi hi; add karne par isi jagah wapas
        const s = $('bjItemTitle'); if (s && s.scrollIntoView) s.scrollIntoView({ block: 'start', behavior: 'smooth' });
    }
    function del(k) {
        if (frozen || saving || !confirm(`Item ${k + 1} list se hata dein?`)) return;
        items.splice(k, 1); if (at > k) at--; calcTotals();
    }

    /** calcTotals ke aakhir me: list + poori parchi ka jod */
    function paint() {
        const box = $('bjItemBox'); if (!box || saving) return;
        const ed = editing(); box.style.display = ed ? 'none' : 'block';
        const un = unfixed();
        $('bjUnfixMakingRow').style.display = !ed && un ? 'block' : 'none';
        $('itemMetal').disabled = !ed && (items.length > 0 || at >= 0);
        $('bjItemTitle').textContent = ed || (!items.length && at < 0) ? '' : ` • Item ${(at >= 0 ? at : items.length) + 1}`;
        $('bjAddBtn').textContent = at >= 0 ? '✓ Item wapas list me daalo' : '+ Item add karo';
        ['bjHeadSec', 'bjItemSec', 'financials-section', 'bjAddRow', 'bjSumBox'].forEach(id => { $(id).style.pointerEvents = frozen ? 'none' : ''; $(id).style.opacity = frozen ? '.5' : ''; });
        if (ed) return;
        const h = frozen ? frozen.head : readHead(), cur = readItem(), list = !frozen && cur.gross > 0 ? items.concat([cur]) : items.slice();
        const p = frozen ? frozen.plan : (list.length ? plan(list, h) : null);
        const el = $('bjItemList');
        if (!items.length) { el.innerHTML = ''; return; }
        const sum = f => list.reduce((a, x) => a + f(x), 0), S = k => p.rows.reduce((a, x) => a + x[k], 0);
        el.innerHTML = items.map((i, k) => {
            const nm = (i.prod || i.sub ? `${i.prod || i.sub} (${i.cat})` : i.cat), mk = (un ? i.umk : i.making + i.other);
            return `<div style="display:flex;align-items:center;gap:8px;padding:8px 0;border-top:1px solid #e2e8f0;">
              <div style="flex:1;min-width:0;overflow-wrap:anywhere;"><b>${i.saved ? '✓ ' : ''}${k + 1}. ${esc(nm)}</b> ${esc(i.purity)}${i.pcs > 1 ? ` • ${i.pcs} pcs` : ''}
                <div style="font-size:.78rem;color:#475569;">${i.gross.toFixed(3)} g${i.stone ? ` (stone ${i.stone.toFixed(3)})` : ''} • fine ${p.rows[k].fine.toFixed(3)} g${mk ? ` • making ${rs(mk)}` : ''}${un ? '' : ` • <b>${rs(p.rows[k].bill)}</b>`}</div></div>
              ${frozen ? '' : `<button type="button" onclick="BJItems.edit(${k})" title="Badlo" style="border:0;background:#f1f5f9;border-radius:8px;padding:8px 10px;cursor:pointer;">✏️</button>
              <button type="button" onclick="BJItems.del(${k})" title="Hatao" style="border:0;background:#fef2f2;border-radius:8px;padding:8px 10px;cursor:pointer;">🗑</button>`}</div>`;
        }).join('') + (list.length > items.length ? `<div style="font-size:.78rem;color:#b45309;padding:6px 0;border-top:1px solid #e2e8f0;">+ upar khula item: ${cur.gross.toFixed(3)} g (Save par ye bhi judega)</div>` : '')
            + `<div style="border-top:2px solid #cbd5e1;padding-top:8px;font-weight:700;">Kul ${list.length} item: ${sum(x => x.gross).toFixed(3)} g • fine ${S('fine').toFixed(3)} g</div>`
            + (frozen ? `<div style="color:#b45309;font-size:.82rem;margin-top:6px;">✓ wale save ho chuke hain. Dobara Save dabao, sirf bache hue isi parchi me judenge.</div>` : '');
        // neeche ka kaala dabba: poori parchi
        const net = sum(x => x.net), pure = sum(x => x.net * num(x.touch) / 100);
        $('dispAppliedTouch').innerText = net > 0 ? (pure / net * 100).toFixed(2).replace(/\.00$/, '') : '0';
        $('dispPureWt').innerText = pure.toFixed(3) + ' g';
        $('dispTotalFineWt').innerText = p.kulFine.toFixed(3) + ' g';
        $('finalFineWeight').value = S('fine');
        if (!un) {
            $('dispGstAmt').innerText = rs(S('gst')); $('dispTotalCost').innerText = rs(S('bill'));
            $('finalSystemAmount').value = S('sys'); $('finalBillAmount').value = S('bill'); $('finalGstAmount').value = S('gst');
            const d = S('bill') - S('sys');
            $('slipAmtHint').innerText = h.slipAmt > 0 ? `App: ${rs(S('sys'))} · Parchi: ${rs(S('bill'))} · Farak ${d >= 0 ? '+' : '−'}${rs(Math.abs(d))}` : '';
        }
    }

    async function makingLine(f) {
        const h = f.head, i0 = items[0], silv = i0.metal === 'Silver', id = h.raw.merchantSelect;
        await addItem('purchases', { merchantId: findMerchantById(id).id, date: buildDateWithCurrentTime(h.raw.purchaseDate || getTodayLocalStr()), type: 'Fixed', billNo: h.raw.billNoInput.trim(),
            metal: silv ? 'Silver' : 'Gold', category: 'Making (Bhav fix nahi)', purity: i0.purity, touchPct: 0, totalPieces: 1, totalWeight: 0, totalNetWeight: 0, totalStoneWeight: 0, totalFineWeight: 0,
            merchantSlipFineWt: 0, isGstBill: false, gstPct: 0, gstAmount: 0, totalAmount: f.umk, paidAmount: 0, paidCash: 0, paidBank: 0, paymentMode: 'Cash', payments: [], dueAmount: f.umk,
            totalMaking: f.umk, totalOther: 0, wastageVal: 0, wastageMode: 'pct', image: '', itemDetails: [], rateBase: '100', rateEntered: 0, discountAmount: 0, merchantSlipAmount: f.umk,
            systemAmount: f.umk, parchiId: f.tag.id, parchiNo: f.tag.no, makingOnly: true });
        f.mkDone = true;
        const m = await getItem('merchants', findMerchantById(id).id);
        if (m) { m.balance = r2((parseFloat(m.balance) || 0) + f.umk); await updateItem('merchants', m); }
    }

    async function save() {
        if (saving) return;
        const btn = $('btnSavePurchase');
        if (editing()) return savePurchase();
        if (!frozen) {
            const cur = readItem(), un = unfixed();
            if (!items.length && at < 0 && !noStock() && !(un && cur.umk > 0)) return savePurchase(); // ek item: pehle jaisa
            const list = items.slice();
            if (cur.gross > 0) { const e = check(cur); if (e) return say(e); at >= 0 ? list.splice(at, 0, cur) : list.push(cur); }
            else if (at >= 0 || (list.length && started(cur))) { if (!confirm(`Upar khule item ka wazan nahi likha. Use chhod kar baaki ${list.length} item save karein?`)) return; }
            if (!list.length) return say('Item ka wazan bharo');
            const h = readHead(), m = findMerchantById(h.raw.merchantSelect);
            if (!m) return say('Vyapari chuno');
            if ((m.category === 'Gold' || m.category === 'Silver') && list.some(i => i.metal !== m.category)) return say(`${m.name} sirf ${m.category} ka vyapari hai. ${list[0].metal} ki purchase iske naam nahi ho sakti.`);
            if (!un && h.rate <= 0) return say('Bhav bharo');
            const ns = noStock(); // "sirf parchi" baad me hataya ho to purane item ki jaanch yahin
            for (let k = 0; k < list.length; k++) { const e = check(list[k]); if (e) return say(`Item ${k + 1}: ${e}`); }
            const umk = un ? Math.round(list.reduce((a, i) => a + i.umk, 0)) : 0, id = 'PCH' + Date.now();
            items = list; at = -1;
            frozen = { head: h, plan: plan(list, h), umk, mkDone: false, tag: list.length > 1 || ns || umk > 0 ? { id, no: id.slice(-6), noStock: ns } : null };
        }
        const f = frozen, old = btn.innerHTML; let err = '';
        saving = true; window.__bjQuiet = true;
        try {
            for (let k = 0; k < items.length; k++) {
                const i = items[k], o = f.plan.rows[k]; if (i.saved) continue;
                btn.innerHTML = `Save ho raha hai… ${k + 1}/${items.length}`;
                fill(i); writeHead(f.head);
                $('merchantSlipAmt').value = f.head.slipAmt > 0 ? o.bill : ''; $('merchantSlipFineWt').value = f.head.slipFine > 0 ? o.fine : '';
                $('billPaidCash').value = o.cash || ''; $('billPaidBank').value = o.bank || ''; $('billDiscount').value = o.disc || '';
                calcTotals();
                $('finalFineWeight').value = o.fine; $('finalSystemAmount').value = o.sys; $('finalGstAmount').value = o.gst; $('finalBillAmount').value = o.bill;
                window.__bjParchiTag = f.tag; window.__bjSavedPurchase = null;
                try { await savePurchase(); } finally { window.__bjParchiTag = null; }
                if (!window.__bjSavedPurchase) { err = `Item ${k + 1} save nahi hua.`; break; }
                i.saved = '1';
            }
            if (!err && f.umk > 0 && !f.mkDone) { try { await makingLine(f); } catch (e) { console.error(e); err = 'Making ka paisa save nahi hua.'; } }
        } catch (e) { console.error(e); err = 'Save nahi hua.'; }
        saving = false; window.__bjQuiet = false; btn.innerHTML = old; btn.disabled = false;
        if (err) { writeHead(f.head); clearItem(); alert(`${err}\n\n✓ wale item save ho chuke hain. Dobara Save dabao: sirf bache hue isi parchi me judenge.`); return; }
        const n = items.length; reset(); closeModal('entryModal');
        try { await loadMerchants(); await loadHistory(); } catch (e) { console.warn(e); }
        say(n > 1 ? `Parchi save ho gayi: ${n} item` : 'Purchase Saved & Synced!', 'success');
    }
    function reset() { items = []; at = -1; frozen = null; if ($('bjNoStock')) $('bjNoStock').checked = false; if ($('bjUnfixMaking')) $('bjUnfixMaking').value = ''; if ($('itemMetal')) $('itemMetal').disabled = false; }
    function canClose() {
        if (saving) return false;
        if (!items.length && at < 0) return true;
        const left = items.filter(i => !i.saved).length;
        if (!confirm(frozen ? `${left} item abhi save nahi hue. Band karein to ye chhoot jayenge (✓ wale save rahenge). Band karein?` : `${items.length + (at >= 0 ? 1 : 0)} item add kiye hue hain, save nahi hue. Band karein?`)) return false;
        reset(); return true;
    }
    window.BJItems = { add, edit, del, save, paint, reset, canClose, plan, count: () => items.length + (at >= 0 ? 1 : 0), metal: () => $('itemMetal').value };
})();
