/* cust-card.js — har page par ek jaisa premium customer card.
   BJCustCard.render(el, customer, { onChange: fn, stats: ['due','orders','loans'], photo: true, extra: 'html' })
   - naam ke akshar (ya photo), naam, mobile (tap = call), Badlo button
   - Kul baaki = bill ki udhari + diya hua udhar; Chalu order; Chalu girvi
   Sirf dikhana: koi data nahi likhta. */
(function () {
    if (window.BJCustCard) return;
    var CSS = [
        '.bjcc{display:flex;flex-direction:column;gap:10px;background:#fff;border:1px solid #e6e9ef;border-radius:16px;padding:12px 12px 12px 14px;margin-top:8px;box-shadow:0 1px 2px rgba(15,23,42,.04);font-family:inherit;text-align:left;}',
        '.bjcc .t{display:flex;align-items:center;gap:12px;}',
        '.bjcc .av{width:44px;height:44px;border-radius:50%;flex:0 0 44px;display:flex;align-items:center;justify-content:center;font-weight:800;font-size:1rem;color:#6c1122;background:#fbeef0;letter-spacing:.5px;overflow:hidden;}',
        '.bjcc .av img{width:100%;height:100%;object-fit:cover;}',
        '.bjcc .nm{font-weight:800;font-size:1rem;color:#0f172a;line-height:1.2;overflow:hidden;text-overflow:ellipsis;white-space:nowrap;}',
        '.bjcc .mb{font-size:.78rem;color:#64748b;margin-top:2px;display:flex;align-items:center;gap:6px;flex-wrap:wrap;}',
        '.bjcc .mb a{color:#64748b;text-decoration:none;}',
        '.bjcc .kyc{color:#15803d;font-weight:700;}',
        '.bjcc .x{margin-left:auto;flex:0 0 auto;border:1px solid #e2e8f0;background:#fff;color:#475569;border-radius:10px;padding:7px 10px;font-weight:700;font-size:.76rem;cursor:pointer;display:flex;align-items:center;gap:5px;font-family:inherit;}',
        '.bjcc .x:active{transform:scale(.96);}',
        '.bjcc .st{display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:8px;}',
        '.bjcc .st.n2{grid-template-columns:repeat(2,minmax(0,1fr));}',
        '.bjcc .s{border-radius:12px;padding:8px 10px;background:#f8fafc;border:1px solid #eef1f5;min-width:0;}',
        '.bjcc .s .l{font-size:.64rem;font-weight:700;color:#64748b;text-transform:uppercase;letter-spacing:.3px;}',
        '.bjcc .s .v{font-size:.92rem;font-weight:800;color:#0f172a;margin-top:2px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;}',
        '.bjcc .s.due{background:#fef2f2;border-color:#fde2e2;} .bjcc .s.due .v{color:#b91c1c;}',
        '.bjcc .s.ok{background:#f0fdf4;border-color:#dcfce7;} .bjcc .s.ok .v{color:#15803d;}'
    ].join('\n');
    function css() {
        if (document.getElementById('bjccCss')) return;
        var st = document.createElement('style'); st.id = 'bjccCss'; st.textContent = CSS; document.head.appendChild(st);
    }
    function esc(v) { return String(v == null ? '' : v).replace(/[&<>"']/g, function (c) { return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]; }); }
    function num(v) { var n = parseFloat(String(v == null ? '' : v).replace(/[^0-9.\-]/g, '')); return isFinite(n) ? n : 0; }
    function money(n) { return '₹' + (Math.round(n * 100) / 100).toLocaleString('en-IN'); }
    function initials(n) { return String(n || '?').trim().split(/\s+/).filter(Boolean).slice(0, 2).map(function (w) { return w[0]; }).join('').toUpperCase() || '?'; }
    var LBL = { due: 'Kul baaki', orders: 'Chalu order', loans: 'Chalu girvi' };
    var seq = 0;

    function render(el, c, opt) {
        if (!el || !c) return;
        opt = opt || {};
        css();
        var my = ++seq; el._bjccSeq = my;
        var stats = opt.stats || ['due', 'orders', 'loans'];
        var photo = opt.photo !== false && (c.photo || c.customerPhoto);
        var kyc = c.kycPhoto || c.idPhoto;
        el.classList.add('bjcc');
        el.removeAttribute('style'); // page ke purane rang/padding hatao
        el.style.display = 'flex';
        el.innerHTML =
            '<div class="t"><div class="av">' + (photo ? '<img src="' + esc(photo) + '" alt="">' : esc(initials(c.name))) + '</div>' +
            '<div style="min-width:0;"><div class="nm">' + esc(c.name) + '</div><div class="mb">' +
            (c.mobile ? '<i class="fas fa-phone-alt" style="font-size:.7rem;"></i><a href="tel:' + esc(c.mobile) + '">' + esc(c.mobile) + '</a>' : '<span>Mobile nahi</span>') +
            (kyc ? '<span class="kyc">• KYC ✓</span>' : '') + '</div></div>' +
            (opt.onChange ? '<button type="button" class="x"><i class="fas fa-exchange-alt"></i> Badlo</button>' : '') + '</div>' +
            (stats.length ? '<div class="st' + (stats.length === 2 ? ' n2' : '') + '">' + stats.map(function (k) {
                return '<div class="s" data-k="' + k + '"><div class="l">' + LBL[k] + '</div><div class="v">…</div></div>';
            }).join('') + '</div>' : '') + (opt.extra || '');
        var bt = el.querySelector('.x');
        if (bt) bt.onclick = function (e) { e.preventDefault(); e.stopPropagation(); opt.onChange(); };
        if (!stats.length || typeof window.getAllItems !== 'function') return;
        var need = { sales: stats.indexOf('due') >= 0, deposits: stats.indexOf('due') >= 0, orders: stats.indexOf('orders') >= 0, loans: stats.indexOf('loans') >= 0 };
        var names = Object.keys(need).filter(function (k) { return need[k]; });
        Promise.all(names.map(function (n) { return window.getAllItems(n).catch(function () { return []; }); })).then(function (res) {
            if (el._bjccSeq !== my) return; // beech me doosra customer
            var D = {}; names.forEach(function (n, i) { D[n] = res[i] || []; });
            var id = String(c.id);
            function set(k, txt, cls) { var b = el.querySelector('.s[data-k="' + k + '"]'); if (!b) return; b.querySelector('.v').textContent = txt; b.className = 's' + (cls ? ' ' + cls : ''); }
            if (need.sales) {
                var bill = D.sales.filter(function (s) { return s && String(s.customerId) === id && s.status !== 'cancelled' && num(s.pendingAmount) > 0; })
                    .reduce(function (a, s) { return a + num(s.pendingAmount); }, 0);
                var udh = D.deposits.filter(function (d) { return d && d.type === 'DUE_CORRECTION' && d.source === 'udhari_given' && String(d.customerId) === id; })
                    .reduce(function (a, d) { return a + num(d.amount); }, 0);
                var due = Math.round((bill + udh) * 100) / 100;
                set('due', due > 0 ? money(due) : 'Kuch nahi', due > 0 ? 'due' : 'ok');
            }
            if (need.orders) {
                var oc = D.orders.filter(function (o) { return o && String(o.customerId) === id && !o.isDeleted && ['billed', 'delivered', 'cancelled', 'deleted'].indexOf(o.status) < 0; }).length;
                set('orders', oc > 0 ? oc + ' order' : 'Koi nahi');
            }
            if (need.loans) {
                var lc = D.loans.filter(function (l) { return l && String(l.customerId) === id && !l.isDeleted && String(l.status || 'active').toLowerCase() === 'active'; });
                set('loans', lc.length ? lc.length + ' girvi' : 'Koi nahi');
            }
        }).catch(function (e) { console.warn('cust card', e); });
    }
    window.BJCustCard = { render: render };
})();
