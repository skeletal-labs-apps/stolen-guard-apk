# Startup device capability scan

Stolen Guard now uses its branded splash interval to perform a bounded, local and read-only capability scan. The scan records manufacturer family, model, Android API level, low-RAM status, telephony, camera flash, security-settings availability, Google services and known manufacturer finder packages.

The scan does not request permissions, change settings, access personal data or claim that a protected setting is enabled. Owner verification remains mandatory for protected manufacturer controls.

The branding animation remains the minimum visible interval. Startup is capped at 3.2 seconds, so a failed or unusually slow package query cannot trap the user on the splash screen. The resulting JSON profile is stored privately in the app preferences for adaptive onboarding.

Supported routing families are Samsung; Xiaomi/Redmi/POCO; Tecno/Infinix/itel; Oppo/Realme/OnePlus; Vivo/iQOO; Huawei; Honor; Motorola/Lenovo; Nokia/HMD; Google Pixel; Sony; ZTE/Nubia; LG; Asus; and an unknown-device fallback.

## Adaptive onboarding

The stored profile is consumed by onboarding. Each family receives relevant recovery guidance and only resolvable Android settings actions. Tecno/Infinix/itel receive explicit auto-start, background activity, battery and Recent-app reliability checks. Huawei/Honor receive manufacturer-finder guidance; stock-like Android receives Google theft-protection guidance; unknown devices receive a conservative universal path.

These checkboxes are owner attestations. They do not imply that Stolen Guard can read protected switch values. At least one available safeguard must be confirmed before setup continues.
