/* v152 (sirf offline): dukaan ka shuruaati hisaab (opening) — settings/shop_opening.value
 * { date (YYYY-MM-DD), cash (galla), bank, gold + goldTunch (purana sona), silver + silverTunch (purani chaandi) }
 * Ye Jama / Naame ki entry NAHI hai: cashflow / old_gold me kuch nahi likha jata. Sirf opening me judta hai
 * (Quick Book, Daybook, Cashbook, Passbook, Old Gold box). Native app ke data/ShopOpening.kt jaisa hi niyam.
 * Badalna: Settings > Shuruaati hisaab, Security PIN se; shuruaat ya uske baad ka koi din lock hote hi hamesha pakka.
 */
(function () {
    function n(v) { const x = parseFloat(v); return isFinite(x) ? x : 0; }
    function of(v) {
        if (!v || typeof v !== 'object') return null;
        const d = String(v.date || '').slice(0, 10);
        if (!/^\d{4}-\d{2}-\d{2}$/.test(d)) return null;
        return { date: d, cash: n(v.cash), bank: n(v.bank), gold: n(v.gold), goldTunch: n(v.goldTunch), silver: n(v.silver), silverTunch: n(v.silverTunch) };
    }
    function today() { const d = new Date(); return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`; }
    function ever(e) { return !!(e && (e.isLocked === true || e.snapshot)); }

    window.bjOpeningCur = undefined; // undefined = abhi padha nahi
    window.bjOpeningOf = of;
    window.bjOpeningLoad = async function () {
        try { window.bjOpeningCur = of(await getSetting('shop_opening')); }
        catch (e) { console.warn('[opening]', e); if (window.bjOpeningCur === undefined) window.bjOpeningCur = null; }
        return window.bjOpeningCur;
    };
    function cur(o) { return o === undefined ? (window.bjOpeningCur || null) : o; }
    /** Quick Book: is din ke opening me jodo? prevLock = jis locked din ke snapshot se opening aaya */
    window.bjOpeningForDay = function (day, prevLock, o) { o = cur(o); return (o && day >= o.date && (!prevLock || prevLock < o.date)) ? o : null; };
    /** Saare purane hisaab se bana opening: shuruaat ke din aur uske baad */
    window.bjOpeningUpTo = function (day, o) { o = cur(o); return (o && day >= o.date) ? o : null; };
    window.bjOpeningNow = function (o) { return window.bjOpeningUpTo(today(), o); };
    window.bjOpeningLastLock = function (h) { return Object.keys(h || {}).filter(k => ever(h[k])).sort().pop() || null; };
    window.bjOpeningFixed = function (o, h) { return !!o && Object.keys(h || {}).some(k => k >= o.date && ever(h[k])); };
    window.bjOpeningMinDate = function (h) {
        const l = window.bjOpeningLastLock(h); if (!l) return null;
        const [y, m, d] = l.split('-').map(Number); const t = new Date(y, m - 1, d + 1);
        return `${t.getFullYear()}-${String(t.getMonth() + 1).padStart(2, '0')}-${String(t.getDate()).padStart(2, '0')}`;
    };
    window.bjOpeningToday = today;
    try { window.bjOpeningLoad(); } catch (e) {}
})();
