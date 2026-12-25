#!/usr/bin/env python3
"""v155: Naya Order me category / purity dropdown, nayi category, nayi purity, har item ki photo. Purana order (design photo wala) waise hi. Data nakli."""
from uihelp import *
import uihelp, base64
adb("root"); time.sleep(3); adb("wait-for-device")
print(sh("adb", "install", "-r", APK).decode()); adb("shell", "pm", "clear", PKG); adb("shell", "settings", "put", "global", "hide_error_dialogs", "1"); adb("logcat", "-b", "all", "-c"); time.sleep(30)
adb("shell", "input", "keyevent", "82"); tap("Wait"); tap("Close app"); adb("shell", "input", "keyevent", "3"); time.sleep(2)
start(); typ(0, "malik"); typ(1, "test1234"); hide(); typ(2, "test1234"); hide(); tap("Login banao", wait=6)
adb("shell", "am", "force-stop", PKG)
NOW = time.strftime("%Y-%m-%dT%H:%M:%S.000Z", time.gmtime()); TODAY = time.strftime("%Y-%m-%d", time.gmtime())
TH = "data:image/jpeg;base64,/9j/4AAQSkZJRgABAQAAAQABAAD/2wBDAA0JCgsKCA0LCgsODg0PEyAVExISEyccHhcgLikxMC4pLSwzOko+MzZGNywtQFdBRkxOUlNSMj5aYVpQYEpRUk//2wBDAQ4ODhMREyYVFSZPNS01T09PT09PT09PT09PT09PT09PT09PT09PT09PT09PT09PT09PT09PT09PT09PT09PT0//wAARCAA8ADwDASIAAhEBAxEB/8QAHwAAAQUBAQEBAQEAAAAAAAAAAAECAwQFBgcICQoL/8QAtRAAAgEDAwIEAwUFBAQAAAF9AQIDAAQRBRIhMUEGE1FhByJxFDKBkaEII0KxwRVS0fAkM2JyggkKFhcYGRolJicoKSo0NTY3ODk6Q0RFRkdISUpTVFVWV1hZWmNkZWZnaGlqc3R1dnd4eXqDhIWGh4iJipKTlJWWl5iZmqKjpKWmp6ipqrKztLW2t7i5usLDxMXGx8jJytLT1NXW19jZ2uHi4+Tl5ufo6erx8vP09fb3+Pn6/8QAHwEAAwEBAQEBAQEBAQAAAAAAAAECAwQFBgcICQoL/8QAtREAAgECBAQDBAcFBAQAAQJ3AAECAxEEBSExBhJBUQdhcRMiMoEIFEKRobHBCSMzUvAVYnLRChYkNOEl8RcYGRomJygpKjU2Nzg5OkNERUZHSElKU1RVVldYWVpjZGVmZ2hpanN0dXZ3eHl6goOEhYaHiImKkpOUlZaXmJmaoqOkpaanqKmqsrO0tba3uLm6wsPExcbHyMnK0tPU1dbX2Nna4uPk5ebn6Onq8vP09fb3+Pn6/9oADAMBAAIRAxEAPwDSooor5k9EKKyNT12G0doYF82ZeCc/Kp/qfb9axZNf1F3LLMsYP8KoMD88mto0JyVxXOxorlLbxHeRHE6pOucnI2n8xx+ldFYX8F/EZICflOGVuCv1qZ0pQ3BO5ZooorMYVkeIdRa0t1hgfbNL1I6qv9D/APXrXrjvEUjPrEqschAqr7DGf5k1tQipT1EyzoejLdJ9quxmE5CID97tk46D/P16WKGKFSsMaRqTnCKAM0QxLDBHChJWNQoz1wBin1NSo5sErFW7020vA3nQrvP8ajDdMdf8a5WVLrRNSGxxuAyp7OvuPw/z1rtKw/FcSm0gmJO5ZNo9MEZ/oKuhN83K9mDRsW86XNuk0RyjjI9vb61JWR4YkZ9LKschJCq+wwD/ADJrXrKceWTQ0Fcp4ntzFqAnAO2Zc5J7jg/pj866uq2oWUd/amCQledysP4T6+9VSnySuJq4mmXQvLCKbdufGH6Z3Dr0/P8AGrVcWkt7ol66YAbHKnlXHY/5/wAa2IvE1uVPnW8qNnohDDH6Vc6Er3jqgTNyub8U3QZ4rRGzt+dxx17fjjP5ii78SswZbOHZno78np6eufc1X0fSn1CX7TdFvIzkknmQ9+fT1P8AkXTp+z9+Ym76I2vD9ubfSoywIaUmQgn16foBWlRRXNKXM2ygooopARzwQ3MRjnjWRD2YdPp6GsyTw5YO5ZTNGD/CrDA/ME1r0VUZyjswsZttodhbnJiMrA5BlOf06fpWlRRSlJy3YBRRRSA//9k="
data = {"settings": {
  "gold_rates": {"key": "gold_rates", "value": {"rate24k": "130000", "rate22k": "119158", "rate18k": "97500", "rateSilver": "180000", "rateSilver925": "166500", "updatedAt": NOW, "customPurities": [{"name": "99.5", "pct": 99.5}]}},
  "order_custom_cats": {"id": "order_custom_cats", "key": "order_custom_cats", "value": {"Gold": ["Kada"], "Silver": []}},
  "bill_print_format": {"key": "bill_print_format", "value": {"common": {"shopName": "Test Jewellers", "cityPin": "Pune - 411001"}}}},
 "customers": {"501": {"id": "501", "name": "Ramesh Test", "mobile": "9876500001"}},
 "orders": {"900": {"id": "900", "jobType": "Order", "metal": "Gold", "customerId": "501", "orderDate": TODAY + "T00:00:00.000Z", "dueDate": TODAY + "T00:00:00.000Z",
   "invoiceNo": "ORD-INV900", "status": "pending", "category": "Ring", "description": "Purana design", "purity": "22K", "grossWt": 5, "netWt": 5, "stoneWt": 0,
   "orderItems": [{"id": "oi_old", "category": "Ring", "description": "Purana design", "purity": "22K", "metal": "Gold", "grossWt": 5, "stoneWt": 0, "netWt": 5, "rate": 11916, "makingType": "pct", "makingVal": 12, "makingTotal": 7149.6, "baseTotal": 66729.6, "fromStock": False}],
   "oldGoldItems": [], "payments": [{"date": NOW, "amount": 10000, "mode": "Cash"}], "advancePaid": 10000, "estAmount": 66730, "grandTotal": 66730, "designPhoto": "", "designPhotoRef": False, "designThumb": TH}}}
docs("x"); c = sqlite3.connect("p.db")
for col, m in data.items():
    for i, j in m.items(): c.execute("insert or replace into docs values(?,?,?)", (col, i, json.dumps(j, ensure_ascii=False)))
c.commit(); c.execute("pragma wal_checkpoint(truncate)"); c.execute("pragma journal_mode=delete"); c.close()
own = adb("shell", "stat", "-c", "%u:%g", f"/data/data/{PKG}").decode().strip()
adb("shell", "rm", "-f", DB + "-wal", DB + "-shm"); adb("push", "p.db", DB); adb("shell", "chown", own, DB); adb("shell", "chmod", "660", DB); adb("shell", "restorecon", DB)
old = docs("orders")["900"]
# gallery ke liye ek photo phone me
open("ring.jpg", "wb").write(base64.b64decode("/9j/4AAQSkZJRgABAQAAAQABAAD/2wBDAA0JCgsKCA0LCgsODg0PEyAVExISEyccHhcgLikxMC4pLSwzOko+MzZGNywtQFdBRkxOUlNSMj5aYVpQYEpRUk//2wBDAQ4ODhMREyYVFSZPNS01T09PT09PT09PT09PT09PT09PT09PT09PT09PT09PT09PT09PT09PT09PT09PT09PT0//wAARCAA8ADwDASIAAhEBAxEB/8QAHwAAAQUBAQEBAQEAAAAAAAAAAAECAwQFBgcICQoL/8QAtRAAAgEDAwIEAwUFBAQAAAF9AQIDAAQRBRIhMUEGE1FhByJxFDKBkaEII0KxwRVS0fAkM2JyggkKFhcYGRolJicoKSo0NTY3ODk6Q0RFRkdISUpTVFVWV1hZWmNkZWZnaGlqc3R1dnd4eXqDhIWGh4iJipKTlJWWl5iZmqKjpKWmp6ipqrKztLW2t7i5usLDxMXGx8jJytLT1NXW19jZ2uHi4+Tl5ufo6erx8vP09fb3+Pn6/8QAHwEAAwEBAQEBAQEBAQAAAAAAAAECAwQFBgcICQoL/8QAtREAAgECBAQDBAcFBAQAAQJ3AAECAxEEBSExBhJBUQdhcRMiMoEIFEKRobHBCSMzUvAVYnLRChYkNOEl8RcYGRomJygpKjU2Nzg5OkNERUZHSElKU1RVVldYWVpjZGVmZ2hpanN0dXZ3eHl6goOEhYaHiImKkpOUlZaXmJmaoqOkpaanqKmqsrO0tba3uLm6wsPExcbHyMnK0tPU1dbX2Nna4uPk5ebn6Onq8vP09fb3+Pn6/9oADAMBAAIRAxEAPwDSooor5k9EKKyNT12G0doYF82ZeCc/Kp/qfb9axZNf1F3LLMsYP8KoMD88mto0JyVxXOxorlLbxHeRHE6pOucnI2n8xx+ldFYX8F/EZICflOGVuCv1qZ0pQ3BO5ZooorMYVkeIdRa0t1hgfbNL1I6qv9D/APXrXrjvEUjPrEqschAqr7DGf5k1tQipT1EyzoejLdJ9quxmE5CID97tk46D/P16WKGKFSsMaRqTnCKAM0QxLDBHChJWNQoz1wBin1NSo5sErFW7020vA3nQrvP8ajDdMdf8a5WVLrRNSGxxuAyp7OvuPw/z1rtKw/FcSm0gmJO5ZNo9MEZ/oKuhN83K9mDRsW86XNuk0RyjjI9vb61JWR4YkZ9LKschJCq+wwD/ADJrXrKceWTQ0Fcp4ntzFqAnAO2Zc5J7jg/pj866uq2oWUd/amCQledysP4T6+9VSnySuJq4mmXQvLCKbdufGH6Z3Dr0/P8AGrVcWkt7ol66YAbHKnlXHY/5/wAa2IvE1uVPnW8qNnohDDH6Vc6Er3jqgTNyub8U3QZ4rRGzt+dxx17fjjP5ii78SswZbOHZno78np6eufc1X0fSn1CX7TdFvIzkknmQ9+fT1P8AkXTp+z9+Ym76I2vD9ubfSoywIaUmQgn16foBWlRRXNKXM2ygooopARzwQ3MRjnjWRD2YdPp6GsyTw5YO5ZTNGD/CrDA/ME1r0VUZyjswsZttodhbnJiMrA5BlOf06fpWlRRSlJy3YBRRRSA//9k="))
import shutil; shutil.copy(os.path.join(os.path.dirname(os.path.abspath(__file__)), "logo.jpg"), "ring.jpg")
adb("push", "ring.jpg", "/sdcard/Pictures/ring.jpg")
adb("shell", "am", "broadcast", "-a", "android.intent.action.MEDIA_SCANNER_SCAN_FILE", "-d", "file:///sdcard/Pictures/ring.jpg"); time.sleep(3)
start()
def val(k): return docs("settings").get(k, {}).get("value")
def home():
    for _ in range(5):
        if not front(): start()
        if "Aaj ka bhav Save" in texts(): tap("Kal wala hi", wait=2)
        if "Menu" in texts(): break
        adb("shell", "input", "keyevent", "4"); time.sleep(1.2)
def dim(f): # JPEG [chaudai, unchai]
    d = open(f, "rb").read(); i = 2
    while i < len(d):
        m = d[i + 1]; L = d[i + 2] * 256 + d[i + 3]
        if 0xC0 <= m <= 0xC2: return [d[i + 7] * 256 + d[i + 8], d[i + 5] * 256 + d[i + 6]]
        i += 2 + L
def up(): adb("shell", "input", "swipe", "540", "1800", "540", "900", "300"); time.sleep(1)
def below(label):
    N = nodes(); y = [b[3] for t, _, b in N if t == label]
    if not y: return []
    return sorted([b for _, c, b in N if c.endswith("EditText") and b[1] > y[0]], key=lambda b: (b[1], b[0]))
def menu_tap(label, anchor):
    for _ in range(4):
        if tap(label, wait=1.5): return True
        a = [b for t, _, b in nodes() if t == anchor]
        if not a: return False
        x, y = center(a[0]); adb("shell", "input", "swipe", x, y, x, str(max(200, int(y) - 500)), "400"); time.sleep(1)
    return False
def put(b, v): adb("shell", "input", "tap", *center(b)); time.sleep(.6); adb("shell", "input", "text", v); time.sleep(.4); hide()

home(); tap("Order", last=True, wait=3); shot("order_list"); ok("order list khuli", "Ramesh Test" in texts(), texts()[-20:])
tap("Naya Order", wait=3); shot("naya_order")
for _ in range(3):
    if "Item" in texts() and "Purity" in texts(): break
    up()
shot("item_form"); s = texts()
ok("category dropdown (patti nahi)", "Ring" in s and "Chain" not in s and "Bangle" not in s, s[-30:]); ok("purity dropdown", "22K" in s and "24K" not in s and "18K" not in s, s[-30:])
tap("Ring", wait=1.5); shot("category_menu"); s = texts(); ok("menu me list + apni", all(x in s for x in ("Chain", "Mangalsutra", "Kada")), s[-25:])
ok("menu me Nayi category", menu_tap("+ Nayi category", "Pendant")); f = fields() or [[0, 0, 0, 0]]; put(f[-1], "nath"); shot("nayi_category"); tap("Save", wait=2.5)
v = val("order_custom_cats") or {}; ok("nayi category bachi (website wali key)", "Nath" in v.get("Gold", []) and "Kada" in v.get("Gold", []), v); ok("Nath chuni", "Nath" in texts(), texts()[-25:])
tap("22K", wait=1.5); shot("purity_menu"); s = texts(); ok("purity menu", all(x in s for x in ("24K", "18K", "99.5")), s[-25:])
ok("menu me Nayi purity", menu_tap("+ Nayi purity", "18K")); f = fields() or [[0, 0, 0, 0]] * 2; put(f[-2], "21K"); shot("nayi_purity"); s = texts(); ok("21K ka % apne aap", "87.5" in s, s[-15:]); tap("Save", wait=2.5)
cp = {x["name"]: x for x in (val("gold_rates") or {}).get("customPurities", [])}; ok("21K purity bani (stock wali list)", cp.get("21K", {}).get("pct") == 87.5 and "99.5" in cp, cp); ok("21K chuni", "21K" in texts(), texts()[-25:])
# photo (Gallery)
for _ in range(3):
    if "🖼 Gallery" in texts(): break
    up()
photo = False
if tap("🖼 Gallery", wait=4):
    shot("gallery")
    N = nodes(); im = [b for t, c, b in N if ("Photo" in t or "ring" in t.lower() or c.endswith("ImageView")) and b[1] > 300 and (b[2] - b[0]) > 150]
    if im: adb("shell", "input", "tap", *center(im[0])); time.sleep(4)
    for _ in range(2):
        if not front() or "Is item ki photo" not in texts(): adb("shell", "input", "keyevent", "4"); time.sleep(2)
    shot("photo_lagi"); photo = "Hatao" in texts(); print("JAANKARI photo lagi:", photo)
# item bharo
for _ in range(3):
    if "Gross (g)" in texts(): break
    adb("shell", "input", "swipe", "540", "900", "540", "1700", "300"); time.sleep(1)
N = nodes(); y = [b[3] for t, _, b in N if t == "Item"]; e = sorted([b for _, c, b in N if c.endswith("EditText") and y and b[1] > y[0]], key=lambda b: (b[1], b[0]))
ok("design / size / gross khaane mile", len(e) >= 3, len(e))
if len(e) >= 3: put(e[0], "Bridal%snath"); g = [b for t, _, b in nodes() if t == "Gross (g)"]
gb = sorted([b for _, c, b in nodes() if c.endswith("EditText") and g and b[1] > g[0][3]], key=lambda b: (b[1], b[0]))
if gb: put(gb[0], "4.5")
tap("+ Item jodo", wait=2, scroll=2); shot("item_juda"); s = texts(); ok("item list me", any("Nath" in x and "Bridal" in x for x in s), s[-30:])
# grahak: purana chuno
adb("shell", "input", "swipe", "540", "700", "540", "2000", "200"); adb("shell", "input", "swipe", "540", "700", "540", "2000", "200"); time.sleep(1)
f = fields(); put(f[0], "Ram"); tap("Ramesh Test", wait=1.5); shot("grahak")
tap("Order save karo", wait=4, scroll=6); shot("save"); tap("Abhi nahi", wait=2); shot("save_ke_baad")
o = [x for k, x in docs("orders").items() if k != "900"]; ok("order bana", len(o) == 1, len(o))
if o:
    o = o[0]; it = o["orderItems"][0]; print("ITEM", {k: (v if k != "photoThumb" else len(v)) for k, v in it.items()})
    ok("category + purity sahi", it["category"] == "Nath" and it["purity"] == "21K" and abs(it["rate"] - round(130000 * .875 / 10)) < 1.01, [it["category"], it["purity"], it["rate"]])
    if photo:
        ph = docs("photos"); pid = it.get("photoId", "")
        ok("item ki photo photos me", pid.startswith("order_item_" + str(o["id"]) + "-") and pid in ph and ph[pid]["data"].startswith("data:image") and it.get("photoThumb", "").startswith("data:image"), [pid, list(ph)])
        ok("pehle item ki photo order ki design bhi", o.get("designPhotoRef") is True and o.get("designThumb", "").startswith("data:image") and ("order_design_" + str(o["id"])) in ph, [o.get("designPhotoRef"), list(ph)])
        # v160: photo ke neeche detail ki patti
        for nm, k in (("patti_item", pid), ("patti_design", "order_design_" + str(o["id"]))):
            open(f"{OUT}/{nm}.jpg", "wb").write(base64.b64decode(ph[k]["data"].split(",")[1])); a = dim(f"{OUT}/{nm}.jpg"); b0 = dim("ring.jpg")
            ok(nm + " ke neeche patti", a[1] * b0[0] > b0[1] * a[0] * 1.08, [a, b0])
    else: print("JAANKARI: gallery se photo nahi chuni ja saki emulator me, photo wali jaanch nahi hui")
ok("PURANA ORDER BILKUL WAHI", docs("orders")["900"] == old)
home(); tap("Order", last=True, wait=3); shot("list_ke_baad"); tap("Ramesh Test", last=False, wait=3); shot("detail"); s = texts(); up(); shot("detail_neeche"); s += texts(); print("DETAIL", s)
home(); tap("Order", last=True, wait=3); m = [t for t in texts() if "900" in t]
if m and tap(m[-1], last=True, wait=3):
    s = texts(); shot("purana_detail"); before = docs("orders")["900"]
    if tap("🖼 Gallery", wait=4):
        im = [b for t, c, b in nodes() if ("Photo" in t or "ring" in t.lower() or c.endswith("ImageView")) and b[1] > 300 and (b[2] - b[0]) > 150]
        if im: adb("shell", "input", "tap", *center(im[0])); time.sleep(5)
        d = docs("photos").get("order_design_900"); ok("order kholkar lagayi photo bachi", bool(d))
        if d: open(f"{OUT}/patti_detail.jpg", "wb").write(base64.b64decode(d["data"].split(",")[1])); ok("us par bhi patti", dim(f"{OUT}/patti_detail.jpg")[1] * dim("ring.jpg")[0] > dim("ring.jpg")[1] * dim(f"{OUT}/patti_detail.jpg")[0] * 1.08)
    up(); s += texts(); shot("purana_paisa"); print("PAISA", s)
    ok("advance ek hi baar", any(t.startswith("Advance (") for t in s) and "Advance mila" not in s and "Andaaz raqam" not in s, s[-30:]); ok("baaki sahi", any("56,730" in t for t in s))
else: print("JAANKARI: purana order nahi khula", texts()[-30:])
ok("crash nahi", not crash()); print("GALAT:", bad); print("KUL FAIL", len(bad)); print(adb("logcat", "-d", "-b", "crash").decode()[-2500:]); sys.exit(1 if bad else 0)
