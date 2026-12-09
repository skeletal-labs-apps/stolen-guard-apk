# Stolen Guard

Android anti-theft alarm triggered by an SMS containing the owner's recovery code.

## Technical direction

- Native Android: Kotlin + Jetpack Compose
- One recovery path from any sender: `STOLEN ####`
- Offline SMS trigger
- Full-screen alarm, maximum alarm-stream volume, vibration, and torch flashing
- Optional device lock through Android device-administrator access
- Stop only through Stolen Guard authentication (a separate recovery PIN and, where appropriate, biometrics)

## Platform limits

An ordinary Android application cannot enable Wi-Fi on modern Android or enable mobile data. SMS access is restricted by Google Play policy, so store eligibility must be confirmed before public distribution. Device/OEM testing is required before reliability claims are made.

## Status

An internal debug APK is produced at `app/build/outputs/apk/debug/app-debug.apk`. Command authorization unit tests pass. The APK has not yet completed real-device SMS, locked-screen, audio, torch, or Device Administrator testing and must not be described as production-ready.
