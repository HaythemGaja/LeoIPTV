package com.leo.iptv;

import java.util.List;

// Minimal plain-JVM regression tests (no JUnit, no emulator, no network).
// Covers only pure logic that does not call stubbed Android APIs at runtime:
// Api.normalizeHost/encPath/compareSeason/fmtExp, PlaylistParser, Item
// initials/color/key, ProgressStore pct/fmtTime/fmtLeft, DataCache.safe.
// Run via tests/run-tests.sh. Exits non-zero if any check fails.
public class LeoTests {
    private static int pass = 0, fail = 0;
    private static void ok(String name, boolean cond) {
        if (cond) { pass++; System.out.println("PASS " + name); }
        else { fail++; System.out.println("FAIL " + name); }
    }
    private static void eq(String name, Object want, Object got) {
        boolean c = want == null ? got == null : want.equals(got);
        if (!c) System.out.println("  want=[" + want + "] got=[" + got + "]");
        ok(name, c);
    }

    public static void main(String[] args) {
        // ---- Api.normalizeHost ----
        eq("normalizeHost null", "", Api.normalizeHost(null));
        eq("normalizeHost empty", "", Api.normalizeHost(""));
        eq("normalizeHost bare host", "http://example.com:8080", Api.normalizeHost("example.com:8080"));
        eq("normalizeHost trims trailing slash", "http://example.com", Api.normalizeHost(" example.com/ "));
        eq("normalizeHost keeps https", "https://example.com", Api.normalizeHost("https://example.com/"));
        eq("normalizeHost upper scheme kept", "HTTP://example.com", Api.normalizeHost("HTTP://example.com"));
        eq("normalizeHost mixed scheme kept", "Http://example.com", Api.normalizeHost("Http://example.com"));

        // ---- Api.encPath (stream URL segments: user/pass must not break the URL) ----
        eq("encPath plain", "user01", Api.encPath("user01"));
        eq("encPath space/slash/question", "a%20b%2Fc%3Fd%23e", Api.encPath("a b/c?d#e"));
        eq("encPath plus/percent", "a%2Bb%25c", Api.encPath("a+b%c"));
        eq("encPath null", "", Api.encPath(null));

        // ---- Api.compareSeason (numeric season order: 2 before 10) ----
        ok("season 2 < 10", Api.compareSeason("2", "10") < 0);
        ok("season 10 > 2", Api.compareSeason("10", "2") > 0);
        ok("season 1 < 2", Api.compareSeason("1", "2") < 0);
        ok("season equal", Api.compareSeason("3", "3") == 0);
        ok("season fallback lexicographic", Api.compareSeason("Specials", "1") > 0);

        // ---- Api.fmtExp ----
        eq("fmtExp zero", "", Api.fmtExp("0"));
        eq("fmtExp junk passthrough", "soon", Api.fmtExp("soon"));
        ok("fmtExp epoch date", Api.fmtExp("1700049600").startsWith("2023-11-1"));

        // ---- PlaylistParser ----
        String m3u = "#EXTM3U\n"
            + "#EXTINF:-1 tvg-logo=\"http://img.example.com/a.png\" group-title=\"News\",BBC One\n"
            + "http://cdn.example.com/bbc.ts\n"
            + "#EXTINF:-1 tvg-name='Film Four' group-title='Movies',Film Four HD\n"
            + "https://cdn.example.com/film4.mp4\n"
            + "#EXTINF:-1 group-title=\"Series\",Some Show S01E02\n"
            + "rtmp://cdn.example.com/show2\n"
            + "#EXTINF:-1,Mystery Channel\n"
            + "http://cdn.example.com/mystery.ts\n";
        List<Item> items = PlaylistParser.parseM3U(m3u);
        eq("m3u count", 4, items.size());
        eq("m3u[0] name from after comma", "BBC One", items.get(0).name);
        eq("m3u[0] type LIVE", "LIVE", items.get(0).type);
        eq("m3u[0] logo", "http://img.example.com/a.png", items.get(0).logo);
        eq("m3u[1] single-quote tvg-name", "Film Four", items.get(1).name);
        eq("m3u[1] type MOVIE", "MOVIE", items.get(1).type);
        eq("m3u[2] rtmp url kept", "rtmp://cdn.example.com/show2", items.get(2).url);
        eq("m3u[2] type SERIES", "SERIES", items.get(2).type);
        eq("m3u[3] name fallback", "Mystery Channel", items.get(3).name);
        eq("m3u[3] group default", "General", items.get(3).group);
        eq("m3u null", 0, PlaylistParser.parseM3U(null).size());
        List<Item> orphan = PlaylistParser.parseM3U("http://cdn.example.com/bare.ts\n");
        eq("m3u orphan count", 1, orphan.size());
        eq("m3u orphan name default", "Unnamed channel", orphan.get(0).name);
        eq("m3u orphan group default", "General", orphan.get(0).group);

        // ---- Item ----
        eq("initials two words", "BO", new Item("BBC One", "News", "LIVE", "u", "").initials());
        eq("initials one word", "SK", new Item("Sky", "", "LIVE", "u", "").initials());
        eq("initials empty", "?", new Item("", "", "LIVE", "u", "").initials());
        eq("initials symbols only", "?", new Item("!!!", "", "LIVE", "u", "").initials());
        try { eq("initials null name", "?", new Item(null, "", "LIVE", "u", "").initials()); }
        catch (Exception e) { ok("initials null name (threw " + e + ")", false); }
        try { ok("color null group no crash", new Item("x", null, "LIVE", "u", "").color() == 0xFF00C2A8); }
        catch (Exception e) { ok("color null group no crash (threw " + e + ")", false); }
        ok("color news", new Item("x", "News HD", "LIVE", "u", "").color() == 0xFF2563EB);
        eq("key", "n\nu", new Item("n", "", "LIVE", "u", "").key());

        // ---- ProgressStore ----
        eq("fmtTime zero", "0:00", ProgressStore.fmtTime(0));
        eq("fmtTime 65s", "1:05", ProgressStore.fmtTime(65000));
        eq("fmtTime 1h5m30s", "1:05:30", ProgressStore.fmtTime(3930000));
        eq("fmtLeft", "45:00 left", ProgressStore.fmtLeft(900000, 3600000));
        eq("fmtLeft at end", "", ProgressStore.fmtLeft(3600000, 3600000));
        // >~6h positions overflow int32 when multiplied by 100 (old pct bug).
        ProgressStore.Entry e = new ProgressStore.Entry(
            new Item("Long", "", "MOVIE", "u", ""), 30000000, 36000000, 0, "");
        eq("pct long item 83%", 83, e.pct());
        ProgressStore.Entry done = new ProgressStore.Entry(
            new Item("Long", "", "MOVIE", "u", ""), 35900000, 36000000, 0, "");
        eq("pct long item 99%", 99, done.pct());
        eq("pct unknown duration", 0, new ProgressStore.Entry(
            new Item("x", "", "MOVIE", "u", ""), 5000, 0, 0, "").pct());

        // ---- DataCache.safe (cache filenames must not collide after truncation) ----
        String a = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa_profileA";
        String b = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa_profileB";
        ok("safe long names differ", !DataCache.safe(a).equals(DataCache.safe(b)));
        ok("safe long names <= 64 chars", DataCache.safe(a).length() <= 64);
        eq("safe short unchanged", "my-profile_1.ts", DataCache.safe("my-profile_1.ts"));
        eq("safe null", "", DataCache.safe(null));

        System.out.println("RESULT pass=" + pass + " fail=" + fail);
        System.exit(fail == 0 ? 0 : 1);
    }
}
