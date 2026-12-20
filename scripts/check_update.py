"""Check the stable Android upgrade contract before publishing a signed APK."""
import argparse
import os
from pathlib import Path
import re
import subprocess

ROOT = Path(__file__).resolve().parents[1]
PACKAGE = "com.focusforge"
SIGNER = "88c0d630d97ae671bdd75cc66f16b97462d4ebf4aeb67384c1bd6a695197d7a4"
BASE_CODE = 16


def require(ok, message):
    if not ok:
        raise SystemExit(message)


def source_check():
    src = ROOT / "app/src/main/java/com/focusforge"
    build = (ROOT / "app/build.gradle.kts").read_text(encoding="utf8")
    require(re.search(r'(?m)^\s*applicationId\s*=\s*"com\.focusforge"\s*$', build), "Stable applicationId changed")
    require("applicationIdSuffix" not in build, "Review any package suffix before merging")
    db = (src / "di/DatabaseModule.kt").read_text(encoding="utf8")
    require('"focusforge.db"' in db and "fallbackToDestructiveMigration" not in db,
            "Preserve the database name and use explicit migrations")
    prefs = (src / "data/prefs/FocusForgePreferences.kt").read_text(encoding="utf8")
    require('preferencesDataStore(name = "focusforge_prefs")' in prefs, "Preserve the preferences file")
    require('"quick-study"' in (src / "ui/DailyPlan.kt").read_text(encoding="utf8"), "Preserve the daily plan store")
    schema = (src / "data/db/FocusForgeDatabase.kt").read_text(encoding="utf8")
    version = int(re.search(r"version\s*=\s*(\d+)", schema)[1])
    require(version >= 7, "Database downgrade")
    for n in range(7, version):
        require(f"MIGRATION_{n}_{n+1}" in db.split(".addMigrations(", 1)[-1].split(")", 1)[0],
                f"Missing registered migration {n} to {n+1}")
        require((ROOT / f"scripts/test_migration_{n}_{n+1}.py").is_file(),
                "Add a populated migration test for every schema change")


def inspect_apk(path):
    sdk = Path(os.environ.get("ANDROID_HOME") or os.environ["ANDROID_SDK_ROOT"])
    dirs = [d for d in (sdk / "build-tools").iterdir() if re.fullmatch(r"\d+\.\d+\.\d+", d.name)]
    tools = max(dirs, key=lambda d: tuple(map(int, d.name.split("."))))
    signer = subprocess.check_output(["java", "-jar", str(tools / "lib/apksigner.jar"),
                                      "verify", "--print-certs", str(path)], text=True)
    require(re.findall(r"Signer #\d+ certificate SHA-256 digest: (\w+)", signer) == [SIGNER],
            f"Wrong release certificate in {path}")
    aapt = tools / ("aapt.exe" if os.name == "nt" else "aapt")
    info = subprocess.check_output([str(aapt), "dump", "badging", str(path)], encoding="utf8")
    match = re.search(r"package: name='([^']+)' versionCode='(\d+)' versionName='([^']+)'", info)
    require(match and match[1] == PACKAGE, "Wrong Android package")
    require("application-debuggable" not in info and "application-label:'FocusForge'" in info,
            "Expected a non-debuggable FocusForge APK")
    require(re.fullmatch(r"\d+\.\d+\.\d+", match[3]), "Only stable versions may ship")
    return int(match[2]), match[3]


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--source-only", action="store_true")
    parser.add_argument("--previous", type=Path)
    parser.add_argument("--apk", type=Path)
    parser.add_argument("--tag")
    args = parser.parse_args()
    source_check()
    if not args.source_only:
        require(args.previous and args.apk and args.tag, "Provide --previous, --apk and --tag")
        old, previous = inspect_apk(args.previous)
        new, version = inspect_apk(args.apk)
        require(new >= BASE_CODE and new > old, "versionCode must increase")
        require("v" + version == args.tag and tuple(map(int, version.split("."))) >
                tuple(map(int, previous.split("."))), "Version or tag mismatch")
        print(f"Verified {PACKAGE} {previous} ({old}) -> {version} ({new}) with the stable signer")
