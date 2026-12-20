# Bharti Pro — native Android app (Kotlin + Jetpack Compose)

Ye Bharti Jewellers ki website (repo ki root me `*.html`, `db.js`) ka **native Android** roop hai.
Data wahi Firebase project (`thegoldflow-c0826`) — app aur website dono ek hi data padhte/likhte hain.
Malik ki boli: Hinglish. Design: kaala header + sunehra "BHARTI JEWELLERS" + safed compact card (website jaisa, aur premium).

## Branch, build, APK
- Saara kaam **`native-app` branch** me. `main` (live website, GitHub Pages) ko mat chhedo.
- Push karte hi `.github/workflows/native-apk.yml` APK banata hai aur Release `native-latest` me daalta hai:
  https://github.com/bhartikharghar-pixel/bharti/releases/download/native-latest/BhartiPro.apk
- Har release par `app/build.gradle.kts` me `versionCode` / `versionName` badhao.
- applicationId `com.bharti.jewellers.pro` (purana WebView app `com.bharti.jewellers` alag hai, saath chalta hai).
- Release build minify hota hai; `proguard-rules.pro` me web bridge aur `android.print` keep hai.

## Dhaancha (app/src/main/java/com/bharti/pro)
- `MainActivity.kt` — login gate, NavHost routes, neeche ki patti (Home, Sales, Order, Girvi, Menu), daayein se sidebar.
- `data/Repo.kt` — Firebase init, login (Malik email / Salesman `<mobile>@bhartisales.in`), `live(collection)` snapshot flows, `setting(key)`.
- `data/Calc.kt` — website ke hisaab hubahu: passbook/balance (index.html), girvi byaaj (loan-engine.js), stock tab aur silver pehchaan (inventory.html), mahine ka kharcha (isExpenseFlow).
- `data/BillWriter.kt` — naya bill (sales.html saveSale ka naya-bill hissa + updateStockStatusInternal), naya customer.
- `data/Writer.kt` — paisa likhna (cashflow). db.js ke niyam: id = Date.now(), Cash Milan **day-lock** (settings/cash_milan_history) par agle khule din 00:05.
- `data/Fmt.kt` — ₹ Indian format, date parse (ISO / YYYY-MM-DD).
- `data/Ledger.kt` — website ke hisaab hubahu: `StockDay` (stockledger.html slComputeDay), `Rep` (reports.html calc + renderPaisa), `DayCash` (daybook.html cashflow hissa), `QuickCash` (quick.html rokad: pichhle lock ke snapshot se), `Huid` (huid-box.js niyam), `RateCutCalc`.
- `data/OfficeWriter.kt` — Rate Cut (merchants + purchases + rate_cuts), HUID save, Settings (gold_rates + shop_public/info, billing_defaults, security_pin, salesmen). Non-cashflow day-lock = sirf locked din.
- `data/QuickDay.kt` — quick.html ka poora din-snapshot hubahu (rokad + adjust entry, uchina, sona Net/Old/Mix, snapMetal/langadi). `MilanWriter.kt` — Cash Milan lock / auto-lock / PIN unlock (settings/cash_milan_history transaction me). Website ke asli quick.html code ko node me nakli DOM ke saath chala kar mila sakte ho.
- `ui/screens/Forms.kt` — FField, FChips, FButton, DayBar, DateBtn, presets.
- `ui/theme/Theme.kt` — rang (`C.*`), Poppins font. `ui/components/Components.kt` — Glass card, BrandHeader, TopBar, Seg, SearchBox, Pill...
- `ui/screens/*` — har page. `Nav.web(page)` = jo page native nahi, wo `web/WebPageActivity` me website se (auto-login, print, BT/A4 printer, camera, voice).

## Kaun sa page native hai
| Page | Haal |
|---|---|
| Login, Home/Dashboard, Passbook | native |
| Money IN/OUT | native: Kharcha, Bank me jama/nikala, Others, **Customer Udhari jama** (purane bill → udhari diya → advance), **Customer Deposit**. **Vyapari se/ko**, **Staff Salary**, **Customer Udhari Diya**. Home par Pending Udhari dabao = collect. Quick sale / naya vyapari / gold wala vyapari hisaab → website |
| Sales | native: History · Baaki list + bill detail + **Naya Bill** (barcode item, making/GST, payment, stock ghatana, MMYY bill no, **Old Gold exchange** (`OldLine` = addExchangeToCart hubahu: gross/stone, purity %, 24K/999 bhav, minus round figure P/R; old_gold BUY "POS Exchange"; total minus ho to grahak ko wapas = "POS Refund (Payout)"). **Bill print** (`BillPrintScreen`: website ka hi bill-print.js offscreen WebView me + Settings ka bill_print_format → Print (Android print / PDF), seedha A4 WiFi printer (localStorage bj_a4_v1, A4Printer), WhatsApp PDF). Custom item / BC wallet / zyada paisa (advance) / bill edit → website |
| Order | native list + detail (grahak ka naam customers se), **Naya Order** (`NewOrderScreen` + `data/OrderWriter.kt` = saveJob hubahu: items sona/chandi, stone, making, purana maal, GST, round off, kai advance), **Advance / payment jama** (addAdvance), **Karigar ko do** (naya assign: stone, note, sona/chandi bahar se / Old Gold Box / stock fine-bar) aur **Maal aaya** (har item gross/stone/touch/ghat, stock me ORD-MTM / SIL-ORD tag, karigar khaata + Jobwork purchases, unfix/fix + cash/UPI) — `data/KarigarWriter.kt` (confirmAssignOrder / confirmReceiveOrder / rKgSave hubahu), **Bill banao** (Ready order: wazan/bhav/making badlo, discount, GST, Final liya/diya → round off, payments, zyada advance Cash/UPI/khaate me; sale bill + stock sold + purana sona) — `data/OrderBillWriter.kt` (makeBillEditItem / confirmFinalBill hubahu). **Design photo** (`OrderDesign.kt` = setOrderDesign hubahu: photos/order_design_<id> + designThumb; dekho / camera / gallery / hatao), **Karigar badlo / aur sona do** (`KarigarWriter.change` = confirmAssignOrder isChange hubahu: purane karigar ka diya maal khaate me naam "Karigar badla", karigarHistory, aur sona dene par purity milakar). Stock se item / hissa (split + ek saath bill) / bill me extra stock item / purana maal badalna → website. **Cancel** (`CancelSheets.kt` + `data/CancelWriter.kt` = confirmCancelOrder hubahu: advance tak paisa wapas Cash/UPI "Job Cancel Refund", karigar ka sona paas rahe (khaate me naam) ya wapas (Old Gold Box / stock), stock se liya item wapas, karigar ka aaya maal naye tag se stock, purana sona wapas tick). Hisse (parts) ek-ek karke |
| Girvi | native: 4 dabbe, grahak ke hisaab se list, loan detail + byaaj, **Jama / Chhudao / Top-up**, **Naya Girvi** (`data/LoanEngine.kt` = loan-engine.js hubahu). Photo / naya customer → website |
| Stock | native: tab, category patti, item detail. Tracking/Restore/Remove/Tag print → website |
| Customers | native list + detail |
| Merchant (Vyapari) | native: list (stored balance/goldBalance/silverBalance; >0 = Dena), detail len-den, Paisa diya/mila, **Sona / Chaandi hisaab** (`SettleSheet` + `data/SettleWriter.kt` = payMerchant hubahu: aaya/gaya, paisa + wazan × purity, stock ka fine/MIX/BAR maal do (poora = sold, thoda = ratio se ghatao), unfixed ya bhav se fixed, purchase se jodo). Poora paper khaata / mismatch / clear / purani entry → website |
| Repair | native list (orders jobType=Repair) + detail + **Naya Repair** (`NewSheets.kt` + `data/RepairWriter.kt` = repairs.html saveJob hubahu: grahak purana/naya, sona/chaandi purity, andaazan extra maal/bhav/majduri, advance Cash/UPI → "Repair Advance", ORD-INVR no), **Karigar ko do** (dukaan ka fine sona/chaandi stock se, khaata Jobwork row + goldBalance), **Maal aaya** (bana/kachcha wapas, ghaat chhoot %/gram, majduri + abhi diya, RAW-RET stock), **Bill karo** (bhav/majduri, dete waqt wazan, payments, zyada advance wapas) — `data/RepairFlow.kt` (confirmAssignOrder / confirmReceiveOrder / confirmFinalBill hubahu). Advance = "Repair Payment". **Cancel** (repairs.html confirmCancelOrder hubahu: refund, karigar ke paas ho to khaata "Repair Cancel" + dukaan ka sona stock me wapas). Photo / karigar parchi / receipt print → website |
| Old Metal (UR) | native list (old_gold type BUY) + **Box me sona/chaandi** (loadOldGoldLedger hubahu: POS exchange + order ka purana maal + seedhi kharid − melt − karigar), **+ Kharido** (saveDirectPurchase: 5% kam bhav, chaandi me touch % zaroori, "Old Gold/Silver Direct Purchase"), **Refinery** (`OldMetalSheets.kt` + `data/OldMetalWriter.kt`: box se bhejo → bar aaya (BARGLD/BARSLV stock, ghaat, kharcha "Refinery Charges (Tighal)") → tounch), seedhi kharid dabao = hatao (cashbook bhi). Bar bechna = Vyapari > Sona/Chaandi hisaab (stock se BAR) |
| BC Scheme | native list (Chalu/Matured/Band, kist dabbe) + **kist jama** (chalu scheme dabao; `data/SchemeWriter.kt` = payInstallment hubahu: kai kist ek saath, Cash/UPI/Bank, 11 bhari to bonus + Matured). Nayi scheme / undo / redeem / wapsi → website |
| Staff (Employees) | native list + is mahine diya/baaki, dabao = salary do. Chhutti / naya staff → website |
| Kaam & Yaad | native (`KaamScreen` + `data/KaamWriter.kt` = kaam.html hubahu): Late/Aaj/Aage/Bina tarikh, **Ho gaya**, wapas kholo, Kal pe / +1 hafta, note, **Naya kaam** (grahak: purana ya naya, kis liye, budget / dukaan ka kaam), ✏️ **badlo / hatao** (saveForm / del hubahu) |
| Dues & Deposit | native: Udhari diya (lena) + Advance (IN−OUT). Poora milan → website |
| Cashbook | native: saari entry, samay/IN-OUT/Cash-Bank filter. Cash Milan → Quick Book |
| Jangad | native list (Diya/Liya, sona+chaandi wazan) + detail: **Wapas aaya / Wapas diya**, **Humne rakh liya** (`data/JangadWriter.kt` = closeItem hubahu, inventory onJangad saaf). **Naya Jangad** (saveNew hubahu: Diya = stock se + haath se, Liya = haath se; JNG-/JNL- no, stock par onJangad). **Unhone rakh liya** (`JangadSellSheet` = saveSell hubahu: vyapari chuno, touch %, fine khaate me ya bhav kaat do (Rate Cut purchase + rate_cuts), abhi mila Cash/UPI (merchant_payments IN + cashflow "Merchant Settlement"), stock sold). Parchi / WhatsApp → website |
| Purchase | native list + **Nayi Purchase** (`NewPurchaseScreen` + `data/PurchaseWriter.kt` = savePurchase hubahu: vyapari (Gold/Silver/Both), Fixed/Unfixed, category (MIX/bulk = LOOSE tag, warna har piece ka barcode), purity + touch, wastage %/gram, 100/99.5 bhav, making/other/GST, parchi ka fine/total, Cash/Bank diya, discount; stock + khaata + cashbook). Purchase dabao = detail + **Delete** (deletePurchase hubahu: bika item / Rate Cut / Jobwork / locked din par mana; cashflow, stock (bulk se wazan ghatao), khaata ulta). Photo / edit / tag print → website |
| Quick Book | native: din ki rokad, uchina, sona Net/Old/Mix, IN/OUT list, Paisa aaya/gaya, **Cash Milan** (note gin kar Save & Lock, kam/zyada adjust entry, PIN se Unlock), khulte hi pichhle din **auto-lock** (website jaisa, sirf taaza data par). **Uchina** (`UchinaSheet` + `data/UchinaWriter.kt` = addUchinaEntry / applyUchinaReturn hubahu: settings/rokad_uchina_list, naam se jode, wapas = Security PIN + poora/kuch hissa, locked din par mana). **Quick Sale** (`QuickSaleSheet` + `data/QuickSaleWriter.kt` = executeQuickSaleFromUniversal + recalcQuickSaleForward hubahu: stock se / haath se, aaj ka bhav (getTodayPerGramRate), making %, GST, "Ye rakam lo" ya apni rakam (making ulta nikle), URD purana maal (purity apne aap), grahak / Walk-in, Cash + UPI; bill "MMYYn-QS", cashflow "POS Sale"). Print → website |
| Daybook | native: Rojmel (Jama/Nama khaane, opening/closing cash+bank) + Sona / Chaandi stock (inventory match). Metal aamne-samne / print → website |
| Reports | native: Saar, Mahina, Bikri Register, Paisa Kahan Hai. CA / GST Excel → website |
| Stock Ledger | native: din-ba-din category opening/aaya/gaya/closing, metal + category filter |
| HUID | native: karat summary, dhoondho, **HUID bharo** (salesman sirf khaali). Photo → website |
| Atki | native: is app ki pending writes, bhejo / hatao (clearPersistence + restart). Website pages ki atki → atki.html |
| Rate Cut | native: history + **naya Rate Cut** (Sona→Paisa, Paisa→Sona, 99.5/Pure) |
| Settings | native: sona/chaandi bhav + custom purity, billing default, salesman chalu/band, **naya salesman** (`SalesmanWriter` = smAdd hubahu: alag FirebaseApp "smCreator" se login banta hai, malik ka login nahi badalta; pehle hataya login dobara chalu), salesman photo chalu/band, Security PIN. Bill print format / printer / WhatsApp / shopping page / restore → website |

## Niyam
- Koi bhi likhne wala kaam website ke code (`sales.html` saveSale, `index.html` saveUniversalEntry, `db.js` addItem) se hubahu milao — field naam, id, category text, day-lock. Asli dukaan ka hisaab hai.
- Website (`main`) me naya niyam aaye to yahan bhi lagana padta hai — app apne aap nahi badalta.
- Build yahan nahi hota (Android SDK nahi); push karke Actions dekho. `gh` login na chale to public API se: `curl -sL https://api.github.com/repos/bhartikharghar-pixel/bharti/actions/jobs/<job_id>/logs | grep "e: file"`.
- JS `parseFloat(x.toFixed(d))` ke liye `jsFixed(x, d)` (Ledger.kt) lo — `String.format` 21.6135 ko 21.614 karta hai, browser 21.613.
- Local compile (stub ke saath, Android wali files chhod kar): `JAVA_OPTS=-Xmx3g kotlinc stub/*.kt stub/flow/*.kt <data/*.kt bina Repo|Gemini|AiPrompts|OrderSlip|Xlsx|GstReport>`. Bina -Xmx3g OutOfMemory aata hai aur error chhup jaata hai — EXIT code zaroor dekho.
- `data/*.kt` ka hisaab bina Android ke `kotlinc` se compile karke website ke JS se mila sakte ho (random data dono me chala kar numbers compare).
