#!/usr/bin/env python3
"""
All India Bullion (Zaveri Bazar, Mumbai) se aaj ka 24K, 22K, 18K aur Chaandi 999 ka bhav laata hai
aur ek chhoti rates.json file banata hai. App ye file padh kar bhav apne-aap bharta hai.

Chalane ka tarika:  python3 tools/fetch_bhav.py OUT.json        (site se)
                    python3 tools/fetch_bhav.py OUT.json page.html (saved page se, test ke liye)
Galat ya adhoora rate mile to file nahi banti aur exit 1 hota hai (app tab purana bhav rakhta hai).
"""
import html, json, re, sys, urllib.request
from datetime import datetime, timezone

URL = 'https://allindiabullion.com/'


def page_text(raw: str) -> str:
    raw = re.sub(r'(?is)<(script|style|noscript)[^>]*>.*?</\1>', ' ', raw)
    t = re.sub(r'(?s)<[^>]+>', ' ', raw)
    t = html.unescape(t).replace(' ', ' ').replace(' ', ' ')
    return re.sub(r'\s+', ' ', t)


def num(s: str) -> int:
    return int(s.replace(',', ''))


def first(pattern: str, text: str):
    m = re.search(pattern, text, re.I)
    return m


def parse(text: str) -> dict:
    R = r'₹\s*([\d,]+)'
    # Pehla tareeka: upar wali line "24K gold is ₹13,027 per gram (₹1,30,273 per 10 g), 22K is ₹11,933 per gram and 999 silver is ₹1,53,272 per kg"
    a24 = first(r'24K gold is\s*' + R + r'\s*per gram\s*\(\s*' + R + r'\s*per 10 ?g', text)
    a22 = first(r'22K is\s*' + R + r'\s*per gram', text)
    aS = first(r'999 silver is\s*' + R + r'\s*per kg', text)
    # Doosra tareeka: rate ke card "₹1,30,273 999 · per 10 g"
    b24 = first(R + r'\s*999\s*·\s*per 10 ?g', text)
    b22 = first(R + r'\s*916\s*·\s*per 10 ?g', text)
    b18 = first(R + r'\s*750\s*·\s*per 10 ?g', text)
    bS = first(R + r'\s*999\s*·\s*per kg', text)

    r24 = num(a24.group(2)) if a24 else (num(b24.group(1)) if b24 else 0)
    r22 = num(b22.group(1)) if b22 else (num(a22.group(1)) * 10 if a22 else 0)
    r18 = num(b18.group(1)) if b18 else 0
    sil = num(aS.group(1)) if aS else (num(bS.group(1)) if bS else 0)

    # Dono jagah mila to dono ek jaise hone chahiye
    if a24 and b24 and abs(num(a24.group(2)) - num(b24.group(1))) > num(b24.group(1)) * 0.005:
        raise ValueError('24K do jagah alag')
    if aS and bS and abs(num(aS.group(1)) - num(bS.group(1))) > num(bS.group(1)) * 0.005:
        raise ValueError('Chaandi do jagah alag')

    if not (30000 <= r24 <= 500000):
        raise ValueError(f'24K ka rate theek nahi: {r24}')
    if not (30000 <= sil <= 1000000):
        raise ValueError(f'Chaandi ka rate theek nahi: {sil}')
    if r22 and not (0.88 <= r22 / r24 <= 0.95):
        r22 = 0
    if r18 and not (0.70 <= r18 / r24 <= 0.80):
        r18 = 0

    upd = first(r'Updated\s+(\d{1,2} [A-Za-z]+ \d{4}, \d{1,2}:\d{2} IST)', text)
    return {
        'source': 'allindiabullion.com',
        'city': 'Mumbai (Zaveri Bazar)',
        'rate24k': r24,
        'rate22k': r22,
        'rate18k': r18,
        'rateSilver': sil,
        'siteTime': upd.group(1) if upd else '',
        'fetchedAt': datetime.now(timezone.utc).strftime('%Y-%m-%dT%H:%M:%SZ'),
    }


def main():
    out = sys.argv[1]
    if len(sys.argv) > 2:
        raw = open(sys.argv[2], encoding='utf-8').read()
    else:
        req = urllib.request.Request(URL, headers={
            'User-Agent': 'Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131 Mobile Safari/537.36 BhartiJewellersBhav/1.0',
            'Accept-Language': 'en-IN,en;q=0.9'})
        raw = urllib.request.urlopen(req, timeout=30).read().decode('utf-8', 'replace')
    data = parse(page_text(raw))
    with open(out, 'w', encoding='utf-8') as f:
        json.dump(data, f, ensure_ascii=False, indent=1)
    print(json.dumps(data, ensure_ascii=False))


if __name__ == '__main__':
    try:
        main()
    except Exception as e:
        print('Bhav nahi mila:', e)
        sys.exit(1)
