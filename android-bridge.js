// =====================================================================
// android-bridge.js — Bharti Jewellers Android app (WebView) ke liye jod.
// Browser me kuch nahi karta. App ke andar (window.AndroidInterface hone par):
//  1. window.print()  -> Android print / PDF
//  2. 🎤 SpeechRecognition (WebView me nahi hota) -> Android ka Hindi speech system
//  3. Excel/CSV/backup download (blob: link) -> phone ke Downloads/Bharti me save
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
