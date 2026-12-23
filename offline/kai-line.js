/* v113 (website): "Nayi Parchi" - ek parchi, kai line (app KaiLineScreen jaisa).
 * Har line: product (chaandi) / box, purity, touch, wastage %, wazan, making ₹/g, piece.
 * Bhav fix: fine × bhav + making; nahi: fine + making. GST aur paisa diya poori parchi par, line me baant kar.
 * Save: har line purane savePurchase() se hi (form bhar kar), sab par ek parchiId (window.__bjParchiTag). */
(function () {
    const $ = id => document.getElementById(id);
    const num = v => parseFloat(v) || 0;
    const esc = s => String(s || '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
    const rs = v => '₹' + Math.round(v).toLocaleString('en-IN');
    let st = null;

    function split(total, w) {
        if (!w.length) return [];
        const s = w.reduce((a, b) => a + b, 0);
        if (s <= 0) return w.map((_, i) => i === 0 ? total : 0);
        const parts = w.slice(0, -1).map(x => Math.round(total * x / s));
        return parts.concat([Math.round((total - parts.reduce((a, b) => a + b, 0)) * 100) / 100]);
    }
    function plan() {
        const ls = st.lines.filter(l => num(l.wt) > 0);
        const fixed = st.fixed, rate = num(st.rate);
        const base = ls.map(l => {
            const net = num(l.wt), touch = num(l.touch) > 0 ? num(l.touch) : (typeof getDefaultTouchPct === 'function' ? getDefaultTouchPct(l.purity) : 100);
            const fine = net * touch / 100 + net * num(l.wast) / 100;
            const making = Math.round(net * num(l.mpg) * 100) / 100;
            return { l, net, touch, fine, making, sub: fixed ? Math.round(fine * rate + making) : 0 };
        });
        const subs = base.map(b => b.sub), tot = subs.reduce((a, b) => a + b, 0);
        const gstT = fixed && st.gstOn ? Math.round(tot * num(st.gstPct) / 100) : 0;
        const gsts = gstT > 0 ? split(gstT, subs) : subs.map(() => 0);
        const bills = subs.map((s, i) => s + gsts[i]);
        const cash = fixed ? split(num(st.cash), bills) : base.map((_, i) => i === 0 ? num(st.cash) : 0);
        const bank = fixed ? split(num(st.bank), bills) : base.map((_, i) => i === 0 ? num(st.bank) : 0);
        return base.map((b, i) => Object.assign(b, { gst: gsts[i], bill: bills[i], cash: cash[i], bank: bank[i] }));
    }
    const purities = () => [...($('itemPurity') ? $('itemPurity').options : [])].map(o => o.value).filter(Boolean);
    const cats = () => { const m = st.metal; return ['MIX'].concat(((m === 'Silver' ? (typeof silverCategories !== 'undefined' ? silverCategories : []) : (typeof goldCategories !== 'undefined' ? goldCategories : [])) || []).filter(c => c !== 'MIX')); };
    const blank = from => ({ prod: '', cat: '', purity: from ? from.purity : (purities()[0] || ''), touch: from ? from.touch : '', wast: from ? from.wast : '', wt: '', mpg: from ? from.mpg : '', pcs: '1', pw: '', saved: '' });
    // v140 (app jaisa): tag wale box me har piece ka wazan; pehle Save ke baad hisaab band
    const boxOf = l => l.cat || (st.metal === 'Silver' && l.prod && window.BJSilverProd ? BJSilverProd.boxFor(l.prod, (typeof allInventoryData !== 'undefined' ? allInventoryData : [])) : '');
    const pcsOf = l => Math.max(1, parseInt(l.pcs) || 1);
    const tagged = l => { const b = boxOf(l); return !!b && typeof getCategoryMode === 'function' && getCategoryMode(b) !== 'bulk'; };
    const needPw = l => st.stock && tagged(l) && pcsOf(l) > 1;
    const pieceList = t => String(t || '').split(/[,;\s]+/).map(x => parseFloat(x)).filter(x => x > 0);
    function pwErr(no, l) {
        const a = pieceList(l.pw), n = pcsOf(l), w = num(l.wt);
        if (a.length !== n) return `Line ${no}: is box me har piece ka alag tag banta hai. ${n} piece ka wazan alag-alag likho (abhi ${a.length} likhe).`;
        const sum = Math.round(a.reduce((x, y) => x + y, 0) * 1000) / 1000;
        if (Math.abs(sum - w) > 0.0015) return `Line ${no}: piece ka jod ${sum.toFixed(3)} g hai, line ka wazan ${w.toFixed(3)} g. Dono barabar karo.`;
        return '';
    }

    function syncMetal() {
        if ($('itemMetal')) { $('itemMetal').value = st.metal; if (typeof populatePurityDropdowns === 'function') populatePurityDropdowns(); }
    }

    function open() {
        st = { mId: '', metal: (typeof currentMetalFilter !== 'undefined' && currentMetalFilter === 'SILVER') ? 'Silver' : 'Gold', fixed: true, rate: '', bill: '', date: (typeof getTodayLocalStr === 'function' ? getTodayLocalStr() : ''),
            gstOn: false, gstPct: '3', cash: '', bank: '', stock: true, pid: null, lines: [], busy: false, err: '' };
        syncMetal();
        st.lines.push(blank());
        let m = $('bjKaiModal');
        if (!m) {
            m = document.createElement('div'); m.id = 'bjKaiModal';
            m.style.cssText = 'position:fixed;inset:0;background:rgba(15,23,42,.55);z-index:3000;display:flex;align-items:flex-start;justify-content:center;overflow:auto;padding:16px 8px;';
            document.body.appendChild(m);
        }
        m.style.display = 'flex';
        draw();
    }
    function close() { const m = $('bjKaiModal'); if (m) m.style.display = 'none'; }

    function draw() {
        const m = $('bjKaiModal'); if (!m) return;
        const p = plan(), silv = st.metal === 'Silver';
        const merch = [...($('merchantSelect') ? $('merchantSelect').options : [])].filter(o => o.value).map(o => `<option value="${esc(o.value)}" ${o.value === st.mId ? 'selected' : ''}>${esc(o.textContent)}</option>`).join('');
        const prods = (window.BJSilverProd && BJSilverProd.products) ? BJSilverProd.products() : [];
        const inp = (k, i, ph, w, v) => `<input data-k="${k}" data-i="${i}" value="${esc(v)}" placeholder="${ph}" inputmode="decimal" ${st.pid ? 'disabled' : ''} style="width:${w};padding:7px;border:1px solid #cbd5e1;border-radius:8px;font-size:.9rem;">`;
        let h = `<div style="background:#fff;border-radius:14px;max-width:760px;width:100%;padding:14px;font-size:.9rem;">
          <div style="display:flex;justify-content:space-between;align-items:center;"><b style="font-size:1.1rem;">🧾 Nayi Parchi (kai line)</b><span id="bjKaiX" style="cursor:pointer;font-size:1.3rem;">✕</span></div>
          <div style="display:grid;grid-template-columns:1fr 1fr;gap:8px;margin-top:10px;">
            <label>Vyapari<br><select data-k="mId" ${st.pid ? 'disabled' : ''} style="width:100%;padding:7px;"><option value="">Chuno</option>${merch}</select></label>
            <label>Tareekh<br><input type="date" data-k="date" value="${esc(st.date)}" ${st.pid ? 'disabled' : ''} style="width:100%;padding:6px;"></label>
            <label>Bill no<br>${inp('bill', -1, '—', '100%', st.bill)}</label>
            <div>Dhaatu<br>${['Gold', 'Silver'].map(x => `<span class="bjk-metal" data-v="${x}" style="display:inline-block;padding:6px 12px;border-radius:999px;cursor:pointer;margin-right:4px;${st.metal === x ? 'background:#475569;color:#fff;' : 'background:#f1f5f9;'}">${x === 'Gold' ? 'Sona' : 'Chaandi'}</span>`).join('')}</div>
            <div>${['Bhav fix', 'Bhav fix nahi'].map((x, i) => `<span class="bjk-type" data-v="${i === 0}" style="display:inline-block;padding:6px 12px;border-radius:999px;cursor:pointer;margin-right:4px;${st.fixed === (i === 0) ? 'background:#475569;color:#fff;' : 'background:#f1f5f9;'}">${x}</span>`).join('')}</div>
            ${st.fixed ? `<label>Bhav ₹ / gram (fine)<br>${inp('rate', -1, '0', '100%', st.rate)}</label>` : '<div></div>'}
          </div>`;
        if (st.pid && st.lines.some(x => num(x.wt) > 0 && !x.saved)) h += `<div style="color:#b45309;font-size:.82rem;margin-top:8px;">Hisaab pakka ho gaya hai: ab sirf bachi line ka product / box (aur piece ka wazan) badal sakte ho, phir dobara save dabao. Wazan ya bhav badalna ho to jo line ✓ ho gayi unhe Purchase list se hatao aur nayi parchi banao.</div>`;
        st.lines.forEach((l, i) => {
            if (st.pid && !(num(l.wt) > 0)) return; // v140
            const last = i === st.lines.length - 1 && !l.wt;
            const k = st.lines.filter(x => num(x.wt) > 0).indexOf(l), o = p[k];
            const auto = silv && l.prod && window.BJSilverProd ? BJSilverProd.boxFor(l.prod, (typeof allInventoryData !== 'undefined' ? allInventoryData : [])) : '';
            h += `<div style="border:1px solid #e2e8f0;border-radius:10px;padding:8px;margin-top:8px;${l.saved ? 'background:#f0fdf4;' : ''}">
              <div style="display:flex;justify-content:space-between;"><b>${l.saved ? '✓ Line ' + (i + 1) + ' • ' + esc(l.saved) : (last ? 'Nayi line' : 'Line ' + (i + 1))}</b>${!l.saved && !last && !st.pid ? `<span class="bjk-del" data-i="${i}" style="color:#dc2626;cursor:pointer;">Hatao</span>` : ''}</div>`;
            if (!l.saved) {
                if (silv && prods.length) h += `<div style="margin-top:4px;">${['—'].concat(prods).map(x => `<span class="bjk-prod" data-i="${i}" data-v="${esc(x === '—' ? '' : x)}" style="display:inline-block;padding:4px 10px;border-radius:999px;cursor:pointer;margin:2px;font-size:.8rem;${(l.prod || '—') === x || (x === '—' && !l.prod) ? 'background:#475569;color:#fff;' : 'background:#f1f5f9;'}">${esc(x)}</span>`).join('')}</div>`;
                h += `<div style="display:flex;flex-wrap:wrap;gap:6px;margin-top:6px;">
                  <select data-k="cat" data-i="${i}" style="padding:7px;"><option value="">${auto ? 'Apne aap: ' + esc(auto) : 'Box / category'}</option>${cats().map(c => `<option ${c === l.cat ? 'selected' : ''}>${esc(c)}</option>`).join('')}</select>
                  <select data-k="purity" data-i="${i}" ${st.pid ? 'disabled' : ''} style="padding:7px;">${purities().map(x => `<option ${x === l.purity ? 'selected' : ''}>${esc(x)}</option>`).join('')}</select>
                  ${inp('wt', i, 'Wazan g', '90px', l.wt)} ${inp('touch', i, 'Touch ' + (typeof getDefaultTouchPct === 'function' ? getDefaultTouchPct(l.purity) : ''), '90px', l.touch)}
                  ${inp('wast', i, 'Wastage %', '90px', l.wast)} ${inp('mpg', i, 'Making ₹/g', '95px', l.mpg)} ${inp('pcs', i, 'Piece', '60px', l.pcs)}</div>`;
                if (needPw(l)) { const sum = pieceList(l.pw).reduce((a, b) => a + b, 0); h += `<div style="margin-top:6px;"><input data-k="pw" data-i="${i}" value="${esc(l.pw)}" placeholder="Har piece ka wazan (jaise 4.1, 3.9)" inputmode="text" style="width:100%;padding:7px;border:1px solid #cbd5e1;border-radius:8px;"><div style="font-size:.78rem;color:${Math.abs(sum - num(l.wt)) > 0.0015 ? '#b45309' : '#64748b'};">Is box me har piece ka alag tag banega. Jod ${sum.toFixed(3)} g, line ${num(l.wt).toFixed(3)} g</div></div>`; }
            }
            if (o) h += `<div style="color:#475569;font-size:.8rem;margin-top:4px;">Fine ${o.fine.toFixed(3)} g • making ${rs(o.making)}${st.fixed ? ' • ' + rs(o.bill) : ''}</div>`;
            h += `</div>`;
        });
        const S = k => p.reduce((a, o) => a + o[k], 0);
        h += `<div style="border-top:2px solid #e2e8f0;margin-top:10px;padding-top:8px;">
            <div>Line: <b>${p.length}</b> • Kul wazan <b>${S('net').toFixed(3)} g</b> • Kul fine <b>${S('fine').toFixed(3)} g</b> • Making <b>${rs(S('making'))}</b></div>
            ${!st.fixed && S('making') > 0 ? `<div style="color:#475569;font-size:.8rem;">Making ka paisa vyapari ke paise khaate me alag line se judega (sona fine me).</div>` : ''}
            ${st.fixed ? `<div style="margin-top:6px;"><label><input type="checkbox" data-k="gstOn" ${st.gstOn ? 'checked' : ''} ${st.pid ? 'disabled' : ''}> GST</label> ${st.gstOn ? inp('gstPct', -1, '%', '60px', st.gstPct) + ' = ' + rs(S('gst')) : ''} • <b>Kul paisa ${rs(S('bill'))}</b></div>` : ''}
            <div style="margin-top:6px;">${st.fixed ? 'Paisa diya' : 'Advance (zaroori nahi)'}: ${inp('cash', -1, 'Cash ₹', '110px', st.cash)} ${inp('bank', -1, 'Bank ₹', '110px', st.bank)}
              ${st.fixed ? ` • Udhari <b style="color:#dc2626;">${rs(S('bill') - num(st.cash) - num(st.bank))}</b>` : ''}</div>
            <div style="margin-top:6px;">${['📦 Stock me jama', '🧾 Sirf parchi'].map((x, i) => `<span class="bjk-stock" data-v="${i === 0}" style="display:inline-block;padding:6px 12px;border-radius:999px;cursor:pointer;margin-right:4px;${st.stock === (i === 0) ? 'background:#475569;color:#fff;' : 'background:#f1f5f9;'}">${x}</span>`).join('')}
              ${!st.stock ? '<div style="color:#b45309;font-size:.8rem;">Maal pehle se stock me hai: sirf vyapari ka hisaab judega, stock nahi badhega.</div>' : ''}</div>
            ${st.err ? `<div style="color:#dc2626;margin-top:6px;white-space:pre-line;">${esc(st.err)}</div>` : ''}
            <button id="bjKaiSave" ${st.busy ? 'disabled' : ''} style="margin-top:10px;width:100%;padding:12px;border:0;border-radius:10px;background:#0f172a;color:#fde68a;font-weight:700;font-size:1rem;">${st.busy ? 'Save ho raha hai…' : `Parchi save karo (${st.lines.filter(l => num(l.wt) > 0 && !l.saved).length} line)`}</button>
          </div></div>`;
        m.innerHTML = h;
        bind();
    }

    function bind() {
        const m = $('bjKaiModal');
        $('bjKaiX').onclick = close;
        m.querySelectorAll('input[data-k], select[data-k]').forEach(el => {
            const k = el.getAttribute('data-k'), i = parseInt(el.getAttribute('data-i'));
            const ev = el.tagName === 'SELECT' || el.type === 'checkbox' || el.type === 'date' ? 'change' : 'change';
            el.addEventListener(ev, () => {
                const v = el.type === 'checkbox' ? el.checked : el.value;
                if (i >= 0 && !isNaN(i)) { st.lines[i][k] = v; if (k === 'purity') st.lines[i].touch = ''; } else st[k] = v;
                const lastL = st.lines[st.lines.length - 1];
                if (!st.pid && lastL && num(lastL.wt) > 0) st.lines.push(blank(lastL)); // v140: pehle Save ke baad nayi line nahi
                draw();
            });
        });
        m.querySelectorAll('.bjk-metal').forEach(el => el.onclick = () => { if (st.pid) return; st.metal = el.getAttribute('data-v'); syncMetal(); st.lines.forEach(l => { l.purity = purities()[0] || ''; l.cat = ''; l.prod = ''; }); draw(); });
        m.querySelectorAll('.bjk-type').forEach(el => el.onclick = () => { if (st.pid) return; st.fixed = el.getAttribute('data-v') === 'true'; draw(); });
        m.querySelectorAll('.bjk-stock').forEach(el => el.onclick = () => { if (st.pid) return; st.stock = el.getAttribute('data-v') === 'true'; draw(); });
        m.querySelectorAll('.bjk-prod').forEach(el => el.onclick = () => { const l = st.lines[parseInt(el.getAttribute('data-i'))]; l.prod = el.getAttribute('data-v'); l.cat = ''; draw(); });
        m.querySelectorAll('.bjk-del').forEach(el => el.onclick = () => { if (st.pid) return; st.lines.splice(parseInt(el.getAttribute('data-i')), 1); draw(); });
        $('bjKaiSave').onclick = save;
    }

    function setSel(id, v) {
        const s = $(id); if (!s) return;
        if (![...s.options].some(o => o.value === v)) s.insertAdjacentHTML('beforeend', `<option value="${esc(v)}">${esc(v)}</option>`);
        s.value = v;
    }

    async function saveLine(l, o, tag) {
        openModal();
        $('entryModal').style.display = 'none';
        $('merchantSelect').value = st.mId;
        if (typeof syncMerchantSearch === 'function') syncMerchantSearch();
        if (typeof applyMerchantMetal === 'function') applyMerchantMetal();
        setSel('itemMetal', st.metal);
        populateCategoryDropdown(); populatePurityDropdowns();
        const silv = st.metal === 'Silver';
        const box = l.cat || (silv && l.prod && window.BJSilverProd ? BJSilverProd.boxFor(l.prod, allInventoryData) : '') || 'MIX';
        setSel('itemCategory', box);
        handlePurchaseCategoryChange();
        const bulk = $('stockMode') && $('stockMode').value === 'bulk';
        $('itemSubCat').value = l.prod || '';
        setSel('itemPurity', l.purity);
        $('purityTouchPct').value = String(o.touch);
        $('wastageMode').value = 'pct';
        $('wastageVal').value = String(num(l.wast));
        const pws = !bulk && needPw(l) ? pieceList(l.pw) : null; // v140: tag wale box me har piece alag
        $('itemPieces').value = bulk ? String(Math.max(1, parseInt(l.pcs) || 1)) : (pws ? String(pws.length) : '1');
        if (typeof generatePieceInputs === 'function') generatePieceInputs();
        $('totalGrossWt').value = String(o.net);
        if (pws) { document.querySelectorAll('.piece-gross').forEach((el, k) => { el.value = String(pws[k] || ''); }); document.querySelectorAll('.piece-stone').forEach(el => { el.value = '0'; }); if (typeof sumPieceWeights === 'function') sumPieceWeights(); $('totalGrossWt').value = String(o.net); }
        $('totalStoneWt').value = '0';
        $('totalMakingChg').value = String(o.making);
        $('totalOtherChg').value = '0';
        $('purchaseType').value = st.fixed ? 'Fixed' : 'Unfixed';
        if (typeof toggleTypeUI === 'function') toggleTypeUI();
        $('purchaseDate').value = st.date;
        $('billNoInput').value = st.bill || '';
        $('metalRate').value = st.fixed ? String(num(st.rate)) : '';
        $('applyGstCheck').checked = !!(st.fixed && st.gstOn);
        $('purchaseGstPct').value = String(num(st.gstPct));
        $('merchantSlipAmt').value = st.fixed ? String(o.bill) : '';
        $('merchantSlipFineWt').value = '';
        $('billDiscount').value = '';
        $('billPaidCash').value = o.cash ? String(o.cash) : '';
        $('billPaidBank').value = o.bank ? String(o.bank) : '';
        calcTotals();
        if (st.fixed && st.gstOn) $('finalGstAmount').value = String(o.gst);
        if (silv && window.BJSilverProd && BJSilverProd.select) BJSilverProd.select(l.prod || '');
        window.__bjParchiTag = tag; window.__bjSavedPurchase = null;
        try { await savePurchase(); } finally { window.__bjParchiTag = null; }
        return window.__bjSavedPurchase;
    }

    async function save() {
        st.err = '';
        const todo = st.lines.filter(l => num(l.wt) > 0);
        const silv = st.metal === 'Silver';
        if (!st.mId) st.err = 'Vyapari chuno';
        else if (st.fixed && num(st.rate) <= 0) st.err = 'Bhav daalo';
        else if (!todo.length) st.err = 'Kam se kam ek line ka wazan daalo';
        else if (todo.some(l => !l.saved && !l.cat && !(silv && l.prod && window.BJSilverProd && BJSilverProd.boxFor(l.prod, allInventoryData)))) st.err = 'Har line ka box (category) chuno';
        else { const bad = todo.map(l => !l.saved && needPw(l) ? pwErr(st.lines.indexOf(l) + 1, l) : '').find(x => x); if (bad) st.err = bad; } // v140
        if (st.err) return draw();
        if (!st.pid) { st.pid = 'PCH' + Date.now(); st.frozen = plan(); }
        st.busy = true; draw();
        const outs = st.frozen;
        for (let i = 0; i < todo.length; i++) {
            const l = todo[i]; if (l.saved) continue;
            const o = outs[i]; if (!o) continue;
            const id = await saveLine(l, o, { id: st.pid, no: st.pid.slice(-6), noStock: !st.stock, gst: st.fixed && st.gstOn ? o.gst : null });
            if (!id) { st.err = `Line ${i + 1} save nahi hui. Jo ✓ hain wo save hain; dobara dabane par sirf bachi line isi parchi me save hongi.`; break; }
            l.saved = 'ho gaya';
        }
        // Bhav fix nahi: making ka paisa ek alag line (Fixed, bina wazan / stock) se vyapari ke paise khaate me (app v124 jaisa)
        const mk = Math.round(outs.reduce((a, o) => a + (o ? num(o.making) : 0), 0));
        if (!st.err && !st.fixed && mk > 0 && !st.mkSaved) {
            try {
                const now = new Date(); const pad = x => String(x).padStart(2, '0');
                const d = `${st.date}T${pad(now.getHours())}:${pad(now.getMinutes())}:${pad(now.getSeconds())}`;
                await addItem('purchases', { merchantId: st.mId, date: d, type: 'Fixed', billNo: st.bill || '', metal: silv ? 'Silver' : 'Gold', category: 'Making (Bhav fix nahi)',
                    purity: (todo[0] && todo[0].purity) || '', touchPct: 0, totalPieces: 1, totalWeight: 0, totalNetWeight: 0, totalStoneWeight: 0, totalFineWeight: 0, merchantSlipFineWt: 0,
                    isGstBill: false, gstPct: 0, gstAmount: 0, totalAmount: mk, paidAmount: 0, paidCash: 0, paidBank: 0, paymentMode: 'Cash', payments: [], dueAmount: mk,
                    totalMaking: mk, totalOther: 0, wastageVal: 0, wastageMode: 'pct', image: '', itemDetails: [], rateBase: silv ? '100' : '100', rateEntered: 0,
                    discountAmount: 0, merchantSlipAmount: mk, systemAmount: mk, parchiId: st.pid, parchiNo: st.pid.slice(-6), makingOnly: true });
                const m = await getItem('merchants', st.mId);
                if (m) { m.balance = Math.round(((parseFloat(m.balance) || 0) + mk) * 100) / 100; await updateItem('merchants', m); }
                st.mkSaved = true;
            } catch (e) { console.warn('making line', e); st.err = 'Making ki line save nahi hui. Dobara dabao (sirf making line save hogi).'; }
        }
        st.busy = false;
        if (!st.err) { if (typeof showToast === 'function') showToast(`Parchi save: ${todo.length} line`, 'success'); close(); if (typeof loadHistory === 'function') loadHistory(); }
        else { const m = $('bjKaiModal'); if (m) m.style.display = 'flex'; draw(); }
    }

    window.BJKaiLine = { open };
})();
