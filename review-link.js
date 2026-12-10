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
    // Kaunsa WhatsApp: 'business' (default) ya 'personal' - is phone ki pasand (localStorage 'bj_wa_which')
    window.bjWaWhich = function () {
        try { return localStorage.getItem('bj_wa_which') === 'personal' ? 'personal' : 'business'; } catch (e) { return 'business'; }
    };
    window.bjWaOpen = function (url) {
        const A = window.AndroidInterface;
        try {
            if (A && typeof A.waSend === 'function') { // app 1.6+: chuna hua WhatsApp seedha
                let auto = false; try { auto = localStorage.getItem('bj_wa_auto') === '1'; } catch (e) {}
                A.waSend(url, window.bjWaWhich(), auto); return;
            }
            if (window.bjWaAutoOn()) { A.waAutoSend(url); return; } // app 1.5
        } catch (e) { console.warn('[wa] open', e); }
        window.open(url, '_blank');
    };
})();
