#!/bin/sh
# Har update ki jaanch: teeno jaanch chalao, ek fail ho to bhi baaki chalein. Natija smoke.log me.
# $1 = Bharti Pro (live) APK, $2 = SunarSaathi bina account (jaanch wala), $3 = SunarSaathi asli build, $4 = shots folder
T=$(dirname "$0"); F=0; mkdir -p "$4"
echo "#### Bharti Pro: app khulta hai, login page (asli data nahi chhuta)" | tee -a "$4/smoke.log"
python3 "$T/live_start.py" "$1" "$4" 2>&1 | tee -a "$4/smoke.log"; [ "$(grep -c '^FAIL' "$4/smoke.log")" = 0 ] || F=1
echo "#### SunarSaathi: main pages (nakli data)" | tee -a "$4/smoke.log"
python3 "$T/smoke_ui.py" "$2" "$4" 2>&1 | tee -a "$4/smoke.log"
echo "#### SunarSaathi: account / Google login page" | tee -a "$4/smoke.log"
python3 "$T/smoke_login.py" "$3" "$4" 2>&1 | tee -a "$4/smoke.log"
grep -q '^FAIL' "$4/smoke.log" && F=1
echo "KUL FAIL (sab milakar): $(grep -c '^FAIL' "$4/smoke.log")"
exit $F
