// =====================================================================
// photo-slip.js — Slip ki photo (ya bol ke) se Sale ya Kharcha
// Photo -> Gemini samajhta hai -> seedha sahi page ka form bhar deta hai (Sale: Sales page, Order: New Order form, Kharcha: Cashflow form).
// Save hamesha aadmi khud dabata hai. Bolne (voice) se aaya kaam pehle jaisa preview me khulta hai.
// Sale: sales.html ke apne loadItem / addToCart / addManualToCart / saveSale se hi banti hai (wahi hisab, wahi stock minus).
//   - stock me item mile to stock sale; na mile to Custom sale (stock se minus nahi hota).
// Kharcha: cashflow me OUT entry (voice-kharcha jaisi). Ye har page par chalta hai.
// Zaroori: gemini-lite.js pehle load ho.
// =====================================================================
(function () {
    if (window.__photoSlip) return; window.__photoSlip = true;
    const GHAR = 'Ghar Kharcha', SHOP = 'Shop Expense';
    const esc = s => String(s == null ? '' : s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
    const num = v => { const n = parseFloat(v); return isNaN(n) ? 0 : n; };
    const inr = n => '₹' + Math.round(n).toLocaleString('en-IN');
    const G = () => window.BJGemini;
    const onSales = () => typeof goldRates !== 'undefined' && typeof cart !== 'undefined' && !!document.getElementById('view-pos');
    const onOrders = () => typeof openNewJobModal === 'function' && typeof saveJob === 'function' && !!document.getElementById('newJobModal');
    const onCash = () => typeof openManualEntry === 'function' && typeof saveManualEntry === 'function' && !!document.getElementById('manualModal');
    let lastB64 = '', prefetch = null, psAbort = null;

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
    function metalOf(v) { v = String(v || '').toLowerCase(); return /silver|chandi|chaandi|चांदी|चाँदी/.test(v) ? 'Silver' : /gold|sona|सोना/.test(v) ? 'Gold' : ''; }
    function purityOf(v, metal) {
        v = String(v || '').toLowerCase().replace(/\s+/g, '');
        if (metal === 'Silver') return /92\.?5|925/.test(v) ? 'Silver 92.5%' : 'Silver';
        if (/^24|999|995/.test(v)) return '24K';
        if (/^18|75/.test(v)) return '18K';
        return '22K';
    }
    window.PhotoSlipCore = { exactKey, fuzzyKey, findItems, solveMaking, metalOf, purityOf };

    // ---------- Gemini ----------
    const PROMPT = `You read a small handwritten shop slip from an Indian jewellery shop (Hindi/English/Marathi names, Roman letters and digits).
Return ONLY JSON like:
{"type":"sale"|"kharch"|"order","payments":[{"amount":number,"mode":"c"|"b"|null}],"item_code":string|null,"item_name":string|null,"metal":"gold"|"silver"|null,"weight_g":number|null,"customer_name":string|null,"mobile":string|null,"expenses":[{"amount":number,"note":string,"mode":"c"|"b"|null}],"items":[{"code":string|null,"name":string|null,"metal":"gold"|"silver"|null,"purity":string|null,"gross_g":number|null,"stone_g":number|null,"amount":number|null}],"old_items":[{"name":string|null,"metal":"gold"|"silver"|null,"weight_g":number,"purity_pct":number|null,"rate":number|null,"amount":number|null}],"discount":number|null,"balance":number|null,"order":{"book_no":string|null,"delivery_date":"YYYY-MM-DD"|null,"items":[{"name":string,"purity":string|null,"weight_g":number|null,"size":string|null}],"total":number|null,"advance":number|null,"advance_mode":"cash"|"upi"|"bank"|null}|null}
Rules:
- "order" when it is a printed ORDER BOOK page (has words like ORDER BOOK, OD No., Advance, Balance, Delivery Date). Then fill "order": book_no = the OD No. digits; items = each item line (name like Earring/Ring/Chain in English spelling even if handwriting is poor, purity like 18K/22K from "18ct"/"22ct"/"916", weight_g from "1gm"); total = the main amount written for the items; advance = amount written next to Advance; advance_mode = "upi" if G-pay/Gpay/PhonePe/Paytm/UPI/online written near it, "cash" if cash/c, "bank" if bank/b, else null; delivery_date only if written. customer_name and mobile from Customer Name / Mob.No. For "order", payments and expenses can be [].
- "sale" also for an ESTIMATE / bill slip (items with amounts, maybe Old Gold, Discount, Advance, Balance). Then fill: items = each item sold (code if written; name in English like Pendant/Ring/Chain; purity like 22K from "22ct"/"91.6"/"916", 18K from "18ct"/"75"; gross_g from "wajan/vajan/वजन 4.880"; amount = that item's rupee amount). old_items = old gold/silver taken from customer, e.g. "Old Gold 5 x 75 x 13000 = 48750" -> weight_g 5, purity_pct 75, rate 13000, amount 48750. discount = amount next to Discount. payments = only money actually received now (Advance / jama / paid, with c/b/upi); "Advance 00" or nothing paid -> payments []. balance = amount next to Balance / baki.
- Otherwise "sale" when the slip has an item/barcode code (letters+digits like EAR505, CH120, RNG45) - usually boxed or on the amount line. "kharch" when it is only an expense like "500 chai", "1500 bijli bill b" and has no item code.
- Simple sale slip (just a code and amounts with c/b, no Advance/Balance boxes): payments = every amount on the slip with the letter right after it ("c" = cash, "b" = bank). Example "5000 c" and "5000 b" on two lines -> two payments. A lone amount like "50000/-" with no letter -> one payment with mode null. Do NOT put the mobile number or the item code digits in payments.
- item_code: copy the code exactly, uppercase, no spaces (e.g. EAR505). Handwriting often confuses S/5, O/0, I/1, B/8: in the digits part prefer digits.
- item_name / metal / weight_g: only if written on the slip (e.g. "payal silver 25g"); otherwise null.
- customer_name: name written on the slip, exactly as written (any script). mobile: the 10 digit phone number, digits only.
- Kharch: expenses = one entry per line (amount, short note in Roman letters, mode c/b/null). payments can be [].
- If something is unreadable use null. No explanation, JSON only.`;

    // Gemini ka jawab sirf is dhaanche me (wahi naam jo app padhta hai)
    const S = (type, extra) => Object.assign({ type }, extra || {});
    const NS = t => S(t, { nullable: true });
    const SLIP_SCHEMA = S('OBJECT', { properties: {
        type: S('STRING', { enum: ['sale', 'kharch', 'order'] }),
        payments: S('ARRAY', { items: S('OBJECT', { properties: { amount: S('NUMBER'), mode: NS('STRING') }, required: ['amount'] }) }),
        item_code: NS('STRING'), item_name: NS('STRING'), metal: NS('STRING'), purity: NS('STRING'), weight_g: NS('NUMBER'),
        customer_name: NS('STRING'), mobile: NS('STRING'),
        items: S('ARRAY', { items: S('OBJECT', { properties: { code: NS('STRING'), name: NS('STRING'), metal: NS('STRING'), purity: NS('STRING'), gross_g: NS('NUMBER'), stone_g: NS('NUMBER'), amount: NS('NUMBER') } }) }),
        old_items: S('ARRAY', { items: S('OBJECT', { properties: { name: NS('STRING'), metal: NS('STRING'), weight_g: S('NUMBER'), purity_pct: NS('NUMBER'), rate: NS('NUMBER'), amount: NS('NUMBER') }, required: ['weight_g'] }) }),
        discount: NS('NUMBER'), balance: NS('NUMBER'),
        expenses: S('ARRAY', { items: S('OBJECT', { properties: { amount: S('NUMBER'), note: S('STRING'), mode: NS('STRING') }, required: ['amount'] }) }),
        order: S('OBJECT', { nullable: true, properties: {
            book_no: NS('STRING'), delivery_date: NS('STRING'),
            items: S('ARRAY', { items: S('OBJECT', { properties: { name: S('STRING'), purity: NS('STRING'), weight_g: NS('NUMBER'), size: NS('STRING') }, required: ['name'] }) }),
            total: NS('NUMBER'), advance: NS('NUMBER'), advance_mode: NS('STRING') } })
    }, required: ['type'] });
    // Chhote model ka jawab adhoora lage to bade model se ek baar dobara
    function weakResult(r) {
        if (!r || !r.type) return true;
        if (r.type === 'order') return !(r.order && Array.isArray(r.order.items) && r.order.items.length);
        if (r.type === 'kharch') return !(Array.isArray(r.expenses) && r.expenses.some(x => num(x.amount) > 0));
        return !(Array.isArray(r.payments) && r.payments.some(x => num(x.amount) > 0)) && !r.item_code && !(Array.isArray(r.items) && r.items.length);
    }
    const tnow = () => (window.performance && performance.now) ? performance.now() : Date.now();

    function fileToB64(file) {
        return new Promise((res, rej) => {
            const fr = new FileReader();
            fr.onerror = () => rej(new Error('Photo padh nahi paaye'));
            fr.onload = () => {
                const img = new Image();
                img.onerror = () => rej(new Error('Photo khul nahi paayi'));
                img.onload = () => {
                    const M = 1024, k = Math.min(1, M / Math.max(img.width, img.height)); // halki photo (~100-200 KB) = jaldi upload
                    const c = document.createElement('canvas');
                    c.width = Math.round(img.width * k); c.height = Math.round(img.height * k);
                    c.getContext('2d').drawImage(img, 0, 0, c.width, c.height);
                    res(c.toDataURL('image/jpeg', 0.75).split(',')[1]);
                };
                img.src = fr.result;
            };
            fr.readAsDataURL(file);
        });
    }

    // Naam kisi bhi script/spelling me ho (नवनाथ शेंडे = Navnath Shende), Gemini se purana customer dhoondho
    const MATCH_PROMPT = `Below is a name written on a slip and a list of existing customers (id|name). Find the customer who is the SAME person, ignoring script (Devanagari/Marathi/Roman), spelling variants (Shinde/Shende, Sheth/Sethe) and word order. If there is no confident single match, return null.
Return ONLY JSON: {"id": "<customer id or null>"}`;
    // Poori list nahi: naam se milte-julte ~80 customer (Devanagari naam ho to Roman me badal ke milao)
    const DEV = { 'अ':'a','आ':'a','इ':'i','ई':'i','उ':'u','ऊ':'u','ए':'e','ऐ':'e','ओ':'o','औ':'o','क':'k','ख':'k','ग':'g','घ':'g','च':'c','छ':'c','ज':'j','झ':'j','ट':'t','ठ':'t','ड':'d','ढ':'d','ण':'n','त':'t','थ':'t','द':'d','ध':'d','न':'n','प':'p','फ':'f','ब':'b','भ':'b','म':'m','य':'y','र':'r','ल':'l','ळ':'l','व':'v','श':'s','ष':'s','स':'s','ह':'h' };
    const skel = t => String(t || '').toLowerCase().split('').map(ch => DEV[ch] !== undefined ? DEV[ch] : ch).join('')
        .replace(/[^a-z]/g, '').replace(/[aeiouy]/g, '').replace(/w/g, 'v').replace(/sh/g, 's').replace(/(.)\1+/g, '$1');
    function shortlist(name, customers) {
        const words = String(name || '').split(/\s+/).map(skel).filter(w => w.length >= 2);
        if (!words.length) return customers.slice(0, 80);
        const scored = [];
        for (const c of customers) {
            const cw = String(c.name || '').split(/\s+/).map(skel).filter(Boolean);
            let sc = 0;
            words.forEach(w => { if (cw.some(x => x === w)) sc += 3; else if (cw.some(x => x.startsWith(w.slice(0, 2)) || w.startsWith(x.slice(0, 2)))) sc += 1; });
            if (sc > 0) scored.push([sc, c]);
        }
        return scored.sort((a, b) => b[0] - a[0]).slice(0, 80).map(x => x[1]);
    }
    async function matchCustomerAI(name, customers) {
        if (!name || !G() || !G().hasKey() || !customers || !customers.length) return null;
        try {
            const list = shortlist(name, customers).map(c => String(c.id) + '|' + String(c.name || '').replace(/\s+/g, ' ').trim()).join('\n');
            if (!list) return null;
            const r = await G().ask([{ text: MATCH_PROMPT + '\nSlip name: ' + name + '\nCustomers:\n' + list }]);
            return r && r.id ? (customers.find(c => String(c.id) === String(r.id)) || null) : null;
        } catch (e) { return null; }
    }

    // ---------- UI ----------
    let state = null;
    const $ = id => document.getElementById(id);

    function css() {
        const st = document.createElement('style');
        st.textContent = `
        #psBtn { width:100%; box-sizing:border-box; margin:0 0 14px; border:none; border-radius:12px; padding:13px; font:800 1rem 'Poppins',sans-serif; color:#fff; background:linear-gradient(135deg,#0f766e,#115e59); box-shadow:0 6px 15px rgba(15,118,110,.25); display:flex; align-items:center; justify-content:center; gap:10px; cursor:pointer; }
        #psBtn small { font-weight:500; opacity:.85; font-size:.75rem; }
        #psHdrBtn { flex:0 0 auto; width:34px; height:34px; margin-left:8px; border-radius:50%; border:1.5px solid #C5A059; background:rgba(197,160,89,.15); color:#C5A059; font-size:1rem; line-height:1; display:inline-flex; align-items:center; justify-content:center; cursor:pointer; padding:0; vertical-align:middle; }
        #psHdrBtn:active { transform:scale(.92); }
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
        #psModal .ps-info { background:#fffbeb; border:1px solid #fde68a; color:#92400e; border-radius:8px; padding:7px 8px; font-size:.82rem; margin-top:6px; line-height:1.4; }
        #psModal .ps-go { width:100%; margin-top:12px; padding:14px; border:none; border-radius:10px; background:#16a34a; color:#fff; font:800 1.05rem 'Poppins',sans-serif; cursor:pointer; }
        #psModal .ps-go:disabled { opacity:.5; }
        #psModal .ps-add { border:1px dashed #0f766e; background:#fff; color:#0f766e; border-radius:8px; padding:7px 12px; font-weight:700; cursor:pointer; }
        #psModal .ps-pick button { display:block; width:100%; text-align:left; margin-top:4px; padding:8px; border:1px solid #cbd5e1; border-radius:8px; background:#fff; font:600 .85rem 'Poppins',sans-serif; cursor:pointer; }
        #psModal .ps-spin { text-align:center; padding:30px 10px; font-weight:700; color:#0f766e; }
        #psBanner { position:fixed; left:50%; top:6px; transform:translateX(-50%); z-index:4100; width:min(560px,94vw); box-sizing:border-box; border-radius:12px; padding:10px 34px 10px 12px; font:600 .85rem/1.45 'Poppins',sans-serif; box-shadow:0 8px 24px rgba(0,0,0,.18); }
        #psBanner.ok { background:#f0fdf4; border:1.5px solid #86efac; color:#14532d; }
        #psBanner.bad { background:#fef2f2; border:1.5px solid #fca5a5; color:#991b1b; }
        #psBanner .x { position:absolute; right:6px; top:4px; border:none; background:none; font-size:1.3rem; color:inherit; cursor:pointer; opacity:.7; }
        #psBanner .sw { margin-top:6px; font-size:.78rem; color:#475569; }
        #psBanner .sw button { margin:3px 4px 0 0; border:1px solid #cbd5e1; background:#fff; border-radius:999px; padding:4px 10px; font:700 .76rem 'Poppins',sans-serif; color:#0f766e; cursor:pointer; }
        #psBanner small { display:block; color:#94a3b8; font-size:.68rem; margin-top:2px; }`;
        document.head.appendChild(st);
    }

    function inject() {
        css();
        const host = document.getElementById('view-pos');
        addHeaderIcon();
        const m = document.createElement('div');
        m.id = 'psModal';
        m.innerHTML = '<div class="ps-box"><button class="ps-x" type="button" onclick="closePhotoSlip()">&times;</button><div id="psBody"></div></div>' +
            '<input type="file" id="psCam" accept="image/*" capture="environment" style="display:none">' +
            '<input type="file" id="psGal" accept="image/*" style="display:none">';
        document.body.appendChild(m);
        $('psCam').onchange = e => onFile(e.target);
        $('psGal').onchange = e => onFile(e.target);
        // Dusre page par photo se bana order: orders page khulte hi order save
        try {
            const po = sessionStorage.getItem('bj_ps_order');
            if (po && onOrders()) {
                sessionStorage.removeItem('bj_ps_order');
                let t = 0;
                const go = () => { const ready = typeof goldRates !== 'undefined' && goldRates.rate22k > 0 && typeof allCustomers !== 'undefined'; if (ready || t++ > 60) { const pp = JSON.parse(po); lastB64 = pp.photo || ''; rememberLast(pp.raw); createOrderHere(pp); } else setTimeout(go, 250); };
                setTimeout(go, 800);
            }
        } catch (e) { console.warn('pending order', e); }
        // Dusre page se aayi parchi: photo wali seedha bharo, bolne wali preview me
        try {
            const p = sessionStorage.getItem('bj_ps_pending');
            const pj = p ? JSON.parse(p) : null;
            const here = pj && (pj._force === 'order' ? onOrders() : pj._force === 'kharch' ? onCash() : !!host);
            if (pj && here) {
                sessionStorage.removeItem('bj_ps_pending');
                if (pj._direct) { try { lastB64 = (JSON.parse(sessionStorage.getItem('bj_ps_last') || 'null') || {}).photo || ''; } catch (e) {} }
                let t = 0;
                const go = () => { const ready = typeof goldRates !== 'undefined' && goldRates.rate22k > 0 && (pj._force !== 'order' || typeof allCustomers !== 'undefined'); if (ready || t++ > 40) window.psOpenWith(pj, !!pj._direct); else setTimeout(go, 250); };
                setTimeout(go, pj._force === 'order' ? 800 : 0);
            }
        } catch (e) {}
        try {
            const k = sessionStorage.getItem('bj_ps_kharch');
            if (k && onCash()) { sessionStorage.removeItem('bj_ps_kharch'); setTimeout(() => kharchQueue(JSON.parse(k).exps || []), 600); }
        } catch (e) {}
    }

    // Har page ke upar "BHARTI JEWELLERS" ke aage ek chhota 📷 (sale / kharcha / order sab isi se)
    function addHeaderIcon() {
        if (document.getElementById('psHdrBtn')) return;
        const cands = [...document.querySelectorAll('span, div, h1, a')].filter(el => {
            if (el.closest('#psModal') || el.closest('.modal')) return false;
            const own = [...el.childNodes].filter(n => n.nodeType === 3).map(n => n.textContent).join('').trim().toLowerCase();
            if (own !== 'bharti jewellers') return false;
            const r = el.getBoundingClientRect();
            return r.width > 0 && r.top < 90;
        });
        // Kuch pages par header me page ka naam hai (jaise "Purchases"): unme header-title ke aage
        const t = cands[0] || [...document.querySelectorAll('.app-header .header-title, header .header-title')].find(el => el.getBoundingClientRect().width > 0);
        if (!t) return;
        const b = document.createElement('button');
        b.id = 'psHdrBtn'; b.type = 'button'; b.className = 'owner-only'; b.title = 'Photo se Sale / Kharcha / Order';
        b.innerHTML = '📷';
        b.onclick = e => { e.preventDefault(); e.stopPropagation(); openPhotoSlip(); };
        t.insertAdjacentElement('afterend', b);
    }

    function keyBox() {
        const has = G().hasKey();
        return `<details class="ps-key"${has ? '' : ' open'}><summary style="cursor:pointer;font-weight:700;">⚙ Gemini key ${has ? '(lagi hui hai ✓)' : '(pehle ye daalo)'}</summary>
            <label>API key (AIza... se shuru)</label><input id="psKey" type="password" autocomplete="off" placeholder="${has ? '•••••••• (badalni ho to naya daalo)' : 'yahan paste karo'}">
            <label>Model (khali chhodo to apne aap)</label><input id="psModel" value="${esc(G().getModel())}" placeholder="jaise gemini-3.8-flash">
            <button type="button" class="ps-add" style="margin-top:8px" onclick="psSaveKey()">Save key</button>
            <div class="ps-note">Key sirf is phone me rehti hai. Kisi ko bhejna mat. Photo / awaaz ka text (naam, mobile) Google ke Gemini ko jaata hai.</div></details>`;
    }
    window.psSaveKey = function () {
        const k = ($('psKey').value || '').trim(), m = ($('psModel').value || '').trim();
        if (k) G().setKey(k);
        G().setModel(m);
        screenPick(k ? '✓ Key save ho gayi' : '');
    };

    function screenPick(msg) {
        $('psBody').innerHTML = `<h3>📷 Slip ki photo</h3>
            <div class="ps-two"><button type="button" class="ps-big" onclick="$ps('psCam')">📸 Camera</button><button type="button" class="ps-big alt" onclick="$ps('psGal')">🖼️ Gallery</button></div>
            ${msg ? `<div class="ps-ok">${esc(msg)}</div>` : ''}
            <div class="ps-note">Slip par: amount (aage <b>c</b> = cash, <b>b</b> = bank), item code, customer ka naam aur mobile. Bina code ki slip (jaise "500 chai") kharcha banegi.</div>
            ${keyBox()}
            ${window.tgOpen ? `<button type="button" class="ps-add" style="display:block;width:100%;margin-top:10px" onclick="closePhotoSlip();tgOpen()">📥 Telegram se aayi parchi${window.TgInbox && window.TgInbox.count ? ' (' + window.TgInbox.count() + ')' : ''}</button>` : ''}`;
    }
    window.$ps = id => { if (!G().hasKey()) { screenPick('Pehle neeche Gemini key daalo'); return; } const f = $(id); f.value = ''; f.click(); };

    function openPhotoSlip() {
        state = null; screenPick('');
        $('psModal').style.display = 'flex';
    }
    window.openPhotoSlip = openPhotoSlip;
    window.closePhotoSlip = () => { if (psAbort) { psAbort.abort(); psAbort = null; } $('psModal').style.display = 'none'; state = null; };
    // Bolne se: Gemini ka samjha hua jawab seedha preview me
    window.psOpenWith = function (r, direct) {
        if (!direct) lastB64 = '';
        $('psModal').style.display = 'flex';
        $('psBody').innerHTML = '<div class="ps-spin">⏳ Taiyaar kar raha hoon...</div>';
        build(r, { direct: !!direct }).then(() => { if (direct && state) return goDirect(); })
            .catch(e => { screenPick(''); $('psBody').insertAdjacentHTML('afterbegin', `<div class="ps-warn">${esc(e.message)}</div>`); });
    };

    // ---------- seedha page bharna (photo) ----------
    const PAGE = { sale: 'sales.html', order: 'orders.html', kharch: 'cashflow.html' };
    const NAME = { sale: '🧾 Sale', order: '🔨 Order', kharch: '💸 Kharcha' };
    let bannerTiming = '';
    // Upar patti: kya bhara / kya check karna hai + "Galat page?" se dusre type me bharo
    function banner(msg, bad, cur) {
        let b = $('psBanner');
        if (!b) { b = document.createElement('div'); b.id = 'psBanner'; document.body.appendChild(b); }
        b.className = bad ? 'bad' : 'ok';
        let last = null; try { last = JSON.parse(sessionStorage.getItem('bj_ps_last') || 'null'); } catch (e) {}
        const sw = cur && last ? `<div class="sw">Galat page? ${Object.keys(PAGE).filter(t => t !== cur).map(t => `<button type="button" onclick="psSwitch('${t}')">${NAME[t]} me bharo</button>`).join('')}</div>` : '';
        b.innerHTML = `<button type="button" class="x" onclick="this.parentNode.remove()">&times;</button>${msg}${bannerTiming ? `<small>${esc(bannerTiming)}</small>` : ''}${sw}`;
        if (!bad) setTimeout(() => { if (b.parentNode) b.remove(); }, 20000);
    }
    window.psBanner = banner;
    function rememberLast(raw) {
        const v = { raw: raw || {}, photo: lastB64 || '' };
        try { sessionStorage.setItem('bj_ps_last', JSON.stringify(v)); }
        catch (e) { try { v.photo = ''; sessionStorage.setItem('bj_ps_last', JSON.stringify(v)); } catch (e2) {} }
    }
    // Parchi dusre type me bharo (photo dobara Gemini ko nahi jaati)
    window.psSwitch = function (t) {
        let last = null; try { last = JSON.parse(sessionStorage.getItem('bj_ps_last') || 'null'); } catch (e) {}
        if (!last) return alert('Pichhli parchi nahi mili, photo dobara daalo.');
        const b = $('psBanner'); if (b) b.remove();
        const raw = Object.assign({}, last.raw, { type: t, _force: t });
        const its = Array.isArray(raw.items) ? raw.items : [], oi = raw.order && Array.isArray(raw.order.items) ? raw.order.items : [];
        const sumPay = (raw.payments || []).reduce((a, x) => a + num(x.amount), 0);
        // Sale samjhi parchi ko Order me: items / raqam / jama wahi le jao (aur ulta)
        if (t === 'order' && !oi.length && its.length)
            raw.order = { book_no: null, delivery_date: null, items: its.map(i => ({ name: i.name || i.code || '', purity: i.purity || null, weight_g: i.gross_g || null, size: null })),
                total: its.reduce((a, i) => a + num(i.amount), 0) || null, advance: sumPay || null, advance_mode: null };
        if (t === 'sale' && !its.length && oi.length)
            raw.items = oi.map(i => ({ code: null, name: i.name, metal: null, purity: i.purity, gross_g: i.weight_g, stone_g: null, amount: oi.length === 1 ? raw.order.total : null }));
        lastB64 = last.photo || '';
        if ((t === 'sale' && onSales()) || (t === 'order' && onOrders()) || (t === 'kharch' && onCash())) return window.psOpenWith(raw, true);
        try { sessionStorage.setItem('bj_ps_pending', JSON.stringify(Object.assign(raw, { _direct: true }))); } catch (e) {}
        location.href = PAGE[t];
    };
    function orderPayload() {
        const s = state, cust = findCust();
        return { custId: cust ? String(cust.id) : '', custName: cust ? cust.name : s.name.trim(), mobile: cust ? String(cust.mobile || '') : s.mobile, ord: s.ord, photo: lastB64 || '', raw: s.raw };
    }
    async function goDirect() {
        const s = state; if (!s) return;
        bannerTiming = s.timing || '';
        rememberLast(s.raw);
        if (s.type === 'sale') {
            if (!onSales()) { try { sessionStorage.setItem('bj_ps_pending', JSON.stringify(Object.assign({}, s.raw || {}, { type: 'sale', _direct: true }))); } catch (e) {} location.href = 'sales.html'; return; }
            const c = saleCalc();
            // Kuch zaroori samajh nahi aaya (wajan / item / kai milte-julte code): wahi chhota form dikhao, theek karke bharo
            if (c.err) { render(); $('psBody').insertAdjacentHTML('afterbegin', `<div class="ps-warn">Poori parchi samajh nahi aayi: <b>${esc(c.err)}</b>. Neeche theek karke "Sales page me bharo" dabao.</div>`); return; }
            return window.psFillSales();
        }
        if (s.type === 'order') {
            const p = orderPayload();
            if (!onOrders()) {
                try { sessionStorage.setItem('bj_ps_order', JSON.stringify(p)); }
                catch (e) { p.photo = ''; try { sessionStorage.setItem('bj_ps_order', JSON.stringify(p)); } catch (e2) {} }
                location.href = 'orders.html'; return;
            }
            closePhotoSlip();
            return createOrderHere(p);
        }
        const good = s.exps.filter(x => x.amount > 0);
        if (!good.length) { render(); $('psBody').insertAdjacentHTML('afterbegin', '<div class="ps-warn">Parchi me kharcha ki raqam nahi padhi gayi. Neeche bharo.</div>'); return; }
        if (!onCash()) { try { sessionStorage.setItem('bj_ps_kharch', JSON.stringify({ exps: good, raw: s.raw })); } catch (e) {} location.href = 'cashflow.html'; return; }
        closePhotoSlip();
        kharchQueue(good);
    }
    // Cashflow ka "Add Petty Cash" form ek-ek kharche se bharo; ek save hote hi agla
    let kq = [], kqTotal = 0, kqHooked = false;
    function kharchQueue(list) {
        kq = list.slice(); kqTotal = kq.length;
        if (!kqHooked && typeof saveManualEntry === 'function') {
            kqHooked = true;
            const orig = saveManualEntry;
            const wrapped = async function () {
                const open = () => { const m = document.getElementById('manualModal'); return m && m.style.display !== 'none' && m.style.display !== ''; };
                await orig.apply(this, arguments);
                if (kq.length && !open()) kqNext(); // save ho gaya (form band hua): agla kharcha
            };
            try { saveManualEntry = wrapped; } catch (e) {}
            window.saveManualEntry = wrapped;
        }
        kqNext();
    }
    function kqNext() {
        const x = kq.shift(); if (!x) return;
        openManualEntry();
        const v = id => document.getElementById(id);
        v('mType').value = 'OUT'; v('mAmt').value = Math.round(x.amount);
        v('mCat').value = x.category || SHOP; v('mNote').value = x.note || '';
        v('mMode').value = [...v('mMode').options].some(o => o.value === x.mode) ? x.mode : 'Cash';
        const n = kqTotal - kq.length;
        banner(`💸 Kharcha form bhar diya${kqTotal > 1 ? ` (${n} / ${kqTotal})` : ''}: <b>${inr(x.amount)}</b> ${esc(x.note || '')}. Dekh kar <b>"Save Transaction"</b> dabao.${kq.length ? ' Save karte hi agla kharcha bhara aayega.' : ''}`, false, 'kharch');
    }

    async function onFile(inp) {
        const f = inp.files && inp.files[0];
        if (!f) return;
        // Chalta samay + kis step par + Rok do
        const ac = new AbortController(); psAbort = ac;
        const tStart = tnow(); let step = 'Photo chhoti kar raha hoon';
        const paint = () => { const b = $('psBody'); if (!b || ac.signal.aborted) return; b.innerHTML = `<div class="ps-spin">⏳ ${esc(step)}… ${Math.round((tnow() - tStart) / 1000)}s</div><button type="button" class="ps-add" style="display:block;margin:6px auto 0;" onclick="psStop()">✕ Rok do</button>`; };
        paint(); const tick = setInterval(paint, 1000);
        // Stock + customers ki list abhi se mangao (Gemini ke saath-saath)
        prefetch = Promise.all([getAllItems('inventory').catch(() => []), getAllItems('customers').catch(() => [])]);
        try {
            const t0 = tnow();
            const b64 = await fileToB64(f);
            lastB64 = b64;
            const t1 = tnow();
            const parts = [{ text: PROMPT }, { inline_data: { mime_type: 'image/jpeg', data: b64 } }];
            step = 'Gemini se jawab'; paint();
            const onModel = m => { step = 'Gemini se jawab (' + m.replace('gemini-', '') + ')'; paint(); };
            let r = await G().ask(parts, { schema: SLIP_SCHEMA, signal: ac.signal, onModel });
            let model = G().lastModel, gMs = G().lastMs;
            if (weakResult(r) && G().STRONG && model !== G().STRONG) {
                step = 'Dhyan se dobara padh raha hoon'; paint();
                try { const r2 = await G().ask(parts, { schema: SLIP_SCHEMA, model: G().STRONG, signal: ac.signal }); if (!weakResult(r2)) { r = r2; } model += ' → ' + G().lastModel; gMs += G().lastMs; }
                catch (e) { if (e.message === 'ROKA') throw e; console.warn('strong retry', e); }
            }
            const t2 = tnow();
            step = 'Customer aur stock milaa raha hoon'; paint();
            clearInterval(tick);
            await build(r, { direct: true });
            const t3 = tnow();
            const kb = Math.round(b64.length * 3 / 4 / 1024);
            console.log(`[Photo] chhota karna ${Math.round(t1 - t0)} ms (${kb} KB) | Gemini ${Math.round(t2 - t1)} ms (${model}) | database+milaan ${Math.round(t3 - t2)} ms | kul ${Math.round(t3 - t0)} ms`);
            if (state) { state.timing = `⏱ Gemini ${(gMs / 1000).toFixed(1)}s · kul ${((t3 - t0) / 1000).toFixed(1)}s · ${kb} KB`; await goDirect(); }
        } catch (e) {
            if (e.message === 'ROKA') return; // user ne roka, screen pehle hi badal di
            if (e.message === 'NOKEY') return screenPick('Pehle Gemini key daalo');
            screenPick('');
            $('psBody').insertAdjacentHTML('afterbegin', `<div class="ps-warn">${esc(e.message)}</div>`);
        } finally { clearInterval(tick); if (psAbort === ac) psAbort = null; }
    }
    window.psStop = function () { if (psAbort) psAbort.abort(); psAbort = null; screenPick('Roka gaya. Dobara photo daalo.'); };

    // ---------- Gemini jawab -> state ----------
    async function build(r, opts) {
        r = r || {}; opts = opts || {};
        const cats = (() => { let c = []; try { c = JSON.parse(localStorage.getItem('my_expense_cats')) || []; } catch (e) {} return c; })();
        const pays = (Array.isArray(r.payments) ? r.payments : []).map(p => ({ amount: Math.round(num(p.amount)), mode: modeOf(p.mode) })).filter(p => p.amount > 0);
        const exps = (Array.isArray(r.expenses) ? r.expenses : []).map(x => {
            const amount = Math.round(num(x.amount)), note = String(x.note || '').trim();
            let category = SHOP;
            try { if (window.vkParse) { const g = window.vkParse(amount + ' ' + note, cats); if (g && g[0] && g[0].category) category = g[0].category; } } catch (e) {}
            return { amount, note, category, mode: modeOf(x.mode) || 'Cash' };
        }).filter(x => x.amount > 0);
        const code = String(r.item_code || '').toUpperCase().replace(/\s+/g, '');
        const itemName = String(r.item_name || '').trim();
        const ord = (r.order && typeof r.order === 'object') ? r.order : null;
        const hasItems = Array.isArray(r.items) && r.items.length;
        const type = r._force ? r._force : r.type === 'order' ? 'order' : (r.type === 'kharch' || (!code && !itemName && !hasItems && exps.length)) ? 'kharch' : 'sale';
        let itemList = [], customers = [];
        try {
            const pf = prefetch; prefetch = null;
            [itemList, customers] = pf ? await pf : await Promise.all([getAllItems('inventory'), getAllItems('customers')]);
        } catch (e) {}
        const mobile = String(r.mobile || '').replace(/\D/g, '').slice(-10);
        const metal = metalOf(r.metal) || metalOf(itemName);
        state = {
            type, code, itemName, metal, purity: purityOf(r.purity, metal), weight: num(r.weight_g) > 0 ? String(num(r.weight_g)) : '', stone: '',
            name: String(r.customer_name || '').trim(), mobile, itemList, customers, custChosen: null, custAI: false, custHits: null,
            pays: pays.length ? pays : [{ amount: 0, mode: '' }], exps: exps.length ? exps : [{ amount: 0, note: '', category: SHOP, mode: 'Cash' }],
            applyGst: !!($('applyGstToggle') && $('applyGstToggle').checked), cats
        };
        state.pays.forEach(p => { if (!p.mode) { p.mode = 'Cash'; p.guess = true; } });
        state.raw = r;
        state.ord = orderStateOf(ord);
        saleStateOf(r);
        if (type === 'sale' || type === 'order') {
            const local = findCustLocal();
            // 10 ank ka mobile likha hai aur us number ka customer nahi: naya customer (Gemini se naam milana zaroori nahi)
            if (!local && state.name && state.mobile.length !== 10) {
                const hit = await matchCustomerAI(state.name, customers);
                if (hit) { state.custChosen = hit; state.custAI = true; }
            }
        }
        if (!opts.direct) render();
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
    // Custom item: sales.html ke autoFillManualRate jaisa
    function manualRate(metal, purity) {
        const pg = goldRates.rate24k / 10, ps = goldRates.rateSilver / 1000;
        let r = 0;
        if (purity === '22K') r = goldRates.rate22k / 10;
        else if (purity === '24K') r = pg;
        else if (purity === '18K') r = (goldRates.rate18k || (goldRates.rate22k * 0.82)) / 10;
        else if (purity === 'Silver') r = ps;
        else r = (metal === 'Silver' ? ps : pg) * getPurityFactor(purity);
        return parseFloat(r.toFixed(2));
    }
    // ===== Sale / Estimate parchi: kai items, purana maal, discount, jama, balance =====
    function saleStateOf(r) {
        const st = state;
        let items = (Array.isArray(r.items) ? r.items : []).map(i => {
            const metal = metalOf(i.metal) || metalOf(i.name) || (checkIsSilverSafe(i.purity) ? 'Silver' : 'Gold');
            return { code: String(i.code || '').toUpperCase().replace(/\s+/g, ''), name: String(i.name || '').trim(), metal, purity: purityOf(i.purity, metal),
                gross: num(i.gross_g) > 0 ? String(num(i.gross_g)) : '', stone: num(i.stone_g) > 0 ? String(num(i.stone_g)) : '', amount: Math.round(num(i.amount)) || '', pickId: '' };
        }).filter(i => i.code || i.name || i.gross || i.amount);
        if (!items.length && (st.code || st.itemName || st.weight)) // purani simple parchi (sirf code + amount)
            items = [{ code: st.code, name: st.itemName, metal: st.metal || 'Gold', purity: st.purity || '22K', gross: st.weight, stone: '', amount: '', pickId: '' }];
        const olds = (Array.isArray(r.old_items) ? r.old_items : []).map(o => {
            const metal = metalOf(o.metal) || metalOf(o.name) || 'Gold';
            return { name: String(o.name || '').trim(), metal, weight: num(o.weight_g) > 0 ? String(num(o.weight_g)) : '', pct: num(o.purity_pct) > 0 ? String(num(o.purity_pct)) : '', rate: num(o.rate) > 0 ? String(num(o.rate)) : '', amount: Math.round(num(o.amount)) || 0 };
        }).filter(o => o.weight);
        st.items = items.length ? items : [{ code: '', name: '', metal: 'Gold', purity: '22K', gross: '', stone: '', amount: '', pickId: '' }];
        st.olds = olds;
        st.discount = Math.round(num(r.discount)) || '';
        st.slipBal = (r.balance === null || r.balance === undefined || r.balance === '') ? null : Math.round(num(r.balance));
        const hasBoxes = (Array.isArray(r.items) && r.items.some(i => num(i.amount) > 0)) || olds.length || st.slipBal !== null;
        st.payIsAmount = !hasBoxes; // simple parchi: likha amount = item ka total aur poora jama
        if (hasBoxes) { st.pays = st.pays.filter(p => p.amount > 0); }
    }
    function checkIsSilverSafe(p) { try { return typeof checkIsSilver === 'function' ? checkIsSilver(p) : /sil/i.test(String(p || '')); } catch (e) { return false; } }
    function pureRate(metal) { return metal === 'Silver' ? goldRates.rateSilver / 1000 : goldRates.rate24k / 10; }
    function oldCalc(o) {
        const w = num(o.weight), pct = num(o.pct), rate = num(o.rate) || pureRate(o.metal);
        const fine = parseFloat((w * pct / 100).toFixed(3));
        let val = Math.round(fine * rate);
        if (o.amount && Math.abs(o.amount - val) <= Math.max(50, val * 0.005)) val = o.amount; // parchi wala round figure
        return { w, pct, rate, fine, val, err: !(w > 0) ? 'wajan' : !(pct > 0 && pct <= 100) ? 'purity %' : !(rate > 0) ? 'bhav' : '' };
    }
    function itemCalc(it, idx, simpleTotal) {
        const s = state, gst = getSafeNum(globalGstDefault);
        const out = { idx, item: null, fuzzy: [], err: '', kind: 'stock' };
        const f = findItems(s.itemList, it.code);
        out.fuzzy = f.fuzzy;
        let inv = f.exact || (f.fuzzy.length === 1 ? f.fuzzy[0] : null);
        if (it.pickId) inv = s.itemList.find(i => String(i.id) === String(it.pickId)) || inv;
        out.item = inv; out.viaFuzzy = !!inv && !f.exact && !it.pickId;
        let gross, stone, net, rate;
        if (inv) {
            const isBulk = getCategoryMode(inv.category) === 'bulk' || String(inv.barcode).toUpperCase().startsWith('LOOSE');
            if (isBulk || (parseInt(inv.pieces) || 1) > 1 || checkIsSilver(inv.purity)) { out.err = 'Bulk / kai-piece / chandi wala stock maal: ise Barcode wale box se becho (ya code hata ke custom).'; return out; }
            gross = getSafeNum(inv.grossWt || inv.netWt || inv.weight); stone = getSafeNum(inv.stoneWt); rate = itemRate(inv);
        } else {
            out.kind = 'custom';
            if (it.code && !f.fuzzy.length) out.notFound = true;
            if (f.fuzzy.length > 1) { out.err = 'Milte-julte kai item: neeche se chuno'; return out; }
            if (!it.name.trim()) { out.err = 'Item ka naam likho'; return out; }
            gross = num(it.gross); stone = num(it.stone); rate = manualRate(it.metal, it.purity);
        }
        net = Math.max(0, gross - stone);
        if (net <= 0) { out.err = 'Wajan (gram) daalo'; return out; }
        if (rate <= 0) { out.err = 'Aaj ka bhav (Settings > Rates) nahi hai'; return out; }
        const goldVal = Math.round(net * rate);
        const T = Math.round(num(it.amount)) || simpleTotal || 0;
        Object.assign(out, { gross, stone, net, rate, goldVal, gst, T });
        if (T <= 0) { out.err = 'Item ki raqam (₹) daalo'; return out; }
        const sol = solveMaking(T, goldVal, gst, s.applyGst);
        Object.assign(out, { mk: sol.mk, total: sol.total, gstAmt: sol.gstAmt });
        if (sol.mk < 0) out.err = `Making minus (${inr(sol.mk)}): raqam ${inr(T)} sone/chandi ki keemat ${inr(goldVal)} se kam hai`;
        return out;
    }
    function saleCalc() {
        const s = state;
        const paid = s.pays.reduce((a, p) => a + (p.amount || 0), 0);
        const disc = Math.round(num(s.discount));
        const olds = s.olds.map(oldCalc);
        const oldTot = olds.reduce((a, o) => a + (o.err ? 0 : o.val), 0);
        // simple parchi (ek item, raqam nahi likhi): jama = item ka total
        const simple = s.payIsAmount && s.items.length === 1 && !num(s.items[0].amount) ? paid + oldTot + disc : 0;
        const items = s.items.map((it, i) => itemCalc(it, i, simple));
        const itemTot = items.reduce((a, c) => a + (c.total || 0), 0);
        const payable = itemTot - oldTot - disc;
        const bal = payable - paid;
        let err = items.find(c => c.err) ? 'Item ' + (items.findIndex(c => c.err) + 1) + ': ' + items.find(c => c.err).err : '';
        const ob = olds.findIndex(o => o.err); if (!err && ob >= 0) err = `Purana maal ${ob + 1}: ${olds[ob].err} daalo`;
        return { items, olds, oldTot, itemTot, disc, paid, payable, bal, err, balMismatch: s.slipBal !== null && !err && Math.abs(bal - s.slipBal) > 1 };
    }
    function findCustLocal() {
        const s = state, m = s.mobile;
        let c = null;
        if (m.length === 10) c = s.customers.find(x => String(x.mobile || '').replace(/\D/g, '').slice(-10) === m);
        if (!c && s.name) c = s.customers.find(x => String(x.name || '').trim().toLowerCase() === s.name.toLowerCase());
        return c || null;
    }
    const findCust = () => state.custChosen || findCustLocal();

    // ---------- preview ----------
    function modeSel(cur, i, fnName) {
        return `<select onchange="${fnName}(${i},'mode',this.value)">${['Cash', 'UPI', 'Bank Transfer', 'Card'].map(m => `<option${m === cur ? ' selected' : ''}>${m}</option>`).join('')}</select>`;
    }
    function render() {
        const s = state; if (!s) return;
        let h = `<h3>📋 Ye samjha${s.timing ? ` <small style="font-size:.68rem;color:#94a3b8;font-weight:600;">${esc(s.timing)}</small>` : ''}</h3><div class="ps-seg"><button type="button" class="${s.type === 'sale' ? 'on' : ''}" onclick="psType('sale')">🧾 Sale</button><button type="button" class="${s.type === 'order' ? 'on' : ''}" onclick="psType('order')">🔨 Order</button><button type="button" class="${s.type === 'kharch' ? 'on' : ''}" onclick="psType('kharch')">💸 Kharcha</button></div>`;
        if (s.type === 'sale') h += onSales() ? renderSale() : renderSaleElsewhere();
        else if (s.type === 'order') h += renderOrder();
        else h += renderKharch();
        $('psBody').innerHTML = h;
    }
    function renderSale() {
        const s = state, c = saleCalc(), cust = findCust();
        const pur = m => m === 'Silver' ? ['Silver', 'Silver 92.5%'] : ['22K', '18K', '24K'];
        let h = `<label>Items</label>`;
        h += s.items.map((it, i) => { const ic = c.items[i] || {};
            return `<div class="ps-kr"><div class="ps-row" style="grid-template-columns:minmax(0,1fr) minmax(0,1.3fr) 34px"><input value="${esc(it.code)}" placeholder="Code (ho to)" style="font-weight:800;text-transform:uppercase" oninput="psIt(${i},'code',this.value)" onchange="psRender()"><input value="${esc(it.name)}" placeholder="Naam (Pendant)" oninput="psIt(${i},'name',this.value)" onchange="psRender()"><button type="button" class="ps-del" onclick="psItDel(${i})">✕</button></div>
            ${ic.item ? `<div class="ps-ok">✓ Stock: <b>${esc(ic.item.barcode)}</b> · ${esc(ic.item.category)} · ${esc(ic.item.purity)}${ic.viaFuzzy ? ' <b style="color:#b45309">(milta-julta, dekh lo)</b>' : ''}</div>` : ''}
            ${(ic.fuzzy || []).length > 1 ? `<select onchange="psIt(${i},'pickId',this.value);psRender()"><option value="">Item chuno...</option>${ic.fuzzy.map(x => `<option value="${esc(x.id)}">${esc(x.barcode)} · ${esc(x.category)}</option>`).join('')}</select>` : ''}
            ${!ic.item ? `<div class="g" style="grid-template-columns:repeat(4,minmax(0,1fr))"><select onchange="psIt(${i},'metal',this.value);psRender()"><option${it.metal === 'Gold' ? ' selected' : ''} value="Gold">Sona</option><option${it.metal === 'Silver' ? ' selected' : ''} value="Silver">Chandi</option></select><select onchange="psIt(${i},'purity',this.value);psRender()">${pur(it.metal).map(o => `<option${o === it.purity ? ' selected' : ''}>${o}</option>`).join('')}</select><input type="number" step="0.001" inputmode="decimal" value="${esc(it.gross)}" placeholder="gram" oninput="psIt(${i},'gross',this.value)" onchange="psRender()"><input type="number" step="0.001" inputmode="decimal" value="${esc(it.stone)}" placeholder="stone" oninput="psIt(${i},'stone',this.value)" onchange="psRender()"></div>` : ''}
            <div class="ps-two" style="margin-top:6px"><div><label>Raqam ₹</label><input type="number" inputmode="numeric" value="${esc(it.amount)}" placeholder="${s.payIsAmount && s.items.length === 1 ? 'jama jitna' : '₹'}" oninput="psIt(${i},'amount',this.value)" onchange="psRender()"></div>
            <div style="font-size:.74rem;color:#475569;align-self:end;padding-bottom:6px">${ic.rate ? `${(ic.net || 0).toFixed(3)} g × ₹${ic.rate} = ${inr(ic.goldVal)}${ic.mk != null ? ` + making ${inr(ic.mk)}${ic.goldVal ? ' (' + (ic.mk / ic.goldVal * 100).toFixed(1) + '%)' : ''}` : ''}` : ''}</div></div></div>`; }).join('');
        h += `<button type="button" class="ps-add" onclick="psItAdd()">+ Item</button>`;
        h += `<label>Purana maal (exchange)</label>`;
        h += s.olds.map((o, i) => { const oc = c.olds[i];
            return `<div class="ps-kr"><div class="ps-row" style="grid-template-columns:minmax(0,1fr) minmax(0,1fr) 34px"><input value="${esc(o.name)}" placeholder="Old Gold" oninput="psOld(${i},'name',this.value)"><select onchange="psOld(${i},'metal',this.value);psRender()"><option${o.metal === 'Gold' ? ' selected' : ''} value="Gold">Purana Sona</option><option${o.metal === 'Silver' ? ' selected' : ''} value="Silver">Purani Chandi</option></select><button type="button" class="ps-del" onclick="psOldDel(${i})">✕</button></div>
            <div class="g" style="grid-template-columns:repeat(3,minmax(0,1fr))"><input type="number" step="0.001" inputmode="decimal" value="${esc(o.weight)}" placeholder="gram" oninput="psOld(${i},'weight',this.value)" onchange="psRender()"><input type="number" step="0.01" inputmode="decimal" value="${esc(o.pct)}" placeholder="purity %" oninput="psOld(${i},'pct',this.value)" onchange="psRender()"><input type="number" inputmode="decimal" value="${esc(o.rate)}" placeholder="bhav ${Math.round(pureRate(o.metal))}" oninput="psOld(${i},'rate',this.value)" onchange="psRender()"></div>
            <div style="font-size:.74rem;color:#6a1b9a;margin-top:4px">${oc.err ? '' : `${oc.w} g × ${oc.pct}% × ₹${oc.rate} = −${inr(oc.val)}`}</div></div>`; }).join('');
        h += `<button type="button" class="ps-add" onclick="psOldAdd()">+ Purana maal</button>`;
        h += `<label>Customer</label><div class="ps-two"><input value="${esc(s.name)}" placeholder="Naam" oninput="psSet('name',this.value)" onchange="psRender()"><input value="${esc(s.mobile)}" placeholder="Mobile" inputmode="numeric" oninput="psSet('mobile',this.value.replace(/\\D/g,'').slice(-10))" onchange="psRender()"></div>`;
        h += cust ? `<div class="ps-ok">✓ Purana customer: <b>${esc(cust.name)}</b> (${esc(cust.mobile || 'number nahi')})${s.custAI ? ' · <b style="color:#b45309">naam se milaya, ek baar dekh lo</b>' : ''}</div>` : `<div class="ps-note">List me nahi mila: Sales page bharte waqt naya customer ka dabba aayega.</div>`;
        h += `<details style="margin-top:6px"><summary style="cursor:pointer;font-size:.8rem;font-weight:700;color:#0f766e">🔍 Dusra customer chuno</summary><input placeholder="Naam ya mobile likho" oninput="psCustFind(this.value)" style="margin-top:6px"><div class="ps-pick" id="psPick">${renderPick()}</div></details>`;
        h += `<div class="ps-two" style="margin-top:6px"><div><label>Discount ₹</label><input type="number" inputmode="numeric" value="${esc(s.discount)}" placeholder="0" oninput="psSet('discount',this.value)" onchange="psRender()"></div><div></div></div>`;
        h += `<label>Jama / Advance (abhi mila)</label>` + s.pays.map((p, i) => `<div class="ps-row"><input type="number" inputmode="numeric" value="${p.amount || ''}" placeholder="₹ (kuch nahi to khaali)" oninput="psPay(${i},'amount',this.value)" onchange="psRender()">${modeSel(p.mode, i, 'psPay')}<button type="button" class="ps-del" onclick="psPayDel(${i})">✕</button></div>`).join('');
        h += `<button type="button" class="ps-add" onclick="psPayAdd()">+ Payment</button>`;
        h += `<label style="display:flex;gap:8px;align-items:center;margin-top:10px"><input type="checkbox" style="width:auto" ${s.applyGst ? 'checked' : ''} onchange="psSet('applyGst',this.checked);psRender()"> Raqam GST samet hai (GST ${getSafeNum(globalGstDefault)}%)</label>`;
        h += `<div class="ps-sum">
            <div><span>Items</span><b>${inr(c.itemTot)}</b></div>
            ${c.oldTot ? `<div><span>Purana maal</span><b style="color:#6a1b9a">−${inr(c.oldTot)}</b></div>` : ''}
            ${c.disc ? `<div><span>Discount</span><b>−${inr(c.disc)}</b></div>` : ''}
            <div><span>Bill</span><b>${inr(c.payable)}</b></div>
            <div><span>Jama</span><b>${inr(c.paid)}</b></div>
            <div class="tot"><span>Balance (baaki)</span><span>${inr(c.bal)}</span></div>
            ${s.slipBal !== null ? `<div><span>Parchi par Balance</span><b style="color:${c.balMismatch ? '#b91c1c' : '#15803d'}">${inr(s.slipBal)} ${c.balMismatch ? '✗ farak ' + inr(c.bal - s.slipBal) : '✓'}</b></div>` : ''}</div>`;
        if (c.err) h += `<div class="ps-warn">${c.err}</div>`;
        const ok = !c.err && c.itemTot > 0 && (cust || s.name.trim());
        h += `<button type="button" class="ps-go" id="psGo" ${ok ? '' : 'disabled'} onclick="psFillSales()">➡️ Sales page me bharo</button>
            <div class="ps-note">Bill apne-aap save nahi hoga: Sales page par dekh kar "Save & Print Bill" khud dabao.</div>`;
        return h;
    }
    function renderPick() {
        const hits = state.custHits || [];
        return hits.map((c, i) => `<button type="button" onclick="psCustPick(${i})">${esc(c.name)} · ${esc(c.mobile)}</button>`).join('');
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

    // ---------- order (Order Book ki parchi) ----------
    function normPurity(v) {
        const u = String(v || '').toUpperCase().replace(/\s+/g, '');
        if (/SIL|925|CHANDI/.test(u)) return /92\.?5|925/.test(u) ? 'Silver 92.5%' : 'Silver';
        if (/^24|999|995/.test(u)) return '24K';
        if (/^18|750|^75/.test(u)) return '18K';
        if (/^14|585/.test(u)) return '14K';
        return '22K';
    }
    function orderStateOf(o) {
        o = o || {};
        const items = (Array.isArray(o.items) ? o.items : []).map(i => ({ name: String(i.name || '').trim(), purity: normPurity(i.purity), weight: num(i.weight_g) > 0 ? String(num(i.weight_g)) : '', size: String(i.size || '').trim() })).filter(i => i.name || i.weight);
        const am = String(o.advance_mode || '').toLowerCase();
        const dd = /^\d{4}-\d{2}-\d{2}$/.test(String(o.delivery_date || '')) ? o.delivery_date : '';
        return { bookNo: String(o.book_no || '').replace(/[^0-9A-Za-z-]/g, ''), delivery: dd, items: items.length ? items : [{ name: '', purity: '22K', weight: '', size: '' }],
            total: Math.round(num(o.total)) || '', advance: Math.round(num(o.advance)) || '', advMode: am === 'upi' || am === 'bank' ? 'UPI' : 'Cash', advGuess: !am };
    }
    function orderErr() {
        const s = state, o = s.ord, cust = findCust();
        if (!cust && (!s.name || s.mobile.length !== 10)) return 'Customer ka naam aur 10 digit mobile chahiye.';
        if (!o.items.length) return 'Kam se kam ek item chahiye.';
        for (const i of o.items) { if (!i.name.trim()) return 'Item ka naam likho (jaise Earring).'; if (!(num(i.weight) > 0)) return `"${esc(i.name)}" ka wajan (gram) daalo.`; }
        if (num(o.advance) > 0 && num(o.total) > 0 && num(o.advance) > num(o.total)) return 'Advance total se zyada hai, check karo.';
        return '';
    }
    function renderOrder() {
        const s = state, o = s.ord, cust = findCust();
        const pur = ['22K', '18K', '24K', '14K', 'Silver', 'Silver 92.5%'];
        let h = `<div class="ps-two"><div><label>OD No. (kitaab ka)</label><input value="${esc(o.bookNo)}" oninput="psOrd('bookNo',this.value)"></div><div><label>Delivery date</label><input type="date" value="${esc(o.delivery)}" onchange="psOrd('delivery',this.value)"></div></div>`;
        if (!o.delivery) h += `<div class="ps-note">Delivery date nahi likhi: app aaj se 10 din baad rakhega (order me badal sakte ho).</div>`;
        h += `<label>Customer</label><div class="ps-two"><input value="${esc(s.name)}" placeholder="Naam" oninput="psSet('name',this.value)" onchange="psRender()"><input value="${esc(s.mobile)}" placeholder="Mobile" inputmode="numeric" oninput="psSet('mobile',this.value.replace(/\\D/g,'').slice(-10))" onchange="psRender()"></div>`;
        h += cust ? `<div class="ps-ok">✓ Purana customer: <b>${esc(cust.name)}</b> (${esc(cust.mobile)})${s.custAI ? ' · <b style="color:#b45309">naam se milaya, ek baar dekh lo</b>' : ''}</div>` : `<div class="ps-note">Naya customer ban jayega${(!s.name || s.mobile.length !== 10) ? ' <b style="color:#b91c1c">(naam aur 10 digit mobile chahiye)</b>' : ''}.</div>`;
        h += `<details style="margin-top:6px"><summary style="cursor:pointer;font-size:.8rem;font-weight:700;color:#0f766e">🔍 Dusra customer chuno</summary><input placeholder="Naam ya mobile likho" oninput="psCustFind(this.value)" style="margin-top:6px"><div class="ps-pick" id="psPick">${renderPick()}</div></details>`;
        h += `<label>Item</label>` + o.items.map((i, k) => `<div class="ps-kr"><div class="ps-row" style="grid-template-columns:minmax(0,1fr) 34px"><input value="${esc(i.name)}" placeholder="jaise Earring" style="font-weight:700" oninput="psOrdItem(${k},'name',this.value)"><button type="button" class="ps-del" onclick="psOrdItemDel(${k})">✕</button></div>
            <div class="g" style="grid-template-columns:repeat(3,minmax(0,1fr))"><select onchange="psOrdItem(${k},'purity',this.value)">${pur.map(p => `<option${p === i.purity ? ' selected' : ''}>${p}</option>`).join('')}</select><input type="number" step="0.001" inputmode="decimal" value="${esc(i.weight)}" placeholder="gram" oninput="psOrdItem(${k},'weight',this.value)"><input value="${esc(i.size)}" placeholder="size" oninput="psOrdItem(${k},'size',this.value)"></div></div>`).join('');
        h += `<button type="button" class="ps-add" onclick="psOrdItemAdd()">+ Item</button>`;
        h += `<div class="ps-two" style="margin-top:6px"><div><label>Total amount ₹ (parchi ka)</label><input type="number" inputmode="numeric" value="${esc(o.total)}" placeholder="khali = 12% making" oninput="psOrd('total',this.value)"></div><div><label>Advance ₹</label><input type="number" inputmode="numeric" value="${esc(o.advance)}" placeholder="0" oninput="psOrd('advance',this.value)"></div></div>`;
        h += `<label>Advance kaise aaya</label><div class="ps-seg"><button type="button" class="${o.advMode === 'Cash' ? 'on' : ''}" onclick="psOrd('advMode','Cash');psRender()">Cash</button><button type="button" class="${o.advMode === 'UPI' ? 'on' : ''}" onclick="psOrd('advMode','UPI');psRender()">UPI / G-Pay</button></div>`;
        if (o.advGuess && num(o.advance) > 0) h += `<div class="ps-note">Parchi par mode nahi mila, Cash maana hai.</div>`;
        h += `<div class="ps-note">Aaj ka bhav lagega aur making itni hogi ki total parchi ke amount ke barabar aaye. Parchi ki photo order ke saath lagegi.</div>`;
        const err = orderErr();
        if (err) h += `<div class="ps-warn">${err}</div>`;
        h += `<button type="button" class="ps-go" id="psGo" ${err ? 'disabled' : ''} onclick="psConfirmOrder()">✅ Order banao</button>`;
        if (!onOrders()) h += `<div class="ps-note">Order page khulega aur order apne-aap save ho jayega.</div>`;
        return h;
    }
    function renderSaleElsewhere() {
        return `<div class="ps-info">🧾 Sale ka bill <b>Sales page</b> par banta hai. Neeche dabao, Sales page khulega aur yahi parchi wahan bhari milegi.</div>
            <button type="button" class="ps-go" onclick="psGoSales()">➡️ Sales page par sale banao</button>`;
    }
    window.psGoSales = () => { try { sessionStorage.setItem('bj_ps_pending', JSON.stringify(Object.assign({}, state.raw || {}, { type: 'sale' }))); } catch (e) {} location.href = 'sales.html'; };
    window.psOrd = (k, v) => { state.ord[k] = v; if (k === 'advMode') state.ord.advGuess = false; const g = $('psGo'); if (g) g.disabled = !!orderErr(); };
    window.psOrdItem = (k, f, v) => { state.ord.items[k][f] = v; const g = $('psGo'); if (g) g.disabled = !!orderErr(); };
    window.psOrdItemDel = k => { state.ord.items.splice(k, 1); if (!state.ord.items.length) state.ord.items.push({ name: '', purity: '22K', weight: '', size: '' }); render(); };
    window.psOrdItemAdd = () => { state.ord.items.push({ name: '', purity: '22K', weight: '', size: '' }); render(); };
    window.psConfirmOrder = async function () {
        const err = orderErr(); if (err) { render(); return; }
        const s = state, cust = findCust();
        const payload = { custId: cust ? String(cust.id) : '', custName: cust ? cust.name : s.name.trim(), mobile: cust ? String(cust.mobile || '') : s.mobile, ord: s.ord, photo: lastB64 || '' };
        if (onOrders()) { closePhotoSlip(); await createOrderHere(payload); return; }
        try { sessionStorage.setItem('bj_ps_order', JSON.stringify(payload)); }
        catch (e) { payload.photo = ''; try { sessionStorage.setItem('bj_ps_order', JSON.stringify(payload)); } catch (e2) { return alert('Order aage nahi bhej paaye: ' + e2.message); } }
        location.href = 'orders.html';
    };
    // Orders page ka apna "New Order" form bharo (wahi hisaab). Save aadmi khud dabata hai.
    async function createOrderHere(p) {
        const v = id => document.getElementById(id);
        const warns = [];
        try {
            await openNewJobModal();
            const o = p.ord || {};
            // customer
            const known = p.custId ? (allCustomers || []).find(c => String(c.id) === String(p.custId)) : null;
            if (known) {
                v('selectedCustId').value = known.id; v('custSearchInput').value = known.name; v('custSearchInput').style.display = 'none';
                { const bx = v('custSearchInput').closest('.nj-cust-box'); if (bx) bx.style.display = 'none'; }
                const d = v('selectedCustDisplay'); d.style.display = 'flex';
                d.innerHTML = `<span><i class="fas fa-check-circle"></i> Selected: ${esc(known.name)}</span>`;
                v('isNewCustomer').value = 'false';
            } else {
                v('isNewCustomer').value = 'true'; v('newCustName').value = p.custName || ''; v('newCustMobile').value = p.mobile || '';
            }
            if (o.delivery) v('oDue').value = o.delivery;
            const isSilv = it => /SILVER/i.test(it.purity);
            if (typeof setOrderMetal === 'function') setOrderMetal((o.items || []).some(isSilv) && (o.items || []).every(isSilv) ? 'Silver' : 'Gold', true);
            let added = 0;
            for (const it of (o.items || [])) {
                const cat = v('oiCat'), nm = String(it.name || '').trim();
                if (!nm && !(num(it.weight) > 0)) continue;
                const opt = [...cat.options].find(x => x.value.toLowerCase() === nm.toLowerCase()) || [...cat.options].find(x => x.value && nm.toLowerCase().includes(x.value.toLowerCase()));
                if (opt) cat.value = opt.value; else { cat.insertAdjacentHTML('beforeend', `<option value="${esc(nm)}">${esc(nm)}</option>`); cat.value = nm; }
                v('oiDesc').value = nm + (it.size ? ' (size ' + it.size + ')' : '');
                v('oiSize').value = it.size || '';
                const pe = v('oiPurity');
                if (![...pe.options].some(x => x.value === it.purity)) pe.insertAdjacentHTML('beforeend', `<option value="${esc(it.purity)}">${esc(it.purity)}</option>`);
                pe.value = it.purity;
                autoFillOIRate();
                v('oiGross').value = num(it.weight) > 0 ? num(it.weight) : ''; v('oiStone').value = 0;
                if (!(parseFloat(v('oiRate').value) > 0)) { warns.push(`"${esc(nm)}": ${esc(it.purity)} ka aaj ka bhav nahi (Settings > Rates)`); continue; }
                if (!(num(it.weight) > 0)) { warns.push(`"${esc(nm || 'item')}" ka wajan nahi padha: form me gram daal kar item jodo`); continue; }
                oiWtEdited('gross');
                if (num(o.total) > 0) v('oiMakingVal').value = 0;
                calcOIItem();
                const before = newOrderItems.length;
                addOrderItem();
                if (newOrderItems.length !== before + 1) warns.push(`"${esc(nm)}" order me nahi juda, khud jodo`); else added++;
            }
            if (!added && !warns.length) warns.push('Parchi me item nahi padha, form me item jodo');
            if (num(o.total) > 0) { v('oFinalAmt').value = Math.round(num(o.total)); setOrderFinalAmount(); }
            v('oAdv').value = num(o.advance) > 0 ? Math.round(num(o.advance)) : '';
            v('oPayMode').value = o.advMode === 'UPI' ? 'UPI' : 'Cash';
            calcOrderGrandTotal();
            if (p.photo) {
                window.njPhotoRaw = ''; // parchi par detail ki patti nahi
                newOrderPhotoBase64 = 'data:image/jpeg;base64,' + p.photo;
                const pv = v('newOrderPhotoPreview'); if (pv) pv.src = newOrderPhotoBase64;
                const pw = v('newOrderPhotoPreviewWrap'); if (pw) pw.style.display = 'block';
                if (typeof njPhotoShown === 'function') njPhotoShown(true);
            }
            window.njExtraOrderFields = { bookNo: o.bookNo || '', viaPhoto: true };
            if (num(o.total) > 0 && added && !warns.length) {
                const fin = Math.round(num(v('oFinalAmt').value)), want = Math.round(num(o.total));
                if (Math.abs(fin - want) > 1) warns.push(`Total ${inr(fin)} bana, parchi par ${inr(want)} tha`);
            }
            if (!known && (!p.custName || String(p.mobile || '').length !== 10)) warns.push('Customer ka naam / 10 ank ka mobile form me daalo');
            const who = known ? known.name : (p.custName || 'naya customer');
            if (warns.length) banner(`🔨 Order form bhar diya (${esc(who)}), par ye dekh lo:<br>• ${warns.join('<br>• ')}<br>Theek karke <b>Save</b> dabao.`, true, 'order');
            else banner(`🔨 Order form bhar diya: <b>${esc(who)}</b>${o.bookNo ? ' · OD ' + esc(o.bookNo) : ''}${num(o.total) > 0 ? ' · ' + inr(o.total) : ''}${num(o.advance) > 0 ? ' · advance ' + inr(o.advance) : ''}. Dekh kar neeche <b>Save</b> dabao.`, false, 'order');
        } catch (e) {
            console.error(e);
            banner('🔨 Order form poora nahi bhara: ' + esc(e.message) + '. Jo bhara hai check karke baaki khud bharo.', true, 'order');
        }
    }
    window.psCreateOrderHere = createOrderHere;

    // ---------- handlers ----------
    window.psRender = render;
    window.psType = t => { state.type = t; render(); };
    window.psSet = (k, v) => {
        state[k] = k === 'code' ? String(v).toUpperCase().replace(/\s+/g, '') : v;
        if (k === 'code') state.pickId = '';
        if (k === 'name' || k === 'mobile') { state.custChosen = null; state.custAI = false; }
    };
    window.psMetal = m => { state.metal = m; state.purity = m === 'Gold' ? '22K' : 'Silver'; render(); };
    window.psIt = (i, k, v) => { const it = state.items[i]; if (!it) return; if (k === 'code') { it.code = String(v).toUpperCase().replace(/\s+/g, ''); it.pickId = ''; } else if (k === 'metal') { it.metal = v; it.purity = v === 'Silver' ? 'Silver' : '22K'; } else it[k] = v; };
    window.psItAdd = () => { state.items.push({ code: '', name: '', metal: 'Gold', purity: '22K', gross: '', stone: '', amount: '', pickId: '' }); render(); };
    window.psItDel = i => { state.items.splice(i, 1); if (!state.items.length) window.psItAdd(); else render(); };
    window.psOld = (i, k, v) => { const o = state.olds[i]; if (!o) return; o[k] = v; if (k !== 'name') o.amount = 0; };
    window.psOldAdd = () => { state.olds.push({ name: '', metal: 'Gold', weight: '', pct: '', rate: '', amount: 0 }); render(); };
    window.psOldDel = i => { state.olds.splice(i, 1); render(); };
    window.psCustFind = q => {
        q = String(q || '').trim().toLowerCase();
        state.custHits = q.length < 2 ? [] : state.customers.filter(c => String(c.name || '').toLowerCase().includes(q) || String(c.mobile || '').includes(q)).slice(0, 6);
        const b = $('psPick'); if (b) b.innerHTML = renderPick();
    };
    window.psCustPick = i => { const c = (state.custHits || [])[i]; if (!c) return; state.custChosen = c; state.custAI = false; state.name = c.name; state.mobile = String(c.mobile || '').replace(/\D/g, '').slice(-10); state.custHits = null; render(); };
    window.psPay = (i, k, v) => { state.pays[i][k] = k === 'amount' ? Math.round(num(v)) : v; if (k === 'mode') { state.pays[i].guess = false; render(); } };
    window.psPayDel = i => { state.pays.splice(i, 1); if (!state.pays.length) state.pays.push({ amount: 0, mode: 'Cash' }); render(); };
    window.psPayAddIfNone = () => { if (!state.pays.length) state.pays.push({ amount: 0, mode: 'Cash' }); };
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

    window.psFillSales = async function () {
        const s = state, c = saleCalc();
        if (c.err) return alert(c.err);
        if ($('editingSaleId').value) return alert('Pehle chal rahi bill edit khatam karo.');
        if (cart.length && !confirm('Cart me pehle se item hain. Unhe hata ke ye parchi bharu?')) return;
        const btn = $('psGo') || { disabled: false, innerText: '' };
        btn.disabled = true; btn.innerText = 'Bhar raha hoon...';
        const fail = m => { banner('🧾 Poora nahi bhara: ' + esc(m) + '. Jo bhara hai dekh lo, baaki khud jodo.', true, 'sale'); };
        try {
            // 1. customer (na mile to poochh ke)
            let cust = findCust();
            if (!cust) {
                if (typeof window.bjAskCustomer !== 'function') throw new Error('Customer chuno');
                cust = await window.bjAskCustomer(s.name, s.customers, s.mobile);
                if (!cust) { btn.disabled = false; btn.innerText = '➡️ Sales page me bharo'; if (!$('psGo')) closePhotoSlip(); return; }
            }
            closePhotoSlip();
            clearCart(); payments.length = 0; deletedPayments.length = 0;
            $('sumDiscVal').value = 0;
            $('applyGstToggle').checked = !!s.applyGst;
            await selectCust(cust);
            // 2. items
            for (const ic of c.items) {
                const it = s.items[ic.idx], before = cart.length;
                if (ic.kind === 'stock') {
                    loadItem(ic.item);
                    $('mkType').value = 'flat'; $('mkVal').value = ic.mk; $('itemGst').value = ic.gst;
                    calcItemLive(); addToCart();
                } else {
                    userPickMetal(it.metal);
                    $('mItemPurity').value = it.purity;
                    autoFillManualRate(); renderPurityTicks();
                    if (Math.abs(getSafeNum($('mItemRate').value) - ic.rate) > 0.01) $('mItemRate').value = ic.rate;
                    $('mItemName').value = it.name.trim();
                    $('mGrossWt').value = num(it.gross); $('mStoneWt').value = num(it.stone) || '';
                    $('mItemGst').value = ic.gst;
                    $('mMkType').value = 'flat'; $('mMkVal').value = ic.mk;
                    calcManualItem(); addManualToCart();
                }
                if (cart.length !== before + 1) return fail(`item "${it.name || it.code}" cart me nahi juda`);
            }
            // 3. purana maal (exchange)
            for (let i = 0; i < s.olds.length; i++) {
                const o = s.olds[i], oc = c.olds[i], before = cart.length;
                $('exMetalType').value = o.metal; autoFillExchangeRate();
                $('exItemName').value = o.name || (o.metal === 'Silver' ? 'Old Silver' : 'Old Gold');
                $('exGrossWt').value = oc.w; $('exStoneWt').value = '';
                $('exPurityPct').value = oc.pct; $('exItemRate').value = oc.rate;
                window.__exMinusFixed = oc.val; window.__exOrig = null;
                calcExchangeItem(); addExchangeToCart();
                window.__exMinusFixed = null;
                if (cart.length !== before + 1) return fail(`purana maal ${i + 1} cart me nahi juda`);
            }
            // 4. discount + jama
            $('sumDiscVal').value = c.disc || 0;
            const now = new Date().toISOString();
            s.pays.filter(p => p.amount > 0).forEach(p => payments.push({ mode: p.mode, amount: p.amount, date: now, isNew: true }));
            renderPayments();
            calcBillSummary();
            const grand = parseFloat(String($('sumGrand').innerText).replace(/[₹,]/g, '')) || 0;
            try { $('sumGrand').scrollIntoView({ behavior: 'smooth', block: 'center' }); } catch (e) {}
            const bad = [];
            if (Math.abs(grand - c.payable) > 1) bad.push(`Grand Total ${inr(grand)} aaya, parchi ka hisaab ${inr(c.payable)} tha (BC wallet / scheme ho sakta hai)`);
            if (c.balMismatch) bad.push(`Parchi par Balance ${inr(s.slipBal)}, app ka ${inr(c.bal)} · farak ${inr(Math.abs(c.bal - s.slipBal))}`);
            if (c.items.some(x => x.viaFuzzy)) bad.push('Item code milta-julta mila (' + c.items.filter(x => x.viaFuzzy).map(x => esc(x.item.barcode)).join(', ') + '), sahi hai ya nahi dekh lo');
            if (bad.length) banner(`🧾 Sales page bhar diya (${esc(cust.name || 'customer')}), par check karo:<br>• ${bad.join('<br>• ')}<br>Theek karke <b>"Save & Print Bill"</b> dabao.`, true, 'sale');
            else banner(`🧾 Sales page bhar diya: <b>${esc(cust.name || 'customer')}</b> · Balance <b>${inr(c.bal)}</b> ✓. Dekh kar <b>"Save & Print Bill"</b> dabao.`, false, 'sale');
        } catch (e) {
            console.error(e); banner('🧾 Sales page nahi bhara: ' + esc(e.message), true, 'sale');
            if ($('psGo')) { $('psGo').disabled = false; $('psGo').innerText = '➡️ Sales page me bharo'; }
        }
    };
    window.psConfirmSale = window.psFillSales;

    window.PhotoSlipCore.build = build; // sirf jaanch ke liye
    // Telegram inbox ke liye: photo (base64) padho, aur padhi hui parchi seedha page me bharo
    window.PhotoSlipCore.read = async function (b64, signal) {
        const parts = [{ text: PROMPT }, { inline_data: { mime_type: 'image/jpeg', data: b64 } }];
        let r = await G().ask(parts, { schema: SLIP_SCHEMA, signal });
        if (weakResult(r) && G().STRONG && G().lastModel !== G().STRONG) {
            try { const r2 = await G().ask(parts, { schema: SLIP_SCHEMA, model: G().STRONG, signal }); if (!weakResult(r2)) r = r2; } catch (e) { if (e.message === 'ROKA') throw e; }
        }
        return r;
    };
    // Salesman ne type karke bheja (jaise "kharcha 50 nasta", "sell silver box 14 5 gm 5000")
    window.PhotoSlipCore.readText = async function (text, signal) {
        const t = PROMPT + `\n\nThere is NO photo: the slip was TYPED as a chat message (Hinglish, short forms). Read it the same way.
- "kharcha/kharch/kharchа 50 nasta" -> kharch. "sell/sale/becha ..." -> sale. "order ..." -> order.
- In a sale message a word+number like "box 14" or "ear 505" may be an item code (BOX14, EAR505): put it in item_code AND in items[].code; also put the item name (e.g. "Silver box") in items[].name with metal, gross_g ("5 gm") and amount ("5000").
- A plain amount in a sale message with no c/b means the item amount; payments only if paid/jama/cash/gpay is written.
Message: ` + String(text || '').slice(0, 1500);
        let r = await G().ask([{ text: t }], { schema: SLIP_SCHEMA, signal });
        if (weakResult(r) && G().STRONG && G().lastModel !== G().STRONG) {
            try { const r2 = await G().ask([{ text: t }], { schema: SLIP_SCHEMA, model: G().STRONG, signal }); if (!weakResult(r2)) r = r2; } catch (e) { if (e.message === 'ROKA') throw e; }
        }
        return r;
    };
    window.PhotoSlipCore.weak = weakResult;
    window.PhotoSlipCore.fill = function (raw, b64) { lastB64 = b64 || ''; window.psOpenWith(raw, true); };
    if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', inject); else inject();
})();
