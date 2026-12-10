/**
 * Google review link - Settings -> Bill Print Format se aata hai (bill_print_format.common).
 * Customer ko jaane wale WhatsApp message ke neeche "rating dein" ki line jodne ke liye.
 * Use: msg += await bjReviewLine();   (link band ho ya na mile to khali string)
 */
(function () {
    const DEFAULT_URL = 'https://g.page/r/CRM2sCAbQtjyEBM/review';
    window.bjReviewLine = async function () {
        let url = DEFAULT_URL, on = true;
        try {
            if (typeof getSetting === 'function') {
                const s = await getSetting('bill_print_format');
                const c = s && s.common;
                if (c) {
                    if (typeof c.reviewUrl === 'string') url = c.reviewUrl.trim();
                    if (c.reviewInWa === false) on = false;
                }
            }
        } catch (e) { console.warn('[review] load', e); }
        if (!on || !url) return '';
        return '\n\n⭐ Humein Google pe rating dein:\n' + url;
    };

    // Customer ko WhatsApp: Android app me + Settings me "auto send" ON ho to Send khud dabta hai, warna pehle jaisa (WhatsApp khulta hai, Send aap dabate ho)
    window.bjWaAutoOn = function () {
        try { return localStorage.getItem('bj_wa_auto') === '1' && !!(window.AndroidInterface && AndroidInterface.waAutoSend); } catch (e) { return false; }
    };
    window.bjWaOpen = function (url) {
        try { if (window.bjWaAutoOn()) { AndroidInterface.waAutoSend(url); return; } } catch (e) { console.warn('[wa] auto', e); }
        window.open(url, '_blank');
    };
})();
