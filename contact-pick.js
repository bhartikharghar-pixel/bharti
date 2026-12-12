// =====================================================================
// contact-pick.js — Naya customer banate waqt phone ke Contacts se naam + mobile
// Android app (APK v1.8+): AndroidInterface.pickContact()
// Chrome (Android): navigator.contacts.select (Contact Picker)
// Jahan naam/mobile ke khaane hain wahan apne aap "📇 Contacts se lo" button lagta hai
// =====================================================================
(function () {
    if (window.__bjContactPick) return; window.__bjContactPick = true;
    const PAIRS = [['cName', 'cMobile'], ['ncName', 'ncMobile']]; // Orders ka apna popup hai

    function cleanPhone(p) {
        let d = String(p || '').replace(/\D/g, '');
        if (d.length > 10 && d.startsWith('91')) d = d.slice(-10);
        if (d.length === 11 && d.startsWith('0')) d = d.slice(1);
        return d;
    }
    function fill(nameId, mobId, name, phone) {
        const n = document.getElementById(nameId), m = document.getElementById(mobId);
        if (n && name) { n.value = name; n.dispatchEvent(new Event('input', { bubbles: true })); n.dispatchEvent(new Event('change', { bubbles: true })); }
        if (m && phone) { m.value = cleanPhone(phone); m.dispatchEvent(new Event('input', { bubbles: true })); m.dispatchEvent(new Event('change', { bubbles: true })); }
    }
    window.bjPickContact = async function (nameId, mobId) {
        const A = window.AndroidInterface;
        if (A && typeof A.pickContact === 'function') {
            window.__bjContact = function (c) { window.__bjContact = null; if (c && (c.name || c.phone)) fill(nameId, mobId, c.name, c.phone); };
            A.pickContact();
            return;
        }
        if (navigator.contacts && navigator.contacts.select) {
            try {
                const r = await navigator.contacts.select(['name', 'tel'], { multiple: false });
                if (r && r[0]) fill(nameId, mobId, (r[0].name || [])[0] || '', (r[0].tel || [])[0] || '');
            } catch (e) {}
            return;
        }
        if (A) alert('Contacts se lene ke liye Bharti app ka naya version (1.9) install karo.');
        else alert('Ye browser Contacts nahi deta. Phone par Chrome me ya Bharti app me kholo.');
    };

    // Naya customer phone ke Contacts me bhi (sirf Bharti app 1.9+ me; browser me nahi ho sakta)
    window.bjSaveContact = function (name, phone) {
        const A = window.AndroidInterface;
        try { if (A && typeof A.saveContact === 'function') A.saveContact(String(name || ''), cleanPhone(phone)); } catch (e) {}
    };

    function addButtons() {
        PAIRS.forEach(([nId, mId]) => {
            const n = document.getElementById(nId);
            if (!n || !document.getElementById(mId) || n.dataset.cpDone) return;
            n.dataset.cpDone = '1';
            const b = document.createElement('button');
            b.type = 'button';
            b.className = 'bj-cp-btn';
            b.innerHTML = '📇 Contacts se lo';
            b.onclick = (e) => { e.preventDefault(); bjPickContact(nId, mId); };
            n.parentNode.insertBefore(b, n);
        });
    }
    const st = document.createElement('style');
    st.textContent = `.bj-cp-btn { display:inline-flex; align-items:center; gap:4px; margin:0 0 6px; padding:5px 10px; border:1px solid #c7d2fe; background:#eef2ff; color:#3730a3; border-radius:999px; font:600 .75rem 'Poppins',sans-serif; cursor:pointer; }
        .bj-cp-btn:active { transform:scale(.96); }`;
    document.head.appendChild(st);
    if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', addButtons); else addButtons();
    setTimeout(addButtons, 1500);
})();
