// =====================================================================
// voice-hub.js — Ek hi 🎤 button, har page pe neeche daayi kone me
// Dabao -> Kharcha · Dhoondo · Naya customer · Kaam yaad rakho
// Kharcha har page pe wahin (voice-kharcha.js). Customer wale kaam Customers page pe (voice-customer.js).
// =====================================================================
(function () {
    if (window.BJ_SALESMAN) return; // salesman ke liye nahi
    if (window.__voiceHub) return; window.__voiceHub = true;
    try { if (localStorage.getItem('bj_mic_off') === '1') return; } catch (e) {} // Settings se mic band
    const ITEMS = [
        { k: 'kharcha', ic: '💸', t: 'Kharcha', s: '"500 rashan", "200 chai upi se"' },
        { k: 'search', ic: '🔍', t: 'Dhoondo', s: '"सुनील की गिरवी", "रमेश का उधार"' },
        { k: 'new', ic: '👤', t: 'Naya customer', s: '"रमेश शर्मा 98765 43210"' },
        { k: 'kaam', ic: '📝', t: 'Kaam yaad rakho', s: '"सुनील चेन रिपेयर शनिवार को"' }
    ];
    function inject() {
        const st = document.createElement('style');
        st.textContent = `
        #vhBtn { position:fixed; right:14px; bottom:18px; width:44px; height:44px; opacity:.6; transition:opacity .2s; border-radius:50%; border:none; z-index:2050; cursor:pointer;
            background:linear-gradient(135deg,#7c3aed,#5b21b6); color:#fff; font-size:1.2rem; box-shadow:0 3px 10px rgba(91,33,182,.3); display:flex; align-items:center; justify-content:center; }
        #vhBtn:active, #vhBtn:hover { transform:scale(.93); opacity:1; }
        #vhMenu { position:fixed; right:14px; z-index:2051; background:#fff; border-radius:14px; box-shadow:0 12px 32px rgba(0,0,0,.25); padding:6px; width:250px; display:none; font-family:'Poppins',sans-serif; }
        #vhMenu button { display:flex; gap:10px; align-items:center; width:100%; border:none; background:none; padding:10px; border-radius:10px; cursor:pointer; text-align:left; font-family:inherit; }
        #vhMenu button:hover { background:#f5f3ff; }
        #vhMenu .ic { font-size:1.35rem; }
        #vhMenu b { display:block; font-size:.95rem; color:#1e293b; }
        #vhMenu span.s { font-size:.72rem; color:#64748b; }
        #vhShade { position:fixed; inset:0; z-index:2049; display:none; }
        @media print { #vhBtn, #vhMenu, #vhShade { display:none !important; } }`;
        document.head.appendChild(st);
        const shade = document.createElement('div'); shade.id = 'vhShade'; shade.onclick = closeMenu;
        const btn = document.createElement('button'); btn.id = 'vhBtn'; btn.type = 'button'; btn.title = 'Bol ke kaam karo'; btn.innerHTML = '🎤'; btn.onclick = () => { if (typeof window.smartVoiceStart === 'function') window.smartVoiceStart(); else toggleMenu(); };
        const menu = document.createElement('div'); menu.id = 'vhMenu';
        menu.innerHTML = `<div style="font-size:.75rem; font-weight:800; color:#5b21b6; padding:6px 10px 2px;">🎤 BOL KE KAAM</div>` +
            ITEMS.map(i => `<button type="button" onclick="voiceHubGo('${i.k}')"><span class="ic">${i.ic}</span><div><b>${i.t}</b><span class="s">${i.s}</span></div></button>`).join('');
        document.body.appendChild(shade); document.body.appendChild(btn); document.body.appendChild(menu);
        place();
        window.addEventListener('resize', place);
        setTimeout(place, 1500);
    }
    // Page ke apne + / FAB buttons ke upar baithe, unhe na dhake
    function place() {
        const btn = document.getElementById('vhBtn'); if (!btn) return;
        const W = window.innerWidth, H = window.innerHeight;
        let bottom = 18;
        document.querySelectorAll('body *').forEach(el => {
            if (el.id === 'vhBtn' || el.id === 'vhMenu' || el.id === 'vhShade' || el.closest('.modal, #vhMenu')) return;
            const cs = getComputedStyle(el);
            if (cs.position !== 'fixed' || cs.display === 'none' || cs.visibility === 'hidden') return;
            const r = el.getBoundingClientRect();
            if (!r.width || !r.height || r.height > H * 0.5 || r.width > W * 0.6) return;
            if (r.right > W - 90 && r.bottom > H - 260) bottom = Math.max(bottom, H - r.top + 10);
        });
        const nb = document.getElementById('bnav');
        if (nb && !nb.classList.contains('bn-hide')) { const nr = nb.getBoundingClientRect(); if (nr.height) bottom = Math.max(bottom, H - nr.top + 10); }
        btn.style.bottom = bottom + 'px';
        document.getElementById('vhMenu').style.bottom = (bottom + 52) + 'px';
    }
    function toggleMenu() { const m = document.getElementById('vhMenu'); const open = m.style.display === 'block'; m.style.display = open ? 'none' : 'block'; document.getElementById('vhShade').style.display = open ? 'none' : 'block'; if (!open) place(); }
    window.voiceHubMenu = function () { const m = document.getElementById('vhMenu'); if (!m) return; m.style.display = 'block'; document.getElementById('vhShade').style.display = 'block'; place(); };
    function closeMenu() { document.getElementById('vhMenu').style.display = 'none'; document.getElementById('vhShade').style.display = 'none'; }
    window.voiceHubGo = function (k) {
        closeMenu();
        if (k === 'kharcha') { if (typeof window.openVoiceKharcha === 'function') window.openVoiceKharcha(); else alert('Kharcha wala system load nahi hua, page refresh karo.'); return; }
        if (typeof window.openVC === 'function') window.openVC(k);
        else location.href = 'customers.html?vc=' + encodeURIComponent(k);
    };
    if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', inject); else inject();
})();
