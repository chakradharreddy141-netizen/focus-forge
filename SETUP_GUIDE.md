# FocusForge Setup & Installation Guide

This guide covers building FocusForge on your PC, installing it on your **Realme P3 Ultra 5G (Realme UI 7.0 / Android 15)**, configuring the permissions so Realme UI never kills it, and pushing it to GitHub.

---

## Part 1: Build the APK on Your PC (Android Studio)

1. Open **Android Studio** (`Android Studio 2026.1.4` is already installed on your PC).
2. Click **Open** and select:
   `C:\Users\chakr\Projects\Antigravity\FocusForge`
3. Wait for Gradle sync to finish (the first sync downloads AGP 9.1.0, Kotlin 2.3.20, Room, Hilt, and Compose libraries; `gradle-9.3.1` + `android-37.0` SDK are matched to your installation).
4. **Option A - Install directly via USB (Fastest)**:
   - On your Realme P3 Ultra 5G: go to **Settings -> About device -> Version -> Version number** and tap it **7 times** to enable Developer Options.
   - Go to **Settings -> System & updates / Additional settings -> Developer options** and turn on **USB Debugging**.
   - Plug your phone into your PC via USB and tap **Allow** on the USB debugging popup.
   - In Android Studio, select **RMX5030** in the top device dropdown and click the green **Run** button.
5. **Option B - Build a standalone APK**:
   - In Android Studio top menu: **Build -> Build App Bundle(s) / APK(s) -> Build APK(s)**.
   - Copy `app\build\outputs\apk\debug\app-debug.apk` to your phone and install it.

---

## Part 2: Realme P3 Ultra 5G First-Run Permissions (Important!)

Android 15 hides the "Allow restricted settings" menu until you try enabling Accessibility once. Follow this exact order if you installed the `.apk` from your phone's file manager (if you installed directly via USB from Android Studio, skip straight to step 2):

1. **Trigger & Unlock Restricted Settings (in this exact order)**:
   - Open FocusForge Onboarding and tap **Enable** on **1. Accessibility Service** (or open phone **Settings -> Accessibility -> Downloaded apps -> FocusForge**).
   - If Android lets you toggle **FocusForge** ON right away, you do not need restricted settings at all. Continue to step 2.
   - If a popup appears saying *"Restricted setting: For your security, this setting is currently unavailable"*, tap **OK**.
   - Now go back to FocusForge and tap **Open App Info** (or phone **Settings -> Apps -> App management -> FocusForge**).
   - Tap the **3-dot menu (`⋮`)** in the top-right corner -> tap **Allow restricted settings** -> confirm with your fingerprint or PIN.
2. **Enable Accessibility Service**:
   - Return to **Settings -> Accessibility -> Downloaded apps -> FocusForge** and toggle it **ON**.
3. **Display Over Other Apps**:
   - Tap **Allow** in Onboarding -> toggle **FocusForge** ON.
4. **Usage Access**:
   - Tap **Grant** -> find **FocusForge** -> toggle **Permit usage access** ON.
5. **Notifications**:
   - Tap **Allow** so the Focus Timer countdown and protection status stay visible.

---

## Part 3: Keep FocusForge Alive on Realme UI 7.0 (Anti-Kill Checklist)

Realme UI / ColorOS aggressively kills background apps to save battery. Do all 3 steps once:

1. **Unrestricted Battery Usage**:
   - In FocusForge Settings/Onboarding tap **Whitelist Battery** (or go to **App Info -> Battery usage**) -> enable **Allow background activity** (or set to **No restrictions**).
2. **Auto-Start**:
   - Tap **Realme Auto-Start** in FocusForge Onboarding/Settings (or **Phone Settings -> Apps -> Auto-launch**) -> enable **FocusForge** so it restarts automatically after reboots.
3. **Lock FocusForge in Recent Apps**:
   - Swipe up to open **Recent Apps**.
   - Tap the **3-dot menu** (or pull down slightly) on the FocusForge card -> tap **Lock**. A small padlock icon appears so "Clear all" will never kill it.

---

## Part 4: Push to GitHub & Enable Free Cloud APK Builds

Once you are happy with testing it on your phone:

```powershell
cd C:\Users\chakr\Projects\Antigravity\FocusForge
git init
git add .
git commit -m "Initial FocusForge v1.0.0 release"
```

Create a new public repository named `focus-forge` on GitHub, then push:

```powershell
git remote add origin https://github.com/chakradharreddy141-netizen/focus-forge.git
git branch -M main
git push -u origin main
```

Every push to `main` triggers [.github/workflows/build.yml](.github/workflows/build.yml) to run the unit tests and produce a downloadable debug APK in GitHub Actions. Pushing a version tag like `git tag v1.0.0 && git push origin v1.0.0` triggers [.github/workflows/release.yml](.github/workflows/release.yml) to publish an APK under GitHub Releases automatically.
