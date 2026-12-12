// =====================================================================
// smart-voice.js — 🎤 ek tap: seedha sunna, Gemini samjhe ki kharcha / sale / naya customer / dhoondo / kaam hai.
// "500 ka kharch chai"  "Navnath shende ko 5000 ki chandi ki payal"  "रमेश शर्मा 98765 43210"  "सुनील की girvi"
// Bolne ko text banata hai phone ka apna Hindi speech system; text ko Gemini samajhta hai.
// Zaroori: gemini-lite.js, photo-slip.js. Key na ho to purana 🎤 menu khulta hai (voice-hub.js).
// =====================================================================
(function () {
    if (window.BJ_SALESMAN) return;
    if (window.__smartVoice) return; window.__smartVoice = true;
    const esc = s => String(s == null ? '' : s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
    const SR = window.SpeechRecognition || window.webkitSpeechRecognition;
    let rec = null, listening = false, finalTxt = '';
    const $ = id => document.getElementById(id);

    const PROMPT = `You understand short spoken commands (Hindi / Hinglish / Marathi / English, often mis-spelt by speech recognition) from the owner of an Indian jewellery shop. Decide what he wants.
Return ONLY JSON:
{"intent":"kharch"|"sale"|"payment"|"new_customer"|"search"|"kaam"|"unknown",
 "expenses":[{"amount":number,"note":string,"mode":"c"|"b"|null}],
 "payment":{"party_type":"customer"|"merchant"|null,"party_name":string,"amount":number,"mode":"c"|"b"|null,"direction":"OUT"|"IN"},
 "kaam":{"title":string,"party":string|null,"due_date":"YYYY-MM-DD"|null},
 "sale":{"amount":number|null,"item_name":string|null,"item_code":string|null,"metal":"gold"|"silver"|null,"purity":string|null,"weight_g":number|null,"payments":[{"amount":number,"mode":"c"|"b"|null}],"customer_name":string|null,"mobile":string|null}}
Meaning:
- kharch: money spent by the shop ("500 ka kharch", "200 chai aur 100 pani", "1500 petrol upi se", "bijli bill 800"). expenses = one entry per item, note in short Roman letters.
- sale: something sold to a customer ("5000 ki sale", "navnath shende ko chandi ki payal becha 5000 me", "5000 ki sale chandi ki payal", "50000 ka earring becha"). sale.amount = total price. payments: amounts with c (cash/nakad) or b (upi/gpay/bank/phonepe/online); if no payment mode is said, one payment with the full amount and mode null. item_name in Roman letters (payal, chain, ring). metal "silver" for chandi/silver, "gold" for sona/gold; infer silver for payal/bichiya/kamarband/silver items, gold for mangalsutra/nath. weight_g only if a weight in grams is said. customer_name exactly as spoken (any script), mobile = 10 digits if said.
- payment: money given to / received from a named person, NOT a shop expense and NOT a sale ("ratan kishan ji ko 50000 diye", "सुनील को 5000 दिए", "vyapari mehta ko 20000 bheje", "ratan kishan ji ne 20000 diye"). direction OUT = shop gave money (ko diye / bheje / pay kiya), IN = shop received (ne diye / mile / aaye). party_type "merchant" if he says vyapari / merchant / supplier / karigar; "customer" if he says customer / grahak; otherwise null. party_name exactly as spoken without ji/bhai. mode c or b if said (upi/gpay/bank = b).
- new_customer: add a customer (a name with a phone number, "naya customer ...").
- search: looking something up for a customer ("सुनील की girvi", "रमेश का उधार", "शुभम का order").
- kaam: a task/reminder to remember ("ye kaam yaad rakhna ...", "yaad dilana", "kal Hallmark centre se payal lani hai", "roton pal ko 10 gram sona dena hai", "सुनील चेन रिपेयर शनिवार को देना"). kaam.title = the work itself in short words (without "yaad rakhna/yaad dilana"), kaam.party = person/firm/place it is with if said (else null), kaam.due_date = the day as YYYY-MM-DD worked out from words like aaj/kal/parso/shanivar/15 tarikh/agle hafte using TODAY below; null if no day was said.
- unknown: anything else.
Fill only the part that matches the intent (others empty / null). JSON only.`;

    function css() {
        const st = document.createElement('style');
        st.textContent = `
        #svOv { display:none; position:fixed; inset:0; background:rgba(0,0,0,.78); z-index:2800; align-items:center; justify-content:center; font-family:'Poppins',sans-serif; }
        #svOv .sv-box { width:92%; max-width:420px; background:#fff; border-radius:18px; padding:18px; box-sizing:border-box; text-align:center; position:relative; color:#1e293b; max-height:92vh; overflow-y:auto; }
        #svOv * { box-sizing:border-box; }
        #svOv .sv-x { position:absolute; right:10px; top:6px; border:none; background:none; font-size:1.8rem; color:#64748b; cursor:pointer; }
        #svOv .sv-mic { width:110px; height:110px; border-radius:50%; border:none; margin:10px auto; display:flex; align-items:center; justify-content:center; font-size:2.8rem; color:#fff; background:linear-gradient(135deg,#7c3aed,#5b21b6); cursor:pointer; box-shadow:0 8px 20px rgba(91,33,182,.35); }
        #svOv .sv-mic.on { background:linear-gradient(135deg,#ef4444,#b91c1c); animation:svp 1.1s infinite; }
        @keyframes svp { 0%{box-shadow:0 0 0 0 rgba(239,68,68,.55)} 70%{box-shadow:0 0 0 24px rgba(239,68,68,0)} 100%{box-shadow:0 0 0 0 rgba(239,68,68,0)} }
        #svOv .sv-st { font-weight:700; color:#5b21b6; min-height:24px; }
        #svOv .sv-heard { background:#f8fafc; border:1px dashed #cbd5e1; border-radius:10px; padding:8px; margin:10px 0; min-height:22px; color:#334155; font-size:1rem; }
        #svOv .sv-ex { font-size:.76rem; color:#64748b; line-height:1.5; }
        #svOv .sv-type { display:flex; gap:6px; margin-top:12px; }
        #svOv .sv-type input, #svOv .sv-key input { flex:1; min-width:0; padding:10px; border:1px solid #cbd5e1; border-radius:8px; font-size:1rem; font-family:inherit; }
        #svOv .sv-type button, #svOv .sv-key button { border:none; border-radius:8px; background:#334155; color:#fff; padding:0 14px; font-weight:700; cursor:pointer; }
        #svOv .sv-link { margin-top:10px; border:none; background:none; color:#5b21b6; font-weight:700; font-size:.82rem; text-decoration:underline; cursor:pointer; }
        #svOv .sv-err { background:#fef2f2; border:1px solid #fecaca; color:#b91c1c; border-radius:8px; padding:8px; font-size:.85rem; margin-top:8px; }
        #svOv .sv-key { text-align:left; margin-top:10px; font-size:.85rem; }
        #svOv .sv-key .r { display:flex; gap:6px; margin-top:6px; }`;
        document.head.appendChild(st);
    }
    function ui() {
        if ($('svOv')) return;
        css();
        const o = document.createElement('div');
        o.id = 'svOv';
        o.innerHTML = `<div class="sv-box"><button class="sv-x" type="button" onclick="smartVoiceClose()">&times;</button>
            <div style="font-weight:800;color:#5b21b6;font-size:1.05rem">🎤 Bolo, main samajh lunga</div>
            <button type="button" class="sv-mic" id="svMic" onclick="smartVoiceToggle()">🎤</button>
            <div class="sv-st" id="svSt"></div>
            <div class="sv-heard" id="svHeard" style="display:none"></div>
            <div class="sv-ex">"500 ka kharch chai" · "5000 ki sale chandi ki payal" · "नवनाथ शेंडे को 20 ग्राम पायल 5000" · "रमेश शर्मा 98765 43210" · "सुनील की girvi" · "Ratan Kishan ji ko 50000 diye"</div>
            <div class="sv-type"><input id="svText" placeholder="Ya yahan likho" onkeydown="if(event.key==='Enter') smartVoiceText()"><button type="button" onclick="smartVoiceText()">Aage</button></div>
            <div id="svMsg"></div>
            <button type="button" class="sv-link" onclick="smartVoiceMenu()">Purane alag boxes (Kharcha / Dhoondo / ...)</button></div>`;
        document.body.appendChild(o);
    }
    const st = s => { const e = $('svSt'); if (e) e.innerText = s; };
    const err = s => { const e = $('svMsg'); if (e) e.innerHTML = s ? `<div class="sv-err">${esc(s)}</div>` : ''; };

    function keyForm() {
        $('svMsg').innerHTML = `<div class="sv-key"><b>Smart mic ke liye Gemini key daalo</b> (ek hi baar, sirf is phone me rahegi)<div class="r"><input id="svKey" type="password" autocomplete="off" placeholder="AIza... yahan paste karo"><button type="button" onclick="smartVoiceSaveKey()">Save</button></div></div>`;
    }
    window.smartVoiceSaveKey = function () {
        const k = ($('svKey').value || '').trim();
        if (!k) return;
        window.BJGemini.setKey(k);
        err(''); $('svMsg').innerHTML = '<div style="color:#15803d;font-weight:700;margin-top:8px">✓ Key save ho gayi</div>';
        setTimeout(() => { $('svMsg').innerHTML = ''; start(); }, 700);
    };

    function stopRec() { try { if (rec) rec.stop(); } catch (e) {} listening = false; const m = $('svMic'); if (m) m.classList.remove('on'); }
    function start() {
        if (!SR) { st('Is phone/browser me bolne wala system nahi hai, neeche likh do.'); return; }
        if (listening) return;
        finalTxt = '';
        rec = new SR(); rec.lang = 'hi-IN'; rec.interimResults = true; rec.continuous = false; rec.maxAlternatives = 1;
        rec.onstart = () => { listening = true; $('svMic').classList.add('on'); st('Sun raha hoon... bolo'); err(''); };
        rec.onresult = ev => {
            let it = ''; finalTxt = '';
            for (let k = 0; k < ev.results.length; k++) { const r = ev.results[k]; if (r.isFinal) finalTxt += r[0].transcript + ' '; else it += r[0].transcript; }
            const h = $('svHeard'); h.style.display = ''; h.innerText = '"' + (finalTxt + it).trim() + '"';
        };
        rec.onerror = ev => {
            listening = false; $('svMic').classList.remove('on');
            st(ev.error === 'not-allowed' ? 'Mic ki permission do (phone settings me)' : ev.error === 'no-speech' ? 'Kuch suna nahi, mic dabake dobara bolo' : ev.error === 'network' ? 'Internet chahiye bolne wale system ke liye' : 'Dobara try karo (' + ev.error + ')');
        };
        rec.onend = () => { listening = false; const m = $('svMic'); if (m) m.classList.remove('on'); if (finalTxt.trim()) understand(finalTxt.trim()); else if (($('svSt') || {}).innerText === 'Sun raha hoon... bolo') st('Mic dabao aur bolo'); };
        try { rec.start(); } catch (e) { st('Mic shuru nahi hua, dobara dabao'); }
    }
    window.smartVoiceToggle = () => { if (listening) stopRec(); else start(); };
    window.smartVoiceText = () => { const el = $('svText'); const v = (el.value || '').trim(); if (!v) return; el.value = ''; const h = $('svHeard'); h.style.display = ''; h.innerText = '"' + v + '"'; understand(v); };
    window.smartVoiceClose = () => { stopRec(); $('svOv').style.display = 'none'; };
    window.smartVoiceMenu = () => { window.smartVoiceClose(); if (window.voiceHubMenu) window.voiceHubMenu(); };

    window.smartVoiceStart = function () {
        ui();
        $('svOv').style.display = 'flex';
        $('svMic').style.display = ''; kaamSt = null;
        $('svHeard').style.display = 'none'; err(''); $('svMsg').innerHTML = '';
        if (!window.BJGemini || !window.BJGemini.hasKey()) { st(''); keyForm(); return; }
        start();
    };

    async function understand(text) {
        st('⏳ Samajh raha hoon...'); err('');
        let r;
        const d0 = new Date(), ymd = x => `${x.getFullYear()}-${String(x.getMonth() + 1).padStart(2, '0')}-${String(x.getDate()).padStart(2, '0')}`;
        const today = `TODAY: ${ymd(d0)} (${d0.toLocaleDateString('en-US', { weekday: 'long' })})`;
        try { r = await window.BJGemini.ask([{ text: PROMPT + '\n' + today + '\n\nCommand: ' + text }]); }
        catch (e) {
            if (e.message === 'NOKEY') { keyForm(); return; }
            st(''); err(e.message + ' — "Purane alag boxes" se kaam chala sakte ho.'); return;
        }
        route(r || {}, text);
    }

    function goCustomers(mode, text) {
        window.smartVoiceClose();
        if (typeof window.openVC === 'function') window.openVC(mode, text);
        else location.href = 'customers.html?vc=' + encodeURIComponent(mode) + '&t=' + encodeURIComponent(text);
    }
    // ---- 🎤 se Dukaan ka kaam (Kaam & Yaad list me; us din laal ginti + Android notification) ----
    const ymdOf = d => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
    const plusDays = n => { const d = new Date(); d.setDate(d.getDate() + n); return ymdOf(d); };
    function localDue(text) { // Gemini se tarikh na mile to seedhe shabd
        const t = String(text || '').toLowerCase();
        if (/parso|parson|परसों/.test(t)) return plusDays(2);
        if (/\bkal\b|कल|tomorrow/.test(t)) return plusDays(1);
        if (/agle hafte|next week|अगले हफ्ते/.test(t)) return plusDays(7);
        return '';
    }
    let kaamSt = null;
    function openKaam(k, text) {
        let due = /^\d{4}-\d{2}-\d{2}$/.test(String(k.due_date || '')) ? k.due_date : localDue(text);
        if (!due) due = ymdOf(new Date()); // tarikh nahi boli: aaj hi list me
        kaamSt = { title: String(k.title || text || '').trim(), party: String(k.party || '').trim(), due };
        st(''); err('');
        $('svMic').style.display = 'none';
        renderKaam();
    }
    function renderKaam() {
        const k = kaamSt, segs = [['Aaj', plusDays(0)], ['Kal', plusDays(1)], ['1 hafta', plusDays(7)], ['Bina tarikh', '']];
        const btn = (lbl, v) => `<button type="button" onclick="svKaamDue('${v}')" style="flex:1;min-width:0;padding:9px 4px;border-radius:10px;border:1.5px solid ${k.due === v ? '#6b1220' : '#cbd5e1'};background:${k.due === v ? '#6b1220' : '#fff'};color:${k.due === v ? '#fff' : '#334155'};font:700 .82rem 'Poppins',sans-serif;cursor:pointer;">${lbl}</button>`;
        const inp = 'width:100%;min-width:0;padding:10px;border:1px solid #cbd5e1;border-radius:10px;font:500 .95rem Poppins,sans-serif;box-sizing:border-box;';
        $('svMsg').innerHTML = `<div style="text-align:left;margin-top:6px;">
            <div style="font-weight:800;color:#6b1220;margin-bottom:6px;">🏪 Dukaan ka kaam</div>
            <label style="font-size:.72rem;font-weight:700;color:#64748b;">Kaam kya hai</label>
            <input id="svKTitle" value="${esc(k.title)}" oninput="svKaamSet('title',this.value)" style="${inp}">
            <label style="font-size:.72rem;font-weight:700;color:#64748b;display:block;margin-top:8px;">Kiske saath (optional)</label>
            <input id="svKParty" value="${esc(k.party)}" placeholder="karigar, vyapari, bank..." oninput="svKaamSet('party',this.value)" style="${inp}">
            <label style="font-size:.72rem;font-weight:700;color:#64748b;display:block;margin-top:8px;">Kab tak</label>
            <div style="display:flex;gap:6px;">${segs.map(([l, v]) => btn(l, v)).join('')}</div>
            <input type="date" value="${esc(k.due)}" onchange="svKaamDue(this.value)" style="${inp}margin-top:6px;">
            <button type="button" id="svKSave" onclick="svKaamSave()" style="width:100%;margin-top:12px;padding:13px;border:none;border-radius:12px;background:#6b1220;color:#fff;font:800 1rem 'Poppins',sans-serif;cursor:pointer;">✅ Save</button>
            <div style="font-size:.74rem;color:#64748b;margin-top:6px;">${k.due ? 'Us din menu me laal ginti aur app me 11 / 5 baje yaad aayega.' : 'Bina tarikh: list me rahega, yaad nahi dilayega.'}</div></div>`;
    }
    window.svKaamSet = (f, v) => { if (kaamSt) kaamSt[f] = v; };
    window.svKaamDue = v => { if (!kaamSt) return; kaamSt.due = v || ''; renderKaam(); };
    window.svKaamSave = async () => {
        const k = kaamSt; if (!k) return;
        if (!k.title.trim()) return alert('Kaam kya hai, likho');
        const b = $('svKSave'); b.disabled = true; b.innerText = 'Save ho raha hai...';
        try {
            const d = new Date(), stamp = d.toLocaleDateString('en-GB') + ' ' + d.toLocaleTimeString('en-IN', { hour: '2-digit', minute: '2-digit' });
            await addItem('kaam', { title: k.title.trim(), party: k.party.trim(), dueDate: k.due || '', status: 'Active', createdAt: d.toISOString(), viaVoice: true, history: [`[${stamp}] Kaam joda (🎤 se)`] });
            try { sessionStorage.removeItem('bj_kaam_cnt_v1'); } catch (e) {} // agle page par ginti / app ki yaad taaza
            kaamSt = null;
            window.smartVoiceClose();
            const msg = `✅ Kaam save: ${k.title.trim()}${k.due ? ' (' + k.due.split('-').reverse().join('/') + ')' : ''}`;
            if (typeof showToast === 'function') showToast(msg, 'success'); else alert(msg);
            if (/kaam\.html/.test(location.pathname) && typeof window.load === 'function') try { window.load(); } catch (e) {}
        } catch (e) { b.disabled = false; b.innerText = '✅ Save'; alert('Save nahi hua: ' + e.message); }
    };

    function route(r, text) {
        const intent = r.intent;
        if (intent === 'kharch') {
            const ex = (Array.isArray(r.expenses) ? r.expenses : []).filter(x => Number(x.amount) > 0);
            if (!ex.length) { st(''); err('Kharcha ki raqam samajh nahi aayi. Dobara bolo, jaise "500 chai".'); return; }
            window.smartVoiceClose();
            return window.psOpenWith({ type: 'kharch', expenses: ex });
        }
        if (intent === 'sale') {
            const s = r.sale || {};
            let pays = (Array.isArray(s.payments) ? s.payments : []).filter(p => Number(p.amount) > 0);
            if (!pays.length && Number(s.amount) > 0) pays = [{ amount: Number(s.amount), mode: null }];
            if (!pays.length) { st(''); err('Sale ki raqam samajh nahi aayi. Dobara bolo, jaise "5000 ki sale chandi ki payal".'); return; }
            const payload = { type: 'sale', payments: pays, item_code: s.item_code, item_name: s.item_name, metal: s.metal, purity: s.purity, weight_g: s.weight_g, customer_name: s.customer_name, mobile: s.mobile, expenses: [] };
            window.smartVoiceClose();
            if (document.getElementById('view-pos')) return window.psOpenWith(payload);
            try { sessionStorage.setItem('bj_ps_pending', JSON.stringify(payload)); } catch (e) {}
            location.href = 'sales.html';
            return;
        }
        if (intent === 'payment') {
            const p = r.payment || {};
            if (!(Number(p.amount) > 0) || !String(p.party_name || '').trim()) { st(''); err('Naam ya raqam samajh nahi aayi. Aise bolo: "Ratan Kishan ji ko 50000 diye".'); return; }
            if (!window.BJVoicePay) { st(''); err('Ye page abhi payment mic support nahi karta, dobara khol ke try karo.'); return; }
            window.smartVoiceClose();
            return window.BJVoicePay.open(p);
        }
        if (intent === 'new_customer') return goCustomers('new', text);
        if (intent === 'search') return goCustomers('search', text);
        if (intent === 'kaam') return openKaam(r.kaam || {}, text);
        st(''); err('Samajh nahi aaya. Aise bolo: "500 ka kharch chai", "5000 ki sale chandi ki payal", "रमेश शर्मा 98765 43210".');
    }
})();
