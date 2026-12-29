/**
 * Bharti Jewellers - Core Database Engine
 * Technology: Firebase Cloud Firestore & Authentication
 * Version: 37.2 (Final Stable Integration - Bug Fixed)
 */

const firebaseConfig = {
    apiKey: "AIzaSyBh0emDQ7xnRsOceWb6lqxJDAFV_AQ3G-k",
    authDomain: "thegoldflow-c0826.firebaseapp.com",
    projectId: "thegoldflow-c0826",
    storageBucket: "thegoldflow-c0826.firebasestorage.app",
    messagingSenderId: "586826669323",
    appId: "1:586826669323:web:61ebedb4806a7683db560e",
    measurementId: "G-6PBMEG5QK5"
};

// 1. Initialize Firebase
if (!firebase.apps.length) {
    firebase.initializeApp(firebaseConfig);
}

const db = firebase.firestore();

// 2. 🚀 CRITICAL: dbPromise ko ek real Promise banaya hai 
const dbPromise = new Promise((resolve) => {
    resolve(db);
});

// 3. Offline Persistence
// iPhone / iPad (Safari): gallery ya camera kholne par Safari phone wali copy ka connection band kar deta hai,
// aur Firebase 8.10.1 "INTERNAL ASSERTION FAILED: Unexpected state" de kar ruk jata hai. Isliye wahan copy band, seedha net se.
const BJ_IOS = (function () {
    try {
        const ua = navigator.userAgent || '';
        return /iPad|iPhone|iPod/.test(ua) || (navigator.platform === 'MacIntel' && navigator.maxTouchPoints > 1);
    } catch (e) { return false; }
})();
if (!BJ_IOS) {
    // synchronizeTabs NAHI: bhaari data (photo wala stock) ke saath doosre tab har badlav par poora khaata
    // laptop se dobara padhte the aur page atak jata tha. Pehle jaisa: copy sirf pehle tab me.
    db.enablePersistence().catch((err) => {
        console.log("[DB] Offline mode info:", err.code);
    });
}

// Firebase andar se toot jaye (Unexpected state) to ek baar page khud reload karo. Baar baar nahi (2 minute me ek hi baar).
function bjFsFatal(err) {
    const m = String((err && (err.message || err.reason && err.reason.message)) || err || '');
    if (!/INTERNAL ASSERTION FAILED/i.test(m)) return false;
    let last = 0;
    try { last = parseInt(sessionStorage.getItem('bj_fs_reload') || '0', 10) || 0; } catch (e) {}
    if (Date.now() - last < 120000) return false;
    try { sessionStorage.setItem('bj_fs_reload', String(Date.now())); } catch (e) {}
    try {
        const d = document.createElement('div');
        d.textContent = '🔄 Page dobara khul raha hai...';
        d.style.cssText = 'position:fixed;left:50%;top:40%;transform:translateX(-50%);background:#6c1122;color:#fff;padding:14px 20px;border-radius:12px;font:600 16px Poppins,Arial,sans-serif;z-index:2147483647;box-shadow:0 6px 20px rgba(0,0,0,.3);text-align:center;';
        (document.body || document.documentElement).appendChild(d);
    } catch (e) {}
    setTimeout(() => location.reload(), 1200);
    return true;
}
window.bjFsFatal = bjFsFatal;
window.addEventListener('unhandledrejection', ev => { bjFsFatal(ev && ev.reason); });
window.addEventListener('error', ev => { bjFsFatal(ev && (ev.error || ev.message)); });

// ─── SALESMAN: sirf Bill (sales.html) aur Loan (loans.html) ─────────────────
// Salesman ka login: mobile@bhartisales.in (Settings > Salesman se banta hai).
const BJ_SALES_DOMAIN = '@bhartisales.in';
const BJ_SM_PAGES = ['sales.html', 'loans.html', 'huid.html', 'login.html', ''];
const BJ_SM_READ = ['settings', 'customers', 'inventory', 'sales', 'schemes', 'loans', 'photos'];
const BJ_SM_WRITE = ['customers', 'inventory', 'sales', 'cashflow', 'old_gold', 'schemes', 'loans'];
function bjIsSalesmanEmail(e) { return String(e || '').toLowerCase().endsWith(BJ_SALES_DOMAIN); }
function bjSalesmanEmail(mobile) { return String(mobile || '').replace(/\D/g, '').slice(-10) + BJ_SALES_DOMAIN; }
window.BJ_SALESMAN = null;
try { const r = JSON.parse(localStorage.getItem('bj_salesman') || 'null'); if (r && r.email) window.BJ_SALESMAN = r; } catch (e) {}
function bjIsSalesApp() { try { return localStorage.getItem('bj_sales_app') === '1' || /BhartiSales/i.test(navigator.userAgent); } catch (e) { return false; } }
function bjLogout() {
    const toSales = !!window.BJ_SALESMAN || bjIsSalesApp();
    firebase.auth().signOut().finally(() => {
        try { localStorage.removeItem('bj_salesman'); } catch (e) {}
        window.location.href = 'login.html' + (toSales ? '?app=sales' : '');
    });
}
function _bjApplySalesmanUi() {
    if (!window.BJ_SALESMAN) return;
    const pg = window.location.pathname.split('/').pop();
    if (!BJ_SM_PAGES.includes(pg)) { window.location.replace('sales.html'); return; }
    document.documentElement.classList.add('bj-salesman');
    if (!document.getElementById('bjSmStyle')) {
        const H = 'html.bj-salesman ';
        const hide = ['.owner-only', '.sidebar-menu li:not(.bj-sm-allow)',
            // Bill: edit / cancel / purani udhari / round-off
            '[onclick*="editSale("]', '[onclick*="openCancelModal("]', '[onclick*="openDueModal("]', '[onclick*="applyAutoRoundOff("]',
            // Loan: naya / bulk / delete / byaaj badalna / top-up / settle / photo / diary tick
            '[onclick*="openCreateModal("]', '[onclick*="openBulkModal("]', '[onclick*="deleteLoan("]', '[onclick*="editInterestRate("]',
            '[onclick*="saveTopUp("]', '[onclick*="fillSettleAmount("]', '[onclick*="triggerExistingLoanPhotoUpload("]',
            '[onclick*="toggleLoanAuditCheck("]', '[onclick*="toggleCustomerAuditCheck("]', '[onclick*="clearAllAuditChecks("]',
            '#btnAddTopUp', '#topUpBox', '.audit-controls', '#vjHubBtn', '.vk-fab', '#voiceKharchaBtn'];
        const st = document.createElement('style');
        st.id = 'bjSmStyle';
        st.textContent = hide.map(x => H + x).join(',') + '{display:none !important;}' +
            '.bj-sm-bar{background:#1b5e20;color:#fff;font-size:0.8rem;font-weight:700;padding:6px 12px;display:flex;justify-content:space-between;align-items:center;gap:8px;}' +
            '.bj-sm-bar button{background:#fff;color:#1b5e20;border:none;border-radius:6px;padding:4px 10px;font-weight:800;cursor:pointer;}';
        (document.head || document.documentElement).appendChild(st);
    }
    const fix = () => {
        document.querySelectorAll('.sidebar-menu li').forEach(li => {
            const a = li.querySelector('a');
            const href = a ? (a.getAttribute('href') || '') : '';
            if (/^(sales|loans|huid)\.html/.test(href)) li.classList.add('bj-sm-allow');
        });
        const menu = document.querySelector('.sidebar-menu');
        if (menu && !document.getElementById('bjSmLogoutLi')) {
            const li = document.createElement('li');
            li.id = 'bjSmLogoutLi'; li.className = 'bj-sm-allow';
            li.innerHTML = '<a href="#" onclick="bjLogout(); return false;"><i class="fas fa-sign-out-alt"></i> Logout</a>';
            menu.appendChild(li);
        }
        if (!document.getElementById('bjSmBar') && document.body) {
            const bar = document.createElement('div');
            bar.id = 'bjSmBar'; bar.className = 'bj-sm-bar';
            bar.innerHTML = `<span><i class="fas fa-user-tag"></i> Salesman: ${String(window.BJ_SALESMAN.name || '').replace(/</g, '&lt;')}</span><button onclick="bjLogout()">Logout</button>`;
            const hdr = document.querySelector('.app-header');
            if (hdr && hdr.parentNode) hdr.parentNode.insertBefore(bar, hdr.nextSibling); else document.body.insertBefore(bar, document.body.firstChild);
        }
    };
    if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', fix); else fix();
}
_bjApplySalesmanUi();

// 4. Authentication Security Lock
firebase.auth().onAuthStateChanged(async (user) => {
    const currentPage = window.location.pathname.split('/').pop();
    if (!user) {
        try { localStorage.removeItem('bj_salesman'); } catch (e) {}
        if (currentPage !== 'login.html' && currentPage !== '') {
            window.location.href = 'login.html' + (bjIsSalesApp() || window.BJ_SALESMAN ? '?app=sales' : '');
        }
        return;
    }
    if (bjIsSalesmanEmail(user.email)) {
        // Salesman: Settings me chalu hai ya nahi
        let info = null, denied = false;
        try {
            const doc = await db.collection('settings').doc('salesmen').get();
            const list = doc.exists ? (doc.data().value || []) : [];
            info = list.find(x => String(x.email || '').toLowerCase() === String(user.email).toLowerCase()) || null;
        } catch (e) {
            if (e && e.code === 'permission-denied') denied = true;
            else if (window.BJ_SALESMAN && window.BJ_SALESMAN.email === user.email) info = window.BJ_SALESMAN; // net nahi - pichhla login chalne do
        }
        if (denied || !info || info.active === false) {
            try { localStorage.removeItem('bj_salesman'); } catch (e) {}
            window.BJ_SALESMAN = null;
            await firebase.auth().signOut();
            alert('Ye salesman login band hai. Malik se baat karein.');
            window.location.href = 'login.html?app=sales';
            return;
        }
        const was = window.BJ_SALESMAN;
        window.BJ_SALESMAN = { email: user.email, name: info.name || 'Salesman', mobile: info.mobile || '' };
        try { localStorage.setItem('bj_salesman', JSON.stringify(window.BJ_SALESMAN)); } catch (e) {}
        if (currentPage === 'login.html' || currentPage === '') { window.location.href = 'sales.html'; return; }
        if (!was) { _bjApplySalesmanUi(); if (!BJ_SM_PAGES.includes(currentPage)) return; window.location.reload(); }
    } else {
        if (window.BJ_SALESMAN) { // pehle salesman tha, ab malik
            try { localStorage.removeItem('bj_salesman'); } catch (e) {}
            window.BJ_SALESMAN = null;
            window.location.reload();
            return;
        }
        if (currentPage === 'login.html') {
            window.location.href = 'index.html';
        }
    }
});

// --- API Helper Functions ---

// ─── DAY-LOCK GUARD ────────────────────────────────────────────────────────
// Quick page par Day-End Cash Milan se din lock hone ke baad, kisi bhi page se
// us din ki nayi entry aaye to chetavani: OK = entry agle khule din ki date par, Cancel = entry nahi.
const DAYLOCK_SKIP = ['settings', 'merchants', 'customers', 'inventory', 'employees', 'karigars', 'daybook_closures', 'leaves'];
let _lockCache = { at: 0, days: [] };
let _lockDecision = {}; // { 'YYYY-MM-DD': { ok: bool, at: ms } } - ek save me kai entry ho to baar-baar na poochhe

function _localDay(v) {
    if (!v) return '';
    const s = String(v);
    if (s.includes('T')) {
        const d = new Date(s);
        if (!isNaN(d.getTime())) return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
    }
    return s.split('T')[0].split(' ')[0];
}
function _addDay(day, n) {
    const [y, m, d] = day.split('-').map(Number);
    const dt = new Date(y, m - 1, d + n);
    return `${dt.getFullYear()}-${String(dt.getMonth() + 1).padStart(2, '0')}-${String(dt.getDate()).padStart(2, '0')}`;
}
async function _getLockedDays(fresh) {
    if (!fresh && Date.now() - _lockCache.at < 20000) return _lockCache.days;
    try {
        const doc = await db.collection('settings').doc('cash_milan_history').get();
        const h = doc.exists ? (doc.data().value || {}) : {};
        _lockCache = { at: Date.now(), days: Object.keys(h).filter(k => h[k] && h[k].isLocked === true).sort() };
    } catch (e) {
        console.warn('[DB] lock list read failed', e);
    }
    return _lockCache.days;
}
function _lockWhy(day, locked) {
    const [y, m, d] = day.split('-');
    const [ly, lm, ld] = locked[locked.length - 1].split('-');
    return locked.includes(day)
        ? `🔒 ${d}/${m}/${y} ka din LOCK ho chuka hai (Day-End Cash Milan ho gaya).`
        : `🔒 ${d}/${m}/${y} ke baad ${ld}/${lm}/${ly} tak ka hisab LOCK ho chuka hai. Purani date par paise ki entry se locked hisab bigad jayega.`;
}
// Locked din ki cashflow entry ka paisa (raqam/IN-OUT/mode/date) badalna ya entry hatana mana.
// Sirf 'cashflow' - baaki khaane (bill paid, loan band wagaira) aaj ke kaam ke liye update hote rehte hain.
let _lockAlertAt = {};
async function _cashflowLockBlock(storeName, oldRow, newData) {
    if (storeName !== 'cashflow') return;
    if ((oldRow && oldRow.isCashMilanAdj) || (newData && newData.isCashMilanAdj)) return; // Cash Milan ki apni adjust entry
    const o = oldRow || {};
    const days = [];
    if (!newData) { // delete
        if (!oldRow) return;
        days.push(_localDay(o.date));
    } else {
        const same = (k) => k === 'amount' ? (parseFloat(newData[k]) || 0) === (parseFloat(o[k]) || 0)
            : k === 'date' ? _localDay(newData[k]) === _localDay(o[k]) : String(newData[k]) === String(o[k]);
        if (!['amount', 'type', 'mode', 'date'].some(k => k in newData && !same(k))) return;
        if (oldRow) days.push(_localDay(o.date));
        if ('date' in newData) days.push(_localDay(newData.date));
    }
    const valid = days.filter(d => /^\d{4}-\d{2}-\d{2}$/.test(d));
    if (valid.length === 0) return;
    let locked = await _getLockedDays();
    const hitDay = () => locked.length ? valid.find(d => d <= locked[locked.length - 1]) : undefined;
    if (!hitDay()) return;
    locked = await _getLockedDays(true); // rokne se pehle taaza list (shayad abhi unlock hua ho)
    const day = hitDay();
    if (!day) return;
    if (!_lockAlertAt[day] || Date.now() - _lockAlertAt[day] > 5000) { // ek saath kai entry ho to ek hi baar bataye
        window.alert(`${_lockWhy(day, locked)}\n\nIs din ki entry ${newData ? 'badli' : 'delete'} nahi ho sakti.\nZaroori ho to pehle Quick page par PIN se us din ka Unlock karein.`);
    }
    _lockAlertAt[day] = Date.now();
    throw new Error(`Entry ${newData ? 'update' : 'delete'} nahi hui: ${day} lock hai.`);
}
async function _applyDayLockGuard(storeName, data) {
    if (DAYLOCK_SKIP.includes(storeName)) return;
    if (data.isCashMilanAdj) return; // Cash Milan ki apni adjust entry - usi din ki rehni chahiye
    const field = data.date ? 'date' : (data.orderDate ? 'orderDate' : null);
    if (!field) return;
    const day = _localDay(data[field]);
    if (!/^\d{4}-\d{2}-\d{2}$/.test(day)) return;
    const locked = await _getLockedDays();
    if (locked.length === 0) return;
    const lastLocked = locked[locked.length - 1];
    // cashflow: aakhri locked din tak ki koi bhi date. Baaki records: sirf locked din (purani girvi jaise purane record nahi chhede)
    const hit = storeName === 'cashflow' ? day <= lastLocked : locked.includes(day);
    if (!hit) return;

    let target = _addDay(lastLocked > day ? lastLocked : day, 1);
    while (locked.includes(target)) target = _addDay(target, 1);

    const prev = _lockDecision[day];
    let ok;
    if (prev && Date.now() - prev.at < 120000) {
        ok = prev.ok;
    } else {
        const [ty, tm, td] = target.split('-');
        const why = _lockWhy(day, locked);
        ok = window.confirm(`${why}\n\nYe entry ${td}/${tm}/${ty} (agle din) ki date par darj hogi.\n\nOK = haan, agle din ki date par entry karo\nCancel = entry mat karo`);
        _lockDecision[day] = { ok, at: Date.now() };
    }
    if (!ok) {
        throw new Error(`Entry cancel ki gayi: ${day} lock hai.`);
    }
    const newVal = String(data[field]).includes('T') ? new Date(target + 'T00:05:00').toISOString() : target;
    data[field] = newVal;
    if (Array.isArray(data.payments)) {
        data.payments.forEach(p => { if (p && p.date && _localDay(p.date) === day) p.date = newVal; });
    }
}

// 30 Dec 2026 (malik ki haan): save shuru karne se PEHLE lock ka sawaal. false = Cancel, kuch bhi mat likho.
// (Pehle bill / girvi / stock badal jaata tha aur Cancel par sirf cash entry rukti thi.)
async function bjLockAsk(dateLike) {
    const iso = dateLike ? (dateLike instanceof Date ? dateLike.toISOString() : String(dateLike)) : new Date().toISOString();
    try { await _applyDayLockGuard('cashflow', { date: iso }); return true; }
    catch (e) { if (/lock hai/.test(String(e && e.message))) return false; throw e; }
}

// Naya customer: mobile pehle se kisi customer ka ho to rokna (purane customers ko nahi chhedte)
function _normMobile(v) { return String(v || '').replace(/\D/g, '').slice(-10); }
async function _checkDuplicateCustomerMobile(data) {
    const mob = _normMobile(data.mobile);
    if (!mob || /^0+$/.test(mob)) return; // khaali / 0000000000 (walk-in) par check nahi
    const snap = await db.collection('customers').get();
    const same = snap.docs.map(d => d.data()).filter(c => _normMobile(c.mobile) === mob);
    if (same.length === 0) return;
    const names = same.slice(0, 5).map(c => c.name || 'Customer').join(', ') + (same.length > 5 ? ` aur ${same.length - 5} aur` : '');
    alert(`⚠️ Mobile ${data.mobile} pehle se in customer ka hai: ${names}\n\nIs number se naya customer nahi banega.\n• Agar ye wahi customer hai, to naya mat banaiye - search karke purana customer chuniye.\n• Alag insaan hai, to uska doosra mobile number daaliye.`);
    throw new Error('Duplicate mobile: ' + data.mobile);
}

// ─── CHHOTA CHALTA NUMBER (sirf NAYE record ko) ─────────────────────────────
// Purane record jaise hain waise rahenge. Naye order/repair/girvi/BC/kharidi/vyapari/galaai
// ko computer ID (13 ank) ki jagah chhota number milta hai: ORD-INV004, ORD-INVR001, BC-4 ...
async function _maxNo(store, getNum) {
    const snap = await db.collection(store).get();
    let max = 0;
    snap.docs.forEach(d => { const n = getNum(d.data() || {}) || 0; if (n > max) max = n; });
    return max;
}
async function _assignShortNo(storeName, data) {
    try {
        if (storeName === 'orders' && !data.invoiceNo) {
            const rep = data.jobType === 'Repair';
            const pre = rep ? 'ORD-INVR' : 'ORD-INV';
            const rx = rep ? /^ORD-INVR(\d{1,6})$/ : /^ORD-INV(\d{1,6})$/;
            const n = await _maxNo('orders', r => {
                const inv = r.invoiceNo || ((r.jobType === 'Repair' ? 'ORD-INVR' : 'ORD-INV') + String(r.id || '').padStart(3, '0'));
                const m = String(inv).match(rx); return m ? parseInt(m[1], 10) : 0;
            });
            data.invoiceNo = pre + String(n + 1).padStart(3, '0');
        } else if (storeName === 'loans' && !data.loanNo) {
            data.loanNo = (await _maxNo('loans', r => parseInt(r.loanNo, 10))) + 1;
        } else if (storeName === 'schemes' && !data.schemeNo) {
            data.schemeNo = (await _maxNo('schemes', r => parseInt(r.schemeNo, 10))) + 1;
        } else if (storeName === 'purchases' && !data.purchaseNo) {
            data.purchaseNo = (await _maxNo('purchases', r => parseInt(r.purchaseNo, 10))) + 1;
        } else if (storeName === 'merchants' && !data.merchantNo) {
            data.merchantNo = (await _maxNo('merchants', r => parseInt(r.merchantNo, 10))) + 1;
        } else if (storeName === 'old_gold' && data.type === 'MELT' && !data.batchNo) {
            data.batchNo = (await _maxNo('old_gold', r => r.type === 'MELT' ? parseInt(r.batchNo, 10) : 0)) + 1;
        }
    } catch (e) { console.warn('[DB] chhota number nahi mila', e); }
}

function _bjSmBlock(storeName, kind) {
    if (!window.BJ_SALESMAN) return false;
    if (kind === 'read') return !BJ_SM_READ.includes(storeName);
    if (kind === 'delete') return true;
    return !BJ_SM_WRITE.includes(storeName);
}
// ---- Dukaan ka camera ----
// In khaano me entry hone par camera wale phone ko "clip banao" ka sandesh jaata hai.
// Video us phone me hi rehta hai; yahan se sirf sandesh jaata hai.
const CAM_STORES = ['sales', 'loans', 'purchases', 'cashflow', 'orders', 'repairs',
    'schemes', 'oldgold', 'merchantTxns', 'jangad'];
function _camSnap(storeName, data, id) {
    const A = window.AndroidInterface;
    if (!A || typeof A.camSnap !== 'function') return;      // browser me kuch nahi
    if (CAM_STORES.indexOf(storeName) < 0) return;
    const bill = (data && (data.invoiceNo || data.loanNo || data.purchaseNo ||
                           data.orderNo || data.billNo)) || id || '';
    A.camSnap(storeName, String(bill));
}

// ─── Entry Firebase par pahunchi ya nahi: dikhao ───────────────────────────────────────────
// Net / Firebase ki hadd ki dikkat me entry sirf isi browser me rehti hai (yahan dikhti hai, baaki jagah nahi)
// aur tabhi jaati hai jab ye browser wala app khula ho. Ab: 3 second me na pahunche to kone me batao.
let _bjInflight = 0, _bjPendTimer = 0, _bjPendShown = false, _bjPendSince = 0;
function _bjPendPill(html, kind) {
    if (typeof document === 'undefined' || !document.body) return;
    let el = document.getElementById('bjPendPill');
    if (!html) { if (el) el.remove(); return; }
    if (!el) {
        el = document.createElement('div'); el.id = 'bjPendPill';
        el.style.cssText = 'position:fixed;right:10px;bottom:84px;z-index:2147483645;max-width:min(92vw,360px);padding:10px 14px;border-radius:12px;font:700 13px/1.4 Poppins,Arial,sans-serif;box-shadow:0 6px 20px rgba(0,0,0,.25);pointer-events:none;';
        document.body.appendChild(el);
    }
    el.style.background = kind === 'ok' ? '#166534' : kind === 'bad' ? '#b91c1c' : '#92400e';
    el.style.color = '#fff';
    el.innerHTML = html;
}
// 10 second tak chup (Firebase peeche se bhejta rehta hai); 10 second me na pahunche to saaf 'No internet'
function _bjPendCheck() {
    if (_bjInflight > 0) {
        _bjPendShown = true;
        const noNet = typeof navigator !== 'undefined' && navigator.onLine === false;
        _bjPendPill(`📵 ${noNet ? 'No internet' : 'Net nahi chal raha / bahut dheema'} — ${_bjInflight} entry abhi Firebase par nahi gayi.<br><span style="font-weight:600">Net aate hi apne-aap chali jayegi, tab tak doosre phone me nahi dikhegi. Ye page band mat karo, aur entry dobara mat karo.</span>`, 'bad');
        _bjPendTimer = setTimeout(_bjPendCheck, 2000);
    }
}
function _bjTrack(p) {
    if (_bjInflight === 0) _bjPendSince = Date.now();
    _bjInflight++;
    clearTimeout(_bjPendTimer); _bjPendTimer = setTimeout(_bjPendCheck, 10000);
    const done = () => {
        _bjInflight = Math.max(0, _bjInflight - 1);
        if (_bjInflight === 0) {
            clearTimeout(_bjPendTimer);
            if (_bjPendShown) { _bjPendShown = false; _bjPendPill('✓ Sab entry Firebase par pahunch gayi', 'ok'); setTimeout(() => { if (!_bjInflight) _bjPendPill(''); }, 2500); }
        }
    };
    p.then(done, done);
    return p;
}
// Page band karte waqt entry atki ho to browser poochhe
if (typeof window !== 'undefined') {
    window.addEventListener('beforeunload', e => { if (_bjInflight > 0) { e.preventDefault(); e.returnValue = ''; return ''; } });
    // Pichhli baar ki atki entry (browser ne sambhal ke rakhi thi) - khulte hi batao, jaate hi 'pahunch gayi'
    window.addEventListener('load', () => {
        try {
            if (typeof db === 'undefined' || typeof db.waitForPendingWrites !== 'function') return;
            let shown = false;
            const t = setTimeout(() => { shown = true; _bjPendPill('📵 Pichhli entry abhi Firebase par nahi gayi thi — net aate hi bhej denge, page khula rakho aur entry dobara mat karo', 'bad'); }, 10000);
            db.waitForPendingWrites().then(() => { clearTimeout(t); if (shown && !_bjInflight) { _bjPendPill('✓ Pichhli entry Firebase par pahunch gayi', 'ok'); setTimeout(() => { if (!_bjInflight) _bjPendPill(''); }, 3000); } }).catch(() => clearTimeout(t));
        } catch (e) {}
    });
}

async function addItem(storeName, data) {
    if (!data) throw new Error("No data provided to addItem");
    if (_bjSmBlock(storeName, 'write')) throw new Error('Salesman ko ye kaam allowed nahi: ' + storeName);
    if (window.BJ_SALESMAN && !data.salesmanEmail) { // kisne kiya
        data.salesmanName = window.BJ_SALESMAN.name; data.salesmanEmail = window.BJ_SALESMAN.email;
    }
    if (data.id === undefined || data.id === null || data.id === '') await _assignShortNo(storeName, data);
    if (storeName === 'customers' && (data.id === undefined || data.id === null || data.id === '')) {
        await _checkDuplicateCustomerMobile(data);
    }
    await _applyDayLockGuard(storeName, data);
    
    // Safely check if data.id exists before calling toString()
    const id = (data.id !== undefined && data.id !== null && data.id !== "") 
        ? data.id.toString() 
        : Date.now().toString();
        
    data.id = id;
    if (storeName === 'inventory') await _bjInvPhotoOut(id, data);
    await _bjTrack(db.collection(storeName).doc(id).set(data));
    // Kanoon wali chetawani (sirf dikhati hai, kuch rokti nahi)
    if (!window.BJ_SALESMAN) { try { await _complianceWarnings(storeName, data); } catch (e) { console.warn('compliance check', e); } }

    // Dukaan ka camera: entry hone par 30 second ka clip (sirf APK me, aur jab camera juda ho)
    try { _camSnap(storeName, data, id); } catch (e) {}
    try { _bjCatAfterWrite(storeName, id); } catch (e) {}
    return id;
}

// ===================== KANOON CHETAWANI (₹2 lakh cash, PAN, Jangad) =====================
const _CASH_LIMIT = 200000;
function _showComplianceBanner(html) {
    try {
        let box = document.getElementById('bjComplianceBox');
        if (!box) {
            box = document.createElement('div');
            box.id = 'bjComplianceBox';
            box.style.cssText = 'position:fixed; top:70px; left:50%; transform:translateX(-50%); z-index:99999; width:min(94vw,520px); display:flex; flex-direction:column; gap:8px; font-family:Poppins,Arial,sans-serif;';
            document.body.appendChild(box);
        }
        const card = document.createElement('div');
        card.style.cssText = 'background:#fff7ed; border:2px solid #ea580c; border-left:8px solid #c2410c; color:#7c2d12; border-radius:10px; padding:12px 38px 12px 14px; box-shadow:0 8px 25px rgba(0,0,0,0.25); font-size:0.88rem; position:relative; line-height:1.45;';
        card.innerHTML = '<div style="font-weight:800; margin-bottom:3px;">⚠️ Chetawani</div>' + html +
            '<button style="position:absolute; top:6px; right:8px; border:none; background:none; font-size:1.3rem; cursor:pointer; color:#9a3412;" aria-label="Band karo">×</button>';
        card.querySelector('button').onclick = () => card.remove();
        box.appendChild(card);
    } catch (e) { console.warn(e); }
}
function _bjRs(v) { return '₹' + Math.round(v).toLocaleString('en-IN'); }
function _bjEsc(t) { return String(t == null ? '' : t).replace(/&/g, '&amp;').replace(/</g, '&lt;'); }
function _bjDayRange(dateLike) {
    const d = dateLike ? new Date(dateLike) : new Date();
    const base = isNaN(d) ? new Date() : d;
    const start = new Date(base.getFullYear(), base.getMonth(), base.getDate());
    const end = new Date(start); end.setDate(end.getDate() + 1);
    return [start.toISOString(), end.toISOString()];
}
async function _bjCustOfCashflow(cf, cache) {
    if (cf.customerId) return String(cf.customerId);
    if (cf.orderId) {
        const k = 'o:' + cf.orderId;
        if (!(k in cache)) { const o = await getItem('orders', cf.orderId); cache[k] = o && o.customerId ? String(o.customerId) : null; }
        if (cache[k]) return cache[k];
    }
    if (cf.refId || cf.saleId) {
        const sid = cf.refId || cf.saleId, k = 's:' + sid;
        if (!(k in cache)) { const sl = await getItem('sales', sid); cache[k] = sl && sl.customerId ? String(sl.customerId) : null; }
        if (cache[k]) return cache[k];
    }
    const m = String(cf.note || '').match(/Bill #(\S+)/);
    if (m) {
        const k = 'i:' + m[1];
        if (!(k in cache)) {
            const snap = await db.collection('sales').where('invoiceNo', '==', m[1]).limit(1).get();
            cache[k] = (!snap.empty && snap.docs[0].data().customerId) ? String(snap.docs[0].data().customerId) : null;
        }
        if (cache[k]) return cache[k];
    }
    return null;
}
async function _bjCustName(cid) {
    if (!cid) return '';
    try { const c = await getItem('customers', cid); return c ? (c.name || '') : ''; } catch (e) { return ''; }
}
async function _complianceWarnings(storeName, data) {
    if (typeof document === 'undefined') return;

    // 1. Ek customer se ek din me ₹2 lakh ya zyada CASH (Section 269ST)
    if (storeName === 'cashflow' && String(data.type || '').toUpperCase() === 'IN' && String(data.mode || '').toLowerCase() === 'cash'
        && !String(data.category || '').toLowerCase().includes('contra') && !data.isCashMilanAdj) {
        const cache = {};
        const cid = await _bjCustOfCashflow(data, cache);
        if (!cid) return;
        const [from, to] = _bjDayRange(data.date);
        const snap = await db.collection('cashflow').where('date', '>=', from).where('date', '<', to).get();
        let total = 0;
        for (const doc of snap.docs) {
            const cf = doc.data();
            if (String(cf.type || '').toUpperCase() !== 'IN' || String(cf.mode || '').toLowerCase() !== 'cash') continue;
            if (String(cf.category || '').toLowerCase().includes('contra')) continue;
            if ((await _bjCustOfCashflow(cf, cache)) === cid) total += Math.abs(parseFloat(cf.amount) || 0);
        }
        if (total >= _CASH_LIMIT) {
            const nm = await _bjCustName(cid);
            _showComplianceBanner(`<b>${_bjEsc(nm || 'Is customer')}</b> se aaj kul <b>${_bjRs(total)} CASH</b> ho gaya.<br>
                ₹2 lakh ya usse zyada cash ek vyakti se ek din me lena mana hai (Section 269ST), jurmana utni hi raqam ka lag sakta hai. Baaki paisa UPI / Bank se lein.`);
        }
        return;
    }

    // 2. ₹2 lakh+ bill / order par PAN (Rule 114B) + 3. HUID
    if (storeName === 'sales' || storeName === 'orders') {
        if (storeName === 'orders' && data.jobType && data.jobType !== 'Order') return;
        const total = parseFloat(data.grandTotal || data.estAmount || data.total) || 0;
        if (total >= _CASH_LIMIT) {
            let cust = null;
            if (data.customerId) { try { cust = await getItem('customers', data.customerId); } catch (e) {} }
            const pan = cust ? String(cust.pan || '').trim() : '';
            if (!pan) {
                _showComplianceBanner(`${storeName === 'orders' ? 'Order' : 'Bill'} <b>${_bjRs(total)}</b> ka hai${cust && cust.name ? ' (' + _bjEsc(cust.name) + ')' : ''}, par customer ka <b>PAN nahi</b> hai.<br>
                    ₹2 lakh ya usse upar ki kharid par PAN lena zaroori hai (Rule 114B). PAN na ho to <b>Form 97</b> bharwa lein. PAN Customers page me jod dein.`);
            }
        }
        if (storeName === 'sales') {
            const onJ = [];
            for (const i of (data.items || [])) {
                if (i.isOldGold || !i.id || /^(manual_|qs_item_)/.test(String(i.id)) || ['CUSTOM', 'QS-GOLD', 'QS-SILVER'].includes(String(i.barcode))) continue;
                try { const inv = await getItem('inventory', i.id); if (inv && inv.onJangad) onJ.push(`${i.category || inv.category || 'Item'} ${inv.barcode || ''} — ${inv.onJangad.party} (${inv.onJangad.no})`); } catch (e) {}
            }
            if (onJ.length) {
                _showComplianceBanner(`Ye maal abhi <b>Jangad pe bahar</b> hai, phir bhi bill bana:<br>${onJ.map(_bjEsc).join('<br>')}<br>Agar party ne rakh liya hai to Jangad page par <b>"Unhone rakh liya"</b> daba dein.`);
            }
            // HUID: ab bill banate waqt hi bharne ka dabba aata hai (bill-print.js askMissingHuid), yahan chetawani nahi
        }
    }
}

// Phone der tak band / background me raha to login ka token purana ho jata hai aur Firebase
// "Missing or insufficient permissions" bol deta hai. Aisa ho to naya token lekar EK baar dobara padho.
async function _bjAuthRetry(run) {
    try { return await run(); }
    catch (e) {
        if (!e || e.code !== 'permission-denied') throw e;
        let u = null;
        try {
            const au = firebase.auth();
            u = au.currentUser || await new Promise(r => {
                let un = null;
                un = au.onAuthStateChanged(x => { if (un) un(); r(x); });
                setTimeout(() => r(au.currentUser), 4000);
            });
            if (u) await u.getIdToken(true);
        } catch (_) {}
        if (!u) throw e;
        return await run();
    }
}

// ─── PHONE-FIRST: har khaata ek baar padho, phir Firebase se sirf BADLAV (live) ─────────────
// getAllItems     = hamesha Firebase se mila hua (taaza) data. Pehli baar net ka intezaar, uske baad isi page me turant.
// getAllItemsFast = sirf DIKHANE ke liye: phone/laptop me rakha data turant; taaza aate hi bjOnDataChange batata hai.
//                   Hisaab/number/lock jaisa koi kaam isse mat karo - uske liye getAllItems ya bjWhenFresh.
const _BJL = {};
const _bjChangeCbs = [];
let _bjChgT = 0;
const _bjChgSet = new Set();
function _bjLiveOk(store) {
    try { return typeof db.collection(store).onSnapshot === 'function'; } catch (e) { return false; }
}
function _bjChanged(store) {
    _bjChgSet.add(store);
    clearTimeout(_bjChgT);
    _bjChgT = setTimeout(() => {
        const list = [..._bjChgSet]; _bjChgSet.clear();
        _bjChangeCbs.forEach(cb => { try { cb(list); } catch (e) { console.warn('[DB] data change cb', e); } });
    }, 600);
}
function _bjLive(store) {
    let L = _BJL[store];
    if (L) return L;
    L = _BJL[store] = { store, snap: null, fresh: false, usedCache: false, waiters: [], t0: Date.now(), tFirst: 0, tFresh: 0 };
    const settle = () => {
        L.waiters = L.waiters.filter(w => {
            if (w.fresh ? L.fresh : !!L.snap) { w.done = true; w.res(); return false; }
            return true;
        });
    };
    L.unsub = db.collection(store).onSnapshot({ includeMetadataChanges: true }, snap => {
        const was = L.fresh;
        L.snap = snap;
        L.fresh = !snap.metadata.fromCache;
        if (!L.tFirst) L.tFirst = Date.now() - L.t0;
        if (L.fresh && !L.tFresh) L.tFresh = Date.now() - L.t0;
        if (L.fresh && !snap.metadata.hasPendingWrites) { try { localStorage.setItem('bj_lc_' + store, String(snap.size)); } catch (e) {} }
        settle();
        // Page ko batao: (1) pehle purana (cache) dikhaya tha aur ab taaza aa gaya, ya (2) doosre device ka badlav aaya.
        // Apni hi entry (hasPendingWrites) par nahi - page wo khud dobara banata hai.
        if (L.fresh && !snap.metadata.hasPendingWrites && ((!was && L.usedCache) || (was && snap.docChanges().length))) _bjChanged(store);
        _bjSpeedDraw();
    }, err => {
        if (_BJL[store] === L) delete _BJL[store];
        const ws = L.waiters; L.waiters = [];
        ws.forEach(w => { w.done = true; w.rej(err); });
    });
    return L;
}
function _bjWait(L, fresh) {
    if (fresh ? L.fresh : L.snap) return Promise.resolve();
    return new Promise((res, rej) => {
        const w = { fresh, res, rej, done: false };
        L.waiters.push(w);
        if (!fresh) return;
        // Net nahi / bahut der: jo phone me rakha hai wahi (Firebase ka get() bhi offline me yahi karta hai)
        const fall = () => {
            if (w.done || !L.snap) return;
            if (L.snap.empty && navigator.onLine === false) { w.done = true; L.waiters = L.waiters.filter(x => x !== w); rej(new Error('Net nahi hai aur phone me ' + L.store + ' ka data nahi')); return; }
            w.done = true; L.waiters = L.waiters.filter(x => x !== w); L.stale = true; res();
        };
        if (navigator.onLine === false) setTimeout(fall, 300);
        window.addEventListener('offline', () => setTimeout(fall, 300), { once: true });
        setTimeout(fall, 20000);
    });
}
const _bjDocs = snap => snap.docs.map(d => d.data({ serverTimestamps: 'estimate' }));

async function getAllItems(storeName) {
    if (_bjSmBlock(storeName, 'read')) return [];
    if (!_bjLiveOk(storeName)) {
        const snapshot = await _bjAuthRetry(() => db.collection(storeName).get());
        return snapshot.docs.map(doc => doc.data());
    }
    return _bjAuthRetry(async () => {
        const L = _bjLive(storeName);
        await _bjWait(L, true);
        return _bjDocs(L.snap);
    });
}
async function getAllItemsFast(storeName) {
    if (_bjSmBlock(storeName, 'read')) return [];
    if (!_bjLiveOk(storeName)) return getAllItems(storeName);
    return _bjAuthRetry(async () => {
        const L = _bjLive(storeName);
        await _bjWait(L, false);
        // phone me kuch nahi: net ka intezaar - par jo khaata pichhli baar Firebase par bhi khaali tha, wo khaali hi maano
        let wasEmpty = false; try { wasEmpty = localStorage.getItem('bj_lc_' + storeName) === '0'; } catch (e) {}
        if (!L.fresh && L.snap.empty && !wasEmpty) await _bjWait(L, true);
        if (!L.fresh) L.usedCache = true;
        return _bjDocs(L.snap);
    });
}
// Kai khaate ek saath shuru (ek-ek karke intezaar nahi)
function bjPrefetch(stores) { (stores || []).forEach(s => { try { if (!_bjSmBlock(s, 'read') && _bjLiveOk(s)) _bjLive(s); } catch (e) {} }); }
// Jo khaate is page par khule hain, sab Firebase se mil gaye?
function bjAllFresh(stores) { return (stores || Object.keys(_BJL)).every(s => { const L = _BJL[s]; return !L || L.fresh; }); }
async function bjWhenFresh(stores) {
    const list = (stores || Object.keys(_BJL)).map(s => _BJL[s]).filter(Boolean);
    await Promise.all(list.map(L => _bjWait(L, true)));
}
function bjOnDataChange(cb) { if (typeof cb === 'function') _bjChangeCbs.push(cb); }
window.getAllItemsFast = getAllItemsFast; window.bjPrefetch = bjPrefetch; window.bjAllFresh = bjAllFresh;
window.bjWhenFresh = bjWhenFresh; window.bjOnDataChange = bjOnDataChange;

// ?speed=1 -> neeche kona: har khaate ke kitne record, phone se kitni der, Firebase se kitni der (?speed=0 band)
function _bjSpeedOn() {
    try {
        const q = new URLSearchParams(location.search).get('speed');
        if (q === '1') localStorage.setItem('bj_speed', '1'); else if (q === '0') localStorage.removeItem('bj_speed');
        return localStorage.getItem('bj_speed') === '1';
    } catch (e) { return false; }
}
let _bjSpeedT = 0;
function _bjSpeedDraw() {
    if (_bjSpeedDraw.on === undefined) _bjSpeedDraw.on = _bjSpeedOn();
    if (!_bjSpeedDraw.on || _bjSpeedT) return;
    _bjSpeedT = setTimeout(() => {
        _bjSpeedT = 0;
        if (!document.body) return;
        let box = document.getElementById('bjSpeedBox');
        if (!box) {
            box = document.createElement('div'); box.id = 'bjSpeedBox';
            box.style.cssText = 'position:fixed;left:6px;bottom:6px;z-index:2147483646;background:rgba(15,23,42,.92);color:#e2e8f0;font:11px/1.35 monospace;padding:6px 8px;border-radius:8px;max-height:45vh;overflow:auto;pointer-events:none;';
            document.body.appendChild(box);
        }
        const rows = Object.values(_BJL).sort((a, b) => (b.tFresh || 0) - (a.tFresh || 0)).map(L =>
            `${L.store.padEnd(17)} ${String(L.snap ? L.snap.size : '-').padStart(5)}  phone ${L.tFirst ? (L.tFirst / 1000).toFixed(1) + 's' : '…'}  net ${L.tFresh ? (L.tFresh / 1000).toFixed(1) + 's' : '…'}`);
        box.innerHTML = '<b>⚡ khaata | record | phone se | Firebase se</b><br>' + rows.join('<br>');
    }, 250);
}

async function getItem(storeName, id) {
    if (id === undefined || id === null) return null;
    if (_bjSmBlock(storeName, 'read')) return null;
    
    const doc = await _bjAuthRetry(() => db.collection(storeName).doc(id.toString()).get());
    return doc.exists ? doc.data() : null;
}

// 🚀 FIXED: Now supports both 2 arguments (storeName, data) AND 3 arguments (storeName, id, data)
// ─── STOCK PHOTO: record ke andar nahi, alag 'photos' khaane me (record me sirf ~4 KB ki chhoti jhalak) ───
// Pehle har stock item me photo DO baar (image + imageUrl, ~150-250 KB) thi, aur har page stock padhte waqt
// saari photo download karta tha. Ab kisi bhi page se photo save ho, yahin se apne-aap alag chali jaati hai.
const _BJ_INV_PH = id => 'inv_photo_' + String(id);
const _bjIsImg = v => typeof v === 'string' && v.startsWith('data:image');
const _BJ_PH_KEYS = ['image', 'imageUrl', 'imageLink', 'photo'];
const _bjInvPhCache = {};
function _bjThumb(dataUrl, max, q) {
    return new Promise(resolve => {
        try {
            if (typeof Image === 'undefined' || typeof document === 'undefined') return resolve('');
            const img = new Image();
            img.onload = () => {
                try {
                    const r = Math.min(1, (max || 160) / Math.max(img.width || 1, img.height || 1));
                    const c = document.createElement('canvas');
                    c.width = Math.max(1, Math.round(img.width * r)); c.height = Math.max(1, Math.round(img.height * r));
                    c.getContext('2d').drawImage(img, 0, 0, c.width, c.height);
                    resolve(c.toDataURL('image/jpeg', q || 0.6));
                } catch (e) { resolve(''); }
            };
            img.onerror = () => resolve('');
            img.src = dataUrl;
        } catch (e) { resolve(''); }
    });
}
// addItem / updateItem ('inventory') ke andar: data me photo ho to alag karo; dono khaali bheje to photo hatao
async function _bjInvPhotoOut(id, data) {
    if (!data || typeof data !== 'object' || id === undefined || id === null || id === '') return;
    const full = _BJ_PH_KEYS.map(k => data[k]).find(_bjIsImg);
    if (!full) {
        if (data.image === '' && data.imageUrl === '' && !('photoRef' in data)) { data.photoRef = false; data.photoThumb = ''; data.photoSig = ''; delete _bjInvPhCache[String(id)]; }
        return;
    }
    try {
        await db.collection('photos').doc(_BJ_INV_PH(id)).set({ id: _BJ_INV_PH(id), kind: 'inv_photo', refId: String(id), data: full, savedAt: new Date().toISOString() });
    } catch (e) { console.warn('[photo] stock photo alag nahi hui, record me hi rakhi', e); return; }
    _bjInvPhCache[String(id)] = full;
    _BJ_PH_KEYS.forEach(k => { if (_bjIsImg(data[k])) data[k] = ''; });
    data.photoRef = true;
    data.photoThumb = (await _bjThumb(full, 160, 0.6)) || '';
    data.photoSig = _bjCatSig(full);
}
// Dikhane ke liye (list / chhota): asli photo record me ho to wahi, warna chhoti jhalak
function bjInvPhotoSrc(it) { if (!it) return ''; return String(it.image || it.imageUrl || it.imageLink || it.photo || it.photoThumb || ''); }
function bjInvHasPhoto(it) { return !!(it && (it.image || it.imageUrl || it.imageLink || it.photo || it.photoRef)); }
// Poori photo (zoom / copy / grahak page): alag khaane se, ek baar laakar yaad
async function bjInvPhoto(it) {
    if (!it) return '';
    const v = it.image || it.imageUrl || it.imageLink || it.photo || '';
    if (v) return String(v);
    if (!it.photoRef) return '';
    const k = String(it.id);
    if (_bjInvPhCache[k]) return _bjInvPhCache[k];
    try {
        const d = await db.collection('photos').doc(_BJ_INV_PH(k)).get();
        const x = d.exists ? ((d.data() || {}).data || '') : '';
        if (x) _bjInvPhCache[k] = x;
        return x || it.photoThumb || '';
    } catch (e) { console.warn('[photo] stock photo nahi mili', e); return it.photoThumb || ''; }
}
window.bjInvPhoto = bjInvPhoto; window.bjInvPhotoSrc = bjInvPhotoSrc; window.bjInvHasPhoto = bjInvHasPhoto;

async function updateItem(storeName, param1, param2) {
    let id;
    let data;

    if (param2 !== undefined) {
        // Called from employees.html: updateItem('employees', id, data)
        id = param1;
        data = param2;
    } else {
        // Called from other legacy pages: updateItem('storeName', data)
        data = param1;
        id = data.id || data.key;
    }

    if (id === undefined || id === null) {
        throw new Error("Cannot update: Document ID is missing.");
    }
    if (_bjSmBlock(storeName, 'write')) throw new Error('Salesman ko ye kaam allowed nahi: ' + storeName);
    if (storeName === 'cashflow') {
        const old = await db.collection(storeName).doc(id.toString()).get();
        await _cashflowLockBlock(storeName, old.exists ? old.data() : null, data);
    }
    if (storeName === 'inventory') await _bjInvPhotoOut(id, data);

    await _bjTrack(db.collection(storeName).doc(id.toString()).set(data, { merge: true }));
    try { _bjCatAfterWrite(storeName, id); } catch (e) {}
    return true;
}

async function deleteItem(storeName, id) {
    if (id === undefined || id === null) throw new Error("Cannot delete: Document ID is missing.");
    if (_bjSmBlock(storeName, 'delete')) throw new Error('Salesman delete nahi kar sakta');
    if (storeName === 'cashflow') {
        const old = await db.collection(storeName).doc(id.toString()).get();
        await _cashflowLockBlock(storeName, old.exists ? old.data() : null, null);
    }
    
    await _bjTrack(db.collection(storeName).doc(id.toString()).delete());
    try { _bjCatAfterWrite(storeName, id); } catch (e) {}
    return true;
}

async function getSetting(key) {
    if (key === undefined || key === null) return null;
    
    const doc = await db.collection('settings').doc(key.toString()).get();
    return doc.exists ? doc.data().value : null;
}

async function generateBarcode(prefix) {
    const items = await getAllItems('inventory');
    const catItems = items.filter(i => i.barcode && i.barcode.startsWith(prefix));
    let maxNum = 0;
    
    catItems.forEach(item => {
        const suffix = item.barcode.substring(prefix.length);
        const match = suffix.match(/^\d+/);
        if (match) {
            const numPart = parseInt(match[0], 10);
            if (!isNaN(numPart) && numPart > maxNum) maxNum = numPart;
        }
    });
    
    return `${prefix}${String(maxNum + 1).padStart(3, '0')}`;
}

// ===================== GRAHAK CATALOG (shop.html) =====================
// Grahak wala page kabhi 'inventory' nahi padhta. Photo wale stock item ki sirf
// khuli jaankari (photo, naam, category, karat, wajan) alag 'catalog' khaane me
// copy hoti hai. Kharid daam, HUID, party wagaira kabhi copy nahi hote.
// Bik gaya / hata / photo hati = catalog se apne-aap hat jata hai.
const BJ_CAT = 'catalog', BJ_CAT_PH = 'catalog_photos', BJ_PUB = 'shop_public';
window.BJ_CAT_STATE = { denied: false, lastErr: '' };
let _bjCatRates = null, _bjCatRatesAt = 0;

function _bjCatPhoto(it) {
    const v = it.image || it.imageUrl || it.imageLink || it.photo || '';
    return (typeof v === 'string' && (v.startsWith('data:image') || /^https:\/\//.test(v))) ? v : '';
}
function _bjCatShow(it) {
    if (!it || !(_bjCatPhoto(it) || it.photoRef || (it.aiPhoto && it.aiSig))) return false;
    if (String(it.status || 'stock') !== 'stock') return false;
    if (it.onJangad) return false;
    const c = String(it.category || '').toUpperCase(), b = String(it.barcode || '').toUpperCase();
    if (c === 'MIX' || c === 'FINE' || c.includes('LOOSE') || c.includes('BULK') || b.startsWith('LOOSE') || b.includes('MIX')) return false;
    const w = parseFloat(it.netWt !== undefined && it.netWt !== '' ? it.netWt : (it.grossWt || it.weight)) || 0;
    return w > 0;
}
// Karat se kaunsa bhav lagega: g24 / g22 / g18 / s999 / s925, ya base x pct
function _bjCatPurity(it, rates) {
    const p = String(it.purity || '').toUpperCase().trim();
    const c = String(it.category || '').toUpperCase(), b = String(it.barcode || '').toUpperCase();
    const n = (String(it.name || '') + ' ' + String(it.subFolder || '')).toUpperCase();
    const m = String(it.metal || '').toUpperCase();
    const cs = (rates && Array.isArray(rates.customSilverPurities)) ? rates.customSilverPurities : [];
    const cg = (rates && Array.isArray(rates.customPurities)) ? rates.customPurities : [];
    let silver = m === 'SILVER';
    if (!silver && m !== 'GOLD') {
        silver = /SIL|CHANDI|92\.5/.test(p) || /SILVER|CHANDI|PAYAL/.test(c) || b.includes('SIL') || /SILVER|CHANDI|PAYAL|BICHHIYA/.test(n)
            || cs.some(x => String(x.name).toUpperCase() === p || String(x.pct) + '%' === p);
    }
    const pctOf = () => { const x = parseFloat(p.replace('%', '')); return p.includes('%') && x > 0 && x <= 100 ? x : 0; };
    if (silver) {
        if (/92\.?5/.test(p)) return { metal: 'Silver', rk: 's925', label: '92.5 Silver' };
        const cx = cs.find(x => String(x.name).toUpperCase() === p);
        if (cx) return { metal: 'Silver', rk: 's999', pct: parseFloat(cx.pct) || 0, label: 'Silver ' + cx.pct + '%' };
        const x = pctOf();
        if (x && x < 99) return { metal: 'Silver', rk: 's999', pct: x, label: 'Silver ' + x + '%' };
        return { metal: 'Silver', rk: 's999', label: 'Silver 99.9' };
    }
    if (p.includes('22')) return { metal: 'Gold', rk: 'g22', label: '22K' };
    if (p.includes('18')) return { metal: 'Gold', rk: 'g18', label: '18K' };
    if (p.includes('24') || p.includes('999') || p.includes('995')) return { metal: 'Gold', rk: 'g24', label: '24K' };
    const cx = cg.find(x => String(x.name).toUpperCase() === p);
    if (cx) return { metal: 'Gold', rk: 'g24', pct: parseFloat(cx.pct) || 0, label: cx.name };
    const x = pctOf();
    if (x) return { metal: 'Gold', rk: 'g24', pct: x, label: x + '%' };
    if (/^\d{2}K$/.test(p)) { const k = parseInt(p, 10); if (k > 0 && k <= 24) return { metal: 'Gold', rk: 'g24', pct: +(k / 24 * 100).toFixed(2), label: p }; }
    return { metal: 'Gold', rk: '', label: p || '-' };
}
function _bjCatResize(src, max, q) {
    return new Promise(resolve => {
        if (typeof document === 'undefined' || !src) return resolve('');
        const img = new Image();
        img.crossOrigin = 'anonymous';
        img.onload = () => {
            try {
                const r = Math.min(1, max / Math.max(img.width || 1, img.height || 1));
                const cv = document.createElement('canvas');
                cv.width = Math.max(1, Math.round(img.width * r)); cv.height = Math.max(1, Math.round(img.height * r));
                cv.getContext('2d').drawImage(img, 0, 0, cv.width, cv.height);
                resolve(cv.toDataURL('image/jpeg', q));
            } catch (e) { resolve(''); }
        };
        img.onerror = () => resolve('');
        img.src = src;
    });
}
function _bjCatSig(s) { s = String(s || ''); return s.length + ':' + s.slice(-40); }
function _bjCatDenied(e) {
    if (e && e.code === 'permission-denied') { window.BJ_CAT_STATE.denied = true; window.BJ_CAT_STATE.lastErr = 'rules'; }
    else window.BJ_CAT_STATE.lastErr = String((e && e.message) || e || '');
}
async function _bjCatGetRates() {
    if (_bjCatRates && Date.now() - _bjCatRatesAt < 60000) return _bjCatRates;
    try { _bjCatRates = (await getSetting('gold_rates')) || {}; _bjCatRatesAt = Date.now(); } catch (e) { _bjCatRates = _bjCatRates || {}; }
    return _bjCatRates;
}
function _bjCatPublicOf(it, rates) {
    const pu = _bjCatPurity(it, rates);
    const n3 = v => +((parseFloat(v) || 0).toFixed(3));
    const gross = n3(it.grossWt || it.weight || it.netWt);
    const net = n3(it.netWt !== undefined && it.netWt !== '' ? it.netWt : gross);
    const d = {
        id: String(it.id), tag: String(it.barcode || ''), name: String(it.name || it.category || ''),
        category: String(it.category || 'Other'), metal: pu.metal, karat: pu.label, rk: pu.rk,
        grossWt: gross, netWt: net, pieces: parseInt(it.pieces, 10) || 1
    };
    if (pu.pct) d.pct = pu.pct;
    return d;
}
// Ek item ko catalog me lao / hatao. Kabhi error nahi phenkta (bill/stock ka kaam na ruke).
async function bjCatalogSyncItem(id, item, existing) {
    if (id === undefined || id === null || id === '') return 'skip';
    id = String(id);
    try {
        const it = item || await getItem('inventory', id);
        if (!it || !_bjCatShow(it)) {
            const had = existing !== undefined ? !!existing : (await db.collection(BJ_CAT).doc(id).get()).exists;
            if (had) { await db.collection(BJ_CAT).doc(id).delete(); await db.collection(BJ_CAT_PH).doc(id).delete(); return 'removed'; }
            return 'skip';
        }
        const rates = await _bjCatGetRates();
        const pub = _bjCatPublicOf(Object.assign({ id }, it), rates);
        let photo = _bjCatPhoto(it);
        // photo alag khaane me ho to: pehchaan (sig) record se, photo sirf zaroorat par laao
        const refSig = () => it.photoSig || ('ref:' + String(it.photoAt || ''));
        // Malik ne AI photo daali ho to grahak ko wahi dikhe (asli nahi)
        let sig = it.aiPhoto && it.aiSig ? 'ai:' + it.aiSig : (photo ? _bjCatSig(photo) : (it.photoRef ? refSig() : ''));
        const cur = existing !== undefined ? existing : ((await db.collection(BJ_CAT).doc(id).get()).data() || null);
        const same = cur && cur.phSig === sig && cur.thumb && ['tag', 'name', 'category', 'metal', 'karat', 'rk', 'grossWt', 'netWt', 'pieces', 'pct'].every(k => (cur[k] === undefined ? null : cur[k]) === (pub[k] === undefined ? null : pub[k]));
        if (same) return 'same';
        // Model + gehna (Gemini wali photo ke do hisse): pehle model, fir gehna
        let photo2 = '';
        if ((!cur || cur.phSig !== sig || !cur.thumb) && sig.startsWith('ai:')) {
            let x = {};
            try { const d = await db.collection('photos').doc('inv_ai_' + id).get(); x = d.exists ? (d.data() || {}) : {}; } catch (e) {}
            if (/^data:image/.test(String(x.data || ''))) { photo = x.data; if (/^data:image/.test(String(x.data2 || ''))) photo2 = x.data2; }
            else sig = photo ? _bjCatSig(photo) : (it.photoRef ? refSig() : '');
        }
        if ((!cur || cur.phSig !== sig || !cur.thumb) && !photo && it.photoRef) photo = _bjCatPhoto({ image: await bjInvPhoto(Object.assign({ id }, it)) });
        if (!cur || cur.phSig !== sig || !cur.thumb) {
            const thumb = await _bjCatResize(photo, 420, 0.7);
            if (!thumb) return 'skip';
            let full = photo.length > 350000 ? await _bjCatResize(photo, 1000, 0.8) : photo;
            if (!full) full = thumb;
            let thumb2 = '', full2 = '';
            if (photo2) {
                thumb2 = (await _bjCatResize(photo2, 420, 0.7)) || '';
                full2 = photo2.length > 350000 ? ((await _bjCatResize(photo2, 1000, 0.8)) || thumb2) : photo2;
            }
            await db.collection(BJ_CAT_PH).doc(id).set({ id, data: full, data2: full2, savedAt: new Date().toISOString() });
            pub.thumb = thumb; pub.thumb2 = thumb2; pub.phSig = sig;
        } else { pub.thumb = cur.thumb; pub.thumb2 = cur.thumb2 || ''; pub.phSig = sig; }
        pub.addedAt = (cur && cur.addedAt) || it.addedDate || new Date().toISOString();
        pub.updatedAt = new Date().toISOString();
        await db.collection(BJ_CAT).doc(id).set(pub);
        window.BJ_CAT_STATE.denied = false;
        return cur ? 'updated' : 'added';
    } catch (e) { _bjCatDenied(e); console.warn('[catalog] item sync', id, e); return 'error'; }
}
const _bjCatQ = {};
function _bjCatQueue(id) {
    if (id === undefined || id === null || id === '' || typeof window === 'undefined') return;
    const k = String(id);
    clearTimeout(_bjCatQ[k]);
    _bjCatQ[k] = setTimeout(() => { delete _bjCatQ[k]; bjCatalogSyncItem(k); }, 1500);
}
// Bhav / WhatsApp number / making: grahak page ke liye khuli jaankari
async function bjCatalogPushInfo() {
    if (window.BJ_SALESMAN) return false;
    try {
        const r = (await getSetting('gold_rates')) || {};
        const s = (await getSetting('shop_catalog')) || {};
        const f = v => parseFloat(v) || 0;
        const r24 = f(r.rate24k);
        const rs = f(r.rateSilver);
        const info = {
            shopName: String(s.shopName || 'Bharti Jewellers'), city: String(s.city || 'Kharghar'),
            whatsapp: String(s.whatsapp || '').replace(/\D/g, ''),
            makingPct: s.makingPct === undefined || s.makingPct === '' ? 10 : f(s.makingPct), gstPct: 3,
            rates: {
                g24: +(r24 / 10).toFixed(2), g22: +((f(r.rate22k) || r24 * 0.9166) / 10).toFixed(2), g18: +((f(r.rate18k) || r24 * 0.75) / 10).toFixed(2),
                s999: +(rs / 1000).toFixed(3), s925: +((f(r.rateSilver925) || rs * 0.925) / 1000).toFixed(3)
            },
            ratesAt: String(r.updatedAt || ''), updatedAt: new Date().toISOString()
        };
        await db.collection(BJ_PUB).doc('info').set(info);
        window.BJ_CAT_STATE.denied = false;
        return true;
    } catch (e) { _bjCatDenied(e); console.warn('[catalog] info', e); return false; }
}
// Pura milan: saare photo wale stock item catalog me, baaki hatao. onStep(done, total)
async function bjCatalogSyncAll(onStep) {
    const res = { added: 0, updated: 0, removed: 0, same: 0, error: 0, shown: 0 };
    if (window.BJ_SALESMAN) return res;
    await bjCatalogPushInfo();
    let cat = {};
    try { (await db.collection(BJ_CAT).get()).docs.forEach(d => { cat[d.id] = d.data(); }); }
    catch (e) { _bjCatDenied(e); res.error++; return res; } // rules abhi nahi lage: stock padhne ki mehnat mat karo
    const inv = await getAllItems('inventory');
    const ids = new Set();
    let i = 0;
    for (const it of inv) {
        i++;
        if (it.id === undefined || it.id === null) continue;
        const id = String(it.id);
        if (_bjCatShow(it)) { ids.add(id); res.shown++; }
        if (!_bjCatShow(it) && !cat[id]) continue;
        const r = await bjCatalogSyncItem(id, it, cat[id] || null);
        if (res[r] !== undefined) res[r]++;
        if (onStep) try { onStep(i, inv.length); } catch (e) {}
    }
    for (const id of Object.keys(cat)) {
        if (ids.has(id)) continue;
        if (inv.some(x => String(x.id) === id)) continue; // upar sambhal liya
        try { await db.collection(BJ_CAT).doc(id).delete(); await db.collection(BJ_CAT_PH).doc(id).delete(); res.removed++; }
        catch (e) { _bjCatDenied(e); res.error++; }
    }
    try { localStorage.setItem('bj_cat_sync_at', String(Date.now())); } catch (e) {}
    return res;
}
function _bjCatAfterWrite(storeName, id) {
    if (storeName === 'inventory') _bjCatQueue(id);
    else if (storeName === 'settings' && (String(id) === 'gold_rates' || String(id) === 'shop_catalog')) {
        clearTimeout(_bjCatQ.__info); _bjCatRates = null;
        _bjCatQ.__info = setTimeout(() => { bjCatalogPushInfo(); }, 800);
    }
}
window.bjCatalogSyncItem = bjCatalogSyncItem;
window.bjCatalogSyncAll = bjCatalogSyncAll;
window.bjCatalogPushInfo = bjCatalogPushInfo;
// Malik ke Home page par har 3 ghante me ek baar chupchaap pura milan (koi aur raste se badla ho to bhi theek)
(function () {
    if (typeof window === 'undefined') return;
    const pg = window.location.pathname.split('/').pop();
    if (pg !== 'index.html' && pg !== '') return;
    firebase.auth().onAuthStateChanged(u => {
        if (!u || bjIsSalesmanEmail(u.email)) return;
        let last = 0; try { last = parseInt(localStorage.getItem('bj_cat_sync_at') || '0', 10) || 0; } catch (e) {}
        if (Date.now() - last < 3 * 3600 * 1000) return;
        setTimeout(() => { bjCatalogSyncAll().catch(e => console.warn('[catalog] milan', e)); }, 15000);
    });
})();
