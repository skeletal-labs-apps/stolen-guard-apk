# Android release signing

Release signing reads `STOLEN_GUARD_STORE_FILE`, `STOLEN_GUARD_STORE_PASSWORD`, `STOLEN_GUARD_KEY_ALIAS`, and `STOLEN_GUARD_KEY_PASSWORD` from the build environment. Keep the keystore outside the project, protect the passwords, and maintain an offline backup. Never commit the key or credentials.

Verify the signed APK with Android's apksigner and record its certificate fingerprint and SHA-256. Register the release certificate fingerprint with Firebase before testing App Check. Retain the exact tested artifact; do not rebuild after approval.

Signing alone does not approve release. Until the recovery, upgrade, device, Firebase, and exact-artifact checks are complete, the app remains Internal Test Only.
