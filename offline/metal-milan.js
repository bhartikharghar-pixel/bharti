// Dukaan Stock (Net / Langadi) ka milan: bill cancel / edit, "Wapas" kiya maal, wazan badla, order ke liye rakha maal.
// Native app me yahi niyam: native-app data/MetalMilan.kt. Dono saath badlo.
// h = { day, isGold, safeNet, isMix, num } (quick.html ke apne function)
(function () {
    const FIELDS = ['id', 'barcode', 'stockId', 'inventoryId', 'itemId', 'fromInventory', 'category', 'itemName', 'name', 'purity', 'metal', 'netWt', 'grossWt', 'stoneWt', 'weight'];
    const arr = v => Array.isArray(v) ? v : [];

    // ---------- likhne wale (sales.html, inventory.html) ----------
    // Bill edit: us waqt tak ka maal yaad rakho, taaki wapas aaya / naya gaya maal usi din dikhe
    const slim = items => arr(items).filter(i => i && !i.isOldGold).map(i => { const o = {}; FIELDS.forEach(k => { if (i[k] !== undefined && i[k] !== null && typeof i[k] !== 'object') o[k] = i[k]; }); return o; });
    const n3 = v => (parseFloat(v) || 0).toFixed(3);
    const idOf = i => String(i.id || i.stockId || i.barcode || '');
    const editKey = l => slim(l).map(i => idOf(i) + '|' + n3(i.netWt || i.weight)).sort().join(',');
    window.bjStockEdits = function (oldSale, newItems) {
        const prev = arr(oldSale && oldSale.stockEdits);
        if (!oldSale || editKey(oldSale.items) === editKey(newItems)) return prev;
        return prev.concat([{ at: new Date().toISOString(), before: slim(oldSale.items) }]);
    };
    // Hataya maal wapas stock me: kab hata tha, kab wapas aaya
    window.bjBackLog = function (item, net) {
        const l = arr(item && item.backLog);
        return item && item.removeDate ? l.concat([{ out: item.removeDate, back: new Date().toISOString(), wt: +(+net || 0).toFixed(3) }]) : l;
    };
    window.bjWtLog = function (item, before, after) {
        const l = arr(item && item.wtLog);
        return Math.abs(before - after) < 0.0005 ? l : l.concat([{ date: new Date().toISOString(), before: +(+before).toFixed(3), after: +(+after).toFixed(3) }]);
    };

    // ---------- padhne wale (quick.html) ----------
    const key = (i, h) => idOf(i) + '|' + h.safeNet(i).toFixed(3);
    const minus = (a, b, h) => { const c = {}; b.forEach(i => { const k = key(i, h); c[k] = (c[k] || 0) + 1; }); return a.filter(i => { const k = key(i, h); if (c[k]) { c[k]--; return false; } return true; }); };

    // Bill ka stock maal: base = bill ke din gaya; flows = baad ke din wapas aaya / naya gaya
    function saleMoves(s, h, inv, active) {
        const cancelled = s.status === 'cancelled';
        const items = arr(s.items).filter(i => i && !i.isOldGold);
        const ed = arr(s.stockEdits).filter(e => e && e.at && Array.isArray(e.before));
        if (!cancelled && !ed.length) return { base: items, flows: [] };
        const D = h.day(s.date);
        const st = [{ d: D, l: ed.length ? ed[0].before : items, y: '' }];
        ed.forEach((e, k) => { const d = h.day(e.at); st.push({ d: d < D ? D : d, l: k + 1 < ed.length ? ed[k + 1].before : items, y: 'edit' }); });
        if (cancelled) {
            const d = h.day(s.cancelledAt || s.date);
            // cancel ke baad bhi stock me wapas nahi aaya maal (tick hataya tha / item abhi bhi bika hua)
            const stuck = s.stockReturned === false ? items : items.filter(i => { const v = inv[String(i.id || i.stockId || '')]; return v && v.status === 'sold' && !active.has(String(v.id)); });
            st.push({ d: d < D ? D : d, l: stuck, y: 'cancel' });
        }
        const days = [];
        st.forEach(x => { const p = days[days.length - 1]; if (p && p.d === x.d) { p.l = x.l; p.y = x.y; } else days.push(x); });
        const flows = [];
        for (let k = 1; k < days.length; k++) {
            minus(days[k - 1].l, days[k].l, h).forEach(i => flows.push({ d: days[k].d, item: i, isIn: true, y: days[k].y }));
            minus(days[k].l, days[k - 1].l, h).forEach(i => flows.push({ d: days[k].d, item: i, isIn: false, y: days[k].y }));
        }
        return { base: days[0].l, flows };
    }

    // Item ke "Wapas" aur wazan badlav: [{ d, wt, isIn, y }]
    function itemMoves(i, h, start) {
        const out = [];
        if (i.status === 'cancelled') return out;
        arr(i.backLog).forEach(b => {
            const o = h.day(b && b.out), k = h.day(b && b.back), w = h.num(b && b.wt);
            if (!o || !k || o === k || !(w > 0)) return;
            out.push({ d: o, wt: w, isIn: false, y: 'nikala' }, { d: k, wt: w, isIn: true, y: 'wapas' });
        });
        const ad = h.day(i.addedDate || i.date || '');
        arr(i.wtLog).forEach(l => {
            const d = h.day(l && l.date); if (!d) return;
            if (i.source !== 'purchase' && ad > start) return; // aaya wali line me naya wazan pehle se hai
            const v = h.num(l.after) - h.num(l.before);
            if (Math.abs(v) >= 0.0005) out.push({ d, wt: Math.abs(v), isIn: v > 0, y: 'wazan' });
        });
        return out;
    }

    // Purana lock: closing me order ke liye rakha maal nahi tha. Us din kitna rakha tha
    function reservedAt(list, h, ds) {
        const r = { net: 0, mix: 0 };
        list.forEach(i => {
            if (!i || !i.reservedDate && i.status !== 'order_reserved') return;
            if (!h.isGold(i)) return;
            const rd = h.day(i.reservedDate || i.addedDate || i.date || '');
            if (!rd || rd > ds) return;
            const sd = h.day(i.soldDate || '');
            if (i.status !== 'order_reserved' && !(i.status === 'sold' && sd > ds)) return;
            if (h.isMix(i)) r.mix += h.safeNet(i); else r.net += h.safeNet(i);
        });
        return r;
    }

    // Farak kahan se? shaq wali cheezein: [{ t, w, y }]
    function clues(o) { // { farak, start, today, lock, inventory, sales, purchases, orders, h }
        const h = o.h, out = [], f = Math.abs(o.farak);
        const nm = i => [i.barcode, i.category || i.itemName || i.name].filter(Boolean).join(' ') || 'Item';
        const gone = i => h.day(i.removeDate || i.soldDate || '');
        const same = o.inventory.filter(i => i && h.isGold(i) && Math.abs(h.safeNet(i) - f) < 0.0005 &&
            (o.farak > 0 ? (i.status === 'stock' || i.status === 'order_reserved') : ((i.status === 'sold' || i.status === 'removed') && gone(i) > o.start)));
        same.slice(0, 6).forEach(i => out.push({ t: nm(i), w: h.safeNet(i), y: 'Iska wazan bilkul farak jitna hai' + (i.removeCancelled ? ' (pehle hataya tha, phir wapas aaya)' : '') }));
        if (o.farak > 0) {
            const by = {}; o.inventory.forEach(i => { if (i && i.id !== undefined) by[String(i.id)] = i; });
            let n = 0;
            o.sales.forEach(s => {
                if (!s || s.status === 'cancelled') return;
                arr(s.items).forEach(it => {
                    if (!it || it.isOldGold || n >= 6) return;
                    const v = by[String(it.id || it.stockId || '')];
                    if (v && v.status === 'stock' && h.isGold(v) && h.safeNet(v) > 0 && Math.abs(h.safeNet(v) - h.safeNet(it)) < 0.0005) { n++; out.push({ t: nm(v), w: h.safeNet(v), y: `Bill ${s.invoiceNo || ''} me bika hua hai, par stock me bhi hai` }); }
                });
            });
        }
        const lk = Date.parse((o.lock && o.lock.lockedAt) || '');
        const late = x => { const id = String((x && x.id) || ''); return !isNaN(lk) && /^\d{13}$/.test(id) && +id > lk && h.day(x.date) !== '' && h.day(x.date) <= o.start; };
        o.purchases.filter(late).slice(0, 5).forEach(p => out.push({ t: 'Purchase ' + (p.category || ''), w: h.num(p.totalWeight || p.totalNetWeight || p.totalNetWt), y: `Lock ke baad ${h.day(p.date)} ki tareekh me daali` }));
        o.sales.filter(s => late(s) && s.status !== 'cancelled').slice(0, 5).forEach(s => out.push({ t: 'Bill ' + (s.invoiceNo || ''), w: 0, y: `Lock ke baad ${h.day(s.date)} ki tareekh me bana` }));
        o.orders.filter(x => x && x.status === 'cancelled' && x.jobType !== 'Repair' && h.day(x.cancelledAt || '') > o.start && h.day(x.cancelledAt || '') <= o.today).slice(0, 5)
            .forEach(x => out.push({ t: 'Order ' + (x.invoiceNo || x.id || ''), w: 0, y: 'Cancel hua: iska maal / karigar ka sona stock me wapas aaya ho sakta hai' }));
        if (o.lock && o.lock.autoLocked) out.push({ t: `${o.start} apne aap lock hua tha`, w: 0, y: 'Us din ka closing hisaab se bana, inventory se nahi. Us din ka farak bhi aaj isi me dikhta hai' });
        return out;
    }

    window.bjMetal = { saleMoves, itemMoves, reservedAt, clues };
    if (typeof module !== 'undefined') module.exports = window.bjMetal;
})();
