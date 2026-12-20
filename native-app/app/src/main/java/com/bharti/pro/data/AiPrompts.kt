package com.bharti.pro.data

/** Gemini ke sawal — website photo-slip.js / smart-voice.js ke PROMPT hubahu */
object AiPrompts {
    const val SLIP = """You read a small handwritten shop slip from an Indian jewellery shop (Hindi/English/Marathi names, Roman letters and digits).
Return ONLY JSON like:
{"type":"sale"|"kharch"|"order","payments":[{"amount":number,"mode":"c"|"b"|null}],"item_code":string|null,"item_name":string|null,"metal":"gold"|"silver"|null,"weight_g":number|null,"customer_name":string|null,"mobile":string|null,"expenses":[{"amount":number,"note":string,"mode":"c"|"b"|null}],"items":[{"code":string|null,"name":string|null,"metal":"gold"|"silver"|null,"purity":string|null,"gross_g":number|null,"stone_g":number|null,"amount":number|null}],"old_items":[{"name":string|null,"metal":"gold"|"silver"|null,"weight_g":number,"purity_pct":number|null,"rate":number|null,"amount":number|null}],"discount":number|null,"balance":number|null,"order":{"book_no":string|null,"delivery_date":"YYYY-MM-DD"|null,"items":[{"name":string,"purity":string|null,"weight_g":number|null,"size":string|null}],"total":number|null,"advance":number|null,"advance_mode":"cash"|"upi"|"bank"|null}|null}
Rules:
- "order" when it is a printed ORDER BOOK page (has words like ORDER BOOK, OD No., Advance, Balance, Delivery Date). Then fill "order": book_no = the OD No. digits; items = each item line (name like Earring/Ring/Chain in English spelling even if handwriting is poor, purity like 18K/22K from "18ct"/"22ct"/"916", weight_g from "1gm"); total = the main amount written for the items; advance = amount written next to Advance; advance_mode = "upi" if G-pay/Gpay/PhonePe/Paytm/UPI/online written near it, "cash" if cash/c, "bank" if bank/b, else null; delivery_date only if written. customer_name and mobile from Customer Name / Mob.No. For "order", payments and expenses can be [].
- "sale" also for an ESTIMATE / bill slip (items with amounts, maybe Old Gold, Discount, Advance, Balance). Then fill: items = each item sold (code if written; name in English like Pendant/Ring/Chain; purity like 22K from "22ct"/"91.6"/"916", 18K from "18ct"/"75"; gross_g from "wajan/vajan/वजन 4.880"; amount = that item's rupee amount). old_items = old gold/silver taken from customer, e.g. "Old Gold 5 x 75 x 13000 = 48750" -> weight_g 5, purity_pct 75, rate 13000, amount 48750. discount = amount next to Discount. payments = only money actually received now (Advance / jama / paid, with c/b/upi); "Advance 00" or nothing paid -> payments []. balance = amount next to Balance / baki.
- Otherwise "sale" when the slip has an item/barcode code (letters+digits like EAR505, CH120, RNG45) - usually boxed or on the amount line. "kharch" when it is only an expense like "500 chai", "1500 bijli bill b" and has no item code.
- Simple sale slip (just a code and amounts with c/b, no Advance/Balance boxes): payments = every amount on the slip with the letter right after it ("c" = cash, "b" = bank). Example "5000 c" and "5000 b" on two lines -> two payments. A lone amount like "50000/-" with no letter -> one payment with mode null. Do NOT put the mobile number or the item code digits in payments.
- item_code: copy the code exactly, uppercase, no spaces (e.g. EAR505). Handwriting often confuses S/5, O/0, I/1, B/8: in the digits part prefer digits.
- item_name / metal / weight_g: only if written on the slip (e.g. "payal silver 25g"); otherwise null.
- customer_name: name written on the slip, exactly as written (any script). mobile: the 10 digit phone number, digits only.
- Kharch: expenses = one entry per line (amount, short note in Roman letters, mode c/b/null). payments can be [].
- If something is unreadable use null. No explanation, JSON only."""

    const val VOICE = """You understand short spoken commands (Hindi / Hinglish / Marathi / English, often mis-spelt by speech recognition) from the owner of an Indian jewellery shop. Decide what he wants.
Return ONLY JSON:
{"intent":"kharch"|"sale"|"payment"|"new_customer"|"search"|"kaam"|"unknown",
 "expenses":[{"amount":number,"note":string,"mode":"c"|"b"|null}],
 "payment":{"party_type":"customer"|"merchant"|null,"party_name":string,"amount":number,"mode":"c"|"b"|null,"direction":"OUT"|"IN"},
 "kaam":{"title":string,"party":string|null,"due_date":"YYYY-MM-DD"|null},
 "sale":{"amount":number|null,"item_name":string|null,"item_code":string|null,"metal":"gold"|"silver"|null,"purity":string|null,"weight_g":number|null,"payments":[{"amount":number,"mode":"c"|"b"|null}],"customer_name":string|null,"mobile":string|null}}
Meaning:
- kharch: money spent by the shop ("500 ka kharch", "200 chai aur 100 pani", "1500 petrol upi se", "bijli bill 800"). expenses = one entry per item, note in short Roman letters.
- sale: something sold to a customer ("5000 ki sale", "navnath shende ko chandi ki payal becha 5000 me", "5000 ki sale chandi ki payal", "50000 ka earring becha"). sale.amount = total price. payments: amounts with c (cash/nakad) or b (upi/gpay/bank/phonepe/online); if no payment mode is said, one payment with the full amount and mode null. item_name in Roman letters (payal, chain, ring). metal "silver" for chandi/silver, "gold" for sona/gold; infer silver for payal/bichiya/kamarband/silver items, gold for mangalsutra/nath. weight_g only if a weight in grams is said. customer_name exactly as spoken (any script), mobile = 10 digits if said.
- payment: money given to / received from a named person, NOT a shop expense and NOT a sale ("ratan kishan ji ko 50000 diye", "सुनील को 5000 दिए", "vyapari mehta ko 20000 bheje", "ratan kishan ji ne 20000 diye"). direction OUT = shop gave money (ko diye / bheje / pay kiya), IN = shop received (ne diye / mile / aaye). party_type "merchant" if he says vyapari / merchant / supplier / karigar; "customer" if he says customer / grahak; otherwise null. party_name exactly as spoken without ji/bhai. mode c or b if said (upi/gpay/bank = b).
- new_customer: add a customer (a name with a phone number, "naya customer ...").
- search: looking something up for a customer ("सुनील की girvi", "रमेश का उधार", "शुभम का order").
- kaam: a task/reminder to remember ("ye kaam yaad rakhna ...", "yaad dilana", "kal Hallmark centre se payal lani hai", "roton pal ko 10 gram sona dena hai", "सुनील चेन रिपेयर शनिवार को देना"). kaam.title = the work itself in short words (without "yaad rakhna/yaad dilana"), kaam.party = person/firm/place it is with if said (else null), kaam.due_date = the day as YYYY-MM-DD worked out from words like aaj/kal/parso/shanivar/15 tarikh/agle hafte using TODAY below; null if no day was said.
- unknown: anything else.
Fill only the part that matches the intent (others empty / null). JSON only."""

    const val MATCH = """Below is a name written on a slip and a list of existing customers (id|name). Find the customer who is the SAME person, ignoring script (Devanagari/Marathi/Roman), spelling variants (Shinde/Shende, Sheth/Sethe) and word order. If there is no confident single match, return null.
Return ONLY JSON: {"id": "<customer id or null>"}"""
}
