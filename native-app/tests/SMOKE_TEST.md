# Har update ki jaanch (main pages)

Malik ki shikayat (25 Dec 2026): "update karte time dusra kyu bigad dete ho". Isliye **har badlav se pehle aur baad** ye jaanch.
Ye har Claude ke liye hai (dono Claude ek hi `native-app` branch par kaam karte hain).

## Kaise chalti hai
- `.github/workflows/smoke-test.yml` har push par apne aap chalta hai (`native-app`, `native-offline`, `smoke-test/**`).
- Teen APK banta hai: Bharti Pro (live), SunarSaathi asli, SunarSaathi bina account (jaanch ke liye). Phir emulator par `tests/smoke_run.sh`.
- Natija: Actions run ka Summary (PASS / FAIL / JAANKARI) aur artifact `smoke-shots` (har kadam ka screenshot + `smoke.log`).
  - `gh run list -R bhartikharghar-pixel/bharti -w smoke-test.yml -b native-app -L 3`
  - `gh run download <id> -R bhartikharghar-pixel/bharti -n smoke-shots`
- Data sirf nakli, emulator ke phone me. **Live dukaan ka Firebase kabhi nahi chhuna** (Bharti Pro sirf login page tak).

## Pehle aur baad
1. **Pehle:** kaam shuru karne se pehle `native-app` ke aakhri commit ka smoke run dekho. Jo pehle se FAIL hai, wo likh lo (wo tumhari galti nahi, par report me batao).
2. Apna kaam karo. Sirf wahi files badlo jo kaam ko chahiye.
3. **Baad:** push ke baad naya smoke run dekho. Koi nayi FAIL aayi to wo tumhare badlav se hai: theek karo, phir report karo.
4. Report me likho: kya badla, smoke me kya pass/fail, aur kya test nahi hua (neeche ki list).
5. Naya page ya bada feature jodo to `tests/smoke_ui.py` me uski chhoti jaanch bhi jodo (page khule + ek save + data me dikhe).

## Abhi pehle se FAIL (25 Dec 2026, v159 par)
- **Patti ke tab: Girvi dabane par Quick Book khulta hai** — jab Quick Book Menu se khola ho aur usi par se doosra tab dabaya ho. v114 (22 Dec) se, jab Quick Book par neeche ki patti aayi. Wajah: `MainActivity.toTab` me `popUpTo(start) { saveState = true }` + `restoreState = true`, to Quick Book Girvi ke back stack me bach jata hai. Theek karna malik ki haan ke baad.

## Kya jaanchta hai
| Hissa | Kya |
|---|---|
| Bharti Pro (live) | app khulta hai, crash nahi, login page (`tests/live_start.py`) |
| Login (SunarSaathi) | pehli baar login banao, logout, galat password ruke, sahi password se andar |
| Login (SunarSaathi asli build) | account page, email khaana, "Google se" button (koi button nahi dabata) |
| Saare menu page | 24 page khulte hain, crash nahi |
| Settings > Shuruaati hisaab | opening save (galla, bank, sona, chaandi) data me |
| Quick Book | khulta hai, opening ka galla dikhe, Cash Milan khule, tab badlo |
| Stock | category, list, item detail, + Naya item khule |
| Girvi | list, grahak ki girvi, Naya Girvi save + cashbook me paisa |
| Naya Bill | stock ki ring, cash, save, ring sold, doosri ring stock me, print page |
| Naya Order | category / purity dropdown, photo button, item jodo, grahak, save, purana order wahi |
| Patti ke tab | beech me Menu se doosra page khola ho, phir bhi tab apna hi page khole |
| Restart | app band karke data bacha, bina login andar |
| Quick Book hisaab | opening + girvi + bill ke baad Jama / Naame me farak ki chetawani na aaye |

## Jo yahan test nahi hota (asli phone par malik dekhe)
Asli phone ka look, camera / gallery se photo, Bluetooth / A4 / TSC printer, kanta (laptop), Google account chunna, Drive backup, Bharti Pro ka asli data (login ke baad ke page).
