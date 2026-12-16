/* Bottom floating tab bar (Instagram style).
   - Buttons Settings me se chune ja sakte hain (is phone/browser par save hota hai)
   - Niche wala Menu button sidebar ko RIGHT se kholta hai, upar wala header ☰ LEFT se
   Ek hi file sab pages me: <script src="bottom-nav.js" defer></script> */
(function () {
    if (window.BNAV) return;
    /* parde ke andar (embed) khula Quick: na menu patti, na Jama/Naame */
    if (/[?&]embed=1(&|$)/.test(location.search)) return;

    var CATALOG = [
        { href: 'index.html',      icon: 'fa-home',                label: 'Home' },
        { href: 'quick.html',      icon: 'fa-bolt',                label: 'Quick' },
        { href: 'sales.html',      icon: 'fa-file-invoice-dollar', label: 'Sales' },
        { href: 'orders.html',     icon: 'fa-concierge-bell',      label: 'Order' },
        { href: 'loans.html',      icon: 'fa-hand-holding-usd',    label: 'Girvi' },
        { href: 'purchases.html',  icon: 'fa-cart-arrow-down',     label: 'Purchase' },
        { href: 'repairs.html',    icon: 'fa-tools',               label: 'Repair' },
        { href: 'inventory.html',  icon: 'fa-boxes',               label: 'Stock' },
        { href: 'deposits.html',   icon: 'fa-rupee-sign',          label: 'Dues' },
        { href: 'merchants.html',  icon: 'fa-truck',               label: 'Merchant' },
        { href: 'customers.html',  icon: 'fa-users',               label: 'Customers' },
        { href: 'jangad.html',     icon: 'fa-people-arrows',       label: 'Jangad' },
        { href: 'schemes.html',    icon: 'fa-hand-holding-heart',  label: 'BC' },
        { href: 'oldgold.html',    icon: 'fa-ring',                label: 'Old Metal' },
        { href: 'stockledger.html',icon: 'fa-book',                label: 'Ledger' },
        { href: 'daybook.html',    icon: 'fa-book-open',           label: 'Daybook' },
        { href: 'cashflow.html',   icon: 'fa-wallet',              label: 'Cashbook' },
        { href: 'reports.html',    icon: 'fa-chart-line',          label: 'Reports' },
        { href: 'ratecut.html',    icon: 'fa-percentage',          label: 'Rate Cut' },
        { href: 'esalary.html',    icon: 'fa-user-tie',            label: 'Staff' },
        { href: 'kaam.html',       icon: 'fa-clipboard-list',      label: 'Kaam' },
        { href: 'settings.html',   icon: 'fa-cog',                 label: 'Settings' }
    ];
    var DEFAULT = ['index.html', 'sales.html', 'orders.html', 'loans.html'];
    var KEY = 'bj_bnav';
    var MIN = 4, MAX = 6; /* pages; +1 Menu button = 5 se 7 buttons */

    function clean(arr) {
        var seen = {}, out = [];
        (arr || []).forEach(function (h) {
            if (!seen[h] && CATALOG.some(function (c) { return c.href === h; })) { seen[h] = 1; out.push(h); }
        });
        return out.slice(0, MAX);
    }
    function get() {
        try {
            var v = clean(JSON.parse(localStorage.getItem(KEY) || 'null'));
            if (v.length >= MIN) return v;
        } catch (e) {}
        return DEFAULT.slice();
    }
    function set(arr) {
        arr = clean(arr);
        if (arr.length < MIN) return false;
        try { localStorage.setItem(KEY, JSON.stringify(arr)); } catch (e) {}
        render();
        return true;
    }
    function reset() { try { localStorage.removeItem(KEY); } catch (e) {} render(); }

    window.BNAV = { catalog: CATALOG, def: DEFAULT, min: MIN, max: MAX, get: get, set: set, reset: reset };

    var css = [
        '#bnav{position:fixed;left:50%;transform:translateX(-50%);bottom:calc(10px + env(safe-area-inset-bottom,0px));',
        'width:calc(100% - 24px);max-width:520px;height:62px;background:#fff;border-radius:34px;',
        'box-shadow:0 4px 18px rgba(0,0,0,.28);display:flex;align-items:center;justify-content:space-around;',
        'padding:0 6px;z-index:1800;transition:transform .2s,opacity .2s;}',
        '#bnav a,#bnav button{flex:1;min-width:0;display:flex;flex-direction:column;align-items:center;justify-content:center;gap:2px;',
        'height:48px;margin:0 1px;padding:0;border:none;background:none;border-radius:24px;color:#64748b;font-size:.62rem;',
        'font-weight:600;font-family:inherit;cursor:pointer;text-decoration:none;-webkit-tap-highlight-color:transparent;overflow:hidden;white-space:nowrap;}',
        '#bnav.many a,#bnav.many button{font-size:.54rem;}',
        '#bnav i{font-size:1.15rem;}',
        '#bnav a.on{background:#f1f5f9;color:#111;}',
        '#bnav a.on i{color:#d4af37;}',
        '#bnav.bn-hide{transform:translate(-50%,120%);opacity:0;pointer-events:none;}',
        'body.has-bnav{padding-bottom:90px !important;}',
        /* Page ka laal + (Add) button: chhota aur menu patti ke upar (patti ke peeche na chhupe) */
        'body.has-bnav .fab{bottom:calc(84px + env(safe-area-inset-bottom,0px)) !important;right:16px !important;width:46px !important;height:46px !important;font-size:1.2rem !important;}',
        'body.has-bnav .fab-container{bottom:calc(84px + env(safe-area-inset-bottom,0px)) !important;right:16px !important;}',
        /* Menu button se khulne par sidebar right se aata hai, bar ke upar */
        '.sidebar-drawer.from-right{left:auto !important;right:-290px;height:auto !important;',
        'bottom:calc(84px + env(safe-area-inset-bottom,0px));border-right:none !important;border-left:1px solid #222;',
        'border-radius:0 0 0 16px;transition:right .3s cubic-bezier(.4,0,.2,1) !important;}',
        '.sidebar-drawer.from-right.open{right:0;left:auto !important;}',
        /* Jama (left kona) aur Naame (right kona): menu patti ke peeche se nikalte hue tab, angoothe ki pahunch me */
        '.bjTab{position:fixed;bottom:calc(60px + env(safe-area-inset-bottom,0px));z-index:1795;border:none;cursor:pointer;',
        'height:40px;padding:0 16px 8px;border-radius:16px 16px 0 0;display:flex;align-items:center;gap:6px;color:#fff;',
        'font-family:inherit;font-weight:700;font-size:.8rem;letter-spacing:.2px;-webkit-tap-highlight-color:transparent;',
        'box-shadow:0 -3px 12px rgba(0,0,0,.18);transition:transform .22s cubic-bezier(.2,.8,.2,1),opacity .22s;}',
        '.bjTab i{font-size:.8rem;} .bjTab:active{transform:translateY(2px);}',
        '#bjIn{left:30px;background:#15803d;} #bjOut{right:30px;background:#b91c1c;}',
        '.bjTab.mh{transform:translateY(110%);opacity:0;pointer-events:none;}',
        /* right kone ke mic aur laal + ko Naame tab ke upar khiskao */
        'body.has-bjm #vhBtn{bottom:calc(112px + env(safe-area-inset-bottom,0px)) !important;}',
        'body.has-bjm.has-bnav .fab,body.has-bjm.has-bnav .fab-container{bottom:calc(112px + env(safe-area-inset-bottom,0px)) !important;}',
        'body.has-bjm.bj-fab #vhBtn{bottom:calc(166px + env(safe-area-inset-bottom,0px)) !important;}',
        '#bjSheetBg{position:fixed;inset:0;background:rgba(15,23,42,.45);z-index:100000;opacity:0;transition:opacity .2s;}',
        '#bjSheetBg.on{opacity:1;}',
        '#bjSheet{position:fixed;left:0;right:0;bottom:0;margin:0 auto;max-width:560px;background:#fff;border-radius:20px 20px 0 0;z-index:100001;',
        'padding:8px 16px calc(18px + env(safe-area-inset-bottom,0px));transform:translateY(105%);transition:transform .25s cubic-bezier(.2,.8,.2,1);font-family:inherit;}',
        '#bjSheet.on{transform:translateY(0);}',
        '#bjSheet .grab{width:38px;height:4px;border-radius:4px;background:#e2e8f0;margin:0 auto 10px;}',
        '#bjSheet .hd{display:flex;align-items:center;justify-content:space-between;margin-bottom:10px;}',
        '#bjSheet .hd b{font-size:1rem;color:#0f172a;} #bjSheet .tabs{display:flex;background:#f1f5f9;border-radius:999px;padding:3px;}',
        '#bjSheet .tabs button{border:none;background:none;padding:6px 14px;border-radius:999px;font-weight:700;font-size:.8rem;font-family:inherit;color:#64748b;cursor:pointer;}',
        '#bjSheet .tabs button.on.in{background:#fff;color:#15803d;box-shadow:0 1px 4px rgba(0,0,0,.08);}',
        '#bjSheet .tabs button.on.out{background:#fff;color:#b91c1c;box-shadow:0 1px 4px rgba(0,0,0,.08);}',
        '#bjSheet .grid{display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:8px;}',
        '#bjSheet .grid button{display:flex;flex-direction:column;align-items:center;text-align:center;gap:6px;border:1px solid #e8edf3;background:#fff;border-radius:14px;padding:12px 4px 10px;cursor:pointer;font-family:inherit;box-shadow:0 1px 2px rgba(15,23,42,.04);-webkit-tap-highlight-color:transparent;transition:transform .12s;}',
        '#bjSheet .grid button:active{background:#f8fafc;transform:scale(.98);}',
        '#bjSheet .grid i{width:38px;height:38px;border-radius:12px;display:flex;align-items:center;justify-content:center;font-size:1rem;}',
        '#bjSheet.in .grid i{color:#15803d;background:#ecfdf3;} #bjSheet.out .grid i{color:#b91c1c;background:#fef2f2;}',
        '#bjSheet .grid .t{display:block;font-weight:700;font-size:.76rem;color:#0f172a;}',
        '#bjSheet .grid .s{display:block;font-size:.62rem;color:#64748b;line-height:1.2;}',
        '@media print{.bjTab,#bjSheet,#bjSheetBg{display:none !important;}}',
        '@media print{#bnav{display:none !important;}body.has-bnav{padding-bottom:0 !important;}}'
    ].join('');
    var st = document.createElement('style');
    st.textContent = css;
    document.head.appendChild(st);

    var page = (location.pathname.split('/').pop() || 'index.html').toLowerCase();
    var bar = document.createElement('nav');
    bar.id = 'bnav';

    function render() {
        var list = get(), html = '';
        list.forEach(function (h) {
            var t = CATALOG.filter(function (c) { return c.href === h; })[0];
            html += '<a href="' + t.href + '"' + (page === t.href ? ' class="on"' : '') +
                    '><i class="fas ' + t.icon + '"></i>' + t.label + '</a>';
        });
        html += '<button type="button" id="bnavMenu" aria-label="Menu"><i class="fas fa-bars"></i>Menu</button>';
        bar.innerHTML = html;
        bar.className = (list.length + 1 > 5 ? 'many' : '') + (bar.classList.contains('bn-hide') ? ' bn-hide' : '');
        bar.id = 'bnav';
    }

    /* toggleSidebar: header ☰ (bina argument) = left, bar ka Menu = right */
    function wrap() {
        var o = window.toggleSidebar;
        if (typeof o !== 'function' || o.__bn) return;
        var w = function (fromRight) {
            var sb = document.getElementById('app-sidebar');
            if (sb && !sb.classList.contains('open')) sb.classList.toggle('from-right', fromRight === true);
            return o.apply(this, arguments);
        };
        w.__bn = true;
        window.toggleSidebar = w;
    }

    function ready() {
        render();
        document.body.appendChild(bar);
        document.body.classList.add('has-bnav');
        wrap();
        bar.addEventListener('click', function (e) {
            var b = e.target.closest ? e.target.closest('#bnavMenu') : null;
            if (b && typeof window.toggleSidebar === 'function') window.toggleSidebar(true);
        });
        var typing = /^(INPUT|TEXTAREA|SELECT)$/;
        document.addEventListener('focusin', function (e) {
            if (typing.test(e.target.tagName)) bar.classList.add('bn-hide');
        });
        document.addEventListener('focusout', function () {
            setTimeout(function () {
                if (!document.activeElement || !typing.test(document.activeElement.tagName)) bar.classList.remove('bn-hide');
            }, 100);
        });
    }
    /* ---------- Jama | Naame: har page par ---------- */
    var MONEY = {
        IN: [
            { id: 'customer_in', icon: 'fa-user-check', t: 'Customer', s: 'Udhari, advance' },
            { id: 'merchant_in', icon: 'fa-truck', t: 'Vyapari', s: 'Vyapari se aaya' },
            { id: 'girvi_jama', icon: 'fa-ring', t: 'Girvi jama', s: 'Byaaj / muddal' },
            { id: 'bank_withdraw', icon: 'fa-university', t: 'Bank se nikala', s: 'Galle me aaya' },
            { id: 'other_in', icon: 'fa-coins', t: 'Other aamdani', s: 'Dukaan ki kamai' },
            { id: 'others_in', icon: 'fa-pen', t: 'Kuch aur', s: 'Amanat, narration' }
        ],
        OUT: [
            { id: 'expense_out', icon: 'fa-receipt', t: 'Kharcha', s: 'Dukaan ka kharcha' },
            { id: 'merchant_out', icon: 'fa-truck', t: 'Vyapari', s: 'Vyapari ko diya' },
            { id: 'employee_out', icon: 'fa-user-tie', t: 'Staff / salary', s: 'Karmchari' },
            { id: 'customer_out', icon: 'fa-hand-holding-usd', t: 'Customer', s: 'Udhari / wapas' },
            { id: 'bank_deposit', icon: 'fa-piggy-bank', t: 'Bank me jama', s: 'Galle se bank' },
            { id: 'others_out', icon: 'fa-pen', t: 'Kuch aur', s: 'Amanat wapas, narration' }
        ]
    };
    var NO_MONEY = { 'login.html': 1, 'shop.html': 1, 'invoice.html': 1 };
    var pill, sheet, sheetBg, curDir = 'IN';

    function goMoney(dir, rid) {
        closeSheet();
        if (page === 'quick.html' && typeof window.openUniversalModal === 'function') {
            window.openUniversalModal(dir, rid, true);
        } else {
            openMoneyFrame(dir, rid); /* page wahi rahe (adhoora bill na hate), form upar parde me */
        }
    }
    /* Parda: page khulte hi chhupa form peeche taiyaar (warm). Dabate hi sirf dikhana. */
    var frameWrap = null, frameEl = null, frameWarm = false, frameTimer = 0, pending = null;
    function moneyToast(msg, type) {
        var t = document.getElementById('bjMoneyToast');
        if (!t) { t = document.createElement('div'); t.id = 'bjMoneyToast'; document.body.appendChild(t); }
        t.textContent = msg;
        t.style.cssText = 'position:fixed;left:50%;bottom:calc(120px + env(safe-area-inset-bottom,0px));transform:translateX(-50%);z-index:100003;' +
            'max-width:86%;padding:11px 16px;border-radius:12px;font:600 .85rem Poppins,sans-serif;color:#fff;box-shadow:0 6px 20px rgba(0,0,0,.25);' +
            'background:' + (type === 'error' ? '#b91c1c' : '#0f766e') + ';transition:opacity .3s;opacity:1;text-align:center;';
        clearTimeout(t._h); t._h = setTimeout(function () { t.style.opacity = '0'; }, 3500);
    }
    function loader(on, html) {
        var l = document.getElementById('bjMfLoad');
        if (!on) { if (l) l.style.display = 'none'; return; }
        if (!l) {
            l = document.createElement('div'); l.id = 'bjMfLoad';
            l.style.cssText = 'position:absolute;left:50%;top:45%;transform:translate(-50%,-50%);background:#fff;border-radius:14px;padding:14px 18px;' +
                'font:600 .9rem Poppins,sans-serif;color:#334155;box-shadow:0 8px 24px rgba(0,0,0,.2);display:flex;align-items:center;gap:10px;z-index:2;';
            frameWrap.appendChild(l);
        }
        l.innerHTML = html || '<i class="fas fa-circle-notch fa-spin" style="color:#0f766e;"></i> Form khul raha hai…';
        l.style.display = 'flex';
    }
    function buildFrame() {
        if (frameWrap) return;
        frameWrap = document.createElement('div');
        frameWrap.id = 'bjMoneyFrame';
        frameWrap.style.cssText = 'position:fixed;inset:0;z-index:100002;background:rgba(15,23,42,.45);display:none;';
        frameEl = document.createElement('iframe');
        frameEl.src = 'quick.html?embed=1';
        frameEl.setAttribute('title', 'Jama Naame form');
        frameEl.setAttribute('allowtransparency', 'true');
        frameEl.style.cssText = 'position:absolute;inset:0;width:100%;height:100%;border:0;background:transparent;opacity:0;transition:opacity .12s;';
        frameWrap.appendChild(frameEl);
        document.body.appendChild(frameWrap);
        frameWarm = false;
    }
    function hideFrame() {
        clearTimeout(frameTimer); pending = null;
        if (!frameWrap) return;
        frameWrap.style.display = 'none';
        frameEl.style.opacity = '0';
        loader(false);
        document.documentElement.style.overflow = '';
    }
    function sendOpen() {
        if (!pending || !frameWarm) return;
        try { frameEl.contentWindow.postMessage({ bjOpen: pending }, (/^https?:/.test(location.origin) ? location.origin : '*')); } catch (e) {}
    }
    function openMoneyFrame(dir, rid) {
        buildFrame();
        pending = { dir: dir, r: rid };
        frameWrap.style.display = 'block';
        frameWrap.style.background = 'rgba(15,23,42,.45)';
        frameEl.style.opacity = '0';
        document.documentElement.style.overflow = 'hidden';
        if (frameWarm) sendOpen(); else loader(true);
        clearTimeout(frameTimer);
        frameTimer = setTimeout(function () {
            loader(true, 'Form nahi khula. <a href="quick.html?money=' + encodeURIComponent(dir) + '&r=' + encodeURIComponent(rid) + '" style="color:#0f766e;">Quick page par kholo</a>' +
                ' <button type="button" style="margin-left:8px;border:1px solid #cbd5e1;background:#fff;border-radius:8px;padding:4px 10px;cursor:pointer;">Band</button>');
            var bt = document.querySelector('#bjMfLoad button'); if (bt) bt.onclick = hideFrame;
        }, 25000);
    }
    window.addEventListener('message', function (e) {
        if (!frameEl || e.source !== frameEl.contentWindow) return;
        var d = e.data || {};
        if (d.bjMoney === 'warm') { frameWarm = true; sendOpen(); }
        else if (d.bjMoney === 'fail') {
            /* data load nahi hua: agli baar naya parda bane */
            var had = !!pending; hideFrame(); if (frameWrap) { frameWrap.remove(); frameWrap = null; frameEl = null; frameWarm = false; }
            if (had) moneyToast('Form nahi khul paya. Internet dekho, ya Quick page se try karo.', 'error');
        }
        else if (d.bjMoney === 'loading') { if (pending) loader(true); }
        else if (d.bjMoney === 'ready') {
            clearTimeout(frameTimer); loader(false);
            frameWrap.style.background = 'transparent';
            frameEl.style.opacity = '1';
        } else if (d.bjMoney === 'close') {
            hideFrame();
        } else if (d.bjMoney === 'toast' && d.msg) {
            moneyToast(String(d.msg), d.type);
        }
    });
    /* page khulne ke thodi der baad peeche taiyaar karo (page ka apna kaam pehle) */
    function prewarm() { if (page !== 'quick.html' && !NO_MONEY[page] && !frameWrap) buildFrame(); }
    function drawSheet() {
        var list = MONEY[curDir], h = '';
        list.forEach(function (r) {
            h += '<button type="button" data-r="' + r.id + '"><i class="fas ' + r.icon + '"></i><span class="t">' + r.t + '</span><span class="s">' + r.s + '</span></button>';
        });
        sheet.className = (curDir === 'IN' ? 'in' : 'out') + (sheet.classList.contains('on') ? ' on' : '');
        sheet.querySelector('.grid').innerHTML = h;
        sheet.querySelector('.hd b').textContent = curDir === 'IN' ? 'Paisa aaya (Jama)' : 'Paisa gaya (Naame)';
        var tb = sheet.querySelectorAll('.tabs button');
        tb[0].className = 'in' + (curDir === 'IN' ? ' on' : '');
        tb[1].className = 'out' + (curDir === 'OUT' ? ' on' : '');
    }
    function openSheet(dir) {
        curDir = dir; drawSheet();
        sheetBg.style.display = 'block';
        requestAnimationFrame(function () { sheetBg.classList.add('on'); sheet.classList.add('on'); });
    }
    function closeSheet() {
        if (!sheet || !sheet.classList.contains('on')) return;
        sheet.classList.remove('on'); sheetBg.classList.remove('on');
        setTimeout(function () { if (!sheet.classList.contains('on')) sheetBg.style.display = 'none'; }, 220);
    }
    function moneyReady() {
        if (NO_MONEY[page] || document.getElementById('bjIn')) return;
        var tIn = document.createElement('button'), tOut = document.createElement('button');
        tIn.type = tOut.type = 'button';
        tIn.id = 'bjIn'; tOut.id = 'bjOut'; tIn.className = tOut.className = 'bjTab';
        tIn.setAttribute('aria-label', 'Paisa aaya (Jama)'); tOut.setAttribute('aria-label', 'Paisa gaya (Naame)');
        tIn.innerHTML = '<i class="fas fa-arrow-down"></i>Jama';
        tOut.innerHTML = 'Naame<i class="fas fa-arrow-up"></i>';
        pill = { classList: { add: function (c) { tIn.classList.add(c); tOut.classList.add(c); }, remove: function (c) { tIn.classList.remove(c); tOut.classList.remove(c); } } };
        sheetBg = document.createElement('div'); sheetBg.id = 'bjSheetBg'; sheetBg.style.display = 'none';
        sheet = document.createElement('div'); sheet.id = 'bjSheet';
        sheet.innerHTML = '<div class="grab"></div><div class="hd"><b></b><div class="tabs"><button type="button" data-d="IN">Jama</button><button type="button" data-d="OUT">Naame</button></div></div><div class="grid"></div>';
        document.body.appendChild(tIn); document.body.appendChild(tOut); document.body.appendChild(sheetBg); document.body.appendChild(sheet);
        document.body.classList.add('has-bjm');
        if (document.querySelector('.fab,.fab-container')) document.body.classList.add('bj-fab');
        /* menu patti chhupe to tab bhi chhupein (dono saath) */
        var syncBar = function () { var hid = bar.classList.contains('bn-hide'); tIn.classList.toggle('mh', hid); tOut.classList.toggle('mh', hid); };
        try { new MutationObserver(syncBar).observe(bar, { attributes: true, attributeFilter: ['class'] }); } catch (e) {}
        syncBar();
        tIn.addEventListener('click', function () { openSheet('IN'); });
        tOut.addEventListener('click', function () { openSheet('OUT'); });
        sheetBg.addEventListener('click', closeSheet);
        sheet.addEventListener('click', function (e) {
            var b = e.target.closest('button'); if (!b) return;
            if (b.hasAttribute('data-d')) { curDir = b.getAttribute('data-d'); drawSheet(); return; }
            if (b.hasAttribute('data-r')) goMoney(curDir, b.getAttribute('data-r'));
        });
        document.addEventListener('keydown', function (e) { if (e.key === 'Escape') closeSheet(); });
        /* niche scroll = chhupao, upar = dikhao; likhte waqt chhupa */
        var lastY = window.scrollY || 0, typingNow = false;
        window.addEventListener('scroll', function () {
            var y = window.scrollY || 0;
            if (!typingNow) {
                if (y > lastY + 8 && y > 120) pill.classList.add('mh');
                else if (y < lastY - 8 || y < 120) pill.classList.remove('mh');
            }
            lastY = y;
        }, { passive: true });
        var typing = /^(INPUT|TEXTAREA|SELECT)$/;
        document.addEventListener('focusin', function (e) { if (typing.test(e.target.tagName)) { typingNow = true; pill.classList.add('mh'); } });
        document.addEventListener('focusout', function () {
            setTimeout(function () { if (!document.activeElement || !typing.test(document.activeElement.tagName)) { typingNow = false; pill.classList.remove('mh'); } }, 100);
        });
    }
    window.BJMoney = { open: function (d) { if (sheet) openSheet(d === 'OUT' ? 'OUT' : 'IN'); }, close: function () { closeSheet(); } };

    function later() { setTimeout(function () { if (window.requestIdleCallback) window.requestIdleCallback(prewarm, { timeout: 3000 }); else prewarm(); }, 2500); }
    if (document.body) { ready(); moneyReady(); later(); } else document.addEventListener('DOMContentLoaded', function () { ready(); moneyReady(); later(); });
})();
