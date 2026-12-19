// =====================================================================
// cust-pick.js — har jagah customer chunne ka ek jaisa dabba: (Naam) (Mobile) (+)
//  • Naam likho: neeche 5 milte-julte customer (Hindi naam bhi)
//  • Mobile likho: number wale customer sabse pehle (5 tak)
//  • Naam se koi na mile: Mobile khaana laal; 10 ank daalte hi + aata hai -> naya customer
//  • Naam + mobile daala aur number kisi DUSRE customer ka hai: popup
//      -> "usi customer ko chuno" ya "number badlo" (ek number par do customer nahi)
//
// BJCustPick.attach({
//    input:    'custSearch',          // naam wala text box (page ka purana search box)
//    mobile:   'custMobileInput',     // (optional) page ka apna mobile box; na do to naya banega
//    ddHost:   element/id,            // (optional) suggestion list kahan dikhe
//    list:     () => allCustomers,    // customers (sync ya async)
//    onSelect: c => {...},            // customer chuna / naya bana
//    onCreated:c => {...},            // (optional) naya customer bana (page ki list me jodo)
//    onType:   () => {...},           // (optional) kuch likha gaya
//    badge:    c => '',               // (optional) suggestion me daayein (jaise Due)
//    allowNew: true
// })
// BJCustPick.mobileOf('custSearch') -> mobile box ke ank (save ke waqt kaam aata hai)
// Zaroori: db.js (addItem)
// =====================================================================
(function () {
    if (window.BJCustPick) return;
    const esc = s => String(s == null ? '' : s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
    const norm = s => String(s || '').toLowerCase().replace(/\b(ji|shri|shree|bhai|madam|sir|mr|mrs)\b/g, ' ').replace(/[^a-z0-9\u0900-\u097f ]/g, ' ').replace(/\s+/g, ' ').trim();
    const digits = s => { let d = String(s || '').replace(/\D/g, ''); if (d.length > 10 && d.startsWith('91')) d = d.slice(-10); if (d.length === 11 && d.startsWith('0')) d = d.slice(1); return d; };
    const fakeMob = d => !d || /^(\d)\1+$/.test(d) || d.length < 10;
    const byInput = {};

    function css() {
        if (document.getElementById('bjcpCss')) return;
        const s = document.createElement('style'); s.id = 'bjcpCss';
        s.textContent = `
        .bjcp-row { position:relative; display:flex; gap:6px; align-items:center; width:100%; min-width:0; flex:1 1 auto; }
        .bjcp-row > input.bjcp-name { flex:1.4 1 0 !important; min-width:0 !important; width:auto !important; margin:0 !important; }
        .bjcp-row .bjcp-mob, .bjcp-mwrap .bjcp-mob { flex:1 1 0; min-width:0 !important; width:auto !important; margin:0 !important; padding:10px !important; border:1.5px solid #cbd5e1 !important; border-radius:10px !important; background:#fff !important; font:500 .92rem 'Poppins',sans-serif; color:#0f172a; outline:none; box-sizing:border-box; }
        .bjcp-row .bjcp-mob:focus, .bjcp-mwrap .bjcp-mob:focus { border-color:#C5A059 !important; }
        .bjcp-row .bjcp-mob.bjcp-red, .bjcp-mwrap .bjcp-mob.bjcp-red { border-color:#dc2626 !important; background:#fef2f2 !important; box-shadow:0 0 0 2px rgba(220,38,38,.15); }
        .bjcp-mob.bjcp-red::placeholder { color:#dc2626; font-weight:600; }
        .bjcp-mwrap { display:flex !important; gap:6px; align-items:center; width:100%; min-width:0; }
        .bjcp-add { flex:0 0 auto; width:42px; height:42px; border:none; border-radius:10px; background:#16a34a; color:#fff; font:800 1.5rem/1 'Poppins',sans-serif; cursor:pointer; display:none; padding:0; }
        .bjcp-add:disabled { background:#94a3b8; }
        .bjcp-dd { position:absolute; left:0; right:0; top:100%; margin-top:4px; background:#fff; border:1px solid #cbd5e1; border-radius:10px; box-shadow:0 10px 24px rgba(0,0,0,.18); z-index:900; max-height:55vh; overflow-y:auto; display:none; text-align:left; }
        .bjcp-it { padding:10px 12px; border-bottom:1px solid #f1f5f9; cursor:pointer; font:500 .9rem 'Poppins',sans-serif; color:#0f172a; display:flex; justify-content:space-between; gap:8px; align-items:center; }
        .bjcp-it:last-child { border-bottom:none; }
        .bjcp-it:hover, .bjcp-it:active { background:#eff6ff; }
        .bjcp-it b { font-weight:700; } .bjcp-it small { color:#64748b; font-weight:500; white-space:nowrap; }
        .bjcp-it .bjcp-l { min-width:0; overflow:hidden; text-overflow:ellipsis; }
        .bjcp-new { color:#15803d; font-weight:700; background:#f0fdf4; }
        .bjcp-hint { padding:10px 12px; font:600 .82rem 'Poppins',sans-serif; color:#b91c1c; background:#fef2f2; }
        #bjcpPop { position:fixed; inset:0; background:rgba(0,0,0,.65); z-index:6000; display:flex; align-items:center; justify-content:center; font-family:'Poppins',sans-serif; }
        #bjcpPop .bp-box { width:92%; max-width:400px; background:#fff; border-radius:16px; padding:18px; color:#1e293b; box-sizing:border-box; }
        #bjcpPop h3 { margin:0 0 6px; font-size:1.02rem; color:#b45309; }
        #bjcpPop p { margin:0 0 12px; font-size:.86rem; color:#334155; line-height:1.45; }
        #bjcpPop button { width:100%; margin-top:8px; padding:12px; border:none; border-radius:10px; font:700 .92rem 'Poppins',sans-serif; cursor:pointer; text-align:left; }
        #bjcpPop .bp-pick { background:#eff6ff; color:#1e3a8a; border:1px solid #bfdbfe; }
        #bjcpPop .bp-pick small { display:block; font-weight:500; color:#64748b; }
        #bjcpPop .bp-fix { background:#f1f5f9; color:#334155; text-align:center; }`;
        document.head.appendChild(s);
    }

    function nameScore(n, c) {
        if (!n) return 0;
        const cn = norm(c.name), ch = norm(c.nameHi);
        const all = (cn + ' ' + ch).trim(); if (!all) return 0;
        let sc = 0;
        if (cn.startsWith(n) || ch.startsWith(n)) sc += 8;
        else if (all.includes(n)) sc += 5;
        const words = n.split(' ').filter(w => w.length >= 2);
        const cw = all.split(' ');
        words.forEach(w => { if (cw.some(x => x.startsWith(w))) sc += 2; });
        if (words.length > 1 && !words.every(w => cw.some(x => x.startsWith(w)))) sc = Math.min(sc, 2);
        return sc;
    }
    // Naam milta-julta hai? (popup tabhi jab naam alag ho)
    function nameLike(typed, c) {
        const a = norm(typed), b = norm(c.name), h = norm(c.nameHi);
        if (!a) return true;
        if (b.includes(a) || a.includes(b) || (h && (h.includes(a) || a.includes(h)))) return true;
        const fa = a.split(' ')[0], fb = b.split(' ')[0];
        return fa.length >= 3 && fb.length >= 3 && (fa.startsWith(fb) || fb.startsWith(fa));
    }

    function popup(mob, owners, typed) {
        css();
        return new Promise(resolve => {
            const old = document.getElementById('bjcpPop'); if (old) old.remove();
            const m = document.createElement('div'); m.id = 'bjcpPop';
            m.innerHTML = `<div class="bp-box"><h3>⚠️ Ye mobile dusre customer se juda hai</h3>
                <p>Mobile <b>${esc(mob)}</b> pehle se ${owners.length > 1 ? 'in customers' : 'is customer'} ke naam hai, "${esc(typed)}" ke naam nahi. Ek number par naya customer nahi banta.</p>
                ${owners.slice(0, 3).map((c, i) => `<button type="button" class="bp-pick" data-i="${i}">✔ ${esc(c.name)} ko chuno<small>${esc(c.mobile || '')}${c.city ? ' · ' + esc(c.city) : ''}</small></button>`).join('')}
                <button type="button" class="bp-fix" data-fix="1">Number badlo</button></div>`;
            const done = v => { m.remove(); resolve(v); };
            m.addEventListener('click', e => {
                const b = e.target.closest('button');
                if (!b) { if (e.target === m) done(null); return; }
                if (b.dataset.fix) return done(null);
                done(owners[+b.dataset.i] || null);
            });
            document.body.appendChild(m);
        });
    }

    function attach(o) {
        css();
        const inp = typeof o.input === 'string' ? document.getElementById(o.input) : o.input;
        if (!inp || inp.dataset.bjcp) return null;
        inp.dataset.bjcp = '1';
        // purana search band (naya dabba hi dhoondhega)
        inp.removeAttribute('oninput'); inp.removeAttribute('onkeyup'); inp.oninput = null; inp.onkeyup = null;
        (o.hide || []).forEach(id => { const el = document.getElementById(id); if (el) { el.style.setProperty('display', 'none', 'important'); el.dataset.bjcpOff = '1'; } });
        inp.classList.add('bjcp-name');
        inp.setAttribute('placeholder', 'Naam');
        inp.setAttribute('autocomplete', 'off');
        const allowNew = o.allowNew !== false;
        const ownMob = !o.mobile;

        let row, mob, add, dd;
        add = document.createElement('button'); add.type = 'button'; add.className = 'bjcp-add'; add.textContent = '+'; add.title = 'Naya customer banao';
        if (ownMob) {
            row = document.createElement('div'); row.className = 'bjcp-row';
            inp.parentNode.insertBefore(row, inp);
            row.appendChild(inp);
            mob = document.createElement('input');
            mob.type = 'tel'; mob.inputMode = 'numeric'; mob.maxLength = 14; mob.autocomplete = 'off';
            mob.className = 'bjcp-mob'; mob.placeholder = 'Mobile';
            row.appendChild(mob); row.appendChild(add);
        } else {
            mob = typeof o.mobile === 'string' ? document.getElementById(o.mobile) : o.mobile;
            mob.removeAttribute('oninput'); mob.oninput = null;
            mob.classList.add('bjcp-mob'); mob.setAttribute('autocomplete', 'off'); mob.inputMode = 'numeric';
            const w = document.createElement('span'); w.className = 'bjcp-mwrap';
            mob.parentNode.insertBefore(w, mob); w.appendChild(mob); w.appendChild(add);
            row = inp;
        }
        const mobPh = mob.getAttribute('placeholder') || 'Mobile';
        dd = document.createElement('div'); dd.className = 'bjcp-dd';
        let host = o.ddHost ? (typeof o.ddHost === 'string' ? document.getElementById(o.ddHost) : o.ddHost) : row;
        if (host === inp) host = inp.parentNode;
        if (getComputedStyle(host).position === 'static') host.style.position = 'relative';
        host.appendChild(dd);

        // page naam box chhupaye (customer chun liya) to poora dabba bhi chhupe
        if (ownMob) {
            const sync = () => { row.style.display = inp.style.display === 'none' ? 'none' : ''; if (inp.style.display === 'none') close(); };
            new MutationObserver(sync).observe(inp, { attributes: true, attributeFilter: ['style'] });
            sync();
        }

        let list = [], lastPop = '', busy = false, seq = 0;
        async function load() {
            try { const r = await (o.list ? o.list() : (typeof getAllItems === 'function' ? getAllItems('customers') : [])); list = (r || []).filter(c => c && (c.name || c.mobile)); }
            catch (e) { console.warn('cust-pick list', e); }
            return list;
        }
        function close() { dd.style.display = 'none'; }
        function reset() { if (ownMob) mob.value = ''; mob.classList.remove('bjcp-red'); mob.setAttribute('placeholder', mobPh); add.style.display = 'none'; close(); lastPop = ''; }
        function choose(c) {
            if (!c) return;
            reset();
            try { o.onSelect && o.onSelect(c); } catch (e) { console.error('cust-pick select', e); }
        }

        async function create() {
            if (busy) return;
            const name = String(inp.value || '').replace(/\s+/g, ' ').trim();
            const d = digits(mob.value);
            if (!name) { inp.focus(); return; }
            if (d.length !== 10) { mob.classList.add('bjcp-red'); mob.focus(); return; }
            await load();
            const owners = list.filter(c => digits(c.mobile) === d);
            if (owners.length) { const p = await popup(d, owners, name); if (p) choose(p); else { mob.value = ''; mob.focus(); render(); } return; }
            busy = true; add.disabled = true;
            try {
                const obj = { name, mobile: d, address: '', city: '', bcBalance: 0, tags: [], redeemedCoins: 0, joined: new Date().toISOString(), inquiries: [] };
                const id = await addItem('customers', obj);
                obj.id = id; list.push(obj);
                try { o.onCreated && o.onCreated(obj); } catch (e) { console.warn(e); }
                if (typeof window.bjSaveContact === 'function') { try { window.bjSaveContact(name, d); } catch (e) {} }
                if (typeof window.showToast === 'function') { try { showToast('Naya customer ban gaya: ' + name, 'success'); } catch (e) {} }
                choose(obj);
            } catch (e) {
                console.error('cust-pick create', e);
                if (!/Duplicate mobile/i.test(String(e && e.message))) alert('Customer save nahi hua: ' + (e && e.message || e));
            } finally { busy = false; add.disabled = false; }
        }

        async function render(fromMob) {
            const my = ++seq;
            await load(); if (my !== seq) return;
            const typed = String(inp.value || '').trim(), n = norm(typed), d = digits(mob.value);
            let mobHits = [];
            if (d.length >= 3) {
                mobHits = list.filter(c => digits(c.mobile).includes(d))
                    .sort((a, b) => (digits(b.mobile) === d) - (digits(a.mobile) === d) || digits(b.mobile).startsWith(d) - digits(a.mobile).startsWith(d) || nameScore(n, b) - nameScore(n, a));
            }
            const nameHits = n ? list.map(c => [nameScore(n, c), c]).filter(x => x[0] > 0).sort((a, b) => b[0] - a[0]).map(x => x[1]) : [];
            const seen = new Set(), res = [];
            [...mobHits, ...nameHits].forEach(c => { const k = String(c.id); if (!seen.has(k) && res.length < 5) { seen.add(k); res.push(c); } });

            const exact = d.length === 10 ? list.filter(c => digits(c.mobile) === d) : [];
            const red = !!n && n.length >= 2 && nameHits.length === 0 && d.length !== 10;
            mob.classList.toggle('bjcp-red', red || (d.length > 0 && d.length !== 10 && !mobHits.length && !!n));
            mob.setAttribute('placeholder', red ? 'Mobile daalo' : mobPh);
            const canNew = allowNew && !!n && d.length === 10 && !exact.length;
            add.style.display = canNew ? 'block' : 'none';

            let html = res.map((c, i) => `<div class="bjcp-it" data-i="${i}"><span class="bjcp-l"><b>${esc(c.name || '(naam nahi)')}</b> <small>${esc(c.mobile || 'No mobile')}</small></span>${o.badge ? (o.badge(c) || '') : ''}</div>`).join('');
            if (canNew) html += `<div class="bjcp-it bjcp-new" data-new="1"><span class="bjcp-l">+ Naya customer: <b>${esc(typed)}</b> <small>${esc(d)}</small></span></div>`;
            else if (red && allowNew) html += `<div class="bjcp-hint">"${esc(typed)}" nahi mila. Mobile daalo, phir + dabao.</div>`;
            dd.innerHTML = html;
            dd.style.display = html && (typed || d) ? 'block' : 'none';
            dd._res = res;

            // number kisi aur ka (naam alag) -> popup
            if (exact.length && n && !exact.some(c => nameLike(typed, c))) {
                const key = d + '|' + n;
                if (lastPop !== key) {
                    lastPop = key; close();
                    const p = await popup(d, exact, typed);
                    if (p) choose(p); else { mob.value = ''; lastPop = ''; mob.focus(); render(); }
                }
            }
        }

        dd.addEventListener('mousedown', e => e.preventDefault());
        dd.addEventListener('click', e => {
            const it = e.target.closest('.bjcp-it'); if (!it) return;
            if (it.dataset.new) return create();
            choose((dd._res || [])[+it.dataset.i]);
        });
        add.addEventListener('click', create);
        const typedEv = () => { try { o.onType && o.onType(); } catch (e) {} };
        inp.addEventListener('input', () => { typedEv(); render(); });
        mob.addEventListener('input', () => { typedEv(); render(true); });
        [inp, mob].forEach(el => {
            el.addEventListener('focus', () => { if (inp.value.trim() || mob.value.trim()) render(); else load(); });
            el.addEventListener('keydown', e => {
                if (e.key === 'Escape') close();
                if (e.key === 'Enter') { const r = dd._res || []; if (dd.style.display === 'block') { e.preventDefault(); if (add.style.display === 'block' && !r.length) create(); else if (r[0]) choose(r[0]); } }
            });
        });
        document.addEventListener('click', e => { if (!row.contains(e.target) && !dd.contains(e.target) && e.target !== mob && e.target !== add) close(); });

        const api = { input: inp, mobile: mob, reset, refresh: load, render };
        byInput[inp.id] = api;
        return api;
    }

    window.BJCustPick = {
        attach,
        get: id => byInput[id] || null,
        mobileOf: id => { const a = byInput[id]; return a ? digits(a.mobile.value) : ''; },
        _t: { norm, digits, nameScore, nameLike }
    };
})();
