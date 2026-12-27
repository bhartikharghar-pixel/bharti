/* Category ke tag ke akshar (27 Dec). settings/category_codes = { "Mang tika": "MTK" } — sirf NAYI sone ki category.
 * Jiska yahan kuch nahi likha uska purana niyam: naam ke pehle 3 akshar. Purani category aur purane tag nahi badalte.
 * App me yahi hisaab: data/CatCode.kt. Badlo to dono jagah. */
(function () {
    let codes = {};
    const RESERVED = ['MIX', 'SIL', 'LOO', 'ORD', 'RAW', 'EXT', 'CUS', 'OLD', 'URD', 'FIN', 'OTH'];
    const low = s => String(s == null ? '' : s).trim().toLowerCase();
    const old3 = c => { c = String(c == null ? '' : c); return c.toUpperCase() === 'MIX' ? 'MIX' : c.substring(0, 3).toUpperCase(); };
    const saved = c => { const k = Object.keys(codes).find(x => low(x) === low(c)); return k ? String(codes[k] || '') : ''; };
    const of = c => saved(c) || old3(c);
    async function load() { try { const v = await getSetting('category_codes'); codes = (v && typeof v === 'object') ? v : {}; } catch (e) { console.warn('category_codes', e); } return codes; }

    /** '' = theek, warna kaaran. cats = sona + chaandi ki saari category; inv = stock */
    function why(code, name, cats, inv) {
        if (!/^[A-Z]{3}$/.test(code)) return 'Tag ke 3 akshar likho (A se Z)';
        if (RESERVED.includes(code) || code.startsWith('BL')) return `${code} app ka apna hai, dusra rakho`;
        const c = (cats || []).find(x => low(x) !== low(name) && of(x) === code);
        if (c) return `${code} pehle se "${c}" ka hai, dusra rakho`;
        const i = (inv || []).find(x => x && x.barcode && low(x.category) !== low(name) && new RegExp('^' + code + '\\d').test(String(x.barcode).toUpperCase()));
        if (i) return `${code} ke tag pehle se ${i.category ? '"' + i.category + '" me ' : ''}bane hain, dusra rakho`;
        return '';
    }
    /** Pehla khaali: naam ke 3 akshar, phir naam ke hi doosre akshar, phir koi bhi */
    function suggest(name, cats, inv) {
        const words = String(name || '').toUpperCase().split(/[^A-Z]+/).filter(Boolean), s = words.join('');
        if (!s) return '';
        const ok = c => c.length === 3 && !why(c, name, cats, inv);
        const tail = w => w.slice(1).replace(/[AEIOU]/g, '') + w.slice(1).replace(/[^AEIOU]/g, '');
        const list = [s.substring(0, 3)];
        if (words.length > 1) for (const x of tail(words[1]) + tail(words[0])) list.push(words[0][0] + words[1][0] + x);
        const r = tail(s);
        for (let i = 0; i < r.length; i++) for (let j = i + 1; j < r.length; j++) list.push(s[0] + r[i] + r[j]);
        const AZ = 'ABCDEFGHIJKLMNOPQRSTUVWXYZ';
        for (const a of AZ) list.push((s[0] + (s[1] || 'A')) + a);
        for (const a of AZ) for (const b of AZ) list.push(s[0] + a + b);
        return list.find(ok) || '';
    }
    async function save(name, code) {
        codes = Object.assign({}, codes, { [name]: code });
        await updateItem('settings', { key: 'category_codes', value: codes });
    }
    window.BJCode = { load, of, saved, why, suggest, save };
})();
