// =====================================================================
// android-bridge.js — Bharti Jewellers Android app (WebView) ke liye jod.
// Browser me kuch nahi karta. App ke andar (window.AndroidInterface hone par):
//  1. window.print()  -> Android print / PDF
//  2. 🎤 SpeechRecognition (WebView me nahi hota) -> Android ka Hindi speech system
//  3. Excel/CSV/backup download (blob: link) -> phone ke Downloads/Bharti me save
// Ye file baaki voice-*.js se PEHLE load honi chahiye.
// =====================================================================
// ---------- Phone par Chrome ka 'Desktop site' chalu ho to batao ----------
// Desktop site me Chrome page ko 980px chauda bana deta hai: kabhi sab chhota, kabhi bada aur kata hua dikhta hai.
(function () {
    try {
        if (window.AndroidInterface) return;
        const dev = Math.min(screen.width || 0, screen.height || 0);
        const touch = (navigator.maxTouchPoints || 0) > 0 || 'ontouchstart' in window;
        const show = () => {
            const vw = document.documentElement.clientWidth || window.innerWidth;
            if (!(touch && dev > 0 && dev < 600 && vw > 900)) return;
            try { if (sessionStorage.getItem('bj_dsk_hide')) return; } catch (e) {}
            if (document.getElementById('bjDeskWarn')) return;
            const k = vw / dev; // page kitna chhota dikh raha hai - utna bada likho
            const d = document.createElement('div');
            d.id = 'bjDeskWarn';
            d.style.cssText = `position:fixed;left:0;right:0;top:0;z-index:2147483646;background:#b91c1c;color:#fff;font-family:sans-serif;padding:${10 * k}px ${12 * k}px;font-size:${14 * k}px;line-height:1.35;box-shadow:0 2px 8px rgba(0,0,0,.3);`;
            d.innerHTML = `<b>📱 Chrome me "Desktop site" chalu hai</b> — isliye page kabhi bahut chhota, kabhi bada aur kata hua dikhta hai.<br>
                Theek karo: upar <b>⋮</b> menu dabao → <b>"Desktop site"</b> ka ✓ hatao.
                <button style="margin-left:${8 * k}px;font-size:${13 * k}px;padding:${4 * k}px ${10 * k}px;border:0;border-radius:${6 * k}px;background:#fff;color:#b91c1c;font-weight:700;">Baad me</button>`;
            d.querySelector('button').onclick = () => { try { sessionStorage.setItem('bj_dsk_hide', '1'); } catch (e) {} d.remove(); };
            document.body.appendChild(d);
        };
        if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', show); else show();
    } catch (e) {}
})();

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
