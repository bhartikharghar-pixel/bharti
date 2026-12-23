#!/usr/bin/env python3
"""offline-admin/ page: khud juda client list me, plan badhao, band karo, password link. Firebase emulator."""
import sys, json, time, re, functools, threading, http.server, urllib.request
from playwright.sync_api import sync_playwright
ROOT, OUT = sys.argv[1], sys.argv[2]; bad = []
def ok(n, c, m=""):
    print(("PASS " if c else "FAIL ") + n, "" if c else m, flush=True); c or bad.append(n)
class H(http.server.SimpleHTTPRequestHandler):
    def log_message(self, *a): pass
S = http.server.ThreadingHTTPServer(("127.0.0.1", 8123), functools.partial(H, directory=ROOT)); threading.Thread(target=S.serve_forever, daemon=True).start()
def L(): 
    r = urllib.request.urlopen(urllib.request.Request("http://127.0.0.1:8080/v1/projects/demo-lic/databases/(default)/documents/licenses", headers={"Authorization": "Bearer owner"})); return {d["fields"]["user"]["stringValue"]: d["fields"] for d in json.loads(r.read()).get("documents", [])}
html = open(ROOT + "/offline-admin/index.html", encoding="utf8").read(); a = "auth = firebase.auth(); fs = firebase.firestore();"; assert a in html
html = html.replace(a, a + "auth.useEmulator('http://127.0.0.1:9099'); creator.auth().useEmulator('http://127.0.0.1:9099'); fs.useEmulator('127.0.0.1', 8080);")
with sync_playwright() as p:
    b = p.chromium.launch(); g = b.new_page(viewport={"width": 390, "height": 844}); errs = []; g.on("pageerror", lambda e: errs.append(str(e))); g.on("dialog", lambda d: d.accept())
    g.route("**/offline-admin/", lambda r: r.fulfill(body=html, content_type="text/html")); g.route("**/license-config.js", lambda r: r.fulfill(body="window.BJ_LICENSE_CONFIG={apiKey:'x',projectId:'demo-lic',idDomain:'bj-offline.app',checkDays:7}", content_type="text/javascript"))
    g.goto("http://127.0.0.1:8123/offline-admin/"); g.fill("#aEmail", "admin@test.in"); g.fill("#aPass", "test1234"); g.click("#loginCard button"); g.wait_for_timeout(6000); print("TOAST", g.inner_text("#toast"), errs)
    g.wait_for_selector(".cust", timeout=20000); t = g.inner_text("#list"); print(t)
    ok("client ki detail", all(x in t for x in ("Ramesh Jewellers", "Ramesh Soni", "Jaipur", "9811111111", "ramesh@test.in", "khud account banaya")), t); ok("dobara free wala nishan", "free plan pehle" in t)
    ok("koi sideways scroll nahi", g.evaluate("document.documentElement.scrollWidth <= innerWidth")); g.screenshot(path=OUT + "/admin.png", full_page=True)
    c = g.locator(".cust", has_text="dusra@test.in"); c.get_by_text("Plan badhao").click(); g.click("text=+3 Mahine"); g.fill("#eAmt", "1500"); g.click("#extModal >> text=Save"); g.wait_for_timeout(2500)
    f = L()["dusra@test.in"]; ok("plan badha", abs(int(f["expiry"]["integerValue"]) - time.time() * 1000 - 90 * 864e5) < 36e5 * 2, f["expiry"]); ok("paisa likha", "₹1,500" in g.inner_text("#list"))
    g.locator(".cust", has_text="ramesh@test.in").get_by_text("Band karo").click(); g.wait_for_timeout(2000); ok("band hua", L()["ramesh@test.in"]["active"]["booleanValue"] is False)
    g.locator(".cust", has_text="dusra@test.in").get_by_text("Password bhool gaya").click(); g.wait_for_timeout(2000); ok("password link", "Link bhej diya" in g.inner_text("#toast"), g.inner_text("#toast"))
    g.fill("#nName", "Test Shop"); g.fill("#nPhone", "9822222222"); g.fill("#nUser", "testshop1"); g.click("text=Customer Banao"); g.wait_for_timeout(3000); ok("khud ID banana", "testshop1" in L() and "Ban gaya" in g.inner_text("#newBox"), g.inner_text("#toast")); ok("page me galti nahi", not errs, errs); b.close()
print("ADMIN FAIL", len(bad), bad); sys.exit(bool(bad))
