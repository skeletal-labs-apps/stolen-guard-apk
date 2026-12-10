# Stolen Guard — Release & Update Documentation

## Overview

Stolen Guard is distributed as a signed release APK via private link (not Play Store). Updates are announced through Firebase Remote Config. When a new APK is published, users see an "Update available" dialog with a download link.

## Architecture

| Component | Purpose | Location |
|-----------|---------|----------|
| Build | Release APK signed with keystore | `./gradlew :app:assembleRelease` |
| APK storage | GitHub Releases | `https://github.com/skeletal-labs-limited/stolen-guard/releases` |
| Website | Download page + privacy policy | Firebase Hosting at `https://stolen-guard.web.app` |
| Update checks | Firebase Remote Config | `stolen-guard` Firebase project |
| CI/CD | GitHub Actions | `.github/workflows/release.yml` |

## Prerequisites (local machine)

- Java 17 JDK (Eclipse Temurin recommended)
- Android SDK: `compileSdk 35`, build-tools `35.0.0`, platform `android-35`
- Release signing keystore: `C:\old_valid\stolen-guard-release.jks`
- Gradle wrapper: `gradlew` / `gradlew.bat`

## Signing credentials (never commit to git)

Set these environment variables before building:

```powershell
$env:STOLEN_GUARD_STORE_FILE="C:\old_valid\stolen-guard-release.jks"
$env:STOLEN_GUARD_STORE_PASSWORD="<store-password>"
$env:STOLEN_GUARD_KEY_ALIAS="stolen-guard"
$env:STOLEN_GUARD_KEY_PASSWORD="<key-password>"
$env:JAVA_HOME="C:\Program Files\Eclipse Adoptium\jdk-17.0.21.10002-hotspot"
```

The keystore contains one entry: alias `stolen-guard`. Store and key passwords are the same (`GodFav2002*`).

## Release workflow (manual)

### Step 1: Bump version

Edit `app/build.gradle.kts` in `defaultConfig`:

```kotlin
defaultConfig {
    versionCode = 3            // increment by 1 for each release
    versionName = "1.0.2"      // human-readable version
    ...
}
```

### Step 2: Build the release APK

```powershell
$env:STOLEN_GUARD_STORE_FILE="C:\old_valid\stolen-guard-release.jks"
$env:STOLEN_GUARD_STORE_PASSWORD="GodFav2002*"
$env:STOLEN_GUARD_KEY_ALIAS="stolen-guard"
$env:STOLEN_GUARD_KEY_PASSWORD="GodFav2002*"
$env:JAVA_HOME="C:\Program Files\Eclipse Adoptium\jdk-17.0.21.10002-hotspot"

.\gradlew :app:assembleRelease --no-daemon
```

Output: `app\build\outputs\apk\release\app-release.apk`

### Step 3: Compute SHA-256

```powershell
Get-FileHash -Algorithm SHA256 app\build\outputs\apk\release\app-release.apk
```

### Step 4: Create GitHub Release

1. Go to https://github.com/skeletal-labs-limited/stolen-guard/releases
2. Click **"Create a new release"**
3. Tag: `v1.0.2` (match versionName)
4. Title: `Stolen Guard v1.0.2`
5. Upload `app-release.apk` as a release asset
6. Click **"Publish release"**

This produces a download URL like:
```
https://github.com/skeletal-labs-limited/stolen-guard/releases/download/v1.0.2/stolen-guard-1.0.2.apk
```

### Step 5: Update Firebase Remote Config

In [Firebase Console](https://console.firebase.google.com/project/stolen-guard) → Remote Config, set:

| Parameter | Value |
|-----------|-------|
| `latest_version_code` | `3` |
| `minimum_supported_version_code` | `1` |
| `update_download_url` | `https://github.com/skeletal-labs-limited/stolen-guard/releases/download/v1.0.2/stolen-guard-1.0.2.apk` |
| `update_sha256` | `<hash from Step 3>` |
| `update_message` | `A new version of Stolen Guard is available.` |

The app fetches Remote Config on launch (12-hour cache). When `latest_version_code` > installed `versionCode`, the user sees the update dialog.

### Step 6: Commit and push

```powershell
$env:PATH += ";C:\Program Files\Git\bin"
git add -A
git commit -m "Release v1.0.2"
git push origin main
```

This triggers Firebase Hosting redeploy (if connected) and updates the website.

## Automated workflow (GitHub Actions)

`.github/workflows/release.yml` runs on every push to `main` and on manual dispatch.

### What it does

1. Checks out code, sets up JDK 17 + Android SDK
2. Installs Firebase CLI
3. Restores signing keystore from base64 secret
4. Optionally updates `versionCode`/`versionName` from workflow inputs
5. Builds `:app:assembleRelease` with signing credentials
6. Computes APK SHA-256
7. Creates a GitHub Release tagged `v<version>` with the APK as asset
8. Deploys `hosting/` to Firebase Hosting

### Required GitHub Secrets

Go to repo **Settings** → **Secrets and variables** → **Actions** → **New repository secret**:

| Secret | Value | Source |
|--------|-------|--------|
| `STOLEN_GUARD_KEYSTORE_B64` | base64 of the `.jks` file | `certutil -encode "C:\old_valid\stolen-guard-release.jks" keystore.b64` |
| `STOLEN_GUARD_STORE_PASSWORD` | Keystore password | `GodFav2002*` |
| `STOLEN_GUARD_KEY_ALIAS` | Key alias | `stolen-guard` |
| `STOLEN_GUARD_KEY_PASSWORD` | Key password | `GodFav2002*` |
| `FIREBASE_TOKEN` | Firebase CLI auth token | Run `firebase login:ci` on your machine |

### Manual trigger

In GitHub → **Actions** → **"Build and Release Stolen Guard"** → **Run workflow** → enter `version_name` and `version_code`.

## Allowed download hosts

`app/src/main/java/app/stolenguard/ui/MainActivity.kt` defines `OFFICIAL_DOWNLOAD_HOSTS`. Only HTTPS URLs from these hosts are accepted for updates:

```kotlin
val OFFICIAL_DOWNLOAD_HOSTS = setOf(
    "stolen-guard.web.app",
    "stolen-guard.firebaseapp.com",
    "firebasestorage.googleapis.com",
    "storage.googleapis.com",
    "github.com",
)
```

If you add a new host (e.g., Vercel, custom domain), add it here or the app will reject the download URL.

## Website (Firebase Hosting)

- Live at: `https://stolen-guard.web.app`
- Source: `hosting/` folder (`index.html`, `privacy.html`)
- Deploys automatically on push to `main` (via GitHub Actions)
- APKs are NOT hosted on Firebase (Spark plan blocks executables) — they go to GitHub Releases

## Testing before release

On a real Android device (API 26+):

1. Install the previous APK
2. Arm Stolen Guard
3. Send SMS `STOLEN ####` with the correct 4-digit recovery code
4. Confirm alarm starts (siren, torch, vibration)
5. Stop with the 6-digit Owner PIN
6. Install the new APK over the old one (same signing key required)
7. Confirm update dialog appears and download link works

## Security notes

- Never commit the `.jks` or signing passwords to git (`*.jks`, `*.keystore` are in `.gitignore`)
- The APK must be signed with the **same keystore/alias** as the installed version, or the update install will fail with a signature mismatch
- Remote Config `update_download_url` is validated against `OFFICIAL_DOWNLOAD_HOSTS`
- SHA-256 is displayed to users so they can verify download integrity
- `local.properties`, `.gradle/`, `build/` are excluded from git

## Future releases

1. Bump `versionCode` in `app/build.gradle.kts`
2. Build release APK locally (or via GitHub Actions)
3. Create GitHub Release with APK asset
4. Update Firebase Remote Config with new URL + SHA-256
5. Commit and push (`git push origin main`)
