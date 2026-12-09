# Direct-distribution release procedure

Stolen Guard is distributed from the official Firebase-hosted download page rather than Google Play. Public artifacts must be signed with the permanent Skeletal Labs release key. The keystore password and private key must remain outside the repository.

## Firebase App Check for sideloaded releases

The release build uses the Play Integrity App Check provider. Register the release signing certificate SHA-256 in the Firebase Android app. Because the APK is installed from the official website rather than Google Play, App Check advanced settings must not require the `PLAY_RECOGNIZED` app-integrity label. Require device integrity at the level supported by the intended device population. Test Remote Config, Firestore support submission, Installations, FCM and optional diagnostics using the exact signed sideloaded APK before enforcing App Check.

## Update publication order

1. Build the signed, minified release once.
2. Run the complete release and device regression gates against that exact APK.
3. Record its SHA-256 and preserve the APK under a unique versioned path.
4. Upload that unchanged APK to the official Firebase-hosted release location.
5. Confirm the public HTTPS page and APK download.
6. Publish `update_download_url`, `update_sha256`, `update_message`, and `latest_version_code` together in Remote Config. The app ignores an update announcement unless the URL uses an approved official host and the hash is exactly 64 hexadecimal characters.
7. Send the FCM update notice only after Remote Config is live.

Never overwrite an existing versioned APK. Roll forward with a higher version code.

## Required public checks

- Fresh install and signed upgrade from the preceding public build
- Reboot, SMS trigger while locked, MISSING, STOLEN, Owner PIN stop, alarm, vibration and torch
- Support submission with App Check enforcement enabled
- Analytics and Crashlytics both disabled and enabled through consent
- Remote Config update check, official-host rejection and malformed-hash rejection
- FCM notice reception
- Privacy-policy and download-page availability
