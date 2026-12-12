/* Bottom floating tab bar (Instagram style) + right-side sidebar.
   Ek hi file sab pages me lagti hai: <script src="bottom-nav.js" defer></script> */
(function () {
    if (document.getElementById('bnav')) return;

    var TABS = [
        { href: 'index.html',  icon: 'fa-home',                label: 'Home' },
        { href: 'sales.html',  icon: 'fa-file-invoice-dollar', label: 'Sales' },
        { href: 'orders.html', icon: 'fa-concierge-bell',      label: 'Order' },
        { href: 'loans.html',  icon: 'fa-hand-holding-usd',    label: 'Girvi' }
    ];

    var css = [
        '#bnav{position:fixed;left:50%;transform:translateX(-50%);bottom:calc(10px + env(safe-area-inset-bottom,0px));',
        'width:calc(100% - 24px);max-width:460px;height:62px;background:#fff;border-radius:34px;',
        'box-shadow:0 4px 18px rgba(0,0,0,.28);display:flex;align-items:center;justify-content:space-around;',
        'padding:0 8px;z-index:1800;transition:transform .2s,opacity .2s;}',
        '#bnav a,#bnav button{flex:1;display:flex;flex-direction:column;align-items:center;justify-content:center;gap:2px;',
        'height:48px;margin:0 2px;border:none;background:none;border-radius:24px;color:#64748b;font-size:.62rem;',
        'font-weight:600;font-family:inherit;cursor:pointer;text-decoration:none;-webkit-tap-highlight-color:transparent;}',
        '#bnav i{font-size:1.2rem;}',
        '#bnav a.on{background:#f1f5f9;color:#111;}',
        '#bnav a.on i{color:#d4af37;}',
        '#bnav.bn-hide{transform:translate(-50%,120%);opacity:0;pointer-events:none;}',
        'body.has-bnav{padding-bottom:90px !important;}',
        /* sidebar ab right se khulta hai, bar ke upar */
        '.sidebar-drawer{left:auto !important;right:-290px;width:270px;height:auto !important;',
        'bottom:calc(84px + env(safe-area-inset-bottom,0px));border-right:none !important;border-left:1px solid #222;',
        'border-radius:0 0 0 16px;transition:right .3s cubic-bezier(.4,0,.2,1) !important;}',
        '.sidebar-drawer.open{right:0;left:auto !important;}',
        '.sidebar-overlay{z-index:1500;}',
        '@media print{#bnav{display:none !important;}body.has-bnav{padding-bottom:0 !important;}}'
    ].join('');

    var st = document.createElement('style');
    st.textContent = css;
    document.head.appendChild(st);

    var page = (location.pathname.split('/').pop() || 'index.html').toLowerCase();
    var bar = document.createElement('nav');
    bar.id = 'bnav';
    var html = '';
    TABS.forEach(function (t) {
        html += '<a href="' + t.href + '"' + (page === t.href ? ' class="on"' : '') +
                '><i class="fas ' + t.icon + '"></i>' + t.label + '</a>';
    });
    html += '<button type="button" id="bnavMenu" aria-label="Menu"><i class="fas fa-bars"></i>Menu</button>';
    bar.innerHTML = html;

    function ready() {
        document.body.appendChild(bar);
        document.body.classList.add('has-bnav');
        document.getElementById('bnavMenu').addEventListener('click', function () {
            if (typeof window.toggleSidebar === 'function') window.toggleSidebar();
        });
        /* keyboard khulte hi bar chhupa do */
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
    if (document.body) ready(); else document.addEventListener('DOMContentLoaded', ready);
})();
