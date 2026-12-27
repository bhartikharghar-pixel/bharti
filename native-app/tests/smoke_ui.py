#!/usr/bin/env python3
"""Har update ki jaanch (smoke test): SunarSaathi (offline APK, bina account) ke main page emulator par chala kar dekho.
Login, saare menu page, Settings > Shuruaati hisaab, Quick Book + Cash Milan, Stock, Girvi (naya), Naya Bill, Naya Order, app band karke data bacha.
Saara data nakli, sirf emulator ke phone me. Live dukaan ka Firebase kabhi nahi chhuta.
Chalao: python3 smoke_ui.py <BhartiProOffline.apk bina account> <shots folder>
Har line: PASS / FAIL (toota) / JAANKARI (sirf dekhne ke liye). Aakhir me KUL FAIL."""
from uihelp import *
import uihelp, datetime as D

def info(*a): print("JAANKARI", *a, flush=True)
adb("root"); time.sleep(3); adb("wait-for-device")
print(sh("adb", "install", "-r", APK).decode()); adb("shell", "pm", "clear", PKG); adb("shell", "settings", "put", "global", "hide_error_dialogs", "1"); adb("logcat", "-b", "all", "-c"); time.sleep(30)
adb("shell", "svc", "wifi", "disable"); adb("shell", "svc", "data", "disable") # offline app ko net nahi chahiye
adb("shell", "input", "keyevent", "82"); tap("Wait"); tap("Close app"); adb("shell", "input", "keyevent", "3"); time.sleep(2)

# ---------- 1. Login (pehli baar login banao)
start(); shot("login"); ok("login page khula", len(fields()) == 3, texts()[:8])
typ(0, "malik"); typ(1, "test1234"); hide(); typ(2, "test1234"); hide(); tap("Login banao", wait=6)
ok("login bana", "Login banao" not in texts(), texts()[:10]); adb("shell", "am", "force-stop", PKG)

# ---------- nakli data
T0 = D.datetime.now(D.timezone.utc).replace(microsecond=0)
def ago(n, h=None):
    t = T0 - D.timedelta(days=n)
    if h is not None: t = t.replace(hour=h, minute=0, second=0)
    return t.strftime("%Y-%m-%dT%H:%M:%S.000Z")
NOW = ago(0); TODAY = NOW[:10]
def inv(i, bc, cat, g, **k): return {"id": i, "barcode": bc, "category": cat, "name": cat, "metal": "Gold", "purity": "22K", "grossWt": g, "stoneWt": 0, "netWt": g, "fineWt": round(g * .9166, 3), "pieces": 1, "status": "stock", "type": "Tagged", "addedDate": ago(20), **k}
data = {
 "settings": {
  "silver_products": {"key": "silver_products", "value": ["Bichhiya", "Payal", "Silver Plate Katori Chamach"]}, "product_box": {"key": "product_box", "value": {"Payal": "S box 21"}},
  "silver_categories": {"key": "silver_categories", "value": ["S box 1", "S box 10", "S box 2", "S box 21"]},
  "gold_rates": {"key": "gold_rates", "value": {"rate24k": "130000", "rate22k": "119158", "rate18k": "97500", "rateSilver": "180000", "rateSilver925": "166500", "updatedAt": NOW}},
  "gold_categories": {"key": "gold_categories", "value": ["Ring", "Chain", "Mani", "Fine"]},
  "category_modes": {"key": "category_modes", "value": {"Fine": "bulk", "MIX": "bulk", "Mani": "bulk"}},
  "bill_print_format": {"key": "bill_print_format", "value": {"common": {"shopName": "Test Jewellers", "cityPin": "Pune - 411001"}}}},
 "merchants": {"501": {"id": 501, "name": "TEST VYAPARI", "category": "Both", "mobile": "9000000501", "balance": 0, "goldBalance": 0, "silverBalance": 0}},
 "customers": {"1": {"id": 1, "name": "TEST GRAHAK", "mobile": "9000000001", "city": "Test"}},
 "inventory": {"11": inv(11, "RNG11", "Ring", 5.0), "12": inv(12, "RNG12", "Ring", 4.0), "15": inv(15, "LOOSE-MANI-22K", "Mani", 18.0, pieces=30, type="Loose")},
 "loans": {"92": {"id": 92, "loanNo": 92, "customerId": 1, "custName": "TEST GRAHAK", "custMobile": "9000000001", "description": "Chain", "weight": 12.5, "purity": "22K", "amount": 20000, "ratePercent": 2,
   "date": ago(45), "dueDate": ago(-320), "status": "active", "ledger": [], "payments": [], "topUps": []}},
 "orders": {"900": {"id": "900", "jobType": "Order", "metal": "Gold", "customerId": "1", "orderDate": ago(3)[:10] + "T00:00:00.000Z", "dueDate": TODAY + "T00:00:00.000Z",
   "invoiceNo": "ORD-INV900", "status": "pending", "category": "Ring", "description": "Purana design", "purity": "22K", "grossWt": 5, "netWt": 5, "stoneWt": 0,
   "orderItems": [{"id": "oi_old", "category": "Ring", "description": "Purana design", "purity": "22K", "metal": "Gold", "grossWt": 5, "stoneWt": 0, "netWt": 5, "rate": 11916, "makingType": "pct", "makingVal": 12, "makingTotal": 7149.6, "baseTotal": 66729.6, "fromStock": False}],
   "oldGoldItems": [], "payments": [{"date": ago(3, 11), "amount": 10000, "mode": "Cash"}], "advancePaid": 10000, "estAmount": 66730, "grandTotal": 66730},
  "901": {"id": "901", "jobType": "Order", "metal": "Gold", "customerId": "1", "orderDate": ago(2)[:10] + "T00:00:00.000Z", "invoiceNo": "ORD-INV901", "status": "billed", "billedSaleId": "91", "category": "Ring", "description": "Galat wapsi",
   "purity": "22K", "netWt": 1, "orderItems": [], "payments": [{"date": NOW, "amount": 1100, "mode": "Cash", "stage": "billing"}], "advancePaid": 0, "grandTotal": 0, "roundOff": -1080, "excessRefund": {"amount": 1100, "mode": "Cash", "date": NOW}}},
 "sales": {"801": {"id": 801, "customerId": 1, "date": ago(200), "invoiceNo": "OLD-DUE-1234", "status": "completed", "grandTotal": 10000, "pendingAmount": 10000, "paidAmount": 0, "items": [], "isOldKhataEntry": True, "note": "purani diary"}, "91": {"id": "91", "invoiceNo": "ORD-INV901", "date": NOW, "customerId": "1", "jobType": "Order", "orderId": "901", "orderIds": ["901"], "status": "completed", "items": [], "subTotal": 1080, "roundOff": -1080, "grandTotal": 0, "paidAmount": 0, "pendingAmount": 0,
   "orderPayments": [{"mode": "Cash", "amount": 1100, "stage": "billing"}, {"mode": "Cash", "amount": -1100, "stage": "billing"}]}, "21": {"id": 21, "invoiceNo": "122601", "date": ago(1, 10), "customerId": 1, "custName": "TEST GRAHAK", "status": "completed",
   "items": [{"id": 9, "barcode": "CHN9", "category": "Chain", "name": "Chain", "metal": "Gold", "purity": "22K", "grossWt": 8.0, "netWt": 8.0, "weight": 8.0, "rate": 11915.8, "price": 95326, "making": 9532, "total": 104858}],
   "subtotal": 104858, "gstAmount": 3146, "grandTotal": 108004, "paidAmount": 108004, "pendingAmount": 0, "payments": [{"mode": "Cash", "amount": 108004}]}},
 "cashflow": {"31": {"id": 31, "date": ago(1, 10), "type": "IN", "amount": 108004, "mode": "Cash", "category": "Sales", "note": "Bill 122601"},
              "32": {"id": 32, "date": ago(3, 11), "type": "IN", "amount": 10000, "mode": "Cash", "category": "Order Advance", "note": "ORD-INV900"},
              "33": {"id": "33", "date": NOW, "type": "IN", "amount": 1100, "mode": "Cash", "category": "Order Final Payment", "note": "Final pay for ORD-INV901", "orderId": "901"},
              "34": {"id": "34", "date": NOW, "type": "OUT", "amount": 1100, "mode": "Cash", "category": "Order Excess Refund", "note": "Zyada advance wapas: ORD-INV901", "orderId": "901", "refId": "901", "customerId": "1"}},
}
docs("x"); c = sqlite3.connect("p.db")
for col, m in data.items():
    for i, j in m.items(): c.execute("insert or replace into docs values(?,?,?)", (col, i, json.dumps(j, ensure_ascii=False)))
c.commit(); c.execute("pragma wal_checkpoint(truncate)"); c.execute("pragma journal_mode=delete"); c.close()
own = adb("shell", "stat", "-c", "%u:%g", f"/data/data/{PKG}").decode().strip()
adb("shell", "rm", "-f", DB + "-wal", DB + "-shm"); adb("push", "p.db", DB); adb("shell", "chown", own, DB); adb("shell", "chmod", "660", DB); adb("shell", "restorecon", DB)
OLD_ORDER = docs("orders")["900"]

def bhav():
    if "Aaj ka bhav Save" in texts(): tap("Kal wala hi", wait=2)
def home():
    for _ in range(6):
        if not front(): start()
        bhav()
        if "Menu" in texts() and "Close sheet" not in texts(): return True
        adb("shell", "input", "keyevent", "4"); time.sleep(1.2)
    return "Menu" in texts()
def menu(l): home(); tap("Menu", last=True, wait=1.2); return tap(l, last=True, wait=3, scroll=3)
def bar(l):
    """neeche ki patti ka button: sirf screen ke andar, sabse neeche wala (page ke andar usi naam ka khaana na dabe)"""
    home()
    m = [b for t, _, b in nodes() if t == l and 0 <= b[0] and b[2] <= 1080 and (b[1] + b[3]) // 2 > 2050 and b[3] <= 2400]
    if not m: info("neeche patti me nahi mila:", l); return False
    adb("shell", "input", "tap", *center(max(m, key=lambda b: b[1]))); time.sleep(3); return True
def has(x): return any(x in t for t in texts())
def up(): adb("shell", "input", "swipe", "540", "1800", "540", "900", "300"); time.sleep(1)
def down(): adb("shell", "input", "swipe", "540", "700", "540", "1900", "300"); time.sleep(1)
def put(b, v): adb("shell", "input", "tap", *center(b)); time.sleep(.6); adb("shell", "input", "text", v); time.sleep(.4); hide()
def section(n): print("\n==== " + n, flush=True)
start(); bhav(); shot("pehla_page"); ok("data ke saath app khula", "Menu" in texts() and not crash(), texts()[:10])

# ---------- 5a. Nayi category: tag ke akshar (v174). RIN = Ring ka, RNG = purane tag (RNG11) ke, isliye RNS sujhana chahiye
section("Category tag akshar")
home(); menu("Inventory Stock"); tap("+ Naya item", wait=2.5); tap("Category set karo", exact=False, wait=2); tap("Nayi category banao", wait=2)
put(fields()[0], "Rings"); hide(); tap("Har piece ka alag tag", last=True, wait=1.5); shot("cat_akshar_same"); s = texts()
ok("same akshar par mana", any('RIN pehle se "Ring" ka hai' in x for x in s) and "RNS rakho" in s, s[-30:])
tap("Category save karo", wait=2.5, scroll=6); st = docs("settings"); ok("same akshar se category nahi bani", "Rings" not in str((st.get("gold_categories") or {}).get("value")), (st.get("gold_categories") or {}).get("value")); shot("cat_akshar_mana")
if not tap("RNS rakho", wait=1.5): up(); tap("RNS rakho", wait=1.5)
shot("cat_akshar_rns"); tap("Category save karo", wait=3, scroll=6); st = docs("settings")
ok("nayi category RNS ke saath bani", ((st.get("category_codes") or {}).get("value") or {}).get("Rings") == "RNS" and "Rings" in str((st.get("gold_categories") or {}).get("value")), st.get("category_codes"))
s = texts(); shot("cat_akshar_item"); ok("Naya item me RNS001", "RNS001" in s, s[-30:])
nd = nodes(); y = [(b[1] + b[3]) // 2 for t, _, b in nd if t == "RNS001"]; m = sorted(b for _, c, b in nd if c.endswith("EditText") and y and b[1] <= y[0] <= b[3])
if len(m) > 1: put(m[1], "2.5") # ek piece: isi line me Piece, Gross, Stone; Gross beech wala
shot("cat_wazan"); print("WAZAN", y, m, texts()[-14:]); I0 = set(docs("inventory")); j = tap("Stock me jodo", wait=2.5, scroll=2); shot("cat_jodo"); print("JODO", j, texts()[:14])
if has("Haan, jodo"): print("HAAN", tap("Haan, jodo", wait=4)); shot("cat_haan"); print("BAAD", texts()[:14])
nw = [x["barcode"] for k, x in docs("inventory").items() if k not in I0]; ok("tag RNS001 bana", nw == ["RNS001"], nw); tap("Baad me", wait=1.5); adb("shell", "input", "keyevent", "4"); time.sleep(1.5); ok("category me crash nahi", not crash())

# ---------- 5a2. Category hatana / chhupana (v175): Rings me maal hai, Chain bik chuki, Khali khaali
section("Category hatao")
def hidden(): return {k for k, v in ((docs("settings").get("category_hidden") or {}).get("value") or {}).items() if v is True}
def golds(): return str((docs("settings").get("gold_categories") or {}).get("value"))
def catset(): home(); menu("Inventory Stock"); tap("+ Naya item", wait=2.5); tap("Category set karo", exact=False, wait=2.5)
home(); menu("Inventory Stock"); time.sleep(2)
for k in range(4): # Stock > Category: rang wali patti ka aakhri button
    c = [b for x, _, b in nodes() if x == "Category"]; print("PATTI", k, c, [(x, b) for x, _, b in nodes() if x in ("Remove", "History", "Tag Print", "Excel")])
    if c and c[0][2] - c[0][0] > 60: adb("shell", "input", "tap", *center(c[0])); time.sleep(3); break
    r = [b for x, _, b in nodes() if x in ("Remove", "History", "Tag Print")]
    if r: adb("shell", "input", "swipe", "850", str((r[0][1] + r[0][3]) // 2), "150", str((r[0][1] + r[0][3]) // 2), "500"); time.sleep(1.5)
shot("patti_category"); ok("Stock > Category khula", "Nayi category banao" in texts(), texts()[:40])
catset(); tap("Rings", last=True, wait=2); tap("Category hatao", wait=3.5, scroll=6); shot("cat_hatao_maal"); s = texts()
ok("stock me maal ho to nahi hati", any("1 item stock me hain" in x for x in s) and "Rings" in golds(), s[-20:])
catset(); tap("Nayi category banao", wait=2); put(fields()[0], "Khali"); hide(); tap("Har piece ka alag tag", last=True, wait=1.5); tap("Category save karo", wait=3, scroll=6)
a = "Khali" in golds(); catset(); tap("Khali", last=True, wait=2, scroll=3); tap("Category hatao", wait=3.5, scroll=6); shot("cat_hatao_khali"); q = tap("Haan, hatao", wait=3); ok("khaali category hat gayi", a and q and "Khali" not in golds(), [a, q, golds()])
catset(); tap("Chain", last=True, wait=2); tap("Category hatao", wait=3.5, scroll=6); shot("cat_chhupao"); s = texts(); q = tap("Haan, chhupao", wait=3); shot("cat_chhupi")
ok("biki hui category chhupi, naam list me raha", q and any("purana hisaab hai" in x for x in s) and hidden() == {"Gold|Chain"} and "Chain" in golds(), [s[-12:], hidden(), golds()])
home(); menu("Inventory Stock"); tap("+ Naya item", wait=2.5); tap("Category chuno", wait=2); s = texts(); shot("cat_chhupi_naya_item"); ok("Naya item me chhupi nahi dikhti", "Ring" in s and "Chain" not in s, s[-25:])
catset(); q = tap("Wapas dikhao", wait=3, scroll=6); shot("cat_wapas"); ok("wapas dikhao", q and hidden() == set(), hidden()); home(); ok("category hatao me crash nahi", not crash())

ok("poori jaanch me crash nahi", not crash())
print("\nGALAT:", bad); print("KUL FAIL", len(bad)); print(adb("logcat", "-d", "-b", "crash").decode()[-2500:])
sys.exit(1 if bad else 0)
