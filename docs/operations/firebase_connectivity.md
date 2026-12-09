# Firebase connectivity operations

Stolen Guard's protection and SMS recovery paths remain offline-first. Firebase is an optional connectivity layer for update announcements, Remote Config, anonymous product metrics and crash reporting.

## Activation

1. Create a Firebase project owned by Skeletal Labs Limited.
2. Register Android application ID `app.stolenguard`.
3. Download `google-services.json` and place it at `app/google-services.json`.
4. Keep that file out of public screenshots and support transcripts. It identifies the Firebase project but is not a server credential.
5. Build and verify the application. The Google Services Gradle plugin is applied only when the configuration file exists.

Without the file, the project still builds and logs that Firebase is disabled. Alarm Bell, SMS triggering and recovery must never depend on Firebase availability.

The Android SDK is pinned to Firebase BoM `33.16.0`, the newest official line compatible with the project's Kotlin 2.0 compiler. Upgrade Firebase only together with a verified Kotlin/Android Gradle Plugin toolchain upgrade; do not bypass Kotlin metadata checks.

## Console configuration

- Create the FCM topic `stolen_guard_updates` by sending the first topic message.
- Configure Remote Config keys matching `remote_config_defaults.xml`.
- Do not publish a download URL until an immutable signed APK has passed release gates.
- Analytics and Crashlytics collection are disabled by manifest until the product includes a clear disclosure and user control.

## Release controls

An update notification is not release approval. Every APK must retain the approved signing identity, exact SHA-256 evidence and immutable version path. Android must request user confirmation before installing a sideloaded update.
