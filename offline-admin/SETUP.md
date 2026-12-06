# Offline App bechne ka setup (ek baar)

## 1. Naya Firebase project (LIVE wala mat chhuna)
1. https://console.firebase.google.com → **Add project** → naam jaise `bharti-offline-license` → Analytics band → Create.
2. **Build → Authentication → Get started → Email/Password → Enable → Save.**
3. **Authentication → Users → Add user**: apna admin email + mazboot password (ye sirf aapka hai).
4. **Build → Firestore Database → Create database** → location `asia-south1 (Mumbai)` → **Production mode**.
5. **Firestore → Rules**: `offline-admin/firestore.rules` ka poora text paste karo, `ADMIN_EMAIL_YAHAN` ki jagah apna admin email (chhote akshar) → **Publish**.
6. **Project settings (⚙️) → General → Your apps → Web (</>)** → naam dekar Register → jo `apiKey` aur `projectId` dikhe, wo chat me bhej do.

## 2. Phir main karunga
- `offline/license-config.js` me `apiKey`, `projectId`, `contact` (aapka WhatsApp) bharunga aur `enabled: true` karunga.
- Naya APK apne aap ban jayega.

## 3. Roz ka kaam (Admin page)
- Link: https://bhartikharghar-pixel.github.io/bharti/offline-admin/
- Admin email/password se login.
- **Naya Customer**: naam, mobile, User ID, password (apne aap banta hai), din (120 = trial) → **WhatsApp karo** se ID, password aur APK link bhejo.
- **Plan badhao**: paisa aane par +1 mahina / +1 saal, raqam aur note likho. Customer ko kuch nahi karna.
- **Band karo**: turant (agli jaanch par) band.
- **Password bhool gaya**: nayi ID banti hai, purana data aur backup usi me chalta hai, purani ID band.
- **App Update**: naya APK aaye to build number aur link daalo, sab customers ko patti dikhegi.

## 4. Customer ke liye niyam
- Har 7 din me net ke saath password login (net na ho to 3 din chhoot).
- 1 ID = 1 phone. Naye phone par login karte hi purana phone bahar.
- Plan khatam: purana data dekhna aur backup chalu, nayi entry band.
- Backup file ID se lock: sirf usi ID me khulti hai.
- Settings → "Naya Shuru": backup lekar sab data mitata hai, plan par asar nahi.

## 5. APK
- Download: https://github.com/bhartikharghar-pixel/bharti/releases/download/offline-apk-latest/BhartiJewellersOffline.apk
- `offline/` me koi bhi badlav push hote hi naya APK apne aap banta hai (build number badhta hai).
- Release me "Chaabi: TEST" likha ho to wo sirf test ke liye hai. Customers ko "Chaabi: ASLI" wala hi dena.
