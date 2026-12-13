// =====================================================================
// tg-inbox.js — Salesman Telegram bot par diary / parchi ki photo bheje,
// app khulte hi wo photo le aata hai, Gemini se padhta hai aur "📥 Pending" me rakhta hai.
// Maalik "✅ Theek hai" dabaye to photo-slip.js wala seedha-page-bharna chalta hai (Save khud).
// Bot token sirf is phone me (localStorage). Pending + salesman list Firestore 'tg_inbox' me.
// Zaroori: db.js, gemini-lite.js, photo-slip.js pehle load hon.
// =====================================================================
(function () {
    if (window.__tgInbox) return; window.__tgInbox = true;
    const COL = 'tg_inbox', PHOTO = 'tg_photo', CFG = '_config';
    const TK = 'bj_tg_token', OFF = 'bj_tg_offset', LOCK = 'bj_tg_lock';
    const API = 'https://api.telegram.org';
    const esc = s => String(s == null ? '' : s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
    const num = v => { const n = parseFloat(v); return isNaN(n) ? 0 : n; };
    const inr = n => '₹' + Math.round(n).toLocaleString('en-IN');
    const $ = id => document.getElementById(id);
    const token = () => { try { return (localStorage.getItem(TK) || '').trim(); } catch (e) { return ''; } };
    const isOwner = () => !window.BJ_SALESMAN && typeof getAllItems === 'function';
    let cfg = { allowed: [], unknown: [] }, pending = [], busy = false;

    // ---------- Telegram ----------
    async function tg(method, params) {
        const r = await fetch(`${API}/bot${token()}/${method}`, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(params || {}) });
        const j = await r.json().catch(() => null);
        if (!j || !j.ok) throw new Error((j && j.description) || ('Telegram ' + r.status));
        return j.result;
    }
    const say = (chatId, text) => tg('sendMessage', { chat_id: chatId, text }).catch(e => console.warn('tg say', e));
    // Telegram ki photo -> chhoti JPEG base64 (1024px), Gemini ke liye
    async function fileB64(fileId) {
        const f = await tg('getFile', { file_id: fileId });
        let blob;
        try { const r = await fetch(`${API}/file/bot${token()}/${f.file_path}`); if (!r.ok) throw new Error('HTTP ' + r.status); blob = await r.blob(); }
        catch (e) { throw new Error('Photo download nahi hui (' + e.message + ')'); }
        const bmp = await createImageBitmap(blob);
        const k = Math.min(1, 1024 / Math.max(bmp.width, bmp.height));
        const c = document.createElement('canvas'); c.width = Math.round(bmp.width * k); c.height = Math.round(bmp.height * k);
        c.getContext('2d').drawImage(bmp, 0, 0, c.width, c.height);
        return c.toDataURL('image/jpeg', 0.75).split(',')[1];
    }

    // ---------- config (kaun se salesman) ----------
    async function loadCfg() {
        try { const c = await getItem(COL, CFG); if (c) cfg = { allowed: c.allowed || [], unknown: c.unknown || [] }; } catch (e) {}
        return cfg;
    }
    const saveCfg = () => updateItem(COL, CFG, { id: CFG, allowed: cfg.allowed, unknown: cfg.unknown });
    const nameOf = u => [u.first_name, u.last_name].filter(Boolean).join(' ') || u.username || String(u.id);

    const HELP = 'Diary / parchi ki photo bhejiye, ya aise likhiye:\n• kharcha 50 nasta\n• sell silver box 14 5 gm 5000\n• order Ramesh 98xxxxxxxx ring 4g 22k advance 2000';
    const plain = h => { const d = document.createElement('div'); d.innerHTML = String(h).replace(/<br>/g, ' · '); return d.textContent; };
    // Caption me "order" / "kharcha" / "sale" likha ho to wahi maano
    function hintOf(cap) {
        cap = String(cap || '').toLowerCase();
        if (/order|ordar|ऑर्डर|आर्डर/.test(cap)) return 'order';
        if (/kharch|kharcha|expense|खर्च/.test(cap)) return 'kharch';
        if (/sale|bill|bikri|बिक्री|सेल/.test(cap)) return 'sale';
        return '';
    }

    // ---------- naye messages lao ----------
    async function poll(manual) {
        if (!token() || !isOwner() || busy) return;
        try { const l = +localStorage.getItem(LOCK) || 0; if (!manual && Date.now() - l < 60000) return; localStorage.setItem(LOCK, String(Date.now())); } catch (e) {}
        busy = true;
        let got = 0;
        try {
            await loadCfg();
            const off = +(localStorage.getItem(OFF) || 0);
            const ups = await tg('getUpdates', { offset: off || undefined, timeout: 0, allowed_updates: ['message'] });
            for (const u of ups) {
                const m = u.message;
                try {
                    if (!m || !m.from || m.from.is_bot) continue;
                    const uid = String(m.from.id), who = nameOf(m.from);
                    const ok = cfg.allowed.find(a => String(a.id) === uid);
                    const photoId = m.photo && m.photo.length ? m.photo[m.photo.length - 1].file_id
                        : (m.document && /^image\//.test(m.document.mime_type || '') ? m.document.file_id : '');
                    if (!ok) {
                        if (!cfg.unknown.find(a => String(a.id) === uid)) { cfg.unknown.push({ id: uid, name: who, at: new Date().toISOString() }); await saveCfg(); }
                        await say(m.chat.id, `Namaste ${who}. Aapka number abhi Bharti Jewellers app me juda nahi hai. Maalik ko boliye app me aapko jod dein (ID ${uid}).`);
                        continue;
                    }
                    const text = String(m.text || '').trim();
                    if (!photoId && (!text || text.startsWith('/'))) { await say(m.chat.id, HELP); continue; }
                    const id = 'tg_' + u.update_id;
                    if (await getItem(COL, id).catch(() => null)) continue; // dusre phone ne pehle hi le liya
                    const rec = { id, status: 'pending', fromId: uid, fromName: ok.name || who, chatId: String(m.chat.id), caption: m.caption || '', hint: hintOf(m.caption || text),
                        sentAt: new Date((m.date || 0) * 1000).toISOString(), createdAt: new Date().toISOString(), raw: null, err: '', hasPhoto: false, text: photoId ? '' : text };
                    if (!photoId) { // type kiya hua message
                        try { rec.raw = await window.PhotoSlipCore.readText(text); } catch (e) { rec.err = 'Gemini nahi padh paya: ' + e.message; }
                        if (rec.raw && window.PhotoSlipCore.weak(rec.raw) && !(rec.raw.type === 'sale' && Array.isArray(rec.raw.items) && rec.raw.items.some(i => num(i.amount) > 0 || num(i.gross_g) > 0))) {
                            await say(m.chat.id, 'Samajh nahi aaya. ' + HELP); continue;
                        }
                        await updateItem(COL, id, rec);
                        got++;
                        await say(m.chat.id, rec.raw ? '✓ Mil gaya: ' + plain(summary(rec)) + '\nMaalik dekh kar manzoor karenge.' : '✓ Message mil gaya. Maalik dekh kar manzoor karenge.');
                        continue;
                    }
                    let b64 = '';
                    try { b64 = await fileB64(photoId); } catch (e) { rec.err = e.message; }
                    if (b64) {
                        await updateItem(PHOTO, id, { id, data: b64 });
                        rec.hasPhoto = true;
                        try { rec.raw = await window.PhotoSlipCore.read(b64); } catch (e) { rec.err = 'Gemini nahi padh paya: ' + e.message; }
                    }
                    await updateItem(COL, id, rec);
                    got++;
                    await say(m.chat.id, rec.hasPhoto ? '✓ Parchi mil gayi. Maalik dekh kar manzoor karenge.' : '⚠ Photo nahi khul payi, dobara bhejiye.');
                } finally {
                    localStorage.setItem(OFF, String(u.update_id + 1));
                }
            }
        } catch (e) {
            console.warn('tg poll', e);
            if (manual) alert('Telegram se nahi la paaye: ' + e.message);
        } finally { busy = false; }
        await refresh();
        if (got && typeof showToast === 'function') showToast(`📥 ${got} nayi parchi Telegram se`, 'success');
        return got;
    }

    // ---------- pending list ----------
    async function refresh() {
        if (!isOwner()) return;
        try { pending = (await getAllItems(COL)).filter(x => x.id !== CFG && x.status === 'pending').sort((a, b) => String(b.sentAt).localeCompare(String(a.sentAt))); } catch (e) { pending = []; }
        badge();
        if ($('tgModal') && $('tgModal').style.display === 'flex') renderList();
    }
    function badge() {
        let b = $('tgBadge');
        const cam = $('psHdrBtn');
        if (!cam) return;
        if (!b) {
            b = document.createElement('button'); b.id = 'tgBadge'; b.type = 'button'; b.className = 'owner-only'; b.title = 'Telegram se aayi parchi';
            b.onclick = e => { e.preventDefault(); e.stopPropagation(); openInbox(); };
            cam.insertAdjacentElement('afterend', b);
        }
        const n = pending.length;
        b.innerHTML = '📥' + (n ? `<span>${n}</span>` : '');
        b.style.display = (n || token()) ? 'inline-flex' : 'none';
    }
    function summary(x) {
        const r = x.raw || {}, t = x.hint || r.type;
        const cust = [r.customer_name, r.mobile].filter(Boolean).join(' · ');
        if (t === 'order' && r.order) {
            const o = r.order;
            return `🔨 Order${cust ? ' · ' + esc(cust) : ''}<br>${(o.items || []).map(i => esc(i.name) + (i.weight_g ? ' ' + i.weight_g + 'g' : '')).join(', ')}${num(o.total) ? ' · ' + inr(o.total) : ''}${num(o.advance) ? ' · adv ' + inr(o.advance) : ''}`;
        }
        if (t === 'kharch') return `💸 Kharcha · ${(r.expenses || []).map(e => inr(e.amount) + ' ' + esc(e.note || '')).join(', ')}`;
        const its = (r.items || []).map(i => esc(i.name || i.code || '') + (i.gross_g ? ' ' + i.gross_g + 'g' : '') + (num(i.amount) ? ' ' + inr(i.amount) : ''));
        if (!its.length && r.item_code) its.push(esc(r.item_code));
        const olds = (r.old_items || []).length ? ` · purana ${(r.old_items || []).map(o => o.weight_g + 'g').join(', ')}` : '';
        const bal = r.balance != null && r.balance !== '' ? ' · baki ' + inr(r.balance) : '';
        return `${t === 'order' ? '🔨 Order' : '🧾 Sale'}${cust ? ' · ' + esc(cust) : ''}<br>${its.join(', ') || '—'}${olds}${bal}`;
    }

    // ---------- UI ----------
    function css() {
        const st = document.createElement('style');
        st.textContent = `
        #tgBadge { flex:0 0 auto; height:34px; min-width:34px; margin-left:6px; padding:0 8px; border-radius:17px; border:1.5px solid #C5A059; background:rgba(197,160,89,.15); color:#C5A059; font-size:.95rem; display:none; align-items:center; justify-content:center; gap:4px; cursor:pointer; vertical-align:middle; }
        #tgBadge span { background:#dc2626; color:#fff; border-radius:9px; font:800 .7rem 'Poppins',sans-serif; padding:1px 6px; }
        #tgModal { display:none; position:fixed; inset:0; background:rgba(0,0,0,.75); z-index:2690; align-items:center; justify-content:center; font-family:'Poppins',sans-serif; }
        #tgModal .tg-box { max-width:560px; width:94%; max-height:92vh; overflow-y:auto; background:#f8fafc; border-radius:14px; padding:14px; position:relative; box-sizing:border-box; color:#1e293b; }
        #tgModal * { box-sizing:border-box; }
        #tgModal h3 { margin:0 0 10px; color:#0f766e; font-size:1.1rem; padding-right:70px; }
        #tgModal .tg-x { position:absolute; right:10px; top:4px; border:none; background:none; font-size:1.8rem; color:#64748b; cursor:pointer; }
        #tgModal .tg-gear { position:absolute; right:44px; top:10px; border:none; background:none; font-size:1.15rem; cursor:pointer; }
        #tgModal .tg-card { background:#fff; border:1px solid #e2e8f0; border-radius:12px; padding:10px; margin-bottom:10px; display:grid; grid-template-columns:72px minmax(0,1fr); gap:10px; }
        #tgModal .tg-card img { width:72px; height:92px; object-fit:cover; border-radius:8px; background:#e2e8f0; cursor:pointer; }
        #tgModal .tg-ph { width:72px; height:92px; border-radius:8px; background:#e2e8f0; display:flex; align-items:center; justify-content:center; font-size:1.4rem; }
        #tgModal .tg-who { font-size:.75rem; color:#64748b; }
        #tgModal .tg-sum { font-size:.88rem; font-weight:600; margin:4px 0; line-height:1.4; word-break:break-word; }
        #tgModal .tg-txt { font-size:.82rem; background:#f1f5f9; border-left:3px solid #0f766e; border-radius:6px; padding:5px 8px; margin-top:4px; color:#334155; word-break:break-word; white-space:pre-wrap; }
        #tgModal .tg-err { font-size:.75rem; color:#b91c1c; }
        #tgModal .tg-btns { display:flex; gap:6px; margin-top:6px; }
        #tgModal .tg-btns button, #tgModal .tg-b { border:none; border-radius:8px; padding:8px 12px; font:700 .85rem 'Poppins',sans-serif; cursor:pointer; }
        #tgModal .ok { background:#16a34a; color:#fff; flex:1; }
        #tgModal .no { background:#fee2e2; color:#b91c1c; }
        #tgModal .tg-b { background:#0f766e; color:#fff; }
        #tgModal .tg-b.alt { background:#e2e8f0; color:#334155; }
        #tgModal input { width:100%; padding:9px; border:1px solid #cbd5e1; border-radius:8px; font:inherit; font-size:.9rem; }
        #tgModal label { display:block; font-size:.72rem; font-weight:700; color:#64748b; margin:10px 0 3px; }
        #tgModal .tg-note { font-size:.76rem; color:#64748b; margin-top:6px; line-height:1.45; }
        #tgModal .tg-row { display:flex; justify-content:space-between; align-items:center; gap:8px; background:#fff; border:1px solid #e2e8f0; border-radius:8px; padding:7px 9px; margin-top:6px; font-size:.85rem; }
        #tgModal .tg-empty { text-align:center; color:#64748b; padding:24px 8px; font-size:.9rem; }
        #tgBig { display:none; position:fixed; inset:0; background:rgba(0,0,0,.92); z-index:2800; align-items:center; justify-content:center; }
        #tgBig img { max-width:96vw; max-height:94vh; }`;
        document.head.appendChild(st);
    }
    function ensureModal() {
        if ($('tgModal')) return;
        const m = document.createElement('div'); m.id = 'tgModal';
        m.innerHTML = '<div class="tg-box"><button class="tg-gear" type="button" title="Setting" onclick="tgSettings()">⚙️</button><button class="tg-x" type="button" onclick="tgClose()">&times;</button><div id="tgBody"></div></div>';
        document.body.appendChild(m);
        const big = document.createElement('div'); big.id = 'tgBig'; big.onclick = () => { big.style.display = 'none'; };
        big.innerHTML = '<img alt="">'; document.body.appendChild(big);
    }
    async function openInbox() {
        ensureModal();
        $('tgModal').style.display = 'flex';
        if (!token()) return renderSettings();
        renderList();
        poll(true);
    }
    window.tgOpen = openInbox;
    window.tgClose = () => { $('tgModal').style.display = 'none'; };
    function renderList() {
        let h = `<h3>📥 Telegram parchi ${busy ? '<small style="font-size:.7rem;color:#94a3b8">⏳ la raha hoon…</small>' : ''}</h3>`;
        if (!pending.length) h += `<div class="tg-empty">Koi pending parchi nahi.<br><button type="button" class="tg-b alt" style="margin-top:10px" onclick="tgPoll()">🔄 Abhi dekho</button></div>`;
        h += pending.map(x => `<div class="tg-card">
            ${x.hasPhoto ? `<img id="tgi_${esc(x.id)}" alt="" onclick="tgBig('${esc(x.id)}')">` : `<div class="tg-ph">${x.text ? '💬' : '📄'}</div>`}
            <div><div class="tg-who">👤 ${esc(x.fromName)} · ${new Date(x.sentAt).toLocaleString('en-IN', { day: 'numeric', month: 'short', hour: 'numeric', minute: '2-digit' })}${x.caption ? ' · "' + esc(x.caption) + '"' : ''}</div>
            ${x.text ? `<div class="tg-txt">"${esc(x.text)}"</div>` : ''}
            <div class="tg-sum">${x.raw ? summary(x) : '—'}</div>${x.err ? `<div class="tg-err">⚠ ${esc(x.err)}</div>` : ''}
            <div class="tg-btns"><button type="button" class="ok" onclick="tgApprove('${esc(x.id)}')" ${x.hasPhoto || x.text ? '' : 'disabled'}>✅ Theek hai</button><button type="button" class="no" onclick="tgReject('${esc(x.id)}')">❌ Hatao</button></div></div></div>`).join('');
        $('tgBody').innerHTML = h;
        pending.forEach(async x => { if (!x.hasPhoto) return; const im = $('tgi_' + x.id); if (!im || im.src) return; const p = await getItem(PHOTO, x.id).catch(() => null); if (p && p.data && $('tgi_' + x.id)) $('tgi_' + x.id).src = 'data:image/jpeg;base64,' + p.data; });
    }
    window.tgPoll = async () => { renderList(); await poll(true); renderList(); };
    window.tgBig = id => { const im = $('tgi_' + id); if (!im || !im.src) return; $('tgBig').querySelector('img').src = im.src; $('tgBig').style.display = 'flex'; };
    window.tgApprove = async function (id) {
        const x = pending.find(p => p.id === id); if (!x) return;
        let p = { data: '' };
        if (x.hasPhoto) { p = await getItem(PHOTO, id).catch(() => null); if (!p || !p.data) return alert('Photo nahi mili.'); }
        else if (!x.text) return alert('Is parchi me photo / message nahi hai.');
        let raw = x.raw;
        if (!raw) { // pehle Gemini fail hua tha: ab dobara padho
            $('tgBody').innerHTML = '<div class="tg-empty">⏳ Gemini se padh raha hoon…</div>';
            try { raw = x.hasPhoto ? await window.PhotoSlipCore.read(p.data) : await window.PhotoSlipCore.readText(x.text); } catch (e) { renderList(); return alert('Gemini nahi padh paya: ' + e.message); }
        }
        raw = Object.assign({}, raw);
        if (x.hint) raw._force = x.hint;
        await updateItem(COL, id, { status: 'approved', approvedAt: new Date().toISOString() });
        if (x.hasPhoto) deleteItem(PHOTO, id).catch(() => {});
        if (token() && x.chatId) say(x.chatId, '✅ Maalik ne parchi manzoor ki' + (x.caption ? ': ' + x.caption : '') + '.');
        tgClose();
        window.PhotoSlipCore.fill(raw, p.data);
        refresh();
    };
    window.tgReject = async function (id) {
        if (!confirm('Ye parchi hata dein?')) return;
        await updateItem(COL, id, { status: 'rejected', rejectedAt: new Date().toISOString() });
        deleteItem(PHOTO, id).catch(() => {});
        await refresh(); renderList();
    };

    // ---------- setting: token + salesman ----------
    async function renderSettings(msg) {
        ensureModal(); await loadCfg();
        const has = !!token();
        let h = `<h3>⚙️ Telegram bot</h3>${msg ? `<div class="tg-note" style="color:#15803d;font-weight:700">${esc(msg)}</div>` : ''}
            <label>Bot token (BotFather se) ${has ? '· lagaa hua ✓' : ''}</label><input id="tgTok" type="password" autocomplete="off" placeholder="${has ? '•••••••• (badalna ho to naya daalo)' : 'yahan paste karo'}">
            <div style="display:flex;gap:6px;margin-top:8px"><button type="button" class="tg-b" onclick="tgSaveTok()">Save + jaanch</button>${has ? '<button type="button" class="tg-b alt" onclick="tgDelTok()">Hatao</button>' : ''}</div>
            <div class="tg-note">Token sirf is phone me rehta hai, kisi ko mat bhejna. Jis phone me token hoga wahi Telegram se photo layega. Pending parchi har phone / laptop par dikhegi.</div>`;
        h += `<label>✅ Jude hue salesman</label>` + (cfg.allowed.length ? cfg.allowed.map((a, i) => `<div class="tg-row"><span>👤 ${esc(a.name)}</span><button type="button" class="tg-b alt" onclick="tgDrop(${i})">Hatao</button></div>`).join('') : '<div class="tg-note">Abhi koi nahi.</div>');
        h += `<label>🙋 Jinhone bot ko message kiya (abhi jude nahi)</label>` + (cfg.unknown.length ? cfg.unknown.map((a, i) => `<div class="tg-row"><span>${esc(a.name)} <small style="color:#94a3b8">ID ${esc(a.id)}</small></span><button type="button" class="tg-b" onclick="tgAllow(${i})">Jodo</button></div>`).join('') : '<div class="tg-note">Salesman bot ko Telegram par "Start" dabaye ya koi photo bheje, phir neeche dabao.</div>');
        h += `<div style="display:flex;gap:6px;margin-top:12px"><button type="button" class="tg-b alt" onclick="tgRefreshSet()">🔄 Naye log dekho</button>${has ? '<button type="button" class="tg-b alt" onclick="tgOpen()">📥 Pending list</button>' : ''}</div>`;
        $('tgBody').innerHTML = h;
    }
    window.tgSettings = () => renderSettings();
    window.tgSaveTok = async function () {
        const v = ($('tgTok').value || '').trim();
        if (v) { if (!/^\d+:[\w-]{20,}$/.test(v)) return alert('Token sahi nahi lag raha. BotFather wala poora token paste karo (jaise 7712345678:AAH...).'); localStorage.setItem(TK, v); }
        if (!token()) return;
        try { const me = await tg('getMe'); localStorage.removeItem(LOCK); await poll(true); badge(); renderSettings(`✓ Bot juda: @${me.username}`); }
        catch (e) { renderSettings(); alert('Bot se baat nahi hui: ' + e.message); }
    };
    window.tgDelTok = () => { if (!confirm('Is phone se bot token hata dein?')) return; localStorage.removeItem(TK); badge(); renderSettings('Token hata diya'); };
    window.tgAllow = async i => { const a = cfg.unknown.splice(i, 1)[0]; if (!a) return; cfg.allowed.push({ id: a.id, name: a.name }); await saveCfg(); renderSettings(`✓ ${a.name} jud gaye. Ab inki photo pending me aayegi.`); };
    window.tgDrop = async i => { const a = cfg.allowed[i]; if (!a || !confirm(a.name + ' ko hata dein?')) return; cfg.allowed.splice(i, 1); await saveCfg(); renderSettings(); };
    window.tgRefreshSet = async () => { localStorage.removeItem(LOCK); await poll(true); renderSettings(); };
    window.TgInbox = { hintOf, summary, poll, refresh, count: () => pending.length };

    function start() {
        if (!isOwner()) return;
        css();
        let t = 0;
        const go = () => { // 📷 icon aane ka intezaar, phir badge
            if (!$('psHdrBtn') && t++ < 20) return setTimeout(go, 500);
            refresh(); setTimeout(refresh, 4000); // login hone me waqt lagta hai
            setTimeout(() => poll(false), 2500);
            setInterval(() => { if (document.visibilityState === 'visible') poll(false); }, 3 * 60 * 1000);
        };
        go();
    }
    if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', start); else start();
})();
