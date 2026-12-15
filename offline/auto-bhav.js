// ─── AAJ KA BHAV APNE-AAP (din me 2 baar: 10 baje aur 4 baje) ─────────────────
// GitHub par ek chhota kaam All India Bullion (Zaveri Bazar, Mumbai) se 24K aur Chaandi 999
// ka bhav laakar "bhav" branch me rates.json rakhta hai (.github/workflows/bhav.yml).
// Ye file wo bhav padh kar Settings ke 'gold_rates' me seedha bhar deti hai.
//  - 22K, 18K aur 925 pehle ki tarah 24K / Chaandi se (dukaan ke apne anupaat se) bante hain.
//  - Naya bhav pichhle se 3% se zyada alag ho to seedha nahi lagta, malik se poochta hai.
//  - Haath se bhara bhav (feed ke baad) jeet-ta hai; agla feed aane tak wahi chalega.
//  - Feed na aaye to kuch nahi badalta, roz wala "Aaj ka bhav" box pehle ki tarah aata hai.
// Har page jo getSetting('gold_rates') padhta hai, uske db.js ke turant baad ye file lagti hai.
(function () {
    if (window.__bjAutoBhav) return;
    window.__bjAutoBhav = true;

    const FEED = 'https://raw.githubusercontent.com/bhartikharghar-pixel/bharti/bhav/rates.json';
    const MAX_JUMP = 0.03;          // 3% se zyada farak ho to poochho
    const MAX_AGE_H = 20;           // 20 ghante se purana feed nahi lagega
    const CHECK_MIN = 10;           // page khula rahe to har 10 minute dekho

    const n = v => { const x = parseFloat(v); return isFinite(x) ? x : 0; };
    const inr = v => '₹' + Math.round(n(v)).toLocaleString('en-IN');
    function ratio(part, whole, def) { const p = n(part), w = n(whole); const r = (p > 0 && w > 0) ? p / w : 0; return (r > 0.5 && r < 1) ? r : def; }
    function isSalesman() { return !!window.BJ_SALESMAN; }

    let feedCache = null, feedAt = 0, busy = null;

    async function getFeed() {
        if (feedCache && Date.now() - feedAt < 60 * 1000) return feedCache;
        const ctl = typeof AbortController !== 'undefined' ? new AbortController() : null;
        const t = setTimeout(() => { try { ctl && ctl.abort(); } catch (e) {} }, 4000);
        try {
            const r = await fetch(FEED + '?t=' + Math.floor(Date.now() / 60000), { cache: 'no-store', signal: ctl ? ctl.signal : undefined });
            if (!r.ok) return null;
            const j = await r.json();
            const r24 = n(j.rate24k), sil = n(j.rateSilver), at = Date.parse(j.fetchedAt);
            if (!(r24 >= 30000 && r24 <= 500000) || !(sil >= 30000 && sil <= 1000000) || !at) return null;
            if (Date.now() - at > MAX_AGE_H * 3600 * 1000) return null;
            feedCache = { rate24k: r24, rateSilver: sil, fetchedAt: new Date(at).toISOString(), siteTime: String(j.siteTime || '') };
            feedAt = Date.now();
            return feedCache;
        } catch (e) { return null; } finally { clearTimeout(t); }
    }

    function slotName(iso) {
        const d = new Date(iso);
        const h = d.getHours();
        return h < 13 ? 'Subah' : 'Shaam';
    }

    function buildValue(old, f) {
        old = old || {};
        return Object.assign({}, old, {
            rate24k: String(f.rate24k),
            rate22k: String(Math.round(f.rate24k * ratio(old.rate22k, old.rate24k, 0.9166))),
            rate18k: String(Math.round(f.rate24k * ratio(old.rate18k, old.rate24k, 0.75))),
            rateSilver: String(f.rateSilver),
            rateSilver925: String(Math.round(f.rateSilver * ratio(old.rateSilver925, old.rateSilver, 0.925))),
            updatedAt: new Date().toISOString(),
            autoFeedAt: f.fetchedAt,
            autoSource: 'allindiabullion.com'
        });
    }

    // Is feed ka kya karna hai: 'none' | 'mark' | 'apply' | 'ask'
    function decide(old, f) {
        old = old || {};
        if (!f) return 'none';
        const fAt = Date.parse(f.fetchedAt), t = k => Date.parse(old[k] || '') || 0;
        if (t('autoFeedAt') >= fAt) return 'none';      // ye feed pehle hi lag chuka
        if (t('autoSkipFeed') >= fAt) return 'none';    // malik ne "Purana rakho" kaha tha
        if (t('updatedAt') > fAt) return 'none';        // feed ke baad kisi ne haath se bhav bhara
        const o24 = n(old.rate24k), oS = n(old.rateSilver);
        if (o24 === f.rate24k && oS === f.rateSilver) return 'mark';
        const jump = (o24 > 0 && Math.abs(f.rate24k - o24) / o24 > MAX_JUMP) || (oS > 0 && Math.abs(f.rateSilver - oS) / oS > MAX_JUMP);
        return jump ? 'ask' : 'apply';
    }

    async function save(value) {
        if (isSalesman()) return false;          // salesman Settings nahi badal sakta
        try { await updateItem('settings', { key: 'gold_rates', value }); return true; }
        catch (e) { console.warn('[AutoBhav] save nahi hua', e); return false; }
    }

    function el(tag, css, text) { const e = document.createElement(tag); if (css) e.style.cssText = css; if (text != null) e.textContent = text; return e; }

    function banner(msg, withRefresh) {
        const old = document.getElementById('bjAutoBhavBanner'); if (old) old.remove();
        const b = el('div', 'position:fixed; top:10px; left:50%; transform:translateX(-50%); z-index:99999; box-sizing:border-box; width:min(460px, calc(100vw - 20px)); background:#065f46; color:#fff; padding:10px 12px; border-radius:10px; box-shadow:0 6px 20px rgba(0,0,0,.25); font-size:0.85rem; display:flex; gap:8px; align-items:center; flex-wrap:wrap;');
        b.id = 'bjAutoBhavBanner';
        b.appendChild(el('span', 'flex:1 1 180px; min-width:0; overflow-wrap:anywhere;', msg));
        if (withRefresh) {
            const r = el('button', 'background:#fff; color:#065f46; border:none; padding:6px 10px; border-radius:6px; font-weight:800; cursor:pointer;', 'Page refresh');
            r.onclick = () => window.location.reload();
            b.appendChild(r);
        }
        const x = el('button', 'background:none; color:#fff; border:none; font-size:1.2rem; cursor:pointer; padding:0 4px;', '×');
        x.onclick = () => b.remove();
        b.appendChild(x);
        document.body.appendChild(b);
        if (!withRefresh) setTimeout(() => { try { b.remove(); } catch (e) {} }, 8000);
    }

    function askBox(old, f, onDone) {
        if (isSalesman() || document.getElementById('bjAutoBhavAsk')) return;
        const o24 = n(old.rate24k), oS = n(old.rateSilver);
        const pct = (a, b) => b ? ((a - b) / b * 100).toFixed(1) + '%' : '';
        const wrap = el('div', 'position:fixed; inset:0; z-index:99998; background:rgba(15,23,42,.55); display:flex; align-items:center; justify-content:center; padding:12px; box-sizing:border-box;');
        wrap.id = 'bjAutoBhavAsk';
        const box = el('div', 'background:#fff; color:#0f172a; border-radius:12px; padding:16px; box-sizing:border-box; width:min(420px, 100%); max-height:90vh; overflow-y:auto;');
        box.appendChild(el('h3', 'margin:0 0 6px; color:#b45309; font-size:1.05rem;', 'Naya bhav kaafi alag hai'));
        box.appendChild(el('p', 'margin:0 0 10px; font-size:0.8rem; color:#64748b;',
            `${slotName(f.fetchedAt)} ka site bhav pichhle bhav se 3% se zyada alag hai, isliye seedha nahi lagaya.`));
        const tbl = el('div', 'display:grid; grid-template-columns:auto 1fr 1fr; gap:4px 10px; font-size:0.9rem; margin-bottom:12px;');
        [['', 'Pichhla', 'Naya'],
         ['24K (10 g)', inr(o24), inr(f.rate24k) + ' (' + pct(f.rate24k, o24) + ')'],
         ['Chaandi (1 kg)', inr(oS), inr(f.rateSilver) + ' (' + pct(f.rateSilver, oS) + ')']]
            .forEach((row, i) => row.forEach(c => tbl.appendChild(el('div', (i === 0 ? 'font-size:0.75rem; color:#64748b;' : 'font-weight:700;') + ' min-width:0; overflow-wrap:anywhere;', c))));
        box.appendChild(tbl);
        const btns = el('div', 'display:flex; gap:8px; flex-wrap:wrap;');
        const yes = el('button', 'flex:2 1 150px; background:#16a34a; color:#fff; border:none; padding:12px; border-radius:8px; font-weight:800; cursor:pointer;', 'Naya bhav lagao');
        const no = el('button', 'flex:1 1 110px; background:#e2e8f0; color:#334155; border:none; padding:12px; border-radius:8px; font-weight:700; cursor:pointer;', 'Purana rakho');
        yes.onclick = async () => {
            yes.disabled = no.disabled = true;
            const ok = await save(buildValue(old, f));
            wrap.remove();
            if (ok) { const m = document.getElementById('rateAskModal'); if (m) m.style.display = 'none'; banner(`Naya bhav laga: 24K ${inr(f.rate24k)}, Chaandi ${inr(f.rateSilver)}. Bill ke liye page refresh karein.`, true); onDone && onDone(); }
            else alert('Bhav save nahi hua, internet dekh kar dobara koshish karein.');
        };
        no.onclick = async () => {
            yes.disabled = no.disabled = true;
            await save(Object.assign({}, old, { autoSkipFeed: f.fetchedAt }));
            wrap.remove();
        };
        btns.appendChild(yes); btns.appendChild(no);
        box.appendChild(btns);
        wrap.appendChild(box);
        document.body.appendChild(wrap);
    }

    // Purana bhav lo, feed dekho, aur jo karna ho karo. Jo bhav ab chalna chahiye wo lautao.
    async function check(old, fromBackground) {
        const f = await getFeed();
        const what = decide(old, f);
        if (what === 'none') return old;
        if (what === 'mark') { const v = Object.assign({}, old, { autoFeedAt: f.fetchedAt, updatedAt: new Date().toISOString() }); save(v); return v; }
        if (what === 'ask') {
            const show = () => askBox(old || {}, f);
            if (document.body) show(); else document.addEventListener('DOMContentLoaded', show);
            return old;
        }
        const value = buildValue(old, f);
        if (isSalesman()) return value;           // salesman ke bill me naya bhav, save malik ke phone se
        const ok = await save(value);
        if (ok) {
            const msg = `${slotName(f.fetchedAt)} ka bhav apne-aap laga: 24K ${inr(f.rate24k)}, Chaandi ${inr(f.rateSilver)}` + (fromBackground ? '. Bill ke liye page refresh karein.' : '');
            const show = () => banner(msg, !!fromBackground);
            if (document.body) show(); else document.addEventListener('DOMContentLoaded', show);
            return value;
        }
        return old;
    }

    // getSetting('gold_rates') ko lapet do, taaki har page ko taaza bhav mile
    if (typeof window.getSetting === 'function') {
        const orig = window.getSetting;
        window.getSetting = async function (key) {
            const v = await orig.apply(this, arguments);
            if (key !== 'gold_rates') return v;
            if (!busy) busy = check(v, false).catch(() => v).finally(() => { setTimeout(() => { busy = null; }, 5000); });
            try { return (await busy) || v; } catch (e) { return v; }
        };
        window.bjAutoBhavOrigGetSetting = orig;
    }

    // Page khula rahe to beech me aaya bhav bhi lag jaye
    async function background() {
        if (document.hidden || !window.bjAutoBhavOrigGetSetting) return;
        try {
            const cur = await window.bjAutoBhavOrigGetSetting('gold_rates');
            await check(cur, true);
        } catch (e) {}
    }
    setInterval(background, CHECK_MIN * 60 * 1000);
    document.addEventListener('visibilitychange', () => { if (!document.hidden) background(); });
})();
