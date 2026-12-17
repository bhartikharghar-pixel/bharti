#!/usr/bin/env python3
"""tools/lang/*.txt se lang-dict.js banata hai.
Har line:  abhi ka shabd ¦ Hindi ¦ English   (khaali = us bhasha me jaisa hai waisa)
Chalao:  python3 tools/build_lang.py
"""
import glob, json, os, re

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SEP = ' ¦ '

TRANSLATOR = r"""// lang-dict.js — APNE-AAP BANA (tools/build_lang.py). Seedha mat badlo: tools/lang/*.txt badlo.
(function () {
    var L = window.BJ_LANG, col = L === 'hi' ? 0 : 1;
    var D = __DATA__;
    var M = new Map(), REV = new Set();
    Object.keys(D).forEach(function (k) { var v = D[k][col]; if (v && v !== k) { M.set(k, v); REV.add(v); } });
    // Print wale hisse (Day Book A4, bill) kabhi nahi badalte
    var SKIP = '[data-nolang],#printBahiKhataContainer,#invoice-area,[id^="print"],#bkPrevPage';
    // Pehla hissa: in pages par poora; baaki pages par sirf menu + neeche ki bar (unke print na badlein)
    var page = (location.pathname.split('/').pop() || 'index.html').toLowerCase();
    var FULL = /^(quick|sales|loans|orders|settings)\.html$/.test(page);
    var SCOPE = '#app-sidebar,.sidebar-drawer,.sidebar-menu,#bnav,#bjSheet,#bjIn,#bjOut';
    function inScope(el) { return FULL || !!(el.closest && el.closest(SCOPE)); }
    function norm(s) { return s.replace(/\s+/g, ' ').trim(); }
    function trText(n) {
        var raw = n.nodeValue;
        if (!raw || raw.length > 400) return;
        var k = norm(raw);
        if (!k || REV.has(k)) return;
        var v = M.get(k);
        if (!v) return;
        var p = n.parentNode;
        if (!p || p.nodeType !== 1) return;
        var t = p.tagName;
        if (t === 'SCRIPT' || t === 'STYLE' || t === 'TEXTAREA' || t === 'TITLE') return;
        if (t === 'OPTION' && !p.hasAttribute('value')) return; // value = text wale option ko mat chhuo
        if (p.closest && p.closest(SKIP)) return;
        if (!inScope(p)) return;
        n.nodeValue = raw.match(/^\s*/)[0] + v + raw.match(/\s*$/)[0];
    }
    function trAttr(el) {
        var ph = el.getAttribute && el.getAttribute('placeholder');
        if (!ph) return;
        var v = M.get(norm(ph));
        if (v && !(el.closest && el.closest(SKIP)) && inScope(el)) el.setAttribute('placeholder', v);
    }
    function walk(root) {
        if (!root) return;
        if (root.nodeType === 3) { trText(root); return; }
        if (root.nodeType !== 1) return;
        var tw = document.createTreeWalker(root, 4), n;
        while ((n = tw.nextNode())) trText(n);
        if (root.hasAttribute('placeholder')) trAttr(root);
        var ps = root.querySelectorAll('[placeholder]');
        for (var i = 0; i < ps.length; i++) trAttr(ps[i]);
    }
    var mo = new MutationObserver(function (recs) {
        for (var i = 0; i < recs.length; i++) {
            var r = recs[i];
            if (r.type === 'characterData') trText(r.target);
            else if (r.type === 'attributes') trAttr(r.target);
            else for (var j = 0; j < r.addedNodes.length; j++) walk(r.addedNodes[j]);
        }
    });
    mo.observe(document.documentElement, { childList: true, subtree: true, characterData: true, attributes: true, attributeFilter: ['placeholder'] });
    document.addEventListener('DOMContentLoaded', function () { walk(document.body); });
    window.bjLangWalk = walk;
})();
"""


def main():
    data, dup = {}, []
    for f in sorted(glob.glob(os.path.join(ROOT, 'tools', 'lang', '*.txt'))):
        for ln, line in enumerate(open(f, encoding='utf-8'), 1):
            line = line.rstrip('\n')
            if not line.strip() or line.lstrip().startswith('#'):
                continue
            parts = [p.strip() for p in line.split('¦')]
            key = re.sub(r'\s+', ' ', parts[0]).strip()
            hi = parts[1].strip() if len(parts) > 1 else ''
            en = parts[2].strip() if len(parts) > 2 else ''
            if key in data and data[key] != [hi, en]:
                dup.append('%s:%d %s' % (os.path.basename(f), ln, key))
            data[key] = [hi, en]
    js = TRANSLATOR.replace('__DATA__', json.dumps(data, ensure_ascii=False, separators=(',', ':')))
    open(os.path.join(ROOT, 'lang-dict.js'), 'w', encoding='utf-8').write(js)
    print('shabd: %d | Hindi: %d | English: %d' % (len(data), sum(1 for v in data.values() if v[0]), sum(1 for v in data.values() if v[1])))
    if dup:
        print('do baar alag-alag (aakhri wala liya):', *dup, sep='\n  ')


if __name__ == '__main__':
    main()
