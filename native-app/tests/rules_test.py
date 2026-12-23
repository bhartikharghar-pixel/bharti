#!/usr/bin/env python3
"""offline-admin/firestore.rules ki jaanch (Firebase emulator, nakli data). Koi client apna plan khud na badha paye."""
import json, time, urllib.request, urllib.error, sys
A = "http://127.0.0.1:9099"; F = "http://127.0.0.1:8080/v1/projects/demo-lic/databases/(default)/documents"; NM = "projects/demo-lic/databases/(default)/documents/"; DAY = 86400000
bad = []
def rq(m, u, b=None, tok=None):
    h = {"Content-Type": "application/json"}
    if tok: h["Authorization"] = "Bearer " + tok
    try: r = urllib.request.urlopen(urllib.request.Request(u, method=m, data=json.dumps(b).encode() if b is not None else None, headers=h)); return r.status, json.loads(r.read() or b"{}")
    except urllib.error.HTTPError as e: return e.code, e.read().decode()[:300]
def ok(n, c, more=""):
    print(("PASS " if c else "FAIL ") + n, "" if c else more, flush=True)
    if not c: bad.append(n)
def acc(fn, b): return rq("POST", f"{A}/identitytoolkit.googleapis.com/v1/accounts:{fn}?key=x", b)[1]
def user(mail, verify=True):
    r = acc("signUp", {"email": mail, "password": "test1234", "returnSecureToken": True})
    if verify:
        rq("POST", f"{A}/identitytoolkit.googleapis.com/v1/projects/demo-lic/accounts:update", {"localId": r["localId"], "emailVerified": True}, "owner")
        r = acc("signInWithPassword", {"email": mail, "password": "test1234", "returnSecureToken": True})
    return r["localId"], r["idToken"]
def enc(v):
    if isinstance(v, bool): return {"booleanValue": v}
    if isinstance(v, int): return {"integerValue": str(v)}
    if isinstance(v, list): return {"arrayValue": {"values": [enc(x) for x in v]}}
    return {"stringValue": v}
def w(path, d, new=True): return {"update": {"name": NM + path, "fields": {k: enc(v) for k, v in d.items()}}, **({"currentDocument": {"exists": False}} if new else {})}
def commit(tok, *ws): return rq("POST", F + ":commit", {"writes": list(ws)}, tok)[0]
def lic(uid, mail, dev, **k):
    n = int(time.time() * 1000)
    return {"lid": uid, "user": mail, "email": mail, "name": "N", "shop": "S", "phone": "9000000001", "city": "C", "plan": "Trial", "expiry": n + 120 * DAY, "active": True, "deviceId": dev, "createdAt": n, "lastSeen": n, "appVersion": "1.1", "source": "signup", "trialUsed": False, "payments": [], **k}
D1, D2, D3 = "a" * 24, "b" * 24, "c" * 24; now = int(time.time() * 1000)
u1, t1 = user("r1@test.in"); u2, t2 = user("r2@test.in"); u3, t3 = user("r3@test.in", False); ua, ta = user("admin@test.in", False)
def dv(u, **k): return {"uid": u, "at": now, **k}
def no(n, c): ok("ruka: " + n, c == 403, c)
no("bina login", commit(None, w("licenses/" + u1, lic(u1, "r1@test.in", D1)), w("devices/" + D1, dv(u1))))
no("email pakka nahi", commit(t3, w("licenses/" + u3, lic(u3, "r3@test.in", D3)), w("devices/" + D3, dv(u3))))
for n, k in {"121 din": {"expiry": now + 121 * DAY}, "plan Saal": {"plan": "Saal"}, "nakli payment": {"payments": [500]}, "doosre ka lid": {"lid": u2}, "doosre ka email": {"email": "r2@test.in", "user": "r2@test.in"}, "faltu khaana": {"admin": True}, "lamba naam": {"name": "x" * 500}, "source admin": {"source": "admin"}, "purani tareekh": {"createdAt": now - DAY}}.items():
    no(n, commit(t1, w("licenses/" + u1, lic(u1, "r1@test.in", D1, **k)), w("devices/" + D1, dv(u1))))
no("phone likhe bina free", commit(t1, w("licenses/" + u1, lic(u1, "r1@test.in", D1))))
no("doosra phone likhkar free", commit(t1, w("licenses/" + u1, lic(u1, "r1@test.in", D1)), w("devices/" + D2, dv(u1))))
no("doosre ka account", commit(t1, w("licenses/" + u2, lic(u2, "r2@test.in", D1)), w("devices/" + D1, dv(u1))))
c = commit(t1, w("licenses/" + u1, lic(u1, "r1@test.in", D1)), w("devices/" + D1, dv(u1))); ok("sahi sign up", c == 200, c)
no("usi phone par doosra free", commit(t2, w("licenses/" + u2, lic(u2, "r2@test.in", D1))))
no("usi phone ka record badalna", commit(t2, w("licenses/" + u2, lic(u2, "r2@test.in", D1)), w("devices/" + D1, dv(u2), False)))
no("trialUsed par lamba plan", commit(t2, w("licenses/" + u2, lic(u2, "r2@test.in", D1, trialUsed=True))))
c = commit(t2, w("licenses/" + u2, lic(u2, "r2@test.in", D1, trialUsed=True, expiry=now))); ok("usi phone par bina free ke account", c == 200, c)
def patch(tok, uid, d): return rq("PATCH", f"{F}/licenses/{uid}?" + "&".join("updateMask.fieldPaths=" + k for k in d), {"fields": {k: enc(v) for k, v in d.items()}}, tok)[0]
no("khud plan badhana", patch(t1, u1, {"expiry": now + 999 * DAY})); no("khud chalu karna", patch(t2, u2, {"active": True, "expiry": now + DAY})); no("doosre ka badalna", patch(t1, u2, {"lastSeen": now}))
no("mitakar dobara", rq("DELETE", f"{F}/licenses/{u1}", None, t1)[0]); no("phone record mitana", rq("DELETE", f"{F}/devices/{D1}", None, t1)[0])
ok("lastSeen likhna", patch(t1, u1, {"lastSeen": now, "deviceId": D2, "appVersion": "1.2"}) == 200)
no("doosre ka padhna", rq("GET", f"{F}/licenses/{u2}", None, t1)[0]); no("poori list padhna", rq("GET", f"{F}/licenses", None, t1)[0]); no("phone ki list", rq("GET", f"{F}/devices", None, t1)[0])
ok("apna padhna", rq("GET", f"{F}/licenses/{u1}", None, t1)[0] == 200)
ok("admin list", rq("GET", f"{F}/licenses", None, ta)[0] == 200); ok("admin plan badhaye", patch(ta, u1, {"expiry": now + 400 * DAY, "plan": "Saal"}) == 200)
# saaf karo, taaki aage ka test khali se shuru ho
rq("DELETE", "http://127.0.0.1:8080/emulator/v1/projects/demo-lic/databases/(default)/documents", None, "owner")
print("RULES FAIL", len(bad), bad); sys.exit(bool(bad))
