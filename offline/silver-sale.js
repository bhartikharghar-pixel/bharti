/* Chaandi product se bikri (app Bharti Pro v132 jaisa): "payal" likho to Payal product, har box me Payal kitna bacha.
 * Product dabao = sabse kam Payal wala box apne aap; box ki line dabao = wahi box. Wazan usi box ke Payal item se ghatta hai. */
(function () {
    const num = v => parseFloat(v) || 0;
    const wt = i => num(i.netWt) > 0 ? num(i.netWt) : num(i.grossWt);
    const isSilv = i => String(i.metal || '').toLowerCase() === 'silver' || /SIL|92\.5|99\.9|CHANDI/i.test(String(i.purity || ''));
    const esc = s => String(s == null ? '' : s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
    function groups(term, list, cart) {
        const t = String(term || '').trim().toLowerCase(); if (t.length < 2) return [];
        const inCart = new Set((cart || []).map(c => String(c.id)));
        const m = new Map();
        (list || []).forEach(i => {
            if (i.status !== 'stock' || !String(i.barcode || '').toUpperCase().startsWith('LOOSE') || !isSilv(i)) return;
            const p = String(i.product || '').trim(); if (!p || !p.toLowerCase().includes(t) || wt(i) <= 0.0005 || inCart.has(String(i.id))) return;
            if (!m.has(p)) m.set(p, []); m.get(p).push(i);
        });
        return [...m.entries()].map(([p, items]) => ({ p, items: items.sort((a, b) => wt(a) - wt(b)) })).sort((a, b) => a.p.localeCompare(b.p));
    }
    function render(term, list, box, cart, onPick) {
        const gs = groups(term, list, cart);
        gs.forEach(g => {
            const d = document.createElement('div');
            d.className = 'suggestion-item';
            d.style.background = '#f8fafc';
            d.innerHTML = `<b>🥈 ${esc(g.p)}</b> <small style="color:#64748b;">${g.items.length} box • kul ${g.items.reduce((a, i) => a + wt(i), 0).toFixed(3)} g</small> <span style="float:right;color:#1565c0;font-weight:600;">Chuno →</span>`;
            d.onclick = () => onPick(g.items[0]);
            box.appendChild(d);
            g.items.forEach((i, k) => {
                const r = document.createElement('div');
                r.className = 'suggestion-item';
                r.style.paddingLeft = '22px';
                r.innerHTML = `${esc(i.category)} • ${esc(i.purity)}${k === 0 ? ' <small style="color:#64748b;">(apne aap)</small>' : ''} <span style="float:right;color:#C5A059;font-weight:600;">${wt(i).toFixed(3)} g</span>`;
                r.onclick = () => onPick(i);
                box.appendChild(r);
            });
        });
        if (gs.length) box.style.display = 'block';
        return gs;
    }
    window.BJSilverSale = { groups, render };
})();
