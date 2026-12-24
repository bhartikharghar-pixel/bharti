#!/usr/bin/env python3
"""Stock page v150: From / To, bill ke din Gaya, chaandi product view. Saara data nakli."""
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
  "bill_print_format": {"key": "bill_print_format", "value": {"common": {"shopName": "Test Jewellers", "cityPin": "Pune - 411001"}}}},
 "customers": {"1": {"id": 1, "name": "PURANA GRAHAK", "mobile": "9000000001"}},
 "inventory": {
  # 3 din pehle bika, bill aaj edit hua: soldDate aaj ki. Asli Gaya 3 din pehle
  "11": it(11, "RIN011", "Ring", "Gold", "22K", 5.0, 20, status="sold", soldDate=NOW),
  "12": it(12, "RIN012", "Ring", "Gold", "22K", 4.0, 20, status="sold", soldDate=NOW),
  "13": it(13, "RIN013", "Ring", "Gold", "22K", 3.0, 20), "14": it(14, "RIN014", "Ring", "Gold", "22K", 2.0, 1),
  "15": it(15, "LOOSE-MANI-22K", "Mani", "Gold", "22K", 18.0, 20, pieces=30),
  "16": it(16, "LOOSE-PAYAL-1", "Payal", "Silver", "Silver 92.5%", 100.0, 20, product="Payal", pieces=5)},
 "sales": {"s1": sale("s1", "101", 3, "PURANA GRAHAK", [li(11, "RIN011", "Ring", 5.0)]), "s2": sale("s2", "102", 0, "AAJ KA GRAHAK", [li(12, "RIN012", "Ring", 4.0)]),
  "s3": sale("s3", "103", 1, "KAL KA GRAHAK", [li(15, "LOOSE-MANI-22K", "Mani", 2.0, 3)]), "s4": sale("s4", "104", 1, "CHAANDI", [{**li(16, "LOOSE-PAYAL-1", "Payal", 20.0), "metal": "Silver", "purity": "Silver 92.5%"}])}}
docs("x"); c = sqlite3.connect("p.db")
for col, m in data.items():
    for i, j in m.items(): c.execute("insert or replace into docs values(?,?,?)", (col, i, json.dumps(j, ensure_ascii=False)))
c.commit(); c.execute("pragma wal_checkpoint(truncate)"); c.execute("pragma journal_mode=delete"); c.close()
own = adb("shell", "stat", "-c", "%u:%g", f"/data/data/{PKG}").decode().strip()
adb("shell", "rm", "-f", DB + "-wal", DB + "-shm"); adb("push", "p.db", DB); adb("shell", "chown", own, DB); adb("shell", "chmod", "660", DB); adb("shell", "restorecon", DB)
old = docs("inventory"); start()
tap("Menu", last=True, wait=1.2); tap("Inventory Stock", last=True, wait=4, scroll=2)
def row(cat):
    N = nodes(); a = [b for t, _, b in N if t == cat]
    if not a: return None
    y = a[-1][1]; return [t.strip() for t, _, b in N if a[-1][1] - 30 <= b[1] <= a[-1][3] + 30 and t != cat]
def has(cat, *v): r = row(cat) or []; return all(x in r for x in v), r
shot("aaj"); s = texts(); ok("From / To dikhe", any("From" in x for x in s) and any("To (" in x for x in s) and "7 din" in s, s[-30:])
g, r = has("Ring", "3", "+0", "−1", "= 2"); ok("Aaj: Ring me sirf aaj ka 1 gaya", g, r)
g, r = has("Mani", "30", "+0", "−0", "= 30"); ok("Aaj: Mani poore piece", g, r)
tap("Ring", last=True, wait=2.5); shot("ring_abhi"); s = texts(); ok("Abhi ki list", "Abhi 2" in s and any("RIN013" in x for x in s), s[-20:])
tap("Gaya 1", wait=1.5); shot("ring_gaya"); s = " ".join(texts()); ok("Gaya me aaj ka hi maal", "RIN012" in s and "RIN011" not in s and "AAJ KA GRAHAK" in s, s[-300:]); adb("shell", "input", "keyevent", "4"); time.sleep(1.5)
tap("Kal", wait=2.5); shot("kal"); g, r = has("Mani", "33", "−3", "= 30"); ok("Kal: Mani ke 3 piece gaye", g, r); g, r = has("Ring", "+1", "−0", "= 3"); ok("Kal: Ring aaya 1, gaya 0", g, r)
tap("7 din", wait=2.5); shot("7din"); g, r = has("Ring", "3", "+1", "−2", "= 2"); ok("7 din: Ring 3+1-2=2", g, r)
tap("Ring", last=True, wait=2.5); tap("Gaya 2", wait=1.5); shot("7din_gaya"); s = " ".join(texts()); ok("7 din ke Gaya me dono", "RIN011" in s and "RIN012" in s and "Bill 101" in s, s[-300:])
tap("RIN011", exact=False, wait=2); s = texts(); d3 = (T0 - dt.timedelta(days=3)); shot("bika_item"); ok("item par bill ki tareekh", "Bika / nikla" in s and any(x.startswith(str(d3.day) + " ") or x.startswith(f"{d3.day:02d} ") for x in s), s[-14:]); adb("shell", "input", "keyevent", "4"); time.sleep(1.5)
if "Menu" not in texts() and "Stock" not in texts(): adb("shell", "input", "keyevent", "4"); time.sleep(1.5)
# tareekh haath se
tap("To (kab tak)", wait=2); shot("tareekh"); ok("tareekh chunne ka dabba", "Theek" in texts(), texts()[-8:]); tap("Nahi", wait=1)
# chaandi product view
tap("Kal", wait=1.5)
for _ in range(3):
    if "Chaandi" in texts(): break
    b = [b for t, _, b in nodes() if t in ("Order", "Fine", "Kul", "Loose")]
    if b: adb("shell", "input", "swipe", "950", str(center(b[0])[1]), "150", str(center(b[0])[1]), "300"); time.sleep(1)
tap("Chaandi", wait=2.5); shot("chaandi_kal"); s = texts(); ok("Chaandi: kal ke 20 g bike", "120.000" in s and any("20.000" in x and "−" in x for x in s), s[-20:])
tap("Aaj", wait=2.5); shot("chaandi_aaj"); s = texts(); ok("Chaandi: aaj 0 bika", any("−0.000" in x for x in s) and "100.000" in s, s[-20:])
ok("PURANA DATA BILKUL WAHI", docs("inventory") == old); ok("crash nahi", not crash()); print("GALAT:", bad); print("KUL FAIL", len(bad)); print(adb("logcat", "-d", "-b", "crash").decode()[-2500:]); sys.exit(1 if bad else 0)
