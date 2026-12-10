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

    // ---- Bill banate hi: "Customer ko message bhejein?" (ek tap, apne aap nahi jata) ----
    function waPhone(m) {
        let p = String(m || '').replace(/\D/g, '');
        if (p.length === 12 && p.startsWith('91')) p = p.slice(2);
        if (p.length !== 10 || /^(\d)\1+$/.test(p)) return ''; // 0000000000 jaise nakli number nahi
        return '91' + p;
    }
    window.bjBillWaText = async function (sale, name) {
        const inv = sale.invoiceNo || ('INV-' + String(sale.id || '').slice(-4).toUpperCase());
        const total = Math.round(Number(sale.grandTotal) || 0), due = Math.round(Number(sale.pendingAmount) || 0);
        let msg = 'Hello ' + (name || '') + ',\n\nThank you for shopping at Bharti Jewellers! 🙏\n\nYour Invoice Details:\nInvoice No: ' + inv + '\nTotal Amount: ₹' + total.toLocaleString('en-IN') + '\n';
        if (due > 0) msg += 'Pending Due: ₹' + due.toLocaleString('en-IN') + '\n';
        msg += '\nWe hope to see you again soon.\n\nRegards,\nBharti Jewellers';
        try { msg += await window.bjReviewLine(); } catch (e) {}
        return msg;
    };
    window.bjOfferBillWa = async function (sale, cust) {
        try {
            if (!sale) return;
            if (!cust && sale.customerId && typeof getItem === 'function') cust = await getItem('customers', sale.customerId);
            const phone = waPhone(cust && (cust.mobile || cust.phone));
            if (!phone) return;
            const old = document.getElementById('bjBillWaBar'); if (old) old.remove();
            if (!document.getElementById('bjBillWaCss')) {
                const st = document.createElement('style'); st.id = 'bjBillWaCss';
                st.textContent = '@media print{#bjBillWaBar{display:none!important}}';
                document.head.appendChild(st);
            }
            const bar = document.createElement('div'); bar.id = 'bjBillWaBar';
            bar.style.cssText = 'position:fixed;left:10px;right:10px;bottom:14px;z-index:99999;background:#1f2937;color:#fff;border-radius:12px;padding:10px 12px;display:flex;align-items:center;gap:10px;box-shadow:0 6px 24px rgba(0,0,0,.4);font:600 14px Poppins,sans-serif;';
            const label = document.createElement('span'); label.style.flex = '1';
            label.textContent = '📲 ' + ((cust && cust.name) || 'Customer') + ' ko bill ka WhatsApp message bhejein?';
            const go = document.createElement('button'); go.textContent = 'Bhejein';
            go.style.cssText = 'background:#25D366;color:#fff;border:none;border-radius:8px;padding:9px 16px;font:700 14px Poppins,sans-serif;cursor:pointer;';
            const x = document.createElement('button'); x.textContent = '✕';
            x.style.cssText = 'background:transparent;color:#bbb;border:none;font-size:18px;cursor:pointer;';
            go.onclick = async function () {
                bar.remove();
                const msg = await window.bjBillWaText(sale, cust && cust.name);
                window.bjWaOpen('https://wa.me/' + phone + '?text=' + encodeURIComponent(msg));
            };
            x.onclick = function () { bar.remove(); };
            bar.append(label, go, x); document.body.appendChild(bar);
            setTimeout(function () { bar.remove(); }, 60000);
        } catch (e) { console.warn('[bill-wa]', e); }
    };
})();
