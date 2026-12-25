#!/usr/bin/env python3
"""Har update ki jaanch: SunarSaathi (account wala asli build) ka pehla page. Email / password ke khaane aur "Google se" button dikhte hain?
Koi button nahi dabata, koi account nahi banata. Chalao: python3 smoke_login.py <SunarSaathi.apk> <shots folder>"""
from uihelp import *
import uihelp
adb("shell", "pm", "uninstall", PKG); print(sh("adb", "install", "-r", APK).decode()); adb("logcat", "-b", "all", "-c"); time.sleep(5)
adb("shell", "svc", "wifi", "enable"); adb("shell", "svc", "data", "enable")
start(); time.sleep(6); uihelp.n = 80; shot("account_login")
s = texts(); print("PAGE", s[:25])
ok("SunarSaathi account page khula", not crash() and front() and len(s) > 3, s[:15])
ok("Google se login / account ka button", any("Google se" in x for x in s), s[:25])
ok("email ka khaana", len(fields()) >= 1, len(fields()))
ok("crash nahi", not crash()); print("KUL FAIL", len(bad)); print(adb("logcat", "-d", "-b", "crash").decode()[-2000:])
adb("shell", "am", "force-stop", PKG); sys.exit(1 if bad else 0)
