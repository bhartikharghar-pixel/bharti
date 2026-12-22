/* v113 (website): Ek parchi ki saari purchase ek line me (app ParchiGroup.kt jaisa). parchiId, ya purani: ek vyapari + ek minute + ek type.
 * Sirf dikhana; kuch nahi likhta. */
(function () {
    const SUM = ['totalAmount', 'grandTotal', 'dueAmount', 'pendingAmount', 'paidAmount', 'advanceAmount', 'paidCash', 'paidBank', 'totalWeight', 'totalNetWeight',
        'totalStoneWeight', 'totalFineWeight', 'gstAmount', 'totalMaking', 'totalOther', 'totalPieces', 'discountAmount', 'systemAmount', 'merchantSlipAmount'];
    const num = v => parseFloat(v) || 0;
    const skip = p => p.type === 'Rate Cut (Settlement)' || String(p.category || '').includes('Jobwork');
    const legacy = p => `${p.merchantId}|${String(p.date || '').slice(0, 16)}|${p.type || ''}`;
    function groups(list) {
        const cnt = {};
        list.forEach(p => { if (!p.parchiId && !skip(p)) cnt[legacy(p)] = (cnt[legacy(p)] || 0) + 1; });
        const out = new Map();
        list.forEach((p, i) => {
            const k = p.parchiId ? 'P:' + p.parchiId : (!skip(p) && cnt[legacy(p)] > 1 ? 'L:' + legacy(p) : 'S:' + i);
            if (!out.has(k)) out.set(k, []);
            out.get(k).push(p);
        });
        return [...out.entries()].map(([k, g]) => ({ key: k, items: g.sort((a, b) => num(a.purchaseNo) - num(b.purchaseNo)) }));
    }
    function merged(g) {
        const m = Object.assign({}, g[0]);
        SUM.forEach(k => { if (g.some(p => p[k] !== undefined)) m[k] = Math.round(g.reduce((a, p) => a + num(p[k]), 0) * 1000) / 1000; });
        m.itemDetails = g.flatMap(p => p.itemDetails || []);
        m.payments = g.flatMap(p => p.payments || []);
        if (new Set(g.map(p => p.purity)).size > 1) m.purity = 'Mix';
        m.category = `Parchi (${g.length} line)`;
        m.purchaseNo = g.map(p => p.purchaseNo || p.id).join(',');
        m._ids = g.map(p => String(p.id));
        m._pnos = g.map(p => String(p.purchaseNo || '')).filter(Boolean);
        m._members = g;
        return m;
    }
    // Hisaab ke liye: ek parchi me bhi Fixed (making line) aur Unfixed alag jod, taaki paisa aur sona dono sahi gine (app v124 jaisa)
    const merge = list => groups(list).flatMap(x => { const by = new Map(); x.items.forEach(p => { const t = p.type || ''; if (!by.has(t)) by.set(t, []); by.get(t).push(p); }); return [...by.values()].map(t => t.length === 1 ? t[0] : merged(t)); });
    const ids = p => p._ids || [String(p.id)];
    function owns(p, c) {
        if (c.purchaseId) return ids(p).includes(String(c.purchaseId));
        const note = String(c.note || '').toLowerCase();
        const refs = (p._pnos || [String(p.purchaseNo || p.id)]).concat(ids(p)).filter(Boolean);
        return refs.some(r => new RegExp('\\bpur-' + String(r).toLowerCase().replace(/[.*+?^${}()|[\]\\-]/g, '\\$&') + '\\b').test(note));
    }
    /** Purchase list ke liye: list ko parchi ke kram me, har item par __pch = { key, n, first, sum } */
    function flat(list) {
        const out = [];
        groups(list).forEach(g => {
            if (g.items.length === 1) { delete g.items[0].__pch; out.push(g.items[0]); return; }
            const sum = merged(g.items);
            g.items.forEach((p, i) => { p.__pch = { key: g.key.replace(/[^a-zA-Z0-9]/g, ''), n: g.items.length, first: i === 0, sum, ids: sum._ids }; out.push(p); });
        });
        return out;
    }
    function toggle(key) {
        document.querySelectorAll(`[data-pch="${key}"]`).forEach(el => { el.style.display = el.style.display === 'none' ? '' : 'none'; });
    }
    window.BJParchi = { groups, merge, merged, ids, owns, flat, toggle };
})();
