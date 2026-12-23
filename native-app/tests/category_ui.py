#!/usr/bin/env python3
"""Offline app v148: Naya item ka category dropdown, ⚙ Category set karo, purity, type ka lock. Purana maal na badle. Data nakli."""
from uihelp import *
import uihelp
adb("root"); time.sleep(3); adb("wait-for-device")
print(sh("adb", "install", "-r", APK).decode()); adb("shell", "pm", "clear", PKG); adb("shell", "settings", "put", "global", "hide_error_dialogs", "1"); adb("logcat", "-b", "all", "-c"); time.sleep(30)
adb("shell", "input", "keyevent", "82"); tap("Wait"); tap("Close app"); adb("shell", "input", "keyevent", "3"); time.sleep(2)
start(); typ(0, "malik"); typ(1, "test1234"); hide(); typ(2, "test1234"); hide(); tap("Login banao", wait=6)
adb("shell", "am", "force-stop", PKG)
NOW = time.strftime("%Y-%m-%dT%H:%M:%S.000Z", time.gmtime())
def it(i, bc, cat, m, p, g, f, pcs=1): return {"id": i, "barcode": bc, "category": cat, "name": cat, "metal": m, "purity": p, "grossWt": g, "stoneWt": 0, "netWt": g, "fineWt": f, "pieces": pcs, "status": "stock", "addedDate": NOW}
data = {"settings": {
  "gold_rates": {"key": "gold_rates", "value": {"rate24k": "130000", "rate22k": "119158", "rate18k": "97500", "rateSilver": "180000", "rateSilver925": "166500", "updatedAt": NOW, "customPurities": [{"name": "14K", "pct": 58.5}, {"name": "21K", "pct": 87.5}]}},
  "category_modes": {"key": "category_modes", "value": {"Fine": "bulk", "MIX": "bulk", "Mani": "bulk"}},
  "gold_categories": {"key": "gold_categories", "value": ["Ring", "Chain", "Bangle", "Necklace", "Earring", "Pendant", "Mangalsutra", "Fine", "Mani"]},
  "bill_print_format": {"key": "bill_print_format", "value": {"common": {"shopName": "Test Jewellers", "cityPin": "Pune - 411001"}}}},
 "inventory": {"11": it(11, "RIN001", "Ring", "Gold", "22K", 5.0, 4.583), "12": it(12, "RIN002", "Ring", "Gold", "58.5%", 4.0, 2.34), "13": it(13, "LOOSE-MANI-GENERALLOOSE-22K", "Mani", "Gold", "22K", 20.0, 18.332, 90),
   "14": it(14, "MIX-1", "MIX", "Gold", "22K", 30.0, 27.498, 10)}}
docs("x"); c = sqlite3.connect("p.db")
for col, m in data.items():
    for i, j in m.items(): c.execute("insert or replace into docs values(?,?,?)", (col, i, json.dumps(j, ensure_ascii=False)))
c.commit(); c.execute("pragma wal_checkpoint(truncate)"); c.execute("pragma journal_mode=delete"); c.close()
own = adb("shell", "stat", "-c", "%u:%g", f"/data/data/{PKG}").decode().strip()
adb("shell", "rm", "-f", DB + "-wal", DB + "-shm"); adb("push", "p.db", DB); adb("shell", "chown", own, DB); adb("shell", "chmod", "660", DB); adb("shell", "restorecon", DB)
old = {k: v for k, v in docs("inventory").items()}
start()
def val(k): return docs("settings").get(k, {}).get("value")
def stock():
    for _ in range(5):
        if not front(): start()
        if "Aaj ka bhav Save" in texts(): tap("Kal wala hi", wait=2) # backup test ghadi aage karta hai
        if "Menu" in texts(): break
        adb("shell", "input", "keyevent", "4"); time.sleep(1.2)
    tap("Menu", last=True, wait=1.2); tap("Inventory Stock", last=True, wait=3, scroll=2)
def naya():
    if "Stock me naya item" not in texts(): tap("+ Naya item", wait=2.5)
def up(): adb("shell", "input", "swipe", "540", "1800", "540", "900", "300"); time.sleep(1)
def hint(h, v):
    f = fields(); k = {"0.000": 0 if len(f) == 2 else 1}.get(h, 0); m = f[k:k + 1] # hint uiautomator me nahi dikhta: khaana ginti se
    if not m: print("HINT NAHI", h, texts()[-30:]); return False
    adb("shell", "input", "tap", *center(m[0])); time.sleep(.7); adb("shell", "input", "text", v); time.sleep(.5); hide(); return True

stock(); naya(); shot("naya_item"); s = texts(); ok("dropdown aur ⚙", "Category chuno" in s and "⚙ Category set karo" in s and "Chain" not in s, s[-25:]); ok("default purity 20K ke saath", all(x in s for x in ("24K", "22K", "20K", "18K")), s[-25:])
tap("Category chuno", wait=2); shot("category_list"); s = texts(); ok("list khuli", "Zyada use" in s and "Ring" in s and "Mani" in s, s[-30:])
hint("Category dhoondho", "ch"); shot("category_khoj"); s = texts(); ok("khoj", "Chain" in s and "Bangle" not in s, s[-12:]); tap("Chain", wait=2); s = texts(); ok("Chain chuni, sawaal nahi", "Chain" in s and "Stock kaisa" not in s and "Loose / Bulk" not in s, s[-25:])

# nayi category (alag tag, sirf 20K + 18K)
tap("⚙ Category set karo", wait=2); shot("category_set"); s = texts(); ok("set page", "Nayi category banao" in s and "Ring" in s, s[-30:])
tap("Nayi category banao", wait=1.5); hint("Jaise Bichhiya", "nath"); shot("nayi_category")
tap("Category save karo", wait=1.5, scroll=2); ok("type puchha", any("kaise bikta hai" in x for x in texts()) and "Nath" not in (val("gold_categories") or []))
tap("Har piece ka alag tag", exact=False, wait=1)
ok("nayi me sirf default purity chuni", "✓ 20K" in texts() and "✓ 21K (87.5%)" not in texts())
for p in ("✓ 24K", "✓ 22K"): tap(p, wait=.8)
shot("nayi_category_bhari"); tap("Category save karo", wait=2.5, scroll=2); shot("wapas_form")
ok("category bani", "Nath" in val("gold_categories") and val("category_modes").get("Nath") == "individual" and val("category_types").get("Nath") == "tag", [val("category_modes"), val("category_types")]); print("PUR", val("category_purity"))
s = texts(); ok("wahi chuni aur sirf uski purity", "Nath" in s and "20K" in s and "24K" not in s, s[-20:])
tap("20K", wait=.8); hint("0.000", "3.5"); tap("Stock me jodo", wait=2, scroll=1); shot("pehla_item_pooch"); ok("pehle item par poochha", "Haan, jodo" in texts(), texts()[-12:]); n0 = len(docs("inventory"))
ok("poochne tak kuch nahi juda", n0 == 4, n0); tap("Haan, jodo", wait=3); shot("juda"); tap("Baad me", wait=2)
n = [x for x in docs("inventory").values() if x["category"] == "Nath"]; ok("item sahi", len(n) == 1 and n[0]["purity"] == "83.3%" and abs(n[0]["fineWt"] - 3.5 * .833) < 1e-6 and n[0]["barcode"].startswith("NAT"), n)

# sirf wazan wali
stock(); naya(); tap("⚙ Category set karo", wait=2); tap("Nayi category banao", wait=1.5); hint("Jaise Bichhiya", "moti"); tap("Sirf wazan", wait=1); tap("Category save karo", wait=2.5, scroll=2); shot("sirf_wazan"); s = texts(); ok("piece ka khaana nahi", "Moti" in s and "Piece" not in s, s[-20:])
for k, w in enumerate(("10", "2.5")):
    if k: naya(); tap("Category chuno", wait=2); tap("Moti", wait=1.5)
    hint("0.000", w); tap("Stock me jodo", wait=2, scroll=1)
    if k == 0: tap("Haan, jodo", wait=3)
    else: ok("doosri baar nahi poochha", "Haan, jodo" not in texts())
    time.sleep(1.5)
n = [x for x in docs("inventory").values() if x["category"] == "Moti"]; ok("ek hi item me 12.5 g", len(n) == 1 and n[0]["grossWt"] == 12.5 and n[0]["pieces"] == 1, n)

# lock, purity
stock(); naya(); tap("⚙ Category set karo", wait=2); tap("Ring", wait=1.5); shot("lock"); tap("Sirf wazan", wait=1); s = texts(); ok("lock par hatao nahi", "Category hatao" not in s); ok("Ring par lock", any("chadh chuka hai" in x for x in s), s[-15:]); up(); shot("lock_neeche"); tap("Category save karo", wait=2, scroll=1); ok("Ring ka mode wahi", val("category_modes").get("Ring", "individual") == "individual", val("category_modes"))
def hatao(p):
    for _ in range(6):
        N = nodes(); a = [b for t, _, b in N if t.startswith(p + " ")]; h = [b for t, _, b in N if t in ("Hatao", "Dikhao")]
        if a and h:
            y = (a[-1][1] + a[-1][3]) // 2; z = min(h, key=lambda b: abs((b[1] + b[3]) // 2 - y))
            if abs((z[1] + z[3]) // 2 - y) < 60 and y < 2200: adb("shell", "input", "tap", *center(z)); time.sleep(3); return True
        up()
    return False
ok("21K hatao dabaya", hatao("21K")); ok("14K hatao dabaya", hatao("14K")); shot("purity"); cp = {x["name"]: x for x in val("gold_rates")["customPurities"]}
ok("21K gayi, 14K sirf chhupi, 20K hai", "21K" not in cp and cp.get("14K", {}).get("hidden") is True and cp.get("20K", {}).get("pct") == 83.3, cp)
new = docs("inventory"); ok("PURANA MAAL BILKUL WAHI", all(new[k] == v for k, v in old.items()), [new.get(k) for k in old])

# Purchase, Settings khule; Tag banao / Item badlo ka haal (jaankari)
stock(); tap("Category", wait=2, scroll=0); shot("stock_se_category"); adb("shell", "input", "keyevent", "4"); time.sleep(1)
stock(); hint("Barcode, HUID ya naam...", "MIX-1"); tap("MIX", exact=False, last=True, wait=2.5); shot("mix_item")
if tap("🏷 Is maal me se tag banao", wait=2.5):
    f = fields(); typ(len(f) - 1, "2.5"); hide(); tap("GENERATE STOCK", wait=5, scroll=2); shot("tag_banao"); print("JAANKARI tag banao:", [x for x in texts() if "nahi" in x or "JSON" in x or "ban gaye" in x])
stock(); hint("Barcode, HUID ya naam...", "RIN001"); tap("Ring", last=True, wait=2.5)
if tap("✏️ Item badlo", wait=2.5): tap("Update Item", wait=4, scroll=2); shot("item_badlo"); print("JAANKARI item badlo:", [x for x in texts() if "nahi" in x or "JSON" in x])
ok("crash nahi", not crash()); print("GALAT:", bad); print("KUL FAIL", len(bad)); print(adb("logcat", "-d", "-b", "crash").decode()[-2500:]); sys.exit(1 if bad else 0)
