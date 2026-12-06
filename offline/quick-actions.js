// =====================================================================
// quick-actions.js — Neeche ka ＋ : saare kaam ek jagah (group me), Vyapar jaisi sheet
// Tap -> wahi purana form/page. Kaam ka tareeka nahi badalta.
// =====================================================================
(function () {
    if (window.__bjQA) return; window.__bjQA = true;
    const U = (dir, reason) => () => { if (typeof window.openUniversalModal === 'function') window.openUniversalModal(dir, reason || null); else location.href = 'quick.html'; };
    const G = (href) => () => { location.href = href; };
    const GROUPS = [
        { t: 'Paisa', items: [
            { ic: 'fa-arrow-down', c: '#15803d', t: 'Paisa Aaya', s: 'Jama', go: U('IN') },
            { ic: 'fa-arrow-up', c: '#b91c1c', t: 'Paisa Diya', s: 'Nama', go: U('OUT') },
            { ic: 'fa-receipt', c: '#b45309', t: 'Kharcha', s: 'Dukaan', go: U('OUT', 'expense_out') },
            { ic: 'fa-user-check', c: '#0f766e', t: 'Udhaar Aaya', s: 'Customer', go: U('IN', 'customer_in') }
        ] },
        { t: 'Bikri', items: [
            { ic: 'fa-file-invoice', c: '#7c3aed', t: 'Naya Bill', s: 'Sale', go: G('sales.html') },
            { ic: 'fa-concierge-bell', c: '#7c3aed', t: 'Order', s: 'Naya', go: G('orders.html#bjnew') },
            { ic: 'fa-tools', c: '#7c3aed', t: 'Repair', s: 'Naya', go: G('repairs.html#bjnew') },
            { ic: 'fa-hand-holding-heart', c: '#7c3aed', t: 'BC Kist', s: 'Scheme', go: G('schemes.html') }
        ] },
        { t: 'Khareed', items: [
            { ic: 'fa-cart-arrow-down', c: '#1d4ed8', t: 'Purchase', s: 'Maal aaya', go: G('purchases.html') },
            { ic: 'fa-recycle', c: '#1d4ed8', t: 'Purana Sona', s: 'Liya', go: G('oldgold.html') },
            { ic: 'fa-scale-balanced', c: '#1d4ed8', t: 'Rate Cut', s: 'Fine', go: G('ratecut.html') },
            { ic: 'fa-truck', c: '#1d4ed8', t: 'Vyapari', s: 'Payment', go: U('OUT', 'merchant_out') }
        ] },
        { t: 'Girvi / Karigar', items: [
            { ic: 'fa-coins', c: '#a16207', t: 'Girvi', s: 'Loan', go: G('loans.html') },
            { ic: 'fa-people-arrows', c: '#a16207', t: 'Jangad', s: 'Naya', go: G('jangad.html#bjnew') },
            { ic: 'fa-user-gear', c: '#a16207', t: 'Karigar', s: 'Khata', go: G('merchants.html') },
            { ic: 'fa-boxes-stacked', c: '#a16207', t: 'Stock', s: 'Maal', go: G('inventory.html') }
        ] }
    ];
    const ALL = [].concat(...GROUPS.map(g => g.items));

    function inject() {
        const st = document.createElement('style');
        st.textContent = `
        #qaShade { position:fixed; inset:0; background:rgba(15,23,42,.45); z-index:3000; opacity:0; pointer-events:none; transition:opacity .2s; }
        #qaShade.show { opacity:1; pointer-events:auto; }
        #qaSheet { position:fixed; left:0; right:0; bottom:0; z-index:3001; background:#fff; border-radius:22px 22px 0 0; max-height:88vh; overflow-y:auto; -webkit-overflow-scrolling:touch;
            padding:10px 16px calc(18px + env(safe-area-inset-bottom)); transform:translateY(105%); transition:transform .25s cubic-bezier(.2,.8,.2,1);
            font-family:'Poppins',sans-serif; max-width:640px; margin:0 auto; box-shadow:0 -10px 30px rgba(0,0,0,.2); }
        #qaSheet.show { transform:none; }
        #qaSheet .grab { width:40px; height:4px; border-radius:4px; background:#e2e8f0; margin:2px auto 10px; }
        #qaSheet .head { display:flex; justify-content:space-between; align-items:center; position:sticky; top:-10px; background:#fff; padding:6px 0 8px; z-index:1; }
        #qaSheet .head b { font-size:1.05rem; color:#0f172a; }
        #qaSheet .x { border:none; background:#f1f5f9; width:34px; height:34px; border-radius:50%; font-size:1.05rem; cursor:pointer; color:#334155; }
        #qaSheet h4 { margin:14px 2px 8px; font-size:.78rem; letter-spacing:.06em; text-transform:uppercase; color:#64748b; font-weight:700; }
        #qaSheet .grid { display:grid; grid-template-columns:repeat(4, 1fr); gap:6px; }
        #qaSheet .it { border:none; background:none; padding:8px 2px 6px; border-radius:14px; cursor:pointer; display:flex; flex-direction:column; align-items:center; gap:6px; font-family:inherit; -webkit-tap-highlight-color:transparent; }
        #qaSheet .it:active { background:#f8fafc; transform:scale(.96); }
        #qaSheet .ic { width:50px; height:50px; border-radius:15px; display:flex; align-items:center; justify-content:center; font-size:1.25rem; }
        #qaSheet .t { font-size:.76rem; font-weight:600; color:#0f172a; line-height:1.15; text-align:center; }
        #qaSheet .s { font-size:.64rem; color:#94a3b8; margin-top:-4px; }
        #qaSheet hr { border:none; border-top:1px solid #f1f5f9; margin:12px 0 0; }
        @media print { #qaSheet, #qaShade { display:none !important; } }`;
        document.head.appendChild(st);
        const shade = document.createElement('div'); shade.id = 'qaShade'; shade.onclick = () => close();
        const sh = document.createElement('div'); sh.id = 'qaSheet';
        let n = 0;
        sh.innerHTML = `<div class="grab"></div><div class="head"><b>Kya karna hai?</b><button class="x" type="button" aria-label="Band" onclick="bjQAClose()">✕</button></div>` +
            GROUPS.map((g, gi) => `${gi ? '<hr>' : ''}<h4>${g.t}</h4><div class="grid">` + g.items.map(i =>
                `<button class="it" type="button" onclick="bjQAGo(${n++})"><span class="ic" style="background:${i.c}14; color:${i.c};"><i class="fas ${i.ic}"></i></span><span class="t">${i.t}</span><span class="s">${i.s}</span></button>`
            ).join('') + '</div>').join('');
        document.body.appendChild(shade); document.body.appendChild(sh);
    }
    function open() {
        if (!document.getElementById('qaSheet')) inject();
        requestAnimationFrame(() => { document.getElementById('qaShade').classList.add('show'); document.getElementById('qaSheet').classList.add('show'); });
        try { history.pushState({ qa: 1 }, ''); } catch (e) {}
    }
    function close(fromBack) {
        const s = document.getElementById('qaSheet'); if (!s) return;
        s.classList.remove('show'); document.getElementById('qaShade').classList.remove('show');
        if (fromBack !== true) { try { if (history.state && history.state.qa) history.back(); } catch (e) {} }
    }
    window.addEventListener('popstate', () => { const s = document.getElementById('qaSheet'); if (s && s.classList.contains('show')) close(true); });
    window.bjQAOpen = open;
    window.bjQAClose = close;
    window.bjQAGo = i => { const it = ALL[i]; close(); setTimeout(() => it.go(), 180); };
})();
