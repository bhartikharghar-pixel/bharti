// =====================================================================
// gemini-lite.js — Gemini se baat karne ka ek hi jagah ka code (photo-slip.js aur smart-voice.js dono use karte hain)
// Key sirf is phone/browser ke localStorage me rehti hai (Firebase / GitHub me nahi).
// =====================================================================
(function () {
    if (window.BJGemini) return;
    const KEY_LS = 'bj_gemini_key', MODEL_LS = 'bj_gemini_model';
    // Model ke naam badalte rehte hain: pehla na mile (404) to agla try hota hai
    // Sabse tez (flash-lite) pehle; bade model sirf jab chhota na mile ya na padh paaye
    const MODELS = ['gemini-3.1-flash-lite', 'gemini-3.5-flash-lite', 'gemini-3.8-flash', 'gemini-3.6-flash', 'gemini-3-flash-preview'];
    const STRONG = 'gemini-3.8-flash';
    const lsGet = k => { try { return localStorage.getItem(k) || ''; } catch (e) { return ''; } };
    const lsSet = (k, v) => { try { if (v) localStorage.setItem(k, v); else localStorage.removeItem(k); } catch (e) {} };

    function parseJson(txt) {
        const t = String(txt || '').trim().replace(/^```(?:json)?/i, '').replace(/```$/, '').trim();
        return JSON.parse(t);
    }

    // parts: [{text}, {inline_data:{mime_type,data}}]  ->  JSON object
    // opts: { schema: responseSchema (pakka JSON dhaancha), model: is model se hi (jaise STRONG) }
    // Tez: thinkingLevel "minimal" (model na maane to bina iske, aur yaad), 404 wale model yaad karke chhodo
    const BAD_LS = 'bj_gemini_bad_models', NOTHINK_LS = 'bj_gemini_nothink', NOSCHEMA_LS = 'bj_gemini_noschema';
    const listGet = k => lsGet(k).split(',').filter(Boolean);
    const listAdd = (k, m) => lsSet(k, [...new Set([...listGet(k), m])].join(','));
    const now = () => (window.performance && performance.now) ? performance.now() : Date.now();
    async function ask(parts, opts) {
        opts = opts || {};
        const key = lsGet(KEY_LS);
        if (!key) throw new Error('NOKEY');
        const bad = listGet(BAD_LS);
        const chain = opts.model ? [opts.model] : [...new Set([lsGet(MODEL_LS), ...MODELS].filter(m => m && !bad.includes(m)))];
        if (!chain.length) chain.push(...MODELS); // sab bad ho gaye the to phir se try
        let lastErr = 'Gemini jawab nahi de paaya';
        for (const m of chain) {
            let useThink = !listGet(NOTHINK_LS).includes(m);
            let useSchema = !!opts.schema && !listGet(NOSCHEMA_LS).includes(m);
            for (let tryNo = 0; tryNo < 3; tryNo++) {
                let r, j;
                const gen = { temperature: 0, responseMimeType: 'application/json' };
                if (useThink) gen.thinkingConfig = { thinkingLevel: 'minimal' };
                if (useSchema) gen.responseSchema = opts.schema;
                const t0 = now();
                try {
                    r = await fetch('https://generativelanguage.googleapis.com/v1beta/models/' + encodeURIComponent(m) + ':generateContent', {
                        method: 'POST',
                        headers: { 'Content-Type': 'application/json', 'x-goog-api-key': key },
                        body: JSON.stringify({ contents: [{ parts }], generationConfig: gen })
                    });
                    j = await r.json().catch(() => ({}));
                } catch (e) { throw new Error('Internet / Gemini tak pahunch nahi paaye'); }
                const ms = Math.round(now() - t0);
                console.log(`[Gemini] ${m} ${r.status} ${ms} ms${useThink ? ' (minimal)' : ''}${useSchema ? ' (schema)' : ''}`);
                if (r.ok) {
                    api.lastMs = ms; api.lastModel = m;
                    const ps = (((j.candidates || [])[0] || {}).content || {}).parts;
                    try { return parseJson((ps || []).filter(p => !p.thought).map(p => p.text || '').join('')); }
                    catch (e) { lastErr = 'Gemini ka jawab samajh nahi aaya, dobara try karo'; break; }
                }
                const msg = (j.error && j.error.message) || ('HTTP ' + r.status);
                if (r.status === 400 && useThink && /think/i.test(msg)) { useThink = false; listAdd(NOTHINK_LS, m); continue; }
                if (r.status === 400 && useSchema && /schema|response_?schema|nullable|enum/i.test(msg)) { useSchema = false; listAdd(NOSCHEMA_LS, m); continue; }
                if (r.status === 404) { lastErr = 'Model "' + m + '" nahi mila'; if (!opts.model) listAdd(BAD_LS, m); break; }
                if (r.status === 400 && /API key/i.test(msg)) throw new Error('Gemini key galat hai. Sahi key daalo.');
                if (r.status === 403) throw new Error('Gemini key ko ijazat nahi mili (' + msg + ')');
                if (r.status === 429) throw new Error('Gemini ki free limit poori ho gayi. Thodi der baad try karo.');
                lastErr = msg;
                break;
            }
        }
        throw new Error(lastErr);
    }

    const api = window.BJGemini = {
        MODELS, STRONG, lastMs: 0, lastModel: '',
        hasKey: () => !!lsGet(KEY_LS),
        getModel: () => lsGet(MODEL_LS),
        setKey: k => lsSet(KEY_LS, String(k || '').trim()),
        setModel: m => lsSet(MODEL_LS, String(m || '').trim()),
        ask
    };
})();
