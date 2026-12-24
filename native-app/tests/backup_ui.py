#!/usr/bin/env python3
"""Offline app: password bhoolna, Downloads me backup, raat 2 baje ka alarm, app HATA kar dobara daalna, backup se poora data wapas. Data nakli."""
from uihelp import *
import uihelp
DL = "/sdcard/Download/Offline App Backup"
def tapfile(nm):
    m = [b for t, _, b in nodes() if t == nm]
    if m: adb("shell", "input", "tap", *center(m[-1])); time.sleep(3)
    return bool(m)
def files(): return sorted(x for x in adb("shell", "ls", f"'{DL}'").decode().split() if x.startswith("Offline_Backup_"))
def fetch(name): adb("pull", f"{DL}/{name}", "got.json"); return json.load(open("got.json", encoding="utf8"))
def everything():
    docs("x"); c = sqlite3.connect("p.db"); r = {(a, b): json.loads(j) for a, b, j in c.execute("select col,id,json from docs")}; c.close(); return r
def inject(rows):
    adb("shell", "am", "force-stop", PKG); docs("x"); c = sqlite3.connect("p.db")
    for col, i, j in rows: c.execute("insert or replace into docs values(?,?,?)", (col, i, json.dumps(j, ensure_ascii=False)))
    c.commit(); c.execute("pragma wal_checkpoint(truncate)"); c.execute("pragma journal_mode=delete"); c.close()
    own = adb("shell", "stat", "-c", "%u:%g", f"/data/data/{PKG}").decode().strip()
    adb("shell", "rm", "-f", DB + "-wal", DB + "-shm"); adb("push", "p.db", DB); adb("shell", "chown", own, DB); adb("shell", "chmod", "660", DB); adb("shell", "restorecon", DB)
def bhav():
    if "Dukaan ki jaankari" in texts() and "App shuru karne se pehle" in texts(): tap("Purana backup wapas lana hai? Abhi chhodo", wait=3, scroll=3)
    if "Aaj ka bhav Save" in texts(): tap("Kal wala hi", wait=2)
def settings():
    bhav()
    for _ in range(4):
        if not front(): start(); bhav()
        if "Menu" in texts(): break
        adb("shell", "input", "keyevent", "4"); time.sleep(1.2)
    tap("Menu", last=True, wait=1.2); tap("Settings", last=True, wait=3, scroll=3)
def new_login(pw="test1234"):
    typ(0, "malik"); typ(1, pw); hide(); typ(2, pw); hide(); tap("Login banao", wait=6); bhav()

adb("root"); time.sleep(3); adb("wait-for-device"); adb("uninstall", PKG); adb("shell", f"rm -rf '{DL}'; content delete --uri content://media/external/downloads --where \"_display_name like 'Offline_Backup%'\""); adb("install", "-r", APK); adb("logcat", "-b", "all", "-c")
adb("shell", "settings", "put", "global", "hide_error_dialogs", "1"); time.sleep(30); adb("shell", "input", "keyevent", "3"); time.sleep(2)
start(); print("SHURU", texts()[:8]); new_login(); ok("login", "Menu" in texts(), texts()[:8]); shot("login_ke_baad")
import random; random.seed(3)
big = "data:image/jpeg;base64," + "".join(random.choice("ABCDEFGHIJKLMNOPabcdefghijklmnop0123456789+/") for _ in range(1_700_000))
rows = [("customers", str(i), {"id": i, "name": f"GRAHAK {i} हिंदी \"x\" \\ \n", "mobile": f"9{i:09d}", "x": 5.0, "y": None, "z": True, "n": 12345678901234}) for i in range(1, 1501)]
rows += [("cashflow", str(i), {"id": i, "type": "IN", "amount": i * 10.5, "date": "2026-12-01T10:00:00.000Z", "mode": "Cash", "category": "Test"}) for i in range(1, 801)]
rows += [("settings", "bill_print_format", {"id": "bill_print_format", "key": "bill_print_format", "value": {"common": {"shopName": "Backup Dukaan", "logoTop": "Backup", "logoSub": "Dukaan"}}})]
rows += [("photos", f"inv_photo_{i}", {"id": f"inv_photo_{i}", "data": big[: 1_700_000 - i], "kind": "inv_photo"}) for i in range(12)]
inject(rows); start(); time.sleep(6); shot("data_ke_baad"); print("DATA", texts()[:10]); bhav()
f0 = files(); ok("app khulte hi pehla backup", len(f0) >= 1, f0)
settings(); t = tap("Abhi phone me backup lo", wait=1, scroll=14); 
for _ in range(20):
    time.sleep(2)
    if len(files()) > len(f0): break
time.sleep(2); shot("backup_card"); f1 = files(); ok("backup button se file", t and len(f1) == len(f0) + 1, f1)
before = everything(); g = fetch(f1[-1]); have = {(c, r["__docId"]): r for c, l in g.items() if isinstance(l, list) for r in l}
ok("file me poora data", len(have) == len(before) and all({k: v for k, v in have[k0].items() if k != "__docId"} == b for k0, b in before.items()), f"{len(have)} / {len(before)}, {os.path.getsize('got.json')//1048576} MB")

# v149: backup par password. File ko app se alag (python me) khol kar bhi dekho
subprocess.run([sys.executable, "-m", "pip", "install", "-q", "--break-system-packages", "cryptography"])
def unseal(name, pw):
    import hashlib, struct
    from cryptography.hazmat.primitives.ciphers.aead import AESGCM
    adb("pull", f"{DL}/{name}", "got.ssb"); b = open("got.ssb", "rb").read(); assert b[:8] == b"SSBACK1\n"; it = struct.unpack(">I", b[8:12])[0]
    a = AESGCM(hashlib.pbkdf2_hmac("sha256", pw.encode(), b[12:28], it, 32)); p = 36; i = 0; out = []
    while p < len(b): l, n = struct.unpack(">BI", b[p:p + 5]); out.append(a.decrypt(b[28:36] + struct.pack(">I", i), b[p + 5:p + 5 + n], b[:36] + bytes([l]))); p += 5 + n; i += 1
    assert l == 1; return b, json.loads(b"".join(out))
s = texts(); ok("password nahi hai likha", any("Backup par password nahi hai" in x for x in s)); tap("Password set karo", wait=2)
typ(0, "dukaan1234"); typ(1, "dukaan123"); hide(); tap("Password lagao", wait=2); shot("backup_password"); ok("alag password ruka", "Dono password alag hain" in texts(), texts()[-8:])
typ(1, "4"); hide(); tap("Password lagao", wait=3)
for _ in range(25):
    time.sleep(2)
    if any(x.endswith(".ssb") for x in files()): break
time.sleep(4); f1 = files(); shot("password_laga"); lk = [x for x in f1 if x.endswith(".ssb")]; ok("naya backup password wala", len(lk) == 1 and any("Backup par password laga hai" in x for x in texts()), f1)
raw, g = unseal(lk[-1], "dukaan1234"); have = {(c, r["__docId"]): r for c, l in g.items() if isinstance(l, list) for r in l}; now = everything()
ok("lock file me khula naam nahi", b"GRAHAK" not in raw and b"__docId" not in raw); ok("lock file me poora data", len(have) == len(now) and all({k: v for k, v in have[k0].items() if k != "__docId"} == b for k0, b in now.items()), f"{len(have)} / {len(now)}")

# raat 2 baje: ghadi 1:59:40 par, app band
adb("shell", "am", "kill", PKG); adb("shell", "input", "keyevent", "3"); time.sleep(2)
print("ALARM", [x.strip() for x in adb("shell", "dumpsys", "alarm").decode("utf8", "ignore").splitlines() if "DRIVE_BACKUP" in x][:3])
adb("shell", "settings", "put", "global", "auto_time", "0"); adb("shell", "date", "123101582026.30"); adb("shell", "am", "broadcast", "-a", "android.intent.action.TIME_SET"); time.sleep(150)
f2 = files(); ok("raat 2 baje apne aap backup", len(f2) == len(f1) + 1 and "_0200" in f2[-1] and f2[-1].endswith(".ssb"), [f2, adb("shell", "date").decode().strip()])

# password bhool gaye
adb("shell", "locksettings", "set-pin", "1111"); start(); settings()
for _ in range(4):
    if "Menu" in texts(): break
    adb("shell", "input", "keyevent", "4"); time.sleep(1.2)
tap("Menu", last=True, wait=1.2); tap("Logout", last=True, wait=1.5); tap("Logout", last=True, wait=3)
tap("Password bhool gaye?", wait=3); shot("phone_lock"); ok("phone ka lock poochha", "Naya password" not in texts(), texts()[:8])
adb("shell", "input", "text", "1111"); adb("shell", "input", "keyevent", "66"); time.sleep(3); shot("naya_password"); s = texts(); ok("naya password page", "Password badlo" in s and any("malik" in x for x in s), s[:8])
typ(0, "naya5678"); typ(1, "naya5678"); hide(); tap("Password badlo", wait=5); bhav(); ok("naya password se andar", "Menu" in texts(), texts()[:8])
adb("shell", "locksettings", "clear", "--old", "1111")

# app HATAO, dobara daalo, backup se wapas lao
want = everything(); ok("jaankari backup me", ("settings", "bill_print_format") in want); adb("shell", "am", "force-stop", PKG); adb("uninstall", PKG); f3 = files(); ok("app hatane par backup file bachi", f3 == f2, f3)
adb("install", "-r", APK); start(); shot("naya_phone"); new_login()
ok("naya app khaali", len(everything()) == 0)
settings(); tap("Restore from File", wait=4, scroll=14); shot("chuno")
nm = f3[-1]
if not tapfile(nm):
    tap("Show roots", wait=2); tap("Downloads", wait=3, last=True); tap("Offline App Backup", exact=False, wait=3); print("PICK", texts()[:30]); tapfile(nm)
shot("password_poochha"); ok("password poochha, bina uske restore nahi", "Backup ka password" in texts() and "Haan, restore" not in texts(), texts()[-8:])
typ(0, "galat9999"); hide(); tap("Kholo", wait=5); shot("galat_password"); ok("galat password ruka, data khaali", "Password galat hai" in texts() and not [k for k in everything() if k[0] == "customers"], texts()[-8:])
f = fields(); adb("shell", "input", "tap", *center(f[0])); time.sleep(.5); adb("shell", "input", "keyevent", "123")
for _ in range(9): adb("shell", "input", "keyevent", "67")
adb("shell", "input", "text", "dukaan1234"); hide(); tap("Kholo", wait=5)
tap("Haan, restore", wait=5)
for _ in range(30):
    if any("Restore ho gaya" in x or "Restore Error" in x for x in texts()): break
    time.sleep(3)
shot("restore"); got = everything()
ok("poora data hubahu wapas", {k: v for k, v in got.items()} == want, [len(got), len(want), [k for k in want if got.get(k) != want[k]][:5], [x for x in texts() if "Restore" in x]])
adb("shell", "input", "swipe", "500", "900", "500", "1700", "400"); time.sleep(3); ok("naye phone par bhi wahi password laga", any("Backup par password laga hai" in x for x in texts()), texts()[-20:]); tap("Restore from File", wait=0, scroll=3); time.sleep(2); adb("shell", "input", "keyevent", "4"); time.sleep(2)
# kharab file: kuch na badle
fetch(next(x for x in f3 if x.endswith(".json"))); open("bad.json", "w").write(open("got.json", encoding="utf8").read()[:200000]); adb("push", "bad.json", "/sdcard/Download/kharab.json"); adb("shell", "content", "call", "--uri", "content://media", "--method", "scan_volume", "--arg", "external_primary"); time.sleep(3)
tap("Restore from File", wait=4, scroll=3)
if not tapfile("kharab.json"): tap("Show roots", wait=2); tap("Downloads", wait=3, last=True); tapfile("kharab.json")
tap("Haan, restore", wait=10); adb("shell", "input", "swipe", "500", "1600", "500", "900", "400"); time.sleep(1.5); shot("kharab"); s = texts()
ok("kharab file ka sandesh", any("kharab ya adhoori" in x for x in s), s[-12:]); ok("kharab file se kuch nahi badla", everything() == got)
ok("crash nahi", not crash(), adb("logcat", "-d", "-b", "crash").decode()[-1500:]); print("GALAT:", bad); print("KUL FAIL", len(bad)); sys.exit(1 if bad else 0)
