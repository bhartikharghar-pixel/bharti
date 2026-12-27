/* 27 Dec (malik): Cashbook me har entry par 🗑, PIN ke saath. Rokad aur juda khaata dono ek saath theek.
 *  - Girvi jama / udhari jama: yahin se hatao, ya "📒 Purani book ka tha" (khaate me rahe, sirf rokad se nikle: old-book.js)
 *  - Kharcha, vyapari payment, salary, deposit: deleteManualTx (cashflow.html) + PIN
 *  - Bill / order / purchase / girvi diya / BC: sirf paisa hatane se maal bigdega, isliye wahi page khulta hai
 * App: data/CashLink.kt (dono ek jaise rakhna). */
(function () {
    const n = v => parseFloat(v) || 0, r2 = v => Math.round(v * 100) / 100, low = v => String(v || '').toLowerCase();
    const rs = v => '₹' + (Math.round(n(v) * 100) / 100).toLocaleString('en-IN');
    const esc = s => String(s == null ? '' : s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
    const day = v => { const d = new Date(v); return isNaN(d) ? '' : `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`; };
    const dmy = v => day(v).split('-').reverse().join('/');
    const mt = m => { const s = low(m); if (!s) return 'cash'; if (['upi', 'bank', 'card', 'online', 'cheque'].some(x => s.includes(x))) return 'bank'; if (['metal', 'system', 'wallet', 'udhari'].some(x => s.includes(x))) return 'none'; return 'cash'; };
    const eq = (a, b) => a != null && a !== '' && String(a) === String(b);
    const MON = ['jan', 'feb', 'mar', 'apr', 'may', 'jun', 'jul', 'aug', 'sep', 'oct', 'nov', 'dec'];
    /** note ki tareekh: "Cash Jama (27 Dec 2026) for Loan #4" */
    const noteDay = s => { const m = String(s || '').match(/\((\d{1,2}) ([A-Za-z]{3})[a-z]* (\d{4})\)/); const k = m ? MON.indexOf(m[2].toLowerCase()) : -1; return k < 0 ? '' : `${m[3]}-${String(k + 1).padStart(2, '0')}-${m[1].padStart(2, '0')}`; };

    async function pinOk(pin) {
        let cur = null;
        try { cur = await getSetting('security_pin'); } catch (e) { throw new Error('PIN check nahi hua, internet dekho'); }
        if (cur && cur.hash) {
            const buf = await crypto.subtle.digest('SHA-256', new TextEncoder().encode('bharti-pin:' + pin));
            return Array.from(new Uint8Array(buf)).map(b => b.toString(16).padStart(2, '0')).join('') === cur.hash;
        }
        return pin === '1234';
    }

    /** kis tarah ki entry: loanpay | due | plan (deleteManualTx) | open */
    function kindOf(tx) {
        const c = low(tx.category);
        if (tx.type === 'IN' && c.includes('loan') && !c.includes('top')) return 'loanpay';
        if (c.includes('loan')) return 'open';
        if (tx.type === 'IN' && /udhari jama|due recovery/.test(c)) return ((tx.settledUdhari || []).length || tx.advDepId) ? 'plan' : 'due';
        if (/sale|pos |order|repair|job cancel|purchase|merch|rate cut|scheme|bill (edit|extra)|old gold|refinery/.test(c)) return 'open';
        return 'plan';
    }

    // ---- girvi jama ----
    async function findLoan(tx) {
        const m = String(tx.note || '').match(/Loan #([\w-]+)/i); if (!m) return null;
        const l = (await getAllItems('loans')).filter(x => eq(x.loanNo, m[1]) || eq(x.id, m[1]));
        return l.find(x => eq(x.customerId, tx.customerId)) || l[0] || null;
    }
    const part = (p, k) => { const c = n(p.cashAmount), b = n(p.bankAmount); return c <= 0 && b <= 0 ? n(p.totalAmount || p.amount) : k === 'bank' ? b : c; };
    function findPay(l, tx) {
        const a = n(tx.amount), k = mt(tx.mode), nd = noteDay(tx.note), td = day(tx.date);
        const c = (l.payments || []).map((p, i) => ({ p, i })).filter(x => !x.p.oldBook && Math.abs(part(x.p, k) - a) < 0.01);
        return [x => x.p.date === tx.date, x => nd && day(x.p.date) === nd, x => day(x.p.date) === td].map(f => c.filter(f)[0]).find(Boolean) || (c.length === 1 ? c[0] : null);
    }
    /** girvi ki copy jisme ye jama hata (ya purani book ka) */
    function loanWithout(l0, i, tx, old) {
        const l = JSON.parse(JSON.stringify(l0)), p = l.payments[i], a = n(tx.amount), left = r2(n(p.totalAmount || p.amount) - a), was = l.status;
        const op = old ? [Object.assign(BJOld.loanPay(p.date, a), left <= 0.004 && p.discountDays ? { discountDays: p.discountDays } : {})] : [];
        if (left <= 0.004) l.payments.splice(i, 1, ...op);
        else { p.totalAmount = left; if (mt(tx.mode) === 'bank') p.bankAmount = 0; else p.cashAmount = 0; l.payments.splice(i + 1, 0, ...op); }
        recalculateLoanLedger(l);
        if (l.status !== 'closed') { l.closeDate = null; if (was === 'closed') { l.releaseWt = null; l.releaseWtAt = null; } }
        return l;
    }

    // ---- udhari jama ----
    const DUE_NOTES = ['Khata Auto-Settlement', 'Girvi page se due jama', 'Due Payment', 'Cashbook Udhari Recovery', 'Ledger Settlement'];
    async function findDue(tx) {
        const [sales, deps, custs] = await Promise.all([getAllItems('sales'), getAllItems('deposits'), getAllItems('customers')]);
        const a = n(tx.amount), k = mt(tx.mode);
        let ids = [];
        if (tx.customerId) ids = [String(tx.customerId)];
        else { const m = String(tx.note || '').match(/payment from (.+)$/i); if (m) ids = custs.filter(c => low(c.name).trim() === low(m[1]).trim()).map(c => String(c.id)); }
        const mode = m => mt(m) === k, out = [];
        const pool = tx.saleId ? sales.filter(s => eq(s.id, tx.saleId)) : sales.filter(s => ids.includes(String(s.customerId)));
        const g = {};
        const put = (cid, date, note, row) => { const key = cid + '|' + date + '|' + note; (g[key] = g[key] || { date, bills: [], dep: null, sum: 0 }); return g[key]; };
        const ss = (tx.settledSales || []).map(x => String(x.saleId) + '|' + x.date + '|' + n(x.amount));
        pool.filter(s => s.status !== 'cancelled').forEach(s => (s.payments || []).forEach((p, i) => {
            if (!p || p.oldBook || !mode(p.mode) || !DUE_NOTES.includes(p.note)) return;
            if (ss.length && !ss.includes(String(s.id) + '|' + p.date + '|' + n(p.amount))) return;
            const x = put(ids.length || !s.customerId ? String(s.customerId) : '', p.date, p.note); x.bills.push({ s, i, a: n(p.amount) }); x.sum += n(p.amount);
        }));
        if (!tx.saleId && !ss.length) deps.filter(d => d.type === 'IN' && d.note === 'Advance deposit via Khata page' && ids.includes(String(d.customerId)) && mode(d.mode)).forEach(d => {
            const x = put(String(d.customerId), d.date, 'Khata Auto-Settlement'); if (!x.dep) { x.dep = d; x.sum += n(d.amount); }
        });
        Object.values(g).forEach(x => {
            if (Math.abs(x.sum - a) < 0.01) out.push(x);
            else if (tx.saleId || x.bills.length > 1) { const b = x.bills.find(y => Math.abs(y.a - a) < 0.01); if (b) out.push({ date: x.date, bills: [b], dep: null, sum: a }); } // ek hi pal me do alag jama
        });
        const td = day(tx.date);
        return out.find(x => x.date === tx.date) || out.find(x => day(x.date) === td) || (out.length === 1 && day(out[0].date) < td ? out[0] : null);
    }
    const canOldBill = b => b.s.isOldKhataEntry || day(b.s.date) !== day((b.s.payments[b.i] || {}).date);

    /** kaunsa page kholna hai */
    async function target(tx) {
        const c = low(tx.category), note = String(tx.note || '').toUpperCase();
        const hit = (l, f) => l.filter(x => x[f] && note.includes(String(x[f]).toUpperCase())).sort((a, b) => String(b[f]).length - String(a[f]).length)[0];
        if (c.includes('loan')) { const l = await findLoan(tx); return l ? { url: 'loans.html?open=' + encodeURIComponent(l.id), t: 'Girvi kholo', w: c.includes('top') ? 'Ye girvi par diya extra paisa hai. Girvi khol kar wahan se theek karo.' : 'Ye girvi me diya paisa hai. Ise hatane ke liye poori girvi hatani padegi: girvi kholo aur 🗑 Delete dabao. Uski cashbook entry bhi hat jayegi.' } : null; }
        if (/order|repair|job cancel/.test(c)) { const os = await getAllItems('orders'), o = os.find(x => eq(x.id, tx.orderId)) || hit(os, 'invoiceNo'); return { url: 'orders.html' + (o ? '?open=' + encodeURIComponent(o.id) : ''), t: 'Order kholo', w: 'Ye order / repair ka paisa hai. Sirf paisa hatane se order ka hisaab bigad jayega. Order khol kar wahan se cancel ya delete karo.' }; }
        if (/purchase|merch|rate cut/.test(c)) return { url: /purchase/.test(c) ? 'purchases.html' : 'merchants.html', t: /purchase/.test(c) ? 'Purchase page kholo' : 'Vyapari page kholo', w: 'Ye purchase / vyapari ke hisaab ka paisa hai. Wahan se hatao, tabhi maal aur khaata dono theek rahenge.' };
        if (c.includes('scheme')) return { url: 'schemes.html', t: 'BC page kholo', w: 'Ye BC scheme ka paisa hai. BC page par scheme khol kar wahan se theek karo.' };
        if (/old gold|refinery/.test(c)) return { url: 'oldgold.html', t: 'Purana sona page kholo', w: 'Ye purane sone ka paisa hai. Wahan se hatao, tabhi sona aur paisa dono theek rahenge.' };
        const ss = await getAllItems('sales'), s = ss.find(x => eq(x.id, tx.saleId) || eq(x.id, tx.refId)) || hit(ss, 'invoiceNo');
        return { url: 'sales.html' + (s ? '?show=' + encodeURIComponent(s.id) : ''), t: 'Bill kholo', w: 'Ye bill ka paisa hai. Sirf paisa hatane se maal ka hisaab bigad jayega. Bill khol kar cancel karo, ya bill edit me jama theek karo.' };
    }

    /** { kind, lines, warn, del, old, open } */
    async function look(tx) {
        const kind = kindOf(tx), a = n(tx.amount), o = { tx, kind, lines: [], warn: [], del: true, old: false, open: null };
        o.lines.push(`Rokad (${mt(tx.mode) === 'bank' ? 'Bank' : 'Cash'}): ${rs(a)} ${tx.type === 'IN' ? 'kam ho jayega' : 'wapas badh jayega'}`);
        if (kind === 'loanpay') {
            const l = await findLoan(tx), h = l && findPay(l, tx);
            if (!l) o.warn.push('Iski girvi ab nahi hai (hat chuki). Sirf rokad theek hogi.');
            else if (!h) { o.warn.push(`Girvi #${l.loanNo || l.id} ke khaate me ye jama nahi mila (shayad badal chuka hai). Sirf rokad theek hogi, girvi ka khaata khud dekh lena.`); o.open = { url: 'loans.html?open=' + encodeURIComponent(l.id), t: 'Girvi kholo' }; }
            else {
                const now = JSON.parse(JSON.stringify(l)); recalculateLoanLedger(now); const x = loanWithout(l, h.i, tx, false);
                o.loan = l; o.old = true;
                o.lines.push(`Girvi #${l.loanNo || l.id}: baaki ${rs(Math.max(0, loanNetPayable(now).net))} se ${rs(Math.max(0, loanNetPayable(x).net))}, byaaj dobara ginega`);
                if (l.status === 'closed' && x.status !== 'closed') o.warn.push('Ye girvi band ho chuki hai. Hatane par wapas chalu ho jayegi.');
            }
        } else if (kind === 'due') {
            const g = await findDue(tx);
            if (!g) o.warn.push('Is jama ka bill nahi mila. Sirf rokad theek hogi, grahak ki udhari khud dekh lena.');
            else {
                o.due = g; o.old = !g.dep && g.bills.length > 0 && g.bills.every(canOldBill);
                g.bills.forEach(b => o.lines.push(`Bill ${b.s.invoiceNo || b.s.id}: udhari ${rs(b.a)} wapas badhegi`));
                if (g.dep) o.lines.push(`Grahak ka advance ${rs(g.dep.amount)} hatega`);
            }
        } else if (kind === 'open') {
            const t = await target(tx);
            if (t) { o.open = t; o.del = false; o.lines = [t.w]; } else o.warn.push('Iski girvi ab nahi hai (hat chuki). Sirf rokad theek hogi.');
        }
        return o;
    }

    /** khaata pehle, rokad aakhir me (beech me ruke to dobara dabana safe) */
    async function apply(id, old) {
        const tx = await getItem('cashflow', id); if (!tx) throw new Error('Entry nahi mili (shayad pehle hi hat chuki)');
        if (typeof _cashflowLockBlock === 'function') await _cashflowLockBlock('cashflow', tx, null); // lock din: khud batata hai
        const o = await look(tx);
        if (!o.del || (old && !o.old)) throw new Error('Ye yahan se nahi ho sakta');
        if (o.loan) { const l = await getItem('loans', o.loan.id), h = findPay(l, tx); if (!h) throw new Error('Girvi abhi badal gayi, dobara dabao'); await updateItem('loans', loanWithout(l, h.i, tx, old)); }
        if (o.due) {
            for (const b of o.due.bills) {
                const s = await getItem('sales', b.s.id), p0 = b.s.payments[b.i];
                const i = (s.payments || []).findIndex(p => p && !p.oldBook && p.date === p0.date && p.note === p0.note && p.mode === p0.mode && n(p.amount) === n(p0.amount));
                if (i < 0) throw new Error('Bill abhi badal gaya, dobara dabao');
                if (old) s.payments[i] = { mode: BJOld.MODE, amount: b.a, date: p0.date, note: 'Purani book ka jama (daybook me nahi)', oldBook: true };
                else { s.payments.splice(i, 1); s.pendingAmount = r2(n(s.pendingAmount) + b.a); s.paidAmount = r2(n(s.paidAmount) - b.a); }
                await updateItem('sales', s);
            }
            if (o.due.dep) { await undoUdhariAdjusts(o.due.dep.id, null); await deleteItem('deposits', o.due.dep.id); }
        }
        await deleteItem('cashflow', tx.id);
    }

    // ---- dabba ----
    function box(html) {
        let b = document.getElementById('bjHatao');
        if (!b) { b = document.createElement('div'); b.id = 'bjHatao'; b.style.cssText = 'position:fixed;inset:0;background:rgba(0,0,0,.6);z-index:100000;display:flex;align-items:center;justify-content:center;padding:16px;'; document.body.appendChild(b); }
        b.innerHTML = `<div style="background:#fff;color:#1e293b;border-radius:14px;max-width:440px;width:100%;max-height:86vh;overflow:auto;padding:18px;font-size:.95rem;">${html}</div>`;
        return b;
    }
    const close = () => { const b = document.getElementById('bjHatao'); if (b) b.remove(); };
    const BTN = 'width:100%;border:0;border-radius:10px;padding:12px;font-weight:700;font-family:inherit;font-size:.95rem;cursor:pointer;margin-top:8px;';
    const PIN = '<input id="bjPin" type="password" inputmode="numeric" maxlength="8" placeholder="Security PIN" autocomplete="off" style="width:100%;padding:11px;border:1px solid #cbd5e1;border-radius:10px;margin-top:12px;font-size:1rem;box-sizing:border-box;"><div id="bjPinErr" style="color:#dc2626;font-size:.85rem;min-height:18px;margin-top:4px;"></div>';
    const errMsg = m => { const e = document.getElementById('bjPinErr'); if (e) e.textContent = m; };

    /** deleteManualTx ke liye: sirf PIN. true = sahi */
    function askPin() {
        return new Promise(res => {
            box(`<b>Hatane ke liye PIN daalo</b>${PIN}<button id="bjPinGo" style="${BTN}background:#dc2626;color:#fff;">🗑 Hatao</button><button id="bjPinNo" style="${BTN}background:#f1f5f9;color:#334155;">Nahi</button>`);
            const go = async () => { try { if (await pinOk(document.getElementById('bjPin').value.trim())) { close(); res(true); } else errMsg('Galat PIN'); } catch (e) { errMsg(e.message); } };
            document.getElementById('bjPinGo').onclick = go; document.getElementById('bjPin').onkeydown = e => { if (e.key === 'Enter') go(); };
            document.getElementById('bjPinNo').onclick = () => { close(); res(false); }; document.getElementById('bjPin').focus();
        });
    }

    async function open(ids) {
        if (ids.length > 1) { // ek line me kai entry judi hain
            const rows = (await Promise.all(ids.map(i => getItem('cashflow', i)))).filter(Boolean);
            box(`<b>Is line me ${rows.length} entry hain. Kaunsi?</b>` + rows.map((r, k) => `<button data-k="${k}" style="${BTN}background:#f8fafc;color:#1e293b;border:1px solid #e2e8f0;text-align:left;">${r.type === 'IN' ? '+' : '−'}${rs(r.amount)} • ${esc(r.mode)}<div style="font-weight:400;font-size:.82rem;color:#64748b;">${esc(r.note || r.category)}</div></button>`).join('') + `<button id="bjNo" style="${BTN}background:#f1f5f9;color:#334155;">Band karo</button>`);
            document.querySelectorAll('#bjHatao [data-k]').forEach(b => { b.onclick = () => open([rows[+b.dataset.k].id]); });
            document.getElementById('bjNo').onclick = close; return;
        }
        const id = ids[0]; box('Dekh raha hoon…');
        let tx, o;
        try {
            tx = await getItem('cashflow', id);
            if (!tx) { close(); showToast('Entry nahi mili (shayad pehle hi hat chuki)', 'error'); return loadMasterLedger(); }
            if (kindOf(tx) === 'plan') { close(); return deleteManualTx(id); }
            o = await look(tx);
        } catch (e) { console.error(e); close(); return showToast('Jaanch nahi hui. Internet dekho.', 'error'); }
        box(`<div style="font-weight:700;font-size:1.05rem;">${rs(tx.amount)} • ${esc(tx.category)}</div><div style="color:#64748b;font-size:.85rem;margin:2px 0 10px;">${dmy(tx.date)} • ${esc(tx.note)}</div>
            ${o.del ? '<b>Hatane par:</b>' : ''}<ul style="margin:6px 0 0;padding-left:18px;line-height:1.5;">${o.lines.map(x => `<li>${esc(x)}</li>`).join('')}</ul>
            ${o.warn.map(x => `<div style="background:#fffbeb;color:#92400e;border-radius:8px;padding:8px 10px;margin-top:8px;font-size:.87rem;">⚠️ ${esc(x)}</div>`).join('')}
            ${o.del ? PIN + `<button id="bjDel" style="${BTN}background:#dc2626;color:#fff;">🗑 Hatao</button>` : ''}
            ${o.del && o.old ? `<button id="bjOldB" style="${BTN}background:#f5f3ff;color:#5b21b6;border:1px solid #c4b5fd;">📒 Purani book ka tha<div style="font-weight:400;font-size:.8rem;">khaate me jama rahega, sirf rokad se niklega</div></button>` : ''}
            ${o.open ? `<button id="bjGo" style="${BTN}background:#0f172a;color:#fff;">${esc(o.open.t)}</button>` : ''}
            <button id="bjNo" style="${BTN}background:#f1f5f9;color:#334155;">Nahi</button>`);
        const $ = i => document.getElementById(i); let busy = false;
        const run = old => async () => {
            if (busy) return; busy = true; errMsg('');
            try {
                if (!(await pinOk($('bjPin').value.trim()))) { errMsg('Galat PIN'); return; }
                errMsg('Ho raha hai…'); await apply(id, old); close();
                showToast(old ? 'Rokad se nikal gaya, khaate me purani book ke naam se hai' : 'Entry aur juda hisaab theek ho gaya', 'success'); loadMasterLedger();
            } catch (e) { console.error(e); errMsg(/lock hai/.test(e.message) ? 'Ye din lock hai. Pehle Quick page par unlock karo.' : (e.message || 'Nahi hua. Dobara karo.')); }
            finally { busy = false; }
        };
        if ($('bjDel')) $('bjDel').onclick = run(false); if ($('bjOldB')) $('bjOldB').onclick = run(true);
        if ($('bjGo')) $('bjGo').onclick = () => { location.href = o.open.url; }; $('bjNo').onclick = () => { if (!busy) close(); };
    }
    window.CashHatao = { open, askPin, look, apply, kindOf };
})();
