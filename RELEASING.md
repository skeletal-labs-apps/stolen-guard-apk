# Releasing Stolen Guard

## Overview

Stolen Guard is distributed as a signed release APK via private link (not Play Store). Updates are announced through Firebase Remote Config. When a new APK is published, users see an "Update available" dialog with a download link.

## Prerequisites

- Java 17 JDK (Temurin recommended)
- Android SDK with `compileSdk 35`, build-tools `35.0.0`, platform `android-35`
- Release signing keystore: `C:\old_valid\stolen-guard-release.jks`
- Signing credentials (never commit these):
  - `STOLEN_GUARD_STORE_FILE` — path to the `.jks`
  - `STOLEN_GUARD_STORE_PASSWORD` — keystore password
  - `STOLEN_GUARD_KEY_ALIAS` — key alias inside the keystore (`stolen-guard`)
  - `STOLEN_GUARD_KEY_PASSWORD` — key password

## Step 1: Bump the version

Edit `app/build.gradle.kts` in `defaultConfig`:

```kotlin
defaultConfig {
    versionCode = 3            // increment by 1 for each release
    versionName = "1.0.2"      // human-readable version
    ...
}
```

## Step 2: Build the release APK

```powershell
# Set signing credentials (PowerShell)
$env:STOLEN_GUARD_STORE_FILE="C:\old_valid\stolen-guard-release.jks"
$env:STOLEN_GUARD_STORE_PASSWORD="<store-password>"
$env:STOLEN_GUARD_KEY_ALIAS="stolen-guard"
$env:STOLEN_GUARD_KEY_PASSWORD="<key-password>"
$env:JAVA_HOME="C:\Program Files\Eclipse Adoptium\jdk-17.0.21.10002-hotspot"

.\gradlew :app:assembleRelease --no-daemon
```

Output: `app\build\outputs\apk\release\app-release.apk`

## Step 3: Compute the APK SHA-256

```powershell
Get-FileHash -Algorithm SHA256 app\build\outputs\apk\release\app-release.apk
```

Copy the hash — you'll need it for Remote Config.

## Step 4: Upload the APK to your download host

Upload `app-release.apk` to your Vercel deployment (or Firebase Hosting). Get the public HTTPS URL, e.g.:

```
https://stolen-guard.vercel.app/app-release.apk
```

Add this domain to `OFFICIAL_DOWNLOAD_HOSTS` in `app/src/main/java/app/stolenguard/ui/MainActivity.kt` if it's not already listed:

```kotlin
val OFFICIAL_DOWNLOAD_HOSTS = setOf(
    "stolen-guard.web.app",
    "stolen-guard.firebaseapp.com",
    "firebasestorage.googleapis.com",
    "storage.googleapis.com",
    "your-vercel-domain.vercel.app",   // add here
)
```

## Step 5: Publish the update in Firebase Remote Config

In the Firebase Console (or via Firebase CLI), set these Remote Config parameters:

| Parameter | Value | Notes |
|-----------|-------|-------|
| `latest_version_code` | `3` | Must be > installed version code |
| `minimum_supported_version_code` | `2` | Versions below this are forced to update |
| `update_download_url` | `https://your-vercel-domain.vercel.app/app-release.apk` | Must be https |
| `update_sha256` | `<hash from Step 3>` | 64 hex characters, uppercase |
| `update_message` | `Security update — please update.` | Shown to users |

The app fetches Remote Config on launch (12-hour cache). When `latest_version_code` > the installed `versionCode`, the user sees the update dialog.

## Step 6: Commit and push

```powershell
$env:PATH += ";C:\Program Files\Git\bin"
git add -A
git commit -m "Release v1.0.2 — bump version code to 3"
git push origin main
```

Connect your GitHub repo to Vercel so the download page redeploys on push.

## Step 7: Verify on a real device

Before telling users to update:

1. Install the previous APK on a real Android device (API 26+).
2. Arm Stolen Guard and send an SMS `STOLEN ####` with the correct 4-digit code.
3. Confirm the alarm starts (siren, torch, vibration).
4. Stop it with the 6-digit Owner PIN.
5. Install the new APK over the old one (same signing key required).
6. Confirm the update dialog appears and the download link works.

## Emergency: forced update

If a version has a critical bug, set `minimum_supported_version_code` higher than the installed version. Users on that version cannot dismiss the update dialog — they must download the new APK.

## Security notes

- Never commit the `.jks` or signing passwords to git (`*.jks` and `*.keystore` are in `.gitignore`).
- The APK must be signed with the **same keystore/alias** as the installed version, or the update install will fail with a signature mismatch.
- Remote Config `update_download_url` is validated against `OFFICIAL_DOWNLOAD_HOSTS` — only HTTPS URLs from approved hosts are accepted.
- SHA-256 is displayed to users so they can verify the download integrity.
