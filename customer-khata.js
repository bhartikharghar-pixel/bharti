// =====================================================================
// customer-khata.js — Customers page: "Open Khata"
// Har customer ka poora Jama / Nama khaata, alag alag tab:
// Sab · Bikri/Udhari · Girvi · Order · Jama (Deposit) · BC
// Jama (+) = customer ne diya   ·   Nama (−) = customer ke naam (bill / hamne diya)
// Zaroori globals (customers.html): dbCustomers, dbSales, dbOrders, dbLoans, dbSchemes, dbDeposits, aggregatedCustomers
// =====================================================================
(function () {
    const n = v => { const x = parseFloat(v); return isFinite(x) ? x : 0; };
    const rs = v => '₹' + Math.round(Math.abs(v)).toLocaleString('en-IN');
    const esc = s => String(s == null ? '' : s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
    const tms = d => { const t = new Date(d).getTime(); return isNaN(t) ? 0 : t; };
    const dstr = t => t ? new Date(t).toLocaleDateString('en-IN', { day: '2-digit', month: 'short', year: '2-digit' }) : '-';
    const same = (a, b) => String(a) === String(b);

    const TABS = [
        { k: 'sab', t: 'Sab', ic: 'fa-list' },
        { k: 'bikri', t: 'Bikri / Udhari', ic: 'fa-file-invoice' },
        { k: 'girvi', t: 'Girvi', ic: 'fa-ring' },
        { k: 'order', t: 'Order', ic: 'fa-hammer' },
        { k: 'jama', t: 'Jama (Deposit)', ic: 'fa-piggy-bank' },
        { k: 'bc', t: 'BC Scheme', ic: 'fa-heart' }
    ];
    const TAG = { bikri: ['Bikri', '#1565c0'], girvi: ['Girvi', '#00838f'], order: ['Order', '#e65100'], jama: ['Jama', '#2e7d32'], bc: ['BC', '#7b1fa2'] };

    // ---------- Har tab ki entries ----------
    function buildRows(cid) {
        const R = { bikri: [], girvi: [], order: [], jama: [], bc: [] };
        const push = (k, o) => R[k].push({ ...o, t: tms(o.date) });

        // Bikri / Udhari
        (dbSales || []).filter(s => same(s.customerId, cid) && s.status !== 'cancelled').forEach(s => {
            const inv = s.invoiceNo || ('#' + String(s.id).slice(-5));
            const link = `sales.html?view=${encodeURIComponent(s.id)}`;
            if (s.isOldKhataEntry) { push('bikri', { date: s.date, text: 'Purani udhari', note: s.note || '', nama: n(s.grandTotal || s.pendingAmount), link }); return; }
            const isOrd = !!(s.orderId || s.jobType === 'Order');
            const og = n(s.oldGoldDeduction);
            const gross = isOrd ? n(s.grandTotal) : n(s.grandTotal) + og;
            push('bikri', { date: s.date, text: `Bill ${esc(inv)}${isOrd ? ' (order)' : ''}`, note: (s.items || []).filter(i => !i.isOldGold).map(i => i.category).filter(Boolean).slice(0, 3).join(', '), nama: gross, link });
            if (og > 0) push('bikri', { date: s.date, text: 'Purana sona kata', note: inv, jama: og, link });
            const pays = Array.isArray(s.payments) ? s.payments : [];
            const paid = n(s.paidAmount);
            const paySum = pays.reduce((a, p) => a + n(p.amount), 0);
            const atBill = Math.max(0, paid - paySum);
            if (atBill > 0.5) push('bikri', { date: s.date, text: isOrd ? 'Order advance + bill pe mila' : 'Bill pe mila', note: inv, jama: atBill, link });
            pays.forEach(p => {
                if (n(p.amount) <= 0) return;
                const corr = p.mode === 'Correction';
                push('bikri', { date: p.date || s.date, text: corr ? 'Correction se adjust' : `Paisa mila (${esc(p.mode || 'Cash')})`, note: inv + (corr ? ' · cashbook me nahi' : ''), jama: n(p.amount), link });
            });
            const adj = gross - og - paid - n(s.pendingAmount);
            if (adj > 0.5) push('bikri', { date: s.date, text: 'Chhoot / adjust', note: inv, jama: adj, link });
            else if (adj < -0.5) push('bikri', { date: s.date, text: 'Customer ko wapas / adjust', note: inv, nama: -adj, link });
        });
        (dbDeposits || []).filter(d => same(d.customerId, cid)).forEach(d => {
            const a = n(d.amount); if (!a) return;
            if (d.type === 'DUE_CORRECTION') push('bikri', { date: d.date, text: 'Baki (Correction)', note: d.note || '', nama: a, link: 'deposits.html' });
            if (d.type === 'ADV_CORRECTION') { const left = Math.max(0, a - n(d.appliedToBills)); if (left > 0.5) push('bikri', { date: d.date, text: 'Jama (Correction)', note: d.note || '', jama: left, link: 'deposits.html' }); }
            if (d.type === 'IN') push('jama', { date: d.date, text: `Jama kiya${d.mode ? ' (' + esc(d.mode) + ')' : ''}`, note: d.note || '', jama: a, link: 'deposits.html' });
            if (d.type === 'OUT') push('jama', { date: d.date, text: `Wapas diya / kaam me liya${d.mode ? ' (' + esc(d.mode) + ')' : ''}`, note: d.note || '', nama: a, link: 'deposits.html' });
        });

        // Girvi
        (dbLoans || []).filter(l => same(l.customerId, cid)).forEach(l => {
            const desc = `${esc(l.description || 'Girvi')}${l.ratePercent ? ' · ' + l.ratePercent + '%' : ''}${l.status === 'closed' ? ' · band' : ''}`;
            push('girvi', { date: l.date, text: 'Girvi diya', note: desc, nama: n(l.amount), link: 'loans.html' });
            (l.topUps || []).forEach(t => { if (n(t.amount) > 0) push('girvi', { date: t.date, text: 'Girvi par aur diya', note: esc(l.description || ''), nama: n(t.amount), link: 'loans.html' }); });
            (l.payments || []).forEach(p => {
                const pr = Math.abs(n(p.principalPaid)), by = Math.abs(n(p.interestPaid));
                if (pr <= 0 && by <= 0) return;
                push('girvi', { date: p.date, text: pr > 0 ? 'Mool wapas aaya' : 'Byaaj aaya', note: esc(l.description || ''), jama: pr, byaaj: by, link: 'loans.html' });
            });
        });

        // Order
        (dbOrders || []).filter(o => same(o.customerId, cid) && !o.isDeleted && o.status !== 'deleted' && (!o.jobType || o.jobType === 'Order')).forEach(o => {
            const nm = o.description || o.category || 'Order';
            const tag = `${esc(nm)}${o.invoiceNo ? ' · ' + esc(o.invoiceNo) : ''}`;
            const link = `orders.html?open=${encodeURIComponent(o.id)}`;
            let held = 0;
            const pays = Array.isArray(o.payments) ? o.payments.filter(p => n(p.amount) > 0) : [];
            if (pays.length) pays.forEach(p => { push('order', { date: p.date || o.orderDate, text: `Advance mila (${esc(p.mode || 'Cash')})`, note: tag, jama: n(p.amount), link }); held += n(p.amount); });
            else if (n(o.advancePaid) > 0) { push('order', { date: o.orderDate, text: 'Advance mila', note: tag, jama: n(o.advancePaid), link }); held += n(o.advancePaid); }
            const ogv = n(o.oldGoldAtOrder ? o.oldGoldAtOrder.value : o.oldGoldValue);
            if (ogv > 0) { push('order', { date: o.orderDate, text: 'Purana sona liya', note: tag + (o.oldGoldNet ? ` · ${n(o.oldGoldNet).toFixed(3)} g` : ''), jama: ogv, link }); held += ogv; }
            if (held <= 0) push('order', { date: o.orderDate, text: 'Order liya', note: tag + (n(o.grandTotal || o.estAmount) ? ' · ' + rs(n(o.grandTotal || o.estAmount)) : '') + ' · advance nahi', link, info: true });
            const billed = ['billed', 'delivered'].includes(o.status);
            if (billed && held > 0) {
                const bill = (dbSales || []).find(s => same(s.orderId, o.id) && s.status !== 'cancelled');
                push('order', { date: o.billedDate || (bill && bill.date) || o.dueDate || o.orderDate, text: `Bill me laga${bill && bill.invoiceNo ? ' (' + esc(bill.invoiceNo) + ')' : ''}`, note: tag, nama: held, link, late: true });
            }
            if (o.status === 'cancelled') {
                const ref = n(o.refundedAmount);
                if (ref > 0) push('order', { date: o.cancelledDate || o.updatedAt || o.orderDate, text: 'Cancel — paisa wapas', note: tag, nama: ref, link, late: true });
                if (o.oldGoldReturned && ogv > 0) push('order', { date: o.cancelledDate || o.orderDate, text: 'Cancel — purana sona wapas', note: tag, nama: ogv, link, late: true });
            }
        });

        // BC scheme
        (dbSchemes || []).filter(s => same(s.customerId, cid)).forEach(s => {
            let jama = 0;
            (s.ledger || []).forEach(m => { if (m.status === 'paid') { const a = n(m.amount || s.amount); jama += a; push('bc', { date: m.paidDate || m.expectedDate, text: `Kisht ${m.monthNumber || ''} jama${m.mode && m.mode !== '-' ? ' (' + esc(m.mode) + ')' : ''}`, note: `${rs(n(s.amount))}/mahina`, jama: a, link: 'schemes.html' }); } });
            if (s.status === 'redeemed' && jama > 0) push('bc', { date: s.redeemedDate || s.closedDate || s.updatedAt || s.startDate, text: 'Redeem — maal liya', note: '', nama: jama, link: 'schemes.html', late: true });
        });

        Object.values(R).forEach(a => a.sort((x, y) => x.t - y.t || (x.late ? 1 : 0) - (y.late ? 1 : 0) || (x.nama ? -1 : 1)));
        return R;
    }

    // ---------- UI ----------
    let CUR = null, ROWS = null, TAB = 'sab';
    function inject() {
        const st = document.createElement('style');
        st.textContent = `
        #ckModal .ck-box { background:#fff; width:96%; max-width:980px; height:94vh; border-radius:14px; display:flex; flex-direction:column; overflow:hidden; }
        .ck-head { padding:14px 16px; background:#111; color:#fff; display:flex; justify-content:space-between; align-items:flex-start; gap:10px; }
        .ck-head h3 { margin:0; font-size:1.15rem; color:#C5A059; }
        .ck-head small { color:#bbb; }
        .ck-head button { background:#333; color:#fff; border:none; border-radius:8px; padding:8px 12px; font-weight:700; cursor:pointer; font-family:inherit; }
        .ck-sum { display:grid; grid-template-columns:repeat(5,1fr); gap:8px; padding:10px 14px; background:#fafafa; border-bottom:1px solid #eee; }
        .ck-c { background:#fff; border:1px solid #e5e7eb; border-radius:10px; padding:8px 10px; cursor:pointer; border-left:4px solid var(--c); }
        .ck-c b { display:block; font-size:1.02rem; color:var(--c); }
        .ck-c span { font-size:.72rem; color:#6b7280; font-weight:600; }
        .ck-net { padding:8px 14px; font-size:.86rem; font-weight:700; border-bottom:1px solid #eee; display:flex; gap:16px; flex-wrap:wrap; }
        .ck-tabs { display:flex; gap:6px; overflow-x:auto; padding:10px 14px 6px; scrollbar-width:none; }
        .ck-tab { flex:0 0 auto; border:1px solid #e5e7eb; background:#fff; border-radius:999px; padding:7px 13px; font:600 .84rem 'Poppins',sans-serif; color:#4b5563; cursor:pointer; }
        .ck-tab.on { background:#111; color:#C5A059; border-color:#111; }
        .ck-tab i { margin-right:5px; }
        .ck-body { flex:1; overflow:auto; padding:0 14px 14px; }
        table.ck-t { width:100%; border-collapse:collapse; font-size:.85rem; }
        .ck-t .dt { font-size:.72rem; color:#9ca3af; font-weight:600; }
        .ck-t th { position:sticky; top:0; background:#f3f4f6; color:#4b5563; font-size:.72rem; text-transform:uppercase; padding:8px; text-align:left; border-bottom:1px solid #e5e7eb; z-index:1; }
        .ck-t td { padding:8px; border-bottom:1px solid #f1f1f1; vertical-align:top; }
        .ck-t tr.lk { cursor:pointer; } .ck-t tr.lk:hover td { background:#fffbeb; }
        .ck-t .r { text-align:right; white-space:nowrap; }
        .ck-t .j { color:#2e7d32; font-weight:700; } .ck-t .nm { color:#c62828; font-weight:700; }
        .ck-t .sub { font-size:.74rem; color:#6b7280; }
        .ck-t tfoot td { background:#fffde7; font-weight:800; border-top:2px solid #eee; }
        .ck-tag { display:inline-block; font-size:.66rem; font-weight:800; color:#fff; border-radius:4px; padding:1px 6px; margin-right:6px; vertical-align:middle; }
        .ck-empty { text-align:center; color:#9ca3af; padding:30px; }
        .ck-note { font-size:.74rem; color:#6b7280; padding:8px 2px; }
        @media (max-width:700px) { .ck-sum { grid-template-columns:repeat(3,1fr); gap:6px; padding:8px 10px; } .ck-c { padding:6px 8px; } .ck-c b { font-size:.9rem; } .ck-c span { font-size:.66rem; } table.ck-t { font-size:.8rem; } .ck-t td, .ck-t th { padding:7px 5px; } .ck-body { padding:0 8px 10px; } #ckModal .ck-box { width:100%; height:100vh; border-radius:0; } }
        @media print {
            body.ck-printing > *:not(#ckModal) { display:none !important; }
            body.ck-printing #ckModal { position:static !important; display:block !important; background:none !important; }
            body.ck-printing #ckModal .ck-box { height:auto; width:100%; max-width:none; box-shadow:none; }
            body.ck-printing .ck-head button, body.ck-printing .ck-tabs { display:none !important; }
            body.ck-printing .ck-body { overflow:visible; }
            body.ck-printing table.ck-t { min-width:0; font-size:10.5px; }
            body.ck-printing .ck-head { background:#fff; color:#000; border-bottom:2px solid #000; }
            body.ck-printing .ck-head h3 { color:#000; }
        }`;
        document.head.appendChild(st);
        const m = document.createElement('div');
        m.id = 'ckModal'; m.className = 'modal';
        m.innerHTML = `<div class="ck-box">
            <div class="ck-head"><div><h3 id="ckName"></h3><small id="ckSub"></small></div>
                <div style="display:flex; gap:6px;"><button onclick="printCustKhata()"><i class="fas fa-print"></i> Print</button><button onclick="closeCustKhata()" style="background:#c62828;">✕</button></div></div>
            <div class="ck-sum" id="ckSum"></div>
            <div class="ck-net" id="ckNet"></div>
            <div class="ck-tabs" id="ckTabs"></div>
            <div class="ck-body" id="ckBody"></div>
        </div>`;
        document.body.appendChild(m);
    }

    function totals(rows) { let j = 0, nm = 0, b = 0; rows.forEach(r => { j += n(r.jama); nm += n(r.nama); b += n(r.byaaj); }); return { j, nm, b, bal: nm - j }; }

    window.openCustKhata = function (id) {
        const c = (typeof aggregatedCustomers !== 'undefined' && aggregatedCustomers.find(x => same(x.id, id))) || (dbCustomers || []).find(x => same(x.id, id));
        if (!c) return;
        CUR = c; ROWS = buildRows(c.id); TAB = 'sab';
        document.getElementById('ckName').innerText = c.name + (c.nameHi ? '  ·  ' + c.nameHi : '');
        document.getElementById('ckSub').innerText = [c.mobile, c.city].filter(Boolean).join(' · ');
        const T = {}; Object.keys(ROWS).forEach(k => T[k] = totals(ROWS[k]));
        const udhari = Math.max(0, T.bikri.bal), girvi = Math.max(0, T.girvi.bal);
        const ordJ = Math.max(0, -T.order.bal), depJ = -T.jama.bal, bcJ = Math.max(0, -T.bc.bal);
        const card = (k, lbl, val, col) => `<div class="ck-c" style="--c:${col}" onclick="ckTab('${k}')"><span>${lbl}</span><b>${val}</b></div>`;
        document.getElementById('ckSum').innerHTML =
            card('bikri', 'Udhari baaki', rs(udhari) + (T.bikri.bal < -0.5 ? ' (jama ' + rs(-T.bikri.bal) + ')' : ''), '#c62828') +
            card('girvi', 'Girvi mool baaki', rs(girvi), '#00838f') +
            card('order', 'Order me jama', rs(ordJ), '#e65100') +
            card('jama', 'Deposit jama', rs(depJ), '#2e7d32') +
            card('bc', 'BC jama', rs(bcJ), '#7b1fa2');
        const lena = udhari + girvi, dena = ordJ + Math.max(0, depJ) + bcJ + (T.bikri.bal < 0 ? -T.bikri.bal : 0);
        document.getElementById('ckNet').innerHTML = `<span style="color:#c62828;">Customer se lena: ${rs(lena)}</span><span style="color:#2e7d32;">Customer ka jama (dena): ${rs(dena)}</span>${T.girvi.b ? `<span style="color:#00838f;">Ab tak byaaj aaya: ${rs(T.girvi.b)}</span>` : ''}`;
        renderTab();
        document.getElementById('ckModal').style.display = 'flex';
    };
    window.closeCustKhata = () => { document.getElementById('ckModal').style.display = 'none'; };
    window.ckTab = k => { TAB = k; renderTab(); };
    window.printCustKhata = () => {
        document.body.classList.add('ck-printing');
        const done = () => { document.body.classList.remove('ck-printing'); window.removeEventListener('afterprint', done); };
        window.addEventListener('afterprint', done);
        window.print();
        setTimeout(done, 1500);
    };

    function renderTab() {
        document.getElementById('ckTabs').innerHTML = TABS.map(t => {
            const cnt = t.k === 'sab' ? Object.values(ROWS).reduce((a, r) => a + r.length, 0) : ROWS[t.k].length;
            return `<button class="ck-tab${TAB === t.k ? ' on' : ''}" onclick="ckTab('${t.k}')"><i class="fas ${t.ic}"></i>${t.t} (${cnt})</button>`;
        }).join('');
        const body = document.getElementById('ckBody');
        const rowHtml = (r, cols) => `<tr class="${r.link ? 'lk' : ''}"${r.link ? ` onclick="location.href='${r.link}'"` : ''}>${cols}</tr>`;
        const jn = r => `<td class="r j">${n(r.jama) ? rs(r.jama) : ''}</td><td class="r nm">${n(r.nama) ? rs(r.nama) : ''}</td>`;
        const det = (r, tagK) => `<td><div class="dt">${dstr(r.t)}</div>${tagK ? `<span class="ck-tag" style="background:${TAG[tagK][1]}">${TAG[tagK][0]}</span>` : ''}<b>${r.text}</b>${r.note ? `<div class="sub">${esc(r.note).replace(/&amp;(#?\w+;)/g, '&$1')}</div>` : ''}</td>`;

        if (TAB === 'sab') {
            const all = [];
            Object.keys(ROWS).forEach(k => ROWS[k].forEach(r => all.push({ ...r, k })));
            all.sort((a, b) => b.t - a.t);
            if (!all.length) { body.innerHTML = '<div class="ck-empty">Is customer ka koi len-den nahi</div>'; return; }
            body.innerHTML = `<table class="ck-t"><thead><tr><th>Vivran</th><th class="r">Jama (+)</th><th class="r">Nama (−)</th></tr></thead><tbody>` +
                all.map(r => rowHtml(r, `${det(r, r.k)}${jn(r)}`)).join('') +
                `</tbody></table><div class="ck-note">Naya upar. Har cheez ka baaki uske apne tab me dekho (upar ke dabbe dabao). Kisi line pe tap karo to wo page khulega.</div>`;
            return;
        }
        const rows = ROWS[TAB];
        if (!rows.length) { body.innerHTML = `<div class="ck-empty">${TABS.find(t => t.k === TAB).t} ka koi len-den nahi</div>`; return; }
        const isG = TAB === 'girvi';
        // Baaki: Bikri/Girvi me "lena", baaki tab me "jama"
        const lenaType = TAB === 'bikri' || isG;
        let run = 0;
        const bt = (cls, v, w) => `<span class="${cls}">${rs(v)}</span><div class="dt">${w}</div>`;
        const balTxt = v => Math.abs(v) < 0.5 ? '₹0' : (v > 0 ? bt('nm', v, 'lena') : bt('j', v, 'jama'));
        body.innerHTML = `<table class="ck-t"><thead><tr><th>Vivran</th><th class="r">${isG ? 'Mool aaya (+)' : 'Jama (+)'}</th><th class="r">${isG ? 'Diya (−)' : 'Nama (−)'}</th>${isG ? '<th class="r">Byaaj</th>' : ''}<th class="r">${isG ? 'Mool baaki' : 'Baaki'}</th></tr></thead><tbody>` +
            rows.map(r => { run += n(r.nama) - n(r.jama); return rowHtml(r, `${det(r)}${jn(r)}${isG ? `<td class="r" style="color:#00838f;">${n(r.byaaj) ? rs(r.byaaj) : ''}</td>` : ''}<td class="r">${balTxt(run)}</td>`); }).join('') +
            `</tbody><tfoot><tr><td>KUL</td><td class="r j">${rs(totals(rows).j)}</td><td class="r nm">${rs(totals(rows).nm)}</td>${isG ? `<td class="r">${rs(totals(rows).b)}</td>` : ''}<td class="r">${balTxt(run)}</td></tr></tfoot></table>` +
            `<div class="ck-note">${{
                bikri: 'Nama = bill ki keemat (GST ke saath). Jama = purana sona, bill pe mila, baad me aaya paisa. Baaki = udhari.',
                girvi: 'Diya = girvi ka paisa. Mool aaya = wapas aaya mool. Byaaj alag column me (mool baaki me nahi ghatta).',
                order: 'Jama = advance / purana sona. Bill banne pe wo "Bill me laga" ho jata hai (Bikri tab me bill dikhta hai). Baaki = abhi chalu order me customer ka jama.',
                jama: 'Customer ka jama-kharchi (advance). Baaki = customer ka paisa hamare paas.',
                bc: 'BC kisht jama. Redeem pe maal me laga.'
            }[TAB]}</div>`;
    }

    window._ckBuild = buildRows;
    if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', inject); else inject();
})();
