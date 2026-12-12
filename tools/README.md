# offline app apne-aap banta hai

`offline/` ab haath se nahi banayi jaati. LIVE app ki file se **script** banati hai.

## Kaise

```
python3 tools/build_offline.py          # offline/ bana do
python3 tools/build_offline.py --check  # sirf batao kya badlega
```

GitHub par ye apne-aap chalta hai: LIVE ki koi `.html` / `.js` badlo →
`sync-offline.yml` chalta hai → `offline/` banta hai → JavaScript check hota hai →
commit hota hai → APK ban jata hai.

## Niyam (har page par ek jaise)

| LIVE me | offline me |
|---|---|
| firebase ke 3 script | hata diye |
| `db.js?v=NN` | `db.js` (IndexedDB wala) |
| fonts.googleapis.com | `assets/poppins.css` |
| cdnjs font-awesome | `assets/fa/css/all.min.css` |
| cdn.jsdelivr JsBarcode | `assets/JsBarcode.all.min.js` |
| — | `manifest.json`, `ns.js`, `license.js` sabse upar |
| — | `mobile-fix.css`, `ui.css`, `ui.js` |
| "Bharti Jewellers" likha hua | `bjName()` / `bjFileName()` / `bjCity()` |

## offline ki apni file (script inhe kabhi nahi chhuti)

`db.js` `ns.js` `license.js` `license-config.js` `license.html` `ui.js` `ui.css`
`mobile-fix.css` `dash.css` `sw.js` `manifest.json` `voice-hub.js`
`settings.html` `login.html`

> `settings.html` aur `login.html` me offline ka bahut apna kaam hai (dukaan ki
> jaankari, password login, license, encrypted backup). LIVE me ye badlein to
> **haath se milana padega** — script inhe nahi chhuti.

## Patch (offline ke apne tukde)

`tools/offline_patches/<file>.json` me likha hai kya jodna/badalna hai:

- `quick.html` — dabbo ka popup system + `act=` shortcut
- `loans.html` / `merchants.html` / `purchases.html` — `act=` wala popup mode
- `sales.html` — Quick se print ka handoff
- `index.html` — neeche `+ IN` / `− OUT` ki patti
- `bill-print.js` — bill ke default Settings se (kisi aur dukaan ki jaankari nahi)

**Patch na lage to script rukti hai aur batati hai** — chupchaap toota hua app
nahi banati. Aisa tab hota hai jab LIVE me wo hissa badal jaye; tab patch ka
`find` theek karna padta hai.

## APK kab banta hai

- LIVE badla → `sync-offline.yml` → offline bana → **wahi APK bulata hai**
- `offline-apk/` (Android ka code) badla → APK seedha banta hai
- Haath se: GitHub → Actions → "Offline APK banao" → Run workflow

`offline/` ab script banati hai, isliye uspar APK ka trigger nahi lagaya —
warna ek hi badlav par APK do baar banta tha.
