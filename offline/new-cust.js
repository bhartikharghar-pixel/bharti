// =====================================================================
// new-cust.js — naam list me na mile to bina poochhe naya customer NAHI banta.
// Pehle milte-julte purane customer dikhte hain; nahi to naam + mobile ka dabba aur "Save karo".
// Nakli 0000000000 number kabhi nahi daalta (mobile na pata ho to khaali).
// window.bjAskCustomer(name, customersList, mobile?) -> Promise<customer | null>  (null = user ne roka)
// Zaroori: db.js (addItem)
// =====================================================================
(function () {
    if (window.bjAskCustomer) return;
    const esc = s => String(s == null ? '' : s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
    const norm = s => String(s || '').toLowerCase().replace(/\b(ji|shri|shree|bhai|madam|sir)\b/g, ' ').replace(/[^a-z0-9ऀ-ॿ ]/g, ' ').replace(/\s+/g, ' ').trim();
    const digits = s => { let d = String(s || '').replace(/\D/g, ''); if (d.length > 10 && d.startsWith('91')) d = d.slice(-10); if (d.length === 11 && d.startsWith('0')) d = d.slice(1); return d; };
    const fakeMob = m => !m || /^(\d)\1+$/.test(digits(m));

    function css() {
        if (document.getElementById('ncCss')) return;
        const s = document.createElement('style'); s.id = 'ncCss';
        s.textContent = `
        #ncModal { position:fixed; inset:0; background:rgba(0,0,0,.7); z-index:3600; display:flex; align-items:center; justify-content:center; font-family:'Poppins',sans-serif; }
        #ncModal * { box-sizing:border-box; }
        #ncModal .nc-box { width:94%; max-width:440px; max-height:92vh; overflow-y:auto; background:#fff; border-radius:16px; padding:16px; color:#1e293b; position:relative; }
        #ncModal h3 { margin:0 0 4px; font-size:1.05rem; color:#0f172a; }
        #ncModal .nc-sub { font-size:.8rem; color:#64748b; margin-bottom:10px; }
        #ncModal .nc-x { position:absolute; right:10px; top:6px; border:none; background:none; font-size:1.7rem; color:#64748b; cursor:pointer; }
        #ncModal .nc-hd { font-size:.72rem; font-weight:800; color:#64748b; text-transform:uppercase; margin:10px 0 6px; }
        #ncModal .nc-hit { display:flex; justify-content:space-between; gap:8px; width:100%; text-align:left; border:1px solid #e2e8f0; background:#f8fafc; border-radius:10px; padding:10px; margin-bottom:6px; font:600 .9rem 'Poppins',sans-serif; cursor:pointer; color:#0f172a; }
        #ncModal .nc-hit small { color:#64748b; font-weight:500; white-space:nowrap; }
        #ncModal label { display:block; font-size:.72rem; font-weight:700; color:#64748b; margin:8px 0 3px; }
        #ncModal input { width:100%; min-width:0; padding:11px; border:1px solid #cbd5e1; border-radius:10px; font:500 .95rem 'Poppins',sans-serif; }
        #ncModal .nc-warn { background:#fffbeb; border:1px solid #fde68a; color:#92400e; border-radius:10px; padding:9px; font-size:.82rem; margin-top:8px; }
        #ncModal .nc-save { width:100%; margin-top:12px; padding:13px; border:none; border-radius:10px; background:#16a34a; color:#fff; font:800 1rem 'Poppins',sans-serif; cursor:pointer; }
        #ncModal .nc-save:disabled { background:#94a3b8; }
        #ncModal .nc-cancel { width:100%; margin-top:6px; padding:10px; border:none; background:none; color:#64748b; font:600 .9rem 'Poppins',sans-serif; cursor:pointer; }`;
        document.head.appendChild(s);
    }

    function similar(name, list) {
        const n = norm(name); if (!n) return [];
        const words = n.split(' ').filter(w => w.length >= 2);
        const scored = [];
        (list || []).forEach(c => {
            if (!c || !c.name) return;
            const cn = norm(c.name) + ' ' + norm(c.nameHi);
            let sc = 0;
            if (cn.includes(n)) sc += 5;
            words.forEach(w => { if (cn.split(' ').some(x => x.startsWith(w) || w.startsWith(x.slice(0, 3)) && x.length >= 3)) sc += 2; });
            if (sc > 0) scored.push([sc, c]);
        });
        return scored.sort((a, b) => b[0] - a[0]).slice(0, 6).map(x => x[1]);
    }

    window.bjAskCustomer = function (name, customers, mobile) {
        css();
        return new Promise(resolve => {
            const list = (customers || []).filter(c => c && c.name);
            const old = document.getElementById('ncModal'); if (old) old.remove();
            const m = document.createElement('div'); m.id = 'ncModal';
            const hits = similar(name, list);
            const done = v => { m.remove(); resolve(v); };
            m.innerHTML = `<div class="nc-box"><button type="button" class="nc-x" data-a="x">&times;</button>
                <h3>👤 "${esc(name || mobile || '')}" list me nahi mila</h3>
                <div class="nc-sub">Purana customer ho to neeche se chuno, warna naya banao.</div>
                ${hits.length ? `<div class="nc-hd">Kya inme se koi hai?</div>` + hits.map((c, i) => `<button type="button" class="nc-hit" data-i="${i}"><span>${esc(c.name)}</span><small>${fakeMob(c.mobile) ? 'number nahi' : esc(c.mobile)}</small></button>`).join('') : ''}
                <div class="nc-hd">➕ Naya customer</div>
                <label>Naam</label><input id="ncName" value="${esc(name || '')}" autocomplete="off">
                <label>Mobile (10 ank — na pata ho to khaali chhodo)</label><input id="ncMob" inputmode="numeric" maxlength="14" value="${esc(digits(mobile))}" autocomplete="off" placeholder="jaise 9876543210">
                <div id="ncWarn"></div>
                <button type="button" class="nc-save" id="ncSave">✅ Save karo</button>
                <button type="button" class="nc-cancel" data-a="x">Rehne do</button></div>`;
            document.body.appendChild(m);
            const $n = m.querySelector('#ncName'), $m = m.querySelector('#ncMob'), $w = m.querySelector('#ncWarn'), $s = m.querySelector('#ncSave');
            const check = () => {
                const d = digits($m.value);
                $w.innerHTML = '';
                $s.disabled = !$n.value.trim() || (d.length > 0 && d.length !== 10);
                if (d.length > 0 && d.length !== 10) { $w.innerHTML = '<div class="nc-warn">Mobile 10 ank ka hona chahiye (ya khaali chhodo).</div>'; return null; }
                if (d.length === 10 && !fakeMob(d)) {
                    const same = list.find(c => digits(c.mobile) === d);
                    if (same) { $w.innerHTML = `<div class="nc-warn">Ye number pehle se <b>${esc(same.name)}</b> ka hai. <button type="button" class="nc-hit" data-same="1" style="margin-top:6px;">Wahi chuno: ${esc(same.name)}</button></div>`; return same; }
                }
                return null;
            };
            $n.oninput = check; $m.oninput = check; check();
            m.onclick = e => {
                const t = e.target.closest('button'); if (!t) { if (e.target === m) done(null); return; }
                if (t.dataset.a === 'x') return done(null);
                if (t.dataset.i !== undefined) return done(hits[+t.dataset.i]);
                if (t.dataset.same) return done(check());
            };
            $s.onclick = async () => {
                const nm = $n.value.trim(), d = digits($m.value);
                if (!nm) return;
                if (d.length && d.length !== 10) return check();
                const same = check(); if (same) return; // pehle wahi chuno wala dikha diya
                $s.disabled = true; $s.innerText = 'Save ho raha hai...';
                try {
                    const obj = { name: nm, mobile: d.length === 10 ? d : '', city: '', bcBalance: 0, tags: [], redeemedCoins: 0, joined: new Date().toISOString(), inquiries: [] };
                    const id = await addItem('customers', obj);
                    obj.id = id;
                    if (Array.isArray(customers)) customers.push(obj);
                    done(obj);
                } catch (e) {
                    $s.disabled = false; $s.innerText = '✅ Save karo';
                    $w.innerHTML = `<div class="nc-warn">Save nahi hua: ${esc(e.message || e)}</div>`;
                }
            };
            setTimeout(() => { try { (name ? $m : $n).focus(); } catch (e) {} }, 100);
        });
    };
    window.bjIsFakeMobile = fakeMob;
})();
