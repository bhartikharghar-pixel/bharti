/* =====================================================================
 * license.js — Offline app ka license / login (bechne ke liye)
 *  - Customer ki ID + password (Firebase login, sirf license ke liye; dukaan ka data kabhi bahar nahi jaata)
 *  - Har 7 din me password se login (net chahiye), net na ho to 3 din ki chhoot
 *  - 1 ID = 1 phone: naye phone pe login hote hi purana phone agli jaanch pe bahar
 *  - Plan khatam: nayi entry band, dekhna + backup chalu
 *  - Phone ki tareekh peeche ki to pakad
 *  - Backup file ID ki chaabi se lock (AES-GCM): dusri ID me nahi khulti
 * Ye file har page ke <head> me ns.js aur license-config.js ke baad aati hai.
 * ===================================================================== */
(function () {
    'use strict';
    var C = window.BJ_LICENSE_CONFIG || {};
    var ON = !!(C.enabled && C.apiKey && C.projectId);
    var DAY = 864e5, HOUR = 36e5;
    var K_STATE = 'bj_lic', K_DEV = 'bj_device_id', K_OWNER = 'bj_data_owner';
    var KEEP_KEYS = [K_STATE, K_DEV, K_OWNER];
    var NO_BACKUP_KEYS = KEEP_KEYS.concat(['bj_login']);
    var page = (location.pathname.split('/').pop() || 'index.html');
    var isLicPage = page === 'license.html';

    function jget(k) { try { return JSON.parse(localStorage.getItem(k) || 'null'); } catch (e) { return null; } }
    function jset(k, v) { try { localStorage.setItem(k, JSON.stringify(v)); } catch (e) {} }
    function state() { return jget(K_STATE); }
    function deviceId() {
        var d = null;
        try { d = localStorage.getItem(K_DEV); } catch (e) {}
        if (!d) {
            var a = new Uint8Array(8);
            try { crypto.getRandomValues(a); } catch (e) { for (var i = 0; i < 8; i++) a[i] = Math.random() * 256; }
            d = Array.prototype.map.call(a, function (b) { return ('0' + b.toString(16)).slice(-2); }).join('').toUpperCase();
            d = d.slice(0, 4) + '-' + d.slice(4, 8) + '-' + d.slice(8, 12) + '-' + d.slice(12);
            try { localStorage.setItem(K_DEV, d); } catch (e) {}
        }
        return d;
    }
    function appVersion() {
        try { if (window.AndroidInterface && AndroidInterface.appVersion) return String(AndroidInterface.appVersion()); } catch (e) {}
        return 'web';
    }
    function estNow(s) { return Date.now() + ((s && s.offset) || 0); }

    // ---------- 1. Darwaza (har page khulte hi, turant) ----------
    function gate() {
        if (!ON || isLicPage) return null;
        var s = state();
        if (!s || !s.uid) return 'login';
        var now = Date.now();
        if (s.maxLocal && now < s.maxLocal - 6 * HOUR) return 'clock';
        if (now > (s.maxLocal || 0)) { s.maxLocal = now; jset(K_STATE, s); }
        if (s.active === false) return 'band';
        var since = estNow(s) - (s.lastPwLogin || 0);
        var cd = (C.checkDays || 7) * DAY, gd = (C.graceDays || 3) * DAY;
        if (since >= cd + gd) return 'relogin';
        if (since >= cd && navigator.onLine !== false) return 'relogin';
        return null;
    }
    var why = gate();
    if (why) {
        try { location.replace('license.html?why=' + why + '&next=' + encodeURIComponent(page + location.search)); } catch (e) {}
    }
    function isReadonly() {
        if (!ON) return false;
        var s = state();
        if (!s) return true;
        return estNow(s) > (s.expiry || 0) || s.active === false;
    }

    // ---------- 2. Firebase (sirf license ke liye, REST se) ----------
    var FS = 'https://firestore.googleapis.com/v1/projects/' + C.projectId + '/databases/(default)/documents/';
    function fsVal(v) {
        if (!v) return null;
        if ('stringValue' in v) return v.stringValue;
        if ('integerValue' in v) return Number(v.integerValue);
        if ('doubleValue' in v) return v.doubleValue;
        if ('booleanValue' in v) return v.booleanValue;
        if ('timestampValue' in v) return Date.parse(v.timestampValue);
        if ('nullValue' in v) return null;
        if (v.mapValue) { var o = {}, f = v.mapValue.fields || {}; for (var k in f) o[k] = fsVal(f[k]); return o; }
        if (v.arrayValue) return (v.arrayValue.values || []).map(fsVal);
        return null;
    }
    function fsEnc(x) {
        if (x === null || x === undefined) return { nullValue: null };
        if (typeof x === 'boolean') return { booleanValue: x };
        if (typeof x === 'number') return Number.isInteger(x) ? { integerValue: String(x) } : { doubleValue: x };
        return { stringValue: String(x) };
    }
    async function jfetch(url, opt) {
        var r = await fetch(url, opt);
        var j = null;
        try { j = await r.json(); } catch (e) {}
        if (!r.ok) {
            var msg = (j && j.error && (j.error.message || j.error.status)) || ('HTTP ' + r.status);
            var err = new Error(msg); err.status = r.status; err.code = String(msg); throw err;
        }
        return j;
    }
    function toEmail(id) {
        id = String(id || '').trim().toLowerCase();
        return id.indexOf('@') >= 0 ? id : id + '@' + (C.idDomain || 'bj-offline.app');
    }
    function signIn(id, pass) {
        return jfetch('https://identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key=' + C.apiKey, {
            method: 'POST', headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ email: toEmail(id), password: pass, returnSecureToken: true })
        });
    }
    function refresh(token) {
        return jfetch('https://securetoken.googleapis.com/v1/token?key=' + C.apiKey, {
            method: 'POST', headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
            body: 'grant_type=refresh_token&refresh_token=' + encodeURIComponent(token)
        });
    }
    async function getDoc(path, idToken) {
        var j = await jfetch(FS + path, { headers: { Authorization: 'Bearer ' + idToken } });
        var o = {}, f = j.fields || {};
        for (var k in f) o[k] = fsVal(f[k]);
        return o;
    }
    // Sirf apne kuch khaane badalta hai; jawab me server ka samay (updateTime) milta hai
    async function patchMine(uid, idToken, data) {
        var q = Object.keys(data).map(function (k) { return 'updateMask.fieldPaths=' + k; }).join('&');
        var fields = {}; Object.keys(data).forEach(function (k) { fields[k] = fsEnc(data[k]); });
        var j = await jfetch(FS + 'licenses/' + uid + '?' + q + '&currentDocument.exists=true', {
            method: 'PATCH', headers: { Authorization: 'Bearer ' + idToken, 'Content-Type': 'application/json' },
            body: JSON.stringify({ fields: fields })
        });
        return Date.parse(j.updateTime) || Date.now();
    }
    function errText(e) {
        var c = String((e && e.code) || (e && e.message) || e);
        if (/INVALID_LOGIN_CREDENTIALS|INVALID_PASSWORD|EMAIL_NOT_FOUND|INVALID_EMAIL/.test(c)) return 'ID ya password galat hai.';
        if (/USER_DISABLED/.test(c)) return 'Ye ID band kar di gayi hai. Software wale se baat karein.';
        if (/TOO_MANY_ATTEMPTS/.test(c)) return 'Bahut baar galat try hua. Thodi der baad try karein.';
        if (/Failed to fetch|NetworkError|network/i.test(c)) return 'Internet nahi mila. Net chalu karke dobara try karein.';
        if (/PERMISSION_DENIED|403/.test(c)) return 'Is ID ka plan nahi mila. Software wale se baat karein.';
        if (/NOT_FOUND|404/.test(c)) return 'Is ID ka plan nahi bana hai. Software wale se baat karein.';
        return 'Gadbad: ' + c;
    }

    // ---------- 3. Phone ka data (IndexedDB) seedha ----------
    function idb() {
        return new Promise(function (ok, bad) {
            var rq = indexedDB.open('BhartiJewellersOffline', 1);
            rq.onupgradeneeded = function () { var d = rq.result; if (!d.objectStoreNames.contains('docs')) { var st = d.createObjectStore('docs', { keyPath: 'k' }); st.createIndex('c', 'c', { unique: false }); } };
            rq.onsuccess = function () { ok(rq.result); };
            rq.onerror = function () { bad(rq.error); };
        });
    }
    async function idbAll() {
        var d = await idb();
        return new Promise(function (ok, bad) {
            var rq = d.transaction('docs', 'readonly').objectStore('docs').getAll();
            rq.onsuccess = function () { ok(rq.result || []); }; rq.onerror = function () { bad(rq.error); };
        });
    }
    async function idbCount() {
        var d = await idb();
        return new Promise(function (ok) {
            var rq = d.transaction('docs', 'readonly').objectStore('docs').count();
            rq.onsuccess = function () { ok(rq.result || 0); }; rq.onerror = function () { ok(0); };
        });
    }
    async function idbClear() {
        var d = await idb();
        return new Promise(function (ok, bad) {
            var tx = d.transaction('docs', 'readwrite'); tx.objectStore('docs').clear();
            tx.oncomplete = function () { ok(); }; tx.onerror = function () { bad(tx.error); };
        });
    }
    function localKeys() {
        var out = [];
        try { for (var i = 0; i < localStorage.length; i++) { var k = Storage.prototype.key.call(localStorage, i); if (k && k.indexOf('bjoff_') === 0) out.push(k.slice(6)); } } catch (e) {}
        return out;
    }
    // Poora backup (sab khaate + is phone ki cheezein), Settings wale restore ke format me
    async function buildBackup() {
        var recs = await idbAll();
        var o = { __meta: { app: 'BhartiJewellers', version: 3, createdAt: new Date().toISOString(), counts: {} } };
        recs.forEach(function (r) {
            if (!o[r.c]) o[r.c] = [];
            var d = Object.assign({}, r.data || {}); d.__docId = r.id;
            o[r.c].push(d);
        });
        Object.keys(o).forEach(function (k) { if (k !== '__meta') o.__meta.counts[k] = o[k].length; });
        var loc = {};
        localKeys().forEach(function (k) { if (NO_BACKUP_KEYS.indexOf(k) < 0) { try { var v = localStorage.getItem(k); if (v !== null) loc[k] = v; } catch (e) {} } });
        o.__localStorage = loc;
        return { json: JSON.stringify(o), total: recs.length };
    }
    async function wipeAll() {
        await idbClear();
        localKeys().forEach(function (k) { if (KEEP_KEYS.indexOf(k) < 0) { try { localStorage.removeItem(k); } catch (e) {} } });
        try { sessionStorage.clear(); } catch (e) {}
    }

    // ---------- 4. Backup lock (AES-GCM) ----------
    function b64e(bytes) {
        var s = '', CH = 0x8000;
        for (var i = 0; i < bytes.length; i += CH) s += String.fromCharCode.apply(null, bytes.subarray(i, i + CH));
        return btoa(s);
    }
    function b64d(str) { var s = atob(str), a = new Uint8Array(s.length); for (var i = 0; i < s.length; i++) a[i] = s.charCodeAt(i); return a; }
    function aesKey(b64) { return crypto.subtle.importKey('raw', b64d(b64), 'AES-GCM', false, ['encrypt', 'decrypt']); }
    async function wrapWith(owner, jsonText) {
        var iv = crypto.getRandomValues(new Uint8Array(12));
        var ct = await crypto.subtle.encrypt({ name: 'AES-GCM', iv: iv }, await aesKey(owner.backupKey), new TextEncoder().encode(jsonText));
        return JSON.stringify({ bjEnc: 1, app: 'BhartiJewellers', lid: owner.lid, user: owner.user, createdAt: new Date().toISOString(), iv: b64e(iv), ct: b64e(new Uint8Array(ct)) });
    }
    async function wrapBackup(jsonText) {
        if (!ON) return jsonText;
        var s = state();
        if (!s || !s.backupKey) throw new Error('License login nahi hai, backup nahi ban sakta');
        return wrapWith({ lid: s.lid, user: s.user, backupKey: s.backupKey }, jsonText);
    }
    async function unwrapBackup(text) {
        var o = null;
        try { o = JSON.parse(text); } catch (e) { throw new Error('Ye backup file sahi nahi hai'); }
        if (!o || !o.bjEnc) return { json: text, locked: false };
        var s = state(), ow = jget(K_OWNER), key = null;
        if (s && s.lid === o.lid) key = s.backupKey;
        else if (ow && ow.lid === o.lid) key = ow.backupKey;
        if (!key) throw new Error('Ye backup "' + (o.user || 'dusri') + '" ID ka hai. Ye sirf usi ID se login karke khulega.');
        try {
            var pt = await crypto.subtle.decrypt({ name: 'AES-GCM', iv: b64d(o.iv) }, await aesKey(key), b64d(o.ct));
            return { json: new TextDecoder().decode(pt), locked: true };
        } catch (e) { throw new Error('Backup khul nahi paya (file kharab ya galat ID)'); }
    }
    function download(name, text) {
        var blob = new Blob([text], { type: 'application/json' });
        var url = URL.createObjectURL(blob);
        var a = document.createElement('a'); a.href = url; a.download = name;
        document.body.appendChild(a); a.click(); document.body.removeChild(a);
        setTimeout(function () { URL.revokeObjectURL(url); }, 20000);
    }
    // Backup file ka naam dukaan ke naam se. (license.html par db.js nahi hota, isliye seedha localStorage se)
    function shopFileName() {
        try {
            var p = JSON.parse(localStorage.getItem('bj_shop_profile') || 'null');
            var n = (p && p.name && String(p.name).trim()) || '';
            if (n) return n.replace(/[^A-Za-z0-9]+/g, '_').replace(/^_+|_+$/g, '') || 'Dukaan';
        } catch (e) {}
        return 'Dukaan';
    }
    function backupName(tag) {
        var s = state();
        var who = (s && s.user) ? '_' + String(s.user).replace(/[^A-Za-z0-9_-]/g, '') : '';
        return shopFileName() + '_Backup' + who + (tag ? '_' + tag : '') + '_' + new Date().toISOString().slice(0, 10) + '.json';
    }

    // ---------- 5. Login ----------
    // Lautata hai: {ok:true} ya {needWipe:true, oldUser} (phone me dusri ID ka data)
    async function login(id, pass, opts) {
        opts = opts || {};
        var r = await signIn(id, pass);
        var uid = r.localId;
        var doc = await getDoc('licenses/' + uid, r.idToken);
        if (doc.active === false) throw new Error('Ye ID band kar di gayi hai. Software wale se baat karein.');
        var lid = doc.lid || uid;
        var owner = jget(K_OWNER);
        var hasData = (await idbCount()) > 0;
        if (owner && owner.lid !== lid && hasData && !opts.ignoreOwner) return { needWipe: true, oldUser: owner.user || 'dusri ID' };
        var srv = await patchMine(uid, r.idToken, { deviceId: deviceId(), lastSeen: Date.now(), appVersion: appVersion() });
        var s = {
            uid: uid, lid: lid, user: doc.user || String(id).trim().toLowerCase(), name: doc.name || '', phone: doc.phone || '',
            expiry: Number(doc.expiry) || 0, active: doc.active !== false, plan: doc.plan || '', backupKey: doc.backupKey || '',
            refreshToken: r.refreshToken, lastPwLogin: srv, offset: srv - Date.now(), maxLocal: Date.now(), lastSilent: Date.now()
        };
        jset(K_STATE, s);
        if (!owner || owner.lid !== lid || !hasData) jset(K_OWNER, { lid: lid, user: s.user, backupKey: s.backupKey });
        try { sessionStorage.removeItem('bj_lic_warned'); } catch (e) {}
        checkUpdate(r.idToken);
        return { ok: true, state: s };
    }
    function logout(reason) {
        try { localStorage.removeItem(K_STATE); } catch (e) {}
        location.replace('license.html' + (reason ? '?why=' + reason : ''));
    }
    async function changePassword(oldPass, newPass) {
        var s = state();
        if (!s) throw new Error('Pehle login karein');
        var r = await signIn(s.user, oldPass);
        var j = await jfetch('https://identitytoolkit.googleapis.com/v1/accounts:update?key=' + C.apiKey, {
            method: 'POST', headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ idToken: r.idToken, password: newPass, returnSecureToken: true })
        });
        if (j.refreshToken) { s.refreshToken = j.refreshToken; jset(K_STATE, s); }
        return true;
    }

    // ---------- 6. Chupke se jaanch (net ho to, 6 ghante me ek baar) ----------
    async function silentCheck(force) {
        if (!ON) return;
        var s = state();
        if (!s || !s.refreshToken) return;
        if (!force && Date.now() - (s.lastSilent || 0) < 6 * HOUR) return;
        if (navigator.onLine === false) return;
        var t;
        try { t = await refresh(s.refreshToken); }
        catch (e) {
            if (e.status === 400 || e.status === 401 || e.status === 403) {
                if (/USER_DISABLED/.test(e.code)) { s.active = false; jset(K_STATE, s); return logout('band'); }
                s.lastPwLogin = 0; jset(K_STATE, s); return logout('relogin');
            }
            return; // net ki dikkat: chhod do
        }
        var doc;
        try { doc = await getDoc('licenses/' + s.uid, t.id_token); }
        catch (e) { if (e.status === 403 || e.status === 404) { s.active = false; jset(K_STATE, s); return logout('band'); } return; }
        if (doc.deviceId && doc.deviceId !== deviceId()) { return logout('dusra'); }
        s.expiry = Number(doc.expiry) || s.expiry; s.active = doc.active !== false; s.plan = doc.plan || s.plan;
        s.name = doc.name || s.name; if (doc.backupKey) s.backupKey = doc.backupKey;
        if (t.refresh_token) s.refreshToken = t.refresh_token;
        try { var srv = await patchMine(s.uid, t.id_token, { lastSeen: Date.now(), appVersion: appVersion() }); s.offset = srv - Date.now(); } catch (e) {}
        s.lastSilent = Date.now(); s.maxLocal = Math.max(s.maxLocal || 0, Date.now());
        jset(K_STATE, s);
        if (!s.active) return logout('band');
        checkUpdate(t.id_token);
        paintBanner();
        return s;
    }
    async function checkUpdate(idToken) {
        try {
            var m = await getDoc('meta/app', idToken);
            var cur = parseInt(appVersion(), 10);
            jset('bj_lic_update', (m.latestVersion && cur && Number(m.latestVersion) > cur) ? { v: m.latestVersion, url: m.apkUrl || '', note: m.note || '' } : null);
        } catch (e) {}
    }

    // ---------- 7. Nayi entry band (plan khatam) ----------
    var warnedWrite = 0;
    function blockedWrite() {
        if (Date.now() - warnedWrite < 4000) return;
        warnedWrite = Date.now();
        alert('⛔ Plan khatam ho gaya hai.\n\nAap purana data dekh sakte ho aur backup le sakte ho, lekin nayi entry band hai.\nPlan badhwane ke liye software wale se baat karein' + (C.contact ? ': +' + C.contact : '.'));
    }

    // ---------- 8. Upar chhoti patti (chetawani) ----------
    function daysLeft(s) { return Math.ceil(((s.expiry || 0) - estNow(s)) / DAY); }
    function paintBanner() {
        if (!ON || isLicPage || !document.body) return;
        var s = state(); if (!s) return;
        var msg = '', bad = false, d = daysLeft(s);
        var since = estNow(s) - (s.lastPwLogin || 0), cd = (C.checkDays || 7) * DAY;
        if (isReadonly()) { msg = '⛔ Plan khatam: sirf dekh sakte ho, nayi entry band. Plan badhwayein' + (C.contact ? ' (+' + C.contact + ')' : ''); bad = true; }
        else if (d <= (C.warnDays || 15)) msg = '⏳ Plan ' + d + ' din me khatam hoga (' + new Date(s.expiry).toLocaleDateString('en-IN') + '). Samay pe badhwa lein.';
        else if (since >= cd) msg = '📶 License jaanch baaki hai. Net chalu karke app kholein, warna ' + Math.max(0, Math.ceil((cd + (C.graceDays || 3) * DAY - since) / DAY)) + ' din baad band ho jayega.';
        var up = jget('bj_lic_update');
        if (!msg && up && up.url) msg = '🆕 App ka naya version aaya hai. <a href="' + String(up.url).replace(/"/g, '') + '" style="color:inherit;text-decoration:underline;">Download karein</a>';
        var el = document.getElementById('bjLicBanner');
        if (!msg) { if (el) el.remove(); return; }
        if (!bad) { try { if (sessionStorage.getItem('bj_lic_banner_closed') === msg) return; } catch (e) {} }
        if (!el) {
            el = document.createElement('div'); el.id = 'bjLicBanner';
            el.style.cssText = 'position:fixed;left:50%;transform:translateX(-50%);top:64px;z-index:2900;width:min(94vw,560px);box-sizing:border-box;padding:8px 34px 8px 12px;border-radius:10px;font:600 0.8rem Poppins,Arial,sans-serif;box-shadow:0 4px 14px rgba(0,0,0,.2);';
            document.body.appendChild(el);
        }
        el.style.background = bad ? '#fee2e2' : '#fffbeb'; el.style.color = bad ? '#991b1b' : '#92400e';
        el.style.border = '1px solid ' + (bad ? '#fca5a5' : '#fcd34d');
        el.innerHTML = msg + (bad ? '' : '<button aria-label="Band" style="position:absolute;right:6px;top:4px;border:none;background:none;font-size:1.2rem;cursor:pointer;color:inherit;">×</button>');
        var b = el.querySelector('button');
        if (b) b.onclick = function () { try { sessionStorage.setItem('bj_lic_banner_closed', msg); } catch (e) {} el.remove(); };
    }
    if (ON && !isLicPage && !why) {
        if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', paintBanner); else paintBanner();
        window.addEventListener('load', function () { setTimeout(function () { silentCheck(false); }, 1500); });
        window.addEventListener('online', function () { silentCheck(false); });
    }

    window.BJLic = {
        enabled: ON, config: C, state: state, deviceId: deviceId, isReadonly: isReadonly, blockedWrite: blockedWrite,
        login: login, logout: logout, changePassword: changePassword, checkNow: function () { return silentCheck(true); },
        daysLeft: function () { var s = state(); return s ? daysLeft(s) : 0; }, errText: errText,
        buildBackup: buildBackup, wrapBackup: wrapBackup, wrapWith: wrapWith, unwrapBackup: unwrapBackup,
        wipeAll: wipeAll, download: download, backupName: backupName, idbCount: idbCount, owner: function () { return jget(K_OWNER); },
        paintBanner: paintBanner
    };
})();
