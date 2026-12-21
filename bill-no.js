// Bill number counter (settings/bill_counter). Native Bharti Pro aur sales.html bhi yahi counter use karte hain,
// taaki do phone/laptop ek saath bill banayein to bhi number double na ho. Net na ho to purana tarika (scanMax + 1).
window.bjNextBillNo = async function (prefix, scanMax) {
    try {
        const ref = db.collection('settings').doc('bill_counter');
        const tx = db.runTransaction(async t => {
            const s = await t.get(ref);
            const cur = parseInt(((s.exists && s.data().value) || {})[prefix], 10) || 0;
            const n = Math.max(cur, scanMax) + 1;
            t.set(ref, { value: { [prefix]: n } }, { merge: true });
            return n;
        });
        return await Promise.race([tx, new Promise((_, rej) => setTimeout(() => rej(new Error('timeout')), 7000))]);
    } catch (e) { console.warn('bill counter', e); return scanMax + 1; }
};
