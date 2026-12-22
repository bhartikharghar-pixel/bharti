/**
 * Bill Print (A4) - Sales, Quick aur Dashboard teeno ka bill yahin se chhapta hai.
 * Format Settings -> "Bill Print Format" se aata hai (Firebase settings: 'bill_print_format').
 * Gold aur Silver ka format alag. Ek bill me dono hon to har line apne dhatu ke niyam se.
 */
(function () {
    const KEY = 'bill_print_format';

    const COLS = [
        ['hsn', 'HSN Code'], ['huid', 'HUID'], ['purity', 'Purity'], ['pcs', 'Pcs'],
        ['gross', 'Gross Wt'], ['net', 'Net Wt'], ['rate', 'Rate'], ['value', 'Dhatu ki keemat'], ['making', 'Making']
    ];

    const DEFAULT_TC = [
        'Jewellery once sold can be exchanged to full value only if returned by the customer in same condition in which it was sold, within 7 days from the date of sale.',
        'Only the jewellery purchased from {dukaan} is applicable for buyback/refund. 5% of current gold value will be deducted on buyback.',
        'Hallmark jewellery will be eligible for weight to weight exchange, only making charges and GST will have to be paid. (Stone and other charges extra)',
        'Payment of amount greater than Rs 10,000 to customers will be done only through Cheque/RTGS/IMPS/NEFT',
        'We are not responsible for any loss due to mishandle of ornaments which may cause breakage, chipping of enamel and falling of stones.',
        'The original Sales bill has to be submitted at the time of above sales return / exchange.',
        'If the payment is made by Cheque/IMPS/RTGS/NEFT, delivery of items purchased will be made only after realization of the amount.',
        'The daily rates of sale, exchange and purchase (buyback) displayed in showroom will be applicable for all transactions.',
        'Only the diamond and platinum jewellery purchased from {dukaan} is applicable for buyback/refund. 25% of the total invoice value will be deducted.',
        'While exchanging diamond jewellery 10% of the total invoice value and G.S.T. will be deducted.',
        'While exchanging platinum jewellery 10% of the total invoice value and G.S.T. will be deducted.',
        'In case of any dispute, only the courts in {shahar} will have jurisdiction.',
        'We reserve the right to modify these terms and condition from to time.'
    ];

    const DEFAULT_FMT = {
        common: {
            // Sab khaali: ye Settings > Dukaan ki Jaankari se bharte hain (shopDefaults() dekho)
            logoTop: '', logoSub: '',
            address: '',
            gstin: '', gstType: 'SGST + CGST', mobile: '',
            cityPin: '', state: '',
            signLabel: '', tcSideText: '',
            reviewUrl: '', showReviewQr: false, reviewInWa: false,
            tcList: DEFAULT_TC
        },
        gold: {
            title: 'GOLD SALES BILL', hsn: '7113',
            cols: { hsn: true, huid: true, purity: true, pcs: true, gross: true, net: true, rate: true, value: true, making: true },
            purityMode: 'simple', rateUnit: 'g', wtDec: 3, makingMode: 'both',
            showBarcode: true, showUrd: true, tcPage: true
        },
        silver: {
            title: 'SILVER SALES BILL', hsn: '7113',
            cols: { hsn: true, huid: false, purity: true, pcs: true, gross: true, net: true, rate: true, value: true, making: true },
            purityMode: 'simple', rateUnit: 'g', wtDec: 3, makingMode: 'both',
            showBarcode: true, showUrd: true, tcPage: true
        }
    };

    const clone = o => JSON.parse(JSON.stringify(o));
    function merge(base, over) {
        const out = clone(base);
        if (!over || typeof over !== 'object') return out;
        Object.keys(over).forEach(k => {
            const v = over[k];
            if (v && typeof v === 'object' && !Array.isArray(v) && out[k] && typeof out[k] === 'object' && !Array.isArray(out[k])) out[k] = merge(out[k], v);
            else if (v !== undefined && v !== null) out[k] = v;
        });
        return out;
    }

    let cached = null;
    // Settings > Dukaan ki Jaankari se bill ke default banao.
    // Dukaandar ne Bill Print Format me khud kuch bhara ho to wahi chalta hai (ye sirf khaali jagah bharta hai).
    function shopDefaults() {
        const P = (typeof bjShop === 'function' ? bjShop() : null) || {};
        const naam = (P.name || '').trim();
        const local = (P.nameLocal || '').trim();
        const pata = (P.address || '').trim();
        // shahar = pate ki aakhri line (pin/number hata ke), warna state, warna dukaan ka naam
        let shahar = '';
        const lines = pata.split('\n').map(x => x.trim()).filter(Boolean);
        if (lines.length) {
            // aakhri line ka aakhri tukda = shahar ("Sector 12, Kharghar - 410210" -> "Kharghar")
            shahar = lines[lines.length - 1].replace(/[-,]?\s*\d{6}\s*$/, '').replace(/[-,]\s*$/, '')
                .split(',').map(x => x.trim()).filter(Boolean).pop() || '';
        }
        if (!shahar) shahar = (P.state || '').replace(/^\d+\s*-\s*/, '').trim();
        return {
            logoTop: local || naam, logoSub: '',
            address: pata, gstin: (P.gst || '').trim(), mobile: (P.phone || '').trim(),
            cityPin: '', state: (P.state || '').trim(),
            signLabel: naam ? ('For ' + naam) : '', tcSideText: naam.toUpperCase(),
            _naam: naam || 'hamari dukaan', _shahar: shahar || (naam || 'hamare shahar')
        };
    }

    // Khaali default ko dukaan ki jaankari se bharo aur sharato me {dukaan}/{shahar} badlo
    function fillFromShop(fmt) {
        const d = shopDefaults();
        const c = fmt.common = fmt.common || {};
        ['logoTop', 'logoSub', 'address', 'gstin', 'mobile', 'cityPin', 'state', 'signLabel', 'tcSideText'].forEach(k => {
            if (!String(c[k] || '').trim() && d[k]) c[k] = d[k];
        });
        if (Array.isArray(c.tcList)) {
            c.tcList = c.tcList.map(t => String(t).replace(/\{dukaan\}/g, d._naam).replace(/\{shahar\}/g, d._shahar));
        }
        return fmt;
    }

    async function loadBillFormat(force) {
        if (cached && !force) return cached;
        let saved = null;
        try { saved = await getSetting(KEY); } catch (e) { console.warn('[bill] format load', e); }
        cached = fillFromShop(merge(DEFAULT_FMT, saved));
        return cached;
    }
    async function saveBillFormat(fmt) {
        cached = fillFromShop(merge(DEFAULT_FMT, fmt));
        await updateItem('settings', { id: KEY, key: KEY, value: cached });
        return cached;
    }

    const esc = s => String(s === undefined || s === null ? '' : s).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');
    const num = v => { const n = parseFloat(v); return isNaN(n) ? 0 : n; };
    const money = v => '₹' + Math.round(num(v)).toLocaleString('en-IN');

    function isSilverItem(i) {
        if (!i) return false;
        if (i.metal === 'Silver') return true;
        if (i.metal === 'Gold') return false;
        const p = String(i.purity || '').toUpperCase();
        return p.includes('SIL') || p.includes('92.5') || p.includes('S BOX');
    }

    // Purity kaise chhape: asis = jaisi item me hai, simple = sirf "Silver" / "22K", hide = khali
    function purityText(i, mode, silver) {
        const raw = String(i.purity || '').trim();
        if (mode === 'hide') return '';
        if (mode === 'asis') return esc(raw || '-');
        if (silver) return 'Silver';
        const u = raw.toUpperCase();
        const k = u.match(/(\d{2})\s*K/);
        if (k) return k[1] + 'K';
        const pct = parseFloat(u);
        if (!isNaN(pct)) {
            if (pct >= 99) return '24K'; if (pct >= 91) return '22K'; if (pct >= 83) return '20K';
            if (pct >= 75) return '18K'; if (pct >= 58) return '14K';
        }
        return esc(raw || 'Gold');
    }

    function numberToWordsBJ(n) {
        n = Math.round(Math.abs(num(n)));
        if (n === 0) return 'Zero Only';
        const a = ['', 'One ', 'Two ', 'Three ', 'Four ', 'Five ', 'Six ', 'Seven ', 'Eight ', 'Nine ', 'Ten ', 'Eleven ', 'Twelve ', 'Thirteen ', 'Fourteen ', 'Fifteen ', 'Sixteen ', 'Seventeen ', 'Eighteen ', 'Nineteen '];
        const b = ['', '', 'Twenty', 'Thirty', 'Forty', 'Fifty', 'Sixty', 'Seventy', 'Eighty', 'Ninety'];
        let s = n.toString(); if (s.length > 9) return '';
        const m = ('000000000' + s).substr(-9).match(/^(\d{2})(\d{2})(\d{2})(\d{1})(\d{2})$/);
        if (!m) return '';
        let str = '';
        str += (m[1] != 0) ? (a[Number(m[1])] || b[m[1][0]] + ' ' + a[m[1][1]]) + 'Crore ' : '';
        str += (m[2] != 0) ? (a[Number(m[2])] || b[m[2][0]] + ' ' + a[m[2][1]]) + 'Lakh ' : '';
        str += (m[3] != 0) ? (a[Number(m[3])] || b[m[3][0]] + ' ' + a[m[3][1]]) + 'Thousand ' : '';
        str += (m[4] != 0) ? (a[Number(m[4])] || b[m[4][0]] + ' ' + a[m[4][1]]) + 'Hundred ' : '';
        str += (m[5] != 0) ? ((str != '') ? 'and ' : '') + (a[Number(m[5])] || b[m[5][0]] + ' ' + a[m[5][1]]) : '';
        return str.trim() + ' Only';
    }

    const CSS = `
    #bjBillArea { display:none; background:#fff; font-family:'Helvetica Neue',Helvetica,Arial,sans-serif; color:#000; }
    #bjBillArea .bjb-page { width:200mm; padding:8mm; margin:0 auto; box-sizing:border-box; background:#fff; position:relative; border:1px solid #6c1122; }
    #bjBillArea .bjb-break { page-break-before:always; break-before:page; }
    #bjBillArea .bjb-head { display:grid; grid-template-columns:1fr 1fr; margin-bottom:5px; }
    #bjBillArea .bjb-addr { font-size:12px; font-weight:bold; padding-top:10px; color:#6c1122; white-space:pre-line; }
    #bjBillArea .bjb-logo { text-align:right; color:#6c1122; }
    #bjBillArea .bjb-logo1 { font-size:32px; font-weight:900; line-height:1; }
    #bjBillArea .bjb-logo2 { font-size:16px; font-weight:bold; letter-spacing:2px; }
    #bjBillArea .bjb-bar { display:grid; grid-template-columns:1fr 1.5fr 1fr; margin-bottom:10px; }
    #bjBillArea .bjb-cust { display:grid; grid-template-columns:90px 10px 1fr; row-gap:4px; font-size:11px; font-weight:600; padding:8px; border-top:1px solid #6c1122; border-bottom:1px solid #6c1122; }
    #bjBillArea table.bjb-items { width:100%; border-collapse:collapse; text-align:center; font-size:10px; font-weight:600; }
    #bjBillArea table.bjb-items th { border:1px solid #6c1122; padding:6px 2px; background:#6c1122; color:#fff; -webkit-print-color-adjust:exact; print-color-adjust:exact; }
    #bjBillArea table.bjb-items td { border-left:1px solid #6c1122; border-right:1px solid #6c1122; padding:6px 3px; vertical-align:middle; }
    #bjBillArea .bjb-itemsbox { border-bottom:1px solid #6c1122; }
    #bjBillArea .bjb-foot { display:grid; grid-template-columns:1.6fr 1.2fr; font-size:11px; font-weight:600; }
    #bjBillArea .bjb-footl { border-right:1px solid #6c1122; display:flex; flex-direction:column; justify-content:space-between; }
    #bjBillArea .bjb-row { display:flex; justify-content:space-between; padding:3px 8px; border-bottom:1px solid #eee; }
    #bjBillArea .bjb-row.b { font-weight:800; border-bottom:none; border-top:1px solid #6c1122; padding-top:5px; }
    #bjBillArea table.bjb-urd { width:100%; border-collapse:collapse; font-size:10px; text-align:center; }
    #bjBillArea table.bjb-urd th, #bjBillArea table.bjb-urd td { border:1px solid #6c1122; padding:4px; }
    #bjBillArea .bjb-tc { display:flex; min-height:260mm; border:1px solid #6c1122; }
    #bjBillArea .bjb-tcside { background:#6c1122; width:60px; color:#fff; display:flex; align-items:center; justify-content:center; writing-mode:vertical-rl; transform:rotate(180deg); font-size:24px; font-weight:bold; letter-spacing:5px; -webkit-print-color-adjust:exact; print-color-adjust:exact; }
    #bjBillArea .bjb-tcbody { padding:30px; flex:1; }
    #bjBillArea .bjb-tctitle { color:#6c1122; font-size:18px; font-weight:bold; margin-bottom:20px; text-decoration:underline; }
    #bjBillArea .bjb-tclist { font-size:12px; line-height:1.6; color:#333; padding-left:20px; font-weight:600; }
    #bjBillArea .bjb-tclist li { margin-bottom:12px; text-align:justify; }
    @media print {
        @page { size: A4; margin: 5mm; }
        body.bj-bill-printing > *:not(#bjBillArea) { display:none !important; }
        body.bj-bill-printing #bjBillArea { display:block !important; }
        body.bj-bill-printing { background:#fff !important; padding:0 !important; margin:0 !important; }
    }`;

    /**
     * sale: bill ka record. cust: {name, mobile, city}. opts.isGst (true/false) - caller batata hai.
     */
    // Google review ka QR (SVG) - scan karte hi seedha star dene ka page. Bina internet ke bhi banta hai.
    function reviewQrSvg(url, px) {
        try {
            if (typeof qrcode !== 'function' || !url) return '';
            const q = qrcode(0, 'M'); q.addData(String(url)); q.make();
            const n = q.getModuleCount(), m = 2; // 2 module ka safed kinara
            let d = '';
            for (let r = 0; r < n; r++) for (let c = 0; c < n; c++) if (q.isDark(r, c)) d += `M${c + m} ${r + m}h1v1h-1z`;
            const t = n + m * 2;
            return `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 ${t} ${t}" width="${px}" height="${px}" shape-rendering="crispEdges"><rect width="${t}" height="${t}" fill="#fff"/><path d="${d}" fill="#000"/></svg>`;
        } catch (e) { console.warn('[bill] qr', e); return ''; }
    }

    function buildBillHtml(sale, cust, fmt, opts) {
        fmt = fmt || merge(DEFAULT_FMT, null);
        opts = opts || {};
        cust = cust || { name: 'Customer', mobile: '', city: '' };
        const C = fmt.common;
        const rvSvg = (C.showReviewQr !== false && C.reviewUrl) ? reviewQrSvg(C.reviewUrl, 86) : '';
        const reviewHtml = rvSvg ? `<span style="display:inline-block; width:22mm; height:22mm;">${rvSvg.replace(/width="86" height="86"/, 'width="100%" height="100%"')}</span><span><b>Humein Google pe rating dein ⭐</b><br>QR scan karke 5 star dein</span>` : '';
        const items = (sale.items || []).filter(i => !i.isOldGold);
        const anySilver = items.some(isSilverItem), anyGold = items.some(i => !isSilverItem(i));
        const head = (anySilver && !anyGold) ? fmt.silver : fmt.gold; // bill ka naam / column kiske hisab se
        const isGst = opts.isGst !== undefined ? !!opts.isGst : sale.isGstBill !== false;
        const titleText = isGst ? 'TAX INVOICE' : 'ESTIMATE';
        const billName = (anySilver && anyGold) ? `${esc(fmt.gold.title)} / ${esc(fmt.silver.title)}` : esc(head.title);
        const cols = head.cols || {};
        const anyHuid = items.some(i => !isSilverItem(i) && String(i.huid || '').trim());
        const showCol = k => cols[k] !== false && !(k === 'purity' && head.purityMode === 'hide') && !(k === 'huid' && !anyHuid);

        let gstPct = num((items[0] || {}).gstPct);
        if (!gstPct && num(sale.subTotal) > 0 && num(sale.gst) > 0) gstPct = Math.round(num(sale.gst) / num(sale.subTotal) * 1000) / 10;
        if (!gstPct) gstPct = 3;
        const half = (gstPct / 2) + '%';
        const cgst = (num(sale.gst) / 2).toFixed(2);

        let tPcs = 0, tGross = 0, tNet = 0, tVal = 0, tMk = 0, tAmt = 0;
        const rows = items.map(i => {
            const silver = isSilverItem(i);
            const F = silver ? fmt.silver : fmt.gold;
            const dec = parseInt(F.wtDec, 10) === 2 ? 2 : 3;
            const pcs = parseInt(i.sellQty || i.qty, 10) || 1;
            const g = num(i.grossWt !== undefined ? i.grossWt : i.weight);
            const n = num(i.netWt !== undefined ? i.netWt : i.weight);
            const rate = num(i.rate);
            const val = i.goldValue ? Math.round(num(i.goldValue)) : Math.round(n * rate);
            const mk = Math.round(num(i.makingAmount));
            const amt = Math.round(num(i.baseAmount) || (val + mk));
            tPcs += pcs; tGross += g; tNet += n; tVal += val; tMk += mk; tAmt += amt;
            let mkTxt = '-';
            if (F.makingMode === 'hide') mkTxt = '';
            else if (mk > 0) {
                if (F.makingMode === 'amt') mkTxt = money(mk);
                else if (i.makingType === 'pct' && i.makingRate) mkTxt = `${i.makingRate}%<br><span style="font-size:9px;">(${money(mk)})</span>`;
                else if (i.makingType === 'gm' && i.makingRate) mkTxt = `₹${i.makingRate}/g<br><span style="font-size:9px;">(${money(mk)})</span>`;
                else if (i.makingRate && !i.makingType) mkTxt = `${money(mk)}<br><span style="font-size:9px;">(${i.makingRate}%)</span>`;
                else mkTxt = money(mk);
            }
            const rateTxt = F.rateUnit === 'kg' ? `₹${Math.round(rate * 1000).toLocaleString('en-IN')}/kg` : `₹${rate.toLocaleString('en-IN')}`;
            const name = esc(i.product || i.category || i.itemName || 'Item'); // chaandi product (Payal) ho to wahi naam
            const bc = (F.showBarcode && i.barcode && i.barcode !== 'CUSTOM' && !(i.product && String(i.barcode).toUpperCase().startsWith('LOOSE'))) ? `<br><span style="font-size:8.5px; color:#555;">[${esc(i.barcode)}]</span>` : '';
            const td = [];
            if (showCol('hsn')) td.push(`<td>${esc(i.hsn || F.hsn || '7113')}</td>`);
            td.push(`<td style="text-align:left;"><b>${name}</b>${bc}</td>`);
            if (showCol('huid')) td.push(`<td>${silver ? '-' : esc(i.huid || '-')}</td>`);
            if (showCol('purity')) td.push(`<td>${purityText(i, F.purityMode, silver) || ''}</td>`);
            if (showCol('pcs')) td.push(`<td>${pcs}</td>`);
            if (showCol('gross')) td.push(`<td>${g.toFixed(dec)}</td>`);
            if (showCol('net')) td.push(`<td>${n.toFixed(dec)}</td>`);
            if (showCol('rate')) td.push(`<td>${rateTxt}</td>`);
            if (showCol('value')) td.push(`<td>${money(val)}</td>`);
            if (showCol('making') && F.makingMode !== 'hide') td.push(`<td>${mkTxt}</td>`);
            td.push(`<td style="border-right:none; font-weight:800;">${money(amt)}</td>`);
            return `<tr style="border-bottom:1px dashed #ddd;">${td.join('')}</tr>`;
        });

        const dec = parseInt(head.wtDec, 10) === 2 ? 2 : 3;
        const th = [];
        if (showCol('hsn')) th.push('<th>HSN<br>Code</th>');
        th.push('<th>Particular</th>');
        if (showCol('huid')) th.push('<th>HUID</th>');
        if (showCol('purity')) th.push('<th>Purity</th>');
        if (showCol('pcs')) th.push('<th>Pcs</th>');
        if (showCol('gross')) th.push('<th>Gross<br>Wt (g)</th>');
        if (showCol('net')) th.push('<th>Net<br>Wt (g)</th>');
        if (showCol('rate')) th.push(`<th>Rate<br>${head.rateUnit === 'kg' ? 'Per Kg' : 'Per Gm'}</th>`);
        if (showCol('value')) th.push(`<th>${anySilver && !anyGold ? 'Silver' : 'Gold / Metal'}<br>Value</th>`);
        if (showCol('making') && head.makingMode !== 'hide') th.push('<th>Making</th>');
        th.push('<th style="border-right:none;">Total<br>Amount</th>');

        // TOTAL line: Particular tak ke column jodkar label
        let lead = 1 + (showCol('hsn') ? 1 : 0) + (showCol('huid') ? 1 : 0) + (showCol('purity') ? 1 : 0);
        const tot = [`<td colspan="${lead}" style="text-align:right; padding-right:8px;">TOTAL :</td>`];
        if (showCol('pcs')) tot.push(`<td>${tPcs}</td>`);
        if (showCol('gross')) tot.push(`<td>${tGross.toFixed(dec)}</td>`);
        if (showCol('net')) tot.push(`<td>${tNet.toFixed(dec)}</td>`);
        if (showCol('rate')) tot.push('<td>-</td>');
        if (showCol('value')) tot.push(`<td>${money(tVal)}</td>`);
        if (showCol('making') && head.makingMode !== 'hide') tot.push(`<td>${money(tMk)}</td>`);
        tot.push(`<td style="border-right:none;">${money(tAmt)}</td>`);

        let subInc = num(sale.subTotal) + (isGst ? num(sale.gst) : 0) - num(sale.discount);
        const pays = (sale.payments && sale.payments.length) ? sale.payments : (sale.orderPayments || []);
        const payModes = pays.length ? [...new Set(pays.map(p => p.mode))].join(', ') : 'Cash';
        const ogWt = num(sale.totalExchWt) || (sale.items || []).filter(i => i.isOldGold).reduce((a, i) => a + num(i.weight || i.netWt), 0);
        const ogAmt = num(sale.oldGoldDeduction);
        const dateTxt = new Date(sale.date || Date.now()).toLocaleString('en-IN', { day: '2-digit', month: '2-digit', year: 'numeric' });
        const paid = num(sale.paidAmount), due = num(sale.pendingAmount);

        let html = `
        <div class="bjb-page">
            <div class="bjb-head">
                <div class="bjb-addr">${esc(C.address)}</div>
                <div class="bjb-logo"><div class="bjb-logo1">${esc(C.logoTop)}</div><div class="bjb-logo2">${esc(C.logoSub)}</div></div>
            </div>
            <div class="bjb-bar">
                <div style="border:1px solid #6c1122; border-left:none; padding:5px; font-size:12px; font-weight:bold;">
                    <div style="border-bottom:1px solid #6c1122; padding-bottom:3px; margin-bottom:3px;">Invoice No. <span style="color:#D32F2F; margin-left:10px;">${esc(sale.invoiceNo || sale.id || '')}</span></div>
                    <div>Date &nbsp; ${dateTxt}</div>${sale.salesmanName ? `<div style="font-size:10px; margin-top:2px;">Salesman: ${esc(sale.salesmanName)}</div>` : ''}
                </div>
                <div style="text-align:center; padding:10px 0; font-size:14px; font-weight:bold; color:#6c1122;">${titleText}<br>${billName}</div>
                <div style="font-size:10px; font-weight:bold; text-align:right; padding-top:5px;">${C.gstin ? 'GSTN No. : ' + esc(C.gstin) + '<br>' : ''}${C.gstType ? 'GST Type : ' + esc(C.gstType) : ''}${C.mobile ? '<br>Mob : ' + esc(C.mobile) : ''}</div>
            </div>
            <div class="bjb-cust">
                <div>Name</div><div>:</div><div>${esc(cust.name)}</div>
                <div>Address</div><div>:</div><div>${esc(cust.city || cust.address || '')}</div>
                <div>Mobile No.</div><div>:</div><div>${esc(cust.mobile || '')}</div>
                ${C.cityPin ? `<div style="margin-top:6px;">City & Pin No.</div><div style="margin-top:6px;">:</div><div style="margin-top:6px;">${esc(C.cityPin)}</div>` : ''}
                <div>Pan No.</div><div>:</div><div>${esc(cust.pan || '')}</div>
                <div>GSTN No.</div><div>:</div><div>${esc(cust.gstin || 'NA')}</div>
                ${C.state ? `<div>State & Code</div><div>:</div><div>${esc(C.state)}</div>` : ''}
            </div>
            <div class="bjb-itemsbox">
                <table class="bjb-items">
                    <thead><tr>${th.join('')}</tr></thead>
                    <tbody>${rows.join('')}
                        <tr style="border-top:1.5px solid #6c1122; background:#fdf2f4; font-weight:800; color:#6c1122;">${tot.join('')}</tr>
                    </tbody>
                </table>
            </div>
            <div class="bjb-foot">
                <div class="bjb-footl">
                    <div style="padding:5px;">
                        <div style="border-bottom:1px solid #6c1122; padding-bottom:5px;"><strong>Invoice Value (In Words) :</strong><br><span style="font-weight:normal; margin-left:10px;">Rupees ${numberToWordsBJ(sale.grandTotal)}</span></div>
                        <div style="border-bottom:1px solid #6c1122; padding:5px 0;"><strong>Narration :</strong> ${esc(sale.narration || '')}</div>
                        <div style="padding:22px 0 5px 0;"><strong>Reference Person :</strong></div>
                    </div>
                    ${head.showUrd ? `<div style="border-top:1px solid #6c1122; display:flex;">
                        <div style="padding:5px; border-right:1px solid #6c1122; flex:1;"><strong>URD Details:</strong></div>
                        <table class="bjb-urd" style="flex:3;">
                            <tr style="background:#eee;"><th>Doc No.</th><th>Old Metal Wt.</th><th>URD Amount</th></tr>
                            <tr><td></td><td>${ogWt ? ogWt.toFixed(3) + ' g' : '-'}</td><td>${ogAmt > 0 ? money(ogAmt) : '-'}</td></tr>
                        </table>
                    </div>` : ''}
                </div>
                <div>
                    ${showCol('value') ? `<div class="bjb-row"><span>Total ${anySilver && !anyGold ? 'Silver' : 'Gold / Metal'} Value</span><span>${money(tVal)}</span></div>` : ''}
                    ${showCol('making') && head.makingMode !== 'hide' ? `<div class="bjb-row"><span>Total Making Charges</span><span>${money(tMk)}</span></div>` : ''}
                    <div class="bjb-row" style="font-weight:800; border-top:1px dashed #6c1122;"><span>Gross Amount (Taxable)</span><span>${money(sale.subTotal)}</span></div>
                    <div class="bjb-row"><span>Less Discount</span><span>${num(sale.discount) > 0 ? '-' + money(sale.discount) : '-'}</span></div>
                    <div class="bjb-row"><span>Add CGST (${half})</span><span>${isGst && num(sale.gst) > 0 ? '₹' + cgst : '-'}</span></div>
                    <div class="bjb-row"><span>Add SGST (${half})</span><span>${isGst && num(sale.gst) > 0 ? '₹' + cgst : '-'}</span></div>
                    <div class="bjb-row b"><span>Sub Total (Inc. GST)</span><span>${money(subInc)}</span></div>
                    ${ogAmt > 0 ? `<div class="bjb-row" style="color:#6c1122;"><span>Less Old Metal (URD)</span><span>-${money(ogAmt)}</span></div>` : ''}
                    ${num(sale.bcWalletDeduction) > 0 ? `<div class="bjb-row" style="color:#6c1122;"><span>Less BC Scheme Wallet</span><span>-${money(sale.bcWalletDeduction)}</span></div>` : ''}
                    ${num(sale.roundOff) !== 0 ? `<div class="bjb-row"><span>Round Off</span><span>${num(sale.roundOff) > 0 ? '+' : '-'}₹${Math.abs(num(sale.roundOff)).toFixed(2)}</span></div>` : ''}
                    <div class="bjb-row b" style="font-size:12px; background:#fdf2f4; color:#6c1122;"><span>Net Payable (Grand Total)</span><span>${money(sale.grandTotal)}</span></div>
                    <div class="bjb-row" style="border-top:1px solid #6c1122;"><span>Paid Amount</span><span>${money(paid)}</span></div>
                    <div class="bjb-row"><span>Pay Mode</span><span style="font-size:9px; text-align:right; max-width:60%;">${esc(payModes)}</span></div>
                    <div class="bjb-row b" style="color:${due > 0 ? '#c62828' : '#333'};"><span>Balance Due</span><span>${money(due)}</span></div>
                </div>
            </div>
            <div style="border-top:1px solid #6c1122; display:flex; justify-content:space-between; align-items:flex-end; padding:6px 10px 5px 10px; gap:10px;">
                <div style="display:flex; align-items:center; gap:8px; font-size:10px; color:#6c1122; line-height:1.35;">${reviewHtml}</div>
                <div style="font-weight:bold; font-size:12px; color:#6c1122; padding-bottom:4px;">${esc(C.signLabel)}</div>
            </div>
        </div>`;

        if (head.tcPage && (C.tcList || []).length) {
            html += `
        <div class="bjb-page bjb-break" style="padding:0; border:none;">
            <div class="bjb-tc">
                <div class="bjb-tcside">${esc(C.tcSideText)}</div>
                <div class="bjb-tcbody">
                    <div class="bjb-tctitle">TERMS AND CONDITIONS</div>
                    <ul class="bjb-tclist">${C.tcList.filter(t => String(t).trim()).map(t => `<li>${esc(t)}</li>`).join('')}</ul>
                </div>
            </div>
        </div>`;
        }
        return html;
    }

    function ensureArea() {
        if (!document.getElementById('bjBillStyle')) {
            const st = document.createElement('style'); st.id = 'bjBillStyle'; st.textContent = CSS; document.head.appendChild(st);
        }
        let a = document.getElementById('bjBillArea');
        if (!a) { a = document.createElement('div'); a.id = 'bjBillArea'; document.body.appendChild(a); }
        return a;
    }

    async function printBill(sale, cust, opts) {
        const fmt = await loadBillFormat();
        const area = ensureArea();
        area.innerHTML = buildBillHtml(sale, cust, fmt, opts);
        document.body.classList.add('bj-bill-printing');
        // Print khatam hone ka pakka pata phone par nahi chalta - isliye agli baar screen chhoone par hi wapas normal
        // (ye class sirf print me asar karti hai, screen par kuch nahi badalta)
        const done = () => document.body.classList.remove('bj-bill-printing');
        setTimeout(async () => {
            // App me A4 WiFi printer (Brother) chuna ho to bina print screen ke seedha
            if (typeof window.bjPrintA4 === 'function') {
                const how = await window.bjPrintA4('Bill ' + ((sale && (sale.invoiceNo || sale.billNo)) || ''));
                if (how === 'direct') { done(); return; }
            } else if (typeof AndroidInterface !== 'undefined' && AndroidInterface.printPage) AndroidInterface.printPage();
            else window.print();
            setTimeout(() => document.addEventListener('pointerdown', done, { once: true, capture: true }), 800);
        }, 300);
    }

    // ───── Bill banate waqt: sone ke item (2 g+) me HUID nahi to wahin bharne ka dabba ─────
    // Sirf tab jab Settings -> Gold bill me HUID column chalu ho. Bhara HUID bill + stock (inventory) dono me.
    function huidNeeded(i) {
        if (!i || i.isOldGold || isSilverItem(i)) return false;
        const bc = String(i.barcode || '').toUpperCase();
        if (bc.startsWith('SIL') || bc.startsWith('LOOSE') || bc.startsWith('URD')) return false;
        const nw = num(i.netWt !== undefined ? i.netWt : i.weight);
        return nw >= 2 && !String(i.huid || '').trim();
    }
    async function askMissingHuid(items) {
        try {
            const fmt = await loadBillFormat();
            if (!fmt.gold || !fmt.gold.cols || fmt.gold.cols.huid === false) return;
            const miss = (items || []).filter(huidNeeded);
            if (!miss.length) return;
            const vals = await new Promise(resolve => {
                const ov = document.createElement('div');
                ov.style.cssText = 'position:fixed; inset:0; background:rgba(0,0,0,.55); z-index:100000; display:flex; align-items:center; justify-content:center; padding:12px; font-family:Poppins,Arial,sans-serif;';
                ov.innerHTML = `<div style="background:#fff; border-radius:12px; width:100%; max-width:440px; padding:16px; box-shadow:0 10px 30px rgba(0,0,0,.3); max-height:90vh; overflow:auto;">
                    <div style="font-weight:800; color:#6c1122; font-size:1.05rem; margin-bottom:4px;">🏷️ HUID bhar do</div>
                    <div style="font-size:0.82rem; color:#555; margin-bottom:12px;">In sone ke item me HUID nahi hai. Yahin bhar do (6 akshar/ank, jaise A1B2C3). Khali chhodoge to bina HUID ke jayega.</div>
                    ${miss.map((i, k) => `<div style="margin-bottom:10px;">
                        <div style="font-size:0.85rem; font-weight:700;">${esc(i.category || i.itemName || 'Item')} ${i.barcode && i.barcode !== 'CUSTOM' ? '<span style="color:#888; font-weight:500;">(' + esc(i.barcode) + ')</span>' : ''} <span style="color:#888; font-weight:500;">${num(i.netWt !== undefined ? i.netWt : i.weight).toFixed(3)} g</span></div>
                        <input data-k="${k}" maxlength="6" placeholder="HUID" style="width:100%; box-sizing:border-box; padding:10px; border:1px solid #cbd5e1; border-radius:8px; font-size:1rem; text-transform:uppercase; letter-spacing:2px; margin-top:4px;">
                        <div data-e="${k}" style="color:#c62828; font-size:0.75rem; display:none;">HUID 6 akshar/ank ka hota hai</div>
                    </div>`).join('')}
                    <div style="display:flex; gap:8px; margin-top:6px; flex-wrap:wrap;">
                        <button data-act="with" style="flex:1; min-width:150px; padding:12px; border:none; border-radius:8px; background:#6c1122; color:#fff; font-weight:700; cursor:pointer;">HUID ke saath save karo</button>
                        <button data-act="without" style="flex:1; min-width:150px; padding:12px; border:1px solid #cbd5e1; border-radius:8px; background:#fff; color:#334155; font-weight:700; cursor:pointer;">Bina HUID ke save karo</button>
                    </div>
                </div>`;
                document.body.appendChild(ov);
                const inputs = [...ov.querySelectorAll('input[data-k]')];
                if (inputs[0]) setTimeout(() => inputs[0].focus(), 50);
                inputs.forEach(inp => inp.addEventListener('input', () => { inp.value = inp.value.toUpperCase().replace(/[^A-Z0-9]/g, ''); ov.querySelector(`[data-e="${inp.dataset.k}"]`).style.display = 'none'; inp.style.borderColor = '#cbd5e1'; }));
                ov.querySelector('[data-act="without"]').onclick = () => { ov.remove(); resolve(null); };
                ov.querySelector('[data-act="with"]').onclick = () => {
                    let bad = false;
                    inputs.forEach(inp => { const v = inp.value.trim(); if (v && !/^[A-Z0-9]{6}$/.test(v)) { bad = true; ov.querySelector(`[data-e="${inp.dataset.k}"]`).style.display = 'block'; inp.style.borderColor = '#c62828'; } });
                    if (bad) return;
                    const out = inputs.map(inp => inp.value.trim());
                    ov.remove(); resolve(out);
                };
            });
            if (!vals) return;
            for (let k = 0; k < miss.length; k++) {
                const h = vals[k]; if (!h) continue;
                const i = miss[k]; i.huid = h;
                const id = String(i.id || '');
                if (!id || /^(manual_|qs_item_|urd_)/.test(id) || String(i.barcode || '').toUpperCase() === 'CUSTOM') continue;
                try { const inv = await getItem('inventory', id); if (inv) await db.collection('inventory').doc(id).update({ huid: h }); } catch (e) { console.warn('[huid] stock me save nahi hua', e); }
            }
        } catch (e) { console.warn('[huid] dabba', e); }
    }
    window.askMissingHuid = askMissingHuid;

    window.BILL_COLS = COLS;
    window.BILL_DEFAULT_FMT = DEFAULT_FMT;
    window.loadBillFormat = loadBillFormat;
    window.saveBillFormat = saveBillFormat;
    window.buildBillHtml = buildBillHtml;
    window.billPrintCss = CSS;
    window.printBill = printBill;
})();
