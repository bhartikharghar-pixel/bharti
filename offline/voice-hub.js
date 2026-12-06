// =====================================================================
// voice-hub.js — 🎤 Bol ke kaam (ek tap)
//  - Settings me On/Off (localStorage bj_voice_on = '1'). Band ho to button hi nahi dikhta.
//  - 🎤 dabate hi sunna shuru. Bolna khatam -> app khud samjhe:
//      "500 chai, 200 petrol"      -> Kharcha
//      "Ramesh Sharma 9876543210"  -> Naya customer
//      "Sunil chain repair kal tak" -> Kaam yaad rakho
//      baaki ("Sunil ki girvi")    -> Dhoondo
//    1.5 second me apne aap chalu, galat lage to dusra chip dabao.
// =====================================================================
(function () {
    if (window.__voiceHub) return; window.__voiceHub = true;
    let on = false;
    try { on = localStorage.getItem('bj_voice_on') === '1'; } catch (e) {}
    window.bjVoiceEnabled = () => { try { return localStorage.getItem('bj_voice_on') === '1'; } catch (e) { return false; } };
    if (!on) return;

    const SR = window.SpeechRecognition || window.webkitSpeechRecognition;
    const ACT = [
        { k: 'kharcha', ic: '💸', t: 'Kharcha' },
        { k: 'search', ic: '🔍', t: 'Dhoondo' },
        { k: 'new', ic: '👤', t: 'Naya customer' },
        { k: 'kaam', ic: '📝', t: 'Kaam yaad' }
    ];
    let rec = null, listening = false, finalTxt = '', autoT = null, autoStart = 0, picked = '';

    function css() {
        const st = document.createElement('style');
        st.textContent = `
        #vhBtn { position:fixed; right:14px; bottom:18px; width:52px; height:52px; border-radius:50%; border:none; z-index:2050; cursor:pointer;
            background:#111; color:#C5A059; font-size:1.3rem; box-shadow:0 6px 18px rgba(0,0,0,.35); display:flex; align-items:center; justify-content:center;
            border:1.5px solid rgba(197,160,89,.6); transition:transform .15s; -webkit-tap-highlight-color:transparent; }
        #vhBtn:active { transform:scale(.9); }
        #vhShade { position:fixed; inset:0; z-index:3000; background:rgba(15,23,42,.45); opacity:0; pointer-events:none; transition:opacity .2s; }
        #vhShade.show { opacity:1; pointer-events:auto; }
        #vhSheet { position:fixed; left:0; right:0; bottom:0; z-index:3001; background:#fff; border-radius:22px 22px 0 0; padding:18px 18px calc(22px + env(safe-area-inset-bottom));
            transform:translateY(105%); transition:transform .25s cubic-bezier(.2,.8,.2,1); font-family:'Poppins',sans-serif; max-width:640px; margin:0 auto; box-shadow:0 -10px 30px rgba(0,0,0,.2); }
        #vhSheet.show { transform:none; }
        #vhSheet .grab { width:40px; height:4px; border-radius:4px; background:#e2e8f0; margin:-6px auto 12px; }
        #vhSheet .top { display:flex; justify-content:space-between; align-items:center; }
        #vhSheet .top b { font-size:1rem; color:#0f172a; }
        #vhSheet .x { border:none; background:#f1f5f9; width:34px; height:34px; border-radius:50%; font-size:1.1rem; cursor:pointer; color:#334155; }
        #vhMic { display:block; margin:16px auto 8px; width:84px; height:84px; border-radius:50%; border:none; background:#111; color:#C5A059; font-size:2rem; cursor:pointer; position:relative; }
        #vhMic.on { background:#C5A059; color:#111; animation:vhPulse 1.3s infinite; }
        @keyframes vhPulse { 0% { box-shadow:0 0 0 0 rgba(197,160,89,.55); } 70% { box-shadow:0 0 0 22px rgba(197,160,89,0); } 100% { box-shadow:0 0 0 0 rgba(197,160,89,0); } }
        #vhStatus { text-align:center; font-size:.85rem; color:#64748b; min-height:1.2em; }
        #vhHeard { text-align:center; font-size:1.15rem; font-weight:600; color:#0f172a; margin:10px 0 4px; min-height:1.4em; word-break:break-word; }
        #vhChips { display:none; grid-template-columns:1fr 1fr; gap:8px; margin-top:14px; }
        #vhChips button { border:1.5px solid #e2e8f0; background:#fff; border-radius:12px; padding:11px 8px; font:600 .88rem 'Poppins',sans-serif; color:#0f172a; cursor:pointer; position:relative; overflow:hidden; }
        #vhChips button.sel { border-color:#C5A059; background:#fffbeb; }
        #vhChips button .bar { position:absolute; left:0; bottom:0; height:3px; background:#C5A059; width:0; }
        #vhType { display:flex; gap:8px; margin-top:14px; }
        #vhType input { flex:1; padding:11px 12px; border:1.5px solid #e2e8f0; border-radius:12px; font:inherit; font-size:.95rem; min-width:0; }
        #vhType button { border:none; background:#111; color:#C5A059; border-radius:12px; padding:0 16px; font-weight:700; cursor:pointer; }
        #vhHint { font-size:.72rem; color:#94a3b8; text-align:center; margin-top:10px; line-height:1.5; }
        @media print { #vhBtn, #vhSheet, #vhShade { display:none !important; } }`;
        document.head.appendChild(st);
    }
    function inject() {
        css();
        const shade = document.createElement('div'); shade.id = 'vhShade'; shade.onclick = close;
        const btn = document.createElement('button'); btn.id = 'vhBtn'; btn.type = 'button'; btn.setAttribute('aria-label', 'Bol ke kaam'); btn.innerHTML = '<i class="fas fa-microphone"></i>';
        btn.onclick = open;
        const sh = document.createElement('div'); sh.id = 'vhSheet';
        sh.innerHTML = `<div class="grab"></div>
            <div class="top"><b>🎤 Bol ke kaam</b><button class="x" type="button" aria-label="Band" onclick="vhClose()">✕</button></div>
            ${SR ? '<button id="vhMic" type="button" onclick="vhMicTap()"><i class="fas fa-microphone"></i></button>' : ''}
            <div id="vhStatus"></div>
            <div id="vhHeard"></div>
            <div id="vhChips">${ACT.map(a => `<button type="button" data-k="${a.k}" onclick="vhRun('${a.k}', true)">${a.ic} ${a.t}<span class="bar"></span></button>`).join('')}</div>
            <div id="vhType"><input id="vhText" placeholder="Ya yahan likho: 500 chai" onkeydown="if(event.key==='Enter')vhTyped()"><button type="button" onclick="vhTyped()">Aage</button></div>
            <div id="vhHint">Jaise: "500 chai, 200 petrol" · "Sunil ki girvi" · "Ramesh Sharma 98765 43210" · "Sunil chain repair kal tak"</div>`;
        document.body.appendChild(shade); document.body.appendChild(btn); document.body.appendChild(sh);
        place(); window.addEventListener('resize', place); setTimeout(place, 1500);
    }
    // Page ke apne neeche wale buttons (+ / −) ke upar baithe
    function place() {
        const btn = document.getElementById('vhBtn'); if (!btn) return;
        const W = window.innerWidth, H = window.innerHeight;
        let bottom = 18;
        document.querySelectorAll('body *').forEach(el => {
            if (el.id === 'vhBtn' || el.closest('#vhSheet, .modal')) return;
            const cs = getComputedStyle(el);
            if (cs.position !== 'fixed' || cs.display === 'none' || cs.visibility === 'hidden') return;
            const r = el.getBoundingClientRect();
            if (!r.width || !r.height || r.height > H * 0.5) return;
            if (r.right > W - 80 && r.bottom > H - 200 && r.top > H * 0.5) bottom = Math.max(bottom, H - r.top + 10);
        });
        btn.style.bottom = bottom + 'px';
    }
    const $ = id => document.getElementById(id);
    const setStatus = t => { const e = $('vhStatus'); if (e) e.textContent = t; };

    function open() {
        clearAuto(); finalTxt = ''; picked = '';
        $('vhHeard').textContent = ''; $('vhChips').style.display = 'none'; $('vhText').value = '';
        $('vhShade').classList.add('show'); $('vhSheet').classList.add('show');
        if (SR) startRec(); else setStatus('Is phone me bolne ka system nahi hai, neeche likh do.');
        try { history.pushState({ vh: 1 }, ''); } catch (e) {}
    }
    function close(fromBack) {
        stopRec(); clearAuto();
        $('vhShade').classList.remove('show'); $('vhSheet').classList.remove('show');
        if (fromBack !== true) { try { if (history.state && history.state.vh) history.back(); } catch (e) {} }
    }
    window.vhClose = close;
    window.addEventListener('popstate', () => { if ($('vhSheet') && $('vhSheet').classList.contains('show')) close(true); });

    function stopRec() { try { if (rec) rec.abort ? rec.abort() : rec.stop(); } catch (e) {} rec = null; listening = false; const m = $('vhMic'); if (m) m.classList.remove('on'); }
    window.vhMicTap = () => { if (listening) { try { rec.stop(); } catch (e) {} } else { clearAuto(); $('vhChips').style.display = 'none'; startRec(); } };
    function startRec() {
        stopRec();
        finalTxt = '';
        const r = new SR(); rec = r;
        r.lang = 'hi-IN'; r.interimResults = true; r.continuous = false; r.maxAlternatives = 1;
        r.onstart = () => { if (rec !== r) return; listening = true; $('vhMic').classList.add('on'); setStatus('Sun raha hoon... bolo'); };
        r.onresult = ev => {
            if (rec !== r) return;
            let interim = ''; finalTxt = '';
            for (let k = 0; k < ev.results.length; k++) { const x = ev.results[k]; if (x.isFinal) finalTxt += x[0].transcript + ' '; else interim += x[0].transcript; }
            $('vhHeard').textContent = (finalTxt + interim).trim();
        };
        r.onerror = ev => {
            if (rec !== r) return;
            listening = false; $('vhMic').classList.remove('on');
            setStatus(ev.error === 'not-allowed' ? 'Mic ki permission do (phone settings me)' : ev.error === 'no-speech' ? 'Kuch suna nahi. Mic dabakar dobara bolo.' : ev.error === 'network' ? 'Bolne ke liye internet chahiye. Ya neeche likh do.' : 'Dobara mic dabao');
        };
        r.onend = () => {
            if (rec !== r) return;
            listening = false; $('vhMic').classList.remove('on');
            const t = (finalTxt || $('vhHeard').textContent || '').trim();
            if (t) heard(t); else if (/^Sun/.test($('vhStatus').textContent)) setStatus('Mic dabao aur bolo');
        };
        try { r.start(); setStatus('Sun raha hoon... bolo'); } catch (e) { setStatus('Mic shuru nahi hua, dobara dabao'); }
    }
    window.vhTyped = () => { const v = $('vhText').value.trim(); if (!v) return; stopRec(); $('vhHeard').textContent = v; heard(v); };

    // ---------- Kya bola? ----------
    const KHARCHA_W = /(kharch|खर्च|chai|चाय|nashta|नाश्ता|petrol|पेट्रोल|diesel|rashan|राशन|kiraya|किराया|rent|bijli|बिजली|light bill|safai|सफाई|puja|पूजा|mandir|मंदिर|packing|पैकिंग|courier|कूरियर|auto|ऑटो|bhada|भाड़ा|majdoori|मजदूरी|salary|तनख्वाह|doodh|दूध|sabzi|सब्जी|recharge|रिचार्ज|ghar|घर)/i;
    const SEARCH_W = /(girvi|गिरवी|udhar|udhaar|उधार|baki|baaki|बाकी|order|ऑर्डर|आर्डर|dhundo|dhoondo|ढूंढो|khata|खाता|scheme|स्कीम|bill|बिल|loan|लोन)/i;
    const KAAM_W = /(yaad|याद|dena|देना|देनी|dene|banana|बनाना|बनानी|repair|ripair|रिपेयर|रिपेर|size|साइज़|साइज|polish|पॉलिश|kal|कल|parso|परसों|somvar|mangal|budh|guru|shukra|shani|ravi|सोमवार|मंगलवार|बुधवार|गुरुवार|शुक्रवार|शनिवार|रविवार|tak\b|तक)/i;
    function guess(t) {
        const digits = t.replace(/[^\d]/g, ' ').split(/\s+/).join('');
        const hasPhone = /(\d[\s-]?){10}/.test(t.replace(/[^\d\s-]/g, '')) || digits.length >= 10;
        if (hasPhone) return 'new';
        if (SEARCH_W.test(t)) return 'search';
        if (KAAM_W.test(t) && !/\d{2,}/.test(t)) return 'kaam';
        let rows = [];
        try { if (window.vkParse) rows = window.vkParse(t, []) || []; } catch (e) {}
        const hasAmt = rows.some(r => Number(r.amount) > 0) || /\d+/.test(t);
        if (hasAmt && (KHARCHA_W.test(t) || /(rupay|rupe|रुपय|रुपए|₹|upi|यूपीआई|cash|कैश)/i.test(t) || /^\s*\d+/.test(t))) return 'kharcha';
        if (KAAM_W.test(t)) return 'kaam';
        return 'search';
    }
    function heard(t) {
        finalTxt = t;
        picked = guess(t);
        setStatus('Ye kaam karunga 👇 (dusra chuno to badal jayega)');
        const ch = $('vhChips'); ch.style.display = 'grid';
        ch.querySelectorAll('button').forEach(b => { b.classList.toggle('sel', b.dataset.k === picked); b.querySelector('.bar').style.width = '0'; });
        clearAuto();
        autoStart = Date.now();
        const bar = ch.querySelector(`button[data-k="${picked}"] .bar`);
        autoT = setInterval(() => {
            const p = Math.min(1, (Date.now() - autoStart) / 1500);
            if (bar) bar.style.width = (p * 100) + '%';
            if (p >= 1) { clearAuto(); vhRun(picked); }
        }, 40);
    }
    function clearAuto() { if (autoT) { clearInterval(autoT); autoT = null; } }

    // ---------- Kaam chalao ----------
    window.vhRun = function (k) {
        clearAuto();
        const t = (finalTxt || '').trim();
        if (!t) return;
        close();
        if (k === 'kharcha') {
            if (typeof window.openVoiceKharchaText === 'function') window.openVoiceKharchaText(t);
            else alert('Kharcha wala system load nahi hua, page refresh karo.');
            return;
        }
        if (typeof window.openVCText === 'function') window.openVCText(k, t);
        else location.href = 'customers.html?vc=' + encodeURIComponent(k) + '&vt=' + encodeURIComponent(t);
    };

    if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', inject); else inject();
})();
