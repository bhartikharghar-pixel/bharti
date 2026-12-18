#!/usr/bin/env python3
"""
offline/ ko LIVE ki file se banata hai.

Chalane ka tarika:  python3 tools/build_offline.py [--check]
  --check  : sirf batata hai kya badlega, likhta nahi (CI ke liye)

Soch: offline app = LIVE app - Firebase + offline ka data layer.
Ye farak har baar wahi hota hai, isliye niyam me likh diya hai.
LIVE me jo naya aaye wo apne-aap offline me aa jata hai.
"""
import os, re, sys, json, glob

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OFF = os.path.join(ROOT, 'offline')
PATCH = os.path.join(ROOT, 'tools', 'offline_patches')

# offline ki apni file - inhe kabhi LIVE se mat badalna
OWNED = {
    'db.js', 'ns.js', 'license.js', 'license-config.js', 'license.html',
    'ui.js', 'ui.css', 'mobile-fix.css', 'dash.css', 'sw.js', 'manifest.json',
    'voice-hub.js',          # offline ka apna ek-tap voice
    'settings.html',         # dukaan ki jaankari, login, license, encrypted backup
    'login.html',            # offline ka password login (Firebase wala nahi)
}
# LIVE me hain par offline me nahi chahiye
SKIP = {'offline.html', 'shop.html'}   # shop.html = grahak ka page, Firebase par hi chalta hai



def _ins_before_last(t: str, tag: str, block: str) -> str:
    """tag JS ke andar bhi likha ho sakta hai, isliye aakhri wale se pehle daalo."""
    i = t.rfind(tag)
    return t if i < 0 else t[:i] + block + t[i:]

def head_rules(t: str) -> str:
    """Har page par ek jaise badlav: Firebase hatao, offline ka data layer lagao."""
    # 1. offline ka sir (manifest, license) sabse upar
    if 'src="ns.js"' not in t:
        t = t.replace('<head>', '''<head>
    <link rel="manifest" href="manifest.json">
    <meta name="theme-color" content="#111111">
    <script src="ns.js"></script>
    <script src="license-config.js"></script>
    <script src="license.js?v=1"></script>''', 1)
    # 2. fonts aur icons app ke andar se (internet ke bina chale)
    t = re.sub(r'<link href="https://fonts\.googleapis\.com[^"]*" rel="stylesheet">',
               '<link href="assets/poppins.css" rel="stylesheet">', t)
    t = re.sub(r'<link rel="stylesheet" href="https://cdnjs\.cloudflare\.com[^"]*">',
               '<link rel="stylesheet" href="assets/fa/css/all.min.css">', t)
    # 2b. JsBarcode bhi app ke andar se
    t = re.sub(r'<script src="https://cdn\.jsdelivr\.net/npm/jsbarcode[^"]*"></script>',
               '<script src="assets/JsBarcode.all.min.js"></script>', t)
    # 3. Firebase ke script hatao
    t = re.sub(r'[ \t]*<script src="https://www\.gstatic\.com/firebasejs/[^"]*"></script>\n?', '', t)
    # 4. LIVE ka db.js -> offline ka IndexedDB wala
    t = re.sub(r'<script src="db\.js\?v=\d+"></script>', '<script src="db.js"></script>', t)
    # 5. offline ki apni CSS
    for css in ('mobile-fix.css?v=3', 'ui.css?v=3'):
        if css.split('?')[0] not in t:
            t = _ins_before_last(t, '</head>', '    <link rel="stylesheet" href="%s">\n' % css)
    # 5b. "Atki Entry" sirf LIVE ke liye (offline me entry phone me hi save hoti hai, atakti nahi)
    t = re.sub(r'[ \t]*<li><a href="atki\.html"[^>]*>.*?</a></li>\n?', '', t)
    # 6. ui.js (sidebar highlight + back button) sabse aakhir me
    if 'src="ui.js' not in t:
        t = _ins_before_last(t, '</body>', '<script src="ui.js?v=3"></script>\n')
    return t


def shop_name_rules(t: str) -> str:
    """Dukaan ka naam Settings se aaye, code me likha hua nahi (app bechne ke liye)."""
    # Lamba/khaas niyam pehle, aam niyam baad me (warna aam niyam use kha jata hai)
    reps = [
        ("Dhanyavaad,\\n*Bharti Jewellers*, Kharghar`",
         "Dhanyavaad,\\n*${bjName()}*${bjCity() ? ', ' + bjCity() : ''}`"),
        ("Thank you,\\n*Bharti Jewellers*`", "Thank you,\\n*${bjName()}*`"),
        ("*Bharti Jewellers*", "*${bjName()}*"),
        ("`Bharti_Purchases_", "`${bjFileName()}_Purchases_"),
        ("`Bharti_Jewellers_Stock_Ledger_", "`${bjFileName()}_Stock_Ledger_"),
        ("`Bharti Jewellers - Sales & Purchase", "`${bjName()} - Sales & Purchase"),
        ("Namaste Sir,\\n\\nBharti Jewellers ki ", "Namaste Sir,\\n\\n${bjName()} ki "),
        ("Thank you for shopping at Bharti Jewellers!", "Thank you for shopping at ' + bjName() + '!"),
        ("Regards,\\nBharti Jewellers'", "Regards,\\n' + bjName()"),
        ("Regards,\\nBharti Jewellers`", "Regards,\\n${bjName()}`"),
        ("Namaste ${n} ji, Bharti Jewellers se.", "Namaste ${n} ji, ${bjName()} se."),
        ("at *Bharti Jewellers*.", "at *${bjName()}*."),
        ("from *Bharti Jewellers*", "from *${bjName()}*"),
        ("reminder from *Bharti Jewellers*", "reminder from *${bjName()}*"),
        ("`*Bharti Jewellers - ", "`*${bjName()} - "),
    ]
    for a, b in reps:
        t = t.replace(a, b)
    return t


def apply_patch(name: str, t: str):
    """tools/offline_patches/<file>.json ke hisaab se badlav."""
    p = os.path.join(PATCH, name + '.json')
    if not os.path.exists(p):
        return t, []
    spec = json.load(open(p, encoding='utf-8'))
    missing = []
    for r in spec.get('replace', []):
        if r['find'] not in t:
            missing.append('replace: ' + r['find'][:60]); continue
        t = t.replace(r['find'], r['new'], 1)
    for a in spec.get('append', []):
        blk = open(os.path.join(PATCH, a['file']), encoding='utf-8').read()
        if a.get('marker') and a['marker'] in t:
            continue
        before = a.get('before', '</body>')
        if before not in t:
            missing.append('append: ' + before[:40]); continue
        t = _ins_before_last(t, before, blk + '\n')
    return t, missing


def main():
    check = '--check' in sys.argv
    changed, problems = [], []
    files = sorted(glob.glob(os.path.join(ROOT, '*.html')) + glob.glob(os.path.join(ROOT, '*.js')))
    for src in files:
        name = os.path.basename(src)
        if name in OWNED or name in SKIP:
            continue
        t = open(src, encoding='utf-8').read()
        if name.endswith('.html'):
            t = head_rules(t)
        t = shop_name_rules(t)
        t, miss = apply_patch(name, t)
        for m in miss:
            problems.append('%s -> %s' % (name, m))
        dst = os.path.join(OFF, name)
        old = open(dst, encoding='utf-8').read() if os.path.exists(dst) else None
        if old != t:
            changed.append(name)
            if not check:
                open(dst, 'w', encoding='utf-8').write(t)
    print('badla: %d file' % len(changed))
    for c in changed:
        print('   ', c)
    if problems:
        print('\nDHYAN DO - patch nahi lag paya (LIVE me wo hissa badal gaya):')
        for p in problems:
            print('   !! ' + p)
        return 1
    return 0


if __name__ == '__main__':
    sys.exit(main())
