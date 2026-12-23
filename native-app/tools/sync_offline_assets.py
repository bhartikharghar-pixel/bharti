#!/usr/bin/env python3
"""Website (main) ki bill/receipt wali files offline app me laao + dukaan ke logo / apne naam ke liye chhote badlav.
Chalao: python3 native-app/tools/sync_offline_assets.py   (haath se src/offline/assets/site ki file mat badlo)"""
import subprocess, os
R = os.path.dirname(os.path.dirname(os.path.abspath(__file__))); D = R + "/app/src/offline/assets/site/"
FIX = {
 "bill-print.js": [('<div class="bjb-logo"><div class="bjb-logo1">', '<div class="bjb-logo">${/^data:image\\//.test(C.logoImg || \'\') ? `<img src="${esc(C.logoImg)}" style="max-height:56px; max-width:170px;">` : \'\'}<div class="bjb-logo1">')],
 "thermal-print.js": [
  ("`${c.logoTop || 'भारती'} ${c.logoSub || 'ज्वेलर्स'}`.trim()", "`${c.logoTop || ''} ${c.logoSub || ''}`.trim()"),
  ("shopCache = { name,", "shopCache = { name, logo: c.logoImg || '',"),
  ("const head = [{ t: 'center', text: s.name, b: true, s: 1.5 }];", "const head = [{ t: 'center', text: s.name, b: true, s: 1.5 }];\n        if (s.logo) head.unshift({ t: 'img', src: s.logo, w: 0.5, h: 0.3 });")],
 "qrcode-gen.js": [], "lang.js": [], "lang-dict.js": [],
}
for f, fx in FIX.items():
    s = subprocess.run(["git", "-C", R, "show", "origin/main:" + f], check=True, capture_output=True).stdout.decode("utf8")
    for a, b in fx:
        assert s.count(a) == 1, (f, a, s.count(a)); s = s.replace(a, b)
    open(D + f, "w", encoding="utf8", newline="").write(s)
print("ok")
