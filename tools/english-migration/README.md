# English migration toolkit

Keeps WearBridge English even after upstream updates. Everything here is data + a PowerShell script; nothing is specific to one version.

| File | Purpose |
|---|---|
| `english-migration.ps1` | Main entry point (phone source mode + watch companion APK mode). |
| `glossary_phone.json` | Chinese→English line/literal map for phone sources (1504 line entries, 1391 literal entries). |
| `rewrites_phone.json` | Multi-line / restructured rewrites that are not 1:1 line swaps. |
| `glossary_watch.json` | Chinese→English map for watch companion smali literals (628 unique strings, 693 occurrences in v2.1.0-beta.2) + app label. |
| `DeriveIdentity.java` | Mirrors `deriveWatchLinkIdentity()` from `WearBrigde/app/build.gradle.kts`. |

## When an upstream phone update arrives

```powershell
cd "D:\Projects\Wear bridge\WearBrigde"
git pull                       # or merge the new upstream commit however you prefer
& "D:\Projects\Wear bridge\tools\english-migration\english-migration.ps1" -Phone
```

- Translates every Chinese line/literal in `WearBrigde\app\src\main` that the glossary knows.
- Prints a report and exits with code 1 if some new Chinese text is **not** in the glossary; the report file (`artifacts\english-migration-report.txt`) lists those lines so they can be added to `glossary_phone.json` / `rewrites_phone.json`.
- `-Phone -Check` only reports, never writes.
- `-SourceRoot <dir>` targets another checkout.

## When a new watch companion release arrives

The official Watch OS companion is closed source; the script rebuilds it from the release APK:

```powershell
& "D:\Projects\Wear bridge\tools\english-migration\english-migration.ps1" -LatestWatch
# or a downloaded APK:
& "D:\Projects\Wear bridge\tools\english-migration\english-migration.ps1" -WatchApk .\WearDirtyFrag-vX.Y.Z.apk -WatchSerial "<adb serial of the watch>"
```

What it does to the APK:

1. Decodes with apktool, translates every `const-string` literal under `smali*/com/alfred/` whose decoded text is in `glossary_watch.json`.
2. Sets `res/values/strings.xml` `app_name` to `WearBridge Watch`.
3. Rebinds the WatchLink signing identity (`WatchLinkAuth$Credentials` constants in `WatchPluginController.<clinit>` and `BuildConfig` fields) to the **local debug keystore** (`%USERPROFILE%\.android\debug.keystore`, pass `android`, alias `androiddebugkey`), because that is what the locally built debug phone APK uses. Use `-Keystore/-StorePass/-KeyAlias/-KeyPass/-WatchLinkSecret` to match the phone build's signing config if it differs.
4. Rebuilds, zipaligns, signs (v1/v2/v3, v4 off), writes `artifacts\WearDirtyFrag-en-<version>-<cert8>.apk`.
5. With `-WatchSerial`, installs via adb and launches the app.

Report/exit code semantics are the same as phone mode: anything not in `glossary_watch.json` is listed for translation and the script exits 1.

`-NoSign` keeps the original author identity (APK then only works with the author's release phone build, not with local debug builds).
`-IncludeLibraries` also scans non-`com/alfred` smali (normally unnecessary; library regexes trigger false positives).

## Notes

- This patched watch companion pairs only with phone APKs signed by the same keystore as the identity baked into it (by default: the local debug keystore = locally built debug phone APK). The official GitHub release phone APK uses the author's release key and will refuse it, and vice versa.
- Phone mapping: `glossary_phone.json` was derived from the original 79-file English migration diff on top of `2994615` (`git diff` line/literal pairs). 8 files had hand-restructured lines; re-translation reproduces them within cosmetic differences (pluralization/spacing). The working tree remains the reference.
- Temp build dirs live under `%LOCALAPPDATA%\Temp\opencode\english-migration\`.
