// =====================================================================
// hindi.js — Hindi naam ka andaaz (suggestion) + Quick print ko Hindi me badalna
// =====================================================================
(function () {
    // ---------- 1. Naam ka andaaz (English -> Devanagari) ----------
    // Pehle Google ka Hindi typing tool try karta hai (internet ho to), warna apna simple niyam.
    const V = { 'aa': 'आ', 'ai': 'ऐ', 'au': 'औ', 'ee': 'ई', 'ii': 'ई', 'oo': 'ऊ', 'uu': 'ऊ', 'a': 'अ', 'i': 'इ', 'u': 'उ', 'e': 'ए', 'o': 'ओ' };
    const M = { 'aa': 'ा', 'ai': 'ै', 'au': 'ौ', 'ee': 'ी', 'ii': 'ी', 'oo': 'ू', 'uu': 'ू', 'a': '', 'i': 'ि', 'u': 'ु', 'e': 'े', 'o': 'ो' };
    const C = {
        'chh': 'छ', 'ksh': 'क्ष', 'shr': 'श्र', 'gya': 'ज्ञ',
        'kh': 'ख', 'gh': 'घ', 'ch': 'च', 'jh': 'झ', 'th': 'थ', 'dh': 'ध', 'ph': 'फ', 'bh': 'भ', 'sh': 'श', 'ng': 'ं',
        'k': 'क', 'g': 'ग', 'c': 'क', 'j': 'ज', 't': 'त', 'd': 'द', 'n': 'न', 'p': 'प', 'b': 'ब', 'm': 'म', 'y': 'य', 'r': 'र',
        'l': 'ल', 'v': 'व', 'w': 'व', 's': 'स', 'h': 'ह', 'f': 'फ', 'z': 'ज़', 'q': 'क', 'x': 'क्स'
    };
    const ck = Object.keys(C).sort((a, b) => b.length - a.length);
    const vk = Object.keys(V).sort((a, b) => b.length - a.length);
    // Aam naam jo seedhe pata hain
    const KNOWN = {
        'ji': 'जी', 'bhai': 'भाई', 'ben': 'बेन', 'bai': 'बाई', 'devi': 'देवी', 'kumar': 'कुमार', 'singh': 'सिंह', 'lal': 'लाल', 'ram': 'राम',
        'sunil': 'सुनील', 'anil': 'अनिल', 'patil': 'पाटिल', 'sharma': 'शर्मा', 'verma': 'वर्मा', 'gupta': 'गुप्ता', 'jain': 'जैन', 'soni': 'सोनी',
        'shah': 'शाह', 'mehta': 'मेहता', 'yadav': 'यादव', 'khan': 'खान', 'rathod': 'राठौड़', 'chauhan': 'चौहान', 'pawar': 'पवार', 'jadhav': 'जाधव',
        'more': 'मोरे', 'shinde': 'शिंदे', 'kamble': 'कांबले', 'gaikwad': 'गायकवाड़', 'mane': 'माने', 'desai': 'देसाई', 'nishad': 'निषाद',
        'kishan': 'किशन', 'ratan': 'रतन', 'mohan': 'मोहन', 'manohar': 'मनोहर', 'santosh': 'संतोष', 'rinku': 'रिंकू', 'pooja': 'पूजा',
        'puja': 'पूजा', 'jyoti': 'ज्योति', 'mamta': 'ममता', 'sita': 'सीता', 'gita': 'गीता', 'geeta': 'गीता', 'kavita': 'कविता', 'sarita': 'सरिता',
        'anita': 'अनीता', 'sunita': 'सुनीता', 'vanita': 'वनिता', 'kishor': 'किशोर', 'kishore': 'किशोर', 'mahesh': 'महेश', 'suresh': 'सुरेश',
        'ramesh': 'रमेश', 'rajesh': 'राजेश', 'mukesh': 'मुकेश', 'dinesh': 'दिनेश', 'ganesh': 'गणेश', 'prakash': 'प्रकाश', 'vijay': 'विजय',
        'ajay': 'अजय', 'sanjay': 'संजय', 'raju': 'राजू', 'shubham': 'शुभम', 'rahul': 'राहुल', 'amit': 'अमित', 'sumit': 'सुमित', 'nitin': 'नितिन',
        'sachin': 'सचिन', 'kailash': 'कैलाश', 'durgesh': 'दुर्गेश', 'sharvan': 'श्रवण', 'shravan': 'श्रवण', 'karigar': 'कारीगर', 'karighar': 'कारीगर',
        'dr': 'डॉ.', 'smt': 'श्रीमती', 'shri': 'श्री', 'seth': 'सेठ', 'chain': 'चेन', 'silver': 'सिल्वर', 'gold': 'गोल्ड', 'jewellers': 'ज्वेलर्स',
        'udhari': 'उधारी', 'pal': 'पाल', 'roton': 'रोटन', 'casting': 'कास्टिंग'
    };
    function wordTranslit(w) {
        const low = w.toLowerCase();
        if (KNOWN[low]) return KNOWN[low];
        if (!/^[a-z]+$/.test(low)) return w;
        let out = '', i = 0, prevCons = false;
        while (i < low.length) {
            let m = null;
            for (const c of ck) if (low.startsWith(c, i)) { m = c; break; }
            if (m) {
                if (prevCons) out += '्';
                out += C[m]; i += m.length;
                prevCons = C[m] !== 'ं';
                // agle akshar me matra
                let vm = null;
                for (const v of vk) if (low.startsWith(v, i)) { vm = v; break; }
                if (vm && prevCons) { out += M[vm]; i += vm.length; prevCons = false; }
                continue;
            }
            let vm = null;
            for (const v of vk) if (low.startsWith(v, i)) { vm = v; break; }
            if (vm) { out += V[vm]; i += vm.length; prevCons = false; continue; }
            out += low[i]; i++; prevCons = false;
        }
        // aakhri 'a' lamba: "sharma" -> शर्मा
        if (/[^aeiou]a$/.test(low) && low.length > 3 && !out.endsWith('ा')) out += 'ा';
        return out;
    }
    function localTranslit(text) {
        return String(text || '').split(/(\s+|[^A-Za-z\s]+)/).map(p => /^[A-Za-z]+$/.test(p) ? wordTranslit(p) : p).join('');
    }
    async function googleWord(w) {
        const ctl = typeof AbortController !== 'undefined' ? new AbortController() : null;
        const t = setTimeout(() => ctl && ctl.abort(), 2500);
        try {
            const r = await fetch(`https://inputtools.google.com/request?text=${encodeURIComponent(w)}&itc=hi-t-i0-und&num=1&cp=0&cs=1&ie=utf-8&oe=utf-8&app=bharti`, ctl ? { signal: ctl.signal } : {});
            const j = await r.json();
            if (j && j[0] === 'SUCCESS' && j[1] && j[1][0] && j[1][0][1] && j[1][0][1][0]) return j[1][0][1][0];
        } catch (e) {} finally { clearTimeout(t); }
        return null;
    }
    async function hiSuggest(text) {
        const parts = String(text || '').trim().split(/\s+/).filter(Boolean);
        if (!parts.length) return '';
        const res = await Promise.all(parts.map(async p => {
            if (!/^[A-Za-z]+$/.test(p)) return p;
            if (KNOWN[p.toLowerCase()]) return KNOWN[p.toLowerCase()];
            return (await googleWord(p)) || wordTranslit(p);
        }));
        return res.join(' ');
    }
    window.hiSuggest = hiSuggest;
    window.hiTranslitLocal = localTranslit;

    // Form me "Hindi naam" khaana: English naam likhte hi andaaz bhar do (jab tak user ne khud na badla ho)
    window.hiAttach = function (enId, hiId) {
        const en = document.getElementById(enId), hi = document.getElementById(hiId);
        if (!en || !hi) return;
        let timer = null;
        hi.addEventListener('input', () => { hi.dataset.manual = hi.value.trim() ? '1' : ''; });
        en.addEventListener('input', () => {
            if (hi.dataset.manual === '1') return;
            clearTimeout(timer);
            timer = setTimeout(async () => { const v = en.value.trim(); const s = v ? await hiSuggest(v) : ''; if (hi.dataset.manual !== '1' && en.value.trim() === v) hi.value = s; }, 450);
        });
    };

    // ---------- 3. Hindi (Devanagari) -> English likhawat ("रमेश शर्मा" -> "Ramesh Sharma") ----------
    const DC = { 'क': 'k', 'ख': 'kh', 'ग': 'g', 'घ': 'gh', 'ङ': 'n', 'च': 'ch', 'छ': 'chh', 'ज': 'j', 'झ': 'jh', 'ञ': 'n', 'ट': 't', 'ठ': 'th', 'ड': 'd', 'ढ': 'dh', 'ण': 'n',
        'त': 't', 'थ': 'th', 'द': 'd', 'ध': 'dh', 'न': 'n', 'प': 'p', 'फ': 'ph', 'ब': 'b', 'भ': 'bh', 'म': 'm', 'य': 'y', 'र': 'r', 'ल': 'l', 'ळ': 'l', 'व': 'v', 'श': 'sh', 'ष': 'sh', 'स': 's', 'ह': 'h' };
    const DV = { 'अ': 'a', 'आ': 'a', 'इ': 'i', 'ई': 'i', 'उ': 'u', 'ऊ': 'u', 'ए': 'e', 'ऐ': 'ai', 'ओ': 'o', 'औ': 'au', 'ऋ': 'ri', 'ऑ': 'o' };
    const DM = { 'ा': 'a', 'ि': 'i', 'ी': 'i', 'ु': 'u', 'ू': 'u', 'े': 'e', 'ै': 'ai', 'ो': 'o', 'ौ': 'au', 'ृ': 'ri', 'ॉ': 'o', 'ॅ': 'e' };
    const NUKTA = { 'क': 'q', 'ख': 'kh', 'ग': 'g', 'ज': 'z', 'ड': 'd', 'ढ': 'dh', 'फ': 'f' };
    const PRE = { 'क़': 'q', 'ख़': 'kh', 'ग़': 'g', 'ज़': 'z', 'ड़': 'd', 'ढ़': 'dh', 'फ़': 'f' };
    function devWordToRoman(w) {
        const ch = [...w.normalize('NFD')];
        // har akshar: vyanjan + (matra | halant | kuch nahi)
        const syl = [];
        for (let i = 0; i < ch.length; i++) {
            const c = ch[i];
            if (DC[c] !== undefined) {
                let cons = DC[c];
                if (ch[i + 1] === '़') { cons = NUKTA[c] || cons; i++; }
                const nx = ch[i + 1];
                if (nx === '्') { syl.push({ c: cons, v: '' , half: true }); i++; continue; }
                if (DM[nx] !== undefined) { syl.push({ c: cons, v: DM[nx] }); i++; continue; }
                syl.push({ c: cons, v: 'a', inh: true });
                continue;
            }
            if (DV[c] !== undefined) { syl.push({ c: '', v: DV[c] }); continue; }
            if (c === 'ं' || c === 'ँ') { syl.push({ c: 'n', v: '', nas: true }); continue; }
            if (c === 'ः') { syl.push({ c: 'h', v: '' }); continue; }
            if (c === '़' || c === '्') continue;
            if (/[०-९]/.test(c)) { syl.push({ c: String('०१२३४५६७८९'.indexOf(c)), v: '' }); continue; }
            syl.push({ c: c, v: '' });
        }
        // Hindi schwa: aakhri vyanjan ka 'a' nahi bolte ("रमेश" -> ramesh)
        let lastIdx = syl.length - 1;
        while (lastIdx >= 0 && syl[lastIdx].nas) lastIdx--;
        if (lastIdx > 0 && syl[lastIdx].inh) syl[lastIdx].v = '';
        // beech ka: V C(a) C V -> 'a' hatao ("सरिता" nahi, "कमला" nahi — sirf jab aage matra wala akshar ho aur peeche bhi swar ho)
        for (let k = 1; k < syl.length - 1; k++) {
            const p = syl[k - 1], s = syl[k], n = syl[k + 1];
            if (s.inh && p.v && n.c && n.v && !n.half) s.v = '';
        }
        return syl.map(x => x.c + x.v).join('');
    }
    window.hiToRoman = function (text) {
        return String(text || '').split(/(\s+)/).map(p => /[ऀ-ॿ]/.test(p) ? devWordToRoman(p) : p)
            .join('').replace(/(^|\s)([a-z])/g, (m, a, b) => a + b.toUpperCase());
    };
    // Naam milane ke liye dhaancha: "Sunil Nishad" aur "सुनील निषाद" dono ek jaise
    window.nameSkeleton = function (text) {
        let t = String(text || '');
        if (/[ऀ-ॿ]/.test(t)) t = window.hiToRoman(t);
        t = t.toLowerCase().replace(/[^a-z\s]/g, ' ');
        return t.split(/\s+/).filter(Boolean).map(w => w
            .replace(/chh/g, 'c').replace(/ch/g, 'c').replace(/sh/g, 's').replace(/ph/g, 'f').replace(/w/g, 'v').replace(/z/g, 'j').replace(/q/g, 'k').replace(/x/g, 'ks').replace(/ee/g, 'i').replace(/oo/g, 'u')
            .replace(/([kgtdbjc])h/g, '$1').replace(/(?!^)h/g, '')
            .replace(/(?!^)[aeiouy]/g, '').replace(/^[aeiou]/, 'a').replace(/(.)\1+/g, '$1')
        ).filter(Boolean);
    };

    // ---------- 2. Print ko Hindi me badalna ----------
    const PHRASES = [
        // lambe pehle
        ['Cash Withdrawal from Bank', 'बैंक से नकद निकाला'], ['Cash Deposit to Bank', 'बैंक में नकद जमा'], ['Received payment from', 'भुगतान मिला -'],
        ['Unfixed Metal Recv', 'बिना भाव धातु आई '], ['Paid Unfixed', 'बिना भाव धातु दी '], ['Unfixed Paid Wt', 'बिना भाव दिया वजन'], ['Metal Issue', 'धातु दी'],
        ['Order Bill (Udhari)', 'ऑर्डर बिल (उधारी)'], ['Order Udhari', 'ऑर्डर उधारी'], ['Order Refund', 'ऑर्डर वापसी'], ['Order Adv', 'ऑर्डर एडवांस'], ['Order Bill', 'ऑर्डर बिल'],
        ['order ke liye rakha', 'ऑर्डर के लिए रखा'], ['Karigar ko Order ke liye', 'कारीगर को ऑर्डर के लिए'], ['KUL KARIGAR KO DIYA', 'कुल कारीगर को दिया'],
        ['KUL ORDER KA MAAL', 'कुल ऑर्डर का माल'], ['KUL SONA', 'कुल सोना'], ['KUL CHAANDI', 'कुल चांदी'], ['Order Items', 'ऑर्डर का माल'],
        ['Old Gold Box', 'पुराना सोना डिब्बा'], ['Old Metal Buy/Exch', ''], ['Old Gold', 'पुराना सोना'], ['Old Silver', 'पुरानी चांदी'], ['Purana Sona', 'पुराना सोना'], ['Purana sona', 'पुराना सोना'],
        ['paisa nahi', 'पैसा नहीं'], ['Purani Jama', 'पुरानी जमा'], ['Cust Deposit', 'ग्राहक जमा'], ['Contra In', 'कॉन्ट्रा जमा'], ['Contra Out', 'कॉन्ट्रा नामे'],
        ['Cash Paid', 'नकद दिया'], ['BANK TRANSFER', 'बैंक ट्रांसफर'], ['Extra Amt', 'अतिरिक्त रकम'], ['Tea & Snacks', 'चाय नाश्ता'], ['Shop Expense', 'दुकान खर्च'], ['Ghar Kharcha', 'घर खर्च'], ['Electricity Bill', 'बिजली बिल'], ['Shop Rent', 'दुकान किराया'], ['Puja & Temple', 'पूजा'], ['Packaging', 'पैकिंग'], ['Petrol', 'पेट्रोल'], ['Rashan', 'राशन'], ['Chai', 'चाय'], ['Sabzi', 'सब्जी'], ['Doodh', 'दूध'],
        ['Act Wt', 'असल वजन'], ['Purity baaki', 'टंच बाकी'], ['Kahan se', 'कहाँ से'], ['Order / Customer', 'ऑर्डर / ग्राहक'], ['Opening pcs (gram)', 'शुरू में नग (ग्राम)'],
        ['Closing pcs (gram)', 'बाकी नग (ग्राम)'], ['Gold Stock', ''], ['Silver Stock', ''], ['Gold nath', 'सोने की नथ'], ['Kada gold', 'सोने का कड़ा'], ['Swastik gold', 'सोने का स्वस्तिक'],
        ['Ms pendant', 'एमएस पेंडल'], ['Kanvel kaan', 'कानवेल'], ['S box', 'चांदी डिब्बा'], ['Silver box', 'चांदी डिब्बा'], ['Loose mani', 'लूज़ मणि'], ['Bugdi loose', 'बुगड़ी लूज़'],
        ['Earing loose', 'ईयरिंग लूज़'], ['Ring loose', 'अंगूठी लूज़'], ['Loose bali', 'लूज़ बाली'], ['Chain pendant loose', 'चेन पेंडल लूज़'],
        ['Chhudaya', 'छुड़ाया'], ['Udhari', 'उधारी'], ['Advance', 'एडवांस'], ['Karigar', 'कारीगर'], ['Paid', 'दिया'], ['Tounch', 'टंच'], ['Purity', 'टंच'], ['Wst', 'घट'],
        ['Opening', 'शुरू में'], ['Closing', 'बाकी'], ['Aaya', 'आया'], ['Gaya', 'गया'], ['Wazan', 'वजन'], ['Item', 'माल'], ['Stock', 'स्टॉक'], ['Dukaan', 'दुकान'],
        ['Ring', 'अंगूठी'], ['Chain', 'चेन'], ['Payal', 'पायल'], ['italian', 'इटालियन'], ['Earring', 'ईयरिंग'], ['Earing', 'ईयरिंग'], ['Bali', 'बाली'], ['Bangle', 'चूड़ी'],
        ['Bracelet', 'ब्रेसलेट'], ['Fuli', 'फूली'], ['Kanchain', 'कानचेन'], ['Latkaan', 'लटकन'], ['Mangalsutra', 'मंगलसूत्र'], ['Necklace', 'हार'], ['Pendant', 'पेंडल'],
        ['Tika', 'टीका'], ['Vati', 'वटी'], ['Bichiya', 'बिछिया'], ['Coin', 'सिक्का'], ['Maala', 'माला'], ['Mala', 'माला'], ['Buti', 'बूटी'], ['Kada', 'कड़ा'], ['Nath', 'नथ'],
        ['Jhumka', 'झुमका'], ['Tops', 'टॉप्स'], ['Mani', 'मणि'], ['Fine', 'फाइन'], ['MIX', 'मिक्स'], ['Silver', 'चांदी'], ['Gold', 'सोना'], ['loose', 'लूज़'],
        ['BANK', 'बैंक'], ['GP', 'गूगल पे'], ['UPI', 'यूपीआई'], ['Cash', 'नकद'], ['Bank', 'बैंक'], ['BC', 'बीसी'], ['carat', 'कैरेट'], ['gm', 'ग्राम'], ['pcs', 'नग'], ['gram', 'ग्राम']
    ];
    const esc = s => s.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
    const PH_RX = PHRASES.map(([en, hi]) => [new RegExp('(?<![A-Za-z])' + esc(en).replace(/ /g, '\\s+') + '(?![A-Za-z])', 'gi'), hi]);

    function timeHi(h, m, ap) {
        let hh = parseInt(h, 10); const pm = /p/i.test(ap);
        const h24 = (hh % 12) + (pm ? 12 : 0);
        const part = h24 < 4 ? 'रात' : h24 < 12 ? 'सुबह' : h24 < 16 ? 'दोपहर' : h24 < 19 ? 'शाम' : 'रात';
        return `${part} ${hh}:${m}`;
    }

    // nameList: [{en, hi}] — Hindi naam bhara ho to wo, warna English naam jaisa hai waisa (bachaa ke) rahega
    function buildNameRx(nameList) {
        const seen = new Set();
        return (nameList || []).filter(x => x && x.en && x.en.trim().length > 1)
            .map(x => ({ en: x.en.trim().replace(/\s+/g, ' '), hi: (x.hi || '').trim() }))
            .filter(x => { const k = x.en.toLowerCase(); if (seen.has(k) && !x.hi) return false; seen.add(k); return true; })
            .sort((a, b) => b.en.length - a.en.length || (b.hi ? 1 : 0) - (a.hi ? 1 : 0))
            .map(x => [new RegExp('(?<![A-Za-z])' + esc(x.en).replace(/ /g, '\\s+') + '(?![A-Za-z])', 'gi'), x.hi]);
    }
    function hiText(s, nameRx) {
        if (!s || !/[A-Za-z]/.test(s)) return s;
        let t = s.replace(/([a-z0-9])(Act Wt|LOOSE|Unfixed)/g, '$1 $2');
        const keep = [];
        const tok = v => '\u0001' + (keep.push(v) - 1) + '\u0002';
        (nameRx || []).forEach(([rx, hi]) => { t = t.replace(rx, m => tok(hi || m)); });
        const stripEn = x => x.replace(/([\u0900-\u097F][^()\u0001]*?)\s*\(\s*[A-Za-z][A-Za-z0-9 /&.+\-]*\)/g, '$1');
        t = stripEn(t);
        t = t.replace(/(\d{1,2}):(\d{2})\s*(am|pm)/gi, (_, h, m, ap) => timeHi(h, m, ap));
        PH_RX.forEach(([rx, hi]) => { t = t.replace(rx, hi); });
        t = t.replace(/(\d)\s*gF\b/g, '$1 ग्रा. फाइन').replace(/(\d)\s*g\b/g, '$1 ग्रा.');
        // Hindi ke baad bracket me bacha English hata do: "जमा (JAMA / IN)" -> "जमा"
        t = t.replace(/([\u0900-\u097F][^()\u0001]*?)\s*\(\s*[A-Za-z][A-Za-z0-9 /&.+\-]*\)/g, '$1');
        t = t.replace(/([^()]+?)\s*\(\s*\1\s*\)/g, '$1');
        t = t.replace(/\(\s*\)/g, '').replace(/[ \t]{2,}/g, ' ');
        t = t.replace(/\u0001(\d+)\u0002/g, (_, i) => keep[+i]);
        return t;
    }
    window.hiText = hiText;
    window.hiNameRx = buildNameRx;

    // Poore print container ke har text ko Hindi me badlo
    window.hindiPrint = function (rootId, nameList) {
        const root = document.getElementById(rootId);
        if (!root) return;
        const nameRx = buildNameRx(nameList);
        const walker = document.createTreeWalker(root, NodeFilter.SHOW_TEXT, null);
        const nodes = []; let nd; while ((nd = walker.nextNode())) nodes.push(nd);
        nodes.forEach(x => { const v = hiText(x.nodeValue, nameRx); if (v !== x.nodeValue) x.nodeValue = v; });
    };
})();
