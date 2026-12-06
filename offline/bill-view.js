// =====================================================================
// bill-view.js — Bill dekhne ka chhota dabba (bina Sales page / bina edit)
// openBillView(saleId): items, wazan, raqam, purana sona, jama, baaki, payments + Print
// =====================================================================
(function () {
    const n = v => { const x = parseFloat(v); return isFinite(x) ? x : 0; };
    const rs = v => '₹' + Math.round(n(v)).toLocaleString('en-IN');
    const esc = s => String(s == null ? '' : s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
    const dt = d => { const x = new Date(d); return isNaN(x) ? '' : x.toLocaleDateString('en-IN', { day: '2-digit', month: 'short', year: 'numeric' }); };

    function inject() {
        if (document.getElementById('bvModal')) return;
        const st = document.createElement('style');
        st.textContent = `
        #bvModal { display:none; position:fixed; inset:0; background:rgba(0,0,0,.75); z-index:2700; align-items:center; justify-content:center; }
        #bvModal .bv-box { background:#fff; width:94%; max-width:560px; max-height:92vh; overflow-y:auto; border-radius:14px; padding:16px; position:relative; font-family:'Poppins',sans-serif; color:#1f2937; }
        .bv-x { position:absolute; right:12px; top:6px; border:none; background:none; font-size:1.8rem; color:#64748b; cursor:pointer; }
        .bv-h { font-size:1.1rem; font-weight:800; margin:0 0 2px; }
        .bv-s { font-size:.82rem; color:#64748b; margin-bottom:10px; }
        .bv-t { width:100%; border-collapse:collapse; font-size:.84rem; margin-bottom:10px; }
        .bv-t th { background:#f3f4f6; font-size:.7rem; text-transform:uppercase; color:#4b5563; padding:6px; text-align:left; }
        .bv-t td { padding:6px; border-bottom:1px solid #f1f1f1; vertical-align:top; }
        .bv-t .r { text-align:right; white-space:nowrap; }
        .bv-kv { display:flex; justify-content:space-between; padding:5px 0; border-bottom:1px dashed #eee; font-size:.9rem; }
        .bv-kv b { font-weight:800; }
        .bv-btns { display:flex; gap:8px; margin-top:14px; }
        .bv-btns button { flex:1; padding:11px; border:none; border-radius:8px; font-weight:800; cursor:pointer; font-family:inherit; }
        .bv-tag { display:inline-block; font-size:.68rem; font-weight:800; padding:2px 7px; border-radius:999px; }`;
        document.head.appendChild(st);
        const m = document.createElement('div');
        m.id = 'bvModal';
        m.innerHTML = `<div class="bv-box"><button class="bv-x" onclick="closeBillView()">&times;</button><div id="bvBody">Load ho raha hai...</div></div>`;
        m.addEventListener('click', e => { if (e.target === m) window.closeBillView(); });
        document.body.appendChild(m);
    }

    window.closeBillView = () => { const m = document.getElementById('bvModal'); if (m) m.style.display = 'none'; };

    window.openBillView = async function (saleId) {
        inject();
        const m = document.getElementById('bvModal'), body = document.getElementById('bvBody');
        body.innerHTML = 'Load ho raha hai...';
        m.style.display = 'flex';
        try {
            const s = await getItem('sales', saleId);
            if (!s) { body.innerHTML = '<div style="padding:20px; text-align:center;">Bill nahi mila.</div>'; return; }
            const c = s.customerId != null ? await getItem('customers', s.customerId).catch(() => null) : null;
            const isOrd = !!(s.orderId || s.jobType === 'Order');
            const og = n(s.oldGoldDeduction);
            const gross = isOrd ? n(s.grandTotal) : n(s.grandTotal) + og;
            const items = (s.items || []).filter(i => !i.isOldGold);
            const ogItems = (s.items || []).filter(i => i.isOldGold);
            const pend = n(s.pendingAmount);
            const status = s.status === 'cancelled' ? '<span class="bv-tag" style="background:#fee2e2; color:#b91c1c;">CANCEL</span>'
                : pend > 0.5 ? '<span class="bv-tag" style="background:#fee2e2; color:#b91c1c;">BAAKI</span>' : '<span class="bv-tag" style="background:#dcfce7; color:#166534;">CLEAR</span>';
            let h = `<div class="bv-h">Bill ${esc(s.invoiceNo || s.id)} ${status}${isOrd ? ' <span class="bv-tag" style="background:#fff3e0; color:#e65100;">ORDER</span>' : ''}</div>
                <div class="bv-s">${dt(s.date)}${c ? ' · <b>' + esc(c.name) + '</b>' + (c.mobile ? ' · ' + esc(c.mobile) : '') : ''}</div>`;
            if (items.length) h += `<table class="bv-t"><thead><tr><th>Item</th><th class="r">Wazan</th><th class="r">Bhav</th><th class="r">Making</th><th class="r">Raqam</th></tr></thead><tbody>` +
                items.map(i => `<tr><td><b>${esc(i.category || i.name || 'Item')}</b><div style="font-size:.72rem; color:#6b7280;">${esc(i.purity || '')}${i.barcode && i.barcode !== 'CUSTOM' ? ' · ' + esc(i.barcode) : ''}${n(i.sellQty) > 1 ? ' · ' + n(i.sellQty) + ' nag' : ''}</div></td>
                    <td class="r">${n(i.netWt || i.weight) ? (n(i.netWt || i.weight) * (n(i.sellQty) || 1)).toFixed(3) + ' g' : '-'}</td><td class="r">${n(i.rate) ? rs(i.rate) : '-'}</td><td class="r">${n(i.makingAmount) ? rs(i.makingAmount) : '-'}</td><td class="r"><b>${rs(i.total)}</b></td></tr>`).join('') + `</tbody></table>`;
            if (ogItems.length) h += `<div style="font-size:.8rem; font-weight:700; color:#7b1fa2; margin:4px 0;">Purana sona / chaandi liya:</div><table class="bv-t"><tbody>` +
                ogItems.map(i => `<tr><td>${esc(i.category || 'Purana sona')} <span style="color:#6b7280;">${esc(i.purity || '')}</span></td><td class="r">${n(i.netWt || i.weight).toFixed(3)} g</td><td class="r" style="color:#7b1fa2;"><b>${rs(Math.abs(n(i.total || i.baseAmount)))}</b></td></tr>`).join('') + `</tbody></table>`;
            h += `<div class="bv-kv"><span>Maal ki keemat${n(s.gst) ? ' (GST ' + rs(s.gst) + ' ke saath)' : ''}</span><b>${rs(gross)}</b></div>`;
            if (n(s.discount)) h += `<div class="bv-kv"><span>Discount</span><b>− ${rs(s.discount)}</b></div>`;
            if (og) h += `<div class="bv-kv"><span>Purana sona kata</span><b style="color:#7b1fa2;">− ${rs(og)}</b></div>`;
            if (n(s.bcWalletDeduction)) h += `<div class="bv-kv"><span>BC se kata</span><b>− ${rs(s.bcWalletDeduction)}</b></div>`;
            h += `<div class="bv-kv"><span>Jama (mila)${isOrd ? ' — advance sahit' : ''}</span><b style="color:#15803d;">${rs(s.paidAmount)}</b></div>`;
            h += `<div class="bv-kv" style="border-bottom:none; font-size:1rem;"><span><b>Baaki</b></span><b style="color:${pend > 0.5 ? '#b91c1c' : '#15803d'};">${rs(pend)}</b></div>`;
            const pays = (s.payments || []).filter(p => n(p.amount) > 0);
            if (pays.length) h += `<div style="font-size:.8rem; font-weight:700; margin:10px 0 4px;">Paisa kab aaya:</div>` +
                pays.map(p => `<div class="bv-kv" style="font-size:.82rem;"><span>${dt(p.date)} · ${esc(p.mode || 'Cash')}${p.note ? ' <span style="color:#9ca3af;">(' + esc(p.note) + ')</span>' : ''}</span><b>${rs(p.amount)}</b></div>`).join('');
            h += `<div class="bv-btns">
                ${pend > 0.5 && typeof window.openCustDue === 'function' && s.status !== 'cancelled' ? `<button style="background:#16a34a; color:#fff;" onclick="closeBillView(); openCustDue('${esc(s.id)}')">Baaki Lein</button>` : ''}
                <button style="background:#111; color:#C5A059;" onclick="window.open('sales.html?view=${encodeURIComponent(s.id)}', '_blank')">🖨️ Print</button>
                <button style="background:#f1f5f9; color:#334155;" onclick="closeBillView()">Band karo</button></div>
                <div style="font-size:.72rem; color:#94a3b8; text-align:center; margin-top:6px;">Ye sirf dekhne ke liye hai — bill edit nahi hota.</div>`;
            body.innerHTML = h;
        } catch (e) {
            console.error(e);
            body.innerHTML = '<div style="padding:20px; text-align:center; color:#b91c1c;">Bill load nahi hua. Internet check karo.</div>';
        }
    };
})();
