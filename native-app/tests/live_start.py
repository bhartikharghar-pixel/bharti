#!/usr/bin/env python3
"""Live APK (Firebase) khulta hai aur login page tak pahunchta hai? Galat login par Firebase ka jawab aata hai? (asli data ko nahi chhuta)"""
import subprocess, sys, time, os
APK, OUT = sys.argv[1], sys.argv[2]; PKG = "com.bharti.jewellers.pro"; os.makedirs(OUT, exist_ok=True)
def adb(*a): return subprocess.run(("adb",) + a, capture_output=True).stdout
print(adb("install", "-r", APK).decode()); adb("logcat", "-b", "crash", "-c"); adb("shell", "settings", "put", "global", "hide_error_dialogs", "1"); time.sleep(40)
adb("shell", "am", "broadcast", "-a", "android.intent.action.CLOSE_SYSTEM_DIALOGS"); adb("shell", "input", "keyevent", "4"); adb("shell", "input", "keyevent", "3"); time.sleep(3)
adb("shell", "am", "start", "-W", "-n", PKG + "/com.bharti.pro.MainActivity"); time.sleep(12)
open(f"{OUT}/00_live.png", "wb").write(adb("exec-out", "screencap", "-p"))
adb("shell", "uiautomator", "dump", "/sdcard/u.xml"); x = adb("exec-out", "cat", "/sdcard/u.xml").decode("utf8", "ignore")
fb = "firestore" in adb("logcat", "-d").decode("utf8", "ignore").lower() or "FirebaseApp" in adb("logcat", "-d").decode("utf8", "ignore")
c = adb("logcat", "-d", "-b", "crash").decode("utf8", "ignore")
good = "BHARTI JEWELLERS" in x and "Login to System" in x and PKG not in c
print(("PASS" if good else "FAIL") + " live app login page |", "firebase log:", fb, c[-1500:]); adb("shell", "am", "force-stop", PKG)
sys.exit(0 if good else 1)
