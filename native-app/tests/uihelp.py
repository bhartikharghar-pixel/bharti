#!/usr/bin/env python3
"""Emulator jaanch ke chhote aujaar"""
import subprocess, sys, time, re, json, os, sqlite3, xml.etree.ElementTree as ET
APK, OUT = sys.argv[1], sys.argv[2]; PKG = "com.bharti.pro.offline"; os.makedirs(OUT, exist_ok=True)
bad = []; n = 0
def sh(*a, check=False, **k): return subprocess.run(a, capture_output=True, check=check, **k).stdout
def adb(*a): return sh("adb", *a)
def ok(name, c, more=""):
    print(("PASS " if c else "FAIL ") + name + (" | " + str(more) if more else ""), flush=True)
    if not c:
        bad.append(name)
        L = adb("logcat", "-d", "-t", "4000").decode("utf8", "ignore").splitlines()
        for x in [x for x in L if re.search(r"AndroidRuntime: (FATAL|java)|bharti|ActivityManager.*(crash|ANR|Kill)|SQLite|offline-khaata", x)][-25:]: print("LOG", x[:260])
        print("CRASH", adb("logcat", "-d", "-b", "crash").decode("utf8", "ignore")[-1800:], flush=True)
def shot(name):
    global n; n += 1
    d = adb("exec-out", "screencap", "-p"); p = f"{OUT}/{n:02d}_{re.sub('[^A-Za-z0-9]+','_',name)}.png"; open(p, "wb").write(d)
    try:
        subprocess.run(["convert", p, "-resize", "540x", "-quality", "70", p.replace(".png", ".jpg")], check=True); os.remove(p)
    except Exception: pass
def nodes():
    for _ in range(4):
        adb("shell", "uiautomator", "dump", "/sdcard/u.xml"); x = adb("exec-out", "cat", "/sdcard/u.xml").decode("utf8", "ignore")
        try:
            r = ET.fromstring(x); out = []
            for e in r.iter("node"):
                b = list(map(int, re.findall(r"-?\d+", e.get("bounds", "")))); out.append(((e.get("text") or e.get("content-desc") or ""), e.get("class", ""), b))
            return out
        except ET.ParseError: time.sleep(1)
    return []
def texts(): return [t for t, _, _ in nodes() if t]
def center(b): return str((b[0] + b[2]) // 2), str((b[1] + b[3]) // 2)
def tap(label, exact=True, wait=1.5, last=False, scroll=0):
    for i in range(scroll + 1):
        m = [b for t, _, b in nodes() if (t == label if exact else label in t) and b[3] > b[1] and (i == scroll or (b[1] + b[3]) // 2 < 2230)] # neeche kinare par aadha chhupa ho to pehle scroll
        if m: adb("shell", "input", "tap", *center(m[-1 if last else 0])); time.sleep(wait); return True
        if i < scroll: adb("shell", "input", "swipe", "750", "1500", "750", "700", "400"); time.sleep(.8)
    return False
def fields(): return [b for _, c, b in nodes() if c.endswith("EditText")]
def typ(i, v):
    adb("shell", "input", "tap", *center(fields()[i])); time.sleep(.6); adb("shell", "input", "text", v); time.sleep(.4)
def hide():
    if b"mInputShown=true" in adb("shell", "dumpsys", "input_method"): adb("shell", "input", "keyevent", "4"); time.sleep(1)
def front(): return PKG.encode() in adb("shell", "sh", "-c", "'dumpsys activity activities | grep -E ResumedActivity'")
def pid(): return adb("shell", "pidof", PKG).decode().strip()
def start(): adb("shell", "am", "start", "-W", "-n", PKG + "/com.bharti.pro.MainActivity"); time.sleep(4)
def crash(): return PKG.encode() in adb("logcat", "-d", "-b", "crash")
DB = f"/data/data/{PKG}/databases/bharti_offline.db"
def docs(col):
    for s in ("", "-wal", "-shm"):
        if os.path.exists("p.db" + s): os.remove("p.db" + s)
        adb("pull", DB + s, "p.db" + s)
    c = sqlite3.connect("p.db"); r = {i: json.loads(j) for i, j in c.execute("select id,json from docs where col=?", (col,))}; c.close(); return r

