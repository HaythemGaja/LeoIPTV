package com.leo.iptv;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.widget.ImageView;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Map;

// In-memory logo cache. Loads asynchronously, never blocks the UI;
// on failure the caller keeps its initials placeholder.
// v2.0: bounded LRU (200 entries) so a huge channel list cannot grow the
// cache without limit and slow the app down.
public class LogoCache {
    private static final int MAX_ENTRIES = 200;
    // Synchronized: read on the UI thread, written from loader threads.
    private static final Map<String, Bitmap> cache =
            java.util.Collections.synchronizedMap(
            new java.util.LinkedHashMap<String, Bitmap>(64, 0.75f, true) {
                protected boolean removeEldestEntry(Map.Entry<String, Bitmap> e) {
                    return size() > MAX_ENTRIES;
                }
            });
    // Views waiting on an in-flight download, per URL. The same logo is
    // often requested for a card and again for the hero/backdrop at the
    // same moment; one download serves all of them.
    private static final Map<String, java.util.List<ImageView>> waiters =
            java.util.Collections.synchronizedMap(new java.util.HashMap<String, java.util.List<ImageView>>());

    public static void load(final String url, final ImageView view) {
        if (url == null || url.length() == 0) return;
        Bitmap b = cache.get(url);
        if (b != null) { view.setImageBitmap(b); return; }
        view.setTag(url);
        boolean start;
        synchronized (waiters) {
            java.util.List<ImageView> w = waiters.get(url);
            start = (w == null);
            if (start) { w = new java.util.ArrayList<ImageView>(); waiters.put(url, w); }
            w.add(view);
        }
        if (!start) return;
        new Thread(new Runnable() { public void run() {
            Bitmap bmp = null;
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
                c.setConnectTimeout(8000); c.setReadTimeout(8000);
                c.setRequestProperty("User-Agent", Api.USER_AGENT);
                InputStream in = c.getInputStream();
                bmp = BitmapFactory.decodeStream(in);
                in.close();
                if (bmp != null) cache.put(url, bmp);
            } catch (Exception ignored) {
            } finally {
                java.util.List<ImageView> w;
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
        }}).start();
    }
}
