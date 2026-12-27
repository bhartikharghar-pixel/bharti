/* 27 Dec (malik): purani book (diary) ka hisaab. Purani girvi / purani udhari par PEHLE aaya hua paisa grahak ke khaate me likho,
 * daybook / Quick Book / galla / bank me kahin nahi (na aaj, na purani tareekh me). Payment par nishan: oldBook: true, mode 'Purani book'; cashflow nahi banta.
 * sales() / loans(): din ke hisaab wale page inhi se list lete hain (asli record nahi badalta, sirf dikhane ki copy). App: data/OldBook.kt */
(function () {
    const MODE = 'Purani book', FAR = '1900-01-01T00:00:00.000Z';
    const has = p => Array.isArray(p) && p.some(x => x && x.oldBook);
    const drop = p => p.filter(x => !(x && x.oldBook));
    const sales = l => (l || []).map(s => s && s.isOldKhataEntry ? Object.assign({}, s, { date: FAR }, has(s.payments) ? { payments: drop(s.payments) } : {}) : s);
    const loans = l => (l || []).map(x => {
        if (!x || !(x.oldBook || has(x.payments))) return x;
        const c = Object.assign({}, x), ps = Array.isArray(x.payments) ? x.payments : [];
        if (x.oldBook) c.date = FAR;
        if (has(ps)) {
            const last = ps.slice().sort((a, b) => new Date(a.date) - new Date(b.date)).pop();
            c.payments = drop(ps);
            if (x.status === 'closed' && last && last.oldBook) c.closeDate = FAR; // band bhi purani book me hi hua
        }
        return c;
    });
    const rs = v => '₹' + Math.round(v).toLocaleString('en-IN');
    /** "+ Purana jama": tareekh + raqam ki ek line */
    function addRow(boxId) {
        const box = document.getElementById(boxId); if (!box) return;
        const d = document.createElement('div');
        d.className = 'bj-oj'; d.style.cssText = 'display:flex;gap:6px;align-items:center;margin-top:6px;';
        d.innerHTML = `<input type="date" class="bj-oj-d" style="flex:1.2;min-width:0;padding:8px;color:#333;background:#fff;"><input type="number" class="bj-oj-a" inputmode="decimal" placeholder="Jama ₹" style="flex:1;min-width:0;padding:8px;color:#333;background:#fff;"><button type="button" onclick="this.parentElement.remove()" title="Hatao" style="border:0;background:#fee2e2;color:#b91c1c;border-radius:6px;padding:8px 11px;cursor:pointer;">✕</button>`;
        box.appendChild(d);
    }
    /** [{day, amt}] ya error string. min = is tareekh se pehle nahi */
    function readRows(box, min) {
        const out = [], n = new Date(), today = `${n.getFullYear()}-${String(n.getMonth() + 1).padStart(2, '0')}-${String(n.getDate()).padStart(2, '0')}`;
        for (const r of box ? box.querySelectorAll('.bj-oj') : []) {
            const day = r.querySelector('.bj-oj-d').value, amt = parseFloat(r.querySelector('.bj-oj-a').value) || 0;
            if (!day && !amt) continue;
            if (!day) return `Purana jama ${rs(amt)} ki tareekh daalo`;
            if (amt <= 0) return `${day.split('-').reverse().join('/')} ke purane jama ki raqam daalo`;
            if (min && day < min) return `Purana jama ${day.split('-').reverse().join('/')} ka hai, par girvi uske baad ki hai`;
            if (day > today) return 'Purane jama ki tareekh aaj ke baad ki nahi ho sakti';
            out.push({ day, amt });
        }
        return out.sort((a, b) => a.day < b.day ? -1 : a.day > b.day ? 1 : 0);
    }
    const loanPay = (iso, amt) => ({ date: iso, totalAmount: amt, cashAmount: 0, bankAmount: 0, interestPaid: 0, principalPaid: 0, mode: MODE, oldBook: true });
    /** purani udhari ke bill par jama; naya bill object lautata hai */
    function billPay(b, amt, iso) {
        const r2 = v => Math.round(v * 100) / 100;
        return Object.assign({}, b, { pendingAmount: r2((parseFloat(b.pendingAmount) || 0) - amt), paidAmount: r2((parseFloat(b.paidAmount) || 0) + amt),
            payments: (Array.isArray(b.payments) ? b.payments : []).concat([{ mode: MODE, amount: amt, date: iso, note: 'Purani book ka jama (daybook me nahi)', oldBook: true }]) });
    }
    window.BJOld = { MODE, sales, loans, addRow, readRows, loanPay, billPay };
})();
