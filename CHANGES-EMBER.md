# CHANGES-EMBER.md — LeoIPTV perfecting pass (fresh eyes)

Date: 2026-12-14 (workspace clock). Scope: read the whole tree as new work —
all 18 Java files under `app/java/com/leo/iptv/`, `AndroidManifest.xml`, all
layouts/drawables/values, `build-apk.sh`, README. Own Xtream/M3U login only;
no bundled content was added and no credentials exist in the tree (checked:
only `example.com` hint strings in layouts/README). No redesign, no new
features, no layout or content changes beyond what is listed under Fixes.
No git operations (this workspace copy has no `.git`). No emulator started.

Removals: none. No source, resource, or data file was deleted. Temporary
build symlinks and the `build/` output directory created for verification
were removed again (see Verification).

## Fixes applied (smallest correct change each)

1. **Api.normalizeHost doubled the scheme for upper-case hosts.**
   `HTTP://example.com` became `http://HTTP://example.com` because the
   scheme check was case-sensitive. Now case-insensitive
   (`regionMatches(true, ...)`). [pinned by test]
2. **Stream URLs broke when the Xtream username/password contained URL
   specials.** `/live/<user>/<pass>/<id>.ts` (and movie/series equivalents)
   interpolated credentials raw, so a `/`, `?`, `#`, space, etc. in the
   password corrupted the URL. Segments now go through new
   `Api.encPath` (query-encoding with `+` corrected to `%20` for paths).
   [pinned by test]
3. **Series seasons sorted as strings: S10 came before S2.**
   `Collections.sort(keys)` on season keys. Now numeric-aware via new
   `Api.compareSeason` (numeric when both parse as ints, else
   lexicographic). [pinned by test]
4. **Api.epgCache was a plain HashMap shared across threads** (written by
   background EPG loaders, read on the UI thread). Now a
   `ConcurrentHashMap`.
5. **A failed EPG fetch poisoned the session cache.** `shortEpg` cached
   the empty result even when the request threw, so one transient failure
   made a channel show "no guide data" until the app restarted. Empty
   results are no longer cached. (Positive entries still never expire —
   see Found-not-fixed F3.)
6. **Item null-safety:** `initials()` NPEd on a null name and `color()`
   NPEd on a null group. Both now treat null as empty. [pinned by test]
7. **JSON list parsing lost everything after one corrupt entry.**
   `Item.listFromJson` / `Profile.listFromJson` aborted the whole loop on
   the first bad element. Each entry is now skipped individually.
8. **Episode JSON round-trip discarded saved group/type.**
   `Item.fromJson` forced parent group + `"SERIES"` despite `toJson`
   storing the episode's own values. Stored values are now honoured
   (parent group / SERIES remain the fallbacks for old data).
9. **PlaylistParser dropped entries.** (a) Single-quoted attributes
   (`group-title='Movies'`) were ignored, misclassifying movies as LIVE
   and losing `tvg-name`. (b) Only `http*` URL lines were accepted, so
   `rtmp://` (and any non-http scheme) entries vanished. (c) A bare URL
   with no preceding `#EXTINF` produced an empty name/group. All three
   fixed; defaults are now consistently "Unnamed channel" / "General".
   [pinned by test]
10. **Continue Watching math overflowed int past ~6 hours.**
    `position * 100 / duration` wraps negative once position exceeds
    21,474,836 ms, breaking both the 90%-finished check in
    `ProgressStore.save` and `Entry.pct()` progress bars for long
    movies. Extracted `ProgressStore.pctOf` using long math, used by
    both. [pinned by test]
11. **Deleting a profile from the Login screen left its data behind.**
    Settings deleted cache + progress too, but the Login saved-user
    Delete path only removed the SharedPreferences entry — cached
    provider data (file names and JSON contain credential-bearing
    stream URLs) and resume entries survived forever. `Prefs.
    deleteProfile` now also clears `DataCache` and `ProgressStore`
    entries for the profile, so every caller is covered (Settings'
    existing explicit calls remain and are harmless duplicates).
12. **Login screen stayed on the back stack.** After save/enter,
    BACK from Home returned to the login form for an already-saved
    profile, contradicting the auto-login design. `openHome()` now
    finishes Login. Also null-guarded `onResume`/`setStatus` for the
    auto-login redirect path where views were never created.
13. **Cards went blank when a logo download failed.** The initials tile
    was hidden whenever a logo URL existed, before knowing the download
    would succeed. The tile now stays behind the logo (initials +
    colour set in both branches), so failures show initials.
14. **LogoCache races and duplicate downloads.** The LRU map was
    unsynchronized (UI reads vs loader-thread writes) — now a
    synchronized map. Concurrent requests for the same URL (e.g. card
    + hero backdrop) each downloaded separately — now one download
    serves all waiting views (per-URL waiter list, each view still
    tag-checked before display). Requests also lacked the app
    User-Agent that API/stream calls send; added.
15. **Home Recently Added could loop forever on provider failure.**
    `fetchKind` failure saved nothing, then `loadRecentRow` re-fetched
    the still-missing kind, again and again. Now one fetch attempt per
    kind per Home resume (flags reset in `onResume`).
16. **Browse: slow responses could display/cache under the wrong
    category.** Tapping category A then B quickly let A's late response
    overwrite B's list and be saved to B's cache key (`catKey()` was
    evaluated at callback time) — cache poisoning. Added generation
    counters for category loads and item loads in Browse (and channel
    loads in Guide): stale callbacks return without touching UI or
    cache, and item saves use the key captured at request time.
    Same guard pattern applied to Browse `loadXtreamCats`/`loadM3u`/
    `refreshCurrent` chains and Guide `loadChannels`.
17. **Browse Favorites mode launched Xtream series with an empty URL.**
    Series items from the provider list have `url=""` until episodes
    are fetched; the FAV direct-play branch sent them straight to the
    player. Xtream SERIES items now take the existing series-info flow
    in every mode (Home already did this correctly).
18. **Browse sidebar category tiles always showed "?".** The tile item
    was built with an empty name (`new Item("", label, ...)`), so
    `initials()` returned "?". Now built from the label.
19. **Browse re-read the progress file on every search keystroke.**
    `applyFilter` (called per character from the search dialog) reloaded
    `ProgressStore` from disk on the UI thread. The reload moved to
    `finishLoad`; filtering no longer touches disk.
20. **Browse stale resume state after returning from the player.**
    `onResume` only refreshed FAV mode, so a just-watched movie did not
    appear in Continue Watching and the hero still said "Play" until a
    category reload. Non-FAV resume now reloads progress, rebuilds the
    extra rows, and refreshes the hero. (Main row is not rebuilt.)
21. **Browse main-row focus did a linear scan per focus move** over the
    full `shown` list (string key built per item) even though the card
    position was already captured. Uses the captured position now.
22. **Movie-detail favorite toggle left stale UI.** Toggling favorite
    from `showMovieDetail` did not refresh the hero button or the
    Favorites row behind the dialog. Both refresh now.
23. **Player channel-zap wrote the old stream's position onto the new
    item.** Zap updated `pos` first, then `playCurrent()` saved progress
    — using the new item's key with the still-loaded old video's
    position/duration, corrupting the new item's resume entry (and
    potentially deleting a genuine one at ≥90%). Zap now saves before
    changing `pos`; the save was removed from `playCurrent` and added
    explicitly to the retry path (initial entry needs no save).
24. **Player:** +30s seek could seek past the end (now clamped to the
    known duration), and the player clock format (`75:30` for ≥1h)
    differed from Continue Watching (`1:15:30`). `fmt` now delegates
    to `ProgressStore.fmtTime`.
25. **Guide** stale-response guard (see 16).
26. **SearchActivity swallowed load failures and raced the UI.**
    `loadKind` ignored `err`, chained LIVE→MOVIE→SERIES regardless, and
    mutated `all` on the background thread while search read it on UI.
    Errors now show in the status line and stop the chain; `all` is
    mutated only on the UI thread (already-loaded kinds stay
    searchable).
27. **DataCache filename collisions after truncation.**
    `safe()` cut names at 60 chars, so two long profile names sharing a
    prefix mapped to the same cache file. Past 60 chars the name now
    keeps a hash of the full string (51 chars + `-` + hex). Existing
    over-long cache files simply miss and refetch. `safe` became
    package-private so the test can pin it. [pinned by test]

## Tests

There was no test harness in the repo. Added a minimal plain-JVM harness
(no JUnit, no emulator, no network): `tests/LeoTests.java` +
`tests/run-tests.sh`, compiling the Android-free subset (Api, Item,
Profile, PlaylistParser, ProgressStore, DataCache) against the SDK
android.jar and running assertions. It lives outside `app/` so
`build-apk.sh` is unaffected.

- Pre-fix run (helpers stubbed in, logic untouched): FAILs observed for
  normalizeHost upper/mixed-case scheme (2), M3U count + single-quote
  attributes + MOVIE/SERIES typing + rtmp entry (then the run aborted
  on the shifted list index) — authentic failures for fixes 1 and 9.
  (That pre-fix run aborted at the M3U section, so the later sections
  were first exercised post-fix.)
  A first run before any helper existed failed to compile with 14
  errors (missing `encPath`/`compareSeason`, private `safe`).
- Post-fix run: **53 pass, 0 fail, exit 0** (`RESULT pass=53 fail=0`).
  One initial failure was a wrong expectation in my own new test
  ("BBC One" initials are `BO`, first letters of the two words — the
  code was correct); corrected the test, not the code.
- Pinned: normalizeHost (7), encPath (4), compareSeason (5), fmtExp (3),
  PlaylistParser incl. single-quote/scheme/orphan cases (14),
  Item initials/color/key incl. null guards (8), ProgressStore
  fmtTime/fmtLeft/pct incl. >6h overflow cases (8), DataCache.safe (4).
  Total: 53 checks.
- Not pinnable on this harness (documented, not faked): anything that
  calls Android runtime APIs — org.json parsing/persistence round-trips
  (android.jar stubs throw), Base64 EPG decoding, SharedPreferences,
  DataCache file IO, all Activity/UI behaviour, and the async guards
  (fixes 14–26 are compile-verified only). Those need a device/emulator,
  which this pass must not start.

## Build verification (exact)

`./build-apk.sh` run unmodified from the repo directory. The script
expects siblings `../jdk`, `../sdk`, `../debug.keystore` (per README);
on this machine the real toolchain lives at `~/jdks/jdk17`,
`~/Android/Sdk`, and `~/.android/debug.keystore`, so temporary symlinks
with those names were created in the workspace root (outside the repo),
the build was run, and the symlinks plus `LeoIPTV/build/` were deleted
afterwards. No keystore ever entered the tree.

- Attempt 1: exit 1 — one compile error in my LogoCache edit
  (`bmp` not effectively final for the inner runnable). Fixed, rebuilt.
- Attempt 2: **exit 0, BUILD OK**. Output APK
  `build/out/LeoIPTV-v3.0.apk`, 96,423 bytes,
  `package: name='com.leo.iptv' versionCode='6' versionName='3.0'`,
  minSdk 24 / targetSdk 34. aapt2 compile+link, javac, d8, zipalign
  (`zipalign: OK`), apksigner sign+verify (debug certificate) all
  passed per script output. One pre-existing-style javac note:
  "Some input files use or override a deprecated API" (not introduced
  by these fixes; script compiles with `-nowarn` but the note prints).
- The APK was deleted with the rest of `build/` after verification, so
  the tree contains no .apk. `aapt dump badging` output above is the
  corroboration recorded from the run; no emulator/device launch was
  performed (forbidden by the brief).

## Found-not-fixed (mechanism; needs owner/product decision or larger change)

- **F1. Favorites and Recent are global, not per-profile.**
  `Prefs` stores `favorites`/`recent` under shared keys while
  DataCache (per profile+kind files) and ProgressStore (per-entry
  `profile` field) are scoped. After Switch user or after deleting a
  profile, favorites still hold the previous provider's items —
  including credential-bearing Xtream URLs — and still play against
  that provider. The Settings delete dialog explicitly says
  "Favorites and recent are kept", so this reads as intended;
  scoping them needs a storage migration and a decision about legacy
  entries. Not changed.
- **F2. Continue Watching shows every profile's entries.**
  Home/Browse load the whole ProgressStore into `progressMap` without
  filtering by `Entry.profile`, even though the field exists and is
  written by the current player. Same family as F1; filtering would
  hide legacy entries saved with `profile=""`, so it was left rather
  than half-fixed.
- **F3. Positive EPG cache never expires within a session.**
  `Api.epgCache` keeps Now/Next until process death (fix 5 only stops
  caching failures). Reopening the Guide later in the same session can
  show a stale programme. A TTL is a product choice (value? store
  fetch time?) — left.
- **F4. Base64 EPG-title heuristic can mangle plain titles.**
  `decodeTitle` decodes anything matching the base64 alphabet that
  decodes to printable text. A plain one-word title that happens to be
  valid base64 for printable bytes would be replaced by gibberish.
  Tightening (canonical re-encode check, padding rules) risks breaking
  real provider titles, so the documented heuristic stays.
- **F5. LogoCache bounds entry count, not bytes.**
  200 full-size decoded bitmaps can still pressure a low-memory TV's
  heap (no downsampling; views are unmeasured when loading starts).
  Proper fix needs decode-time sampling to a max dimension — left.
- **F6. DataCache writes are not atomic.**
  `save` truncates in place; a crash or concurrent read mid-write
  yields corrupt JSON, which loaders already treat as "no cache" and
  refetch (self-healing, wasted fetch only). Temp-file + rename was
  left out for minimality. Relatedly, `clearProfile` deletes by
  `safe(profile)+"__"` prefix, and because `safe` keeps underscores, a
  profile literally named e.g. `a__items` shares the `a__` prefix —
  contrived, left (fixing means changing the filename scheme).
- **F7. `LeoIPTV-main (1).zip` in the repo is a different revision.**
  61 files including `DashboardActivity`, `Artwork`,
  `HeldChannel`, `ReturnTicket`, `activity_dashboard.xml`,
  `values/styles.xml`, and `.github/workflows/build-tv.yml` — none of
  which exist in this tree, whose `HomeActivity`/`Ui`/`Cards` are
  absent from the zip. It may be the only copy of that revision, so it
  was neither deleted nor merged (merging would be redesign/new
  features, outside the brief). Owner: pick the canonical source,
  remove or relocate the archive, consider a `*.zip` gitignore entry.
- **F8. Guide and Search ignore the data cache.**
  Browse/Home are cache-first per profile+mode+category; Guide always
  fetches categories + streams + per-channel EPG, and Search always
  fetches LIVE+MOVIE+SERIES. Perf/data-use inconsistency; wiring the
  cache into them is behaviour change beyond a smallest fix.
- **F9. Guide re-binds the whole list per channel EPG reply.**
  `notifyDataSetChanged` fires per arrival (hundreds of relayouts in a
  large category). Batching was left out.
- **F10. Series episode dialogs can stack out of order.**
  Rapid taps on two series (Home/Browse `openSeries`, Search
  `playSeries`) have no generation guard, unlike the list loads fixed
  in 16/25. Minor; left.
- **F11. Player housekeeping edges.** The 1s progress tick keeps
  posting while paused (removed only in `onDestroy`), and the overlay
  auto-hides after 5s even while one of its buttons has focus
  (DPAD_CENTER then routes to the hidden button via
  `getCurrentFocus() instanceof Button`). Left.
- **F12. No auto-advance on completion.** `onCompletion` only saves
  progress; the next episode must be zapped to manually. Appears
  intentional; left.
- **F13. Dead code kept.** `Ui.focusScale` has no callers;
  `ProgressStore.get`/`remove` and `Prefs.recent()` (getter) are
  unused; colors `leo_bg`/`leo_panel` and drawable `card_bg.xml` are
  unreferenced. Harmless public helpers — removal disclosed as
  considered and skipped to keep the pass minimal.
- **F14. Double-tap on Login save buttons** can start parallel
  validations. `finish()` now limits the damage; disabling buttons
  in-flight was left.
- **F15. Focus after returning from the player is best-effort.**
  Rows are rebuilt on resume (pre-existing pattern; fix 20 rebuilds
  only Browse extra rows). Where focus lands when the previously
  focused card was in a rebuilt row could not be verified without a
  device.
- **F16. Build script sharp edges (left as documented).**
  `build-apk.sh` requires sibling `../jdk`, `../sdk`,
  `../debug.keystore`; `apksigner verify` failure is masked with
  `|| true` (the script still prints certs and zipalign/badging gate
  the result here); `-source 8` is deprecated on newer JDKs.
- **F17. Search scope inconsistency.** SearchActivity matches item
  names only; Browse search also matches group. Searching before the
  initial load finishes also reports "No matches" rather than
  "still loading". Left as behaviour decisions.
- **F18. Settings clear-actions give no feedback** (no toast/status;
  the buttons silently clear). Left.
- **F19. Cleartext by design.** Manifest sets
  `usesCleartextTraffic=true` and `normalizeHost` defaults bare hosts
  to `http://` — required for providers that only offer http (Xtream
  URLs carry credentials by protocol design), but an https-capable
  provider should be entered with `https://` (preserved verbatim by
  fix 1). Not changed.
- **F20. ProgressStore/DataCache file IO mostly on the UI thread**
  (small files; the per-keystroke case was fix 19). Left.

## Unverified plainly

- Everything Activity/UI/runtime in fixes 12–26 is verified only by
  compilation (full APK build) and code inspection. No emulator or
  device run was done (brief forbids starting one), so focus,
  dialogs, playback, save/restore, and cache behaviour on a real
  provider are unproven.
- org.json persistence round-trips (fixes 7, 8) and base64 EPG decode
  (unchanged) cannot execute against android.jar stubs on the JVM;
  they are not covered by the 53 tests.
- Manual flows (login, refresh, zap, resume) need the owner's device
  with their own provider login; nothing network-facing was exercised
  here (tests are offline by construction).

## Files changed

- `app/java/com/leo/iptv/Api.java` (fixes 1–5)
- `app/java/com/leo/iptv/Item.java` (6–8), `Profile.java` (7)
- `app/java/com/leo/iptv/PlaylistParser.java` (9)
- `app/java/com/leo/iptv/ProgressStore.java` (10)
- `app/java/com/leo/iptv/DataCache.java` (27), `Prefs.java` (11)
- `app/java/com/leo/iptv/LogoCache.java` (14), `Cards.java` (13)
- `app/java/com/leo/iptv/LoginActivity.java` (12)
- `app/java/com/leo/iptv/HomeActivity.java` (15)
- `app/java/com/leo/iptv/BrowseActivity.java` (16, 18–22)
- `app/java/com/leo/iptv/PlayerActivity.java` (23, 24)
- `app/java/com/leo/iptv/GuideActivity.java` (16/25)
- `app/java/com/leo/iptv/SearchActivity.java` (26)
- Added: `tests/LeoTests.java`, `tests/run-tests.sh`, this file.
- Unchanged: `Ui.java`, `Play.java`, `SettingsActivity.java`,
  `AndroidManifest.xml`, every file under `app/res/`, `README.md`,
  `build-apk.sh`, `.gitignore`, and `LeoIPTV-main (1).zip` (see F7).
