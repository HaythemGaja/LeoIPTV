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

---

# Second pass (fresh eyes again) — 2026-12-15

Scope: re-read the whole tree as new work on top of the first pass above
(nothing from fixes 1–27 or F1–F20 was redone; see the found-not-fixed
additions at the end of this section). No redesign, no new features, no
layout/content changes. Removals: none. No git operations, no emulator,
no credentials or keystores in the tree.

## Fixes applied (smallest correct change each)

- **S1. Home and Browse crashed building any row: `(LinearLayout)
  row.getParent()` on a `HorizontalScrollView` parent.** Every row
  LinearLayout (`h_cw_row`, `h_fav_row`, `h_recent_row`, `b_cw_row`,
  `b_fav_row`, `b_recent_row`) sits inside a `HorizontalScrollView` in
  the layouts, so the 12 casts in `HomeActivity.buildRows`/
  `fillRecentRow` and `BrowseActivity.buildExtraRows`/
  `buildContinueWatching` throw `ClassCastException` the first time any
  row visibility is set — Home on its first `onResume`, Browse on its
  first extra-rows build. The first pass was compile-verified only, so
  this shipped unnoticed. Casts are now to `View`. [compile-verified]
- **S2. Playing from a large list crashed `startActivity` with
  `TransactionTooLargeException`.** `Play.playWithResume` serialized the
  whole playlist (entire Browse category / Guide channel list / search
  results) into the Intent's `items` extra; a few thousand items pass
  the ~1 MB binder transaction limit. The playlist now goes to
  `PlayerActivity` in memory (`Play.lastItems`, a defensive copy; the
  `items` extra is still honoured when present). If the process is
  killed while the player is open and Android recreates it from the
  Intent alone, the copy is gone and the player finishes instead of
  crashing. [compile-verified]
- **S3. Home hero kept a stale Play label after returning from the
  player.** `buildRows` only set the hero when `heroItem == null`, so
  the Browse fix 20 case (`onResume` rebuild) never refreshed Home's
  Resume label. The retained hero is now refreshed with fresh progress.
  [compile-verified]
- **S4. Home background fetch could save under the wrong profile.**
  `fetchKind`'s callback read the `profile` field for the cache key;
  `onResume` re-reads `Prefs.current()` into that field, so a profile
  change between fetch and callback would cache one provider's items
  under another's key. The callback now uses a snapshot taken at fetch
  time. [compile-verified]
- **S5. Sidebar HOME stacked a new HomeActivity on every visit.**
  Browse finished itself but left each previous Home underneath, so
  repeated Home→Browse→Home cycles accumulated stale Home instances
  and BACK walked through them. The HOME intent now carries
  `FLAG_ACTIVITY_CLEAR_TOP | FLAG_ACTIVITY_SINGLE_TOP`, reusing the
  existing Home. [compile-verified]
- **S6. `Item.key()` collided across the name/url boundary.**
  `name + "\n" + url` conflates `("a\nb", "c")` with `("a", "b\nc")`
  (provider names can contain newlines) and a null name with the
  literal name `"null"`, merging distinct favorites/progress entries.
  Keys are now length-prefixed (`n.length() + ":" + n + u`, nulls as
  empty). Keys are never persisted — they are recomputed from the
  stored Items — so existing favorites/progress keep matching.
  [pinned by test]
- **S7. `Item.initials()` glued hyphenated words together.**
  Non-alphanumerics were deleted, so "Spider-Man" showed "SP" and
  "BBC-One" showed "BB". Punctuation runs are now a word break
  (space), giving "SM" / "BO". [pinned by test]
- **S8. `Item` case mapping depended on the device locale.**
  `toLowerCase()`/`toUpperCase()` without a locale break in Turkish
  (`KIDS` did not match `kid` for the colour; `istanbul` upper-cased
  with a dotted İ). Both now use `Locale.ROOT`. [pinned by test]
- **S9. M3U display names containing commas were truncated.**
  The name fallback used `lastIndexOf(',')`, so
  `#EXTINF:-1 group-title="News, World",BBC One, HD` produced the name
  `"HD"`. The separator is now the first comma outside quotes
  (quote-aware scan, `lastIndexOf` kept only as the unbalanced-quote
  fallback). [pinned by test]
- **S10. `DataCache.safe()` sanitization collisions.**
  `"a/b"` and `"a b"` both sanitize to `"a_b"`, the same cache filename
  as a profile literally named `a_b` — shared cache files and
  cross-profile `clearProfile` deletes. A name changed by sanitizing
  now keeps a hash of the original (`a_b-<hex>`); clean names are
  unchanged, so existing profile/category/M3U filenames survive.
  Item keys contain `|`, so item cache filenames change once and
  refetch. [pinned by test]

## Tests (exact)

- Baseline before any second-pass edit: **53 pass, 0 fail, exit 0**
  (re-run this session).
- Added 14 pins to `tests/LeoTests.java` (S6: 3, S7: 2, S8: 2, S9: 3,
  S10: 4). Pre-fix run: **56 pass, 11 fail** — authentic failures for
  key format/collision/null, hyphen initials (2), both Turkish-locale
  checks, comma-in-name, and three of the four `safe` collision checks
  (the comma *count/group* and clean-name checks already passed).
- One first-pass expectation encoded the old defective format
  (the old key expectation); updated to the new pinned format "1:nu"
  (the same value the new length-prefix pin asserts). No other
  first-pass expectation changed.
- Post-fix run: **67 pass, 0 fail, exit 0** (`RESULT pass=67 fail=0`).
- Still not pinnable on this harness (documented, not faked): Android
  runtime behaviour (S1–S5 are compile-verified only), org.json
  round-trips and base64 EPG decode (android.jar stubs throw).

## Build verification (exact)

`./build-apk.sh` unmodified, via the same temporary toolchain symlinks
outside the repo as the first pass (`../jdk`, `../sdk`,
`../debug.keystore` → `~/jdks/jdk17`, `~/Android/Sdk`,
`~/.android/debug.keystore`), removed afterwards with `build/`:

- Attempt 1: **exit 0, BUILD OK**. `build/out/LeoIPTV-v3.0.apk`,
  96,423 bytes, `versionCode='6' versionName='3.0'`, minSdk 24 /
  targetSdk 34, zipalign OK, apksigner verify OK (debug certificate).
  Same known javac deprecated-API note. No `.apk`, keystore, or `build/`
  remains in the tree (verified by find: 0 matches).

## Found-not-fixed (second pass additions; F1–F20 above stand)

- **G1. Browse Refresh inside a category never refreshes the category
  list.** `refreshCurrent` refetches categories only when "All
  categories" is selected; in another category it refetches items only,
  so a provider-side category rename/addition stays invisible until the
  user switches to All. Wiring a combined refresh (preserving the
  selected category, handling its deletion) is a behaviour decision.
- **G2. Player never resumes playback after pause.** There is no
  `onResume` in `PlayerActivity`; leaving (Home key, overlay) and
  returning leaves the video paused until Play/OK is pressed. Whether
  auto-resume is wanted is a product choice.
- **G3. M3U Recently Added can never appear.** `PlaylistParser` never
  sets `added`, and Home's M3U recently-added branch only reads the
  cache without fetching. Consistent with the documented "M3U entries
  usually have no date" design; noted, not changed.
- **G4. `safe()` residual collisions (after S10).** A profile literally
  named like another's sanitized-plus-hash form (e.g. `a_b-<hash of
  "a/b">`) would still collide, as would a true hashCode collision.
  Contrived; fixing means a filename-scheme change with full cache
  invalidation.
- **G5. `Ui.bindClock` never restarts after detach.** The tick is
  removed in `onViewDetachedFromWindow` and `onViewAttachedToWindow`
  is a no-op, so a detached-then-reattached clock view freezes. In
  practice the views live for their Activity's lifetime; left.

## Unverified plainly

- S1–S5 are verified by full APK compilation and code/layout
  inspection only. No emulator or device was started (brief forbids
  it), so the cast fix (parents confirmed `HorizontalScrollView` in
  both layouts), the in-memory playlist handoff (zap over a multi-
  thousand-item category), Home hero refresh, and the CLEAR_TOP stack
  behaviour are unproven at runtime.
- S6's "keys are never persisted" claim is from inspection: favorites,
  recent, progress, and caches all store Items and recompute `key()`
  at runtime. No device upgrade migration was exercised.
- Nothing network-facing was exercised; tests remain offline.

## Files changed (second pass)

- `app/java/com/leo/iptv/HomeActivity.java` (S1, S3, S4)
- `app/java/com/leo/iptv/BrowseActivity.java` (S1, S5)
- `app/java/com/leo/iptv/Play.java`, `PlayerActivity.java` (S2)
- `app/java/com/leo/iptv/Item.java` (S6, S7, S8)
- `app/java/com/leo/iptv/PlaylistParser.java` (S9)
- `app/java/com/leo/iptv/DataCache.java` (S10)
- `tests/LeoTests.java` (+14 pins; 1 first-pass expectation updated)
- This file (second-pass section appended).
- Unchanged this pass: `Api.java`, `Profile.java`, `ProgressStore.java`,
  `Prefs.java`, `LogoCache.java`, `Cards.java`, `Ui.java`,
  `LoginActivity.java`, `GuideActivity.java`, `SearchActivity.java`,
  `SettingsActivity.java`, `AndroidManifest.xml`, all of `app/res/`,
  `README.md`, `build-apk.sh`, `.gitignore`, `LeoIPTV-main (1).zip`.

---

# Third pass (targeted: buildability, README, security) — 2026-12-15

Scope: only the three named themes, on top of passes 1–2 above (fixes
1–27, S1–S10, F1–F20, G1–G5 not redone; F16/F19 revisited only where a
pass-3 theme touches the same mechanism, noted below). Only defects a
user on a clean checkout could actually hit were changed, each with
evidence gathered before the fix. Removals: none. The duplicate zip
tree was not deleted or merged (owner call, see below). No git
operations, no emulator, no credentials or keystores in the tree.
Verification builds ran in disposable copies under `/tmp`; this tree
holds no build output.

## Which source tree the build uses (duplicate-tree documentation)

The build uses **this tree only**: `build-apk.sh` compiles
`app/java/com/leo/iptv/*.java` (18 files) plus generated `R`/`BuildConfig`
sources, links `app/res/` with `app/AndroidManifest.xml`, and never
reads, extracts, or references `LeoIPTV-main (1).zip`.

The zip (74,942 bytes on disk; 61 entries) is a complete, separate
v2.3 source tree — its own `README.md`, `build-apk.sh`, and
`.github/workflows/build-tv.yml` — that this build ignores. Hash
comparison this pass (zip extracted to `/tmp`, read-only):

- 36 paths exist in both snapshots; only 4 are byte-identical
  (`.gitignore`, `app/res/values/strings.xml`, banner/icon PNGs).
  The other 32 common paths all differ, including every shared Java
  source, both manifests, both build scripts, and both READMEs.
- Tree-only sources: `HomeActivity.java`, `Cards.java`, `Ui.java`,
  `activity_home.xml`, 8 drawables under `app/res/drawable/`, plus
  `tests/` and this file.
- Zip-only sources: `DashboardActivity.java`, `Artwork.java`,
  `HeldChannel.java`, `ReturnTicket.java`, `activity_dashboard.xml`,
  `return_ticket.xml`, `values/styles.xml`, 15 drawables, and the
  GitHub workflow. Its manifest launches `DashboardActivity` with
  `@style/LeoTheme`; this tree launches `HomeActivity` (via Login)
  with the platform material theme.
- Both trees build `versionCode 6` (this tree `versionName 3.0`, zip
  `2.3`), so sideloading one over the other with `adb install -r`
  replaces the app despite the different feature sets.
- The root `README.md` describes this tree (v3.0, Home hub); the
  zip's README describes the zip tree (v2.3, Dashboard, Hold &
  browse). Neither describes the other tree.

Disposition unchanged from F7: the zip was left byte-for-byte as
found. Owner: pick the canonical source; until then, treat this tree
as what `./build-apk.sh` builds and the zip as an unbuilt archive.

## Fixes applied (smallest correct change each)

- **T1. Error text could display the user's own credentials.**
  `Api.safeMsg` returned the raw exception message, and headless
  parsers embed the full typed URL in it (`MalformedURLException:
  "no protocol: <url>"`). A JVM probe using the exact `safeMsg` logic
  leaked the secret in 4 of 9 malformed-URL cases, including the
  reachable one: an M3U URL pasted without a scheme
  (`cdn.example.com/list.m3u?token=…`) reaches
  `validateM3u`/`loadM3u` unnormalized, and the message is shown in
  the Login/Browse/Search/Guide status views. `safeMsg` now masks
  bare `password=`/`username=`/`token=`/`api_key=`/`secret=`/`auth=`
  assignments (case-insensitive) and drops query strings
  (`?…` to whitespace), keeping host and path visible for debugging.
  Plain messages (hostnames, `Server returned HTTP nnn`) are
  unchanged. [pinned by test]
- **T2. Credentials were eligible for platform backup extraction.**
  The manifest omitted `android:allowBackup`, so the platform default
  (backup permitted) applied to the `leo_iptv` SharedPreferences
  (plaintext Xtream password and M3U URL in the profiles JSON) and
  the `files/leo_cache/` JSON (stream URLs embed the password). On
  TV boxes where legacy backup extraction works, anyone with
  ADB/physical access could pull the logins. The application element
  now sets `android:allowBackup="false"` explicitly, which disables
  backup transport on every Android version regardless of default.
  [pinned by test; confirmed in the built APK manifest]
- **T3. A clean checkout built only with sibling toolchain layout.**
  `build-apk.sh` hard-coded `../jdk`, `../sdk`, `../debug.keystore`
  and ignored `JAVA_HOME`/`ANDROID_HOME` entirely. Evidence: a fresh
  copy with `ANDROID_HOME`/`JAVA_HOME` set (standard setup) but no
  siblings failed at the first step (`../sdk/build-tools/34.0.0/aapt2:
  No such file or directory`); the same copy with README siblings
  built. Discovery now prefers the sibling layout when present
  (existing workflow unchanged), then `JAVA_HOME` / `ANDROID_HOME`
  (or `ANDROID_SDK_ROOT`) / `javac` on `PATH`, then
  `../debug.keystore`, `$LEO_DEBUG_KEYSTORE`, and
  `~/.android/debug.keystore` (created via `keytool` like the other
  tree only when none exists). Missing SDK/JDK/`zip` now fail fast
  with a two-line instruction instead of a mid-build shell error.
  [verified by execution, below]
- **T4. A checkout under a path with spaces could not build.**
  The javac source list went through an unquoted `@sources.txt`
  argfile and the d8 class list through unquoted `$(find …)`, so a
  repo path containing a space failed (`javac: invalid flag: /tmp/leo`
  reproduced under `/tmp/leo space/`). Both lists are now built with
  `find -print0` into arrays and passed quoted (`"${SOURCES[@]}"`,
  `"${CLASSES[@]}"`); no other flag or step changed. [verified by
  execution, below]
- **T5. Signature verification failure was masked.**
  `apksigner verify … || true` let the script print `BUILD OK` for
  an APK whose signature did not verify (F16 mechanism, revisited
  under the buildability theme). The `|| true` is removed; under
  `set -e` a failed verification now aborts the build with the
  apksigner error visible. All verification builds below pass the
  unmasked verify. [verified by execution]
- **T6. README build prerequisites were incomplete.**
  The script shells out to the `zip` utility, which the README did
  not list, and the README described only the sibling layout. The
  Build section now lists `zip`, the Bash-on-Linux-or-WSL basis, and
  the standard-location fallbacks (including keystore discovery and
  `$LEO_DEBUG_KEYSTORE`) exactly as T3 implements them. Every other
  README feature claim was checked against the code and is accurate
  (sidebar entries, hero/favorite, MENU-key favorite, UP/DOWN zap,
  ±30s/Pause controls, Now/Next EPG including on cards, Continue
  Watching 90% rule, per-category cache + Refresh, category and
  global search, 3–6 items-per-row, auto-login, delete confirmation,
  focus zoom via `Cards`); no feature text changed.

## Reviewed under the security theme; no change (evidence)

- **Exported components are already minimal.** Only `LoginActivity`
  (MAIN/LAUNCHER) is exported; the other six activities are
  `exported="false"`; there are no services, receivers, providers, or
  deep links, and the exported activity reads no extras. Built-APK
  `aapt dump xmltree` confirms one `exported=true`, six `false`.
  Pinned by test so a future manifest edit cannot silently widen it.
- **No credential logging.** Zero `Log.*`/`printStackTrace` calls in
  `app/java/` (grep). The only user-visible credential path was the
  T1 error text; the player error UI already shows host only
  (`hostOf`).
- **Credential storage otherwise sound for this design.**
  `MODE_PRIVATE` SharedPreferences; cache/progress files under
  `getFilesDir()` (app-sandboxed); password field is
  `inputType="textPassword"`; no TrustManager/HostnameVerifier
  overrides (HTTPS keeps platform validation when the user enters
  an `https://` host); profile deletion already clears cache and
  progress (fix 11). Favorites/recent retention after delete stands
  as documented in F1 (the Settings dialog discloses it); T1/T2 do
  not reopen that product decision.
- **Cleartext stands as F19.** `usesCleartextTraffic="true"` plus
  `http://` default for bare hosts is required by http-only Xtream
  panels (credentials travel in the URL by protocol design). A
  network-security config cannot scope exceptions to hosts the user
  types at runtime, and flipping the default scheme to https would
  break working http logins — a worse user-visible failure. Users
  with https-capable providers already keep `https://` verbatim.
- **Test harness needed no buildability fix.** `tests/run-tests.sh`
  already discovers JDK/SDK fallbacks and passes from a spaced path
  (verified pre-fix: 67 pass under `/tmp/leo space/`).

## Tests (exact)

- Baseline before any pass-3 edit: **67 pass, 0 fail, exit 0**
  (re-run this session).
- Added 10 pins to `tests/LeoTests.java` (T1: 7 — token query,
  Xtream username/password query, bare `password=`, uppercase
  `PASSWORD=`, plain/hostname/HTTP-status unchanged; T2/exported:
  3 — `allowBackup="false"` present, exactly one `exported="true"`,
  at least six `exported="false"`). Pre-fix run: **72 pass, 5 fail**
  — the four credential-leak pins and the `allowBackup` pin failed;
  exported/plain-message pins already passed. (One compile error in
  the new test code itself — reused catch-variable name — was fixed
  in the test, not the app.)
- Post-fix run: **77 pass, 0 fail, exit 0** (`RESULT pass=77 fail=0`).
- JVM probe (throwaway, `/tmp`, not committed) with the pre-fix
  `safeMsg` logic copied verbatim: secret leaked in 4 of 9
  malformed-URL cases (no-scheme M3U token, unknown-protocol Xtream
  query, space-in-scheme, bare `?password=`); bad-port/unknown-host
  cases did not leak.

## Build verification (exact; disposable copies under `/tmp`)

Pre-fix (original script): standard-env copy without siblings
**failed** (exit 2, `../sdk/.../aapt2: No such file or directory`);
with README siblings **exit 0, BUILD OK**; spaced-path copy
**failed** at javac (`invalid flag: /tmp/leo`).

Post-fix (this tree's script, unchanged flags/output otherwise):

- Standard env, no siblings (`ANDROID_HOME` + `JAVA_HOME` set):
  **exit 0, BUILD OK**, APK 96,423 bytes, `versionCode='6'
  versionName='3.0'`, minSdk 24 / targetSdk 34.
- Siblings present, env unset: **exit 0, BUILD OK** (sibling
  priority preserved).
- Spaced path (`/tmp/leo space2/LeoIPTV`), standard env:
  **exit 0, BUILD OK**.
- No keystore anywhere (`LEO_DEBUG_KEYSTORE` pointing at a fresh
  path): script created the standard debug keystore (2,666 bytes)
  and **exit 0, BUILD OK**.
- No SDK/JDK discoverable (env unset, no siblings): exits 1 with
  `Android SDK … not found. Set ANDROID_HOME …` before any build step.
- Built-APK `aapt dump xmltree` (standard-env build):
  `android:allowBackup=0x0` present, `usesCleartextTraffic` still
  true, exported flags as above, `debuggable` absent (false).
  Unmasked `apksigner verify` + `zipalign -c` pass in every build.
- Tree cleanliness: no `build/`, `*.apk`, or `*.keystore` under the
  repo (verified by find); all builds above ran in `/tmp` copies.

## Found-not-fixed (pass-3 additions; F1–F20/G1–G5 otherwise stand)

- **Android exception-message parity is inferred, not observed.**
  The T1 probe ran on OpenJDK; Android's libcore `java.net` messages
  were not exercised (no emulator/device permitted). The redaction
  is a no-op on messages without credentials, so the fix is safe
  even where libcore wording differs, but on-device display of the
  redacted error is unproven.
- **`-source 8` on post-17 JDKs untested.** Only JDK 17 exists here;
  the README pins Temurin 17 guidance. If a future JDK drops
  source/target 8, the preflight cannot detect it.
- **macOS build untested.** The script needs Bash + `zip` + SDK
  tools (README now says Linux/WSL); array/`read -d` forms avoid
  Bash-4-only `mapfile`, but no macOS run was performed here.
- **Backup-default nuance.** T2 makes the setting explicit on all
  versions; what the omitted default permitted varies by Android
  release (legacy `adb backup` vs API 31+ extraction rules). The
  manifest pin guards the explicit value, not platform behavior.

## Unverified plainly

- No emulator or device was started (brief forbids it): backup
  extraction refusal, on-screen redacted errors, credential entry,
  and playback paths are verified by JVM tests, APK inspection, and
  code reading only. Nothing network-facing was exercised; tests
  and probes are offline apart from the probe's local `.invalid`
  DNS failure.
- The zip tree was compared by file hash and manifest/README
  reading only; its build was not run (out of scope, owner call).

## Files changed (third pass)

- `app/java/com/leo/iptv/Api.java` (T1: `safeMsg` redaction)
- `app/AndroidManifest.xml` (T2: `allowBackup="false"`)
- `build-apk.sh` (T3 discovery/preflight/keystore, T4 spaced-path
  arrays, T5 unmasked verify)
- `README.md` (T6 build prerequisites only)
- `tests/LeoTests.java` (+10 pins; 67 → 77)
- This file (third-pass section appended).
- Unchanged this pass: every other Java source, all of `app/res/`,
  `tests/run-tests.sh`, `.gitignore`, and `LeoIPTV-main (1).zip`
  (read-only; see duplicate-tree documentation above).
