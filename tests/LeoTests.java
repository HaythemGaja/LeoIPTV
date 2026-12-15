package com.leo.iptv;

import java.util.List;
import java.util.Locale;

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
        eq("key", "1:nu", new Item("n", "", "LIVE", "u", "").key());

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

        // ---- Second pass: Item.key must not collide across the name/url boundary ----
        eq("key length-prefixed", "1:nu", new Item("n", "", "LIVE", "u", "").key());
        ok("key newline names differ",
            !new Item("a\nb", "", "LIVE", "c", "").key()
                .equals(new Item("a", "", "LIVE", "b\nc", "").key()));
        eq("key null name", "0:u", new Item(null, "", "LIVE", "u", "").key());

        // ---- Second pass: initials treat punctuation as a word break ----
        eq("initials hyphenated", "SM", new Item("Spider-Man", "", "LIVE", "u", "").initials());
        eq("initials hyphen two words", "BO", new Item("BBC-One", "", "LIVE", "u", "").initials());

        // ---- Second pass: case mapping must not depend on the device locale ----
        Locale prevLocale = Locale.getDefault();
        try {
            Locale.setDefault(new Locale("tr", "TR"));
            ok("color KIDS in tr locale",
                new Item("x", "KIDS", "LIVE", "u", "").color() == 0xFFD97706);
            eq("initials istanbul in tr locale", "IS",
                new Item("istanbul", "", "LIVE", "u", "").initials());
        } finally { Locale.setDefault(prevLocale); }

        // ---- Second pass: M3U name keeps commas inside the name/attributes ----
        List<Item> comma = PlaylistParser.parseM3U(
            "#EXTINF:-1 group-title=\"News, World\",BBC One, HD\n"
            + "http://cdn.example.com/bbc.ts\n");
        eq("m3u comma count", 1, comma.size());
        eq("m3u comma-in-name kept", "BBC One, HD", comma.get(0).name);
        eq("m3u comma-in-group kept", "News, World", comma.get(0).group);

        // ---- Second pass: sanitized cache names must not collide with clean ones ----
        ok("safe sanitized differs from clean", !DataCache.safe("a/b").equals(DataCache.safe("a_b")));
        ok("safe space differs from underscore", !DataCache.safe("a b").equals(DataCache.safe("a_b")));
        eq("safe clean underscore unchanged", "a_b", DataCache.safe("a_b"));
        ok("safe sanitized keeps hash suffix", DataCache.safe("a/b").startsWith("a_b-"));

        // ---- Pass 3: Api.safeMsg must not display credentials from exception messages ----
        // MalformedURLException messages embed the full user-typed URL
        // ("no protocol: <url>"), e.g. an M3U URL pasted without a scheme
        // still carries its ?token=... into the on-screen error.
        eq("safeMsg strips query with token",
            "no protocol: cdn.example.com/list.m3u",
            Api.safeMsg(new java.net.MalformedURLException(
                "no protocol: cdn.example.com/list.m3u?token=SECRETTOKEN")));
        eq("safeMsg strips Xtream query credentials",
            "no protocol: ht!tp://panel.example.com/player_api.php",
            Api.safeMsg(new java.net.MalformedURLException(
                "no protocol: ht!tp://panel.example.com/player_api.php?username=u&password=SECRET")));
        eq("safeMsg masks bare password assignment",
            "login password=*** failed",
            Api.safeMsg(new Exception("login password=SECRET failed")));
        eq("safeMsg masks uppercase PASSWORD",
            "PASSWORD=***",
            Api.safeMsg(new Exception("PASSWORD=SECRET")));
        eq("safeMsg plain message unchanged", "connect timed out",
            Api.safeMsg(new Exception("connect timed out")));
        eq("safeMsg hostname unchanged", "nonexistent.invalid.",
            Api.safeMsg(new java.net.UnknownHostException("nonexistent.invalid.")));
        eq("safeMsg http status unchanged", "Server returned HTTP 404",
            Api.safeMsg(new Exception("Server returned HTTP 404")));

        // ---- Pass 3: manifest security pins (backup off; only launcher exported) ----
        String manifest = "";
        try { manifest = new String(java.nio.file.Files.readAllBytes(
            java.nio.file.Paths.get("app/AndroidManifest.xml")), "UTF-8"); }
        catch (Exception ex) { ok("manifest readable: " + ex, false); }
        ok("manifest allowBackup=false", manifest.contains("android:allowBackup=\"false\""));
        ok("manifest exactly one exported=true",
            manifest.split("android:exported=\"true\"", -1).length - 1 == 1);
        ok("manifest non-launcher activities exported=false",
            manifest.split("android:exported=\"false\"", -1).length - 1 >= 6);

        System.out.println("RESULT pass=" + pass + " fail=" + fail);
        System.exit(fail == 0 ? 0 : 1);
    }
}
