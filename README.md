<div align="center">

# WearBridge — English Fork

**Bring Galaxy Watch ecosystem features to Xiaomi / non-Samsung Android phones: two-way Do Not Disturb, sleep and cinema mode, alarm / timer / world clock / calendar sync, 21 categories of silent health-data bridging, 9 Samsung ecosystem unlocks, the WatchLink watch privilege toolkit and wireless APK installer, watch recording and remote camera, system Bluetooth battery and focus notifications, DexKit multi-version static compatibility diagnostics, Root Wi-Fi sync and process keep-alive.**

An English-language rebuild of **WearBridge**, originally created by [799953468](https://github.com/799953468) ([upstream repository](https://github.com/799953468/WearBrigde)), built with **[LSPosed (libxposed API 102+)](https://github.com/LSPosed/LSPosed)** and **[miuix](https://github.com/compose-miuix-ui/miuix)**.

![Android](https://img.shields.io/badge/Android-14%2B-3DDC84?logo=android&logoColor=white)
![libxposed](https://img.shields.io/badge/libxposed-API%20102%2B-blue)
![Kotlin](https://img.shields.io/badge/Kotlin-2.5-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/UI-miuix%200.9.4-4285F4)
[![License: CC BY-NC-SA 4.0](https://img.shields.io/badge/License-CC%20BY--NC--SA%204.0-lightgrey.svg)](LICENSE)
[![Release](https://img.shields.io/github/v/release/venudinesh/WearBrigde?include_prereleases)](https://github.com/venudinesh/WearBrigde/releases)

</div>

---

> [!NOTE]
> **About this fork**
>
> This repository is an unofficial English-language fork of [799953468/WearBrigde](https://github.com/799953468/WearBrigde).
> It is regenerated automatically from the upstream source: new or changed Chinese strings are translated to English, unit-test expectations are localized, and English-only APKs are built, signed and published under [Releases](https://github.com/venudinesh/WearBrigde/releases).
> The in-app updater in these builds points at this fork, and the companion watch plug-in is published from [venudinesh/WearDirtyFrag-Release](https://github.com/venudinesh/WearDirtyFrag-Release).
> Original project, design and implementation: **799953468** and upstream contributors. See [License](#license) for attribution and modification details.

---

## Overview

When a Galaxy Watch is paired with a non-Samsung Android phone (Xiaomi HyperOS, OnePlus, Pixel, etc.), Galaxy Wearable plug-ins, Samsung Health, Health Monitor (SHM) and Samsung Smart Card detect the phone manufacturer and region and silently disable many native integration features.

**WearBridge** restores the core Galaxy Watch experience on non-Samsung Android devices by extending system-level protocol bridging through LSPosed hooks without modifying the system framework, and provides a visual companion app for live configuration, status telemetry and a Root-powered keep-alive guard.

---

## Feature Overview

### 1. Do Not Disturb, sleep, cinema mode and wearing-watch mute (Linkage Center)

- **Two-way Do Not Disturb and sleep mode sync**: when the watch enters sleep mode or manually enables Do Not Disturb, the phone enables Do Not Disturb automatically (configurable as "Priority only / Alarms only / Total silence"); when the phone toggles Do Not Disturb, the change is synced back to the watch
- **Cinema mode linkage**: when cinema mode is enabled/disabled on the watch, the phone's Do Not Disturb and mute state follow automatically
- **Auto-mute phone while wearing the watch and screen is off**: when the watch is worn and the phone is locked/screen-off, the phone's notification volume is muted automatically and restored when the watch is removed or the screen turns on, reducing repeated ringing
- **Smart debounce and write-back protection**: configurable wake debounce (0-10 s), write-back suppression window (off-30 s) and "restore only Do Not Disturb enabled by this module", so a manually enabled Do Not Disturb is never accidentally turned off

### 2. Alarm, countdown, world clock and calendar enhancements (Linkage Center)

- **Two-way Xiaomi Clock alarm sync**: sync phone alarms to native Galaxy Watch alarms, with ring notifications, watch-side dismiss/snooze, and enabling/disabling, changing the time or deleting phone alarms directly on the watch
- **Two-way countdown sync and live Now Bar seconds**: Xiaomi Clock (DeskClock) and native Galaxy Watch countdown state are shared; starting a countdown automatically pushes a live ticking card to the watch Now Bar, and pause/resume/close can be controlled on the watch
- **World clock sync**: automatically syncs the Xiaomi Clock city list to the watch world clock
- **Samsung Calendar enhancements**: unlocks Chinese holidays, incremental and cross-configuration sync, and watch-side calendar reminder dismissal

### 3. 21 categories of headless silent health-data bridging (Samsung Health -> Xiaomi Sports Health)

Everything is exported quietly in the background through `ContentProvider` and written into Xiaomi Sports Health **without interrupting foreground apps**. Supports event-listener triggering and a custom periodic fallback (event-triggered only / 30 minutes / 1 hour / 2 hours / 6 hours):

| Group | Supported data types (21 categories) |
|---|---|
| **Core vitals (9)** | Heart rate, blood oxygen, stress, steps, calories, floors, standing, activity phase, moderate-to-vigorous activity |
| **Exercise and routes (1)** | Exercise reports and GPS routes |
| **Body composition and blood pressure (2)** | Weight & BIA body composition, blood pressure |
| **Skin temperature and recovery (6)** | Skin temperature, body temperature trend, resting heart rate, training load, VO2 Max, energy score |
| **Sleep and alerts (3)** | Night sleep (including stages, heart rate, blood oxygen, respiratory rate and HRV), sporadic naps, abnormal heart-rate/blood-oxygen alerts |

### 4. Samsung ecosystem unlocks (9 switches)

Grouped clearly by host app, each switch can be toggled as needed:

- **Galaxy Wearable and watch plug-ins (3)**
  - **Watch-side manufacturer spoofing**: reports the phone as a Samsung device to the watch, avoiding "Samsung phone required" prompts on the watch
  - **Samsung smart wearable device unlock**: runs with Samsung phone logic, unlocking the watch-side Wallet and Smart Card entry points
  - **Samsung smart wearable region unlock**: treated as a non-Chinese model, giving watch faces and the store access to global content
- **Samsung Health and Health Monitor (4)**
  - **SHM region unlock**: bypasses CSC / region and Root detection (supports SHM 1.5.4+ using the `HK` region strategy, unlocking blood pressure, ECG2 + IHRN and sleep apnea 2.0 together)
  - **SHM age restriction removal (22 years, optional)**: removes the Health Monitor 22-year age threshold on demand
  - **Samsung Health region unlock**: ignores China-region account restrictions and GMS wearable transfer blocks, and also lets China-region Samsung accounts enable cloud sync on the Global Samsung Health APK
  - **Samsung Health advanced unlock**: lets callers see unlocked `FlavorUtil` and advanced capability switches (meditation, sleep coaching+, heart health score, PHR, Health Connect, etc.) without affecting cloud sync or policy checks
- **Samsung Smart Card Samsung Pay Gear (2 + repair tool)**
  - **Remove Smart Card update check**: skips forced version checks at launch and activation
  - **Fix Smart Card account login and token refresh**: fixes missing China-region authentication domains and the spinning account cache issue
  - **One-tap 5.x database repair (Root)**: automatically recreates the missing `inbox_message` table, fixes crashes after downgrade/overwrite installs and preserves existing cards

> [!WARNING]
> ECG and blood-pressure monitoring are medical reference features. If they have not been approved by regulators in your region, using them may carry compliance and measurement-accuracy risks; evaluate them at your own discretion.

### 5. Watch ecosystem tools and companion plug-in console (Tools & Plug-ins)

- **Watch recorder enhancements**: unlocks Wi-Fi Direct high-speed transfer for the watch recorder, removes VoiceNote update pop-ups, and automatically imports received recordings into the Xiaomi Recorder directory
- **Watch remote control for Xiaomi Camera (experimental)**: unlocks the watch-side camera controller app, supporting remote shutter, timer shots, video recording, zoom control and live thumbnail feedback
- **Wireless APK push install**: sends a local phone APK directly to the watch over the watch plug-in channel or Wear OS Data Layer and installs it wirelessly, with online update checks and one-tap installation for the watch companion plug-in
- **WatchLink v2 watch privilege toolkit**: pairs with a same-signature watch companion plug-in (certificate SHA-256 + HMAC mutual authentication) and exposes **12 watch privilege tools** on the phone (sleep apnea unlock, SHM deep unlock and 28-day blood-pressure calibration renewal, Samsung Health Lab switches, battery saver and background suppression, app management and debloat, tap-free silent APK install, enabling hidden native apps, system parameter tuning, direct watch mode control, runtime CSC region spoofing, OTA update protection, PC-free diagnostics and permission granting)

### 6. Static compatibility engine, watch telemetry, Root Wi-Fi sync, process keep-alive and update channels (System Center)

- **DexKit multi-version APK static compatibility scanning with circuit-breaker protection**: the companion app includes the DexKit 2.0 declarative static scanning engine and circuit breaker, automatically verifying Hook compatibility for each host APK version (including R8-obfuscated targets); incompatible items are disabled automatically with diagnostic details in the UI, preventing crashes when host apps update
- **Watch battery telemetry, system Bluetooth announcements, Smart Hub integration and focus notifications**: shows watch battery percentage, charging state, battery-saver mode, wearing state and Bluetooth/cloud connection state in real time; broadcasts watch battery and charging state to system Bluetooth (for Bluetooth settings, status bar and battery widgets), integrates the watch card into the HyperOS Smart Hub device control center, and automatically pushes HyperOS live focus notifications / Super Island while charging, with customizable full-battery reminder thresholds (85% / 95% / 100%) and instant Bluetooth disconnect alerts
- **One-tap Root Wi-Fi password sync**: reads saved personal Wi-Fi configurations from the system `WifiConfigStore.xml` via Root (automatically skipping enterprise networks and temporary hotspots) and pushes them to the watch plug-in to sync to the Galaxy Watch; **credentials are never written to disk in plaintext or written to logs**
- **Root process keep-alive guard**: monitors the watch plug-in, Wearable, Samsung Health and this app's process state in real time, with one-tap Doze whitelist, standby bucket, HyperOS/MIUI battery-unrestricted settings and periodic background revival patrols
- **Dual update channels and in-app updater**: freely switch between **Stable** and **Beta** channels, automatically compare GitHub Releases and download, verify and install APK updates directly in the app

---

## Requirements

| Item | Requirement |
|---|---|
| **Phone OS** | Android 14+ (API 34+), any non-Samsung device (deeply tuned for Xiaomi HyperOS) |
| **Root solution** | Magisk / KernelSU / APatch |
| **Xposed framework** | [LSPosed](https://github.com/LSPosed/LSPosed) (Vector / Zygisk, requires libxposed API 102+) |
| **Watch device** | Galaxy Watch paired through Galaxy Wearable (with the matching watch plug-in installed) |

---

## Installation and Configuration

1. Go to [Releases](https://github.com/venudinesh/WearBrigde/releases) to download the latest APK, or [build it yourself](#build-instructions).
2. Install the APK. If HyperOS/MIUI blocks `adb install`, install through Root:
   ```bash
   adb push app-release.apk /data/local/tmp/
   adb shell su -c 'pm install -r /data/local/tmp/app-release.apk'
   ```
3. Enable **WearBridge** in the **LSPosed Manager** and select the following **11 target scope packages** as needed:

   | Target package | Purpose |
   |---|---|
   | `com.samsung.wearable.watchuniteplugin` | Galaxy Watch8 / Ultra universal watch plug-in (Do Not Disturb / sleep / cinema / battery / Wi-Fi / alarm / countdown / world clock / calendar / recorder / camera) |
   | `com.samsung.wearable.watch7plugin` | Galaxy Watch7 dedicated plug-in (same as above; select the plug-in actually installed) |
   | `com.samsung.wearable.watch6plugin` | Galaxy Watch6 dedicated plug-in (same as above; select the plug-in actually installed) |
   | `com.samsung.android.heartplugin` | Galaxy Watch5 / 5 Pro dedicated plug-in (same as above; select the plug-in actually installed) |
   | `com.samsung.android.waterplugin` | Galaxy Watch4 / FE plug-in (same as above; select the plug-in actually installed) |
   | `com.samsung.android.samsungpay.gear` | Optional: Samsung Smart Card update-check removal and account-login fix |
   | `com.samsung.android.shealthmonitor` | Optional: Samsung Health Monitor region unlock and 22-year age limit removal |
   | `com.sec.android.app.shealth` | Optional: Samsung Health region/advanced unlocks and 21-category headless health-data export |
   | `com.mi.health` | Optional: silent writes of 21 health-data categories into Xiaomi Sports Health and HyperOS Smart Hub integration |
   | `com.android.deskclock` | Optional: two-way Xiaomi Clock alarm, countdown and world clock sync |
   | `com.android.bluetooth` | Optional: announce watch real-time battery and charging state to system Bluetooth (Bluetooth settings, status bar and battery widgets) |

   > The module's own app (`cn.com.nameidi.wearbridge`) **does not** need to be selected in its own scope; configuration is delivered in real time through the libxposed remote preferences service.

4. Reboot the phone (or restart the corresponding host apps).
5. Open WearBridge and follow the guide to complete the permission checks (with **one-tap Root repair**).

---

## App Navigation

WearBridge 2.0 uses a precision-telemetry Bento interface design (natively supporting Xiaomi miuix light / dark / Monet dynamic-color themes):

- **Dashboard**: real-time connection, vertical battery gauge and wearing-state hero card, capability-matrix shortcuts, recent sync-event timeline with inline filters and a 7-day trend chart
- **Linkage** (two segments: "Do Not Disturb and mode / Clocks and calendars"): two-way Do Not Disturb and sleep sync, cinema mode and wearing/screen-off mute, Xiaomi Clock alarm/countdown/world clock sync and Samsung Calendar enhancements
- **Ecosystem** (three segments: "Ecosystem unlocks / Health bridge / Tools & plug-ins"): 9 unlock switches grouped by host app with compatibility state, 21-category headless health-data bridge and diagnostics, watch recorder/remote camera, wireless APK installer and WatchLink watch plug-in console
- **System** (two-column secondary console): runtime environment and multi-version APK compatibility diagnostics, Root process keep-alive and anti-freeze, watch telemetry and system Bluetooth battery / Smart Hub / focus notifications, Root Wi-Fi password sync, 4-mode appearance themes, dual-channel in-app updates and the 11-package scope list

---

## Build Instructions

Build requirements: **JDK 17**, **Android SDK 37**.

```bash
git clone https://github.com/venudinesh/WearBrigde.git
cd WearBrigde
./gradlew testDebugUnitTest assembleRelease
# Output: app/build/outputs/apk/release/app-release.apk
```

When signing environment variables are not configured, Release builds fall back to debug signing by default for convenient local installation.

| Stack component | Version |
|---|---|
| Gradle | 9.9.3 |
| Android Gradle Plugin | 9.5.3 |
| Kotlin / Compose Compiler | 2.5.0 |
| miuix | 0.9.4 |
| libxposed API / Service | 102.0.0 |

---

## Troubleshooting

<details>
<summary><b>The Dashboard says "plug-in Hook has not reported yet"</b></summary>

- Make sure the LSPosed scope includes the watch plug-in actually installed on the device (`watchuniteplugin`, `watch7plugin`, `watch6plugin`, `heartplugin` or `waterplugin`).
- In **System -> System environment**, use "Restart watch plug-in" or simply reboot the phone.
- Check the LSPosed log for `[WearBridge]` key log lines.
</details>

<details>
<summary><b>Health-data bridging times out or imports nothing</b></summary>

- Make sure both `com.sec.android.app.shealth` and `com.mi.health` are selected in the LSPosed scope and Root permission has been granted.
- If Samsung Health has app lock enabled, or Xiaomi Sports Health is not logged in / has no region selected, open the app manually first to complete an unlock or login.
</details>

---

## Disclaimer

WearBridge is an independent open-source project with no affiliation with or endorsement by Samsung Electronics or Xiaomi Technology. "Galaxy", "Galaxy Watch", "Galaxy Wearable" and "HyperOS" are trademarks of their respective owners. Use responsibly and at your own risk.

## License

Copyright © 2026 [799953468](https://github.com/799953468)

This project is licensed under the **[Creative Commons Attribution-NonCommercial-ShareAlike 4.0 International License (CC BY-NC-SA 4.0)](https://creativecommons.org/licenses/by-nc-sa/4.0/)**, see [LICENSE](LICENSE).

Changes in this fork (maintained by [venudinesh](https://github.com/venudinesh)): English translation of the source and documentation, fork update URLs, localized unit-test expectations, and automated English release builds. These modifications are distributed under the same **CC BY-NC-SA 4.0** license.

- **Attribution (BY)**: when using, copying, distributing or modifying this project, you must clearly credit the original author (799953468) and the original repository, and describe the changes made.
- **NonCommercial (NC)**: you may not use this project or its derivatives for commercial purposes.
- **ShareAlike (SA)**: if you modify, transform or build upon this project, you must distribute your contributions under the same **CC BY-NC-SA 4.0** license.
