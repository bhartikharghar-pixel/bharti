/**
 * Sidebar me "Kaam & Yaad" ka button + laal ginti (aaj + late kaam).
 * Har page par chalta hai. Data 5 minute tak yaad rakhta hai (baar-baar Firebase se na mangwaye).
 */
(function () {
    if (window.BJ_SALESMAN) return; // salesman ke liye nahi
    const KEY = 'bj_kaam_cnt_v1', TTL = 5 * 60 * 1000;
    const pad = n => String(n).padStart(2, '0');
    const todayS = () => { const d = new Date(); return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`; };

    function link() {
        const ul = document.querySelector('.sidebar-menu');
        if (!ul) return null;
        let a = ul.querySelector('a[href^="kaam.html"]');
        if (!a) {
            const li = document.createElement('li');
            li.innerHTML = '<a href="kaam.html"><i class="fas fa-clipboard-list"></i> Kaam &amp; Yaad</a>';
            const cu = ul.querySelector('a[href^="customers.html"]');
            if (cu && cu.closest('li')) cu.closest('li').after(li); else ul.appendChild(li);
            a = li.querySelector('a');
        }
        return a;
    }
    function show(n) {
        const a = link(); if (!a) return;
        let b = a.querySelector('.kaam-badge');
        if (n > 0) {
            if (!b) { b = document.createElement('span'); b.className = 'kaam-badge'; b.style.cssText = 'margin-left:auto; background:#d32f2f; color:#fff; border-radius:12px; padding:1px 9px; font-size:0.78rem; font-weight:700;'; a.appendChild(b); }
            b.textContent = n;
        } else if (b) b.remove();
    }
    function countFrom(custs, shop) {
        const t = todayS(); let n = 0;
        (custs || []).forEach(c => (c.inquiries || []).forEach(q => {
            if (q.status === 'Done') return;
            const d = q.dueDate || ((q.reason === 'Kaam (Yaad)' || (q.occasion && q.occasion !== 'None')) ? (q.date || '') : '');
            if (d && d <= t) n++;
        }));
        (shop || []).forEach(k => { if (k.status !== 'Done' && k.dueDate && k.dueDate <= t) n++; });
        return n;
    }
    // Android app: baaki kaam ki list phone ko do - roz 11 / 5 baje notification isi se banta hai
    function sendToApp(list) {
        try {
            if (!(window.AndroidInterface && AndroidInterface.setKaamReminders)) return;
            AndroidInterface.setKaamReminders(JSON.stringify((list || []).slice(0, 200)));
        } catch (e) { console.warn('[kaam-badge] app', e); }
    }
    function listFrom(custs, shop) {
        const out = [];
        (custs || []).forEach(c => (c.inquiries || []).forEach(q => {
            if (q.status === 'Done') return;
            const d = q.dueDate || ((q.reason === 'Kaam (Yaad)' || (q.occasion && q.occasion !== 'None')) ? (q.date || '') : '');
            if (d) out.push({ n: c.name || '', t: q.item || q.task || '', d });
        }));
        (shop || []).forEach(k => { if (k.status !== 'Done' && k.dueDate) out.push({ n: k.party || 'Dukaan', t: k.title || '', d: k.dueDate }); });
        return out;
    }
    // kaam.html se: pehle se bani list se ginti
    window.bjKaamBadgeRefresh = function (all) {
        const t = todayS();
        sendToApp((all || []).filter(x => x.status !== 'Done' && x.due).map(x => ({ n: x.name, t: x.title, d: x.due })));
        const n = (all || []).filter(x => x.status !== 'Done' && x.due && x.due <= t).length;
        try { sessionStorage.setItem(KEY, JSON.stringify({ n, at: Date.now(), day: t })); } catch (e) {}
        show(n);
    };
    function cached() { try { return JSON.parse(sessionStorage.getItem(KEY) || 'null'); } catch (e) { return null; } }
    function early() { const c = cached(); if (c && c.day === todayS()) show(c.n); else link(); }
    async function run() {
        const c = cached();
        if (c && c.day === todayS() && Date.now() - c.at < TTL) { show(c.n); return; }
        if (typeof getAllItems !== 'function') return;
        try {
            const [cu, sh] = await Promise.all([getAllItems('customers'), getAllItems('kaam').catch(() => [])]);
            const n = countFrom(cu, sh);
            sendToApp(listFrom(cu, sh));
            try { sessionStorage.setItem(KEY, JSON.stringify({ n, at: Date.now(), day: todayS() })); } catch (e) {}
            show(n);
        } catch (e) { console.warn('[kaam-badge]', e); }
    }
    const go = () => { early(); setTimeout(run, 1500); }; // button turant, ginti thodi der baad (page ka apna data pehle)
    if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', go); else go();
})();
