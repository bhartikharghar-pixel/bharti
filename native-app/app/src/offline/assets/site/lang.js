// lang.js — screen ke shabd Hinglish / Hindi / English (sirf dikhawa; hisaab, data aur print nahi badalte)
// Hinglish (pehle jaisa) chuna ho to ye file kuch nahi karti. Hindi/English par hi lang-dict.js aata hai.
(function () {
    var L = 'hl';
    try { L = localStorage.getItem('bj_lang') || 'hl'; } catch (e) {}
    window.BJ_LANG = L;
    window.bjSetLang = function (v) { try { localStorage.setItem('bj_lang', v); } catch (e) {} location.reload(); };
    if (L !== 'hi' && L !== 'en') return;
    document.documentElement.lang = L;
    document.write('<script src="lang-dict.js?v=1"><\/script>');
})();
