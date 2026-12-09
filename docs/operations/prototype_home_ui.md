# Prototype Home UI operations note

## Scope

The Home screen now follows the approved prototype's progressive structure: Guard level first, one next safeguard, an optional complete safeguard list, recovery-command education, Guardians access, and one practice-run entry point.

Guard level is derived locally from seven Android safeguards. No contact, SMS content, trigger code, stop PIN, or location is uploaded for this UI.

## Operator checks

1. Confirm the ring and safeguard count refresh after returning from Android Settings.
2. Confirm **Fix it now** opens the Android Safeguards step.
3. Confirm **Guardians** opens Trusted Helpers.
4. Confirm the safeguard list expands and collapses smoothly.
5. Confirm Practice run offers both MISSING and STOLEN before starting.

This build remains **Internal Test Only**.

## More screen navigation

The More screen groups protection actions separately from help and company information. Guard Health opens Android Safeguards, while Guardians & response opens Trusted Helpers. Closing the visible app does not disarm the SMS receiver or recovery protection.

The **What Android allows** dialog states platform limitations directly; support staff must not promise that an ordinary app can force mobile data, prevent power-off, or survive a factory reset.

## Modal and form system

All app-owned alerts, action menus and forms use the Stolen Guard modal theme, including rounded surfaces, brand typography, theme-aware colors and consistent widths. Guardian and Support inputs use the same field surfaces as setup. Support category is a constrained dropdown rather than free text.

Android-owned permission, ringtone, DND, battery and device-administrator screens intentionally retain system UI. This preserves platform trust indicators and cannot safely be replaced by an imitation screen.

## Navigation shell

The primary navigation uses dedicated vector icons rather than font glyphs. The active destination updates both label and icon colour, preserving a consistent appearance across Android manufacturers and user font settings.
