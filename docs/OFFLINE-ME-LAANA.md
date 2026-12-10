# LIVE app ke badlav → OFFLINE app me laane hain

Ye list **LIVE (Firestore) app** ki chat ne banayi hai (4–6 Dec 2026), taaki **offline app** (`offline/` folder) wali chat wahi features offline me bhi bana sake.

**Offline chat ke liye niyam:**
- LIVE ka code dekhne ke liye: `git show <commit>`, ya root ke page (jaise `orders.html`) ko `offline/orders.html` se milao.
- LIVE me data Firestore helpers (`getAllItems`, `addItem`, `updateItem`, `getItem`, `getSetting`) se aata hai. Offline me jo helper hain unse badlo. Hisab ka tareeka (logic) wahi rakho.
- **Ulta mat karo:** neeche "❌ Hata diya" wale badlav offline me **nahi** laane.
- Har badlav ke saath commit no. hai. Woh LIVE repo ka hai, offline me copy-paste se pehle samajh lo.

---

## 1. Orders (`orders.html`) — sabse bade badlav
| Commit | Kya hai |
|---|---|
| 3b3d7f2 | Karigar ko diye **stone** record (pcs, wazan, desc), receive pe apne aap bhare, "stone kam karo" tick |
| 3183e1b | Karigar ko dete waqt **narration/note**, receive, parchi aur WhatsApp me dikhe |
| 0a913ec | Making ka khaana mobile pe chauda |
| ea55ebe | Order lete waqt stone **customer ka ya dukan ka**, dukan ke stone ka daam |
| ddd1513 | Order lete waqt **Net Wt** khaana, Gross apne aap (Net + Stone) |
| 3d0443c | Design photo ke liye alag **Camera** aur **Gallery** button |
| b262635 | Purana sona lena aasaan: sirf wazan, less, purity %, pure bhav (apne aap, badal sakte), amount apne aap |
| 7b84fa3 | **Final amount** khud likh sako (making apne aap adjust), purane sone me final amount (purity apne aap) |
| de7218a | Order detail me rangeen item aur purane sone ke card, item **size** khaana |
| 58eb2ec | Customer ki order **receipt print** dukan ke bill jaisi |
| 751b9b8 | Karigar ko dhatu dete waqt **custom purity %** |
| e1e0260 | Karigar ko sona **stock se** (melt bar / fine) do, stock se ghate |
| 8f1a755 | **Purana sona bina melt** karigar ko do, purity baad me bharo (andaaz purity sirf reference) |
| c7db93d | Order kholne pe **"Karigar ke paas"** dabba (karigar, tareekh, dhatu, source, stone, note) |
| 3d45d88 | Karigar khaate me **"sona diya"** aur **"maal aaya"** alag lines; order cancel pe karigar ka sona rakho/wapas lo; purity-baaki line |
| baab2b3 | Karigar ko sona **baad me / aur** do (Change Karigar se), kai issue track |
| cae423c | Customer WhatsApp saaf (ready / chalu / deliver), wa.me number theek |
| b61912f | `orders.html?open=<id>` se wahi order seedha khule |
| f5cd7c1 | **Bhav lock**: order ke din ka bhav fix ya delivery ke din ka; bill pe aaj ka bhav |
| f7ac726 | Order **delete** pe chetawani: karigar ke paas sona wapas nahi aayega, karigar khaate me rehta hai |
| b9e9f2d | Upar ke 4 bade dabbe (Active, Pending, Advance, Overdue) **hata diye** |
| b180794 + 1f5470f | **Receive (karigar se maal aaya):** har item me Gross / Stone / Net (Gross ya Stone badlo to Net bane, **Net badlo to Gross bane**, Stone wahi). "Actual Making" ki jagah **Karigar Ghat (Net pe, % ya +g) har item**. Neeche ka "Wastage (Total)" hata, kul ghat = items ka jod → karigar khaate me. Customer making order wali (yahan nahi badalti, bill pe badalti hai) |

## 2. Quick (`quick.html`)
| Commit | Kya hai |
|---|---|
| a18f6cb | Alag khaana **"Karigar ko Sona (Order)"**: karigar, order, customer; stock print page pe karigar table |
| e6173a0 | Order ka purana sona alag (advance vs purana sona), detail line me wazan/less/purity/order no; bill ke din judne wala purana sona |
| 7e09cc3 | Quick sale me **HUID** rakhe aur print kare |
| d7ff90b → a8b3eeb | **Jangad**: aaya Jama (left), gaya Nama (right), neeche "Jangad baaki" list (screen + print) |
| faf0ee7 | Khaane chhote, **khaali khaane chhupe** (button se dikhte), har khaane me entry ginti |
| 182a970 | **Print poora Hindi** (`hindi.js`): khaane, shabd, gehne, samay; customer/vyapari ka **Hindi naam**; jinka Hindi naam nahi wo English me |
| c6f0e1c | **Ghar Kharcha** khaana (Reports/Dashboard me dukan kharcha nahi ginta); bol ke kharcha (neeche 🎤 dekho) |
| 66379d3 | Mobile: Grand Tally phone pe upar-neeche |

## 3. Reports (`reports.html`) — poora naya (3e91db0, 83709d8)
- Tabs: **Saar** (tareekh ke button: Aaj, Kal, 7 din, Ye mahina, Pichhla mahina, Ye saal), **Mahine ka Saar**, **Bikri Register**, **Paisa Kahan Hai**, **CA / GST**, **Aur Hisab** (links).
- Sahi hisab:
  - Bikri = bill ki maal ki keemat. Normal bill: `grandTotal + oldGoldDeduction`. Order bill: `grandTotal`.
  - Order lene ke din ki raqam bikri me **nahi** judti.
  - Purana sona **ek hi baar** ginna.
  - "S box" / ₹1500/g se sasta maal = **chaandi**.
  - Tareekh India time (IST) se.
- CA CSV me invoice no, PAN, HSN 7113, CGST/SGST. Jobwork entries **nahi** jaati.

## 4. Sales (`sales.html`)
| Commit | Kya hai |
|---|---|
| 97ccee3 + 856cc34 | Custom item: **Sona/Chaandi aur purity tick button** (Custom % bhi); item naam me haal ke 5 naam + type karte hi suggestion. **Sirf naam**, karat nahi; chuni hui metal ke hi; chunne pe purity nahi badalti |

## 5. Customers (`customers.html`)
| Commit | Kya hai |
|---|---|
| 182a970 | Form me **Hindi naam** khaana (andaaz apne aap) + "अ Hindi naam bharo" list |
| 95e6ce2 | **Kaam yaad rakho** → pipeline me (reason "Kaam (Yaad)", kab tak, "✓ Ho gaya"); Dashboard pe late/aaj/kal |
| 04b912b | 360 → Dues → **Receive Due** wahin chhota dabba (raqam, mode, date). Bill edit pe **nahi** jata. Cashbook me "Purani Udhari Jama" |
| 4a665d3 | **View Bill** chhote dabbe me (`bill-view.js`, edit nahi); Manage → wahi order/girvi/scheme/deposit seedha khule |

## 6. Khata / Deposits (`deposits.html`) — 9aed3c1
- "Correction" se Jama ho aur bill baaki hon → **bill me adjust** (purana bill pehle, cashbook me nahi). Bill ke `payments` me `{mode:'Correction'}`, deposit pe `appliedToBills`.
- Header me asli Net lena.
- Customers/Dashboard me adjust hua correction dobara nahi ginte.
- `deposits.html?cust=<id>` se khaata seedha khule.

## 7. Baaki pages
| Commit | Page | Kya hai |
|---|---|---|
| 5108786 | merchants | Purity-baaki sona khaate me + "PURITY BAAKI" line |
| 7742d75 | settings | Backup me employees, salary, leaves, daybook_closures, jangads; doc id se restore |
| 139babf | settings + quick | **Security PIN** (hash me), Settings se badlo |
| cfbff06 | index | Roz pehli baar **aaj ka bhav** puchhe |
| b1d6a77 | schemes | Redeem theek |
| 7e09cc3 | db.js | **Chetawani (sirf warning):** ek din me ₹2 lakh cash, ₹2 lakh+ pe PAN, HUID bina gehna |
| a838e94, acc0a44, 1e951f9, 89ead89 | jangad.html (naya) | **Jangad page:** diya/liya, wapas/rakh liya, parchi, WhatsApp, chaandi bhi, bina stock maal |
| 4a665d3 | oldgold, loans, schemes | `?open=<id>` se seedha khule; purane sone ka bill chhote dabbe me |
| 43a47f6 | sab | Sidebar ke **har icon ka alag rang** (`menu-colors.css`) |
| 66379d3 | sab | **Mobile:** card screen se bahar na jaye: `minmax(min(340px,100%),1fr)`; Quick tally, Daybook, Settings, Girvi badge |

## 8. 🎤 Bol ke kaam (offline me dhyan se)
- Files: `voice-hub.js` (ek 🎤 button kone me), `voice-kharcha.js`, `voice-customer.js`, `hindi.js`.
- Kaam: **bol ke kharcha**, **dhoondo** (girvi/udhar/order), **naya customer**, **kaam yaad rakho**.
- ⚠️ Phone ka bolne wala system (Chrome) **internet maangta hai**. Internet na ho to sirf "likh ke" wala raasta chalega, wo bhi rakhna.

## 9. Android app (`android-app/`, `android-bridge.js`)
- LIVE website ko WebView me kholta hai. Offline app ka APK alag sochna padega (offline files app ke andar `assets` me).

## 10. Karigar hisab, Metal Daybook, Langadi, Photo (8-9 Dec)
| Commit | Page | Kya hai |
|---|---|---|
| d400f24, e37a36e | quick, rojmail, cashflow, quick2 | Karigar khaate ki Jobwork lines (Sona Diya / Maal Aaya) na stock me, na "Payment Aaya / Vyapari" me |
| 8de25af | quick | Naya khaana **"Karigar se Maal Aaya (Order Jama)"**: har order ki ek line, tunch (92+4), fine; purity baad me bhari to diye sone ka note; print me bhi |
| a4bfc69, 3dc70d6 | quick, quick2, rojmail | **Computer stock ke bahar ka maal**: bill me CUSTOM item, aur vyapari/karigar ko diya-liya sona jisme stock item nahi chuna - stock/tally me nahi, alag peela dabba |
| be52251, 0a914f8 | quick | **Metal Daybook jama-nama**: left Opening + Aaya, right Gaya + Closing; opening = pichle lock ka closing (+ beech ke bina-lock din), closing = inventory; har khaane me Jama/Nama aur farak ⚠️ |
| 0a914f8 | quick | Order ka purana "Metal Issue/Recv" (order ki tarikh pe) naye orders me band; chandi ki kharidi sone me nahi |
| f0edfe0 | quick, quick2, inventory, purchases | **Langadi = galaayi bar + Fine (99.5/99.9)**; kharida **MIX** maal dukaan stock me. MIX **neela**, Fine **sunehra**; dono default category (delete nahi). Purane lock (metalRule 2 se pehle) ka metal us din ke langadi stock se baanta |
| 319659d | inventory | Pehla tab **"Sab Gold"**: Tagged, Loose, MIX, Fine/Langadi, Order maal hisson me + Purana Sona (Old Gold Box) + kul sona |
| 763d80b | customers, loans | **4 akshar likhne par hi** customer / girvi dikhe, "Sab dikhao" button; data ek saath (parallel) |
| 78da254 | orders, repairs, loans, settings, `photo-store.js` | **Photo alag khaana `photos`**: order design / repair / girvi photo alag, record me sirf `designThumb` / `imageThumb` / `photoThumb`; Settings me "Photo alag karo (ek baar)"; backup me `photos` |
| 158fe1e | db.js + orders, repairs, schemes, sales, purchases, merchants, oldgold, cashflow, daybook, customers, quick | **Naye record ko chhota number** (purane jaise the): `db.js addItem` me `_assignShortNo` - order `ORD-INV004`, repair `ORD-INVR001`, girvi `loanNo`, BC `schemeNo` (BC-1), kharidi `purchaseNo` (PUR-1), vyapari `merchantNo` (V-1), galaai `batchNo` (MLT-001). Cashbook entry me `schemeId` / `purchaseId` / `orderId` se link. Customer profile me bill no. |
| 158fe1e | android-bridge.js | Desktop-site laal patti hata di (user ne mana kiya) |
| 4047c56 | `bill-print.js` + settings, sales, quick, index | **Bill Print Format (A4)**: Settings me Gold / Silver alag format (bill naam, purity: jaisi / sirf Silver-22K / na dikhaye, column on/off, rate g/kg, wazan 2/3 dashamlav, making, barcode, URD, T&C panna) + dukaan ka pata/GSTIN/T&C; 'Namuna' preview; teeno page ka bill ek module se (setting key `bill_print_format`) |
| 018bfc5 | bill-print.js, sales, quick, index, db.js | **HUID bill banate waqt**: sone ka item (2 g+) bina HUID ho to save se pehle dabba (bhara HUID bill + inventory me); sirf jab Settings -> Gold bill me HUID tick chalu; db.js ki HUID wali baad ki chetawani hatayi; bill me HUID column tabhi jab kisi item me HUID ho |
| 918e896 | **naya `kaam.html`**, `kaam-badge.js` (sab pages), customers, index, settings, menu-colors.css | **Kaam & Yaad page**: Late / Aaj / Aage / Bina tarikh, Ho gaya (30 din); customer ka kaam (customer.inquiries) + dukaan ka kaam (naya khaana `kaam`); Ho gaya / Kal pe / +1 hafta / Note / WhatsApp / Badlo / Hatao; sidebar me button + laal ginti; Customers ka Pipeline tab -> kaam.html; `customers.html?open=id`; Dashboard 'Dhyan Dein' me dukaan ka kaam bhi; backup me `kaam` |
| 8e642a7 | android-app (1.1), kaam-badge.js | **Phone notification** (sirf APK): roz 11 baje aur 5 baje aaj ke + late kaam; `AndroidInterface.setKaamReminders(json)`; offline app ka isse lena-dena nahi |
| f206897 | orders.html, quick.html | **Chandi ka order**: naya order me 🟡 Sona / ⚪ Chandi chunaav (`o.metal`, `item.metal`); purity Silver 99.9 / 92.5 / Settings ki custom; bhav = rateSilver/1000 × purity; making 25%; chandi me purana sona section band; list me CHANDI badge + Sab/Sona/Chandi filter; karigar ko sirf chandi ka stock; khaata `m.silverBalance`, jobwork purchases `metal:'Silver'`; bana maal `SIL-ORD` barcode, `metal:'Silver'`; bill item `metal:'Silver'` (Silver bill format); Quick: karigar line pe 'Chandi', sone ke stock page se bahar |
| 98a306d | orders.html | **Ek order me sona + chandi, kai karigar, ek saath bill**: har item ka apna dhatu (`item.metal`), order `metal` = Gold/Silver/Mix; karigar ko dete waqt item tick (ek baar me ek dhatu) - kuch hi item diye to naya hissa order (`parentOrderId`, `partNo`, `invoiceNo` = `ORD-INV012-2`, advance/purana sona main pe); hisse ka `metal` = karigar wala dhatu; bill: main order + tayyar hisse ek sale me (`orderIds`), hisse pe `billedWithOrderId`, `billedSaleId`; main cancel/delete pe baaki hisse ek-ek karke; hisse ki photo `designFromOrderId` se |
| 2dfaa1d | db.js, login.html, settings.html, sales.html, loans.html, quick.html, bill-print.js, android-app (1.2 + Bharti Sales) | **Salesman app**: login `mobile@bhartisales.in` (Settings > Salesman se banta, settings `salesmen` + `salesmen_active`); db.js me salesman ko sirf sales.html/loans.html, baaki page par wapas bill; padhna/likhna sirf zaroori collection, delete band; har naye record pe `salesmanName/salesmanEmail`; bill: bhav/GST fix, making 12%/25% se kam nahi, discount/round-off/udhaar band, sirf apni aaj ki sale; loan: dekhna + sirf CASH aaj ki date me jama (`payments[].by`), poora band/naya/edit/delete band; Quick me 'Salesman ne aaj liya' box; bill pe 'Salesman: naam'; Firebase rules text Settings me; Android flavor `sales` (com.bharti.jewellers.sales, BhartiSales.apk) |
| 0c06995 | schemes.html, thermal-print.js (naya), repairs.html, loans.html, settings.html, android-app 1.3 (BtPrinter.kt) | **Purani BC (diary se)**: create modal legacy mode, mahine tick, ledger `status:'paid', mode:'Purana (Diary)', paidDate = mahine ki tarikh, legacy:true`, scheme `isLegacyImport`, cashflow entry NAHI; undo legacy pe cashflow nahi, undo sabse aakhri paidDate wala. **Thermal receipt**: thermal-print.js canvas -> ESC/POS raster (58/80mm, localStorage `bj_thermal_v1` per phone), app me `AndroidInterface.btState/btAskPerm/btPaired/btPrint`, Chrome me RawBT intent; Repair receipt (jama/delivery), Girvi receipt, Girvi jama receipt; Settings me Thermal Printer card |
| f74fa4b | orders.html, repairs.html, thermal-print.js | **Karigar slip 58mm**: Order aur Repair ki karigar issue slip thermal printer par (order: items, size, purity, wajan, diya metal/fine, stone, note, design photo dither, karigar sign; repair: saman, kaam ka metal, customer ka + dukaan ka metal, kul); computer par purana A4. thermal-print.js me `img` (Floyd-Steinberg) aur `sign` block. Customer order receipt nahi badli |
| cd0e399 | schemes.html, quick.html, thermal-print.js | **BC paisa wapas**: Manage Ledger me 'Paisa wapas do' (chalti BC: sirf jama; poori BC: bonus ke saath / bina bonus; rakam kam karke kaat), Cash/UPI/Bank; cashflow OUT `Scheme Cash Return` (+ bonus alag `Scheme Bonus Expense` usi mode me); scheme `status:'redeemed', redeemType:'cash', cashReturn{}`; 'Wallet se paisa wapas' -> `Scheme Wallet Cash Return`, `cust.bcBalance` kam, `scheme.walletReturns[]`; receipt (customer sign); Quick BC Out label 'Paisa wapas'/'Bonus'; thermal row: lamba value neeche |
| b46f51d | quick.html | **Quick entry layout**: baayein rakam + cash/bank split, daayein poora naam (katta nahi, wrap) aur uske neeche kaam/wajan; '|' nishaan hataye; print waisa hi |
| a2756ac | crop-tool.js (naya), loans.html | **Girvi photo crop**: naya loan / purane loan me photo / bulk - photo lete hi crop screen (kone kheencho, dabba khiskao, ⟳ ghumao, poori rakho, dobara lo); crop ke baad compress. `BJCrop.open(fileOrDataUrl, {onRetake})` |
| b52affa | loans.html, thermal-print.js | **Girvi dukaan slip**: naya loan banate hi apne-aap thermal slip (Quick jaisa: baayein rakam + ______/., daayein naam Hindi bada + English chhota, saman-wajan Hindi + English, tarikh dd/mm/yy, neeche gahne ki photo); customer receipt wahi bina photo; ledger me 'Dukaan slip' button; `BJThermal.hindi()` (Google Input Tools, na mile to apna niyam + gahno ke naam), `entry` block, `raw` print |
| cced9de | loans.html, thermal-print.js | Girvi slip: rakam ke neeche ki line hatayi; sirf naam Hindi+English, saman sirf Hindi + wajan English ('5 GM'), saman ke naam se wajan (5GM) hataya; photo chhoti; photo print: contrast khinchao + ujla + Atkinson bindu (karigar slip ki photo par bhi) |
| ce16e3d | android-bridge.js, bill-print.js, orders.html, quick.html, settings.html, android-app (A4Printer.kt, BjIpp.java, android/print/BjPdfMaker.java, MainActivity.kt) | **A4 WiFi printer seedha (Brother HL-B2080DW, APK 1.4)**: Settings me "A4 Printer (WiFi)" card - printer dhundo (mDNS _ipp._tcp) ya IP se jodo, Test Print (namuna bill); setting phone ki localStorage `bj_a4_v1`. Sales bill (bill-print.js printBill), Order receipt / karigar A4 (orders triggerAppPrint) aur Quick Day-End Milan ke baad Day Book (doPrintRojmel) ab `bjPrintA4()` se: WebView print -> chupke se PDF -> PWG raster (ya AirPrint URF / PDF) -> IPP 631 par printer, koi print screen nahi. Na chale to apne-aap purani print screen. IP badle to naam se dobara dhundh ke nayi IP save. Salesman app ki patti me "🖨️ A4" button. Offline (browser) me kuch nahi badla: wahan window.print hi. android-bridge.js v=4, bill-print.js v=4 |

⚠️ Offline me photo: offline app ka data apna hai. Agar wo LIVE se data leta hai to `designPhotoRef / imageRef / photoRef = true` wale record me photo `photos` khaane se lani padegi (`kind_refId`, jaise `order_design_123`).

## ❌ Hata diya — offline me MAT laana
- 0a227de: Order detail ki compact ek-line rows (revert)
- 5289b35: Karigar Report page (hata diya, e6c90a1)
- 218cc97: Customers "Open Khata" (revert, 073b40b)
- Customers ka alag 🎤 button aur Quick ka bada baingani "Bol ke kharcha" button (ab sirf ek 🎤, cc3a485)
