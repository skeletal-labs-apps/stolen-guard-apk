# Guard Health, Activity, and finder controls

## Guard Health

Home renders a seven-segment readiness ring from live Android checks. Levels are **Basic**, **Strong**, and **Fully Ready**. The level is descriptive only and never claims that shutdown, safe mode, firmware or physical interference can be defeated.

## Activity ledger

Security events are stored locally in a capped 100-entry JSON ledger. Every entry is classified as `REAL`, `DRILL`, or `SAFEGUARD`. The ledger records response starts, authenticated stops and rejected Owner PIN attempts. It never stores the Recovery Code, Owner PIN or full SMS body.

Known sender numbers are matched locally against saved owner/Guardian numbers and displayed by name. Unknown valid senders remain authorized and are described as unrecognized.

## Drill safety

MISSING and STOLEN drills show a five-second cancellable countdown and remind the owner to remember the Owner PIN. Real SMS activation has no countdown.

## Finder privacy and actions

Owners choose full contact display, alternative contacts only, or tap-to-reveal. The recovery screen displays contact names and numbers as read-only information. It never launches the missing phone's dialer, messaging app, or clipboard; a finder must use another phone. This prevents contact actions from becoming a route out of the guarded recovery screen. MISSING offers Android biometric stop on Android 9+ with the Owner PIN as fallback.

## Sound choice

STOLEN can use the synthesized alarm or a repeated local text-to-speech message. MISSING continues using the selected ringtone. No cloud speech service is required.

This build is **Internal Test Only**.

## Progressive Protection and Guardians

Protection uses a one-open-step accordion so codes, contacts and Android safeguards are not presented as one long form. The Guardian directory stores up to five named people with phone number, relationship and enabled/paused state. **Add Guardian** opens the Guardian editor; each saved entry can then be edited, paused, enabled or removed. Guardians all share the owner's Recovery Code; their stored number is used only to label known senders in Activity.

## Brand typography and motion

Fraunces, Manrope and JetBrains Mono are bundled under their SIL Open Font Licenses, retained in `licenses/fonts/`, so manufacturer font settings do not replace the Stolen Guard identity. When Android's animator-duration scale is disabled, custom motion durations collapse to zero and the splash hold is shortened.
