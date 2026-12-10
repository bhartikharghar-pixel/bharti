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
})();
