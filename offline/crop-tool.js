/**
 * Bharti Jewellers - Photo Crop (kaatna) + Ghumana
 *
 *   const out = await BJCrop.open(fileOrDataUrl, { onRetake: () => input.click() });
 *   // out = crop ki hui photo (dataURL), ya null (cancel / dobara photo)
 *
 * Phone par ungli se dabbe ke kone kheencho / dabba khiskao.
 */
(function () {
    const MAXWORK = 1800; // kaam ki photo ka sabse bada kinara (px)

    function loadImage(src) {
        return new Promise((res, rej) => {
            const go = url => { const im = new Image(); im.onload = () => res(im); im.onerror = rej; im.src = url; };
            if (typeof src === 'string') return go(src);
            const r = new FileReader();
            r.onload = e => go(e.target.result);
            r.onerror = rej;
            r.readAsDataURL(src);
        });
    }
    function toCanvas(im) {
        const k = Math.min(1, MAXWORK / Math.max(im.naturalWidth || im.width, im.naturalHeight || im.height));
        const c = document.createElement('canvas');
        c.width = Math.round((im.naturalWidth || im.width) * k);
        c.height = Math.round((im.naturalHeight || im.height) * k);
        c.getContext('2d').drawImage(im, 0, 0, c.width, c.height);
        return c;
    }
    function rotate90(src) {
        const c = document.createElement('canvas');
        c.width = src.height; c.height = src.width;
        const g = c.getContext('2d');
        g.translate(c.width, 0); g.rotate(Math.PI / 2);
        g.drawImage(src, 0, 0);
        return c;
    }

    async function open(src, opts) {
        opts = opts || {};
        let work;
        try { work = toCanvas(await loadImage(src)); } catch (e) { alert('Photo khul nahi payi'); return null; }

        return new Promise(resolve => {
            const ov = document.createElement('div');
            ov.style.cssText = 'position:fixed;inset:0;background:#111;z-index:100000;display:flex;flex-direction:column;align-items:center;justify-content:space-between;font-family:Poppins,Arial,sans-serif;touch-action:none;user-select:none;-webkit-user-select:none;';
            ov.innerHTML = `
                <div style="color:#fff;font-weight:700;font-size:.95rem;padding:10px 12px;text-align:center;">${opts.square ? '✂️ Chaukor dabba: gahna beech me rakho' : '✂️ Kone kheench ke sirf gahna rakho'}</div>
                <canvas style="touch-action:none;max-width:100%;"></canvas>
                <div style="display:flex;gap:8px;flex-wrap:wrap;justify-content:center;padding:10px 10px 16px;width:100%;box-sizing:border-box;">
                    <button data-a="rot" style="padding:12px 14px;border:none;border-radius:10px;background:#424242;color:#fff;font-weight:800;font-size:.95rem;">⟳ Ghumao</button>
                    ${opts.square ? '' : '<button data-a="full" style="padding:12px 14px;border:none;border-radius:10px;background:#616161;color:#fff;font-weight:700;font-size:.9rem;">Poori photo rakho</button>'}
                    ${opts.onRetake ? '<button data-a="retake" style="padding:12px 14px;border:none;border-radius:10px;background:#795548;color:#fff;font-weight:700;font-size:.9rem;">📷 Dobara lo</button>' : ''}
                    <button data-a="ok" style="padding:12px 18px;border:none;border-radius:10px;background:#2e7d32;color:#fff;font-weight:800;font-size:1rem;">✓ Crop karke rakho</button>
                </div>`;
            document.body.appendChild(ov);
            const cv = ov.querySelector('canvas');
            const g = cv.getContext('2d');
            let scale = 1, rect = null; // rect: photo ke hisaab se (work canvas px)

            function layout() {
                const maxW = window.innerWidth - 16, maxH = window.innerHeight - 150;
                scale = Math.min(maxW / work.width, maxH / work.height);
                cv.width = Math.round(work.width * scale);
                cv.height = Math.round(work.height * scale);
                if (!rect) rect = startRect();
                draw();
            }
            function startRect() {
                if (opts.square) {
                    const s = Math.min(work.width, work.height) * 0.9;
                    return { x: (work.width - s) / 2, y: (work.height - s) / 2, w: s, h: s };
                }
                const ix = work.width * 0.06, iy = work.height * 0.06;
                return { x: ix, y: iy, w: work.width - 2 * ix, h: work.height - 2 * iy };
            }
            function draw() {
                g.clearRect(0, 0, cv.width, cv.height);
                g.drawImage(work, 0, 0, cv.width, cv.height);
                const x = rect.x * scale, y = rect.y * scale, w = rect.w * scale, h = rect.h * scale;
                g.fillStyle = 'rgba(0,0,0,.55)';
                g.fillRect(0, 0, cv.width, y);
                g.fillRect(0, y + h, cv.width, cv.height - y - h);
                g.fillRect(0, y, x, h);
                g.fillRect(x + w, y, cv.width - x - w, h);
                g.strokeStyle = '#fff'; g.lineWidth = 2; g.strokeRect(x, y, w, h);
                g.strokeStyle = 'rgba(255,255,255,.35)'; g.lineWidth = 1;
                for (let i = 1; i < 3; i++) { g.beginPath(); g.moveTo(x + w * i / 3, y); g.lineTo(x + w * i / 3, y + h); g.moveTo(x, y + h * i / 3); g.lineTo(x + w, y + h * i / 3); g.stroke(); }
                g.fillStyle = '#ffc107';
                const s = 16;
                [[x, y], [x + w, y], [x, y + h], [x + w, y + h]].forEach(([cx, cy]) => g.fillRect(cx - s / 2, cy - s / 2, s, s));
            }

            // ungli / mouse
            let drag = null;
            const pt = e => { const b = cv.getBoundingClientRect(); return { x: (e.clientX - b.left) / scale * (cv.width / b.width), y: (e.clientY - b.top) / scale * (cv.height / b.height) }; };
            cv.addEventListener('pointerdown', e => {
                const p = pt(e), hit = 34 / scale;
                const corners = { tl: [rect.x, rect.y], tr: [rect.x + rect.w, rect.y], bl: [rect.x, rect.y + rect.h], br: [rect.x + rect.w, rect.y + rect.h] };
                let mode = null;
                for (const k in corners) if (Math.abs(p.x - corners[k][0]) < hit && Math.abs(p.y - corners[k][1]) < hit) { mode = k; break; }
                if (!mode && p.x > rect.x && p.x < rect.x + rect.w && p.y > rect.y && p.y < rect.y + rect.h) mode = 'move';
                if (!mode) { // dabbe ke bahar chhua: wahan se naya dabba
                    rect = { x: p.x, y: p.y, w: 1, h: 1 }; mode = 'br';
                }
                drag = { mode, start: p, r0: { ...rect } };
                cv.setPointerCapture(e.pointerId);
                e.preventDefault();
            });
            cv.addEventListener('pointermove', e => {
                if (!drag) return;
                const p = pt(e), dx = p.x - drag.start.x, dy = p.y - drag.start.y, r = { ...drag.r0 };
                const MIN = 40 / scale;
                if (drag.mode === 'move') {
                    r.x = Math.min(Math.max(0, r.x + dx), work.width - r.w);
                    r.y = Math.min(Math.max(0, r.y + dy), work.height - r.h);
                } else if (opts.square) {
                    // chaukor: saamne wala kona tika rahe, dono taraf barabar
                    const m = drag.mode, ax = m.includes('l') ? r.x + r.w : r.x, ay = m.includes('t') ? r.y + r.h : r.y;
                    const sx = m.includes('l') ? -1 : 1, sy = m.includes('t') ? -1 : 1;
                    const cx = (m.includes('l') ? r.x : r.x + r.w) + dx, cy = (m.includes('t') ? r.y : r.y + r.h) + dy;
                    const room = Math.min(sx > 0 ? work.width - ax : ax, sy > 0 ? work.height - ay : ay);
                    const s = Math.max(Math.min(MIN, room), Math.min(room, Math.max((cx - ax) * sx, (cy - ay) * sy)));
                    r.w = r.h = s; r.x = sx > 0 ? ax : ax - s; r.y = sy > 0 ? ay : ay - s;
                } else {
                    let x1 = r.x, y1 = r.y, x2 = r.x + r.w, y2 = r.y + r.h;
                    if (drag.mode.includes('l')) x1 = Math.min(Math.max(0, x1 + dx), x2 - MIN);
                    if (drag.mode.includes('r')) x2 = Math.max(Math.min(work.width, x2 + dx), x1 + MIN);
                    if (drag.mode.includes('t')) y1 = Math.min(Math.max(0, y1 + dy), y2 - MIN);
                    if (drag.mode.includes('b')) y2 = Math.max(Math.min(work.height, y2 + dy), y1 + MIN);
                    r.x = x1; r.y = y1; r.w = x2 - x1; r.h = y2 - y1;
                }
                rect = r; draw();
                e.preventDefault();
            });
            const end = () => { drag = null; if (rect.w < 20 || rect.h < 20) { rect = opts.square ? startRect() : { x: 0, y: 0, w: work.width, h: work.height }; draw(); } };
            cv.addEventListener('pointerup', end);
            cv.addEventListener('pointercancel', end);

            const onResize = () => layout();
            window.addEventListener('resize', onResize);
            const close = val => { window.removeEventListener('resize', onResize); ov.remove(); resolve(val); };

            ov.addEventListener('click', e => {
                const b = e.target.closest('button');
                if (!b) return;
                const a = b.dataset.a;
                if (a === 'rot') { work = rotate90(work); rect = null; layout(); return; }
                if (a === 'full') return close(work.toDataURL('image/jpeg', 0.92));
                if (a === 'retake') { close(null); try { opts.onRetake(); } catch (er) {} return; }
                if (a === 'ok') {
                    const c = document.createElement('canvas');
                    c.width = Math.max(1, Math.round(rect.w)); c.height = Math.max(1, Math.round(rect.h));
                    c.getContext('2d').drawImage(work, rect.x, rect.y, rect.w, rect.h, 0, 0, c.width, c.height);
                    return close(c.toDataURL('image/jpeg', 0.92));
                }
            });
            layout();
        });
    }

    window.BJCrop = { open };
})();
