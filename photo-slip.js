// =====================================================================
// photo-slip.js — Slip ki photo se Sale ya Kharcha (sales.html)
// Photo -> Gemini padhta hai (code, rate, naam, mobile, c/b) -> preview -> Confirm.
// Sale: sales.html ke apne loadItem / addToCart / saveSale se hi banti hai (wahi hisab, wahi stock minus).
// Kharcha: cashflow me OUT entry (voice-kharcha jaisi).
// Gemini key sirf is phone/browser me (localStorage) rehti hai, Firebase / GitHub me nahi.
// =====================================================================
(function () {
    if (window.__photoSlip) return; window.__photoSlip = true;
    const KEY_LS = 'bj_gemini_key', MODEL_LS = 'bj_gemini_model';
    const MODELS = ['gemini-3.8-flash', 'gemini-3.6-flash', 'gemini-3.5-flash-lite', 'gemini-3-flash-preview'];
    const GHAR = 'Ghar Kharcha', SHOP = 'Shop Expense';
    const esc = s => String(s == null ? '' : s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
    const num = v => { const n = parseFloat(v); return isNaN(n) ? 0 : n; };
    const inr = n => '₹' + Math.round(n).toLocaleString('en-IN');
    const lsGet = k => { try { return localStorage.getItem(k) || ''; } catch (e) { return ''; } };
    const lsSet = (k, v) => { try { if (v) localStorage.setItem(k, v); else localStorage.removeItem(k); } catch (e) {} };

    // ---------- pure helpers (test ke liye bahar bhi) ----------
    // Haath ki likhai me S/5, O/0, I/1, B/8, Z/2, G/6 aksar gadbad hote hain: dono taraf same naap se milao
    const CONF = { S: '5', O: '0', Q: '0', D: '0', I: '1', L: '1', B: '8', Z: '2', G: '6' };
    const exactKey = s => String(s || '').toUpperCase().replace(/[^A-Z0-9]/g, '');
    const fuzzyKey = s => exactKey(s).split('').map(c => CONF[c] || c).join('');
    function findItems(list, code) {
        const ek = exactKey(code), fk = fuzzyKey(code);
        if (!ek) return { exact: null, fuzzy: [] };
        const stock = (list || []).filter(i => i && i.status === 'stock' && i.barcode);
        const exact = stock.find(i => exactKey(i.barcode) === ek) || null;
        const fuzzy = exact ? [] : stock.filter(i => fuzzyKey(i.barcode) === fk);
        return { exact, fuzzy };
    }
    // Slip ka total T: GST ke saath. making = (T / (1+gst)) - sone ki keemat, integer rounding sale ke hisab se milaya
    function solveMaking(T, goldVal, gstPct, applyGst) {
        const div = applyGst ? 1 + gstPct / 100 : 1;
        const mk0 = Math.round(T / div) - goldVal;
        let best = null;
        for (const d of [0, -1, 1, -2, 2, -3, 3]) {
            const mk = mk0 + d, base = goldVal + mk;
            const gstAmt = applyGst ? Math.round(base * gstPct / 100) : 0;
            const total = base + gstAmt;
            const c = { mk, base, gstAmt, total, exact: total === T };
            if (c.exact) return c;
            if (!best || Math.abs(total - T) < Math.abs(best.total - T)) best = c;
        }
        return best;
    }
    function modeOf(l) { l = String(l || '').trim().toLowerCase(); return l === 'b' ? 'Bank Transfer' : l === 'c' ? 'Cash' : ''; }
    window.PhotoSlipCore = { exactKey, fuzzyKey, findItems, solveMaking };

    // ---------- Gemini ----------
    const PROMPT = `You read a small handwritten shop slip from an Indian jewellery shop (Hindi/English/Marathi names, Roman letters and digits).
Return ONLY JSON like:
{"type":"sale"|"kharch","payments":[{"amount":number,"mode":"c"|"b"|null}],"item_code":string|null,"customer_name":string|null,"mobile":string|null,"expenses":[{"amount":number,"note":string,"mode":"c"|"b"|null}]}
Rules:
- "sale" when the slip has an item/barcode code (letters+digits like EAR505, CH120, RNG45) - usually boxed or on the amount line. "kharch" when it is only an expense like "500 chai", "1500 bijli bill b" and has no item code.
- Sale: payments = every amount on the slip with the letter right after it ("c" = cash, "b" = bank). Example "5000 c" and "5000 b" on two lines -> two payments. A lone amount like "50000/-" with no letter -> one payment with mode null. Do NOT put the mobile number or the item code digits in payments.
- item_code: copy the code exactly, uppercase, no spaces (e.g. EAR505). Handwriting often confuses S/5, O/0, I/1, B/8: in the digits part prefer digits.
- customer_name: name written on the slip. mobile: the 10 digit phone number, digits only.
- Kharch: expenses = one entry per line (amount, short note in Roman letters, mode c/b/null). payments can be [].
- If something is unreadable use null. No explanation, JSON only.`;

    function fileToB64(file) {
        return new Promise((res, rej) => {
            const fr = new FileReader();
            fr.onerror = () => rej(new Error('Photo padh nahi paaye'));
            fr.onload = () => {
                const img = new Image();
                img.onerror = () => rej(new Error('Photo khul nahi paayi'));
                img.onload = () => {
                    const M = 1600, k = Math.min(1, M / Math.max(img.width, img.height));
                    const c = document.createElement('canvas');
                    c.width = Math.round(img.width * k); c.height = Math.round(img.height * k);
                    c.getContext('2d').drawImage(img, 0, 0, c.width, c.height);
                    res(c.toDataURL('image/jpeg', 0.85).split(',')[1]);
                };
                img.src = fr.result;
            };
            fr.readAsDataURL(file);
        });
    }
    async function askGemini(b64) {
        const key = lsGet(KEY_LS);
        if (!key) throw new Error('NOKEY');
        const first = lsGet(MODEL_LS);
        const chain = [...new Set([first, ...MODELS].filter(Boolean))];
        let lastErr = 'Gemini jawab nahi de paaya';
        for (const m of chain) {
            let r, j;
            try {
                r = await fetch('https://generativelanguage.googleapis.com/v1beta/models/' + encodeURIComponent(m) + ':generateContent', {
                    method: 'POST',
                    headers: { 'Content-Type': 'application/json', 'x-goog-api-key': key },
                    body: JSON.stringify({
                        contents: [{ parts: [{ text: PROMPT }, { inline_data: { mime_type: 'image/jpeg', data: b64 } }] }],
                        generationConfig: { temperature: 0, responseMimeType: 'application/json' }
                    })
                });
                j = await r.json().catch(() => ({}));
            } catch (e) { throw new Error('Internet / Gemini tak pahunch nahi paaye'); }
            if (r.ok) {
                const t = (((j.candidates || [])[0] || {}).content || {}).parts;
                const txt = (t || []).map(p => p.text || '').join('').trim().replace(/^```(?:json)?/i, '').replace(/```$/, '').trim();
                try { return JSON.parse(txt); } catch (e) { lastErr = 'Gemini ka jawab samajh nahi aaya, dobara photo lo'; continue; }
            }
            const msg = (j.error && j.error.message) || ('HTTP ' + r.status);
            if (r.status === 404) { lastErr = 'Model "' + m + '" nahi mila'; continue; }       // agla model try karo
            if (r.status === 400 && /API key/i.test(msg)) throw new Error('Gemini key galat hai. ⚙ se sahi key daalo.');
            if (r.status === 403) throw new Error('Gemini key ko ijazat nahi mili (' + msg + ')');
            if (r.status === 429) throw new Error('Gemini ki free limit poori ho gayi. Thodi der baad try karo.');
            lastErr = msg;
        }
        throw new Error(lastErr);
    }

    // ---------- UI ----------
    let state = null; // { type, pays:[{amount,mode}], code, name, mobile, exps:[], itemList, found, cust, applyGst }
    const $ = id => document.getElementById(id);

    function css() {
        const st = document.createElement('style');
        st.textContent = `
        #psBtn { width:100%; box-sizing:border-box; margin:0 0 14px; border:none; border-radius:12px; padding:13px; font:800 1rem 'Poppins',sans-serif; color:#fff; background:linear-gradient(135deg,#0f766e,#115e59); box-shadow:0 6px 15px rgba(15,118,110,.25); display:flex; align-items:center; justify-content:center; gap:10px; cursor:pointer; }
        #psBtn small { font-weight:500; opacity:.85; font-size:.75rem; }
        #psModal { display:none; position:fixed; inset:0; background:rgba(0,0,0,.75); z-index:2700; align-items:center; justify-content:center; font-family:'Poppins',sans-serif; }
        #psModal .ps-box { max-width:560px; width:94%; max-height:92vh; overflow-y:auto; overflow-x:hidden; background:#fff; border-radius:14px; padding:16px; position:relative; box-sizing:border-box; color:#1e293b; }
        #psModal * { box-sizing:border-box; }
        #psModal .ps-x { position:absolute; right:10px; top:6px; border:none; background:none; font-size:1.8rem; color:#64748b; cursor:pointer; }
        #psModal h3 { margin:0 0 10px; color:#0f766e; font-size:1.1rem; }
        #psModal .ps-two { display:grid; grid-template-columns:repeat(2,minmax(0,1fr)); gap:8px; }
        #psModal .ps-big { border:none; border-radius:12px; padding:18px 8px; font:800 1rem 'Poppins',sans-serif; color:#fff; background:#0f766e; cursor:pointer; }
        #psModal .ps-big.alt { background:#334155; }
        #psModal .ps-note { font-size:.78rem; color:#64748b; margin-top:8px; line-height:1.45; }
        #psModal .ps-key { border:1px dashed #cbd5e1; border-radius:10px; padding:10px; margin-top:12px; font-size:.85rem; }
        #psModal input, #psModal select { width:100%; min-width:0; padding:9px; border:1px solid #cbd5e1; border-radius:8px; font-size:.95rem; font-family:inherit; background:#fff; }
        #psModal label { display:block; font-size:.72rem; font-weight:700; color:#64748b; margin:8px 0 3px; }
        #psModal .ps-seg { display:flex; gap:6px; margin-bottom:6px; }
        #psModal .ps-seg button { flex:1; padding:9px; border:1.5px solid #cbd5e1; border-radius:8px; background:#fff; font:700 .9rem 'Poppins',sans-serif; cursor:pointer; }
        #psModal .ps-seg button.on { background:#0f766e; color:#fff; border-color:#0f766e; }
        #psModal .ps-row { display:grid; grid-template-columns:minmax(0,1fr) minmax(0,1.3fr) 34px; gap:6px; margin-bottom:6px; align-items:center; }
        #psModal .ps-kr { border:1px solid #e2e8f0; border-radius:10px; padding:8px; margin-bottom:8px; }
        #psModal .ps-kr .g { display:grid; grid-template-columns:repeat(2,minmax(0,1fr)); gap:6px; margin-top:6px; }
        #psModal .ps-del { border:none; background:#fee2e2; color:#b91c1c; border-radius:6px; padding:6px 0; font-weight:800; cursor:pointer; }
        #psModal .ps-sum { background:#f0fdfa; border:1px solid #99f6e4; border-radius:10px; padding:10px; margin-top:10px; font-size:.9rem; }
        #psModal .ps-sum div { display:flex; justify-content:space-between; gap:8px; padding:2px 0; }
        #psModal .ps-sum .tot { border-top:1px solid #99f6e4; margin-top:4px; padding-top:6px; font-weight:800; font-size:1rem; }
        #psModal .ps-warn { background:#fef2f2; border:1px solid #fecaca; color:#b91c1c; border-radius:8px; padding:8px; font-size:.82rem; margin-top:8px; line-height:1.4; }
        #psModal .ps-ok { background:#f0fdf4; border:1px solid #bbf7d0; color:#15803d; border-radius:8px; padding:7px 8px; font-size:.82rem; margin-top:6px; }
        #psModal .ps-go { width:100%; margin-top:12px; padding:14px; border:none; border-radius:10px; background:#16a34a; color:#fff; font:800 1.05rem 'Poppins',sans-serif; cursor:pointer; }
        #psModal .ps-go:disabled { opacity:.5; }
        #psModal .ps-add { border:1px dashed #0f766e; background:#fff; color:#0f766e; border-radius:8px; padding:7px 12px; font-weight:700; cursor:pointer; }
        #psModal .ps-spin { text-align:center; padding:30px 10px; font-weight:700; color:#0f766e; }`;
        document.head.appendChild(st);
    }

    function inject() {
        css();
        const host = document.getElementById('view-pos');
        if (host) {
            const b = document.createElement('button');
            b.id = 'psBtn'; b.type = 'button'; b.className = 'owner-only';
            b.innerHTML = '📷 Photo se Sale / Kharcha <small>slip ki photo kheencho</small>';
            b.onclick = openPhotoSlip;
            host.insertBefore(b, host.firstChild);
        }
        const m = document.createElement('div');
        m.id = 'psModal';
        m.innerHTML = '<div class="ps-box"><button class="ps-x" type="button" onclick="closePhotoSlip()">&times;</button><div id="psBody"></div></div>' +
            '<input type="file" id="psCam" accept="image/*" capture="environment" style="display:none">' +
            '<input type="file" id="psGal" accept="image/*" style="display:none">';
        document.body.appendChild(m);
        $('psCam').onchange = e => onFile(e.target);
        $('psGal').onchange = e => onFile(e.target);
    }

    function keyBox() {
        const has = !!lsGet(KEY_LS);
        return `<details class="ps-key"${has ? '' : ' open'}><summary style="cursor:pointer;font-weight:700;">⚙ Gemini key ${has ? '(lagi hui hai ✓)' : '(pehle ye daalo)'}</summary>
            <label>API key (AIza... se shuru)</label><input id="psKey" type="password" autocomplete="off" placeholder="${has ? '•••••••• (badalni ho to naya daalo)' : 'yahan paste karo'}">
            <label>Model (khali chhodo to apne aap)</label><input id="psModel" value="${esc(lsGet(MODEL_LS))}" placeholder="jaise gemini-3.8-flash">
            <button type="button" class="ps-add" style="margin-top:8px" onclick="psSaveKey()">Save key</button>
            <div class="ps-note">Key sirf is phone me rehti hai. Kisi ko bhejna mat. Photo ka text (naam, mobile) Google ke Gemini ko jaata hai.</div></details>`;
    }
    window.psSaveKey = function () {
        const k = ($('psKey').value || '').trim(), m = ($('psModel').value || '').trim();
        if (k) lsSet(KEY_LS, k);
        lsSet(MODEL_LS, m);
        screenPick(k ? '✓ Key save ho gayi' : '');
    };

    function screenPick(msg) {
        $('psBody').innerHTML = `<h3>📷 Slip ki photo</h3>
            <div class="ps-two"><button type="button" class="ps-big" onclick="$ps('psCam')">📸 Camera</button><button type="button" class="ps-big alt" onclick="$ps('psGal')">🖼️ Gallery</button></div>
            ${msg ? `<div class="ps-ok">${esc(msg)}</div>` : ''}
            <div class="ps-note">Slip par: amount (aage <b>c</b> = cash, <b>b</b> = bank), item code, customer ka naam aur mobile. Bina code ki slip (jaise "500 chai") kharcha banegi.</div>
            ${keyBox()}`;
    }
    window.$ps = id => { if (!lsGet(KEY_LS)) { screenPick('Pehle neeche Gemini key daalo'); return; } const f = $(id); f.value = ''; f.click(); };

    function openPhotoSlip() {
        state = null; screenPick('');
        $('psModal').style.display = 'flex';
    }
    window.openPhotoSlip = openPhotoSlip;
    window.closePhotoSlip = () => { $('psModal').style.display = 'none'; state = null; };

    async function onFile(inp) {
        const f = inp.files && inp.files[0];
        if (!f) return;
        $('psBody').innerHTML = '<div class="ps-spin">⏳ Slip padh raha hoon...</div>';
        try {
            const b64 = await fileToB64(f);
            const r = await askGemini(b64);
            await build(r);
        } catch (e) {
            if (e.message === 'NOKEY') return screenPick('Pehle Gemini key daalo');
            screenPick('');
            $('psBody').insertAdjacentHTML('afterbegin', `<div class="ps-warn">${esc(e.message)}</div>`);
        }
    }

    // ---------- Gemini jawab -> state ----------
    async function build(r) {
        r = r || {};
        const cats = (() => { let c = []; try { c = JSON.parse(localStorage.getItem('my_expense_cats')) || []; } catch (e) {} return c; })();
        const pays = (Array.isArray(r.payments) ? r.payments : []).map(p => ({ amount: Math.round(num(p.amount)), mode: modeOf(p.mode), fromSlip: !!modeOf(p.mode) })).filter(p => p.amount > 0);
        const exps = (Array.isArray(r.expenses) ? r.expenses : []).map(x => {
            const amount = Math.round(num(x.amount)), note = String(x.note || '').trim();
            let category = SHOP;
            try { if (window.vkParse) { const g = window.vkParse(amount + ' ' + note, cats); if (g && g[0] && g[0].category) category = g[0].category; } } catch (e) {}
            return { amount, note, category, mode: modeOf(x.mode) || 'Cash' };
        }).filter(x => x.amount > 0);
        const code = String(r.item_code || '').toUpperCase().replace(/\s+/g, '');
        const type = (r.type === 'kharch' || (!code && exps.length)) ? 'kharch' : 'sale';
        let itemList = [], customers = [];
        try { itemList = await getAllItems('inventory'); customers = await getAllItems('customers'); } catch (e) {}
        const mobile = String(r.mobile || '').replace(/\D/g, '').slice(-10);
        state = {
            type, code, name: String(r.customer_name || '').trim(), mobile, itemList, customers,
            pays: pays.length ? pays : [{ amount: 0, mode: 'Cash' }], exps: exps.length ? exps : [{ amount: 0, note: '', category: SHOP, mode: 'Cash' }],
            applyGst: !!($('applyGstToggle') && $('applyGstToggle').checked), cats
        };
        if (!pays.some(p => p.mode)) state.pays.forEach(p => { if (!p.mode) { p.mode = 'Cash'; p.guess = true; } });
        else state.pays.forEach(p => { if (!p.mode) { p.mode = 'Cash'; p.guess = true; } });
        render();
    }

    // ---------- sale ka hisab ----------
    function itemRate(i) {
        const isSilv = checkIsSilver(i.purity);
        const pure = isSilv ? (goldRates.rateSilver / 1000) : (goldRates.rate24k / 10);
        let r;
        if (i.purity === '22K') r = goldRates.rate22k / 10;
        else if (i.purity === '18K') r = (goldRates.rate18k || (goldRates.rate22k * 0.82)) / 10;
        else r = pure * getPurityFactor(i.purity);
        return parseFloat(r.toFixed(2));
    }
    function saleCalc() {
        const s = state, T = s.pays.reduce((a, p) => a + (p.amount || 0), 0);
        const out = { T, item: null, fuzzy: [], err: '', warn: '' };
        const f = findItems(s.itemList, s.code);
        out.fuzzy = f.fuzzy;
        let item = f.exact || (f.fuzzy.length === 1 ? f.fuzzy[0] : null);
        if (s.pickId) item = s.itemList.find(i => String(i.id) === String(s.pickId)) || item;
        out.item = item; out.viaFuzzy = !!item && !f.exact && !s.pickId;
        if (!s.code) { out.err = 'Slip par item code nahi mila. Code likho.'; return out; }
        if (!item) { out.err = f.fuzzy.length > 1 ? 'Milte-julte kai item hain, neeche se chuno.' : `Code "${esc(s.code)}" stock me nahi mila (bik gaya ya galat likha). Code theek karo.`; return out; }
        const isBulk = getCategoryMode(item.category) === 'bulk' || String(item.barcode).toUpperCase().startsWith('LOOSE');
        if (isBulk || (parseInt(item.pieces) || 1) > 1 || checkIsSilver(item.purity)) { out.err = 'Ye bulk / kai-piece / chandi wala maal hai. Isme weight alag se daalna padta hai, isliye ise Barcode wale box se hi becho.'; return out; }
        const gross = getSafeNum(item.grossWt || item.netWt || item.weight), stone = getSafeNum(item.stoneWt);
        const net = Math.max(0, gross - stone), rate = itemRate(item);
        if (rate <= 0) { out.err = 'Aaj ka bhav (Settings > Rates) nahi daala hai.'; return out; }
        const goldVal = Math.round(net * rate), gst = getSafeNum(globalGstDefault);
        Object.assign(out, { gross, stone, net, rate, goldVal, gst });
        if (T <= 0) { out.err = 'Slip ka amount nahi mila. Neeche amount daalo.'; return out; }
        const sol = solveMaking(T, goldVal, gst, s.applyGst);
        Object.assign(out, { mk: sol.mk, base: sol.base, gstAmt: sol.gstAmt, total: sol.total, exact: sol.exact });
        if (sol.mk < 0) out.err = `Making minus (${inr(sol.mk)}) aa rahi hai: slip ka amount sone ki keemat (${inr(goldVal)}) se kam hai. Amount ya bhav check karo.`;
        else if (!sol.exact) out.err = 'Total slip ke amount se bilkul nahi mil raha (rounding). Neeche amount thoda badal ke dekho.';
        return out;
    }
    function findCust() {
        const s = state, m = s.mobile;
        let c = null;
        if (m.length === 10) c = s.customers.find(x => String(x.mobile || '').replace(/\D/g, '').slice(-10) === m);
        if (!c && s.name) c = s.customers.find(x => String(x.name || '').trim().toLowerCase() === s.name.toLowerCase());
        return c || null;
    }

    // ---------- preview ----------
    function modeSel(cur, i, fnName) {
        return `<select onchange="${fnName}(${i},'mode',this.value)">${['Cash', 'UPI', 'Bank Transfer', 'Card'].map(m => `<option${m === cur ? ' selected' : ''}>${m}</option>`).join('')}</select>`;
    }
    function render() {
        const s = state; if (!s) return;
        let h = `<h3>📋 Slip se mila</h3><div class="ps-seg"><button type="button" class="${s.type === 'sale' ? 'on' : ''}" onclick="psType('sale')">🧾 Sale</button><button type="button" class="${s.type === 'kharch' ? 'on' : ''}" onclick="psType('kharch')">💸 Kharcha</button></div>`;
        if (s.type === 'sale') h += renderSale(); else h += renderKharch();
        $('psBody').innerHTML = h;
    }
    function renderSale() {
        const s = state, c = saleCalc(), cust = findCust();
        let h = `<label>Item code</label><input value="${esc(s.code)}" oninput="psSet('code',this.value)" onchange="psRender()" style="font-weight:800;text-transform:uppercase">`;
        if (c.item) {
            h += `<div class="ps-ok">✓ <b>${esc(c.item.barcode)}</b> · ${esc(c.item.category)} · ${esc(c.item.purity)}${c.viaFuzzy ? ' <b style="color:#b45309">(slip se milta-julta, ek baar dekh lo)</b>' : ''}</div>`;
        }
        if (c.fuzzy.length > 1) h += `<select onchange="psSet('pickId',this.value);psRender()"><option value="">Item chuno...</option>${c.fuzzy.map(i => `<option value="${esc(i.id)}">${esc(i.barcode)} · ${esc(i.category)} · ${esc(i.purity)}</option>`).join('')}</select>`;
        h += `<label>Customer</label><div class="ps-two"><input value="${esc(s.name)}" placeholder="Naam" oninput="psSet('name',this.value)" onchange="psRender()"><input value="${esc(s.mobile)}" placeholder="Mobile" inputmode="numeric" oninput="psSet('mobile',this.value.replace(/\\D/g,'').slice(-10))" onchange="psRender()"></div>`;
        h += cust ? `<div class="ps-ok">✓ Purana customer: <b>${esc(cust.name)}</b> (${esc(cust.mobile)})</div>` : `<div class="ps-note">Naya customer ban jayega${(!s.name || s.mobile.length !== 10) ? ' <b style="color:#b91c1c">(naam aur 10 digit mobile chahiye)</b>' : ''}.</div>`;
        h += `<label>Payment (slip par c / b se)</label>` + s.pays.map((p, i) => `<div class="ps-row"><input type="number" inputmode="numeric" value="${p.amount || ''}" placeholder="₹ amount" oninput="psPay(${i},'amount',this.value)" onchange="psRender()">${modeSel(p.mode, i, 'psPay')}<button type="button" class="ps-del" onclick="psPayDel(${i})">✕</button></div>`).join('');
        h += `<button type="button" class="ps-add" onclick="psPayAdd()">+ Payment</button>`;
        if (s.pays.some(p => p.guess)) h += `<div class="ps-note">Slip par c/b nahi dikha, Cash maana hai. Badalna ho to upar chuno.</div>`;
        h += `<label style="display:flex;gap:8px;align-items:center;margin-top:10px"><input type="checkbox" style="width:auto" ${s.applyGst ? 'checked' : ''} onchange="psSet('applyGst',this.checked);psRender()"> Slip ka amount GST samet hai (GST ${getSafeNum(globalGstDefault)}%)</label>`;
        if (c.item && c.rate) {
            h += `<div class="ps-sum">
                <div><span>Weight (net)</span><b>${c.net.toFixed(3)} g${c.stone ? ' (gross ' + c.gross.toFixed(3) + ', stone ' + c.stone.toFixed(3) + ')' : ''}</b></div>
                <div><span>Aaj ka bhav</span><b>₹${c.rate.toLocaleString('en-IN')}/g</b></div>
                <div><span>Sone ki keemat</span><b>${inr(c.goldVal)}</b></div>
                ${c.mk != null ? `<div><span>Making (apne aap)</span><b style="color:${c.mk < 0 ? '#b91c1c' : '#0f766e'}">${inr(c.mk)}${c.goldVal ? ' · ' + (c.mk / c.goldVal * 100).toFixed(1) + '%' : ''}${c.net ? ' · ₹' + Math.round(c.mk / c.net) + '/g' : ''}</b></div>
                <div><span>GST</span><b>${s.applyGst ? inr(c.gstAmt) : 'nahi'}</b></div>
                <div class="tot"><span>Total</span><span>${inr(c.total)}</span></div>` : ''}</div>`;
        }
        if (c.err) h += `<div class="ps-warn">${c.err}</div>`;
        const ok = !c.err && c.item && s.name && s.mobile.length === 10 || (!c.err && c.item && cust);
        h += `<button type="button" class="ps-go" id="psGo" ${ok ? '' : 'disabled'} onclick="psConfirmSale()">✓ Sale banao (bill ban jayega)</button>
            <div class="ps-note">Confirm par sale wahi sales page ke tareeke se banegi: stock minus, cash/bank entry, bill.</div>`;
        return h;
    }
    function renderKharch() {
        const s = state;
        const cats = [...new Set([...(s.cats || []).map(x => String(x).trim()), 'Tea & Snacks', 'Petrol', 'Shop Rent', 'Electricity Bill', 'Packaging', 'Puja & Temple', SHOP, GHAR].filter(Boolean))];
        let h = s.exps.map((x, i) => `<div class="ps-kr"><div class="ps-row" style="grid-template-columns:minmax(0,1fr) 34px"><input type="number" inputmode="numeric" value="${x.amount || ''}" placeholder="₹ amount" style="font-weight:800;color:#b91c1c" oninput="psExp(${i},'amount',this.value)"><button type="button" class="ps-del" onclick="psExpDel(${i})">✕</button></div>
            <div class="g"><select onchange="psExp(${i},'category',this.value)">${cats.map(c => `<option value="${esc(c)}"${c === x.category ? ' selected' : ''}>${c === GHAR ? 'Ghar Kharcha (dukan ka nahi)' : esc(c)}</option>`).join('')}</select>${modeSel(x.mode, i, 'psExp')}</div>
            <input style="margin-top:6px" value="${esc(x.note)}" placeholder="Note" oninput="psExp(${i},'note',this.value)"></div>`).join('');
        h += `<button type="button" class="ps-add" onclick="psExpAdd()">+ Kharcha</button>`;
        const tot = s.exps.reduce((a, x) => a + (x.amount || 0), 0);
        h += `<div class="ps-sum"><div class="tot" style="border:none;margin:0;padding:0"><span>Kul kharcha</span><span id="psExpTot">${inr(tot)}</span></div></div>`;
        h += `<button type="button" class="ps-go" id="psGo" ${tot > 0 ? '' : 'disabled'} onclick="psSaveKharch()">✓ Kharcha save karo</button>`;
        return h;
    }

    // ---------- handlers ----------
    window.psRender = render;
    window.psType = t => { state.type = t; render(); };
    window.psSet = (k, v) => { state[k] = k === 'code' ? String(v).toUpperCase().replace(/\s+/g, '') : v; if (k === 'code') state.pickId = ''; };
    window.psPay = (i, k, v) => { state.pays[i][k] = k === 'amount' ? Math.round(num(v)) : v; if (k === 'mode') state.pays[i].guess = false; if (k === 'mode') render(); };
    window.psPayDel = i => { state.pays.splice(i, 1); if (!state.pays.length) state.pays.push({ amount: 0, mode: 'Cash' }); render(); };
    window.psPayAdd = () => { state.pays.push({ amount: 0, mode: 'Cash' }); render(); };
    window.psExp = (i, k, v) => { state.exps[i][k] = k === 'amount' ? Math.round(num(v)) : v; if (k === 'amount') { const e = $('psExpTot'); if (e) e.innerText = inr(state.exps.reduce((a, x) => a + (x.amount || 0), 0)); const g = $('psGo'); if (g) g.disabled = !state.exps.some(x => x.amount > 0); } };
    window.psExpDel = i => { state.exps.splice(i, 1); if (!state.exps.length) state.exps.push({ amount: 0, note: '', category: SHOP, mode: 'Cash' }); render(); };
    window.psExpAdd = () => { state.exps.push({ amount: 0, note: '', category: SHOP, mode: 'Cash' }); render(); };

    window.psSaveKharch = async function () {
        const good = state.exps.filter(x => x.amount > 0);
        if (!good.length) return;
        const btn = $('psGo'); btn.disabled = true; btn.innerText = 'Save ho raha hai...';
        try {
            for (const x of good) {
                await addItem('cashflow', { date: new Date().toISOString(), type: 'OUT', mode: x.mode || 'Cash', category: x.category || SHOP, amount: Math.round(x.amount), note: x.note || x.category, isManual: true, viaPhoto: true });
            }
            if (typeof showToast === 'function') showToast(good.length + ' kharcha save hua', 'success'); else alert(good.length + ' kharcha save hua');
            closePhotoSlip();
        } catch (e) { console.error(e); alert('Save nahi hua: ' + e.message); btn.disabled = false; btn.innerText = '✓ Kharcha save karo'; }
    };

    window.psConfirmSale = async function () {
        const s = state, c = saleCalc();
        if (c.err || !c.item) return alert(c.err || 'Item nahi mila');
        if ($('editingSaleId').value) return alert('Pehle chal rahi bill edit khatam karo.');
        if (cart.length && !confirm('Cart me pehle se item hain. Unhe hata ke ye sale banau?')) return;
        const btn = $('psGo'); btn.disabled = true; btn.innerText = 'Sale ban rahi hai...';
        try {
            // 1. customer
            let cust = findCust();
            if (!cust) {
                if (!s.name || s.mobile.length !== 10) throw new Error('Customer ka naam aur 10 digit mobile chahiye');
                const id = await addItem('customers', { name: s.name, mobile: s.mobile, city: '', bcBalance: 0 });
                cust = { id, name: s.name, mobile: s.mobile, bcBalance: 0 };
            }
            // 2. sales page ka apna form bharo
            clearCart(); payments.length = 0; deletedPayments.length = 0;
            $('sumDiscVal').value = 0;
            $('applyGstToggle').checked = !!s.applyGst;
            await selectCust(cust);
            loadItem(c.item);
            $('mkType').value = 'flat'; $('mkVal').value = c.mk;
            calcItemLive();
            addToCart();
            if (cart.length !== 1) throw new Error('Item cart me nahi judaa');
            const line = cart[0];
            // 3. payments
            const now = new Date().toISOString();
            s.pays.filter(p => p.amount > 0).forEach(p => payments.push({ mode: p.mode, amount: p.amount, date: now, isNew: true }));
            renderPayments();
            calcBillSummary();
            const grand = parseFloat(String($('sumGrand').innerText).replace(/[₹,]/g, ''));
            if (Math.abs(grand - c.T) > 0.5) {
                closePhotoSlip();
                alert(`Total ₹${grand.toLocaleString('en-IN')} aaya, slip ka ₹${c.T.toLocaleString('en-IN')}. (BC wallet / matured scheme ho sakta hai.)\n\nItem aur payment bhar diye hain, check karke "Save & Print Bill" khud dabao.`);
                return;
            }
            closePhotoSlip();
            await saveSale();
        } catch (e) {
            console.error(e); alert('Sale nahi bani: ' + e.message);
            if ($('psGo')) { $('psGo').disabled = false; $('psGo').innerText = '✓ Sale banao (bill ban jayega)'; }
        }
    };

    window.PhotoSlipCore.build = build; // sirf jaanch ke liye
    if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', inject); else inject();
})();
