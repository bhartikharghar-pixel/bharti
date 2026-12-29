/**
 * Bharti Jewellers - OFFLINE Database Engine
 * Internet / Firebase ki zaroorat nahi. Saara data isi computer ke browser (IndexedDB) me rehta hai.
 * Baaki pages wahi functions use karte hain (addItem, getAllItems, getItem, updateItem, deleteItem, getSetting).
 */
const OFFLINE_MODE = true;

let _idbPromise = null;
function _idb() {
    if (_idbPromise) return _idbPromise;
    _idbPromise = new Promise((resolve, reject) => {
        const req = indexedDB.open('BhartiJewellersOffline', 1);
        req.onupgradeneeded = () => {
            const d = req.result;
            if (!d.objectStoreNames.contains('docs')) {
                const st = d.createObjectStore('docs', { keyPath: 'k' });
                st.createIndex('c', 'c', { unique: false });
            }
        };
        req.onsuccess = () => resolve(req.result);
        req.onerror = () => reject(req.error);
    });
    return _idbPromise;
}
function _idbReq(mode, fn) {
    return _idb().then(d => new Promise((resolve, reject) => {
        const tx = d.transaction('docs', mode);
        const st = tx.objectStore('docs');
        let out;
        const r = fn(st);
        if (r) r.onsuccess = () => { out = r.result; };
        tx.oncomplete = () => resolve(out);
        tx.onerror = () => reject(tx.error);
        tx.onabort = () => reject(tx.error);
    }));
}
const _clone = v => (v === undefined ? undefined : JSON.parse(JSON.stringify(v)));
function _isObj(v) { return v && typeof v === 'object' && !Array.isArray(v); }

function _docRef(coll, id) {
    const k = coll + '|' + String(id);
    return {
        id: String(id),
        async get() {
            const rec = await _idbReq('readonly', st => st.get(k));
            return { exists: !!rec, id: String(id), data: () => (rec ? _clone(rec.data) : undefined) };
        },
        async set(data, opts) {
            if (window.BJLic && BJLic.isReadonly()) { BJLic.blockedWrite(); throw new Error('Plan khatam: nayi entry band'); }
            let val = _clone(data);
            if (opts && opts.merge) {
                const rec = await _idbReq('readonly', st => st.get(k));
                if (rec && _isObj(rec.data)) val = Object.assign({}, rec.data, val);
            }
            await _idbReq('readwrite', st => st.put({ k, c: coll, id: String(id), data: val }));
            if (window.__bjAfterWrite) window.__bjAfterWrite(coll, String(id));
        },
        async update(data) { return this.set(data, { merge: true }); },
        async delete() {
            if (window.BJLic && BJLic.isReadonly()) { BJLic.blockedWrite(); throw new Error('Plan khatam: nayi entry band'); }
            await _idbReq('readwrite', st => st.delete(k));
            if (window.__bjAfterWrite) window.__bjAfterWrite(coll, String(id));
        }
    };
}
function _query(coll, filters) {
    return {
        where(field, op, val) { return _query(coll, filters.concat([[field, op, val]])); },
        orderBy() { return this; },
        limit() { return this; },
        doc(id) { return _docRef(coll, id); },
        async add(data) { const id = String(Date.now()); await _docRef(coll, id).set(data); return { id }; },
        onSnapshot() { return () => {}; },
        async get() {
            const recs = (await _idbReq('readonly', st => st.index('c').getAll(coll))) || [];
            let rows = recs.filter(r => filters.every(([f, op, v]) => {
                const x = r.data ? r.data[f] : undefined;
                if (op === '==') return String(x) === String(v);
                if (op === '!=') return String(x) !== String(v);
                if (op === 'in') return (v || []).map(String).includes(String(x));
                if (op === 'array-contains') return Array.isArray(x) && x.includes(v);
                if (op === '>') return x > v; if (op === '>=') return x >= v;
                if (op === '<') return x < v; if (op === '<=') return x <= v;
                return true;
            }));
            const docs = rows.map(r => ({ id: r.id, exists: true, data: () => _clone(r.data) }));
            return { docs, empty: docs.length === 0, size: docs.length, forEach: f => docs.forEach(f) };
        }
    };
}
const db = {
    collection: (name) => _query(name, []),
    enablePersistence: async () => {},
    batch() {
        const ops = [];
        return {
            set(ref, data, opts) { ops.push(() => ref.set(data, opts)); },
            update(ref, data) { ops.push(() => ref.update(data)); },
            delete(ref) { ops.push(() => ref.delete()); },
            async commit() { for (const op of ops) await op(); }
        };
    }
};
const dbPromise = Promise.resolve(db);

// ─── LOGIN (Settings me username/password lagaya ho tabhi) ───
function _bjLogin() { try { return JSON.parse(localStorage.getItem('bj_login') || 'null'); } catch (e) { return null; } }
function _bjUnlocked() { try { return sessionStorage.getItem('bj_unlocked') === '1'; } catch (e) { return false; } }
async function bjHash(text) {
    try {
        const buf = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(text));
        return Array.from(new Uint8Array(buf)).map(b => b.toString(16).padStart(2, '0')).join('');
    } catch (e) { // purane browser ke liye
        let h = 5381; for (let i = 0; i < text.length; i++) h = ((h << 5) + h + text.charCodeAt(i)) | 0; return 'x' + (h >>> 0).toString(16);
    }
}
const _bjPage = (window.location.pathname.split('/').pop() || 'index.html');
if (_bjPage !== 'login.html' && _bjLogin() && !_bjUnlocked()) window.location.replace('login.html');
if (_bjPage === 'login.html' && (!_bjLogin() || _bjUnlocked())) window.location.replace('index.html');

var firebase = {
    apps: [1],
    initializeApp() {},
    firestore: () => db,
    auth: () => ({
        currentUser: { email: 'offline@local', uid: 'offline' },
        onAuthStateChanged(cb) { setTimeout(() => cb((!_bjLogin() || _bjUnlocked()) ? { email: 'offline@local', uid: 'offline' } : null), 0); return () => {}; },
        async signInWithEmailAndPassword(user, pass) {
            const L = _bjLogin();
            if (!L) { sessionStorage.setItem('bj_unlocked', '1'); return { user: { email: user } }; }
            const h = await bjHash(String(user || '').trim().toLowerCase() + ':' + String(pass || ''));
            if (h !== L.hash) throw new Error('Galat username ya password');
            sessionStorage.setItem('bj_unlocked', '1');
            return { user: { email: user } };
        },
        async signOut() { try { sessionStorage.removeItem('bj_unlocked'); } catch (e) {} }
    })
};

// ─── DUKAAN KI JAANKARI (Settings se) - naam, logo, address, GST sab pages aur bill par ───
function bjShop() { try { return JSON.parse(localStorage.getItem('bj_shop_profile') || 'null'); } catch (e) { return null; } }
// Dukaan ka naam - WhatsApp message, file ke naam, email subject sab me yahin se jaata hai
function bjName() { var p = bjShop(); return (p && p.name && String(p.name).trim()) || 'Meri Dukaan'; }
// File ke naam ke liye (sirf akshar-ank, jaise "Sagar_Jewellers")
function bjFileName() { return bjName().replace(/[^A-Za-z0-9]+/g, '_').replace(/^_+|_+$/g, '') || 'Dukaan'; }
// Dukaan ka shahar (pate ki aakhri line ka aakhri tukda)
function bjCity() {
    var p = bjShop() || {}, L = String(p.address || '').split('\n').map(function (x) { return x.trim(); }).filter(Boolean);
    if (!L.length) return '';
    return L[L.length - 1].replace(/[-,]?\s*\d{6}\s*$/, '').replace(/[-,]\s*$/, '').split(',').map(function (x) { return x.trim(); }).filter(Boolean).pop() || '';
}
window.bjName = bjName; window.bjFileName = bjFileName; window.bjCity = bjCity;
(function () {
    // Naam na bhara ho to kisi aur dukaan ka naam/GST/pata nahi, "Meri Dukaan" dikhe
    const P0 = bjShop();
    const P = (P0 && P0.name) ? P0 : { name: 'Meri Dukaan', _default: true };
    const pageNow = (location.pathname.split('/').pop() || 'index.html');
    // Pehli baar app khule (dukaan ka naam nahi bhara) to seedha Settings > Dukaan ki Jaankari
    try {
        if (P._default && !localStorage.getItem('bj_setup_seen') && !/^(settings|login|license)\.html$/.test(pageNow) && window.self === window.top) {
            localStorage.setItem('bj_setup_seen', '1');
            location.replace('settings.html?setup=1');
            return;
        }
    } catch (e) {}
    const esc = v => String(v || '').replace(/[&<>"]/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c]));
    const addrHtml = esc(P.address || '').replace(/\n/g, '<br>') + (P.phone ? `<br>Mob: ${esc(P.phone)}` : '');
    const bl = Array.isArray(P.blessings) ? P.blessings : (P._default ? ['', ''] : null);
    const shortName = String(P.name).toUpperCase().length > 11 ? String(P.name).toUpperCase().slice(0, 10) + '.' : String(P.name).toUpperCase();
    const textMap = [
        ['BHARTI JEWELLERS', String(P.name).toUpperCase()],
        ['Bharti Jewellers', P.name], ['Bharti Jewellery', P.name], ['BHARTI JEW.', shortName],
        ['*, Kharghar', '*'], ['Plot No.D 56, Opp Gokhale School,', ''], ['Sector 12, Kharghar, Navi Mumbai 410210.', ''],
        ['27BGYPJ5125N1ZM', P.gst || 'NA'],
        ['Kharghar - 410210', ''],
        ['27 - Maharashtra', P.state || '27 - Maharashtra']
    ];
    if (bl) {
        textMap.push(['॥ श्री आंकड़िया श्याम प्रसन्न: ॥', bl[0] ? `॥ ${bl[0]} ॥` : '']);
        textMap.push(['॥ श्री महालक्ष्मी जी प्रसन्न: ॥', bl[0] ? `॥ ${bl[0]} ॥` : '']);
        textMap.push(['॥ श्री गणेशाय प्रसन्न: ॥', bl[1] ? `॥ ${bl[1]} ॥` : '']);
        textMap.push(['श्री आंकड़िया श्याम प्रसन्न:', bl[0] || '']);
        textMap.push(['श्री राडाजी बावजी प्रसन्न:', bl[1] || '']);
    }
    function fixText(node) {
        let t = node.nodeValue, c = t;
        if (!t || t.length < 4) return;
        textMap.forEach(([a, b]) => { if (c.includes(a)) c = c.split(a).join(b); });
        if (c !== t) node.nodeValue = c;
    }
    function apply(root) {
        if (!root) return;
        if (root.nodeType === 3) { fixText(root); return; }
        if (root.nodeType !== 1) return;
        const w = document.createTreeWalker(root, NodeFilter.SHOW_TEXT);
        let n; while ((n = w.nextNode())) fixText(n);
        root.querySelectorAll && root.querySelectorAll('.inv-address-box').forEach(el => { if (el.dataset.bj !== '1') { el.innerHTML = addrHtml; el.dataset.bj = '1'; } });
        root.querySelectorAll && root.querySelectorAll('.inv-logo-box').forEach(el => {
            if (el.dataset.bj === '1') return;
            el.dataset.bj = '1';
            el.innerHTML = P.logo
                ? `<img src="${P.logo}" alt="logo" style="max-height:70px; max-width:100%; object-fit:contain;">`
                : `<div class="inv-logo-text">${esc(P.nameLocal || P.name)}</div>`;
        });
    }
    if (document.title) textMap.forEach(([a, b]) => { document.title = document.title.split(a).join(b); });
    // Header me naam ke saath chhota gol logo (Settings wala)
    function headerLogo() {
        if (!P.logo) return;
        document.querySelectorAll('.app-header .header-title').forEach(h => {
            if (h.querySelector('.bj-hlogo')) return;
            const img = document.createElement('img');
            img.className = 'bj-hlogo'; img.src = P.logo; img.alt = '';
            img.style.cssText = 'width:30px; height:30px; border-radius:50%; object-fit:cover; background:#fff; margin:0 8px; vertical-align:middle; flex-shrink:0; border:1px solid rgba(197,160,89,.7);';
            const btn = h.querySelector('.menu-toggle');
            if (btn) btn.insertAdjacentElement('afterend', img); else h.insertBefore(img, h.firstChild);
            if (getComputedStyle(h).display.indexOf('flex') < 0) { h.style.display = 'flex'; h.style.alignItems = 'center'; h.style.gap = '6px'; }
        });
    }
    const start = () => {
        apply(document.body);
        headerLogo();
        new MutationObserver(ms => ms.forEach(m => {
            if (m.type === 'characterData') fixText(m.target);
            m.addedNodes && m.addedNodes.forEach(apply);
        })).observe(document.body, { childList: true, subtree: true, characterData: true });
    };
    if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', start); else start();
    window.addEventListener('beforeprint', () => apply(document.body));
    // WhatsApp sandesh me bhi dukaan ka naam
    const fixWa = url => {
        try {
            if (!/wa\.me|whatsapp|^mailto:/.test(String(url))) return url;
            const u = new URL(url); let ch = false;
            ['text', 'subject', 'body'].forEach(pn => {
                const t = u.searchParams.get(pn); if (!t) return;
                let c = t; textMap.forEach(([x, y]) => { c = c.split(x).join(y); });
                if (c !== t) { u.searchParams.set(pn, c); ch = true; }
            });
            if (ch) return /^mailto:/.test(url) ? u.toString().replace(/\+/g, '%20') : u.toString();
        } catch (e) {}
        return url;
    };
    const _open = window.open;
    window.open = function (url, ...rest) { return _open.call(window, fixWa(url), ...rest); };
    document.addEventListener('click', e => { const a = e.target.closest && e.target.closest('a[href*="wa.me"]'); if (a) a.href = fixWa(a.href); }, true);
    const _aClick = HTMLAnchorElement.prototype.click;
    HTMLAnchorElement.prototype.click = function () { try { if (this.href) this.href = fixWa(this.href); } catch (e) {} return _aClick.apply(this, arguments); };
    try {
        const _assign = location.assign.bind(location);
        window.bjOpenMail = u => _assign(fixWa(u));
    } catch (e) {}
})();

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

// ===== Naye record ko chhota number (LIVE jaisa): ORD-INV004, BC-1, PUR-1, V-1, MLT-001 =====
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

async function addItem(storeName, data) {
    if (!data) throw new Error("No data provided to addItem");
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
    try { await _complianceWarnings(storeName, data); } catch (e) { console.warn('compliance check', e); }
    return id;
}

// ===================== KANOON CHETAWANI (₹2 lakh cash, PAN, HUID) =====================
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
            const miss = (data.items || []).filter(i => {
                if (i.isOldGold) return false;
                const silver = String(i.metal || '').toLowerCase() === 'silver' || /SIL|92\.5|99\.9/i.test(String(i.purity || '')) || String(i.barcode || '').toUpperCase().startsWith('SIL');
                if (silver) return false;
                const nw = parseFloat(i.netWt || i.weight) || 0;
                return nw >= 2 && !String(i.huid || '').trim();
            });
            if (miss.length) {
                _showComplianceBanner(`Bill me <b>${miss.length} sone ke item bina HUID</b> ke hain: ${miss.slice(0, 4).map(i => _bjEsc((i.itemName || i.category || 'Item') + (i.barcode ? ' (' + i.barcode + ')' : ''))).join(', ')}${miss.length > 4 ? '...' : ''}.<br>
                    Hallmark wale gehne ke bill me item, net wazan, purity (jaise 22K916) aur HUID hona chahiye (BIS). Inventory me item ka HUID bhar dein.`);
            }
        }
    }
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

// Backup se aayi dukaan ki jaankari (settings) is browser me bhi lagao - agli baar page khulne par dikhegi
setTimeout(() => {
    getSetting('shop_profile').then(v => {
        if (v && v.name && JSON.stringify(v) !== localStorage.getItem('bj_shop_profile')) localStorage.setItem('bj_shop_profile', JSON.stringify(v));
    }).catch(() => {});
}, 800);

// ＋ grid se aaye (page.html#bjnew): page ka "naya" form seedha kholo
if (location.hash === '#bjnew') {
    window.addEventListener('load', () => setTimeout(() => {
        try { history.replaceState(null, '', location.pathname + location.search); } catch (e) {}
        for (const f of ['openNewJobModal', 'openNew']) { if (typeof window[f] === 'function') { try { window[f](); } catch (e) {} break; } }
    }, 700));
}

// ─── Quick ke popup (embed) / Quick se aaye (back=quick) ───────────────────
(function () {
    const qs = new URLSearchParams(location.search);
    const EMBED = window.self !== window.top && qs.get('embed') === '1';
    const BACK_QUICK = !EMBED && qs.get('back') === 'quick';
    if (!EMBED && !BACK_QUICK) return;
    let lastAct = 0;
    ['pointerdown', 'keydown', 'input', 'change'].forEach(e => addEventListener(e, () => { lastAct = Date.now(); }, true));
    const userWrite = () => Date.now() - lastAct < 30000;

    if (EMBED) {
        document.documentElement.classList.add('bj-embed');
        let lastSale = '';
        window.__bjAfterWrite = (c, id) => { if (c === 'sales') lastSale = id; if (userWrite()) { try { parent.postMessage({ bjWrite: c }, '*'); } catch (e) {} } };
        // APK me popup ke andar print galat page chhaapta: bahar poore page par print
        const askPrint = () => { try { parent.postMessage({ bjPrint: (location.pathname.split('/').pop() || ''), saleId: lastSale }, '*'); } catch (e) {} };
        addEventListener('DOMContentLoaded', () => {
            if (!window.AndroidInterface) return;
            window.print = askPrint;
            try {
                const real = window.AndroidInterface;
                window.AndroidInterface = new Proxy(real, { get(t, p) { if (p === 'printPage') return askPrint; const v = t[p]; return typeof v === 'function' ? v.bind(t) : v; } });
            } catch (e) {}
        });
    }
    if (BACK_QUICK) {
        // Kaam (save) + print ho gaya -> Quick par wapas (print dialog band hone ke baad)
        let wrote = false, sawHidden = false;
        const ready = () => wrote || window.__bjPrintMode;
        const goBack = () => { if (ready()) location.href = 'quick.html'; };
        window.__bjAfterWrite = () => { if (userWrite()) wrote = true; };
        addEventListener('afterprint', () => { if (!window.IS_ANDROID_APP) setTimeout(goBack, 600); });
        addEventListener('bjresume', () => { if (ready()) setTimeout(goBack, 800); });
        document.addEventListener('visibilitychange', () => {
            if (document.hidden) { if (ready()) sawHidden = true; }
            else if (sawHidden) setTimeout(goBack, 800);
        });
        addEventListener('DOMContentLoaded', () => {
            const bar = document.createElement('a');
            bar.href = 'quick.html'; bar.className = 'bj-back-quick'; bar.innerHTML = '← Quick par wapas';
            document.body.appendChild(bar);
        });
    }
})();

// ─── App khulte hi Quick Entry (main page). Dashboard menu se khulta rahe ───
(function () {
    try {
        const page = (location.pathname.split('/').pop() || 'index.html');
        if (/^(login|license)\.html$/.test(page)) return;   // login ke baad bhi Quick
        const fresh = !sessionStorage.getItem('bj_started');
        sessionStorage.setItem('bj_started', '1');
        if (fresh && page === 'index.html' && !location.search && window.self === window.top) location.replace('quick.html');
    } catch (e) {}
})();
