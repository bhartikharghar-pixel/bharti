# Bharti Jewellers — Android App

Ye Android Studio project hai. App ke andar live web app chalta hai, wahi data aur wahi login:
https://bhartikharghar-pixel.github.io/bharti/

Isliye website me jo bhi badlav hota hai, wo app me **apne aap** aa jata hai. Naya APK sirf tab banana padta hai jab is `android-app` folder me kuch badle.

## Seedha APK lena (Android Studio ke bina)
Jab bhi `android-app` folder me badlav push hota hai, GitHub khud APK bana deta hai:
- Phone me kholo: https://github.com/bhartikharghar-pixel/bharti/releases/tag/android-latest
- **BhartiJewellers.apk** download karo, phir install karo.
- Pehli baar phone "Unknown apps" ki permission maangega. Chrome ko **Allow** karo.

## Android Studio se banana
1. Android Studio install karo (developer.android.com/studio).
2. Ye repo download karo: GitHub → **Code → Download ZIP**, phir unzip karo. Ya `git clone https://github.com/bhartikharghar-pixel/bharti`.
3. Android Studio → **Open** → `bharti/android-app` folder chuno. **Poora `bharti` folder nahi**, sirf `android-app`.
4. Pehli baar Gradle sync me 5-10 minute lagte hain. Internet chahiye.
5. Phone USB se lagao (Developer options → USB debugging ON), phir hare **▶ Run** button dabao. App phone me install ho jayega.
6. Sirf APK file chahiye ho to: **Build → Build App Bundle(s) / APK(s) → Build APK(s)**. File yahan milegi: `app/build/outputs/apk/debug/app-debug.apk`.

## App me kya kya chalta hai
- Login, saare pages, Firebase: wahi live app.
- 🎤 Bolne wala system: Android ka Hindi speech system. Pehli baar mic ki permission maangega.
- Print: Android ka print aur PDF.
- Excel/CSV/backup download: phone ke `Downloads/Bharti` folder me save hota hai.
- Photo: camera ya gallery se.
- WhatsApp, phone aur email ke link apne app me khulte hain.
- Peeche ka button: pichhla page.
- Internet na ho to "Internet nahi hai" ki screen aur "Dobara try karo" button.

## Play Store ke liye (baad me)
`bharti-debug.keystore` sirf phone me seedha install karne ke liye hai. Play Store ke liye Android Studio me **Build → Generate Signed Bundle** se apni alag release chaabi banao, aur use kahin surakshit rakho. Wo chaabi kho gayi to Play Store pe update nahi ho payega.
