# WearBridge — Status Ledger

Date: 2026-12-21
Repo: `D:\Projects\Wear bridge\WearBrigde` (base commit `2994615`, all edits uncommitted)
Phone: `8d220adb` (24069PC21I, peridot, Android 16, 1220x2712)

---

## Done so far

### 1. English-only migration (source)
- Translated every CJK literal in main sources, including all files under `app/src/main/java/com/alfred/wearbridge/hook/` (`WatchAlarmHook.kt`, `WatchApkInstallHook.kt`, `WatchTimerHook.kt`, `ReverseDndHook.kt`, `SleepSignalHook.kt`, `WatchWifiSyncHook.kt`). Variables/interpolations preserved; quotes unified to English.
- Translated all 13 `ApkSignatureVerifier.kt` `require()` messages.
- `WatchApkRepository.NOT_CONNECTED_PREFIX` → `"No connected watch detected"` (matches `WatchApkInstallHook.kt:276`).
- `SyncStatsAggregator.kt:109` `startsWith` prefix → `"Phone DND"` (matches new English hook output).
- Updated unit-test fixtures/assertions broken by the translations (`WatchApkRepositoryTest.kt`, `SyncStatsAggregatorTest.kt`); intentional fixture data left alone.
- Verified both prefixes are internal error-message matching (`startsWith`), not on-wire protocol bytes.

### 2. Verification
- Main-source CJK scan: **0 lines remaining**.
- `:app:testDebugUnitTest`: **BUILD SUCCESSFUL** — latest XML totals **316 tests, 0 failures, 0 errors, 1 skipped** (the skip is `VoiceRecorderPathPolicy` direct-copy test, POSIX-only, skipped on Windows via JUnit `assumeFalse`).
- `:app:assembleDebug`: **BUILD SUCCESSFUL**.
- Diff vs `2994615`: **79 files changed, 1614 insertions(+), 1603 deletions(-)** — CORE 9, DATA 19, HOOK 6, PRESENTATION 2, UI 32, RES 1, TEST 10.

### 3. Rebuild + reinstall on phone
- Produced `app/build/outputs/apk/debug/app-debug.apk` (39,489,921 bytes, built 2026-12-20 17:20:57).
- Uninstalled old package `cn.com.nameidi.wearbridge` → `Success`.
- Installed new APK → `Success`; verified `versionCode=11`, `versionName=0.9.0`, install/update time 2026-12-20 17:22:40.
- Cold launch: `am start -W -n cn.com.nameidi.wearbridge/com.alfred.wearbridge.MainActivity` → `Status: ok`, MainActivity focused. Logcat: no crashes, no `FATAL`.

### 4. E2E walkthrough (phone, English)
- Setup wizard shown entirely in English: initially "1/7 passed"; later reached "6/7 passed".
- Skipped setup via "Skip for now" → "Skipping environment checks?" → "Still skipping".
- Walked all four main tabs and detail screens: Overview, Linkage, Ecology, System; Appearance/themes, Watch plug-in, Watch Eco Tools, Health data bridge, Operating environment and permissions, About and updates.
- Exercised "Refresh connection", "Rescan all", "Sync now silently" — each returned to the same screen, no crash.
- Automated CJK scan over all dumped UI XMLs: **0 CJK hits**.

### 5. Samsung Health "Not installed" investigation (partial)
- Confirmed installed on phone: `com.sec.android.app.shealth`, versionName `7.1.4.003`, versionCode `7014003`, `installed=true`, `hidden=false`, `suspended=false`, launcher activity resolves. Note: `enabled=0` in Android settings.
- `PackageNames.SHEALTH` is in `ALL_HOOK_SCOPES` (`PackageNames.kt:51-62`); `<queries>` in `AndroidManifest.xml` declares it.
- Latest on-device UI shows Samsung Health correctly resolved:
  - Compat scan: `Samsung Health v7.1.4.003 (7014003) — Compatible` (1 unit auto-disabled); header "1 items have been automatically disabled".
  - Ecology: "8/9 unlocked"; Samsung Health and Wellness Monitor detail (3/4) lists SHM region unlock, SHM age limit, Samsung Health region unlock, Samsung Health Advanced Unlock.
  - Health data bridge: `Samsung Health / 0 table`, `sync queue / 1062 items`, `Xiaomi Health / write exception` ("Waiting for Xiaomi Sports Health write timeout").
- Dump scan (`wb_ui18.xml`): every literal "Not installed" row belongs to **Samsung Health Monitor** (`PackageNames.SHM`, a different app), Galaxy Watch8+ plug-in, Galaxy Watch6 plug-in, Galaxy Watch plug-in (Watch4-5/FE), and Xiaomi Sports Health — **not** Samsung Health itself.
- Rendering path for "Not installed" pinned: `HookCompatOverviewCard.kt:176` (version line), `:280` and `:327` (compat pills). `installed` comes from `CompatRepository.rebuildState()` via `AndroidTargetPackageCatalog.queryInstalled()` (`CompatRepository.kt:63-79`), which returns `null` on any throwable or missing `applicationInfo`/`sourceDir`.

---

## To do

### 1. Close the Samsung Health "Not installed" question
- Pin the exact screen/element where it was observed. Current dump evidence says Samsung Health resolves as `v7.1.4.003` on the compat scan and health cards; the "Not installed" rows are SHM and the other watch plug-ins.
- If it appears again: check `queryInstalled(SHEALTH)` at runtime and whether the state is stale before the first scan/rescan; fix root cause if app bug, rebuild, reinstall, re-verify.
- Decide whether `enabled=0` for Samsung Health on the phone matters for hook runtime (not for package detection).

### 2. Watch-side E2E (blocked)
- Blocker: watch `adb-RZAY800TJ7P-GgjqX3 (2)._adb-tls-connect._tcp` (SM_L315F, fresh7ul) is not in `adb devices -l` right now; only phone `8d220adb` is attached.
- Watch plug-in on phone reports "Not connected" / "No response received from the watch, please open the Watch plug-in on the watch first".
- WearBridge is not installed on the watch yet (must quote the full watch serial when targeting it).
- Steps once watch is reachable: reconnect watch (Wireless debugging / Bluetooth), confirm plug-in handshake + notification listener access on watch, install/launch WearBridge on watch, run pairing/sync and health-bridge E2E.

### 3. On-device feature state to resolve
- Setup: 6/7 passed; DND access "to authorize" opened `ZenAccessSettingsActivity` and WearBridge was not in the visible list; one more permission remains.
- "1 enabled features are automatically disabled due to version changes" — Samsung Smart Card (Gear) v8.0.52.20506 shows `1 disabled`.
- Health bridge shows `Samsung Health / 0 table` and `Xiaomi Health / write exception` (waiting for Xiaomi Sports Health write timeout).
- Watch plug-in version on phone: 2.2.15.26120151 (126120151) — Compatible.

### 4. English literal polish (optional)
- Awkward literals noticed: "Table → Machine", "Waiting for battery", "automatic silence", "to repair", "to authorize", lowercase tab labels ("ecology", "system"), "environment and conservation".

### 5. Repo hygiene
- 79 changed files remain uncommitted on top of `2994615` — commit when satisfied.
- `README.md` still Chinese, untouched — translate if English-only should cover docs too.
- This ledger is written to workspace root `D:\Projects\Wear bridge\STATUS.md`, outside the git worktree.

---

## Update 2026-12-21 evening

### Upstream check
- `git fetch origin` + GitHub API: `799953468/WearBrigde` is still at `2994615` (pushed 2026-12-20T07:15Z). No new commits, branches, tags or files. Local working tree already sits on it with the 79-file English migration intact (`app/src/main` CJK scan: 0 files).
- `app/src/test` still has CJK only in intentional fixture data (11 files), as before.

### Watch now reachable
- `adb devices -l` now lists the watch twice (`adb-RZAY800TJ7P-GgjqX3 (2)._adb-tls-connect._tcp`, `SM-L315F` fresh7ul) plus phone `8d220adb`.
- Phone q: Watch plug-in card still says "Not connected / No response received from the watch".
- Watch companion installed from `799953468/WearDirtyFrag-Release` v2.1.0-beta.2 (`WearDirtyFrag-v2.1.0-beta.2.apk`, sha256 `551cd613…66e1` matches published). It is a **separate Wear OS app** (`com.alfred.dirtyfragcheck.MainActivity`, same package `cn.com.nameidi.wearbridge`, label `WearBridge 手表端`, Chinese UI). Launched on watch, integrity self-check logs OK (`cert=aded91f6…69b4`).
- Handshake still fails: watch GMS logs `WearableService: Failed to deliver message to AppKey[<hidden#b0546cc3>, 9e18f24d…]; action=/wearbridge/watchplugin/ping|hello, source=852ee3cb` — Play services on the watch never hands the message to `WatchPluginService`.
- Likely root cause for pairing with a locally built phone APK (not yet fixed): phone `debug` build derives `WATCHLINK_CERT_SHA256`/`WATCHLINK_AUTH_KEY` from the **local debug keystore** (`app/build.gradle.kts`), while the official watch APK is signed with the author's release key (`CN=WearBridge, O=799953468`, cert SHA-256 `aded91f6085d2bc2f008938ef7cf5b6a4530b4e1a3a0beb15123f9b3661069b4`, SHA-1 `1ee6c039…7362`). Both sides require on-disk self-signature verification + matching cert/auth key, so a debug-built phone cannot pair with the official watch companion. Only a phone APK built with the same signing key + `WATCHLINK_SECRET` can (i.e. the GitHub release APK), or a matching self-built watch app.

### Samsung Health question closed
- `com.sec.android.app.shealth` v7.1.4.003 is installed and enabled (`enabled=0` is component-state DEFAULT; it appears in `pm list packages -e`, absent from `-d`). `com.samsung.android.shealthmonitor` (SHM) and `com.mi.health` are not installed on the phone — the "Not installed" rows are genuine.
- Separate finding: the phone's Xiaomi Health is `com.mi.healthglobal` (versionName 1.0.24.0), **not** `com.mi.health` which `PackageNames.MI_HEALTH`, `scope.list`, and `<queries>` target. Not changed yet.

### Watch companion English — done via binary patch (2026-12-21 ~19:35)
- `799953468/WearDirtyFrag-Release` contains only `README.md` + Release APKs. No public source repo; no dirtyfragcheck source on this machine.
- Decoded v2.1.0-beta.2 APK with apktool 3.0.3 → `%LOCALAPPDATA%\Temp\opencode\weardirtyfrag\decoded2`.
- Translated **all 693 CJK `const-string` literals** in `smali/com/alfred/dirtyfragcheck/*` (341 in first pass + 330 in second pass; 0 remaining CJK escapes in `com.*` smali) to English; `res/values/strings.xml` `app_name` → `WearBridge Watch`. Maps saved in `en_map.json` / `en_map2.json` beside the decoded tree.
- Re-signing problem solved by aligning the watch companion with the **locally built debug phone APK** instead of the author's release key:
  - Phone debug build identity (from `app/build.gradle.kts`, no `local.properties`/`WATCHLINK_SECRET`): cert sha256 `b474f273ee9a90e265c6987cd6aee7416801cc968a18b4a3f22e01594a6d2bf0` (local `~/.android/debug.keystore`), auth key `cfb0f410d8de1e0e2b2f9333e1a408d1b0010f26f95517f224f2e67cc2fa3005` (verified: both hex strings occur in the phone debug APK's `classes10.dex`).
  - R8 had inlined `BuildConfig.WATCHLINK_*` into `WatchPluginController.<clinit>`; patched those two hex constants there (plus BuildConfig fields for tidiness, `WATCHLINK_IS_RELEASE_KEY=false`) to the debug identity values.
- Rebuilt with apktool, zipaligned, signed with local debug keystore (`CN=Android Debug`, cert `b474f273…2bf0`).
- APK kept at `D:\Projects\Wear bridge\artifacts\WearDirtyFrag-en-2.1.0-beta.2-debug.apk` (4,557,951 bytes, sha256 `ba7640ad64c9bc2d23de20c8c7c7708996a9569808dbd936ee9ab442a099a04c`).
- Installed on watch (`SM-L315F`) via adb; **English UI confirmed**: `WearBridge Watch` / `Securely connected to WearBridge` / `Waiting for a command from the phone` / `Signature b474f273…2bf0`.
- **Pairing now works with the local debug phone build**: watch logcat `DirtyFragCheck: Watch <-> Phone mutual auth established (cert=b474f273…2bf0)`; phone Watch plug-in card shows `Verified connection` / `Passed signature verification · Waiting for instructions to be issued` / `Watch: SM-L315F / API 36 / v2.1.0-beta.2`.
- Caveat: this patched watch companion only pairs with phone APKs signed by the local debug keystore (i.e. our local debug builds). The official GitHub release phone APK (author's release key) will reject it and vice versa. If the user later switches to the official release phone APK, the official watch APK is the matching one (Chinese only).
- App label seen by watch's companion-device list is now `WearBridge Watch`.

### English-migration toolkit — "English survives future updates" (2026-12-21 ~20:10)
- New folder `D:\Projects\Wear bridge\tools\english-migration\` (outside git worktree):
  - `english-migration.ps1` — `-Phone` re-applies the English translation to phone sources (uses `glossary_phone.json` + `rewrites_phone.json`); `-WatchApk <apk>` / `-LatestWatch` translates any official watch companion APK via `glossary_watch.json`, sets app label `WearBridge Watch`, rebinds WatchLink identity to the local debug keystore (from `DeriveIdentity.java`), rebuilds, zipaligns, signs (v4 off), optionally installs (`-WatchSerial`). `-Check`, `-NoSign`, `-IncludeLibraries`, `-SourceRoot`, `-OutputDir`, keystore params available. Exit code 1 + report list when something is not in the glossaries.
  - `glossary_phone.json` — 1504 line pairs + 1391 literal pairs derived from `git diff` of the 79-file migration on `2994615`; `rewrites_phone.json` — 4 multi-line/restructured rewrites.
  - `glossary_watch.json` — 628 unique Chinese→English strings (693 occurrences in v2.1.0-beta.2) + appLabel.
  - `DeriveIdentity.java`, `README.md`.
- Tested phone mode on a fresh `git archive HEAD` extract (`%LOCALAPPDATA%\Temp\opencode\phone-head-test8`): 69 files translated, 1555 lines + 4 rewrites, 0 residual; 8 files differ cosmetically from the working tree (hand restructurings). Current working tree: `-Phone -Check` → 0 residual.
- Tested watch mode on the official v2.1.0-beta.2 APK (and `-LatestWatch` download path): 693 literals translated, 0 residual, identity patched (2 files), installed on watch; screen verified English; `DirtyFragCheck: Watch <-> Phone mutual auth established (cert=b474f273…2bf0)`.
- Final artifact: `D:\Projects\Wear bridge\artifacts\WearDirtyFrag-en-2.1.0-beta.2-b474f273.apk` (4,557,951 bytes, sha256 `e7d1b9558051dddbb5a2ca5124aba9efc578b79132f53e7c81fcc7cdb0494390`); installed on watch. `artifacts\english-migration-report.txt` holds the latest run report.
- Usage after upstream updates: `git pull` in `WearBrigde`, then `english-migration.ps1 -Phone`; for new watch release `english-migration.ps1 -LatestWatch -WatchSerial <watch-serial>`.

---

## Update 2026-12-22 (phone auto-updated to official Chinese v0.10.0-beta.14)

- Phone auto-updated itself to official `0.10.0-beta.14` (Chinese, author-signed). Upstream had 6 new commits on `799953468/WearBrigde` (`2994615..b08e49b`): Watch5 heartplugin support, POWER_OPTIMIZE watch battery toolkit UI/protocol, Watch7 Manager 2.2.15 hook adaptation, SHM 1.5.4.004 structural hooks, watchlink timeout/liveness fix. Watch repo had new releases up to `v2.1.0-beta.7` (published 2026-12-22T01:59Z).
- Local git: committed previous English migration as `225c415`; merged `origin/master` with `-X theirs` (`acb8b3c`); translated 60 lines manually (new `WatchPluginToolkitSections.kt` power-optimize group, `WatchPluginModels` POWER_OPTIMIZE title/desc, Watch5 plug-in names in `CompatUiModels` / `KeepAliveRepository` / `FeedbackOverlays`, `SetupScreen` scope hint incl. Watch5), added them to `glossary_phone.json`; toolkit `-Phone` translated a further 16 lines (residual 0; main CJK scan 0). Committed as `6c99df7`. Working tree clean.
- Build: `ANDROID_HOME=%LOCALAPPDATA%\Android\Sdk` (no `local.properties` needed), `APP_VERSION_NAME=0.10.0-beta.14` (versionCode stays 11 like official) — `:app:testDebugUnitTest :app:assembleDebug` BUILD SUCCESSFUL, 65 suites, **320 tests, 0 failures, 0 errors, 1 skipped**.
- Phone install: official beta.14 was author-signed so debug build needed uninstall+install (`Success`). Verified on device `versionName=0.10.0-beta.14`, UI English (setup 1/7, no CJK in dumped UI). Note: reinstall reset app data / LSPosed scope — module now shows "Module is not activated", user must re-enable WearBridge in LSPosed + reboot (and re-grant root/other perms).
- Watch companion: official `v2.1.0-beta.7` (sha256 `0b0435db…6a93`) translated via toolkit — first run 707 literals + 146 residual (new `WatchPowerOptimizer` + few RootExploit/SleepApneaUnlocker/WatchPrivilegeHelper strings); translated all 146 (new `beta7_en.json`), merged into `glossary_watch.json` (now 772 strings); rerun: **853 literals translated, residual 0**, identity patched to local debug cert, installed on watch (`Success`). APK: `artifacts\WearDirtyFrag-en-2.1.0-beta.7-b474f273.apk` (sha256 `1f3d416343cfe61445d92f5dc46c01de17137b6a8ad51e2ef33651692426a2e3`). Watch screen English: `WearBridge Watch` / `Waiting for plugin connection...` / `Open WearBridge on the phone and trigger a command` / `Signature b474f273…2bf0`.
- Pairing re-verify blocked at end of session: phone dropped off adb (only watch listed), watch reports `no connected node id` / phone had no Wearable traffic. Once both connected again: open watch app, open phone Watch plug-in card, tap Refresh connection. Also watch `bluetooth_on=0` at check time.
- Old artifacts kept: `WearDirtyFrag-en-2.1.0-beta.2-b474f273.apk` (previous watch release).

---

## Update 2026-12-24 (phone update to 0.11.0-beta.2 + watch beta.9)

- Upstream `origin/master` advanced 14 commits (`811b59a` `feat: decouple Xiaomi ROM lock-in and add app adaptation version checker`, 144 files changed); merged with `git merge -X theirs` on top of `6c99df7` as `941c3fb`. Default Gradle `versionName` is still `0.10.0`; built with `APP_VERSION_NAME=0.11.0-beta.2` (`versionCode` 12).
- Re-translated all 633 residual CJK lines across 45 files (TSV batches 1-4; `glossary_phone.json` now 2179 `lineMap` entries / 1854 `literalMap` entries, 0 conflicts). Fixed `EventTimelineCard.kt` fault detection to `contains("Abnormal", ignoreCase = true)`; updated `WearBridgeHookCatalogTest.kt` expectation `"Watch Remote Camera"`; translated `app/src/main/assets/compat/supported_apps_v1.json` (56 strings, JSON valid/trailing commas corrected); normalized 8 leftover full-width punctuation lines to ASCII punctuation. `english-migration.ps1 -Phone -Check`: residual 0; main-source CJK scan 0; full-width punctuation scan 0.
- Committed as `c4b5099` "English translation for 0.11.0-beta.2 upstream changes" (52 files, +1107/-1108); working tree clean.
- Build/tests: `:app:testDebugUnitTest :app:assembleDebug` BUILD SUCCESSFUL — 76 suites, **384 tests, 0 failures, 0 errors, 1 skipped** (`VoiceRecorderPathPolicy`, POSIX-only).
- Phone `8d220adb`: installed debug APK `app-debug.apk` (40,991,119 bytes, sha256 `4205ebb1…50b14f7`), `versionName=0.11.0-beta.2`, `versionCode=12`; cold launch `Status: ok`; all four tabs (Overview / Linkage / ecology / system) UI dumps show English and 0 CJK; no FATAL. Official 0.10.0 was author-signed so first install needed uninstall + install (resets app data / LSPosed scope as before); punctuation rebuild updated with `adb install -r`.
- Watch `SM-L315F` (`192.168.1.63:33199`, Android 17 / API 37; watch had no WearBridge package left before this session; reconnected via `adb connect` because mDNS TLS serial dropped). Latest official release `v2.1.0-beta.9` (sha256 `5ed4a402…d87c9`) translated via `english-migration.ps1 -LatestWatch -WatchSerial 192.168.1.63:33199`: initial 849 translated / residual 19, added 18 RootExploit.smali fragment/ROOT strings to `glossary_watch.json` (now 790 strings), then 868 translated / **residual 0**; identity patched to local debug cert `b474f273…2bf0`.
- Watch artifact: `artifacts\WearDirtyFrag-en-2.1.0-beta.9-b474f273.apk` (4,635,919 bytes, sha256 `034f16e6…49495ee`); installed on watch (`versionName=2.1.0-beta.9`, `versionCode=4`, label `WearBridge Watch`); watch UI dump English 0 CJK (`WearBridge Watch`, `Securely connected to WearBridge`, `Waiting for a command from the phone` / `Signature b474f273…2bf0`); watch logcat `DirtyFragCheck: Watch <-> Phone mutual auth established (cert=b474f273…2bf0)` — pairing verified.
- Prior artifacts kept: `WearDirtyFrag-en-2.1.0-beta.2-b474f273.apk`, `WearDirtyFrag-en-2.1.0-beta.7-b474f273.apk`.


---

## Update 2026-12-24 (backup before Windows reinstall)

### Pushed to GitHub (backup complete)
- Phone fork `venudinesh/WearBrigde` branch `automation` at `71cb2d2` (overlay README, `.github/workflows/english-sync.yml`, `tools/ci/phone_ci.py`, `tools/english-migration/*` incl. glossaries, auto caches, `test_localize.json`, `fork_overrides.json`, `DeriveIdentity.java`, `rewrites_phone.json`). Pushed over SSH. First workflow run `51609723189` failed immediately at the keystore decode step because `SIGNING_KEYSTORE_BASE64` is not configured yet (expected).
- Phone fork `master` at `c4b5099` = English translation of upstream `v0.11.0-beta.2` (`811b59a`), fast-forward push from local `D:\Projects\Wear bridge\WearBrigde`.
- Backup branch `backup/2026-12-24` in phone fork: STATUS.md, `tools/`, `artifacts/` (watch English APKs beta.2/beta.7/beta.9 + report), `phone-ci-dry.log`, `phone-ci-dry-artifacts/` (English phone APKs), `watch/WearDirtyFrag-v2.1.0-beta.9.apk` (original upstream APK), `watch/merge_beta7.ps1`.
- Watch fork `venudinesh/WearDirtyFrag-Release` still README-only on `main`; no watch CI committed yet (glossaries/tools backed up on phone fork automation + backup branch).

### Phone CI dry-run (fully passed, no pushes/releases)
- Log: `C:\Users\venud\AppData\Local\Temp\phone-ci-dry.log`, artifacts: `...\phone-ci-dry\artifacts\` + backed up.
- Targets `v0.11.0-beta.2` (`811b59a`) and `v0.10.0` (`496b6a0`): translation residual 0, overrides 0 errors, test-localize 27/0 missing on master, 26/1 missing on stable (warning only, existing test drift), 0 MT calls.
- Unit tests passed: master worktree 1m9s, stable worktree 2m25s.
- Release builds passed: beta `4m47s`, stable `2m56s`.
- English APKs: `WearBridge-v0.11.0-beta.2.apk` 4,957,031 bytes sha256 `21ee945c419444e6208933706d60877017da7a844a7aabc1c6ef4fd083fdc769`; `WearBridge-v0.10.0.apk` 4,755,641 bytes sha256 `c44953fcf12625acf39466d1b2ed3531c8fd9b8cdec6f4d3f983d50006462ee7`; both verified cert SHA-256 `b474f273ee9a90e265c6987cd6aee7416801cc968a18b4a3f22e01594a6d2bf0` (local debug keystore via dry-run `--allow-debug-signing`).
- Dry-run commits: master `ebb829d5acb3`, stable release worktree `9923c8fe0031` (local temp only, not pushed).
- `phone_ci.py` changes included in automation commit: `snapshot_tag_for()` (`v<core>-<pre>-en+<sha7>` above newest prerelease else `v<major>.<minor>.<patch+1>-alpha+<sha7>`), prerelease sort, origin/master fetch fallback, master commit parent/tree guards, dry-run behavior.

### Watch status
- Latest upstream `v2.1.0-beta.9` (asset sha256 `5ed4a4027fbf4011b2e473d68ce9a2e9356f2174a7557a69e9c7b9ffad87c9`); fork has 0 releases.
- Local translated APK: `artifacts\WearDirtyFrag-en-2.1.0-beta.9-b474f273.apk` (4,635,919 bytes), glossaries in automation branch (`glossary_watch.json` 790 strings + appLabel `WearBridge Watch`, `glossary_watch.auto.json` empty), decoded original in `%TEMP%\watch-orig-decoded`.
- Identity constants original: cert `aded91f6085d2bc2f008938ef7cf5b6a4530b4e1a3a0beb15123f9b3661069b4`, auth `0ded4469341fef36019f2b3adc242b2351961414eb90753646e9ea119940258e`, `WATCHLINK_IS_RELEASE_KEY:Z = true`; patch target `WatchPluginController.smali` `WatchLinkAuth$Credentials;-><init>` regex + BuildConfig fields.

### Pending after Windows reinstall
1. Clone `git@github.com:venudinesh/WearBrigde.git`, checkout `automation` (`phone_ci.py`, glossaries, tooling) and `master` (English source) or `backup/2026-12-24` (artifacts/STATUS).
2. Set signing secrets in both forks (`SIGNING_KEYSTORE_BASE64`, `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS`, `SIGNING_KEY_PASSWORD`, optional `OPENAI_API_KEY`) with `gh secret set`; restore debug keystore/local Android SDK/JDK if needed (release keystore must be the real shared release key for WatchLink pairing).
3. Write and locally test `tools/ci/watch_ci.py` + watch README/workflow overlay on watch fork `main` (apktool 3.0.3 jar at `C:\Users\venud\rea-tools\apktool\apktool_3.0.3.jar`, build-tools apksigner/zipalign, debug keystore `C:\Users\venud\.android\debug.keystore`), push over SSH.
4. Run phone workflow bootstrap, verify releases `v0.11.0-beta.2`/`v0.10.0`, English APKs, `.github/fork-state.json`, updater endpoints; then watch releases.
