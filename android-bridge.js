// =====================================================================
// android-bridge.js — Bharti Jewellers Android app (WebView) ke liye jod.
// Browser me kuch nahi karta. App ke andar (window.AndroidInterface hone par):
//  1. window.print()  -> Android print / PDF
//  2. 🎤 SpeechRecognition (WebView me nahi hota) -> Android ka Hindi speech system
//  3. Excel/CSV/backup download (blob: link) -> phone ke Downloads/Bharti me save
//  4. A4 WiFi printer (Brother) -> bina print screen ke seedha print (app 1.4+)
// Ye file baaki voice-*.js se PEHLE load honi chahiye.
// =====================================================================
(function () {
    const A = window.AndroidInterface;
    if (!A || typeof A.isApp !== 'function') return;
    window.IS_ANDROID_APP = true;
    document.documentElement.classList.add('android-app');

    // ---------- 1. Print ----------
    if (typeof A.printPage === 'function') {
        window.print = function () {
            try { window.dispatchEvent(new Event('beforeprint')); } catch (e) {}
            // Layout ko ek pal do, phir Android print
            setTimeout(() => {
                A.printPage();
                // Android print dialog page ki us waqt ki copy leta hai; thodi der baad cleanup
                setTimeout(() => { try { window.dispatchEvent(new Event('afterprint')); } catch (e) {} }, 4000);
            }, 150);
        };
    }

    // ---------- 4. A4 WiFi printer (Brother HL-B2080DW jaisa) - seedha print ----------
    // Settings me printer chuna ho (localStorage 'bj_a4_v1') to bill/receipt bina print screen ke
    // seedha printer se. Na chune ya na chale to wahi purani print screen.
    if (typeof A.a4Print === 'function') {
        const KEY = 'bj_a4_v1';
        const cbs = {};
        let seq = 0;
        window.__a4Cb = function (id, ok, data) { const f = cbs[id]; if (!f) return; delete cbs[id]; f({ ok: !!ok, data }); };
        const call = (m, ...args) => new Promise(res => {
            const id = 'a4_' + (++seq) + '_' + Date.now();
            cbs[id] = res;
            try { A[m](...args, id); } catch (e) { delete cbs[id]; res({ ok: false, data: e.message }); }
        });
        const note = (msg, bad) => {
            try {
                let t = document.getElementById('bjA4Note');
                if (!t) {
                    t = document.createElement('div'); t.id = 'bjA4Note';
                    t.style.cssText = 'position:fixed;left:50%;bottom:22px;transform:translateX(-50%);z-index:2147483647;padding:10px 16px;border-radius:22px;font:600 14px system-ui,sans-serif;color:#fff;box-shadow:0 4px 14px rgba(0,0,0,.25);max-width:90vw;text-align:center;pointer-events:none';
                    document.body.appendChild(t);
                }
                t.style.background = bad ? '#c62828' : '#1b5e20';
                t.textContent = msg; t.style.display = 'block';
                clearTimeout(t._h); t._h = setTimeout(() => { t.style.display = 'none'; }, bad ? 4500 : 3000);
            } catch (e) {}
        };
        window.BJA4 = {
            supported: true,
            config() { try { return JSON.parse(localStorage.getItem(KEY) || 'null'); } catch (e) { return null; } },
            save(c) { if (c && c.host) localStorage.setItem(KEY, JSON.stringify({ host: c.host, port: Number(c.port) || 631, path: c.path || 'ipp/print', name: c.name || '', model: c.model || '', duplex: c.duplex !== false })); else localStorage.removeItem(KEY); },
            discover() { return call('a4Discover').then(r => Array.isArray(r.data) ? r.data : []); },
            check(c) { return call('a4Check', JSON.stringify(c)); },
            note,
            openSetup
        };
        const esc = t => String(t == null ? '' : t).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/"/g, '&quot;');
        // Printer chunne ka dabba (Settings aur Salesman app dono me)
        function openSetup(opts) {
            opts = opts || {};
            let m = document.getElementById('bjA4Setup');
            if (m) m.remove();
            m = document.createElement('div'); m.id = 'bjA4Setup';
            m.style.cssText = 'position:fixed;inset:0;background:rgba(0,0,0,.55);z-index:2147483600;display:flex;align-items:center;justify-content:center;padding:14px;font-family:system-ui,sans-serif';
            const B = 'padding:11px 14px;border-radius:8px;font-weight:700;cursor:pointer;font-size:14px;';
            m.innerHTML = `<div style="background:#fff;border-radius:12px;max-width:430px;width:100%;max-height:88vh;overflow:auto;padding:16px;box-shadow:0 10px 30px rgba(0,0,0,.3)">
                <div style="display:flex;justify-content:space-between;align-items:center;margin-bottom:6px"><b style="color:#1565c0;font-size:17px">🖨️ A4 Printer (WiFi)</b><button data-x="close" style="border:none;background:none;font-size:24px;cursor:pointer;color:#666">×</button></div>
                <div style="font-size:13px;color:#555;line-height:1.45;margin-bottom:10px">Printer chalu karo. Phone aur printer <b>ek hi WiFi</b> par hon.</div>
                <div id="bjA4Cur" style="background:#e3f2fd;border:1px solid #90caf9;border-radius:8px;padding:9px;font-size:13px;margin-bottom:10px"></div>
                <label style="display:flex;gap:8px;align-items:flex-start;font-size:13px;margin-bottom:10px;cursor:pointer"><input type="checkbox" id="bjA4Dup" style="margin-top:3px"><span><b>Dono taraf chhapo</b> (bill aage, Terms peeche, ek hi kagaz par). Ek page ka kaam ek taraf hi chhapega.</span></label>
                <button data-x="find" style="${B}width:100%;background:#1565c0;color:#fff;border:none">🔍 Printer dhundo</button>
                <div id="bjA4List" style="margin-top:10px"></div>
                <div style="margin-top:12px;border-top:1px dashed #ccc;padding-top:10px;font-size:13px">
                    <b>Na mile to printer ka IP daalo:</b>
                    <div style="display:flex;gap:6px;margin-top:6px"><input id="bjA4Ip" inputmode="decimal" placeholder="jaise 192.168.1.25" style="flex:1;padding:10px;border:1px solid #ccc;border-radius:8px;font-size:15px"><button data-x="ip" style="${B}background:#fff;color:#1565c0;border:1px solid #1565c0">Jodo</button></div>
                    <div style="color:#777;font-size:12px;margin-top:5px;line-height:1.4">IP printer ki "Network Configuration" report me likha hota hai (Brother par aksar <b>Go</b> button jaldi-jaldi 3 baar dabane se ye report chhapti hai).</div>
                </div>
                <div style="display:flex;gap:8px;margin-top:12px">
                    ${opts.onTest ? `<button data-x="test" style="${B}flex:1;background:#fff;color:#1565c0;border:1px solid #1565c0">Test Print</button>` : ''}
                    <button data-x="forget" style="${B}background:#fff;color:#c62828;border:1px solid #fecaca">Hatao</button>
                    <button data-x="close" style="${B}flex:1;background:#eee;color:#333;border:none">Theek hai</button>
                </div></div>`;
            document.body.appendChild(m);
            let found = [];
            const cur = () => {
                const c = BJA4.config();
                m.querySelector('#bjA4Cur').innerHTML = c ? `✅ Chuna hua: <b>${esc(c.name || c.model || 'Printer')}</b> <small>(${esc(c.host)})</small><br><small>Bill / Order receipt / Day Book seedha isi se chhapenge.</small>` : '⚠️ Abhi koi A4 printer nahi chuna - print screen khulegi.';
                { const d = m.querySelector('#bjA4Dup'); if (d) { d.checked = !c || c.duplex !== false; d.disabled = !c; } }
                if (opts.onChange) try { opts.onChange(); } catch (e) {}
            };
            const use = async (p, btn) => {
                const old = btn ? btn.innerHTML : '';
                if (btn) { btn.disabled = true; btn.innerHTML = '⏳ Jod rahe hain...'; }
                let r = await BJA4.check(p);
                if (!r.ok && !p.fromList && p.path === 'ipp/print') { const r2 = await BJA4.check(Object.assign({}, p, { path: 'ipp' })); if (r2.ok) r = r2; }
                if (btn) { btn.disabled = false; btn.innerHTML = old; }
                if (r.ok && r.data && typeof r.data === 'object') {
                    BJA4.save(Object.assign({}, p, r.data, { name: p.name || r.data.model || p.host, duplex: (BJA4.config() || {}).duplex !== false }));
                    cur();
                    if (opts.onTest && confirm('Printer jud gaya: ' + (p.name || r.data.model || p.host) + '\n\nTest print karein?')) opts.onTest();
                    else note('✅ Printer jud gaya');
                } else alert('Printer se baat nahi hui.\n\n' + (typeof r.data === 'string' ? r.data : 'Ye printer seedha print ka tarika (AirPrint / Mopria) nahi batata.'));
            };
            m.querySelector('#bjA4Dup').addEventListener('change', e => { const c = BJA4.config(); if (c) { c.duplex = !!e.target.checked; BJA4.save(c); note(c.duplex ? '✅ Dono taraf chhapega' : 'Ek taraf chhapega'); } });
            m.addEventListener('click', async e => {
                const t = e.target.closest('[data-x],[data-i]');
                if (!t) { if (e.target === m) m.remove(); return; }
                if (t.dataset.i != null) return use(Object.assign({ fromList: true }, found[+t.dataset.i]), t);
                const x = t.dataset.x;
                if (x === 'close') m.remove();
                else if (x === 'forget') { if (confirm('Is phone se A4 printer hata dein? (phir print screen khulegi)')) { BJA4.save(null); cur(); } }
                else if (x === 'test') opts.onTest();
                else if (x === 'ip') {
                    const v = (m.querySelector('#bjA4Ip').value || '').trim().replace(/^https?:\/\//i, '').replace(/\/.*$/, '');
                    const hp = v.match(/^([0-9.]+|\[[0-9a-f:]+\]|[a-z0-9.-]+)(?::(\d+))?$/i);
                    if (!hp) return alert('IP sahi likho, jaise 192.168.1.25');
                    use({ host: hp[1].replace(/^\[|\]$/g, ''), port: Number(hp[2] || 631), path: 'ipp/print', name: '' }, t);
                } else if (x === 'find') {
                    const box = m.querySelector('#bjA4List');
                    t.disabled = true; t.innerHTML = '⏳ Dhundh rahe hain... (7 second)';
                    box.innerHTML = '';
                    found = await BJA4.discover();
                    t.disabled = false; t.innerHTML = '🔍 Dobara dhundo';
                    box.innerHTML = found.length ? '<div style="font-size:12px;color:#555;margin-bottom:6px">Apna printer chuno:</div>' + found.map((p, i) => `<button data-i="${i}" style="${B}display:block;width:100%;text-align:left;margin-bottom:6px;background:#f5f9ff;border:1px solid #bbdefb;color:#0d47a1">🖨️ ${esc(p.name)}<br><small style="font-weight:400;color:#555">${p.model && p.model !== p.name ? esc(p.model) + ' · ' : ''}${esc(p.host)}</small></button>`).join('')
                        : '<div style="background:#fff3e0;border:1px solid #ffcc80;border-radius:8px;padding:9px;font-size:13px">Koi printer nahi mila. Printer chalu hai? WiFi same hai? Phir dobara dhundo, ya neeche IP daalo.</div>';
                }
            });
            cur();
        }
        // Salesman app me Settings nahi hai: upar ki patti me "A4" button
        const smBtn = () => {
            const bar = document.getElementById('bjSmBar');
            if (!window.BJ_SALESMAN || !bar || document.getElementById('bjSmA4')) return;
            const b = document.createElement('button');
            b.id = 'bjSmA4'; b.textContent = '🖨️ A4'; b.style.marginLeft = 'auto';
            b.onclick = () => openSetup();
            bar.insertBefore(b, bar.lastElementChild);
        };
        if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', () => setTimeout(smBtn, 50)); else setTimeout(smBtn, 50);
        let running = false;
        // 'direct' = printer ko chala gaya, 'dialog' = purani print screen khuli
        window.bjPrintA4 = async function (jobName) {
            const c = BJA4.config();
            if (!c || !c.host || running) { A.printPage(); return 'dialog'; }
            running = true;
            note('🖨️ ' + (c.name || 'Printer') + ' pe print bhej rahe hain...');
            let r;
            try { r = await call('a4Print', JSON.stringify(c), String(jobName || 'Bharti Jewellers')); } finally { running = false; }
            if (r.ok) {
                if (r.data && r.data.host) { r.data.model = c.model; BJA4.save(r.data); }
                note('✅ Print printer ko chala gaya');
                return 'direct';
            }
            note('⚠️ Seedha print nahi hua: ' + (r.data || '') + ' - print screen khol rahe hain', true);
            A.printPage();
            return 'dialog';
        };
    }

    // ---------- 2. Bolne wala system ----------
    if (typeof A.startVoice === 'function' && !window.SpeechRecognition && !window.webkitSpeechRecognition) {
        const live = {};
        let seq = 0;
        window.__androidVoice = function (id, type, text) {
            const r = live[id]; if (!r) return;
            if (type === 'start') { r._started = true; r.onstart && r.onstart(); }
            else if (type === 'partial') {
                if (!r.interimResults) return;
                const res = [{ transcript: text }]; res.isFinal = false;
                r.onresult && r.onresult({ results: [res], resultIndex: 0 });
            } else if (type === 'result') {
                const res = [{ transcript: text }]; res.isFinal = true;
                r.onresult && r.onresult({ results: [res], resultIndex: 0 });
            } else if (type === 'error') { r.onerror && r.onerror({ error: text }); }
            else if (type === 'end') { delete live[id]; r.onend && r.onend(); }
        };
        function AndroidSpeech() { this.lang = 'hi-IN'; this.interimResults = false; this.continuous = false; this.maxAlternatives = 1; }
        AndroidSpeech.prototype.start = function () {
            this._id = 'v' + (++seq) + '_' + Date.now();
            live[this._id] = this;
            A.startVoice(this._id, this.lang || 'hi-IN');
        };
        AndroidSpeech.prototype.stop = function () { try { A.stopVoice(); } catch (e) {} };
        AndroidSpeech.prototype.abort = AndroidSpeech.prototype.stop;
        window.SpeechRecognition = AndroidSpeech;
        window.webkitSpeechRecognition = AndroidSpeech;
    }

    // ---------- 3. Download (blob: / data: links) ----------
    if (typeof A.saveFile === 'function') {
        const save = async (href, name) => {
            try {
                const blob = await (await fetch(href)).blob();
                const b64 = await new Promise((ok, bad) => { const fr = new FileReader(); fr.onload = () => ok(String(fr.result).split(',')[1] || ''); fr.onerror = bad; fr.readAsDataURL(blob); });
                A.saveFile(name || 'file', blob.type || 'application/octet-stream', b64);
            } catch (e) { alert('File save nahi hui: ' + e.message); }
        };
        // Kai page click ke turant baad link revoke kar dete hain; app me thoda ruko taaki file padh sakein
        const origRevoke = URL.revokeObjectURL.bind(URL);
        URL.revokeObjectURL = u => setTimeout(() => origRevoke(u), 15000);
        const isLocal = h => /^(blob:|data:)/i.test(h || '');
        const origClick = HTMLAnchorElement.prototype.click;
        HTMLAnchorElement.prototype.click = function () {
            if (this.hasAttribute('download') && isLocal(this.href)) { save(this.href, this.getAttribute('download')); return; }
            return origClick.apply(this, arguments);
        };
        document.addEventListener('click', e => {
            const a = e.target && e.target.closest ? e.target.closest('a[download]') : null;
            if (a && isLocal(a.href)) { e.preventDefault(); save(a.href, a.getAttribute('download')); }
        }, true);
    }
})();
