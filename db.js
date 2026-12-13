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
db.enablePersistence().catch((err) => {
    console.log("[DB] Offline mode info:", err.code);
});

// ─── SALESMAN: sirf Bill (sales.html) aur Loan (loans.html) ─────────────────
// Salesman ka login: mobile@bhartisales.in (Settings > Salesman se banta hai).
const BJ_SALES_DOMAIN = '@bhartisales.in';
const BJ_SM_PAGES = ['sales.html', 'loans.html', 'login.html', ''];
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
            if (/^(sales|loans)\.html/.test(href)) li.classList.add('bj-sm-allow');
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
async function _getLockedDays() {
    if (Date.now() - _lockCache.at < 20000) return _lockCache.days;
    try {
        const doc = await db.collection('settings').doc('cash_milan_history').get();
        const h = doc.exists ? (doc.data().value || {}) : {};
        _lockCache = { at: Date.now(), days: Object.keys(h).filter(k => h[k] && h[k].isLocked === true).sort() };
    } catch (e) {
        console.warn('[DB] lock list read failed', e);
    }
    return _lockCache.days;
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
        const [y, m, d] = day.split('-'); const [ty, tm, td] = target.split('-');
        const [ly, lm, ld] = lastLocked.split('-');
        const why = locked.includes(day)
            ? `🔒 ${d}/${m}/${y} ka din LOCK ho chuka hai (Day-End Cash Milan ho gaya).`
            : `🔒 ${d}/${m}/${y} ke baad ${ld}/${lm}/${ly} tak ka hisab LOCK ho chuka hai. Purani date par paise ki entry se locked hisab bigad jayega.`;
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
    await db.collection(storeName).doc(id).set(data);
    // Kanoon wali chetawani (sirf dikhati hai, kuch rokti nahi)
    if (!window.BJ_SALESMAN) { try { await _complianceWarnings(storeName, data); } catch (e) { console.warn('compliance check', e); } }

    // Dukaan ka camera: entry hone par 30 second ka clip (sirf APK me, aur jab camera juda ho)
    try { _camSnap(storeName, data, id); } catch (e) {}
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

async function getAllItems(storeName) {
    if (_bjSmBlock(storeName, 'read')) return [];
    const snapshot = await db.collection(storeName).get();
    return snapshot.docs.map(doc => doc.data());
}

async function getItem(storeName, id) {
    if (id === undefined || id === null) return null;
    if (_bjSmBlock(storeName, 'read')) return null;
    
    const doc = await db.collection(storeName).doc(id.toString()).get();
    return doc.exists ? doc.data() : null;
}

// 🚀 FIXED: Now supports both 2 arguments (storeName, data) AND 3 arguments (storeName, id, data)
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

    await db.collection(storeName).doc(id.toString()).set(data, { merge: true });
    return true;
}

async function deleteItem(storeName, id) {
    if (id === undefined || id === null) throw new Error("Cannot delete: Document ID is missing.");
    if (_bjSmBlock(storeName, 'delete')) throw new Error('Salesman delete nahi kar sakta');
    
    await db.collection(storeName).doc(id.toString()).delete();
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
