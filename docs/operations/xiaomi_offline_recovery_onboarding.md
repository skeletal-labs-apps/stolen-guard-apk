# Xiaomi offline recovery onboarding

Status: Internal Test Only.

## Why Xiaomi uses a different flow

Xiaomi support states that password-required shutdown is not a standard MIUI feature. Stolen Guard therefore does not present Xiaomi, Redmi, or POCO devices as supporting manufacturer power-off authentication.

When native manufacturer detection identifies Xiaomi and Android Security settings are resolvable, onboarding adds an **Xiaomi offline recovery** page. It reviews:

- Xiaomi Find Device;
- Google Offline Device Lock;
- Find Hub offline finding.

The implementation checks whether the Xiaomi Find Device system package is installed and resolves the best available Xiaomi/cloud settings intent at runtime. It falls back to the main Settings screen when a vendor-specific action is unavailable. Android Security settings are used for the Google theft-protection route.

## State and truthfulness

The owner checks only services they confirmed as enabled. At least one available recovery service must be confirmed to complete this page. Stolen Guard stores the three results separately and marks the requirement **Reviewed**, never system-verified, because third-party apps cannot read these protected switch values.

This onboarding improves recovery coverage but does not claim to prevent power-off.

