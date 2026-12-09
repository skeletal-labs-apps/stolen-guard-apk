# Privacy, updates and sharing operations

The More screen contains three connected controls: diagnostics and usage statistics, Update Centre and Share Stolen Guard.

## Diagnostics and usage statistics

Analytics and Crashlytics are disabled by manifest and remain disabled until the user explicitly chooses **Allow** in the disclosure dialog. Turning the switch off immediately disables both SDK collection settings.

Permitted diagnostics are limited to Firebase's app usage, version, general device and crash information. Stolen Guard does not add SMS bodies, recovery codes, Your Key PINs, guardians, finder contacts or location as analytics properties or events.

## Update Centre

The Update Centre fetches Remote Config and compares `latest_version_code` with the installed `BuildConfig.VERSION_CODE`. It exposes a download action only when a newer version exists and `update_download_url` is a syntactically valid HTTPS URL.

Publishing Remote Config never approves a binary. Set the download URL only after the exact signed APK has passed release gates and its immutable release record is complete.

## Sharing

The share action uses Android's Sharesheet and the same approved HTTPS download URL. When no official URL is published, sharing is intentionally unavailable. The app never extracts or shares its installed APK.
