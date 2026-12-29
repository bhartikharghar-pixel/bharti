/**
 * Girvi (Loan) ka hisab - loans.html se hubahu copy.
 * Quick page aur Dashboard se byaaj/jama ya loan chhudane par wahi hisab lagta hai jo Girvi page par.
 * (loans.html apni copy khud rakhta hai; ise badlo to wahan bhi badlo.)
 */
function checkAndMarkClosed(l) {
    if (!l.payments || l.payments.length === 0) return false;

    let totalUdhar = parseFloat(l.amount) || 0;
    if (l.ledger) l.ledger.forEach(row => totalUdhar += (row.interestCharged || 0));
    if (l.topUps) {
        l.topUps.forEach(t => {
            totalUdhar += (t.amount || 0);
            if (t.ledger) t.ledger.forEach(row => totalUdhar += (row.interestCharged || 0));
        });
    }

    let totalJama = 0;
    l.payments.forEach(p => totalJama += (parseFloat(p.totalAmount) || 0));

    let netPayable = totalUdhar - totalJama;

    let remMain = (l.ledger && l.ledger.length > 0) ? l.ledger[l.ledger.length - 1].closingPrincipal : l.amount;
    let remTopUp = 0;
    if (l.topUps) l.topUps.forEach(t => remTopUp += Math.max(0, t.amount - (t.paidPrincipal || 0)));

    let remInt = 0;
    if (l.ledger) l.ledger.forEach(r => remInt += (r.interestCharged - (r.paidInterest || 0)));
    if (l.topUps) l.topUps.forEach(t => {
        if (t.ledger) t.ledger.forEach(r => remInt += (r.interestCharged - (r.paidInterest || 0)));
    });

    if (netPayable <= 0 || (remMain <= 0 && remTopUp <= 0 && remInt <= 0)) {
        if (l.status !== 'closed') {
            l.status = 'closed';
            if (!l.closeDate) l.closeDate = l.payments[l.payments.length - 1].date || new Date().toISOString();
            if (l.ledger && l.ledger.length > 0) l.ledger[l.ledger.length - 1].closingPrincipal = 0;
            return true;
        }
    }
    return false;
}

function recalculateLoanLedger(l) {
    const now = new Date();
    const startDate = new Date(l.date);
    let elapsedMonths = (now.getFullYear() - startDate.getFullYear()) * 12 + (now.getMonth() - startDate.getMonth());
    if (now.getDate() < startDate.getDate()) elapsedMonths--;
    if (elapsedMonths < 0) elapsedMonths = 0;
    const totalMainMonths = elapsedMonths + 1;

    const firstMonthStr = startDate.toLocaleDateString('en-IN', { day: '2-digit', month: 'short', year: 'numeric' });
    l.ledger = [{
        month: firstMonthStr,
        cycleDate: startDate.toISOString(),
        openPrincipal: l.amount,
        interestCharged: Math.round((l.amount * l.ratePercent) / 100),
        paidInterest: 0,
        paidPrincipal: 0,
        closingPrincipal: l.amount,
        status: 'active'
    }];

    let topUpMeta = [];
    if (l.topUps && l.topUps.length > 0) {
        l.topUps.forEach((t, idx) => {
            t.paidPrincipal = 0;
            t.ledger = [];
            const tStart = new Date(t.date);
            let tElapsed = (now.getFullYear() - tStart.getFullYear()) * 12 + (now.getMonth() - tStart.getMonth());
            if (now.getDate() < tStart.getDate()) tElapsed--;
            if (tElapsed < 0) tElapsed = 0;
            topUpMeta.push({ idx, tStart, totalMonths: tElapsed + 1 });
        });
    }

    let events = [];
    for (let i = 1; i < totalMainMonths; i++) {
        const mDate = new Date(startDate);
        mDate.setMonth(startDate.getMonth() + i);
        events.push({ type: 'MAIN_MONTH', date: mDate, monthIndex: i });
    }

    topUpMeta.forEach(tm => {
        for (let i = 0; i < tm.totalMonths; i++) {
            const tDate = new Date(tm.tStart);
            tDate.setMonth(tm.tStart.getMonth() + i);
            events.push({ type: 'TOPUP_MONTH', date: tDate, topUpIdx: tm.idx, monthIndex: i });
        }
    });

    if (!l.payments) l.payments = [];
    l.payments.sort((a, b) => new Date(a.date) - new Date(b.date));
    l.payments.forEach((p, idx) => {
        events.push({ type: 'PAYMENT', date: new Date(p.date), payIdx: idx });
    });

    const typePriority = { 'MAIN_MONTH': 1, 'TOPUP_MONTH': 2, 'PAYMENT': 3 };
    events.sort((a, b) => {
        const diff = a.date.getTime() - b.date.getTime();
        if (diff !== 0) return diff;
        return typePriority[a.type] - typePriority[b.type];
    });

    events.forEach(ev => {
        let curMainP = l.ledger[l.ledger.length - 1].closingPrincipal;
        let curTopP = 0;
        if (l.topUps) l.topUps.forEach(t => {
            if (t.ledger && t.ledger.length > 0) curTopP += Math.max(0, t.amount - (t.paidPrincipal || 0));
        });
        let curUnpaidInt = 0;
        l.ledger.forEach(r => curUnpaidInt += (r.interestCharged - r.paidInterest));
        if (l.topUps) l.topUps.forEach(t => {
            if (t.ledger) t.ledger.forEach(r => curUnpaidInt += (r.interestCharged - r.paidInterest));
        });

        const alreadySettled = (l.payments.length > 0 && curMainP <= 0 && curTopP <= 0 && curUnpaidInt <= 0);

        if (ev.type === 'MAIN_MONTH') {
            if (alreadySettled || curMainP <= 0) return;
            const mStr = ev.date.toLocaleDateString('en-IN', { day: '2-digit', month: 'short', year: 'numeric' });
            l.ledger.push({
                month: mStr,
                cycleDate: ev.date.toISOString(),
                openPrincipal: curMainP,
                interestCharged: Math.round((curMainP * l.ratePercent) / 100),
                paidInterest: 0,
                paidPrincipal: 0,
                closingPrincipal: curMainP,
                status: 'active'
            });
        } else if (ev.type === 'TOPUP_MONTH') {
            const t = l.topUps[ev.topUpIdx];
            const curTPrin = Math.max(0, t.amount - (t.paidPrincipal || 0));
            if (curTPrin <= 0) return;
            const mStr = ev.date.toLocaleDateString('en-IN', { day: '2-digit', month: 'short', year: 'numeric' });
            t.ledger.push({
                month: mStr,
                cycleDate: ev.date.toISOString(),
                interestCharged: Math.round((curTPrin * l.ratePercent) / 100),
                paidInterest: 0
            });
        } else if (ev.type === 'PAYMENT') {
            const p = l.payments[ev.payIdx];
            // Byaaj me din ki chhoot: sirf aakhri chalu mahine par (0 din bache = byaaj nahi, 1-15 = aadha, 16+ = poora)
            const discDays = parseInt(p.discountDays) || 0;
            p.discountAmt = 0;
            if (discDays > 0) {
                const pd = new Date(p.date);
                const pdU = Date.UTC(pd.getFullYear(), pd.getMonth(), pd.getDate());
                const adjRow = (row) => {
                    if (!row || !row.cycleDate) return;
                    const cd = new Date(row.cycleDate);
                    if (isNaN(cd)) return;
                    const days = Math.floor((pdU - Date.UTC(cd.getFullYear(), cd.getMonth(), cd.getDate())) / 86400000);
                    if (days < 0) return;
                    const left = days - discDays;
                    const f = left <= 0 ? 0 : (left <= 15 ? 0.5 : 1);
                    const old = row.interestCharged;
                    const nv = Math.max(row.paidInterest || 0, Math.round(old * f));
                    if (nv < old) { row.interestCharged = nv; row.discAmt = (row.discAmt || 0) + (old - nv); row.discDays = discDays; p.discountAmt += old - nv; }
                };
                adjRow(l.ledger[l.ledger.length - 1]);
                (l.topUps || []).forEach(t => { if (t.ledger && t.ledger.length) adjRow(t.ledger[t.ledger.length - 1]); });
            }
            let rem = parseFloat(p.totalAmount) || 0;
            let intPaidThis = 0;
            let prinPaidThis = 0;

            for (let i = 0; i < l.ledger.length; i++) {
                let unpaid = l.ledger[i].interestCharged - l.ledger[i].paidInterest;
                if (unpaid > 0 && rem > 0) {
                    let pay = Math.min(rem, unpaid);
                    l.ledger[i].paidInterest += pay;
                    rem -= pay;
                    intPaidThis += pay;
                }
            }

            if (l.topUps && rem > 0) {
                for (let t = 0; t < l.topUps.length; t++) {
                    if (l.topUps[t].ledger) {
                        for (let i = 0; i < l.topUps[t].ledger.length; i++) {
                            let unpaid = l.topUps[t].ledger[i].interestCharged - l.topUps[t].ledger[i].paidInterest;
                            if (unpaid > 0 && rem > 0) {
                                let pay = Math.min(rem, unpaid);
                                l.topUps[t].ledger[i].paidInterest += pay;
                                rem -= pay;
                                intPaidThis += pay;
                            }
                        }
                    }
                }
            }

            if (rem > 0 && l.ledger.length > 0) {
                let lastEntry = l.ledger[l.ledger.length - 1];
                if (lastEntry.closingPrincipal > 0) {
                    let pay = Math.min(rem, lastEntry.closingPrincipal);
                    lastEntry.paidPrincipal += pay;
                    lastEntry.closingPrincipal -= pay;
                    rem -= pay;
                    prinPaidThis += pay;
                }
            }

            if (rem > 0 && l.topUps) {
                for (let t = 0; t < l.topUps.length; t++) {
                    let unpaidT = l.topUps[t].amount - (l.topUps[t].paidPrincipal || 0);
                    if (unpaidT > 0 && rem > 0) {
                        let pay = Math.min(rem, unpaidT);
                        l.topUps[t].paidPrincipal = (l.topUps[t].paidPrincipal || 0) + pay;
                        rem -= pay;
                        prinPaidThis += pay;
                    }
                }
            }

            p.interestPaid = intPaidThis;
            p.principalPaid = prinPaidThis;
        }
    });

    l.status = 'active';
    checkAndMarkClosed(l);
}

// Loan ka abhi ka baki: kul (mool + byaaj, top-up sahit) - jama
function loanNetPayable(l) {
    let totalUdhar = parseFloat(l.amount) || 0;
    (l.ledger || []).forEach(r => totalUdhar += (r.interestCharged || 0));
    (l.topUps || []).forEach(t => { totalUdhar += (t.amount || 0); (t.ledger || []).forEach(r => totalUdhar += (r.interestCharged || 0)); });
    let totalJama = 0;
    (l.payments || []).forEach(p => totalJama += (parseFloat(p.totalAmount) || 0));
    let remInt = 0;
    (l.ledger || []).forEach(r => remInt += (r.interestCharged - (r.paidInterest || 0)));
    (l.topUps || []).forEach(t => (t.ledger || []).forEach(r => remInt += (r.interestCharged - (r.paidInterest || 0))));
    return { net: Math.round(totalUdhar - totalJama), interest: Math.round(Math.max(0, remInt)) };
}

// 30 Dec 2026 (malik ki haan): baaki (mool + byaaj) se zyada jama ho to pehle poochho, galle me utna hi jaye jitna girvi me laga.
// Girvi page (loans.html processPayment) ka hi niyam, Quick / Dashboard ke liye. Cancel = null.
function loanExtraAsk(l, dateIso, cash, bank) {
    const pay = cash + bank, t = JSON.parse(JSON.stringify(l));
    if (!t.payments) t.payments = [];
    t.payments.push({ date: dateIso, totalAmount: pay, cashAmount: cash, bankAmount: bank, interestPaid: 0, principalPaid: 0, _probe: true });
    recalculateLoanLedger(t);
    const p = t.payments.find(x => x._probe);
    const applied = p ? Math.round((parseFloat(p.interestPaid) || 0) + (parseFloat(p.principalPaid) || 0)) : pay;
    const extra = Math.round(pay - applied);
    if (extra < 1) return { cash, bank };
    const rs = v => '₹' + v.toLocaleString('en-IN');
    if (applied <= 0) { alert('Is girvi me ab kuch baaki nahi hai.'); return null; }
    if (!confirm(`${rs(extra)} zyada hai. Wapas karna hai to OK, amount theek karna hai to Cancel.\n\n(OK par sirf ${rs(applied)} jama hoga, zyada wala customer ko wapas)`)) return null;
    const cutCash = Math.min(cash, extra);
    return { cash: cash - cutCash, bank: Math.max(0, bank - (extra - cutCash)) };
}
