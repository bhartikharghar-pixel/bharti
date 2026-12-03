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

// 4. Authentication Security Lock
firebase.auth().onAuthStateChanged((user) => {
    const currentPage = window.location.pathname.split('/').pop();
    if (!user) {
        if (currentPage !== 'login.html' && currentPage !== '') {
            window.location.href = 'login.html';
        }
    } else {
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

async function addItem(storeName, data) {
    if (!data) throw new Error("No data provided to addItem");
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
    return id;
}

async function getAllItems(storeName) {
    const snapshot = await db.collection(storeName).get();
    return snapshot.docs.map(doc => doc.data());
}

async function getItem(storeName, id) {
    if (id === undefined || id === null) return null;
    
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

    await db.collection(storeName).doc(id.toString()).set(data, { merge: true });
    return true;
}

async function deleteItem(storeName, id) {
    if (id === undefined || id === null) throw new Error("Cannot delete: Document ID is missing.");
    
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
