#!/usr/bin/env python3
"""v160: Repair "Dukaan me repair" + dukaan se laga sona (stock se ghate) + delivery bill. Saara data nakli."""
from uihelp import *
import uihelp
adb("root"); time.sleep(3); adb("wait-for-device")
print(sh("adb", "install", "-r", APK).decode()); adb("shell", "pm", "clear", PKG); adb("shell", "settings", "put", "global", "hide_error_dialogs", "1"); adb("logcat", "-b", "all", "-c"); time.sleep(30)
adb("shell", "input", "keyevent", "82"); tap("Wait"); tap("Close app"); adb("shell", "input", "keyevent", "3"); time.sleep(2)
start(); typ(0, "malik"); typ(1, "test1234"); hide(); typ(2, "test1234"); hide(); tap("Login banao", wait=6)
adb("shell", "am", "force-stop", PKG)

import datetime as dt
T0 = dt.datetime.now(dt.timezone.utc).replace(microsecond=0)
def ago(n): return (T0 - dt.timedelta(days=n)).strftime("%Y-%m-%dT%H:%M:%S.000Z")
NOW = ago(0)
def rep(i, inv, cid, cw, lab=0):
    return {"jobType": "Repair", "customerId": cid, "customerName": "", "orderDate": ago(2), "dueDate": ago(-3), "description": "Chain tanka", "category": "Repair", "status": "pending", "image": "",
            "advancePaid": 0, "payments": [], "invoiceNo": inv, "id": i,
            "repairMeta": {"metal": "Gold", "custOldWt": cw, "inWtKanta": False, "inWtAt": ago(2), "custOldPurity": 22, "estExtraGold": 0, "estRate": 12000, "estLabour": lab,
                           "merchantId": None, "shopGoldIssued": 0, "sourceStockId": None, "finishedWt": 0, "rawReturned": 0, "karigarLabour": 0, "karigarPaid": 0,
                           "allowedLoss": 0, "actualLoss": 0, "excessLoss": 0, "finalRate": 0, "finalCustLabour": 0, "finalBill": 0, "issuedDate": None, "auditDate": None}}
data = {"settings": {
  "gold_rates": {"key": "gold_rates", "value": {"rate24k": "130000", "rate22k": "119158", "rate18k": "97500", "rateSilver": "180000", "rateSilver925": "166500", "updatedAt": NOW}},
  "category_modes": {"key": "category_modes", "value": {"Fine": "bulk", "MIX": "bulk"}},
  "bill_print_format": {"key": "bill_print_format", "value": {"common": {"shopName": "Test Jewellers", "cityPin": "Pune - 411001"}}}},
 "customers": {"1": {"id": 1, "name": "DIPA TEST", "mobile": "9000000001"}, "2": {"id": 2, "name": "RAJU TEST", "mobile": "9000000002"}, "3": {"id": 3, "name": "SONU TEST", "mobile": "9000000003"}},
 "inventory": {"15": {"id": 15, "barcode": "LOOSE-FINE-24K", "category": "Fine", "name": "Fine", "metal": "Gold", "purity": "24K", "grossWt": 20.0, "stoneWt": 0, "netWt": 20.0, "fineWt": 20.0, "pieces": 1, "status": "stock", "addedDate": ago(20)}},
 "orders": {"101": rep(101, "ORD-INVR101", 1, 10.0), "102": rep(102, "ORD-INVR102", 2, 5.0, 200), "103": rep(103, "ORD-INVR103", 3, 4.0)}}
# v163: karigar se aaya Ready repair, majdoori khaali (ORD-INVR004 jaisa)
data["orders"]["103"].update({"status": "ready", "karigarName": "Ramesh"}); data["orders"]["103"]["repairMeta"].update({"finishedWt": 4.0})
docs("x"); c = sqlite3.connect("p.db")
for col, m in data.items():
    for i, j in m.items(): c.execute("insert or replace into docs values(?,?,?)", (col, i, json.dumps(j, ensure_ascii=False)))
c.commit(); c.execute("pragma wal_checkpoint(truncate)"); c.execute("pragma journal_mode=delete"); c.close()
own = adb("shell", "stat", "-c", "%u:%g", f"/data/data/{PKG}").decode().strip()
adb("shell", "rm", "-f", DB + "-wal", DB + "-shm"); adb("push", "p.db", DB); adb("shell", "chown", own, DB); adb("shell", "chmod", "660", DB); adb("shell", "restorecon", DB)
def near(a, b, e=0.0006): return a is not None and abs(float(a) - b) < e
def setf(i, v):
    b = fields()[i]; adb("shell", "input", "tap", str(b[2] - 20), center(b)[1]); time.sleep(.6); adb("shell", "input", "keyevent", "123"); [adb("shell", "input", "keyevent", "67") for _ in range(12)]; adb("shell", "input", "text", v); time.sleep(.4); hide()
def bhav():
    if "Aaj ka bhav Save" not in texts(): return
    tap("Kal wala hi", wait=2)
    if "Aaj ka bhav Save" in texts(): tap("Aaj ka bhav Save", wait=3)
def repairs():
    start(); bhav()
    for _ in range(3):
        if "Menu" in texts(): break
        adb("shell", "input", "keyevent", "4"); time.sleep(1.2)
    tap("Menu", last=True, wait=1.2); tap("Repair", last=True, wait=3, scroll=2)
def openRep(name):
    repairs(); ok("repair list me " + name, tap(name, exact=False, wait=2.5), texts()[:30])

def quickTexts(tag):
    start(); bhav()
    for _ in range(5):
        if "Menu" in texts(): break
        adb("shell", "input", "keyevent", "4"); time.sleep(1.2)
        if not front(): start()
    tap("Menu", last=True, wait=1.2); tap("Quick Book", last=True, wait=4, scroll=2)
    for _ in range(20):
        if not any("Khul raha hai" in x for x in texts()): break
        time.sleep(3)
    shot(tag); seen = set()
    for _ in range(8):
        seen |= set(texts()); adb("shell", "input", "swipe", "500", "1700", "500", "800", "400"); time.sleep(1)
    return " ".join(sorted(seen))
q0 = quickTexts("quick_pehle"); print("QUICK0", q0[:800]); print("QUICK0 khula", "Khul raha hai" not in q0)

# ---- 1. Pending par dono button, Dukaan me repair: 0.5 g fine (24K) laga, majdoori 300
openRep("DIPA TEST"); shot("pending_detail"); s = texts()
ok("Karigar ko do aur Dukaan me repair saath", "Karigar ko do" in s and "Dukaan me repair" in s, s[-20:])
tap("Dukaan me repair", wait=2.5, scroll=2); shot("shop_sheet"); ok("dukaan wala box khula", "Repair ho gaya (Ready)" in texts(), texts()[:20])
setf(0, "0.5"); time.sleep(1); shot("laga_bhara"); ok("stock list aayi", tap("LOOSE-FINE-24K", exact=False, wait=1.5), texts()[:30])
s = texts(); ok("tunch apne aap 100", "100" in s, s[:30])
f = fields(); print("FIELDS", len(f)); setf(len(f) - 2, "300"); setf(len(f) - 1, "Tanka%slagaya"); shot("shop_bhara")
tap("Repair ho gaya (Ready)", wait=4, scroll=2); shot("shop_save")
o = docs("orders")["101"]; m = o.get("repairMeta", {}); iv = docs("inventory")["15"]
ok("repair Ready, dukaan me", o.get("status") == "ready" and m.get("atShop") is True and o.get("karigarName") == "Dukaan", json.dumps([o.get("status"), m.get("atShop"), o.get("karigarName")]))
ok("laga sona likha", near(m.get("shopGoldIssued"), .5) and str(m.get("sourceStockId")) == "15" and near(m.get("shopLagaTunch"), 100) and near(m.get("finishedWt"), 10.545) and near(m.get("shopLabour"), 300) and m.get("shopRepairNote") == "Tanka lagaya" and m.get("issuedDate"), m)
ok("stock se 0.5 g ghata", near(iv["netWt"], 19.5) and near(iv["grossWt"], 19.5) and iv["status"] == "stock", iv)
ok("koi bill / cashbook nahi bana", not docs("sales") and not docs("cashflow") and not docs("purchases"))

# ---- 2. Delivery: aata / laga / majdoori dikhe, bill = 0.545 g x 12000 + 300 = 6840
openRep("DIPA TEST"); shot("ready_detail"); s = " ".join(texts()); ok("detail me dukaan ka laga", "Dukaan se laga" in s and "0.500 g @ 100%" in s, s[:500])
tap("Bill karo", wait=2.5, scroll=2); shot("bill_sheet"); s = " ".join(texts())
ok("bill me aata wajan aur laga", "Aate waqt wajan (grahak ka)" in s and "Dukaan se laga sona" in s and "0.545 g" in s, s[:600])
ok("bill ka total 6,840", "6,840" in s, s[:600])
f = fields(); print("BILL FIELDS", len(f)); setf(2, "10.5"); shot("bill_bhara"); s = " ".join(texts()); ok("dete waqt wajan ka milan", "Wazan theek hai" in s, s[:700])
tap("Bill karo aur grahak ko do", wait=4, scroll=2); shot("bill_save")
for w in ("Haan, agle din", "Bina wazan deliver"): tap(w, wait=2.5)
o = docs("orders")["101"]; m = o.get("repairMeta", {}); sl = list(docs("sales").values())
ok("repair delivered", o.get("status") == "delivered" and near(m.get("outWt"), 10.5) and near(m.get("finalBill"), 6840, .5), json.dumps([o.get("status"), m.get("outWt"), m.get("finalBill")]))
ok("repair bill bana", len(sl) == 1 and near(sl[0].get("grandTotal"), 6840, .5) and sl[0].get("jobType") == "Repair", sl)
ok("stock dobara nahi ghata", near(docs("inventory")["15"]["netWt"], 19.5))

# ---- 3. Dusra: dukaan me bina laga, phir delivery par 0.2 g laga: 0.218 x 12000 + 200 = 2816
openRep("RAJU TEST"); tap("Dukaan me repair", wait=2.5, scroll=2); f = fields(); setf(len(f) - 2, "200"); tap("Repair ho gaya (Ready)", wait=4, scroll=2)
o = docs("orders")["102"]; ok("bina laga Ready", o.get("status") == "ready" and near(o["repairMeta"].get("shopGoldIssued"), 0) and near(o["repairMeta"].get("finishedWt"), 5), o.get("repairMeta"))
openRep("RAJU TEST"); tap("Bill karo", wait=2.5, scroll=2); shot("bill2_sheet")
setf(0, "0.2"); time.sleep(1); tap("LOOSE-FINE-24K", exact=False, wait=1.5); shot("bill2_laga"); s = " ".join(texts()); ok("delivery par laga ka total 2,816", "2,816" in s, s[:700])
f = fields(); setf(4, "5.2"); tap("Bill karo aur grahak ko do", wait=4, scroll=2); shot("bill2_save")
for w in ("Haan, agle din", "Bina wazan deliver"): tap(w, wait=2.5)
o = docs("orders")["102"]; m = o["repairMeta"]; iv = docs("inventory")["15"]
ok("delivery par laga likha", o.get("status") == "delivered" and near(m.get("shopGoldIssued"), .2) and near(m.get("finishedWt"), 5.218) and near(m.get("finalBill"), 2816, .5), m)
ok("stock se aur 0.2 g ghata", near(iv["netWt"], 19.3), iv)

# ---- 3b. v163: Kul bill ₹0 par paisa = bill nahi; zyada paisa = wapsi ka tarika chuno + poochho
def seeAll():
    seen = set(texts())
    for _ in range(3): adb("shell", "input", "swipe", "500", "1700", "500", "900", "400"); time.sleep(.8); seen |= set(texts())
    return " ".join(seen)
openRep("SONU TEST"); tap("Bill karo", wait=2.5, scroll=2); shot("bill3_sheet")
setf(3, "700"); tap("+ Jodo", wait=1); tap("Bill karo aur grahak ko do", wait=2.5, scroll=2); shot("bill3_zero"); s = seeAll()
ok("Kul bill 0 par bill ruka", "Kul bill ₹0 hai" in s and not [x for x in docs("sales").values() if str(x.get("orderId")) == "103"], s[:700])
adb("shell", "input", "keyevent", "4"); time.sleep(1.5) # sheet band, naye sire se (neeche kheenchne se sheet band hoti hai)
openRep("SONU TEST"); tap("Bill karo", wait=2.5, scroll=2)
setf(1, "500"); setf(3, "700"); tap("+ Jodo", wait=1); tap("Bill karo aur grahak ko do", wait=2.5, scroll=2); s = seeAll()
ok("wapsi ka tarika poocha", "wapas kaise diya" in s.lower() and "chuniye" in s and docs("orders")["103"].get("status") == "ready", s[:700])
tap("Khaate me jama", wait=1, scroll=2); tap("Bill karo aur grahak ko do", wait=2.5, scroll=2); shot("bill3_ask"); s = " ".join(texts())
ok("bill se pehle hisaab dikhaya", "Bill se pehle dekh lo" in s and "₹200" in s, s[:700])
tap("Haan, bill banao", wait=2.5)
for w in ("Bina wazan deliver", "Haan, agle din"): tap(w, wait=2.5)
time.sleep(2); o = docs("orders")["103"]; dp = list(docs("deposits").values()); cf = list(docs("cashflow").values())
ok("bill 500 bana, delivered", o.get("status") == "delivered" and near(o["repairMeta"].get("finalBill"), 500, .5), o.get("repairMeta"))
ok("zyada 200 khaate me jama", len(dp) == 1 and near(dp[0].get("amount"), 200, .5) and dp[0].get("mode") == "Order Advance" and str(dp[0].get("customerId")) == "3", dp)
ok("cashbook me wapsi nahi, sirf 700 aaya", not [x for x in cf if x.get("category") == "Repair Excess Refund"] and [x for x in cf if x.get("category") == "Repair Final Payment" and near(x.get("amount"), 700, .5)], cf)

# ---- 4. Quick Book: dukaan ka laga Metal Daybook me (Gaya), app khula rahe
s = quickTexts("quick_book"); print("QUICK", s[:1500])
ok("Quick Book pehle jaisa khula", ("Khul raha hai" in s) == ("Khul raha hai" in q0), [q0[:200], s[:200]])
if "Khul raha hai" not in s: ok("Quick Book me dukaan ka repair maal", "Dukaan (Karigar)" in s or "Repair Metal Issued" in s or "Repair Issue" in s, s[:1500])
ok("crash nahi", not crash()); print("GALAT:", bad); print("KUL FAIL", len(bad)); print(adb("logcat", "-d", "-b", "crash").decode()[-2500:]); sys.exit(1 if bad else 0)
