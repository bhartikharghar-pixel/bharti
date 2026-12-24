#!/usr/bin/env python3
"""Offline app: khud account banana, email pakka karna, plan khatam, phone badalna, net band. Firebase emulator, nakli data."""
from uihelp import *
import uihelp, urllib.request, urllib.error
A = "http://127.0.0.1:9099"; F = "http://127.0.0.1:8080/v1/projects/demo-lic/databases/(default)/documents"; DAY = 86400000; MAIL = "ramesh@test.in"
def rq(m, u, b=None):
    try: r = urllib.request.urlopen(urllib.request.Request(u, method=m, data=json.dumps(b).encode() if b is not None else None, headers={"Content-Type": "application/json", "Authorization": "Bearer owner"})).read()
    except urllib.error.HTTPError as e: print("HTTP", e.code, e.read()[:300]); return {}
    try: return json.loads(r or b"{}")
    except ValueError: return {}
def dec(f): return {k: (int(v["integerValue"]) if "integerValue" in v else v.get("stringValue", v.get("booleanValue", v))) for k, v in f.items()}
def lics(): return {d["name"].split("/")[-1]: dec(d["fields"]) for d in rq("GET", F + "/licenses").get("documents", [])}
def setl(uid, **d):
    e = lambda v: {"booleanValue": v} if isinstance(v, bool) else {"integerValue": str(v)} if isinstance(v, int) else {"stringValue": v}
    rq("PATCH", f"{F}/licenses/{uid}?" + "&".join("updateMask.fieldPaths=" + k for k in d), {"fields": {k: e(v) for k, v in d.items()}})
def oob(mail, typ): return [x for x in rq("GET", f"{A}/emulator/v1/projects/demo-lic/oobCodes").get("oobCodes", []) if x["email"] == mail and x["requestType"] == typ]
def has(x): return any(x in t for t in texts())
def low(): adb("shell", "input", "swipe", "1000", "1700", "1000", "500", "400"); time.sleep(1)
def wait(x, s=25):
    for _ in range(s):
        if has(x): return True
        time.sleep(1)
    return False
def fill(vals):
    """label ke neeche wala khaana dhoondh kar bharo"""
    for lab, v in vals:
        for k in range(4):
            N = nodes(); L = [b for t, _, b in N if t == lab]; E = [b for _, c, b in N if c.endswith("EditText")]
            f = [e for l in L for e in E if 0 <= e[1] - l[3] < 90 and e[3] < 2230]
            if f: break
            low()
        if not f: print("KHAANA NAHI", lab, texts()); continue
        adb("shell", "input", "tap", *center(f[0])); time.sleep(.6); adb("shell", "input", "text", v.replace(" ", "%s")); time.sleep(.4); hide()
def menu_settings():
    for _ in range(5):
        if "Aaj ka bhav Save" in texts(): tap("Kal wala hi", wait=2)
        if tap("Theek hai", wait=1.5): continue
        if "Menu" in texts(): break
        adb("shell", "input", "keyevent", "4"); time.sleep(1.2)
        if not front(): start()
    tap("Menu", last=True, wait=1.2); tap("Settings", last=True, wait=3, scroll=3); tap("Theek hai", wait=1)
def jaanch(): tap("Abhi jaanch karo", wait=5, scroll=14)
def fresh(): adb("uninstall", PKG); adb("install", "-r", APK); start()

adb("root"); time.sleep(3); adb("wait-for-device"); adb("logcat", "-b", "all", "-c"); adb("shell", "settings", "put", "global", "hide_error_dialogs", "1"); time.sleep(30); adb("shell", "input", "keyevent", "3")
fresh(); shot("naya_account"); ok("pehle account page", "Naya account banao" in texts(), texts()[:12]); ok("naam aur tagline", "SunarSaathi" in texts() and "Made by a Jeweller, for Jewellers." in texts(), texts()[:5])
SG = [("Aapka naam", "Ramesh Soni"), ("Dukaan ka naam (English me)", "Ramesh Jewellers"), ("Mobile number", "9811111111"), ("Shehar", "Jaipur"), ("Email", MAIL), ("Password", "test1234"), ("Password dobara", "test1234")]
low(); tap("Account banao", wait=1.5, scroll=2); ok("khali form ruka", has("Apna naam likho"), texts()[-8:]); adb("shell", "input", "swipe", "1000", "600", "1000", "2000", "300"); time.sleep(1)
fill(SG); shot("form_bhara"); tap("Account banao", wait=6, scroll=2); shot("email_pakka"); ok("email wala page", wait("Email pakka karo"), texts())
ok("link gaya", len(oob(MAIL, "VERIFY_EMAIL")) == 1); tap("Maine link khol diya", wait=4); ok("bina link ruka", has("abhi pakka nahi"), texts()); ok("abhi list me nahi", not lics(), lics())
adb("shell", "am", "force-stop", PKG); start(); ok("band karke kholne par wahi page", has("Email pakka karo"), texts()[:6])
C1 = (oob(MAIL, "VERIFY_EMAIL") or [{"oobCode": ""}])[-1]["oobCode"]; tap("Link dobara bhejo", wait=4); L = oob(MAIL, "VERIFY_EMAIL"); ok("link dobara", len(L) >= 1 and L[-1]["oobCode"] != C1, len(L)); rq("GET", L[-1]["oobLink"])
tap("Maine link khol diya", wait=7); shot("dukaan"); ok("account chalu, dukaan page", wait("App shuru karne se pehle"), texts()[:10]); ok("dukaan ka naam pehle se", "Ramesh Jewellers" in texts() and "Jaipur" in texts(), texts())
l = lics(); print(l); uid = next(iter(l), ""); d = l.get(uid, {}); dev = d.get("deviceId")
ok("malik ko detail mili", len(l) == 1 and (d["name"], d["shop"], d["phone"], d["city"], d["email"], d["source"]) == ("Ramesh Soni", "Ramesh Jewellers", "9811111111", "Jaipur", MAIL, "signup"), d)
ok("120 din free", abs(d.get("expiry", 0) - time.time() * 1000 - 120 * DAY) < 600000, d.get("expiry"))
ok("password kahin nahi gaya", "test1234" not in json.dumps(l))
tap("Save karke app kholo", wait=6, scroll=4); ok("app khula", wait("Menu"), texts()[:8])
menu_settings(); tap("Abhi jaanch karo", wait=5, scroll=14); shot("mera_account"); ok("Mera account", has("Jaanch ho gayi") and has("din baaki"), texts())
# ---- plan khatam
setl(uid, expiry=int(time.time() * 1000) - DAY); jaanch(); shot("plan_khatam"); ok("plan khatam bataya", has("Plan khatam ho gaya"), texts()); tap("Theek hai", wait=1)
B = docs("settings"); tap("🏪 Dukaan ki jaankari", wait=3, scroll=6); fill([("Shehar", "XX")]); tap("Save karo", wait=4, scroll=4); shot("entry_ruki"); ok("nayi entry ruki", docs("settings") == B and has("Plan khatam"), texts()); ok("app chalu hai", front() and not crash())
tap("Theek hai", wait=1); adb("shell", "input", "keyevent", "4"); time.sleep(1.5); n0 = adb("shell", "ls", "'/sdcard/Download/Offline App Backup'").count(b"Offline_Backup_")
menu_settings(); tap("Abhi phone me backup lo", wait=8, scroll=14); ok("plan khatam par bhi backup", adb("shell", "ls", "'/sdcard/Download/Offline App Backup'").count(b"Offline_Backup_") > n0 or has("Aakhri backup"), texts())
# ---- malik ne plan badhaya: app dobara saamne aate hi chalu
setl(uid, expiry=int(time.time() * 1000) + 300 * DAY, plan="Saal"); adb("shell", "input", "keyevent", "3"); time.sleep(2); start(); time.sleep(6); menu_settings(); tap("🏪 Dukaan ki jaankari", wait=3, scroll=14); fill([("Shehar", "XX")]); tap("Save karo", wait=5, scroll=4)
ok("plan badhte hi entry chalu", docs("settings") != B and "XX" in json.dumps(docs("settings")), texts())
# ---- band
setl(uid, active=False); menu_settings(); jaanch(); ok("band kiya to bataya", has("Account band hai"), texts()); setl(uid, active=True); tap("Theek hai", wait=1); jaanch(); ok("dobara chalu", has("din baaki"), texts())
# ---- doosre phone par chala gaya + password email se badla
setl(uid, deviceId="f" * 24); jaanch(); shot("doosra_phone"); ok("doosra phone: login maanga", wait("Dobara login karo"), texts())
tap("Password bhool gaye?", wait=4, scroll=2); r = oob(MAIL, "PASSWORD_RESET"); ok("password link gaya", len(r) == 1 and has("bheja hai"), texts())
if r: rq("POST", f"{A}/identitytoolkit.googleapis.com/v1/accounts:resetPassword?key=x", {"oobCode": r[-1]["oobCode"], "newPassword": "naya5678"})
fill([("Password", "test1234")]); tap("Login karo", wait=5); ok("purana password ruka", has("galat hai"), texts())
b = fields()[-1]; adb("shell", "input", "tap", *center(b)); [adb("shell", "input", "keyevent", "67") for _ in range(10)]; adb("shell", "input", "text", "naya5678"); hide(); tap("Login karo", wait=5); ok("phone badalne se pehle poochha", has("Doosre phone par chalu hai"), texts())
tap("Is phone par chalu karo", wait=7); ok("wapas chalu, data wahi", "XX" in json.dumps(docs("settings")) and lics()[uid]["deviceId"] == dev, texts()[:8])
# ---- 11 din net band
adb("shell", "svc", "wifi", "disable"); adb("shell", "svc", "data", "disable"); adb("shell", "settings", "put", "global", "auto_time", "0"); now = int(adb("shell", "date", "+%s")); adb("shell", "date", f"@{now + 8 * 86400}"); adb("shell", "input", "keyevent", "3"); start(); time.sleep(4); shot("net_8_din"); ok("8 din: chalta hai, chetawani", has("Internet chalu karo") and has("din baad"), texts())
tap("Theek hai", wait=1); adb("shell", "date", f"@{now + 11 * 86400}"); adb("shell", "input", "keyevent", "3"); time.sleep(1); start(); time.sleep(5); shot("net_11_din"); ok("11 din: ruka", has("Jaanch karo") and has("surakshit"), texts())
adb("shell", "svc", "wifi", "enable"); adb("shell", "svc", "data", "enable"); time.sleep(12); tap("Jaanch karo", wait=8); ok("net aate hi chalu", not has("surakshit"), texts()[:8])
adb("shell", "input", "keyevent", "3"); adb("shell", "date", f"@{now}"); start(); time.sleep(7); ok("ghadi peeche: net se apne aap theek", not has("tareekh"), texts()[:8])
# ---- app hata kar naye email se free plan dobara
fresh(); SG[4] = ("Email", "dusra@test.in"); fill(SG); tap("Account banao", wait=6, scroll=2); wait("Email pakka karo"); L = oob("dusra@test.in", "VERIFY_EMAIL"); print("DUSRA", texts(), len(L)); L and rq("GET", L[-1]["oobLink"]); tap("Maine link khol diya", wait=7); shot("dobara_free"); z = [x for x in lics().values() if x["email"] == "dusra@test.in"]
ok("dobara free nahi mila, list me dikha", len(z) == 1 and z[0]["trialUsed"] is True and z[0]["expiry"] < time.time() * 1000 + 600000, z)
# ---- v157 Google se login (emulator me nakli Google token: files/test_google, sirf http:// wale build me)
GM = "gopal@gmail.com"
def andar():
    """is emulator par free plan pehle hi liya ja chuka hai, isliye plan khatam ki chetawani aati hai (sahi): use hata kar dekho"""
    for _ in range(12):
        if has("Plan khatam ho gaya") or has("din me khatam hoga"): tap("Theek hai", wait=2)
        if has("App shuru karne se pehle") or has("Menu"): return True
        time.sleep(1.5)
    return False
def gtok():
    D = "/data/data/" + PKG; u = adb("shell", "stat", "-c", "%u", D).decode().strip()
    tk = json.dumps({"sub": "g-gopal-1", "email": GM, "email_verified": True, "name": "Gopal Soni"}).replace('"', '\\"')
    adb("shell", f'mkdir -p {D}/files && echo "{tk}" > {D}/files/test_google && chown -R {u}:{u} {D}/files && chmod 644 {D}/files/test_google && restorecon -R {D}/files')
fresh(); gtok(); ok("Google button", has("Google se account banao"), texts()[:14]); tap("Google se account banao", wait=7); shot("google_dukaan"); ok("Google: dukaan ki jaankari page", wait("Dukaan ki jaankari bharo"), texts())
ok("Google: naam pehle se", "Gopal Soni" in texts(), texts()); ok("Google: email link wala button nahi", not has("Link dobara bhejo"), texts())
fill([("Dukaan ka naam (English me)", "Gopal Jewellers"), ("Mobile number", "9822222222"), ("Shehar", "Pune")]); tap("Account chalu karo", wait=8, scroll=3); shot("google_chalu")
g = [x for x in lics().values() if x.get("email") == GM]; ok("Google: account bana, malik ko detail", len(g) == 1 and (g[0]["name"], g[0]["shop"], g[0]["phone"], g[0]["city"], g[0]["source"]) == ("Gopal Soni", "Gopal Jewellers", "9822222222", "Pune", "signup"), g)
ok("Google: app khula", andar(), texts()[:10])
fresh(); gtok(); tap("Google se account banao", wait=8); shot("google_dobara")
if has("Doosre phone par chalu hai"): tap("Is phone par chalu karo", wait=7)
ok("Google: dobara login seedha andar", andar(), texts()[:10])
ok("Google: naya account nahi bana", len([x for x in lics().values() if x.get("email") == GM]) == 1, lics())
ok("crash nahi", not crash(), adb("logcat", "-d", "-b", "crash").decode("utf8", "ignore")[-1500:])
print("GALAT:", uihelp.bad); print("KUL FAIL", len(uihelp.bad)); sys.exit(bool(uihelp.bad))
