package com.leo.iptv;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class Prefs {
    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("leo_iptv", Context.MODE_PRIVATE);
    }
    public static List<Profile> profiles(Context c) {
        return Profile.listFromJson(sp(c).getString("profiles", ""));
    }
    public static void saveProfiles(Context c, List<Profile> ps) {
        sp(c).edit().putString("profiles", Profile.listToJson(ps)).apply();
    }
    public static void addOrReplaceProfile(Context c, Profile p) {
        List<Profile> ps = profiles(c);
        for (int i = ps.size() - 1; i >= 0; i--)
            if (ps.get(i).name.equals(p.name)) ps.remove(i);
        ps.add(p);
        saveProfiles(c, ps);
    }
    public static void deleteProfile(Context c, String name) {
        List<Profile> ps = profiles(c);
        for (int i = ps.size() - 1; i >= 0; i--)
            if (ps.get(i).name.equals(name)) ps.remove(i);
        saveProfiles(c, ps);
        if (name.equals(currentName(c))) sp(c).edit().remove("current").apply();
        // Cached provider data (contains credential-bearing stream URLs)
        // and resume entries for this profile must not outlive the login,
        // whichever screen performed the delete.
        DataCache.clearProfile(c, name);
        ProgressStore.clearProfile(c, name);
    }
    public static String currentName(Context c) { return sp(c).getString("current", ""); }
    public static void setCurrent(Context c, String name) {
        sp(c).edit().putString("current", name).apply();
    }
    public static Profile current(Context c) {
        String n = currentName(c);
        for (Profile p : profiles(c)) if (p.name.equals(n)) return p;
        return null;
    }
    // Favorites are parsed once per process and cached (with a key set
    // for isFav): isFav() runs inside every hero/focus update, so the
    // old parse-per-call re-read the whole favorites JSON on each D-pad
    // move. Writes invalidate the cache; favorites() returns a copy so
    // callers may mutate their list freely. Single-process app, and
    // toggle/clear are the only writers, so the cache cannot go stale.
    private static List<Item> favCache;
    private static Set<String> favKeys;
    private static void loadFavCache(Context c) {
        favCache = Item.listFromJson(sp(c).getString("favorites", ""));
        favKeys = new HashSet<String>();
        for (Item f : favCache) favKeys.add(f.key());
    }
    public static List<Item> favorites(Context c) {
        synchronized (Prefs.class) {
            if (favCache == null) loadFavCache(c);
            return new ArrayList<Item>(favCache);
        }
    }
    public static boolean isFav(Context c, Item it) {
        if (it == null) return false;
        synchronized (Prefs.class) {
            if (favCache == null) loadFavCache(c);
            return favKeys.contains(it.key());
        }
    }
    public static void toggleFav(Context c, Item it) {
        synchronized (Prefs.class) {
            List<Item> f = favorites(c);
            boolean found = false;
            for (int i = f.size() - 1; i >= 0; i--) {
                if (f.get(i).key().equals(it.key())) { f.remove(i); found = true; }
            }
            if (!found) f.add(it);
            sp(c).edit().putString("favorites", Item.listToJson(f)).apply();
            favCache = null; favKeys = null;
        }
    }
    public static void clearFavs(Context c) {
        synchronized (Prefs.class) {
            sp(c).edit().remove("favorites").apply();
            favCache = null; favKeys = null;
        }
    }
    public static List<Item> recent(Context c) { return Item.listFromJson(sp(c).getString("recent", "")); }
    public static void addRecent(Context c, Item it) {
        List<Item> r = recent(c);
        for (int i = r.size() - 1; i >= 0; i--) if (r.get(i).key().equals(it.key())) r.remove(i);
        r.add(0, it);
        while (r.size() > 8) r.remove(r.size() - 1);
        sp(c).edit().putString("recent", Item.listToJson(r)).apply();
    }
    public static void clearRecent(Context c) { sp(c).edit().remove("recent").apply(); }
    // v2.2: how many item cards fit across one row (3–6, default 4).
    // Fewer per row = bigger cards and posters.
    public static int itemsPerRow(Context c) {
        int n = sp(c).getInt("items_per_row", 4);
        if (n < 3) return 3;
        if (n > 6) return 6;
        return n;
    }
    public static void setItemsPerRow(Context c, int n) {
        if (n < 3) n = 3;
        if (n > 6) n = 6;
        sp(c).edit().putInt("items_per_row", n).apply();
    }
}
