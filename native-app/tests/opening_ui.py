#!/usr/bin/env python3
"""v152: offline app me dukaan ka shuruaati hisaab (Settings > Shuruaati hisaab). Saara data nakli."""
from uihelp import *
import uihelp
adb("root"); time.sleep(3); adb("wait-for-device")
print(sh("adb", "install", "-r", APK).decode()); adb("shell", "pm", "clear", PKG); adb("shell", "settings", "put", "global", "hide_error_dialogs", "1"); adb("logcat", "-b", "all", "-c"); time.sleep(30)
adb("shell", "input", "keyevent", "82"); tap("Wait"); tap("Close app"); adb("shell", "input", "keyevent", "3"); time.sleep(2)
start(); typ(0, "malik"); typ(1, "test1234"); hide(); typ(2, "test1234"); hide(); tap("Login banao", wait=6)
adb("shell", "am", "force-stop", PKG)

import datetime as dt
TODAY = adb("shell", "date", "+%F").decode().strip()
D0 = dt.date.fromisoformat(TODAY)
def day(n): return (D0 - dt.timedelta(days=n)).isoformat()
NOW = dt.datetime.now(dt.timezone.utc).replace(microsecond=0).strftime("%Y-%m-%dT%H:%M:%S.000Z")
snap = {"date": day(3), "openCash": 0, "openBank": 0, "todayCashIn": 1000, "todayBankIn": 0, "todayCashOut": 0, "todayBankOut": 0,
        "closingCash": 1000, "closingBank": 0, "closeGallaCash": 1000, "closeUchinaSum": 0, "openNet": 0, "openOld": 0, "openMix": 0,
        "closingNet": 0, "closingOld": 0, "closingMix": 0, "metalRule": 2, "diff": 0}
data = {"settings": {
  "gold_rates": {"key": "gold_rates", "value": {"rate24k": "130000", "rate22k": "119158", "rate18k": "97500", "rateSilver": "180000", "rateSilver925": "166500", "updatedAt": NOW}},
  "bill_print_format": {"key": "bill_print_format", "value": {"common": {"shopName": "Test Jewellers", "cityPin": "Pune - 411001"}}},
  "cash_milan_history": {"id": "cash_milan_history", "key": "cash_milan_history", "value": {day(3): {"isLocked": True, "snapshot": snap}}}},
 "cashflow": {
  "1": {"id": "1", "date": day(3) + "T10:00:00", "type": "IN", "amount": 1000, "mode": "Cash", "category": "Others", "note": "purani entry"},
  "2": {"id": "2", "date": TODAY + "T11:00:00", "type": "IN", "amount": 500, "mode": "Cash", "category": "Others", "note": "aaj ki entry"}}}
def put(d):
    docs("x"); c = sqlite3.connect("p.db")
    for col, m in d.items():
        for i, j in m.items(): c.execute("insert or replace into docs values(?,?,?)", (col, i, json.dumps(j, ensure_ascii=False)))
    c.commit(); c.execute("pragma wal_checkpoint(truncate)"); c.execute("pragma journal_mode=delete"); c.close()
    own = adb("shell", "stat", "-c", "%u:%g", f"/data/data/{PKG}").decode().strip()
    adb("shell", "rm", "-f", DB + "-wal", DB + "-shm"); adb("push", "p.db", DB); adb("shell", "chown", own, DB); adb("shell", "chmod", "660", DB); adb("shell", "restorecon", DB)
put(data); start()
def anyt(s): return any(s in x for x in texts())
def menu(lab, sc=2): tap("Menu", last=True, wait=1.2); tap(lab, last=True, wait=4, scroll=sc)
def home():
    for _ in range(4):
        if anyt("Menu"): return
        adb("shell", "input", "keyevent", "4"); time.sleep(1.2)
    start()
def opensheet():
    home(); menu("Settings", 3); t = tap("Shuruaati hisaab", exact=False, wait=2.5, scroll=14); shot("sheet"); return t

# --- 1. pehli baar save (bina PIN)
ok("Settings me Shuruaati hisaab", opensheet(), texts()[:25])
ok("aakhri lock ke baad ki tareekh ka sandesh", anyt("tak ke din lock hain"), texts()[:25])
f = fields(); ok("6 khaane (PIN nahi)", len(f) == 6, len(f))
typ(0, "25000"); hide(); typ(1, "10000"); hide(); typ(2, "50"); hide(); typ(3, "75"); hide(); typ(4, "200"); hide(); typ(5, "70"); hide(); shot("bhara")
ok("fine dikha", anyt("37.500 g"), texts()[-20:])
tap("Opening save karo", wait=3, scroll=4); shot("save")
o = docs("settings").get("shop_opening", {}).get("value", {})
ok("opening save hua", o.get("date") == TODAY and float(o.get("cash", 0)) == 25000 and float(o.get("bank", 0)) == 10000 and float(o.get("gold", 0)) == 50 and float(o.get("goldTunch", 0)) == 75 and float(o.get("silver", 0)) == 200, o)
cf = docs("cashflow"); ok("cashbook me koi nayi entry nahi", sorted(cf.keys()) == ["1", "2"], list(cf.keys()))
ok("old_gold me koi entry nahi", docs("old_gold") == {}, docs("old_gold"))

# --- 2. Quick Book: opening = lock ka 1000 + 25000, closing = +500
home(); menu("Quick Book", 1); time.sleep(4); shot("quick"); s = texts()
ok("Quick Book me shuruaati hisaab ki line", anyt("shuruaati hisaab Opening me"), s[:30])
ok("opening 26,000", anyt("26,000"), s[:40]); ok("closing 26,500", anyt("26,500"), s[:40]); ok("bank 10,000", anyt("10,000"), s[:40])
ok("Jama me 25,000 ki line nahi", not any("25,000" in x and "shuruaati" not in x for x in s), s)

# --- 3. Old Metal box
home(); menu("Old Metal (UR)", 3); time.sleep(3); shot("oldmetal")
ok("box me sona 50 g", anyt("50.000 g"), texts()[:30]); ok("box me chaandi 200 g", anyt("200.000 g"), texts()[:30]); ok("box ka sandesh", anyt("shuruaat ka purana"), texts()[:30])

# --- 4. Daybook aur Cashbook
home(); menu("Daybook (Rojmel)", 3); time.sleep(4); shot("daybook"); ok("daybook opening 26,000", anyt("26,000"), texts()[:40])
home(); menu("Cashbook", 3); time.sleep(4); shot("cashbook"); ok("cashbook me 26,500 / 36,500", anyt("26,500") or anyt("36,500"), texts()[:40])

# --- 5. Badlo: galat PIN mana, sahi PIN se badla
ok("sheet dobara", opensheet()); f = fields(); ok("PIN ka khaana", len(f) == 7, len(f))
def setf(i, v):
    b = fields()[i]; adb("shell", "input", "tap", str(b[2] - 20), center(b)[1]); time.sleep(.6); adb("shell", "input", "keyevent", "123"); [adb("shell", "input", "keyevent", "67") for _ in range(12)]; adb("shell", "input", "text", v); time.sleep(.4); hide()
setf(0, "30000"); setf(6, "9999"); tap("Opening badlo", wait=3, scroll=4); shot("galat_pin")
ok("galat PIN mana", anyt("Galat") and float(docs("settings")["shop_opening"]["value"]["cash"]) == 25000, texts()[-10:])
setf(0, "30000"); setf(6, "1234"); tap("Opening badlo", wait=3, scroll=4); shot("sahi_pin")
o = docs("settings")["shop_opening"]["value"]; ok("sahi PIN se badla", float(o["cash"]) == 30000 and len(o.get("log", [])) == 1, o)
home(); menu("Quick Book", 1); time.sleep(4); shot("quick2"); ok("opening 31,000", anyt("31,000"), texts()[:40])

# --- 6. Aaj ka din lock = pakka, PIN se bhi nahi badlega
adb("shell", "am", "force-stop", PKG); h = docs("settings")["cash_milan_history"]
h["value"][TODAY] = {"isLocked": False, "snapshot": dict(snap, date=TODAY)}  # lock hua tha, phir khola: tab bhi pakka
put({"settings": {"cash_milan_history": h}}); start()
ok("sheet teesri baar", opensheet()); s = texts()
ok("pakka ka sandesh", anyt("pakka ho chuka"), s[:30]); ok("save ka button nahi", not anyt("Opening badlo") and fields() == [], s)
ok("crash nahi", not crash()); print("GALAT:", bad); print("KUL FAIL", len(bad)); print(adb("logcat", "-d", "-b", "crash").decode()[-2500:]); sys.exit(1 if bad else 0)
