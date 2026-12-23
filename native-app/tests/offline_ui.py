#!/usr/bin/env python3
"""Offline APK (release) ko emulator par chala kar jaanch: login, saare page khulna, girvi jama, vyapari khata, bill print, app band karke data bacha. Data nakli."""
import subprocess, sys, time, re, json, os, sqlite3, xml.etree.ElementTree as ET
APK, OUT = sys.argv[1], sys.argv[2]; PKG = "com.bharti.pro.offline"; os.makedirs(OUT, exist_ok=True)
bad = []; n = 0
def sh(*a, check=False, **k): return subprocess.run(a, capture_output=True, check=check, **k).stdout
def adb(*a): return sh("adb", *a)
def ok(name, c, more=""):
    print(("PASS " if c else "FAIL ") + name + (" | " + str(more) if more else ""), flush=True)
    if not c: bad.append(name)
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
        m = [b for t, _, b in nodes() if (t == label if exact else label in t) and b[3] > b[1]]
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

adb("root"); time.sleep(3); adb("wait-for-device")
print(sh("adb", "install", "-r", APK).decode()); adb("shell", "svc", "wifi", "disable"); adb("shell", "svc", "data", "disable"); adb("logcat", "-b", "all", "-c")
adb("shell", "settings", "put", "global", "hide_error_dialogs", "1"); time.sleep(45)
adb("shell", "input", "keyevent", "82"); tap("Wait"); tap("Close app"); adb("shell", "input", "keyevent", "3"); time.sleep(3)
start(); shot("login"); f = fields(); ok("pehli baar login page", len(f) == 3, texts()[:8])
typ(0, "malik"); typ(1, "test1234"); hide(); typ(2, "test1234"); hide()
tap("Login banao", wait=6); shot("khaali_app"); ok("login bana", "Login banao" not in texts(), texts()[:12])
adb("shell", "am", "force-stop", PKG)

# ---- nakli data
import datetime as D
T = D.date.today()
def dt(ago, h=10): return (D.datetime(T.year, T.month, T.day, h) - D.timedelta(days=ago)).strftime("%Y-%m-%dT%H:%M:%S.000Z")
data = {
 "settings": {"gold_rates": {"id": "gold_rates", "key": "gold_rates", "value": {"rate24k": 130000, "rate22k": 119158, "rate18k": 97500, "rateSilver": 180000, "updatedAt": dt(1)}}},
 "customers": {"1": {"id": 1, "name": "TEST GRAHAK", "mobile": "9000000001", "city": "Test"}},
 "merchants": {"7": {"id": 7, "name": "TEST ALANKAR", "mobile": "9000000007", "category": "Both", "balance": -975000, "goldBalance": 0, "silverBalance": 0, "openingBalance": 0}},
 "merchant_payments": {str(i): {"id": i, "merchantId": 7, "date": dt(a), "paymentType": t, "amount": r, "cash": r, "mode": "Hisab Clear (Neel)" if c else "Cash", "isClearEntry": c, "note": nt} for i, a, t, r, c, nt in
   [(1, 60, "OUT", 96000, False, ""), (2, 50, "IN", 96000, True, ""), (3, 40, "OUT", 25000, False, ""), (4, 39, "IN", 10000, False, ""), (5, 10, "IN", 10000, False, "kmt"), (6, 4, "OUT", 1000000, False, "Cash Paid"), (7, 4, "IN", 30000, False, "ladu")]},
 "loans": {str(i): {"id": i, "loanNo": i, "customerId": 1, "custName": "TEST GRAHAK", "custMobile": "9000000001", "description": d, "weight": w, "purity": "22K", "amount": a, "ratePercent": 2, "date": dt(g), "dueDate": dt(g - 365), "status": s, "ledger": [], "payments": p, "topUps": [], **x} for i, d, w, a, g, s, p, x in
   [(91, "MS", 40.0, 50000, 200, "active", [], {}), (92, "Chain", 12.5, 20000, 45, "active", [], {}), (50, "Ring", 5.0, 10000, 90, "closed", [{"id": 1, "date": dt(60), "totalAmount": 10400, "cashAmount": 400, "bankAmount": 10000, "interestPaid": 400, "principalPaid": 10000}], {"closeDate": dt(60)})]},
 "inventory": {"11": {"id": 11, "barcode": "RNG11", "category": "Ring", "name": "Ring", "metal": "Gold", "purity": "22K", "grossWt": 5.0, "netWt": 5.0, "status": "stock", "type": "Tagged"}},
 "sales": {"21": {"id": 21, "invoiceNo": "122601", "date": dt(1), "customerId": 1, "custName": "TEST GRAHAK", "items": [{"id": 9, "barcode": "CHN9", "category": "Chain", "name": "Chain", "metal": "Gold", "purity": "22K", "grossWt": 8.0, "netWt": 8.0, "weight": 8.0, "rate": 11915.8, "price": 95326, "making": 9532, "total": 104858}], "subtotal": 104858, "gstAmount": 3146, "grandTotal": 108004, "totalAmount": 108004, "paidAmount": 108004, "cashPaid": 108004, "status": "completed", "isGstBill": True}},
 "cashflow": {"31": {"id": 31, "date": dt(1), "type": "IN", "amount": 108004, "mode": "Cash", "category": "Sales", "note": "Bill 122601"}},
}
docs("settings"); c = sqlite3.connect("p.db")
for col, m in data.items():
    for i, j in m.items(): c.execute("insert or replace into docs values(?,?,?)", (col, i, json.dumps(j, ensure_ascii=False)))
c.commit(); c.execute("pragma wal_checkpoint(truncate)"); c.execute("pragma journal_mode=delete"); c.close()
own = adb("shell", "stat", "-c", "%u:%g", f"/data/data/{PKG}").decode().strip()
adb("shell", "rm", "-f", DB + "-wal", DB + "-shm"); adb("push", "p.db", DB); adb("shell", "chown", own, DB); adb("shell", "chmod", "660", DB); adb("shell", "restorecon", DB)
start(); shot("pehla_page"); ok("dobara kholne par login bana raha", "Login karo" not in texts(), texts()[:10])

def bhav():
    if "Aaj ka bhav Save" not in texts(): return
    tap("Kal wala hi", wait=2)
    if "Aaj ka bhav Save" in texts():
        f = fields()
        if len(f) >= 2 and not any("130000" in t or "1,30,000" in t for t in texts()): typ(0, "130000"); typ(1, "180000"); hide()
        tap("Aaj ka bhav Save", wait=3)
bhav(); shot("bhav_ke_baad"); ok("aaj ka bhav save hua", "Aaj ka bhav Save" not in texts(), texts()[:12])

# ---- saare page
P0 = pid()
for lab in ["Dashboard", "Quick Book", "Sales", "Order", "Girvi", "Purchase", "Repair", "Inventory Stock", "HUID & Photo", "Jangad (Approval)", "Old Metal (UR)", "Stock Ledger", "Customers", "Dues & Deposit", "Merchant",
            "BC Schemes (11+1)", "Passbook", "Daybook (Rojmel)", "Cashbook", "Rate Cuts", "Reports", "Employees", "Kaam & Yaad", "Settings"]:
    for _ in range(3):
        if "Menu" in texts(): break
        adb("shell", "input", "keyevent", "4"); time.sleep(1.2)
        if pid() == P0 and PKG.encode() not in adb("shell", "dumpsys", "window", "displays"): start()
    tap("Menu", last=True, wait=1.2)
    t = tap(lab, last=True, wait=3, scroll=2); shot(lab)
    s = texts(); ok("page " + lab, t and pid() == P0 and not crash() and len(s) > 2, "" if t else s[:40])
    if crash(): print(adb("logcat", "-d", "-b", "crash").decode()[-3000:]); adb("logcat", "-b", "crash", "-c"); start(); P0 = pid()

def home():
    for _ in range(4):
        if not front(): start()
        if "Menu" in texts(): return
        adb("shell", "input", "keyevent", "4"); time.sleep(1.2)
def menu(l): home(); tap("Menu", last=True, wait=1.2); tap(l, last=True, wait=3, scroll=2)

# ---- girvi khata + jama
menu("Girvi"); tap("TEST GRAHAK", exact=False, wait=2.5); tap("Khata", wait=2); shot("girvi_khata"); s = " ".join(texts()); ok("girvi khata", "KUL HISAB" in s and "Show off girvi (1)" in s, s[:300])
tap("Show off girvi (1)", wait=1.5); adb("shell", "input", "swipe", "500", "1700", "500", "500", "300"); time.sleep(1); shot("girvi_off")
adb("shell", "input", "swipe", "500", "600", "500", "1900", "300"); time.sleep(1)
tap("#92", exact=False, wait=2.5); tap("Jama / Chhudao", wait=2.5); tap("Poora chukao (rakam bharo)", wait=1.5); shot("jama_sheet"); tap("Record Jama", wait=2); shot("jama_poocha")
for _ in range(3):
    if not tap("Haan", wait=2.5): break
adb("shell", "am", "force-stop", PKG) # save ke turant baad app band
l = docs("loans").get("92", {}); cf = [x for x in docs("cashflow").values() if x.get("id") != 31]
ok("girvi jama pakka bacha", l.get("status") == "closed" and any(abs(float(x.get("amount", 0)) - 20800) < 1 for x in cf), json.dumps([l.get("status"), l.get("payments"), cf])[:700])
start(); bhav(); shot("jama_ke_baad")

# ---- vyapari khata
menu("Merchant"); tap("TEST ALANKAR", wait=3); shot("vyapari_card"); tap("Khata", wait=3); adb("shell", "input", "swipe", "500", "1700", "500", "700", "300"); time.sleep(1); shot("vyapari_khata")
s = " ".join(texts()); ok("vyapari khata baaki", "9,75,000 Lena" in s, s[:400])

# ---- bill print (app ke andar ki file se, bina net)
menu("Sales"); tap("History", exact=False, wait=2.5); tap("Sab", wait=2); shot("history"); tap("TEST GRAHAK", exact=False, wait=2.5); shot("bill"); tap("Print", wait=5); shot("bill_print")
p = sorted(x for x in os.listdir(OUT) if "bill_print" in x)[-1] # bill WebView me hai: page ka laal rang dekho
hist = subprocess.run(["convert", f"{OUT}/{p}", "-fuzz", "8%", "-fill", "black", "+opaque", "#6b0f1a", "-fill", "white", "-opaque", "#6b0f1a", "-format", "%[fx:mean*100]", "info:"], capture_output=True).stdout.decode() if __import__("shutil").which("convert") else "1"
ok("bill print bana", "122601" in " ".join(texts()) and float(hist or 0) > 0.3, hist)

# ---- naya bill: stock se, cash
home(); menu("Sales"); 
def ftyp(hint, v):
    m = [b for t, _, b in nodes() if t == hint]
    if not m: return False
    adb("shell", "input", "tap", *center(m[0])); time.sleep(.8); adb("shell", "input", "text", v); time.sleep(1.5); return True
tap("Bill", wait=2); print("KHAANE", len(fields())); typ(2, "RNG11"); time.sleep(1.5); shot("bill_khoj"); print("KHOJ", texts()[:40])
if not tap("RNG11", exact=False, last=True, wait=2.5): adb("shell", "input", "keyevent", "66"); time.sleep(2)
hide(); shot("bill_item"); print("ITEM", texts()[:60]); tap("Bill me daalo", exact=False, wait=2.5); shot("bill_me_daala")
for _ in range(2): adb("shell", "input", "swipe", "500", "700", "500", "1700", "300"); time.sleep(.6)
print("KHAANE2", len(fields())); typ(0, "NAYA%sGRAHAK"); typ(1, "9111111111"); hide(); shot("bill_naam"); print("NAAM", texts()[:60]); adb("shell", "input", "swipe", "500", "1700", "500", "700", "300"); time.sleep(1)
tap("+ Jodo", wait=1.5); shot("bill_paisa")
tap("Save Bill", exact=False, wait=4); shot("bill_save"); print("SAVE", texts()[:60])
tap("Bina HUID ke save karo", wait=5)
for w in ("Haan", "Save karo"): tap(w, wait=2.5)
time.sleep(3); shot("bill_save2"); print("SAVE2", texts()[:60])
sl = [x for k, x in docs("sales").items() if k != "21"]; iv = docs("inventory").get("11", {})
ok("naya bill save", len(sl) == 1 and iv.get("status") == "sold", json.dumps([[x.get("invoiceNo"), x.get("grandTotal"), x.get("customerId")] for x in sl] + [iv.get("status")]))
tap("Print", wait=5); shot("naya_bill_print")

# ---- backup / restore
home(); menu("Settings"); t = tap("Backup file banao (.json)", wait=6, scroll=14); shot("backup"); ok("backup button", t); print("BACKUP", texts()[:30]); adb("shell", "input", "keyevent", "4"); time.sleep(2); front() or start(); shot("backup2"); s2 = " ".join(texts()); ok("backup bana", "Backup taiyaar" in s2, s2[-300:])
bk = json.dumps({"customers": [{"id": 555, "name": "BACKUP WALA", "mobile": "9555555555", "__docId": "555", "x": 1.5}], "__meta": {"version": 2}})
open("bk.json", "w").write(bk); adb("push", "bk.json", "/sdcard/Download/bk.json"); adb("shell", "am", "broadcast", "-a", "android.intent.action.MEDIA_SCANNER_SCAN_FILE", "-d", "file:///sdcard/Download/bk.json"); time.sleep(2)
tap("Restore from File", wait=4); shot("restore_file"); print("PICK", texts()[:40])
if not tap("bk.json", exact=False, wait=3):
    tap("Show roots", wait=2); tap("Downloads", wait=3, last=True); shot("restore_dl"); print("PICK2", texts()[:40]); tap("bk.json", exact=False, wait=3)
tap("Haan, restore", wait=4); shot("restore_ho_gaya"); ok("restore", docs("customers").get("555", {}).get("name") == "BACKUP WALA", " ".join(texts())[-300:])

# ---- salesman login + galat password
home(); tap("Menu", last=True, wait=1.2); tap("Logout", last=True, wait=1.5); tap("Logout", last=True, wait=3); shot("logout"); ok("logout", "Login karo" in texts(), texts()[:8])
typ(0, "malik"); typ(1, "galat123"); hide(); tap("Login karo", wait=4); ok("galat password ruka", "ID ya password galat hai" in texts(), texts()[:10]); shot("galat_password")

ok("crash nahi", not crash()); print("GALAT:", bad); print("KUL FAIL", len(bad)); print(adb("logcat", "-d", "-b", "crash").decode()[-2500:])
sys.exit(1 if bad else 0)
