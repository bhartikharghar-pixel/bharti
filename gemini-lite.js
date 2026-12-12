// =====================================================================
// gemini-lite.js — Gemini se baat karne ka ek hi jagah ka code (photo-slip.js aur smart-voice.js dono use karte hain)
// Key sirf is phone/browser ke localStorage me rehti hai (Firebase / GitHub me nahi).
// =====================================================================
(function () {
    if (window.BJGemini) return;
    const KEY_LS = 'bj_gemini_key', MODEL_LS = 'bj_gemini_model';
    // Model ke naam badalte rehte hain: pehla na mile (404) to agla try hota hai
    const MODELS = ['gemini-3.8-flash', 'gemini-3.6-flash', 'gemini-3.5-flash-lite', 'gemini-3-flash-preview'];
    const lsGet = k => { try { return localStorage.getItem(k) || ''; } catch (e) { return ''; } };
    const lsSet = (k, v) => { try { if (v) localStorage.setItem(k, v); else localStorage.removeItem(k); } catch (e) {} };

    function parseJson(txt) {
        const t = String(txt || '').trim().replace(/^```(?:json)?/i, '').replace(/```$/, '').trim();
        return JSON.parse(t);
    }

    // parts: [{text}, {inline_data:{mime_type,data}}]  ->  JSON object
    // Tez: jo model chal gaya wo yaad (agli baar seedha wahi), aur kam "sochna" (model na maane to bina iske dobara)
    const OK_LS = 'bj_gemini_ok_model', NOTHINK_LS = 'bj_gemini_nothink';
    async function ask(parts) {
        const key = lsGet(KEY_LS);
        if (!key) throw new Error('NOKEY');
        const chain = [...new Set([lsGet(MODEL_LS), lsGet(OK_LS), ...MODELS].filter(Boolean))];
        let lastErr = 'Gemini jawab nahi de paaya';
        for (const m of chain) {
            let useThink = !lsGet(NOTHINK_LS).split(',').includes(m);
            for (let tryNo = 0; tryNo < 2; tryNo++) {
                let r, j;
                const gen = { temperature: 0, responseMimeType: 'application/json' };
                if (useThink) gen.thinkingConfig = { thinkingLevel: 'low' };
                try {
                    r = await fetch('https://generativelanguage.googleapis.com/v1beta/models/' + encodeURIComponent(m) + ':generateContent', {
                        method: 'POST',
                        headers: { 'Content-Type': 'application/json', 'x-goog-api-key': key },
                        body: JSON.stringify({ contents: [{ parts }], generationConfig: gen })
                    });
                    j = await r.json().catch(() => ({}));
                } catch (e) { throw new Error('Internet / Gemini tak pahunch nahi paaye'); }
                if (r.ok) {
                    lsSet(OK_LS, m);
                    const ps = (((j.candidates || [])[0] || {}).content || {}).parts;
                    try { return parseJson((ps || []).filter(p => !p.thought).map(p => p.text || '').join('')); }
                    catch (e) { lastErr = 'Gemini ka jawab samajh nahi aaya, dobara try karo'; break; }
                }
                const msg = (j.error && j.error.message) || ('HTTP ' + r.status);
                if (r.status === 400 && useThink && /think/i.test(msg)) { // ye model "kam socho" nahi samajhta
                    useThink = false;
                    lsSet(NOTHINK_LS, [...new Set([...lsGet(NOTHINK_LS).split(',').filter(Boolean), m])].join(','));
                    continue;
                }
                if (r.status === 404) { lastErr = 'Model "' + m + '" nahi mila'; if (lsGet(OK_LS) === m) lsSet(OK_LS, ''); break; }
                if (r.status === 400 && /API key/i.test(msg)) throw new Error('Gemini key galat hai. Sahi key daalo.');
                if (r.status === 403) throw new Error('Gemini key ko ijazat nahi mili (' + msg + ')');
                if (r.status === 429) throw new Error('Gemini ki free limit poori ho gayi. Thodi der baad try karo.');
                lastErr = msg;
                break;
            }
        }
        throw new Error(lastErr);
    }

    window.BJGemini = {
        MODELS,
        hasKey: () => !!lsGet(KEY_LS),
        getModel: () => lsGet(MODEL_LS),
        setKey: k => lsSet(KEY_LS, String(k || '').trim()),
        setModel: m => lsSet(MODEL_LS, String(m || '').trim()),
        ask
    };
})();
