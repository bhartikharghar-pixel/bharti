// =====================================================================
// voice-pay.js — mic se "Sunil ko 5000 diye" / "Ratan Kishan ji ko 50000 diye" / "Ratan Kishan ji ne 20000 diye"
//  - customer: purana customer hi dhoondhta hai (naya nahi banata). Customer ko diye = cashflow OUT.
//  - vyapari : sirf purana vyapari (kabhi naya nahi). merchants.html jaisa: merchant_payments + cashflow + balance.
// Naam kisi bhi script/spelling me ho, pehle seedha milan, phir Gemini se milan.
// Zaroori: db.js (getAllItems/addItem/getItem/updateItem). Gemini ke liye gemini-lite.js.
// window.BJVoicePay.open({party_type:'customer'|'merchant'|null, party_name, amount, mode:'c'|'b'|null, direction:'OUT'|'IN'})
// =====================================================================
(function () {
    if (window.BJ_SALESMAN) return;
    if (window.BJVoicePay) return;
    const esc = s => String(s == null ? '' : s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
    const $ = id => document.getElementById(id);
    const G = () => window.BJGemini;
    const inr = n => '₹' + Math.round(Number(n) || 0).toLocaleString('en-IN');
    let st = null;

    // ---- naam milan ----
    const norm = s => String(s || '').toLowerCase()
        .replace(/\b(ji|shri|shree|sri|mr|mrs|seth|sheth|bhai|bhaiya|sir|madam)\b/g, ' ')
        .replace(/\b(जी|श्री|सेठ|भाई|भैया)\b/g, ' ')
        .replace(/[^a-z0-9ऀ-ॿ ]/g, ' ').replace(/\s+/g, ' ').trim();
    function exact(name, list) {
        const n = norm(name); if (!n) return [];
        const eq = list.filter(x => norm(x.name) === n || (x.nameHi && norm(x.nameHi) === n));
        if (eq.length) return eq;
        return list.filter(x => { const a = norm(x.name), b = norm(x.nameHi); return (a && (a.includes(n) || n.includes(a))) || (b && (b.includes(n) || n.includes(b))); });
    }
    const MATCH_PROMPT = `Below is a name spoken by the shop owner and a list of existing parties (id|name). Find the party who is the SAME person/firm, ignoring script (Devanagari/Marathi/Roman), spelling variants, honorifics like "ji", and word order. If there is no confident single match, return null.
Return ONLY JSON: {"id": "<party id or null>"}`;
    async function aiMatch(name, list) {
        if (!name || !G() || !G().hasKey() || !list.length) return null;
        try {
            const l = list.slice(0, 5000).map(c => String(c.id) + '|' + String(c.name || '').replace(/\s+/g, ' ').trim()).join('\n');
            const r = await G().ask([{ text: MATCH_PROMPT + '\nSpoken name: ' + name + '\nParties:\n' + l }]);
            return r && r.id ? (list.find(c => String(c.id) === String(r.id)) || null) : null;
        } catch (e) { return null; }
    }
    async function find(name, list) {
        const ex = exact(name, list);
        if (ex.length === 1) return ex[0];
        if (ex.length > 1) { const a = await aiMatch(name, ex); return a || ex[0]; }
        return await aiMatch(name, list);
    }

    // ---- UI ----
    function css() {
        if ($('vpCss')) return;
        const s = document.createElement('style'); s.id = 'vpCss';
        s.textContent = `
        #vpModal { display:none; position:fixed; inset:0; background:rgba(0,0,0,.75); z-index:2750; align-items:center; justify-content:center; font-family:'Poppins',sans-serif; }
        #vpModal .vp-box { width:94%; max-width:460px; max-height:92vh; overflow-y:auto; background:#fff; border-radius:14px; padding:16px; position:relative; color:#1e293b; box-sizing:border-box; }
        #vpModal * { box-sizing:border-box; }
        #vpModal .vp-x { position:absolute; right:10px; top:6px; border:none; background:none; font-size:1.8rem; color:#64748b; cursor:pointer; }
        #vpModal h3 { margin:0 0 10px; color:#7c2d12; font-size:1.05rem; }
        #vpModal label { display:block; font-size:.72rem; font-weight:700; color:#64748b; margin:9px 0 3px; }
        #vpModal input, #vpModal select { width:100%; min-width:0; padding:9px; border:1px solid #cbd5e1; border-radius:8px; font-size:.95rem; font-family:inherit; background:#fff; }
        #vpModal .vp-seg { display:flex; gap:6px; }
        #vpModal .vp-seg button { flex:1; padding:9px; border:1.5px solid #cbd5e1; border-radius:8px; background:#fff; font:700 .85rem 'Poppins',sans-serif; cursor:pointer; }
        #vpModal .vp-seg button.on { background:#7c2d12; color:#fff; border-color:#7c2d12; }
        #vpModal .vp-found { background:#f0fdf4; border:1px solid #bbf7d0; border-radius:8px; padding:9px; font-size:.9rem; margin-top:8px; }
        #vpModal .vp-no { background:#fef2f2; border:1px solid #fecaca; color:#b91c1c; border-radius:8px; padding:9px; font-size:.85rem; margin-top:8px; }
        #vpModal .vp-list { max-height:170px; overflow-y:auto; border:1px solid #e2e8f0; border-radius:8px; margin-top:6px; }
        #vpModal .vp-list div { padding:9px; border-bottom:1px solid #f1f5f9; cursor:pointer; font-size:.9rem; }
        #vpModal .vp-ok { width:100%; margin-top:14px; border:none; border-radius:10px; padding:13px; font:800 1rem 'Poppins',sans-serif; color:#fff; background:#16a34a; cursor:pointer; }
        #vpModal .vp-ok:disabled { background:#94a3b8; }`;
        document.head.appendChild(s);
    }
    function ui() {
        if ($('vpModal')) return; css();
        const o = document.createElement('div'); o.id = 'vpModal';
        o.innerHTML = '<div class="vp-box"><button class="vp-x" type="button" onclick="BJVoicePay.close()">&times;</button><div id="vpBody"></div></div>';
        document.body.appendChild(o);
    }

    // Customer se mile: sabse purane baki bill se kaato
    function alloc(s) {
        const out = []; let left = Math.round(Number(s.amount) || 0);
        (s.dues || []).forEach(d => { if (left <= 0) return; const take = Math.min(left, Math.round(d.due)); if (take > 0) { out.push({ sale: d.sale, take, due: d.due }); left -= take; } });
        return { rows: out, left };
    }
    function loadDues(s) {
        const cid = s.party.id; s.duesFor = String(cid); s.dues = null;
        getAllItems('sales').then(all => {
            if (!st || st !== s || !s.party || String(s.party.id) !== String(cid)) return;
            s.dues = (all || []).filter(x => x && String(x.customerId) === String(cid) && (parseFloat(x.pendingAmount) || 0) > 0.5)
                .sort((a, b) => new Date(a.date || 0) - new Date(b.date || 0)).map(x => ({ sale: x, due: parseFloat(x.pendingAmount) || 0 }));
            render();
        }).catch(() => { if (st === s) { s.dues = []; render(); } });
    }
    function render() {
        const s = st;
        if (s.type === 'customer' && s.dir === 'IN' && s.party && s.duesFor !== String(s.party.id)) loadDues(s); const isM = s.type === 'merchant';
        const who = isM ? 'Vyapari' : 'Customer';
        const dirTxt = s.dir === 'OUT' ? 'Diye (OUT)' : 'Mile (IN)';
        let pick;
        if (s.party) pick = `<div class="vp-found">✅ ${who}: <b>${esc(s.party.name)}</b>${s.party.mobile ? ' · ' + esc(s.party.mobile) : ''} <button type="button" style="border:none;background:none;color:#7c2d12;font-weight:700;text-decoration:underline;cursor:pointer" onclick="BJVoicePay.change()">Dusra chuno</button></div>`;
        else pick = `<div class="vp-no">❌ "${esc(s.spoken)}" naam ka purana ${who.toLowerCase()} nahi mila (${isM ? 'vyapari kabhi naya nahi banega' : 'naya customer nahi banega'}). Neeche se chuno.</div>`;
        if (!s.party || s.choosing) {
            pick += `<input id="vpQ" placeholder="${who} ka naam likho..." oninput="BJVoicePay.filter(this.value)" style="margin-top:8px"><div class="vp-list" id="vpList"></div>`;
        }
        $('vpBody').innerHTML = `<h3>${s.dir === 'OUT' ? '💸 Paise diye' : '💰 Paise mile'}</h3>
            <div class="vp-seg"><button type="button" class="${!isM ? 'on' : ''}" onclick="BJVoicePay.setType('customer')">Customer</button><button type="button" class="${isM ? 'on' : ''}" onclick="BJVoicePay.setType('merchant')">Vyapari</button></div>
            <div class="vp-seg" style="margin-top:6px"><button type="button" class="${s.dir === 'OUT' ? 'on' : ''}" onclick="BJVoicePay.setDir('OUT')">Diye (OUT)</button><button type="button" class="${s.dir === 'IN' ? 'on' : ''}" onclick="BJVoicePay.setDir('IN')">Mile (IN)</button></div>
            ${pick}
            <div id="vpDues">${duesHtml(s)}</div>
            <label>Raqam (₹)</label><input id="vpAmt" type="number" inputmode="decimal" value="${s.amount || ''}" oninput="BJVoicePay.amt(this.value)">
            <label>Kaise</label><select id="vpMode" onchange="BJVoicePay.mode(this.value)">${['Cash', 'UPI', 'Bank Transfer', 'Card'].map(m => `<option${m === s.mode ? ' selected' : ''}>${m}</option>`).join('')}</select>
            <div id="vpErr" class="vp-no" style="display:none"></div>
            <button type="button" class="vp-ok" id="vpOk" onclick="BJVoicePay.confirm()" ${s.party && s.amount > 0 ? '' : 'disabled'}>✅ Confirm: ${inr(s.amount)} ${esc(dirTxt)}</button>`;
        if ($('vpList')) fillList('');
    }
    function duesHtml(s) {
        if (!(s.type === 'customer' && s.dir === 'IN' && s.party)) return '';
        if (s.dues == null) return '<div class="vp-found" style="background:#f8fafc;border-color:#e2e8f0">⏳ Baki bill dekh raha hoon...</div>';
        if (!s.dues.length) return '<div class="vp-found" style="background:#fffbeb;border-color:#fde68a">Is customer ka koi baki bill nahi hai. Paisa sirf Day Book mein IN likhega.</div>';
        const a = alloc(s);
        const tot = s.dues.reduce((x, d) => x + d.due, 0);
        const lines = a.rows.map(x => `Bill #${esc(x.sale.invoiceNo || x.sale.id)}: ${inr(x.take)} (baki ${inr(x.due)})`).join('<br>');
        return `<div class="vp-found" style="background:#eff6ff;border-color:#bfdbfe">Kul baki: <b>${inr(tot)}</b>${lines ? '<br>' + lines : ''}${a.left > 0 ? `<br><span style="color:#b45309">${inr(a.left)} baki se zyada hai. Save par poochhunga: customer ke advance (jama) me rakhein?</span>` : ''}</div>`;
    }
    function fillList(q) {
        const L = $('vpList'); if (!L) return;
        const list = st.type === 'merchant' ? st.merchants : st.customers;
        const n = norm(q);
        const rows = (n ? list.filter(x => norm(x.name).includes(n) || norm(x.nameHi).includes(n) || String(x.mobile || '').includes(q)) : list).slice(0, 40);
        L.innerHTML = rows.length ? rows.map(x => `<div data-id="${esc(x.id)}">${esc(x.name)}${x.mobile ? ' · <small>' + esc(x.mobile) + '</small>' : ''}</div>`).join('') : '<div style="color:#94a3b8">Koi nahi mila</div>';
        L.onclick = e => { const d = e.target.closest('div[data-id]'); if (!d) return; st.party = list.find(x => String(x.id) === d.getAttribute('data-id')) || null; st.choosing = false; render(); };
    }
    function showErr(m) { const e = $('vpErr'); if (!e) return; e.style.display = m ? '' : 'none'; e.innerText = m || ''; }

    async function open(p) {
        ui();
        $('vpModal').style.display = 'flex';
        $('vpBody').innerHTML = '<div style="padding:30px;text-align:center;font-weight:700;color:#7c2d12">⏳ Party dhoondh raha hoon...</div>';
        let customers = [], merchants = [];
        try { [customers, merchants] = await Promise.all([getAllItems('customers'), getAllItems('merchants')]); }
        catch (e) { $('vpBody').innerHTML = '<div class="vp-no">Internet check karo, list nahi aayi.</div>'; return; }
        customers = (customers || []).filter(c => c && c.name); merchants = (merchants || []).filter(m => m && m.name);
        const mode = String(p.mode || '').toLowerCase() === 'b' ? 'Bank Transfer' : 'Cash';
        st = { type: p.party_type === 'merchant' ? 'merchant' : 'customer', dir: p.direction === 'IN' ? 'IN' : 'OUT', spoken: p.party_name || '', amount: Math.round(Number(p.amount) || 0), mode, customers, merchants, party: null, busy: false };
        // party_type pata na ho to pehle vyapari me, phir customer me dhoondho
        if (p.party_type !== 'customer' && p.party_type !== 'merchant') {
            const m = await find(st.spoken, merchants);
            if (m) { st.type = 'merchant'; st.party = m; }
            else { const c = await find(st.spoken, customers); if (c) { st.type = 'customer'; st.party = c; } }
        } else {
            st.party = await find(st.spoken, st.type === 'merchant' ? merchants : customers);
        }
        render();
    }

    async function confirmSave() {
        const s = st; if (!s || s.busy || !s.party) return;
        const amt = Math.round(Number(s.amount) || 0);
        if (amt <= 0) return showErr('Raqam daalo.');
        s.busy = true; $('vpOk').disabled = true; showErr('');
        const now = new Date().toISOString();
        try {
            if (s.type === 'merchant') {
                const m = s.party, dir = s.dir, mult = dir === 'OUT' ? -1 : 1;
                // pehle cashbook (din-lock ho to yahin ruk jayega), phir vyapari ka khata
                await addItem('cashflow', { date: now, type: dir, mode: s.mode, merchantId: m.id, merchantName: m.name, partyName: m.name, category: 'Merchant Settlement', amount: amt, note: `Ledger Settlement - ${m.name} (ID #${m.merchantNo ? 'V-' + m.merchantNo : m.id})`, viaVoice: true });
                await addItem('merchant_payments', { merchantId: m.id, merchantName: m.name, purchaseId: '', amount: amt, cash: amt, gold: 0, metal: 'Gold', goldType: 'unfixed', rate: 0, paymentType: dir, inventoryId: null, inventoryBarcode: null, purity: '', purityPercent: 0, wasPending: false, originalGrossWt: 0, date: now, mode: s.mode });
                const fresh = await getItem('merchants', m.id);
                if (fresh) { fresh.balance = (parseFloat(fresh.balance) || 0) + amt * mult; await updateItem('merchants', fresh.id, fresh); }
            } else {
                const c = s.party;
                if (s.dir === 'IN') {
                    if (s.dues == null) { s.busy = false; $('vpOk').disabled = false; return showErr('Baki bill abhi load ho rahe hain, 2 second ruk ke dobara dabao.'); }
                    const a = alloc(s);
                    if (!s.dues.length) {
                        await addItem('cashflow', { date: now, type: 'IN', mode: s.mode, category: 'Customer Se Mile', amount: amt, customerId: c.id, customerName: c.name, partyName: c.name, note: `Customer se mile - ${c.name}`, isManual: true, viaVoice: true });
                    } else {
                        // Taaza bill se kaat ka hisaab (ek hi cashbook row, settledSales ke saath - delete par bill wapas baki)
                        const plan = []; let left = amt;
                        for (const x of a.rows) {
                            const sale = await getItem('sales', x.sale.id); if (!sale) continue;
                            const due = parseFloat(sale.pendingAmount) || 0; const take = Math.min(x.take, Math.round(due), left);
                            if (take <= 0) continue;
                            plan.push({ sale, due, take }); left -= take;
                        }
                        if (left > 0 && !window.confirm(`${inr(left)} zyada hai. Ise customer ke advance (jama) me rakh doon?\n\nCancel = ruko, raqam theek karni hai`)) {
                            s.busy = false; $('vpOk').disabled = false; return showErr('Kuch save nahi hua. Raqam theek karke dobara dabao.');
                        }
                        const bills = plan.map(p => p.sale.invoiceNo || p.sale.id).join(', ');
                        // pehle cashbook (din-lock ho to yahin ruk jayega), phir bill aur advance
                        const cfRow = { date: now, type: 'IN', mode: s.mode, category: 'Purani Udhari Jama', amount: amt, customerId: c.id, customerName: c.name, partyName: c.name, settledSales: plan.map(p => ({ saleId: p.sale.id, amount: p.take, date: now })), note: `Purani Udhari Jama from ${c.name}${bills ? ` (Bill #${bills})` : ''}${left > 0 ? ` (Advance ${inr(left)})` : ''}`, isManual: true, viaVoice: true };
                        if (plan.length === 1) cfRow.saleId = plan[0].sale.id;
                        const cfId = await addItem('cashflow', cfRow);
                        for (const p of plan) {
                            const sale = p.sale;
                            sale.pendingAmount = Math.max(0, Math.round((p.due - p.take) * 100) / 100);
                            sale.paidAmount = (parseFloat(sale.paidAmount) || 0) + p.take;
                            if (!Array.isArray(sale.payments)) sale.payments = [];
                            sale.payments.push({ mode: s.mode, amount: p.take, date: now, note: 'Cashbook Udhari Recovery' });
                            await updateItem('sales', sale);
                        }
                        if (left > 0) {
                            const advDepId = await addItem('deposits', { date: now, customerId: c.id, custName: c.name, type: 'IN', amount: left, mode: s.mode, note: 'Udhari se zyada jama (advance)' });
                            await updateItem('cashflow', { id: cfId, advDepId: advDepId });
                        }
                    }
                } else
                await addItem('cashflow', { date: now, type: s.dir, mode: s.mode, category: s.dir === 'OUT' ? 'Customer Ko Diye' : 'Customer Se Mile', amount: amt, customerId: c.id, customerName: c.name, partyName: c.name, note: `${s.dir === 'OUT' ? 'Customer ko diye' : 'Customer se mile'} - ${c.name}`, isManual: true, viaVoice: true });
            }
            close();
            alert(`✅ ${s.party.name}: ${inr(amt)} ${s.dir === 'OUT' ? 'diye' : 'mile'} - likh liya.`);
            if (typeof window.loadMerchants === 'function' && s.type === 'merchant') try { window.loadMerchants(); } catch (e) {}
        } catch (e) {
            s.busy = false; if ($('vpOk')) $('vpOk').disabled = false;
            showErr(String(e && e.message || '').toLowerCase().includes('lock') ? 'Aaj ka din lock hai, entry nahi hui.' : 'Save nahi hua. Internet check karke dobara dabao.');
        }
    }
    function close() { const m = $('vpModal'); if (m) m.style.display = 'none'; st = null; }

    window.BJVoicePay = {
        open, close, confirm: confirmSave,
        setType(t) { if (st.type === t) return; st.type = t; st.party = null; st.choosing = false; find(st.spoken, t === 'merchant' ? st.merchants : st.customers).then(p => { st.party = p; render(); }); render(); },
        setDir(d) { st.dir = d; render(); },
        amt(v) { st.amount = Math.round(Number(v) || 0); const dv = $('vpBody') && $('vpBody').querySelector('.vp-found'); if (st.type === 'customer' && st.dir === 'IN' && st.dues != null) { const el = $('vpDues'); if (el) el.innerHTML = duesHtml(st); } const b = $('vpOk'); if (b) { b.disabled = !(st.party && st.amount > 0); b.innerText = `✅ Confirm: ${inr(st.amount)} ${st.dir === 'OUT' ? 'Diye (OUT)' : 'Mile (IN)'}`; } },
        mode(v) { st.mode = v; },
        change() { st.choosing = true; render(); },
        filter(q) { fillList(q); },
        _core: { norm, exact }
    };
})();
