# FocusForge release policy

Ship one signed stable APK as `FocusForge-vX.Y.Z.apk` on the original `com.focusforge` package. Never ship Preview, use a debug key, rotate the signing key, or add a package suffix. Use the existing protected release key. Never commit credentials or signing material.

Before publishing, download the preceding stable APK from GitHub Releases and run `python scripts/check_update.py --previous previous.apk --apk app/build/outputs/apk/release/app-release.apk --tag vX.Y.Z`. Stop if this fails. This applies to local uploads as well as CI. Increase both versionCode and the release version.

Keep database, preferences and file identities stable. For each schema increment register a Room migration and add a populated `scripts/test_migration_N_M.py` test. Run every migration test and the unit suite. Verify the upgrade on an isolated emulator with existing rules, settings, history and XP. Install in place with `adb install -r` and compare the saved data after relaunch. Never clear data or uninstall to resolve an update failure. If the key is unavailable, recover the existing key instead of creating another one.
