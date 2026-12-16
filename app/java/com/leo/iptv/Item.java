package com.leo.iptv;

import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

// One playable entry from the user's own provider. No bundled content.
public class Item {
    public String name, group, type, url, desc;
    public String id = "", catId = "", logo = "", rating = "", plot = "";
    public String year = "", duration = "", ext = "";
    // v2.1: Unix timestamp (seconds) of when the provider added this item.
    // 0 = provider gave no date (live streams and M3U entries usually have
    // none). Only items with added > 0 appear in the Recently Added row.
    public long added = 0;
    public List<Item> episodes = new ArrayList<Item>();

    public Item(String name, String group, String type, String url, String desc) {
        this.name = name; this.group = group; this.type = type; this.url = url; this.desc = desc;
    }
    // Length-prefixed so a name/url boundary can never collide (a plain
    // name + separator + url key conflates ("a\nb","c") with ("a","b\nc"),
    // and a null name with the literal name "null").
    public String key() {
        String n = name == null ? "" : name;
        String u = url == null ? "" : url;
        return n.length() + ":" + n + u;
    }
    public boolean isLive() { return "LIVE".equals(type); }

    private static boolean isAlnum(char c) {
        return (c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9');
    }
    // Hand scan (no regex): initials()/color() run per card build and per
    // list-row bind, and the old replaceAll compiled a Pattern on every
    // call. Punctuation is a word break, not deleted: "Spider-Man" ->
    // "SM", not "SP". Case mapping uses ROOT so a Turkish locale cannot
    // turn "i" into a dotted capital. Output is identical to the regex
    // version (pinned by tests).
    public String initials() {
        String n = name == null ? "" : name;
        int len = n.length(), i = 0;
        while (i < len && !isAlnum(n.charAt(i))) i++;
        if (i >= len) return "?";
        int w1s = i;
        while (i < len && isAlnum(n.charAt(i))) i++;
        int w1e = i;
        while (i < len && !isAlnum(n.charAt(i))) i++;
        if (i >= len) return n.substring(w1s, Math.min(w1e, w1s + 2)).toUpperCase(Locale.ROOT);
        char a = n.charAt(w1s), b = n.charAt(i);
        return ("" + a + b).toUpperCase(Locale.ROOT);
    }
    private static boolean containsCi(String s, String needle) {
        int n = needle.length();
        for (int i = 0; i + n <= s.length(); i++)
            if (s.regionMatches(true, i, needle, 0, n)) return true;
        return false;
    }
    public int color() {
        // Case-insensitive contains without lower-casing a copy per call
        // (same Locale-independent result for the ASCII needles below).
        String g = group == null ? "" : group;
        if (containsCi(g, "news")) return 0xFF2563EB;
        if (containsCi(g, "sport")) return 0xFF16A34A;
        if (containsCi(g, "movie")) return 0xFFE50914;
        if (containsCi(g, "kid")) return 0xFFD97706;
        if (containsCi(g, "doc")) return 0xFF7C3AED;
        if (containsCi(g, "music")) return 0xFFDB2777;
        if (containsCi(g, "series")) return 0xFF0891B2;
        return 0xFF00C2A8;
    }
    public JSONObject toJson() {
        try {
            JSONObject o = new JSONObject();
            o.put("name", name); o.put("group", group); o.put("type", type);
            o.put("url", url); o.put("desc", desc);
            o.put("id", id); o.put("catId", catId); o.put("logo", logo);
            o.put("rating", rating); o.put("plot", plot); o.put("year", year);
            o.put("duration", duration); o.put("ext", ext);
            o.put("added", added);
            JSONArray ep = new JSONArray();
            for (Item e : episodes) {
                JSONObject eo = new JSONObject();
                eo.put("name", e.name); eo.put("url", e.url); eo.put("group", e.group);
                eo.put("type", e.type); eo.put("id", e.id);
                ep.put(eo);
            }
            o.put("episodes", ep);
            return o;
        } catch (Exception e) { return new JSONObject(); }
    }
    public static Item fromJson(JSONObject o) {
        Item it = new Item(o.optString("name", "?"), o.optString("group", ""),
                o.optString("type", "LIVE"), o.optString("url", ""), o.optString("desc", ""));
        it.id = o.optString("id", ""); it.catId = o.optString("catId", "");
        it.logo = o.optString("logo", ""); it.rating = o.optString("rating", "");
        it.plot = o.optString("plot", ""); it.year = o.optString("year", "");
        it.duration = o.optString("duration", ""); it.ext = o.optString("ext", "");
        it.added = o.optLong("added", 0);
        JSONArray ep = o.optJSONArray("episodes");
        if (ep != null) {
            for (int i = 0; i < ep.length(); i++) {
                JSONObject eo = ep.optJSONObject(i);
                if (eo != null) {
                    Item e = new Item(eo.optString("name"), eo.optString("group", it.group),
                            eo.optString("type", "SERIES"), eo.optString("url"), "");
                    e.id = eo.optString("id", "");
                    it.episodes.add(e);
                }
            }
        }
        return it;
    }
    public static String listToJson(List<Item> items) {
        JSONArray a = new JSONArray();
        for (Item it : items) a.put(it.toJson());
        return a.toString();
    }
    public static List<Item> listFromJson(String s) {
        List<Item> out = new ArrayList<Item>();
        if (s == null || s.length() == 0) return out;
        try {
            JSONArray a = new JSONArray(s);
            // Skip a single corrupt entry instead of losing the whole list.
            for (int i = 0; i < a.length(); i++) {
                try { out.add(fromJson(a.getJSONObject(i))); }
                catch (Exception ignored) {}
            }
        } catch (Exception ignored) {}
        return out;
    }
}
