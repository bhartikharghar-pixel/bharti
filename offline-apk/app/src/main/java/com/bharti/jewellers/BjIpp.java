package com.bharti.jewellers;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.BufferedInputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * WiFi printer (Brother HL-B2080DW jaise AirPrint / Mopria wale) ko seedha print.
 * IPP (Internet Printing Protocol) par "PWG Raster" (photo jaisa page) bhejta hai.
 * Is file me Android ki koi cheez nahi - computer par bhi test ho sakti hai.
 */
public final class BjIpp {
    private BjIpp() { }

    // ---------------- Printer ki jaankari ----------------
    public static final class Info {
        public int status = -1;
        public int version = 0x0200;
        public final List<String> formats = new ArrayList<>();
        public final List<int[]> resolutions = new ArrayList<>(); // {x, y, units(3=dpi)}
        public final List<String> pwgTypes = new ArrayList<>();
        public final List<String> urf = new ArrayList<>();
        public final List<String> media = new ArrayList<>();
        public final List<String> sides = new ArrayList<>();
        public String model = "";
        public int state = 0; // 3 idle, 4 processing, 5 stopped
        /** kinare (1/100 mm): top, right, bottom, left - jitna printer chhod deta hai */
        public final int[] margins = { -1, -1, -1, -1 };

        public boolean pwgOk() { return formats.contains("image/pwg-raster"); }
        public boolean urfOk() { return formats.contains("image/urf"); }
        public boolean pdfOk() { return formats.contains("application/pdf"); }
        /** printer kagaz ke dono taraf chhap sakta hai (lambi kinaare se palti) */
        public boolean duplexOk() { return sides.contains("two-sided-long-edge"); }
        /** kaunsa format bhejna: pwg / urf / pdf / null (koi nahi) */
        public String mode() { return pwgOk() ? "pwg" : urfOk() ? "urf" : pdfOk() ? "pdf" : null; }

        /** URF (AirPrint) ka dpi: "RS300" ya "RS300-600" */
        public int urfDpi() {
            for (String u : urf) if (u.startsWith("RS")) {
                String[] p = u.substring(2).split("-");
                for (String x : p) if ("300".equals(x.trim())) return 300;
                try { return Integer.parseInt(p[0].trim()); } catch (NumberFormatException ignored) { }
            }
            return 300;
        }

        /** kagaz ke kinare jitni jagah printer nahi chhaap sakta (mm), na pata ho to 4.2 */
        public float marginMm(int side) { return margins[side] >= 100 && margins[side] <= 800 ? margins[side] / 100f : 4.2f; }

        /** 300 dpi ho to wahi, warna sabse chhota */
        public int pickDpi() {
            int best = 0;
            for (int[] r : resolutions) {
                int d = r[2] == 4 ? Math.round(r[0] * 2.54f) : r[0]; // 4 = dots per cm
                if (d == 300) return 300;
                if (best == 0 || d < best) best = d;
            }
            return best == 0 ? 300 : best;
        }

        /** sgray_8 (grey) mile to wahi, warna black_1 */
        public boolean useGray() { return pwgTypes.isEmpty() || pwgTypes.contains("sgray_8") || !pwgTypes.contains("black_1"); }
    }

    // ---------------- IPP message banana ----------------
    private static void attr(DataOutputStream o, int tag, String name, byte[] v) throws IOException {
        byte[] n = name.getBytes(StandardCharsets.UTF_8);
        o.writeByte(tag);
        o.writeShort(n.length);
        o.write(n);
        o.writeShort(v.length);
        o.write(v);
    }

    private static void attr(DataOutputStream o, int tag, String name, String v) throws IOException {
        attr(o, tag, name, v.getBytes(StandardCharsets.UTF_8));
    }

    private static byte[] header(int version, int op, int reqId, String uri, String jobName, String format, String[] requested) throws IOException {
        return header(version, op, reqId, uri, jobName, format, requested, false, false);
    }

    private static byte[] header(int version, int op, int reqId, String uri, String jobName, String format, String[] requested, boolean a4, boolean duplex) throws IOException {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        DataOutputStream o = new DataOutputStream(bo);
        o.writeShort(version);
        o.writeShort(op);
        o.writeInt(reqId);
        o.writeByte(0x01); // operation-attributes
        attr(o, 0x47, "attributes-charset", "utf-8");
        attr(o, 0x48, "attributes-natural-language", "en");
        attr(o, 0x45, "printer-uri", uri);
        attr(o, 0x42, "requesting-user-name", "bharti");
        if (jobName != null) attr(o, 0x42, "job-name", jobName);
        if (format != null) attr(o, 0x49, "document-format", format);
        if (requested != null) {
            for (int i = 0; i < requested.length; i++) attr(o, 0x44, i == 0 ? "requested-attributes" : "", requested[i]);
        }
        if (format != null) {
            o.writeByte(0x02); // job-attributes
            attr(o, 0x44, "sides", duplex ? "two-sided-long-edge" : "one-sided"); // dono taraf: bill aage, Terms peeche
            attr(o, 0x44, "print-color-mode", "monochrome");
            if (a4) attr(o, 0x44, "media", "iso_a4_210x297mm");
        }
        o.writeByte(0x03); // end
        o.flush();
        return bo.toByteArray();
    }

    public static String uri(String host, int port, String path) {
        String p = path == null ? "ipp/print" : path.replaceFirst("^/+", "");
        String h = host.contains(":") && !host.startsWith("[") ? "[" + host + "]" : host;
        return "ipp://" + h + ":" + port + "/" + p;
    }

    /**
     * Seedha socket se HTTP POST (Android ka "cleartext band" niyam sirf HttpURLConnection par lagta hai,
     * printer ghar/dukaan ke WiFi par http:// hi bolta hai).
     */
    private static byte[] post(String host, int port, String path, byte[] head, byte[] data, int timeoutMs) throws IOException {
        String p = "/" + (path == null ? "ipp/print" : path.replaceFirst("^/+", ""));
        String h = host.contains(":") && !host.startsWith("[") ? "[" + host + "]" : host;
        long len = head.length + (data == null ? 0 : data.length);
        try (Socket sk = new Socket()) {
            sk.connect(new InetSocketAddress(host, port), 6000);
            sk.setSoTimeout(timeoutMs);
            OutputStream os = sk.getOutputStream();
            String req = "POST " + p + " HTTP/1.1\r\nHost: " + h + ":" + port + "\r\nContent-Type: application/ipp\r\n"
                + "Content-Length: " + len + "\r\nConnection: close\r\nUser-Agent: BhartiJewellers/1.4\r\n\r\n";
            os.write(req.getBytes(StandardCharsets.US_ASCII));
            os.write(head);
            if (data != null) {
                int i = 0;
                while (i < data.length) { int n = Math.min(65536, data.length - i); os.write(data, i, n); i += n; }
            }
            os.flush();
            InputStream is = new BufferedInputStream(sk.getInputStream());
            int code;
            String te = "";
            long clen = -1;
            while (true) {
                String status = readLine(is);
                if (status == null) throw new IOException("Printer ne jawab nahi diya");
                String[] sp = status.split(" ");
                code = sp.length > 1 ? Integer.parseInt(sp[1].trim()) : 0;
                te = ""; clen = -1;
                String ln;
                while ((ln = readLine(is)) != null && ln.length() > 0) {
                    int c = ln.indexOf(':');
                    if (c < 0) continue;
                    String k = ln.substring(0, c).trim().toLowerCase(java.util.Locale.ROOT), v = ln.substring(c + 1).trim();
                    if (k.equals("transfer-encoding")) te = v.toLowerCase(java.util.Locale.ROOT);
                    if (k.equals("content-length")) try { clen = Long.parseLong(v); } catch (NumberFormatException ignored) { }
                }
                if (code != 100) break;
            }
            if (code != 200) throw new IOException("Printer ne mana kiya (HTTP " + code + ")");
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            if (te.contains("chunked")) {
                while (true) {
                    String l = readLine(is);
                    if (l == null) break;
                    int semi = l.indexOf(';');
                    int n = Integer.parseInt((semi >= 0 ? l.substring(0, semi) : l).trim(), 16);
                    if (n == 0) break;
                    copy(is, bo, n);
                    readLine(is);
                }
            } else if (clen >= 0) copy(is, bo, clen);
            else { byte[] b = new byte[8192]; int n; while ((n = is.read(b)) > 0) bo.write(b, 0, n); }
            return bo.toByteArray();
        }
    }

    private static String readLine(InputStream is) throws IOException {
        StringBuilder sb = new StringBuilder();
        int c;
        while ((c = is.read()) >= 0) {
            if (c == '\n') break;
            if (c != '\r') sb.append((char) c);
            if (sb.length() > 8192) throw new IOException("bad http");
        }
        if (c < 0 && sb.length() == 0) return null;
        return sb.toString();
    }

    private static void copy(InputStream is, ByteArrayOutputStream bo, long n) throws IOException {
        byte[] b = new byte[8192];
        while (n > 0) {
            int r = is.read(b, 0, (int) Math.min(b.length, n));
            if (r < 0) break;
            bo.write(b, 0, r);
            n -= r;
        }
    }

    /** IPP jawab: status + saare attribute (naam -> values) */
    private static int parse(byte[] r, Map<String, List<byte[]>> out, int[] valueTags) {
        if (r.length < 8) return -1;
        int status = ((r[2] & 255) << 8) | (r[3] & 255);
        int i = 8;
        String last = null;
        while (i < r.length) {
            int tag = r[i++] & 255;
            if (tag == 0x03) break;
            if (tag < 0x10) continue; // group delimiter
            if (i + 2 > r.length) break;
            int nl = ((r[i] & 255) << 8) | (r[i + 1] & 255); i += 2;
            String name = nl == 0 ? last : new String(r, i, nl, StandardCharsets.UTF_8); i += nl;
            if (i + 2 > r.length) break;
            int vl = ((r[i] & 255) << 8) | (r[i + 1] & 255); i += 2;
            if (i + vl > r.length) break;
            byte[] v = new byte[vl];
            System.arraycopy(r, i, v, 0, vl); i += vl;
            last = name;
            if (out != null && name != null) {
                List<byte[]> l = out.get(name);
                if (l == null) { l = new ArrayList<>(); out.put(name, l); }
                l.add(v);
            }
        }
        return status;
    }

    public static Info getInfo(String host, int port, String path) throws IOException {
        Info info = new Info();
        String[] req = { "printer-state", "printer-make-and-model", "document-format-supported",
            "pwg-raster-document-resolution-supported", "pwg-raster-document-type-supported", "urf-supported", "media-supported",
            "media-top-margin-supported", "media-right-margin-supported", "media-bottom-margin-supported", "media-left-margin-supported", "sides-supported" };
        byte[] resp;
        try {
            resp = post(host, port, path, header(0x0200, 0x000B, 1, uri(host, port, path), null, null, req), null, 15000);
            int st = ((resp[2] & 255) << 8) | (resp[3] & 255);
            if (st == 0x0503) throw new IOException("version");
        } catch (IOException e) {
            if (!"version".equals(e.getMessage())) throw e;
            info.version = 0x0101;
            resp = post(host, port, path, header(0x0101, 0x000B, 1, uri(host, port, path), null, null, req), null, 15000);
        }
        Map<String, List<byte[]>> a = new LinkedHashMap<>();
        info.status = parse(resp, a, null);
        if (a.containsKey("document-format-supported"))
            for (byte[] v : a.get("document-format-supported")) info.formats.add(new String(v, StandardCharsets.UTF_8));
        if (a.containsKey("pwg-raster-document-type-supported"))
            for (byte[] v : a.get("pwg-raster-document-type-supported")) info.pwgTypes.add(new String(v, StandardCharsets.UTF_8));
        if (a.containsKey("pwg-raster-document-resolution-supported"))
            for (byte[] v : a.get("pwg-raster-document-resolution-supported")) if (v.length >= 9)
                info.resolutions.add(new int[] { be32(v, 0), be32(v, 4), v[8] & 255 });
        if (a.containsKey("urf-supported"))
            for (byte[] v : a.get("urf-supported")) info.urf.add(new String(v, StandardCharsets.UTF_8));
        if (a.containsKey("sides-supported"))
            for (byte[] v : a.get("sides-supported")) info.sides.add(new String(v, StandardCharsets.UTF_8));
        if (a.containsKey("media-supported"))
            for (byte[] v : a.get("media-supported")) info.media.add(new String(v, StandardCharsets.UTF_8));
        String[] mk = { "media-top-margin-supported", "media-right-margin-supported", "media-bottom-margin-supported", "media-left-margin-supported" };
        for (int k = 0; k < 4; k++) if (a.containsKey(mk[k])) {
            int best = -1;
            for (byte[] v : a.get(mk[k])) if (v.length == 4) { int m = be32(v, 0); if (m > 0 && (best < 0 || m < best)) best = m; }
            info.margins[k] = best;
        }
        if (a.containsKey("printer-make-and-model")) info.model = new String(a.get("printer-make-and-model").get(0), StandardCharsets.UTF_8);
        if (a.containsKey("printer-state")) info.state = be32(a.get("printer-state").get(0), 0);
        return info;
    }

    /** null = printer ne job le liya, warna galti */
    public static String printPwg(String host, int port, String path, Info info, String jobName, byte[] pwg) throws IOException {
        return printDoc(host, port, path, info, jobName, "image/pwg-raster", pwg);
    }

    /** format: image/pwg-raster, image/urf ya application/pdf */
    public static String printDoc(String host, int port, String path, Info info, String jobName, String format, byte[] pwg) throws IOException {
        return printDoc(host, port, path, info, jobName, format, pwg, false);
    }

    /** duplex = true: kagaz ke dono taraf (printer support kare tabhi bhejna) */
    public static String printDoc(String host, int port, String path, Info info, String jobName, String format, byte[] pwg, boolean duplex) throws IOException {
        byte[] head = header(info.version, 0x0002, 2, uri(host, port, path), jobName, format, null, info.media.contains("iso_a4_210x297mm"), duplex && info.duplexOk());
        int st = -1;
        // printer pichla kaam kar raha ho (busy) to thoda ruk ke dobara
        for (int t = 0; t < 8; t++) {
            byte[] resp = post(host, port, path, head, pwg, 120000);
            st = parse(resp, null, null);
            if (st != 0x0507) break;
            try { Thread.sleep(2500); } catch (InterruptedException e) { break; }
        }
        if (st >= 0 && st <= 0x00FF) return null;
        if (st == 0x0507) return "Printer abhi busy hai";
        return String.format("Printer ne job nahi liya (IPP 0x%04x)", st);
    }

    private static int be32(byte[] b, int o) {
        return ((b[o] & 255) << 24) | ((b[o + 1] & 255) << 16) | ((b[o + 2] & 255) << 8) | (b[o + 3] & 255);
    }

    // ---------------- PWG Raster likhna (line-by-line) ----------------
    public static final class PwgWriter {
        private final ByteArrayOutputStream out = new ByteArrayOutputStream();
        private final int totalPages;
        private int w, h, dpi, bpl;
        private boolean gray;
        private byte[] prev;
        private int repeat;
        private int lines;

        private final boolean urf;
        private boolean duplex;

        /** dono taraf chhapna ho to beginPage se pehle true karo */
        public void setDuplex(boolean d) { duplex = d; }

        public PwgWriter(int totalPages) { this(totalPages, false); }

        /** urf = true: Apple "UNIRAST" (AirPrint), warna PWG "RaS2" (Mopria/IPP Everywhere) */
        public PwgWriter(int totalPages, boolean urf) {
            this.totalPages = totalPages;
            this.urf = urf;
            if (urf) {
                byte[] m = { 'U', 'N', 'I', 'R', 'A', 'S', 'T', 0 };
                out.write(m, 0, 8);
                byte[] c = new byte[4];
                i32(c, 0, totalPages);
                out.write(c, 0, 4);
            } else { out.write('R'); out.write('a'); out.write('S'); out.write('2'); }
        }

        private static void str(byte[] hd, int off, String s) {
            byte[] b = s.getBytes(StandardCharsets.US_ASCII);
            System.arraycopy(b, 0, hd, off, Math.min(b.length, 63));
        }

        private static void i32(byte[] hd, int off, int v) {
            hd[off] = (byte) (v >>> 24); hd[off + 1] = (byte) (v >>> 16); hd[off + 2] = (byte) (v >>> 8); hd[off + 3] = (byte) v;
        }

        /** w x h pixel, gray = true: sgray_8 (0 kaala, 255 safed); false: black_1 */
        public void beginPage(int w, int h, int dpi, boolean gray) {
            this.w = w; this.h = h; this.dpi = dpi; this.gray = gray;
            if (urf) this.gray = gray = true; // URF me sirf 8-bit grey
            this.bpl = gray ? w : (w + 7) / 8;
            if (urf) {
                byte[] u = new byte[32];
                u[0] = 8;        // bits per pixel
                u[1] = 0;        // sGray
                u[2] = (byte) (duplex ? 2 : 1); // 1 ek taraf, 2 dono taraf (lambi kinaare)
                u[3] = 4;        // normal quality
                i32(u, 12, w); i32(u, 16, h); i32(u, 20, dpi);
                out.write(u, 0, 32);
                prev = null; repeat = 0; lines = 0;
                return;
            }
            byte[] hd = new byte[1796];
            str(hd, 0, "PwgRaster");
            i32(hd, 272, duplex ? 1 : 0);                          // Duplex
            i32(hd, 276, dpi); i32(hd, 280, dpi);                  // HWResolution
            i32(hd, 340, 1);                                       // NumCopies
            i32(hd, 352, Math.round(w * 72f / dpi)); i32(hd, 356, Math.round(h * 72f / dpi)); // PageSize (points)
            i32(hd, 368, 0);                                       // Tumble (lambi kinaare se palti: 0)
            i32(hd, 372, w); i32(hd, 376, h);                      // Width, Height
            i32(hd, 384, gray ? 8 : 1); i32(hd, 388, gray ? 8 : 1); // BitsPerColor, BitsPerPixel
            i32(hd, 392, bpl);                                     // BytesPerLine
            i32(hd, 396, 0);                                       // ColorOrder chunky
            i32(hd, 400, gray ? 18 : 3);                           // ColorSpace: 18 sgray, 3 black
            i32(hd, 420, 1);                                       // NumColors
            i32(hd, 452, totalPages);                              // TotalPageCount
            i32(hd, 456, 1); i32(hd, 460, 1);                      // Cross/Feed transform
            i32(hd, 472, w); i32(hd, 476, h);                      // ImageBox right/bottom
            str(hd, 1732, "iso_a4_210x297mm");                     // PageSizeName
            out.write(hd, 0, hd.length);
            prev = null; repeat = 0; lines = 0;
        }

        /** ek line: gray = luminance (0..255) w pixel; black_1 me threshold se */
        public void line(byte[] lum) {
            byte[] row;
            if (gray) row = lum;
            else {
                row = new byte[bpl];
                for (int x = 0; x < w; x++) if ((lum[x] & 255) < 150) row[x >> 3] |= (byte) (0x80 >> (x & 7));
            }
            if (prev != null && repeat < 256 && java.util.Arrays.equals(prev, row)) { repeat++; lines++; return; }
            flushLine();
            prev = row.clone();
            repeat = 1;
            lines++;
        }

        private void flushLine() {
            if (prev == null) return;
            out.write(repeat - 1);
            byte[] p = prev;
            int n = p.length, i = 0;
            while (i < n) {
                if (i + 1 < n && p[i] == p[i + 1]) {
                    int j = i + 1;
                    while (j < n && j - i < 128 && p[j] == p[i]) j++;
                    out.write(j - i - 1);
                    out.write(p[i]);
                    i = j;
                } else {
                    int j = i;
                    while (j < n && j - i < 128 && !(j + 1 < n && p[j] == p[j + 1])) j++;
                    int c = j - i;
                    if (c == 1) { out.write(0); out.write(p[i]); }
                    else { out.write(257 - c); out.write(p, i, c); }
                    i = j;
                }
            }
            prev = null;
            repeat = 0;
        }

        public void endPage() {
            flushLine();
            // kam line aayi ho to safed line jodo
            byte[] white = new byte[w];
            java.util.Arrays.fill(white, (byte) 255);
            while (lines < h) line(white);
            flushLine();
        }

        public byte[] bytes() { return out.toByteArray(); }
    }
}
