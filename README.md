# FocusForge

**100% free, open-source, offline digital detox and focus engine for Android.**

[![Platform](https://img.shields.io/badge/Platform-Android%208.0%2B%20(API%2026%E2%80%9335)-3DDC84?logo=android&logoColor=white)](app/build.gradle.kts)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.3.20-7F52FF?logo=kotlin&logoColor=white)](gradle/libs.versions.toml)
[![UI](https://img.shields.io/badge/UI-Jetpack%20Compose%20%2B%20Material%203-4285F4)](gradle/libs.versions.toml)
[![Privacy](https://img.shields.io/badge/INTERNET%20Permission-None%20(100%25%20Offline)-0F766E)](app/src/main/AndroidManifest.xml)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)

FocusForge eliminates infinite-scroll traps, enforces mindful friction before distracting apps open, and builds durable focus habits without subscriptions, ads, accounts, or cloud telemetry.

FocusForge runs offline. Its [manifest](app/src/main/AndroidManifest.xml) requests no internet access.

## FocusForge 2.4.0 · Stable

[Download FocusForge for Android](https://github.com/chakradharreddy141-netizen/focus-forge/releases/download/v2.4.0/FocusForge-v2.4.0.apk) · [Release notes](https://github.com/chakradharreddy141-netizen/focus-forge/releases/tag/v2.4.0)

**Already on 2.3.0?** Open the next signed APK and choose **Update**. Keep the app installed and its storage intact. If Android asks you to uninstall, cancel and check the package and signature. The configuration export is not a full history backup.

<p align="center">
  <img src="docs/protect-240.png" width="31%" alt="Protect shows scheduled rules and permission status">
  <img src="docs/settings-240.png" width="31%" alt="Settings categories">
  <img src="docs/rank-240.png" width="31%" alt="First light chapter with XP and daily goal progress">
</p>

- **Protect** prioritizes configured apps and shows when blocking needs attention. Choose **Schedules** to preview a profile across 24 hours. The menu beside a custom rule contains edit, lock and delete.
- **Settings** separates blocking access, unlocks and bedtime, appearance, optional steps, advanced locks and data tools.
- **Rank & XP** groups the 18 existing ranks into six landscape chapters. The weekly summary uses your current daily goal. Open **Daily milestones & offline notes** for quests. Detailed analytics are under **Progress → Insights**.

- **Today** shows a split-flap timer over your chosen scenery. After two full days away, try a five-minute restart without changing your saved duration.
- **Progress → World** lets you explore 28 days of focus time by week. If a weekly target becomes unreachable, review a smaller goal in **Week**.
- After two unlocks in 30 minutes, eligible challenges offer an optional ten-second pause. Taking it never grants an unlock.
- **My plan** lets you name the moment you usually start scrolling. Today shows a practical alternative until you enter a task.
- **Progress → Week** suggests a target from your last seven completed days. Choose how many days to focus and how many minutes count. Multiple sessions on the same day add together. Changing your timer preset leaves this target intact.
- **Today** shows your next step and the scene selected in **Progress → World**. Grow from Seed to Evergreen by focusing for at least ten minutes on 100 separate days. Your XP rank and earned themes remain separate.
- **Protect** lets you choose a shorter pass after a challenge when the unlock journal is enabled. It rechecks the same foreground app at expiry and offers a pause after repeated unlocks.
- **Progress → Week** looks for a consistent time of day across at least three separate days in the last two weeks. It suggests reviewing blocks when at least three attempts involve the same app on two or more days in the past week.
- Tap a medal in **Progress → World** to see the reward and progress. Two clock themes unlock after three and seven qualifying days.
- Tap a daily bar to inspect focus time. Today and the decisions chart include the current day. Weekly review compares finished days.
- Each day with ten or more minutes grows a pine on the timer landscape, up to 100. Finishing a session shows the time credited and the remaining daily target. A self-reported offline activity now earns 10 XP. Previously recorded totals are retained.
- Select both Instagram Reels and YouTube Shorts during setup. In **Protect → Schedules**, apply Study (18:00–20:00 daily), Work (09:00–17:00 weekdays), Sleep (22:00–07:00 daily), or All day to selected app rules. This replaces their previous hours. Locked rules are protected.
- **Protect → Check setup** reports permissions, service connection and rule schedules. Test the selected app or feature on your own device to confirm blocking. Focus sessions and bedtime policies can also apply.

## Desk clock · 1.8.0

![Blue hour landscape clock on Android](docs/clock/landscape.png)

Tap the clock in Focus to fill the screen. Turn your phone sideways to put it on a desk, even with system rotation locked. Tap again to reveal the controls.

**DND is optional every time.** Granting permission leaves alerts unchanged. Tap DND to allow alarms only for this clock session. Tap again or close the clock to end it. If Android is already managing DND, the clock leaves it alone.

Choose from six [field recordings](app/src/main/assets/SOUNDS.md) and set the volume before you settle in. Tap the active sound to stop it.

---

## Feature Highlights

### 1. Feature-Level Blocking (Not Just Whole-App Locks)
Instead of forcing you to give up useful messaging or educational tools altogether, FocusForge inspects visible accessibility view hierarchies and redirects you out of addictive feeds while leaving core utility intact:

| Platform | Package | Selective Feature Targets |
| :--- | :--- | :--- |
| **Instagram** | `com.instagram.android` | Reels, Explore, Stories, Home Feed, plus **DMs-Only Mode** (`dms_safe_ids` keep direct messages usable) |
| **YouTube** | `com.google.android.youtube` | Shorts, Explore, Comments, Recommendations, **Study Mode** whitelist, plus **Auto-Skip Ads** via Accessibility |
| **Snapchat** | `com.snapchat.android` | Spotlight & Discover (`spotlight_container`, `opera_viewer`) |
| **X (Twitter)** | `com.twitter.android` | For You algorithmic feed, Explore / Trending |
| **Facebook** | `com.facebook.katana` | Reels, News Feed, Stories |
| **Reddit** | `com.reddit.frontpage` | Popular & Watch feeds |
| **Any Installed App** | Custom selection | Full-App Lock, Feature-Only Block, or Daily Time Budget (`TIME_BUDGET`) |

- **Create & Edit Rules In-Place**: Configure block mode, feature switches, challenge type, daily minute caps, and schedules, or update any existing app rule directly via the edit dialog without deleting and recreating rules.
- **Flexible Schedules**: Apply day-of-week filters and start/end time windows, including overnight schedules that wrap cleanly across midnight.
- **Tunable Local Detector Config**: Detection selectors live in [`app/src/main/assets/detectors.json`](app/src/main/assets/detectors.json) and can be customized locally via JSON override.

### 2. Friction Challenges & Mindful Unlock Journal
When a restricted app or time-capped feature triggers a gate (`BlockOverlayActivity`), FocusForge inserts intentional pause before granting a timed pass:
- **Hold to Unlock**: Configurable countdown press (3s to 120s, customizable per rule).
- **Math Challenge**: Customizable arithmetic problems supporting Addition, Subtraction, Multiplication, and Mixed operations across Easy, Medium, and Hard difficulty.
- **Type Mindfulness Sentence**: Deliberately type an intention prompt or configure a custom commitment phrase.
- **Step Counter Challenge**: Adjustable target step meter (5 to 100 steps) tracked via Android hardware step detector or accelerometer cadence fallback.
- **Strict / No-Unlock**: Immediate enforcement with zero override option.
- **Mindful Unlock Journal**: Mood check-in (`BORED`, `STRESSED`, `HABIT`, `INTENTIONAL`, `LONELY`, `PROCRASTINATING`) plus quick reason presets logged locally before timed passes start.

### 3. Flip Clock Desk Studio, Focus Routines & Ambient Audio
- **3D Mechanical Split-Flap Flip Clock**: True 3D page-turn animations across Clock, Pomodoro, Countdown Timer, and Stopwatch modes with portrait and edge-to-edge landscape fullscreen Desk Mode, keep-screen-on support, 5 themes (`Classic Obsidian`, `Paper Ivory`, `Retro Amber`, `Mint Desk`, `Slate Ink`), 3 font styles, 12h/24h toggle, and optional seconds/date strip.
- **Offline World Clocks, Floating Overlay & Widget**: Track multiple global city time zones offline via `ZoneId`, launch a draggable mini Floating Flip Clock overlay (`FloatingClockService`), or pin the minimalist `FlipClockWidgetProvider` directly to your home screen.
- **Focus routines** combine a schedule with a blocking mode and an offline recording.

### 4. Browser Website Shield (Smart Sub-Path Snap-Back)
Inspects active browser URL bars locally across Chrome, Brave, Edge, Firefox, Opera (`com.opera.browser`, Mini, GX), Vivaldi, Kiwi, DuckDuckGo, Samsung Internet, and HeyTap Browser to enforce custom rules or the offline Adult Shield. Sub-path rules such as `m.youtube.com/shorts` can snap back or return directly to `https://m.youtube.com/` inside the browser so you never lose access to the browser or get trapped reloading a Shorts tab.

### 5. Habit Streaks, Consistency & Auto Lock-Screen Wallpaper
- **Unlimited Habit Trackers & Rolling Consistency**: Daily check-ins paired with a GitHub-style calendar heatmap (`StreaksScreen`), showing both consecutive streaks and rolling 30-day / all-time check-in counts so a single missed day never erases cumulative progress.
- **Dynamic Streak Wallpaper Generator**: [`StreakWallpaperGenerator.kt`](app/src/main/java/com/focusforge/wallpaper/StreakWallpaperGenerator.kt) renders custom lock-screen/home-screen wallpapers directly via Android `Canvas` and `WallpaperManager` across four built-in themes: `TEAL_FORGE`, `MINIMAL_AMOLED`, `DARK_SLATE`, and `BOLD_TYPOGRAPHIC`.

### 6. 18-Tier Discipline Ranks, Quests, Protection & Backup
- **Screen Time Analytics**: Uses `UsageStatsManager` to track merged foreground intervals, 7-day history, and daily budget enforcement (`StatsScreen`).
- **Personal progress**. Tap the medal on Today to check the last seven days, XP earned today and the next of 18 ranks. Tap **How XP works** to open the full ladder. Missing a day costs nothing. There is no public leaderboard.
- **Daily XP**. Each completed focus minute earns 1 XP up to 120 minutes. The first resisted distraction earns 10 XP. Every 1,000 steps earns 4 XP up to 12,000 steps. Passive phone use and simply adding a rule earn nothing.
- **Milestones**. Earn another 20, 35 and 55 XP at 10, 25 and 45 total focus minutes respectively. An optional 6,000-step goal adds 40 XP. Logging one offline activity earns 10 XP. Editing it does not award a second bonus. Existing daily XP totals are protected when scoring changes.
- **Bedtime Guardian**: Scheduled overnight wind-down protection window wrapping accurately across midnight.
- **Panic Rescue**: Built-in breathing exercise and urge-surfing reset screen.
- **Anti-Tamper, Dialer Safety & Nuclear Lock**: Optional timed strict lockout (`strictLockUntilEpochMs`), Device Admin uninstall prompt (`FocusForgeDeviceAdmin`), and deliberate 45-second Hold override protection for Settings access (`antiTamperGuard`). Emergency and dialer apps are never blocked.
- **Best-Effort Accessibility Notes**: Selective in-app detectors (Reels, Shorts, YouTube Study Mode, Ad-Skip) and browser URL bar inspection rely on Accessibility view hierarchies of third-party apps and may require selector updates in [`detectors.json`](app/src/main/assets/detectors.json) after major upstream app redesigns.
- **Home Screen Widget**: Shows today's screen time, blocked count, and active streak (`FocusForgeWidgetProvider`).
- **Offline JSON Backup & Restore**: Atomically exports and imports block rules, blocked websites (including custom per-site challenges/schedules), streaks, focus plans, and app preferences inside a database transaction via [`ConfigBackupManager.kt`](app/src/main/java/com/focusforge/data/backup/ConfigBackupManager.kt). Private unlock journals, usage stats, and day-by-day progress logs stay exclusively on device.
- **Multi-OEM Reliability**: Includes `BootReceiver`, WorkManager `ServiceWatchdogWorker`, persisted active Focus Timer recovery, and `DeviceOptimizationHelper` battery/auto-start routing across Google Pixel, Samsung One UI, Xiaomi HyperOS/MIUI, OnePlus/OPPO/Realme (OxygenOS/ColorOS/Realme UI), and Vivo/iQOO.

---

## Privacy & Permissions Breakdown

FocusForge requests only device-local permissions needed for enforcement, clearly scoped in [`AndroidManifest.xml`](app/src/main/AndroidManifest.xml):

| Permission | Purpose | Leaves Device? |
| :--- | :--- | :--- |
| **`INTERNET`** | **Not declared.** Intentionally omitted from manifest. | **No** |
| `BIND_ACCESSIBILITY_SERVICE` | Detects foreground apps, visible short-form feeds, and browser URL bars locally. | No |
| `SYSTEM_ALERT_WINDOW` | Displays the friction overlay (`BlockOverlayActivity`) above blocked apps. | No |
| `PACKAGE_USAGE_STATS` | Reads local device screen-time totals and triggers daily time budgets. | No |
| `QUERY_ALL_PACKAGES` | Lists installed apps in the app-block picker on Android 11+. | No |
| `FOREGROUND_SERVICE` / `POST_NOTIFICATIONS` | Keeps active focus timers and blocking state persistent in the background. | No |
| `RECEIVE_BOOT_COMPLETED` | Re-arms scheduled protection and watchdog workers after phone reboot. | No |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Prevents OEM battery managers from killing the protection service. | No |
| `SET_WALLPAPER` | Applies locally rendered habit-streak wallpapers. | No |
| `ACTIVITY_RECOGNITION` | Powers Walk-to-Unlock challenges and passive daily step tracking for Personality Development insights. | No |
| `health.READ_STEPS` | Optional on-device Health Connect read permission to sync full-day steps matching Google Fit & wearables. | No |
| `BIND_DEVICE_ADMIN` | Optional uninstall guard during active strict / nuclear locks. | No |

---

## Tech Stack & Project Structure

- **Language & Build**: Kotlin `2.3.20` (AGP `9.1.0` built-in Kotlin), Gradle `9.3.1`, KSP `2.3.6`
- **UI**: Jetpack Compose (BOM `2026.11.01`), Material 3 (AMOLED dark mode default + optional Dynamic Colors), Navigation Compose `2.9.0`
- **Architecture & Persistence**: Hilt DI `2.59.2`, Room `2.8.5` (with exported schemas in [`app/schemas/`](app/schemas)), DataStore Preferences `1.1.4`, WorkManager `2.10.1`
- **SDK Compatibility**: `minSdk = 26` (Android 8.0) / `targetSdk = 35` (Android 15) / `compileSdk = 37`

```text
FocusForge/
├── .github/workflows/
│   ├── build.yml                    # Runs unit tests and uploads debug APK on push/PR
│   └── release.yml                  # Publishes on v* tags when release signing is configured
├── app/
│   ├── schemas/                     # Exported Room database schemas (v1 through v5)
│   └── src/
│       ├── main/
│       │   ├── assets/detectors.json # Single source of truth for feature & browser selectors
│       │   └── java/com/focusforge/
│       │       ├── data/            # Room DB, DAOs, DataStore prefs, UsageStats, Health Connect, backup
│       │       ├── di/              # Hilt dependency modules
│       │       ├── domain/          # BlockRuleEngine, RankSystem, PersonalityAnalyzer, StreakManager, AmbientSoundEngine
│       │       ├── service/         # AccessibilityService & NodeMatcher, ForegroundServices, DeviceAdmin, BootReceiver
│       │       ├── ui/              # Modular Compose screens (Home, Blocks, Focus, Streaks, Stats, Personality, Settings, Onboarding, Overlay)
│       │       ├── util/            # Multi-OEM battery and auto-start helpers
│       │       ├── wallpaper/       # Canvas-based streak wallpaper renderer
│       │       ├── widget/          # Home screen AppWidget provider
│       │       └── worker/          # WorkManager service watchdog
│       └── test/java/com/focusforge/
│           ├── BlockRuleEngineTest.kt
│           └── PersonalityAndChallengeTest.kt
├── gradle/                          # Version catalog & wrapper
├── LICENSE                          # GNU GPL v3.0
└── SETUP_GUIDE.md                   # Universal Android USB / APK setup walkthrough
```

---

## Build & Installation

### Update checks for maintainers

Keep the original package, stable certificate, Room database and preferences. Run the [release checks](AGENTS.md) before each upload. The [APK verifier](scripts/check_update.py) checks the previous and new signatures, package, version code and tag. A successful signature check does not prove that a migration preserves user data. Test a populated upgrade as well.

### Option 1: Install Pre-Built APK (GitHub Releases)
[Download the latest signed APK](https://github.com/chakradharreddy141-netizen/focus-forge/releases/latest) or build from source below.

- **Standard FocusForge 1.7 or 1.8** signed with the current key can update directly.
- **Original 1.6.0 GitHub build** uses a different signing key. Android requires uninstalling it before a clean installation. Uninstalling erases its local data. Keep it installed if you still need that history.
- **FocusForge Preview** is a separate app. Keep it until the stable app opens and you have saved anything you want. Disable Preview’s Accessibility service before enabling FocusForge. Uninstall Preview only when ready to erase its local data.
- **Settings → Backup & Share Config** transfers supported configuration. It does not transfer journals, focus history, XP or usage logs.

Choose a timer or a distraction during setup. Today starts a study timer in one tap and shows the next step if blocking needs attention. Under **Protect → Websites**, enter a rule and tap **Test a link** to preview its scope without opening the address.

> **Note on Google Play Protect Warnings**:
> Standalone APKs requesting Android Accessibility access may trigger an automated Play Protect prompt when sideloaded outside Google Play. Do **not** disable Google Play Protect system-wide. Instead, build and install locally from source via Android Studio or `./gradlew assembleDebug` / `adb install app/build/outputs/apk/debug/app-debug.apk`. Maintainers distributing signed release APKs publicly can also submit builds through the [Google Play Protect Developer Appeal Form](https://support.google.com/googleplay/android-developer/contact/protectappeals).

### Option 2: Build with Gradle CLI
Requires Android SDK (`compileSdk = 37`, `targetSdk = 35`) and JDK 17+:

```bash
git clone https://github.com/chakradharreddy141-netizen/focus-forge.git
cd focus-forge

# Run unit tests
./gradlew testDebugUnitTest

# Build debug APK
./gradlew assembleDebug
```

The debug APK is generated at `app/build/outputs/apk/debug/app-debug.apk`. On Windows PowerShell, use `.\gradlew.bat` instead of `./gradlew`.

### Option 3: Android Studio & Device Walkthrough
See [SETUP_GUIDE.md](SETUP_GUIDE.md) for step-by-step instructions covering USB debugging, standalone APK sideloading, unlocking Android 13-15 Restricted Settings for Accessibility, and background battery tuning across Pixel, Samsung, Xiaomi, OnePlus/OPPO/Realme, and Vivo devices.

### CI/CD Workflows
- Pushing to `main` or opening a pull request triggers [`.github/workflows/build.yml`](.github/workflows/build.yml) to execute `testDebugUnitTest` and upload a build artifact (`FocusForge-debug-apk`).
- The [release workflow](.github/workflows/release.yml) signs version tags only when the matching release credentials are configured. Otherwise upload a locally signed APK and SHA-256 checksum to GitHub Releases. Keep the key outside the repository. The v1.7.0 certificate fingerprint is `88c0d630d97ae671bdd75cc66f16b97462d4ebf4aeb67384c1bd6a695197d7a4`.

---

## License

FocusForge is free software distributed under the **GNU General Public License v3.0**. See [LICENSE](LICENSE) for full terms.
