/* 30 Dec 2026 (malik ki haan): order receipt ke doosre panne ke niyam + cancel charge %.
 * Settings > Bill Format > Dukaan ki jaankari se badalte hain: settings/bill_print_format ke common me orderTcList, orderCancelPct, orderTcPage.
 * Niyam me {pct} ki jagah cancel charge % apne aap aata hai. Native app: data/OrderTerms.kt (dono saath badlo). */
(function () {
    const LIST = [
        'The gold/silver rate is fixed only if this receipt says "Fix". Otherwise, the rate on the day of delivery will apply.',
        'Jewellery is handmade, so the final weight may vary slightly. The final bill will be based on the actual weight.',
        'Making charges, stone charges and GST are extra.',
        'The delivery date is approximate. The customer will be informed of any delay.',
        'Old gold/silver may be melted for testing. Once melted, the original item cannot be returned; only its value will be given.',
        'Old gold/silver is valued on its tested purity and net weight, after deducting stones, wax and dirt.',
        'If the customer cancels the order, a cancellation charge of {pct}% of the total order value will apply.',
        'On cancellation, old gold/silver will be valued at the rate on the order date or the cancellation date, whichever is lower.',
        'Changes in design or size after booking may cost extra and take more time.',
        "Customer's own stones are set with full care, but may break or chip during the work.",
        'Please check the weight, design and hallmark (HUID) at delivery, and bring this receipt.',
        'Ready items must be collected within 15 days of being informed, with full payment. After 15 days, the fixed rate and the order will both stand cancelled, and clauses 7 and 8 will apply.'
    ];
    const esc = t => String(t == null ? '' : t).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');
    /** common = bill format ka common hissa -> { list, pct, page } */
    function of(common) {
        const c = common || {}, p = parseFloat(c.orderCancelPct);
        return { list: Array.isArray(c.orderTcList) ? c.orderTcList.filter(x => String(x).trim()) : LIST.slice(), pct: p >= 0 && p <= 100 ? p : 10, page: c.orderTcPage !== false };
    }
    async function load() {
        let v = null;
        try { v = await getSetting('bill_print_format'); } catch (e) { console.warn('order niyam', e); }
        return of(v && v.common);
    }
    const show = T => T.page && T.list.length > 0;
    function pageHtml(T, no) {
        if (!show(T)) return '';
        const M = '#6c1122';
        return `<div style="page-break-before:always; break-before:page; max-width:720px; margin:0 auto; border:2px solid ${M}; padding:18px 22px; box-sizing:border-box; font-family:Arial, sans-serif; color:#000;">
            <div style="text-align:center; color:${M}; font-weight:800; font-size:17px; letter-spacing:1px; border-bottom:2px solid ${M}; padding-bottom:8px;">ORDER TERMS &amp; CONDITIONS</div>
            <div style="font-size:11.5px; margin:8px 0; text-align:right;"><b>Order No:</b> ${esc(no)}</div>
            <ol style="margin:0; padding-left:22px; font-size:13px; line-height:1.55;">${T.list.map(x => `<li style="margin-bottom:9px; padding-left:4px;">${esc(String(x).replace(/\{pct\}/g, T.pct))}</li>`).join('')}</ol>
        </div>`;
    }
    window.BJOrderTerms = { LIST, of, load, show, pageHtml };
})();
