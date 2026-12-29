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

## Pehle mili gadbad
- 25 Dec 2026 (v159-v162): Menu se Quick Book khol kar doosra tab dabaya, phir Girvi dabane par Quick Book khulta tha (v114 se). v164 me theek: `MainActivity.toTab` me `saveState` sirf tab wale page se.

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
| Payment par bhav kata | Sona / Chaandi hisaab aur Paisa Diya me "Isi waqt bhav kaato": aaj ka bhav bhara, 1 g fine, payment + Rate Cut record, paisa wahi, sona badla |
| Order bill (v181) | tayyar order (₹5,114, advance ₹1,000): Final bill ₹4,000 par baaki ₹4,000, ₹1,000 Cash jodo to ₹3,000; save par round off −114, kul ₹5,000, cashbook me sirf ₹1,000 |
| Order bill, grahak ko dena (v182) | tayyar order (₹5,114, purana sona ₹8,000): Cash diya ₹1,000 par baaki ₹1,886 khaate me; bill ₹5,114 hi, round off 0, cashbook OUT ₹1,000, deposits IN ₹1,886 |
| Order cancel ka hisaab (v183) | purana sona ₹8,000 rakha, charge 10% apne aap (₹511), ₹1,000 Cash: baaki khaate me, order cancelled |
| Voice kharcha (v184) | Settings > 🎧 Voice mode chalu (service, crash nahi), dabba khule, likh kar "kharcha chai 150 cash" → readback (save nahi), akele "haan" par save nahi, "save" par cashbook OUT ₹150 Cash Tea & Snacks note chai, "cancel" par kuch nahi |
| Quick Book hisaab | opening + girvi + bill ke baad Jama / Naame me farak ki chetawani na aaye |

## Jo yahan test nahi hota (asli phone par malik dekhe)
Asli phone ka look, Bluetooth earbud ka tap aur asli awaaz (Voice mode: sunna / bolna), camera / gallery se photo, Bluetooth / A4 / TSC printer, kanta (laptop), Google account chunna, Drive backup, Bharti Pro ka asli data (login ke baad ke page).
