// =====================================================================
// voice-customer.js — Customers page: bol ke (1) dhoondo (2) naya customer (3) kaam yaad rakho
// Phone ka apna speech system (Chrome, hi-IN). Kuch bhi save karne se pehle confirm.
// Zaroori: hindi.js (hiToRoman, nameSkeleton, hiSuggest) pehle load ho.
// =====================================================================
(function () {
    const KAAM = 'Kaam (Yaad)';
    const pad = n => String(n).padStart(2, '0');
    const dk = d => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
    const esc = s => String(s == null ? '' : s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
    const devDigits = s => String(s).replace(/[०-९]/g, d => '०१२३४५६७८९'.indexOf(d));
    const rs = v => '₹' + Math.round(v || 0).toLocaleString('en-IN');

    // ---------- Shabd ----------
    const SECTIONS = [
        ['loans', ['girvi', 'गिरवी', 'loan', 'लोन', 'gehne', 'गहने', 'rakha', 'रखा']],
        ['orders', ['order', 'ऑर्डर', 'आर्डर', 'ओर्डर', 'banwaya', 'बनवाया', 'बनाने']],
        ['schemes', ['scheme', 'स्कीम', 'bc', 'बीसी', 'kitty', 'किटी']],
        ['deposits', ['deposit', 'डिपॉजिट', 'डिपोजिट', 'jama', 'जमा', 'amanat', 'अमानत']],
        ['inquiries', ['kaam', 'काम', 'task', 'टास्क', 'yaad', 'याद']],
        ['khata', ['udhar', 'udhari', 'udhaar', 'उधार', 'उधारी', 'baki', 'baaki', 'बाकी', 'बकाया', 'khata', 'khaata', 'खाता', 'hisab', 'हिसाब', 'bill', 'बिल', 'due']]
    ];
    const FILL = ['ka', 'ki', 'ke', 'ko', 'se', 'me', 'mein', 'hai', 'he', 'kitna', 'kitni', 'kitne', 'kya', 'dikhao', 'batao', 'kholo', 'dekho', 'wala', 'wali', 'wale', 'ji', 'sahab', 'saheb', 'bhai',
        'का', 'की', 'के', 'को', 'से', 'में', 'मे', 'है', 'हैं', 'कितना', 'कितनी', 'कितने', 'क्या', 'दिखाओ', 'बताओ', 'खोलो', 'देखो', 'वाला', 'वाली', 'वाले', 'साहब', 'साब', 'और', 'aur', 'or', 'pe', 'पे', 'पर', 'par'];
    const NEW_FILL = ['naya', 'nayi', 'new', 'customer', 'grahak', 'naam', 'name', 'mobile', 'number', 'no', 'phone', 'नया', 'नई', 'ग्राहक', 'कस्टमर', 'नाम', 'मोबाइल', 'नंबर', 'नम्बर', 'फोन', 'फ़ोन', 'है', 'हैं', 'का', 'की', 'he', 'hai', 'ka', 'ki', 'jodo', 'जोड़ो', 'जोडो', 'add', 'banao', 'बनाओ'];

    // Hindi number words (tarikh / din ke liye)
    const NUMW = { 'ek': 1, 'एक': 1, 'do': 2, 'दो': 2, 'teen': 3, 'तीन': 3, 'char': 4, 'चार': 4, 'paanch': 5, 'पांच': 5, 'पाँच': 5, 'chhe': 6, 'छह': 6, 'छः': 6, 'saat': 7, 'सात': 7, 'aath': 8, 'आठ': 8,
        'nau': 9, 'नौ': 9, 'das': 10, 'दस': 10, 'gyarah': 11, 'ग्यारह': 11, 'barah': 12, 'बारह': 12, 'terah': 13, 'तेरह': 13, 'chaudah': 14, 'चौदह': 14, 'pandrah': 15, 'पंद्रह': 15, 'solah': 16, 'सोलह': 16,
        'satrah': 17, 'सत्रह': 17, 'atharah': 18, 'अठारह': 18, 'unnis': 19, 'उन्नीस': 19, 'bees': 20, 'बीस': 20, 'ikkis': 21, 'इक्कीस': 21, 'bais': 22, 'बाईस': 22, 'teis': 23, 'तेईस': 23, 'chaubis': 24, 'चौबीस': 24,
        'pachees': 25, 'पच्चीस': 25, 'chhabbis': 26, 'छब्बीस': 26, 'sattais': 27, 'सत्ताईस': 27, 'atthais': 28, 'अट्ठाईस': 28, 'untis': 29, 'उनतीस': 29, 'tees': 30, 'तीस': 30, 'ikattis': 31, 'इकतीस': 31 };
    const WEEK = [['ravivar', 'रविवार', 'sunday', 'itvaar', 'इतवार'], ['somvar', 'सोमवार', 'monday'], ['mangalvar', 'मंगलवार', 'tuesday'], ['budhvar', 'बुधवार', 'wednesday'],
        ['guruvar', 'गुरुवार', 'thursday', 'brihaspativar', 'बृहस्पतिवार', 'वीरवार'], ['shukravar', 'शुक्रवार', 'friday'], ['shanivar', 'शनिवार', 'saturday']];
    const DATE_W = ['aaj', 'आज', 'kal', 'कल', 'parso', 'parson', 'परसों', 'परसो', 'tak', 'तक', 'tarikh', 'tareekh', 'तारीख', 'तारीख़', 'din', 'दिन', 'baad', 'बाद', 'hafte', 'हफ्ते', 'हफ़्ते', 'week', 'mahine', 'महीने'];

    const toks = t => devDigits(String(t || '')).toLowerCase().replace(/[,।.!?;:]/g, ' ').split(/\s+/).filter(Boolean);
    const numOf = w => /^\d+$/.test(w) ? parseInt(w, 10) : (NUMW[w] || 0);

    // "शनिवार को देना", "कल तक", "15 तारीख", "3 दिन बाद" -> {date, used:Set(index)}
    function parseDue(tk) {
        const used = new Set(); const now = new Date(); now.setHours(0, 0, 0, 0);
        let date = null;
        tk.forEach((w, i) => {
            if (date) return;
            if (w === 'aaj' || w === 'आज') { date = new Date(now); used.add(i); }
            else if (w === 'kal' || w === 'कल') { date = new Date(now); date.setDate(date.getDate() + 1); used.add(i); }
            else if (['parso', 'parson', 'परसों', 'परसो'].includes(w)) { date = new Date(now); date.setDate(date.getDate() + 2); used.add(i); }
            else {
                const wd = WEEK.findIndex(ws => ws.includes(w));
                if (wd >= 0) { date = new Date(now); let add = (wd - now.getDay() + 7) % 7; if (add === 0) add = 7; date.setDate(date.getDate() + add); used.add(i); }
                else if (['tarikh', 'tareekh', 'तारीख', 'तारीख़'].includes(w) && i > 0 && numOf(tk[i - 1]) >= 1 && numOf(tk[i - 1]) <= 31) {
                    const d = numOf(tk[i - 1]); date = new Date(now.getFullYear(), now.getMonth(), d); if (date < now) date = new Date(now.getFullYear(), now.getMonth() + 1, d); used.add(i); used.add(i - 1);
                }
                else if (['din', 'दिन'].includes(w) && i > 0 && numOf(tk[i - 1]) > 0) { date = new Date(now); date.setDate(date.getDate() + numOf(tk[i - 1])); used.add(i); used.add(i - 1); }
                else if (['hafte', 'हफ्ते', 'हफ़्ते', 'week'].includes(w)) { date = new Date(now); date.setDate(date.getDate() + 7 * (i > 0 && numOf(tk[i - 1]) ? numOf(tk[i - 1]) : 1)); used.add(i); if (i > 0 && numOf(tk[i - 1])) used.add(i - 1); }
            }
        });
        tk.forEach((w, i) => { if (['tak', 'तक', 'baad', 'बाद', 'में', 'me', 'ko', 'को'].includes(w) && (used.has(i - 1))) used.add(i); });
        return { date: date ? dk(date) : '', used };
    }

    // ---------- Naam milana ----------
    let skelCache = new Map();
    function custSkel(c) {
        const k = String(c.id) + '|' + c.name;
        if (!skelCache.has(k)) skelCache.set(k, window.nameSkeleton ? window.nameSkeleton(c.name) : String(c.name).toLowerCase().split(/\s+/));
        return skelCache.get(k);
    }
    const tokMatch = (a, b) => a === b || (a.length >= 3 && b.length >= 3 && (a.startsWith(b) || b.startsWith(a)));
    function scoreCustomer(c, qSk, qRaw) {
        if (!qSk.length) return 0;
        const cs = custSkel(c);
        let hit = 0; qSk.forEach(q => { if (cs.some(t => tokMatch(q, t))) hit++; });
        let sc = hit / qSk.length;
        if (sc && c.nameHi && qRaw && c.nameHi.replace(/\s+/g, '').includes(qRaw.replace(/\s+/g, ''))) sc += 0.5;
        if (sc && cs.length === qSk.length) sc += 0.05; // poora naam mila
        return sc;
    }
    function findCustomers(nameWords, mobileDigits) {
        const list = (typeof aggregatedCustomers !== 'undefined' && aggregatedCustomers.length) ? aggregatedCustomers : (typeof dbCustomers !== 'undefined' ? dbCustomers : []);
        if (mobileDigits && mobileDigits.length >= 4) {
            const m = list.filter(c => String(c.mobile || '').replace(/\D/g, '').includes(mobileDigits));
            if (m.length) return m.map(c => ({ c, sc: 2 }));
        }
        const raw = nameWords.join(' ');
        const qSk = window.nameSkeleton ? window.nameSkeleton(raw) : nameWords;
        return list.map(c => ({ c, sc: scoreCustomer(c, qSk, raw) })).filter(x => x.sc >= 0.5)
            .sort((a, b) => b.sc - a.sc || ((b.c.pendingSales || 0) + (b.c.activeLoanPrin || 0)) - ((a.c.pendingSales || 0) + (a.c.activeLoanPrin || 0)));
    }

    // ---------- UI ----------
    const SR = window.SpeechRecognition || window.webkitSpeechRecognition;
    let mode = '', rec = null, listening = false, state = {};

    function injectUI() {
        const st = document.createElement('style');
        st.textContent = `
        .vc-fab { position:fixed; bottom:108px; right:34px; width:58px; height:58px; border-radius:50%; border:none; background:linear-gradient(135deg,#7c3aed,#5b21b6); color:#fff; font-size:1.6rem; box-shadow:0 6px 18px rgba(91,33,182,.4); z-index:101; cursor:pointer; }
        #vcModal { z-index:2600; }
        #vcModal .modal-content { max-width:560px; width:94%; max-height:92vh; overflow-y:auto; background:#fff; border-radius:14px; padding:18px; position:relative; }
        .vc-x { position:absolute; right:12px; top:8px; border:none; background:none; font-size:1.8rem; color:#64748b; cursor:pointer; }
        .vc-modes { display:grid; grid-template-columns:1fr; gap:10px; margin-top:8px; }
        .vc-mode { display:flex; gap:12px; align-items:center; border:2px solid #e2e8f0; background:#fff; border-radius:12px; padding:14px; text-align:left; cursor:pointer; font-family:inherit; }
        .vc-mode:hover { border-color:#7c3aed; }
        .vc-mode .ic { font-size:1.7rem; }
        .vc-mode b { display:block; font-size:1.02rem; color:#1e293b; }
        .vc-mode span { font-size:.8rem; color:#64748b; }
        .vc-mic { width:88px; height:88px; border-radius:50%; border:none; margin:6px auto 6px; display:flex; align-items:center; justify-content:center; font-size:2.2rem; color:#fff; background:linear-gradient(135deg,#7c3aed,#5b21b6); cursor:pointer; }
        .vc-mic.on { background:linear-gradient(135deg,#ef4444,#b91c1c); animation:vcp 1.1s infinite; }
        @keyframes vcp { 0%{box-shadow:0 0 0 0 rgba(239,68,68,.55)} 70%{box-shadow:0 0 0 20px rgba(239,68,68,0)} 100%{box-shadow:0 0 0 0 rgba(239,68,68,0)} }
        .vc-status { text-align:center; font-weight:700; color:#5b21b6; min-height:20px; }
        .vc-heard { text-align:center; color:#334155; background:#f8fafc; border:1px dashed #cbd5e1; border-radius:10px; padding:8px; margin:8px 0; }
        .vc-ex { text-align:center; font-size:.78rem; color:#64748b; margin-bottom:8px; }
        .vc-type { display:flex; gap:6px; margin:8px 0; }
        .vc-type input { flex:1; padding:10px; border:1px solid #cbd5e1; border-radius:8px; font-size:1rem; }
        .vc-type button, .vc-btn { border:none; border-radius:8px; background:#334155; color:#fff; padding:10px 14px; font-weight:700; cursor:pointer; font-family:inherit; }
        .vc-btn.green { background:#16a34a; width:100%; padding:13px; font-size:1.02rem; }
        .vc-btn.light { background:#f1f5f9; color:#334155; }
        .vc-res { border:1px solid #e2e8f0; border-radius:10px; padding:10px 12px; margin-bottom:8px; display:flex; justify-content:space-between; gap:10px; align-items:center; cursor:pointer; background:#fff; }
        .vc-res:hover { border-color:#7c3aed; background:#faf5ff; }
        .vc-res small { color:#64748b; }
        .vc-f label { display:block; font-size:.8rem; font-weight:700; color:#475569; margin:8px 0 3px; }
        .vc-f input, .vc-f textarea { width:100%; box-sizing:border-box; padding:10px; border:1px solid #cbd5e1; border-radius:8px; font-size:1rem; font-family:inherit; }
        .vc-warn { background:#fff7ed; border:1px solid #fdba74; color:#9a3412; border-radius:8px; padding:8px 10px; font-size:.84rem; margin-top:8px; }
        .vc-back { border:none; background:none; color:#5b21b6; font-weight:700; cursor:pointer; padding:0; margin-bottom:6px; font-family:inherit; }
        .kaam-due { display:inline-block; margin-top:6px; padding:3px 9px; border-radius:999px; font-size:.78rem; font-weight:800; }
        .kaam-late { background:#fee2e2; color:#b91c1c; } .kaam-today { background:#fef3c7; color:#92400e; } .kaam-later { background:#e0f2fe; color:#075985; }`;
        document.head.appendChild(st);
        const m = document.createElement('div');
        m.id = 'vcModal'; m.className = 'modal';
        m.innerHTML = `<div class="modal-content"><button class="vc-x" onclick="closeVC()">&times;</button><div id="vcBody"></div></div>`;
        document.body.appendChild(m);
    }

    const body = () => document.getElementById('vcBody');
    function openVC(m) { stopRec(); document.getElementById('vcModal').style.display = 'flex'; m ? startMode(m) : showHome(); }
    window.openVC = openVC;
    window.closeVC = () => { stopRec(); document.getElementById('vcModal').style.display = 'none'; };

    function showHome() {
        mode = '';
        body().innerHTML = `<h3 style="margin:0 0 4px; color:#5b21b6;">🎤 Bol ke kaam karo</h3>
        <div class="vc-modes">
            <button class="vc-mode" onclick="vcStart('search')"><span class="ic">🔍</span><div><b>Dhoondo</b><span>"सुनील निषाद की गिरवी", "रमेश का उधार", "शुभम का ऑर्डर"</span></div></button>
            <button class="vc-mode" onclick="vcStart('new')"><span class="ic">👤</span><div><b>Naya customer</b><span>"रमेश शर्मा 98765 43210"</span></div></button>
            <button class="vc-mode" onclick="vcStart('kaam')"><span class="ic">📝</span><div><b>Kaam yaad rakho</b><span>"सुनील निषाद चेन रिपेयर, शनिवार को देना"</span></div></button>
        </div>`;
    }
    window.vcStart = startMode;

    const MODE_INFO = {
        search: { t: '🔍 Dhoondo', ex: '"सुनील निषाद की गिरवी" · "रमेश का उधार" · "शुभम का ऑर्डर" · "98765"', ph: 'Ya likho: sunil girvi' },
        new: { t: '👤 Naya customer', ex: '"रमेश शर्मा 98765 43210"', ph: 'Ya likho: Ramesh Sharma 9876543210' },
        kaam: { t: '📝 Kaam yaad rakho', ex: '"सुनील निषाद चेन रिपेयर शनिवार को देना" · "रमेश की अंगूठी साइज़ कल तक"', ph: 'Ya likho: sunil chain repair shanivar' }
    };
    function startMode(m, noMic) {
        mode = m; const info = MODE_INFO[m];
        body().innerHTML = `<button class="vc-back" onclick="vcHome()">← Wapas</button>
            <h3 style="margin:0 0 6px; color:#5b21b6;">${info.t}</h3>
            ${SR ? `<button type="button" class="vc-mic" id="vcMic" onclick="vcToggle()">🎤</button><div class="vc-status" id="vcStatus">Mic dabao aur bolo</div>` : `<div class="vc-status" style="color:#b45309;">Is phone/browser me bolne wala system nahi hai, neeche likh do.</div>`}
            <div class="vc-heard" id="vcHeard" style="display:none;"></div>
            <div class="vc-ex">${info.ex}</div>
            <div class="vc-type"><input id="vcText" placeholder="${esc(info.ph)}" onkeydown="if(event.key==='Enter') vcFromText()"><button type="button" onclick="vcFromText()">Aage</button></div>
            <div id="vcOut"></div>`;
        if (SR && !noMic) setTimeout(() => vcToggle(true), 250);
    }
    // 🎤 hub se: bola hua text seedha kaam me (mic dobara nahi)
    window.openVCText = function (m, text) {
        if (!MODE_INFO[m]) m = 'search';
        stopRec(); document.getElementById('vcModal').style.display = 'flex';
        startMode(m, true);
        const h = document.getElementById('vcHeard'); if (h) { h.style.display = ''; h.innerText = '"' + text + '"'; }
        const st = document.getElementById('vcStatus'); if (st) st.innerText = '';
        handle(text);
    };
    window.vcHome = () => { stopRec(); showHome(); };
    const setStatus = s => { const e = document.getElementById('vcStatus'); if (e) e.innerText = s; };

    function stopRec() { try { if (rec) rec.stop(); } catch (e) {} listening = false; const m = document.getElementById('vcMic'); if (m) m.classList.remove('on'); }
    window.vcToggle = function (force) {
        if (!SR) return;
        if (listening && force !== true) { stopRec(); return; }
        if (listening) return;
        rec = new SR(); rec.lang = 'hi-IN'; rec.interimResults = true; rec.continuous = false;
        let fin = '';
        rec.onstart = () => { listening = true; const m = document.getElementById('vcMic'); if (m) m.classList.add('on'); setStatus('Sun raha hoon... bolo'); };
        rec.onresult = ev => { let it = ''; fin = ''; for (let k = 0; k < ev.results.length; k++) { const r = ev.results[k]; if (r.isFinal) fin += r[0].transcript + ' '; else it += r[0].transcript; } const h = document.getElementById('vcHeard'); if (h) { h.style.display = ''; h.innerText = '"' + (fin + it).trim() + '"'; } };
        rec.onerror = ev => { listening = false; const m = document.getElementById('vcMic'); if (m) m.classList.remove('on'); setStatus(ev.error === 'not-allowed' ? 'Mic ki permission do' : ev.error === 'no-speech' ? 'Kuch suna nahi, mic dabake dobara bolo' : ev.error === 'network' ? 'Internet chahiye' : 'Dobara try karo'); };
        rec.onend = () => { listening = false; const m = document.getElementById('vcMic'); if (m) m.classList.remove('on'); if (fin.trim()) handle(fin.trim()); else if ((document.getElementById('vcStatus') || {}).innerText === 'Sun raha hoon... bolo') setStatus('Mic dabao aur bolo'); };
        try { rec.start(); } catch (e) { setStatus('Mic dabao'); }
    };
    window.vcFromText = () => { const el = document.getElementById('vcText'); const v = el.value.trim(); if (!v) return; const h = document.getElementById('vcHeard'); h.style.display = ''; h.innerText = '"' + v + '"'; handle(v); };

    function handle(text) {
        setStatus('');
        if (mode === 'search') doSearch(text);
        else if (mode === 'new') doNew(text);
        else if (mode === 'kaam') doKaam(text);
    }

    // ---------- 1. DHOONDO ----------
    function doSearch(text) {
        const tk = toks(text);
        let section = '';
        const nameW = [];
        let digits = '';
        tk.forEach(w => {
            const sec = SECTIONS.find(([, ws]) => ws.includes(w));
            if (sec) { if (!section) section = sec[0]; return; }
            if (/^\d+$/.test(w)) { digits += w; return; }
            if (!FILL.includes(w)) nameW.push(w);
        });
        const res = findCustomers(nameW, digits);
        const out = document.getElementById('vcOut');
        const secName = { loans: 'Girvi', orders: 'Orders', schemes: 'Schemes', deposits: 'Deposits', inquiries: 'Kaam', khata: 'Udhari / Khata' }[section] || '';
        if (!res.length) { out.innerHTML = `<div class="vc-warn">"${esc(nameW.join(' ') || digits)}" naam ka customer nahi mila. Dobara bolo ya likho.</div>`; return; }
        const top = res[0];
        if (res.length === 1 || (top.sc >= 1 && res[1].sc < top.sc)) { openCust(top.c.id, section); return; }
        state.section = section;
        out.innerHTML = `<div style="font-weight:700; margin:6px 0;">${res.length > 6 ? 'Sabse milte-julte 6' : res.length + ' customer mile'}${secName ? ' · ' + secName : ''}: kaun?</div>` +
            res.slice(0, 6).map(x => custRow(x.c, `vcOpen('${x.c.id}')`)).join('');
    }
    function custRow(c, onclick) {
        const bits = [];
        if ((c.pendingSales || 0) > 0) bits.push('Udhari ' + rs(c.pendingSales));
        if ((c.activeLoanPrin || 0) > 0) bits.push('Girvi ' + rs(c.activeLoanPrin));
        if ((c.activeOrders || 0) > 0) bits.push(c.activeOrders + ' order');
        return `<div class="vc-res" onclick="${onclick}"><div><b>${esc(c.name)}</b>${c.nameHi ? ` <small>(${esc(c.nameHi)})</small>` : ''}<br><small>${esc(c.mobile || '')}${c.city ? ' · ' + esc(c.city) : ''}</small></div><small style="text-align:right;">${bits.join('<br>')}</small></div>`;
    }
    window.vcOpen = id => openCust(id, state.section || '');
    function openCust(id, section) {
        window.closeVC();
        if (typeof open360Modal === 'function') {
            open360Modal(id);
            if (section) {
                const btn = [...document.querySelectorAll('#c360Modal .tab')].find(b => (b.getAttribute('onclick') || '').includes(`'${section}'`));
                if (btn && typeof switch360Tab === 'function') switch360Tab(section, btn);
            }
        }
    }

    // ---------- 2. NAYA CUSTOMER ----------
    async function doNew(text) {
        const raw = devDigits(text);
        const digits = (raw.match(/\d/g) || []).join('');
        const mobile = digits.length >= 10 ? digits.slice(-10) : digits;
        const words = raw.replace(/\+?\d[\d\s-]*/g, ' ').split(/\s+/).filter(w => w && !NEW_FILL.includes(w.toLowerCase()));
        const isHindi = /[ऀ-ॿ]/.test(words.join(''));
        const nameHi = isHindi ? words.join(' ') : '';
        const nameEn = isHindi ? (window.hiToRoman ? window.hiToRoman(nameHi) : nameHi) : words.map(w => w.charAt(0).toUpperCase() + w.slice(1).toLowerCase()).join(' ');
        state.newC = { name: nameEn, nameHi, mobile };
        renderNewForm();
        if (!isHindi && nameEn && window.hiSuggest) { const s = await window.hiSuggest(nameEn); const el = document.getElementById('vcNHi'); if (el && !el.dataset.manual) { el.value = s; } }
    }
    function renderNewForm() {
        const c = state.newC;
        document.getElementById('vcOut').innerHTML = `<div class="vc-f">
            <label>Naam (English) *</label><input id="vcNEn" value="${esc(c.name)}" oninput="vcNewCheck()">
            <label>Hindi naam (print me ye chhapega)</label><input id="vcNHi" lang="hi" value="${esc(c.nameHi)}" oninput="this.dataset.manual='1'">
            <label>Mobile *</label><input id="vcNMob" type="tel" inputmode="numeric" value="${esc(c.mobile)}" oninput="vcNewCheck()">
            <div id="vcNWarn"></div>
            <div style="margin-top:12px;"><button class="vc-btn green" id="vcNSave" onclick="vcNewSave()">✓ Customer jodo</button></div>
        </div>`;
        vcNewCheck();
    }
    window.vcNewCheck = function () {
        const name = document.getElementById('vcNEn').value.trim(), mob = document.getElementById('vcNMob').value.replace(/\D/g, '');
        const list = typeof dbCustomers !== 'undefined' ? dbCustomers : [];
        let h = '';
        if (mob.length >= 10) {
            const same = list.filter(c => String(c.mobile || '').replace(/\D/g, '').endsWith(mob.slice(-10)));
            if (same.length) h += `<div class="vc-warn">⚠️ Ye number pehle se hai: ${same.map(c => `<a href="#" onclick="event.preventDefault(); vcOpen('${c.id}')"><b>${esc(c.name)}</b></a>`).join(', ')}</div>`;
        } else if (mob.length) h += `<div class="vc-warn">Mobile 10 ank ka hona chahiye (abhi ${mob.length}).</div>`;
        if (name.length >= 3) {
            const sim = findCustomers(name.split(/\s+/), '').filter(x => x.sc >= 1).slice(0, 3);
            if (sim.length) h += `<div class="vc-warn">Milte-julte naam pehle se: ${sim.map(x => `<a href="#" onclick="event.preventDefault(); vcOpen('${x.c.id}')"><b>${esc(x.c.name)}</b> (${esc(x.c.mobile || '')})</a>`).join(', ')}. Wahi hai to naya mat banao.</div>`;
        }
        document.getElementById('vcNWarn').innerHTML = h;
    };
    window.vcNewSave = async function () {
        const name = document.getElementById('vcNEn').value.trim(), nameHi = document.getElementById('vcNHi').value.trim(), mobile = document.getElementById('vcNMob').value.replace(/\D/g, '');
        if (!name) return alert('Naam daalo');
        if (mobile.length !== 10) return alert('Mobile 10 ank ka daalo');
        const btn = document.getElementById('vcNSave'); btn.disabled = true; btn.innerText = 'Jod raha hai...';
        try {
            const id = await addItem('customers', { name, nameHi, mobile, aadhar: '', pan: '', city: '', photo: '', tags: [], redeemedCoins: 0, joined: new Date().toISOString(), inquiries: [] });
            if (!id) { btn.disabled = false; btn.innerText = '✓ Customer jodo'; return; }
            if (typeof loadAllData === 'function') await loadAllData();
            skelCache = new Map();
            document.getElementById('vcOut').innerHTML = `<div style="text-align:center; padding:14px; color:#15803d; font-weight:800;">✓ ${esc(name)} jud gaya</div>
                <div style="display:flex; gap:8px;"><button class="vc-btn light" style="flex:1;" onclick="vcStart('kaam'); vcPreset('${id}')">📝 Iska kaam likho</button><button class="vc-btn" style="flex:1;" onclick="vcOpen('${id}')">Khaata kholo</button></div>`;
        } catch (e) { alert('Save nahi hua: ' + e.message); btn.disabled = false; btn.innerText = '✓ Customer jodo'; }
    };

    // ---------- 3. KAAM YAAD RAKHO ----------
    function doKaam(text) {
        const tk = toks(text);
        const due = parseDue(tk);
        const rest = tk.filter((w, i) => !due.used.has(i));
        // shuru ke 1-4 shabd me customer dhoondo (lambe se chhota)
        let best = null, used = 0;
        for (let n = Math.min(4, rest.length); n >= 1; n--) {
            const nameW = rest.slice(0, n).filter(w => !FILL.includes(w));
            if (!nameW.length) continue;
            const r = findCustomers(nameW, '');
            if (r.length && r[0].sc >= 1) { best = r; used = n; break; }
        }
        const kaamW = rest.slice(used);
        while (kaamW.length && FILL.includes(kaamW[0])) kaamW.shift();
        const kaam = kaamW.join(' ');
        state.kaam = { custId: best && (best.length === 1 || best[0].sc > best[1].sc) ? best[0].c.id : '', options: best ? best.slice(0, 5).map(x => x.c.id) : [], spokenName: best ? '' : rest.slice(0, 2).join(' '), kaam: kaam ? kaam.charAt(0).toUpperCase() + kaam.slice(1) : '', due: due.date };
        renderKaamForm();
    }
    window.vcPreset = id => { state.kaam = { custId: id, options: [], kaam: '', due: '' }; renderKaamForm(); };
    function custById(id) { const l = (typeof aggregatedCustomers !== 'undefined' && aggregatedCustomers.length) ? aggregatedCustomers : dbCustomers; return l.find(c => String(c.id) === String(id)); }
    function renderKaamForm() {
        const k = state.kaam; const c = k.custId ? custById(k.custId) : null;
        let custHtml;
        if (c) custHtml = `<div class="vc-res" style="cursor:default;"><div><b>${esc(c.name)}</b><br><small>${esc(c.mobile || '')}</small></div><button class="vc-btn light" onclick="vcKaamChange()">Badlo</button></div>`;
        else custHtml = `${k.options && k.options.length ? `<div style="font-size:.82rem; font-weight:700; margin:4px 0;">Kaun sa customer?</div>` + k.options.map(id => { const x = custById(id); return x ? custRow(x, `vcKaamPick('${id}')`) : ''; }).join('') : ''}
            <input id="vcKCust" placeholder="Customer ka naam / mobile likho" oninput="vcKaamFind(this.value)" style="width:100%; box-sizing:border-box; padding:10px; border:1px solid #cbd5e1; border-radius:8px; font-size:1rem;" value="${esc(k.spokenName || '')}">
            <div id="vcKList" style="margin-top:6px;"></div>`;
        document.getElementById('vcOut').innerHTML = `<div class="vc-f">
            <label>Customer *</label>${custHtml}
            <label>Kya kaam hai *</label><textarea id="vcKText" rows="2" oninput="state_k_text(this.value)">${esc(k.kaam)}</textarea>
            <label>Kab tak (khaali chhod sakte ho)</label><input id="vcKDue" type="date" value="${esc(k.due)}">
            <div style="margin-top:12px;"><button class="vc-btn green" id="vcKSave" onclick="vcKaamSave()">✓ Pipeline me daalo</button></div>
        </div>`;
        if (!c && k.spokenName) window.vcKaamFind(k.spokenName);
    }
    window.state_k_text = v => { state.kaam.kaam = v; };
    window.vcKaamChange = () => { state.kaam.kaam = document.getElementById('vcKText').value; state.kaam.due = document.getElementById('vcKDue').value; state.kaam.custId = ''; state.kaam.options = []; renderKaamForm(); };
    window.vcKaamPick = id => { state.kaam.kaam = document.getElementById('vcKText').value; state.kaam.due = document.getElementById('vcKDue').value; state.kaam.custId = id; state.kaam.spokenName = ''; renderKaamForm(); };
    window.vcKaamFind = q => {
        const box = document.getElementById('vcKList'); if (!box) return;
        q = String(q || '').trim(); if (q.length < 2) { box.innerHTML = ''; return; }
        const digits = (devDigits(q).match(/\d/g) || []).join('');
        const r = findCustomers(q.split(/\s+/).filter(w => !/^\d+$/.test(w)), digits).slice(0, 5);
        box.innerHTML = r.length ? r.map(x => custRow(x.c, `vcKaamPick('${x.c.id}')`)).join('') : '<small style="color:#64748b;">Koi nahi mila. Naya customer hai to pehle "Naya customer" se jodo.</small>';
    };
    window.vcKaamSave = async function () {
        const k = state.kaam;
        const text = document.getElementById('vcKText').value.trim(), due = document.getElementById('vcKDue').value;
        if (!k.custId) return alert('Customer chuno');
        if (!text) return alert('Kaam likho');
        const btn = document.getElementById('vcKSave'); btn.disabled = true; btn.innerText = 'Save ho raha hai...';
        try {
            const cust = await getItem('customers', k.custId);
            if (!cust) throw new Error('Customer nahi mila');
            if (!cust.inquiries) cust.inquiries = [];
            const ts = new Date().toLocaleString('en-IN', { day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit' });
            cust.inquiries.push({ id: Date.now(), item: text, task: text, reason: KAAM, price: '', occasion: 'None', date: due, dueDate: due, status: 'Active', viaVoice: true,
                history: [`[${ts}] Kaam diya${due ? ' — ' + new Date(due + 'T00:00:00').toLocaleDateString('en-IN', { day: 'numeric', month: 'short' }) + ' tak' : ''}`] });
            await updateItem('customers', cust);
            if (typeof loadAllData === 'function') await loadAllData();
            window.closeVC();
            if (typeof switchMainTab === 'function') switchMainTab('crm');
            alert(`✓ ${cust.name} ka kaam pipeline me daal diya`);
        } catch (e) { alert('Save nahi hua: ' + e.message); btn.disabled = false; btn.innerText = '✓ Pipeline me daalo'; }
    };

    // test ke liye
    window._vc = { parseDue, findCustomers, toks };

    function start() {
        injectUI();
        // Dusre page ke 🎤 se aaye: customers.html?vc=search|new|kaam
        const qs = new URLSearchParams(location.search);
        const vc = qs.get('vc'), vt = qs.get('vt');
        if (vc && MODE_INFO[vc]) {
            let tries = 0;
            const go = () => { if ((typeof aggregatedCustomers !== 'undefined' && aggregatedCustomers.length) || tries++ > 30) { if (vt) window.openVCText(vc, vt); else openVC(vc); } else setTimeout(go, 200); };
            go();
            try { history.replaceState(null, '', location.pathname); } catch (e) {}
        }
    }
    if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', start); else start();
})();
