# Stolen Guard 1.0.0 direct-release evidence — 3 December 2026

## Frozen artifact

- Path: `release/1.0.0-20261203/stolen-guard-1.0.0.apk`
- SHA-256: `A918E3F5332C2818CE5B5D27A1133742BDB9A228F078A75E830D7999B8A2F633`
- Size: 2,095,918 bytes
- Package: `app.stolenguard`
- Version code: `1`
- Version name: `1.0.0`
- Minimum Android: API 26 / Android 8.0
- Target Android: API 35

## Signature

- APK Signature Scheme v2: verified
- Signers: 1
- Subject: `CN=Favour Godwin, OU=Software Development, O=Skeletal Labs Limited, L=Owerri, ST=Imo, C=Ng`
- Certificate SHA-256: `FD055080DBFFBD1DDA6E7F48EB393F329CF8A8423595AC5577B5CEF485E2A411`
- Public key: RSA 4096-bit

## Completed gates

- Debug unit tests: passed before release assembly
- Debug Android lint: passed before release assembly
- Release Kotlin/Java compilation: passed
- Release vital lint: passed
- Minified signed APK assembly: passed
- Frozen-copy signature re-verification: passed
- Frozen-copy SHA-256 recorded: passed

## Pending gates

- Fresh installation of the exact frozen production APK: passed on Samsung SM-A055F, Android 14
- Complete onboarding on the production-signed build: passed
- Locked-screen MISSING and STOLEN real-SMS tests: passed as reported by the device owner
- MISSING and STOLEN practice modes: passed as reported by the device owner
- Owner PIN stop, alarm, vibration and torch: passed as reported by the device owner
- Recovery contacts remain read-only and do not open another app: passed as reported by the device owner
- Reboot/background survival
- Firebase App Check with sideload-compatible settings: passed for Firestore support submission
- Remote Config: passed; production build reported version 1.0.0 up to date
- FCM and optional diagnostics: pending focused verification
- Public Hosting deployment and download verification
- Exact downloaded-file hash comparison

Status: **Frozen release candidate installed for production regression. Not yet approved for public download.**

## Candidate rejection — Realme foreground-screen failure

The signed 1.0.0 candidate is **rejected for public distribution**. On Realme RMX3611 after reboot, both real MISSING and STOLEN SMS commands activated their alarm response, proving boot/background/SMS survival, but the recovery authentication screen did not come to the foreground while the phone was already open. The owner had to open it through the notification shade. Public deployment remains blocked. A replacement candidate must add an immediate activity request from the trusted SMS broadcast, retain the foreground-service/full-screen-notification fallback, guide ColorOS-family users to allow background pop-up/overlay display, and repeat signed testing.

## Exact installation verification

- Previous debug-signed package removed with explicit owner approval
- Production APK installation: passed
- Installed version: `1.0.0` / version code `1`
- Installed package pulled back from `/data/app/.../base.apk`
- Installed-file SHA-256: `A918E3F5332C2818CE5B5D27A1133742BDB9A228F078A75E830D7999B8A2F633`
- Frozen-file SHA-256 match: passed
- Fresh launch to branded onboarding: passed
- Immediate Android fatal-crash check: passed
- Home readiness after production onboarding: Fortress, 7 of 7
- SMS, camera and notification permissions: granted
- Device Administrator: active
- Battery optimization exemption: active
- Production footer: `Direct release`; no internal-test label
- Labelled Firebase support test submission: passed through Firestore success callback
- Signed-production recovery regression: device owner reported all requested practice and real-SMS checks passed
- Firebase CLI Hosting deployment: not completed; `npx firebase-tools` package acquisition stalled with no deployment output and was terminated
- Reboot/background survival: deferred because the test phone is the laptop's active internet source
- Hosting APK staging: exact-hash copy prepared locally under `hosting/releases/1.0.0/`, but `releases/**` is explicitly excluded from Firebase deployment until the reboot gate passes

The earlier status note about the debug installation is now resolved. Production onboarding and the remaining functional/Firebase/Hosting gates are still pending.
