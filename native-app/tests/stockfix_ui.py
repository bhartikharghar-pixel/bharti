#!/usr/bin/env python3
"""v153: offline app me Item badlo aur Is maal me se tag banao. Saara data nakli."""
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
def it(i, bc, cat, m, p, g, a, **k): return {"id": i, "barcode": bc, "category": cat, "name": cat, "metal": m, "purity": p, "grossWt": g, "stoneWt": 0, "netWt": g, "fineWt": round(g * .9166, 3), "pieces": 1, "status": "stock", "addedDate": ago(a), **k}
def sale(i, inv, d, cust, items): return {"id": i, "invoiceNo": inv, "date": ago(d), "customerId": "1", "customerName": cust, "status": "completed", "items": items, "grandTotal": 1000, "paidAmount": 1000, "pendingAmount": 0, "payments": []}
def li(i, bc, cat, w, q=1): return {"id": i, "barcode": bc, "category": cat, "purity": "22K", "metal": "Gold", "grossWt": w, "netWt": w, "sellQty": q, "total": 1000}
data = {"settings": {
  "gold_rates": {"key": "gold_rates", "value": {"rate24k": "130000", "rate22k": "119158", "rate18k": "97500", "rateSilver": "180000", "rateSilver925": "166500", "updatedAt": NOW}},
  "category_modes": {"key": "category_modes", "value": {"Fine": "bulk", "MIX": "bulk", "Mani": "bulk"}},
  "gold_categories": {"key": "gold_categories", "value": ["Ring", "Chain", "Mani", "Fine"]},
  "bill_print_format": {"key": "bill_print_format", "value": {"common": {"shopName": "Test Jewellers", "cityPin": "Pune - 411001"}}}},
 "inventory": {"13": it(13, "RIN013", "Ring", "Gold", "22K", 3.0, 20, docNo="DOC-77"), "15": it(15, "LOOSE-MANI-22K", "Mani", "Gold", "22K", 18.0, 20, pieces=30)}}
docs("x"); c = sqlite3.connect("p.db")
for col, m in data.items():
    for i, j in m.items(): c.execute("insert or replace into docs values(?,?,?)", (col, i, json.dumps(j, ensure_ascii=False)))
c.commit(); c.execute("pragma wal_checkpoint(truncate)"); c.execute("pragma journal_mode=delete"); c.close()
own = adb("shell", "stat", "-c", "%u:%g", f"/data/data/{PKG}").decode().strip()
adb("shell", "rm", "-f", DB + "-wal", DB + "-shm"); adb("push", "p.db", DB); adb("shell", "chown", own, DB); adb("shell", "chmod", "660", DB); adb("shell", "restorecon", DB)
old = docs("inventory"); start()
tap("Menu", last=True, wait=1.2); tap("Inventory Stock", last=True, wait=4, scroll=2)
def near(a, b): return abs(float(a) - b) < 0.0006
def setf(i, v):
    b = fields()[i]; adb("shell", "input", "tap", str(b[2] - 20), center(b)[1]); time.sleep(.6); adb("shell", "input", "keyevent", "123"); [adb("shell", "input", "keyevent", "67") for _ in range(12)]; adb("shell", "input", "text", v); time.sleep(.4); hide()
# --- Item badlo: tag wali ring
tap("Ring", last=True, wait=2.5); tap("RIN013", exact=False, wait=2); shot("item"); ok("Item badlo button", tap("Item badlo", exact=False, wait=2), texts()[:20])
shot("badlo"); s = texts(); ok("tag wali me loose category nahi", "Chain" in s and "Mani" not in s and "Mixed / Untagged" not in s, s)
tap("Chain", wait=1); print("FIELDS", len(fields())); setf(0, "NayaNaam"); setf(1, "AB12CD"); setf(2, "3.5"); setf(3, "0.5"); shot("badlo_bhara")
tap("Update Item", wait=3, scroll=2); shot("badlo_ke_baad"); d = docs("inventory"); r = d["13"]
ok("Item badla", r["category"] == "Chain" and r["name"] == "NayaNaam" and r["huid"] == "AB12CD" and near(r["grossWt"], 3.5) and near(r["stoneWt"], .5) and near(r["netWt"], 3) and near(r["fineWt"], 2.7498) and r["barcode"] == "RIN013", r)
ok("Mani ko kuch nahi hua", d["15"] == old["15"]); ok("sheet band hui", "Update Item" not in texts(), texts()[:15])
s = texts(); ok("khuli list taaza", "RIN013 • 22K • Ring" not in s, s[:15])
# --- Tag banao: Mani 18 g me se 2 ring
start(); mid = docs("inventory")
for _ in range(3):
    if any(t == "Mani" for t in texts()): break
    adb("shell", "input", "keyevent", "4"); time.sleep(1.5)
if "Mani" not in texts(): tap("Menu", last=True, wait=1.2); tap("Inventory Stock", last=True, wait=4, scroll=2)
tap("Mani", last=True, wait=2.5); tap("LOOSE-MANI", exact=False, wait=2); shot("mani"); ok("Tag banao button", tap("tag banao", exact=False, wait=2), texts()[:20])
s = texts(); ok("tag sirf tag wali category me", "Ring" in s and "Mani" not in s, s); tap("Ring", wait=1)
setf(0, "2"); ok("2 piece ke khaane", len(fields()) == 3, len(fields())); setf(1, "20"); tap("GENERATE STOCK", wait=2, scroll=2); shot("zyada"); ok("zyada wazan mana", docs("inventory") == mid and any("Exceeds" in x for x in texts()), texts()[-8:])
setf(1, "4.5"); setf(2, "3.25"); shot("tag_bhara"); tap("GENERATE STOCK", wait=3, scroll=2); shot("tag_bana"); s = texts(); ok("2 naye tag ka sandesh", any("2 naye tag" in x for x in s), s)
d = docs("inventory"); nw = [v for k, v in d.items() if k not in mid]; tg = sorted([v for v in nw if v["status"] == "stock"], key=lambda v: v["barcode"]); ex = [v for v in nw if v["status"] == "extracted"]; m = d["15"]
ok("naye tag", [(v["barcode"], float(v["grossWt"]), v["category"], v["purity"]) for v in tg] == [("RIN014", 4.5, "Ring", "22K"), ("RIN015", 3.25, "Ring", "22K")], tg)
ok("Mani me 10.25 g bacha", near(m["grossWt"], 10.25) and near(m["netWt"], 10.25) and near(m["fineWt"], 9.395) and m["pieces"] == 28 and m["status"] == "stock", m); ok("extracted record", len(ex) == 1 and near(ex[0]["grossWt"], 7.75), ex); ok("ring wahi", d["13"] == mid["13"])
tap("Tag print karo", wait=2.5); shot("tag_print"); ok("tag print ka page", any("RIN01" in x for x in texts()), texts()[:20]); adb("shell", "input", "keyevent", "4"); time.sleep(2); shot("stock_ab")
# --- v154 History: haath wali parchi Edit, phir tag wali parchi Cancel = pehle jaisa
start(); b4 = docs("inventory")
for _ in range(4):
    if "History" in texts() and "PCS" in texts() and "Close sheet" not in texts(): break
    adb("shell", "input", "keyevent", "4"); time.sleep(1.5)
if "History" not in texts(): start(); tap("Menu", last=True, wait=1.2); tap("Inventory Stock", last=True, wait=4, scroll=2)
tap("History", wait=2.5); shot("history"); s = texts(); ok("History khuli", "DOC-77" in s and any(x.startswith("EXT-") for x in s), s[:25])
tap("DOC-77", wait=1.5); ok("Edit button", tap("Edit", exact=False, wait=2)); shot("parchi_edit"); setf(0, "4"); tap("Save Changes", wait=3, scroll=2); d = docs("inventory"); ok("parchi edit hui", near(d["13"]["grossWt"], 4) and near(d["13"]["netWt"], 3.5) and near(d["13"]["fineWt"], 3.2081) and d["15"] == b4["15"], d["13"])
shot("edit_ke_baad"); tap(next((x for x in texts() if x.startswith("EXT-")), "?"), wait=1.5); shot("tag_parchi"); tap("Cancel", exact=False, wait=1.5); shot("poochho"); s = texts(); ok("tag wali parchi ka sawaal", any("wapas loose" in x for x in s), s[-6:])
tap("Haan", wait=3); shot("cancel_ke_baad"); d = docs("inventory"); m = d["15"]
ok("Mani wapas 18 g", near(m["grossWt"], 18) and near(m["netWt"], 18) and m["pieces"] == 30 and m["status"] == "stock", m); ok("dono tag radd", [v["status"] for v in d.values() if str(v.get("docNo", "")).startswith("EXT-")] == ["cancelled"] * 2 and not [v for v in d.values() if v["status"] == "extracted"]); ok("History me CANCELLED", "CANCELLED" in texts(), texts()[:20])
ok("crash nahi", not crash()); print("GALAT:", bad); print("KUL FAIL", len(bad)); print(adb("logcat", "-d", "-b", "crash").decode()[-2500:]); sys.exit(1 if bad else 0)
