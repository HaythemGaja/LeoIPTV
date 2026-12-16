package com.leo.iptv;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.widget.ImageView;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

// In-memory logo cache. Loads asynchronously, never blocks the UI;
// on failure the caller keeps its initials placeholder.
// Bounded by bytes (not just entry count) and decoded downsampled:
// 200 full-size provider posters can demand gigabytes of heap over a
// scroll session, and one huge-dimension logo decodes to tens of MB
// in a single allocation — either kills a 32-bit TV heap. Downloads
// run on a small pool (a row of misses used to spawn a thread each).
public class LogoCache {
    private static final int MAX_ENTRIES = 200;
    private static final int MAX_BYTES = 24 * 1024 * 1024;
    private static final int MAX_DIM = 1024;
    private static final int MAX_DOWNLOAD_BYTES = 4 * 1024 * 1024;
    private static final ExecutorService POOL = Executors.newFixedThreadPool(4);
    // Access-ordered map guarded by its own lock (compound eviction
    // needs more than the old synchronizedMap's per-call atomicity).
    private static final Map<String, Bitmap> cache =
            new LinkedHashMap<String, Bitmap>(64, 0.75f, true);
    private static int totalBytes;
    // Views waiting on an in-flight download, per URL. The same logo is
    // often requested for a card and again for the hero/backdrop at the
    // same moment; one download serves all of them.
    private static final Map<String, List<ImageView>> waiters =
            Collections.synchronizedMap(new HashMap<String, List<ImageView>>());

    // Power-of-two decode sample so both dimensions fit maxDim
    // (BitmapFactory inSampleSize convention). Pure; pinned by tests.
    static int sampleSize(int w, int h, int maxDim) {
        if (maxDim <= 0) return 1;
        int s = 1;
        while (w / s > maxDim || h / s > maxDim) s *= 2;
        return s;
    }

    private static Bitmap decodeBounded(byte[] bytes) {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(bytes, 0, bytes.length, bounds);
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, MAX_DIM);
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.length, opts);
    }

    private static void putCache(String url, Bitmap bmp) {
        synchronized (cache) {
            Bitmap prev = cache.put(url, bmp);
            if (prev != null) totalBytes -= prev.getByteCount();
            totalBytes += bmp.getByteCount();
            while ((totalBytes > MAX_BYTES || cache.size() > MAX_ENTRIES) && !cache.isEmpty()) {
                Iterator<Map.Entry<String, Bitmap>> it = cache.entrySet().iterator();
                Map.Entry<String, Bitmap> eldest = it.next();
                totalBytes -= eldest.getValue().getByteCount();
                it.remove();
            }
        }
    }

    public static void load(final String url, final ImageView view) {
        if (url == null || url.length() == 0) return;
        Bitmap b;
        synchronized (cache) { b = cache.get(url); }
        if (b != null) { view.setImageBitmap(b); return; }
        view.setTag(url);
        boolean start;
        synchronized (waiters) {
            List<ImageView> w = waiters.get(url);
            start = (w == null);
            if (start) { w = new ArrayList<ImageView>(); waiters.put(url, w); }
            w.add(view);
        }
        if (!start) return;
        POOL.execute(new Runnable() { public void run() {
            Bitmap bmp = null;
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
                c.setConnectTimeout(8000); c.setReadTimeout(8000);
                c.setRequestProperty("User-Agent", Api.USER_AGENT);
                InputStream in = c.getInputStream();
                ByteArrayOutputStream buf = new ByteArrayOutputStream();
                byte[] chunk = new byte[8192];
                int n, total = 0;
                boolean tooBig = false;
                while ((n = in.read(chunk)) >= 0) {
                    total += n;
                    if (total > MAX_DOWNLOAD_BYTES) { tooBig = true; break; }
                    buf.write(chunk, 0, n);
                }
                in.close();
                if (!tooBig) bmp = decodeBounded(buf.toByteArray());
                if (bmp != null) putCache(url, bmp);
            } catch (Exception ignored) {
            } finally {
                List<ImageView> w;
                synchronized (waiters) { w = waiters.remove(url); }
                if (bmp != null && w != null) {
                    final Bitmap result = bmp;
                    for (final ImageView v : w) {
                        v.post(new Runnable() { public void run() {
                            if (url.equals(v.getTag())) v.setImageBitmap(result);
                        }});
                    }
                }
            }
        }});
    }
}
