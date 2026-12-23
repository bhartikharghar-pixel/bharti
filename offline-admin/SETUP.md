# Offline App bechne ka setup (ek baar)

## 1. Naya Firebase project (LIVE wala mat chhuna)
1. https://console.firebase.google.com → **Add project** → naam jaise `bharti-offline-license` → Analytics band → Create.
2. **Build → Authentication → Get started → Email/Password → Enable → Save.**
3. **Authentication → Users → Add user**: apna admin email + mazboot password (ye sirf aapka hai).
4. **Build → Firestore Database → Create database** → location `asia-south1 (Mumbai)` → **Production mode**.
5. **Firestore → Rules**: `offline-admin/firestore.rules` ka poora text paste karo, `ADMIN_EMAIL_YAHAN` ki jagah apna admin email (chhote akshar) → **Publish**.
6. **Project settings (⚙️) → General → Your apps → Web (</>)** → naam dekar Register → jo `apiKey` aur `projectId` dikhe, wo chat me bhej do.

## 2. Phir main karunga
- `offline/license-config.js` (Admin page ke liye) aur `native-app/license.properties` (native app ke liye) me `apiKey`, `projectId`, `contact` bharunga. `enabled: true` sirf purane web wale offline app ke liye hai, use nahi chhedna.

## 3. Roz ka kaam (Admin page)
- Link: https://bhartikharghar-pixel.github.io/bharti/offline-admin/
- **App ka link WhatsApp karo**: client app me khud account banata hai (naam, dukaan, mobile, shehar, email, password). Email ka link kholne par 120 din free, aur detail list me apne aap.
- **Plan badhao**: paisa aane par. Client ke app me agli jaanch par apne aap (ya Settings > Mera account > Abhi jaanch karo).
- **Band karo**: nayi entry band; purana data aur backup uske paas rehta hai.
- **Password bhool gaya**: email wale client ko link jata hai. Aapki banayi ID me nayi ID banti hai.

## 4. Client ke liye niyam (native app, License.kt)
- 7 din me ek baar internet par jaanch apne aap, net na ho to 3 din aur.
- 1 account = 1 phone. Ek phone par free plan ek hi baar.
- Plan khatam: purana data aur backup chalu, nayi entry band.
