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
   "purity": "22K", "netWt": 1, "orderItems": [], "payments": [{"date": NOW, "amount": 1100, "mode": "Cash", "stage": "billing"}], "advancePaid": 0, "grandTotal": 0, "roundOff": -1080, "excessRefund": {"amount": 1100, "mode": "Cash", "date": NOW}},
  # v181: tayyar order, item ₹5,114, advance ₹1,000 (Final bill ₹4,000 ki jaanch)
  "902": {"id": "902", "jobType": "Order", "metal": "Gold", "customerId": "1", "orderDate": ago(3)[:10] + "T00:00:00.000Z", "dueDate": TODAY + "T00:00:00.000Z",
   "invoiceNo": "ORD-INV902", "status": "ready", "category": "Ring", "description": "Final bill jaanch", "purity": "22K", "grossWt": 0.4, "netWt": 0.4, "stoneWt": 0,
   "orderItems": [{"id": "oi_902", "category": "Ring", "description": "Final bill jaanch", "purity": "22K", "metal": "Gold", "grossWt": 0.4, "stoneWt": 0, "netWt": 0.4, "finalNet": 0.4, "finalGross": 0.4, "rate": 11916, "makingType": "per_gram", "makingVal": 869, "makingTotal": 347.6, "finalMaking": 347.6, "baseTotal": 5114, "fromStock": False}],
   "oldGoldItems": [], "payments": [{"date": ago(3, 11), "amount": 1000, "mode": "Cash"}], "advancePaid": 1000, "estAmount": 5114, "grandTotal": 5114},
  # v182: item ₹5,114, purana sona ₹8,000: grahak ko ₹2,886 dena
  "903": {"id": "903", "jobType": "Order", "metal": "Gold", "customerId": "1", "orderDate": ago(3)[:10] + "T00:00:00.000Z", "dueDate": TODAY + "T00:00:00.000Z",
   "invoiceNo": "ORD-INV903", "status": "ready", "category": "Ring", "description": "Dena jaanch", "purity": "22K", "grossWt": 0.4, "netWt": 0.4, "stoneWt": 0,
   "orderItems": [{"id": "oi_903", "category": "Ring", "description": "Dena jaanch", "purity": "22K", "metal": "Gold", "grossWt": 0.4, "stoneWt": 0, "netWt": 0.4, "finalNet": 0.4, "finalGross": 0.4, "rate": 11916, "makingType": "per_gram", "makingVal": 869, "makingTotal": 347.6, "finalMaking": 347.6, "baseTotal": 5114, "fromStock": False}],
   "oldGoldItems": [{"metal": "Gold", "description": "Purani ring", "purity": "22K", "grossWt": 0.7, "stoneWt": 0, "netWt": 0.7, "fineWt": 0.641, "rate": 12476, "exchangePct": 100, "value": 8000}], "oldGoldValue": 8000, "oldGoldNet": 0.7, "oldGoldGross": 0.7, "oldGoldPurity": "22K",
   "payments": [], "advancePaid": 0, "estAmount": 5114, "grandTotal": 5114},
  # v183: cancel ka hisaab (purana sona ₹8,000 rakha, charge ₹500)
  "904": {"id": "904", "jobType": "Order", "metal": "Gold", "customerId": "1", "orderDate": ago(3)[:10] + "T00:00:00.000Z", "dueDate": TODAY + "T00:00:00.000Z",
   "invoiceNo": "ORD-INV904", "status": "pending", "category": "Ring", "description": "Cancel jaanch", "purity": "22K", "grossWt": 0.4, "netWt": 0.4, "stoneWt": 0,
   "orderItems": [{"id": "oi_904", "category": "Ring", "description": "Cancel jaanch", "purity": "22K", "metal": "Gold", "grossWt": 0.4, "stoneWt": 0, "netWt": 0.4, "finalNet": 0.4, "finalGross": 0.4, "rate": 11916, "makingType": "per_gram", "makingVal": 869, "makingTotal": 347.6, "finalMaking": 347.6, "baseTotal": 5114, "fromStock": False}],
   "oldGoldItems": [{"metal": "Gold", "description": "Purani ring", "purity": "22K", "grossWt": 0.7, "stoneWt": 0, "netWt": 0.7, "fineWt": 0.641, "rate": 12476, "exchangePct": 100, "value": 8000}], "oldGoldValue": 8000, "oldGoldNet": 0.7, "oldGoldGross": 0.7, "oldGoldPurity": "22K",
   "payments": [], "advancePaid": 0, "estAmount": 5114, "grandTotal": 5114}},
 "sales": {"801": {"id": 801, "customerId": 1, "date": ago(200), "invoiceNo": "OLD-DUE-1234", "status": "completed", "grandTotal": 10000, "pendingAmount": 10000, "paidAmount": 0, "items": [], "isOldKhataEntry": True, "note": "purani diary"}, "91": {"id": "91", "invoiceNo": "ORD-INV901", "date": NOW, "customerId": "1", "jobType": "Order", "orderId": "901", "orderIds": ["901"], "status": "completed", "items": [], "subTotal": 1080, "roundOff": -1080, "grandTotal": 0, "paidAmount": 0, "pendingAmount": 0,
   "orderPayments": [{"mode": "Cash", "amount": 1100, "stage": "billing"}, {"mode": "Cash", "amount": -1100, "stage": "billing"}]}, "21": {"id": 21, "invoiceNo": "122601", "date": ago(1, 10), "customerId": 1, "custName": "TEST GRAHAK", "status": "completed",
   "items": [{"id": 9, "barcode": "CHN9", "category": "Chain", "name": "Chain", "metal": "Gold", "purity": "22K", "grossWt": 8.0, "netWt": 8.0, "weight": 8.0, "rate": 11915.8, "price": 95326, "making": 9532, "total": 104858}],
   "subtotal": 104858, "gstAmount": 3146, "grandTotal": 108004, "paidAmount": 108004, "pendingAmount": 0, "payments": [{"mode": "Cash", "amount": 108004}]}},
 "cashflow": {"31": {"id": 31, "date": ago(1, 10), "type": "IN", "amount": 108004, "mode": "Cash", "category": "Sales", "note": "Bill 122601"},
              "32": {"id": 32, "date": ago(3, 11), "type": "IN", "amount": 10000, "mode": "Cash", "category": "Order Advance", "note": "ORD-INV900"},
              "35": {"id": 35, "date": ago(3, 11), "type": "IN", "amount": 1000, "mode": "Cash", "category": "Order Advance", "note": "ORD-INV902"},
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

# ---------- 2. Saare menu page khulte hain (crash nahi)
section("Saare page")
P0 = pid()
for lab in ["Dashboard", "Quick Book", "Sales", "Order", "Girvi", "Purchase", "Repair", "Inventory Stock", "HUID & Photo", "Jangad (Approval)", "Old Metal (UR)", "Stock Ledger", "Customers", "Dues & Deposit", "Merchant",
            "BC Schemes (11+1)", "Passbook", "Daybook (Rojmel)", "Cashbook", "Rate Cuts", "Reports", "Employees", "Kaam & Yaad", "Settings"]:
    t = menu(lab); shot("page_" + lab); s = texts()
    ok("page " + lab, t and pid() == P0 and not crash() and len(s) > 2, "" if t else s[:30])
    if crash(): print(adb("logcat", "-d", "-b", "crash").decode()[-3000:]); adb("logcat", "-b", "crash", "-c"); start(); P0 = pid()

# ---------- 3. Settings > Shuruaati hisaab (opening)
section("Shuruaati hisaab")
menu("Settings"); t = tap("📒 Shuruaati hisaab (Opening)", wait=2.5, scroll=14); shot("opening_sheet"); ok("Shuruaati hisaab khula", t and has("Opening save karo"), texts()[:15])
if t:
    f = fields(); print("OPENING KHAANE", len(f))
    if len(f) >= 6:
        put(f[0], "10000"); put(f[1], "2500"); put(f[2], "20"); put(f[3], "75"); put(f[4], "100"); put(f[5], "70")
    tap("Opening save karo", wait=3, scroll=4); shot("opening_save")
    o = (docs("settings").get("shop_opening", {}) or {}).get("value", {}) or {}
    ok("opening save hua", o.get("date", "")[:10] == TODAY and float(o.get("cash", 0)) == 10000 and float(o.get("bank", 0)) == 2500 and float(o.get("gold", 0)) == 20 and float(o.get("silver", 0)) == 100, o)

# ---------- 4. Quick Book + Cash Milan
section("Quick Book")
t = menu("Quick Book"); time.sleep(2); shot("quick"); s = texts(); ok("Quick Book khula", t and not crash() and (has("Closing") or has("CLOSING") or has("Kul Jama")), s[:25])
ok("Quick Book me opening galla 10,000", any("galla ₹10,000" in x for x in s), [x for x in s if "₹" in x][:15])
ok("Quick Book me Jama / Naame barabar (farak ki chetawani nahi)", not any("फ़र्क" in x for x in s), [x for x in s if "फ़र्क" in x or "Kul " in x])
q = tap("Cash Milan", wait=2.5); shot("cash_milan"); ok("Cash Milan khula", q and has("Day-End Cash Milan"), texts()[:12])
adb("shell", "input", "keyevent", "4"); time.sleep(1.5)
for lab in ("Sab", "IN", "OUT", "Khaane"):
    if tap(lab, wait=1.5): shot("quick_" + lab)
ok("Quick Book ke tab crash nahi", not crash())

# ---------- 5. Stock
section("Stock")
t = menu("Inventory Stock"); shot("stock"); ok("Stock khula", t and has("Ring"), texts()[:25])
tap("Ring", last=True, wait=2.5); shot("stock_ring"); ok("Ring ki list", has("RNG11") and has("RNG12"), texts()[:25])
tap("RNG12", exact=False, wait=2.5); shot("stock_item"); ok("item detail khula", not crash() and (has("Item badlo") or has("Barcode") or has("RNG12")), texts()[:20])
home(); menu("Inventory Stock"); n = tap("+ Naya item", wait=2.5); shot("stock_naya_item"); ok("+ Naya item khula", n and not crash() and len(fields()) >= 2, texts()[:20])
# v169: tag number khaane ke andar (RIN = category ke 3 akshar; purane RNG11/RNG12 alag hain)
if not tap("Category chuno", wait=2): print("JAANKARI: chips wali category")
tap("Ring", last=True, wait=2); adb("shell", "input", "tap", *center(fields()[0])); time.sleep(.6); adb("shell", "input", "keyevent", "123"); adb("shell", "input", "keyevent", "67"); adb("shell", "input", "text", "3"); time.sleep(.5); hide(); up(); shot("naya_item_tag"); s = texts(); ok("har piece me tag number", [x for x in s if x.startswith("RIN0")] == ["RIN001", "RIN002", "RIN003"], s[-30:])
for tg, v in (("RIN001", "4.5"), ("RIN002", "3.82"), ("RIN003", "5.11")): # jis khaane ke end me ye tag likha hai, usi me wazan
    nd = nodes(); y = [(b[1] + b[3]) // 2 for t, _, b in nd if t == tg]; m = sorted(b for _, c, b in nd if c.endswith("EditText") and y and b[1] <= y[0] <= b[3])
    if m: put(m[0], v)
    print("KHAANA", tg, v, y, m, texts()[-12:])
shot("naya_item_bhara"); I0 = set(docs("inventory")); tap("Stock me jodo", wait=2.5, scroll=2)
if has("Haan, jodo"): tap("Haan, jodo", wait=2.5)
shot("naya_item_save"); nw = sorted((x["barcode"], float(x["grossWt"])) for k, x in docs("inventory").items() if k not in I0)
ok("jo tag dikha wahi bana", nw == [("RIN001", 4.5), ("RIN002", 3.82), ("RIN003", 5.11)], nw); ok("save ke baad tag likha", has("RIN001"), texts()[:12]); tap("Baad me", wait=1.5)
adb("shell", "input", "keyevent", "4"); time.sleep(1.5); ok("stock me crash nahi", not crash())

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
    c = [b for x, _, b in nodes() if x == "Category" and b[1] < 700]; print("PATTI", k, c, [(x, b) for x, _, b in nodes() if x in ("Remove", "History", "Tag Print", "Excel")])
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

# ---------- 5b. Nayi Purchase: product / category ka search wala dropdown (v166)
section("Purchase dropdown")
menu("Purchase"); p = tap("Nayi Purchase", exact=False, last=True, wait=2.5) or tap("Purchase", exact=False, last=True, wait=2.5); shot("nayi_purchase"); print("PURCHASE", texts()[:25])
if not tap("Silver", wait=1.5): tap("Chaandi", wait=1.5)
d = tap("Product chuno", wait=2, scroll=2); shot("product_list"); s = texts(); ok("product ki poori list", d and all(x in s for x in ("Payal", "Bichhiya", "Silver Plate Katori Chamach")) and "S box 21" in s, s[-25:])
f = fields(); put(f[-1], "pay"); shot("product_search"); s = texts(); ok("product search", "Payal" in s and "Bichhiya" not in s, s[-12:])
tap("Payal", last=True, wait=2); shot("product_chuna"); s = texts(); ok("product + box chun gaya", "Payal" in s and "S box 21" in s, s)
c = tap("S box 21", last=True, wait=2); shot("category_list"); s = texts(); ok("category list 1, 2, 10 ke kram me", c and "Category chuno" in s and [x for x in s if x in ("S box 1", "S box 2", "S box 10")][-3:] == ["S box 1", "S box 2", "S box 10"], s[-25:])
tap("S box 2", last=True, wait=2); ok("category badli", "S box 2" in texts() and "Category chuno" not in texts(), texts()[:40])
tap("Payal", last=True, wait=2); f = fields(); put(f[-1], "Kandora"); tap('+ Naya product "Kandora"', wait=2.5); shot("naya_product"); ok("naya product juda", "Kandora" in (docs("settings").get("silver_products", {}).get("value") or []) and "Kandora" in texts(), docs("settings").get("silver_products"))
ok("purchase me crash nahi", not crash())

# ---------- 5c. Nayi Purchase: ek parchi me kai item (v170)
section("Purchase kai item")
def wazan(v):
    """Pcs | Gross | Stone wali line (ek line me teen khaane): beech wala"""
    for _ in range(7):
        f = [b for b in fields() if 250 < b[1] and b[3] < 2150]
        for b in f:
            r = sorted(x for x in f if abs(x[1] - b[1]) < 8)
            if len(r) == 3: put(r[1], v); return True
        adb("shell", "input", "swipe", "750", "1500", "750", "1000", "400"); time.sleep(.8)
    return False
PU0 = docs("purchases"); IN0 = docs("inventory"); CF0 = docs("cashflow")
menu("Purchase"); tap("Nayi Purchase", exact=False, last=True, wait=2.5) or tap("Purchase", exact=False, last=True, wait=2.5)
ok("Kai line button hata", not has("Kai line"), texts()[:12]); v = tap("TEST VYAPARI", wait=2); w1 = wazan("10"); shot("kai_item1")
a1 = tap("+ Item add karo", wait=3.5, scroll=6); shot("kai_item1_add"); s = texts(); ok("item 1 list me gaya", v and w1 and a1 and "Item 2" in s, s)
c = tap("MIX", exact=False, wait=2) and tap("Chain", last=True, wait=2); w2 = wazan("5"); shot("kai_item2"); a2 = tap("+ Item add karo", wait=3.5, scroll=6)
for _ in range(6): up()
shot("kai_item_list"); s = texts(); ok("list me 2 item aur kul", c and w2 and a2 and any(x.startswith("1. MIX") for x in s) and any(x.startswith("2. Chain") for x in s) and any("Kul 2 item: 15.000 g" in x for x in s), s)
sv = tap("Parchi save karo (2 item)", wait=5, scroll=3); shot("kai_item_save"); np = [x for k, x in docs("purchases").items() if k not in PU0]; ni = [x for k, x in docs("inventory").items() if k not in IN0]; mb = docs("merchants").get("501", {})
ok("ek parchi, 2 purchase", sv and len(np) == 2 and len({x.get("parchiId") for x in np}) == 1 and np[0].get("parchiId") and sorted((x["category"], float(x["totalWeight"])) for x in np) == [("Chain", 5.0), ("MIX", 10.0)], np)
ok("stock me dono jude", sorted(float(x["grossWt"]) for x in ni) == [5.0, 10.0], ni)
ok("vyapari ka khaata = parchi ka jod", np and float(mb.get("balance", 0)) == sum(float(x["totalAmount"]) for x in np) > 0 and set(docs("cashflow")) == set(CF0), [mb, [x.get("totalAmount") for x in np]])
ok("kai item me crash nahi", not crash())

# ---------- 5d. Vyapari payment par isi waqt bhav kata (v172): paisa usi waqt sone me
section("Payment par bhav kata")
def reput(b, v):
    adb("shell", "input", "tap", *center(b)); time.sleep(.6); adb("shell", "input", "keyevent", "123")
    for _ in range(12): adb("shell", "input", "keyevent", "67")
    adb("shell", "input", "text", v); time.sleep(.4); hide()
def cutcheck(tag, before, cat):
    m1 = docs("merchants").get("501", {}); np = [x for k, x in docs("merchant_payments").items() if k not in MP0]; nr = [x for k, x in docs("purchases").items() if k not in PU0]
    bc = (np[0].get("bhavCut") or {}) if len(np) == 1 else {}
    ok(tag + ": payment ke saath bhav kata", len(np) == 1 and float(bc.get("fine", 0)) == 1.0 and float(bc.get("amount", 0)) == 10000, np)
    ok(tag + ": Rate Cut record (Paisa → Sona)", len(nr) == 1 and nr[0].get("type") == "Rate Cut (Settlement)" and nr[0].get("cutMode") == "cash_to_gold" and float(nr[0].get("totalFineWeight", 0)) == -1.0 and float(nr[0].get("totalAmount", 0)) == 10000, nr)
    ok(tag + ": paisa wahi, sona 1 g Lena", abs(float(m1.get("balance", 0)) - float(before.get("balance", 0))) < 0.5 and abs(float(m1.get("goldBalance", 0)) - (float(before.get("goldBalance", 0)) - 1.0)) < 0.0005, [before, m1])
    ok(tag + ": cashbook me paisa gaya", any(x.get("type") == "OUT" and float(x.get("amount", 0)) == 10000 and x.get("category") == cat for k, x in docs("cashflow").items() if k not in CF0), cat)
MP0 = docs("merchant_payments"); PU0 = docs("purchases"); CF0 = docs("cashflow"); M0 = docs("merchants").get("501", {})
menu("Merchant"); t = tap("TEST VYAPARI", wait=3); shot("vyapari_detail")
o = tap("Sona / Chaandi hisaab (aaya / gaya)", exact=False, wait=2.5, scroll=3); f = fields()
if f: put(f[0], "10000")
k = tap("🔄 Isi waqt bhav kaato", wait=1.5); shot("paycut_on"); s = texts(); ok("Sona / Chaandi hisaab me bhav kaato khula, aaj ka bhav bhara", t and o and k and "12935" in s, s[:30])
f = fields()
if len(f) > 1: reput(f[1], "10000")
tap("Pure", wait=1.2); shot("paycut_bhara"); s = texts(); ok("1.000 g fine dikha + Iske baad", any("= 1.000 g fine Sona" in x for x in s) and any("Iske baad" in x for x in s), s[-20:])
tap("Khaate me darj karo", wait=4, scroll=4); shot("paycut_save"); cutcheck("Sona / Chaandi hisaab", M0, "Merchant Settlement")
MP0 = docs("merchant_payments"); PU0 = docs("purchases"); CF0 = docs("cashflow"); M0 = docs("merchants").get("501", {})
home(); menu("Merchant"); tap("TEST VYAPARI", wait=3); d = tap("Paisa Diya", exact=False, wait=2.5); f = fields()
if f: put(f[0], "10000")
k = tap("🔄 Isi waqt bhav kaato", wait=1.5, scroll=3); f = fields(); print("PAISA DIYA KHAANE", len(f), texts()[:25])
if len(f) > 1: reput(f[1], "10000")
tap("Pure", wait=1.2); shot("paisa_diya_cut"); ok("Paisa Diya me bhav kaato", d and k and any("= 1.000 g fine Sona" in x for x in texts()), texts()[-20:])
tap("Save Entry", wait=4, scroll=4); shot("paisa_diya_save"); cutcheck("Paisa Diya", M0, "Vyapari Payment")
ok("bhav kata me crash nahi", not crash())

# ---------- 6. Girvi: list, khata, naya girvi
section("Girvi")
L0 = docs("loans"); CF0 = docs("cashflow")
def girvi():
    """Girvi list tak: neeche ki patti se; na khule to Back (pichhla page upar baitha ho) aur Menu se"""
    bar("Girvi"); shot("girvi_tab")
    if has("Naya Girvi"): return True
    info("Girvi dabane par ye khula:", texts()[:8])
    for _ in range(2):
        adb("shell", "input", "keyevent", "4"); time.sleep(1.5)
        if has("Naya Girvi"): return False
    menu("Girvi"); return False
ok("neeche patti me Girvi dabane par Girvi list khuli", girvi(), texts()[:10])
shot("girvi"); ok("Girvi list khuli (TEST GRAHAK)", has("Naya Girvi") and has("TEST GRAHAK"), texts()[:25])
tap("TEST GRAHAK", exact=False, wait=2.5); shot("girvi_grahak"); ok("grahak ki girvi khuli", has("#92") or has("Chain"), texts()[:25])
girvi(); g = tap("Naya Girvi", wait=2.5); shot("naya_girvi"); ok("Naya Girvi khula", g and has("Girvi Save"), texts()[:20])
if g:
    f = fields(); put(f[0], "TEST"); time.sleep(1); tap("TEST GRAHAK", exact=False, last=True, wait=1.5); shot("girvi_grahak_chuna")
    f = fields(); print("GIRVI KHAANE", len(f))
    if len(f) >= 3: put(f[0], "15000"); put(f[1], "Kangan"); put(f[2], "10")
    tap("Girvi Save", wait=3, scroll=3); tap("Haan, agle din par", wait=3); shot("girvi_save")
    nl = [v for k, v in docs("loans").items() if k not in L0]; ncf = [v for k, v in docs("cashflow").items() if k not in CF0]
    ok("naya girvi bana", len(nl) == 1 and float(nl[0].get("amount", 0)) == 15000 and nl[0].get("status") == "active", [[x.get("loanNo"), x.get("amount"), x.get("description")] for x in nl])
    ok("girvi ka paisa cashbook me", any(x.get("type") == "OUT" and abs(float(x.get("amount", 0)) - 15000) < 1 for x in ncf), [[x.get("type"), x.get("amount"), x.get("category")] for x in ncf])

# ---------- 6b. Purani book ka jama (v171): khaate me, cashbook me nahi
section("Purani book")
CF1 = docs("cashflow"); L1 = docs("loans")
def scrollto(x, n=8):
    for _ in range(n):
        if [b for t, _, b in nodes() if t == x and b[3] < 2230 and b[3] > b[1]]: return True
        adb("shell", "input", "swipe", "750", "1500", "750", "1000", "400"); time.sleep(.8)
    return False
def box_after(label):
    """label ke neeche wala pehla khaana"""
    nd = nodes(); y = [b[3] for t, _, b in nd if t == label]; m = sorted((b for _, c, b in nd if c.endswith("EditText") and y and b[1] >= y[-1] - 10), key=lambda b: (b[1], b[0])); return m[0] if m else None
girvi(); tap("TEST GRAHAK", exact=False, wait=2.5); tap("Chain", exact=False, wait=2.5) if not has("Jama / Chhudao") else None
shot("girvi_sale_udhari"); ok("v179 girvi page par upar Sale udhari ka dabba", has("SALE UDHARI BAAKI") and has("Dekho →"), texts()[:25])
d = tap("Dekho →", wait=3); shot("girvi_dekho_khata"); ok("v179 Dekho se usi grahak ka khata", d and has("TEST GRAHAK") and (has("Jama / Nama khaata") or has("KUL HISAB")), texts()[:25])
for _ in range(2): adb("shell", "input", "keyevent", "4"); time.sleep(1.5)
girvi(); tap("TEST GRAHAK", exact=False, wait=2.5); tap("Chain", exact=False, wait=2.5) if not has("Jama / Chhudao") else None
j = tap("Jama / Chhudao", wait=2.5); ok("v179 Jama / Chhudao me Sale udhari ki yaad", has("Sale Udhari bhi baaki hai"), texts()[:20]); o = tap("📒 Purani book", wait=1.2); shot("girvi_purani_book"); ok("girvi jama me Purani book", j and o and has("Daybook, galla, bank me nahi"), texts()[:30])
b = box_after("Cash"); put(b, "700") if b else None
scrollto("Record Jama"); tap("Record Jama", wait=4); shot("girvi_purani_save"); lp = docs("loans").get("92", {}).get("payments", [])
ok("girvi me purana jama likha", len(lp) == 1 and lp[0].get("oldBook") is True and float(lp[0]["totalAmount"]) == 700 and lp[0].get("mode") == "Purani book" and float(lp[0]["interestPaid"]) > 0, lp)
ok("cashbook me kuch nahi gaya", set(docs("cashflow")) == set(CF1)); scrollto("🗑"); shot("girvi_purana_line"); tap("🗑", wait=1.5); tap("Hatao", last=True, wait=3); ok("purana jama hataya", docs("loans").get("92", {}).get("payments") == [] and docs("loans")["92"].get("status") == "active", docs("loans").get("92", {}).get("payments"))
# nayi purani girvi + jama
girvi(); p = tap("📒 Purani", wait=2.5); f = fields(); put(f[0], "TEST"); time.sleep(1); tap("TEST GRAHAK", exact=False, last=True, wait=1.5)
tap("Girvi ki date", wait=1.5); tap("Theek", wait=1.2); f = fields(); print("PURANI GIRVI KHAANE", len(f))
if len(f) >= 4: put(f[2], "20000")
pj = scrollto("+ Purana jama (is girvi par jo paisa aa chuka hai)") and tap("+ Purana jama (is girvi par jo paisa aa chuka hai)", wait=1.2); tap("Tareekh chuno", wait=1.5); tap("Theek", wait=1.2); f = fields(); put(f[-1], "5000"); shot("purani_girvi_jama")
scrollto("Sab save karo"); tap("Sab save karo", wait=4); shot("purani_girvi_save"); nl = [v for k, v in docs("loans").items() if k not in L1]
ok("purani girvi + purana jama", p and pj and len(nl) == 1 and nl[0].get("oldBook") is True and float(nl[0]["amount"]) == 20000 and [float(x["totalAmount"]) for x in nl[0]["payments"]] == [5000] and float(nl[0]["payments"][0]["principalPaid"]) == 4600, nl or texts()[:30])
ok("purani girvi cashbook me nahi", set(docs("cashflow")) == set(CF1))
# purani udhari ke khaate se
menu("Dues & Deposit"); time.sleep(1.5); ok("Dues & Deposit seedha poora khata", has("Udhar / Jama ka poora milan") and not has("Poora khata"), texts()[:20]); ok("khata me Card / Jama-Nama switch", has("Card") and has("Jama-Nama"), texts()[:20]); tap("Jama-Nama", wait=1.2); tap("TEST GRAHAK", wait=2.5); shot("khata_jama_nama"); ok("Jama-Nama bahi khata", has("KUL HISAB") and has("JAMA") and has("NAMA"), texts()[:30]); adb("shell", "input", "keyevent", "4"); time.sleep(1.5); tap("Card", wait=1.2); k = tap("TEST GRAHAK", wait=2.5); q = scrollto("📒 Purani book") or scrollto("Payment save karo"); shot("khata_mode")
if not has("📒 Purani book"):
    m = [b for t, _, b in nodes() if t == "Bank Transfer"]
    if m: adb("shell", "input", "swipe", "900", center(m[0])[1], "100", center(m[0])[1], "300"); time.sleep(1)
o = tap("📒 Purani book", last=True, wait=1.2); b = box_after("Paisa mila (purane bill pehle, bacha advance)"); put(b, "4000") if b else None
scrollto("Payment save karo"); shot("khata_purani_book"); tap("Payment save karo", wait=4); s1 = docs("sales").get("801", {})
ok("purani udhari me jama", k and o and float(s1.get("pendingAmount", 0)) == 6000 and float(s1.get("paidAmount", 0)) == 4000 and s1.get("payments", [{}])[0].get("oldBook") is True, s1); ok("udhari ka purana jama cashbook me nahi", set(docs("cashflow")) == set(CF1)); ok("purani book me crash nahi", not crash())
# v191: bahi jaisa: poora bill Nama (10,000), payment Jama (4,000), baaki wahi 6,000
home(); menu("Dues & Deposit"); time.sleep(1.5); tap("Jama-Nama", wait=1.2); tap("TEST GRAHAK", wait=2.5); shot("khata_bill_payment"); tt = texts()
ok("khata: poora bill Nama aur payment Jama", "₹10,000" in tt and "₹4,000" in tt and any("baki ₹6,000" in x for x in tt), tt[:45]); adb("shell", "input", "keyevent", "4"); time.sleep(1.2); tap("Card", wait=1.2)

# ---------- 6c. Cashbook se hatao (v173): PIN, rokad + khaata ek saath
section("Cashbook hatao")
def jama92(v):
    """girvi #92 par asli cash jama"""
    girvi(); tap("TEST GRAHAK", exact=False, wait=2.5); has("Jama / Chhudao") or tap("Chain", exact=False, wait=2.5)
    tap("Jama / Chhudao", wait=2.5); b = box_after("Cash"); put(b, v) if b else None
    scrollto("Record Jama"); tap("Record Jama", wait=2.5); tap("Haan, agle din par", wait=2.5); return [k for k, x in docs("cashflow").items() if x.get("category") == "Loan Payment" and float(x["amount"]) == float(v)]
def hatao(txt):
    """Cashbook me txt wali entry ka 🗑"""
    menu("Cashbook"); time.sleep(1.5); f = [b for b in fields()]; put(f[0], txt) if f else None; time.sleep(1); return tap("🗑 Hatao", wait=2.5)
k1 = jama92("810"); h = hatao("Loan%sPayment"); shot("cashbook_hatao"); s = texts()
ok("hatane se pehle hisaab dikha", bool(k1) and h and any("Girvi #92: baaki" in x for x in s) and has("📒 Purani book ka tha"), s[-25:])
f = fields(); put(f[-1], "9999") if f else None; tap("📒 Purani book ka tha", wait=2.5); ok("galat PIN roka", k1 and k1[0] in docs("cashflow"), texts()[-15:])
f = fields(); put(f[-1], "1234") if f else None; tap("📒 Purani book ka tha", wait=4); shot("cashbook_purani"); lp = docs("loans").get("92", {}).get("payments", [])
ok("purani book: rokad se nikla, khaate me raha", k1 and k1[0] not in docs("cashflow") and [(float(x["totalAmount"]), x.get("oldBook")) for x in lp] == [(810.0, True)], lp)
k2 = jama92("910"); h = hatao("Loan%sPayment"); f = fields(); put(f[-1], "1234") if f else None; tap("🗑 Hatao", last=True, wait=4); lp = docs("loans").get("92", {}).get("payments", [])
ok("jama hata: rokad + girvi dono", k2 and h and k2[0] not in docs("cashflow") and [float(x["totalAmount"]) for x in lp] == [810.0], [k2, lp, texts()[-15:]])
ok("cashbook hatao me crash nahi", not crash())

# ---------- 7. Naya Bill (stock ki ring, cash)
section("Naya Bill")
S0 = docs("sales")
bar("Sales"); tap("Bill", wait=2); shot("naya_bill"); print("BILL KHAANE", len(fields())); ok("Naya Bill khula", len(fields()) >= 3 and not crash(), texts()[:20])
if len(fields()) >= 3:
    typ(2, "RNG11"); time.sleep(1.5)
    if not tap("RNG11", exact=False, last=True, wait=2.5): adb("shell", "input", "keyevent", "66"); time.sleep(2)
    hide(); shot("bill_item"); tap("Bill me daalo", exact=False, wait=2.5)
    for _ in range(2): down()
    f = fields()
    if len(f) >= 2: typ(0, "NAYA%sGRAHAK"); typ(1, "9111111111"); hide()
    up(); tap("+ Jodo", wait=1.5); shot("bill_paisa"); tap("Save Bill", exact=False, wait=4)
    tap("Bina HUID ke save karo", wait=5)
    for w in ("Haan", "Save karo"): tap(w, wait=2.5)
    time.sleep(2); shot("bill_save")
    sl = [x for k, x in docs("sales").items() if k not in S0]; iv = docs("inventory").get("11", {})
    ok("naya bill save + stock ghata", len(sl) == 1 and iv.get("status") == "sold", json.dumps([[x.get("invoiceNo"), x.get("grandTotal")] for x in sl] + [iv.get("status")]))
    ok("doosri ring stock me hi", docs("inventory").get("12", {}).get("status") == "stock")
    if tap("Print", wait=5): shot("bill_print"); ok("bill print page", has(sl[0].get("invoiceNo", "?")) if sl else False, texts()[:15])

# ---------- 8. Naya Order (category / purity dropdown, item, grahak)
section("Naya Order")
O0 = docs("orders")
bar("Order"); shot("order_list"); ok("order list khuli", has("TEST GRAHAK") or has("ORD-INV900"), texts()[:25])
n = tap("Naya Order", wait=3); shot("naya_order"); ok("Naya Order khula", n and not crash(), texts()[:20])
for _ in range(3):
    if "Item" in texts() and "Purity" in texts(): break
    up()
s = texts(); shot("order_item_form"); ok("category + purity dropdown dikhe", "Ring" in s and "22K" in s, s[-30:])
ok("item photo ka button", has("Gallery") or has("Camera") or has("photo"), s[-30:])
if tap("Ring", wait=1.5): shot("order_category_menu"); ok("category menu khula", has("Chain"), texts()[-20:]); adb("shell", "input", "keyevent", "4"); time.sleep(1)
if tap("22K", wait=1.5): shot("order_purity_menu"); ok("purity menu khula", has("18K") or has("24K"), texts()[-20:]); adb("shell", "input", "keyevent", "4"); time.sleep(1)
for _ in range(3):
    if "Gross (g)" in texts(): break
    down()
N = nodes(); y = [b[3] for t, _, b in N if t == "Item"]; e = sorted([b for _, c, b in N if c.endswith("EditText") and y and b[1] > y[0]], key=lambda b: (b[1], b[0]))
if e: put(e[0], "Smoke%sring")
gy = [b for t, _, b in nodes() if t == "Gross (g)"]; gb = sorted([b for _, c, b in nodes() if c.endswith("EditText") and gy and b[1] > gy[0][3]], key=lambda b: (b[1], b[0]))
if gb: put(gb[0], "3.5")
tap("+ Item jodo", wait=2, scroll=2); shot("order_item_juda")
for _ in range(3): adb("shell", "input", "swipe", "540", "700", "540", "2000", "200")
time.sleep(1); f = fields()
if f: put(f[0], "TEST"); tap("TEST GRAHAK", exact=False, wait=1.5)
tap("Order save karo", wait=4, scroll=6); tap("Abhi nahi", wait=2); shot("order_save")
no = [x for k, x in docs("orders").items() if k not in O0]
ok("naya order bana", len(no) == 1 and any(abs(float(i.get("grossWt", 0)) - 3.5) < .001 for i in no[0].get("orderItems", [])) if no else False, [[x.get("invoiceNo"), x.get("customerId"), len(x.get("orderItems", []))] for x in no])
ok("purana order bilkul wahi", docs("orders").get("900") == OLD_ORDER)
bar("Order"); tap("ORD-INV900", exact=False, wait=3) or tap("TEST GRAHAK", exact=False, last=True, wait=3); shot("order_detail"); ok("order detail khula", not crash() and len(texts()) > 5, texts()[:20])

# ---------- 9. App band karke data bacha, phir Quick Book me sab dikhe
section("Restart")
adb("shell", "am", "force-stop", PKG); start(); bhav(); shot("restart")
ok("restart ke baad bina login andar", "Menu" in texts(), texts()[:10])
d = docs("inventory"); ok("restart ke baad bill wala stock sold hi", d.get("11", {}).get("status") == "sold", d.get("11", {}).get("status"))
ok("restart ke baad opening bacha", docs("settings").get("shop_opening") is not None)
ok("restart ke baad naya girvi + order bache", len(docs("loans")) >= 2 and len(docs("orders")) >= 2, [len(docs("loans")), len(docs("orders"))])
menu("Quick Book"); time.sleep(2); shot("quick_baad_me"); s = texts(); ok("Quick Book phir khula", not crash() and (has("Closing") or has("CLOSING")), s[:15])
ok("aaj ke bill + girvi ke baad bhi Jama / Naame barabar", not any("फ़र्क" in x for x in s), [x for x in s if "फ़र्क" in x or "Kul " in x])

# ---------- 9b. Patti ke tab: beech me Menu se doosra page khola ho, phir bhi tab apna hi page khole
section("Patti ke tab")
def tabcheck(a, mid, b, want):
    bar(a); menu(mid); time.sleep(1); bar(b); time.sleep(1); bar(a); time.sleep(1.5); s = texts(); shot("tab_" + a + "_" + mid)
    ok(f"{a} → Menu se {mid} → {b} → phir {a} dabaya to {a} hi khula", any(x == want for x in s), s[:10])
tabcheck("Girvi", "Quick Book", "Order", "Naya Girvi")
tabcheck("Order", "Inventory Stock", "Home", "Naya Order")
tabcheck("Girvi", "Customers", "Sales", "Naya Girvi")
# v165: pehle page (Home) ke andar ke button se khula Order: phir patti ka Home dabao to Home hi khule (Quick Book pehla page ho to bhi yahi raasta)
bar("Order"); bar("Home"); time.sleep(1); h0 = texts(); ok("Order tab se Home khula", has("Naya bill"), h0[:12])
for k in (1, 2):
    c = tap("Order", wait=3); on = has("Naya Order"); bar("Home"); time.sleep(1.5); shot(f"home_se_order_wapas_{k}")
    ok(f"Home ke Order button se Order, phir patti ka Home = Home ({k})", c and on and has("Naya bill") and not has("Naya Order"), [on, texts()[:10]])

section("Order bill ki galat wapsi")
menu("Quick Book"); time.sleep(2); up(); shot("refund_quick"); print("REFUND LINE", [x for x in texts() if "Refund" in x])
bar("Order"); f = fields()
if not f: tap("Dhoondo", exact=False, wait=1.5); f = fields()
if f: put(f[0], "INV901"); time.sleep(1.5)
print("ORDER DHOONDA", len(f), texts()[:14]); shot("wapsi_list"); t = tap("ORD-INV901", exact=False, wait=3); shot("wapsi_order")
b = tap("Wapsi theek karo", wait=2, scroll=4); shot("wapsi_dabba"); ok("Wapsi theek karo khula", t and b and has("kaise aaya tha"), texts()[-20:])
if b:
    tap("UPI", last=True, wait=1); shot("wapsi_upi"); tap("Haan, theek karo", wait=4); shot("wapsi_baad"); cf = docs("cashflow"); o = docs("orders")["901"]; sl = docs("sales")["91"]
    ok("wapsi ki entry hati", "34" not in cf); ok("paisa UPI me gaya", cf.get("33", {}).get("mode") == "UPI", cf.get("33"))
    ok("order ka bill 1,100", float(o.get("grandTotal", 0)) == 1100 and float(o.get("roundOff", 0)) == 20 and not o.get("excessRefund"), [o.get("grandTotal"), o.get("roundOff"), o.get("excessRefund")])
    ok("sale ka bill 1,100", float(sl.get("grandTotal", 0)) == 1100 and float(sl.get("paidAmount", 0)) == 1100 and len(sl.get("orderPayments", [])) == 1, [sl.get("grandTotal"), sl.get("paidAmount"), sl.get("orderPayments")])

# ---------- 9d. v181: Order bill me Final bill (tay rakam) alag, payment alag
section("Order bill: Final bill aur payment")
def field_below(label):
    nd = nodes(); lb = [b for t, _, b in nd if t.startswith(label)]
    if not lb: return None
    fs = [b for _, c, b in nd if c.endswith("EditText") and b[1] >= lb[0][3] - 5]
    return fs[0] if fs else None
def find_field(label):
    for _ in range(6):
        fb = field_below(label)
        if fb and fb[3] < 2200: return fb
        up()
    return None
bar("Order"); f = fields()
if not f: tap("Dhoondo", exact=False, wait=1.5); f = fields()
if f and tap("Saaf", wait=1.5): f = fields() # pichhli jaanch ka "INV901" search me bacha rehta hai
if f: put(f[0], "INV902"); time.sleep(1.5)
t = tap("ORD-INV902", exact=False, wait=3); b = tap("Bill banao", wait=3, scroll=4); shot("fb_sheet")
ok("tayyar order ka bill khula", t and b and not crash(), texts()[-25:])
fb = find_field("Final bill")
if fb:
    put(fb, "4000"); time.sleep(1); shot("fb_4000")
    ok("Final bill 4000 par baaki udhaar 4,000", has("Baaki udhaar: ₹4,000"), [x for x in texts() if "Baaki" in x or "Round" in x])
    pa = find_field("Payment liya")
    if pa: put(pa, "1000"); tap("+ Jodo", wait=1.5, scroll=2); shot("fb_1000_cash")
    ok("₹1,000 Cash jodne par baaki 3,000", has("Baaki udhaar: ₹3,000"), [x for x in texts() if "Baaki" in x or "Cash" in x])
    S0, C0 = docs("sales"), docs("cashflow")
    tap("Bill banao", last=True, wait=2, scroll=4); shot("fb_puchha"); tap("Haan, bill banao", wait=5); shot("fb_baad")
    ns = [x for k, x in docs("sales").items() if k not in S0 and str(x.get("orderId")) == "902"]; nc = [x for k, x in docs("cashflow").items() if k not in C0 and str(x.get("orderId")) == "902"]
    sl = ns[0] if ns else {}
    ok("bill: round off -114, kul 5,000, baaki 3,000", ns and abs(float(sl.get("roundOff", 0)) + 114) < .01 and abs(float(sl.get("grandTotal", 0)) - 5000) < .01 and abs(float(sl.get("pendingAmount", 0)) - 3000) < .01,
       [sl.get("roundOff"), sl.get("grandTotal"), sl.get("paidAmount"), sl.get("pendingAmount")])
    ok("cashbook me sirf ₹1,000 Cash (4,000 nahi)", len(nc) == 1 and float(nc[0].get("amount", 0)) == 1000 and nc[0].get("mode") == "Cash", [[x.get("amount"), x.get("mode")] for x in nc])
else: ok("Final bill ka khaana mila", False, texts()[-25:])

# ---------- 9e. v182: grahak ko dena: abhi diya Cash alag, baaki khaate me jama (round off me gum nahi)
section("Order bill: grahak ko dena")
bar("Order"); f = fields()
if not f: tap("Dhoondo", exact=False, wait=1.5); f = fields()
if f and tap("Saaf", wait=1.5): f = fields()
if f: put(f[0], "INV903"); time.sleep(1.5)
t = tap("ORD-INV903", exact=False, wait=3); b = tap("Bill banao", wait=3, scroll=4); shot("dena_sheet")
ok("purana maal zyada wala order ka bill khula", t and b and not crash(), texts()[-25:])
dc = find_field("Cash diya")
if dc:
    ok("kuch na likho to poora khaate me", has("Khaate me jama rahega: ₹2,886"), [x for x in texts() if "haate" in x or "dena" in x])
    put(dc, "1000"); time.sleep(1); shot("dena_1000")
    ok("₹1,000 Cash par baaki 1,886 khaate me", has("Khaate me jama rahega: ₹1,886"), [x for x in texts() if "haate" in x])
    S0, C0, D0 = docs("sales"), docs("cashflow"), docs("deposits")
    tap("Bill banao", last=True, wait=2, scroll=4); shot("dena_puchha"); tap("Haan, bill banao", wait=5); shot("dena_baad")
    ns = [x for k, x in docs("sales").items() if k not in S0 and str(x.get("orderId")) == "903"]; nc = [x for k, x in docs("cashflow").items() if k not in C0]; nd = [x for k, x in docs("deposits").items() if k not in D0]
    sl = ns[0] if ns else {}
    ok("bill ₹5,114 hi, round off 0, baaki 0", ns and abs(float(sl.get("grandTotal", 0)) - 5114) < .01 and abs(float(sl.get("roundOff", 0))) < .01 and float(sl.get("pendingAmount", 1)) == 0, [sl.get("grandTotal"), sl.get("roundOff"), sl.get("pendingAmount")])
    ok("cashbook me sirf ₹1,000 Cash gaya", len(nc) == 1 and nc[0].get("type") == "OUT" and nc[0].get("mode") == "Cash" and float(nc[0].get("amount", 0)) == 1000, [[x.get("type"), x.get("mode"), x.get("amount")] for x in nc])
    ok("khaate me ₹1,886 jama", len(nd) == 1 and nd[0].get("type") == "IN" and abs(float(nd[0].get("amount", 0)) - 1886) < .01, [[x.get("type"), x.get("amount")] for x in nd])
else: ok("Cash diya ka khaana mila", False, texts()[-25:])

# ---------- 9f. v183: order cancel, purana sona rakha, cancel charge, thoda cash, baaki khaate me
section("Order cancel ka hisaab")
bar("Order"); f = fields()
if not f: tap("Dhoondo", exact=False, wait=1.5); f = fields()
if f and tap("Saaf", wait=1.5): f = fields()
if f: put(f[0], "INV904"); time.sleep(1.5)
t = tap("ORD-INV904", exact=False, wait=3); b = tap("Order cancel karo, paise wapas", exact=False, wait=3, scroll=5); shot("cancel_sheet")
k = tap("Dukaan ne rakha, paisa denge", wait=1.5, scroll=4); shot("cancel_rakha")
ok("cancel me purane maal ka sawaal", t and b and k and not crash(), texts()[-25:])
if k:
    ok("cancel charge 10% apne aap", has("ka 10%"), [x for x in texts() if "%" in x or "charge" in x]) # v185: 5,114 ka 10% = 511
    cd = find_field("Cash diya")
    if cd: put(cd, "1000"); time.sleep(1); shot("cancel_1000")
    C0, D0 = docs("cashflow"), docs("deposits")
    tap("Order cancel karo", last=True, wait=3, scroll=4); shot("cancel_puchha"); tap("Haan, cancel karo", wait=5); shot("cancel_baad")
    o = docs("orders")["904"]; cs = o.get("cancelSettle") or {}; p = float(cs.get("ogPrice", 0)); net = float(cs.get("net", 0))
    nc = [x for k2, x in docs("cashflow").items() if k2 not in C0]; nd = [x for k2, x in docs("deposits").items() if k2 not in D0]
    ok("order cancel, purana sona dukaan me", o.get("status") == "cancelled" and o.get("oldGoldReturned") is False, [o.get("status"), o.get("oldGoldReturned"), cs])
    ok("dena = daam − 511 (10%), daam 8,000 se zyada nahi", 0 < p <= 8000 and abs(net - (p - 511)) < .01, cs)
    ok("cashbook me ₹1,000 Cash gaya", len(nc) == 1 and nc[0].get("type") == "OUT" and float(nc[0].get("amount", 0)) == 1000, [[x.get("type"), x.get("mode"), x.get("amount")] for x in nc])
    ok("baaki khaate me jama", len(nd) == 1 and nd[0].get("type") == "IN" and abs(float(nd[0].get("amount", 0)) - (net - 1000)) < .01, [[x.get("type"), x.get("amount")] for x in nd])
# ---------- 9g. v184: Voice mode (bina net). Emulator par earbud / asli awaaz nahi, isliye likh kar: Settings switch, service, Kharcha readback, akela "haan" par save nahi, "save" par cashbook
section("Voice kharcha (likh kar)")
for p in ("android.permission.RECORD_AUDIO", "android.permission.POST_NOTIFICATIONS", "android.permission.BLUETOOTH_CONNECT"): adb("shell", "pm", "grant", PKG, p)
def vfield():
    """Voice ke dabbe ka likhne wala khaana: "Ya likho" ke paas, warna "🎧 Voice" ke neeche pehla khaana"""
    nd = nodes(); h = [b for t, _, b in nd if t.startswith("Ya likho")]
    if h:
        y = (h[0][1] + h[0][3]) // 2; fs = [b for _, c, b in nd if c.endswith("EditText") and b[1] - 20 <= y <= b[3] + 20]
        if fs: return fs[0]
    v = [b for t, _, b in nd if t == "🎧 Voice"]
    fs = sorted((b for _, c, b in nd if c.endswith("EditText") and v and b[1] > v[0][3]), key=lambda b: b[1])
    return fs[0] if fs else None
def vsay(v):
    f = vfield()
    if not f: info("voice ka likhne wala khaana nahi mila", texts()[:20]); return False
    put(f, v.replace(" ", "%s")); tap("Aage", last=True, wait=3); return True
menu("Settings"); tap("🎧 Voice mode (earbud)", wait=1, scroll=16); sw = tap("Voice mode switch", wait=4); up(); shot("voice_settings")
ok("Voice mode chalu hua (crash nahi)", sw and has("Abhi bolo") and not crash(), texts()[-15:])
tap("Abhi bolo", exact=False, wait=4, scroll=3); shot("voice_dabba")
vt = texts(); vi = vt.index("🎧 Voice") if "🎧 Voice" in vt else -1
ok("Voice ka dabba khula", vi >= 0 and vfield() is not None and not crash(), vt[vi:vi + 20] if vi >= 0 else vt[-20:])
CFv = docs("cashflow")
if vsay("kharcha chai 150 cash"):
    shot("voice_readback"); ok("kharcha ka readback aaya (abhi save nahi)", has("सेव करूं") and has("chai") and len(docs("cashflow")) == len(CFv), [x for x in texts() if "सेव" in x or "chai" in x or "₹" in x][:8])
    vsay("haan"); shot("voice_haan"); ok("akele haan par save nahi hua", len(docs("cashflow")) == len(CFv) and has("सेव बोलिए"), texts()[:12])
    vsay("save"); time.sleep(2)
    if has("डालूं"): info("din lock: agle din me daala"); vsay("haan"); time.sleep(2)
    shot("voice_save"); nv = [x for k, x in docs("cashflow").items() if k not in CFv]
    ok("save par cashbook me ₹150 Cash kharcha (Tea & Snacks)", len(nv) == 1 and nv[0].get("type") == "OUT" and float(nv[0].get("amount", 0)) == 150 and nv[0].get("mode") == "Cash" and nv[0].get("category") == "Tea & Snacks" and nv[0].get("note") == "chai",
       [[x.get("type"), x.get("amount"), x.get("mode"), x.get("category"), x.get("note")] for x in nv])
    vsay("kharcha petrol 500"); vsay("cancel"); shot("voice_cancel"); ok("cancel par kuch save nahi", len(docs("cashflow")) == len(CFv) + 1, texts()[:12])
# v189: bol kar bill -> bhara hua Naya Bill, save khud dabane par hi
SLv = docs("sales"); CFb = docs("cashflow")
if vsay("bill mahesh chandi payal 50 gram 12000 upi plus cash"):
    shot("voice_bill_dono"); ok("UPI plus cash par kitna-kitna poocha", has("कैश कितना"), [x for x in texts() if "₹" in x or "कैश" in x][:8]) # v190
    vsay("7000 cash"); shot("voice_bill"); ok("bill ka readback (daam, wazan, grahak)", has("बिल खोलूं") and has("50 g") and has("mahesh") and has("₹12,000"), [x for x in texts() if "₹" in x or "बिल" in x][:8])
    vsay("haan"); time.sleep(3); shot("voice_bill_khula")
    ok("bhara hua Naya Bill khula", has("Bol kar bhara") and not crash(), texts()[:25]); ok("bolne se bill save nahi hua", len(docs("sales")) == len(SLv))
    tap("Save Bill", exact=False, wait=4)
    for w in ("Haan", "Save karo", "Bina HUID ke save karo"): tap(w, wait=2)
    time.sleep(2); shot("voice_bill_save"); ns = [x for k, x in docs("sales").items() if k not in SLv]
    ok("bola hua bill ₹12,000 ka save", len(ns) == 1 and abs(float(ns[0].get("grandTotal", 0)) - 12000) <= 1, [[x.get("invoiceNo"), x.get("grandTotal"), x.get("customerName")] for x in ns])
    nc = [x for k, x in docs("cashflow").items() if k not in CFb]; ok("₹7,000 Cash aur ₹5,000 UPI alag", sorted((x.get("mode"), round(float(x.get("amount", 0)))) for x in nc) == [("Cash", 7000), ("UPI", 5000)], [[x.get("type"), x.get("mode"), x.get("amount")] for x in nc])
    tap("Bill dekhein", wait=2)
else: tap("  ✕", wait=1)

# ---------- 10. Logout, galat password, sahi login
section("Logout / Login")
home(); tap("Menu", last=True, wait=1.2); tap("Logout", last=True, wait=1.5, scroll=3); tap("Logout", last=True, wait=3); shot("logout"); ok("logout", "Login karo" in texts(), texts()[:8])
if "Login karo" in texts():
    typ(0, "malik"); typ(1, "galat123"); hide(); tap("Login karo", wait=4); shot("galat_password"); ok("galat password ruka", has("galat"), texts()[:10])
    f = fields(); adb("shell", "input", "tap", *center(f[1])); [adb("shell", "input", "keyevent", "67") for _ in range(12)]; adb("shell", "input", "text", "test1234"); hide()
    tap("Login karo", wait=5); bhav(); shot("sahi_login"); ok("sahi password se andar", "Menu" in texts(), texts()[:10])

ok("poori jaanch me crash nahi", not crash())
print("\nGALAT:", bad); print("KUL FAIL", len(bad)); print(adb("logcat", "-d", "-b", "crash").decode()[-2500:])
sys.exit(1 if bad else 0)
