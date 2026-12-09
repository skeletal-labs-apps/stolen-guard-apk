# Adaptive brand and onboarding operations

## Product identity

The customer-facing name is **Stolen Guard by Skeletal Labs Limited**. The launcher label remains concise as **Stolen Guard**, while the splash, onboarding, and dashboard lockup carry the company identity.

## Supported devices

The supported floor is Android 8.0 (API 26). The application provides compact-phone, standard-phone, and 600dp-plus sizing resources. Large screens constrain primary content to a readable width. Scroll containers protect access to controls on short displays and with enlarged system text.

## First launch

1. Android 12 and newer briefly present a clear, ink-coloured system transition. Its mandatory system icon is transparent so it does not flash a second logo before the designed splash.
2. The branded in-app splash provides consistent identity on every supported version. Its completed brand lockup remains visible for one second, giving an approximately 1.7-second in-app presentation without creating a long startup delay.
3. New installations receive three onboarding pages explaining background protection, the SMS command, and setup.
4. Completing or skipping onboarding records a local completion flag and opens setup.
5. Later launches move from splash directly to the protection dashboard.

## Verification matrix

Before release, verify at minimum API 26, API 28, API 30, API 31, API 34, and the current target API. Cover 320dp compact portrait, common 360/411dp phones, landscape, 600dp tablet, large font, display zoom, dark system bars, and manufacturer battery controls.

This build remains **Internal Test Only** until the full matrix is executed and recorded.
# Battery and offline-finding defaults

Stolen Guard treats unrestricted background use and the strongest available offline-finding mode as recommended setup defaults, but never represents protected system settings as silently enabled.

The standard Android battery exemption is checked with `PowerManager.isIgnoringBatteryOptimizations()`. If already exempt, the confirmation is checked and locked; a greyed system row is not treated as a failure. If not exempt, onboarding opens the app-specific exemption request.

Samsung also receives the documented path to **Battery › Background usage limits › Never auto sleeping apps**. This Samsung-only state and Google Find Hub's offline-network level are owner attestations because third-party apps cannot read or change them reliably.
