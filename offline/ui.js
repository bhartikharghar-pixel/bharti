// =====================================================================
// ui.js — chhoti si aasaani (sab pages)
//  1. Sidebar me abhi wala page chamke
//  2. Phone ka BACK: pehle khula popup / sidebar band ho, app se bahar na nikle
// =====================================================================
(function () {
    if (window.__bjUI) return; window.__bjUI = true;
    const page = (location.pathname.split('/').pop() || 'index.html');

    function markHere() {
        document.querySelectorAll('.sidebar-menu a[href]').forEach(a => {
            const h = (a.getAttribute('href') || '').split('?')[0].split('#')[0];
            if (h === page) a.classList.add('bj-here');
        });
    }

    // ---------- BACK se popup band ----------
    const SKIP = '#qaSheet, #qaShade, #vhSheet, #vhShade, #bjLicBanner, #bottomPmBar, .app-header, #vhBtn, .sidebar-overlay, #sidebar-overlay, .sidebar-drawer';
    function isOverlay(el) {
        if (!el || el.nodeType !== 1 || el.matches(SKIP)) return false;
        const cs = getComputedStyle(el);
        if (cs.position !== 'fixed' || cs.display === 'none' || cs.visibility === 'hidden' || parseFloat(cs.opacity) < 0.05) return false;
        const r = el.getBoundingClientRect();
        return r.width >= innerWidth * 0.8 && r.height >= innerHeight * 0.6;
    }
    function isSidebarOpen() {
        const sb = document.getElementById('app-sidebar') || document.querySelector('.sidebar-drawer');
        if (!sb) return false;
        // Class se pehchano (slide animation ke beech galat na samjhe)
        if (/\b(open|active|show|visible)\b/.test(sb.className)) return true;
        const ov = document.getElementById('sidebar-overlay') || document.querySelector('.sidebar-overlay');
        if (ov && /\b(open|active|show|visible)\b/.test(ov.className)) return true;
        return false;
    }
    function openOverlays() {
        const out = [];
        document.querySelectorAll('body > *, .modal, [id$="Modal"], [id$="modal"], .modal-overlay').forEach(el => { if (isOverlay(el) && !out.includes(el)) out.push(el); });
        return out;
    }
    let depth = 0, ignorePop = 0, scanT = null;
    function scan() {
        scanT = null;
        const n = openOverlays().length + (isSidebarOpen() ? 1 : 0);
        if (n > depth && !scan._again) { scan._again = true; scanT = setTimeout(scan, 200); return; }
        scan._again = false;
        if (n > depth) {
            for (let i = depth; i < n; i++) { try { history.pushState({ bjm: i + 1 }, ''); } catch (e) {} }
            depth = n;
        } else if (n < depth) {
            // page ne khud band kiya: bachi hui history saaf
            const extra = depth - n; depth = n;
            if (history.state && history.state.bjm) { ignorePop += extra; try { history.go(-extra); } catch (e) {} }
        }
    }
    function schedule() { if (!scanT) scanT = setTimeout(scan, 120); }
    function closeTop() {
        if (isSidebarOpen() && typeof window.toggleSidebar === 'function') { window.toggleSidebar(); return true; }
        const list = openOverlays();
        if (!list.length) return false;
        list.sort((a, b) => (parseInt(getComputedStyle(b).zIndex) || 0) - (parseInt(getComputedStyle(a).zIndex) || 0));
        const top = list[0];
        const btn = top.querySelector('.close, .close-btn, .btn-close, .modal-close, [data-close], [aria-label="Band"], [onclick*="close" i], [onclick*="Close"]');
        if (btn && btn.offsetParent !== null) { btn.click(); }
        else { top.style.display = 'none'; top.classList.remove('show', 'active', 'open'); }
        return true;
    }
    window.addEventListener('popstate', () => {
        if (OWN_BACK.includes(page)) return;
        if (ignorePop > 0) { ignorePop--; return; }
        if (depth > 0) { depth--; closeTop(); }
    });

    // Jin pages ka apna back-system hai (Sales, Customers) wahan ye nahi
    const OWN_BACK = ['sales.html', 'customers.html'];
    function start() {
        markHere();
        if (OWN_BACK.includes(page)) return;
        new MutationObserver(schedule).observe(document.body, { attributes: true, attributeFilter: ['style', 'class'], subtree: true, childList: true });
        document.addEventListener('click', schedule, true);
    }
    if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', start); else start();
})();
