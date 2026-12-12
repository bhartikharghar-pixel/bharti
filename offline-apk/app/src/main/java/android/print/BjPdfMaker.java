package android.print;

import android.os.CancellationSignal;
import android.os.ParcelFileDescriptor;

import java.io.File;

/**
 * WebView ke print ko bina print-screen ke seedha PDF file me likhta hai
 * (A4 WiFi printer ko seedha bhejne ke liye). Isi package me hona zaroori hai,
 * kyunki Android ke callback class ke constructor bahar se nahi dikhte.
 * UI thread par hi chalao.
 */
public final class BjPdfMaker {
    private BjPdfMaker() { }

    public interface Done { void onDone(File pdf, String err); }

    public static void make(final PrintDocumentAdapter ad, final PrintAttributes attrs, final File out, final Done cb) {
        final boolean[] fired = { false };
        final Done once = (f, e) -> {
            if (fired[0]) return;
            fired[0] = true;
            try { ad.onFinish(); } catch (Throwable ignored) { }
            cb.onDone(f, e);
        };
        try {
            ad.onStart();
            ad.onLayout(null, attrs, new CancellationSignal(), new PrintDocumentAdapter.LayoutResultCallback() {
                @Override
                public void onLayoutFinished(PrintDocumentInfo info, boolean changed) {
                    final ParcelFileDescriptor pfd;
                    try {
                        pfd = ParcelFileDescriptor.open(out, ParcelFileDescriptor.MODE_CREATE
                            | ParcelFileDescriptor.MODE_TRUNCATE | ParcelFileDescriptor.MODE_READ_WRITE);
                    } catch (Throwable e) { once.onDone(null, "PDF file: " + e.getMessage()); return; }
                    try {
                        ad.onWrite(new PageRange[] { PageRange.ALL_PAGES }, pfd, new CancellationSignal(), new PrintDocumentAdapter.WriteResultCallback() {
                            @Override
                            public void onWriteFinished(PageRange[] pages) { close(pfd); once.onDone(out, null); }

                            @Override
                            public void onWriteFailed(CharSequence error) { close(pfd); once.onDone(null, "PDF nahi bana: " + error); }

                            @Override
                            public void onWriteCancelled() { close(pfd); once.onDone(null, "PDF ruk gaya"); }
                        });
                    } catch (Throwable e) { close(pfd); once.onDone(null, "PDF: " + e.getMessage()); }
                }

                @Override
                public void onLayoutFailed(CharSequence error) { once.onDone(null, "Page layout nahi hua: " + error); }

                @Override
                public void onLayoutCancelled() { once.onDone(null, "Page layout ruk gaya"); }
            }, null);
        } catch (Throwable e) {
            once.onDone(null, "PDF: " + e.getClass().getSimpleName() + " " + e.getMessage());
        }
    }

    private static void close(ParcelFileDescriptor p) { try { p.close(); } catch (Throwable ignored) { } }
}
