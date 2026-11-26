# FocusForge Setup & Installation Guide

This guide covers building FocusForge from source, installing it on any **Android 8.0+ (API 26 to Android 15)** phone via USB or APK, unlocking Android 13-15 sideload permissions, and configuring battery settings so OEM task killers do not stop the accessibility service.

---

## Part 1: Build & Install on Your PC

### Option A: Build with Gradle CLI

```bash
git clone https://github.com/chakradharreddy141-netizen/focus-forge.git
cd focus-forge
./gradlew assembleDebug
```

On Windows PowerShell, run `.\gradlew.bat assembleDebug`. The APK is generated at `app/build/outputs/apk/debug/app-debug.apk`.

### Option B: Install via Android Studio & USB

1. Open **Android Studio** and select the cloned `focus-forge` directory.
2. Wait for Gradle sync to finish (AGP 9.1.0, Gradle 9.3.1, Kotlin 2.3.20).
3. On your Android phone: open **Settings -> About phone** (or **About device -> Version**) and tap **Build number** (or **Version number**) **7 times** to unlock Developer Options.
4. Enable **USB Debugging** inside **Developer options**, plug your device in via USB, and tap **Allow** on the authorization prompt.
5. Select your device in Android Studio and click **Run** (or choose **Build -> Build App Bundle(s) / APK(s) -> Build APK(s)** to export an APK manually).

---

## Part 2: Sideloading, First-Run Permissions & Restricted Settings (Android 13-15)

### Handling Google Play Protect ("App blocked to protect your device")
When installing a standalone `.apk` that requests the Accessibility Service (which FocusForge uses for local feed detection), Google Play Protect may block installation on certain Android devices. Because FocusForge has zero internet access and cannot transmit data, this is an automated heuristic block.

To proceed:
1. Open **Google Play Store -> Profile icon -> Play Protect**.
2. Tap the **Settings gear icon** in the top-right corner.
3. Temporarily turn off **Scan apps with Play Protect**.
4. Install the FocusForge APK, then re-enable the Play Protect setting.
Alternatively, installing via USB using `adb install FocusForge-v1.0.0.apk` skips this check automatically.

### Enabling Accessibility & Restricted Settings

1. **Accessibility Service (Required)**:
   - Open FocusForge Onboarding and tap **Enable** on **Accessibility Service** (or go to **Settings -> Accessibility -> Downloaded apps -> FocusForge**).
   - If Android lets you toggle it ON immediately, continue to step 2.
   - If Android displays *"Restricted setting: For your security, this setting is currently unavailable"*, tap **OK**.
   - Return to FocusForge and tap **Open App Info** (or **Settings -> Apps -> FocusForge**), tap the **3-dot menu** in the top-right corner, tap **Allow restricted settings**, and authenticate with your fingerprint or PIN.
   - Go back to Accessibility settings and toggle **FocusForge** ON.
2. **Display Over Other Apps (Required)**:
   - Tap **Allow** in Onboarding -> enable overlay permission for **FocusForge**.
3. **Usage Access**:
   - Tap **Grant** -> enable **Permit usage access** for **FocusForge** so real screen-time totals and daily app budgets work accurately.
4. **Notifications**:
   - Tap **Allow** so Focus Timer countdowns and background protection status stay active.

---

## Part 3: Keep FocusForge Alive Across Android Devices

Some Android manufacturers aggressively hibernate background services. Apply these quick checks for your phone:

- **Google Pixel / Motorola / Nothing / Stock Android**: Set FocusForge battery usage to **Unrestricted** under **App Info -> App battery usage**.
- **Samsung (One UI)**: Open **App Info -> Battery -> Unrestricted**, and exclude FocusForge from **Sleeping apps** / **Deep sleeping apps** under **Settings -> Battery -> Background usage limits**.
- **Xiaomi / Redmi / POCO (HyperOS / MIUI)**: In FocusForge Onboarding/Settings tap **Auto-Start Settings** -> enable **FocusForge**, set Battery saver to **No restrictions**, and lock the FocusForge card in **Recent Apps**.
- **OnePlus / OPPO / Realme (OxygenOS / ColorOS / Realme UI)**: Tap **Auto-Start Settings** -> enable **FocusForge**, open **App Info -> Battery usage -> Allow background activity**, and lock FocusForge in **Recent Apps** via its card menu.
- **Vivo / iQOO (FuntouchOS / OriginOS)**: Enable **Autostart** / **Allow background activity** under **App Info -> Battery**, and lock the card in **Recent Apps**.

---

## Part 4: Automated GitHub Builds & Releases

Pushing commits to `main` automatically runs [`.github/workflows/build.yml`](.github/workflows/build.yml) to verify unit tests (`testDebugUnitTest`) and upload `FocusForge-debug-apk` under GitHub Actions. Pushing a version tag such as `git tag v1.0.0 && git push origin v1.0.0` triggers [`.github/workflows/release.yml`](.github/workflows/release.yml) to publish a release APK under GitHub Releases.
