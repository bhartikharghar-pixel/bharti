// =====================================================================
// voice-kharcha.js — Bol ke kharcha (Quick page)
// "500 rashan", "पांच सौ राशन और दो सौ चाय", "1500 petrol upi se"
// Phone ka apna speech system (Chrome, hi-IN) + apna hisab — koi paid AI nahi.
// =====================================================================
(function () {
    const GHAR = 'Ghar Kharcha';
    const SHOP = 'Shop Expense';

    // ---------- Number words ----------
    const UNITS = {
        'ek': 1, 'एक': 1, 'do': 2, 'दो': 2, 'teen': 3, 'tin': 3, 'तीन': 3, 'char': 4, 'chaar': 4, 'चार': 4, 'paanch': 5, 'panch': 5, 'पांच': 5, 'पाँच': 5,
        'chhe': 6, 'che': 6, 'chha': 6, 'छह': 6, 'छः': 6, 'छे': 6, 'saat': 7, 'सात': 7, 'aath': 8, 'आठ': 8, 'nau': 9, 'नौ': 9, 'das': 10, 'दस': 10,
        'gyarah': 11, 'ग्यारह': 11, 'barah': 12, 'baarah': 12, 'बारह': 12, 'terah': 13, 'तेरह': 13, 'chaudah': 14, 'चौदह': 14, 'pandrah': 15, 'pandhrah': 15, 'पंद्रह': 15,
        'solah': 16, 'सोलह': 16, 'satrah': 17, 'सत्रह': 17, 'atharah': 18, 'अठारह': 18, 'unnis': 19, 'उन्नीस': 19, 'bees': 20, 'bis': 20, 'बीस': 20,
        'pachees': 25, 'pachis': 25, 'पच्चीस': 25, 'tees': 30, 'tis': 30, 'तीस': 30, 'paintis': 35, 'पैंतीस': 35, 'chalis': 40, 'chaalis': 40, 'चालीस': 40,
        'paintalis': 45, 'पैंतालीस': 45, 'pachas': 50, 'pachaas': 50, 'पचास': 50, 'pachpan': 55, 'पचपन': 55, 'saath': 60, 'sath': 60, 'साठ': 60,
        'painsath': 65, 'पैंसठ': 65, 'sattar': 70, 'सत्तर': 70, 'pachattar': 75, 'पचहत्तर': 75, 'assi': 80, 'अस्सी': 80, 'nabbe': 90, 'nabbe': 90, 'नब्बे': 90,
        'dedh': 1.5, 'डेढ़': 1.5, 'डेढ': 1.5, 'dhai': 2.5, 'dhaai': 2.5, 'ढाई': 2.5, 'sava': 1.25, 'सवा': 1.25, 'pauna': 0.75, 'पौने': 0.75, 'पौना': 0.75
    };
    const MULT = { 'sau': 100, 'so': 100, 'सौ': 100, 'hazar': 1000, 'hazaar': 1000, 'hajar': 1000, 'hajaar': 1000, 'हज़ार': 1000, 'हजार': 1000, 'thousand': 1000, 'hundred': 100, 'lakh': 100000, 'लाख': 100000 };
    const SADHE = ['sadhe', 'saadhe', 'साढ़े', 'साढे'];
    const devDigits = s => s.replace(/[०-९]/g, d => '०१२३४५६७८९'.indexOf(d));

    // ---------- Mode / filler ----------
    const BANK_W = ['upi', 'bank', 'बैंक', 'online', 'ऑनलाइन', 'ऑनलाईन', 'phonepe', 'phone pe', 'फोनपे', 'फ़ोनपे', 'gpay', 'google pay', 'गूगल', 'paytm', 'पेटीएम', 'यूपीआई', 'card', 'कार्ड'];
    const CASH_W = ['cash', 'कैश', 'नकद', 'naqad', 'nakad', 'galla', 'गल्ला', 'गल्ले'];
    const FILL = ['aur', 'और', 'or', 'tatha', 'तथा', 'phir', 'फिर', 'ka', 'ki', 'ke', 'ko', 'se', 'me', 'mein', 'का', 'की', 'के', 'को', 'से', 'में', 'मे', 'diya', 'diye', 'दिया', 'दिए', 'दिये',
        'rupaye', 'rupay', 'rupees', 'rupee', 'rs', 'रुपए', 'रुपये', 'रूपए', 'रूपये', 'रुपया', '₹', 'kharcha', 'खर्चा', 'खर्च', 'hua', 'हुआ', 'liya', 'लिया', 'gaya', 'गया', 'ne', 'ने', 'wala', 'वाला', 'wale', 'वाले', 'pe', 'पे', 'par', 'पर'];

    // ---------- Category keywords ----------
    const CAT_KEYS = [
        [GHAR, ['rashan', 'ration', 'राशन', 'sabzi', 'sabji', 'सब्जी', 'सब्ज़ी', 'doodh', 'dudh', 'दूध', 'ghar', 'घर', 'kirana', 'किराना', 'aata', 'atta', 'आटा', 'gas', 'गैस', 'cylinder', 'सिलेंडर', 'fees', 'फीस', 'dawai', 'दवाई', 'दवा', 'medical', 'मेडिकल', 'bachchon', 'बच्चों', 'school', 'स्कूल', 'fal', 'फल', 'anaj', 'अनाज', 'tel', 'तेल', 'chawal', 'चावल', 'dal', 'दाल', 'chini', 'चीनी']],
        ['Tea & Snacks', ['chai', 'chay', 'चाय', 'nashta', 'naashta', 'नाश्ता', 'snacks', 'स्नैक्स', 'samosa', 'समोसा', 'pani', 'paani', 'पानी', 'coffee', 'कॉफी', 'biscuit', 'बिस्किट', 'cold drink', 'कोल्ड', 'mithai', 'मिठाई']],
        ['Petrol', ['petrol', 'पेट्रोल', 'diesel', 'डीजल', 'डीज़ल', 'cng', 'सीएनजी']],
        ['Electricity Bill', ['bijli', 'बिजली', 'light', 'लाइट', 'electricity', 'इलेक्ट्रिसिटी', 'mseb', 'mahavitaran']],
        ['Shop Rent', ['kiraya', 'kiraaya', 'किराया', 'rent', 'रेंट', 'bhada', 'भाड़ा', 'भाडा']],
        ['Packaging', ['packing', 'packaging', 'पैकिंग', 'dibba', 'dibbe', 'डिब्बा', 'डिब्बे', 'box', 'बॉक्स', 'thaili', 'थैली', 'polythene', 'पॉलिथीन', 'pouch', 'पाउच']],
        ['Puja & Temple', ['puja', 'pooja', 'पूजा', 'agarbatti', 'अगरबत्ती', 'mandir', 'मंदिर', 'phool', 'फूल', 'prasad', 'प्रसाद', 'diya', 'दीया', 'nariyal', 'नारियल']]
    ];

    function normTokens(text) {
        let t = devDigits(String(text || '')).toLowerCase();
        t = t.replace(/₹\s*/g, ' ').replace(/(\d),(\d)/g, '$1$2').replace(/(\d)\s*(k)\b/g, (m, d) => d + '000');
        t = t.replace(/phone pe/g, 'phonepe').replace(/google pay/g, 'gpay').replace(/cold drink/g, 'colddrink');
        t = t.replace(/(\d)([^\d\s.])/g, '$1 $2').replace(/([^\d\s.])(\d)/g, '$1 $2');
        return t.split(/[\s,।.!?;:\-–]+/).filter(Boolean);
    }
    const isNumTok = w => /^\d+(\.\d+)?$/.test(w) || UNITS[w] !== undefined || MULT[w] !== undefined || SADHE.includes(w);

    // tokens[i..] se ek number padho, [value, nextIndex] ya null
    function readNumber(tok, i) {
        let total = 0, cur = null, j = i, plusHalf = false, any = false;
        while (j < tok.length) {
            const w = tok[j];
            if (SADHE.includes(w)) { plusHalf = true; j++; continue; }
            if (/^\d+(\.\d+)?$/.test(w)) { if (cur !== null && !MULT[tok[j - 1]]) break; cur = (cur || 0) + parseFloat(w); any = true; j++; continue; }
            if (UNITS[w] !== undefined) { if (cur !== null && cur >= 1 && UNITS[w] >= 1 && cur % 100 !== 0) break; cur = (cur || 0) + UNITS[w]; any = true; j++; continue; }
            if (MULT[w] !== undefined) {
                let base = cur === null ? 1 : cur;
                if (plusHalf) { base += 0.5; plusHalf = false; }
                if (MULT[w] >= 1000) { total += base * MULT[w]; cur = null; }
                else cur = base * MULT[w];
                any = true; j++; continue;
            }
            break;
        }
        if (!any) return null;
        let v = total + (cur || 0);
        if (plusHalf) v += 0.5;
        return [Math.round(v), j];
    }

    function pickCategory(words, cats) {
        const low = words.map(w => w.toLowerCase());
        const has = k => low.some(w => w === k || (k.length >= 4 && w.startsWith(k)));
        // User ki apni category ka naam bola ho
        for (const c of cats) {
            const parts = String(c).toLowerCase().split(/[^a-zऀ-ॿ]+/).filter(p => p.length >= 4);
            if (parts.length && parts.some(p => has(p))) return c.trim();
        }
        for (const [cat, keys] of CAT_KEYS) {
            if (keys.some(has)) {
                if (cat === GHAR) return GHAR;
                const real = cats.find(x => String(x).trim().toLowerCase() === cat.toLowerCase());
                return real ? real.trim() : cat;
            }
        }
        return SHOP;
    }

    // "500 rashan aur 200 chai upi se" -> [{amount, words, mode}]
    function parseSpeech(text, cats) {
        const tok = normTokens(text);
        const segs = []; let seg = { before: [], after: [], amount: 0, mode: '' };
        let i = 0;
        while (i < tok.length) {
            const w = tok[i];
            if (isNumTok(w)) {
                const r = readNumber(tok, i);
                if (r && r[0] > 0) {
                    if (seg.amount) {
                        const next = { before: [], after: [], amount: 0, mode: '' };
                        if (seg.before.length && seg.after.length) { next.before = seg.after; seg.after = []; }
                        segs.push(seg); seg = next;
                    }
                    seg.amount = r[0]; i = r[1]; continue;
                }
            }
            if (BANK_W.includes(w)) { seg.mode = 'Bank Transfer'; i++; continue; }
            if (CASH_W.includes(w)) { seg.mode = 'Cash'; i++; continue; }
            if (!FILL.includes(w)) (seg.amount ? seg.after : seg.before).push(w);
            i++;
        }
        if (seg.amount || seg.before.length || seg.after.length) segs.push(seg);
        // Bina raqam wale tukde pichhle me jod do
        const out = [];
        segs.forEach(s => { if (!s.amount && out.length) { out[out.length - 1].words.push(...s.before, ...s.after); if (s.mode) out[out.length - 1].mode = s.mode; } else out.push({ amount: s.amount, words: [...s.before, ...s.after], mode: s.mode }); });
        // Ek hi mode bola ho to sab pe lagao
        const anyMode = out.map(o => o.mode).filter(Boolean);
        out.forEach(o => { if (!o.mode) o.mode = anyMode.length === 1 ? anyMode[0] : 'Cash'; });
        return out.filter(o => o.amount > 0 || o.words.length).map(o => {
            const note = o.words.join(' ').trim();
            return { amount: o.amount, category: pickCategory(o.words, cats || []), mode: o.mode, note: note ? note.charAt(0).toUpperCase() + note.slice(1) : '' };
        });
    }
    window.vkParse = parseSpeech;

    if (typeof document === 'undefined' || !document.createElement) return;

    // ---------- UI ----------
    const SR = window.SpeechRecognition || window.webkitSpeechRecognition;
    let rec = null, listening = false, rows = [], heard = '';
    const esc = s => String(s == null ? '' : s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
    const getCats = () => { let c = []; try { c = JSON.parse(localStorage.getItem('my_expense_cats')) || []; } catch (e) {} if (!c.length) c = ['Tea & Snacks', 'Petrol', 'Shop Rent', 'Electricity Bill', 'Packaging', 'Puja & Temple']; return c.map(x => String(x).trim()); };
    const catOptions = sel => { const list = [...new Set([...getCats(), SHOP, GHAR, sel].filter(Boolean))]; return list.map(c => `<option value="${esc(c)}"${c === sel ? ' selected' : ''}>${c === GHAR ? 'Ghar Kharcha (dukan ka nahi)' : esc(c)}</option>`).join(''); };

    function injectUI() {
        const st = document.createElement('style');
        st.textContent = `
        .vk-btn { width:100%; margin:-8px 0 18px; border:none; border-radius:12px; padding:12px; font:800 1rem 'Poppins',sans-serif; color:#fff; background:linear-gradient(135deg,#7c3aed,#5b21b6); box-shadow:0 6px 15px rgba(91,33,182,.25); display:flex; align-items:center; justify-content:center; gap:10px; cursor:pointer; }
        .vk-btn small { font-weight:500; opacity:.85; font-size:.75rem; }
        #vkModal { display:none; position:fixed; inset:0; background:rgba(0,0,0,.75); z-index:2600; align-items:center; justify-content:center; }
        #vkModal .modal-content { max-width:560px; width:94%; max-height:92vh; overflow-y:auto; background:#fff; border-radius:14px; padding:18px; position:relative; box-sizing:border-box; }
        #vkModal .close-btn { position:absolute; right:12px; top:8px; border:none; background:none; font-size:1.8rem; color:#64748b; cursor:pointer; }
        .vk-mic { width:96px; height:96px; border-radius:50%; border:none; margin:6px auto 8px; display:flex; align-items:center; justify-content:center; font-size:2.4rem; color:#fff; background:linear-gradient(135deg,#7c3aed,#5b21b6); cursor:pointer; box-shadow:0 8px 20px rgba(91,33,182,.35); }
        .vk-mic.on { background:linear-gradient(135deg,#ef4444,#b91c1c); animation:vkp 1.1s infinite; }
        @keyframes vkp { 0%{box-shadow:0 0 0 0 rgba(239,68,68,.55)} 70%{box-shadow:0 0 0 22px rgba(239,68,68,0)} 100%{box-shadow:0 0 0 0 rgba(239,68,68,0)} }
        .vk-status { text-align:center; font-weight:700; color:#5b21b6; min-height:22px; }
        .vk-heard { text-align:center; color:#334155; font-size:1rem; background:#f8fafc; border:1px dashed #cbd5e1; border-radius:10px; padding:8px; margin:8px 0; min-height:20px; }
        .vk-ex { text-align:center; font-size:.78rem; color:#64748b; }
        .vk-type { display:flex; gap:6px; margin:10px 0; }
        .vk-type input { flex:1; padding:10px; border:1px solid #cbd5e1; border-radius:8px; font-size:1rem; }
        .vk-type button { border:none; border-radius:8px; background:#334155; color:#fff; padding:0 14px; font-weight:700; cursor:pointer; }
        .vk-row { border:1px solid #e2e8f0; border-radius:10px; padding:10px; margin-bottom:8px; background:#fff; }
        .vk-row.ghar { border-color:#f59e0b; background:#fffbeb; }
        .vk-row .g { display:grid; grid-template-columns: 1fr 1.4fr; gap:6px; }
        .vk-row input, .vk-row select { width:100%; padding:9px; border:1px solid #cbd5e1; border-radius:8px; font-size:.95rem; box-sizing:border-box; font-family:inherit; }
        .vk-row .amt { font-size:1.15rem; font-weight:800; color:#b91c1c; }
        .vk-row .top { display:flex; justify-content:space-between; align-items:center; margin-bottom:6px; font-size:.78rem; font-weight:700; color:#64748b; }
        .vk-row .del { border:none; background:#fee2e2; color:#b91c1c; border-radius:6px; padding:4px 10px; font-weight:800; cursor:pointer; }
        .vk-save { width:100%; padding:14px; border:none; border-radius:10px; background:#16a34a; color:#fff; font:800 1.05rem 'Poppins',sans-serif; cursor:pointer; }
        .vk-save:disabled { opacity:.6; }`;
        document.head.appendChild(st);

        // Button ab voice-hub.js (ek hi 🎤, kone me) se khulta hai
        const m = document.createElement('div');
        m.id = 'vkModal'; m.className = 'modal';
        m.innerHTML = `<div class="modal-content">
            <button class="close-btn" onclick="closeVoiceKharcha()">&times;</button>
            <h3 style="margin-top:0; color:#5b21b6;">🎤 Bol ke kharcha</h3>
            <div id="vkMicBox">
                <button type="button" class="vk-mic" id="vkMic" onclick="toggleVoiceKharcha()">🎤</button>
                <div class="vk-status" id="vkStatus">Mic dabao aur bolo</div>
            </div>
            <div class="vk-heard" id="vkHeard" style="display:none;"></div>
            <div class="vk-ex">Jaise: "पांच सौ राशन" · "200 chai aur 100 pani" · "1500 petrol upi se" · "800 bijli ka bill"</div>
            <div class="vk-type"><input id="vkText" placeholder="Ya yahan likho: 500 rashan" onkeydown="if(event.key==='Enter') vkFromText()"><button type="button" onclick="vkFromText()">Jodo</button></div>
            <div id="vkRows"></div>
            <div id="vkFoot" style="display:none;">
                <div id="vkTotal" style="text-align:right; font-weight:800; margin:4px 0 10px;"></div>
                <button type="button" class="vk-save" id="vkSaveBtn" onclick="saveVoiceKharcha()">✓ Save karo</button>
                <div style="font-size:.74rem; color:#64748b; margin-top:8px;">"Ghar Kharcha" Quick ke hisab me nikla hua dikhega, par Reports me dukan ke kharche/munafe me nahi judega.</div>
            </div>
        </div>`;
        document.body.appendChild(m);
        if (!SR) {
            document.getElementById('vkMicBox').innerHTML = '<div class="vk-status" style="color:#b45309;">Is phone/browser me bolne wala system nahi hai. Neeche likh ke daal sakte ho (Chrome me mic chalega).</div>';
        }
    }

    function renderRows() {
        const box = document.getElementById('vkRows');
        box.innerHTML = rows.map((r, i) => `<div class="vk-row${r.category === GHAR ? ' ghar' : ''}">
            <div class="top"><span>Kharcha ${i + 1}</span><button type="button" class="del" onclick="vkDel(${i})">✕ Hatao</button></div>
            <div class="g">
                <input type="number" class="amt" value="${r.amount || ''}" placeholder="₹ Raqam" oninput="vkSet(${i},'amount',this.value)">
                <select onchange="vkSet(${i},'category',this.value)">${catOptions(r.category)}</select>
                <select onchange="vkSet(${i},'mode',this.value)"><option value="Cash"${r.mode === 'Cash' ? ' selected' : ''}>Cash (Galla)</option><option value="Bank Transfer"${r.mode !== 'Cash' ? ' selected' : ''}>Bank / UPI</option></select>
                <input type="text" value="${esc(r.note)}" placeholder="Note" oninput="vkSet(${i},'note',this.value)">
            </div>
        </div>`).join('');
        const tot = rows.reduce((a, r) => a + (parseFloat(r.amount) || 0), 0);
        document.getElementById('vkFoot').style.display = rows.length ? '' : 'none';
        document.getElementById('vkTotal').innerText = `Kul: ₹${Math.round(tot).toLocaleString('en-IN')} (${rows.length} kharcha)`;
    }
    window.vkSet = (i, k, v) => { if (!rows[i]) return; rows[i][k] = k === 'amount' ? (parseFloat(v) || 0) : v; if (k !== 'note') renderRows(); else { const t = rows.reduce((a, r) => a + (parseFloat(r.amount) || 0), 0); document.getElementById('vkTotal').innerText = `Kul: ₹${Math.round(t).toLocaleString('en-IN')} (${rows.length} kharcha)`; } };
    window.vkDel = i => { rows.splice(i, 1); renderRows(); };

    function addFromText(text) {
        const got = parseSpeech(text, getCats());
        if (!got.length) { setStatus('Raqam samajh nahi aayi, dobara bolo'); return; }
        rows.push(...got); renderRows();
        const miss = got.filter(g => !g.amount).length;
        setStatus(miss ? 'Raqam nahi mili, khaane me daal do' : 'Check karke Save dabao');
    }
    window.vkFromText = () => { const el = document.getElementById('vkText'); const v = el.value.trim(); if (!v) return; addFromText(v); el.value = ''; };
    const setStatus = s => { const e = document.getElementById('vkStatus'); if (e) e.innerText = s; };

    function openVoiceKharcha() {
        rows = []; heard = '';
        renderRows();
        document.getElementById('vkHeard').style.display = 'none';
        setStatus(SR ? 'Mic dabao aur bolo' : '');
        document.getElementById('vkModal').style.display = 'flex';
        if (SR) setTimeout(() => toggleVoiceKharcha(true), 250);
    }
    window.openVoiceKharcha = openVoiceKharcha;
    window.closeVoiceKharcha = () => { stopRec(); document.getElementById('vkModal').style.display = 'none'; };

    function stopRec() { try { if (rec) rec.stop(); } catch (e) {} listening = false; const m = document.getElementById('vkMic'); if (m) m.classList.remove('on'); }
    window.toggleVoiceKharcha = function (forceStart) {
        if (!SR) return;
        if (listening && forceStart !== true) { stopRec(); return; }
        if (listening) return;
        rec = new SR();
        rec.lang = 'hi-IN'; rec.interimResults = true; rec.continuous = false; rec.maxAlternatives = 1;
        let finalTxt = '';
        rec.onstart = () => { listening = true; document.getElementById('vkMic').classList.add('on'); setStatus('Sun raha hoon... bolo'); };
        rec.onresult = ev => {
            let interim = ''; finalTxt = '';
            for (let k = 0; k < ev.results.length; k++) { const r = ev.results[k]; if (r.isFinal) finalTxt += r[0].transcript + ' '; else interim += r[0].transcript; }
            const hb = document.getElementById('vkHeard'); hb.style.display = ''; hb.innerText = '"' + (finalTxt + interim).trim() + '"';
        };
        rec.onerror = ev => {
            listening = false; document.getElementById('vkMic').classList.remove('on');
            setStatus(ev.error === 'not-allowed' ? 'Mic ki permission do (browser settings me)' : ev.error === 'no-speech' ? 'Kuch suna nahi, mic dabake dobara bolo' : ev.error === 'network' ? 'Internet chahiye bolne wale system ke liye' : 'Dobara try karo (' + ev.error + ')');
        };
        rec.onend = () => {
            listening = false; const m = document.getElementById('vkMic'); if (m) m.classList.remove('on');
            if (finalTxt.trim()) addFromText(finalTxt.trim());
            else if (document.getElementById('vkStatus').innerText.startsWith('Sun')) setStatus('Mic dabao aur bolo');
        };
        try { rec.start(); } catch (e) { setStatus('Mic shuru nahi hua, dobara dabao'); }
    };

    window.saveVoiceKharcha = async function () {
        const good = rows.filter(r => (parseFloat(r.amount) || 0) > 0);
        if (!good.length) return alert('Koi raqam nahi hai');
        if (good.length !== rows.length && !confirm('Jinme raqam nahi hai wo chhod denge. Baaki save karein?')) return;
        const selectedDate = (document.getElementById('selectedDate') || {}).value || (typeof getTodayLocalStr === 'function' ? getTodayLocalStr() : '');
        if (typeof isDayLocked === 'function' && isDayLocked(selectedDate)) return alert(`🔒 ${selectedDate} लॉक है! पहले Unlock करें।`);
        if (typeof cashMilanHistory !== 'undefined' && typeof isDayLocked === 'function') {
            const later = Object.keys(cashMilanHistory || {}).filter(d => d > selectedDate && isDayLocked(d)).sort();
            if (later.length) return alert(`🔒 ${selectedDate} ke baad ka din ${later[0]} lock hai. Pehle use Unlock karein.`);
        }
        const btn = document.getElementById('vkSaveBtn'); btn.disabled = true; btn.innerText = 'Save ho raha hai...';
        try {
            const dateIso = typeof getEntryIsoForSelectedDate === 'function' ? getEntryIsoForSelectedDate() : new Date().toISOString();
            for (const r of good) {
                await addItem('cashflow', { date: dateIso, type: 'OUT', mode: r.mode || 'Cash', category: r.category || SHOP, amount: Math.round(parseFloat(r.amount)), note: r.note || r.category, isManual: true, viaVoice: true });
            }
            if (typeof showToast === 'function') showToast(`${good.length} kharcha save hua`, 'success');
            window.closeVoiceKharcha();
            if (typeof updateDashboardAndLogs === 'function') await updateDashboardAndLogs();
        } catch (e) {
            console.error(e); alert('Save nahi hua: ' + e.message);
        } finally { btn.disabled = false; btn.innerText = '✓ Save karo'; }
    };

    if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', injectUI); else injectUI();

    // 🎤 hub se: bola hua text seedha kharcha me (mic dobara nahi)
    window.openVoiceKharchaText = function (text) {
        rows = []; heard = '';
        renderRows();
        document.getElementById('vkModal').style.display = 'flex';
        const hb = document.getElementById('vkHeard'); hb.style.display = ''; hb.innerText = '"' + text + '"';
        setStatus('');
        addFromText(text);
    };
    window.closeVoiceKharcha = () => { stopRec(); document.getElementById('vkModal').style.display = 'none'; };

    function stopRec() { try { if (rec) rec.stop(); } catch (e) {} listening = false; const m = document.getElementById('vkMic'); if (m) m.classList.remove('on'); }
    window.toggleVoiceKharcha = function (forceStart) {
        if (!SR) return;
        if (listening && forceStart !== true) { stopRec(); return; }
        if (listening) return;
        rec = new SR();
        rec.lang = 'hi-IN'; rec.interimResults = true; rec.continuous = false; rec.maxAlternatives = 1;
        let finalTxt = '';
        rec.onstart = () => { listening = true; document.getElementById('vkMic').classList.add('on'); setStatus('Sun raha hoon... bolo'); };
        rec.onresult = ev => {
            let interim = ''; finalTxt = '';
            for (let k = 0; k < ev.results.length; k++) { const r = ev.results[k]; if (r.isFinal) finalTxt += r[0].transcript + ' '; else interim += r[0].transcript; }
            const hb = document.getElementById('vkHeard'); hb.style.display = ''; hb.innerText = '"' + (finalTxt + interim).trim() + '"';
        };
        rec.onerror = ev => {
            listening = false; document.getElementById('vkMic').classList.remove('on');
            setStatus(ev.error === 'not-allowed' ? 'Mic ki permission do (browser settings me)' : ev.error === 'no-speech' ? 'Kuch suna nahi, mic dabake dobara bolo' : ev.error === 'network' ? 'Internet chahiye bolne wale system ke liye' : 'Dobara try karo (' + ev.error + ')');
        };
        rec.onend = () => {
            listening = false; const m = document.getElementById('vkMic'); if (m) m.classList.remove('on');
            if (finalTxt.trim()) addFromText(finalTxt.trim());
            else if (document.getElementById('vkStatus').innerText.startsWith('Sun')) setStatus('Mic dabao aur bolo');
        };
        try { rec.start(); } catch (e) { setStatus('Mic shuru nahi hua, dobara dabao'); }
    };

    window.saveVoiceKharcha = async function () {
        const good = rows.filter(r => (parseFloat(r.amount) || 0) > 0);
        if (!good.length) return alert('Koi raqam nahi hai');
        if (good.length !== rows.length && !confirm('Jinme raqam nahi hai wo chhod denge. Baaki save karein?')) return;
        const selectedDate = (document.getElementById('selectedDate') || {}).value || (typeof getTodayLocalStr === 'function' ? getTodayLocalStr() : '');
        if (typeof isDayLocked === 'function' && isDayLocked(selectedDate)) return alert(`🔒 ${selectedDate} लॉक है! पहले Unlock करें।`);
        if (typeof cashMilanHistory !== 'undefined' && typeof isDayLocked === 'function') {
            const later = Object.keys(cashMilanHistory || {}).filter(d => d > selectedDate && isDayLocked(d)).sort();
            if (later.length) return alert(`🔒 ${selectedDate} ke baad ka din ${later[0]} lock hai. Pehle use Unlock karein.`);
        }
        const btn = document.getElementById('vkSaveBtn'); btn.disabled = true; btn.innerText = 'Save ho raha hai...';
        try {
            const dateIso = typeof getEntryIsoForSelectedDate === 'function' ? getEntryIsoForSelectedDate() : new Date().toISOString();
            for (const r of good) {
                await addItem('cashflow', { date: dateIso, type: 'OUT', mode: r.mode || 'Cash', category: r.category || SHOP, amount: Math.round(parseFloat(r.amount)), note: r.note || r.category, isManual: true, viaVoice: true });
            }
            if (typeof showToast === 'function') showToast(`${good.length} kharcha save hua`, 'success');
            window.closeVoiceKharcha();
            if (typeof updateDashboardAndLogs === 'function') await updateDashboardAndLogs();
        } catch (e) {
            console.error(e); alert('Save nahi hua: ' + e.message);
        } finally { btn.disabled = false; btn.innerText = '✓ Save karo'; }
    };

    if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', injectUI); else injectUI();
})();
